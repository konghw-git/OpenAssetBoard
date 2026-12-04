package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.assetboard.PinnedClock
import com.assetboard.data.ThemeMode
import com.assetboard.data.ai.AssistantConversation
import com.assetboard.data.ai.AssistantMessage
import com.assetboard.domain.AssistantSource
import com.assetboard.domain.DiaryProposal
import com.assetboard.ui.assistant.AssistantContent
import com.assetboard.ui.assistant.AssistantState
import com.assetboard.ui.theme.AssetBoardTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Pure presentation fixtures: no model, database, credentials, or network. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class AssistantScreenshotTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(PinnedClock()).around(compose)

    @Test fun firstConversationLight() {
        val conversation = AssistantConversation("new", "新对话", createdAt = 1, updatedAt = 1)
        show(ThemeMode.LIGHT, AssistantState(true, listOf(conversation), conversation.id))
        compose.onNodeWithText("让记录，帮你想清下一步").assertIsDisplayed()
        capture("assistant-empty-light")
    }

    @Test fun sourcesAndDiaryProposalLight() = conversation(ThemeMode.LIGHT, "assistant-sources-light")

    @Test fun sourcesAndDiaryProposalDark() = conversation(ThemeMode.DARK, "assistant-sources-dark")

    @Test
    @Config(qualifiers = "w320dp-h880dp-xxhdpi")
    fun narrowLargeTextLight() = conversation(ThemeMode.LIGHT, "assistant-narrow-light", 1.3f)

    @Test
    @Config(qualifiers = "w320dp-h880dp-xxhdpi")
    fun narrowLargeTextDark() = conversation(ThemeMode.DARK, "assistant-narrow-dark", 1.3f)

    private fun conversation(mode: ThemeMode, name: String, fontScale: Float = 1f) {
        val source = AssistantSource(
            "note", "reading-plan", "读书与长期成长：工作繁忙时仍然能坚持的小计划与每周回顾",
            "每周留下一个值得继续思考的问题，周末回看。",
        )
        val proposal = DiaryProposal(
            "draft", "2026-10-25", "今天读完第三章，想记下几个问题。",
            "今天读完第三章，留下几个值得继续思考的问题。周末再回看。",
            "diary-entry", 1,
        )
        val message = AssistantMessage(
            "answer", "assistant", "找到了一篇相关笔记，也准备好了今天的日记预览。",
            sources = listOf(source), proposals = listOf(proposal), actionStates = mapOf(proposal.id to "pending"),
        )
        val conversation = AssistantConversation(
            "reading", "整理今天的阅读记录", listOf(message), scopes = setOf("diary", "notes"), createdAt = 1, updatedAt = 2,
        )
        show(mode, AssistantState(true, listOf(conversation), conversation.id), fontScale)
        compose.onNodeWithText("查看全文").assertIsDisplayed()
        compose.onNodeWithContentDescription("对话历史").assertIsDisplayed()
        compose.onNodeWithTag("assistant-input").assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(source.title, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertFalse("A source title must wrap without dropping characters", layouts.single().hasVisualOverflow)
        capture(name)
    }

    private fun show(mode: ThemeMode, state: AssistantState, fontScale: Float = 1f) {
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                AssetBoardTheme(mode, upIsRed = true) {
                    AssistantContent(state, model = "qwen-plus", endpoint = "dashscope.aliyuncs.com", configured = true, network = true)
                }
            }
        }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
    }

    private fun capture(name: String) {
        compose.onRoot().captureRoboImage("screenshots/$name.png", roborazziOptions = SHOT_OPTIONS)
    }
}
