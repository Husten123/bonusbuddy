package de.privat.kartenfach

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Übergibt Aufrufe von außen an die Oberfläche:
 * - Widget / Startbildschirm-Verknüpfung → Karte direkt anzeigen
 * - Bild aus einer anderen App geteilt → neue Karte aus dem Bild anlegen
 */
object IntentRouter {

    const val SCHEME = "bonusbuddy"

    /** Karte, deren Code sofort gezeigt werden soll. */
    val openCard = MutableStateFlow<Long?>(null)

    /** Geteiltes Bild, aus dem eine Karte erstellt werden soll. */
    val sharedImage = MutableStateFlow<Uri?>(null)

    fun cardUri(id: Long): Uri = Uri.parse("$SCHEME://karte/$id")

    /** Intent, der BonusBuddy öffnet und die Karte zeigt (für Widget und Verknüpfungen). */
    fun cardIntent(context: Context, id: Long): Intent =
        Intent(Intent.ACTION_VIEW, cardUri(id), context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    fun handle(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val data = intent.data ?: return
                if (data.scheme == SCHEME && data.host == "karte") {
                    data.lastPathSegment?.toLongOrNull()?.let { openCard.value = it }
                }
            }
            Intent.ACTION_SEND -> {
                if (intent.type?.startsWith("image/") == true) {
                    val uri: Uri? = if (Build.VERSION.SDK_INT >= 33) {
                        intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(Intent.EXTRA_STREAM)
                    }
                    if (uri != null) sharedImage.value = uri
                }
            }
        }
    }
}
