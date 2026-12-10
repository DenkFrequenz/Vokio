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

package dev.patrickgold.florisboard.app.settings.about

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.patrickgold.florisboard.BuildConfig
import dev.patrickgold.florisboard.R
import dev.patrickgold.jetpref.material.ui.JetPrefAlertDialog
import dev.patrickgold.florisboard.app.LocalNavController
import dev.patrickgold.florisboard.app.Routes
import dev.patrickgold.florisboard.clipboardManager
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
import dev.patrickgold.florisboard.lib.util.launchUrl
import dev.patrickgold.jetpref.datastore.ui.Preference
import org.florisboard.lib.android.stringRes
import org.florisboard.lib.compose.FlorisCanvasIcon
import org.florisboard.lib.compose.stringRes

@Composable
fun AboutScreen() = FlorisScreen {
    title = "Info & Kontakt"

    val navController = LocalNavController.current
    val context = LocalContext.current
    val clipboardManager by context.clipboardManager()

    var dataNotices by remember { mutableStateOf<String?>(null) }
    val appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"

    if (dataNotices != null) JetPrefAlertDialog(
        title = "Lizenzen und Datenquellen",
        dismissLabel = "Schließen",
        onDismiss = { dataNotices = null },
    ) {
        Text(dataNotices!!)
    }
    content {
        // Vokio wordmark instead of the launcher icon block, as in the accepted design.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp, bottom = 24.dp),
        ) {
            Text(
                text = "Vokio",
                fontSize = 56.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-3).sp,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                modifier = Modifier.padding(top = 8.dp),
                text = "Version $appVersion",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Preference(
            icon = Icons.Outlined.Info,
            title = stringRes(R.string.about__version__title),
            summary = appVersion,
            onClick = {
                try {
                    clipboardManager.addNewPlaintext(appVersion)
                    Toast.makeText(context, R.string.about__version_copied__title, Toast.LENGTH_SHORT).show()
                } catch (e: Throwable) {
                    Toast.makeText(
                        context,
                        context.stringRes(R.string.about__version_copied__error, "error_message" to e.message),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
        )
        Preference(
            icon = Icons.Outlined.Info,
            title = "DENK FREQUENZ",
            summary = "Vokio – Sprache und Tastatur. Tastaturbasis: FlorisBoard 0.5.2, angepasst für Vokio.",
        )
        Preference(
            icon = Icons.Default.Code,
            title = "GitHub-Repository",
            summary = "Quellcode, Änderungen und aktuelle Versionen von Vokio.",
            onClick = { context.launchUrl("https://github.com/DenkFrequenz/Vokio") },
        )
        Preference(
            icon = Icons.Outlined.BugReport,
            title = "Fehler melden",
            summary = "Öffnet ein GitHub Issue. Beschreibe dort, was passiert ist.",
            onClick = {
                val issue = android.net.Uri.parse("https://github.com/DenkFrequenz/Vokio/issues/new")
                    .buildUpon()
                    .appendQueryParameter("template", "bug_report.yml")
                    .appendQueryParameter("version", appVersion)
                    .appendQueryParameter("android", "Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
                    .build()
                context.launchUrl(issue.toString())
            },
        )
        Preference(
            icon = Icons.Outlined.Info,
            title = "Diagnosebericht",
            summary = "Wann und warum die Tastatur beendet wurde – ansehen und teilen.",
            onClick = { context.startActivity(android.content.Intent(context, de.sascha.voice.DiagnosticsActivity::class.java)) },
        )
        Preference(
            icon = Icons.Outlined.Policy,
            title = "Zugänge & Datenschutz",
            summary = "Lokales Tippen; Cloud-Verarbeitung nur nach ausdrücklicher Sprachaufnahme oder Übersetzung.",
            onClick = { context.startActivity(android.content.Intent(context, de.sascha.voice.MainActivity::class.java).putExtra("sparky_page", "settings").putExtra("settings_details", true).addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)) },
        )
        Preference(
            icon = Icons.Outlined.Description,
            title = "Wortfrequenzen & Datenquellen",
            summary = "wordfreq 3.1.1 · Robyn Speer · Daten CC BY-SA 4.0",
            onClick = {
                dataNotices = runCatching {
                    listOf("sparky/NOTICE.txt", "sparky/nlp/wordfreq-NOTICE.txt").joinToString("\n\n") { path ->
                        context.assets.open(path).bufferedReader().use { it.readText() }
                    }
                }.getOrElse { "Lizenzdatei konnte nicht geöffnet werden. Bitte erneut versuchen." }
            },
        )
        Preference(
            icon = Icons.Outlined.Description,
            title = stringRes(R.string.about__project_license__title),
            summary = stringRes(R.string.about__project_license__summary, "license_name" to "Apache 2.0"),
            onClick = { navController.navigate(Routes.Settings.ProjectLicense) },
        )
        Preference(
            icon = Icons.Outlined.Description,
            title = stringRes(id = R.string.about__third_party_licenses__title),
            summary = stringRes(id = R.string.about__third_party_licenses__summary),
            onClick = { navController.navigate(Routes.Settings.ThirdPartyLicenses) },
        )
    }
}
