package com.assetboard.data

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.assetboard.data.ai.AssistantConversation
import com.assetboard.data.ai.AssistantHistoryStore
import com.assetboard.data.ai.AssistantMessage
import com.assetboard.domain.AssistantActionProposal
import com.assetboard.domain.AssistantSource
import com.assetboard.domain.AssistantToolStep
import com.assetboard.domain.DiaryProposal
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AssistantHistoryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val profile = "history-test-${UUID.randomUUID()}"
    private val files = mutableListOf<File>()

    private fun store(id: String = profile): AssistantHistoryStore {
        files += AssistantHistoryStore.historyFile(context, id)
        return AssistantHistoryStore(context, id)
    }

    private fun file(id: String = profile) = AssistantHistoryStore.historyFile(context, id)

    @After fun clear() {
        files.distinct().forEach { file ->
            listOf("", ".bak", ".new").forEach { suffix -> File(file.path + suffix).delete() }
        }
    }

    @Test fun emptyHistoryAndRoundTripPreserveTheConversation() = runBlocking {
        val store = store()
        assertTrue(store.load().isEmpty())
        val conversation = conversation().copy(
            title = "今天的计划",
            scopes = setOf("diary", "todos"),
            messages = listOf(
                AssistantMessage("user", "user", "把这周的事情理一下\n保留重要事项"),
                AssistantMessage("answer", "assistant", "可以先做这件事。"),
            ),
        )
        store.save(listOf(conversation))
        assertEquals(listOf(conversation), store().load())
    }

    @Test fun profilesAreIsolatedAndUntrustedProfileNamesCannotEscapeTheDirectory() = runBlocking {
        val otherId = "$profile/../../other\\profile"
        val first = store()
        val second = store(otherId)
        first.save(listOf(conversation("first")))
        assertTrue(second.load().isEmpty())
        second.save(listOf(conversation("second")))
        assertEquals("first", first.load().single().id)
        assertEquals("second", second.load().single().id)
        val expectedDirectory = File(context.noBackupFilesDir, "assistant-history").canonicalFile
        assertEquals(expectedDirectory, file(otherId).canonicalFile.parentFile)
        assertTrue(file(otherId).name.matches(Regex("[a-f0-9]{64}\\.json")))
        assertFalse(file().name == file(otherId).name)
    }

    @Test fun reloadingPreservesPartialTextAndExpiresOnlyPendingActions() = runBlocking {
        val store = store()
        store.save(listOf(conversation().copy(messages = listOf(
            AssistantMessage(
                "answer", "assistant", "已经收到的半段回答", status = "streaming",
                actionStates = mapOf("p" to "pending", "a" to "applied", "r" to "rejected", "e" to "expired"),
            ),
            AssistantMessage("failed", "assistant", "网络不可用", status = "error"),
        ))))
        val restored = store().load().single().messages
        assertEquals("interrupted", restored[0].status)
        assertEquals("已经收到的半段回答", restored[0].text)
        assertEquals(mapOf("p" to "expired", "a" to "applied", "r" to "rejected", "e" to "expired"), restored[0].actionStates)
        assertEquals("error", restored[1].status)
        store.save(listOf(conversation().copy(messages = restored)))
        assertEquals(restored, store().load().single().messages)
    }

    @Test fun sourcesAndProposalsRoundTripButUnconfirmedProposalsExpire() = runBlocking {
        val store = store()
        val source = AssistantSource("diary", "entry-1", "12月4日日记", "今天完成了计划")
        val proposal = DiaryProposal("proposal-1", "2026-12-04", "原文", "整理后的正文", "entry-1", 7)
        val applied = proposal.copy(id = "proposal-2")
        store.save(listOf(conversation().copy(messages = listOf(
            AssistantMessage(
                "answer", "assistant", "已整理好，请查看修改。",
                sources = listOf(source), proposals = listOf(proposal, applied),
                actionStates = mapOf(applied.id to "applied"),
            ),
        ))))
        val restored = store().load().single().messages.single()
        assertEquals(listOf(source), restored.sources)
        assertEquals(listOf(proposal, applied), restored.proposals)
        assertEquals(mapOf(proposal.id to "expired", applied.id to "applied"), restored.actionStates)
    }

    @Test fun corruptHistoryCannotBeSilentlyOverwrittenByAnotherStore() = runBlocking {
        val store = store()
        store.save(listOf(conversation()))
        val corrupt = "{broken history"
        file().writeText(corrupt)
        val loadError = ioFailure { store.load() }
        assertTrue(loadError.message.orEmpty().contains("原文件已保留"))
        ioFailure { store().save(listOf(conversation("replacement"))) }
        assertEquals(corrupt, file().readText())
    }

    @Test fun unsupportedFutureHistoryIsPreserved() = runBlocking {
        val store = store()
        store.save(listOf(conversation()))
        val future = file().readText().replace("\"version\":1", "\"version\":2")
        file().writeText(future)
        assertTrue(ioFailure { store.load() }.message.orEmpty().contains("请升级"))
        ioFailure { store.save(emptyList()) }
        assertEquals(future, file().readText())
    }

    @Test fun keepsTwentyMostRecentlyUpdatedConversationsAndSixtyNewestMessages() = runBlocking {
        val store = store()
        val conversations = (0..20).map { index ->
            conversation("c$index").copy(
                updatedAt = index.toLong(),
                messages = (0..60).map { AssistantMessage("m$it", "user", "消息 $it") },
            )
        }
        store.save(conversations)
        val restored = store.load()
        assertEquals(20, restored.size)
        assertEquals((20 downTo 1).map { "c$it" }, restored.map { it.id })
        restored.forEach {
            assertEquals(60, it.messages.size)
            assertEquals("m1", it.messages.first().id)
            assertEquals("m60", it.messages.last().id)
        }
    }

    @Test fun fileSizeLimitAllowsTheBoundaryAndRejectsOneExtraByteWithoutLosingHistory() = runBlocking {
        val store = store()
        val seed = conversation().copy(messages = listOf(AssistantMessage("message", "user", "")))
        store.save(listOf(seed))
        val remaining = AssistantHistoryStore.MAX_FILE_BYTES - file().length().toInt()
        val atLimit = seed.copy(messages = listOf(seed.messages.single().copy(text = "x".repeat(remaining))))
        store.save(listOf(atLimit))
        assertEquals(AssistantHistoryStore.MAX_FILE_BYTES.toLong(), file().length())
        val tooLarge = atLimit.copy(messages = listOf(atLimit.messages.single().copy(text = "x".repeat(remaining + 1))))
        assertTrue(ioFailure { store.save(listOf(tooLarge)) }.message.orEmpty().contains("过大"))
        assertEquals(listOf(atLimit), store.load())
    }

    @Test fun oversizedInputFileIsNotReadOrReplaced() = runBlocking {
        val store = store()
        store.save(listOf(conversation()))
        file().writeBytes(ByteArray(AssistantHistoryStore.MAX_FILE_BYTES + 1) { 'x'.code.toByte() })
        ioFailure { store.load() }
        ioFailure { store.save(emptyList()) }
        assertEquals((AssistantHistoryStore.MAX_FILE_BYTES + 1).toLong(), file().length())
    }

    @Test fun atomicBackupRecoversTheLastCompleteSave() = runBlocking {
        val store = store()
        val saved = conversation()
        store.save(listOf(saved))
        file().copyTo(File(file().path + ".bak"))
        file().writeText("unfinished replacement")
        assertEquals(listOf(saved), store().load())
        assertFalse(File(file().path + ".bak").exists())
    }

    @Test fun loadExpiresPendingActionsMarksRunningStepsErrorAndPreservesReasoning() = runBlocking {
        val store = store()
        val pendingAction = AssistantActionProposal("act-1", "create_todo", "新建待办", "买牛奶")
        val appliedAction = AssistantActionProposal("act-2", "record_bill", "记一笔支出", "餐饮 -30 元")
        val msg = AssistantMessage(
            id = "a1",
            role = "assistant",
            text = "正在整理",
            reasoning = "先核对清单和近期消费",
            steps = listOf(
                AssistantToolStep("s1", "read_todos", "查看待办清单", status = "done"),
                AssistantToolStep("s2", "read_bills", "查阅账单收支", status = "running"),
            ),
            actions = listOf(pendingAction, appliedAction),
            status = "streaming",
            actionStates = mapOf(pendingAction.id to "pending", appliedAction.id to "applied"),
        )
        store.save(listOf(conversation().copy(messages = listOf(msg))))
        val restored = store().load().single().messages.single()
        assertEquals("interrupted", restored.status)
        assertEquals("先核对清单和近期消费", restored.reasoning)
        assertEquals("done", restored.steps[0].status)
        assertEquals("error", restored.steps[1].status)
        assertEquals("expired", restored.actionStates[pendingAction.id])
        assertEquals("applied", restored.actionStates[appliedAction.id])
    }

    @Test fun archivedConversationsRoundTripAndKeepSeparateRetentionBudget() = runBlocking {
        val store = store()
        val active = (1..22).map { i -> conversation("a$i").copy(updatedAt = i.toLong()) }
        val archived = (1..5).map { i -> conversation("ar$i").copy(updatedAt = i.toLong(), archivedAt = 100L + i) }
        store.save(active + archived)
        val restored = store().load()
        val restoredActive = restored.filter { !it.isArchived }
        val restoredArchived = restored.filter { it.isArchived }
        assertEquals(20, restoredActive.size)
        assertEquals(5, restoredArchived.size)
        assertEquals((5 downTo 1).map { "ar$it" }, restoredArchived.map { it.id })
    }

    private fun conversation(id: String = "conversation") = AssistantConversation(
        id = id, title = "会话", createdAt = 10, updatedAt = 20,
    )

    private suspend fun ioFailure(block: suspend () -> Any?): IOException {
        try {
            block()
        } catch (error: IOException) {
            return error
        }
        throw AssertionError("Expected a user-readable IOException")
    }
}
