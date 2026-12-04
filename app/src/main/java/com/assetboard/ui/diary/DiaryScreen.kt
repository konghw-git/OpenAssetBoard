package com.assetboard.ui.diary

import androidx.compose.ui.layout.onSizeChanged
import com.assetboard.ui.notes.AiStreamPreview
import com.assetboard.domain.AppClock
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import com.assetboard.ui.components.PullToCreateBox
import com.assetboard.ui.components.rememberPullToCreate
import com.assetboard.ui.components.LocalAmbient
import com.assetboard.ui.components.ambient
import com.assetboard.ui.components.glass
import com.assetboard.ui.components.rememberAmbient
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.assetboard.domain.AiAction
import com.assetboard.domain.HabitDay
import com.assetboard.domain.Habit
import com.assetboard.ui.components.HabitCheckInSheet
import com.assetboard.ui.todo.rememberToday
import com.assetboard.domain.Mood
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import com.assetboard.ui.components.TabHeader
import com.assetboard.ui.components.HeaderAction
import com.assetboard.ui.components.SettingsAction
import com.assetboard.ui.notes.MarkdownBody
import com.assetboard.ui.notes.NoteEditorState
import com.assetboard.ui.notes.NoteFormatBar
import androidx.compose.animation.togetherWith
import androidx.compose.animation.AnimatedContent
import kotlin.math.abs
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.SideEffect
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import com.assetboard.ui.components.Motion
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Cloud
import com.assetboard.ui.notes.LocalSaveStatus
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Thunderstorm
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import com.assetboard.ui.notes.ExtractOrigin
import com.assetboard.ui.components.GlassSnackbarHost
import com.assetboard.ui.TabPageBottomInset
import androidx.compose.animation.scaleOut
import androidx.compose.material3.FabPosition
import androidx.compose.ui.draw.shadow
import androidx.compose.material.icons.outlined.ViewWeek
import com.assetboard.data.Weeks
import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.foundation.text.contextmenu.modifier.appendTextContextMenuComponents
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material3.SnackbarResult
import com.assetboard.data.NoteText
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.assetboard.data.DiaryEntry
import com.assetboard.data.DiarySession
import com.assetboard.data.net.Place
import com.assetboard.data.net.WeatherService
import com.assetboard.domain.Dates
import com.assetboard.domain.Money
import com.assetboard.domain.calendar.ChineseCalendar
import com.assetboard.domain.todo.Recurrence
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.AiConfigSheet
import com.assetboard.ui.components.ConfirmDialog
import com.assetboard.ui.components.RecoveryDraftPreview
import com.assetboard.ui.components.DiscardRecoveryDraft
import com.assetboard.ui.components.DatePickDialog
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.amount
import com.assetboard.ui.theme.AppTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.withTimeoutOrNull
import com.assetboard.ui.components.MESSAGE_MS
import com.assetboard.ui.components.TimedVisuals
import java.time.LocalDate
import com.assetboard.ui.components.verticalScrollWithIndicator

/**
 * The diary tab: today on open, always for reading first; tapping the page brings up the
 * keyboard. 完成 saves and puts the keyboard away. [pickedDate]
 * comes from the calendar, search or a note's source. [onOpenNote] opens a note the day was
 * extracted into.
 */
