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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import dev.patrickgold.jetpref.datastore.model.PreferenceDataEvaluatorScope
import dev.patrickgold.jetpref.material.ui.vokioRowDivider
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.patrickgold.jetpref.datastore.model.PreferenceData
import dev.patrickgold.jetpref.datastore.model.PreferenceDataEvaluator
import dev.patrickgold.jetpref.datastore.model.observeAsState
import kotlinx.coroutines.launch
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.roundToLong

// Vokio: the accepted settings design shows ranges directly on the page instead of in a dialog.
// The public DialogSliderPreference API is unchanged; values are previewed while dragging and
// written once when the drag or an accessibility/keyboard adjustment finishes.

private fun snapToStep(raw: Float, min: Float, max: Float, step: Float): Float {
    val snapped = min + round((raw - min) / step) * step
    return snapped.coerceIn(min, max)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <V> InlineRangeSlider(
    pref: PreferenceData<V>,
    label: String?,
    accessibilityLabel: String,
    valueLabel: @Composable (V) -> String,
    min: V,
    max: V,
    stepIncrement: V,
    enabled: Boolean,
    onPreviewSelectedValue: (V) -> Unit,
    convertToV: (Float) -> V,
) where V : Number, V : Comparable<V> {
    val scope = rememberCoroutineScope()
    val prefValue by pref.observeAsState()
    var dragValue by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(enabled) { if (!enabled) dragValue = null }
    val minF = min.toFloat()
    val maxF = max.toFloat()
    val stepF = stepIncrement.toFloat()
    val shown = (dragValue ?: prefValue.toFloat()).coerceIn(minF, maxF)
    val shownLabel = valueLabel(convertToV(shown))
    Column {
        if (label != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .clearAndSetSemantics { },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(shownLabel, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
        val activeTrack = MaterialTheme.colorScheme.primary
        val inactiveTrack = MaterialTheme.colorScheme.outlineVariant
        Slider(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .semantics {
                    contentDescription = accessibilityLabel
                    stateDescription = shownLabel
                },
            value = shown,
            valueRange = minF..maxF,
            steps = (((maxF - minF) / stepF).roundToInt() - 1).coerceAtLeast(0),
            enabled = enabled,
            onValueChange = { dragValue = snapToStep(it, minF, maxF, stepF) },
            onValueChangeFinished = {
                val selected = dragValue
                if (selected != null) {
                    val newValue = convertToV(selected)
                    onPreviewSelectedValue(newValue)
                    scope.launch {
                        if (newValue != pref.get()) pref.set(newValue)
                        if (dragValue == selected) dragValue = null
                    }
                }
            },
            thumb = { Box(Modifier.size(16.dp).background(activeTrack, CircleShape)) },
            track = { state ->
                Canvas(Modifier.fillMaxWidth().height(6.dp)) {
                    val fraction = ((state.value - minF) / (maxF - minF)).coerceIn(0f, 1f)
                    drawRoundRect(inactiveTrack, cornerRadius = CornerRadius(size.height / 2))
                    drawRoundRect(activeTrack, size = Size(size.width * fraction, size.height), cornerRadius = CornerRadius(size.height / 2))
                }
            },
            colors = customSliderDialogColors(),
        )
    }
}

@Composable
private fun InlineRangeHeader(
    icon: ImageVector?,
    iconSpaceReserved: Boolean,
    title: String,
    value: String?,
) {
    Row(
        modifier = Modifier.clearAndSetSemantics { },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        maybeJetIcon(imageVector = icon, iconSpaceReserved = iconSpaceReserved)?.let { leading ->
            Box(modifier = Modifier.padding(end = 16.dp)) { leading() }
        }
        Text(
            modifier = Modifier.weight(1f),
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (value != null) {
            Text(
                modifier = Modifier.padding(start = 16.dp),
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun InlineResetAction(
    visible: Boolean,
    label: String?,
    enabled: Boolean,
    onReset: () -> Unit,
) {
    if (!visible || label.isNullOrBlank()) return
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Text(
            modifier = Modifier
                .clickable(enabled = enabled, role = Role.Button, onClick = onReset)
                .padding(vertical = 8.dp, horizontal = 4.dp),
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@ExperimentalJetPrefDatastoreUi
@Composable
internal fun <V> DialogSliderPreference(
    pref: PreferenceData<V>,
    modifier: Modifier,
    icon: ImageVector? = null,
    iconSpaceReserved: Boolean,
    title: String,
    valueLabel: @Composable (V) -> String,
    summary: @Composable (V) -> String,
    min: V,
    max: V,
    stepIncrement: V,
    onPreviewSelectedValue: (V) -> Unit,
    dialogStrings: DialogPrefStrings,
    enabledIf: PreferenceDataEvaluator,
    visibleIf: PreferenceDataEvaluator,
    convertToV: (Float) -> V,
) where V : Number, V : Comparable<V> {
    require(stepIncrement > convertToV(0f)) { "Step increment must be greater than 0!" }
    require(max > min) { "Maximum value ($max) must be greater than minimum value ($min)!" }

    val scope = rememberCoroutineScope()
    val prefValue by pref.observeAsState()
    if (!(LocalIsPrefVisible.current && visibleIf(PreferenceDataEvaluatorScope))) return
    val isEnabled = LocalIsPrefEnabled.current && enabledIf(PreferenceDataEvaluatorScope)
    val currentLabel = valueLabel(prefValue)
    val summaryText = summary(prefValue)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (isEnabled) 1f else 0.38f)
            .vokioRowDivider()
            .padding(vertical = 18.dp),
    ) {
        InlineRangeHeader(icon, iconSpaceReserved, title, null)
        if (summaryText.isNotBlank() && summaryText != currentLabel) {
            Text(
                modifier = Modifier.padding(top = 6.dp),
                text = summaryText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        InlineRangeSlider(
            pref = pref,
            label = "",
            accessibilityLabel = title,
            valueLabel = valueLabel,
            min = min,
            max = max,
            stepIncrement = stepIncrement,
            enabled = isEnabled,
            onPreviewSelectedValue = onPreviewSelectedValue,
            convertToV = convertToV,
        )
        InlineResetAction(
            visible = prefValue != pref.default,
            label = dialogStrings.neutralLabel,
            enabled = isEnabled,
            onReset = { scope.launch { pref.reset() } },
        )
    }
}

@ExperimentalJetPrefDatastoreUi
@Composable
internal fun <V> DialogSliderPreference(
    primaryPref: PreferenceData<V>,
    secondaryPref: PreferenceData<V>,
    modifier: Modifier,
    icon: ImageVector? = null,
    iconSpaceReserved: Boolean,
    title: String,
    primaryLabel: String,
    secondaryLabel: String,
    valueLabel: @Composable (V) -> String,
    summary: @Composable (V, V) -> String,
    min: V,
    max: V,
    stepIncrement: V,
    onPreviewSelectedPrimaryValue: (V) -> Unit,
    onPreviewSelectedSecondaryValue: (V) -> Unit,
    dialogStrings: DialogPrefStrings,
    enabledIf: PreferenceDataEvaluator,
    visibleIf: PreferenceDataEvaluator,
    convertToV: (Float) -> V,
) where V : Number, V : Comparable<V> {
    require(stepIncrement > convertToV(0f)) { "Step increment must be greater than 0!" }
    require(max > min) { "Maximum value ($max) must be greater than minimum value ($min)!" }

    val scope = rememberCoroutineScope()
    val primaryPrefValue by primaryPref.observeAsState()
    val secondaryPrefValue by secondaryPref.observeAsState()
    if (!(LocalIsPrefVisible.current && visibleIf(PreferenceDataEvaluatorScope))) return
    val isEnabled = LocalIsPrefEnabled.current && enabledIf(PreferenceDataEvaluatorScope)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (isEnabled) 1f else 0.38f)
            .vokioRowDivider()
            .padding(vertical = 18.dp),
    ) {
        InlineRangeHeader(icon, iconSpaceReserved, title, null)
        InlineRangeSlider(
            pref = primaryPref,
            label = primaryLabel,
            accessibilityLabel = "$title $primaryLabel",
            valueLabel = valueLabel,
            min = min,
            max = max,
            stepIncrement = stepIncrement,
            enabled = isEnabled,
            onPreviewSelectedValue = onPreviewSelectedPrimaryValue,
            convertToV = convertToV,
        )
        InlineRangeSlider(
            pref = secondaryPref,
            label = secondaryLabel,
            accessibilityLabel = "$title $secondaryLabel",
            valueLabel = valueLabel,
            min = min,
            max = max,
            stepIncrement = stepIncrement,
            enabled = isEnabled,
            onPreviewSelectedValue = onPreviewSelectedSecondaryValue,
            convertToV = convertToV,
        )
        InlineResetAction(
            visible = primaryPrefValue != primaryPref.default || secondaryPrefValue != secondaryPref.default,
            label = dialogStrings.neutralLabel,
            enabled = isEnabled,
            onReset = { scope.launch { primaryPref.reset(); secondaryPref.reset() } },
        )
    }
}

@Composable
private fun customSliderDialogColors(): SliderColors {
    return SliderDefaults.colors(
        thumbColor = MaterialTheme.colorScheme.primary,
        activeTrackColor = MaterialTheme.colorScheme.primary,
        activeTickColor = Color.Transparent,
        inactiveTrackColor = MaterialTheme.colorScheme.primaryContainer,
        inactiveTickColor = Color.Transparent,
        disabledActiveTickColor = Color.Transparent,
        disabledInactiveTickColor = Color.Transparent,
    )
}

/**
 * Material preference which provides a dialog with a slider for choosing a value.
 *
 * @param pref The integer preference data entry from the datastore.
 * @param modifier Modifier to be applied to the underlying list item.
 * @param icon The [ImageVector] of the list entry.
 * @param iconSpaceReserved If the space at the start of the list item should be reserved (blank
 *  space) if no icon ID is provided.
 * @param title The title of this preference, shown as the list item primary text (max 1 line).
 * @param valueLabel The label of the value, used to add a unit to a value or to display a different text for special
 *  value (e.g. -1 -> System default).
 * @param summary The summary of this preference, shown as the list item secondary text (max 2 lines). Defaults to
 *  [valueLabel].
 * @param min The minimum value allowed on the slider. Must be smaller than [max].
 * @param max The maximum value allowed on the slider. Must be greater than [min].
 * @param stepIncrement The step increment for the slider. Must be greater than 0.
 * @param onPreviewSelectedValue Optional callback which gets invoked when the slider drag movement is finished. This
 *  allows to preview the effect of the selected value. This value should not be stored, the actual selected new value
 *  will be written to the preference once the user confirms it.
 * @param dialogStrings The dialog strings to use for this dialog. Defaults to the current dialog prefs set.
 * @param enabledIf Evaluator scope which allows to dynamically decide if this preference should be
 *  enabled (true) or disabled (false).
 * @param visibleIf Evaluator scope which allows to dynamically decide if this preference should be
 *  visible (true) or hidden (false).
 *
 * @since 0.1.0
 */
@ExperimentalJetPrefDatastoreUi
@Composable
fun DialogSliderPreference(
    pref: PreferenceData<Int>,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconSpaceReserved: Boolean = LocalIconSpaceReserved.current,
    title: String,
    valueLabel: @Composable (Int) -> String = { it.toString() },
    summary: @Composable (Int) -> String = valueLabel,
    min: Int,
    max: Int,
    stepIncrement: Int,
    onPreviewSelectedValue: (Int) -> Unit = { },
    dialogStrings: DialogPrefStrings = LocalDefaultDialogPrefStrings.current,
    enabledIf: PreferenceDataEvaluator = { true },
    visibleIf: PreferenceDataEvaluator = { true },
) {
    DialogSliderPreference(
        pref, modifier, icon, iconSpaceReserved, title, valueLabel, summary, min, max,
        stepIncrement, onPreviewSelectedValue, dialogStrings, enabledIf, visibleIf,
    ) {
        try {
            it.roundToInt()
        } catch (_: IllegalArgumentException) {
            it.toInt()
        }
    }
}

/**
 * Material preference which provides a dialog with two sliders for choosing two values at once.
 *
 * @param primaryPref The primary integer preference data entry from the datastore.
 * @param secondaryPref The secondary integer preference data entry from the datastore.
 * @param modifier Modifier to be applied to the underlying list item.
 * @param icon The [ImageVector] of the list entry.
 * @param iconSpaceReserved If the space at the start of the list item should be reserved (blank
 *  space) if no icon ID is provided.
 * @param title The title of this preference, shown as the list item primary text (max 1 line).
 * @param primaryLabel The label to display above the primary slider in the dialog.
 * @param secondaryLabel The label to display above the secondary slider in the dialog.
 * @param valueLabel The label of the value, used to add a unit to a value or to display a different text for special
 *  value (e.g. -1 -> System default).
 * @param summary The summary of this preference, shown as the list item secondary text (max 2 lines). Defaults to
 *  [valueLabel] / [valueLabel].
 * @param min The minimum value allowed on the slider. Must be smaller than [max].
 * @param max The maximum value allowed on the slider. Must be greater than [min].
 * @param stepIncrement The step increment for the slider. Must be greater than 0.
 * @param onPreviewSelectedPrimaryValue Optional callback which gets invoked when the primary slider drag movement is
 *  finished. This allows to preview the effect of the selected primary value. This value should not be stored, the
 *  actual selected new primary value will be written to the preference once the user confirms it.
 * @param onPreviewSelectedSecondaryValue Optional callback which gets invoked when the secondary slider drag movement
 *  is finished. This allows to preview the effect of the selected secondary value. This value should not be stored, the
 *  actual selected new secondary value will be written to the preference once the user confirms it.
 * @param dialogStrings The dialog strings to use for this dialog. Defaults to the current dialog prefs set.
 * @param enabledIf Evaluator scope which allows to dynamically decide if this preference should be
 *  enabled (true) or disabled (false).
 * @param visibleIf Evaluator scope which allows to dynamically decide if this preference should be
 *  visible (true) or hidden (false).
 *
 * @since 0.1.0
 */
@ExperimentalJetPrefDatastoreUi
@Composable
fun DialogSliderPreference(
    primaryPref: PreferenceData<Int>,
    secondaryPref: PreferenceData<Int>,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconSpaceReserved: Boolean = LocalIconSpaceReserved.current,
    title: String,
    primaryLabel: String,
    secondaryLabel: String,
    valueLabel: @Composable (Int) -> String = { it.toString() },
    summary: @Composable (Int, Int) -> String = { p, s -> "${valueLabel(p)} / ${valueLabel(s)}" },
    min: Int,
    max: Int,
    stepIncrement: Int,
    onPreviewSelectedPrimaryValue: (Int) -> Unit = { },
    onPreviewSelectedSecondaryValue: (Int) -> Unit = { },
    dialogStrings: DialogPrefStrings = LocalDefaultDialogPrefStrings.current,
    enabledIf: PreferenceDataEvaluator = { true },
    visibleIf: PreferenceDataEvaluator = { true },
) {
    DialogSliderPreference(
        primaryPref, secondaryPref, modifier, icon, iconSpaceReserved, title, primaryLabel,
        secondaryLabel, valueLabel, summary, min, max, stepIncrement, onPreviewSelectedPrimaryValue,
        onPreviewSelectedSecondaryValue, dialogStrings, enabledIf, visibleIf,
    ) {
        try {
            it.roundToInt()
        } catch (_: IllegalArgumentException) {
            it.toInt()
        }
    }
}

/**
 * Material preference which provides a dialog with a slider for choosing a value.
 *
 * @param pref The long preference data entry from the datastore.
 * @param modifier Modifier to be applied to the underlying list item.
 * @param icon The [ImageVector] of the list entry.
 * @param iconSpaceReserved If the space at the start of the list item should be reserved (blank
 *  space) if no icon ID is provided.
 * @param title The title of this preference, shown as the list item primary text (max 1 line).
 * @param valueLabel The label of the value, used to add a unit to a value or to display a different text for special
 *  value (e.g. -1 -> System default).
 * @param summary The summary of this preference, shown as the list item secondary text (max 2 lines). Defaults to
 *  [valueLabel].
 * @param min The minimum value allowed on the slider. Must be smaller than [max].
 * @param max The maximum value allowed on the slider. Must be greater than [min].
 * @param stepIncrement The step increment for the slider. Must be greater than 0.
 * @param onPreviewSelectedValue Optional callback which gets invoked when the slider drag movement is finished. This
 *  allows to preview the effect of the selected value. This value should not be stored, the actual selected new value
 *  will be written to the preference once the user confirms it.
 * @param dialogStrings The dialog strings to use for this dialog. Defaults to the current dialog prefs set.
 * @param enabledIf Evaluator scope which allows to dynamically decide if this preference should be
 *  enabled (true) or disabled (false).
 * @param visibleIf Evaluator scope which allows to dynamically decide if this preference should be
 *  visible (true) or hidden (false).
 *
 * @since 0.1.0
 */
@ExperimentalJetPrefDatastoreUi
@Composable
fun DialogSliderPreference(
    pref: PreferenceData<Long>,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconSpaceReserved: Boolean = LocalIconSpaceReserved.current,
    title: String,
    valueLabel: @Composable (Long) -> String = { it.toString() },
    summary: @Composable (Long) -> String = valueLabel,
    min: Long,
    max: Long,
    stepIncrement: Long,
    onPreviewSelectedValue: (Long) -> Unit = { },
    dialogStrings: DialogPrefStrings = LocalDefaultDialogPrefStrings.current,
    enabledIf: PreferenceDataEvaluator = { true },
    visibleIf: PreferenceDataEvaluator = { true },
) {
    DialogSliderPreference(
        pref, modifier, icon, iconSpaceReserved, title, valueLabel, summary, min, max,
        stepIncrement, onPreviewSelectedValue, dialogStrings, enabledIf, visibleIf,
    ) {
        try {
            it.roundToLong()
        } catch (_: IllegalArgumentException) {
            it.toLong()
        }
    }
}

/**
 * Material preference which provides a dialog with two sliders for choosing two values at once.
 *
 * @param primaryPref The primary long preference data entry from the datastore.
 * @param secondaryPref The secondary long preference data entry from the datastore.
 * @param modifier Modifier to be applied to the underlying list item.
 * @param icon The [ImageVector] of the list entry.
 * @param iconSpaceReserved If the space at the start of the list item should be reserved (blank
 *  space) if no icon ID is provided.
 * @param title The title of this preference, shown as the list item primary text (max 1 line).
 * @param primaryLabel The label to display above the primary slider in the dialog.
 * @param secondaryLabel The label to display above the secondary slider in the dialog.
 * @param valueLabel The label of the value, used to add a unit to a value or to display a different text for special
 *  value (e.g. -1 -> System default).
 * @param summary The summary of this preference, shown as the list item secondary text (max 2 lines). Defaults to
 *  [valueLabel] / [valueLabel].
 * @param min The minimum value allowed on the slider. Must be smaller than [max].
 * @param max The maximum value allowed on the slider. Must be greater than [min].
 * @param stepIncrement The step increment for the slider. Must be greater than 0.
 * @param onPreviewSelectedPrimaryValue Optional callback which gets invoked when the primary slider drag movement is
 *  finished. This allows to preview the effect of the selected primary value. This value should not be stored, the
 *  actual selected new primary value will be written to the preference once the user confirms it.
 * @param onPreviewSelectedSecondaryValue Optional callback which gets invoked when the secondary slider drag movement
 *  is finished. This allows to preview the effect of the selected secondary value. This value should not be stored, the
 *  actual selected new secondary value will be written to the preference once the user confirms it.
 * @param dialogStrings The dialog strings to use for this dialog. Defaults to the current dialog prefs set.
 * @param enabledIf Evaluator scope which allows to dynamically decide if this preference should be
 *  enabled (true) or disabled (false).
 * @param visibleIf Evaluator scope which allows to dynamically decide if this preference should be
 *  visible (true) or hidden (false).
 *
 * @since 0.1.0
 */
@ExperimentalJetPrefDatastoreUi
@Composable
fun DialogSliderPreference(
    primaryPref: PreferenceData<Long>,
    secondaryPref: PreferenceData<Long>,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconSpaceReserved: Boolean = LocalIconSpaceReserved.current,
    title: String,
    primaryLabel: String,
    secondaryLabel: String,
    valueLabel: @Composable (Long) -> String = { it.toString() },
    summary: @Composable (Long, Long) -> String = { p, s -> "${valueLabel(p)} / ${valueLabel(s)}" },
    min: Long,
    max: Long,
    stepIncrement: Long,
    onPreviewSelectedPrimaryValue: (Long) -> Unit = { },
    onPreviewSelectedSecondaryValue: (Long) -> Unit = { },
    dialogStrings: DialogPrefStrings = LocalDefaultDialogPrefStrings.current,
    enabledIf: PreferenceDataEvaluator = { true },
    visibleIf: PreferenceDataEvaluator = { true },
) {
    DialogSliderPreference(
        primaryPref, secondaryPref, modifier, icon, iconSpaceReserved, title, primaryLabel,
        secondaryLabel, valueLabel, summary, min, max, stepIncrement, onPreviewSelectedPrimaryValue,
        onPreviewSelectedSecondaryValue, dialogStrings, enabledIf, visibleIf,
    ) {
        try {
            it.roundToLong()
        } catch (_: IllegalArgumentException) {
            it.toLong()
        }
    }
}

/**
 * Material preference which provides a dialog with a slider for choosing a value.
 *
 * @param pref The double preference data entry from the datastore.
 * @param modifier Modifier to be applied to the underlying list item.
 * @param icon The [ImageVector] of the list entry.
 * @param iconSpaceReserved If the space at the start of the list item should be reserved (blank
 *  space) if no icon ID is provided.
 * @param title The title of this preference, shown as the list item primary text (max 1 line).
 * @param valueLabel The label of the value, used to add a unit to a value or to display a different text for special
 *  value (e.g. -1 -> System default).
 * @param summary The summary of this preference, shown as the list item secondary text (max 2 lines). Defaults to
 *  [valueLabel].
 * @param min The minimum value allowed on the slider. Must be smaller than [max].
 * @param max The maximum value allowed on the slider. Must be greater than [min].
 * @param stepIncrement The step increment for the slider. Must be greater than 0.
 * @param onPreviewSelectedValue Optional callback which gets invoked when the slider drag movement is finished. This
 *  allows to preview the effect of the selected value. This value should not be stored, the actual selected new value
 *  will be written to the preference once the user confirms it.
 * @param dialogStrings The dialog strings to use for this dialog. Defaults to the current dialog prefs set.
 * @param enabledIf Evaluator scope which allows to dynamically decide if this preference should be
 *  enabled (true) or disabled (false).
 * @param visibleIf Evaluator scope which allows to dynamically decide if this preference should be
 *  visible (true) or hidden (false).
 *
 * @since 0.1.0
 */
@ExperimentalJetPrefDatastoreUi
@Composable
fun DialogSliderPreference(
    pref: PreferenceData<Double>,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconSpaceReserved: Boolean = LocalIconSpaceReserved.current,
    title: String,
    valueLabel: @Composable (Double) -> String = { it.toString() },
    summary: @Composable (Double) -> String = valueLabel,
    min: Double,
    max: Double,
    stepIncrement: Double,
    onPreviewSelectedValue: (Double) -> Unit = { },
    dialogStrings: DialogPrefStrings = LocalDefaultDialogPrefStrings.current,
    enabledIf: PreferenceDataEvaluator = { true },
    visibleIf: PreferenceDataEvaluator = { true },
) {
    DialogSliderPreference(
        pref, modifier, icon, iconSpaceReserved, title, valueLabel, summary, min, max,
        stepIncrement, onPreviewSelectedValue, dialogStrings, enabledIf, visibleIf,
    ) { it.toDouble() }
}

/**
 * Material preference which provides a dialog with two sliders for choosing two values at once.
 *
 * @param primaryPref The primary double preference data entry from the datastore.
 * @param secondaryPref The secondary double preference data entry from the datastore.
 * @param modifier Modifier to be applied to the underlying list item.
 * @param icon The [ImageVector] of the list entry.
 * @param iconSpaceReserved If the space at the start of the list item should be reserved (blank
 *  space) if no icon ID is provided.
 * @param title The title of this preference, shown as the list item primary text (max 1 line).
 * @param primaryLabel The label to display above the primary slider in the dialog.
 * @param secondaryLabel The label to display above the secondary slider in the dialog.
 * @param valueLabel The label of the value, used to add a unit to a value or to display a different text for special
 *  value (e.g. -1 -> System default).
 * @param summary The summary of this preference, shown as the list item secondary text (max 2 lines). Defaults to
 *  [valueLabel] / [valueLabel].
 * @param min The minimum value allowed on the slider. Must be smaller than [max].
 * @param max The maximum value allowed on the slider. Must be greater than [min].
 * @param stepIncrement The step increment for the slider. Must be greater than 0.
 * @param onPreviewSelectedPrimaryValue Optional callback which gets invoked when the primary slider drag movement is
 *  finished. This allows to preview the effect of the selected primary value. This value should not be stored, the
 *  actual selected new primary value will be written to the preference once the user confirms it.
 * @param onPreviewSelectedSecondaryValue Optional callback which gets invoked when the secondary slider drag movement
 *  is finished. This allows to preview the effect of the selected secondary value. This value should not be stored, the
 *  actual selected new secondary value will be written to the preference once the user confirms it.
 * @param dialogStrings The dialog strings to use for this dialog. Defaults to the current dialog prefs set.
 * @param enabledIf Evaluator scope which allows to dynamically decide if this preference should be
 *  enabled (true) or disabled (false).
 * @param visibleIf Evaluator scope which allows to dynamically decide if this preference should be
 *  visible (true) or hidden (false).
 *
 * @since 0.1.0
 */
@ExperimentalJetPrefDatastoreUi
@Composable
fun DialogSliderPreference(
    primaryPref: PreferenceData<Double>,
    secondaryPref: PreferenceData<Double>,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconSpaceReserved: Boolean = LocalIconSpaceReserved.current,
    title: String,
    primaryLabel: String,
    secondaryLabel: String,
    valueLabel: @Composable (Double) -> String = { it.toString() },
    summary: @Composable (Double, Double) -> String = { p, s -> "${valueLabel(p)} / ${valueLabel(s)}" },
    min: Double,
    max: Double,
    stepIncrement: Double,
    onPreviewSelectedPrimaryValue: (Double) -> Unit = { },
    onPreviewSelectedSecondaryValue: (Double) -> Unit = { },
    dialogStrings: DialogPrefStrings = LocalDefaultDialogPrefStrings.current,
    enabledIf: PreferenceDataEvaluator = { true },
    visibleIf: PreferenceDataEvaluator = { true },
) {
    DialogSliderPreference(
        primaryPref, secondaryPref, modifier, icon, iconSpaceReserved, title, primaryLabel,
        secondaryLabel, valueLabel, summary, min, max, stepIncrement, onPreviewSelectedPrimaryValue,
        onPreviewSelectedSecondaryValue, dialogStrings, enabledIf, visibleIf,
    ) { it.toDouble() }
}

/**
 * Material preference which provides a dialog with a slider for choosing a value.
 *
 * @param pref The float preference data entry from the datastore.
 * @param modifier Modifier to be applied to the underlying list item.
 * @param icon The [ImageVector] of the list entry.
 * @param iconSpaceReserved If the space at the start of the list item should be reserved (blank
 *  space) if no icon ID is provided.
 * @param title The title of this preference, shown as the list item primary text (max 1 line).
 * @param valueLabel The label of the value, used to add a unit to a value or to display a different text for special
 *  value (e.g. -1 -> System default).
 * @param summary The summary of this preference, shown as the list item secondary text (max 2 lines). Defaults to
 *  [valueLabel].
 * @param min The minimum value allowed on the slider. Must be smaller than [max].
 * @param max The maximum value allowed on the slider. Must be greater than [min].
 * @param stepIncrement The step increment for the slider. Must be greater than 0.
 * @param onPreviewSelectedValue Optional callback which gets invoked when the slider drag movement is finished. This
 *  allows to preview the effect of the selected value. This value should not be stored, the actual selected new value
 *  will be written to the preference once the user confirms it.
 * @param dialogStrings The dialog strings to use for this dialog. Defaults to the current dialog prefs set.
 * @param enabledIf Evaluator scope which allows to dynamically decide if this preference should be
 *  enabled (true) or disabled (false).
 * @param visibleIf Evaluator scope which allows to dynamically decide if this preference should be
 *  visible (true) or hidden (false).
 *
 * @since 0.1.0
 */
@ExperimentalJetPrefDatastoreUi
@Composable
fun DialogSliderPreference(
    pref: PreferenceData<Float>,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconSpaceReserved: Boolean = LocalIconSpaceReserved.current,
    title: String,
    valueLabel: @Composable (Float) -> String = { it.toString() },
    summary: @Composable (Float) -> String = valueLabel,
    min: Float,
    max: Float,
    stepIncrement: Float,
    onPreviewSelectedValue: (Float) -> Unit = { },
    dialogStrings: DialogPrefStrings = LocalDefaultDialogPrefStrings.current,
    enabledIf: PreferenceDataEvaluator = { true },
    visibleIf: PreferenceDataEvaluator = { true },
) {
    DialogSliderPreference(
        pref, modifier, icon, iconSpaceReserved, title, valueLabel, summary, min, max,
        stepIncrement, onPreviewSelectedValue, dialogStrings, enabledIf, visibleIf,
    ) { it }
}

/**
 * Material preference which provides a dialog with two sliders for choosing two values at once.
 *
 * @param primaryPref The primary float preference data entry from the datastore.
 * @param secondaryPref The secondary float preference data entry from the datastore.
 * @param modifier Modifier to be applied to the underlying list item.
 * @param icon The [ImageVector] of the list entry.
 * @param iconSpaceReserved If the space at the start of the list item should be reserved (blank
 *  space) if no icon ID is provided.
 * @param title The title of this preference, shown as the list item primary text (max 1 line).
 * @param primaryLabel The label to display above the primary slider in the dialog.
 * @param secondaryLabel The label to display above the secondary slider in the dialog.
 * @param valueLabel The label of the value, used to add a unit to a value or to display a different text for special
 *  value (e.g. -1 -> System default).
 * @param summary The summary of this preference, shown as the list item secondary text (max 2 lines). Defaults to
 *  [valueLabel] / [valueLabel].
 * @param min The minimum value allowed on the slider. Must be smaller than [max].
 * @param max The maximum value allowed on the slider. Must be greater than [min].
 * @param stepIncrement The step increment for the slider. Must be greater than 0.
 * @param onPreviewSelectedPrimaryValue Optional callback which gets invoked when the primary slider drag movement is
 *  finished. This allows to preview the effect of the selected primary value. This value should not be stored, the
 *  actual selected new primary value will be written to the preference once the user confirms it.
 * @param onPreviewSelectedSecondaryValue Optional callback which gets invoked when the secondary slider drag movement
 *  is finished. This allows to preview the effect of the selected secondary value. This value should not be stored, the
 *  actual selected new secondary value will be written to the preference once the user confirms it.
 * @param dialogStrings The dialog strings to use for this dialog. Defaults to the current dialog prefs set.
 * @param enabledIf Evaluator scope which allows to dynamically decide if this preference should be
 *  enabled (true) or disabled (false).
 * @param visibleIf Evaluator scope which allows to dynamically decide if this preference should be
 *  visible (true) or hidden (false).
 *
 * @since 0.1.0
 */
@ExperimentalJetPrefDatastoreUi
@Composable
fun DialogSliderPreference(
    primaryPref: PreferenceData<Float>,
    secondaryPref: PreferenceData<Float>,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconSpaceReserved: Boolean = LocalIconSpaceReserved.current,
    title: String,
    primaryLabel: String,
    secondaryLabel: String,
    valueLabel: @Composable (Float) -> String = { it.toString() },
    summary: @Composable (Float, Float) -> String = { p, s -> "${valueLabel(p)} / ${valueLabel(s)}" },
    min: Float,
    max: Float,
    stepIncrement: Float,
    onPreviewSelectedPrimaryValue: (Float) -> Unit = { },
    onPreviewSelectedSecondaryValue: (Float) -> Unit = { },
    dialogStrings: DialogPrefStrings = LocalDefaultDialogPrefStrings.current,
    enabledIf: PreferenceDataEvaluator = { true },
    visibleIf: PreferenceDataEvaluator = { true },
) {
    DialogSliderPreference(
        primaryPref, secondaryPref, modifier, icon, iconSpaceReserved, title, primaryLabel,
        secondaryLabel, valueLabel, summary, min, max, stepIncrement, onPreviewSelectedPrimaryValue,
        onPreviewSelectedSecondaryValue, dialogStrings, enabledIf, visibleIf,
    ) { it }
}
