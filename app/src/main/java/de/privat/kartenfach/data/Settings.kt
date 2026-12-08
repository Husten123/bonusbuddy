package de.privat.kartenfach.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Hell"), DARK("Dunkel") }

enum class HomeView(val label: String) { LIST("Liste"), TILES("Kacheln"), STACK("Kartenstapel") }

enum class SortMode(val label: String) {
    SMART("Intelligent"),
    FREQUENT("Häufigkeit"),
    RECENT("Zuletzt verwendet"),
    NAME("Name"),
    MANUAL("Manuell"),
}

enum class SectionKey(val label: String) {
    RECOMMENDED("Empfohlene Karte"),
    NEARBY("In der Nähe"),
    FAVORITES("Favoriten"),
    ALL("Alle Kundenkarten"),
}

data class HomeSection(val key: SectionKey, val visible: Boolean)

data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val view: HomeView = HomeView.LIST,
    val sort: SortMode = SortMode.SMART,
    val sections: List<HomeSection> = SectionKey.entries.map { HomeSection(it, true) },
    val collapsed: Set<SectionKey> = emptySet(),
    /** Kassenfokus: volle Helligkeit + Display bleibt an, wenn ein Code gezeigt wird */
    val checkoutFocus: Boolean = true,
    val locationEnabled: Boolean = false,
    val radiusMeters: Int = 200,
    /** Optionale Online-Filialsuche über OpenStreetMap */
    val osmEnabled: Boolean = false,
    val welcomeDone: Boolean = false,
    /** Erster Tipp auf eine Karte zeigt sofort den Code (statt sie im Kartenstapel erst aufzuklappen) */
    val quickOpen: Boolean = true,
)

/** Einstellungen in SharedPreferences, als StateFlow für die Oberfläche. */
class SettingsStore private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(read())
    val state: StateFlow<Settings> = _state.asStateFlow()

    val current: Settings get() = _state.value

    fun update(transform: (Settings) -> Settings) {
        val next = transform(_state.value)
        write(next)
        _state.value = next
    }

    // OSM-Suche: wann und wo zuletzt gesucht wurde
    var osmLastTime: Long
        get() = prefs.getLong("osmLastTime", 0)
        set(v) = prefs.edit().putLong("osmLastTime", v).apply()
    var osmLastTry: Long
        get() = prefs.getLong("osmLastTry", 0)
        set(v) = prefs.edit().putLong("osmLastTry", v).apply()
    var osmArea: String
        get() = prefs.getString("osmArea", "") ?: ""
        set(v) = prefs.edit().putString("osmArea", v).apply()

    private fun read(): Settings {
        val d = Settings()
        val sections = prefs.getString("sections", null)?.let { raw ->
            val parsed = raw.split(',').mapNotNull { item ->
                val parts = item.split(':')
                val key = SectionKey.entries.firstOrNull { it.name == parts.getOrNull(0) } ?: return@mapNotNull null
                HomeSection(key, parts.getOrNull(1) != "0")
            }
            // neue Bereiche ergänzen, falls es in einer späteren Version mehr gibt
            parsed + SectionKey.entries.filter { k -> parsed.none { it.key == k } }.map { HomeSection(it, true) }
        } ?: d.sections
        return Settings(
            theme = enumOr(prefs.getString("theme", null), d.theme),
            view = enumOr(prefs.getString("view", null), d.view),
            sort = enumOr(prefs.getString("sort", null), d.sort),
            sections = sections,
            collapsed = prefs.getStringSet("collapsed", emptySet())!!
                .mapNotNull { n -> SectionKey.entries.firstOrNull { it.name == n } }.toSet(),
            checkoutFocus = prefs.getBoolean("checkoutFocus", d.checkoutFocus),
            locationEnabled = prefs.getBoolean("locationEnabled", d.locationEnabled),
            radiusMeters = prefs.getInt("radius", d.radiusMeters),
            osmEnabled = prefs.getBoolean("osmEnabled", d.osmEnabled),
            welcomeDone = prefs.getBoolean("welcomeDone", d.welcomeDone),
            quickOpen = prefs.getBoolean("quickOpen", d.quickOpen),
        )
    }

    private fun write(s: Settings) {
        prefs.edit()
            .putString("theme", s.theme.name)
            .putString("view", s.view.name)
            .putString("sort", s.sort.name)
            .putString("sections", s.sections.joinToString(",") { "${it.key.name}:${if (it.visible) 1 else 0}" })
            .putStringSet("collapsed", s.collapsed.map { it.name }.toSet())
            .putBoolean("checkoutFocus", s.checkoutFocus)
            .putBoolean("locationEnabled", s.locationEnabled)
            .putInt("radius", s.radiusMeters)
            .putBoolean("osmEnabled", s.osmEnabled)
            .putBoolean("welcomeDone", s.welcomeDone)
            .putBoolean("quickOpen", s.quickOpen)
            .apply()
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, default: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: default

    companion object {
        @Volatile
        private var instance: SettingsStore? = null

        fun get(context: Context): SettingsStore =
            instance ?: synchronized(this) {
                instance ?: SettingsStore(context).also { instance = it }
            }
    }
}