@Composable
fun DiaryScreen(
    pickedDate: String?,
    onPickedHandled: () -> Unit,
    onCalendar: (LocalDate) -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onStocktake: () -> Unit = {},
    /** The tab is the one shown, or being moved to; leaving it ends any typing. */
    active: Boolean = true,
    /** The text is being typed in; the shell stops tab swiping meanwhile. */
    onEditingChange: (Boolean) -> Unit = {},
    onOpenNote: (String) -> Unit = {},
    /** A week's review page, by any day of that week. */
    onOpenWeek: (LocalDate) -> Unit = {},
    onOpenStocktake: (String) -> Unit = { onStocktake() },
    onBackToResults: (() -> Unit)? = null,
    backDescription: String = "返回搜索结果",
) {
    val container = LocalContainer.current
    val vm: DiaryViewModel = viewModel { DiaryViewModel(container) }
    val date by vm.date.collectAsStateWithLifecycle()
    val session by vm.session.collectAsStateWithLifecycle()
    val sessionStatus = session?.status?.collectAsStateWithLifecycle()?.value
    val entry by vm.entry.collectAsStateWithLifecycle()
    val drafts by vm.drafts.collectAsStateWithLifecycle()
    val pastMidnight by vm.pastMidnight.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var askDelete by remember { mutableStateOf(false) }
    var jump by remember { mutableStateOf(false) }
    val unsavedLeave by vm.unsavedLeave.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val body = session?.text?.collectAsStateWithLifecycle()?.value.orEmpty()
    // The live Markdown editor's state, the same one the note page uses; fresh with each day.
    val editorState = remember(session) { NoteEditorState(vm::onInput) }
    /** The day and its text as they were when 提炼 was tapped: the sheet works on that snapshot. */
    var extracting by remember { mutableStateOf<Pair<LocalDate, String>?>(null) }
    // Set when the text came from a selection: then all of it is ticked to begin with.
    var extractingSelection by remember { mutableStateOf(false) }
    // What is selected in the entry right now, for the extract button over the keyboard.
    var selected by remember { mutableStateOf<String?>(null) }
    ErrorDialog(error) { vm.error.value = null }
    // The 排版 whose 撤销 is on screen, if any.
    var showingTidy by remember { mutableStateOf<DiaryViewModel.Tidied?>(null) }
    // One notice at a time and none for long: the newest replaces the one on screen, and each goes
    // by itself after a while (a snackbar with an action would otherwise stay until tapped).
    LaunchedEffect(vm) {
        merge(vm.messages.map { it to null }, vm.tidied.map { it.notice to it }).collectLatest { (text, t) ->
            snackbar.currentSnackbarData?.dismiss()
            // Typed on, or another day opened, before it got here: nothing left to undo.
            if (t != null && (vm.session.value !== t.session || t.session.text.value != t.after)) return@collectLatest
            val millis = if (t != null) NOTICE_MS else MESSAGE_MS
            showingTidy = t
            try {
                val result = withTimeoutOrNull(millis) { snackbar.showSnackbar(TimedVisuals(text, if (t != null) "撤销" else null, millis)) }
                if (result == null) snackbar.currentSnackbarData?.dismiss()
                if (result == SnackbarResult.ActionPerformed && t != null) vm.undoTidy(t)
            } finally {
                if (showingTidy === t) showingTidy = null
            }
        }
    }
    // The 撤销 goes as soon as it could no longer undo: typed on, another day, or the tab left.
    LaunchedEffect(showingTidy, body, session, active) {
        val t = showingTidy ?: return@LaunchedEffect
        if (!active || session !== t.session || body != t.after) snackbar.currentSnackbarData?.dismiss()
    }
    LaunchedEffect(vm) {
        vm.extracted.collect { r ->
            snackbar.currentSnackbarData?.dismiss()
            val res = withTimeoutOrNull(NOTICE_MS) { snackbar.showSnackbar(TimedVisuals(r.message, if (r.noteId != null) "打开" else null, NOTICE_MS)) }
            if (res == null) snackbar.currentSnackbarData?.dismiss()
            if (res == SnackbarResult.ActionPerformed && r.noteId != null) onOpenNote(r.noteId)
        }
    }
    LaunchedEffect(pickedDate) {
        if (pickedDate != null) {
            vm.open(LocalDate.parse(pickedDate))
            onPickedHandled()
        }
    }
    val locationAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.retryWeather() }
    LaunchedEffect(vm) { vm.askLocation.collect { locationAsk.launch(Manifest.permission.ACCESS_COARSE_LOCATION) } }
    // Save when going to the background; apply the midnight rule when coming back.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, vm) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_STOP -> vm.flush()
                Lifecycle.Event.ON_RESUME -> vm.onResume()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose {
            owner.lifecycle.removeObserver(obs)
            vm.flush()
        }
    }
    val cs = MaterialTheme.colorScheme
    val today = rememberToday()
    val streak by vm.streak.collectAsStateWithLifecycle()
    val habits by remember(date) { container.habits.observeDay(date) }.collectAsStateWithLifecycle(null)
    val habitsSince by remember { container.habits.observeFirstDate() }.collectAsStateWithLifecycle(null)
    // From the first check on, every day shows its record, an empty one too; never the future.
    val showHabits = !date.isAfter(today) && (date == today || habitsSince?.let { !date.isBefore(it) } == true)
    var editing by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val done: () -> Unit = {
        vm.flush()
        focusManager.clearFocus()
        keyboard?.hide()
    }
    var unsavedBack by rememberSaveable { mutableStateOf(false) }
    val returnToResults: (() -> Unit)? = onBackToResults?.let { back ->
        { vm.leavePage(back, onUnsaved = { unsavedBack = true }) }
    }
    BackHandler(!editing && returnToResults != null) { returnToResults?.invoke() }
    BackHandler(editing) { done() }
    LaunchedEffect(active) { if (!active && editing) done() }
    LaunchedEffect(editing) { onEditingChange(editing) }
    // Pulling the page down past its top starts writing, as a tap on the text does.
    val editorFocus = remember { FocusRequester() }
    val startWriting: () -> Unit = {
        runCatching { editorFocus.requestFocus() }
        keyboard?.show()
    }
    val canWrite = !editing && sessionStatus == DiarySession.Status.READY
    val pull = rememberPullToCreate(enabled = canWrite, onCreate = startWriting)

    val extractSelection: (String) -> Unit = { picked ->
        focusManager.clearFocus()
        extractingSelection = true
        extracting = date to picked
    }
    var toolbarHeight by remember { mutableStateOf(56.dp) }
    val toolbarDensity = LocalDensity.current
    val aiBusy by vm.aiBusy.collectAsStateWithLifecycle()
    val aiPreview by vm.aiPreview.collectAsStateWithLifecycle()
    val aiStatus by vm.aiStatus.collectAsStateWithLifecycle()
    var pendingAiSetup by remember { mutableStateOf<AiAction?>(null) }
    // The AI passes act on the selection when there is one, the whole body otherwise.
    val runAi: (AiAction) -> Unit = { kind ->
        val sel = editorState.value.selection
        when (kind) {
            AiAction.FORMAT -> vm.aiFormat(sel.start, sel.end)
            AiAction.POLISH -> vm.aiPolish(sel.start, sel.end)
            AiAction.SUMMARIZE -> vm.aiSummarize(sel.start, sel.end)
            AiAction.GENERATE -> vm.aiGenerate()
        }
    }
    LaunchedEffect(vm) { vm.needAiSetup.collect { pendingAiSetup = it } }
    // The same action creates or updates the day from its records and current editor text.
    val canGenerate = aiBusy == null && sessionStatus == DiarySession.Status.READY && !date.isAfter(today)
    val ambient = rememberAmbient()
    Box(Modifier.fillMaxSize().ambient(ambient)) {
    CompositionLocalProvider(LocalAmbient provides ambient) {
    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { GlassSnackbarHost(snackbar, Modifier.imePadding().padding(bottom = TabPageBottomInset + if (editing) toolbarHeight + 16.dp else 0.dp)) },
        topBar = {
            TabHeader("日记", streakText(streak)) {
                AnimatedContent(editing, transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.9f)) togetherWith fadeOut() }, label = "actions") { on ->
                    if (on) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (canGenerate) HeaderAction(Icons.Outlined.AutoAwesome, if (body.isBlank()) "AI生成日记" else "AI更新日记", { runAi(AiAction.GENERATE) })
                            Row(
                                Modifier.height(42.dp).clip(RoundedCornerShape(50)).background(Brush.linearGradient(listOf(AppTheme.extra.heroEnd, AppTheme.extra.heroStart))).clickable(onClick = done).padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Default.Check, null, tint = AppTheme.extra.onHero, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("完成", color = AppTheme.extra.onHero, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (returnToResults == null) HeaderAction(Icons.Outlined.Search, "搜索", onSearch)
                            else HeaderAction(Icons.AutoMirrored.Filled.ArrowBack, backDescription, returnToResults)
                            if (canGenerate) HeaderAction(Icons.Outlined.AutoAwesome, if (body.isBlank()) "AI生成日记" else "AI更新日记", { runAi(AiAction.GENERATE) })
                            val canExtract = entry != null && body.isNotBlank()
                            val canDelete = entry != null && sessionStatus != DiarySession.Status.UNSAVED
                            if (canExtract || canDelete) {
                                var more by remember(date) { mutableStateOf(false) }
                                Box {
                                    HeaderAction(Icons.Outlined.MoreVert, "更多日记操作", { more = true })
                                    DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                                        if (canExtract) DropdownMenuItem(text = { Text("提炼到笔记") },
                                            leadingIcon = { Icon(Icons.Outlined.Lightbulb, null) },
                                            onClick = { more = false; extractingSelection = false; extracting = date to body })
                                        if (canDelete) DropdownMenuItem(text = { Text("删除这篇", color = cs.error) },
                                            leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = cs.error) },
                                            onClick = { more = false; askDelete = true })
                                    }
                                }
                            }
                            SettingsAction(onSettings)
                        }
                    }
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            // Pinned: the day stays put while the page scrolls.
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val due by vm.dueWeek.collectAsStateWithLifecycle()
                due?.takeIf { !editing && date == today }?.let { w -> DuePrompt(w, today) { onOpenWeek(w) } }
                if (pastMidnight) {
                    Box(Modifier.fillMaxWidth().glass(MaterialTheme.shapes.large, glass, cs.secondary.copy(alpha = 0.12f))) {
                        Row(Modifier.padding(start = 18.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("已过零点，这一页还是 ${date.monthValue}月${date.dayOfMonth}日", modifier = Modifier.weight(1f), color = cs.onSurface)
                            TextButton(onClick = vm::goToday) { Text("去今天") }
                        }
                    }
                }
                DayHeader(
                    vm, date, entry, compact = editing,
                    onPrev = { vm.open(date.minusDays(1)) },
                    onNext = if (date.isBefore(today)) ({ vm.open(date.plusDays(1)) }) else null,
                    onToday = if (date != today) vm::goToday else null,
                    onJump = { jump = true },
                    onCalendar = { onCalendar(date) },
                    onWrite = startWriting.takeIf { canWrite },
                )
                AiStreamPreview(aiBusy != null, aiPreview, aiStatus, vm::cancelAi)
            }
            // Stepping a day slides the new page in from the side it lies on: a later day from the right.
            val lastDate = remember { arrayOf(date) }
            val shift = remember(date) { Animatable(lastDate[0].compareTo(date).coerceIn(-1, 1).toFloat() * -1f) }
            SideEffect { lastDate[0] = date }
            LaunchedEffect(shift) { shift.animateTo(0f, tween(320, easing = FastOutSlowInEasing)) }
            PullToCreateBox(pull, "下拉开始写", "松手开始写", Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = shift.value * 32.dp.toPx()
                        alpha = 1f - abs(shift.value) * 0.85f
                    }
                    .verticalScrollWithIndicator(rememberScrollState()).padding(horizontal = 16.dp)
                    .padding(top = 12.dp + with(LocalDensity.current) { pull.pulled.toDp() }, bottom = if (editing) TabPageBottomInset + toolbarHeight + 16.dp else 48.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Part of the page, above the text, so it scrolls away with it; put away while writing.
                if (!editing) {
                    DayCard(
                        vm, date, today, entry,
                        habits = habits?.takeIf { showHabits && it.shown.isNotEmpty() },
                        onStocktake = onStocktake,
                        onOpenStocktake = onOpenStocktake,
                        onOpenWeek = { onOpenWeek(date) },
                        onOpenNote = onOpenNote,
                    )
                }
                drafts.forEach { d ->
                    Box(Modifier.fillMaxWidth().glass(MaterialTheme.shapes.large, glass, cs.tertiary.copy(alpha = 0.12f))) {
                        Column(Modifier.padding(start = 18.dp, end = 8.dp, top = 12.dp)) {
                            Text("有一段没能保存进正文的文字（${d.reason}）", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                            RecoveryDraftPreview(d.id, d.text, cs.onSurfaceVariant)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                DiscardRecoveryDraft(d.id) { vm.discardDraft(d) }
                                TextButton(onClick = { vm.appendDraft(d) }) { Text("追加到正文") }
                            }
                        }
                    }
                }
                session?.let {
                    Editor(
                        it, today = date == today, state = editorState, onFocus = { f -> editing = f },
                        onExtract = extractSelection,
                        onSelection = { selected = it },
                        focus = editorFocus,
                    )
                }
            }
            }
        }
    }
    }
        // Over the keyboard: the format bar, with the extract button stacked above it while a
        // selection lasts (the system's selection menu puts app items last; this one is close).
        // The floating tab bar holds the bottom when the keyboard is down, so step over it then.
        AnimatedVisibility(
            visible = editing,
            modifier = Modifier.align(Alignment.BottomCenter)
                .imePadding()
                .padding(bottom = if (WindowInsets.isImeVisible) 0.dp else TabPageBottomInset)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 2 },
            exit = fadeOut(tween(120)) + slideOutVertically(tween(160)) { it / 2 },
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val text = selected
                AnimatedVisibility(
                    visible = text != null,
                    enter = fadeIn() + scaleIn(initialScale = 0.8f) + slideInVertically { it / 2 },
                    exit = fadeOut() + scaleOut(targetScale = 0.9f),
                ) {
                    ExtractSelectionButton(text?.count { !it.isWhitespace() } ?: 0) { text?.let(extractSelection) }
                }
                NoteFormatBar(editorState, onAi = runAi, aiBusy = aiBusy,
                    modifier = Modifier.onSizeChanged { toolbarHeight = with(toolbarDensity) { it.height.toDp() } })
            }
        }
    }

    if (askDelete) {
        ConfirmDialog(
            "删除这篇日记？", "日记会进回收站，30 天内可以恢复。", "删除", destructive = true,
            onConfirm = { askDelete = false; vm.delete() }, onDismiss = { askDelete = false },
        )
    }
    extracting?.let { (day, text) ->
        val notes by remember { container.notes.observeNotes() }.collectAsStateWithLifecycle(emptyList())
        val topics by remember { container.notes.observeTopics() }.collectAsStateWithLifecycle(emptyList())
        ExtractSheet(
            ExtractOrigin.day(day), text, notes, topics,
            fromSelection = extractingSelection,
            onDismiss = { extracting = null },
            onSaveNew = { b -> vm.extractToNew(day, b) { id -> extracting = null; onOpenNote(id) } },
            onAppend = { n, block -> extracting = null; vm.extractAppend(day, n, block) },
        )
    }
    if (jump) {
        DatePickDialog(initial = date, onDismiss = { jump = false }, onPick = { jump = false; vm.open(it) })
    }
    pendingAiSetup?.let { pendingKind ->
        AiConfigSheet(
            onDismiss = { pendingAiSetup = null },
            onSaved = {
                if (container.settings.aiApiKey.value.isNotBlank()) runAi(pendingKind)
            },
        )
    }
    if (unsavedLeave != null || unsavedBack) {
        ConfirmDialog(
            "这一天的内容没能保存", "正文和草稿都写不进去，离开就会丢失。可以先把全文复制到剪贴板，再离开。", "复制并离开",
            onConfirm = {
                session?.let { s ->
                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("日记", s.text.value))
                }
                if (unsavedBack) {
                    unsavedBack = false
                    onBackToResults?.invoke()
                } else unsavedLeave?.let(vm::dropUnsavedAndOpen)
            },
            onDismiss = { unsavedBack = false; vm.unsavedLeave.value = null },
        )
    }
}

