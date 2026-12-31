package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.TestApp
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

/** 話した内容は、すべて架空のもの */
class Uc032AiDraftsTest : KuraseconTest() {
    private val select = "draft { id kind transcript draft status clinicalDocumentId } vitals { name value measurementItemId } confirmedBy notice"
    private val conversation = "のどが痛いです。体温は38.2、血圧は120の80です。架空のかぜと考えます。薬を処方します。"

    private fun User.draft(patient: Long, vararg spoken: String, kind: String = "診察SOAP") =
        mutate("draftFromRecording", "patientId" to patient, "kind" to kind, "recordingKeys" to spoken.map { record(it) }, select = select)
    private fun User.confirm(id: Long, vararg to: Pair<String, Any?>) = mutate("confirmAiDraft", "id" to id, "input" to to.toMap(), select = select)
    private fun JsonNode.id() = this["draft"].recordId
    private fun Clinic.inpatient(patient: Long) = admit(patient, doctor(), "2026-06-10")
    private fun Clinic.records(id: Long) = admin.query("inpatientRecords", "hospitalizationId" to id, select = "record { content status } type { name } aiConfirmedBy").rows
    private fun Clinic.vitals(patient: Long) =
        admin.query("measurements", "patientId" to patient, "from" to "2026-06-01", "to" to "2026-06-30", select = "values { value }").rows.flatMap { it["values"].texts("value") }

    @Test
    fun `UC-032 診察の録音から SOAP の下書きとバイタルを作り、直して保存すると外来診療録になる`() {
        val clinic = clinic()
        val doctor = clinic.doctor(input = mapOf("name" to "架空 確認医師"))
        val patient = clinic.patient()
        val session = clinic.session(patient, doctor)
        doctor.mutate("openOutpatientRecord", "sessionId" to session, select = "isEditable")
        doctor.mutate("saveOutpatientRecord", "sessionId" to session, "input" to mapOf("content" to "先に書いた記録"), select = "id")
        val draft = doctor.draft(patient, conversation)
        assertEquals("S: のどが痛いです。\nO: 体温は38.2、血圧は120の80です。\nA: 架空のかぜと考えます。\nP: 薬を処方します。", draft["draft"].text("draft"))
        assertEquals(listOf("体温" to "38.2", "収縮期血圧" to "120", "拡張期血圧" to "80"), draft["vitals"].rows.map { it.text("name") to it.text("value") })

        val corrected = listOf(mapOf("name" to "体温", "value" to "37.2"))
        val shown = doctor.mutate("updateAiDraft", "id" to draft.id(), "draft" to "S: 直した内容", "vitals" to corrected, select = select)
        assertEquals("S: 直した内容", shown["draft"].text("draft"))
        doctor.confirm(draft.id(), "sessionId" to session)
        val record = doctor.query("outpatientRecord", "sessionId" to session, select = "record { content status } aiConfirmedBy")
        assertEquals("先に書いた記録\nS: 直した内容", record["record"].text("content"))
        assertEquals("架空 確認医師", record.text("aiConfirmedBy"))
        assertEquals(listOf<String?>("37.2"), clinic.vitals(patient))
    }

