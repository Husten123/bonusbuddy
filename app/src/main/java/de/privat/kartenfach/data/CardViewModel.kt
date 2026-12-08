package de.privat.kartenfach.data

import android.app.Application
import android.location.Location
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.privat.kartenfach.location.LocationHelper
import de.privat.kartenfach.location.OsmSearch
import de.privat.kartenfach.location.Region
import de.privat.kartenfach.location.RegionShop
import de.privat.kartenfach.widget.CardsWidget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

/** Eine Karte, wie sie auf der Startseite erscheint – optional mit Entfernung zur nächsten Filiale. */
data class ShownCard(val card: Card, val distance: Double? = null)

data class HomeSectionData(val key: SectionKey, val cards: List<ShownCard>)

class CardViewModel(app: Application) : AndroidViewModel(app) {

    private val dao = AppDatabase.get(app).cardDao()
    val settingsStore = SettingsStore.get(app)

    val cards: StateFlow<List<Card>> = dao.observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val places: StateFlow<List<Place>> = dao.observePlaces()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val location = MutableStateFlow<Location?>(null)

    /** Empfohlenes Bundesland laut aktuellem Standort (für den Download-Dialog). */
    val recommendedState = MutableStateFlow<Region?>(null)

    /** Läuft gerade eine Pull-to-refresh-Standortaktualisierung? */
    val isRefreshing = MutableStateFlow(false)

    /** Regionale Offline-Filialdaten (eingebaut: Wittenberg + heruntergeladene Region). */
    val region = MutableStateFlow<List<RegionShop>>(emptyList())

    /** Fortschritt des Regions-Downloads (fertige/gesamte Kacheln), null = kein Download läuft. */
    val downloadProgress = MutableStateFlow<DownloadProgress?>(null)

    /** Anzahl der heruntergeladenen Offline-Filialen. */
    val downloadedCount = MutableStateFlow(0)

    init {
        viewModelScope.launch {
            region.value = OsmSearch.loadRegion(app)
            downloadedCount.value = OsmSearch.downloadedCount(app)
        }
    }

    /** Kurze Statusmeldung der Standortsuche (für die Startseite). */
    val locationStatus = MutableStateFlow<String?>(null)

