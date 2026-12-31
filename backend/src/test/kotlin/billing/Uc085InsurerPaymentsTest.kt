package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.karte.Accidents
import com.sunlightjetrans.kurasecon.medi.karte.TRAFFIC_ACCIDENT
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

const val INSURER_PAYMENT = "payment { id amount paidOn transferName canceledPaymentId } insurer { name } staffName isCanceled allocations { statement { id status } patient { patientNumber } amount }"
const val COLLECTION = "month { statement { id status shortfallHandling } collection { paidAmount remainingAmount overpaidAmount lateDays delay needsHandling payments { amount isCanceled payment { id } } } }"
private const val PATIENT_INVOICE = "scope state session { id } calendar { id } accidentStatement { id } invoice { amount paidAmount invoice { id status } }"

/** 送った明細書（11,432 円、入金予定日 2026-08-31）を持つ場面 */
class PaymentScene(test: KuraseconTest) {
    val scene = StatementScene(test).ready()
    val clerk = scene.clerk
    val insurer = scene.claims().single()["insurer"].recordId
    val statement = with(scene) { confirm().statementId() }

    init {
        send(statement)
    }

    fun send(id: Long) = clerk.mutate("recordStatementSent", "id" to id, "on" to "2026-07-06", select = "status")
    fun input(amount: Int, allocations: Map<Long, Int> = mapOf(statement to amount), vararg more: Pair<String, Any?>) =
        mapOf("autoInsurerId" to insurer, "paidOn" to "2026-07-06", "amount" to "$amount", "allocations" to allocations.map { mapOf("statementId" to it.key, "amount" to "${it.value}") }) + more
    fun pay(amount: Int, allocations: Map<Long, Int> = mapOf(statement to amount)): JsonNode = clerk.mutate("registerInsurerPayment", "input" to input(amount, allocations), select = INSURER_PAYMENT)
    fun refuse(input: Map<String, Any?>) = clerk.refused("registerInsurerPayment", "input" to input, select = "isCanceled")
    fun cancel(payment: JsonNode) = clerk.mutate("cancelInsurerPayment", "id" to payment["payment"].recordId, select = INSURER_PAYMENT)
    fun settle(handling: String, reason: String = "架空の理由") = clerk.mutate("settleStatementDifference", "id" to statement, "handling" to handling, "reason" to reason, select = "status shortfallHandling shortfallReason shortfallInvoiceId")
    fun refuseSettle(handling: String, reason: String = "架空の理由") = clerk.refused("settleStatementDifference", "id" to statement, "handling" to handling, "reason" to reason, select = "id")
    fun claim() = clerk.query("insurerClaims", select = COLLECTION).rows.first { it["month"]["statement"].text("id") == "$statement" }["month"]
    fun amounts() = claim()["collection"].let { all -> listOf("paidAmount", "remainingAmount", "overpaidAmount").map { all.text(it)!!.toBigDecimal().toInt() } }
    fun status() = claim()["statement"].text("status")

    /** 同じ保険会社に送った、別の患者の明細書。9,716 円 */
    fun another(): Long = with(scene.certificates) {
        val patient = base.clinic.patient()
        val accident = Accidents.register(clerk, patient)["accident"].recordId
        val company = clerk.mutate("addAccidentInsurer", "accidentId" to accident, "input" to Accidents.link(insurer), select = TRAFFIC_ACCIDENT)["insurers"].rows.last()["accidentInsurer"].recordId
        Accidents.consent(clerk, patient, accident, company)
        val route = Accidents.decide(clerk, accident, Accidents.route("一括対応", "accidentInsurerId" to company, "explainedOn" to "2026-06-15", "coveredRange" to "架空の部位"))["routes"].rows.single()["route"]
        val session = base.scene.visit(patient, "2026-06-16T10:00:00+09:00").also { base.scene.finish(it) }
        clerk.mutate("changeVisitKind", "sessionAccountingId" to base.id(session), "visitKind" to "なし", select = "totalPoints")
        base.scene.act("addCalculationUnit", "sessionAccountingId" to base.id(session), "input" to mapOf("items" to listOf(base.fee("R02")), "insuranceCombinationId" to route["insuranceCombinationId"].asLong()))
        scene.confirmAccounting(session)
        val draft = doctor.mutate("saveAccidentCertificate", "accidentId" to accident, "input" to input(disease(patient, accident), 1), select = CERTIFICATE)
        confirm(draft.certificateId())
        clerk.mutate("confirmAccidentStatement", "input" to scene.input("paymentRouteId" to route.recordId), select = STATEMENT)["statement"].recordId.also(::send)
    }
}

