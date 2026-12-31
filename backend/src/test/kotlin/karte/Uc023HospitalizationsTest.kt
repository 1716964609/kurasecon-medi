package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Uc023HospitalizationsTest : KuraseconTest() {
    private val select = "hospitalization { id status admittedOn feeStartDate startDateReason } ward { name } room { name } department { name } insuranceName dayNumber isStartDateUnverified"

    @Test
    fun `UC-023 予定を登録し、到着後に完了すると入院中になり、保険組合せと当月のコストカレンダーができる`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        clinic.insurance(patient)
        val planned = clinic.admin.mutate(
            "planHospitalization", "patientId" to patient, "input" to clinic.admissionInput(doctor, "2026-06-15", "admissionSource" to "家庭"), select = select,
        )
        val id = planned["hospitalization"].recordId
        assertEquals("入院予定", planned["hospitalization"].text("status"))
        assertEquals(0, clinic.admin.query("inpatients", select = "ward { id }").size())
        val done = clinic.admin.mutate("completeAdmission", "id" to id, select = select)
        assertEquals("入院中", done["hospitalization"].text("status"))
        assertEquals("協会", done.text("insuranceName"))
        assertEquals(1, done["dayNumber"].asInt())
        assertEquals(listOf<String?>("101"), clinic.admin.query("inpatients", "wardId" to clinic.ward(), select = "room { name }").rows.map { it["room"].text("name") })
        drainQueue()
        assertEquals(listOf<String?>("2026-06"), clinic.admin.query("costCalendars", "hospitalizationId" to id, select = "yearMonth").texts("yearMonth"))
    }

    @Test
    fun `UC-023 A1 日付と病室が決まっていなくても予定を登録でき、決めてから入院を完了する`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val id = clinic.plan(clinic.patient(), doctor, null, "roomId" to null)
        val plan = clinic.admin.query("hospitalization", "id" to id, select = select)
        assertEquals("架空病棟", plan["ward"].text("name"))
        assertTrue(plan["room"].isNull && plan["hospitalization"]["admittedOn"].isNull)
        clinic.admin.refused("completeAdmission", "id" to id, select = select)
        clinic.admin.mutate("updateHospitalization", "id" to id, "input" to clinic.admissionInput(doctor, "2026-06-15"), select = select)
        assertEquals("入院中", clinic.admin.mutate("completeAdmission", "id" to id, select = select)["hospitalization"].text("status"))
    }

    @Test
    fun `UC-023 A2 転院のときは入院起算日を入力し、日数を続けて数える`() {
        val clinic = clinic()
        val id = clinic.admit(clinic.patient(), clinic.doctor(), "2026-06-15", "feeStartDate" to "2026-06-06")
        val view = clinic.admin.query("hospitalization", "id" to id, select = select)
        assertEquals("2026-06-06", view["hospitalization"].text("feeStartDate"))
        assertEquals("通算", view["hospitalization"].text("startDateReason"))
        assertEquals(10, view["dayNumber"].asInt())
    }

    @Test
    fun `UC-023 A3 医事課がコストカレンダーを削除した後だけ、入院を取り消せる`() {
        val clinic = clinic()
        val id = clinic.admit(clinic.patient(), clinic.doctor())
        drainQueue()
        val refusal = clinic.admin.refused("cancelHospitalization", "id" to id)
        assertRule("BR-279", refusal)
        assertEquals("コストカレンダー（2026-06）が残っています。先に、医事課がコストカレンダーを削除してください", refusal.reasons.single())
        val calendar = clinic.admin.query("costCalendars", "hospitalizationId" to id, select = "id")[0].recordId
        clinic.admin.mutate("deleteCostCalendar", "id" to calendar)
        clinic.admin.mutate("cancelHospitalization", "id" to id)
        assertEquals("NOT_FOUND", clinic.admin.refusedQuery("hospitalization", "id" to id, select = select).code)
    }

    @Test
    fun `BR-279 入院を取り消せないときは、残っている記録を、すべてまとめて知らせる`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val id = clinic.admit(clinic.patient(), doctor, "2026-06-10")
        val visit = mapOf("visitedOn" to "2026-06-15", "institutionName" to "架空眼科", "institutionCode" to "9999999", "departmentName" to "眼科", "reason" to "架空の専門的な検査")
        clinic.admin.mutate("registerOutsideVisit", "hospitalizationId" to id, "input" to visit, select = "outsideVisit { id }")
        doctor.mutate("orderImaging", "header" to mapOf("hospitalizationId" to id), "input" to clinic.imagingInput(), select = "order { id }")
        drainQueue()
        val reasons = clinic.admin.refused("cancelHospitalization", "id" to id).reasons
        assertEquals(listOf("コストカレンダー", "オーダー", "他院の受診").toSet(), listOf("コストカレンダー", "オーダー", "他院の受診").filter { name -> reasons.any { name in it } }.toSet())
        assertEquals(3, reasons.size)
        assertEquals("入院中", clinic.admin.query("hospitalization", "id" to id, select = select)["hospitalization"].text("status"), "何も消えない")
    }

    @Test
    fun `BR-050 入院起算日は入院日より後にできない`() {
        val clinic = clinic()
        val input = clinic.admissionInput(clinic.doctor(), "2026-06-15", "feeStartDate" to "2026-06-16")
        assertRule("BR-050", clinic.admin.refused("planHospitalization", "patientId" to clinic.patient(), "input" to input, select = select))
    }

    @Test
    fun `BR-051 有効期間外の病棟と病室には入院できない`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        val old = clinic.ward("閉じた病棟", "一般", "validTo" to "2026-05-31")
        val closed = clinic.room(clinic.ward(), "閉じた病室", "validTo" to "2026-05-31")
        for (more in listOf(arrayOf<Pair<String, Any?>>("wardId" to old, "roomId" to null), arrayOf("roomId" to closed))) {
            assertRule("BR-051", clinic.admin.refused("planHospitalization", "patientId" to patient, "input" to clinic.admissionInput(doctor, "2026-06-15", *more), select = select))
        }
    }

    @Test
    fun `BR-052 保険がなければ自費とし、後で保険を登録しても自動では変わらず、職員が選んで変える`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val id = clinic.admit(patient, clinic.doctor())
        clinic.insurance(patient)
        assertEquals("自費", clinic.admin.query("hospitalization", "id" to id, select = select).text("insuranceName"))
        val combination = clinic.admin.query("insuranceCombinations", "patientId" to patient, select = "id name").rows.first { it.text("name") == "協会" }.recordId
        val changed = clinic.admin.mutate(
            "setHospitalizationInsurance", "hospitalizationId" to id, "insuranceCombinationId" to combination, "startDate" to "2026-06-15", select = select,
        )
        assertEquals("協会", changed.text("insuranceName"))
    }

    @Test
    fun `UC-023 同じ患者の入院の期間は重ならない`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        clinic.admit(patient, doctor, "2026-06-10")
        val second = clinic.plan(patient, doctor, "2026-06-15")
        assertEquals("CONFLICT", clinic.admin.refused("completeAdmission", "id" to second, select = select).code)
    }

    @Test
    fun `UC-023 ほかの医療機関の入院は見えず、変えられない`() {
        val clinic = clinic()
        val other = clinic("架空の別の病院")
        val id = clinic.admit(clinic.patient(), clinic.doctor())
        assertEquals("NOT_FOUND", other.admin.refusedQuery("hospitalization", "id" to id, select = select).code)
        assertEquals("NOT_FOUND", other.admin.refused("cancelHospitalization", "id" to id).code)
        assertEquals("NOT_FOUND", other.admin.refusedQuery("costCalendars", "hospitalizationId" to id, select = "id").code)
        assertEquals(0, other.admin.query("inpatients", select = "ward { id }").size())
    }
}
