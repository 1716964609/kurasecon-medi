package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

/** 点数と金額は、すべて架空のもの */
class Uc061InvoiceListsTest : KuraseconTest() {
    private val billing = "session { id } patient { patientNumber } accounting { id status } state redProblems invoice { amount paidAmount balance invoice { id } }"
    private val invoices = "scope state invoice { balance invoice { id status } } session { id } calendar { yearMonth }"

    private fun User.pay(invoice: Long, amount: Int, method: Long) =
        mutate("registerPayment", "invoiceId" to invoice, "input" to mapOf("amount" to "$amount", "paymentMethodId" to method), select = "pastUnpaid")
    private fun User.addTreatment(accounting: Long) =
        mutate("addCalculationUnit", "sessionAccountingId" to accounting, "input" to mapOf("items" to listOf(mapOf("procedureCode" to "6"))), select = "totalPoints")
    private fun User.cash() = mutate("registerPaymentMethod", "input" to mapOf("name" to "架空の現金", "sortOrder" to 1), select = "id").recordId

    private fun OutpatientScene.confirm(session: Long): Long {
        clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to accounting(session)["accounting"].recordId, select = "difference")
        return clerk.query("sessionPayments", "sessionId" to session, select = "invoice { invoice { id } }")["invoice"]["invoice"].recordId
    }

    private fun User.billings(from: String, to: String, vararg states: String): List<JsonNode> =
        query("outpatientBillings", "from" to from, "to" to to, "states" to states.toList().ifEmpty { null }, select = billing).rows

    @Test
    fun `BR-281 外来の請求を患者を横断して、確定前から領収済まで一覧にする`(): Unit = with(OutpatientScene(this)) {
        val cash = clerk.cash()
        fun next(at: String): Long = visit(clinic.patient().also { clinic.insurance(it) }, "2026-06-15T$at:00+09:00")
        next("09:30") // 診察が終わっていないので、まだ出ない
        val open = next("10:00").also { finish(it) }
        val unpaid = next("10:10").also { finish(it) }
        val paid = next("10:20").also { finish(it) }
        val over = next("10:30").also { finish(it) }
        val changed = next("10:40").also { finish(it) }
        confirm(unpaid)
        clerk.pay(confirm(paid), 300, cash)
        clerk.pay(confirm(over), 500, cash)
        confirm(changed)
        clerk.addTreatment(accounting(changed)["accounting"].recordId)

        val list = clerk.billings("2026-06-15", "2026-06-15")
        assertEquals(listOf(open to "未確定", unpaid to "未収", paid to "全額領収", over to "過入", changed to "要再確定"), list.map { it["session"].recordId to it.text("state") })
        assertTrue(list[0]["invoice"].isNull)
        assertEquals(listOf(300, 0, 300), listOf("amount", "paidAmount", "balance").map { list[1]["invoice"].text(it)!!.toBigDecimal().toInt() })
        assertEquals(listOf(over), clerk.billings("2026-06-01", "2026-06-30", "過入").map { it["session"].recordId })
        assertEquals(0, clerk.billings("2026-06-16", "2026-06-30").size)
        assertContains(clerk.refusedQuery("outpatientBillings", "from" to "2026-06-01", "to" to "2026-07-02", select = billing).reasons.single(), "31 日まで")
        assertEquals(0, clinic("別の架空病院").admin.billings("2026-06-15", "2026-06-15").size, "ほかの医療機関の請求は見えない")
    }

    @Test
    fun `BR-281 確定を取り消した会計は、未確定に戻る`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient().also { clinic.insurance(it) }
        val session = visit(patient).also { finish(it) }
        confirm(session)
        clerk.mutate("cancelAccountingConfirmation", "sessionAccountingId" to accounting(session)["accounting"].recordId, select = "totalPoints")
        val row = clerk.billings("2026-06-15", "2026-06-15").single()
        assertEquals("未確定" to true, row.text("state") to row["invoice"].isNull)
        assertEquals(0, clerk.query("patientInvoices", "patientId" to patient, select = invoices).size(), "取り消した請求は出ない")
    }

    @Test
    fun `BR-281 患者 1 人の、外来と入院の請求をまとめて、新しい順に返す`(): Unit = with(InpatientScene(this)) {
        val cash = clerk.cash()
        val patient = clinic.patient().also { clinic.insurance(it) }
        val session = clinic.session(patient, doctor, "2026-06-15T09:00:00+09:00")
        fun list(vararg more: Pair<String, Any?>) = clerk.query("patientInvoices", "patientId" to patient, *more, select = invoices).rows
        doctor.mutate("openOutpatientRecord", "sessionId" to session, select = "session { id }")
        doctor.mutate("saveOutpatientRecord", "sessionId" to session, "input" to mapOf("content" to "架空の診療録"), select = "id")
        doctor.mutate("finishConsultation", "sessionId" to session, select = "session { id }")
        drainQueue()
        val accounting = clerk.query("sessionAccounting", "sessionId" to session, select = "accounting { id }")["accounting"].recordId
        clerk.addTreatment(accounting)
        clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to accounting, select = "difference")
        val outpatient = list().single()["invoice"]["invoice"].recordId

        val inpatient = create(finished(patient = patient)).invoiceId()
        assertEquals(listOf("入院" to inpatient, "外来" to outpatient), list().map { it.text("scope") to it["invoice"]["invoice"].recordId })
        assertEquals(listOf(null, session), list().map { row -> row["session"].takeIf { !it.isNull }?.recordId })
        assertEquals("2026-06", list()[0]["calendar"].text("yearMonth"))
        fun unsettled() = list("onlyUnsettled" to true).map { it["invoice"]["invoice"].recordId }
        assertEquals(listOf(outpatient), unsettled(), "確定していない入院の請求は、まだ回収しない")
        confirm(inpatient)
        assertEquals(listOf(inpatient, outpatient), unsettled())
        clerk.pay(inpatient, 3000, cash)
        assertEquals("全額領収", list()[0].text("state"))
        assertEquals(listOf(outpatient), unsettled())
        clerk.mutate("setInvoiceExcludedFromCollection", "invoiceId" to outpatient, "isExcluded" to true, select = "pastUnpaid")
        assertEquals(emptyList(), unsettled(), "回収対象外にした請求は、含めない")
        clinic("別の架空病院").admin.refusedQuery("patientInvoices", "patientId" to patient, select = invoices)
    }
}
