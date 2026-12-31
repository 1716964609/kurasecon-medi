package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import java.nio.charset.Charset
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

const val RETURNS = "file { id kind payer treatmentMonth processedMonth uploadedAt submittedAt } receipts { receiptNumber patientName treatmentMonth scope receipt { id status } patient { patientNumber } state reasons { id code reason isFixed } } notice"
private const val OFFER = "id fileName kind payer processedOn downloadableUntil"

/**
 * ファイルの形式の出典：オンラインによる一次請求返戻ファイル及び再審査等返戻ファイル並びに再請求ファイルに係る記録条件仕様（医科用、令和 8 年 6 月版）
 * https://shinryohoshu.mhlw.go.jp/shinryohoshu/file/spec/R08bta_kiroku.pdf
 * 患者、点数、理由の文は、すべて架空のもの。
 */
class Uc071ReturnsTest : KuraseconTest() {
    private fun reason(category: Int = 1, text: String = "記号・番号の誤り", supplement: String? = null) = mapOf("category" to category, "code" to "S1011", "text" to text, "supplement" to supplement)

    /** 受理された後に、シミュレーターが返戻する */
    private fun ClaimScene.giveBack(claimFile: Long, vararg receipts: Pair<Int, List<Map<String, Any?>>>) =
        clerk.mutate("returnSimulatedReceipts", "claimFileId" to claimFile, "claims" to receipts.map { (number, reasons) -> mapOf("receiptNumber" to number, "reasons" to reasons) }, select = OFFER)
    private fun ClaimScene.download(offer: JsonNode): ByteArray = clerk.mutate("downloadReturnFile", "id" to offer.recordId, select = "storageKey fileName").let { clerk.download(it.text("storageKey")!!).second }
    private fun ClaimScene.upload(content: ByteArray): String = clerk.upload(content, "text/plain").second.text("key")!!
    private fun ClaimScene.import(content: ByteArray): JsonNode = clerk.mutate("importReturnFile", "storageKey" to upload(content), select = RETURNS)
    private fun ClaimScene.refusedImport(content: ByteArray) = clerk.refused("importReturnFile", "storageKey" to upload(content), select = RETURNS)
    private fun ClaimScene.fix(view: JsonNode, receipt: Int, isFixed: Boolean = true): JsonNode =
        view["receipts"].rows.single { it["receiptNumber"].asInt() == receipt }["reasons"].rows.map { clerk.mutate("markReturnReason", "id" to it.recordId, "isFixed" to isFixed, select = RETURNS) }.last()
    private fun ClaimScene.reclaim(view: JsonNode, month: String = "2026-08") = clerk.mutate("createReclaimFile", "returnFileId" to view.fileId(), "claimMonth" to month, select = CLAIM_FILE)
    private fun JsonNode.fileId() = this["file"].recordId
    private fun JsonNode.states() = this["receipts"].rows.map { it["patient"].text("patientNumber") to it.text("state") }
    private fun text(vararg lines: String) = (lines.joinToString("") { "$it\r\n" } + "\u001A").toByteArray(Charset.forName("Shift_JIS"))

    /** 二人の患者のレセプトが受理され、7 月に二人とも返戻された */
    private fun ClaimScene.returned(): JsonNode {
        settled()
        settled()
        return import(download(giveBack(accepted().fileId(), 1 to listOf(reason(), reason(text = "実日数の誤り", supplement = "架空の補足")), 2 to listOf(reason()))))
    }

