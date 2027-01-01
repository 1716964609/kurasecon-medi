package com.sunlightjetrans.kurasecon.medi.karte

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import com.sunlightjetrans.kurasecon.medi.karte.FakeAiServer.Companion.KEY
import io.ktor.server.config.MapApplicationConfig
import java.time.Duration
import java.time.LocalDate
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

/** 偽のサーバーで確かめる。本物の API は呼ばない。話した内容も写真も、すべて架空のもの */
class OpenAiAssistantTest {
    private val server = FakeAiServer()
    private val received get() = server.received
    private val simulated = SimulatedAiAssistant()

    private fun assistant(timeout: Duration = Duration.ofSeconds(10)) = server.assistant(simulated, timeout)
    private fun answers(content: Any, status: String = "completed", type: String = "output_text") = FakeAiServer.answers(content, status, type)
    private fun photoAnswer(vararg lines: String, unreadable: Boolean = false) = FakeAiServer.photoAnswer(*lines, unreadable = unreadable)
    private fun OpenAiAssistant.read(type: String = "image/jpeg") = readPhoto("架空の写真".toByteArray(), type)

    @AfterTest
    fun stop() = server.close()

    @Test
    fun `UC-100 鍵がなければ代わりの実装を使い、鍵があればモデルの名前も求める`() {
        fun choose(vararg settings: Pair<String, String>) = chooseAiAssistant(MapApplicationConfig(*settings), simulated)
        assertSame<AiAssistant>(simulated, choose())
        assertSame<AiAssistant>(simulated, choose("ai.apiKey" to "", "ai.model" to "fake-model"))
        val complete = arrayOf("ai.apiKey" to KEY, "ai.transcriptionModel" to "fake-transcribe", "ai.model" to "fake-model")
        assertIs<OpenAiAssistant>(choose(*complete))
        for (missing in complete.drop(1)) {
            val error = assertFailsWith<IllegalStateException> { choose(*(complete.toList() - missing).toTypedArray()) }
            assertFalse(KEY in error.message!!)
        }
    }

    @Test
    fun `UC-100 NFR-062 写真と決まった指示だけを送り、保存しないように頼み、読めた文字を返す`() {
        server.answer = { photoAnswer("架空止痛片", " 成分：架空酚 0.3g ", "") }
        assertEquals(PhotoText(ForeignMedicineReadingResult.読めた, listOf("架空止痛片", "成分：架空酚 0.3g")), assistant().read())
        val request = received.single()
        assertEquals("/v1/responses" to "Bearer $KEY", request.path to request.key)
        val body = request.json
        assertEquals(setOf("model", "store", "max_output_tokens", "reasoning", "instructions", "input", "text"), body.propertyNames().toSet())
        assertEquals("fake-model" to false, body["model"].asString() to body["store"].asBoolean())
        assertEquals("low", body["reasoning"]["effort"].asString())
        val content = body["input"].single()["content"].single()
        assertEquals("input_image", content["type"].asString())
        assertTrue(content["image_url"].asString().startsWith("data:image/jpeg;base64,"))
        assertContains(body["instructions"].asString(), "推測で補わない")
    }

    @Test
    fun `UC-100 A1 一部だけ読めたとき、読めないとき、断られたとき、扱えない形式のときを分ける`() {
        val assistant = assistant()
        server.answer = { photoAnswer("架空止痛片", unreadable = true) }
        assertEquals(PhotoText(ForeignMedicineReadingResult.一部だけ読めた, listOf("架空止痛片")), assistant.read())
        val unreadable = PhotoText(ForeignMedicineReadingResult.読めない, emptyList())
        val photo = mapOf("lines" to listOf("途中"), "hasUnreadableText" to false)
        for (bad in listOf(photoAnswer(unreadable = true), answers(photo, status = "incomplete"), answers(photo, type = "refusal"), answers(mapOf("lines" to listOf("足りない"))), "{}", "壊れた答え")) {
            server.answer = { bad }
            assertEquals(unreadable, assistant.read())
        }
        val before = received.size
        assertEquals(unreadable, assistant.read("image/tiff"))
        assertEquals(before, received.size, "扱えない形式は送らない")
    }