class Uc085InsurerPaymentsTest : KuraseconTest() {
    @BeforeTest
    fun clock() = at("2026-06-30T10:00")

    private fun PaymentScene.invoices() = clerk.query("patientInvoices", "patientId" to scene.base.patient, "onlyUnsettled" to true, select = PATIENT_INVOICE).rows.toList()
    private fun JsonNode.payments() = this["collection"]["payments"].rows.map { it.text("amount")!!.toBigDecimal().toInt() to it["isCanceled"].asBoolean() }.toList()

    @Test
    fun `UC-085 一部の入金と残りの入金を割り当て、全額で入金済になる`(): Unit = with(PaymentScene(this)) {
        assertEquals(listOf(0, 11432, 0), amounts())
        val first = pay(10000)
        assertEquals("一部入金", first["allocations"].rows.single()["statement"].text("status"))
        assertEquals(listOf(10000, 1432, 0), amounts())
        assertEquals(true, claim()["collection"]["needsHandling"].asBoolean())
        pay(1432)
        assertEquals("入金済", status())
        assertEquals(listOf(11432, 0, 0), amounts())
        assertEquals(false, claim()["collection"]["needsHandling"].asBoolean())
        assertContains(refuse(input(1)).reasons.single(), "「入金済」")
    }

    @Test
    fun `BR-344 保険会社からの入金は、患者の領収にも、患者の未収の一覧にも入らない`(): Unit = with(PaymentScene(this)) {
        pay(10000)
        assertEquals(emptyList(), invoices())
        val rows = clerk.query("exportInvoiceBalances", "scope" to "外来", "from" to "2026-06-01", "to" to "2026-07-31").asString().trim().lines()
        assertEquals(1, rows.size)
    }

    @Test
    fun `UC-085 A1 1 回の振込を何枚もの明細書に割り当て、合計が違えば断る`(): Unit = with(PaymentScene(this)) {
        val second = another()
        assertContains(refuse(input(20000, mapOf(statement to 11432, second to 8000))).reasons.single(), "合計（19,432 円）が、振込の額（20,000 円）と違います")
        assertContains(refuse(input(0, emptyMap())).reasons.joinToString(), "1 円以上")
        val paid = pay(11432 + 5000, mapOf(statement to 11432, second to 5000))
        assertEquals(listOf<Pair<String?, Int>>("入金済" to 11432, "一部入金" to 5000), paid["allocations"].rows.map { it["statement"].text("status") to it.text("amount")!!.toBigDecimal().toInt() }.toList())
        assertEquals(2, paid["allocations"].rows.map { it["patient"].text("patientNumber") }.distinct().count())
        val other = Accidents.insurer(clerk, "架空の別の保険")
        assertContains(refuse(input(100, mapOf(second to 100), "autoInsurerId" to other)).reasons.single(), "この保険会社ではありません")
    }

    @Test
    fun `UC-085 A3 BR-343 予定日の翌日を 1 日目と数え、2 か月を過ぎると赤にする`(): Unit = with(PaymentScene(this)) {
        fun late() = claim()["collection"].let { it["lateDays"].asInt() to it.text("delay") }
        at("2026-08-31T10:00")
        assertEquals(0 to null, late())
        at("2026-09-01T10:00")
        assertEquals(1 to "黄", late())
        at("2026-10-31T10:00")
        assertEquals("黄", late().second)
        at("2026-11-01T10:00")
        assertEquals("赤", late().second)
        pay(11432)
        assertEquals(0 to null, late())
    }

    @Test
    fun `UC-085 A4 入金を取り消すと、マイナスの入金を残して、明細書の状態を戻す`(): Unit = with(PaymentScene(this)) {
        val first = pay(5000)
        val second = pay(6432)
        assertEquals("入金済", status())
        val canceled = cancel(second)
        assertEquals("-6432", canceled["payment"].text("amount"))
        assertEquals("一部入金", status())
        cancel(first)
        assertEquals("送付済", status())
        assertEquals(listOf(5000 to true, 6432 to true, -6432 to false, -5000 to false), claim().payments())
        assertContains(clerk.refused("cancelInsurerPayment", "id" to first["payment"].recordId, select = "isCanceled").reasons.single(), "すでに取り消した")
        assertEquals(4, clerk.query("insurerPayments", "from" to "2026-07-01", "to" to "2026-07-31", "autoInsurerId" to insurer, select = INSURER_PAYMENT).size())
    }

