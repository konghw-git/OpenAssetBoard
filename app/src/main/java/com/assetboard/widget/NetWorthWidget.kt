package com.assetboard.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.compose.runtime.Composable
import androidx.core.graphics.createBitmap
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import com.assetboard.AssetBoardApp
import com.assetboard.MainActivity
import com.assetboard.R
import com.assetboard.domain.AppClock
import com.assetboard.domain.CurrencyUnit
import com.assetboard.domain.Dates
import com.assetboard.domain.LedgerData
import com.assetboard.domain.Money
import com.assetboard.domain.NetWorthTrend
import com.assetboard.ui.components.MASKED
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Home-screen asset overview aligned with the in-app macOS clear frosted glass hero card:
 * net worth, change pill since last stocktake, smooth monotone trend curve, assets/debts Bento
 * cells, group breakdown bars, goal progress, and high-contrast obsidian/snow stocktake button.
 */
class NetWorthWidget : GlanceAppWidget() {
    override val sizeMode = responsive(
        110 to 110, 160 to 160, 160 to 300, 250 to 110, 250 to 160, 250 to 210, 250 to 260, 250 to 320,
        290 to 110, 290 to 160, 290 to 210, 290 to 260, 290 to 320, 420 to 200, 420 to 320,
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as AssetBoardApp
        val initialSession = app.sessionGeneration.value
        val initial = runCatching { app.container.repository.loadOnce() }.getOrNull()
        val initialGoal = runCatching { app.container.goal.observe().first() }.getOrNull()
        provideContent {
            val currentContext = LocalContext.current
            val session by (currentContext.applicationContext as AssetBoardApp).sessionGeneration.collectAsState()
            val container = remember(session) { currentContext.container }
            val live by container.repository.ledger.collectAsState()
            val hide by container.settings.hideAmounts.collectAsState()
            val upIsRed by container.settings.upIsRed.collectAsState()
            val currency by container.settings.currency.collectAsState()
            val goal by remember(container) { container.goal.observe() }.collectAsState(
                if (session == initialSession) initialGoal else null,
            )
            val today = AppClock.today()
            val ledger = live ?: initial.takeIf { session == initialSession }
            if (ledger == null) {
                WidgetFrame(background = R.drawable.widget_aurora) { EmptyState("资产看板", "正在读取…") }
            } else {
                AssetContent(
                    b = remember(ledger, goal, today) { Board.of(ledger, goal, today) },
                    hide = hide,
                    upIsRed = upIsRed,
                    currencySymbol = currency.symbol,
                    today = today,
                )
            }
        }
    }

    companion object {
        suspend fun refresh(context: Context) {
            runCatching { NetWorthWidget().updateAll(context) }
        }
    }
}

