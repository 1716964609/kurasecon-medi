package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import tools.jackson.databind.JsonNode

/** 薬は架空のもの。薬価と答えは、UC-060 の計算例（BR-161～163）の値 */
class Uc060SpecialChargesTest : KuraseconTest() {
    private val special = "kind medicineNames rawAmount amount taxAmount total"
    private val select = "accounting { id status } units { unit { points times costInvocationId } items { name item { id } } } totalPoints insuranceAmount privateAmount patientAmount specialCharges { $special } " +
        "problems { severity message } canConfirm"

    private fun JsonNode.yen(name: String) = text(name)?.toBigDecimal()?.stripTrailingZeros()?.toPlainString()
    private fun JsonNode.charges() = this["specialCharges"].rows.map { listOf(it.text("kind"), it.yen("amount"), it.yen("taxAmount")) }

    private inner class Case(on: String) {
        init {
            at("${on}T09:00")
        }

        val scene = OutpatientScene(this@Uc060SpecialChargesTest)
        val clinic = scene.clinic
        val ointment = clinic.medicine("10", "架空の軟膏", form = "外用", unit = "g")
        val branded = clinic.medicine("11", "架空の先発品")
        val patient = clinic.patient().also { clinic.insurance(it) }
        val session = scene.visit(patient, "${on}T10:00:00+09:00")

        init {
            scene.clerk.mutate(
                "updateOtcSimilarMedicines", "effectiveFrom" to "2027-03-01",
                "rows" to listOf(otc("1", "4.13", "12.37"), otc("10", "2.98", "8.92"), otc("11", "25.00", "75.00")), select = "id",
            )
            scene.clerk.mutate(
                "updateLongListedMedicines", "effectiveFrom" to "2026-06-01",
                "rows" to listOf(mapOf("medicineCode" to "11", "highestGenericPrice" to "49.30", "halfDifference" to "25.35", "insuredPrice" to "74.65")), select = "id",
            )
        }

        private fun otc(code: String, quarter: String, insured: String) = mapOf("medicineCode" to code, "quarterPrice" to quarter, "insuredPrice" to insured)

        fun item(medicine: Long, dose: String = "2", judgement: Map<String, Any?>? = null, isWanted: Boolean = false) =
            mapOf("facilityMedicineId" to medicine, "dose" to dose, "otcJudgement" to judgement, "genericSubstitution" to if (isWanted) "患者希望" else null)

        fun rp(vararg items: Map<String, Any?>, days: Int? = 30, form: String = "内用") = mapOf<String, Any?>("dosageForm" to form, "days" to days, "usageNote" to "架空の用法", "items" to items.toList())

        /** 診察を終え、薬剤料だけの会計にする */
        fun account(): JsonNode {
            scene.finish(session)
            val id = scene.accounting(session)["accounting"].recordId
            return scene.clerk.mutate("changeVisitKind", "sessionAccountingId" to id, "visitKind" to "なし", select = select)
        }

        fun view() = scene.clerk.query("sessionAccounting", "sessionId" to session, select = select)
    }

    private val pays = mapOf("result" to "○")
    private val exempt = mapOf("result" to "―", "exemptReason" to "がん", "evidence" to "架空の紹介状")

    @Test
    fun `BR-161 BR-160 UC-060 計算例 1 特別の料金 250 円と保険の自己負担 180 円に分ける`(): Unit = with(Case("2027-03-10")) {
        scene.prescribe(session, rp(item(scene.medicines[0], judgement = pays)))
        val view = account()
        assertEquals(listOf(listOf<String?>("一部保険外療養", "250", "0")), view.charges())
        assertEquals("247.8", view["specialCharges"].rows.single().yen("rawAmount"), "端数処理は合計してから行う")
        // 残りの価格 12.37 円 × 2 錠 = 24.74 円 → 1 日 2 点 × 30 日
        assertEquals(listOf("60", "180", "0", "430"), listOf(view.text("totalPoints"), view.yen("insuranceAmount"), view.yen("privateAmount"), view.yen("patientAmount")))
        assertEquals("架空の薬1（類）", view["units"].rows.single()["items"].rows.single().text("name"), "薬名の後に印を付ける")
    }

