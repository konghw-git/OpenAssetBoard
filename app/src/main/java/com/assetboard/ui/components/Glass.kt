package com.assetboard.ui.components

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import com.assetboard.ui.theme.AppTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.modifier.modifierLocalConsumer
import androidx.compose.ui.modifier.modifierLocalOf
import androidx.compose.ui.modifier.modifierLocalProvider
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toIntSize
import androidx.compose.ui.unit.toSize
import com.assetboard.BuildConfig

/** The two kinds of glass, picked in settings: clear shows the colour behind, deep is denser and calmer. */
enum class GlassMode(val label: String) { CLEAR("清透"), DEEP("深色") }

val LocalGlassMode = staticCompositionLocalOf { GlassMode.CLEAR }

/** High-contrast foreground ink for arbitrary accent surfaces across light and dark themes. */
fun contrastingInkOn(bg: Color): Color =
    if (bg.luminance() > 0.45f) Color(0xFF0E1A16) else Color.White

/**
 * The content card has a single outline. A floating control has a denser fill, a lit rim and
 * a blurred backdrop so its label stays legible over scrolling text.
 */
@Immutable
data class GlassStyle(
    val fill: Color,
    val cardOutline: Color,
    val sheen: Color,
    val rimLight: Color,
    val rimShade: Color,
    /** The thin line inside the top edge, where light enters the glass. */
    val glow: Color,
    /** A faint outer line that keeps the shape from dissolving into the page. */
    val edge: Color,
    val shadow: Color,
    val floatFill: Color,
)

// Written as ARGB literals on purpose. Built from Color.copy(alpha = …) chains, this file's
// static initialiser came out of R8 with a wide-register move the ART verifier rejects
// (VerifyError on GlassKt.<clinit>, the app dead before its first frame); plain constants do not.
// Two-layer discipline: content cards stay clean and near-opaque with a hairline outline and subtle
// specular top edge; floating chrome (`frosted`) carries the stronger Liquid Glass rim and blur.
private val LightClear = GlassStyle(
    fill = Color(0xE0FFFFFF),       // clean white 88% so content reads crisply over ambient colour
    cardOutline = Color(0x1414201C), // hairline ink 8% instead of heavy grey frame
    sheen = Color(0x3DFFFFFF),      // white 24%
    rimLight = Color(0xF5FFFFFF),   // bright upper-left bevel 96%
    rimShade = Color(0x8CFFFFFF),   // lower-right bounce 55%
    glow = Color(0xE6FFFFFF),       // inner top highlight 90%
    edge = Color(0x1214201C),       // faint outer definition 7%
    shadow = Color(0x1414201C),     // soft ambient shadow 8%
    floatFill = Color(0xD9FFFFFF),  // floating regular glass 85%
)

private val LightDeep = GlassStyle(
    fill = Color(0xF7FAFDFB),       // near-solid elevated white 97%
    cardOutline = Color(0x1A14201C), // hairline ink 10%
    sheen = Color(0x42FFFFFF),      // white 26%
    rimLight = Color(0xFFFFFFFF),
    rimShade = Color(0x66FFFFFF),   // white 40%
    glow = Color(0xF0FFFFFF),       // white 94%
    edge = Color(0x1714201C),       // ink 9%
    shadow = Color(0x1F14201C),     // ink 12%
    floatFill = Color(0xEBFAFCFB),  // denser floating regular glass 92%
)

private val DarkClear = GlassStyle(
    fill = Color(0xC41A2923),       // elevated dark charcoal-emerald 77%
    cardOutline = Color(0x1CFFFFFF), // quiet hairline white 11%
    sheen = Color(0x14FFFFFF),      // white 8%
    rimLight = Color(0x4DFFFFFF),   // upper-left specular 30%
    rimShade = Color(0x1FFFFFFF),   // lower-right bounce 12%
    glow = Color(0x2EFFFFFF),       // top edge catch 18%
    edge = Color(0x4D000000),       // black 30%
    shadow = Color(0x7A000000),     // black 48%
    floatFill = Color(0xD4172620),  // floating dark regular glass 83%
)

