package de.privat.kartenfach.location

import android.content.Context
import de.privat.kartenfach.data.Card
import de.privat.kartenfach.data.POI_FUEL
import de.privat.kartenfach.data.POI_RAILWAY
import de.privat.kartenfach.data.Place
import de.privat.kartenfach.data.Provider
import de.privat.kartenfach.data.Providers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale
import javax.net.ssl.HttpsURLConnection
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max

/** POI-Kategorie eines Offline-Eintrags. */
const val CAT_SHOP = ""
const val CAT_RAILWAY = "railway"
const val CAT_FUEL = "fuel"

/** Ein Geschäft/Ort aus den regionalen Offline-Daten (Name, Marke, Position, Kategorie). */
data class RegionShop(
    val name: String,
    val brand: String,
    val lat: Double,
    val lon: Double,
    val category: String = CAT_SHOP,
) {
    /** Vergleichsformen (einmal berechnet). */
    val normName: String by lazy { Providers.norm(name) }
    val normBrand: String by lazy { Providers.norm(brand) }
}

/**
 * Entscheidet, welche Filialen zu einer Karte gehören.
 * Nutzt die Kartenvorlage (z. B. „Lidl Plus“ → Filialen heißen „Lidl“), auch wenn die Karte
 * anders benannt ist („LIDL Plus Karte“, App-Verknüpfung „Mein dm“, „Maxizoo / Fressnapf“).
 */
class CardMatcher(val card: Card) {
    val provider: Provider? = Providers.forCard(card.storeName, card.packageName)

    /** Filialnamen in Originalschreibweise (für die Online-Abfrage). */
    val rawNames: List<String> = when {
        card.poiType == POI_RAILWAY || card.poiType == POI_FUEL -> emptyList()
        provider != null -> provider.storeNames
        else -> listOf(Providers.stripSuffix(card.storeName).replace(Regex("^(mein|meine|my)\\s+", RegexOption.IGNORE_CASE), ""))
    }

    private val keys: List<String> = rawNames.map { Providers.norm(it) }.filter { it.length >= 2 }.distinct()
    private val excludes: List<String> = provider?.exclude?.map { Providers.norm(it) } ?: emptyList()

    /** Wird die Karte über den Markennamen zugeordnet (und nicht über Bahnhof/Tankstelle)? */
    val byName: Boolean get() = keys.isNotEmpty()

    /** Kurzbeschreibung, wonach gesucht wird (für den Filial-Check). */
    val description: String = when (card.poiType) {
        POI_RAILWAY -> "alle Bahnhöfe"
        POI_FUEL -> "alle Tankstellen"
        else -> if (rawNames.isEmpty()) "keine Filialen (Programm ohne eigene Geschäfte)"
        else rawNames.distinct().joinToString(", ") { "„$it“" }
    }

    fun matches(shop: RegionShop): Boolean = when (card.poiType) {
        POI_RAILWAY -> shop.category == CAT_RAILWAY
        POI_FUEL -> shop.category == CAT_FUEL
        else -> shop.category == CAT_SHOP && keys.isNotEmpty() && matchesName(shop.normName, shop.normBrand)
    }

    private fun matchesName(s: String, b: String): Boolean {
        if (excludes.any { ex -> s == ex || s.startsWith("$ex ") || b == ex }) return false
        return keys.any { k ->
            if (k.length <= 2) b == k || s == k // kurze Marken („dm“, „NP“) nur exakt – sonst passt „DM Autoteile“
            else b == k || s == k || s.startsWith("$k ") || b.startsWith("$k ")
        }
    }
}

/** Rechteck in Grad: Süd/West/Nord/Ost. */
data class BBox(val south: Double, val west: Double, val north: Double, val east: Double) {
    fun contains(lat: Double, lon: Double): Boolean =
        lat in south..north && lon in west..east
}

/** Ein herunterladbares Gebiet (Bundesland). */
data class Region(val name: String, val box: BBox)

/**
 * Filialsuche über OpenStreetMap (Overpass-API).
 * Gesendet wird nur ein gerundeter Standort/Bereich und – gezielt – die Namen der eigenen Karten.
 * Daten © OpenStreetMap-Mitwirkende, ODbL.
 */
object OsmSearch {

