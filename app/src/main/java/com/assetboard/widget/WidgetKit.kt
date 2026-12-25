package com.assetboard.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.assetboard.AppContainer
import com.assetboard.AssetBoardApp
import com.assetboard.MainActivity
import com.assetboard.R
import com.assetboard.WidgetSheetActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos
import kotlin.math.sin

internal val Context.container: AppContainer get() = (applicationContext as AssetBoardApp).container

/**
 * The app's palette for the home screen, light and dark by the system's night mode (a launcher
 * draws in the system's theme, not the app's). Colours mirror ui/theme/Theme.kt 1:1.
 */
internal object WColors {
    val ink = ColorProvider(day = Color(0xFF14201C), night = Color(0xFFECF2EE))
    val muted = ColorProvider(day = Color(0xFF4E5F58), night = Color(0xFFA5B8AE))
    val faint = ColorProvider(day = Color(0xFF7A8C84), night = Color(0xFF7B8E85))
    val primary = ColorProvider(day = Color(0xFF1B5E4E), night = Color(0xFF8BD7C0))
    val primarySoft = ColorProvider(day = Color(0x221B5E4E), night = Color(0x2E8BD7C0))
    val sky = ColorProvider(day = Color(0xFF3E8E9E), night = Color(0xFF74CBDA))
    val skySoft = ColorProvider(day = Color(0x1E3E8E9E), night = Color(0x2874CBDA))
    val brass = ColorProvider(day = Color(0xFF8A6A33), night = Color(0xFFE0C48E))
    val alert = ColorProvider(day = Color(0xFFD23F31), night = Color(0xFFFF8A80))
    val warn = ColorProvider(day = Color(0xFFB0782A), night = Color(0xFFEBC06A))
    val flame = ColorProvider(day = Color(0xFFC85A3A), night = Color(0xFFF0A676))
    val flameSoft = ColorProvider(day = Color(0x22C85A3A), night = Color(0x2CF0A676))
    val divider = ColorProvider(day = Color(0x1414201C), night = Color(0x1AFFFFFF))
    val white = ColorProvider(Color.White)
    /** High-contrast foreground on [R.drawable.widget_btn_ink] (obsidian in light, snow in dark). */
    val onInkBtn = ColorProvider(day = Color.White, night = Color(0xFF101917))

    /** The macOS clear frosted glass palette of the net worth hero card. */
    val auroraInk = ColorProvider(day = Color(0xFF101917), night = Color(0xFFF4F8FA))
    val auroraMuted = ColorProvider(day = Color(0xFF53635D), night = Color(0xFFA0B1B9))
    val auroraFigure = ColorProvider(day = Color(0xFF101917), night = Color(0xFFF4F8FA))
    val auroraAccent = ColorProvider(day = Color(0xFF217A6B), night = Color(0xFF6CE5BA))
    val auroraTrack = ColorProvider(day = Color(0x1C1B5E4E), night = Color(0x26ECF2EE))
    val gainRed = ColorProvider(day = Color(0xFFD23F31), night = Color(0xFFFF8A80))
    val gainGreen = ColorProvider(day = Color(0xFF23864D), night = Color(0xFF6FD39A))

    /** The categorical palette for groups, as in the app. */
    val groups = listOf(
        ColorProvider(Color(0xFF2E7D67), Color(0xFF6CC9B0)), ColorProvider(Color(0xFF5478AE), Color(0xFF8FACE6)),
        ColorProvider(Color(0xFFB8893A), Color(0xFFEBC06A)), ColorProvider(Color(0xFFBE6652), Color(0xFFE8907E)),
        ColorProvider(Color(0xFF8470B3), Color(0xFFB7A0E2)), ColorProvider(Color(0xFF3E8E9E), Color(0xFF74CBDA)),
        ColorProvider(Color(0xFFAE6485), Color(0xFFE09FB9)), ColorProvider(Color(0xFF788A4A), Color(0xFFB2BE80)),
    )

    fun group(index: Int) = groups[((index % groups.size) + groups.size) % groups.size]
}

// ------------------------------------------------------------ fitting a cell

/**
 * The sizes a widget is laid out for, in dp. Each is composed, and the launcher shows the one
 * that best fits the size it really draws (on Android 12 and later it measures its own view),
 * so every layout fills its card and is sized for no more room than it has. Exact sizes took
 * the launcher's report instead, and a vivo launcher reported about two thirds of the width it
 * drew a 4×2 widget at: the countdown's card filled two thirds of it. At most 16 (RemoteViews
 * takes no more), each one travelling in the same parcel.
 */
internal fun responsive(vararg sizes: Pair<Int, Int>) = SizeMode.Responsive(sizes.map { (w, h) -> DpSize(w.dp, h.dp) }.toSet())

