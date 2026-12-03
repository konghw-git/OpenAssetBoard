package com.assetboard.domain

import com.assetboard.data.Snapshot
import com.assetboard.data.Account
import com.assetboard.data.AccountGroup
import com.assetboard.data.SnapshotItem
import com.assetboard.data.Valuation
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
}
