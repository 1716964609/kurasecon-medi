package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import tools.jackson.databind.JsonNode

/** 入院の手がかりを出せる場面（UC-091）。6 は看護記録、16 はリハビリ記録の要る項目、7 は傷病名の要る項目。条件も根拠も架空 */
class InpatientHintScene(private val test: KuraseconTest, startedOn: String? = "2026-06-01") {
    val base = InpatientScene(test) { clerk, revision ->
        fun add(code: String, type: String, vararg more: Pair<String, Any?>) = clerk.mutate("registerCalculationRule", "input" to OutpatientScene.rule(revision, code, type, *more), select = "id").recordId
        fun require(rule: Long, name: String, kind: String, role: String) = clerk.mutate(
            "saveRecordRequirement",
            "input" to mapOf("calculationRuleId" to rule, "role" to "必要な記載", "name" to name, "keywords" to name, "recordKind" to kind, "responsibleRole" to role, "source" to "架空の通知 第5"), select = "id",
        )
        val counted = arrayOf<Pair<String, Any?>>("unit" to "日", "maxCount" to 9, "needsRecord" to true)
        require(add("6", "算定回数", *counted), "処置の結果", "看護記録", "看護師")
        require(add("16", "算定回数", *counted), "訓練の内容", "リハビリ記録", "療法士")
        add("7", "病名", "requirement" to "病名=架空の骨折")
    }
    val clinic = base.clinic
    val clerk = base.clerk
    val doctor = base.doctor
    val nurse = base.nurse
    val therapist: User by lazy { clinic.staff(occupation = "理学療法士") }

    init {
        start(startedOn)
    }

    fun start(on: String?) = clerk.mutate("updateMedicalInstitution", "input" to test.institutionInput("991", "架空病院") + ("hintStartedOn" to on), select = "id")

    /** 2026-06-15 に入院し、[codes] を行って、翌日の 3 時に費用を取り込んだ */
    fun imported(vararg codes: String, patient: Long = clinic.patient(), ward: Long = base.ward): Long = base.admit(patient, ward = ward).also {
        base.treat(it, *codes, on = "2026-06-15")
        base.night("2026-06-16")
        test.at("2026-06-16T09:00")
    }

    fun write(stay: Long, type: String, content: String, on: String = "2026-06-15", user: User = nurse): Long =
        user.mutate("addInpatientRecord", "hospitalizationId" to stay, "input" to record(type, content, on), select = "record { id }")["record"].recordId.also { test.drainQueue() }

    fun record(type: String, content: String, on: String) = mapOf(
        "clinicalDocumentTypeId" to clerk.query("clinicalDocumentTypes", select = "id name").rows.first { it.text("name") == type }.recordId, "content" to content, "performedAt" to "${on}T08:00:00+09:00",
    )

    fun disease(patient: Long) = doctor.mutate(
        "registerPatientDisease", "patientId" to patient, "input" to mapOf("diseaseCode" to "1", "scope" to "入院", "startDate" to "2026-06-01"), select = "disease { id }",
    )["disease"].recordId.also { test.drainQueue() }

    fun open(user: User, vararg args: Pair<String, Any?>) = user.query("openCalculationHints", *args, select = HINT).rows.toList()
    fun all(stay: Long) = clerk.query("calculationHints", "hospitalizationId" to stay, select = HINT).rows.toList()
    fun hint(stay: Long): JsonNode = all(stay).single()["hint"]
    fun answer(hint: Long, answer: String, user: User = nurse) = user.mutate("answerCalculationHint", "id" to hint, "answer" to answer, select = HINT).also { test.drainQueue() }
    fun reports(stay: Long) = clerk.query("costCalendar", "id" to base.calendarId(stay), select = "problems { message severity serviceDate hintKey }")["problems"].rows.toList()
}