/**
 * The system's font scale. Text in sp grows with it and a widget's cell does not, so a layout
 * that fills its cell budgets its lines by it: at 1.3 a row that fits at 1.0 pushes the last one
 * (often the button) out of the bottom, where RemoteViews clips it without a trace.
 */
internal val Context.fontScale: Float get() = resources.configuration.fontScale.coerceIn(0.8f, 2f)

/**
 * How tall a line of [sp] stands, in dp, at [scale]. Chinese sets in a face whose line is near
 * 1.45 em; a line of only digits ([latin]) in one nearer 1.2.
 */
internal fun lineDp(sp: Float, scale: Float, latin: Boolean = false): Dp = (sp * scale * (if (latin) 1.2f else 1.45f)).dp

/** How wide [text] sets at 1 sp, in em: digits about 0.6, separators half that, Chinese a whole one. */
internal fun ems(text: String): Float = text.sumOf { c ->
    when {
        c == ',' || c == '.' || c == ' ' -> 0.3
        c.code >= 0x2E80 -> 1.0
        else -> 0.62
    }
}.toFloat()

/** The largest size up to [max] sp at which [text] stays within [width] and a line of it within [height]. */
internal fun fitSp(text: String, width: Dp, height: Dp, max: Float, scale: Float, min: Float = 12f): Float {
    val latin = text.all { it.code < 0x2E80 }
    return minOf(max, widthSp(text, width, scale), height.value / (scale * (if (latin) 1.2f else 1.45f))).coerceAtLeast(min)
}

/** The largest size at which [text] stays within [width]. */
internal fun widthSp(text: String, width: Dp, scale: Float): Float = width.value / (ems(text).coerceAtLeast(1f) * scale)

/**
 * Memory-safe high-DPI progress ring rendered as an ALPHA_8 mask so one bitmap adapts to both
 * light and dark themes via [ColorFilter.tint] at a quarter of ARGB_8888 memory.
 */
internal fun progressRingBitmap(
    context: Context,
    progress: Float,
    sizeDp: Dp = 56.dp,
    strokeDp: Dp = 5.dp,
): Bitmap {
    val density = context.resources.displayMetrics.density.coerceIn(1f, 3.5f)
    val px = (sizeDp.value * density).toInt().coerceIn(64, 240)
    val bmp = createBitmap(px, px, Bitmap.Config.ALPHA_8)
    val c = Canvas(bmp)
    val stroke = (strokeDp.value * density).coerceIn(4f, px * 0.16f)
    val pad = stroke / 2f + 2f * density
    val rect = RectF(pad, pad, px - pad, px - pad)

    val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        color = 0x36FFFFFF
    }
    c.drawArc(rect, 0f, 360f, false, trackPaint)

    val clamped = progress.coerceIn(0f, 1f)
    val sweep = clamped * 360f
    if (sweep > 0.5f) {
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            color = 0xFFFFFFFF.toInt()
        }
        c.drawArc(rect, -90f, sweep, false, arcPaint)
        if (clamped < 0.99f) {
            val rad = Math.toRadians((-90f + sweep).toDouble())
            val r = (rect.width()) / 2f
            val ex = rect.centerX() + (r * cos(rad)).toFloat()
            val ey = rect.centerY() + (r * sin(rad)).toFloat()
            c.drawCircle(ex, ey, stroke * 0.62f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66FFFFFF })
        }
    }
    return bmp
}

/** Text in one call: the widgets use a handful of sizes and weights, nothing else. */
@Composable
internal fun WText(
    text: String,
    size: TextUnit,
    color: ColorProvider,
    modifier: GlanceModifier = GlanceModifier,
    bold: Boolean = false,
    medium: Boolean = false,
    maxLines: Int = 1,
    strike: Boolean = false,
    align: TextAlign? = null,
) {
    Text(
        text,
        modifier = modifier,
        maxLines = maxLines,
        style = TextStyle(
            color = color,
            fontSize = size,
            fontWeight = when {
                bold -> FontWeight.Bold
                medium -> FontWeight.Medium
                else -> FontWeight.Normal
            },
            textDecoration = if (strike) TextDecoration.LineThrough else null,
            textAlign = align,
        ),
    )
}

/**
 * The widget's body: glass drawn as a resource (so it has the launcher's corner on every
 * version, and its rim and colour fields), clipped to the launcher's radius where it can be.
 */
