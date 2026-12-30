package com.assetboard.data

import android.content.Context
import androidx.core.content.edit
import com.assetboard.BuildConfig
import com.assetboard.data.sync.currentSyncServerUrl
import com.assetboard.domain.AppClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) { SYSTEM("跟随系统"), LIGHT("浅色"), DARK("深色") }

/**
 * How a card deck opens: the [CAROUSEL] or the one-per-row [LIST] of the "open in one tap" mode.
 * [stored] is what goes to disk, so renaming the entries cannot break a remembered choice.
 */
enum class DeckMode(val stored: String) { CAROUSEL("carousel"), LIST("list") }

/** Why the last backup did not happen, and when. */
data class BackupFailure(val reason: String, val at: Long)

/** Per-device preferences and bookkeeping; none of it is user data, so none is backed up. */
class SettingsStore(context: Context, private val profileId: String = Profile.LOCAL_ID) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val aiKeySlot = if (profileId == Profile.LOCAL_ID) KEY_AI_API_KEY else "${KEY_AI_API_KEY}_$profileId"
    private val aiBaseSlot = if (profileId == Profile.LOCAL_ID) KEY_AI_BASE_URL else "${KEY_AI_BASE_URL}_$profileId"
    private val aiModelSlot = if (profileId == Profile.LOCAL_ID) KEY_AI_MODEL else "${KEY_AI_MODEL}_$profileId"
    private val aiUpdatedSlot = if (profileId == Profile.LOCAL_ID) KEY_AI_UPDATED_AT else "${KEY_AI_UPDATED_AT}_$profileId"

    /** Invoked after a local edit to AI credentials/model so a signed-in account can push it. */
    var onAiConfigChanged: (() -> Unit)? = null
    /** Only explicit setting changes can resume automatic cloud sync. */
    var onAutomaticSyncEnabled: (() -> Unit)? = null
    /** Invoked when display preferences that affect home-screen widgets change. */
    var onDisplayPreferenceChanged: (() -> Unit)? = null
    /** Invoked when the master networking switch is turned off so in-flight checks can cancel. */
    var onNetworkDisabled: (() -> Unit)? = null

    private val _themeMode = MutableStateFlow(
        runCatching { ThemeMode.valueOf(prefs.getString(KEY_THEME, null) ?: "") }.getOrDefault(ThemeMode.SYSTEM),
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    /** Chinese market convention by default: gains red, losses green. */
    /** The glass of todo and note cards: [GLASS_CLEAR] or [GLASS_DEEP]. */
    private val _glass = MutableStateFlow(prefs.getString(KEY_GLASS, null) ?: GLASS_CLEAR)
    val glass: StateFlow<String> = _glass.asStateFlow()

    fun setGlass(value: String) {
        prefs.edit { putString(KEY_GLASS, value) }
        _glass.value = value
    }

    private val _upIsRed = MutableStateFlow(prefs.getBoolean(KEY_UP_RED, true))
    val upIsRed: StateFlow<Boolean> = _upIsRed.asStateFlow()

    private val _currency = MutableStateFlow(com.assetboard.domain.CurrencyUnit.fromCode(prefs.getString(KEY_CURRENCY, null)))
    val currency: StateFlow<com.assetboard.domain.CurrencyUnit> = _currency.asStateFlow()

    fun setCurrency(unit: com.assetboard.domain.CurrencyUnit) {
        prefs.edit { putString(KEY_CURRENCY, unit.code) }
        _currency.value = unit
        onDisplayPreferenceChanged?.invoke()
    }

    private val _groupIcons = MutableStateFlow(decodeGroupIcons(prefs.getString(KEY_GROUP_ICONS, null)))
    val groupIcons: StateFlow<Map<String, String>> = _groupIcons.asStateFlow()

    fun setGroupIcon(groupId: String, iconKey: String?) {
        val next = _groupIcons.value.toMutableMap()
        if (iconKey.isNullOrBlank()) next.remove(groupId) else next[groupId] = iconKey
        prefs.edit { putString(KEY_GROUP_ICONS, encodeGroupIcons(next)) }
        _groupIcons.value = next.toMap()
    }

    private val _backupTreeUri = MutableStateFlow(prefs.getString(KEY_BACKUP_URI, null))
    val backupTreeUri: StateFlow<String?> = _backupTreeUri.asStateFlow()

    private val _fixedBackupDisplay = MutableStateFlow(
        prefs.getString(KEY_FIXED_BACKUP_DISPLAY, null) ?: com.assetboard.data.backup.FixedBackupStorage.DOCUMENTS_DISPLAY,
    )
    val fixedBackupDisplay: StateFlow<String> = _fixedBackupDisplay.asStateFlow()

    private val _lastBackupAt = MutableStateFlow(prefs.getLong(KEY_LAST_BACKUP, 0L).takeIf { it > 0 })
    val lastBackupAt: StateFlow<Long?> = _lastBackupAt.asStateFlow()

    private fun bool(key: String, default: Boolean) = MutableStateFlow(prefs.getBoolean(key, default))

    /** Automatic real-time backup into the fixed folder (or chosen SAF folder); on by default. */
    val autoBackupEnabled = bool(KEY_AUTO_BACKUP, true)

    /** Master switch: when off the app makes no network request at all. */
    val networkEnabled = bool(KEY_NETWORK, true)
    val weatherEnabled = bool(KEY_WEATHER, true)
    val holidayUpdateEnabled = bool(KEY_HOLIDAY_UPDATE, true)
    /** Every reminder via setAlarmClock (status-bar alarm icon), for exact timing in deep doze. */
    val allRemindersAsAlarms = bool(KEY_ALL_ALARMS, false)
    val diaryReminderEnabled = bool(KEY_DIARY_REMINDER, true)
    /** Minutes after midnight. */
    val diaryReminderMinutes = MutableStateFlow(prefs.getInt(KEY_DIARY_REMINDER_AT, 22 * 60))
    val reminderGuideSeen = bool(KEY_GUIDE_SEEN, false)
    /** Look for a new version once a day on start (only while networking is on). */
    val autoUpdateCheck = bool(KEY_AUTO_UPDATE, true)
    /** Amounts read **** on the overview, wherever an amount is shown as such, and on the widget. */
    val hideAmounts = bool(KEY_HIDE_AMOUNTS, false)
    val compactTodos = bool(KEY_COMPACT_TODOS, false)
    val compactDiaryCard = bool(KEY_COMPACT_DIARY_CARD, false)
    /** Remembers whether the health weigh-in sheet prefers jin (斤) over kg (公斤). */
    val weightInJin = bool(KEY_WEIGHT_IN_JIN, false)

    /** AI Agent autonomy mode ("read_only", "smart", "confirm_all"). Defaults to "smart". */
    private val _assistantAutonomyMode = MutableStateFlow(prefs.getString(KEY_AI_AUTONOMY, null) ?: "smart")
    val assistantAutonomyMode: StateFlow<String> = _assistantAutonomyMode.asStateFlow()

    fun setAssistantAutonomyMode(mode: String) {
        prefs.edit { putString(KEY_AI_AUTONOMY, mode) }
        _assistantAutonomyMode.value = mode
    }

    /** Optional read-only web fetch switch for the AI Agent; off by default for privacy. */
    val assistantWebEnabled = bool(KEY_AI_WEB_ENABLED, false)

    /** AI thinking/reasoning display mode ("full", "compact", "off"). Defaults to "full". */
    private val _assistantThinkingDisplay = MutableStateFlow(prefs.getString(KEY_AI_THINKING_DISPLAY, null) ?: "full")
    val assistantThinkingDisplay: StateFlow<String> = _assistantThinkingDisplay.asStateFlow()

    fun setAssistantThinkingDisplay(mode: String) {
        prefs.edit { putString(KEY_AI_THINKING_DISPLAY, mode) }
        _assistantThinkingDisplay.value = mode
    }

    /** The self-hosted server the account page signs in to; a fork sets its own default. */
    private val _syncServerUrl = MutableStateFlow(
        prefs.getString(KEY_SYNC_SERVER, null)?.let(::currentSyncServerUrl) ?: BuildConfig.SYNC_BASE_URL,
    )
    val syncServerUrl: StateFlow<String> = _syncServerUrl.asStateFlow()

    fun setSyncServerUrl(url: String) {
        val value = url.trim()
        prefs.edit { putString(KEY_SYNC_SERVER, value) }
        _syncServerUrl.value = value
    }

    /**
     * Minutes between automatic syncs while signed in: 0 = off, 5 = only in the foreground
     * (WorkManager's floor is 15), 15/30/60 = also in the background. Default 15.
     */
    private val _syncIntervalMinutes = MutableStateFlow(
        prefs.getInt(KEY_SYNC_INTERVAL, 15).takeIf { it in SYNC_INTERVALS } ?: 15,
    )
    val syncIntervalMinutes: StateFlow<Int> = _syncIntervalMinutes.asStateFlow()

    // Device-local bookkeeping, separate for each account's working database.
    private val pendingSyncSlot = "pending_ledger_sync_$profileId"
    private val _pendingLedgerSync = bool(pendingSyncSlot, false)
    val pendingLedgerSync: StateFlow<Boolean> = _pendingLedgerSync.asStateFlow()

    internal fun setPendingLedgerSync(value: Boolean) {
        if (_pendingLedgerSync.value == value) return
        prefs.edit { putBoolean(pendingSyncSlot, value) }
        _pendingLedgerSync.value = value
    }

    fun setSyncInterval(minutes: Int) {
        val value = if (minutes in SYNC_INTERVALS) minutes else 15
        val resuming = _syncIntervalMinutes.value == 0 && value > 0 && networkEnabled.value
        prefs.edit { putInt(KEY_SYNC_INTERVAL, value) }
        _syncIntervalMinutes.value = value
        if (resuming) onAutomaticSyncEnabled?.invoke()
    }

    // ------------------------------------------------------------ AI assistant

    /**
     * The AI editor helpers' endpoint: an OpenAI-compatible chat API (Bailian by default). On disk
     * the key is encrypted with the same Keystore cipher as the session tokens, never in the clear;
     * when signed in, [com.assetboard.data.sync.AccountManager] also syncs it with `/v1/me/ai` so
     * signing into the account on any device restores the bound API key automatically.
     */
    private val _aiApiKey = MutableStateFlow(loadAiApiKey())
    val aiApiKey: StateFlow<String> = _aiApiKey.asStateFlow()

    private val _aiUpdatedAt = MutableStateFlow(prefs.getLong(aiUpdatedSlot, 0L))
    val aiUpdatedAt: StateFlow<Long> = _aiUpdatedAt.asStateFlow()

    fun setAiApiKey(value: String) {
        val trimmed = value.trim()
        if (_aiApiKey.value == trimmed && (trimmed.isEmpty() || prefs.contains(aiKeySlot))) return
        writeAiApiKeyToDisk(trimmed)
        bumpAiUpdatedAt()
        onAiConfigChanged?.invoke()
    }

    private fun writeAiApiKeyToDisk(value: String) {
        _aiApiKey.value = value
        if (value.isEmpty()) {
            prefs.edit { remove(aiKeySlot) }
            return
        }
        // A broken Keystore leaves the disk copy alone, like SessionStore does: deleting it
        // would lose a key an earlier run managed to store.
        encodeAiKey(value) { TokenCipher.encrypt(it) }?.let { stored ->
            prefs.edit(commit = true) { putString(aiKeySlot, stored) }
        }
    }

    private fun loadAiApiKey(): String {
        val stored = prefs.getString(aiKeySlot, null)
        val plain = decodeAiKey(stored) { TokenCipher.decrypt(it) }
        // A value written before the Keystore migration: use it once and move it to the
        // encrypted form. If the Keystore is broken the legacy value stays as it was —
        // never written by this version, and deleting it would lose the key outright.
        if (stored != null && plain.isNotEmpty() && !stored.startsWith(ENC_PREFIX)) {
            encodeAiKey(plain) { TokenCipher.encrypt(it) }?.let { enc ->
                prefs.edit { putString(aiKeySlot, enc) }
            }
        }
        return plain
    }

    private val _aiBaseUrl = MutableStateFlow(prefs.getString(aiBaseSlot, null) ?: DEFAULT_AI_BASE_URL)
    val aiBaseUrl: StateFlow<String> = _aiBaseUrl.asStateFlow()

    fun setAiBaseUrl(value: String) {
        if (_aiBaseUrl.value == value) return
        prefs.edit { putString(aiBaseSlot, value) }
        _aiBaseUrl.value = value
        bumpAiUpdatedAt()
        onAiConfigChanged?.invoke()
    }

    private val _aiModel = MutableStateFlow(loadAiModel())
    val aiModel: StateFlow<String> = _aiModel.asStateFlow()

    private fun loadAiModel(): String {
        val raw = prefs.getString(aiModelSlot, null)
        if (raw == LEGACY_BROKEN_AI_MODEL) {
            prefs.edit { putString(aiModelSlot, DEFAULT_AI_MODEL) }
            return DEFAULT_AI_MODEL
        }
        return raw ?: DEFAULT_AI_MODEL
    }

    /** Saves all three AI fields in one atomic update and triggers one account sync. */
    fun setAiConfig(apiKey: String, baseUrl: String, model: String) {
        val cleanKey = apiKey.trim()
        val cleanUrl = baseUrl.trim()
        val cleanModel = model.trim()
        writeAiApiKeyToDisk(cleanKey)
        prefs.edit(commit = true) {
            putString(aiBaseSlot, cleanUrl)
            putString(aiModelSlot, cleanModel)
        }
        _aiBaseUrl.value = cleanUrl
        _aiModel.value = cleanModel
        bumpAiUpdatedAt()
        onAiConfigChanged?.invoke()
    }

    /** Applies the account's server-bound AI settings without triggering a redundant upload. */
    fun applyRemoteAiConfig(apiKey: String, baseUrl: String, model: String, updatedAt: Long) {
        writeAiApiKeyToDisk(apiKey.trim())
        val resolvedBase = baseUrl.trim().ifEmpty { DEFAULT_AI_BASE_URL }
        val resolvedModel = model.trim().let {
            if (it.isEmpty() || it == LEGACY_BROKEN_AI_MODEL) DEFAULT_AI_MODEL else it
        }
        prefs.edit(commit = true) {
            putString(aiBaseSlot, resolvedBase)
            putString(aiModelSlot, resolvedModel)
            putLong(aiUpdatedSlot, updatedAt)
        }
        _aiBaseUrl.value = resolvedBase
        _aiModel.value = resolvedModel
        _aiUpdatedAt.value = updatedAt
    }

    fun markAiSynced(updatedAt: Long) {
        if (updatedAt <= _aiUpdatedAt.value) return
        prefs.edit { putLong(aiUpdatedSlot, updatedAt) }
        _aiUpdatedAt.value = updatedAt
    }

    private fun bumpAiUpdatedAt() {
        val next = maxOf(AppClock.millis(), _aiUpdatedAt.value + 1)
        prefs.edit { putLong(aiUpdatedSlot, next) }
        _aiUpdatedAt.value = next
    }

    fun setBool(flow: MutableStateFlow<Boolean>, value: Boolean) {
        val resuming = flow === networkEnabled && !flow.value && value && _syncIntervalMinutes.value > 0
        val disablingNetwork = flow === networkEnabled && flow.value && !value
        val key = when (flow) {
            autoBackupEnabled -> KEY_AUTO_BACKUP
            networkEnabled -> KEY_NETWORK
            weatherEnabled -> KEY_WEATHER
            holidayUpdateEnabled -> KEY_HOLIDAY_UPDATE
            allRemindersAsAlarms -> KEY_ALL_ALARMS
            diaryReminderEnabled -> KEY_DIARY_REMINDER
            reminderGuideSeen -> KEY_GUIDE_SEEN
            autoUpdateCheck -> KEY_AUTO_UPDATE
            hideAmounts -> KEY_HIDE_AMOUNTS
            compactTodos -> KEY_COMPACT_TODOS
            compactDiaryCard -> KEY_COMPACT_DIARY_CARD
            weightInJin -> KEY_WEIGHT_IN_JIN
            assistantWebEnabled -> KEY_AI_WEB_ENABLED
            else -> error("unknown setting")
        }
        prefs.edit { putBoolean(key, value) }
        flow.value = value
        if (flow === hideAmounts) onDisplayPreferenceChanged?.invoke()
        if (disablingNetwork) onNetworkDisabled?.invoke()
        if (resuming) onAutomaticSyncEnabled?.invoke()
    }

    fun setDiaryReminderMinutes(minutes: Int) {
        prefs.edit { putInt(KEY_DIARY_REMINDER_AT, minutes) }
        diaryReminderMinutes.value = minutes
    }

    val weatherAllowed: Boolean get() = networkEnabled.value && weatherEnabled.value
    val holidayUpdateAllowed: Boolean get() = networkEnabled.value && holidayUpdateEnabled.value

    // ------------------------------------------------------------ device-local bookkeeping

    /** A restore committed but rebuilding the reminders failed; retried on the next start. */
    fun rescheduleNeeded(): Boolean = prefs.getBoolean(KEY_RESCHEDULE, false)
    fun setRescheduleNeeded(value: Boolean) = prefs.edit { putBoolean(KEY_RESCHEDULE, value) }

    /** Removes all profile-scoped settings slots when an inactive secondary profile is deleted. */
    fun clearProfileSlots(targetProfileId: String) {
        if (targetProfileId.isBlank() || targetProfileId == Profile.LOCAL_ID) return
        prefs.edit(commit = true) {
            remove("${KEY_AI_API_KEY}_$targetProfileId")
            remove("${KEY_AI_BASE_URL}_$targetProfileId")
            remove("${KEY_AI_MODEL}_$targetProfileId")
            remove("${KEY_AI_UPDATED_AT}_$targetProfileId")
            remove("pending_ledger_sync_$targetProfileId")
        }
        if (profileId == targetProfileId) {
            _aiApiKey.value = ""
            _aiBaseUrl.value = DEFAULT_AI_BASE_URL
            _aiModel.value = DEFAULT_AI_MODEL
            _aiUpdatedAt.value = 0L
            _pendingLedgerSync.value = false
        }
    }

    fun string(key: String): String? = prefs.getString(key, null)
    fun putString(key: String, value: String?) = prefs.edit { putString(key, value) }
    fun long(key: String): Long = prefs.getLong(key, 0L)
    /** [now] writes it to disk before returning, for what must survive the process ending right after. */
    fun putLong(key: String, value: Long, now: Boolean = false) = prefs.edit(commit = now) { putLong(key, value) }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit { putString(KEY_THEME, mode.name) }
        _themeMode.value = mode
    }

    fun setUpIsRed(value: Boolean) {
        prefs.edit { putBoolean(KEY_UP_RED, value) }
        _upIsRed.value = value
        onDisplayPreferenceChanged?.invoke()
    }

    fun setBackupTreeUri(uri: String?) {
        prefs.edit { putString(KEY_BACKUP_URI, uri) }
        _backupTreeUri.value = uri
    }

    fun setFixedBackupDisplay(displayPath: String) {
        if (_fixedBackupDisplay.value == displayPath) return
        prefs.edit { putString(KEY_FIXED_BACKUP_DISPLAY, displayPath) }
        _fixedBackupDisplay.value = displayPath
    }

    fun fixedMediaUri(fileName: String): String? = prefs.getString("$KEY_FIXED_MEDIA_PREFIX$fileName", null)

    fun setFixedMediaUri(fileName: String, uri: String?) {
        prefs.edit {
            if (uri == null) remove("$KEY_FIXED_MEDIA_PREFIX$fileName")
            else putString("$KEY_FIXED_MEDIA_PREFIX$fileName", uri)
        }
    }

    /** A backup that worked; it also clears the last failure. */
    fun setLastBackupAt(at: Long) {
        prefs.edit {
            putLong(KEY_LAST_BACKUP, at)
            remove(KEY_BACKUP_ERROR)
            remove(KEY_BACKUP_ERROR_AT)
        }
        _lastBackupAt.value = at
        _backupError.value = null
    }

    private val _backupError = MutableStateFlow(
        prefs.getString(KEY_BACKUP_ERROR, null)?.let { BackupFailure(it, prefs.getLong(KEY_BACKUP_ERROR_AT, 0L)) },
    )
    /** The last backup that failed, until one works again. */
    val backupError: StateFlow<BackupFailure?> = _backupError.asStateFlow()

    fun setBackupError(reason: String, at: Long) {
        prefs.edit {
            putString(KEY_BACKUP_ERROR, reason)
            putLong(KEY_BACKUP_ERROR_AT, at)
        }
        _backupError.value = BackupFailure(reason, at)
    }

    companion object {
        const val GLASS_CLEAR = "clear"
        const val GLASS_DEEP = "deep"
        /** Aliyun Bailian's OpenAI-compatible endpoint, and a DeepSeek model on it. */
        val SYNC_INTERVALS = setOf(0, 5, 15, 30, 60)
        const val DEFAULT_AI_BASE_URL = "https://dashscope.aliyuncs.com/compatible-mode/v1"
        const val DEFAULT_AI_MODEL = "qwen-plus"
        private const val LEGACY_BROKEN_AI_MODEL = "deepseek-v4.1-flash-1017"
        private const val KEY_GLASS = "glass"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_UP_RED = "up_is_red"
        private const val KEY_CURRENCY = "currency_unit"
        private const val KEY_GROUP_ICONS = "group_icons"
        private const val KEY_BACKUP_URI = "backup_tree_uri"
        private const val KEY_AUTO_BACKUP = "auto_backup_enabled"
        private const val KEY_FIXED_BACKUP_DISPLAY = "fixed_backup_display"
        private const val KEY_FIXED_MEDIA_PREFIX = "fixed_media_uri_"
        private const val KEY_LAST_BACKUP = "last_backup_at"
        private const val KEY_NETWORK = "network_enabled"
        private const val KEY_WEATHER = "weather_enabled"
        private const val KEY_HOLIDAY_UPDATE = "holiday_update_enabled"
        private const val KEY_ALL_ALARMS = "all_reminders_as_alarms"
        private const val KEY_DIARY_REMINDER = "diary_reminder_enabled"
        private const val KEY_DIARY_REMINDER_AT = "diary_reminder_minutes"
        private const val KEY_GUIDE_SEEN = "reminder_guide_seen"
        private const val KEY_AUTO_UPDATE = "auto_update_check"
        private const val KEY_RESCHEDULE = "reschedule_needed"
        private const val KEY_HIDE_AMOUNTS = "hide_amounts"
        private const val KEY_COMPACT_TODOS = "compact_todos"
        private const val KEY_COMPACT_DIARY_CARD = "compact_diary_card"
        private const val KEY_WEIGHT_IN_JIN = "weight_in_jin"
        private const val KEY_SYNC_SERVER = "sync_server_url"
        private const val KEY_SYNC_INTERVAL = "sync_interval_minutes"
        private const val KEY_BACKUP_ERROR = "backup_error"
        private const val KEY_BACKUP_ERROR_AT = "backup_error_at"
        private const val KEY_AI_API_KEY = "ai_api_key"
        private const val KEY_AI_BASE_URL = "ai_base_url"
        private const val KEY_AI_MODEL = "ai_model"
        private const val KEY_AI_UPDATED_AT = "ai_updated_at"
        private const val KEY_AI_AUTONOMY = "ai_autonomy_mode"
        private const val KEY_AI_WEB_ENABLED = "ai_web_enabled"
        private const val KEY_AI_THINKING_DISPLAY = "ai_thinking_display"
    }
}