/** Which list the day card has unfolded under its tiles. */
private enum class DayFold { DONE, NOTES, YEARS, STOCKTAKES }

/**
 * Everything the day gathered besides the writing, on one card above it instead of around it: the
 * mood; the daily habits as the battery left them; three tiles for the stocktake, the week's
 * review and what got done; and, when there are any, the notes taken from the day and the same
 * day in earlier years. Lists unfold inside the card, one at a time. Read-only but for the mood.
 */
@Composable
private fun DayCard(
    vm: DiaryViewModel,
    date: LocalDate,
    today: LocalDate,
    entry: DiaryEntry?,
    habits: HabitDay?,
    onStocktake: () -> Unit,
    onOpenStocktake: (String) -> Unit,
    onOpenWeek: () -> Unit,
    onOpenNote: (String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val stocktakes by vm.stocktakes.collectAsStateWithLifecycle()
    val review by vm.weekReview.collectAsStateWithLifecycle()
    val completed by vm.completed.collectAsStateWithLifecycle()
    val onThisDay by vm.onThisDay.collectAsStateWithLifecycle()
    val fromDay by vm.fromDay.collectAsStateWithLifecycle()
    var open by rememberSaveable(date) { mutableStateOf<DayFold?>(null) }
    fun toggle(f: DayFold) { open = if (open == f) null else f }
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .glass(shape, glass, cs.surface.copy(alpha = 0.06f), elevation = AppTheme.elevation.card)
            .clip(shape)
            .animateContentSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        val mood = !date.isAfter(today)
        if (mood) MoodLine(Mood.of(entry?.mood), today = date == today) { vm.setMood(it) }
        habits?.let {
            if (mood) CardRule()
            androidx.compose.runtime.key(date) {
                DiaryHabits(date, it, if (date == today) ({ habit -> vm.toggleTodayHabit(habit, date) }) else null)
            }
        }
        if (mood || habits != null) CardRule()
        // Three figures side by side, parted by hairlines rather than boxed one by one.
        DayFigures { tile, inline, rule ->
            val last = stocktakes.lastOrNull()
            DayTile(
                Icons.Outlined.Checklist,
                if (last != null && stocktakes.size > 1) "盘点 ${stocktakes.size} 次" else "当天盘点",
                last?.let { amount("¥" + Money.short(it.point.netWorth)) } ?: if (date == today) "去盘点" else "没有盘点",
                note = last?.let { s -> s.change?.takeIf { it != 0L }?.let { amount(Money.format(it, signed = true)) } ?: Dates.time(s.point.snapshot.at) },
                tint = cs.primary,
                muted = last == null,
                modifier = tile, inline = inline,
                active = open == DayFold.STOCKTAKES,
                onClick = when {
                    stocktakes.size > 1 -> ({ toggle(DayFold.STOCKTAKES) })
                    last != null -> ({ onOpenStocktake(last.point.snapshot.id) })
                    date == today -> onStocktake
                    else -> null
                },
            )
            rule()
            val first = review?.body?.lineSequence()?.firstOrNull { it.isNotBlank() }?.trim()
            DayTile(
                Icons.Outlined.ViewWeek,
                "周复盘",
                if (first != null) "已写" else "去写",
                note = first ?: Weeks.shortTitle(Weeks.start(date)),
                tint = cs.secondary,
                muted = first == null,
                modifier = tile, inline = inline,
                onClick = onOpenWeek,
            )
            rule()
            DayTile(
                Icons.Outlined.TaskAlt,
                "完成待办",
                "${completed.size} 项",
                note = completed.firstOrNull()?.title,
                tint = cs.tertiary,
                muted = completed.isEmpty(),
                active = open == DayFold.DONE,
                modifier = tile, inline = inline,
                onClick = if (completed.isNotEmpty()) ({ toggle(DayFold.DONE) }) else null,
            )
        }
        if (fromDay.isNotEmpty() || onThisDay.isNotEmpty()) {
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (fromDay.isNotEmpty()) FoldChip(Icons.Outlined.AutoStories, "提炼的笔记 ${fromDay.size}", open == DayFold.NOTES) { toggle(DayFold.NOTES) }
                if (onThisDay.isNotEmpty()) FoldChip(Icons.Outlined.History, "那年今日 ${onThisDay.size}", open == DayFold.YEARS) { toggle(DayFold.YEARS) }
            }
        }
        when (open) {
            DayFold.STOCKTAKES -> FoldList {
                stocktakes.asReversed().forEach { record ->
                    val point = record.point
                    Row(
                        Modifier.fillMaxWidth().clickable { onOpenStocktake(point.snapshot.id) }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(Dates.time(point.snapshot.at) + " 盘点", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(amount(Money.format(point.netWorth)), style = MaterialTheme.typography.bodyMedium)
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = cs.outline, modifier = Modifier.size(18.dp))
                    }
                }
            }
            DayFold.DONE -> FoldList {
                completed.forEach { t ->
                    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(18.dp).clip(CircleShape).background(cs.tertiary), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Check, null, tint = cs.onTertiary, modifier = Modifier.size(12.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(t.title, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    }
                }
            }
            DayFold.NOTES -> FoldList {
                fromDay.forEach { n ->
                    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { onOpenNote(n.id) }.padding(vertical = 6.dp)) {
                        Text(n.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        NoteText.preview(n.body).takeIf { it.isNotEmpty() }?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            DayFold.YEARS -> FoldList {
                onThisDay.forEach { e ->
                    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { vm.open(LocalDate.parse(e.date)) }.padding(vertical = 6.dp)) {
                        Text(e.date.take(4), style = MaterialTheme.typography.labelLarge, color = cs.primary, modifier = Modifier.width(48.dp))
                        Text(e.body.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty(), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            null -> Unit
        }
    }
}

/** A hairline between the day card's parts, fading out toward both ends. */
@Composable
private fun CardRule() {
    val color = MaterialTheme.colorScheme.outlineVariant
    Box(
        Modifier.padding(vertical = 8.dp).fillMaxWidth().height(1.dp).drawBehind {
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, color, color, Color.Transparent)))
        },
    )
}

/** Switch to ledger rows when three equal columns would split short Chinese labels. */
@Composable
private fun DayFigures(content: @Composable (Modifier, Boolean, @Composable () -> Unit) -> Unit) {
    val divider = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth / LocalDensity.current.fontScale < 285.dp) {
            Column { content(Modifier.fillMaxWidth(), true) {} }
        } else {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                content(Modifier.weight(1f).fillMaxHeight(), false) {
                    Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(28.dp).background(divider))
                }
            }
        }
    }
}
@Composable
private fun DayTile(
    icon: ImageVector,
    label: String,
    value: String,
    note: String?,
    tint: Color,
    modifier: Modifier,
    inline: Boolean,
    muted: Boolean = false,
    active: Boolean = false,
    onClick: (() -> Unit)?,
) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(tint.copy(alpha = if (active) 0.14f else 0f), tween(200), label = "tile")
    val surface = modifier.clip(MaterialTheme.shapes.small).background(bg)
        .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
        .heightIn(min = 48.dp).padding(horizontal = 4.dp, vertical = 4.dp)
    val title = @Composable {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(14.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
        }
    }
    val figure = @Composable {
        Text(value, style = MaterialTheme.typography.titleSmall.merge(com.assetboard.ui.theme.NumberStyle),
            fontWeight = FontWeight.SemiBold, color = if (onClick != null && muted) cs.primary else cs.onSurface)
    }
    val detail = @Composable {
        note?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant,
            maxLines = 2, overflow = TextOverflow.Ellipsis) }
    }
    if (inline) {
        Row(surface, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { title(); detail() }
            figure()
        }
    } else {
        Column(surface, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            title()
            figure()
            detail()
        }
    }
}

