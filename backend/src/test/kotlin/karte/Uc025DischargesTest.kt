package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Uc025DischargesTest : KuraseconTest() {
    private val view = "hospitalization { id status dischargedOn dischargeDestination }"

    @Test
    fun `UC-025 退院予定を登録すると一覧に出て、当日に退院先を入れて完了すると病床が空く`() {
        val clinic = clinic()
        val id = clinic.admit(clinic.patient(), clinic.doctor())
        val planned = clinic.admin.mutate("planDischarge", "hospitalizationId" to id, "plannedOn" to "2026-06-20", select = view)
        assertEquals("退院予定", planned["hospitalization"].text("status"))
        assertEquals(id, clinic.admin.query("plannedHospitalizations", "status" to "退院予定", select = view).rows.single()["hospitalization"].recordId)
        at("2026-06-20T11:00")
        clinic.admin.refused("completeDischarge", "hospitalizationId" to id, "dischargeDestination" to " ", select = view)
        val done = clinic.admin.mutate("completeDischarge", "hospitalizationId" to id, "dischargeDestination" to "家庭", select = view)["hospitalization"]
        assertEquals(listOf("退院済", "2026-06-20", "家庭"), listOf(done.text("status"), done.text("dischargedOn"), done.text("dischargeDestination")))
        assertEquals(0, clinic.admin.query("inpatients", select = view).size())
    }

    @Test
    fun `UC-025 A1 退院の予定日を直せる`() {
        val clinic = clinic()
        val id = clinic.admit(clinic.patient(), clinic.doctor())
        clinic.admin.mutate("planDischarge", "hospitalizationId" to id, "plannedOn" to "2026-06-20", select = view)
        val changed = clinic.admin.mutate("planDischarge", "hospitalizationId" to id, "plannedOn" to "2026-06-25", select = view)["hospitalization"]
        assertEquals(listOf("退院予定", "2026-06-25"), listOf(changed.text("status"), changed.text("dischargedOn")))
    }

    @Test
    fun `UC-025 A2 退院と同じ日に、新しい入院を登録できる`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val doctor = clinic.doctor()
        val first = clinic.admit(patient, doctor, "2026-06-10")
        clinic.admin.mutate("completeDischarge", "hospitalizationId" to first, "dischargeDestination" to "家庭", select = view)
        clinic.admit(patient, doctor, "2026-06-15")
        assertEquals(2, clinic.admin.query("hospitalizations", "patientId" to patient, select = view).size())
    }

    @Test
    fun `UC-025 A3 退院を取り消すと入院中に戻る`() {
        val clinic = clinic()
        val id = clinic.admit(clinic.patient(), clinic.doctor(), "2026-06-10")
        clinic.admin.mutate("completeDischarge", "hospitalizationId" to id, "dischargeDestination" to "家庭", select = view)
        val back = clinic.admin.mutate("cancelDischarge", "hospitalizationId" to id, select = view)["hospitalization"]
        assertEquals("入院中", back.text("status"))
        assertTrue(back["dischargedOn"].isNull)
    }

    @Test
    fun `UC-025 ほかの医療機関の患者は退院させられない`() {
        val clinic = clinic()
        val other = clinic("架空の別の病院")
        val id = clinic.admit(clinic.patient(), clinic.doctor())
        assertEquals("NOT_FOUND", other.admin.refused("completeDischarge", "hospitalizationId" to id, "dischargeDestination" to "家庭", select = view).code)
    }
}