    @Test
    fun `UC-032 A1 区切って届いた録音を、一つのファイルにつなげて文字にする`() {
        server.answer = { """{"text":" 架空ののどの痛みです。 ","languages":[]}""" }
        val header = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte())
        assertEquals("架空ののどの痛みです。", assistant().transcribe(AiDraftKind.診察SOAP, listOf(header + "part1".toByteArray(), "part2".toByteArray())))
        val request = received.single()
        assertEquals("/v1/audio/transcriptions", request.path)
        assertTrue(request.type.startsWith("multipart/form-data; boundary="))
        assertContains(request.text, "part1part2")
        assertContains(request.text, "filename=\"recording.webm\"")
        assertContains(request.text, "fake-transcribe")
        assertEquals("", assistant().transcribe(AiDraftKind.診察SOAP, listOf("見出しのない区切り".toByteArray())))
        assertEquals(1, received.size, "先頭の区切りがない録音は送らない")
    }

    @Test
    fun `UC-032 文字起こしから下書きを作り、話していない数値はバイタルサインにしない`() {
        fun vital(name: String, value: String) = mapOf("name" to name, "value" to value)
        server.answer = { answers(mapOf("draft" to "S: 架空の熱\nO: 体温 38.2\nA: （発言なし）\nP: （発言なし）", "vitals" to listOf(vital("体温", "38.2"), vital("脈拍", "80"), vital("身長", "38.2")))) }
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
    fun `UC-032 UC-100 失敗、時間切れ、つながらないときは、応答がなかったと知らせる`() {
        val audio = listOf("ID3 架空".toByteArray())
        fun fails(assistant: OpenAiAssistant) {
            assertFailsWith<AiUnavailableException> { assistant.read() }
            assertFailsWith<AiUnavailableException> { assistant.transcribe(AiDraftKind.IC, audio) }
            assertFailsWith<AiUnavailableException> { assistant.draftFromSpeech(AiDraftKind.IC, "架空の説明") }
        }
        for (code in listOf(401, 429, 500)) {
            server.status = { code }
            fails(assistant())
        }
        server.status = { 200 }
        server.delay = 600
        fails(assistant(Duration.ofMillis(100)))
        server.delay = 0
        server.bodyDelay = 600
        fails(assistant(Duration.ofMillis(300)))
        server.close()
        fails(assistant())
    }

    @Test
    fun `UC-032 つなぎ直した録音は、全部のファイルを合わせて 1 回分の時間で終える`() {
        server.answer = { """{"text":"架空"}""" }
        server.delay = 400
        assertFailsWith<AiUnavailableException> { assistant(Duration.ofMillis(700)).transcribe(AiDraftKind.IC, List(3) { "ID3 架空".toByteArray() }) }
    }

    @Test
    fun `UC-032 1 回の呼び出しは 12 秒で時間切れにする`() {
        assertEquals(Duration.ofSeconds(12), OpenAiSettings("", "", "").timeout)
    }

    @Test
    fun `NFR-062 鍵、送った内容、返ってきた内容をログに出さない`() {
        val logger = LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME) as Logger
        val lines = ListAppender<ILoggingEvent>().apply { start() }
        logger.addAppender(lines)
        try {
            val assistant = assistant()
            server.answer = { "秘密の答え $KEY" }
            assistant.read()
            server.status = { 401 }
            assertFailsWith<AiUnavailableException> { assistant.read() }
            assertFailsWith<AiUnavailableException> { assistant.draftFromSpeech(AiDraftKind.IC, "秘密の話") }
        } finally {
            logger.detachAppender(lines)
        }
        val logged = lines.list.map { it.formattedMessage + it.throwableProxy?.message.orEmpty() }
        assertTrue(logged.any { "状態=401" in it })
        assertTrue(logged.none { KEY in it || "秘密" in it || "架空の写真" in it })
    }
}