/** Values written since the Keystore migration carry this marker; anything else is legacy plaintext. */
private const val ENC_PREFIX = "enc:"

/**
 * The on-disk shape of the AI key, pure so the migration rules are testable without a Keystore.
 * [encrypt] returns null when the Keystore is unavailable, and then nothing is written at all:
 * the key lives in memory for this process rather than in the clear on disk.
 */
internal fun encodeAiKey(value: String, encrypt: (String) -> String?): String? =
    if (value.isEmpty()) null else encrypt(value)?.let { ENC_PREFIX + it }

internal fun decodeAiKey(stored: String?, decrypt: (String) -> String?): String = when {
    stored.isNullOrEmpty() -> ""
    !stored.startsWith(ENC_PREFIX) -> stored // legacy plaintext from before the migration
    else -> decrypt(stored.removePrefix(ENC_PREFIX)) ?: ""
}

internal fun encodeGroupIcons(map: Map<String, String>): String =
    map.entries.sortedBy { it.key }.joinToString("\n") { (k, v) -> "$k=$v" }

internal fun decodeGroupIcons(raw: String?): Map<String, String> {
    if (raw.isNullOrBlank()) return emptyMap()
    val out = LinkedHashMap<String, String>()
    raw.lineSequence().forEach { line ->
        val sep = line.indexOf('=')
        if (sep > 0 && sep < line.lastIndex) {
            out[line.substring(0, sep)] = line.substring(sep + 1)
        }
    }
    return out
}
