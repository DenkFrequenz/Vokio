package de.sascha.voice

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.ime.text.key.KeyCode

/** One function that can sit next to the microphone. Ids are persisted; never rename them. */
internal data class KeyboardShortcut(val id: String, val label: String, val icon: ImageVector, val code: Int? = null)
internal val keyboardShortcuts = listOf(
    KeyboardShortcut("dictate", "Diktieren", Icons.Default.Mic),
    KeyboardShortcut("translate", "Übersetzen", Icons.Default.Translate),
    KeyboardShortcut("clipboard", "Zwischenablage", Icons.Default.ContentPaste, KeyCode.IME_UI_MODE_CLIPBOARD),
    KeyboardShortcut("emoji", "Emojis", Icons.Default.SentimentSatisfied, KeyCode.IME_UI_MODE_MEDIA),
    KeyboardShortcut("snippets", "Textbausteine", Icons.Default.ShortText),
    KeyboardShortcut("undo", "Rückgängig", Icons.AutoMirrored.Filled.Undo, KeyCode.UNDO),
    KeyboardShortcut("redo", "Wiederholen", Icons.AutoMirrored.Filled.Redo, KeyCode.REDO),
    KeyboardShortcut("select", "Alles wählen", Icons.Default.SelectAll, KeyCode.CLIPBOARD_SELECT_ALL),
    KeyboardShortcut("copy", "Kopieren", Icons.Default.ContentCopy, KeyCode.CLIPBOARD_COPY),
    KeyboardShortcut("cut", "Ausschneiden", Icons.Default.ContentCut, KeyCode.CLIPBOARD_CUT),
    KeyboardShortcut("paste", "Einfügen", Icons.Default.ContentPasteGo, KeyCode.CLIPBOARD_PASTE),
    KeyboardShortcut("left", "Cursor links", Icons.AutoMirrored.Filled.ArrowBack, KeyCode.ARROW_LEFT),
    KeyboardShortcut("right", "Cursor rechts", Icons.AutoMirrored.Filled.ArrowForward, KeyCode.ARROW_RIGHT),
    KeyboardShortcut("settings", "Einstellungen", Icons.Default.Settings),
    // Optional: the complete overview including the writing tools. Never a forced detour.
    KeyboardShortcut("tools", "Alle Werkzeuge", Icons.Default.GridView),
)
internal val defaultKeyboardShortcuts = listOf("undo", "copy", "paste", "translate", "dictate")
internal fun shortcutPrefs(context: Context) = context.applicationContext.getSharedPreferences("vokio_toolbar", Context.MODE_PRIVATE)
internal fun parseKeyboardShortcuts(stored: String?): List<String> =
    (stored?.split(",") ?: defaultKeyboardShortcuts).filter { id -> keyboardShortcuts.any { it.id == id } }.distinct()
private fun readShortcuts(prefs: SharedPreferences): List<String> {
    if (prefs.getInt("version", 0) < 2) {
        val old = prefs.getString("actions", null)
        val ids = if (old == null || old == "clipboard,emoji,snippets,undo,settings") defaultKeyboardShortcuts
            else (parseKeyboardShortcuts(old) + listOf("translate", "dictate")).distinct()
        prefs.edit().putString("actions", ids.joinToString(",")).putInt("version", 2).apply()
    }
    return parseKeyboardShortcuts(prefs.getString("actions", null))
}
internal data class ToolbarPresentation(val showLabels: Boolean, val labels: Map<String, String>) {
    fun label(action: KeyboardShortcut) = labels[action.id]?.takeIf { it.isNotBlank() } ?: action.label
}
@Composable internal fun rememberToolbarPresentation(): ToolbarPresentation {
    val context = LocalContext.current
    val prefs = remember(context) { shortcutPrefs(context) }
    fun read() = ToolbarPresentation(prefs.getBoolean("show_labels", false), keyboardShortcuts.associate { it.id to (prefs.getString("label_" + it.id, "") ?: "") })
    var value by remember(prefs) { mutableStateOf(read()) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> value = read() }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return value
}

