package de.privat.kartenfach.backup

import android.content.Context
import android.util.Base64
import de.privat.kartenfach.data.AppDatabase
import de.privat.kartenfach.data.Card
import de.privat.kartenfach.data.Place
import de.privat.kartenfach.widget.CardsWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Karten per QR-Code von Handy zu Handy übertragen – ohne Konto, ohne Internet.
 *
 * Die Karten werden kompakt als JSON gepackt, komprimiert und auf mehrere QR-Codes verteilt:
 * `BBQ1:<sitzung>:<nr>:<anzahl>:<daten>`. Logos und Bildausschnitte werden nicht übertragen
 * (zu groß) – Logos kommen auf dem Zielhandy automatisch aus der installierten App.
 */
object QrTransfer {

    private const val PREFIX = "BBQ1"
    /** Zeichen pro QR-Code – gut lesbar auch vom Bildschirm eines anderen Handys. */
    private const val CHUNK = 550

    // ---------- Senden ----------

    fun encode(cards: List<Card>, places: List<Place>): List<String> {
        val arr = JSONArray()
        cards.forEach { c ->
            val o = JSONObject()
                .put("n", c.storeName)
                .put("c", c.number)
                .put("f", c.format)
                .put("k", c.color)
            if (c.label.isNotBlank()) o.put("l", c.label)
            c.packageName?.let { o.put("p", it) }
            c.type?.let { o.put("t", it) }
            c.kind?.let { o.put("d", it) }
            c.expiresAt?.let { o.put("e", it) }
            c.poiType?.let { o.put("o", it) }
            c.storeQuery?.let { o.put("q", it) }
            c.totpSecret?.let { o.put("s", it) }
            if (c.favorite) o.put("v", 1)
            val own = places.filter { it.cardId == c.id && !it.automatic }
            if (own.isNotEmpty()) {
                o.put("w", JSONArray(own.map { JSONArray().put(it.label).put(it.lat).put(it.lon) }))
            }
            arr.put(o)
        }
        val packed = Base64.encodeToString(deflate(arr.toString().toByteArray(Charsets.UTF_8)), Base64.NO_WRAP or Base64.URL_SAFE)
        val session = (1..4).map { "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".random() }.joinToString("")
        val parts = packed.chunked(CHUNK)
        return parts.mapIndexed { i, part -> "$PREFIX:$session:${i + 1}:${parts.size}:$part" }
    }

    // ---------- Empfangen ----------

    /** Sammelt gescannte Teile einer Übertragung. */
    class Receiver {
        private var session: String? = null
        private val parts = sortedMapOf<Int, String>()
        var total: Int = 0
            private set

        val received: Int get() = parts.size
        val complete: Boolean get() = total > 0 && parts.size == total

        /** Gibt true zurück, wenn der Code neu und gültig war. */
        fun offer(raw: String): Boolean {
            if (!raw.startsWith("$PREFIX:")) return false
            val bits = raw.split(":", limit = 5)
            if (bits.size != 5) return false
            val id = bits[1]
            val nr = bits[2].toIntOrNull() ?: return false
            val count = bits[3].toIntOrNull() ?: return false
            if (nr !in 1..count || count > 500) return false
            if (session != id) { // neue Übertragung → von vorn sammeln
                session = id
                parts.clear()
                total = count
            }
            if (parts.containsKey(nr)) return false
            parts[nr] = bits[4]
            return true
        }

        fun isTransferCode(raw: String) = raw.startsWith("$PREFIX:")

        fun payload(): String = parts.values.joinToString("")
    }

    /** Fügt empfangene Karten hinzu; vorhandene (gleiches Geschäft + Nummer) werden übersprungen. */
    suspend fun import(context: Context, payload: String): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val json = String(inflate(Base64.decode(payload, Base64.NO_WRAP or Base64.URL_SAFE)), Charsets.UTF_8)
        val arr = JSONArray(json)
        val dao = AppDatabase.get(context).cardDao()
        val existing = dao.getAll()
        var maxPos = existing.maxOfOrNull { it.position ?: 0 } ?: 0
        var added = 0
        var skipped = 0
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val name = o.optString("n").trim()
            val number = o.optString("c")
            val pkg = if (o.has("p")) o.getString("p") else null
            if (name.isEmpty()) continue
            val dup = existing.any {
                it.storeName.equals(name, true) && it.number == number && it.label == o.optString("l") && it.packageName == pkg
            }
            if (dup) { skipped++; continue }
            val card = Card(
                storeName = name,
                label = o.optString("l"),
                number = number,
                format = o.optString("f", "CODE_128"),
                color = o.optInt("k"),
                packageName = pkg,
                favorite = o.optInt("v") == 1,
                type = if (o.has("t")) o.getString("t") else null,
                kind = if (o.has("d")) o.getString("d") else null,
                expiresAt = if (o.has("e")) o.getLong("e") else null,
                poiType = if (o.has("o")) o.getString("o") else null,
                storeQuery = if (o.has("q")) o.getString("q") else null,
                totpSecret = if (o.has("s")) o.getString("s") else null,
                position = ++maxPos,
            )
            val id = dao.insert(card)
            o.optJSONArray("w")?.let { w ->
                dao.insertPlaces((0 until w.length()).map { j ->
                    val p = w.getJSONArray(j)
                    Place(cardId = id, label = p.optString(0), lat = p.getDouble(1), lon = p.getDouble(2))
                })
            }
            added++
        }
        CardsWidget.refresh(context)
        added to skipped
    }

    // ---------- Komprimierung ----------

    private fun deflate(data: ByteArray): ByteArray {
        val d = Deflater(Deflater.BEST_COMPRESSION)
        d.setInput(data); d.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (!d.finished()) out.write(buf, 0, d.deflate(buf))
        d.end()
        return out.toByteArray()
    }

    private fun inflate(data: ByteArray): ByteArray {
        val inf = Inflater()
        inf.setInput(data)
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (!inf.finished()) {
            val n = inf.inflate(buf)
            if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break
            out.write(buf, 0, n)
            if (out.size() > 5_000_000) break
        }
        inf.end()
        return out.toByteArray()
    }
}
