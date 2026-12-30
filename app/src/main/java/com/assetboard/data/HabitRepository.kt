package com.assetboard.data

import com.assetboard.domain.AppClock
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.withTransaction
import com.assetboard.domain.Habit
import com.assetboard.domain.HabitDay
import com.assetboard.domain.LedgerException
import com.assetboard.domain.todo.TodoViews
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID

/**
 * One daily habit on one day: done, or [skipped] (a rest day, which neither counts as done nor as
 * missed). A row exists only while it is one of the two.
 */
@Serializable
@Entity(tableName = "habit_checks", primaryKeys = ["date", "habit"])
data class HabitCheck(
    val date: String,
    /** [Habit.key]. */
    val habit: String,
    @ColumnInfo(name = "checked_at") val checkedAt: Long,
    @ColumnInfo(defaultValue = "0") val skipped: Boolean = false,
    @ColumnInfo(name = "changed_at", defaultValue = "0") val changedAt: Long = 0,
    @ColumnInfo(name = "change_id", defaultValue = "''") val changeId: String = "",
)

data class HabitCheckCount(
    val habit: String,
    val count: Int,
)

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits ORDER BY position") fun observeHabits(): Flow<List<Habit>>
    @Query("SELECT * FROM habits ORDER BY position") suspend fun habits(): List<Habit>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putHabits(items: List<Habit>)
    @Query("DELETE FROM habits WHERE `key` = :key") suspend fun deleteHabit(key: String)
    @Query("SELECT COUNT(*) FROM habit_checks WHERE habit = :habit AND skipped = 0") suspend fun checksOf(habit: String): Int
    @Query("SELECT * FROM habit_checks WHERE habit = :habit") suspend fun checksOfHabit(habit: String): List<HabitCheck>
    @Query("DELETE FROM habit_checks WHERE habit = :habit") suspend fun deleteChecksOf(habit: String)
    @Query("DELETE FROM habits") suspend fun clearHabits()

    @Query("SELECT habit FROM habit_checks WHERE date = :date AND skipped = 0") fun observeOn(date: String): Flow<List<String>>
    @Query("SELECT habit FROM habit_checks WHERE date = :date AND skipped = 1") fun observeSkippedOn(date: String): Flow<List<String>>
    @Query("SELECT habit, COUNT(*) AS count FROM habit_checks WHERE skipped = 0 AND date <= :upToDate GROUP BY habit")
    fun observeCountsUpTo(upToDate: String): Flow<List<HabitCheckCount>>
    @Query("SELECT * FROM habit_checks WHERE date <= :upToDate")
    fun observeChecksUpTo(upToDate: String): Flow<List<HabitCheck>>
    @Query("SELECT MIN(date) FROM habit_checks WHERE skipped = 0") fun observeFirstDate(): Flow<String?>
    @Query("SELECT * FROM habit_checks WHERE date = :date AND habit = :habit") suspend fun row(date: String, habit: String): HabitCheck?
    @Query("DELETE FROM habit_checks WHERE date = :date AND habit = :habit") suspend fun delete(date: String, habit: String)
    @Insert suspend fun insert(check: HabitCheck)

    @Query("SELECT * FROM habit_checks") suspend fun all(): List<HabitCheck>
    @Insert suspend fun insertAll(items: List<HabitCheck>)
    @Query("DELETE FROM habit_checks") suspend fun clear()
}

/**
 * The daily habits and their checks. Only today can be checked: the day is taken from the clock at
 * the moment of the tap, so after midnight every habit starts unchecked again and yesterday's
 * record stays as it was.
 *
 * Until habits are first edited the table is empty and [Habit.DEFAULTS] stand in for it; the
 * first edit writes them out. That covers new installs, upgrades and backups from before habits
 * could change in one rule.
 */
