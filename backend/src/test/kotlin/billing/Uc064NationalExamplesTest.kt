package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.SampleMasters
import com.sunlightjetrans.kurasecon.medi.demo.DemoMasters
import com.sunlightjetrans.kurasecon.medi.demo.DemoScore
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

/**
 * 国の資料で答えが決まっている計算の例（入院と DPC）。患者は架空。どの資料のどこかは、docs/national-examples.md にまとめる。
 * 「通知」は保医発 0305 第 6 号（令和 8 年 3 月 5 日）、「問」は疑義解釈 その 2（DPC）
 */
class Uc064NationalExamplesTest : KuraseconTest() {
    override val masters = SampleMasters.点数表

    private fun anesthesia(key: String, minutes: Int) = mapOf("procedureCode" to DemoScore.code("L008/$key"), "minutes" to minutes)

    /** [times] の麻酔を行った日の、麻酔の点数 */
    private fun anesthetized(vararg times: Pair<String, Int>): Int = with(WardScene(this)) {
        val stay = stay()
        treat(stay, "2026-06-11", *times.map { (key, minutes) -> anesthesia(key, minutes) }.toTypedArray())
        day(stay, "2026-06-11").points.getValue(name("L008/${times.first().first}"))
    }

    @Test
    fun `UC-064 BR-528 通知 697 ページ 例 1 伏臥位 150 分と仰臥位 30 分の麻酔は 10,670 点`() = assertEquals(10_670, anesthetized("3ロ" to 150, "5ロ" to 10, "5ロ" to 20))

    @Test
    fun `UC-064 BR-528 通知 697 ページ 例 2 側臥位 80 分と仰臥位 57 分の、困難な患者の麻酔は 9,615 点`() = assertEquals(9_615, anesthetized("4イ" to 80, "5イ" to 10, "5イ" to 47))

    @Test
    fun `UC-064 BR-528 通知 697～698 ページ 例 3 三つの区分の麻酔は、残りの端数を合わせて 17,370 点`() = assertEquals(17_370, anesthetized("2イ" to 87, "4イ" to 21, "4イ" to 30, "5イ" to 5, "5イ" to 5))

    @Test
    fun `UC-064 BR-528 通知 698 ページ 例 4 心臓手術の 4 時間 30 分の麻酔は 21,220 点`() = assertEquals(21_220, anesthetized("2イ" to 145, "3イ" to 45, "3イ" to 60, "5イ" to 10, "5イ" to 10))

    @Test
    fun `UC-064 BR-528 実施した時間がない麻酔は、加算を付けずに、時間を確かめるよう知らせる`(): Unit = with(WardScene(this)) {
        val stay = stay()
        treat(stay, "2026-06-11", mapOf("procedureCode" to DemoScore.code("L008/5ロ")), anesthesia("4ロ", 30))
        val messages = day(stay, "2026-06-11").messages.filter { "実施した時間が入っていません" in it }
        assertContains(messages.single(), name("L008/5ロ"))
    }

    @Test
    fun `UC-064 BR-529 通知 614 ページ 例 1 第 10～12 胸椎の後方固定は、2 椎間目に 100 分の 50 を加え、間の椎弓切除は含める`(): Unit = with(WardScene(this)) {
        val stay = stay()
        bill(stay, "2026-06-11", "K142/6", "K142/注1")
        assertEquals(32_890 + 16_445, day(stay, "2026-06-11").points.getValue(name("K142/6")))
    }

    @Test
    fun `UC-064 BR-529 通知 614～615 ページ 例 2 離れた第 9 胸椎の椎弓切除は、その区分の 100 分の 50 を足す`(): Unit = with(WardScene(this)) {
        val stay = stay()
        treat(stay, "2026-06-11", mapOf("procedureCode" to DemoScore.code("K142/18"), "quantity" to "0.5"))
        bill(stay, "2026-06-11", "K142/6", "K142/注1")
        val points = day(stay, "2026-06-11").points
        assertEquals(listOf(32_890 + 16_445, 6_655), listOf("K142/6", "K142/18").map { points.getValue(name(it)) })
    }
}

/** 国の資料の例のうち、DPC のもの。薬価と DPC の分類も使うので、ほかの例と分ける */
class Uc063NationalExamplesTest : KuraseconTest() {
    override val masters = SampleMasters.点数表と薬価

    private fun WardScene.outpatient(stay: Long, date: String, vararg keys: String): Set<String> {
        at("${date}T10:00")
        val session = clinic.session(patientOf(stay), doctor, "${date}T10:00:00+09:00")
        doctor.mutate("openOutpatientRecord", "sessionId" to session, select = "session { id }")
        doctor.mutate("requestAccounting", "header" to mapOf("sessionId" to session, "doctorId" to doctor.staffId), "input" to mapOf("items" to keys.map { mapOf("procedureCode" to DemoScore.code(it)) }), select = "order { id }")
        doctor.mutate("saveOutpatientRecord", "sessionId" to session, "input" to mapOf("content" to "架空の診療録"), select = "id")
        doctor.mutate("finishConsultation", "sessionId" to session, select = "session { id }")
        drainQueue()
        return chargedIn(session)
    }

    private fun WardScene.chargedIn(session: Long): Set<String> =
        clerk.query("sessionAccounting", "sessionId" to session, select = ACCOUNTING)["units"].rows.flatMap { it["items"].rows }.filter { it.text("isExcluded") == "false" }.map { it.text("name")!! }.toSet()

