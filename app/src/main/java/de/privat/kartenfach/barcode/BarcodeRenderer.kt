package de.privat.kartenfach.barcode

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter

/** Erzeugt aus Nummer + Format ein gestochen scharfes Barcode-Bild. */
object BarcodeRenderer {

    fun render(content: String, format: CodeFormat): Bitmap? = when (format.shape) {
        CodeShape.SQUARE -> render(content, format, 800, 800)
        CodeShape.WIDE -> render(content, format, 1200, 400)
        CodeShape.LINEAR -> render(content, format, 1200, 360)
    }

    /** Gibt null zurück, wenn die Nummer nicht zum Format passt. */
    fun render(content: String, format: CodeFormat, width: Int, height: Int): Bitmap? {
        if (content.isBlank()) return null
        return try {
            val hints = mapOf<EncodeHintType, Any>(
                EncodeHintType.MARGIN to if (format.shape == CodeShape.SQUARE) 1 else 4,
                EncodeHintType.CHARACTER_SET to "UTF-8",
            )
            val matrix = MultiFormatWriter().encode(content, format.zxing, width, height, hints)
            val w = matrix.width
            val h = matrix.height
            val pixels = IntArray(w * h)
            for (y in 0 until h) {
                val offset = y * w
                for (x in 0 until w) {
                    pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
                }
            }
            Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
        } catch (e: Exception) {
            null
        }
    }

    fun isValid(content: String, format: CodeFormat): Boolean =
        render(content, format, 240, 120) != null
}