/** What the widget shows, worked out from the ledger once per drawing. */
internal data class Board(
    val netWorth: Long,
    val assets: Long,
    /** Positive. */
    val debts: Long,
    /** Since the prior-day closing stocktake (or live intra-day delta before any prior day exists); null without one. */
    val change: Long?,
    val lastStocktakeAt: Long?,
    /** Net worth at each stocktake, oldest first, ending with current net worth without duplicating today's point. */
    val line: List<Long>,
    /** The groups' current totals (debts positive) with their index for colour, largest first. */
    val groups: List<Triple<String, Long, Int>>,
    val goal: Long?,
    /** Groups ordered by their original [com.assetboard.data.AccountGroup.sortOrder], used when amounts are masked. */
    val naturalGroups: List<Triple<String, Long, Int>> = groups.sortedBy { it.third },
    val changeLabel: String = "较上次盘点",
    val zeroChangeText: String = "与上次盘点持平",
) {
    companion object {
        fun of(l: LedgerData, goal: Long?, today: LocalDate = AppClock.today()): Board {
            val t = l.currentTotals()
            val series = l.netWorthSeries()
            val byGroup = mutableMapOf<String, Long>()
            for (a in l.countedAccounts()) byGroup[a.groupId] = (byGroup[a.groupId] ?: 0L) + l.toDisplay(a.id, l.currentBalance(a.id))
            val natural = l.groups
                .sortedBy { it.sortOrder }
                .mapIndexedNotNull { idx, g ->
                    val paletteIndex = l.groups.indexOf(g).takeIf { it >= 0 } ?: idx
                    byGroup[g.id]?.takeIf { it != 0L }?.let { Triple(g.name, it, paletteIndex) }
                }
            val groups = natural.sortedByDescending { abs(it.second) }

            val priorComparison = NetWorthTrend.liveComparisons(l).firstOrNull()
            val liveIntraDay = if (priorComparison == null) NetWorthTrend.liveChange(l)?.takeIf { it.effect != 0L } else null
            val change = priorComparison?.effect ?: liveIntraDay?.effect
            val exactYesterday = priorComparison?.exactAnchor == true
            val changeLabel = if (exactYesterday) "较昨日" else "较上次盘点"
            val zeroChangeText = if (exactYesterday) "与昨日盘点持平" else "与上次盘点持平"

            val lastPoint = series.lastOrNull()
            val sameAsTodayPoint = lastPoint != null &&
                Dates.localDate(lastPoint.snapshot.at) == today &&
                lastPoint.netWorth == t.netWorth
            val line = if (sameAsTodayPoint) {
                series.takeLast(24).map { it.netWorth }
            } else {
                series.takeLast(23).map { it.netWorth } + t.netWorth
            }
            return Board(
                netWorth = t.netWorth,
                assets = t.assets,
                debts = -t.liabilities,
                change = change,
                lastStocktakeAt = lastPoint?.snapshot?.at,
                line = line,
                groups = groups,
                goal = goal,
                naturalGroups = natural,
                changeLabel = changeLabel,
                zeroChangeText = zeroChangeText,
            )
        }
    }
}

