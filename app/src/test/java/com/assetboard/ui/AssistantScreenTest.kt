package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.printToString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.lifecycle.ViewModelStore
import com.assetboard.AppContainer
import com.assetboard.CloseTestContainers
import com.assetboard.PinnedClock
import com.assetboard.TestContainers
import com.assetboard.data.ThemeMode
import com.assetboard.data.AccountDraft
import com.assetboard.data.StocktakeEntry
import com.assetboard.data.ai.AiGateway
import com.assetboard.data.ai.AssistantConversation
import com.assetboard.data.ai.AssistantMessage
import com.assetboard.data.ai.ChatTurn
import com.assetboard.domain.AppClock
import com.assetboard.domain.AssistantExecutionReceipt
import com.assetboard.domain.AssistantGenerativeCard
import com.assetboard.domain.AssistantSource
import com.assetboard.domain.AssistantToolStep
import com.assetboard.domain.DiaryProposal
import com.assetboard.domain.GenerativeCardItem
import com.assetboard.domain.GenerativeCardMetric
import com.assetboard.ui.assistant.AssistantScreen
import com.assetboard.ui.assistant.AssistantContent
import com.assetboard.ui.assistant.AssistantState
import com.assetboard.ui.assistant.AssistantViewModel
import com.assetboard.ui.theme.AssetBoardTheme
import java.util.Collections
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
class AssistantScreenTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(PinnedClock()).around(CloseTestContainers()).around(compose)

    @Test fun askingForANoteRunsTheToolAndOpensTheRealLocalRecord() {
        val gateway = ScriptedGateway(listOf(call("search_notes", "query" to "年度计划"), "找到了，点下方打开原记录。"))
        val c = container(gateway)
        val noteId = runBlocking(c.gate.bound()) { c.notes.create("年度计划\n每周读一本书，记录自己的思考。", null) }
        var opened: AssistantSource? = null
        show(c) { opened = it }
        send("找一下年度计划")
        awaitText("年度计划")
        compose.onNodeWithText("年度计划").performScrollTo().performClick()
        compose.waitUntil(8_000) { compose.runOnIdle { opened != null } }
        assertEquals("note", opened?.kind)
        assertEquals(noteId, opened?.id)
        assertEquals(2, gateway.requests.size)
        assertTrue(gateway.requests[1].history.any { "每周读一本书" in it.content })
    }

    @Test fun aDiaryPreviewDoesNotWriteUntilConfirmationAndADoubleTapAppliesOnlyOnce() {
        val today = AppClock.today()
        val original = "今天去跑步了，回来读了几页书。"
        val replacement = "今天跑完步后读了几页书。运动和阅读，让这一天很充实。"
        val gateway = ScriptedGateway(listOf(
            call("read_diary", "date" to today.toString()),
            call("propose_diary", "date" to today.toString(), "body" to replacement),
            "整理好了，原文还没有修改。",
        ))
        val c = container(gateway)
        runBlocking(c.gate.bound()) { c.diary.saveBody(today, null, null, original) }
        val revision = runBlocking { c.diary.entryOn(today)!!.bodyRev }
        show(c)
        send("帮我整理今天的日记")
        awaitText("等待你确认 · 尚未修改原文")
        assertEquals(original, runBlocking { c.diary.entryOn(today)?.body })
        assertTrue(runBlocking { c.diary.observeDrafts().first().isEmpty() })
        compose.onNodeWithText("查看全文").performScrollTo().performClick()
        awaitText("确认保存日记")
        compose.onNodeWithText(replacement).assertExists()
        compose.onNodeWithText(original).assertExists()
        assertEquals(original, runBlocking { c.diary.entryOn(today)?.body })
        val confirm = compose.onNodeWithText("确认保存日记").fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        compose.runOnIdle { confirm(); confirm() }
        awaitText("已保存")
        runBlocking {
            val saved = c.diary.entryOn(today)!!
            assertEquals(replacement, saved.body)
            assertEquals(revision + 1, saved.bodyRev)
            assertEquals(listOf(original), c.diary.observeDrafts().first().map { it.text })
        }
    }

    @Test fun cancellingAfterAToolPreparedADraftDoesNotPublishOrApplyItsProposal() {
        val today = AppClock.today()
        val gateway = ScriptedGateway(listOf(
            call("read_diary", "date" to today.toString()),
            call("propose_diary", "date" to today.toString(), "body" to "还未确认的整理结果"),
        ), holdAfterReplies = true)
        val c = container(gateway)
        runBlocking(c.gate.bound()) { c.diary.saveBody(today, null, null, "保留这篇原文") }
        show(c)
        send("整理今天的日记")
        awaitText("正在整理，还未完成")
        compose.onNodeWithContentDescription("停止生成").performClick()
        awaitText("已停止 · 此回答未完成")
        compose.onNodeWithText("查看全文").assertDoesNotExist()
        compose.onNodeWithText("确认保存日记").assertDoesNotExist()
        assertEquals("保留这篇原文", runBlocking { c.diary.entryOn(today)?.body })
        compose.waitUntil(8_000) {
            runBlocking { c.assistantHistory.load().flatMap { it.messages }.any { it.status == "interrupted" } }
        }
        assertTrue(runBlocking { c.assistantHistory.load().flatMap { it.messages }.all { it.proposals.isEmpty() } })
    }

    @Test fun changingScopesStartsAFreshRequestAndHistoryStillOpensTheOldConversation() {
        val privateMarker = "只属于旧笔记的独有内容"
        val gateway = ScriptedGateway(listOf(
            call("search_notes", "query" to "年度计划"), "旧资料：$privateMarker", "新范围的回答",
        ))
        val c = container(gateway)
        runBlocking(c.gate.bound()) { c.notes.create("年度计划\n$privateMarker", null) }
        show(c)
        val oldQuestion = "查一下年度计划"
        send(oldQuestion)
        awaitText("旧资料：$privateMarker")
        compose.onNodeWithText("资料范围 · ", substring = true).performClick()
        awaitText("允许查阅的资料")
        listOf("资产", "日记", "笔记").forEach { compose.onNodeWithText(it).performClick() }
        compose.onNodeWithText("使用所选范围").performClick()
        awaitText("让记录，帮你想清下一步")
        send("只看我的待办")
        awaitText("新范围的回答")
        val fresh = gateway.requests.last()
        assertEquals(listOf(ChatTurn("user", "只看我的待办")), fresh.history)
        val offeredTools = fresh.system.substringAfter("可用工具：")
        assertFalse(offeredTools.contains("search_notes（"))
        assertFalse(offeredTools.contains("read_diary（"))
        assertFalse(fresh.history.any { privateMarker in it.content })
        compose.onNodeWithContentDescription("对话历史").performClick()
        awaitText("本机对话")
        compose.onNodeWithText(oldQuestion).performClick()
        awaitText("旧资料：$privateMarker")
        compose.onNodeWithText("年度计划").assertExists()
        assertEquals(3, gateway.requests.size)
    }

    @Test fun openingTheScreenLoadsTheSavedConversationWithoutCallingTheModel() {
        val gateway = ScriptedGateway(emptyList())
        val c = container(gateway)
        runBlocking {
            c.assistantHistory.save(listOf(AssistantConversation(
                "saved", "之前的对话", listOf(
                    AssistantMessage("question", "user", "之前问过的问题"),
                    AssistantMessage("answer", "assistant", "这段已经收到的回答会保留", status = "streaming"),
                ), scopes = setOf("notes"), createdAt = 1, updatedAt = 2,
            )))
        }
        show(c)
        awaitText("这段已经收到的回答会保留")
        compose.onNodeWithText("已停止 · 此回答未完成").assertExists()
        assertTrue(gateway.requests.isEmpty())
    }

    @Test fun hidingAmountsConcealsMessagesOpenPreviewsSourcesHistoryTitlesAndDeleteLabels() {
        val gateway = ScriptedGateway(emptyList())
        val c = container(gateway)
        val sensitiveTitle = "净资产 123456.78 元应该如何安排"
        val sensitiveAnswer = "你的可用现金为 87654.32 元"
        val sensitiveSource = "储蓄计划中的个人金额 76543.21 元"
        val before = "原文包含账户余额 65432.10 元"
        val after = "修改后的日记包含资产 54321.09 元"
        val proposal = DiaryProposal("proposal", AppClock.today().toString(), before, after)
        runBlocking {
            c.assistantHistory.save(listOf(
                AssistantConversation(
                    "sensitive", sensitiveTitle,
                    listOf(AssistantMessage("answer", "assistant", sensitiveAnswer,
                        sources = listOf(AssistantSource("note", "note", sensitiveSource, "金额来源摘录")),
                        proposals = listOf(proposal))),
                    scopes = setOf("assets", "diary", "notes"), createdAt = 1, updatedAt = 10,
                ),
                AssistantConversation("ordinary", "普通的读书交流", scopes = setOf("notes"), createdAt = 1, updatedAt = 2),
            ))
        }
        show(c)
        awaitText(sensitiveAnswer)
        compose.onNodeWithTag("assistant-input").performTextInput("继续讨论我的余额 43210.98 元")
        compose.onNodeWithText("查看全文").performScrollTo().performClick()
        awaitText(after)
        compose.runOnIdle { c.settings.setBool(c.settings.hideAmounts, true) }
        awaitText("含资产资料的对话已隐藏")
        listOf(sensitiveTitle, sensitiveAnswer, sensitiveSource, before, after, "金额来源摘录").forEach {
            compose.onNodeWithText(it, useUnmergedTree = true).assertDoesNotExist()
        }
        compose.onNodeWithText("查阅来源 · 1").assertDoesNotExist()
        compose.onNodeWithText("查看全文").assertDoesNotExist()
        compose.onNodeWithText("${proposal.date} 日记预览").assertDoesNotExist()
        compose.waitForIdle()
        val password = SemanticsMatcher.keyIsDefined(SemanticsProperties.Password)
        assertTrue(
            "The hidden input must expose password semantics. Input tree:\n" + compose.onNodeWithTag("assistant-input", useUnmergedTree = true).printToString(),
            compose.onAllNodes(password, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
        )
        compose.onNodeWithContentDescription("对话历史").performClick()
        awaitText("本机对话")
        compose.onNodeWithText("含资产资料的对话").assertExists()
        compose.onNodeWithText("普通的读书交流").assertExists()
        compose.onNodeWithText(sensitiveTitle, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("删除对话 $sensitiveTitle", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("删除对话 含资产资料的对话").assertExists()
        assertTrue(gateway.requests.isEmpty())
    }

    @Test fun noteAndDiarySourceNavigationReturnsToTheSameAiConversation() {
        val gateway = ScriptedGateway(emptyList())
        val c = container(gateway)
        c.settings.setBool(c.settings.networkEnabled, false)
        val noteTitle = "可以返回的阅读计划"
        val noteBody = "$noteTitle\n阅读完之后写下一点感受。"
        val diaryBody = "今天在图书馆读完了一章。"
        val today = AppClock.today()
        val noteId = runBlocking(c.gate.bound()) {
            c.diary.saveBody(today, null, null, diaryBody)
            c.notes.create(noteBody, null)
        }
        val diaryTitle = "今天的日记原记录"
        val answer = "这两条记录可以帮助你回顾今天。"
        runBlocking {
            c.assistantHistory.save(listOf(AssistantConversation(
                "linked-chat", "回顾阅读记录",
                listOf(AssistantMessage("answer", "assistant", answer, sources = listOf(
                    AssistantSource("note", noteId, noteTitle),
                    AssistantSource("diary", today.toString(), diaryTitle),
                ))), scopes = setOf("notes", "diary"), createdAt = 1, updatedAt = 2,
            )))
        }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { AppNav(open = null, onOpenHandled = {}) }
            }
        }
        compose.waitUntil(8_000) { compose.onAllNodes(hasText("AI") and isSelectable()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText("AI") and isSelectable()).performClick()
        awaitText(answer)
        compose.onNodeWithText(noteTitle).performScrollTo().performClick()
        compose.waitUntil(8_000) {
            compose.onAllNodes(hasText("阅读完之后写下一点感受。", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("编辑").assertExists()
        compose.onNodeWithContentDescription("返回").performClick()
        awaitText(answer)
        compose.onNode(hasText("AI") and isSelectable()).assertIsSelected()
        compose.onNodeWithText("查阅来源 · 2").performClick()
        compose.onNodeWithText(diaryTitle).performScrollTo().performClick()
        awaitText(diaryBody)
        compose.onNodeWithContentDescription("返回 AI 对话").performClick()
        awaitText(answer)
        compose.onNode(hasText("AI") and isSelectable()).assertIsSelected()
        assertTrue(gateway.requests.isEmpty())
        assertEquals("linked-chat", runBlocking { c.assistantHistory.load().single().id })
    }

    @Test fun aDiaryOpenedFromAiFollowsTheDatePickedInItsCalendar() {
        val c = container(ScriptedGateway(emptyList()))
        val today = AppClock.today()
        val yesterday = today.minusDays(1)
        runBlocking(c.gate.bound()) {
            c.diary.saveBody(today, null, null, "今天的来源正文")
            c.diary.saveBody(yesterday, null, null, "日历选择后的昨天正文")
        }
        openDiarySource(c, today)
        awaitText("今天的来源正文")
        compose.onNodeWithContentDescription("日历").performClick()
        awaitText("日记日历")
        compose.onNodeWithText(yesterday.dayOfMonth.toString()).performScrollTo().performClick()
        awaitText("日历选择后的昨天正文")
        compose.onNodeWithContentDescription("返回 AI 对话").performClick()
        awaitText("从这里查看日记记录")
        compose.onNode(hasText("AI") and isSelectable()).assertIsSelected()
    }

    @Test fun aDiaryOpenedFromAiCanStartAndOpenItsStocktake() {
        val c = container(ScriptedGateway(emptyList()))
        val today = AppClock.today()
        val account = runBlocking(c.gate.bound()) {
            c.diary.saveBody(today, null, null, "包含资产盘点入口的日记")
            val group = c.repository.createGroup("资产", false, 0)
            c.repository.createAccount(AccountDraft(group, "测试现金"), AppClock.millis() - 86_400_000L, 10_000, null)
        }
        openDiarySource(c, today)
        awaitText("包含资产盘点入口的日记")
        compose.onNodeWithText("去盘点").performScrollTo().performClick()
        awaitText("盘点")
        compose.onNodeWithContentDescription("返回").performClick()
        awaitText("包含资产盘点入口的日记")
        runBlocking(c.gate.bound()) {
            c.repository.createSnapshot(AppClock.millis() - 5_000, listOf(StocktakeEntry(account, 11_000)))
        }
        compose.waitUntil(8_000) { compose.onAllNodesWithText("去盘点").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("当天盘点").performScrollTo().performClick()
        awaitText("编辑盘点")
        compose.onNodeWithContentDescription("删除这次盘点").assertExists()
    }

    @Test fun retryWhileApplyingDoesNotRemoveTheQuestionOrInterruptedAnswer() {
        val gateway = ScriptedGateway(emptyList())
        val c = container(gateway)
        val store = ViewModelStore()
        val vm = compose.runOnIdle { AssistantViewModel(c).also { store.put("assistant", it) } }
        try {
            compose.waitUntil(8_000) { compose.runOnIdle { vm.state.value.loaded && vm.state.value.current != null } }
            val messages = listOf(AssistantMessage("q", "user", "需要保留的问题"), AssistantMessage("a", "assistant", "中断回答", status = "interrupted"))
            compose.runOnIdle {
                vm.state.value = AssistantState(loaded = true, currentId = "chat", applying = setOf("saving-proposal"),
                    conversations = listOf(AssistantConversation("chat", "测试", messages, createdAt = 1, updatedAt = 1)))
                vm.retry()
                assertEquals(messages, vm.state.value.current!!.messages)
            }
            assertTrue(gateway.requests.isEmpty())
        } finally { compose.runOnIdle { store.clear() } }
    }

    @Test fun anOlderDiaryProposalCannotBeConfirmedWhileAnotherAnswerIsGenerating() {
        val c = container(ScriptedGateway(emptyList()))
        val proposal = DiaryProposal("pending", AppClock.today().toString(), "保留的原文", "待确认的新正文")
        val state = AssistantState(loaded = true, currentId = "chat", busy = true, progress = "正在思考…",
            conversations = listOf(AssistantConversation("chat", "测试", listOf(
                AssistantMessage("old", "assistant", "已有候选预览", proposals = listOf(proposal), actionStates = mapOf(proposal.id to "pending")),
                AssistantMessage("new", "assistant", "另一条回答正在生成", status = "streaming"),
            ), scopes = setOf("diary"), createdAt = 1, updatedAt = 1)))
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) {
                    AssistantContent(state, "测试模型", "example.test", configured = true, network = true)
                }
            }
        }
        compose.onNodeWithText("查看全文").performScrollTo().performClick()
        awaitText("确认保存日记")
        compose.onNodeWithText("待确认的新正文").assertExists()
        compose.onNodeWithText("确认保存日记").assertIsNotEnabled()
        compose.onNodeWithText("复制正文").assertIsEnabled()
    }

    @Test fun structuredTodoProposalWritesOnlyAfterExplicitConfirmation() {
        val gateway = ScriptedGateway(listOf(
            call("propose_todo", "title" to "预约体检", "important" to "true"),
            "已为你起草新建待办，请在下方确认执行。",
        ))
        val c = container(gateway)
        show(c)
        send("帮我加个重要待办：预约体检")
        awaitText("新建待办")
        awaitText("确认执行")
        assertTrue(runBlocking { c.todos.loadOnce().todos.isEmpty() })
        compose.onNodeWithText("确认执行").performScrollTo().performClick()
        awaitText("已执行")
        val saved = runBlocking { c.todos.loadOnce().todos }
        assertEquals(1, saved.size)
        assertEquals("预约体检", saved.single().title)
        assertTrue(saved.single().important)
    }

    @Test fun expandingScopesKeepsTheCurrentConversationIntact() {
        val gateway = ScriptedGateway(listOf("先聊完待办。"))
        val c = container(gateway)
        runBlocking {
            c.assistantHistory.save(listOf(AssistantConversation(
                "todo-only", "待办沟通",
                listOf(
                    AssistantMessage("q", "user", "看看待办"),
                    AssistantMessage("a", "assistant", "先聊完待办。"),
                ),
                scopes = setOf("todos"), createdAt = 1, updatedAt = 2,
            )))
        }
        show(c)
        awaitText("先聊完待办。")
        compose.onNodeWithText("资料范围 · ", substring = true).performClick()
        awaitText("允许查阅的资料")
        compose.onNodeWithText("笔记").performClick()
        compose.onNodeWithText("使用所选范围").performClick()
        awaitText("先聊完待办。")
        compose.onNodeWithText("资料范围 · 待办、笔记").assertExists()
    }

    @Test fun reasoningStreamPreservesTrailingTokensWithinThrottleWindow() {
        val gateway = object : AiGateway {
            override suspend fun complete(system: String, user: String): String = error("Expected streamChat")
            override suspend fun streamChat(
                system: String,
                history: List<ChatTurn>,
                onText: suspend (String) -> Unit,
                onReasoning: suspend (String) -> Unit,
            ): String {
                onReasoning("第一段思考，")
                onReasoning("第一段思考，尾部关键结论。")
                onText("回答完毕。")
                return "回答完毕。"
            }
        }
        val c = container(gateway)
        show(c)
        send("请深度分析")
        awaitText("回答完毕。")
        compose.onNodeWithText("已深度思考", substring = true).performClick()
        awaitText("第一段思考，尾部关键结论。")
    }

    @Test fun traceAccordionCanBeManuallyCollapsedWhileRunning() {
        val state = AssistantState(
            loaded = true,
            currentId = "chat",
            busy = true,
            progress = "深度思考中…",
            conversations = listOf(
                AssistantConversation(
                    "chat",
                    "思考中",
                    listOf(
                        AssistantMessage(
                            "m1",
                            "assistant",
                            "",
                            reasoning = "正在推演每一步细节内容",
                            status = "streaming",
                        ),
                    ),
                    createdAt = 1,
                    updatedAt = 2,
                ),
            ),
        )
        compose.setContent {
            AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) {
                AssistantContent(state, "deepseek-reasoner", "api.deepseek.com", configured = true, network = true)
            }
        }
        compose.onNodeWithText("正在推演每一步细节内容").assertExists()
        compose.onNodeWithText("正在深度思考", substring = true).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("正在推演每一步细节内容").assertDoesNotExist()
    }

    @Test fun hidingAmountsInEmptyChatBlocksAssetSendAndAutoSwitchesForNonAssetPrompt() {
        val gateway = ScriptedGateway(listOf("今天先做最重要的待办。"))
        val c = container(gateway)
        c.settings.setBool(c.settings.hideAmounts, true)
        show(c)
        compose.onNodeWithTag("assistant-input").performTextInput("帮我看资产")
        compose.onNodeWithContentDescription("发送").assertIsNotEnabled()
        compose.onNodeWithText("安排今天的待办优先级").performClick()
        awaitText("今天先做最重要的待办。")
        compose.onNodeWithText("含资产资料的对话已隐藏").assertDoesNotExist()
        assertFalse(gateway.requests.single().system.substringAfter("可用工具：").contains("read_assets（"))
    }

    @Test fun completedAnswerWithAppliedActionHidesRegenerateButton() {
        val gateway = ScriptedGateway(listOf(
            call("propose_todo", "title" to "交电费"),
            "已起草新建待办，请确认。",
        ))
        val c = container(gateway)
        show(c)
        send("提醒我交电费")
        awaitText("确认执行")
        compose.onNodeWithText("确认执行").performScrollTo().performClick()
        awaitText("已执行")
        compose.onNodeWithText("重新生成").assertDoesNotExist()
    }

    @Test fun markdownTableColumnsAlignAndQuoteBarStretchesToContentHeight() {
        val markdown = """
            | Account | Balance |
            | --- | --- |
            | CheckingAccountPrimarySalaryCard | 128,450 |
            | Cash | 800 |

            > Line 1 of multi-line quote block
            > Line 2 of multi-line quote block
            > Line 3 of multi-line quote block
            > Line 4 of multi-line quote block
        """.trimIndent()
        val state = AssistantState(
            loaded = true,
            currentId = "chat",
            conversations = listOf(
                AssistantConversation(
                    "chat",
                    "表格与引用",
                    listOf(AssistantMessage("m1", "assistant", markdown)),
                    createdAt = 1,
                    updatedAt = 2,
                ),
            ),
        )
        compose.setContent {
            AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) {
                AssistantContent(state, "qwen-plus", "dashscope.aliyuncs.com", configured = true, network = true)
            }
        }
        compose.waitForIdle()
        val headerX = compose.onNodeWithText("Balance", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.left
        val row1X = compose.onNodeWithText("128,450", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.left
        val row2X = compose.onNodeWithText("800", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.left
        assertEquals("Column 2 header and row 1 must share the same left edge", headerX, row1X, 1f)
        assertEquals("Column 2 row 1 and row 2 must share the same left edge", row1X, row2X, 1f)
        val barBounds = compose.onNodeWithTag("markdown-quote-bar", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val quoteBounds = compose.onNodeWithText("Line 1 of multi-line quote block", substring = true, useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Quote bar height (${barBounds.height}) should stretch to quote text height (${quoteBounds.height})",
            barBounds.height >= quoteBounds.height * 0.85f,
        )
    }

    @Test fun clickingUserBubbleConfirmsBeforeOverwritingExistingDraft() {
        val gateway = ScriptedGateway(listOf("收到。"))
        val c = container(gateway)
        show(c)
        send("旧的提问内容")
        awaitText("收到。")
        compose.onNodeWithTag("assistant-input").performTextInput("正在编辑的新草稿")
        compose.onNodeWithContentDescription("复用提问").performClick()
        awaitText("替换输入框内容？")
        compose.onNodeWithText("取消").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("正在编辑的新草稿").assertExists()
        compose.onNodeWithContentDescription("复用提问").performClick()
        awaitText("替换输入框内容？")
        compose.onNodeWithText("替换").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("正在编辑的新草稿").assertDoesNotExist()
    }

    @Test fun savingApiKeyFromConfigSheetResumesQueuedQuestion() {
        val gateway = ScriptedGateway(listOf("配置完成后自动回答。"))
        val c = container(gateway)
        c.settings.setAiApiKey("")
        show(c)
        compose.onNodeWithTag("assistant-input").performTextInput("配置好再发")
        compose.onNodeWithContentDescription("发送").performClick()
        awaitText("AI 助手配置")
        compose.onNode(hasText("API Key") and hasSetTextAction()).performTextInput("sk-live-test")
        compose.onNodeWithText("保存配置").performScrollTo().performClick()
        awaitText("配置完成后自动回答。")
        assertEquals(1, gateway.requests.size)
    }

    @Test fun historySheetSupportsSearchAndRename() {
        val gateway = ScriptedGateway(emptyList())
        val c = container(gateway)
        runBlocking {
            c.assistantHistory.save(listOf(
                AssistantConversation("c1", "第一段对话", listOf(AssistantMessage("m1", "user", "关于基金定投")), scopes = setOf("notes"), createdAt = 1, updatedAt = 40),
                AssistantConversation("c2", "第二段对话", listOf(AssistantMessage("m2", "user", "周末爬山计划")), scopes = setOf("diary"), createdAt = 1, updatedAt = 30),
                AssistantConversation("c3", "第三段对话", listOf(AssistantMessage("m3", "user", "待办清单整理")), scopes = setOf("todos"), createdAt = 1, updatedAt = 20),
                AssistantConversation("c4", "第四段对话", listOf(AssistantMessage("m4", "user", "读书笔记复盘")), scopes = setOf("notes"), createdAt = 1, updatedAt = 10),
            ))
        }
        show(c)
        awaitText("关于基金定投")
        compose.onNodeWithContentDescription("对话历史").performClick()
        awaitText("本机对话")
        compose.onNodeWithText("搜索对话标题或内容…").performTextInput("爬山")
        compose.waitForIdle()
        compose.onNodeWithText("第二段对话").assertExists()
        compose.onNodeWithText("第一段对话").assertDoesNotExist()
        compose.onNodeWithContentDescription("重命名对话 第二段对话").performClick()
        awaitText("重命名对话")
        compose.onNode(hasText("对话标题") and hasSetTextAction()).performTextInput("（已确认）")
        compose.onNodeWithText("保存").performClick()
        compose.waitForIdle()
        assertTrue(runBlocking { c.assistantHistory.load().any { it.id == "c2" && it.title.contains("已确认") } })
    }

    @Test fun thinkingDisplayModeSupportsCompactAndOffAndPersistsViaQuickPill() {
        val c = container(ScriptedGateway(emptyList()))
        runBlocking {
            c.assistantHistory.save(listOf(AssistantConversation(
                "think-chat", "思考测试",
                listOf(
                    AssistantMessage(
                        "m1",
                        "assistant",
                        "最终回答内容。",
                        reasoning = "第一行思考\n第二行详细推理内容",
                        status = "complete",
                    ),
                ),
                scopes = setOf("notes"),
                createdAt = 1,
                updatedAt = 2,
            )))
        }
        show(c)
        awaitText("最终回答内容。")
        compose.onNodeWithTag("assistant-thinking-card").assertExists()
        compose.onNodeWithText("思考·完整").performClick()
        awaitText("思考·精简")
        assertEquals("compact", c.settings.assistantThinkingDisplay.value)
        compose.onNodeWithTag("assistant-thinking-card").assertExists()
        compose.onNodeWithText("思考·精简").performClick()
        awaitText("思考·关闭")
        assertEquals("off", c.settings.assistantThinkingDisplay.value)
        compose.onNodeWithTag("assistant-thinking-card").assertDoesNotExist()
        compose.onNodeWithText("思考·关闭").performClick()
        awaitText("思考·完整")
        compose.onNodeWithTag("assistant-thinking-card").assertExists()
    }

    @Test fun compactThinkingModeStaysCollapsedWhileStreamingUntilTapped() {
        val state = AssistantState(
            loaded = true,
            currentId = "chat",
            busy = true,
            progress = "深度思考中…",
            thinkingDisplayMode = com.assetboard.domain.ThinkingDisplayMode.COMPACT,
            conversations = listOf(
                AssistantConversation(
                    "chat",
                    "思考中",
                    listOf(
                        AssistantMessage(
                            "m1",
                            "assistant",
                            "",
                            reasoning = "第一行详细推理\n第二行详细推理",
                            status = "streaming",
                        ),
                    ),
                    createdAt = 1,
                    updatedAt = 2,
                ),
            ),
        )
        compose.setContent {
            AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) {
                AssistantContent(state, "deepseek-reasoner", "api.deepseek.com", configured = true, network = true)
            }
        }
        // Compact mode starts collapsed (full multi-line body not expanded yet)
        compose.onNodeWithText("第一行详细推理\n第二行详细推理").assertDoesNotExist()
        // Tapping the thinking bar expands it on demand
        compose.onNodeWithText("正在深度思考", substring = true).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("第一行详细推理\n第二行详细推理").assertExists()
    }

    @Test fun exportHtmlButtonInvokesCallbackAndRespectsHiddenAmounts() {
        var exportedId: String? = null
        val conv = AssistantConversation(
            "exp-1",
            "资产复盘",
            listOf(AssistantMessage("a1", "assistant", "净资产摘要")),
            scopes = setOf("assets"),
            createdAt = 1,
            updatedAt = 2,
        )
        val hiddenState = androidx.compose.runtime.mutableStateOf(false)
        compose.setContent {
            AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) {
                AssistantContent(
                    state = AssistantState(loaded = true, conversations = listOf(conv), currentId = conv.id),
                    model = "qwen-plus",
                    endpoint = "dashscope.aliyuncs.com",
                    configured = true,
                    network = true,
                    hidden = hiddenState.value,
                    onExportConversation = { exportedId = it.id },
                )
            }
        }
        compose.onNodeWithContentDescription("导出 HTML").assertIsEnabled().performClick()
        assertEquals("exp-1", exportedId)

        hiddenState.value = true
        compose.waitForIdle()
        compose.onNodeWithContentDescription("导出 HTML").assertIsNotEnabled()
    }

    @Test fun streamingTokensRenderThroughIsolatedFlowWithoutMutatingConversationState() {
        val conv = AssistantConversation(
            "stream-1",
            "流式对话",
            listOf(
                AssistantMessage("u1", "user", "讲个故事"),
                AssistantMessage("a1", "assistant", "", status = "streaming"),
            ),
            createdAt = 1,
            updatedAt = 2,
        )
        val overlayFlow = kotlinx.coroutines.flow.MutableStateFlow<com.assetboard.ui.assistant.StreamingOverlay?>(
            com.assetboard.ui.assistant.StreamingOverlay(conv.id, "a1", text = "从前有座山", progress = "正在思考…"),
        )
        compose.setContent {
            AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) {
                AssistantContent(
                    state = AssistantState(loaded = true, conversations = listOf(conv), currentId = conv.id, busy = true),
                    model = "qwen-plus",
                    endpoint = "dashscope.aliyuncs.com",
                    configured = true,
                    network = true,
                    streamingFlow = overlayFlow,
                )
            }
        }
        awaitText("从前有座山")
        overlayFlow.value = overlayFlow.value!!.copy(text = "从前有座山，山里有座庙。")
        awaitText("从前有座山，山里有座庙。")
    }

    @Test fun thinkingOffStillSurfacesFailedToolStepWarningAndUserBubbleExposesCopy() {
        val conv = AssistantConversation(
            "err-step",
            "失败步骤提示",
            listOf(
                AssistantMessage("u1", "user", "帮我查一下日记"),
                AssistantMessage(
                    id = "a1",
                    role = "assistant",
                    text = "部分操作未能完成。",
                    reasoning = "这里是不应显示的推理内容",
                    steps = listOf(com.assetboard.domain.AssistantToolStep("s1", "read_diary", "读取日记原文", status = "error")),
                    status = "complete",
                ),
            ),
            createdAt = 1,
            updatedAt = 2,
        )
        compose.setContent {
            AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) {
                AssistantContent(
                    state = AssistantState(
                        loaded = true,
                        conversations = listOf(conv),
                        currentId = conv.id,
                        thinkingDisplayMode = com.assetboard.domain.ThinkingDisplayMode.OFF,
                    ),
                    model = "qwen-plus",
                    endpoint = "dashscope.aliyuncs.com",
                    configured = true,
                    network = true,
                )
            }
        }
        compose.onNodeWithTag("assistant-thinking-card").assertDoesNotExist()
        compose.onNodeWithText("这里是不应显示的推理内容").assertDoesNotExist()
        compose.onNodeWithText("部分本地操作未成功：读取日记原文").assertExists()
        compose.onNodeWithContentDescription("复制提问").assertExists()
    }

    @Test fun artHeaderKeepsHeadingSemanticsAndSharesOneRowWithActions() {
        compose.setContent {
            AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) {
                AssistantContent(
                    state = AssistantState(loaded = true),
                    model = "qwen-plus",
                    endpoint = "dashscope.aliyuncs.com",
                    configured = true,
                    network = true,
                )
            }
        }
        val titleBounds = compose.onNode(hasText("日盈 AI") and isHeading()).fetchSemanticsNode().boundsInRoot
        val undoBounds = compose.onNodeWithContentDescription("操作时光机").fetchSemanticsNode().boundsInRoot
        assertTrue("AI art header should stay left of the first action chip without wrapping", titleBounds.right <= undoBounds.left)
        assertTrue("AI art header and actions should sit on the same horizontal band", undoBounds.top < titleBounds.bottom)
    }

    @Test
    @Config(sdk = [35], application = Application::class, qualifiers = "w320dp-h880dp-xxhdpi")
    fun narrowLargeTextSourceTitleWrapsWithoutOverflow() {
        val source = AssistantSource(
            "note",
            "reading-plan",
            "读书与长期成长：工作繁忙时仍然能坚持的小计划与每周回顾",
            "每周留下一个值得继续思考的问题，周末回看。",
        )
        val proposal = DiaryProposal(
            "draft",
            "2026-10-25",
            "今天读完第三章，想记下几个问题。",
            "今天读完第三章，留下几个值得继续思考的问题。周末再回看。",
            "diary-entry",
            1,
        )
        val message = AssistantMessage(
            "answer",
            "assistant",
            "找到了一篇相关笔记，也准备好了今天的日记预览。",
            sources = listOf(source),
            proposals = listOf(proposal),
            actionStates = mapOf(proposal.id to "pending"),
        )
        val conversation = AssistantConversation(
            "reading",
            "整理今天的阅读记录",
            listOf(message),
            scopes = setOf("diary", "notes"),
            createdAt = 1,
            updatedAt = 2,
        )
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 1.3f)) {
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
        }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        compose.onNodeWithText("查看全文").assertIsDisplayed()
        compose.onNodeWithContentDescription("对话历史").assertIsDisplayed()
        compose.onNodeWithTag("assistant-input").assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(source.title, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertFalse("A source title must wrap without dropping characters", layouts.single().hasVisualOverflow)
    }

    @Test fun multiStepTraceExpandsToShowToolSteps() {
        val userMsg = AssistantMessage(
            id = "u1",
            role = "user",
            text = "我过去一段时间的日记写得太机械化了，能帮我逐篇润色并整理重点吗？",
        )
        val steps = listOf(
            AssistantToolStep("s1", "read_diaries_range", "回顾近期日记", detail = "近 14 天", status = "done", durationMs = 140),
            AssistantToolStep("s2", "read_diary", "读取日记原文", detail = "2026-10-25", status = "done", durationMs = 45),
        )
        val aiMsg = AssistantMessage(
            id = "a1",
            role = "assistant",
            text = "已经为你读完近两周的 12 篇日记。\n\n- **保留真实细节**：去掉流水账连接词，突出你当时的情绪与画面。\n- **分批预览修改**：每篇都会生成独立对比预览，你确认后才会保存。",
            reasoning = "先按区间读取近 14 天日记概览，再并行读取每篇完整原文，避免遗漏上下文。",
            steps = steps,
            status = "complete",
        )
        val conv = AssistantConversation("triad", "日记润色", listOf(userMsg, aiMsg), createdAt = 1, updatedAt = 2)
        compose.setContent {
            AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) {
                AssistantContent(
                    AssistantState(true, listOf(conv), conv.id),
                    model = "qwen-plus",
                    endpoint = "dashscope.aliyuncs.com",
                    configured = true,
                    network = true,
                )
            }
        }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        compose.onNodeWithText("已执行 2 步本地操作 · 已深度思考").assertIsDisplayed().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("回顾近期日记").assertIsDisplayed()
    }

    @Test fun assetSnapshotGenerativeCardDisplaysMetricsAndUndoReceipt() {
        val assetCard = AssistantGenerativeCard(
            id = "card-assets",
            kind = "asset_snapshot",
            title = "净资产 ¥286,420.50",
            subtitle = "5 个活跃账户 · 本地记录",
            metrics = listOf(
                GenerativeCardMetric("总资产", "¥301,420.50"),
                GenerativeCardMetric("总负债", "¥15,000.00"),
                GenerativeCardMetric("较上次盘点", "+4,820.00", tone = "gain"),
            ),
            items = listOf(
                GenerativeCardItem("a1", "招行储蓄卡", "活期现金", "¥128,420.50", kind = "account"),
                GenerativeCardItem("a2", "沪深300定投", "投资账户", "¥173,000.00", kind = "account"),
            ),
            source = AssistantSource("assets", "overview", "资产总览"),
        )
        val todoCard = AssistantGenerativeCard(
            id = "card-todos",
            kind = "todo_list",
            title = "待办清单 (2)",
            subtitle = "点击勾选可直接完成/取消",
            items = listOf(
                GenerativeCardItem("t1", "提交 Q4 季度复盘", "今天 · 工作", important = true, checked = false, kind = "todo"),
                GenerativeCardItem("t2", "缴纳房租与水电", "明天", checked = true, kind = "todo"),
            ),
        )
        val receipt = AssistantExecutionReceipt(
            id = "rcpt-1",
            checkpointId = "cp-1",
            kind = "record_bill",
            title = "记一笔支出",
            summary = "餐饮 -¥45.00 · 微信零钱 · 午饭",
            sources = listOf(AssistantSource("account", "a1", "微信零钱")),
        )
        val msg = AssistantMessage(
            id = "super-1",
            role = "assistant",
            text = "已为你核对当前净资产，并直接记好午饭支出，下方可随时撤回。",
            cards = listOf(assetCard, todoCard),
            receipts = listOf(receipt),
            turnId = "turn-super",
        )
        val conv = AssistantConversation("super", "盘点并记账", listOf(msg), createdAt = 1, updatedAt = 2)
        compose.setContent {
            AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) {
                AssistantContent(
                    AssistantState(true, listOf(conv), conv.id),
                    model = "qwen-plus",
                    endpoint = "dashscope.aliyuncs.com",
                    configured = true,
                    network = true,
                )
            }
        }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        compose.onNodeWithText("净资产 ¥286,420.50").assertIsDisplayed()
        compose.onNodeWithText("总资产").assertIsDisplayed()
        compose.onNodeWithText("¥301,420.50").assertIsDisplayed()
        compose.onNodeWithText("撤回").assertIsDisplayed()
    }

    private fun openDiarySource(c: AppContainer, date: java.time.LocalDate) {
        c.settings.setBool(c.settings.networkEnabled, false)
        runBlocking {
            c.assistantHistory.save(listOf(AssistantConversation("diary-link", "日记导航",
                listOf(AssistantMessage("answer", "assistant", "从这里查看日记记录",
                    sources = listOf(AssistantSource("diary", date.toString(), "目标日记来源")))),
                scopes = setOf("diary"), createdAt = 1, updatedAt = 2)))
        }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { AppNav(open = null, onOpenHandled = {}) }
            }
        }
        compose.waitUntil(8_000) { compose.onAllNodes(hasText("AI") and isSelectable()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText("AI") and isSelectable()).performClick()
        awaitText("从这里查看日记记录")
        compose.onNodeWithText("查阅来源 · 1").performClick()
        compose.onNodeWithText("目标日记来源").performScrollTo().performClick()
    }

    @Test fun contextUsageIndicatorShowsPercentageAndOpensDetailSheet() {
        val conv = AssistantConversation(
            id = "ctx-1",
            title = "上下文测试",
            messages = listOf(
                AssistantMessage("u1", "user", "帮我复盘本月支出"),
                AssistantMessage("a1", "assistant", "本月总计支出 3,200 元。"),
            ),
            scopes = setOf("assets"),
            createdAt = 1,
            updatedAt = 2,
            lastPromptTokens = 32_000,
            lastCompletionTokens = 6_400,
            lastUsageMessageCount = 2,
        )
        compose.setContent {
            AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) {
                AssistantContent(
                    state = AssistantState(loaded = true, conversations = listOf(conv), currentId = conv.id),
                    model = "qwen-plus",
                    endpoint = "dashscope.aliyuncs.com",
                    configured = true,
                    network = true,
                )
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("assistant-context-usage").assertExists().performClick()
        awaitText("模型上下文占用")
        compose.onNodeWithText("服务端实测").assertExists()
        assertTrue(compose.onAllNodesWithText("30%", useUnmergedTree = true).fetchSemanticsNodes().size >= 2)
    }

    @Test fun welcomeHeaderStaysSingleLineAndHistorySupportsArchiveRestoreAndDelete() {
        val gateway = ScriptedGateway(emptyList())
        val c = container(gateway)
        runBlocking {
            c.assistantHistory.save(listOf(
                AssistantConversation(
                    "c1", "季度复盘",
                    listOf(AssistantMessage("m1", "user", "帮我复盘本季度收支")),
                    scopes = setOf("notes"), createdAt = 1, updatedAt = 30,
                ),
                AssistantConversation(
                    "c2", "读书清单",
                    listOf(AssistantMessage("m2", "user", "推荐三本书")),
                    scopes = setOf("notes"), createdAt = 1, updatedAt = 20,
                ),
            ))
        }
        show(c)
        awaitText("帮我复盘本季度收支")
        // Archive the currently active conversation from history sheet.
        compose.onNodeWithContentDescription("对话历史").performClick()
        awaitText("本机对话")
        compose.onNodeWithContentDescription("归档对话 季度复盘").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("季度复盘").assertDoesNotExist()
        compose.onNodeWithText("已归档 (1)").performClick()
        awaitText("季度复盘")
        assertTrue(runBlocking { c.assistantHistory.load().single { it.id == "c1" }.isArchived })

        // Restore archived conversation back to active list.
        compose.onNodeWithContentDescription("恢复对话 季度复盘").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("暂无已归档对话").assertExists()
        compose.onNodeWithText("对话 (2)").performClick()
        awaitText("季度复盘")
        assertFalse(runBlocking { c.assistantHistory.load().single { it.id == "c1" }.isArchived })

        // Archive again, then permanently delete from the archived tab.
        compose.onNodeWithContentDescription("归档对话 季度复盘").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("已归档 (1)").performClick()
        awaitText("季度复盘")
        compose.onNodeWithContentDescription("删除对话 季度复盘").performClick()
        awaitText("删除这段对话？")
        compose.onNodeWithText("删除对话").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("暂无已归档对话").assertExists()
        assertTrue(runBlocking { c.assistantHistory.load().none { it.id == "c1" } })

        // Opening a brand-new conversation shows the compact single-line welcome title.
        compose.onNodeWithText("对话 (1)").performClick()
        compose.onNodeWithText("读书清单").performClick()
        compose.onNodeWithContentDescription("新对话").performClick()
        awaitText("让记录，帮你想清下一步")
        val titleLayouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("让记录，帮你想清下一步", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(titleLayouts) }
        assertEquals("Welcome headline should fit on a single line without orphan wrapping", 1, titleLayouts.single().lineCount)
    }

    private fun container(gateway: AiGateway): AppContainer = TestContainers.open(ApplicationProvider.getApplicationContext(), gateway).also { c ->
        c.settings.setAiApiKey("test-only-assistant-key")
        c.settings.setBool(c.settings.networkEnabled, true)
        c.settings.setBool(c.settings.hideAmounts, false)
        runBlocking { c.assistantHistory.save(emptyList()) }
    }

    private fun show(c: AppContainer, open: (AssistantSource) -> Unit = {}) {
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { AssistantScreen(onOpenSource = open) }
            }
        }
        compose.waitUntil(8_000) {
            runCatching { compose.onNodeWithTag("assistant-input").assertIsEnabled() }.isSuccess
        }
    }

    private fun send(question: String) {
        compose.onNodeWithTag("assistant-input").performTextInput(question)
        compose.onNodeWithContentDescription("发送").performClick()
    }

    private fun awaitText(text: String) {
        compose.waitUntil(8_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun call(name: String, vararg args: Pair<String, String>): String = buildJsonObject {
        put("tool", name)
        put("args", buildJsonObject { args.forEach { (key, value) -> put(key, value) } })
    }.toString()

    private data class Request(val system: String, val history: List<ChatTurn>)

    private class ScriptedGateway(private val replies: List<String>, private val holdAfterReplies: Boolean = false) : AiGateway {
        val requests: MutableList<Request> = Collections.synchronizedList(mutableListOf())
        override suspend fun complete(system: String, user: String): String = error("Expected streamChat")
        override suspend fun streamChat(system: String, history: List<ChatTurn>, onText: suspend (String) -> Unit): String {
            val index = requests.size
            requests += Request(system, history.toList())
            if (holdAfterReplies && index >= replies.size) {
                onText("正在整理，还未完成")
                awaitCancellation()
            }
            val reply = replies.getOrElse(index) { error("Unexpected model request $index") }
            onText(reply)
            return reply
        }
    }
}
