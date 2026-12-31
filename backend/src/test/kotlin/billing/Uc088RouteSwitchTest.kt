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

const val ROUTE_SWITCH = "current { id method } accountings { accounting { id status } date paidAmount isSettledInBatch } calendars { calendar { id isLocked } dates paidAmount } statements { statement { id } paidAmount hasRest } blockers canSwitch"

class Uc088RouteSwitchTest : KuraseconTest() {
    @BeforeTest
    fun clock() = at("2026-06-30T10:00")

    private fun StatementScene.arguments(from: String, input: Map<String, Any?>) = arrayOf("accidentId" to base.accident, "startDate" to from, "input" to input)
    private fun StatementScene.previewSwitch(from: String, input: Map<String, Any?> = Accidents.route("窓口で全額")) = clerk.query("previewRouteSwitch", *arguments(from, input), select = ROUTE_SWITCH)
    private fun StatementScene.switch(from: String, input: Map<String, Any?> = Accidents.route("窓口で全額"), reason: String = "保険会社がやめた", note: String? = null): JsonNode =
        clerk.mutate("switchPaymentRoute", *arguments(from, input), "reason" to reason, "note" to note, select = TRAFFIC_ACCIDENT).also { drainQueue() }
    private fun StatementScene.refuseSwitch(from: String, input: Map<String, Any?> = Accidents.route("窓口で全額"), reason: String = "保険会社がやめた") =
        clerk.refused("switchPaymentRoute", *arguments(from, input), "reason" to reason, select = TRAFFIC_ACCIDENT)
    private fun StatementScene.charge(session: Long) = base.scene.accounting(session)["charges"].rows.single { it["accident"].isObject }
    private fun JsonNode.yen(name: String) = text(name)!!.toBigDecimal().toInt()
    private fun JsonNode.routes() = this["routes"].rows.map { row -> listOf("method", "startDate", "endDate", "endReason").map { row["route"].text(it) } }.toList()

    @Test
    fun `UC-088 BR-355 BR-358 切り替える日の前日で終え、その日から後の会計だけを要再確定にし、差額を未収にする`(): Unit = with(StatementScene(this)) {
        val sessions = listOf(treated("2026-06-15"), treated("2026-06-20"))
        val preview = previewSwitch("2026-06-20")
        assertEquals<List<Any?>>(listOf("一括対応", listOf("2026-06-20"), true), listOf(preview["current"].text("method"), preview["accountings"].rows.map { it.text("date") }.toList(), preview["canSwitch"].asBoolean()))
        // 確かめるだけでは、何も変わらない
        assertEquals(listOf("確定", "確定"), sessions.map { base.scene.accounting(it)["accounting"].text("status") })
        val view = switch("2026-06-20", note = "架空の理由")
        assertEquals(listOf(listOf("一括対応", "2026-06-15", "2026-06-19", "保険会社がやめた"), listOf("窓口で全額", "2026-06-20", null, null)), view.routes())
        assertEquals(listOf("確定", "要再確定"), sessions.map { base.scene.accounting(it)["accounting"].text("status") })
        assertEquals(listOf(0, 1716), sessions.map { charge(it).yen("amount") })
        confirmAccounting(sessions.last())
        val unpaid = clerk.query("patientInvoices", "patientId" to base.patient, select = "session { id } invoice { balance }").rows.single { it["session"].recordId == sessions.last() }
        assertEquals(1716, unpaid["invoice"].yen("balance"))
    }

    @Test
    fun `UC-088 A4 BR-302 BR-350 健康保険に切り替えると、点数と負担割合が変わり、置き換えた項目が元に戻り、特記事項が付く`(): Unit = with(StatementScene(this)) {
        val session = base.scene.visit(base.patient, "2026-06-20T10:00:00+09:00").also { base.scene.finish(it) }
        val unit = with(base.scene) { accounting(session).unit("架空の初診料")["unit"].recordId }
        base.scene.act("updateCalculationUnit", "calculationUnitId" to unit, "input" to mapOf("insuranceCombinationId" to base.combination))
        assertContains(with(base.scene) { accounting(session).names() }, "初診料（労災・自賠責）")
        switch("2026-06-18", Accidents.route("健康保険"), "患者が希望した")
        val after = base.scene.accounting(session)
        assertContains(with(base.scene) { after.names() }, "架空の初診料")
        assertEquals(listOf("協会（第三者行為 2026-06-10）", 300), charge(session).let { listOf(it.text("insuranceName"), it.yen("amount")) })
        val note = clerk.query("receiptSpecialNotes", "patientId" to base.patient, select = "id code startDate endDate").rows.single()
        assertEquals(listOf("10 第三", "2026-06-01", null), listOf("code", "startDate", "endDate").map { note.text(it) })
        // 健康保険をやめると、終わりの日が入る
        switch("2026-06-25", reason = "患者が希望した")
        assertEquals("2026-06-24", clerk.query("receiptSpecialNotes", "patientId" to base.patient, select = "endDate").rows.single().text("endDate"))
    }

