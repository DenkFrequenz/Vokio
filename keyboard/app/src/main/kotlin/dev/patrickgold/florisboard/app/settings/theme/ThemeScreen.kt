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

package dev.patrickgold.florisboard.app.settings.theme

import android.content.Context
import dev.patrickgold.florisboard.ime.theme.extCoreTheme
import kotlinx.serialization.json.JsonPrimitive
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.extensionManager
import dev.patrickgold.florisboard.ime.theme.ThemeExtension
import dev.patrickgold.florisboard.ime.theme.ThemeExtensionComponent
import dev.patrickgold.florisboard.lib.ext.Extension
import dev.patrickgold.florisboard.lib.observeAsNonNullState
import dev.patrickgold.jetpref.datastore.model.PreferenceData
import dev.patrickgold.jetpref.material.ui.JetPrefAlertDialog
import dev.patrickgold.jetpref.material.ui.vokioRowDivider
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brightness2
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.LocalNavController
import dev.patrickgold.florisboard.app.Routes
import dev.patrickgold.florisboard.app.enumDisplayEntriesOf
import dev.patrickgold.florisboard.app.ext.AddonManagementReferenceBox
import dev.patrickgold.florisboard.app.ext.ExtensionListScreenType
import dev.patrickgold.florisboard.ime.theme.ThemeManager
import dev.patrickgold.florisboard.ime.theme.ThemeMode
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
import dev.patrickgold.florisboard.lib.ext.ExtensionComponentName
import dev.patrickgold.florisboard.themeManager
import dev.patrickgold.jetpref.datastore.model.observeAsState
import dev.patrickgold.jetpref.datastore.ui.ColorPickerPreference
import dev.patrickgold.jetpref.datastore.ui.ListPreference
import dev.patrickgold.jetpref.datastore.ui.LocalTimePickerPreference
import dev.patrickgold.jetpref.datastore.ui.Preference
import dev.patrickgold.jetpref.datastore.ui.isMaterialYou
import org.florisboard.lib.color.ColorMappings
import org.florisboard.lib.compose.stringRes

