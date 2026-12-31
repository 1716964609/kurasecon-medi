package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

/** 制度と金額は、すべて架空のもの */
class Uc020SubsidiesTest : KuraseconTest() {
    private val select = "patientSubsidy { id incomeCategory } warnings"

    private fun rule(type: String, vararg more: Pair<String, Any?>) = mapOf<String, Any?>(
        "scope" to "外来", "calculationType" to type, "counterRounding" to "10円未満四捨五入", "claimRounding" to "1円未満四捨五入",
    ) + more

    private fun Clinic.subsidy(name: String, vararg rules: Map<String, Any?>, more: Map<String, Any?> = emptyMap()): Long {
        val input = mapOf(
            "name" to name, "issuer" to "架空", "appliesToOutpatient" to true, "appliesToInpatient" to true, "validFrom" to "2026-04-01",
            "burdenRules" to rules.toList(),
        ) + more
        return admin.mutate("registerPublicSubsidy", "input" to input, select = "subsidy { id }")["subsidy"].recordId
    }

    private fun input(subsidy: Long, vararg more: Pair<String, Any?>) =
        mapOf<String, Any?>("publicSubsidyId" to subsidy, "payerNumber" to "99999997", "validFrom" to "2026-04-01") + more

    private fun Clinic.register(patient: Long, subsidy: Long, vararg more: Pair<String, Any?>) =
        admin.mutate("registerPatientSubsidy", "patientId" to patient, "input" to input(subsidy, *more), select = select)

    private fun visit(date: String, cost: Int, rate: Int = 3, vararg more: Pair<String, Any?>) =
        mapOf<String, Any?>("date" to date, "medicalCost" to "$cost", "burdenRate" to rate) + more

    /** 窓口の額とレセプトの額 */
    private fun Clinic.estimate(id: Long, vararg visits: Map<String, Any?>) = admin
        .query("estimateSubsidyBurden", "patientSubsidyId" to id, "visits" to visits.toList(), select = "counterAmount claimAmount")
        .rows.map { it.text("counterAmount")!!.toBigDecimal().toInt() to it.text("claimAmount")!!.toBigDecimal().toInt() }

    private fun Clinic.counter(id: Long, vararg visits: Map<String, Any?>) = estimate(id, *visits).map { it.first }

    @Test
    fun `UC-020 公費を登録すると、適用の順序に従って保険との組合せができる`() {
        val clinic = clinic()
        val patient = clinic.patient()
        clinic.insurance(patient)
        clinic.register(patient, clinic.subsidy("架空市の助成", rule("負担なし"), more = mapOf("regionCode" to "13999")))
        clinic.register(patient, clinic.subsidy("架空の国の制度", rule("負担なし"), more = mapOf("lawNumber" to "99")))
        val names = clinic.admin.query("insuranceCombinations", "patientId" to patient, select = "name").texts("name").toSet()
        assertEquals(setOf<String?>("自費", "協会", "協会 + 架空市の助成", "協会 + 架空の国の制度", "協会 + 架空の国の制度 + 架空市の助成"), names)
    }

    @Test
    fun `UC-020 A1 制度がまだなければ登録してから、患者の公費を選ぶ`() {
        val clinic = clinic()
        val patient = clinic.patient()
        assertEquals("NOT_FOUND", clinic.admin.refused("registerPatientSubsidy", "patientId" to patient, "input" to input(1), select = select).code)
        val subsidy = clinic.subsidy("架空の助成", rule("月上限", "monthlyLimit" to "1000", "incomeCategory" to "一般"))
        assertEquals("一般", clinic.admin.query("subsidyFields", "publicSubsidyId" to subsidy, select = "incomeCategories")["incomeCategories"][0].asString())
        clinic.admin.refused("registerPatientSubsidy", "patientId" to patient, "input" to input(subsidy), select = select)
        clinic.register(patient, subsidy, "incomeCategory" to "一般")
    }

