package de.privat.kartenfach.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import de.privat.kartenfach.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Selbst-Update über GitHub (Husten123/bonusbuddy).
 *
 *  • Normale App:  update.json       (neuestes Release oder Branch „apk“)
 *  • Testversion:  update-test.json  (Vorabversion „test“ oder Branch „apk“)
 *
 * update.json: {"versionCode":16,"versionName":"0.12.0","apk":"https://…/BonusBuddy.apk","notes":"…"}
 * Die APK wird heruntergeladen und über den Android-Paketinstaller installiert (Android fragt nach).
 */
object Updater {

    const val REPO = "Husten123/bonusbuddy"
    private const val PREFS = "updater"
    private const val KEY_LAST_CHECK = "last_check"
    private const val KEY_SKIPPED = "skipped_code"
    private const val KEY_AUTO = "auto"
    private const val CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L // höchstens alle 6 Stunden automatisch

    val isTestChannel: Boolean get() = BuildConfig.FLAVOR == "probe"

    /** Zwei Ablagen auf GitHub: die Releases und der Branch „apk“. Es gewinnt die neueste Version. */
    private val manifestUrls: List<String>
        get() = if (isTestChannel) listOf(
            "https://github.com/$REPO/releases/download/test/update-test.json",
            "https://raw.githubusercontent.com/$REPO/apk/update-test.json",
        ) else listOf(
            "https://github.com/$REPO/releases/latest/download/update.json",
            "https://raw.githubusercontent.com/$REPO/apk/update.json",
        )

    val releasesPage = "https://github.com/$REPO/releases"

    data class Release(val versionCode: Int, val versionName: String, val apkUrl: String, val notes: String)

    sealed class Check {
        data class Available(val release: Release) : Check()
        data object UpToDate : Check()
        data class Failed(val message: String) : Check()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isAutoEnabled(context: Context) = prefs(context).getBoolean(KEY_AUTO, true)
    fun setAutoEnabled(context: Context, on: Boolean) = prefs(context).edit().putBoolean(KEY_AUTO, on).apply()

    /** Automatische Prüfung beim Start: höchstens alle 6 Stunden, übersprungene Versionen werden nicht erneut angeboten. */
    suspend fun autoCheck(context: Context): Release? {
        if (!isAutoEnabled(context)) return null
        val p = prefs(context)
        val now = System.currentTimeMillis()
        if (now - p.getLong(KEY_LAST_CHECK, 0) < CHECK_INTERVAL_MS) return null
        p.edit().putLong(KEY_LAST_CHECK, now).apply()
        val result = check() as? Check.Available ?: return null
        return result.release.takeIf { it.versionCode != p.getInt(KEY_SKIPPED, -1) }
    }

    fun skip(context: Context, release: Release) =
        prefs(context).edit().putInt(KEY_SKIPPED, release.versionCode).apply()

    /** Fragt GitHub nach der neuesten Version. */
    suspend fun check(): Check = withContext(Dispatchers.IO) {
        val gefunden = mutableListOf<Release>()
        var erreichbar = false
        for (url in manifestUrls) {
            try {
                val conn = open(url)
                val code = conn.responseCode
                if (code == 404) { erreichbar = true; continue }
                if (code !in 200..299) continue
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                erreichbar = true
                gefunden += Release(
                    versionCode = json.getInt("versionCode"),
                    versionName = json.optString("versionName"),
                    apkUrl = json.getString("apk"),
                    notes = json.optString("notes").trim(),
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // nächste Ablage versuchen
            }
        }
        val neu = gefunden.maxByOrNull { it.versionCode }
        when {
            neu != null && neu.versionCode > BuildConfig.VERSION_CODE -> Check.Available(neu)
            erreichbar -> Check.UpToDate
            else -> Check.Failed("Keine Verbindung zu GitHub.")
        }
    }

    /** Lädt die APK herunter. [onProgress] bekommt 0..1 (oder -1, wenn die Größe unbekannt ist). */
    suspend fun download(context: Context, release: Release, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "BonusBuddy-${release.versionCode}.apk")
        val conn = open(release.apkUrl)
        if (conn.responseCode !in 200..299) error("Download fehlgeschlagen (HTTP ${conn.responseCode})")
        val total = conn.contentLengthLong
        conn.inputStream.use { input ->
            file.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                var done = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    done += n
                    onProgress(if (total > 0) done.toFloat() / total else -1f)
                }
            }
        }
        file
    }

    /** Darf BonusBuddy Apps installieren? (Einmalig in Android erlauben.) */
    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    /** Übergibt die APK an den Android-Paketinstaller. Android zeigt danach „Aktualisieren?“ an. */
    fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("BonusBuddy.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val intent = Intent(context, InstallResultReceiver::class.java)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
            val pending = PendingIntent.getBroadcast(context, sessionId, intent, flags)
            session.commit(pending.intentSender)
        }
    }

    private fun open(url: String): HttpURLConnection {
        var current = URL(url)
        repeat(5) {
            val c = current.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.setRequestProperty("User-Agent", "BonusBuddy-Updater")
            c.setRequestProperty("Cache-Control", "no-cache")
            val code = c.responseCode
            if (code in 300..399) {
                val loc = c.getHeaderField("Location") ?: return c
                current = URL(current, loc) // GitHub leitet auf einen anderen Server weiter
                c.disconnect()
            } else {
                return c
            }
        }
        error("Zu viele Weiterleitungen")
    }
}

/** Empfängt das Ergebnis des Paketinstallers. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                // Android möchte die Bestätigung „Aktualisieren?“ anzeigen
                @Suppress("DEPRECATION")
                val confirm = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(confirm) }
            }
            PackageInstaller.STATUS_SUCCESS -> Unit // App wird neu gestartet
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
                val hint = if (msg.contains("signature", true) || msg.contains("conflict", true) || msg.contains("INCOMPATIBLE", true)) {
                    "Update nicht möglich: Die installierte App wurde anders signiert. Einmal deinstallieren (vorher Sicherung exportieren!) und die APK von GitHub installieren."
                } else {
                    "Update fehlgeschlagen. $msg"
                }
                Toast.makeText(context, hint, Toast.LENGTH_LONG).show()
            }
        }
    }
}
