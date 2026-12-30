package com.assetboard.ui.todo

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Schedule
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.assetboard.data.TodoDraft
import com.assetboard.data.TodoList
import com.assetboard.domain.AppClock
import com.assetboard.domain.todo.TodoDateParser
import com.assetboard.domain.todo.TodoViews
import com.assetboard.ui.components.DatePickDialog
import com.assetboard.ui.components.DelayedFocusEffect
import com.assetboard.ui.components.ListPickerDialog
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberReducedMotion
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.delay

/** Where quick add starts: a list view preselects its list, Today preselects today. */
data class QuickAddDefaults(val listId: String? = null, val plan: LocalDate? = null, val someday: Boolean = false)

/**
 * The quick-add form: title focused cleanly after entrance settles, date shortcuts, then deadline,
 * reminder time, list and the important flag. Enter saves and clears the title, keeping the choices,
 * for entering several in a row. [onSave] reports back whether the todo was written; only then is
 * the title cleared, so a failed save keeps what was typed.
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
    val reducedMotion = rememberReducedMotion()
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
    val found = remember(title, today, reading) {
        if (reading) TodoDateParser.parse(title, today, LocalTime.now(AppClock.clock)) else null
    }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    DelayedFocusEffect(
        focusRequester = focus,
        delayMs = if (inline) 210L else 260L,
        onFocused = { keyboard?.show() },
    )
    LaunchedEffect(added) {
        if (added != null) {
            delay(1_600)
            added = null
        }
    }
    // What the chips show and the save uses: the words read from the title over the chips' own.
    val planDate = found?.date ?: plan?.let(LocalDate::parse)
    val remindAt = found?.time?.let(::timeLabel) ?: remind
    val isSomeday = someday && found?.date == null
    val context = LocalContext.current
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val cs = MaterialTheme.colorScheme

    /**
     * Commits a manual schedule edit on top of any live NLP parse: solidifies the unedited parsed
     * field(s) into [plan]/[remind], strips the parsed date/time tokens from [title] when
     * [found.rest] has content, disables auto-parsing for this draft, and runs [edit].
     */
    fun byHand(keepParsedDate: Boolean = true, keepParsedTime: Boolean = true, edit: () -> Unit) {
        val currentFound = found
        if (reading && currentFound != null) {
            if (keepParsedDate && currentFound.date != null) {
                plan = currentFound.date.toString()
                someday = false
            }
            if (keepParsedTime && currentFound.time != null) {
                remind = timeLabel(currentFound.time)
            }
            if (currentFound.rest.isNotBlank()) {
                title = currentFound.rest
            }
        }
        reading = false
        edit()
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
    val outer = if (inline) {
        modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp)
    } else {
        modifier.fillMaxWidth().navigationBarsPadding().padding(top = 18.dp, bottom = 14.dp)
    }
    val dark = cs.background.luminance() < 0.5f
    val quickDates = remember(today) { distinctQuickDates(today) }

    Column(outer, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.padding(start = side, end = if (inline) 6.dp else side - 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f).padding(vertical = 4.dp)) {
                if (title.isEmpty()) {
                    Text(
                        "准备做什么？",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal),
                        color = cs.outline,
                    )
                }
                val mark = SpanStyle(color = cs.primary, background = cs.primary.copy(alpha = 0.14f))
                BasicTextField(
                    value = title,
                    onValueChange = { title = it.replace("\n", "") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium.copy(
                        color = cs.onSurface,
                        fontWeight = FontWeight.Medium,
                    ),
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
            val scale by animateFloatAsState(
                if (ready) 1f else 0.90f,
                if (reducedMotion) snap() else Motion.snappy(),
                label = "send",
            )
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
                    .clickable(
                        enabled = ready,
                        interactionSource = sendSource,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = ::save,
                    ),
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

        AnimatedVisibility(
            visible = found != null,
            enter = fadeIn(tween(Motion.SHORT)) + expandVertically(Motion.soft()),
            exit = fadeOut(tween(Motion.SHORT)) + shrinkVertically(Motion.soft()),
        ) {
            val f = found
            val ignoreSource = remember { MutableInteractionSource() }
            val pillShape = RoundedCornerShape(50)
            Row(
                Modifier
                    .padding(horizontal = side - 2.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(cs.primary.copy(alpha = if (dark) 0.16f else 0.08f))
                    .border(0.65.dp, cs.primary.copy(alpha = 0.24f), RoundedCornerShape(12.dp))
                    .padding(start = 10.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.AutoAwesome, null, tint = cs.primary, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "识别为 " +
                        listOfNotNull(f?.date?.let { TodoDayLabel(it, today) }, f?.time?.let(::timeLabel)).joinToString(" ") +
                        "，标题存为「${f?.rest.orEmpty()}」",
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier
                        .heightIn(min = 48.dp)
                        .widthIn(min = 48.dp)
                        .clip(pillShape)
                        .clickable(
                            interactionSource = ignoreSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                        ) { reading = false },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .pressScale(ignoreSource, 0.94f)
                            .clip(pillShape)
                            .background(cs.surface.copy(alpha = if (dark) 0.42f else 0.80f))
                            .border(0.5.dp, cs.outlineVariant.copy(alpha = 0.55f), pillShape)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "不识别",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = added != null,
            enter = fadeIn(tween(Motion.SHORT)) + expandVertically(Motion.soft()),
            exit = fadeOut(tween(Motion.SHORT)) + shrinkVertically(Motion.soft()),
        ) {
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
                Text(
                    "已添加「${added.orEmpty()}」，可以接着写下一条",
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        val dates: @Composable () -> Unit = {
            quickDates.forEach { (q, d) ->
                SelectionPill(
                    label = q.label,
                    selected = !isSomeday && planDate == d,
                    onClick = {
                        val wasSelected = !isSomeday && planDate == d
                        byHand(keepParsedDate = false, keepParsedTime = true) {
                            if (wasSelected) plan = null
                            else {
                                plan = d.toString()
                                someday = false
                            }
                        }
                    },
                )
            }
            val custom = planDate != null && quickDates.none { it.second == planDate }
            SelectionPill(
                label = if (custom) TodoDayLabel(planDate!!, today) else "选日期",
                selected = custom,
                icon = Icons.Outlined.CalendarMonth,
                tabular = custom,
                onClick = { dialog = "plan" },
            )
        }

        val more: @Composable () -> Unit = {
            SelectionPill(
                label = "以后再说",
                selected = isSomeday,
                icon = Icons.Outlined.Archive,
                onClick = {
                    val nextSomeday = !isSomeday
                    byHand(keepParsedDate = !nextSomeday, keepParsedTime = !nextSomeday) {
                        someday = nextSomeday
                        if (nextSomeday) {
                            plan = null
                            remind = null
                        }
                    }
                },
            )
            // Single-line deadline pill so picking a deadline never doubles the chip bar's height.
            val parsedDeadline = deadline?.let(LocalDate::parse)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                SelectionPill(
                    label = parsedDeadline?.let { "截止 ${TodoDayLabel(it, today)}" } ?: "截止",
                    selected = parsedDeadline != null,
                    icon = Icons.Outlined.Event,
                    tabular = parsedDeadline != null,
                    onClick = { dialog = "deadline" },
                )
                if (parsedDeadline != null) {
                    val clearDlSource = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = clearDlSource,
                                indication = LocalIndication.current,
                                role = Role.Button,
                            ) { deadline = null },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(30.dp)
                                .pressScale(clearDlSource, 0.92f)
                                .clip(CircleShape)
                                .background(cs.surfaceContainerHigh.copy(alpha = if (dark) 0.65f else 0.85f))
                                .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.72f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "清除截止日",
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
            // Clicking the reminder chip always opens the time sheet prefilled with the current
            // (manual or NLP-parsed) time so it can be adjusted or explicitly cleared.
            SelectionPill(
                label = remindAt ?: "几点",
                selected = remindAt != null,
                icon = Icons.Outlined.Schedule,
                tabular = remindAt != null,
                onClick = { dialog = "remind" },
            )
            SelectionPill(
                label = lists.firstOrNull { it.id == listId }?.name ?: "清单",
                selected = listId != null,
                icon = Icons.Outlined.FormatListBulleted,
                onClick = { dialog = "list" },
            )
            SelectionPill(
                label = "重要",
                selected = important,
                icon = Icons.Default.Flag,
                tint = cs.error,
                onClick = { important = !important },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            listOf(dates, more).forEach { row ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = side - 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { row() }
            }
        }
    }

    when (dialog) {
        "plan" -> DatePickDialog(
            initial = planDate ?: today,
            maxDate = null,
            onDismiss = { dialog = null },
            onPick = {
                byHand(keepParsedDate = false, keepParsedTime = true) {
                    plan = it.toString()
                    someday = false
                }
                dialog = null
            },
        )
        "deadline" -> DatePickDialog(
            initial = deadline?.let(LocalDate::parse) ?: today,
            maxDate = null,
            onDismiss = { dialog = null },
            onPick = {
                deadline = it.toString()
                dialog = null
            },
        )
        "remind" -> TimePickDialog(
            initial = remindAt?.let { runCatching { LocalTime.parse(it) }.getOrNull() },
            title = "几点",
            clearLabel = "不提醒",
            onDismiss = { dialog = null },
            onPick = { picked ->
                byHand(keepParsedDate = true, keepParsedTime = false) {
                    remind = timeLabel(picked)
                    // A time hangs on the plan date; none yet means today.
                    if (plan == null) {
                        plan = today.toString()
                        someday = false
                    }
                }
                dialog = null
                askForNotifications(context, askNotifications)
            },
            onClear = if (remindAt != null) {
                {
                    byHand(keepParsedDate = true, keepParsedTime = false) {
                        remind = null
                    }
                    dialog = null
                }
            } else {
                null
            },
        )
        "list" -> ListPickerDialog(
            title = "放进清单",
            items = listOf<TodoList?>(null) + lists,
            label = { it?.name ?: "收件箱（不放清单）" },
            selected = { it?.id == listId },
            onPick = {
                listId = it?.id
                dialog = null
            },
            onDismiss = { dialog = null },
        )
    }
}

fun TodoDayLabel(d: LocalDate, today: LocalDate): String = TodoViews.shortDate(d, today)

/** The first time of day set is the moment to ask for the notification permission. */
private fun askForNotifications(
    context: android.content.Context,
    launcher: androidx.activity.result.ActivityResultLauncher<String>,
) {
    if (android.os.Build.VERSION.SDK_INT >= 33 && !com.assetboard.reminder.ReminderScheduler.hasNotificationPermission(context)) {
        launcher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }
}
