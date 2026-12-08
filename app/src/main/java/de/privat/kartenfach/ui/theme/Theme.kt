package de.privat.kartenfach.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import de.privat.kartenfach.data.ThemeMode

/**
 * BonusBuddy-Farben nach dem App-Symbol: tiefes Lila mit Gelb/Amber als Akzent.
 * Die Namen Navy/Mint/DeepGreen bleiben als stabile Bezeichner erhalten, zeigen aber
 * jetzt auf die neue Palette, damit die übrige App unverändert weiterläuft.
 */
val Navy = Color(0xFF17112B)        // dunkler Hintergrund (Lila-Schwarz)
val NavyLight = Color(0xFF241A3D)   // Flächen / Karten-Panels
val NavyLighter = Color(0xFF30234F) // leicht hellere Flächen
val Mint = Color(0xFFFBB724)        // Akzent: Amber/Gelb (wie der Stern)
val DeepGreen = Color(0xFF6D28D9)   // Aktionsknopf: kräftiges Lila
val Grape = Color(0xFF7A33DE)       // Kartenlila
val Lavender = Color(0xFFCDB7FF)    // helle Lila-Schrift auf Dunkel

private val DarkColors = darkColorScheme(
    primary = Mint,                 // Amber – FAB, Textknöpfe, Hervorhebungen
    onPrimary = Color(0xFF3A2600),
    primaryContainer = Grape,
    onPrimaryContainer = Color.White,
    secondary = Lavender,
    onSecondary = Color(0xFF2A1A4D),
    secondaryContainer = NavyLighter,
    onSecondaryContainer = Color.White,
    tertiary = Grape,
    onTertiary = Color.White,
    background = Navy,
    onBackground = Color(0xFFEDE7F6),
    surface = Navy,
    onSurface = Color(0xFFEDE7F6),
    surfaceVariant = NavyLight,
    onSurfaceVariant = Color(0xFFC3B6D9),
    surfaceContainerLowest = Navy,
    surfaceContainerLow = NavyLight,
    surfaceContainer = NavyLight,
    surfaceContainerHigh = NavyLighter,
    surfaceContainerHighest = Color(0xFF3A2B5E),
    outline = Color(0xFF6A5A86),
    outlineVariant = Color(0xFF3E2F5C),
)

private val LightColors = lightColorScheme(
    primary = DeepGreen,            // kräftiges Lila – FAB, Textknöpfe
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEADDFF),
    onPrimaryContainer = Color(0xFF2A0E66),
    secondary = Color(0xFF7A4E00),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE8B0),
    onSecondaryContainer = Color(0xFF2A1A00),
    tertiary = Grape,
    onTertiary = Color.White,
    background = Color(0xFFF6F1FC),
    onBackground = Color(0xFF1C1430),
    surface = Color(0xFFF6F1FC),
    onSurface = Color(0xFF1C1430),
    surfaceVariant = Color.White,
    onSurfaceVariant = Color(0xFF5A4E70),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFEEE7F8),
    surfaceContainerHighest = Color(0xFFE7DEF4),
    outline = Color(0xFFB7A9CE),
    outlineVariant = Color(0xFFDDD3EC),
)

@Composable
fun KartenfachTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
}
