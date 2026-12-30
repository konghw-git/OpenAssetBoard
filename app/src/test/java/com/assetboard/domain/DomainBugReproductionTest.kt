package com.assetboard.domain

import com.assetboard.data.Account
import com.assetboard.data.AccountGroup
import com.assetboard.data.AccountKind
import com.assetboard.data.BodyMeasurement
import com.assetboard.data.FoodEntry
import com.assetboard.data.HealthProfile
import com.assetboard.data.Sex
import com.assetboard.data.Snapshot
import com.assetboard.data.SnapshotItem
import com.assetboard.data.Valuation
import com.assetboard.domain.health.Energy
import com.assetboard.domain.notes.NoteMarkdown
import com.assetboard.domain.notes.NoteTags
import com.assetboard.domain.todo.TodoDateParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class DomainBugReproductionTest {

    @Test
    fun unrecordedCalorieFoodDoesNotFabricateFullBmrDeficitOrSkewWeeklyAverage() {
        val profile = HealthProfile(
            id = "self",
            sex = Sex.MALE,
            birthDate = "1998-05-01",
            heightMm = 1750,
            targetWeightG = 68_000,
            updatedAt = 1_000L,
        )
        val weights = listOf(
            BodyMeasurement("w1", "2026-10-20", 1_000L, 70_000, null, null, 1_000L, 1_000L),
        )
        val entries = listOf(
            // Oct 23: real full-day logging (1,600 kcal)
            FoodEntry(
                id = "f1",
                date = "2026-10-23",
                eatenAt = 1_000L,
                name = "正餐",
                energyCal = 1_600_000L,
                createdAt = 1_000L,
                updatedAt = 1_000L,
            ),
            // Oct 24: quick name-only entry without calories (0 cal, energyUnrecorded = true)
            FoodEntry(
                id = "f2",
                date = "2026-10-24",
                eatenAt = 2_000L,
                name = "擀面皮",
                energyCal = 0L,
                energyUnrecorded = true,
                createdAt = 2_000L,
                updatedAt = 2_000L,
            ),
            // Oct 22: explicit 0-kcal black coffee (energyUnrecorded = false) alongside a 1,500-kcal meal
            FoodEntry(
                id = "f3",
                date = "2026-10-22",
                eatenAt = 1_500L,
                name = "冰美式",
                energyCal = 0L,
                energyUnrecorded = false,
                createdAt = 1_500L,
                updatedAt = 1_500L,
            ),
            FoodEntry(
                id = "f4",
                date = "2026-10-22",
                eatenAt = 1_800L,
                name = "简餐",
                energyCal = 1_500_000L,
                energyUnrecorded = false,
                createdAt = 1_800L,
                updatedAt = 1_800L,
            ),
        )

        val unrecordedDay = Energy.day(LocalDate.parse("2026-10-24"), entries, profile, weights)
        assertNull("Day with only unrecorded-calorie entries must not claim a fake BMR deficit", unrecordedDay.deficitCal)
        assertNull("Day with only unrecorded-calorie entries must not claim 0% BMR intake", unrecordedDay.percentOfResting)

        val avg = Energy.averageDeficit(LocalDate.parse("2026-10-25"), 7, entries, profile, weights)
        assertEquals("Only complete calorie-recorded days (Oct 22 & Oct 23) should enter averageDeficit", 2, avg?.second)
    }

    @Test
    fun multiPeriodComparisonDoesNotLabelFourteenMonthOldStocktakeAsExactLastWeek() {
        val zone = ZoneId.of("Asia/Shanghai")
        fun at(date: String) = LocalDate.parse(date).atTime(20, 0).atZone(zone).toInstant().toEpochMilli()

        val g = AccountGroup("g1", "储蓄", isLiability = false, colorIndex = 0, sortOrder = 0)
        val a = Account("a1", "g1", "招行", kind = AccountKind.NORMAL, baselineAt = at("2025-05-01"), createdAt = at("2025-05-01"))
        val s1 = Snapshot("s1", at("2025-06-01"))
        val s2 = Snapshot("s2", at("2025-11-01")) // 14 months before 2026-12-28
        val s3 = Snapshot("s3", at("2026-12-27")) // yesterday

        val v0 = Valuation("v0", "a1", at("2025-05-01"), 100_000_00L, snapshotId = null, createdAt = at("2025-05-01"))
        val v1 = Valuation("v1", "a1", s1.at, 100_000_00L, snapshotId = "s1", createdAt = s1.at)
        val v2 = Valuation("v2", "a1", s2.at, 120_000_00L, snapshotId = "s2", createdAt = s2.at)
        val v3 = Valuation("v3", "a1", s3.at, 200_000_00L, snapshotId = "s3", createdAt = s3.at)

        val ledger = LedgerData(
            groups = listOf(g),
            accounts = listOf(a),
            valuations = listOf(v0, v1, v2, v3),
            flows = emptyList(),
            snapshots = listOf(s1, s2, s3),
            snapshotItems = listOf(
                SnapshotItem("s1", "a1", "v1", true),
                SnapshotItem("s2", "a1", "v2", true),
                SnapshotItem("s3", "a1", "v3", true),
            ),
        )

        val comps = NetWorthTrend.liveComparisons(ledger, now = at("2026-12-28"))
        val week = comps.firstOrNull { it.period == NetWorthTrend.ComparePeriod.WEEK }
        if (week != null) {
            assertFalse("A 14-month-old stocktake must never be labeled exact '较上周'", week.exactAnchor)
        }
    }

    @Test
    fun diaryTidyPreservesTablesCodeBlocksAndMarkdownLinksWithChinese() {
        val input = """
            今天复盘了一下开销，参考 [维基条目](https://zh.wikipedia.org/wiki/复利)：
            | 项目 | 金额 |
            | --- | --- |
            | 午餐 | 25 |
            ```kotlin
            val list = listOf(1, 2)
            ```
        """.trimIndent()

        val tidied = DiaryFormat.tidy(input)
        assertEquals(
            listOf(
                "　　今天复盘了一下开销，参考[维基条目](https://zh.wikipedia.org/wiki/复利)：",
                "| 项目 | 金额 |",
                "| --- | --- |",
                "| 午餐 | 25 |",
                "```kotlin",
                "val list = listOf(1, 2)",
                "```",
            ).joinToString("\n"),
            tidied,
        )
    }

    @Test
    fun noteMarkdownHandlesInlineTripleBackticksNestedFencesAndInlineCodePipesInTables() {
        val md = """
            单行代码 ```a | b``` 后面正常结束
            # 第二行标题
            ````markdown
            ```kotlin
            val x = 1 | 2
            ```
            ````
            | 语法 | 含义 |
            | --- | --- |
            | `a | b` | 联合类型 |
        """.trimIndent()

        val doc = NoteMarkdown.parse(md)
        assertEquals(NoteMarkdown.Kind.HEADING, doc.lines[1].kind)
        assertEquals(1, doc.tables.size)
        assertEquals(listOf("`a | b`", "联合类型"), doc.tables.single().rows.single())
    }

    @Test
    fun noteTagsIgnoresBareUrlAnchorsAndInlineCode() {
        val body = "参考 https://example.com/#install 与 https://example.com/guide#step2 与 `#include` 以及 #读书笔记"
        assertEquals(listOf("读书笔记"), NoteTags.extract(body))
    }

    @Test
    fun todoDateParserHandlesExplicitYearAndSpokenZeroMinutes() {
        val today = LocalDate.of(2026, 12, 28)
        val now = LocalTime.of(10, 0)

        val crossYear = TodoDateParser.parse("2028年1月5日合同到期", today, now)
        assertEquals(LocalDate.of(2028, 1, 5), crossYear?.date)
        assertEquals("合同到期", crossYear?.rest)

        val nextYear = TodoDateParser.parse("明年12月30日体检", today, now)
        assertEquals(LocalDate.of(2027, 12, 30), nextYear?.date)
        assertEquals("体检", nextYear?.rest)

        val zeroMin = TodoDateParser.parse("下午三点零五分开会", today, now)
        assertEquals(LocalTime.of(15, 5), zeroMin?.time)
        assertEquals("开会", zeroMin?.rest)
    }

    @Test
    fun billRefundOffsetNetsOutCategorySpendingWhilePreservingExactCashflowBalance() {
        val zone = ZoneId.of("Asia/Shanghai")
        fun at(date: String, hour: Int) = LocalDate.parse(date).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
        val flows = listOf(
            com.assetboard.data.MoneyFlow("e1", com.assetboard.data.FlowKind.EXPENSE, "a1", null, 2_000_00L, at = at("2026-10-10", 12), createdAt = 1L, category = "shopping"),
            com.assetboard.data.MoneyFlow("e2", com.assetboard.data.FlowKind.EXPENSE, "a1", null, 300_00L, at = at("2026-10-11", 12), createdAt = 2L, category = "food"),
            com.assetboard.data.MoneyFlow("i1", com.assetboard.data.FlowKind.INCOME, null, "a1", 10_000_00L, at = at("2026-10-15", 12), createdAt = 3L, category = "salary"),
            com.assetboard.data.MoneyFlow("r1", com.assetboard.data.FlowKind.INCOME, null, "a1", 2_000_00L, at = at("2026-10-16", 12), createdAt = 4L, category = Bills.encodeOffsetCategory("refund", "shopping")),
        )
        val m = Bills.month(flows, java.time.YearMonth.of(2026, 10), zone)
        assertEquals("Shopping refund offsets gross expense from 2300 to 300", 300_00L, m.expense)
        assertEquals("Shopping refund does not bloat monthly income beyond 10000 salary", 10_000_00L, m.income)
        assertEquals("Net cashflow balance remains exact (10000 - 300 = 9700)", 9_700_00L, m.balance)
        assertEquals(listOf("food"), m.expenseShares.map { it.category.key })
    }

    @Test
    fun lunarYearlyCountdownComputesNextSolarDateAndStreakSkipsRestDays() {
        // 2026-02-17 is Lunar New Year (正月初一); in 2027, Lunar New Year is 2027-02-06.
        val cd = com.assetboard.data.Countdown(
            id = "c1",
            title = "春节团圆",
            date = "2026-02-17",
            yearly = true,
            pinned = false,
            createdAt = 1L,
            updatedAt = 1L,
            lunar = true,
            remindDaysBefore = 3,
        )
        val st = Countdowns.state(cd, LocalDate.of(2027, 2, 4))!!
        assertEquals(LocalDate.of(2027, 2, 6), st.target)
        assertEquals(2L, st.days)
        assertEquals(1, st.nth)
        assertEquals(LocalDate.of(2027, 2, 6), Countdowns.dueReminderTarget(cd, LocalDate.of(2027, 2, 4))?.target)

        // Habit streak: checked Oct 22, skipped (rest day) Oct 23, checked Oct 24 & Oct 25 -> streak = 3!
        val checks = listOf(
            com.assetboard.data.HabitCheck("2026-10-22", Habit.WORKOUT.key, 1L, skipped = false),
            com.assetboard.data.HabitCheck("2026-10-23", Habit.WORKOUT.key, 2L, skipped = true),
            com.assetboard.data.HabitCheck("2026-10-24", Habit.WORKOUT.key, 3L, skipped = false),
            com.assetboard.data.HabitCheck("2026-10-25", Habit.WORKOUT.key, 4L, skipped = false),
        )
        assertEquals(3, Habit.streakUpTo(Habit.WORKOUT, LocalDate.of(2026, 10, 25), checks))
    }
}
