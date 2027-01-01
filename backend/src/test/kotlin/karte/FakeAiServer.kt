package com.sunlightjetrans.kurasecon.medi.karte

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import tools.jackson.module.kotlin.jacksonObjectMapper

/** ChatGPT API の代わりに答える、偽のサーバー。本物の API は呼ばない */
class FakeAiServer : AutoCloseable {
    class Received(val path: String, val key: String?, val type: String, val body: ByteArray) {
        val text get() = String(body, Charsets.ISO_8859_1)
        val json get() = jacksonObjectMapper().readTree(body)
    }

    val received = CopyOnWriteArrayList<Received>()
    @Volatile var status: (String) -> Int = { 200 }
    @Volatile var delay = 0L
    /** 見出しを返してから、本文を返すまでの時間 */
    @Volatile var bodyDelay = 0L
    @Volatile var answer: (String) -> String = { "{}" }

    private val threads = Executors.newCachedThreadPool()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        executor = threads
        createContext("/") { exchange ->
            val path = exchange.requestURI.path
            received += Received(path, exchange.requestHeaders.getFirst("Authorization"), exchange.requestHeaders.getFirst("Content-Type"), exchange.requestBody.readAllBytes())
            Thread.sleep(delay)
            val body = answer(path).toByteArray()
            runCatching {
                exchange.sendResponseHeaders(status(path), body.size.toLong())
                exchange.responseBody.flush()
                Thread.sleep(bodyDelay)
                exchange.responseBody.use { it.write(body) }
            }
        }
        start()
    }

    fun assistant(simulated: SimulatedAiAssistant, timeout: Duration = Duration.ofSeconds(10)) =
        OpenAiAssistant(OpenAiSettings(KEY, "fake-transcribe", "fake-model", "http://127.0.0.1:${server.address.port}", timeout), simulated)

    override fun close() {
        server.stop(0)
        threads.shutdownNow()
    }

    companion object {
        const val KEY = "fake-key-for-test"

        fun answers(content: Any, status: String = "completed", type: String = "output_text"): String = jacksonObjectMapper().let { json ->
            val part = mapOf("type" to type, "text" to json.writeValueAsString(content))
            json.writeValueAsString(mapOf("status" to status, "output" to listOf(mapOf("type" to "reasoning"), mapOf("type" to "message", "content" to listOf(part)))))
        }

        fun photoAnswer(vararg lines: String, unreadable: Boolean = false) = answers(mapOf("lines" to lines.toList(), "hasUnreadableText" to unreadable))
    }
}
