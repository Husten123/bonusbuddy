package de.privat.kartenfach.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.privat.kartenfach.data.CardViewModel
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.filled.Search
import kotlinx.coroutines.launch
import de.privat.kartenfach.data.Provider
import de.privat.kartenfach.data.Providers

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProviderPickerScreen(
    vm: CardViewModel,
    onPick: (Int) -> Unit,
    onAppLinkCreated: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var showAppPicker by remember { mutableStateOf(false) }

    // Installierte Apps werden NICHT automatisch gescannt (das dauert) – erst auf Knopfdruck.
    var apps by remember { mutableStateOf(InstalledAppsCache.peek()) }
    var scanning by remember { mutableStateOf(false) }
    fun scanApps() {
        if (scanning || apps != null) return
        scanning = true
        scope.launch {
            apps = InstalledAppsCache.load(context)
            scanning = false
        }
    }

    val appFor: Map<String, InstalledApp> = remember(apps) {
        val list = apps ?: return@remember emptyMap()
        Providers.all.mapNotNull { p ->
            list.firstOrNull { Providers.appMatches(p.name, it.label) }?.let { p.name to it }
        }.toMap()
    }

    val filtered = remember(query) {
        val q = Providers.norm(query)
        Providers.all.withIndex().filter { (_, p) ->
            q.isBlank() || Providers.norm(p.name).contains(q) || p.storeNames.any { Providers.norm(it).contains(q) }
        }
    }
    val installed = filtered.filter { appFor.containsKey(it.value.name) }
    val grouped = filtered.groupBy { it.value.category }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Hinzufügen") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier
                .padding(padding)
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            item(key = "actions") {
                Column(Modifier.padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionTile(
                        icon = Icons.Filled.Apps,
                        title = "Nur App-Verknüpfung",
                        subtitle = "Ohne Barcode – öffnet direkt die App",
                        onClick = { showAppPicker = true },
                    )
                    ActionTile(
                        icon = Icons.Filled.CreditCard,
                        title = "Eigenes Geschäft",
                        subtitle = "Karte für ein Geschäft, das nicht in der Liste steht",
                        onClick = { onPick(-1) },
                    )
                    // Installierte Apps erst auf Wunsch durchsuchen (mit Ladebalken)
                    when {
                        scanning -> Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text("Installierte Apps werden durchsucht …", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                        apps == null -> ActionTile(
                            icon = Icons.Filled.Search,
                            title = "Installierte Apps anzeigen",
                            subtitle = "Zeigt deine Bonus-Apps mit Symbol oben an",
                            onClick = { scanApps() },
                        )
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Vorlage suchen (${Providers.all.size} Karten)") },
                        singleLine = true,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    )
                }
            }

            if (installed.isNotEmpty()) {
                item(key = "h-installed") { SectionHeader("Auf deinem Handy") }
                items(installed, key = { "i" + it.index }) { (index, provider) ->
                    ProviderRow(provider, appFor[provider.name]) { onPick(index) }
                }
            }

            grouped.forEach { (category, providers) ->
                item(key = "h-$category") { SectionHeader(category) }
                items(providers, key = { "p" + it.index }) { (index, provider) ->
                    ProviderRow(provider, appFor[provider.name]) { onPick(index) }
                }
            }
        }
    }

    if (showAppPicker) {
        AppPickerDialog(
            storeName = "",
            onPick = { app ->
                showAppPicker = false
                vm.createAppLink(app.label, app.packageName, onAppLinkCreated)
            },
            onDismiss = { showAppPicker = false },
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 18.dp, top = 18.dp, bottom = 6.dp),
    )
}

@Composable
private fun ActionTile(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, fontWeight = FontWeight.Bold)
            Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ProviderRow(provider: Provider, app: InstalledApp?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val icon = app?.icon
        if (icon != null) {
            Image(
                icon,
                contentDescription = null,
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White),
            )
        } else {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(provider.color)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    provider.name.take(1).uppercase(),
                    color = contentColorFor(provider.color),
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(provider.name)
            if (app != null) {
                Text("App installiert", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
