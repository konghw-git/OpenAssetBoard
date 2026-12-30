package com.assetboard.data

import androidx.room.withTransaction
import com.assetboard.domain.AppClock
import com.assetboard.domain.Bills
import com.assetboard.domain.LedgerData
import com.assetboard.domain.LedgerException
import com.assetboard.domain.Rules
import com.assetboard.domain.ensure
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

/** Editable account fields; balance and baseline go through their own methods. */
data class AccountDraft(
    val groupId: String,
    val name: String,
    val purpose: String? = null,
    val kind: AccountKind = AccountKind.NORMAL,
    val institution: String? = null,
    val cardTail: String? = null,
    val code: String? = null,
    val lockedUntil: Long? = null,
    val includeInTotal: Boolean = true,
    /** See [Account.icon]. */
    val icon: String? = null,
    val note: String? = null,
)

/** One row of a stocktake form: the balance as the user sees it (debts positive). */
data class StocktakeEntry(val accountId: String, val displayValue: Long)

/**
 * Every write goes through here: validated, wrapped in one transaction under the [WriteGate],
 * then [onChanged] fires (it refreshes the home-screen widget). Amounts passed in are display
 * values; the liability sign is applied here and nowhere else.
 */
class LedgerRepository(
    private val db: AppDatabase,
    private val gate: WriteGate,
    scope: CoroutineScope,
    private val clock: () -> Long = AppClock::millis,
    private val onChanged: () -> Unit = {},
) {
    private val dao = db.dao()

    val ledger: StateFlow<LedgerData?> = combine(
        combine(dao.observeGroups(), dao.observeAccounts(), dao.observeValuations(), ::Triple),
        combine(dao.observeFlows(), dao.observeSnapshots(), dao.observeSnapshotItems(), ::Triple),
    ) { (g, a, v), (f, s, i) -> LedgerData(g, a, v, f, s, i) }
        .onStart { repairLegacyDefaultGroups() }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.Eagerly, null)

    val billCategories: StateFlow<List<BillCategoryRow>> = dao.observeBillCategories()
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val _pendingSnapshotUndo = MutableStateFlow<DeletedSnapshot?>(null)
    val pendingSnapshotUndo: StateFlow<DeletedSnapshot?> = _pendingSnapshotUndo.asStateFlow()

    fun offerSnapshotUndo(deleted: DeletedSnapshot) {
        _pendingSnapshotUndo.value = deleted
    }

    fun consumeSnapshotUndo(snapshotId: String? = null): DeletedSnapshot? {
        val current = _pendingSnapshotUndo.value ?: return null
        if (snapshotId != null && current.snapshot.id != snapshotId) return null
        _pendingSnapshotUndo.value = null
        return current
    }

    private val _pendingFlowUndo = MutableStateFlow<MoneyFlow?>(null)
    val pendingFlowUndo: StateFlow<MoneyFlow?> = _pendingFlowUndo.asStateFlow()

    fun offerFlowUndo(flow: MoneyFlow) {
        _pendingFlowUndo.value = flow
    }

    fun consumeFlowUndo(flowId: String? = null): MoneyFlow? {
        val current = _pendingFlowUndo.value ?: return null
        if (flowId != null && current.id != flowId) return null
        _pendingFlowUndo.value = null
        return current
    }

    @Volatile
    private var pendingAccountPeriod: Pair<String, LongRange>? = null

    fun setPendingAccountPeriod(accountId: String, period: LongRange) {
        pendingAccountPeriod = accountId to period
    }

    fun consumePendingAccountPeriod(accountId: String): LongRange? {
        val current = pendingAccountPeriod ?: return null
        if (current.first != accountId) return null
        pendingAccountPeriod = null
        return current.second
    }

    suspend fun loadOnce(): LedgerData = db.withTransaction {
        LedgerData(dao.groups(), dao.accounts(), dao.valuations(), dao.flows(), dao.snapshots(), dao.snapshotItems())
    }

    private suspend fun <T> write(block: suspend () -> T): T {
        val result = gate.write { block() }
        onChanged()
        return result
    }

    private suspend fun requireAccount(id: String): Account =
        dao.account(id) ?: throw com.assetboard.domain.LedgerException("账户不存在")

    private suspend fun signOf(account: Account): Long = signOfGroup(account.groupId)

    private suspend fun signOfGroup(groupId: String): Long =
        if (dao.group(groupId)?.isLiability == true) -1L else 1L

    // ---------------------------------------------------------------- groups

    suspend fun createGroup(name: String, isLiability: Boolean, colorIndex: Int): String = write {
        ensure(name.isNotBlank()) { "分组名称不能为空" }
        val id = newId()
        val stamp = ChangeStamps.stamp(clock())
        dao.insertGroup(
            AccountGroup(
                id, name.trim(), isLiability, colorIndex, dao.maxGroupOrder() + 1,
                changedAt = stamp.at, changeId = stamp.id,
            ),
        )
        id
    }

    suspend fun updateGroup(id: String, name: String, isLiability: Boolean, colorIndex: Int) = write {
        ensure(name.isNotBlank()) { "分组名称不能为空" }
        val old = dao.group(id) ?: return@write
        if (old.isLiability != isLiability) {
            ensure(dao.accountCountInGroup(id) == 0) { "分组里已有账户，不能切换资产 / 负债属性" }
        }
        val stamp = ChangeStamps.stamp(clock())
        dao.updateGroup(old.copy(name = name.trim(), isLiability = isLiability, colorIndex = colorIndex, changedAt = stamp.at, changeId = stamp.id))
    }

    suspend fun deleteGroup(id: String) = write {
        val g = dao.group(id) ?: return@write
        ensure(dao.accountCountInGroup(id) == 0) { "分组里还有账户，不能删除" }
        db.dao().putTombstone(deletedTombstone("groups", RowKey.of("groups", g.id), clock()))
        dao.deleteGroup(g)
    }

    /**
     * Deletes a group even when it holds accounts: either moves its accounts into [moveToGroupId]
     * (must share the same asset/liability sign) or cascade-deletes every account in the group.
     */
    suspend fun deleteGroupWithAccounts(id: String, moveToGroupId: String? = null) = write {
        val g = dao.group(id) ?: return@write
        val inGroup = dao.accounts().filter { it.groupId == id }
        val now = clock()
        if (inGroup.isNotEmpty()) {
            if (moveToGroupId != null) {
                val target = dao.group(moveToGroupId) ?: throw com.assetboard.domain.LedgerException("目标分组不存在")
                ensure(target.id != g.id) { "请选择其他分组" }
                ensure(target.isLiability == g.isLiability) { "不能在资产分组和负债分组之间移动账户" }
                val stamp = ChangeStamps.stamp(now)
                for (a in inGroup) {
                    dao.updateAccount(a.copy(groupId = target.id, changedAt = stamp.at, changeId = stamp.id))
                }
            } else {
                for (a in inGroup) removeAccountCascadeInternal(a, now)
            }
        }
        dao.putTombstone(deletedTombstone("groups", RowKey.of("groups", g.id), now))
        dao.deleteGroup(g)
    }

    suspend fun moveGroup(id: String, delta: Int) = write {
        val groups = dao.groups().toMutableList()
        val i = groups.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in groups.indices) return@write
        groups.add(j, groups.removeAt(i))
        val stamp = ChangeStamps.stamp(clock())
        val old = groups.associate { it.id to it.sortOrder }
        dao.updateGroups(groups.mapIndexed { idx, g ->
            if (old.getValue(g.id) != idx) g.copy(sortOrder = idx, changedAt = stamp.at, changeId = stamp.id) else g
        })
    }

    // ---------------------------------------------------------------- accounts

    suspend fun createAccount(
        draft: AccountDraft,
        baselineAt: Long,
        baselineDisplay: Long,
        baselineCostDisplay: Long?,
    ): String = write {
        ensure(draft.name.isNotBlank()) { "账户名称不能为空" }
        ensure(dao.group(draft.groupId) != null) { "请选择分组" }
        val sign = signOfGroup(draft.groupId)
        val value = sign * baselineDisplay
        val now = clock()
        val stamp = ChangeStamps.stamp(now)
        val account = Account(
            id = newId(),
            groupId = draft.groupId,
            name = draft.name.trim(),
            purpose = draft.purpose?.trim()?.ifEmpty { null },
            kind = draft.kind,
            institution = draft.institution?.trim()?.ifEmpty { null },
            cardTail = draft.cardTail?.trim()?.ifEmpty { null },
            code = draft.code?.trim()?.ifEmpty { null },
            lockedUntil = draft.lockedUntil,
            baselineAt = baselineAt,
            baselineCost = if (draft.kind == AccountKind.INVESTMENT) (baselineCostDisplay?.let { sign * it } ?: value) else null,
            includeInTotal = draft.includeInTotal,
            icon = draft.icon?.trim()?.ifEmpty { null },
            note = draft.note?.trim()?.ifEmpty { null },
            sortOrder = dao.maxAccountOrder() + 1,
            createdAt = now,
            changedAt = stamp.at,
            changeId = stamp.id,
        )
        dao.insertAccount(account)
        dao.insertValuation(
            Valuation(newId(), account.id, baselineAt, value, createdAt = now, note = "期初", changedAt = stamp.at, changeId = stamp.id),
        )
        account.id
    }

    suspend fun updateAccount(id: String, draft: AccountDraft) = write {
        ensure(draft.name.isNotBlank()) { "账户名称不能为空" }
        val old = requireAccount(id)
        if (old.groupId != draft.groupId) {
            ensure(signOfGroup(old.groupId) == signOfGroup(draft.groupId)) {
                "不能在资产分组和负债分组之间移动账户，请新建账户"
            }
        }
        var cost = old.baselineCost
        if (draft.kind == AccountKind.INVESTMENT && cost == null) {
            cost = dao.valuationAt(id, old.baselineAt)?.value ?: 0L
        }
        val stamp = ChangeStamps.stamp(clock())
        dao.updateAccount(
            old.copy(
                groupId = draft.groupId,
                name = draft.name.trim(),
                purpose = draft.purpose?.trim()?.ifEmpty { null },
                kind = draft.kind,
                institution = draft.institution?.trim()?.ifEmpty { null },
                cardTail = draft.cardTail?.trim()?.ifEmpty { null },
                code = draft.code?.trim()?.ifEmpty { null },
                lockedUntil = draft.lockedUntil,
                baselineCost = cost,
                includeInTotal = draft.includeInTotal,
                icon = draft.icon?.trim()?.ifEmpty { null },
                note = draft.note?.trim()?.ifEmpty { null },
                changedAt = stamp.at,
                changeId = stamp.id,
            ),
        )
    }

    /** Disabling never writes a valuation; money that really left should be recorded as a flow. */
    suspend fun setDisabled(id: String, disabled: Boolean) = write {
        val a = requireAccount(id)
        val stamp = ChangeStamps.stamp(clock())
        dao.updateAccount(a.copy(isDisabled = disabled, changedAt = stamp.at, changeId = stamp.id))
    }

    /** Moves an active account up or down within its own [Account.groupId], stamping changed rows. */
    suspend fun moveAccountInGroup(accountId: String, delta: Int) = write {
        db.withTransaction {
            val target = dao.account(accountId) ?: return@withTransaction
            if (target.isDisabled || delta == 0) return@withTransaction
            val all = dao.accounts()
            val peers = all.filter { it.groupId == target.groupId && !it.isDisabled }.toMutableList()
            val i = peers.indexOfFirst { it.id == accountId }
            val j = i + delta
            if (i < 0 || j !in peers.indices) return@withTransaction
            peers.add(j, peers.removeAt(i))
            val existingSlots = all.filter { it.groupId == target.groupId && !it.isDisabled }.map { it.sortOrder }.sorted()
            val stamp = ChangeStamps.stamp(clock())
            val updates = if (existingSlots.distinct().size == peers.size) {
                peers.mapIndexedNotNull { idx, acc ->
                    val nextOrder = existingSlots[idx]
                    if (acc.sortOrder != nextOrder) acc.copy(sortOrder = nextOrder, changedAt = stamp.at, changeId = stamp.id) else null
                }
            } else {
                val peerIter = peers.iterator()
                val reorderedAll = all.map { acc ->
                    if (acc.groupId == target.groupId && !acc.isDisabled) peerIter.next() else acc
                }
                reorderedAll.mapIndexedNotNull { idx, acc ->
                    if (acc.sortOrder != idx) acc.copy(sortOrder = idx, changedAt = stamp.at, changeId = stamp.id) else null
                }
            }
            if (updates.isNotEmpty()) dao.updateAccounts(updates)
        }
    }

    /** Only an account holding nothing but its baseline may be deleted by quick swipe; full deletion uses [deleteAccountCascade]. */
    suspend fun canDelete(id: String): Boolean =
        dao.flowCount(id) == 0 && dao.valuationCount(id) <= 1 && dao.snapshotItemCount(id) == 0

    suspend fun recordCounts(id: String): AccountRecordCounts = AccountRecordCounts(
        valuations = dao.valuationCount(id),
        flows = dao.flowCount(id),
        stocktakes = dao.snapshotItemCount(id),
    )

    /** Returns what was removed, for [restoreAccount]. */
    suspend fun deleteAccount(id: String): DeletedAccount = write {
        val a = requireAccount(id)
        ensure(canDelete(id)) { "账户已有记录，只能停用" }
        val baseline = dao.valuationAt(id, a.baselineAt)
        val now = clock()
        baseline?.let {
            db.dao().putTombstone(deletedTombstone("valuations", RowKey.of("valuations", it.id), now))
            dao.deleteValuation(it)
        }
        db.dao().putTombstone(deletedTombstone("accounts", RowKey.of("accounts", a.id), now))
        dao.deleteAccount(a)
        DeletedAccount(a, baseline)
    }

    /**
     * Permanently deletes an account together with all of its valuations, stocktake items and
     * single-party bills/flows, while converting two-party transfers/trades whose counterpart
     * account survives into external inflows/outflows so every surviving account's balance and
     * investment cost remain 100% unchanged.
     */
    suspend fun deleteAccountCascade(id: String): DeletedAccount = write {
        val a = requireAccount(id)
        removeAccountCascadeInternal(a, clock())
    }

    private suspend fun removeAccountCascadeInternal(a: Account, now: Long): DeletedAccount {
        val id = a.id
        val stamp = ChangeStamps.stamp(now)
        val flows = dao.flowsOfAccount(id)
        val items = dao.snapshotItemsOfAccount(id)
        val valuations = dao.valuationsOfAccount(id)
        val affectedSnapshots = items.map { it.snapshotId }.distinct()

        val deletedFlows = mutableListOf<MoneyFlow>()
        val rewrittenOriginals = mutableListOf<MoneyFlow>()

        for (f in flows) {
            val otherId = if (f.fromAccountId == id) f.toAccountId else f.fromAccountId
            val other = otherId?.takeIf { it != id }?.let { dao.account(it) }
            if (other == null) {
                dao.putTombstone(deletedTombstone("flows", RowKey.of("flows", f.id), now))
                dao.deleteFlow(f)
                deletedFlows += f
                continue
            }
            val converted = detachDeletedAccountFromFlow(f, deletedAccount = a, survivingAccount = other, stamp = stamp)
            if (converted == null) {
                dao.putTombstone(deletedTombstone("flows", RowKey.of("flows", f.id), now))
                dao.deleteFlow(f)
                deletedFlows += f
            } else {
                rewrittenOriginals += f
                dao.updateFlow(converted)
            }
        }

        for (item in items) {
            dao.putTombstone(deletedTombstone("snapshotItems", RowKey.of("snapshotItems", item.snapshotId, item.accountId), now))
            dao.deleteSnapshotItem(item)
        }
        for (v in valuations) {
            dao.putTombstone(deletedTombstone("valuations", RowKey.of("valuations", v.id), now))
            dao.deleteValuation(v)
        }

        val deletedSnapshots = mutableListOf<Snapshot>()
        for (sid in affectedSnapshots) {
            if (dao.itemsOfSnapshot(sid).isEmpty()) {
                val snap = dao.snapshot(sid) ?: continue
                for (orphanVal in dao.valuationsOfSnapshot(sid)) {
                    dao.putTombstone(deletedTombstone("valuations", RowKey.of("valuations", orphanVal.id), now))
                    dao.deleteValuation(orphanVal)
                }
                dao.putTombstone(deletedTombstone("snapshots", RowKey.of("snapshots", snap.id), now))
                dao.deleteSnapshot(snap)
                deletedSnapshots += snap
            }
        }

        dao.putTombstone(deletedTombstone("accounts", RowKey.of("accounts", a.id), now))
        dao.deleteAccount(a)
        return DeletedAccount(
            account = a,
            valuations = valuations,
            deletedSnapshots = deletedSnapshots,
            snapshotItems = items,
            deletedFlows = deletedFlows,
            rewrittenFlows = rewrittenOriginals,
        )
    }

    /** Undoes [deleteAccount] or [deleteAccountCascade], restoring all removed rows as new changes (§5.4). */
    suspend fun restoreAccount(d: DeletedAccount) = write {
        if (dao.account(d.account.id) != null) return@write
        ensure(dao.group(d.account.groupId) != null) { "原来的分组已删除，无法恢复" }
        val stamp = ChangeStamps.stamp(clock())
        dao.deleteTombstone("accounts", RowKey.of("accounts", d.account.id))
        dao.insertAccount(d.account.copy(changedAt = stamp.at, changeId = stamp.id))
        for (s in d.deletedSnapshots) {
            if (dao.snapshot(s.id) == null && dao.snapshotAt(s.at) == null) {
                dao.deleteTombstone("snapshots", RowKey.of("snapshots", s.id))
                dao.insertSnapshot(s.copy(changedAt = stamp.at, changeId = stamp.id))
            }
        }
        for (v in d.valuations) {
            if (dao.valuation(v.id) == null && dao.valuationAt(v.accountId, v.at) == null &&
                (v.snapshotId == null || dao.snapshot(v.snapshotId) != null)
            ) {
                dao.deleteTombstone("valuations", RowKey.of("valuations", v.id))
                dao.insertValuation(v.copy(changedAt = stamp.at, changeId = stamp.id))
            }
        }
        for (item in d.snapshotItems) {
            if (dao.snapshot(item.snapshotId) != null && dao.valuation(item.valuationId) != null) {
                dao.deleteTombstone("snapshotItems", RowKey.of("snapshotItems", item.snapshotId, item.accountId))
                dao.insertSnapshotItem(item.copy(changedAt = stamp.at, changeId = stamp.id))
            }
        }
        for (f in d.deletedFlows) {
            val fromOk = f.fromAccountId == null || dao.account(f.fromAccountId) != null
            val toOk = f.toAccountId == null || dao.account(f.toAccountId) != null
            if (dao.flow(f.id) == null && fromOk && toOk) {
                dao.deleteTombstone("flows", RowKey.of("flows", f.id))
                dao.insertFlow(f.copy(changedAt = stamp.at, changeId = stamp.id))
            }
        }
        for (orig in d.rewrittenFlows) {
            val fromOk = orig.fromAccountId == null || dao.account(orig.fromAccountId) != null
            val toOk = orig.toAccountId == null || dao.account(orig.toAccountId) != null
            if (dao.flow(orig.id) != null && fromOk && toOk) {
                dao.updateFlow(orig.copy(changedAt = stamp.at, changeId = stamp.id))
            }
        }
    }

    /**
     * Same instant: rewrite the baseline value and cost. Earlier instant: a new baseline valuation is
     * written there and the old one stays as an ordinary valuation. The baseline never moves later.
     */
    suspend fun updateBaseline(id: String, newAt: Long, valueDisplay: Long, costDisplay: Long?) = write {
        val a = requireAccount(id)
        ensure(newAt <= a.baselineAt) { "期初只能前移，不能后移" }
        val sign = signOf(a)
        val value = sign * valueDisplay
        val cost = if (a.isInvestment) (costDisplay?.let { sign * it } ?: value) else null
        val now = clock()
        val stamp = ChangeStamps.stamp(now)
        if (newAt == a.baselineAt) {
            val v = dao.valuationAt(id, a.baselineAt)
            if (v != null) dao.updateValuation(v.copy(value = value, changedAt = stamp.at, changeId = stamp.id))
            else dao.insertValuation(Valuation(newId(), id, newAt, value, createdAt = now, note = "期初", changedAt = stamp.at, changeId = stamp.id))
        } else {
            ensure(dao.valuationAt(id, newAt) == null) { "该时刻已有记录" }
            dao.insertValuation(Valuation(newId(), id, newAt, value, createdAt = now, note = "期初", changedAt = stamp.at, changeId = stamp.id))
        }
        dao.updateAccount(a.copy(baselineAt = newAt, baselineCost = cost, changedAt = stamp.at, changeId = stamp.id))
    }

    // ---------------------------------------------------------------- valuations

    suspend fun addValuation(accountId: String, at: Long, valueDisplay: Long, note: String?): String = write {
        val a = requireAccount(accountId)
        Rules.checkValuationTime(a, at)
        ensure(dao.valuationAt(accountId, at) == null) { "该时刻已有一条记录" }
        val id = newId()
        val now = clock()
        val stamp = ChangeStamps.stamp(now)
        dao.insertValuation(
            Valuation(
                id, accountId, at, signOf(a) * valueDisplay, note = note?.ifBlank { null }, createdAt = now,
                changedAt = stamp.at, changeId = stamp.id,
            ),
        )
        id
    }

    suspend fun updateValuation(id: String, at: Long, valueDisplay: Long, note: String?) = write {
        val v = dao.valuation(id) ?: return@write
        val a = requireAccount(v.accountId)
        if (at != v.at) {
            ensure(v.snapshotId == null && dao.itemCountForValuation(id) == 0) { "盘点中的记录请在盘点里改日期" }
            ensure(v.at != a.baselineAt) { "期初请在账户设置里修改" }
            Rules.checkValuationTime(a, at)
            ensure(dao.valuationAt(a.id, at) == null) { "该时刻已有一条记录" }
        }
        val stamp = ChangeStamps.stamp(clock())
        dao.updateValuation(
            v.copy(at = at, value = signOf(a) * valueDisplay, note = note?.ifBlank { null }, changedAt = stamp.at, changeId = stamp.id),
        )
    }

    suspend fun deleteValuation(id: String) = write {
        val v = dao.valuation(id) ?: return@write
        val a = requireAccount(v.accountId)
        ensure(v.at != a.baselineAt) { "期初记录不能删除" }
        ensure(v.snapshotId == null && dao.itemCountForValuation(id) == 0) { "这条记录属于一次盘点，请在那次盘点中修改，或删除整次盘点" }
        db.dao().putTombstone(deletedTombstone("valuations", RowKey.of("valuations", v.id), clock()))
        dao.deleteValuation(v)
    }

    // ---------------------------------------------------------------- flows

    /** Inserts when [flow.id] is new, updates otherwise. */
    suspend fun saveFlow(flow: MoneyFlow) = write { putFlow(flow) }

    /** A stale editor must not overwrite a later edit or resurrect a deleted bill. */
    suspend fun saveBill(flow: MoneyFlow, before: MoneyFlow?) = write {
        ensure(dao.flow(flow.id) == before) { "这笔账已经变更，请重新打开并核对后保存" }
        putFlow(flow)
    }

    private suspend fun putFlow(flow: MoneyFlow) {
        val from = flow.fromAccountId?.let { dao.account(it) }
        val to = flow.toAccountId?.let { dao.account(it) }
        Rules.checkFlow(flow, from, to)
        // A valuation at the same instant already contains the flows of its day: this one would
        // never move the balance. A date-only flow and a date-only valuation both sit at 23:59:59.
        for (a in listOfNotNull(from, to)) {
            ensure(dao.valuationAt(a.id, flow.at) == null) {
                "「${a.name}」在这一刻有一条估值，已包含当天流水；这笔流水不会改变余额，请改流水时间或先改那条估值"
            }
        }
        val stamp = ChangeStamps.stamp(clock())
        val stamped = flow.copy(changedAt = stamp.at, changeId = stamp.id)
        if (dao.flow(flow.id) == null) dao.insertFlow(stamped) else dao.updateFlow(stamped)
    }

    suspend fun deleteFlow(id: String): MoneyFlow? = write {
        db.withTransaction {
            dao.flow(id)?.also {
                db.dao().putTombstone(deletedTombstone("flows", RowKey.of("flows", it.id), clock()))
                dao.deleteFlow(it)
            }
        }
    }

    /** Restores a deleted [MoneyFlow] as a new change (§5.4), clearing its tombstone first. */
    suspend fun restoreFlow(flow: MoneyFlow) = write {
        db.withTransaction {
            if (dao.flow(flow.id) != null) return@withTransaction
            dao.deleteTombstone("flows", RowKey.of("flows", flow.id))
            putFlow(flow)
        }
    }

    // ---------------------------------------------------------------- bill categories

    private fun defaultBillCategoryRows(): List<BillCategoryRow> = buildList {
        Bills.expense.forEachIndexed { idx, c ->
            add(BillCategoryRow(key = c.key, label = c.label, income = false, hidden = false, sortOrder = idx))
        }
        Bills.income.forEachIndexed { idx, c ->
            add(BillCategoryRow(key = c.key, label = c.label, income = true, hidden = false, sortOrder = idx))
        }
    }

    private suspend fun materializedBillCategories(stamp: ChangeStamp): List<BillCategoryRow> {
        val existing = dao.billCategories()
        val defaults = defaultBillCategoryRows()
        if (existing.isEmpty()) {
            return defaults.map { it.copy(changedAt = stamp.at, changeId = stamp.id) }
        }
        val byKey = existing.associateBy { it.key }
        return buildList {
            defaults.forEach { def ->
                val row = byKey[def.key]
                add(
                    when {
                        row == null -> def.copy(changedAt = stamp.at, changeId = stamp.id)
                        row.changedAt == 0L -> row.copy(changedAt = stamp.at, changeId = stamp.id)
                        else -> row
                    },
                )
            }
            existing.filter { row -> defaults.none { it.key == row.key } }.forEach { row ->
                add(if (row.changedAt == 0L) row.copy(changedAt = stamp.at, changeId = stamp.id) else row)
            }
        }
    }

    /**
     * Creates or updates a bill category. On first customization, materializes all built-in
     * defaults alongside the new/edited row. Validates non-blank label (<= 8 chars) and no ':' in key.
     */
    suspend fun saveBillCategory(key: String?, label: String, income: Boolean): String = write {
        val cleanLabel = label.trim()
        ensure(cleanLabel.isNotEmpty()) { "分类名称不能为空" }
        ensure(cleanLabel.length <= 8) { "分类名称最多 8 个字" }
        val requestedKey = key?.trim()?.takeIf { it.isNotEmpty() }
        ensure(requestedKey == null || ':' !in requestedKey) { "分类标识不能包含冒号" }
        db.withTransaction {
            val stamp = ChangeStamps.stamp(clock())
            val all = materializedBillCategories(stamp)
            ensure(all.none { it.income == income && it.label == cleanLabel && it.key != requestedKey }) {
                "已有同名分类「$cleanLabel」"
            }
            val existingRow = requestedKey?.let { k -> all.firstOrNull { it.key == k } }
            if (existingRow != null) {
                ensure(existingRow.income == income) { "不能更改已有分类的收支方向" }
                dao.deleteTombstone("billCategories", RowKey.of("billCategories", existingRow.key))
                dao.putBillCategories(
                    all.map {
                        if (it.key == existingRow.key) {
                            existingRow.copy(label = cleanLabel, hidden = false, changedAt = stamp.at, changeId = stamp.id)
                        } else it
                    },
                )
                existingRow.key
            } else {
                val actualKey = requestedKey ?: ("custom_" + newId().replace("-", "").take(12))
                val nextOrder = (all.filter { it.income == income }.maxOfOrNull { it.sortOrder } ?: -1) + 1
                val fresh = BillCategoryRow(
                    key = actualKey,
                    label = cleanLabel,
                    income = income,
                    hidden = false,
                    sortOrder = nextOrder,
                    changedAt = stamp.at,
                    changeId = stamp.id,
                )
                dao.deleteTombstone("billCategories", RowKey.of("billCategories", actualKey))
                dao.putBillCategories(all + fresh)
                actualKey
            }
        }
    }

    /** Hides or restores a bill category, ensuring at least 1 visible category remains for both expense and income. */
    suspend fun setBillCategoryHidden(key: String, hidden: Boolean) = write {
        val cleanKey = key.trim()
        ensure(cleanKey.isNotEmpty() && ':' !in cleanKey) { "分类标识无效" }
        db.withTransaction {
            val stamp = ChangeStamps.stamp(clock())
            val all = materializedBillCategories(stamp)
            val target = all.firstOrNull { it.key == cleanKey } ?: throw LedgerException("分类不存在")
            if (hidden) {
                val remainingVisible = all.count { it.income == target.income && !it.hidden && it.key != cleanKey }
                ensure(remainingVisible >= 1) {
                    if (target.income) "至少保留 1 个可见的收入分类" else "至少保留 1 个可见的支出分类"
                }
            }
            dao.putBillCategories(
                all.map {
                    if (it.key == cleanKey) target.copy(hidden = hidden, changedAt = stamp.at, changeId = stamp.id) else it
                },
            )
        }
    }

    /** Permanently deletes a user-created custom bill category and records a `billCategories` tombstone. */
    suspend fun deleteCustomBillCategory(key: String) = write {
        val cleanKey = key.trim()
        ensure(cleanKey.isNotEmpty() && ':' !in cleanKey) { "分类标识无效" }
        val isBuiltIn = Bills.expense.any { it.key == cleanKey } || Bills.income.any { it.key == cleanKey }
        ensure(!isBuiltIn) { "默认分类不能删除，可选择隐藏" }
        db.withTransaction {
            val now = clock()
            val existing = dao.billCategories()
            val target = existing.firstOrNull { it.key == cleanKey } ?: return@withTransaction
            val remainingVisible = existing.count { it.income == target.income && !it.hidden && it.key != cleanKey }
            ensure(remainingVisible >= 1) {
                if (target.income) "至少保留 1 个可见的收入分类" else "至少保留 1 个可见的支出分类"
            }
            dao.putTombstone(deletedTombstone("billCategories", RowKey.of("billCategories", cleanKey), now))
            dao.deleteBillCategory(cleanKey)
        }
    }

    // ---------------------------------------------------------------- stocktakes

    /**
     * Writes one valuation per listed account at [at]. An existing valuation at that exact instant
     * (a baseline or a back-filled record) is adopted rather than duplicated; it is not owned by the
     * stocktake, so deleting the stocktake leaves it in place.
     */
    suspend fun createSnapshot(at: Long, entries: List<StocktakeEntry>, note: String? = null): String = write {
        db.withTransaction {
            ensure(entries.isNotEmpty()) { "没有可盘点的账户" }
            ensure(dao.snapshotAt(at) == null) { "这个时刻已有一次盘点，请直接编辑那一次" }
            val sid = newId()
            val now = clock()
            val cleanNote = note?.trim()?.ifEmpty { null }
            // One operation, one stamp: the snapshot, its valuations and its items win or lose together.
            val stamp = ChangeStamps.stamp(now)
            dao.insertSnapshot(Snapshot(sid, at, cleanNote, changedAt = stamp.at, changeId = stamp.id))
            for (e in entries) {
                val a = requireAccount(e.accountId)
                Rules.checkValuationTime(a, at)
                val stored = signOf(a) * e.displayValue
                val existing = dao.valuationAt(a.id, at)
                val vid = if (existing != null) {
                    if (existing.value != stored) {
                        dao.updateValuation(existing.copy(value = stored, changedAt = stamp.at, changeId = stamp.id))
                    }
                    existing.id
                } else {
                    newId().also {
                        dao.insertValuation(
                            Valuation(it, a.id, at, stored, snapshotId = sid, createdAt = now, changedAt = stamp.at, changeId = stamp.id),
                        )
                    }
                }
                dao.insertSnapshotItem(
                    SnapshotItem(sid, a.id, vid, included = a.includeInTotal && !a.isDisabled, changedAt = stamp.at, changeId = stamp.id),
                )
            }
            sid
        }
    }

    /**
     * Updates a stocktake's timestamp, note and valuations. Also allows back-filling an account
     * that was not originally in [snapshot_items] once its [Account.baselineAt] has been moved to `<= at`.
     */
    suspend fun updateSnapshot(id: String, at: Long, entries: List<StocktakeEntry>, note: String? = null) = write {
        db.withTransaction {
            val snap = dao.snapshot(id) ?: return@withTransaction
            val items = dao.itemsOfSnapshot(id)
            val existingAccountIds = items.mapTo(HashSet()) { it.accountId }
            val byAccount = entries.associateBy { it.accountId }
            val additionalEntries = entries.filter { it.accountId !in existingAccountIds }.distinctBy { it.accountId }
            val owned = dao.valuationsOfSnapshot(id).associateBy { it.id }
            if (at != snap.at) {
                ensure(dao.snapshotAt(at) == null) { "这个时刻已有一次盘点" }
                ensure(items.all { it.valuationId in owned }) { "这次盘点沿用了期初或单独补录的记录，不能改日期" }
                for (item in items) {
                    val a = requireAccount(item.accountId)
                    Rules.checkValuationTime(a, at)
                    ensure(dao.valuationAt(a.id, at) == null) { "「${a.name}」在新时刻已有记录" }
                }
            }
            for (extra in additionalEntries) {
                val a = requireAccount(extra.accountId)
                Rules.checkValuationTime(a, at)
            }
            val now = clock()
            val stamp = ChangeStamps.stamp(now)
            for (item in items) {
                val v = dao.valuation(item.valuationId) ?: continue
                val a = requireAccount(item.accountId)
                val stored = byAccount[item.accountId]?.let { signOf(a) * it.displayValue } ?: v.value
                val newAt = if (item.valuationId in owned) at else v.at
                if (stored != v.value || newAt != v.at) {
                    dao.updateValuation(v.copy(value = stored, at = newAt, changedAt = stamp.at, changeId = stamp.id))
                }
            }
            for (extra in additionalEntries) {
                val a = requireAccount(extra.accountId)
                val stored = signOf(a) * extra.displayValue
                val existingVal = dao.valuationAt(a.id, at)
                val vid = if (existingVal != null) {
                    if (existingVal.value != stored) {
                        dao.updateValuation(existingVal.copy(value = stored, changedAt = stamp.at, changeId = stamp.id))
                    }
                    existingVal.id
                } else {
                    newId().also {
                        dao.insertValuation(
                            Valuation(it, a.id, at, stored, snapshotId = id, createdAt = now, changedAt = stamp.at, changeId = stamp.id),
                        )
                    }
                }
                dao.deleteTombstone("snapshotItems", RowKey.of("snapshotItems", id, a.id))
                dao.insertSnapshotItem(
                    SnapshotItem(id, a.id, vid, included = a.includeInTotal && !a.isDisabled, changedAt = stamp.at, changeId = stamp.id),
                )
            }
            val cleanNote = note?.trim()?.ifEmpty { null }
            if (at != snap.at || cleanNote != snap.note) {
                dao.updateSnapshot(snap.copy(at = at, note = cleanNote, changedAt = stamp.at, changeId = stamp.id))
            }
        }
    }

    suspend fun deleteSnapshot(id: String): DeletedSnapshot? = write {
        db.withTransaction {
            val snap = dao.snapshot(id) ?: return@withTransaction null
            val items = dao.itemsOfSnapshot(id)
            val owned = dao.valuationsOfSnapshot(id)
            val now = clock()
            // The foreign key cascades the rows away; the tombstones have to be written first.
            for (item in items) {
                db.dao().putTombstone(deletedTombstone("snapshotItems", RowKey.of("snapshotItems", item.snapshotId, item.accountId), now))
            }
            for (v in owned) {
                db.dao().putTombstone(deletedTombstone("valuations", RowKey.of("valuations", v.id), now))
            }
            db.dao().putTombstone(deletedTombstone("snapshots", RowKey.of("snapshots", snap.id), now))
            dao.deleteSnapshot(snap)
            DeletedSnapshot(snapshot = snap, ownedValuations = owned, items = items)
        }
    }

    /** Restores a deleted stocktake together with its owned valuations and snapshot items (§5.4). */
    suspend fun restoreSnapshot(deleted: DeletedSnapshot) = write {
        db.withTransaction {
            val snap = deleted.snapshot
            if (dao.snapshot(snap.id) != null) return@withTransaction
            ensure(dao.snapshotAt(snap.at) == null) { "该时刻已有另一次盘点，无法恢复" }
            val stamp = ChangeStamps.stamp(clock())
            dao.deleteTombstone("snapshots", RowKey.of("snapshots", snap.id))
            dao.insertSnapshot(snap.copy(changedAt = stamp.at, changeId = stamp.id))
            for (v in deleted.ownedValuations) {
                if (dao.account(v.accountId) != null && dao.valuation(v.id) == null && dao.valuationAt(v.accountId, v.at) == null) {
                    dao.deleteTombstone("valuations", RowKey.of("valuations", v.id))
                    dao.insertValuation(v.copy(snapshotId = snap.id, changedAt = stamp.at, changeId = stamp.id))
                }
            }
            for (item in deleted.items) {
                if (dao.account(item.accountId) == null) continue
                val targetVal = dao.valuation(item.valuationId) ?: dao.valuationAt(item.accountId, snap.at) ?: continue
                dao.deleteTombstone("snapshotItems", RowKey.of("snapshotItems", snap.id, item.accountId))
                dao.insertSnapshotItem(item.copy(snapshotId = snap.id, valuationId = targetVal.id, changedAt = stamp.at, changeId = stamp.id))
            }
        }
    }

    // ---------------------------------------------------------------- seed

    /** Groups only, for someone starting from scratch. */
    suspend fun seedDefaultGroups() = write {
        if (dao.groups().isNotEmpty()) return@write
        val stamp by lazy { ChangeStamps.stamp(clock()) }
        for (group in DefaultAccountGroups.templates) {
            val key = RowKey.of("groups", group.id)
            if (dao.tombstone("groups", key) == null) {
                dao.insertGroup(group)
            } else {
                // Explicitly starting over after deleting every group is a new local edit.
                dao.deleteTombstone("groups", key)
                dao.insertGroup(group.copy(changedAt = stamp.at, changeId = stamp.id))
            }
        }
    }

    private suspend fun repairLegacyDefaultGroups() {
        suspend fun redundant(): List<AccountGroup> {
            val groups = dao.groups()
            if (groups.size <= DefaultAccountGroups.templates.size) return emptyList()
            return DefaultAccountGroups.redundant(groups, dao.usedGroupIds().toSet())
        }
        while (true) {
            val epoch = gate.bound()
            if (redundant().isEmpty()) return
            try {
                withContext(epoch) {
                    write {
                        // Recheck under the transaction: an account may just have joined a group.
                        for (group in redundant()) {
                            dao.putTombstone(DefaultAccountGroups.tombstone(group))
                            dao.deleteGroup(group)
                        }
                    }
                }
                return
            } catch (_: WriteRejected) {
                // After a concurrent restore (including a rollback), inspect the new state.
                gate.frozen.first { !it }
            }
        }
    }
}

