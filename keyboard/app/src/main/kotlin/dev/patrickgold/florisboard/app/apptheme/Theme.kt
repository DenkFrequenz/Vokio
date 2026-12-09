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

import android.app.Activity
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import dev.patrickgold.florisboard.app.AppTheme

// One dark presentation for every Vokio settings screen, independent of the
// AppTheme preference value (which is kept untouched for compatibility).
// Keyboard themes remain independently customisable through the theme editor.
private val VokioColorScheme: ColorScheme = darkColorScheme(
    primary = VokioPalette.Accent,
    onPrimary = VokioPalette.OnAccent,
    // Also the inactive slider track in JetPref dialogs: must stay visible on SurfaceHigh.
    primaryContainer = VokioPalette.ControlTrack,
    onPrimaryContainer = VokioPalette.Ink,
    inversePrimary = VokioPalette.Raised,
    secondary = VokioPalette.Accent,
    onSecondary = VokioPalette.OnAccent,
    secondaryContainer = VokioPalette.Raised,
    onSecondaryContainer = VokioPalette.Ink,
    tertiary = VokioPalette.Mint,
    onTertiary = VokioPalette.OnAccent,
    tertiaryContainer = VokioPalette.Raised,
    onTertiaryContainer = VokioPalette.Ink,
    // Rows sit directly on the petrol page like in the accepted draft; only
    // dialogs and menus are raised.
    background = VokioPalette.Background,
    onBackground = VokioPalette.Ink,
    surface = VokioPalette.Background,
    onSurface = VokioPalette.Ink,
    surfaceVariant = VokioPalette.Surface,
    onSurfaceVariant = VokioPalette.Muted,
    surfaceTint = VokioPalette.Surface,
    inverseSurface = VokioPalette.Ink,
    inverseOnSurface = VokioPalette.Background,
    error = VokioPalette.Error,
    onError = VokioPalette.OnError,
    errorContainer = VokioPalette.ErrorContainer,
    onErrorContainer = VokioPalette.OnErrorContainer,
    outline = VokioPalette.ControlBorder,
    outlineVariant = VokioPalette.Line,
    scrim = VokioPalette.Deep,
    surfaceBright = VokioPalette.Raised,
    surfaceDim = VokioPalette.Deep,
    surfaceContainerLowest = VokioPalette.Deep,
    surfaceContainerLow = VokioPalette.Field,
    surfaceContainer = VokioPalette.Surface,
    surfaceContainerHigh = VokioPalette.SurfaceHigh,
    surfaceContainerHighest = VokioPalette.ControlTrack,
)

@Suppress("UNUSED_PARAMETER")
@Composable
fun getColorScheme(theme: AppTheme): ColorScheme = VokioColorScheme

@Composable
fun FlorisAppTheme(theme: AppTheme, content: @Composable () -> Unit) {
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        val window = (view.context as Activity).window
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightNavigationBars = false
    }
    MaterialTheme(
        colorScheme = getColorScheme(theme),
        typography = Typography,
        shapes = Shapes,
        content = content,
    )
}
