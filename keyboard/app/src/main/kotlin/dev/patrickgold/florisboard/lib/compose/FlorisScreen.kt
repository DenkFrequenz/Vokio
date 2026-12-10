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

package dev.patrickgold.florisboard.lib.compose

import android.app.Activity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import dev.patrickgold.florisboard.app.Routes
import java.util.Locale
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import dev.patrickgold.florisboard.app.FlorisPreferenceModel
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.app.LocalNavController
import dev.patrickgold.jetpref.datastore.ui.PreferenceLayout
import dev.patrickgold.jetpref.datastore.ui.PreferenceUiContent
import org.florisboard.lib.android.AndroidVersion
import org.florisboard.lib.compose.autoMirrorForRtl
import org.florisboard.lib.compose.florisVerticalScroll

val LocalInlineSettings = androidx.compose.runtime.staticCompositionLocalOf { false }

@Composable
fun FlorisScreen(builder: @Composable FlorisScreenScope.() -> Unit) {
    val scope = remember { FlorisScreenScopeImpl() }
    builder(scope)
    scope.Render()
}

typealias FlorisScreenActions = @Composable RowScope.() -> Unit
typealias FlorisScreenBottomBar = @Composable () -> Unit
typealias FlorisScreenContent = PreferenceUiContent<FlorisPreferenceModel>
typealias FlorisScreenFab = @Composable () -> Unit
typealias FlorisScreenNavigationIcon = @Composable () -> Unit

interface FlorisScreenScope {
    var title: String

    var navigationIconVisible: Boolean

    var previewFieldVisible: Boolean

    var scrollable: Boolean

    var iconSpaceReserved: Boolean

    fun actions(actions: FlorisScreenActions)

    fun bottomBar(bottomBar: FlorisScreenBottomBar)

    fun content(content: FlorisScreenContent)

    fun floatingActionButton(fab: FlorisScreenFab)

    fun navigationIcon(navigationIcon: FlorisScreenNavigationIcon)
}

private class FlorisScreenScopeImpl : FlorisScreenScope {
    override var title: String by mutableStateOf("")
    override var navigationIconVisible: Boolean by mutableStateOf(true)
    override var previewFieldVisible: Boolean by mutableStateOf(false)
    override var scrollable: Boolean by mutableStateOf(true)
    override var iconSpaceReserved: Boolean by mutableStateOf(false)

    private var actions: FlorisScreenActions = @Composable { }
    private var bottomBar: FlorisScreenBottomBar = @Composable { }
    private var content: FlorisScreenContent = @Composable { }
    private var fab: FlorisScreenFab = @Composable { }
    // null = Vokio's default contextual back link; screens with their own close/confirm logic
    // keep providing a custom navigation control, which is rendered in the same header place.
    private var navigationIcon: FlorisScreenNavigationIcon? = null

    override fun actions(actions: FlorisScreenActions) {
        this.actions = actions
    }

    override fun bottomBar(bottomBar: FlorisScreenBottomBar) {
        this.bottomBar = bottomBar
    }

    override fun content(content: FlorisScreenContent) {
        this.content = content
    }

    override fun floatingActionButton(fab: FlorisScreenFab) {
        this.fab = fab
    }

    override fun navigationIcon(navigationIcon: FlorisScreenNavigationIcon) {
        this.navigationIcon = navigationIcon
    }

