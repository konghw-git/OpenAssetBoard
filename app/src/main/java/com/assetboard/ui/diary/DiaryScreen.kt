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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.tint
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.assetboard.domain.AiAction
import com.assetboard.domain.HabitDay
import com.assetboard.domain.Habit
import com.assetboard.domain.HabitProgress
import com.assetboard.ui.components.HabitCheckInSheet
import com.assetboard.ui.todo.rememberToday
import com.assetboard.domain.Mood
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Share
import androidx.lifecycle.createSavedStateHandle
import com.assetboard.data.Countdown
import com.assetboard.data.HabitRepository
import com.assetboard.domain.notes.NoteMarkdown
import com.assetboard.ui.components.LocalCurrency
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.YearMonth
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
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.PushPin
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
import androidx.compose.ui.unit.Dp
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.layout.navigationBarsPadding
import com.assetboard.ui.notes.ExtractOrigin
import com.assetboard.ui.components.GlassSnackbarHost
import com.assetboard.ui.TabPageBottomInset
import androidx.compose.animation.scaleOut
import androidx.compose.material3.FabPosition
import androidx.compose.ui.draw.shadow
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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.assetboard.data.DiaryEntry
import com.assetboard.data.DiarySession
import com.assetboard.data.net.Place
import com.assetboard.data.net.WeatherService
import com.assetboard.domain.CountdownState
import com.assetboard.domain.Countdowns
import com.assetboard.domain.Dates
import com.assetboard.domain.Money
import com.assetboard.domain.calendar.ChineseCalendar
import com.assetboard.domain.todo.Recurrence
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.widget.CountdownEditorSheet
import com.assetboard.ui.components.AiConfigSheet
import com.assetboard.ui.components.ConfirmDialog
import com.assetboard.ui.components.DelayedFocusEffect
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.LocalBackdrop
import com.assetboard.ui.components.RecoveryDraftPreview
import com.assetboard.ui.components.DiscardRecoveryDraft
import com.assetboard.ui.components.DatePickDialog
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SheetGroupCard
import com.assetboard.ui.components.SheetHeader
import com.assetboard.ui.components.amount
import com.assetboard.ui.components.backdropSource
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.rememberBackdrop
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.components.rememberSheetAction
import com.assetboard.ui.components.rememberSheetDismiss
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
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
    onOpenStocktake: (String) -> Unit = { onStocktake() },
    onBackToResults: (() -> Unit)? = null,
    backDescription: String = "返回搜索结果",
) {
    val container = LocalContainer.current
    val vm: DiaryViewModel = viewModel { DiaryViewModel(container, createSavedStateHandle()) }
    val date by vm.date.collectAsStateWithLifecycle()
    val session by vm.session.collectAsStateWithLifecycle()
    val sessionStatus = session?.status?.collectAsStateWithLifecycle()?.value
    val entry by vm.entry.collectAsStateWithLifecycle()
    val drafts by vm.drafts.collectAsStateWithLifecycle()
    val pastMidnight by vm.pastMidnight.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var askDelete by remember { mutableStateOf(false) }
    var jump by remember { mutableStateOf(false) }
    val unsavedLeave by vm.unsavedLeave.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val body = session?.text?.collectAsStateWithLifecycle()?.value.orEmpty()
    // The live Markdown editor's state, the same one the note page uses; fresh with each day's session.
    val editorState = remember(session) {
        NoteEditorState(vm::onInput).apply {
            session?.text?.value?.let(::sync)
        }
    }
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
                if (result == SnackbarResult.ActionPerformed && t != null) {
                    vm.undoTidy(t) { editorState.apply(it) }
                }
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
    val habits by remember(date) { container.habits.observeDay(date) }.collectAsStateWithLifecycle(null)
    val habitDays by remember(date) { container.habits.observeTotalDaysUpTo(date) }.collectAsStateWithLifecycle(emptyMap())
    val habitStreaks by remember(date) { container.habits.observeStreaksUpTo(date) }.collectAsStateWithLifecycle(emptyMap())
    val habitsSince by remember { container.habits.observeFirstDate() }.collectAsStateWithLifecycle(null)
    // From the first check on, every day shows its record, an empty one too; recent make-up days also show.
    val canMakeUpHabits = HabitRepository.canMakeUp(date, today)
    val showHabits = !date.isAfter(today) && (date == today || canMakeUpHabits || habitsSince?.let { !date.isBefore(it) } == true)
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
    // The AI passes act on the selection when there is one, the whole body otherwise, landing on EditHistory.
    val runAi: (AiAction) -> Unit = { kind ->
        val sel = editorState.value.selection
        val applyToHistory: (com.assetboard.domain.notes.NoteMarkdownEdit.Result) -> Unit = { editorState.apply(it) }
        when (kind) {
            AiAction.FORMAT -> vm.aiFormat(sel.start, sel.end, applyToHistory)
            AiAction.POLISH -> vm.aiPolish(sel.start, sel.end, applyToHistory)
            AiAction.SUMMARIZE -> vm.aiSummarize(sel.start, sel.end, applyToHistory)
            AiAction.GENERATE -> vm.aiGenerate(applyToHistory)
        }
    }
    fun formatDayMarkdown(): String = buildString {
        val week = Recurrence.weekName(date.dayOfWeek)
        val mood = Mood.of(entry?.mood)?.let { "${it.emoji} ${it.label}" }
        val weatherText = entry?.let { e ->
            listOfNotNull(
                e.weatherCode?.let(WeatherService::describe),
                if (e.tempMin != null && e.tempMax != null) "${e.tempMin.toInt()}~${e.tempMax.toInt()}°C" else null,
                e.city,
            ).joinToString(" ").takeIf { it.isNotEmpty() }
        }
        val meta = listOfNotNull(week, mood, weatherText).joinToString(" · ")
        append("# $date")
        if (meta.isNotEmpty()) append(" · $meta")
        append("\n\n")
        append(body.trim())
    }
    fun copyFullText() {
        val plain = NoteMarkdown.plainText(body).ifBlank { body }
        context.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("日记", plain))
        scope.launch { snackbar.showSnackbar("已复制日记全文") }
    }
    fun shareDayMarkdown() {
        val md = formatDayMarkdown()
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "${date} 日记")
            putExtra(Intent.EXTRA_TEXT, md)
        }
        runCatching { context.startActivity(Intent.createChooser(send, "分享 / 导出 Markdown")) }
    }
    var pendingMonthExport by remember { mutableStateOf<YearMonth?>(null) }
    val monthExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/markdown"),
    ) { uri ->
        val ym = pendingMonthExport
        pendingMonthExport = null
        if (uri == null || ym == null) return@rememberLauncherForActivityResult
        scope.launch {
            val content = vm.exportMonthMarkdown(ym)
            if (content.isBlank()) {
                snackbar.showSnackbar("本月还没有日记可导出")
                return@launch
            }
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                    } != null
                }.getOrDefault(false)
            }
            snackbar.showSnackbar(if (ok) "已导出 ${ym.year}年${ym.monthValue}月 Markdown 归档" else "导出失败，请重试")
        }
    }
    LaunchedEffect(vm) { vm.needAiSetup.collect { pendingAiSetup = it } }
    // The same action creates or updates the day from its records and current editor text.
    val canGenerate = aiBusy == null && sessionStatus == DiarySession.Status.READY && !date.isAfter(today)
    val ambient = rememberAmbient()
    val pageBackdrop = rememberBackdrop()
    val pageScroll = rememberScrollState()
    val reducedMotion = rememberReducedMotion()
    val imeVisible = WindowInsets.isImeVisible
    val editorBottomClearance = if (editing) (if (imeVisible) 0.dp else TabPageBottomInset) + toolbarHeight + 20.dp else 48.dp
    Box(Modifier.fillMaxSize().ambient(ambient)) {
    CompositionLocalProvider(LocalAmbient provides ambient) {
    Box(Modifier.fillMaxSize().backdropSource(pageBackdrop)) {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TabHeader(
                titleContent = { DiaryArtTitle() },
                subtitle = null,
            ) {
                AnimatedContent(editing, transitionSpec = { (fadeIn(tween(Motion.SHORT)) + scaleIn(tween(Motion.SHORT), initialScale = 0.92f)) togetherWith fadeOut(tween(120)) }, label = "actions") { on ->
                    if (on) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (canGenerate) HeaderAction(Icons.Outlined.AutoAwesome, if (body.isBlank()) "AI生成日记" else "AI更新日记", { runAi(AiAction.GENERATE) })
                            val doneSource = remember { MutableInteractionSource() }
                            Box(
                                Modifier
                                    .heightIn(min = 48.dp)
                                    .clickable(interactionSource = doneSource, indication = null, role = Role.Button, onClick = done),
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(
                                    Modifier
                                        .height(40.dp)
                                        .pressScale(doneSource, 0.95f)
                                        .clip(RoundedCornerShape(50))
                                        .background(Brush.linearGradient(listOf(AppTheme.extra.heroEnd, AppTheme.extra.heroStart)))
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Default.Check, null, tint = AppTheme.extra.onHero, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("完成", color = AppTheme.extra.onHero, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (returnToResults == null) HeaderAction(Icons.Outlined.Search, "搜索", onSearch)
                            else HeaderAction(Icons.AutoMirrored.Filled.ArrowBack, backDescription, returnToResults)
                            if (canGenerate) HeaderAction(Icons.Outlined.AutoAwesome, if (body.isBlank()) "AI生成日记" else "AI更新日记", { runAi(AiAction.GENERATE) })
                            val hasText = body.isNotBlank()
                            val canExtract = entry != null && hasText
                            val canDelete = entry != null && sessionStatus != DiarySession.Status.UNSAVED
                            var more by remember(date) { mutableStateOf(false) }
                            Box {
                                HeaderAction(Icons.Outlined.MoreVert, "更多日记操作", { more = true })
                                DropdownMenu(
                                    expanded = more,
                                    onDismissRequest = { more = false },
                                    shape = RoundedCornerShape(18.dp),
                                    containerColor = cs.surfaceContainer,
                                ) {
                                    if (hasText) {
                                        DropdownMenuItem(
                                            text = { Text("复制全文") },
                                            leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                                            onClick = { more = false; copyFullText() },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("分享 / 导出 Markdown") },
                                            leadingIcon = { Icon(Icons.Outlined.Share, null) },
                                            onClick = { more = false; shareDayMarkdown() },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("导出本月 Markdown") },
                                        leadingIcon = { Icon(Icons.Outlined.FileDownload, null) },
                                        onClick = {
                                            more = false
                                            val ym = YearMonth.from(date)
                                            scope.launch {
                                                val preview = vm.exportMonthMarkdown(ym)
                                                if (preview.isBlank()) {
                                                    snackbar.showSnackbar("本月还没有日记可导出")
                                                } else {
                                                    pendingMonthExport = ym
                                                    monthExportLauncher.launch("diary-$ym.md")
                                                }
                                            }
                                        },
                                    )
                                    if (canExtract) DropdownMenuItem(
                                        text = { Text("提炼到笔记") },
                                        leadingIcon = { Icon(Icons.Outlined.Lightbulb, null, tint = cs.primary) },
                                        onClick = { more = false; extractingSelection = false; extracting = date to body },
                                    )
                                    if (canDelete) DropdownMenuItem(
                                        text = { Text("删除这篇", color = cs.error) },
                                        leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = cs.error) },
                                        onClick = { more = false; askDelete = true },
                                    )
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
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (pastMidnight) {
                    Box(Modifier.fillMaxWidth().glass(MaterialTheme.shapes.large, glass, cs.secondary.copy(alpha = 0.12f))) {
                        Row(Modifier.padding(start = 18.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "已过零点，这一页还是 ${date.monthValue}月${date.dayOfMonth}日",
                                style = MaterialTheme.typography.bodyMedium.merge(NumberStyle),
                                modifier = Modifier.weight(1f),
                                color = cs.onSurface,
                            )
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
            val shift = remember(date) {
                Animatable(if (reducedMotion) 0f else lastDate[0].compareTo(date).coerceIn(-1, 1).toFloat() * -1f)
            }
            SideEffect { lastDate[0] = date }
            LaunchedEffect(shift, reducedMotion) {
                if (reducedMotion) shift.snapTo(0f)
                else shift.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
            }
            PullToCreateBox(pull, "下拉开始写", "松手开始写", Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = shift.value * 32.dp.toPx()
                        alpha = 1f - abs(shift.value) * 0.85f
                    }
                    .verticalScrollWithIndicator(pageScroll)
                    .padding(horizontal = 16.dp)
                    .padding(
                        top = 8.dp,
                        bottom = editorBottomClearance,
                    ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Smooth critically damped fold-away when entering writing mode so the editor never jumps 300dp.
                AnimatedVisibility(
                    visible = !editing,
                    enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.MEDIUM)),
                    exit = shrinkVertically(Motion.soft()) + fadeOut(tween(Motion.SHORT)),
                ) {
                    DayCard(
                        vm, date, today, entry,
                        habits = habits?.takeIf { showHabits && it.shown.isNotEmpty() },
                        habitDays = habitDays,
                        habitStreaks = habitStreaks,
                        onStocktake = onStocktake,
                        onOpenStocktake = onOpenStocktake,
                        onOpenNote = onOpenNote,
                        onCountdownDeleted = { deleted ->
                            scope.launch {
                                snackbar.currentSnackbarData?.dismiss()
                                val res = withTimeoutOrNull(NOTICE_MS) {
                                    snackbar.showSnackbar(TimedVisuals("已删除倒数日「${deleted.title}」", "撤销", NOTICE_MS))
                                }
                                if (res == null) snackbar.currentSnackbarData?.dismiss()
                                if (res == SnackbarResult.ActionPerformed) vm.restoreCountdown(deleted)
                            }
                        },
                    )
                }
                drafts.forEach { d ->
                    Box(Modifier.fillMaxWidth().glass(MaterialTheme.shapes.large, glass, cs.tertiary.copy(alpha = 0.12f))) {
                        Column(Modifier.padding(start = 18.dp, end = 8.dp, top = 12.dp)) {
                            Text("有一段没能保存进正文的文字（${d.reason}）", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                            RecoveryDraftPreview(d.id, d.text, cs.onSurfaceVariant)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                DiscardRecoveryDraft(d.id) { vm.discardDraft(d) }
                                TextButton(onClick = { vm.appendDraft(d) { editorState.apply(it) } }) { Text("追加到正文") }
                            }
                        }
                    }
                }
                session?.let {
                    Editor(
                        session = it,
                        today = date == today,
                        state = editorState,
                        scrollState = pageScroll,
                        bottomInset = editorBottomClearance,
                        onFocus = { f -> editing = f },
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
    }
        // Soft scroll-edge protection beneath the floating frosted format bar.
        if (editing && pageScroll.canScrollForward) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .imePadding()
                    .height((if (imeVisible) 0.dp else TabPageBottomInset) + toolbarHeight + 28.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            1f to cs.background.copy(alpha = 0.56f),
                        ),
                    ),
            )
        }
        CompositionLocalProvider(LocalBackdrop provides pageBackdrop) {
            GlassSnackbarHost(
                snackbar,
                Modifier
                    .align(Alignment.BottomCenter)
                    .imePadding()
                    .padding(bottom = TabPageBottomInset + if (editing) toolbarHeight + 16.dp else 0.dp),
                pageBackdrop,
            )
            // Over the keyboard: the format bar, with the extract button stacked above it while a
            // selection lasts (the system's selection menu puts app items last; this one is close).
            // Measuring the outer container ensures toolbarHeight accounts for both bars!
            AnimatedVisibility(
                visible = editing,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .imePadding()
                    .padding(bottom = if (imeVisible) 0.dp else TabPageBottomInset)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 2 },
                exit = fadeOut(tween(120)) + slideOutVertically(tween(160)) { it / 2 },
            ) {
                Column(
                    modifier = Modifier.onSizeChanged { toolbarHeight = with(toolbarDensity) { it.height.toDp() } },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val text = selected
                    AnimatedVisibility(
                        visible = text != null,
                        enter = fadeIn(tween(Motion.SHORT)) + scaleIn(Motion.snappy(), initialScale = 0.88f) + slideInVertically { it / 2 },
                        exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.92f),
                    ) {
                        ExtractSelectionButton(text?.count { !it.isWhitespace() } ?: 0) { text?.let(extractSelection) }
                    }
                    NoteFormatBar(editorState, onAi = runAi, aiBusy = aiBusy)
                }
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
 * mood; the daily habits as the battery left them; two tiles for the stocktake and what got done;
 * and, when there are any, the notes taken from the day and the same day in earlier years. Lists
 * unfold inside the card, one at a time. Read-only but for the mood.
 */
@Composable
private fun DayCard(
    vm: DiaryViewModel,
    date: LocalDate,
    today: LocalDate,
    entry: DiaryEntry?,
    habits: HabitDay?,
    habitDays: Map<String, Int>,
    habitStreaks: Map<String, Int>,
    onStocktake: () -> Unit,
    onOpenStocktake: (String) -> Unit,
    onOpenNote: (String) -> Unit,
    onCountdownDeleted: (Countdown) -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val settings = LocalContainer.current.settings
    val collapsed by settings.compactDiaryCard.collectAsStateWithLifecycle()
    val stocktakes by vm.stocktakes.collectAsStateWithLifecycle()
    val completed by vm.completed.collectAsStateWithLifecycle()
    val onThisDay by vm.onThisDay.collectAsStateWithLifecycle()
    val fromDay by vm.fromDay.collectAsStateWithLifecycle()
    val countdowns by vm.countdowns.collectAsStateWithLifecycle()
    val countdownStates = remember(countdowns, date, today) {
        val ordered = Countdowns.ordered(countdowns, date)
        if (date == today) ordered else ordered.filter { it.isToday }
    }
    var editingCountdown by remember { mutableStateOf<Pair<Boolean, String?>>(false to null) }
    var open by rememberSaveable(date) { mutableStateOf<DayFold?>(null) }
    fun toggle(f: DayFold) { open = if (open == f) null else f }
    val chosenMood = Mood.of(entry?.mood)
    val canMood = !date.isAfter(today)
    val shape = RoundedCornerShape(if (collapsed) 18.dp else 22.dp)
    if (editingCountdown.first) {
        CountdownEditorSheet(
            id = editingCountdown.second,
            onDismiss = { editingCountdown = false to null },
            onDeleted = onCountdownDeleted,
        )
    }
    Box(
        Modifier
            .fillMaxWidth()
            .glass(shape, glass, cs.surface.copy(alpha = 0.04f), elevation = AppTheme.elevation.card)
            .clip(shape)
            .drawBehind {
                drawRect(
                    Brush.horizontalGradient(
                        listOf(
                            cs.primary.copy(alpha = if (dark) 0.06f else 0.035f),
                            Color.Transparent,
                            cs.secondary.copy(alpha = if (dark) 0.05f else 0.03f),
                        ),
                    ),
                )
            }
            .animateContentSize(Motion.soft()),
    ) {
        if (collapsed) {
            CollapsedDayStrip(
                mood = chosenMood.takeIf { canMood },
                canMood = canMood,
                habits = habits,
                featuredCountdown = countdownStates.firstOrNull(),
                stocktakes = stocktakes,
                completedCount = completed.size,
                notesCount = fromDay.size,
                yearsCount = onThisDay.size,
                onExpand = { settings.setBool(settings.compactDiaryCard, false) },
            )
            return@Box
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (canMood) {
                MoodLine(
                    mood = chosenMood,
                    today = date == today,
                    onPick = { vm.setMood(it) },
                    onCollapse = { settings.setBool(settings.compactDiaryCard, true) },
                )
            } else {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("当日概览", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
                    CardFoldButton(collapsed = false) { settings.setBool(settings.compactDiaryCard, true) }
                }
            }
            habits?.let {
                val canEditHabits = HabitRepository.canMakeUp(date, today)
                androidx.compose.runtime.key(date) {
                    DiaryHabits(
                        date = date,
                        isToday = date == today,
                        day = it,
                        totalDays = habitDays,
                        streaks = habitStreaks,
                        onCheck = if (canEditHabits) ({ habit -> vm.toggleHabitOnDate(habit, date) }) else null,
                        onToggleSkip = if (canEditHabits) ({ habit -> vm.toggleHabitSkipOnDate(habit, date) }) else null,
                    )
                }
            }
            if (countdownStates.isNotEmpty()) {
                androidx.compose.runtime.key(date) {
                    DiaryCountdowns(
                        date = date,
                        isTodayView = date == today,
                        states = countdownStates,
                        onEdit = { editingCountdown = true to it },
                        onAdd = { editingCountdown = true to null },
                        onTogglePin = vm::toggleCountdownPin,
                    )
                }
            }
            // Two compact domain-tinted bento cells; switch to compact rows only on very narrow large-font screens.
            DayFigures { tile, inline ->
                val last = stocktakes.lastOrNull()
                val currencySymbol = LocalCurrency.current.symbol
                DayTile(
                    icon = Icons.Outlined.Checklist,
                    label = if (last != null && stocktakes.size > 1) "盘点 ${stocktakes.size} 次" else "当天盘点",
                    value = last?.let { amount(currencySymbol + Money.short(it.point.netWorth)) } ?: if (date == today) "去盘点" else "未盘点",
                    note = last?.let { s -> s.change?.takeIf { it != 0L }?.let { amount(Money.format(it, signed = true)) } ?: Dates.time(s.point.snapshot.at) },
                    tint = cs.primary,
                    muted = last == null,
                    modifier = tile,
                    inline = inline,
                    expandable = stocktakes.size > 1,
                    active = open == DayFold.STOCKTAKES,
                    onClick = when {
                        stocktakes.size > 1 -> ({ toggle(DayFold.STOCKTAKES) })
                        last != null -> ({ onOpenStocktake(last.point.snapshot.id) })
                        date == today -> onStocktake
                        else -> null
                    },
                )
                DayTile(
                    icon = Icons.Outlined.TaskAlt,
                    label = "完成待办",
                    value = "${completed.size} 项",
                    note = completed.firstOrNull()?.title,
                    tint = cs.tertiary,
                    muted = completed.isEmpty(),
                    expandable = completed.isNotEmpty(),
                    active = open == DayFold.DONE,
                    modifier = tile,
                    inline = inline,
                    onClick = if (completed.isNotEmpty()) ({ toggle(DayFold.DONE) }) else null,
                )
            }
            val showEmptyCountdownChip = date == today && countdownStates.isEmpty()
            if (fromDay.isNotEmpty() || onThisDay.isNotEmpty() || showEmptyCountdownChip) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (showEmptyCountdownChip) {
                        val chipShape = RoundedCornerShape(50)
                        val addCountdownSource = remember { MutableInteractionSource() }
                        Box(
                            Modifier
                                .heightIn(min = 48.dp)
                                .clip(chipShape)
                                .clickable(
                                    interactionSource = addCountdownSource,
                                    indication = LocalIndication.current,
                                    role = Role.Button,
                                ) { editingCountdown = true to null },
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                Modifier
                                    .pressScale(addCountdownSource, 0.95f)
                                    .clip(chipShape)
                                    .background(cs.secondary.copy(alpha = if (dark) 0.14f else 0.08f))
                                    .border(0.6.dp, cs.secondary.copy(alpha = if (dark) 0.30f else 0.20f), chipShape)
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.Event, null, tint = cs.secondary, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("添加倒数日", style = MaterialTheme.typography.labelSmall, color = cs.secondary, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                    if (fromDay.isNotEmpty()) FoldChip(Icons.Outlined.AutoStories, "提炼的笔记 ${fromDay.size}", open == DayFold.NOTES) { toggle(DayFold.NOTES) }
                    if (onThisDay.isNotEmpty()) FoldChip(Icons.Outlined.History, "那年今日 ${onThisDay.size}", open == DayFold.YEARS) { toggle(DayFold.YEARS) }
                }
            }
            when (open) {
                DayFold.STOCKTAKES -> FoldList {
                    stocktakes.asReversed().forEachIndexed { idx, record ->
                        if (idx > 0) FoldRule()
                        val point = record.point
                        Row(
                            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraSmall)
                                .clickable { onOpenStocktake(point.snapshot.id) }.padding(horizontal = 4.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(Dates.time(point.snapshot.at) + " 盘点", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text(amount(Money.format(point.netWorth)), style = MaterialTheme.typography.bodySmall.merge(com.assetboard.ui.theme.NumberStyle), fontWeight = FontWeight.Medium)
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = cs.outline, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                DayFold.DONE -> FoldList {
                    completed.forEachIndexed { idx, t ->
                        if (idx > 0) FoldRule()
                        Row(Modifier.padding(horizontal = 2.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(16.dp).clip(CircleShape).background(cs.tertiary.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Check, null, tint = cs.tertiary, modifier = Modifier.size(11.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(t.title, style = MaterialTheme.typography.bodySmall, color = cs.onSurface)
                        }
                    }
                }
                DayFold.NOTES -> FoldList {
                    fromDay.forEachIndexed { idx, n ->
                        if (idx > 0) FoldRule()
                        Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraSmall).clickable { onOpenNote(n.id) }.padding(horizontal = 4.dp, vertical = 5.dp)) {
                            Text(n.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            NoteText.preview(n.body).takeIf { it.isNotEmpty() }?.let {
                                Text(it, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                DayFold.YEARS -> FoldList {
                    onThisDay.forEachIndexed { idx, e ->
                        if (idx > 0) FoldRule()
                        val cleanFirstLine = remember(e.body) {
                            NoteMarkdown.title(e.body).ifEmpty {
                                NoteMarkdown.plainText(e.body).lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
                            }.trim()
                        }
                        val yearMood = Mood.of(e.mood)?.let { "${it.emoji} ${it.label}" }
                        val yearWeather = listOfNotNull(
                            e.weatherCode?.let(WeatherService::describe),
                            if (e.tempMin != null && e.tempMax != null) "${e.tempMin.toInt()}~${e.tempMax.toInt()}°C" else null,
                            e.city,
                        ).joinToString(" ").takeIf { it.isNotEmpty() }
                        val yearMeta = listOfNotNull(yearMood, yearWeather).joinToString(" · ")
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.extraSmall)
                                .clickable { vm.open(LocalDate.parse(e.date)) }
                                .padding(horizontal = 4.dp, vertical = 5.dp),
                        ) {
                            Text(
                                e.date.take(4),
                                style = MaterialTheme.typography.labelMedium.merge(com.assetboard.ui.theme.NumberStyle),
                                color = cs.primary,
                                modifier = Modifier.width(44.dp),
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                if (cleanFirstLine.isNotEmpty()) {
                                    Text(cleanFirstLine, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                if (yearMeta.isNotEmpty()) {
                                    Text(yearMeta, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
                null -> Unit
            }
        }
    }
}

/** Single-line summary ribbon when the user folds the day card out of the way for writing. */
@Composable
private fun CollapsedDayStrip(
    mood: Mood?,
    canMood: Boolean,
    habits: HabitDay?,
    featuredCountdown: CountdownState?,
    stocktakes: List<DayStocktake>,
    completedCount: Int,
    notesCount: Int,
    yearsCount: Int,
    onExpand: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val last = stocktakes.lastOrNull()
    val netWorth = last?.let { amount(LocalCurrency.current.symbol + Money.short(it.point.netWorth)) }
    val summary = buildAnnotatedString {
        var any = false
        fun sep() {
            if (any) withStyle(SpanStyle(color = cs.outline)) { append(" · ") }
            any = true
        }
        if (mood != null) {
            sep()
            withStyle(SpanStyle(color = cs.onSurface, fontWeight = FontWeight.SemiBold)) { append("${mood.emoji} ${mood.label}") }
        } else if (canMood) {
            sep()
            withStyle(SpanStyle(color = cs.onSurfaceVariant)) { append("记录心情") }
        }
        habits?.let { h ->
            sep()
            withStyle(SpanStyle(color = cs.primary, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")) {
                append(if (h.due == 0) "休息日" else "指标 ${h.done} / ${h.due}")
            }
        }
        featuredCountdown?.let { c ->
            sep()
            val shortTitle = c.countdown.title.take(6)
            val label = when {
                c.isToday -> "$shortTitle 就是今天"
                c.passed -> "$shortTitle 已${-c.days}天"
                else -> "$shortTitle ${c.days}天"
            }
            withStyle(
                SpanStyle(
                    color = if (c.isToday) cs.secondary else cs.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
            ) { append(label) }
        }
        netWorth?.let { w ->
            sep()
            withStyle(SpanStyle(color = cs.onSurface, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")) { append(w) }
        }
        if (completedCount > 0) {
            sep()
            withStyle(SpanStyle(color = cs.tertiary, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")) { append("$completedCount 项") }
        }
        if (notesCount > 0) {
            sep()
            withStyle(SpanStyle(color = cs.onSurfaceVariant)) { append("笔记 $notesCount") }
        }
        if (yearsCount > 0) {
            sep()
            withStyle(SpanStyle(color = cs.onSurfaceVariant)) { append("往年 $yearsCount") }
        }
        if (!any) withStyle(SpanStyle(color = cs.onSurfaceVariant)) { append("当日概览") }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .pressScale(source, 0.99f)
            .clickable(
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Button,
                onClickLabel = "展开今日概览",
                onClick = onExpand,
            )
            .heightIn(min = 48.dp)
            .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(summary, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Box(
            Modifier.size(24.dp).clip(CircleShape).background(cs.surfaceContainerHigh.copy(alpha = 0.65f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.ExpandMore, "展开今日概览", tint = cs.onSurfaceVariant, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun CardFoldButton(collapsed: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val desc = if (collapsed) "展开今日概览" else "收起今日概览"
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(24.dp)
                .pressScale(source, 0.92f)
                .clip(CircleShape)
                .background(cs.surfaceContainerHigh.copy(alpha = 0.65f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (collapsed) Icons.Default.ExpandMore else Icons.Default.KeyboardArrowUp,
                null,
                tint = cs.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/** Switch to compact inline rows only when two equal bento tiles would squeeze labels on very narrow large-font screens. */
@Composable
private fun DayFigures(content: @Composable (Modifier, Boolean) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth / LocalDensity.current.fontScale < 195.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) { content(Modifier.fillMaxWidth(), true) }
        } else {
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                content(Modifier.weight(1f).fillMaxHeight(), false)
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
    expandable: Boolean = false,
    active: Boolean = false,
    onClick: (() -> Unit)?,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val interactive = onClick != null
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(12.dp)
    val bg by animateColorAsState(
        when {
            active -> tint.copy(alpha = if (dark) 0.22f else 0.13f)
            interactive -> tint.copy(alpha = if (dark) 0.11f else 0.06f)
            else -> cs.onSurface.copy(alpha = if (dark) 0.05f else 0.028f)
        },
        tween(Motion.SHORT),
        label = "tileBg",
    )
    val border by animateColorAsState(
        when {
            active -> tint.copy(alpha = 0.42f)
            interactive -> tint.copy(alpha = if (dark) 0.24f else 0.14f)
            else -> cs.outlineVariant.copy(alpha = 0.36f)
        },
        tween(Motion.SHORT),
        label = "tileBorder",
    )
    val chevronTurn by animateFloatAsState(if (active) 180f else 0f, tween(Motion.SHORT), label = "tileChevron")
    val surface = modifier
        .then(if (interactive) Modifier.pressScale(source, 0.97f) else Modifier)
        .clip(shape)
        .background(bg)
        .border(0.6.dp, border, shape)
        .then(
            if (interactive) {
                Modifier.clickable(interactionSource = source, indication = LocalIndication.current, role = Role.Button, onClick = onClick)
            } else {
                Modifier
            },
        )
    val valueStyle = (if (value.length >= 9) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleSmall)
        .merge(com.assetboard.ui.theme.NumberStyle)
    val valueColor = when {
        interactive && muted -> tint
        muted -> cs.onSurfaceVariant
        else -> cs.onSurface
    }
    if (inline) {
        Row(
            surface.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(icon, null, tint = tint, modifier = Modifier.size(13.dp))
                    Text(label, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                note?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(value, style = valueStyle, fontWeight = FontWeight.SemiBold, color = valueColor, maxLines = 1, softWrap = false)
                if (interactive) {
                    Icon(
                        if (expandable) Icons.Default.ExpandMore else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        null,
                        tint = tint.copy(alpha = 0.72f),
                        modifier = Modifier.size(14.dp).rotate(if (expandable) chevronTurn else 0f),
                    )
                }
            }
        }
    } else {
        Column(
            surface.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(13.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (interactive) {
                    Icon(
                        if (expandable) Icons.Default.ExpandMore else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        null,
                        tint = tint.copy(alpha = 0.68f),
                        modifier = Modifier.size(13.dp).rotate(if (expandable) chevronTurn else 0f),
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(value, style = valueStyle, fontWeight = FontWeight.SemiBold, color = valueColor, maxLines = 1, softWrap = false)
                note?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** Unfolds one of the day card's lists; picked, it fills. */
@Composable
private fun FoldChip(icon: ImageVector, text: String, open: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val turn by animateFloatAsState(if (open) 180f else 0f, tween(Motion.SHORT), label = "foldChip")
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .clickable(interactionSource = source, indication = LocalIndication.current, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .pressScale(source, 0.96f)
                .clip(shape)
                .background(cs.primary.copy(alpha = if (open) 0.16f else 0.07f))
                .border(0.6.dp, cs.primary.copy(alpha = if (open) 0.35f else 0.16f), shape)
                .padding(start = 9.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = cs.primary, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
            Text(text, style = MaterialTheme.typography.labelSmall.merge(NumberStyle), color = cs.primary, fontWeight = FontWeight.Medium)
            Icon(Icons.Default.ExpandMore, null, tint = cs.primary, modifier = Modifier.size(15.dp).rotate(turn))
        }
    }
}

@Composable
private fun FoldList(content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cs.onSurface.copy(alpha = if (dark) 0.055f else 0.03f))
            .border(0.5.dp, cs.outlineVariant.copy(alpha = 0.4f), shape)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) { content() }
}

@Composable
private fun FoldRule() {
    Box(Modifier.fillMaxWidth().padding(horizontal = 4.dp).height(0.5.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)))
}

/**
 * Countdowns surfaced directly inside the diary mood card: a compact single-row strip showing the
 * featured (pinned or nearest) countdown, expanding inline to display every countdown with its
 * progress bar, one-tap pin toggle for the home widget, edit sheet, and quick add.
 */
@Composable
private fun DiaryCountdowns(
    date: LocalDate,
    isTodayView: Boolean,
    states: List<CountdownState>,
    onEdit: (String) -> Unit,
    onAdd: () -> Unit,
    onTogglePin: (String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    var expanded by rememberSaveable(date) { mutableStateOf(false) }
    val turn by animateFloatAsState(if (expanded) 180f else 0f, tween(Motion.SHORT), label = "countdownTurn")
    val featured = states.first()
    val hasTodayHit = states.any { it.isToday }
    val accent = if (hasTodayHit) cs.secondary else cs.primary
    val shape = RoundedCornerShape(12.dp)
    val stripBg = when {
        hasTodayHit -> cs.secondary.copy(alpha = if (dark) 0.14f else 0.085f)
        else -> cs.onSurface.copy(alpha = if (dark) 0.055f else 0.032f)
    }
    val stripBorder = when {
        hasTodayHit -> cs.secondary.copy(alpha = if (dark) 0.36f else 0.28f)
        else -> cs.outlineVariant.copy(alpha = 0.42f)
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(stripBg)
            .border(0.55.dp, stripBorder, shape),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .testTag("diary-countdown-strip")
                .clickable(role = Role.Button, onClickLabel = if (expanded) "收起倒数日" else "展开倒数日") { expanded = !expanded }
                .semantics { stateDescription = if (expanded) "已展开" else "已收起" }
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                Icons.Outlined.Event,
                null,
                tint = accent,
                modifier = Modifier.size(14.dp),
            )
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    featured.countdown.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (states.size > 1) {
                    Text(
                        "+${states.size - 1}",
                        style = MaterialTheme.typography.labelSmall.merge(com.assetboard.ui.theme.NumberStyle),
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(cs.onSurface.copy(alpha = if (dark) 0.10f else 0.06f))
                            .padding(horizontal = 5.5.dp, vertical = 1.dp),
                    )
                }
            }
            val badgeText = when {
                featured.isToday -> if (featured.nth != null) "第 ${featured.nth} 年 · 今天" else "就是今天"
                featured.passed -> "已过 ${-featured.days} 天"
                else -> "还有 ${featured.days} 天"
            }
            val badgeColor = when {
                featured.isToday -> cs.secondary
                featured.passed -> cs.onSurfaceVariant
                else -> cs.primary
            }
            Text(
                badgeText,
                style = MaterialTheme.typography.labelMedium.merge(com.assetboard.ui.theme.NumberStyle),
                fontWeight = FontWeight.SemiBold,
                color = badgeColor,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(badgeColor.copy(alpha = if (dark) 0.16f else 0.10f))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
            Icon(Icons.Default.ExpandMore, null, Modifier.size(16.dp).rotate(turn), tint = cs.onSurfaceVariant)
        }
        AnimatedVisibility(
            expanded,
            enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
            exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
        ) {
            Column(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(0.5.dp).background(cs.outlineVariant.copy(alpha = 0.45f)))
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    states.forEach { s ->
                        DiaryCountdownRow(
                            state = s,
                            referenceDate = date,
                            canPin = isTodayView,
                            onEdit = { onEdit(s.countdown.id) },
                            onTogglePin = { onTogglePin(s.countdown.id) },
                        )
                    }
                    if (isTodayView) {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "点图钉可置顶到桌面小组件",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant.copy(alpha = 0.78f),
                                modifier = Modifier.weight(1f),
                            )
                            val pillShape = RoundedCornerShape(50)
                            val addSource = remember { MutableInteractionSource() }
                            Box(
                                Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(pillShape)
                                    .clickable(
                                        interactionSource = addSource,
                                        indication = LocalIndication.current,
                                        role = Role.Button,
                                        onClick = onAdd,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(
                                    Modifier
                                        .pressScale(addSource, 0.95f)
                                        .clip(pillShape)
                                        .background(cs.primary.copy(alpha = 0.11f))
                                        .border(0.6.dp, cs.primary.copy(alpha = 0.22f), pillShape)
                                        .padding(start = 8.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(Icons.Outlined.Add, null, tint = cs.primary, modifier = Modifier.size(14.dp))
                                    Text("添加倒数日", style = MaterialTheme.typography.labelMedium, color = cs.primary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiaryCountdownRow(
    state: CountdownState,
    referenceDate: LocalDate,
    canPin: Boolean,
    onEdit: () -> Unit,
    onTogglePin: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val pinned = state.countdown.pinned
    val highlight = state.isToday || pinned
    val accent = when {
        state.isToday -> cs.secondary
        pinned -> cs.primary
        state.passed -> cs.onSurfaceVariant
        else -> cs.primary
    }
    val progress = remember(state, referenceDate) { Countdowns.progress(state, referenceDate) }
    val rowShape = RoundedCornerShape(10.dp)
    val rowBg = when {
        state.isToday -> cs.secondary.copy(alpha = if (dark) 0.16f else 0.09f)
        pinned -> cs.primary.copy(alpha = if (dark) 0.13f else 0.065f)
        dark -> cs.surfaceContainerHigh.copy(alpha = 0.44f)
        else -> cs.surfaceContainerLowest.copy(alpha = 0.90f)
    }
    val rowBorder = when {
        state.isToday -> cs.secondary.copy(alpha = if (dark) 0.38f else 0.28f)
        pinned -> cs.primary.copy(alpha = if (dark) 0.34f else 0.24f)
        else -> cs.outlineVariant.copy(alpha = if (dark) 0.36f else 0.42f)
    }

    Row(
        Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(rowBg)
            .border(0.55.dp, rowBorder, rowShape)
            .padding(start = 2.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (canPin) {
            val pinSource = remember(state.countdown.id) { MutableInteractionSource() }
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = pinSource,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = onTogglePin,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(32.dp)
                        .pressScale(pinSource, 0.90f)
                        .clip(CircleShape)
                        .background(if (pinned) accent.copy(alpha = if (dark) 0.20f else 0.12f) else Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                        contentDescription = (if (pinned) "取消置顶：" else "置顶倒数日：") + state.countdown.title,
                        tint = if (pinned) accent else cs.outline.copy(alpha = 0.62f),
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
        val editSource = remember(state.countdown.id) { MutableInteractionSource() }
        Column(
            Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .pressScale(editSource, 0.985f)
                .clip(RoundedCornerShape(8.dp))
                .clickable(
                    interactionSource = editSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onEdit,
                )
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            state.countdown.title,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Medium,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (state.countdown.yearly) {
                            Icon(
                                Icons.Outlined.EventRepeat,
                                contentDescription = "每年重复",
                                tint = cs.onSurfaceVariant.copy(alpha = 0.72f),
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                    Text(
                        Countdowns.subtitle(state, referenceDate),
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                when {
                    state.isToday -> Text(
                        "就是今天",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = cs.secondary,
                        maxLines = 1,
                        softWrap = false,
                    )
                    state.passed -> Text(
                        "已 ${-state.days} 天",
                        style = MaterialTheme.typography.labelMedium.merge(com.assetboard.ui.theme.NumberStyle),
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                    else -> Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            "${state.days}",
                            style = MaterialTheme.typography.titleMedium.merge(com.assetboard.ui.theme.NumberStyle),
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Text(
                            " 天",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 2.dp),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
            // Subtle progress bar along the bottom of the row to visualize how close the date is.
            val trackShape = RoundedCornerShape(50)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .clip(trackShape)
                    .background(cs.onSurface.copy(alpha = if (dark) 0.10f else 0.07f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .clip(trackShape)
                        .background(accent.copy(alpha = if (state.passed) 0.45f else 0.85f)),
                )
            }
        }
    }
}

/** How long the 撤销 of an AI edit, or a note just extracted into, stays offered: long enough to read and reach. */
private const val NOTICE_MS = 4_000L

/** The day's summary, supporting today's check-in and up to 7 days of make-up / rest-day adjustments. */
@Composable
private fun DiaryHabits(
    date: LocalDate,
    isToday: Boolean,
    day: HabitDay,
    totalDays: Map<String, Int>,
    streaks: Map<String, Int>,
    onCheck: ((Habit) -> Unit)?,
    onToggleSkip: ((Habit) -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    var expanded by rememberSaveable { mutableStateOf(false) }
    var checking by rememberSaveable { mutableStateOf(false) }
    val turn by animateFloatAsState(if (expanded) 180f else 0f, tween(Motion.SHORT), label = "habitsTurn")
    if (checking && onCheck != null) {
        HabitCheckInSheet(
            date = date,
            day = day,
            onToggle = onCheck,
            onDismiss = { checking = false },
            isToday = isToday,
            streaks = streaks,
            onToggleSkip = onToggleSkip,
        )
    }
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cs.onSurface.copy(alpha = if (dark) 0.055f else 0.032f))
            .border(0.5.dp, cs.outlineVariant.copy(alpha = 0.42f), shape),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = if (expanded) "收起指标明细" else "展开指标明细") { expanded = !expanded }
                .semantics { stateDescription = if (expanded) "已展开" else "已收起" }
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("每日指标", style = MaterialTheme.typography.labelLarge, color = cs.onSurface, maxLines = 1)
            Box(Modifier.weight(1f).clearAndSetSemantics { }, contentAlignment = Alignment.CenterEnd) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val pillW = if (day.shown.size <= 5) 11.dp else 8.dp
                    day.shown.forEach { habit ->
                        val done = habit.key in day.checked
                        val rest = !done && habit.key in day.skipped
                        val fill = when {
                            done -> habit.tint
                            rest -> cs.outline.copy(alpha = 0.24f)
                            dark -> cs.onSurface.copy(alpha = 0.14f)
                            else -> cs.onSurface.copy(alpha = 0.11f)
                        }
                        Box(
                            Modifier
                                .width(pillW)
                                .height(5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(fill),
                        )
                    }
                }
            }
            Text(
                if (day.due == 0) "休息日" else "${day.done} / ${day.due}",
                style = MaterialTheme.typography.labelMedium.merge(com.assetboard.ui.theme.NumberStyle),
                fontWeight = FontWeight.SemiBold,
                color = cs.primary,
                maxLines = 1,
                softWrap = false,
            )
            Icon(Icons.Default.ExpandMore, null, Modifier.size(16.dp).rotate(turn), tint = cs.onSurfaceVariant)
        }
        AnimatedVisibility(
            expanded,
            enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
            exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
        ) {
            Column(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(0.5.dp).background(cs.outlineVariant.copy(alpha = 0.45f)))
                BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
                    val columns = if (maxWidth / LocalDensity.current.fontScale >= 256.dp) 2 else 1
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        day.shown.chunked(columns).forEach { items ->
                            Row(
                                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                items.forEach { habit ->
                                    val done = habit.key in day.checked
                                    val rest = !done && habit.key in day.skipped
                                    val daysCount = totalDays[habit.key] ?: 0
                                    val streakCount = streaks[habit.key] ?: 0
                                    HabitGridCell(
                                        habit = habit,
                                        done = done,
                                        rest = rest,
                                        daysCount = daysCount,
                                        streakCount = streakCount,
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                    )
                                }
                                if (items.size < columns) Spacer(Modifier.weight(1f))
                            }
                        }
                        val bestStreak = day.shown.maxOfOrNull { streaks[it.key] ?: 0 } ?: 0
                        if (onCheck != null || bestStreak > 0) {
                            Row(
                                Modifier.fillMaxWidth().padding(top = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (bestStreak > 0) {
                                    Text(
                                        "连续打卡最高 $bestStreak 天",
                                        style = MaterialTheme.typography.labelSmall.merge(com.assetboard.ui.theme.NumberStyle),
                                        color = cs.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                } else {
                                    Spacer(Modifier.weight(1f))
                                }
                                if (onCheck != null) {
                                    val pillShape = RoundedCornerShape(50)
                                    val checkSource = remember { MutableInteractionSource() }
                                    Box(
                                        Modifier
                                            .heightIn(min = 48.dp)
                                            .clip(pillShape)
                                            .clickable(
                                                interactionSource = checkSource,
                                                indication = LocalIndication.current,
                                                role = Role.Button,
                                            ) { checking = true },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Row(
                                            Modifier
                                                .pressScale(checkSource, 0.95f)
                                                .clip(pillShape)
                                                .background(cs.primary.copy(alpha = 0.11f))
                                                .border(0.6.dp, cs.primary.copy(alpha = 0.22f), pillShape)
                                                .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                if (isToday) "去打卡" else "补打卡",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = cs.primary,
                                            )
                                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = cs.primary, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HabitGridCell(
    habit: Habit,
    done: Boolean,
    rest: Boolean,
    daysCount: Int,
    streakCount: Int = 0,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val status = when { done -> "已完成"; rest -> "休息"; else -> "未完成" }
    val cellShape = RoundedCornerShape(10.dp)
    val cellBg = when {
        done -> habit.tint.copy(alpha = if (dark) 0.14f else 0.075f)
        dark -> cs.surfaceContainerHigh.copy(alpha = 0.42f)
        else -> cs.surfaceContainerLowest.copy(alpha = 0.86f)
    }
    val cellBorder = when {
        done -> habit.tint.copy(alpha = if (dark) 0.34f else 0.24f)
        else -> cs.outlineVariant.copy(alpha = if (dark) 0.36f else 0.42f)
    }
    Row(
        modifier
            .heightIn(min = 36.dp)
            .clip(cellShape)
            .background(cellBg)
            .border(0.55.dp, cellBorder, cellShape)
            .semantics(mergeDescendants = true) {
                val streakNote = if (streakCount > 0) "，连续 $streakCount 天" else ""
                stateDescription = if (daysCount > 0) "$status，已打卡 $daysCount 天$streakNote" else status
            }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (rest) {
            Box(
                Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)).background(cs.surfaceContainerHighest.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center,
            ) {
                Text("休", style = MaterialTheme.typography.labelSmall, fontSize = 11.sp, lineHeight = 12.sp, color = cs.onSurfaceVariant)
            }
        } else {
            Icon(
                if (done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                null,
                Modifier.size(14.dp),
                tint = if (done) habit.tint else cs.outline.copy(alpha = 0.72f),
            )
        }
        Text(
            text = habit.label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (done) FontWeight.Medium else FontWeight.Normal,
            color = if (done) cs.onSurface else cs.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 12.5.sp),
            modifier = Modifier.weight(1f),
        )
        HabitDayProgressBadge(
            habitKey = habit.key,
            days = daysCount,
            accent = habit.tint,
        )
    }
}

/**
 * Four-petal blooming clover badge showing cumulative check-in days for a diary habit.
 * Distinct from the Assets tab's water-droplet meter: petals light up sequentially across milestones
 * (1 / 7 / 21 / 60 / 100+ days) and both the petals and capsule tint deepen smoothly as days grow.
 */
@Composable
private fun HabitDayProgressBadge(
    habitKey: String,
    days: Int,
    accent: Color,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val progress = remember(days) { HabitProgress.of(days) }
    val intensity = progress.intensity
    val deepTone = if (dark) {
        lerp(accent, Color(0xFFFFFFFF), 0.14f)
    } else {
        lerp(accent, Color(0xFF101815), 0.24f)
    }
    val softTone = if (dark) accent.copy(alpha = 0.42f) else accent.copy(alpha = 0.36f)
    val activePetalColor = lerp(softTone, deepTone, intensity)
    val pillBg = if (days == 0) {
        cs.onSurface.copy(alpha = if (dark) 0.06f else 0.04f)
    } else {
        accent.copy(alpha = if (dark) (0.12f + 0.22f * intensity) else (0.07f + 0.19f * intensity))
    }
    val pillBorder = if (days == 0) {
        cs.outlineVariant.copy(alpha = 0.42f)
    } else {
        accent.copy(alpha = if (dark) (0.26f + 0.36f * intensity) else (0.18f + 0.36f * intensity))
    }
    val labelColor = if (days == 0) {
        cs.onSurfaceVariant.copy(alpha = 0.72f)
    } else {
        lerp(cs.onSurfaceVariant, deepTone, 0.45f + 0.55f * intensity)
    }
    val unlitOutline = cs.outline.copy(alpha = if (dark) 0.36f else 0.30f)
    val goldCore = Color(0xFFF0B43A)
    val shape = RoundedCornerShape(50)

    Row(
        Modifier
            .widthIn(min = 44.dp)
            .testTag("habit-progress-$habitKey")
            .clip(shape)
            .background(pillBg)
            .border(0.55.dp, pillBorder, shape)
            .padding(horizontal = 5.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.5.dp, Alignment.CenterHorizontally),
    ) {
        Canvas(Modifier.size(11.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = size.minDimension * 0.44f
            // Four rounded botanical petals arranged around the center (top, right, bottom, left).
            val angles = floatArrayOf(0f, 90f, 180f, 270f)
            val petalStroke = Stroke(width = 0.85.dp.toPx())
            for (i in 0 until 4) {
                val lit = i < progress.petals
                rotate(degrees = angles[i], pivot = Offset(cx, cy)) {
                    val petal = Path().apply {
                        moveTo(cx, cy - r * 0.12f)
                        cubicTo(
                            cx - r * 0.42f, cy - r * 0.46f,
                            cx - r * 0.34f, cy - r * 1.02f,
                            cx, cy - r * 1.04f,
                        )
                        cubicTo(
                            cx + r * 0.34f, cy - r * 1.02f,
                            cx + r * 0.42f, cy - r * 0.46f,
                            cx, cy - r * 0.12f,
                        )
                        close()
                    }
                    if (lit) {
                        val stepShade = if (progress.petals <= 1) activePetalColor
                        else lerp(softTone, activePetalColor, 0.55f + 0.45f * (i.toFloat() / (progress.petals - 1)))
                        drawPath(petal, color = stepShade)
                    } else {
                        drawPath(petal, color = unlitOutline, style = petalStroke)
                    }
                }
            }
            // Center pistil dot: warm gold at 100+ day milestone, deepening accent otherwise.
            val coreColor = when {
                progress.milestone -> goldCore
                days > 0 -> deepTone.copy(alpha = 0.65f + 0.35f * intensity)
                else -> unlitOutline
            }
            drawCircle(coreColor, radius = if (progress.milestone) r * 0.24f else r * 0.16f, center = Offset(cx, cy))
        }
        Text(
            text = "${days}天",
            style = MaterialTheme.typography.labelSmall.merge(com.assetboard.ui.theme.NumberStyle),
            fontSize = 11.sp,
            fontWeight = if (progress.petals >= 3) FontWeight.SemiBold else FontWeight.Medium,
            color = labelColor,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * The day's mood as a sleek segmented capsule rail on the day card's first line; tapping the
 * chosen one again clears it. Only shown here and in the calendar.
 */
@Composable
private fun MoodLine(mood: Mood?, today: Boolean, onPick: (Mood?) -> Unit, onCollapse: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val haptic = LocalHapticFeedback.current
    val title: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(if (today) "今天心情" else "这天心情", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, maxLines = 1)
            AnimatedContent(
                mood,
                transitionSpec = { (fadeIn(tween(Motion.SHORT)) + scaleIn(tween(Motion.SHORT), initialScale = 0.9f)) togetherWith fadeOut(tween(120)) },
                label = "moodLabel",
            ) { m ->
                if (m != null) {
                    Text(
                        m.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.primary,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(cs.primary.copy(alpha = if (dark) 0.20f else 0.11f))
                            .padding(horizontal = 6.dp, vertical = 1.5.dp),
                    )
                }
            }
        }
    }
    val rail: @Composable (Modifier) -> Unit = { railModifier ->
        val railShape = RoundedCornerShape(50)
        Box(railModifier, contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .matchParentSize()
                    .padding(vertical = 7.5.dp)
                    .clip(railShape)
                    .background(cs.surfaceContainerHighest.copy(alpha = if (dark) 0.48f else 0.56f))
                    .border(0.5.dp, cs.outlineVariant.copy(alpha = 0.55f), railShape),
            )
            Row(
                Modifier.padding(horizontal = 3.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Mood.entries.forEach { m ->
                    val chosen = m == mood
                    val moodSource = remember(m) { MutableInteractionSource() }
                    val scale by animateFloatAsState(
                        when { chosen -> 1.10f; mood != null -> 0.92f; else -> 1f },
                        Motion.soft(),
                        label = "moodScale",
                    )
                    val fade by animateFloatAsState(if (mood == null || chosen) 1f else 0.42f, tween(Motion.SHORT), label = "moodFade")
                    val pillFill by animateColorAsState(
                        if (chosen) (if (dark) cs.primaryContainer else cs.surfaceContainerLowest) else Color.Transparent,
                        tween(Motion.SHORT),
                        label = "moodPill",
                    )
                    val pillBorder by animateColorAsState(
                        if (chosen) cs.primary.copy(alpha = if (dark) 0.48f else 0.34f) else Color.Transparent,
                        tween(Motion.SHORT),
                        label = "moodBorder",
                    )
                    Box(
                        Modifier
                            .heightIn(min = 48.dp)
                            .widthIn(min = 31.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = moodSource,
                                indication = LocalIndication.current,
                                role = Role.Button,
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                onPick(if (chosen) null else m)
                            }
                            .semantics {
                                contentDescription = "心情：" + m.label
                                selected = chosen
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(29.dp)
                                .pressScale(moodSource, 0.90f)
                                .clip(CircleShape)
                                .background(pillFill)
                                .border(0.8.dp, pillBorder, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(m.emoji, fontSize = 16.sp, modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale; alpha = fade })
                        }
                    }
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 2.dp)) {
        if (maxWidth / LocalDensity.current.fontScale < 262.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { title() }
                    CardFoldButton(collapsed = false, onClick = onCollapse)
                }
                rail(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(Modifier.weight(1f)) { title() }
                rail(Modifier)
                CardFoldButton(collapsed = false, onClick = onCollapse)
            }
        }
    }
}

private object EXTRACT_ITEM

/** A gradient capsule over the keyboard while text is selected: one tap takes it into a note. */
@Composable
private fun ExtractSelectionButton(chars: Int, onClick: () -> Unit) {
    val extra = AppTheme.extra
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    Row(
        Modifier
            .padding(bottom = 6.dp)
            .pressScale(source, 0.96f)
            .shadow(14.dp, shape, ambientColor = extra.heroStart, spotColor = extra.heroStart)
            .clip(shape)
            .background(Brush.linearGradient(listOf(extra.heroEnd, extra.heroStart)))
            .clickable(interactionSource = source, indication = LocalIndication.current, role = Role.Button, onClick = onClick)
            .height(48.dp)
            .padding(start = 8.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(extra.onHero), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Lightbulb, null, tint = extra.heroStart, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text("提炼选中的 $chars 字", color = extra.onHero, style = MaterialTheme.typography.titleSmall.merge(NumberStyle))
    }
}

@Composable
private fun Editor(
    session: DiarySession,
    today: Boolean,
    state: NoteEditorState,
    scrollState: ScrollState,
    bottomInset: Dp,
    onFocus: (Boolean) -> Unit,
    /** The selected text, from 提炼到笔记 in the selection menu. */
    onExtract: (String) -> Unit = {},
    /** The text selected now, or null when nothing (or only spaces) is. */
    onSelection: (String?) -> Unit = {},
    /** Lets the page start the writing (a pull) as a tap on the text does. */
    focus: FocusRequester? = null,
) {
    val cs = MaterialTheme.colorScheme
    val status by session.status.collectAsStateWithLifecycle()
    val savedAt by session.savedAt.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val density = LocalDensity.current
    var editorTop by remember { mutableIntStateOf(0) }
    var textTop by remember { mutableIntStateOf(0) }
    val value = state.value
    // External text (a tidy, a restore) lands at the end; our own keystrokes are already equal
    // and this is a no-op. An external change drops the undo history with it.
    LaunchedEffect(session) {
        session.text.collect { t ->
            if (session.status.value != DiarySession.Status.UNSAVED) state.sync(t)
        }
    }
    val selection = value.selection
    val picked = if (selection.collapsed) null else value.text.substring(selection.min, selection.max).trim().takeIf { it.isNotEmpty() }
    LaunchedEffect(picked) { onSelection(picked) }
    DisposableEffect(session) { onDispose { onSelection(null) } }

    // Automatically scroll active cursor or selection end into view above the floating format & extract bars.
    LaunchedEffect(state.focused, selection.start, selection.end, state.layout, scrollState.viewportSize, bottomInset) {
        if (!state.focused) return@LaunchedEffect
        val layout = state.layout ?: return@LaunchedEffect
        val textLen = value.text.length
        if (layout.layoutInput.text.length != textLen || scrollState.viewportSize <= 0) return@LaunchedEffect
        val safeOffset = selection.end.coerceIn(0, textLen)
        val cursorRect = runCatching { layout.getCursorRect(safeOffset) }.getOrNull()
        val lineIndex = layout.getLineForOffset(safeOffset)
        val baseY = editorTop + textTop + with(density) { 8.dp.toPx() }
        val lineTop = baseY + (cursorRect?.top ?: layout.getLineTop(lineIndex))
        val lineBottom = baseY + (cursorRect?.bottom ?: layout.getLineBottom(lineIndex))
        val clearanceBottom = with(density) { (bottomInset + 20.dp).toPx() }
        val clearanceTop = with(density) { 16.dp.toPx() }
        val visibleBottom = scrollState.value + scrollState.viewportSize - clearanceBottom
        val visibleTop = scrollState.value + clearanceTop
        val target = when {
            lineBottom > visibleBottom -> (lineBottom - scrollState.viewportSize + clearanceBottom).roundToInt()
            lineTop < visibleTop -> (lineTop - clearanceTop).roundToInt()
            else -> null
        }
        if (target != null) {
            scrollState.animateScrollTo(target.coerceIn(0, scrollState.maxValue))
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .onGloballyPositioned { editorTop = it.positionInParent().y.roundToInt() },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (status == DiarySession.Status.UNSAVED) {
            val warnShape = MaterialTheme.shapes.large
            Box(
                Modifier
                    .fillMaxWidth()
                    .glass(warnShape, glass, cs.error.copy(alpha = 0.12f))
                    .border(0.75.dp, cs.error.copy(alpha = 0.30f), warnShape)
                    .clip(warnShape),
            ) {
                Row(Modifier.padding(start = 18.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("无法保存，请先复制内容", color = cs.error, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("日记", state.value.text))
                    }) { Text("复制全部", color = cs.error, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
        // Writing straight on the page, as in a paper journal: no box around it. While typing, a
        // slim bar of the accent grows down the margin to say where the keyboard goes.
        val mark by animateFloatAsState(if (state.focused) 1f else 0f, tween(Motion.MEDIUM, easing = Motion.Emphasized), label = "editor")
        val accent = cs.primary
        Box(
            Modifier
                .fillMaxWidth()
                .onGloballyPositioned { textTop = it.positionInParent().y.roundToInt() }
                .drawBehind {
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
                        Text("$count 字", style = MaterialTheme.typography.labelMedium.merge(NumberStyle), color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
                        if (status == DiarySession.Status.READY) LocalSaveStatus(session.dirty, savedAt, state.value.text.isNotEmpty())
                    }
                },
            )
        }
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
    val dark = cs.background.luminance() < 0.5f
    val holidays by vm.holidays.collectAsStateWithLifecycle()
    val weather by vm.weather.collectAsStateWithLifecycle()
    val weatherOn by LocalContainer.current.settings.weatherEnabled.collectAsStateWithLifecycle()
    val networkOn by LocalContainer.current.settings.networkEnabled.collectAsStateWithLifecycle()
    val info = remember(date) { ChineseCalendar.info(date) }
    val mark = holidays.mark(date)
    var cityPicker by remember { mutableStateOf(false) }

    val weatherEligible = networkOn && weatherOn && entry != null && entry.body.isNotBlank()
    val showWeather = !compact && weatherEligible
    val calendarTagsExist = info.solarTerm != null || info.festivals.isNotEmpty() || mark != null
    val hasCalendarTags = !compact && calendarTagsExist
    val dayNumberScale by animateFloatAsState(if (compact) 0.82f else 1f, Motion.soft(), label = "dayNumScale")

    // The date rolls with the step: a later day comes up from below, an earlier one from above.
    val roll: AnimatedContentTransitionScope<LocalDate>.() -> ContentTransform = {
        val later = targetState > initialState
        (slideInVertically(tween(280, easing = FastOutSlowInEasing)) { if (later) it / 2 else -it / 2 } + fadeIn(tween(220, delayMillis = 40))) togetherWith
            (slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { if (later) -it / 2 else it / 2 } + fadeOut(tween(140))) using
            SizeTransform(clip = false)
    }

    val dateBlock: @Composable (Modifier) -> Unit = { mod ->
        val jumpSource = remember { MutableInteractionSource() }
        Row(
            mod
                .pressScale(jumpSource, 0.98f)
                .clip(MaterialTheme.shapes.medium)
                .clickable(
                    interactionSource = jumpSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClickLabel = "选择日期",
                    onClick = onJump,
                )
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedContent(date, transitionSpec = roll, label = "day") { d ->
                Text(
                    d.dayOfMonth.toString(),
                    style = MaterialTheme.typography.displaySmall.merge(NumberStyle),
                    fontSize = (36f * dayNumberScale).sp,
                    lineHeight = (40f * dayNumberScale).sp,
                    fontWeight = FontWeight.Bold,
                    color = cs.primary,
                )
            }
            Spacer(Modifier.width(10.dp))
            AnimatedContent(date, transitionSpec = roll, label = "dayInfo") { d ->
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        "${d.monthValue}月 · ${Recurrence.weekName(d.dayOfWeek)}",
                        style = MaterialTheme.typography.titleMedium.merge(NumberStyle),
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        "${d.year} · 农历${ChineseCalendar.info(d).lunar}",
                        style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }

    val switcherPill: @Composable () -> Unit = {
        Box(contentAlignment = Alignment.Center) {
            // Visual 34dp capsule shell centered behind 48dp touch targets.
            Box(
                Modifier
                    .matchParentSize()
                    .padding(vertical = 7.dp)
                    .clip(CircleShape)
                    .background(cs.surfaceContainerHigh.copy(alpha = if (dark) 0.78f else 0.92f))
                    .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), CircleShape),
            )
            Row(
                Modifier.padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DayNavButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "前一天", onClick = onPrev)
                DayNavButton(Icons.Outlined.CalendarMonth, "日历", tint = cs.primary, iconSize = 18.dp, onClick = onCalendar)
                if (onToday != null) {
                    val todaySource = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .height(48.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = todaySource,
                                indication = LocalIndication.current,
                                role = Role.Button,
                                onClick = onToday,
                            )
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "今天",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.pressScale(todaySource, 0.93f),
                        )
                    }
                }
                DayNavButton(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    "后一天",
                    enabled = onNext != null,
                    onClick = { onNext?.invoke() },
                )
            }
        }
    }

    val weatherOrWrite: @Composable () -> Unit = {
        if (weatherEligible) {
            when {
                weather == WeatherUi.Loading -> Chip(Icons.Outlined.Cloud, "正在获取天气…", cs.onSurfaceVariant)
                entry?.weatherCode != null -> Chip(
                    weatherIcon(entry.weatherCode),
                    listOfNotNull(
                        WeatherService.describe(entry.weatherCode),
                        if (entry.tempMin != null && entry.tempMax != null) "${entry.tempMin.toInt()}~${entry.tempMax.toInt()}°C" else null,
                        entry.city,
                    ).joinToString(" · "),
                    cs.tertiary,
                ) { cityPicker = true }
                weather == WeatherUi.NeedCity -> Chip(Icons.Outlined.LocationOn, "定位不可用 · 选城市", cs.primary) { cityPicker = true }
                else -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Chip(Icons.Outlined.Refresh, "天气未获取 · 重试", cs.primary) { vm.retryWeather() }
                    Chip(Icons.Outlined.LocationOn, "选城市", cs.primary) { cityPicker = true }
                }
            }
        } else {
            onWrite?.let { Chip(Icons.Outlined.EditNote, if (entry?.body.isNullOrBlank()) "写日记" else "继续写", cs.primary, it) }
        }
    }

    val calendarTags: @Composable () -> Unit = {
        info.solarTerm?.let { Tag(it, cs.tertiary) }
        info.festivals.forEach { Tag(it, cs.secondary) }
        mark?.let { Tag(if (it.isOffDay) "${it.name} · 休" else "${it.name} · 班", if (it.isOffDay) AppTheme.extra.gain else cs.onSurfaceVariant) }
    }

    BoxWithConstraints(Modifier.fillMaxWidth().animateContentSize(Motion.soft()).padding(horizontal = 4.dp)) {
        val unified = maxWidth / LocalDensity.current.fontScale >= (if (onToday != null) 340.dp else 275.dp)
        Column(Modifier.fillMaxWidth()) {
            if (unified) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    dateBlock(Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        switcherPill()
                        AnimatedVisibility(
                            visible = !compact && (showWeather || onWrite != null),
                            enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                            exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                        ) {
                            weatherOrWrite()
                        }
                    }
                }
                AnimatedVisibility(
                    visible = hasCalendarTags,
                    enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                    exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        calendarTags()
                    }
                }
            } else {
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    dateBlock(Modifier)
                    switcherPill()
                }
                AnimatedVisibility(
                    visible = !compact && (showWeather || onWrite != null || hasCalendarTags),
                    enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                    exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        weatherOrWrite()
                        if (calendarTagsExist) calendarTags()
                    }
                }
            }
        }
    }
    if (cityPicker) CityDialog(vm, onDismiss = { cityPicker = false }) { cityPicker = false; vm.retryWeather(it) }
}

@Composable
private fun DayNavButton(
    icon: ImageVector,
    description: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    iconSize: Dp = 20.dp,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(width = 36.dp, height = 48.dp)
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = if (enabled) tint else cs.onSurface.copy(alpha = 0.32f),
            modifier = Modifier
                .size(iconSize)
                .then(if (enabled) Modifier.pressScale(source, 0.90f) else Modifier),
        )
    }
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
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    val pillContent: @Composable () -> Unit = {
        Row(
            Modifier
                .then(if (onClick != null) Modifier.pressScale(source, 0.96f) else Modifier)
                .clip(shape)
                .background(color.copy(alpha = 0.10f))
                .border(0.6.dp, color.copy(alpha = 0.20f), shape)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = color, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(5.dp))
            Text(text, style = MaterialTheme.typography.labelMedium.merge(NumberStyle), color = color)
        }
    }
    if (onClick != null) {
        Box(
            Modifier
                .heightIn(min = 48.dp)
                .clip(shape)
                .clickable(
                    interactionSource = source,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            pillContent()
        }
    } else {
        pillContent()
    }
}

@Composable
private fun Tag(text: String, color: Color) {
    val shape = RoundedCornerShape(50)
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        modifier = Modifier
            .clip(shape)
            .background(color.copy(alpha = 0.10f))
            .border(0.55.dp, color.copy(alpha = 0.18f), shape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CityDialog(vm: DiaryViewModel, onDismiss: () -> Unit, onPick: (Place) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    var q by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>?>(null) }
    var searching by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current

    fun triggerSearch() {
        val clean = q.trim()
        if (clean.isEmpty() || searching) return
        keyboard?.hide()
        searching = true
        scope.launch {
            try {
                results = vm.searchCity(clean)
            } finally {
                searching = false
            }
        }
    }

    GlassSheet(onDismissRequest = onDismiss, accent = cs.primary) {
        val dismiss = rememberSheetDismiss(onDismiss)
        val runAfterHide = rememberSheetAction()
        DelayedFocusEffect(focus)
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 16.dp)
                .imePadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = "选城市",
                subtitle = "搜索城市以获取当地当日天气记录",
                icon = Icons.Outlined.LocationOn,
                accent = cs.primary,
                closeDescription = "关闭",
                onClose = dismiss,
            )

            SheetGroupCard(contentPadding = PaddingValues(12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = q,
                        onValueChange = { q = it },
                        singleLine = true,
                        placeholder = { Text("城市名，如 上海、杭州") },
                        leadingIcon = { Icon(Icons.Outlined.Search, null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = if (q.isNotEmpty()) {
                            {
                                IconButton(onClick = { q = "" }) {
                                    Icon(Icons.Default.Close, "清空", modifier = Modifier.size(18.dp))
                                }
                            }
                        } else null,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { triggerSearch() }),
                        shape = FieldShape,
                        colors = glassFieldColors(),
                        modifier = Modifier.weight(1f).focusRequester(focus),
                    )
                    val searchSource = remember { MutableInteractionSource() }
                    Button(
                        onClick = ::triggerSearch,
                        enabled = q.isNotBlank() && !searching,
                        interactionSource = searchSource,
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier.heightIn(min = 48.dp).pressScale(searchSource, 0.96f),
                    ) {
                        if (searching) {
                            CircularProgressIndicator(
                                Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = cs.onPrimary,
                            )
                        } else {
                            Text("搜索", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            results?.let { list ->
                if (list.isEmpty()) {
                    SheetGroupCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp)) {
                        Text(
                            "没有找到匹配城市，或当前网络不可用",
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                        )
                    }
                } else {
                    SheetGroupCard(contentPadding = PaddingValues(6.dp)) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = 300.dp)
                                .verticalScrollWithIndicator(rememberScrollState()),
                        ) {
                            list.forEachIndexed { idx, p ->
                                if (idx > 0) RowDivider(startIndent = 46.dp)
                                val parts = p.city.orEmpty().split(" · ", limit = 2)
                                val primaryName = parts.firstOrNull()?.takeIf { it.isNotBlank() } ?: "未知地点"
                                val regionSubtitle = parts.getOrNull(1)?.takeIf { it.isNotBlank() }
                                    ?: "${"%.2f".format(p.lat)}°, ${"%.2f".format(p.lon)}°"
                                val rowSource = remember { MutableInteractionSource() }
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .pressScale(rowSource, 0.985f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable(
                                            interactionSource = rowSource,
                                            indication = LocalIndication.current,
                                        ) { runAfterHide { onPick(p) } }
                                        .heightIn(min = 52.dp)
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(cs.primary.copy(alpha = if (dark) 0.18f else 0.10f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Outlined.LocationOn,
                                            contentDescription = null,
                                            tint = cs.primary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text(
                                            primaryName,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            color = cs.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            regionSubtitle,
                                            style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                                            color = cs.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = cs.onSurfaceVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
