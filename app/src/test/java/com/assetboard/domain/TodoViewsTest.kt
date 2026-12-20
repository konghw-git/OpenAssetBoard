package com.assetboard.domain

import com.assetboard.data.ChecklistItem
import com.assetboard.data.Todo
import com.assetboard.data.TodoKind
import com.assetboard.domain.calendar.ChineseCalendar
import com.assetboard.domain.calendar.WeekdaysOnly
import com.assetboard.domain.todo.Recurrence
import com.assetboard.domain.todo.RepeatRule
import com.assetboard.domain.todo.RepeatType
import com.assetboard.domain.todo.TodoStamp
import com.assetboard.domain.todo.TodoStampKind
import com.assetboard.domain.todo.TodoView
import com.assetboard.domain.todo.TodoViews
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Group V (views) and the pure parts of group P (recurrence) of the design note. */
class TodoViewsTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val today = LocalDate.of(2026, 10, 20)
    private var n = 0

    private fun todo(
        plan: LocalDate? = null,
        deadline: LocalDate? = null,
        list: String? = null,
        someday: Boolean = false,
        important: Boolean = false,
        completedAt: Long? = null,
        kind: TodoKind = TodoKind.ORDINARY,
    ) = Todo(
        id = "t${n++}", kind = kind, title = "t$n", listId = list, planDate = plan?.toString(), deadline = deadline?.toString(),
        someday = someday, important = important, createdAt = 0, completedAt = completedAt, sortOrder = n,
    )

    private fun views(t: Todo) = TodoView.entries.filter { it != TodoView.LOGBOOK && TodoViews.matches(it, t, today) }.toSet()

    @Test fun v1_overdueByOneDay() {
        val t = todo(plan = today.minusDays(1))
        val rows = TodoViews.today(listOf(t), today, zone)
        assertTrue(rows.single().overdue)
        assertEquals("已过 1 天", TodoViews.trailing(t, today)?.text)
    }

    @Test fun v2_deadlineTodayWithoutPlan() {
        assertEquals(setOf(TodoView.TODAY, TodoView.INBOX), views(todo(deadline = today)))
    }

    @Test fun v3_noListNoDates() {
        assertEquals(setOf(TodoView.INBOX), views(todo()))
    }

    @Test fun v4_plannedYesterdayDueNextWeek() {
        val t = todo(plan = today.minusDays(1), deadline = today.plusDays(7))
        assertEquals(setOf(TodoView.TODAY), views(t))
    }

    @Test fun v5_somedayDueToday() {
        assertEquals(setOf(TodoView.TODAY, TodoView.SOMEDAY), views(todo(someday = true, deadline = today)))
    }

    @Test fun v6_somedayDueNextWeek() {
        assertEquals(setOf(TodoView.SOMEDAY), views(todo(someday = true, deadline = today.plusDays(7))))
    }

    @Test fun v7_inboxWithAFutureDeadline() {
        val t = todo(deadline = today.plusDays(7))
        assertEquals(setOf(TodoView.INBOX, TodoView.UPCOMING), views(t))
        assertEquals(today.plusDays(7), TodoViews.upcoming(listOf(t), today, zone).single().first)
    }

    @Test fun v8_todayKeepsTheHandSetOrderOverdueOrNot() {
        val today1 = todo(plan = today)
        val overdue = todo(plan = today.minusDays(2))
        val important = todo(plan = today, important = true)
        val rows = TodoViews.today(listOf(important, overdue, today1), today, zone)
        assertEquals(listOf(today1.id, overdue.id, important.id), rows.map { it.todo.id })
    }

    @Test fun everyOpenTodayRowTradesPlacesWithAnyOther() {
        val a = todo(plan = today)
        val flagged = todo(plan = today, important = true)
        val late = todo(plan = today.minusDays(2))
        val doneAt = today.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val done = todo(plan = today, completedAt = doneAt)
        val rows = TodoViews.today(listOf(a, flagged, late, done), today, zone).associateBy { it.todo.id }
        fun band(t: com.assetboard.data.Todo) = TodoViews.todayBand(rows.getValue(t.id))
        assertEquals(band(a), band(flagged))
        assertEquals(band(a), band(late))
        assertEquals(null, band(done))
    }

    @Test fun v9_finishedTodayIsGreyAndNotCounted() {
        val doneAt = today.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        val all = listOf(todo(plan = today, completedAt = doneAt), todo(plan = today), todo(plan = today), todo(plan = today))
        val rows = TodoViews.today(all, today, zone)
        assertEquals(4, rows.size)
        assertEquals(1, rows.count { it.done })
        assertTrue(rows.last().done)
        assertEquals(3, TodoViews.count(TodoView.TODAY, all, today))
    }

    @Test fun todayAndUpcomingAreExclusive() {
        val dates = listOf(null, today.minusDays(1), today, today.plusDays(1))
        for (p in dates) for (d in dates) for (s in listOf(false, true)) {
            val t = todo(plan = if (s) null else p, deadline = d, someday = s)
            assertFalse("$p $d $s", TodoViews.inToday(t, today) && TodoViews.inUpcoming(t, today))
        }
    }

    // ------------------------------------------------------------ recurrence

    private fun next(rule: RepeatRule, plan: String, on: String) =
        Recurrence.next(rule, LocalDate.parse(plan), LocalDate.parse(on), LocalDate.parse(on), WeekdaysOnly)

    @Test fun p6_lunarRepeatIgnoresTheLeapMonth() {
        // 2020 has a leap fourth month; the 8th of the regular fourth month only.
        val rule = RepeatRule(RepeatType.LUNAR_YEARLY, month = 4, day = 8)
        val in2019 = ChineseCalendar.lunarToSolar(2019, 4, 8)!!
        val in2020 = next(rule, in2019.toString(), in2019.toString())!!
        assertEquals(ChineseCalendar.lunarToSolar(2020, 4, 8), in2020)
        val after = next(rule, in2020.toString(), in2020.toString())!!
        assertEquals(2021, after.year)
    }

    @Test fun p20_feb29FromALeapYear() {
        assertEquals(LocalDate.of(2029, 2, 28), next(RepeatRule(RepeatType.YEARLY, month = 2, day = 29), "2028-02-29", "2028-02-29"))
    }

    @Test fun lunarDay30FallsOn29InAShortMonth() {
        val y = (2026..2040).first { com.nlf.calendar.LunarYear.fromYear(it).getMonth(12).dayCount == 29 }
        val d = ChineseCalendar.lunarToSolar(y, 12, 30)!!
        assertEquals(ChineseCalendar.lunarToSolar(y, 12, 29), d)
    }

    @Test fun everyNDaysIsAnchoredOnThePlanDate() {
        assertEquals(LocalDate.of(2026, 10, 23), next(RepeatRule(RepeatType.DAILY, interval = 3), "2026-10-20", "2026-10-20"))
        // Missed periods are not made up: the first one on or after today.
        assertEquals(LocalDate.of(2026, 10, 29), next(RepeatRule(RepeatType.DAILY, interval = 3), "2026-10-20", "2026-10-28"))
    }

    @Test fun ruleWithNoNextDateWithinTenYearsIsInvalid() {
        expectRuleViolation { Recurrence.validate(RepeatRule(RepeatType.WEEKLY, weekdays = listOf(8)), LocalDate.of(2026, 10, 20), 0, WeekdaysOnly) }
        expectRuleViolation { Recurrence.validate(RepeatRule(RepeatType.YEARLY, month = 2, day = 30), LocalDate.of(2026, 10, 20), 0, WeekdaysOnly) }
        expectRuleViolation { Recurrence.validate(RepeatRule(RepeatType.DAILY, untilDate = "2026-10-01"), LocalDate.of(2026, 10, 20), 0, WeekdaysOnly) }
        expectRuleViolation { Recurrence.validate(RepeatRule(RepeatType.DAILY, countBase = 3), LocalDate.of(2026, 10, 20), 2, WeekdaysOnly) }
    }

    @Test fun todayProgressCountsPlainTodosAndChecklistSteps() {
        val doneAt = today.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        val empty = TodoViews.todayProgress(emptyList(), emptyMap())
        assertEquals(0, empty.todoTotal)
        assertFalse(empty.showDual)

        // Plain todos only: collapses to single track.
        val plainDone = todo(plan = today, completedAt = doneAt)
        val plainOpen = todo(plan = today)
        val plainRows = TodoViews.today(listOf(plainDone, plainOpen), today, zone)
        val single = TodoViews.todayProgress(plainRows, emptyMap())
        assertEquals(1, single.todoDone)
        assertEquals(2, single.todoTotal)
        assertEquals(1, single.itemDone)
        assertEquals(2, single.itemTotal)
        assertFalse(single.showDual)

        // One open parent with all 7 checklist items ticked: 0/1 todos, 7/7 steps.
        val parcel = todo(plan = today)
        val parcelItems = (1..7).map { ChecklistItem("c$it", parcel.id, "包裹$it", done = true) }
        val parcelProgress = TodoViews.todayProgress(
            TodoViews.today(listOf(parcel), today, zone),
            mapOf(parcel.id to parcelItems),
        )
        assertTrue(parcelProgress.showDual)
        assertEquals(0, parcelProgress.todoDone)
        assertEquals(1, parcelProgress.todoTotal)
        assertEquals(7, parcelProgress.itemDone)
        assertEquals(7, parcelProgress.itemTotal)

        // Mixed: 1 completed plain todo + 1 open todo with 2/5 checklist items + 1 completed todo with 2 checklist items.
        val mixOpen = todo(plan = today)
        val mixDone = todo(plan = today, completedAt = doneAt)
        val mixRows = TodoViews.today(listOf(plainDone, mixOpen, mixDone), today, zone)
        val mixCheck = mapOf(
            mixOpen.id to listOf(
                ChecklistItem("m1", mixOpen.id, "a", done = true),
                ChecklistItem("m2", mixOpen.id, "b", done = true),
                ChecklistItem("m3", mixOpen.id, "c", done = false),
                ChecklistItem("m4", mixOpen.id, "d", done = false),
                ChecklistItem("m5", mixOpen.id, "e", done = false),
            ),
            // Even if a checklist item wasn't individually marked done on a completed parent, the completed parent counts all its steps done.
            mixDone.id to listOf(
                ChecklistItem("d1", mixDone.id, "x", done = true),
                ChecklistItem("d2", mixDone.id, "y", done = false),
            ),
        )
        val mix = TodoViews.todayProgress(mixRows, mixCheck)
        assertTrue(mix.showDual)
        assertEquals(2, mix.todoDone)
        assertEquals(3, mix.todoTotal)
        assertEquals(1 + 2 + 2, mix.itemDone)
        assertEquals(1 + 5 + 2, mix.itemTotal)
    }

    @Test fun stampLabelsAndDisplayStampsMatchStatus() {
        val todayAt = today.atTime(20, 15).atZone(zone).toInstant().toEpochMilli()
        val yesterdayAt = today.minusDays(1).atTime(9, 5).atZone(zone).toInstant().toEpochMilli()
        val earlierYearAt = LocalDate.of(2026, 3, 4).atTime(14, 30).atZone(zone).toInstant().toEpochMilli()
        val lastYearAt = LocalDate.of(2025, 12, 31).atTime(23, 59).atZone(zone).toInstant().toEpochMilli()

        assertEquals("20:15", TodoViews.stampLabel(todayAt, today, zone))
        assertEquals("昨天 09:05", TodoViews.stampLabel(yesterdayAt, today, zone))
        assertEquals("3/4 14:30", TodoViews.stampLabel(earlierYearAt, today, zone))
        assertEquals("25/12/31 23:59", TodoViews.stampLabel(lastYearAt, today, zone))

        val uncreated = Todo("t0", title = "zero", createdAt = 0L)
        assertNull(TodoViews.todoDisplayStamp(uncreated, done = false))

        val created = Todo("t1", title = "new", createdAt = yesterdayAt, updatedAt = yesterdayAt)
        assertEquals(TodoStamp(yesterdayAt, TodoStampKind.CREATED), TodoViews.todoDisplayStamp(created, done = false))

        val edited = created.copy(updatedAt = todayAt)
        assertEquals(TodoStamp(todayAt, TodoStampKind.EDITED), TodoViews.todoDisplayStamp(edited, done = false))

        val doneTodo = edited.copy(completedAt = todayAt)
        assertEquals(TodoStamp(todayAt, TodoStampKind.COMPLETED), TodoViews.todoDisplayStamp(doneTodo, done = true))

        // Legacy checklist items without timestamps stay silent instead of fabricating dates.
        val legacyItem = ChecklistItem("c0", "t1", "旧项", done = true)
        assertNull(TodoViews.checklistDisplayStamp(legacyItem))

        val openItem = ChecklistItem("c1", "t1", "子项", done = false, createdAt = yesterdayAt, updatedAt = todayAt)
        assertEquals(TodoStamp(todayAt, TodoStampKind.EDITED), TodoViews.checklistDisplayStamp(openItem))

        val doneItem = openItem.copy(done = true, completedAt = todayAt)
        assertEquals(TodoStamp(todayAt, TodoStampKind.COMPLETED), TodoViews.checklistDisplayStamp(doneItem))
    }

    private fun expectRuleViolation(block: () -> Unit) {
        try {
            block()
            throw AssertionError("expected LedgerException")
        } catch (e: LedgerException) {
            // expected
        }
    }
}
