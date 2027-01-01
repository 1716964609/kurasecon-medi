package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertEquals

class Uc016SessionsTest : KuraseconTest() {
    private val select = "session { id status patientMemo } patient { name } visitPurpose { name } doctor { id }"

    private fun Clinic.input(doctor: User, purpose: String = "内科", at: String = "2026-06-15T10:00:00+09:00", memo: String? = null) =
        mapOf("visitPurposeId" to visitPurpose(purpose), "doctorId" to doctor.staffId, "scheduledAt" to at, "patientMemo" to memo)

    @Test
    fun `UC-016 受け付けると、状態が「受付」になり、担当医の一覧に待機中の患者が出る`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val patient = clinic.patient("架空 花子")
        val saved = clinic.staff().mutate("registerSession", "patientId" to patient, "input" to clinic.input(doctor), select = select)
        assertEquals("受付", saved["session"].text("status"))
        val waiting = doctor.query("sessions", "doctorId" to doctor.staffId, "status" to "受付", select = select)
        assertEquals("架空 花子", waiting[0]["patient"].text("name"))
        assertEquals(0, doctor.query("sessions", "doctorId" to clinic.doctor().staffId, select = select).size())
    }

    @Test
    fun `UC-016 A1 同じ日に複数の診療科を受診するときは、1 件ずつ作る`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        clinic.session(patient, doctor, purpose = "内科")
        clinic.session(patient, doctor, at = "2026-06-15T11:00:00+09:00", purpose = "整形外科")
        val today = clinic.admin.query("sessions", "patientId" to patient, select = select)
        assertEquals(listOf<String?>("内科", "整形外科"), today.rows.map { it["visitPurpose"].text("name") })
    }

    @Test
    fun `UC-016 A2 間違えた受付を取り消すと、なくなる`() {
        val clinic = clinic()
        val id = clinic.session(clinic.patient(), clinic.doctor())
        clinic.admin.mutate("cancelSession", "id" to id)
        assertEquals(0, clinic.admin.query("sessions", select = select).size())
    }

    @Test
    fun `BR-030 同じ日の同じ診療科の受付は 1 件だけとする`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        clinic.session(patient, doctor)
        assertRule("BR-030", clinic.admin.refused("registerSession", "patientId" to patient, "input" to clinic.input(doctor), select = select))
        clinic.session(patient, doctor, at = "2026-06-16T10:00:00+09:00")
    }

    @Test
    fun `BR-030 もう一度受け付けると確かめれば、同じ日の同じ来院目的でも受け付け、その受付の時刻も直せる`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        clinic.session(patient, doctor)
        val again = clinic.input(doctor, at = "2026-06-15T15:00:00+09:00")
        assertRule("BR-030", clinic.admin.refused("registerSession", "patientId" to patient, "input" to again + ("isRepeatVisit" to false), select = select))
        val second = clinic.admin.mutate("registerSession", "patientId" to patient, "input" to again + ("isRepeatVisit" to true), select = select)["session"].recordId
        assertEquals(2, clinic.admin.query("sessions", "patientId" to patient, select = select).size())
        clinic.admin.mutate("updateSession", "id" to second, "input" to clinic.input(doctor, at = "2026-06-15T15:30:00+09:00"), select = select)
        val other = clinic.session(patient, doctor, at = "2026-06-16T10:00:00+09:00")
        val moved = clinic.input(doctor, at = "2026-06-15T16:00:00+09:00")
        assertRule("BR-030", clinic.admin.refused("updateSession", "id" to other, "input" to moved, select = select))
        clinic.admin.mutate("updateSession", "id" to other, "input" to moved + ("isRepeatVisit" to true), select = select)
    }

    @Test
    fun `BR-031 当日の備考は、その受付だけで有効である`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        clinic.admin.mutate("registerSession", "patientId" to patient, "input" to clinic.input(doctor, memo = "車椅子"), select = select)
        clinic.session(patient, doctor, at = "2026-06-16T10:00:00+09:00")
        fun memo(on: String) = clinic.admin.query("sessions", "on" to on, select = select)[0]["session"].text("patientMemo")
        assertEquals(listOf("車椅子", null), listOf(memo("2026-06-15"), memo("2026-06-16")))
    }

    @Test
    fun `UC-016 担当医には、在籍している医師だけを選べる`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val retiring = clinic.doctor()
        val change = mapOf("name" to "架空 医師", "occupation" to "医師", "retiredOn" to "2026-06-30")
        clinic.admin.mutate("updateStaff", "staffId" to retiring.staffId, "input" to change, select = "id")
        clinic.admin.refused("registerSession", "patientId" to patient, "input" to clinic.input(clinic.staff()), select = select)
        clinic.admin.refused("registerSession", "patientId" to patient, "input" to clinic.input(retiring, at = "2026-07-01T10:00:00+09:00"), select = select)
        assertEquals(0, clinic.admin.query("sessions", "on" to "2026-07-01", select = select).size())
    }

    @Test
    fun `UC-016 ほかの医療機関の受付は見えず、患者も受け付けられない`() {
        val clinic = clinic()
        val patient = clinic.patient()
        clinic.session(patient, clinic.doctor())
        val other = clinic("別の架空病院")
        assertEquals(0, other.admin.query("sessions", select = select).size())
        assertEquals("NOT_FOUND", other.admin.refused("registerSession", "patientId" to patient, "input" to other.input(other.doctor()), select = select).code)
    }
}
