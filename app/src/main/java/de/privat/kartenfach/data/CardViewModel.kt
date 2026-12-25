package de.privat.kartenfach.data

import android.app.Application
import android.location.Location
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.privat.kartenfach.filialen.FilialSpeicher
import de.privat.kartenfach.filialen.Filialdaten
import de.privat.kartenfach.filialen.Regeln
import de.privat.kartenfach.filialen.Zuordnung
import de.privat.kartenfach.location.Freigabe
import de.privat.kartenfach.location.Ortung
import de.privat.kartenfach.widget.CardsWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Eine Karte, wie sie auf der Startseite erscheint – mit Entfernung zur nächsten Filiale. */
data class ShownCard(val card: Card, val distance: Double? = null, val ort: String? = null, val rang: Double = distance ?: Double.MAX_VALUE)

data class HomeSectionData(val key: SectionKey, val cards: List<ShownCard>)

/** Alles, was die Startseite braucht, aus einem Guss berechnet. */
data class HomeState(
    val sections: List<HomeSectionData> = emptyList(),
    /** Nächste Karte mit Filiale – auch wenn sie noch außerhalb des Erkennungsradius liegt */
    val naechste: ShownCard? = null,
    val inDerNaehe: Int = 0,
)

/** Welche Orte in den Filialdaten gehören zu einer Karte? */
class KartenFilialen(val daten: Filialdaten, val zuordnung: Zuordnung, val nummern: IntArray)

/** Was man antippen kann, um ein Standort-Problem zu lösen. */
enum class StandortAktion { VORSCHLAEGE_EIN, ERLAUBEN, GENAU_ERLAUBEN, HANDY_STANDORT_EIN }

data class StandortStatus(val text: String, val aktion: StandortAktion? = null)

class CardViewModel(app: Application) : AndroidViewModel(app) {

    private val dao = AppDatabase.get(app).cardDao()
    val settingsStore = SettingsStore.get(app)

    val cards: StateFlow<List<Card>> = dao.observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val places: StateFlow<List<Place>> = dao.observePlaces()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // --- Filialdaten ---

    /** Alle Geschäfte Deutschlands; null = wird noch geladen. */
    val daten = MutableStateFlow<Filialdaten?>(null)

    /** Fortschritt einer laufenden Aktualisierung (0..1), null = keine. */
    val datenFortschritt = MutableStateFlow<Float?>(null)

    private data class Schluessel(val name: String, val paket: String?, val ortTyp: String?, val suche: String?)

    private val trefferCache = HashMap<Schluessel, KartenFilialen>()
    private var trefferVon: Filialdaten? = null

    private fun filialenVon(d: Filialdaten, name: String, paket: String?, ortTyp: String?, suche: String?): KartenFilialen =
        synchronized(trefferCache) {
            if (trefferVon !== d) { trefferCache.clear(); trefferVon = d }
            if (trefferCache.size > 300) trefferCache.clear()
            trefferCache.getOrPut(Schluessel(name, paket, ortTyp, suche)) {
                val z = Regeln.fuer(name, paket, ortTyp, suche)
                KartenFilialen(d, z, d.treffer(z.regeln))
            }
        }

    private fun filialenVon(d: Filialdaten, c: Card) = filialenVon(d, c.storeName, c.packageName, c.poiType, c.storeQuery)

