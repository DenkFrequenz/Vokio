package de.sascha.voice

import androidx.compose.ui.text.input.PlatformImeOptions
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.UUID

/** Same encrypted store as the standalone editor; expanding a settings row never launches an Activity. */
@Composable internal fun InlineTextShortcuts() {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var rules by remember { mutableStateOf(TextShortcuts.snapshot()) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var trigger by rememberSaveable { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("") }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var discard by rememberSaveable { mutableStateOf(false) }
    var originalTrigger by rememberSaveable { mutableStateOf("") }
    var originalText by rememberSaveable { mutableStateOf("") }
    var formError by rememberSaveable { mutableStateOf("") }
    fun close() {
        if (busy) return
        if (trigger != originalTrigger || text != originalText) discard = true else { editing = null; formError = "" }
    }
    fun edit(id: String, currentTrigger: String, currentText: String) {
        editing = id; trigger = currentTrigger; text = currentText; originalTrigger = currentTrigger; originalText = currentText; formError = ""
    }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) { TextShortcuts.load(context) { value, failure -> rules = value; error = failure; loaded = failure.isEmpty() } }
    fun save(entry: TextShortcutRules.Entry? = null, delete: String? = null, enabled: Boolean? = null) {
        busy = true
        TextShortcuts.save(context, entry, delete, enabled) { value, failure ->
            busy = false; rules = value
            // A failed save keeps the open draft and says so next to it.
            if (failure.isEmpty()) { error = ""; formError = ""; editing = null; deleting = false }
            else if (editing != null) { formError = failure; deleting = false } else error = failure
        }
    }
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Text("Tippe dein Kürzel und ein Leerzeichen – Vokio setzt den hinterlegten Text ein.", color = scheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 12.dp))
        if (error.isNotEmpty()) Text(error, color = scheme.error, modifier = Modifier.padding(bottom = 8.dp))
        if (!loaded) {
            if (error.isEmpty()) Text("Textkürzel werden geladen …", color = scheme.onSurfaceVariant)
            else OutlinedButton(onClick = { reload++ }, shape = MaterialTheme.shapes.small) { Text("Erneut laden") }
        } else {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Textkürzel automatisch ersetzen", Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.bodyLarge)
                Switch(rules.enabled, { save(enabled = it) }, enabled = !busy)
            }
            HorizontalDivider(color = scheme.outlineVariant, thickness = 0.5.dp)
            if (rules.entries.isEmpty()) Text("Noch keine Textkürzel. Lege eine Abkürzung und deinen Ersatztext an.", color = scheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp))
            rules.entries.forEach { entry ->
                Column(Modifier.fillMaxWidth().clickable(enabled = !busy, role = Role.Button, onClickLabel = "bearbeiten") { edit(entry.id, entry.trigger, entry.text) }
                    .semantics(mergeDescendants = true) { contentDescription = "Kürzel ${entry.trigger}: ${entry.text}" }.padding(vertical = 12.dp)) {
                    Text(entry.trigger, color = scheme.primary, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(entry.text, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                HorizontalDivider(color = scheme.outlineVariant, thickness = 0.5.dp)
            }
            OutlinedButton(enabled = !busy, onClick = { edit(UUID.randomUUID().toString(), "", "") }, shape = MaterialTheme.shapes.small,
                modifier = Modifier.padding(top = 14.dp).fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.Default.Add, null, Modifier.size(18.dp)); Text("Kürzel hinzufügen", Modifier.padding(start = 8.dp))
            }
        }
    }
    if (editing != null) {
        val existing = rules.entries.any { it.id == editing }
        AlertDialog(onDismissRequest = { close() }, title = { Text(if (existing) "Textkürzel bearbeiten" else "Neues Textkürzel") },
            text = { Column {
                OutlinedTextField(trigger, { if (it.length <= TextShortcutRules.MAX_TRIGGER) { trigger = it; formError = "" } }, label = { Text("Kürzel") }, singleLine = true, keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, platformImeOptions = PlatformImeOptions(TextShortcutRules.PRIVATE_OPTION)), enabled = !busy, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(text, { if (it.length <= TextShortcutRules.MAX_TEXT) { text = it; formError = "" } }, label = { Text("Ersatztext") }, minLines = 3, maxLines = 6, keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, platformImeOptions = PlatformImeOptions(TextShortcutRules.PRIVATE_OPTION)), enabled = !busy, modifier = Modifier.fillMaxWidth())
                if (formError.isNotEmpty()) Text(formError, color = scheme.error, modifier = Modifier.padding(top = 8.dp))
                if (existing) TextButton(enabled = !busy, onClick = { deleting = true }, colors = ButtonDefaults.textButtonColors(contentColor = scheme.error), modifier = Modifier.padding(top = 4.dp)) { Text("Kürzel löschen") }
            } }, confirmButton = { TextButton(enabled = !busy, onClick = {
                try { val entry = TextShortcutRules.Entry(editing!!, trigger, text); rules.put(entry); save(entry) }
                catch (invalid: IllegalArgumentException) { formError = invalid.message ?: "Bitte Eingaben prüfen." }
            }) { Text("Speichern") } }, dismissButton = { TextButton(enabled = !busy, onClick = { close() }) { Text("Abbrechen") } })
    }
    if (discard) AlertDialog(onDismissRequest = { discard = false }, title = { Text("Änderungen verwerfen?") },
        text = { Text("Der noch nicht gespeicherte Entwurf wird verworfen.") },
        confirmButton = { TextButton(onClick = { discard = false; editing = null; formError = "" }) { Text("Verwerfen") } },
        dismissButton = { TextButton(onClick = { discard = false }) { Text("Weiter bearbeiten") } })
    if (deleting) AlertDialog(onDismissRequest = { if (!busy) deleting = false }, title = { Text("Kürzel löschen?") }, text = { Text("Das Kürzel und sein Ersatztext werden entfernt.") },
        confirmButton = { TextButton(enabled = !busy, onClick = { save(delete = editing) }) { Text("Löschen") } },
        dismissButton = { TextButton(enabled = !busy, onClick = { deleting = false }) { Text("Behalten") } })
}