/** Unfolds one of the day card's lists; picked, it fills. */
@Composable
private fun FoldChip(icon: ImageVector, text: String, open: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val turn by animateFloatAsState(if (open) 180f else 0f, tween(220), label = "foldChip")
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(cs.primary.copy(alpha = if (open) 0.16f else 0.07f))
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = cs.primary, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = cs.primary)
        Icon(Icons.Default.ExpandMore, null, tint = cs.primary, modifier = Modifier.size(16.dp).rotate(turn))
    }
}

@Composable
private fun FoldList(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp, start = 2.dp)) { content() }
}

/** How long the 撤销 of an AI edit, or a note just extracted into, stays offered: long enough to read and reach. */
private const val NOTICE_MS = 4_000L

/** The day's summary stays read-only. Only today's sheet can change check-ins. */
@Composable
private fun DiaryHabits(date: LocalDate, day: HabitDay, onCheck: ((Habit) -> Unit)?) {
    val cs = MaterialTheme.colorScheme
    val spacing = AppTheme.spacing
    var expanded by rememberSaveable { mutableStateOf(false) }
    var checking by rememberSaveable { mutableStateOf(false) }
    if (checking && onCheck != null) HabitCheckInSheet(date, day, onCheck) { checking = false }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
                .clickable(role = Role.Button, onClickLabel = if (expanded) "收起指标明细" else "展开指标明细") { expanded = !expanded }
                .semantics { stateDescription = if (expanded) "已展开" else "已收起" }
                .heightIn(min = 48.dp).padding(horizontal = spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            Text("每日指标", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
            if (day.due > 0) {
                LinearProgressIndicator(
                    progress = { (day.done.toFloat() / day.due).coerceIn(0f, 1f) },
                    modifier = Modifier.width(48.dp).height(4.dp).clearAndSetSemantics { },
                    color = cs.primary, trackColor = cs.surfaceContainerHighest,
                    drawStopIndicator = {},
                )
            }
            Text(if (day.due == 0) "休息日" else "${day.done} / ${day.due}",
                style = MaterialTheme.typography.labelLarge.merge(com.assetboard.ui.theme.NumberStyle), color = cs.primary)
            Icon(Icons.Default.ExpandMore, null, Modifier.size(18.dp).rotate(if (expanded) 180f else 0f), tint = cs.onSurfaceVariant)
        }
        if (expanded) BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = spacing.xs, vertical = spacing.xs)) {
            val columns = if (maxWidth / LocalDensity.current.fontScale >= 260.dp) 2 else 1
            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                day.shown.chunked(columns).forEach { items ->
                    Row(horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                        items.forEach { habit ->
                            val done = habit.key in day.checked
                            val rest = !done && habit.key in day.skipped
                            val status = when { done -> "已完成"; rest -> "休息"; else -> "未完成" }
                            Row(Modifier.weight(1f).semantics(mergeDescendants = true) { stateDescription = status },
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                if (rest) {
                                    Text("休", Modifier.width(16.dp), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                                } else {
                                    Icon(if (done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                        null, Modifier.size(16.dp), tint = if (done) cs.primary else cs.outline)
                                }
                                Text(habit.label, style = MaterialTheme.typography.bodyMedium, color = if (done) cs.onSurface else cs.onSurfaceVariant)
                            }
                        }
                        if (items.size < columns) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        if (expanded && onCheck != null) TextButton(onClick = { checking = true }, modifier = Modifier.align(Alignment.End)) {
            Text("去打卡")
        }
    }
}

/**
 * The day's mood as five faces on the day card's first line; tapping the chosen one again clears
 * it. Only shown here, in the calendar and on the week's page: nothing adds it up.
 */
@Composable
private fun MoodLine(mood: Mood?, today: Boolean, onPick: (Mood?) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    FlowRow(Modifier.fillMaxWidth().padding(start = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        Column {
            Text(if (today) "今天心情" else "这天心情", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            AnimatedContent(mood, transitionSpec = { (fadeIn() + slideInVertically { it / 2 }) togetherWith fadeOut() }, label = "moodLabel") { m ->
                Text(m?.label ?: "点一下记下来", style = MaterialTheme.typography.titleSmall, color = if (m == null) cs.outline else cs.onSurface, maxLines = 1)
            }
        }
        Row { Mood.entries.forEach { m ->
            val chosen = m == mood
            val scale by animateFloatAsState(if (chosen) 1.22f else 1f, spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMediumLow), label = "moodScale")
            val fade by animateFloatAsState(if (mood == null || chosen) 1f else 0.4f, tween(220), label = "moodFade")
            val ring by animateColorAsState(if (chosen) cs.primary.copy(alpha = 0.16f) else Color.Transparent, tween(220), label = "moodRing")
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(ring)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onPick(if (chosen) null else m)
                    }
                    .semantics {
                        contentDescription = "心情：" + m.label
                        selected = chosen
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(m.emoji, fontSize = 20.sp, modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale; alpha = fade })
            }
        } }
    }
}

private fun streakText(n: Int): String = when (n) {
    0 -> "今天写下第一篇吧"
    1 -> "已连续记录 1 天"
    else -> "已连续记录 $n 天"
}

private object EXTRACT_ITEM

/** A gradient capsule over the keyboard while text is selected: one tap takes it into a note. */
@Composable
private fun ExtractSelectionButton(chars: Int, onClick: () -> Unit) {
    val extra = AppTheme.extra
    val shape = RoundedCornerShape(50)
    Row(
        Modifier
            .padding(bottom = 12.dp)
            .shadow(14.dp, shape, ambientColor = extra.heroStart, spotColor = extra.heroStart)
            .clip(shape)
            .background(Brush.linearGradient(listOf(extra.heroEnd, extra.heroStart)))
            .clickable(onClick = onClick)
            .height(48.dp)
            .padding(start = 8.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(extra.onHero), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Lightbulb, null, tint = extra.heroStart, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text("提炼选中的 $chars 字", color = extra.onHero, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun Editor(
    session: DiarySession,
    today: Boolean,
    state: NoteEditorState,
    onFocus: (Boolean) -> Unit,
    /** The selected text, from 提炼到笔记 in the selection menu. */
    onExtract: (String) -> Unit = {},
    /** The text selected now, or null when nothing (or only spaces) is. */
    onSelection: (String?) -> Unit = {},
    /** Lets the page start the writing (a pull) as a tap on the text does. */
    focus: FocusRequester? = null,
) {
    val cs = MaterialTheme.colorScheme
    val text by session.text.collectAsStateWithLifecycle()
    val status by session.status.collectAsStateWithLifecycle()
    val savedAt by session.savedAt.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // External text (a tidy, a restore) lands at the end; our own keystrokes are already equal
    // and this is a no-op. An external change drops the undo history with it.
    LaunchedEffect(session) {
        session.text.collect { t ->
            if (session.status.value != DiarySession.Status.UNSAVED) state.sync(t)
        }
    }
    val selection = state.value.selection
    val picked = if (selection.collapsed) null else state.value.text.substring(selection.min, selection.max).trim().takeIf { it.isNotEmpty() }
    LaunchedEffect(picked) { onSelection(picked) }
    DisposableEffect(session) { onDispose { onSelection(null) } }
    // Every day opens for reading, an empty one too: the keyboard comes up only on a tap or a pull.

    if (status == DiarySession.Status.UNSAVED) {
        Surface(color = cs.errorContainer, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(start = 18.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("无法保存，请先复制内容", color = cs.onErrorContainer, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("日记", state.value.text))
                }) { Text("复制全部") }
            }
        }
    }
    // Writing straight on the page, as in a paper journal: no box around it. While typing, a
    // slim bar of the accent grows down the margin to say where the keyboard goes.
    val mark by animateFloatAsState(if (state.focused) 1f else 0f, tween(Motion.MEDIUM, easing = Motion.Emphasized), label = "editor")
    val accent = cs.primary
    Box(
        Modifier.fillMaxWidth().drawBehind {
            if (mark > 0f) {
                val x = 1.5.dp.toPx()
                drawLine(
                    Brush.verticalGradient(listOf(accent.copy(alpha = 0.7f), accent.copy(alpha = 0f)), endY = size.height * mark),
                    Offset(x, 6.dp.toPx()), Offset(x, 6.dp.toPx() + (size.height - 12.dp.toPx()) * mark),
                    strokeWidth = 3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
            }
        },
    ) {
        MarkdownBody(
            state = state,
            minHeight = 270.dp,
            lineHeight = 31.sp,
            focusRequester = focus,
            // Selecting text offers to take just that into a note.
            fieldExtras = Modifier.appendTextContextMenuComponents {
                val sel = state.value.selection
                if (!sel.collapsed && state.value.text.substring(sel.min, sel.max).isNotBlank()) {
                    separator()
                    item(EXTRACT_ITEM, "提炼到笔记") {
                        onExtract(state.value.text.substring(sel.min, sel.max).trim())
                        close()
                    }
                }
            },
            onFocus = onFocus,
            hint = { style -> Text(if (today) "今天过得怎么样？" else "这一天发生了什么？", style = style.copy(color = cs.outline)) },
            // The diary is free editing: its first line is just the first line, not a title.
            promoteTitle = false,
            footer = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val count = state.value.text.count { !it.isWhitespace() }
                    Text("$count 字", style = MaterialTheme.typography.labelMedium.merge(com.assetboard.ui.theme.NumberStyle), color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
                    if (status == DiarySession.Status.READY) LocalSaveStatus(session.dirty, savedAt, state.value.text.isNotEmpty())
                }
            },
        )
    }
}

@Composable
private fun DayHeader(
    vm: DiaryViewModel,
    date: LocalDate,
    entry: DiaryEntry?,
    compact: Boolean,
    onPrev: () -> Unit,
    onNext: (() -> Unit)?,
    onToday: (() -> Unit)?,
    onJump: () -> Unit,
    onCalendar: () -> Unit,
    onWrite: (() -> Unit)?,
) {
    val cs = MaterialTheme.colorScheme
    val holidays by vm.holidays.collectAsStateWithLifecycle()
    val weather by vm.weather.collectAsStateWithLifecycle()
    val weatherOn by LocalContainer.current.settings.weatherEnabled.collectAsStateWithLifecycle()
    val networkOn by LocalContainer.current.settings.networkEnabled.collectAsStateWithLifecycle()
    val info = remember(date) { ChineseCalendar.info(date) }
    val mark = holidays.mark(date)
    var cityPicker by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().animateContentSize().padding(horizontal = 6.dp, vertical = 2.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs), itemVerticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClickLabel = "选择日期", onClick = onJump)
                .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                // The date rolls with the step: a later day comes up from below, an earlier one from above.
                val roll: AnimatedContentTransitionScope<LocalDate>.() -> ContentTransform = {
                    val later = targetState > initialState
                    (slideInVertically(tween(280, easing = FastOutSlowInEasing)) { if (later) it / 2 else -it / 2 } + fadeIn(tween(220, delayMillis = 40))) togetherWith
                        (slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { if (later) -it / 2 else it / 2 } + fadeOut(tween(140))) using
                        SizeTransform(clip = false)
                }
                AnimatedContent(date, transitionSpec = roll, label = "day") { d ->
                    Text(
                        d.dayOfMonth.toString(),
                        style = if (compact) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.Bold,
                        color = cs.primary,
                    )
                }
                Spacer(Modifier.width(12.dp))
                AnimatedContent(date, transitionSpec = roll, label = "dayInfo") { d ->
                    Column {
                        Text("${d.monthValue}月 · ${Recurrence.weekName(d.dayOfWeek)}", style = MaterialTheme.typography.titleMedium)
                        Text("${d.year} · 农历${ChineseCalendar.info(d).lunar}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
            }
            // Day stepping around the calendar: previous, the month view, back to today when away, next up to today.
            Row(
                Modifier.clip(CircleShape).background(cs.surfaceContainerHigh),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onPrev) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "前一天") }
                IconButton(onClick = onCalendar) { Icon(Icons.Outlined.CalendarMonth, "日历", tint = cs.primary, modifier = Modifier.size(20.dp)) }
                if (onToday != null) {
                    TextButton(onClick = onToday) { Text("今天") }
                }
                IconButton(onClick = { onNext?.invoke() }, enabled = onNext != null) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "后一天") }
            }
        }
        if (!compact) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 10.dp)) {
                onWrite?.let { Chip(Icons.Outlined.EditNote, if (entry?.body.isNullOrBlank()) "写日记" else "继续写", cs.primary, it) }
                info.solarTerm?.let { Tag(it, cs.tertiary) }
                info.festivals.forEach { Tag(it, cs.secondary) }
                mark?.let { Tag(if (it.isOffDay) "${it.name} · 休" else "${it.name} · 班", if (it.isOffDay) AppTheme.extra.gain else cs.onSurfaceVariant) }
                if (networkOn && weatherOn && entry != null && entry.body.isNotBlank()) {
                    when {
                        weather == WeatherUi.Loading -> Chip(Icons.Outlined.Cloud, "正在获取天气…", cs.onSurfaceVariant)
                        entry.weatherCode != null -> Chip(
                            weatherIcon(entry.weatherCode),
                            listOfNotNull(
                                WeatherService.describe(entry.weatherCode),
                                if (entry.tempMin != null && entry.tempMax != null) "${entry.tempMin.toInt()}~${entry.tempMax.toInt()}°C" else null,
                                entry.city,
                            ).joinToString(" · "),
                            cs.tertiary,
                        ) { cityPicker = true }
                        weather == WeatherUi.NeedCity -> Chip(Icons.Outlined.LocationOn, "定位不可用 · 选城市", cs.primary) { cityPicker = true }
                        else -> {
                            Chip(Icons.Outlined.Refresh, "天气未获取 · 重试", cs.primary) { vm.retryWeather() }
                            Chip(Icons.Outlined.LocationOn, "选城市", cs.primary) { cityPicker = true }
                        }
                    }
                }
            }
        }
    }
    if (cityPicker) CityDialog(vm, onDismiss = { cityPicker = false }) { cityPicker = false; vm.retryWeather(it) }
}

