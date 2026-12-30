package com.assetboard.ui.sync

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.assetboard.AssetBoardApp
import com.assetboard.data.Profile
import com.assetboard.data.sync.AccountState
import com.assetboard.data.sync.RemoteMeta
import com.assetboard.data.sync.ServerCheck
import com.assetboard.domain.Dates
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.ConfirmDialog
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.GlassSnackbarHost
import com.assetboard.ui.components.HeaderAction
import com.assetboard.ui.components.ListRow
import com.assetboard.ui.components.Pill
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.SectionHeader
import com.assetboard.ui.components.appear
import com.assetboard.ui.components.auroraSurface
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import com.assetboard.ui.theme.OnAurora
import java.util.Locale
import kotlinx.coroutines.launch

private val AccountRowIndent = 60.dp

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
    val dark = cs.background.luminance() < 0.5f
    val indigoTint = if (dark) Color(0xFF9AA8FF) else Color(0xFF5B6CE2)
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
    val app = LocalContext.current.applicationContext as? AssetBoardApp
    var otherProfiles by remember(state) {
        mutableStateOf(container.profiles.profiles().filter { it.id != container.profile.id })
    }
    var deletingProfile by remember { mutableStateOf<Profile?>(null) }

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
        topBar = { AccountSubHeader(onBack = onBack) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.signedIn) {
                // 1. Account Identity Hero (luminous frosted glass)
                AccountIdentityHero(
                    state = state,
                    networkOn = networkOn,
                    interval = interval,
                    pending = pending,
                    onClearError = account::clearError,
                    modifier = Modifier.appear(0),
                )

                // 2. Sync & Cloud Snapshots
                SectionCard(Modifier.appear(1)) {
                    SectionHeader("同步与云端快照")
                    val syncEnabled = !state.busy && networkOn
                    ListRow(
                        title = "立即同步",
                        subtitle = syncStatus(state, networkOn, interval, pending),
                        leading = { AccountIconTile(Icons.Outlined.Sync, cs.primary) },
                        trailing = {
                            when {
                                state.busy -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                !networkOn -> Pill("离线", cs.onSurfaceVariant)
                            }
                        },
                        onClick = if (syncEnabled) {
                            { container.appScope.launch { account.syncNow(fromUser = true) } }
                        } else null,
                        chevron = syncEnabled,
                        modifier = if (syncEnabled) Modifier else Modifier.alpha(0.62f),
                    )
                    RowDivider(startIndent = AccountRowIndent)
                    ListRow(
                        title = "自动同步",
                        subtitle = intervalText(interval),
                        leading = { AccountIconTile(Icons.Outlined.Schedule, cs.tertiary) },
                        onClick = { intervalOpen = true },
                    )
                    RowDivider(startIndent = AccountRowIndent)
                    val historyEnabled = !state.busy && networkOn
                    ListRow(
                        title = "云端历史版本",
                        subtitle = if (networkOn) {
                            "找回最近上传的旧版本；恢复后会同步到所有设备"
                        } else {
                            "已关闭联网，请先在「设置 → 允许联网」中开启网络"
                        },
                        leading = { AccountIconTile(Icons.Outlined.History, cs.secondary) },
                        trailing = if (!networkOn) ({ Pill("离线", cs.onSurfaceVariant) }) else null,
                        onClick = if (historyEnabled) {
                            {
                                historyOpen = true
                                screenScope.launch { account.loadRevisions() }
                            }
                        } else null,
                        chevron = historyEnabled,
                        modifier = if (historyEnabled) Modifier else Modifier.alpha(0.62f),
                    )
                }

                // 3. Account Security
                SectionCard(Modifier.appear(2)) {
                    SectionHeader("账号安全")
                    ListRow(
                        title = "修改密码",
                        subtitle = "输入旧密码设置新密码；其他设备会退出登录",
                        leading = { AccountIconTile(Icons.Outlined.Lock, indigoTint) },
                        onClick = { changePasswordOpen = true },
                    )
                    RowDivider(startIndent = AccountRowIndent)
                    CompositionLocalProvider(LocalContentColor provides cs.error) {
                        ListRow(
                            title = "退出登录",
                            subtitle = "本机数据保留，之后仍可离线使用",
                            leading = { AccountIconTile(Icons.AutoMirrored.Outlined.Logout, cs.error) },
                            onClick = { confirmLogout = true },
                        )
                    }
                }

                Note("两边都改过时按记录自动合并：较新的改动胜出，文字冲突会存进草稿；合并前会另存一份副本。同步过程中以这里的「上次同步」时间为准。")
            } else {
                if (!networkOn) {
                    SectionCard(
                        Modifier.appear(0),
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(cs.errorContainer.copy(alpha = if (dark) 0.45f else 0.72f))
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AccountIconTile(Icons.Outlined.CloudOff, cs.error)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("当前已关闭联网", style = MaterialTheme.typography.titleSmall, color = cs.onErrorContainer)
                                Text(
                                    "请先在「设置 → 允许联网」中开启网络，再检测服务器或登录同步。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onErrorContainer.copy(alpha = 0.85f),
                                )
                            }
                        }
                    }
                }
                SectionCard(Modifier.appear(if (networkOn) 0 else 1)) {
                    SectionHeader("登录")
                    Column(
                        Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        var showPassword by remember { mutableStateOf(false) }
                        val loginInteraction = remember { MutableInteractionSource() }
                        OutlinedTextField(
                            value = server,
                            onValueChange = {
                                server = it
                                if (state.error != null) account.clearError()
                            },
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
                            onValueChange = {
                                username = it
                                if (state.error != null) account.clearError()
                            },
                            label = { Text("用户名") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            modifier = Modifier.fillMaxWidth(),
                            shape = FieldShape,
                            colors = glassFieldColors(),
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = {
                                password = it
                                if (state.error != null) account.clearError()
                            },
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
                        state.error?.let { err ->
                            AccountErrorBanner(err, dark = dark, onDismiss = account::clearError)
                        }
                        Spacer(Modifier.height(2.dp))
                        Button(
                            onClick = submit,
                            enabled = canSubmit,
                            shape = RoundedCornerShape(50),
                            interactionSource = loginInteraction,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .pressScale(loginInteraction, 0.97f),
                        ) {
                            Text(
                                when {
                                    state.loginBusy && state.check.running -> "正在检测网络…"
                                    state.loginBusy -> "登录中…"
                                    else -> "登录"
                                },
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        if (state.loginBusy) {
                            TextButton(
                                onClick = { account.cancelLogin() },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            ) {
                                Text("取消登录")
                            }
                        }
                    }
                }
                Note("登录会立即同步一次。资产、待办、日记、笔记、打卡、健康与饮食、倒数日，以及已配置的 AI 密钥，会随账号同步到这台服务器。")
                Note("账号由服务器管理员创建。登录后可在本页修改密码，忘记密码请联系管理员。")
                if (!state.username.isNullOrBlank()) {
                    Note("上次登录：${state.username}")
                }
            }

            if (otherProfiles.isNotEmpty() && app != null) {
                SectionCard(Modifier.appear(3)) {
                    SectionHeader("本机其他档案")
                    otherProfiles.forEachIndexed { i, p ->
                        if (i > 0) RowDivider(startIndent = AccountRowIndent)
                        val title = p.username ?: if (p.id == Profile.LOCAL_ID) "本机初始数据" else p.id
                        val switchInteraction = remember { MutableInteractionSource() }
                        ListRow(
                            title = title,
                            subtitle = p.serverUrl ?: "仅保存在本机",
                            leading = { AccountIconTile(Icons.Outlined.SwapHoriz, cs.secondary) },
                            onClick = null,
                            chevron = false,
                            trailing = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .heightIn(min = 48.dp)
                                            .clickable(
                                                role = Role.Button,
                                                interactionSource = switchInteraction,
                                                indication = null,
                                                onClick = { container.appScope.launch { app.switchProfile(p) } },
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            Modifier
                                                .pressScale(switchInteraction, 0.95f)
                                                .clip(RoundedCornerShape(50))
                                                .background(cs.primary.copy(alpha = 0.12f))
                                                .heightIn(min = 32.dp)
                                                .padding(horizontal = 12.dp, vertical = 5.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text("切换", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = cs.primary)
                                        }
                                    }
                                    if (p.id != Profile.LOCAL_ID) {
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
            title = { Text("自动同步", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(Modifier.verticalScrollWithIndicator(rememberScrollState()).selectableGroup()) {
                    Text(
                        "编辑完成、回到应用或网络恢复时会自动尝试同步。选择间隔可定时检查，选择仅手动则由你发起同步。",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    for (minutes in listOf(0, 5, 15, 30, 60)) {
                        val selected = minutes == interval
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .background(if (selected) cs.primary.copy(alpha = 0.08f) else Color.Transparent)
                                .selectable(selected = selected, role = Role.RadioButton) {
                                    container.settings.setSyncInterval(minutes)
                                    account.scheduleBackground()
                                    intervalOpen = false
                                }
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(selected, onClick = null)
                            Text(
                                intervalText(minutes),
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (selected) cs.primary else cs.onSurface,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { intervalOpen = false }) { Text("取消") } },
        )
    }

    if (historyOpen) {
        CloudHistorySheet(
            busy = state.historyBusy,
            error = state.error,
            revisions = state.revisions,
            onClearError = account::clearError,
            onPick = { pickedRevision = it },
            onDismiss = { historyOpen = false },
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

@Composable
private fun AccountSubHeader(onBack: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 10.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeaderAction(Icons.AutoMirrored.Filled.ArrowBack, "返回", onBack)
        Text(
            "账号与同步",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp)
                .semantics { heading() },
        )
    }
}

@Composable
private fun AccountIconTile(icon: ImageVector, tint: Color, size: Dp = 32.dp) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val shape = RoundedCornerShape((size.value * 0.3125f).dp)
    Box(
        Modifier
            .size(size)
            .clip(shape)
            .background(tint.copy(alpha = if (dark) 0.20f else 0.12f))
            .border(0.5.dp, tint.copy(alpha = if (dark) 0.34f else 0.22f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.56f))
    }
}

@Composable
private fun AccountIdentityHero(
    state: AccountState,
    networkOn: Boolean,
    interval: Int,
    pending: Boolean,
    onClearError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val a = AppTheme.extra.aurora
    val displayName = state.username.orEmpty().ifBlank { "账号" }
    val initial = displayName.firstOrNull()?.uppercaseChar()?.toString()
    val statusDotColor = when {
        !networkOn -> cs.onSurfaceVariant
        state.error != null -> cs.error
        pending -> cs.secondary
        else -> cs.primary
    }

    Box(
        modifier
            .fillMaxWidth()
            .auroraSurface(MaterialTheme.shapes.extraLarge, a, elevation = 6.dp)
            .padding(18.dp),
    ) {
        OnAurora {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(cs.primary.copy(alpha = if (dark) 0.28f else 0.16f))
                            .border(0.85.dp, a.paneRim, RoundedCornerShape(15.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (initial != null && initial.first().isLetterOrDigit()) {
                            Text(
                                initial,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = cs.primary,
                            )
                        } else {
                            Icon(Icons.Outlined.Person, null, tint = cs.primary, modifier = Modifier.size(24.dp))
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            displayName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = a.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (state.serverUrl.isNotBlank()) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(a.pane)
                                    .border(0.6.dp, a.paneRim, RoundedCornerShape(50))
                                    .padding(horizontal = 10.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    state.serverUrl,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = a.inkMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(a.pane)
                        .border(0.6.dp, a.paneRim, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (state.busy) {
                        CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = a.accent)
                    } else {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(statusDotColor))
                    }
                    Text(
                        syncStatus(state, networkOn, interval, pending),
                        style = MaterialTheme.typography.bodySmall,
                        color = a.inkMuted,
                        modifier = Modifier.weight(1f),
                    )
                }

                state.error?.let { err ->
                    AccountErrorBanner(err, dark = dark, onDismiss = onClearError)
                }
            }
        }
    }
}

@Composable
private fun AccountErrorBanner(
    error: String,
    dark: Boolean,
    onDismiss: (() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(cs.errorContainer.copy(alpha = if (dark) 0.55f else 0.85f))
            .padding(start = 12.dp, end = if (onDismiss != null) 4.dp else 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Outlined.WarningAmber, null, tint = cs.error, modifier = Modifier.size(16.dp))
        Text(error, style = MaterialTheme.typography.bodySmall, color = cs.onErrorContainer, modifier = Modifier.weight(1f))
        if (onDismiss != null) {
            IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Close, "关闭错误提示", tint = cs.onErrorContainer.copy(alpha = 0.78f), modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
private fun CloudHistorySheet(
    busy: Boolean,
    error: String?,
    revisions: List<RemoteMeta>,
    onClearError: () -> Unit,
    onPick: (RemoteMeta) -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    GlassSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AccountIconTile(Icons.Outlined.History, cs.secondary, size = 34.dp)
                Spacer(Modifier.width(10.dp))
                Text("云端历史版本", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, "关闭")
                }
            }
            Text(
                "选择一个云端快照覆盖本机与云端数据。恢复前会自动保留一份本机恢复前副本。",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
            error?.let { err ->
                AccountErrorBanner(err, dark = dark, onDismiss = onClearError)
            }
            when {
                busy -> Row(
                    Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("正在读取云端版本…", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                }
                revisions.isEmpty() -> Box(
                    Modifier.fillMaxWidth().padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("服务器上还没有可恢复的历史版本。", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                }
                else -> Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScrollWithIndicator(rememberScrollState()),
                ) {
                    revisions.forEachIndexed { index, meta ->
                        if (index > 0) RowDivider(0.dp)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable { onPick(meta) }
                                .heightIn(min = 56.dp)
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "版本 ${meta.revision}",
                                    style = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    (meta.updatedAt * 1000).takeIf { it > 0 }?.let(Dates::dateTime) ?: "时间未知",
                                    style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                                    color = cs.onSurfaceVariant,
                                )
                            }
                            Text(
                                sizeText(meta.size),
                                style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                                color = cs.onSurfaceVariant,
                            )
                            Pill("恢复", cs.primary)
                        }
                    }
                }
            }
        }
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
    bytes >= 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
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
                        style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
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

private fun latencyText(ms: Long): String =
    if (ms < 1_000) "$ms ms" else String.format(Locale.US, "%.2f 秒", ms / 1000.0)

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
    var showOld by remember { mutableStateOf(false) }
    var showNew by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }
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
        title = { Text("修改密码", style = MaterialTheme.typography.titleLarge) },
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
                    visualTransformation = if (showOld) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showOld = !showOld }) {
                            Icon(
                                if (showOld) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                if (showOld) "隐藏旧密码" else "显示旧密码",
                            )
                        }
                    },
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
                    visualTransformation = if (showNew) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showNew = !showNew }) {
                            Icon(
                                if (showNew) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                if (showNew) "隐藏新密码" else "显示新密码",
                            )
                        }
                    },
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
                    visualTransformation = if (showConfirm) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showConfirm = !showConfirm }) {
                            Icon(
                                if (showConfirm) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                if (showConfirm) "隐藏确认密码" else "显示确认密码",
                            )
                        }
                    },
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
