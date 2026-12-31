package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

/** 時計は、初めは 2026-06-15 の 9 時 */
class Uc023BedOccupancyTest : KuraseconTest() {
    private val view = "hospitalization { id status dischargedOn dischargedAt }"

    private inner class Scene {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val ward = clinic.ward()
        val room = clinic.room(ward)

        fun bed(position: Int? = 1, room: Long = this.room) = arrayOf<Pair<String, Any?>>("wardId" to ward, "roomId" to room, "bedPosition" to position)
        fun plan(on: String?, position: Int? = 1, room: Long = this.room): Long = clinic.plan(clinic.patient(), doctor, on, *bed(position, room))
        fun admit(on: String = "2026-06-15", position: Int? = 1, room: Long = this.room): Long = clinic.admit(clinic.patient(), doctor, on, *bed(position, room))
        fun refusePlan(on: String, position: Int? = 1, room: Long = this.room) =
            clinic.admin.refused("planHospitalization", "patientId" to clinic.patient(), "input" to clinic.admissionInput(doctor, on, *bed(position, room)), select = view)
        fun complete(id: Long, at: String) = clinic.admin.mutate("completeAdmission", "id" to id, "admittedAt" to "$at:00+09:00", select = view)
        fun refuseComplete(id: Long, at: String) = clinic.admin.refused("completeAdmission", "id" to id, "admittedAt" to "$at:00+09:00", select = view)
        fun planDischarge(id: Long, on: String, time: String? = null) =
            clinic.admin.mutate("planDischarge", "hospitalizationId" to id, "plannedOn" to on, "plannedAt" to time?.let { "${on}T$it:00+09:00" }, select = view)
        fun discharge(id: Long, vararg at: Pair<String, Any?>) = clinic.admin.mutate("completeDischarge", "hospitalizationId" to id, "dischargeDestination" to "家庭", *at, select = view)["hospitalization"]
        fun move(at: String, position: Int, room: Long = this.room) = mapOf("movedAt" to "$at:00+09:00", "wardId" to ward, "roomId" to room, "bedPosition" to position)
    }

    @Test
    fun `BR-280 使っている病床には、ほかの患者を割り当てられない。位置が違えば割り当てられる`(): Unit = with(Scene()) {
        admit("2026-06-10")
        val refusal = refusePlan("2026-06-20")
        assertRule("BR-280", refusal)
        assertEquals("病室「101」の 1 番の病床は、患者番号 P1 の患者が、2026-06-10 から空く日が決まらないまま使っています", refusal.reasons.single())
        plan("2026-06-20", 2)
        assertRule("BR-280", refusePlan("2026-06-25", 2))
        repeat(2) { plan("2026-06-20", null) }
        plan("2026-06-20", 1, clinic.room(ward, "102"))
        clinic("別の架空病院").run { admit(patient(), doctor(), "2026-06-10", "bedPosition" to 1) }
    }

    @Test
    fun `BR-280 退院予定の後なら割り当てられ、退院の予定を延ばすと断る`(): Unit = with(Scene()) {
        val first = admit("2026-06-10")
        planDischarge(first, "2026-06-20")
        assertRule("BR-280", refusePlan("2026-06-19"))
        val next = plan("2026-06-21")
        planDischarge(first, "2026-06-21")
        assertRule("BR-280", clinic.admin.refused("planDischarge", "hospitalizationId" to first, "plannedOn" to "2026-06-22", select = view))
        assertRule("BR-280", clinic.admin.refused("cancelDischarge", "hospitalizationId" to first, select = view))
        assertEquals("2026-06-21", clinic.admin.query("hospitalization", "id" to first, select = view)["hospitalization"].text("dischargedOn"), "断ったときは、前の予定のまま")
        clinic.admin.mutate("cancelHospitalization", "id" to next)
        planDischarge(first, "2026-06-22")
    }

    @Test
    fun `BR-280 退院と入院が同じ日なら、時刻で判断する`(): Unit = with(Scene()) {
        val first = admit("2026-06-10")
        val next = plan("2026-06-15", 2)
        clinic.admin.refused("completeDischarge", "hospitalizationId" to first, "dischargeDestination" to "家庭", "dischargedAt" to "2026-06-15T09:01:00+09:00", select = view)
        planDischarge(first, "2026-06-15", "10:00")
        clinic.admin.mutate("updateHospitalization", "id" to next, "input" to clinic.admissionInput(doctor, "2026-06-15", *bed(1)), select = view)

        at("2026-06-15T13:00")
        assertRule("BR-280", refuseComplete(next, "2026-06-15T11:00"))
        val done = discharge(first, "dischargedAt" to "2026-06-15T12:00:00+09:00")
        assertEquals("2026-06-15" to "2026-06-15T12:00+09:00", done.text("dischargedOn") to done.text("dischargedAt"))
        assertRule("BR-280", refuseComplete(next, "2026-06-15T11:00"))
        complete(next, "2026-06-15T12:00")
        assertRule("BR-280", clinic.admin.refused("cancelDischarge", "hospitalizationId" to first, select = view))
    }

