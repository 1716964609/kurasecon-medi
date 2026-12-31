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

private const val PATIENT_PAYMENT = "patientPayment { billedAmount paidAmount insurerPaidAmount balance }"
private const val FEE = "feeInvoice { amount balance invoice { id } }"
private const val UNPAID = "scope session { id } accidentStatement { id } invoice { amount paidAmount insurerPaidAmount balance balanceKind invoice { id } }"

/** 窓口で全額の場面。受診は 1 回 1,716 円。内容はすべて架空 */
class PatientClaimScene(private val test: KuraseconTest) {
    val scene = StatementScene(test, "窓口で全額")
    val clerk = scene.clerk
    val base = scene.base
    private val method = clerk.mutate("registerPaymentMethod", "input" to mapOf("name" to "架空の現金", "sortOrder" to 1), select = "id").recordId

    fun period(from: String, to: String, vararg more: Pair<String, Any?>) = mapOf<String, Any?>("paymentRouteId" to scene.route, "scope" to "外来", "periodStart" to from, "periodEnd" to to) + more
    fun preview(input: Map<String, Any?>) = clerk.query("previewAccidentStatement", "input" to input, select = "$STATEMENT $PATIENT_PAYMENT")
    fun confirm(input: Map<String, Any?>) = clerk.mutate("confirmAccidentStatement", "input" to input, select = "$STATEMENT $FEE")
    fun refuse(input: Map<String, Any?>) = clerk.refused("confirmAccidentStatement", "input" to input, select = STATEMENT)
    fun invoices(onlyUnsettled: Boolean = true) = clerk.query("patientInvoices", "patientId" to base.patient, "onlyUnsettled" to onlyUnsettled, select = UNPAID).rows.toList()
    fun invoiceOf(session: Long) = invoices(false).first { it["session"].text("id") == "$session" }["invoice"]
    fun pay(invoice: Long, amount: Int): Long =
        clerk.mutate("registerPayment", "invoiceId" to invoice, "input" to mapOf("amount" to "$amount", "paymentMethodId" to method), select = "payments { payment { id } }")["payments"].rows.last()["payment"].recordId
    fun tasks() = clerk.query("trafficAccidentList", select = "accidents { tasks { kind days } }")["accidents"].rows.single()["tasks"].rows.map { it.text("kind") to it.text("days") }.toList()
    fun JsonNode.yen(name: String) = text(name)!!.toBigDecimal().toInt()

    /** 相手の自賠責の会社と、同意書と、委任状 */
    fun mandate(role: String = "相手の自賠責"): Map<String, Any?> {
        val company = Accidents.insurer(clerk, "架空の自賠責")
        val insurer = clerk.mutate("addAccidentInsurer", "accidentId" to base.accident, "input" to Accidents.link(company, "role" to role), select = TRAFFIC_ACCIDENT)["insurers"].rows.last()["accidentInsurer"].recordId
        Accidents.consent(clerk, base.patient, base.accident, insurer)
        return mapOf("mandatedInsurerId" to insurer, "mandateFileId" to Accidents.file(clerk, base.patient))
    }

    fun insurerPays(statement: Long, amount: Int): JsonNode {
        val company = clerk.query("autoInsurers", select = "id name").rows.first { it.text("name") == "架空の自賠責" }.recordId
        val input = mapOf("autoInsurerId" to company, "paidOn" to "2026-07-06", "amount" to "$amount", "allocations" to listOf(mapOf("statementId" to statement, "amount" to "$amount")))
        return clerk.mutate("registerInsurerPayment", "input" to input, select = INSURER_PAYMENT)
    }
    fun ready() = apply {
        scene.treated("2026-06-15")
        scene.treated("2026-06-20")
        scene.certify(2)
    }
}

class Uc086PatientClaimsTest : KuraseconTest() {
    @BeforeTest
    fun clock() = at("2026-06-30T10:00")

