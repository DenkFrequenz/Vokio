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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Vokio settings row: flat large title, muted summary, optional trailing control in the title row
 * and a hairline below each row, matching the accepted settings design. Long labels wrap and stay
 * readable with larger accessibility fonts.
 */
@Composable
fun JetPrefListItem(
    modifier: Modifier = Modifier,
    icon: (@Composable () -> Unit)? = null,
    overlineText: String? = null,
    text: String,
    secondaryText: String? = null,
    singleLineSecondaryText: Boolean = false,
    enabled: Boolean = true,
    actionRow: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") colors: ListItemColors = ListItemDefaults.colors(),
    @Suppress("UNUSED_PARAMETER") tonalElevation: Dp = ListItemDefaults.Elevation,
    @Suppress("UNUSED_PARAMETER") shadowElevation: Dp = ListItemDefaults.Elevation,
) {
    val colorScheme = MaterialTheme.colorScheme
    val lineColor = colorScheme.outlineVariant
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .alpha(if (enabled) 1.0f else 0.38f)
            .drawBehind {
                val y = size.height - 0.5.dp.toPx()
                drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
            }
            .padding(vertical = if (actionRow) 19.dp else 22.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Box(modifier = Modifier.padding(end = 16.dp)) {
                    CompositionLocalProvider(LocalContentColor provides colorScheme.onSurfaceVariant) { icon() }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                whenNotNullOrBlank(overlineText) { str ->
                    Text(modifier = Modifier.padding(bottom = 4.dp), text = str,
                        style = MaterialTheme.typography.labelMedium, color = colorScheme.primary)
                }?.invoke()
                Text(text = text, style = MaterialTheme.typography.bodyLarge.copy(fontSize = (if (actionRow) 16 else 18).sp, lineHeight = (if (actionRow) 22.4 else 25.2).sp),
                    color = colorScheme.onSurface, maxLines = Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
            }
            if (trailing != null) Box(modifier = Modifier.padding(start = 20.dp)) { trailing() }
        }
        whenNotNullOrBlank(secondaryText) { str ->
            Text(modifier = Modifier.padding(top = 10.dp), text = str,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = (if (actionRow) 12 else 13).sp, lineHeight = (if (actionRow) 19.2 else 20.8).sp), color = colorScheme.onSurfaceVariant,
                maxLines = if (singleLineSecondaryText) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
        }?.invoke()
    }
}
