package io.github.paixent.gymtracker.core.data

import android.app.Application
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.paixent.gymtracker.core.data.backup.SafBackupStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import java.io.File

private const val AUTHORITY = "test.ordner"

/** Verhält sich wie der Speicheranbieter von Android: Ein vergebener Name wird nicht überschrieben. */
class FolderProvider : DocumentsProvider() {
    override fun onCreate() = true

    override fun queryRoots(projection: Array<out String>?): Cursor = MatrixCursor(emptyArray())

    override fun queryDocument(documentId: String, projection: Array<out String>?) = rows(projection, listOf(File(documentId)))

    override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?) =
        rows(projection, File(parentDocumentId).listFiles()?.toList() ?: throw java.io.FileNotFoundException(parentDocumentId))

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor =
        ParcelFileDescriptor.open(File(documentId), ParcelFileDescriptor.parseMode(mode))

    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String =
        unique(File(parentDocumentId), displayName).apply { createNewFile() }.path

    override fun renameDocument(documentId: String, displayName: String): String {
        val file = File(documentId)
        val target = unique(file.parentFile!!, displayName)
        check(file.renameTo(target))
        return target.path
    }

    override fun deleteDocument(documentId: String) {
        check(File(documentId).delete())
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String) = documentId.startsWith("$parentDocumentId/")

    private fun unique(directory: File, name: String): File = generateSequence(0) { it + 1 }
        .map { File(directory, if (it == 0) name else name.replace(".", " ($it).")) }
        .first { !it.exists() }

    private fun rows(projection: Array<out String>?, files: List<File>) =
        MatrixCursor(projection ?: arrayOf(Document.COLUMN_DOCUMENT_ID)).apply {
            for (file in files) {
                addRow(
                    columnNames.map {
                        when (it) {
                            Document.COLUMN_DOCUMENT_ID -> file.path
                            Document.COLUMN_DISPLAY_NAME -> file.name
                            Document.COLUMN_SIZE -> file.length()
                            else -> null
                        }
                    },
                )
            }
        }
}

@RunWith(AndroidJUnit4::class)
class SafBackupStoreTest {
    @get:Rule
    val temporary = TemporaryFolder()
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val directory by lazy { temporary.newFolder("Download") }
    private val tree by lazy { DocumentsContract.buildTreeDocumentUri(AUTHORITY, directory.path) }
    private lateinit var phone: Phone

    @Before
    fun setUp() {
        phone = Phone(context, temporary.newFolder())
        Robolectric.buildContentProvider(FolderProvider::class.java).create(
            ProviderInfo().apply {
                authority = AUTHORITY
                exported = true
                grantUriPermissions = true
                readPermission = android.Manifest.permission.MANAGE_DOCUMENTS
                writePermission = android.Manifest.permission.MANAGE_DOCUMENTS
            },
        )
    }

    @After
    fun closePhone() = runBlocking { phone.close() }

    private fun store() = SafBackupStore(context, phone.backups, phone.settings) { phone.today }

    private suspend fun failure(block: suspend () -> Unit): BackupException.Reason {
        try {
            block()
        } catch (e: BackupException) {
            return e.reason
        }
        throw AssertionError("Fehler wurde verschluckt")
    }

    @Test
    fun `schreiben, auflisten und einspielen ueber den gewaehlten Ordner`() = runTest {
        phone.fill()
        val before = phone.everything()
        val store = store()
        store.useFolder(tree)
        assertEquals(tree.toString(), phone.settings.settings.first().backupFolder)
        assertEquals(listOf(tree), context.contentResolver.persistedUriPermissions.map { it.uri })

        store.write()
        val written = store.write()

        assertEquals(listOf("gym-tracker-2026-12-24.json"), directory.list()!!.toList())
        assertEquals(listOf(written), store.list())
        assertEquals(directory.listFiles()!!.single().length(), written.sizeBytes)
        phone.plans.observeAll().first().forEach { phone.plans.delete(it.id) }
        assertEquals(2, store.inspect(written.uri).workouts)
        store.restore(written.uri)
        assertEquals(before.dropLast(1), phone.everything().dropLast(1))
        assertEquals(tree.toString(), phone.settings.settings.first().backupFolder)
    }

    @Test
    fun `neuer Ordner gibt die Erlaubnis fuer den alten zurueck`() = runTest {
        val other = DocumentsContract.buildTreeDocumentUri(AUTHORITY, temporary.newFolder("Anderer").path)
        store().useFolder(tree)
        store().useFolder(other)
        assertEquals(listOf(other), context.contentResolver.persistedUriPermissions.map { it.uri })
    }

    @Test
    fun `ohne Ordner und mit geloeschtem Ordner gibt es eine klare Meldung`() = runTest {
        assertEquals(BackupException.Reason.NO_FOLDER, failure { store().write() })
        store().useFolder(tree)
        directory.deleteRecursively()
        assertEquals(BackupException.Reason.FOLDER_NOT_WRITABLE, failure { store().write() })
        assertEquals(BackupException.Reason.FOLDER_NOT_WRITABLE, failure { store().list() })
    }

    @Test
    fun `verschwundene Datei gibt eine klare Meldung`() = runTest {
        store().useFolder(tree)
        val written = store().write()
        directory.listFiles()!!.forEach { it.delete() }
        assertEquals(BackupException.Reason.DAMAGED, failure { store().restore(written.uri) })
    }
}
