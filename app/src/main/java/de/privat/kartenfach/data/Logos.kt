package de.privat.kartenfach.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Logos kommen aus zwei Quellen:
 * 1. dem Symbol der verknüpften Händler-App (automatisch, wenn die App installiert ist)
 * 2. einem eigenen Bild aus der Galerie
 * Daraus wird auch die Hintergrundfarbe der Karte berechnet.
 */
object Logos {

    private val cache = LruCache<String, Bitmap>(96)

    suspend fun load(context: Context, packageName: String?, logoPath: String?): Bitmap? =
        withContext(Dispatchers.IO) {
            val key = logoPath ?: packageName ?: return@withContext null
            cache.get(key)?.let { return@withContext it }
            val bitmap = if (logoPath != null) {
                BitmapFactory.decodeFile(logoPath)
            } else {
                runCatching {
                    context.packageManager.getApplicationIcon(packageName!!).toBitmap(192, 192)
                }.getOrNull()
            }
            bitmap?.also { cache.put(key, it) }
        }

    /**
     * Wählt eine kräftige Markenfarbe aus dem Logo.
     * Bevorzugt wird die häufigste Farbe – außer sie ist Weiß, Schwarz oder grau.
     */
    fun colorFrom(bitmap: Bitmap): Int? {
        val palette = Palette.from(bitmap).maximumColorCount(16).generate()
        fun Palette.Swatch.isBrandLike(): Boolean {
            val (_, saturation, lightness) = hsl
            return saturation >= 0.3f && lightness in 0.15f..0.85f
        }
        val candidates = listOfNotNull(
            palette.dominantSwatch,
            palette.vibrantSwatch,
            palette.darkVibrantSwatch,
            palette.lightVibrantSwatch,
            palette.mutedSwatch,
            palette.darkMutedSwatch,
        )
        return (candidates.firstOrNull { it.isBrandLike() } ?: candidates.firstOrNull())?.rgb
    }

    suspend fun colorFor(context: Context, packageName: String?, logoPath: String?): Int? =
        load(context, packageName, logoPath)?.let { bmp ->
            withContext(Dispatchers.Default) { colorFrom(bmp) }
        }

    /** Logo mit abgerundeten Ecken auf weißem Grund (für Widget und Verknüpfungen). */
    fun rounded(source: Bitmap, size: Int = 144): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        val rect = android.graphics.RectF(0f, 0f, size.toFloat(), size.toFloat())
        val radius = size * 0.27f
        paint.color = android.graphics.Color.WHITE
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_ATOP)
        canvas.drawBitmap(source, null, rect, paint)
        return out
    }

    /** Farbiges Quadrat mit Anfangsbuchstaben – wenn es kein Logo gibt. */
    fun badgeBitmap(name: String, color: Int, size: Int = 144): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        val radius = size * 0.27f
        paint.color = color
        canvas.drawRoundRect(android.graphics.RectF(0f, 0f, size.toFloat(), size.toFloat()), radius, radius, paint)
        val luminance = androidx.core.graphics.ColorUtils.calculateLuminance(color)
        paint.color = if (luminance > 0.5) 0xFF151515.toInt() else android.graphics.Color.WHITE
        paint.textSize = size * 0.5f
        paint.textAlign = android.graphics.Paint.Align.CENTER
        paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
        val y = size / 2f - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText(name.trim().take(1).uppercase(), size / 2f, y, paint)
        return out
    }

    /** Speichert ein Bitmap als PNG im App-Speicher (z. B. Codeausschnitt). */
    suspend fun saveBitmap(context: Context, bitmap: Bitmap, folder: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, folder).apply { mkdirs() }
            val file = File(dir, "${UUID.randomUUID()}.png")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            file.absolutePath
        }.getOrNull()
    }

    /** Kopiert ein Bild aus der Galerie verkleinert in den App-Speicher und gibt den Pfad zurück. */
    suspend fun saveFromUri(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 256 && bounds.outHeight / (sample * 2) >= 256) sample *= 2
            val source = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return@runCatching null

            val scale = 256f / maxOf(source.width, source.height)
            val bitmap = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    source,
                    (source.width * scale).toInt().coerceAtLeast(1),
                    (source.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
            } else source

            val dir = File(context.filesDir, "logos").apply { mkdirs() }
            val file = File(dir, "${UUID.randomUUID()}.png")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            file.absolutePath
        }.getOrNull()
    }
}
