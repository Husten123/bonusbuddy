package de.privat.kartenfach.ui

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.privat.kartenfach.backup.QrTransfer
import de.privat.kartenfach.barcode.BarcodeRenderer
import de.privat.kartenfach.barcode.CodeFormat
import de.privat.kartenfach.data.CardViewModel
import de.privat.kartenfach.data.SortMode
import de.privat.kartenfach.data.Sorting
import de.privat.kartenfach.data.isArchived
import de.privat.kartenfach.data.subtitle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Karten auswählen und als Folge von QR-Codes anzeigen. Das andere Handy scannt sie unter „Per QR-Code empfangen“. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrSendScreen(vm: CardViewModel, onBack: () -> Unit) {
    val all by vm.cards.collectAsStateWithLifecycle()
    val places by vm.places.collectAsStateWithLifecycle()
    val cards = remember(all) { Sorting.sort(all.filter { !it.isArchived() }, SortMode.NAME) }
    var selected by remember(cards) { mutableStateOf(cards.map { it.id }.toSet()) }
    var codes by remember { mutableStateOf<List<String>?>(null) }

    val shown = codes
    if (shown != null) {
        QrSlideshow(codes = shown, count = selected.size, onClose = { codes = null })
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Per QR-Code senden") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") } },
                actions = {
                    TextButton(onClick = {
                        selected = if (selected.size == cards.size) emptySet() else cards.map { it.id }.toSet()
                    }) { Text(if (selected.size == cards.size) "Keine" else "Alle") }
                },
            )
        },
        bottomBar = {
            Button(
                enabled = selected.isNotEmpty(),
                onClick = { codes = QrTransfer.encode(cards.filter { it.id in selected }, places) },
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(16.dp),
            ) { Text("${selected.size} Karten als QR-Code zeigen") }
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            item {
                Text(
                    "Logos und Bildausschnitte werden nicht mitgeschickt – Logos holt sich BonusBuddy auf dem anderen Handy " +
                        "automatisch aus der installierten App.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                )
            }
            items(cards, key = { it.id }) { card ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { selected = if (card.id in selected) selected - card.id else selected + card.id }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = card.id in selected, onCheckedChange = null)
                    Spacer(Modifier.width(8.dp))
                    LogoBox(card.packageName, card.logoPath, card.storeName, card.color, 34.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(card.storeName)
                        Text(card.subtitle(), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** Zeigt die QR-Codes nacheinander (automatisch weiter, oder per Pfeil). */
@Composable
private fun QrSlideshow(codes: List<String>, count: Int, onClose: () -> Unit) {
    var index by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(codes.size > 1) }
    FullBrightness()
    BackHandler(onBack = onClose)

    LaunchedEffect(playing, codes) {
        while (playing && codes.size > 1) {
            delay(1400)
            index = (index + 1) % codes.size
        }
    }
    val bitmap = remember(index, codes) { BarcodeRenderer.render(codes[index], CodeFormat.QR_CODE, 900, 900) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.White)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("$count Karten senden", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Color.Black)
        Text(
            "Auf dem anderen Handy: BonusBuddy → Einstellungen → „Per QR-Code empfangen“ und auf diesen Bildschirm halten." +
                if (codes.size > 1) " Die Codes wechseln automatisch." else "",
            textAlign = TextAlign.Center,
            fontSize = 13.sp,
            color = Color.DarkGray,
        )
        Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
            bitmap?.let { Image(it.asImageBitmap(), contentDescription = "QR-Code ${index + 1} von ${codes.size}", modifier = Modifier.fillMaxSize()) }
        }
        Text("Code ${index + 1} von ${codes.size}", fontWeight = FontWeight.Bold, color = Color.Black)
        if (codes.size > 1) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { playing = false; index = (index - 1 + codes.size) % codes.size }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Vorheriger Code", tint = Color.Black)
                }
                IconButton(onClick = { playing = !playing }) {
                    Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = if (playing) "Anhalten" else "Abspielen", tint = Color.Black)
                }
                IconButton(onClick = { playing = false; index = (index + 1) % codes.size }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Nächster Code", tint = Color.Black)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        FilledTonalButton(onClick = onClose) { Text("Fertig") }
    }
}

/** Scannt die QR-Codes vom anderen Handy, sammelt alle Teile und übernimmt dann die Karten. */
@Composable
fun QrReceiveScreen(vm: CardViewModel, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val receiver = remember { QrTransfer.Receiver() }
    var received by remember { mutableIntStateOf(0) }
    var total by remember { mutableIntStateOf(0) }
    var importing by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf<String?>(null) }
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasPermission = it }
    LaunchedEffect(Unit) { if (!hasPermission) permission.launch(Manifest.permission.CAMERA) }
    BackHandler(onBack = onDone)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (hasPermission && !importing) {
            CameraPreview(once = false) { barcode ->
                val raw = barcode.rawValue ?: return@CameraPreview
                if (!receiver.isTransferCode(raw)) {
                    hint = "Das ist kein BonusBuddy-Übertragungscode."
                    return@CameraPreview
                }
                if (receiver.offer(raw)) {
                    hint = null
                    received = receiver.received
                    total = receiver.total
                    if (receiver.complete) {
                        importing = true
                        scope.launch {
                            val msg = try {
                                val (added, skipped) = QrTransfer.import(context, receiver.payload())
                                if (skipped > 0) "$added Karten übernommen, $skipped waren schon da." else "$added Karten übernommen."
                            } catch (e: Exception) {
                                "Die Übertragung war unvollständig oder beschädigt. Bitte noch einmal scannen."
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            onDone()
                        }
                    }
                }
            }
            Box(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(0.8f)
                    .aspectRatio(1f)
                    .border(3.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(20.dp)),
            )
        }
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 28.dp, start = 24.dp, end = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                when {
                    !hasPermission -> "Ohne Kamera-Berechtigung kann nicht empfangen werden."
                    importing -> "Karten werden übernommen …"
                    total == 0 -> "Halte die Kamera auf die QR-Codes des anderen Handys"
                    else -> "$received von $total Codes empfangen – weiter draufhalten"
                },
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            if (total > 0) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(progress = { received.toFloat() / total }, modifier = Modifier.fillMaxWidth())
            }
            hint?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = Color(0xFFFFCC80), fontSize = 13.sp, textAlign = TextAlign.Center)
            }
        }
        FilledTonalButton(
            onClick = onDone,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 32.dp),
        ) { Text("Abbrechen") }
    }
}
