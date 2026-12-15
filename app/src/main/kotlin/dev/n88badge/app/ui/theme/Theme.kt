package dev.n88badge.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Design direction B "stationery, sparing": calm paper surfaces in the Korean Indie palette, with a
 * few stationery details (ticket stub, tab navigation, one taped note). Contrast values are in
 * design/design-decision.html.
 */
@Immutable
data class PaperColors(
    /** Marks the selected or currently playing item. */
    val ring: Color,
    /** Kraft paper of the ticket stub. */
    val kraft: Color,
    /** Faint grid lines on the paper. */
    val grid: Color,
    /** Raised card on the paper. */
    val card: Color,
)

private object Palette {
    val DarkGreen = Color(0xFF33483D)
    val Sage = Color(0xFF789487)
    val Sand = Color(0xFFD6C9B6)
    val OffWhite = Color(0xFFF5F1E8)
    val Plum = Color(0xFF633B54)
    val Brown = Color(0xFF6B6258)

    val NightGreen = Color(0xFF151C18)
    val NightCard = Color(0xFF1E2621)
    val NightLine = Color(0xFF34423A)
    val NightText = Color(0xFFE9E4DA)
    val NightMuted = Color(0xFF8A9A90)
    val SageLight = Color(0xFF9FB8AA)
    val PlumLight = Color(0xFFD9A9C6)
}

private val LightScheme = lightColorScheme(
    primary = Palette.DarkGreen,
    onPrimary = Palette.OffWhite,
    secondary = Palette.Sage,
    onSecondary = Palette.OffWhite,
    tertiary = Palette.Plum,
    onTertiary = Palette.OffWhite,
    background = Palette.OffWhite,
    onBackground = Palette.DarkGreen,
    surface = Palette.OffWhite,
    onSurface = Palette.DarkGreen,
    surfaceVariant = Palette.Sand,
    onSurfaceVariant = Palette.Brown,
    surfaceContainerLowest = Color(0xFFFFFDF8),
    surfaceContainerLow = Color(0xFFFBF8F1),
    surfaceContainer = Color(0xFFFBF8F1),
    surfaceContainerHigh = Color(0xFFF0EBE0),
    surfaceContainerHighest = Color(0xFFEAE3D6),
    outline = Palette.Sand,
    outlineVariant = Palette.Sand,
)

private val DarkScheme = darkColorScheme(
    primary = Palette.SageLight,
    onPrimary = Palette.NightGreen,
    secondary = Palette.SageLight,
    onSecondary = Palette.NightGreen,
    tertiary = Palette.PlumLight,
    onTertiary = Palette.NightGreen,
    background = Palette.NightGreen,
    onBackground = Palette.NightText,
    surface = Palette.NightGreen,
    onSurface = Palette.NightText,
    surfaceVariant = Palette.NightLine,
    onSurfaceVariant = Palette.NightMuted,
    surfaceContainerLowest = Color(0xFF101512),
    surfaceContainerLow = Palette.NightCard,
    surfaceContainer = Palette.NightCard,
    surfaceContainerHigh = Color(0xFF253029),
    surfaceContainerHighest = Color(0xFF2C3830),
    outline = Palette.NightLine,
    outlineVariant = Palette.NightLine,
)

private val LightPaper = PaperColors(ring = Palette.Plum, kraft = Palette.Sand, grid = Palette.DarkGreen.copy(alpha = 0.07f), card = Color(0xFFFBF8F1))
private val DarkPaper = PaperColors(ring = Palette.PlumLight, kraft = Color(0xFFB9AE9C), grid = Palette.NightText.copy(alpha = 0.05f), card = Palette.NightCard)

val LocalPaperColors = staticCompositionLocalOf { LightPaper }

private val PaperShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(16.dp),
)

/** Light and dark follow the system setting; text sizes follow the system font size. */
@Composable
fun N88Theme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalPaperColors provides if (dark) DarkPaper else LightPaper) {
        MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme, shapes = PaperShapes, content = content)
    }
}

object N88 {
    val paper: PaperColors
        @Composable get() = LocalPaperColors.current
}