class HabitRepository(
    private val db: AppDatabase,
    private val gate: WriteGate,
    private val clock: () -> Long = AppClock::millis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    private val dao = db.habitDao()

    fun today(): LocalDate = TodoViews.localDate(clock(), zone())

    /** Every habit there is or was, in order. */
    fun observeAll(): Flow<List<Habit>> = dao.observeHabits().map { it.ifEmpty { Habit.DEFAULTS } }

    /** The habits checked off from today on, in order. */
    fun observeActive(): Flow<List<Habit>> = observeAll().map { all -> all.filter { it.active } }

    /** The keys checked on [date]. */
    fun observe(date: LocalDate): Flow<Set<String>> = dao.observeOn(date.toString()).map { it.toSet() }

    /** The keys skipped on [date]: a rest day for them. */
    fun observeSkipped(date: LocalDate): Flow<Set<String>> = dao.observeSkippedOn(date.toString()).map { it.toSet() }

    /** What [date] shows: its habits, its checks and its rest days. */
    fun observeDay(date: LocalDate): Flow<HabitDay> =
        combine(observeAll(), observe(date), observeSkipped(date)) { all, checked, skipped ->
            HabitDay(Habit.shownOn(date, all, checked), checked, skipped)
        }

    /** The first day anything was checked: days from then on show their record, even an empty one. */
    fun observeFirstDate(): Flow<LocalDate?> = dao.observeFirstDate().map { it?.let(LocalDate::parse) }

    /** Cumulative check-in days per habit up to and including [date], excluding rest days. */
    fun observeTotalDaysUpTo(date: LocalDate): Flow<Map<String, Int>> =
        dao.observeCountsUpTo(date.toString()).map { rows -> rows.associate { it.habit to it.count } }

    /** Consecutive check-in streak per habit up to [date], skipping rest days without breaking streaks. */
    fun observeStreaksUpTo(date: LocalDate): Flow<Map<String, Int>> =
        combine(observeAll(), dao.observeChecksUpTo(date.toString())) { all, checks ->
            all.associate { h -> h.key to Habit.streakUpTo(h, date, checks) }
        }

    /** Checks [habit] for today, or unchecks it; a skipped one becomes checked. Returns whether it is now checked. */
    suspend fun toggle(habit: Habit, displayedDate: LocalDate? = null): Boolean = gate.write {
        db.withTransaction {
            val day = today()
            if (displayedDate != null && displayedDate != day) throw LedgerException("日期已变化，请回到今天再打卡")
            if (current().none { it.key == habit.key && it.on(day) }) throw LedgerException("这项指标今天不可打卡")
            toggleRow(day.toString(), habit.key, skip = false)
        }
    }

    /**
     * Explicit check-in or make-up check-in for [date] (today or within the past [MAX_MAKEUP_DAYS] days).
     */
    suspend fun toggleOnDate(habit: Habit, date: LocalDate): Boolean = gate.write {
        db.withTransaction {
            validateTargetDate(date)
            if (current().none { it.key == habit.key && it.on(date) }) throw LedgerException("这项指标当天不可打卡")
            toggleRow(date.toString(), habit.key, skip = false)
        }
    }

    /**
     * Makes today a rest day for [habit], or takes the rest day back; a checked one is skipped
     * instead. Returns whether it is now skipped.
     */
    suspend fun toggleSkip(habit: Habit): Boolean = gate.write {
        val date = today().toString()
        db.withTransaction {
            toggleRow(date, habit.key, skip = true)
        }
    }

    /**
     * Marks or unmarks [date] (today or within the past [MAX_MAKEUP_DAYS] days) as a rest/leave day for [habit].
     */
    suspend fun toggleSkipOnDate(habit: Habit, date: LocalDate): Boolean = gate.write {
        db.withTransaction {
            validateTargetDate(date)
            if (current().none { it.key == habit.key && it.on(date) }) throw LedgerException("这项指标当天不可设为休息")
            toggleRow(date.toString(), habit.key, skip = true)
        }
    }

    private fun validateTargetDate(day: LocalDate) {
        val today = today()
        if (day.isAfter(today)) throw LedgerException("未来的日期还不能打卡")
        if (ChronoUnit.DAYS.between(day, today) > MAX_MAKEUP_DAYS) {
            throw LedgerException("只能补最近 $MAX_MAKEUP_DAYS 天内的打卡")
        }
    }

    private suspend fun toggleRow(date: String, habitKey: String, skip: Boolean): Boolean {
        val row = dao.row(date, habitKey)
        val now = clock()
        if (row != null) dao.delete(date, habitKey)
        val shouldInsert = if (skip) (row == null || !row.skipped) else (row == null || row.skipped)
        return if (shouldInsert) {
            val stamp = ChangeStamps.stamp(now)
            dao.insert(HabitCheck(date, habitKey, now, skipped = skip, changedAt = stamp.at, changeId = stamp.id))
            true
        } else {
            // Unchecking is a physical delete: without a tombstone it could never sync out.
            db.dao().putTombstone(deletedTombstone("habitChecks", RowKey.of("habitChecks", date, habitKey), now))
            false
        }
    }

    /** Adds a habit at the end, counted from today; returns its key. */
    suspend fun add(label: String, icon: String, color: Long, rubric: String = ""): String = gate.write {
        val name = checkLabel(label)
        val what = checkRubric(rubric)
        db.withTransaction {
            val all = current()
            if (all.count { it.active } >= Habit.MAX_ACTIVE) throw LedgerException("每日打卡最多 ${Habit.MAX_ACTIVE} 项")
            val stamp = ChangeStamps.stamp(clock())
            val key = UUID.randomUUID().toString()
            val fresh = Habit(
                key, name, icon, color, (all.maxOfOrNull { it.position } ?: -1) + 1,
                addedOn = today().toString(), rubric = what, changedAt = stamp.at, changeId = stamp.id,
            )
            // The five built in become rows here for the first time; they take the same stamp.
            dao.putHabits((all + fresh).map { if (it.changedAt == 0L) it.copy(changedAt = stamp.at, changeId = stamp.id) else it })
            key
        }
    }

    /** Renames, restyles or re-rubrics a habit; the days it was already part of show the change too. */
    suspend fun update(key: String, label: String, icon: String, color: Long, rubric: String? = null) = gate.write {
        val name = checkLabel(label)
        val what = rubric?.let(::checkRubric)
        db.withTransaction {
            val all = current()
            val h = all.firstOrNull { it.key == key && it.active } ?: throw LedgerException("这项打卡已经不在了")
            val stamp = ChangeStamps.stamp(clock())
            dao.putHabits(
                all.map {
                    when {
                        it.key == key -> h.copy(
                            label = name, icon = icon, color = color, rubric = what ?: h.rubric,
                            changedAt = stamp.at, changeId = stamp.id,
                        )
                        it.changedAt == 0L -> it.copy(changedAt = stamp.at, changeId = stamp.id)
                        else -> it
                    }
                },
            )
        }
    }

    /** Puts the active habits in the order of [keys]; removed ones keep their places after them. */
    suspend fun reorder(keys: List<String>) = gate.write {
        db.withTransaction {
            val all = current()
            val active = keys.mapNotNull { k -> all.firstOrNull { it.key == k && it.active } }
            val rest = all.filter { it !in active }
            val stamp = ChangeStamps.stamp(clock())
            val old = all.associate { it.key to it.position }
            dao.putHabits((active + rest).mapIndexed { i, h ->
                if (old.getValue(h.key) != i || h.changedAt == 0L) {
                    h.copy(position = i, changedAt = stamp.at, changeId = stamp.id)
                } else h.copy(position = i)
            })
        }
    }

    /**
     * Takes a habit off from today. One never checked goes entirely; one with checks stays in the
     * days it was part of, today too if it was checked today.
     */
    suspend fun remove(key: String) = gate.write {
        db.withTransaction {
            val all = current()
            if (all.count { it.active } <= 1) throw LedgerException("至少留一项每日打卡")
            val h = all.firstOrNull { it.key == key && it.active } ?: return@withTransaction
            val now = clock()
            val stamp = ChangeStamps.stamp(now)
            dao.putHabits(all.map { if (it.changedAt == 0L) it.copy(changedAt = stamp.at, changeId = stamp.id) else it })
            // Rest days alone do not keep a habit: it goes with them.
            if (dao.checksOf(key) == 0) {
                for (c in dao.checksOfHabit(key)) {
                    db.dao().putTombstone(deletedTombstone("habitChecks", RowKey.of("habitChecks", c.date, c.habit), now))
                }
                db.dao().putTombstone(deletedTombstone("habits", RowKey.of("habits", key), now))
                dao.deleteChecksOf(key)
                dao.deleteHabit(key)
            } else {
                dao.putHabits(listOf(h.copy(removedOn = today().toString(), changedAt = stamp.at, changeId = stamp.id)))
            }
        }
    }

    /** The table as it stands, the defaults written out if it has never been edited. */
    private suspend fun current(): List<Habit> = dao.habits().ifEmpty { Habit.DEFAULTS }

    private fun checkLabel(label: String): String {
        val name = label.trim()
        if (name.isEmpty()) throw LedgerException("给这项打卡起个名字")
        if (name.length > Habit.MAX_LABEL) throw LedgerException("名字最多 ${Habit.MAX_LABEL} 个字")
        return name
    }

    private fun checkRubric(rubric: String): String {
        val clean = Habit.cleanRubric(rubric)
        if (clean.length > Habit.MAX_RUBRIC) throw LedgerException("打卡标准最多 ${Habit.MAX_RUBRIC} 个字")
        return clean
    }

    companion object {
        const val MAX_MAKEUP_DAYS = 7L

        fun canMakeUp(date: LocalDate, today: LocalDate): Boolean =
            !date.isAfter(today) && ChronoUnit.DAYS.between(date, today) <= MAX_MAKEUP_DAYS
    }
}
