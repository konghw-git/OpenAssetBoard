package com.assetboard.reminder

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Rings for a strong reminder: alarm sound and vibration, a full-screen notification, at most
 * five minutes. Started from the alarm receiver (an exempt case) or from the alarm screen; never
 * from the boot broadcast, which Android 15 forbids for media-playback services.
 */
class RingService : Service() {
    private var player: MediaPlayer? = null
    private var focusRequest: AudioFocusRequest? = null
    private var vibrator: Vibrator? = null
    private val handler = Handler(Looper.getMainLooper())
    private var token: ReminderToken? = null
    private var title: String = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            val expected = ReminderToken.from(intent)
            if (expected == null || token == expected) stopRinging()
            else if (token == null && startId == 1) stopSelf()
            return START_NOT_STICKY
        }
        val t = intent?.let { ReminderToken.from(it) } ?: run { stopSelf(); return START_NOT_STICKY }
        val title = intent.getStringExtra(AlarmActivity.EXTRA_TITLE).orEmpty()
        if (t.id == ReminderScheduler.TEST_ID) {
            // The preview needs no database check. Its stop action works as soon as it is posted.
            ring(t, title)
            return START_NOT_STICKY
        }
        // Started with startForegroundService: it must be in the foreground at once, whatever the
        // check below says, or the system kills the app.
        // Every such start needs it, also while another reminder rings: that one keeps its notification.
        val current = token?.takeIf { it.id != t.id }
        ServiceCompat.startForeground(
            this,
            Notifier.notificationId((current ?: t).id),
            if (current != null) Notifier.ringing(this, this.title, current) else Notifier.ringing(this, title, t),
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0,
        )
        // Then checked before anything sounds: the todo may be done, edited or gone by now.
        val container = ReminderScheduler.container(this)
        container.appScope.launch {
            val live = container.reminders.stillLive(t)
            handler.post {
                when {
                    live -> ring(t, title)
                    // Nothing else is ringing: leave the foreground and stop.
                    token == null || token?.id == t.id -> stopRinging()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun ring(t: ReminderToken, title: String) {
        val previous = token
        if (previous != null && previous.id != t.id && previous.id != ReminderScheduler.TEST_ID) {
            // A second strong reminder takes over; the first stays as an unhandled note.
            getSystemService(NotificationManager::class.java).notify(Notifier.notificationId(previous.id), Notifier.unhandled(this, this.title, previous))
        }
        token = t
        this.title = title
        _ringing.value = t
        val n = Notifier.ringing(this, title, t)
        ServiceCompat.startForeground(
            this, Notifier.notificationId(t.id), n,
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0,
        )
        startSound()
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ timeout() }, if (t.id == ReminderScheduler.TEST_ID) TEST_RING_MS else MAX_RING_MS)
    }

    private fun startSound() {
        val audio = getSystemService(AudioManager::class.java)
        val inCall = audio?.mode == AudioManager.MODE_IN_CALL || audio?.mode == AudioManager.MODE_IN_COMMUNICATION
        if (player == null && !inCall) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            if (focusRequest == null && audio != null) {
                focusRequest = runCatching {
                    AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                        .setAudioAttributes(attrs)
                        .build()
                        .also { audio.requestAudioFocus(it) }
                }.getOrNull()
            }
            player = runCatching {
                MediaPlayer().apply {
                    setAudioAttributes(attrs)
                    setDataSource(this@RingService, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))
                    isLooping = true
                    prepare()
                    start()
                }
            }.getOrNull()
        }
        if (vibrator == null) {
            vibrator = if (Build.VERSION.SDK_INT >= 31) getSystemService(VibratorManager::class.java).defaultVibrator else @Suppress("DEPRECATION") getSystemService(Vibrator::class.java)
            vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 600), 0))
        }
    }

    private fun releaseAudioFocus() {
        val req = focusRequest ?: return
        focusRequest = null
        runCatching { getSystemService(AudioManager::class.java)?.abandonAudioFocusRequest(req) }
    }

    /** Five minutes unanswered: stop, leave a silent note. */
    private fun timeout() {
        val t = token
        stopRinging()
        if (t != null && t.id != ReminderScheduler.TEST_ID) getSystemService(NotificationManager::class.java).notify(Notifier.notificationId(t.id), Notifier.unhandled(this, title, t))
    }

    private fun stopRinging() {
        handler.removeCallbacksAndMessages(null)
        player?.runCatching { stop(); release() }
        player = null
        releaseAudioFocus()
        vibrator?.cancel()
        vibrator = null
        _ringing.value = null
        token = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
        AlarmActivity.finishAll()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        player?.runCatching { release() }
        releaseAudioFocus()
        vibrator?.cancel()
        _ringing.value = null
        super.onDestroy()
    }

    companion object {
        const val MAX_RING_MS = 5 * 60_000L
        private const val TEST_RING_MS = 15_000L
        private const val ACTION_STOP = "stop"

        private val _ringing = MutableStateFlow<ReminderToken?>(null)
        val ringing = _ringing.asStateFlow()
        val ringingFor: String? get() = ringing.value?.id

        /** Falls back to the channel-sound notification when the system refuses the service. */
        fun start(context: Context, token: ReminderToken, title: String, lateMinutes: Long = 0) {
            val intent = token.into(Intent(context, RingService::class.java)).putExtra(AlarmActivity.EXTRA_TITLE, title)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                val container = ReminderScheduler.container(context)
                container.appScope.launch {
                    val todo = container.todos.todo(token.id) ?: return@launch
                    context.getSystemService(NotificationManager::class.java)
                        .notify(Notifier.notificationId(token.id), Notifier.bootStrong(context, todo, token, lateMinutes))
                    container.reminders.scheduleUnhandled(token, title)
                }
            }
        }

        fun stop(context: Context, expected: ReminderToken? = ringing.value) {
            if (expected == null || ringing.value != expected) return
            runCatching { context.startService(expected.into(Intent(context, RingService::class.java).setAction(ACTION_STOP))) }
        }
    }
}
