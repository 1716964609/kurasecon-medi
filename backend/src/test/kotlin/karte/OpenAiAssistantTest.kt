package com.sunlightjetrans.kurasecon.medi.karte

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import com.sun.net.httpserver.HttpServer
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.BusinessException
import com.sunlightjetrans.kurasecon.medi.common.JST
import io.ktor.server.config.MapApplicationConfig
import java.net.InetSocketAddress
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.slf4j.LoggerFactory
import tools.jackson.module.kotlin.jacksonObjectMapper

/** 偽のサーバーで確かめる。本物の API は呼ばない。話した内容も写真も、すべて架空のもの */
class OpenAiAssistantTest {
    private class Received(val path: String, val key: String?, val type: String, val body: ByteArray) {
        val text get() = String(body, Charsets.ISO_8859_1)
        val json get() = jacksonObjectMapper().readTree(body)
    }

    private val received = CopyOnWriteArrayList<Received>()
    private var status = 200
    private var delay = 0L
    private var answer: (String) -> String = { "{}" }
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { exchange ->
            received += Received(exchange.requestURI.path, exchange.requestHeaders.getFirst("Authorization"), exchange.requestHeaders.getFirst("Content-Type"), exchange.requestBody.readAllBytes())
            Thread.sleep(delay)
            val body = answer(exchange.requestURI.path).toByteArray()
            runCatching {
                exchange.sendResponseHeaders(status, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
        }
        start()
    }

    private val simulated = SimulatedAiAssistant()

    private fun assistant(limit: Int = 100, timeout: Duration = Duration.ofSeconds(10)) =
        OpenAiAssistant(OpenAiSettings(KEY, "fake-transcribe", "fake-model", limit, "http://127.0.0.1:${server.address.port}", timeout), simulated)

    private fun answers(content: Any, status: String = "completed", type: String = "output_text") = jacksonObjectMapper().let { json ->
        val part = mapOf("type" to type, "text" to json.writeValueAsString(content))
        json.writeValueAsString(mapOf("status" to status, "output" to listOf(mapOf("type" to "reasoning"), mapOf("type" to "message", "content" to listOf(part)))))
    }

    private fun photoAnswer(vararg lines: String, unreadable: Boolean = false) = answers(mapOf("lines" to lines.toList(), "hasUnreadableText" to unreadable))
    private fun OpenAiAssistant.read(type: String = "image/jpeg") = readPhoto("架空の写真".toByteArray(), type)

    @AfterTest
    fun stop() {
        server.stop(0)
        AppClock.clock = Clock.system(JST)
    }

    @Test
    fun `UC-100 鍵がなければ代わりの実装を使い、鍵があればモデルと上限も求める`() {
        fun choose(vararg settings: Pair<String, String>) = chooseAiAssistant(MapApplicationConfig(*settings), simulated)
        assertSame<AiAssistant>(simulated, choose())
        assertSame<AiAssistant>(simulated, choose("ai.apiKey" to "", "ai.model" to "fake-model"))
        val complete = arrayOf("ai.apiKey" to KEY, "ai.transcriptionModel" to "fake-transcribe", "ai.model" to "fake-model", "ai.dailyLimit" to "10")
        assertIs<OpenAiAssistant>(choose(*complete))
        for (missing in complete.drop(1)) {
            val error = assertFailsWith<IllegalStateException> { choose(*(complete.toList() - missing).toTypedArray()) }
            assertFalse(KEY in error.message!!)
        }
        assertFailsWith<IllegalStateException> { choose(*complete.dropLast(1).toTypedArray(), "ai.dailyLimit" to "0") }
    }

    @Test
    fun `UC-100 NFR-062 写真と決まった指示だけを送り、保存しないように頼み、読めた文字を返す`() {
        answer = { photoAnswer("架空止痛片", " 成分：架空酚 0.3g ", "") }
        assertEquals(PhotoText(ForeignMedicineReadingResult.読めた, listOf("架空止痛片", "成分：架空酚 0.3g")), assistant().read())
        val request = received.single()
        assertEquals("/v1/responses" to "Bearer $KEY", request.path to request.key)
        val body = request.json
        assertEquals(setOf("model", "store", "max_output_tokens", "instructions", "input", "text"), body.propertyNames().toSet())
        assertEquals("fake-model" to false, body["model"].asString() to body["store"].asBoolean())
        val content = body["input"].single()["content"].single()
        assertEquals("input_image", content["type"].asString())
        assertTrue(content["image_url"].asString().startsWith("data:image/jpeg;base64,"))
        assertContains(body["instructions"].asString(), "推測で補わない")
    }

    @Test
    fun `UC-100 A1 一部だけ読めたとき、読めないとき、断られたとき、扱えない形式のときを分ける`() {
        val assistant = assistant()
        answer = { photoAnswer("架空止痛片", unreadable = true) }
        assertEquals(PhotoText(ForeignMedicineReadingResult.一部だけ読めた, listOf("架空止痛片")), assistant.read())
        val unreadable = PhotoText(ForeignMedicineReadingResult.読めない, emptyList())
        val photo = mapOf("lines" to listOf("途中"), "hasUnreadableText" to false)
        for (bad in listOf(photoAnswer(unreadable = true), answers(photo, status = "incomplete"), answers(photo, type = "refusal"), answers(mapOf("lines" to listOf("足りない"))), "{}", "壊れた答え")) {
            answer = { bad }
            assertEquals(unreadable, assistant.read())
        }
        val before = received.size
        assertEquals(unreadable, assistant.read("image/tiff"))
        assertEquals(before, received.size, "扱えない形式は送らない")
    }

    @Test
    fun `UC-032 A1 区切って届いた録音を、一つのファイルにつなげて文字にする`() {
        answer = { """{"text":" 架空ののどの痛みです。 ","languages":[]}""" }
        val header = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte())
        assertEquals("架空ののどの痛みです。", assistant().transcribe(listOf(header + "part1".toByteArray(), "part2".toByteArray())))
        val request = received.single()
        assertEquals("/v1/audio/transcriptions", request.path)
        assertTrue(request.type.startsWith("multipart/form-data; boundary="))
        assertContains(request.text, "part1part2")
        assertContains(request.text, "filename=\"recording.webm\"")
        assertContains(request.text, "fake-transcribe")
        assertEquals("", assistant().transcribe(listOf("見出しのない区切り".toByteArray())))
        assertEquals(1, received.size, "先頭の区切りがない録音は送らない")
    }

