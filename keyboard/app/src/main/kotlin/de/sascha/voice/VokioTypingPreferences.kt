package de.sascha.voice

import android.content.SharedPreferences
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import dev.patrickgold.jetpref.material.ui.JetPrefAlertDialog
import dev.patrickgold.jetpref.material.ui.JetPrefListItem
import dev.patrickgold.jetpref.material.ui.VokioActionArrow
import androidx.compose.ui.unit.dp

/** Shares the existing typing preferences with the IME; no second source of settings. */
@Composable
fun VokioTypingPreferences() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("settings", 0) }
    var revision by remember { mutableIntStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> revision++ }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val correction = remember(revision) { KeyboardPreferences.autoCorrect(context) }
    val learning = remember(revision) { KeyboardPreferences.learning(context) }
    @Composable fun Setting(name: String, summary: String, checked: Boolean, key: String) {
        JetPrefListItem(
            modifier = Modifier.toggleable(checked, role = Role.Switch) {
                prefs.edit().putBoolean(key, it).apply()
            },
            text = name,
            secondaryText = summary,
            trailing = { Switch(checked, onCheckedChange = null, modifier = Modifier.heightIn(min = 48.dp)) },
        )
    }
    Setting("Tippfehler automatisch korrigieren", "Bei Leerzeichen und Satzzeichen. Rücktaste macht die Korrektur rückgängig.", correction, "keyboard_autocorrect")
    Setting("Persönliche Wörter lernen", "Wörter und Wortfolgen bleiben verschlüsselt auf diesem Gerät.", learning, "keyboard_learning")
    // Vokio action row: destructive actions open a confirmation; the row itself is neutral.
    JetPrefListItem(
        modifier = Modifier.clickable(role = Role.Button) { confirmClear = true },
        text = "Gelernte Wörter und Wortfolgen löschen",
        trailing = { VokioActionArrow() },
    )
    if (confirmClear) JetPrefAlertDialog(
        title = "Gelernte Wörter löschen?",
        confirmLabel = "Löschen",
        onConfirm = { PredictionMemory.clear(context); confirmClear = false },
        dismissLabel = "Abbrechen",
        onDismiss = { confirmClear = false },
    ) {
        Text("Deine persönlichen Lernwerte werden entfernt. Textkürzel und Wörterbücher bleiben erhalten.")
    }
}
