/*
 * Copyright (C) 2021-2025 The FlorisBoard Contributors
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

package dev.patrickgold.florisboard.app.settings.localization

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.ime.core.SubtypePreset
import dev.patrickgold.florisboard.ime.keyboard.extCorePopupMapping
import dev.patrickgold.florisboard.lib.FlorisLocale
import dev.patrickgold.florisboard.lib.ext.ExtensionComponentName
import dev.patrickgold.jetpref.material.ui.VokioButton
import dev.patrickgold.jetpref.material.ui.VokioActionArrow
import dev.patrickgold.jetpref.material.ui.VokioChoiceField
import dev.patrickgold.jetpref.material.ui.VokioDialogButtonStyle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.LocalNavController
import dev.patrickgold.florisboard.app.Routes
import dev.patrickgold.florisboard.app.enumDisplayEntriesOf
import dev.patrickgold.florisboard.ime.core.DisplayLanguageNamesIn
import dev.patrickgold.florisboard.ime.core.Subtype
import dev.patrickgold.florisboard.ime.keyboard.LayoutType
import dev.patrickgold.florisboard.keyboardManager
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
import dev.patrickgold.florisboard.lib.observeAsNonNullState
import dev.patrickgold.florisboard.subtypeManager
import dev.patrickgold.jetpref.datastore.model.observeAsState
import dev.patrickgold.jetpref.datastore.ui.ListPreference
import dev.patrickgold.jetpref.datastore.ui.Preference
import dev.patrickgold.jetpref.datastore.ui.SwitchPreference
import dev.patrickgold.jetpref.material.ui.JetPrefAlertDialog
import dev.patrickgold.jetpref.material.ui.vokioRowDivider
import kotlinx.serialization.json.Json
import org.florisboard.lib.compose.stringRes

internal val SubtypeSaver = Saver<MutableState<Subtype?>, String>(
    save = {
        Json.encodeToString<Subtype?>(it.value)
    },
    restore = {
        mutableStateOf(Json.decodeFromString(it))
    },
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LocalizationScreen() = FlorisScreen {
    title = stringRes(R.string.settings__localization__title)
    previewFieldVisible = true
    iconSpaceReserved = false

    val navController = LocalNavController.current
    val context = LocalContext.current
    val keyboardManager by context.keyboardManager()
    val subtypeManager by context.subtypeManager()
    var chosenSubtypeToDelete: Subtype? by rememberSaveable(saver = SubtypeSaver) { mutableStateOf(null) }

    // Vokio modal language editor (accepted design: language + layout in a dialog). All values are
    // saveable so the draft survives rotation and a detour to the extended subtype route.
    var editorMode by rememberSaveable { mutableIntStateOf(EditorClosed) }
    var editorId by rememberSaveable { mutableLongStateOf(-1L) }
    var originalLocaleTag by rememberSaveable { mutableStateOf<String?>(null) }
    var originalLayout by rememberSaveable { mutableStateOf<String?>(null) }
    var draftLocaleTag by rememberSaveable { mutableStateOf<String?>(null) }
    var draftLayout by rememberSaveable { mutableStateOf<String?>(null) }
    var editorError by rememberSaveable { mutableStateOf<String?>(null) }
    var picker by rememberSaveable { mutableIntStateOf(PickerNone) }
    var pickerQuery by rememberSaveable { mutableStateOf("") }
    var resumeEditorMode by rememberSaveable { mutableIntStateOf(EditorClosed) }
    val subtypePresets by keyboardManager.resources.subtypePresets.observeAsNonNullState()
    val lifecycleOwner = LocalLifecycleOwner.current

    fun closeEditor() {
        editorMode = EditorClosed
        picker = PickerNone
        editorError = null
        draftLocaleTag = null
        draftLayout = null
        originalLocaleTag = null
        originalLayout = null
        editorId = -1L
    }
    fun presetFor(locale: FlorisLocale): SubtypePreset? =
        subtypePresets.find { it.locale == locale } ?: subtypeManager.getSubtypePresetForLocale(locale)
    fun openNew(prefill: Subtype?) {
        val locale = prefill?.primaryLocale ?: run {
            // Suggest the first system language that has a real preset; otherwise start empty.
            val system = context.resources.configuration.locales
            (0 until system.size()).map { FlorisLocale.from(system.get(it)) }
                .firstOrNull { loc -> subtypePresets.any { it.locale == loc } }
        }
        val layout = prefill?.layoutMap?.characters ?: locale?.let { presetFor(it)?.preferred?.characters }
        editorId = -1L
        originalLocaleTag = locale?.languageTag()
        originalLayout = layout?.toString()
        draftLocaleTag = originalLocaleTag
        draftLayout = originalLayout
        editorError = null
        picker = PickerNone
        editorMode = EditorNew
    }
    fun openEdit(subtype: Subtype) {
        editorId = subtype.id
        originalLocaleTag = subtype.primaryLocale.languageTag()
        originalLayout = subtype.layoutMap.characters.toString()
        draftLocaleTag = originalLocaleTag
        draftLayout = originalLayout
        editorError = null
        picker = PickerNone
        editorMode = EditorEdit
    }
    val draftDirty = draftLocaleTag != originalLocaleTag || draftLayout != originalLayout

    // Returning from the extended route reopens the modal only if it still holds unsaved choices.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && navController.currentBackStackEntry?.savedStateHandle?.remove<Boolean>("vokio_subtype_saved") == true) {
                resumeEditorMode = EditorClosed
                closeEditor()
            } else if (event == Lifecycle.Event.ON_RESUME && resumeEditorMode != EditorClosed) {
                val mode = resumeEditorMode
                resumeEditorMode = EditorClosed
                if (mode == EditorEdit) {
                    val stored = subtypeManager.getSubtypeById(editorId)
                    if (stored == null) {
                        closeEditor()
                        return@LifecycleEventObserver
                    }
                    // Re-base on the stored state; keep only the choices the user changed here.
                    val storedLocale = stored.primaryLocale.languageTag()
                    val storedLayout = stored.layoutMap.characters.toString()
                    if (draftLocaleTag == originalLocaleTag) draftLocaleTag = storedLocale
                    if (draftLayout == originalLayout) draftLayout = storedLayout
                    originalLocaleTag = storedLocale
                    originalLayout = storedLayout
                }
                editorMode = mode
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    content {
        // Vokio order from the accepted design: the real languages/layouts first, then the flat
        // add action, then the display options. No section heading above the language list.
        val subtypes by subtypeManager.subtypesFlow.collectAsState()
        val activeSubtype by subtypeManager.activeSubtypeFlow.collectAsState()
        val layouts by keyboardManager.resources.layouts.observeAsNonNullState()
        val displayLanguageNamesIn by prefs.localization.displayLanguageNamesIn.observeAsState()

        fun Subtype.languageName(): String = when (displayLanguageNamesIn) {
            DisplayLanguageNamesIn.SYSTEM_LOCALE -> primaryLocale.displayName()
            DisplayLanguageNamesIn.NATIVE_LOCALE -> primaryLocale.displayName(primaryLocale)
        }
        fun Subtype.layoutName(): String =
            layouts[LayoutType.CHARACTERS]?.get(layoutMap.characters)?.label ?: layoutMap.characters.componentId

        if (subtypes.isEmpty()) {
            // No own subtype configured: the keyboard really uses SubtypeManager's active fallback
            // (Subtype.DEFAULT). Tapping creates an actual editable entry from this fallback.
            SubtypeRow(
                language = activeSubtype.languageName(),
                layout = activeSubtype.layoutName(),
                note = "Standardlayout · aktiv, solange keine eigene Sprache angelegt ist. Tippen, um daraus eine eigene Sprache anzulegen.",
                onClick = { openNew(prefill = activeSubtype) },
                onLongClick = null,
            )
        } else {
            for (subtype in subtypes) {
                SubtypeRow(
                    language = subtype.languageName(),
                    layout = subtype.layoutName(),
                    note = if (subtypes.size > 1 && subtype.id == activeSubtype.id) "Aktiv" else null,
                    onClick = { openEdit(subtype) },
                    onLongClick = { chosenSubtypeToDelete = subtype },
                )
            }
        }
        // Flat action row (Preference with onClick carries the accent arrow).
        Preference(
            title = stringRes(R.string.settings__localization__subtype_add_title),
            onClick = { openNew(prefill = null) },
        )

        ListPreference(
            prefs.localization.displayLanguageNamesIn,
            title = stringRes(R.string.settings__localization__display_language_names_in__label),
            entries = enumDisplayEntriesOf(DisplayLanguageNamesIn::class),
        )
        SwitchPreference(
            prefs.localization.displayKeyboardLabelsInSubtypeLanguage,
            title = stringRes(R.string.settings__localization__display_keyboard_labels_in_subtype_language),
        )
        Preference(
            title = stringRes(R.string.settings__localization__language_pack_title),
            summary = stringRes(R.string.settings__localization__language_pack_summary),
            onClick = {
                navController.navigate(Routes.Settings.LanguagePackManager(LanguagePackManagerScreenAction.MANAGE))
            },
        )
    }

    if (editorMode != EditorClosed) {
        val layouts by keyboardManager.resources.layouts.observeAsNonNullState()
        val subtypes by subtypeManager.subtypesFlow.collectAsState()
        val appPrefs by FlorisPreferenceStore
        val displayLanguageNamesIn by appPrefs.localization.displayLanguageNamesIn.observeAsState()
        val characterLayouts = layouts[LayoutType.CHARACTERS].orEmpty()
        fun localeName(locale: FlorisLocale) = when (displayLanguageNamesIn) {
            DisplayLanguageNamesIn.SYSTEM_LOCALE -> locale.displayName()
            DisplayLanguageNamesIn.NATIVE_LOCALE -> locale.displayName(locale)
        }
        val draftLocale = draftLocaleTag?.let { FlorisLocale.fromTag(it) }
        val draftLayoutName = draftLayout?.let { runCatching { ExtensionComponentName.from(it) }.getOrNull() }
        val selectPlaceholder = stringRes(R.string.settings__localization__subtype_select_placeholder)
        val isNew = editorMode == EditorNew

        fun save() {
            if (editorMode == EditorClosed) return
            editorError = null
            val locale = draftLocale
            val layout = draftLayoutName
            if (locale == null || layout == null || characterLayouts[layout] == null) {
                editorError = context.getString(R.string.settings__localization__subtype_error_fields_no_value)
                return
            }
            if (isNew) {
                val preset = presetFor(locale)
                if (preset == null) {
                    editorError = "Für diese Sprache gibt es keine Vorlage. Lege sie über „Weitere Einstellungen“ an."
                    return
                }
                val subtype = preset.toSubtype().copy(
                    primaryLocale = locale,
                    layoutMap = preset.preferred.copy(characters = layout),
                )
                if (!subtypeManager.addSubtype(subtype)) {
                    editorError = context.getString(R.string.settings__localization__subtype_error_already_exists)
                    return
                }
                closeEditor()
            } else {
                val stored = subtypeManager.getSubtypeById(editorId)
                if (stored == null) {
                    editorError = "Diese Sprache ist nicht mehr vorhanden."
                    return
                }
                var updated = stored
                if (draftLocaleTag != originalLocaleTag) {
                    // Same rule as the extended editor: a new language takes its preset popup mapping.
                    updated = updated.copy(
                        primaryLocale = locale,
                        popupMapping = presetFor(locale)?.popupMapping ?: extCorePopupMapping("default"),
                    )
                }
                if (draftLayout != originalLayout) {
                    updated = updated.copy(layoutMap = updated.layoutMap.copy(characters = layout))
                }
                if (updated != stored) {
                    if (subtypes.any { it.id != stored.id && it.equalsExcludingId(updated) }) {
                        editorError = context.getString(R.string.settings__localization__subtype_error_already_exists)
                        return
                    }
                    subtypeManager.modifySubtypeWithSameId(updated)
                }
                closeEditor()
            }
        }

        fun openAdvancedEditor() {
            // Pass the actual draft to the full editor without persisting it. Cancel returns to
            // this modal; a successful full-editor save signals completion through savedStateHandle.
            val current = if (isNew) draftLocale?.let { presetFor(it)?.toSubtype() }
                else subtypeManager.getSubtypeById(editorId)
            val handoff = if (current != null && draftLocale != null && draftLayoutName != null) {
                current.copy(
                    primaryLocale = draftLocale,
                    popupMapping = if (draftLocaleTag != originalLocaleTag) presetFor(draftLocale)?.popupMapping ?: extCorePopupMapping("default") else current.popupMapping,
                    layoutMap = current.layoutMap.copy(characters = draftLayoutName),
                )
            } else null
            if (handoff != null) navController.currentBackStackEntry?.savedStateHandle?.set("vokio_subtype_draft", Json.encodeToString<Subtype>(handoff))
            resumeEditorMode = if (handoff != null || draftDirty) editorMode else EditorClosed
            val target = if (isNew) Routes.Settings.SubtypeAdd else Routes.Settings.SubtypeEdit(editorId)
            if (resumeEditorMode == EditorClosed) closeEditor() else { editorMode = EditorClosed; picker = PickerNone }
            navController.navigate(target)
        }

        JetPrefAlertDialog(
            title = if (isNew) "Sprache hinzufügen" else "Sprache & Layout",
            confirmLabel = "Speichern",
            confirmEnabled = draftLocale != null && draftLayoutName != null,
            onConfirm = { save() },
            dismissLabel = "Abbrechen",
            onDismiss = { closeEditor() },
        ) {
            Column {
                Text(
                    text = stringRes(R.string.settings__localization__subtype_locale),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                VokioChoiceField(
                    modifier = Modifier.padding(top = 8.dp),
                    value = draftLocale?.let { localeName(it) } ?: selectPlaceholder,
                    enabled = true,
                    contentDescription = stringRes(R.string.settings__localization__subtype_locale),
                    onClick = { pickerQuery = ""; picker = PickerLocale },
                )
                Text(
                    modifier = Modifier.padding(top = 20.dp),
                    text = stringRes(R.string.settings__localization__subtype_characters_layout),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                VokioChoiceField(
                    modifier = Modifier.padding(top = 8.dp),
                    value = draftLayoutName?.let { characterLayouts[it]?.label ?: it.componentId } ?: selectPlaceholder,
                    enabled = true,
                    contentDescription = stringRes(R.string.settings__localization__subtype_characters_layout),
                    onClick = { picker = PickerLayout },
                )
                Text(
                    modifier = Modifier.padding(top = 16.dp),
                    text = "Symbole, Ziffern und Vorschläge kannst du unter „Weitere Einstellungen“ anpassen.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                        .heightIn(min = 48.dp).vokioRowDivider()
                        .clickable(role = Role.Button) { openAdvancedEditor() },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Weitere Einstellungen", modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface)
                    VokioActionArrow()
                }
                editorError?.let { message ->
                    Text(
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .semantics { liveRegion = LiveRegionMode.Assertive },
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (!isNew) {
                    VokioButton(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 20.dp),
                        label = "Sprache & Layout entfernen",
                        style = VokioDialogButtonStyle.Destructive,
                        onClick = {
                            val stored = subtypeManager.getSubtypeById(editorId)
                            closeEditor()
                            chosenSubtypeToDelete = stored
                        },
                    )
                }
            }
        }

        if (picker == PickerLocale) {
            val locales = remember(subtypePresets, draftLocaleTag) {
                (subtypePresets.map { it.locale } + listOfNotNull(draftLocale)).distinctBy { it.languageTag() }
            }
            val term = pickerQuery.trim().lowercase()
            val shown = locales
                .filter { loc ->
                    term.isEmpty() || localeName(loc).lowercase().contains(term) ||
                        loc.displayName(loc).lowercase().contains(term) || loc.languageTag().lowercase().startsWith(term)
                }
                .sortedBy { localeName(it).lowercase() }
            JetPrefAlertDialog(
                title = stringRes(R.string.settings__localization__subtype_select_locale),
                dismissLabel = "Abbrechen",
                onDismiss = { picker = PickerNone },
            ) {
                Column(modifier = Modifier.selectableGroup()) {
                    OutlinedTextField(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        value = pickerQuery,
                        onValueChange = { pickerQuery = it },
                        placeholder = { Text(stringRes(R.string.settings__localization__subtype_search_locale_placeholder)) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        ),
                    )
                    if (shown.isEmpty()) {
                        Text(
                            modifier = Modifier.padding(vertical = 12.dp),
                            text = stringRes(R.string.settings__localization__subtype_search_locale_not_found, "search_term" to pickerQuery),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    for (loc in shown) {
                        OptionRow(
                            label = localeName(loc),
                            selected = loc.languageTag() == draftLocaleTag,
                            onClick = {
                                val tag = loc.languageTag()
                                if (tag != draftLocaleTag) {
                                    draftLocaleTag = tag
                                    // New entries start from the language's real preset layout.
                                    if (isNew) presetFor(loc)?.preferred?.characters?.let { draftLayout = it.toString() }
                                }
                                editorError = null
                                picker = PickerNone
                            },
                        )
                    }
                }
            }
        }
        if (picker == PickerLayout) {
            val options = characterLayouts.entries.sortedBy { it.value.label.lowercase() }
            JetPrefAlertDialog(
                title = stringRes(R.string.settings__localization__subtype_characters_layout),
                dismissLabel = "Abbrechen",
                onDismiss = { picker = PickerNone },
            ) {
                Column(modifier = Modifier.selectableGroup()) {
                    for ((name, component) in options) {
                        OptionRow(
                            label = component.label,
                            selected = name == draftLayoutName,
                            onClick = {
                                draftLayout = name.toString()
                                editorError = null
                                picker = PickerNone
                            },
                        )
                    }
                }
            }
        }
    }

    DeleteSubtypeConfirmationDialog(
        subtypeToDelete = chosenSubtypeToDelete,
        onDismiss = {
            chosenSubtypeToDelete = null
        },
        onConfirm = {
            chosenSubtypeToDelete?.let { subtypeManager.removeSubtype(subtypeToRemove = it) }
            chosenSubtypeToDelete = null
        }
    )

}

private const val EditorClosed = 0
private const val EditorNew = 1
private const val EditorEdit = 2
private const val PickerNone = 0
private const val PickerLocale = 1
private const val PickerLayout = 2

/** Option row of the Vokio selection dialogs: label, accent and check mark when selected. */
@Composable
private fun OptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .vokioRowDivider()
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(modifier = Modifier.weight(1f), text = label, style = MaterialTheme.typography.bodyLarge, color = color)
        Text(
            modifier = Modifier.padding(start = 12.dp),
            text = if (selected) "\u2713" else "",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/**
 * Language/layout entry as in the accepted design: language name large in the accent colour,
 * layout name muted below with the arrow. Tap edits, long-press offers deletion.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SubtypeRow(
    language: String,
    layout: String,
    note: String?,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)?,
) {
    val colorScheme = MaterialTheme.colorScheme
    val description = listOfNotNull(language, layout, note).joinToString(", ")
    val interaction = if (onClick != null) {
        Modifier.combinedClickable(
            role = Role.Button,
            onClickLabel = "Bearbeiten",
            onLongClickLabel = if (onLongClick != null) "Löschen" else null,
            onLongClick = onLongClick,
            onClick = onClick,
        )
    } else {
        Modifier
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .then(interaction)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .vokioRowDivider()
            .padding(vertical = 22.dp),
    ) {
        Text(
            modifier = Modifier.clearAndSetSemantics { },
            text = language,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            color = colorScheme.primary,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
                .clearAndSetSemantics { },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                modifier = Modifier.weight(1f),
                text = layout,
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
            )
            if (onClick != null) {
                VokioActionArrow(modifier = Modifier.padding(start = 16.dp))
            }
        }
        if (note != null) {
            Text(
                modifier = Modifier
                    .padding(top = 6.dp)
                    .clearAndSetSemantics { },
                text = note,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun DeleteSubtypeConfirmationDialog(
    subtypeToDelete: Subtype?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
)   {
    subtypeToDelete?.let {
        JetPrefAlertDialog(
            title = stringRes(R.string.settings__localization__subtype_delete_confirmation_title),
            confirmLabel = "Löschen",
            confirmColors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            dismissLabel = stringRes(R.string.action__cancel),
            onDismiss = onDismiss,
            onConfirm = onConfirm,
            ) {
                Text(stringRes(R.string.settings__localization__subtype_delete_confirmation_warning))
            }
    }
}
