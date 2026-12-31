package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import java.time.OffsetDateTime
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import tools.jackson.databind.JsonNode

class Uc017QualificationTest : KuraseconTest() {
    private val select = "check { id result } patient { id } differences { item registered fetched } message"
    private val insurances = "healthInsurances { insurance { insurerNumber number validFrom validTo } }"

    private fun card(vararg more: Pair<String, Any?>) = mapOf<String, Any?>(
        "name" to "架空 花子", "birthDate" to "1980-04-01", "sex" to "女", "insuranceSystem" to "協会", "insurerNumber" to "99999997", "symbol" to "架空",
        "number" to "1", "relationship" to "本人", "burdenRate" to 3, "validFrom" to "2026-04-01",
    ) + more

    private fun User.place(card: Map<String, Any?>) = mutate("placeSimulatedCard", "qualification" to card)
    private fun User.checkCard(): JsonNode = mutate("checkQualificationByCard", select = select)
    private fun User.insurances(patient: Long) =
        query("patientInsurances", "patientId" to patient, select = insurances)["healthInsurances"].rows.map { it["insurance"] }

    @Test
    fun `UC-017 差異を確認して更新すると、古い保険は新しい保険の開始前日で終わり、確認の記録が残る`() {
        val clinic = clinic()
        val patient = clinic.patient("架空 花子")
        clinic.insurance(patient)
        val clerk = clinic.staff()
        clerk.place(card("insurerNumber" to "12345674", "number" to "55", "validFrom" to "2026-06-01", "validTo" to "2027-05-31"))
        val result = clerk.checkCard()
        assertEquals(patient, result["patient"].recordId)
        assertEquals("変更あり", result["check"].text("result"))
        assertEquals(setOf<String?>("保険者番号", "番号", "開始日", "終了日"), result["differences"].texts("item").toSet())

        clerk.mutate("applyQualification", "checkId" to result["check"].recordId, select = "id")
        assertEquals(
            listOf("1" to "2026-05-31", "55" to "2027-05-31"), clerk.insurances(patient).map { it.text("number") to it.text("validTo") },
        )
        val confirmation = clerk.query("insuranceConfirmations", "patientId" to patient, select = "targetKind method confirmedBy")[0]
        assertEquals(listOf("保険証", "マイナンバーカード", clerk.staffId.toString()), listOf("targetKind", "method", "confirmedBy").map(confirmation::text))
    }

    @Test
    fun `UC-017 A1 マイナンバーカードがなければ、記号と番号で照会する`() {
        val clinic = clinic()
        clinic.patient("架空 花子")
        val clerk = clinic.staff()
        clerk.place(card())
        val inquiry = mapOf("insurerNumber" to "99999997", "symbol" to "架空", "number" to "1")
        assertEquals("変更あり", clerk.mutate("checkQualificationByNumber", "inquiry" to inquiry, select = select)["check"].text("result"))
        clerk.refused("checkQualificationByNumber", "inquiry" to inquiry + ("number" to "2"), select = select)
    }

    @Test
    fun `UC-017 A2 資格を喪失していれば知らせ、保険は変えない`() {
        val clinic = clinic()
        val patient = clinic.patient("架空 花子")
        clinic.insurance(patient)
        val clerk = clinic.staff()
        clerk.place(card("number" to "9", "isValid" to false))
        val result = clerk.checkCard()
        assertEquals("無効", result["check"].text("result"))
        assertContains(result.text("message")!!, "喪失")
        clerk.refused("applyQualification", "checkId" to result["check"].recordId, select = "id")
        assertEquals(listOf<String?>("1"), clerk.insurances(patient).map { it.text("number") })
    }

    private val status = "lastCheck { id checkedAt method result } insuranceConfirmedAt hasOpenDeclaration"
    private fun User.listed(patient: Long) = query("sessions", select = "patient { id } qualification { $status }").rows.single { it["patient"].recordId == patient }["qualification"]

    @Test
    fun `BR-272 UC-016 UC-017 受付一覧と患者の番号から、最後の資格確認、保険証を確認した日時、申立てがあるかを見られる`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val patient = clinic.patient("架空 花子").also { clinic.insurance(it) }
        val untouched = clinic.patient()
        for (id in listOf(patient, untouched)) clinic.session(id, doctor)
        val clerk = clinic.staff()
        fun status() = clerk.query("patientQualificationStatus", "patientId" to patient, select = status).also { assertEquals(it, clerk.listed(patient), "受付一覧でも同じ") }
        fun at(value: JsonNode, field: String) = value.text(field)?.let { OffsetDateTime.parse(it).toInstant() }
        fun time(text: String) = OffsetDateTime.parse(text).toInstant()

        val none = status()
        assertEquals(listOf(null, null, "false"), listOf(none["lastCheck"].takeUnless { it.isNull }?.toString(), none.text("insuranceConfirmedAt"), none.text("hasOpenDeclaration")))

        clerk.mutate("declareQualification", "patientId" to patient, "input" to mapOf("content" to "架空の申立て"), select = "id")
        clerk.mutate("confirmInsuranceManually", "patientId" to patient, "targetKind" to "公費", select = "id")
        assertEquals(null to "true", status().let { it.text("insuranceConfirmedAt") to it.text("hasOpenDeclaration") }, "公費の確認は、保険証の確認に数えない")

