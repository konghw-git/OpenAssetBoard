package com.assetboard.domain

import kotlin.math.ceil
import kotlin.math.roundToInt

/** Visual health tier for model context window utilization. */
enum class ContextUsageLevel { HEALTHY, ELEVATED, HIGH }

/**
 * Snapshot of how much of the active model's context window is occupied by the current conversation
 * (system prompt, active tools, carried-over history turns, current draft and image attachments).
 */
data class ContextUsage(
    val usedTokens: Int,
    val windowTokens: Int,
    val ratio: Float,
    val exact: Boolean,
    val activeMessages: Int,
    val maxCarriedMessages: Int,
    val draftTokens: Int,
    val attachmentCount: Int,
) {
    val percent: Float get() = (ratio * 100f).coerceIn(0f, 100f)
    val percentInt: Int get() = percent.roundToInt().coerceIn(0, 100)

    val shortLabel: String
        get() = when {
            usedTokens <= 0 -> "0%"
            percent < 1f -> "<1%"
            else -> "${percentInt}%"
        }

    val level: ContextUsageLevel
        get() = when {
            percent >= 85f -> ContextUsageLevel.HIGH
            percent >= 60f -> ContextUsageLevel.ELEVATED
            else -> ContextUsageLevel.HEALTHY
        }
}

/**
 * Pure context-window estimator for the central AI assistant.
 * Prefers server-reported `usage.prompt_tokens` when available for the current turn, and falls
 * back to deterministic character-class token estimation before the first call or on proxies that
 * omit streaming usage stats.
 */
object AssistantContextMeter {
    const val MAX_CARRIED_MESSAGES = 20
    private const val TOKENS_PER_IMAGE = 1_024
    private const val BASE_SYSTEM_TOKENS = 1_400
    private const val TOKENS_PER_SCOPE = 360
    private const val TOKENS_PER_MEMORY = 32
    private const val TOKENS_PER_MESSAGE_OVERHEAD = 12

    /** Maps common OpenAI-compatible model IDs to their context window size in tokens. */
    fun contextWindowTokens(model: String): Int {
        val m = model.trim().lowercase()
        if (m.isEmpty()) return 128_000
        return when {
            "1m" in m || "1000k" in m -> 1_000_000
            "gemini-1.5" in m || "gemini-2" in m || "gemini-3" in m || "qwen-long" in m || "gpt-4.1" in m -> 1_000_000
            "claude-3" in m || "claude-4" in m || "claude-sonnet" in m || "claude-opus" in m || "claude-haiku" in m -> 200_000
            m.startsWith("o1") || m.startsWith("o3") || m.startsWith("o4") -> 200_000
            "256k" in m -> 256_000
            "200k" in m -> 200_000
            "128k" in m -> 128_000
            "64k" in m -> 64_000
            "32k" in m -> 32_768
            "16k" in m -> 16_384
            "8k" in m -> 8_192
            "qwen" in m || "gpt-4o" in m || "gpt-4-turbo" in m || "gpt-5" in m ||
                "deepseek" in m || "glm-4" in m || "kimi" in m || "moonshot" in m || "doubao" in m -> 128_000
            "gpt-3.5" in m -> 16_384
            else -> 64_000
        }
    }

    /** Lightweight bilingual token estimate: CJK ~0.70 tok/char, ASCII ~0.28 tok/char. */
    fun estimateTokens(text: String): Int {
        if (text.isEmpty()) return 0
        var weighted = 0.0
        for (ch in text) {
            weighted += when {
                ch.code <= 0x7F -> 0.28
                isCjk(ch) -> 0.70
                else -> 0.50
            }
        }
        return ceil(weighted).toInt().coerceAtLeast(1)
    }

    fun measure(
        model: String,
        completedMessageTexts: List<String>,
        draftInput: String = "",
        attachmentCount: Int = 0,
        scopeCount: Int = 4,
        memoryCount: Int = 0,
        reportedPromptTokens: Int? = null,
        reportedCompletionTokens: Int? = null,
        reportedAtMessageCount: Int = 0,
    ): ContextUsage {
        val window = contextWindowTokens(model).coerceAtLeast(4_096)
        val carried = completedMessageTexts.takeLast(MAX_CARRIED_MESSAGES)
        val draftTokens = estimateTokens(draftInput.trim())
        val attachTokens = attachmentCount.coerceAtLeast(0) * TOKENS_PER_IMAGE

        if (carried.isEmpty() && draftTokens == 0 && attachTokens == 0) {
            return ContextUsage(
                usedTokens = 0,
                windowTokens = window,
                ratio = 0f,
                exact = false,
                activeMessages = 0,
                maxCarriedMessages = MAX_CARRIED_MESSAGES,
                draftTokens = 0,
                attachmentCount = 0,
            )
        }

        val canUseReported = reportedPromptTokens != null &&
            reportedPromptTokens > 0 &&
            reportedAtMessageCount > 0 &&
            reportedAtMessageCount == completedMessageTexts.size

        val (used, exact) = if (canUseReported) {
            val replyTokens = reportedCompletionTokens?.takeIf { it > 0 }
                ?: carried.lastOrNull()?.let(::estimateTokens)
                ?: 0
            (reportedPromptTokens!! + replyTokens + draftTokens + attachTokens) to true
        } else {
            val baseOverhead = BASE_SYSTEM_TOKENS +
                scopeCount.coerceAtLeast(0) * TOKENS_PER_SCOPE +
                memoryCount.coerceAtLeast(0) * TOKENS_PER_MEMORY
            val historyTokens = carried.sumOf { estimateTokens(it) + TOKENS_PER_MESSAGE_OVERHEAD }
            (baseOverhead + historyTokens + draftTokens + attachTokens) to false
        }

        val clampedUsed = used.coerceAtLeast(0)
        val ratio = (clampedUsed.toFloat() / window.toFloat()).coerceIn(0f, 1f)
        return ContextUsage(
            usedTokens = clampedUsed,
            windowTokens = window,
            ratio = ratio,
            exact = exact,
            activeMessages = carried.size,
            maxCarriedMessages = MAX_CARRIED_MESSAGES,
            draftTokens = draftTokens,
            attachmentCount = attachmentCount.coerceAtLeast(0),
        )
    }

    fun formatTokens(tokens: Int): String {
        val n = tokens.coerceAtLeast(0)
        return when {
            n >= 1_000_000 -> String.format(java.util.Locale.US, "%.1fM", n / 1_000_000.0).removeSuffix(".0M").let { if (it.endsWith("M")) it else "${it}M" }
            n >= 10_000 -> String.format(java.util.Locale.US, "%.0fK", n / 1_000.0)
            n >= 1_000 -> String.format(java.util.Locale.US, "%.1fK", n / 1_000.0).replace(".0K", "K")
            else -> "$n"
        }
    }

    private fun isCjk(ch: Char): Boolean {
        val code = ch.code
        return code in 0x4E00..0x9FFF ||
            code in 0x3400..0x4DBF ||
            code in 0x3000..0x303F ||
            code in 0xFF00..0xFFEF
    }
}
