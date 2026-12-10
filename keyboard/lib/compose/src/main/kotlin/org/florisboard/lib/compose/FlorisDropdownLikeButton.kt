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

package org.florisboard.lib.compose

import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.patrickgold.jetpref.material.ui.JetPrefDropdownMenuDefaults
import dev.patrickgold.jetpref.material.ui.JetPrefTextFieldAppearance
import dev.patrickgold.jetpref.material.ui.VokioChoiceField

/**
 * Field that looks like a selection but opens another screen or dialog through [onClick].
 * Vokio: rendered with the shared outlined choice field of the accepted design. The click is
 * delivered once per tap (the former press-state trigger could fire repeatedly while pressed).
 */
@Composable
fun FlorisDropdownLikeButton(
    item: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    onClick: () -> Unit = { },
    @Suppress("UNUSED_PARAMETER") appearance: JetPrefTextFieldAppearance = JetPrefDropdownMenuDefaults.filled(),
    contentDescription: String = item,
) {
    val colorScheme = MaterialTheme.colorScheme
    VokioChoiceField(
        modifier = modifier.then(
            if (isError) {
                Modifier
                    .border(2.dp, colorScheme.error, MaterialTheme.shapes.small)
                    .semantics { error("Bitte einen Wert auswählen") }
            } else {
                Modifier
            }
        ),
        value = item,
        enabled = true,
        contentDescription = contentDescription,
        onClick = onClick,
    )
}