    @Test
    fun `UC-086 期間の領収額を示して明細書を作り、文書料を患者に請求して、渡した日を残す`(): Unit = with(PatientClaimScene(this).ready()) {
        pay(invoiceOf(scene.sessions[0])["invoice"].recordId, 1716)
        val input = period("2026-06-15", "2026-06-30")
        val preview = preview(input)
        assertEquals(listOf(3432, 1716, 1716), listOf("billedAmount", "paidAmount", "balance").map { preview["patientPayment"].yen(it) })
        assertEquals(listOf<String?>("患者に交付", null), listOf(preview["statement"].text("purpose"), preview["header"].text("recipientName")))
        val made = confirm(input)
        assertEquals(3432 + 8000, made["statement"].yen("totalAmount"))
        assertEquals(8000, made["feeInvoice"].yen("amount"))
        val row = invoices().first { !it["accidentStatement"].isNull }
        assertEquals("外来" to "未収", row.text("scope") to row["invoice"].text("balanceKind"))
        val payment = pay(made["feeInvoice"]["invoice"].recordId, 8000)
        val receipt = clerk.query("accidentInvoiceReceipt", "paymentId" to payment, select = "patientName periodStart lines { name amount } totalAmount receivedAmount methodName balanceKind")
        assertEquals(listOf<Pair<String?, Int>>("架空の自賠責診断書料" to 5000, "架空の自賠責明細書料" to 3000), receipt["lines"].rows.map { it.text("name") to it.yen("amount") }.toList())
        assertEquals(listOf<String?>("架空の現金", "なし"), listOf(receipt.text("methodName"), receipt.text("balanceKind")))
        val handed = clerk.mutate("recordStatementSent", "id" to made["statement"].recordId, "on" to "2026-06-30", select = "status sentOn dueOn")
        assertEquals(listOf<String?>("交付済", "2026-06-30", null), listOf("status", "sentOn", "dueOn").map { handed.text(it) })
        assertEquals(0, clerk.query("insurerClaims", select = "isLate").size(), "患者に渡すものは、保険会社への請求の一覧に出さない")
    }

    @Test
    fun `BR-347 治療の途中でも、期間を区切って何度でも作れ、同じ期間を重ねては作れない`(): Unit = with(PatientClaimScene(this).ready()) {
        val first = confirm(period("2026-06-15", "2026-06-17"))
        assertEquals(1716 + 8000, first["statement"].yen("totalAmount"))
        assertRule("BR-339", refuse(period("2026-06-17", "2026-06-30")))
        val rest = scene.months().single { it["statement"].isNull }
        assertEquals(listOf<String?>("2026-06-18", "2026-06-30"), listOf(rest.text("periodStart"), rest.text("periodEnd")))
        val second = confirm(period("2026-06-18", "2026-06-30"))
        // 同じ診断書なので、診断書料は二度加えない
        assertEquals(1716 + 3000, second["statement"].yen("totalAmount"))
        assertEquals(3000, second["feeInvoice"].yen("amount"))
        assertRule("BR-347", refuse(period("2026-07-01", "2026-07-31")))
    }

    @Test
    fun `UC-086 A1 診断書がないか、会計が確定していなければ作れない`(): Unit = with(PatientClaimScene(this)) {
        scene.certificates.treated("2026-06-15T10:00:00+09:00")
        val missing = preview(period("2026-06-15", "2026-06-30"))["missing"].rows.map { it.text("kind") }.toList()
        assertEquals(listOf<String?>("会計が未確定", "診断書がない"), missing, "患者に渡すものに、同意書は要らない（BR-340）")
        assertEquals(2, refuse(period("2026-06-15", "2026-06-30")).reasons.size)
    }

    @Test
    fun `UC-086 A4 BR-338 渡した後に会計が変わったら、新しい版を作り、文書料は二度請求しない`(): Unit = with(PatientClaimScene(this).ready()) {
        val input = period("2026-06-15", "2026-06-30")
        val first = confirm(input)["statement"].recordId
        clerk.mutate("recordStatementSent", "id" to first, "on" to "2026-06-30", select = "status")
        base.add(scene.sessions[0], base.fee("R03"))
        assertEquals(true, scene.months().single()["statement"]["needsRevision"].asBoolean())
        scene.confirmAccounting(scene.sessions[0])
        assertRule("BR-339", refuse(input + mandate() + ("replacesId" to first)))
        val second = confirm(input + ("replacesId" to first))
        assertEquals("2", second["statement"].text("version"))
        val fees = invoices().filter { !it["accidentStatement"].isNull }
        assertEquals(listOf(second["statement"].recordId to 8000), fees.map { it["accidentStatement"].recordId to it["invoice"].yen("amount") })
    }

    @Test
    fun `UC-086 A3 受け取りを任されたら、相手の自賠責の会社に送り、文書料も患者に請求しない`(): Unit = with(PatientClaimScene(this).ready()) {
        val input = period("2026-06-15", "2026-06-30")
        val mandate = mandate()
        assertRule("BR-349", refuse(input + mandate + ("mandateFileId" to null)))
        val made = confirm(input + mandate)
        assertEquals(listOf<String?>("委任による請求", "架空の自賠責"), listOf(made["statement"].text("purpose"), made["header"].text("recipientName")))
        assertTrue(made["feeInvoice"].isNull && invoices().all { it["accidentStatement"].isNull })
        assertEquals("送付済", clerk.mutate("recordStatementSent", "id" to made["statement"].recordId, "on" to "2026-06-30", select = "status").text("status"))
        assertEquals(1, clerk.query("insurerClaims", select = "isLate").size())
        assertEquals("窓口で全額", scene.months().single()["route"].text("method"))
    }