@Composable
fun ThemeScreen() = FlorisScreen {
    title = stringRes(R.string.settings__theme__title)
    previewFieldVisible = true

    val scope = rememberCoroutineScope()
    var designError by remember { mutableStateOf(false) }
    var themeDialogTarget by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val navController = LocalNavController.current
    val themeManager by context.themeManager()

    @Composable
    fun ThemeManager.getThemeLabel(id: ExtensionComponentName): String {
        val configs by indexedThemeConfigs.collectAsState()
        configs.first[id]?.let { return it.label }
        return id.toString()
    }

    content {
        Preference(
            title = "Vokio-Design verwenden",
            summary = if (designError) "Design konnte nicht vollständig gespeichert werden. Bitte erneut versuchen." else "Dunkles Grün mit hellgrünem Akzent, passend zur App. Das frühere warme Design bleibt als „Vokio · Warm“ wählbar.",
            onClick = {
                scope.launch {
                    val day = prefs.theme.dayThemeId.set(dev.patrickgold.florisboard.ime.theme.extCoreTheme("vokio_day"))
                    val night = prefs.theme.nightThemeId.set(dev.patrickgold.florisboard.ime.theme.extCoreTheme("vokio_night"))
                    designError = day.isFailure || night.isFailure
                }
            },
        )
        val dayThemeId by prefs.theme.dayThemeId.observeAsState()
        val nightThemeId by prefs.theme.nightThemeId.observeAsState()

        ListPreference(
            prefs.theme.mode,
            icon = Icons.Default.BrightnessAuto,
            title = stringRes(R.string.pref__theme__mode__label),
            entries = enumDisplayEntriesOf(ThemeMode::class),
        )
        // Vokio: day/night theme selection opens the modal choice from the accepted design; the full
        // theme manager stays reachable from that dialog through its existing route.
        Preference(
            icon = Icons.Default.LightMode,
            title = stringRes(R.string.pref__theme__day),
            summary = themeManager.getThemeLabel(dayThemeId),
            enabledIf = { prefs.theme.mode isNotEqualTo ThemeMode.ALWAYS_NIGHT },
            onClick = { themeDialogTarget = ThemeManagerScreenAction.SELECT_DAY.id },
        )
        Preference(
            icon = Icons.Default.DarkMode,
            title = stringRes(R.string.pref__theme__night),
            summary = themeManager.getThemeLabel(nightThemeId),
            enabledIf = { prefs.theme.mode isNotEqualTo ThemeMode.ALWAYS_DAY },
            onClick = { themeDialogTarget = ThemeManagerScreenAction.SELECT_NIGHT.id },
        )
        LocalTimePickerPreference(
            pref = prefs.theme.sunriseTime,
            title = stringRes(R.string.pref__theme__sunrise_time__label),
            icon = Icons.Default.WbTwilight,
            enabledIf = { prefs.theme.mode isEqualTo ThemeMode.FOLLOW_TIME },
        )
        LocalTimePickerPreference(
            pref = prefs.theme.sunsetTime,
            title = stringRes(R.string.pref__theme__sunset_time__label),
            icon = Icons.Default.Brightness2,
            enabledIf = { prefs.theme.mode isEqualTo ThemeMode.FOLLOW_TIME },
        )
        ColorPickerPreference(
            pref = prefs.theme.accentColor,
            title = stringRes(R.string.pref__theme__theme_accent_color__label),
            defaultValueLabel = stringRes(R.string.action__default),
            icon = Icons.Default.ColorLens,
            defaultColors = ColorMappings.colors,
            showAlphaSlider = false,
            enableAdvancedLayout = true,
            colorOverride = {
                if (it.isMaterialYou(context)) {
                    Color.Unspecified
                } else {
                    it
                }
            }
        )

        Preference(title = "Eigene Designs verwalten", summary = "Importieren, bearbeiten und exportieren",
            onClick = { navController.navigate(Routes.Ext.List(ExtensionListScreenType.EXT_THEME)) })

        val dialogAction = ThemeManagerScreenAction.entries.find { it.id == themeDialogTarget }
        if (dialogAction != null) {
            ThemeSelectionDialog(
                action = dialogAction,
                themePref = if (dialogAction == ThemeManagerScreenAction.SELECT_DAY) prefs.theme.dayThemeId else prefs.theme.nightThemeId,
                onDismiss = { themeDialogTarget = null },
                onManage = {
                    themeDialogTarget = null
                    navController.navigate(Routes.Settings.ThemeManager(dialogAction))
                },
            )
        }
    }
}

/** Two real colours of an installed theme: keyboard background and key surface. */
private data class ThemeSwatch(val keyboard: Color, val key: Color)

private fun parseSnyggHex(value: String): Color? {
    val hex = value.trim().removePrefix("#")
    if (!value.trim().startsWith("#")) return null
    val argb = when (hex.length) {
        6 -> hex.toLongOrNull(16)?.let { 0xFF000000 or it }
        8 -> hex.toLongOrNull(16)?.let { ((it and 0xFF) shl 24) or (it ushr 8) } // Snygg: #RRGGBBAA
        else -> null
    } ?: return null
    return Color(argb.toInt())
}

/**
 * Reads the actual stylesheet of an installed theme (bundled assets or imported extension zip)
 * and resolves the keyboard background and key colours. `var(--name)` chains are followed at
 * most [MaxVarDepth] steps; cycles, missing or non-hex definitions yield no swatch, so no colour
 * is ever invented.
 */
private const val MaxVarDepth = 8