    @Composable
    fun Render() {
        if (LocalInlineSettings.current) {
            // Opened inside its row of the settings overview: no page chrome, no own scrolling;
            // the register scrolls. Deeper screens of the same destination name themselves and
            // lead back within the row.
            val nav = LocalNavController.current
            val scheme = MaterialTheme.colorScheme
            val ownEntry = LocalLifecycleOwner.current as? NavBackStackEntry
            val nested = ownEntry != null && nav.previousBackStackEntry != null && nav.currentBackStackEntry == ownEntry
            // A screen entered or returned to inside the row starts at its own top: the register's
            // scroll position belongs to the screen that was shown before.
            val top = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
            androidx.compose.runtime.LaunchedEffect(ownEntry) { kotlinx.coroutines.delay(90); top.bringIntoView() }
            Column(Modifier.fillMaxWidth()) {
                androidx.compose.foundation.layout.Spacer(Modifier.fillMaxWidth().height(1.dp).bringIntoViewRequester(top))
                if (nested) {
                    Row(
                        Modifier.heightIn(min = 48.dp).clickable(role = androidx.compose.ui.semantics.Role.Button) { nav.popBackStack() }
                            .semantics(mergeDescendants = true) { contentDescription = "Zurück" },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null, Modifier.size(18.dp), tint = scheme.primary)
                        Text("Zurück", Modifier.padding(start = 8.dp), color = scheme.primary, style = MaterialTheme.typography.labelLarge)
                    }
                    if (title.isNotEmpty()) Text(title, Modifier.padding(top = 4.dp, bottom = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End, verticalAlignment = Alignment.CenterVertically, content = actions)
                PreferenceLayout(FlorisPreferenceStore,
                    modifier = Modifier.fillMaxWidth().then(if (scrollable) Modifier else Modifier.heightIn(min = 200.dp, max = 460.dp)),
                    iconSpaceReserved = false, content = content)
                bottomBar()
                Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.CenterEnd) { fab() }
            }
            return
        }
        val context = LocalContext.current
        val previewFieldController = LocalPreviewFieldController.current
        val colorScheme = MaterialTheme.colorScheme
        val navController = LocalNavController.current
        val activity = context as Activity
        val ownEntry = LocalLifecycleOwner.current as? NavBackStackEntry
        val placement = remember(ownEntry) {
            val previous = if (ownEntry != null && navController.currentBackStackEntry == ownEntry) {
                navController.previousBackStackEntry?.destination
            } else {
                null
            }
            vokioPlacement(ownEntry?.destination, previous)
        }

        SideEffect {
            val window = activity.window
            previewFieldController?.isVisible = previewFieldVisible
            window.statusBarColor = Color.Transparent.toArgb()
            if (AndroidVersion.ATLEAST_API29_Q) {
                window.navigationBarColor = Color.Transparent.toArgb()
                window.isNavigationBarContrastEnforced = true
            } else {
                window.navigationBarColor = colorScheme.scrim.toArgb()
            }
        }

        Scaffold(
            containerColor = colorScheme.background,
            topBar = {
                VokioMasthead(
                    previewAvailable = previewFieldVisible && previewFieldController != null,
                    onTryKeyboard = { previewFieldController?.expand() },
                    actions = actions,
                )
            },
            bottomBar = bottomBar,
            floatingActionButton = fab,
        ) { innerPadding ->
            val scrollModifier = if (scrollable) {
                Modifier.florisVerticalScroll(showScrollbar = false)
            } else {
                Modifier
            }
            val screenContent = content
            val customNavigation = navigationIcon
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 26.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                PreferenceLayout(
                    FlorisPreferenceStore,
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .then(scrollModifier)
                        .padding(bottom = 24.dp),
                    iconSpaceReserved = iconSpaceReserved,
                    content = {
                        VokioPageHeader(
                            title = title,
                            placement = placement,
                            navigationVisible = navigationIconVisible,
                            customNavigation = customNavigation,
                            onBack = { if (!navController.popBackStack()) activity.finish() },
                        )
                        screenContent(this)
                    },
                )
            }
        }
    }
}

/** Where a Compose settings page sits inside Vokio's four registers. */
internal data class VokioPlacement(val category: String, val backLabel: String)

private const val CategoryWriting = "Schreiben"
private const val CategoryLook = "Aussehen & Bedienung"
private const val CategoryManage = "Verwalten"

private fun vokioPageName(destination: NavDestination?): String? = when {
    destination == null -> null
    destination.hasRoute(Routes.Settings.Localization::class) -> "Sprachen & Layouts"
    destination.hasRoute(Routes.Settings.Typing::class) -> "Korrektur & Vorschläge"
    destination.hasRoute(Routes.Settings.Gestures::class) -> "Wischen & Gesten"
    destination.hasRoute(Routes.Settings.Clipboard::class) -> "Zwischenablage"
    destination.hasRoute(Routes.Settings.Dictionary::class) -> "Wörterbuch"
    destination.hasRoute(Routes.Settings.Keyboard::class) -> "Tasten & Größe"
    destination.hasRoute(Routes.Settings.Theme::class) -> "Tastaturdesign"
    destination.hasRoute(Routes.Settings.InputFeedback::class) -> "Ton & Vibration"
    destination.hasRoute(Routes.Settings.Smartbar::class) -> "Aktionsleiste"
    destination.hasRoute(Routes.Settings.Media::class) -> "Emojis"
    destination.hasRoute(Routes.Ext.Home::class) -> "Erweiterungen"
    destination.hasRoute(Routes.Settings.Other::class) -> "Sicherung & Erweitert"
    destination.hasRoute(Routes.Settings.About::class) -> "Über Vokio & Lizenzen"
    else -> null
}

