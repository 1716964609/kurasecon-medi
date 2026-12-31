package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull
import tools.jackson.databind.JsonNode

/**
 * B 項目の点、該当の基準、救急患者応需係数は、令和 8 年度の評価票と説明資料による。
 * https://www.mhlw.go.jp/content/12400000/001671032.pdf
 * 患者、マスター、A・C 項目とコードの対応は、すべて架空のもの
 */
class Uc054NursingNeedsTest : KuraseconTest() {
    private val select = "hospitalizationId date dayNumber isAssessmentDay state excludedReason aPoints bPoints cPoints items bDetail bAssessedOn meetsStandard"
    private val summarySelect = "nursingNeedType matchingDays assessedDays unassessedDays ratio ambulanceCoefficient index"

    private inner class Scene(type: String = "一般") {
        val clinic = clinic()
        val nurse = clinic.staff(occupation = "看護師")
        val doctor = clinic.doctor()
        val ward = clinic.ward("架空の病棟", type, "validFrom" to "2026-05-01")
        val room = clinic.room(ward, "201")

        init {
            Masters.register(
                clinic.admin, "2026-06-01", "procedures" to listOf(Masters.procedure("150000001"), Masters.procedure("150000002")),
                "medicines" to listOf(Masters.medicine("1", form = "注射"), Masters.medicine("2", form = "注射")),
            )
            item("A6", 2, "medicineCode" to "1")
            item("C21", 1, "procedureCode" to "150000001", "maxDays" to 3)
        }

        fun item(code: String, points: Int, vararg more: Pair<String, Any?>) =
            clinic.admin.mutate("registerNursingNeedItem", "input" to mapOf("itemCode" to code, "points" to points, "effectiveFrom" to "2026-06-01") + more, select = "id")
        fun admit(on: String = "2026-06-01", birthDate: String = "1950-04-01", vararg more: Pair<String, Any?>) =
            clinic.admit(clinic.patient(birthDate = birthDate), doctor, on, "wardId" to ward, "roomId" to room, *more)
        fun list(date: String? = null) = nurse.query("nursingNeeds", "wardId" to ward, "date" to date, select = select).rows
        fun row(stay: Long, date: String? = null): JsonNode = list(date).single { it.text("hospitalizationId") == "$stay" }

        /** 何も言わなければ、自立していて 0 点 */
        fun input(vararg more: Pair<String, Any?>) = mapOf<String, Any?>(
            "rollingOver" to "できる", "transfer" to "自立", "oralCare" to "自立", "eating" to "自立", "dressing" to "自立", "followsInstructions" to true, "hasDangerousBehavior" to false,
        ) + more
        fun assess(stay: Long, date: String, vararg more: Pair<String, Any?>): JsonNode =
            nurse.mutate("assessNursingNeed", "hospitalizationId" to stay, "date" to date, "input" to input(*more), select = select)
        fun operate(stay: Long, on: String, code: String = "150000001") = doctor.mutate(
            "requestAccounting", "header" to mapOf("hospitalizationId" to stay, "startDate" to on), "input" to mapOf("items" to listOf(mapOf("procedureCode" to code))), select = "order { id }",
        )["order"].recordId.also { clinic.admin.mutate("acceptOrders", "ids" to listOf(it), select = "order { id }") }
        fun summary(from: String, to: String) = nurse.query("nursingNeedSummary", "wardId" to ward, "from" to from, "to" to to, select = summarySelect)
        fun file(type: String? = "Ⅱ", from: String = "2026-06-01") = clinic.admin.mutate(
            "registerAcceptedStandard",
            "input" to mapOf("name" to "架空の入院基本料", "notation" to "架空急性", "wardId" to ward, "nursingNeedType" to type, "acceptanceNumber" to "架空1", "acceptedOn" to "2026-05-20", "validFrom" to from), select = "id",
        )
        fun criterion(formula: String, threshold: String) = clinic.admin.mutate(
            "registerFacilityCriterion", "input" to mapOf(
                "notation" to "架空急性", "name" to "架空の$formula", "formula" to formula, "periodType" to "直近１月", "threshold" to threshold, "comparison" to "以上", "rounding" to "なし", "effectiveFrom" to "2026-06-01",
            ), select = "id",
        )
    }

