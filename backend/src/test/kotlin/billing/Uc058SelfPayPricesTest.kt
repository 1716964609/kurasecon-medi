package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

private const val UNDECIDED = "保険のない患者の単価が決まっていません"
private const val OUTPATIENT_CHARGES = "patientAmount insuranceAmount charges { insuranceName points medicalCost burdenRate isLimited amount yenPerPoint } invoice { amount }"
private const val INPATIENT_CHARGES = "charges { insuranceName points dpcPoints medicalCost burdenRate insuranceAmount yenPerPoint }"

/** 保険のない患者の会計（BR-479）。点数と単価は、すべて架空の値 */
class Uc058SelfPayPricesTest : KuraseconTest() {
    private fun JsonNode.yen(name: String) = text(name)!!.toBigDecimal().stripTrailingZeros().toPlainString()
    private fun User.price(yen: String, from: String = "2026-04-01", to: String? = null, id: Long? = null) =
        mutate("saveSelfPayStandard", "id" to id, "input" to mapOf("yenPerPoint" to yen, "validFrom" to from, "validTo" to to), select = "id").recordId
    private fun User.refusedPrice(yen: String, to: String? = null, id: Long) =
        refused("saveSelfPayStandard", "id" to id, "input" to mapOf("yenPerPoint" to yen, "validFrom" to "2026-04-01", "validTo" to to), select = "id")

