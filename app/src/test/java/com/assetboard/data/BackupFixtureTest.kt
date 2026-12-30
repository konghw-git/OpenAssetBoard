package com.assetboard.data

import android.app.Application
import com.assetboard.data.backup.BackupFile
import com.assetboard.data.backup.BackupManager
import android.net.Uri
import com.assetboard.domain.Habit
import kotlinx.coroutines.plus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Backups as the app really wrote them, one file per backup format, frozen in
 * `src/test/resources/backups/` and never edited afterwards. Every later version must still
 * restore each of them. A test that builds an "old" file by editing today's export would change
 * along with the code and hide exactly the break it is meant to catch.
 *
 * A new format gets its file once: run [writeTheCurrentFormat] with `WRITE_BACKUP_FIXTURE=1`, add
 * the file, and a test for it here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BackupFixtureTest {
    private lateinit var f: Fixture

    @Before fun setUp() {
        f = Fixture()
        f.settings.setBackupTreeUri(null)
        File(f.context.filesDir, "prerestore").deleteRecursively()
    }

    @After fun tearDown() = f.close()

    private fun fixture(name: String): Uri {
        val text = javaClass.getResourceAsStream("/backups/$name")!!.use { it.readBytes().decodeToString() }
        return Uri.fromFile(File(f.context.cacheDir, name).apply { writeText(text) })
    }

    private val legacyJson = Json { encodeDefaults = true; ignoreUnknownKeys = true }
    private val strictJson = Json { encodeDefaults = true; ignoreUnknownKeys = false }

    @Test fun formatTwentyFixtureRestores() = f.run {
        val uri = fixture("format-20.json")
        assertEquals(20, f.backup.inspect(uri).formatVersion)
        f.backup.restore(uri)
        assertTrue(f.db.dao().accounts().isNotEmpty())
        val todos = f.db.todoDao().allTodos().associateBy { it.title }
        assertTrue(todos.getValue("写引言").updatedAt != null)
        val checklist = f.db.todoDao().allChecklist().sortedBy { it.sortOrder }
        assertTrue(checklist.all { it.createdAt != null && it.updatedAt != null })
        assertTrue(checklist.first { it.text == "查文献" }.completedAt != null)
    }

    @Test fun formatNineteenFixtureRestores() = f.run {
        val uri = fixture("format-19.json")
        assertEquals(19, f.backup.inspect(uri).formatVersion)
        f.backup.restore(uri)
        assertTrue(f.db.dao().accounts().isNotEmpty())
        val todos = f.db.todoDao().allTodos().associateBy { it.title }
        assertTrue(todos.getValue("写引言").updatedAt != null)
        val checklist = f.db.todoDao().allChecklist().sortedBy { it.sortOrder }
        assertTrue(checklist.all { it.createdAt != null && it.updatedAt != null })
        assertTrue(checklist.first { it.text == "查文献" }.completedAt != null)
    }

    @Test fun formatEighteenFixtureRestores() = f.run {
        val uri = fixture("format-18.json")
        assertEquals(18, f.backup.inspect(uri).formatVersion)
        f.backup.restore(uri)
        assertTrue(f.db.dao().accounts().isNotEmpty())
        assertTrue(f.db.healthDao().profile() != null)
    }

    @Test fun formatSeventeenFixtureRestores() = f.run {
        val uri = fixture("format-17.json")
        assertEquals(17, f.backup.inspect(uri).formatVersion)
        f.backup.restore(uri)
        assertTrue(f.db.dao().accounts().isNotEmpty())
        assertTrue(f.db.healthDao().profile() != null)
    }

    @Test fun legacyBackupWithWeeklyReviewsNoteSourcesAndTombstonesRestoresCleanly() = f.run {
        val raw = javaClass.getResourceAsStream("/backups/format-17.json")!!.use { it.readBytes().decodeToString() }
        val base = Json.parseToJsonElement(raw) as JsonObject
        val noteId = ((base["notes"] as JsonArray).first() as JsonObject)["id"]!!
        val existingSources = (base["noteSources"] as JsonArray).toList()
        val weekSource = buildJsonObject {
            put("noteId", noteId)
            put("kind", "WEEK")
            put("ref", "2026-10-19")
            put("createdAt", 1792468800000L)
            put("changedAt", 1792468800031L)
            put("changeId", "week-src-1")
        }
        val weeklyDraft = buildJsonObject {
            put("id", "wd-legacy-1")
            put("weekStart", "2026-10-19")
            put("reviewId", "768a47be-9710-4152-a4ef-21e76677ef29")
            put("text", "旧周复盘草稿")
            put("reason", "冲突")
            put("createdAt", 1792468800000L)
            put("changedAt", 1792468800032L)
            put("changeId", "wd-1")
        }
        val tombstones = JsonArray(
            listOf(
                buildJsonObject {
                    put("table", "weeklyReviews")
                    put("rowKey", "weeklyReviews#legacy-w1")
                    put("deletedAt", 1792468800033L)
                    put("changeId", "T:legacy-w1")
                },
                buildJsonObject {
                    put("table", "weeklyDrafts")
                    put("rowKey", "weeklyDrafts#legacy-wd1")
                    put("deletedAt", 1792468800034L)
                    put("changeId", "T:legacy-wd1")
                },
                buildJsonObject {
                    put("table", "flows")
                    put("rowKey", "flows#kept-tomb")
                    put("deletedAt", 1792468800035L)
                    put("changeId", "T:kept-tomb")
                },
            ),
        )
        val mutated = JsonObject(
            LinkedHashMap(base).apply {
                put("weeklyDrafts", JsonArray(listOf(weeklyDraft)))
                put("noteSources", JsonArray(existingSources + weekSource))
                put("tombstones", tombstones)
            },
        )
        val uri = Uri.fromFile(File(f.context.cacheDir, "legacy-weekly-17.json").apply { writeText(mutated.toString()) })
        assertEquals(17, f.backup.inspect(uri).formatVersion)
        f.backup.restore(uri)

        assertEquals(listOf("读书笔记\n第一章讲了复利"), f.db.noteDao().all().map { it.body })
        val sources = f.db.noteDao().allSources()
        assertEquals(1, sources.size)
        assertEquals(SourceRef.DAY, sources.single().kind)
        assertEquals("2026-10-20", sources.single().ref)
        val remainingTombstones = f.db.dao().tombstones()
        assertTrue(remainingTombstones.none { it.table == "weeklyReviews" || it.table == "weeklyDrafts" })
        assertEquals(listOf("flows#kept-tomb"), remainingTombstones.map { it.rowKey })
    }

    @Test fun legacyFormatSeventeenSnapshotMergesCleanlyWithFormatEighteenViaBackupManager() = f.run {
        val localNoteId = f.notes.create("本地 v18 笔记", SourceRef.day(date("2026-10-21")))
        val legacy17 = javaClass.getResourceAsStream("/backups/format-17.json")!!.use { it.readBytes().decodeToString() }
        val merged = f.backup.mergeFromJson(legacy17)
        val exported = strictJson.decodeFromString<BackupFile>(merged.snapshot.json)
        assertEquals(BackupManager.FORMAT_VERSION, exported.formatVersion)
        assertEquals(AppDatabase.SCHEMA_VERSION, exported.schemaVersion)
        assertTrue(exported.notes.any { it.id == localNoteId && it.body == "本地 v18 笔记" })
        assertTrue(exported.notes.any { it.body == "读书笔记\n第一章讲了复利" })
        assertTrue(exported.noteSources.none { it.kind == "WEEK" })
        assertTrue(exported.tombstones.none { it.table == "weeklyReviews" || it.table == "weeklyDrafts" })
    }

    @Test fun formatEighteenRejectsUnknownWeeklyReviewFields() = f.run {
        val currentObj = Json.parseToJsonElement(f.backup.exportJson()) as JsonObject
        val polluted = JsonObject(
            LinkedHashMap(currentObj).apply {
                put("formatVersion", JsonPrimitive(18))
                put("weeklyReviews", JsonArray(emptyList()))
            },
        )
        val uri = Uri.fromFile(File(f.context.cacheDir, "invalid-format-18-weekly.json").apply { writeText(polluted.toString()) })
        expectRule { f.backup.inspect(uri) }
        expectRule { f.backup.restore(uri) }
    }

    /**
     * A restore is a replace: the file's rows keep their content but take one fresh stamp, so the
     * intent beats whatever the cloud holds, while rows are still the same set.
     */
    @Test fun formatSixteenRestoresContentWithOneFreshReplaceStamp() = f.run {
        val uri = fixture("format-16.json")
        assertEquals(16, f.backup.inspect(uri).formatVersion)
        val text = javaClass.getResourceAsStream("/backups/format-16.json")!!.use { it.readBytes().decodeToString() }
        val source = legacyJson.decodeFromString<BackupFile>(text)
        f.backup.restore(uri)
        val restored = strictJson.decodeFromString<BackupFile>(f.backup.exportJson())
        assertEquals(source.accounts.map { it.id }.toSet(), restored.accounts.map { it.id }.toSet())
        assertEquals(source.notes.map { it.id }.toSet(), restored.notes.map { it.id }.toSet())
        val stamp = restored.accounts.first().let { it.changedAt to it.changeId }
        assertTrue("one operation, one stamp", restored.accounts.all { (it.changedAt to it.changeId) == stamp })
        assertTrue("state stamps move with the replace too", restored.notes.all { (it.stateAt to it.stateId) == stamp })
        assertTrue(stamp.first >= source.accounts.maxOf { it.changedAt })
        assertEquals(source.tombstones.map { it.table to it.rowKey }.toSet(), restored.tombstones.map { it.table to it.rowKey }.toSet())
        assertTrue("the replace re-stamps tombstones so they still win", restored.tombstones.all { it.deletedAt == stamp.first })
        assertEquals(stamp.first, restored.netWorthGoalAt)
    }

    @Test fun formatFifteenRestoresAccountIcons() = f.run {
        val uri = fixture("format-15.json")
        assertEquals(15, f.backup.inspect(uri).formatVersion)
        f.backup.restore(uri)
        val accounts = f.ledger.loadOnce().accounts.associateBy { it.name }
        assertEquals("invest", accounts.getValue("基金").icon)
        // An account the file gives no icon still follows its name.
        assertEquals(null, accounts.getValue("银行").icon)
        assertEquals(5_000_00L, f.ledger.loadOnce().currentBalance(accounts.getValue("基金").id))
    }

    /** A file from before account icons reads with every account following its name. */
    @Test fun formatFourteenHasNoAccountIcons() = f.run {
        f.backup.restore(fixture("format-14.json"))
        assertTrue(f.ledger.loadOnce().accounts.all { it.icon == null })
    }

    @Test fun formatFourteenRestoresCountdowns() = f.run {
        val uri = fixture("format-14.json")
        assertEquals(14, f.backup.inspect(uri).formatVersion)
        f.backup.restore(uri)
        val byTitle = f.db.countdownDao().all().associateBy { it.title }
        assertEquals("2001-08-02", byTitle.getValue("生日").date)
        assertTrue(byTitle.getValue("生日").yearly && byTitle.getValue("生日").pinned)
        assertEquals("2026-12-26", byTitle.getValue("考研").date)
        // The rest of the file still lands.
        assertEquals(35_50L, f.ledger.loadOnce().flows.single { it.category == "food" }.amount)
    }

    /** A file from before countdowns reads with none. */
    @Test fun formatThirteenHasNoCountdowns() = f.run {
        f.db.countdownDao().insert(Countdown("x", "恢复前的", "2026-11-01", createdAt = 1, updatedAt = 1))
        f.backup.restore(fixture("format-13.json"))
        assertTrue(f.db.countdownDao().all().isEmpty())
    }

    @Test fun formatThirteenRestoresBills() = f.run {
        val uri = fixture("format-13.json")
        assertEquals(13, f.backup.inspect(uri).formatVersion)
        f.backup.restore(uri)
        val l = f.ledger.loadOnce()
        val bills = l.flows.filter { it.kind.isBill }.associateBy { it.category }
        assertEquals(35_50L, bills.getValue("food").amount)
        assertEquals("午饭", bills.getValue("food").note)
        assertEquals(FlowKind.INCOME, bills.getValue("salary").kind)
        val bank = l.accounts.single { it.name == "银行" }.id
        assertEquals(100_00L - 35_50L + 8_000_00L, l.currentBalance(bank))
    }

    /** A file from before 记账 reads with every flow uncategorised. */
    @Test fun formatTwelveHasNoBills() = f.run {
        f.backup.restore(fixture("format-12.json"))
        assertTrue(f.ledger.loadOnce().flows.all { it.category == null && !it.kind.isBill })
    }

    @Test fun formatTwelveRestoresRemindersAhead() = f.run {
        val uri = fixture("format-12.json")
        assertEquals(12, f.backup.inspect(uri).formatVersion)
        f.backup.restore(uri)
        val todos = f.db.todoDao().allTodos().associateBy { it.title }
        assertEquals(15, todos.getValue("写引言").remindBefore)
        assertEquals("09:30", todos.getValue("写引言").remindTime)
        assertEquals(0, todos.getValue("跑步").remindBefore)
    }

    /** A file from before reminders could go off ahead reads with every reminder at its time. */
    @Test fun formatElevenRemindsAtTheTime() = f.run {
        f.backup.restore(fixture("format-11.json"))
        assertTrue(f.db.todoDao().allTodos().all { it.remindBefore == 0 })
    }

    @Test fun formatElevenRestoresTheRubrics() = f.run {
        val uri = fixture("format-11.json")
        assertEquals(11, f.backup.inspect(uri).formatVersion)
        f.backup.restore(uri)
        val habits = f.db.habitDao().habits().associateBy { it.key }
        assertEquals(listOf("不少于 30 分钟", "出汗"), habits.getValue(Habit.WORKOUT.key).conditions)
        assertEquals("", habits.getValue(Habit.WATER.key).rubric)
        assertEquals(setOf("写引言", "跑步", "进回收站"), f.db.todoDao().allTodos().map { it.title }.toSet())
        assertEquals(2, f.db.foodDao().all().size)
    }

    @Test fun formatTenRestores() = f.run {
        val uri = fixture("format-10.json")
        val preview = f.backup.inspect(uri)
        assertEquals(10, preview.formatVersion)
        f.backup.restore(uri)

        assertEquals(listOf("银行", "基金"), f.db.dao().accounts().map { it.name })
        assertEquals(setOf("写引言", "跑步", "进回收站"), f.db.todoDao().allTodos().map { it.title }.toSet())
        val checklist = f.db.todoDao().allChecklist().sortedBy { it.sortOrder }
        assertEquals(listOf("查文献", "列提纲"), checklist.map { it.text })
        val diary = f.db.diaryDao().all().associateBy { it.date }
        assertEquals("今天写了日记", diary.getValue("2026-10-20").body)
        // The mood, and a day that holds nothing but one.
        assertEquals(4, diary.getValue("2026-10-20").mood)
        assertEquals("", diary.getValue("2026-10-19").body)
        assertEquals(2, diary.getValue("2026-10-19").mood)
        val checks = f.db.habitDao().all().associateBy { it.habit }
        assertEquals(false, checks.getValue(Habit.WORKOUT.key).skipped)
        assertEquals(true, checks.getValue(Habit.WATER.key).skipped)
        assertEquals(2, f.db.foodDao().all().size)
        assertEquals(2, f.db.healthDao().all().size)
        assertEquals(listOf("读书笔记\n第一章讲了复利"), f.db.noteDao().all().map { it.body })
        assertEquals(1_000_000_00L, GoalRepository.parse(f.db.metaDao().get(GoalRepository.KEY)))
    }

    /** Writes the current format's file; skipped unless asked for. */
    @Test fun writeTheCurrentFormat() = f.run {
        assumeTrue(System.getenv("WRITE_BACKUP_FIXTURE") == "1")
        val g = f.ledger.createGroup("储蓄", false, 0)
        val bank = f.ledger.createAccount(AccountDraft(g, "银行"), 0, 100_00, null)
        f.ledger.saveFlow(MoneyFlow(newId(), FlowKind.EXPENSE, bank, null, 35_50, at = f.now - 3_600_000, note = "午饭", createdAt = f.now, category = "food"))
        f.ledger.saveFlow(MoneyFlow(newId(), FlowKind.INCOME, null, bank, 8_000_00, at = f.now - 7_200_000, createdAt = f.now, category = "salary"))
        val fund = f.ledger.createGroup("投资", false, 1)
        f.ledger.createAccount(AccountDraft(fund, "基金", icon = "invest"), 0, 5_000_00, null)
        val list = f.todos.createList("论文")
        val paper = f.todos.create(TodoDraft("写引言", listId = list, planDate = date("2026-10-21"), remindTime = java.time.LocalTime.of(9, 30)))
        f.todos.editInline(paper, "写引言", listOf(InlineItem(null, "查文献"), InlineItem(null, "列提纲")))
        f.todos.toggleChecklist(f.db.todoDao().checklistOf(paper).first { it.text == "查文献" }.id)
        f.todos.setRemindBefore(paper, 15)
        val rep = f.todos.create(TodoDraft("跑步", planDate = date("2026-10-20")))
        f.todos.setRepeat(rep, com.assetboard.domain.todo.RepeatRule(com.assetboard.domain.todo.RepeatType.DAILY))
        f.todos.complete(rep, f.todos.todo(rep)!!.stateSeq)
        f.todos.delete(f.todos.create(TodoDraft("进回收站")))
        f.habits.toggle(Habit.WORKOUT)
        f.habits.toggleSkip(Habit.WATER)
        f.habits.update(Habit.WORKOUT.key, Habit.WORKOUT.label, Habit.WORKOUT.icon, Habit.WORKOUT.color, "不少于 30 分钟\n出汗")
        f.health.saveProfile(Sex.MALE, date("2001-08-02"), 1820, null)
        f.health.save(MeasurementDraft(null, date("2026-10-17"), 92_100, 2_580, "体脂秤"))
        f.health.save(MeasurementDraft(null, date("2026-10-20"), 91_800, null, null))
        f.food.save(FoodDraft(null, date("2026-10-20"), "燕麦奶", 100, 500, FoodUnit.ML, 40_870, true, 600, 1_600, 6_000, 40))
        f.food.save(FoodDraft(null, date("2026-10-19"), null, null, null, null, 650_000, false, null, null, null, null))
        val s = DiarySession(f.diary, date("2026-10-20"), f.scope + f.gate.bound(), clock = { f.now })
        s.open(null)
        s.onInput("今天写了日记")
        s.saveNow()
        s.close()
        f.diary.setMood(date("2026-10-20"), 4)
        f.diary.setMood(date("2026-10-19"), 2)
        f.notes.create("读书笔记\n第一章讲了复利", SourceRef.day(date("2026-10-20")))
        GoalRepository(f.db, f.gate).set(1_000_000_00L)
        val countdowns = CountdownRepository(f.db, f.gate, clock = { f.now })
        countdowns.save(null, "生日", date("2001-08-02"), yearly = true, pinned = true)
        countdowns.save(null, "考研", date("2026-12-26"), yearly = false, pinned = false)
        val out = File("src/test/resources/backups/format-${BackupManager.FORMAT_VERSION}.json")
        out.parentFile!!.mkdirs()
        out.writeText(f.backup.exportJson())
    }
}
