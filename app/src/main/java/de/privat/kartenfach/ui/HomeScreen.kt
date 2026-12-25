package de.privat.kartenfach.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.ViewWeek
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.privat.kartenfach.IntentRouter
import de.privat.kartenfach.barcode.CodeShape
import de.privat.kartenfach.data.Card
import de.privat.kartenfach.data.CardViewModel
import de.privat.kartenfach.data.HomeSectionData
import de.privat.kartenfach.data.HomeView
import de.privat.kartenfach.data.SectionKey
import de.privat.kartenfach.data.ShownCard
import de.privat.kartenfach.data.Sorting
import de.privat.kartenfach.data.codeFormat
import de.privat.kartenfach.data.formatDistance
import de.privat.kartenfach.data.isAppLink
import de.privat.kartenfach.data.isArchived
import de.privat.kartenfach.data.isDynamic
import de.privat.kartenfach.data.subtitle
import de.privat.kartenfach.ui.theme.DeepGreen
import kotlinx.coroutines.launch

/** Aktionen, die jede Kartendarstellung anbietet. */
class CardActions(
    val activate: (Card) -> Unit,
    val showCode: (Card) -> Unit,
    val openApp: (Card) -> Unit,
    val edit: (Card) -> Unit,
    val toggleFavorite: (Card) -> Unit,
    val archive: (Card) -> Unit,
    val pin: (Card) -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: CardViewModel,
    onAdd: () -> Unit,
    onEdit: (Long) -> Unit,
    onSettings: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by vm.settingsStore.state.collectAsStateWithLifecycle()
    val home by vm.home.collectAsStateWithLifecycle()
    val sections = home.sections
    val allCards by vm.cards.collectAsStateWithLifecycle()
    val status by vm.standortStatus.collectAsStateWithLifecycle()
    val behebeStandort = rememberStandortHilfe(vm)
    var pulling by remember { mutableStateOf(false) }
    val pullState = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
    val deepLink by IntentRouter.openCard.collectAsStateWithLifecycle()

    var query by rememberSaveable { mutableStateOf("") }
    var shownId by rememberSaveable { mutableStateOf<Long?>(null) }
    var expandedKey by rememberSaveable { mutableStateOf<String?>(null) }
    var viewMenu by remember { mutableStateOf(false) }

    // Solange die Startseite sichtbar ist, läuft die Ortung mit – im Hintergrund nie
    LifecycleResumeEffect(Unit) {
        vm.ortungStart()
        onPauseOrDispose { vm.ortungStopp() }
    }

    // Aufruf aus Widget oder Startbildschirm-Verknüpfung
    LaunchedEffect(deepLink, allCards) {
        val id = deepLink ?: return@LaunchedEffect
        val card = allCards.firstOrNull { it.id == id } ?: return@LaunchedEffect
        IntentRouter.openCard.value = null
        vm.markUsed(card.id)
        if (card.isAppLink()) card.packageName?.let { openApp(context, it) } else shownId = card.id
    }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    fun launchApp(card: Card): Boolean {
        val pkg = card.packageName ?: return false
        return openApp(context, pkg)
    }

    val actions = CardActions(
        activate = { card ->
            vm.markUsed(card.id)
            when {
                card.isAppLink() -> if (!launchApp(card)) toast("Die App ist nicht installiert.")
                // Dynamische Codes: lieber die Original-App, die den aktuellen Code kennt
                card.isDynamic() && card.packageName != null -> if (!launchApp(card)) shownId = card.id
                else -> shownId = card.id
            }
        },
        showCode = { card -> vm.markUsed(card.id); shownId = card.id },
        openApp = { card -> if (!launchApp(card)) toast("Für diese Karte ist keine installierte Original-App verknüpft.") },
        edit = { card -> onEdit(card.id) },
        toggleFavorite = { card -> vm.setFavorite(card.id, !card.favorite) },
        archive = { card -> vm.setArchived(card.id, true); toast("„${card.storeName}“ archiviert") },
        pin = { card -> scope.launch { toast(Shortcuts.pinCard(context, card)) } },
    )

    // Suche: ein einziger Ergebnisbereich
    val shownSections: List<HomeSectionData> = if (query.isBlank()) sections else {
        val hits = Sorting.sort(
            allCards.filter {
                !it.isArchived() &&
                    (it.storeName.contains(query, ignoreCase = true) || it.label.contains(query, ignoreCase = true))
            },
            settings.sort,
        )
        listOf(HomeSectionData(SectionKey.ALL, hits.map { ShownCard(it) }))
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("BonusBuddy", fontWeight = FontWeight.Bold, fontSize = 26.sp) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                actions = {
                    Box {
                        IconButton(onClick = { viewMenu = true }) {
                            Icon(
                                when (settings.view) {
                                    HomeView.LIST -> Icons.Filled.ViewList
                                    HomeView.TILES -> Icons.Filled.GridView
                                    HomeView.STACK -> Icons.Filled.ViewAgenda
                                },
                                contentDescription = "Ansicht",
                            )
                        }
                        DropdownMenu(expanded = viewMenu, onDismissRequest = { viewMenu = false }) {
                            HomeView.entries.forEach { v ->
                                DropdownMenuItem(
                                    text = { Text(v.label + if (v == settings.view) "  ✓" else "") },
                                    onClick = {
                                        viewMenu = false
                                        vm.settingsStore.update { it.copy(view = v) }
                                    },
                                )
                            }
                        }
                    }
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "Einstellungen")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAdd,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(20.dp),
            ) { Icon(Icons.Filled.Add, contentDescription = "Karte hinzufügen") }
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = pulling,
            state = pullState,
            onRefresh = {
                // Eigener Zustand fürs Symbol: wird garantiert wieder zurückgesetzt,
                // auch wenn der Standort sofort da ist oder schon ermittelt wird.
                pulling = true
                val started = System.currentTimeMillis()
                vm.standortNeuMessen {
                    scope.launch {
                        val rest = 600 - (System.currentTimeMillis() - started)
                        if (rest > 0) kotlinx.coroutines.delay(rest) // kurz sichtbar, damit man das Neuladen sieht
                        pulling = false
                        pullState.animateToHidden()
                    }
                }
            },
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
        LazyColumn(
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 110.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "search") { SearchField(query) { query = it } }

            val st = status
            if (st != null && query.isBlank() && allCards.any { !it.isArchived() }) {
                item(key = "status") {
                    val problem = st.aktion != null
                    val farbe = if (problem) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .then(if (problem) Modifier.clickable { st.aktion?.let(behebeStandort) } else Modifier)
                            .padding(horizontal = 4.dp, vertical = if (problem) 10.dp else 4.dp),
                    ) {
                        Icon(Icons.Filled.LocationOn, contentDescription = null, tint = farbe, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(st.text, fontSize = if (problem) 14.sp else 12.sp, color = farbe)
                    }
                }
            }

            if (allCards.none { !it.isArchived() }) {
                item(key = "empty") {
                    Text(
                        "Speichere deine Kundenkarten oder füge Verknüpfungen zu Bonus-Apps hinzu.\n\nTippe dazu auf +.",
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 64.dp, start = 24.dp, end = 24.dp),
                    )
                }
            } else if (query.isNotBlank() && shownSections.first().cards.isEmpty()) {
                item(key = "nohits") {
                    Text(
                        "Keine passende Kundenkarte gefunden.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 24.dp),
                    )
                }
            }

            shownSections.forEach { section ->
                val collapsed = query.isBlank() && section.key in settings.collapsed
                if (query.isBlank()) {
                    item(key = "h-${section.key}") {
                        SectionHeader(
                            title = section.key.label,
                            count = section.cards.size,
                            collapsed = collapsed,
                            onToggle = {
                                vm.settingsStore.update {
                                    it.copy(collapsed = if (collapsed) it.collapsed - section.key else it.collapsed + section.key)
                                }
                            },
                        )
                    }
                }
                if (!collapsed) {
                    renderSection(
                        section = section,
                        view = settings.view,
                        actions = actions,
                        expandedKey = expandedKey,
                        quickOpen = settings.quickOpen,
                        onExpand = { expandedKey = it },
                    )
                }
            }
        }
        }
    }

    val shown = allCards.firstOrNull { it.id == shownId }
    if (shown != null) {
        CodeSheet(
            card = shown,
            checkoutFocus = settings.checkoutFocus,
            onDismiss = { shownId = null },
            onEdit = {
                shownId = null
                onEdit(shown.id)
            },
            onToggleFavorite = { vm.setFavorite(shown.id, !shown.favorite) },
        )
    }
}

