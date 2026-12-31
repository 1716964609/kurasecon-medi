package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.billing.OutpatientScene.Companion.rule
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import tools.jackson.databind.JsonNode

/** 点数とルールは、すべて架空のもの */
class Uc059AccountingConfirmationTest : KuraseconTest() {
    private val invoiceSelect = "invoice { invoice { id totalPoints insuranceAmount privateAmount overriddenAmount status issuedOn } amount paidAmount balance balanceKind }"
    private val select = "difference sessionAccounting { accounting { id status confirmedAt } session { status } totalPoints insuranceAmount charges { insuranceName points } $invoiceSelect }"

    private fun JsonNode.yen(name: String) = text(name)?.toBigDecimal()?.stripTrailingZeros()?.toPlainString()

    private fun OutpatientScene.confirm(accounting: Long, vararg more: Pair<String, Any?>) = clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to accounting, *more, select = select)
    private fun OutpatientScene.refuseConfirm(accounting: Long, vararg more: Pair<String, Any?>) = clerk.refused("confirmSessionAccounting", "sessionAccountingId" to accounting, *more, select = select)
    private fun OutpatientScene.addProcedure(accounting: Long, code: String) = act("addCalculationUnit", "sessionAccountingId" to accounting, "input" to mapOf("items" to listOf(mapOf("procedureCode" to code))))
    private fun OutpatientScene.state(session: Long) = clerk.query("sessionAccounting", "sessionId" to session, select = "accounting { id status confirmedAt } session { status } canConfirm $invoiceSelect")
    private fun OutpatientScene.revisions(accounting: Long) = clerk.query("accountingRevisions", "sessionAccountingId" to accounting, select = "staffName revision { editedAt trigger pointDifference snapshot }").rows
    private fun OutpatientScene.histories(patient: Long) =
        clerk.query("calculationHistories", "patientId" to patient, "from" to "2026-06-01", "to" to "2026-07-31", select = "procedureName history { calculatedOn scope }").rows.map { it.text("procedureName") to it["history"].text("calculatedOn") }

    /** 3 割の患者の、初診料 100 点だけの会計 */
    private fun OutpatientScene.simple(patient: Long = clinic.patient().also { clinic.insurance(it) }, at: String = "2026-06-15T10:00:00+09:00"): Pair<Long, Long> {
        val session = visit(patient, at)
        finish(session)
        return session to accounting(session)["accounting"].recordId
    }

    @Test
    fun `UC-059 会計を確定すると、請求を作り、受付を会計済にする`(): Unit = with(OutpatientScene(this)) {
        val service = clerk.mutate("registerNonInsuredService", "input" to mapOf("name" to "架空の診断書", "priceWithTax" to "1100", "taxRate" to 10, "needsConsent" to false, "isPosted" to true), select = "id").recordId
        val patient = clinic.patient().also { clinic.insurance(it) }
        val session = visit(patient)
        request(session, mapOf("nonInsuredServiceId" to service))
        finish(session)
        val id = accounting(session)["accounting"].recordId
        assertEquals("会計待", state(session)["session"].text("status"))
        val done = confirm(id)
        assertEquals(null, done.text("difference"), "初めての確定には、前回との差額がない")
        val view = done["sessionAccounting"]
        assertEquals(listOf("確定", "2026-06-15T09:00+09:00"), listOf(view["accounting"].text("status"), view["accounting"].text("confirmedAt")))
        assertEquals("会計済", view["session"].text("status"))
        assertEquals(100, view["charges"].rows.single()["points"].asInt(), "保険ごとの点数")
        val invoice = view["invoice"]
        // 100 点 × 10 円 × 3 割 = 300 円
        assertEquals(listOf("100", "300", "1100", "確定済", "2026-06-15"), invoice["invoice"].let { listOf(it.text("totalPoints"), it.yen("insuranceAmount"), it.yen("privateAmount"), it.text("status"), it.text("issuedOn")) })
        assertEquals(listOf("1400", "0", "1400", "未収"), listOf(invoice.yen("amount"), invoice.yen("paidAmount"), invoice.yen("balance"), invoice.text("balanceKind")))
        assertContains(refuseConfirm(id).reasons.single(), "確定済み")
    }

    @Test
    fun `UC-059 A1 計算できない制度では、負担額を書き換える。点数は変わらない`(): Unit = with(OutpatientScene(this)) {
        val (session, id) = simple()
        refuseConfirm(id, "overriddenAmount" to "-1")
        refuseConfirm(id, "overriddenAmount" to "10.5")
        val invoice = confirm(id, "overriddenAmount" to "200")["sessionAccounting"]["invoice"]
        assertEquals(listOf("100", "300", "200", "200"), listOf(invoice["invoice"].text("totalPoints"), invoice["invoice"].yen("insuranceAmount"), invoice["invoice"].yen("overriddenAmount"), invoice.yen("amount")))
        addProcedure(id, "6")
        assertContains(refuseConfirm(id).reasons.single(), "書き換え", message = "前の書き換えを、黙って残さない")
        val calculated = confirm(id, "usesCalculatedAmount" to true)
        // 170 点 × 10 円 × 3 割 = 510 円。前回の 200 円との差は 310 円
        assertEquals("310" to "510", calculated.yen("difference") to calculated["sessionAccounting"]["invoice"].yen("amount"))
        assertEquals("確定", state(session)["accounting"].text("status"))
    }

    @Test
    fun `UC-059 A2 未処理の変更があれば確定できず、処理すると確定できる`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient().also { clinic.insurance(it) }
        val session = visit(patient)
        val order = request(session, mapOf("procedureCode" to "6"), user = clinic.staff())
        finish(session)
        val id = accounting(session)["accounting"].recordId
        assertContains(refuseConfirm(id).reasons.single(), "未取込")
        handle(accounting(session), order, "取り込まない")
        assertEquals("100", confirm(id)["sessionAccounting"].text("totalPoints"))

        val (other, otherId) = simple(clinic.patient().also { clinic.insurance(it) })
        val changed = request(other, mapOf("procedureCode" to "7"))
        drainQueue()
        assertContains(refuseConfirm(otherId).reasons.single(), "未取込")
        handle(accounting(other), changed, "会計に取り込む")
        assertEquals("155", confirm(otherId)["sessionAccounting"].text("totalPoints"))
        at("2026-06-15T11:00")
        doctor.mutate("cancelOrder", "id" to changed, "reason" to "架空の理由", select = "order { id }")
        assertContains(refuseConfirm(otherId).reasons.single(), "変更されたオーダー")
        assertEquals("確定", state(other)["accounting"].text("status"))
        drainQueue()
        assertEquals("要再確定", state(other)["accounting"].text("status"), "裏側の処理が、確定した後の変更を示す")
    }

    @Test
    fun `UC-059 A3 赤い問題があれば確定できず、会計は未確定のまま`(): Unit = with(OutpatientScene(this)) {
        val service = clerk.mutate("registerNonInsuredService", "input" to mapOf("name" to "架空の費用", "priceWithTax" to "1100", "taxRate" to 10, "needsConsent" to true, "isPosted" to true), select = "id").recordId
        val session = visit(clinic.patient())
        request(session, mapOf("nonInsuredServiceId" to service))
        finish(session)
        val view = accounting(session)
        assertRule("BR-151", refuseConfirm(view["accounting"].recordId))
        assertEquals(listOf<String?>("未確定", "会計待"), state(session).let { listOf(it["accounting"].text("status"), it["session"].text("status")) })
        assertEquals(0, state(session)["invoice"].size())
        act("removeCalculationItems", "calculationItemIds" to listOf(view.itemId("架空の費用")))
        assertEquals("確定", confirm(view["accounting"].recordId)["sessionAccounting"]["accounting"].text("status"))
    }

    @Test
    fun `UC-059 A4 確定後に変更すると要再確定になり、もう一度確定すると前回との差額を示す`(): Unit = with(OutpatientScene(this)) {
        val (session, id) = simple()
        confirm(id)
        act("openSessionAccounting", "sessionId" to session)
        assertEquals("確定", state(session)["accounting"].text("status"), "開いただけでは変わらない")
        addProcedure(id, "6")
        val changed = state(session)
        assertEquals(listOf("要再確定", "請求後変更", "300"), listOf(changed["accounting"].text("status"), changed["invoice"]["invoice"].text("status"), changed["invoice"].yen("amount")), "再び確定するまで、請求額は変わらない")
        val more = confirm(id)
        assertEquals("210" to "510", more.yen("difference") to more["sessionAccounting"]["invoice"].yen("balance"))
        assertEquals(changed["invoice"]["invoice"].recordId, more["sessionAccounting"]["invoice"]["invoice"].recordId, "同じ請求を直す")
        val view = accounting(session)
        act("removeCalculationItems", "calculationItemIds" to listOf(view.itemId("架空の処置"), view.itemId("架空の初診料")))
        // 自動の算定を消しても、再計算を選ばなければ戻らない
        assertEquals("-510", confirm(id).yen("difference"))
    }

    @Test
    fun `UC-059 A4 確定した後に負担割合が変わると、会計を開いたときに要再確定にする`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        val insurance = clinic.insurance(patient)
        val (session, id) = simple(patient)
        confirm(id)
        clerk.mutate("updateHealthInsurance", "id" to insurance, "input" to clinic.insuranceInput(2), select = "insurance { id }")
        act("openSessionAccounting", "sessionId" to session)
        assertEquals("要再確定", state(session)["accounting"].text("status"))
        assertEquals("-100", confirm(id).yen("difference"))
    }

    @Test
    fun `UC-059 A5 確定を取り消すと、会計は未確定、受付は会計待に戻り、もう一度請求できる`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient().also { clinic.insurance(it) }
        val (session, id) = simple(patient)
        assertContains(clerk.refused("cancelAccountingConfirmation", "sessionAccountingId" to id, select = "totalPoints").reasons.single(), "請求がありません")
        val first = confirm(id)["sessionAccounting"]["invoice"]["invoice"].recordId
        clerk.mutate("cancelAccountingConfirmation", "sessionAccountingId" to id, select = "totalPoints")
        val view = state(session)
        assertEquals(listOf(null, "未確定", "会計待"), listOf(view["accounting"].text("confirmedAt"), view["accounting"].text("status"), view["session"].text("status")))
        assertEquals(0 to 0, view["invoice"].size() to histories(patient).size)
        val again = confirm(id)
        assertEquals(null, again.text("difference"))
        assertEquals(false, first == again["sessionAccounting"]["invoice"]["invoice"].recordId)
    }

    @Test
    fun `BR-158 誰が、いつ、何のために変え、何点変わったかを残す`(): Unit = with(OutpatientScene(this)) {
        val (session, id) = simple()
        at("2026-06-15T11:00")
        addProcedure(id, "6")
        val order = request(session, mapOf("procedureCode" to "7"))
        drainQueue()
        handle(accounting(session), order, "会計に取り込む")
        act("reimportSessionAccounting", "sessionAccountingId" to id)
        confirm(id)
        val revisions = revisions(id).reversed()
        val name = revisions[1].text("staffName")
        assertEquals(
            listOf<List<Any?>>(listOf("自動取り込み", 100, null), listOf("編集", 70, name), listOf("手動取り込み", 55, name), listOf("確定して請求", 0, name)),
            revisions.map { listOf(it["revision"].text("trigger"), it["revision"]["pointDifference"].asInt(), it.text("staffName")) }, "内容が変わらない操作は残さない",
        )
        assertEquals("2026-06-15T11:00+09:00", revisions[1]["revision"].text("editedAt"))
        assertContains(revisions[1]["revision"].text("snapshot")!!, "架空の処置")
        assertEquals(false, "架空 患者" in revisions[1]["revision"].text("snapshot")!!)
    }

    @Test
    fun `BR-159 確定すると算定履歴に入り、次の会計の回数制限に使う。包括された項目は入れない`(): Unit = with(OutpatientScene(this) { listOf(rule(it, "7", "算定回数", "unit" to "月", "maxCount" to 1), rule(it, "6", "包括", "relatedProcedureCode" to "8")) }) {
        val patient = clinic.patient().also { clinic.insurance(it) }
        val session = visit(patient)
        request(session, mapOf("procedureCode" to "6"), mapOf("procedureCode" to "7"), mapOf("procedureCode" to "8"))
        finish(session)
        val id = accounting(session)["accounting"].recordId
        assertEquals(0, histories(patient).size, "確定するまでは入れない")
        confirm(id)
        assertEquals(setOf<Pair<String?, String?>>("架空の初診料" to "2026-06-15", "架空の検査" to "2026-06-15", "架空の手術" to "2026-06-15"), histories(patient).toSet())
        at("2026-06-20T09:00")
        val next = visit(patient, "2026-06-20T10:00:00+09:00")
        request(next, mapOf("procedureCode" to "7"))
        finish(next)
        assertContains(accounting(next).messages("黄").joinToString(), "架空の検査")
        addProcedure(id, "7")
        confirm(id)
        assertEquals(2, histories(patient).count { it.first == "架空の検査" }, "確定し直すと、入れ直す")
        at("2026-07-01T10:00")
        val after = visit(patient, "2026-07-01T10:00:00+09:00")
        request(after, mapOf("procedureCode" to "7"))
        finish(after)
        assertEquals(false, "架空の検査」：" in accounting(after).messages("黄").joinToString(), "翌月は、また算定できる")
    }

    @Test
    fun `UC-059 ほかの医療機関の会計は、確定も取消もできず、履歴も見えない`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient().also { clinic.insurance(it) }
        val (_, id) = simple(patient)
        confirm(id)
        val stranger = clinic("架空の別の病院").admin
        assertEquals("NOT_FOUND", stranger.refused("confirmSessionAccounting", "sessionAccountingId" to id, select = "difference").code)
        assertEquals("NOT_FOUND", stranger.refused("cancelAccountingConfirmation", "sessionAccountingId" to id, select = "totalPoints").code)
        assertEquals("NOT_FOUND", stranger.refusedQuery("accountingRevisions", "sessionAccountingId" to id, select = "staffName").code)
        assertEquals("NOT_FOUND", stranger.refusedQuery("calculationHistories", "patientId" to patient, "from" to "2026-06-01", "to" to "2026-06-30", select = "procedureName").code)
    }
}
