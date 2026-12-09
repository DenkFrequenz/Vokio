package de.sascha.voice

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.emoji2.text.EmojiCompat
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.editorInstance
import dev.patrickgold.florisboard.ime.ImeUiMode
import dev.patrickgold.florisboard.ime.input.InputShiftState
import dev.patrickgold.florisboard.ime.keyboard.FlorisImeSizing
import dev.patrickgold.florisboard.ime.keyboard.KeyboardMode
import dev.patrickgold.florisboard.ime.media.emoji.EmojiData
import dev.patrickgold.florisboard.ime.media.emoji.EmojiText
import dev.patrickgold.florisboard.ime.media.emoji.FlorisEmojiCompat
import dev.patrickgold.florisboard.keyboardManager
import dev.patrickgold.florisboard.subtypeManager
import dev.patrickgold.jetpref.datastore.model.observeAsState
import kotlinx.coroutines.Dispatchers
import org.florisboard.lib.android.AndroidKeyguardManager
import org.florisboard.lib.android.systemService
import kotlinx.coroutines.withContext

/**
 * Search inside the emoji view. While it is open the letter keys stay visible and write the search
 * line (KeyboardManager routes them here); nothing reaches the text field except a chosen emoji.
 */
object EmojiSearch {
    var active by mutableStateOf(false)
        private set
    var query by mutableStateOf("")
        private set
    /** Best hit of the current search; the enter key inserts it. */
    @Volatile var first: String? = null
        internal set
    /** Key layer (letters, numbers …) the text field had before the search switched to letters. */
    private var returnMode: KeyboardMode? = null

    internal fun open(manager: dev.patrickgold.florisboard.ime.keyboard.KeyboardManager) {
        SparkyPanel.name = ""
        query = ""
        first = null
        manager.activeState.batchEdit {
            it.isActionsOverflowVisible = false
            it.isActionsEditorVisible = false
            returnMode = it.keyboardMode
            it.keyboardMode = KeyboardMode.CHARACTERS
            it.inputShiftState = InputShiftState.UNSHIFTED
            it.imeUiMode = ImeUiMode.TEXT
        }
        active = true
    }

    /** Back to the emoji view (toEmojis) or to the keys of the text field. */
    internal fun close(manager: dev.patrickgold.florisboard.ime.keyboard.KeyboardManager, toEmojis: Boolean) {
        if (!active) return
        val mode = returnMode
        reset()
        manager.activeState.batchEdit {
            if (mode != null) it.keyboardMode = mode
            it.imeUiMode = if (toEmojis) ImeUiMode.MEDIA else ImeUiMode.TEXT
        }
        manager.reevaluateInputShiftState()
    }

    /** A key that leads to another view ends the search; that key then switches the view itself. */
    fun leave(manager: dev.patrickgold.florisboard.ime.keyboard.KeyboardManager) {
        if (!active) return
        val mode = returnMode
        reset()
        if (mode != null) manager.activeState.keyboardMode = mode
        manager.reevaluateInputShiftState()
    }

    /** Ends the search without touching the keyboard state: a new text field takes over. */
    fun reset() {
        active = false
        query = ""
        first = null
        returnMode = null
    }

    fun type(text: String) { query = EmojiMatch.typed(query, text) }
    fun erase(word: Boolean) { query = EmojiMatch.erased(query, word) }
    fun clear() { query = "" }
}

private const val ENGLISH_NAMES = "ime/media/emoji/en.txt"
private const val GERMAN_NAMES = "ime/media/emoji/de.txt"