private fun readThemeSwatch(context: Context, ext: Extension, config: ThemeExtensionComponent): ThemeSwatch? = runCatching {
    val ref = ext.sourceRef ?: return null
    val path = config.stylesheetPath()
    val json = when {
        ref.isAssets -> context.assets.open("${ref.relativePath.removeSuffix("/")}/$path").bufferedReader().use { it.readText() }
        ref.isInternal || ref.isCache -> ZipFile(ref.absolutePath(context)).use { zip ->
            val entry = zip.getEntry(path) ?: return null
            if (entry.size > 2_000_000) return null
            zip.getInputStream(entry).bufferedReader().use { it.readText() }
        }
        else -> return null
    }
    val root = Json.parseToJsonElement(json) as? JsonObject ?: return null
    val defines = root["@defines"] as? JsonObject
    fun resolve(raw: String?): Color? {
        var value = raw?.trim() ?: return null
        val visited = mutableSetOf<String>()
        while (value.startsWith("var(")) {
            val name = value.removePrefix("var(").removeSuffix(")").trim()
            if (!visited.add(name) || visited.size > MaxVarDepth) return null
            value = (defines?.get(name) as? JsonPrimitive)?.contentOrNull?.trim() ?: return null
        }
        return parseSnyggHex(value)
    }
    fun ruleBackground(rule: String) = ((root[rule] as? JsonObject)?.get("background") as? JsonPrimitive)?.contentOrNull
    val keyboard = resolve(ruleBackground("keyboard")) ?: resolve("var(--background)")
    val key = resolve(ruleBackground("key")) ?: resolve("var(--surface)")
    if (keyboard == null || key == null) null else ThemeSwatch(keyboard, key)
}.getOrNull()

private val dayWords = listOf("hell", "tag", "day", "light")
private val nightWords = listOf("dunkel", "nacht", "night", "dark")

/** True if the theme label itself already names its light/dark variant. */
private fun labelNamesBrightness(label: String, isNight: Boolean): Boolean {
    val words = label.lowercase().split(Regex("[^\\p{L}]+")).filter { it.isNotEmpty() }
    return words.any { it in (if (isNight) nightWords else dayWords) }
}

@Composable
private fun ThemeSwatchBox(swatch: ThemeSwatch?, modifier: Modifier, showKeys: Boolean = true) {
    val shape = MaterialTheme.shapes.extraSmall
    Box(
        modifier = modifier
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .background(swatch?.keyboard ?: Color.Transparent)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        if (swatch != null && !showKeys) {
            // Small list swatch: plain colour areas only (keyboard background + one key band),
            // always fully inside the field.
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.62f)
                    .height(10.dp)
                    .clip(shape)
                    .background(swatch.key),
            )
        } else if (swatch != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .size(width = 14.dp, height = 12.dp)
                            .clip(shape)
                            .background(swatch.key),
                    )
                }
            }
        }
    }
}

/**
 * Modal selection for the day or night theme slot, as in the accepted design: the two Vokio themes
 * as large tiles first, all other actually installed themes below. Writes the same preference
 * (dayThemeId / nightThemeId) as the theme manager screen and only closes after a successful write.
 */
