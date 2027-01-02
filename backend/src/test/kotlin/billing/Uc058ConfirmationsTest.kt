package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.SampleMasters
import com.sunlightjetrans.kurasecon.medi.demo.DemoScore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

/** 加算を自動で付けるとき、前に算定した分と、職員が確かめることの示し方（BR-536、BR-537） */
class Uc058ConfirmationsTest : KuraseconTest() {
    override val masters = SampleMasters.点数表

    private fun name(key: String) = DemoScore.procedures.single { it["code"] == DemoScore.code(key) }.getValue("name").toString()

    @Test
    fun `BR-537 月 1 回の加算は、今月すでに算定していれば自動では付かず、次の月には付く`(): Unit = with(ScoreScene(this, 0, "外来感染", "連携強化")) {
        val patient = patient()
        val (first, again) = name("A000/注11/外来感染対策向上加算") to name("A001/注15/外来感染対策向上加算")
        // 続いている病気があるので、2 回目からは再診になる
        assertTrue(first in consult(patient, "2026-06-15") { disease(patient, "201", isMain = true, from = "2026-06-15") }.charged())
        val second = consult(patient, "2026-06-22")
        assertTrue(name("A001") in second.charged(), "${second.charged()}")
        assertTrue(again !in second.charged(), "初診のときの加算と、同じ月には一緒に取れない")
        assertTrue(second.messages("青").none { again in it } && second.messages("黄").none { again in it }, "取れないものは、知らせもしない")
        val next = consult(patient, "2026-07-06").charged()
        assertTrue(again in next && name("A001/注16") in next, "$next")
        assertTrue(again !in consult(patient, "2026-07-13").charged(), "同じ月の 2 回目")
    }

    @Test
    fun `BR-536 一つの行為に、確かめる加算がいくつもあれば、一つの知らせにまとめる`(): Unit = with(ScoreScene(this)) {
        val view = consult(patient(), "2026-06-15") { perform(it, "D206/1") }
        val told = view.messages("青").filter { "BR-536" in it }
        assertTrue(told.isNotEmpty() && told.all { name("D206/1") in it && it.length <= 500 }, "$told")
        for (key in listOf("D206/注4", "D206/注5", "D206/注10")) assertEquals(1, told.count { name(key) in it }, key)
        assertEquals(emptyList(), view.messages("青").filter { "BR-496" in it && name("D206/注4") in it }, "同じことを、二度は知らせない")
        assertTrue(name("D206/注4") !in view.charged())
    }

    @Test
    fun `BR-540 訪問診療が月に 2 回になると、人数で選ぶ管理料の候補を、項目ごとに並べずに、まとめて知らせる`(): Unit = with(ScoreScene(this, 40, "在医総管１", "支援病１")) {
        val patient = patient()
        val items = (1..5).map { name("C002/1イ（2）${"①②③④⑤"[it - 1]}") }
        val shared = items.reduce { a, b -> a.commonPrefixWith(b) }
        fun told(date: String) = consult(patient, date) { perform(it, "C001/1イ") }.let { view ->
            assertTrue(items.none { it in view.charged() })
            view.messages("青").filter { "「$shared" in it || shared.dropLast(1) in it }
        }
        assertEquals(emptyList(), told("2026-06-15"), "月に 1 回")
        val second = told("2026-06-29")
        assertTrue(second.any { " 5 項目のうち、一つ：" in it } && second.all { it.length <= 500 }, "$second")
        assertEquals(emptyList(), second.filter { message -> items.any { "「$it」" in message } }, "一つずつは並べない")
        assertEquals(emptyList(), told("2026-07-06"), "次の月は、また 1 回目から数える")
    }

    @Test
    fun `UC-064 BR-538 入院中の調剤料は、薬を使う日に 1 日 1 回付き、使わない日には付かない`(): Unit = with(WardScene(this)) {
        val stay = admit(ward("架空の一般", "一般", "一般病棟入院基本料（急性期一般入院料６）"))
        val medicine = clinic.medicine("101")
        prescribe(stay, "2026-06-11", medicine, days = 3)
        prescribe(stay, "2026-06-12", medicine, type = "臨時", days = 1)
        val fee = name("F000/2")
        assertEquals(listOf(false, true, true, true, false), (10..14).map { fee in day(stay, "2026-06-$it").points })
    }

    @Test
    fun `UC-064 BR-539 感染症の病名がある患者だけに、感染症の加算を確かめるよう知らせ、疑いの病名でも知らせる`(): Unit = with(WardScene(this, includesPrices = true)) {
        val ward = ward("架空の一般", "一般", "一般病棟入院基本料（急性期一般入院料６）")
        val (isolation, hiv) = name("A220-2/1") to name("A220/1")
        fun told(stay: Long) = day(stay, "2026-06-10").messages.joinToString("\n").let { all -> listOf(isolation, hiv).filter { it in all } }
        fun ill(code: String, isSuspected: Boolean) = admit(ward).also {
            doctor.mutate("registerPatientDisease", "patientId" to patientOf(it), "input" to mapOf("diseaseCode" to code, "isMain" to true, "scope" to "入院", "startDate" to "2026-06-10", "isSuspected" to isSuspected), select = "disease { id }")
        }
        assertEquals(emptyList(), told(admit(ward)), "感染症の病名がない")
        assertEquals(listOf(isolation), told(ill("J10", isSuspected = false)))
        assertEquals(listOf(isolation), told(ill("J10", isSuspected = true)), "疑似症患者も、初日は対象になる")
        assertEquals(listOf(isolation, hiv), told(ill("B20", isSuspected = false)))
    }

    @Test
    fun `BR-539 同じ日に別の診療科を受診した後の会計では、二つ目の診療科の初診料を確かめるよう知らせる`(): Unit = with(ScoreScene(this)) {
        val patient = patient()
        val second = name("A000/注5")
        fun visit(department: String, hour: Int): JsonNode {
            val doctor = clinic.doctor(input = mapOf("departmentId" to clinic.department(department)))
            val session = clinic.session(patient, doctor, "2026-06-15T$hour:00:00+09:00", "架空の目的$hour")
            doctor.mutate("openOutpatientRecord", "sessionId" to session, select = "session { id }")
            doctor.mutate("saveOutpatientRecord", "sessionId" to session, "input" to mapOf("content" to "架空の診療録"), select = "id")
            doctor.mutate("finishConsultation", "sessionId" to session, select = "session { id }")
            drainQueue()
            return accounting(session)
        }
        assertTrue(visit("内科", 10).messages("青").none { second in it }, "その日の一つ目の診療科")
        val other = visit("架空の外科", 11)
        assertTrue(other.messages("青").any { "「$second」は、自動では算定していません" in it }, "${other.messages("青")}")
        assertTrue(second !in other.charged())
    }
}
