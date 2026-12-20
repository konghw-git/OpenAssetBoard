package com.assetboard.domain.todo

import com.assetboard.domain.AppClock
import java.time.ZonedDateTime
import com.assetboard.data.ChecklistItem
import com.assetboard.data.Todo
import com.assetboard.data.TodoKind
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

enum class TodoView(val label: String) { INBOX("收件箱"), TODAY("今天"), UPCOMING("计划"), SOMEDAY("以后再说"), LOGBOOK("日志") }

/** One row of a view. [done] rows are finished today and shown greyed until the day ends. */
data class ViewRow(val todo: Todo, val done: Boolean, val overdue: Boolean)

/**
 * Progress of today's view at two granularities:
 * - top-level todos ([todoDone] / [todoTotal]);
 * - fine-grained steps ([itemDone] / [itemTotal]), where each checklist item counts as one small
 *   todo and a todo without checklist items counts as one step itself.
 */
data class TodayProgress(
    val todoDone: Int,
    val todoTotal: Int,
    val itemDone: Int,
    val itemTotal: Int,
    val hasChecklist: Boolean,
) {
    val showDual: Boolean get() = todoTotal > 0 && hasChecklist
}

enum class TodoStampKind { COMPLETED, EDITED, CREATED }

/** A user-facing timestamp on a todo or checklist item. */
data class TodoStamp(val at: Long, val kind: TodoStampKind)

/**
 * View membership, ordering and counts. Lists, the widget and the entry counts all call these,
 * so they never disagree. Every function takes "today" explicitly.
 */
