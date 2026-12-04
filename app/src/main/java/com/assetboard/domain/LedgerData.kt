package com.assetboard.domain

import com.assetboard.data.Account
import com.assetboard.data.AccountGroup
import com.assetboard.data.MoneyFlow
import com.assetboard.data.Snapshot
import com.assetboard.data.SnapshotItem
import com.assetboard.data.Valuation

/** An immutable copy of the whole database plus indexes. Personal data is small enough to keep in memory. */
class LedgerData(
    val groups: List<AccountGroup>,
    val accounts: List<Account>,
    val valuations: List<Valuation>,
    val flows: List<MoneyFlow>,
    val snapshots: List<Snapshot>,
    val snapshotItems: List<SnapshotItem>,
) {
    val groupById: Map<String, AccountGroup> = groups.associateBy { it.id }
    val accountById: Map<String, Account> = accounts.associateBy { it.id }
    val valuationById: Map<String, Valuation> = valuations.associateBy { it.id }
    private val valuationsByAccount: Map<String, List<Valuation>> =
        valuations.groupBy { it.accountId }.mapValues { (_, v) -> v.sortedBy { it.at } }
    private val flowsByAccount: Map<String, List<MoneyFlow>> = buildMap<String, MutableList<MoneyFlow>> {
        for (f in flows) {
            f.fromAccountId?.let { getOrPut(it) { mutableListOf() }.add(f) }
            f.toAccountId?.let { getOrPut(it) { mutableListOf() }.add(f) }
        }
    }.mapValues { (_, v) -> v.sortedBy { it.at } }
    private val itemsBySnapshot: Map<String, List<SnapshotItem>> = snapshotItems.groupBy { it.snapshotId }

    fun valuationsOf(accountId: String): List<Valuation> = valuationsByAccount[accountId].orEmpty()
    fun flowsOf(accountId: String): List<MoneyFlow> = flowsByAccount[accountId].orEmpty()
    fun itemsOf(snapshotId: String): List<SnapshotItem> = itemsBySnapshot[snapshotId].orEmpty()

    fun isLiability(accountId: String): Boolean =
        accountById[accountId]?.let { groupById[it.groupId]?.isLiability } == true

    fun balanceAt(accountId: String, t: Long): Long? =
        Ledger.balanceAt(accountId, t, valuationsOf(accountId), flowsOf(accountId))

    // Totals, liquidity, account rows and widgets read the same immutable ledger snapshot.
    // A new database emission creates a new LedgerData with its own balances.
    private val currentBalances = java.util.concurrent.ConcurrentHashMap<String, Long>()
    fun currentBalance(accountId: String): Long =
        currentBalances.computeIfAbsent(accountId) { balanceAt(it, Long.MAX_VALUE) ?: 0L }

    /** Liabilities read as positive debt in the UI. */
    fun toDisplay(accountId: String, stored: Long): Long = if (isLiability(accountId)) -stored else stored

    fun toStored(accountId: String, display: Long): Long = if (isLiability(accountId)) -display else display

    fun netInvested(account: Account, t: Long = Long.MAX_VALUE): Long? =
        Ledger.netInvestedAt(account, t, valuationsOf(account.id), flowsOf(account.id))

    fun pnl(account: Account, t: Long = Long.MAX_VALUE): Long? =
        Ledger.pnlAt(account, t, valuationsOf(account.id), flowsOf(account.id))

    fun impliedBefore(valuation: Valuation): Long? =
        Ledger.impliedBefore(valuation, valuationsOf(valuation.accountId), flowsOf(valuation.accountId))

    fun isBaseline(valuation: Valuation): Boolean =
        accountById[valuation.accountId]?.baselineAt == valuation.at

    /** Accounts that count toward today's net worth. */
    fun countedAccounts(): List<Account> = accounts.filter { !it.isDisabled && it.includeInTotal }

    fun currentTotals(): Ledger.Totals {
        var assets = 0L
        var liabilities = 0L
        for (a in countedAccounts()) {
            val b = currentBalance(a.id)
            if (isLiability(a.id)) liabilities += b else assets += b
        }
        return Ledger.Totals(assets, liabilities)
    }

    /**
     * The money at hand: counted asset accounts that are not investments (funds and the like)
     * and not locked at [now]. Investments and locked balances are reported beside it, so the
     * three add up to the counted assets.
     */
    fun liquidity(now: Long): Liquidity {
        val cash = mutableListOf<Pair<Account, Long>>()
        var invested = 0L
        var locked = 0L
        for (a in countedAccounts()) {
            if (isLiability(a.id)) continue
            val b = currentBalance(a.id)
            when {
                a.isInvestment -> invested += b
                a.lockedUntil != null && a.lockedUntil > now -> locked += b
                else -> cash += a to b
            }
        }
        return Liquidity(cash.sumOf { it.second }, cash.sortedByDescending { it.second }, invested, locked)
    }

    /**
     * How the net worth moved over (from, to], from the balances then rather than from stocktakes,
     * so that an amount changed in place or a flow counts too: for each account counted today, its
     * balance at [to] minus its balance at [from], or minus its opening balance when it opened in
     * between (opening an account changes what is tracked, not what one owns).
     */
    fun accountMovements(from: Long, to: Long): List<AccountMovement> = countedAccounts().mapNotNull { a ->
        val end = balanceAt(a.id, to) ?: return@mapNotNull null
        val start = balanceAt(a.id, maxOf(from, a.baselineAt)) ?: end
        AccountMovement(
            accountId = a.id, name = a.name, start = start, end = end, liability = isLiability(a.id),
            valuations = valuationsOf(a.id).count { it.at > from && it.at <= to && it.at != a.baselineAt },
            flows = flowsOf(a.id).count { it.at > from && it.at <= to },
        )
    }

    fun netWorthChange(from: Long, to: Long): Long? =
        accountMovements(from, to).takeIf { it.isNotEmpty() }?.sumOf { it.change }

    /** The net worth at [t] from the balances then, over the accounts counted today; null when none had one yet. */
    fun netWorthAt(t: Long): Long? {
        val balances = countedAccounts().mapNotNull { balanceAt(it.id, t) }
        return if (balances.isEmpty()) null else balances.sum()
    }

    /** Whether a counted account has a valuation other than its opening one, or a flow, in (from, to]. */
    fun hasRecordsIn(from: Long, to: Long): Boolean = countedAccounts().any { a ->
        valuationsOf(a.id).any { it.at > from && it.at <= to && it.at != a.baselineAt } ||
            flowsOf(a.id).any { it.at > from && it.at <= to }
    }

    fun snapshotTotals(snapshotId: String): Ledger.Totals =
        Ledger.snapshotTotals(itemsOf(snapshotId), { valuationById[it] }, ::isLiability)

    /** Accounts a new stocktake at [t] lists: enabled and already existing at [t]. */
    fun stocktakeAccounts(t: Long): List<Account> =
        accounts.filter { !it.isDisabled && it.baselineAt <= t }

    /** The same ledger with one stocktake removed, used to preview what deleting it changes. */
    fun withoutSnapshot(snapshotId: String): LedgerData = LedgerData(
        groups = groups,
        accounts = accounts,
        valuations = valuations.filter { it.snapshotId != snapshotId },
        flows = flows,
        snapshots = snapshots.filter { it.id != snapshotId },
        snapshotItems = snapshotItems.filter { it.snapshotId != snapshotId },
    )

    /** Points where the balance (and, for investments, net invested) can change. */
    fun accountSeries(account: Account): List<SeriesPoint> = accountHistory(account).series

    /** Replay the two sorted streams once for both the chart and its reconciliation rows. */
    fun accountHistory(account: Account): AccountHistory {
        val values = valuationsOf(account.id)
        val flows = flowsOf(account.id)
        val points = mutableListOf<SeriesPoint>()
        val implied = mutableMapOf<Long, Long>()
        var balance: Long? = null
        var invested = if (account.isInvestment) account.baselineCost ?: Ledger.baselineValue(account, values) else null
        var vi = 0
        var fi = 0
        while (vi < values.size || fi < flows.size) {
            val at = minOf(values.getOrNull(vi)?.at ?: Long.MAX_VALUE, flows.getOrNull(fi)?.at ?: Long.MAX_VALUE)
            while (fi < flows.size && flows[fi].at == at) {
                val flow = flows[fi++]
                balance = balance?.plus(Ledger.flowDelta(flow, account.id))
                if (at > account.baselineAt) invested = invested?.plus(Ledger.contribution(flow, account.id))
            }
            if (vi < values.size && values[vi].at == at) {
                balance?.let { implied[at] = it }
                balance = values[vi++].value
                // Same-time anchors in legacy data follow balanceAt's first-match rule.
                while (vi < values.size && values[vi].at == at) vi++
            }
            if (at >= account.baselineAt && balance != null) {
                points += SeriesPoint(at, toDisplay(account.id, balance), invested)
            }
        }
        return AccountHistory(points, implied)
    }

    fun netWorthSeries(): List<NetWorthPoint> = snapshots.sortedBy { it.at }.map { s ->
        val t = snapshotTotals(s.id)
        NetWorthPoint(snapshot = s, assets = t.assets, liabilities = -t.liabilities, netWorth = t.netWorth)
    }
}

data class SeriesPoint(val at: Long, val value: Long, val invested: Long?)

/** Signed ledger balances: paying off debt contributes positively to [change]. */
data class AccountMovement(
    val accountId: String,
    val name: String,
    val start: Long,
    val end: Long,
    val liability: Boolean,
    val valuations: Int,
    val flows: Int,
) {
    val change: Long get() = end - start
    val startDisplay: Long get() = if (liability) -start else start
    val endDisplay: Long get() = if (liability) -end else end
    val recorded: Boolean get() = valuations > 0 || flows > 0
}
data class AccountHistory(val series: List<SeriesPoint>, val impliedBefore: Map<Long, Long>)

/** [cash] is spendable now; [invested] and [locked] are the rest of the counted assets. */
data class Liquidity(val cash: Long, val accounts: List<Pair<Account, Long>>, val invested: Long, val locked: Long) {
    val total: Long get() = cash + invested + locked
}

/** [liabilities] is positive here, ready for display. */
data class NetWorthPoint(val snapshot: Snapshot, val assets: Long, val liabilities: Long, val netWorth: Long)