    /** Startseite: Bereiche in der eingestellten Reihenfolge. */
    val home: StateFlow<List<HomeSectionData>> =
        combine(cards, places, settingsStore.state, location, region) { all, places, settings, loc, shops ->
            buildHome(all, places, settings, loc, shops)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private fun buildHome(
        all: List<Card>,
        places: List<Place>,
        s: Settings,
        loc: Location?,
        shops: List<RegionShop>,
    ): List<HomeSectionData> {
        val active = Sorting.sort(all.filter { !it.isArchived() }, s.sort)

        // Entfernung je Karte zur nächsten Filiale: gespeicherte Filialen + regionale Offline-Daten
        val distances = mutableMapOf<Long, Double>()
        if (loc != null && s.locationEnabled) {
            for (p in places) {
                val d = distanceMeters(loc.latitude, loc.longitude, p.lat, p.lon)
                distances.merge(p.cardId, d) { a, b -> minOf(a, b) }
            }
            val matchers = active.map { OsmSearch.matcher(it) }
            for (shop in shops) {
                val d = distanceMeters(loc.latitude, loc.longitude, shop.lat, shop.lon)
                if (d > s.radiusMeters) continue
                for (m in matchers) {
                    if (m.matches(shop)) {
                        distances.merge(m.card.id, d) { a, b -> minOf(a, b) }
                    }
                }
            }
        }
        val nearby = active
            .mapNotNull { c -> distances[c.id]?.takeIf { it <= s.radiusMeters }?.let { ShownCard(c, it) } }
            .sortedBy { it.distance }

        return s.sections.filter { it.visible }.mapNotNull { section ->
            val list = when (section.key) {
                SectionKey.RECOMMENDED -> {
                    val best = nearby.firstOrNull()
                        ?: Sorting.sort(active, SortMode.SMART).firstOrNull { it.useCount > 0 }?.let { ShownCard(it) }
                    listOfNotNull(best)
                }
                SectionKey.NEARBY -> nearby
                SectionKey.FAVORITES -> active.filter { it.favorite }.map { ShownCard(it, distances[it.id]) }
                SectionKey.ALL -> active.map { ShownCard(it, distances[it.id]) }
            }
            if (list.isEmpty()) null else HomeSectionData(section.key, list)
        }
    }

    // --- Karten ---

    suspend fun getCard(id: Long): Card? = dao.get(id)

    suspend fun manualPlaces(cardId: Long): List<Place> = dao.manualPlacesFor(cardId)

    /** Speichert Karte + selbst eingetragene Filialen. */
    fun save(card: Card, manualPlaces: List<Place>?, onDone: (Long) -> Unit) {
        viewModelScope.launch {
            val id = if (card.id == 0L) {
                val maxPos = dao.getAll().maxOfOrNull { it.position ?: 0 } ?: 0
                dao.insert(card.copy(position = card.position ?: (maxPos + 1)))
            } else {
                dao.update(card)
                card.id
            }
            if (manualPlaces != null) {
                dao.deleteManualPlaces(id)
                dao.insertPlaces(manualPlaces.map { it.copy(id = 0, cardId = id, automatic = false) })
            }
            CardsWidget.refresh(getApplication())
            onDone(id)
        }
    }

    fun delete(card: Card, onDone: () -> Unit) {
        viewModelScope.launch {
            dao.deletePlacesFor(card.id)
            dao.delete(card)
            listOfNotNull(card.logoPath, card.imagePath).forEach { runCatching { File(it).delete() } }
            CardsWidget.refresh(getApplication())
            onDone()
        }
    }

    fun setFavorite(id: Long, favorite: Boolean) {
        viewModelScope.launch {
            dao.setFavorite(id, favorite)
            CardsWidget.refresh(getApplication())
        }
    }

    fun setArchived(id: Long, archived: Boolean) {
        viewModelScope.launch {
            dao.setArchived(id, archived)
            CardsWidget.refresh(getApplication())
        }
    }

    /** Speichert die manuelle Reihenfolge und schaltet die Sortierung auf „Manuell“. */
    fun saveOrder(ids: List<Long>) {
        viewModelScope.launch {
            ids.forEachIndexed { index, id -> dao.setPosition(id, index) }
            settingsStore.update { it.copy(sort = SortMode.MANUAL) }
            CardsWidget.refresh(getApplication())
        }
    }

    fun markUsed(id: Long) {
        viewModelScope.launch { dao.markUsed(id, System.currentTimeMillis()) }
    }

    /** Legt eine reine App-Verknüpfung an – Farbe kommt automatisch aus dem App-Symbol. */
    fun createAppLink(name: String, packageName: String, onDone: () -> Unit) {
        viewModelScope.launch {
            val color = Logos.colorFor(getApplication(), packageName, null) ?: Providers.palette.first()
            val maxPos = dao.getAll().maxOfOrNull { it.position ?: 0 } ?: 0
            dao.insert(
                Card(
                    storeName = name,
                    number = "",
                    color = color,
                    packageName = packageName,
                    type = TYPE_APP_LINK,
                    position = maxPos + 1,
                )
            )
            CardsWidget.refresh(getApplication())
            onDone()
        }
    }

    /** Setzt bei allen Karten mit Logo die Farbe neu aus dem Logo. */
    fun recolorAll(onDone: (Int) -> Unit) {
        viewModelScope.launch {
            var changed = 0
            for (card in dao.getAll()) {
                val color = Logos.colorFor(getApplication(), card.packageName, card.logoPath) ?: continue
                if (color != card.color) {
                    dao.update(card.copy(color = color))
                    changed++
                }
            }
            onDone(changed)
        }
    }

    // --- Standort ---

    /** Läuft gerade eine Standortermittlung? Dann hängen sich weitere Aufrufe daran an. */
    private var locateJob: kotlinx.coroutines.Job? = null

    /** Läuft gerade eine Online-Filialsuche? (getrennt vom Standort, damit das Lade-Symbol nicht hängt) */
    private var osmJob: kotlinx.coroutines.Job? = null

    /**
     * Holt einen frischen Standort und startet bei Bedarf die Online-Filialsuche im Hintergrund.
     * [onDone] wird IMMER aufgerufen – auch wenn der Standort aus ist, gerade schon ermittelt wird
     * oder ein Fehler auftritt. Das Pull-to-refresh-Symbol verlässt sich darauf.
     */
    fun refreshLocation(forceOsm: Boolean = false, onDone: (() -> Unit)? = null) {
        val s = settingsStore.current
        if (!s.locationEnabled) {
            location.value = null
            locationStatus.value = null
            isRefreshing.value = false
            onDone?.invoke()
            return
        }
        val running = locateJob
        if (running != null && running.isActive) {
            // Schon unterwegs (z. B. durch das Öffnen der App) → nur auf das Ende warten
            viewModelScope.launch {
                running.join()
                // Beim Ziehen soll die Online-Suche trotzdem erzwungen werden
                val loc = location.value
                if (forceOsm && loc != null && settingsStore.current.osmEnabled && osmJob?.isActive != true) {
                    osmJob = viewModelScope.launch { searchOsm(loc, true) }
                }
                onDone?.invoke()
            }
            return
        }
        isRefreshing.value = true
        locateJob = viewModelScope.launch {
            try {
                locationStatus.value = "Standort wird ermittelt …"
                when (val result = LocationHelper.request(getApplication())) {
                    is LocationHelper.Result.Failed -> {
                        locationStatus.value = result.message
                    }
                    is LocationHelper.Result.Ok -> {
                        location.value = result.location
                        recommendedState.value = OsmSearch.stateAt(result.location.latitude, result.location.longitude)
                        locationStatus.value = null
                        // Online-Suche getrennt starten – sie kann lange dauern und soll das Laden nicht blockieren
                        if (settingsStore.current.osmEnabled && osmJob?.isActive != true) {
                            osmJob = viewModelScope.launch { searchOsm(result.location, forceOsm) }
                        }
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                locationStatus.value = "Standort konnte nicht ermittelt werden."
            } finally {
                isRefreshing.value = false
                onDone?.invoke()
            }
        }
    }

    /** Ermittelt einmalig das Bundesland am aktuellen Standort (für den Download-Dialog). */
    fun detectState(onDone: (Region?) -> Unit) {
        viewModelScope.launch {
            val loc = LocationHelper.current(getApplication())
            val state = loc?.let { OsmSearch.stateAt(it.latitude, it.longitude) }
            if (state != null) recommendedState.value = state
            onDone(state)
        }
    }

    /**
     * Online-Suche wie in HuCard: höchstens alle 15 Minuten ein Versuch,
     * und dasselbe Gebiet nur einmal am Tag. Gefundene Filialen bleiben gespeichert.
     */
    private suspend fun searchOsm(loc: Location, force: Boolean) {
        val s = settingsStore.current
        val now = System.currentTimeMillis()
        val area = String.format(java.util.Locale.US, "%.3f,%.3f/%d", loc.latitude, loc.longitude, s.radiusMeters + 150)
        if (!force) {
            if (now - settingsStore.osmLastTry < 15 * 60 * 1000) return
            if (area == settingsStore.osmArea && now - settingsStore.osmLastTime < 24 * 60 * 60 * 1000) return
        }
        val active = dao.getAll().filter { !it.isArchived() }
        if (active.isEmpty()) return
        settingsStore.osmLastTry = now
        locationStatus.value = "Online-Filialsuche läuft …"
        try {
            val found = OsmSearch.search(loc.latitude, loc.longitude, s.radiusMeters, active)
            // Nur neue Treffer speichern – bereits bekannte Filialen bleiben
            val existing = dao.getAllPlaces().filter { it.automatic }
                .map { Triple(it.cardId, Math.round(it.lat * 1e4), Math.round(it.lon * 1e4)) }.toSet()
            val fresh = found.filter { Triple(it.cardId, Math.round(it.lat * 1e4), Math.round(it.lon * 1e4)) !in existing }
                .distinctBy { Triple(it.cardId, Math.round(it.lat * 1e4), Math.round(it.lon * 1e4)) }
            if (existing.size + fresh.size <= 2500) dao.insertPlaces(fresh)
            settingsStore.osmArea = area
            settingsStore.osmLastTime = now
            val matchedCards = found.map { it.cardId }.distinct().size
            locationStatus.value = if (found.isEmpty()) "Keine passenden Filialen im Suchradius."
            else "Online gefunden: $matchedCards Karte(n) mit Filiale in der Nähe."
        } catch (e: Exception) {
            locationStatus.value = "Online-Filialsuche gerade nicht erreichbar (${e.localizedMessage ?: e.javaClass.simpleName})."
        }
    }

    /** Lädt alle Geschäfte, Bahnhöfe und Tankstellen eines Bundeslandes offline herunter. */
    fun downloadRegion(state: Region, onDone: (String) -> Unit) {
        if (downloadProgress.value != null) return
        viewModelScope.launch {
            val app = getApplication<Application>()
            val active = dao.getAll().filter { !it.isArchived() }
            if (active.isEmpty()) {
                onDone("Lege zuerst Karten an – BonusBuddy lädt dann deren Filialen.")
                return@launch
            }
            downloadProgress.value = DownloadProgress(0, 1)
            val msg = try {
                val res = OsmSearch.downloadArea(app, state.box, active) { done, total ->
                    downloadProgress.value = DownloadProgress(done, total)
                }
                this@CardViewModel.region.value = OsmSearch.loadRegion(app)
                downloadedCount.value = OsmSearch.downloadedCount(app)
                val failHint = if (res.failedTiles > 0) " (${res.failedTiles} von ${res.tiles} Kacheln hat der Server abgelehnt)" else ""
                when {
                    res.total == 0 -> "Der Server hat keine Geschäfte geliefert$failHint. Bitte später erneut versuchen."
                    res.matched == 0 -> "${res.total} Geschäfte gespeichert, aber keines passt zu deinen Kartennamen$failHint."
                    else -> "${res.matched} passende Filialen gespeichert (von ${res.total} Geschäften im Gebiet)$failHint – „In der Nähe“ geht jetzt offline."
                }
            } catch (e: Exception) {
                "Download nicht möglich (${e.localizedMessage ?: e.javaClass.simpleName}). Vorhandene Daten bleiben."
            } finally {
                downloadProgress.value = null
            }
            onDone(msg)
        }
    }

    // --- Filial-Check ---

    /**
     * Prüft für jede Karte: Welche Filialen kennt BonusBuddy (offline, gespeichert),
     * wie weit ist die nächste weg, und ist die passende Original-App verknüpft/installiert?
     */
    suspend fun branchCheck(): BranchCheck = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        val app = getApplication<Application>()
        val pm = app.packageManager
        val s = settingsStore.current
        val loc = location.value
        val shops = region.value
        val allPlaces = dao.getAllPlaces()
        val active = Sorting.sort(dao.getAll().filter { !it.isArchived() }, SortMode.NAME)
        val reports = active.map { card ->
            val m = OsmSearch.matcher(card)
            val matching = shops.filter { m.matches(it) }
            val saved = allPlaces.filter { it.cardId == card.id }
            var nearestName: String? = null
            var nearestDist: Double? = null
            if (loc != null) {
                matching.forEach { shop ->
                    val d = distanceMeters(loc.latitude, loc.longitude, shop.lat, shop.lon)
                    if (nearestDist == null || d < nearestDist!!) { nearestDist = d; nearestName = shop.name }
                }
                saved.forEach { p ->
                    val d = distanceMeters(loc.latitude, loc.longitude, p.lat, p.lon)
                    if (nearestDist == null || d < nearestDist!!) { nearestDist = d; nearestName = p.label.ifBlank { "eigene Filiale" } }
                }
            }
            val installed = { pkg: String -> runCatching { pm.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false) }
            val linked = card.packageName
            val knownPkgs = m.provider?.packages ?: emptyList()
            val appStatus = when {
                linked != null && installed(linked) -> AppStatus.OK
                linked != null -> AppStatus.LINKED_MISSING
                knownPkgs.any(installed) -> AppStatus.INSTALLED_NOT_LINKED
                knownPkgs.isNotEmpty() -> AppStatus.NOT_INSTALLED
                else -> AppStatus.NONE
            }
            val problem = when {
                card.poiType == null && !m.byName ->
                    "Für dieses Programm gibt es keine eigenen Geschäfte. Trage Filialen selbst ein oder wähle im Editor einen Ort-Typ."
                matching.isEmpty() && saved.isEmpty() ->
                    "Keine Filiale bekannt. Lade dein Bundesland unter „Offline-Filialdaten“ herunter oder trage die Filiale im Editor ein."
                loc == null -> null
                nearestDist != null && nearestDist!! > s.radiusMeters ->
                    "Nächste Filiale liegt außerhalb deines Erkennungsradius (${s.radiusMeters} m) – deshalb noch nicht „In der Nähe“."
                else -> null
            }
            BranchReport(
                card = card,
                template = m.provider?.name,
                searchFor = m.description,
                offline = matching.size,
                saved = saved.size,
                nearestName = nearestName,
                nearestMeters = nearestDist,
                appStatus = appStatus,
                knownApp = knownPkgs.firstOrNull(),
                problem = problem,
            )
        }
        BranchCheck(
            reports = reports,
            offlinePlaces = shops.size,
            downloaded = downloadedCount.value,
            hasLocation = loc != null,
            locationEnabled = s.locationEnabled,
            radius = s.radiusMeters,
        )
    }

    /** Verknüpft die installierte Original-App mit der Karte (aus dem Filial-Check). */
    fun linkApp(card: Card, pkg: String) {
        viewModelScope.launch {
            dao.update(card.copy(packageName = pkg))
            CardsWidget.refresh(getApplication())
        }
    }

    /** Heruntergeladene Offline-Region löschen. */
    fun clearRegion(onDone: (String) -> Unit) {
        viewModelScope.launch {
            OsmSearch.clearDownloaded(getApplication())
            region.value = OsmSearch.loadRegion(getApplication())
            downloadedCount.value = 0
            onDone("Heruntergeladene Offline-Filialen gelöscht.")
        }
    }

    /** Alle online gefundenen Filialen vergessen (eigene Filialen bleiben). */
    fun clearOsmPlaces() {
        viewModelScope.launch {
            dao.deleteAutomaticPlaces()
            settingsStore.osmArea = ""
            settingsStore.osmLastTry = 0
        }
    }
}

/** Fortschritt des Regions-Downloads. */
data class DownloadProgress(val done: Int, val total: Int)

enum class AppStatus(val label: String) {
    OK("Original-App verknüpft und installiert"),
    LINKED_MISSING("Verknüpfte App ist nicht (mehr) installiert"),
    INSTALLED_NOT_LINKED("Original-App ist installiert, aber nicht verknüpft"),
    NOT_INSTALLED("Original-App bekannt, aber nicht installiert"),
    NONE("Keine Original-App hinterlegt"),
}

/** Ergebnis des Filial-Checks für eine Karte. */
data class BranchReport(
    val card: Card,
    val template: String?,
    val searchFor: String,
    val offline: Int,
    val saved: Int,
    val nearestName: String?,
    val nearestMeters: Double?,
    val appStatus: AppStatus,
    val knownApp: String?,
    val problem: String?,
)

data class BranchCheck(
    val reports: List<BranchReport>,
    val offlinePlaces: Int,
    val downloaded: Int,
    val hasLocation: Boolean,
    val locationEnabled: Boolean,
    val radius: Int,
)
