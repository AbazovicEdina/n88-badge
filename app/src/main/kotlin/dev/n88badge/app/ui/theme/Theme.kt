package dev.n88badge.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.n88badge.app.R
import dev.n88badge.app.data.Accent
import dev.n88badge.app.data.Ink
import dev.n88badge.app.data.isOwnColor

/**
 * Calm paper surfaces in the Korean Indie palette, with a few stationery details: ticket stubs, one
 * taped note. Roles that Material has no name for are here; sizes, colours and their contrast are in
 * docs/design-system.md.
 */
@Immutable
data class PaperColors(
    val dark: Boolean,
    /** Plum: something changes or goes ("Geändert", "wird gelöscht"), outlined buttons, adding a folder. */
    val ring: Color,
    /** Kraft paper of the ticket stub. */
    val kraft: Color,
    /** Faint grid lines on the paper. */
    val grid: Color,
    /** Raised card on the paper. */
    val card: Color,
    /** Text on kraft paper. */
    val onKraft: Color,
    /** Paper of the taped note and the storage block. */
    val note: Color,
    /** Sunk into the paper: tracks of switches, buttons that are off, pictures that are still loading. */
    val track: Color,
    /** The empty part of the storage bar; stands out from [note], because an empty bar also says something. */
    val groove: Color,
    /** Filled buttons, chosen chips and check marks; follows the accent. */
    val action: Color,
    /** Text and icons on [action]. */
    val onAction: Color,
    /** Outline of filled areas, where the accent alone is too close to the paper. */
    val actionEdge: Color = Color.Transparent,
    /** Darkens the screen behind a menu. */
    val veil: Color,
)

private object Palette {
    val DarkGreen = Color(0xFF33483D)
    val Sage = Color(0xFF789487)
    val Sand = Color(0xFFD6C9B6)
    val OffWhite = Color(0xFFF5F1E8)
    /** A lighter sheet on the off-white page: cards, notes, dialogs. */
    val Sheet = Color(0xFFFBF8F1)
    val Plum = Color(0xFF633B54)
    val Brown = Color(0xFF6B6258)

    val NightGreen = Color(0xFF151C18)
    val NightCard = Color(0xFF1E2621)
    val NightLine = Color(0xFF34423A)
    val NightText = Color(0xFFE9E4DA)
    val NightMuted = Color(0xFF9AA89F)
    val GreenLight = Color(0xFF82A893)
    val SageLight = Color(0xFFB9CEC2)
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
    surfaceContainerLowest = Palette.OffWhite,
    surfaceContainerLow = Palette.Sheet,
    surfaceContainer = Palette.Sheet,
    surfaceContainerHigh = Palette.Sheet, // dialogs
    surfaceContainerHighest = Color(0xFFEAE3D6),
    // edges that carry meaning (fields, switches) need contrast; the sand lines are only decoration
    outline = Palette.Brown,
    outlineVariant = Palette.Sand,
    // containers and inverse colours from the palette, so no Material lilac shows up (sliders, messages)
    primaryContainer = Color(0xFFDCE5DF),
    onPrimaryContainer = Palette.DarkGreen,
    secondaryContainer = Palette.Sand,
    onSecondaryContainer = Palette.DarkGreen,
    tertiaryContainer = Color(0xFFEBDDE5),
    onTertiaryContainer = Palette.Plum,
    inverseSurface = Palette.DarkGreen,
    inverseOnSurface = Palette.OffWhite,
    inversePrimary = Palette.Sand,
)

private val DarkScheme = darkColorScheme(
    primary = Palette.GreenLight,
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
    surfaceContainerHigh = Palette.NightCard,
    surfaceContainerHighest = Color(0xFF2E3832),
    outline = Palette.NightMuted,
    outlineVariant = Palette.NightLine,
    primaryContainer = Color(0xFF2C3D33),
    onPrimaryContainer = Palette.NightText,
    secondaryContainer = Palette.NightLine,
    onSecondaryContainer = Palette.NightText,
    tertiaryContainer = Color(0xFF4A3442),
    onTertiaryContainer = Palette.NightText,
    inverseSurface = Palette.NightText,
    inverseOnSurface = Palette.NightGreen,
    inversePrimary = Palette.Plum,
)