    /** Für jede Karte die passenden Orte. Wird nur neu berechnet, wenn sich Karten oder Daten ändern. */
    private val zuordnungen: StateFlow<Map<Long, KartenFilialen>> =
        combine(cards, daten) { alle, d ->
            if (d == null) emptyMap() else alle.filter { !it.isArchived() }.associate { it.id to filialenVon(d, it) }
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    init {
        viewModelScope.launch {
            daten.value = try {
                FilialSpeicher.lade(app)
            } catch (e: Exception) {
                null
            }
            if (FilialSpeicher.automatischFaellig(app)) aktualisiereFilialdaten(still = true) {}
        }
    }

    /** Holt neuere Filialdaten von GitHub (ganz Deutschland, wenige Megabyte). */
    fun aktualisiereFilialdaten(still: Boolean = false, onDone: (String) -> Unit) {
        if (datenFortschritt.value != null) return
        viewModelScope.launch {
            if (!still) datenFortschritt.value = 0f
            val r = FilialSpeicher.aktualisiere(getApplication(), daten.value?.stand ?: 0) { if (!still) datenFortschritt.value = it }
            datenFortschritt.value = null
            when (r) {
                is FilialSpeicher.Ergebnis.Neu -> {
                    daten.value = r.daten
                    onDone("Filialdaten aktualisiert: ${zahl(r.daten.anzahl)} Orte.")
                }
                is FilialSpeicher.Ergebnis.SchonAktuell -> onDone("Die Filialdaten sind schon aktuell.")
                is FilialSpeicher.Ergebnis.Fehler -> onDone(r.text)
            }
        }
    }

    // --- Startseite ---

    val location = MutableStateFlow<Location?>(null)

    /** Läuft gerade eine ausdrückliche Neumessung (Nach-unten-ziehen)? */
    val misstGerade = MutableStateFlow(false)

    /** Hochzählen, wenn sich Berechtigungen geändert haben könnten (Rückkehr in die App). */
    private val rechteGeprueft = MutableStateFlow(0)

    val home: StateFlow<HomeState> =
        combine(cards, places, settingsStore.state, location, zuordnungen) { all, places, settings, loc, z ->
            buildHome(all, places, settings, loc, z)
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, HomeState())

    private val uhrzeit = java.text.SimpleDateFormat("HH:mm", java.util.Locale.GERMANY)

    /** Zeile unter dem Suchfeld: Wie steht es um den Standort? */
    val standortStatus: StateFlow<StandortStatus?> =
        combine(settingsStore.state, home, location, misstGerade, rechteGeprueft) { s, h, loc, misst, _ ->
            statusText(s, h, loc, misst)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private fun statusText(s: Settings, h: HomeState, loc: Location?, misst: Boolean): StandortStatus? {
        val app = getApplication<Application>()
        if (!s.locationEnabled) {
            return StandortStatus("Tippe hier, damit BonusBuddy im Laden die passende Karte vorschlägt.", StandortAktion.VORSCHLAEGE_EIN)
        }
        when (Ortung.freigabe(app)) {
            Freigabe.KEINE -> return StandortStatus("BonusBuddy darf den Standort nicht sehen – hier tippen und erlauben.", StandortAktion.ERLAUBEN)
            Freigabe.UNGEFAEHR -> return StandortStatus(
                "Nur der ungefähre Standort ist erlaubt (auf Kilometer genau) – hier tippen und „Genau“ wählen.", StandortAktion.GENAU_ERLAUBEN,
            )
            Freigabe.GENAU -> Unit
        }
        if (!Ortung.eingeschaltet(app)) return StandortStatus("Der Standort ist im Handy ausgeschaltet – hier tippen.", StandortAktion.HANDY_STANDORT_EIN)
        if (loc == null) return StandortStatus("Standort wird ermittelt …")
        val teile = mutableListOf<String>()
        teile += if (misst) "Standort wird neu gemessen …"
        else "Standort ${uhrzeit.format(java.util.Date(loc.time))} Uhr, auf ${loc.accuracy.toInt()} m genau"
        if (h.inDerNaehe == 0) h.naechste?.let { n ->
            teile += "nächste: ${n.card.storeName}, ${formatDistance(n.distance ?: 0.0)}"
        }
        if (loc.accuracy > 150) teile += "im Freien oder am Fenster wird es genauer"
        return StandortStatus(teile.joinToString(" · "))
    }

    private fun buildHome(
        all: List<Card>,
        places: List<Place>,
        s: Settings,
        loc: Location?,
        zuordnung: Map<Long, KartenFilialen>,
    ): HomeState {
        val active = Sorting.sort(all.filter { !it.isArchived() }, s.sort)
        val naehe = HashMap<Long, ShownCard>()
        if (loc != null && s.locationEnabled) {
            val eigene = places.groupBy { it.cardId }
            for (c in active) {
                var best: ShownCard? = null
                val f = zuordnung[c.id]
                if (f != null) {
                    f.daten.naechste(f.nummern, loc.latitude, loc.longitude, 1).firstOrNull()?.let {
                        // Bei PAYBACK & Co. ist wichtiger, bei welchem Partner man steht
                        val wo = if (f.zuordnung.vorlage?.partner?.isNotEmpty() == true) it.name else it.strasse
                        best = ShownCard(c, it.meter, wo.ifBlank { null }, it.rang)
                    }
                }
                eigene[c.id].orEmpty().forEach { p ->
                    val m = distanceMeters(loc.latitude, loc.longitude, p.lat, p.lon)
                    if (m < (best?.distance ?: Double.MAX_VALUE)) best = ShownCard(c, m, p.label.ifBlank { null }, if (m >= 20) 20 + m else m / 40)
                }
                best?.takeIf { (it.distance ?: 0.0) <= ANZEIGE_BIS_M }?.let { naehe[c.id] = it }
            }
        }
        val grenze = erkennungsGrenze(s, loc)
        val nearby = active.mapNotNull { naehe[it.id] }.filter { it.distance!! <= grenze }.sortedBy { it.rang }

        val sections = s.sections.filter { it.visible }.mapNotNull { section ->
            val list = when (section.key) {
                SectionKey.RECOMMENDED -> {
                    val best = nearby.firstOrNull()
                        ?: Sorting.sort(active, SortMode.SMART).firstOrNull { it.useCount > 0 }?.let { naehe[it.id] ?: ShownCard(it) }
                    listOfNotNull(best)
                }
                SectionKey.NEARBY -> nearby
                SectionKey.FAVORITES -> active.filter { it.favorite }.map { naehe[it.id] ?: ShownCard(it) }
                SectionKey.ALL -> active.map { naehe[it.id] ?: ShownCard(it) }
            }
            if (list.isEmpty()) null else HomeSectionData(section.key, list)
        }
        return HomeState(sections, naehe.values.minByOrNull { it.distance!! }, nearby.size)
    }

    /**
     * Bis zu welcher Entfernung gilt eine Filiale als „in der Nähe“?
     * Eingestellter Radius plus die Ungenauigkeit der Ortung (höchstens 150 m extra).
     */
    private fun erkennungsGrenze(s: Settings, loc: Location?): Double =
        s.radiusMeters + (loc?.accuracy ?: 0f).coerceIn(0f, 150f).toDouble()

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

    private var ortungJob: Job? = null
    private var ortungNutzer = 0

    /** Solange ein Bildschirm mit Standortbezug sichtbar ist, läuft die Ortung mit. */
    fun ortungStart() {
        ortungNutzer++
        rechteGeprueft.value++
        ortungAnpassen()
    }

    fun ortungStopp() {
        ortungNutzer = (ortungNutzer - 1).coerceAtLeast(0)
        ortungAnpassen()
    }

    /** Nach geänderter Berechtigung oder Einstellung aufrufen. */
    fun ortungNeuPruefen() {
        rechteGeprueft.value++
        ortungJob?.cancel()
        ortungJob = null
        ortungAnpassen()
    }

    private fun ortungAnpassen() {
        val app = getApplication<Application>()
        val soll = ortungNutzer > 0 && settingsStore.current.locationEnabled && Ortung.freigabe(app) != Freigabe.KEINE
        if (!settingsStore.current.locationEnabled) location.value = null
        if (!soll) {
            ortungJob?.cancel()
            ortungJob = null
        } else if (ortungJob?.isActive != true) {
            // Höchstens 90 Sekunden alter Standort gilt beim Öffnen sofort, dann wird laufend neu gemessen
            if (location.value == null) Ortung.letzter?.takeIf { Ortung.alterMs(it) < Ortung.FRISCH_MS }?.let { location.value = it }
            ortungJob = viewModelScope.launch {
                Ortung.laufend(app).catch { }.collect { uebernimm(it) }
            }
        }
    }

    private fun uebernimm(neu: Location) {
        if (Ortung.besser(neu, location.value)) location.value = neu
    }

    /**
     * Nach unten ziehen: Standort wirklich neu messen, ohne Zwischenspeicher.
     * [onDone] wird IMMER aufgerufen – darauf verlässt sich das Lade-Symbol.
     */
    fun standortNeuMessen(onDone: () -> Unit) {
        val app = getApplication<Application>()
        rechteGeprueft.value++
        if (!settingsStore.current.locationEnabled || Ortung.freigabe(app) == Freigabe.KEINE || !Ortung.eingeschaltet(app)) {
            onDone()
            return
        }
        if (misstGerade.value) {
            viewModelScope.launch {
                misstGerade.first { !it }
                onDone()
            }
            return
        }
        misstGerade.value = true
        viewModelScope.launch {
            try {
                Ortung.neu(app)?.let { uebernimm(it) }
            } finally {
                misstGerade.value = false
                ortungAnpassen()
                onDone()
            }
        }
    }

    // --- Filial-Check ---

    /**
     * Prüft für jede Karte: Wonach wird gesucht, wo sind die nächsten Filialen,
     * und ist die passende Original-App verknüpft und installiert?
     */
    suspend fun branchCheck(): BranchCheck = withContext(Dispatchers.Default) {
        val app = getApplication<Application>()
        val pm = app.packageManager
        val s = settingsStore.current
        val loc = location.value
        val d = daten.value
        val grenze = erkennungsGrenze(s, loc)
        val eigene = dao.getAllPlaces().groupBy { it.cardId }
        val active = Sorting.sort(dao.getAll().filter { !it.isArchived() }, SortMode.NAME)
        val reports = active.map { card ->
            val f = d?.let { filialenVon(it, card) }
            val saved = eigene[card.id].orEmpty()
            val naechste = if (loc == null) emptyList() else {
                val ausDaten = if (d == null || f == null) emptyList() else d.naechste(f.nummern, loc.latitude, loc.longitude, 3)
                    .map { Filiale(it.name, it.strasse, it.meter) }
                val selbst = saved.map { Filiale(it.label.ifBlank { "Eigene Filiale" }, "selbst eingetragen", distanceMeters(loc.latitude, loc.longitude, it.lat, it.lon)) }
                (ausDaten + selbst).sortedBy { it.meter }.take(3)
            }
            val installed = { pkg: String -> runCatching { pm.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false) }
            val linked = card.packageName
            val knownPkgs = f?.zuordnung?.vorlage?.packages ?: emptyList()
            val appStatus = when {
                linked != null && installed(linked) -> AppStatus.OK
                linked != null -> AppStatus.LINKED_MISSING
                knownPkgs.any(installed) -> AppStatus.INSTALLED_NOT_LINKED
                knownPkgs.isNotEmpty() -> AppStatus.NOT_INSTALLED
                else -> AppStatus.NONE
            }
            BranchReport(
                card = card,
                suche = f?.zuordnung?.beschreibung.orEmpty(),
                anzahl = f?.nummern?.size ?: 0,
                eigene = saved.size,
                naechste = naechste,
                inDerNaehe = naechste.firstOrNull()?.let { it.meter <= grenze } == true,
                appStatus = appStatus,
                knownApp = knownPkgs.firstOrNull(installed) ?: knownPkgs.firstOrNull(),
            )
        }.sortedBy { it.naechste.firstOrNull()?.meter ?: Double.MAX_VALUE }
        val umgebung = if (d == null || loc == null) emptyList()
        else d.umgebung(loc.latitude, loc.longitude, 1_000.0, 60).map { Filiale(it.name, it.strasse, it.meter) }
        BranchCheck(reports, d?.anzahl ?: 0, d?.stand ?: 0, umgebung)
    }

    /** Vorschau im Editor: Wie viele Filialen findet dieser Name, und wo ist die nächste? */
    suspend fun filialVorschau(name: String, paket: String?, ortTyp: String?, suche: String?): String = withContext(Dispatchers.Default) {
        val d = daten.value ?: return@withContext "Filialdaten werden geladen …"
        if (name.isBlank() && suche.isNullOrBlank() && ortTyp == null) return@withContext ""
        val f = filialenVon(d, name, paket, ortTyp, suche)
        if (f.nummern.isEmpty()) {
            return@withContext if (f.zuordnung.leer) "Für diese Karte ist kein Geschäft hinterlegt. Trage unten ein, wie der Laden heißt."
            else "Keine Filiale namens „${f.zuordnung.beschreibung}“ gefunden. Trage unten ein, wie der Laden heißt."
        }
        val loc = location.value ?: Ortung.letzter
        val n = loc?.let { d.naechste(f.nummern, it.latitude, it.longitude, 1).firstOrNull() }
        zahl(f.nummern.size) + (if (f.nummern.size == 1) " Filiale" else " Filialen") + " in Deutschland" +
            (n?.let { "\nNächste: " + listOf(it.name, it.strasse).filter { t -> t.isNotBlank() }.joinToString(", ") + " – " + formatDistance(it.meter) } ?: "")
    }

    /** Verknüpft die installierte Original-App mit der Karte (aus dem Filial-Check). */
    fun linkApp(card: Card, pkg: String) {
        viewModelScope.launch {
            dao.update(card.copy(packageName = pkg))
            CardsWidget.refresh(getApplication())
        }
    }

    private companion object {
        /** Weiter entfernte Filialen werden auf der Karte nicht mehr angezeigt. */
        const val ANZEIGE_BIS_M = 50_000.0
    }
}

/** 3265 → „3.265“ */
fun zahl(n: Int): String = String.format(java.util.Locale.GERMANY, "%,d", n)

enum class AppStatus(val label: String) {
    OK("Original-App verknüpft und installiert"),
    LINKED_MISSING("Verknüpfte App ist nicht (mehr) installiert"),
    INSTALLED_NOT_LINKED("Original-App ist installiert, aber nicht verknüpft"),
    NOT_INSTALLED("Original-App bekannt, aber nicht installiert"),
    NONE("Keine Original-App hinterlegt"),
}

data class Filiale(val name: String, val strasse: String, val meter: Double)

/** Ergebnis des Filial-Checks für eine Karte. */
data class BranchReport(
    val card: Card,
    /** Wonach gesucht wird, z. B. „Lidl“ */
    val suche: String,
    /** Filialen in ganz Deutschland */
    val anzahl: Int,
    /** selbst eingetragene Filialen */
    val eigene: Int,
    val naechste: List<Filiale>,
    val inDerNaehe: Boolean,
    val appStatus: AppStatus,
    val knownApp: String?,
)

data class BranchCheck(
    val reports: List<BranchReport>,
    val orte: Int,
    val stand: Int,
    /** Was BonusBuddy im Umkreis von 1 km kennt – auch ohne passende Karte */
    val umgebung: List<Filiale>,
)
