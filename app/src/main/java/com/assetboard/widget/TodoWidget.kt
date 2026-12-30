package com.assetboard.widget

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import com.assetboard.AssetBoardApp
import com.assetboard.MainActivity
import com.assetboard.R
import com.assetboard.WidgetSheetActivity
import com.assetboard.data.ChecklistItem
import com.assetboard.data.Epoch
import com.assetboard.data.Profile
import com.assetboard.data.TodoData
import com.assetboard.data.UndoOutcome
import com.assetboard.domain.AppClock
import com.assetboard.domain.Countdowns
import com.assetboard.domain.LedgerException
import com.assetboard.domain.todo.DateBadge
import com.assetboard.domain.todo.TodoViews
import com.assetboard.domain.todo.ViewRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Today on the home screen, echoing the in-app dual progress bar (tasks + checklist items),
 * squircle checkboxes, Bento task cards, and inline checklist progress pills.
 */
class TodoWidget : GlanceAppWidget() {
    override val sizeMode = responsive(110 to 110, 220 to 110)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as AssetBoardApp
        val initialSession = app.sessionGeneration.value
        val initial = runCatching { app.container.todos.loadOnce() }.getOrNull()
        provideContent {
            val currentContext = LocalContext.current
            val session by (currentContext.applicationContext as AssetBoardApp).sessionGeneration.collectAsState()
            val container = remember(session) { currentContext.container }
            val live by container.todos.data.collectAsState()
            val pending by PendingTicks.shown.collectAsState()
            val today = AppClock.today()
            val data = live ?: initial.takeIf { session == initialSession }
            TodoContent(data, pending, container.profile.id, container.gate.epochNow(), today = today)
        }
    }

    companion object {
        val IdKey = ActionParameters.Key<String>("id")
        val SeqKey = ActionParameters.Key<Long>("seq")
        val EpochKey = ActionParameters.Key<Long>("epoch")
        val ProfileKey = ActionParameters.Key<String>("profile")
        val DoneKey = ActionParameters.Key<Boolean>("done")

        suspend fun refresh(context: Context) {
            runCatching { TodoWidget().updateAll(context) }
        }
    }
}

