package io.github.paixent.gymtracker.core.updater

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.time.Clock

/** Fragt den neuesten Release über die öffentliche Schnittstelle von GitHub ab, ohne Anmeldung (60 Abfragen pro Stunde). */
class GitHubReleaseSource internal constructor(
    private val http: GitHubHttp,
    private val clock: Clock,
) : ReleaseSource {
    constructor() : this(GitHubHttp(), Clock.systemUTC())

    override suspend fun latest(installed: AppVersion, known: KnownAnswer?): ReleaseResult {
        val headers = buildMap {
            put("Accept", "application/vnd.github+json")
            put("X-GitHub-Api-Version", "2022-11-28")
            known?.let { put("If-None-Match", it.etag) }
        }
        return try {
            http.get(LATEST_URL, headers) { read(it, installed, known) }
        } catch (e: UntrustedAddressException) {
            ReleaseResult.BrokenAnswer(e.message.orEmpty())
        } catch (e: TooManyRedirectsException) {
            ReleaseResult.BrokenAnswer(e.message.orEmpty())
        } catch (_: IOException) {
            ReleaseResult.NoConnection
        }
    }

    private fun read(connection: HttpURLConnection, installed: AppVersion, known: KnownAnswer?): ReleaseResult =
        when (val status = connection.responseCode) {
            200 -> evaluate(connection.inputStream.readLimited(), connection.getHeaderField("ETag"), installed)
            304 -> when {
                known == null -> ReleaseResult.BrokenAnswer("304 ohne bekannte Antwort")
                known.release != null && known.release.version > installed ->
                    ReleaseResult.Available(known.release, known.etag)
                else -> ReleaseResult.UpToDate(known.etag)
            }
            404 -> ReleaseResult.NoRelease
            403, 429 -> rateLimit(connection)
            else -> ReleaseResult.BrokenAnswer("HTTP $status")
        }

    private fun evaluate(body: String?, etag: String?, installed: AppVersion): ReleaseResult {
        val json = try {
            body?.let { JSON.decodeFromString<ReleaseJson>(it) }
        } catch (_: SerializationException) {
            null
        } ?: return ReleaseResult.BrokenAnswer("Antwort nicht lesbar")

        val version = AppVersion.fromTag(json.tagName)
        if (json.draft || json.prerelease || version == null) return ReleaseResult.NoRelease
        if (version <= installed) return ReleaseResult.UpToDate(etag)

        val apk = json.assets.find { it.name == "gym-tracker-$version.apk" && it.state == "uploaded" && it.size > 0 }
            ?: return ReleaseResult.BrokenAnswer("APK fehlt in Version $version")
        val sha256 = apk.digest?.let(SHA256_DIGEST::matchEntire)?.groupValues?.get(1)
            ?: return ReleaseResult.BrokenAnswer("Prüfsumme fehlt in Version $version")
        val url = trustedAddress(apk.url).toString()
        return ReleaseResult.Available(Release(version, json.body.orEmpty(), url, apk.size, sha256.lowercase()), etag)
    }

    private fun rateLimit(connection: HttpURLConnection): ReleaseResult {
        val now = clock.instant()
        val retryAfter = connection.getHeaderField("Retry-After")?.toLongOrNull()
        val untilReset = connection.getHeaderField("X-RateLimit-Reset")?.toLongOrNull()
            ?.takeIf { connection.getHeaderField("X-RateLimit-Remaining") == "0" }
            ?.let { it - now.epochSecond }
        val limited = connection.responseCode == 429 || retryAfter != null || untilReset != null ||
            connection.errorStream?.readLimited().orEmpty().contains("rate limit", ignoreCase = true)
        if (!limited) return ReleaseResult.BrokenAnswer("HTTP 403")
        // Ohne Zeitangabe verlangt GitHub mindestens eine Minute Pause. Länger als eine Stunde sperrt es nie.
        val seconds = retryAfter ?: untilReset ?: 60
        return ReleaseResult.RateLimited(now.plusSeconds(seconds.coerceIn(0, 3_600)))
    }

    private fun InputStream.readLimited(): String? {
        val bytes = use { input ->
            val buffer = ByteArray(MAX_ANSWER_BYTES + 1)
            var length = 0
            while (length < buffer.size) {
                val count = input.read(buffer, length, buffer.size - length)
                if (count < 0) break
                length += count
            }
            buffer.copyOf(length)
        }
        return bytes.takeIf { it.size <= MAX_ANSWER_BYTES }?.decodeToString()
    }

    @Serializable
    private class ReleaseJson(
        @SerialName("tag_name") val tagName: String,
        val draft: Boolean = false,
        val prerelease: Boolean = false,
        val body: String? = null,
        val assets: List<AssetJson> = emptyList(),
    )

    @Serializable
    private class AssetJson(
        val name: String,
        val state: String,
        val size: Long,
        val digest: String? = null,
        @SerialName("browser_download_url") val url: String,
    )

    private companion object {
        const val LATEST_URL = "https://api.github.com/repos/Paixent/gym-tracker/releases/latest"
        const val MAX_ANSWER_BYTES = 1_000_000
        val SHA256_DIGEST = Regex("sha256:([0-9a-fA-F]{64})")
        val JSON = Json { ignoreUnknownKeys = true }
    }
}
