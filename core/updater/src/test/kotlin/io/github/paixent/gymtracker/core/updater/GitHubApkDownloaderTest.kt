package io.github.paixent.gymtracker.core.updater

import com.sun.net.httpserver.HttpExchange
import io.github.paixent.gymtracker.core.updater.DownloadEvent.Failed
import io.github.paixent.gymtracker.core.updater.DownloadEvent.Finished
import io.github.paixent.gymtracker.core.updater.DownloadEvent.Progress
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.random.Random

private const val APK = "https://github.com/Paixent/gym-tracker/releases/download/v1.2.0/gym-tracker-1.2.0.apk"
private const val STORED = "https://release-assets.githubusercontent.com/production/1/2?sp=r&sig=a%2Fb%3D"

class GitHubApkDownloaderTest {
    @get:Rule val gitHub = FakeGitHub()
    @get:Rule val temporary = TemporaryFolder()

    private val content = Random(1).nextBytes(300_000)
    private val release = releaseFor(content)
    private var free = 1_000_000_000L
    private lateinit var directory: File
    private lateinit var downloader: GitHubApkDownloader

    @Before
    fun setUp() {
        directory = File(temporary.root, "updates")
        downloader = GitHubApkDownloader(GitHubHttp(gitHub.connector, 2_000, 5_000), directory) { free }
        gitHub.on(APK) { it.answer(302, "", "Location" to STORED) }
        gitHub.on(STORED) { it.serve(content) }
    }

