package de.privat.kartenfach.backup

import android.content.Context
import android.net.Uri
import de.privat.kartenfach.barcode.CodeFormat
import de.privat.kartenfach.data.AppDatabase
import de.privat.kartenfach.data.Card
import de.privat.kartenfach.data.KIND_TEMPORARY
import de.privat.kartenfach.data.Providers
import de.privat.kartenfach.widget.CardsWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

/**
 * Karten aus anderen Kundenkarten-Apps übernehmen.
 *
 * Unterstützt:
 *  • Catima-Export (catima.zip oder catima.csv, ohne Passwort)
 *  • eigene Listen als CSV/Text: „Geschäft;Nummer[;Format]“ (Trenner ; , Tab oder |), mit oder ohne Kopfzeile
 *
 * Stocard und die meisten Händler-Apps bieten keine Exportdatei – dort bleibt Scannen der schnellste Weg.
 */
object CardImport {

    data class Result(val added: Int, val skipped: Int, val message: String)

    private data class Row(
        val name: String,
        val number: String,
        val format: CodeFormat?,
        val label: String = "",
        val color: Int? = null,
        val favorite: Boolean = false,
        val archived: Boolean = false,
        val expiresAt: Long? = null,
    )

    suspend fun import(context: Context, uri: Uri): Result = withContext(Dispatchers.IO) {
        val bytes = try {
            context.contentResolver.openInputStream(uri)?.use { readLimited(it.readBytes()) }
        } catch (e: Exception) {
            null
        } ?: return@withContext Result(0, 0, "Die Datei konnte nicht gelesen werden.")

        val text = try {
            if (bytes.size > 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
                csvFromZip(bytes) ?: return@withContext Result(0, 0, "In der ZIP-Datei wurde keine Kartenliste (.csv) gefunden.")
            } else {
                String(bytes, Charsets.UTF_8).removePrefix("﻿")
            }
        } catch (e: java.util.zip.ZipException) {
            return@withContext Result(0, 0, "Die ZIP-Datei ist passwortgeschützt oder beschädigt. Bitte in der anderen App ohne Passwort exportieren.")
        } catch (e: Exception) {
            return@withContext Result(0, 0, "Die Datei konnte nicht gelesen werden.")
        }

        val rows = parseCatima(text) ?: parseList(text)
        if (rows.isEmpty()) {
            return@withContext Result(0, 0, "Keine Karten erkannt. Erwartet: Catima-Export oder eine Liste „Geschäft;Nummer“.")
        }
        save(context, rows, source = if (looksLikeCatima(text)) "Catima" else "Liste")
    }

    private fun readLimited(b: ByteArray): ByteArray {
        require(b.size <= 30 * 1024 * 1024) { "zu groß" }
        return b
    }

