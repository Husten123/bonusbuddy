package de.privat.kartenfach.ui

import android.Manifest
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.privat.kartenfach.backup.Backup
import de.privat.kartenfach.data.CardViewModel
import de.privat.kartenfach.location.OsmSearch
import de.privat.kartenfach.location.Region
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MenuAnchorType
import androidx.compose.runtime.LaunchedEffect
import de.privat.kartenfach.data.HomeView
import de.privat.kartenfach.data.SortMode
import de.privat.kartenfach.data.ThemeMode
import de.privat.kartenfach.data.isArchived
import kotlinx.coroutines.launch

private enum class BackupMode { EXPORT, IMPORT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    vm: CardViewModel,
    onBack: () -> Unit,
    onArchive: () -> Unit,
    onSort: () -> Unit,
    onBranchCheck: () -> Unit,
    onSendQr: () -> Unit,
    onReceiveQr: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by vm.settingsStore.state.collectAsStateWithLifecycle()
    val cards by vm.cards.collectAsStateWithLifecycle()
    val download by vm.downloadProgress.collectAsStateWithLifecycle()
    val downloadedCount by vm.downloadedCount.collectAsStateWithLifecycle()
    val recommended by vm.recommendedState.collectAsStateWithLifecycle()
    val store = vm.settingsStore

    // Bundesland am aktuellen Standort einmal erkennen (für die Empfehlung)
    LaunchedEffect(Unit) { vm.detectState {} }

