package com.assetboard.widget

import android.content.Context
import androidx.compose.runtime.Composable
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
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.TextAlign
import com.assetboard.AssetBoardApp
import com.assetboard.R
import com.assetboard.WidgetSheetActivity
import com.assetboard.data.Countdown
import com.assetboard.domain.AppClock
import com.assetboard.domain.CountdownState
import com.assetboard.domain.Countdowns
import java.time.LocalDate
import kotlin.math.abs

/**
 * Modern Bento countdown widget: clean warm-parchment glass with a sculptural hero counter,
 * shared progress visualization ([Countdowns.progress]), and Bento rows for additional dates.
 * Tapping any countdown edits it over the home screen without leaving the launcher.
 */
class CountdownWidget : GlanceAppWidget() {
    override val sizeMode = responsive(
        110 to 110, 160 to 160, 160 to 220, 160 to 300, 250 to 110, 250 to 160, 250 to 220, 250 to 300,
        290 to 160, 290 to 220, 290 to 300, 420 to 200, 420 to 300, 420 to 400,
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as AssetBoardApp
        val initialSession = app.sessionGeneration.value
        val initial = runCatching { app.container.countdowns.all() }.getOrDefault(emptyList())
        provideContent {
            val currentContext = LocalContext.current
            val session by (currentContext.applicationContext as AssetBoardApp).sessionGeneration.collectAsState()
            val container = remember(session) { currentContext.container }
            val live by remember(container) { container.countdowns.observe() }.collectAsState(
                if (session == initialSession) initial else emptyList(),
            )
            val today = AppClock.today()
            CountdownContent(live, today = today)
        }
    }

    companion object {
        suspend fun refresh(context: Context) {
            runCatching { CountdownWidget().updateAll(context) }
        }
    }
}