private val LightPaper = PaperColors(
    dark = false, ring = Palette.Plum, kraft = Palette.Sand, grid = Palette.DarkGreen.copy(alpha = 0.06f),
    card = Palette.Sheet, onKraft = Palette.DarkGreen, note = Palette.Sheet, track = Color(0xFFEAE3D6), groove = Palette.Sand,
    action = Palette.DarkGreen, onAction = Palette.OffWhite, veil = Palette.NightGreen.copy(alpha = 0.18f),
)
private val DarkPaper = PaperColors(
    dark = true, ring = Palette.PlumLight, kraft = Color(0xFF484B43), grid = Palette.NightText.copy(alpha = 0.05f),
    card = Palette.NightCard, onKraft = Palette.NightText, note = Color(0xFF2E3832), track = Color(0xFF3B4640), groove = Color(0xFF5A6B61),
    action = Palette.GreenLight, onAction = Palette.NightGreen, veil = Color.Black.copy(alpha = 0.45f),
)

val LocalPaperColors = staticCompositionLocalOf { LightPaper }

private val PaperShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Buttons, notes and the storage block. */
val ButtonShape = RoundedCornerShape(18.dp)

// ---------------------------------------------------------------- type

/** Fraunces (soft serif) for titles, DM Sans for text, Caveat for the one handwritten note. All SIL OFL 1.1. */
@OptIn(ExperimentalTextApi::class)
private fun fraunces(weight: Int, opticalSize: Float) = Font(
    R.font.fraunces, FontWeight(weight),
    variationSettings = FontVariation.Settings(
        FontVariation.weight(weight),
        FontVariation.Setting("opsz", opticalSize),
        FontVariation.Setting("SOFT", 60f),
        FontVariation.Setting("WONK", 0f),
    ),
)

@OptIn(ExperimentalTextApi::class)
private fun dmSans(weight: Int) = Font(
    R.font.dm_sans, FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.Setting("opsz", 14f)),
)

