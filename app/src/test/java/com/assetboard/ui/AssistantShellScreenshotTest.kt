package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.assetboard.CloseTestContainers
import com.assetboard.PinnedClock
import com.assetboard.TestContainers
import com.assetboard.data.ThemeMode
import com.assetboard.data.ai.AiGateway
import com.assetboard.ui.theme.AssetBoardTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class AssistantShellScreenshotTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(PinnedClock()).around(CloseTestContainers()).around(compose)

    @Test fun theAssistantIsTheMiddleOfFiveTabs() {
        val fake = object : AiGateway {
            override suspend fun complete(system: String, user: String): String = error("This screenshot must not call a model")
        }
        val c = TestContainers.open(ApplicationProvider.getApplicationContext(), fake)
        c.settings.setBool(c.settings.autoUpdateCheck, false)
        c.settings.setBool(c.settings.holidayUpdateEnabled, false)
        c.settings.setBool(c.settings.networkEnabled, true)
        c.settings.setBool(c.settings.hideAmounts, false)
        c.settings.setAiConfig("test-key", "https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen-plus")
        runBlocking { c.assistantHistory.save(emptyList()) }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { AppNav(open = null, onOpenHandled = {}) }
            }
        }
        compose.waitUntil(8_000) { compose.onAllNodes(hasText("AI") and isSelectable()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText("AI") and isSelectable()).performClick()
        compose.waitUntil(8_000) { compose.onAllNodesWithText("让记录，帮你想清下一步").fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText("AI") and isSelectable()).assertIsSelected()
        val tabs = listOf("资产", "待办", "AI", "日记", "笔记").map { label ->
            compose.onNode(hasText(label) and isSelectable()).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        assertTrue("The five tabs must keep their intended left-to-right order", tabs.zipWithNext().all { (left, right) -> left.center.x < right.center.x })
        assertTrue("The message input must remain above the navigation labels", compose.onNodeWithTag("assistant-input").fetchSemanticsNode().boundsInRoot.bottom <= tabs.minOf { it.top })
        compose.onRoot().captureRoboImage("screenshots/assistant-shell-light.png", roborazziOptions = SHOT_OPTIONS)
    }
}
