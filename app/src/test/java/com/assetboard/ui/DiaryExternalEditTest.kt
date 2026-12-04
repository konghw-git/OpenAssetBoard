package com.assetboard.ui

import android.app.Application
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.assetboard.TestContainers
import com.assetboard.data.BodySave
import com.assetboard.domain.AppClock
import com.assetboard.ui.diary.DiaryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@OptIn(ExperimentalCoroutinesApi::class)
class DiaryExternalEditTest {
    @Test fun assistantConfirmationRefreshesACleanOpenEditorAndItsNextSave() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val container = TestContainers.open(ApplicationProvider.getApplicationContext())
        val store = ViewModelStore()
        try {
            container.settings.setBool(container.settings.networkEnabled, false)
            val day = AppClock.today()
            withContext(container.gate.bound()) { container.diary.saveBody(day, null, null, "原始正文") }
            val original = container.diary.entryOn(day)!!
            val vm = DiaryViewModel(container)
            store.put("diary", vm)
            withTimeout(5_000) { vm.session.first { it?.text?.value == "原始正文" } }
            val saved = withContext(container.gate.bound()) {
                container.diary.applyAssistantProposal(day, original.id, original.bodyRev, original.body, "用户确认的助手正文")
            }
            assertTrue(saved is BodySave.Saved)
            withTimeout(3_000) {
                while (vm.session.value?.text?.value != "用户确认的助手正文") delay(10)
            }
            val refreshed = vm.session.value!!
            vm.onInput("用户确认的助手正文，接着写")
            assertTrue(withContext(container.gate.bound()) { vm.session.value!!.saveNow() })
            assertEquals("用户确认的助手正文，接着写", container.diary.entryOn(day)!!.body)
            withTimeout(5_000) { vm.entry.first { it?.body == "用户确认的助手正文，接着写" } }
            delay(100)
            assertSame("the editor's own save must not reset its input session", refreshed, vm.session.value)
            assertEquals(listOf("原始正文"), container.diary.observeDrafts().first().map { it.text })
        } finally {
            store.clear()
            TestContainers.closeAll()
            Dispatchers.resetMain()
        }
    }

    @Test fun anExternalChangeNeverReloadsOverDirtyEditorText() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val container = TestContainers.open(ApplicationProvider.getApplicationContext())
        val store = ViewModelStore()
        try {
            container.settings.setBool(container.settings.networkEnabled, false)
            val day = AppClock.today()
            withContext(container.gate.bound()) { container.diary.saveBody(day, null, null, "原始正文") }
            val original = container.diary.entryOn(day)!!
            val vm = DiaryViewModel(container)
            store.put("diary", vm)
            val session = withTimeout(5_000) { vm.session.first { it?.text?.value == "原始正文" }!! }
            vm.onInput("尚未保存的个人补充")
            withContext(container.gate.bound()) {
                container.diary.saveBody(day, original.id, original.bodyRev, "外部更新的正文")
            }
            withTimeout(5_000) { vm.entry.first { it?.body == "外部更新的正文" } }
            delay(100)
            assertSame(session, vm.session.value)
            assertEquals("尚未保存的个人补充", vm.session.value!!.text.value)
        } finally {
            store.clear()
            TestContainers.closeAll()
            Dispatchers.resetMain()
        }
    }

    @Test fun unchangedTextWithANewExternalRevisionRefreshesTheSaveAnchor() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val container = TestContainers.open(ApplicationProvider.getApplicationContext())
        val store = ViewModelStore()
        try {
            container.settings.setBool(container.settings.networkEnabled, false)
            val day = AppClock.today()
            withContext(container.gate.bound()) { container.diary.saveBody(day, null, null, "相同正文") }
            val original = container.diary.entryOn(day)!!
            val vm = DiaryViewModel(container)
            store.put("diary", vm)
            val session = withTimeout(5_000) { vm.session.first { it?.text?.value == "相同正文" }!! }
            withContext(container.gate.bound()) {
                container.diary.saveBody(day, original.id, original.bodyRev, original.body)
            }
            withTimeout(3_000) { vm.session.first { it != null && it !== session } }
            vm.onInput("相同正文后的继续输入")
            assertTrue(withContext(container.gate.bound()) { vm.session.value!!.saveNow() })
            assertEquals("相同正文后的继续输入", container.diary.entryOn(day)!!.body)
            assertTrue(container.diary.observeDrafts().first().isEmpty())
        } finally {
            store.clear()
            TestContainers.closeAll()
            Dispatchers.resetMain()
        }
    }
}
