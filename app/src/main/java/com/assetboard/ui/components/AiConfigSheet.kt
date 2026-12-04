package com.assetboard.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AiProviderPreset(
    val label: String,
    val baseUrl: String,
    val model: String,
)

val AI_PROVIDER_PRESETS = listOf(
    AiProviderPreset("百炼 · Qwen", "https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen-plus"),
    AiProviderPreset("百炼 · DeepSeek", "https://dashscope.aliyuncs.com/compatible-mode/v1", "deepseek-v3"),
    AiProviderPreset("DeepSeek 官方", "https://api.deepseek.com/v1", "deepseek-chat"),
    AiProviderPreset("硅基流动", "https://api.siliconflow.cn/v1", "deepseek-ai/DeepSeek-V3"),
    AiProviderPreset("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
)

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
) {
    val container = LocalContainer.current
    val settings = container.settings
    val account by container.account.state.collectAsStateWithLifecycle()
    val networkOn by settings.networkEnabled.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme

    var apiKey by rememberSaveable { mutableStateOf(settings.aiApiKey.value) }
    var baseUrl by rememberSaveable { mutableStateOf(settings.aiBaseUrl.value.ifBlank { SettingsStore.DEFAULT_AI_BASE_URL }) }
    var model by rememberSaveable { mutableStateOf(settings.aiModel.value.ifBlank { SettingsStore.DEFAULT_AI_MODEL }) }
    var showKey by rememberSaveable { mutableStateOf(false) }

    GlassSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.AutoAwesome, null, tint = cs.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text("AI 助手配置", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(cs.primary.copy(alpha = 0.10f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.CloudDone, null, tint = cs.primary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (account.signedIn) {
                        "配置保存在本机，账号同步时会与 ${account.username.orEmpty()} 的云端配置对齐"
                    } else {
                        "加密保存在本机 · 登录账号后自动与账号绑定同步"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.primary,
                )
            }

            Text("快捷预设", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AI_PROVIDER_PRESETS.forEach { preset ->
                    val selected = baseUrl.trim().trimEnd('/') == preset.baseUrl && model.trim() == preset.model
                    FilterChip(
                        selected = selected,
                        onClick = {
                            baseUrl = preset.baseUrl
                            model = preset.model
                        },
                        label = { Text(preset.label, style = MaterialTheme.typography.labelMedium) },
                    )
                }
            }

            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("API Key") },
                placeholder = { Text("sk-…") },
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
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
                modifier = Modifier.fillMaxWidth(),
                shape = FieldShape,
                colors = glassFieldColors(),
            )

            // Each draft owns its request and result. Editing a field disposes both.
            key(apiKey, baseUrl, model, networkOn) {
                ConnectionProbe(container.ai, AiEndpoint(apiKey, baseUrl, model), networkOn)
            }

            Spacer(Modifier.height(2.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("取消")
                }
                Button(
                    onClick = {
                        settings.setAiConfig(
                            apiKey, baseUrl.trim().ifEmpty { SettingsStore.DEFAULT_AI_BASE_URL },
                            model.trim().ifEmpty { SettingsStore.DEFAULT_AI_MODEL },
                        )
                        onSaved()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(2f),
                ) {
                    Text("保存配置")
                }
            }
        }
    }
}

@Composable
private fun ConnectionProbe(ai: AiGateway, endpoint: AiEndpoint, networkOn: Boolean) {
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    var probe by remember { mutableStateOf(ProbeState()) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            when {
                probe.running -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                    Text(probe.detail ?: "正在测试连接…", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                probe.ok == true -> Text(probe.detail ?: "连接正常", style = MaterialTheme.typography.bodySmall, color = cs.primary)
                probe.ok == false -> Text(probe.detail ?: "无法连接", style = MaterialTheme.typography.bodySmall, color = cs.error)
                else -> Text(
                    if (networkOn) "支持阿里云百炼、DeepSeek、硅基流动等兼容接口" else "已关闭联网，开启后可测试与使用 AI",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                )
            }
        }
        if (!probe.running) {
            TextButton(
                onClick = {
                    probe = ProbeState(running = true)
                    scope.launch {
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
                        }
                    }
                },
                enabled = networkOn && endpoint.apiKey.isNotBlank(),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            ) {
                Text(if (probe.ok == null) "测试连接" else "重新测试")
            }
        }
    }
}
