package com.assetboard.ui.diary

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.assetboard.domain.AppClock
import com.assetboard.domain.Mood
import com.assetboard.domain.calendar.ChineseCalendar
import com.assetboard.domain.todo.Recurrence
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.EntrySearch
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.HeaderAction
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.auroraSurface
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.notes.SearchEntryReader
import com.assetboard.ui.notes.multiHighlight
import com.assetboard.ui.notes.multiSnippet
import com.assetboard.ui.notes.queryTerms
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import com.assetboard.ui.theme.OnAurora
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.YearMonth

/**
 * Month grid: days with text are filled in, today is ringed, 休 / 班 mark official days off and
 * make-up workdays. Swipe sideways to change month; the summary counts this month and the
 * current streak.
 */
@Composable
fun DiaryCalendarScreen(initial: String?, onBack: () -> Unit, onPick: (LocalDate) -> Unit) {
    val container = LocalContainer.current
    var month by rememberSaveable { mutableStateOf((initial?.let(LocalDate::parse) ?: AppClock.today()).withDayOfMonth(1).toString()) }
    val ym = YearMonth.from(LocalDate.parse(month))
    val today = AppClock.today()
    val written by remember(month) { container.diary.observeDatesWithText(ym.atDay(1), ym.atEndOfMonth()) }
        .collectAsStateWithLifecycle(emptyList())
    val moods by remember(month) { container.diary.observeMoods(ym.atDay(1), ym.atEndOfMonth()) }
        .collectAsStateWithLifecycle(emptyMap())
    val recent by remember(today) { container.diary.observeDatesWithText(today.minusDays(400), today) }
        .collectAsStateWithLifecycle(emptyList())
    val holidays by container.holidays.table.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme
    val writtenSet = written.toSet()
    val streak = remember(recent, today) { DiaryStreak.of(recent.toSet(), today) }
    // Months ahead show holidays and make-up workdays for planning; their days cannot be written yet.
    val lastMonth = YearMonth.from(today).plusMonths(MONTHS_AHEAD)
    val go: (Int) -> Unit = { delta ->
        val next = ym.plusMonths(delta.toLong())
        if (next <= lastMonth) month = next.atDay(1).toString()
    }

    GlassScaffold(
        topBar = {
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 8.dp, end = 14.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeaderAction(Icons.AutoMirrored.Filled.ArrowBack, "返回", onBack)
                Text(
                    "日记日历",
                    style = MaterialTheme.typography.titleLarge,
                    color = cs.onSurface,
                    modifier = Modifier.weight(1f).padding(start = 6.dp),
                )
                if (YearMonth.from(today) != ym) {
                    val backSource = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .heightIn(min = 48.dp)
                            .clickable(interactionSource = backSource, indication = null, role = Role.Button) {
                                month = today.withDayOfMonth(1).toString()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .height(34.dp)
                                .pressScale(backSource, 0.95f)
                                .clip(RoundedCornerShape(50))
                                .background(cs.primaryContainer)
                                .border(0.75.dp, cs.primary.copy(alpha = 0.35f), RoundedCornerShape(50))
                                .padding(horizontal = 13.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "回到本月",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onPrimaryContainer,
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Summary(written.size, ym, today, streak)
            SectionCard(
                Modifier.pointerInput(month) {
                    var total = 0f
                    detectHorizontalDragGestures(onDragStart = { total = 0f }, onDragEnd = {
                        if (total > 32.dp.toPx()) go(-1) else if (total < -32.dp.toPx()) go(1)
                    }) { _, dx -> total += dx }
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { go(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "上个月") }
                    AnimatedContent(ym, transitionSpec = {
                        val forward = targetState > initialState
                        (slideInHorizontally { if (forward) it / 3 else -it / 3 } + fadeIn()) togetherWith fadeOut()
                    }, label = "month", modifier = Modifier.weight(1f)) { m ->
                        Text(
                            "${m.year}年${m.monthValue}月",
                            style = MaterialTheme.typography.titleMedium.merge(NumberStyle),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    IconButton(onClick = { go(1) }, enabled = ym < lastMonth) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "下个月") }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    listOf("一", "二", "三", "四", "五", "六", "日").forEach {
                        Text(it, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                    }
                }
                AnimatedContent(ym, transitionSpec = {
                    val forward = targetState > initialState
                    (slideInHorizontally { if (forward) it else -it } + fadeIn()) togetherWith (slideOutHorizontally { if (forward) -it else it } + fadeOut())
                }, label = "grid") { m ->
                    Column {
                        val lead = m.atDay(1).dayOfWeek.value - 1
                        val cells = List(lead) { null } + (1..m.lengthOfMonth()).map { m.atDay(it) }
                        cells.chunked(7).forEach { week ->
                            Row(Modifier.fillMaxWidth()) {
                                week.forEach { d ->
                                    Box(Modifier.weight(1f).padding(2.dp)) {
                                        if (d != null) DayCell(d, d == today, d.toString() in writtenSet, holidays.mark(d), enabled = !d.isAfter(today), mood = Mood.of(moods[d.toString()])) { onPick(d) }
                                    }
                                }
                                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
            val legendShape = RoundedCornerShape(5.dp)
            Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(14.dp).clip(legendShape).background(cs.primary))
                Text("  写了日记", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                Spacer(Modifier.width(16.dp))
                Box(Modifier.size(14.dp).border(1.6.dp, cs.primary, legendShape))
                Text("  今天", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
    }
}

private const val MONTHS_AHEAD = 12L

/** This month counts the days so far, a past month all of its days, a future one none yet. */
@Composable
private fun Summary(count: Int, ym: YearMonth, today: LocalDate, streak: Int) {
    val current = YearMonth.from(today)
    val days = when {
        ym == current -> today.dayOfMonth
        ym > current -> 0
        else -> ym.lengthOfMonth()
    }
    val aurora = AppTheme.extra.aurora
    val shape = MaterialTheme.shapes.large
    OnAurora {
        val extra = AppTheme.extra
        Row(
            Modifier
                .fillMaxWidth()
                .auroraSurface(shape, aurora)
                .clip(shape)
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (days == 0) "${ym.monthValue}月" else "${ym.monthValue}月写了",
                    style = MaterialTheme.typography.labelMedium,
                    color = extra.onHeroMuted,
                )
                Spacer(Modifier.height(2.dp))
                if (days == 0) {
                    Text("还没到", style = MaterialTheme.typography.headlineMedium, color = extra.onHero, fontWeight = FontWeight.Bold)
                } else Row(verticalAlignment = Alignment.Bottom) {
                    AnimatedContent(count, transitionSpec = { (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) }, label = "count") {
                        Text(it.toString(), style = MaterialTheme.typography.headlineMedium.merge(NumberStyle), color = extra.onHero, fontWeight = FontWeight.Bold)
                    }
                    Text(" / $days 天", style = MaterialTheme.typography.bodyMedium.merge(NumberStyle), color = extra.onHeroMuted, modifier = Modifier.padding(bottom = 4.dp))
                }
            }
            Box(Modifier.width(1.dp).height(40.dp).background(extra.onHero.copy(alpha = 0.14f)))
            Column(Modifier.weight(1f).padding(start = 20.dp)) {
                Text("连续记录", style = MaterialTheme.typography.labelMedium, color = extra.onHeroMuted)
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(streak.toString(), style = MaterialTheme.typography.headlineMedium.merge(NumberStyle), color = extra.onHeroAccent, fontWeight = FontWeight.Bold)
                    Text(" 天", style = MaterialTheme.typography.bodyMedium, color = extra.onHeroMuted, modifier = Modifier.padding(bottom = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    d: LocalDate,
    isToday: Boolean,
    written: Boolean,
    mark: com.assetboard.domain.calendar.HolidayTable.DayMark?,
    enabled: Boolean,
    mood: Mood? = null,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val info = remember(d) { ChineseCalendar.info(d) }
    val specialLabel = remember(info) { info.festivals.firstOrNull() ?: info.solarTerm }
    val label = remember(d) { ChineseCalendar.cellLabel(d) }
    val festival = specialLabel != null || label.length > 2 || label.endsWith("节") || label == "除夕"
    val shape = RoundedCornerShape(12.dp)
    val fg = when {
        written -> cs.onPrimary
        enabled -> cs.onSurface
        else -> cs.outline
    }
    val writtenBrush = remember(cs.primary, dark) {
        if (dark) {
            Brush.verticalGradient(listOf(Color(0xFF7FD0B7), Color(0xFF59B398)))
        } else {
            Brush.verticalGradient(listOf(Color(0xFF247561), Color(0xFF174F41)))
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(if (written) writtenBrush else SolidColor(Color.Transparent))
            .then(if (isToday) Modifier.border(2.dp, if (written) cs.onPrimary.copy(alpha = 0.72f) else cs.primary, shape) else Modifier)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth()) {
            Text(
                d.dayOfMonth.toString(),
                modifier = Modifier.align(Alignment.Center),
                style = MaterialTheme.typography.titleMedium.merge(NumberStyle),
                color = fg,
                fontWeight = if (isToday || written) FontWeight.Bold else FontWeight.Medium,
            )
            mark?.let {
                Text(
                    if (it.isOffDay) "休" else "班",
                    modifier = Modifier.align(Alignment.TopEnd).padding(end = 2.dp),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (written) cs.onPrimary else if (it.isOffDay) AppTheme.extra.gain else cs.onSurfaceVariant,
                )
            }
        }
        // When a mood is recorded, keep both the mood emoji and any festival / solar-term micro-badge.
        if (mood != null) {
            val badge = specialLabel ?: label.takeIf { festival }
            if (badge != null) {
                Text(mood.emoji, fontSize = 11.5.sp, lineHeight = 13.sp, maxLines = 1)
                Text(
                    badge,
                    fontSize = 9.5.sp,
                    lineHeight = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    color = if (written) cs.onPrimary.copy(alpha = 0.90f) else cs.secondary,
                )
            } else {
                Text(mood.emoji, fontSize = 13.sp, maxLines = 1)
            }
        } else {
            Text(
                label,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                color = when {
                    written -> cs.onPrimary.copy(alpha = 0.86f)
                    festival -> cs.secondary
                    else -> cs.onSurfaceVariant
                },
            )
        }
    }
}

/** Full-text search over all live entries, newest first, with the hits highlighted. */
@Composable
fun DiarySearchScreen(onBack: () -> Unit, onPick: (LocalDate) -> Unit) {
    val diary = LocalContainer.current.diary
    val cs = MaterialTheme.colorScheme
    EntrySearch(
        title = "搜索日记", prompt = "搜索日记正文", countLabel = { "$it 篇日记" },
        dateLabel = "日记日期",
        search = { q, from, to, limit ->
            val terms = queryTerms(q)
            if (terms.size <= 1) {
                diary.searchResults(q, from, to, limit)
            } else {
                val anchor = terms.maxBy { it.length }
                diary.searchResults(anchor, from, to, Int.MAX_VALUE).map { rows ->
                    rows.filter { e -> terms.all { t -> e.body.contains(t, ignoreCase = true) } }.take(limit)
                }
            }
        },
        rowKey = { it.id }, onBack = onBack,
        reader = { entry, term, close ->
            SearchEntryReader(
                entry.date, entry.body, term, isNote = false, onBack = close,
                onOpen = { close(); onPick(LocalDate.parse(entry.date)) },
            )
        },
    ) { entry, term, read ->
        val terms = remember(term) { queryTerms(term) }
        val parsed = remember(entry.date) { runCatching { LocalDate.parse(entry.date) }.getOrNull() }
        val readable = remember(parsed, entry.date) {
            if (parsed != null) "${parsed.year}年${parsed.monthValue}月${parsed.dayOfMonth}日 · ${Recurrence.weekName(parsed.dayOfWeek)}" else entry.date
        }
        SectionCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp), onClick = read) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    readable,
                    style = MaterialTheme.typography.titleSmall.merge(NumberStyle),
                    color = cs.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (parsed != null) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(cs.onSurface.copy(alpha = 0.06f))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            entry.date,
                            style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
            }
            Text(
                multiHighlight(multiSnippet(entry.body, terms), terms, cs.primary),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
