package com.sunlightjetrans.henrypoc.karte

import com.sunlightjetrans.henrypoc.HenryTest
import com.sunlightjetrans.henrypoc.common.institutionTransaction
import com.sunlightjetrans.henrypoc.recordId
import com.sunlightjetrans.henrypoc.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class Uc018DeclarationsTest : HenryTest() {
    private val select = "registeredInsurances { number } itemsToConfirm canConfirmOrally openDeclarations { insurerName }"
    private val declaration = mapOf("insurerName" to "架空健康保険組合", "content" to "先月から変わっていない")

    private val card = mapOf(
        "name" to "架空 花子", "birthDate" to "1980-04-01", "sex" to "女", "insuranceSystem" to "協会", "insurerNumber" to "99999997", "symbol" to "架空",
        "number" to "1", "relationship" to "本人", "burdenRate" to 3, "validFrom" to "2026-04-01",
    )

    @Test
    fun `UC-018 申立書を記録すると「資格未確認」の印が付き、復旧後に資格を確認すると外れる`() {
        val clinic = clinic()
        val patient = clinic.patient("架空 花子")
        clinic.insurance(patient, 3)
        val clerk = clinic.staff()
        assertEquals("1", clerk.query("missingQualification", "patientId" to patient, select = select)["registeredInsurances"][0].text("number"))
        clerk.mutate("declareQualification", "patientId" to patient, "input" to declaration, select = "id")
        assertEquals(1, clerk.query("missingQualification", "patientId" to patient, select = select)["openDeclarations"].size())
        val current = clerk.query("patientInsurances", "patientId" to patient, select = "current { burdenRate }")["current"]
        assertEquals(3, current["burdenRate"].asInt(), "通常の負担割合で会計する")

        clerk.mutate("placeSimulatedCard", "qualification" to card)
        clerk.mutate("checkQualificationByCard", select = "message")
        assertEquals(0, clerk.query("missingQualification", "patientId" to patient, select = select)["openDeclarations"].size())
    }

    @Test
    fun `UC-018 A1 月末になっても分からなければ、現在、過去、不詳の順で請求の書き方を決める`() {
        val clinic = clinic()
        val clerk = clinic.staff()
        fun claim(patient: Long) = clerk.query("unverifiedClaim", "patientId" to patient, "yearMonth" to "2026-06", select = "kind insurance { number } remarks")
        val current = clinic.patient().also { clinic.insurance(it) }
        val past = clinic.patient().also { clinic.insurance(it, 3, "validTo" to "2026-05-31") }
        val unknown = clinic.patient()
        assertEquals(true, claim(current).isNull, "申立てがなければ、ふつうに請求する")
        for (patient in listOf(current, past, unknown)) clerk.mutate("declareQualification", "patientId" to patient, "input" to declaration, select = "id")
        assertEquals(listOf<String?>("現在の資格", "過去の資格", "資格不詳"), listOf(current, past, unknown).map { claim(it).text("kind") })
        assertEquals("1", claim(past)["insurance"].text("number"))
        assertContains(claim(unknown).text("remarks")!!, "架空健康保険組合")
    }

    @Test
    fun `BR-035 以前に来院した患者だけ、口頭の確認で申立書を省略できる`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val oral = mapOf("content" to "変更がないことを口頭で確認した", "isOral" to true)
        assertRule("BR-035", clinic.admin.refused("declareQualification", "patientId" to patient, "input" to oral, select = "id"))

        val session = clinic.session(patient, clinic.doctor(), at = "2026-06-01T10:00:00+09:00")
        // 診察を終える操作（UC-027）はまだないので、状態だけを進める
        institutionTransaction(clinic.id) { SessionTable.save(SessionTable.get(session).copy(status = SessionStatus.会計済)) }
        assertEquals(true, clinic.admin.query("missingQualification", "patientId" to patient, select = select)["canConfirmOrally"].asBoolean())
        clinic.admin.mutate("declareQualification", "patientId" to patient, "input" to oral, select = "id")
    }

    @Test
    fun `BR-036 生活保護が未委託のときは、福祉事務所への確認を促し、その番号を反映させない`() {
        val clinic = clinic()
        clinic.patient("架空 花子")
        val clerk = clinic.staff()
        clerk.mutate("placeSimulatedCard", "qualification" to card + ("isUncommissioned" to true))
        val result = clerk.mutate("checkQualificationByCard", select = "check { id } message")
        assertContains(result.text("message")!!, "福祉事務所")
        assertRule("BR-036", clerk.refused("applyQualification", "checkId" to result["check"].recordId, select = "id"))
    }

    @Test
    fun `UC-018 ほかの医療機関の患者の申立ては見えない`() {
        val clinic = clinic()
        val patient = clinic.patient()
        clinic.admin.mutate("declareQualification", "patientId" to patient, "input" to declaration, select = "id")
        val other = clinic("別の架空病院").staff()
        assertEquals("NOT_FOUND", other.refusedQuery("missingQualification", "patientId" to patient, select = select).code)
    }
}
