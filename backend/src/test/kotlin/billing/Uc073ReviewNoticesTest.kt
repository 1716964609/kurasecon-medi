package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

const val NOTICE = "notice { id kind claimMonth payer paidAmount } isProcessed receipts { receipt { id status } patient { patientNumber } patientName claimedPoints receivablePoints receivableAmount " +
    "adjustments { adjustment { id pointDifference reasonCode reason itemName decision medicalProcedureMasterId } doctorName insurer { insurerNumber number validFrom currentInsurerNumber isConfirmed } request { id kind status submittedOn result } } }"

/** 通知が届く場面。患者、点数、理由、ファイルの形は、すべて架空 */
class NoticeScene(private val test: KuraseconTest) {
    val claims = ClaimScene(test)
    val scene = claims.scene
    val clerk = claims.clerk

    /** 架空の初診料 100 点を、30 点減らす */
    fun reduced(receipt: Int = 1, vararg more: Pair<String, Any?>) =
        mapOf<String, Any?>("receiptNumber" to receipt, "itemCode" to "1", "itemName" to "架空の初診料", "pointDifference" to -30, "reasonCode" to "B", "reason" to "架空の過剰") + more

    fun issue(file: Long, changes: List<Map<String, Any?>>, kind: String = "増減点連絡書", vararg more: Pair<String, Any?>): ByteArray {
        val offer = clerk.mutate("issueSimulatedNotice", "claimFileId" to file, "kind" to kind, "changes" to changes, *more, select = "id").recordId
        return clerk.download(clerk.mutate("downloadReviewNotice", "id" to offer, select = "storageKey").text("storageKey")!!).second
    }
    fun upload(content: ByteArray) = clerk.upload(content, "text/csv").second.text("key")!!
    fun import(content: ByteArray): JsonNode = clerk.mutate("importReviewNotice", "storageKey" to upload(content), select = NOTICE)

    /** 患者一人の請求が受理された後に届いた通知 */
    fun received(vararg changes: Map<String, Any?> = arrayOf(reduced()), kind: String = "増減点連絡書"): JsonNode {
        claims.settled()
        return import(issue(claims.accepted()["file"].recordId, changes.toList(), kind))
    }

    fun JsonNode.adjustments() = this["receipts"].rows.flatMap { it["adjustments"].rows }
    fun JsonNode.first() = adjustments().first()["adjustment"].recordId
    fun JsonNode.unmatched() = this["receipts"].rows.first { it["receipt"].isNull }["adjustments"].rows.first()["adjustment"].recordId
    fun JsonNode.request() = adjustments().first()["request"]
    fun JsonNode.points() = this["receipts"].rows.first()["receivablePoints"].asInt()
    fun decide(id: Long, decision: String, reason: String? = "架空の理由") = clerk.mutate("decideReviewAdjustment", "id" to id, "decision" to decision, "reason" to reason, select = NOTICE)
    fun submit(id: Long) = clerk.mutate("submitReassessment", "requestId" to id, select = "request { id kind status submittedOn reason } institution { name } patient { patientNumber } payer claimMonth insurerNumber itemName pointDifference reviewReason")
    fun finish(id: Long, result: String) = clerk.mutate("recordReassessmentResult", "requestId" to id, "result" to result, select = "status result")
    fun show(view: JsonNode) = clerk.query("reviewNotice", "id" to view["notice"].recordId, select = NOTICE)
}

class Uc073ReviewNoticesTest : KuraseconTest() {
    @Test
    fun `UC-073 通知を取り込み、患者ごとの減点を見て、再審査を申し出る`(): Unit = with(NoticeScene(this)) {
        val view = received()
        val receipt = view["receipts"].rows.single()
        assertEquals("P1", receipt["patient"].text("patientNumber"))
        val adjustment = receipt["adjustments"].rows.single()
        assertEquals(listOf("架空の初診料", "B", "架空の過剰", "未処理"), listOf("itemName", "reasonCode", "reason", "decision").map { adjustment["adjustment"].text(it)!! })
        assertEquals(-30, adjustment["adjustment"]["pointDifference"].asInt())
        assertTrue(!view["isProcessed"].asBoolean())
        val decided = decide(view.first(), "再審査", "架空の、必要だった理由")
        assertTrue(decided["isProcessed"].asBoolean())
        assertEquals("作成中", decided.request().text("status"))
        val document = submit(decided.request().recordId)
        assertEquals(listOf("申出中", "2026-07-06", "架空の、必要だった理由"), listOf("status", "submittedOn", "reason").map { document["request"].text(it)!! })
        assertEquals(listOf("社会保険", "2026-07", "99999997", "架空の初診料", "架空の過剰"), listOf("payer", "claimMonth", "insurerNumber", "itemName", "reviewReason").map { document.text(it)!! })
        assertContains(clerk.refused("submitReassessment", "requestId" to decided.request().recordId, select = "payer").reasons.single(), "すでに申し出ています")
        assertContains(clerk.refused("decideReviewAdjustment", "id" to view.first(), "decision" to "受け入れ", select = NOTICE).reasons.single(), "変えられません")
    }