@OptIn(ExperimentalTextApi::class)
private fun caveat(weight: Int) = Font(
    R.font.caveat, FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** Large titles: the high optical size draws finer details. */
val DisplayFamily = FontFamily(fraunces(550, 72f))
private val TitleFamily = FontFamily(fraunces(550, 24f))
private val TextFamily = FontFamily(dmSans(500), dmSans(550), dmSans(600), dmSans(650))
val HandFamily = FontFamily(caveat(650))

private val Strong = FontWeight(650)

private fun serif(size: Int, line: Int, spacing: Double, family: FontFamily = TitleFamily) =
    TextStyle(fontFamily = family, fontWeight = FontWeight(550), fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.sp)

private fun sans(size: Int, line: Int, weight: FontWeight) =
    TextStyle(fontFamily = TextFamily, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

/** Nothing is smaller than 14 sp. */
private val PaperTypography = Typography(
    displaySmall = serif(40, 46, -1.0, DisplayFamily), // the greeting
    headlineLarge = serif(35, 40, -1.0, DisplayFamily), // start screen
    headlineMedium = serif(28, 32, -0.8, DisplayFamily), // every other screen
    headlineSmall = serif(21, 24, -0.4), // dialogs
    titleLarge = serif(21, 24, -0.4), // sections and tickets
    titleMedium = serif(19, 22, -0.4),
    titleSmall = sans(16, 22, FontWeight(600)),
    bodyLarge = sans(16, 22, FontWeight(550)), // rows and menus
    bodyMedium = sans(14, 20, FontWeight(500)), // facts and hints
    bodySmall = sans(14, 20, FontWeight(500)),
    labelLarge = sans(16, 20, Strong), // buttons
    labelMedium = sans(14, 20, Strong), // status and chosen chips
    labelSmall = sans(14, 20, FontWeight(600)),
)

/** Spacing used across screens, on a grid of 4. */
object Space {
    /** Left and right edge of every screen. */
    val edge = 16.dp
    /** Between sections. */
    val section = 24.dp
    /** Between items inside a section. */
    val item = 12.dp
    /** Inside cards. */
    val card = 16.dp
    /** Above the first content of a screen without a header. */
    val top = 20.dp
}

/**
 * Light and dark follow the system setting; text sizes follow the system font size. [accent] is an
 * [Accent] by its position or a mixed colour, [ink] the text on it.
 */
@Composable
fun N88Theme(dark: Boolean = isSystemInDarkTheme(), accent: Int = Accent.PINE.ordinal, ink: Ink = Ink.AUTO, content: @Composable () -> Unit) {
    val base = if (dark) DarkPaper else LightPaper
    val scheme = if (dark) DarkScheme else LightScheme
    val action = accentColor(accent, dark)
    // the surface that is closest to light text at night, and to dark text by day
    val hardest = if (dark) base.note else scheme.background
    val primary = readable(action, hardest, TEXT_CONTRAST)
    CompositionLocalProvider(
        LocalPaperColors provides base.copy(
            action = action, onAction = inkOn(action, ink),
            actionEdge = if (contrast(action, hardest) < EDGE_CONTRAST) readable(action, hardest, EDGE_CONTRAST) else Color.Transparent,
        ),
    ) {
        MaterialTheme(
            // text buttons, sliders and progress have no area of their own, so they take the readable shade
            colorScheme = scheme.copy(primary = primary, onPrimary = inkOn(primary, Ink.AUTO)),
            shapes = PaperShapes,
            typography = PaperTypography,
            content = content,
        )
    }
}

object N88 {
    val paper: PaperColors
        @Composable get() = LocalPaperColors.current
}

// ---------------------------------------------------------------- colours to choose

/**
 * The accent as it looks in this theme. The app's own colours have a lighter sister for the night; a
 * mixed colour stays exactly as it was picked.
 */
internal fun accentColor(accent: Int, dark: Boolean): Color = if (isOwnColor(accent)) Color(accent) else when (Accent.entries.getOrNull(accent)) {
    Accent.SAGE -> if (dark) Palette.SageLight else Palette.Sage
    Accent.PLUM -> if (dark) Palette.PlumLight else Palette.Plum
    else -> if (dark) Palette.GreenLight else Palette.DarkGreen
}

/** Light or dark text on [fill]: as chosen, else light while that reads well, else whatever reads better. */
internal fun inkOn(fill: Color, ink: Ink): Color {
    val light = Palette.OffWhite
    val dark = Palette.NightGreen
    return when (ink) {
        Ink.WHITE -> light
        Ink.BLACK -> dark
        Ink.AUTO -> if (contrast(light, fill) >= TEXT_CONTRAST || contrast(light, fill) >= contrast(dark, fill)) light else dark
    }
}

internal const val TEXT_CONTRAST = 4.5f
internal const val EDGE_CONTRAST = 3f

/** Contrast as in WCAG: 1 (the same) to 21 (black on white). */
internal fun contrast(a: Color, b: Color): Float {
    val x = a.luminance()
    val y = b.luminance()
    return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
}

/** [color], made darker or lighter until it has [ratio] on the surface [on]. */
internal fun readable(color: Color, on: Color, ratio: Float): Color {
    val end = if (on.luminance() > 0.18f) Color.Black else Color.White
    return (0..20).map { lerp(color, end, it / 20f) }.firstOrNull { contrast(it, on) >= ratio } ?: end
}

/** Colours of a ticket stub: 0 is kraft paper, then sage, dark green and plum. */
const val STUB_COLORS = 4

/** [choice] is a position in the stub colours or a mixed colour. */
@Composable
fun stubColor(choice: Int): Color = when {
    isOwnColor(choice) -> Color(choice)
    choice == 1 -> Palette.Sage
    choice == 2 -> Palette.DarkGreen
    choice == 3 -> Palette.Plum
    else -> N88.paper.kraft
}
