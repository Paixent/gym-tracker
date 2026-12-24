package io.github.paixent.gymtracker.core.updater

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class FileUpdateStoreTest {
    @get:Rule val temporary = TemporaryFolder()

    private val file by lazy { File(temporary.root, "updater.json") }
    private val memory = UpdateMemory(
        lastCheckAt = 1,
        known = KnownAnswer(
            "\"etag\"",
            Release(AppVersion(1, 2, 0), "Neu:\n\"Pausenuhr\" für's Gym", "https://github.com/a.apk", 5, "a".repeat(64)),
        ),
        knownAt = 2,
        blockedUntil = 3,
        dismissedCode = 4,
        lastRunCode = 5,
        report = UpdateReport(AppVersion(1, 0, 0), AppVersion(1, 1, 0), "- Übungen"),
        permissionAskedAt = 6,
    )

    @Test
    fun `everything is read back by the next process`() = runBlocking {
        FileUpdateStore(file).save(memory)
        assertEquals(memory, FileUpdateStore(file).load())
    }

    @Test
    fun `first start begins empty`() = runBlocking {
        assertEquals(UpdateMemory(), FileUpdateStore(file).load())
    }

    @Test
    fun `damaged file begins empty`() = runBlocking {
        listOf("", "{", "\u0000\u0000", "[]", """{"lastCheckAt":"gestern"}""").forEach {
            file.writeText(it)
            assertEquals(it, UpdateMemory(), FileUpdateStore(file).load())
        }
    }

    @Test
    fun `fields of a newer app version are ignored`() = runBlocking {
        file.writeText("""{"lastCheckAt":7,"future":{"a":1}}""")
        assertEquals(UpdateMemory(lastCheckAt = 7), FileUpdateStore(file).load())
    }

    @Test
    fun `storage that cannot be written does not crash the app`() = runBlocking {
        val blocked = File(temporary.newFile("datei"), "updater.json")
        FileUpdateStore(blocked).save(memory)
        assertEquals(UpdateMemory(), FileUpdateStore(blocked).load())
    }

    @Test
    fun `last of many quick saves wins`() = runBlocking {
        val store = FileUpdateStore(file)
        val saves = (1L..50L).map { launch { store.save(UpdateMemory(lastCheckAt = it)) } }
        saves.forEach { it.join() }
        assertEquals(UpdateMemory(lastCheckAt = 50), store.load())
    }
}