    /** Mehrere öffentliche Overpass-Server; wird der Reihe nach probiert. */
    private val SERVERS = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter",
        "https://overpass.private.coffee/api/interpreter",
        "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
        "https://overpass.osm.ch/api/interpreter",
    )

    /** Kontakt-URL im User-Agent – manche Server bevorzugen das. */
    private const val USER_AGENT = "BonusBuddy/0.11 (privater Kundenkarten-Organizer; Kontakt via App)"

    /** Die 16 Bundesländer mit ungefährem Begrenzungsrechteck (zum einzelnen Herunterladen). */
    val GERMAN_STATES: List<Region> = listOf(
        Region("Baden-Württemberg", BBox(47.53, 7.51, 49.79, 10.50)),
        Region("Bayern", BBox(47.27, 8.98, 50.56, 13.84)),
        Region("Berlin", BBox(52.34, 13.09, 52.68, 13.77)),
        Region("Brandenburg", BBox(51.36, 11.27, 53.56, 14.77)),
        Region("Bremen", BBox(53.01, 8.48, 53.61, 8.99)),
        Region("Hamburg", BBox(53.39, 9.73, 53.74, 10.33)),
        Region("Hessen", BBox(49.39, 7.77, 51.66, 10.24)),
        Region("Mecklenburg-Vorpommern", BBox(53.11, 10.59, 54.69, 14.41)),
        Region("Niedersachsen", BBox(51.29, 6.65, 53.89, 11.60)),
        Region("Nordrhein-Westfalen", BBox(50.32, 5.87, 52.53, 9.47)),
        Region("Rheinland-Pfalz", BBox(48.97, 6.11, 50.94, 8.51)),
        Region("Saarland", BBox(49.11, 6.36, 49.64, 7.41)),
        Region("Sachsen", BBox(50.17, 11.87, 51.68, 15.04)),
        Region("Sachsen-Anhalt", BBox(50.93, 10.56, 53.04, 13.19)),
        Region("Schleswig-Holstein", BBox(53.36, 7.87, 55.06, 11.31)),
        Region("Thüringen", BBox(50.20, 9.88, 51.65, 12.65)),
    )

    /** In welchem Bundesland liegt der Standort? Bei Überlappung das flächenkleinste (z. B. Stadtstaaten). */
    fun stateAt(lat: Double, lon: Double): Region? =
        GERMAN_STATES.filter { it.box.contains(lat, lon) }
            .minByOrNull { (it.box.north - it.box.south) * (it.box.east - it.box.west) }

    class GatewayFailure : IOException("HTTP 502")

    // ---------- Namen vergleichen (Laufzeit) ----------

    /** Kleinbuchstaben, ohne Akzente – wie Store.key() in HuCard. */
    fun key(input: String): String =
        Normalizer.normalize(input, Normalizer.Form.NFKD).replace(Regex("\\p{M}"), "")
            .lowercase(Locale.ROOT).replace("ß", "ss").trim()

    /** Vergleicher für eine Karte – wird einmal pro Karte gebaut, nicht pro Filiale. */
    fun matcher(card: Card): CardMatcher = CardMatcher(card)

    /** Passt ein Offline-Ort zu einer Karte? (Bequeme Einzelprüfung.) */
    fun matchesShop(card: Card, shop: RegionShop): Boolean = CardMatcher(card).matches(shop)

    // ---------- gezielte Abfrage nach den eigenen Karten ----------

    private fun escapeRegex(token: String): String =
        token.replace(Regex("([.^$*+?()\\[\\]{}|\\\\])"), "\\\\$1").replace("\"", "")

    /** Baut aus den Karten eine Overpass-Regex der gesuchten Filialnamen. Null = keine brauchbaren Karten. */
    private fun brandRegex(matchers: List<CardMatcher>): String? {
        val tokens = matchers.flatMap { it.rawNames }.filter { it.length >= 2 }.map { escapeRegex(it) }.distinct()
        return if (tokens.isEmpty()) null else tokens.joinToString("|")
    }

    private fun queryFor(regex: String, areaFilter: String): String =
        "[out:json][timeout:55];(" +
            "nwr$areaFilter[\"name\"~\"$regex\",i];" +
            "nwr$areaFilter[\"brand\"~\"$regex\",i];" +
            ");out center;"

    /** Alle Geschäfte + Bahnhöfe + Tankstellen im Gebiet – robust und vollständig. */
    private fun queryAllShops(areaFilter: String): String =
        "[out:json][timeout:55];(" +
            "nwr$areaFilter[\"railway\"~\"^(station|halt)$\"];" +
            "nwr$areaFilter[\"amenity\"=\"fuel\"];" +
            "nwr$areaFilter[\"shop\"];" +
            "nwr$areaFilter[\"amenity\"][\"name\"];" +
            ");out center;"

    // ---------- Netzwerk ----------

    /** Fragt die Server der Reihe nach, je zwei Versuche. Wirft, wenn alle scheitern. */
    private suspend fun fetchElements(query: String): JSONArray {
        val form = ("data=" + URLEncoder.encode(query, "UTF-8")).toByteArray(Charsets.UTF_8)
        var lastError: Exception? = null
        for (server in SERVERS) {
            repeat(2) { attempt ->
                try {
                    return postQuery(server, form)
                } catch (e: Exception) {
                    lastError = e
                    // 502/Timeout ist oft kurz – kurz warten und innerhalb des Servers nochmal
                    if (attempt == 0) delay(1200)
                }
            }
        }
        throw IOException(lastError?.localizedMessage ?: "Alle Server nicht erreichbar", lastError)
    }

    private fun postQuery(endpoint: String, form: ByteArray): JSONArray {
        val connection = URL(endpoint).openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 8_000
            connection.readTimeout = 70_000 // muss über dem Query-Timeout (55 s) liegen
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            connection.setFixedLengthStreamingMode(form.size)
            connection.outputStream.use { it.write(form) }
            val http = connection.responseCode
            if (http == 502 || http == 504) throw GatewayFailure()
            if (http == 429) throw IOException("zu viele Anfragen (429)")
            if (http != 200) throw IOException("HTTP $http")
            val text = (if (http == 200) connection.inputStream else connection.errorStream).use { input ->
                val bytes = input.readBytes()
                if (bytes.size > 40_000_000) throw IOException("Antwort zu groß")
                String(bytes, Charsets.UTF_8)
            }
            val response = JSONObject(text)
            // WICHTIG: Bei Abbruch/Timeout liefert Overpass HTTP 200 mit leeren elements + "remark".
            // Das darf NICHT als „0 Treffer" gewertet werden, sonst findet die App scheinbar nichts.
            val remark = response.optString("remark", "")
            val elements = response.optJSONArray("elements") ?: JSONArray()
            if (remark.isNotEmpty() && (elements.length() == 0 || remark.contains("timed out", true) || remark.contains("error", true))) {
                throw IOException("Server-Abbruch: $remark")
            }
            return elements
        } finally {
            connection.disconnect()
        }
    }

    private fun categoryOf(tags: JSONObject): String {
        val railway = tags.optString("railway")
        if (railway == "station" || railway == "halt") return CAT_RAILWAY
        if (tags.optString("amenity") == "fuel") return CAT_FUEL
        return CAT_SHOP
    }

    private fun placeName(tags: JSONObject, category: String): String {
        val name = tags.optString("name")
        if (name.isNotEmpty()) return name
        val brand = tags.optString("brand")
        if (brand.isNotEmpty()) return brand
        return when (category) {
            CAT_RAILWAY -> "Bahnhof"
            CAT_FUEL -> "Tankstelle"
            else -> "Geschäft ohne Namenseintrag"
        }
    }

    private fun shopsFrom(elements: JSONArray): List<RegionShop> {
        val out = ArrayList<RegionShop>(elements.length())
        for (i in 0 until elements.length()) {
            val e = elements.getJSONObject(i)
            val tags = e.optJSONObject("tags") ?: continue
            val pos = e.optJSONObject("center") ?: e
            val lat = pos.optDouble("lat")
            val lon = pos.optDouble("lon")
            if (!lat.isFinite() || !lon.isFinite()) continue
            val category = categoryOf(tags)
            out.add(RegionShop(placeName(tags, category), tags.optString("brand"), lat, lon, category))
        }
        return out
    }

    // ---------- Live-Suche (Umkreis beim Standort) ----------

    /** Sucht Filialen der eigenen Karten rund um den Standort (Suchradius + 150 m). */
    suspend fun search(lat: Double, lon: Double, radiusMeters: Int, cards: List<Card>): List<Place> =
        withContext(Dispatchers.IO) {
            val matchers = cards.map { CardMatcher(it) }.filter { it.byName }
            val regex = brandRegex(matchers) ?: return@withContext emptyList()
            val area = String.format(Locale.US, "(around:%d,%.4f,%.4f)", radiusMeters + 150, lat, lon)
            val shops = shopsFrom(fetchElements(queryFor(regex, area)))
            val result = mutableListOf<Place>()
            for (shop in shops) {
                for (m in matchers) {
                    if (m.matches(shop)) {
                        result += Place(cardId = m.card.id, label = shop.name, lat = shop.lat, lon = shop.lon, automatic = true)
                    }
                }
            }
            result
        }

    // ---------- Regions-Download (Kacheln) ----------

    /** Ergebnis eines Regions-Downloads. */
    data class DownloadResult(val total: Int, val matched: Int, val failedTiles: Int, val tiles: Int)

    /**
     * Lädt ALLE Geschäfte im angegebenen Rechteck, kachelweise und serverschonend, und speichert sie offline.
     * [onProgress] meldet (fertige Kacheln, Kacheln gesamt). So ist jede Karte (auch neue) abgedeckt.
     */
    suspend fun downloadArea(
        context: Context,
        box: BBox,
        cards: List<Card>,
        onProgress: (done: Int, total: Int) -> Unit,
    ): DownloadResult = withContext(Dispatchers.IO) {
        // Kleine Kacheln (ca. 22 km), damit der Server jede Abfrage schafft und nicht abbricht
        val step = 0.3
        val cols = max(1, ceil((box.east - box.west) / step).toInt())
        val rows = max(1, ceil((box.north - box.south) / step).toInt())
        val total = cols * rows
        val cap = 200
        onProgress(0, total.coerceAtMost(cap))

        val collected = LinkedHashMap<String, RegionShop>()
        var done = 0
        var failed = 0
        var anySuccess = false
        var lastError: Exception? = null

        outer@ for (r in 0 until rows) {
            for (c in 0 until cols) {
                if (done >= cap) break@outer
                val s = box.south + r * step
                val w = box.west + c * step
                val n = (s + step).coerceAtMost(box.north)
                val e = (w + step).coerceAtMost(box.east)
                val area = String.format(Locale.US, "(%.4f,%.4f,%.4f,%.4f)", s, w, n, e)
                try {
                    val shops = shopsFrom(fetchElements(queryAllShops(area)))
                    shops.forEach { collected[keyOf(it)] = it }
                    anySuccess = true
                } catch (ex: Exception) {
                    failed++
                    lastError = ex // einzelne Kachel überspringen
                }
                done++
                onProgress(done, total.coerceAtMost(cap))
                if (done < total.coerceAtMost(cap)) delay(900) // höflich gegenüber dem Gratis-Server
            }
        }

        if (!anySuccess) throw (lastError ?: IOException("Download fehlgeschlagen"))

        val all = collected.values.toList()
        saveRegion(context, all)
        val matchers = cards.map { CardMatcher(it) }
        val matched = all.count { shop -> matchers.any { it.matches(shop) } }
        DownloadResult(total = all.size, matched = matched, failedTiles = failed, tiles = done)
    }

    private fun keyOf(s: RegionShop) =
        "${s.category}|${s.name}|${Math.round(s.lat * 1e5)}|${Math.round(s.lon * 1e5)}"

    /** Umkreis-Rechteck (Radius in km) um einen Standort. */
    fun radiusBox(lat: Double, lon: Double, km: Double): BBox {
        val dLat = km / 111.0
        val dLon = km / (111.0 * cos(Math.toRadians(lat)).coerceAtLeast(0.01))
        return BBox(lat - dLat, lon - dLon, lat + dLat, lon + dLon)
    }

    // ---------- Regionale Offline-Daten ----------

    private fun bundledFile() = "wittenberg.json"
    private fun downloadFile(context: Context) = File(context.filesDir, "region_download.json")

    private fun parseRegion(json: String): List<RegionShop> {
        val arr = JSONArray(json)
        return (0 until arr.length()).mapNotNull { i ->
            val s = arr.optJSONArray(i) ?: return@mapNotNull null
            // 5. Element (Kategorie) ist optional – ältere Dateien ohne bleiben Geschäfte
            RegionShop(s.optString(0), s.optString(1), s.optDouble(2), s.optDouble(3), s.optString(4, CAT_SHOP))
                .takeIf { it.lat.isFinite() && it.lon.isFinite() }
        }
    }

    private fun saveRegion(context: Context, shops: List<RegionShop>) {
        val arr = JSONArray()
        shops.forEach {
            val row = JSONArray().put(it.name).put(it.brand).put(it.lat).put(it.lon)
            if (it.category != CAT_SHOP) row.put(it.category)
            arr.put(row)
        }
        downloadFile(context).writeText(arr.toString())
    }

    /** Eingebaute Wittenberg-Daten + heruntergeladene Region. */
    suspend fun loadRegion(context: Context): List<RegionShop> = withContext(Dispatchers.IO) {
        val bundled = runCatching {
            context.assets.open(bundledFile()).use { parseRegion(it.readBytes().toString(Charsets.UTF_8)) }
        }.getOrDefault(emptyList())
        val downloaded = runCatching {
            downloadFile(context).takeIf { it.exists() }?.let { parseRegion(it.readText()) }
        }.getOrNull() ?: emptyList()
        bundled + downloaded
    }

    /** Anzahl der heruntergeladenen Offline-Filialen. */
    suspend fun downloadedCount(context: Context): Int = withContext(Dispatchers.IO) {
        runCatching {
            downloadFile(context).takeIf { it.exists() }?.let { JSONArray(it.readText()).length() }
        }.getOrNull() ?: 0
    }

    fun clearDownloaded(context: Context) {
        runCatching { downloadFile(context).delete() }
    }
}
