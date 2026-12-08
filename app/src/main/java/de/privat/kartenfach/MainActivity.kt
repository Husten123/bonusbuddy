package de.privat.kartenfach

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.privat.kartenfach.data.SettingsStore
import de.privat.kartenfach.ui.KartenfachApp
import de.privat.kartenfach.ui.theme.KartenfachTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) IntentRouter.handle(intent)
        val settingsStore = SettingsStore.get(this)
        setContent {
            val settings by settingsStore.state.collectAsStateWithLifecycle()
            KartenfachTheme(settings.theme) {
                KartenfachApp()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        IntentRouter.handle(intent)
    }
}