private val DarkDeep = GlassStyle(
    fill = Color(0xF215211C),       // calm solid elevated dark 95%
    cardOutline = Color(0x1FFFFFFF), // subtle hairline white 12%
    sheen = Color(0x0DFFFFFF),      // white 5%
    rimLight = Color(0x38FFFFFF),   // white 22%
    rimShade = Color(0x14FFFFFF),   // white 8%
    glow = Color(0x1FFFFFFF),       // white 12%
    edge = Color(0x5E000000),       // black 37%
    shadow = Color(0x8F000000),     // black 56%
    floatFill = Color(0xEC131F1A),  // denser floating dark glass 93%
)

/** The glass for the current theme and the mode picked in settings. */
val glass: GlassStyle
    @Composable @ReadOnlyComposable get() {
        val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        return when (LocalGlassMode.current) {
            GlassMode.CLEAR -> if (dark) DarkClear else LightClear
            GlassMode.DEEP -> if (dark) DarkDeep else LightDeep
        }
    }

/**
 * A quiet reading surface (content layer): clean high-legibility fill, soft ambient lift, a
 * hairline outer border and a restrained directional specular catch along the upper edge so cards
 * separate without heavy grey frames.
 */
fun Modifier.glass(shape: Shape, style: GlassStyle, tint: Color = Color.Unspecified, elevation: Dp = AppTheme.elevation.card): Modifier =
    drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val path = Path().apply { addOutline(outline) }
        val shadowRadius = if (elevation > 0.dp) elevation.toPx() else 5.dp.toPx()
        val shadowDy = if (elevation > 0.dp) elevation.toPx() * 0.33f else 2.dp.toPx()
        val shadowAlpha = if (elevation > 0.dp) style.shadow.alpha * 0.45f else style.shadow.alpha * 0.55f
        val shadowPaint = Paint().asFrameworkPaint().apply {
            isAntiAlias = true
            color = android.graphics.Color.WHITE
            setShadowLayer(shadowRadius, 0f, shadowDy, style.shadow.copy(alpha = shadowAlpha).toArgb())
        }
        val outlineStroke = Stroke(0.75.dp.toPx())
        val topSpecStroke = Stroke(0.85.dp.toPx())
        val topSpecBrush = Brush.linearGradient(
            0f to style.rimLight.copy(alpha = style.rimLight.alpha * 0.72f),
            0.42f to Color.Transparent,
            1f to style.rimShade.copy(alpha = style.rimShade.alpha * 0.35f),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )
        onDrawBehind {
            drawIntoCanvas { canvas ->
                canvas.save()
                canvas.clipPath(path, ClipOp.Difference)
                canvas.nativeCanvas.drawPath(path.asAndroidPath(), shadowPaint)
                canvas.restore()
            }
            drawPath(path, style.fill)
            if (tint != Color.Unspecified) drawPath(path, tint)
            drawPath(path, style.cardOutline, style = outlineStroke)
            clipPath(path) {
                drawPath(path, topSpecBrush, style = topSpecStroke)
            }
        }
    }

/** A shadow outside [path] only: the shape is clipped away before the blur is drawn. */
internal fun DrawScope.softShadow(path: Path, color: Color, elevation: Dp) {
    drawIntoCanvas { canvas ->
        canvas.save()
        canvas.clipPath(path, ClipOp.Difference)
        val paint = Paint().asFrameworkPaint().apply {
            isAntiAlias = true
            this.color = android.graphics.Color.WHITE
            setShadowLayer(elevation.toPx() * 1.5f, 0f, elevation.toPx() * 0.5f, color.toArgb())
        }
        canvas.nativeCanvas.drawPath(path.asAndroidPath(), paint)
        canvas.restore()
    }
}

/**
 * Liquid Glass bevel rim for floating controls: crisp outer definition, an uneven directional
 * highlight (brightest upper-left, quiet along the sides, catching again lower-right), and a
 * delicate inner top reflection.
 */