    private fun releaseFor(bytes: ByteArray) = Release(
        version = AppVersion(1, 2, 0),
        notes = "",
        apkUrl = APK,
        sizeBytes = bytes.size.toLong(),
        sha256 = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) },
    )

    /** Antwortet wie der Speicher von GitHub, auch auf Teilabfragen. */
    private fun HttpExchange.serve(bytes: ByteArray) {
        val start = requestHeaders.getFirst("Range")?.removePrefix("bytes=")?.removeSuffix("-")?.toInt()
        if (start == null) answer(200, bytes)
        else answer(206, bytes.copyOfRange(start, bytes.size), "Content-Range" to "bytes $start-${bytes.size - 1}/${bytes.size}")
    }

    private fun HttpExchange.breakOffAfter(count: Int) {
        sendResponseHeaders(200, content.size.toLong())
        responseBody.write(content, 0, count)
        responseBody.flush()
    }

    private fun download(release: Release = this.release) = runBlocking { downloader.download(release).toList() }

    private fun filesLeft() = directory.listFiles().orEmpty().map { it.name }

    private fun interruptOnceAfter(count: Int) {
        gitHub.on(STORED) { it.breakOffAfter(count) }
        assertEquals(Failed(UpdateProblem.DOWNLOAD_INTERRUPTED), download().last())
        gitHub.on(STORED) { it.serve(content) }
    }

    @Test
    fun `file arrives complete through the redirect`() {
        val finished = download().last() as Finished
        assertArrayEquals(content, finished.file.readBytes())
        assertEquals(directory, finished.file.parentFile)
        assertEquals("gym-tracker-1.2.0.apk", finished.file.name)
        assertEquals(listOf("gym-tracker-1.2.0.apk"), filesLeft())
    }

    @Test
    fun `progress grows up to the full size`() {
        val progress = download().filterIsInstance<Progress>()
        assertEquals(Progress(0, 300_000), progress.first())
        assertEquals(Progress(300_000, 300_000), progress.last())
        assertTrue(progress.size > 2)
        assertEquals(progress.sortedBy { it.bytes }, progress)
    }

    @Test
    fun `asks for the unpacked file so sizes match`() {
        download()
        assertTrue(gitHub.requests.all { it.headers["accept-encoding"] == "identity" })
    }

    @Test
    fun `finished file is reused without asking again`() {
        download()
        gitHub.requests.clear()
        assertTrue(download().last() is Finished)
        assertEquals(0, gitHub.requests.size)
    }

    @Test
    fun `damaged finished file is downloaded again`() {
        val file = (download().last() as Finished).file
        file.writeBytes(ByteArray(300_000))
        val again = download().last() as Finished
        assertArrayEquals(content, again.file.readBytes())
    }

    @Test
    fun `truncated download resumes where it stopped`() {
        interruptOnceAfter(120_000)
        val part = directory.listFiles()!!.single().length()
        assertTrue("$part", part in 1..120_000)
        gitHub.requests.clear()

        val events = download()
        assertArrayEquals(content, (events.last() as Finished).file.readBytes())
        assertEquals("bytes=$part-", gitHub.requestsTo(STORED).single().headers["range"])
        assertEquals(Progress(part, 300_000), events.first())
    }

    @Test
    fun `server without resume support restarts cleanly`() {
        interruptOnceAfter(120_000)
        gitHub.on(STORED) { it.answer(200, content) }
        assertArrayEquals(content, (download().last() as Finished).file.readBytes())
    }

    @Test
    fun `refused or wrong part is replaced by a full download`() {
        listOf<(HttpExchange) -> Unit>(
            { it.answer(416, "") },
            { it.answer(206, content, "Content-Range" to "bytes 0-299999/300000") },
            { it.answer(206, content) },
        ).forEach { answerToRange ->
            interruptOnceAfter(120_000)
            gitHub.on(STORED) { if (it.requestHeaders.getFirst("Range") != null) answerToRange(it) else it.answer(200, content) }
            assertArrayEquals(content, (download().last() as Finished).file.readBytes())
            runBlocking { downloader.clear() }
        }
    }

    @Test
    fun `part of another build is not continued`() {
        interruptOnceAfter(120_000)
        val other = Random(2).nextBytes(200_000)
        gitHub.on(STORED) { it.serve(other) }
        gitHub.requests.clear()
        val finished = download(releaseFor(other)).last() as Finished
        assertArrayEquals(other, finished.file.readBytes())
        assertNull(gitHub.requestsTo(STORED).single().headers["range"])
        assertEquals("Reste alter Downloads sind weg", 1, filesLeft().size)
    }

    @Test
    fun `wrong digest deletes the file`() {
        gitHub.on(STORED) { it.serve(content.copyOf().also { bytes -> bytes[7]++ }) }
        assertEquals(Failed(UpdateProblem.WRONG_CHECKSUM), download().last())
        assertEquals(emptyList<String>(), filesLeft())
    }

    @Test
    fun `file larger than announced is stopped and deleted`() {
        gitHub.on(STORED) { it.answer(200, content + ByteArray(5_000_000)) }
        assertEquals(Failed(UpdateProblem.WRONG_CHECKSUM), download().last())
        assertEquals(emptyList<String>(), filesLeft())
    }

    @Test
    fun `redirect to a foreign host is refused without contacting it`() {
        gitHub.on(APK) { it.answer(302, "", "Location" to "https://evil.example/app.apk") }
        assertEquals(Failed(UpdateProblem.UNTRUSTED_ADDRESS), download().last())
        assertEquals(listOf(APK), gitHub.requests.map { it.url })
    }

    @Test
    fun `missing file or server trouble is reported`() {
        listOf(404, 403, 500).forEach { status ->
            gitHub.on(STORED) { it.answer(status, "nope") }
            assertEquals(Failed(UpdateProblem.DOWNLOAD_UNAVAILABLE), download().last())
        }
    }

    @Test
    fun `no connection is reported`() {
        gitHub.stop()
        assertEquals(Failed(UpdateProblem.NO_CONNECTION), download().last())
    }

    @Test
    fun `too little space stops before the first request`() {
        // Gebraucht werden Download, Kopie für die Installation und 20 MB Reserve.
        free = 20_599_999
        assertEquals(listOf(Failed(UpdateProblem.STORAGE_FULL)), download())
        assertEquals(0, gitHub.requests.size)
        free = 20_600_000
        assertTrue(download().last() is Finished)
    }

    @Test
    fun `already downloaded part does not need space again`() {
        interruptOnceAfter(120_000)
        free = 20_600_000 - directory.listFiles()!!.single().length()
        assertTrue(download().last() is Finished)
    }

    @Test
    fun `disk filling up during the download is reported as full storage`() {
        directory.mkdirs()
        // /dev/full nimmt nichts an und meldet "No space left on device".
        Files.createSymbolicLink(File(directory, "${release.sha256}.part").toPath(), File("/dev/full").toPath())
        assertEquals(Failed(UpdateProblem.STORAGE_FULL), download().last())
    }

    @Test
    fun `cancelling a slow download stops quickly and keeps the part`() {
        gitHub.on(STORED) {
            it.sendResponseHeaders(200, content.size.toLong())
            for (start in content.indices step 1_000) {
                it.responseBody.write(content, start, 1_000)
                it.responseBody.flush()
                Thread.sleep(20)
            }
        }
        val start = System.nanoTime()
        runBlocking {
            val job = launch { downloader.download(release).collect() }
            while ((directory.listFiles()?.singleOrNull()?.length() ?: 0) == 0L) delay(5)
            job.cancelAndJoin()
        }
        val millis = (System.nanoTime() - start) / 1_000_000
        assertTrue("$millis ms", millis < 3_000)

        gitHub.on(STORED) { it.serve(content) }
        gitHub.requests.clear()
        assertTrue(download().last() is Finished)
        assertTrue(gitHub.requestsTo(STORED).single().headers["range"]!!.startsWith("bytes="))
    }

    @Test
    fun `clearing removes everything`() {
        download()
        runBlocking { downloader.clear() }
        assertEquals(emptyList<String>(), filesLeft())
    }
}
