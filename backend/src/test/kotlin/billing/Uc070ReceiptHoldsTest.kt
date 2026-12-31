package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

private const val HELD = "receipt { id status claimMonth totalPoints treatmentMonth } patient { patientNumber } insuranceName claimMonth"

class Uc070ReceiptHoldsTest : KuraseconTest() {
    private fun ClaimScene.hold(id: Long) = clerk.mutate("holdReceipt", "id" to id, select = HELD)
    private fun ClaimScene.release(id: Long, month: String, vararg more: Pair<String, Any?>) = clerk.mutate("releaseReceipt", "id" to id, "claimMonth" to month, *more, select = HELD)
    private fun ClaimScene.held(): List<JsonNode> = clerk.query("heldReceipts", select = HELD).rows.toList()
    private fun JsonNode.state() = this["receipt"].text("status") to text("claimMonth")

    /** 病名と会計のある患者のレセプト */
    private fun ClaimScene.receipt(patient: Long = settled()): Long = receipts().single { it["receipt"]["patientId"].asLong() == patient }["receipt"].recordId

    @Test
    fun `UC-070 保留したレセプトは請求ファイルに入らず、解除して選んだ月のファイルに入る`(): Unit = with(ClaimScene(this)) {
        settled()
        val receipt = receipt()
        assertEquals<Pair<String?, String?>>("請求保留" to "2026-07", hold(receipt).state())
        assertEquals(1, make()["file"]["receiptCount"].asInt())
        at("2026-08-20T09:00")
        assertEquals(listOf("2026-06"), held().map { it["receipt"].text("treatmentMonth") })
        assertEquals<Pair<String?, String?>>("保留解除" to "2026-09", release(receipt, "2026-09").state())
        assertTrue(held().isEmpty())
        val records = records(make(month = "2026-09"))
        // 請求年月は 9 月、診療年月は 6 月
        assertEquals("202609" to listOf("202606"), records.of("IR").single()[7] to records.of("RE").map { it[3] })
        assertEquals("失敗", make(month = "2026-08").status())
    }

    @Test
    fun `UC-070 FR-124 保留したレセプトは、何か月たっても一覧に残る`(): Unit = with(ClaimScene(this)) {
        hold(receipt())
        at("2027-05-01T09:00")
        receipts()
        assertEquals(listOf(100), held().map { it["receipt"]["totalPoints"].asInt() })
    }

    @Test
    fun `UC-070 作成済みのファイルに入ったレセプトを保留にすると、そのファイルは提出できない`(): Unit = with(ClaimScene(this)) {
        val receipt = receipt()
        val file = make().fileId()
        hold(receipt)
        at("2026-07-06T10:00")
        release(receipt, "2026-08")
        assertContains(clerk.refused("submitClaimFile", "id" to file, select = CLAIM_FILE).reasons.single(), "作り直して")
    }

    @Test
    fun `UC-070 請求したレセプトは、保留にできない`(): Unit = with(ClaimScene(this)) {
        val receipt = receipt()
        accepted()
        assertContains(clerk.refused("holdReceipt", "id" to receipt, select = HELD).reasons.single(), "請求したレセプト")
    }

    @Test
    fun `UC-070 診療月以前と、締め切った月には請求できず、保留のまま残る`(): Unit = with(ClaimScene(this)) {
        val receipt = receipt()
        hold(receipt)
        assertContains(clerk.refused("releaseReceipt", "id" to receipt, "claimMonth" to "2026-06", select = HELD).reasons.single(), "翌月以降")
        at("2026-07-11T09:00")
        assertRule("BR-202", clerk.refused("releaseReceipt", "id" to receipt, "claimMonth" to "2026-07", select = HELD))
        assertEquals<List<Pair<String?, String?>>>(listOf("請求保留" to "2026-07"), held().map { it.state() })
        assertEquals("保留解除", release(receipt, "2026-08")["receipt"].text("status"))
        assertContains(clerk.refused("releaseReceipt", "id" to receipt, "claimMonth" to "2026-08", select = HELD).reasons.single(), "保留していません")
    }