private fun weatherIcon(code: Int?): ImageVector = when (code) {
    0, 1 -> Icons.Outlined.WbSunny
    in 71..77, 85, 86 -> Icons.Outlined.AcUnit
    in 95..99 -> Icons.Outlined.Thunderstorm
    in 51..67, in 80..82 -> Icons.Outlined.WaterDrop
    else -> Icons.Outlined.Cloud
}

@Composable
private fun Chip(icon: ImageVector, text: String, color: Color, onClick: (() -> Unit)? = null) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.10f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

@Composable
private fun Tag(text: String, color: Color) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.10f)).padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
private fun CityDialog(vm: DiaryViewModel, onDismiss: () -> Unit, onPick: (Place) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选城市") },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(q, { q = it }, singleLine = true, placeholder = { Text("城市名，如 上海") }, modifier = Modifier.weight(1f))
                    TextButton(onClick = { scope.launch { results = vm.searchCity(q) } }, enabled = q.isNotBlank()) { Text("搜索") }
                }
                results?.let { r ->
                    if (r.isEmpty()) Text("没有找到，或网络不可用", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                    r.forEach { p ->
                        Text(p.city.orEmpty(), modifier = Modifier.fillMaxWidth().clickable { onPick(p) }.padding(vertical = 10.dp))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** Monday for last week, Sunday evening for this one: a nudge while the review is empty. */
@Composable
private fun DuePrompt(week: LocalDate, today: LocalDate, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().glass(MaterialTheme.shapes.large, glass, cs.secondary.copy(alpha = 0.14f))) {
        Row(Modifier.padding(start = 18.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.ViewWeek, null, tint = cs.secondary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                if (week == Weeks.start(today)) "这周快过完了，写写复盘？" else "上周的复盘还没写",
                color = cs.onSurface, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onClick) { Text("去写") }
        }
    }
}
