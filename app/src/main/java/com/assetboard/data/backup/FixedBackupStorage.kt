package com.assetboard.data.backup

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import com.assetboard.BuildConfig
import com.assetboard.data.SettingsStore
import com.assetboard.domain.LedgerException
import java.io.File

/**
 * Out-of-the-box fixed backup directory (`内部存储/Documents/日盈`, falling back to `Download/日盈`
 * on OEM ROMs that restrict `MediaStore.Files` under `Documents`).
 *
 * Files written through [MediaStore] survive app uninstallation without requiring any permission or
 * folder setup. After a reinstall, [OpenFixedDocumentTree] and [OpenFixedDocument] pre-point the
 * system picker straight at `Documents/日盈` via [DocumentsContract.EXTRA_INITIAL_URI] so the user
 * can reconnect or restore the exact same directory in one tap across phone brands.
 */
object FixedBackupStorage {
    private val subdirectory = if (BuildConfig.DEBUG) "日盈体验版" else "日盈"
    private val DOCUMENTS_RELATIVE = "Documents/$subdirectory/"
    private val DOWNLOAD_RELATIVE = "Download/$subdirectory/"
    val DOCUMENTS_DISPLAY = "内部存储/Documents/$subdirectory"
    private val DOWNLOAD_DISPLAY = "内部存储/Download/$subdirectory"
    const val PRIVATE_DISPLAY = "应用专属目录"
    const val PRIVATE_WARNING = "副本仅保存在应用专属目录，卸载会删除。请另选文件夹保存。"
    const val REINSTALL_CONFLICT_WARNING = "检测到目录中已有重装前的旧备份，请先恢复备份或重新授权备份目录"

    private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
    private val INITIAL_DOC_ID = "primary:Documents/$subdirectory"

    /** Injectable directory for unit tests so tests never touch host shared storage. */
    @Volatile internal var testOverrideDir: File? = null

