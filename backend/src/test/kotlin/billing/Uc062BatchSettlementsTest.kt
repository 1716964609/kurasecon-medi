package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import tools.jackson.databind.JsonNode

/** 点数は、すべて架空のもの */
class Uc062BatchSettlementsTest : KuraseconTest() {
    private val receipt = "patientName methodName settlement { id periodFrom periodTo totalAmount canceledAt } lines { sessionId visitedOn invoice { amount paidAmount } }"
    private fun JsonNode.yen(name: String) = text(name)?.toBigDecimal()?.stripTrailingZeros()?.toPlainString()

    /** 同じ患者の、初診料 100 点（3 割で 300 円）の会計を日ごとに確定する */
    private inner class Visits(vararg days: Int) {
        val scene = OutpatientScene(this@Uc062BatchSettlementsTest)
        val clinic = scene.clinic
        val clerk = scene.clerk
        val patient = clinic.patient().also { clinic.insurance(it) }
        val cash = clerk.mutate("registerPaymentMethod", "input" to mapOf("name" to "架空の現金", "sortOrder" to 1), select = "id").recordId
        val sessions = days.map { day ->
            at("2026-06-${day}T09:00")
            scene.visit(patient, "2026-06-${day}T10:00:00+09:00").also {
                scene.finish(it)
                clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to accounting(it), select = "difference")
            }
        }

        fun accounting(session: Long) = scene.accounting(session)["accounting"].recordId
        private fun payments(session: Long) = clerk.query("sessionPayments", "sessionId" to session, select = "invoice { invoice { id } balance } payments { payment { id amount } }")
        fun balance(session: Long) = payments(session)["invoice"].yen("balance")
        fun invoice(session: Long) = payments(session)["invoice"]["invoice"].recordId
        fun payment(session: Long) = payments(session)["payments"].rows.first()["payment"].recordId
        fun pay(session: Long, amount: Int) = clerk.mutate("registerPayment", "invoiceId" to invoice(session), "input" to mapOf("amount" to "$amount", "paymentMethodId" to cash), select = "pastUnpaid")
        val period = arrayOf<Pair<String, Any?>>("patientId" to patient, "from" to "2026-06-01", "to" to "2026-06-30")
        fun candidates() = clerk.query("settlementCandidates", *period, select = "totalAmount lines { sessionId visitedOn invoice { balance } }")
        fun settle(total: Int) = clerk.mutate("settleInvoices", *period, "paymentMethodId" to cash, "confirmedTotal" to "$total", select = receipt)
        fun refuse(total: Int) = clerk.refused("settleInvoices", *period, "paymentMethodId" to cash, "confirmedTotal" to "$total", select = receipt)
    }

    @Test
    fun `UC-062 期間内の全額未収の会計をまとめて領収し、一枚の領収書にする`(): Unit = with(Visits(15, 17, 19)) {
        val found = candidates()
        assertEquals("900" to sessions, found.yen("totalAmount") to found["lines"].rows.map { it["sessionId"].asLong() })
        assertContains(refuse(600).reasons.single(), "変わりました", message = "画面で確かめた合計と違えば、登録しない")
        val done = settle(900)
        assertEquals(listOf("架空の現金", "900"), listOf(done.text("methodName"), done["settlement"].yen("totalAmount")))
        assertEquals(listOf<Pair<String?, String?>>("2026-06-15" to "300", "2026-06-17" to "300", "2026-06-19" to "300"), done["lines"].rows.map { it.text("visitedOn") to it["invoice"].yen("paidAmount") })
        assertEquals(done, clerk.query("settlementReceipt", "id" to done["settlement"].recordId, select = receipt))
        assertEquals(listOf<String?>("0", "0", "0"), sessions.map { balance(it) })
        assertRule("BR-171", refuse(0))
    }

    @Test
    fun `BR-171 一部を領収した会計と、期間の外の会計は含めない`(): Unit = with(Visits(15, 17)) {
        pay(sessions[0], 100)
        assertEquals(listOf(sessions[1]), candidates()["lines"].rows.map { it["sessionId"].asLong() })
        val outside = clerk.query("settlementCandidates", "patientId" to patient, "from" to "2026-06-01", "to" to "2026-06-16", select = "lines { sessionId }")
        assertEquals(0, outside["lines"].size())
        settle(300)
        assertEquals("200" to "0", balance(sessions[0]) to balance(sessions[1]))
    }

    @Test
    fun `BR-172 一括精算の後は、会計と領収を変えられない`(): Unit = with(Visits(15, 17)) {
        val session = sessions[0]
        settle(600)
        val payment = payment(session)
        for (name in listOf("cancelPayment", "deletePayment")) assertRule("BR-172", clerk.refused(name, "paymentId" to payment, select = "pastUnpaid"))
        assertRule("BR-172", clerk.refused("registerPayment", "invoiceId" to invoice(session), "input" to mapOf("amount" to "0"), select = "pastUnpaid"))
        val unit = "input" to mapOf("items" to listOf(mapOf("procedureCode" to "6")))
        assertRule("BR-172", scene.refuse("addCalculationUnit", "sessionAccountingId" to accounting(session), unit))
        assertRule("BR-172", clerk.refused("confirmSessionAccounting", "sessionAccountingId" to accounting(session), select = "difference"))
        assertEquals("確定", scene.act("openSessionAccounting", "sessionId" to session)["accounting"].text("status"), "見ることはできる")
    }

    @Test
    fun `UC-062 A1 一括精算を取り消すと、すべて未収に戻り、会計を直せる`(): Unit = with(Visits(15, 17)) {
        val id = settle(600)["settlement"].recordId
        at("2026-06-20T09:00")
        assertEquals("2026-06-20T09:00+09:00", clerk.mutate("cancelBatchSettlement", "id" to id, select = "canceledAt").text("canceledAt"))
        assertEquals(listOf<String?>("300", "300"), sessions.map { balance(it) })
        assertContains(clerk.refused("cancelBatchSettlement", "id" to id, select = "id").reasons.single(), "すでに取り消して")
        assertContains(clerk.refusedQuery("settlementReceipt", "id" to id, select = receipt).reasons.single(), "取り消した")
        scene.act("addCalculationUnit", "sessionAccountingId" to accounting(sessions[0]), "input" to mapOf("items" to listOf(mapOf("procedureCode" to "6"))))
        assertEquals(listOf(sessions[1]), candidates()["lines"].rows.map { it["sessionId"].asLong() }, "確定し直していない会計は含めない")
        settle(300)
        assertEquals(2, clerk.query("batchSettlements", "patientId" to patient, select = "id").size())
    }

    @Test
    fun `UC-062 ほかの医療機関の一括精算は見えず、取り消せない`(): Unit = with(Visits(15)) {
        val id = settle(300)["settlement"].recordId
        val stranger = clinic("架空の別の病院").admin
        assertEquals("NOT_FOUND", stranger.refusedQuery("settlementCandidates", *period, select = "totalAmount").code)
        assertEquals("NOT_FOUND", stranger.refusedQuery("batchSettlements", "patientId" to patient, select = "id").code)
        assertEquals("NOT_FOUND", stranger.refusedQuery("settlementReceipt", "id" to id, select = "methodName").code)
        assertEquals("NOT_FOUND", stranger.refused("cancelBatchSettlement", "id" to id, select = "id").code)
    }
}
