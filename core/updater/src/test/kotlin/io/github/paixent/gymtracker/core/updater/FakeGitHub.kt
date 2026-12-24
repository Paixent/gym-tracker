package io.github.paixent.gymtracker.core.updater

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.junit.rules.ExternalResource
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Lokaler Server, der für jede Adresse antwortet: `https://host/pfad` landet bei `http://127.0.0.1/https/host/pfad`.
 * So laufen die Tests mit den echten Adressen und den echten Regeln für erlaubte Server.
 */
class FakeGitHub : ExternalResource() {
    class Request(val url: String, val headers: Map<String, String>)

    val requests = CopyOnWriteArrayList<Request>()
    private val handlers = ConcurrentHashMap<String, (HttpExchange) -> Unit>()
    private lateinit var server: HttpServer
    private lateinit var executor: ExecutorService

    internal val connector = Connector { url ->
        val local = "http://127.0.0.1:${server.address.port}/${url.protocol}/${url.authority}${url.file}"
        URI(local).toURL().openConnection() as HttpURLConnection
    }

    fun on(url: String, handler: (HttpExchange) -> Unit) {
        handlers[url] = handler
    }

    fun requestsTo(url: String) = requests.filter { it.url == url }

    fun stop() = server.stop(0)

    override fun before() {
        executor = Executors.newCachedThreadPool()
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.executor = executor
        server.createContext("/") { exchange ->
            val (scheme, rest) = exchange.requestURI.toString().removePrefix("/").split("/", limit = 2)
            val url = "$scheme://$rest"
            requests += Request(url, exchange.requestHeaders.entries.associate { (k, v) -> k.lowercase() to v.first() })
            exchange.use { handlers[url]?.invoke(it) ?: it.sendResponseHeaders(404, -1) }
        }
        server.start()
    }

    override fun after() {
        server.stop(0)
        executor.shutdownNow()
    }
}

fun HttpExchange.answer(status: Int, body: String = "", vararg headers: Pair<String, String>) =
    answer(status, body.toByteArray(), *headers)

fun HttpExchange.answer(status: Int, body: ByteArray, vararg headers: Pair<String, String>) {
    headers.forEach { (name, value) -> responseHeaders.add(name, value) }
    sendResponseHeaders(status, if (body.isEmpty()) -1 else body.size.toLong())
    if (body.isNotEmpty()) responseBody.write(body)
}