    @Test
    fun `BR-280 退院の時刻が分からなければ、同じ日の入院を断らない`(): Unit = with(Scene()) {
        val first = admit("2026-06-10")
        at("2026-06-15T13:00")
        assertEquals(null, discharge(first, "dischargedOn" to "2026-06-15").text("dischargedAt"))
        admit("2026-06-15")
        val third = admit("2026-06-15", 3)
        assertEquals("2026-06-15T13:00+09:00", discharge(third).text("dischargedAt"), "日付も日時も省けば、今の時刻になる")
    }

    @Test
    fun `BR-280 退院予定の時刻を過ぎても、退院を完了するまでは、次の患者は入れない`(): Unit = with(Scene()) {
        val first = admit("2026-06-10")
        planDischarge(first, "2026-06-14")
        val next = plan("2026-06-16")
        at("2026-06-16T10:00")
        assertRule("BR-280", refuseComplete(next, "2026-06-16T10:00"))
        discharge(first)
        complete(next, "2026-06-16T10:00")
    }

    @Test
    fun `BR-280 UC-024 移動でも、使っている病床を断り、移動した後の病床は空く`(): Unit = with(Scene()) {
        val first = admit("2026-06-10")
        val second = admit("2026-06-10", 2)
        fun refuseMove(id: Long, input: Map<String, Any?>) = clinic.admin.refused("planTransfer", "hospitalizationId" to id, "input" to input, select = "id")
        assertRule("BR-280", refuseMove(second, move("2026-06-16T10:00", 1)))
        val plan = clinic.admin.mutate("planTransfer", "hospitalizationId" to first, "input" to move("2026-06-16T10:00", 3), select = "id").recordId
        assertRule("BR-280", refuseMove(second, move("2026-06-16T09:30", 1)))
        val follow = clinic.admin.mutate("planTransfer", "hospitalizationId" to second, "input" to move("2026-06-16T10:00", 1), select = "id").recordId
        assertRule("BR-280", clinic.admin.refused("cancelTransfer", "id" to plan))
        at("2026-06-16T12:00")
        assertRule("BR-280", clinic.admin.refused("completeTransfer", "id" to follow, select = view))
        clinic.admin.mutate("completeTransfer", "id" to plan, select = view)
        clinic.admin.mutate("completeTransfer", "id" to follow, select = view)
        clinic.admin.mutate("planTransfer", "hospitalizationId" to first, "input" to move("2026-06-17T10:00", 2), select = "id")
    }

    @Test
    fun `BR-280 病床が一つの病室では、位置がなくても重なりを断り、二つ以上の病室では断らない`(): Unit = with(Scene()) {
        val single = clinic.room(ward, "201", "bedCount" to 1)
        val first = admit("2026-06-10", null, single)
        val refusal = refusePlan("2026-06-20", null, single)
        assertRule("BR-280", refusal)
        assertContains(refusal.reasons.single(), "病室「201」の 1 番")
        assertRule("BR-280", refusePlan("2026-06-20", 1, single))
        planDischarge(first, "2026-06-20")
        plan("2026-06-21", null, single)
        val double = clinic.room(ward, "202", "bedCount" to 2)
        repeat(2) { admit("2026-06-10", null, double) }
    }

    @Test
    fun `BR-280 BR-277 病室の内容を変えた後も、同じ病床とみなす`(): Unit = with(Scene()) {
        val single = clinic.room(ward, "201", "bedCount" to 1)
        admit("2026-06-10", 1, single)
        val changed = clinic.admin.mutate("changeRoom", "roomId" to single, "effectiveFrom" to "2026-07-01", "input" to mapOf("name" to "201", "bedCount" to 1, "roomCharge" to "1000"), select = "id").recordId
        val refusal = refusePlan("2026-07-10", 1, changed)
        assertRule("BR-280", refusal)
        assertContains(refusal.reasons.single(), "病室「201」の 1 番")
    }
}
