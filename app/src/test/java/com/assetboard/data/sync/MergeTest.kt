package com.assetboard.data.sync

import com.assetboard.data.backup.BackupFile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * Kotlin's merge against the canonical merge vectors in app/src/test/resources/sync
 * (docs/sync-merge-semantics.md §5.1). Exchanging, merging a result with itself and running the
 * merge twice must all leave the canonical bytes unchanged.
 */
class MergeTest {

    private data class Adj(val rule: String, val count: Int, val text: String)

    @Test
    fun mergeFixturesMatchTheWebReference() {
        val cases = fixture("merge-cases.json")["cases"] as JsonArray
        for (element in cases) {
            val case = element as JsonObject
            val name = case.getValue("name").jsonPrimitive.content
            val a = case.getValue("a").jsonObject
            val b = case.getValue("b").jsonObject
            val expected = case.getValue("resultCanonical").jsonPrimitive.content

            val result = Merge.merge(a, b)
            assertEquals(name, expected, CanonicalJson.canonicalJson(result.data))
            assertEquals(name, case.getValue("resultHash").jsonPrimitive.content, CanonicalJson.contentHash(result.data))
            assertEquals(name, adjustments(case), result.adjustments.map { Adj(it.rule, it.count, it.text) })

            val reversed = Merge.merge(b, a)
            assertEquals("$name (reversed)", expected, CanonicalJson.canonicalJson(reversed.data))
            assertEquals("$name (reversed)", result.adjustments.map { Adj(it.rule, it.count, it.text) },
                reversed.adjustments.map { Adj(it.rule, it.count, it.text) })

            val canonicalResult = Json.parseToJsonElement(expected) as JsonObject
            val twice = Merge.merge(canonicalResult, canonicalResult)
            assertEquals("$name (idempotent)", expected, CanonicalJson.canonicalJson(twice.data))
        }
    }

    /** A real format-20 backup merges cleanly with itself and with format-19. */
    @Test
    fun aRealFormatTwentyBackupMergesWithItselfAndWithNineteen() {
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = false }
        val v19 = Json.parseToJsonElement(
            checkNotNull(javaClass.classLoader?.getResource("backups/format-19.json")).readText(),
        ) as JsonObject
        val v20 = Json.parseToJsonElement(
            checkNotNull(javaClass.classLoader?.getResource("backups/format-20.json")).readText(),
        ) as JsonObject

        val self = Merge.merge(v20, v20)
        assertEquals(CanonicalJson.canonicalJson(v20), CanonicalJson.canonicalJson(self.data))
        val decodedSelf = json.decodeFromJsonElement(BackupFile.serializer(), self.data)
        assertEquals(20, decodedSelf.formatVersion)
        assertEquals(18, decodedSelf.schemaVersion)

        val forward = Merge.merge(v19, v20)
        val reverse = Merge.merge(v20, v19)
        assertEquals(CanonicalJson.canonicalJson(forward.data), CanonicalJson.canonicalJson(reverse.data))
        val decoded = json.decodeFromJsonElement(BackupFile.serializer(), forward.data)
        assertEquals(20, decoded.formatVersion)
        assertEquals(18, decoded.schemaVersion)
    }

    /** A real format-19 backup, with todo/checklist timestamps present, survives a merge and decodes back. */
    @Test
    fun aRealFormatNineteenBackupMergesWithItselfAndWithEighteen() {
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = false }
        val v18 = Json.parseToJsonElement(
            checkNotNull(javaClass.classLoader?.getResource("backups/format-18.json")).readText(),
        ) as JsonObject
        val v19 = Json.parseToJsonElement(
            checkNotNull(javaClass.classLoader?.getResource("backups/format-19.json")).readText(),
        ) as JsonObject

        val self = Merge.merge(v19, v19)
        assertEquals(CanonicalJson.canonicalJson(v19), CanonicalJson.canonicalJson(self.data))
        val decodedSelf = json.decodeFromJsonElement(BackupFile.serializer(), self.data)
        assertEquals(19, decodedSelf.formatVersion)
        assertEquals(17, decodedSelf.schemaVersion)

        val forward = Merge.merge(v18, v19)
        val reverse = Merge.merge(v19, v18)
        assertEquals(CanonicalJson.canonicalJson(forward.data), CanonicalJson.canonicalJson(reverse.data))
        val decoded = json.decodeFromJsonElement(BackupFile.serializer(), forward.data)
        assertEquals(19, decoded.formatVersion)
        assertEquals(17, decoded.schemaVersion)
    }

    /** A real format-18 backup, with every typed field present, survives a merge and decodes back. */
    @Test
    fun aRealBackupMergesWithItselfAndStillDecodes() {
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = false }
        val text = checkNotNull(javaClass.classLoader?.getResource("backups/format-18.json")).readText()
        val file = Json.parseToJsonElement(text) as JsonObject

        val result = Merge.merge(file, file)
        assertEquals(CanonicalJson.canonicalJson(file), CanonicalJson.canonicalJson(result.data))

        val decoded = json.decodeFromJsonElement(BackupFile.serializer(), result.data)
        assertNotNull(decoded)
        assertEquals(18, decoded.formatVersion)
        assertEquals(16, decoded.schemaVersion)
        assertEquals(file["tombstones"], result.data["tombstones"])
    }

    /** A legacy format-17 backup carrying removed weekly tables merges cleanly with a format-18 snapshot. */
    @Test
    fun legacyFormatSeventeenMergesCleanlyWithFormatEighteen() {
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = false }
        val v17 = Json.parseToJsonElement(
            checkNotNull(javaClass.classLoader?.getResource("backups/format-17.json")).readText(),
        ) as JsonObject
        val v18 = Json.parseToJsonElement(
            checkNotNull(javaClass.classLoader?.getResource("backups/format-18.json")).readText(),
        ) as JsonObject

        val forward = Merge.merge(v17, v18)
        val reverse = Merge.merge(v18, v17)
        assertEquals(CanonicalJson.canonicalJson(forward.data), CanonicalJson.canonicalJson(reverse.data))
        assertEquals(false, forward.data.containsKey("weeklyReviews"))
        assertEquals(false, forward.data.containsKey("weeklyDrafts"))

        val decoded = json.decodeFromJsonElement(BackupFile.serializer(), forward.data)
        assertEquals(18, decoded.formatVersion)
        assertEquals(16, decoded.schemaVersion)
    }

    private fun adjustments(case: JsonObject): List<Adj> =
        (case.getValue("adjustments") as JsonArray).map { element ->
            val row = element.jsonObject
            Adj(
                row.getValue("rule").jsonPrimitive.content,
                row.getValue("count").jsonPrimitive.int,
                row.getValue("text").jsonPrimitive.content,
            )
        }

    private fun fixture(name: String): JsonObject {
        val stream = requireNotNull(javaClass.getResourceAsStream("/sync/$name")) {
            "sync/$name not found on test classpath"
        }
        return Json.parseToJsonElement(stream.bufferedReader().use { it.readText() }) as JsonObject
    }
}
