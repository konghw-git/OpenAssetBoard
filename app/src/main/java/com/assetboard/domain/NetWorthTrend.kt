package com.assetboard.domain

import com.assetboard.data.Account
import com.assetboard.data.AccountGroup
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs

/**
 * Net worth over a chosen period, read from stocktakes only. A period starts at the last
 * stocktake on or before its first day, so every change is measured between two real stocktakes
 * and nothing is interpolated.
 */
object NetWorthTrend {
    private const val DAY_MS = 24L * 3600 * 1000

    class Period(
        /** Oldest first; never empty. */
        val points: List<NetWorthPoint>,
        /** The first point is the stocktake just before the period, its starting value. */
        val anchored: Boolean,
    ) {
        val start: NetWorthPoint get() = points.first()
        val end: NetWorthPoint get() = points.last()
        val change: Long get() = end.netWorth - start.netWorth
        val assetsChange: Long get() = end.assets - start.assets
        val debtsChange: Long get() = end.liabilities - start.liabilities
        val high: NetWorthPoint get() = points.maxBy { it.netWorth }
        val low: NetWorthPoint get() = points.minBy { it.netWorth }

        /** The change against a positive starting net worth; null when that is not meaningful. */
        val changeRatio: Double? get() = if (points.size < 2 || start.netWorth <= 0) null else change.toDouble() / start.netWorth
    }

    /** What one group did between two stocktakes, in display terms (debts positive). */
    data class GroupChange(val group: AccountGroup, val start: Long, val end: Long) {
        /** The effect on net worth: a debt that grew lowers it. */
        val effect: Long get() = if (group.isLiability) start - end else end - start
    }

    /** Stored signs match each account's contribution to net worth, including debts. */
    data class AccountChange(val account: Account, val start: Long?, val end: Long?) {
        val effect: Long get() = (end ?: 0L) - (start ?: 0L)
    }

    /** [days] null means all of history. Null when there is no stocktake at all. */
    fun period(series: List<NetWorthPoint>, days: Long?, now: Long): Period? {
        if (series.isEmpty()) return null
        if (days == null) return Period(series, anchored = false)
        val cutoff = now - days * DAY_MS
        val firstIn = series.indexOfFirst { it.snapshot.at >= cutoff }
        return when {
            // No stocktake inside the period: only the latest one, as where things stand.
            firstIn < 0 -> Period(listOf(series.last()), anchored = true)
            firstIn == 0 -> Period(series, anchored = false)
            else -> Period(series.subList(firstIn - 1, series.size), anchored = true)
        }
    }

    /** Per-group totals of one stocktake, debts positive. */
    fun groupValues(ledger: LedgerData, snapshotId: String): Map<String, Long> {
        val out = mutableMapOf<String, Long>()
        for (item in ledger.itemsOf(snapshotId)) {
            if (!item.included) continue
            val v = ledger.valuationById[item.valuationId]?.value ?: continue
            val account = ledger.accountById[item.accountId] ?: continue
            out[account.groupId] = (out[account.groupId] ?: 0L) + ledger.toDisplay(account.id, v)
        }
        return out
    }

    /** Which groups moved net worth between the period's ends, biggest effect first. */
    fun groupChanges(ledger: LedgerData, period: Period): List<GroupChange> {
        if (period.points.size < 2) return emptyList()
        val a = groupValues(ledger, period.start.snapshot.id)
        val b = groupValues(ledger, period.end.snapshot.id)
        return (a.keys + b.keys)
            .mapNotNull { id -> ledger.groupById[id]?.let { GroupChange(it, a[id] ?: 0L, b[id] ?: 0L) } }
            .filter { it.effect != 0L }
            .sortedByDescending { abs(it.effect) }
    }

    private fun includedAt(ledger: LedgerData, id: String) =
        ledger.itemsOf(id).mapNotNull { item ->
            val value = ledger.valuationById[item.valuationId]?.value
            if (item.included && value != null) item.accountId to value else null
        }.toMap()

    data class BalanceChange(val baseline: NetWorthPoint, val current: Long, val accounts: List<AccountChange>) {
        val effect: Long get() = current - baseline.netWorth
    }