    @Test
    fun `UC-071 返戻ファイルを取り込み、直して、再請求ファイルを提出する`(): Unit = with(ClaimScene(this)) {
        settled()
        settled()
        val offer = giveBack(accepted().fileId(), 1 to listOf(reason(), reason(text = "実日数の誤り", supplement = "架空の補足")), 2 to listOf(reason()))
        assertEquals("RECEIPTC.HEN" to "2026-10-06", offer.text("fileName") to offer.text("downloadableUntil"))
        val view = import(download(offer))
        assertEquals<List<String?>>(listOf("原審査（HEN）", "社会保険", "2026-06", "2026-07"), listOf("kind", "payer", "treatmentMonth", "processedMonth").map { view["file"].text(it) })
        assertEquals<List<Pair<String?, String?>>>(listOf("P1" to "未修正", "P2" to "未修正"), view.states())
        assertEquals<List<String?>>(listOf("記号・番号の誤り", "実日数の誤り／架空の補足"), view["receipts"][0]["reasons"].rows.map { it.text("reason") })
        // 会計を直すと、計算し直される
        val patient = view["receipts"][0]["patient"].text("patientNumber")
        val id = clerk.query("receipts", "claimMonth" to "2026-07", select = RECEIPTS)["receipts"].rows.single { it["patient"].text("patientNumber") == patient }["receipt"]["patientId"].asLong()
        confirm(visit(id, "2026-06-20"))
        assertEquals<List<Pair<String?, String?>>>(listOf("P1" to "修正済", "P2" to "未修正"), fix(view, 1).states())
        val output = reclaim(view)
        assertEquals("作成済" to 1, output.status() to output["file"]["receiptCount"].asInt())
        val records = records(output)
        assertEquals("202608", records.of("IR").single()[7])
        assertEquals(listOf("P1"), records.of("RE").map { it[13] })
        // 初診 100 点と、足した再診 50 点
        assertEquals("150", records.of("HO").single()[5])
        at("2026-08-03T10:00")
        assertEquals("提出済", submit(output.fileId()).status())
        assertContains(clerk.query("returnFile", "id" to view.fileId(), select = RETURNS)["file"].text("submittedAt")!!, "2026-08-03T10:00")
        assertEquals("受理", result(output.fileId()).status())
        assertEquals<List<Pair<String?, String?>>>(listOf("P1" to "再請求済", "P2" to "未修正"), clerk.query("returnFile", "id" to view.fileId(), select = RETURNS).states())
    }

    @Test
    fun `UC-071 再請求では、検索番号と履歴をそのまま残し、返戻の理由は書かない`(): Unit = with(ClaimScene(this)) {
        settled()
        val original = download(giveBack(accepted().fileId(), 1 to listOf(reason()))).toString(Charset.forName("Shift_JIS")).removeSuffix("\r\n\u001A").split("\r\n")
        val view = import(text(*original.toTypedArray()))
        fix(view, 1)
        val lines = content(reclaim(view)).split("\r\n")
        assertEquals(original.filter { it.first().isDigit() }, lines.filter { it.first().isDigit() })
        assertEquals(original.single { it.startsWith("RE,") }.split(",")[18], lines.single { it.startsWith("RE,") }.split(",")[18])
        assertTrue(lines.none { it.startsWith("HR,") })
        assertTrue(lines.any { it.startsWith("8,") && ",HR," in it })
    }

    @Test
    fun `UC-071 記録条件仕様の形の返戻ファイルを読み、元のレセプトが見つからなくても理由を示す`(): Unit = with(ClaimScene(this)) {
        val view = import(
            text(
                "HI,2,202607,13,1,9999999,,00",
                "RE,1,1111,202605,架空　不明,1,19500101,,20260501,,,,,X1,,,,,20260700000000000001,,,,,,,,,,,,,,,,,,,",
                "HO,99999997,,1,5,1000,,,,,,,,,", "SY,2,20260501,1,,,,", "HR,202607,4,,S1018,資格喪失後の受診,,,,20260700000000000001,,,,", "2,1,0,MN,1234567890,架空の所在地,,,,",
                "HG,1,1000,99",
            ),
        )
        assertEquals<List<String?>>(listOf("再審査（SAH）", "国民健康保険", "2026-05"), listOf("kind", "payer", "treatmentMonth").map { view["file"].text(it) })
        val row = view["receipts"].single()
        assertEquals<List<String?>>(listOf("架空　不明", "入院", "未修正"), listOf("patientName", "scope", "state").map { row.text(it) })
        assertTrue(row["receipt"].isNull)
        assertEquals("資格喪失後の受診", row["reasons"][0].text("reason"))
    }

