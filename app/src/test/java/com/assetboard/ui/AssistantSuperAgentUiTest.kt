package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.assetboard.AppContainer
import com.assetboard.CloseTestContainers
import com.assetboard.PinnedClock
import com.assetboard.TestContainers
import com.assetboard.data.ThemeMode
import com.assetboard.data.TodoDraft
import com.assetboard.data.ai.AiGateway
import com.assetboard.data.ai.ChatTurn
import com.assetboard.domain.AppClock
import com.assetboard.domain.AssistantAutonomyMode
import com.assetboard.domain.todo.TodoViews
import com.assetboard.ui.assistant.AssistantScreen
import com.assetboard.ui.theme.AssetBoardTheme
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class AssistantSuperAgentUiTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(PinnedClock()).around(CloseTestContainers()).around(compose)

    private class QueueGateway(replies: List<String>) : AiGateway {
        private val queue = ArrayDeque(replies)
        override suspend fun complete(system: String, user: String): String = queue.removeFirst()
        override suspend fun streamChat(
            system: String,
            history: List<ChatTurn>,
            onText: suspend (String) -> Unit,
            onReasoning: suspend (String) -> Unit,
        ): String = queue.removeFirst().also { onText(it) }
    }

    private fun container(gateway: AiGateway): AppContainer =
        TestContainers.open(ApplicationProvider.getApplicationContext(), gateway).also {
            it.settings.setBool(it.settings.networkEnabled, true)
            it.settings.setAiConfig("test-key", "https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen-plus")
            it.settings.setAssistantAutonomyMode(AssistantAutonomyMode.SMART.key)
            runBlocking { it.assistantHistory.save(emptyList()) }
        }

    private fun show(c: AppContainer) {
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) {
                    AssistantScreen(onOpenSource = {})
                }
            }
        }
        compose.waitUntil(8_000) {
            runCatching {
                compose.onNodeWithTag("assistant-input").assertIsDisplayed()
                compose.onNodeWithTag("assistant-input").assertIsEnabled()
                true
            }.getOrDefault(false)
        }
    }

    private fun send(text: String) {
        compose.onNodeWithTag("assistant-input").performTextInput(text)
        compose.onNodeWithContentDescription("发送").performClick()
    }

    private fun awaitText(text: String, substring: Boolean = false) {
        compose.waitUntil(8_000) {
            compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun smartTier1AutoExecutesWithUndoAndRedoReceiptCardAndTimeMachine() {
        val callCreate = buildJsonObject {
            put("tool", "create_todos")
            put("args", buildJsonObject {
                put("title", "买咖啡豆")
                put("important", true)
            })
        }.toString()
        val c = container(QueueGateway(listOf(callCreate, "已为你创建重要待办「买咖啡豆」，下方可随时撤回。")))
        show(c)

        send("帮我加一个待办买咖啡豆")
        awaitText("已为你创建重要待办", substring = true)
        assertEquals(1, runBlocking { c.todos.loadOnce().todos.size })

        // Tap Undo on ExecutionReceiptCard -> todo disappears!
        compose.onNodeWithText("撤回").performScrollTo().performClick()
        awaitText("重做")
        assertTrue(runBlocking { c.todos.loadOnce().todos.isEmpty() })

        // Tap Redo -> todo comes back!
        compose.onNodeWithText("重做").performScrollTo().performClick()
        awaitText("撤回")
        assertEquals(1, runBlocking { c.todos.loadOnce().todos.size })

        // Open Time-Machine Sheet from header
        compose.onNodeWithContentDescription("操作时光机").performClick()
        awaitText("AI 操作时光机")
        awaitText("买咖啡豆", substring = true)
    }

    @Test fun interactiveTodoCardTogglesRealTodoRightInChat() {
        val callRead = buildJsonObject {
            put("tool", "read_todos")
            put("args", buildJsonObject { put("status", "open") })
        }.toString()
        val c = container(QueueGateway(listOf(callRead, "这是你当前的待办列表，可以直接勾选完成。")))
        val todoId = runBlocking(c.gate.bound()) { c.todos.create(TodoDraft(title = "提交报销单")) }
        show(c)

        send("看看我的待办")
        awaitText("复制")
        awaitText("提交报销单")
        assertTrue(TodoViews.isOpen(runBlocking { c.todos.todo(todoId)!! }))

        // Actually toggle the todo checkbox right inside the generative card!
        val checkbox = compose.onNodeWithContentDescription("勾选待办：提交报销单")
        checkbox.assertIsEnabled().performClick()
        compose.waitUntil(8_000) {
            checkbox.fetchSemanticsNode().config[SemanticsProperties.ToggleableState] == ToggleableState.On
        }
        assertFalse(TodoViews.isOpen(runBlocking { c.todos.todo(todoId)!! }))

        // Toggle back to open
        checkbox.performClick()
        compose.waitUntil(8_000) {
            checkbox.fetchSemanticsNode().config[SemanticsProperties.ToggleableState] == ToggleableState.Off
        }
        assertTrue(TodoViews.isOpen(runBlocking { c.todos.todo(todoId)!! }))

        // Open Autonomy Control Sheet & verify Memory Sheet + Slash Tray
        compose.onNodeWithText("智能").performClick()
        awaitText("Agent 自治权限与增强能力")
        compose.onNodeWithText("本机长期记忆", substring = true).performClick()
        awaitText("仅保存在本机", substring = true)
    }

    @Test fun slashCommandTrayAndAtMentionTrayWorkCleanly() {
        val c = container(QueueGateway(listOf("好的。")))
        runBlocking(c.gate.bound()) { c.notes.create("周会纪要\n讨论 Q4 规划", null) }
        show(c)

        compose.onNodeWithText("/指令").performClick()
        awaitText("快捷指令")
        awaitText("/周总结", substring = true)

        compose.onNodeWithText("@引用").performClick()
        awaitText("引用本地记录", substring = true)
        awaitText("周会纪要", substring = true)
    }

    @Test fun singleDiaryProposalSupportsDirectOneClickConfirmAndUndo() {
        val today = AppClock.today()
        val original = "今天早起跑了步，效率挺不错。"
        val revised = "　　清晨六点半出门慢跑五公里，状态舒展，整天效率都很高。"
        val readCall = buildJsonObject {
            put("tool", "read_diary")
            put("args", buildJsonObject { put("date", today.toString()) })
        }.toString()
        val proposeCall = buildJsonObject {
            put("tool", "propose_diary")
            put("args", buildJsonObject {
                put("date", today.toString())
                put("body", revised)
            })
        }.toString()
        val c = container(QueueGateway(listOf(readCall, proposeCall, "已润色今日日记，可直接一键确认或先查看全文。")))
        runBlocking(c.gate.bound()) { c.diary.saveBody(today, null, null, original) }
        show(c)

        send("帮我润色今天的日记")
        awaitText("一键确认")
        assertEquals(original, runBlocking { c.diary.entryOn(today)?.body })

        // Confirm directly from card without opening full preview sheet.
        compose.onNodeWithText("一键确认").performScrollTo().performClick()
        awaitText("已保存")
        assertEquals(revised, runBlocking { c.diary.entryOn(today)?.body })

        // Rollback cleanly restores original diary text.
        compose.onNodeWithText("撤回").performScrollTo().performClick()
        awaitText("重做")
        assertEquals(original, runBlocking { c.diary.entryOn(today)?.body })
    }

    @Test fun oneClickBatchConfirmDiariesAndNoteSupportsIndividualAndBatchRollback() {
        val today = AppClock.today()
        val yesterday = today.minusDays(1)
        val origYest = "昨天开会到很晚，有点累。"
        val newYest = "　　昨天连开两场评审会到深夜，虽然疲惫，但把关键分歧聊透了。"
        val origToday = "今天写代码很顺，把盘点页面改好了。"
        val newToday = "　　今天编码节奏极顺，一口气完成了盘点页面的精简重构。"
        val origNote = "阅读清单\n十月计划：读完三本书。"

        val mutableQueue = mutableListOf<String>()
        val gw = object : AiGateway {
            override suspend fun complete(system: String, user: String): String = mutableQueue.removeAt(0)
            override suspend fun streamChat(
                system: String,
                history: List<ChatTurn>,
                onText: suspend (String) -> Unit,
                onReasoning: suspend (String) -> Unit,
            ): String = mutableQueue.removeAt(0).also { onText(it) }
        }
        val testC = container(gw)
        val noteIdReal = runBlocking(testC.gate.bound()) {
            testC.diary.saveBody(yesterday, null, null, origYest)
            testC.diary.saveBody(today, null, null, origToday)
            testC.notes.create(origNote, null)
        }
        mutableQueue += listOf(
            JsonArray(listOf(
                buildJsonObject { put("tool", "read_diary"); put("args", buildJsonObject { put("date", yesterday.toString()) }) },
                buildJsonObject { put("tool", "read_diary"); put("args", buildJsonObject { put("date", today.toString()) }) },
                buildJsonObject { put("tool", "read_note"); put("args", buildJsonObject { put("id", noteIdReal) }) },
            )).toString(),
            buildJsonObject {
                put("tool", "propose_diary")
                put("args", buildJsonObject { put("date", yesterday.toString()); put("body", newYest) })
            }.toString(),
            buildJsonObject {
                put("tool", "propose_diary")
                put("args", buildJsonObject { put("date", today.toString()); put("body", newToday) })
            }.toString(),
            buildJsonObject {
                put("tool", "write_note")
                put("args", buildJsonObject {
                    put("mode", "patch")
                    put("noteId", noteIdReal)
                    put("oldText", "读完三本书。")
                    put("newText", "读完五本书并写读书笔记。")
                })
            }.toString(),
            "已为你准备好两篇日记与一篇笔记的修改建议。",
        )
        show(testC)

        send("帮我一起润色昨天今天的日记，并更新阅读清单笔记")
        awaitText("待确认修改（3 项）")
        awaitText("一键确认全部 (3)")
        // Nothing written yet before confirmation
        assertEquals(origYest, runBlocking { testC.diary.entryOn(yesterday)?.body })
        assertEquals(origToday, runBlocking { testC.diary.entryOn(today)?.body })
        assertEquals(origNote, runBlocking { testC.notes.note(noteIdReal)?.body })

        // One-click confirm all 3 mixed items!
        compose.onNodeWithText("一键确认全部 (3)").performScrollTo().performClick()
        awaitText("已执行 3 项修改")
        assertEquals(newYest, runBlocking { testC.diary.entryOn(yesterday)?.body })
        assertEquals(newToday, runBlocking { testC.diary.entryOn(today)?.body })
        assertTrue(runBlocking { testC.notes.note(noteIdReal)?.body.orEmpty() }.contains("读完五本书并写读书笔记。"))

        // Surgical rollback: undo ONLY yesterday's diary, leaving today's diary & note intact!
        compose.onNodeWithContentDescription("撤回：已更新 $yesterday 日记").performScrollTo().performClick()
        awaitText("已执行 3 项 · 已撤回 1 项")
        assertEquals(origYest, runBlocking { testC.diary.entryOn(yesterday)?.body })
        assertEquals(newToday, runBlocking { testC.diary.entryOn(today)?.body })
        assertTrue(runBlocking { testC.notes.note(noteIdReal)?.body.orEmpty() }.contains("读完五本书并写读书笔记。"))

        // Batch rollback: undo the remaining 2 items in one click!
        compose.onNodeWithText("全部撤回").performScrollTo().performClick()
        awaitText("已全部撤回（3 项）")
        assertEquals(origYest, runBlocking { testC.diary.entryOn(yesterday)?.body })
        assertEquals(origToday, runBlocking { testC.diary.entryOn(today)?.body })
        assertEquals(origNote, runBlocking { testC.notes.note(noteIdReal)?.body })
    }
}