    @Test
    fun `UC-073 手順 3・4 受け入れると、受け取るべき金額から減点を引く`(): Unit = with(NoticeScene(this)) {
        val view = received()
        // 請求した 100 点から、受け入れた 30 点を引く。1 点 10 円
        assertEquals(100, view.points())
        val decided = decide(view.first(), "受け入れ", null)
        assertEquals(70, decided.points())
        assertEquals(700, decided["receipts"].rows.single().text("receivableAmount")!!.toBigDecimal().toInt())
        // 申し出る前なら、決め直せる
        assertEquals(100, decide(view.first(), "再審査").points())
        assertTrue(decide(view.first(), "受け入れ", null).request().isNull)
        assertContains(clerk.refused("decideReviewAdjustment", "id" to view.first(), "decision" to "再審査", select = NOTICE).reasons.single(), "理由")
    }

    @Test
    fun `UC-073 手順 3 直して再請求するときは、取下げを申し出て、済んだら直して請求し直す`(): Unit = with(NoticeScene(this)) {
        val view = received(reduced(), reduced(1, "itemCode" to null, "itemName" to "架空の別の項目", "pointDifference" to -5))
        val ids = view.adjustments().map { it["adjustment"].recordId }
        ids.forEach { decide(it, "修正して再請求") }
        // 取下げは、レセプトに一つだけ
        val requests = show(view).adjustments().map { it["request"].recordId }
        assertEquals(1, requests.distinct().size)
        assertEquals("取下げ", submit(requests.first())["request"].text("kind"))
        assertContains(clerk.refused("recordReassessmentResult", "requestId" to requests.first(), "result" to "復活", select = "status").reasons.single(), "取下げ済")
        finish(requests.first(), "取下げ済")
        val after = show(view)
        assertEquals("請求保留", after["receipts"].rows.single()["receipt"].text("status"))
        assertEquals(0, after.points())
        clerk.mutate("releaseReceipt", "id" to after["receipts"].rows.single()["receipt"].recordId, "claimMonth" to "2026-08", select = "claimMonth")
        val again = with(claims) { make(month = "2026-08") }["file"]
        assertEquals("作成済" to 1, again.text("status") to again["receiptCount"].asInt())
        // 取り下げる前の減点は、請求し直したものには当てはまらない
        assertEquals(100, show(view).points())
    }

    @Test
    fun `UC-073 FR-128 通知がなくても、受理された請求を取り下げられる`(): Unit = with(NoticeScene(this)) {
        claims.settled()
        fun receipt() = claims.receipts().single()["receipt"].recordId
        assertContains(clerk.refused("createClaimWithdrawal", "receiptId" to receipt(), "reason" to "架空の理由", select = "id").reasons.single(), "受理した請求だけ")
        claims.accepted()
        val made = clerk.mutate("createClaimWithdrawal", "receiptId" to receipt(), "reason" to "架空の理由", select = "id kind status")
        assertEquals(listOf("取下げ", "作成中"), listOf(made.text("kind")!!, made.text("status")!!))
    }

    @Test
    fun `UC-073 FR-128 通知のない取下げを、後から探して、申し出て、結果を入れられる`(): Unit = with(NoticeScene(this)) {
        claims.settled()
        claims.accepted()
        val receipt = claims.receipts().single()["receipt"].recordId
        val shown = "request { id status reason result } receipt { id treatmentMonth } patient { patientNumber } claimMonth payer"
        fun list(vararg args: Pair<String, Any?>) = clerk.query("claimWithdrawals", *args, select = shown).rows
        assertEquals(0, list().size)
        clerk.mutate("createClaimWithdrawal", "receiptId" to receipt, "reason" to "架空の理由", select = "id")

        val made = list().single()
        assertEquals(listOf<String?>("作成中", "架空の理由"), listOf("status", "reason").map(made["request"]::text))
        assertEquals(listOf<String?>("$receipt", "2026-06", "P1", "2026-07", "社会保険"), listOf(made["receipt"].text("id"), made["receipt"].text("treatmentMonth"), made["patient"].text("patientNumber"), made.text("claimMonth"), made.text("payer")))
        assertEquals(0, clinic("別の架空病院").admin.query("claimWithdrawals", select = "claimMonth").size(), "ほかの医療機関からは見えない")

        submit(made["request"].recordId)
        assertEquals(listOf<String?>("申出中"), list().map { it["request"].text("status") })
        finish(list().single()["request"].recordId, "取下げ済")
        assertEquals(0, list().size, "結果が出たものは、ふだんは示さない")
        assertContains(clerk.refusedQuery("claimWithdrawals", "statuses" to listOf("結果済"), select = "claimMonth").reasons.single(), "診療月を選んでください")
        assertEquals(listOf<String?>("取下げ済"), list("statuses" to listOf("結果済"), "treatmentMonth" to "2026-06").map { it["request"].text("result") })
        assertEquals(0, list("statuses" to listOf("結果済"), "treatmentMonth" to "2026-05").size)
    }

