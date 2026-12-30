package com.assetboard.data

import com.assetboard.domain.AppClock
import com.assetboard.domain.Countdowns
import com.assetboard.domain.LedgerException
import com.assetboard.domain.ensure
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * Countdowns, written under the write gate like everything else that is backed up. A delete
 * removes the row outright and hands it back, for the undo bar to put back as it was.
 * [onChanged] fires after every write (it refreshes the home-screen widget).
 */
class CountdownRepository(
    private val db: AppDatabase,
    private val gate: WriteGate,
    private val clock: () -> Long = AppClock::millis,
    private val onChanged: () -> Unit = {},
) {
    private val dao = db.countdownDao()

    fun observe(): Flow<List<Countdown>> = dao.observeAll()
    suspend fun all(): List<Countdown> = dao.all()
    suspend fun get(id: String): Countdown? = dao.get(id)

    private suspend fun <T> write(block: suspend () -> T): T {
        val result = gate.write { block() }
        onChanged()
        return result
    }

    /** A new countdown when [id] is null, else that one changed; returns its id. */
    suspend fun save(
        id: String?,
        title: String,
        date: LocalDate,
        yearly: Boolean,
        pinned: Boolean,
        lunar: Boolean = false,
        remindDaysBefore: Int? = null,
    ): String = write {
        val clean = checkTitle(title)
        ensure(remindDaysBefore == null || remindDaysBefore in 0..365) { "提前提醒天数不合法" }
        val effectiveLunar = yearly && lunar
        val now = clock()
        val stamp = ChangeStamps.stamp(now)
        val old = if (id == null) null else dao.get(id) ?: throw LedgerException("这个倒数日已被删除")
        val dateChanged = old != null && (old.date != date.toString() || old.yearly != yearly || old.lunar != effectiveLunar || old.remindDaysBefore != remindDaysBefore)
        val nextReminded = if (dateChanged) null else old?.remindedTarget
        val stateChanged = old == null || old.pinned != pinned || old.remindedTarget != nextReminded
        val c = if (old == null) {
            Countdown(
                id = newId(), title = clean, date = date.toString(), yearly = yearly, pinned = pinned,
                createdAt = now, updatedAt = now,
                changedAt = stamp.at, changeId = stamp.id,
                stateAt = if (stateChanged) stamp.at else 0, stateId = if (stateChanged) stamp.id else "",
                lunar = effectiveLunar, remindDaysBefore = remindDaysBefore, remindedTarget = null,
            ).also { dao.insert(it) }
        } else {
            old.copy(
                title = clean, date = date.toString(), yearly = yearly,
                lunar = effectiveLunar, remindDaysBefore = remindDaysBefore, remindedTarget = nextReminded,
                pinned = pinned, updatedAt = now,
                changedAt = stamp.at, changeId = stamp.id,
                stateAt = if (stateChanged) stamp.at else old.stateAt,
                stateId = if (stateChanged) stamp.id else old.stateId,
            ).also { dao.update(it) }
        }
        if (c.pinned) dao.unpinOthers(c.id, stamp.at, stamp.id)
        c.id
    }

    suspend fun setPinned(id: String, pinned: Boolean) = write {
        val old = dao.get(id) ?: throw LedgerException("这个倒数日已被删除")
        if (old.pinned == pinned) return@write
        val now = clock()
        val stamp = ChangeStamps.stamp(now)
        // Pinned is a state field: it moves the state stamp only (§1.2) and never touches updatedAt.
        dao.update(old.copy(pinned = pinned, stateAt = stamp.at, stateId = stamp.id))
        if (pinned) dao.unpinOthers(id, stamp.at, stamp.id)
    }

    /** Atomically toggles pinned state in a single transaction, unpinning others when pinning. */
    suspend fun togglePinned(id: String): Boolean = write {
        val old = dao.get(id) ?: throw LedgerException("这个倒数日已被删除")
        val next = !old.pinned
        val now = clock()
        val stamp = ChangeStamps.stamp(now)
        dao.update(old.copy(pinned = next, stateAt = stamp.at, stateId = stamp.id))
        if (next) dao.unpinOthers(id, stamp.at, stamp.id)
        next
    }

    /** Records that [targetDate] occurrence reminder was delivered; moves only the state stamp (§1.2). */
    suspend fun markReminded(id: String, targetDate: LocalDate, duringRestore: Boolean = false) {
        val action: suspend () -> Unit = {
            val old = dao.get(id)
            val target = targetDate.toString()
            if (old != null && old.remindedTarget != target) {
                val stamp = ChangeStamps.stamp(clock())
                dao.update(old.copy(remindedTarget = target, stateAt = stamp.at, stateId = stamp.id))
            }
        }
        if (duringRestore) action() else gate.write { action() }
    }

    /** Removes it and returns the row, for [restore]; null when it was already gone. */
    suspend fun delete(id: String): Countdown? = write {
        val now = clock()
        dao.get(id)?.also {
            db.dao().putTombstone(deletedTombstone("countdowns", RowKey.of("countdowns", it.id), now))
            dao.delete(id)
        }
    }

    /** Puts a deleted countdown back as it was, as a new change (§5.4); it loses the pin if another took it meanwhile. */
    suspend fun restore(c: Countdown) = write {
        db.dao().deleteTombstone("countdowns", RowKey.of("countdowns", c.id))
        if (dao.get(c.id) != null) return@write
        val now = clock()
        val stamp = ChangeStamps.stamp(now)
        val pinTaken = c.pinned && dao.all().any { it.pinned }
        val restored = if (pinTaken) c.copy(pinned = false) else c
        dao.insert(
            restored.copy(
                changedAt = stamp.at, changeId = stamp.id,
                stateAt = if (pinTaken != c.pinned || c.stateAt == 0L) stamp.at else c.stateAt,
                stateId = if (pinTaken != c.pinned || c.stateAt == 0L) stamp.id else c.stateId,
            ),
        )
    }

    companion object {
        fun checkTitle(title: String): String {
            val clean = title.trim().replace('\n', ' ')
            ensure(clean.isNotEmpty()) { "请填写名称" }
            ensure(clean.length <= Countdowns.MAX_TITLE) { "名称最多 ${Countdowns.MAX_TITLE} 个字" }
            return clean
        }

        /** What [save] would have allowed, for a restore. */
        fun checkBackup(items: List<Countdown>) {
            ensure(items.map { it.id }.toSet().size == items.size) { "备份里有重复的倒数日" }
            for (c in items) {
                ensure(Countdowns.parse(c.date) != null) { "备份里有日期无效的倒数日" }
                ensure(c.title.isNotBlank() && c.title.length <= Countdowns.MAX_TITLE) { "备份里有名称无效的倒数日" }
                ensure(c.remindDaysBefore == null || c.remindDaysBefore in 0..365) { "备份里有提醒天数无效的倒数日" }
            }
            ensure(items.count { it.pinned } <= 1) { "备份里有多个置顶的倒数日" }
        }
    }
}
