package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.SampleMasters
import com.sunlightjetrans.kurasecon.medi.demo.DemoScore
import com.sunlightjetrans.kurasecon.medi.recordId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 告示と通知から作った、疾患別リハビリテーション料の注 2～注 5 の加算（令和 8 年 6 月）。患者は架空 */
class Uc064RehabilitationAdditionsTest : KuraseconTest() {
    override val masters = SampleMasters.点数表

    /** 区分、区分番号、理学療法士による 1 単位の項目。発症日と治療開始日が同じなので、起算日はどれも 6 月 10 日 */
    private val diseases = listOf(
        Triple("心大血管", "H000", "H000/1イ"), Triple("脳血管", "H001", "H001/1イ"), Triple("廃用症候群", "H001-2", "H001-2/1イ"), Triple("運動器", "H002", "H002/1イ"), Triple("呼吸器", "H003", "H003/1イ"),
    )
    private val days = listOf("2026-06-10", "2026-06-13", "2026-06-23", "2026-06-24", "2026-07-05", "2026-07-11")

    private fun WardScene.train(category: String, procedure: String, dates: List<String> = days, units: List<Int> = listOf(2)): Long {
        val stay = admit(ward("架空の$category", "一般", "一般病棟入院基本料（急性期一般入院料６）"))
        val disease = doctor.mutate("registerPatientDisease", "patientId" to patientOf(stay), "input" to mapOf("diseaseCode" to "203", "startDate" to "2026-06-10", "scope" to "入院"), select = "disease { id }")["disease"].recordId
        val input = mapOf(
            "diseaseCategory" to category, "patientDiseaseId" to disease, "startReason" to "発症日", "startDateForLimit" to "2026-06-10", "hasPt" to true, "additionTarget" to "対象",
            "acutePeriods" to listOf(mapOf("state" to "ア", "startedOn" to "2026-06-13")),
        )
        val order = doctor.mutate("orderRehabilitation", "header" to mapOf("hospitalizationId" to stay, "startDate" to "2026-06-10", "acceptsWarnings" to true), "input" to input, select = "order { id }")["order"].recordId
        clerk.mutate("acceptOrders", "ids" to listOf(order), select = "order { id }")
        for (date in dates) for ((i, count) in units.withIndex()) {
            val record = mapOf("startedAt" to "${date}T1$i:00:00+09:00", "endedAt" to "${date}T1$i:59:00+09:00", "content" to "架空の訓練", "procedureCode" to DemoScore.code(procedure), "units" to count)
            clinic.staff().mutate("recordRehabilitation", "orderId" to order, "input" to record, select = "therapistName")
        }
        return stay
    }

    /** 起算日は 6 月 10 日。14 日目は 23 日、30 日目は 7 月 9 日。6 月 13 日は土曜日、7 月 5 日は日曜日、11 日は土曜日 */
    @Test
    fun `BR-260 BR-261 BR-262 BR-535 初期、急性期、休日の加算は、どの疾患でも、期間、状態、届出で決まり、届出がなくても知らせない`(): Unit = with(WardScene(this)) {
        for ((category, section, procedure) in diseases) {
            val stay = train(category, procedure)
            val additions = (3..5).associateBy { name("$section/注$it") }
            fun billed() = days.map { date -> day(stay, date).let { day -> day.messages.filter { "リハビリの加算「" in it } to additions.filterKeys { it in day.points }.values.toSet() } }
            assertEquals(listOf(emptySet(), setOf(5), emptySet(), emptySet(), setOf(5), emptySet()), billed().map { it.second }, "$category：届出がない")
            assertEquals(emptyList(), billed().flatMap { it.first }, category)
            standard("$category の疾患別リハビリテーション料", "架空の$section", covered = listOf("初期急性期（$category）"))
            assertEquals(listOf(setOf(3), setOf(3, 4, 5), setOf(3, 4), emptySet(), setOf(5), emptySet()), billed().map { it.second }, "$category：届出がある")
            assertEquals(emptyList(), billed().flatMap { it.first }, category)
        }
    }

    /** 6 月 14 日は日曜日。初期、急性期、休日の加算が、どれも付く */
    @Test
    fun `BR-503 1 日 6 単位までは、加算の数を入れずに、本体の単位数で調べる`(): Unit = with(WardScene(this)) {
        standard("運動器リハビリテーション料（Ⅰ）", "運Ⅰ", covered = listOf("初期急性期（運動器）"))
        fun excess(vararg units: Int) = day(train("運動器", "H002/1イ", listOf("2026-06-14"), units.toList()), "2026-06-14").also { day ->
            for (note in 3..5) assertTrue(name("H002/注$note") in day.points, "注 $note の加算が付いていない")
        }.messages.filter { "疾患別リハビリの単位数" in it }
        assertEquals(emptyList(), excess(3))
        assertEquals(emptyList(), excess(3, 3))
        assertTrue(excess(3, 4).any { name("H002/1イ") in it })
    }

    @Test
    fun `BR-269 運動器の初期、急性期、休日の加算は、1 単位につき 45 点、50 点、25 点`(): Unit = with(WardScene(this)) {
        val stay = train("運動器", "H002/1イ")
        val unit = DemoScore.procedures.single { it["code"] == DemoScore.code("H002/1イ") }.getValue("points").toString().toInt()
        fun pointsOn(date: String) = day(stay, date).points.getValue(name("H002/1イ"))
        standard("運動器リハビリテーション料（Ⅰ）", "運Ⅰ", covered = listOf("初期急性期（運動器）"))
        // 6 月 10 日は入院の 1 日目、13 日は 4 日目。2 単位を行った
        assertEquals((unit + 60 + 45) * 2, pointsOn("2026-06-10"))
        assertEquals((unit + 25 + 45 + 50 + 25) * 2, pointsOn("2026-06-13"))
    }
}
