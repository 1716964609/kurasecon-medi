package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import tools.jackson.databind.JsonNode

/** 同じ日に、二つの診療科を受診する。点数と薬は、すべて架空のもの */
class Uc027OtherDepartmentOrdersTest : KuraseconTest() {
    private val select = "orderId reason isOtherDepartment"

    private inner class Scene(val base: OutpatientScene) {
        val patient = base.clinic.patient().also { base.clinic.insurance(it); base.disease(it) }
        val internal = base.visit(patient)
        val eye = base.visit(patient, "2026-06-15T11:00:00+09:00", "眼科")
        val eyeOrder = base.prescribe(eye, base.rp(1))

        fun waiting(session: Long = internal) = base.clerk.query("otherDepartmentOrders", "sessionId" to session, select = select).rows
        fun decline(order: Long = eyeOrder, session: Long = internal): List<JsonNode> =
            base.clerk.mutate("declineOtherDepartmentOrder", "sessionId" to session, "orderId" to order, select = select).rows
        fun unimported(session: Long) = base.accounting(session)["unimportedOrders"].rows.map { it["orderId"].asLong() }
    }

    private fun scene() = Scene(OutpatientScene(this))

    @Test
    fun `UC-027 A5 同じ日に他の診療科で出したオーダーも、未取込として示し、取り込まないことを選べる`(): Unit = with(scene()) {
        val shown = waiting().single()
        assertEquals(eyeOrder to true, shown["orderId"].asLong() to shown["isOtherDepartment"].asBoolean())
        assertContains(shown.text("reason")!!, "眼科")
        assertEquals(0, decline().size)
        base.finish(internal)
        val view = base.accounting(internal)
        assertEquals(0 to true, view["unimportedOrders"].size() to view["canConfirm"].asBoolean())
        assertEquals(emptyList(), with(base) { view.names() }.filter { it.startsWith("架空の薬") }, "他科の薬は、この会計に入らない")
    }

    @Test
    fun `UC-027 A5 取り込まないと決めても、オーダーを出した診療科の会計には取り込まれる`(): Unit = with(scene()) {
        decline()
        base.finish(eye)
        assertEquals(listOf("架空の薬1"), with(base) { accounting(eye).names() }.filter { it.startsWith("架空の薬") })
        assertEquals(emptyList(), unimported(eye))
    }

    @Test
    fun `UC-027 A5 FR-087 他の診療科の未取込のオーダーを処理しない限り、会計を確定できない`(): Unit = with(scene()) {
        base.finish(internal)
        val view = base.accounting(internal)
        assertEquals(listOf(eyeOrder) to false, unimported(internal) to view["canConfirm"].asBoolean())
        base.refuse("handleOrderCost", "sessionAccountingId" to view["accounting"].recordId, "orderId" to eyeOrder, "resolution" to "会計に取り込む")
        assertEquals(true, base.handle(view, eyeOrder, "取り込まない")["canConfirm"].asBoolean())
    }

    @Test
    fun `UC-027 A5 オーダーを出した診療科の会計に取り込まれたものは、未取込として示さない`(): Unit = with(scene()) {
        base.finish(eye)
        assertEquals(0, waiting().size)
        base.clerk.refused("declineOtherDepartmentOrder", "sessionId" to internal, "orderId" to eyeOrder, select = select)
    }

    @Test
    fun `UC-027 A5 注射も未取込として示し、実施して取り込まれると示さない`(): Unit = with(scene()) {
        val injection = base.inject(eye, "10:00")
        assertEquals(setOf(eyeOrder, injection), waiting().map { it["orderId"].asLong() }.toSet())
        base.administer(base.tasks(injection).single(), base.clerk.query("patient", "id" to patient, select = "patient { patientNumber }")["patient"].text("patientNumber")!!)
        base.finish(eye)
        assertEquals(0, waiting().size)
    }

    @Test
    fun `UC-027 A5 別の日と、ほかの患者のオーダーは示さない`(): Unit = with(scene()) {
        val next = base.visit(patient, "2026-06-16T10:00:00+09:00")
        assertEquals(0, waiting(next).size)
        val stranger = base.visit(base.clinic.patient())
        assertEquals(0, waiting(stranger).size)
        base.clerk.refused("declineOtherDepartmentOrder", "sessionId" to stranger, "orderId" to eyeOrder, select = select)
    }

    @Test
    fun `UC-027 A5 ほかの医療機関の受付のオーダーは見えず、処理できない`(): Unit = with(scene()) {
        val outsider = clinic("架空の別の病院").admin
        assertEquals("NOT_FOUND", outsider.refusedQuery("otherDepartmentOrders", "sessionId" to internal, select = select).code)
        assertEquals("NOT_FOUND", outsider.refused("declineOtherDepartmentOrder", "sessionId" to internal, "orderId" to eyeOrder, select = select).code)
    }
}