    /** Document URI pointing straight to `内部存储/Documents/日盈` for SAF pickers. */
    fun initialDocumentUri(): Uri =
        DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_AUTHORITY, INITIAL_DOC_ID)

    /** Human-readable path of the active backup destination (custom SAF tree or fixed directory). */
    fun displayLocation(settings: SettingsStore): String {
        val tree = settings.backupTreeUri.value
        if (tree != null) {
            val seg = tree.toUri().lastPathSegment ?: return tree
            return seg.replaceFirst("primary:", "内部存储/")
        }
        return settings.fixedBackupDisplay.value
    }

    /**
     * Writes [text] to [fileName] inside the fixed shared folder, overwriting the app-owned entry
     * in place when it already exists so backups never accumulate numbered copies.
     */
    fun write(context: Context, settings: SettingsStore, fileName: String, text: String): String {
        testOverrideDir?.let { dir ->
            writeAtomically(dir, fileName, text)
            return fileName
        }

        // 1. Reuse the previously created MediaStore row if this install still owns it.
        settings.fixedMediaUri(fileName)?.let { cached ->
            val uri = runCatching { cached.toUri() }.getOrNull()
            if (uri != null && tryWriteUri(context, uri, text)) {
                return fileName
            }
            settings.setFixedMediaUri(fileName, null)
        }

        // 2. Query MediaStore for an app-owned row in Documents/日盈 or Download/日盈.
        val targets = listOf(
            MediaTarget(MediaStore.Files.getContentUri("external"), DOCUMENTS_RELATIVE, DOCUMENTS_DISPLAY),
            MediaTarget(MediaStore.Downloads.EXTERNAL_CONTENT_URI, DOWNLOAD_RELATIVE, DOWNLOAD_DISPLAY),
        )
        for (target in targets) {
            val existing = queryOwnedUri(context, target.collection, target.relativePath, fileName)
            if (existing != null && tryWriteUri(context, existing, text)) {
                settings.setFixedMediaUri(fileName, existing.toString())
                settings.setFixedBackupDisplay(target.displayPath)
                return fileName
            }
        }

        // 3. Insert a new pending MediaStore row and publish atomically once complete.
        for (target in targets) {
            val inserted = insertAndWrite(context, target, fileName, text)
            if (inserted != null) {
                settings.setFixedMediaUri(fileName, inserted.toString())
                settings.setFixedBackupDisplay(target.displayPath)
                return fileName
            }
        }

        // 4. Fallback for environments without MediaStore providers (e.g. Robolectric / FUSE direct).
        val publicDocs = runCatching {
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)?.let { File(it, subdirectory) }
        }.getOrNull()
        if (publicDocs != null && runCatching { writeAtomically(publicDocs, fileName, text) }.isSuccess) {
            settings.setFixedBackupDisplay(DOCUMENTS_DISPLAY)
            return fileName
        }
        val appExternal = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: File(context.filesDir, "fixed-backup"),
            subdirectory,
        )
        writeAtomically(appExternal, fileName, text)
        settings.setFixedBackupDisplay(PRIVATE_DISPLAY)
        // Record the rescue copy, but never announce it as a portable backup or advance its timestamp.
        throw LedgerException(PRIVATE_WARNING)
    }

    /** Reads the existing backup file inside a newly granted SAF [treeUri], if one is present. */
    fun findBackupInTree(context: Context, treeUri: Uri, fileName: String): DocumentFile? = runCatching {
        val dir = DocumentFile.fromTreeUri(context, treeUri) ?: return null
        dir.findFile(fileName)?.takeIf { it.isFile && it.length() > 0 }
    }.getOrNull()

    /** Removes numbered `(1)` duplicates in [dir] once SAF permission owns the canonical [fileName]. */
    fun cleanupNumberedDuplicates(dir: DocumentFile, fileName: String) {
        val base = fileName.removeSuffix(".json")
        val dupRegex = Regex("^" + Regex.escape(base) + """ \(\d+\)\.json$""")
        runCatching {
            dir.listFiles().filter { f -> f.name?.let(dupRegex::matches) == true }.forEach {
                runCatching { it.delete() }
            }
        }
    }

    private data class MediaTarget(val collection: Uri, val relativePath: String, val displayPath: String)

    private fun queryOwnedUri(context: Context, collection: Uri, relativePath: String, fileName: String): Uri? = runCatching {
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
        val args = arrayOf(fileName, relativePath)
        context.contentResolver.query(collection, projection, selection, args, "${MediaStore.MediaColumns._ID} DESC")?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getLong(0)
                if (id > 0L) ContentUris.withAppendedId(collection, id) else null
            } else null
        }
    }.getOrNull()

    private fun insertAndWrite(context: Context, target: MediaTarget, fileName: String, text: String): Uri? {
        try {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                put(MediaStore.MediaColumns.RELATIVE_PATH, target.relativePath)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(target.collection, values) ?: return null
            // If an earlier install left a same-named backup under a different UID, MediaStore
            // silently renames the new row to "asset-board-backup (1).json". Delete it immediately
            // and warn the user to restore or re-authorize the folder instead of splitting backups.
            val actualName = runCatching {
                resolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
                }
            }.getOrNull()
            if (actualName != null && actualName != fileName) {
                runCatching { resolver.delete(uri, null, null) }
                throw LedgerException(REINSTALL_CONFLICT_WARNING)
            }
            // Guard against shadow ContentResolvers in unit tests that return synthetic URIs with null streams.
            val stream = resolver.openOutputStream(uri, "wt")
            if (stream == null) {
                runCatching { resolver.delete(uri, null, null) }
                return null
            }
            try {
                stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val publish = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                    resolver.update(uri, publish, null, null)
                }
                return uri
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        } catch (e: LedgerException) {
            throw e
        } catch (_: Exception) {
            return null
        }
    }

    private fun tryWriteUri(context: Context, uri: Uri, text: String): Boolean = runCatching {
        val stream = context.contentResolver.openOutputStream(uri, "wt") ?: return false
        stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        true
    }.getOrDefault(false)

    private fun writeAtomically(dir: File, fileName: String, text: String) {
        if (!dir.exists() && !dir.mkdirs()) {
            throw LedgerException("无法创建固定备份目录")
        }
        val target = File(dir, fileName)
        val part = File(dir, "$fileName.partial")
        try {
            part.writeText(text, Charsets.UTF_8)
            if (!part.renameTo(target)) {
                target.writeText(text, Charsets.UTF_8)
                part.delete()
            }
        } catch (e: Exception) {
            part.delete()
            throw LedgerException("无法写入固定备份目录：" + (e.message ?: ""))
        }
    }
}

/** Opens the system folder picker pre-positioned at `内部存储/Documents/日盈`. */
class OpenFixedDocumentTree : ActivityResultContracts.OpenDocumentTree() {
    override fun createIntent(context: Context, input: Uri?): Intent =
        super.createIntent(context, input ?: FixedBackupStorage.initialDocumentUri()).apply {
            putExtra(DocumentsContract.EXTRA_INITIAL_URI, input ?: FixedBackupStorage.initialDocumentUri())
        }
}

/** Opens the system file picker pre-positioned at `内部存储/Documents/日盈`. */
class OpenFixedDocument : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input).apply {
            putExtra(DocumentsContract.EXTRA_INITIAL_URI, FixedBackupStorage.initialDocumentUri())
        }
}
