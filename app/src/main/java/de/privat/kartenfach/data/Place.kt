package de.privat.kartenfach.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Filialstandort einer Karte – selbst eingetragen oder per OpenStreetMap gefunden. */
@Entity(tableName = "places")
data class Place(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val cardId: Long,
    val label: String,
    val lat: Double,
    val lon: Double,
    /** true = von früheren Versionen online gefunden (wird nicht mehr benutzt) */
    val automatic: Boolean = false,
)

/** Entfernung in Metern (Haversine). */
fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6_371_000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2).pow(2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
    return 2 * r * asin(sqrt(a))
}

fun formatDistance(meters: Double): String =
    if (meters < 20) "direkt hier" else if (meters < 1000) "${(meters / 10).toInt() * 10} m" else String.format(java.util.Locale.GERMANY, "%.1f km", meters / 1000)
