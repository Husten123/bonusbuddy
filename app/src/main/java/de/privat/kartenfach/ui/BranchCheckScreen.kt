package de.privat.kartenfach.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.privat.kartenfach.data.AppStatus
import de.privat.kartenfach.data.BranchCheck
import de.privat.kartenfach.data.BranchReport
import de.privat.kartenfach.data.CardViewModel

/**
 * Filial-Check: zeigt für jede Karte, welche Filialen BonusBuddy kennt, wie weit die nächste ist
 * und ob die Original-App passt. So sieht man sofort, warum eine Karte nicht „In der Nähe“ erscheint.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BranchCheckScreen(vm: CardViewModel, onEdit: (Long) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val refreshing by vm.isRefreshing.collectAsStateWithLifecycle()
    val location by vm.location.collectAsStateWithLifecycle()
    val region by vm.region.collectAsStateWithLifecycle()
    var round by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<BranchCheck?>(null) }

    // Neu rechnen, sobald Standort oder Offline-Daten da sind (oder auf Knopfdruck)
    LaunchedEffect(round, location, region, refreshing) {
        if (!refreshing) result = vm.branchCheck()
    }
    LaunchedEffect(Unit) { vm.refreshLocation() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Filial-Check") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") }
                },
                actions = {
                    IconButton(onClick = { vm.refreshLocation(); round++ }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Neu prüfen")
                    }
                },
            )
        },
    ) { padding ->
        val check = result
        LazyColumn(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "summary") {
                Section(null) {
                    if (refreshing || check == null) {
                        Text("Standort und Filialen werden geprüft …", fontSize = 13.sp)
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    if (check != null) {
                        val ok = check.reports.count { it.problem == null && (it.offline + it.saved) > 0 }
                        Text("$ok von ${check.reports.size} Karten haben eine bekannte Filiale", fontWeight = FontWeight.Bold)
                        Text(
                            "Offline-Orte: ${check.offlinePlaces} " +
                                (if (check.downloaded == 0) "(nur die eingebauten Wittenberg-Beispiele – noch kein Bundesland geladen)"
                                else "(davon ${check.downloaded} heruntergeladen)"),
                            fontSize = 13.sp,
                        )
                        Text(
                            when {
                                !check.locationEnabled -> "Standorterkennung ist aus – Entfernungen werden nicht berechnet."
                                !check.hasLocation -> "Kein Standort ermittelt – Entfernungen fehlen."
                                else -> "Erkennungsradius: ${check.radius} m"
                            },
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (check != null) {
                items(check.reports, key = { it.card.id }) { report ->
                    ReportCard(
                        report = report,
                        radius = check.radius,
                        onEdit = { onEdit(report.card.id) },
                        onLinkApp = {
                            report.knownApp?.let { vm.linkApp(report.card, it); round++ }
                        },
                        onInstall = { report.knownApp?.let { openStore(context, it) } },
                    )
                }
            }
            item(key = "end") { Spacer(Modifier.padding(12.dp)) }
        }
    }
}

@Composable
private fun ReportCard(
    report: BranchReport,
    radius: Int,
    onEdit: () -> Unit,
    onLinkApp: () -> Unit,
    onInstall: () -> Unit,
) {
    val ok = report.problem == null && (report.offline + report.saved) > 0
    Section(null) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onEdit),
        ) {
            LogoBox(report.card.packageName, report.card.logoPath, report.card.storeName, report.card.color, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(report.card.storeName, fontWeight = FontWeight.Bold)
                Text(
                    if (report.template != null && report.template != report.card.storeName) "Vorlage: ${report.template}" else "Sucht nach: ${report.searchFor}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(if (ok) "✓" else "!", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = if (ok) Color(0xFF2E7D32) else Color(0xFFE65100))
        }
        if (report.template != null && report.template != report.card.storeName) {
            Line("Sucht nach", report.searchFor)
        }
        Line("Filialen offline", "${report.offline}")
        if (report.saved > 0) Line("Gespeichert/eigene", "${report.saved}")
        report.nearestMeters?.let { d ->
            Line("Nächste", "${report.nearestName ?: "Filiale"} · ${formatDistance(d)}" + if (d <= radius) " ✓" else "")
        }
        Line("App", report.appStatus.label)
        report.problem?.let {
            Text(it, fontSize = 13.sp, color = Color(0xFFE65100))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (report.appStatus == AppStatus.INSTALLED_NOT_LINKED) {
                FilledTonalButton(onClick = onLinkApp) { Text("App verknüpfen") }
            }
            if (report.appStatus == AppStatus.NOT_INSTALLED || report.appStatus == AppStatus.LINKED_MISSING) {
                TextButton(onClick = onInstall) { Text("App installieren") }
            }
            TextButton(onClick = onEdit) { Text("Karte bearbeiten") }
        }
    }
}

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.42f))
        Text(value, fontSize = 13.sp, modifier = Modifier.weight(0.58f))
    }
}

private fun formatDistance(m: Double): String =
    if (m < 1000) "${m.toInt()} m" else String.format(java.util.Locale.GERMANY, "%.1f km", m / 1000)

private fun openStore(context: android.content.Context, pkg: String) {
    val market = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=$pkg"))
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(market)
    } catch (e: Exception) {
        runCatching {
            context.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
