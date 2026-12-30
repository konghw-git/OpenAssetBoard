package com.assetboard.data

import android.app.Application
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Step-0 release gate: the explicit 1 → 2 migration, run against the exported schema 1.json with
 * data shaped like the real ledger. The six ledger tables must come out row for row identical.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MigrationTest {
    private val name = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    private val ledgerTables = listOf("account_groups", "accounts", "snapshots", "valuations", "snapshot_items", "flows")

    private fun SupportSQLiteDatabase.put(table: String, vararg pairs: Pair<String, Any?>) {
        val cv = ContentValues()
        for ((k, v) in pairs) when (v) {
            null -> cv.putNull(k)
            is String -> cv.put(k, v)
            is Long -> cv.put(k, v)
            is Int -> cv.put(k, v)
            is Double -> cv.put(k, v)
            is Boolean -> cv.put(k, if (v) 1 else 0)
            else -> error("unsupported $v")
        }
        insert(table, SQLiteDatabase.CONFLICT_ABORT, cv)
    }

    private fun SupportSQLiteDatabase.dump(table: String): List<List<Any?>> =
        query("SELECT * FROM `$table` ORDER BY rowid").use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        (0 until c.columnCount).map { i ->
                            when (c.getType(i)) {
                                android.database.Cursor.FIELD_TYPE_NULL -> null
                                android.database.Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
                                android.database.Cursor.FIELD_TYPE_FLOAT -> c.getDouble(i)
                                else -> c.getString(i)
                            }
                        } + c.columnNames.toList(),
                    )
                }
            }
        }

    private fun seedV1(db: SupportSQLiteDatabase) {
        db.put("account_groups", "id" to "g1", "name" to "储蓄账户", "is_liability" to false, "color_index" to 1, "sort_order" to 0)
        db.put("account_groups", "id" to "g2", "name" to "负债账户", "is_liability" to true, "color_index" to 3, "sort_order" to 1)
        db.put("account_groups", "id" to "g3", "name" to "投资账户", "is_liability" to false, "color_index" to 4, "sort_order" to 2)
        db.put(
            "accounts", "id" to "a1", "group_id" to "g1", "name" to "农行①", "purpose" to "日常消费", "kind" to "NORMAL",
            "institution" to "中国农业银行", "card_tail" to "1234", "code" to null, "locked_until" to null, "baseline_at" to 1_000L,
            "baseline_cost" to null, "include_in_total" to true, "is_disabled" to false, "note" to null, "sort_order" to 0, "created_at" to 1_000L,
        )
        db.put(
            "accounts", "id" to "a2", "group_id" to "g2", "name" to "校园贷款", "purpose" to null, "kind" to "NORMAL",
            "institution" to null, "card_tail" to null, "code" to null, "locked_until" to 9_000_000L, "baseline_at" to 1_000L,
            "baseline_cost" to null, "include_in_total" to true, "is_disabled" to false, "note" to "四年", "sort_order" to 1, "created_at" to 1_000L,
        )
        db.put(
            "accounts", "id" to "a3", "group_id" to "g3", "name" to "招商产业债券A", "purpose" to "3年后", "kind" to "INVESTMENT",
            "institution" to null, "card_tail" to null, "code" to "217022", "locked_until" to null, "baseline_at" to 2_000L,
            "baseline_cost" to 1_600_000L, "include_in_total" to true, "is_disabled" to true, "note" to null, "sort_order" to 2, "created_at" to 2_000L,
        )
        db.put("snapshots", "id" to "s1", "at" to 5_000L, "note" to "月底")
        db.put("valuations", "id" to "v1", "account_id" to "a1", "at" to 1_000L, "value" to 31L, "shares" to null, "snapshot_id" to null, "note" to "期初", "created_at" to 1_000L)
        db.put("valuations", "id" to "v2", "account_id" to "a2", "at" to 1_000L, "value" to -2_000_000L, "shares" to null, "snapshot_id" to null, "note" to "期初", "created_at" to 1_000L)
        db.put("valuations", "id" to "v3", "account_id" to "a3", "at" to 2_000L, "value" to 1_664_911L, "shares" to null, "snapshot_id" to null, "note" to "期初", "created_at" to 2_000L)
        db.put("valuations", "id" to "v4", "account_id" to "a1", "at" to 5_000L, "value" to 4_200L, "shares" to null, "snapshot_id" to "s1", "note" to null, "created_at" to 5_000L)
        db.put("snapshot_items", "snapshot_id" to "s1", "account_id" to "a1", "valuation_id" to "v4", "included" to true)
        db.put("flows", "id" to "f1", "kind" to "BUY", "from_account_id" to "a1", "to_account_id" to "a3", "amount" to 200_000L, "fee" to 300L, "fee_on" to "TO", "at" to 3_000L, "note" to null, "created_at" to 3_000L)
        db.put("flows", "id" to "f2", "kind" to "EXTERNAL_IN", "from_account_id" to null, "to_account_id" to "a1", "amount" to 10_000L, "fee" to 0L, "fee_on" to "TO", "at" to 4_000L, "note" to "工资", "created_at" to 4_000L)
    }

    @Test fun migrationKeepsEveryLedgerRow() {
        val before = helper.createDatabase(name, 1).use { db ->
            seedV1(db)
            ledgerTables.associateWith { db.dump(it) }
        }
        val after = helper.runMigrationsAndValidate(name, 2, true, Migrations.MIGRATION_1_2).use { db ->
            ledgerTables.associateWith { db.dump(it) }
        }
        for (t in ledgerTables) assertEquals("table $t", before[t], after[t])
        assertEquals(3, after.getValue("account_groups").size)
        assertEquals(4, after.getValue("valuations").size)
    }

    @Test fun migratedDatabaseOpensWithRoomAndAcceptsNewData() = runBlocking {
        helper.createDatabase(name, 1).use(::seedV1)
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.databaseBuilder(context, AppDatabase::class.java, context.getDatabasePath(name).absolutePath)
            .addMigrations(*Migrations.ALL)
            .allowMainThreadQueries()
            .build()
        try {
            val ledger = db.dao()
            assertEquals(3, ledger.accounts().size)
            assertEquals(listOf("f1", "f2"), ledger.flows().map { it.id }.sorted())
            assertTrue(db.todoDao().allTodos().isEmpty())
            db.todoDao().insertList(TodoList("l1", "清单", createdAt = 1))
            db.todoDao().insertTodo(Todo("t1", title = "迁移后的第一条", listId = "l1", createdAt = 1))
            assertEquals("l1", db.todoDao().todo("t1")!!.listId)
        } finally {
            db.close()
        }
    }

    @Test fun migrationTwoToThreeAddsHabitsAndKeepsEverything() {
        val tables = ledgerTables + listOf("todo_lists", "todos", "diary_entries")
        val before = helper.createDatabase(name, 1).use { db ->
            seedV1(db)
            ledgerTables.associateWith { db.dump(it) }
        }
        helper.runMigrationsAndValidate(name, 2, true, Migrations.MIGRATION_1_2).use { db ->
            db.put("todo_lists", "id" to "l1", "name" to "清单", "notes" to "", "deadline" to null, "sort_order" to 0, "archived_at" to null, "created_at" to 1L, "deleted_at" to null, "delete_batch" to null)
            db.put("diary_entries", "id" to "d1", "date" to "2026-10-20", "body" to "正文", "body_rev" to 1L, "weather_code" to null, "temp_min" to null, "temp_max" to null, "city" to null, "lat" to null, "lon" to null, "weather_at" to null, "weather_rev" to 0L, "created_at" to 1L, "updated_at" to 1L, "deleted_at" to null, "delete_batch" to null)
        }
        val mid = helper.runMigrationsAndValidate(name, 2, false).use { db -> tables.associateWith { db.dump(it) } }
        val after = helper.runMigrationsAndValidate(name, 3, true, Migrations.MIGRATION_2_3).use { db ->
            db.put("habit_checks", "date" to "2026-10-20", "habit" to "workout", "checked_at" to 1L)
            assertEquals(1, db.dump("habit_checks").size)
            tables.associateWith { db.dump(it) }
        }
        for (t in tables) assertEquals("table $t", mid[t], after[t])
        for (t in ledgerTables) assertEquals("table $t", before[t], after[t])
    }

    @Test fun migrationThreeToFourAddsHealthAndKeepsEverything() {
        val tables = ledgerTables + listOf("todo_lists", "diary_entries", "habit_checks")
        val before = helper.createDatabase(name, 1).use { db ->
            seedV1(db)
            ledgerTables.associateWith { db.dump(it) }
        }
        helper.runMigrationsAndValidate(name, 2, true, Migrations.MIGRATION_1_2).use { db ->
            db.put("todo_lists", "id" to "l1", "name" to "清单", "notes" to "", "deadline" to null, "sort_order" to 0, "archived_at" to null, "created_at" to 1L, "deleted_at" to null, "delete_batch" to null)
            db.put("diary_entries", "id" to "d1", "date" to "2026-10-20", "body" to "正文", "body_rev" to 1L, "weather_code" to null, "temp_min" to null, "temp_max" to null, "city" to null, "lat" to null, "lon" to null, "weather_at" to null, "weather_rev" to 0L, "created_at" to 1L, "updated_at" to 1L, "deleted_at" to null, "delete_batch" to null)
        }
        val mid = helper.runMigrationsAndValidate(name, 3, true, Migrations.MIGRATION_2_3).use { db ->
            db.put("habit_checks", "date" to "2026-10-20", "habit" to "workout", "checked_at" to 1L)
            tables.associateWith { db.dump(it) }
        }
        val after = helper.runMigrationsAndValidate(name, 4, true, Migrations.MIGRATION_3_4).use { db ->
            db.put("health_profile", "id" to "self", "sex" to "MALE", "birth_date" to "2001-08-02", "height_mm" to 1820, "target_weight_g" to null, "updated_at" to 1L)
            db.put("body_measurements", "id" to "m1", "date" to "2026-10-17", "measured_at" to 1L, "weight_g" to 92_100L, "body_fat_bp" to 2_580, "note" to null, "created_at" to 1L, "updated_at" to 1L)
            // The date is unique: a second row on the same day is refused by the database itself.
            val clash = runCatching {
                db.put("body_measurements", "id" to "m2", "date" to "2026-10-17", "measured_at" to 2L, "weight_g" to 92_000L, "body_fat_bp" to null, "note" to null, "created_at" to 2L, "updated_at" to 2L)
            }
            assertTrue(clash.isFailure)
            assertEquals(1, db.dump("body_measurements").size)
            tables.associateWith { db.dump(it) }
        }
        for (t in tables) assertEquals("table $t", mid[t], after[t])
        for (t in ledgerTables) assertEquals("table $t", before[t], after[t])
    }

    @Test fun migrationFourToFiveAddsNotesAndKeepsEverything() {
        val tables = ledgerTables + listOf("todo_lists", "diary_entries", "habit_checks", "body_measurements")
        val before = helper.createDatabase(name, 1).use { db ->
            seedV1(db)
            ledgerTables.associateWith { db.dump(it) }
        }
        helper.runMigrationsAndValidate(name, 2, true, Migrations.MIGRATION_1_2).use { db ->
            db.put("todo_lists", "id" to "l1", "name" to "清单", "notes" to "", "deadline" to null, "sort_order" to 0, "archived_at" to null, "created_at" to 1L, "deleted_at" to null, "delete_batch" to null)
            db.put("diary_entries", "id" to "d1", "date" to "2026-10-20", "body" to "正文", "body_rev" to 1L, "weather_code" to null, "temp_min" to null, "temp_max" to null, "city" to null, "lat" to null, "lon" to null, "weather_at" to null, "weather_rev" to 0L, "created_at" to 1L, "updated_at" to 1L, "deleted_at" to null, "delete_batch" to null)
        }
        helper.runMigrationsAndValidate(name, 3, true, Migrations.MIGRATION_2_3).use { db ->
            db.put("habit_checks", "date" to "2026-10-20", "habit" to "workout", "checked_at" to 1L)
        }
        val mid = helper.runMigrationsAndValidate(name, 4, true, Migrations.MIGRATION_3_4).use { db ->
            db.put("body_measurements", "id" to "m1", "date" to "2026-10-17", "measured_at" to 1L, "weight_g" to 92_100L, "body_fat_bp" to 2_580, "note" to null, "created_at" to 1L, "updated_at" to 1L)
            tables.associateWith { db.dump(it) }
        }
        val after = helper.runMigrationsAndValidate(name, 5, true, Migrations.MIGRATION_4_5).use { db ->
            db.execSQL("PRAGMA foreign_keys = ON")
            db.put("note_topics", "id" to "t1", "name" to "投资", "sort_order" to 0, "created_at" to 1L)
            db.put("notes", "id" to "n1", "topic_id" to "t1", "body" to "定投纪律", "body_rev" to 1L, "pinned" to false, "created_at" to 1L, "updated_at" to 1L, "reviewed_at" to null, "deleted_at" to null, "delete_batch" to null)
            db.put("note_sources", "note_id" to "n1", "kind" to "DAY", "ref" to "2026-10-20", "created_at" to 1L)
            db.put("note_drafts", "id" to "nd1", "note_id" to "n1", "text" to "草稿", "reason" to "冲突", "created_at" to 1L)
            // One source per (note, kind, day): the second is refused by the primary key.
            assertTrue(runCatching { db.put("note_sources", "note_id" to "n1", "kind" to "DAY", "ref" to "2026-10-20", "created_at" to 2L) }.isFailure)
            // Deleting a topic leaves its notes uncategorised; deleting a note takes its sources and unhooks its drafts.
            db.execSQL("DELETE FROM note_topics WHERE id = 't1'")
            assertEquals(listOf(null), db.dump("notes").map { it[1] })
            db.execSQL("DELETE FROM notes WHERE id = 'n1'")
            assertTrue(db.dump("note_sources").isEmpty())
            assertEquals(listOf(null), db.dump("note_drafts").map { it[1] })
            tables.associateWith { db.dump(it) }
        }
        for (t in tables) assertEquals("table $t", mid[t], after[t])
        for (t in ledgerTables) assertEquals("table $t", before[t], after[t])
    }

    @Test fun migrationFiveToSixOrdersNotesAsTheyShowed() {
        helper.createDatabase(name, 5).use { db ->
            fun note(id: String, updated: Long) = db.put("notes", "id" to id, "topic_id" to null, "body" to id, "body_rev" to 1L, "pinned" to false, "created_at" to 1L, "updated_at" to updated, "reviewed_at" to null, "deleted_at" to null, "delete_batch" to null)
            note("n1", 10L)
            note("n2", 30L)
            note("n3", 20L)
            note("n4", 20L)
        }
        helper.runMigrationsAndValidate(name, 6, true, Migrations.MIGRATION_5_6).use { db ->
            val order = db.query("SELECT id FROM notes ORDER BY position").use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
            // Most recently updated first; a tie goes by id.
            assertEquals(listOf("n2", "n3", "n4", "n1"), order)
        }
    }

    @Test fun migrationSixToSevenAddsAnEmptyHabitTableAndKeepsTheChecks() {
        helper.createDatabase(name, 6).use { db ->
            db.put("habit_checks", "date" to "2026-10-20", "habit" to "workout", "checked_at" to 1L)
        }
        helper.runMigrationsAndValidate(name, 7, true, Migrations.MIGRATION_6_7).use { db ->
            // Empty stands for the five built in; the old checks keep their keys.
            assertTrue(db.dump("habits").isEmpty())
            assertEquals(1, db.dump("habit_checks").size)
            db.put("habits", "key" to "k1", "label" to "读书", "icon" to "book", "color" to 0xFF3D8FD1, "position" to 5, "added_on" to "2026-10-21", "removed_on" to null)
            assertEquals(1, db.dump("habits").size)
        }
    }

    @Test fun migrationSevenToEightAddsAnEmptyFoodTableAndKeepsTheWeighIns() {
        helper.createDatabase(name, 7).use { db ->
            db.put("body_measurements", "id" to "m1", "date" to "2026-10-17", "measured_at" to 1L, "weight_g" to 92_100L, "body_fat_bp" to 2_580, "note" to null, "created_at" to 1L, "updated_at" to 1L)
        }
        helper.runMigrationsAndValidate(name, 8, true, Migrations.MIGRATION_7_8).use { db ->
            assertTrue(db.dump("food_entries").isEmpty())
            assertEquals(1, db.dump("body_measurements").size)
            db.put(
                "food_entries", "id" to "f1", "date" to "2026-10-17", "eaten_at" to 1L, "name" to "燕麦奶", "per" to 100, "amount" to 500,
                "unit" to "ML", "energy_cal" to 40_870L, "in_kj" to true, "protein_mg" to 600L, "fat_mg" to null, "carb_mg" to null,
                "sodium_mg" to null, "created_at" to 1L, "updated_at" to 1L,
            )
            assertEquals(1, db.dump("food_entries").size)
        }
    }

    @Test fun migrationElevenToTwelveGivesFlowsNoCategoryAndKeepsTheLedger() {
        val before = helper.createDatabase(name, 11).use { db ->
            seedV1(db)
            ledgerTables.associateWith { db.dump(it) }
        }
        helper.runMigrationsAndValidate(name, 12, true, Migrations.MIGRATION_11_12).use { db ->
            fun List<Any?>.col(name: String) = this[indexOf(name) - size / 2]
            val flows = db.dump("flows")
            assertEquals(listOf("BUY", "EXTERNAL_IN"), flows.map { it.col("kind") })
            assertTrue(flows.all { it.col("category") == null })
            assertEquals(listOf(200_000L, 10_000L), flows.map { it.col("amount") })
            for (t in ledgerTables - "flows") assertEquals(before.getValue(t), db.dump(t))
        }
    }

    @Test fun migrationTwelveToThirteenAddsAnEmptyCountdownTableAndKeepsTheLedger() {
        val before = helper.createDatabase(name, 12).use { db ->
            seedV1(db)
            ledgerTables.associateWith { db.dump(it) }
        }
        helper.runMigrationsAndValidate(name, 13, true, Migrations.MIGRATION_12_13).use { db ->
            assertTrue(db.dump("countdowns").isEmpty())
            for (t in ledgerTables) assertEquals(before.getValue(t), db.dump(t))
            db.put("countdowns", "id" to "c1", "title" to "生日", "date" to "2001-08-02", "yearly" to true, "pinned" to false, "created_at" to 1L, "updated_at" to 1L)
            assertEquals(1, db.dump("countdowns").size)
        }
    }

    @Test fun migrationTenToElevenRemindsAtTheTimeAndKeepsTheTodo() {
        helper.createDatabase(name, 10).use { db ->
            db.put(
                "todos", "id" to "t1", "kind" to "ORDINARY", "title" to "组会", "notes" to "", "list_id" to null, "section_id" to null,
                "plan_date" to "2026-10-21", "remind_time" to "14:00", "strong_remind" to true, "someday" to false, "deadline" to null,
                "important" to false, "snooze_at" to null, "reminded_period" to null, "repeat_rule" to null, "repeat_ended_at" to null,
                "occurrence_count" to 0, "repeat_source_id" to null, "undo_before" to null, "undo_revision" to null, "state_seq" to 3L,
                "revision" to 2, "sort_order" to 5, "created_at" to 1L, "completed_at" to null, "deleted_at" to null, "delete_batch" to null,
            )
        }
        helper.runMigrationsAndValidate(name, 11, true, Migrations.MIGRATION_10_11).use { db ->
            fun List<Any?>.col(name: String) = this[indexOf(name) - size / 2]
            val t = db.dump("todos").single()
            assertEquals(0L, t.col("remind_before"))
            assertEquals("14:00", t.col("remind_time"))
            assertEquals(1L, t.col("strong_remind"))
            assertEquals(3L, t.col("state_seq"))
        }
    }

    @Test fun migrationNineToTenGivesHabitsAnEmptyRubric() {
        helper.createDatabase(name, 9).use { db ->
            db.put("habits", "key" to "read", "label" to "读书", "icon" to "book", "color" to 0xFF2A9D8F, "position" to 0L, "added_on" to "2026-10-01", "removed_on" to null)
        }
        helper.runMigrationsAndValidate(name, 10, true, Migrations.MIGRATION_9_10).use { db ->
            fun List<Any?>.col(name: String) = this[indexOf(name) - size / 2]
            val h = db.dump("habits").single()
            assertEquals("", h.col("rubric"))
            assertEquals("读书", h.col("label"))
            assertEquals("2026-10-01", h.col("added_on"))
        }
    }

    @Test fun migrationEightToNineAddsMoodAndRestDaysAndKeepsWhatWasThere() {
        helper.createDatabase(name, 8).use { db ->
            db.put(
                "diary_entries", "id" to "d1", "date" to "2026-10-22", "body" to "写了几行", "body_rev" to 3L, "weather_code" to null,
                "temp_min" to null, "temp_max" to null, "city" to null, "lat" to null, "lon" to null, "weather_at" to null, "weather_rev" to 0L,
                "created_at" to 1L, "updated_at" to 2L, "deleted_at" to null, "delete_batch" to null,
            )
            db.put("habit_checks", "date" to "2026-10-22", "habit" to "workout", "checked_at" to 1L)
        }
        helper.runMigrationsAndValidate(name, 9, true, Migrations.MIGRATION_8_9).use { db ->
            // A dumped row is its values followed by the column names.
            fun List<Any?>.col(name: String) = this[indexOf(name) - size / 2]
            val entry = db.dump("diary_entries").single()
            // The old row has no mood, and its text and revision are untouched.
            assertEquals(null, entry.col("mood"))
            assertEquals("写了几行", entry.col("body"))
            assertEquals(3L, entry.col("body_rev"))
            // An old check is a check, not a rest day.
            assertEquals(0L, db.dump("habit_checks").single().col("skipped"))
            db.put("habit_checks", "date" to "2026-10-23", "habit" to "workout", "checked_at" to 2L, "skipped" to true)
            assertEquals(2, db.dump("habit_checks").size)
        }
    }

    @Test fun migrationThirteenToFourteenGivesAccountsNoIconAndKeepsTheLedger() {
        val before = helper.createDatabase(name, 13).use { db ->
            seedV1(db)
            db.dump("accounts")
        }
        helper.runMigrationsAndValidate(name, 14, true, Migrations.MIGRATION_13_14).use { db ->
            fun List<Any?>.col(name: String) = this[indexOf(name) - size / 2]
            val after = db.dump("accounts")
            assertEquals(before.size, after.size)
            // The new column starts empty, and every old field survives untouched.
            for (i in before.indices) {
                assertEquals(null, after[i].col("icon"))
                assertEquals(before[i].col("name"), after[i].col("name"))
                assertEquals(before[i].col("baseline_at"), after[i].col("baseline_at"))
                assertEquals(before[i].col("include_in_total"), after[i].col("include_in_total"))
            }
            db.execSQL("UPDATE accounts SET icon = 'wallet' WHERE id = 'a1'")
            assertEquals("wallet", db.dump("accounts").first { it.col("id") == "a1" }.col("icon"))
        }
    }

    @Test fun migrationFourteenToFifteenStampsEveryRowAndAddsTombstones() {
        helper.createDatabase(name, 14).use { db ->
            db.put("account_groups", "id" to "g1", "name" to "现金", "is_liability" to false, "color_index" to 0, "sort_order" to 0)
            db.put(
                "accounts", "id" to "a1", "group_id" to "g1", "name" to "银行", "purpose" to null, "kind" to "NORMAL",
                "institution" to null, "card_tail" to null, "code" to null, "locked_until" to null, "baseline_at" to 1_000L,
                "baseline_cost" to null, "include_in_total" to true, "is_disabled" to false, "icon" to null, "note" to null,
                "sort_order" to 0, "created_at" to 5_000L,
            )
            db.put("snapshots", "id" to "s1", "at" to 7_000L, "note" to null)
            db.put(
                "valuations", "id" to "v1", "account_id" to "a1", "at" to 7_000L, "value" to 100L, "shares" to null,
                "snapshot_id" to "s1", "note" to null, "created_at" to 6_000L,
            )
            db.put("snapshot_items", "snapshot_id" to "s1", "account_id" to "a1", "valuation_id" to "v1", "included" to true)
            db.put(
                "diary_entries", "id" to "d1", "date" to "2026-10-20", "body" to "x", "body_rev" to 1, "weather_code" to 1,
                "temp_min" to 1.5, "temp_max" to 2.5, "city" to "上海", "lat" to 31.0, "lon" to 121.0, "weather_at" to 8_000L,
                "weather_rev" to 1, "created_at" to 4_000L, "updated_at" to 4_500L, "deleted_at" to null,
                "delete_batch" to null, "mood" to 3,
            )
            db.put(
                "habits", "key" to "supplements", "label" to "吃补剂", "icon" to "medication", "color" to 0xFFD9822BL,
                "position" to 0, "added_on" to "2026-01-02", "removed_on" to null, "rubric" to "",
            )
            db.put("habit_checks", "date" to "2026-10-20", "habit" to "supplements", "checked_at" to 9_000L, "skipped" to false)
            db.put("app_meta", "key" to "net_worth_goal", "value" to "12345")
        }
        helper.runMigrationsAndValidate(name, 15, true, Migrations.MIGRATION_14_15).use { db ->
            fun List<Any?>.col(name: String) = this[indexOf(name) - size / 2]
            fun SupportSQLiteDatabase.one(table: String) = dump(table).single()

            val account = db.one("accounts")
            assertEquals(5_000L, account.col("changed_at"))
            assertTrue((account.col("change_id") as String).startsWith("legacy:"))

            // No time of its own: the row takes its snapshot's instant.
            assertEquals(7_000L, db.one("snapshot_items").col("changed_at"))
            assertEquals(7_000L, db.one("valuations").col("changed_at"))

            val diary = db.one("diary_entries")
            assertEquals(4_500L, diary.col("changed_at"))
            assertEquals(8_000L, diary.col("state_at"))
            assertTrue((diary.col("state_id") as String).startsWith("legacy:"))

            assertEquals(9_000L, db.one("habit_checks").col("changed_at"))
            assertTrue((db.one("habits").col("change_id") as String).startsWith("legacy:"))

            val goalAt = db.query("SELECT `value` FROM app_meta WHERE `key` = 'net_worth_goal_at'").use { c ->
                if (c.moveToNext()) c.getString(0) else null
            }
            assertEquals("0", goalAt)
            db.execSQL("INSERT INTO tombstones (tbl, row_key, deleted_at, change_id) VALUES ('flows', 'flows#x', 1, 'T:x')")
            assertEquals(1, db.dump("tombstones").size)
        }
    }

    @Test fun migrationFifteenToSixteenDropsWeeklyTablesAndCleansRefs() = runBlocking {
        helper.createDatabase(name, 15).use { db ->
            db.put(
                "notes",
                "id" to "n1", "topic_id" to null, "body" to "保留的笔记", "body_rev" to 1L, "pinned" to false,
                "position" to 0, "created_at" to 1_000L, "updated_at" to 1_000L, "reviewed_at" to null,
                "deleted_at" to null, "delete_batch" to null, "changed_at" to 1_000L, "change_id" to "c1",
                "state_at" to 0L, "state_id" to "",
            )
            db.put(
                "note_sources",
                "note_id" to "n1", "kind" to "DAY", "ref" to "2026-10-20",
                "created_at" to 1_000L, "changed_at" to 1_000L, "change_id" to "c1",
            )
            db.put(
                "note_sources",
                "note_id" to "n1", "kind" to "WEEK", "ref" to "2026-10-19",
                "created_at" to 1_000L, "changed_at" to 1_000L, "change_id" to "c1",
            )
            db.put(
                "weekly_reviews",
                "id" to "w1", "week_start" to "2026-10-19", "body" to "旧周复盘", "body_rev" to 1L,
                "created_at" to 1_000L, "updated_at" to 1_000L, "deleted_at" to null, "delete_batch" to null,
                "changed_at" to 1_000L, "change_id" to "c1",
            )
            db.put(
                "weekly_drafts",
                "id" to "wd1", "week_start" to "2026-10-19", "review_id" to "w1", "text" to "旧草稿",
                "reason" to "冲突", "created_at" to 1_000L, "changed_at" to 1_000L, "change_id" to "c1",
            )
            db.put("tombstones", "tbl" to "weeklyReviews", "row_key" to "weeklyReviews#w0", "deleted_at" to 1_000L, "change_id" to "T:w0")
            db.put("tombstones", "tbl" to "weeklyDrafts", "row_key" to "weeklyDrafts#wd0", "deleted_at" to 1_000L, "change_id" to "T:wd0")
            db.put("tombstones", "tbl" to "flows", "row_key" to "flows#f0", "deleted_at" to 1_000L, "change_id" to "T:f0")
        }
        helper.runMigrationsAndValidate(name, 16, true, Migrations.MIGRATION_15_16).use { db ->
            val tables = db.query("SELECT name FROM sqlite_master WHERE type = 'table'").use { c ->
                buildSet { while (c.moveToNext()) add(c.getString(0)) }
            }
            assertTrue("weekly_reviews" !in tables)
            assertTrue("weekly_drafts" !in tables)
            fun List<Any?>.col(name: String) = this[indexOf(name) - size / 2]
            assertEquals(listOf("保留的笔记"), db.dump("notes").map { it.col("body") })
            val sources = db.dump("note_sources")
            assertEquals(1, sources.size)
            assertEquals("DAY", sources.single().col("kind"))
            assertEquals("2026-10-20", sources.single().col("ref"))
            val tombstones = db.dump("tombstones")
            assertEquals(1, tombstones.size)
            assertEquals("flows", tombstones.single().col("tbl"))
            assertEquals("flows#f0", tombstones.single().col("row_key"))
        }
        val context = ApplicationProvider.getApplicationContext<Application>()
        val room = Room.databaseBuilder(context, AppDatabase::class.java, context.getDatabasePath(name).absolutePath)
            .addMigrations(*Migrations.ALL)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals(listOf("保留的笔记"), room.noteDao().all().map { it.body })
            assertEquals(listOf("DAY"), room.noteDao().allSources().map { it.kind })
            assertEquals(listOf("flows#f0"), room.dao().tombstones().map { it.rowKey })
        } finally {
            room.close()
        }
    }

    @Test fun migrationSixteenToSeventeenAddsTodoAndChecklistTimestamps() = runBlocking {
        helper.createDatabase(name, 16).use { db ->
            db.put(
                "todos",
                "id" to "t1", "kind" to "ORDINARY", "title" to "拿快递", "notes" to "", "list_id" to null,
                "section_id" to null, "plan_date" to "2026-10-20", "remind_time" to null, "strong_remind" to false,
                "remind_before" to 0, "someday" to false, "deadline" to null, "important" to false,
                "snooze_at" to null, "reminded_period" to null, "repeat_rule" to null, "repeat_ended_at" to null,
                "occurrence_count" to 0, "repeat_source_id" to null, "undo_before" to null, "undo_revision" to null,
                "state_seq" to 1L, "revision" to 1, "sort_order" to 0, "created_at" to 5_000L, "completed_at" to null,
                "deleted_at" to null, "delete_batch" to null, "changed_at" to 5_000L, "change_id" to "c1",
                "state_at" to 0L, "state_id" to "",
            )
            db.put(
                "checklist_items",
                "id" to "ci1", "todo_id" to "t1", "text" to "拌面酱", "done" to true, "sort_order" to 0,
                "changed_at" to 5_000L, "change_id" to "c1",
            )
        }
        helper.runMigrationsAndValidate(name, 17, true, Migrations.MIGRATION_16_17).use { db ->
            fun List<Any?>.col(name: String) = this[indexOf(name) - size / 2]
            val todo = db.dump("todos").single()
            assertEquals("拿快递", todo.col("title"))
            assertEquals(5_000L, todo.col("created_at"))
            assertEquals(null, todo.col("updated_at"))
            val item = db.dump("checklist_items").single()
            assertEquals("拌面酱", item.col("text"))
            assertEquals(1L, item.col("done"))
            assertEquals(null, item.col("created_at"))
            assertEquals(null, item.col("updated_at"))
            assertEquals(null, item.col("completed_at"))
        }
        val context = ApplicationProvider.getApplicationContext<Application>()
        val room = Room.databaseBuilder(context, AppDatabase::class.java, context.getDatabasePath(name).absolutePath)
            .addMigrations(*Migrations.ALL)
            .allowMainThreadQueries()
            .build()
        try {
            val todo = room.todoDao().todo("t1")!!
            assertEquals("拿快递", todo.title)
            assertEquals(null, todo.updatedAt)
            val item = room.todoDao().checklistItem("ci1")!!
            assertEquals("拌面酱", item.text)
            assertEquals(null, item.createdAt)
            assertEquals(null, item.updatedAt)
            assertEquals(null, item.completedAt)
        } finally {
            room.close()
        }
    }

    @Test fun migrationSeventeenToEighteenAddsFoodFlagLunarCountdownAndBillCategories() = runBlocking {
        helper.createDatabase(name, 17).use { db ->
            db.put(
                "food_entries",
                "id" to "fe-unrec", "date" to "2026-10-20", "eaten_at" to 1_000L, "name" to "牛肉面",
                "per" to null, "amount" to null, "unit" to null, "energy_cal" to 0L, "in_kj" to false,
                "protein_mg" to null, "fat_mg" to null, "carb_mg" to null, "sodium_mg" to null,
                "created_at" to 1_000L, "updated_at" to 1_000L, "changed_at" to 1_000L, "change_id" to "c1",
            )
            db.put(
                "food_entries",
                "id" to "fe-rec", "date" to "2026-10-20", "eaten_at" to 2_000L, "name" to "燕麦奶",
                "per" to 100, "amount" to 250, "unit" to "ML", "energy_cal" to 40_870L, "in_kj" to true,
                "protein_mg" to 600L, "fat_mg" to 1_600L, "carb_mg" to 6_000L, "sodium_mg" to 40L,
                "created_at" to 2_000L, "updated_at" to 2_000L, "changed_at" to 2_000L, "change_id" to "c2",
            )
            db.put(
                "countdowns",
                "id" to "cd1", "title" to "妈妈生日", "date" to "1972-05-12", "yearly" to true, "pinned" to true,
                "created_at" to 3_000L, "updated_at" to 3_000L, "changed_at" to 3_000L, "change_id" to "c3",
                "state_at" to 3_000L, "state_id" to "s3",
            )
        }
        helper.runMigrationsAndValidate(name, 18, true, Migrations.MIGRATION_17_18).use { db ->
            fun List<Any?>.col(name: String) = this[indexOf(name) - size / 2]
            val foods = db.dump("food_entries").associateBy { it.col("id") as String }
            assertEquals(1L, foods.getValue("fe-unrec").col("energy_unrecorded"))
            assertEquals(0L, foods.getValue("fe-rec").col("energy_unrecorded"))
            val cd = db.dump("countdowns").single()
            assertEquals(0L, cd.col("lunar"))
            assertEquals(null, cd.col("remind_days_before"))
            assertEquals(null, cd.col("reminded_target"))
        }
        val context = ApplicationProvider.getApplicationContext<Application>()
        val room = Room.databaseBuilder(context, AppDatabase::class.java, context.getDatabasePath(name).absolutePath)
            .addMigrations(*Migrations.ALL)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals(true, room.foodDao().entry("fe-unrec")!!.energyUnrecorded)
            assertEquals(false, room.foodDao().entry("fe-rec")!!.energyUnrecorded)
            val cd = room.countdownDao().get("cd1")!!
            assertEquals(false, cd.lunar)
            assertEquals(null, cd.remindDaysBefore)
            room.dao().putBillCategories(listOf(BillCategoryRow("pet", "宠物", income = false, sortOrder = 10)))
            assertEquals(listOf("宠物"), room.dao().billCategories().map { it.label })
        } finally {
            room.close()
        }
    }

    @Test fun databaseAtThreeOpensWithRoomAfterTheHealthMigration() = runBlocking {
        helper.createDatabase(name, 1).use(::seedV1)
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.databaseBuilder(context, AppDatabase::class.java, context.getDatabasePath(name).absolutePath)
            .addMigrations(*Migrations.ALL)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals(3, db.dao().accounts().size)
            assertTrue(db.healthDao().all().isEmpty())
            db.healthDao().insert(BodyMeasurement("m1", "2026-10-17", 1, 92_100, 2_580, null, 1, 1))
            assertEquals(92_100L, db.healthDao().onDate("2026-10-17")!!.weightG)
        } finally {
            db.close()
        }
    }
}
