package com.assetboard.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.assetboard.BuildConfig
import com.assetboard.data.net.AppUpdater
import com.assetboard.data.net.Release
import com.assetboard.data.net.UpdateState
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.Pill
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.NumberStyle
import java.util.Locale

/** What [UpdateState] reads as in the settings row. */
fun updateSummary(s: UpdateState, current: String): String = when (s) {
    UpdateState.Checking -> "正在检查…"
    UpdateState.UpToDate -> "当前 $current，已是最新"
    is UpdateState.Available -> "发现新版本 ${s.release.version}"
    is UpdateState.Downloading -> if (s.progress < 0) "正在下载 ${s.release.version}…" else "正在下载 ${s.release.version} · ${(s.progress * 100).toInt()}%"
    is UpdateState.Ready -> "${s.release.version} 已下载，点这里安装"
    is UpdateState.Failed -> s.message
    UpdateState.Idle -> "当前 $current"
}

/**
 * The update dialog, over whatever is on screen: from a check in settings, or on start when a
 * new version is out. Closing it while downloading lets the download go on.
 */
@Composable
fun UpdatePrompt() {
    val updater = LocalContainer.current.updater
    val show by updater.prompt.collectAsStateWithLifecycle()
    if (!show) return
    val state by updater.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var canInstall by remember(updater) { mutableStateOf(updater.canInstall()) }
    DisposableEffect(lifecycleOwner, updater) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canInstall = updater.canInstall()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val cs = MaterialTheme.colorScheme
    val openPage: (Release?) -> Unit = { r ->
        val url = r?.page ?: "https://github.com/${BuildConfig.UPDATE_REPO}/releases/latest"
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }
    val s = state
    AlertDialog(
        onDismissRequest = updater::dismiss,
        title = {
            Text(
                when (s) {
                    is UpdateState.Available -> "发现新版本 ${s.release.version}"
                    is UpdateState.Downloading -> "正在下载 ${s.release.version}"
                    is UpdateState.Ready -> if (s.backupFailed != null) "安装前没能备份" else "${s.release.version} 可以安装了"
                    UpdateState.UpToDate -> "已是最新版本"
                    is UpdateState.Failed -> "没能完成"
                    else -> "检查更新"
                },
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = { UpdateBody(s, updater, canInstall) },
        confirmButton = {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                when (s) {
                    is UpdateState.Available -> {
                        UpdatePrimaryButton("下载更新") { updater.download(s.release) }
                        FlowRow(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            TextButton(onClick = { updater.ignore(s.release) }) {
                                Text("跳过这版", color = cs.onSurfaceVariant)
                            }
                            TextButton(onClick = updater::dismiss) {
                                Text("稍后", color = cs.onSurfaceVariant)
                            }
                        }
                    }
                    is UpdateState.Downloading -> {
                        UpdatePrimaryButton("后台下载", onClick = updater::dismiss)
                        TextButton(onClick = updater::cancel) {
                            Text("取消下载", color = cs.error)
                        }
                    }
                    is UpdateState.Ready -> if (s.backupFailed != null) {
                        UpdatePrimaryButton("重试备份") { updater.install(s.file) }
                        FlowRow(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            TextButton(onClick = { updater.install(s.file, skipBackup = true) }) {
                                Text("不备份，仍然安装", color = cs.error)
                            }
                            TextButton(onClick = updater::dismiss) {
                                Text("稍后", color = cs.onSurfaceVariant)
                            }
                        }
                    } else {
                        UpdatePrimaryButton(if (canInstall) "安装更新" else "去允许安装") {
                            updater.install(s.file)
                        }
                        TextButton(onClick = updater::dismiss) {
                            Text("稍后", color = cs.onSurfaceVariant)
                        }
                    }
                    is UpdateState.Failed -> {
                        UpdatePrimaryButton("重试") {
                            // A package that was already downloaded is installed as it is, not fetched again.
                            when {
                                s.file != null -> updater.install(s.file, skipBackup = true)
                                s.release != null -> updater.download(s.release)
                                else -> updater.checkNow()
                            }
                        }
                        FlowRow(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            TextButton(onClick = { openPage(s.release) }) {
                                Text("用浏览器下载")
                            }
                            TextButton(onClick = updater::dismiss) {
                                Text("关闭", color = cs.onSurfaceVariant)
                            }
                        }
                    }
                    UpdateState.Checking -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = updater::cancel) { Text("取消") }
                    }
                    else -> UpdatePrimaryButton("好", onClick = updater::dismiss)
                }
            }
        },
    )
}

