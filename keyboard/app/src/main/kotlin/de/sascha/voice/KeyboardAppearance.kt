package de.sascha.voice

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.florisboard.lib.snygg.*
import org.florisboard.lib.snygg.value.SnyggStaticColorValue

internal data class KeyboardAppearance(
    val enabled: Boolean = false,
    val background: Int = 0xff101b20.toInt(),
    val keys: Int = 0xff21383f.toInt(),
    val accent: Int = 0xffd8f499.toInt(),
    val radius: Int = 8,
)
internal fun appearancePrefs(context: Context): SharedPreferences =
    context.applicationContext.getSharedPreferences("vokio_appearance", Context.MODE_PRIVATE)

internal fun readAppearance(p: SharedPreferences) = KeyboardAppearance(
    p.getBoolean("enabled", false), p.getInt("background", 0xff101b20.toInt()),
    p.getInt("keys", 0xff21383f.toInt()), p.getInt("accent", 0xffd8f499.toInt()),
    p.getInt("radius", 8).coerceIn(0, 24),
)
private fun saveAppearance(context: Context, a: KeyboardAppearance) {
    appearancePrefs(context).edit().putBoolean("enabled", true).putInt("background", a.background)
        .putInt("keys", a.keys).putInt("accent", a.accent).putInt("radius", a.radius).apply()
}
@Composable internal fun rememberKeyboardAppearance(): KeyboardAppearance {
    val context = LocalContext.current
    val prefs = remember(context) { appearancePrefs(context) }
    var value by remember(prefs) { mutableStateOf(readAppearance(prefs)) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> value = readAppearance(prefs) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        value = readAppearance(prefs)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return value
}
internal fun keyboardInk(color: Color): Color = if (color.luminance() > .179f) Color(0xff101820) else Color(0xfff6f7f5)

/** Use the very same values for the real IME and the settings preview. Existing themes stay intact until edited. */
internal fun applyKeyboardAppearance(style: SnyggStylesheet, a: KeyboardAppearance): SnyggStylesheet {
    if (!a.enabled) return style
    val edit = style.edit()
    val vars = edit.rules[SnyggAnnotationRule.Defines] as? SnyggSinglePropertySetEditor ?: return style
    val bg = Color(a.background); val keys = Color(a.keys); val accent = Color(a.accent)
    val ink = keyboardInk(keys); val bgInk = keyboardInk(bg)
    val raised = lerp(keys, ink, .15f)
    mapOf(
        "--primary" to accent, "--primary-variant" to lerp(accent, keyboardInk(accent), .1f),
        "--background" to bg, "--background-variant" to bg, "--surface" to keys,
        "--surface-variant" to raised, "--popup-surface" to keys, "--focused-popup-surface" to raised,
        "--one-hand-background" to bg, "--one-hand-foreground" to bgInk,
        "--on-primary" to keyboardInk(accent), "--on-background" to bgInk,
        "--on-background-disabled" to bgInk.copy(alpha = .6f), "--on-surface" to ink,
        "--on-surface-variant" to ink.copy(alpha = .75f), "--spacer-color" to bgInk.copy(alpha = .25f),
    ).forEach { (key, value) -> vars.properties[key] = SnyggStaticColorValue(value) }
    vars.properties["--shape"] = vars.roundedCornerShape(a.radius.dp)
    vars.properties["--shape-variant"] = vars.roundedCornerShape(a.radius.dp)
    edit.rules.forEach { (rule, set) ->
        if (rule is SnyggElementRule && rule.elementName in listOf("key", "key-hint", "key-popup-box", "key-popup-element") && set is SnyggSinglePropertySetEditor)
            set.fontFamily = set.genericFontFamily(FontFamily.SansSerif)
    }
    return edit.build()
}

private val appearancePresets = listOf(
    "Vokio" to KeyboardAppearance(),
    "Nacht" to KeyboardAppearance(background = 0xff090b0f.toInt(), keys = 0xff242832.toInt(), accent = 0xffb7ccff.toInt()),
    "Hell" to KeyboardAppearance(background = 0xffe6ebed.toInt(), keys = 0xffffffff.toInt(), accent = 0xff406355.toInt()),
    "Ozean" to KeyboardAppearance(background = 0xff0c202a.toInt(), keys = 0xff194151.toInt(), accent = 0xff75d8f0.toInt()),
    "Flieder" to KeyboardAppearance(background = 0xff1d1928.toInt(), keys = 0xff373047.toInt(), accent = 0xffd4bdff.toInt()),
    "Sand" to KeyboardAppearance(background = 0xffede5d8.toInt(), keys = 0xfffaf5eb.toInt(), accent = 0xff785747.toInt()),
)

@Composable internal fun KeyboardDesignPreferences() {
    val context = LocalContext.current
    val a = rememberKeyboardAppearance()
    var colorField by remember { mutableStateOf<String?>(null) }
    var colorText by remember { mutableStateOf("") }
    fun editColor(field: String, value: Int) { colorField = field; colorText = "%06X".format(value and 0xffffff) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Farben und Tastenform werden sofort auf deine Tastatur angewendet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        KeyboardDesignPreview(a)
        Text("Farbstil", style = MaterialTheme.typography.titleMedium)
        appearancePresets.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (name, preset) ->
                    val selected = a.background == preset.background && a.keys == preset.keys && a.accent == preset.accent
                    Surface(onClick = { saveAppearance(context, preset.copy(radius = a.radius)) }, modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp), color = Color(preset.background),
                        border = androidx.compose.foundation.BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)) {
                        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf(preset.keys, preset.keys, preset.accent).forEach { Box(Modifier.size(16.dp, 22.dp).background(Color(it), RoundedCornerShape(4.dp))) }
                            }
                            Text(name, color = keyboardInk(Color(preset.background)), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
            }
        }
        Text("Eigene Farben", style = MaterialTheme.typography.titleMedium)
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column {
                ColorSetting("Hintergrund", a.background) { editColor("Hintergrund", a.background) }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), thickness = .5.dp)
                ColorSetting("Tasten", a.keys) { editColor("Tasten", a.keys) }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), thickness = .5.dp)
                ColorSetting("Akzent", a.accent) { editColor("Akzent", a.accent) }
            }
        }
        Text("Tastenform", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Eckig" to 0, "Leicht" to 4, "Rund" to 8, "Sehr rund" to 24).forEach { (title, radius) ->
                Surface(onClick = { saveAppearance(context, a.copy(radius = radius)) }, modifier = Modifier.weight(1f).fillMaxHeight(),
                    shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainer,
                    border = if (a.radius == radius) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null) {
                    Column(Modifier.padding(vertical = 12.dp, horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(32.dp, 36.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = .2f), RoundedCornerShape(radius.dp)), contentAlignment = Alignment.Center) { Text("A") }
                        Text(title, modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
        }
        Text("Die Schriftfarbe passt sich automatisch an den Kontrast an.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
    colorField?.let { field ->
        val parsed = colorText.removePrefix("#").takeIf { it.matches(Regex("[0-9a-fA-F]{6}")) }?.toLong(16)?.toInt()?.or(0xff000000.toInt())
        AlertDialog(onDismissRequest = { colorField = null }, title = { Text(field) }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                listOf(0xff101b20, 0xff21383f, 0xffd8f499, 0xff75d8f0, 0xffd4bdff, 0xffffffff, 0xff242832, 0xffefa98d).chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                        row.forEach { c -> Box(Modifier.size(48.dp).padding(5.dp).background(Color(c), CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            .clickable { colorText = "%06X".format(c and 0xffffff) }.semantics { contentDescription = "Farbe ${"%06X".format(c and 0xffffff)}" }) }
                    }
                }
                OutlinedTextField(colorText, { colorText = it.take(7) }, label = { Text("Farbcode, z. B. D8F499") }, singleLine = true, isError = parsed == null)
                if (parsed != null) Box(Modifier.fillMaxWidth().height(40.dp).background(Color(parsed), RoundedCornerShape(8.dp)))
            }
        }, confirmButton = { TextButton(enabled = parsed != null, onClick = {
            parsed?.let { c -> saveAppearance(context, when (field) { "Hintergrund" -> a.copy(background = c); "Tasten" -> a.copy(keys = c); else -> a.copy(accent = c) }) }; colorField = null
        }) { Text("Übernehmen") } }, dismissButton = { TextButton(onClick = { colorField = null }) { Text("Abbrechen") } })
    }
}

