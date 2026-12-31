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
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

/** 物質名と感染症名は、すべて架空のもの */
class Uc074PrecautionsTest : KuraseconTest() {
    private val select = "allergies { id name endedOn } infections { id name isSuspected isDisclosed } " +
        "statuses { category active { name } isNone isUnconfirmed lastRecord { id kind recordedAt } lastRecordedBy }"
    private val alerts = "alerts { allergyNames hasInfection }"

    private fun allergy(name: String, category: String = "薬剤", vararg more: Pair<String, Any?>) =
        mapOf<String, Any?>("category" to category, "name" to name, "startedOn" to "2026-06-01") + more
    private fun infection(name: String, vararg more: Pair<String, Any?>) = mapOf<String, Any?>("name" to name, "startedOn" to "2026-06-01") + more

    private fun User.addAllergy(patient: Long, input: Map<String, Any?>) = mutate("registerPatientAllergy", "patientId" to patient, "input" to input, select = select)
    private fun User.addInfection(patient: Long, input: Map<String, Any?>) = mutate("registerPatientInfection", "patientId" to patient, "input" to input, select = select)
    private fun User.confirm(patient: Long, category: String = "薬剤") = mutate("confirmAllergies", "patientId" to patient, "category" to category, select = select)
    private fun User.precautions(patient: Long) = query("patientPrecautions", "patientId" to patient, select = select)
    private fun JsonNode.status(category: String = "薬剤") = this["statuses"].rows.first { it.text("category") == category }

    /** 画面に出す表示 */
    private fun JsonNode.label(category: String = "薬剤"): String = status(category).let {
        when {
            it["isNone"].asBoolean() -> "なし"
            it["active"].size() > 0 -> it["active"].texts("name").joinToString()
            else -> "未確認"
        }
    }

    private fun Clinic.alerts(patient: Long) = admin.query("patient", "id" to patient, select = alerts)["alerts"]

    @Test
    fun `UC-074 アレルギーを登録すると変更を記録し、確認日時を記録すると職員と日付を表示する`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val nurse = clinic.staff(occupation = "看護師", input = mapOf("name" to "架空 看護師"))
        assertEquals(listOf("未確認", "未確認", "未確認"), listOf("薬剤", "食品", "その他").map { nurse.precautions(patient).label(it) })

