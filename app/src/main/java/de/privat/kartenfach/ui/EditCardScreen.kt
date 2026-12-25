package de.privat.kartenfach.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddLocation
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.privat.kartenfach.IntentRouter
import de.privat.kartenfach.barcode.BarcodeRenderer
import de.privat.kartenfach.barcode.CodeFormat
import de.privat.kartenfach.barcode.ScanResult
import de.privat.kartenfach.barcode.Totp
import de.privat.kartenfach.barcode.scanImageAll
import de.privat.kartenfach.data.Card
import de.privat.kartenfach.data.CardViewModel
import de.privat.kartenfach.data.KIND_DYNAMIC
import de.privat.kartenfach.data.KIND_STATIC
import de.privat.kartenfach.data.KIND_TEMPORARY
import de.privat.kartenfach.data.KIND_TOTP
import de.privat.kartenfach.data.POI_RAILWAY
import de.privat.kartenfach.data.POI_FUEL
import de.privat.kartenfach.data.Logos
import de.privat.kartenfach.data.Place
import de.privat.kartenfach.data.Providers
import de.privat.kartenfach.data.TYPE_APP_LINK
import de.privat.kartenfach.data.TYPE_CODE
import de.privat.kartenfach.data.formatDate
import de.privat.kartenfach.data.isArchived
import de.privat.kartenfach.data.parseDate
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.privat.kartenfach.location.Freigabe
import de.privat.kartenfach.location.Ortung
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditCardScreen(
    vm: CardViewModel,
    cardId: Long,
    providerIndex: Int,
    fromShare: Boolean,
    onDone: () -> Unit,
    onDeleted: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val haptics = LocalHapticFeedback.current
    val isNew = cardId == 0L
    val provider = Providers.all.getOrNull(providerIndex)

    // Formularzustand (überlebt Drehen des Bildschirms)
    var loaded by rememberSaveable { mutableStateOf(isNew) }
    var type by rememberSaveable { mutableStateOf(TYPE_CODE) }
    var kind by rememberSaveable { mutableStateOf(KIND_STATIC) }
    var expiryText by rememberSaveable { mutableStateOf("") }
    var totpSecret by rememberSaveable { mutableStateOf("") }
    var storeName by rememberSaveable { mutableStateOf(provider?.name ?: "") }
    var label by rememberSaveable { mutableStateOf("") }
    var number by rememberSaveable { mutableStateOf("") }
    var formatName by rememberSaveable { mutableStateOf(CodeFormat.CODE_128.name) }
    var formatChosen by rememberSaveable { mutableStateOf(!isNew) }
    var color by rememberSaveable { mutableIntStateOf(provider?.color ?: Providers.palette.first()) }
    var hexText by rememberSaveable { mutableStateOf("") }
    var packageName by rememberSaveable { mutableStateOf<String?>(null) }
    var logoPath by rememberSaveable { mutableStateOf<String?>(null) }
    var imagePath by rememberSaveable { mutableStateOf<String?>(null) }
    var favorite by rememberSaveable { mutableStateOf(false) }
    var poiType by rememberSaveable { mutableStateOf<String?>(null) }
    var storeQuery by rememberSaveable { mutableStateOf("") }
    var filialInfo by remember { mutableStateOf("") }
    var autoLinkTried by rememberSaveable { mutableStateOf(!isNew) }

    val places = remember { mutableStateListOf<Place>() }
    var placesLoaded by remember { mutableStateOf(isNew) }

    var original by remember { mutableStateOf<Card?>(null) }
    var showScanner by remember { mutableStateOf(false) }
    var showAppPicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showPlaceDialog by remember { mutableStateOf(false) }
    var formatMenuOpen by remember { mutableStateOf(false) }
    var codeChoices by remember { mutableStateOf<List<ScanResult>>(emptyList()) }

    val isAppLink = type == TYPE_APP_LINK
    val format = CodeFormat.fromName(formatName)
    val linkedAppLabel = remember(packageName) { packageName?.let { appLabel(context, it) } }
    val hasLogo = logoPath != null || linkedAppLabel != null
    val knownPackage = remember(storeName) { Providers.byName(storeName)?.packages?.firstOrNull() }
    val renderable = number.isNotBlank() && BarcodeRenderer.isValid(number, format)

    fun message(text: String) {
        scope.launch { snackbar.showSnackbar(text) }
    }

    /** Farbe automatisch aus dem aktuellen Logo übernehmen. */
    fun applyLogoColor(pkg: String?, path: String?, notify: Boolean = false) {
        scope.launch {
            val c = Logos.colorFor(context, pkg, path)
            if (c != null) {
                color = c
            } else if (notify) {
                snackbar.showSnackbar("Kein Logo vorhanden – verknüpfe eine App oder wähle ein Bild.")
            }
        }
    }

    // Bestehende Karte laden
    LaunchedEffect(cardId) {
        if (!isNew) {
            val card = vm.getCard(cardId)
            original = card
            if (card != null && !loaded) {
                type = card.type ?: TYPE_CODE
                kind = card.kind ?: KIND_STATIC
                expiryText = card.expiresAt?.let { formatDate(it) } ?: ""
                totpSecret = card.totpSecret ?: ""
                storeName = card.storeName
                label = card.label
                number = card.number
                formatName = card.format
                color = card.color
                packageName = card.packageName
                logoPath = card.logoPath
                imagePath = card.imagePath
                favorite = card.favorite
                poiType = card.poiType
                storeQuery = card.storeQuery.orEmpty()
                loaded = true
            }
            if (!placesLoaded) {
                places.clear()
                places.addAll(vm.manualPlaces(cardId))
                placesLoaded = true
            }
        }
    }

    // Vorschau: Welche Filialen gehören zu dieser Karte? (kurz warten, solange getippt wird)
    val filialdaten by vm.daten.collectAsStateWithLifecycle()
    LaunchedEffect(storeName, packageName, poiType, storeQuery, filialdaten) {
        kotlinx.coroutines.delay(300)
        filialInfo = vm.filialVorschau(storeName, packageName, poiType, storeQuery)
    }

    // Neue Karte: passende App suchen → Logo + Farbe automatisch
    LaunchedEffect(Unit) {
        if (!autoLinkTried && provider != null) {
            autoLinkTried = true
            val apps = InstalledAppsCache.labels(context)
            val pkg = Providers.findInstalledPackage(context, provider.name, apps)
            if (pkg != null && packageName == null) {
                packageName = pkg
                if (logoPath == null) applyLogoColor(pkg, null)
            }
        }
    }

    fun applyScan(result: ScanResult) {
        scope.launch {
            // Ein „Authenticator einrichten“-QR (otpauth) wird als Zeitcode erkannt
            if (Totp.isTotp(result.value)) {
                totpSecret = result.value
                kind = KIND_TOTP
                formatName = result.format.name
                formatChosen = true
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                snackbar.showSnackbar("Zeitcode (TOTP) erkannt – wird live berechnet.")
                return@launch
            }
            number = result.value
            formatName = result.format.name
            formatChosen = true
            // Lässt sich der Code nicht verlustfrei neu zeichnen? Dann Bildausschnitt merken.
            imagePath = if (!BarcodeRenderer.isValid(result.value, result.format) && result.crop != null) {
                Logos.saveBitmap(context, result.crop, "codes")
            } else null
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            snackbar.showSnackbar(
                if (imagePath != null) "Code erkannt – wird als Bildausschnitt gespeichert."
                else "Code erkannt (${result.format.displayName})"
            )
        }
    }

    fun importImage(uri: android.net.Uri) {
        scope.launch {
            snackbar.showSnackbar("Bild wird auf Codes geprüft …")
            val results = runCatching { scanImageAll(context, uri) }.getOrNull()
            when {
                results == null -> snackbar.showSnackbar("Das Bild konnte nicht gelesen werden.")
                results.isEmpty() -> snackbar.showSnackbar(
                    "Im Bild wurde kein Code erkannt. Ist der Screenshot schwarz? Dann sperrt die App Screenshots."
                )
                results.size == 1 -> applyScan(results.first())
                else -> codeChoices = results
            }
        }
    }

    // Aus einer anderen App geteiltes Bild
    LaunchedEffect(fromShare) {
        if (fromShare) {
            IntentRouter.sharedImage.value?.let { uri ->
                IntentRouter.sharedImage.value = null
                importImage(uri)
            }
        }
    }

    val pickScreenshot = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) importImage(uri)
    }

    val pickLogo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val path = Logos.saveFromUri(context, uri)
                if (path != null) {
                    logoPath = path
                    applyLogoColor(packageName, path)
                } else {
                    snackbar.showSnackbar("Das Logo konnte nicht geladen werden.")
                }
            }
        }
    }

    fun save() {
        val expiresAt = if (kind == KIND_TEMPORARY) parseDate(expiryText) else null
        val isTotp = !isAppLink && kind == KIND_TOTP
        val others = vm.cards.value.filter { it.id != (original?.id ?: 0L) && !it.isArchived() }
        val duplicate = others.any {
            if (isAppLink) it.packageName != null && it.packageName == packageName && it.number.isBlank()
            else !isTotp && it.number == number.trim() && it.storeName.equals(storeName.trim(), ignoreCase = true)
        }
        val error = when {
            storeName.isBlank() -> "Bitte einen Namen eingeben."
            isAppLink && packageName == null -> "Wähle zuerst eine Original-App."
            isTotp && Totp.parse(totpSecret) == null -> "Gib einen gültigen otpauth-Link oder Base32-Seed ein."
            !isAppLink && !isTotp && number.isBlank() -> "Gib einen Code ein oder verknüpfe eine Original-App."
            !isAppLink && !isTotp && !renderable && imagePath == null -> "Die Nummer passt nicht zum Format ${format.displayName}."
            kind == KIND_TEMPORARY && !isAppLink && expiryText.isNotBlank() && expiresAt == null -> "Verwende das Format TT.MM.JJJJ HH:mm."
            duplicate -> "Für diesen Anbieter ist diese Karte schon gespeichert."
            else -> null
        }
        if (error != null) {
            message(error)
            return
        }
        val base = original
        vm.save(
            Card(
                id = base?.id ?: 0,
                storeName = storeName.trim(),
                label = label.trim(),
                // Bei Zeitcodes steht der aktuelle Code nicht fest – er wird live aus dem Seed berechnet
                number = if (isAppLink || isTotp) "" else number.trim(),
                format = format.name,
                color = color,
                packageName = packageName,
                favorite = favorite,
                useCount = base?.useCount ?: 0,
                lastUsed = base?.lastUsed ?: 0,
                createdAt = base?.createdAt ?: System.currentTimeMillis(),
                type = type,
                logoPath = logoPath,
                kind = if (isAppLink) null else kind,
                expiresAt = expiresAt,
                archived = base?.archived,
                position = base?.position,
                imagePath = if (isAppLink || isTotp || renderable) null else imagePath,
                totpSecret = if (isTotp) totpSecret.trim() else null,
                poiType = poiType,
                storeQuery = storeQuery.trim().ifEmpty { null },
            ),
            manualPlaces = places.toList(),
        ) { onDone() }
    }

    if (showScanner) {
        ScannerScreen(
            onResult = { result ->
                showScanner = false
                applyScan(result)
            },
            onCancel = { showScanner = false },
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(if (isNew) "Kundenkarte hinzufügen" else "Karte bearbeiten") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
                    }
                },
                actions = {
                    TextButton(onClick = { save() }) { Text("Speichern", fontWeight = FontWeight.Bold) }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Vorschau, genau wie auf der Startseite
            CardRow(
                storeName = storeName,
                subtitle = when {
                    label.isNotBlank() -> label
                    isAppLink -> "App-Verknüpfung"
                    else -> format.displayName
                },
                color = color,
                packageName = packageName,
                logoPath = logoPath,
                favorite = favorite,
            )

            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !isAppLink,
                    onClick = { type = TYPE_CODE },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                ) { Text("Mit Barcode / QR") }
                SegmentedButton(
                    selected = isAppLink,
                    onClick = { type = TYPE_APP_LINK },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                ) { Text("Nur App") }
            }

            // --- Code ---
            if (!isAppLink) {
                Section("Code erfassen") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FilledTonalButton(onClick = { showScanner = true }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.PhotoCamera, contentDescription = null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Kamera")
                        }
                        FilledTonalButton(
                            onClick = {
                                pickScreenshot.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Filled.Image, contentDescription = null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Screenshot")
                        }
                    }

                    OutlinedTextField(
                        value = number,
                        onValueChange = {
                            number = it.trim()
                            imagePath = null
                            if (!formatChosen) formatName = CodeFormat.guess(it).name
                        },
                        label = { Text("Kundennummer oder Codeinhalt") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Box {
                        OutlinedButton(onClick = { formatMenuOpen = true }) {
                            Text("Codeformat: ${format.displayName}")
                            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                        }
                        DropdownMenu(expanded = formatMenuOpen, onDismissRequest = { formatMenuOpen = false }) {
                            CodeFormat.entries.forEach { f ->
                                DropdownMenuItem(
                                    text = { Text(f.displayName) },
                                    onClick = {
                                        formatName = f.name
                                        formatChosen = true
                                        formatMenuOpen = false
                                    },
                                )
                            }
                        }
                    }

                    if (number.isNotBlank()) {
                        val img = imagePath
                        when {
                            renderable -> Surface(color = Color.White, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                                BarcodeImage(number, format, Modifier.fillMaxWidth().padding(14.dp))
                            }
                            img != null -> {
                                val bmp = remember(img) { android.graphics.BitmapFactory.decodeFile(img)?.asImageBitmap() }
                                if (bmp != null) {
                                    Surface(color = Color.White, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                                        Image(bmp, contentDescription = "Codebild", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).padding(14.dp))
                                    }
                                }
                                Text(
                                    "BonusBuddy kann den Code nicht verlustfrei neu erzeugen. Der Bildausschnitt wird gespeichert und ist evtl. nur eingeschränkt lesbar.",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            else -> Text(
                                "Format oder Inhalt ist nicht verlustfrei darstellbar. Prüfe Code und Format (meist passt Code 128).",
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 13.sp,
                            )
                        }
                    }

                    Text("Gültigkeit", style = MaterialTheme.typography.labelLarge)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        listOf(KIND_STATIC to "Statisch", KIND_DYNAMIC to "Dynamisch", KIND_TEMPORARY to "Befristet", KIND_TOTP to "Zeitcode")
                            .forEachIndexed { i, (k, text) ->
                                SegmentedButton(
                                    selected = kind == k,
                                    onClick = { kind = k },
                                    shape = SegmentedButtonDefaults.itemShape(index = i, count = 4),
                                ) { Text(text, fontSize = 12.sp) }
                            }
                    }
                    when (kind) {
                        KIND_DYNAMIC -> Hint("Bei dynamischen Codes öffnet BonusBuddy beim Antippen die Original-App. Für Zahlungs- und Einlösecodes immer die Original-App verwenden.")
                        KIND_TEMPORARY -> OutlinedTextField(
                            value = expiryText,
                            onValueChange = { expiryText = it },
                            label = { Text("Gültig bis (TT.MM.JJJJ HH:mm)") },
                            placeholder = { Text("31.12.2026 23:59") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        KIND_TOTP -> {
                            Hint(
                                "Zeitcode: BonusBuddy berechnet den Code laufend neu, sodass er an der Kasse immer aktuell ist. " +
                                    "Das geht nur, wenn DIR der Startwert (Seed) gehört – z. B. aus einem „Authenticator einrichten“-QR deines Programms. " +
                                    "Scanne diesen QR mit „Kamera“ oben, oder füge den otpauth-Link bzw. den Base32-Seed hier ein."
                            )
                            OutlinedTextField(
                                value = totpSecret,
                                onValueChange = { totpSecret = it.trim() },
                                label = { Text("otpauth-Link oder Seed") },
                                placeholder = { Text("otpauth://totp/… oder JBSWY3DPEHPK3PXP") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            val valid = remember(totpSecret) { Totp.parse(totpSecret) != null }
                            if (totpSecret.isNotBlank()) {
                                Text(
                                    if (valid) "Gültiger Startwert erkannt. Aktueller Code: ${remember(totpSecret) { Totp.parse(totpSecret)?.let { Totp.code(it) } } ?: "—"}"
                                    else "Das ist kein gültiger otpauth-Link oder Base32-Seed.",
                                    fontSize = 12.sp,
                                    color = if (valid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                        else -> Hint("Statisch: Der Code ändert sich nie, z. B. eine Kundenkarte aus Plastik.")
                    }
                }
            }

            // --- Karte ---
            Section("Karte") {
                OutlinedTextField(
                    value = storeName,
                    onValueChange = { storeName = it },
                    label = { Text("Anbietername") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Für wen? (optional)") },
                    placeholder = { Text("z. B. Anna") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // --- App & Logo ---
            Section("Original-App & Logo") {
                SettingRow(
                    title = "Original-App",
                    value = when {
                        packageName == null -> "Keine Original-App verknüpft"
                        linkedAppLabel == null -> "Original-App fehlt"
                        else -> linkedAppLabel
                    },
                ) {
                    if (packageName != null) {
                        IconButton(onClick = { packageName = null }) {
                            Icon(Icons.Filled.Close, contentDescription = "App-Zuordnung entfernen")
                        }
                    }
                    TextButton(onClick = { showAppPicker = true }) { Text("Auswählen") }
                }
                val missingPkg = packageName?.takeIf { linkedAppLabel == null } ?: knownPackage?.takeIf { packageName == null && appLabel(context, it) == null }
                if (missingPkg != null) {
                    OutlinedButton(onClick = { Shortcuts.openPlayStore(context, missingPkg) }) {
                        Text("Original-App installieren (Google Play)")
                    }
                }
                SettingRow(
                    title = "Logo",
                    value = when {
                        logoPath != null -> "Eigenes Logo ausgewählt"
                        linkedAppLabel != null -> "Symbol der Original-App"
                        else -> "Anfangsbuchstabe"
                    },
                ) {
                    if (logoPath != null) {
                        IconButton(onClick = {
                            logoPath = null
                            applyLogoColor(packageName, null)
                        }) { Icon(Icons.Filled.Close, contentDescription = "Standardlogo verwenden") }
                    }
                    TextButton(onClick = {
                        pickLogo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) { Text("Bild wählen") }
                }
            }

            // --- Farbe ---
            Section("Farbe") {
                if (hasLogo) {
                    FilledTonalButton(onClick = { applyLogoColor(packageName, logoPath, notify = true) }) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Farbe aus Logo")
                    }
                }
                val colors = remember(provider) { (listOfNotNull(provider?.color) + Providers.palette).distinct() }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    (listOf(color) + colors).distinct().forEach { c ->
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(c))
                                .border(
                                    width = if (c == color) 3.dp else 0.dp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    shape = CircleShape,
                                )
                                .clickable { color = c },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (c == color) {
                                Icon(Icons.Filled.Check, contentDescription = "Ausgewählt", tint = contentColorFor(c), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = hexText,
                        onValueChange = { hexText = it.take(7) },
                        label = { Text("Anbieterfarbe (#RRGGBB)") },
                        placeholder = { Text(String.format(Locale.US, "#%06X", color and 0xFFFFFF)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        val t = hexText.trim().let { if (it.startsWith("#")) it else "#$it" }
                        if (Regex("#[0-9a-fA-F]{6}").matches(t)) {
                            color = (0xFF000000 or t.substring(1).toLong(16)).toInt()
                            hexText = ""
                        } else {
                            message("Gib die Farbe als #RRGGBB ein.")
                        }
                    }) { Text("Übernehmen") }
                }
            }

            // --- Filialen ---
            Section("Filialen") {
                Hint("Bist du in der Nähe einer dieser Filialen, steht die Karte oben auf der Startseite.")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(null to "Geschäft", POI_RAILWAY to "Bahnhöfe", POI_FUEL to "Tankstellen")
                        .forEachIndexed { i, (type, label) ->
                            SegmentedButton(
                                selected = poiType == type,
                                onClick = { poiType = type },
                                shape = SegmentedButtonDefaults.itemShape(index = i, count = 3),
                            ) { Text(label, fontSize = 12.sp) }
                        }
                }
                if (filialInfo.isNotBlank()) Text(filialInfo, fontSize = 14.sp)
                if (poiType == null) {
                    OutlinedTextField(
                        value = storeQuery,
                        onValueChange = { storeQuery = it },
                        label = { Text("Name am Laden (nur wenn nötig)") },
                        placeholder = { Text("z. B. Lidl oder Takko, KiK") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                places.forEachIndexed { index, p ->
                    SettingRow(
                        title = p.label,
                        value = String.format(Locale.GERMANY, "%.5f, %.5f", p.lat, p.lon),
                    ) {
                        IconButton(onClick = { places.removeAt(index) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Filialstandort entfernen")
                        }
                    }
                }
                FilledTonalButton(onClick = { showPlaceDialog = true }) {
                    Icon(Icons.Filled.AddLocation, contentDescription = null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Filialstandort hinzufügen")
                }
            }

            Section(null) {
                SettingRow(title = "Favorit", value = "Erscheint im Bereich Favoriten und im Widget") {
                    Switch(checked = favorite, onCheckedChange = { favorite = it })
                }
            }

            if (!isNew) {
                Button(
                    onClick = { showDeleteConfirm = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Karte löschen")
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showAppPicker) {
        AppPickerDialog(
            storeName = storeName,
            onPick = { app ->
                showAppPicker = false
                packageName = app.packageName
                if (storeName.isBlank()) storeName = app.label
                if (logoPath == null) applyLogoColor(app.packageName, null)
            },
            onDismiss = { showAppPicker = false },
        )
    }

    if (codeChoices.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { codeChoices = emptyList() },
            title = { Text("Welchen Code möchtest du speichern?") },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(codeChoices) { _, choice ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable {
                                    codeChoices = emptyList()
                                    applyScan(choice)
                                }
                                .padding(10.dp),
                        ) {
                            val crop = choice.crop
                            if (crop != null) {
                                val bmp = remember(crop) { crop.asImageBitmap() }
                                Image(
                                    bmp,
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.White),
                                )
                                Spacer(Modifier.width(10.dp))
                            }
                            Column {
                                Text(choice.format.displayName, fontWeight = FontWeight.Bold)
                                Text(choice.value.take(40), fontSize = 12.sp, maxLines = 2)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { codeChoices = emptyList() }) { Text("Abbrechen") } },
        )
    }

    if (showPlaceDialog) {
        PlaceDialog(
            defaultName = storeName,
            onSave = { p ->
                places.add(p)
                showPlaceDialog = false
            },
            onDismiss = { showPlaceDialog = false },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Kundenkarte löschen?") },
            text = { Text("„$storeName“ wird aus BonusBuddy entfernt. Tipp: Mit „Archivieren“ kannst du sie stattdessen nur ausblenden.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    original?.let { vm.delete(it, onDeleted) }
                }) { Text("Löschen") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Abbrechen") }
            },
        )
    }
}

/** Dialog: Filiale mit aktuellem Standort oder Koordinaten hinzufügen. */
@Composable
private fun PlaceDialog(defaultName: String, onSave: (Place) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(defaultName) }
    var lat by remember { mutableStateOf("") }
    var lon by remember { mutableStateOf("") }
    var info by remember { mutableStateOf<String?>(null) }

    fun fillCurrent() {
        scope.launch {
            info = "Standort wird ermittelt …"
            val loc = Ortung.aktuell(context, maxAlterMs = 30_000)
            if (loc == null) {
                info = "Standort momentan nicht verfügbar."
            } else {
                lat = String.format(Locale.US, "%.6f", loc.latitude)
                lon = String.format(Locale.US, "%.6f", loc.longitude)
                info = null
            }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) fillCurrent() else info = "Ohne Standortfreigabe bitte Koordinaten eintragen."
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Filialstandort hinzufügen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Filialname") }, singleLine = true)
                FilledTonalButton(onClick = {
                    if (Ortung.freigabe(context) != Freigabe.KEINE) fillCurrent()
                    else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }) { Text("Aktuellen Standort übernehmen") }
                OutlinedTextField(
                    value = lat, onValueChange = { lat = it }, label = { Text("Breitengrad") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(
                    value = lon, onValueChange = { lon = it }, label = { Text("Längengrad") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                info?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val la = lat.replace(',', '.').toDoubleOrNull()
                val lo = lon.replace(',', '.').toDoubleOrNull()
                if (name.isBlank() || la == null || lo == null || la !in -90.0..90.0 || lo !in -180.0..180.0) {
                    info = "Prüfe Filialname und Koordinaten."
                } else {
                    onSave(Place(cardId = 0, label = name.trim(), lat = la, lon = lo))
                }
            }) { Text("Filiale speichern") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

@Composable
private fun Hint(text: String) {
    Text(text, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Abgerundeter Block mit optionaler Überschrift. */
@Composable
fun Section(title: String?, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (title != null) {
            Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
        content()
    }
}

@Composable
fun SettingRow(title: String, value: String, actions: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(title)
            if (value.isNotBlank()) {
                Text(value, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        actions()
    }
}
