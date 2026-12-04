package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.core.app.ApplicationProvider
import com.assetboard.CloseTestContainers
import com.assetboard.PinnedClock
import com.assetboard.TestContainers
import com.assetboard.data.ThemeMode
import com.assetboard.data.TodoDraft
import com.assetboard.data.Weeks
import com.assetboard.domain.AppClock
import com.assetboard.ui.diary.DiarySearchScreen
import com.assetboard.ui.diary.DiaryScreen
import com.assetboard.ui.notes.NoteSearchScreen
import com.assetboard.ui.theme.AssetBoardTheme
import com.assetboard.ui.todo.ReminderBanners
import com.assetboard.ui.todo.TodoHomeScreen
import com.assetboard.ui.todo.todoViewModel
import com.assetboard.ui.week.WeekScreen
import java.time.LocalTime
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class DailyUseTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(PinnedClock()).around(CloseTestContainers()).around(compose)

    private fun waitFor(text: String) {
        compose.waitUntil(8_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun clearingDiarySearchRestoresPromptAndRemovesPreviousHit() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val day = AppClock.today()
        runBlocking(c.gate.bound()) { c.diary.saveBody(day, null, null, "去图书馆选书") }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, true) { DiarySearchScreen({}, {}) }
            }
        }
        compose.onNode(hasSetTextAction()).performTextInput(" 图书馆 ")
        waitFor(day.toString())
        compose.onNodeWithContentDescription("清空搜索").performClick()
        compose.onNodeWithText(day.toString()).assertDoesNotExist()
        compose.onNodeWithText("搜索日记正文").assertExists()
    }

    @Test fun clearingNoteSearchRemovesPreviousHit() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) { c.notes.create("图书馆清单\n借了三本书", null) }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, true) { NoteSearchScreen({}, {}) }
            }
        }
        compose.onNode(hasSetTextAction()).performTextInput(" 借了 ")
        waitFor("图书馆清单")
        compose.onNodeWithContentDescription("清空搜索").performClick()
        compose.onNodeWithText("图书馆清单").assertDoesNotExist()
        compose.onNodeWithText("搜索标题和正文，包括 #标签").assertExists()
    }

    @Test fun searchCanReachTheOldestOf250DiaryEntries() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) {
            repeat(250) { c.diary.saveBody(AppClock.today().minusDays(it.toLong()), null, null, "复习计划") }
        }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, true) { DiarySearchScreen({}, {}) }
            }
        }
        compose.onNode(hasSetTextAction()).performTextInput("复习")
        waitFor(AppClock.today().toString())
        repeat(4) {
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("加载更多"))
            compose.onNodeWithText("加载更多").performClick()
            compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
            waitFor(if (it == 3) "250 篇日记" else "已显示 ${100 + it * 50} 篇日记")
        }
        val oldest = AppClock.today().minusDays(249).toString()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(oldest))
        compose.onNodeWithText(oldest).assertIsDisplayed()
        val top = compose.onNodeWithText(oldest).fetchSemanticsNode().positionInRoot.y
        compose.onNodeWithText(oldest).performClick()
        compose.onNodeWithContentDescription("返回搜索结果").performClick()
        org.junit.Assert.assertEquals(top, compose.onNodeWithText(oldest).fetchSemanticsNode().positionInRoot.y, 1f)
    }

    @Test fun noteSearchCanReadThreeArticlesWithoutLosingTheQuery() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) {
            repeat(3) { n -> c.notes.create("第${n}篇\n" + "先前的段落\n".repeat(80) + "定投计划 $n", null) }
        }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, true) { NoteSearchScreen({}, {}) }
            }
        }
        compose.onNode(hasSetTextAction()).performTextInput("定投")
        waitFor("3 篇笔记")
        repeat(3) { n ->
            compose.onNodeWithText("第${n}篇").performClick()
            compose.onNodeWithContentDescription("返回搜索结果").assertIsDisplayed()
            compose.onNode(hasSetTextAction()).assertDoesNotExist()
            val body = compose.onNodeWithText("定投计划 $n", substring = true)
            val layouts = mutableListOf<TextLayoutResult>()
            body.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val layout = layouts.single()
            val matchY = body.fetchSemanticsNode().positionInRoot.y +
                layout.getBoundingBox(layout.layoutInput.text.indexOf("定投")).center.y
            org.junit.Assert.assertTrue("Match should be on screen, y=$matchY",
                matchY in 0f..compose.onRoot().fetchSemanticsNode().boundsInRoot.bottom)
            compose.onNodeWithContentDescription("返回搜索结果").performClick()
            compose.onNodeWithText("定投").assertExists()
        }
    }

    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Test fun aMatchInsideMarkdownSyntaxIsVisibleEvenAfterItsHighlightFades() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) {
            c.notes.create("原文链接\n" + "先前的段落\n".repeat(80) +
                "[参考](https://example.test)\n**重点**", null)
        }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, true) { NoteSearchScreen({}, {}) }
            }
        }
        for (term in listOf("example.test", "**")) {
            compose.onNode(hasSetTextAction()).performTextInput(term)
            waitFor("1 篇笔记")
            compose.mainClock.autoAdvance = false
            compose.onNodeWithText("原文链接").performClick()
            compose.mainClock.advanceTimeBy(450)
            fun checkGlyphs(highlighted: Boolean) {
                val body = compose.onNodeWithText(term, substring = true)
                val layouts = mutableListOf<TextLayoutResult>()
                body.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                val layout = layouts.single()
                val start = layout.layoutInput.text.indexOf(term)
                for (offset in start until start + term.length) {
                    val glyph = layout.getBoundingBox(offset)
                    org.junit.Assert.assertTrue("A visible glyph is required at $offset", glyph.width > 0)
                    val y = body.fetchSemanticsNode().positionInRoot.y + glyph.center.y
                    org.junit.Assert.assertTrue("The revealed match must be in the viewport", y in 0f..compose.onRoot().fetchSemanticsNode().boundsInRoot.bottom)
                }
                val hasHighlight = layout.layoutInput.text.spanStyles.any {
                    it.start == start && it.end == start + term.length && it.item.background != androidx.compose.ui.graphics.Color.Unspecified
                }
                org.junit.Assert.assertEquals(highlighted, hasHighlight)
            }
            checkGlyphs(true)
            compose.mainClock.advanceTimeBy(3000)
            checkGlyphs(false)
            compose.mainClock.autoAdvance = true
            compose.onNodeWithContentDescription("返回搜索结果").performClick()
            compose.onNodeWithContentDescription("清空搜索").performClick()
        }
    }

    @Test fun reminderSetupHintRetiresWhenItsLastTaskIsCompleted() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val id = runBlocking(c.gate.bound()) {
            c.todos.create(TodoDraft("借书", planDate = AppClock.today().plusDays(1), remindTime = LocalTime.NOON))
        }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, true) { ReminderBanners(todoViewModel(), {}) }
            }
        }
        compose.waitUntil(8_000) { compose.onAllNodesWithText("提醒", substring = true).fetchSemanticsNodes().isNotEmpty() }
        runBlocking(c.gate.bound()) { c.todos.complete(id, null) }
        compose.waitUntil(8_000) { compose.onAllNodesWithText("提醒", substring = true).fetchSemanticsNodes().isEmpty() }
    }

    @Test fun compactTodayKeepsTheListButtonWithoutTheSeparateIntroduction() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        c.settings.setBool(c.settings.compactTodos, true)
        runBlocking(c.gate.bound()) { c.todos.create(TodoDraft("先交电费", planDate = AppClock.today())) }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, true) { TodoHomeScreen({}, {}) }
            }
        }
        waitFor("先交电费")
        compose.onNodeWithText("把一个项目拆成清单，再用分区分阶段").assertDoesNotExist()
        compose.onNodeWithText("清单").performClick()
        waitFor("新建清单")
    }

    @Test fun cancellingDiaryDraftDiscardPreservesRecoverableText() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        c.settings.setBool(c.settings.networkEnabled, false)
        val draft = (1..12).joinToString("\n") { "保留的草稿第 ${it} 行" }
        runBlocking(c.gate.bound()) { c.diary.saveDraft(AppClock.today(), null, draft, "保存冲突") }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, true) { DiaryScreen(null, {}, {}, {}, {}) }
            }
        }
        waitFor("丢弃")
        compose.onNodeWithText("丢弃").performScrollTo().performClick()
        compose.onNodeWithText("丢弃这份草稿？").assertExists()
        compose.onNodeWithText("取消").performClick()
        compose.onNodeWithText("查看全文").performScrollTo().performClick()
        compose.onNodeWithText("草稿全文").assertExists()
        compose.onNodeWithText("关闭").performClick()
        compose.onNodeWithText("追加到正文").assertExists()
    }

    @Test fun historicalReviewCanReturnDirectlyToCurrentWeek() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val week = Weeks.start(AppClock.today())
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, true) { WeekScreen({}, {}, {}) }
            }
        }
        waitFor("0 字")
        compose.onNodeWithContentDescription("上一周").performClick()
        waitFor(Weeks.title(week.minusWeeks(1)))
        compose.onNodeWithText("回到本周").performClick()
        waitFor(Weeks.title(week))
        compose.onNodeWithText("回到本周").assertDoesNotExist()
    }
}
