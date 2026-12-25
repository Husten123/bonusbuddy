package de.privat.kartenfach.filialen

import android.content.Context
import android.net.ConnectivityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Lädt die Filialdaten: eingebaut in der App, oder – falls neuer – die von GitHub nachgeladenen.
 * Der Standort verlässt dabei nie das Handy; es wird immer ganz Deutschland geladen.
 */
object FilialSpeicher {

    private const val DATEI = "filialen.bin"
    private const val QUELLE = "https://raw.githubusercontent.com/Husten123/bonusbuddy/daten/"
    private const val MERKER = "filialdaten"
    private const val AUTOMATISCH_ALLE_MS = 14L * 24 * 60 * 60 * 1000

    sealed class Ergebnis {
        data class Neu(val daten: Filialdaten) : Ergebnis()
        data object SchonAktuell : Ergebnis()
        data class Fehler(val text: String) : Ergebnis()
    }

    suspend fun lade(context: Context): Filialdaten = withContext(Dispatchers.IO) {
        // Überbleibsel der alten Bundesland-Downloads – steckt jetzt alles in den Filialdaten
        runCatching { File(context.filesDir, "region_download.json").delete() }
        val geladen = File(context.filesDir, DATEI)
        if (geladen.exists()) {
            val eingebaut = context.assets.open(DATEI).use { Filialdaten.stand(it) }
            try {
                if (geladen.inputStream().use { Filialdaten.stand(it) } > eingebaut) {
                    return@withContext geladen.inputStream().use { Filialdaten.lies(it) }
                }
            } catch (e: Exception) {
                // beschädigt → weg damit, die eingebauten Daten sind immer da
            }
            geladen.delete()
        }
        context.assets.open(DATEI).use { Filialdaten.lies(it) }
    }

    /** Automatisch höchstens alle zwei Wochen und nur, wenn es kein Datenvolumen kostet. */
    fun automatischFaellig(context: Context): Boolean {
        val m = context.getSharedPreferences(MERKER, Context.MODE_PRIVATE)
        val netz = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        return System.currentTimeMillis() - m.getLong("geprueft", 0) > AUTOMATISCH_ALLE_MS &&
            netz?.activeNetwork != null && !netz.isActiveNetworkMetered
    }

    suspend fun aktualisiere(context: Context, vorhandenerStand: Int, fortschritt: (Float) -> Unit = {}): Ergebnis =
        withContext(Dispatchers.IO) {
            try {
                val info = JSONObject(verbinde("filialen.json").use { it.readBytes().toString(Charsets.UTF_8) })
                context.getSharedPreferences(MERKER, Context.MODE_PRIVATE).edit()
                    .putLong("geprueft", System.currentTimeMillis()).apply()
                if (info.getInt("stand") <= vorhandenerStand) return@withContext Ergebnis.SchonAktuell
                val gesamt = info.getLong("bytes")
                val teil = File(context.cacheDir, "$DATEI.teil")
                val pruef = MessageDigest.getInstance("SHA-256")
                verbinde(DATEI).use { ein ->
                    teil.outputStream().use { aus ->
                        val buf = ByteArray(64 * 1024)
                        var fertig = 0L
                        while (true) {
                            val n = ein.read(buf)
                            if (n < 0) break
                            aus.write(buf, 0, n); pruef.update(buf, 0, n)
                            fertig += n
                            fortschritt((fertig.toFloat() / gesamt).coerceIn(0f, 1f))
                        }
                    }
                }
                if (pruef.digest().joinToString("") { "%02x".format(it) } != info.getString("sha256")) {
                    teil.delete()
                    return@withContext Ergebnis.Fehler("Der Download war unvollständig. Bitte noch einmal versuchen.")
                }
                val daten = teil.inputStream().use { Filialdaten.lies(it) } // erst prüfen, dann übernehmen
                val ziel = File(context.filesDir, DATEI)
                teil.copyTo(ziel, overwrite = true)
                teil.delete()
                Ergebnis.Neu(daten)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Ergebnis.Fehler("Neue Filialdaten gerade nicht erreichbar. Die vorhandenen funktionieren weiter.")
            }
        }

    private fun verbinde(name: String): InputStream {
        val c = URL(QUELLE + name).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", "BonusBuddy")
        if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
        return c.inputStream
    }
}
