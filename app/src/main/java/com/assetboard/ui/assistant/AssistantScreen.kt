package com.assetboard.ui.assistant

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.password
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.assetboard.data.ai.AssistantMessage
import com.assetboard.domain.AppClock
import com.assetboard.domain.AssistantActionProposal
import com.assetboard.domain.AssistantSource
import com.assetboard.domain.AssistantToolStep
import com.assetboard.domain.DiaryProposal
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.TabPageBottomInset
import com.assetboard.ui.components.*
import com.assetboard.ui.theme.AppTheme
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.format.DateTimeFormatter

@Composable
fun AssistantScreen(onOpenSource: (AssistantSource) -> Unit, onEditingChange: (Boolean) -> Unit = {}) {
    val container = LocalContainer.current
    // Key by profile id: AppNav's key(restoreGeneration) already rebuilds Shell and ViewModels on
    // full restores and remote sync commits, avoiding synchronous epochNow() reads during composition.
    val vm: AssistantViewModel = viewModel(key = "assistant-${container.profile.id}") { AssistantViewModel(container) }
    val state by vm.state.collectAsStateWithLifecycle()
    val model by container.settings.aiModel.collectAsStateWithLifecycle()
    val base by container.settings.aiBaseUrl.collectAsStateWithLifecycle()
    val apiKey by container.settings.aiApiKey.collectAsStateWithLifecycle()
    val network by container.settings.networkEnabled.collectAsStateWithLifecycle()
    val hidden by container.settings.hideAmounts.collectAsStateWithLifecycle()
    var config by rememberSaveable { mutableStateOf(false) }
    var pendingSend by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDropAssets by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val focus = LocalFocusManager.current
    LaunchedEffect(vm) { vm.notices.collect { snackbar.showSnackbar(it) } }
    DisposableEffect(Unit) { onDispose { onEditingChange(false) } }

    fun dispatchSend(text: String = state.input, dropAssetsIfEmpty: Boolean = false) {
        val clean = text.trim()
        if (clean.isBlank()) return
        if (apiKey.isBlank()) {
            focus.clearFocus()
            pendingSend = clean
            pendingDropAssets = dropAssetsIfEmpty
            config = true
        } else if (dropAssetsIfEmpty) {
            vm.sendWithoutAssets(clean)
        } else {
            vm.send(clean)
        }
    }

    AssistantContent(
        state = state,
        model = model,
        endpoint = runCatching { java.net.URI(base).host }.getOrNull().orEmpty(),
        configured = apiKey.isNotBlank(),
        network = network,
        hidden = hidden,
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
        onDelete = vm::deleteConversation,
        onScopes = vm::scopes,
        onConfig = { config = true },
        onEditingChange = onEditingChange,
        onSource = { vm.openSource(it, onOpenSource) },
        onApply = vm::apply,
        onReject = vm::reject,
        onApplyAction = vm::applyAction,
        onRejectAction = vm::rejectAction,
        onRetryStorage = vm::retryStorage,
        snackbar = snackbar,
    )
    if (config) {
        AiConfigSheet(
            onDismiss = { config = false; pendingSend = null; pendingDropAssets = false },
            onSaved = {
                config = false
                val queued = pendingSend
                val dropAssets = pendingDropAssets
                pendingSend = null
                pendingDropAssets = false
                if (!queued.isNullOrBlank() && container.settings.aiApiKey.value.isNotBlank()) {
                    if (dropAssets) vm.sendWithoutAssets(queued) else vm.send(queued)
                }
            },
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
    onDelete: (String) -> Unit = {},
    onScopes: (Set<String>) -> Unit = {},
    onConfig: () -> Unit = {},
    onEditingChange: (Boolean) -> Unit = {},
    onSource: (AssistantSource) -> Unit = {},
    onApply: (String, DiaryProposal, String?) -> Unit = { _, _, _ -> },
    onReject: (String, DiaryProposal) -> Unit = { _, _ -> },
    onApplyAction: (String, AssistantActionProposal) -> Unit = { _, _ -> },
    onRejectAction: (String, AssistantActionProposal) -> Unit = { _, _ -> },
    onRetryStorage: () -> Unit = {},
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    val cs = MaterialTheme.colorScheme
    val c = state.current
    val messages = c?.messages.orEmpty()
    val scopes = c?.scopes.orEmpty()
    val list = rememberLazyListState()
    val inputFocus = remember { FocusRequester() }
    var history by rememberSaveable { mutableStateOf(false) }
    var scopeSheet by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<String?>(null) }
    var replacingInput by remember { mutableStateOf<String?>(null) }
    val imeVisible = WindowInsets.isImeVisible
    // Only conceal existing conversations that include asset scope; never lock out a fresh empty chat.
    val concealed = hidden && "assets" in scopes && messages.isNotEmpty()
    val emptyAssetHidden = hidden && "assets" in scopes && messages.isEmpty()
    val canSendNow = state.loaded && state.input.isNotBlank() && state.applying.isEmpty() && network && !emptyAssetHidden

    // Follow incoming output only while the reader is already at the bottom.
    val follow = remember { mutableStateOf(true) }
    LaunchedEffect(list) {
        snapshotFlow { list.isScrollInProgress to list.canScrollForward }.collect { (scrolling, more) ->
            if (scrolling) follow.value = !more
        }
    }
    LaunchedEffect(c?.id) { follow.value = true; if (messages.isNotEmpty()) list.scrollToItem(messages.lastIndex) }
    LaunchedEffect(messages.size) {
        if (messages.lastOrNull()?.status == "streaming") {
            follow.value = true
            list.scrollToItem(messages.lastIndex)
        }
    }
    LaunchedEffect(messages.size, messages.lastOrNull()?.text?.length, messages.lastOrNull()?.reasoning?.length, state.progress) {
        if (follow.value && messages.isNotEmpty()) list.scrollToItem(messages.lastIndex, Int.MAX_VALUE / 2)
    }

    AmbientPage(Modifier.fillMaxSize()) {
        val style = glass
        Scaffold(
            modifier = Modifier.fillMaxSize().imePadding(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            topBar = {
                TabHeader("日盈 AI", model.ifBlank { "你的生活助手" }, actions = {
                    HeaderAction(Icons.Outlined.History, "对话历史", { history = true }, enabled = state.loaded)
                    HeaderAction(Icons.Outlined.Add, "新对话", onNew, enabled = state.loaded && !state.busy && state.applying.isEmpty())
                    HeaderAction(Icons.Outlined.Tune, "AI 配置", onConfig, enabled = !state.busy && state.applying.isEmpty())
                })
            },
            snackbarHost = { GlassSnackbarHost(snackbar) },
            bottomBar = {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.35f to cs.background.copy(alpha = 0.54f),
                                1f to cs.background.copy(alpha = 0.88f),
                            ),
                        )
                        .padding(horizontal = 16.dp)
                        .padding(top = 4.dp, bottom = if (imeVisible) 8.dp else TabPageBottomInset),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val scopeSource = remember { MutableInteractionSource() }
                    val scopeEnabled = !state.busy && state.applying.isEmpty()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Box(
                            Modifier
                                .heightIn(min = 38.dp)
                                .clickable(
                                    enabled = scopeEnabled,
                                    role = Role.Button,
                                    interactionSource = scopeSource,
                                    indication = null,
                                ) { scopeSheet = true },
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Row(
                                Modifier
                                    .heightIn(min = 30.dp)
                                    .pressScale(scopeSource, 0.97f)
                                    .glassControlSurface(RoundedCornerShape(50), style)
                                    .clip(RoundedCornerShape(50))
                                    .padding(horizontal = 11.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Outlined.FolderOpen,
                                    null,
                                    tint = if (scopeEnabled) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    "资料范围 · " + (scopes.mapNotNull { ASSISTANT_SCOPES[it] }.joinToString("、").ifEmpty { "不读取本地资料" }),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (scopeEnabled) cs.onSurface else cs.onSurfaceVariant.copy(alpha = 0.55f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = state.input,
                            onValueChange = onInput,
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(inputFocus)
                                .testTag("assistant-input")
                                .semantics { if (concealed) password() }
                                .onFocusChanged { onEditingChange(it.isFocused) },
                            placeholder = { Text("问问资产、待办或记一笔…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            maxLines = 5,
                            shape = RoundedCornerShape(22.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = {
                                if (!state.busy && canSendNow) {
                                    onSend()
                                }
                            }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = style.floatFill,
                                unfocusedContainerColor = style.floatFill,
                                disabledContainerColor = style.floatFill,
                                errorContainerColor = style.floatFill,
                                unfocusedBorderColor = style.cardOutline,
                                disabledBorderColor = cs.outlineVariant,
                                focusedBorderColor = cs.primary,
                            ),
                            enabled = state.loaded,
                            visualTransformation = if (concealed) PasswordVisualTransformation() else VisualTransformation.None,
                        )
                        if (state.busy) {
                            val stopSource = remember { MutableInteractionSource() }
                            FilledTonalIconButton(
                                onClick = onCancel,
                                interactionSource = stopSource,
                                colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = cs.errorContainer, contentColor = cs.error),
                                modifier = Modifier.padding(bottom = 4.dp).size(48.dp).pressScale(stopSource, 0.93f),
                            ) {
                                Icon(Icons.Outlined.StopCircle, "停止生成")
                            }
                        } else {
                            val sendSource = remember { MutableInteractionSource() }
                            FilledIconButton(
                                onClick = onSend,
                                interactionSource = sendSource,
                                enabled = canSendNow,
                                modifier = Modifier.padding(bottom = 4.dp).size(48.dp).pressScale(sendSource, 0.93f),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, "发送")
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
            Column(Modifier.fillMaxSize().padding(padding)) {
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
                        TextButton(onClick = onRetryStorage) { Text("重试保存") }
                    }
                }
                when {
                    !state.loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    concealed -> Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionCard(contentPadding = PaddingValues(20.dp)) {
                            Icon(Icons.Outlined.VisibilityOff, null, tint = cs.primary, modifier = Modifier.size(26.dp))
                            Spacer(Modifier.height(10.dp))
                            Text("含资产资料的对话已隐藏", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            Text("跟随资产页的金额隐藏设置。显示对话会同时显示资产金额，或可开一个不含资产的新对话。", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                            Spacer(Modifier.height(10.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onNewNonAsset, shape = RoundedCornerShape(50)) { Text("不含资产新对话") }
                                TextButton(onClick = onReveal) { Text("显示对话和金额") }
                            }
                        }
                    }
                    messages.isEmpty() -> Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Column(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                Modifier
                                    .size(46.dp)
                                    .glassControlSurface(RoundedCornerShape(14.dp), style),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Outlined.AutoAwesome, null, tint = cs.primary, modifier = Modifier.size(23.dp))
                            }
                            Text("让记录，帮你想清下一步", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                            Text("分析资产与支出、安排待办、总结周报、写日记，也能直接起草记账与待办。", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                        }
                        if (emptyAssetHidden) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = cs.secondaryContainer.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Outlined.VisibilityOff, null, tint = cs.primary, modifier = Modifier.size(16.dp))
                                    Text("已开启隐藏金额", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                                    TextButton(
                                        onClick = { onScopes(scopes - "assets") },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    ) { Text("切至非资产", style = MaterialTheme.typography.labelMedium) }
                                    TextButton(
                                        onClick = onReveal,
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    ) { Text("显示金额", style = MaterialTheme.typography.labelMedium) }
                                }
                            }
                        }
                        val prompts: List<StarterPrompt> = listOf(
                            StarterPrompt(Icons.Outlined.AccountBalanceWallet, "看懂我的资产与近期支出", "请结合我的资产结构和最近 30 天的账单收支，给出清晰概览和实用建议。", directSend = true, requiresAssets = true),
                            StarterPrompt(Icons.Outlined.TaskAlt, "安排今天的待办优先级", "请查看我的未完成待办，结合截止日期、计划日期和重要标记，建议今天先做什么。", directSend = true),
                            StarterPrompt(Icons.Outlined.EditNote, "帮我写今天的日记", "请结合今天的日记原文、心情、打卡、待办与记录，帮我整理或生成今天的日记预览。", directSend = true),
                            StarterPrompt(Icons.Outlined.DateRange, "总结最近一周的状态", "请回顾我最近 7 天的日记、打卡、健康与周复盘，帮我总结这一周的亮点与下周建议。", directSend = true),
                            StarterPrompt(Icons.Outlined.AutoStories, "找一篇笔记", "帮我找关于 ", directSend = false),
                        )
                        SectionCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                            prompts.forEachIndexed { idx, item ->
                                if (idx > 0) RowDivider(startIndent = 52.dp)
                                val rowSource = remember { MutableInteractionSource() }
                                val itemEnabled = state.loaded && network && !(emptyAssetHidden && item.requiresAssets)
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable(
                                            enabled = itemEnabled,
                                            interactionSource = rowSource,
                                            indication = androidx.compose.foundation.LocalIndication.current,
                                        ) {
                                            if (item.directSend) {
                                                onQuickSend(item.prompt, emptyAssetHidden && !item.requiresAssets)
                                            } else {
                                                if (emptyAssetHidden && !item.requiresAssets) onScopes(scopes - "assets")
                                                onPromptDraft(item.prompt)
                                                runCatching { inputFocus.requestFocus() }
                                            }
                                        }
                                        .heightIn(min = 50.dp)
                                        .padding(horizontal = 16.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(item.icon, null, tint = if (itemEnabled) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.4f), modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(14.dp))
                                    Text(
                                        item.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = if (itemEnabled) cs.onSurface else cs.onSurfaceVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.weight(1f),
                                    )
                                    Icon(
                                        if (item.directSend) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.Outlined.NorthWest,
                                        null,
                                        tint = cs.onSurfaceVariant.copy(alpha = if (itemEnabled) 0.55f else 0.3f),
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                            }
                        }
                        if (!configured) {
                            TextButton(onClick = onConfig) { Text("配置 AI · 复用日记和笔记的设置") }
                        }
                        Text(
                            "发送时，问题与按需读取的所选资料会交给 ${endpoint.ifBlank { "已配置的 AI 服务" }}。所有写入修改均须你点击确认；对话仅保存在本机。",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                    else -> LazyColumn(
                        state = list,
                        modifier = Modifier.weight(1f).fillMaxWidth().testTag("assistant-messages"),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        items(messages, key = { it.id }) { message ->
                            val isLast = message.id == messages.lastOrNull()?.id
                            val hasApplied = message.actionStates.values.any { it == "applied" }
                            AssistantMessageCard(
                                message = message,
                                running = state.busy && message.status == "streaming",
                                progress = state.progress,
                                applying = state.applying,
                                onSource = onSource,
                                onApply = onApply,
                                onReject = onReject,
                                onApplyAction = onApplyAction,
                                onRejectAction = onRejectAction,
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

    if (scopeSheet) GlassSheet(onDismissRequest = { scopeSheet = false }) {
        var picked by remember { mutableStateOf(scopes) }
        val willNarrow = messages.isNotEmpty() && scopes.any { it !in picked }
        Column(Modifier.navigationBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("允许查阅的资料", style = MaterialTheme.typography.titleLarge)
            Text(
                if (willNarrow) "移除已开启的资料范围会开启新对话，避免继续发送旧对话中的资料。"
                else "只按需读取回答所需的记录；新增范围可直接应用于当前对话。",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ASSISTANT_SCOPES.forEach { (key, label) ->
                    FilterChip(
                        selected = key in picked,
                        onClick = { picked = if (key in picked) picked - key else picked + key },
                        label = { Text(label) },
                    )
                }
            }
            Text("接收服务：${endpoint.ifBlank { "尚未配置" }}", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            Button(
                onClick = { onScopes(picked); scopeSheet = false },
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("使用所选范围") }
        }
    }

    if (history) GlassSheet(onDismissRequest = { history = false }) {
        var query by remember { mutableStateOf("") }
        var renaming by remember { mutableStateOf<Pair<String, String>?>(null) }
        Column(Modifier.imePadding().navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val activeRename = renaming
            if (activeRename != null) {
                val (renameId, currentTitle) = activeRename
                var draft by remember(renameId) { mutableStateOf(currentTitle) }
                Text("重命名对话", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(48) },
                    singleLine = true,
                    label = { Text("对话标题") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { renaming = null }) { Text("取消") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onRename(renameId, draft); renaming = null },
                        enabled = draft.isNotBlank(),
                        shape = RoundedCornerShape(50),
                    ) { Text("保存") }
                }
            } else {
                Text("本机对话", style = MaterialTheme.typography.titleLarge)
                Text("最近 20 个对话 · 每个保留最近 60 条消息 · 不随账号同步", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                if (state.conversations.size > 3) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("搜索对话标题或内容…") },
                        leadingIcon = { Icon(Icons.Outlined.Search, null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                val sorted = remember(state.conversations, query, hidden) {
                    val q = query.trim()
                    state.conversations
                        .sortedByDescending { it.updatedAt }
                        .filter { chat ->
                            if (q.isEmpty()) true
                            else if (hidden && "assets" in chat.scopes) false
                            else chat.title.contains(q, ignoreCase = true) || chat.messages.any { it.text.contains(q, ignoreCase = true) }
                        }
                }
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(sorted, key = { it.id }) { chat ->
                        val isSensitive = hidden && "assets" in chat.scopes
                        val title = if (isSensitive) "含资产资料的对话" else chat.title
                        val active = chat.id == state.currentId
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) cs.primaryContainer.copy(alpha = 0.35f) else Color.Transparent)
                                .clickable(enabled = !state.busy && state.applying.isEmpty()) { onSelect(chat.id); history = false }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    title,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                )
                                Text(
                                    "${chat.messages.size} 条消息 · ${formatChatTime(chat.updatedAt)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = cs.onSurfaceVariant,
                                )
                            }
                            if (!isSensitive) {
                                IconButton(
                                    onClick = { renaming = chat.id to chat.title },
                                    enabled = !state.busy && state.applying.isEmpty(),
                                ) { Icon(Icons.Outlined.Edit, "重命名对话 $title", modifier = Modifier.size(18.dp)) }
                            }
                            IconButton(
                                onClick = { deleting = chat.id },
                                enabled = !state.busy && state.applying.isEmpty(),
                            ) { Icon(Icons.Outlined.Delete, "删除对话 $title", modifier = Modifier.size(19.dp)) }
                        }
                        RowDivider(startIndent = 0.dp)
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

private data class StarterPrompt(
    val icon: ImageVector,
    val title: String,
    val prompt: String,
    val directSend: Boolean,
    val requiresAssets: Boolean = false,
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun AssistantMessageCard(
    message: AssistantMessage,
    running: Boolean,
    progress: String,
    applying: Set<String>,
    onSource: (AssistantSource) -> Unit,
    onApply: (String, DiaryProposal, String?) -> Unit,
    onReject: (String, DiaryProposal) -> Unit,
    onApplyAction: (String, AssistantActionProposal) -> Unit,
    onRejectAction: (String, AssistantActionProposal) -> Unit,
    onRetry: () -> Unit,
    onReusePrompt: (String) -> Unit,
    allowRetry: Boolean,
    canApply: Boolean,
) {
    val cs = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    var sourceList by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<DiaryProposal?>(null) }
    var copied by remember { mutableStateOf(false) }
    var userTraceExpanded by remember(message.id) { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1600)
            copied = false
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (message.role == "user") {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { onReusePrompt(message.text) },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = "复用提问",
                        tint = cs.onSurfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.size(15.dp),
                    )
                }
                Spacer(Modifier.width(4.dp))
                Surface(
                    color = cs.primaryContainer,
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp),
                    modifier = Modifier.widthIn(max = 296.dp),
                ) {
                    SelectionContainer {
                        Text(
                            message.text,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp),
                            color = cs.onPrimaryContainer,
                        )
                    }
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.AutoAwesome, null, tint = cs.primary, modifier = Modifier.size(18.dp))
                Text("日盈 AI", style = MaterialTheme.typography.labelLarge, color = cs.primary)
                if (running) {
                    CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.6.dp)
                    Text(progress.ifBlank { "正在思考…" }, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                }
            }

            // Collapsible trace pill for reasoning stream + tool calls
            if (message.reasoning.isNotBlank() || message.steps.isNotEmpty()) {
                val isTraceExpanded = userTraceExpanded ?: (running && message.text.isBlank())
                TraceAccordion(
                    reasoning = message.reasoning,
                    steps = message.steps,
                    running = running,
                    expanded = isTraceExpanded,
                    onToggle = { userTraceExpanded = !isTraceExpanded },
                )
            }

            if (message.text.isNotBlank()) AssistantMarkdown(message.text)
            if (message.status == "interrupted") Text("已停止 · 此回答未完成", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            if (message.status == "error") Text("生成未完成，可以重试", style = MaterialTheme.typography.labelMedium, color = cs.error)

            if (!running) FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (message.text.isNotBlank()) {
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(message.text))
                            copied = true
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                            null,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (copied) "已复制" else "复制")
                    }
                }
                if (message.sources.isNotEmpty()) {
                    TextButton(
                        onClick = { sourceList = !sourceList },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text("查阅来源 · ${message.sources.size}")
                    }
                }
                if (allowRetry) {
                    TextButton(
                        onClick = onRetry,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (message.status == "complete") "重新生成" else "重试")
                    }
                }
            }

            // Notes are direct answers to search: show top 3 inline without opening the drawer.
            val sources = if (sourceList) message.sources else message.sources.filter { it.kind == "note" }.take(3)
            sources.forEach { source ->
                SectionCard(onClick = { onSource(source) }, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(source.title, style = MaterialTheme.typography.titleSmall, color = cs.primary)
                            if (source.excerpt.isNotBlank()) Text(source.excerpt, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            Text("打开原记录", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = cs.onSurfaceVariant.copy(alpha = 0.5f), modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Structured write action proposals (todos, bills, notes)
            message.actions.forEach { action ->
                val status = message.actionStates[action.id] ?: "expired"
                ActionProposalCard(
                    action = action,
                    status = status,
                    busy = !canApply || action.id in applying,
                    onConfirm = { onApplyAction(message.id, action) },
                    onReject = { onRejectAction(message.id, action) },
                )
            }

            // Diary replacement proposals with diff summary & editable preview sheet
            message.proposals.forEach { proposal ->
                val status = message.actionStates[proposal.id] ?: "expired"
                val diff = remember(proposal.before, proposal.after) { computeLineDiff(proposal.before, proposal.after) }
                val added = diff.count { it.kind == '+' }
                val removed = diff.count { it.kind == '-' }
                SectionCard(contentPadding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.EditNote, null, tint = cs.primary, modifier = Modifier.size(18.dp))
                        Text("${proposal.date} · 日记修改", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        if (added > 0 || removed > 0) {
                            Text(
                                buildString {
                                    if (added > 0) append("+$added 行")
                                    if (added > 0 && removed > 0) append(" ")
                                    if (removed > 0) append("-$removed 行")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.primary,
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        when (status) {
                            "applied" -> "已保存"
                            "rejected" -> "已放弃"
                            "pending" -> "等待你确认 · 尚未修改原文"
                            else -> "预览已过期，重新生成后可应用"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { preview = proposal }) { Text("查看全文") }
                        if (status == "pending") {
                            TextButton(
                                onClick = { onReject(message.id, proposal) },
                                enabled = proposal.id !in applying,
                            ) { Text("放弃修改") }
                        }
                        if (status == "applied") {
                            TextButton(onClick = { onSource(AssistantSource("diary", proposal.date, proposal.date)) }) { Text("打开日记") }
                        }
                    }
                }
            }
        }
    }

    preview?.let { proposal ->
        val status = message.actionStates[proposal.id] ?: "expired"
        var editMode by remember(proposal.id) { mutableStateOf(false) }
        var editedText by remember(proposal.id, proposal.after) { mutableStateOf(proposal.after) }
        var previewCopied by remember(proposal.id) { mutableStateOf(false) }
        LaunchedEffect(previewCopied) {
            if (previewCopied) {
                delay(1600)
                previewCopied = false
            }
        }
        val diff = remember(proposal.before, editedText) { computeLineDiff(proposal.before, editedText) }
        GlassSheet(onDismissRequest = { preview = null }) {
            Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${proposal.date} 日记预览", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    if (status == "pending") {
                        FilterChip(
                            selected = editMode,
                            onClick = { editMode = !editMode },
                            label = { Text(if (editMode) "完成微调" else "微调正文", style = MaterialTheme.typography.labelMedium) },
                        )
                    }
                }
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (editMode) {
                        OutlinedTextField(
                            value = editedText,
                            onValueChange = { editedText = it.take(30_000) },
                            label = { Text("修改后的日记正文") },
                            minLines = 6,
                            maxLines = 14,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                        )
                    } else {
                        if (proposal.before.isNotBlank() && diff.any { it.kind != ' ' }) {
                            Text("变更对比", color = cs.primary, style = MaterialTheme.typography.titleSmall)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = cs.surfaceContainerLow,
                                border = BorderStroke(0.5.dp, cs.outlineVariant.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                        }
                        Text("修改后", color = cs.primary, style = MaterialTheme.typography.titleSmall)
                        AssistantMarkdown(editedText)
                        RowDivider(startIndent = 0.dp)
                        Text("原文", style = MaterialTheme.typography.titleSmall)
                        SelectionContainer { Text(proposal.before.ifBlank { "这一天尚无正文" }, style = MaterialTheme.typography.bodyMedium) }
                    }
                }
                Text("保存时会再次检查原文是否变化；已有原文保留在日记草稿中。", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(editedText))
                        previewCopied = true
                    }) { Text(if (previewCopied) "已复制正文" else "复制正文") }
                    if (status == "pending") {
                        Button(
                            onClick = {
                                onApply(message.id, proposal, if (editedText != proposal.after) editedText else null)
                                preview = null
                            },
                            enabled = canApply && proposal.id !in applying && editedText.isNotBlank(),
                            shape = RoundedCornerShape(50),
                        ) { Text("确认保存日记") }
                    } else {
                        TextButton(onClick = { preview = null }) { Text("关闭预览") }
                    }
                }
            }
        }
    }
}

@Composable
private fun TraceAccordion(
    reasoning: String,
    steps: List<AssistantToolStep>,
    running: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val summary = buildString {
        if (steps.isNotEmpty()) append("已调用 ${steps.size} 项本地资料")
        if (steps.isNotEmpty() && reasoning.isNotBlank()) append(" · ")
        if (reasoning.isNotBlank()) append(if (running) "正在深度思考" else "已深度思考")
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cs.surfaceContainerLow.copy(alpha = 0.72f),
        border = BorderStroke(0.5.dp, cs.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Outlined.Psychology, null, tint = cs.primary, modifier = Modifier.size(15.dp))
                Text(summary, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
                Icon(
                    if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) "收起过程" else "展开过程",
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    steps.forEach { step ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            when (step.status) {
                                "running" -> CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp)
                                "error" -> Icon(Icons.Outlined.ErrorOutline, null, tint = cs.error, modifier = Modifier.size(14.dp))
                                else -> Icon(Icons.Outlined.CheckCircleOutline, null, tint = cs.primary, modifier = Modifier.size(14.dp))
                            }
                            Text(step.label, style = MaterialTheme.typography.labelMedium, color = cs.onSurface)
                            if (step.detail.isNotBlank()) {
                                Text(
                                    step.detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    if (reasoning.isNotBlank()) {
                        if (steps.isNotEmpty()) HorizontalDivider(thickness = 0.5.dp, color = cs.outlineVariant.copy(alpha = 0.45f))
                        Text(
                            reasoning.trim(),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            lineHeight = 20.sp,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActionProposalCard(
    action: AssistantActionProposal,
    status: String,
    busy: Boolean,
    onConfirm: () -> Unit,
    onReject: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val icon = when (action.kind) {
        "create_todo", "complete_todo" -> Icons.Outlined.TaskAlt
        "record_bill" -> Icons.AutoMirrored.Outlined.ReceiptLong
        "create_note", "append_note" -> Icons.Outlined.AutoStories
        else -> Icons.Outlined.AutoAwesome
    }
    SectionCard(contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, tint = cs.primary, modifier = Modifier.size(18.dp))
            Text(action.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(
                when (status) {
                    "applied" -> "已执行"
                    "rejected" -> "已放弃"
                    "pending" -> "待确认"
                    else -> "已过期"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (status == "applied") cs.primary else cs.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(6.dp))
        action.fields.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(k, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, modifier = Modifier.widthIn(min = 56.dp))
                Text(v, style = MaterialTheme.typography.bodySmall, color = cs.onSurface, modifier = Modifier.weight(1f))
            }
        }
        if (status == "pending") {
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onConfirm,
                    enabled = !busy,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                ) { Text("确认执行") }
                TextButton(onClick = onReject, enabled = !busy) { Text("放弃") }
            }
        }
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
