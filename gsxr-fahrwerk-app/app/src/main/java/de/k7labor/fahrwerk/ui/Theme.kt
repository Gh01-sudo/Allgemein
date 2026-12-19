package de.k7labor.fahrwerk.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import de.k7labor.fahrwerk.data.ThemeMode

/** Feste Kurven- und Flächenfarben, in hell und dunkel gut unterscheidbar. */
@Immutable
data class LabColors(
    val front: Color, val rear: Color, val stock: Color, val good: Color, val warn: Color, val bad: Color,
    val grid: Color, val road: Color, val extra: Color,
    /** Kachel in einer Karte (Noten, Kennwerte). */
    val tile: Color,
    /** Verlauf der Setup-Index-Karte. */
    val heroStart: Color, val heroEnd: Color,
    /** Hinweiskarte (Tipp) und Änderungsleiste. */
    val tip: Color,
    val dark: Boolean
)

private val lightLab = LabColors(
    front = Color(0xFF1550B4), rear = Color(0xFFD84315), stock = Color(0xFF8A8A8A),
    good = Color(0xFF1E7D3A), warn = Color(0xFFA15C00), bad = Color(0xFFC62828),
    grid = Color(0x1F000000), road = Color(0xFF6D4C41), extra = Color(0xFF6A1B9A),
    tile = Color(0xFFE6EAF3), heroStart = Color(0xFF0D3C8D), heroEnd = Color(0xFF1D63D6),
    tip = Color(0xFFD9E4FF), dark = false
)
private val darkLab = LabColors(
    front = Color(0xFFA9C7FF), rear = Color(0xFFFF8A65), stock = Color(0xFF9E9E9E),
    good = Color(0xFF7CD992), warn = Color(0xFFFFC266), bad = Color(0xFFFD9898),
    grid = Color(0x26FFFFFF), road = Color(0xFFBCAAA4), extra = Color(0xFFCE93D8),
    tile = Color(0xFF212835), heroStart = Color(0xFF0F2C5F), heroEnd = Color(0xFF17448F),
    tip = Color(0xFF1E2A44), dark = true
)

val LocalLabColors = staticCompositionLocalOf { lightLab }

/** Eigenes Blau (1.7): gleich auf jedem Handy, unabhängig vom Hintergrundbild. */
private val lightScheme = lightColorScheme(
    primary = Color(0xFF1550B4), onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE4F7), onPrimaryContainer = Color(0xFF0A2A66),
    secondary = Color(0xFF4A5B7C), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE4F7), onSecondaryContainer = Color(0xFF14223D),
    tertiary = Color(0xFF1E7D3A),
    background = Color(0xFFF4F6FB), onBackground = Color(0xFF151A23),
    surface = Color(0xFFF4F6FB), onSurface = Color(0xFF151A23),
    surfaceVariant = Color(0xFFE6EAF3), onSurfaceVariant = Color(0xFF444C5C),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFEDF0F7), surfaceContainerHigh = Color(0xFFE6EAF3), surfaceContainerHighest = Color(0xFFDFE4EE),
    outline = Color(0xFF8C94A5), outlineVariant = Color(0xFFC9CFDB),
    error = Color(0xFFC62828)
)
private val darkScheme = darkColorScheme(
    primary = Color(0xFFA9C7FF), onPrimary = Color(0xFF0A2A66),
    primaryContainer = Color(0xFF2A3753), onPrimaryContainer = Color(0xFFDCE4F7),
    secondary = Color(0xFFB9C6E0), onSecondary = Color(0xFF1E2A44),
    secondaryContainer = Color(0xFF2A3753), onSecondaryContainer = Color(0xFFDCE4F7),
    tertiary = Color(0xFF7CD992),
    background = Color(0xFF0D1118), onBackground = Color(0xFFE3E7EF),
    surface = Color(0xFF0D1118), onSurface = Color(0xFFE3E7EF),
    surfaceVariant = Color(0xFF212835), onSurfaceVariant = Color(0xFFB8C0CE),
    surfaceContainerLowest = Color(0xFF151A23), surfaceContainerLow = Color(0xFF151A23),
    surfaceContainer = Color(0xFF1A202A), surfaceContainerHigh = Color(0xFF212835), surfaceContainerHighest = Color(0xFF2A3140),
    outline = Color(0xFF7D8596), outlineVariant = Color(0xFF3A4252),
    error = Color(0xFFFD9898)
)

@Composable
fun K7Theme(mode: ThemeMode = ThemeMode.AUTO, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.AUTO -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    CompositionLocalProvider(LocalLabColors provides if (dark) darkLab else lightLab) {
        MaterialTheme(colorScheme = if (dark) darkScheme else lightScheme, content = content)
    }
}
