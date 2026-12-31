package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertEquals

class Uc024TransfersTest : KuraseconTest() {
    private val view = "ward { name } room { name } location { roomCharge } department { name } doctor { id }"

    @Test
    fun `BR-053 転棟は完了して初めて、居場所と室料差額が変わる`() {
        val clinic = clinic()
        val id = clinic.admit(clinic.patient(), clinic.doctor(), "2026-06-10")
        val ward = clinic.ward("架空の療養病棟", "療養")
        val room = clinic.room(ward, "201", "roomCharge" to "3000")
        val plan = clinic.admin.mutate(
            "planTransfer", "hospitalizationId" to id, "input" to mapOf("movedAt" to "2026-06-15T08:00:00+09:00", "wardId" to ward, "roomId" to room), select = "id isCompleted",
        )
        assertEquals("架空病棟", clinic.admin.query("hospitalization", "id" to id, select = view)["ward"].text("name"))
        val moved = clinic.admin.mutate("completeTransfer", "id" to plan.recordId, select = view)
        assertEquals("架空の療養病棟", moved["ward"].text("name"))
        assertEquals(0, "3000".toBigDecimal().compareTo(moved["location"].text("roomCharge")!!.toBigDecimal()))
        assertEquals(2, clinic.admin.query("movementHistory", "hospitalizationId" to id, select = "locations { id }")["locations"].size())
    }

    @Test
    fun `UC-024 転科と担当医の変更は、完了した日から有効になる`() {
        val clinic = clinic()
        val id = clinic.admit(clinic.patient(), clinic.doctor(), "2026-06-10")
        val surgeon = clinic.doctor()
        val input = mapOf("startDate" to "2026-06-16", "departmentId" to clinic.department("外科"), "doctorId" to surgeon.staffId)
        val plan = clinic.admin.mutate("planDepartmentChange", "hospitalizationId" to id, "input" to input, select = "id").recordId
        clinic.admin.refused("completeDepartmentChange", "id" to plan, select = view)
        at("2026-06-16T10:00")
        assertEquals("内科", clinic.admin.query("hospitalization", "id" to id, select = view)["department"].text("name"))
        val changed = clinic.admin.mutate("completeDepartmentChange", "id" to plan, select = view)
        assertEquals("外科", changed["department"].text("name"))
        assertEquals(surgeon.staffId, changed["doctor"].recordId)
    }

    @Test
    fun `UC-024 A1 予定を削除すると、患者は元の場所のままである`() {
        val clinic = clinic()
        val id = clinic.admit(clinic.patient(), clinic.doctor(), "2026-06-10")
        val input = mapOf("movedAt" to "2026-06-15T08:00:00+09:00", "wardId" to clinic.ward("別の病棟"))
        val plan = clinic.admin.mutate("planTransfer", "hospitalizationId" to id, "input" to input, select = "id").recordId
        clinic.admin.mutate("cancelTransfer", "id" to plan)
        assertEquals("架空病棟", clinic.admin.query("hospitalization", "id" to id, select = view)["ward"].text("name"))
        assertEquals("NOT_FOUND", clinic.admin.refused("completeTransfer", "id" to plan, select = view).code)
    }

    @Test
    fun `UC-024 入院中でない患者は移動できない`() {
        val clinic = clinic()
        val id = clinic.plan(clinic.patient(), clinic.doctor())
        val input = mapOf("movedAt" to "2026-06-15T08:00:00+09:00", "wardId" to clinic.ward("別の病棟"))
        clinic.admin.refused("planTransfer", "hospitalizationId" to id, "input" to input, select = "id")
    }

    @Test
    fun `UC-024 ほかの医療機関の患者は移動できない`() {
        val clinic = clinic()
        val other = clinic("架空の別の病院")
        val id = clinic.admit(clinic.patient(), clinic.doctor())
        assertEquals("NOT_FOUND", other.admin.refusedQuery("movementHistory", "hospitalizationId" to id, select = "locations { id }").code)
        val input = mapOf("movedAt" to "2026-06-15T09:30:00+09:00", "wardId" to other.ward())
        assertEquals("NOT_FOUND", other.admin.refused("planTransfer", "hospitalizationId" to id, "input" to input, select = "id").code)
    }
}
