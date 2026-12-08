package de.privat.kartenfach.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import de.privat.kartenfach.data.Providers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class InstalledApp(val label: String, val packageName: String, val icon: ImageBitmap?)

/**
 * Hält das Ergebnis des App-Scans für die Sitzung, damit das langsame Durchsuchen
 * (alle Apps samt Symbolen) nur einmal passiert.
 */
object InstalledAppsCache {
    @Volatile
    private var cached: List<InstalledApp>? = null

    /** Bereits gescannt? Dann sofort verfügbar. */
    fun peek(): List<InstalledApp>? = cached

    /** Lädt (oder liefert aus dem Cache) die installierten Apps mit Symbol. */
    suspend fun load(context: Context): List<InstalledApp> =
        cached ?: loadLauncherApps(context, withIcons = true).also { cached = it }

    /** Paketname/Name-Paare – aus dem Cache, sonst ein leichter Scan ohne Symbole. */
    suspend fun labels(context: Context): List<Pair<String, String>> =
        (cached ?: loadLauncherApps(context, withIcons = false)).map { it.packageName to it.label }
}

/** Alle Apps mit Symbol im App-Drawer, alphabetisch sortiert. */
suspend fun loadLauncherApps(context: Context, withIcons: Boolean): List<InstalledApp> =
    withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        pm.queryIntentActivities(intent, 0)
            .asSequence()
            .filter { it.activityInfo.packageName != context.packageName }
            .distinctBy { it.activityInfo.packageName }
            .map { info ->
                InstalledApp(
                    label = info.loadLabel(pm).toString(),
                    packageName = info.activityInfo.packageName,
                    icon = if (withIcons) {
                        runCatching { info.loadIcon(pm).toBitmap(96, 96).asImageBitmap() }.getOrNull()
                    } else null,
                )
            }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

/** Auswahl der Original-App. Passende Apps (z. B. „PAYBACK“) stehen oben. */
@Composable
fun AppPickerDialog(
    storeName: String,
    onPick: (InstalledApp) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val apps by produceState<List<InstalledApp>?>(initialValue = InstalledAppsCache.peek()) {
        if (value == null) value = InstalledAppsCache.load(context)
    }
    var query by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Original-App verknüpfen") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("App suchen") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                val list = apps
                if (list == null) {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    val shown = remember(list, query, storeName) {
                        list
                            .filter { query.isBlank() || it.label.contains(query, ignoreCase = true) }
                            .sortedByDescending { Providers.appMatches(storeName, it.label) }
                    }
                    if (shown.isEmpty()) {
                        Text(
                            "Keine passende App gefunden.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 16.dp),
                        )
                    }
                    LazyColumn(Modifier.heightIn(max = 420.dp).padding(top = 8.dp)) {
                        items(shown, key = { it.packageName }) { app ->
                            ListItem(
                                headlineContent = { Text(app.label) },
                                leadingContent = {
                                    app.icon?.let {
                                        Image(it, contentDescription = null, modifier = Modifier.size(36.dp))
                                    }
                                },
                                modifier = Modifier.clickable { onPick(app) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