@Composable internal fun rememberKeyboardShortcuts(): List<String> {
    val context = LocalContext.current
    val prefs = remember(context) { shortcutPrefs(context) }
    var selected by remember(prefs) { mutableStateOf(readShortcuts(prefs)) }
    DisposableEffect(prefs) {
        // Strongly held for the lifetime of this composition; SharedPreferences keeps listeners weakly.
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> selected = readShortcuts(prefs) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        selected = readShortcuts(prefs)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return selected
}

/** Choice and order of the functions next to the microphone; saved immediately, applied in the open keyboard at once. */
@Composable fun KeyboardShortcutPreferences() {
    val context = LocalContext.current
    val stored = rememberKeyboardShortcuts()
    // Both surfaces preview the same draft. Persist only a completed drag; cancellation restores it.
    var draftOrder by remember { mutableStateOf<List<String>?>(null) }
    val selected = draftOrder ?: stored
    val presentation = rememberToolbarPresentation()
    var naming by remember { mutableStateOf<KeyboardShortcut?>(null) }
    var draftName by remember { mutableStateOf("") }
    fun save(ids: List<String>) { shortcutPrefs(context).edit().putString("actions", ids.joinToString(",")).putInt("version", 2).apply() }
    fun move(index: Int, by: Int) = save(selected.toMutableList().apply { add(index + by, removeAt(index)) })
    fun beginDrag(): Boolean {
        if (draftOrder != null) return false
        draftOrder = stored.toList()
        return true
    }
    fun finishDrag(cancelled: Boolean) {
        val result = draftOrder
        if (!cancelled && result != null && result != stored) save(result)
        draftOrder = null
    }
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        val narrow = maxWidth < 310.dp
        Column(Modifier.fillMaxWidth()) {
            Text("Deine Werkzeugleiste", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Text("Halte eine Taste oben oder eine Zeile unten gedrückt und ziehe sie an die gewünschte Stelle. Tippe auf einen Namen, um ihn zu ändern.",
                style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp, bottom = 14.dp))
            Surface(color = scheme.surfaceContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Vorschau der Werkzeugleiste" }) {
                val previewScroll = rememberScrollState()
                // Lambdas retain their current captures. Local function references compare equal
                // across compositions even when their captured saved order has changed.
                ShortcutReorderHost(selected, previewScroll, { beginDrag() }, { draftOrder = it }, { finishDrag(it) }) { drag ->
                    // Once picked up, only the reorder host scrolls. A normal swipe still scrolls the preview.
                    Row(Modifier.horizontalScroll(previewScroll, enabled = drag.draggedId == null).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        selected.forEachIndexed { index, id -> key(id) {
                            val action = keyboardShortcuts.first { it.id == id }
                            Box(drag.slotModifier(id)) {
                                Column(drag.contentModifier(id).width(54.dp)
                                    .then(if (drag.draggedId == id) Modifier.background(scheme.secondaryContainer, RoundedCornerShape(8.dp)) else Modifier)
                                    .padding(vertical = 8.dp).semantics(mergeDescendants = true) {
                                        contentDescription = "Vorschau: ${action.label}"
                                        stateDescription = "${index + 1} von ${selected.size}"
                                    }, horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(action.icon, null, Modifier.size(22.dp), tint = if (id in listOf("dictate", "translate")) scheme.primary else scheme.onSurface)
                                    if (presentation.showLabels) Text(presentation.label(action), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        } }
                        Icon(Icons.Default.MoreHoriz, "Weitere Werkzeuge", Modifier.padding(12.dp).size(22.dp))
                        }
                    }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Beschriftungen anzeigen", Modifier.weight(1f))
                Switch(presentation.showLabels, { shortcutPrefs(context).edit().putBoolean("show_labels", it).apply() })
            }
            Text("SICHTBARE TASTEN", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp).semantics { heading() })
            if (selected.isEmpty()) Text("Noch keine Tasten gewählt. Füge unten Funktionen hinzu.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
            ShortcutReorderHost(selected, onBegin = { beginDrag() }, onMove = { draftOrder = it }, onFinish = { finishDrag(it) }) { drag ->
              Column(Modifier.fillMaxWidth()) {
               selected.forEachIndexed { index, id -> key(id) {
                val action = keyboardShortcuts.first { it.id == id }
                @Composable fun Controls() {
                    IconButton(enabled = draftOrder == null && index > 0, onClick = { move(index, -1) }, modifier = Modifier.width(40.dp).height(48.dp)) { Icon(Icons.Default.KeyboardArrowUp, "${action.label} nach vorn") }
                    IconButton(enabled = draftOrder == null && index < selected.lastIndex, onClick = { move(index, 1) }, modifier = Modifier.width(40.dp).height(48.dp)) { Icon(Icons.Default.KeyboardArrowDown, "${action.label} nach hinten") }
                    IconButton(enabled = draftOrder == null, onClick = { save(selected - id) }, modifier = Modifier.width(40.dp).height(48.dp)) { Icon(Icons.Default.Close, "${action.label} entfernen", tint = scheme.onSurfaceVariant) }
                }
                Box(drag.slotModifier(id).fillMaxWidth()) {
                  Column(drag.contentModifier(id).fillMaxWidth()
                    .then(if (drag.draggedId == id) Modifier.background(scheme.secondaryContainer, RoundedCornerShape(8.dp)) else Modifier)
                    .semantics { contentDescription = "Reihenfolge: ${action.label}"; stateDescription = "${index + 1} von ${selected.size}" }) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.DragIndicator, null, Modifier.width(18.dp).height(20.dp), tint = scheme.onSurfaceVariant)
                        Icon(action.icon, null, Modifier.size(20.dp), tint = scheme.onSurface)
                        Column(Modifier.weight(1f).clickable(enabled = draftOrder == null) { naming = action; draftName = presentation.label(action) }.padding(start = 10.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)) {
                            Text(presentation.label(action), style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("Name ändern", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                        }
                        if (!narrow) Controls()
                    }
                    if (narrow) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { Controls() }
                    HorizontalDivider(color = scheme.outlineVariant, thickness = 0.5.dp)
                  }
                }
               } }
              }
            }
            val remaining = keyboardShortcuts.filter { it.id !in selected }
            if (remaining.isNotEmpty()) Text("WEITERE FUNKTIONEN", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 20.dp, bottom = 4.dp).semantics { heading() })
            remaining.forEachIndexed { index, action ->
                if (index > 0) HorizontalDivider(color = scheme.outlineVariant, thickness = 0.5.dp)
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button, onClickLabel = "hinzufügen") { save(selected + action.id) }.semantics(mergeDescendants = true) { contentDescription = "${action.label} hinzufügen" },
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(action.icon, null, Modifier.padding(start = 18.dp).size(20.dp), tint = scheme.onSurfaceVariant)
                    Text(action.label, Modifier.weight(1f).padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Default.Add, null, Modifier.padding(horizontal = 10.dp).size(22.dp), tint = scheme.primary)
                }
            }
            if (selected != defaultKeyboardShortcuts) TextButton(onClick = { save(defaultKeyboardShortcuts) }, modifier = Modifier.padding(top = 8.dp)) { Text("Standard wiederherstellen") }
        }
    }
    naming?.let { action ->
        AlertDialog(onDismissRequest = { naming = null }, title = { Text(action.label + " beschriften") },
            text = { OutlinedTextField(draftName, { draftName = it.take(18) }, singleLine = true, label = { Text("Kurzer Name") }) },
            confirmButton = { TextButton(onClick = { shortcutPrefs(context).edit().putString("label_" + action.id, draftName.trim()).apply(); naming = null }) { Text("Speichern") } },
            dismissButton = { TextButton(onClick = { naming = null }) { Text("Abbrechen") } })
    }

}
