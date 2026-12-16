package com.assetboard.domain

import com.assetboard.data.Snapshot
import com.assetboard.data.Account
import com.assetboard.data.AccountGroup
import com.assetboard.data.SnapshotItem
import com.assetboard.data.Valuation
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetWorthTrendTest {
    private val day = 24L * 3600 * 1000
    private val now = 1_000 * day

    private fun point(daysAgo: Long, assets: Long, debts: Long) =
        NetWorthPoint(Snapshot("s$daysAgo", now - daysAgo * day), assets, debts, assets - debts)

    private val series = listOf(point(400, 100, 0), point(120, 300, 50), point(60, 500, 100), point(10, 400, 20))

    @Test fun periodStartsAtTheLastStocktakeBeforeIt() {
        val p = NetWorthTrend.period(series, 92, now)!!
        assertTrue(p.anchored)
        assertEquals(listOf("s120", "s60", "s10"), p.points.map { it.snapshot.id })
        // 380 - 250, measured between two real stocktakes.
        assertEquals(130L, p.change)
        assertEquals(100L, p.assetsChange)
        assertEquals(-30L, p.debtsChange)
        assertEquals(p.change, p.assetsChange - p.debtsChange)
        assertEquals("s60", p.high.snapshot.id)
        assertEquals("s120", p.low.snapshot.id)
    }

    @Test fun allOfHistoryHasNoAnchor() {
        val p = NetWorthTrend.period(series, null, now)!!
        assertFalse(p.anchored)
        assertEquals(4, p.points.size)
        assertEquals(280L, p.change)
        assertEquals(2.8, p.changeRatio!!, 1e-9)
    }

    @Test fun aPeriodWithoutStocktakesShowsTheLatestOnly() {
        val p = NetWorthTrend.period(series.take(2), 92, now)!!
        assertEquals(listOf("s120"), p.points.map { it.snapshot.id })
        assertEquals(0L, p.change)
        assertNull(p.changeRatio)
    }

    @Test fun aPeriodLongerThanHistoryTakesItAll() {
        val p = NetWorthTrend.period(series, 3650, now)!!
        assertFalse(p.anchored)
        assertEquals(4, p.points.size)
    }

    @Test fun noStocktakesNoPeriod() {
        assertNull(NetWorthTrend.period(emptyList(), 92, now))
    }

    @Test fun receiptForABackfilledPointComparesOnlyWithItsChronologicalPredecessor() {
        val cash = AccountGroup("cash", "现金")
        val debt = AccountGroup("debt", "负债", isLiability = true)
        val wallet = Account("wallet", cash.id, "钱包", baselineAt = 0, createdAt = 0)
        val card = wallet.copy(id = "card", groupId = debt.id)
        val first = Snapshot("first", 100)
        val latest = Snapshot("latest", 300)
        val backfilled = Snapshot("backfill", 200)
        val values = listOf(
            Valuation("a", wallet.id, 100, 2000, createdAt = 0),
            Valuation("b", card.id, 100, -800, createdAt = 0),
            Valuation("c", wallet.id, 200, 1100, createdAt = 0),
            Valuation("d", card.id, 200, -600, createdAt = 0),
            Valuation("e", wallet.id, 300, 9000, createdAt = 0),
        )
        val items = values.map {
            val snapshot = listOf(first, latest, backfilled).first { s -> s.at == it.at }
            SnapshotItem(snapshot.id, it.accountId, it.id, included = it.id != "a")
        }
        val ledger = LedgerData(listOf(cash, debt), listOf(wallet, card), values, emptyList(), listOf(first, latest, backfilled), items)
        assertNull(NetWorthTrend.stocktakeReceipt(ledger, "missing"))
        assertNull(NetWorthTrend.stocktakeReceipt(ledger, first.id)!!.change)
        val change = NetWorthTrend.stocktakeReceipt(ledger, backfilled.id)!!.change!!
        assertEquals(first.id, change.baseline.snapshot.id)
        assertEquals(500L, change.current)
        assertEquals(1300L, change.effect)
        assertEquals(listOf(1100L, 200L), change.accounts.map { it.effect })
        assertNull(change.accounts.first().start)
    }

    @Test fun liveChangesReconcileWithOverviewAfterValuationsAndScopeChanges() {
        val cash = AccountGroup("cash", "现金")
        val debt = AccountGroup("debt", "负债", isLiability = true)
        val bank = Account("bank", cash.id, "银行", baselineAt = 0, createdAt = 0)
        val card = bank.copy(id = "card", groupId = debt.id)
        val added = bank.copy(id = "added")
        val removed = bank.copy(id = "removed", includeInTotal = false)
        val snapshot = Snapshot("last", 100)
        val first = listOf(bank to 1000L, card to -500L, added to 600L, removed to 300L).map { (a, v) ->
            Valuation("v-${a.id}", a.id, snapshot.at, v, createdAt = 0)
        }
        val items = first.map { SnapshotItem(snapshot.id, it.accountId, it.id, included = it.accountId != added.id) }
        val ledger = LedgerData(listOf(cash, debt), listOf(bank, card, added, removed),
            first + listOf(Valuation("live1", bank.id, 200, 1080, createdAt = 0), Valuation("live2", card.id, 210, -450, createdAt = 0)),
            emptyList(), listOf(snapshot), items)
        val live = NetWorthTrend.liveChange(ledger)!!
        assertEquals(listOf("added", "removed", "bank", "card"), live.accounts.map { it.account.id })
        assertEquals(listOf(600L, -300L, 80L, 50L), live.accounts.map { it.effect })
        assertNull(live.accounts[0].start)
        assertNull(live.accounts[1].end)
        assertEquals(ledger.currentTotals().netWorth - ledger.snapshotTotals(snapshot.id).netWorth, live.accounts.sumOf { it.effect })
        assertEquals(430L, live.effect)
    }

    @Test fun accountContributionsExplainDebtReductionAndNewlyIncludedDebt() {
        val group = AccountGroup("debt", "欠款", isLiability = true)
        val card = Account("card", group.id, "信用卡", baselineAt = 0, createdAt = 0)
        val loan = card.copy(id = "loan", name = "贷款")
        val start = point(30, 0, 800)
        val end = point(1, 0, 620)
        val values = listOf(
            Valuation("a", card.id, start.snapshot.at, -800, createdAt = 0),
            Valuation("b", card.id, end.snapshot.at, -500, createdAt = 0),
            Valuation("c", loan.id, end.snapshot.at, -120, createdAt = 0),
        )
        val items = listOf(
            SnapshotItem(start.snapshot.id, card.id, "a", true),
            SnapshotItem(end.snapshot.id, card.id, "b", true),
            SnapshotItem(end.snapshot.id, loan.id, "c", true),
        )
        val ledger = LedgerData(listOf(group), listOf(card, loan), values, emptyList(), listOf(start.snapshot, end.snapshot), items)
        val period = NetWorthTrend.Period(listOf(start, end), false)
        val changes = NetWorthTrend.accountsInChange(ledger, period, group.id)
        assertEquals(listOf(300L, -120L), changes.map { it.effect })
        assertNull(changes.last().start)
        assertEquals(NetWorthTrend.groupChanges(ledger, period).single().effect, changes.sumOf { it.effect })
    }

    private fun millisOf(date: LocalDate, hour: Int = 18, minute: Int = 0): Long =
        LocalDateTime.of(date.year, date.monthValue, date.dayOfMonth, hour, minute)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    private fun multiSnapshotLedger(
        snapshotsSpec: List<Triple<String, Long, Pair<Long, Long>>>,
        liveCash: Long,
        liveDebt: Long = 0L,
        liveAt: Long,
    ): LedgerData {
        val cashGroup = AccountGroup("cash", "现金")
        val debtGroup = AccountGroup("debt", "负债", isLiability = true)
        val bank = Account("bank", cashGroup.id, "银行卡", baselineAt = 0, createdAt = 0)
        val card = Account("card", debtGroup.id, "信用卡", baselineAt = 0, createdAt = 0)
        val snapshots = mutableListOf<Snapshot>()
        val valuations = mutableListOf<Valuation>()
        val items = mutableListOf<SnapshotItem>()
        snapshotsSpec.forEach { (id, at, pair) ->
            val (cashVal, debtVal) = pair
            snapshots += Snapshot(id, at)
            val vc = Valuation("vc-$id", bank.id, at, cashVal, snapshotId = id, createdAt = at)
            val vd = Valuation("vd-$id", card.id, at, -debtVal, snapshotId = id, createdAt = at)
            valuations += vc
            valuations += vd
            items += SnapshotItem(id, bank.id, vc.id, included = true)
            items += SnapshotItem(id, card.id, vd.id, included = true)
        }
        valuations += Valuation("live-bank", bank.id, liveAt, liveCash, createdAt = liveAt)
        valuations += Valuation("live-card", card.id, liveAt, -liveDebt, createdAt = liveAt)
        return LedgerData(
            groups = listOf(cashGroup, debtGroup),
            accounts = listOf(bank, card),
            valuations = valuations,
            flows = emptyList(),
            snapshots = snapshots,
            snapshotItems = items,
        )
    }

    @Test fun liveComparisonsSkipSameDayStocktakesAndUseYesterdaysClosingStocktake() {
        val today = LocalDate.of(2026, 10, 25)
        val yesterday = today.minusDays(1)
        val now = millisOf(today, 20, 30)
        val ledger = multiSnapshotLedger(
            snapshotsSpec = listOf(
                Triple("y-am", millisOf(yesterday, 9, 0), 100_00L to 0L),
                Triple("y-pm", millisOf(yesterday, 21, 0), 120_00L to 0L),
                Triple("t-am", millisOf(today, 10, 0), 150_00L to 0L),
                Triple("t-pm", millisOf(today, 16, 0), 155_00L to 0L),
            ),
            liveCash = 160_00L,
            liveAt = now - 60_000L,
        )

        val comparisons = NetWorthTrend.liveComparisons(ledger, now)
        assertEquals(1, comparisons.size)
        val comp = comparisons.single()
        assertEquals(NetWorthTrend.ComparePeriod.YESTERDAY, comp.period)
        assertEquals("y-pm", comp.change.baseline.snapshot.id)
        assertTrue(comp.exactAnchor)
        assertEquals(40_00L, comp.effect)
        assertEquals(40_00.0 / 120_00.0, comp.changeRatio!!, 1e-9)
        assertEquals(listOf("bank"), comp.change.accounts.map { it.account.id })
        assertEquals(listOf(40_00L), comp.change.accounts.map { it.effect })
    }

    @Test fun liveComparisonsFallBackToLatestPriorDayWhenYesterdayIsMissing() {
        val today = LocalDate.of(2026, 10, 25)
        val threeDaysAgo = today.minusDays(3)
        val now = millisOf(today, 20, 30)
        val ledger = multiSnapshotLedger(
            snapshotsSpec = listOf(
                Triple("d3", millisOf(threeDaysAgo, 20, 0), 100_00L to 0L),
                Triple("t1", millisOf(today, 11, 0), 110_00L to 0L),
            ),
            liveCash = 115_00L,
            liveAt = now - 60_000L,
        )

        val comparisons = NetWorthTrend.liveComparisons(ledger, now)
        assertEquals(1, comparisons.size)
        val comp = comparisons.single()
        assertEquals(NetWorthTrend.ComparePeriod.YESTERDAY, comp.period)
        assertEquals("d3", comp.change.baseline.snapshot.id)
        assertFalse(comp.exactAnchor)
        assertEquals(15_00L, comp.effect)
    }

    @Test fun liveComparisonsSelectDistinctAnchorsAcrossAllPeriodsAndDeduplicate() {
        val today = LocalDate.of(2026, 10, 25)
        val now = millisOf(today, 20, 30)
        val ledger = multiSnapshotLedger(
            snapshotsSpec = listOf(
                Triple("s-all", millisOf(today.minusDays(500), 18, 0), 100_00L to 0L),
                Triple("s-year", millisOf(today.minusYears(1).minusDays(2), 18, 0), 250_00L to 50_00L),
                Triple("s-quarter", millisOf(today.minusMonths(3).minusDays(5), 18, 0), 350_00L to 50_00L),
                Triple("s-month", millisOf(today.minusMonths(1).minusDays(1), 18, 0), 450_00L to 50_00L),
                Triple("s-week-am", millisOf(today.minusDays(7), 9, 0), 460_00L to 50_00L),
                Triple("s-week-pm", millisOf(today.minusDays(7), 21, 0), 500_00L to 50_00L),
                Triple("s-yest", millisOf(today.minusDays(1), 20, 0), 530_00L to 50_00L),
                Triple("s-today", millisOf(today, 12, 0), 590_00L to 100_00L),
            ),
            liveCash = 600_00L,
            liveDebt = 100_00L,
            liveAt = now - 60_000L,
        )

        val comparisons = NetWorthTrend.liveComparisons(ledger, now)
        assertEquals(
            listOf(
                NetWorthTrend.ComparePeriod.YESTERDAY,
                NetWorthTrend.ComparePeriod.WEEK,
                NetWorthTrend.ComparePeriod.MONTH,
                NetWorthTrend.ComparePeriod.QUARTER,
                NetWorthTrend.ComparePeriod.YEAR,
                NetWorthTrend.ComparePeriod.ALL,
            ),
            comparisons.map { it.period },
        )
        assertEquals(
            listOf("s-yest", "s-week-pm", "s-month", "s-quarter", "s-year", "s-all"),
            comparisons.map { it.change.baseline.snapshot.id },
        )
        assertEquals(listOf(20_00L, 50_00L, 100_00L, 200_00L, 300_00L, 400_00L), comparisons.map { it.effect })
        assertTrue(comparisons.all { it.exactAnchor })
        // Yesterday: cash +70, debt grew by 50 (-50 effect) => net +20
        val yest = comparisons.first()
        assertEquals(listOf("bank", "card"), yest.change.accounts.map { it.account.id })
        assertEquals(listOf(70_00L, -50_00L), yest.change.accounts.map { it.effect })
        assertEquals(20_00.0 / 480_00.0, yest.changeRatio!!, 1e-9)

        // Shorter history deduplicates identical anchors (10d ago used by YESTERDAY skips WEEK; 40d ago used by MONTH skips ALL).
        val shortLedger = multiSnapshotLedger(
            snapshotsSpec = listOf(
                Triple("d40", millisOf(today.minusDays(40), 18, 0), 200_00L to 0L),
                Triple("d10", millisOf(today.minusDays(10), 18, 0), 300_00L to 0L),
            ),
            liveCash = 350_00L,
            liveAt = now - 60_000L,
        )
        val deduped = NetWorthTrend.liveComparisons(shortLedger, now)
        assertEquals(
            listOf(NetWorthTrend.ComparePeriod.YESTERDAY, NetWorthTrend.ComparePeriod.MONTH),
            deduped.map { it.period },
        )
        assertEquals(listOf("d10", "d40"), deduped.map { it.change.baseline.snapshot.id })
        assertFalse(deduped[0].exactAnchor)
        assertTrue(deduped[1].exactAnchor)
    }

    @Test fun sameDayOnlyHistoryReturnsEmptyComparisons() {
        val today = LocalDate.of(2026, 10, 25)
        val now = millisOf(today, 20, 30)
        val ledger = multiSnapshotLedger(
            snapshotsSpec = listOf(
                Triple("t1", millisOf(today, 9, 0), 100_00L to 0L),
                Triple("t2", millisOf(today, 15, 0), 120_00L to 0L),
            ),
            liveCash = 130_00L,
            liveAt = now - 60_000L,
        )
        assertTrue(NetWorthTrend.liveComparisons(ledger, now).isEmpty())
        assertTrue(NetWorthTrend.snapshotComparisons(ledger, "t2").isEmpty())
    }

    @Test fun snapshotComparisonsSkipEarlierSameDaySnapshots() {
        val today = LocalDate.of(2026, 10, 25)
        val now = millisOf(today, 20, 30)
        val ledger = multiSnapshotLedger(
            snapshotsSpec = listOf(
                Triple("d15", millisOf(today.minusDays(15), 18, 0), 100_00L to 0L),
                Triple("yest", millisOf(today.minusDays(1), 19, 0), 130_00L to 0L),
                Triple("t1", millisOf(today, 9, 0), 140_00L to 0L),
                Triple("t2", millisOf(today, 18, 0), 165_00L to 0L),
            ),
            liveCash = 170_00L,
            liveAt = now - 60_000L,
        )

        val comps = NetWorthTrend.snapshotComparisons(ledger, "t2")
        assertEquals(
            listOf(NetWorthTrend.ComparePeriod.YESTERDAY, NetWorthTrend.ComparePeriod.WEEK),
            comps.map { it.period },
        )
        assertEquals(listOf("yest", "d15"), comps.map { it.change.baseline.snapshot.id })
        assertEquals(listOf(35_00L, 65_00L), comps.map { it.effect })
        assertEquals("0.0%", NetWorthTrend.formatRatio(0.0, 0L))
        assertEquals("+2.50%", NetWorthTrend.formatRatio(0.025, 250L))
        assertEquals("-12.3%", NetWorthTrend.formatRatio(-0.1234, -1234L))
    }

    @Test fun priorDayBaselineSkipsSameDayStocktakesAndReturnsLatestPriorDay() {
        val today = LocalDate.of(2026, 10, 25)
        val yesterday = today.minusDays(1)
        val ledger = multiSnapshotLedger(
            snapshotsSpec = listOf(
                Triple("y-am", millisOf(yesterday, 9, 0), 100_00L to 0L),
                Triple("y-pm", millisOf(yesterday, 21, 0), 120_00L to 0L),
                Triple("t-am", millisOf(today, 9, 30), 125_00L to 0L),
                Triple("t-pm", millisOf(today, 15, 0), 135_00L to 0L),
            ),
            liveCash = 135_00L,
            liveAt = millisOf(today, 16, 0),
        )
        val series = ledger.netWorthSeries()
        assertEquals("y-pm", NetWorthTrend.priorDayBaseline(series, today)?.snapshot?.id)
        assertEquals(null, NetWorthTrend.priorDayBaseline(series, yesterday))
    }
}
