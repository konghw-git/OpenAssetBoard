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
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.assetboard.PinnedClock
import com.assetboard.data.ThemeMode
import com.assetboard.data.ai.AssistantConversation
import com.assetboard.data.ai.AssistantMessage
import com.assetboard.domain.AssistantActionProposal
import com.assetboard.domain.AssistantExecutionReceipt
import com.assetboard.domain.AssistantGenerativeCard
import com.assetboard.domain.AssistantSource
import com.assetboard.domain.AssistantToolStep
import com.assetboard.domain.DiaryProposal
import com.assetboard.domain.GenerativeCardItem
import com.assetboard.domain.GenerativeCardMetric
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

    @Test fun richMarkdownTraceAndActionProposalLight() = richConversation(ThemeMode.LIGHT, "assistant-rich-light")

    @Test fun richMarkdownTraceAndActionProposalDark() = richConversation(ThemeMode.DARK, "assistant-rich-dark")

    @Test fun superAgentCardsAndReceiptLight() = superAgentShowcase(ThemeMode.LIGHT, "assistant-super-light")

    @Test fun superAgentCardsAndReceiptDark() = superAgentShowcase(ThemeMode.DARK, "assistant-super-dark")

    @Test fun dialogueTriadUserThinkingAndReplyLight() = dialogueTriad(ThemeMode.LIGHT, "assistant-dialogue-light")

    @Test fun dialogueTriadUserThinkingAndReplyDark() = dialogueTriad(ThemeMode.DARK, "assistant-dialogue-dark")

    @Test fun batchConfirmLight() {
        val msg = AssistantMessage(
            id = "batch-confirm",
            role = "assistant",
            text = "已整理好近两天日记并顺手修订读书笔记，可勾选微调后一键全部确认，改得不对可单独撤回。",
            turnId = "turn-batch",
            proposals = listOf(
                DiaryProposal("dp1", "2026-10-24", "昨天忙到很晚，整理完资料才睡。", "　　昨天连轴转处理完实验数据，虽然睡得晚，但关键结论已经落地。"),
                DiaryProposal("dp2", "2026-10-25", "今天慢跑五公里，状态不错。", "　　清晨慢跑五公里，呼吸和配速都很稳，一整天精力充沛。"),
            ),
            actions = listOf(
                AssistantActionProposal(
                    id = "ap1",
                    kind = "write_note",
                    title = "修改笔记片段",
                    summary = "更新《阅读清单》十月读书目标",
                    riskTier = "medium",
                    diffBefore = "十月计划：读完三本书。",
                    diffAfter = "十月计划：读完五本书并整理读书卡片。",
                ),
            ),
            actionStates = mapOf("dp1" to "pending", "dp2" to "pending", "ap1" to "pending"),
            status = "complete",
        )
        val conversation = AssistantConversation(
            id = "batch-conv",
            title = "批量润色日记与笔记",
            messages = listOf(
                AssistantMessage("u-batch", "user", "帮我一起润色这两天日记，并顺手更新阅读清单笔记"),
                msg,
            ),
            scopes = setOf("diary", "notes"),
            createdAt = 1,
            updatedAt = 2,
        )
        show(ThemeMode.LIGHT, AssistantState(loaded = true, conversations = listOf(conversation), currentId = conversation.id))
        compose.onNodeWithText("待确认修改（3 项）").assertIsDisplayed()
        compose.onNodeWithText("一键确认全部 (3)").assertIsDisplayed()
        capture("assistant-batch-confirm-light")
    }

    @Test fun batchReceiptRollbackLight() {
        val dp1 = DiaryProposal("dp1", "2026-10-24", "原文一", "修改后一")
        val dp2 = DiaryProposal("dp2", "2026-10-25", "原文二", "修改后二")
        val msg = AssistantMessage(
            id = "batch-receipt",
            role = "assistant",
            text = "已完成全部 3 项修改，若其中某一条改得不够理想，点对应「撤回」即可只回退这一项。",
            turnId = "turn-batch",
            proposals = listOf(dp1, dp2),
            receipts = listOf(
                AssistantExecutionReceipt(
                    id = "rc1",
                    checkpointId = "cp1",
                    kind = "write_diary",
                    title = "保存日记",
                    summary = "已更新 2026-10-24 日记",
                    proposalId = "dp1",
                    sources = listOf(AssistantSource("diary", "2026-10-24", "2026-10-24 日记")),
                    reverted = true,
                ),
                AssistantExecutionReceipt(
                    id = "rc2",
                    checkpointId = "cp2",
                    kind = "write_diary",
                    title = "保存日记",
                    summary = "已更新 2026-10-25 日记",
                    proposalId = "dp2",
                    sources = listOf(AssistantSource("diary", "2026-10-25", "2026-10-25 日记")),
                    reverted = false,
                ),
                AssistantExecutionReceipt(
                    id = "rc3",
                    checkpointId = "cp3",
                    kind = "write_note",
                    title = "修改笔记片段",
                    summary = "已更新《阅读清单》",
                    proposalId = "ap1",
                    sources = listOf(AssistantSource("note", "n1", "阅读清单")),
                    reverted = false,
                ),
            ),
            actionStates = mapOf("dp1" to "applied", "dp2" to "applied", "ap1" to "applied"),
            status = "complete",
        )
        val conversation = AssistantConversation(
            id = "batch-receipt-conv",
            title = "批量确认与局部撤回",
            messages = listOf(
                AssistantMessage("u-batch", "user", "帮我一起润色这两天日记，并更新阅读清单"),
                msg,
            ),
            scopes = setOf("diary", "notes"),
            createdAt = 1,
            updatedAt = 2,
        )
        show(ThemeMode.LIGHT, AssistantState(loaded = true, conversations = listOf(conversation), currentId = conversation.id))
        compose.onNodeWithText("已执行 3 项 · 已撤回 1 项").assertIsDisplayed()
        compose.onNodeWithText("全部撤回").assertIsDisplayed()
        capture("assistant-batch-receipt-light")
    }

    private fun dialogueTriad(mode: ThemeMode, name: String) {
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
        show(mode, AssistantState(true, listOf(conv), conv.id))
        compose.onNodeWithText("已执行 2 步本地操作 · 已深度思考").assertIsDisplayed().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("回顾近期日记").assertIsDisplayed()
        capture(name)
    }

    private fun superAgentShowcase(mode: ThemeMode, name: String) {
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
        show(mode, AssistantState(true, listOf(conv), conv.id))
        compose.onNodeWithText("净资产 ¥286,420.50").assertIsDisplayed()
        compose.onNodeWithText("撤回").assertIsDisplayed()
        capture(name)
    }

    private fun richConversation(mode: ThemeMode, name: String) {
        val markdown = """
            ### 本月支出概览

            | 分类 | 金额 | 占比 |
            | --- | --- | --- |
            | 餐饮与日常采购 | ¥1,280.00 | 56.0% |
            | 交通 | ¥320.00 | 14.0% |

            > 以上依据本地已记录账单统计，不包含未录入的零星现金支出。
            > 建议先核对大额消费账户余额，再规划下月预算。
        """.trimIndent()
        val action = AssistantActionProposal(
            id = "bill-1",
            kind = "record_bill",
            title = "记一笔支出",
            summary = "餐饮 -38.00 元 · 微信零钱",
            fields = linkedMapOf("类型" to "支出", "金额" to "-38.00 元", "分类" to "餐饮", "账户" to "微信零钱", "日期" to "2026-10-25"),
        )
        val steps = listOf(
            AssistantToolStep("s1", "read_assets", "查阅资产与趋势", status = "done"),
            AssistantToolStep("s2", "read_bills", "查阅账单收支", detail = "2026-10-01 ~ 2026-10-25", status = "done"),
        )
        val message = AssistantMessage(
            id = "rich-answer",
            role = "assistant",
            text = markdown,
            reasoning = "先并行核对总资产结构与近 30 天分类支出，再为这笔咖啡生成待确认记账卡片。",
            steps = steps,
            actions = listOf(action),
            actionStates = mapOf(action.id to "pending"),
        )
        val conversation = AssistantConversation(
            "rich", "分析支出并记账", listOf(message), scopes = setOf("assets", "todos", "diary", "notes"), createdAt = 1, updatedAt = 2,
        )
        show(mode, AssistantState(true, listOf(conversation), conversation.id))
        compose.onNodeWithText("确认执行").assertIsDisplayed()
        compose.onNodeWithText("本月支出概览").assertIsDisplayed()
        capture(name)
    }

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
