package com.assetboard.ui.assistant

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.password
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.assetboard.data.ai.AssistantConversation
import com.assetboard.data.ai.AssistantMessage
import com.assetboard.data.ai.RollbackPolicy
import com.assetboard.domain.AppClock
import com.assetboard.domain.AssistantActionProposal
import com.assetboard.domain.AssistantAutonomyMode
import com.assetboard.domain.AssistantContextMeter
import com.assetboard.domain.AssistantContextPin
import com.assetboard.domain.AssistantHtmlExporter
import com.assetboard.domain.AssistantSource
import com.assetboard.domain.AssistantToolStep
import com.assetboard.domain.ContextUsage
import com.assetboard.domain.ContextUsageLevel
import com.assetboard.domain.DiaryProposal
import com.assetboard.domain.ThinkingDisplayMode
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.TabPageBottomInset
import com.assetboard.ui.components.*
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.format.DateTimeFormatter

@Composable
fun AssistantScreen(
    onOpenSource: (AssistantSource) -> Unit,
    onEditingChange: (Boolean) -> Unit = {},
    onSettings: () -> Unit = {},
) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val vm: AssistantViewModel = viewModel(key = "assistant-${container.profile.id}") { AssistantViewModel(container) }
    val state by vm.state.collectAsStateWithLifecycle()
    val model by container.settings.aiModel.collectAsStateWithLifecycle()
    val base by container.settings.aiBaseUrl.collectAsStateWithLifecycle()
    val apiKey by container.settings.aiApiKey.collectAsStateWithLifecycle()
    val network by container.settings.networkEnabled.collectAsStateWithLifecycle()
    val hidden by container.settings.hideAmounts.collectAsStateWithLifecycle()
    var config by rememberSaveable { mutableStateOf(false) }
    var configPreferVision by rememberSaveable { mutableStateOf(false) }
    var pendingSend by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDropAssets by rememberSaveable { mutableStateOf(false) }
    var pendingExportId by rememberSaveable { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val focus = LocalFocusManager.current
    LaunchedEffect(vm) { vm.notices.collect { snackbar.showSnackbar(it) } }
    DisposableEffect(Unit) { onDispose { onEditingChange(false) } }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) vm.addImageAttachment(context, uri, label = "图片")
    }

    val htmlExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/html")) { uri ->
        val targetId = pendingExportId
        pendingExportId = null
        if (uri != null && targetId != null) {
            vm.exportConversationHtmlById(context, uri, targetId, model)
        }
    }

    fun launchHtmlExport(conversation: AssistantConversation) {
        if (hidden && "assets" in conversation.scopes) return
        pendingExportId = conversation.id
        htmlExporter.launch(AssistantHtmlExporter.suggestedFileName(conversation))
    }

    fun dispatchSend(text: String = state.input, dropAssetsIfEmpty: Boolean = false) {
        val clean = text.trim()
        if (clean.isBlank() && state.attachments.isEmpty()) return
        val cur = state.current
        if (!dropAssetsIfEmpty && hidden && cur != null && "assets" in cur.scopes) return
        if (apiKey.isBlank()) {
            focus.clearFocus()
            pendingSend = clean.ifBlank { "请识别图片内容并帮我记录" }
            pendingDropAssets = dropAssetsIfEmpty
            configPreferVision = state.attachments.isNotEmpty()
            config = true
        } else if (dropAssetsIfEmpty) {
            vm.sendWithoutAssets(clean)
        } else {
            vm.send(clean)
        }
    }

    val backupProblem = rememberBackupProblem()

    AssistantContent(
        state = state,
        streamingFlow = vm.streaming,
        model = model,
        endpoint = runCatching { java.net.URI(base).host }.getOrNull().orEmpty(),
        configured = apiKey.isNotBlank(),
        network = network,
        hidden = hidden,
        settingsBadge = backupProblem != null,
        onReveal = { container.settings.setBool(container.settings.hideAmounts, false) },
        onNewNonAsset = { vm.newConversation(setOf("todos", "diary", "notes")) },
        onInput = vm::input,
        onSend = { dispatchSend(state.input) },
        onQuickSend = { prompt, dropAssets -> dispatchSend(prompt, dropAssetsIfEmpty = dropAssets) },
        onPromptDraft = vm::input,
        onCancel = vm::cancel,
        onRetry = vm::retry,
        onNew = { vm.newConversation() },
        onSelect = vm::select,
        onRename = vm::renameConversation,
        onArchive = vm::archiveConversation,
        onUnarchive = vm::unarchiveConversation,
        onDelete = vm::deleteConversation,
        onExportConversation = ::launchHtmlExport,
        onShareConversation = { conv -> vm.shareConversationHtml(context, conv, model) },
        onScopes = vm::scopes,
        onConfig = { configPreferVision = false; config = true },
        onVisionConfig = { configPreferVision = true; config = true },
        onSettings = onSettings,
        onEditingChange = onEditingChange,
        onSource = { vm.openSource(it, onOpenSource) },
        onApply = vm::apply,
        onEditDiaryDraft = vm::updateDiaryDraft,
        onReject = vm::reject,
        onApplyAction = vm::applyAction,
        onRejectAction = vm::rejectAction,
        onApplyBatch = vm::applyBatch,
        onRejectBatch = vm::rejectBatch,
        onApplyAllPending = vm::applyAllPending,
        onRejectAllPending = vm::rejectAllPending,
        onToggleTodoFromCard = vm::toggleTodoFromCard,
        onUndoCheckpoint = vm::undoCheckpoint,
        onRedoCheckpoint = vm::redoCheckpoint,
        onUndoTurn = vm::undoTurn,
        onRollbackToBefore = vm::rollbackToBefore,
        onResolveStaleConflict = vm::resolveStaleConflict,
        onDismissStaleConflict = vm::dismissStaleConflict,
        onSetAutonomyMode = vm::setAutonomyMode,
        onSetThinkingDisplayMode = vm::setThinkingDisplayMode,
        onSetWebEnabled = vm::setWebEnabled,
        onAddMemory = vm::addMemory,
        onDeleteMemory = vm::deleteMemory,
        onPickImage = { imagePicker.launch("image/*") },
        onRemoveAttachment = vm::removeAttachment,
        onLoadPins = vm::loadPinCandidates,
        onAddPin = vm::addContextPin,
        onRemovePin = vm::removeContextPin,
        onRetryStorage = vm::retryStorage,
        snackbar = snackbar,
    )
    if (config) {
        AiConfigSheet(
            onDismiss = { config = false; configPreferVision = false; pendingSend = null; pendingDropAssets = false },
            onSaved = {
                config = false
                configPreferVision = false
                val queued = pendingSend
                val dropAssets = pendingDropAssets
                pendingSend = null
                pendingDropAssets = false
                if (!queued.isNullOrBlank() && container.settings.aiApiKey.value.isNotBlank()) {
                    if (dropAssets) vm.sendWithoutAssets(queued) else vm.send(queued)
                }
            },
            preferVision = configPreferVision,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AssistantContent(
    state: AssistantState,
    model: String,
    endpoint: String,
    configured: Boolean,
    network: Boolean,
    hidden: Boolean = false,
    settingsBadge: Boolean = false,
    streamingFlow: StateFlow<StreamingOverlay?> = remember { MutableStateFlow(null) },
    onReveal: () -> Unit = {},
    onNewNonAsset: () -> Unit = {},
    onInput: (String) -> Unit = {},
    onSend: () -> Unit = {},
    onQuickSend: (String, Boolean) -> Unit = { _, _ -> },
    onPromptDraft: (String) -> Unit = {},
    onCancel: () -> Unit = {},
    onRetry: () -> Unit = {},
    onNew: () -> Unit = {},
    onSelect: (String) -> Unit = {},
    onRename: (String, String) -> Unit = { _, _ -> },
    onArchive: (String) -> Unit = {},
    onUnarchive: (String) -> Unit = {},
    onDelete: (String) -> Unit = {},
    onExportConversation: (AssistantConversation) -> Unit = {},
    onShareConversation: (AssistantConversation) -> Unit = {},
    onScopes: (Set<String>) -> Unit = {},
    onConfig: () -> Unit = {},
    onVisionConfig: () -> Unit = onConfig,
    onSettings: () -> Unit = {},
    onEditingChange: (Boolean) -> Unit = {},
    onSource: (AssistantSource) -> Unit = {},
    onApply: (String, DiaryProposal, String?) -> Unit = { _, _, _ -> },
    onEditDiaryDraft: (String, String, String) -> Unit = { _, _, _ -> },
    onReject: (String, DiaryProposal) -> Unit = { _, _ -> },
    onApplyAction: (String, AssistantActionProposal) -> Unit = { _, _ -> },
    onRejectAction: (String, AssistantActionProposal) -> Unit = { _, _ -> },
    onApplyBatch: (String, List<DiaryProposal>, List<AssistantActionProposal>) -> Unit = { _, _, _ -> },
    onRejectBatch: (String, List<DiaryProposal>, List<AssistantActionProposal>) -> Unit = { _, _, _ -> },
    onApplyAllPending: () -> Unit = {},
    onRejectAllPending: () -> Unit = {},
    onToggleTodoFromCard: (String, String) -> Unit = { _, _ -> },
    onUndoCheckpoint: (String) -> Unit = {},
    onRedoCheckpoint: (String) -> Unit = {},
    onUndoTurn: (String) -> Unit = {},
    onRollbackToBefore: (String) -> Unit = {},
    onResolveStaleConflict: (RollbackPolicy) -> Unit = {},
    onDismissStaleConflict: () -> Unit = {},
    onSetAutonomyMode: (AssistantAutonomyMode) -> Unit = {},
    onSetThinkingDisplayMode: (ThinkingDisplayMode) -> Unit = {},
    onSetWebEnabled: (Boolean) -> Unit = {},
    onAddMemory: (String, String) -> Unit = { _, _ -> },
    onDeleteMemory: (String) -> Unit = {},
    onPickImage: () -> Unit = {},
    onRemoveAttachment: (String) -> Unit = {},
    onLoadPins: () -> Unit = {},
    onAddPin: (AssistantContextPin) -> Unit = {},
    onRemovePin: (String, String) -> Unit = { _, _ -> },
    onRetryStorage: () -> Unit = {},
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val pal = assistantPalette
    val reducedMotion = rememberReducedMotion()
    val chatBackdrop = rememberBackdrop()
    val c = state.current
    val messages = c?.messages.orEmpty()
    val scopes = c?.scopes.orEmpty()
    val list = rememberLazyListState()
    val scopeCoroutine = rememberCoroutineScope()
    val inputFocus = remember { FocusRequester() }
    var history by rememberSaveable { mutableStateOf(false) }
    var scopeSheet by rememberSaveable { mutableStateOf(false) }
    var timeMachineSheet by rememberSaveable { mutableStateOf(false) }
    var controlSheet by rememberSaveable { mutableStateOf(false) }
    var memorySheet by rememberSaveable { mutableStateOf(false) }
    var contextSheet by rememberSaveable { mutableStateOf(false) }
    var manualTrayMode by remember { mutableStateOf<String?>(null) }
    var dismissedTrayInput by remember { mutableStateOf<String?>(null) }
    var dismissedTrayAnchor by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var textFieldValue by remember {
        mutableStateOf(TextFieldValue(text = state.input, selection = TextRange(state.input.length)))
    }
    if (textFieldValue.text != state.input) {
        textFieldValue = TextFieldValue(text = state.input, selection = TextRange(state.input.length))
    }
    var deleting by remember { mutableStateOf<String?>(null) }
    var replacingInput by remember { mutableStateOf<String?>(null) }
    val imeVisible = WindowInsets.isImeVisible
    val concealed = hidden && "assets" in scopes && messages.isNotEmpty()
    val emptyAssetHidden = hidden && "assets" in scopes && messages.isEmpty()
    val contextUsage = remember(
        model, messages, state.input, state.attachments.size, scopes.size, state.memories.size,
        c?.lastPromptTokens, c?.lastCompletionTokens, c?.lastUsageMessageCount, concealed,
    ) {
        if (concealed) {
            AssistantContextMeter.measure(model = model, completedMessageTexts = emptyList())
        } else {
            val completedTexts = messages.filter { it.status == "complete" }.map { it.text }
            AssistantContextMeter.measure(
                model = model,
                completedMessageTexts = completedTexts,
                draftInput = state.input,
                attachmentCount = state.attachments.size,
                scopeCount = scopes.size,
                memoryCount = state.memories.size,
                reportedPromptTokens = c?.lastPromptTokens,
                reportedCompletionTokens = c?.lastCompletionTokens,
                reportedAtMessageCount = c?.lastUsageMessageCount ?: 0,
            )
        }
    }
    val canSendNow = state.loaded && (state.input.isNotBlank() || state.attachments.isNotEmpty()) &&
        state.applying.isEmpty() && network && !emptyAssetHidden && !concealed
    val canExportCurrent = state.loaded && !state.busy && c != null && messages.isNotEmpty() && !concealed
    val pendingByMessage = remember(messages) {
        messages.mapIndexedNotNull { idx, msg ->
            val count = msg.proposals.count { msg.actionStates[it.id] == "pending" } +
                msg.actions.count { msg.actionStates[it.id] == "pending" }
            if (count > 0) idx to count else null
        }
    }
    val totalPendingInConversation = remember(pendingByMessage) { pendingByMessage.sumOf { it.second } }
    // Show the sticky conversation-wide batch banner only when pending items span multiple messages
    // or when the user has scrolled away from the pending message (avoiding duplication right below
    // an already-visible UnifiedProposalApprovalGroup card).
    val showStickyPendingBanner by remember(pendingByMessage) {
        derivedStateOf {
            if (totalPendingInConversation < 2) return@derivedStateOf false
            if (pendingByMessage.size >= 2) return@derivedStateOf true
            val pendingIdx = pendingByMessage.single().first
            list.layoutInfo.visibleItemsInfo.none { it.index == pendingIdx }
        }
    }

    // Detect inline `/` slash command or `@` context mention trigger around cursor in the composer.
    val activeAtSpan = remember(state.input, textFieldValue.selection.end) {
        detectAtMentionSpan(state.input, textFieldValue.selection.end.coerceIn(0, state.input.length))
    }
    val autoTray: Pair<String, String>? = remember(state.input, activeAtSpan, manualTrayMode, dismissedTrayInput, dismissedTrayAnchor) {
        val text = state.input
        when {
            manualTrayMode != null -> manualTrayMode!! to ""
            dismissedTrayInput == text -> null
            text.startsWith("/") && !text.contains(" ") && !text.contains("\n") && text.length <= 16 -> {
                if (dismissedTrayAnchor == ("slash" to 0)) null else "slash" to text
            }
            activeAtSpan != null -> {
                if (dismissedTrayAnchor == ("at" to activeAtSpan.atIndex)) null else "at" to activeAtSpan.query
            }
            else -> null
        }
    }
    LaunchedEffect(autoTray?.first) {
        if (autoTray?.first == "at") onLoadPins()
    }

    // Smooth sticky-bottom scroll discipline:
    // - Never cancels/relaunches scroll on every token via Int.MAX_VALUE / 2.
    // - Tracks programmatic scrolling separately so user scroll-up is never overridden.
    val follow = remember { mutableStateOf(true) }
    val programmaticScroll = remember { mutableStateOf(false) }
    val showScrollToBottom by remember {
        derivedStateOf { messages.isNotEmpty() && list.canScrollForward && !follow.value }
    }
    LaunchedEffect(list) {
        snapshotFlow { list.isScrollInProgress to list.canScrollForward }.collect { (scrolling, more) ->
            if (scrolling && !programmaticScroll.value) follow.value = !more
        }
    }
    LaunchedEffect(c?.id) {
        follow.value = true
        if (messages.isNotEmpty()) {
            programmaticScroll.value = true
            try { list.scrollToItem(messages.lastIndex) } finally { programmaticScroll.value = false }
        }
    }
    LaunchedEffect(messages.size) {
        if (messages.lastOrNull()?.status == "streaming") {
            follow.value = true
            programmaticScroll.value = true
            try {
                val lastVisibleIdx = list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                val nearBottom = lastVisibleIdx >= 0 && (messages.lastIndex - lastVisibleIdx) <= 3
                if (!reducedMotion && nearBottom) {
                    list.animateScrollToItem(messages.lastIndex)
                } else {
                    list.scrollToItem(messages.lastIndex)
                }
            } finally {
                programmaticScroll.value = false
            }
        }
    }
    // Isolated streaming follower: collects streamingFlow inside a coroutine without recomposing AssistantContent!
    StreamingAutoFollower(
        list = list,
        streamingFlow = streamingFlow,
        active = state.busy,
        lastIndex = messages.lastIndex,
        follow = follow,
        programmaticScroll = programmaticScroll,
    )

    AssistantCanvas(Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize().imePadding(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            topBar = {
                TabHeader(
                    titleContent = { AssistantArtTitle() },
                    subtitle = model.ifBlank { "全能生活 Agent" },
                    actions = {
                        HeaderAction(
                            icon = Icons.Outlined.Undo,
                            description = "操作时光机",
                            onClick = { timeMachineSheet = true },
                            enabled = state.loaded,
                        )
                        HeaderAction(
                            icon = Icons.Outlined.History,
                            description = "对话历史",
                            onClick = { history = true },
                            enabled = state.loaded,
                        )
                        HeaderAction(
                            icon = Icons.Outlined.Add,
                            description = "新对话",
                            onClick = onNew,
                            enabled = state.loaded && !state.busy && state.applying.isEmpty(),
                        )
                        HeaderAction(
                            icon = Icons.Outlined.Settings,
                            description = if (settingsBadge) "设置（备份需要处理）" else "设置",
                            onClick = onSettings,
                            badge = settingsBadge,
                        )
                    },
                )
            },
            snackbarHost = { GlassSnackbarHost(snackbar) },
            bottomBar = {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.28f to cs.background.copy(alpha = 0.72f),
                                1f to cs.background.copy(alpha = 0.96f),
                            ),
                        )
                        .padding(horizontal = 16.dp)
                        .padding(top = 2.dp, bottom = if (imeVisible) 8.dp else TabPageBottomInset),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    // Compact docked `/` & `@` tray right above composer (never squished by IME!)
                    AnimatedVisibility(
                        visible = autoTray != null && !state.busy && !concealed,
                        enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                        exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                    ) {
                        autoTray?.let { (mode, query) ->
                            ComposerSuggestionTray(
                                mode = mode,
                                query = query,
                                hidden = hidden,
                                pinCandidates = state.pinCandidates,
                                onPickSlash = { wf ->
                                    manualTrayMode = null
                                    dismissedTrayInput = null
                                    dismissedTrayAnchor = null
                                    if (wf.prompt.endsWith("：")) {
                                        textFieldValue = TextFieldValue(wf.prompt, TextRange(wf.prompt.length))
                                        onPromptDraft(wf.prompt)
                                        runCatching { inputFocus.requestFocus() }
                                    } else {
                                        textFieldValue = TextFieldValue("", TextRange.Zero)
                                        onInput("")
                                        onQuickSend(wf.prompt, emptyAssetHidden && !wf.requiresAssets)
                                    }
                                },
                                onPickPin = { pin ->
                                    val wasManual = manualTrayMode == "at"
                                    manualTrayMode = null
                                    dismissedTrayInput = null
                                    dismissedTrayAnchor = null
                                    onAddPin(pin)
                                    val span = if (wasManual && activeAtSpan == null) null else activeAtSpan
                                    if (span != null) {
                                        val prefix = state.input.substring(0, span.atIndex)
                                        val suffix = state.input.substring(span.tokenEnd)
                                        val nextText = if (prefix.endsWith(" ") && suffix.startsWith(" ")) {
                                            prefix + suffix.removePrefix(" ")
                                        } else {
                                            prefix + suffix
                                        }
                                        val nextCursor = prefix.length.coerceAtMost(nextText.length)
                                        textFieldValue = TextFieldValue(nextText, TextRange(nextCursor))
                                        onInput(nextText)
                                    }
                                },
                                onDismiss = {
                                    if (manualTrayMode != null) {
                                        manualTrayMode = null
                                    } else {
                                        dismissedTrayInput = state.input
                                        dismissedTrayAnchor = when (mode) {
                                            "slash" -> "slash" to 0
                                            "at" -> activeAtSpan?.let { "at" to it.atIndex }
                                            else -> null
                                        }
                                    }
                                },
                            )
                        }
                    }

                    // Attached images & `@` pinned context capsule chips
                    AnimatedVisibility(
                        visible = state.attachments.isNotEmpty() || state.contextPins.isNotEmpty(),
                        enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                        exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                    ) {
                        val chipShape = RoundedCornerShape(50)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                state.attachments.forEach { att ->
                                    val attSource = remember(att.id) { MutableInteractionSource() }
                                    Box(
                                        Modifier
                                            .heightIn(min = 48.dp)
                                            .clip(chipShape)
                                            .clickable(
                                                interactionSource = attSource,
                                                indication = LocalIndication.current,
                                                role = Role.Button,
                                            ) { onRemoveAttachment(att.id) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Row(
                                            Modifier
                                                .heightIn(min = 32.dp)
                                                .pressScale(attSource, 0.95f)
                                                .clip(chipShape)
                                                .background(pal.pillActiveFill)
                                                .border(0.75.dp, pal.pillActiveBorder, chipShape)
                                                .padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Icon(Icons.Outlined.Image, null, tint = pal.pillActiveText, modifier = Modifier.size(14.dp))
                                            Text(
                                                "${att.label} (${att.width}×${att.height})",
                                                style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                                color = pal.pillActiveText,
                                            )
                                            Icon(Icons.Outlined.Close, "移除图片", tint = pal.pillActiveText, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                                state.contextPins.forEach { pin ->
                                    val pinSource = remember(pin.kind, pin.id) { MutableInteractionSource() }
                                    Box(
                                        Modifier
                                            .heightIn(min = 48.dp)
                                            .clip(chipShape)
                                            .clickable(
                                                interactionSource = pinSource,
                                                indication = LocalIndication.current,
                                                role = Role.Button,
                                            ) { onRemovePin(pin.kind, pin.id) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Row(
                                            Modifier
                                                .heightIn(min = 32.dp)
                                                .pressScale(pinSource, 0.95f)
                                                .clip(chipShape)
                                                .background(pal.pillActiveFill)
                                                .border(0.75.dp, pal.pillActiveBorder, chipShape)
                                                .padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Text(
                                                "@${pin.title.take(14)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Medium,
                                                color = pal.pillActiveText,
                                            )
                                            Icon(Icons.Outlined.Close, "移除引用", tint = pal.pillActiveText, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                            if (state.attachments.isNotEmpty() && isTextOnlyAiModel(model)) {
                                val switchModelSource = remember { MutableInteractionSource() }
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(cs.secondaryContainer.copy(alpha = 0.6f))
                                        .padding(start = 10.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        "当前模型（$model）为纯文本模型，识图建议切换视觉模型",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSecondaryContainer,
                                        modifier = Modifier.weight(1f).padding(vertical = 6.dp),
                                    )
                                    TextButton(
                                        onClick = onVisionConfig,
                                        interactionSource = switchModelSource,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        modifier = Modifier.heightIn(min = 48.dp).pressScale(switchModelSource, 0.95f),
                                    ) {
                                        Text("切换模型", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                            if (state.attachments.isNotEmpty() && state.input.isBlank()) {
                                Row(
                                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    listOf(
                                        "识别记账" to "请识别这张图中的消费或收入信息，帮我记一笔账。",
                                        "识别盘点" to "请识别这张账户余额截图中的金额，帮我核对并盘点更新账户。",
                                        "估算热量" to "请识别这张食物图片并估算热量与营养素，帮我记录到今天饮食。",
                                        "提取笔记" to "请提取这张图片中的重点内容，帮我整理成一条笔记。",
                                    ).forEach { (chipLabel, prompt) ->
                                        val isAssetIntent = chipLabel == "识别记账" || chipLabel == "识别盘点"
                                        val chipEnabled = !(emptyAssetHidden && isAssetIntent)
                                        val intentSource = remember(chipLabel) { MutableInteractionSource() }
                                        Box(
                                            Modifier
                                                .heightIn(min = 48.dp)
                                                .clip(chipShape)
                                                .clickable(
                                                    enabled = chipEnabled,
                                                    interactionSource = intentSource,
                                                    indication = LocalIndication.current,
                                                    role = Role.Button,
                                                ) { onQuickSend(prompt, emptyAssetHidden && !isAssetIntent) },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Row(
                                                Modifier
                                                    .heightIn(min = 32.dp)
                                                    .pressScale(intentSource, 0.95f)
                                                    .clip(chipShape)
                                                    .background(pal.pillFill)
                                                    .border(0.75.dp, pal.pillBorder, chipShape)
                                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    chipLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Medium,
                                                    color = if (chipEnabled) pal.replyText else pal.actionMuted.copy(alpha = 0.45f),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Conversation-wide one-click batch confirmation bar when pending edits span turns or scroll off-screen.
                    AnimatedVisibility(
                        visible = showStickyPendingBanner && !state.busy && !concealed,
                        enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                        exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                    ) {
                        PendingBatchBanner(
                            pendingCount = totalPendingInConversation,
                            busy = state.applying.isNotEmpty(),
                            onConfirmAll = onApplyAllPending,
                            onRejectAll = onRejectAllPending,
                        )
                    }

                    // Clean context & utility strip above composer: Scope + Autonomy + Thinking + HTML Export + AI Config
                    val scopeEnabled = !state.busy && state.applying.isEmpty()
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val scopeSource = remember { MutableInteractionSource() }
                        ComposerPill(
                            enabled = scopeEnabled,
                            active = false,
                            interactionSource = scopeSource,
                            onClick = { scopeSheet = true },
                        ) {
                            Icon(
                                Icons.Outlined.FolderOpen,
                                null,
                                tint = if (scopeEnabled) pal.brandEmerald else cs.onSurfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            val scopeSummary = when {
                                scopes.isEmpty() -> "不读取本地资料"
                                scopes.size == ASSISTANT_SCOPES.size -> "全部"
                                else -> scopes.mapNotNull { ASSISTANT_SCOPES[it] }.joinToString("、")
                            }
                            Text(
                                "资料范围 · $scopeSummary",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (scopeEnabled) pal.replyText else cs.onSurfaceVariant.copy(alpha = 0.55f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        // Autonomy Mode & Web/Memory pill
                        val modeSource = remember { MutableInteractionSource() }
                        ComposerPill(
                            enabled = scopeEnabled,
                            active = true,
                            interactionSource = modeSource,
                            onClick = { controlSheet = true },
                        ) {
                            Icon(
                                when (state.autonomyMode) {
                                    AssistantAutonomyMode.READ_ONLY -> Icons.Outlined.Visibility
                                    AssistantAutonomyMode.SMART -> Icons.Outlined.Bolt
                                    AssistantAutonomyMode.CONFIRM_ALL -> Icons.Outlined.VerifiedUser
                                },
                                null,
                                tint = pal.pillActiveText,
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                state.autonomyMode.shortLabel + if (state.webEnabled && network) "·联网" else "",
                                style = MaterialTheme.typography.labelMedium,
                                color = pal.pillActiveText,
                                maxLines = 1,
                            )
                        }

                        // Thinking display quick cycle pill (Full -> Compact -> Off)
                        val thinkingSource = remember { MutableInteractionSource() }
                        val nextThinking = when (state.thinkingDisplayMode) {
                            ThinkingDisplayMode.FULL -> ThinkingDisplayMode.COMPACT
                            ThinkingDisplayMode.COMPACT -> ThinkingDisplayMode.OFF
                            ThinkingDisplayMode.OFF -> ThinkingDisplayMode.FULL
                        }
                        Box(
                            Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(50))
                                .clickable(
                                    role = Role.Button,
                                    interactionSource = thinkingSource,
                                    indication = LocalIndication.current,
                                ) { onSetThinkingDisplayMode(nextThinking) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (state.thinkingDisplayMode == ThinkingDisplayMode.OFF) pal.pillFill else pal.thinkingCard,
                                border = BorderStroke(
                                    0.75.dp,
                                    if (state.thinkingDisplayMode == ThinkingDisplayMode.OFF) pal.pillBorder else pal.thinkingBorder,
                                ),
                                modifier = Modifier
                                    .heightIn(min = 32.dp)
                                    .pressScale(thinkingSource, 0.96f),
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(
                                        if (state.thinkingDisplayMode == ThinkingDisplayMode.OFF) Icons.Outlined.VisibilityOff else Icons.Outlined.Psychology,
                                        null,
                                        tint = if (state.thinkingDisplayMode == ThinkingDisplayMode.OFF) pal.actionMuted else pal.thinkingAccent,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        "思考·${state.thinkingDisplayMode.shortLabel}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (state.thinkingDisplayMode == ThinkingDisplayMode.OFF) pal.actionMuted else pal.thinkingAccent,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }

                        // Export conversation HTML action (48dp touch target, 32dp visual chip)
                        ComposerIconPill(
                            icon = Icons.Outlined.Download,
                            description = "导出 HTML",
                            enabled = canExportCurrent,
                            onClick = { c?.let(onExportConversation) },
                        )

                        // AI model & API Key configuration action (48dp touch target, 32dp visual chip)
                        ComposerIconPill(
                            icon = Icons.Outlined.Tune,
                            description = "AI 配置",
                            enabled = scopeEnabled,
                            active = !configured,
                            onClick = onConfig,
                        )
                    }

                    // Spacious full-width unified Composer Card (Gemini / Claude / ChatGPT style):
                    // Full-width multi-line text field on top + integrated action bar (@, /, image, send/stop) below.
                    var inputFocused by remember { mutableStateOf(false) }
                    val composerShape = RoundedCornerShape(22.dp)
                    Surface(
                        shape = composerShape,
                        color = pal.composerFill,
                        border = BorderStroke(
                            width = if (inputFocused) 1.25.dp else 0.75.dp,
                            color = if (inputFocused) pal.composerFocusBorder else pal.composerBorder,
                        ),
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            TextField(
                                value = textFieldValue,
                                onValueChange = { nextVal ->
                                    if (!concealed) {
                                        manualTrayMode = null
                                        val nextText = nextVal.text
                                        if (nextText != dismissedTrayInput) dismissedTrayInput = null
                                        dismissedTrayAnchor?.let { (anchorMode, anchorIdx) ->
                                            val expectedChar = if (anchorMode == "slash") '/' else '@'
                                            if (nextText.getOrNull(anchorIdx) != expectedChar) {
                                                dismissedTrayAnchor = null
                                            }
                                        }
                                        textFieldValue = nextVal
                                        if (nextText != state.input) onInput(nextText)
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(inputFocus)
                                    .testTag("assistant-input")
                                    .semantics { if (concealed) password() }
                                    .onFocusChanged {
                                        inputFocused = it.isFocused
                                        onEditingChange(it.isFocused)
                                    },
                                placeholder = {
                                    Text(
                                        "输入任务、/ 快捷指令或 @ 引用记录…",
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        color = pal.actionMuted.copy(alpha = 0.75f),
                                    )
                                },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = pal.replyText),
                                minLines = if (inputFocused || state.input.contains('\n')) 2 else 1,
                                maxLines = 6,
                                readOnly = concealed,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = {
                                    if (!state.busy && canSendNow) onSend()
                                }),
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    disabledContainerColor = Color.Transparent,
                                    errorContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                    disabledIndicatorColor = Color.Transparent,
                                    errorIndicatorColor = Color.Transparent,
                                    cursorColor = pal.brandEmerald,
                                ),
                                enabled = state.loaded && !concealed,
                                visualTransformation = if (concealed) PasswordVisualTransformation() else VisualTransformation.None,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    ComposerInlineAction(
                                        enabled = scopeEnabled && !concealed,
                                        active = manualTrayMode == "at",
                                        onClick = {
                                            dismissedTrayInput = null
                                            dismissedTrayAnchor = null
                                            manualTrayMode = if (manualTrayMode == "at") null else "at"
                                        },
                                    ) {
                                        Text(
                                            "@引用",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (manualTrayMode == "at") pal.pillActiveText else pal.actionMuted,
                                        )
                                    }
                                    ComposerInlineAction(
                                        enabled = scopeEnabled && !concealed,
                                        active = manualTrayMode == "slash",
                                        onClick = {
                                            dismissedTrayInput = null
                                            dismissedTrayAnchor = null
                                            manualTrayMode = if (manualTrayMode == "slash") null else "slash"
                                        },
                                    ) {
                                        Text(
                                            "/指令",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (manualTrayMode == "slash") pal.pillActiveText else pal.actionMuted,
                                        )
                                    }
                                    ComposerInlineAction(
                                        enabled = scopeEnabled && !concealed,
                                        active = false,
                                        onClick = onPickImage,
                                    ) {
                                        Icon(Icons.Outlined.AddPhotoAlternate, "附加图片", tint = pal.actionMuted, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("识图", style = MaterialTheme.typography.labelMedium, color = pal.actionMuted)
                                    }
                                }
                                if (!concealed) {
                                    ContextUsagePill(
                                        usage = contextUsage,
                                        onClick = { contextSheet = true },
                                    )
                                }
                                if (state.busy) {
                                    val stopSource = remember { MutableInteractionSource() }
                                    FilledTonalIconButton(
                                        onClick = onCancel,
                                        interactionSource = stopSource,
                                        colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = cs.errorContainer, contentColor = cs.error),
                                        modifier = Modifier.size(48.dp).pressScale(stopSource, 0.93f),
                                    ) {
                                        Icon(Icons.Outlined.StopCircle, "停止生成", modifier = Modifier.size(20.dp))
                                    }
                                } else {
                                    val sendSource = remember { MutableInteractionSource() }
                                    FilledIconButton(
                                        onClick = onSend,
                                        interactionSource = sendSource,
                                        enabled = canSendNow,
                                        colors = IconButtonDefaults.filledIconButtonColors(
                                            containerColor = pal.userBubbleStart,
                                            contentColor = pal.userText,
                                            disabledContainerColor = pal.composerBorder.copy(alpha = 0.65f),
                                            disabledContentColor = pal.actionMuted.copy(alpha = 0.5f),
                                        ),
                                        modifier = Modifier.size(48.dp).pressScale(sendSource, 0.93f),
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Send, "发送", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                    if (!network) {
                        Text("联网已关闭，请在设置中开启后使用 AI", style = MaterialTheme.typography.labelSmall, color = cs.error)
                    } else if (emptyAssetHidden) {
                        Text("已隐藏金额，请切至非资产范围或显示金额后再发送", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .backdropSource(chatBackdrop),
                ) {
                    if (state.storageError != null) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "对话暂未保存：${state.storageError}",
                                color = cs.error,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = onRetryStorage,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text("重试保存") }
                        }
                    }
                    when {
                        !state.loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        concealed -> Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = pal.replyCard,
                                border = BorderStroke(0.75.dp, pal.replyBorder),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(20.dp)) {
                                    Icon(Icons.Outlined.VisibilityOff, null, tint = pal.brandEmerald, modifier = Modifier.size(26.dp))
                                    Spacer(Modifier.height(10.dp))
                                    Text("含资产资料的对话已隐藏", style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.height(6.dp))
                                    Text("跟随资产页的金额隐藏设置。显示对话会同时显示资产金额，或可开一个不含资产的新对话。", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                                    Spacer(Modifier.height(12.dp))
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        val newSource = remember { MutableInteractionSource() }
                                        Button(
                                            onClick = onNewNonAsset,
                                            interactionSource = newSource,
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier.heightIn(min = 48.dp).pressScale(newSource, 0.96f),
                                        ) { Text("不含资产新对话") }
                                        val revealSource = remember { MutableInteractionSource() }
                                        TextButton(
                                            onClick = onReveal,
                                            interactionSource = revealSource,
                                            modifier = Modifier.heightIn(min = 48.dp).pressScale(revealSource, 0.96f),
                                        ) { Text("显示对话和金额") }
                                    }
                                }
                            }
                        }
                        messages.isEmpty() -> Column(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScrollWithIndicator(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            // Compact, centered editorial welcome header with breathing whitespace.
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                GainBrandAvatar(size = 38.dp, cornerRadius = 11.dp, elevated = true)
                                Text(
                                    "让记录，帮你想清下一步",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = pal.replyText,
                                    maxLines = 1,
                                    autoSize = TextAutoSize.StepBased(minFontSize = 15.sp, maxFontSize = 20.sp),
                                )
                                Text(
                                    "本地优先 · 盘点、记账、待办、日记与笔记均可一键撤回",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = pal.actionMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (emptyAssetHidden) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = cs.secondaryContainer.copy(alpha = 0.65f),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(Icons.Outlined.VisibilityOff, null, tint = pal.brandEmerald, modifier = Modifier.size(15.dp))
                                        Text("已开启隐藏金额", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                                        TextButton(
                                            onClick = { onScopes(scopes - "assets") },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            modifier = Modifier.heightIn(min = 48.dp),
                                        ) { Text("切至非资产", style = MaterialTheme.typography.labelMedium) }
                                        TextButton(
                                            onClick = onReveal,
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                            modifier = Modifier.heightIn(min = 48.dp),
                                        ) { Text("显示金额", style = MaterialTheme.typography.labelMedium) }
                                    }
                                }
                            }

                            val stats = state.liveStats
                            val assetSub = if (hidden) "" else stats.daysSinceStocktake?.let {
                                if (it >= 7) "距上次盘点 $it 天" else "近 30 天收支概览"
                            }.orEmpty()
                            val todoSub = when {
                                stats.overdueTodos > 0 -> "今日 ${stats.dueTodayTodos} · ${stats.overdueTodos} 项逾期"
                                stats.openTodos > 0 -> "当前 ${stats.openTodos} 项未完成"
                                else -> ""
                            }
                            val diarySub = when {
                                stats.habitsDue > 0 -> "打卡 ${stats.habitsDone}/${stats.habitsDue}" + if (stats.todayDiaryEmpty) " · 空白" else ""
                                else -> ""
                            }

                            val gridPrompts: List<StarterPrompt> = listOf(
                                StarterPrompt(
                                    Icons.Outlined.AccountBalanceWallet,
                                    "看懂我的资产与近期支出",
                                    "请结合我的资产结构和最近 30 天的账单收支，给出清晰概览和实用建议。",
                                    directSend = true,
                                    requiresAssets = true,
                                    subtitle = assetSub,
                                    badgeBg = pal.starterAssetBg,
                                    badgeFg = pal.starterAssetFg,
                                ),
                                StarterPrompt(
                                    Icons.Outlined.TaskAlt,
                                    "安排今天的待办优先级",
                                    "请查看我的未完成待办，结合截止日期、计划日期和重要标记，建议今天先做什么。",
                                    directSend = true,
                                    subtitle = todoSub,
                                    badgeBg = pal.starterTodoBg,
                                    badgeFg = pal.starterTodoFg,
                                ),
                                StarterPrompt(
                                    Icons.Outlined.EditNote,
                                    "帮我写今天的日记",
                                    "请结合今天的日记原文、心情、打卡、待办与记录，帮我整理或生成今天的日记预览。",
                                    directSend = true,
                                    subtitle = diarySub,
                                    badgeBg = pal.starterDiaryBg,
                                    badgeFg = pal.starterDiaryFg,
                                ),
                                StarterPrompt(
                                    Icons.Outlined.DateRange,
                                    "总结最近一周的状态",
                                    "请回顾我最近 7 天的日记、打卡与健康，帮我总结这一周的亮点与下周建议。",
                                    directSend = true,
                                    subtitle = "近 7 天回顾与建议",
                                    badgeBg = pal.starterAssetBg,
                                    badgeFg = pal.starterAssetFg,
                                ),
                            )
                            val notePrompt = StarterPrompt(
                                Icons.Outlined.AutoStories,
                                "找一篇笔记",
                                "帮我找关于 ",
                                directSend = false,
                                badgeBg = pal.starterNoteBg,
                                badgeFg = pal.starterNoteFg,
                            )

                            fun triggerStarter(item: StarterPrompt) {
                                if (item.directSend) {
                                    onQuickSend(item.prompt, emptyAssetHidden && !item.requiresAssets)
                                } else {
                                    if (emptyAssetHidden && !item.requiresAssets) onScopes(scopes - "assets")
                                    onPromptDraft(item.prompt)
                                    runCatching { inputFocus.requestFocus() }
                                }
                            }

                            // Compact 2×2 starter card grid + lightweight single-line note pill.
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                gridPrompts.chunked(2).forEach { pair ->
                                    Row(
                                        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        pair.forEach { item ->
                                            val itemEnabled = state.loaded && network && !(emptyAssetHidden && item.requiresAssets)
                                            val tileSource = remember { MutableInteractionSource() }
                                            val tileShape = RoundedCornerShape(15.dp)
                                            Column(
                                                Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .pressScale(tileSource, 0.97f)
                                                    .clip(tileShape)
                                                    .background(pal.replyCard.copy(alpha = 0.86f))
                                                    .border(0.65.dp, pal.replyBorder, tileShape)
                                                    .clickable(
                                                        enabled = itemEnabled,
                                                        interactionSource = tileSource,
                                                        indication = LocalIndication.current,
                                                    ) { triggerStarter(item) }
                                                    .padding(horizontal = 11.dp, vertical = 9.dp),
                                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                            ) {
                                                Row(
                                                    Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Box(
                                                        Modifier
                                                            .size(24.dp)
                                                            .clip(RoundedCornerShape(7.dp))
                                                            .background(if (itemEnabled) item.badgeBg else cs.surfaceVariant.copy(alpha = 0.5f)),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Icon(
                                                            item.icon,
                                                            null,
                                                            tint = if (itemEnabled) item.badgeFg else cs.onSurfaceVariant.copy(alpha = 0.4f),
                                                            modifier = Modifier.size(14.dp),
                                                        )
                                                    }
                                                    Icon(
                                                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                        null,
                                                        tint = pal.actionMuted.copy(alpha = if (itemEnabled) 0.50f else 0.25f),
                                                        modifier = Modifier.size(14.dp),
                                                    )
                                                }
                                                Text(
                                                    item.title,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (itemEnabled) pal.replyText else cs.onSurfaceVariant.copy(alpha = 0.5f),
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    lineHeight = 18.sp,
                                                )
                                                if (item.subtitle.isNotBlank()) {
                                                    Text(
                                                        item.subtitle,
                                                        style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                                        color = pal.actionMuted,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                // Compact single-row quick note search pill.
                                val noteEnabled = state.loaded && network
                                val noteSource = remember { MutableInteractionSource() }
                                val noteShape = RoundedCornerShape(13.dp)
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .pressScale(noteSource, 0.98f)
                                        .clip(noteShape)
                                        .background(pal.replyCard.copy(alpha = 0.80f))
                                        .border(0.65.dp, pal.replyBorder, noteShape)
                                        .clickable(
                                            enabled = noteEnabled,
                                            interactionSource = noteSource,
                                            indication = LocalIndication.current,
                                        ) { triggerStarter(notePrompt) }
                                        .padding(horizontal = 11.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .size(22.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (noteEnabled) notePrompt.badgeBg else cs.surfaceVariant.copy(alpha = 0.5f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            notePrompt.icon,
                                            null,
                                            tint = if (noteEnabled) notePrompt.badgeFg else cs.onSurfaceVariant.copy(alpha = 0.4f),
                                            modifier = Modifier.size(13.dp),
                                        )
                                    }
                                    Text(
                                        notePrompt.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = if (noteEnabled) pal.replyText else cs.onSurfaceVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.weight(1f),
                                    )
                                    Icon(
                                        Icons.Outlined.NorthWest,
                                        null,
                                        tint = pal.actionMuted.copy(alpha = if (noteEnabled) 0.55f else 0.25f),
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                            if (!configured) {
                                val cfgSource = remember { MutableInteractionSource() }
                                TextButton(
                                    onClick = onConfig,
                                    interactionSource = cfgSource,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 48.dp).pressScale(cfgSource, 0.96f),
                                ) { Text("配置 AI · 复用日记和笔记的设置", style = MaterialTheme.typography.labelMedium) }
                            }
                            Text(
                                "资料按需发往 ${endpoint.ifBlank { "已配置 AI 服务" }} · 对话与时光机仅存本机",
                                style = MaterialTheme.typography.labelSmall,
                                color = pal.actionMuted.copy(alpha = 0.78f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        else -> Column(Modifier.weight(1f).fillMaxWidth()) {
                            if (c?.isArchived == true) {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(pal.brandGold.copy(alpha = 0.12f))
                                        .border(0.65.dp, pal.brandGold.copy(alpha = 0.34f), RoundedCornerShape(14.dp))
                                        .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Outlined.Inventory2, null, tint = pal.brandGold, modifier = Modifier.size(16.dp))
                                    Text(
                                        "此对话已归档",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = pal.replyText,
                                        modifier = Modifier.weight(1f),
                                    )
                                    val restoreArchivedSource = remember { MutableInteractionSource() }
                                    TextButton(
                                        onClick = { onUnarchive(c.id) },
                                        enabled = !state.busy && state.applying.isEmpty(),
                                        interactionSource = restoreArchivedSource,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier.heightIn(min = 48.dp).pressScale(restoreArchivedSource, 0.95f),
                                    ) { Text("恢复对话", style = MaterialTheme.typography.labelMedium, color = pal.brandEmerald) }
                                    val deleteArchivedSource = remember { MutableInteractionSource() }
                                    TextButton(
                                        onClick = { deleting = c.id },
                                        enabled = !state.busy && state.applying.isEmpty(),
                                        interactionSource = deleteArchivedSource,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier.heightIn(min = 48.dp).pressScale(deleteArchivedSource, 0.95f),
                                    ) { Text("删除", style = MaterialTheme.typography.labelMedium, color = cs.error) }
                                }
                            }
                            LazyColumn(
                                state = list,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .scrollIndicator(list)
                                    .testTag("assistant-messages"),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(20.dp),
                            ) {
                                items(
                                    items = messages,
                                    key = { it.id },
                                    contentType = { it.role },
                                ) { message ->
                                    val isLast = message.id == messages.lastOrNull()?.id
                                    val isStreamingItem = state.busy && message.status == "streaming"
                                    val hasApplied = message.actionStates.values.any { it == "applied" } ||
                                        message.receipts.any { !it.reverted }
                                    if (isStreamingItem) {
                                        StreamingAssistantMessageItem(
                                            message = message,
                                            streamingFlow = streamingFlow,
                                            fallbackProgress = state.progress,
                                            thinkingDisplayMode = state.thinkingDisplayMode,
                                            applying = state.applying,
                                            hidden = hidden,
                                            diaryEdits = state.diaryEdits,
                                            onSource = onSource,
                                            onApply = onApply,
                                            onEditDiaryDraft = onEditDiaryDraft,
                                            onReject = onReject,
                                            onApplyAction = onApplyAction,
                                            onRejectAction = onRejectAction,
                                            onApplyBatch = { diaries, actions -> onApplyBatch(message.id, diaries, actions) },
                                            onRejectBatch = { diaries, actions -> onRejectBatch(message.id, diaries, actions) },
                                            onToggleTodo = { todoId -> onToggleTodoFromCard(message.id, todoId) },
                                            onUndoCheckpoint = onUndoCheckpoint,
                                            onRedoCheckpoint = onRedoCheckpoint,
                                            onUndoTurn = onUndoTurn,
                                            onRetry = onRetry,
                                            onReusePrompt = {},
                                            allowRetry = false,
                                            canApply = false,
                                        )
                                    } else {
                                        AssistantMessageCard(
                                            message = message,
                                            running = false,
                                            progress = "",
                                            thinkingDisplayMode = state.thinkingDisplayMode,
                                            applying = state.applying,
                                            hidden = hidden,
                                            diaryEdits = state.diaryEdits,
                                            onSource = onSource,
                                            onApply = onApply,
                                            onEditDiaryDraft = onEditDiaryDraft,
                                            onReject = onReject,
                                            onApplyAction = onApplyAction,
                                            onRejectAction = onRejectAction,
                                            onApplyBatch = { diaries, actions -> onApplyBatch(message.id, diaries, actions) },
                                            onRejectBatch = { diaries, actions -> onRejectBatch(message.id, diaries, actions) },
                                            onToggleTodo = { todoId -> onToggleTodoFromCard(message.id, todoId) },
                                            onUndoCheckpoint = onUndoCheckpoint,
                                            onRedoCheckpoint = onRedoCheckpoint,
                                            onUndoTurn = onUndoTurn,
                                            onRetry = onRetry,
                                            onReusePrompt = { text ->
                                                if (state.input.isBlank() || state.input.trim() == text.trim()) {
                                                    onPromptDraft(text)
                                                    runCatching { inputFocus.requestFocus() }
                                                } else {
                                                    replacingInput = text
                                                }
                                            },
                                            allowRetry = isLast && !state.busy && state.applying.isEmpty() && !hasApplied,
                                            canApply = !state.busy,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Floating frosted "Scroll to Bottom" button when user scrolled up
                AnimatedVisibility(
                    visible = showScrollToBottom,
                    enter = fadeIn(tween(Motion.SHORT)) + scaleIn(initialScale = 0.88f, animationSpec = Motion.snappy()),
                    exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.88f, animationSpec = tween(120)),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 6.dp),
                ) {
                    val scrollDownSource = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = scrollDownSource,
                                indication = LocalIndication.current,
                                role = Role.Button,
                            ) {
                                follow.value = true
                                scopeCoroutine.launch {
                                    if (messages.isNotEmpty()) {
                                        programmaticScroll.value = true
                                        try { list.animateScrollToItem(messages.lastIndex) } finally { programmaticScroll.value = false }
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(38.dp)
                                .pressScale(scrollDownSource, 0.92f)
                                .frosted(chatBackdrop, CircleShape, glass, elevation = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.KeyboardArrowDown, "回到底部", tint = pal.brandEmerald, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }

    if (scopeSheet) {
        GlassSheet(onDismissRequest = { scopeSheet = false }, accent = pal.brandEmerald) {
            val dismiss = rememberSheetDismiss { scopeSheet = false }
            val runAfterHide = rememberSheetAction { scopeSheet = false }
            var picked by remember { mutableStateOf(scopes) }
            val willNarrow = messages.isNotEmpty() && scopes.any { it !in picked }
            val pillShape = RoundedCornerShape(50)
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScrollWithIndicator(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SheetHeader(
                    title = "允许查阅的资料",
                    subtitle = if (willNarrow) "移除已开启的资料范围会开启新对话，避免继续发送旧对话中的资料。"
                    else "只按需读取回答所需的记录；新增范围可直接应用于当前对话。",
                    icon = Icons.Outlined.FolderOpen,
                    accent = pal.brandEmerald,
                    onClose = dismiss,
                )
                SheetGroupCard(contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            ASSISTANT_SCOPES.entries.forEach { (key, label) ->
                                val selected = key in picked
                                val chipSource = remember(key) { MutableInteractionSource() }
                                val chipFill = if (selected) pal.pillActiveFill else cs.onSurface.copy(alpha = if (dark) 0.08f else 0.045f)
                                val chipBorder = if (selected) pal.brandEmerald else cs.outlineVariant.copy(alpha = 0.55f)
                                Box(
                                    Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(pillShape)
                                        .semantics { this.selected = selected }
                                        .clickable(
                                            interactionSource = chipSource,
                                            indication = LocalIndication.current,
                                            role = Role.Checkbox,
                                        ) { picked = if (selected) picked - key else picked + key },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Row(
                                        Modifier
                                            .heightIn(min = 38.dp)
                                            .pressScale(chipSource, 0.94f)
                                            .clip(pillShape)
                                            .background(chipFill)
                                            .border(if (selected) 1.dp else 0.65.dp, chipBorder, pillShape)
                                            .padding(horizontal = 14.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        if (selected) {
                                            Icon(Icons.Default.Check, null, tint = pal.brandEmerald, modifier = Modifier.size(15.dp))
                                        }
                                        Text(
                                            label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (selected) pal.brandEmerald else cs.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                        RowDivider(startIndent = 0.dp)
                        Text(
                            "接收服务：${endpoint.ifBlank { "尚未配置" }}",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
                val applySource = remember { MutableInteractionSource() }
                Button(
                    onClick = {
                        val chosen = picked
                        runAfterHide {
                            onScopes(chosen)
                            scopeSheet = false
                        }
                    },
                    interactionSource = applySource,
                    shape = pillShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = pal.userBubbleStart,
                        contentColor = pal.userText,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .pressScale(applySource, 0.96f),
                ) {
                    Text("使用所选范围", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (timeMachineSheet) {
        TimeMachineSheet(
            checkpoints = state.checkpoints,
            busy = state.busy || state.applying.isNotEmpty(),
            hidden = hidden,
            onUndo = onUndoCheckpoint,
            onRedo = onRedoCheckpoint,
            onRollbackToBefore = onRollbackToBefore,
            onDismiss = { timeMachineSheet = false },
        )
    }

    if (controlSheet) {
        AgentControlSheet(
            autonomyMode = state.autonomyMode,
            thinkingDisplayMode = state.thinkingDisplayMode,
            webEnabled = state.webEnabled,
            networkEnabled = network,
            memories = state.memories,
            configured = configured,
            canConfigureAi = !state.busy && state.applying.isEmpty(),
            canExportCurrent = canExportCurrent,
            onMode = { onSetAutonomyMode(it); controlSheet = false },
            onThinkingDisplayMode = onSetThinkingDisplayMode,
            onWebToggle = onSetWebEnabled,
            onOpenMemorySheet = { memorySheet = true },
            onOpenAiConfig = onConfig,
            onExportCurrentHtml = { c?.let(onExportConversation) },
            onShareCurrentHtml = { c?.let(onShareConversation) },
            onDismiss = { controlSheet = false },
        )
    }

    if (memorySheet) {
        CoreMemorySheet(
            memories = state.memories,
            hidden = hidden,
            onAdd = onAddMemory,
            onDelete = onDeleteMemory,
            onDismiss = { memorySheet = false },
        )
    }

    if (contextSheet) {
        ContextUsageSheet(
            model = model,
            usage = contextUsage,
            canReset = state.loaded && !state.busy && state.applying.isEmpty() && messages.isNotEmpty(),
            onNewConversation = {
                contextSheet = false
                onNew()
            },
            onDismiss = { contextSheet = false },
        )
    }

    state.staleConflict?.let { conflict ->
        StaleConflictDialog(
            conflict = conflict,
            onSkipStale = { onResolveStaleConflict(RollbackPolicy.SKIP_STALE) },
            onForceAll = { onResolveStaleConflict(RollbackPolicy.FORCE_ALL) },
            onDismiss = onDismissStaleConflict,
        )
    }

    if (history) {
        GlassSheet(onDismissRequest = { history = false }, accent = pal.brandEmerald) {
            val dismiss = rememberSheetDismiss { history = false }
            val runAfterHide = rememberSheetAction { history = false }
            var query by remember { mutableStateOf("") }
            var showArchived by rememberSaveable { mutableStateOf(false) }
            var renaming by remember { mutableStateOf<Pair<String, String>?>(null) }
            val activeCount = remember(state.conversations) { state.conversations.count { !it.isArchived } }
            val archivedCount = remember(state.conversations) { state.conversations.count { it.isArchived } }
            Column(
                Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AnimatedContent(
                    targetState = renaming,
                    transitionSpec = {
                        (fadeIn(tween(Motion.SHORT)) togetherWith fadeOut(tween(120))) using
                            SizeTransform(clip = false) { _, _ -> Motion.soft() }
                    },
                    label = "historyMode",
                ) { activeRename ->
                    if (activeRename != null) {
                        val (renameId, currentTitle) = activeRename
                        var draft by remember(renameId) { mutableStateOf(currentTitle) }
                        val renameFocus = remember(renameId) { FocusRequester() }
                        DelayedFocusEffect(renameFocus)
                        val pillShape = RoundedCornerShape(50)
                        Column(
                            Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            SheetHeader(
                                title = "重命名对话",
                                subtitle = "修改本机对话显示标题",
                                icon = Icons.Outlined.Edit,
                                accent = pal.brandEmerald,
                                onClose = { renaming = null },
                            )
                            OutlinedTextField(
                                value = draft,
                                onValueChange = { draft = it.take(48) },
                                singleLine = true,
                                label = { Text("对话标题") },
                                shape = FieldShape,
                                colors = glassFieldColors(),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = {
                                    if (draft.isNotBlank()) {
                                        onRename(renameId, draft)
                                        renaming = null
                                    }
                                }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(renameFocus),
                            )
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val cancelSource = remember { MutableInteractionSource() }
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
                                        ) { renaming = null }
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
                                    onClick = { onRename(renameId, draft); renaming = null },
                                    enabled = draft.isNotBlank(),
                                    interactionSource = saveSource,
                                    shape = pillShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = pal.userBubbleStart,
                                        contentColor = pal.userText,
                                    ),
                                    modifier = Modifier
                                        .weight(1.15f)
                                        .heightIn(min = 48.dp)
                                        .pressScale(saveSource, 0.96f),
                                ) {
                                    Text("保存", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    } else {
                        Column(
                            Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SheetHeader(
                                title = "本机对话",
                                subtitle = "仅存本机 · 支持归档整理、恢复、删除与离线导出 HTML",
                                icon = Icons.Outlined.ChatBubbleOutline,
                                accent = pal.brandEmerald,
                                onClose = dismiss,
                            )
                            SegmentedControl(
                                options = listOf(false, true),
                                selected = showArchived,
                                label = { archived ->
                                    if (archived) "已归档 ($archivedCount)" else "对话 ($activeCount)"
                                },
                                onSelect = { showArchived = it },
                            )
                            val bucket = remember(state.conversations, showArchived) {
                                state.conversations.filter { it.isArchived == showArchived }
                            }
                            if (bucket.size > 3 || query.isNotBlank()) {
                                OutlinedTextField(
                                    value = query,
                                    onValueChange = { query = it },
                                    placeholder = { Text("搜索对话标题或内容…") },
                                    leadingIcon = { Icon(Icons.Outlined.Search, null, modifier = Modifier.size(18.dp)) },
                                    trailingIcon = if (query.isNotEmpty()) {
                                        {
                                            val clearSource = remember { MutableInteractionSource() }
                                            IconButton(
                                                onClick = { query = "" },
                                                interactionSource = clearSource,
                                                modifier = Modifier.size(48.dp).pressScale(clearSource, 0.92f),
                                            ) {
                                                Icon(Icons.Outlined.Close, "清空搜索", modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    } else null,
                                    singleLine = true,
                                    shape = FieldShape,
                                    colors = glassFieldColors(),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            val sorted = remember(bucket, showArchived, query, hidden) {
                                val q = query.trim()
                                bucket
                                    .sortedByDescending { if (showArchived) (it.archivedAt ?: it.updatedAt) else it.updatedAt }
                                    .filter { chat ->
                                        if (q.isEmpty()) true
                                        else if (hidden && "assets" in chat.scopes) false
                                        else chat.title.contains(q, ignoreCase = true) || chat.messages.any { it.text.contains(q, ignoreCase = true) }
                                    }
                            }
                            if (sorted.isEmpty()) {
                                SheetGroupCard(contentPadding = PaddingValues(vertical = 26.dp, horizontal = 16.dp)) {
                                    Column(
                                        Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            if (showArchived) Icons.Outlined.Inventory2 else Icons.Outlined.ChatBubbleOutline,
                                            null,
                                            tint = cs.onSurfaceVariant.copy(alpha = 0.48f),
                                            modifier = Modifier.size(28.dp),
                                        )
                                        Text(
                                            when {
                                                query.isNotBlank() -> "没有找到匹配的对话"
                                                showArchived -> "暂无已归档对话"
                                                else -> "暂无对话记录"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            color = cs.onSurfaceVariant,
                                        )
                                        if (showArchived && query.isBlank()) {
                                            Text(
                                                "将暂时不用但想留存的对话归档后，可随时在此恢复或删除",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = cs.onSurfaceVariant.copy(alpha = 0.78f),
                                            )
                                        }
                                    }
                                }
                            } else {
                                val canMutate = !state.busy && state.applying.isEmpty()
                                val histListState = rememberLazyListState()
                                LazyColumn(
                                    state = histListState,
                                    modifier = Modifier
                                        .heightIn(max = 436.dp)
                                        .scrollIndicator(histListState),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(sorted, key = { it.id }) { chat ->
                                        val isSensitive = hidden && "assets" in chat.scopes
                                        val title = if (isSensitive) "含资产资料的对话" else chat.title
                                        val active = chat.id == state.currentId
                                        val rowShape = RoundedCornerShape(16.dp)
                                        val rowSource = remember(chat.id) { MutableInteractionSource() }
                                        val badgeShape = RoundedCornerShape(8.dp)
                                        val ts = if (showArchived) (chat.archivedAt ?: chat.updatedAt) else chat.updatedAt
                                        val formatted = formatChatTime(ts)
                                        val scopeLabel = when {
                                            isSensitive -> "已隐藏资产范围"
                                            chat.scopes.isEmpty() -> "纯对话"
                                            chat.scopes.size == ASSISTANT_SCOPES.size -> "全部资料"
                                            else -> chat.scopes.mapNotNull { ASSISTANT_SCOPES[it] }.joinToString("·")
                                        }
                                        val metaLine = buildString {
                                            if (formatted.isNotEmpty()) {
                                                append(if (showArchived) "归档于 $formatted" else formatted)
                                                append(" · ")
                                            }
                                            append(scopeLabel)
                                        }
                                        Column(
                                            Modifier
                                                .fillMaxWidth()
                                                .animateItem(placementSpec = Motion.soft())
                                                .clip(rowShape)
                                                .background(if (active) pal.pillActiveFill else cs.onSurface.copy(alpha = if (dark) 0.055f else 0.035f))
                                                .border(
                                                    0.65.dp,
                                                    if (active) pal.pillActiveBorder else cs.outlineVariant.copy(alpha = 0.45f),
                                                    rowShape,
                                                ),
                                        ) {
                                            Row(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 50.dp)
                                                    .pressScale(rowSource, 0.99f)
                                                    .clickable(
                                                        enabled = canMutate,
                                                        interactionSource = rowSource,
                                                        indication = LocalIndication.current,
                                                    ) {
                                                        runAfterHide {
                                                            onSelect(chat.id)
                                                            history = false
                                                        }
                                                    }
                                                    .padding(start = 12.dp, end = 12.dp, top = 11.dp, bottom = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Box(
                                                    Modifier
                                                        .size(28.dp)
                                                        .clip(badgeShape)
                                                        .background(
                                                            if (active) pal.brandEmerald.copy(alpha = if (dark) 0.24f else 0.14f)
                                                            else cs.onSurface.copy(alpha = if (dark) 0.08f else 0.05f),
                                                        ),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        if (showArchived) Icons.Outlined.Inventory2 else Icons.Outlined.ChatBubbleOutline,
                                                        contentDescription = null,
                                                        tint = if (active) pal.brandEmerald else cs.onSurfaceVariant,
                                                        modifier = Modifier.size(15.dp),
                                                    )
                                                }
                                                Spacer(Modifier.width(10.dp))
                                                Text(
                                                    title,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                                    color = pal.replyText,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    "${chat.messages.size} 条",
                                                    style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                                    fontWeight = FontWeight.Medium,
                                                    color = if (active) pal.pillActiveText else cs.onSurfaceVariant,
                                                    maxLines = 1,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(50))
                                                        .background(cs.onSurface.copy(alpha = if (dark) 0.09f else 0.055f))
                                                        .padding(horizontal = 8.dp, vertical = 2.5.dp),
                                                )
                                            }
                                            RowDivider(startIndent = 12.dp)
                                            Row(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 12.dp, end = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    metaLine,
                                                    style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                                    color = cs.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    if (showArchived) {
                                                        HistoryRowIconAction(
                                                            icon = Icons.Outlined.Unarchive,
                                                            description = "恢复对话 $title",
                                                            tint = pal.brandEmerald,
                                                            enabled = canMutate,
                                                            onClick = { onUnarchive(chat.id) },
                                                        )
                                                        if (!isSensitive && chat.messages.isNotEmpty()) {
                                                            HistoryRowIconAction(
                                                                icon = Icons.Outlined.Download,
                                                                description = "导出对话 $title",
                                                                tint = cs.onSurfaceVariant,
                                                                enabled = canMutate,
                                                                onClick = {
                                                                    runAfterHide {
                                                                        onExportConversation(chat)
                                                                        history = false
                                                                    }
                                                                },
                                                            )
                                                        }
                                                    } else {
                                                        if (!isSensitive && chat.messages.isNotEmpty()) {
                                                            HistoryRowIconAction(
                                                                icon = Icons.Outlined.Download,
                                                                description = "导出对话 $title",
                                                                tint = cs.onSurfaceVariant,
                                                                enabled = canMutate,
                                                                onClick = {
                                                                    runAfterHide {
                                                                        onExportConversation(chat)
                                                                        history = false
                                                                    }
                                                                },
                                                            )
                                                        }
                                                        if (!isSensitive) {
                                                            HistoryRowIconAction(
                                                                icon = Icons.Outlined.Edit,
                                                                description = "重命名对话 $title",
                                                                tint = cs.onSurfaceVariant,
                                                                enabled = canMutate,
                                                                onClick = { renaming = chat.id to chat.title },
                                                            )
                                                        }
                                                        HistoryRowIconAction(
                                                            icon = Icons.Outlined.Archive,
                                                            description = "归档对话 $title",
                                                            tint = cs.onSurfaceVariant,
                                                            enabled = canMutate,
                                                            onClick = { onArchive(chat.id) },
                                                        )
                                                    }
                                                    Box(
                                                        Modifier
                                                            .padding(horizontal = 2.dp)
                                                            .width(0.75.dp)
                                                            .height(18.dp)
                                                            .background(cs.outlineVariant.copy(alpha = 0.48f)),
                                                    )
                                                    HistoryRowIconAction(
                                                        icon = Icons.Outlined.Delete,
                                                        description = "删除对话 $title",
                                                        tint = cs.error.copy(alpha = 0.88f),
                                                        enabled = canMutate,
                                                        onClick = { deleting = chat.id },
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
            }
        }
    }

    deleting?.let { id ->
        ConfirmDialog(
            "删除这段对话？",
            "仅删除本机问答历史，已保存的日记、待办、账单和笔记不会删除。",
            "删除对话",
            onConfirm = { onDelete(id); deleting = null },
            onDismiss = { deleting = null },
            destructive = true,
        )
    }

    replacingInput?.let { text ->
        ConfirmDialog(
            "替换输入框内容？",
            "输入框中已有未发送的文字，是否用这条历史提问替换？",
            "替换",
            onConfirm = {
                onPromptDraft(text)
                replacingInput = null
                runCatching { inputFocus.requestFocus() }
            },
            onDismiss = { replacingInput = null },
        )
    }
}

@Composable
private fun HistoryRowIconAction(
    icon: ImageVector,
    description: String,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = source,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = if (enabled) tint else tint.copy(alpha = 0.38f),
            modifier = Modifier
                .size(19.dp)
                .then(if (enabled) Modifier.pressScale(source, 0.90f) else Modifier),
        )
    }
}

/**
 * Isolated coroutine follower that keeps the bottom of the growing streaming message in view
 * without causing AssistantContent to recompose or spamming `scrollToItem(lastIndex, Int.MAX_VALUE / 2)`.
 */
@Composable
private fun StreamingAutoFollower(
    list: LazyListState,
    streamingFlow: StateFlow<StreamingOverlay?>,
    active: Boolean,
    lastIndex: Int,
    follow: MutableState<Boolean>,
    programmaticScroll: MutableState<Boolean>,
) {
    LaunchedEffect(active, lastIndex, streamingFlow) {
        if (!active || lastIndex < 0) return@LaunchedEffect
        // StateFlow is inherently conflated: collecting with a post-scroll delay throttles smoothly
        // (instead of collectLatest debounce, which would starve during continuous 80ms streaming).
        streamingFlow.collect { overlay ->
            if (overlay == null || !follow.value) return@collect
            // Wait one Compose frame so the newly emitted text finishes layout before measuring overflow.
            withFrameNanos {}
            if (!follow.value || !list.canScrollForward) return@collect
            val info = list.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()
            programmaticScroll.value = true
            try {
                if (lastVisible != null && lastVisible.index == lastIndex) {
                    val overflow = (lastVisible.offset + lastVisible.size) - info.viewportEndOffset + info.afterContentPadding
                    if (overflow > 0) list.scrollBy(overflow.toFloat())
                } else {
                    list.scrollToItem(lastIndex)
                }
            } finally {
                programmaticScroll.value = false
            }
            delay(84)
        }
    }
}

/**
 * Isolates live streaming StateFlow collection to the single active message row so
 * top bar, bottom bar, composer, and earlier messages undergo zero recompositions during streaming.
 */
@Composable
private fun StreamingAssistantMessageItem(
    message: AssistantMessage,
    streamingFlow: StateFlow<StreamingOverlay?>,
    fallbackProgress: String,
    thinkingDisplayMode: ThinkingDisplayMode,
    applying: Set<String>,
    hidden: Boolean,
    diaryEdits: Map<String, String> = emptyMap(),
    onSource: (AssistantSource) -> Unit,
    onApply: (String, DiaryProposal, String?) -> Unit,
    onEditDiaryDraft: (String, String, String) -> Unit = { _, _, _ -> },
    onReject: (String, DiaryProposal) -> Unit,
    onApplyAction: (String, AssistantActionProposal) -> Unit,
    onRejectAction: (String, AssistantActionProposal) -> Unit,
    onApplyBatch: (List<DiaryProposal>, List<AssistantActionProposal>) -> Unit,
    onRejectBatch: (List<DiaryProposal>, List<AssistantActionProposal>) -> Unit,
    onToggleTodo: (String) -> Unit,
    onUndoCheckpoint: (String) -> Unit,
    onRedoCheckpoint: (String) -> Unit,
    onUndoTurn: (String) -> Unit,
    onRetry: () -> Unit,
    onReusePrompt: (String) -> Unit,
    allowRetry: Boolean,
    canApply: Boolean,
) {
    val overlay by streamingFlow.collectAsStateWithLifecycle()
    val activeOverlay = overlay?.takeIf { it.messageId == message.id }
    val effectiveMessage = if (activeOverlay == null) {
        message
    } else {
        message.copy(
            text = activeOverlay.text,
            reasoning = activeOverlay.reasoning,
            steps = activeOverlay.steps,
        )
    }
    AssistantMessageCard(
        message = effectiveMessage,
        running = true,
        progress = activeOverlay?.progress?.ifBlank { fallbackProgress } ?: fallbackProgress,
        thinkingDisplayMode = thinkingDisplayMode,
        applying = applying,
        hidden = hidden,
        diaryEdits = diaryEdits,
        onSource = onSource,
        onApply = onApply,
        onEditDiaryDraft = onEditDiaryDraft,
        onReject = onReject,
        onApplyAction = onApplyAction,
        onRejectAction = onRejectAction,
        onApplyBatch = onApplyBatch,
        onRejectBatch = onRejectBatch,
        onToggleTodo = onToggleTodo,
        onUndoCheckpoint = onUndoCheckpoint,
        onRedoCheckpoint = onRedoCheckpoint,
        onUndoTurn = onUndoTurn,
        onRetry = onRetry,
        onReusePrompt = onReusePrompt,
        allowRetry = allowRetry,
        canApply = canApply,
    )
}

@Composable
private fun ComposerPill(
    enabled: Boolean,
    active: Boolean,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    val pal = assistantPalette
    val pillShape = RoundedCornerShape(50)
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(pillShape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = pillShape,
            color = if (active) pal.pillActiveFill else pal.pillFill,
            border = BorderStroke(0.75.dp, if (active) pal.pillActiveBorder else pal.pillBorder),
            modifier = Modifier
                .heightIn(min = 32.dp)
                .then(if (enabled) Modifier.pressScale(interactionSource, 0.96f) else Modifier),
        ) {
            Row(
                Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

@Composable
private fun ComposerIconPill(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val pal = assistantPalette
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = source,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = if (active) pal.pillActiveFill else pal.pillFill,
            border = BorderStroke(0.75.dp, if (active) pal.pillActiveBorder else pal.pillBorder),
            modifier = Modifier
                .size(32.dp)
                .then(if (enabled) Modifier.pressScale(source, 0.93f) else Modifier),
        ) {
            Box(contentAlignment = Alignment.Center) {
                val tint = if (active) pal.pillActiveText else pal.replyText
                Icon(
                    icon,
                    contentDescription = description,
                    tint = if (enabled) tint else pal.actionMuted.copy(alpha = 0.38f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun ComposerInlineAction(
    enabled: Boolean,
    active: Boolean,
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    val pal = assistantPalette
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = source,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .heightIn(min = 32.dp)
                .then(if (enabled) Modifier.pressScale(source, 0.95f) else Modifier)
                .clip(shape)
                .background(if (active) pal.pillActiveFill else Color.Transparent)
                .then(
                    if (active) Modifier.border(0.65.dp, pal.pillActiveBorder, shape)
                    else Modifier,
                )
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

private data class StarterPrompt(
    val icon: ImageVector,
    val title: String,
    val prompt: String,
    val directSend: Boolean,
    val requiresAssets: Boolean = false,
    val subtitle: String = "",
    val badgeBg: Color,
    val badgeFg: Color,
)


@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun AssistantMessageCard(
    message: AssistantMessage,
    running: Boolean,
    progress: String,
    thinkingDisplayMode: ThinkingDisplayMode,
    applying: Set<String>,
    hidden: Boolean,
    diaryEdits: Map<String, String> = emptyMap(),
    onSource: (AssistantSource) -> Unit,
    onApply: (String, DiaryProposal, String?) -> Unit,
    onEditDiaryDraft: (String, String, String) -> Unit = { _, _, _ -> },
    onReject: (String, DiaryProposal) -> Unit,
    onApplyAction: (String, AssistantActionProposal) -> Unit,
    onRejectAction: (String, AssistantActionProposal) -> Unit,
    onApplyBatch: (List<DiaryProposal>, List<AssistantActionProposal>) -> Unit,
    onRejectBatch: (List<DiaryProposal>, List<AssistantActionProposal>) -> Unit,
    onToggleTodo: (String) -> Unit,
    onUndoCheckpoint: (String) -> Unit,
    onRedoCheckpoint: (String) -> Unit,
    onUndoTurn: (String) -> Unit,
    onRetry: () -> Unit,
    onReusePrompt: (String) -> Unit,
    allowRetry: Boolean,
    canApply: Boolean,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val pal = assistantPalette
    val clipboard = LocalClipboardManager.current
    var sourceList by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<DiaryProposal?>(null) }
    var actionPreview by remember { mutableStateOf<AssistantActionProposal?>(null) }
    var copied by remember { mutableStateOf(false) }
    var userTraceExpanded by remember(message.id, thinkingDisplayMode) { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1600)
            copied = false
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (message.role == "user") {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Full 48×48dp touch targets beside the user bubble with airy 30dp visual chips
                Row(verticalAlignment = Alignment.CenterVertically) {
                    UserBubbleAction(
                        icon = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                        description = "复制提问",
                        tint = if (copied) pal.brandEmerald else pal.actionMuted.copy(alpha = 0.72f),
                        onClick = {
                            clipboard.setText(AnnotatedString(message.text))
                            copied = true
                        },
                    )
                    UserBubbleAction(
                        icon = Icons.Outlined.Edit,
                        description = "复用提问",
                        tint = pal.actionMuted.copy(alpha = 0.75f),
                        onClick = { onReusePrompt(message.text) },
                    )
                }
                Spacer(Modifier.width(2.dp))
                val bubbleShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp)
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .widthIn(max = 304.dp)
                        .shadow(4.dp, bubbleShape, ambientColor = pal.userBubbleEnd, spotColor = pal.userBubbleEnd)
                        .clip(bubbleShape)
                        .background(Brush.linearGradient(listOf(pal.userBubbleStart, pal.userBubbleEnd)))
                        .border(0.5.dp, pal.brandGold.copy(alpha = 0.22f), bubbleShape),
                ) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (message.attachmentLabels.isNotEmpty()) {
                            Text(
                                "📎 ${message.attachmentLabels.joinToString(" · ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = pal.userMeta,
                            )
                        }
                        SelectionContainer {
                            Text(
                                message.text,
                                style = MaterialTheme.typography.bodyLarge,
                                color = pal.userText,
                            )
                        }
                    }
                }
            }
        } else {
            // Assistant header with real 日盈 app icon avatar + live status badge
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GainBrandAvatar(size = 24.dp, cornerRadius = 7.dp)
                Text(
                    "日盈 AI",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = pal.brandEmerald,
                )
                if (running) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = pal.thinkingCard,
                        border = BorderStroke(0.5.dp, pal.thinkingBorder),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            CircularProgressIndicator(
                                Modifier.size(11.dp),
                                strokeWidth = 1.6.dp,
                                color = pal.thinkingAccent,
                            )
                            Text(
                                progress.ifBlank { "正在思考…" },
                                style = MaterialTheme.typography.labelSmall,
                                color = pal.thinkingAccent,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Distinct slate-indigo Thinking / Tool-Step block honoring FULL / COMPACT / OFF modes.
            // When OFF, hide all reasoning prose cleanly, while still surfacing any failed tool step warning.
            val hasTrace = message.reasoning.isNotBlank() || message.steps.isNotEmpty()
            val failedSteps = message.steps.filter { it.status == "error" }
            if (hasTrace && thinkingDisplayMode != ThinkingDisplayMode.OFF) {
                val defaultExpanded = when (thinkingDisplayMode) {
                    ThinkingDisplayMode.FULL -> running && message.text.isBlank()
                    ThinkingDisplayMode.COMPACT -> false
                    ThinkingDisplayMode.OFF -> false
                }
                val isTraceExpanded = userTraceExpanded ?: defaultExpanded
                TraceAccordion(
                    reasoning = message.reasoning,
                    steps = message.steps,
                    running = running,
                    compact = thinkingDisplayMode == ThinkingDisplayMode.COMPACT,
                    expanded = isTraceExpanded,
                    onToggle = { userTraceExpanded = !isTraceExpanded },
                )
            } else if (thinkingDisplayMode == ThinkingDisplayMode.OFF && failedSteps.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.errorContainer.copy(alpha = 0.55f),
                    border = BorderStroke(0.5.dp, cs.error.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Outlined.ErrorOutline, null, tint = cs.error, modifier = Modifier.size(15.dp))
                        Text(
                            "部分本地操作未成功：${failedSteps.joinToString("、") { it.label }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onErrorContainer,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Native Generative UI Cards emitted deterministically from local tools
            message.cards.forEach { card ->
                GenerativeCardView(
                    card = card,
                    hidden = hidden,
                    enabled = canApply,
                    onSource = onSource,
                    onToggleTodo = onToggleTodo,
                )
            }

            // Distinct elevated Model Reply card (crisp white in light mode / warm obsidian in dark mode)
            if (message.text.isNotBlank() || message.status == "interrupted" || message.status == "error") {
                Surface(
                    shape = RoundedCornerShape(topStart = 8.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
                    color = pal.replyCard,
                    border = BorderStroke(
                        0.75.dp,
                        if (message.status == "error") cs.error.copy(alpha = 0.4f) else pal.replyBorder,
                    ),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        Modifier.padding(horizontal = 15.dp, vertical = 13.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (message.text.isNotBlank()) {
                            AssistantMarkdown(message.text, streaming = running)
                        }
                        if (message.status == "interrupted") {
                            Text("已停止 · 此回答未完成", style = MaterialTheme.typography.labelMedium, color = pal.brandGold)
                        }
                        if (message.status == "error") {
                            Text("生成未完成，可以重试", style = MaterialTheme.typography.labelMedium, color = cs.error)
                        }
                    }
                }
            }

            // Executed write receipts with instant single & batch Undo / Redo!
            val proposalsById = remember(message.proposals) { message.proposals.associateBy { it.id } }
            val receiptProposalIds = remember(message.receipts) { message.receipts.mapNotNull { it.proposalId }.toSet() }
            if (message.receipts.isNotEmpty()) {
                ExecutionReceiptGroup(
                    receipts = message.receipts,
                    proposalsById = proposalsById,
                    turnId = message.turnId,
                    busy = !canApply || applying.isNotEmpty(),
                    hidden = hidden,
                    onUndo = onUndoCheckpoint,
                    onRedo = onRedoCheckpoint,
                    onUndoTurn = onUndoTurn,
                    onSource = onSource,
                    onPreviewDiary = { preview = it },
                )
            }

            val activeTurnReceipts = message.receipts.count { !it.reverted }
            if (!running) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (message.text.isNotBlank()) {
                        val copyBtnSource = remember { MutableInteractionSource() }
                        TextButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(message.text))
                                copied = true
                            },
                            interactionSource = copyBtnSource,
                            colors = ButtonDefaults.textButtonColors(contentColor = if (copied) pal.brandEmerald else pal.actionMuted),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 48.dp).pressScale(copyBtnSource, 0.95f),
                        ) {
                            Icon(if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (copied) "已复制" else "复制", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (message.sources.isNotEmpty()) {
                        val srcBtnSource = remember { MutableInteractionSource() }
                        TextButton(
                            onClick = { sourceList = !sourceList },
                            interactionSource = srcBtnSource,
                            colors = ButtonDefaults.textButtonColors(contentColor = pal.brandEmerald),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 48.dp).pressScale(srcBtnSource, 0.95f),
                        ) {
                            Text(
                                "查阅来源 · ${message.sources.size}",
                                style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                            )
                        }
                    }
                    // ExecutionReceiptGroup already surfaces a prominent「全部撤回」chip when 2+ receipts exist.
                    if (activeTurnReceipts >= 2 && message.receipts.size < 2 && !message.turnId.isNullOrBlank()) {
                        val undoTurnSource = remember { MutableInteractionSource() }
                        TextButton(
                            onClick = { onUndoTurn(message.turnId) },
                            enabled = canApply && applying.isEmpty(),
                            interactionSource = undoTurnSource,
                            colors = ButtonDefaults.textButtonColors(contentColor = pal.actionMuted),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 48.dp).pressScale(undoTurnSource, 0.95f),
                        ) {
                            Icon(Icons.Outlined.Undo, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "撤回本轮 ($activeTurnReceipts)",
                                style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                            )
                        }
                    }
                    if (allowRetry) {
                        val retrySource = remember { MutableInteractionSource() }
                        TextButton(
                            onClick = onRetry,
                            interactionSource = retrySource,
                            colors = ButtonDefaults.textButtonColors(contentColor = pal.actionMuted),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 48.dp).pressScale(retrySource, 0.95f),
                        ) {
                            Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (message.status == "complete") "重新生成" else "重试", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            // Notes are direct answers to search: show top 3 inline without opening the drawer;
            // smoothly animate any additional sources when "查阅来源 · N" is toggled.
            val inlineNotes = remember(message.sources) { message.sources.filter { it.kind == "note" }.take(3) }
            val inlineNoteKeys = remember(inlineNotes) { inlineNotes.map { it.kind to it.id }.toSet() }
            val extraSources = remember(message.sources, inlineNoteKeys) {
                message.sources.filter { (it.kind to it.id) !in inlineNoteKeys }
            }
            inlineNotes.forEach { source ->
                AssistantSourceCard(source = source, onClick = { onSource(source) })
            }
            AnimatedVisibility(
                visible = sourceList && extraSources.isNotEmpty(),
                enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    extraSources.forEach { source ->
                        AssistantSourceCard(source = source, onClick = { onSource(source) })
                    }
                }
            }

            // Unified single / batch approval cards covering both diary edits and structured actions.
            if (message.actions.isNotEmpty() || message.proposals.isNotEmpty()) {
                UnifiedProposalApprovalGroup(
                    diaries = message.proposals,
                    actions = message.actions,
                    states = message.actionStates,
                    receiptProposalIds = receiptProposalIds,
                    applying = applying,
                    canApply = canApply,
                    hidden = hidden,
                    diaryEdits = diaryEdits,
                    onConfirmDiary = { onApply(message.id, it, diaryEdits[it.id]) },
                    onRejectDiary = { onReject(message.id, it) },
                    onPreviewDiary = { preview = it },
                    onConfirmAction = { onApplyAction(message.id, it) },
                    onRejectAction = { onRejectAction(message.id, it) },
                    onPreviewAction = { actionPreview = it },
                    onConfirmBatch = onApplyBatch,
                    onRejectBatch = onRejectBatch,
                    onSource = onSource,
                )
            }
        }
    }

    actionPreview?.let { act ->
        val status = message.actionStates[act.id] ?: "expired"
        NoteProposalPreviewSheet(
            action = act,
            status = status,
            busy = !canApply || act.id in applying,
            onConfirm = { onApplyAction(message.id, act) },
            onDismiss = { actionPreview = null },
        )
    }

    preview?.let { proposal ->
        val status = message.actionStates[proposal.id] ?: "expired"
        val savedEdit = diaryEdits[proposal.id] ?: proposal.after
        var editMode by remember(proposal.id) { mutableStateOf(false) }
        var editedText by remember(proposal.id, proposal.after) { mutableStateOf(savedEdit) }
        LaunchedEffect(savedEdit) {
            if (!editMode && editedText != savedEdit) editedText = savedEdit
        }
        var previewCopied by remember(proposal.id) { mutableStateOf(false) }
        var confirmingPreview by remember(proposal.id) { mutableStateOf(false) }
        val confirmingGuard = remember(proposal.id) { booleanArrayOf(false) }
        LaunchedEffect(previewCopied) {
            if (previewCopied) {
                delay(1600)
                previewCopied = false
            }
        }
        val diff = remember(proposal.before, editedText) { computeLineDiff(proposal.before, editedText) }
        GlassSheet(onDismissRequest = { preview = null }, accent = pal.brandEmerald) {
            val dismiss = rememberSheetDismiss { preview = null }
            val runAfterHide = rememberSheetAction { preview = null }
            val pillShape = RoundedCornerShape(50)
            Column(
                Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SheetHeader(
                    title = "${proposal.date} 日记预览",
                    icon = Icons.Outlined.EditNote,
                    accent = pal.brandEmerald,
                    onClose = dismiss,
                    trailing = {
                        if (status == "pending") {
                            val toggleSource = remember { MutableInteractionSource() }
                            Box(
                                Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(pillShape)
                                    .semantics { this.selected = editMode }
                                    .clickable(
                                        interactionSource = toggleSource,
                                        indication = LocalIndication.current,
                                        role = Role.Button,
                                    ) { editMode = !editMode },
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(
                                    Modifier
                                        .heightIn(min = 34.dp)
                                        .pressScale(toggleSource, 0.94f)
                                        .clip(pillShape)
                                        .background(if (editMode) pal.pillActiveFill else cs.onSurface.copy(alpha = if (dark) 0.08f else 0.05f))
                                        .border(
                                            0.65.dp,
                                            if (editMode) pal.brandEmerald else cs.outlineVariant.copy(alpha = 0.55f),
                                            pillShape,
                                        )
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        if (editMode) "完成微调" else "微调正文",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (editMode) pal.brandEmerald else cs.onSurface,
                                    )
                                }
                            }
                        }
                    },
                )
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .heightIn(max = 460.dp)
                        .verticalScrollWithIndicator(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AnimatedContent(
                        targetState = editMode,
                        transitionSpec = {
                            (fadeIn(tween(Motion.SHORT)) togetherWith fadeOut(tween(120))) using
                                SizeTransform(clip = false) { _, _ -> Motion.soft() }
                        },
                        label = "diaryPreviewMode",
                    ) { isEditing ->
                        if (isEditing) {
                            val editFocus = remember(proposal.id) { FocusRequester() }
                            DelayedFocusEffect(editFocus)
                            OutlinedTextField(
                                value = editedText,
                                onValueChange = { next ->
                                    val bounded = next.take(30_000)
                                    editedText = bounded
                                    onEditDiaryDraft(proposal.id, proposal.after, bounded)
                                },
                                label = { Text("修改后的日记正文") },
                                minLines = 6,
                                maxLines = 14,
                                shape = FieldShape,
                                colors = glassFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(editFocus),
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (proposal.before.isNotBlank() && diff.any { it.kind != ' ' }) {
                                    Text("变更对比", color = cs.primary, style = MaterialTheme.typography.titleSmall)
                                    SheetGroupCard(contentPadding = PaddingValues(10.dp)) {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            diff.forEach { line ->
                                                val bg = when (line.kind) {
                                                    '+' -> cs.primary.copy(alpha = 0.12f)
                                                    '-' -> cs.error.copy(alpha = 0.10f)
                                                    else -> Color.Transparent
                                                }
                                                val fg = when (line.kind) {
                                                    '+' -> cs.primary
                                                    '-' -> cs.error
                                                    else -> cs.onSurfaceVariant
                                                }
                                                Text(
                                                    "${if (line.kind == ' ') "  " else "${line.kind} "}${line.text}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = fg,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(bg)
                                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                                Text("修改后", color = cs.primary, style = MaterialTheme.typography.titleSmall)
                                AssistantMarkdown(editedText)
                                RowDivider(startIndent = 0.dp)
                                Text("原文", style = MaterialTheme.typography.titleSmall)
                                SelectionContainer {
                                    Text(
                                        proposal.before.ifBlank { "这一天尚无正文" },
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                    }
                }
                Text(
                    "保存时会再次检查原文是否变化；已有原文保留在日记草稿中，且支持随时在时光机撤回。",
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.onSurfaceVariant,
                )
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val copySource = remember { MutableInteractionSource() }
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(editedText))
                            previewCopied = true
                        },
                        interactionSource = copySource,
                        modifier = Modifier.heightIn(min = 48.dp).pressScale(copySource, 0.95f),
                    ) { Text(if (previewCopied) "已复制正文" else "复制正文") }
                    if (status == "pending") {
                        val discardSource = remember { MutableInteractionSource() }
                        TextButton(
                            onClick = {
                                if (!confirmingGuard[0] && !confirmingPreview) {
                                    confirmingGuard[0] = true
                                    confirmingPreview = true
                                    runAfterHide {
                                        onReject(message.id, proposal)
                                        preview = null
                                    }
                                }
                            },
                            enabled = canApply && proposal.id !in applying && !confirmingPreview,
                            interactionSource = discardSource,
                            colors = ButtonDefaults.textButtonColors(contentColor = cs.onSurfaceVariant),
                            modifier = Modifier.heightIn(min = 48.dp).pressScale(discardSource, 0.95f),
                        ) { Text("放弃此修改") }
                        val saveSource = remember { MutableInteractionSource() }
                        Button(
                            onClick = {
                                if (!confirmingGuard[0] && !confirmingPreview) {
                                    confirmingGuard[0] = true
                                    confirmingPreview = true
                                    val overrideText = if (editedText != proposal.after) editedText else null
                                    runAfterHide {
                                        onApply(message.id, proposal, overrideText)
                                        preview = null
                                    }
                                }
                            },
                            enabled = canApply && proposal.id !in applying && editedText.isNotBlank() && !confirmingPreview,
                            interactionSource = saveSource,
                            shape = pillShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = pal.userBubbleStart,
                                contentColor = pal.userText,
                            ),
                            modifier = Modifier.heightIn(min = 48.dp).pressScale(saveSource, 0.96f),
                        ) {
                            Text("确认保存日记", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        val closePreviewSource = remember { MutableInteractionSource() }
                        TextButton(
                            onClick = dismiss,
                            interactionSource = closePreviewSource,
                            modifier = Modifier.heightIn(min = 48.dp).pressScale(closePreviewSource, 0.95f),
                        ) { Text("关闭预览") }
                    }
                }
            }
        }
    }
}

@Composable
private fun UserBubbleAction(
    icon: ImageVector,
    description: String,
    tint: Color,
    onClick: () -> Unit,
) {
    val pal = assistantPalette
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(28.dp)
                .pressScale(source, 0.90f)
                .clip(CircleShape)
                .background(pal.replyCard.copy(alpha = 0.72f))
                .border(0.5.dp, pal.replyBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = description,
                tint = tint,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun AssistantSourceCard(
    source: AssistantSource,
    onClick: () -> Unit,
) {
    val pal = assistantPalette
    val cardSource = remember(source.kind, source.id) { MutableInteractionSource() }
    val shape = RoundedCornerShape(14.dp)
    Surface(
        onClick = onClick,
        interactionSource = cardSource,
        shape = shape,
        color = pal.replyCard,
        border = BorderStroke(0.75.dp, pal.replyBorder),
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(cardSource, 0.985f),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(source.title, style = MaterialTheme.typography.titleSmall, color = pal.brandEmerald)
                if (source.excerpt.isNotBlank()) {
                    Text(
                        source.excerpt,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = pal.actionMuted,
                    )
                }
                Text(
                    "打开原记录",
                    style = MaterialTheme.typography.labelSmall,
                    color = pal.brandGold,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                null,
                tint = pal.actionMuted.copy(alpha = 0.55f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun TraceAccordion(
    reasoning: String,
    steps: List<AssistantToolStep>,
    running: Boolean,
    compact: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val pal = assistantPalette
    val summary = buildString {
        if (steps.isNotEmpty()) append("已执行 ${steps.size} 步本地操作")
        if (steps.isNotEmpty() && reasoning.isNotBlank()) append(" · ")
        if (reasoning.isNotBlank()) append(if (running) "正在深度思考" else "已深度思考")
    }
    val compactPreview = if (compact && !expanded && reasoning.isNotBlank()) {
        reasoning.trim().lineSequence().lastOrNull { it.isNotBlank() }?.take(38).orEmpty()
    } else ""
    val chevronAngle by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = Motion.snappy(),
        label = "traceChevron",
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = pal.thinkingCard,
        border = BorderStroke(0.75.dp, pal.thinkingBorder),
        modifier = Modifier.fillMaxWidth().testTag("assistant-thinking-card"),
    ) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            // Left accent bar visually distinguishes Thinking / Process from Model Reply
            Box(
                Modifier
                    .width(3.5.dp)
                    .fillMaxHeight()
                    .background(pal.thinkingAccent),
            )
            Column(Modifier.weight(1f)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(if (expanded) pal.thinkingHeader.copy(alpha = 0.65f) else Color.Transparent)
                        .clickable(onClick = onToggle)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Icon(Icons.Outlined.Psychology, null, tint = pal.thinkingAccent, modifier = Modifier.size(16.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            summary,
                            style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                            fontWeight = FontWeight.SemiBold,
                            color = pal.thinkingAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (compactPreview.isNotBlank()) {
                            Text(
                                compactPreview,
                                style = MaterialTheme.typography.labelSmall,
                                color = pal.thinkingMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Icon(
                        Icons.Outlined.ExpandMore,
                        contentDescription = if (expanded) "收起过程" else "展开过程",
                        tint = pal.thinkingMuted,
                        modifier = Modifier
                            .size(17.dp)
                            .rotate(chevronAngle),
                    )
                }
                AnimatedVisibility(
                    visible = expanded,
                    enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                    exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                ) {
                    Column(
                        Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        steps.forEach { step ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                when (step.status) {
                                    "running" -> CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp, color = pal.thinkingAccent)
                                    "error" -> Icon(Icons.Outlined.ErrorOutline, null, tint = cs.error, modifier = Modifier.size(14.dp))
                                    else -> Icon(Icons.Outlined.CheckCircleOutline, null, tint = pal.brandEmerald, modifier = Modifier.size(14.dp))
                                }
                                Text(step.label, style = MaterialTheme.typography.labelMedium, color = pal.thinkingText, fontWeight = FontWeight.Medium)
                                val meta = listOfNotNull(
                                    step.detail.takeIf { it.isNotBlank() },
                                    step.resultSummary.takeIf { it.isNotBlank() },
                                ).joinToString(" · ")
                                if (meta.isNotBlank()) {
                                    Text(
                                        meta,
                                        style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                        color = pal.thinkingMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                } else {
                                    Spacer(Modifier.weight(1f))
                                }
                                if (step.durationMs > 0L) {
                                    Text(
                                        if (step.durationMs < 1000) "${step.durationMs}ms" else "${"%.1f".format(step.durationMs / 1000.0)}s",
                                        style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                        color = pal.thinkingMuted.copy(alpha = 0.85f),
                                    )
                                }
                            }
                        }
                        if (reasoning.isNotBlank()) {
                            if (steps.isNotEmpty()) HorizontalDivider(thickness = 0.5.dp, color = pal.thinkingBorder)
                            Text(
                                reasoning.trim(),
                                style = MaterialTheme.typography.bodySmall,
                                color = pal.thinkingText,
                                lineHeight = 20.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContextUsagePill(
    usage: ContextUsage,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val pal = assistantPalette
    val tone = when (usage.level) {
        ContextUsageLevel.HEALTHY -> pal.brandEmerald
        ContextUsageLevel.ELEVATED -> pal.brandGold
        ContextUsageLevel.HIGH -> cs.error
    }
    val animatedRatio by animateFloatAsState(
        targetValue = usage.ratio.coerceIn(0f, 1f),
        animationSpec = tween(260),
        label = "contextRatio",
    )
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    val bg = when (usage.level) {
        ContextUsageLevel.HEALTHY -> pal.pillFill
        ContextUsageLevel.ELEVATED -> pal.brandGold.copy(alpha = 0.12f)
        ContextUsageLevel.HIGH -> cs.errorContainer.copy(alpha = 0.72f)
    }
    val borderColor = when (usage.level) {
        ContextUsageLevel.HEALTHY -> pal.pillBorder
        ContextUsageLevel.ELEVATED -> pal.brandGold.copy(alpha = 0.42f)
        ContextUsageLevel.HIGH -> cs.error.copy(alpha = 0.45f)
    }
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("assistant-context-usage")
            .clip(shape)
            .clickable(
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = "上下文占用 ${usage.shortLabel}" },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .height(30.dp)
                .pressScale(source, 0.94f)
                .clip(shape)
                .background(bg)
                .border(0.65.dp, borderColor, shape)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Canvas(Modifier.size(13.dp)) {
                val strokePx = 2.dp.toPx()
                val inset = strokePx / 2f
                val arcSize = androidx.compose.ui.geometry.Size(size.width - strokePx, size.height - strokePx)
                drawArc(
                    color = tone.copy(alpha = 0.18f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
                val sweep = if (usage.usedTokens > 0) (animatedRatio * 360f).coerceAtLeast(14f) else 0f
                if (sweep > 0f) {
                    drawArc(
                        color = tone,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                }
            }
            Text(
                text = usage.shortLabel,
                style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                fontWeight = FontWeight.SemiBold,
                color = if (usage.level == ContextUsageLevel.HEALTHY) pal.actionMuted else tone,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContextUsageSheet(
    model: String,
    usage: ContextUsage,
    canReset: Boolean,
    onNewConversation: () -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val pal = assistantPalette
    val tone = when (usage.level) {
        ContextUsageLevel.HEALTHY -> pal.brandEmerald
        ContextUsageLevel.ELEVATED -> pal.brandGold
        ContextUsageLevel.HIGH -> cs.error
    }
    val statusText = when (usage.level) {
        ContextUsageLevel.HEALTHY -> "上下文空间充裕，可继续深入多轮对话"
        ContextUsageLevel.ELEVATED -> "上下文占用偏高，建议适时开启新对话保持响应精准"
        ContextUsageLevel.HIGH -> "接近模型上下文上限，建议开启新对话释放空间"
    }
    GlassSheet(onDismissRequest = onDismiss, accent = tone) {
        val dismiss = rememberSheetDismiss(onDismiss)
        val runAfterHide = rememberSheetAction(onDismiss)
        val targetFill = if (usage.usedTokens > 0) usage.ratio.coerceIn(0.02f, 1f) else 0f
        val animatedFill by animateFloatAsState(
            targetValue = targetFill,
            animationSpec = Motion.soft(),
            label = "contextSheetBar",
        )
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScrollWithIndicator(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = "模型上下文占用",
                subtitle = "${model.ifBlank { "默认模型" }} · 窗口 ${AssistantContextMeter.formatTokens(usage.windowTokens)} tokens",
                icon = Icons.Outlined.DataUsage,
                accent = tone,
                onClose = dismiss,
                trailing = {
                    Text(
                        if (usage.exact) "服务端实测" else "本地估算",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = tone,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(tone.copy(alpha = 0.12f))
                            .border(0.65.dp, tone.copy(alpha = 0.28f), RoundedCornerShape(50))
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                },
            )
            val cardShape = RoundedCornerShape(18.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(tone.copy(alpha = 0.08f))
                    .border(0.75.dp, tone.copy(alpha = 0.24f), cardShape)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Text(
                        usage.shortLabel,
                        style = MaterialTheme.typography.headlineMedium.merge(NumberStyle),
                        fontWeight = FontWeight.Bold,
                        color = tone,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${AssistantContextMeter.formatTokens(usage.usedTokens)} / ${AssistantContextMeter.formatTokens(usage.windowTokens)} tokens",
                        style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                val barShape = RoundedCornerShape(50)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(barShape)
                        .background(tone.copy(alpha = 0.16f)),
                ) {
                    if (animatedFill > 0f) {
                        Box(
                            Modifier
                                .fillMaxWidth(animatedFill)
                                .fillMaxHeight()
                                .clip(barShape)
                                .background(tone),
                        )
                    }
                }
                Text(statusText, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            SheetGroupCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ContextMetricRow("有效历史消息", "${usage.activeMessages} / ${usage.maxCarriedMessages} 条")
                    RowDivider(startIndent = 0.dp)
                    ContextMetricRow("当前输入草稿", if (usage.draftTokens > 0) "约 ${AssistantContextMeter.formatTokens(usage.draftTokens)} tokens" else "0")
                    if (usage.attachmentCount > 0) {
                        RowDivider(startIndent = 0.dp)
                        ContextMetricRow("待发送图片", "${usage.attachmentCount} 张")
                    }
                }
            }
            if (canReset) {
                val resetSource = remember { MutableInteractionSource() }
                Button(
                    onClick = { runAfterHide { onNewConversation() } },
                    interactionSource = resetSource,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = pal.userBubbleStart,
                        contentColor = pal.userText,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .pressScale(resetSource, 0.96f),
                ) {
                    Text("开启新对话，释放上下文", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ContextMetricRow(label: String, value: String) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.labelMedium.merge(NumberStyle), fontWeight = FontWeight.SemiBold, color = cs.onSurface)
    }
}

private fun formatChatTime(epochMillis: Long): String {
    if (epochMillis <= 0L) return ""
    val now = AppClock.millis()
    val diffSec = ((now - epochMillis) / 1000L).coerceAtLeast(0L)
    if (diffSec < 60L) return "刚刚"
    val zone = AppClock.clock.zone
    val dt = Instant.ofEpochMilli(epochMillis).atZone(zone)
    val today = AppClock.today()
    return when (dt.toLocalDate()) {
        today -> dt.format(DateTimeFormatter.ofPattern("HH:mm"))
        today.minusDays(1) -> "昨天 " + dt.format(DateTimeFormatter.ofPattern("HH:mm"))
        else -> dt.format(DateTimeFormatter.ofPattern("MM-dd"))
    }
}

private data class AtMentionSpan(
    val atIndex: Int,
    val tokenEnd: Int,
    val query: String,
)

/**
 * Finds an active `@query` mention around [cursorPos].
 * Only triggers when `@` sits at start-of-line or immediately after whitespace or punctuation
 * (excluding `.` and `_`, so email addresses like `foo@gmail.com` never trigger the mention tray).
 */
private fun detectAtMentionSpan(text: String, cursorPos: Int): AtMentionSpan? {
    if (text.isEmpty() || cursorPos <= 0 || cursorPos > text.length) return null
    val before = text.substring(0, cursorPos)
    val atIdx = before.lastIndexOf('@')
    if (atIdx < 0) return null
    if (!isAtTriggerBoundary(text, atIdx)) return null
    val query = text.substring(atIdx + 1, cursorPos)
    if (query.length > 16 || query.any { it.isWhitespace() }) return null
    var tokenEnd = cursorPos
    while (tokenEnd < text.length && !text[tokenEnd].isWhitespace()) {
        tokenEnd++
    }
    return AtMentionSpan(atIndex = atIdx, tokenEnd = tokenEnd, query = query)
}

private fun isAtTriggerBoundary(text: String, atIdx: Int): Boolean {
    if (atIdx <= 0) return true
    val prev = text[atIdx - 1]
    if (prev.isWhitespace()) return true
    if (prev == '.' || prev == '_' || prev == '@') return false
    val type = Character.getType(prev)
    return type == Character.CONNECTOR_PUNCTUATION.toInt() ||
        type == Character.DASH_PUNCTUATION.toInt() ||
        type == Character.START_PUNCTUATION.toInt() ||
        type == Character.END_PUNCTUATION.toInt() ||
        type == Character.INITIAL_QUOTE_PUNCTUATION.toInt() ||
        type == Character.FINAL_QUOTE_PUNCTUATION.toInt() ||
        type == Character.OTHER_PUNCTUATION.toInt()
}
