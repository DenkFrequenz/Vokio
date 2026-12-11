/* Copyright (C) 2022-2025 The FlorisBoard Contributors; Sparky downstream changes 2026.
 * Licensed under the Apache License, Version 2.0. See LICENSE in the source distribution.
 */
package dev.patrickgold.florisboard.ime.nlp.latin

import android.content.Context
import de.sascha.voice.PredictiveLexicon
import dev.patrickgold.florisboard.ime.core.Subtype
import dev.patrickgold.florisboard.ime.editor.EditorContent
import dev.patrickgold.florisboard.ime.nlp.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.runInterruptible
import java.util.concurrent.ConcurrentHashMap

/** Local-only language provider. Dictionaries are shared by tap prediction and gesture recognition. */
class LatinLanguageProvider(context: Context) : SpellingProvider, SuggestionProvider {
    companion object {
        private val ambiguousCase = setOf("sie", "ihnen", "ihr", "du", "dein", "euch", "morgen", "essen", "leben", "liebe", "recht", "deutsch", "englisch", "französisch")
        const val ProviderId = "org.florisboard.nlp.providers.latin"
        private val dictionaries = ConcurrentHashMap<String, PredictiveLexicon>()
        private val contexts = ConcurrentHashMap<String, de.sascha.voice.PredictiveContext>()
        fun displayWord(language: String, word: String): String = contexts[language]?.display(word, word) ?: word
    }
    private val context = context.applicationContext
    override val providerId = ProviderId
    private fun language(subtype: Subtype) = subtype.primaryLocale.language
    private suspend fun dictionary(subtype: Subtype): PredictiveLexicon? = withContext(Dispatchers.IO) {
        val lang = language(subtype)
        if (lang != "de" && lang != "en") return@withContext null
        dictionaries[lang] ?: synchronized(dictionaries) {
            dictionaries[lang] ?: PredictiveLexicon(context.assets.open("sparky/nlp/$lang.lex"), lang).also {
                contexts[lang] = de.sascha.voice.PredictiveContext(context.assets.open("sparky/nlp/$lang.context.json"))
                dictionaries[lang] = it
            }
        }
    }
    override suspend fun create() {}
    override suspend fun preload(subtype: Subtype) { dictionary(subtype) }
    override suspend fun spell(subtype: Subtype, word: String, precedingWords: List<String>, followingWords: List<String>, maxSuggestionCount: Int, allowPossiblyOffensive: Boolean, isPrivateSession: Boolean): SpellingResult {
        val lexicon = dictionary(subtype) ?: return SpellingResult.validWord()
        if (lexicon.contains(word)) return SpellingResult.validWord()
        val choices = lexicon.suggest(word, maxSuggestionCount).map { it.text }.toTypedArray()
        return if (choices.isEmpty()) SpellingResult.validWord() else SpellingResult.typo(choices)
    }
    override suspend fun suggest(subtype: Subtype, content: EditorContent, maxCandidateCount: Int, allowPossiblyOffensive: Boolean, isPrivateSession: Boolean): List<SuggestionCandidate> = withContext(Dispatchers.Default) {
        val word = content.composingText
        val before = content.textBeforeSelection.dropLast(word.length.coerceAtMost(content.textBeforeSelection.length))
        if (word.isBlank() && before.isBlank()) return@withContext emptyList()
        val lexicon = dictionary(subtype) ?: return@withContext emptyList()
        val local = if (isPrivateSession) emptyList() else de.sascha.voice.PredictionMemory.predict(context, language(subtype), before, word)
        val personalKnown = !isPrivateSession && de.sascha.voice.PredictionMemory.knows(context, language(subtype), word)
        val personalCorrection = personalCorrection(subtype, lexicon, word, before, isPrivateSession)
        val correction = if (personalKnown || personalCorrection != null) null else runInterruptible { lexicon.correction(word, before, contexts[language(subtype)]) }
        val split = runInterruptible { lexicon.split(word, contexts[language(subtype)]) }?.takeIf { it.text != correction?.text }
        val choices = (listOfNotNull(correction, split) + runInterruptible { lexicon.suggest(word, maxCandidateCount, before, contexts[language(subtype)]) }).distinctBy { it.text }
        val contextual = contexts[language(subtype)]?.predict(before, word) ?: emptyList()
        val entries = choices.map { choice ->
            candidate(subtype, word, choice).let { value ->
                value.copy(isEligibleForAutoCommit = !personalKnown && personalCorrection == null && value.isEligibleForAutoCommit && (choice.text == word || choice.text == correction?.text))
            }
        }
        val custom = if (word.isEmpty()) emptyList() else withContext(Dispatchers.IO) {
            dev.patrickgold.florisboard.ime.dictionary.DictionaryManager.default().queryUserDictionary(word, subtype.primaryLocale).map { candidate ->
                if (candidate is WordSuggestionCandidate) candidate.copy(sourceText = word) else candidate
            }
        }
        val contextEntries = (local + contextual).distinct().map { WordSuggestionCandidate(it, isEligibleForUserRemoval = false, sourceText = word) }
        val ordered = when {
            personalCorrection != null -> listOf(personalCorrection) + contextEntries + entries
            personalKnown -> listOf(WordSuggestionCandidate(word, sourceText = word)) + contextEntries + entries
            lexicon.contains(word) || entries.firstOrNull()?.isEligibleForAutoCommit == true -> entries.take(1) + contextEntries + entries.drop(1)
            word.isNotEmpty() -> listOf(WordSuggestionCandidate(word, sourceText = word)) + contextEntries + entries
            else -> contextEntries + entries
        }
        (custom + ordered)
            .distinctBy { it.text.toString() }.take(maxCandidateCount)
    }
    // A word boundary must not depend on whether the asynchronous suggestion bar
    // has caught up. Only use the immutable, preloaded dictionary here: no disk,
    // database or network work on the input thread.
    fun correctionAtBoundary(subtype: Subtype, word: String, before: String, privateSession: Boolean): WordSuggestionCandidate? {
        if (!de.sascha.voice.KeyboardPreferences.autoCorrect(context) || word.length < 3 || !word.all { it.isLetter() }) return null
        val lexicon = dictionaries[language(subtype)] ?: return null
        if (!privateSession && de.sascha.voice.PredictionMemory.knows(context, language(subtype), word)) return null
        personalCorrection(subtype, lexicon, word, before, privateSession)?.let { return it }
        val choice = lexicon.fastCorrection(word, before, contexts[language(subtype)])
            ?: (if (lexicon.contains(word)) lexicon.suggest(word, 1).firstOrNull()?.takeIf { it.text == word } else null) ?: return null
        return candidate(subtype, word, choice).takeIf { it.isEligibleForAutoCommit }
    }

