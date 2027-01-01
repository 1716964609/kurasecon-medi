package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull
import tools.jackson.databind.JsonNode

const val PATIENT_LANGUAGE = "patientId spokenLanguage needsInterpreter careRequest suggestedName unagreedExplanations names { id patientId kind name source confirmedBy confirmedAt }"

fun User.addName(patient: Long, name: String, kind: String = "ローマ字", source: String = "旅券", id: Long? = null): JsonNode =
    mutate("savePatientName", "id" to id, "patientId" to patient, "input" to mapOf("kind" to kind, "name" to name, "source" to source), select = PATIENT_LANGUAGE)

fun User.speak(patient: Long, language: String?, needsInterpreter: Boolean = true, careRequest: String? = null): JsonNode = mutate(
    "savePatientLanguage", "patientId" to patient, "input" to mapOf("spokenLanguage" to language, "needsInterpreter" to needsInterpreter, "careRequest" to careRequest), select = PATIENT_LANGUAGE,
)

class Uc099PatientNamesTest : KuraseconTest() {
    private fun User.similar(name: String, birthDate: String? = null): List<JsonNode> =
        query("similarPatients", "name" to name, "birthDate" to birthDate, select = "patient { patient { id } } matchedKind matchedName isSameBirthDate").rows

    private fun List<JsonNode>.ids() = map { it["patient"]["patient"].recordId }
    private fun User.found(word: String) = query("patients", "search" to word, select = "patient { id }").rows.map { it["patient"].recordId }

    private fun Clinic.checkedAs(clerk: User, name: String, patientNumber: String) {
        val card = mapOf(
            "patientNumber" to patientNumber, "name" to name, "birthDate" to "1980-04-01", "sex" to "女", "insuranceSystem" to "協会", "insurerNumber" to "99999997", "symbol" to "架空",
            "number" to "1", "relationship" to "本人", "burdenRate" to 3, "validFrom" to "2026-04-01",
        )
        clerk.mutate("placeSimulatedCard", "qualification" to card)
        clerk.mutate("checkQualificationByCard", select = "message")
    }

    @Test
    fun `UC-099 ほかの表記を足すと、どの表記でも同じ患者が見つかり、確かめたものと職員と日時が残る`() {
        val clinic = clinic()
        val clerk = clinic.staff()
        val patient = clinic.patient("架空 暁明")
        clinic.patient("架空 花子")
        clerk.addName(patient, "KAKUU Xiaoming")
        val saved = clerk.addName(patient, "架空 晓明", "漢字", "在留カード")

        assertEquals(listOf<String?>("ローマ字", "漢字"), saved["names"].texts("kind"))
        val name = saved["names"][0]
        assertEquals(listOf("旅券", clerk.staffId.toString(), "2026-06-15T09:00+09:00"), listOf("source", "confirmedBy", "confirmedAt").map(name::text))
        for (word in listOf("暁明", "晓明", "xiaoming", "XIAOMING kakuu", "Ｘｉａｏ")) assertEquals(listOf(patient), clerk.found(word), word)
        fun listed(word: String) = clerk.query("patientList", "search" to word, select = "patient { patient { id } }").rows.ids()
        assertEquals(listOf(patient), listed("xiaoming"))
        assertEquals(1, clerk.query("patientListCounts", "search" to "xiaoming", select = "category count").rows.first { it.text("category") == "すべて" }["count"].asInt())
        assertEquals(emptyList(), clerk.found("-"))
    }

    @Test
    fun `BR-456 大文字と小文字、空白、記号、姓と名の順が違っても、同じ氏名とみなす`() {
        val clinic = clinic()
        val clerk = clinic.staff()
        val patient = clinic.patient("架空 暁明")
        clinic.patient("架空 花子")
        clerk.addName(patient, "KAKUU Xiaoming")
        for (name in listOf("kakuu xiaoming", "Xiaoming Kakuu", "KAKUU, Xiaoming", "KakuuXiaoming", "XIAOMING-KAKUU", "Ｋａｋｕｕ　Ｘｉａｏｍｉｎｇ")) {
            val found = clerk.similar(name).single()
            assertEquals(listOf("ローマ字", "KAKUU Xiaoming"), listOf("matchedKind", "matchedName").map(found::text), name)
        }
        assertNull(clerk.similar("暁明 架空").single().text("matchedKind"), "公式の氏名のときは、種類は空")
        assertEquals("読み", clerk.similar("カンジャ1 カクウ").single().text("matchedKind"))
        clerk.refusedQuery("similarPatients", "name" to " ・", select = "matchedName")
    }

