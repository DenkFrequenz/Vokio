package de.sascha.voice

import android.content.Intent
import android.os.SystemClock
import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.motionEventSpy
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.editorInstance
import dev.patrickgold.florisboard.ime.ImeUiMode
import dev.patrickgold.jetpref.datastore.model.observeAsState
import dev.patrickgold.florisboard.keyboardManager
import dev.patrickgold.florisboard.ime.keyboard.FlorisImeSizing
import dev.patrickgold.florisboard.ime.smartbar.Smartbar
import dev.patrickgold.florisboard.ime.text.key.KeyCode
import dev.patrickgold.florisboard.ime.text.keyboard.TextKeyData
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import org.florisboard.lib.snygg.ui.rememberSnyggThemeQuery

/** The panel that currently replaces the keys ("" = keys, "tools", "snippets"); shared by every bar instance. */
internal object SparkyPanel { var name by mutableStateOf("") }

/** Voice row, own suggestion row, keys. Tool panels replace suggestions and keys without changing the height; the emoji search replaces the two rows above the keys. */
@Composable
fun SparkyKeyboard(content: @Composable () -> Unit) {
    val panel = SparkyPanel.name
    SparkyKeyboardTheme {
        if (EmojiSearch.active) {
            // Emoji search: search line and hits instead of voice row and suggestions, the keys stay.
            EmojiSearchRows()
            content()
        } else {
            SparkyVoiceBar(textMode = true)
            if (panel.isEmpty()) content() else SparkyTools(panel, { SparkyPanel.name = it })
        }
    }
}