    @Test
    fun `BR-162 UC-060 計算例 2 外用薬は、調剤した全量で計算する`(): Unit = with(Case("2027-03-10")) {
        scene.prescribe(session, rp(item(ointment, dose = "50", judgement = pays), days = null, form = "外用"))
        val view = account()
        assertEquals(listOf(listOf<String?>("一部保険外療養", "150", "0")) to listOf("140", "290"), view.charges() to listOf(view.yen("insuranceAmount"), view.yen("patientAmount")))
    }

    @Test
    fun `BR-163 UC-060 長期収載品は、2027-02-28 までは点数に換算して計算し、消費税を加える`(): Unit = with(Case("2027-02-28")) {
        val order = scene.prescribe(session, rp(item(branded, isWanted = true)))
        val estimate = scene.doctor.query("prescriptionSpecialCharges", "orderId" to order, select = special).rows.single()
        assertEquals("1650", estimate.yen("total"), "UC-034 A1：会計の前でも、差額が分かる")
        val view = account()
        // 差額の二分の一 25.35 円 × 2 錠 = 50.7 円 → 5 点 × 30 日 = 1,500 円、消費税 150 円。保険は 74.65 円 × 2 錠 → 15 点 × 30 日の 3 割 = 1,350 円
        assertEquals(listOf(listOf<String?>("長期収載品", "1500", "150")), view.charges())
        assertEquals("1350" to "3000", view.yen("insuranceAmount") to view.yen("patientAmount"))
        assertEquals("架空の先発品（選）", view["units"].rows.single()["items"].rows.single().text("name"))
    }

    @Test
    fun `BR-164 UC-060 長期収載品は、2027-03-01 からは投与総量を掛けて 10 円単位にし、消費税を加える`(): Unit = with(Case("2027-03-01")) {
        scene.prescribe(session, rp(item(branded, judgement = exempt, isWanted = true), days = 31))
        // 25.35 円 × 2 錠 × 31 日 = 1,571.7 円 → 1,570 円、消費税 157 円
        assertEquals(listOf(listOf<String?>("長期収載品", "1570", "157")), account().charges())
    }

    @Test
    fun `BR-165 UC-060 「○」なら一部保険外療養だけ、「―」で患者が先発品を希望したときだけ長期収載品の料金を徴収する`(): Unit = with(Case("2027-03-10")) {
        fun kinds(judgement: Map<String, Any?>, isWanted: Boolean): List<String?> {
            val order = scene.prescribe(session, rp(item(branded, judgement = judgement, isWanted = isWanted)))
            return scene.clerk.query("prescriptionSpecialCharges", "orderId" to order, select = special).rows.map { it.text("kind") }
        }
        assertEquals(listOf<String?>("一部保険外療養"), kinds(pays, isWanted = true))
        assertEquals(listOf<String?>("長期収載品"), kinds(exempt, isWanted = true))
        assertEquals(emptyList<String?>(), kinds(exempt, isWanted = false))
        assertEquals(listOf<String?>("一部保険外療養", "長期収載品"), account().charges().map { it[0] })
    }

