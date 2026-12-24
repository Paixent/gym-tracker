package io.github.paixent.gymtracker.core.updater

import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

private const val LATEST = "https://api.github.com/repos/Paixent/gym-tracker/releases/latest"
private const val APK = "https://github.com/Paixent/gym-tracker/releases/download/v1.2.0/gym-tracker-1.2.0.apk"
private const val DIGEST = "2151b604e3429bff440b9fbc03eb3617bc2603cda96c95b9bb05277f9ddba255"

class GitHubReleaseSourceTest {
    @get:Rule val gitHub = FakeGitHub()

    private val now = Instant.parse("2026-12-24T12:00:00Z")
    private val installed = AppVersion(1, 1, 0)

    private val release = Release(
        version = AppVersion(1, 2, 0),
        notes = "### Neu\n- Pausenuhr",
        apkUrl = APK,
        sizeBytes = 1024,
        sha256 = DIGEST,
    )

    private fun source(readTimeoutMillis: Int = 5_000) = GitHubReleaseSource(
        GitHubHttp(gitHub.connector, connectTimeoutMillis = 2_000, readTimeoutMillis = readTimeoutMillis),
        Clock.fixed(now, ZoneOffset.UTC),
    )

    private fun latest(known: KnownAnswer? = null, installed: AppVersion = this.installed) =
        runBlocking { source().latest(installed, known) }

    /** Aufgebaut wie im Beispiel der GitHub-Dokumentation, mit Feldern, die die App nicht kennt. */
    private fun releaseJson(
        tag: String = "v1.2.0",
        draft: Boolean = false,
        prerelease: Boolean = false,
        body: String = "\"### Neu\\n- Pausenuhr\"",
        assets: String = assetJson(),
    ) = """{"url":"$LATEST/1","html_url":"https://github.com/x","id":1,"tag_name":"$tag","target_commitish":"main",
        "name":"Version","draft":$draft,"prerelease":$prerelease,"created_at":"2026-12-24T10:00:00Z",
        "author":{"login":"Paixent","id":1},"assets":[$assets],"body":$body}"""

    private fun assetJson(
        name: String = "gym-tracker-1.2.0.apk",
        state: String = "uploaded",
        size: String = "1024",
        digest: String = "\"sha256:$DIGEST\"",
        url: String = APK,
    ) = """{"id":7,"name":"$name","label":null,"state":"$state","content_type":"application/vnd.android.package-archive",
        "size":$size,"digest":$digest,"download_count":3,"browser_download_url":"$url"}"""

    private fun answerWith(json: String) = gitHub.on(LATEST) { it.answer(200, json, "ETag" to "\"abc\"") }

    private fun assertBroken(json: String) {
        answerWith(json)
        val result = latest()
        assertTrue("$result", result is ReleaseResult.BrokenAnswer)
    }

    @Test
    fun `newer release is available with all details`() {
        answerWith(releaseJson())
        assertEquals(ReleaseResult.Available(release, "\"abc\""), latest())
    }

    @Test
    fun `request identifies the app and sends no token`() {
        answerWith(releaseJson())
        latest()
        val headers = gitHub.requests.single().headers
        assertEquals("gym-tracker", headers["user-agent"])
        assertEquals("application/vnd.github+json", headers["accept"])
        assertNull(headers["authorization"])
        assertNull(headers["if-none-match"])
    }

    @Test
    fun `installed or older release is up to date`() {
        answerWith(releaseJson(tag = "v1.1.0"))
        assertEquals(ReleaseResult.UpToDate("\"abc\""), latest())
        answerWith(releaseJson(tag = "v1.0.9"))
        assertEquals(ReleaseResult.UpToDate("\"abc\""), latest())
    }

    @Test
    fun `missing notes become empty text`() {
        answerWith(releaseJson(body = "null"))
        assertEquals("", (latest() as ReleaseResult.Available).release.notes)
    }

    @Test
    fun `known answer is confirmed by etag`() {
        gitHub.on(LATEST) {
            if (it.requestHeaders.getFirst("If-None-Match") == "\"abc\"") it.answer(304) else it.answer(500)
        }
        val known = KnownAnswer("\"abc\"", release)
        assertEquals(ReleaseResult.Available(release, "\"abc\""), latest(known))
        assertEquals(ReleaseResult.UpToDate("\"abc\""), latest(known, installed = AppVersion(1, 2, 0)))
        assertEquals(ReleaseResult.UpToDate("\"abc\""), latest(known.copy(release = null)))
    }