    @Test
    fun `UC-032 文字起こしから下書きを作り、話していない数値はバイタルサインにしない`() {
        fun vital(name: String, value: String) = mapOf("name" to name, "value" to value)
        answer = { answers(mapOf("draft" to "S: 架空の熱\nO: 体温 38.2\nA: （発言なし）\nP: （発言なし）", "vitals" to listOf(vital("体温", "38.2"), vital("脈拍", "80"), vital("身長", "38.2")))) }
        val speech = assistant().draftFromSpeech(AiDraftKind.診察SOAP, "熱があります。体温は３８.２です。")
        assertEquals(listOf(HeardVital("体温", "38.2")), speech.vitals)
        assertTrue(speech.draft.startsWith("S: 架空の熱"))
        assertEquals("熱があります。体温は３８.２です。", received.single().json["input"].single()["content"].single()["text"].asString())
    }

    @Test
    fun `UC-033 NFR-062 サマリーは診療録の文を外に送らずに作る`() {
        val records = listOf(LocalDate.of(2026, 6, 1) to "架空の経過")
        assertEquals(simulated.summarize(AiDraftKind.看護サマリー, records), assistant().summarize(AiDraftKind.看護サマリー, records))
        assertEquals(0, received.size)
    }

    @Test
    fun `UC-032 UC-100 失敗と時間切れは、代わりの実装で読めないときと同じ文で知らせる`() {
        val audio = listOf("ID3 架空".toByteArray())
        fun fails(assistant: OpenAiAssistant) {
            assertEquals(ForeignMedicineReadingResult.読めない, assistant.read().result)
            assertEquals("", assistant.transcribe(audio))
            assertEquals(listOf(NOT_HEARD), assertFailsWith<BusinessException> { assistant.draftFromSpeech(AiDraftKind.IC, "架空の説明") }.reasons)
        }
        status = 500
        fails(assistant())
        status = 200
        delay = 600
        fails(assistant(timeout = Duration.ofMillis(100)))
        server.stop(0)
        fails(assistant())
    }

    @Test
    fun `UC-100 1 日の上限を超えたら送らずに断り、次の日はまた使える`() {
        fun day(date: String) { AppClock.clock = Clock.fixed(Instant.parse("${date}T03:00:00Z"), JST) }
        day("2026-06-15")
        answer = { photoAnswer("架空止痛片") }
        val assistant = assistant(limit = 2)
        repeat(2) { assistant.read() }
        assertContains(assertFailsWith<BusinessException> { assistant.read() }.reasons.single(), "上限に達しました")
        assertEquals(2, received.size)
        day("2026-06-16")
        assertEquals(ForeignMedicineReadingResult.読めた, assistant.read().result)
    }

    @Test
    fun `NFR-062 鍵、送った内容、返ってきた内容をログに出さない`() {
        val logger = LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME) as Logger
        val lines = ListAppender<ILoggingEvent>().apply { start() }
        logger.addAppender(lines)
        try {
            val assistant = assistant()
            answer = { "秘密の答え $KEY" }
            assistant.read()
            status = 401
            assistant.read()
            assertFailsWith<BusinessException> { assistant.draftFromSpeech(AiDraftKind.IC, "秘密の話") }
        } finally {
            logger.detachAppender(lines)
        }
        val logged = lines.list.map { it.formattedMessage + it.throwableProxy?.message.orEmpty() }
        assertTrue(logged.any { "状態=401" in it })
        assertTrue(logged.none { KEY in it || "秘密" in it || "架空の写真" in it })
    }

    private companion object {
        const val KEY = "fake-key-for-test"
    }
}
