package de.privat.kartenfach.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import de.privat.kartenfach.barcode.BarcodeRenderer
import de.privat.kartenfach.barcode.CodeFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val TYPE_CODE = "CODE"
const val TYPE_APP_LINK = "APP_LINK"

/** Code ändert sich nie (Plastikkarte, Kundennummer). */
const val KIND_STATIC = "STATIC"
/** Code ändert sich (z. B. mit Zeitstempel) – dann wird die Original-App geöffnet. */
const val KIND_DYNAMIC = "DYNAMIC"
/** Code gilt nur bis zu einem Datum (Gutschein, Coupon). */
const val KIND_TEMPORARY = "TEMPORARY"
/** Zeitbasierter Einmalcode (TOTP): wird aus einem eigenen Seed live berechnet und ist immer aktuell. */
const val KIND_TOTP = "TOTP"

/** Vorschlag nach Ort-Typ statt Markenname: an Bahnhöfen. */
const val POI_RAILWAY = "RAILWAY"
/** Vorschlag nach Ort-Typ: an Tankstellen. */
const val POI_FUEL = "FUEL"

/** Eine gespeicherte Kundenkarte – oder eine reine App-Verknüpfung ohne Code. */
@Entity(tableName = "cards")
data class Card(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Name des Geschäfts, z. B. "PAYBACK" */
    val storeName: String,
    /** Optionale Bezeichnung, z. B. "Anna" – für mehrere Karten pro Geschäft */
    val label: String = "",
    /** Die Kundennummer bzw. der Inhalt des Codes (leer bei App-Verknüpfungen) */
    val number: String,
    /** Name eines [CodeFormat]-Eintrags */
    val format: String = CodeFormat.CODE_128.name,
    /** Hintergrundfarbe als ARGB-Wert (wird automatisch aus dem Logo bestimmt) */
    val color: Int,
    /** Paketname der verknüpften Original-App (optional) */
    val packageName: String? = null,
    val favorite: Boolean = false,
    /** Wie oft die Karte geöffnet wurde */
    val useCount: Int = 0,
    val lastUsed: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
    // --- ab Version 2 ---
    /** [TYPE_CODE] oder [TYPE_APP_LINK]; null = Code */
    val type: String? = null,
    /** Pfad zu einem eigenen Logo-Bild */
    val logoPath: String? = null,
    // --- ab Version 3 ---
    /** [KIND_STATIC], [KIND_DYNAMIC] oder [KIND_TEMPORARY]; null = unbekannt/statisch */
    val kind: String? = null,
    /** Ablaufzeitpunkt bei befristeten Codes (Millisekunden) */
    val expiresAt: Long? = null,
    /** Archivierte Karten erscheinen nicht auf der Startseite */
    val archived: Boolean? = null,
    /** Position bei manueller Sortierung */
    val position: Int? = null,
    /** Bildausschnitt des Codes, falls er sich nicht verlustfrei neu erzeugen lässt */
    val imagePath: String? = null,
    // --- ab Version 4 ---
    /** TOTP-Startwert (otpauth-URL oder Base32-Seed). Nur gesetzt, wenn der Seed dir selbst gehört. */
    val totpSecret: String? = null,
    // --- ab Version 5 ---
    /** Ort-Typ für Standortvorschläge: [POI_RAILWAY], [POI_FUEL] oder null (= Zuordnung nach Markenname). */
    val poiType: String? = null,
    // --- ab Version 6 ---
    /** Selbst eingetragene Filialnamen (mit Komma getrennt), nach denen gesucht wird; null = automatisch aus dem Kartennamen. */
    val storeQuery: String? = null,
)

fun Card.codeFormat(): CodeFormat = CodeFormat.fromName(format)

fun Card.isAppLink(): Boolean = type == TYPE_APP_LINK

fun Card.isArchived(): Boolean = archived == true

fun Card.isDynamic(): Boolean = kind == KIND_DYNAMIC

fun Card.isTotp(): Boolean = kind == KIND_TOTP && !totpSecret.isNullOrBlank()

fun poiTypeLabel(poiType: String?): String = when (poiType) {
    POI_RAILWAY -> "An Bahnhöfen"
    POI_FUEL -> "An Tankstellen"
    else -> "Nach Markenname"
}

fun Card.isExpired(now: Long = System.currentTimeMillis()): Boolean =
    kind == KIND_TEMPORARY && expiresAt != null && expiresAt < now

/** Kann der Code als Barcode neu gezeichnet werden? Sonst wird der Bildausschnitt gezeigt. */
fun Card.isRenderable(): Boolean = number.isNotBlank() && BarcodeRenderer.isValid(number, codeFormat())

fun kindLabel(kind: String?): String = when (kind) {
    KIND_STATIC -> "Statisch"
    KIND_DYNAMIC -> "Dynamisch"
    KIND_TEMPORARY -> "Befristet"
    KIND_TOTP -> "Zeitcode (TOTP)"
    else -> "Unbekannt"
}

private val dateFormat = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMANY)

fun formatDate(millis: Long): String = dateFormat.format(Date(millis))

/** Liest "TT.MM.JJJJ HH:mm" (Uhrzeit optional). */
fun parseDate(text: String): Long? {
    val t = text.trim()
    if (t.isEmpty()) return null
    val full = if (Regex("""\d{1,2}\.\d{1,2}\.\d{4}""").matches(t)) "$t 23:59" else t
    return runCatching {
        SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMANY).apply { isLenient = false }.parse(full)?.time
    }.getOrNull()
}

/** Zweite Zeile in der Liste. */
fun Card.subtitle(): String {
    val base = when {
        label.isNotBlank() -> label
        isAppLink() -> "App-Verknüpfung"
        isTotp() -> "Zeitcode · immer aktuell"
        isDynamic() -> "Dynamisch · Original-App"
        else -> codeFormat().displayName
    }
    return when {
        isExpired() -> "$base · abgelaufen"
        kind == KIND_TEMPORARY && expiresAt != null -> "$base · bis ${formatDate(expiresAt)}"
        else -> base
    }
}