@Composable
internal fun WidgetFrame(
    background: Int = R.drawable.widget_glass,
    padding: Dp = 14.dp,
    onClick: Action? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    var m = GlanceModifier.fillMaxSize().appWidgetBackground().cornerRadius(R.dimen.widget_radius)
        .background(ImageProvider(background))
    if (onClick != null) m = m.clickable(onClick)
    Column(m.padding(padding), content = content)
}

/** A crisp round action button with high contrast icon. */
@Composable
internal fun RoundButton(
    icon: Int,
    description: String,
    body: Int,
    onClick: Action,
    size: Dp = 32.dp,
    iconSize: Dp = 16.dp,
    tint: ColorProvider = WColors.white,
) {
    Box(
        GlanceModifier.size(size).background(ImageProvider(body)).cornerRadius(size / 2).clickable(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(ImageProvider(icon), description, GlanceModifier.size(iconSize), colorFilter = ColorFilter.tint(tint))
    }
}

/** An icon tinted to [color]. */
@Composable
internal fun WIcon(icon: Int, color: ColorProvider, size: Dp, modifier: GlanceModifier = GlanceModifier, description: String? = null) {
    Image(ImageProvider(icon), description, modifier.size(size), colorFilter = ColorFilter.tint(color))
}

/** A compact vertical accent bar used on Bento row items (inspired by modern calendar/task widgets). */
@Composable
internal fun AccentBar(color: ColorProvider, height: Dp = 20.dp, width: Dp = 3.dp) {
    Box(GlanceModifier.width(width).height(height).cornerRadius(2.dp).background(color)) {}
}

/** A small pill of text on a tinted chip. */
@Composable
internal fun Chip(
    text: String,
    color: ColorProvider,
    chip: Int,
    size: TextUnit = 11.sp,
    bold: Boolean = true,
    horizontalPad: Dp = 8.dp,
    verticalPad: Dp = 2.dp,
) {
    Box(GlanceModifier.background(ImageProvider(chip)).padding(horizontal = horizontalPad, vertical = verticalPad)) {
        WText(text, size, color, bold = bold)
    }
}

/** A friendly empty state: a line and a hint, centred. */
@Composable
internal fun EmptyState(title: String, hint: String, modifier: GlanceModifier = GlanceModifier, onClick: Action? = null) {
    Column(
        (if (onClick != null) modifier.clickable(onClick) else modifier).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WText(title, 14.sp, WColors.ink, medium = true, align = TextAlign.Center)
        WText(hint, 12.sp, WColors.faint, align = TextAlign.Center, maxLines = 2)
    }
}

// ------------------------------------------------------------ opening things

/** The sheet over the home screen, for [mode] on [id]. Each target gets its own URI, so the system never merges two of them. */
internal fun sheetAction(context: Context, mode: String, id: String? = null): Action =
    actionStartActivity(WidgetSheetActivity.intent(context, mode, id))

/** The app itself, on [open] (one of MainActivity.OPEN_*). */
internal fun appAction(context: Context, open: String? = null, id: String? = null): Action =
    actionStartActivity(
        Intent(context, MainActivity::class.java)
            .setData("assetboard://widget/app/${open ?: "home"}/${id.orEmpty()}".toUri())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply {
                if (open != null) putExtra(MainActivity.EXTRA_OPEN, open)
                if (id != null) putExtra(MainActivity.EXTRA_ID, id)
            },
    )

// ------------------------------------------------------------ redrawing

/**
 * Redraws, coalesced: a note autosaving while it is typed writes every second, and each of
 * those would otherwise push a new picture to the launcher. Ticks of the same widget within
 * [WINDOW_MS] become one.
 */
object WidgetRefresh {
    private const val WINDOW_MS = 350L
    private val jobs = ConcurrentHashMap<String, Job>()

    fun request(context: Context, scope: CoroutineScope, widget: () -> GlanceAppWidget) {
        val key = widget().javaClass.name
        val app = context.applicationContext
        jobs.put(key, scope.launch {
            delay(WINDOW_MS)
            runCatching { widget().updateAll(app) }
        })?.cancel()
    }

    /** Every widget at once: a restore, the day turning, the eye. */
    suspend fun all(context: Context) {
        for (w in listOf(TodoWidget(), NoteWidget(), CountdownWidget(), NetWorthWidget())) runCatching { w.updateAll(context) }
    }
}

/**
 * Rows ticked or unticked on the home screen whose write has not landed yet, with the state they
 * are drawn in meanwhile: the circle answers the tap before the database does. In memory only; a
 * process that dies with a write in flight redraws from the database.
 */
object PendingTicks {
    private val _shown = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val shown: StateFlow<Map<String, Boolean>> = _shown.asStateFlow()

    fun put(id: String, done: Boolean) = _shown.update { it + (id to done) }
    fun remove(id: String) = _shown.update { it - id }
}
