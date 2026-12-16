package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.assetboard.AppContainer
import com.assetboard.CloseTestContainers
import com.assetboard.PinnedClock
import com.assetboard.TestContainers
import com.assetboard.data.DiarySession
import com.assetboard.data.FlowKind
import com.assetboard.data.MoneyFlow
import com.assetboard.data.SourceRef
import com.assetboard.data.StocktakeEntry
import com.assetboard.data.ThemeMode
import com.assetboard.data.TodoDraft
import com.assetboard.data.ai.AssistantConversation
import com.assetboard.data.newId
import com.assetboard.data.seedDemo
import com.assetboard.domain.AppClock
import com.assetboard.domain.Habit
import com.assetboard.domain.todo.RepeatRule
import com.assetboard.domain.todo.RepeatType
import com.assetboard.ui.assistant.AssistantContent
import com.assetboard.ui.assistant.AssistantState
import com.assetboard.ui.components.GlassMode
import com.assetboard.ui.components.LocalGlassMode
import com.assetboard.ui.diary.DiaryScreen
import com.assetboard.ui.overview.OverviewScreen
import com.assetboard.ui.theme.AssetBoardTheme
import com.assetboard.ui.todo.TodoHomeScreen
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.LocalTime
import kotlinx.coroutines.plus
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Minimal on-demand screenshots of the 5 core tabs, invoked via `scripts/dev-test.sh --shots`
 * or `--brand` (skipped automatically when `-PskipShots` is set). Preserves the 3 baseline PNGs
 * (`01-overview`, `20-todo-home`, `50-notes`) consumed by [BrandShotTest.banner].
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class CoreScreensShotTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(PinnedClock()).around(CloseTestContainers()).around(composeRule)
    private val compose get() = composeRule

    private val day = 24L * 3600 * 1000

    private fun demoAssets(): AppContainer {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val repo = c.repository
        runBlocking(c.gate.bound()) {
            repo.seedDemo()
            val now = AppClock.millis()
            val start = now - 200 * day
            var l = repo.loadOnce()
            for (a in l.accounts) {
                val display = l.toDisplay(a.id, l.currentBalance(a.id))
                repo.updateBaseline(a.id, start, display - 3_000_00L.coerceAtMost(display), null)
            }
            l = repo.loadOnce()
            val byName = l.accounts.associateBy { it.name }
            // Five monthly stocktakes drifting toward today's balances.
            for (i in 1..5) {
                val t = start + i * 36 * day
                val entries = l.stocktakeAccounts(t).map { a ->
                    val target = l.toDisplay(a.id, l.currentBalance(a.id))
                    val base = l.toDisplay(a.id, l.balanceAt(a.id, start) ?: 0)
                    StocktakeEntry(a.id, base + (target - base) * i / 6 + (i % 2) * 37_00L * (if (target > 0) 1 else 0))
                }
                repo.createSnapshot(t, entries)
            }
            repo.saveFlow(
                MoneyFlow(
                    newId(), FlowKind.BUY, byName.getValue("余额宝").id, byName.getValue("招商产业债券A").id,
                    2_000_00, fee = 3_00, at = now - 40 * day, createdAt = now,
                ),
            )
            repo.createSnapshot(now - 1000, repo.loadOnce().let { x ->
                x.stocktakeAccounts(now).map { a -> StocktakeEntry(a.id, x.toDisplay(a.id, x.currentBalance(a.id))) }
            })
        }
        return c
    }

    private fun demoTodosAndDiary(): AppContainer {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val t = c.todos
        val today = AppClock.today()
        runBlocking(c.gate.bound()) {
            c.repository.seedDefaultGroups()
            val listId = t.createList("论文 XYTX")
            t.updateList(listId, "论文 XYTX", "", today.plusDays(3))
            val s1 = t.createSection(listId, "实验")
            val s2 = t.createSection(listId, "写作")
            t.create(TodoDraft("整理数据集", listId = listId, sectionId = s1, planDate = today))
            t.create(TodoDraft("跑对照实验", listId = listId, sectionId = s1, deadline = today.plusDays(2), important = true))
            t.create(TodoDraft("写引言", listId = listId, sectionId = s2, planDate = today.plusDays(3)))
            t.create(TodoDraft("画图 3", listId = listId, sectionId = s2))
            t.create(TodoDraft("给导师发周报", planDate = today.minusDays(1), remindTime = LocalTime.of(9, 0)))
            t.create(TodoDraft("交水电费", deadline = today, important = true))
            val gym = t.create(TodoDraft("健身", planDate = today, remindTime = LocalTime.of(19, 30), strongRemind = true))
            t.setRepeat(gym, RepeatRule(RepeatType.WEEKLY, weekdays = listOf(1, 3, 5, today.dayOfWeek.value)))
            val detail = t.create(
                TodoDraft(
                    "准备组会 PPT", listId = listId, planDate = today,
                    remindTime = LocalTime.of(14, 0), deadline = today.plusDays(1), notes = "重点讲消融实验和下一步计划",
                ),
            )
            t.addChecklistItem(detail, "实验结果表")
            t.toggleChecklist(t.addChecklistItem(detail, "消融实验图"))
            t.addChecklistItem(detail, "下一步计划")
            for (x in listOf("相关工作两页", "复现基线的坑", "时间线", "问导师的三个问题")) t.addChecklistItem(detail, x)
            t.create(TodoDraft("买猫粮"))
            t.create(TodoDraft("看《置身事内》", someday = true))
            t.create(TodoDraft("办护照", planDate = today.plusDays(5)))
            val done = t.create(TodoDraft("回邮件", planDate = today))
            t.complete(done, t.todo(done)!!.stateSeq)
            t.delete(t.create(TodoDraft("过期的想法")))
            c.habits.toggle(Habit.SUPPLEMENTS)
            c.habits.toggle(Habit.WORKOUT)
            c.habits.toggle(Habit.WATER)
            val s = DiarySession(c.diary, today, c.appScope + c.gate.bound())
            s.open(null)
            s.onInput("早上六点半起床，跑了五公里。\n\n上午把实验数据又过了一遍，发现第三组的对照有问题，下午重新跑了一遍，结果和预期一致。\n\n晚上和朋友吃了火锅。")
            s.saveNow()
            s.close()
            val past = DiarySession(c.diary, today.minusYears(1), c.appScope + c.gate.bound())
            past.open(null)
            past.onInput("去年今天第一次去爬了紫金山。")
            past.saveNow()
            past.close()
        }
        return c
    }

    private fun demoNotes(): AppContainer {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        c.settings.setBool(c.settings.networkEnabled, false)
        val today = AppClock.today()
        runBlocking(c.gate.bound()) {
            c.repository.seedDefaultGroups()
            val s = DiarySession(c.diary, today, c.appScope + c.gate.bound())
            s.open(null)
            s.onInput("早上六点半起床，跑了五公里。\n\n复盘这周的定投：跌的时候最想停，但纪律就是在这时候起作用的。#投资\n\n晚上和朋友吃了火锅，聊到他换工作的事。")
            s.saveNow()
            s.close()
            val n = c.notes
            val invest = n.createTopic("投资")
            val fit = n.createTopic("健身")
            val read = n.createTopic("读书")
            val goal = n.create("2027 年度目标\n存下 30% 收入；跑完一场半马；读 24 本书。", null)
            n.setPinned(goal, true)
            n.create("定投纪律\n跌的时候最想停，但纪律就是在这时候起作用的。#投资 #长期主义", SourceRef.day(today), invest)
            n.create("早睡的真正障碍\n不是不困，是舍不得结束这一天。把手机放在客厅充电。#早睡", SourceRef.day(today.minusDays(4)), fit)
            n.create("《置身事内》读后\n地方政府的激励结构解释了很多看起来不合理的现象。", null, read)
            n.create("火锅局的启发\n换工作之前，先想清楚自己要的是什么。", SourceRef.day(today.minusDays(9)))
            n.saveDraft(null, "一段没能存进正文的文字", "保存失败：磁盘已满")
        }
        return c
    }

    @Test fun overview() {
        val c = demoAssets()
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { OverviewScreen({}, {}, {}, {}, {}, {}) }
            }
        }
        compose.waitUntil(10_000) { c.repository.ledger.value?.snapshots?.isNotEmpty() == true }
        compose.waitUntil(30_000) {
            compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate))
                .fetchSemanticsNodes().isEmpty()
        }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("screenshots/01-overview.png", roborazziOptions = SHOT_OPTIONS)
    }

    @Test fun todoHome() {
        val c = demoTodosAndDiary()
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { TodoHomeScreen({}, {}) }
            }
        }
        compose.waitUntil(10_000) { c.todos.data.value != null }
        compose.waitUntil(30_000) { compose.onAllNodes(hasText("吃补剂")).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("screenshots/20-todo-home.png", roborazziOptions = SHOT_OPTIONS)
    }

    @Test fun assistantEmpty() {
        val conversation = AssistantConversation("new", "新对话", createdAt = 1, updatedAt = 1)
        compose.setContent {
            AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) {
                AssistantContent(
                    AssistantState(true, listOf(conversation), conversation.id),
                    model = "qwen-plus",
                    endpoint = "dashscope.aliyuncs.com",
                    configured = true,
                    network = true,
                )
            }
        }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        compose.onNodeWithText("让记录，帮你想清下一步").assertIsDisplayed()
        compose.onRoot().captureRoboImage("screenshots/assistant-empty-light.png", roborazziOptions = SHOT_OPTIONS)
    }

    @Test fun diary() {
        val c = demoTodosAndDiary()
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { DiaryScreen(null, {}, {}, {}, {}) }
            }
        }
        compose.waitUntil(10_000) { c.todos.data.value != null }
        compose.waitUntil(30_000) { compose.onAllNodes(hasText("定位不可用 · 选城市")).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("screenshots/30-diary.png", roborazziOptions = SHOT_OPTIONS)
    }

    @Test fun notesList() {
        val c = demoNotes()
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c, LocalGlassMode provides GlassMode.CLEAR) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { AppNav(open = null, onOpenHandled = {}) }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("资产")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("笔记").performClick()
        compose.waitUntil(8_000) { compose.onAllNodes(hasContentDescription("搜索笔记")).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(8_000) { compose.onAllNodes(hasText("火锅局的启发")).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("screenshots/50-notes.png", roborazziOptions = SHOT_OPTIONS)
    }
}
