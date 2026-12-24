package io.github.paixent.gymtracker.core.updater

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.security.MessageDigest

internal sealed interface DownloadEvent {
    data class Progress(val bytes: Long, val total: Long) : DownloadEvent

    /** Die Datei ist vollständig und ihre Prüfsumme stimmt. */
    data class Finished(val file: File) : DownloadEvent
    data class Failed(val problem: UpdateProblem) : DownloadEvent
}

internal interface ApkDownloader {
    /** Endet mit [DownloadEvent.Finished] oder [DownloadEvent.Failed]. Abbrechen über das Sammeln, der Anfang bleibt liegen. */
    fun download(release: Release): Flow<DownloadEvent>

    suspend fun clear()
}

internal class GitHubApkDownloader(
    private val http: GitHubHttp,
    private val directory: File,
    private val freeBytes: () -> Long,
) : ApkDownloader {
    private class DownloadFailure(val problem: UpdateProblem) : Exception()

    override fun download(release: Release): Flow<DownloadEvent> = channelFlow {
        val target = File(directory, "gym-tracker-${release.version}.apk")
        // Die Prüfsumme im Namen verhindert, dass zwei verschiedene Dateien zusammengesetzt werden.
        val part = File(directory, "${release.sha256}.part")
        directory.mkdirs()
        directory.listFiles()?.filter { it != target && it != part }?.forEach(File::delete)
        try {
            if (!target.matches(release)) {
                target.delete()
                load(release, part)
                if (!part.matches(release)) {
                    part.delete()
                    throw DownloadFailure(UpdateProblem.WRONG_CHECKSUM)
                }
                if (!part.renameTo(target)) throw DownloadFailure(UpdateProblem.STORAGE_FULL)
            }
            send(DownloadEvent.Finished(target))
        } catch (failure: DownloadFailure) {
            send(DownloadEvent.Failed(failure.problem))
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun clear() {
        withContext(Dispatchers.IO) { directory.deleteRecursively() }
    }

    private suspend fun ProducerScope<DownloadEvent>.load(release: Release, part: File) {
        if (part.length() > release.sizeBytes) part.delete()
        val missing = release.sizeBytes - part.length()
        if (missing == 0L) return
        // Beim Installieren legt Android eine zweite Kopie der Datei an.
        if (freeBytes() < missing + release.sizeBytes + RESERVE_BYTES) throw DownloadFailure(UpdateProblem.STORAGE_FULL)
        try {
            val offset = part.length()
            val loaded = (offset > 0 && request(release, part, offset)) || request(release, part, 0)
            if (!loaded) throw DownloadFailure(UpdateProblem.DOWNLOAD_UNAVAILABLE)
        } catch (_: UntrustedAddressException) {
            throw DownloadFailure(UpdateProblem.UNTRUSTED_ADDRESS)
        } catch (_: IOException) {
            throw DownloadFailure(UpdateProblem.NO_CONNECTION)
        }
    }

    /** Liefert `false`, wenn der Server an der Stelle [offset] nicht weitermachen kann. */
    private suspend fun ProducerScope<DownloadEvent>.request(release: Release, part: File, offset: Long): Boolean {
        val headers = buildMap {
            put("Accept-Encoding", "identity")
            if (offset > 0) put("Range", "bytes=$offset-")
        }
        return http.get(release.apkUrl, headers) { connection ->
            when (connection.responseCode) {
                200 -> receive(connection, release, part, 0)
                206 -> {
                    val range = connection.getHeaderField("Content-Range").orEmpty()
                    if (offset == 0L || !range.startsWith("bytes $offset-")) return@get false
                    receive(connection, release, part, offset)
                }
                416 -> return@get false
                else -> throw DownloadFailure(UpdateProblem.DOWNLOAD_UNAVAILABLE)
            }
            true
        }
    }

    private suspend fun ProducerScope<DownloadEvent>.receive(
        connection: HttpURLConnection,
        release: Release,
        part: File,
        offset: Long,
    ) {
        val output = storing { FileOutputStream(part, offset > 0) }
        output.use {
            var received = offset
            send(DownloadEvent.Progress(received, release.sizeBytes))
            val buffer = ByteArray(BUFFER_BYTES)
            while (true) {
                ensureActive()
                val count = receiving { connection.inputStream.read(buffer) }
                if (count < 0) break
                received += count
                if (received > release.sizeBytes) {
                    part.delete()
                    throw DownloadFailure(UpdateProblem.WRONG_CHECKSUM)
                }
                storing { output.write(buffer, 0, count) }
                send(DownloadEvent.Progress(received, release.sizeBytes))
            }
            if (received < release.sizeBytes) throw DownloadFailure(UpdateProblem.DOWNLOAD_INTERRUPTED)
        }
    }

    private inline fun <T> storing(write: () -> T): T = try {
        write()
    } catch (_: IOException) {
        throw DownloadFailure(UpdateProblem.STORAGE_FULL)
    }

    private suspend inline fun <T> receiving(read: () -> T): T = try {
        read()
    } catch (_: IOException) {
        currentCoroutineContext().ensureActive()
        throw DownloadFailure(UpdateProblem.DOWNLOAD_INTERRUPTED)
    }

    private fun File.matches(release: Release): Boolean {
        if (length() != release.sizeBytes) return false
        val digest = MessageDigest.getInstance("SHA-256")
        inputStream().use { input ->
            val buffer = ByteArray(BUFFER_BYTES)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) } == release.sha256
    }

    private companion object {
        const val BUFFER_BYTES = 64 * 1024
        const val RESERVE_BYTES = 20_000_000L
    }
}