private fun subtitleFor(item: ShownCard): String {
    val base = item.card.subtitle()
    val meter = item.distance ?: return base
    val weit = formatDistance(meter)
    // In der Nähe zählt, WO: „80 m · Dessauer Straße“. Weiter weg reicht die Entfernung.
    return if (meter < 1_000 && item.ort != null) "$weit · ${item.ort}" else "$base · $weit"
}

private fun LazyListScope.renderSection(
    section: HomeSectionData,
    view: HomeView,
    actions: CardActions,
    expandedKey: String?,
    quickOpen: Boolean,
    onExpand: (String?) -> Unit,
) {
    val prefix = section.key.name
    when (view) {
        HomeView.LIST -> items(section.cards, key = { "$prefix-${it.card.id}" }) { item ->
            Box(Modifier.padding(bottom = 8.dp).animateItem()) {
                CardRow(
                    storeName = item.card.storeName,
                    subtitle = subtitleFor(item),
                    color = item.card.color,
                    packageName = item.card.packageName,
                    logoPath = item.card.logoPath,
                    favorite = item.card.favorite,
                    onClick = { actions.activate(item.card) },
                ) { onColor ->
                    TypeIcon(item.card, onColor)
                    CardMenu(item.card, onColor, actions)
                }
            }
        }

        HomeView.TILES -> {
            val rows = section.cards.chunked(2)
            items(rows, key = { row -> "$prefix-t-" + row.joinToString("-") { it.card.id.toString() } }) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                    row.forEach { item ->
                        CardTile(item, actions, Modifier.weight(1f))
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        HomeView.STACK -> {
            val last = section.cards.lastOrNull()?.card?.id
            items(section.cards, key = { "$prefix-${it.card.id}" }) { item ->
                val key = "$prefix-${item.card.id}"
                // Aufgeklappt ist nur, was du selbst aufklappst – auch die unterste Karte nicht automatisch
                val open = !quickOpen && expandedKey == key
                StackCard(
                    item = item,
                    expanded = open,
                    actions = actions,
                    onClick = {
                        when {
                            quickOpen || open -> actions.activate(item.card)
                            else -> onExpand(key)
                        }
                    },
                    // Die unterste Karte wird ganz gezeigt (nichts liegt darüber), aber zugeklappt
                    modifier = Modifier.peek(if (open || item.card.id == last) null else 64.dp),
                )
            }
            item(key = "$prefix-gap") { Spacer(Modifier.size(12.dp)) }
        }
    }
}

/** Zeigt nur die oberen [height] einer Karte – darunter liegt die nächste (Kartenstapel). */
private fun Modifier.peek(height: Dp?): Modifier =
    if (height == null) this else layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(maxHeight = Constraints.Infinity))
        val h = height.roundToPx().coerceAtMost(placeable.height)
        layout(placeable.width, h) { placeable.place(0, 0) }
    }