internal fun DrawScope.rim(path: Path, style: GlassStyle) {
    drawPath(path, style.edge, style = Stroke(0.75.dp.toPx()))
    drawPath(
        path,
        Brush.linearGradient(
            0f to style.rimLight,
            0.45f to style.rimLight.copy(alpha = style.rimLight.alpha * 0.16f),
            0.82f to style.rimShade.copy(alpha = style.rimShade.alpha * 0.55f),
            1f to style.rimShade,
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        ),
        style = Stroke(1.dp.toPx()),
    )
    clipPath(path) {
        drawPath(
            path,
            Brush.verticalGradient(listOf(style.glow.copy(alpha = style.glow.alpha * 0.65f), Color.Transparent), startY = 0f, endY = minOf(size.height * 0.38f, 18.dp.toPx())),
            style = Stroke(1.5.dp.toPx()),
        )
    }
}

/** The page's [Ambient], for the glass on it to blur. */
val LocalAmbient = compositionLocalOf<Ambient?> { null }

/**
 * Colour fields fixed behind a page, for the glass over it to show: green from the top left,
 * brass from the right, blue lower down and teal at the bottom, from the app's group palette.
 * A sticky header draws its own
 * slice of the same fields ([ambientSlice]), so it covers the rows under it without a seam.
 */
@Stable
class Ambient internal constructor(val background: Color, val palette: List<Color>, val dark: Boolean) {
    internal var origin by mutableStateOf(Offset.Zero)
    internal var size by mutableStateOf(Size.Zero)
}

@Composable
fun rememberAmbient(): Ambient {
    val cs = MaterialTheme.colorScheme
    val palette = AppTheme.extra.groupPalette
    return remember(cs.background, palette) { Ambient(cs.background, palette, cs.background.luminance() < 0.5f) }
}

private fun DrawScope.drawAmbient(a: Ambient, w: Float, h: Float) {
    drawRect(a.background, size = Size(w, h))
    // A body that holds its colour, then a soft edge: under translucent glass it reads as frosted.
    fun orb(c: Color, alpha: Float, x: Float, y: Float, r: Float) = drawCircle(
        Brush.radialGradient(0f to c.copy(alpha = alpha), 0.55f to c.copy(alpha = alpha * 0.7f), 1f to Color.Transparent, center = Offset(x, y), radius = r),
        r, Offset(x, y),
    )
    if (w <= 0f || h <= 0f) return
    // Keep the ambient wash calm so text on the page stays high-contrast and floating glass still
    // has soft colour to refract.
    val strength = if (a.dark) 0.66f else 0.48f
    orb(a.palette[0], 0.24f * strength, w * 0.10f, h * 0.05f, w * 0.80f)
    orb(a.palette[2], 0.20f * strength, w, h * 0.26f, w * 0.62f)
    orb(a.palette[1], 0.18f * strength, w * 0.02f, h * 0.58f, w * 0.72f)
    orb(a.palette[5], 0.18f * strength, w * 0.92f, h * 0.88f, w * 0.68f)
}

/** A page with [Ambient] colour behind [content], for the glass on it. */
@Composable
fun AmbientPage(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val a = rememberAmbient()
    Box(modifier.fillMaxSize().ambient(a)) {
        CompositionLocalProvider(LocalAmbient provides a, content = content)
    }
}

/** The page background; also makes [a] the one the glass on the page blurs, through [LocalAmbient]. */
fun Modifier.ambient(a: Ambient): Modifier = this
    .onGloballyPositioned {
        a.origin = it.positionInRoot()
        a.size = it.size.toSize()
    }
    .drawBehind { drawAmbient(a, size.width, size.height) }

/** The part of [a]'s page background that lies under this element. */
fun Modifier.ambientSlice(a: Ambient): Modifier = composed {
    var at by remember { mutableStateOf(Offset.Zero) }
    onGloballyPositioned { at = it.positionInRoot() }.drawBehind {
        clipRect {
            translate(a.origin.x - at.x, a.origin.y - at.y) { drawAmbient(a, a.size.width, a.size.height) }
        }
    }
}

/**
 * What a floating glass bar blurs: the page under it, recorded once per frame into a layer the
 * bar draws again, blurred, inside its own shape.
 */
@Stable
class Backdrop internal constructor(internal val layer: GraphicsLayer) {
    internal var origin by mutableStateOf(Offset.Zero)
    internal var isRecording: Boolean = false
    internal var hasRecordedFrame: Boolean = false
}