object TodoViews {
    fun parse(date: String?): LocalDate? = date?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    fun localDate(at: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()

    /** Undeleted, unfinished: an ordinary todo not completed, or a repeat source still running. */
    fun isOpen(t: Todo): Boolean = t.deletedAt == null && when (t.kind) {
        TodoKind.ORDINARY -> t.completedAt == null
        TodoKind.REPEAT_SOURCE -> t.repeatEndedAt == null
        TodoKind.COMPLETION -> false
    }

    /** Rows of the log: completed ordinary todos and every completion record. */
    fun isLogged(t: Todo): Boolean = t.deletedAt == null && t.completedAt != null

    private fun doneOn(t: Todo, today: LocalDate, zone: ZoneId): Boolean =
        isLogged(t) && localDate(t.completedAt!!, zone) == today

    fun inToday(t: Todo, today: LocalDate): Boolean {
        val plan = parse(t.planDate)
        val deadline = parse(t.deadline)
        return (plan != null && !plan.isAfter(today)) || (deadline != null && !deadline.isAfter(today))
    }

    fun inUpcoming(t: Todo, today: LocalDate): Boolean {
        if (inToday(t, today) || t.someday) return false
        val plan = parse(t.planDate)
        val deadline = parse(t.deadline)
        return (plan != null && plan.isAfter(today)) || (deadline != null && deadline.isAfter(today))
    }

    fun inSomeday(t: Todo): Boolean = t.someday

    fun inInbox(t: Todo): Boolean = t.listId == null && t.planDate == null && !t.someday

    fun matches(view: TodoView, t: Todo, today: LocalDate): Boolean = when (view) {
        TodoView.INBOX -> inInbox(t)
        TodoView.TODAY -> inToday(t, today)
        TodoView.UPCOMING -> inUpcoming(t, today)
        TodoView.SOMEDAY -> inSomeday(t)
        TodoView.LOGBOOK -> isLogged(t)
    }

    fun isOverdue(t: Todo, today: LocalDate): Boolean {
        val plan = parse(t.planDate)
        val deadline = parse(t.deadline)
        return (plan != null && plan.isBefore(today)) || (deadline != null && deadline.isBefore(today))
    }

    /** The open count shown on entries and on the widget; finished-today rows are not counted. */
    fun count(view: TodoView, todos: List<Todo>, today: LocalDate): Int =
        if (view == TodoView.LOGBOOK) 0 else todos.count { isOpen(it) && matches(view, it, today) }

    /** Open rows plus today's finished rows, both filtered by [predicate]. */
    private fun rows(todos: List<Todo>, today: LocalDate, zone: ZoneId, predicate: (Todo) -> Boolean): List<ViewRow> =
        todos.filter { (isOpen(it) || doneOn(it, today, zone)) && predicate(it) }
            .map { ViewRow(it, done = !isOpen(it), overdue = isOpen(it) && isOverdue(it, today)) }

    /**
     * Today: the hand-set order, finished rows last. Overdue and important rows only carry their
     * tag and flag: any open row can be dragged above any other, as on a paper list.
     */
    fun today(todos: List<Todo>, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<ViewRow> =
        rows(todos, today, zone) { inToday(it, today) }.sortedWith(compareBy({ it.done }, { it.todo.sortOrder }))

    /** Which rows of [today] may trade places by hand: every open one. Null for a finished row, which stays put. */
    fun todayBand(r: ViewRow): String? = if (r.done) null else "today"

    /** Upcoming, grouped by plan date, else by deadline; each day in the hand-set order. */
    fun upcoming(todos: List<Todo>, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<Pair<LocalDate, List<ViewRow>>> =
        rows(todos, today, zone) { inUpcoming(it, today) }
            .groupBy { r -> parse(r.todo.planDate)?.takeIf { it.isAfter(today) } ?: parse(r.todo.deadline)!! }
            .toSortedMap()
            .map { (d, rs) -> d to rs.sortedWith(compareBy({ it.done }, { it.todo.sortOrder })) }

    /** Inbox, a list, or someday: manual order, finished rows last. */
    fun manual(todos: List<Todo>, today: LocalDate, zone: ZoneId = ZoneId.systemDefault(), predicate: (Todo) -> Boolean): List<ViewRow> =
        rows(todos, today, zone, predicate).sortedWith(compareBy({ it.done }, { it.todo.sortOrder }))

    fun inbox(todos: List<Todo>, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()) = manual(todos, today, zone, ::inInbox)

    fun someday(todos: List<Todo>, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()) = manual(todos, today, zone, ::inSomeday)

    fun list(listId: String, todos: List<Todo>, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()) =
        manual(todos, today, zone) { it.listId == listId }

    /** The log, most recent first. */
    fun logbook(todos: List<Todo>): List<Todo> = todos.filter(::isLogged).sortedByDescending { it.completedAt }

    // ------------------------------------------------------------ row labels

    /** The date tag on a row's line of tags: overdue days, deadline countdown, or a future date. */
    fun trailing(t: Todo, today: LocalDate, inUpcomingView: Boolean = false, now: ZonedDateTime = ZonedDateTime.now(AppClock.clock)): DateBadge? {
        val plan = parse(t.planDate)
        val deadline = parse(t.deadline)
        if (deadline != null) return deadlineBadge(deadline, today, now)
        if (plan != null && plan.isBefore(today)) {
            return DateBadge("已过 ${ChronoUnit.DAYS.between(plan, today)} 天", DateBadge.Tone.WARN)
        }
        if (!inUpcomingView && plan != null && plan.isAfter(today)) return DateBadge(shortDate(plan, today), DateBadge.Tone.PLAIN)
        return null
    }

    /** A deadline always retains both its date and its distance. */
    fun deadlineBadge(deadline: LocalDate, today: LocalDate, now: ZonedDateTime = ZonedDateTime.now(AppClock.clock)): DateBadge {
        val left = ChronoUnit.DAYS.between(today, deadline)
        val tone = when {
            left <= 0 -> DateBadge.Tone.ALERT
            left <= 3 -> DateBadge.Tone.WARN
            else -> DateBadge.Tone.PLAIN
        }
        return DateBadge(Deadline.label(deadline, now), tone, deadline = true)
    }

    fun shortDate(d: LocalDate, today: LocalDate): String {
        val diff = ChronoUnit.DAYS.between(today, d)
        return when {
            diff == 0L -> "今天"
            diff == 1L -> "明天"
            diff == -1L -> "昨天"
            diff in 2..6 -> Recurrence.weekName(d.dayOfWeek)
            d.year == today.year -> "${d.monthValue}月${d.dayOfMonth}日"
            else -> "${d.year}年${d.monthValue}月${d.dayOfMonth}日"
        }
    }

    /** Dual-granularity progress for the Today header progress bar. */
    fun todayProgress(rows: List<ViewRow>, checklistByTodo: Map<String, List<ChecklistItem>>): TodayProgress {
        var todoDone = 0
        var itemDone = 0
        var itemTotal = 0
        var hasChecklist = false
        for (row in rows) {
            if (row.done) todoDone++
            val items = checklistByTodo[row.todo.id].orEmpty()
            if (items.isEmpty()) {
                itemTotal += 1
                if (row.done) itemDone += 1
            } else {
                hasChecklist = true
                itemTotal += items.size
                itemDone += if (row.done) items.size else items.count { it.done }
            }
        }
        return TodayProgress(
            todoDone = todoDone,
            todoTotal = rows.size,
            itemDone = itemDone,
            itemTotal = itemTotal,
            hasChecklist = hasChecklist,
        )
    }

    private val hmFmt = DateTimeFormatter.ofPattern("HH:mm")

    /** Compact time label relative to [today]: "20:15", "昨天 20:15", "10/21 20:15", or "25/10/21 20:15". */
    fun stampLabel(at: Long, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): String {
        val zdt = Instant.ofEpochMilli(at).atZone(zone)
        val d = zdt.toLocalDate()
        val hm = hmFmt.format(zdt)
        return when {
            d == today -> hm
            d == today.minusDays(1) -> "昨天 $hm"
            d.year == today.year -> "${d.monthValue}/${d.dayOfMonth} $hm"
            else -> "${d.year % 100}/${d.monthValue}/${d.dayOfMonth} $hm"
        }
    }

    /** Timestamp shown on a todo row: completion time when done, else last edit or creation time. */
    fun todoDisplayStamp(todo: Todo, done: Boolean): TodoStamp? {
        if (done) {
            val at = todo.completedAt?.takeIf { it > 0L } ?: return null
            return TodoStamp(at, TodoStampKind.COMPLETED)
        }
        val edited = todo.updatedAt?.takeIf { it > 0L }
        val created = todo.createdAt.takeIf { it > 0L }
        return when {
            edited != null && (created == null || edited > created) -> TodoStamp(edited, TodoStampKind.EDITED)
            edited != null -> TodoStamp(edited, TodoStampKind.CREATED)
            created != null -> TodoStamp(created, TodoStampKind.CREATED)
            else -> null
        }
    }

    /** Timestamp shown on a checklist item: tick time when done, else last edit or creation time. */
    fun checklistDisplayStamp(item: ChecklistItem): TodoStamp? {
        if (item.done) {
            val at = item.completedAt?.takeIf { it > 0L } ?: return null
            return TodoStamp(at, TodoStampKind.COMPLETED)
        }
        val edited = item.updatedAt?.takeIf { it > 0L }
        val created = item.createdAt?.takeIf { it > 0L }
        return when {
            edited != null && (created == null || edited > created) -> TodoStamp(edited, TodoStampKind.EDITED)
            edited != null -> TodoStamp(edited, TodoStampKind.CREATED)
            created != null -> TodoStamp(created, TodoStampKind.CREATED)
            else -> null
        }
    }
}

/** [deadline] tells a deadline's tag from a plan date's. */
data class DateBadge(val text: String, val tone: Tone, val deadline: Boolean = false) {
    enum class Tone { PLAIN, WARN, ALERT }
}
