package de.privat.kartenfach.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import de.privat.kartenfach.IntentRouter
import de.privat.kartenfach.MainActivity
import de.privat.kartenfach.R
import de.privat.kartenfach.data.AppDatabase
import de.privat.kartenfach.data.Logos
import de.privat.kartenfach.data.SettingsStore
import de.privat.kartenfach.data.Sorting
import de.privat.kartenfach.data.isArchived
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Startbildschirm-Widget mit bis zu vier Favoriten (ohne Favoriten: die meistgenutzten Karten).
 * Antippen öffnet BonusBuddy direkt mit dem Code der Karte.
 */
class CardsWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        scope.launch {
            try {
                render(context, manager, appWidgetIds)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        private val slots = listOf(
            Triple(R.id.slot1, R.id.logo1, R.id.name1),
            Triple(R.id.slot2, R.id.logo2, R.id.name2),
            Triple(R.id.slot3, R.id.logo3, R.id.name3),
            Triple(R.id.slot4, R.id.logo4, R.id.name4),
        )

        /** Nach jeder Änderung an Karten aufrufen. */
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, CardsWidget::class.java))
            if (ids.isEmpty()) return
            scope.launch { render(context.applicationContext, manager, ids) }
        }

        private suspend fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val all = AppDatabase.get(context).cardDao().getAll().filter { !it.isArchived() }
            val sort = SettingsStore.get(context).current.sort
            val favorites = Sorting.sort(all.filter { it.favorite }, sort)
            val shown = (favorites.ifEmpty { Sorting.sort(all, sort) }).take(4)

            val views = RemoteViews(context.packageName, R.layout.widget_cards)
            views.setViewVisibility(R.id.empty, if (shown.isEmpty()) View.VISIBLE else View.GONE)
            views.setOnClickPendingIntent(
                R.id.empty,
                PendingIntent.getActivity(
                    context, 0,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            slots.forEachIndexed { i, (slot, logo, name) ->
                val card = shown.getOrNull(i)
                if (card == null) {
                    views.setViewVisibility(slot, View.GONE)
                } else {
                    views.setViewVisibility(slot, View.VISIBLE)
                    val bmp = Logos.load(context, card.packageName, card.logoPath)
                        ?.let { Logos.rounded(it) }
                        ?: Logos.badgeBitmap(card.storeName, card.color)
                    views.setImageViewBitmap(logo, bmp)
                    views.setTextViewText(name, card.storeName)
                    views.setOnClickPendingIntent(
                        slot,
                        PendingIntent.getActivity(
                            context,
                            card.id.toInt(),
                            IntentRouter.cardIntent(context, card.id),
                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                        ),
                    )
                }
            }
            ids.forEach { manager.updateAppWidget(it, views) }
        }
    }
}
