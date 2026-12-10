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

package dev.patrickgold.jetpref.material.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.ScrollState
import androidx.compose.ui.text.font.FontWeight
import android.view.WindowManager
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.DialogProperties

/**
 * Material Design alert dialog allowing for full customization of the dialog appearance,
 * content and behavior.
 *
 * @param title The title of the Dialog which should specify the purpose of the Dialog.
 * @param modifier Modifier to be applied to the layout of the dialog.
 * @param confirmLabel The label of the confirm button of this dialog. Used to control the
 *  visibility of the confirm button. Passing null or a blank string will hide the button,
 *  any other string will show it.
 * @param confirmColors The colors to apply to the confirm button, if it is visible.
 * @param confirmEnabled Whether the confirm button should be enabled, if it is visible.
 * @param onConfirm Action to execute when the confirm button is pressed.
 * @param dismissLabel The label of the dismiss button of this dialog. Used to control the
 *  visibility of the dismiss button. Passing null or a blank string will hide the button,
 *  any other string will show it.
 * @param dismissColors The colors to apply to the dismiss button, if it is visible.
 * @param dismissEnabled Whether the dismiss button should be enabled, if it is visible.
 * @param onDismiss Action to execute when the dismiss button is pressed.
 * @param neutralLabel The label of the neutral button of this dialog. Used to control the
 *  visibility of the neutral button. Passing null or a blank string will hide the button,
 *  any other string will show it.
 * @param neutralColors The colors to apply to the neutral button, if it is visible.
 * @param neutralEnabled Whether the neutral button should be enabled, if it is visible.
 * @param onNeutral Action to execute when the neutral button is pressed.
 * @param allowOutsideDismissal Specify if a user can dismiss the Dialog by clicking outside
 *  or pressing the back button.
 * @param onOutsideDismissal Action to execute when [allowOutsideDismissal] is true and an
 *  outside dismissal occurs. This is not called when the dismiss button is pressed. Defaults
 *  to the same action as [onDismiss].
 * @param trailingIconTitle Specify an icon / UI control to be placed in trailing position to
 *  the dialog title.
 * @param scrollModifier The scroll modifier to apply to the inner content box. Defaults to
 *  a simple vertical scroll modifier. Pass an empty modifier to disable scrolling entirely.
 * @param shape The shape of this dialog.
 * @param containerColor The background color of this dialog.
 * @param titleContentColor The color for the title of this dialog.
 * @param textContentColor The content color of this dialog.
 * @param properties Dialog properties for further customization of this dialog's behavior.
 * @param titlePadding The padding to apply to the title of this dialog.
 * @param contentPadding The padding to apply to the content of this dialog.
 * @param buttonsPadding The padding to apply to the buttons of this dialog.
 * @param content The content to be displayed inside the dialog.
 *
 * @since 0.1.0
 *
 * @see androidx.compose.material3.AlertDialog
 * @see androidx.compose.ui.window.Dialog
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JetPrefAlertDialog(
    title: String,
    modifier: Modifier = Modifier,
    confirmLabel: String? = null,
    confirmColors: ButtonColors = ButtonDefaults.textButtonColors(),
    confirmEnabled: Boolean = true,
    onConfirm: () -> Unit = { },
    dismissLabel: String? = null,
    dismissColors: ButtonColors = ButtonDefaults.textButtonColors(),
    dismissEnabled: Boolean = true,
    onDismiss: () -> Unit = { },
    neutralLabel: String? = null,
    neutralColors: ButtonColors = ButtonDefaults.textButtonColors(),
    neutralEnabled: Boolean = true,
    onNeutral: () -> Unit = { },
    allowOutsideDismissal: Boolean = true,
    onOutsideDismissal: () -> Unit = onDismiss,
    trailingIconTitle: @Composable () -> Unit = { },
    scrollModifier: Modifier? = null,
    shape: Shape = AlertDialogDefaults.shape,
    containerColor: Color = AlertDialogDefaults.containerColor,
    titleContentColor: Color = AlertDialogDefaults.titleContentColor,
    textContentColor: Color = AlertDialogDefaults.textContentColor,
    properties: DialogProperties = DialogProperties(usePlatformDefaultWidth = false),
    titlePadding: PaddingValues = JetPrefAlertDialogDefaults.TitlePadding,
    contentPadding: PaddingValues = JetPrefAlertDialogDefaults.ContentPadding,
    buttonsPadding: PaddingValues = JetPrefAlertDialogDefaults.ButtonsPadding,
    content: @Composable () -> Unit,
) {
    // Vokio dialog: kicker, serif title, close control, bounded width, outlined/filled buttons.
    // The confirm action is filled unless it is destructive (error colours or a delete/reset label).
    val colorScheme = MaterialTheme.colorScheme
    val confirmDestructive = confirmColors.contentColor == colorScheme.error ||
        confirmLabel != null && JetPrefAlertDialogDefaults.isDestructiveLabel(confirmLabel)
    val closeVisible = allowOutsideDismissal || !dismissLabel.isNullOrBlank()
    // Default body scrolling is owned here so the dialog can show where more content is. Callers
    // with their own scroll handling (lazy lists, custom scroll modifiers) keep exactly that.
    val ownScrollState = rememberScrollState()
    val bodyScroll = scrollModifier ?: Modifier.verticalScroll(ownScrollState)
    val indicatorState = if (scrollModifier == null) ownScrollState else null
    Dialog(
        onDismissRequest = { if (allowOutsideDismissal) onOutsideDismissal() },
        properties = properties,
    ) {
        // Vokio backdrop like the accepted design and the native Java dialogs: strong dim plus a
        // light blur of the page behind (blur only where the device allows cross-window blur).
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        val blurRadiusPx = with(LocalDensity.current) { 5.dp.roundToPx() }
        SideEffect {
            dialogWindow?.let { window ->
                window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND or WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.setDimAmount(0.72f)
                window.attributes = window.attributes.also { it.blurBehindRadius = blurRadiusPx }
            }
        }
        Card(
            modifier = modifier
                .padding(all = 16.dp)
                .widthIn(
                    min = JetPrefAlertDialogDefaults.MinDialogWidth,
                    max = JetPrefAlertDialogDefaults.MaxDialogWidth,
                ).fillMaxWidth(),
            shape = shape,
            border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.7f)),
            colors = CardDefaults.cardColors(
                containerColor = containerColor,
                contentColor = textContentColor,
            ),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 28.dp, top = 12.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        modifier = Modifier.weight(1f).padding(top = 12.dp),
                        text = JetPrefAlertDialogDefaults.Kicker,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp, letterSpacing = 2.2.sp),
                        color = colorScheme.primary,
                    )
                    if (closeVisible) {
                        IconButton(onClick = { if (!dismissLabel.isNullOrBlank()) onDismiss() else onOutsideDismissal() }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Schließen",
                                tint = titleContentColor,
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.padding(titlePadding),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        modifier = Modifier
                            .weight(1.0f)
                            .semantics { heading() },
                        text = title,
                        textAlign = TextAlign.Start,
                        color = titleContentColor,
                        // Serif title at the visual size of the accepted design (28 px Georgia, measured
                        // against Noto Serif, which runs wider).
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 25.sp, lineHeight = 30.sp),
                    )
                    trailingIconTitle()
                }
                Box(
                    modifier = Modifier
                        .padding(contentPadding)
                        .weight(1.0f, fill = false)
                        .fillMaxWidth()
                        .vokioScrollIndicator(indicatorState, containerColor, colorScheme.outline)
                        .then(bodyScroll),
                ) {
                    // Body copy of Vokio dialogs: 14 sp, generous line height, muted colour.
                    // Explicitly styled children (option rows, fields) keep their own styles.
                    CompositionLocalProvider(
                        LocalContentColor provides colorScheme.onSurfaceVariant,
                        LocalTextStyle provides MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 23.sp),
                    ) {
                        content()
                    }
                }
                val hasButtons = !neutralLabel.isNullOrBlank() || !dismissLabel.isNullOrBlank() || !confirmLabel.isNullOrBlank()
                if (hasButtons) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(buttonsPadding),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (!neutralLabel.isNullOrBlank()) {
                            VokioDialogButton(
                                label = neutralLabel,
                                style = VokioDialogButtonStyle.Outlined,
                                enabled = neutralEnabled,
                                onClick = onNeutral,
                            )
                        }
                        if (!dismissLabel.isNullOrBlank()) {
                            VokioDialogButton(
                                label = dismissLabel,
                                style = VokioDialogButtonStyle.Outlined,
                                enabled = dismissEnabled,
                                onClick = onDismiss,
                            )
                        }
                        if (!confirmLabel.isNullOrBlank()) {
                            VokioDialogButton(
                                label = confirmLabel,
                                style = if (confirmDestructive) VokioDialogButtonStyle.Destructive else VokioDialogButtonStyle.Filled,
                                enabled = confirmEnabled,
                                onClick = onConfirm,
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

/** Visual roles of Vokio dialog and settings buttons. */
enum class VokioDialogButtonStyle { Outlined, Filled, Destructive }

