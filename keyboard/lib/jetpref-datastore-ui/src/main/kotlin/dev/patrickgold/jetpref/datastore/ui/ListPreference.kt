/*
 * Copyright 2021 Patrick Goldinger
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

package dev.patrickgold.jetpref.datastore.ui

import android.annotation.SuppressLint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.patrickgold.jetpref.datastore.model.PreferenceDataEvaluatorScope
import dev.patrickgold.jetpref.material.ui.VokioChoiceField
import dev.patrickgold.jetpref.material.ui.vokioRowDivider
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.patrickgold.jetpref.datastore.model.PreferenceData
import dev.patrickgold.jetpref.datastore.model.PreferenceDataEvaluator
import dev.patrickgold.jetpref.datastore.model.observeAsState
import dev.patrickgold.jetpref.material.ui.JetPrefAlertDialog
import kotlinx.coroutines.launch

/**
 * Data class specifying a single list preference entry.
 *
 * @param V The type of the key, cannot be null.
 *
 * @property key The unique key of this entry, which is set as the value for the datastore model's
 *  corresponding [PreferenceData].
 * @property label The text which is used as the entry's list label.
 * @property labelComposer The composer for the [label]. Should return a composable which uses
 *  the passed description.
 * @property description Optional string explaining an entry's purpose or what it does.
 *  Passing a blank string indicates that no description should be shown.
 * @property descriptionComposer The composer for the [description]. Should return a composable
 *  which uses the passed description.
 * @property showDescriptionOnlyIfSelected True if the description should be shown only if the
 *  list entry is selected, false if it should be shown for all entries. This flag does nothing
 *  if the description is a blank string and not showing for this entry.
 *
 * @since 0.1.0
 */
data class ListPreferenceEntry<V : Any>(
    val key: V,
    val label: String,
    val labelComposer: @Composable (String) -> Unit,
    val description: String,
    val descriptionComposer: @Composable (String) -> Unit,
    val showDescriptionOnlyIfSelected: Boolean,
)

/**
 * Builder scope for creating a list of list preference entries.
 *
 * @param V The type of the entry keys.
 *
 * @since 0.1.0
 */
interface ListPreferenceEntriesScope<V : Any> {
    /**
     * Creates an entry without a description.
     *
     * @since 0.1.0
     */
    fun entry(
        key: V,
        label: String,
    )

    /**
     * Creates an entry with a label + description.
     *
     * @since 0.1.0
     */
    fun entry(
        key: V,
        label: String,
        description: String,
        showDescriptionOnlyIfSelected: Boolean = false,
    )

    /**
     * Creates an entry with a label + description and custom description composer.
     *
     * @since 0.1.0
     */
    fun entry(
        key: V,
        label: String,
        description: String,
        descriptionComposer: @Composable (String) -> Unit,
        showDescriptionOnlyIfSelected: Boolean = false,
    )

    /**
     * Creates an entry with a label + description and custom composers for both.
     *
     * @since 0.1.0
     */
    fun entry(
        key: V,
        label: String,
        labelComposer: @Composable (String) -> Unit,
        description: String,
        descriptionComposer: @Composable (String) -> Unit,
        showDescriptionOnlyIfSelected: Boolean = false,
    )
}

private class ListPreferenceEntriesScopeImpl<V : Any> : ListPreferenceEntriesScope<V> {
    private val entries = mutableListOf<ListPreferenceEntry<V>>()

    override fun entry(
        key: V,
        label: String,
    ) {
        entries.add(ListPreferenceEntry(key, label, { Text(it) }, "", { }, false))
    }

    override fun entry(
        key: V,
        label: String,
        description: String,
        showDescriptionOnlyIfSelected: Boolean,
    ) {
        entries.add(ListPreferenceEntry(key, label, { Text(it) }, description, { Text(it, style = MaterialTheme.typography.bodyMedium) }, showDescriptionOnlyIfSelected))
    }

    override fun entry(
        key: V,
        label: String,
        description: String,
        descriptionComposer: @Composable (String) -> Unit,
        showDescriptionOnlyIfSelected: Boolean,
    ) {
        entries.add(ListPreferenceEntry(key, label, { Text(it) }, description, descriptionComposer, showDescriptionOnlyIfSelected))
    }

    override fun entry(
        key: V,
        label: String,
        labelComposer: @Composable (String) -> Unit,
        description: String,
        descriptionComposer: @Composable (String) -> Unit,
        showDescriptionOnlyIfSelected: Boolean,
    ) {
        entries.add(ListPreferenceEntry(key, label, labelComposer, description, descriptionComposer, showDescriptionOnlyIfSelected))
    }

    fun build(): List<ListPreferenceEntry<V>> {
        return entries.toList()
    }
}

/**
 * List entries builder DSL for use with [ListPreference].
 *
 * @param V The type of the entry keys.
 * @param scope THe builder scope for the entries list.
 *
 * @return A list of [ListPreferenceEntry] items.
 *
 * @since 0.1.0
 */
@Composable
fun <V : Any> listPrefEntries(
    scope: @Composable ListPreferenceEntriesScope<V>.() -> Unit,
): List<ListPreferenceEntry<V>> {
    val builder = ListPreferenceEntriesScopeImpl<V>()
    scope(builder)
    return builder.build()
}

