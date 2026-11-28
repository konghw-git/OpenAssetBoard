package com.assetboard.reminder

import android.app.Application
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TestReminderStopTest {
    @Test fun testNotificationOffersOneStopAction() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val token = ReminderToken(ReminderScheduler.TEST_ID, 0, 0)
        val note = Notifier.ringing(app, "测试强提醒", token)
        assertEquals(listOf("停止测试响铃"), note.actions.map { it.title.toString() })
    }

    @Test fun stopOnTheTestNotificationStopsTheRingingService() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Notifier.ensureChannels(app)
        val token = ReminderToken(ReminderScheduler.TEST_ID, 0, 0)
        val service = Robolectric.buildService(RingService::class.java).create()
        try {
            service.get().onStartCommand(token.into(Intent(app, RingService::class.java)), 0, 1)
            assertEquals(token.id, RingService.ringingFor)
            runBlocking { ReminderActionReceiver.handle(app, ReminderActionReceiver.STOP, token) }
            val stop = shadowOf(app).nextStartedService
            assertNotNull("Stopping the test must reach the service that plays the sound", stop)
            service.get().onStartCommand(stop, 0, 2)
            assertNull(RingService.ringingFor)
        } finally {
            service.destroy()
        }
    }

    @Test fun unansweredPreviewStopsItself() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Notifier.ensureChannels(app)
        val token = ReminderToken(ReminderScheduler.TEST_ID, 0, 0)
        val service = Robolectric.buildService(RingService::class.java).create()
        try {
            service.get().onStartCommand(token.into(Intent(app, RingService::class.java)), 0, 1)
            assertEquals(token.id, RingService.ringingFor)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(15))
            assertNull(RingService.ringingFor)
        } finally {
            service.destroy()
        }
    }
}