    private fun personalCorrection(subtype: Subtype, lexicon: PredictiveLexicon, word: String, before: String, privateSession: Boolean): WordSuggestionCandidate? {
        if (privateSession || lexicon.contains(word) || !de.sascha.voice.KeyboardPreferences.autoCorrect(context)) return null
        val replacement = de.sascha.voice.PredictionMemory.correction(context, language(subtype), before, word) ?: return null
        return WordSuggestionCandidate(replacement, isEligibleForAutoCommit = true, sourceText = word, sourceProvider = this)
    }

    private fun candidate(subtype: Subtype, word: String, choice: PredictiveLexicon.Candidate): WordSuggestionCandidate {
        // These forms are valid lowercase words as well as nouns/pronouns. A
        // context-free frequency dictionary cannot decide their grammatical role.
        val canonical = contexts[language(subtype)]?.display(choice.text, word) ?: choice.text
        val display = if (choice.text.lowercase() in ambiguousCase && word.firstOrNull()?.isLowerCase() == true) choice.text else canonical
        val spellingCase = choice.text == word && display != word && word == word.lowercase()
        return WordSuggestionCandidate(
            text = display, confidence = (choice.score / 10.0).coerceIn(0.0, 1.0),
            isEligibleForAutoCommit = (choice.autoCorrect || spellingCase) && de.sascha.voice.KeyboardPreferences.autoCorrect(context),
            isEligibleForUserRemoval = false, sourceProvider = this, sourceText = word,
        )
    }

    override suspend fun notifySuggestionAccepted(subtype: Subtype, candidate: SuggestionCandidate) {}
    override suspend fun notifySuggestionReverted(subtype: Subtype, candidate: SuggestionCandidate) {}
    override suspend fun removeSuggestion(subtype: Subtype, candidate: SuggestionCandidate) = false
    override suspend fun getListOfWords(subtype: Subtype): List<String> = dictionary(subtype)?.words() ?: emptyList()
    override suspend fun getFrequencyForWord(subtype: Subtype, word: String): Double = dictionaries[language(subtype)]?.frequency(word) ?: 0.0
    override suspend fun destroy() {}
}
