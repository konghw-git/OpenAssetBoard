package com.assetboard.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.assetboard.data.ThemeMode

// Deep jewel green on crisp mineral paper, brass for warmth, sea-blue tertiary.
// Light ground stays cool and clean so white content surfaces separate with hairline definition;
// dark mode separates a deep base layer from elevated surfaces instead of relying on bright borders.

private val LightColors = lightColorScheme(
    primary = Color(0xFF1B5E4E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD2ECE3),
    onPrimaryContainer = Color(0xFF062E26),
    secondary = Color(0xFF8A6A33),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF3E6CC),
    onSecondaryContainer = Color(0xFF2E2108),
    tertiary = Color(0xFF476999),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDCE6F7),
    onTertiaryContainer = Color(0xFF14243D),
    background = Color(0xFFEFF3F1),
    onBackground = Color(0xFF14201C),
    surface = Color(0xFFEFF3F1),
    onSurface = Color(0xFF14201C),
    surfaceVariant = Color(0xFFE4ECE8),
    onSurfaceVariant = Color(0xFF4E5F58),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8FBFA),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFE7EEEC),
    surfaceContainerHighest = Color(0xFFDCE5E1),
    outline = Color(0xFF7A8C84),
    outlineVariant = Color(0xFFDEE6E2),
    error = Color(0xFFB82920),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8BD7C0),
    onPrimary = Color(0xFF00362C),
    primaryContainer = Color(0xFF1C4B40),
    onPrimaryContainer = Color(0xFFCCF2E5),
    secondary = Color(0xFFE0C48E),
    onSecondary = Color(0xFF3F2E09),
    secondaryContainer = Color(0xFF574420),
    onSecondaryContainer = Color(0xFFF8E3BC),
    tertiary = Color(0xFFB2C9EF),
    onTertiary = Color(0xFF173055),
    tertiaryContainer = Color(0xFF2F466B),
    onTertiaryContainer = Color(0xFFD8E4FA),
    background = Color(0xFF0A110F),
    onBackground = Color(0xFFECF2EE),
    surface = Color(0xFF0A110F),
    onSurface = Color(0xFFECF2EE),
    surfaceVariant = Color(0xFF222E29),
    onSurfaceVariant = Color(0xFFA5B8AE),
    surfaceContainerLowest = Color(0xFF060B09),
    surfaceContainerLow = Color(0xFF101A16),
    surfaceContainer = Color(0xFF16231E),
    surfaceContainerHigh = Color(0xFF1E2D27),
    surfaceContainerHighest = Color(0xFF273931),
    outline = Color(0xFF7B8E85),
    outlineVariant = Color(0xFF26352F),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
)

/**
 * Colors Material does not model: gain/loss, the hero card (a three-stop gradient with a cool
 * light and a brass accent) and the categorical palette for groups.
 */
@Immutable
data class ExtraColors(
    val gain: Color,
    val loss: Color,
    val heroStart: Color,
    val heroMid: Color,
    val heroEnd: Color,
    /** The cool light that enters the hero card from one corner. */
    val heroGlow: Color,
    val onHero: Color,
    val onHeroMuted: Color,
    val onHeroAccent: Color,
    val groupPalette: List<Color>,
    val chartGrid: Color,
    /** The net worth card: clear glass lit from within by drifting fields of these warm colours. */
    val aurora: Aurora,
    /** The gilded decks: brass, deep enamel and warm light, for the lists and note topics. */
    val gilded: Gilded,
) {
    fun group(index: Int): Color = groupPalette[((index % groupPalette.size) + groupPalette.size) % groupPalette.size]
    fun signed(cents: Long): Color = if (cents >= 0) gain else loss
}

private val LightPalette = listOf(
    Color(0xFF2E7D67), Color(0xFF5478AE), Color(0xFFB8893A), Color(0xFFBE6652),
    Color(0xFF8470B3), Color(0xFF3E8E9E), Color(0xFFAE6485), Color(0xFF788A4A),
)
private val DarkPalette = listOf(
    Color(0xFF6CC9B0), Color(0xFF8FACE6), Color(0xFFEBC06A), Color(0xFFE8907E),
    Color(0xFFB7A0E2), Color(0xFF74CBDA), Color(0xFFE09FB9), Color(0xFFB2BE80),
)

/**
 * The warm glass of the net worth card: a translucent [wash] over the page, [fields] of amber,
 * coral, persimmon and rose drifting under it, ink dark enough to read on all of them, and a
 * [flame] gradient for the figure's currency sign and the card's one button.
 */
@Immutable
data class Aurora(
    val wash: List<Color>,
    val fields: List<Color>,
    val fieldAlpha: Float,
    val ink: Color,
    val inkMuted: Color,
    val accent: Color,
    val flame: List<Color>,
    val onFlame: Color,
    /** The big figure's ink, deepening toward the warm end. */
    val figure: List<Color>,
    /** The small panes on the card and their lit edge. */
    val pane: Color,
    val paneRim: Color,
    val rim: Color,
    val shadow: Color,
)