    @Test
    fun `BR-457 漢字の字体が違っても、生年月日と、ほかの言葉が同じ患者を示す`() {
        val clinic = clinic()
        val clerk = clinic.staff()
        val other = clinic.patient("架空 曉明", "1975-01-01")
        val same = clinic.patient("架空 暁明", "1990-05-05")
        assertEquals(emptyList(), clerk.similar("架空 晓明").ids(), "生年月日がなければ、言葉のすべてが合う患者だけ")
        val found = clerk.similar("架空 晓明", "1990-05-05")
        assertEquals(listOf(same), found.ids())
        assertEquals(true, found.single()["isSameBirthDate"].asBoolean())
        assertEquals(listOf(same, other), clerk.similar("架空", "1990-05-05").ids(), "生年月日が同じ患者を先に示す")
    }

    @Test
    fun `UC-014 UC-099 ほかの患者と表記が同じなら、両方に同姓同名の印が付く`() {
        val clinic = clinic()
        val clerk = clinic.staff()
        val patients = listOf(clinic.patient("架空 一郎"), clinic.patient("架空 二郎"), clinic.patient("KAKUU Taro"))
        fun marks() = patients.map { clerk.query("patient", "id" to it, select = "hasSameName")["hasSameName"].asBoolean() }
        assertEquals(listOf(false, false, false), marks())
        clerk.addName(patients[0], "Taro Kakuu")
        assertEquals(listOf(true, false, true), marks())
        clerk.addName(patients[1], "TARO KAKUU", "通称", "本人の申し出")
        assertEquals(listOf(true, true, true), marks())
    }

    @Test
    fun `UC-099 手順 5～7 話せる言語、通訳の要否、配慮してほしいことを登録し、患者の情報を直しても消えない`() {
        val clinic = clinic()
        val clerk = clinic.staff()
        val patient = clinic.patient()
        val before = clerk.query("patientLanguage", "patientId" to patient, select = PATIENT_LANGUAGE)
        assertNull(before.text("spokenLanguage"))
        assertEquals(false, before["needsInterpreter"].asBoolean())

        val saved = clerk.speak(patient, " 中国語（簡体） ", careRequest = "豚肉を食べない")
        assertEquals(listOf("中国語（簡体）", "true", "豚肉を食べない"), listOf("spokenLanguage", "needsInterpreter", "careRequest").map(saved::text))
        clerk.mutate("updatePatient", "id" to patient, "input" to mapOf("patientNumber" to "P1", "name" to "架空 改", "kana" to "カクウ カイ", "sex" to "女"), select = "patient { id }")
        assertEquals("中国語（簡体）", clerk.query("patientLanguage", "patientId" to patient, select = PATIENT_LANGUAGE).text("spokenLanguage"))
        assertNull(clerk.speak(patient, " ", needsInterpreter = false).text("spokenLanguage"))
    }

    @Test
    fun `UC-099 手順 7 受付の一覧には、言語か通訳の要否を登録した患者だけを返す`() {
        val clinic = clinic()
        val clerk = clinic.staff()
        val (none, speaking, interpreted) = List(3) { clinic.patient() }
        clerk.speak(speaking, "英語", needsInterpreter = false)
        clerk.speak(interpreted, null)
        val ids = listOf(none, interpreted, speaking, speaking)
        assertEquals(listOf<String?>("$interpreted", "$speaking"), clerk.query("patientLanguages", "patientIds" to ids, select = PATIENT_LANGUAGE).texts("patientId"))
        assertEquals(0, clerk.query("patientLanguages", "patientIds" to emptyList<Long>(), select = "patientId").size())
    }

    @Test
    fun `UC-099 A1 間違えて足した表記は、直すことも消すこともできる`() {
        val clinic = clinic()
        val clerk = clinic.staff()
        val patient = clinic.patient()
        val id = clerk.addName(patient, "KAKUU Tarro")["names"][0].recordId
        assertEquals(listOf<String?>("KAKUU Taro"), clerk.addName(patient, "KAKUU Taro", id = id)["names"].texts("name"))
        assertEquals("CONFLICT", clerk.refused("savePatientName", "patientId" to patient, "input" to mapOf("kind" to "ローマ字", "name" to "KAKUU Taro", "source" to "旅券"), select = "patientId").code)
        clerk.refused("savePatientName", "patientId" to clinic.patient(), "id" to id, "input" to mapOf("kind" to "ローマ字", "name" to "KAKUU", "source" to "旅券"), select = "patientId")
        assertEquals(0, clerk.mutate("deletePatientName", "id" to id, select = PATIENT_LANGUAGE)["names"].size())
    }