@Composable
internal fun AssetContent(
    b: Board,
    hide: Boolean,
    upIsRed: Boolean,
    currencySymbol: String = CurrencyUnit.CNY.symbol,
    @Suppress("UNUSED_PARAMETER") today: LocalDate = AppClock.today(),
) {
    val context = LocalContext.current
    val size = LocalSize.current
    val fs = context.fontScale
    val wide = size.width >= 250.dp
    val pad = if (wide) 14.dp else 12.dp
    val innerW = size.width - pad * 2
    val avail = size.height - pad * 2
    val amount: (String) -> String = { if (hide) MASKED else it }
    val chartable = b.line.size >= 2 && !hide
    val hasGoal = b.goal != null && b.goal > 0
    val chart: @Composable (Dp, Dp, GlanceModifier) -> Unit = { w, h, modifier ->
        val density = context.resources.displayMetrics.density
        val trend = remember(b.line, w, h, density) { ImageProvider(sparkline(context, b.line, w, h)) }
        Image(
            trend, "净资产走势", modifier,
            contentScale = ContentScale.FillBounds,
            colorFilter = ColorFilter.tint(WColors.auroraAccent),
        )
    }

    val labelH = 24.dp
    val changeH = lineDp(11f, fs) + 6.dp
    val goalH = lineDp(10f, fs) + 8.dp
    val footerH = if (wide) maxOf(14.dp + lineDp(12f, fs), lineDp(11f, fs) + lineDp(10f, fs) + 4.dp)
        else maxOf(34.dp, lineDp(10f, fs) + lineDp(11f, fs))
    val rowH = lineDp(11f, fs) + 8.dp
    val symbolWidth = (15f * fs * ems(currencySymbol).coerceAtLeast(0.62f)).dp + 2.dp

    val tallFig = figure(b.netWorth, hide, innerW - symbolWidth, 200.dp, if (wide) 32f else 26f, fs)
    val tallFixed = labelH + lineDp(tallFig.second, fs, latin = true) + (if (b.change != null) changeH else 0.dp) + 10.dp +
        (if (hasGoal) goalH else 0.dp) + footerH + 8.dp
    val space = avail - tallFixed
    val tall = space >= (if (chartable) 72.dp + (if (b.groups.size >= 2) rowH * 2 + 12.dp else 0.dp) else rowH * 2 + 12.dp)

    WidgetFrame(background = R.drawable.widget_aurora, padding = pad, onClick = appAction(context, MainActivity.OPEN_ASSETS)) {
        when {
            size.height < 150.dp -> {
                val pillW = if (wide) (44f + 24f * fs).dp else 34.dp
                val lastLine = lineDp(10f, fs)
                val withLast = avail - labelH - lastLine >= lineDp(20f, fs, latin = true)
                val figFor = { sparkW: Dp ->
                    figure(
                        b.netWorth, hide,
                        innerW - symbolWidth - pillW - (if (sparkW > 0.dp) sparkW + 16.dp else 8.dp),
                        avail - labelH - (if (withLast) lastLine else 0.dp),
                        if (wide) 28f else 24f, fs,
                    )
                }
                var sparkW = if (wide && chartable) minOf(innerW * 0.28f, 120.dp) else 0.dp
                var fig = figFor(sparkW)
                if (sparkW > 0.dp && fig.first != figFor(0.dp).first) {
                    sparkW = 0.dp
                    fig = figFor(0.dp)
                }
                Row(GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
                    Column(GlanceModifier.defaultWeight()) {
                        Header(b, hide, upIsRed, currencySymbol, fig, showChange = false, wide = wide)
                        if (withLast) WText(b.lastStocktakeAt?.let { "上次盘点 " + Dates.relative(it) } ?: "还没有盘点", 10.sp, WColors.auroraMuted)
                    }
                    if (sparkW > 0.dp) {
                        val sparkH = minOf(40.dp, avail - 8.dp)
                        chart(sparkW, sparkH, GlanceModifier.width(sparkW).height(sparkH).padding(horizontal = 8.dp))
                    }
                    StocktakeButton(wide)
                }
            }
            tall -> {
                val rows = (((space - (if (chartable) 72.dp else 0.dp) - 12.dp) / rowH).toInt()).coerceIn(0, minOf(5, b.groups.size))
                Column { Header(b, hide, upIsRed, currencySymbol, tallFig, showChange = b.change != null, wide = wide) }
                Spacer(GlanceModifier.height(8.dp))
                if (chartable) {
                    Box(
                        GlanceModifier
                            .fillMaxWidth()
                            .defaultWeight()
                            .cornerRadius(R.dimen.widget_subcard_radius)
                            .background(ImageProvider(R.drawable.widget_tile_tinted))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        chart(innerW - 20.dp, (space - (if (rows > 0) rowH * rows + 24.dp else 16.dp)).coerceAtLeast(44.dp), GlanceModifier.fillMaxWidth().defaultWeight())
                    }
                }
                if (rows > 0) {
                    Spacer(GlanceModifier.height(8.dp))
                    Groups(b, rows, wide, fs, hide, amount)
                }
                Spacer(GlanceModifier.height(6.dp))
                if (!chartable) Spacer(GlanceModifier.defaultWeight())
                if (hasGoal) Goal(b, hide, amount)
                Footer(b, wide, amount)
            }
            else -> {
                var rest = avail - labelH - footerH
                val showChange = b.change != null && rest - changeH >= lineDp(20f, fs, latin = true)
                if (showChange) rest -= changeH
                val showGoal = wide && hasGoal && rest - goalH >= lineDp(20f, fs, latin = true)
                if (showGoal) rest -= goalH
                val sparkW = if (wide && chartable) minOf(innerW * 0.34f, 156.dp) else 0.dp
                val fig = figure(b.netWorth, hide, innerW - symbolWidth - (if (sparkW > 0.dp) sparkW + 8.dp else 0.dp), rest, if (wide) 29f else 24f, fs)
                val left = rest - lineDp(fig.second, fs, latin = true)
                val rows = ((left - 12.dp) / rowH).toInt().coerceIn(0, minOf(4, b.groups.size))
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Column(GlanceModifier.defaultWeight()) { Header(b, hide, upIsRed, currencySymbol, fig, showChange, wide) }
                    if (sparkW > 0.dp) {
                        val sparkH = minOf(46.dp, labelH + lineDp(fig.second, fs, latin = true) - 2.dp)
                        chart(sparkW, sparkH, GlanceModifier.width(sparkW).height(sparkH))
                    }
                }
                Spacer(GlanceModifier.defaultWeight())
                if (rows > 0) {
                    Groups(b, rows, wide, fs, hide, amount)
                    Spacer(GlanceModifier.defaultWeight())
                }
                if (showGoal) Goal(b, hide, amount)
                Footer(b, wide, amount)
            }
        }
    }
}

