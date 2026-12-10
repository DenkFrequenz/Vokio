/*
 * Copyright (C) 2024-2025 The FlorisBoard Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.patrickgold.florisboard.ime.media.emoji

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.content.Context
import de.sascha.voice.EmojiMatch
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.ime.core.Subtype
import dev.patrickgold.florisboard.ime.editor.EditorContent
import dev.patrickgold.florisboard.ime.nlp.EmojiSuggestionCandidate
import dev.patrickgold.florisboard.ime.nlp.SuggestionCandidate
import dev.patrickgold.florisboard.ime.nlp.SuggestionProvider
import dev.patrickgold.florisboard.lib.FlorisLocale
import io.github.reactivecircus.cache4k.Cache

/**
 * Provides emoji suggestions within a text input context.
 *
 * This class handles the following tasks:
 * - Initializes and maintains a list of supported emojis.
 * - Generates and returns emoji suggestions based on user input and preferences.
 *
 * @param context The application context.
 */
class EmojiSuggestionProvider(private val context: Context) : SuggestionProvider {
    override val providerId = "org.florisboard.nlp.providers.emoji"

    private val prefs by FlorisPreferenceStore
    private val lettersRegex = "^\\p{L}*$".toRegex()

    private data class Index(val emojis: Map<String, Emoji>, val entries: List<EmojiMatch.Entry>)
    private val cachedIndexes = Cache.Builder().build<Pair<FlorisLocale, EmojiSkinTone>, Index>()

    private suspend fun index(locale: FlorisLocale, skinTone: EmojiSkinTone): Index =
        cachedIndexes.get(locale to skinTone) {
            withContext(Dispatchers.IO) {
                val english = EmojiData.get(context, "ime/media/emoji/en.txt").bySkinTone[skinTone].orEmpty()
                val own = EmojiData.get(context, locale).bySkinTone[skinTone].orEmpty().ifEmpty { english }
                    .distinctBy { it.name.ifEmpty { it.value } }
                val fallback = english.associateBy { it.value }
                Index(own.associateBy { it.value }, own.map { emoji ->
                    val other = fallback[emoji.value]
                    EmojiMatch.Entry(emoji.value, emoji.name, emoji.keywords, other?.name, other?.keywords)
                })
            }
        }

    override suspend fun create() {
    }

    override suspend fun preload(subtype: Subtype) {
        subtype.locales().forEach { locale -> index(locale, prefs.emoji.preferredSkinTone.get()) }
    }

    override suspend fun suggest(
        subtype: Subtype,
        content: EditorContent,
        maxCandidateCount: Int,
        allowPossiblyOffensive: Boolean,
        isPrivateSession: Boolean
    ): List<SuggestionCandidate> {
        val preferredSkinTone = prefs.emoji.preferredSkinTone.get()
        val showName = prefs.emoji.suggestionCandidateShowName.get()
        val query = validateInputQuery(content.composingText) ?: return emptyList()
        // Also load on demand: typing can start before background preload has finished.
        val index = index(subtype.primaryLocale, preferredSkinTone)
        val candidates = withContext(Dispatchers.Default) {
            val matches = if (prefs.emoji.suggestionType.get() == EmojiSuggestionType.INLINE_TEXT) {
                EmojiMatch.suggest(index.entries, query, maxCandidateCount)
            } else {
                EmojiMatch.search(index.entries, query, maxCandidateCount)
            }
            matches.mapNotNull { value ->
                index.emojis[value]?.let { emoji ->
                    EmojiSuggestionCandidate(
                        emoji = emoji,
                        showName = showName,
                        sourceProvider = this@EmojiSuggestionProvider,
                        sourceText = content.composingText,
                    )
                }
            }
        }
        return candidates
    }

    override suspend fun notifySuggestionAccepted(subtype: Subtype, candidate: SuggestionCandidate) {
        val updateHistory = prefs.emoji.suggestionUpdateHistory.get()
        if (!updateHistory || candidate !is EmojiSuggestionCandidate) {
            return
        }
        EmojiHistoryHelper.markEmojiUsed(prefs, candidate.emoji)
    }

    override suspend fun notifySuggestionReverted(subtype: Subtype, candidate: SuggestionCandidate) {
        // No-op
    }

    override suspend fun removeSuggestion(subtype: Subtype, candidate: SuggestionCandidate) = false

    override suspend fun getListOfWords(subtype: Subtype) = emptyList<String>()

    override suspend fun getFrequencyForWord(subtype: Subtype, word: String) = 0.0

    override suspend fun destroy() {
        cachedIndexes.invalidateAll()
    }

    /**
     * Validates the user input query for emoji suggestions.
     */
    private fun validateInputQuery(composingText: CharSequence): String? {
        val prefix = prefs.emoji.suggestionType.get().prefix
        val queryMinLength = prefs.emoji.suggestionQueryMinLength.get() + prefix.length
        if (prefix.isNotEmpty() && !composingText.startsWith(prefix)) {
            return null
        }
        if (composingText.length < queryMinLength || composingText.length > EmojiMatch.MAX_QUERY + prefix.length) {
            return null
        }
        val emojiPartialName = composingText.substring(prefix.length)
        if (!lettersRegex.matches(emojiPartialName)) {
            return null
        }
        return emojiPartialName
    }
}
