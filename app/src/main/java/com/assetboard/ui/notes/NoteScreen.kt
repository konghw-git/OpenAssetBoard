package com.assetboard.ui.notes

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.AddTask
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Redo
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.assetboard.data.Note
import com.assetboard.data.NoteRepository
import com.assetboard.data.NoteSession
import com.assetboard.data.NoteTopic
import com.assetboard.data.SourceRef
import com.assetboard.domain.AiAction
import com.assetboard.domain.Dates
import com.assetboard.domain.notes.NoteMarkdown
import com.assetboard.domain.notes.NoteTags
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.AiConfigSheet
import com.assetboard.ui.components.ConfirmDialog
import com.assetboard.ui.components.DelayedFocusEffect
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.GlassSnackbarHost
import com.assetboard.ui.components.HeaderAction
import com.assetboard.ui.components.LocalBackdrop
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.SheetGroupCard
import com.assetboard.ui.components.SheetHeader
import com.assetboard.ui.components.backdropSource
import com.assetboard.ui.components.frosted
import com.assetboard.ui.components.glass
import com.assetboard.ui.components.glassControlSurface
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberBackdrop
import com.assetboard.ui.components.rememberSheetAction
import com.assetboard.ui.components.rememberSheetDismiss
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import java.time.LocalDate
import kotlinx.coroutines.launch

/**
 * One note, on its own page above the tabs. An existing note opens for reading and a tap brings
 * up the keyboard; a new one starts typing after the push transition settles.
 */