    @Test
    fun `UC-071 A1 同じ患者が重複していれば取り込まず、患者と原因を一覧にする`(): Unit = with(ClaimScene(this)) {
        fun receipt(number: Int, patient: String) = arrayOf("RE,$number,1112,202606,架空　重複,1,19500101,,,,,,,$patient,,,,,,,,", "HO,99999997,,1,1,100,,,,,,,,,", "HR,202607,1,,S1011,記号・番号の誤り,,,,,,,,")
        val refusal = refusedImport(text("HI,1,202607,13,1,9999999,,00", *receipt(1, "A1"), *receipt(2, "A1"), *receipt(3, "B1"), *receipt(4, "B1"), *receipt(5, "C1"), "HG,5,500,99"))
        assertEquals(2, refusal.reasons.size)
        assertContains(refusal.reasons[0], "患者番号 A1：同じ患者のレセプトが 2 件")
        assertContains(refusal.reasons[1], "患者番号 B1")
        assertTrue(clerk.query("returnFiles", "from" to "2026-07", "to" to "2026-07", select = RETURNS).rows.none())
    }

    @Test
    fun `UC-071 A2 同じファイルは、アップロード済みであることを示す`(): Unit = with(ClaimScene(this)) {
        settled()
        val content = download(giveBack(accepted().fileId(), 1 to listOf(reason())))
        import(content)
        assertContains(refusedImport(content).reasons.single(), "2026-07-06 10:00 にアップロード済み")
        assertEquals(1, clerk.query("returnFiles", "from" to "2026-07", "to" to "2026-07", select = RETURNS).rows.count())
    }

    @Test
    fun `UC-071 A3 審査支払機関が変わったレセプトは再請求に入れず、月遅れで新しく請求する`(): Unit = with(ClaimScene(this)) {
        val patient = settled()
        val view = import(download(giveBack(accepted().fileId(), 1 to listOf(reason(text = "資格喪失後の受診")))))
        val insurance = clerk.query("patientInsurances", "patientId" to patient, select = "healthInsurances { insurance { id } }")["healthInsurances"][0]["insurance"].recordId
        clerk.mutate("updateHealthInsurance", "id" to insurance, "input" to clinic.insuranceInput(3, "insuranceSystem" to "国保"), select = "insurance { id }")
        drainQueue()
        fix(view, 1)
        val output = reclaim(view)
        assertEquals("失敗", output.status())
        assertContains(output["problems"][0]["error"].text("message")!!, "審査支払機関が変わっています")
        val receipt = view["receipts"][0]["receipt"].recordId
        clerk.mutate("releaseReceipt", "id" to receipt, "claimMonth" to "2026-08", "insuranceConfirmed" to true, select = "claimMonth")
        assertEquals<List<Pair<String?, String?>>>(listOf("P1" to "月遅れ請求"), clerk.query("returnFile", "id" to view.fileId(), select = RETURNS).states())
        assertRule("BR-209", clerk.refused("createReclaimFile", "returnFileId" to view.fileId(), "claimMonth" to "2026-08", select = CLAIM_FILE))
        val new = make("国民健康保険", "2026-08")
        assertEquals("作成済", new.status())
        // 新しい請求なので、検索番号と履歴は書かない
        assertEquals("", records(new).of("RE").single()[18])
        assertTrue(content(new).split("\r\n").none { it.first().isDigit() })
    }

    @Test
    fun `BR-207 返戻ファイルをダウンロードできるのは、3 か月以内だけ`(): Unit = with(ClaimScene(this)) {
        settled()
        val offer = giveBack(accepted().fileId(), 1 to listOf(reason()))
        at("2026-10-06T23:00")
        assertEquals(1, clerk.query("availableReturnFiles", select = OFFER).rows.count())
        assertTrue(download(offer).isNotEmpty())
        at("2026-10-07T00:00")
        assertTrue(clerk.query("availableReturnFiles", select = OFFER).rows.none())
        assertRule("BR-207", clerk.refused("downloadReturnFile", "id" to offer.recordId, select = "storageKey"))
    }

    @Test
    fun `BR-208 再審査の返戻は SAH とする`(): Unit = with(ClaimScene(this)) {
        settled()
        val offer = giveBack(accepted().fileId(), 1 to listOf(reason(category = 4)))
        assertEquals("RECEIPTC.SAH", offer.text("fileName"))
        assertEquals("再審査（SAH）", import(download(offer))["file"].text("kind"))
    }

