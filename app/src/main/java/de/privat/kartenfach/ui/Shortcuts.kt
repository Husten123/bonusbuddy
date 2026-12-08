package de.privat.kartenfach.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import de.privat.kartenfach.IntentRouter
import de.privat.kartenfach.data.Card
import de.privat.kartenfach.data.Logos

object Shortcuts {

    /** Legt eine Verknüpfung zur Karte auf dem Android-Startbildschirm an. Gibt eine Meldung zurück. */
    suspend fun pinCard(context: Context, card: Card): String {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            return "Der Android-Startbildschirm unterstützt diese Verknüpfung nicht."
        }
        val bitmap = Logos.load(context, card.packageName, card.logoPath)?.let { Logos.rounded(it) }
            ?: Logos.badgeBitmap(card.storeName, card.color)
        val title = if (card.label.isNotBlank()) "${card.storeName} · ${card.label}" else card.storeName
        val info = ShortcutInfoCompat.Builder(context, "card-${card.id}")
            .setShortLabel(title.take(24))
            .setLongLabel(title)
            .setIcon(IconCompat.createWithBitmap(bitmap))
            .setIntent(IntentRouter.cardIntent(context, card.id))
            .build()
        return if (ShortcutManagerCompat.requestPinShortcut(context, info, null)) {
            "Android fragt jetzt, wo die Verknüpfung hin soll."
        } else {
            "Die Verknüpfung konnte nicht erstellt werden."
        }
    }

    /** Öffnet die Original-App im Play Store. */
    fun openPlayStore(context: Context, packageName: String) {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(market)
        } catch (e: ActivityNotFoundException) {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$packageName"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