    /** Compare the last frozen set of balances with the accounts counted by the overview now. */
    fun liveChange(ledger: LedgerData): BalanceChange? {
        val baseline = ledger.netWorthSeries().lastOrNull() ?: return null
        val end = ledger.countedAccounts().associate { it.id to ledger.currentBalance(it.id) }
        return compare(ledger, baseline, end)
    }

    data class StocktakeReceipt(val point: NetWorthPoint, val change: BalanceChange?)

    enum class ComparePeriod(val key: String, val label: String, val shortLabel: String) {
        YESTERDAY("yesterday", "较昨日", "昨日"),
        WEEK("week", "较上周", "上周"),
        MONTH("month", "较上月", "上月"),
        QUARTER("quarter", "较近3月", "近3月"),
        YEAR("year", "较去年", "近1年"),
        ALL("all", "较首次", "首次"),
    }

    data class PeriodComparison(
        val period: ComparePeriod,
        val change: BalanceChange,
        /** True when baseline matches the period's calendar target cleanly (for YESTERDAY, literally yesterday; for longer periods, on or before cutoff). */
        val exactAnchor: Boolean,
    ) {
        val effect: Long get() = change.effect
        val changeRatio: Double? get() =
            if (change.baseline.netWorth <= 0L) null else effect.toDouble() / change.baseline.netWorth
    }

    /** Formats a signed percentage ratio cleanly without ever showing "-0.0%". */
    fun formatRatio(ratio: Double, effect: Long): String {
        if (effect == 0L) return "0.0%"
        val absPct = abs(ratio * 100.0)
        val sign = if (effect > 0L) "+" else "-"
        return when {
            absPct < 0.01 -> "${sign}<0.01%"
            absPct < 10.0 -> String.format(Locale.US, "%s%.2f%%", sign, absPct)
            else -> String.format(Locale.US, "%s%.1f%%", sign, absPct)
        }
    }

    /**
     * Multi-period comparisons anchored to prior calendar days, skipping same-day stocktakes so
     * multiple intra-day stocktakes never wash out daily or longer-horizon changes. Every returned
     * entry points to a distinct historical anchor snapshot.
     */
    private fun comparisonsFor(
        ledger: LedgerData,
        seriesBefore: List<NetWorthPoint>,
        targetDate: LocalDate,
        end: Map<String, Long>,
    ): List<PeriodComparison> {
        val priorDays = seriesBefore
            .filter { Dates.localDate(it.snapshot.at).isBefore(targetDate) }
            .groupBy { Dates.localDate(it.snapshot.at) }
            .values
            .map { it.last() }
            .sortedBy { it.snapshot.at }
        if (priorDays.isEmpty()) return emptyList()

        val usedSnapshotIds = mutableSetOf<String>()
        val result = mutableListOf<PeriodComparison>()

        fun addIfDistinct(period: ComparePeriod, anchor: NetWorthPoint?, exact: Boolean) {
            if (anchor == null) return
            if (!usedSnapshotIds.add(anchor.snapshot.id)) return
            result += PeriodComparison(period, compare(ledger, anchor, end), exact)
        }

        val yesterdayTarget = targetDate.minusDays(1)
        val yesterdayAnchor = priorDays.last()
        addIfDistinct(
            ComparePeriod.YESTERDAY,
            yesterdayAnchor,
            Dates.localDate(yesterdayAnchor.snapshot.at) == yesterdayTarget,
        )

        val weekCutoff = targetDate.minusDays(7)
        val weekFloor = targetDate.minusDays(21)
        val weekAnchor = priorDays.lastOrNull { !Dates.localDate(it.snapshot.at).isAfter(weekCutoff) }
            ?.takeIf { !Dates.localDate(it.snapshot.at).isBefore(weekFloor) }
        addIfDistinct(
            ComparePeriod.WEEK,
            weekAnchor,
            exact = weekAnchor != null && !Dates.localDate(weekAnchor.snapshot.at).isBefore(targetDate.minusDays(14)),
        )

        val monthCutoff = targetDate.minusMonths(1)
        val monthFloor = targetDate.minusDays(75)
        val monthAnchor = priorDays.lastOrNull { !Dates.localDate(it.snapshot.at).isAfter(monthCutoff) }
            ?.takeIf { !Dates.localDate(it.snapshot.at).isBefore(monthFloor) }
        addIfDistinct(
            ComparePeriod.MONTH,
            monthAnchor,
            exact = monthAnchor != null && !Dates.localDate(monthAnchor.snapshot.at).isBefore(targetDate.minusDays(45)),
        )

        val quarterCutoff = targetDate.minusMonths(3)
        val quarterFloor = targetDate.minusMonths(7)
        val quarterAnchor = priorDays.lastOrNull { !Dates.localDate(it.snapshot.at).isAfter(quarterCutoff) }
            ?.takeIf { !Dates.localDate(it.snapshot.at).isBefore(quarterFloor) }
        addIfDistinct(
            ComparePeriod.QUARTER,
            quarterAnchor,
            exact = quarterAnchor != null && !Dates.localDate(quarterAnchor.snapshot.at).isBefore(targetDate.minusMonths(5)),
        )

        val yearCutoff = targetDate.minusYears(1)
        val yearFloor = targetDate.minusMonths(24)
        val yearAnchor = priorDays.lastOrNull { !Dates.localDate(it.snapshot.at).isAfter(yearCutoff) }
            ?.takeIf { !Dates.localDate(it.snapshot.at).isBefore(yearFloor) }
        addIfDistinct(
            ComparePeriod.YEAR,
            yearAnchor,
            exact = yearAnchor != null && !Dates.localDate(yearAnchor.snapshot.at).isBefore(targetDate.minusMonths(18)),
        )

        addIfDistinct(
            ComparePeriod.ALL,
            priorDays.first(),
            exact = true,
        )

        return result
    }

