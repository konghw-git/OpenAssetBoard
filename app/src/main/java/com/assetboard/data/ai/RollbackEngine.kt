package com.assetboard.data.ai

import com.assetboard.AppContainer
import com.assetboard.data.Account
import com.assetboard.data.AccountGroup
import com.assetboard.data.AppMeta
import com.assetboard.data.BillCategoryRow
import com.assetboard.data.BodyMeasurement
import com.assetboard.data.ChangeStamp
import com.assetboard.data.ChangeStamps
import com.assetboard.data.ChecklistItem
import com.assetboard.data.Countdown
import com.assetboard.data.DiaryDraft
import com.assetboard.data.DiaryEntry
import com.assetboard.data.FoodEntry
import com.assetboard.data.GoalRepository
import com.assetboard.data.HabitCheck
import com.assetboard.data.HealthProfile
import com.assetboard.data.MoneyFlow
import com.assetboard.data.Note
import com.assetboard.data.NoteDraft
import com.assetboard.data.NoteSource
import com.assetboard.data.NoteTopic
import com.assetboard.data.RowKey
import com.assetboard.data.Snapshot
import com.assetboard.data.SnapshotItem
import com.assetboard.data.Todo
import com.assetboard.data.TodoKind
import com.assetboard.data.TodoList
import com.assetboard.data.TodoSection
import com.assetboard.data.Valuation
import com.assetboard.data.deletedTombstone
import com.assetboard.data.newId
import com.assetboard.data.sync.CanonicalJson
import com.assetboard.domain.AppClock
import com.assetboard.domain.Habit
import com.assetboard.widget.CountdownWidget
import com.assetboard.widget.NetWorthWidget
import com.assetboard.widget.NoteWidget
import com.assetboard.widget.TodoWidget
import com.assetboard.widget.WidgetRefresh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

enum class UndoDomain(val key: String) {
    ASSETS("assets"),
    TODOS("todos"),
    LIFE("life"),
    NOTES("notes"),
    ALL("all");

    companion object {
        fun fromKey(key: String): UndoDomain = entries.firstOrNull { it.key == key } ?: ALL
    }
}

data class StaleConflictItem(
    val table: String,
    val rowKey: String,
    val label: String,
)

enum class RollbackPolicy {
    /** Abort and return [RollbackOutcome.StaleConflict] if any row was modified after the AI wrote it. */
    ABORT_ON_STALE,
    /** Skip rows modified after the AI wrote them, rolling back only untouched rows (Linear/Figma skip-stale). */
    SKIP_STALE,
    /** Force-restore all rows in the checkpoint to their pre-AI state. */
    FORCE_ALL,
}

sealed interface RollbackOutcome {
    data class Applied(
        val checkpoint: UndoCheckpoint,
        val revertedCount: Int,
        val skippedCount: Int = 0,
        val summary: String,
    ) : RollbackOutcome

    data class StaleConflict(
        val checkpoint: UndoCheckpoint,
        val conflicts: List<StaleConflictItem>,
        val cleanCount: Int,
    ) : RollbackOutcome

    data class Blocked(val reason: String) : RollbackOutcome
}

/**
 * Sync-safe, zero-schema-change, FK-ordered Time-Machine engine for AI Agent mutations.
 *
 * Key invariants guaranteed on every Undo & Redo:
 * 1. All DB mutations run in a single `WriteGate.write` transaction bound to current `Epoch`
 *    (zero UI shell teardown, zero `restoreGeneration` bump).
 * 2. Every resurrected or restored row receives a fresh monotonically increasing `ChangeStamps.stamp(now)`
 *    on BOTH `changedAt/changeId` AND `stateAt/stateId` (for the 4 dual-stamp state tables:
 *    `diaryEntries`, `notes`, `todos`, `countdowns`), plus `dao.deleteTombstone(table, rowKey)`,
 *    so LWW cloud sync deterministically resurrects the record across devices.
 * 3. Every deleted AI-created row writes `deletedTombstone(table, rowKey, stamp.at)` in child-first FK order,
 *    so cloud sync removes it cleanly on other devices too.
 * 4. Post-commit fires `ReminderScheduler.onTodosChanged` & widget refresh; `WriteGate.onCommitted`
 *    automatically triggers cloud sync + local auto-backup.
 */
