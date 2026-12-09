/*
 * Copyright 2025 Patrick Goldinger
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

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Shared Vokio settings controls from the accepted settings design
 * (Pruefungen/einstellungen-neu-20261111): hairline-separated rows and a full-width outlined
 * choice field with a chevron below the setting title.
 */

/** Draws the Vokio hairline below a settings row. */
fun Modifier.vokioRowDivider(): Modifier = composed {
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    drawBehind {
        val y = size.height - 0.5.dp.toPx()
        drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
    }
}

/**
 * Full-width outlined choice field showing the current value with a chevron. Opens the
 * selection dialog through [onClick]. Disabled fields are dimmed and not clickable.
 */
@Composable
fun VokioChoiceField(
    value: String,
    enabled: Boolean,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(shape)
            .background(colorScheme.surfaceContainerLow)
            .border(1.dp, colorScheme.outline.copy(alpha = 0.75f), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                this.contentDescription = contentDescription
                stateDescription = value
            }
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            modifier = Modifier.weight(1f),
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = MaterialTheme.typography.bodyLarge.fontSize * 0.9f),
            color = colorScheme.onSurface,
        )
        Icon(
            modifier = Modifier.padding(start = 12.dp),
            imageVector = Icons.Default.KeyboardArrowDown,
            contentDescription = null,
            tint = colorScheme.primary,
        )
    }
}

/**
 * Accent arrow of action and sub-page rows. Same visual size as the native Java settings rows
 * (22 sp), decorative only for accessibility.
 */
@Composable
fun VokioActionArrow(modifier: Modifier = Modifier, enabled: Boolean = true) {
    Text(
        modifier = modifier.clearAndSetSemantics { },
        text = "\u2197",
        fontSize = 22.sp,
        lineHeight = 22.sp,
        color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
    )
}