    /** Compare current counted balances against distinct prior-day anchors (yesterday, week, month, etc.). */
    fun liveComparisons(ledger: LedgerData, now: Long = AppClock.millis()): List<PeriodComparison> {
        val series = ledger.netWorthSeries()
        val end = ledger.countedAccounts().associate { it.id to ledger.currentBalance(it.id) }
        return comparisonsFor(ledger, series, Dates.localDate(now), end)
    }

    /** Latest closing stocktake on a calendar day strictly before [date], or null if none exists. */
    fun priorDayBaseline(series: List<NetWorthPoint>, date: LocalDate): NetWorthPoint? =
        series.lastOrNull { Dates.localDate(it.snapshot.at).isBefore(date) }

    /** Compare a saved stocktake snapshot against distinct prior-day anchors before its own date. */
    fun snapshotComparisons(ledger: LedgerData, snapshotId: String): List<PeriodComparison> {
        val series = ledger.netWorthSeries()
        val point = series.firstOrNull { it.snapshot.id == snapshotId } ?: return emptyList()
        val before = series.filter { it.snapshot.at < point.snapshot.at }
        return comparisonsFor(ledger, before, Dates.localDate(point.snapshot.at), includedAt(ledger, snapshotId))
    }

    /** A backfilled or edited stocktake is compared to its own predecessor in the saved series. */
    fun stocktakeReceipt(ledger: LedgerData, snapshotId: String): StocktakeReceipt? {
        val series = ledger.netWorthSeries()
        val index = series.indexOfFirst { it.snapshot.id == snapshotId }
        val point = series.getOrNull(index) ?: return null
        val previous = series.getOrNull(index - 1)
        return StocktakeReceipt(point, previous?.let { compare(ledger, it, includedAt(ledger, snapshotId)) })
    }

    private fun compare(ledger: LedgerData, baseline: NetWorthPoint, end: Map<String, Long>): BalanceChange {
        val start = includedAt(ledger, baseline.snapshot.id)
        val changes = ledger.accounts.map { AccountChange(it, start[it.id], end[it.id]) }
            .filter { it.start != it.end }
            .sortedByDescending { abs(it.effect) }
        return BalanceChange(baseline, end.values.sum(), changes)
    }

    fun accountsInChange(ledger: LedgerData, period: Period, groupId: String): List<AccountChange> {
        val start = includedAt(ledger, period.start.snapshot.id)
        val end = includedAt(ledger, period.end.snapshot.id)
        return ledger.accounts.filter { it.groupId == groupId }
            .map { AccountChange(it, start[it.id], end[it.id]) }
            .filter { it.effect != 0L }
            .sortedByDescending { abs(it.effect) }
    }
}
