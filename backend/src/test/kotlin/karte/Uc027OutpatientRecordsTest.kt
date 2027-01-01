package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Uc027OutpatientRecordsTest : KuraseconTest() {
    private val view = "session { status } record { id content status } pastRecords { id content } editorName isEditable"

    private fun User.open(session: Long) = mutate("openOutpatientRecord", "sessionId" to session, select = view)
    private fun User.write(session: Long, content: String) =
        mutate("saveOutpatientRecord", "sessionId" to session, "input" to mapOf("content" to content, "format" to "SOAP"), select = "id status content")
    private fun User.finish(session: Long) = mutate("finishConsultation", "sessionId" to session, select = view)
    private fun Clinic.requests(patient: Long) = admin.query("costSyncRequests", "patientId" to patient, select = "trigger targetFrom")

    @Test
    fun `UC-027 診療録を開くと診察中になり、診察を終えると会計待になって内容が会計に伝わる`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        val session = clinic.session(patient, doctor)
        assertEquals("診察中", doctor.open(session)["session"].text("status"))
        doctor.write(session, "架空の主訴：咳")
        val done = doctor.finish(session)
        assertEquals("会計待", done["session"].text("status"))
        assertTrue(done["editorName"].isNull, "編集ロックが外れる")
        drainQueue()
        assertEquals(listOf<String?>("診察終了"), clinic.requests(patient).texts("trigger"))
    }

    @Test
    fun `BR-060 下書きを保存しただけでは、会計に取り込まれない`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        val session = clinic.session(patient, doctor)
        doctor.open(session)
        doctor.write(session, "下書き")
        drainQueue()
        assertEquals(0, clinic.requests(patient).size())
    }

    @Test
    fun `UC-027 A1 BR-057 ほかの人が編集しているときは、名前が見え、閲覧だけできる`() {
        val clinic = clinic()
        val doctor = clinic.doctor(input = mapOf("name" to "架空 先に開いた医師"))
        val other = clinic.doctor()
        val session = clinic.session(clinic.patient(), doctor)
        doctor.open(session)
        val shown = other.open(session)
        assertEquals("架空 先に開いた医師", shown.text("editorName"))
        assertEquals(false, shown["isEditable"].asBoolean())
        assertRule("BR-057", other.refused("saveOutpatientRecord", "sessionId" to session, "input" to mapOf("content" to "上書き"), select = "id"))
        doctor.mutate("closeOutpatientRecord", "sessionId" to session)
        assertEquals(true, other.open(session)["isEditable"].asBoolean())
    }

    private fun User.keep(session: Long) = mutate("keepOutpatientRecordOpen", "sessionId" to session).asBoolean()

    @Test
    fun `UC-027 BR-493 最後の知らせから 2 分たつと、ほかの人が開ける。その後は、前の人の保存を断る`() {
        val clinic = clinic()
        val (doctor, nurse) = clinic.doctor() to clinic.staff(occupation = "看護師")
        val session = clinic.session(clinic.patient(), doctor)
        at("2026-06-16T10:00")
        doctor.open(session)
        at("2026-06-16T10:01")
        assertEquals(false, nurse.open(session)["isEditable"].asBoolean())
        assertEquals(false, nurse.keep(session), "ほかの人のロックは延ばせない")
        at("2026-06-16T10:02")
        assertEquals(true, nurse.open(session)["isEditable"].asBoolean())
        assertEquals(false, doctor.keep(session))
        assertRule("BR-057", doctor.refused("saveOutpatientRecord", "sessionId" to session, "input" to mapOf("content" to "上書き"), select = "id"))
        at("2026-06-16T10:10")
        assertRule("BR-057", doctor.refused("saveOutpatientRecord", "sessionId" to session, "input" to mapOf("content" to "上書き"), select = "id"))
    }

    @Test
    fun `UC-027 BR-493 2 分たっても、だれも開いていなければ、本人はそのまま保存できる。保存すると、また 2 分延びる`() {
        val clinic = clinic()
        val (doctor, nurse) = clinic.doctor() to clinic.staff(occupation = "看護師")
        val session = clinic.session(clinic.patient(), doctor)
        at("2026-06-16T10:00")
        doctor.open(session)
        at("2026-06-16T10:30")
        assertTrue(nurse.query("outpatientRecord", "sessionId" to session, select = view)["editorName"].isNull, "見るだけの人には、もう編集中と示さない")
        doctor.write(session, "架空の続き")
        at("2026-06-16T10:31")
        assertEquals(false, nurse.open(session)["isEditable"].asBoolean())
    }

    @Test
    fun `UC-027 BR-493 画面が知らせている間は、ロックが続く。ロックがなければ、知らせても作らない`() {
        val clinic = clinic()
        val (doctor, nurse) = clinic.doctor() to clinic.staff(occupation = "看護師")
        val session = clinic.session(clinic.patient(), doctor)
        assertEquals(false, doctor.keep(session))
        at("2026-06-16T10:00")
        doctor.open(session)
        for (minute in 1..5) {
            at("2026-06-16T10:0$minute")
            assertEquals(true, doctor.keep(session))
        }
        at("2026-06-16T10:06")
        assertEquals(false, nurse.open(session)["isEditable"].asBoolean())
        doctor.mutate("closeOutpatientRecord", "sessionId" to session)
        assertEquals(false, doctor.keep(session))
        assertEquals(true, nurse.open(session)["isEditable"].asBoolean())
    }

    @Test
    fun `UC-027 A2 過去の診療録を左に示し、今日の分に複製できる`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        val before = clinic.session(patient, doctor, "2026-06-15T09:30:00+09:00", "前の目的")
        doctor.open(before)
        val past = doctor.write(before, "前回の記録").recordId
        val today = clinic.session(patient, doctor)
        assertEquals(listOf<String?>("前回の記録"), doctor.open(today)["pastRecords"].texts("content"))
        doctor.write(today, "今日の記録")
        val quoted = doctor.mutate("quoteRecord", "sessionId" to today, "clinicalDocumentId" to past, select = "content")
        assertEquals("今日の記録\n前回の記録", quoted.text("content"))
        val stranger = clinic.session(clinic.patient(), doctor)
        doctor.open(stranger)
        doctor.refused("quoteRecord", "sessionId" to stranger, "clinicalDocumentId" to past, select = "id")
    }

    @Test
    fun `UC-027 A3 テンプレートから書き始められる`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val session = clinic.session(clinic.patient(), doctor)
        val type = doctor.query("clinicalDocumentTypes", select = "id")[0].recordId
        val template = doctor.mutate(
            "registerRecordTemplate", "input" to mapOf("clinicalDocumentTypeId" to type, "name" to "架空の初診", "content" to "S:\nO:"), select = "id",
        ).recordId
        doctor.open(session)
        assertEquals("S:\nO:", doctor.mutate("insertRecordTemplate", "sessionId" to session, "recordTemplateId" to template, select = "content").text("content"))
    }

    @Test
    fun `UC-027 A4 BR-059 職員が代行入力した内容は未承認になり、担当医が承認するまで診察を終えられない`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val clerk = clinic.staff()
        val session = clinic.session(clinic.patient(), doctor)
        clerk.open(session)
        assertEquals("未承認", clerk.write(session, "代行入力").text("status"))
        clerk.mutate("closeOutpatientRecord", "sessionId" to session)
        doctor.open(session)
        assertRule("BR-059", doctor.refused("finishConsultation", "sessionId" to session, select = view))
        val request = doctor.query("confirmationRequests", "doctorId" to doctor.staffId, select = "id requestedBy")[0]
        assertEquals(clerk.staffId, request["requestedBy"].asLong())
        clerk.refused("decideConfirmation", "id" to request.recordId, "isApproved" to true, select = "status")
        doctor.mutate("decideConfirmation", "id" to request.recordId, "isApproved" to true, select = "status")
        assertEquals("承認済", doctor.finish(session)["record"].text("status"))
    }

    @Test
    fun `UC-027 A4 職員の変更を破棄すると、変更前の内容に戻る`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val clerk = clinic.staff()
        val session = clinic.session(clinic.patient(), doctor)
        doctor.open(session)
        doctor.write(session, "医師の記録")
        doctor.mutate("closeOutpatientRecord", "sessionId" to session)
        clerk.open(session)
        clerk.write(session, "職員の変更 1")
        clerk.write(session, "職員の変更 2")
        val request = doctor.query("confirmationRequests", select = "id").rows.single().recordId
        doctor.mutate("decideConfirmation", "id" to request, "isApproved" to false, select = "status")
        val record = doctor.query("outpatientRecord", "sessionId" to session, select = view)["record"]
        assertEquals(listOf("医師の記録", "承認済"), listOf(record.text("content"), record.text("status")))
    }

    @Test
    fun `BR-058 誰がいつ何を変えたかを、すべて残す`() {
        val clinic = clinic()
        val first = clinic.doctor(input = mapOf("name" to "架空 一人目"))
        val second = clinic.doctor(input = mapOf("name" to "架空 二人目"))
        val session = clinic.session(clinic.patient(), first)
        first.open(session)
        val id = first.write(session, "1 回目").recordId
        first.mutate("closeOutpatientRecord", "sessionId" to session)
        at("2026-06-15T09:20")
        second.open(session)
        second.write(session, "2 回目")
        val history = first.query("documentRevisions", "clinicalDocumentId" to id, select = "editedBy { name } revision { editedAt content }").rows
        assertEquals(
            listOf(listOf("架空 一人目", "2026-06-15T09:00+09:00", "1 回目"), listOf("架空 二人目", "2026-06-15T09:20+09:00", "2 回目")),
            history.map { listOf(it["editedBy"].text("name"), it["revision"].text("editedAt"), it["revision"].text("content")) },
        )
    }

    @Test
    fun `UC-027 本文には、この患者の図と写真だけを入れられる`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        val key = doctor.upload("架空の写真".toByteArray(), "image/png").second.text("key")
        val photo = doctor.mutate("savePatientFile", "patientId" to patient, "storageKey" to key, "input" to mapOf("title" to "皮膚"), select = "id").recordId
        val session = clinic.session(patient, doctor)
        doctor.open(session)
        doctor.write(session, "所見 ![皮膚](patient-file:$photo)")
        val other = clinic.session(clinic.patient(), doctor)
        doctor.open(other)
        doctor.refused("saveOutpatientRecord", "sessionId" to other, "input" to mapOf("content" to "patient-file:$photo"), select = "id")
    }

    @Test
    fun `UC-027 ほかの医療機関の診療録は見えず、開けない`() {
        val clinic = clinic()
        val other = clinic("架空の別の病院")
        val doctor = clinic.doctor()
        val session = clinic.session(clinic.patient(), doctor)
        doctor.open(session)
        val record = doctor.write(session, "記録").recordId
        assertEquals("NOT_FOUND", other.admin.refusedQuery("outpatientRecord", "sessionId" to session, select = view).code)
        assertEquals("NOT_FOUND", other.admin.refused("openOutpatientRecord", "sessionId" to session, select = view).code)
        assertEquals("NOT_FOUND", other.admin.refusedQuery("documentRevisions", "clinicalDocumentId" to record, select = "editedBy { id }").code)
    }

    @Test
    fun `UC-027 A2 過去の診療録は新しい順に 20 件ずつ示し、もっと前のものは続きを読む`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        for (day in 1..22) {
            val date = java.time.LocalDate.parse("2026-05-01").plusDays(day.toLong())
            at("${date}T10:00")
            val session = clinic.session(patient, doctor, "${date}T10:00:00+09:00")
            doctor.open(session)
            doctor.write(session, "記録$day")
        }
        at("2026-06-15T10:00")
        val today = clinic.session(patient, doctor)
        val shown = doctor.query("outpatientRecord", "sessionId" to today, select = "pastRecords { content performedAt }")["pastRecords"]
        assertEquals((22 downTo 3).map<Int, String?> { "記録$it" }, shown.texts("content"))
        val earlier = doctor.query("pastOutpatientRecords", "sessionId" to today, "before" to shown[19].text("performedAt"), select = "content")
        assertEquals(listOf<String?>("記録2", "記録1"), earlier.texts("content"))
    }
}