/** A stocktake snapshot and its owned rows captured prior to [LedgerRepository.deleteSnapshot] for undo. */
data class DeletedSnapshot(
    val snapshot: Snapshot,
    val ownedValuations: List<Valuation> = emptyList(),
    val items: List<SnapshotItem> = emptyList(),
)

/** An account as [LedgerRepository.deleteAccount] removed it, with its baseline valuation. */
data class AccountRecordCounts(
    val valuations: Int,
    val flows: Int,
    val stocktakes: Int,
) {
    val hasHistory: Boolean get() = flows > 0 || valuations > 1 || stocktakes > 0
}

data class DeletedAccount(
    val account: Account,
    val valuations: List<Valuation> = emptyList(),
    val deletedSnapshots: List<Snapshot> = emptyList(),
    val snapshotItems: List<SnapshotItem> = emptyList(),
    val deletedFlows: List<MoneyFlow> = emptyList(),
    val rewrittenFlows: List<MoneyFlow> = emptyList(),
) {
    constructor(account: Account, baseline: Valuation?) : this(account, listOfNotNull(baseline))
    val baseline: Valuation? get() = valuations.firstOrNull { it.at == account.baselineAt }
}

/**
 * Rewrites a two-party flow when [deletedAccount] is physically removed so [survivingAccount]'s
 * balance (`Ledger.flowDelta`) and investment cost (`Ledger.contribution`) remain identical.
 * Returns null if the flow had zero net effect on [survivingAccount] and should be deleted.
 */
