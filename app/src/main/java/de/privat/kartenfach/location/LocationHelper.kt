package de.privat.kartenfach.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Standort wie in HuCard 1.0.5: aktiv einen frischen Standort anfordern –
 * bevorzugt über den Netzwerk-Standortdienst (schnell, auch drinnen), sonst GPS.
 * Funktioniert dank LocationManagerCompat auch unter Android 10 und älter.
 */
object LocationHelper {

    sealed class Result {
        data class Ok(val location: Location) : Result()
        data class Failed(val message: String) : Result()
    }

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun hasFine(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Letzter erfolgreich ermittelter Standort (wird 90 Sekunden wiederverwendet). */
    @Volatile
    private var cached: Location? = null

    @SuppressLint("MissingPermission")
    suspend fun request(context: Context, timeoutMs: Long = 15_000): Result {
        if (!hasPermission(context)) return Result.Failed("Erlaube den Standort in Android für Vorschläge.")
        cached?.let { if (System.currentTimeMillis() - it.time < 90_000) return Result.Ok(it) }

        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return Result.Failed("Standort momentan nicht verfügbar.")
        val provider = when {
            runCatching { manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false) ->
                LocationManager.NETWORK_PROVIDER
            hasFine(context) && runCatching { manager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) ->
                LocationManager.GPS_PROVIDER
            else -> null
        } ?: return Result.Failed("Aktiviere den Standort in Android für Vorschläge.")

        val location = try {
            withTimeoutOrNull(timeoutMs) {
                suspendCancellableCoroutine<Location?> { cont ->
                    val signal = CancellationSignal()
                    cont.invokeOnCancellation { signal.cancel() }
                    LocationManagerCompat.getCurrentLocation(
                        manager, provider, signal, ContextCompat.getMainExecutor(context),
                    ) { loc -> if (cont.isActive) cont.resume(loc) }
                }
            }
        } catch (e: SecurityException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }

        return if (location != null) {
            cached = location
            Result.Ok(location)
        } else {
            Result.Failed("Standort momentan nicht verfügbar.")
        }
    }

    /** Kurzform für Stellen, die nur den Standort brauchen (z. B. Filiale eintragen). */
    suspend fun current(context: Context, maxAgeMs: Long = 90_000): Location? {
        cached?.let { if (System.currentTimeMillis() - it.time < maxAgeMs) return it }
        return (request(context) as? Result.Ok)?.location
    }
}