@Composable
internal fun SparkyKeyboardTheme(content: @Composable () -> Unit) {
    val background = rememberSnyggThemeQuery(FlorisImeUi.Window.elementName).background(default = Color(0xFF191A1D))
    val dark = background.luminance() < 0.4f
    // The voice row takes the accent of the active keyboard theme (its glide-trail colour is the
    // theme's primary), so it matches the keys in the Vokio, warm and classic designs alike.
    val fallback = if (dark) Color(SparkyDesign.AMBER) else Color(0xFF1B3037)
    val themed = rememberSnyggThemeQuery(FlorisImeUi.GlideTrail.elementName).foreground(default = fallback)
    val accent = if (themed.alpha < 0.9f || kotlin.math.abs(themed.luminance() - background.luminance()) < 0.25f) fallback else themed
    val scheme = if (dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(colorScheme = scheme.copy(primary = accent, onPrimary = keyboardInk(accent),
        surface = background, surfaceTint = accent, onSurface = if (dark) Color(SparkyDesign.INK) else Color(0xFF142227),
        onSurfaceVariant = if (dark) Color(SparkyDesign.MUTED) else Color(0xFF526364))) { content() }
}

@Composable
@OptIn(ExperimentalComposeUiApi::class)
fun SparkyVoiceBar(textMode: Boolean = false) {
    val context = LocalContext.current
    val menuHeight = minOf(320.dp, ((LocalConfiguration.current.screenHeightDp - 88) / 2).coerceAtLeast(48).dp)
    val app = remember(context) { VoiceApp.from(context) }
    val manager by context.keyboardManager()
    val state by manager.activeState.collectAsState()
    val prefs by FlorisPreferenceStore
    val suggestions by prefs.smartbar.enabled.observeAsState()
    val shortcuts = rememberKeyboardShortcuts()
    val presentation = rememberToolbarPresentation()
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(app) {
        val listener = Runnable { revision++ }
        app.observe(listener)
        onDispose { app.unobserve(listener) }
    }
    val busy = remember(revision) { app.busy() }
    val recording = remember(revision) { app.phase == "recording" }
    val available = remember(revision) { SparkyInputMethodService.voiceAvailable() }
    var translationTarget by remember { mutableStateOf(DictationLanguage.translationTarget(context)) }
    var menu by remember { mutableStateOf(false) }
    var menuPressTime by remember { mutableLongStateOf(Long.MAX_VALUE) }
    var menuDismissedAt by remember { mutableLongStateOf(Long.MIN_VALUE) }
    var languages by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val close = KeyboardPopups.CloseAction {
            val wasOpen = menu || languages || detail
            menu = false
            languages = false
            detail = false
            wasOpen
        }
        KeyboardPopups.register(close)
        onDispose { KeyboardPopups.unregister(close) }
    }
    val away = SparkyPanel.name.isNotEmpty() || !textMode || state.isActionsOverflowVisible || state.isActionsEditorVisible
    fun toKeys() {
        SparkyPanel.name = ""
        manager.activeState.isActionsOverflowVisible = false
        manager.activeState.isActionsEditorVisible = false
        manager.inputEventDispatcher.sendDownUp(TextKeyData(code = KeyCode.IME_UI_MODE_TEXT))
    }
    fun openHome() {
        SparkyInputMethodService.invalidateCurrent()
        context.startActivity(app.home().putExtra("sparky_page", "settings"))
    }
    fun useAction(id: String) {
        menu = false
        languages = false
        detail = false
        when (id) {
            "dictate" -> if (available) SparkyInputMethodService.toggleDictation() else detail = true
            "translate" -> if (available) { translationTarget = DictationLanguage.translationTarget(context); languages = true } else detail = true
            "settings" -> openHome()
            "tools", "snippets" -> { toKeys(); SparkyPanel.name = id }
            else -> keyboardShortcuts.firstOrNull { it.id == id }?.code?.let { code ->
                SparkyPanel.name = ""; manager.inputEventDispatcher.sendDownUp(TextKeyData(code = code))
            }
        }
    }
    fun customize() {
        SparkyInputMethodService.invalidateCurrent()
        context.startActivity(app.home().putExtra("sparky_page", "settings").putExtra("toolbar_settings", true))
    }
    SparkyKeyboardTheme {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp).height(if (presentation.showLabels && !busy) 60.dp else 48.dp)
            .semantics { contentDescription = "Vokio Bedienzeile" }, verticalAlignment = Alignment.CenterVertically) {
            if (recording) {
                IconButton(onClick = { app.command("CANCEL") }) { Icon(Icons.Default.Close, "Diktat abbrechen") }
                DictationMeter(Modifier.weight(1f).height(40.dp))
                Spacer(Modifier.width(16.dp))
                FilledIconButton(onClick = { app.command("STOP") }, modifier = Modifier.size(48.dp), shape = androidx.compose.foundation.shape.CircleShape) {
                    Icon(Icons.Default.Check, "Diktat beenden", Modifier.size(24.dp))
                }
            } else if (busy) {
                IconButton(onClick = { app.command("CANCEL") }) { Icon(Icons.Default.Close, "Diktat abbrechen") }
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(when (app.phase) {
                        "starting" -> "Mikrofon startet"
                        "stopping" -> "Aufnahme wird beendet"
                        "closing" -> "Aufnahme wird geschlossen"
                        else -> "Text wird fertig"
                    }, fontSize = 14.sp, maxLines = 1)
                }
            } else {
                if (away) IconButton(onClick = { toKeys() }) { Icon(Icons.Default.Keyboard, "Zur Tastatur") }
                BoxWithConstraints(Modifier.weight(1f)) {
                    val buttonWidth = maxOf(48.dp, maxWidth / shortcuts.size.coerceAtLeast(1))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                        shortcuts.forEach { id ->
                            val action = keyboardShortcuts.first { it.id == id }
                            val voice = id == "dictate" || id == "translate"
                            TextButton(onClick = { useAction(id) }, modifier = Modifier.width(buttonWidth).fillMaxHeight()
                                .semantics { contentDescription = action.label }, contentPadding = PaddingValues(2.dp),
                                colors = ButtonDefaults.textButtonColors(contentColor = if (voice) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(action.icon, null, Modifier.size(23.dp))
                                    if (presentation.showLabels) Text(presentation.label(action), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
                Box {
                    IconButton(onClick = {
                        // A non-focusable popup reports an outside DOWN before this button's UP.
                        // Treat that one gesture as dismissal, not dismissal followed by reopening.
                        val dismissedOnThisPress = menuPressTime <= menuDismissedAt
                        menuPressTime = Long.MAX_VALUE
                        languages = false; detail = false
                        menu = if (dismissedOnThisPress) false else !menu
                    }, modifier = Modifier.size(48.dp).motionEventSpy { event ->
                        // Observe the native gesture without competing with IconButton's recognizer.
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN -> menuPressTime = event.downTime
                            MotionEvent.ACTION_CANCEL -> menuPressTime = Long.MAX_VALUE
                        }
                    }) { Icon(Icons.Default.MoreHoriz, "Weitere Werkzeuge") }
                    // IME popups must not take window focus from the app's active text field.
                    // Back and input-view teardown are handled by KeyboardPopups in the service.
                    DropdownMenu(menu, { menu = false; menuDismissedAt = SystemClock.uptimeMillis() }, modifier = Modifier.heightIn(max = menuHeight), properties = PopupProperties(focusable = false)) {
                        DropdownMenuItem(text = { Text("Leiste anpassen") }, leadingIcon = { Icon(Icons.Default.Tune, null) }, onClick = { menu = false; customize() })
                        HorizontalDivider()
                        keyboardShortcuts.filter { it.id !in shortcuts || it.id == "settings" }.forEach { action ->
                            DropdownMenuItem(text = { Text(action.label) }, leadingIcon = { Icon(action.icon, null) }, onClick = { menu = false; useAction(action.id) })
                        }
                    }
                }
            }
        }
        if (!busy && (app.insertArmed || app.startStatus.failed() || app.dictationFailed)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (app.insertArmed) TextButton(onClick = { SparkyInputMethodService.insertPrepared() }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.ContentPaste, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Fertigen Text einfügen")
                }
                if (app.startStatus.failed() || app.dictationFailed) TextButton(onClick = { detail = true }) { Icon(Icons.Default.Info, null); Spacer(Modifier.width(8.dp)); Text("Diktat prüfen") }
            }
        }
        if (languages) Popup(alignment = Alignment.BottomCenter, onDismissRequest = { languages = false }, properties = PopupProperties(focusable = false)) {
            Surface(Modifier.padding(12.dp).widthIn(max = 360.dp), shape = MaterialTheme.shapes.large, tonalElevation = 6.dp, shadowElevation = 8.dp) {
                Column(Modifier.padding(20.dp)) {
                    Text("Sprechen & übersetzen", style = MaterialTheme.typography.titleLarge)
                    Text("Du sprichst Deutsch. Dein Text erscheint auf " + translationTarget + ".", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 12.dp))
                    Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
                        TranslationPolicy.LANGUAGES.filter { it != "Deutsch" }.forEach { choice ->
                            TextButton(onClick = { translationTarget = choice }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { selected = choice == translationTarget }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                                Text(choice, Modifier.weight(1f), textAlign = TextAlign.Start, color = MaterialTheme.colorScheme.onSurface)
                                if (choice == translationTarget) Icon(Icons.Default.Check, null)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { languages = false }) { Text("Abbrechen") }
                        Button(onClick = {
                            DictationLanguage.saveTranslationTarget(context, translationTarget)
                            languages = false
                            SparkyInputMethodService.startDictation(translationTarget)
                        }) { Text("Weiter · Sprechen") }
                    }
                }
            }
        }
        if (textMode && SparkyPanel.name.isEmpty() && suggestions) {
            Box(Modifier.fillMaxWidth().height(FlorisImeSizing.smartbarHeight)) { Smartbar(compact = true) }
        }
        if (detail) Popup(alignment = Alignment.BottomCenter, onDismissRequest = { detail = false }, properties = PopupProperties(focusable = false)) {
            Surface(Modifier.padding(16.dp).widthIn(max = 380.dp), shape = MaterialTheme.shapes.large, tonalElevation = 6.dp, shadowElevation = 8.dp) {
                Column(Modifier.padding(24.dp)) {
                    Text("Diktat", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(16.dp))
                    Text(if (!available && !app.startStatus.failed()) "Wähle ein Textfeld. In Passwortfeldern bleibt das Diktieren ausgeschaltet."
                        else if (app.startStatus.failed()) app.startStatus.text() else app.message)
                    Spacer(Modifier.height(20.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { detail = false; openHome() }) { Text("Einstellungen") }
                        TextButton(onClick = { detail = false }) { Text("Schließen") }
                    }
                }
            }
        }
    }
}