        val saved = nurse.addAllergy(patient, allergy("架空の抗菌薬", more = arrayOf("medicineCode" to "999999901")))
        assertEquals(listOf("変更", "架空 看護師"), saved.status().let { listOf(it["lastRecord"].text("kind"), it.text("lastRecordedBy")) })
        assertTrue(saved.status()["isUnconfirmed"].asBoolean())
        val confirmed = nurse.confirm(patient).status()
        assertEquals("2026-06-15T09:00+09:00", confirmed["lastRecord"].text("recordedAt"))
        assertFalse(confirmed["isUnconfirmed"].asBoolean())
        assertEquals("架空の抗菌薬", clinic.doctor().precautions(patient).label())
        assertEquals("なし", nurse.confirm(patient, "食品").label("食品"))
    }

    @Test
    fun `BR-220 登録が 0 件でも、最後の記録が「確認」でなければ「なし」と表示しない`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val nurse = clinic.staff()
        val id = nurse.addAllergy(patient, allergy("架空の抗菌薬"))["allergies"][0].recordId
        nurse.confirm(patient)
        val deleted = nurse.mutate("deletePatientAllergy", "id" to id, select = select)
        assertEquals("未確認", deleted.label())
        assertEquals("なし", nurse.confirm(patient).label())
        assertEquals("未確認", nurse.precautions(patient).label("食品"), "ほかの種類は、確認したことにならない")
    }

    @Test
    fun `UC-074 A3 確認を取り消すと、一つ前の記録に合わせた表示に戻る`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val nurse = clinic.staff()
        fun confirmAndGetId() = nurse.confirm(patient).status()["lastRecord"].recordId
        val first = confirmAndGetId()
        val second = confirmAndGetId()
        fun cancel(id: Long) = nurse.mutate("cancelAllergyConfirmation", "id" to id, select = select)
        assertEquals("なし", cancel(second).label())
        assertEquals("未確認", cancel(first).label())
    }

    @Test
    fun `BR-221 確認は本人だけが取り消せ、取り消した記録も残る`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val nurse = clinic.staff()
        val id = nurse.confirm(patient).status()["lastRecord"].recordId
        assertRule("BR-221", clinic.staff().refused("cancelAllergyConfirmation", "id" to id, select = select))
        assertEquals("なし", nurse.precautions(patient).label())
        nurse.mutate("cancelAllergyConfirmation", "id" to id, select = select)
        assertRule("BR-221", nurse.refused("cancelAllergyConfirmation", "id" to id, select = select))
        val history = nurse.query("allergyConfirmations", "patientId" to patient, select = "id cancelledAt")
        assertEquals(listOf<String?>("2026-06-15T09:00+09:00"), history.texts("cancelledAt"))
    }

    @Test
    fun `UC-074 A1 感染症を「疑い」「告知済み」とともに登録する`() {
        val clinic = clinic()
        val saved = clinic.doctor().addInfection(clinic.patient(), infection("架空の感染症", "isSuspected" to true, "isDisclosed" to true))["infections"][0]
        assertEquals("架空の感染症", saved.text("name"))
        assertTrue(saved["isSuspected"].asBoolean() && saved["isDisclosed"].asBoolean())
    }

    @Test
    fun `BR-222 UC-074 A2 同じ物質と感染症は、期間が重なると登録できず、重ならなければ登録できる`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val nurse = clinic.staff()
        fun refuseAllergy(input: Map<String, Any?>) =
            assertRule("BR-222", nurse.refused("registerPatientAllergy", "patientId" to patient, "input" to input, select = select))
        nurse.addAllergy(patient, allergy("架空の抗菌薬A", more = arrayOf("medicineCode" to "999999901", "endedOn" to "2026-06-10")))
        refuseAllergy(allergy("架空の抗菌薬 Ａ", more = arrayOf("startedOn" to "2026-06-10")))
        refuseAllergy(allergy("別の呼び名", more = arrayOf("medicineCode" to "999999901", "startedOn" to "2026-05-01")))
        assertEquals(1, nurse.precautions(patient)["allergies"].size(), "登録内容は変わらない")
        nurse.addAllergy(patient, allergy("架空の抗菌薬A", more = arrayOf("startedOn" to "2026-06-11")))

        nurse.addInfection(patient, infection("架空の感染症"))
        assertRule("BR-222", nurse.refused("registerPatientInfection", "patientId" to patient, "input" to infection("架空の感染症", "startedOn" to "2026-07-01"), select = select))
        nurse.addAllergy(clinic.patient(), allergy("架空の抗菌薬A"))
    }

    @Test
    fun `UC-074 A4 内容の修正、終了、削除のたびに、種類の変更を記録する`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val nurse = clinic.staff()
        val id = nurse.addAllergy(patient, allergy("架空の卵", "食品"))["allergies"][0].recordId
        fun update(input: Map<String, Any?>): JsonNode {
            nurse.confirm(patient, "食品")
            return nurse.mutate("updatePatientAllergy", "id" to id, "input" to input, select = select)
        }
        assertEquals("架空の卵白", update(allergy("架空の卵白", "食品")).label("食品"))
        val ended = update(allergy("架空の卵白", "食品", "endedOn" to "2026-06-14"))
        assertEquals("変更", ended.status("食品")["lastRecord"].text("kind"))
        assertEquals("未確認", ended.label("食品"))
        nurse.refused("updatePatientAllergy", "id" to id, "input" to allergy("架空の卵白", "食品", "endedOn" to "2026-05-31"), select = select)

        val moved = update(allergy("架空の卵白", "その他"))
        assertEquals(listOf("変更", "変更"), listOf("食品", "その他").map { moved.status(it)["lastRecord"].text("kind") }, "元の種類にも記録する")

        val infection = nurse.addInfection(patient, infection("架空の感染症"))["infections"][0].recordId
        nurse.mutate("updatePatientInfection", "id" to infection, "input" to infection("架空の感染症", "endedOn" to "2026-06-14"), select = select)
        assertFalse(clinic.alerts(patient)["hasInfection"].asBoolean())
        assertEquals(0, nurse.mutate("deletePatientInfection", "id" to infection, select = select)["infections"].size())
    }

    @Test
    fun `BR-223 氏名の横には、今日が期間の中にあるアレルギーの物質名と、感染症の印だけを出す`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val nurse = clinic.staff()
        nurse.addAllergy(patient, allergy("架空の抗菌薬"))
        nurse.addAllergy(patient, allergy("終わった物質", more = arrayOf("endedOn" to "2026-06-14")))
        nurse.addAllergy(patient, allergy("これからの物質", "食品", "startedOn" to "2026-06-16"))
        nurse.addInfection(patient, infection("架空の感染症"))
        val doctor = clinic.doctor()
        val session = clinic.session(patient, doctor)
        clinic.admit(patient, doctor)
        val shown = listOf(
            nurse.query("sessions", select = alerts)[0], nurse.query("patients", select = alerts)[0], nurse.query("inpatients", select = alerts)[0],
            doctor.query("outpatientRecord", "sessionId" to session, select = alerts),
        ).map { it["alerts"] }
        assertEquals(1, shown.toSet().size, "外来受付、患者一覧、病棟、診療録で同じ内容を出す")
        assertEquals(listOf("架空の抗菌薬"), shown[0]["allergyNames"].rows.map { it.asString() })
        assertTrue(shown[0]["hasInfection"].asBoolean())
        assertEquals(listOf<String?>("架空の感染症"), nurse.precautions(patient)["infections"].texts("name"), "印を押すと病名が分かる")
    }

    @Test
    fun `UC-074 医薬品コードは、薬剤のアレルギーにだけ付けられる`() {
        val clinic = clinic()
        val input = allergy("架空の卵", "食品", "medicineCode" to "999999901")
        clinic.admin.refused("registerPatientAllergy", "patientId" to clinic.patient(), "input" to input, select = select)
    }

    @Test
    fun `UC-074 ほかの医療機関のアレルギーと感染症は見えず、変えられない`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val allergy = clinic.admin.addAllergy(patient, allergy("架空の抗菌薬"))["allergies"][0].recordId
        val infection = clinic.admin.addInfection(patient, infection("架空の感染症"))["infections"][0].recordId
        val confirmation = clinic.admin.confirm(patient).status()["lastRecord"].recordId
        val other = clinic("別の架空病院").admin
        assertEquals("NOT_FOUND", other.refusedQuery("patientPrecautions", "patientId" to patient, select = select).code)
        assertEquals("NOT_FOUND", other.refused("deletePatientAllergy", "id" to allergy, select = select).code)
        assertEquals("NOT_FOUND", other.refused("deletePatientInfection", "id" to infection, select = select).code)
        assertEquals("NOT_FOUND", other.refused("cancelAllergyConfirmation", "id" to confirmation, select = select).code)
        assertEquals("架空の抗菌薬", clinic.admin.precautions(patient).label())
    }
}