@Composable
fun NoteScreen(onBack: () -> Unit, onOpenDiary: (LocalDate) -> Unit) {
    val container = LocalContainer.current
    val vm: NoteViewModel = viewModel { NoteViewModel(container, createSavedStateHandle()) }
    val session by vm.session.collectAsStateWithLifecycle()
    val note by vm.note.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    val topics by vm.topics.collectAsStateWithLifecycle()
    val suggestedTags by vm.suggestedTags.collectAsStateWithLifecycle()
    val pendingTopic by vm.pendingTopic.collectAsStateWithLifecycle()
    val missing by vm.missing.collectAsStateWithLifecycle()
    val noteId by vm.noteId.collectAsStateWithLifecycle()
    val unsavedLeave by vm.unsavedLeave.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val status = session?.status?.collectAsStateWithLifecycle()?.value
    val savedAt = session?.savedAt?.collectAsStateWithLifecycle()?.value
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var askDelete by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(noteId == null) }
    var outline by rememberSaveable { mutableStateOf(false) }
    var findOpen by rememberSaveable { mutableStateOf(false) }
    var findQuery by rememberSaveable { mutableStateOf("") }
    var findIndex by rememberSaveable { mutableIntStateOf(0) }
    val editorState = remember(vm) { NoteEditorState(vm::onInput) }
    val aiBusy by vm.aiBusy.collectAsStateWithLifecycle()
    val aiPreview by vm.aiPreview.collectAsStateWithLifecycle()
    var pendingAiSetup by remember { mutableStateOf<AiAction?>(null) }
    // The AI passes act on the selection when there is one, the whole body otherwise; the result
    // lands as one undo step on the editor state.
    val runAi: (AiAction) -> Unit = { kind ->
        val v = editorState.value
        vm.aiEdit(kind, v.text, v.selection.start, v.selection.end) { editorState.apply(it) }
    }
    LaunchedEffect(vm) { vm.needAiSetup.collect { pendingAiSetup = it } }
    var toolbarHeight by remember { mutableStateOf(56.dp) }
    val toolbarDensity = LocalDensity.current
    val scroll = rememberScrollState()
    val bodyBackdrop = rememberBackdrop()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    ErrorDialog(error) { vm.error.value = null }
    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(editing) { if (editing) findOpen = false }

    // Save when going to the background or leaving.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, vm) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) vm.flush() }
        owner.lifecycle.addObserver(obs)
        onDispose {
            owner.lifecycle.removeObserver(obs)
            vm.flush()
        }
    }
    val startEditing: () -> Unit = {
        findOpen = false
        editing = true
    }
    val done: () -> Unit = {
        vm.flush()
        editing = false
        focusManager.clearFocus()
        keyboard?.hide()
    }
    val closeFind: () -> Unit = {
        findOpen = false
        findQuery = ""
        findIndex = 0
        focusManager.clearFocus()
        keyboard?.hide()
    }
    fun copyToClipboard(text: String, toast: String) {
        context.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("笔记", text))
        scope.launch { snackbar.showSnackbar(toast) }
    }
    fun sharePlainText() {
        val plain = NoteMarkdown.plainText(editorState.value.text)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            note?.title?.takeIf { it.isNotBlank() }?.let { putExtra(Intent.EXTRA_SUBJECT, it) }
            putExtra(Intent.EXTRA_TEXT, plain)
        }
        runCatching { context.startActivity(Intent.createChooser(send, "分享笔记")) }
    }
    val go: (NoteViewModel.Leave) -> Unit = { target ->
        when (target) {
            NoteViewModel.Leave.Back -> onBack()
            is NoteViewModel.Leave.Diary -> onOpenDiary(target.date)
        }
    }
    fun leave(target: NoteViewModel.Leave) = vm.leave(target, go)
    // Every way back waits for the save; while typing, back first puts the keyboard away.
    val typing = editing && status != NoteSession.Status.UNSAVED
    val searching = findOpen && !editing
    BackHandler(searching) { closeFind() }
    BackHandler(!typing && !searching) { leave(NoteViewModel.Leave.Back) }
    BackHandler(typing) { done() }

    val cs = MaterialTheme.colorScheme
    val exists = note != null && note?.deletedAt == null
    val topicId = if (exists) note?.topicId else pendingTopic
    val doc = editorState.document()
    val findMatches = remember(searching, editorState.value.text, findQuery) {
        if (searching && findQuery.isNotEmpty()) NoteMarkdown.findMatches(editorState.value.text, findQuery)
        else emptyList()
    }
    val activeFindIndex = if (findMatches.isEmpty()) 0 else findIndex.coerceIn(0, findMatches.lastIndex)
    val activeFindRange = findMatches.getOrNull(activeFindIndex)
    val highlightRange = activeFindRange?.let { TextRange(it.first, it.last + 1) }
    LaunchedEffect(searching, findQuery, activeFindIndex, activeFindRange) {
        if (searching && activeFindRange != null) {
            editorState.jumpTo?.invoke(activeFindRange.first)
        }
    }
    val tagQuery = remember(editing, doc, editorState.value.selection.start) {
        if (editing) NoteTags.activeQuery(doc.text, editorState.value.selection.start, parsedDoc = doc) else null
    }
    val tagSuggestions = remember(suggestedTags, tagQuery?.prefix) {
        tagQuery?.let { NoteTags.filterSuggestions(suggestedTags, it.prefix) }.orEmpty()
    }
    var renderedTagSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    if (tagSuggestions.isNotEmpty()) renderedTagSuggestions = tagSuggestions

    GlassScaffold(
        snackbarHost = { GlassSnackbarHost(snackbar, Modifier.imePadding().padding(bottom = if (editing) toolbarHeight + 16.dp else 0.dp), bodyBackdrop) },
        topBar = {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(start = 12.dp, end = 16.dp, top = 10.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeaderAction(Icons.AutoMirrored.Filled.ArrowBack, "返回", { leave(NoteViewModel.Leave.Back) })
                Spacer(Modifier.weight(1f))
                if (!missing) {
                    AnimatedContent(
                        editing,
                        transitionSpec = { (fadeIn(tween(Motion.SHORT)) + scaleIn(tween(Motion.SHORT), initialScale = 0.92f)) togetherWith fadeOut(tween(120)) },
                        label = "actions",
                    ) { on ->
                        if (on) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                UndoRedoCapsule(
                                    canUndo = editorState.canUndo,
                                    canRedo = editorState.canRedo,
                                    onUndo = editorState::undo,
                                    onRedo = editorState::redo,
                                )
                                DoneButton(done)
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                EditPillButton(startEditing)
                                if (exists) {
                                    val pinned = note?.pinned == true
                                    HeaderAction(
                                        if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                        if (pinned) "取消置顶" else "置顶",
                                        vm::togglePin,
                                        tint = if (pinned) cs.primary else cs.onSurface,
                                    )
                                    Box {
                                        HeaderAction(Icons.Outlined.MoreVert, "更多操作", { moreOpen = true })
                                        DropdownMenu(
                                            expanded = moreOpen,
                                            onDismissRequest = { moreOpen = false },
                                            shape = RoundedCornerShape(18.dp),
                                            containerColor = cs.surfaceContainer,
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("页内查找") },
                                                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                                                onClick = {
                                                    moreOpen = false
                                                    if (editing) done()
                                                    findOpen = true
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text("复制 Markdown") },
                                                leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                                                onClick = {
                                                    moreOpen = false
                                                    copyToClipboard(editorState.value.text, "已复制 Markdown")
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text("复制纯文本") },
                                                leadingIcon = { Icon(Icons.Outlined.Description, null) },
                                                onClick = {
                                                    moreOpen = false
                                                    copyToClipboard(NoteMarkdown.plainText(editorState.value.text), "已复制纯文本")
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text("分享笔记") },
                                                leadingIcon = { Icon(Icons.Outlined.Share, null) },
                                                onClick = {
                                                    moreOpen = false
                                                    sharePlainText()
                                                },
                                            )
                                            val pending = doc.tasks.filter { !it.checked }
                                            if (pending.isNotEmpty()) {
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            "将 ${pending.size} 条未完成待办转入待办清单",
                                                            style = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                                                        )
                                                    },
                                                    leadingIcon = { Icon(Icons.Outlined.AddTask, null) },
                                                    onClick = {
                                                        moreOpen = false
                                                        vm.exportTasksToTodos(
                                                            pending.map { NoteMarkdown.stripInline(it.content).trim() }.filter { it.isNotEmpty() },
                                                            note?.title.orEmpty(),
                                                        )
                                                    },
                                                )
                                            }
                                            if (status != NoteSession.Status.UNSAVED) {
                                                HorizontalDivider(
                                                    modifier = Modifier.padding(vertical = 4.dp),
                                                    thickness = 0.5.dp,
                                                    color = cs.outline.copy(alpha = 0.14f),
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("删除这篇", color = cs.error) },
                                                    leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = cs.error) },
                                                    onClick = {
                                                        moreOpen = false
                                                        askDelete = true
                                                    },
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
        },
    ) { padding ->
        if (missing) {
            Gone(Modifier.padding(padding), onBack)
            return@GlassScaffold
        }
        Box(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.fillMaxSize().imePadding()) {
                CompositionLocalProvider(LocalBackdrop provides bodyBackdrop) {
                    AnimatedVisibility(
                        visible = searching,
                        enter = fadeIn(tween(150)) + slideInVertically(tween(180)) { -it / 2 },
                        exit = fadeOut(tween(120)) + slideOutVertically(tween(140)) { -it / 2 },
                    ) {
                        InNoteFindBar(
                            query = findQuery,
                            onQueryChange = {
                                findQuery = it
                                findIndex = 0
                            },
                            currentIndex = activeFindIndex,
                            matchCount = findMatches.size,
                            onPrev = {
                                if (findMatches.isNotEmpty()) {
                                    val next = if (activeFindIndex > 0) activeFindIndex - 1 else findMatches.lastIndex
                                    if (next == activeFindIndex) editorState.jumpTo?.invoke(findMatches[next].first)
                                    else findIndex = next
                                }
                            },
                            onNext = {
                                if (findMatches.isNotEmpty()) {
                                    val next = if (activeFindIndex < findMatches.lastIndex) activeFindIndex + 1 else 0
                                    if (next == activeFindIndex) editorState.jumpTo?.invoke(findMatches[next].first)
                                    else findIndex = next
                                }
                            },
                            onClose = closeFind,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                }
                AiStreamPreview(
                    busy = aiBusy != null,
                    text = aiPreview,
                    onCancel = vm::cancelAi,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                Column(
                    Modifier
                        .weight(1f)
                        .backdropSource(bodyBackdrop)
                        .verticalScrollWithIndicator(scroll)
                        .padding(horizontal = 16.dp)
                        .padding(top = 4.dp, bottom = if (editing) toolbarHeight + 28.dp else 84.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    NoteMetaStrip(
                        topics = topics,
                        topicId = topicId,
                        note = note.takeIf { exists },
                        doc = doc,
                        status = status,
                        dirty = session?.dirty == true,
                        savedAt = savedAt,
                        hasText = editorState.value.text.isNotEmpty(),
                        onPickTopic = vm::setTopic,
                        onCreateTopic = vm::createTopic,
                    )
                    session?.let { s ->
                        NoteEditor(
                            session = s,
                            state = editorState,
                            autoFocus = noteId == null,
                            scrollState = scroll,
                            onFocus = { focused -> if (focused) { findOpen = false; editing = true } },
                            editing = editing,
                            onRequestEdit = startEditing,
                            bottomInset = toolbarHeight + 16.dp,
                            highlightRange = highlightRange,
                        )
                    }
                    if (sources.isNotEmpty()) {
                        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("摘自", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                sources.forEach { src ->
                                    val d = runCatching { LocalDate.parse(src.ref) }.getOrNull() ?: return@forEach
                                    if (src.kind == SourceRef.DAY) {
                                        SourceChip(d) { leave(NoteViewModel.Leave.Diary(d)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Soft bottom scroll-edge fade beneath floating frosted chrome.
            if (scroll.canScrollForward && (editing || editorState.value.text.isNotBlank())) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .imePadding()
                        .height(if (editing) toolbarHeight + 28.dp else 68.dp)
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                1f to cs.background.copy(alpha = 0.56f),
                            ),
                        ),
                )
            }

            CompositionLocalProvider(LocalBackdrop provides bodyBackdrop) {
                AnimatedVisibility(
                    visible = editing,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .imePadding()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 2 },
                    exit = fadeOut(tween(120)) + slideOutVertically(tween(160)) { it / 2 },
                ) {
                    Column(
                        modifier = Modifier.onSizeChanged { toolbarHeight = with(toolbarDensity) { it.height.toDp() } },
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AnimatedVisibility(
                            visible = tagQuery != null && tagSuggestions.isNotEmpty(),
                            enter = fadeIn(tween(120)) + slideInVertically(tween(140)) { it / 2 },
                            exit = fadeOut(tween(100)) + slideOutVertically(tween(120)) { it / 2 },
                        ) {
                            TagSuggestionBar(
                                tags = if (tagSuggestions.isNotEmpty()) tagSuggestions else renderedTagSuggestions,
                                onPick = { tag ->
                                    val curDoc = editorState.document()
                                    val q = NoteTags.activeQuery(curDoc.text, editorState.value.selection.start, parsedDoc = curDoc)
                                        ?: return@TagSuggestionBar
                                    editorState.apply(NoteTags.applySuggestion(curDoc.text, q, tag))
                                },
                            )
                        }
                        NoteFormatBar(
                            editorState,
                            onAi = runAi,
                            aiBusy = aiBusy,
                            onOutline = { outline = true },
                        )
                    }
                }
                AnimatedVisibility(
                    visible = !editing && editorState.value.text.isNotBlank(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 18.dp, bottom = 14.dp),
                    enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 3 },
                    exit = fadeOut(tween(120)),
                ) {
                    NoteOutlinePill { outline = true }
                }
            }
        }
    }

    if (outline) {
        NoteOutlineSheet(
            doc = editorState.document(),
            onJump = { offset -> outline = false; editorState.jumpTo?.invoke(offset) },
            onDismiss = { outline = false },
            aiBusy = aiBusy != null,
            onOrganize = {
                outline = false
                val text = editorState.value.text
                vm.aiEdit(AiAction.FORMAT, text, 0, text.length) { editorState.apply(it) }
            },
            onSummarize = {
                outline = false
                val text = editorState.value.text
                vm.aiEdit(AiAction.SUMMARIZE, text, 0, text.length) { editorState.apply(it) }
            },
        )
    }

    pendingAiSetup?.let { pendingKind ->
        AiConfigSheet(
            onDismiss = { pendingAiSetup = null },
            onSaved = {
                if (container.settings.aiApiKey.value.isNotBlank()) runAi(pendingKind)
            },
        )
    }

    if (askDelete) {
        ConfirmDialog(
            "删除这篇笔记？", "笔记会进回收站，30 天内可以恢复。", "删除", destructive = true,
            onConfirm = { askDelete = false; vm.delete(onDone = onBack) }, onDismiss = { askDelete = false },
        )
    }
    unsavedLeave?.let { target ->
        ConfirmDialog(
            "这篇笔记的内容没能保存", "正文和草稿都写不进去，离开就会丢失。可以先把全文复制到剪贴板，再离开。", "复制并离开",
            onConfirm = {
                session?.let { s -> context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("笔记", s.text.value)) }
                vm.unsavedLeave.value = null
                go(target)
            },
            onDismiss = { vm.unsavedLeave.value = null },
        )
    }
}

/**
 * Compact unified Liquid Glass dual-action capsule for top-bar Undo / Redo so both actions stay
 * one-tap reachable without adding visual clutter above the bottom format bar.
 */
@Composable
private fun UndoRedoCapsule(
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val style = glass
    val undoSource = remember { MutableInteractionSource() }
    val redoSource = remember { MutableInteractionSource() }
    val capsuleShape = RoundedCornerShape(50)

    Box(contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .matchParentSize()
                .padding(vertical = 6.dp)
                .glassControlSurface(capsuleShape, style),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(width = 40.dp, height = 48.dp)
                    .focusProperties { canFocus = false }
                    .clip(capsuleShape)
                    .clickable(
                        enabled = canUndo,
                        interactionSource = undoSource,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = onUndo,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.Undo,
                    contentDescription = "撤销上一步",
                    tint = cs.onSurface.copy(alpha = if (canUndo) 1f else 0.34f),
                    modifier = Modifier
                        .size(19.dp)
                        .then(if (canUndo) Modifier.pressScale(undoSource, 0.90f) else Modifier),
                )
            }
            Box(
                Modifier
                    .width(0.5.dp)
                    .height(18.dp)
                    .background(cs.outlineVariant.copy(alpha = 0.55f)),
            )
            Box(
                Modifier
                    .size(width = 40.dp, height = 48.dp)
                    .focusProperties { canFocus = false }
                    .clip(capsuleShape)
                    .clickable(
                        enabled = canRedo,
                        interactionSource = redoSource,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = onRedo,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.Redo,
                    contentDescription = "重做下一步",
                    tint = cs.onSurface.copy(alpha = if (canRedo) 1f else 0.34f),
                    modifier = Modifier
                        .size(19.dp)
                        .then(if (canRedo) Modifier.pressScale(redoSource, 0.90f) else Modifier),
                )
            }
        }
    }
}

@Composable
private fun InNoteFindBar(
    query: String,
    onQueryChange: (String) -> Unit,
    currentIndex: Int,
    matchCount: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    DelayedFocusEffect(focus, delayMs = 180L)
    val barShape = RoundedCornerShape(16.dp)
    Row(
        modifier
            .fillMaxWidth()
            .frosted(LocalBackdrop.current, barShape, glass, elevation = 8.dp)
            .clip(barShape)
            .padding(start = 12.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Outlined.Search,
            contentDescription = null,
            tint = cs.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (query.isEmpty()) {
                Text(
                    "在笔记中查找",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = cs.onSurface),
                cursorBrush = SolidColor(cs.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onNext() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        if (query.isNotEmpty()) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (matchCount > 0) "${currentIndex + 1} / $matchCount" else "无结果",
                style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                color = if (matchCount > 0) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.7f),
                maxLines = 1,
            )
        }
        IconButton(
            onClick = onPrev,
            enabled = matchCount > 1,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(Icons.Default.KeyboardArrowUp, "上一处", modifier = Modifier.size(20.dp))
        }
        IconButton(
            onClick = onNext,
            enabled = matchCount > 1,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(Icons.Default.KeyboardArrowDown, "下一处", modifier = Modifier.size(20.dp))
        }
        IconButton(
            onClick = onClose,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(Icons.Default.Close, "关闭查找", modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun EditPillButton(onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pillShape = RoundedCornerShape(50)
    Box(
        Modifier
            .height(48.dp)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .height(36.dp)
                .pressScale(source, 0.95f)
                .glassControlSurface(pillShape, glass)
                .clip(pillShape)
                .padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(Icons.Outlined.Edit, null, tint = cs.primary, modifier = Modifier.size(16.dp))
            Text("编辑", color = cs.primary, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun DoneButton(onClick: () -> Unit) {
    val extra = AppTheme.extra
    val source = remember { MutableInteractionSource() }
    val pillShape = RoundedCornerShape(50)
    Box(
        Modifier
            .height(48.dp)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .height(38.dp)
                .pressScale(source, 0.95f)
                .clip(pillShape)
                .background(Brush.linearGradient(listOf(extra.heroEnd, extra.heroStart)))
                .padding(horizontal = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Check, null, tint = extra.onHero, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(5.dp))
            Text("完成", color = extra.onHero, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Quiet top strip above the note body: clickable topic micro-pill, save state, word/task counts and dates. */
@Composable
private fun NoteMetaStrip(
    topics: List<NoteTopic>,
    topicId: String?,
    note: Note?,
    doc: NoteMarkdown.Doc,
    status: NoteSession.Status?,
    dirty: Boolean,
    savedAt: Long?,
    hasText: Boolean,
    onPickTopic: (String?) -> Unit,
    onCreateTopic: (String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 10.dp, top = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TopicMetaPill(topics, topicId, onPick = onPickTopic, onCreate = onCreateTopic)
            Spacer(Modifier.weight(1f))
            if (status == NoteSession.Status.READY) {
                LocalSaveStatus(dirty, savedAt, hasText)
            }
        }
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text("${doc.wordCount} 字", style = MaterialTheme.typography.labelMedium.merge(NumberStyle), color = cs.onSurfaceVariant)
            if (doc.tasks.isNotEmpty()) {
                MetaDot()
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Icon(Icons.Outlined.CheckBox, null, tint = cs.primary, modifier = Modifier.size(13.dp))
                    Text(
                        "${doc.doneTasks}/${doc.tasks.size}",
                        style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                        color = cs.primary,
                    )
                }
            }
            if (note != null) {
                MetaDot()
                Text(
                    "更新于 ${whenLabel(note.updatedAt)}",
                    style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                    color = cs.onSurfaceVariant,
                )
                MetaDot()
                Text(
                    "创建于 ${Dates.date(note.createdAt)}",
                    style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                    color = cs.onSurfaceVariant,
                )
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(top = 4.dp),
            thickness = 0.5.dp,
            color = cs.outline.copy(alpha = 0.12f),
        )
    }
}

@Composable
private fun MetaDot() {
    Box(
        Modifier
            .size(2.5.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
    )
}

/** Compact topic micro-pill inside [NoteMetaStrip]; tapping it opens [TopicSheet]. */
@Composable
private fun TopicMetaPill(topics: List<NoteTopic>, topicId: String?, onPick: (String?) -> Unit, onCreate: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var open by rememberSaveable { mutableStateOf(false) }
    val source = remember { MutableInteractionSource() }
    val topic = topics.firstOrNull { it.id == topicId }
    val color = topicColor(topics, topic?.id)
    val pillShape = RoundedCornerShape(50)
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(pillShape)
            .clickable(interactionSource = source, indication = LocalIndication.current, role = Role.Button) { open = true },
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier
                .pressScale(source, 0.95f)
                .clip(pillShape)
                .background(if (topic != null) color.copy(alpha = 0.11f) else cs.surfaceVariant.copy(alpha = 0.65f))
                .border(0.6.dp, if (topic != null) color.copy(alpha = 0.24f) else cs.outlineVariant.copy(alpha = 0.45f), pillShape)
                .padding(start = 9.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (topic != null) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(color))
            } else {
                Icon(Icons.Outlined.FolderOpen, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(14.dp))
            }
            Spacer(Modifier.width(6.dp))
            Text(
                topic?.name ?: "未归类",
                style = MaterialTheme.typography.labelMedium,
                color = if (topic != null) color else cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 128.dp),
            )
            Spacer(Modifier.width(2.dp))
            Icon(Icons.Default.ExpandMore, "选择主题", tint = if (topic != null) color else cs.onSurfaceVariant, modifier = Modifier.size(15.dp))
        }
    }
    if (open) {
        TopicSheet(
            "放到哪个主题", topics, null, topicId ?: NotesViewModel.UNSORTED, showAll = false,
            onPick = { k -> open = false; onPick(k.takeIf { it != NotesViewModel.UNSORTED }) },
            onCreate = { name -> open = false; onCreate(name) },
            onDismiss = { open = false },
        )
    }
}

/**
 * Standalone Liquid Glass bottom sheet for creating or renaming a note topic:
 * replaces the legacy 328dp fixed-width AlertDialog with DelayedFocusEffect and smooth dismissal.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopicNameDialog(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    var name by rememberSaveable { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }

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
                title = title,
                subtitle = "最多 ${NoteRepository.TOPIC_NAME_MAX} 个字，同级主题名不重复",
                icon = Icons.AutoMirrored.Outlined.Label,
                accent = cs.primary,
                closeDescription = "关闭",
                onClose = dismiss,
            )
            SheetGroupCard(contentPadding = PaddingValues(14.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(NoteRepository.TOPIC_NAME_MAX) },
                    label = { Text("主题名") },
                    placeholder = { Text("比如 投资、健身、读书") },
                    trailingIcon = if (name.isNotEmpty()) {
                        {
                            IconButton(onClick = { name = "" }) {
                                Icon(Icons.Default.Close, "清空", modifier = Modifier.size(18.dp))
                            }
                        }
                    } else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        if (name.isNotBlank()) runAfterHide { onSave(name) }
                    }),
                    shape = FieldShape,
                    colors = glassFieldColors(),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val cancelSource = remember { MutableInteractionSource() }
                val pillShape = RoundedCornerShape(50)
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .pressScale(cancelSource, 0.96f)
                        .clip(pillShape)
                        .background(cs.onSurface.copy(alpha = if (dark) 0.08f else 0.05f))
                        .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), pillShape)
                        .clickable(
                            interactionSource = cancelSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                            onClick = dismiss,
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "取消",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                    )
                }
                val saveSource = remember { MutableInteractionSource() }
                Button(
                    onClick = { if (name.isNotBlank()) runAfterHide { onSave(name) } },
                    enabled = name.isNotBlank(),
                    interactionSource = saveSource,
                    shape = pillShape,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1.15f)
                        .heightIn(min = 48.dp)
                        .pressScale(saveSource, 0.96f),
                ) {
                    Text(
                        "保存",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun Gone(modifier: Modifier, onBack: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val backSource = remember { MutableInteractionSource() }
    Column(
        modifier.fillMaxSize().navigationBarsPadding().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(cs.surfaceContainerHigh), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.SearchOff, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text("这篇笔记已不在了", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "它可能被删除了，30 天内可以在 设置 › 回收站 里恢复。",
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onBack,
            interactionSource = backSource,
            shape = RoundedCornerShape(50),
            modifier = Modifier.height(48.dp).pressScale(backSource, 0.96f),
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("返回")
        }
    }
}
