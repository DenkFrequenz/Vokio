package de.sascha.voice

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.ime.core.Subtype
import dev.patrickgold.florisboard.ime.core.SubtypePreset
import dev.patrickgold.florisboard.ime.keyboard.LayoutType
import dev.patrickgold.florisboard.keyboardManager
import dev.patrickgold.florisboard.subtypeManager
import dev.patrickgold.florisboard.lib.observeAsNonNullState
import java.util.Locale

private val languageChoices = listOf(
    "de-DE" to "Deutsch", "en-US" to "Englisch", "es-ES" to "Spanisch", "it-IT" to "Italienisch",
    "fr-FR" to "Französisch", "pt-PT" to "Portugiesisch",
    "pl-PL" to "Polnisch", "ru-RU" to "Russisch", "sv-SE" to "Schwedisch", "da-DK" to "Dänisch",
    "fi-FI" to "Finnisch", "nb-NO" to "Norwegisch",
)
private fun languageName(s: Subtype): String = s.primaryLocale.base.getDisplayLanguage(Locale.GERMAN)
    .replaceFirstChar { it.titlecase(Locale.GERMAN) }

/** Ordinary language selection deliberately does not navigate into extension package administration. */
@Composable internal fun KeyboardLanguagePreferences() {
    val context = LocalContext.current
    val keyboard by context.keyboardManager()
    val manager by context.subtypeManager()
    val presets by keyboard.resources.subtypePresets.observeAsNonNullState()
    val layouts by keyboard.resources.layouts.observeAsNonNullState()
    val configured by manager.subtypesFlow.collectAsState()
    val active by manager.activeSubtypeFlow.collectAsState()
    var add by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Subtype?>(null) }
    var deleting by remember { mutableStateOf<Subtype?>(null) }
    var pending by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val displayed = configured.ifEmpty { listOf(active) }
    fun preset(tag: String): SubtypePreset? = presets.firstOrNull { it.locale.languageTag().equals(tag, ignoreCase = true) }
        ?: presets.firstOrNull { it.locale.base.language == tag.substringBefore('-') }
        ?: if (tag == "nb-NO") presets.firstOrNull { it.locale.base.language == "no" } else null
    LaunchedEffect(configured, pending) {
        val target = pending?.let { tag -> configured.firstOrNull { it.primaryLocale.languageTag() == tag } }
        if (target != null) { manager.switchToSubtypeById(target.id); pending = null }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Wähle deine Schreibsprachen und ihre Tastenanordnung. Diktate werden weiterhin auf Deutsch erkannt.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        displayed.forEach { subtype ->
            val name = languageName(subtype)
            val layout = layouts[LayoutType.CHARACTERS]?.get(subtype.layoutMap.characters)?.label ?: "Standard"
            val isActive = subtype.id == active.id
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.padding(12.dp)) {
                    Row(Modifier.fillMaxWidth().clickable(role = Role.RadioButton) { manager.switchToSubtypeById(subtype.id) }
                        .semantics { selected = isActive }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = isActive, onClick = { manager.switchToSubtypeById(subtype.id) })
                        Column(Modifier.weight(1f).padding(start = 4.dp)) {
                            Text(name, style = MaterialTheme.typography.titleMedium)
                            Text(if (isActive) "$layout · Aktiv" else layout, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (configured.size > 1) IconButton(onClick = { deleting = subtype }) { Icon(Icons.Default.Close, "$name entfernen") }
                    }
                    TextButton(onClick = { editing = subtype }) { Text("Tastenanordnung ändern") }
                }
            }
        }
        OutlinedButton(onClick = { add = true; error = null }, enabled = pending == null, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Icon(Icons.Default.Add, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text("Sprache hinzufügen")
        }
        if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error)
        Text("Mit der Sprachtaste wechselst du beim Schreiben zwischen deinen Sprachen.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (add) AlertDialog(onDismissRequest = { add = false }, title = { Text("Sprache hinzufügen") }, text = {
        Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
            languageChoices.forEach { (tag, name) ->
                val candidate = preset(tag)
                val exists = candidate != null && displayed.any { it.primaryLocale.base.language == candidate.locale.base.language }
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(enabled = !exists && candidate != null) {
                    if (candidate != null) {
                        // Keep the implicit German default when the first extra language is added.
                        // One serialized write avoids losing either entry to concurrent preference updates.
                        val next = candidate.toSubtype().copy(id = System.currentTimeMillis())
                        manager.addSubtypeKeepingDefault(next)
                        pending = candidate.locale.languageTag(); add = false
                    }
                }.semantics(mergeDescendants = true) { contentDescription = if (exists) "$name bereits hinzugefügt" else "$name hinzufügen" }.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f), color = if (candidate == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                    if (exists) Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                    else if (candidate == null) Text("Nicht verfügbar", style = MaterialTheme.typography.labelSmall)
                    else Icon(Icons.Default.Add, null, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }, confirmButton = { TextButton(onClick = { add = false }) { Text("Schließen") } })
    editing?.let { subtype ->
        val candidates = layouts[LayoutType.CHARACTERS].orEmpty().filter { (id, _) ->
            id == subtype.layoutMap.characters || id == preset(subtype.primaryLocale.languageTag())?.preferred?.characters ||
                id.componentId in when (subtype.primaryLocale.base.language) {
                    "de" -> listOf("qwertz", "qwerty", "qwertz_plus", "qwertz_extended", "neo2")
                    "ru" -> listOf("russian", "russian_phonetic")
                    "fr" -> listOf("azerty", "qwerty")
                    else -> listOf("qwerty", "qwertz")
                }
        }
        AlertDialog(onDismissRequest = { editing = null }, title = { Text("${languageName(subtype)} · Tasten") }, text = {
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                candidates.forEach { (id, layout) ->
                    val chosen = id == subtype.layoutMap.characters
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.RadioButton) {
                        val updated = subtype.copy(layoutMap = subtype.layoutMap.copy(characters = id))
                        if (configured.isEmpty()) manager.addSubtype(updated) else manager.modifySubtypeWithSameId(updated)
                        editing = null
                    }.semantics { selected = chosen }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(chosen, null)
                        Text(layout.label, Modifier.weight(1f).padding(start = 8.dp))
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = { editing = null }) { Text("Schließen") } })
    }
    deleting?.let { subtype -> AlertDialog(onDismissRequest = { deleting = null }, title = { Text("${languageName(subtype)} entfernen?") },
        text = { Text("Du kannst die Sprache jederzeit wieder hinzufügen.") },
        confirmButton = { TextButton(onClick = { manager.removeSubtype(subtype); deleting = null }) { Text("Entfernen") } },
        dismissButton = { TextButton(onClick = { deleting = null }) { Text("Behalten") } }) }
}
