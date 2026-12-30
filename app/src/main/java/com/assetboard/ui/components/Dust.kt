package com.assetboard.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Deleting by swipe turns the card into dust: [dissolve] snapshots each card, hides it, and
 * [DustHost] blows the snapshot away in soft rounded motes on an overlay above the whole app.
 * The list can drop the row after a brief hold and close the gap smoothly while dust drifts.
 */
@Stable
class DustState {
    internal val bursts = mutableStateListOf<Burst>()
    /** Keys whose card is dust now; each leaves when its burst ends or its row comes back. */
    private val hidden = mutableStateMapOf<Any, Burst>()
    private val targets = HashMap<Any, Target>()
    @Volatile internal var reducedMotion: Boolean = false

    internal class Target(val layer: GraphicsLayer) {
        var coords: LayoutCoordinates? = null
    }

    /** Hidden cards draw nothing; they are about to leave the list. */
    fun isHidden(key: Any): Boolean = key in hidden

    /**
     * A card composed under [key]. If that key is still hidden, this is the row coming back
     * (an undo, a restore from the trash) while its old dust drifts: it shows at once.
     */
    internal fun register(key: Any, target: Target) {
        targets[key] = target
        cameBack(key)
    }

    internal fun cameBack(key: Any) {
        hidden.remove(key)
    }

    internal fun unregister(key: Any, target: Target) {
        if (targets[key] === target) targets.remove(key)
    }

    /**
     * Snapshots and hides the cards of [keys] that are on screen, then starts their dust,
     * drifting toward [direction] (-1 left, 1 right). When system Animator Duration Scale is 0
     * ([reducedMotion]), skips particle generation and delay altogether.
     */
    suspend fun dissolve(keys: Collection<Any>, direction: Float = -1f, cell: Float = 9f) {
        if (reducedMotion) return
        var any = false
        for (key in keys) {
            val t = targets[key] ?: continue
            val c = t.coords?.takeIf { it.isAttached } ?: continue
            val image = try {
                t.layer.toImageBitmap()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                continue
            }
            val w = image.width
            val h = image.height
            if (w <= 0 || h <= 0) continue
            val adaptiveCell = adaptiveCellSize(w, h, cell)
            val cols = max(1, ceil(w / adaptiveCell).toInt())
            val rows = max(1, ceil(h / adaptiveCell).toInt())
            val sampled = sampleCellColors(image, cols, rows)
            val built = particles(w, h, cols, rows, adaptiveCell, direction, sampled)
            if (built.first.isEmpty()) continue
            start(Burst(key, image, c.positionInRoot(), built.first, adaptiveCell, built.second))
            any = true
        }
        if (any) delay(HOLD_MS)
    }

    /** [b]'s card hides and its dust starts. */
    internal fun start(b: Burst) {
        bursts += b
        hidden[b.key] = b
    }

    /**
     * The dust of [b] has settled. Its card shows again: by now the row has left the list, or
     * the delete failed and it should be seen.
     */
    internal fun finished(b: Burst) {
        bursts.remove(b)
        if (hidden[b.key] === b) hidden.remove(b.key)
    }
}

val LocalDust = staticCompositionLocalOf<DustState?> { null }

/** One snapshot breaking up: up to [MAX_PARTICLES] soft motes laid out in [p]. */
internal class Burst(
    val key: Any,
    val image: ImageBitmap,
    val origin: Offset,
    val p: FloatArray,
    val cell: Float,
    val colors: IntArray? = null,
) {
    var start = -1L
}

// Per particle: source x, source y, delay (s), x speed, y speed (px/s), life (s), wobble phase.
private const val STRIDE = 7
private const val MAX_PARTICLES = 768
private const val SWEEP = 0.36f
private const val JITTER = 0.12f
private const val LIFE_MIN = 0.42f
private const val LIFE_MAX = 0.68f
private const val HOLD_MS = 160L
internal const val DUST_SECONDS = SWEEP + JITTER + LIFE_MAX