/**
 * Vokio button used in dialogs and settings pages: 48 dp high, 8 dp radius, outlined by default,
 * filled with the accent for the primary action and outlined in the error colour for destructive
 * actions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlowRowScope.VokioDialogButton(
    label: String,
    style: VokioDialogButtonStyle,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    VokioButton(
        modifier = Modifier.weight(1f, fill = true),
        label = label,
        style = style,
        enabled = enabled,
        onClick = onClick,
    )
}

@Composable
fun VokioButton(
    label: String,
    style: VokioDialogButtonStyle,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val buttonModifier = modifier.heightIn(min = 48.dp)
    when (style) {
        VokioDialogButtonStyle.Filled -> Button(
            modifier = buttonModifier,
            onClick = onClick,
            enabled = enabled,
            shape = shape,
            colors = ButtonDefaults.buttonColors(
                containerColor = colorScheme.primary,
                contentColor = colorScheme.onPrimary,
            ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        ) { Text(label, textAlign = TextAlign.Center, fontSize = 14.sp, fontWeight = FontWeight.Normal) }
        VokioDialogButtonStyle.Outlined, VokioDialogButtonStyle.Destructive -> {
            val accent = if (style == VokioDialogButtonStyle.Destructive) colorScheme.error else colorScheme.onSurface
            OutlinedButton(
                modifier = buttonModifier,
                onClick = onClick,
                enabled = enabled,
                shape = shape,
                border = BorderStroke(
                    1.dp,
                    if (style == VokioDialogButtonStyle.Destructive) colorScheme.error.copy(alpha = 0.6f) else colorScheme.outline,
                ),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            ) { Text(label, textAlign = TextAlign.Center, fontSize = 14.sp, fontWeight = FontWeight.Normal) }
        }
    }
}

/**
 * Contains the default values and other useful constants used by [JetPrefAlertDialog].
 */