@Composable
private fun UpdatePrimaryButton(label: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        interactionSource = interaction,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .pressScale(interaction, 0.97f),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun UpdateBody(s: UpdateState, updater: AppUpdater, canInstall: Boolean) {
    val cs = MaterialTheme.colorScheme
    val current = updater.currentVersion
    when (s) {
        UpdateState.Checking, UpdateState.Idle -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(12.dp))
            Text("正在查看最新版本…")
        }
        UpdateState.UpToDate -> Text("当前 $current 就是最新的。")
        is UpdateState.Available -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(cs.primary.copy(alpha = 0.12f))
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                ) {
                    Text(
                        "$current → ${s.release.version}",
                        style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                        fontWeight = FontWeight.SemiBold,
                        color = cs.primary,
                    )
                }
                s.release.size.takeIf { it > 0 }?.let { bytes ->
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(cs.surfaceContainerHigh)
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                    ) {
                        Text(
                            megabytes(bytes),
                            style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
            }
            if (releaseNotes(s.release.notes).isNotEmpty()) {
                ReleaseNotesBox(s.release.notes)
            }
            Text("覆盖安装，本机数据与设置都会保留。", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        is UpdateState.Downloading -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (s.progress < 0) {
                LinearProgressIndicator(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)))
            } else {
                LinearProgressIndicator({ s.progress }, Modifier.fillMaxWidth().clip(RoundedCornerShape(50)))
            }
            Text(
                (if (s.progress < 0) "" else "${(s.progress * 100).toInt()}% · ") + "可以先关掉这个窗口，下载会在后台继续",
                style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                color = cs.onSurfaceVariant,
            )
        }
        is UpdateState.Ready -> if (s.backupFailed != null) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("备份没有写成：${s.backupFailed}")
            Text(
                "安装没有开始。可以先在设置里重新选择备份目录、手动备份一次，再回来安装；也可以不备份直接安装，覆盖安装通常不影响数据。",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("安装包已校验：是本应用、版本更新、签名一致。")
            Text(
                "安装前会先备份一次（已设置备份目录时），再打开系统的安装界面。" +
                    if (!canInstall) "\n\n第一次需要在系统页面里允许本应用「安装未知应用」，允许后返回即可直接点击「安装更新」。" else "",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        }
        is UpdateState.Failed -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(s.message)
            Text(
                "也可以在浏览器打开发布页下载安装包。下载较慢时，到设置的「下载镜像」中测速或切换镜像。",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        }
    }
}

private sealed interface NoteLine {
    data class Heading(val text: String) : NoteLine
    data class Bullet(val text: String) : NoteLine
    data class Plain(val text: String) : NoteLine
}

@Composable
private fun ReleaseNotesBox(rawMd: String) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val lines = remember(rawMd) {
        rawMd.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { line ->
                val clean = line.replace("**", "").replace("`", "")
                when {
                    clean.startsWith("#") -> NoteLine.Heading(clean.trimStart('#').trim())
                    clean.startsWith("- ") || clean.startsWith("* ") -> NoteLine.Bullet(clean.drop(2).trim())
                    else -> NoteLine.Plain(clean)
                }
            }
            .toList()
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(cs.surfaceContainerHigh.copy(alpha = if (dark) 0.72f else 0.84f))
            .border(0.5.dp, cs.outlineVariant.copy(alpha = 0.55f), MaterialTheme.shapes.medium)
            .heightIn(max = 240.dp)
            .verticalScrollWithIndicator(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        lines.forEachIndexed { idx, item ->
            when (item) {
                is NoteLine.Heading -> Text(
                    item.text,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface,
                    modifier = if (idx > 0) Modifier.padding(top = 6.dp) else Modifier,
                )
                is NoteLine.Bullet -> Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        Modifier
                            .padding(top = 6.dp)
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(cs.primary),
                    )
                    Text(
                        item.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                }
                is NoteLine.Plain -> Text(
                    item.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
        }
    }
}

private fun megabytes(bytes: Long): String = String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)