    @Test
    fun `UC-020 A2 ほかの医療機関で支払った額を、当月の上限に算入する`() {
        val clinic = clinic()
        val subsidy = clinic.subsidy("架空の上限額管理の制度", rule("定率と上限", "burdenRate" to 2), more = mapOf("isCeilingManaged" to true))
        val id = clinic.register(clinic.patient(), subsidy, "ceilingAmount" to "5000")["patientSubsidy"].recordId
        assertEquals(listOf(4000), clinic.counter(id, visit("2026-06-10", 20000)))
        clinic.admin.mutate("recordOtherInstitutionPayment", "patientSubsidyId" to id, "paidOn" to "2026-06-02", "amount" to "3500", select = "id")
        assertEquals(listOf(1500, 4000), clinic.counter(id, visit("2026-06-10", 20000), visit("2026-07-01", 20000)), "翌月は最初から数える")
    }

    @Test
    fun `UC-020 A3 医療券が届くまでは仮の番号で登録し、後で補う`() {
        val clinic = clinic()
        val subsidy = clinic.subsidy("架空の制度", rule("負担なし"))
        val saved = clinic.register(clinic.patient(), subsidy, "payerNumber" to "00000001")
        assertContains(saved["warnings"][0].asString(), "検証番号")
        val updated = clinic.admin.mutate("updatePatientSubsidy", "id" to saved["patientSubsidy"].recordId, "input" to input(subsidy), select = select)
        assertEquals(0, updated["warnings"].size())
    }

    @Test
    fun `UC-020 A5 番号の桁数や検証番号が合わなければ知らせるが、保存はできる`() {
        val clinic = clinic()
        val subsidy = clinic.subsidy("架空の制度", rule("負担なし"))
        val saved = clinic.register(clinic.patient(), subsidy, "payerNumber" to "99999998", "recipientNumber" to "123")
        assertEquals(2, saved["warnings"].size())
    }

    @Test
    fun `BR-040 UC-020 A4 生活保護は、本人支払額の有無と、外来・入院の合算で 3 種類に分ける`() {
        val clinic = clinic()
        val subsidy = clinic.subsidy("架空の生活保護", rule("負担なし", "scope" to "入外通算"), more = mapOf("lawNumber" to "12"))
        val patient = clinic.patient()
        assertRule("BR-040", clinic.admin.refused("registerPatientSubsidy", "patientId" to patient, "input" to input(subsidy), select = select))
        val withoutAmount = input(subsidy, "publicAssistanceKind" to "本人支払額あり（入外合算）")
        assertRule("BR-040", clinic.admin.refused("registerPatientSubsidy", "patientId" to patient, "input" to withoutAmount, select = select))

        val none = clinic.register(patient, subsidy, "publicAssistanceKind" to "本人支払額なし")["patientSubsidy"].recordId
        assertEquals(listOf(0), clinic.counter(none, visit("2026-06-10", 20000, 10)))
        for (kind in listOf("本人支払額あり（入外合算）", "本人支払額あり（入外別）")) {
            val saved = clinic.register(clinic.patient(), subsidy, "publicAssistanceKind" to kind, "ceilingAmount" to "3000")["patientSubsidy"]
            assertEquals(kind, saved.text("incomeCategory"))
            assertEquals(listOf(2000, 1000, 0), clinic.counter(saved.recordId, visit("2026-06-10", 2000, 10), visit("2026-06-11", 9000, 10), visit("2026-06-12", 9000, 10)))
        }
    }

    @Test
    fun `BR-041 窓口は 10 円単位、レセプトは 1 円単位で、別々に計算する`() {
        val clinic = clinic()
        val id = clinic.register(clinic.patient(), clinic.subsidy("架空の定率の制度", rule("定率と上限", "burdenRate" to 2)))["patientSubsidy"].recordId
        assertEquals(listOf(250 to 246, 240 to 244), clinic.estimate(id, visit("2026-06-10", 1230), visit("2026-06-11", 1220)))
    }