@Composable
private fun ThemeSelectionDialog(
    action: ThemeManagerScreenAction,
    themePref: PreferenceData<ExtensionComponentName>,
    onDismiss: () -> Unit,
    onManage: () -> Unit,
) {
    val context = LocalContext.current
    val extensionManager by context.extensionManager()
    val scope = rememberCoroutineScope()
    val activeThemeId by themePref.observeAsState()
    val indexedThemeExtensions by extensionManager.themes.observeAsNonNullState()
    val wantNight = action == ThemeManagerScreenAction.SELECT_NIGHT
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    val entries = remember(indexedThemeExtensions, wantNight) {
        indexedThemeExtensions.flatMap { ext -> ext.themes.map { ext to it } }
            .sortedWith(
                compareBy<Pair<ThemeExtension, ThemeExtensionComponent>> { it.second.isNightTheme != wantNight }
                    .thenBy { it.second.label }
            )
    }
    val vokioIds = listOf(extCoreTheme("vokio_day"), extCoreTheme("vokio_night"))
    val vokioEntries = vokioIds.mapNotNull { id ->
        entries.find { (ext, config) -> ext.meta.id == id.extensionId && config.id == id.componentId }
    }
    val otherEntries = entries.filterNot { it in vokioEntries }
    val swatches by produceState(initialValue = emptyMap<ExtensionComponentName, ThemeSwatch?>(), entries) {
        value = withContext(Dispatchers.IO) {
            entries.associate { (ext, config) ->
                ExtensionComponentName(ext.meta.id, config.id) to readThemeSwatch(context, ext, config)
            }
        }
    }
    val colorScheme = MaterialTheme.colorScheme

    fun select(name: ExtensionComponentName) {
        if (saving) return
        if (name == activeThemeId) {
            onDismiss()
            return
        }
        saving = true
        saveError = null
        scope.launch {
            val result = themePref.set(name)
            saving = false
            if (result.isSuccess) {
                onDismiss()
            } else {
                saveError = "Das Design konnte nicht gespeichert werden. Bitte erneut versuchen."
            }
        }
    }

    JetPrefAlertDialog(
        title = stringRes(if (wantNight) R.string.pref__theme__night else R.string.pref__theme__day),
        dismissLabel = "Zurück",
        dismissEnabled = !saving,
        onDismiss = { if (!saving) onDismiss() },
        neutralLabel = "Alle Designs verwalten",
        neutralEnabled = !saving,
        onNeutral = { if (!saving) onManage() },
        allowOutsideDismissal = !saving,
    ) {
        Column(modifier = Modifier.selectableGroup()) {
            Text(
                modifier = Modifier.padding(bottom = 16.dp),
                text = "Wähle das Tastaturdesign für diesen Modus.",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (vokioEntries.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for ((ext, config) in vokioEntries) {
                        val name = ExtensionComponentName(ext.meta.id, config.id)
                        val selected = activeThemeId == name
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(MaterialTheme.shapes.small)
                                .border(
                                    if (selected) 2.dp else 1.dp,
                                    if (selected) colorScheme.primary else colorScheme.outline,
                                    MaterialTheme.shapes.small,
                                )
                                .selectable(
                                    selected = selected,
                                    enabled = !saving,
                                    role = Role.RadioButton,
                                    onClick = { select(name) },
                                )
                                .semantics(mergeDescendants = true) { }
                                .padding(14.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    modifier = Modifier.weight(1f),
                                    text = config.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (selected) colorScheme.primary else colorScheme.onSurface,
                                )
                                if (selected) Text("\u2713", color = colorScheme.primary)
                            }
                            ThemeSwatchBox(
                                swatch = swatches[name],
                                modifier = Modifier
                                    .padding(top = 14.dp)
                                    .fillMaxWidth()
                                    .height(60.dp),
                            )
                        }
                    }
                }
            }
            if (otherEntries.isNotEmpty()) {
                Text(
                    modifier = Modifier.padding(top = 24.dp, bottom = 4.dp),
                    text = "WEITERE INSTALLIERTE DESIGNS",
                    style = MaterialTheme.typography.labelMedium,
                    color = colorScheme.secondary,
                )
            }
            for ((ext, config) in otherEntries) {
                val name = ExtensionComponentName(ext.meta.id, config.id)
                val selected = activeThemeId == name
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .selectable(
                            selected = selected,
                            enabled = !saving,
                            role = Role.RadioButton,
                            onClick = { select(name) },
                        )
                        .vokioRowDivider()
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ThemeSwatchBox(
                        swatch = swatches[name],
                        modifier = Modifier.size(width = 48.dp, height = 32.dp),
                        showKeys = false,
                    )
                    Column(modifier = Modifier.weight(1f).padding(start = 16.dp)) {
                        Text(
                            text = config.label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (selected) colorScheme.primary else colorScheme.onSurface,
                        )
                        // Only state light/dark when the theme name does not already say so.
                        if (!labelNamesBrightness(config.label, config.isNightTheme)) {
                            Text(
                                modifier = Modifier.padding(top = 4.dp),
                                text = if (config.isNightTheme) "Dunkel" else "Hell",
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        modifier = Modifier.padding(start = 12.dp),
                        text = if (selected) "\u2713" else "",
                        style = MaterialTheme.typography.titleMedium,
                        color = colorScheme.primary,
                    )
                }
            }
            if (saving) {
                Text(
                    modifier = Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    text = "Wird gespeichert …",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
            saveError?.let { message ->
                Text(
                    modifier = Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Assertive },
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.error,
                )
            }
        }
    }
}
