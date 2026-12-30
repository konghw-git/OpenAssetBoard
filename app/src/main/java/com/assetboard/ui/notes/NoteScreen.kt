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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.assetboard.ui.components.glass
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.GlassSnackbarHost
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.createSavedStateHandle
import com.assetboard.data.Note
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
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.HeaderAction
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.theme.AppTheme
import java.time.LocalDate
import com.assetboard.ui.components.verticalScrollWithIndicator
import kotlinx.coroutines.launch

/**
 * One note, on its own page above the tabs. An existing note opens for reading and a tap brings
 * up the keyboard; a new one starts typing at once. The text saves itself as on the diary page.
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
        snackbarHost = { GlassSnackbarHost(snackbar, Modifier.imePadding().padding(bottom = if (editing) toolbarHeight + 16.dp else 0.dp)) },
        topBar = {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(start = 12.dp, end = 16.dp, top = 10.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeaderAction(Icons.AutoMirrored.Filled.ArrowBack, "返回", { leave(NoteViewModel.Leave.Back) })
                Spacer(Modifier.weight(1f))
                if (!missing) {
                    AnimatedContent(editing, transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.9f)) togetherWith fadeOut() }, label = "actions") { on ->
                        if (on) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                HeaderAction(
                                    Icons.Outlined.Undo,
                                    "撤销上一步",
                                    editorState::undo,
                                    modifier = Modifier.focusProperties { canFocus = false },
                                    enabled = editorState.canUndo,
                                )
                                HeaderAction(
                                    Icons.Outlined.Redo,
                                    "重做下一步",
                                    editorState::redo,
                                    modifier = Modifier.focusProperties { canFocus = false },
                                    enabled = editorState.canRedo,
                                )
                                Spacer(Modifier.width(4.dp))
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
                                                    text = { Text("将 ${pending.size} 条未完成待办转入待办清单") },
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
                AiStreamPreview(aiBusy != null, aiPreview, onCancel = vm::cancelAi,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                Column(
                    Modifier.weight(1f).verticalScrollWithIndicator(scroll)
                        .padding(horizontal = 16.dp).padding(top = 4.dp, bottom = if (editing) toolbarHeight + 28.dp else 84.dp),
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
            AnimatedVisibility(
                visible = editing,
                modifier = Modifier.align(Alignment.BottomCenter)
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
                    NoteFormatBar(editorState, onAi = runAi, aiBusy = aiBusy, onOutline = { outline = true })
                }
            }
            AnimatedVisibility(
                visible = !editing && editorState.value.text.isNotBlank(),
                modifier = Modifier.align(Alignment.BottomEnd)
                    .padding(end = 18.dp, bottom = 14.dp),
                enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 3 },
                exit = fadeOut(tween(120)),
            ) {
                NoteOutlinePill { outline = true }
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
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(
        modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(14.dp), glass, elevation = 6.dp)
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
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
                style = MaterialTheme.typography.labelMedium,
                color = if (matchCount > 0) cs.onSurfaceVariant else cs.onSurfaceVariant.copy(alpha = 0.7f),
                maxLines = 1,
            )
        }
        IconButton(
            onClick = onPrev,
            enabled = matchCount > 1,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(Icons.Default.KeyboardArrowUp, "上一处", modifier = Modifier.size(20.dp))
        }
        IconButton(
            onClick = onNext,
            enabled = matchCount > 1,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(Icons.Default.KeyboardArrowDown, "下一处", modifier = Modifier.size(20.dp))
        }
        IconButton(
            onClick = onClose,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(Icons.Default.Close, "关闭查找", modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun EditPillButton(onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier
            .height(48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .height(36.dp)
                .glass(RoundedCornerShape(50), glass, cs.primary.copy(alpha = 0.08f), elevation = 4.dp)
                .clip(RoundedCornerShape(50))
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
    Row(
        Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(50))
            .background(Brush.linearGradient(listOf(extra.heroEnd, extra.heroStart)))
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Check, null, tint = extra.onHero, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(5.dp))
        Text("完成", color = extra.onHero, style = MaterialTheme.typography.labelLarge)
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
            Text("${doc.wordCount} 字", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            if (doc.tasks.isNotEmpty()) {
                MetaDot()
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Icon(Icons.Outlined.CheckBox, null, tint = cs.primary, modifier = Modifier.size(13.dp))
                    Text("${doc.doneTasks}/${doc.tasks.size}", style = MaterialTheme.typography.labelMedium, color = cs.primary)
                }
            }
            if (note != null) {
                MetaDot()
                Text("更新于 ${whenLabel(note.updatedAt)}", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                MetaDot()
                Text("创建于 ${Dates.date(note.createdAt)}", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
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
    val topic = topics.firstOrNull { it.id == topicId }
    val color = topicColor(topics, topic?.id)
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (topic != null) color.copy(alpha = 0.11f) else cs.surfaceVariant.copy(alpha = 0.65f))
            .clickable { open = true }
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
    if (open) {
        TopicSheet(
            "放到哪个主题", topics, null, topicId ?: NotesViewModel.UNSORTED, showAll = false,
            onPick = { k -> open = false; onPick(k.takeIf { it != NotesViewModel.UNSORTED }) },
            onCreate = { name -> open = false; onCreate(name) },
            onDismiss = { open = false },
        )
    }
}

/** One name field; the repository has the last word on what is allowed. */
@Composable
fun TopicNameDialog(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    // A full-screen window behind a fixed panel: in the default wrap-content dialog window a text
    // field measures in a loop forever, which also keeps a test from ever seeing the dialog idle.
    // A tap outside the panel still dismisses: the dialog hit-tests its content, not its window.
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.width(328.dp),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            OutlinedTextField(
                name, { name = it.take(com.assetboard.data.NoteRepository.TOPIC_NAME_MAX) },
                label = { Text("主题名") }, placeholder = { Text("比如 投资、健身、读书") }, singleLine = true,
                shape = FieldShape,
                colors = glassFieldColors(),
                modifier = Modifier.width(280.dp).focusRequester(focus),
            )
        },
        confirmButton = {
            Button(onClick = { onSave(name) }, enabled = name.isNotBlank(), shape = RoundedCornerShape(50)) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun Gone(modifier: Modifier, onBack: () -> Unit) {
    val cs = MaterialTheme.colorScheme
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
        Button(onClick = onBack, shape = RoundedCornerShape(50), modifier = Modifier.height(44.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("返回")
        }
    }
}