@Composable
internal fun TodoContent(
    data: TodoData?,
    pending: Map<String, Boolean>,
    profile: String,
    epoch: Long,
    staticPreview: Boolean = false,
    today: LocalDate = AppClock.today(),
) {
    val context = LocalContext.current
    val size = LocalSize.current
    val compact = size.width < 220.dp
    val rows = data?.let { TodoViews.today(it.todos, today) }.orEmpty()
        .map { r -> pending[r.todo.id]?.let { r.copy(done = it) } ?: r }
    val checklistByTodo = data?.checklistByTodo.orEmpty()
    val progress = TodoViews.todayProgress(rows, checklistByTodo)
    val done = progress.todoDone
    val remaining = (progress.todoTotal - done).coerceAtLeast(0)
    val lists = data?.lists?.associate { it.id to it.name }.orEmpty()

    WidgetFrame(padding = if (compact) 11.dp else 13.dp) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight().clickable(appAction(context, MainActivity.OPEN_TODO_TODAY))) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WText("今天", if (compact) 15.sp else 17.sp, WColors.ink, bold = true)
                    if (rows.isNotEmpty()) {
                        Spacer(GlanceModifier.width(6.dp))
                        val chipHPad = if (compact) 6.dp else 7.dp
                        if (remaining == 0) {
                            Chip("全部完成", WColors.primary, R.drawable.widget_chip_primary, size = 11.sp, horizontalPad = chipHPad, verticalPad = 1.dp)
                        } else {
                            Chip("剩 $remaining 项", WColors.primary, R.drawable.widget_chip_primary, size = 11.sp, horizontalPad = chipHPad, verticalPad = 1.dp)
                        }
                    }
                }
                val sub = when {
                    rows.isEmpty() -> Countdowns.dateLabel(today, today)
                    compact && progress.showDual -> "任务 $done/${rows.size} · 细项 ${progress.itemDone}/${progress.itemTotal}"
                    compact -> "已完成 $done/${rows.size}"
                    progress.showDual -> Countdowns.dateLabel(today, today) + " · 细项 ${progress.itemDone}/${progress.itemTotal}"
                    else -> Countdowns.dateLabel(today, today) + " · 已完成 $done/${rows.size}"
                }
                WText(sub, 11.sp, WColors.muted)
            }
            RoundButton(
                icon = R.drawable.ic_w_add,
                description = "记一条待办",
                body = R.drawable.widget_btn_green,
                onClick = sheetAction(context, WidgetSheetActivity.TODO_ADD),
                size = if (compact) 28.dp else 30.dp,
                iconSize = 15.dp,
            )
        }
        if (rows.isNotEmpty()) {
            Spacer(GlanceModifier.height(8.dp))
            LinearProgressIndicator(
                progress = if (progress.todoTotal > 0) progress.todoDone.toFloat() / progress.todoTotal else 0f,
                modifier = GlanceModifier.fillMaxWidth().height(3.5.dp).cornerRadius(2.dp),
                color = WColors.primary,
                backgroundColor = WColors.primarySoft,
            )
            if (progress.showDual) {
                Spacer(GlanceModifier.height(2.5.dp))
                LinearProgressIndicator(
                    progress = if (progress.itemTotal > 0) progress.itemDone.toFloat() / progress.itemTotal else 0f,
                    modifier = GlanceModifier.fillMaxWidth().height(2.5.dp).cornerRadius(2.dp),
                    color = WColors.sky,
                    backgroundColor = WColors.skySoft,
                )
            }
            Spacer(GlanceModifier.height(7.dp))
            if (staticPreview) {
                Column(GlanceModifier.fillMaxSize()) {
                    for (row in rows.take(4)) {
                        Box(GlanceModifier.padding(bottom = 5.dp)) {
                            TodoRow(row, checklistByTodo[row.todo.id].orEmpty(), today, lists, profile, epoch, compact)
                        }
                    }
                }
            } else {
                LazyColumn(GlanceModifier.fillMaxSize()) {
                    items(rows.take(40), itemId = { it.todo.id.hashCode().toLong() and 0x7FFFFFFFL }) { row ->
                        Box(GlanceModifier.padding(bottom = 5.dp)) {
                            TodoRow(row, checklistByTodo[row.todo.id].orEmpty(), today, lists, profile, epoch, compact)
                        }
                    }
                }
            }
        } else {
            EmptyState(
                "今天没有待办",
                "点这里或右上角 + 记一条",
                GlanceModifier.fillMaxSize(),
                onClick = sheetAction(context, WidgetSheetActivity.TODO_ADD),
            )
        }
    }
}

