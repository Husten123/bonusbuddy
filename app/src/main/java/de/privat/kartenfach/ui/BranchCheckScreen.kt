package de.privat.kartenfach.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.size
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.privat.kartenfach.data.AppStatus
import de.privat.kartenfach.data.BranchCheck
import de.privat.kartenfach.data.BranchReport
import de.privat.kartenfach.data.CardViewModel
import de.privat.kartenfach.data.Filiale
import de.privat.kartenfach.data.formatDistance
import de.privat.kartenfach.data.zahl

/**
 * Filial-Check: zeigt für jede Karte die nächsten Filialen und ob die Original-App passt –
 * und was BonusBuddy rund um den eigenen Standort überhaupt kennt.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BranchCheckScreen(vm: CardViewModel, onEdit: (Long) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val location by vm.location.collectAsStateWithLifecycle()
    val daten by vm.daten.collectAsStateWithLifecycle()
    val cards by vm.cards.collectAsStateWithLifecycle()
    val status by vm.standortStatus.collectAsStateWithLifecycle()
    val misst by vm.misstGerade.collectAsStateWithLifecycle()
    val behebe = rememberStandortHilfe(vm)
    var result by remember { mutableStateOf<BranchCheck?>(null) }
    var alleOrte by remember { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        vm.ortungStart()
        onPauseOrDispose { vm.ortungStopp() }
    }
    // Rechnet neu, sobald sich Standort, Karten oder Filialdaten ändern
    LaunchedEffect(location, daten, cards) { result = vm.branchCheck() }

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
                    if (misst) CircularProgressIndicator(Modifier.padding(end = 14.dp).size(22.dp), strokeWidth = 2.dp)
                    else IconButton(onClick = { vm.standortNeuMessen {} }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Standort neu messen")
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
                    status?.let { st ->
                        Text(
                            st.text,
                            color = if (st.aktion != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = if (st.aktion != null) Modifier.fillMaxWidth().clickable { behebe(st.aktion) } else Modifier,
                        )
                    }
                    if (daten == null || check == null) {
                        Text("Filialdaten werden geladen …", fontSize = 13.sp)
                    } else {
                        val gut = check.reports.count { it.anzahl + it.eigene > 0 }
                        Text("$gut von ${check.reports.size} Karten haben Filialen", fontWeight = FontWeight.Bold)
                        Text(
                            "${zahl(check.orte)} Orte in ganz Deutschland, Stand ${standText(check.stand)}",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (check != null && location != null && daten != null) {
                item(key = "umgebung") {
                    Section("Was gibt es hier?") {
                        if (check.umgebung.isEmpty()) {
                            Text("Im Umkreis von 1 km ist kein Geschäft eingetragen.", fontSize = 13.sp)
                        }
                        (if (alleOrte) check.umgebung else check.umgebung.take(6)).forEach { FilialZeile(it) }
                        if (check.umgebung.size > 6) {
                            TextButton(onClick = { alleOrte = !alleOrte }) {
                                Text(if (alleOrte) "Weniger anzeigen" else "${check.umgebung.size - 6} weitere anzeigen")
                            }
                        }
                    }
                }
            }
            if (check != null && daten != null) {
                items(check.reports, key = { it.card.id }) { report ->
                    ReportCard(
                        report = report,
                        hatStandort = location != null,
                        onEdit = { onEdit(report.card.id) },
                        onLinkApp = { report.knownApp?.let { vm.linkApp(report.card, it) } },
                        onInstall = { report.knownApp?.let { openStore(context, it) } },
                    )
                }
            }
            item(key = "end") { Spacer(Modifier.padding(12.dp)) }
        }
    }
}

/** 20261225 → „25.12.2026“ */
fun standText(stand: Int): String = "%02d.%02d.%d".format(stand % 100, stand / 100 % 100, stand / 10_000)

@Composable
private fun FilialZeile(f: Filiale) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            if (f.strasse.isBlank()) f.name else "${f.name}, ${f.strasse}",
            fontSize = 13.sp,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(formatDistance(f.meter), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ReportCard(
    report: BranchReport,
    hatStandort: Boolean,
    onEdit: () -> Unit,
    onLinkApp: () -> Unit,
    onInstall: () -> Unit,
) {
    val hatFilialen = report.anzahl + report.eigene > 0
    Section(null) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onEdit),
        ) {
            Box(Modifier.clip(RoundedCornerShape(12.dp)).background(Color(report.card.color))) {
                LogoBox(report.card.packageName, report.card.logoPath, report.card.storeName, report.card.color, 40.dp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(report.card.storeName, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        report.inDerNaehe -> "In der Nähe"
                        hatFilialen -> "${zahl(report.anzahl + report.eigene)} Filialen · sucht nach ${report.suche}"
                        else -> "Keine Filialen gefunden"
                    },
                    fontSize = 12.sp,
                    maxLines = 2,
                    color = if (report.inDerNaehe || !hatFilialen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        report.naechste.forEach { FilialZeile(it) }
        if (!hatFilialen) {
            Text(
                if (report.suche.isBlank()) "Für diese Karte ist kein Geschäft hinterlegt. Trage beim Bearbeiten ein, wie der Laden heißt."
                else "Unter „${report.suche}“ gibt es keinen Eintrag. Trage beim Bearbeiten ein, wie der Laden heißt.",
                fontSize = 13.sp,
            )
        } else if (!hatStandort) {
            Text("Entfernungen erscheinen, sobald der Standort da ist.", fontSize = 13.sp)
        }
        when (report.appStatus) {
            AppStatus.INSTALLED_NOT_LINKED -> FilledTonalButton(onClick = onLinkApp) { Text("Installierte App verknüpfen") }
            AppStatus.LINKED_MISSING -> TextButton(onClick = onInstall) { Text("Verknüpfte App fehlt – im Play Store öffnen") }
            else -> Unit
        }
        if (!hatFilialen) FilledTonalButton(onClick = onEdit) { Text("Karte bearbeiten") }
    }
}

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