    @Test
    fun `UC-073 A1 BR-219 減点を、項目、理由、医師ごとに集計する`(): Unit = with(NoticeScene(this)) {
        claims.settled()
        claims.settled()
        val changes = listOf(
            reduced(), reduced(2), reduced(2, "itemCode" to null, "itemName" to "架空の別の項目", "pointDifference" to -100, "reasonCode" to "A", "reason" to "架空の不適応"), reduced(1, "pointDifference" to 10),
        )
        import(issue(claims.accepted()["file"].recordId, changes))
        fun statistics(from: String, to: String) = clerk.query("reviewStatistics", "from" to from, "to" to to, select = "byItem { name count reducedPoints } byReason { name code count reducedPoints } byDoctor { name count reducedPoints } totalCount totalReducedPoints")
        val result = statistics("2026-06", "2026-07")
        fun JsonNode.table(name: String) = this[name].rows.map { Triple(it.text("name")!!, it["count"].asInt(), it["reducedPoints"].asInt()) }
        // 増点は、減点の集計に入れない
        assertEquals(listOf(Triple("架空の別の項目", 1, 100), Triple("架空の初診料", 2, 60)), result.table("byItem"))
        assertEquals(listOf(Triple("架空の不適応", 1, 100), Triple("架空の過剰", 2, 60)), result.table("byReason"))
        val doctor = clerk.query("reviewNotices", "from" to "2026-07", "to" to "2026-07", select = NOTICE).rows.single().adjustments().first()["doctorName"].asString()
        assertEquals(listOf(Triple("医師が分からないもの", 1, 100), Triple(doctor, 2, 60)), result.table("byDoctor"))
        assertEquals(3 to 160, result["totalCount"].asInt() to result["totalReducedPoints"].asInt())
        assertEquals(0, statistics("2026-08", "2026-09")["totalCount"].asInt())
    }

    @Test
    fun `UC-073 A2 BR-218 審査支払機関が変えた保険を候補として示し、職員が確認すると反映する`(): Unit = with(NoticeScene(this)) {
        val change = mapOf(
            "receiptNumber" to 1, "reason" to "架空の資格の変更", "newInsurerNumber" to "99999989", "newSymbol" to "新架空", "newNumber" to "22", "insurerChangedOn" to "2026-06-10",
        )
        val view = received(change, kind = "資格確認結果連絡書")
        val insurer = view.adjustments().single()["insurer"]
        assertEquals(listOf("99999989", "22", "2026-06-10", "99999997"), listOf("insurerNumber", "number", "validFrom", "currentInsurerNumber").map { insurer.text(it)!! })
        assertTrue(!insurer["isConfirmed"].asBoolean())
        val confirmed = clerk.mutate("confirmReviewedInsurer", "id" to view.first(), select = NOTICE)
        assertTrue(confirmed.adjustments().single()["insurer"]["isConfirmed"].asBoolean())
        val patient = claims.receipts().single()["receipt"]["patientId"].asLong()
        val insurances = clerk.query("patientInsurances", "patientId" to patient, select = "healthInsurances { insurance { insurerNumber number validFrom validTo } }")["healthInsurances"].rows.map { it["insurance"] }
        assertEquals<List<Pair<String?, String?>>>(listOf("99999997" to "2026-06-09", "99999989" to null), insurances.map { it.text("insurerNumber") to it.text("validTo") })
        // 振り替えられた請求は、差し戻されたとは限らない。レセプトは受理されたまま
        assertEquals("通常", confirmed["receipts"].rows.single()["receipt"].text("status"))
        assertTrue(decide(view.first(), "受け入れ", null)["isProcessed"].asBoolean())
        assertContains(clerk.refused("confirmReviewedInsurer", "id" to view.first(), select = NOTICE).reasons.single(), "すでに確認")
    }