    @Test
    fun `UC-070 A1 BR-206 保留中に保険が変わるとシステム保留になり、保険を確認するまで解除できない`(): Unit = with(ClaimScene(this)) {
        val patient = settled()
        val other = settled()
        val receipt = receipt(patient)
        val unrelated = receipt(other)
        hold(receipt)
        hold(unrelated)
        val insurance = clerk.query("patientInsurances", "patientId" to patient, select = "healthInsurances { insurance { id } }")["healthInsurances"][0]["insurance"].recordId
        clerk.mutate("changeBurdenRate", "id" to insurance, "effectiveFrom" to "2026-06-20", "burdenRate" to 2, select = "insurance { id }")
        drainQueue()
        assertEquals<Map<Long, String?>>(mapOf(receipt to "システム保留", unrelated to "請求保留"), held().associate { it["receipt"].recordId to it["receipt"].text("status") })
        assertEquals("失敗", make().status())
        assertRule("BR-206", clerk.refused("releaseReceipt", "id" to receipt, "claimMonth" to "2026-08", select = HELD))
        assertEquals<Pair<String?, String?>>("保留解除" to "2026-08", release(receipt, "2026-08", "insuranceConfirmed" to true).state())
    }

    @Test
    fun `UC-070 A1 BR-206 資格確認の結果で保険を更新しても、システム保留になる`(): Unit = with(ClaimScene(this)) {
        val patient = settled(patient("架空 花子"))
        hold(receipt(patient))
        val card = mapOf(
            "name" to "架空 花子", "birthDate" to "1980-04-01", "sex" to "女", "insuranceSystem" to "協会", "insurerNumber" to "99999989", "symbol" to "架空", "number" to "2", "relationship" to "本人", "burdenRate" to 3,
            "validFrom" to "2026-06-20",
        )
        clerk.mutate("placeSimulatedCard", "qualification" to card)
        val check = clerk.mutate("checkQualificationByCard", select = "check { id }")["check"].recordId
        clerk.mutate("applyQualification", "checkId" to check, select = "id")
        drainQueue()
        assertEquals<List<String?>>(listOf("システム保留"), held().map { it["receipt"].text("status") })
    }

    @Test
    fun `UC-070 A1 保留中に公費を登録しても、システム保留になる`(): Unit = with(ClaimScene(this)) {
        val patient = settled()
        hold(receipt(patient))
        val rule = mapOf("scope" to "外来", "calculationType" to "負担なし", "counterRounding" to "10円未満四捨五入", "claimRounding" to "1円未満四捨五入")
        val program = mapOf("name" to "架空の公費", "issuer" to "架空", "appliesToOutpatient" to true, "appliesToInpatient" to true, "validFrom" to "2026-04-01", "burdenRules" to listOf(rule))
        val subsidy = clerk.mutate("registerPublicSubsidy", "input" to program, select = "subsidy { id }")["subsidy"].recordId
        clerk.mutate("registerPatientSubsidy", "patientId" to patient, "input" to mapOf("publicSubsidyId" to subsidy, "payerNumber" to "99999997", "recipientNumber" to "12345", "validFrom" to "2026-04-01"), select = "patientSubsidy { id }")
        drainQueue()
        assertEquals<List<String?>>(listOf("システム保留"), held().map { it["receipt"].text("status") })
    }

    @Test
    fun `UC-070 A1 費用を別の保険に移しても、保留は失われない`(): Unit = with(ClaimScene(this)) {
        val patient = patient()
        scene.disease(patient)
        val session = visit(patient)
        val receipt = receipt(patient)
        hold(receipt)
        val accident = clerk.mutate(
            "registerAccidentInsurance", "patientId" to patient,
            "input" to mapOf("kind" to "短期給付", "injuredOn" to "2026-06-01"), select = "id",
        ).recordId
        assertTrue(accident > 0)
        val combination = clerk.query("insuranceCombinations", "patientId" to patient, "on" to "2026-06-15", select = "id name").rows.first { "労災" in it.text("name")!! }.recordId
        with(scene) { accounting(session)["units"].rows.toList() }.forEach {
            scene.act("updateCalculationUnit", "calculationUnitId" to it["unit"].recordId, "input" to mapOf("insuranceCombinationId" to combination))
        }
        receipts()
        val moved = held().single()
        assertEquals(receipt, moved["receipt"].recordId)
        assertEquals("システム保留", moved["receipt"].text("status"))
        assertContains(moved.text("insuranceName")!!, "労災")
        assertEquals(1, receipts().size)
    }

    @Test
    fun `NFR-011 UC-070 ほかの医療機関のレセプトは、見えず、保留にも解除にもできない`(): Unit = with(ClaimScene(this)) {
        val receipt = receipt()
        hold(receipt)
        val stranger = clinic("架空の別の病院").admin
        assertTrue(stranger.query("heldReceipts", select = HELD).rows.none())
        assertEquals("NOT_FOUND", stranger.refused("holdReceipt", "id" to receipt, select = HELD).code)
        assertEquals("NOT_FOUND", stranger.refused("releaseReceipt", "id" to receipt, "claimMonth" to "2026-08", select = HELD).code)
    }
}