    /** DPC の対象病棟に入院し、大腿骨の骨折で分類を決める */
    private fun WardScene.dpcStay(on: String = "2026-06-10"): Long = stay(isDpc = true, on = on).also { stay ->
        clerk.mutate("registerDpcHospitalCoefficient", "effectiveFrom" to "2026-06-01", "input" to mapOf("basic" to "1.0000", "function1" to "0", "function2" to "0", "emergency" to "0", "transition" to "0"), select = "total")
        doctor.mutate("registerPatientDisease", "patientId" to patientOf(stay), "input" to mapOf("diseaseCode" to DemoMasters.DPC_DISEASE, "isMain" to true, "scope" to "入院", "startDate" to on, "dpcRole" to "医療資源を最も投入"), select = "disease { id }")
        doctor.mutate("decideDpcCoding", "hospitalizationId" to stay, "classificationCode" to DemoMasters.DPC_CLASSIFICATION, select = "periodStart")
    }

    private fun WardScene.discharge(stay: Long, on: String) {
        clerk.mutate("completeDischarge", "hospitalizationId" to stay, "dischargeDestination" to "家庭", "dischargedOn" to on, select = "hospitalization { id }")
        drainQueue()
    }

    private fun WardScene.isBundled(stay: Long, on: String, key: String): Boolean = name(key).let { name -> day(stay, on).let { it.excluded[name] == "DPC" } }

    @Test
    fun `UC-063 問 2-2 その日に退院した入院も、包括の点数で 1 日分を計算する`(): Unit = with(WardScene(this, includesPrices = true)) {
        val stay = dpcStay()
        discharge(stay, "2026-06-10")
        val months = clerk.query("dpcCoding", "hospitalizationId" to stay, select = "monthlyAmounts { days1 days2 days3 points }")["monthlyAmounts"].rows
        assertEquals(listOf("1", "0", "0"), listOf("days1", "days2", "days3").map { months.single().text(it) })
        assertTrue(months.single()["points"].asInt() > 0)
    }

    @Test
    fun `BR-531 問 6-1 DPC の入院から退院した月の外来では、含まれていた月 1 回の判断料を算定しない`(): Unit = with(WardScene(this, includesPrices = true)) {
        val stay = dpcStay()
        request(stay, "2026-06-11", "D005/5")
        assertTrue(isBundled(stay, "2026-06-11", "D026/3"))
        discharge(stay, "2026-06-12")
        assertTrue(name("D026/3") !in outpatient(stay, "2026-06-25", "D005/5"))
        assertContains(outpatient(stay, "2026-07-02", "D005/5"), name("D026/3"))
    }

    @Test
    fun `BR-531 問 6-2 入院の前の外来の判断料は、同じ月に DPC で入院しても算定する`(): Unit = with(WardScene(this, includesPrices = true)) {
        val stay = dpcStay(on = "2026-06-20")
        assertContains(outpatient(stay, "2026-06-10", "D005/5"), name("D026/3"))
        at("2026-06-21T18:00")
        request(stay, "2026-06-21", "D005/5")
        assertTrue(name("D005/5") in day(stay, "2026-06-21").excluded)
        // 入院の費用を取り込んだ後に、外来の会計を開いても変わらない
        val session = clerk.query("sessions", "on" to "2026-06-10", select = "session { id }").rows.single()["session"].recordId
        assertContains(chargedIn(session), name("D026/3"))
    }

    @Test
    fun `UC-064 BR-532 問 6-17、6-20、6-21、6-22 画像診断は含まれ、手術と 1,000 点以上の処置とその加算は別に算定し、ギプスは 100 分の 20 で 1,000 点を切れば含まれる`(): Unit = with(WardScene(this, includesPrices = true)) {
        val stay = dpcStay()
        val cast = "J122/5/四肢ギプス包帯（上肢、下肢）（片側）"
        request(stay, "2026-06-11", "E200/1ホ", "K005/1", cast)
        bill(stay, "2026-06-11", "J038/1イ", "J038/注1")
        val first = day(stay, "2026-06-11")
        fun bundledBy(day: WardScene.Day, key: String) = day.excluded[name(key)]
        assertEquals(listOf("DPC", null, null, null, null), listOf("E200/1ホ", "K005/1", cast, "J038/1イ", "J038/注1").map { bundledBy(first, it) })
        bill(stay, "2026-06-12", cast, "J/ギプス通則1")
        val second = day(stay, "2026-06-12")
        assertEquals(listOf("DPC", "DPC"), listOf(cast, "J/ギプス通則1").map { bundledBy(second, it) })
    }
}

private const val GENERAL = "一般病棟入院基本料（急性期一般入院料６）"

private fun WardScene.stay(isDpc: Boolean = false, on: String = "2026-06-10"): Long {
    val ward = clinic.ward("架空の病棟", more = arrayOf("isDpc" to isDpc))
    clinic.room(ward, "架空の病棟 1", "bedCount" to 90)
    standard(GENERAL, null, ward)
    return admit(ward, on)
}

private fun WardScene.treat(stay: Long, on: String, vararg items: Map<String, Any?>) = doctor.mutate(
    "requestAccounting", "header" to mapOf("hospitalizationId" to stay, "startDate" to on, "acceptsWarnings" to true, "doctorId" to doctor.staffId), "input" to mapOf("items" to items.toList()), select = "order { id }",
)

/** 会計の担当者が、項目を一つの算定単位にして入れる */
private fun WardScene.bill(stay: Long, on: String, vararg keys: String) {
    day(stay, on)
    val calendar = clerk.query("costCalendars", "hospitalizationId" to stay, select = "id yearMonth").rows.first { it.text("yearMonth") == on.take(7) }.recordId
    clerk.mutate("addCalendarUnit", "calendarId" to calendar, "dates" to listOf(on), "input" to mapOf("times" to 1, "items" to keys.map { mapOf("procedureCode" to DemoScore.code(it)) }), select = "calendar { id }")
}
