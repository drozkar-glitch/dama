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
    val lightSquareTop: Color,
    val lightSquareBottom: Color,
    val darkSquareTop: Color,
    val darkSquareBottom: Color,
    val boardBorderOuter: Color,
    val boardGoldTrim: Color,
    val coordOnLight: Color,
    val coordOnDark: Color,
    val lastMoveTint: Color,
    val selectedSquareTint: Color,
    val mandatoryRing: Color,
    val legalMoveDot: Color,
    val goldAccent: Color
)

private val LightBoardPalette = DamaBoardPalette(
    lightSquareTop = Color(0xFFF6E3C5),
    lightSquareBottom = Color(0xFFE9CFA6),
    darkSquareTop = Color(0xFF87532E),
    darkSquareBottom = Color(0xFF6E4020),
    boardBorderOuter = Color(0xFF3B2210),
    boardGoldTrim = Color(0xFFD4A84F),
    coordOnLight = Color(0xFF6E411F),
    coordOnDark = Color(0xFFF5E1C0),
    lastMoveTint = Color(0x5CF5B82E),
    selectedSquareTint = Color(0x6622C55E),
    mandatoryRing = Color(0xFFFFB300),
    legalMoveDot = Color(0xFF16A34A),
    goldAccent = Color(0xFFB47814)
)

private val DarkBoardPalette = DamaBoardPalette(
    lightSquareTop = Color(0xFFE7CFA8),
    lightSquareBottom = Color(0xFFD6B98C),
    darkSquareTop = Color(0xFF6E4223),
    darkSquareBottom = Color(0xFF563118),
    boardBorderOuter = Color(0xFF24150B),
    boardGoldTrim = Color(0xFFC99A3B),
    coordOnLight = Color(0xFF523018),
    coordOnDark = Color(0xFFEAD4B2),
    lastMoveTint = Color(0x63F59E0B),
    selectedSquareTint = Color(0x6B22C55E),
    mandatoryRing = Color(0xFFFFCA28),
    legalMoveDot = Color(0xFF34D399),
    goldAccent = Color(0xFFF0B952)
)

val LocalDamaPalette = staticCompositionLocalOf { DarkBoardPalette }

private val LightColors = lightColorScheme(
    primary = Color(0xFF965D14),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFBE6C2),
    onPrimaryContainer = Color(0xFF2E1900),
    secondary = Color(0xFF535F70),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCE3EE),
    onSecondaryContainer = Color(0xFF141D28),
    tertiary = Color(0xFF18794E),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF5F3EE),
    onBackground = Color(0xFF181A1F),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF181A1F),
    surfaceVariant = Color(0xFFEAE5DB),
    onSurfaceVariant = Color(0xFF4F4A42),
    outline = Color(0xFFCEC6B8),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFF0B952),
    onPrimary = Color(0xFF291900),
    primaryContainer = Color(0xFF3D2E12),
    onPrimaryContainer = Color(0xFFFFE3AE),
    secondary = Color(0xFFB9C4D6),
    onSecondary = Color(0xFF222C3A),
    secondaryContainer = Color(0xFF27303F),
    onSecondaryContainer = Color(0xFFDCE4F2),
    tertiary = Color(0xFF4ADE80),
    onTertiary = Color(0xFF00391C),
    background = Color(0xFF0E1116),
    onBackground = Color(0xFFECEEF2),
    surface = Color(0xFF161B23),
    onSurface = Color(0xFFECEEF2),
    surfaceVariant = Color(0xFF1F2632),
    onSurfaceVariant = Color(0xFFA9B2C1),
    outline = Color(0xFF333D4E),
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