private val LightAurora = Aurora(
    wash = listOf(Color(0xD9FFF8F3), Color(0xCCFFEEE5), Color(0xD4FFF2EB)),
    fields = listOf(Color(0xFFFF9A3C), Color(0xFFFF5E4D), Color(0xFFFFC15A), Color(0xFFF2557A)),
    fieldAlpha = 0.36f,
    ink = Color(0xFF2A1611),
    inkMuted = Color(0xFF6E4D40),
    accent = Color(0xFFE05226),
    flame = listOf(Color(0xFFFF8A3D), Color(0xFFF2453D)),
    onFlame = Color.White,
    figure = listOf(Color(0xFF2A1611), Color(0xFF8A2E14)),
    pane = Color(0x8FFFFFFF),
    paneRim = Color(0xEBFFFFFF),
    rim = Color(0xF5FFFFFF),
    shadow = Color(0x38D95A36),
)

private val DarkAurora = Aurora(
    wash = listOf(Color(0xB82C1913), Color(0xB0241215), Color(0xBA2D1C12)),
    fields = listOf(Color(0xFFFF8A3D), Color(0xFFE5483E), Color(0xFFFFB347), Color(0xFFD94A78)),
    fieldAlpha = 0.30f,
    ink = Color(0xFFFFF5EE),
    inkMuted = Color(0xFFE6C4B3),
    accent = Color(0xFFFFB27A),
    flame = listOf(Color(0xFFFF9A4D), Color(0xFFF0503F)),
    onFlame = Color.White,
    figure = listOf(Color(0xFFFFF6EF), Color(0xFFFFC7A0)),
    pane = Color(0x1EFFFFFF),
    paneRim = Color(0x47FFE4D2),
    rim = Color(0x66FFE0CB),
    shadow = Color(0x80000000),
)

/**
 * The brass of the gilded decks. The frame is brushed metal, the face is deep enamel so the gold
 * reads warm against it, and the light is the warm cream the app already uses for the hero card.
 */
@Immutable
data class Gilded(
    /** The frame, lit from one corner to the other. */
    val rim: List<Color>,
    /** The dark cut line outside the frame and under its ornaments. */
    val rimDark: Color,
    /** The enamel inside the frame, top to bottom. */
    val face: List<Color>,
    /** The name plate and other lit brass. */
    val plate: List<Color>,
    /** Lettering on enamel. */
    val ink: Color,
    /** Lettering cut into brass. */
    val onPlate: Color,
    /** Quiet lettering on enamel. */
    val muted: Color,
    /** The gem holding a count. */
    val gem: List<Color>,
    /** Light shed behind the front card and along the table's edge. */
    val glow: Color,
    /** The dark table the deck lies on. */
    val table: List<Color>,
    val tableGlow: Color,
    /** Highlights in the dust and the foil sweep. */
    val spark: Color,
)

private val LightGilded = Gilded(
    rim = listOf(Color(0xFF4A3312), Color(0xFFB08A3F), Color(0xFFF8E6AD), Color(0xFFC79A45), Color(0xFF6B4B1B), Color(0xFFE8CA82)),
    rimDark = Color(0xFF2A1B07),
    face = listOf(Color(0xFF1C3E33), Color(0xFF0E241C), Color(0xFF071610)),
    plate = listOf(Color(0xFFFBF0C4), Color(0xFFD8A94F), Color(0xFFA3721F)),
    ink = Color(0xFFF4DFA4),
    onPlate = Color(0xFF2A1B07),
    muted = Color(0xFFD2BE93),
    gem = listOf(Color(0xFFF9E9B5), Color(0xFFCFA24B), Color(0xFF8A6424)),
    glow = Color(0xFFF0C868),
    table = listOf(Color(0xFF13271F), Color(0xFF0B1812), Color(0xFF050D09)),
    tableGlow = Color(0xFF2F6B54),
    spark = Color(0xFFFFE7A8),
)

private val DarkGilded = LightGilded.copy(
    rim = listOf(Color(0xFF5A3F16), Color(0xFFC79A45), Color(0xFFFFF0BE), Color(0xFFD8AC55), Color(0xFF7A5720), Color(0xFFF0D28C)),
    face = listOf(Color(0xFF143128), Color(0xFF0A1E17), Color(0xFF040E0A)),
    table = listOf(Color(0xFF0F2019), Color(0xFF07120D), Color(0xFF030907)),
)

