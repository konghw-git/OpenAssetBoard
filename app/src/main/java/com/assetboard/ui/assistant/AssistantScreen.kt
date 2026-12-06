package com.assetboard.ui.assistant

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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.assetboard.data.ai.AssistantMessage
import com.assetboard.domain.AssistantSource
import com.assetboard.domain.DiaryProposal
import com.assetboard.domain.notes.NoteMarkdown
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.TabPageBottomInset
import com.assetboard.ui.components.*
import com.assetboard.ui.notes.NoteBodyLook

@Composable
fun AssistantScreen(onOpenSource: (AssistantSource) -> Unit, onEditingChange: (Boolean) -> Unit = {}) {
    val container = LocalContainer.current
    val vm: AssistantViewModel = viewModel(key = "assistant-${container.profile.id}-${container.gate.epochNow()}") { AssistantViewModel(container) }
    val state by vm.state.collectAsStateWithLifecycle()
    val model by container.settings.aiModel.collectAsStateWithLifecycle()
    val base by container.settings.aiBaseUrl.collectAsStateWithLifecycle()
    val apiKey by container.settings.aiApiKey.collectAsStateWithLifecycle()
    val network by container.settings.networkEnabled.collectAsStateWithLifecycle()
    val hidden by container.settings.hideAmounts.collectAsStateWithLifecycle()
    var config by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val focus = LocalFocusManager.current
    LaunchedEffect(vm) { vm.notices.collect { snackbar.showSnackbar(it) } }
    DisposableEffect(Unit) { onDispose { onEditingChange(false) } }
    AssistantContent(state, model, runCatching { java.net.URI(base).host }.getOrNull().orEmpty(), apiKey.isNotBlank(), network,
        hidden = hidden, onReveal = { container.settings.setBool(container.settings.hideAmounts, false) },
        onInput = vm::input, onSend = { focus.clearFocus(); if (apiKey.isBlank()) config = true else vm.send() },
        onPrompt = vm::input, onCancel = vm::cancel, onRetry = vm::retry,
        onNew = { vm.newConversation() }, onSelect = vm::select, onDelete = vm::deleteConversation,
        onScopes = vm::scopes, onConfig = { config = true }, onEditingChange = onEditingChange,
        onSource = { vm.openSource(it, onOpenSource) }, onApply = vm::apply, onReject = vm::reject,
        onRetryStorage = vm::retryStorage,
        snackbar = snackbar)
    if (config) AiConfigSheet(onDismiss = { config = false }, onSaved = { config = false })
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
    onInput: (String) -> Unit = {},
    onSend: () -> Unit = {},
    onPrompt: (String) -> Unit = {},
    onCancel: () -> Unit = {},
    onRetry: () -> Unit = {},
    onNew: () -> Unit = {},
    onSelect: (String) -> Unit = {},
    onDelete: (String) -> Unit = {},
    onScopes: (Set<String>) -> Unit = {},
    onConfig: () -> Unit = {},
    onEditingChange: (Boolean) -> Unit = {},
    onSource: (AssistantSource) -> Unit = {},
    onApply: (String, DiaryProposal) -> Unit = { _, _ -> },
    onReject: (String, DiaryProposal) -> Unit = { _, _ -> },
    onRetryStorage: () -> Unit = {},
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    val cs = MaterialTheme.colorScheme
    val c = state.current
    val messages = c?.messages.orEmpty()
    val scopes = c?.scopes.orEmpty()
    val list = rememberLazyListState()
    var history by rememberSaveable { mutableStateOf(false) }
    var scopeSheet by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<String?>(null) }
    val concealed = hidden && "assets" in scopes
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
    LaunchedEffect(messages.size, messages.lastOrNull()?.text?.length, state.progress) {
        if (follow.value && messages.isNotEmpty()) list.scrollToItem(messages.lastIndex, Int.MAX_VALUE / 2)
    }
    AmbientPage(Modifier.fillMaxSize()) {
    val style = glass
    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(), containerColor = Color.Transparent,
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
                            0.35f to cs.background.copy(alpha = 0.48f),
                            1f to cs.background.copy(alpha = 0.80f),
                        ),
                    )
                    .padding(horizontal = 16.dp)
                    .padding(top = 6.dp, bottom = TabPageBottomInset),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val scopeSource = remember { MutableInteractionSource() }
                val scopeEnabled = !state.busy && state.applying.isEmpty()
                Box(
                    Modifier
                        .heightIn(min = 44.dp)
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
                            .heightIn(min = 34.dp)
                            .pressScale(scopeSource, 0.97f)
                            .glassControlSurface(RoundedCornerShape(50), style)
                            .clip(RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.FolderOpen, null, tint = if (scopeEnabled) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.45f), modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "资料范围 · " + (scopes.mapNotNull { ASSISTANT_SCOPES[it] }.joinToString("、").ifEmpty { "不读取本地资料" }),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (scopeEnabled) cs.onSurface else cs.onSurfaceVariant.copy(alpha = 0.55f),
                        )
                    }
                }
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        state.input,
                        onInput,
                        modifier = Modifier.weight(1f).testTag("assistant-input")
                            .semantics { if (concealed) password() }
                            .onFocusChanged { onEditingChange(it.isFocused) },
                        placeholder = { Text("问问你的资产、计划或记录…") },
                        maxLines = 4,
                        shape = RoundedCornerShape(22.dp),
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
                            enabled = state.loaded && state.input.isNotBlank() && state.applying.isEmpty() && network,
                            modifier = Modifier.padding(bottom = 4.dp).size(48.dp).pressScale(sendSource, 0.93f),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, "发送")
                        }
                    }
                }
                if (!network) Text("联网已关闭，请在设置中开启后使用 AI", style = MaterialTheme.typography.labelSmall, color = cs.error)
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.storageError != null) {
                Text("对话暂未保存：${state.storageError}", color = cs.error,
                    style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                TextButton(onClick = onRetryStorage) { Text("重试保存对话") }
            }
            when {
                !state.loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                concealed -> Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionCard(contentPadding = PaddingValues(20.dp)) {
                        Icon(Icons.Outlined.VisibilityOff, null, tint = cs.primary, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("含资产资料的对话已隐藏", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text("跟随资产页的金额隐藏设置。显示对话会同时显示资产金额。", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = onReveal, contentPadding = PaddingValues(horizontal = 0.dp)) { Text("显示对话和金额") }
                    }
                }
                messages.isEmpty() -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.padding(horizontal = 4.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            Modifier
                                .size(48.dp)
                                .glassControlSurface(RoundedCornerShape(15.dp), style),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.AutoAwesome, null, tint = cs.primary, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.height(2.dp))
                        Text("让记录，帮你想清下一步", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                        Text("看资产、理计划、写日记，也找回你写过的想法。", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    }
                    // Unified inset-grouped prompt panel instead of four separate stacked cards.
                    val prompts: List<Triple<ImageVector, String, String>> = listOf(
                        Triple(Icons.Outlined.AccountBalanceWallet, "看懂我的资产", "请分析我的资产结构、可用现金和负债，给出适合我的理财建议，并说明还需要了解哪些信息。"),
                        Triple(Icons.Outlined.TaskAlt, "安排待办优先级", "请查看我的待办，结合截止日期、计划日期和重要标记，建议今天先做什么，并说明安排理由。"),
                        Triple(Icons.Outlined.EditNote, "帮我写今天的日记", "请根据今天的记录和已有日记，帮我生成或修改今天的日记，给我预览后再保存。"),
                        Triple(Icons.Outlined.AutoStories, "找一篇笔记", "我想找以前写过的笔记，请先问我想找的主题，再查找并给出可以打开的来源。"),
                    )
                    SectionCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                        prompts.forEachIndexed { idx, (icon, title, prompt) ->
                            if (idx > 0) RowDivider(startIndent = 52.dp)
                            val rowSource = remember { MutableInteractionSource() }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable(interactionSource = rowSource, indication = androidx.compose.foundation.LocalIndication.current) { onPrompt(prompt) }
                                    .heightIn(min = 52.dp)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(icon, null, tint = cs.primary, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(16.dp))
                                Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                Icon(Icons.Outlined.NorthWest, null, tint = cs.onSurfaceVariant.copy(alpha = 0.6f), modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                    if (!configured) TextButton(onClick = onConfig) { Text("配置 AI · 复用日记和笔记的设置") }
                    Text(
                        "发送时，问题与按需读取的所选资料会交给 ${endpoint.ifBlank { "已配置的 AI 服务" }}。日记修改须确认；对话仅保存在本机，可在历史中删除。",
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
                else -> LazyColumn(state = list, modifier = Modifier.weight(1f).fillMaxWidth().testTag("assistant-messages"),
                    contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    items(messages, key = { it.id }) { message ->
                        AssistantMessageCard(message, state.busy && message.status == "streaming", state.progress,
                            state.applying, onSource, onApply, onReject, onRetry,
                            allowRetry = message.id == messages.lastOrNull()?.id && !state.busy && state.applying.isEmpty(),
                            canApply = !state.busy)
                    }
                }
            }
        }
    }
    }
    if (scopeSheet) GlassSheet(onDismissRequest = { scopeSheet = false }) {
        var picked by remember { mutableStateOf(scopes) }
        Column(Modifier.navigationBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("允许查阅的资料", style = MaterialTheme.typography.titleLarge)
            Text("只读取回答所需的记录。改变范围后会开始新对话，避免继续发送旧对话中的资料。", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ASSISTANT_SCOPES.forEach { (key, label) -> FilterChip(selected = key in picked, onClick = {
                    picked = if (key in picked) picked - key else picked + key
                }, label = { Text(label) }) }
            }
            Text("接收服务：${endpoint.ifBlank { "尚未配置" }}", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            Button(onClick = { onScopes(picked); scopeSheet = false }, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth()) { Text("使用所选范围") }
        }
    }
    if (history) GlassSheet(onDismissRequest = { history = false }) {
        Column(Modifier.navigationBarsPadding().padding(16.dp)) {
            Text("本机对话", style = MaterialTheme.typography.titleLarge)
            Text("最近 20 个对话 · 每个保留最近 60 条消息 · 不随账号同步", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            val sorted = remember(state.conversations) { state.conversations.sortedByDescending { it.updatedAt } }
            LazyColumn(Modifier.heightIn(max = 440.dp)) {
                items(sorted, key = { it.id }) { chat ->
                    val title = if (hidden && "assets" in chat.scopes) "含资产资料的对话" else chat.title
                    Row(Modifier.fillMaxWidth().clickable(enabled = !state.busy && state.applying.isEmpty()) { onSelect(chat.id); history = false }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(title, maxLines = 2, style = MaterialTheme.typography.bodyLarge)
                            Text("${chat.messages.size} 条消息", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                        }
                        IconButton(onClick = { deleting = chat.id }, enabled = !state.busy && state.applying.isEmpty()) { Icon(Icons.Outlined.Delete, "删除对话 $title") }
                    }
                    RowDivider(startIndent = 0.dp)
                }
            }
        }
    }
    deleting?.let { id -> ConfirmDialog("删除这段对话？", "仅删除本机问答历史，已保存的日记不会删除。", "删除对话",
        onConfirm = { onDelete(id); deleting = null }, onDismiss = { deleting = null }, destructive = true) }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun AssistantMessageCard(
    message: AssistantMessage, running: Boolean, progress: String, applying: Set<String>,
    onSource: (AssistantSource) -> Unit, onApply: (String, DiaryProposal) -> Unit,
    onReject: (String, DiaryProposal) -> Unit, onRetry: () -> Unit, allowRetry: Boolean, canApply: Boolean,
) {
    val cs = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    var sourceList by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<DiaryProposal?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (message.role == "user") {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                Surface(
                    color = cs.primaryContainer,
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp),
                    modifier = Modifier.widthIn(max = 310.dp),
                ) {
                    SelectionContainer {
                        Text(message.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp), color = cs.onPrimaryContainer)
                    }
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.AutoAwesome, null, tint = cs.primary, modifier = Modifier.size(18.dp))
                Text("日盈 AI", style = MaterialTheme.typography.labelLarge, color = cs.primary)
                if (running) { CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp); Text(progress, style = MaterialTheme.typography.labelSmall) }
            }
            if (message.text.isNotBlank()) AssistantMarkdown(message.text)
            if (message.status == "interrupted") Text("已停止 · 此回答未完成", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            if (message.status == "error") Text("生成未完成，可以重试", style = MaterialTheme.typography.labelMedium, color = cs.error)
            if (!running) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (message.text.isNotBlank()) TextButton(onClick = { clipboard.setText(AnnotatedString(message.text)) }) { Text("复制") }
                if (message.sources.isNotEmpty()) TextButton(onClick = { sourceList = !sourceList }) { Text("查阅来源 · ${message.sources.size}") }
                if (allowRetry && message.status in setOf("error", "interrupted")) TextButton(onClick = onRetry) { Text("重试") }
            }
            // Notes are the answer to a search: make their jump available without opening a drawer.
            val sources = if (sourceList) message.sources else message.sources.filter { it.kind == "note" }.take(3)
            sources.forEach { source ->
                SectionCard(onClick = { onSource(source) }, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(source.title, style = MaterialTheme.typography.titleSmall, color = cs.primary)
                            if (source.excerpt.isNotBlank()) Text(source.excerpt, maxLines = 2, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            Text("打开原记录", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = cs.onSurfaceVariant.copy(alpha = 0.5f), modifier = Modifier.size(18.dp))
                    }
                }
            }
            message.proposals.forEach { proposal ->
                val status = message.actionStates[proposal.id] ?: "expired"
                SectionCard(contentPadding = PaddingValues(12.dp)) {
                    Text("${proposal.date} · 日记修改", style = MaterialTheme.typography.titleSmall)
                    Text(when (status) { "applied" -> "已保存"; "rejected" -> "已放弃"; "pending" -> "等待你确认 · 尚未修改原文"; else -> "预览已过期，重新生成后可应用" }, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    FlowRow {
                        TextButton(onClick = { preview = proposal }) { Text("查看全文") }
                        if (status == "pending") TextButton(onClick = { onReject(message.id, proposal) }, enabled = proposal.id !in applying) { Text("放弃修改") }
                        if (status == "applied") TextButton(onClick = { onSource(AssistantSource("diary", proposal.date, proposal.date)) }) { Text("打开日记") }
                    }
                }
            }
        }
    }
    preview?.let { proposal ->
        val status = message.actionStates[proposal.id] ?: "expired"
        GlassSheet(onDismissRequest = { preview = null }) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
                Text("${proposal.date} 日记预览", style = MaterialTheme.typography.titleLarge)
                Column(Modifier.weight(1f, fill = false).heightIn(max = 480.dp).verticalScroll(rememberScrollState()).padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("修改后", color = cs.primary, style = MaterialTheme.typography.titleSmall)
                    AssistantMarkdown(proposal.after)
                    RowDivider(startIndent = 0.dp)
                    Text("原文", style = MaterialTheme.typography.titleSmall)
                    SelectionContainer { Text(proposal.before.ifBlank { "这一天尚无正文" }, style = MaterialTheme.typography.bodyMedium) }
                }
                Text("保存时会再次检查原文是否变化；已有原文保留在日记草稿中。", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { clipboard.setText(AnnotatedString(proposal.after)) }) { Text("复制正文") }
                    if (status == "pending") Button(onClick = { onApply(message.id, proposal); preview = null }, enabled = canApply && proposal.id !in applying) { Text("确认保存日记") }
                    else TextButton(onClick = { preview = null }) { Text("关闭预览") }
                }
            }
        }
    }
}

@Composable
private fun AssistantMarkdown(text: String) {
    val cs = MaterialTheme.colorScheme
    val rendered = remember(text, cs) {
        NoteBodyLook(NoteMarkdown.parse(text), null, 16.sp, 20.sp, cs.onSurface,
            cs.onSurfaceVariant, cs.outline, cs.primary, cs.surfaceContainerHighest, promoteTitle = false)
            .filter(AnnotatedString(text)).text
    }
    SelectionContainer { Text(rendered, style = MaterialTheme.typography.bodyLarge, lineHeight = 26.sp) }
}