/** The figure's text and size for [width] by [height]: in full while its width allows it large, else in 万. */
private fun figure(cents: Long, hide: Boolean, width: Dp, height: Dp, max: Float, fs: Float): Pair<String, Float> {
    if (hide) return MASKED to fitSp(MASKED, width, height, max, fs)
    val full = Money.format(cents)
    val short = Money.short(cents)
    val text = if (widthSp(full, width, fs) >= max * 0.75f || short == full) full else short
    return text to fitSp(text, width, height, max, fs)
}

/** 净资产 label + privacy eye + big figure + crisp change pill. */
@Composable
private fun Header(
    b: Board,
    hide: Boolean,
    upIsRed: Boolean,
    currencySymbol: String,
    fig: Pair<String, Float>,
    showChange: Boolean,
    wide: Boolean,
) {
    val gain = if (upIsRed) WColors.gainRed else WColors.gainGreen
    val loss = if (upIsRed) WColors.gainGreen else WColors.gainRed
    Row(verticalAlignment = Alignment.CenterVertically) {
        WText("净资产", 12.sp, WColors.auroraMuted, medium = true)
        Box(
            GlanceModifier.padding(start = 4.dp).size(24.dp).cornerRadius(12.dp).clickable(actionRunCallback<ToggleHideAction>()),
            contentAlignment = Alignment.Center,
        ) {
            WIcon(if (hide) R.drawable.ic_w_eye_off else R.drawable.ic_w_eye, WColors.auroraMuted, 14.dp, description = if (hide) "显示金额" else "隐藏金额")
        }
    }
    Row(verticalAlignment = Alignment.Bottom) {
        WText(currencySymbol, 15.sp, WColors.auroraAccent, bold = true, modifier = GlanceModifier.padding(bottom = (fig.second * 0.12f).dp, end = 2.dp))
        WText(fig.first, fig.second.sp, WColors.auroraFigure, bold = true)
    }
    val c = b.change
    if (showChange && c != null) {
        Spacer(GlanceModifier.height(2.dp))
        val color = if (hide || c == 0L) WColors.auroraMuted else if (c > 0) gain else loss
        val chipBg = when {
            hide || c == 0L -> R.drawable.widget_chip_muted
            (c > 0 && upIsRed) || (c < 0 && !upIsRed) -> R.drawable.widget_chip_alert
            else -> R.drawable.widget_chip_primary
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                GlanceModifier.background(ImageProvider(chipBg)).padding(horizontal = 7.dp, vertical = 1.5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!hide && c != 0L) {
                    WIcon(if (c > 0) R.drawable.ic_w_trend_up else R.drawable.ic_w_trend_down, color, 11.dp, GlanceModifier.padding(end = 3.dp))
                }
                WText(
                    when {
                        hide -> MASKED
                        c == 0L -> b.zeroChangeText
                        else -> Money.format(c, signed = true)
                    },
                    11.sp, color, bold = c != 0L && !hide,
                )
            }
            if (wide && c != 0L && !hide) WText(" ${b.changeLabel}", 10.sp, WColors.auroraMuted)
        }
    }
}

@Composable
private fun Goal(b: Board, hide: Boolean, amount: (String) -> String) {
    val goal = b.goal ?: return
    val p = if (hide) 0f else (b.netWorth.toDouble() / goal).coerceIn(0.0, 1.0).toFloat()
    Row(GlanceModifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        WText("目标 ${amount(Money.short(goal))}", 10.sp, WColors.auroraMuted, modifier = GlanceModifier.padding(end = 8.dp))
        LinearProgressIndicator(
            progress = p,
            modifier = GlanceModifier.defaultWeight().height(4.dp).cornerRadius(2.dp),
            color = WColors.auroraAccent,
            backgroundColor = WColors.auroraTrack,
        )
        WText(" " + amount("${(p * 100).toInt()}%"), 10.sp, WColors.auroraAccent, bold = true)
    }
}

