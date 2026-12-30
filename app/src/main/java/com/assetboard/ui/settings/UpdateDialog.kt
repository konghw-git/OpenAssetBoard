package com.assetboard.ui.settings

import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.LocalAmbient
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.Pill
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SheetCloseButton
import com.assetboard.ui.components.SheetGroupCard
import com.assetboard.ui.components.SheetHeader
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.components.rememberSheetAction
import com.assetboard.ui.components.rememberSheetDismiss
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
 * Branded Liquid Glass update modal over whatever is on screen: dual-tone update emblem, smooth
 * [animateContentSize] state transitions, animated download progress track, and >=48dp capsule actions.
 * Closing while downloading lets the download continue in background.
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
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()
    val openPage: (Release?) -> Unit = { r ->
        val url = r?.page ?: "https://github.com/${BuildConfig.UPDATE_REPO}/releases/latest"
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
    }
    val s = state

    val targetAccent = when (s) {
        is UpdateState.Failed -> cs.error
        is UpdateState.Ready -> if (s.backupFailed != null) cs.error else cs.primary
        is UpdateState.Downloading, UpdateState.Checking, UpdateState.Idle -> cs.tertiary
        else -> cs.primary
    }
    val accent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = if (reducedMotion) snap() else tween(Motion.SHORT),
        label = "updateAccent",
    )
    val headerIcon = when (s) {
        is UpdateState.Failed -> Icons.Outlined.WarningAmber
        is UpdateState.Ready -> if (s.backupFailed != null) Icons.Outlined.WarningAmber else Icons.Outlined.CheckCircle
        UpdateState.UpToDate -> Icons.Outlined.CheckCircle
        else -> Icons.Outlined.SystemUpdate
    }
    val titleText = when (s) {
        is UpdateState.Available -> "发现新版本 ${s.release.version}"
        is UpdateState.Downloading -> "正在下载 ${s.release.version}"
        is UpdateState.Ready -> if (s.backupFailed != null) "安装前没能备份" else "${s.release.version} 可以安装了"
        UpdateState.UpToDate -> "已是最新版本"
        is UpdateState.Failed -> "没能完成"
        else -> "检查更新"
    }

    val entrance = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (!reducedMotion) entrance.animateTo(1f, Motion.soft()) else entrance.snapTo(1f)
    }

    val dialogShape = RoundedCornerShape(26.dp)
    val surfaceColor = if (dark) cs.surfaceContainerHigh else cs.surfaceContainerLowest
    val rimTop = if (dark) Color(0x38FFFFFF) else Color(0xF0FFFFFF)
    val rimMid = accent.copy(alpha = if (dark) 0.28f else 0.20f)
    val rimBottom = if (dark) Color(0x12FFFFFF) else cs.outlineVariant.copy(alpha = 0.45f)

    Dialog(
        onDismissRequest = updater::dismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        CompositionLocalProvider(LocalAmbient provides null) {
            Column(
                Modifier
                    .padding(horizontal = 22.dp, vertical = 16.dp)
                    .widthIn(min = 280.dp, max = 396.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val p = entrance.value
                        alpha = (0.35f + 0.65f * p).coerceIn(0f, 1f)
                        val scale = 0.94f + 0.06f * p
                        scaleX = scale
                        scaleY = scale
                    }
                    .shadow(
                        elevation = 20.dp,
                        shape = dialogShape,
                        ambientColor = Color.Black.copy(alpha = if (dark) 0.55f else 0.16f),
                        spotColor = Color.Black.copy(alpha = if (dark) 0.65f else 0.22f),
                    )
                    .clip(dialogShape)
                    .background(surfaceColor)
                    .drawBehind {
                        if (size.width > 0f && size.height > 0f) {
                            drawRect(
                                Brush.verticalGradient(
                                    0f to accent.copy(alpha = if (dark) 0.15f else 0.09f),
                                    0.36f to Color.Transparent,
                                ),
                            )
                            val center = Offset(size.width * 0.84f, 0f)
                            val radius = size.width * 0.72f
                            drawCircle(
                                Brush.radialGradient(
                                    listOf(accent.copy(alpha = if (dark) 0.18f else 0.11f), Color.Transparent),
                                    center = center,
                                    radius = radius,
                                ),
                                radius = radius,
                                center = center,
                            )
                        }
                    }
                    .border(
                        width = 0.75.dp,
                        brush = Brush.linearGradient(listOf(rimTop, rimMid, rimBottom)),
                        shape = dialogShape,
                    )
                    .animateContentSize(Motion.soft())
                    .padding(start = 20.dp, end = 14.dp, top = 16.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val badgeShape = RoundedCornerShape(13.dp)
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(badgeShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        accent.copy(alpha = if (dark) 0.28f else 0.18f),
                                        accent.copy(alpha = if (dark) 0.12f else 0.07f),
                                    ),
                                ),
                            )
                            .border(0.75.dp, accent.copy(alpha = if (dark) 0.40f else 0.26f), badgeShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(headerIcon, contentDescription = null, tint = accent, modifier = Modifier.size(21.dp))
                    }
                    Text(
                        titleText,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    SheetCloseButton(
                        onClick = if (s == UpdateState.Checking) updater::cancel else updater::dismiss,
                        description = "关闭更新提示",
                    )
                }

                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScrollWithIndicator(rememberScrollState())
                        .padding(end = 6.dp),
                ) {
                    UpdateBody(s, updater, accent, canInstall)
                }

                Column(
                    Modifier.fillMaxWidth().padding(end = 6.dp, top = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when (s) {
                        is UpdateState.Available -> {
                            UpdatePrimaryButton("下载更新", accent = cs.primary) { updater.download(s.release) }
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                UpdateSecondaryButton(
                                    label = "跳过这版",
                                    modifier = Modifier.weight(1f),
                                    onClick = { updater.ignore(s.release) },
                                )
                                UpdateSecondaryButton(
                                    label = "稍后",
                                    modifier = Modifier.weight(1f),
                                    onClick = updater::dismiss,
                                )
                            }
                        }
                        is UpdateState.Downloading -> {
                            UpdatePrimaryButton("后台下载", accent = cs.tertiary, onClick = updater::dismiss)
                            UpdateSecondaryButton(
                                label = "取消下载",
                                destructive = true,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = updater::cancel,
                            )
                        }
                        is UpdateState.Ready -> if (s.backupFailed != null) {
                            UpdatePrimaryButton("重试备份", accent = cs.primary) { updater.install(s.file) }
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                UpdateSecondaryButton(
                                    label = "不备份，仍然安装",
                                    destructive = true,
                                    modifier = Modifier.weight(1.25f),
                                    onClick = { updater.install(s.file, skipBackup = true) },
                                )
                                UpdateSecondaryButton(
                                    label = "稍后",
                                    modifier = Modifier.weight(0.75f),
                                    onClick = updater::dismiss,
                                )
                            }
                        } else {
                            UpdatePrimaryButton(
                                label = if (canInstall) "安装更新" else "去允许安装",
                                accent = cs.primary,
                            ) {
                                updater.install(s.file)
                            }
                            UpdateSecondaryButton(
                                label = "稍后",
                                modifier = Modifier.fillMaxWidth(),
                                onClick = updater::dismiss,
                            )
                        }
                        is UpdateState.Failed -> {
                            UpdatePrimaryButton("重试", accent = cs.primary) {
                                when {
                                    s.file != null -> updater.install(s.file, skipBackup = true)
                                    s.release != null -> updater.download(s.release)
                                    else -> updater.checkNow()
                                }
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                UpdateSecondaryButton(
                                    label = "用浏览器下载",
                                    modifier = Modifier.weight(1.2f),
                                    onClick = { openPage(s.release) },
                                )
                                UpdateSecondaryButton(
                                    label = "关闭",
                                    modifier = Modifier.weight(0.8f),
                                    onClick = updater::dismiss,
                                )
                            }
                        }
                        UpdateState.Checking -> UpdateSecondaryButton(
                            label = "取消",
                            modifier = Modifier.fillMaxWidth(),
                            onClick = updater::cancel,
                        )
                        else -> UpdatePrimaryButton("好", accent = cs.primary, onClick = updater::dismiss)
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdatePrimaryButton(
    label: String,
    accent: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val ink = when (accent) {
        cs.tertiary -> cs.onTertiary
        cs.error -> cs.onError
        else -> cs.onPrimary
    }
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        interactionSource = interaction,
        colors = ButtonDefaults.buttonColors(
            containerColor = accent,
            contentColor = ink,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .pressScale(interaction, 0.97f),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun UpdateSecondaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    val bg = if (destructive) {
        cs.error.copy(alpha = if (dark) 0.14f else 0.08f)
    } else {
        cs.onSurface.copy(alpha = if (dark) 0.08f else 0.05f)
    }
    val border = if (destructive) {
        cs.error.copy(alpha = 0.28f)
    } else {
        cs.outlineVariant.copy(alpha = 0.55f)
    }
    Box(
        modifier
            .heightIn(min = 48.dp)
            .pressScale(source, 0.96f)
            .clip(shape)
            .background(bg)
            .border(0.65.dp, border, shape)
            .clickable(
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (destructive) cs.error else cs.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun UpdateBody(s: UpdateState, updater: AppUpdater, accent: Color, canInstall: Boolean) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()
    val current = updater.currentVersion
    when (s) {
        UpdateState.Checking, UpdateState.Idle -> Row(
            Modifier.padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = accent)
            Spacer(Modifier.width(12.dp))
            Text("正在查看最新版本…", style = MaterialTheme.typography.bodyMedium)
        }
        UpdateState.UpToDate -> Text(
            "当前 $current 就是最新的。",
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant,
        )
        is UpdateState.Available -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(cs.primary.copy(alpha = if (dark) 0.18f else 0.11f))
                        .border(0.6.dp, cs.primary.copy(alpha = 0.28f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 3.5.dp),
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
                            .background(cs.onSurface.copy(alpha = if (dark) 0.09f else 0.055f))
                            .padding(horizontal = 9.dp, vertical = 3.5.dp),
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
            if (s.progress < 0f) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                    color = accent,
                    trackColor = accent.copy(alpha = 0.15f),
                )
            } else {
                val smoothProgress by animateFloatAsState(
                    targetValue = s.progress.coerceIn(0f, 1f),
                    animationSpec = if (reducedMotion) snap() else Motion.soft(),
                    label = "downloadProgress",
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "下载进度",
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "${(s.progress * 100).toInt()}%",
                        style = MaterialTheme.typography.titleSmall.merge(NumberStyle),
                        fontWeight = FontWeight.Bold,
                        color = accent,
                    )
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(accent.copy(alpha = if (dark) 0.18f else 0.12f)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(smoothProgress)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(50))
                            .background(Brush.horizontalGradient(listOf(accent, cs.primary))),
                    )
                }
            }
            Text(
                "可以先关掉这个窗口，下载会在后台继续。",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        }
        is UpdateState.Ready -> if (s.backupFailed != null) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("备份没有写成：${s.backupFailed}", style = MaterialTheme.typography.bodyMedium)
            Text(
                "安装没有开始。可以先在设置里重新选择备份目录、手动备份一次，再回来安装；也可以不备份直接安装，覆盖安装通常不影响数据。",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("安装包已校验：是本应用、版本更新、签名一致。", style = MaterialTheme.typography.bodyMedium)
            Text(
                "安装前会先备份一次（已设置备份目录时），再打开系统的安装界面。" +
                    if (!canInstall) "\n\n第一次需要在系统页面里允许本应用「安装未知应用」，允许后返回即可直接点击「安装更新」。" else "",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        }
        is UpdateState.Failed -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(s.message, style = MaterialTheme.typography.bodyMedium, color = cs.error)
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
    val shape = RoundedCornerShape(16.dp)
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
            .clip(shape)
            .background(if (dark) cs.surfaceContainer.copy(alpha = 0.72f) else cs.surfaceContainerLow)
            .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), shape)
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
 * Download mirror selector & speed tester upgraded to [GlassSheet] with unified single-choice
 * highlight rows, checkmark badges, and smooth [AnimatedVisibility] custom prefix editor.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MirrorDialog(updater: AppUpdater, onDismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val accent = cs.tertiary
    val current by updater.mirrorState.collectAsStateWithLifecycle()
    val speeds by updater.mirrorSpeeds.collectAsStateWithLifecycle()
    val testing by updater.testingMirrors.collectAsStateWithLifecycle()
    val networkOn by LocalContainer.current.settings.networkEnabled.collectAsStateWithLifecycle()
    val known = AppUpdater.MIRRORS.any { it.prefix == current }
    var custom by rememberSaveable { mutableStateOf(if (known) "" else current) }
    var customOpen by rememberSaveable { mutableStateOf(!known) }
    val best = speeds.filterValues { it >= 0 }.minByOrNull { it.value }?.key

    GlassSheet(onDismissRequest = onDismiss, accent = accent) {
        val dismiss = rememberSheetDismiss(onDismiss)
        val runAfterHide = rememberSheetAction()
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp)
                .imePadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = "下载镜像",
                subtitle = if (networkOn) {
                    "安装前严格校验 APK 签名，切换加速镜像安全可靠"
                } else {
                    "联网已关闭；开启后可测速和下载更新"
                },
                icon = Icons.Outlined.Speed,
                accent = accent,
                onClose = dismiss,
            )

            val testSource = remember { MutableInteractionSource() }
            FilledTonalButton(
                onClick = { updater.testMirrors() },
                enabled = networkOn && !testing,
                shape = RoundedCornerShape(50),
                interactionSource = testSource,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .pressScale(testSource, 0.97f),
            ) {
                if (testing) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("正在测速…", style = MaterialTheme.typography.labelLarge)
                } else {
                    Icon(Icons.Outlined.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (speeds.isEmpty()) "测速并自动挑选最快源" else "再测一次",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            SheetGroupCard(contentPadding = PaddingValues(6.dp)) {
                Column(Modifier.selectableGroup()) {
                    AppUpdater.MIRRORS.forEachIndexed { idx, m ->
                        val picked = current == m.prefix && !customOpen
                        if (idx > 0 && !picked) {
                            RowDivider(startIndent = 14.dp)
                        }
                        val ms = speeds[m.prefix]
                        val isBest = ms != null && ms >= 0 && m.prefix == best
                        MirrorOptionRow(
                            title = m.name,
                            picked = picked,
                            isBest = isBest,
                            speedText = when {
                                ms == null -> if (testing) "…" else ""
                                ms < 0 -> "不可用"
                                else -> "$ms ms"
                            },
                            speedFailed = ms != null && ms < 0,
                            onSelect = {
                                customOpen = false
                                updater.mirror = m.prefix
                            },
                        )
                    }
                    if (!customOpen) {
                        RowDivider(startIndent = 14.dp)
                    }
                    MirrorOptionRow(
                        title = "自定义前缀",
                        picked = customOpen,
                        isBest = false,
                        speedText = "",
                        speedFailed = false,
                        onSelect = { customOpen = true },
                    )
                }
            }

            AnimatedVisibility(
                visible = customOpen,
                enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
            ) {
                OutlinedTextField(
                    value = custom,
                    onValueChange = { custom = it.trim() },
                    singleLine = true,
                    label = { Text("自定义镜像前缀") },
                    placeholder = { Text("https://example.com/") },
                    supportingText = {
                        Text(
                            "以 https:// 开头、/ 结尾，下载地址接在后面",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                    isError = custom.isNotEmpty() && !custom.startsWith("https://"),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    shape = FieldShape,
                    colors = glassFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (customOpen) {
                    val cancelSource = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .pressScale(cancelSource, 0.96f)
                            .clip(RoundedCornerShape(50))
                            .background(cs.onSurface.copy(alpha = if (dark) 0.09f else 0.055f))
                            .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(50))
                            .clickable(
                                interactionSource = cancelSource,
                                indication = LocalIndication.current,
                                role = Role.Button,
                                onClick = dismiss,
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("取消", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                    }
                    val saveSource = remember { MutableInteractionSource() }
                    Button(
                        onClick = {
                            val saved = custom
                            runAfterHide {
                                updater.mirror = saved
                                onDismiss()
                            }
                        },
                        enabled = custom.startsWith("https://"),
                        shape = RoundedCornerShape(50),
                        interactionSource = saveSource,
                        modifier = Modifier
                            .weight(1.2f)
                            .heightIn(min = 48.dp)
                            .pressScale(saveSource, 0.96f),
                    ) {
                        Text("保存", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    val doneSource = remember { MutableInteractionSource() }
                    Button(
                        onClick = dismiss,
                        shape = RoundedCornerShape(50),
                        interactionSource = doneSource,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .pressScale(doneSource, 0.97f),
                    ) {
                        Text("完成", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun MirrorOptionRow(
    title: String,
    picked: Boolean,
    isBest: Boolean,
    speedText: String,
    speedFailed: Boolean,
    onSelect: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val rowSource = remember { MutableInteractionSource() }
    val rowShape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .pressScale(rowSource, 0.985f)
            .clip(rowShape)
            .background(
                if (picked) cs.primary.copy(alpha = if (dark) 0.18f else 0.10f)
                else Color.Transparent,
            )
            .then(
                if (picked) Modifier.border(0.75.dp, cs.primary.copy(alpha = 0.35f), rowShape)
                else Modifier,
            )
            .selectable(
                selected = picked,
                interactionSource = rowSource,
                indication = LocalIndication.current,
                role = Role.RadioButton,
                onClick = onSelect,
            )
            .heightIn(min = 50.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Medium,
            color = if (picked) cs.primary else cs.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (isBest) {
            Pill("最快", cs.primary)
        }
        if (speedText.isNotEmpty()) {
            Text(
                speedText,
                style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                color = when {
                    speedFailed -> cs.error
                    isBest -> cs.primary
                    else -> cs.onSurfaceVariant
                },
                fontWeight = if (isBest) FontWeight.SemiBold else FontWeight.Medium,
            )
        }
        if (picked) {
            Box(
                Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(cs.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = "已选中",
                    tint = cs.onPrimary,
                    modifier = Modifier.size(14.dp),
                )
            }
        } else {
            Box(
                Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .border(1.4.dp, cs.outline.copy(alpha = 0.45f), CircleShape),
            )
        }
    }
}