    @Test
    fun `UC-073 A3 元のレセプトが見つからないものを未対応として示し、職員が選ぶ`(): Unit = with(NoticeScene(this)) {
        val view = received(reduced(1, "hidesPatientNumber" to true), reduced(1, "hidesPatientNumber" to true, "pointDifference" to -5))
        val unknown = view["receipts"].rows.single()
        assertTrue(unknown["receipt"].isNull)
        assertNull(unknown.text("receivablePoints"))
        assertContains(clerk.refused("decideReviewAdjustment", "id" to view.first(), "decision" to "再審査", "reason" to "架空の理由", select = NOTICE).reasons.single(), "先に、レセプトを選んで")
        val candidate = clerk.query("reviewMatchCandidates", "adjustmentId" to view.first(), select = "receipt { id }").rows.single()["receipt"].recordId
        val matched = clerk.mutate("matchReviewAdjustment", "id" to view.first(), "receiptId" to candidate, select = NOTICE)
        assertEquals("P1", matched["receipts"].rows.single()["patient"].text("patientNumber"))
        assertEquals(2, matched.adjustments().size)
        assertTrue(matched.adjustments().all { !it["doctorName"].isNull })
        matched.adjustments().forEach { decide(it["adjustment"].recordId, "受け入れ", null) }
        assertEquals(65, show(view).points())
    }

    @Test
    fun `UC-073 A4 再審査の結果を入力すると、結果済になり、受け取るべき金額が変わる`(): Unit = with(NoticeScene(this)) {
        val view = received(reduced(), reduced(1, "itemName" to "架空の別の項目", "pointDifference" to -5))
        val (first, second) = view.adjustments().map { it["adjustment"].recordId }
        val requests = listOf(first, second).map { id -> decide(id, "再審査").adjustments().single { it["adjustment"].recordId == id }["request"].recordId }
        assertContains(clerk.refused("recordReassessmentResult", "requestId" to requests[0], "result" to "復活", select = "status").reasons.single(), "申出中")
        requests.forEach { submit(it) }
        assertEquals("結果済", finish(requests[0], "復活").text("status"))
        assertEquals(100, show(view).points())
        finish(requests[1], "原審どおり")
        assertEquals(95, show(view).points())
    }

    @Test
    fun `BR-217 五つの種類の通知を取り込め、同じファイルと、形の違うファイルは断る`(): Unit = with(NoticeScene(this)) {
        claims.settled()
        val file = claims.accepted()["file"].recordId
        val row = mapOf("receiptNumber" to 1, "reason" to "架空の知らせ")
        for (kind in listOf("受付処理結果", "増減点連絡書", "資格確認結果連絡書", "枝番特定結果")) assertEquals(kind, import(issue(file, listOf(row), kind))["notice"].text("kind"))
        val payment = issue(file, emptyList(), "支払通知", "paidAmount" to "700")
        assertEquals(700, import(payment)["notice"].text("paidAmount")!!.toBigDecimal().toInt())
        assertContains(clerk.refused("importReviewNotice", "storageKey" to upload(payment), select = NOTICE).reasons.single(), "取り込み済み")
        assertContains(clerk.refused("importReviewNotice", "storageKey" to upload("KH,支払通知".toByteArray(charset("Shift_JIS"))), select = NOTICE).reasons.single(), "形式")
    }

    @Test
    fun `NFR-011 UC-073 ほかの医療機関の通知と申出は見えず、直せず、取り込めない`(): Unit = with(NoticeScene(this)) {
        claims.settled()
        val content = issue(claims.accepted()["file"].recordId, listOf(reduced()))
        val view = import(content)
        val request = decide(view.first(), "再審査").request().recordId
        val stranger = clinic("架空の別の病院").admin
        stranger.mutate("updateMedicalInstitution", "input" to institutionInput("1318888888", "架空の別の病院"), select = "id")
        assertTrue(stranger.query("reviewNotices", "from" to "2026-07", "to" to "2026-07", select = NOTICE).rows.none())
        assertTrue(stranger.query("availableReviewNotices", select = "id").rows.none())
        assertEquals(0, stranger.query("reviewStatistics", "from" to "2026-07", "to" to "2026-07", select = "totalCount")["totalCount"].asInt())
        val refusals = listOf(
            stranger.refusedQuery("reviewNotice", "id" to view["notice"].recordId, select = NOTICE), stranger.refused("decideReviewAdjustment", "id" to view.first(), "decision" to "受け入れ", select = NOTICE),
            stranger.refused("submitReassessment", "requestId" to request, select = "payer"), stranger.refused("recordReassessmentResult", "requestId" to request, "result" to "復活", select = "status"),
        )
        refusals.forEach { assertContains(it.reasons.single(), "見つかりません") }
        val key = stranger.upload(content, "text/csv").second.text("key")
        assertContains(stranger.refused("importReviewNotice", "storageKey" to key, select = NOTICE).reasons.single(), "ほかの医療機関")
    }
}
