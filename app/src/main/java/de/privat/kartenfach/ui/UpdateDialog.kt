package de.privat.kartenfach.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.privat.kartenfach.BuildConfig
import de.privat.kartenfach.update.Updater
import kotlinx.coroutines.launch

/** „Update verfügbar“ – lädt die neue Version von GitHub und startet die Installation. */
@Composable
fun UpdateDialog(release: Updater.Release, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableFloatStateOf(0f) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Update verfügbar") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text("Version ${release.versionName} ist da (du hast ${BuildConfig.VERSION_NAME}).")
                if (release.notes.isNotBlank()) {
                    Text("Was ist neu:", fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
                    Text(release.notes, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (busy) {
                    Text("Wird heruntergeladen …", fontSize = 13.sp)
                    if (progress >= 0f) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    else LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy,
                onClick = {
                    if (!Updater.canInstall(context)) {
                        Toast.makeText(
                            context,
                            "Bitte erlaube BonusBuddy einmalig, Apps zu installieren – danach erneut auf „Aktualisieren“ tippen.",
                            Toast.LENGTH_LONG,
                        ).show()
                        Updater.openInstallPermission(context)
                        return@Button
                    }
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            val apk = Updater.download(context, release) { p -> progress = p }
                            Updater.install(context, apk)
                            onDismiss()
                        } catch (e: Exception) {
                            error = "Download fehlgeschlagen. Bitte später noch einmal versuchen."
                        } finally {
                            busy = false
                        }
                    }
                },
            ) { Text("Aktualisieren") }
        },
        dismissButton = {
            // „Später“ heißt später: beim nächsten Start (frühestens nach 6 Stunden) wird wieder gefragt
            TextButton(enabled = !busy, onClick = onDismiss) { Text("Später") }
        },
    )
}
