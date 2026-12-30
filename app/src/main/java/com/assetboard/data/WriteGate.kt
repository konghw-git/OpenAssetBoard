package com.assetboard.data

import androidx.room.withTransaction
import com.assetboard.domain.LedgerException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext

/**
 * The data epoch an operation was started under. Bound where the operation originates (a
 * ViewModel's creation, a notification or widget token, a worker's start) and carried through the
 * coroutine context, so an operation that began before a restore can never write into the
 * restored data.
 */
class Epoch(val value: Long) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<Epoch>

    override fun toString() = "Epoch($value)"
}

/** Thrown for writes that arrive while a restore holds the gate, or that carry a stale epoch. */
open class WriteRejected(message: String) : LedgerException(message)

/** The gate is held by a restore; unsaved diary text stays pending for the coordinator to commit. */
class RestoreInProgress : WriteRejected(WriteGate.MSG_RESTORING)

/**
 * A read-write gate around every repository transaction. Ordinary writes hold the read side and
 * may run concurrently; a restore holds the write side. While a restore is pending or running,
 * new writes are rejected immediately rather than queued.
 */
class WriteGate(
    private val db: AppDatabase,
    /** Debug builds crash on a write without an epoch; release builds reject it. */
    private val crashOnMissingEpoch: Boolean,
) {
    private val lock = Any()
    private var readers = 0
    private var restoring = false
    private var drained: CompletableDeferred<Unit>? = null

    @Volatile private var cachedEpoch: Long? = null
    @Volatile private var cachedReplacedAtEpoch: Long? = null
    private var stampsLoaded = false

    /**
     * Called after a repository transaction commits (the account manager debounces an upload).
     * Never allowed to fail the write that already landed.
     */
    @Volatile var onCommitted: (() -> Unit)? = null

    private val _frozen = MutableStateFlow(false)
    /** True from the moment a restore starts until it has finished, successfully or not. */
    val frozen: StateFlow<Boolean> = _frozen.asStateFlow()

    /**
     * The current epoch, for binding at an operation's origin. Never call this at the moment of
     * writing: that would let an old operation pass as a new one.
     */
    fun epochNow(): Long {
        cachedEpoch?.let { return it }
        // Plain SQLite read: callable from any thread, unlike Room's DAO methods.
        val value = db.openHelper.readableDatabase.query("SELECT value FROM app_meta WHERE `key` = '$KEY_EPOCH'").use { c ->
            if (c.moveToFirst()) c.getString(0).toLong() else 0L
        }
        cachedEpoch = value
        return value
    }

    fun bound(): Epoch = Epoch(epochNow())

    /**
     * A database opened for a profile starts with no epoch of its own. Give it one no other
     * profile on this device has used, before any alarm or widget token can be minted from it.
     */
    fun ensureEpochAtLeast(value: Long) {
        val previous = epochNow()
        val hasReplaced = cachedReplacedAtEpoch != null ||
            db.openHelper.readableDatabase.query("SELECT value FROM app_meta WHERE `key` = '$KEY_REPLACED_AT_EPOCH'").use { it.moveToFirst() }
        if (!hasReplaced) {
            // Older builds tagged drafts with the current session's epoch. Accept that last session
            // on upgrade; a new database must never inherit drafts left behind by another file.
            db.openHelper.writableDatabase.execSQL(
                "INSERT OR IGNORE INTO app_meta(`key`, value) VALUES(?, ?)",
                arrayOf(KEY_REPLACED_AT_EPOCH, (if (previous == 0L) value else previous).toString()),
            )
            cachedReplacedAtEpoch = null
        }
        if (previous >= value) return
        db.openHelper.writableDatabase.execSQL(
            "INSERT OR REPLACE INTO app_meta(`key`, value) VALUES(?, ?)",
            arrayOf(KEY_EPOCH, value.toString()),
        )
        cachedEpoch = value
    }

    internal fun replacedAtEpochNow(): Long {
        cachedReplacedAtEpoch?.let { return it }
        val value = db.openHelper.readableDatabase.query("SELECT value FROM app_meta WHERE `key` = '$KEY_REPLACED_AT_EPOCH'").use { c ->
            if (c.moveToFirst()) c.getString(0).toLongOrNull() else null
        } ?: epochNow()
        cachedReplacedAtEpoch = value
        return value
    }

    /** The oldest session whose device-local drafts still refer to this ledger. */
    internal suspend fun acceptsDraft(draftEpoch: Long, editorEpoch: Long): Boolean {
        val since = replacedAtEpochNow()
        return draftEpoch in since..editorEpoch && editorEpoch == epochNow()
    }

    /** Runs [block] in one transaction under the read side of the gate, after the epoch check. */
    suspend fun <T> write(block: suspend () -> T): T {
        val epoch = coroutineContext[Epoch]
        if (epoch == null) {
            if (crashOnMissingEpoch) throw IllegalStateException("write without a bound epoch")
            throw WriteRejected("内部错误：写入缺少数据纪元，本次操作未保存")
        }
        synchronized(lock) {
            if (restoring) throw RestoreInProgress()
            readers++
        }
        try {
            if (epoch.value != epochNow()) throw WriteRejected(MSG_STALE)
            val result = db.withTransaction {
                if (!stampsLoaded) {
                    observeStoredStamps()
                    stampsLoaded = true
                }
                block()
            }
            runCatching { onCommitted?.invoke() }
            return result
        } finally {
            synchronized(lock) {
                readers--
                if (readers == 0) drained?.complete(Unit)
            }
        }
    }

    private fun observeStoredStamps() {
        val tables = listOf(
            "account_groups", "bill_categories", "accounts", "snapshots", "valuations", "snapshot_items", "flows",
            "todo_lists", "todo_sections", "todos", "checklist_items", "diary_entries", "diary_drafts",
            "habit_checks", "habits", "health_profile", "body_measurements", "food_entries", "note_topics",
            "notes", "note_sources", "note_drafts", "countdowns",
        )
        val queries = tables.map { "SELECT MAX(changed_at) AS stamp FROM `$it`" } +
            listOf("todos", "diary_entries", "notes", "countdowns").map { "SELECT MAX(state_at) AS stamp FROM `$it`" } +
            listOf(
                "SELECT MAX(deleted_at) AS stamp FROM tombstones",
                "SELECT CAST(value AS INTEGER) AS stamp FROM app_meta WHERE `key` IN ('net_worth_goal_at', 'currency_at')",
            )
        db.openHelper.readableDatabase.query("SELECT MAX(stamp) FROM (${queries.joinToString(" UNION ALL ")})").use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) ChangeStamps.observe(cursor.getLong(0))
        }
    }

    // ------------------------------------------------------------ restore side

    /**
     * Stops new writes, then waits for the running ones. Only [RestoreCoordinator] calls this.
     * Cancelled while waiting, it unfreezes again: the caller never got the gate to release.
     */
    internal suspend fun freeze() {
        val wait: CompletableDeferred<Unit>
        synchronized(lock) {
            check(!restoring) { "restore already running" }
            restoring = true
            wait = CompletableDeferred<Unit>().also { if (readers == 0) it.complete(Unit) }
            drained = wait
        }
        _frozen.value = true
        try {
            wait.await()
        } catch (e: Throwable) {
            unfreeze()
            throw e
        }
    }

    internal fun unfreeze() {
        synchronized(lock) {
            restoring = false
            drained = null
        }
        _frozen.value = false
    }

    /** Called inside the restore transaction, which holds the write side. */
    internal suspend fun bumpEpochInTransaction(replacingLedger: Boolean = false): Long {
        val next = (db.metaDao().get(KEY_EPOCH)?.toLong() ?: 0L) + 1
        db.metaDao().put(AppMeta(KEY_EPOCH, next.toString()))
        if (replacingLedger) db.metaDao().put(AppMeta(KEY_REPLACED_AT_EPOCH, next.toString()))
        return next
    }

    /** After the restore transaction committed. */
    internal fun epochCommitted(value: Long) {
        cachedEpoch = value
        cachedReplacedAtEpoch = null
    }

    /** After a rolled-back restore: forget the cache so the next read sees the database. */
    internal fun invalidateCache() {
        cachedEpoch = null
        cachedReplacedAtEpoch = null
    }

    companion object {
        const val KEY_EPOCH = "data_epoch"
        private const val KEY_REPLACED_AT_EPOCH = "last_ledger_replacement_epoch"
        const val MSG_RESTORING = "正在恢复数据，本次操作未保存"
        const val MSG_STALE = "数据已恢复，本次操作未保存"
    }
}