    @Test
    fun `UC-054 実施記録から A 項目を求め、看護師が B 項目を入力すると、該当するかと病棟の割合が決まる`(): Unit = with(Scene()) {
        val stay = admit()
        val other = admit()
        clinic.inject(doctor, stay, clinic.medicine("1", form = "注射"))
        val task = nurse.query("scheduledTasks", "from" to "2026-06-15", select = "task { id }").rows.single()["task"].recordId
        assertEquals("0", row(stay, "2026-06-15").text("aPoints"), "指示しただけでは数えない")
        at("2026-06-15T09:10")
        nurse.mutate("verifyPerformer", "password" to PASSWORD)
        nurse.mutate(
            "administerManually", "taskId" to task,
            "input" to mapOf("patientNumber" to "P1", "rpNumber" to 1, "reason" to "架空の読取機の故障"), select = "record { id }",
        )
        val waiting = row(stay)
        assertEquals(listOf<String?>("未評価", "2", "false"), listOf("state", "aPoints", "meetsStandard").map(waiting::text))
        assertEquals(listOf("A6"), waiting["items"].rows.map { it.asString() })
        // 寝返り 2＋移乗 2×介助 1＋食事摂取 1×介助なし 0＋危険行動 2＝6 点
        val done = assess(stay, "2026-06-15", "rollingOver" to "できない", "transfer" to "全介助", "isTransferAssisted" to true, "eating" to "一部介助", "hasDangerousBehavior" to true)
        assertEquals(listOf<String?>("評価済", "6", "true"), listOf("state", "bPoints", "meetsStandard").map(done::text))
        assertContains(done.text("bDetail")!!, "移乗：全介助・介助あり")
        assess(other, "2026-06-15", "oralCare" to "要介助", "isOralCareAssisted" to true, "followsInstructions" to false)
        val summary = summary("2026-06-15", "2026-06-15")
        assertEquals(listOf<String?>("1", "2", "50.000"), listOf("matchingDays", "assessedDays", "ratio").map(summary::text))
    }

    @Test
    fun `UC-054 失敗したときのとおり、評価していない患者は未評価として、一覧の先に出る`(): Unit = with(Scene()) {
        val first = admit("2026-06-14")
        val second = admit("2026-06-14")
        assess(first, "2026-06-15")
        assertEquals(listOf<Pair<String?, String?>>("未評価" to "$second", "評価済" to "$first"), list().map { it.text("state") to it.text("hospitalizationId") })
        nurse.refused("assessNursingNeed", "hospitalizationId" to first, "date" to "2026-06-16", "input" to input(), select = select)
        nurse.refused("assessNursingNeed", "hospitalizationId" to first, "date" to "2026-06-13", "input" to input(), select = select)
        assertEquals("1", summary("2026-06-15", "2026-06-15").text("unassessedDays"))
    }

    @Test
    fun `BR-137 UC-054 A1 入院 4 日目までは毎日、その後は 7 日ごとと退院日に評価し、ほかの日は前回の B 項目を引き継ぐ`(): Unit = with(Scene()) {
        val stay = admit("2026-06-01")
        for (day in 1..4) assess(stay, "2026-06-0$day", "rollingOver" to "できない", "hasDangerousBehavior" to true)
        fun due() = (1..15).filter { row(stay, "2026-06-%02d".format(it))["isAssessmentDay"].asBoolean() }
        assertEquals(listOf(1, 2, 3, 4, 11, 12, 13, 14, 15), due(), "最後の評価から 7 日たつと、評価するまで続く")
        val carried = row(stay, "2026-06-10")
        assertEquals(listOf<String?>("引き継ぎ", "4", "2026-06-04"), listOf("state", "bPoints", "bAssessedOn").map(carried::text))
        assertEquals("未評価", row(stay, "2026-06-11").text("state"))
        assess(stay, "2026-06-11")
        assertEquals(listOf(1, 2, 3, 4, 11), due())
        nurse.mutate("planDischarge", "hospitalizationId" to stay, "plannedOn" to "2026-06-15", select = "hospitalization { id }")
        assertEquals(listOf(1, 2, 3, 4, 11, 15), due())
        // 評価しなくてよい日でも、状態が変われば入力できる
        assertEquals("評価済", assess(stay, "2026-06-13", "rollingOver" to "できない").text("state"))
        assertEquals("2" to "2026-06-13", row(stay, "2026-06-14").let { it.text("bPoints") to it.text("bAssessedOn") })
    }