/** The active page [Backdrop] for floating toolbars, pills and controls to frost against. */
val LocalBackdrop = compositionLocalOf<Backdrop?> { null }

/** Tracks every [Backdrop] currently enclosing a node so a descendant can never blur its own ancestor RenderNode. */
private val ModifierLocalEnclosingBackdrops = modifierLocalOf<Set<Backdrop>> { emptySet() }

@Composable
fun rememberBackdrop(): Backdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { Backdrop(layer) }
}

/** Marks the content a [Backdrop] shows. The glass that blurs it must not be inside it. */
fun Modifier.backdropSource(backdrop: Backdrop): Modifier = composed {
    var parentBackdrops by remember { mutableStateOf(emptySet<Backdrop>()) }
    this
        .modifierLocalConsumer { parentBackdrops = ModifierLocalEnclosingBackdrops.current }
        .modifierLocalProvider(ModifierLocalEnclosingBackdrops) { parentBackdrops + backdrop }
        .onGloballyPositioned { backdrop.origin = it.positionInRoot() }
        .drawWithContent {
            backdrop.isRecording = true
            try {
                backdrop.layer.record { this@drawWithContent.drawContent() }
                backdrop.hasRecordedFrame = true
            } finally {
                backdrop.isRecording = false
            }
            drawLayer(backdrop.layer)
        }
}

/**
 * Frosted glass for something floating over [backdrop]: the page under it blurred (Android 12
 * and later; a denser fill before that), then the tinted fill, sheen and rim.
 */
fun Modifier.frosted(backdrop: Backdrop?, shape: Shape, style: GlassStyle, blur: Dp = 22.dp, elevation: Dp = AppTheme.elevation.floating): Modifier = composed {
    val blurred = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Zero) }
    var cyclic by remember { mutableStateOf(false) }
    val canBlur = backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    this
        .modifierLocalConsumer {
            val isInsideOwnBackdrop = backdrop != null && backdrop in ModifierLocalEnclosingBackdrops.current
            if (BuildConfig.DEBUG && isInsideOwnBackdrop) {
                error("Cyclic Backdrop RenderNode: Modifier.frosted(backdrop) must not sit inside Modifier.backdropSource(backdrop)")
            }
            cyclic = isInsideOwnBackdrop
        }
        .onGloballyPositioned { origin = it.positionInRoot() }
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val path = Path().apply { addOutline(outline) }
            val shadowPaint = if (elevation > 0.dp) {
                Paint().asFrameworkPaint().apply {
                    isAntiAlias = true
                    color = android.graphics.Color.WHITE
                    setShadowLayer(elevation.toPx() * 1.4f, 0f, elevation.toPx() * 0.45f, style.shadow.toArgb())
                }
            } else null
            val sheenBrush = Brush.verticalGradient(listOf(style.sheen, Color.Transparent), endY = size.height * 0.6f)
            val blurEffect = if (canBlur) {
                val r = blur.toPx()
                BlurEffect(r, r, TileMode.Clamp)
            } else null
            onDrawBehind {
                if (shadowPaint != null) {
                    drawIntoCanvas { canvas ->
                        canvas.save()
                        canvas.clipPath(path, ClipOp.Difference)
                        canvas.nativeCanvas.drawPath(path.asAndroidPath(), shadowPaint)
                        canvas.restore()
                    }
                }
                val intSize = size.toIntSize()
                clipPath(path) {
                    val liveBackdrop = backdrop?.takeIf {
                        canBlur && blurEffect != null && !cyclic && !it.isRecording &&
                            it.hasRecordedFrame && intSize.width > 0 && intSize.height > 0
                    }
                    if (liveBackdrop != null && blurEffect != null) {
                        blurred.renderEffect = blurEffect
                        blurred.record(intSize) {
                            translate(liveBackdrop.origin.x - origin.x, liveBackdrop.origin.y - origin.y) { drawLayer(liveBackdrop.layer) }
                        }
                        drawLayer(blurred)
                        drawRect(style.floatFill)
                    } else {
                        drawRect(style.floatFill.copy(alpha = (style.floatFill.alpha + 0.3f).coerceAtMost(0.97f)))
                    }
                    drawRect(sheenBrush)
                }
                rim(path, style)
            }
        }
}