@Composable private fun ColorSetting(title: String, color: Int, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f)); Box(Modifier.size(28.dp).background(Color(color), CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
        Icon(Icons.Default.ChevronRight, null, Modifier.padding(start = 12.dp).size(20.dp))
    }
}
@Composable private fun KeyboardDesignPreview(a: KeyboardAppearance) {
    Surface(color = Color(a.background), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Tastaturvorschau" }) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.SpaceAround) {
                listOf(Icons.Default.ContentPaste, Icons.Default.ContentCopy, Icons.Default.Translate, Icons.Default.Mic).forEach { Icon(it, null, Modifier.size(20.dp), tint = Color(a.accent)) }
            }
            listOf("QWERTZUIOP", "ASDFGHJKL", "YXCVBNM").forEachIndexed { index, text ->
                Row(Modifier.fillMaxWidth().padding(horizontal = (index * 8).dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    text.forEach { char -> Box(Modifier.weight(1f).height(32.dp).background(Color(a.keys), RoundedCornerShape(a.radius.dp)), contentAlignment = Alignment.Center) { Text(char.toString(), color = keyboardInk(Color(a.keys)), fontFamily = FontFamily.SansSerif, fontSize = 12.sp) } }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.weight(1f).height(30.dp).background(Color(a.keys), RoundedCornerShape(a.radius.dp)))
                Box(Modifier.width(44.dp).height(30.dp).background(Color(a.accent), RoundedCornerShape(a.radius.dp)), contentAlignment = Alignment.Center) { Icon(Icons.Default.KeyboardReturn, null, Modifier.size(20.dp), tint = keyboardInk(Color(a.accent))) }
            }
        }
    }
}
