package cz.mares.dama

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class DamaBoardPalette(
    val lightSquare: Color,
    val darkSquare: Color,
    val boardBorder: Color,
    val coordOnLight: Color,
    val coordOnDark: Color,
    val lastMoveTint: Color,
    val selectedSquareTint: Color,
    val mandatoryRing: Color,
    val legalMoveDot: Color,
    val goldAccent: Color
)

private val LightBoardPalette = DamaBoardPalette(
    lightSquare = Color(0xFFF3DFC1),
    darkSquare = Color(0xFF7B4B28),
    boardBorder = Color(0xFF4A2B13),
    coordOnLight = Color(0xFF6B4121),
    coordOnDark = Color(0xFFF3DFC1),
    lastMoveTint = Color(0x55F4C430),
    selectedSquareTint = Color(0x6634C759),
    mandatoryRing = Color(0xFFFFC107),
    legalMoveDot = Color(0xFF22C55E),
    goldAccent = Color(0xFFB7791F)
)

private val DarkBoardPalette = DamaBoardPalette(
    lightSquare = Color(0xFFD8BE98),
    darkSquare = Color(0xFF5A371E),
    boardBorder = Color(0xFF2B190C),
    coordOnLight = Color(0xFF4A2C16),
    coordOnDark = Color(0xFFE6CFAF),
    lastMoveTint = Color(0x59F59E0B),
    selectedSquareTint = Color(0x6622C55E),
    mandatoryRing = Color(0xFFFFD54F),
    legalMoveDot = Color(0xFF34D399),
    goldAccent = Color(0xFFEAB308)
)

val LocalDamaPalette = staticCompositionLocalOf { LightBoardPalette }

private val LightColors = lightColorScheme(
    primary = Color(0xFF8C5319),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFCE8CC),
    onPrimaryContainer = Color(0xFF2E1700),
    secondary = Color(0xFF6B5B4B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF2E2D0),
    onSecondaryContainer = Color(0xFF251A0E),
    tertiary = Color(0xFF1E7E48),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFAF6F0),
    onBackground = Color(0xFF1F1A16),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1F1A16),
    surfaceVariant = Color(0xFFF1E7DA),
    onSurfaceVariant = Color(0xFF51443A),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFF2BE6F),
    onPrimary = Color(0xFF472A00),
    primaryContainer = Color(0xFF653E05),
    onPrimaryContainer = Color(0xFFFFDDB2),
    secondary = Color(0xFFD9C3AC),
    onSecondary = Color(0xFF3B2E20),
    secondaryContainer = Color(0xFF534435),
    onSecondaryContainer = Color(0xFFF6DFC7),
    tertiary = Color(0xFF5CE096),
    onTertiary = Color(0xFF00391D),
    background = Color(0xFF14110E),
    onBackground = Color(0xFFEDE0D4),
    surface = Color(0xFF1E1915),
    onSurface = Color(0xFFEDE0D4),
    surfaceVariant = Color(0xFF2C241E),
    onSurfaceVariant = Color(0xFFD4C3B4),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
)

@Composable
fun DamaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkColors else LightColors
    val boardPalette = if (darkTheme) DarkBoardPalette else LightBoardPalette

    CompositionLocalProvider(LocalDamaPalette provides boardPalette) {
        MaterialTheme(
            colorScheme = colors,
            content = content
        )
    }
}
