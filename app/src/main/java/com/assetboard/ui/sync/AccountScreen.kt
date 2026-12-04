package com.assetboard.ui.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.assetboard.data.sync.RemoteMeta
import com.assetboard.data.sync.AccountState
import com.assetboard.data.sync.ServerCheck
import com.assetboard.domain.Dates
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.ConfirmDialog
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.GlassSnackbarHost
import com.assetboard.ui.components.IconTile
import com.assetboard.ui.components.ListRow
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.SectionHeader
import com.assetboard.ui.components.glassBarColors
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.verticalScrollWithIndicator
import kotlinx.coroutines.launch

/**
 * Sign in to the self-hosted account, sync by hand or on a schedule, sign out, and restore one of
 * the server's retained versions. Sync is optional: not being signed in is a normal state, and
 * this page says so.
 */
@Composable
fun AccountScreen(onBack: () -> Unit) {
    val container = LocalContainer.current
    val account = container.account
    val state by account.state.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme
    val snackbar = remember { SnackbarHostState() }
    var server by remember { mutableStateOf(state.serverUrl.ifBlank { container.settings.syncServerUrl.value }) }
    var username by remember { mutableStateOf(state.username.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var confirmLogout by remember { mutableStateOf(false) }
    var changePasswordOpen by remember { mutableStateOf(false) }
    var intervalOpen by remember { mutableStateOf(false) }
    var historyOpen by remember { mutableStateOf(false) }
    var pickedRevision by remember { mutableStateOf<RemoteMeta?>(null) }
    val interval by container.settings.syncIntervalMinutes.collectAsStateWithLifecycle()
    val networkOn by container.settings.networkEnabled.collectAsStateWithLifecycle()
    val pending by container.settings.pendingLedgerSync.collectAsStateWithLifecycle()
    val screenScope = rememberCoroutineScope()
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as? com.assetboard.AssetBoardApp
    var otherProfiles by remember(state) {
        mutableStateOf(container.profiles.profiles().filter { it.id != container.profile.id })
    }
    var deletingProfile by remember { mutableStateOf<com.assetboard.data.Profile?>(null) }

    // Leaving the page abandons a sign-in that is still waiting, so coming back always shows
    // the form rather than a stale "登录中…".
    DisposableEffect(account) {
        onDispose {
            account.cancelLogin()
            account.cancelCheck()
        }
    }
    LaunchedEffect(state.serverUrl, state.username) {
        if (state.serverUrl.isNotBlank()) server = state.serverUrl
        if (!state.username.isNullOrBlank()) username = state.username!!
    }
    // After a successful sign-in the password has done its job; after a logout the field must
    // not keep the previous account's password around. A session that expires under an open
    // dialog closes it rather than showing it again after the next sign-in.
    LaunchedEffect(state.signedIn) {
        if (state.signedIn) {
            password = ""
        } else {
            changePasswordOpen = false
            confirmLogout = false
        }
    }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            account.consumeMessage()
        }
    }
    ErrorDialog(state.error) { account.clearError() }

    val canSubmit = !state.loginBusy && !state.busy &&
        server.isNotBlank() && username.isNotBlank() && password.isNotBlank()
    val submit: () -> Unit = {
        if (canSubmit) {
            container.settings.setSyncServerUrl(server)
            container.appScope.launch { account.login(server, username, password) }
        }
    }

    GlassScaffold(
        snackbarHost = { GlassSnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("账号与同步") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") } },
                colors = glassBarColors(),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding()
                .verticalScrollWithIndicator(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.signedIn) {
                SectionCard {
                    SectionHeader("已登录")
                    ListRow(
                        title = state.username.orEmpty().ifBlank { "账号" },
                        subtitle = state.serverUrl,
                        leading = { IconTile(Icons.Outlined.Person, MaterialTheme.colorScheme.primary) },
                        chevron = false,
                    )
                    RowDivider(startIndent = 64.dp)
                    ListRow(
                        title = "立即同步",
                        subtitle = syncStatus(state, networkOn, interval, pending),
                        leading = { IconTile(Icons.Outlined.Sync, cs.primary) },
                        onClick = { container.appScope.launch { account.syncNow(fromUser = true) } },
                    )
                    RowDivider(startIndent = 64.dp)
                    ListRow(
                        title = "自动同步",
                        subtitle = intervalText(interval),
                        leading = { IconTile(Icons.Outlined.Sync, cs.primary) },
                        onClick = { intervalOpen = true },
                    )
                    RowDivider(startIndent = 64.dp)
                    ListRow(
                        title = "云端历史版本",
                        subtitle = "找回最近上传的旧版本；恢复后会同步到所有设备",
                        leading = { IconTile(Icons.Outlined.History, cs.primary) },
                        onClick = {
                            historyOpen = true
                            screenScope.launch { account.loadRevisions() }
                        },
                    )
                    RowDivider(startIndent = 64.dp)
                    ListRow(
                        title = "修改密码",
                        subtitle = "输入旧密码设置新密码；其他设备会退出登录",
                        leading = { IconTile(Icons.Outlined.Lock, cs.primary) },
                        onClick = { changePasswordOpen = true },
                    )
                    RowDivider(startIndent = 64.dp)
                    ListRow(
                        title = "退出登录",
                        subtitle = "本机数据保留，之后仍可离线使用",
                        leading = { IconTile(Icons.Outlined.Person, cs.onSurfaceVariant) },
                        onClick = { confirmLogout = true },
                    )
                }
                Note("两边都改过时按记录自动合并：较新的改动胜出，文字冲突会存进草稿；合并前会另存一份副本。同步过程中以这里的「上次同步」时间为准。")
            } else {
                SectionCard {
                    SectionHeader("登录")
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        var showPassword by remember { mutableStateOf(false) }
                        OutlinedTextField(
                            value = server,
                            onValueChange = { server = it },
                            label = { Text("服务器地址") },
                            placeholder = { Text("https://…") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                            modifier = Modifier.fillMaxWidth(),
                            shape = FieldShape,
                            colors = glassFieldColors(),
                        )
                        // Keep the probe result with the address it describes.
                        val shownCheck = if (state.check.server == server.trim().trimEnd('/')) state.check else ServerCheck()
                        ServerCheckStatus(
                            check = shownCheck,
                            onCheck = { screenScope.launch { account.checkServer(server, force = true) } },
                            enabled = !state.loginBusy && server.isNotBlank(),
                        )
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("用户名") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            modifier = Modifier.fillMaxWidth(),
                            shape = FieldShape,
                            colors = glassFieldColors(),
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("密码") },
                            singleLine = true,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        if (showPassword) "隐藏密码" else "显示密码",
                                    )
                                }
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submit() }),
                            modifier = Modifier.fillMaxWidth(),
                            shape = FieldShape,
                            colors = glassFieldColors(),
                        )
                        Spacer(Modifier.height(2.dp))
                        Button(
                            onClick = submit,
                            enabled = canSubmit,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                when {
                                    state.loginBusy && state.check.running -> "正在检测网络…"
                                    state.loginBusy -> "登录中…"
                                    else -> "登录"
                                },
                            )
                        }
                        if (state.loginBusy) {
                            TextButton(onClick = { account.cancelLogin() }, modifier = Modifier.fillMaxWidth()) {
                                Text("取消登录")
                            }
                        }
                    }
                }
                Note("登录会立即同步一次。资产、待办、日记、笔记、周复盘、打卡、健康与饮食、倒数日，以及已配置的 AI 密钥，会随账号同步到这台服务器。")
                Note("账号由服务器管理员创建。登录后可在本页修改密码，忘记密码请联系管理员。")
                if (!state.username.isNullOrBlank()) {
                    Note("上次登录：${state.username}")
                }
            }
            if (otherProfiles.isNotEmpty() && app != null) {
                SectionCard {
                    SectionHeader("本机其他档案")
                    otherProfiles.forEachIndexed { i, p ->
                        if (i > 0) RowDivider(startIndent = 64.dp)
                        val title = p.username ?: if (p.id == com.assetboard.data.Profile.LOCAL_ID) "本机初始数据" else p.id
                        ListRow(
                            title = title,
                            subtitle = p.serverUrl ?: "仅保存在本机",
                            leading = { IconTile(Icons.Outlined.SwapHoriz, cs.secondary) },
                            onClick = { container.appScope.launch { app.switchProfile(p) } },
                            chevron = false,
                            trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = { container.appScope.launch { app.switchProfile(p) } }) {
                                        Text("切换")
                                    }
                                    if (p.id != com.assetboard.data.Profile.LOCAL_ID) {
                                        IconButton(onClick = { deletingProfile = p }) {
                                            Icon(Icons.Outlined.Delete, "移除本机档案", tint = cs.error)
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    deletingProfile?.let { p ->
        ConfirmDialog(
            title = "删除本机档案「${p.username ?: p.id}」？",
            text = "只清理这台手机上该账号的本地数据库缓存，不影响云端服务器上的数据。",
            confirmLabel = "删除本地缓存",
            destructive = true,
            onConfirm = {
                deletingProfile = null
                if (container.profiles.deleteInactive(p.id)) {
                    otherProfiles = container.profiles.profiles().filter { it.id != container.profile.id }
                }
            },
            onDismiss = { deletingProfile = null },
        )
    }

    if (changePasswordOpen && state.signedIn) {
        ChangePasswordDialog(
            onDismiss = { changePasswordOpen = false },
            onSubmit = { old, new -> account.changePassword(old, new) },
        )
    }

    if (confirmLogout) {
        ConfirmDialog(
            title = "退出登录？",
            text = "本机数据会保留，之后仍可离线使用。要换成另一个账号，退出后重新登录即可；另一个账号会使用它自己的数据，不会看到这个账号的内容。",
            confirmLabel = "退出登录",
            destructive = true,
            onConfirm = {
                confirmLogout = false
                container.appScope.launch { account.logout() }
            },
            onDismiss = { confirmLogout = false },
        )
    }

    if (intervalOpen) {
        AlertDialog(
            onDismissRequest = { intervalOpen = false },
            title = { Text("自动同步") },
            text = {
                Column(Modifier.verticalScrollWithIndicator(rememberScrollState()).selectableGroup()) {
                    Text("编辑完成、回到应用或网络恢复时会自动尝试同步。选择间隔可定时检查，选择仅手动则由你发起同步。", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
                    for (minutes in listOf(0, 5, 15, 30, 60)) {
                        val selected = minutes == interval
                        Row(
                            Modifier.fillMaxWidth().selectable(selected = selected, role = Role.RadioButton) {
                                container.settings.setSyncInterval(minutes)
                                account.scheduleBackground()
                                intervalOpen = false
                            }.heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(selected, onClick = null)
                            Text(intervalText(minutes), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { intervalOpen = false }) { Text("取消") } },
        )
    }

    if (historyOpen) {
        AlertDialog(
            onDismissRequest = { historyOpen = false },
            title = { Text("云端历史版本") },
            text = {
                when {
                    state.historyBusy -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("正在读取…")
                    }
                    state.revisions.isEmpty() -> Text("服务器上还没有可恢复的历史版本。")
                    else -> Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (meta in state.revisions) {
                            TextButton(onClick = { pickedRevision = meta }, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth()) {
                                    Text("版本 ${meta.revision} · ${sizeText(meta.size)}")
                                    Text(
                                        (meta.updatedAt * 1000).takeIf { it > 0 }?.let(Dates::dateTime) ?: "时间未知",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { historyOpen = false }) { Text("关闭") } },
        )
    }

    pickedRevision?.let { meta ->
        ConfirmDialog(
            title = "恢复到云端版本 ${meta.revision}？",
            text = "云端和本机都会被替换成这个版本；之后会自动同步到手机和网页。当前数据会先另存一份恢复前副本。",
            confirmLabel = "恢复",
            destructive = true,
            onConfirm = {
                pickedRevision = null
                historyOpen = false
                container.appScope.launch { account.restoreRevision(meta.revision) }
            },
            onDismiss = { pickedRevision = null },
        )
    }
}

private fun intervalText(minutes: Int): String = when (minutes) {
    0 -> "仅手动同步"
    5 -> "每 5 分钟（仅应用打开时）"
    else -> "每 $minutes 分钟（含后台）"
}

internal fun syncStatus(state: AccountState, networkOn: Boolean, interval: Int, pending: Boolean): String {
    val mode = when {
        !networkOn -> "联网已关闭"
        interval == 0 -> "仅手动同步"
        else -> "自动同步"
    }
    val detail = when {
        state.busy -> "正在同步…"
        pending -> "本机有更改待同步"
        state.lastSyncAt != null -> "上次成功 ${Dates.relative(state.lastSyncAt)} ${Dates.time(state.lastSyncAt)}"
        else -> "尚未完成首次同步"
    }
    return "$mode · $detail"
}

private fun sizeText(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format(java.util.Locale.ROOT, "%.1f MB", bytes / 1048576.0)
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes B"
}

/** The probe's result under the server field, and the button that asks again. */
@Composable
private fun ServerCheckStatus(check: ServerCheck, onCheck: () -> Unit, enabled: Boolean = true) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            when {
                check.running -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                    Text("正在检测服务器连接…", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                check.ok == true -> {
                    val ms = check.latencyMs ?: 0
                    val slow = ms > 1_500
                    Text(
                        if (slow) "服务器连接正常，但比较慢（${latencyText(ms)}）" else "服务器连接正常 · 延迟 ${latencyText(ms)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (slow) cs.tertiary else cs.primary,
                    )
                }
                check.ok == false -> {
                    Text(check.error ?: "无法连接服务器", style = MaterialTheme.typography.bodySmall, color = cs.error)
                    Text(
                        "也可以换一个网络（Wi‑Fi 或移动数据）后再试。",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
                else -> Text(
                    "登录前会先检测服务器连接，不通时会提示更换网络。",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
        }
        if (!check.running) {
            TextButton(
                onClick = onCheck,
                enabled = enabled,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            ) {
                Text(if (check.ok == null) "检测" else "重新检测", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

private fun latencyText(ms: Long): String = if (ms < 1_000) "$ms ms" else "${ms / 1000.0} 秒"

/**
 * Asks for the old password and the new one twice. The error stays beside the fields so a typo
 * does not close the dialog and throw away what was typed.
 */
@Composable
private fun ChangePasswordDialog(
    onDismiss: () -> Unit,
    onSubmit: suspend (old: String, new: String) -> String?,
) {
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme

    fun submit() {
        val bytes = new.toByteArray(Charsets.UTF_8).size
        val local = when {
            old.isEmpty() -> "请输入旧密码"
            bytes < 8 -> "新密码至少 8 个字符"
            bytes > 256 -> "新密码最多 256 个字符"
            new != confirm -> "两次输入的新密码不一致"
            new == old -> "新密码不能与旧密码相同"
            else -> null
        }
        if (local != null) {
            error = local
            return
        }
        if (submitting) return
        submitting = true
        error = null
        scope.launch {
            val failure = onSubmit(old, new)
            submitting = false
            if (failure == null) onDismiss() else error = failure
        }
    }

    AlertDialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        title = { Text("修改密码") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = old,
                    onValueChange = { old = it },
                    label = { Text("旧密码") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                    shape = FieldShape,
                    colors = glassFieldColors(),
                )
                OutlinedTextField(
                    value = new,
                    onValueChange = { new = it },
                    label = { Text("新密码（至少 8 个字符）") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                    shape = FieldShape,
                    colors = glassFieldColors(),
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it },
                    label = { Text("再次输入新密码") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.fillMaxWidth(),
                    shape = FieldShape,
                    colors = glassFieldColors(),
                )
                error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = cs.error) }
                Text(
                    "修改后，其他设备上的登录会失效；这台手机会保持登录。",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { submit() }, enabled = !submitting) {
                Text(if (submitting) "修改中…" else "修改密码")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !submitting) { Text("取消") }
        },
    )
}

/** The small print under a card. */
@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 8.dp),
    )
}