internal fun effectiveCellSize(w: Int, h: Int, minCell: Float = 9f, maxParticles: Int = MAX_PARTICLES): Float {
    if (w <= 0 || h <= 0) return minCell
    var cell = max(minCell, ceil(sqrt((w.toDouble() * h.toDouble()) / maxParticles)).toFloat())
    while (max(1, (w / cell).toInt()) * max(1, (h / cell).toInt()) > maxParticles) {
        cell += 1f
    }
    return cell
}

private fun adaptiveCellSize(w: Int, h: Int, requestedCell: Float): Float {
    val base = requestedCell.coerceAtLeast(6f)
    val minForCap = sqrt((w.toFloat() * h.toFloat()) / MAX_PARTICLES.toFloat())
    return max(base, minForCap)
}

private fun sampleCellColors(image: ImageBitmap, cols: Int, rows: Int): IntArray? = runCatching {
    val raw = image.asAndroidBitmap()
    val sw = if (raw.config == Bitmap.Config.HARDWARE) raw.copy(Bitmap.Config.ARGB_8888, false) else raw
    val scaled = Bitmap.createScaledBitmap(sw, cols, rows, true)
    val pixels = IntArray(cols * rows)
    scaled.getPixels(pixels, 0, cols, 0, 0, cols, rows)
    if (scaled !== sw) scaled.recycle()
    if (sw !== raw) sw.recycle()
    pixels
}.getOrNull()

private fun particles(
    w: Int,
    h: Int,
    cols: Int,
    rows: Int,
    cell: Float,
    direction: Float,
    sampled: IntArray?,
): Pair<FloatArray, IntArray?> {
    val maxCount = cols * rows
    val tmp = FloatArray(maxCount * STRIDE)
    val colorTmp = if (sampled != null) IntArray(maxCount) else null
    val rnd = Random(w * 31 + h)
    var count = 0
    for (cy in 0 until rows) {
        for (cx in 0 until cols) {
            val sx = cx * cell
            val sy = cy * cell
            if (sx >= w || sy >= h) continue
            val idx = cy * cols + cx
            if (sampled != null) {
                val argb = sampled[idx]
                if ((argb ushr 24) < 12) continue
                colorTmp!![count] = argb
            }
            val u = cx.toFloat() / cols
            // The side the dust blows toward goes first, so nothing drifts over card still intact.
            val lead = if (direction < 0) u else 1f - u
            val base = count * STRIDE
            tmp[base] = sx
            tmp[base + 1] = sy
            tmp[base + 2] = lead * SWEEP + rnd.nextFloat() * JITTER
            tmp[base + 3] = direction * (cell * (6f + rnd.nextFloat() * 18f)) + (rnd.nextFloat() - 0.5f) * cell * 7f
            tmp[base + 4] = -cell * (3f + rnd.nextFloat() * 15f)
            tmp[base + 5] = LIFE_MIN + rnd.nextFloat() * (LIFE_MAX - LIFE_MIN)
            tmp[base + 6] = rnd.nextFloat() * 2f * PI.toFloat()
            count++
        }
    }
    val outP = if (count == maxCount) tmp else tmp.copyOf(count * STRIDE)
    val outC = colorTmp?.let { if (count == maxCount) it else it.copyOf(count) }
    return outP to outC
}