/**
 * Material list preference which allows the user to select a single entry from a list of entries. Optionally, a switch
 * preference can be provided to enable or disable the list preference's entries.
 *
 * @param listPref The [PreferenceData] for the list preference.
 * @param switchPref The [PreferenceData] for the switch preference. If null, no switch will be shown.
 * @param modifier Modifier to be applied to the underlying list item.
 * @param icon The [ImageVector] of the list entry.
 * @param iconSpaceReserved Whether the icon space should be reserved even if no icon is provided.
 * @param title The title of this preference, shown as the list item primary text (max 1 line).
 * @param summarySwitchDisabled The summary of this preference if the switch is disabled. If this is
 *  specified it will override the auto-generated summary. Shown as the list item secondary text (max 2 lines).
 * @param dialogStrings The dialog strings to use for this dialog. Defaults to the current dialog prefs set.
 * @param enabledIf Evaluator scope which allows to dynamically decide if this preference should be enabled (true) or
 *  disabled (false).
 * @param visibleIf Evaluator scope which allows to dynamically decide if this preference should be visible (true) or
 *  hidden (false).
 * @param entries The list of list preference entries.
 *
 * @since 0.1.0
 *
 * @see listPrefEntries
 */
@SuppressLint("ModifierParameter")
@Composable
fun <V : Any> ListPreference(
    listPref: PreferenceData<V>,
    switchPref: PreferenceData<Boolean>? = null,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconSpaceReserved: Boolean = LocalIconSpaceReserved.current,
    title: String,
    summarySwitchDisabled: String? = null,
    dialogStrings: DialogPrefStrings = LocalDefaultDialogPrefStrings.current,
    enabledIf: PreferenceDataEvaluator = { true },
    visibleIf: PreferenceDataEvaluator = { true },
    entries: List<ListPreferenceEntry<V>>,
) {
    val scope = rememberCoroutineScope()
    val listPrefValue by listPref.observeAsState()
    val switchPrefValue = switchPref?.observeAsState() // can't use delegate because nullable
    var isDialogOpen by remember { mutableStateOf(false) }

    if (!(LocalIsPrefVisible.current && visibleIf(PreferenceDataEvaluatorScope))) return
    val isEnabled = LocalIsPrefEnabled.current && enabledIf(PreferenceDataEvaluatorScope)
    val switchOn = switchPrefValue == null || switchPrefValue.value
    val currentLabel = entries.find { it.key == listPrefValue }?.label ?: "!! invalid !!"
    val fieldValue = if (switchOn || summarySwitchDisabled == null) currentLabel else summarySwitchDisabled

    // Vokio: title row with optional master switch, then a full-width outlined choice field.
    Column(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (isEnabled) 1f else 0.38f)
            .vokioRowDivider()
            .padding(vertical = 22.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            maybeJetIcon(imageVector = icon, iconSpaceReserved = iconSpaceReserved)?.let { leading ->
                Box(modifier = Modifier.padding(end = 16.dp)) { leading() }
            }
            Text(
                modifier = Modifier.weight(1f),
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 25.2.sp),
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (switchPref != null && switchPrefValue != null) {
                Switch(
                    modifier = Modifier
                        .padding(start = 16.dp)
                        .semantics { contentDescription = title },
                    checked = switchPrefValue.value,
                    onCheckedChange = { checked -> scope.launch { switchPref.set(checked) } },
                    enabled = isEnabled,
                )
            }
        }
        VokioChoiceField(
            modifier = Modifier.padding(top = 14.dp),
            value = fieldValue,
            enabled = isEnabled && switchOn,
            contentDescription = title,
            onClick = { isDialogOpen = true },
        )
    }

    if (isDialogOpen) {
        JetPrefAlertDialog(
            title = title,
            dismissLabel = dialogStrings.dismissLabel,
            onDismiss = {
                isDialogOpen = false
            },
            neutralLabel = dialogStrings.neutralLabel,
            onNeutral = {
                scope.launch {
                    listPref.reset()
                    switchPref?.reset()
                }
                isDialogOpen = false
            },
        ) {
            Column(modifier = Modifier.selectableGroup()) {
                for (entry in entries) {
                    val selected = entry.key == listPrefValue
                    val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = {
                                    scope.launch {
                                        listPref.set(entry.key)
                                    }
                                    isDialogOpen = false
                                },
                            )
                            .vokioRowDivider()
                            .padding(vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            CompositionLocalProvider(
                                LocalContentColor provides color,
                                LocalTextStyle provides MaterialTheme.typography.bodyLarge.copy(color = color, fontSize = 14.sp, lineHeight = 23.1.sp),
                            ) {
                                entry.labelComposer(entry.label)
                            }
                            if (!entry.showDescriptionOnlyIfSelected || selected) {
                                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                                    entry.descriptionComposer(entry.description)
                                }
                            }
                        }
                        Text(
                            modifier = Modifier.padding(start = 12.dp),
                            text = if (selected) "\u2713" else "",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        }
    }
}