internal fun vokioPlacement(destination: NavDestination?, previous: NavDestination?): VokioPlacement {
    val category = when {
        destination == null -> "Vokio"
        destination.hasRoute(Routes.Settings.Localization::class) ||
            destination.hasRoute(Routes.Settings.SelectLocale::class) ||
            destination.hasRoute(Routes.Settings.LanguagePackManager::class) ||
            destination.hasRoute(Routes.Settings.SubtypeAdd::class) ||
            destination.hasRoute(Routes.Settings.SubtypeEdit::class) ||
            destination.hasRoute(Routes.Settings.Typing::class) ||
            destination.hasRoute(Routes.Settings.Dictionary::class) ||
            destination.hasRoute(Routes.Settings.UserDictionary::class) ||
            destination.hasRoute(Routes.Settings.Gestures::class) ||
            destination.hasRoute(Routes.Settings.Clipboard::class) -> CategoryWriting
        destination.hasRoute(Routes.Settings.Keyboard::class) ||
            destination.hasRoute(Routes.Settings.Theme::class) ||
            destination.hasRoute(Routes.Settings.ThemeManager::class) ||
            destination.hasRoute(Routes.Settings.InputFeedback::class) ||
            destination.hasRoute(Routes.Settings.Smartbar::class) ||
            destination.hasRoute(Routes.Settings.Media::class) -> CategoryLook
        else -> CategoryManage
    }
    // Back goes to the previous Compose page when there is one, otherwise to the register.
    val backLabel = vokioPageName(previous) ?: category
    return VokioPlacement(category, backLabel)
}

/** Vokio brand masthead; optional screen actions and the keyboard test entry on the right. */
@Composable
private fun VokioMasthead(
    previewAvailable: Boolean,
    onTryKeyboard: () -> Unit,
    actions: FlorisScreenActions,
) {
    val colorScheme = MaterialTheme.colorScheme
    // On phones the row spans the full width exactly as before. On wide screens it is limited to the
    // 720 dp content column plus its 26 dp side padding and centred, so brand and actions keep the
    // same offsets to the content as on a phone.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .background(colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = MastheadMaxWidth)
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 24.dp, bottom = 8.dp)
                .heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                modifier = Modifier.weight(1f).semantics { contentDescription = "Vokio" },
                text = "Vokio",
                fontSize = 31.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-1.6).sp,
                color = colorScheme.onBackground,
            )
            if (previewAvailable) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Button, onClickLabel = "Tastatur ausprobieren", onClick = onTryKeyboard)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        modifier = Modifier.size(20.dp),
                        imageVector = Icons.Outlined.Keyboard,
                        contentDescription = null,
                        tint = colorScheme.primary,
                    )
                    Text(
                        modifier = Modifier.padding(start = 8.dp),
                        text = "Testen",
                        style = MaterialTheme.typography.labelLarge,
                        color = colorScheme.primary,
                    )
                }
            }
            CompositionLocalProvider(LocalContentColor provides colorScheme.primary) {
                Row(verticalAlignment = Alignment.CenterVertically, content = actions)
            }
        }
    }
}

/** 720 dp content column + 2 × 26 dp page padding (see Render). */
private val MastheadMaxWidth = 772.dp

/** Contextual back link, small category kicker and large page title, as in the accepted design. */
@Composable
private fun VokioPageHeader(
    title: String,
    placement: VokioPlacement,
    navigationVisible: Boolean,
    customNavigation: FlorisScreenNavigationIcon?,
    onBack: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp)) {
        if (navigationVisible) {
            if (customNavigation != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CompositionLocalProvider(LocalContentColor provides colorScheme.onSurfaceVariant) {
                        customNavigation()
                    }
                    Text(
                        text = placement.backLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Button, onClick = onBack)
                        .semantics(mergeDescendants = true) { contentDescription = "Zurück zu ${placement.backLabel}" }
                        .padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        modifier = Modifier.autoMirrorForRtl().size(22.dp),
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant,
                    )
                    Text(
                        modifier = Modifier.padding(start = 12.dp),
                        text = placement.backLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Text(
            modifier = Modifier.padding(top = 14.dp),
            text = placement.category.uppercase(Locale.GERMANY),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 14.4.sp, letterSpacing = 1.2.sp),
            color = colorScheme.onSurfaceVariant,
        )
        Text(
            modifier = Modifier
                .padding(top = 13.dp)
                .semantics { heading() },
            text = title,
            fontSize = 34.sp,
            lineHeight = 40.sp,
            letterSpacing = (-1).sp,
            color = colorScheme.onBackground,
        )
    }
}