    @Test
    fun `UC-085 A2 BR-341 差額は、理由と一緒に扱いを選び、応じると残りを 0 円にして閉じる`(): Unit = with(PaymentScene(this)) {
        pay(10000)
        assertRule("BR-341", refuseSettle("応じる", " "))
        assertRule("BR-341", refuseSettle("保険会社に返す"))
        settle("再請求する")
        assertEquals(listOf(10000, 1432, 0), amounts())
        assertEquals("応じる", settle("応じる").text("shortfallHandling"))
        assertEquals(listOf(10000, 0, 0), amounts())
        assertEquals(emptyList(), invoices())
        assertRule("BR-341", refuse(input(1432)))
        at("2027-12-01T10:00")
        assertEquals(0, clerk.query("insurerClaims", select = COLLECTION).size(), "閉じた請求は、12 か月を過ぎたら一覧に残さない")
    }

    @Test
    fun `BR-342 患者に請求するを選んだときだけ、受診にひも付かない請求を作り、明細書を示す`(): Unit = with(PaymentScene(this)) {
        pay(10000)
        assertEquals(emptyList(), invoices())
        settle("患者に請求する", "架空の理由：説明して了承を得た")
        val row = invoices().single()
        assertEquals(listOf<String?>("外来", "未収", "$statement"), listOf(row.text("scope"), row.text("state"), row["accidentStatement"].text("id")))
        assertTrue(row["session"].isNull && row["calendar"].isNull)
        assertEquals(1432, row["invoice"].text("amount")!!.toBigDecimal().toInt())
        val invoice = row["invoice"]["invoice"].recordId
        assertContains(clerk.query("exportInvoiceBalances", "scope" to "外来", "from" to "2026-07-01", "to" to "2026-07-31").asString(), "2026-06-15～2026-06-30")
        val method = clerk.mutate("registerPaymentMethod", "input" to mapOf("name" to "架空の現金", "sortOrder" to 1), select = "id").recordId
        val screen = clerk.mutate("registerPayment", "invoiceId" to invoice, "input" to mapOf("amount" to "1432", "paymentMethodId" to method), select = "payments { payment { id } }")
        // 領収した後は、扱いも入金も変えられない
        assertRule("BR-341", refuseSettle("再請求する"))
        clerk.mutate("cancelPayment", "paymentId" to screen["payments"].rows.single()["payment"].recordId, select = "pastUnpaid")
        settle("再請求する")
        assertEquals(emptyList(), invoices())
        assertEquals(listOf(10000, 1432, 0), amounts())
    }

    @Test
    fun `BR-341 患者に請求した差額があるとき、入金は取り消せない`(): Unit = with(PaymentScene(this)) {
        val payment = pay(10000)
        settle("患者に請求する")
        assertRule("BR-341", clerk.refused("cancelInsurerPayment", "id" to payment["payment"].recordId, select = "isCanceled"))
    }

    @Test
    fun `BR-345 多く入った分を過入として示し、扱いを選ぶ`(): Unit = with(PaymentScene(this)) {
        pay(12000)
        assertEquals(listOf(12000, 0, 568), amounts())
        assertEquals(true, claim()["collection"]["needsHandling"].asBoolean())
        assertRule("BR-345", refuseSettle("患者に請求する"))
        assertEquals("次の請求に回す", settle("次の請求に回す").text("shortfallHandling"))
        assertEquals(false, claim()["collection"]["needsHandling"].asBoolean())
    }

    @Test
    fun `BR-339 入金のある明細書は、新しい版に置き換えられない`(): Unit = with(PaymentScene(this)) {
        pay(100)
        assertRule("BR-339", scene.refuse("replacesId" to statement))
    }

    @Test
    fun `NFR-011 ほかの医療機関の入金は見えず、登録も取り消しもできない`(): Unit = with(PaymentScene(this)) {
        val payment = pay(100)["payment"].recordId
        val stranger = clinic("架空の別の病院").admin
        assertEquals(0, stranger.query("insurerPayments", "from" to "2026-07-01", "to" to "2026-07-31", select = "isCanceled").size())
        assertEquals("NOT_FOUND", stranger.refused("cancelInsurerPayment", "id" to payment, select = "isCanceled").code)
        assertEquals("NOT_FOUND", stranger.refused("registerInsurerPayment", "input" to input(100), select = "isCanceled").code)
        assertEquals("NOT_FOUND", stranger.refused("settleStatementDifference", "id" to statement, "handling" to "応じる", "reason" to "架空", select = "id").code)
    }
}