@Composable
private fun DictationMeter(modifier: Modifier) {
    var levels by remember { mutableStateOf(List(20) { 0f }) }
    var seconds by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            levels = levels.drop(1) + RecordingService.audioLevel()
            seconds = RecordingService.recordingSeconds()
            kotlinx.coroutines.delay(80)
        }
    }
    val color = MaterialTheme.colorScheme.primary
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        androidx.compose.foundation.Canvas(Modifier.weight(1f).height(32.dp).semantics { contentDescription = "Aufnahme läuft" }) {
            val step = size.width / levels.size
            levels.forEachIndexed { index, level ->
                val height = (4.dp.toPx() + level * (size.height - 4.dp.toPx())).coerceAtMost(size.height)
                drawRoundRect(color, androidx.compose.ui.geometry.Offset(index * step, (size.height - height) / 2),
                    androidx.compose.ui.geometry.Size((step * .55f).coerceAtLeast(1f), height), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
            }
        }
        Text("%d:%02d".format(seconds / 60, seconds % 60),
            modifier = Modifier.widthIn(min = 44.dp).semantics { contentDescription = "Aufnahmedauer" },
            fontSize = 14.sp, textAlign = TextAlign.End, maxLines = 1,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
    }
}

@Composable
private fun SparkyTools(panel: String, setPanel: (String) -> Unit) {
    val context = LocalContext.current
    val manager by context.keyboardManager()
    val editor by context.editorInstance()
    var shortcuts by remember { mutableStateOf(TextShortcuts.snapshot()) }
    var loadError by remember { mutableStateOf("") }
    val epoch = SparkyInputMethodService.editorEpoch()
    LaunchedEffect(panel, epoch) { TextShortcuts.load(context) { rules, error -> shortcuts = rules; loadError = error } }
    fun key(code: Int) { val data = TextKeyData(code = code); manager.inputEventDispatcher.sendDownUp(data) }
    @Composable
    fun RowScope.Tool(label: String, icon: ImageVector, fill: Boolean, action: () -> Unit) {
        TextButton(onClick = action, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp), modifier = Modifier.weight(1f).then(if (fill) Modifier.fillMaxHeight() else Modifier.heightIn(min = 52.dp))) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) { Icon(icon, null, Modifier.size(22.dp)); Text(if (label == "Zwischenablage") "Ablage" else label, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
    }
    val prefs by FlorisPreferenceStore
    val suggestionRow by prefs.smartbar.enabled.observeAsState()
    BoxWithConstraints(Modifier.fillMaxWidth().height(FlorisImeSizing.keyboardUiHeight() + if (suggestionRow) FlorisImeSizing.smartbarHeight else 0.dp)) {
    val columns = if (maxWidth >= 700.dp) 7 else if (maxWidth >= 520.dp) 5 else 3
    val panelHeight = maxHeight
        if (panel == "snippets") Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { setPanel("") }) { Icon(Icons.AutoMirrored.Default.ArrowBack, "Zurück zur Tastatur") }
                Text("Textbausteine", Modifier.weight(1f))
                IconButton(onClick = { context.startActivity(Intent(context, TextShortcutsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }) { Icon(Icons.Default.Edit, "Textkürzel verwalten") }
            }
            if (loadError.isNotEmpty()) Text(loadError, Modifier.padding(12.dp))
            else if (shortcuts.entries.isEmpty()) Text("Noch keine Textbausteine. Über den Stift kannst du Kürzel und Texte anlegen.", Modifier.padding(12.dp))
            else shortcuts.entries.forEach { entry ->
                TextButton(onClick = { if (SparkyInputMethodService.textToolsAvailable()) { editor.commitText(entry.text); setPanel("") } }, enabled = SparkyInputMethodService.textToolsAvailable(), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) { Text(entry.trigger, color = MaterialTheme.colorScheme.primary); Text(entry.text, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                }
            }
        } else {
            val tools = listOf<Triple<String, ImageVector, () -> Unit>>(
                Triple("Textbausteine", Icons.Default.ShortText) { setPanel("snippets") },
                Triple("Zwischenablage", Icons.Default.ContentPaste) { key(KeyCode.IME_UI_MODE_CLIPBOARD); setPanel("") },
                Triple("Emojis", Icons.Default.SentimentSatisfied) { key(KeyCode.IME_UI_MODE_MEDIA); setPanel("") },
                Triple("Rückgängig", Icons.AutoMirrored.Default.Undo) { key(KeyCode.UNDO) },
                Triple("Wiederholen", Icons.AutoMirrored.Default.Redo) { key(KeyCode.REDO) },
                Triple("Alles wählen", Icons.Default.SelectAll) { key(KeyCode.CLIPBOARD_SELECT_ALL) },
                Triple("Kopieren", Icons.Default.ContentCopy) { key(KeyCode.CLIPBOARD_COPY) },
                Triple("Ausschneiden", Icons.Default.ContentCut) { key(KeyCode.CLIPBOARD_CUT) },
                Triple("Einfügen", Icons.Default.ContentPasteGo) { key(KeyCode.CLIPBOARD_PASTE) },
                Triple("Links", Icons.AutoMirrored.Default.ArrowBack) { key(KeyCode.ARROW_LEFT) },
                Triple("Rechts", Icons.AutoMirrored.Default.ArrowForward) { key(KeyCode.ARROW_RIGHT) },
                Triple("Schreibwerkzeuge", Icons.Default.MoreHoriz) { manager.smartbarVisibleDynamicActionsCount = 0; manager.activeState.isActionsOverflowVisible = true; setPanel("") },
                Triple("Einstellungen", Icons.Default.Settings) { SparkyInputMethodService.invalidateCurrent(); context.startActivity(VoiceApp.from(context).home().putExtra("sparky_page", "settings")) }
            )
            // All tools visible at once when every row keeps a full touch target; otherwise scroll.
            val rows = tools.chunked(columns)
            val rowHeight = panelHeight / rows.size
            val fits = rowHeight >= 44.dp
            Column(Modifier.fillMaxSize().then(if (fits) Modifier else Modifier.verticalScroll(rememberScrollState())).padding(horizontal = 8.dp)) {
                rows.forEach { row ->
                    Row(if (fits) Modifier.height(rowHeight) else Modifier) {
                        row.forEach { (label, icon, action) -> Tool(label, icon, fits, action) }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}
