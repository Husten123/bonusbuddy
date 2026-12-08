package de.privat.kartenfach.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.privat.kartenfach.R
import de.privat.kartenfach.data.Card
import de.privat.kartenfach.data.CardViewModel
import de.privat.kartenfach.data.SortMode
import de.privat.kartenfach.data.Sorting
import de.privat.kartenfach.data.isArchived
import de.privat.kartenfach.data.subtitle
import de.privat.kartenfach.ui.theme.Navy

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SimpleScaffold(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}, content: @Composable (PaddingValues) -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(title) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") }
                },
                actions = { actions() },
            )
        },
        content = content,
    )
}

/** Archivierte Kundenkarten: wiederherstellen oder endgültig löschen. */
@Composable
fun ArchiveScreen(vm: CardViewModel, onBack: () -> Unit) {
    val cards by vm.cards.collectAsStateWithLifecycle()
    val archived = remember(cards) { Sorting.sort(cards.filter { it.isArchived() }, SortMode.NAME) }
    var toDelete by remember { mutableStateOf<Card?>(null) }

    SimpleScaffold("Archivierte Kundenkarten", onBack) { padding ->
        if (archived.isEmpty()) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Das Archiv ist leer.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@SimpleScaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(padding),
        ) {
            itemsIndexed(archived, key = { _, c -> c.id }) { _, card ->
                CardRow(
                    storeName = card.storeName,
                    subtitle = card.subtitle(),
                    color = card.color,
                    packageName = card.packageName,
                    logoPath = card.logoPath,
                    favorite = card.favorite,
                ) { onColor ->
                    IconButton(onClick = { vm.setArchived(card.id, false) }) {
                        Icon(Icons.Filled.Unarchive, contentDescription = "Karte wiederherstellen", tint = onColor)
                    }
                    IconButton(onClick = { toDelete = card }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Karte löschen", tint = onColor)
                    }
                }
            }
        }
    }

    toDelete?.let { card ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Kundenkarte löschen?") },
            text = { Text("„${card.storeName}“ wird aus BonusBuddy entfernt.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.delete(card) {}
                    toDelete = null
                }) { Text("Löschen") }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Abbrechen") } },
        )
    }
}

/** Karten manuell sortieren – mit Pfeilen nach oben/unten. */
@Composable
fun SortScreen(vm: CardViewModel, onBack: () -> Unit) {
    val cards by vm.cards.collectAsStateWithLifecycle()
    val settings by vm.settingsStore.state.collectAsStateWithLifecycle()
    val order = remember { mutableStateListOf<Card>() }
    var initialized by remember { mutableStateOf(false) }

    LaunchedEffect(cards) {
        if (!initialized && cards.isNotEmpty()) {
            // Startet mit der aktuell sichtbaren Reihenfolge
            order.addAll(Sorting.sort(cards.filter { !it.isArchived() }, settings.sort))
            initialized = true
        }
    }

    SimpleScaffold(
        "Karten sortieren",
        onBack,
        actions = {
            TextButton(enabled = order.isNotEmpty(), onClick = {
                vm.saveOrder(order.map { it.id })
                onBack()
            }) { Text("Speichern", fontWeight = FontWeight.Bold) }
        },
    ) { padding ->
        if (order.isEmpty()) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Es gibt noch keine Karten zum Sortieren.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@SimpleScaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(padding),
        ) {
            item {
                Text(
                    "Mit den Pfeilen verschieben. Beim Speichern wird die Sortierung auf „Manuell“ gestellt.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            itemsIndexed(order, key = { _, c -> c.id }) { index, card ->
                CardRow(
                    storeName = card.storeName,
                    subtitle = card.subtitle(),
                    color = card.color,
                    packageName = card.packageName,
                    logoPath = card.logoPath,
                    favorite = card.favorite,
                    modifier = Modifier.animateItem(),
                ) { onColor ->
                    IconButton(enabled = index > 0, onClick = { order.add(index - 1, order.removeAt(index)) }) {
                        Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "${card.storeName} nach oben", tint = onColor)
                    }
                    IconButton(enabled = index < order.lastIndex, onClick = { order.add(index + 1, order.removeAt(index)) }) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "${card.storeName} nach unten", tint = onColor)
                    }
                }
            }
        }
    }
}

/** Willkommensbildschirm beim ersten Start. */
@Composable
fun WelcomeScreen(onStart: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painterResource(R.mipmap.ic_launcher_image),
            contentDescription = null,
            modifier = Modifier
                .size(148.dp)
                .clip(RoundedCornerShape(36.dp)),
        )
        Spacer(Modifier.height(28.dp))
        Text("Willkommen bei BonusBuddy", fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(
            "Alle Kundenkarten und Bonus-Apps an einem Ort. Scanne deine Karten mit der Kamera, " +
                "übernimm sie aus Screenshots oder verknüpfe installierte Bonus-Apps.\n\n" +
                "Deine Karten bleiben auf deinem Handy – ohne Konto, ohne Cloud.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(32.dp))
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) { Text("Los geht's") }
    }
}
