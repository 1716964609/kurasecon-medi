package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.recordId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

/** 番号と文言の出典は docs/score-references.md の第 8 節。患者と保険は、すべて架空 */
class Uc018UnverifiedClaimsTest : KuraseconTest() {
    private val declaration = mapOf("insurerName" to "架空健康保険組合", "content" to "架空の申立て", "insuranceKind" to "社保", "employerName" to "架空商事", "address" to "架空県架空市1-1\n架空県架空町2-2", "phone" to "03-0000-0000", "contactedOn" to "2026-06-20")

    private fun ClaimScene.declare(patient: Long) = clerk.mutate("declareQualification", "patientId" to patient, "input" to declaration, select = "id")
    private fun ClaimScene.register(patient: Long, vararg input: Pair<String, Any?>) =
        clerk.mutate("registerUnverifiedInsurance", "patientId" to patient, "yearMonth" to "2026-06", "input" to mapOf(*input), select = "id insurerNumber number")
    private fun ClaimScene.insurer(file: JsonNode) = records(file).of("HO").single().subList(1, 4)
    private fun ClaimScene.comments(file: JsonNode) = records(file).of("CO").map { it[4] }

    @Test
    fun `BR-255 不詳のまま請求すると、レセプトの番号に 7 を並べ、摘要欄の先頭に「不詳」と申立書の内容を書く`(): Unit = with(ClaimScene(this)) {
        val patient = clinic.patient()
        declare(patient)
        assertRule("BR-255", clerk.refused("registerUnverifiedInsurance", "patientId" to patient, "yearMonth" to "2026-06", "input" to mapOf("relationship" to "本人", "burdenRate" to 3), select = "id"))
        register(patient, "insuranceSystem" to "協会", "relationship" to "本人", "burdenRate" to 3)
        settled(patient)
        val file = make()
        assertEquals(listOf("77777777", "", "777777777"), insurer(file))
        // Shift_JIS の全角のハイフン（0x817C）は、Java で読むと U+2212 になる
        val expected = listOf("不詳", "カクウ　カンジャ１", "社保", "架空健康保険組合", "架空商事", "架空県架空市１－１", "架空県架空町２－２", "０３－００００－００００", "２０２６年６月２０日")
        assertEquals(expected.map { it.replace('\uFF0D', '\u2212') }, comments(file))
    }

    @Test
    fun `BR-255 過去の資格で請求し、返戻になったら不詳の書き方に変える`(): Unit = with(ClaimScene(this)) {
        val patient = patient(insurance = arrayOf("validTo" to "2026-05-31"))
        declare(patient)
        register(patient)
        settled(patient)
        val file = make()
        assertEquals(listOf("99999997", "架空", "1") to listOf("旧資格情報"), insurer(file) to comments(file))

        register(patient, "isReturned" to true)
        val again = make()
        assertEquals(listOf("77777777", "", "777777777") to "不詳", insurer(again) to comments(again).first())
    }

    @Test
    fun `UC-018 手順 6 資格を確認すると仮の保険が正しい保険に直り、摘要欄に何も書かない`(): Unit = with(ClaimScene(this)) {
        val patient = clinic.patient("架空 花子")
        declare(patient)
        val provisional = register(patient, "insuranceSystem" to "協会", "relationship" to "本人", "burdenRate" to 3).recordId
        settled(patient)
        val card = mapOf(
            "name" to "架空 花子", "birthDate" to "1980-04-01", "sex" to "女", "insuranceSystem" to "協会", "insurerNumber" to "99999997", "symbol" to "架空", "number" to "1", "relationship" to "本人",
            "burdenRate" to 3, "validFrom" to "2026-04-01",
        )
        clerk.mutate("placeSimulatedCard", "qualification" to card)
        val check = clerk.mutate("checkQualificationByCard", select = "check { id }")["check"].recordId
        assertEquals(provisional, clerk.mutate("applyQualification", "checkId" to check, select = "id").recordId, "登録した仮の保険を直す")
        drainQueue()
        val file = make()
        assertEquals(listOf("99999997", "架空", "1") to emptyList(), insurer(file) to comments(file))
        assertTrue(clerk.query("unverifiedClaim", "patientId" to patient, "yearMonth" to "2026-06", select = "kind").isNull, "印が外れている")
    }
}