    @Test
    fun `UC-088 A1 送付済の明細書は請求後変更になり、残った日で新しい版を作れる`(): Unit = with(StatementScene(this).ready()) {
        val first = confirm()["statement"].recordId
        clerk.mutate("recordStatementSent", "id" to first, "on" to "2026-07-06", select = "status")
        val shown = previewSwitch("2026-06-18")["statements"].rows.single()
        assertEquals(first to true, shown["statement"].recordId to shown["hasRest"].asBoolean())
        switch("2026-06-18")
        val row = months().single { it["statement"].isObject }
        assertEquals(true, row["statement"]["needsRevision"].asBoolean())
        assertRule("BR-339", clerk.refused("cancelAccidentStatement", "id" to first, select = "status"))
        // 診断書料 5,000 円と明細書料 3,000 円
        assertEquals(1716 + 8000, confirm("replacesId" to first, "periodEnd" to "2026-06-17")["statement"].yen("billedAmount"))
    }

    @Test
    fun `UC-088 A1 残る日がなくなった明細書は、取り消せる`(): Unit = with(StatementScene(this).ready()) {
        treated("2026-07-02")
        at("2026-08-03T10:00")
        certify(1, "2026-07-01", "2026-07-31")
        val july = confirm("periodStart" to "2026-07-01", "periodEnd" to "2026-07-31")["statement"].recordId
        assertEquals(false, previewSwitch("2026-07-01")["statements"].rows.single()["hasRest"].asBoolean())
        switch("2026-07-01")
        assertEquals("取消済", clerk.mutate("cancelAccidentStatement", "id" to july, select = "status").text("status"))
        assertTrue(months().none { it["statement"].isObject })
        assertRule("BR-339", clerk.refused("cancelAccidentStatement", "id" to july, select = "status"))
    }

    @Test
    fun `UC-088 A2 BR-357 入金のある明細書の期間には切り替えられず、入金を取り消すと切り替えられる`(): Unit = with(PaymentScene(this)) {
        val paid = pay(5000)["payment"].recordId
        with(scene) {
            val preview = previewSwitch("2026-06-20")
            assertEquals(false to 5000, preview["canSwitch"].asBoolean() to preview["statements"].rows.single().yen("paidAmount"))
            assertContains(preview["blockers"].rows.single().asString(), "入金")
            assertRule("BR-357", refuseSwitch("2026-06-20"))
            // 明細書の期間の後には、切り替えられる
            assertEquals(true, previewSwitch("2026-07-01")["canSwitch"].asBoolean())
            clerk.mutate("cancelInsurerPayment", "id" to paid, select = "payment { id }")
            assertEquals(2, switch("2026-06-20")["routes"].size())
        }
    }

    @Test
    fun `UC-088 BR-355 BR-358 同じ日から変えられるのは登録を間違えたときだけで、同じ支払方法と、理由のないものは断る`(): Unit = with(StatementScene(this)) {
        assertRule("BR-355", refuseSwitch("2026-06-15"))
        assertRule("BR-355", refuseSwitch("2026-06-14"))
        assertRule("BR-358", refuseSwitch("2026-06-20", reason = "治療が終わった"))
        assertRule("BR-312", refuseSwitch("2026-06-20", Accidents.route("労災")))
        assertEquals(listOf(listOf("窓口で全額", "2026-06-15", null, null)), switch("2026-06-15", reason = "登録を間違えた", note = "架空の補足").routes())
        // 置き換えても、前の支払方法と理由は残る
        val note = clerk.query("patientTrafficAccidents", "patientId" to base.patient, select = "routes { route { correctionNote } }").rows.single()["routes"].rows.single()["route"].text("correctionNote")
        assertEquals("2026-06-30 「一括対応」（架空損害保険）を置き換えた。登録を間違えた：架空の補足", note)
        assertContains(refuseSwitch("2026-06-20").reasons.single(), "同じ")
        assertContains(previewSwitch("2026-06-20")["blockers"].rows.single().asString(), "同じ")
    }

