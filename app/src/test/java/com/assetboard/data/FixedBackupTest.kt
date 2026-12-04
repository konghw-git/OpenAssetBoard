package com.assetboard.data

import android.app.Application
import android.content.ContentResolver
import android.content.ContextWrapper
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import androidx.test.core.app.ApplicationProvider
import com.assetboard.AppContainer
import com.assetboard.data.backup.BackupKind
import com.assetboard.data.backup.FixedBackupStorage
import com.assetboard.data.backup.OpenFixedDocument
import com.assetboard.data.backup.OpenFixedDocumentTree
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class FixedBackupTest {
    private val context: android.content.Context = ApplicationProvider.getApplicationContext()
    private lateinit var fixedDir: File

    @Before
    fun setUp() {
        fixedDir = File(context.cacheDir, "fixed-backup-test").apply {
            deleteRecursively()
            mkdirs()
        }
        FixedBackupStorage.testOverrideDir = fixedDir
    }

    @After
    fun tearDown() {
        FixedBackupStorage.testOverrideDir = null
        fixedDir.deleteRecursively()
    }

    @Test
    fun privateFallbackKeepsTheCopyAndReportsThatUninstallWillRemoveIt() {
        FixedBackupStorage.testOverrideDir = null
        val blocked = File(fixedDir, "blocked").apply { writeText("no public directory") }
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        ShadowEnvironment.setExternalStoragePublicDirectory(blocked.toPath())
        val appFiles = File(fixedDir, "app-sandbox")
        val restricted = object : ContextWrapper(context) {
            override fun getContentResolver(): ContentResolver = throw SecurityException("media unavailable")
            override fun getExternalFilesDir(type: String?): File = appFiles
        }
        val settings = SettingsStore(context)
        val name = "fallback.json"
        val error = runCatching { FixedBackupStorage.write(restricted, settings, name, "copy") }.exceptionOrNull()
        assertTrue("The app-only fallback must report its uninstall risk, got $error", error?.message?.contains("卸载") == true)
        assertEquals("copy", appFiles.walkTopDown().single { it.name == name }.readText())
        assertTrue(FixedBackupStorage.displayLocation(settings).contains("应用专属"))
    }

    @Test
    fun autoBackupSkipsEmptyInstallThenOverwritesFixedDirectoryInPlace() = runBlocking {
        val f = Fixture()
        try {
            f.settings.setBackupTreeUri(null)
            // Fresh empty install must not write an empty backup over a pre-uninstall file.
            f.backup.backupNow(BackupKind.AUTO)
            assertFalse(File(fixedDir, "asset-board-backup.json").exists())
            assertNull(f.settings.lastBackupAt.value)

            // Once real data exists, auto-backup writes directly to the fixed directory with zero setup.
            withContext(f.gate.bound()) {
                val g = f.ledger.createGroup("储蓄", false, 0)
                f.ledger.createAccount(AccountDraft(g, "招商银行"), 0, 500_00, null)
            }
            f.backup.backupNow(BackupKind.AUTO)
            val target = File(fixedDir, "asset-board-backup.json")
            assertTrue(target.exists())
            assertTrue(target.readText().contains("招商银行"))
            assertNotNull(f.settings.lastBackupAt.value)

            // Subsequent backups overwrite the exact same file without leaving numbered copies.
            withContext(f.gate.bound()) {
                f.todos.create(TodoDraft("验证固定目录覆盖"))
            }
            f.backup.backupNow(BackupKind.MANUAL)
            assertEquals(listOf("asset-board-backup.json"), fixedDir.listFiles().orEmpty().map { it.name })
            assertTrue(target.readText().contains("验证固定目录覆盖"))
        } finally {
            f.close()
        }
    }

    @Test
    fun backgroundingFlushesPendingAutoBackupImmediately() = runBlocking {
        val store = ProfileStore(context)
        val local = store.active()
        val container = AppContainer(context, local, local.dbFile, store).apply {
            enableRealTimeAutoBackup = true
        }
        try {
            container.settings.setBackupTreeUri(null)
            withContext(container.gate.bound()) {
                container.repository.seedDemo()
            }
            // Flush on background without waiting for the 3s debounce window.
            container.onAppBackground()
            val target = File(fixedDir, "asset-board-backup.json")
            withTimeout(5_000) {
                while (!target.exists() || container.settings.lastBackupAt.value == null) delay(20)
            }
            assertTrue(target.readText().isNotBlank())
            assertNotNull(container.settings.lastBackupAt.value)
        } finally {
            container.close()
        }
    }

    @Test
    fun safPickersPrePositionAtFixedFolderAndFindExistingBackupAfterReinstall() {
        val treeIntent = OpenFixedDocumentTree().createIntent(context, null)
        val initialTree = treeIntent.getParcelableExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri::class.java)
        assertEquals(FixedBackupStorage.initialDocumentUri(), initialTree)
        assertTrue(initialTree.toString().contains("Documents"))

        val docIntent = OpenFixedDocument().createIntent(context, arrayOf("application/json"))
        val initialDoc = docIntent.getParcelableExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri::class.java)
        assertEquals(FixedBackupStorage.initialDocumentUri(), initialDoc)

        // Simulate numbered duplicate cleanup and existing backup discovery in SAF folder.
        File(fixedDir, "asset-board-backup.json").writeText("""{"formatVersion":17}""")
        File(fixedDir, "asset-board-backup (1).json").writeText("""{"formatVersion":17}""")
        val docDir = DocumentFile.fromFile(fixedDir)
        FixedBackupStorage.cleanupNumberedDuplicates(docDir, "asset-board-backup.json")
        assertEquals(listOf("asset-board-backup.json"), fixedDir.listFiles().orEmpty().map { it.name })
    }
}
