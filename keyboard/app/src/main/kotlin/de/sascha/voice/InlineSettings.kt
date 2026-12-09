package de.sascha.voice

import android.content.Context
import android.view.View
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.rememberNavController
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.*
import dev.patrickgold.florisboard.app.apptheme.FlorisAppTheme
import dev.patrickgold.florisboard.lib.compose.LocalInlineSettings
import dev.patrickgold.jetpref.datastore.ui.ProvideDefaultDialogPrefStrings
import dev.patrickgold.jetpref.datastore.model.observeAsState
import dev.patrickgold.florisboard.lib.FlorisLocale
import org.florisboard.lib.compose.ProvideLocalizedResources

/** Hosts existing controls and persistence on a full width native settings page. */
object InlineSettings {
    @JvmStatic fun create(context: Context, path: String): View = ComposeView(context).apply {
        id = 0x02000000 or (path.hashCode() and 0x00ffffff)
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
        setContent {
            val prefs by FlorisPreferenceStore
            val language by prefs.other.settingsLanguage.observeAsState()
            val theme by prefs.other.settingsTheme.observeAsState()
            val resourcesContext = remember(context, language) {
                context.createConfigurationContext(android.content.res.Configuration(context.resources.configuration).apply {
                    setLocale(FlorisLocale.fromTag(if (language == "auto") "de" else language).base)
                })
            }
            ProvideLocalizedResources(resourcesContext, appName = R.string.app_name) {
                FlorisAppTheme(theme = theme) {
                    ProvideDefaultDialogPrefStrings(confirmLabel = "OK", dismissLabel = "Abbrechen", neutralLabel = "Standard") {
                      // No Scaffold/Surface around inline content: give plain texts the page's ink and body style.
                      // Keep readable text sizes when Android increases the system font scale.
                      val page = MaterialTheme.typography
                      val inline = remember(page) { page.copy(
                          headlineLarge = page.headlineLarge.copy(fontSize = 22.sp, lineHeight = 28.sp),
                          headlineMedium = page.headlineMedium.copy(fontSize = 20.sp, lineHeight = 26.sp),
                          titleLarge = page.titleLarge.copy(fontSize = 18.sp, lineHeight = 24.sp),
                          titleMedium = page.titleMedium.copy(fontSize = 16.sp, lineHeight = 24.sp),
                          bodyLarge = page.bodyLarge.copy(fontSize = 16.sp, lineHeight = 24.sp),
                          bodyMedium = page.bodyMedium.copy(fontSize = 14.sp, lineHeight = 21.sp),
                      ) }
                      MaterialTheme(colorScheme = MaterialTheme.colorScheme, typography = inline, shapes = MaterialTheme.shapes) {
                      CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface, LocalTextStyle provides MaterialTheme.typography.bodyMedium) {
                        if (path == "snippets") InlineTextShortcuts()
                        else if (path == "settings/localization") KeyboardLanguagePreferences()
                        else if (path == "settings/theme") KeyboardDesignPreferences()
                        else if (path == "settings/smartbar") KeyboardShortcutPreferences()
                        else {
                            val nav = rememberNavController()
                            val route = remember(path) { when(path) {
                                "settings/localization" -> Routes.Settings.Localization::class
                                "settings/typing" -> Routes.Settings.Typing::class
                                "settings/gestures" -> Routes.Settings.Gestures::class
                                "settings/clipboard" -> Routes.Settings.Clipboard::class
                                "settings/keyboard" -> Routes.Settings.Keyboard::class
                                "settings/theme" -> Routes.Settings.Theme::class
                                "settings/keyboard/input-feedback" -> Routes.Settings.InputFeedback::class
                                "settings/smartbar" -> Routes.Settings.Smartbar::class
                                "settings/media" -> Routes.Settings.Media::class
                                "ext" -> Routes.Ext.Home::class
                                "settings/other" -> Routes.Settings.Other::class
                                else -> Routes.Settings.About::class
                            } }
                            CompositionLocalProvider(LocalNavController provides nav, LocalInlineSettings provides true) {
                                Routes.AppNavHost(Modifier.fillMaxWidth(), nav, route)
                            }
                        }
                      }
                      }
                    }
                }
            }
        }
    }
}