    @Test
    fun `UC-086 A3 任意保険の会社には送れない`(): Unit = with(PatientClaimScene(this).ready()) {
        assertRule("BR-349", refuse(period("2026-06-15", "2026-06-30") + mandate("相手の任意保険")))
    }

    @Test
    fun `BR-349 任された請求に入金があると、同じ期間の患者の未収を古い会計から減らし、領収にはしない`(): Unit = with(PatientClaimScene(this).ready()) {
        pay(invoiceOf(scene.sessions[0])["invoice"].recordId, 716)
        val made = confirm(period("2026-06-15", "2026-06-30") + mandate())["statement"].recordId
        clerk.mutate("recordStatementSent", "id" to made, "on" to "2026-06-30", select = "status")
        at("2026-07-06T10:00")
        val payment = insurerPays(made, 1500)
        // 初めの会計の残り 1,000 円、次の会計の 1,716 円のうち 500 円
        assertEquals(listOf(0 to 1000, 1216 to 500), scene.sessions.map { id -> invoiceOf(id).let { it.yen("balance") to it.yen("insurerPaidAmount") } })
        assertEquals(listOf(716, 0), scene.sessions.map { invoiceOf(it).yen("paidAmount") })
        assertEquals(1216, invoices().single()["invoice"].yen("balance"))
        val csv = clerk.query("exportInvoiceBalances", "scope" to "外来", "from" to "2026-06-01", "to" to "2026-07-31").asString().trim().lines()
        assertEquals(2, csv.size)
        assertContains(csv.last(), "1216")
        val screen = clerk.query("invoicePayments", "invoiceId" to invoiceOf(scene.sessions[1])["invoice"].recordId, select = "allocation { insurancePaid insuranceUnpaid }")["allocation"]
        assertEquals(0 to 1216, screen.yen("insurancePaid") to screen.yen("insuranceUnpaid"))
        // 足りない分は、すでに患者の未収なので、もう一度請求しない
        assertRule("BR-349", clerk.refused("settleStatementDifference", "id" to made, "handling" to "患者に請求する", "reason" to "架空", select = "id"))
        clerk.mutate("cancelInsurerPayment", "id" to payment["payment"].recordId, select = "isCanceled")
        assertEquals(listOf(1000, 1716), scene.sessions.map { invoiceOf(it).yen("balance") })
    }

    @Test
    fun `BR-348 傷害の期限は、事故日の翌日から 3 年の最後の日になる`(): Unit = with(PatientClaimScene(this)) {
        val deadline = clerk.query("patientTrafficAccidents", "patientId" to base.patient, select = "accident { accidentDate } deadlines { kind lastDay daysLeft }").rows.single()
        val last = java.time.LocalDate.parse(deadline["accident"].text("accidentDate")).plusYears(3)
        assertEquals(listOf<String?>("傷害", "$last"), deadline["deadlines"].rows.single().let { listOf(it.text("kind"), it.text("lastDay")) })
    }

    @Test
    fun `UC-086 NFR-050 渡していない書類と、30 日以内に来る請求の期限を、事故の一覧に出す`(): Unit = with(PatientClaimScene(this).ready()) {
        assertEquals(emptyList(), tasks(), "診療中の月は、まだ出さない")
        at("2026-07-01T10:00")
        assertEquals(listOf<Pair<String?, String?>>("書類が未交付" to null), tasks())
        val last = java.time.LocalDate.parse(clerk.query("patientTrafficAccidents", "patientId" to base.patient, select = "deadlines { lastDay }").rows.single()["deadlines"].rows.single().text("lastDay"))
        at("${last.minusDays(31)}T10:00")
        assertEquals(1, tasks().size)
        at("${last.minusDays(30)}T10:00")
        assertEquals(listOf<Pair<String?, String?>>("書類が未交付" to null, "請求の期限が近い" to "30"), tasks())
        val made = confirm(period("2026-06-15", "2026-06-30"))["statement"].recordId
        assertEquals(2, tasks().size, "作っただけでは、渡したことにならない")
        clerk.mutate("recordStatementSent", "id" to made, "on" to "${last.minusDays(30)}", select = "status")
        assertEquals(emptyList(), tasks())
    }

    @Test
    fun `NFR-011 ほかの医療機関の領収書は見えない`(): Unit = with(PatientClaimScene(this).ready()) {
        val payment = pay(confirm(period("2026-06-15", "2026-06-30"))["feeInvoice"]["invoice"].recordId, 8000)
        assertEquals("NOT_FOUND", clinic("架空の別の病院").admin.refusedQuery("accidentInvoiceReceipt", "paymentId" to payment, select = "patientName").code)
    }
}