@Composable
internal fun CountdownContent(
    items: List<Countdown>,
    today: LocalDate = AppClock.today(),
) {
    val context = LocalContext.current
    val size = LocalSize.current
    val states = Countdowns.ordered(items, today)
    val add = sheetAction(context, WidgetSheetActivity.COUNTDOWN_ADD)
    val rest = states.drop(1)

    WidgetFrame(background = R.drawable.widget_glass_warm, padding = 12.dp) {
        when {
            // Wide split Bento: featured hero pane on the left, scrollable Bento rows on the right.
            rest.isNotEmpty() && size.width >= 250.dp -> Row(GlanceModifier.fillMaxSize()) {
                val heroW = (size.width * 0.44f).coerceIn(132.dp, 200.dp)
                Hero(
                    s = states.first(),
                    today = today,
                    width = heroW,
                    height = size.height - 24.dp,
                    add = null,
                    framed = true,
                    modifier = GlanceModifier.width(heroW).fillMaxHeight(),
                )
                Spacer(GlanceModifier.width(10.dp))
                Column(GlanceModifier.defaultWeight().fillMaxHeight()) {
                    Row(GlanceModifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            GlanceModifier.defaultWeight().clickable(sheetAction(context, WidgetSheetActivity.COUNTDOWN_LIST)),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            WText("倒数日", 15.sp, WColors.ink, bold = true)
                            Spacer(GlanceModifier.width(6.dp))
                            Chip("${states.size}", WColors.flame, R.drawable.widget_chip_flame, size = 11.sp, horizontalPad = 6.dp, verticalPad = 1.dp)
                        }
                        RoundButton(R.drawable.ic_w_add, "添加倒数日", R.drawable.widget_btn_flame, add, size = 26.dp, iconSize = 14.dp)
                    }
                    Rows(rest, today)
                }
            }
            // Tall stacked Bento: featured hero pane on top, remaining dates underneath.
            rest.isNotEmpty() && size.height >= 290.dp -> Column(GlanceModifier.fillMaxSize()) {
                val heroH = (size.height * 0.46f).coerceIn(138.dp, 206.dp)
                Hero(
                    s = states.first(),
                    today = today,
                    width = size.width - 24.dp,
                    height = heroH,
                    add = add,
                    framed = true,
                    modifier = GlanceModifier.fillMaxWidth().height(heroH),
                )
                Spacer(GlanceModifier.height(8.dp))
                Rows(rest, today)
            }
            else -> Hero(
                s = states.firstOrNull(),
                today = today,
                width = size.width - 24.dp,
                height = size.height - 24.dp,
                add = add.takeIf { size.width >= 155.dp },
                framed = false,
                modifier = GlanceModifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun Rows(rest: List<CountdownState>, today: LocalDate) {
    LazyColumn(GlanceModifier.fillMaxSize()) {
        items(rest.take(20), itemId = { it.countdown.id.hashCode().toLong() and 0x7FFFFFFFL }) { s ->
            Box(GlanceModifier.padding(bottom = 6.dp)) { CountdownRow(s, today) }
        }
    }
}

/**
 * Clean sculptural countdown card: pill tag + crisp title, large tabular count with optional
 * progress ring or sleek linear progress track, and date subtitle at the foot.
 */
@Composable
private fun Hero(
    s: CountdownState?,
    today: LocalDate,
    width: Dp,
    height: Dp,
    add: Action?,
    framed: Boolean,
    modifier: GlanceModifier,
) {
    val context = LocalContext.current
    val fs = context.fontScale
    val open = if (s == null) sheetAction(context, WidgetSheetActivity.COUNTDOWN_ADD)
        else sheetAction(context, WidgetSheetActivity.COUNTDOWN_EDIT, s.countdown.id)
    val big = height >= 140.dp
    val huge = height >= 240.dp && width >= 200.dp
    val wideSolo = !framed && width >= 240.dp && height >= 120.dp
    val titleSp = if (huge) 17f else if (big) 14.5f else 13f
    val dateSp = if (huge) 12.5f else 11f
    val pad = if (framed) 10.dp else 2.dp
    val bodyW = (width - pad * 2).coerceAtLeast(84.dp)
    val topBarH = if (big || add != null) 26.dp else 20.dp
    val titleH = lineDp(titleSp, fs) + 4.dp
    val dateH = if (s != null) lineDp(dateSp, fs) + 12.dp else 0.dp
    val area = (height - pad * 2 - topBarH - titleH - dateH - 6.dp).coerceAtLeast(36.dp)
    val maxSp = if (huge) (area.value * 0.56f).coerceIn(56f, 92f) else if (big) 56f else 42f
    val progress = s?.let { Countdowns.progress(it, today) } ?: 0f

    val containerMod = if (framed) {
        modifier.cornerRadius(16.dp).background(ImageProvider(R.drawable.widget_tile_warm)).clickable(open).padding(pad)
    } else {
        modifier.clickable(open).padding(pad)
    }

    Column(containerMod) {
        // Top tag + subtle add button
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val tagText = when {
                s == null -> "倒数日"
                s.isToday -> "就是今天"
                s.countdown.pinned -> "置顶"
                s.countdown.yearly -> "纪念日"
                s.passed -> "已过"
                else -> "倒数日"
            }
            val tagChip = if (s != null && s.passed) R.drawable.widget_chip_muted else R.drawable.widget_chip_flame
            val tagColor = if (s != null && s.passed) WColors.muted else WColors.flame
            Chip(tagText, tagColor, tagChip, size = 11.sp, horizontalPad = 7.dp, verticalPad = 1.5.dp)
            Spacer(GlanceModifier.defaultWeight())
            if (add != null) {
                RoundButton(
                    icon = R.drawable.ic_w_add,
                    description = "添加倒数日",
                    body = R.drawable.widget_btn_soft,
                    onClick = add,
                    size = 26.dp,
                    iconSize = 14.dp,
                    tint = WColors.ink,
                )
            }
        }
        Spacer(GlanceModifier.height(if (big) 6.dp else 4.dp))

        // Title
        if (s != null) {
            WText(
                s.countdown.title,
                titleSp.sp,
                WColors.ink,
                bold = true,
                maxLines = 1,
                modifier = GlanceModifier.fillMaxWidth(),
            )
        }

        // Main counter area (paired with a high-DPI progress ring when solo card is wide)
        Row(
            GlanceModifier.fillMaxWidth().defaultWeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                GlanceModifier.defaultWeight(),
                horizontalAlignment = if (wideSolo) Alignment.Start else Alignment.CenterHorizontally,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when {
                    s == null -> {
                        WText("倒数日", 15.sp, WColors.ink, bold = true, align = TextAlign.Center)
                        Spacer(GlanceModifier.height(2.dp))
                        WText("记下第一个日子", 12.sp, WColors.muted, align = TextAlign.Center)
                    }
                    s.isToday -> {
                        WText(
                            "就是今天",
                            fitSp("就是今天", bodyW, area, if (huge) 36f else 28f, fs, min = 18f).sp,
                            WColors.flame,
                            bold = true,
                        )
                    }
                    else -> {
                        val ringReserve = if (wideSolo) 72.dp else 0.dp
                        val countW = (bodyW - ringReserve).coerceAtLeast(72.dp)
                        val n = abs(s.days).toString()
                        val sides = { side: Float -> ((side * fs * 2 + 6) + (side * fs + 4)).dp }
                        val first = fitSp(n, countW - sides(11f), area, maxSp, fs, min = 18f)
                        val sideSp = (first * 0.24f).coerceIn(11f, 15f)
                        val numSp = fitSp(n, (countW - sides(sideSp)) * 0.92f, area, maxSp, fs, min = 18f)
                        val lift = (numSp * 0.14f).dp
                        Row(verticalAlignment = Alignment.Bottom) {
                            WText(s.lead, sideSp.sp, WColors.muted, modifier = GlanceModifier.padding(end = 4.dp, bottom = lift))
                            WText(n, numSp.sp, if (s.passed) WColors.muted else WColors.ink, bold = true)
                            WText("天", (sideSp + 1).sp, if (s.passed) WColors.muted else WColors.flame, bold = true, modifier = GlanceModifier.padding(start = 3.dp, bottom = lift))
                        }
                    }
                }
            }
            if (wideSolo && s != null) {
                val ringSize = (area.coerceIn(48.dp, 68.dp))
                val ringBmp = remember(progress, ringSize) { progressRingBitmap(context, progress, ringSize, strokeDp = 5.dp) }
                Box(GlanceModifier.size(ringSize), contentAlignment = Alignment.Center) {
                    Image(
                        ImageProvider(ringBmp),
                        contentDescription = null,
                        modifier = GlanceModifier.fillMaxSize(),
                        colorFilter = ColorFilter.tint(if (s.passed) WColors.muted else WColors.flame),
                    )
                    WText(
                        "${(progress * 100).toInt()}%",
                        11.sp,
                        if (s.passed) WColors.muted else WColors.flame,
                        bold = true,
                    )
                }
            }
        }

        // Bottom progress track + date subtitle
        if (s != null) {
            if (!wideSolo) {
                LinearProgressIndicator(
                    progress = progress,
                    modifier = GlanceModifier.fillMaxWidth().height(3.dp).cornerRadius(2.dp),
                    color = if (s.passed) WColors.muted else WColors.flame,
                    backgroundColor = WColors.flameSoft,
                )
                Spacer(GlanceModifier.height(5.dp))
            }
            WText(
                Countdowns.subtitle(s, today),
                dateSp.sp,
                WColors.faint,
                align = if (wideSolo) TextAlign.Start else TextAlign.Center,
                modifier = GlanceModifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CountdownRow(s: CountdownState, today: LocalDate) {
    val context = LocalContext.current
    val barColor = when {
        s.isToday -> WColors.flame
        s.passed -> WColors.faint
        else -> WColors.brass
    }
    Row(
        GlanceModifier
            .fillMaxWidth()
            .cornerRadius(R.dimen.widget_card_radius)
            .background(ImageProvider(R.drawable.widget_tile))
            .clickable(sheetAction(context, WidgetSheetActivity.COUNTDOWN_EDIT, s.countdown.id))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AccentBar(barColor, height = 24.dp)
        Spacer(GlanceModifier.width(8.dp))
        Column(GlanceModifier.defaultWeight()) {
            WText(s.countdown.title, 13.sp, WColors.ink, medium = true)
            WText(Countdowns.subtitle(s, today), 11.sp, WColors.faint)
        }
        Spacer(GlanceModifier.width(6.dp))
        when {
            s.isToday -> Chip("今天", WColors.flame, R.drawable.widget_chip_flame, size = 11.sp)
            s.passed -> Chip("已 ${-s.days} 天", WColors.muted, R.drawable.widget_chip_muted, size = 11.sp, bold = false)
            else -> Row(verticalAlignment = Alignment.Bottom) {
                WText("${s.days}", 16.sp, WColors.flame, bold = true)
                WText("天", 11.sp, WColors.muted, modifier = GlanceModifier.padding(start = 2.dp, bottom = 1.dp))
            }
        }
    }
}

class CountdownWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CountdownWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetDay.schedule(context)
    }
}