class RollbackEngine(
    private val container: AppContainer,
    val store: AssistantUndoStore,
) {
    private val recordLock = Mutex()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /**
     * Wraps a repository write operation, capturing exact BEFORE/AFTER row diffs across [domain]
     * and persisting an [UndoCheckpoint] in [store] if any row or goal changed.
     */
    suspend fun <T> record(
        turnId: String,
        conversationId: String,
        messageId: String,
        kind: String,
        title: String,
        summary: String,
        domain: UndoDomain,
        itemCount: Int = 1,
        action: suspend () -> T,
    ): Pair<T, UndoCheckpoint?> = recordLock.withLock {
        val before = captureSlice(domain)
        val result = action()
        val after = captureSlice(domain)
        val changes = diffSlices(before, after)
        val goalChanged = before.goal != after.goal
        if (changes.isEmpty() && !goalChanged) return@withLock result to null
        val checkpoint = UndoCheckpoint(
            id = newId(),
            turnId = turnId,
            conversationId = conversationId,
            messageId = messageId,
            kind = kind,
            title = title,
            summary = summary,
            domain = domain.key,
            createdAt = AppClock.millis(),
            reverted = false,
            changes = changes,
            goalChanged = goalChanged,
            goalBefore = before.goal,
            goalAfter = after.goal,
            itemCount = itemCount.coerceAtLeast(1),
            replacedAtEpoch = container.gate.replacedAtEpochNow(),
        )
        store.append(checkpoint)
        result to checkpoint
    }

    private fun isCrossLedgerCheckpoint(cp: UndoCheckpoint): Boolean =
        cp.replacedAtEpoch > 0L && cp.replacedAtEpoch != container.gate.replacedAtEpochNow()

    /** Undoes a single [UndoCheckpoint], returning [RollbackOutcome.StaleConflict] if rows were edited later. */
    suspend fun undo(
        checkpointId: String,
        policy: RollbackPolicy = RollbackPolicy.ABORT_ON_STALE,
    ): RollbackOutcome = recordLock.withLock {
        val cp = store.get(checkpointId) ?: return@withLock RollbackOutcome.Blocked("未找到对应的操作记录")
        if (isCrossLedgerCheckpoint(cp)) return@withLock RollbackOutcome.Blocked(CROSS_LEDGER_BLOCKED_MSG)
        if (cp.reverted) return@withLock RollbackOutcome.Blocked("该操作已经撤回")
        executeDirection(cp, isUndo = true, policy = policy)
    }

    /** Redoes a previously undone [UndoCheckpoint]. */
    suspend fun redo(
        checkpointId: String,
        policy: RollbackPolicy = RollbackPolicy.ABORT_ON_STALE,
    ): RollbackOutcome = recordLock.withLock {
        val cp = store.get(checkpointId) ?: return@withLock RollbackOutcome.Blocked("未找到对应的操作记录")
        if (isCrossLedgerCheckpoint(cp)) return@withLock RollbackOutcome.Blocked(CROSS_LEDGER_BLOCKED_MSG)
        if (!cp.reverted) return@withLock RollbackOutcome.Blocked("该操作当前未处于撤回状态")
        executeDirection(cp, isUndo = false, policy = policy)
    }

    /** Undoes every non-reverted checkpoint belonging to [turnId] atomically in reverse chronological order. */
    suspend fun undoTurn(
        turnId: String,
        policy: RollbackPolicy = RollbackPolicy.ABORT_ON_STALE,
    ): RollbackOutcome = recordLock.withLock {
        val active = store.byTurn(turnId).filterNot { it.reverted }
        if (active.isEmpty()) return@withLock RollbackOutcome.Blocked("本轮没有可撤回的修改")
        if (active.any(::isCrossLedgerCheckpoint)) return@withLock RollbackOutcome.Blocked(CROSS_LEDGER_BLOCKED_MSG)
        if (active.size == 1) return@withLock executeDirection(active.single(), isUndo = true, policy = policy)
        executeBatchUndo(active, policy) { count, skipped ->
            if (skipped > 0) "已撤回本轮 $count 项操作（跳过 $skipped 条后续手动修改）"
            else "已撤回本轮全部 $count 项操作"
        }
    }

    /** Rolls back every active checkpoint from newest down to and including [targetCheckpointId] atomically. */
    suspend fun rollbackToBefore(
        targetCheckpointId: String,
        policy: RollbackPolicy = RollbackPolicy.SKIP_STALE,
    ): RollbackOutcome = recordLock.withLock {
        val all = store.load()
        val idx = all.indexOfFirst { it.id == targetCheckpointId }
        if (idx < 0) return@withLock RollbackOutcome.Blocked("未找到目标节点")
        if (isCrossLedgerCheckpoint(all[idx])) return@withLock RollbackOutcome.Blocked(CROSS_LEDGER_BLOCKED_MSG)
        val targets = all.take(idx + 1).filterNot { it.reverted }
        if (targets.isEmpty()) return@withLock RollbackOutcome.Blocked("该节点之前没有需要撤回的操作")
        if (targets.any(::isCrossLedgerCheckpoint)) return@withLock RollbackOutcome.Blocked(CROSS_LEDGER_BLOCKED_MSG)
        if (targets.size == 1) return@withLock executeDirection(targets.single(), isUndo = true, policy = policy)
        executeBatchUndo(targets, policy) { count, skipped ->
            if (skipped > 0) "已回退 $count 个操作节点（跳过 $skipped 条后续手动修改）"
            else "已回退 $count 个操作节点"
        }
    }

    private suspend fun executeBatchUndo(
        targets: List<UndoCheckpoint>,
        policy: RollbackPolicy,
        summaryBuilder: (count: Int, skipped: Int) -> String,
    ): RollbackOutcome {
        // Guard against dirty open text editors on diary/notes.
        val touchedTables = targets.flatMap { cp -> cp.changes.map { it.table } }.toSet()
        if (container.editors.any { it.pendingForRestore() != null } && touchedTables.any { it in setOf("diaryEntries", "notes") }) {
            return RollbackOutcome.Blocked("当前编辑器里有未保存的正文改动，请先保存或关闭编辑页后再撤回")
        }

        // Collapse chained row edits from newest -> oldest into one net UndoRowChange per (table, rowKey).
        val grouped = linkedMapOf<Pair<String, String>, MutableList<Pair<String, UndoRowChange>>>()
        for (cp in targets) {
            for (ch in cp.changes) {
                if (ch.table !in FK_PARENT_FIRST) continue
                grouped.getOrPut(ch.table to ch.rowKey) { mutableListOf() } += (cp.id to ch)
            }
        }
        val netChanges = mutableListOf<UndoRowChange>()
        val oldestCpIdByKey = mutableMapOf<Pair<String, String>, String>()
        val oldBeforeByKey = mutableMapOf<Pair<String, String>, String>()
        for ((key, chain) in grouped) {
            val newest = chain.first().second
            val oldestPair = chain.last()
            val oldest = oldestPair.second
            oldestCpIdByKey[key] = oldestPair.first
            oldest.beforeJson?.let { oldBeforeByKey[key] = it }
            val expectedCurrent = newest.afterJson
            val finalBefore = oldest.beforeJson
            val op = when {
                finalBefore == null && expectedCurrent == null -> continue
                finalBefore == null -> "insert"
                expectedCurrent == null -> "delete"
                else -> "update"
            }
            netChanges += UndoRowChange(
                table = key.first,
                rowKey = key.second,
                op = op,
                beforeJson = finalBefore,
                afterJson = expectedCurrent,
            )
        }
        val goalChain = targets.filter { it.goalChanged }
        val batchGoalChanged = goalChain.isNotEmpty()
        val batchGoalBefore = goalChain.lastOrNull()?.goalBefore

        val domains = targets.map { UndoDomain.fromKey(it.domain) }.toSet()
        val sliceDomain = if (domains.size == 1) domains.single() else UndoDomain.ALL
        val currentSlice = captureSlice(sliceDomain)
        val (cleanRaw, conflicts) = partitionStale(netChanges, currentSlice, isUndo = true)
        if (conflicts.isNotEmpty() && policy == RollbackPolicy.ABORT_ON_STALE) {
            return RollbackOutcome.StaleConflict(targets.first(), conflicts, cleanRaw.size)
        }
        val toApply = when (policy) {
            RollbackPolicy.FORCE_ALL -> netChanges
            RollbackPolicy.SKIP_STALE, RollbackPolicy.ABORT_ON_STALE -> protectSkippedParents(cleanRaw, conflicts, netChanges, isUndo = true)
        }
        val skipped = netChanges.size - toApply.size

        val affectedTodoIds = mutableSetOf<String>()
        val writtenByKey = mutableMapOf<Pair<String, String>, String>()
        val epoch = container.gate.bound()
        val now = AppClock.millis()
        val stamp = ChangeStamps.stamp(now)

        applyChangesInTransaction(
            toApply = toApply,
            isUndo = true,
            goalChanged = batchGoalChanged,
            targetGoal = batchGoalBefore,
            epoch = epoch,
            stamp = stamp,
            affectedTodoIds = affectedTodoIds,
            writtenByKey = writtenByKey,
        )

        if (affectedTodoIds.isNotEmpty()) {
            runCatching { container.reminders.onTodosChanged(affectedTodoIds.toSet()) }
        }
        refreshAffectedWidgets(toApply.mapTo(HashSet()) { it.table }, batchGoalChanged)

        // Only write freshly stamped beforeJson back into the OLDEST checkpoint of each row chain
        // (never overwriting intermediate checkpoints' beforeJson), and keep adjacent older active
        // checkpoints aligned if rollbackToBefore left earlier checkpoints un-reverted.
        val targetIds = targets.mapTo(HashSet()) { it.id }
        val updatedTargets = targets.map { cp ->
            cp.copy(
                reverted = true,
                revertedAt = now,
                changes = cp.changes.map { ch ->
                    val key = ch.table to ch.rowKey
                    val written = writtenByKey[key]
                    if (written != null && ch.beforeJson != null && oldestCpIdByKey[key] == cp.id) {
                        ch.copy(beforeJson = written)
                    } else {
                        ch
                    }
                },
            )
        }
        val adjacentUpdates = propagateUndoToAdjacentActive(targetIds, oldBeforeByKey, writtenByKey)
        store.updateAll(updatedTargets + adjacentUpdates)
        return RollbackOutcome.Applied(
            checkpoint = updatedTargets.last(),
            revertedCount = toApply.size + if (batchGoalChanged) 1 else 0,
            skippedCount = skipped,
            summary = summaryBuilder(targets.size, skipped),
        )
    }

    private suspend fun executeDirection(
        cp: UndoCheckpoint,
        isUndo: Boolean,
        policy: RollbackPolicy,
    ): RollbackOutcome {
        // Guard against dirty open text editors on diary/notes.
        val supportedChanges = cp.changes.filter { it.table in FK_PARENT_FIRST }
        val touchedTables = supportedChanges.map { it.table }.toSet()
        if (container.editors.any { it.pendingForRestore() != null } && touchedTables.any { it in setOf("diaryEntries", "notes") }) {
            return RollbackOutcome.Blocked("当前编辑器里有未保存的正文改动，请先保存或关闭编辑页后再撤回")
        }

        val domain = UndoDomain.fromKey(cp.domain)
        val currentSlice = captureSlice(domain)
        val (cleanChanges, conflicts) = partitionStale(supportedChanges, currentSlice, isUndo)
        if (conflicts.isNotEmpty() && policy == RollbackPolicy.ABORT_ON_STALE) {
            return RollbackOutcome.StaleConflict(cp, conflicts, cleanChanges.size)
        }
        val toApply = when (policy) {
            RollbackPolicy.FORCE_ALL -> supportedChanges
            RollbackPolicy.SKIP_STALE, RollbackPolicy.ABORT_ON_STALE -> protectSkippedParents(cleanChanges, conflicts, supportedChanges, isUndo)
        }
        val skipped = supportedChanges.size - toApply.size

        val affectedTodoIds = mutableSetOf<String>()
        val writtenByKey = mutableMapOf<Pair<String, String>, String>()
        val epoch = container.gate.bound()
        val now = AppClock.millis()
        val stamp = ChangeStamps.stamp(now)

        applyChangesInTransaction(
            toApply = toApply,
            isUndo = isUndo,
            goalChanged = cp.goalChanged,
            targetGoal = if (isUndo) cp.goalBefore else cp.goalAfter,
            epoch = epoch,
            stamp = stamp,
            affectedTodoIds = affectedTodoIds,
            writtenByKey = writtenByKey,
        )

        // Post-commit side effects: alarms & widgets.
        if (affectedTodoIds.isNotEmpty()) {
            runCatching { container.reminders.onTodosChanged(affectedTodoIds.toSet()) }
        }
        refreshAffectedWidgets(toApply.mapTo(HashSet()) { it.table }, cp.goalChanged)

        // Persist freshly stamped JSON back into the checkpoint (and any adjacent chained checkpoint
        // sharing the old row stamp) so subsequent Redo / Undo cycles never hit false StaleConflict.
        val oldBoundaryByKey = mutableMapOf<Pair<String, String>, String>()
        val refreshedChanges = cp.changes.map { ch ->
            val key = ch.table to ch.rowKey
            val written = writtenByKey[key] ?: return@map ch
            val prevRaw = if (isUndo) ch.beforeJson else ch.afterJson
            if (prevRaw != null) oldBoundaryByKey[key] = prevRaw
            if (isUndo) ch.copy(beforeJson = written) else ch.copy(afterJson = written)
        }
        val updated = cp.copy(
            reverted = isUndo,
            revertedAt = if (isUndo) now else null,
            changes = refreshedChanges,
        )
        val adjacent = if (isUndo) {
            propagateUndoToAdjacentActive(setOf(cp.id), oldBoundaryByKey, writtenByKey)
        } else {
            propagateRedoToAdjacentReverted(cp.id, oldBoundaryByKey, writtenByKey)
        }
        if (adjacent.isEmpty()) store.update(updated) else store.updateAll(listOf(updated) + adjacent)
        val verb = if (isUndo) "已撤回" else "已重新应用"
        val summary = if (skipped > 0) "$verb「${cp.title}」（跳过 $skipped 项后续手动修改）" else "$verb「${cp.title}」"
        return RollbackOutcome.Applied(updated, toApply.size + if (cp.goalChanged) 1 else 0, skipped, summary)
    }

    private suspend fun applyChangesInTransaction(
        toApply: List<UndoRowChange>,
        isUndo: Boolean,
        goalChanged: Boolean,
        targetGoal: Long?,
        epoch: kotlin.coroutines.CoroutineContext,
        stamp: ChangeStamp,
        affectedTodoIds: MutableSet<String>,
        writtenByKey: MutableMap<Pair<String, String>, String>,
    ) {
        withContext(epoch) {
            container.gate.write {
                // Separate into rows to upsert (restore/resurrect) and rows to remove.
                // On UNDO: "delete" & "update" -> upsert beforeJson; "insert" -> delete row + put tombstone.
                // On REDO: "insert" & "update" -> upsert afterJson; "delete" -> delete row + put tombstone.
                val toUpsert = mutableListOf<Pair<String, String>>()
                val toDelete = mutableListOf<Pair<String, String>>()

                for (ch in toApply) {
                    if (ch.table !in FK_PARENT_FIRST) continue
                    val targetUpsert = if (isUndo) {
                        if (ch.op == "delete" || ch.op == "update") ch.beforeJson else null
                    } else {
                        if (ch.op == "insert" || ch.op == "update") ch.afterJson else null
                    }
                    val targetDelete = if (isUndo) {
                        if (ch.op == "insert") ch.afterJson else null
                    } else {
                        if (ch.op == "delete") ch.beforeJson else null
                    }
                    if (targetUpsert != null) toUpsert += ch.table to targetUpsert
                    if (targetDelete != null) toDelete += ch.table to targetDelete
                }

                // 1. Delete rows in strict child-first FK order, writing sync tombstones.
                val deleteByTable = toDelete.groupBy({ it.first }, { it.second })
                for (table in FK_PARENT_FIRST.reversed()) {
                    val rows = deleteByTable[table].orEmpty()
                    if (rows.isEmpty()) continue
                    val ordered = if (table == "todos") {
                        rows.sortedByDescending { raw ->
                            val obj = json.parseToJsonElement(raw) as JsonObject
                            if ((obj["kind"] as? JsonPrimitive)?.contentOrNull == TodoKind.COMPLETION.name) 1 else 0
                        }
                    } else rows
                    for (raw in ordered) {
                        val obj = json.parseToJsonElement(raw) as JsonObject
                        val rowKey = rowKeyOf(table, obj)
                        if (table == "todos") (obj["id"] as? JsonPrimitive)?.contentOrNull?.let(affectedTodoIds::add)
                        deleteRow(table, obj)
                        container.db.dao().putTombstone(deletedTombstone(table, rowKey, stamp.at))
                    }
                }

                // 2. Resurrect / restore rows in strict parent-first FK order with fresh stamps & cleared tombstones.
                val upsertByTable = toUpsert.groupBy({ it.first }, { it.second })
                for (table in FK_PARENT_FIRST) {
                    val rows = upsertByTable[table].orEmpty()
                    if (rows.isEmpty()) continue
                    val ordered = if (table == "todos") {
                        rows.sortedBy { raw ->
                            val obj = json.parseToJsonElement(raw) as JsonObject
                            if ((obj["kind"] as? JsonPrimitive)?.contentOrNull == TodoKind.COMPLETION.name) 1 else 0
                        }
                    } else rows
                    for (raw in ordered) {
                        val obj = json.parseToJsonElement(raw) as JsonObject
                        val rowKey = rowKeyOf(table, obj)
                        if (table == "todos") (obj["id"] as? JsonPrimitive)?.contentOrNull?.let(affectedTodoIds::add)
                        val stamped = stampRowJson(table, obj, stamp)
                        container.db.dao().deleteTombstone(table, rowKey)
                        upsertRow(table, stamped)
                        writtenByKey[table to rowKey] = stamped.toString()
                    }
                }

                // 3. Restore netWorthGoal in app_meta if changed.
                if (goalChanged) {
                    val meta = container.db.metaDao()
                    meta.put(AppMeta(GoalRepository.KEY, if (targetGoal == null || targetGoal <= 0L) "" else targetGoal.toString()))
                    meta.put(AppMeta(GoalRepository.AT_KEY, stamp.at.toString()))
                    meta.put(AppMeta(GoalRepository.CHANGE_ID_KEY, stamp.id))
                }
            }
        }
    }

    /**
     * When SKIP_STALE keeps a manually edited child row, also keep any parent row that would otherwise
     * be deleted so SQLite FK CASCADE never silently wipes out the user's manual edit on the child.
     */
    private fun protectSkippedParents(
        clean: List<UndoRowChange>,
        conflicts: List<StaleConflictItem>,
        allChanges: List<UndoRowChange>,
        isUndo: Boolean,
    ): List<UndoRowChange> {
        if (conflicts.isEmpty()) return clean
        val conflictKeys = conflicts.mapTo(HashSet()) { it.table to it.rowKey }
        val protectedParents = mutableSetOf<Pair<String, String>>()
        val changeByKey = allChanges.associateBy { it.table to it.rowKey }
        val queue = ArrayDeque(conflictKeys)
        while (queue.isNotEmpty()) {
            val key = queue.removeFirst()
            val ch = changeByKey[key] ?: continue
            val raw = ch.afterJson ?: ch.beforeJson ?: continue
            val obj = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: continue
            for (parent in parentKeysOf(ch.table, obj)) {
                if (protectedParents.add(parent)) queue.addLast(parent)
            }
        }
        return clean.filterNot { ch ->
            val wouldDelete = (isUndo && ch.op == "insert") || (!isUndo && ch.op == "delete")
            wouldDelete && (ch.table to ch.rowKey) in protectedParents
        }
    }

    private fun parentKeysOf(table: String, obj: JsonObject): List<Pair<String, String>> {
        fun id(field: String): String? = (obj[field] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)
        return when (table) {
            "checklistItems" -> listOfNotNull(id("todoId")?.let { "todos" to RowKey.of("todos", it) })
            "todos" -> listOfNotNull(
                id("sectionId")?.let { "todoSections" to RowKey.of("todoSections", it) },
                id("listId")?.let { "todoLists" to RowKey.of("todoLists", it) },
                id("repeatSourceId")?.let { "todos" to RowKey.of("todos", it) },
            )
            "todoSections" -> listOfNotNull(id("listId")?.let { "todoLists" to RowKey.of("todoLists", it) })
            "accounts" -> listOfNotNull(id("groupId")?.let { "groups" to RowKey.of("groups", it) })
            "valuations" -> listOfNotNull(id("accountId")?.let { "accounts" to RowKey.of("accounts", it) })
            "snapshotItems" -> listOfNotNull(
                id("snapshotId")?.let { "snapshots" to RowKey.of("snapshots", it) },
                id("accountId")?.let { "accounts" to RowKey.of("accounts", it) },
            )
            "flows" -> listOfNotNull(
                id("fromAccountId")?.let { "accounts" to RowKey.of("accounts", it) },
                id("toAccountId")?.let { "accounts" to RowKey.of("accounts", it) },
            )
            "notes" -> listOfNotNull(id("topicId")?.let { "noteTopics" to RowKey.of("noteTopics", it) })
            "noteSources" -> listOfNotNull(id("noteId")?.let { "notes" to RowKey.of("notes", it) })
            else -> emptyList()
        }
    }

    private fun partitionStale(
        changes: List<UndoRowChange>,
        currentSlice: DomainSlice,
        isUndo: Boolean,
    ): Pair<List<UndoRowChange>, List<StaleConflictItem>> {
        val clean = mutableListOf<UndoRowChange>()
        val conflicts = mutableListOf<StaleConflictItem>()
        for (ch in changes) {
            val currentRaw = currentSlice.tables[ch.table]?.get(ch.rowKey)
            val expectedRaw = if (isUndo) ch.afterJson else ch.beforeJson
            val isStale = when {
                expectedRaw == null -> currentRaw != null
                currentRaw == null -> true
                else -> !sameFingerprint(currentRaw, expectedRaw)
            }
            if (isStale) {
                conflicts += StaleConflictItem(ch.table, ch.rowKey, tableLabel(ch.table))
            } else {
                clean += ch
            }
        }
        return clean to conflicts
    }

    private fun sameFingerprint(currentRaw: String, expectedRaw: String): Boolean {
        val cur = runCatching { json.parseToJsonElement(currentRaw) as? JsonObject }.getOrNull() ?: return false
        val exp = runCatching { json.parseToJsonElement(expectedRaw) as? JsonObject }.getOrNull() ?: return false
        return cur["changeId"] == exp["changeId"] &&
            cur["changedAt"] == exp["changedAt"] &&
            cur["stateId"] == exp["stateId"] &&
            cur["stateAt"] == exp["stateAt"] &&
            cur["bodyRev"] == exp["bodyRev"] &&
            cur["revision"] == exp["revision"]
    }

    private fun stampRowJson(table: String, obj: JsonObject, stamp: ChangeStamp): JsonObject {
        val map = LinkedHashMap(obj)
        map["changedAt"] = JsonPrimitive(stamp.at)
        map["changeId"] = JsonPrimitive(stamp.id)
        if (table in STATE_TABLES) {
            map["stateAt"] = JsonPrimitive(stamp.at)
            map["stateId"] = JsonPrimitive(stamp.id)
        }
        // Bump optimistic concurrency counters so any open editor or alarm token immediately notices rollback.
        (map["bodyRev"] as? JsonPrimitive)?.longOrNull?.let { map["bodyRev"] = JsonPrimitive(it + 1) }
        (map["revision"] as? JsonPrimitive)?.longOrNull?.let { map["revision"] = JsonPrimitive(it + 1) }
        (map["stateSeq"] as? JsonPrimitive)?.longOrNull?.let { map["stateSeq"] = JsonPrimitive(it + 1) }
        return JsonObject(map)
    }

    private suspend fun propagateUndoToAdjacentActive(
        excludeIds: Set<String>,
        oldBeforeByKey: Map<Pair<String, String>, String>,
        writtenByKey: Map<Pair<String, String>, String>,
    ): List<UndoCheckpoint> {
        if (oldBeforeByKey.isEmpty() || writtenByKey.isEmpty()) return emptyList()
        return store.load().mapNotNull { other ->
            if (other.id in excludeIds || other.reverted) return@mapNotNull null
            var changed = false
            val nextChanges = other.changes.map { ch ->
                val key = ch.table to ch.rowKey
                val oldBefore = oldBeforeByKey[key]
                val written = writtenByKey[key]
                if (oldBefore != null && written != null && ch.afterJson != null && sameFingerprint(ch.afterJson, oldBefore)) {
                    changed = true
                    ch.copy(afterJson = written)
                } else {
                    ch
                }
            }
            if (changed) other.copy(changes = nextChanges) else null
        }
    }

    private suspend fun propagateRedoToAdjacentReverted(
        redoneId: String,
        oldAfterByKey: Map<Pair<String, String>, String>,
        writtenByKey: Map<Pair<String, String>, String>,
    ): List<UndoCheckpoint> {
        if (oldAfterByKey.isEmpty() || writtenByKey.isEmpty()) return emptyList()
        return store.load().mapNotNull { other ->
            if (other.id == redoneId || !other.reverted) return@mapNotNull null
            var changed = false
            val nextChanges = other.changes.map { ch ->
                val key = ch.table to ch.rowKey
                val oldAfter = oldAfterByKey[key]
                val written = writtenByKey[key]
                if (oldAfter != null && written != null && ch.beforeJson != null && sameFingerprint(ch.beforeJson, oldAfter)) {
                    changed = true
                    ch.copy(beforeJson = written)
                } else {
                    ch
                }
            }
            if (changed) other.copy(changes = nextChanges) else null
        }
    }

    private fun refreshAffectedWidgets(appliedTables: Set<String>, goalChanged: Boolean) {
        val ctx = store.appContext
        val scope = container.appScope
        if (goalChanged || appliedTables.any { it in ASSET_WIDGET_TABLES }) {
            runCatching { WidgetRefresh.request(ctx, scope, ::NetWorthWidget) }
        }
        if (appliedTables.any { it in TODO_WIDGET_TABLES }) {
            runCatching { WidgetRefresh.request(ctx, scope, ::TodoWidget) }
        }
        if (appliedTables.any { it in NOTE_WIDGET_TABLES }) {
            runCatching { WidgetRefresh.request(ctx, scope, ::NoteWidget) }
        }
        if ("countdowns" in appliedTables) {
            runCatching { WidgetRefresh.request(ctx, scope, ::CountdownWidget) }
        }
    }

    private fun rowKeyOf(table: String, obj: JsonObject): String =
        if (table == "healthProfile") "healthProfile#self" else CanonicalJson.rowKey(table, obj)

    private data class DomainSlice(
        val tables: Map<String, Map<String, String>>,
        val goal: Long?,
    )

    private suspend fun captureSlice(domain: UndoDomain): DomainSlice = withContext(Dispatchers.IO) {
        val db = container.db
        val tables = linkedMapOf<String, Map<String, String>>()
        var goal: Long? = null

        fun <T> putList(table: String, items: List<T>, serializer: KSerializer<T>) {
            val map = linkedMapOf<String, String>()
            for (item in items) {
                val el = json.encodeToJsonElement(serializer, item) as JsonObject
                map[rowKeyOf(table, el)] = el.toString()
            }
            tables[table] = map
        }

        if (domain == UndoDomain.ASSETS || domain == UndoDomain.ALL) {
            val d = db.dao()
            putList("groups", d.groups(), AccountGroup.serializer())
            putList("billCategories", d.billCategories(), BillCategoryRow.serializer())
            putList("accounts", d.accounts(), Account.serializer())
            putList("snapshots", d.snapshots(), Snapshot.serializer())
            putList("valuations", d.valuations(), Valuation.serializer())
            putList("snapshotItems", d.snapshotItems(), SnapshotItem.serializer())
            putList("flows", d.flows(), MoneyFlow.serializer())
            goal = db.metaDao().get(GoalRepository.KEY)?.toLongOrNull()?.takeIf { it > 0 }
        }
        if (domain == UndoDomain.TODOS || domain == UndoDomain.ALL) {
            val d = db.todoDao()
            putList("todoLists", d.allLists(), TodoList.serializer())
            putList("todoSections", d.allSections(), TodoSection.serializer())
            putList("todos", d.allTodos(), Todo.serializer())
            putList("checklistItems", d.allChecklist(), ChecklistItem.serializer())
        }
        if (domain == UndoDomain.LIFE || domain == UndoDomain.ALL) {
            val diary = db.diaryDao()
            putList("diaryEntries", diary.all(), DiaryEntry.serializer())
            putList("diaryDrafts", diary.allDrafts(), DiaryDraft.serializer())
            val habit = db.habitDao()
            putList("habits", habit.habits(), Habit.serializer())
            putList("habitChecks", habit.all(), HabitCheck.serializer())
            val health = db.healthDao()
            putList("healthProfile", health.allProfiles(), HealthProfile.serializer())
            putList("bodyMeasurements", health.all(), BodyMeasurement.serializer())
            putList("foodEntries", db.foodDao().all(), FoodEntry.serializer())
            putList("countdowns", db.countdownDao().all(), Countdown.serializer())
        }
        if (domain == UndoDomain.NOTES || domain == UndoDomain.ALL) {
            val note = db.noteDao()
            putList("noteTopics", note.allTopics(), NoteTopic.serializer())
            putList("notes", note.all(), Note.serializer())
            putList("noteSources", note.allSources(), NoteSource.serializer())
            putList("noteDrafts", note.allDrafts(), NoteDraft.serializer())
        }
        return@withContext DomainSlice(tables, goal)
    }

    private fun diffSlices(before: DomainSlice, after: DomainSlice): List<UndoRowChange> {
        val changes = mutableListOf<UndoRowChange>()
        for (table in FK_PARENT_FIRST) {
            val bMap = before.tables[table] ?: continue
            val aMap = after.tables[table] ?: continue
            for ((key, aVal) in aMap) {
                val bVal = bMap[key]
                if (bVal == null) {
                    changes += UndoRowChange(table, key, "insert", beforeJson = null, afterJson = aVal)
                } else if (bVal != aVal) {
                    changes += UndoRowChange(table, key, "update", beforeJson = bVal, afterJson = aVal)
                }
            }
            for ((key, bVal) in bMap) {
                if (key !in aMap) {
                    changes += UndoRowChange(table, key, "delete", beforeJson = bVal, afterJson = null)
                }
            }
        }
        return changes
    }

    private suspend fun upsertRow(table: String, obj: JsonObject) {
        val db = container.db
        when (table) {
            "groups" -> {
                val row = json.decodeFromJsonElement(AccountGroup.serializer(), obj)
                if (db.dao().group(row.id) == null) db.dao().insertGroup(row) else db.dao().updateGroup(row)
            }
            "billCategories" -> {
                val row = json.decodeFromJsonElement(BillCategoryRow.serializer(), obj)
                db.dao().putBillCategories(listOf(row))
            }
            "accounts" -> {
                val row = json.decodeFromJsonElement(Account.serializer(), obj)
                if (db.dao().account(row.id) == null) db.dao().insertAccount(row) else db.dao().updateAccount(row)
            }
            "snapshots" -> {
                val row = json.decodeFromJsonElement(Snapshot.serializer(), obj)
                if (db.dao().snapshot(row.id) == null) db.dao().insertSnapshot(row) else db.dao().updateSnapshot(row)
            }
            "valuations" -> {
                val row = json.decodeFromJsonElement(Valuation.serializer(), obj)
                if (db.dao().valuation(row.id) == null) db.dao().insertValuation(row) else db.dao().updateValuation(row)
            }
            "snapshotItems" -> {
                val row = json.decodeFromJsonElement(SnapshotItem.serializer(), obj)
                val existing = db.dao().itemsOfSnapshot(row.snapshotId).firstOrNull { it.accountId == row.accountId }
                if (existing != null) db.dao().deleteSnapshotItem(existing)
                db.dao().insertSnapshotItem(row)
            }
            "flows" -> {
                val row = json.decodeFromJsonElement(MoneyFlow.serializer(), obj)
                if (db.dao().flow(row.id) == null) db.dao().insertFlow(row) else db.dao().updateFlow(row)
            }
            "todoLists" -> {
                val row = json.decodeFromJsonElement(TodoList.serializer(), obj)
                if (db.todoDao().list(row.id) == null) db.todoDao().insertList(row) else db.todoDao().updateList(row)
            }
            "todoSections" -> {
                val row = json.decodeFromJsonElement(TodoSection.serializer(), obj)
                if (db.todoDao().section(row.id) == null) db.todoDao().insertSection(row) else db.todoDao().updateSection(row)
            }
            "todos" -> {
                val row = json.decodeFromJsonElement(Todo.serializer(), obj)
                if (db.todoDao().todo(row.id) == null) db.todoDao().insertTodo(row) else db.todoDao().updateTodo(row)
            }
            "checklistItems" -> {
                val row = json.decodeFromJsonElement(ChecklistItem.serializer(), obj)
                if (db.todoDao().checklistItem(row.id) == null) db.todoDao().insertChecklistItem(row) else db.todoDao().updateChecklistItem(row)
            }
            "diaryEntries" -> {
                val row = json.decodeFromJsonElement(DiaryEntry.serializer(), obj)
                // Handle unique live-date collision cleanly if a new entry was created for the same date.
                if (row.deletedAt == null) {
                    val live = db.diaryDao().liveByDate(row.date)
                    if (live != null && live.id != row.id) {
                        db.diaryDao().update(live.copy(deletedAt = row.changedAt, deleteBatch = newId(), bodyRev = live.bodyRev + 1, changedAt = row.changedAt, changeId = row.changeId))
                    }
                }
                if (db.diaryDao().entry(row.id) == null) db.diaryDao().insert(row) else db.diaryDao().update(row)
            }
            "diaryDrafts" -> {
                val row = json.decodeFromJsonElement(DiaryDraft.serializer(), obj)
                db.diaryDao().deleteDraft(row.id)
                db.diaryDao().insertDraft(row)
            }
            "habits" -> {
                val row = json.decodeFromJsonElement(Habit.serializer(), obj)
                db.habitDao().putHabits(listOf(row))
            }
            "habitChecks" -> {
                val row = json.decodeFromJsonElement(HabitCheck.serializer(), obj)
                db.habitDao().delete(row.date, row.habit)
                db.habitDao().insert(row)
            }
            "healthProfile" -> {
                val row = json.decodeFromJsonElement(HealthProfile.serializer(), obj)
                db.healthDao().putProfile(row)
            }
            "bodyMeasurements" -> {
                val row = json.decodeFromJsonElement(BodyMeasurement.serializer(), obj)
                val sameDate = db.healthDao().onDate(row.date)
                if (sameDate != null && sameDate.id != row.id) {
                    db.dao().putTombstone(deletedTombstone("bodyMeasurements", RowKey.of("bodyMeasurements", sameDate.id), row.changedAt))
                    db.healthDao().delete(sameDate.id)
                }
                if (db.healthDao().measurement(row.id) == null) db.healthDao().insert(row) else db.healthDao().update(row)
            }
            "foodEntries" -> {
                val row = json.decodeFromJsonElement(FoodEntry.serializer(), obj)
                if (db.foodDao().entry(row.id) == null) db.foodDao().insert(row) else db.foodDao().update(row)
            }
            "noteTopics" -> {
                val row = json.decodeFromJsonElement(NoteTopic.serializer(), obj)
                if (db.noteDao().topic(row.id) == null) db.noteDao().insertTopic(row)
                else db.noteDao().updateTopics(listOf(row))
            }
            "notes" -> {
                val row = json.decodeFromJsonElement(Note.serializer(), obj)
                if (db.noteDao().note(row.id) == null) db.noteDao().insert(row) else db.noteDao().update(row)
            }
            "noteSources" -> {
                val row = json.decodeFromJsonElement(NoteSource.serializer(), obj)
                db.noteDao().deleteSource(row.noteId, row.kind, row.ref)
                db.noteDao().insertSource(row)
            }
            "noteDrafts" -> {
                val row = json.decodeFromJsonElement(NoteDraft.serializer(), obj)
                db.noteDao().deleteDraft(row.id)
                db.noteDao().insertDraft(row)
            }
            "countdowns" -> {
                val row = json.decodeFromJsonElement(Countdown.serializer(), obj)
                if (db.countdownDao().get(row.id) == null) db.countdownDao().insert(row) else db.countdownDao().update(row)
            }
        }
    }

    private suspend fun deleteRow(table: String, obj: JsonObject) {
        val db = container.db
        when (table) {
            "groups" -> json.decodeFromJsonElement(AccountGroup.serializer(), obj).let { g ->
                db.dao().group(g.id)?.let { db.dao().deleteGroup(it) }
            }
            "billCategories" -> (obj["key"] as? JsonPrimitive)?.contentOrNull?.let { db.dao().deleteBillCategory(it) }
            "accounts" -> json.decodeFromJsonElement(Account.serializer(), obj).let { a ->
                db.dao().account(a.id)?.let { db.dao().deleteAccount(it) }
            }
            "snapshots" -> json.decodeFromJsonElement(Snapshot.serializer(), obj).let { s ->
                db.dao().snapshot(s.id)?.let { db.dao().deleteSnapshot(it) }
            }
            "valuations" -> json.decodeFromJsonElement(Valuation.serializer(), obj).let { v ->
                db.dao().valuation(v.id)?.let { db.dao().deleteValuation(it) }
            }
            "snapshotItems" -> json.decodeFromJsonElement(SnapshotItem.serializer(), obj).let { item ->
                db.dao().itemsOfSnapshot(item.snapshotId).firstOrNull { it.accountId == item.accountId }?.let {
                    db.dao().deleteSnapshotItem(it)
                }
            }
            "flows" -> json.decodeFromJsonElement(MoneyFlow.serializer(), obj).let { f ->
                db.dao().flow(f.id)?.let { db.dao().deleteFlow(it) }
            }
            "todoLists" -> (obj["id"] as? JsonPrimitive)?.contentOrNull?.let { db.todoDao().deleteListRow(it) }
            "todoSections" -> (obj["id"] as? JsonPrimitive)?.contentOrNull?.let { db.todoDao().deleteSectionRow(it) }
            "todos" -> (obj["id"] as? JsonPrimitive)?.contentOrNull?.let { db.todoDao().deleteTodoRow(it) }
            "checklistItems" -> (obj["id"] as? JsonPrimitive)?.contentOrNull?.let { db.todoDao().deleteChecklistItem(it) }
            "diaryEntries" -> (obj["id"] as? JsonPrimitive)?.contentOrNull?.let { db.diaryDao().deleteEntryRow(it) }
            "diaryDrafts" -> (obj["id"] as? JsonPrimitive)?.contentOrNull?.let { db.diaryDao().deleteDraft(it) }
            "habits" -> (obj["key"] as? JsonPrimitive)?.contentOrNull?.let { db.habitDao().deleteHabit(it) }
            "habitChecks" -> {
                val date = (obj["date"] as? JsonPrimitive)?.contentOrNull
                val habit = (obj["habit"] as? JsonPrimitive)?.contentOrNull
                if (date != null && habit != null) db.habitDao().delete(date, habit)
            }
            "healthProfile" -> db.healthDao().clearProfile()
            "bodyMeasurements" -> (obj["id"] as? JsonPrimitive)?.contentOrNull?.let { db.healthDao().delete(it) }
            "foodEntries" -> (obj["id"] as? JsonPrimitive)?.contentOrNull?.let { db.foodDao().delete(it) }
            "noteTopics" -> (obj["id"] as? JsonPrimitive)?.contentOrNull?.let { db.noteDao().deleteTopic(it) }
            "notes" -> (obj["id"] as? JsonPrimitive)?.contentOrNull?.let { db.noteDao().deleteNoteRow(it) }
            "noteSources" -> {
                val noteId = (obj["noteId"] as? JsonPrimitive)?.contentOrNull
                val kind = (obj["kind"] as? JsonPrimitive)?.contentOrNull
                val ref = (obj["ref"] as? JsonPrimitive)?.contentOrNull
                if (noteId != null && kind != null && ref != null) db.noteDao().deleteSource(noteId, kind, ref)
            }
            "noteDrafts" -> (obj["id"] as? JsonPrimitive)?.contentOrNull?.let { db.noteDao().deleteDraft(it) }
            "countdowns" -> (obj["id"] as? JsonPrimitive)?.contentOrNull?.let { db.countdownDao().delete(it) }
        }
    }

    companion object {
        private const val CROSS_LEDGER_BLOCKED_MSG = "该操作来自恢复备份或重置前的旧账本，无法跨账本撤回"
        private val STATE_TABLES = setOf("diaryEntries", "notes", "todos", "countdowns")
        private val ASSET_WIDGET_TABLES = setOf("groups", "billCategories", "accounts", "snapshots", "valuations", "snapshotItems", "flows")
        private val TODO_WIDGET_TABLES = setOf("todoLists", "todoSections", "todos", "checklistItems")
        private val NOTE_WIDGET_TABLES = setOf("noteTopics", "notes", "noteSources", "noteDrafts")

        /** Strict parent-first foreign-key order across all 23 synced Room tables. */
        internal val FK_PARENT_FIRST = listOf(
            "groups", "billCategories", "accounts", "snapshots", "valuations", "snapshotItems", "flows",
            "todoLists", "todoSections", "todos", "checklistItems",
            "diaryEntries", "diaryDrafts",
            "habits", "habitChecks",
            "healthProfile", "bodyMeasurements", "foodEntries",
            "noteTopics", "notes", "noteSources", "noteDrafts",
            "countdowns",
        )

        fun tableLabel(table: String): String = when (table) {
            "groups" -> "账户分组"
            "billCategories" -> "记账分类"
            "accounts" -> "资产账户"
            "snapshots", "snapshotItems" -> "资产盘点"
            "valuations" -> "账户估值"
            "flows" -> "账单/流水"
            "todoLists" -> "待办清单"
            "todoSections" -> "清单分组"
            "todos" -> "待办事项"
            "checklistItems" -> "待办子清单"
            "diaryEntries", "diaryDrafts" -> "日记"
            "habits", "habitChecks" -> "日常习惯"
            "healthProfile", "bodyMeasurements" -> "健康/体重"
            "foodEntries" -> "饮食记录"
            "noteTopics" -> "笔记主题"
            "notes", "noteSources", "noteDrafts" -> "笔记"
            "countdowns" -> "倒数日"
            else -> "本地记录"
        }
    }
}
