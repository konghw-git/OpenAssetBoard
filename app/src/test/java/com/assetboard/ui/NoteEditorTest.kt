package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.test.core.app.ApplicationProvider
import com.assetboard.AppContainer
import com.assetboard.CloseTestContainers
import com.assetboard.TestContainers
import com.assetboard.data.NoteText
import com.assetboard.data.ThemeMode
import com.assetboard.ui.theme.AssetBoardTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Markdown surface: existing notes open in reading mode where checklists toggle without raising
 * the keyboard, tapping 编辑 or the body switches to editing with the scrollable toolbar and undo.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class NoteEditorTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(composeRule).around(CloseTestContainers())
    private val compose get() = composeRule

    private fun show(c: AppContainer) {
        c.settings.setBool(c.settings.networkEnabled, false)
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { AppNav(open = null, onOpenHandled = {}) }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("资产")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitFor(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    private fun openNote(c: AppContainer, body: String) {
        runBlocking(c.gate.bound()) { c.notes.create(body, null) }
        show(c)
        compose.onNodeWithText("笔记").performClick()
        waitFor(NoteText.title(body))
        compose.onNodeWithText(NoteText.title(body)).performClick()
        compose.waitUntil(8_000) { compose.onAllNodes(hasText("编辑")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun enterEditMode() {
        compose.onNodeWithText("编辑").performClick()
        compose.waitUntil(8_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitForDescription(text: String) =
        compose.waitUntil(8_000) { compose.onAllNodes(hasContentDescription(text)).fetchSemanticsNodes().isNotEmpty() }

    @Test fun theBoxOverAChecklistItemTogglesInReadingModeWithoutEnteringEditMode() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        openNote(c, "- [ ] 买牛奶\n- [ ] 跑步")
        waitForDescription("待办：买牛奶")
        assertTrue("existing note opens read-only", compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isEmpty())
        compose.onNodeWithContentDescription("待办：买牛奶").assertIsOff()
        compose.onNodeWithContentDescription("待办：跑步").assertIsOff()

        compose.onNodeWithContentDescription("待办：买牛奶").performClick()
        compose.onNodeWithContentDescription("待办：买牛奶").assertIsOn()
        compose.onNodeWithContentDescription("待办：跑步").assertIsOff()
        assertTrue("toggling checkbox keeps reading mode", compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText("编辑").assertExists()

        compose.onNodeWithContentDescription("待办：买牛奶").performClick()
        compose.onNodeWithContentDescription("待办：买牛奶").assertIsOff()
        assertTrue("toggling back still keeps reading mode", compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isEmpty())
    }

    @Test fun tappingBodyEntersEditModeAndDoneReturnsToReadingMode() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        openNote(c, "午后散步\n沿着河边走了三公里")
        assertTrue("opens in reading mode", compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isEmpty())
        compose.onNode(hasText("沿着河边走了三公里", substring = true)).performClick()
        compose.waitUntil(8_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("完成").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("编辑").assertExists()
    }

    @Test fun theToolbarTurnsTheLineIntoAChecklistAndAddsADivider() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        openNote(c, "买牛奶")
        enterEditMode()
        waitForDescription("待办清单")
        compose.onNodeWithContentDescription("待办清单").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("- [ ] 买牛奶")
        compose.onNodeWithContentDescription("分割线").performScrollTo().performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("- [ ] 买牛奶\n---\n")
    }

    @Test fun enterAfterAChecklistStartsTheNextOne() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        openNote(c, "- [ ] 买牛奶")
        enterEditMode()
        val field = compose.onNode(hasSetTextAction())
        field.performTextInputSelection(TextRange("- [ ] 买牛奶".length))
        field.performTextInput("\n")
        compose.onNode(hasSetTextAction()).assertTextContains("- [ ] 买牛奶\n- [ ] ")
    }

    @Test fun theBackButtonUndoesTheLastEdit() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        openNote(c, "买牛奶")
        enterEditMode()
        val field = compose.onNode(hasSetTextAction())
        field.performTextInputSelection(TextRange("买牛奶".length))
        field.performTextInput("和鸡蛋")
        compose.onNode(hasSetTextAction()).assertTextContains("买牛奶和鸡蛋")
        compose.onNodeWithContentDescription("撤销").performScrollTo().performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("买牛奶")
        compose.onNodeWithContentDescription("重做").performScrollTo().performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("买牛奶和鸡蛋")
        // Top-bar undo/redo mirrors the same history stack.
        compose.onNodeWithContentDescription("撤销上一步").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("买牛奶")
        compose.onNodeWithContentDescription("重做下一步").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("买牛奶和鸡蛋")
    }

    @Test fun theUndoButtonStepsBackThroughAFormat() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        openNote(c, "买牛奶")
        enterEditMode()
        waitForDescription("待办清单")
        compose.onNodeWithContentDescription("待办清单").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("- [ ] 买牛奶")
        compose.onNodeWithContentDescription("撤销上一步").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("买牛奶")
    }

    @Test fun checkingABoxCanBeUndone() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        openNote(c, "- [ ] 买牛奶")
        enterEditMode()
        waitForDescription("待办：买牛奶")
        compose.onNodeWithContentDescription("待办：买牛奶").performClick()
        compose.onNodeWithContentDescription("待办：买牛奶").assertIsOn()
        compose.onNodeWithContentDescription("撤销上一步").performClick()
        compose.onNodeWithContentDescription("待办：买牛奶").assertIsOff()
    }

    @Test fun markdownTableRendersInReadingModeInsteadOfRawSyntax() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val body = """
            # 季度复盘
            
            | 项目 | 预算 | 实际 |
            | :--- | :---: | ---: |
            | 餐饮 | 2000 | **1850** |
            | 交通 | 500 | 420 |
            
            - [ ] 核对交通报销
        """.trimIndent()
        openNote(c, body)
        compose.waitUntil(8_000) {
            compose.onAllNodes(hasText("餐饮", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("note-markdown-table", useUnmergedTree = true).assertExists()
        assertTrue(
            "Raw separator syntax should not be rendered in reading mode",
            compose.onAllNodes(hasText("---", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isEmpty(),
        )
        val budgetX = compose.onNodeWithText("预算", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.left
        val row1X = compose.onNodeWithText("2000", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.left
        assertTrue("Table header and cell should align in column", kotlin.math.abs(budgetX - row1X) < 40f)
        // Checklists after a table still toggle in reading mode without opening the keyboard.
        compose.onNodeWithContentDescription("待办：核对交通报销").assertIsOff().performClick()
        compose.onNodeWithContentDescription("待办：核对交通报销").assertIsOn()
        assertTrue("toggling checklist after table keeps reading mode", compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isEmpty())
    }
}