    @Test
    fun `UC-054 A2 15 歳未満、産科、短期滞在などの患者は、理由を示して対象から外す`(): Unit = with(Scene()) {
        val child = admit(birthDate = "2011-06-17")
        val maternity = admit(more = arrayOf("departmentId" to clinic.department("産科")))
        val short = admit()
        val counted = admit()
        assertEquals("対象外" to "15歳未満", row(child).let { it.text("state") to it.text("excludedReason") })
        assertEquals("対象外" to "産科", row(maternity).let { it.text("state") to it.text("excludedReason") })
        nurse.refused("assessNursingNeed", "hospitalizationId" to child, "date" to "2026-06-15", "input" to input(), select = select)
        nurse.mutate("excludeFromNursingNeed", "hospitalizationId" to short, "date" to "2026-06-14", "reason" to "短期滞在手術", select = select)
        assertEquals("対象外" to "短期滞在手術", row(short).let { it.text("state") to it.text("excludedReason") })
        assess(counted, "2026-06-15")
        assertEquals("1" to "0", summary("2026-06-15", "2026-06-15").let { it.text("assessedDays") to it.text("unassessedDays") })
        at("2026-06-16T09:00")
        assertNull(row(child).text("excludedReason"), "BR-027 により、誕生日の前日に 15 歳になって対象になる")
        assertEquals("評価済", assess(short, "2026-06-16").text("state"))
    }

    @Test
    fun `BR-138 C 項目はコードで判定し、実施した日から決められた日数だけ数え、取り消したものは数えない`(): Unit = with(Scene()) {
        val stay = admit("2026-06-08")
        val order = operate(stay, "2026-06-10")
        operate(stay, "2026-06-14", "150000002")
        fun points() = (9..14).map { row(stay, "2026-06-%02d".format(it)).text("cPoints") }
        assertEquals(listOf<String?>("0", "1", "1", "1", "0", "0"), points())
        assertEquals("true", row(stay, "2026-06-12").text("meetsStandard"))
        doctor.mutate("cancelOrder", "id" to order, "reason" to "架空の取り消し", select = "order { id }")
        assertEquals(listOf<String?>("0", "0", "0", "0", "0", "0"), points())
    }

    @Test
    fun `BR-138 Ⅰ と Ⅱ は、4 月 1 日と 10 月 1 日からだけ切り替えられ、前の期間は前の種類のまま残る`(): Unit = with(Scene()) {
        file("Ⅰ")
        fun change(from: String) = arrayOf<Pair<String, Any?>>("wardId" to ward, "type" to "Ⅱ", "effectiveFrom" to from)
        for (from in listOf("2026-07-01", "2026-10-02", "2027-03-31")) assertRule("BR-138", clinic.admin.refused("changeNursingNeedType", *change(from), select = "id"))
        nurse.refused("changeNursingNeedType", *change("2026-10-01"), select = "id")
        clinic.admin.mutate("changeNursingNeedType", *change("2026-10-01"), select = "id")
        at("2026-10-15T09:00")
        assertEquals("Ⅰ" to "Ⅱ", summary("2026-09-01", "2026-09-30").text("nursingNeedType") to summary("2026-10-01", "2026-10-15").text("nursingNeedType"))
    }