/** The overlay that draws every burst; place it above the app's content. It takes no touches. */
@Composable
fun DustHost(state: DustState, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    SideEffect { state.reducedMotion = reduced }
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(state, reduced) {
        if (reduced) {
            state.bursts.toList().forEach(state::finished)
            return@LaunchedEffect
        }
        while (true) {
            snapshotFlow { state.bursts.size }.first { it > 0 }
            while (state.bursts.isNotEmpty()) {
                withFrameNanos { now ->
                    frame = now
                    for (b in state.bursts.toList()) {
                        if (b.start < 0) b.start = now
                        if ((now - b.start) / 1e9f > DUST_SECONDS) state.finished(b)
                    }
                }
            }
        }
    }
    val wobble = with(LocalDensity.current) { 3f * density }
    // Bursts are placed in root coordinates; a host not at the root (inside a sheet) shifts back.
    var at by remember { mutableStateOf(Offset.Zero) }
    Canvas(modifier.fillMaxSize().onGloballyPositioned { at = it.positionInRoot() }) {
        val now = frame
        translate(-at.x, -at.y) {
            for (b in state.bursts) {
                val t = if (b.start < 0 || now < b.start) 0f else (now - b.start) / 1e9f
                val p = b.p
                val colors = b.colors
                val cellPx = b.cell.roundToInt().coerceAtLeast(1)
                val imgW = b.image.width
                val imgH = b.image.height
                var i = 0
                var moteIndex = 0
                while (i < p.size) {
                    val local = t - p[i + 2]
                    val life = p[i + 5]
                    if (local < life) {
                        val sx = p[i].toInt()
                        val sy = p[i + 1].toInt()
                        val tileW = min(cellPx, imgW - sx).coerceAtLeast(1)
                        val tileH = min(cellPx, imgH - sy).coerceAtLeast(1)
                        if (local <= 0f) {
                            drawImage(
                                b.image,
                                IntOffset(sx, sy),
                                IntSize(tileW, tileH),
                                IntOffset((b.origin.x + sx).roundToInt(), (b.origin.y + sy).roundToInt()),
                                IntSize(tileW, tileH),
                            )
                        } else {
                            val k = (local / life).coerceIn(0f, 1f)
                            val ease = 1f - (1f - k) * (1f - k)
                            val x = b.origin.x + sx + p[i + 3] * life * ease + sin(p[i + 6] + k * 8f) * wobble * k
                            val y = b.origin.y + sy + p[i + 4] * life * ease
                            val fade = (1f - k * k).coerceIn(0f, 1f)
                            if (colors != null && moteIndex < colors.size) {
                                val moteSize = (b.cell * (0.92f - 0.56f * k)).coerceAtLeast(2f)
                                val radius = moteSize * (0.30f + 0.20f * min(1f, k * 2.5f))
                                val rawColor = Color(colors[moteIndex])
                                drawRoundRect(
                                    color = rawColor.copy(alpha = (rawColor.alpha * fade).coerceIn(0f, 1f)),
                                    topLeft = Offset(x, y),
                                    size = Size(moteSize, moteSize),
                                    cornerRadius = CornerRadius(radius, radius),
                                )
                            } else {
                                val s = (cellPx * (1f - 0.55f * k)).roundToInt().coerceAtLeast(1)
                                drawImage(
                                    b.image,
                                    IntOffset(sx, sy),
                                    IntSize(tileW, tileH),
                                    IntOffset(x.roundToInt(), y.roundToInt()),
                                    IntSize(s, s),
                                    alpha = fade,
                                )
                            }
                        }
                    }
                    i += STRIDE
                    moteIndex++
                }
            }
        }
    }
}

/**
 * Lets [LocalDust] snapshot this content under [key] and hides it while it turns to dust.
 * Short-circuits completely under Reduced Motion (zero GraphicsLayer allocation) and draws
 * nothing while hidden during dissolution.
 */
@Suppress("UNUSED_PARAMETER")
fun Modifier.dissolvable(key: Any, active: Boolean = true): Modifier = composed {
    val dust = LocalDust.current ?: return@composed this
    val reduced = rememberReducedMotion()
    SideEffect { dust.reducedMotion = reduced }
    if (reduced) return@composed this
    val layer = rememberGraphicsLayer()
    val target = remember(layer) { DustState.Target(layer) }
    val isCardHidden by remember(dust, key) { derivedStateOf { dust.isHidden(key) } }
    DisposableEffect(dust, key, target) {
        dust.register(key, target)
        onDispose { dust.unregister(key, target) }
    }
    this
        .onGloballyPositioned { target.coords = it }
        .graphicsLayer { alpha = if (isCardHidden) 0f else 1f }
        .drawWithContent {
            if (isCardHidden) return@drawWithContent
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
        }
}