object JetPrefAlertDialogDefaults {
    /**
     * The default title padding for [JetPrefAlertDialog].
     */
    val TitlePadding = PaddingValues(start = 28.dp, top = 4.dp, end = 28.dp, bottom = 20.dp)

    /**
     * The default content padding for [JetPrefAlertDialog].
     */
    val ContentPadding = PaddingValues(start = 28.dp, top = 0.dp, end = 28.dp, bottom = 0.dp)

    /**
     * The default buttons padding for [JetPrefAlertDialog].
     */
    val ButtonsPadding = PaddingValues(start = 28.dp, top = 24.dp, end = 28.dp, bottom = 28.dp)

    /**
     * The minimum dialog width for [JetPrefAlertDialog].
     */
    val MinDialogWidth = 280.dp

    /**
     * The maximum dialog width for [JetPrefAlertDialog].
     */
    val MaxDialogWidth = 400.dp

    /** Small accent label above every Vokio dialog title. */
    const val Kicker = "VOKIO"

    private val destructiveWords = listOf("lösch", "entfern", "verwerf", "zurücksetz", "delete", "remove", "discard", "reset")

    /** Whether a confirm label names a destructive action and therefore needs the warning style. */
    fun isDestructiveLabel(label: String): Boolean {
        val lower = label.lowercase()
        return destructiveWords.any { it in lower }
    }
}

/**
 * Shows that a dialog body continues: soft fades at the clipped top/bottom edge in the dialog colour
 * and a slim position thumb at the right edge. Drawn only inside the body area (never over title or
 * buttons) and only while the content can actually scroll in that direction.
 */
private fun Modifier.vokioScrollIndicator(state: ScrollState?, background: Color, thumbColor: Color): Modifier {
    if (state == null) return this
    return this.drawWithContent {
        drawContent()
        val max = state.maxValue
        if (max <= 0 || max == Int.MAX_VALUE || size.height <= 0f || size.width <= 0f) return@drawWithContent
        val fade = 28.dp.toPx().coerceAtMost(size.height / 3f)
        if (state.value > 0) {
            drawRect(
                brush = Brush.verticalGradient(listOf(background, background.copy(alpha = 0f)), startY = 0f, endY = fade),
                size = Size(size.width, fade),
            )
        }
        if (state.value < max) {
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(background.copy(alpha = 0f), background),
                    startY = size.height - fade,
                    endY = size.height,
                ),
                topLeft = Offset(0f, size.height - fade),
                size = Size(size.width, fade),
            )
        }
        val viewport = size.height
        val thumbHeight = (viewport * viewport / (viewport + max)).coerceAtLeast(24.dp.toPx()).coerceAtMost(viewport)
        val thumbTop = (viewport - thumbHeight) * state.value / max
        val thumbWidth = 3.dp.toPx()
        drawRoundRect(
            color = thumbColor.copy(alpha = 0.7f),
            topLeft = Offset(size.width - thumbWidth, thumbTop),
            size = Size(thumbWidth, thumbHeight),
            cornerRadius = CornerRadius(thumbWidth / 2f),
        )
    }
}