    @Test
    fun `UC-088 事前条件 支払方法が確認中なら、切り替えずに決める`() {
        val clinic = clinic()
        val accident = Accidents.register(clinic.admin, clinic.patient())["accident"].recordId
        val args = arrayOf("accidentId" to accident, "startDate" to "2026-06-20", "input" to Accidents.route("窓口で全額"))
        assertRule("BR-316", clinic.admin.refused("switchPaymentRoute", *args, "reason" to "その他", select = TRAFFIC_ACCIDENT))
    }

    @Test
    fun `BR-356 支払方法が変わっても、病名も事故も終わらない`(): Unit = with(StatementScene(this)) {
        fun diseases() = clerk.query("patientDiseases", "patientId" to base.patient, select = "disease { id endDate }").toString()
        val before = diseases()
        val view = switch("2026-06-20")
        assertEquals(before, diseases())
        assertEquals("治療中", view["accident"].text("status"))
    }

    @Test
    fun `UC-088 A3 入院中に切り替えると、入院の保険組合せも、その日から変わる`(): Unit = with(InpatientScene(this.also { at("2026-06-15T10:00") })) {
        AccidentFeeItems.register(clerk, AccidentFeeItems.room)
        LiabilityStandards.register(clerk)
        val person = AccidentPatient(clinic, clerk)
        Accidents.lumpSum(clerk, person.patient, person.accident)
        val stay = admit(person.patient, "2026-06-15")
        insure(stay, person.patient, person.name, "2026-06-15")
        at("2026-06-20T20:00")
        import(stay, "2026-06-15", "2026-06-20")
        val args = arrayOf("accidentId" to person.accident, "startDate" to "2026-06-18", "input" to Accidents.route("健康保険"))
        val preview = clerk.query("previewRouteSwitch", *args, select = ROUTE_SWITCH)["calendars"].rows.single()
        assertEquals(listOf("2026-06-18", "2026-06-19", "2026-06-20"), preview["dates"].rows.map { it.asString() }.toList())
        clerk.mutate("switchPaymentRoute", *args, "reason" to "保険会社がやめた", select = TRAFFIC_ACCIDENT)
        drainQueue()
        val charges = clerk.query("costCalendar", "id" to calendarId(stay), select = "charges { insuranceName burdenRate accident { payer } }")["charges"].rows.toList()
        assertEquals(listOf<Pair<String?, String?>>("自賠責（2026-06-01）" to "架空損害保険", "協会（第三者行為 2026-06-01）" to "患者"), charges.map { it.text("insuranceName") to it["accident"].text("payer") })
    }

    @Test
    fun `BR-357 前の月にさかのぼって健康保険に切り替えると、月遅れのレセプトになる`(): Unit = with(StatementScene(this)) {
        val session = base.visit("2026-06-15T10:00:00+09:00").also { base.add(it, mapOf("procedureCode" to "6")) }
        confirmAccounting(session)
        at("2026-08-03T10:00")
        fun receipts(month: String) = clerk.mutate("openReceipts", "claimMonth" to month, select = RECEIPTS)["receipts"].rows.toList()
        assertEquals(emptyList(), receipts("2026-07"))
        switch("2026-06-15", Accidents.route("健康保険"), "登録を間違えた")
        confirmAccounting(session)
        drainQueue()
        // 締め切った月のレセプトを保留し、後の月に請求する（UC-070）
        val late = receipts("2026-07").single()["receipt"].recordId
        clerk.mutate("holdReceipt", "id" to late, select = "receipt { id }")
        clerk.mutate("releaseReceipt", "id" to late, "claimMonth" to "2026-08", "insuranceConfirmed" to true, select = "receipt { id }")
        val receipt = receipts("2026-08").single()
        assertEquals("2026-06" to 70, receipt["receipt"].text("treatmentMonth") to receipt["receipt"]["totalPoints"].asInt())
    }

    @Test
    fun `NFR-011 ほかの医療機関の事故は、切り替えも、明細書の取り消しもできない`(): Unit = with(StatementScene(this).ready()) {
        val made = confirm()["statement"].recordId
        val stranger = clinic("架空の別の病院").admin
        val args = arguments("2026-06-20", Accidents.route("窓口で全額"))
        assertEquals("NOT_FOUND", stranger.refusedQuery("previewRouteSwitch", *args, select = "canSwitch").code)
        assertEquals("NOT_FOUND", stranger.refused("switchPaymentRoute", *args, "reason" to "その他", select = TRAFFIC_ACCIDENT).code)
        assertEquals("NOT_FOUND", stranger.refused("cancelAccidentStatement", "id" to made, select = "id").code)
    }
}