    @Test
    fun `BR-209 すべての理由が修正済の患者だけを出力し、残りは未修正のまま次に出力できる`(): Unit = with(ClaimScene(this)) {
        val view = returned()
        assertRule("BR-209", clerk.refused("createReclaimFile", "returnFileId" to view.fileId(), "claimMonth" to "2026-08", select = CLAIM_FILE))
        // 二つの理由のうち、一つだけを直した
        clerk.mutate("markReturnReason", "id" to view["receipts"][0]["reasons"][0].recordId, select = RETURNS)
        fix(view, 2)
        val first = reclaim(view)
        assertEquals(listOf("P2"), records(first).of("RE").map { it[13] })
        at("2026-08-03T10:00")
        submit(first.fileId())
        result(first.fileId())
        fix(view, 1)
        assertEquals(listOf("P1"), records(reclaim(view, "2026-08")).of("RE").map { it[13] })
    }

    @Test
    fun `UC-071 返戻されたレセプトは、直すまでほかの請求ファイルに入らない`(): Unit = with(ClaimScene(this)) {
        val view = returned()
        assertEquals("失敗", make(month = "2026-07").status())
        fix(view, 1)
        reclaim(view)
        assertEquals("失敗", make(month = "2026-08").status())
        // 印を外すと、出力したファイルは提出できない
        val output = reclaim(fix(view, 2))
        assertEquals(2, output["file"]["receiptCount"].asInt())
        assertEquals<List<Pair<String?, String?>>>(listOf("P1" to "修正済", "P2" to "未修正"), fix(view, 2, isFixed = false).states())
        at("2026-08-03T10:00")
        assertContains(clerk.refused("submitClaimFile", "id" to output.fileId(), select = CLAIM_FILE).reasons.single(), "作り直して")
    }

    @Test
    fun `BR-210 画像の資料は、紙で郵送することを示す`(): Unit = with(ClaimScene(this)) {
        assertContains(returned().text("notice")!!, "紙で郵送")
    }

    @Test
    fun `UC-071 形式の違うファイルと、ほかの医療機関あてのファイルは取り込まない`(): Unit = with(ClaimScene(this)) {
        val receipt = arrayOf("RE,1,1112,202606,架空　一人,1,19500101,,,,,,,A1,,,,,,,,", "HO,99999997,,1,1,100,,,,,,,,,", "HR,202607,1,,S1011,記号・番号の誤り,,,,,,,,")
        assertContains(refusedImport("架空の文書".toByteArray()).reasons.single(), "形式が正しくありません")
        assertContains(refusedImport(text("HI,1,202607,13,1,9999999,,00", *receipt, "HG,2,200,99")).reasons.single(), "件数")
        assertContains(refusedImport(text("HI,1,202607,13,1,8888888,,00", *receipt, "HG,1,100,99")).reasons.single(), "ほかの医療機関")
        assertNull(import(text("HI,1,202607,13,1,9999999,,00", *receipt, "HG,1,100,99"))["file"].text("submittedAt"))
    }

    @Test
    fun `NFR-011 UC-071 ほかの医療機関の返戻は、見えず、直せず、出力もできない`(): Unit = with(ClaimScene(this)) {
        val view = returned()
        val stranger = clinic("架空の別の病院").admin
        assertTrue(stranger.query("returnFiles", "from" to "2026-07", "to" to "2026-07", select = RETURNS).rows.none())
        assertTrue(stranger.query("availableReturnFiles", select = OFFER).rows.none())
        assertEquals("NOT_FOUND", stranger.refusedQuery("returnFile", "id" to view.fileId(), select = RETURNS).code)
        assertEquals("NOT_FOUND", stranger.refused("markReturnReason", "id" to view["receipts"][0]["reasons"][0].recordId, select = RETURNS).code)
        assertEquals("NOT_FOUND", stranger.refused("createReclaimFile", "returnFileId" to view.fileId(), "claimMonth" to "2026-08", select = CLAIM_FILE).code)
    }
}