/** The release's Markdown as plain lines: headings and emphasis marks dropped, list items as bullets. */
internal fun releaseNotes(md: String): String = md.lineSequence()
    .map { it.trimEnd() }
    .map { l ->
        val t = l.trimStart()
        when {
            t.startsWith("#") -> t.trimStart('#').trim()
            t.startsWith("- ") || t.startsWith("* ") -> "• " + t.drop(2)
            else -> l
        }.replace("**", "").replace("`", "")
    }
    .joinToString("\n")
    .replace(Regex("\n{3,}"), "\n\n")
    .trim()

/**
 * Where the update is downloaded from: GitHub itself or one of the accelerators in common use,
 * each with its measured speed once tested; a tap picks one, 测速 times them all and picks the
 * fastest. A prefix of one's own goes in the field at the bottom. The signature check before an
 * install is what makes any of them safe.
 */
@Composable
fun MirrorDialog(updater: AppUpdater, onDismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val current by updater.mirrorState.collectAsStateWithLifecycle()
    val speeds by updater.mirrorSpeeds.collectAsStateWithLifecycle()
    val testing by updater.testingMirrors.collectAsStateWithLifecycle()
    val networkOn by LocalContainer.current.settings.networkEnabled.collectAsStateWithLifecycle()
    val known = AppUpdater.MIRRORS.any { it.prefix == current }
    var custom by rememberSaveable { mutableStateOf(if (known) "" else current) }
    var customOpen by rememberSaveable { mutableStateOf(!known) }
    val best = speeds.filterValues { it >= 0 }.minByOrNull { it.value }?.key
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("下载镜像", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScrollWithIndicator(rememberScrollState())) {
                Text(
                    if (networkOn) "国内直连 GitHub 常常很慢，选一个加速镜像，或测速自动挑选最快的。安装前会校验签名，镜像改不了安装包。"
                    else "联网已关闭；打开后才能测速和下载。",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
                FilledTonalButton(
                    onClick = { updater.testMirrors() },
                    enabled = networkOn && !testing,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp).heightIn(min = 44.dp),
                ) {
                    if (testing) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("正在测速…")
                    } else {
                        Icon(Icons.Outlined.Speed, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (speeds.isEmpty()) "测速并选最快的" else "再测一次")
                    }
                }
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    AppUpdater.MIRRORS.forEach { m ->
                        val picked = current == m.prefix && !customOpen
                        val ms = speeds[m.prefix]
                        val isBest = ms != null && ms >= 0 && m.prefix == best
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (picked) cs.primary.copy(alpha = 0.10f) else Color.Transparent)
                                .selectable(selected = picked, role = Role.RadioButton) {
                                    customOpen = false
                                    updater.mirror = m.prefix
                                }
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioDot(picked)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                m.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (picked) cs.primary else cs.onSurface,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (isBest) {
                                Pill("最快", cs.primary)
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(
                                when {
                                    ms == null -> if (testing) "…" else ""
                                    ms < 0 -> "不可用"
                                    else -> "$ms ms"
                                },
                                style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                                color = when {
                                    ms == null -> cs.outline
                                    ms < 0 -> cs.error
                                    isBest -> cs.primary
                                    else -> cs.onSurfaceVariant
                                },
                                fontWeight = if (isBest) FontWeight.SemiBold else null,
                            )
                        }
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (customOpen) cs.primary.copy(alpha = 0.10f) else Color.Transparent)
                            .selectable(selected = customOpen, role = Role.RadioButton) {
                                customOpen = true
                            }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioDot(customOpen)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "自定义前缀",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (customOpen) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (customOpen) cs.primary else cs.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (customOpen) {
                    OutlinedTextField(
                        value = custom,
                        onValueChange = { custom = it.trim() },
                        singleLine = true,
                        placeholder = { Text("https://example.com/") },
                        supportingText = { Text("以 https:// 开头、/ 结尾，下载地址接在后面", style = MaterialTheme.typography.labelSmall) },
                        isError = custom.isNotEmpty() && !custom.startsWith("https://"),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                        shape = FieldShape,
                        colors = glassFieldColors(),
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    )
                }
            }
        },
        confirmButton = {
            if (customOpen) {
                TextButton(
                    onClick = { updater.mirror = custom; onDismiss() },
                    enabled = custom.startsWith("https://"),
                ) { Text("保存") }
            } else {
                TextButton(onClick = onDismiss) { Text("完成") }
            }
        },
        dismissButton = { if (customOpen) TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun RadioDot(on: Boolean) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier.size(18.dp).clip(CircleShape).border(if (on) 5.dp else 1.6.dp, if (on) cs.primary else cs.outline, CircleShape),
    )
}
