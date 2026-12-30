package com.assetboard.domain

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.assetboard.data.HabitCheck
import kotlinx.serialization.Serializable
import java.time.LocalDate

/**
 * One of the things checked off every day, outside the todo list. [key] is what each day's checks
 * store, so it never changes; [position] is the order they are shown in. [icon] names one of the
 * app's habit icons and [color] is ARGB.
 *
 * A habit belongs to the days from [addedOn] (null: from the start) up to the day before
 * [removedOn]: removing one keeps the days it was part of as they were, while a new one does not
 * show as missed on days before it existed.
 *
 * [rubric] is what counts as done, one condition a line, set by the user and only shown (a long
 * press on the battery cell): nothing checks it, the tap still decides.
 */
@Serializable
@Entity(tableName = "habits")
data class Habit(
    @PrimaryKey val key: String,
    val label: String,
    val icon: String,
    val color: Long,
    val position: Int,
    @ColumnInfo(name = "added_on") val addedOn: String? = null,
    @ColumnInfo(name = "removed_on") val removedOn: String? = null,
    @ColumnInfo(defaultValue = "''") val rubric: String = "",
    @ColumnInfo(name = "changed_at", defaultValue = "0") val changedAt: Long = 0,
    @ColumnInfo(name = "change_id", defaultValue = "''") val changeId: String = "",
) {
    val active: Boolean get() = removedOn == null

    /** The rubric's conditions, one per line, blank lines left out. */
    val conditions: List<String> get() = rubric.lines().map { it.trim() }.filter { it.isNotEmpty() }

    /** Whether [date] is one of this habit's days. */
    fun on(date: LocalDate): Boolean =
        (addedOn == null || !LocalDate.parse(addedOn).isAfter(date)) && (removedOn == null || date.isBefore(LocalDate.parse(removedOn)))

    companion object {
        /** The five the app starts with; their keys are the ones stored before habits could change. */
        val SUPPLEMENTS = Habit("supplements", "吃补剂", "medication", 0xFFD9822B, 0)
        val WORKOUT = Habit("workout", "健身", "fitness", 0xFFD0533F, 1)
        val DIET = Habit("diet", "控制饮食", "restaurant", 0xFF5E9B3A, 2)
        val WATER = Habit("water", "喝够水", "water", 0xFF3D8FD1, 3)
        val SLEEP = Habit("sleep", "早睡早起", "bedtime", 0xFF7A62C2, 4)
        val DEFAULTS = listOf(SUPPLEMENTS, WORKOUT, DIET, WATER, SLEEP)

        /** The battery has room for this many. */
        const val MAX_ACTIVE = 7
        const val MAX_LABEL = 8
        const val MAX_RUBRIC = 200

        /** [text] as a rubric is kept: each line trimmed, blank ones dropped. */
        fun cleanRubric(text: String): String = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")

        /**
         * The habits a day shows, in order: the ones it belonged to, and any checked that day
         * though since removed, so a record never loses a tick.
         */
        fun shownOn(date: LocalDate, all: List<Habit>, checked: Set<String>): List<Habit> =
            all.filter { it.on(date) || it.key in checked }.sortedBy { it.position }

        /**
         * Consecutive check-in days for [habit] up to [today]. Days marked `skipped == true`
         * (rest / leave days) neither increment nor interrupt the streak; if [today] itself has
         * not been checked yet, any active streak ending yesterday (or across rest days) stands.
         */
        fun streakUpTo(habit: Habit, today: LocalDate, checks: List<HabitCheck>): Int {
            val byDate = HashMap<LocalDate, HabitCheck>()
            var earliest: LocalDate? = null
            for (c in checks) {
                if (c.habit != habit.key) continue
                val d = runCatching { LocalDate.parse(c.date) }.getOrNull() ?: continue
                if (d.isAfter(today)) continue
                byDate[d] = c
                if (earliest == null || d.isBefore(earliest)) earliest = d
            }
            val minDate = earliest ?: return 0
            var streak = 0
            var d = today
            if (byDate[today] == null) {
                d = today.minusDays(1)
            }
            while (!d.isBefore(minDate)) {
                val row = byDate[d]
                when {
                    row != null && !row.skipped -> streak++
                    row != null && row.skipped -> Unit
                    else -> break
                }
                d = d.minusDays(1)
            }
            return streak
        }
    }
}

/** A day's habits, which of them were checked and which had the day off. */
data class HabitDay(val shown: List<Habit>, val checked: Set<String>, val skipped: Set<String> = emptySet()) {
    val done: Int get() = shown.count { it.key in checked }
    /** The habits the day asked for: a rest day takes one out. */
    val due: Int get() = shown.count { it.key !in skipped }
}

/**
 * Cumulative check-in progress for one habit up to a given date.
 * Drives the diary's 4-petal bloom glyph: more days light up more petals and deepen the color.
 */
data class HabitProgress(
    val days: Int,
    /** Lit petals 0..4: 0 untouched, 1 (1..6d), 2 (7..20d), 3 (21..59d), 4 (60d+). */
    val petals: Int,
    /** Continuous 0f..1f depth curve so color visibly deepens with consistency. */
    val intensity: Float,
    /** 100+ cumulative check-ins unlocks a golden core highlight. */
    val milestone: Boolean,
) {
    companion object {
        fun of(days: Int): HabitProgress {
            val d = days.coerceAtLeast(0)
            val petals = when {
                d == 0 -> 0
                d < 7 -> 1
                d < 21 -> 2
                d < 60 -> 3
                else -> 4
            }
            val intensity = when {
                d == 0 -> 0f
                d < 7 -> 0.30f + (d - 1) * (0.14f / 6f)
                d < 21 -> 0.46f + (d - 7) * (0.18f / 14f)
                d < 60 -> 0.66f + (d - 21) * (0.20f / 39f)
                d < 100 -> 0.88f + (d - 60) * (0.12f / 40f)
                else -> 1f
            }
            return HabitProgress(
                days = d,
                petals = petals,
                intensity = intensity.coerceIn(0f, 1f),
                milestone = d >= 100,
            )
        }
    }
}

/** A day's mood: five faces, stored as 1 to 5. Shown only; nothing counts it. */
enum class Mood(val value: Int, val emoji: String, val label: String) {
    AWFUL(1, "😣", "难受"),
    LOW(2, "😔", "低落"),
    CALM(3, "🙂", "平静"),
    HAPPY(4, "😊", "开心"),
    GREAT(5, "🥰", "超开心");

    companion object {
        fun of(value: Int?): Mood? = entries.firstOrNull { it.value == value }
    }
}
