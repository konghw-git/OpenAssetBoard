package com.assetboard.ui.todo

import com.assetboard.domain.todo.Deadline
import com.assetboard.domain.AppClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.assetboard.domain.todo.TodoDateParser
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.theme.NumberStyle
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.assetboard.data.TodoDraft
import com.assetboard.data.TodoList
import com.assetboard.ui.components.DatePickDialog
import com.assetboard.ui.components.ListPickerDialog
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime

/** Where quick add starts: a list view preselects its list, Today preselects today. */
data class QuickAddDefaults(val listId: String? = null, val plan: LocalDate? = null, val someday: Boolean = false)

/**
 * The quick-add form: title focused on open, date shortcuts, then deadline, reminder, list and
 * the important flag. Enter saves and clears the title, keeping the choices, for entering several
 * in a row. [onSave] reports back whether the todo was written; only then is the title cleared,
 * so a failed save keeps what was typed. [inline] is the in-page version: one row of choices,
 * and Enter on an empty title calls [onEmptyDone] to close it.
 */
@Composable
fun QuickAddForm(
    lists: List<TodoList>,
    defaults: QuickAddDefaults,
    onSave: (draft: TodoDraft, onResult: (saved: Boolean) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    inline: Boolean = false,
    onEmptyDone: () -> Unit = {},
) {
    val today = rememberToday()
    var title by rememberSaveable { mutableStateOf("") }
    var plan by rememberSaveable { mutableStateOf(defaults.plan?.toString()) }
    var someday by rememberSaveable { mutableStateOf(defaults.someday) }
    var deadline by rememberSaveable { mutableStateOf<String?>(null) }
    var remind by rememberSaveable { mutableStateOf<String?>(null) }
    var listId by rememberSaveable { mutableStateOf(defaults.listId) }
    var important by rememberSaveable { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var added by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    // A day or time written into the title (明天下午3点): read until the user picks one by hand
    // or says 不识别, which leaves the words as they are.
    var reading by rememberSaveable { mutableStateOf(true) }
    val found = remember(title, today, reading) { if (reading) TodoDateParser.parse(title, today, java.time.LocalTime.now(AppClock.clock)) else null }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }
    LaunchedEffect(added) { if (added != null) { delay(1_600); added = null } }
    // What the chips show and the save uses: the words read from the title over the chips' own.
    val planDate = found?.date ?: plan?.let(LocalDate::parse)
    val remindAt = found?.time?.let(::timeLabel) ?: remind
    val isSomeday = someday && found?.date == null
    val context = androidx.compose.ui.platform.LocalContext.current
    val askNotifications = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {}
    val cs = MaterialTheme.colorScheme

    /** A chip touched by hand: commit any recognized NLP date/time into the chips and strip the span from the title. */
    fun byHand() {
        val f = found
        if (f != null) {
            plan = f.date?.toString() ?: plan
            remind = f.time?.let(::timeLabel) ?: remind
            if (f.date != null) someday = false
            if (f.rest.isNotBlank()) title = f.rest
        }
        reading = false
    }

    fun save() {
        if (title.isBlank() || saving) return
        val submitted = title
        val name = (found?.rest ?: submitted).trim()
        saving = true
        onSave(
            TodoDraft(
                title = name,
                listId = listId,
                planDate = planDate,
                remindTime = remindAt?.let(LocalTime::parse),
                someday = isSomeday,
                deadline = deadline?.let(LocalDate::parse),
                important = important,
            ),
        ) { saved ->
            saving = false
            if (saved) {
                added = name
                // Typing went on while saving: keep the new text.
                if (title == submitted) {
                    title = ""
                    reading = true
                }
                if (remindAt != null) askForNotifications(context, askNotifications)
            }
        }
    }

    val side = if (inline) 14.dp else 20.dp
    val outer = if (inline) modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp) else modifier.fillMaxWidth().navigationBarsPadding().padding(top = 18.dp, bottom = 14.dp)
    val dark = cs.background.luminance() < 0.5f
    val quickDates = remember(today) { distinctQuickDates(today) }
    Column(outer, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.padding(start = side, end = if (inline) 6.dp else side - 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).padding(vertical = 4.dp)) {
                if (title.isEmpty()) Text("准备做什么？", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal), color = cs.outline)
                val mark = SpanStyle(color = cs.primary, background = cs.primary.copy(alpha = 0.14f))
                BasicTextField(
                    value = title,
                    onValueChange = { title = it.replace("\n", "") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium.copy(color = cs.onSurface, fontWeight = FontWeight.Medium),
                    cursorBrush = SolidColor(cs.primary),
                    // The words read as a day or time, marked where they stand.
                    visualTransformation = found?.let { f ->
                        VisualTransformation { text ->
                            val shown = buildAnnotatedString {
                                append(text.text)
                                f.spans.filter { it.last < text.length }.forEach { addStyle(mark, it.first, it.last + 1) }
                            }
                            TransformedText(shown, OffsetMapping.Identity)
                        }
                    } ?: VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (title.isBlank()) onEmptyDone() else save() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
            val ready = title.isNotBlank() && !saving
            val scale by animateFloatAsState(if (ready) 1f else 0.88f, spring(dampingRatio = 0.55f), label = "send")
            val sendSource = remember { MutableInteractionSource() }
            val readyBrush = remember(dark) {
                if (dark) {
                    Brush.linearGradient(listOf(Color(0xFF8BD7C0), Color(0xFF5FC3A5)))
                } else {
                    Brush.linearGradient(listOf(Color(0xFF287964), Color(0xFF1B5E4E)))
                }
            }
            Box(
                Modifier
                    .padding(start = 4.dp)
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(enabled = ready, interactionSource = sendSource, indication = LocalIndication.current, role = Role.Button, onClick = ::save),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(38.dp)
                        .scale(scale)
                        .pressScale(sendSource, 0.92f)
                        .clip(CircleShape)
                        .background(if (ready) readyBrush else SolidColor(cs.surfaceContainerHigh)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.ArrowUpward,
                        "保存",
                        tint = if (ready) cs.onPrimary else cs.outline,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        AnimatedVisibility(found != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            val f = found
            Row(
                Modifier
                    .padding(horizontal = side - 2.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(cs.primary.copy(alpha = if (dark) 0.16f else 0.08f))
                    .border(0.6.dp, cs.primary.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
                    .padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.AutoAwesome, null, tint = cs.primary, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "识别为 " + listOfNotNull(f?.date?.let { TodoDayLabel(it, today) }, f?.time?.let(::timeLabel)).joinToString(" ") + "，标题存为「${f?.rest.orEmpty()}」",
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "不识别",
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(cs.surface.copy(alpha = if (dark) 0.35f else 0.75f))
                        .clickable { reading = false }
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                )
            }
        }
        AnimatedVisibility(added != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Row(
                Modifier
                    .padding(horizontal = side - 2.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(cs.primary.copy(alpha = 0.09f))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Check, null, tint = cs.primary, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(5.dp))
                Text("已添加「${added.orEmpty()}」，可以接着写下一条", style = MaterialTheme.typography.labelMedium, color = cs.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        val dates: @Composable () -> Unit = {
            quickDates.forEach { (q, d) ->
                Choice(q.label, selected = !isSomeday && planDate == d) {
                    byHand()
                    if (!someday && planDate == d) plan = null else { plan = d.toString(); someday = false }
                }
            }
            val custom = planDate != null && quickDates.none { it.second == planDate }
            Choice(if (custom) TodoDayLabel(planDate!!, today) else "选日期", selected = custom, icon = Icons.Outlined.CalendarMonth, tabular = custom) { byHand(); dialog = "plan" }
        }
        val more: @Composable () -> Unit = {
            Choice("以后再说", selected = isSomeday, icon = Icons.Outlined.Archive) {
                byHand()
                someday = !someday
                if (someday) { plan = null; remind = null }
            }
            Choice(deadline?.let { Deadline.label(LocalDate.parse(it), rememberDeadlineNow()).replace(" · ", "\n") } ?: "截止", selected = deadline != null, icon = Icons.Outlined.Event) {
                if (deadline != null) deadline = null else dialog = "deadline"
            }
            // The time of day, which is also when the reminder goes off.
            Choice(remindAt ?: "几点", selected = remindAt != null, icon = Icons.Outlined.Schedule, tabular = remindAt != null) {
                byHand()
                dialog = "remind"
            }
            Choice(lists.firstOrNull { it.id == listId }?.name ?: "清单", selected = listId != null, icon = Icons.Outlined.FormatListBulleted) { dialog = "list" }
            Choice("重要", selected = important, icon = Icons.Default.Flag, tint = cs.error) { important = !important }
        }
        listOf(dates, more).forEach { row ->
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = side - 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) { row() }
        }
    }

    when (dialog) {
        "plan" -> DatePickDialog(initial = planDate ?: today, maxDate = null, onDismiss = { dialog = null }, onPick = { plan = it.toString(); someday = false; dialog = null })
        "deadline" -> DatePickDialog(initial = today, maxDate = null, onDismiss = { dialog = null }, onPick = { deadline = it.toString(); dialog = null })
        "remind" -> TimePickDialog(
            initial = remind?.let { runCatching { LocalTime.parse(it) }.getOrNull() },
            title = "几点",
            clearLabel = "不定时",
            onDismiss = { dialog = null },
            onPick = {
                remind = timeLabel(it)
                // A time hangs on the plan date; none yet means today.
                if (plan == null) { plan = today.toString(); someday = false }
                dialog = null
                askForNotifications(context, askNotifications)
            },
            onClear = if (remind != null) ({ remind = null; dialog = null }) else null,
        )
        "list" -> ListPickerDialog(
            title = "放进清单",
            items = listOf<TodoList?>(null) + lists,
            label = { it?.name ?: "收件箱（不放清单）" },
            onPick = { listId = it?.id; dialog = null },
            onDismiss = { dialog = null },
        )
    }
}

fun TodoDayLabel(d: LocalDate, today: LocalDate): String = com.assetboard.domain.todo.TodoViews.shortDate(d, today)

/** The first time of day set is the moment to ask for the notification permission. */
private fun askForNotifications(context: android.content.Context, launcher: androidx.activity.result.ActivityResultLauncher<String>) {
    if (android.os.Build.VERSION.SDK_INT >= 33 && !com.assetboard.reminder.ReminderScheduler.hasNotificationPermission(context)) {
        launcher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }
}

/** A pill choice: tonal glass with hairline border when off, crisp accent tint when on. */
@Composable
private fun Choice(label: String, selected: Boolean, icon: ImageVector? = null, tint: Color? = null, tabular: Boolean = false, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val accent = tint ?: cs.primary
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    val bg by animateColorAsState(
        when {
            selected -> accent
            else -> cs.surfaceContainerHigh.copy(alpha = if (dark) 0.65f else 0.78f)
        },
        tween(160),
        label = "choice",
    )
    val borderColor by animateColorAsState(
        if (selected) accent else cs.outlineVariant.copy(alpha = 0.78f),
        tween(160),
        label = "choiceBorder",
    )
    val fg = if (selected) (if (tint != null) cs.onError else cs.onPrimary) else cs.onSurface
    Row(
        Modifier
            .pressScale(source, 0.95f)
            .clip(shape)
            .background(bg)
            .border(0.75.dp, borderColor, shape)
            .clickable(interactionSource = source, indication = LocalIndication.current, role = Role.Button, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (selected) fg else (tint ?: cs.onSurfaceVariant), modifier = Modifier.size(14.5.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(
            label,
            style = if (tabular) MaterialTheme.typography.labelLarge.merge(NumberStyle) else MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
            maxLines = if ('\n' in label) 2 else 1,
        )
    }
}
