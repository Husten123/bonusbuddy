package de.privat.kartenfach.ui

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import de.privat.kartenfach.data.CardViewModel
import de.privat.kartenfach.data.StandortAktion
import de.privat.kartenfach.location.Freigabe
import de.privat.kartenfach.location.Ortung

private val RECHTE = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

/** Löst ein Standort-Problem mit einem Tipp: Berechtigung anfragen oder die richtige Einstellungsseite öffnen. */
@Composable
fun rememberStandortHilfe(vm: CardViewModel): (StandortAktion) -> Unit {
    val context = LocalContext.current
    val anfrage = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val frei = Ortung.freigabe(context)
        if (frei != Freigabe.KEINE) vm.settingsStore.update { it.copy(locationEnabled = true) }
        vm.ortungNeuPruefen()
        if (frei == Freigabe.KEINE && !darfNochFragen(context)) {
            // Android fragt nach zweimal „Nein“ nicht mehr – dann geht es nur über die App-Einstellungen
            Toast.makeText(context, "Tippe auf „Berechtigungen“ → „Standort“ → „Zugriff nur während der Nutzung“.", Toast.LENGTH_LONG).show()
            oeffneAppEinstellungen(context)
        }
    }
    return { aktion ->
        when (aktion) {
            StandortAktion.VORSCHLAEGE_EIN ->
                if (Ortung.freigabe(context) == Freigabe.KEINE) anfrage.launch(RECHTE)
                else {
                    vm.settingsStore.update { it.copy(locationEnabled = true) }
                    vm.ortungNeuPruefen()
                }
            StandortAktion.ERLAUBEN -> anfrage.launch(RECHTE)
            StandortAktion.GENAU_ERLAUBEN -> {
                Toast.makeText(context, "Tippe auf „Berechtigungen“ → „Standort“ und schalte „Genauen Standort verwenden“ ein.", Toast.LENGTH_LONG).show()
                oeffneAppEinstellungen(context)
            }
            StandortAktion.HANDY_STANDORT_EIN ->
                runCatching { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
        }
    }
}

private fun darfNochFragen(context: Context): Boolean {
    var c: Context? = context
    while (c is ContextWrapper && c !is ComponentActivity) c = c.baseContext
    val activity = c as? ComponentActivity ?: return true
    return ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACCESS_COARSE_LOCATION)
}

private fun oeffneAppEinstellungen(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
    }
}
