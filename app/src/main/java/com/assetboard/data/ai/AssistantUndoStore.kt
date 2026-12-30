package com.assetboard.data.ai

import android.content.Context
import android.util.AtomicFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class UndoRowChange(
    /** Canonical BackupFile table name (e.g. "todos", "flows", "diaryEntries", "healthProfile"). */
    val table: String,
    /** Canonical RowKey (`table#pk...`), identical to `CanonicalJson.rowKey`. */
    val rowKey: String,
    /** One of "insert", "update", "delete". */
    val op: String,
    /** Exact JSON of the entity before the Agent mutation (null for "insert"). */
    val beforeJson: String? = null,
    /** Exact JSON of the entity after the Agent mutation (null for "delete"). */
    val afterJson: String? = null,
)

@Serializable
data class UndoCheckpoint(
    val id: String,
    val turnId: String,
    val conversationId: String,
    val messageId: String,
    val kind: String,
    val title: String,
    val summary: String,
    val domain: String,
    val createdAt: Long,
    val reverted: Boolean = false,
    val revertedAt: Long? = null,
    val changes: List<UndoRowChange> = emptyList(),
    val goalChanged: Boolean = false,
    val goalBefore: Long? = null,
    val goalAfter: Long? = null,
    val itemCount: Int = 1,
    val replacedAtEpoch: Long = 0L,
)

@Serializable
private data class UndoStoreFile(
    val version: Int = 1,
    val checkpoints: List<UndoCheckpoint> = emptyList(),
)

/**
 * Device-local Time-Machine journal for AI Agent mutations.
 * Stored in `noBackupFilesDir/assistant-undo/<sha256(profileId)>.json` (strictly local, zero Room schema impact,
 * never synced directly so multiple devices never collide on Undo stacks).
 */
class AssistantUndoStore(context: Context, profileId: String) {
    internal val appContext: Context = context.applicationContext
    private val file = undoFile(context, profileId)
    private val atomicFile = AtomicFile(file)
    private val mutex = locks.getOrPut(file.absolutePath) { Mutex() }

    suspend fun load(): List<UndoCheckpoint> = withContext(Dispatchers.IO) {
        mutex.withLock { readInternal() }
    }

    suspend fun append(checkpoint: UndoCheckpoint) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val next = (listOf(checkpoint) + readInternal().filterNot { it.id == checkpoint.id })
                .sortedByDescending { it.createdAt }
                .take(MAX_CHECKPOINTS)
            writeInternal(next)
        }
    }

    suspend fun update(checkpoint: UndoCheckpoint) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = readInternal()
            val next = current.map { if (it.id == checkpoint.id) checkpoint else it }
            writeInternal(next)
        }
    }

    suspend fun updateAll(checkpoints: List<UndoCheckpoint>) = withContext(Dispatchers.IO) {
        if (checkpoints.isEmpty()) return@withContext
        val byId = checkpoints.associateBy { it.id }
        mutex.withLock {
            val current = readInternal()
            val next = current.map { byId[it.id] ?: it }
            writeInternal(next)
        }
    }

    suspend fun get(id: String): UndoCheckpoint? = load().firstOrNull { it.id == id }

    suspend fun byTurn(turnId: String): List<UndoCheckpoint> =
        load().filter { it.turnId == turnId }.sortedByDescending { it.createdAt }

    suspend fun clear() = withContext(Dispatchers.IO) {
        mutex.withLock { writeInternal(emptyList()) }
    }

    private fun readInternal(): List<UndoCheckpoint> {
        val stream = try {
            atomicFile.openRead()
        } catch (_: FileNotFoundException) {
            return emptyList()
        }
        val bytes = stream.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                if (output.size() + n > MAX_FILE_BYTES) return emptyList()
                output.write(buffer, 0, n)
            }
            output.toByteArray()
        }
        val parsed = runCatching {
            json.decodeFromString(UndoStoreFile.serializer(), bytes.toString(Charsets.UTF_8))
        }.getOrNull() ?: return emptyList()
        return parsed.checkpoints.take(MAX_CHECKPOINTS)
    }

    private fun writeInternal(checkpoints: List<UndoCheckpoint>) {
        var kept = checkpoints.take(MAX_CHECKPOINTS)
        var bytes = encode(kept)
        while (bytes.size > MAX_FILE_BYTES && kept.size > 1) {
            kept = kept.dropLast(1)
            bytes = encode(kept)
        }
        if (bytes.size > MAX_FILE_BYTES) throw IOException("AI 操作记录超出体积限制")
        val parent = file.parentFile!!
        if (!parent.isDirectory && !parent.mkdirs()) throw IOException("无法创建 AI 操作记录目录")
        val stream = atomicFile.startWrite()
        try {
            stream.write(bytes)
            atomicFile.finishWrite(stream)
        } catch (e: IOException) {
            atomicFile.failWrite(stream)
            throw e
        }
    }

    private fun encode(checkpoints: List<UndoCheckpoint>): ByteArray =
        json.encodeToString(UndoStoreFile.serializer(), UndoStoreFile(checkpoints = checkpoints))
            .toByteArray(Charsets.UTF_8)

    companion object {
        const val MAX_CHECKPOINTS = 80
        private const val MAX_FILE_BYTES = 4 * 1024 * 1024
        private val locks = ConcurrentHashMap<String, Mutex>()
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        internal fun undoFile(context: Context, profileId: String): File {
            val digest = MessageDigest.getInstance("SHA-256").digest(profileId.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it.toInt() and 0xff) }
            return File(File(context.noBackupFilesDir, "assistant-undo"), "$digest.json")
        }
    }
}