    private fun OutpatientScene.id(session: Long) = accounting(session)["accounting"].recordId
    private fun OutpatientScene.charges(session: Long) = clerk.query("sessionAccounting", "sessionId" to session, select = OUTPATIENT_CHARGES)
    private fun OutpatientScene.confirm(session: Long) = clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to id(session), select = "difference sessionAccounting { $OUTPATIENT_CHARGES }")["sessionAccounting"]
    private fun OutpatientScene.cancel(session: Long) = clerk.mutate("cancelAccountingConfirmation", "sessionAccountingId" to id(session), select = OUTPATIENT_CHARGES)
    private fun OutpatientScene.preview(session: Long) = clerk.query("previewCostEstimate", "sessionId" to session, select = "yenPerPoint points calculatedAmount problems")
    private fun InpatientScene.charges(stay: Long) = clerk.query("costCalendar", "id" to calendarId(stay), select = INPATIENT_CHARGES)["charges"].rows

    /** 初診料 100 点と検査 55 点。1 点 13 円では 2,015 円で、10 円未満を四捨五入する */
    private fun OutpatientScene.tested(patient: Long = clinic.patient()): Long = visit(patient).also { request(it, mapOf("procedureCode" to "7")) }

    @Test
    fun `UC-058 BR-479 保険のない患者では、見込み、会計、請求、領収書、明細書、旅行保険の明細の額が、1 円も違わない`(): Unit = with(OutpatientScene(this)) {
        clerk.price("13")
        val session = tested()
        val estimated = preview(session)
        assertEquals(listOf("13", "155", "2020"), listOf("yenPerPoint", "points", "calculatedAmount").map { estimated.yen(it) })
        finish(session)
        assertEquals(emptyList(), accounting(session).messages("黄").filter { it == UNDECIDED })
        val confirmed = confirm(session)
        assertEquals(listOf("2020", "2020", "2020"), listOf(confirmed.yen("patientAmount"), confirmed.yen("insuranceAmount"), confirmed["invoice"].yen("amount")))
        assertEquals(listOf("155", "2015", "10", "2020", "13"), confirmed["charges"].rows.single().let { charge -> listOf("points", "medicalCost", "burdenRate", "amount", "yenPerPoint").map { charge.yen(it) } })
        val invoice = clerk.query("sessionPayments", "sessionId" to session, select = "invoice { invoice { id } }")["invoice"]["invoice"].recordId
        val method = clerk.mutate("registerPaymentMethod", "input" to mapOf("name" to "架空の現金", "sortOrder" to 1), select = "id").recordId
        clerk.mutate("registerPayment", "invoiceId" to invoice, "input" to mapOf("amount" to "2020", "paymentMethodId" to method), select = "pastUnpaid")
        val documents = clerk.query("outpatientDocuments", "sessionId" to session, "kinds" to listOf("領収書", "明細書"), select = "receipt { totalAmount balance charges { amount yenPerPoint } } statement { insuranceAmount }")
        assertEquals(listOf("2020", "0"), listOf("totalAmount", "balance").map { documents["receipt"].yen(it) })
        assertEquals("2020" to "13", documents["receipt"]["charges"].rows.single().let { it.yen("amount") to it.yen("yenPerPoint") })
        assertEquals("2020", documents["statement"].yen("insuranceAmount"))
        val travel = clerk.query("travelInsuranceStatement", "sessionId" to session, select = "lines { amount } totalAmount paidAmount")
        assertEquals("2020" to "2020", travel.yen("totalAmount") to travel.yen("paidAmount"))
        assertEquals(2020, travel["lines"].rows.sumOf { it.yen("amount").toInt() })
    }

    @Test
    fun `UC-058 BR-479 単価を決めていない日は 1 点 10 円で計算し、黄の問題を出し、会計は止めない`(): Unit = with(OutpatientScene(this)) {
        clerk.price("13", "2026-06-16")
        val session = tested()
        finish(session)
        assertContains(accounting(session).messages("黄"), UNDECIDED)
        val confirmed = confirm(session)
        assertEquals("1550" to "10", confirmed["invoice"].yen("amount") to confirmed["charges"].rows.single().yen("yenPerPoint"))
    }

    @Test
    fun `UC-059 BR-479 確定した請求の額は、後から単価を登録しても変えず、取り消して確定し直すと、診療日の単価で計算し直す`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        val session = tested(patient)
        finish(session)
        confirm(session)
        val waiting = visit(patient, "2026-06-15T14:00:00+09:00", purpose = "架空の目的")
        finish(waiting)
        assertContains(accounting(waiting).messages("黄"), UNDECIDED)
        clerk.price("13")
        assertEquals(listOf("1550", "1550", "10"), charges(session).let { listOf(it.yen("patientAmount"), it["invoice"].yen("amount"), it["charges"].rows.single().yen("yenPerPoint")) })
        assertEquals("確定", accounting(session)["accounting"].text("status"))
        assertContains(accounting(session).messages("黄"), UNDECIDED, "1 点 10 円で請求した理由が分かる")
        assertFalse(UNDECIDED in accounting(waiting).messages("黄"), "まだ請求していない会計からは消える")
        assertEquals("13", charges(waiting)["charges"].rows.single().yen("yenPerPoint"))
        assertEquals("2020", cancel(session).yen("patientAmount"))
        assertEquals("2020", confirm(session)["invoice"].yen("amount"))
        assertFalse(UNDECIDED in accounting(session).messages("黄"))
    }

    @Test
    fun `UC-058 BR-480 保険を使う分と使わない分が混ざる会計では、使わない分だけに自院の単価を使い、ほかの額は変えない`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        clinic.insurance(patient)
        clerk.mutate("registerAccidentInsurance", "patientId" to patient, "input" to mapOf("kind" to "短期給付", "accidentType" to "業務災害"), select = "id")
        val session = visit(patient)
        request(session, mapOf("procedureCode" to "6"), mapOf("procedureCode" to "7"))
        finish(session)
        act("splitCalculationItems", "calculationItemIds" to listOf(accounting(session).itemId("架空の処置")), "insuranceCombinationId" to clinic.combination(patient, "労災"))
        act("splitCalculationItems", "calculationItemIds" to listOf(accounting(session).itemId("架空の検査")), "insuranceCombinationId" to clinic.combination(patient, "自費"))
        fun shown() = charges(session)["charges"].rows.associate { charge -> charge.text("insuranceName") to listOf("points", "medicalCost", "amount", "yenPerPoint").map { charge.yen(it) } }
        val before = shown()
        assertEquals(mapOf<String?, List<String>>("協会" to listOf("100", "1000", "300", "10"), "労災" to listOf("70", "840", "0", "12"), "自費" to listOf("55", "550", "550", "10")), before)
        clerk.price("25")
        assertEquals(before + ("自費" to listOf("55", "1375", "1380", "25")), shown())
    }

    @Test
    fun `UC-082 BR-479 自賠責の分は、自院の単価を登録しても 1 円も変わらず、自賠責の 1 点の額を示す`(): Unit = with(LiabilityScene(this)) {
        val session = visit()
        add(session, mapOf("procedureCode" to "6"))
        fun shown() = clerk.query("sessionAccounting", "sessionId" to session, select = OUTPATIENT_CHARGES)["charges"].rows.single { it.text("insuranceName")!!.startsWith("自賠責") }
        val before = shown()
        clerk.price("25")
        assertEquals(before, shown())
        assertEquals("12", before.yen("yenPerPoint"))
    }

    @Test
    fun `BR-479 会計に使った単価は、終了日だけを変えられて、消せず、確定を取り消すと直せる`(): Unit = with(OutpatientScene(this)) {
        val price = clerk.price("13")
        val session = tested()
        finish(session)
        clerk.price("14", id = price)
        confirm(session)
        assertRule("BR-479", clerk.refusedPrice("15", id = price))
        assertRule("BR-479", clerk.refusedPrice("14", to = "2026-06-14", id = price))
        assertRule("BR-479", clerk.refused("deleteSelfPayStandard", "id" to price))
        clerk.price("14", to = "2026-06-15", id = price)
        assertEquals("2170", charges(session)["invoice"].yen("amount"))
        cancel(session)
        clerk.price("15", id = price)
        assertEquals("2330", confirm(session)["invoice"].yen("amount"))
        cancel(session)
        clerk.mutate("deleteSelfPayStandard", "id" to price)
    }

    @Test
    fun `UC-066 BR-479 保険のない患者の入院でも、同じ期間の見込みと請求が一致する`(): Unit = with(InpatientScene(this)) {
        fees()
        val price = clerk.price("13.5")
        val stay = admit(clinic.patient())
        treat(stay, "6", "7")
        meal(stay)
        discharge(stay)
        import(stay, "2026-06-15", "2026-06-15")
        val estimated = clerk.query("previewCostEstimate", "hospitalizationId" to stay, "through" to "2026-06-15", select = "yenPerPoint points calculatedAmount")
        assertFalse(calendar(stay).messages().contains(UNDECIDED))
        val created = create(stay)
        // 1,125 点 × 13.5 円は 15,187.5 円。10 円未満を四捨五入する
        assertEquals(listOf("1125", "15190"), listOf("totalPoints", "insuranceAmount").map { created["invoice"]["invoice"].yen(it) })
        assertEquals(estimated.yen("calculatedAmount"), created.amount())
        assertEquals("13.5", charges(stay).single().yen("yenPerPoint"))
        assertRule("BR-479", clerk.refused("deleteSelfPayStandard", "id" to price))
        assertEquals(created.amount(), confirm(created.invoiceId())[0].amount())
        assertEquals(created.amount(), print(created.invoiceId())["documents"].rows.single().yen("totalAmount"))
    }

    @Test
    fun `UC-066 BR-479 単価を決めずに作った入院の請求は、確定していれば額を変えず、確定していなければ作り直してもらう`(): Unit = with(InpatientScene(this)) {
        val (billed, waiting) = List(2) { finished(patient = clinic.patient()) }
        assertContains(calendar(billed).messages("2026-06-15"), UNDECIDED)
        confirm(create(billed).invoiceId())
        val created = create(waiting)
        clerk.price("13")
        assertEquals("10000" to "10", charges(billed).single().let { it.yen("insuranceAmount") to it.yen("yenPerPoint") })
        assertEquals("作成済み", stateOf(billed))
        assertRule("BR-479", clerk.refused("confirmInpatientInvoices", "invoiceIds" to listOf(created.invoiceId()), select = INPATIENT_INVOICE))
        clerk.mutate("cancelInpatientInvoice", "invoiceId" to created.invoiceId(), select = INPATIENT_INVOICE)
        assertEquals("13000", confirm(create(waiting).invoiceId())[0].amount())
    }

    @Test
    fun `UC-066 BR-479 月の途中で単価が変わる入院は、単価ごとに分けて計算し、見込みも同じ額になる`(): Unit = with(InpatientScene(this)) {
        clerk.price("13", to = "2026-06-15")
        clerk.price("20", "2026-06-16")
        val stay = admit(clinic.patient())
        at("2026-06-17T10:00")
        discharge(stay)
        import(stay, "2026-06-15", "2026-06-17")
        assertEquals(listOf(listOf("1000", "13", "13000"), listOf("2000", "20", "40000")), charges(stay).map { charge -> listOf("points", "yenPerPoint", "insuranceAmount").map { charge.yen(it) } })
        val estimated = clerk.query("previewCostEstimate", "hospitalizationId" to stay, "through" to "2026-06-17", select = "calculatedAmount problems")
        assertEquals("53000", estimated.yen("calculatedAmount"))
        assertTrue(estimated["problems"].rows.any { "期間の途中で単価が変わります（13 円、20 円）" in it.asString() })
        assertEquals("53000", confirm(create(stay).invoiceId())[0].amount())
    }

    @Test
    fun `UC-063 BR-479 月の途中で単価が変わると、DPC の包括の点数も日数の割合で分け、合計の点数は変えない`(): Unit = with(DpcScene(this)) {
        clerk.price("10", to = "2026-06-15")
        clerk.price("20", "2026-06-16")
        val stay = admit(clinic.patient().also { disease(it, "1", "医療資源を最も投入") })
        decide(stay)
        treat(stay, "6")
        at("2026-06-16T09:00")
        treat(stay, "6")
        discharge(stay)
        confirm(stay)
        clerk.mutate("importInpatientCosts", "hospitalizationId" to stay, "from" to "2026-06-15", "to" to "2026-06-16", select = "id")
        val calendar = clerk.query("costCalendars", "hospitalizationId" to stay, select = "id").rows.single().recordId
        val charges = clerk.query("costCalendar", "id" to calendar, select = INPATIENT_CHARGES)["charges"].rows
        // 2 日で 7,533 点（BR-177 のテストと同じ）。割り切れない 1 点は、初めの分に足す
        assertEquals(listOf(listOf("3767", "10", "37670"), listOf("3766", "20", "75320")), charges.map { charge -> listOf("dpcPoints", "yenPerPoint", "medicalCost").map { charge.yen(it) } })
    }
}
