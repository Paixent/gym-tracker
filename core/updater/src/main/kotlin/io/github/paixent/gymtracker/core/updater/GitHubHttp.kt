package io.github.paixent.gymtracker.core.updater

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URISyntaxException
import java.net.URL

internal fun interface Connector {
    fun open(url: URL): HttpURLConnection
}

internal class UntrustedAddressException(address: String) : IOException("Adresse gehört nicht zu GitHub: $address")

internal class TooManyRedirectsException : IOException("Zu viele Weiterleitungen")

private val TRUSTED_HOSTS = setOf(
    "api.github.com",
    "github.com",
    "objects.githubusercontent.com",
    "release-assets.githubusercontent.com",
)

/** Nur verschlüsselte Adressen von GitHub. Alles andere wirft [UntrustedAddressException]. */
internal fun trustedAddress(address: String, base: URI? = null): URI {
    val uri = try {
        URI(address).let { base?.resolve(it) ?: it }
    } catch (_: URISyntaxException) {
        throw UntrustedAddressException(address)
    }
    val trusted = uri.scheme.equals("https", ignoreCase = true) &&
        uri.host?.lowercase() in TRUSTED_HOSTS &&
        uri.port in setOf(-1, 443) &&
        uri.rawUserInfo == null
    return if (trusted) uri else throw UntrustedAddressException(address)
}

/**
 * Folgt Weiterleitungen selbst, damit jede Zwischenstation geprüft wird, bevor die App sie anspricht.
 */
internal class GitHubHttp(
    private val connector: Connector = Connector { it.openConnection() as HttpURLConnection },
    private val connectTimeoutMillis: Int = 15_000,
    private val readTimeoutMillis: Int = 20_000,
) {
    suspend fun <T> get(url: String, headers: Map<String, String>, read: suspend (HttpURLConnection) -> T): T =
        withContext(Dispatchers.IO) {
            var address = trustedAddress(url)
            repeat(MAX_REDIRECTS + 1) {
                val connection = connector.open(address.toURL())
                // Ein blockierter Lesevorgang endet nur, wenn jemand anderes die Verbindung schließt.
                val closer = launch(start = CoroutineStart.UNDISPATCHED) {
                    try {
                        awaitCancellation()
                    } finally {
                        connection.disconnect()
                    }
                }
                try {
                    connection.instanceFollowRedirects = false
                    connection.useCaches = false
                    connection.connectTimeout = connectTimeoutMillis
                    connection.readTimeout = readTimeoutMillis
                    connection.setRequestProperty("User-Agent", "gym-tracker")
                    headers.forEach(connection::setRequestProperty)
                    if (connection.responseCode !in REDIRECTS) return@withContext read(connection)
                    val target = connection.getHeaderField("Location") ?: throw UntrustedAddressException("")
                    address = trustedAddress(target, base = address)
                } catch (e: IOException) {
                    ensureActive()
                    throw e
                } finally {
                    closer.cancel()
                }
            }
            throw TooManyRedirectsException()
        }

    private companion object {
        const val MAX_REDIRECTS = 5
        val REDIRECTS = setOf(301, 302, 303, 307, 308)
    }
}
