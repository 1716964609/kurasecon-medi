package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.common.institutionTransaction
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class Uc018DeclarationsTest : KuraseconTest() {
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
        fun claim(patient: Long) = clerk.query("unverifiedClaim", "patientId" to patient, "yearMonth" to "2026-06", select = "kind insurance { number } insurerNumber symbol number remarks missingItems")
        val current = clinic.patient().also { clinic.insurance(it) }
        val past = clinic.patient().also { clinic.insurance(it, 3, "validTo" to "2026-05-31") }
        val unknown = clinic.patient()
        assertEquals(true, claim(current).isNull, "申立てがなければ、ふつうに請求する")
        for (patient in listOf(current, past, unknown)) clerk.mutate("declareQualification", "patientId" to patient, "input" to declaration, select = "id")
        assertEquals(listOf<String?>("現在の資格", "過去の資格", "資格不詳"), listOf(current, past, unknown).map { claim(it).text("kind") })
        assertEquals("1", claim(past)["insurance"].text("number"))
        assertContains(claim(unknown)["remarks"].rows.map { it.asString() }, "架空健康保険組合")
    }

    private val full = declaration + mapOf(
        "insuranceKind" to "社保", "employerName" to "架空商事", "address" to "東京都架空区1-1\n大阪府架空市2-2", "phone" to "03-0000-0000", "contactedOn" to "2026-06-20",
    )
    private val claim = "kind insurerNumber symbol number remarks missingItems"

    /** 番号と文言の出典：docs/score-references.md の第 8 節 */
    @Test
    fun `BR-255 不詳なら 7 を並べた番号とし、摘要欄に決められた順で申立書の内容を書く`() {
        val clinic = clinic()
        val clerk = clinic.staff()
        val patient = clinic.patient("架空 花子", "1980-04-01", "kana" to "かくう はなこ")
        clerk.mutate("declareQualification", "patientId" to patient, "input" to full, select = "id")
        val view = clerk.query("unverifiedClaim", "patientId" to patient, "yearMonth" to "2026-06", select = claim)
        assertEquals(listOf("77777777", null, "777777777"), listOf(view.text("insurerNumber"), view.text("symbol"), view.text("number")))
        assertEquals(
            listOf("不詳", "カクウ ハナコ", "社保", "架空健康保険組合", "架空商事", "東京都架空区1-1", "大阪府架空市2-2", "03-0000-0000", "2026年6月20日"), view["remarks"].rows.map { it.asString() },
        )
        assertEquals(0, view["missingItems"].size())

        val elder = clinic.patient(birthDate = "1940-04-01")
        clerk.mutate("declareQualification", "patientId" to elder, "input" to full + ("insuranceKind" to "後期"), select = "id")
        assertEquals("77777777", clerk.query("unverifiedClaim", "patientId" to elder, "yearMonth" to "2026-06", select = claim).text("number"), "後期高齢者医療は 8 桁")
    }

    @Test
    fun `BR-255 過去の資格なら過去の番号と「旧資格情報」、現在の資格なら何も書かない`() {
        val clinic = clinic()
        val clerk = clinic.staff()
        val past = clinic.patient().also { clinic.insurance(it, 3, "validTo" to "2026-05-31") }
        val current = clinic.patient().also { clinic.insurance(it) }
        for (patient in listOf(past, current)) clerk.mutate("declareQualification", "patientId" to patient, "input" to declaration, select = "id")
        fun view(patient: Long) = clerk.query("unverifiedClaim", "patientId" to patient, "yearMonth" to "2026-06", select = claim)
        assertEquals(listOf("99999997", "架空", "1"), listOf("insurerNumber", "symbol", "number").map { view(past).text(it) })
        assertEquals(listOf("旧資格情報"), view(past)["remarks"].rows.map { it.asString() })
        assertEquals(0, view(current)["remarks"].size() + view(current)["missingItems"].size())
        assertRule("BR-255", clerk.refused("registerUnverifiedInsurance", "patientId" to current, "yearMonth" to "2026-06", "input" to emptyMap<String, Any?>(), select = "id"))
    }

    @Test
    fun `UC-018 A1 不詳のとき、摘要欄に必要で申立書に入力されていない項目を示し、後から足せる`() {
        val clinic = clinic()
        val clerk = clinic.staff()
        val patient = clinic.patient()
        fun missing() = clerk.query("unverifiedClaim", "patientId" to patient, "yearMonth" to "2026-06", select = claim)["missingItems"].rows.map { it.asString() }
        val id = clerk.mutate("declareQualification", "patientId" to patient, "input" to declaration + ("insuranceKind" to "社保"), select = "id").recordId
        assertEquals(listOf("事業所名", "住所", "連絡先", "患者に連絡した日"), missing())
        clerk.mutate("updateQualificationDeclaration", "id" to id, "input" to full - "contactedOn", select = "id")
        assertEquals(listOf("患者に連絡した日"), missing())
        clerk.mutate("updateQualificationDeclaration", "id" to id, "input" to full, select = "id")
        assertEquals(emptyList(), missing())
        assertEquals("NOT_FOUND", clinic("別の架空病院").staff().refused("updateQualificationDeclaration", "id" to id, "input" to full, select = "id").code)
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
