package de.privat.kartenfach.filialen

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.GZIPInputStream
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Ein Ort aus den Filialdaten, fertig zum Anzeigen. */
data class Ort(
    val name: String,
    val marke: String,
    val art: String,
    val strasse: String,
    val lat: Double,
    val lon: Double,
    /** Entfernung bis zum Gebäuderand in Metern (0 = man steht davor oder drin). */
    val meter: Double,
    /**
     * Reihenfolge, wenn mehrere Läden in Frage kommen. Ab 20 m zählt die Entfernung. Näher dran – etwa wenn sich zwei
     * Läden eine Wand teilen – gewinnt der, in dessen Mitte man eher steht (Takko neben dem großen Kaufland).
     */
    val rang: Double = meter,
)

/**
 * Alle Geschäfte, Lokale, Tankstellen und Bahnhöfe Deutschlands – kompakt im Speicher.
 * Erzeugt von tools/filialdaten/aufbereiten.py.   Daten © OpenStreetMap-Mitwirkende, ODbL.
 *
 * Die Orte sind nach Breitengrad sortiert. Gleiche Kombinationen aus Art, Name und Marke
 * („supermarket / Lidl / Lidl“) stehen nur einmal da ([sorteArt], [sorteName], [sorteMarke]).
 */
class Filialdaten private constructor(
    /** Stand als JJJJMMTT */
    val stand: Int,
    private val texte: ByteArray,
    private val textStart: IntArray,
    private val arten: List<String>,
    private val sorteArt: IntArray,
    private val sorteName: IntArray,
    private val sorteMarke: IntArray,
    private val lat: IntArray,
    private val lon: IntArray,
    private val sorte: IntArray,
    private val strasse: IntArray,
    private val rand: ByteArray,
) {
    val anzahl: Int get() = lat.size

    /** Vergleichsformen aller Texte, einmal beim Laden berechnet. */
    private val normText: ByteArray
    private val normStart: IntArray

    init {
        val out = ByteArrayOutputStream(texte.size)
        val start = IntArray(textStart.size)
        for (i in 0 until textStart.size - 1) {
            start[i] = out.size()
            out.write(Texte.norm(text(i)).toByteArray(Charsets.UTF_8))
        }
        start[start.size - 1] = out.size()
        normText = out.toByteArray()
        normStart = start
    }

    // textStart hat einen Eintrag mehr als Texte; zwischen zwei Texten steht ein Zeilenumbruch
    private fun text(i: Int): String {
        val bis = textStart[i + 1] - 1
        return String(texte, textStart[i], bis - textStart[i], Charsets.UTF_8)
    }

    // ---------- Zuordnung ----------

    /** 2 = gleich, 1 = beginnt mit diesem Wort, 0 = passt nicht. */
    private fun vergleiche(textNr: Int, key: ByteArray): Int {
        val von = normStart[textNr]
        val laenge = normStart[textNr + 1] - von
        if (laenge < key.size || key.isEmpty()) return 0
        for (j in key.indices) if (normText[von + j] != key[j]) return 0
        return when {
            laenge == key.size -> 2
            normText[von + key.size] == ' '.code.toByte() -> 1
            else -> 0
        }
    }

    /** Nummern aller Orte, die zu einer der Regeln passen (aufsteigend). */
    fun treffer(regeln: List<Regel>): IntArray {
        val sorteOk = BooleanArray(sorteArt.size)
        for (regel in regeln) {
            val artOk = BooleanArray(arten.size) { regel.erlaubt(arten[it]) }
            if (regel.namen.isEmpty()) {                       // z. B. „alle Bahnhöfe“
                if (regel.nurNachArt) for (i in sorteOk.indices) if (artOk[sorteArt[i]]) sorteOk[i] = true
                continue
            }
            val passt = klassen(regel.namen)
            val aus = if (regel.nicht.isEmpty()) null else klassen(regel.nicht)
            for (i in sorteOk.indices) {
                if (sorteOk[i] || !artOk[sorteArt[i]]) continue
                val n = sorteName[i]; val m = sorteMarke[i]
                if (passt[n].toInt() == 0 && passt[m].toInt() == 0) continue
                if (aus != null && (aus[n].toInt() != 0 || aus[m].toInt() != 0)) continue
                sorteOk[i] = true
            }
        }
        var n = 0
        for (s in sorte) if (sorteOk[s]) n++
        val aus = IntArray(n)
        n = 0
        for (i in sorte.indices) if (sorteOk[sorte[i]]) aus[n++] = i
        return aus
    }

    /** Für jeden Text: passt er zu einem der Namen? Kurze Namen („dm“) nur bei exakter Übereinstimmung. */
    private fun klassen(namen: List<String>): ByteArray {
        val aus = ByteArray(textStart.size - 1)
        for (name in namen) {
            val key = name.toByteArray(Charsets.UTF_8)
            val nurExakt = name.length <= 2
            for (i in aus.indices) {
                val v = vergleiche(i, key)
                if (v > aus[i] && (v == 2 || !nurExakt)) aus[i] = v.toByte()
            }
        }
        return aus
    }

    // ---------- Entfernungen ----------

    /** Luftlinie bis zum Gebäuderand in Metern. */
    fun entfernung(nr: Int, vonLat: Double, vonLon: Double): Double =
        max(0.0, meter(vonLat, vonLon, lat[nr] / 1e5, lon[nr] / 1e5) - (rand[nr].toInt() and 0xFF))

    fun ort(nr: Int, vonLat: Double, vonLon: Double): Ort {
        val meter = entfernung(nr, vonLat, vonLon)
        val halb = rand[nr].toInt() and 0xFF
        val rang = if (meter >= 20) 20 + meter else meter(vonLat, vonLon, lat[nr] / 1e5, lon[nr] / 1e5) / (halb + 20)
        return Ort(
        name = text(sorteName[sorte[nr]]),
        marke = text(sorteMarke[sorte[nr]]),
        art = arten[sorteArt[sorte[nr]]],
        strasse = text(strasse[nr]),
        lat = lat[nr] / 1e5,
        lon = lon[nr] / 1e5,
        meter = meter,
        rang = rang,
        )
    }

    /** Die [max] nächsten der angegebenen Orte. */
    fun naechste(nummern: IntArray, vonLat: Double, vonLon: Double, max: Int = 1): List<Ort> {
        if (nummern.isEmpty()) return emptyList()
        val besteNr = IntArray(min(max, nummern.size)) { -1 }
        val besteD = DoubleArray(besteNr.size) { Double.MAX_VALUE }
        for (nr in nummern) {
            // Grobe Vorauswahl: allein der Breitenunterschied ist schon weiter als der bisher schlechteste Treffer
            val dLat = Math.abs(lat[nr] / 1e5 - vonLat) * 111_000 - 255
            if (dLat > besteD[besteD.size - 1]) continue
            val d = entfernung(nr, vonLat, vonLon)
            if (d >= besteD[besteD.size - 1]) continue
            var p = besteD.size - 1
            while (p > 0 && besteD[p - 1] > d) { besteD[p] = besteD[p - 1]; besteNr[p] = besteNr[p - 1]; p-- }
            besteD[p] = d; besteNr[p] = nr
        }
        return besteNr.filter { it >= 0 }.map { ort(it, vonLat, vonLon) }
    }

    /** Alle Orte im Umkreis, nächster zuerst. */
    fun umgebung(vonLat: Double, vonLon: Double, radius: Double, max: Int = 200): List<Ort> {
        val dLat = ((radius + 255) / 111_000 * 1e5).toInt() + 1
        val mitte = (vonLat * 1e5).toInt()
        var i = untereGrenze(mitte - dLat)
        val aus = ArrayList<Ort>()
        while (i < lat.size && lat[i] <= mitte + dLat) {
            if (entfernung(i, vonLat, vonLon) <= radius) aus += ort(i, vonLat, vonLon)
            i++
        }
        return aus.sortedBy { it.meter }.take(max)
    }

    private fun untereGrenze(wert: Int): Int {
        var a = 0; var b = lat.size
        while (a < b) { val m = (a + b) ushr 1; if (lat[m] < wert) a = m + 1 else b = m }
        return a
    }

    companion object {

        /** Liest filialen.bin. Wirft [IOException], wenn die Datei unvollständig oder kaputt ist. */
        fun lies(strom: InputStream): Filialdaten =
            DataInputStream(BufferedInputStream(GZIPInputStream(strom, 64 * 1024), 64 * 1024)).use { Leser(it).lies() }

        /** Nur den Stand (JJJJMMTT) lesen, ohne alles zu laden. */
        fun stand(strom: InputStream): Int = DataInputStream(GZIPInputStream(strom, 512)).run {
            val kopf = ByteArray(4).also { readFully(it) }
            if (String(kopf, Charsets.US_ASCII) != "BBF1") throw IOException("Unbekanntes Format der Filialdaten")
            readInt()
        }

        fun meter(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
            return 2 * 6_371_000.0 * asin(sqrt(min(1.0, a)))
        }
    }

    /** Liest Abschnitt für Abschnitt, damit nie die ganze Datei doppelt im Speicher liegt. */
    private class Leser(private val ein: DataInputStream) {
        private fun bytes(n: Int): ByteArray {
            if (n < 0 || n > 100_000_000) throw IOException("Filialdaten beschädigt")
            return ByteArray(n).also { ein.readFully(it) }
        }

        /** 32-Bit-Zahlen, byteweise in vier Ebenen abgelegt. */
        private fun ebenen(n: Int): IntArray {
            val aus = IntArray(n)
            for (schieben in intArrayOf(24, 16, 8, 0)) {
                val e = bytes(n)
                for (i in 0 until n) aus[i] = aus[i] or ((e[i].toInt() and 0xFF) shl schieben)
            }
            return aus
        }

        fun lies(): Filialdaten {
            if (String(bytes(4), Charsets.US_ASCII) != "BBF1") throw IOException("Unbekanntes Format der Filialdaten")
            val stand = ein.readInt()
            val nTexte = ein.readInt()
            val texte = bytes(ein.readInt())
            if (nTexte < 1 || nTexte - 1 != texte.count { it == ZEILE }) throw IOException("Filialdaten beschädigt")
            val start = IntArray(nTexte + 1)
            var k = 1
            for (i in texte.indices) if (texte[i] == ZEILE) start[k++] = i + 1
            start[nTexte] = texte.size + 1
            val nArten = ein.readInt()
            val arten = String(bytes(ein.readInt()), Charsets.UTF_8).split("\n")
            if (arten.size != nArten) throw IOException("Filialdaten beschädigt")
            val nSorten = ein.readInt()
            val sArt = ebenen(nSorten); val sName = ebenen(nSorten); val sMarke = ebenen(nSorten)
            val n = ein.readInt()
            val lat = ebenen(n)
            for (i in 1 until n) lat[i] += lat[i - 1]
            return Filialdaten(stand, texte, start, arten, sArt, sName, sMarke, lat, ebenen(n), ebenen(n), ebenen(n), bytes(n))
        }
    }

}

private const val ZEILE: Byte = 10