    var choice by remember { mutableStateOf<String?>(null) }
    var showOsmConsent by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<Pair<String, String>?>(null) }
    var autoUpdate by remember { mutableStateOf(de.privat.kartenfach.update.Updater.isAutoEnabled(context)) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var foundUpdate by remember { mutableStateOf<de.privat.kartenfach.update.Updater.Release?>(null) }
    var backupMode by remember { mutableStateOf<BackupMode?>(null) }
    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var radius by remember(settings.radiusMeters) { mutableFloatStateOf(settings.radiusMeters.toFloat()) }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) {
            store.update { it.copy(locationEnabled = true) }
            vm.refreshLocation()
        } else {
            toast("BonusBuddy bleibt ohne Standort nutzbar.")
        }
    }

    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) {
            pendingUri = uri
            backupMode = BackupMode.EXPORT
        }
    }
    val openImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val res = de.privat.kartenfach.backup.CardImport.import(context, uri)
                toast(res.message)
            }
        }
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pendingUri = uri
            backupMode = BackupMode.IMPORT
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Einstellungen") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Section("Aussehen") {
                ClickRow("Darstellung", settings.theme.label) { choice = "theme" }
                ClickRow("Startseitenansicht", settings.view.label) { choice = "view" }
                ClickRow("Sortierung", settings.sort.label) { choice = "sort" }
                SettingRow("Code beim ersten Tipp zeigen", "Aus: Im Kartenstapel klappt der erste Tipp die Karte nur auf") {
                    Switch(checked = settings.quickOpen, onCheckedChange = { v -> store.update { it.copy(quickOpen = v) } })
                }
                SettingRow("Kassenfokus", "Volle Helligkeit, Display bleibt an, solange ein Code gezeigt wird") {
                    Switch(checked = settings.checkoutFocus, onCheckedChange = { v -> store.update { it.copy(checkoutFocus = v) } })
                }
            }

            Section("Startseitenbereiche") {
                Text("Reihenfolge ändern und Bereiche ein- oder ausblenden.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                settings.sections.forEachIndexed { index, section ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(section.key.label, modifier = Modifier.weight(1f))
                        IconButton(enabled = index > 0, onClick = {
                            store.update { s -> s.copy(sections = s.sections.toMutableList().apply { add(index - 1, removeAt(index)) }) }
                        }) { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "${section.key.label} nach oben") }
                        IconButton(enabled = index < settings.sections.lastIndex, onClick = {
                            store.update { s -> s.copy(sections = s.sections.toMutableList().apply { add(index + 1, removeAt(index)) }) }
                        }) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "${section.key.label} nach unten") }
                        Switch(checked = section.visible, onCheckedChange = { v ->
                            store.update { s -> s.copy(sections = s.sections.map { if (it.key == section.key) it.copy(visible = v) else it }) }
                        })
                    }
                }
            }

            Section("Karten") {
                ClickRow("Karten manuell sortieren", "Reihenfolge selbst festlegen") { onSort() }
                ClickRow("Archiv", "${cards.count { it.isArchived() }} archivierte Kundenkarten") { onArchive() }
                ClickRow("Farben aus Logos neu übernehmen", "Hintergrundfarbe aller Karten aus ihrem Logo berechnen") {
                    vm.recolorAll { n -> toast("$n Karten neu eingefärbt") }
                }
            }

            Section("Standort") {
                ClickRow("Filial-Check", "Prüft für jede Karte die bekannten Filialen und die passende App") { onBranchCheck() }
                SettingRow("Standorterkennung", "Passende Karte in der Nähe einer Filiale vorschlagen") {
                    Switch(checked = settings.locationEnabled, onCheckedChange = { v ->
                        if (v) {
                            locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        } else {
                            store.update { it.copy(locationEnabled = false) }
                            vm.refreshLocation()
                        }
                    })
                }
                if (settings.locationEnabled) {
                    Text("Erkennungsradius · ${radius.toInt()} m")
                    Slider(
                        value = radius,
                        onValueChange = { radius = it },
                        onValueChangeFinished = { store.update { s -> s.copy(radiusMeters = radius.toInt()) } },
                        valueRange = 50f..1000f,
                        steps = 18,
                    )
                    Text(
                        "Bei „ungefährem Standort“ kann Android bis zu einigen hundert Metern danebenliegen – dann den Radius größer wählen.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SettingRow("Online-Filialsuche", "Filialen über OpenStreetMap finden (optional)") {
                        Switch(checked = settings.osmEnabled, onCheckedChange = { v ->
                            if (v) showOsmConsent = true else store.update { it.copy(osmEnabled = false) }
                        })
                    }
                    if (settings.osmEnabled) {
                        FilledTonalButton(onClick = { vm.refreshLocation(forceOsm = true); toast("Online-Filialsuche läuft – Ergebnis auf der Startseite") }) {
                            Text("Filialen jetzt suchen")
                        }
                    }
                    Text(
                        "Eigene Filialstandorte trägst du beim Bearbeiten einer Karte ein.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Section("Offline-Filialdaten") {
                Text(
                    "Lade ein Bundesland einmal herunter – danach funktioniert „In der Nähe“ ohne Internet " +
                        "und unabhängig vom Online-Server. Enthält auch Bahnhöfe und Tankstellen.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (downloadedCount > 0) {
                    Text("$downloadedCount Orte offline gespeichert", fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                }
                val progress = download
                if (progress != null) {
                    Text("Lädt … Kachel ${progress.done} von ${progress.total}", fontSize = 13.sp)
                    if (progress.total > 1) {
                        LinearProgressIndicator(
                            progress = { progress.done.toFloat() / progress.total },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    Text("Bitte nicht schließen, solange der Download läuft.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    StateDownloadPicker(
                        recommended = recommended,
                        onDownload = { region ->
                            toast("${region.name} wird geladen – das kann lange dauern …")
                            vm.downloadRegion(region) { toast(it) }
                        },
                    )
                    if (downloadedCount > 0) {
                        ClickRow("Heruntergeladene Orte löschen", "Eingebaute Daten und eigene Standorte bleiben") {
                            vm.clearRegion { toast(it) }
                        }
                    }
                }
                Text(
                    "⏱ Ein ganzes Bundesland kann bis zu 5 Stunden dauern (viele Kacheln, serverschonend geladen). " +
                        "Am besten im WLAN und mit Ladegerät starten. Daten © OpenStreetMap-Mitwirkende.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Section("Karten übertragen & importieren") {
                Text(
                    "Ohne Konto und ohne Internet: Karten per QR-Code an ein anderes Handy geben " +
                        "oder aus einer anderen Kundenkarten-App übernehmen.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ClickRow("Per QR-Code senden", "Zeigt QR-Codes, die das andere Handy scannt") { onSendQr() }
                ClickRow("Per QR-Code empfangen", "QR-Codes vom anderen Handy scannen") { onReceiveQr() }
                ClickRow("Aus anderer App importieren", "Catima-Export (.zip/.csv) oder CSV-/Textliste") {
                    openImport.launch(arrayOf("*/*"))
                }
            }

            Section("Datensicherung") {
                Text(
                    "Verschlüsselte Sicherung aller Karten, Logos und Filialen – z. B. für den Handywechsel. " +
                        "Merke dir das Sicherungspasswort gut.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ClickRow("Verschlüsselte Sicherung erstellen", "") { createBackup.launch("BonusBuddy-Sicherung.bbackup") }
                ClickRow("Sicherung wiederherstellen", "Fehlende Karten werden ergänzt, vorhandene bleiben") {
                    openBackup.launch(arrayOf("*/*"))
                }
            }

            Section("App-Update") {
                Text(
                    (if (de.privat.kartenfach.update.Updater.isTestChannel) "Testversion – bekommt jede neue Testversion von GitHub. "
                    else "Bekommt neue Versionen automatisch von GitHub. ") +
                        "Installiert ist ${de.privat.kartenfach.BuildConfig.VERSION_NAME}.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SettingRow("Automatisch nach Updates suchen", "Beim Start, höchstens alle 6 Stunden") {
                    Switch(checked = autoUpdate, onCheckedChange = { v ->
                        autoUpdate = v
                        de.privat.kartenfach.update.Updater.setAutoEnabled(context, v)
                    })
                }
                ClickRow("Jetzt nach Updates suchen", if (checkingUpdate) "Wird geprüft …" else "") {
                    if (!checkingUpdate) {
                        checkingUpdate = true
                        scope.launch {
                            when (val r = de.privat.kartenfach.update.Updater.check()) {
                                is de.privat.kartenfach.update.Updater.Check.Available -> foundUpdate = r.release
                                is de.privat.kartenfach.update.Updater.Check.UpToDate -> toast("Du hast schon die neueste Version.")
                                is de.privat.kartenfach.update.Updater.Check.Failed -> toast(r.message)
                            }
                            checkingUpdate = false
                        }
                    }
                }
            }

            Section("Über") {
                ClickRow("Über BonusBuddy", "Version ${de.privat.kartenfach.BuildConfig.VERSION_NAME}") { info = "Über BonusBuddy" to ABOUT }
                ClickRow("Datenschutz", "") { info = "Datenschutz" to PRIVACY }
                ClickRow("Open-Source-Lizenzen", "") { info = "Open-Source-Lizenzen" to LICENSES }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    // --- Dialoge ---

    foundUpdate?.let { UpdateDialog(release = it, onDismiss = { foundUpdate = null }) }

    when (choice) {
        "theme" -> ChoiceDialog("Darstellung", ThemeMode.entries.map { it.label }, settings.theme.ordinal, { choice = null }) { i ->
            store.update { it.copy(theme = ThemeMode.entries[i]) }
        }
        "view" -> ChoiceDialog("Startseitenansicht", HomeView.entries.map { it.label }, settings.view.ordinal, { choice = null }) { i ->
            store.update { it.copy(view = HomeView.entries[i]) }
        }
        "sort" -> ChoiceDialog("Sortierung", SortMode.entries.map { it.label }, settings.sort.ordinal, { choice = null }) { i ->
            store.update { it.copy(sort = SortMode.entries[i]) }
        }
    }

    if (showOsmConsent) {
        AlertDialog(
            onDismissRequest = { showOsmConsent = false },
            title = { Text("OpenStreetMap-Filialsuche aktivieren?") },
            text = {
                Text(
                    "BonusBuddy sendet einen auf etwa 100 Meter gerundeten Standort und den Suchradius per HTTPS an den " +
                        "Overpass-Dienst (overpass-api.de). Gefundene Filialen werden nur lokal gespeichert.\n\n" +
                        "Daten © OpenStreetMap-Mitwirkende, ODbL."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showOsmConsent = false
                    store.update { it.copy(osmEnabled = true) }
                    vm.refreshLocation(forceOsm = true)
                }) { Text("Aktivieren") }
            },
            dismissButton = { TextButton(onClick = { showOsmConsent = false }) { Text("Später") } },
        )
    }

    info?.let { (title, text) ->
        AlertDialog(
            onDismissRequest = { info = null },
            title = { Text(title) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(text) } },
            confirmButton = { TextButton(onClick = { info = null }) { Text("Schließen") } },
        )
    }

    val mode = backupMode
    val uri = pendingUri
    if (mode != null && uri != null) {
        PasswordDialog(
            title = if (mode == BackupMode.EXPORT) "Sicherungspasswort festlegen" else "Sicherungspasswort eingeben",
            confirm = mode == BackupMode.EXPORT,
            busy = busy,
            onDismiss = { backupMode = null; pendingUri = null },
        ) { password ->
            busy = true
            scope.launch {
                val result = if (mode == BackupMode.EXPORT) Backup.export(context, uri, password)
                else Backup.import(context, uri, password)
                password.fill(' ')
                busy = false
                backupMode = null
                pendingUri = null
                when (result) {
                    is Backup.Result.Ok -> toast(
                        if (mode == BackupMode.EXPORT) "Verschlüsselte Sicherung gespeichert (${result.added} Karten)."
                        else "${result.added} Karten hinzugefügt. Sicherung wiederhergestellt."
                    )
                    is Backup.Result.Error -> toast(result.message)
                }
            }
        }
    }
}

/** Bundesland über ein durchsuchbares Dropdown wählen und herunterladen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StateDownloadPicker(recommended: Region?, onDownload: (Region) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    var selected by remember(recommended) { mutableStateOf(recommended ?: OsmSearch.GERMAN_STATES.first()) }
    var search by remember { mutableStateOf("") }

    val filtered = remember(search) {
        if (search.isBlank()) OsmSearch.GERMAN_STATES
        else OsmSearch.GERMAN_STATES.filter { it.name.contains(search, ignoreCase = true) }
    }

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = selected.name + if (recommended?.name == selected.name) "  ★" else "",
            onValueChange = {},
            readOnly = true,
            label = { Text("Bundesland") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Suchen …") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            )
            recommended?.let { rec ->
                DropdownMenuItem(
                    text = { Text("${rec.name}  ★ Empfohlen (dein Standort)") },
                    onClick = { selected = rec; search = ""; expanded = false },
                )
            }
            filtered.forEach { region ->
                DropdownMenuItem(
                    text = { Text(region.name) },
                    onClick = { selected = region; search = ""; expanded = false },
                )
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    FilledTonalButton(
        onClick = { onDownload(selected) },
        modifier = Modifier.fillMaxWidth(),
    ) { Text("${selected.name} herunterladen") }
}

@Composable
private fun ClickRow(title: String, value: String, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
    ) {
        Text(title)
        if (value.isNotBlank()) Text(value, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ChoiceDialog(title: String, options: List<String>, selected: Int, onDismiss: () -> Unit, onSelect: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEachIndexed { i, label ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(i); onDismiss() },
                    ) {
                        RadioButton(selected = i == selected, onClick = { onSelect(i); onDismiss() })
                        Text(label)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Schließen") } },
    )
}

@Composable
private fun PasswordDialog(
    title: String,
    confirm: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (CharArray) -> Unit,
) {
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (confirm) {
                    Text("Merke dir das Sicherungspasswort. Du brauchst es beim Handywechsel.", fontSize = 13.sp)
                }
                OutlinedTextField(
                    value = pw, onValueChange = { pw = it }, label = { Text("Sicherungspasswort") },
                    singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                if (confirm) {
                    OutlinedTextField(
                        value = pw2, onValueChange = { pw2 = it }, label = { Text("Passwort wiederholen") },
                        singleLine = true, visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                }
                if (busy) Text(if (confirm) "Sicherung wird erstellt …" else "Sicherung wird geprüft …")
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                when {
                    confirm && (pw.length < 10 || pw != pw2) -> error = "Mindestens zehn Zeichen eingeben und wiederholen."
                    pw.isEmpty() -> error = "Sicherungspasswort eingeben."
                    else -> onSubmit(pw.toCharArray())
                }
            }) { Text("Weiter") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Abbrechen") } },
    )
}

private const val ABOUT = """BonusBuddy

Alle Kundenkarten und Bonus-Apps an einem Ort.

• Kundenkarten mit Barcode oder QR-Code, per Kamera, Screenshot oder Eingabe
• App-Verknüpfungen ohne Code
• Statische, dynamische und befristete Codes
• Standortvorschläge mit eigenen Filialen oder OpenStreetMap
• Verschlüsselte Sicherung, Widget und Startbildschirm-Verknüpfungen

BonusBuddy zeigt Symbole installierter Original-Apps oder eigene Kartenbilder. Sind beide nicht verfügbar, erscheinen Initialen. BonusBuddy ist unabhängig und nicht mit den Händlern verbunden."""

private const val PRIVACY = """BonusBuddy speichert deine Karten nur lokal im privaten App-Speicher deines Handys. Es gibt kein Konto und keine Cloud. Android-Cloud-Backup ist deaktiviert – nutze die verschlüsselte Sicherung.

Kamera: nur zum Scannen von Codes, Bilder werden nicht gespeichert (außer einem Codeausschnitt, wenn der Code nicht neu erzeugt werden kann).

Standort: nur wenn du die Standorterkennung einschaltest. Er wird auf dem Gerät mit deinen Filialen verglichen.

Internet: nur für die freiwillige Online-Filialsuche. Dabei erhält overpass-api.de (ersatzweise overpass.private.coffee) einen auf ca. 100 m gerundeten Standort und den Suchradius."""

private const val LICENSES = """ZXing (Barcode-Erzeugung) und AndroidX: Apache License 2.0.

Google ML Kit Barcode Scanning: Google APIs Terms of Service.

Filialdaten: © OpenStreetMap-Mitwirkende, verfügbar unter der Open Database License (ODbL), openstreetmap.org/copyright."""