@Composable
private fun TypeIcon(card: Card, tint: Color) {
    Icon(
        when {
            card.isAppLink() || card.isDynamic() -> Icons.Filled.OpenInNew
            card.codeFormat().shape == CodeShape.LINEAR -> Icons.Filled.ViewWeek
            else -> Icons.Filled.QrCode2
        },
        contentDescription = null,
        tint = tint.copy(alpha = 0.75f),
        modifier = Modifier.size(22.dp),
    )
}

@Composable
private fun SectionHeader(title: String, count: Int, collapsed: Boolean, onToggle: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onToggle)
            .padding(start = 4.dp, top = 14.dp, bottom = 8.dp),
    ) {
        Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 15.sp)
        Spacer(Modifier.width(6.dp))
        Text("$count", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        Spacer(Modifier.weight(1f))
        Icon(
            if (collapsed) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
            contentDescription = if (collapsed) "Aufklappen" else "Zuklappen",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CardTile(item: ShownCard, actions: CardActions, modifier: Modifier) {
    val card = item.card
    val onColor = contentColorFor(card.color)
    Column(
        modifier
            .aspectRatio(1.25f)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(card.color))
            .clickable { actions.activate(card) }
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            LogoBox(card.packageName, card.logoPath, card.storeName, card.color, 42.dp)
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { CardMenu(card, onColor, actions) }
        }
        Spacer(Modifier.weight(1f))
        Text(card.storeName, color = onColor, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitleFor(item), color = onColor.copy(alpha = 0.8f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun StackCard(
    item: ShownCard,
    expanded: Boolean,
    actions: CardActions,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val card = item.card
    val onColor = contentColorFor(card.color)
    Column(
        modifier
            .fillMaxWidth()
            .heightIn(min = 120.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(Color(card.color))
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LogoBox(card.packageName, card.logoPath, card.storeName, card.color, if (expanded) 56.dp else 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    card.storeName,
                    color = onColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (expanded) 24.sp else 18.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(subtitleFor(item), color = onColor.copy(alpha = 0.85f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            CardMenu(card, onColor, actions)
        }
        if (expanded) {
            Spacer(Modifier.size(14.dp))
            Button(
                onClick = { actions.activate(card) },
                colors = ButtonDefaults.buttonColors(containerColor = DeepGreen, contentColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 10.dp),
            ) {
                Text(
                    if (card.isAppLink() || (card.isDynamic() && card.packageName != null)) "App öffnen" else "Code zeigen",
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(50),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text("Kundenkarten suchen", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
                }
                BasicTextField(
                    value = query,
                    onValueChange = onChange,
                    singleLine = true,
                    textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
fun CardMenu(card: Card, tint: Color, actions: CardActions) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreHoriz, contentDescription = "Optionen", tint = tint)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (!card.isAppLink()) {
                DropdownMenuItem(text = { Text("Code zeigen") }, onClick = { open = false; actions.showCode(card) })
            }
            if (card.packageName != null) {
                DropdownMenuItem(text = { Text("Original-App öffnen") }, onClick = { open = false; actions.openApp(card) })
            }
            DropdownMenuItem(
                text = { Text(if (card.favorite) "Aus Favoriten entfernen" else "Als Favorit speichern") },
                onClick = { open = false; actions.toggleFavorite(card) },
            )
            DropdownMenuItem(text = { Text("Bearbeiten") }, onClick = { open = false; actions.edit(card) })
            DropdownMenuItem(text = { Text("Zum Startbildschirm hinzufügen") }, onClick = { open = false; actions.pin(card) })
            DropdownMenuItem(text = { Text("Karte archivieren") }, onClick = { open = false; actions.archive(card) })
        }
    }
}