    @Test
    fun `BR-139 割合 15 パーセントに、年間 1,000 件と 100 床から求めた係数 5 パーセントを足して、指数は 20 パーセントになる`(): Unit = with(Scene()) {
        clinic.admin.mutate("updateMedicalInstitution", "input" to institutionInput("991", "架空病院") + ("annualAmbulanceCount" to 1000), select = "id")
        clinic.room(clinic.ward())
        clinic.room(ward, "202", "bedCount" to 100 - bedsNow())
        val stays = (1..5).map { admit("2026-06-12") }
        for (stay in stays) for (day in 12..15) assess(stay, "2026-06-$day")
        operate(stays.first(), "2026-06-12")
        val summary = summary("2026-06-12", "2026-06-15")
        assertEquals(listOf<String?>("3", "20", "15.000", "5.000", "20.000"), listOf("matchingDays", "assessedDays", "ratio", "ambulanceCoefficient", "index").map(summary::text))
        // 3,000 件では 15% になるが、1 割までにする
        clinic.admin.mutate("updateMedicalInstitution", "input" to institutionInput("991", "架空病院") + ("annualAmbulanceCount" to 3000), select = "id")
        assertEquals("10.000" to "25.000", summary("2026-06-12", "2026-06-15").let { it.text("ambulanceCoefficient") to it.text("index") })
    }

    private fun Scene.bedsNow() = clinic.admin.query("hospitalSettings", select = "wards { rooms { bedCount } }")["wards"].rows.sumOf { w -> w["rooms"].rows.sumOf { it["bedCount"].asInt() } }

    @Test
    fun `UC-054 手順 4 病棟の割合と指数の結果を、届け出た種類の条件だけ更新し、後から変わった記録も反映する`(): Unit = with(Scene()) {
        file("Ⅱ")
        criterion("看護必要度Ⅱの割合", "20")
        criterion("看護必要度Ⅰの割合", "20")
        criterion("看護必要度Ⅱの割合指数", "20")
        val stay = admit("2026-06-12")
        for (day in 12..15) assess(stay, "2026-06-$day")
        fun update() = nurse.mutate("updateNursingNeedResults", "wardId" to ward, "yearMonth" to "2026-06", select = "wardId yearMonth numerator denominator value judgement").rows
        // 救急搬送の件数を登録するまで、指数は計算しない
        assertEquals(listOf<String?>("0.00", "4.00", "0.000", "不適合"), update().single().let { r -> listOf("numerator", "denominator", "value", "judgement").map(r::text) })
        operate(stay, "2026-06-15")
        assertEquals(listOf<String?>("1.00", "4.00", "25.000", "適合"), update().single().let { r -> listOf("numerator", "denominator", "value", "judgement").map(r::text) })
        clinic.admin.mutate("updateMedicalInstitution", "input" to institutionInput("991", "架空病院") + ("annualAmbulanceCount" to 10000), select = "id")
        assertEquals(listOf<String?>("25.000", "35.000"), update().texts().sorted())
    }

    private fun List<JsonNode>.texts() = map { it.text("value")!! }

    @Test
    fun `UC-054 地域包括ケア病棟は A 項目 1 点か C 項目 1 点で該当し、割合に係数を足さない`(): Unit = with(Scene("地域包括ケア")) {
        clinic.admin.mutate("updateMedicalInstitution", "input" to institutionInput("991", "架空病院") + ("annualAmbulanceCount" to 1000), select = "id")
        item("A1", 1, "procedureCode" to "150000002")
        val stay = admit("2026-06-15")
        assertEquals("false", assess(stay, "2026-06-15", "rollingOver" to "できない", "hasDangerousBehavior" to true).text("meetsStandard"))
        operate(stay, "2026-06-15", "150000002")
        assertEquals("1" to "true", row(stay).let { it.text("aPoints") to it.text("meetsStandard") })
        assertNull(summary("2026-06-15", "2026-06-15").text("index"))
        val other = clinic.ward("架空の療養病棟", "療養")
        nurse.refusedQuery("nursingNeeds", "wardId" to other, select = select)
    }

    @Test
    fun `UC-054 ほかの医療機関の評価は見えず、入力もできない`(): Unit = with(Scene()) {
        val stay = admit()
        assess(stay, "2026-06-15")
        val stranger = clinic("別の架空病院").staff(occupation = "看護師")
        stranger.refusedQuery("nursingNeeds", "wardId" to ward, select = select)
        stranger.refusedQuery("nursingNeedSummary", "wardId" to ward, "from" to "2026-06-15", "to" to "2026-06-15", select = summarySelect)
        stranger.refused("assessNursingNeed", "hospitalizationId" to stay, "date" to "2026-06-15", "input" to input(), select = select)
    }
}
