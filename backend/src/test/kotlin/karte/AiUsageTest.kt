package com.sunlightjetrans.kurasecon.medi.karte

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.TestApp
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import io.ktor.server.config.MapApplicationConfig
import java.time.Duration
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.slf4j.LoggerFactory
import tools.jackson.databind.JsonNode

/** 本物の AI の回数と、見本への切り替え（インフラ計画 9.1）。偽のサーバーで確かめ、本物の API は呼ばない */
class AiUsageTest : KuraseconTest() {
    private val server = FakeAiServer()
    private val audio = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte())
    private val sampleSpeech = "昨日から、のどが痛くて、咳が出ます。体温は37.4、血圧は128の76、脈拍は82です。所見は、のどが赤く、胸の音はきれいです。" +
        "評価は、かぜと考えます。計画は、のどの薬を出して、三日後に様子を見る予定です。"

    @AfterTest
    fun stop() = server.close()

    /** 鍵のあるサーバーと同じにする */
    private fun useReal(timeout: Duration = Duration.ofSeconds(10)) {
        server.answer = { path ->
            if ("transcriptions" in path) """{"text":"架空ののどの痛みです。"}"""
            else if ("input_image" in server.received.last { it.path == path }.text) FakeAiServer.photoAnswer("架空止痛片")
            else FakeAiServer.answers(mapOf("draft" to "S: 本物の下書き", "vitals" to emptyList<Any>()))
        }
        TestApp.koin.get<AiDesk>().assistant = server.assistant(TestApp.koin.get(), timeout)
    }

    private fun visitor() = UUID.randomUUID().toString()
    private fun User.photo(type: String = "image/jpeg") = upload("架空の写真".toByteArray(), type).second.text("key")!!
    private fun User.read(key: String, visitor: String? = visitorId) = also { it.visitorId = visitor }.mutate("readForeignMedicine", "storageKey" to key, select = "result lines madeBy").text("madeBy")
    private fun User.recording(size: Int = 100) = upload(audio + ByteArray(size), "audio/webm").second.text("key")!!
    private fun User.draft(patient: Long, kind: String = "診察SOAP", keys: List<String> = listOf(recording())): JsonNode =
        mutate("draftFromRecording", "patientId" to patient, "kind" to kind, "recordingKeys" to keys, select = "draft { id draft transcript } madeBy")
    private fun User.remaining() = query("aiRemaining", select = "function remaining").rows.associate { it.text("function")!! to it.text("remaining")?.toInt() }

    @Test
    fun `UC-100 同じブラウザの 6 回目は外に送らず見本で答え、別のブラウザなら本物で答える`() {
        useReal()
        val user = clinic().admin
        val key = user.photo()
        val (first, second) = visitor() to visitor()
        repeat(5) { assertEquals("本物", user.read(key, first)) }
        assertEquals("上限で見本", user.read(key, first))
        assertEquals("上限で見本", user.read(key, first.uppercase()), "大文字で書いても、同じブラウザとする")
        assertEquals(5, server.received.size)
        assertEquals("本物", user.read(key, second))
        assertEquals(4, user.remaining()["薬の写真"])
    }

    @Test
    fun `UC-100 NFR-022 ブラウザの番号をログに出さない`() {
        useReal()
        server.status = { 500 }
        val user = clinic().admin
        val key = user.photo()
        val logger = LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME) as Logger
        val lines = ListAppender<ILoggingEvent>().apply { start() }
        val (good, bad) = visitor() to "形の違う番号"
        logger.addAppender(lines)
        try {
            for (visitor in listOf(good, bad)) user.read(key, visitor)
        } finally {
            logger.detachAppender(lines)
        }
        val logged = lines.list.map { it.formattedMessage }
        assertTrue(logged.any { "状態=500" in it })
        assertTrue(logged.none { good in it || bad in it })
    }

    @Test
    fun `UC-100 番号がないときと、UUID の形でないときは、職員の番号で数える`() {
        useReal()
        val clinic = clinic()
        val key = clinic.admin.photo()
        val colleague = clinic.staff()
        for (visitor in listOf(null, "x", "架空", "1".repeat(300), null)) assertEquals("本物", clinic.admin.read(key, visitor))
        assertEquals("上限で見本", clinic.admin.read(key, null))
        assertEquals("本物", colleague.read(key, null))
    }

    @Test
    fun `UC-100 医療機関をまたいで 50 回使うと、だれでも見本になる`() {
        useReal()
        val clinics = listOf(clinic(), clinic("別の架空病院"))
        val keys = clinics.map { it.admin.photo() }
        repeat(50) { assertEquals("本物", clinics[it % 2].admin.read(keys[it % 2], visitor()), "${it + 1} 回目") }
        for (i in 0..1) assertEquals("上限で見本", clinics[i].admin.read(keys[i], visitor()))
        assertEquals(50, server.received.size)
        assertEquals(mapOf<String, Int?>("音声から記録" to 5, "薬の写真" to 0, "手引き" to 5), clinics[0].admin.remaining())
    }

    @Test
    fun `UC-032 録音は 2 回呼んでも 1 回と数え、使い切っても写真と手引きの回数は減らない`() {
        useReal()
        val clinic = clinic()
        val user = clinic.admin.apply { visitorId = visitor() }
        val patient = clinic.patient()
        val draft = user.draft(patient)
        assertEquals("S: 本物の下書き" to "本物", draft["draft"].text("draft") to draft.text("madeBy"))
        assertEquals(2, server.received.size)
        assertEquals(mapOf<String, Int?>("音声から記録" to 4, "薬の写真" to 5, "手引き" to 5), user.remaining())
        repeat(4) { user.draft(patient) }
        val sample = user.draft(patient)
        assertEquals(sampleSpeech to "上限で見本", sample["draft"].text("transcript") to sample.text("madeBy"))
        assertEquals(mapOf<String, Int?>("音声から記録" to 0, "薬の写真" to 5, "手引き" to 5), user.remaining())
        assertEquals("本物", user.read(user.photo()))
        assertTrue(user.mutate("startGuideAi").asBoolean())
        assertEquals(listOf<String?>("上限で見本") + List(5) { "本物" }, user.query("aiDrafts", "patientId" to patient, select = "madeBy").texts("madeBy"), "作ったものは、表に残る")
    }

    @Test
    fun `UC-100 朝 5 時に日が変わり、前の日の数は消える`() {
        useReal()
        val user = clinic().admin.apply { visitorId = visitor() }
        val key = user.photo()
        at("2026-06-15T23:59")
        repeat(5) { user.read(key) }
        at("2026-06-16T04:59")
        assertEquals("上限で見本", user.read(key))
        at("2026-06-16T05:00")
        assertEquals(5, user.remaining()["薬の写真"])
        assertEquals("本物", user.read(key))
        assertEquals(1, TestApp.execute(user.institutionId, "DELETE FROM ai_usage"), "前の日の行は残っていない")
    }

    @Test
    fun `UC-032 UC-100 外が 429、500、時間切れのときは見本で答え、1 回と数える`() {
        useReal(Duration.ofMillis(300))
        val clinic = clinic()
        val user = clinic.admin.apply { visitorId = visitor() }
        val patient = clinic.patient()
        val key = user.photo()
        for (code in listOf(429, 500)) {
            server.status = { code }
            assertEquals("応答なしで見本", user.read(key))
        }
        server.status = { 200 }
        server.delay = 800
        assertEquals("応答なしで見本", user.read(key))
        assertEquals(2, user.remaining()["薬の写真"])

        server.delay = 0
        server.status = { if ("transcriptions" in it) 200 else 500 }
        val draft = user.draft(patient)
        assertEquals(sampleSpeech to "応答なしで見本", draft["draft"].text("transcript") to draft.text("madeBy"), "文字起こしの後で失敗しても、全体を見本にする")
        assertEquals(4, user.remaining()["音声から記録"])
    }

    @Test
    fun `UC-032 言葉のない録音は見本にせず断り、操作が取り消されても数は残る`() {
        useReal()
        server.answer = { """{"text":""}""" }
        val clinic = clinic()
        val user = clinic.admin.apply { visitorId = visitor() }
        val patient = clinic.patient()
        val refusal = user.refused("draftFromRecording", "patientId" to patient, "kind" to "IC", "recordingKeys" to listOf(user.recording()), select = "madeBy")
        assertEquals(listOf("録音から言葉を聞き取れませんでした"), refusal.reasons)
        assertEquals(4, user.remaining()["音声から記録"])
    }

    @Test
    fun `UC-100 同じ人が同時に 10 回呼んでも、本物は 5 回まで`() {
        useReal()
        server.delay = 200
        val user = clinic().admin.apply { visitorId = visitor() }
        val key = user.photo()
        val threads = Executors.newFixedThreadPool(10)
        val sources = try {
            threads.invokeAll(List(10) { Callable { user.read(key) } }).map { it.get() }
        } finally {
            threads.shutdown()
        }
        assertEquals(mapOf<String?, Int>("本物" to 5, "上限で見本" to 5), sources.groupingBy { it }.eachCount())
        assertEquals(5, server.received.size)
    }

    @Test
    fun `UC-032 1 MB を超える録音は送らず、数えずに断り、見本になるときは調べない`() {
        useReal()
        val clinic = clinic()
        val user = clinic.admin.apply { visitorId = visitor() }
        val patient = clinic.patient()
        val long = List(11) { user.recording(99_000) }
        val arguments = arrayOf("patientId" to patient, "kind" to "診察SOAP", "recordingKeys" to long)
        assertContains(user.refused("draftFromRecording", *arguments, select = "madeBy").reasons, "録音は 1 分までです。短く録り直してください")
        assertEquals(0 to 5, server.received.size to user.remaining()["音声から記録"])
        repeat(5) { user.draft(patient) }
        assertEquals("上限で見本", user.draft(patient, keys = long).text("madeBy"))
    }

    @Test
    fun `UC-032 UC-100 送っても読めない形式は、送らず、数えない`() {
        useReal()
        val clinic = clinic()
        val user = clinic.admin.apply { visitorId = visitor() }
        assertEquals(null, user.read(user.photo("image/tiff")))
        val noHeader = user.upload(ByteArray(100), "audio/webm").second.text("key")
        user.refused("draftFromRecording", "patientId" to clinic.patient(), "kind" to "IC", "recordingKeys" to listOf(noHeader), select = "madeBy")
        assertEquals(0, server.received.size)
        assertEquals(List<Int?>(3) { 5 }, user.remaining().values.toList())
    }

    @Test
    fun `UC-032 鍵がないときは残りの回数を示さず、下書きは見本になる`() {
        val clinic = clinic()
        assertEquals(mapOf<String, Int?>("音声から記録" to null, "薬の写真" to null, "手引き" to null), clinic.staff().remaining())
        val patient = clinic.patient()
        repeat(6) { assertEquals("見本", clinic.admin.draft(patient).text("madeBy")) }
        assertEquals("見本", clinic.admin.read(clinic.admin.photo()))
        assertEquals("UNAUTHENTICATED", guest.refusedQuery("aiRemaining", select = "remaining").code)
    }

    @Test
    fun `UC-033 鍵があっても、サマリーは外に送らず見本で作る`() {
        useReal()
        val clinic = clinic()
        val patient = clinic.patient()
        val stay = clinic.admit(patient, clinic.doctor(), "2026-06-10")
        val type = clinic.admin.query("clinicalDocumentTypes", select = "id name").rows.first { it.text("name") == "看護" }.recordId
        val record = mapOf("clinicalDocumentTypeId" to type, "content" to "架空の経過", "performedAt" to "2026-06-13T10:00:00+09:00")
        clinic.admin.mutate("addInpatientRecord", "hospitalizationId" to stay, "input" to record, select = "record { id }")
        val summary = clinic.admin.mutate("draftSummary", "patientId" to patient, "kind" to "看護サマリー", "from" to "2026-06-12", "to" to "2026-06-14", select = "madeBy")
        assertEquals("見本" to 0, summary.text("madeBy") to server.received.size)
    }

    @Test
    fun `UC-032 手引きは、鍵のないサーバーでも数え、6 回目は使えない`() {
        val user = clinic().staff().apply { visitorId = visitor() }
        assertEquals(List(5) { true } + false, List(6) { user.mutate("startGuideAi").asBoolean() })
        user.visitorId = visitor()
        assertTrue(user.mutate("startGuideAi").asBoolean())
        assertEquals("UNAUTHENTICATED", guest.refused("startGuideAi").code)
    }

    @Test
    fun `UC-032 代わりの実装は、本物の録音に、記録の種類ごとに決まった架空の発言を返す`() {
        val clinic: Clinic = clinic()
        val patient = clinic.patient()
        val soap = clinic.admin.draft(patient, keys = List(3) { clinic.admin.recording() })["draft"]
        assertEquals(sampleSpeech, soap.text("transcript"), "区切りの数だけ繰り返さない")
        assertEquals(
            "S: 昨日から、のどが痛くて、咳が出ます。\nO: 体温は37.4、血圧は128の76、脈拍は82です。所見は、のどが赤く、胸の音はきれいです。\n" +
                "A: 評価は、かぜと考えます。\nP: 計画は、のどの薬を出して、三日後に様子を見る予定です。",
            soap.text("draft"),
        )
        for (kind in listOf("看護記録", "リハビリ記録")) {
            val draft = clinic.admin.draft(patient, kind)["draft"].text("draft")!!
            assertEquals(listOf("S", "O", "A", "P"), draft.lines().map { it.substringBefore(":") })
            assertTrue("（発言なし）" !in draft, draft)
        }
        assertContains(clinic.admin.draft(patient, "IC")["draft"].text("draft")!!, "薬で様子を見る方法を選びました。")
    }

    @Test
    fun `UC-032 上限は、渡さなければ全体 50 回と一人 5 回になり、正しくない値では起動しない`() {
        fun limits(vararg settings: Pair<String, String>) = aiLimits(MapApplicationConfig(*settings)).let { it.total to it.perVisitor }
        assertEquals(50 to 5, limits())
        assertEquals(50 to 5, limits("ai.dailyLimit" to "", "ai.dailyLimitPerVisitor" to ""))
        assertEquals(20 to 2, limits("ai.dailyLimit" to "20", "ai.dailyLimitPerVisitor" to "2"))
        for (bad in listOf("0", "-1", "五")) assertFailsWith<IllegalStateException> { limits("ai.dailyLimitPerVisitor" to bad) }
    }
}
