package com.sunlightjetrans.henrypoc.karte

import com.sunlightjetrans.henrypoc.HenryTest
import com.sunlightjetrans.henrypoc.User
import com.sunlightjetrans.henrypoc.recordId
import com.sunlightjetrans.henrypoc.rows
import com.sunlightjetrans.henrypoc.text
import com.sunlightjetrans.henrypoc.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import tools.jackson.databind.JsonNode

class Uc017QualificationTest : HenryTest() {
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