    private fun csvFromZip(bytes: ByteArray): String? {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                if (!e.isDirectory && e.name.lowercase().endsWith(".csv")) {
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = zip.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        if (out.size() > 20 * 1024 * 1024) break
                    }
                    return String(out.toByteArray(), Charsets.UTF_8).removePrefix("﻿")
                }
            }
        }
        return null
    }

    // ---------- Catima ----------

    private fun looksLikeCatima(text: String) = text.contains("cardid") && text.contains("store")

    /** Catima-CSV: mehrere Tabellen, durch Leerzeilen getrennt; die Kartentabelle hat die Spalten store/cardid. */
    private fun parseCatima(text: String): List<Row>? {
        if (!looksLikeCatima(text)) return null
        val records = parseCsv(text, ',')
        val headerIndex = records.indexOfFirst { r -> r.map { it.trim().lowercase() }.let { "store" in it && "cardid" in it } }
        if (headerIndex < 0) return null
        val header = records[headerIndex].map { it.trim().lowercase() }
        fun col(r: List<String>, name: String): String = header.indexOf(name).let { if (it in r.indices) r[it] else "" }
        val rows = mutableListOf<Row>()
        for (r in records.drop(headerIndex + 1)) {
            if (r.size <= 1 && r.firstOrNull().isNullOrBlank()) break // Leerzeile = Ende der Kartentabelle
            if (r.size < header.size / 2) break
            val store = col(r, "store").trim()
            val cardId = col(r, "cardid").trim()
            val barcodeId = col(r, "barcodeid").trim()
            val number = barcodeId.ifEmpty { cardId }
            if (store.isEmpty() || number.isEmpty()) continue
            val type = col(r, "barcodetype").trim().uppercase()
            val format = CodeFormat.entries.firstOrNull { it.name == type || it.zxing.name == type }
            val note = col(r, "note").lineSequence().firstOrNull()?.trim().orEmpty().take(40)
            rows += Row(
                name = store,
                number = number,
                format = format,
                label = note,
                color = col(r, "headercolor").trim().toIntOrNull(),
                favorite = col(r, "starstatus").trim() == "1",
                archived = col(r, "archive").trim() == "1",
                expiresAt = col(r, "expiry").trim().toLongOrNull(),
            )
        }
        return rows
    }

    // ---------- eigene Liste ----------

    private val NAME_HEADERS = setOf("name", "geschäft", "geschaeft", "store", "händler", "haendler", "karte", "anbieter", "shop", "marke")
    private val NUMBER_HEADERS = setOf("nummer", "number", "code", "kartennummer", "kundennummer", "barcode", "cardid", "nr")
    private val FORMAT_HEADERS = setOf("format", "typ", "type", "barcodetype", "codeformat")
    private val LABEL_HEADERS = setOf("bezeichnung", "label", "notiz", "note", "person", "inhaber")

    private fun parseList(text: String): List<Row> {
        val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() } ?: return emptyList()
        val delimiter = listOf(';', '\t', '|', ',').maxByOrNull { d -> firstLine.count { it == d } }
            ?.takeIf { d -> firstLine.count { it == d } > 0 } ?: ':'
        val records = parseCsv(text, delimiter).filter { r -> r.any { it.isNotBlank() } }
        if (records.isEmpty()) return emptyList()

        val head = records.first().map { it.trim().lowercase() }
        val hasHeader = head.any { it in NAME_HEADERS } && head.any { it in NUMBER_HEADERS }
        val iName = if (hasHeader) head.indexOfFirst { it in NAME_HEADERS } else 0
        val iNum = if (hasHeader) head.indexOfFirst { it in NUMBER_HEADERS } else 1
        val iFmt = if (hasHeader) head.indexOfFirst { it in FORMAT_HEADERS } else 2
        val iLabel = if (hasHeader) head.indexOfFirst { it in LABEL_HEADERS } else 3

        return records.drop(if (hasHeader) 1 else 0).mapNotNull { r ->
            val name = r.getOrNull(iName)?.trim().orEmpty()
            val number = r.getOrNull(iNum)?.trim().orEmpty().replace(" ", "")
            if (name.isEmpty() || number.isEmpty()) return@mapNotNull null
            val fmtText = r.getOrNull(iFmt)?.trim().orEmpty()
            val format = CodeFormat.entries.firstOrNull {
                it.name.equals(fmtText.replace('-', '_').replace(' ', '_'), true) || it.displayName.equals(fmtText, true)
            }
            Row(name = name, number = number, format = format, label = r.getOrNull(iLabel)?.trim().orEmpty().take(40))
        }
    }

    // ---------- Speichern ----------

    private suspend fun save(context: Context, rows: List<Row>, source: String): Result {
        val dao = AppDatabase.get(context).cardDao()
        val existing = dao.getAll()
        var maxPos = existing.maxOfOrNull { it.position ?: 0 } ?: 0
        var added = 0
        var skipped = 0
        val seen = existing.map { it.storeName.lowercase() + "|" + it.number }.toMutableSet()
        for (row in rows) {
            val key = row.name.lowercase() + "|" + row.number
            if (!seen.add(key)) { skipped++; continue }
            val provider = Providers.forCard(row.name, null)
            val now = System.currentTimeMillis()
            dao.insert(
                Card(
                    storeName = provider?.takeIf { it.name.equals(row.name, true) }?.name ?: row.name,
                    label = row.label,
                    number = row.number,
                    format = (row.format ?: CodeFormat.guess(row.number)).name,
                    color = row.color ?: provider?.color ?: Providers.palette.first(),
                    favorite = row.favorite,
                    archived = row.archived.takeIf { it },
                    kind = if (row.expiresAt != null) KIND_TEMPORARY else null,
                    expiresAt = row.expiresAt,
                    createdAt = now,
                    position = ++maxPos,
                )
            )
            added++
        }
        CardsWidget.refresh(context)
        val msg = when {
            added == 0 && skipped > 0 -> "Alle $skipped Karten sind schon vorhanden."
            skipped > 0 -> "$added Karten aus $source übernommen, $skipped waren schon da."
            else -> "$added Karten aus $source übernommen."
        }
        return Result(added, skipped, msg)
    }

    // ---------- CSV ----------

    /** CSV nach RFC 4180: Felder in Anführungszeichen dürfen Trenner und Zeilenumbrüche enthalten. */
    private fun parseCsv(text: String, delimiter: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (quoted) {
                if (ch == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') { field.append('"'); i++ } else quoted = false
                } else field.append(ch)
            } else when (ch) {
                '"' -> quoted = true
                delimiter -> { row.add(field.toString()); field.setLength(0) }
                '\r' -> {}
                '\n' -> { row.add(field.toString()); field.setLength(0); rows.add(row); row = mutableListOf() }
                else -> field.append(ch)
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) { row.add(field.toString()); rows.add(row) }
        return rows
    }
}
