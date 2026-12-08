package de.privat.kartenfach.barcode

import com.google.mlkit.vision.barcode.common.Barcode
import com.google.zxing.BarcodeFormat

enum class CodeShape { LINEAR, WIDE, SQUARE }

/** Alle Formate, die die App erkennen (ML Kit) und wieder erzeugen (ZXing) kann. */
enum class CodeFormat(
    val displayName: String,
    val zxing: BarcodeFormat,
    val mlKit: Int,
    val shape: CodeShape,
) {
    EAN_13("EAN-13", BarcodeFormat.EAN_13, Barcode.FORMAT_EAN_13, CodeShape.LINEAR),
    EAN_8("EAN-8", BarcodeFormat.EAN_8, Barcode.FORMAT_EAN_8, CodeShape.LINEAR),
    UPC_A("UPC-A", BarcodeFormat.UPC_A, Barcode.FORMAT_UPC_A, CodeShape.LINEAR),
    UPC_E("UPC-E", BarcodeFormat.UPC_E, Barcode.FORMAT_UPC_E, CodeShape.LINEAR),
    CODE_128("Code 128", BarcodeFormat.CODE_128, Barcode.FORMAT_CODE_128, CodeShape.LINEAR),
    CODE_39("Code 39", BarcodeFormat.CODE_39, Barcode.FORMAT_CODE_39, CodeShape.LINEAR),
    CODE_93("Code 93", BarcodeFormat.CODE_93, Barcode.FORMAT_CODE_93, CodeShape.LINEAR),
    CODABAR("Codabar", BarcodeFormat.CODABAR, Barcode.FORMAT_CODABAR, CodeShape.LINEAR),
    ITF("ITF", BarcodeFormat.ITF, Barcode.FORMAT_ITF, CodeShape.LINEAR),
    PDF_417("PDF417", BarcodeFormat.PDF_417, Barcode.FORMAT_PDF417, CodeShape.WIDE),
    QR_CODE("QR-Code", BarcodeFormat.QR_CODE, Barcode.FORMAT_QR_CODE, CodeShape.SQUARE),
    AZTEC("Aztec", BarcodeFormat.AZTEC, Barcode.FORMAT_AZTEC, CodeShape.SQUARE),
    DATA_MATRIX("Data Matrix", BarcodeFormat.DATA_MATRIX, Barcode.FORMAT_DATA_MATRIX, CodeShape.SQUARE);

    companion object {
        fun fromName(name: String): CodeFormat = entries.firstOrNull { it.name == name } ?: CODE_128

        fun fromMlKit(format: Int): CodeFormat? = entries.firstOrNull { it.mlKit == format }

        /** Fallback, wenn das gescannte Format unbekannt ist. */
        fun fallbackFor(value: String): CodeFormat =
            if (value.all { it.code in 32..126 }) CODE_128 else QR_CODE

        /** Rät das Format bei manuell eingetippten Nummern. */
        fun guess(number: String): CodeFormat {
            val n = number.trim()
            val digits = n.isNotEmpty() && n.all { it.isDigit() }
            return when {
                digits && n.length == 13 -> EAN_13
                digits && n.length == 8 -> EAN_8
                digits && n.length == 12 -> UPC_A
                else -> fallbackFor(n)
            }
        }
    }
}