/** Search line and hits; takes the place of the voice row and the suggestion row above the keys. */
@Composable
internal fun EmojiSearchRows() {
    val context = LocalContext.current
    val manager by context.keyboardManager()
    val editor by context.editorInstance()
    val subtypes by context.subtypeManager()
    val prefs by FlorisPreferenceStore
    val skinTone by prefs.emoji.preferredSkinTone.observeAsState()
    val subtype by subtypes.activeSubtypeFlow.collectAsState()
    val locale = subtype.primaryLocale
    val query = EmojiSearch.query

    // Names in the keyboard language, with German (the language of the app) and English as further chances.
    // Read once per language off the main thread.
    val names by produceState(initialValue = emptyMap<String, String>() to emptyList<EmojiMatch.Entry>(), locale, skinTone) {
        value = withContext(Dispatchers.Default) {
            val english = EmojiData.get(context, ENGLISH_NAMES).bySkinTone[skinTone].orEmpty()
            val german = EmojiData.get(context, GERMAN_NAMES).bySkinTone[skinTone].orEmpty()
            val own = EmojiData.get(context, locale).bySkinTone[skinTone].orEmpty().ifEmpty { german }.ifEmpty { english }
            val second = if (own === german) emptyMap() else german.associateBy { it.value }
            val third = if (own === english) emptyMap() else english.associateBy { it.value }
            val labels = HashMap<String, String>(own.size * 2)
            // With a preferred skin tone couples and groups come in several mixed-tone variants under one
            // name: one hit per name is enough.
            val entries = own.distinctBy { it.name.ifEmpty { it.value } }.map { emoji ->
                labels[emoji.value] = emoji.name
                val de = second[emoji.value]
                val en = third[emoji.value]
                EmojiMatch.Entry(emoji.value, emoji.name, emoji.keywords, de?.name, de?.keywords, en?.name, en?.keywords)
            }
            (labels as Map<String, String>) to entries
        }
    }

    // Only emojis this phone can draw, as in the emoji view.
    val info by editor.activeInfoFlow.collectAsState()
    val compat by FlorisEmojiCompat.getAsFlow(info.emojiCompatReplaceAll).collectAsState()
    val paint = remember { Paint().apply { typeface = Typeface.DEFAULT } }
    fun drawable(value: String) = compat?.getEmojiMatch(value, info.emojiCompatMetadataVersion) == EmojiCompat.EMOJI_SUPPORTED || paint.hasGlyph(value)

    val searching = query.isNotBlank()
    var used by remember { mutableIntStateOf(0) }
    // The emoji view hides the history on a locked phone and when the user switched it off; so does the search.
    val historyEnabled by prefs.emoji.historyEnabled.observeAsState()
    val locked = remember { context.systemService(AndroidKeyguardManager::class) }.let { it.isDeviceLocked || it.isKeyguardLocked }
    val hits = remember(names, query, compat, used, historyEnabled, locked) {
        if (searching) EmojiMatch.search(names.second, query, 80).filter { drawable(it) }.take(48)
        // Nothing typed yet: the emojis used last, so the row is useful at once.
        else if (!historyEnabled || locked) emptyList()
        else prefs.emoji.historyData.get().let { history -> (history.pinned + history.recent).map { it.value }.distinct().take(24) }
    }
    SideEffect { EmojiSearch.first = if (searching) hits.firstOrNull() else null }
    DisposableEffect(Unit) { onDispose { EmojiSearch.first = null } }
    val list = rememberLazyListState()
    LaunchedEffect(query) { list.scrollToItem(0) }

    val ink = MaterialTheme.colorScheme.onSurface
    Row(Modifier.fillMaxWidth().height(48.dp).semantics { contentDescription = "Emoji-Suche" }, verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { EmojiSearch.close(manager, toEmojis = true) }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.AutoMirrored.Default.ArrowBack, "Zurück zu den Emojis", tint = ink.copy(alpha = 0.86f))
        }
        Box(Modifier.weight(1f).height(48.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(18.dp)).background(ink.copy(alpha = 0.08f)).padding(start = 12.dp, end = if (query.isEmpty()) 12.dp else 44.dp)
                .semantics(mergeDescendants = true) { contentDescription = if (searching) "Suchbegriff: $query" else "Suchbegriff eingeben" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Search, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            if (query.isEmpty()) {
                Box(Modifier.width(2.dp).height(18.dp).background(MaterialTheme.colorScheme.primary))
                Spacer(Modifier.width(6.dp))
                Text("Emoji suchen", Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {
                // The end of the search line stays visible while typing; the bar marks where the keys write.
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(query, Modifier.weight(1f, fill = false), color = ink, fontSize = 15.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.StartEllipsis)
                    Box(Modifier.padding(start = 1.dp).width(2.dp).height(18.dp).background(MaterialTheme.colorScheme.primary))
                }
            }
        }
        // Full 48 dp touch target over the end of the search line.
        if (query.isNotEmpty()) IconButton(onClick = { EmojiSearch.clear() }, modifier = Modifier.align(Alignment.CenterEnd).size(48.dp)) {
            Icon(Icons.Default.Close, "Suche leeren", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        }
        IconButton(onClick = { EmojiSearch.close(manager, toEmojis = false) }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Default.Keyboard, "Zur Tastatur", tint = ink.copy(alpha = 0.86f))
        }
    }
    Box(Modifier.fillMaxWidth().height(FlorisImeSizing.smartbarHeight), contentAlignment = Alignment.CenterStart) {
        if (hits.isEmpty()) {
            Text(
                when {
                    !searching -> "Namen eintippen, zum Beispiel „Herz“ oder „lachen“."
                    names.second.isEmpty() -> "Emojis werden geladen …"
                    else -> "Kein Emoji gefunden."
                },
                Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        } else {
            LazyRow(Modifier.fillMaxWidth().fillMaxHeight().semantics { contentDescription = if (searching) "Gefundene Emojis" else "Zuletzt verwendete Emojis" }, state = list, verticalAlignment = Alignment.CenterVertically) {
                items(hits, key = { it }) { value ->
                    Box(
                        Modifier.width(48.dp).fillMaxHeight()
                            .clickable(role = Role.Button, onClickLabel = "einfügen") { manager.commitSearchedEmoji(value); if (!searching) used++ }
                            .semantics { contentDescription = names.first[value]?.takeIf { it.isNotEmpty() }?.let { "$value $it" } ?: value },
                        contentAlignment = Alignment.Center,
                    ) { EmojiText(text = value, emojiCompatInstance = compat) }
                }
            }
        }
    }
}

/** Entry in the bottom row of the emoji view. */
@Composable
fun EmojiSearchButton(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val manager by context.keyboardManager()
    // The search takes the place of the voice row. While a dictation is recorded or finished there,
    // its status and its cancel button must stay visible, so the search waits.
    val app = remember(context) { VoiceApp.from(context) }
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(app) { val listener = Runnable { revision++ }; app.observe(listener); onDispose { app.unobserve(listener) } }
    val free = remember(revision) { !app.busy() }
    SparkyKeyboardTheme {
        Box(modifier, contentAlignment = Alignment.Center) {
            // The pill is 36 dp high; the touch target around it takes the full height of the row (at least 48 dp where the row allows).
            Box(Modifier.fillMaxHeight().clip(RoundedCornerShape(18.dp)).clickable(enabled = free, role = Role.Button) { EmojiSearch.open(manager) }, contentAlignment = Alignment.Center) {
            Row(
                Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (free) 0.08f else 0.04f))
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Search, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (free) 1f else 0.38f))
                Spacer(Modifier.width(8.dp))
                Text("Emoji suchen", color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (free) 1f else 0.38f), fontSize = 14.sp, maxLines = 1)
            }
            }
        }
    }
}
