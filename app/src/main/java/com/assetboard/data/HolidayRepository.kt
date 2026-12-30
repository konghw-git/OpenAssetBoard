package com.assetboard.data

import com.assetboard.data.net.Http
import com.assetboard.domain.AppClock
import android.content.Context
import androidx.room.withTransaction
import com.assetboard.domain.calendar.HolidayTable
import com.assetboard.domain.ensure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate

/** One file of NateScarlet/holiday-cn. An empty [days] list means the year is not published yet. */
@Serializable
private data class HolidayCnFile(val year: Int, val days: List<HolidayCnDay> = emptyList())

@Serializable
private data class HolidayCnDay(val name: String, val date: String, val isOffDay: Boolean)

/**
 * Statutory holidays and make-up workdays: built into the APK for the current and next year,
 * updated weekly from November. A device-local cache, never backed up; it holds no user data, so
 * it is written outside the write gate.
 */
class HolidayRepository(
    private val context: Context,
    private val db: AppDatabase,
    private val settings: SettingsStore? = null,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val _table = MutableStateFlow(HolidayTable.EMPTY)
    val table: StateFlow<HolidayTable> = _table.asStateFlow()

    suspend fun init() = withContext(Dispatchers.IO) {
        val known = db.metaDao().holidayYears().map { it.year }.toSet()
        for (name in context.assets.list("holidays").orEmpty()) {
            val year = name.removeSuffix(".json").toIntOrNull() ?: continue
            if (year in known) continue
            val text = context.assets.open("holidays/$name").use { it.readBytes().decodeToString() }
            store(text, source = "builtin")
        }
        reload()
    }

    private suspend fun reload() {
        val years = db.metaDao().holidayYears().map { it.year }.toSet()
        val days = db.metaDao().holidaysBetween("0000", "9999")
            .associate { LocalDate.parse(it.date) to HolidayTable.DayMark(it.name, it.isOffDay) }
        _table.value = HolidayTable(years, days)
    }

    /** Returns false when the file holds no days (not published yet); nothing is written then. */
    private suspend fun store(text: String, source: String): Boolean {
        val file = json.decodeFromString(HolidayCnFile.serializer(), text)
        if (file.days.isEmpty()) return false
        // A single bad date would fail every later read, leaving the whole table empty.
        ensure(file.days.all { runCatching { LocalDate.parse(it.date) }.isSuccess }) { "节假日数据里有无效日期" }
        db.withTransaction {
            db.metaDao().clearHolidayYear(file.year.toString())
            for (day in file.days) db.metaDao().deleteHolidayDate(day.date)
            db.metaDao().putHolidays(file.days.map { Holiday(it.date, it.name, it.isOffDay) })
            db.metaDao().putHolidayYear(HolidayYear(file.year, source, AppClock.millis()))
        }
        return true
    }

    /**
     * From November on, looks for next year's schedule (and refreshes the current one).
     * Returns true ONLY when every target year is now loaded in [table] (so a partial failure where
     * the current year succeeded but next year failed is retried tomorrow instead of locked out for 6 days).
     */
    suspend fun updateOnline(today: LocalDate = AppClock.today()): Boolean = withContext(Dispatchers.IO) {
        if (settings != null && !settings.holidayUpdateAllowed) return@withContext false
        val years = buildList {
            if (today.monthValue >= 11) add(today.year + 1)
            add(today.year)
        }
        var changed = false
        var allLanded = true
        for (y in years) {
            if (settings != null && !settings.holidayUpdateAllowed) return@withContext false
            val text = downloadYear(y)
            val stored = text != null && runCatching { store(text, source = "online") }.getOrDefault(false)
            if (stored) {
                changed = true
            } else if (!_table.value.hasYear(y)) {
                allLanded = false
            }
        }
        if (changed) reload()
        changed && allLanded
    }

    private fun downloadYear(year: Int): String? {
        val urls = listOf(
            "https://fastly.jsdelivr.net/gh/NateScarlet/holiday-cn@master/$year.json",
            "https://cdn.jsdelivr.net/gh/NateScarlet/holiday-cn@master/$year.json",
            "https://raw.githubusercontent.com/NateScarlet/holiday-cn/master/$year.json",
        )
        for (url in urls) {
            if (settings != null && !settings.holidayUpdateAllowed) return null
            val body = runCatching { download(url) }.getOrNull()
            if (body != null) return body
        }
        return null
    }

    private fun download(url: String): String {
        val r = Http.call(url)
        check(r.status == 200) { "HTTP ${r.status}" }
        return r.body
    }
}