    @Test
    fun `not modified without a known answer is broken`() {
        gitHub.on(LATEST) { it.answer(304) }
        assertTrue(latest() is ReleaseResult.BrokenAnswer)
    }

    @Test
    fun `404 means there is no release yet`() {
        gitHub.on(LATEST) { it.answer(404, """{"message":"Not Found","status":"404"}""") }
        assertEquals(ReleaseResult.NoRelease, latest())
    }

    @Test
    fun `drafts, prereleases and malformed tags are ignored`() {
        listOf(releaseJson(draft = true), releaseJson(prerelease = true), releaseJson(tag = "v1.2"), releaseJson(tag = "nightly"))
            .forEach {
                answerWith(it)
                assertEquals(it, ReleaseResult.NoRelease, latest())
            }
    }

    @Test
    fun `primary rate limit reports the reset time`() {
        gitHub.on(LATEST) {
            it.answer(
                403, """{"message":"API rate limit exceeded"}""",
                "X-RateLimit-Remaining" to "0", "X-RateLimit-Reset" to "${now.epochSecond + 1_800}",
            )
        }
        assertEquals(ReleaseResult.RateLimited(now.plusSeconds(1_800)), latest())
    }

    @Test
    fun `retry-after wins over the reset time`() {
        gitHub.on(LATEST) {
            it.answer(
                429, "",
                "Retry-After" to "120", "X-RateLimit-Remaining" to "0", "X-RateLimit-Reset" to "${now.epochSecond + 1_800}",
            )
        }
        assertEquals(ReleaseResult.RateLimited(now.plusSeconds(120)), latest())
    }

    @Test
    fun `secondary limit without times waits one minute`() {
        gitHub.on(LATEST) {
            it.answer(403, """{"message":"You have exceeded a secondary rate limit"}""", "X-RateLimit-Remaining" to "40")
        }
        assertEquals(ReleaseResult.RateLimited(now.plusSeconds(60)), latest())
        gitHub.on(LATEST) { it.answer(429, "", "Retry-After" to "bald") }
        assertEquals(ReleaseResult.RateLimited(now.plusSeconds(60)), latest())
    }

    @Test
    fun `absurd times are limited to one hour`() {
        listOf(
            arrayOf("X-RateLimit-Remaining" to "0", "X-RateLimit-Reset" to "99999999999"),
            arrayOf("X-RateLimit-Remaining" to "0", "X-RateLimit-Reset" to "${Long.MAX_VALUE}"),
            arrayOf("Retry-After" to "${Long.MAX_VALUE}"),
        ).forEach { headers ->
            gitHub.on(LATEST) { it.answer(403, "", *headers) }
            assertEquals(ReleaseResult.RateLimited(now.plusSeconds(3_600)), latest())
        }
    }

    @Test
    fun `reset time in the past allows a retry right away`() {
        gitHub.on(LATEST) {
            it.answer(403, "", "X-RateLimit-Remaining" to "0", "X-RateLimit-Reset" to "${now.epochSecond - 90_000}")
        }
        assertEquals(ReleaseResult.RateLimited(now), latest())
    }

    @Test
    fun `other errors are a broken answer`() {
        listOf(403, 500, 503).forEach { status ->
            gitHub.on(LATEST) { it.answer(status, "<html>Unicorn</html>") }
            assertTrue("$status", latest() is ReleaseResult.BrokenAnswer)
        }
    }

    @Test
    fun `unreadable answers are broken`() {
        listOf("", "{", "[]", "<html></html>", """{"message":"hi"}""", releaseJson(assets = """{"name":1}""")).forEach(::assertBroken)
    }

    @Test
    fun `endless answer is broken`() {
        assertBroken(releaseJson(body = "\"" + "x".repeat(3_000_000) + "\""))
    }

    @Test
    fun `newer release without a usable app file is broken`() {
        assertBroken(releaseJson(assets = ""))
        assertBroken(releaseJson(assets = assetJson(name = "gym-tracker-1.1.0.apk")))
        assertBroken(releaseJson(assets = assetJson(name = "gym-tracker-1.2.0.apk.txt")))
        assertBroken(releaseJson(assets = assetJson(state = "starter")))
        assertBroken(releaseJson(assets = assetJson(size = "0")))
    }

