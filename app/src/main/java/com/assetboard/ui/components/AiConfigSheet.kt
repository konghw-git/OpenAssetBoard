package com.assetboard.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.assetboard.data.SettingsStore
import com.assetboard.data.ai.AiEndpoint
import com.assetboard.data.ai.AiGateway
import com.assetboard.ui.LocalContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AiProviderPreset(
    val label: String,
    val baseUrl: String,
    val model: String,
)

val AI_PROVIDER_PRESETS = listOf(
    AiProviderPreset("百炼 · Qwen", "https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen-plus"),
    AiProviderPreset("百炼 · 视觉", "https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen-vl-plus"),
    AiProviderPreset("DeepSeek 对话", "https://api.deepseek.com/v1", "deepseek-chat"),
    AiProviderPreset("DeepSeek 思考", "https://api.deepseek.com/v1", "deepseek-reasoner"),
    AiProviderPreset("硅基流动", "https://api.siliconflow.cn/v1", "deepseek-ai/DeepSeek-V3"),
    AiProviderPreset("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
)

/** Heuristic check for common text-only chat/reasoning models that reject `image_url` vision payloads. */
fun isTextOnlyAiModel(raw: String): Boolean {
    val m = raw.trim().lowercase()
    if (m.isEmpty()) return false
    val visionTokens = listOf(
        "-vl", "_vl", "vl-", "vision", "omni", "qvq", "janus",
        "gpt-4o", "gpt-4.1", "gpt-5", "gemini", "claude-3", "claude-4", "claude-sonnet", "claude-opus",
        "pixtral", "internvl", "minicpm-v", "glm-4v",
    )
    if (visionTokens.any { it in m }) return false
    val textOnlyTokens = listOf(
        "deepseek-chat", "deepseek-reasoner", "deepseek-v3", "deepseek-r1", "deepseek-coder",
        "qwen-plus", "qwen-turbo", "qwen-max", "qwen-long", "qwq",
        "glm-4-air", "glm-4-flash", "moonshot-v1",
    )
    return textOnlyTokens.any { it in m }
}

private data class ProbeState(
    val running: Boolean = false,
    val ok: Boolean? = null,
    val detail: String? = null,
)

/**
 * Reusable bottom sheet for configuring the account-bound AI assistant. Can be opened from
 * Settings or inline whenever an editor AI button is tapped before an API key is configured.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AiConfigSheet(
    onDismiss: () -> Unit,
    onSaved: () -> Unit = {},
    preferVision: Boolean = false,
) {
    val container = LocalContainer.current
    val settings = container.settings
    val account by container.account.state.collectAsStateWithLifecycle()
    val networkOn by settings.networkEnabled.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val aiTint = if (dark) Color(0xFF9AA8FF) else Color(0xFF5B6CE2)

    var apiKey by rememberSaveable { mutableStateOf(settings.aiApiKey.value) }
    var baseUrl by rememberSaveable { mutableStateOf(settings.aiBaseUrl.value.ifBlank { SettingsStore.DEFAULT_AI_BASE_URL }) }
    var model by rememberSaveable { mutableStateOf(settings.aiModel.value.ifBlank { SettingsStore.DEFAULT_AI_MODEL }) }
    var showKey by rememberSaveable { mutableStateOf(false) }

    val trimmedUrl = baseUrl.trim()
    val urlInvalid = trimmedUrl.isNotEmpty() &&
        !trimmedUrl.startsWith("http://", ignoreCase = true) &&
        !trimmedUrl.startsWith("https://", ignoreCase = true)
    val saveInteraction = remember { MutableInteractionSource() }

    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    GlassSheet(onDismissRequest = onDismiss, sheetState = sheetState, accent = aiTint) {
        val cancelDismiss = rememberSheetDismiss(onDismiss)
        val runAfterHide = rememberSheetAction(onDismiss)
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
                title = "AI 助手配置",
                icon = Icons.Outlined.AutoAwesome,
                accent = aiTint,
                closeDescription = "关闭",
                onClose = cancelDismiss,
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(aiTint.copy(alpha = if (dark) 0.16f else 0.09f))
                    .border(0.65.dp, aiTint.copy(alpha = if (dark) 0.30f else 0.20f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (account.signedIn) Icons.Outlined.CloudDone else Icons.Outlined.Devices,
                    contentDescription = null,
                    tint = aiTint,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (account.signedIn) {
                        "配置保存在本机，账号同步时会与 ${account.username.orEmpty()} 的云端配置对齐"
                    } else {
                        "加密保存在本机 · 登录账号后自动与账号绑定同步"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = aiTint,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("快捷预设", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AI_PROVIDER_PRESETS.forEach { preset ->
                        val selected = trimmedUrl.trimEnd('/') == preset.baseUrl && model.trim() == preset.model
                        val chipSource = remember { MutableInteractionSource() }
                        val chipShape = RoundedCornerShape(50)
                        val chipBg by animateColorAsState(
                            if (selected) aiTint.copy(alpha = if (dark) 0.24f else 0.13f)
                            else cs.onSurface.copy(alpha = if (dark) 0.07f else 0.045f),
                            tween(Motion.SHORT),
                            label = "aiPresetBg",
                        )
                        val chipBorder by animateColorAsState(
                            if (selected) aiTint.copy(alpha = if (dark) 0.55f else 0.42f)
                            else cs.outlineVariant.copy(alpha = 0.55f),
                            tween(Motion.SHORT),
                            label = "aiPresetBorder",
                        )
                        val chipFg by animateColorAsState(
                            if (selected) aiTint else cs.onSurfaceVariant,
                            tween(Motion.SHORT),
                            label = "aiPresetFg",
                        )
                        Box(
                            Modifier
                                .heightIn(min = 48.dp)
                                .clip(chipShape)
                                .clickable(
                                    interactionSource = chipSource,
                                    indication = LocalIndication.current,
                                    role = Role.RadioButton,
                                ) {
                                    baseUrl = preset.baseUrl
                                    model = preset.model
                                }
                                .semantics { this.selected = selected },
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                Modifier
                                    .pressScale(chipSource, 0.95f)
                                    .clip(chipShape)
                                    .background(chipBg)
                                    .border(if (selected) 1.dp else 0.65.dp, chipBorder, chipShape)
                                    .padding(horizontal = 13.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                if (selected) {
                                    Icon(Icons.Default.Check, null, tint = chipFg, modifier = Modifier.size(14.dp))
                                }
                                Text(
                                    preset.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = chipFg,
                                )
                            }
                        }
                    }
                }
            }

            SheetGroupCard(contentPadding = PaddingValues(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("API Key") },
                        placeholder = { Text("sk-…") },
                        singleLine = true,
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (apiKey.isNotEmpty()) {
                                    IconButton(onClick = { apiKey = "" }) {
                                        Icon(Icons.Default.Close, "清空")
                                    }
                                }
                                IconButton(onClick = { showKey = !showKey }) {
                                    Icon(
                                        if (showKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        if (showKey) "隐藏密钥" else "显示密钥",
                                    )
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = FieldShape,
                        colors = glassFieldColors(),
                    )

                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text("接口地址（OpenAI 兼容）") },
                        placeholder = { Text(SettingsStore.DEFAULT_AI_BASE_URL) },
                        singleLine = true,
                        isError = urlInvalid,
                        supportingText = if (urlInvalid) {
                            { Text("接口地址需以 http:// 或 https:// 开头") }
                        } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth(),
                        shape = FieldShape,
                        colors = glassFieldColors(),
                    )

                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it },
                        label = { Text("模型名称") },
                        placeholder = { Text(SettingsStore.DEFAULT_AI_MODEL) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth(),
                        shape = FieldShape,
                        colors = glassFieldColors(),
                    )

                    if (isTextOnlyAiModel(model)) {
                        val canOneTapBailianVl = trimmedUrl.contains("dashscope.aliyuncs.com", ignoreCase = true)
                        val hintShape = RoundedCornerShape(12.dp)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(hintShape)
                                .background(
                                    if (preferVision) aiTint.copy(alpha = if (dark) 0.18f else 0.11f)
                                    else cs.onSurface.copy(alpha = if (dark) 0.07f else 0.045f),
                                )
                                .border(
                                    0.65.dp,
                                    if (preferVision) aiTint.copy(alpha = if (dark) 0.34f else 0.24f)
                                    else cs.outlineVariant.copy(alpha = 0.45f),
                                    hintShape,
                                )
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                "当前为纯文本模型；如需使用「识图」识别账单或截图，建议切换至支持视觉的模型（如 qwen-vl-plus、gpt-4o-mini）。",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            if (canOneTapBailianVl) {
                                TextButton(
                                    onClick = { model = "qwen-vl-plus" },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                ) {
                                    Text("切至视觉", style = MaterialTheme.typography.labelMedium, color = aiTint)
                                }
                            }
                        }
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = cs.outlineVariant.copy(alpha = 0.45f))

                    // Each draft owns its request and result. Editing a field disposes both.
                    key(apiKey, baseUrl, model, networkOn) {
                        ConnectionProbe(container.ai, AiEndpoint(apiKey, baseUrl, model), networkOn, urlInvalid, aiTint)
                    }
                }
            }

            Spacer(Modifier.height(2.dp))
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
                        .pressScale(cancelSource, 0.97f)
                        .clip(pillShape)
                        .background(cs.onSurface.copy(alpha = if (dark) 0.08f else 0.05f))
                        .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), pillShape)
                        .clickable(
                            interactionSource = cancelSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                            onClick = cancelDismiss,
                        )
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "取消",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                    )
                }
                Button(
                    onClick = {
                        settings.setAiConfig(
                            apiKey,
                            trimmedUrl.ifEmpty { SettingsStore.DEFAULT_AI_BASE_URL },
                            model.trim().ifEmpty { SettingsStore.DEFAULT_AI_MODEL },
                        )
                        runAfterHide {
                            onSaved()
                            onDismiss()
                        }
                    },
                    enabled = !urlInvalid,
                    shape = pillShape,
                    interactionSource = saveInteraction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = aiTint,
                        contentColor = contrastingInkOn(aiTint),
                    ),
                    modifier = Modifier
                        .weight(2f)
                        .heightIn(min = 48.dp)
                        .pressScale(saveInteraction, 0.97f),
                ) {
                    Text("保存配置", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ConnectionProbe(
    ai: AiGateway,
    endpoint: AiEndpoint,
    networkOn: Boolean,
    urlInvalid: Boolean,
    accent: Color,
) {
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    var probe by remember { mutableStateOf(ProbeState()) }
    var probeJob by remember { mutableStateOf<Job?>(null) }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            when {
                probe.running -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = accent)
                    Text(probe.detail ?: "正在测试连接…", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                probe.ok == true -> Text(probe.detail ?: "连接正常", style = MaterialTheme.typography.bodySmall, color = cs.primary)
                probe.ok == false -> Text(probe.detail ?: "无法连接", style = MaterialTheme.typography.bodySmall, color = cs.error)
                else -> Text(
                    if (networkOn) "支持阿里云百炼、DeepSeek、硅基流动等兼容接口" else "已关闭联网，开启后可测试与使用 AI",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
        }
        if (probe.running) {
            TextButton(
                onClick = {
                    probeJob?.cancel()
                    probeJob = null
                    probe = ProbeState()
                },
                modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            ) {
                Text("取消测试", color = cs.onSurfaceVariant)
            }
        } else {
            val probeSource = remember { MutableInteractionSource() }
            TextButton(
                onClick = {
                    probe = ProbeState(running = true)
                    probeJob = scope.launch {
                        probe = try {
                            val reply = ai.testConnection(endpoint) { partial ->
                                withContext(Dispatchers.Main) {
                                    probe = ProbeState(running = true, detail = "已响应 · ${partial.trim().take(12)}")
                                }
                            }
                            ProbeState(ok = true, detail = "连接正常 · 回复「${reply.trim().take(16)}」")
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            ProbeState(ok = false, detail = e.message ?: "连接失败")
                        } finally {
                            probeJob = null
                        }
                    }
                },
                enabled = networkOn && endpoint.apiKey.isNotBlank() && !urlInvalid,
                interactionSource = probeSource,
                modifier = Modifier.heightIn(min = 48.dp).pressScale(probeSource, 0.96f),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            ) {
                Text(if (probe.ok == null) "测试连接" else "重新测试", color = if (networkOn && endpoint.apiKey.isNotBlank() && !urlInvalid) accent else Color.Unspecified)
            }
        }
    }
}
