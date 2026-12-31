package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.TestApp
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

const val COST_ESTIMATE = "estimate { id patientId sessionId hospitalizationId calculatedAmount lowAmount highAmount contents language presentedBy presentedAt answer } currentAmount isNearLimit"
private const val PREVIEW = "hasJapaneseInsurance insuranceName yenPerPoint points calculatedAmount burdenLimit contents problems"

fun estimateInput(patient: Long, vararg more: Pair<String, Any?>) = mapOf<String, Any?>(
    "patientId" to patient, "calculatedAmount" to "3000", "lowAmount" to "3000", "highAmount" to "5000", "contents" to "架空の検査", "language" to "英語", "answer" to "進める",
) + more

/** 点数、単価、上限額は、すべて架空の値 */
class Uc103CostEstimatesTest : KuraseconTest() {
    private fun JsonNode.yen(name: String) = text(name)?.toBigDecimal()?.stripTrailingZeros()?.toPlainString()
    private fun JsonNode.strings(name: String) = this[name].rows.map { it.asString() }
    private fun User.price(yen: String, from: String = "2026-04-01", to: String? = null, id: Long? = null) =
        mutate("saveSelfPayStandard", "id" to id, "input" to mapOf("yenPerPoint" to yen, "validFrom" to from, "validTo" to to), select = "id yenPerPoint validFrom validTo")
    private fun User.refusedPrice(yen: String, from: String = "2026-04-01", to: String? = null, id: Long? = null) =
        refused("saveSelfPayStandard", "id" to id, "input" to mapOf("yenPerPoint" to yen, "validFrom" to from, "validTo" to to), select = "id")
    private fun OutpatientScene.preview(session: Long) = clerk.query("previewCostEstimate", "sessionId" to session, select = PREVIEW)
    private fun InpatientScene.preview(stay: Long, through: String) = clerk.query("previewCostEstimate", "hospitalizationId" to stay, "through" to through, select = PREVIEW)
    private fun OutpatientScene.save(patient: Long, vararg more: Pair<String, Any?>) = clerk.mutate("saveCostEstimate", "input" to estimateInput(patient, *more), select = COST_ESTIMATE)