    @Test
    fun `UC-099 A2 資格確認で最後に返った氏名が、公式の氏名ともどの表記とも違うときだけ、候補として示す`() {
        val clinic = clinic()
        val clerk = clinic.staff()
        val patient = clinic.patient("架空 暁明")
        fun suggested() = clerk.query("patientLanguage", "patientId" to patient, select = PATIENT_LANGUAGE).text("suggestedName")
        assertNull(suggested())
        clinic.checkedAs(clerk, "暁明　架空", "P1")
        assertNull(suggested(), "姓と名の順と空白だけの違いは、同じ氏名とみなす")
        at("2026-06-15T09:10")
        clinic.checkedAs(clerk, "KAKUU XIAOMING", "P1")
        assertEquals("KAKUU XIAOMING", suggested())
        clerk.addName(patient, "Kakuu Xiaoming", source = "保険の資格確認")
        assertNull(suggested())
    }

    @Test
    fun `UC-099 A3 表示できない文字を含む氏名は、正しい字を入れるまで登録できない`() {
        val clinic = clinic()
        val clerk = clinic.staff()
        val patient = clinic.patient()
        fun refusal(name: String) = clerk.refused("savePatientName", "patientId" to patient, "input" to mapOf("kind" to "漢字", "name" to name, "source" to "保険の資格確認"), select = "patientId")
        val refusal = refusal("架空 ●明")
        assertContains(refusal.reasons.single(), "身分証を見て")
        assertEquals(false, "架空" in refusal.message, "断る文に氏名を入れない（NFR-022）")
        refusal("　")
    }

    @Test
    fun `UC-099 A4 BR-454 身分証がなければ、本人の申し出として、五つの種類のどれでも登録できる`() {
        val clinic = clinic()
        val clerk = clinic.staff()
        val patient = clinic.patient()
        val kinds = listOf("ローマ字", "漢字", "読み", "通称", "以前の氏名")
        for (kind in kinds) clerk.addName(patient, "架空の表記", kind, "本人の申し出")
        assertEquals(kinds, clerk.query("patientLanguage", "patientId" to patient, select = PATIENT_LANGUAGE)["names"].texts("kind"))
    }

    @Test
    fun `BR-455 表記を足しても、請求に使う氏名は保険の資格にある氏名のまま`() {
        val clinic = clinic()
        val patient = clinic.patient("架空 暁明")
        clinic.staff().addName(patient, "KAKUU Xiaoming")
        assertEquals("架空　暁明", clinic.admin.query("patient", "id" to patient, select = "claimName").text("claimName"))
    }

    @Test
    fun `BR-458 NFR-064 国籍、在留資格、在留カードの番号を登録する欄がない`() {
        val fields = guestSchema()
        assertEquals(emptyList(), fields.filter { name -> listOf("nationality", "residenceStatus", "residenceCard").any { it.equals(name, ignoreCase = true) } })
    }

    private fun guestSchema(): List<String> = java.nio.file.Files.readString(java.nio.file.Path.of("schema.graphql")).lines().mapNotNull { Regex("^  (\\w+)[(:]").find(it)?.groupValues?.get(1) }

    @Test
    fun `UC-099 ほかの医療機関の患者は、表記でも見つからず、登録もできない`() {
        val clinic = clinic()
        val patient = clinic.patient("架空 暁明")
        clinic.staff().addName(patient, "KAKUU Xiaoming")
        clinic.staff().speak(patient, "英語")
        val other = clinic().admin
        assertEquals(emptyList(), other.found("Xiaoming"))
        assertEquals(emptyList(), other.similar("KAKUU Xiaoming", "1980-04-01"))
        assertEquals(0, other.query("patientLanguages", "patientIds" to listOf(patient), select = "patientId").size())
        assertEquals("NOT_FOUND", other.refusedQuery("patientLanguage", "patientId" to patient, select = "patientId").code)
        assertEquals("NOT_FOUND", other.refused("savePatientLanguage", "patientId" to patient, "input" to mapOf("needsInterpreter" to true), select = "patientId").code)
    }
}