    @Test
    fun `UC-032 看護、リハビリ、病状説明の口述は、それぞれの分類の入院記録になる`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val id = clinic.inpatient(patient)
        for (kind in listOf("看護記録", "リハビリ記録", "IC")) clinic.admin.confirm(clinic.admin.draft(patient, "架空の内容を話しました。", kind = kind).id(), "hospitalizationId" to id)
        assertEquals(listOf("看護", "リハビリ", "入院"), clinic.records(id).map { it["type"].text("name") })
    }

    @Test
    fun `UC-032 A1 録音が途切れても、届いた部分から下書きを作れる`() {
        val clinic = clinic()
        val draft = clinic.admin.draft(clinic.patient(), "のどが痛いです。", "昨日からです。")
        assertEquals("のどが痛いです。\n昨日からです。", draft["draft"].text("transcript"))
    }

    @Test
    fun `UC-032 A2 下書きを破棄すると、診療録に入らず、後から保存もできない`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val id = clinic.inpatient(patient)
        val draft = clinic.admin.draft(patient, conversation).id()
        clinic.admin.mutate("discardAiDraft", "id" to draft, select = select)
        clinic.admin.refused("confirmAiDraft", "id" to draft, "input" to mapOf("hospitalizationId" to id), select = select)
        assertEquals(emptyList(), clinic.records(id))
        assertEquals(emptyList(), clinic.vitals(patient))
    }

    @Test
    fun `BR-073 確認するまで正式な記録にならず、確認すると確認者が明記される`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val id = clinic.inpatient(patient)
        val nurse = clinic.staff(occupation = "看護師", input = mapOf("name" to "架空 看護師"))
        val draft = nurse.draft(patient, conversation, kind = "看護記録")
        assertEquals(emptyList(), clinic.records(id))
        assertEquals(emptyList(), clinic.vitals(patient))
        assertEquals("架空 看護師", nurse.confirm(draft.id(), "hospitalizationId" to id).text("confirmedBy"))
        assertEquals(listOf<String?>("架空 看護師"), clinic.records(id).map { it.text("aiConfirmedBy") })
        nurse.refused("confirmAiDraft", "id" to draft.id(), "input" to mapOf("hospitalizationId" to id), select = select)
        nurse.refused("updateAiDraft", "id" to draft.id(), "draft" to "後から変更", select = select)
    }

    @Test
    fun `UC-032 バイタルが正しくなければ、記録も数値も登録しない`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val id = clinic.inpatient(patient)
        val draft = clinic.admin.draft(patient, conversation).id()
        clinic.admin.mutate("updateAiDraft", "id" to draft, "draft" to "架空", "vitals" to listOf(mapOf("name" to "体温", "value" to "高い")), select = select)
        clinic.admin.refused("confirmAiDraft", "id" to draft, "input" to mapOf("hospitalizationId" to id), select = select)
        assertEquals(emptyList(), clinic.records(id))
    }

    @Test
    fun `BR-074 データを学習に使う AI では、下書きを作らない`() {
        val clinic = clinic()
        val patient = clinic.patient()
        TestApp.koin.get<SimulatedAiAssistant>().learnsFromInput = true
        val key = clinic.admin.record(conversation)
        assertRule("BR-074", clinic.admin.refused("draftFromRecording", "patientId" to patient, "kind" to "IC", "recordingKeys" to listOf(key), select = select))
        val period = arrayOf("from" to "2026-06-01", "to" to "2026-06-15")
        assertRule("BR-074", clinic.admin.refused("draftSummary", "patientId" to patient, "kind" to "退院サマリー", *period, select = select))
    }

    @Test
    fun `BR-075 話していない評価と計画を書き足さず、AI の下書きであることを知らせる`() {
        val clinic = clinic()
        val draft = clinic.admin.draft(clinic.patient(), "胸が痛いです。")
        assertEquals("S: 胸が痛いです。\nO: （発言なし）\nA: （発言なし）\nP: （発言なし）", draft["draft"].text("draft"))
        assertContains(draft.text("notice")!!, "診断や治療の判断には使えません")
    }

    @Test
    fun `UC-032 録音は、患者のファイルとしては保存できない`() {
        val clinic = clinic()
        val key = clinic.admin.record(conversation)
        assertRule("BR-029", clinic.admin.refused("savePatientFile", "patientId" to clinic.patient(), "storageKey" to key, "input" to mapOf("title" to "録音"), select = "id"))
    }

    @Test
    fun `UC-032 UC-033 ほかの医療機関の録音と下書きは使えない`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val key = clinic.admin.record(conversation)
        val draft = clinic.admin.draft(patient, conversation).id()
        val other = clinic("別の架空病院")
        val own = other.patient()
        assertEquals("NOT_FOUND", other.admin.refused("draftFromRecording", "patientId" to own, "kind" to "IC", "recordingKeys" to listOf(key), select = select).code)
        assertEquals("NOT_FOUND", other.admin.refused("discardAiDraft", "id" to draft, select = select).code)
        assertEquals("NOT_FOUND", other.admin.refusedQuery("aiDrafts", "patientId" to patient, select = select).code)
        val period = arrayOf("from" to "2026-06-01", "to" to "2026-06-15")
        assertEquals("NOT_FOUND", other.admin.refused("draftSummary", "patientId" to patient, "kind" to "退院サマリー", *period, select = select).code)
    }

    private fun Clinic.write(id: Long, type: String, content: String, at: String) {
        val typeId = admin.query("clinicalDocumentTypes", select = "id name").rows.first { it.text("name") == type }.recordId
        admin.mutate("addInpatientRecord", "hospitalizationId" to id, "input" to mapOf("clinicalDocumentTypeId" to typeId, "content" to content, "performedAt" to at), select = "record { id }")
    }

    private fun User.summary(patient: Long, kind: String = "退院サマリー", from: String = "2026-06-12", to: String = "2026-06-14") =
        mutate("draftSummary", "patientId" to patient, "kind" to kind, "from" to from, "to" to to, select = select)

    @Test
    fun `UC-033 期間内の記録から下書きを作り、直して保存すると、サマリーが記録になる`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val id = clinic.inpatient(patient)
        clinic.write(id, "看護", "期間の前の記録", "2026-06-11T10:00:00+09:00")
        clinic.write(id, "看護", "眠れている", "2026-06-13T10:00:00+09:00")
        clinic.write(id, "入院", "経過は良好", "2026-06-12T10:00:00+09:00")
        val draft = clinic.admin.summary(patient)
        val text = draft["draft"].text("draft")!!
        assertTrue(text.indexOf("経過は良好") in 0..<text.indexOf("眠れている"), text)
        assertFalse("期間の前の記録" in text)
        clinic.admin.mutate("updateAiDraft", "id" to draft.id(), "draft" to "架空の退院サマリー", select = select)
        clinic.admin.confirm(draft.id(), "hospitalizationId" to id)
        val saved = clinic.records(id).last()
        assertEquals(listOf("架空の退院サマリー", "承認済"), listOf("content", "status").map(saved["record"]::text))
    }

    @Test
    fun `UC-033 退院した後でも、退院日の記録としてサマリーを保存できる`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val id = clinic.inpatient(patient)
        clinic.write(id, "看護", "架空の経過", "2026-06-13T10:00:00+09:00")
        clinic.admin.mutate("completeDischarge", "hospitalizationId" to id, "dischargeDestination" to "家庭", select = "hospitalization { id }")
        at("2026-06-20T09:00")
        clinic.admin.confirm(clinic.admin.summary(patient, "看護サマリー").id(), "hospitalizationId" to id)
        assertEquals("看護", clinic.records(id).last()["type"].text("name"))
    }

    @Test
    fun `UC-033 A1 期間内に記録がなければ作成できないことを説明し、自分で書ける`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val id = clinic.inpatient(patient)
        val refusal = clinic.admin.refused(
            "draftSummary", "patientId" to patient, "kind" to "リハビリサマリー", "from" to "2026-06-12", "to" to "2026-06-14", select = select,
        )
        assertContains(refusal.reasons.single(), "サマリーを作成できません")
        clinic.write(id, "リハビリ", "自分で書いたサマリー", "2026-06-15T08:00:00+09:00")
        assertEquals(1, clinic.records(id).size)
    }

    @Test
    fun `BR-076 サマリーも、確認するまで正式な記録にならず、確認者が明記される`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val id = clinic.inpatient(patient)
        clinic.write(id, "看護", "架空の経過", "2026-06-13T10:00:00+09:00")
        val therapist = clinic.staff(occupation = "理学療法士", input = mapOf("name" to "架空 療法士"))
        val draft = therapist.summary(patient, "リハビリサマリー")
        assertEquals(1, clinic.records(id).size)
        therapist.confirm(draft.id(), "hospitalizationId" to id)
        assertEquals("架空 療法士", clinic.records(id).last().text("aiConfirmedBy"))
    }
}