    @Test
    fun `BR-041 同じ日の複数回の受診は、合わせて 1 日の上限を見る`() {
        val clinic = clinic()
        val id = clinic.register(clinic.patient(), clinic.subsidy("架空の日上限の制度", rule("日上限", "dailyLimit" to "500")))["patientSubsidy"].recordId
        assertEquals(listOf(300, 200, 500), clinic.counter(id, visit("2026-06-10", 1000), visit("2026-06-10", 1500), visit("2026-06-11", 5000)))
    }

    @Test
    fun `BR-042 地方の制度は患者の住所で決まり、都道府県をまたぐと償還払いになることを知らせる`() {
        val clinic = clinic()
        val rules = rule("日上限", "dailyLimit" to "500")
        val near = clinic.subsidy("架空都の助成", rules, more = mapOf("regionCode" to "13"))
        val far = clinic.subsidy("架空県の助成", rules, more = mapOf("regionCode" to "14"))
        val resident = clinic.patient(more = arrayOf("address" to "神奈川県架空市1-1"))
        assertEquals(0, clinic.register(clinic.patient(more = arrayOf("address" to "東京都架空区1-1")), near)["warnings"].size())
        assertContains(clinic.register(resident, far)["warnings"].rows.single().asString(), "償還払い")
        assertContains(clinic.register(resident, near)["warnings"].rows.single().asString(), "住所地")

        val later = clinic.subsidy("架空の償還払いの助成", rules, more = mapOf("isRefundLater" to true))
        val id = clinic.register(resident, later)["patientSubsidy"].recordId
        assertEquals(listOf(3000), clinic.counter(id, visit("2026-06-10", 10000)), "窓口ではいったん全額を支払う")
    }

    @Test
    fun `BR-043 医療費の三分の一を支払う制度と、時間外だけ金額が変わる制度を計算できる`() {
        val clinic = clinic()
        val third = clinic.subsidy("架空の三分の一の制度", rule("医療費の分数", "burdenNumerator" to 1, "burdenDenominator" to 3))
        val a = clinic.register(clinic.patient(), third)["patientSubsidy"].recordId
        assertEquals(listOf(3330 to 3333), clinic.estimate(a, visit("2026-06-10", 10000, 10)))

        val city = clinic.subsidy(
            "架空市の時間外の制度", rule("負担なし", "timeCondition" to "時間内のみ"), rule("日上限", "dailyLimit" to "800", "timeCondition" to "時間外のみ"),
        )
        val b = clinic.register(clinic.patient(), city)["patientSubsidy"].recordId
        assertEquals(listOf(0, 800), clinic.counter(b, visit("2026-06-10", 10000), visit("2026-06-10", 10000, 3, "isAfterHours" to true)))
    }

    @Test
    fun `BR-044 月に徴収する日数の上限を超えた日は徴収せず、上限額に達していない日も 1 日と数える`() {
        val clinic = clinic()
        val subsidy = clinic.subsidy("架空の月 2 日までの制度", rule("日上限", "dailyLimit" to "500", "monthlyDaysLimit" to 2))
        val id = clinic.register(clinic.patient(), subsidy)["patientSubsidy"].recordId
        val visits = arrayOf(visit("2026-06-01", 500), visit("2026-06-02", 9000), visit("2026-06-03", 9000), visit("2026-07-01", 9000))
        assertEquals(listOf(150, 500, 0, 500), clinic.counter(id, *visits))
    }

    @Test
    fun `UC-020 ほかの医療機関の患者の公費は見えない`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val id = clinic.register(patient, clinic.subsidy("架空の制度", rule("負担なし")))["patientSubsidy"].recordId
        val other = clinic("別の架空病院").admin
        assertEquals("NOT_FOUND", other.refusedQuery("patientSubsidies", "patientId" to patient, select = "warnings").code)
        assertEquals("NOT_FOUND", other.refused("recordOtherInstitutionPayment", "patientSubsidyId" to id, "paidOn" to "2026-06-02", "amount" to "1", select = "id").code)
    }
}