/** Assets & debts Bento chips paired with the high-contrast stocktake capsule. */
@Composable
private fun Footer(b: Board, wide: Boolean, amount: (String) -> String) {
    val last = b.lastStocktakeAt?.let { Dates.relative(it) }
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (wide) {
            Row(
                GlanceModifier
                    .defaultWeight()
                    .cornerRadius(R.dimen.widget_subcard_radius)
                    .background(ImageProvider(R.drawable.widget_tile_tinted))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(GlanceModifier.defaultWeight()) {
                    WText("资产 ${amount(Money.short(b.assets))} · 负债 ${amount(Money.short(b.debts))}", 10.5.sp, WColors.auroraInk, medium = true)
                    WText(last?.let { "上次盘点 $it" } ?: "还没有盘点", 9.5.sp, WColors.auroraMuted)
                }
            }
            Spacer(GlanceModifier.width(8.dp))
        } else {
            Column(GlanceModifier.defaultWeight()) {
                WText(if (last == null) "还没有" else "上次盘点", 10.sp, WColors.auroraMuted)
                WText(last ?: "盘点过", 11.sp, WColors.auroraInk, medium = true)
            }
        }
        StocktakeButton(wide)
    }
}

/** High-contrast obsidian/snow stocktake pill (or round button when narrow), matching the in-app hero card. */
@Composable
private fun StocktakeButton(wide: Boolean) {
    val stocktake = appAction(LocalContext.current, MainActivity.OPEN_STOCKTAKE)
    if (wide) {
        Row(
            GlanceModifier.background(ImageProvider(R.drawable.widget_btn_ink)).cornerRadius(16.dp)
                .clickable(stocktake).padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WIcon(R.drawable.ic_w_stocktake, WColors.onInkBtn, 13.dp, GlanceModifier.padding(end = 4.dp))
            WText("盘点", 11.5.sp, WColors.onInkBtn, bold = true)
        }
    } else {
        RoundButton(R.drawable.ic_w_stocktake, "盘点", R.drawable.widget_btn_ink, stocktake, size = 34.dp, iconSize = 16.dp, tint = WColors.onInkBtn)
    }
}