    @Test
    fun `UC-103 BR-482 外来の見込みは、診察を終えた後の会計と同じ額で、含まれるオーダーを示す`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        clinic.insurance(patient)
        val session = visit(patient)
        prescribe(session, rp(1))
        request(session, mapOf("procedureCode" to "6"))
        val shown = preview(session)
        assertEquals(listOf("true", "協会", "10", "205", "620", null), listOf("hasJapaneseInsurance", "insuranceName").map(shown::text) + listOf("yenPerPoint", "points", "calculatedAmount", "burdenLimit").map { shown.yen(it) })
        assertEquals(setOf("架空の薬1", "架空の処置"), shown.strings("contents").toSet())
        assertEquals(emptyList(), shown.strings("problems"))
        finish(session)
        assertEquals("620", accounting(session).yen("insuranceAmount"))
        request(session, mapOf("procedureCode" to "7"))
        assertEquals("260", preview(session).yen("points"), "会計を開いた後に出したオーダーも含める")
    }

    @Test
    fun `BR-482 外来を試算しても、会計とキューに何も残らない`() {
        val outpatient = OutpatientScene(this)
        val patient = outpatient.clinic.patient()
        outpatient.clinic.insurance(patient)
        val session = outpatient.visit(patient)
        outpatient.request(session, mapOf("procedureCode" to "6"))
        outpatient.inject(session, "10:00")
        outpatient.preview(session) // ログインの記録を済ませる
        val before = TestApp.contents(outpatient.clinic.id)
        assertEquals("true", outpatient.preview(session).text("hasJapaneseInsurance"))
        assertUnchanged(before, outpatient.clinic.id)
    }

    @Test
    fun `BR-482 入院を試算しても、コストカレンダーとキューに何も残らない`() {
        val inpatient = InpatientScene(this)
        val stay = inpatient.admit(inpatient.clinic.patient().also { inpatient.clinic.insurance(it) })
        inpatient.treat(stay, "6")
        inpatient.preview(stay, "2026-06-20")
        val stored = TestApp.contents(inpatient.clinic.id)
        inpatient.preview(stay, "2026-06-20")
        assertUnchanged(stored, inpatient.clinic.id)
    }

    private fun assertUnchanged(before: Map<String, String>, institution: Long) =
        assertEquals(setOf("operation_log"), TestApp.contents(institution).filter { (table, content) -> before[table] != content }.keys, "操作の記録のほかは変わらない")

    @Test
    fun `UC-103 まだ実施していない注射と、承認を待つオーダーも見込みに含め、日付の違うものは理由を示す`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        clinic.insurance(patient)
        val session = visit(patient)
        val base = preview(session).yen("points")!!.toInt()
        request(session, mapOf("procedureCode" to "6"), user = clinic.staff())
        inject(session, "10:00")
        doctor.mutate("orderPhysiologicalTests", "header" to mapOf("sessionId" to session, "startDate" to "2026-06-20"), "input" to mapOf("items" to listOf(mapOf("procedureCode" to "7"))), select = "order { id }")
        val shown = preview(session)
        assertTrue(shown.yen("points")!!.toInt() > base + 70, "処置 70 点と、注射の薬")
        assertEquals(setOf("架空の処置", "架空の注射薬"), shown.strings("contents").toSet())
        assertContains(shown.strings("problems").single(), "「架空の検査」は含まれていません")
    }

    @Test
    fun `BR-479 保険のない患者は、単価を決めるまで見込みを出せず、決めた後は、その単価で計算する`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        val session = visit(patient)
        request(session, mapOf("procedureCode" to "6"))
        for (refusal in listOf(clerk.refusedQuery("previewCostEstimate", "sessionId" to session, select = PREVIEW), clerk.refused("saveCostEstimate", "input" to estimateInput(patient, "sessionId" to session), select = "currentAmount"))) {
            assertRule("BR-479", refusal)
            assertEquals("保険のない患者の単価を、設定で決めてください", refusal.reasons.single())
        }
        clerk.price("99", "2026-01-01", "2026-06-14")
        clerk.price("20", "2026-06-15")
        val shown = preview(session)
        assertEquals(listOf("false", "日本の公的な保険なし"), listOf("hasJapaneseInsurance", "insuranceName").map(shown::text))
        assertEquals(listOf("20", "170", "3400"), listOf("yenPerPoint", "points", "calculatedAmount").map { shown.yen(it) })
        assertEquals("3400", save(patient, "sessionId" to session).also { finish(session) }.let { clerk.query("costEstimates", "patientId" to patient, select = COST_ESTIMATE).rows.single() }.yen("currentAmount"))
    }

    @Test
    fun `BR-480 日本の保険があれば、話す言語や単価の設定にかかわらず、1 点 10 円で計算する`(): Unit = with(OutpatientScene(this)) {
        clerk.price("30")
        val patient = clinic.patient()
        clinic.insurance(patient)
        clerk.mutate("savePatientLanguage", "patientId" to patient, "input" to mapOf("spokenLanguage" to "英語", "needsInterpreter" to true), select = "patientId")
        val session = visit(patient)
        request(session, mapOf("procedureCode" to "6"))
        val shown = preview(session)
        assertEquals(listOf("10", "510"), listOf("yenPerPoint", "calculatedAmount").map { shown.yen(it) })
    }

    @Test
    fun `UC-103 A4 限度額適用の登録があれば、自己負担の上限を示す`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        clinic.insurance(patient)
        clerk.mutate("saveCeilingAmount", "patientId" to patient, "input" to mapOf("incomeCategory" to "区分ウ", "validFrom" to "2026-04-01"), select = "id")
        val session = visit(patient)
        request(session, mapOf("procedureCode" to "8"))
        assertContains(preview(session).strings("problems").joinToString(), "上限を示せません")
        clerk.mutate("updateCopaymentLimits", "effectiveFrom" to "2026-06-01", "rows" to listOf(mapOf("ageGroup" to "70歳未満", "incomeCategory" to "区分ウ", "baseAmount" to "3000")), select = "id")
        val shown = preview(session)
        assertEquals(listOf("3000", "3000"), listOf("burdenLimit", "calculatedAmount").map { shown.yen(it) })
    }

    @Test
    fun `UC-103 BR-482 入院の見込みは、入院した日からの、退院日までの概算と同じ額になる`(): Unit = with(InpatientScene(this)) {
        fees()
        val patient = clinic.patient()
        clinic.insurance(patient)
        val stay = admit(patient)
        treat(stay, "6")
        meal(stay)
        test(stay, "2026-06-16")
        val shown = preview(stay, "2026-06-17")
        val estimate = clerk.query("estimateInpatientCharges", "hospitalizationId" to stay, "through" to "2026-06-17", select = "totalAmount months { points }")
        assertEquals(estimate.yen("totalAmount"), shown.yen("calculatedAmount"))
        assertEquals("3070", shown.yen("points"), "入院料 3 日と処置")
        assertEquals(setOf("架空の処置", "食事"), shown.strings("contents").toSet())
        assertContains(shown.strings("problems").single(), "「架空の検査」は、まだ行っていないか")
        assertEquals("外来の受診か入院の、どちらか一つを選んでください", clerk.refusedQuery("previewCostEstimate", select = PREVIEW).reasons.single())
        assertContains(clerk.refusedQuery("previewCostEstimate", "hospitalizationId" to stay, select = PREVIEW).reasons.single(), "いつまで")
    }

    @Test
    fun `BR-479 保険のない入院患者の見込みも、自院の単価で計算し、保険外の費用はそのまま足す`(): Unit = with(InpatientScene(this)) {
        val patient = clinic.patient()
        val stay = admit(patient)
        assertRule("BR-479", clerk.refusedQuery("previewCostEstimate", "hospitalizationId" to stay, "through" to "2026-06-16", select = PREVIEW))
        clerk.price("25.5")
        val shown = preview(stay, "2026-06-16")
        assertEquals(listOf("25.5", "2000", "51000"), listOf("yenPerPoint", "points", "calculatedAmount").map { shown.yen(it) })
        clerk.mutate("saveCostEstimate", "input" to estimateInput(patient, "hospitalizationId" to stay, "highAmount" to "60000"), select = COST_ESTIMATE)
        assertContains(clerk.refused("cancelHospitalization", "id" to stay).reasons.joinToString(), "費用の見込み")
        import(stay, "2026-06-15", "2026-06-15")
        assertEquals("25500" to "false", clerk.query("costEstimates", "patientId" to patient, select = COST_ESTIMATE).rows.single().let { it.yen("currentAmount") to it.text("isNearLimit") })
    }

    @Test
    fun `UC-103 手順 7 伝えた額、日時、伝えた人、患者の答えを、新しい順に残す`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        clinic.insurance(patient)
        val session = visit(patient)
        save(patient, "sessionId" to session, "answer" to "考えたい")
        at("2026-06-15T11:00")
        save(patient, "sessionId" to session, "answer" to "医師と相談する", "language" to "中国語（簡体）")
        val all = clerk.query("costEstimates", "patientId" to patient, select = COST_ESTIMATE).rows
        assertEquals(listOf<String?>("医師と相談する", "考えたい"), all.map { it["estimate"].text("answer") })
        val last = all.first()["estimate"]
        assertEquals(listOf("中国語（簡体）", "${clerk.staffId}", "架空の検査"), listOf("language", "presentedBy", "contents").map(last::text))
        assertTrue(last.text("presentedAt")!!.startsWith("2026-06-15T"))
        assertEquals(listOf("3000", "3000", "5000"), listOf("calculatedAmount", "lowAmount", "highAmount").map { last.yen(it) })
        assertEquals("0", all.first().yen("currentAmount"), "まだ会計がない")
    }

    @Test
    fun `BR-481 幅の上が下より小さいもの、1 円未満の額、ほかの患者の受診では残せない`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        clinic.insurance(patient)
        val session = visit(patient)
        fun refusal(vararg more: Pair<String, Any?>) = clerk.refused("saveCostEstimate", "input" to estimateInput(patient, "sessionId" to session, *more), select = "currentAmount")
        assertRule("BR-481", refusal("highAmount" to "2999"))
        for (wrong in listOf("highAmount" to "5000.5", "lowAmount" to "-1", "contents" to " ", "language" to "", "sessionId" to null, "sessionId" to visit(clinic.patient(), "2026-06-15T11:00:00+09:00"))) refusal(wrong)
        assertEquals(0, clerk.query("costEstimates", "patientId" to patient, select = COST_ESTIMATE).size())
    }

    @Test
    fun `UC-103 A2 いまの会計が、伝えた上の額の 8 割を超えると示す`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        clinic.insurance(patient)
        val session = visit(patient)
        request(session, mapOf("procedureCode" to "6"))
        save(patient, "sessionId" to session, "lowAmount" to "500", "highAmount" to "638")
        save(patient, "sessionId" to session, "lowAmount" to "500", "highAmount" to "637")
        finish(session)
        val shown = clerk.query("costEstimates", "patientId" to patient, select = COST_ESTIMATE).rows
        assertEquals(listOf<String?>("510", "510"), shown.map { it.yen("currentAmount") })
        assertEquals(listOf<String?>("true", "false"), shown.map { it.text("isNearLimit") }, "8 割は 509.6 円と 510.4 円")
    }

    @Test
    fun `BR-479 単価の期間は重ならず、見込みに使った単価は、終了日だけを変えられて、消せない`(): Unit = with(OutpatientScene(this)) {
        val price = clerk.price("20").recordId
        assertRule("BR-479", clerk.refusedPrice("30", "2027-04-01"))
        for ((yen, from, to) in listOf(Triple("0", "2025-01-01", "2025-01-31"), Triple("1000.01", "2025-01-01", "2025-01-31"), Triple("1.005", "2025-01-01", "2025-01-31"), Triple("20", "2025-02-01", "2025-01-31"))) assertRule("BR-479", clerk.refusedPrice(yen, from, to))
        clerk.price("21", id = price)
        val patient = clinic.patient()
        save(patient, "sessionId" to visit(patient))
        assertRule("BR-479", clerk.refusedPrice("22", id = price))
        assertRule("BR-479", clerk.refusedPrice("21", to = "2026-06-14", id = price))
        assertRule("BR-479", clerk.refused("deleteSelfPayStandard", "id" to price))
        clerk.price("21", to = "2027-03-31", id = price)
        val next = clerk.price("30", "2027-04-01").recordId
        assertEquals(listOf("30", "21"), clerk.query("selfPayStandards", select = "yenPerPoint").rows.map { it.yen("yenPerPoint") })
        clerk.mutate("deleteSelfPayStandard", "id" to next)
        assertEquals("FORBIDDEN", clinic.staff().refusedPrice("30", "2027-04-01").code)
    }

    @Test
    fun `UC-103 ほかの医療機関の単価、受診、見込みは見えない`() {
        val scene = OutpatientScene(this)
        val patient = scene.clinic.patient()
        scene.clinic.insurance(patient)
        val session = scene.visit(patient)
        val price = scene.clerk.price("20").recordId
        val other = clinic().admin
        assertEquals(0, other.query("selfPayStandards", select = "id").size())
        assertEquals("NOT_FOUND", other.refused("deleteSelfPayStandard", "id" to price).code)
        assertEquals("NOT_FOUND", other.refusedQuery("previewCostEstimate", "sessionId" to session, select = PREVIEW).code)
        assertEquals("NOT_FOUND", other.refusedQuery("costEstimates", "patientId" to patient, select = COST_ESTIMATE).code)
        assertFalse(other.price("20").isNull)
        assertNull(scene.preview(session).yen("burdenLimit"))
    }
}