@Composable
private fun TodoRow(
    row: ViewRow,
    checklist: List<ChecklistItem>,
    today: LocalDate,
    lists: Map<String, String>,
    profile: String,
    epoch: Long,
    compact: Boolean,
) {
    val context = LocalContext.current
    val t = row.todo
    val urgent = !row.done && (t.important || row.overdue)
    val checkDone = checklist.count { it.done }
    val checkTotal = checklist.size

    Row(
        GlanceModifier
            .fillMaxWidth()
            .cornerRadius(R.dimen.widget_card_radius)
            .background(ImageProvider(R.drawable.widget_tile))
            .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (urgent) {
            AccentBar(WColors.alert, height = 22.dp)
            Spacer(GlanceModifier.width(3.dp))
        }
        // Generous 32dp touch target around the squircle checkbox for reliable home-screen taps.
        Box(
            GlanceModifier.size(32.dp).cornerRadius(10.dp).clickable(
                actionRunCallback<ToggleTodoAction>(
                    actionParametersOf(
                        TodoWidget.IdKey to t.id,
                        TodoWidget.SeqKey to t.stateSeq,
                        TodoWidget.EpochKey to epoch,
                        TodoWidget.ProfileKey to profile,
                        TodoWidget.DoneKey to row.done,
                    ),
                ),
            ),
            contentAlignment = Alignment.Center,
        ) {
            val circle = when {
                row.done -> R.drawable.ic_w_done
                urgent -> R.drawable.ic_w_ring_alert
                else -> R.drawable.ic_w_ring
            }
            androidx.glance.Image(ImageProvider(circle), if (row.done) "已完成，点一下撤销" else "完成", GlanceModifier.size(20.dp))
        }
        Spacer(GlanceModifier.width(3.dp))
        Column(
            GlanceModifier.defaultWeight().clickable(sheetAction(context, WidgetSheetActivity.TODO_EDIT, t.id)),
        ) {
            WText(t.title, 13.5.sp, if (row.done) WColors.faint else WColors.ink, medium = !row.done, strike = row.done)
            if (!row.done && !compact) {
                val badge = TodoViews.trailing(t, today)
                val meta = listOfNotNull(t.remindTime, t.listId?.let { lists[it] }).joinToString(" · ")
                if (badge != null || meta.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (badge != null) {
                            WText(
                                badge.text.replace(" · ", " "), 11.sp,
                                when (badge.tone) {
                                    DateBadge.Tone.ALERT -> WColors.alert
                                    DateBadge.Tone.WARN -> WColors.warn
                                    DateBadge.Tone.PLAIN -> WColors.muted
                                },
                                medium = badge.tone != DateBadge.Tone.PLAIN, maxLines = 1,
                            )
                        }
                        if (badge != null && meta.isNotEmpty()) WText(" · ", 11.sp, WColors.faint)
                        if (meta.isNotEmpty()) WText(meta, 11.sp, WColors.muted)
                    }
                }
            }
        }
        if (checkTotal > 0 && !row.done) {
            Spacer(GlanceModifier.width(4.dp))
            Chip(
                text = "$checkDone/$checkTotal",
                color = if (checkDone == checkTotal) WColors.primary else WColors.muted,
                chip = if (checkDone == checkTotal) R.drawable.widget_chip_primary else R.drawable.widget_chip_muted,
                size = 11.sp,
                bold = checkDone == checkTotal,
                horizontalPad = 6.dp,
                verticalPad = 1.dp,
            )
        } else if (t.important && !row.done) {
            WIcon(R.drawable.ic_w_flag, WColors.alert, 13.dp, GlanceModifier.padding(start = 4.dp))
        }
    }
}

/**
 * The checkbox action. Drawn in its new state immediately ([PendingTicks]), then written with the
 * epoch token the row was drawn with.
 */
class ToggleTodoAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val container = context.container
        val id = parameters[TodoWidget.IdKey] ?: return
        val seq = parameters[TodoWidget.SeqKey] ?: return
        val epoch = parameters[TodoWidget.EpochKey] ?: return
        val profile = parameters[TodoWidget.ProfileKey] ?: Profile.LOCAL_ID
        if (profile != container.profile.id) return
        val wasDone = parameters[TodoWidget.DoneKey] ?: false
        PendingTicks.put(id, !wasDone)
        runCatching { TodoWidget().update(context, glanceId) }
        val problem = try {
            withContext(Epoch(epoch)) {
                if (wasDone) {
                    if (container.todos.uncomplete(id) == UndoOutcome.NEEDS_CONFIRM) "这条重复待办已在别处改过，请在 App 里撤销" else null
                } else {
                    container.todos.complete(id, seq)
                    null
                }
            }
        } catch (e: LedgerException) {
            e.message
        } finally {
            PendingTicks.remove(id)
        }
        if (problem != null) withContext(Dispatchers.Main) { Toast.makeText(context, problem, Toast.LENGTH_SHORT).show() }
        runCatching { TodoWidget().update(context, glanceId) }
    }
}

class TodoWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodoWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetDay.schedule(context)
    }
}