/** The first [rows] groups inside a clean Bento container; masked mode keeps natural sortOrder and 0f bars. */
@Composable
private fun Groups(b: Board, rows: Int, wide: Boolean, fs: Float, hide: Boolean, amount: (String) -> String) {
    val shownGroups = if (hide) b.naturalGroups else b.groups
    val total = shownGroups.sumOf { abs(it.second) }.coerceAtLeast(1)
    val nameW = (11f * fs * 4 + 6).dp.coerceIn(56.dp, 84.dp)
    val valueW = (11f * fs * 5 + 10).dp.coerceIn(60.dp, 90.dp)
    Column(
        GlanceModifier
            .fillMaxWidth()
            .cornerRadius(R.dimen.widget_subcard_radius)
            .background(ImageProvider(R.drawable.widget_tile_tinted))
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        for ((name, value, index) in shownGroups.take(rows)) {
            Row(GlanceModifier.fillMaxWidth().padding(vertical = 2.5.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(GlanceModifier.size(6.dp).cornerRadius(3.dp).background(WColors.group(index))) {}
                Spacer(GlanceModifier.width(6.dp))
                if (wide) {
                    WText(name, 11.sp, WColors.auroraInk, medium = true, modifier = GlanceModifier.width(nameW))
                    LinearProgressIndicator(
                        if (hide) 0f else (abs(value).toDouble() / total).toFloat(),
                        GlanceModifier.defaultWeight().height(5.dp).cornerRadius(3.dp),
                        color = WColors.group(index),
                        backgroundColor = WColors.auroraTrack,
                    )
                    WText(amount(Money.short(value)), 11.sp, WColors.auroraMuted, modifier = GlanceModifier.width(valueW).padding(start = 8.dp))
                } else {
                    WText(name, 11.sp, WColors.auroraInk, medium = true, modifier = GlanceModifier.defaultWeight())
                    WText(amount(Money.short(value)), 11.sp, WColors.auroraMuted)
                }
            }
        }
    }
}

/**
 * Smooth monotone trend curve rendered as an ALPHA_8 mask with a subtle baseline rule, soft
 * gradient area wash, and a glowing terminal dot.
 */
internal fun sparkline(context: Context, values: List<Long>, width: Dp, height: Dp): Bitmap {
    val wDp = width.value.coerceAtLeast(1f)
    val hDp = height.value.coerceAtLeast(1f)
    val density = minOf(context.resources.displayMetrics.density, 900f / wDp, 900f / hDp)
    val w = (wDp * density).toInt().coerceAtLeast(2)
    val h = (hDp * density).toInt().coerceAtLeast(2)
    val bmp = createBitmap(w, h, Bitmap.Config.ALPHA_8)
    val c = Canvas(bmp)
    val min = values.min()
    val max = values.max()
    val span = (max - min).toDouble().takeIf { it > 0 } ?: 1.0
    val pad = 5f * density
    val usable = h - 2 * pad
    val n = values.size
    val xs = FloatArray(n) { pad + (w - 2 * pad) * it / (n - 1).toFloat() }
    val ys = FloatArray(n) { if (max == min) h / 2f else (pad + usable * (1 - ((values[it] - min) / span))).toFloat() }

    // Subtle mid reference dashed line
    c.drawLine(
        pad, h / 2f, w - pad, h / 2f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.8f * density
            color = 0x24FFFFFF
            pathEffect = DashPathEffect(floatArrayOf(3f * density, 3f * density), 0f)
        },
    )

    val d = FloatArray(n - 1) { (ys[it + 1] - ys[it]) / (xs[it + 1] - xs[it]) }
    val m = FloatArray(n) { i ->
        when (i) {
            0 -> d[0]
            n - 1 -> d[n - 2]
            else -> if (d[i - 1] * d[i] <= 0f) 0f else (d[i - 1] + d[i]) / 2
        }
    }
    for (i in 0 until n - 1) {
        if (d[i] == 0f) {
            m[i] = 0f; m[i + 1] = 0f
        } else {
            val a = m[i] / d[i]
            val b = m[i + 1] / d[i]
            val s = a * a + b * b
            if (s > 9f) {
                val t = 3f / sqrt(s)
                m[i] = t * a * d[i]; m[i + 1] = t * b * d[i]
            }
        }
    }
    val line = Path().apply {
        moveTo(xs[0], ys[0])
        for (i in 0 until n - 1) {
            val dx = (xs[i + 1] - xs[i]) / 3
            cubicTo(xs[i] + dx, ys[i] + m[i] * dx, xs[i + 1] - dx, ys[i + 1] - m[i + 1] * dx, xs[i + 1], ys[i + 1])
        }
    }
    val fill = Path(line).apply {
        lineTo(xs[n - 1], h.toFloat())
        lineTo(xs[0], h.toFloat())
        close()
    }
    c.drawPath(fill, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 0f, 0f, h.toFloat(), 0x48FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
    })
    c.drawPath(line, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = 0xFFFFFFFF.toInt()
    })
    c.drawCircle(xs[n - 1], ys[n - 1], 5f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x45FFFFFF })
    c.drawCircle(xs[n - 1], ys[n - 1], 2.7f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() })
    return bmp
}

/** The eye on the widget: the same switch as the overview's, updating every placed widget instance. */
class ToggleHideAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val settings = context.container.settings
        settings.setBool(settings.hideAmounts, !settings.hideAmounts.value)
        runCatching { NetWorthWidget().updateAll(context) }
    }
}

class NetWorthWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NetWorthWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetDay.schedule(context)
    }
}
