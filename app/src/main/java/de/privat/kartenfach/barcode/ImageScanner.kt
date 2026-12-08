package de.privat.kartenfach.barcode

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.net.Uri
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class ScanResult(
    val value: String,
    val format: CodeFormat,
    /** Bildausschnitt des Codes (nur beim Bild-Import) – für Codes, die sich nicht neu zeichnen lassen */
    val crop: Bitmap? = null,
)

fun Barcode.toScanResult(): ScanResult? {
    val value = rawValue?.takeIf { it.isNotEmpty() } ?: return null
    val detected = CodeFormat.fromMlKit(this.format) ?: CodeFormat.fallbackFor(value)
    return ScanResult(value, detected)
}

/** Lädt ein Bild verkleinert (max. ca. 3000 px Kantenlänge). */
private fun decodeBitmap(context: Context, uri: Uri): Bitmap? {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 3000) sample *= 2
    return resolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}

private fun cropAround(bitmap: Bitmap, box: Rect?): Bitmap? {
    if (box == null) return null
    val margin = (maxOf(box.width(), box.height()) * 0.08f).toInt() + 8
    val left = (box.left - margin).coerceAtLeast(0)
    val top = (box.top - margin).coerceAtLeast(0)
    val right = (box.right + margin).coerceAtMost(bitmap.width)
    val bottom = (box.bottom + margin).coerceAtMost(bitmap.height)
    if (right <= left || bottom <= top) return null
    return Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top)
}

/**
 * Liest alle Codes aus einem Bild (z. B. Screenshot aus der Galerie).
 * Sortiert nach Größe – der größte Code ist fast immer die Kundenkarte.
 */
suspend fun scanImageAll(context: Context, uri: Uri): List<ScanResult> = withContext(Dispatchers.IO) {
    val bitmap = decodeBitmap(context, uri) ?: throw IllegalArgumentException("Bild nicht lesbar")
    val scanner = BarcodeScanning.getClient()
    try {
        scanner.process(InputImage.fromBitmap(bitmap, 0)).await()
            .filter { !it.rawValue.isNullOrEmpty() }
            .sortedByDescending { b -> b.boundingBox?.let { it.width() * it.height() } ?: 0 }
            .mapNotNull { b -> b.toScanResult()?.copy(crop = cropAround(bitmap, b.boundingBox)) }
            .distinctBy { it.value to it.format }
    } finally {
        scanner.close()
    }
}
