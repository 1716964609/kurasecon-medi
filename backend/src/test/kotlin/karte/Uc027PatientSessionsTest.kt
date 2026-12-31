package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertEquals
import tools.jackson.databind.JsonNode

class Uc027PatientSessionsTest : KuraseconTest() {
    private val select = "sessions { session { id scheduledAt status } visitPurpose { name } doctor { name } hasRecord } hasMore"
    private fun ids(page: JsonNode) = page["sessions"].rows.map { it["session"].recordId }

    @Test
    fun `UC-027 UC-028 患者の外来の受付を、過去のものも含めて新しい順に返し、診療録があるかを示す`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        val past = clinic.session(patient, doctor, "2026-04-15T10:00:00+09:00")
        val today = clinic.session(patient, doctor)
        val future = clinic.session(patient, doctor, "2026-06-22T10:00:00+09:00")
        clinic.session(clinic.patient(), doctor)
        doctor.mutate("openOutpatientRecord", "sessionId" to past, select = "isEditable")
        doctor.mutate("saveOutpatientRecord", "sessionId" to past, "input" to mapOf("content" to "架空の記録"), select = "id")

        val page = clinic.staff(occupation = "看護師").query("patientSessions", "patientId" to patient, select = select)
        assertEquals(listOf(future, today, past), ids(page), "ほかの患者の受付は含まない")
        assertEquals(listOf(false, false, true), page["sessions"].rows.map { it["hasRecord"].asBoolean() })
        assertEquals(listOf<String?>("受付", "受付", "診察中"), page["sessions"].rows.map { it["session"].text("status") })
        assertEquals("内科", page["sessions"][0]["visitPurpose"].text("name"))
        assertEquals("false", page.text("hasMore"))
    }

    @Test
    fun `UC-027 破棄された診療録は、ないものとする`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        val session = clinic.session(patient, doctor)
        val clerk = clinic.staff()
        clerk.mutate("openOutpatientRecord", "sessionId" to session, select = "isEditable")
        clerk.mutate("saveOutpatientRecord", "sessionId" to session, "input" to mapOf("content" to "架空の代行入力"), select = "id")
        fun hasRecord() = doctor.query("patientSessions", "patientId" to patient, select = select)["sessions"][0]["hasRecord"].asBoolean()
        assertEquals(true, hasRecord())
        val request = doctor.query("confirmationRequests", select = "id").rows.single().recordId
        doctor.mutate("decideConfirmation", "id" to request, "isApproved" to false, select = "id")
        assertEquals(false, hasRecord())
    }

    @Test
    fun `UC-027 続きを読むと、同じ日時の受付があっても、抜けも重なりもない`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        val all = listOf("2026-04-10", "2026-05-10").flatMap { day -> listOf("内科", "外科", "眼科").map { clinic.session(patient, doctor, "${day}T10:00:00+09:00", it) } }
        val seen = mutableListOf<Long>()
        val more = mutableListOf<String?>()
        var after: Map<String, Any?>? = null
        repeat(3) {
            val page = doctor.query("patientSessions", "patientId" to patient, "after" to after, "limit" to 2, select = select)
            seen += ids(page)
            more += page.text("hasMore")
            after = page["sessions"].rows.last()["session"].let { mapOf("scheduledAt" to it.text("scheduledAt"), "id" to it.recordId) }
        }
        assertEquals(all.reversed(), seen)
        assertEquals(listOf<String?>("true", "true", "false"), more)
        assertEquals(1, ids(doctor.query("patientSessions", "patientId" to patient, "limit" to 0, select = select)).size, "件数は 1 件以上にする")
    }

    @Test
    fun `UC-027 ほかの医療機関の患者の受付は見えない`() {
        val clinic = clinic()
        val patient = clinic.patient()
        clinic.session(patient, clinic.doctor())
        assertEquals("NOT_FOUND", clinic("別の架空病院").admin.refusedQuery("patientSessions", "patientId" to patient, select = select).code)
    }
}
