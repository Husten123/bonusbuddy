package de.privat.kartenfach.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/** Darf BonusBuddy den Standort sehen – und wie genau? */
enum class Freigabe { KEINE, UNGEFAEHR, GENAU }

/**
 * Standort: zuerst über den Google-Ortungsdienst (GPS + WLAN + Mobilfunk zusammen, wie Google Maps),
 * ohne Google-Dienste über Android selbst (GPS und Netzwerk gleichzeitig).
 */
@SuppressLint("MissingPermission") // wird überall vorher mit freigabe() geprüft
object Ortung {

    /** So lange gilt ein vorhandener Standort beim Öffnen der App noch als aktuell. */
    const val FRISCH_MS = 90_000L

    /** Letzter brauchbarer Standort. */
    @Volatile
    var letzter: Location? = null
        private set

    fun freigabe(context: Context): Freigabe = when {
        erlaubt(context, Manifest.permission.ACCESS_FINE_LOCATION) -> Freigabe.GENAU
        erlaubt(context, Manifest.permission.ACCESS_COARSE_LOCATION) -> Freigabe.UNGEFAEHR
        else -> Freigabe.KEINE
    }

    private fun erlaubt(context: Context, recht: String) =
        ContextCompat.checkSelfPermission(context, recht) == PackageManager.PERMISSION_GRANTED

    /** Ist der Standort in den Schnelleinstellungen des Handys an? */
    fun eingeschaltet(context: Context): Boolean =
        (context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager)
            ?.let { LocationManagerCompat.isLocationEnabled(it) } ?: false

    private fun googleDa(context: Context): Boolean = runCatching {
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
    }.getOrDefault(false)

    fun alterMs(l: Location): Long = (SystemClock.elapsedRealtimeNanos() - l.elapsedRealtimeNanos) / 1_000_000

    /** Laufende Standorte, solange die App offen ist: erst schnell und grob, dann immer genauer. */
    fun laufend(context: Context): Flow<Location> {
        val quelle = if (googleDa(context)) ueberGoogle(context).catch { emitAll(ueberAndroid(context)) } else ueberAndroid(context)
        return quelle.onEach { merke(it) }
    }

    /** Misst den Standort wirklich neu (Nach-unten-ziehen). null = innerhalb der Zeit nichts bekommen. */
    suspend fun neu(context: Context, zeitMs: Long = 12_000): Location? {
        if (freigabe(context) == Freigabe.KEINE) return null
        val google = if (!googleDa(context)) null else try {
            withTimeoutOrNull(zeitMs + 1_000) {
                LocationServices.getFusedLocationProviderClient(context).getCurrentLocation(
                    CurrentLocationRequest.Builder()
                        .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
                        .setMaxUpdateAgeMillis(0)
                        .setDurationMillis(zeitMs)
                        .build(),
                    null,
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        val ort = google ?: withTimeoutOrNull(zeitMs) { ueberAndroid(context).firstOrNull { alterMs(it) < 10_000 } }
        return ort?.also { merke(it) }
    }

    /** Für „Aktuellen Standort übernehmen“ im Editor. */
    suspend fun aktuell(context: Context, maxAlterMs: Long): Location? =
        letzter?.takeIf { alterMs(it) < maxAlterMs && it.accuracy < 50 } ?: neu(context) ?: letzter?.takeIf { alterMs(it) < maxAlterMs }

    private fun merke(l: Location) {
        letzter = l
    }

    private fun ueberGoogle(context: Context): Flow<Location> = callbackFlow {
        val dienst = LocationServices.getFusedLocationProviderClient(context)
        val anfrage = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 8_000)
            .setMinUpdateIntervalMillis(2_000)
            .setMaxUpdateAgeMillis(FRISCH_MS) // ein höchstens 90 s alter Standort zählt sofort, dann wird neu gemessen
            .setWaitForAccurateLocation(false)
            .build()
        val empfang = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { trySend(it) }
            }
        }
        dienst.requestLocationUpdates(anfrage, empfang, Looper.getMainLooper()).addOnFailureListener { close(it) }
        awaitClose { dienst.removeLocationUpdates(empfang) }
    }

    private fun ueberAndroid(context: Context): Flow<Location> = callbackFlow {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val empfang = object : LocationListener {
            override fun onLocationChanged(location: Location) { trySend(location) }
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
            @Deprecated("Nur für Android 9 und älter")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }
        val quellen = buildList {
            if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            if (freigabe(context) == Freigabe.GENAU) add(LocationManager.GPS_PROVIDER)
        }
        for (q in quellen) runCatching {
            if (manager.isProviderEnabled(q)) manager.requestLocationUpdates(q, 5_000L, 0f, empfang, Looper.getMainLooper())
        }
        awaitClose { manager.removeUpdates(empfang) }
    }

    /**
     * Soll ein neuer Messwert den alten ersetzen? Verhindert, dass eine grobe WLAN-Ortung
     * einen genauen GPS-Punkt überschreibt, den man gerade erst bekommen hat.
     */
    fun besser(neu: Location, alt: Location?): Boolean = besser(
        neuGenau = neu.accuracy, neuNanos = neu.elapsedRealtimeNanos,
        altGenau = alt?.accuracy, altNanos = alt?.elapsedRealtimeNanos ?: 0,
    )

    fun besser(neuGenau: Float, neuNanos: Long, altGenau: Float?, altNanos: Long): Boolean {
        if (altGenau == null) return true
        val juengerMs = (neuNanos - altNanos) / 1_000_000
        if (juengerMs < 0) return false
        return neuGenau <= altGenau * 1.5f + 10f || juengerMs > 25_000
    }
}