internal fun detachDeletedAccountFromFlow(
    flow: MoneyFlow,
    deletedAccount: Account,
    survivingAccount: Account,
    stamp: ChangeStamp,
): MoneyFlow? {
    val note = flow.note?.takeIf { it.isNotBlank() } ?: "原关联账户「${deletedAccount.name}」已删除"
    return if (flow.fromAccountId == deletedAccount.id) {
        // Surviving account is on the receiving (TO) side.
        val nextKind = if (survivingAccount.isInvestment && flow.kind == FlowKind.BUY) FlowKind.BUY else FlowKind.EXTERNAL_IN
        if (flow.feeOn == FeeOn.TO) {
            flow.copy(
                kind = nextKind,
                fromAccountId = null,
                category = null,
                note = note,
                changedAt = stamp.at,
                changeId = stamp.id,
            )
        } else {
            val net = flow.amount - flow.fee
            if (net <= 0L) null
            else flow.copy(
                kind = nextKind,
                fromAccountId = null,
                amount = net,
                fee = 0L,
                feeOn = FeeOn.TO,
                category = null,
                note = note,
                changedAt = stamp.at,
                changeId = stamp.id,
            )
        }
    } else {
        // Surviving account is on the sending (FROM) side.
        val nextKind = if (survivingAccount.isInvestment && (flow.kind == FlowKind.SELL || flow.kind == FlowKind.DIVIDEND)) {
            flow.kind
        } else {
            FlowKind.EXTERNAL_OUT
        }
        if (flow.feeOn == FeeOn.FROM) {
            flow.copy(
                kind = nextKind,
                toAccountId = null,
                category = null,
                note = note,
                changedAt = stamp.at,
                changeId = stamp.id,
            )
        } else {
            flow.copy(
                kind = nextKind,
                toAccountId = null,
                fee = 0L,
                feeOn = FeeOn.FROM,
                category = null,
                note = note,
                changedAt = stamp.at,
                changeId = stamp.id,
            )
        }
    }
}