    @Test
    fun `newer release without a sha-256 digest is broken`() {
        listOf("null", "\"\"", "\"sha512:$DIGEST\"", "\"sha256:abc\"", "\"$DIGEST\"", "\"sha256:${DIGEST}00\"").forEach {
            assertBroken(releaseJson(assets = assetJson(digest = it)))
        }
    }

    @Test
    fun `digest is normalised to lower case`() {
        answerWith(releaseJson(assets = assetJson(digest = "\"sha256:${DIGEST.uppercase()}\"")))
        assertEquals(DIGEST, (latest() as ReleaseResult.Available).release.sha256)
    }

    @Test
    fun `app file on a foreign or unencrypted address is broken`() {
        listOf(
            "https://evil.example/gym-tracker-1.2.0.apk",
            "http://github.com/gym-tracker-1.2.0.apk",
            "https://github.com.evil.example/a.apk",
            "https://github.com@evil.example/a.apk",
            "https://user:pw@github.com/a.apk",
            "https://github.com:8443/a.apk",
            "https://raw.githubusercontent.com/a.apk",
            "ftp://github.com/a.apk",
            "file:///data/a.apk",
            "kein link",
        ).forEach { assertBroken(releaseJson(assets = assetJson(url = it))) }
    }

    @Test
    fun `redirect inside github is followed`() {
        val renamed = "https://api.github.com/repositories/42/releases/latest"
        gitHub.on(LATEST) { it.answer(301, "", "Location" to renamed) }
        gitHub.on(renamed) { it.answer(200, releaseJson()) }
        assertEquals(ReleaseResult.Available(release, null), latest())
        assertEquals("gym-tracker", gitHub.requestsTo(renamed).single().headers["user-agent"])
    }

    @Test
    fun `relative redirect stays on the same server`() {
        gitHub.on(LATEST) { it.answer(302, "", "Location" to "/repositories/42/releases/latest") }
        gitHub.on("https://api.github.com/repositories/42/releases/latest") { it.answer(200, releaseJson()) }
        assertEquals(ReleaseResult.Available(release, null), latest())
    }

    @Test
    fun `redirect to a foreign host is refused without contacting it`() {
        listOf("https://evil.example/latest", "http://api.github.com/latest", "//evil.example/latest").forEach { target ->
            gitHub.on(LATEST) { it.answer(302, "", "Location" to target) }
            assertTrue(target, latest() is ReleaseResult.BrokenAnswer)
        }
        assertTrue(gitHub.requests.all { it.url == LATEST })
    }

    @Test
    fun `endless redirects are broken`() {
        gitHub.on(LATEST) { it.answer(302, "", "Location" to LATEST) }
        assertTrue(latest() is ReleaseResult.BrokenAnswer)
        assertTrue("${gitHub.requests.size}", gitHub.requests.size <= 6)
    }

    @Test
    fun `redirect without target is broken`() {
        gitHub.on(LATEST) { it.answer(302) }
        assertTrue(latest() is ReleaseResult.BrokenAnswer)
    }

    @Test
    fun `refused connection means no connection`() {
        gitHub.stop()
        assertEquals(ReleaseResult.NoConnection, latest())
    }

    @Test
    fun `silent server means no connection after the timeout`() {
        val release = CountDownLatch(1)
        gitHub.on(LATEST) { release.await(10, TimeUnit.SECONDS) }
        val result = runBlocking { source(readTimeoutMillis = 200).latest(installed, null) }
        release.countDown()
        assertEquals(ReleaseResult.NoConnection, result)
    }

    @Test
    fun `cancelling does not wait for the timeout`() {
        val release = CountDownLatch(1)
        val reached = CountDownLatch(1)
        gitHub.on(LATEST) { reached.countDown(); release.await(10, TimeUnit.SECONDS) }
        val start = System.nanoTime()
        runBlocking {
            val check = async { source(readTimeoutMillis = 8_000).latest(installed, null) }
            while (reached.count > 0) delay(5)
            check.cancel()
            check.join()
            assertTrue(check.isCancelled)
        }
        val millis = (System.nanoTime() - start) / 1_000_000
        release.countDown()
        assertTrue("$millis ms", millis < 4_000)
    }
}
