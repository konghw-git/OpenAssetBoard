package com.assetboard.domain

import com.assetboard.data.Countdown
import com.assetboard.domain.calendar.ChineseCalendar
import java.time.Instant
import java.time.LocalDate
import java.time.MonthDay
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Where a countdown stands on [today]: [days] to go, 0 on the day, negative once passed. */
data class CountdownState(
    val countdown: Countdown,
    /** The day counted to: the date itself, or for a yearly one its next occurrence. */
    val target: LocalDate,
    val days: Long,
    /** Which occurrence [target] is for a yearly one (1 a year after the first date); null otherwise. */
    val nth: Int?,
) {
    val passed: Boolean get() = days < 0
    val isToday: Boolean get() = days == 0L

    /** "还有" / "今天" / "已经": the word before the number. */
    val lead: String get() = when {
        isToday -> "就是今天"
        passed -> "已经"
        else -> "还有"
    }
}

/** Every function takes "today" explicitly, as the todo views do. */
object Countdowns {
    fun parse(date: String): LocalDate? = runCatching { LocalDate.parse(date) }.getOrNull()

    /** The next [date]'s month and day on or after [today]; 29 February falls on the 28th in other years. */
    fun nextOccurrence(date: LocalDate, today: LocalDate): LocalDate {
        if (!date.isBefore(today)) return date
        val md = MonthDay.from(date)
        var year = today.year
        while (true) {
            val d = md.atYear(year)
            if (!d.isBefore(today)) return d
            year++
        }
    }

    fun state(c: Countdown, today: LocalDate): CountdownState? {
        val date = parse(c.date) ?: return null
        if (c.yearly && c.lunar) {
            val (baseLunarYear, lunarMonth, lunarDay) = ChineseCalendar.lunarYmdOf(date)
            val startYear = ChineseCalendar.lunarYearOf(today) - 1
            var target: LocalDate? = null
            var targetLunarYear = startYear
            for (offset in 0..12) {
                val y = startYear + offset
                val candidate = ChineseCalendar.lunarToSolar(y, lunarMonth, lunarDay) ?: continue
                if (!candidate.isBefore(today)) {
                    target = candidate
                    targetLunarYear = y
                    break
                }
            }
            val resolved = target ?: nextOccurrence(date, today)
            val nth = (targetLunarYear - baseLunarYear).takeIf { it > 0 }
            return CountdownState(c, resolved, ChronoUnit.DAYS.between(today, resolved), nth)
        }
        val target = if (c.yearly) nextOccurrence(date, today) else date
        val nth = if (c.yearly) (target.year - date.year).takeIf { it > 0 } else null
        return CountdownState(c, target, ChronoUnit.DAYS.between(today, target), nth)
    }

    /**
     * The order lists and the widget show: the pinned one first, then what is still ahead, the
     * nearest first, then what has passed, the most recent first.
     */
    fun ordered(items: List<Countdown>, today: LocalDate): List<CountdownState> =
        items.mapNotNull { state(it, today) }.sortedWith(
            compareByDescending<CountdownState> { it.countdown.pinned }
                .thenBy { it.passed }
                .thenBy { if (it.passed) -it.days else it.days }
                .thenBy { it.countdown.createdAt },
        )

    /** "12月25日 周五", with the year when it is not this one. */
    fun dateLabel(d: LocalDate, today: LocalDate): String {
        val week = "周" + "一二三四五六日"[d.dayOfWeek.value - 1]
        return if (d.year == today.year) "${d.monthValue}月${d.dayOfMonth}日 $week" else "${d.year}年${d.monthValue}月${d.dayOfMonth}日 $week"
    }

    /** What goes under the title: the date (plus lunar date for lunar-yearly), and which birthday or anniversary it is. */
    fun subtitle(s: CountdownState, today: LocalDate): String {
        val lunarTag = if (s.countdown.yearly && s.countdown.lunar) {
            parse(s.countdown.date)?.let { base ->
                val (_, m, d) = ChineseCalendar.lunarYmdOf(base)
                "农历" + ChineseCalendar.lunarMonthName(m) + ChineseCalendar.lunarDayName(d)
            }
        } else null
        return listOfNotNull(dateLabel(s.target, today), lunarTag, s.nth?.let { "第 $it 年" }).joinToString(" · ")
    }

    /** Supported advance-reminder options in days before target date (`null` = disabled). */
    val REMIND_CHOICES: List<Int?> = listOf(null, 0, 1, 3, 7)

    fun remindLabel(daysBefore: Int?): String = when (daysBefore) {
        null -> "不提醒"
        0 -> "当天提醒"
        else -> "提前 $daysBefore 天"
    }

    /** Target occurrence date that should trigger a countdown notification on [today], or null if not due / already reminded. */
    fun dueReminderTarget(c: Countdown, today: LocalDate): CountdownState? {
        val ahead = c.remindDaysBefore ?: return null
        if (ahead < 0) return null
        val s = state(c, today) ?: return null
        if (s.days !in 0L..ahead.toLong()) return null
        if (c.remindedTarget == s.target.toString()) return null
        return s
    }

    /**
     * Visual progress in [0.06f, 1f] toward [s]'s target date, shared between diary and widgets:
     * - Today or passed: 1f.
     * - Yearly recurring: fraction of the current year-cycle elapsed from previous occurrence to [s.target].
     * - One-time future: fraction elapsed since creation day when created strictly before [s.target]
     *   (and spanning at least 2 days); otherwise a gentle 30-day proximity curve.
     */
    fun progress(s: CountdownState, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Float {
        if (s.isToday || s.passed) return 1f
        if (s.countdown.yearly) {
            val prev = s.target.minusYears(1)
            val total = ChronoUnit.DAYS.between(prev, s.target).coerceAtLeast(1L)
            val elapsed = ChronoUnit.DAYS.between(prev, today).coerceIn(0L, total)
            return (elapsed.toFloat() / total.toFloat()).coerceIn(0.06f, 1f)
        }
        val created = s.countdown.createdAt.takeIf { it > 0L }
            ?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
        if (created != null && created.isBefore(s.target)) {
            val total = ChronoUnit.DAYS.between(created, s.target)
            if (total >= 2L) {
                val elapsed = ChronoUnit.DAYS.between(created, today).coerceIn(0L, total)
                return (elapsed.toFloat() / total.toFloat()).coerceIn(0.06f, 1f)
            }
        }
        val proximity = 1f - (s.days.toFloat() / 30f).coerceIn(0f, 1f)
        return proximity.coerceIn(0.08f, 1f)
    }

    const val MAX_TITLE = 40
}