private fun extraColors(dark: Boolean, upIsRed: Boolean): ExtraColors {
    val red = if (dark) Color(0xFFFF8A80) else Color(0xFFD23F31)
    val green = if (dark) Color(0xFF6FD39A) else Color(0xFF23864D)
    return ExtraColors(
        gain = if (upIsRed) red else green,
        loss = if (upIsRed) green else red,
        heroStart = if (dark) Color(0xFF17352D) else Color(0xFF10372E),
        heroMid = if (dark) Color(0xFF123027) else Color(0xFF1B5547),
        heroEnd = if (dark) Color(0xFF0C1F1A) else Color(0xFF2A7560),
        heroGlow = if (dark) Color(0xFF3E8F7A) else Color(0xFF5FC2A4),
        onHero = Color(0xFFF5FAF6),
        onHeroMuted = Color(0xFFCFE2D8),
        onHeroAccent = Color(0xFFEBD197),
        groupPalette = if (dark) DarkPalette else LightPalette,
        chartGrid = if (dark) Color(0xFF283B33) else Color(0xFFD7E1DB),
        aurora = if (dark) DarkAurora else LightAurora,
        gilded = if (dark) DarkGilded else LightGilded,
    )
}

private val LocalExtraColors = staticCompositionLocalOf { extraColors(dark = false, upIsRed = true) }

/** Tabular figures keep columns of amounts aligned. */
val NumberStyle = TextStyle(fontFeatureSettings = "tnum")

/**
 * Every line's glyphs centred in its line height, the space above and below kept. The default
 * splits the extra space by the font's ascent and descent, so with a system font whose metrics
 * differ from the emulator's Chinese text can sit off the middle of its row.
 */
private val CenteredLines = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

private fun Typography.centered(): Typography = copy(
    displayLarge = displayLarge.copy(lineHeightStyle = CenteredLines),
    displayMedium = displayMedium.copy(lineHeightStyle = CenteredLines),
    displaySmall = displaySmall.copy(lineHeightStyle = CenteredLines),
    headlineLarge = headlineLarge.copy(lineHeightStyle = CenteredLines),
    headlineMedium = headlineMedium.copy(lineHeightStyle = CenteredLines),
    headlineSmall = headlineSmall.copy(lineHeightStyle = CenteredLines),
    titleLarge = titleLarge.copy(lineHeightStyle = CenteredLines),
    titleMedium = titleMedium.copy(lineHeightStyle = CenteredLines),
    titleSmall = titleSmall.copy(lineHeightStyle = CenteredLines),
    bodyLarge = bodyLarge.copy(lineHeightStyle = CenteredLines),
    bodyMedium = bodyMedium.copy(lineHeightStyle = CenteredLines),
    bodySmall = bodySmall.copy(lineHeightStyle = CenteredLines),
    labelLarge = labelLarge.copy(lineHeightStyle = CenteredLines),
    labelMedium = labelMedium.copy(lineHeightStyle = CenteredLines),
    labelSmall = labelSmall.copy(lineHeightStyle = CenteredLines),
)

// Optical tracking discipline: tighten display & headline figures, keep body natural and airy,
// and never dip below Medium weight on small labels. Big figures stay tabular throughout.
private val AppTypography = Typography().let { t ->
    t.copy(
        displayLarge = t.displayLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-1.8).sp, fontFeatureSettings = "tnum"),
        displayMedium = t.displayMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-1.3).sp, fontFeatureSettings = "tnum"),
        displaySmall = t.displaySmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-1.0).sp, fontFeatureSettings = "tnum"),
        headlineLarge = t.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.45).sp),
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.25).sp),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp),
        titleSmall = t.titleSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
        bodyLarge = t.bodyLarge.copy(lineHeight = 24.sp, letterSpacing = 0.sp),
        bodyMedium = t.bodyMedium.copy(lineHeight = 21.sp, letterSpacing = 0.sp),
        bodySmall = t.bodySmall.copy(lineHeight = 17.sp),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp),
        labelMedium = t.labelMedium.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.15.sp),
        labelSmall = t.labelSmall.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp),
    ).centered()
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun AssetBoardTheme(themeMode: ThemeMode, upIsRed: Boolean, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = if (dark) DarkColors else LightColors
    // Transparent scaffolds and custom cards inherit this instead of Compose's default black.
    CompositionLocalProvider(LocalExtraColors provides extraColors(dark, upIsRed), LocalContentColor provides colors.onBackground) {
        MaterialTheme(
            colorScheme = colors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}

object AppTheme {
    val extra: ExtraColors
        @Composable @ReadOnlyComposable get() = LocalExtraColors.current
    val spacing = AppSpacing
    val elevation = AppElevation
}

object AppSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
}

object AppElevation {
    val card = 0.dp
    val floating = 14.dp
}

/**
 * Content laid on the warm glass card ([Aurora]): the hero's ink colours become the card's, so
 * the shared hero pieces inside read dark on light glass and light on dark.
 */
@Composable
fun OnAurora(content: @Composable () -> Unit) {
    val extra = LocalExtraColors.current
    val a = extra.aurora
    val on = remember(extra) { extra.copy(onHero = a.ink, onHeroMuted = a.inkMuted, onHeroAccent = a.accent, heroStart = a.flame.last()) }
    CompositionLocalProvider(LocalExtraColors provides on, LocalContentColor provides a.ink, content = content)
}
