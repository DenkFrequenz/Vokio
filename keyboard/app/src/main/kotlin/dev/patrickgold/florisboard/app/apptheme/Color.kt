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

package dev.patrickgold.florisboard.app.apptheme

import androidx.compose.ui.graphics.Color

/*
 * Vokio settings palette from the accepted design draft
 * (Pruefungen/einstellungen-neu-20261111, final-ton.png / final-diktat.png).
 * The same hex values are mirrored by de.sascha.voice.SparkyDesign for the
 * native Java screens; keep both in sync. Keyboard themes (Snygg) are separate
 * and are not affected by this palette.
 */
object VokioPalette {
    /** Page background, top bar and list rows: dark petrol. */
    val Background = Color(0xFF101B20)
    /** Raised surfaces: dialogs, menus, active register. */
    val Surface = Color(0xFF1B3037)
    /** Dialog container, one step above [Surface]. */
    val SurfaceHigh = Color(0xFF1C3037)
    /** Text fields and choice fields. */
    val Field = Color(0xFF192C33)
    /** Pressed/selected containers. */
    val Raised = Color(0xFF2A4148)
    /** Inactive switch and slider track. */
    val ControlTrack = Color(0xFF3A5157)
    val Accent = Color(0xFFD8F499)
    /** Text and icons on [Accent]. */
    val OnAccent = Color(0xFF142722)
    val Ink = Color(0xFFEEF0EB)
    val Muted = Color(0xFFA6B6B7)
    /** Dividers and quiet borders. */
    val Line = Color(0xFF33454A)
    /** Control borders and inactive switch thumb. */
    val ControlBorder = Color(0xFF94A8A8)
    val Error = Color(0xFFFFB6A4)
    val OnError = Color(0xFF3A140C)
    val ErrorContainer = Color(0xFF4A2A24)
    val OnErrorContainer = Color(0xFFFFDAD2)
    val Mint = Color(0xFFB8DCD2)
    val Deep = Color(0xFF0B1418)
}
