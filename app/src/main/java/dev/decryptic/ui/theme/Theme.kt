package dev.decryptic.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val Navy = Color(0xFF1F2A44)
val Amber = Color(0xFFFFC857)
val AmberLight = Color(0xFFFFE9B0)

/** Colours of the puzzle itself: it always looks like paper, in light and dark mode. */
@Immutable
data class GridColors(
    val paper: Color = Color.White,
    val block: Color = Color(0xFF1B1C22),
    val line: Color = Color(0xFF3A3B45),
    val entry: Color = AmberLight,
    val cursor: Color = Amber,
    val letter: Color = Color(0xFF111111),
    val number: Color = Color(0xFF4A4A55),
    val focus: Color = Color(0xFF2F6FED),
)

val LocalGridColors = staticCompositionLocalOf { GridColors() }

/** True on Android TV: bigger focus rings, remote-friendly layouts. */
val LocalIsTv = staticCompositionLocalOf { false }

private val LightColors = lightColorScheme(
    primary = Navy,
    onPrimary = Color.White,
    secondary = Color(0xFFB7791F),
    onSecondary = Color.White,
    secondaryContainer = AmberLight,
    onSecondaryContainer = Navy,
    background = Color(0xFFFBF7F0),
    surface = Color(0xFFFBF7F0),
    surfaceVariant = Color(0xFFF0EADF),
    surfaceContainer = Color(0xFFF4EEE4),
    surfaceContainerHigh = Color(0xFFEEE7DB),
)

private val DarkColors = darkColorScheme(
    primary = Amber,
    onPrimary = Navy,
    secondary = Amber,
    onSecondary = Navy,
    secondaryContainer = Color(0xFF4A3B12),
    onSecondaryContainer = AmberLight,
    background = Color(0xFF121318),
    surface = Color(0xFF121318),
    surfaceVariant = Color(0xFF262833),
    surfaceContainer = Color(0xFF1C1E26),
    surfaceContainerHigh = Color(0xFF262833),
)

@Composable
fun DecrypticTheme(isTv: Boolean, content: @Composable () -> Unit) {
    val dark = isTv || isSystemInDarkTheme()
    CompositionLocalProvider(LocalIsTv provides isTv, LocalGridColors provides GridColors()) {
        MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, typography = Typography(), content = content)
    }
}