    @Test
    fun `UC-060 A2 同じ処方に 2 種類の料金があれば、別々に端数処理し、長期収載品だけに消費税を加える`(): Unit = with(Case("2027-03-10")) {
        scene.prescribe(session, rp(item(scene.medicines[0], judgement = pays)), rp(item(branded, judgement = exempt, isWanted = true)), rp(item(ointment, dose = "50", judgement = pays), days = null, form = "外用"))
        val view = account()
        // 一部保険外療養：247.8 + 149 = 396.8 円 → 400 円。長期収載品：25.35 円 × 60 錠 = 1,521 円 → 1,520 円、消費税 152 円
        assertEquals(setOf(listOf<String?>("一部保険外療養", "400", "0"), listOf("長期収載品", "1520", "152")), view.charges().toSet())
        val more = "invoice { amount specialCharges { kind amount taxAmount } }"
        val invoice = scene.clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to view["accounting"].recordId, select = "sessionAccounting { $more }")["sessionAccounting"]["invoice"]
        assertEquals(view.yen("patientAmount") to 2, invoice.yen("amount") to invoice["specialCharges"].size(), "請求にも、2 種類を分けて入れる")
    }

    @Test
    fun `UC-060 別の処方の料金は、処方ごとに端数処理する`(): Unit = with(Case("2027-03-10")) {
        repeat(2) { scene.prescribe(session, rp(item(scene.medicines[0], judgement = pays))) }
        assertEquals(listOf<String?>("250", "250"), account().charges().map { it[1] })
    }

    @Test
    fun `UC-060 A1 院外処方では、特別の料金を計算しない`(): Unit = with(Case("2027-03-10")) {
        val order = scene.prescribe(session, rp(item(scene.medicines[0], judgement = pays)), dispensing = "院外")
        assertEquals(0, scene.doctor.query("prescriptionSpecialCharges", "orderId" to order, select = special).size())
        assertEquals(emptyList<List<String?>>(), account().charges())
    }

    @Test
    fun `UC-060 A3 薬剤料を算定しないとき、特別の料金も計算しない`(): Unit = with(Case("2027-03-10")) {
        scene.prescribe(session, rp(item(scene.medicines[0], judgement = pays)))
        account()
        val unit = scene.accounting(session)["units"].rows.single()["unit"].recordId
        val view = scene.clerk.mutate("updateCalculationUnit", "calculationUnitId" to unit, "input" to mapOf("claimType" to "算定しない"), select = select)
        assertEquals(0, view.charges().size)
        assertEquals("0", view.yen("patientAmount"))
    }

    @Test
    fun `BR-166 UC-060 特別の料金は高額療養費の合計に含めず、上限に達しても徴収する`(): Unit = with(Case("2027-03-10")) {
        scene.clerk.mutate("updateCopaymentLimits", "effectiveFrom" to "2027-01-01", "rows" to listOf(mapOf("ageGroup" to "70歳未満", "incomeCategory" to "区分ウ", "baseAmount" to "100")), select = "id")
        scene.clerk.mutate("saveCeilingAmount", "patientId" to patient, "input" to mapOf("incomeCategory" to "区分ウ", "validFrom" to "2027-03-01"), select = "id")
        scene.prescribe(session, rp(item(scene.medicines[0], judgement = pays)))
        val view = account()
        assertEquals(listOf("100", "350"), listOf(view.yen("insuranceAmount"), view.yen("patientAmount")))
    }

    @Test
    fun `UC-060 判断がない対象薬は赤の問題にし、判断すると取り込み直して計算する`(): Unit = with(Case("2027-03-10")) {
        val order = scene.prescribe(session, rp(item(scene.medicines[0])))
        val before = account()
        assertContains(before["problems"].rows.first().text("message")!!, "BR-087")
        assertEquals("false", before.text("canConfirm"))
        at("2027-03-10T11:00")
        val content = "content { ... on Prescription { rps { items { item { id } } } } }"
        val target = scene.doctor.query("order", "id" to order, select = content)["content"]["rps"].rows.single()["items"].rows.single()["item"].recordId
        scene.doctor.mutate("judgeOtcSimilar", "orderRpItemId" to target, "input" to pays, select = "order { id }")
        drainQueue()
        val conflicted = scene.accounting(session)
        assertEquals(1, conflicted["conflicts"].size())
        scene.handle(conflicted, order, "初期化して取り込み直す")
        assertEquals(listOf<String?>("250") to "true", view().charges().map { it[1] } to view().text("canConfirm"))
    }

    @Test
    fun `UC-060 特別の料金がかかる薬の名前、印、理由を、レセプトの摘要に送る`(): Unit = with(Case("2027-03-10")) {
        scene.prescribe(session, rp(item(scene.medicines[0], judgement = pays)), rp(item(branded, judgement = exempt, isWanted = true)))
        drainQueue()
        val remarks = scene.clerk.query("receiptRemarks", "patientId" to patient, select = "text").rows.map { it.text("text")!! }
        assertContains(remarks, "一部保険外療養　架空の薬1（類）")
        assertContains(remarks, "長期収載品の選定療養　架空の先発品（選）　理由：患者の希望")
        assertContains(remarks, "一部保険外療養の費用の徴収なし　架空の先発品　理由：がん")
    }

    @Test
    fun `UC-060 ほかの医療機関の処方の料金は見えない`(): Unit = with(Case("2027-03-10")) {
        val order = scene.prescribe(session, rp(item(scene.medicines[0], judgement = pays)))
        assertEquals("NOT_FOUND", clinic("架空の別の病院").admin.refusedQuery("prescriptionSpecialCharges", "orderId" to order, select = special).code)
    }
}
