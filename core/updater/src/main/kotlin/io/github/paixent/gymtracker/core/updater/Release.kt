package io.github.paixent.gymtracker.core.updater

import kotlinx.serialization.Serializable
import java.time.Instant

/** Ein veröffentlichter Release mit der APK, die dazugehört. */
@Serializable
data class Release(
    val version: AppVersion,
    /** Neuigkeiten in Markdown, wie sie bei GitHub stehen. */
    val notes: String,
    val apkUrl: String,
    val sizeBytes: Long,
    /** 64 Hex-Zeichen in Kleinbuchstaben. */
    val sha256: String,
)

/** Die letzte vollständige Antwort. GitHub bestätigt sie über das [etag] mit 304, ohne sie noch einmal zu schicken. */
@Serializable
internal data class KnownAnswer(val etag: String?, val release: Release?)

internal sealed interface ReleaseResult {
    data class UpToDate(val etag: String?) : ReleaseResult
    data class Available(val release: Release, val etag: String?) : ReleaseResult
    data object NoConnection : ReleaseResult
    data class RateLimited(val retryAt: Instant) : ReleaseResult

    /** Es gibt keinen Release, den die App verwenden darf. */
    data object NoRelease : ReleaseResult
    data class BrokenAnswer(val reason: String) : ReleaseResult
}

internal interface ReleaseSource {
    suspend fun latest(installed: AppVersion, known: KnownAnswer?): ReleaseResult
}
