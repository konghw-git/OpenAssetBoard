package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.test.core.app.ApplicationProvider
import com.assetboard.AppContainer
import com.assetboard.CloseTestContainers
import com.assetboard.TestContainers
import com.assetboard.data.DiarySession
import com.assetboard.data.SourceRef
import com.assetboard.data.ThemeMode
import com.assetboard.domain.AppClock
import com.assetboard.ui.diary.DiaryScreen
import com.assetboard.ui.theme.AssetBoardTheme
import kotlinx.coroutines.plus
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

/** The diary page now writes Markdown live like the note page: real checkboxes, the format bar, undo. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class DiaryMarkdownTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(composeRule).around(CloseTestContainers())
    private val compose get() = composeRule

    private fun show(body: String, seed: suspend (AppContainer) -> Unit = {}): AppContainer {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        c.settings.setBool(c.settings.networkEnabled, false)
        runBlocking(c.gate.bound()) {
            val s = DiarySession(c.diary, AppClock.today(), c.appScope + c.gate.bound())
            s.open(null)
            s.onInput(body)
            s.saveNow()
            s.close()
            seed(c)
        }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { DiaryScreen(null, {}, {}, {}, {}) }
            }
        }
        compose.waitUntil(10_000) {
            if (body.isEmpty()) {
                compose.onAllNodes(hasText("今天过得怎么样？")).fetchSemanticsNodes().isNotEmpty()
            } else {
                compose.onAllNodes(hasText(body.lineSequence().first(), substring = true)).fetchSemanticsNodes().isNotEmpty()
            }
        }
        return c
    }

    private fun waitForDescription(text: String) =
        compose.waitUntil(8_000) { compose.onAllNodes(hasContentDescription(text)).fetchSemanticsNodes().isNotEmpty() }

    @Test fun markdownCheckboxesAreRealInTheDiary() {
        show("- [ ] 买牛奶")
        waitForDescription("待办：买牛奶")
        compose.onNodeWithContentDescription("待办：买牛奶").performClick()
        compose.onNodeWithContentDescription("待办：买牛奶").assertIsOn()
    }

    @Test fun theToolbarFormatsAndTheBackButtonStepsBack() {
        show("买牛奶")
        compose.onAllNodes(hasSetTextAction())[0].performClick()
        waitForDescription("一级标题")
        compose.onNodeWithContentDescription("一级标题").performScrollTo().performClick()
        compose.onAllNodes(hasSetTextAction())[0].assertTextContains("# 买牛奶")
        waitForDescription("撤销")
        compose.onNodeWithContentDescription("撤销").performScrollTo().performClick()
        compose.onAllNodes(hasSetTextAction())[0].assertTextContains("买牛奶")
    }

    @Test fun theExtractButtonAppearsForASelection() {
        show("买牛奶和鸡蛋")
        compose.onAllNodes(hasSetTextAction())[0].performClick()
        waitForDescription("撤销")
        compose.onAllNodes(hasSetTextAction())[0].performTextInputSelection(TextRange(0, 3))
        compose.waitUntil(8_000) {
            compose.onAllNodes(hasText("提炼选中的 3 字")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        compose.onNodeWithText("提炼选中的 3 字").performClick()
        compose.waitUntil(8_000) {
            compose.onAllNodes(hasText("选中的文字", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("选中的文字", substring = true).assertIsDisplayed()
    }

    @Test fun extractParagraphFromDiaryAppendsToExistingNote() {
        lateinit var targetId: String
        val c = show(
            "早上六点半起床，跑了五公里。\n\n复盘这周的定投：跌的时候最想停，但纪律就是在这时候起作用的。#投资\n\n晚上和朋友吃了火锅，聊到他换工作的事。",
        ) { container ->
            targetId = container.notes.create("投资复盘汇总\n已有记录。", null)
        }
        waitForDescription("更多日记操作")
        compose.onNodeWithContentDescription("更多日记操作").performClick()
        compose.waitUntil(8_000) { compose.onAllNodes(hasText("提炼到笔记")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("提炼到笔记").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(8_000) {
            compose.onAllNodes(hasText("勾选要留下的段落", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasText("复盘这周的定投", substring = true) and isToggleable()).performClick()
        compose.onNodeWithText("追加到笔记…").performClick()
        compose.waitUntil(8_000) { compose.onAllNodes(hasText("追加到哪篇笔记？")).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        compose.onNodeWithText("追加到哪篇笔记？").assertIsDisplayed()
        compose.onNodeWithText("投资复盘汇总").performClick()
        compose.waitUntil(8_000) {
            runBlocking { c.db.noteDao().note(targetId)?.body?.contains("复盘这周的定投") == true }
        }
        val updated = runBlocking { c.db.noteDao().note(targetId)!! }
        assertTrue("Target note must retain its existing text", updated.body.contains("已有记录。"))
        assertTrue("Target note must contain the appended diary paragraph", updated.body.contains("复盘这周的定投：跌的时候最想停"))
    }

    @Test fun diaryDayCardUnfoldsExtractedNotes() {
        show("早上六点半起床，跑了五公里。") { c ->
            c.notes.create(
                "定投纪律\n跌的时候最想停，但纪律就是在这时候起作用的。#投资",
                SourceRef.day(AppClock.today()),
            )
        }
        compose.waitUntil(8_000) {
            compose.onAllNodes(hasText("提炼的笔记", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("定投纪律").assertDoesNotExist()
        compose.onAllNodes(hasText("提炼的笔记", substring = true))[0].performClick()
        compose.waitUntil(8_000) {
            compose.onAllNodes(hasText("定投纪律")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
        compose.onNodeWithText("定投纪律").assertIsDisplayed()
    }

    @Test fun tappingTheHintStartsTheWriting() {
        show("")
        compose.onAllNodes(hasText("今天过得怎么样？"))[0].performClick()
        waitForDescription("撤销")
        compose.onAllNodes(hasSetTextAction())[0].assertExists()
    }
}
