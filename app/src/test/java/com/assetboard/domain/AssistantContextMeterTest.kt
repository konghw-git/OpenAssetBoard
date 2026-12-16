package com.assetboard.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantContextMeterTest {
    @Test fun mapsKnownModelsToExpectedContextWindows() {
        assertEquals(128_000, AssistantContextMeter.contextWindowTokens("qwen-plus"))
        assertEquals(128_000, AssistantContextMeter.contextWindowTokens("deepseek-chat"))
        assertEquals(128_000, AssistantContextMeter.contextWindowTokens("gpt-4o-mini"))
        assertEquals(200_000, AssistantContextMeter.contextWindowTokens("claude-3-7-sonnet"))
        assertEquals(1_000_000, AssistantContextMeter.contextWindowTokens("gemini-2.5-pro"))
        assertEquals(32_768, AssistantContextMeter.contextWindowTokens("moonshot-v1-32k"))
        assertEquals(64_000, AssistantContextMeter.contextWindowTokens("custom-local-model"))
    }

    @Test fun emptyConversationShowsZeroPercent() {
        val u = AssistantContextMeter.measure(model = "qwen-plus", completedMessageTexts = emptyList())
        assertEquals(0, u.usedTokens)
        assertEquals("0%", u.shortLabel)
        assertEquals(ContextUsageLevel.HEALTHY, u.level)
        assertFalse(u.exact)
    }

    @Test fun estimatesUsageAndRespectsExactReportedPromptTokens() {
        val est = AssistantContextMeter.measure(
            model = "qwen-plus",
            completedMessageTexts = listOf("帮我总结一下今天的支出情况", "今天共支出 128 元，其中餐饮 88 元。"),
            draftInput = "那本周总共花了多少？",
            scopeCount = 4,
        )
        assertFalse(est.exact)
        assertTrue(est.usedTokens > 2_000)
        assertEquals(2, est.activeMessages)
        assertTrue(est.draftTokens > 0)

        val exact = AssistantContextMeter.measure(
            model = "qwen-plus",
            completedMessageTexts = listOf("问题", "回答"),
            reportedPromptTokens = 64_000,
            reportedCompletionTokens = 16_000,
            reportedAtMessageCount = 2,
        )
        assertTrue(exact.exact)
        assertEquals(80_000, exact.usedTokens)
        assertEquals("63%", exact.shortLabel)
        assertEquals(ContextUsageLevel.ELEVATED, exact.level)
    }

    @Test fun highUsageTriggersHighLevelAndClampsAtHundredPercent() {
        val high = AssistantContextMeter.measure(
            model = "moonshot-v1-8k",
            completedMessageTexts = listOf("a", "b"),
            reportedPromptTokens = 7_500,
            reportedCompletionTokens = 1_500,
            reportedAtMessageCount = 2,
        )
        assertEquals(ContextUsageLevel.HIGH, high.level)
        assertEquals("100%", high.shortLabel)
    }
}