        clerk.place(card())
        val same = clerk.checkCard()["check"].recordId
        val matched = status()
        assertEquals(listOf<String?>("$same", "マイナンバーカード", "一致"), listOf("id", "method", "result").map(matched["lastCheck"]::text))
        assertEquals(listOf(time("2026-06-15T09:00:00+09:00"), time("2026-06-15T09:00:00+09:00")), listOf(at(matched["lastCheck"], "checkedAt"), at(matched, "insuranceConfirmedAt")))
        assertEquals("false", matched.text("hasOpenDeclaration"), "資格を確認できたので、印が外れる")

        at("2026-06-15T11:00")
        clerk.place(card("number" to "2"))
        val changed = clerk.mutate("checkQualificationByNumber", "inquiry" to mapOf("insurerNumber" to "99999997", "symbol" to "架空", "number" to "2"), select = select)["check"].recordId
        val later = status()
        assertEquals(listOf<String?>("$changed", "保険証番号", "変更あり"), listOf("id", "method", "result").map(later["lastCheck"]::text))
        assertEquals(time("2026-06-15T09:00:00+09:00"), at(later, "insuranceConfirmedAt"), "違いを反映するまで、保険証の確認にはならない")

        assertEquals(true, clerk.listed(untouched)["lastCheck"].isNull, "ほかの患者の結果は混ざらない")
    }

    @Test
    fun `BR-272 UC-017 ほかの医療機関の患者の、資格の状態は見えない`() {
        val patient = clinic().patient()
        assertEquals("NOT_FOUND", clinic("別の架空病院").admin.refusedQuery("patientQualificationStatus", "patientId" to patient, select = status).code)
    }

    @Test
    fun `UC-017 A3 相手側のシステムが応答しなければ、資格情報がないまま受け付けるように案内する`() {
        val clerk = clinic().staff()
        clerk.place(card())
        clerk.mutate("setSimulatedQualificationSystem", "isAvailable" to false)
        assertContains(clerk.refused("checkQualificationByCard", select = select).reasons.single(), "UC-018")
        clerk.mutate("setSimulatedQualificationSystem", "isAvailable" to true)
        clerk.checkCard()
    }

    @Test
    fun `UC-017 A4 該当する患者が見つからなければ、職員が患者に関連付ける`() {
        val clinic = clinic()
        val clerk = clinic.staff()
        clerk.place(card("name" to "架空 はなこ"))
        val patient = clinic.patient("架空 花子")
        val result = clerk.checkCard()
        assertEquals(true, result["patient"].isNull)
        val id = result["check"].recordId
        clerk.refused("applyQualification", "checkId" to id, select = "id")
        val linked = clerk.mutate("linkQualificationCheck", "checkId" to id, "patientId" to patient, select = select)
        assertContains(linked["differences"].texts("item"), "氏名")
        clerk.mutate("applyQualification", "checkId" to id, select = "id")
        assertEquals(1, clerk.insurances(patient).size)
    }

    @Test
    fun `BR-032 1 文字でも違えば不一致とし、職員が選ぶまで上書きしない`() {
        val clinic = clinic()
        val patient = clinic.patient("架空 花子")
        clinic.insurance(patient)
        val clerk = clinic.staff()
        clerk.place(card())
        assertEquals("一致", clerk.checkCard()["check"].text("result"))
        clerk.place(card("symbol" to "架空１"))
        val difference = clerk.checkCard()["differences"].rows.single()
        assertEquals(listOf("記号", "架空", "架空１"), listOf("item", "registered", "fetched").map(difference::text))
        assertEquals(1, clerk.insurances(patient).size)
    }

    @Test
    fun `BR-033 確認の履歴は、新しい順に最大で 100 件を表示する`() {
        val clinic = clinic()
        val patient = clinic.patient()
        repeat(101) { clinic.admin.mutate("confirmInsuranceManually", "patientId" to patient, "targetKind" to if (it == 0) "公費" else "保険証", select = "id") }
        val history = clinic.admin.query("insuranceConfirmations", "patientId" to patient, select = "targetKind method")
        assertEquals(100, history.size())
        assertEquals(setOf<String?>("保険証"), history.texts("targetKind").toSet(), "いちばん古い 1 件は出ない")
    }

    @Test
    fun `BR-034 取得した資格に終了日がなければ、取得日の 1 年後の月初を入れる`() {
        val clinic = clinic()
        val patient = clinic.patient("架空 花子")
        val clerk = clinic.staff()
        clerk.place(card())
        clerk.mutate("applyQualification", "checkId" to clerk.checkCard()["check"].recordId, select = "id")
        assertEquals("2027-06-01", clerk.insurances(patient).single().text("validTo"))
    }

    @Test
    fun `UC-017 ほかの医療機関の結果と記録は見えない`() {
        val clinic = clinic()
        val patient = clinic.patient("架空 花子")
        val clerk = clinic.staff()
        clerk.place(card())
        val id = clerk.checkCard()["check"].recordId
        val other = clinic("別の架空病院").staff()
        assertEquals("NOT_FOUND", other.refusedQuery("qualificationResult", "checkId" to id, select = select).code)
        assertEquals("NOT_FOUND", other.refusedQuery("insuranceConfirmations", "patientId" to patient, select = "id").code)
        assertEquals("NOT_FOUND", other.refused("applyQualification", "checkId" to id, select = "id").code)
    }
}
