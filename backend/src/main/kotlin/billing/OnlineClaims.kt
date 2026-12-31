package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.FileStorage
import com.sunlightjetrans.kurasecon.medi.common.get
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.notFound
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.karte.CheckDigit
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

@GraphQLDescription("審査支払機関に置いてある返戻ファイル")
data class ReturnFileOffer(
    val id: Long, val fileName: String, val kind: ReturnFileKind, val payer: ReturnFilePayer, val processedOn: LocalDate,
    @GraphQLDescription("この日までダウンロードできる（BR-207）") val downloadableUntil: LocalDate,
)

/** オンライン請求システム（審査支払機関）。ファイルを受け取り、受理のときの検査の結果と、返戻ファイルを返す */
interface OnlineClaims {
    /** 検査で見つかったエラー。なければ受理される */
    fun examine(file: ByteArray): List<String>

    /** 医療機関に返戻されたファイル */
    fun returnFiles(): List<ReturnFileOffer>

    /** 期限を過ぎたものは断る（BR-207） */
    fun download(returnFileId: Long): ByteArray

    /** 増減点連絡書などの通知（UC-073） */
    fun notices(): List<ReviewNoticeOffer>
    fun downloadNotice(id: Long): ByteArray
}

/** 本物には接続せず、ファイルの形式だけを検査する（C-003） */
class SimulatedOnlineClaims : OnlineClaims {
    private class Returned(val offer: ReturnFileOffer, val content: ByteArray)

    private val ids = AtomicLong()
    private val returned = ConcurrentHashMap<Long, List<Returned>>()
    private class Notice(val offer: ReviewNoticeOffer, val content: ByteArray)

    private val notices = ConcurrentHashMap<Long, List<Notice>>()

    /** 差し戻す理由。なければ、ファイルの内容だけで決める */
    private val rejections = ConcurrentHashMap<Long, String>()

    fun setRejection(reason: String?) {
        if (reason == null) rejections.remove(institutionId()) else rejections[institutionId()] = reason
    }

    fun rejection(): String? = rejections[institutionId()]

    fun reset() {
        rejections.clear()
        returned.clear()
        notices.clear()
    }

    override fun notices(): List<ReviewNoticeOffer> = notices[institutionId()].orEmpty().map { it.offer }
    override fun downloadNotice(id: Long): ByteArray = (notices[institutionId()].orEmpty().find { it.offer.id == id } ?: notFound("通知")).content

    /** 受け取った請求ファイルのレセプトについて、通知を出す */
    fun issue(claimFile: ByteArray, claimMonth: YearMonth, kind: ReviewNoticeKind, paidAmount: BigDecimal?, changes: List<SimulatedReviewInput>): ReviewNoticeOffer {
        val records = claimFile.toString(UkeText.CHARSET).removeSuffix("\u001A").trimEnd().split("\r\n").map { it.split(",") }
        val institution = records.first()
        val receipts = receiptsOf(records)
        val rows = changes.map { change ->
            val receipt = receipts.getOrNull(change.receiptNumber - 1) ?: notFound("レセプト")
            val common = receipt.first()
            NoticeRow(
                common[13].takeUnless { change.hidesPatientNumber || it.isEmpty() }, common[4], ReturnFileFormat.monthOf(common[3]), if (common[2].toInt() % 2 == 1) ReceiptScope.入院 else ReceiptScope.外来,
                receipt.firstOrNull { it[0] == "HO" }?.get(1)?.trim(), change.itemCode, change.itemName, change.pointDifference, change.reasonCode, change.reason, change.newInsurerNumber, change.newSymbol, change.newNumber, change.insurerChangedOn,
            )
        }
        val payer = if (institution[1] == "1") ReviewNoticePayer.社会保険 else ReviewNoticePayer.国民健康保険
        val content = KakuuNoticeFormat.write(NoticeContent(kind, claimMonth, payer, institution[2] + institution[3] + institution[4], paidAmount, rows))
        val offer = ReviewNoticeOffer(ids.incrementAndGet(), "KAKUU_NOTICE_$claimMonth.csv", kind, "$claimMonth", payer)
        notices.merge(institutionId(), listOf(Notice(offer, content))) { before, new -> before + new }
        return offer
    }

    override fun returnFiles(): List<ReturnFileOffer> = returned[institutionId()].orEmpty().map { it.offer }

    override fun download(returnFileId: Long): ByteArray {
        val file = returned[institutionId()].orEmpty().find { it.offer.id == returnFileId } ?: notFound("返戻ファイル")
        if (AppClock.today() > file.offer.downloadableUntil) reject("返戻ファイルをダウンロードできるのは、3 か月以内だけです", "BR-207")
        return file.content
    }

    /** 受け取った請求ファイルから、選んだレセプトを返戻する */
    fun giveBack(claimFile: ByteArray, claims: List<SimulatedReturnInput>): ReturnFileOffer {
        val today = AppClock.today()
        val lines = claimFile.toString(UkeText.CHARSET).removeSuffix("\u001A").trimEnd().split("\r\n")
        val institution = lines.first().split(",")
        val receipts = lines.drop(1).dropLast(1).fold(mutableListOf<MutableList<String>>()) { all, line ->
            if (line.startsWith("RE,")) all += mutableListOf(line) else all.last() += line
            all
        }
        val month = today.format(MONTH)
        val chosen = claims.mapIndexed { i, claim ->
            val lines = receipts.getOrNull(claim.receiptNumber - 1) ?: notFound("レセプト")
            // 1 桁の履歴の番号と合わせて、17～30 桁の数字にする
            val search = "$month%014d".format(ids.incrementAndGet())
            val (old, own) = lines.partition { it.first().isDigit() }
            val data = own.map { line ->
                if (!line.startsWith("RE,")) return@map line
                line.split(",").toMutableList().also {
                    it[1] = "${i + 1}"
                    it[18] = search
                }.joinToString(",")
            }
            val reasons = claim.reasons.map { "HR,$month,${it.category},,${it.code},${UkeText.wide(it.text)},${UkeText.wide(it.supplement.orEmpty())},,,$search,,,," }
            data + reasons + old + (data + reasons + "RC,$search").mapIndexed { row, line -> "8,${old.size + row + 1},0,$line" }
        }
        val points = chosen.sumOf { claim -> claim.first { it.startsWith("HO,") || it.startsWith("KO,") }.split(",")[5].toLong() }
        val header = listOf("HI", institution[1], month, institution[2], institution[3], institution[4], "", "00").joinToString(",")
        val content = (listOf(header) + chosen.flatten() + "HG,${chosen.size},$points,99").joinToString("") { "$it\r\n" } + "\u001A"
        val bytes = content.toByteArray(UkeText.CHARSET)
        val parsed = ReturnFileFormat.parse(bytes)
        val offer = ReturnFileOffer(ids.incrementAndGet(), if (parsed.kind == ReturnFileKind.`原審査（HEN）`) "RECEIPTC.HEN" else "RECEIPTC.SAH", parsed.kind, parsed.payer, today, today.plusMonths(3))
        returned.merge(institutionId(), listOf(Returned(offer, bytes))) { before, new -> before + new }
        return offer
    }

    private companion object {
        val MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMM")
    }

    override fun examine(file: ByteArray): List<String> = listOfNotNull(rejection()) + errorsIn(file)

    private fun errorsIn(file: ByteArray): List<String> {
        val text = file.toString(UkeText.CHARSET)
        if (!text.endsWith("\r\n\u001A")) return listOf("ファイルの終わりの記号がありません")
        val records = text.removeSuffix("\r\n\u001A").split("\r\n").map { it.split(",") }
        if (records.first()[0] == "IR" && records.last()[0] == "RS") return examineAccident(records)
        if (records.first()[0] != "IR" || records.last()[0] != "GO") return listOf("医療機関情報または診療報酬請求書のレコードがありません")
        val receipts = receiptsOf(records)
        val total = receipts.sumOf { receipt -> (receipt.firstOrNull { it[0] == "HO" } ?: receipt.firstOrNull { it[0] == "KO" })?.get(5)?.toLongOrNull() ?: 0L }
        return receipts.flatMap { receipt -> errorsOf(receipt).map { "レセプト番号 ${receipt.first()[1]}：$it" } } + listOfNotNull(
            "レセプトがありません".takeIf { receipts.isEmpty() },
            "請求書の件数または点数が、レセプトの合計と合いません".takeIf { records.last()[1] != "${receipts.size}" || records.last()[2] != "$total" },
        )
    }

    private fun receiptsOf(records: List<List<String>>) = records.drop(1).dropLast(1).fold(mutableListOf<MutableList<List<String>>>()) { all, record ->
        if (record[0] == "RE") all += mutableListOf(record) else all.lastOrNull()?.add(record)
        all
    }

    /** 労災の請求ファイル（UC-072） */
    private fun examineAccident(records: List<List<String>>): List<String> {
        val receipts = receiptsOf(records)
        val total = receipts.sumOf { receipt -> receipt.firstOrNull { it[0] == "RR" }?.lastOrNull()?.toLongOrNull() ?: 0L }
        return receipts.flatMap { receipt ->
            fun lacks(vararg kinds: String) = receipt.none { it[0] in kinds }
            listOfNotNull(
                "労災のレコードがありません".takeIf { lacks("RR") }, "傷病名がありません".takeIf { lacks("SY") }, "診療行為、医薬品、特定器材のどれもありません".takeIf { lacks("RI", "IY", "TO") },
            ).map { "レセプト番号 ${receipt.first()[1]}：$it" }
        } + listOfNotNull(
            "レセプトがありません".takeIf { receipts.isEmpty() },
            "請求書の枚数または請求金額が、レセプトの合計と合いません".takeIf { records.last()[11] != "${receipts.size}" || records.last()[10] != "$total" },
        )
    }

    private fun errorsOf(receipt: List<List<String>>): List<String> {
        fun all(kind: String) = receipt.filter { it[0] == kind }
        return listOfNotNull(
            "保険者または公費のレコードがありません".takeIf { all("HO").isEmpty() && all("KO").isEmpty() },
            "傷病名がありません".takeIf { all("SY").isEmpty() },
            "診療行為、医薬品、特定器材のどれもありません".takeIf { listOf("SI", "IY", "TO").all { all(it).isEmpty() } },
            "保険者番号の検証番号が合いません".takeIf { all("HO").any { !CheckDigit.isValid(it[1].trim()) } },
            "公費の負担者番号の検証番号が合いません".takeIf { all("KO").any { !CheckDigit.isValid(it[1].trim()) } },
        )
    }
}

data class SimulatedReturnReasonInput(
    @GraphQLDescription("返戻区分。1～3 は原審査、4～9 は再審査") val category: Int, @GraphQLDescription("返戻事由コード") val code: String, val text: String, val supplement: String? = null,
)

data class SimulatedReturnInput(val receiptNumber: Int, val reasons: List<SimulatedReturnReasonInput>)

data class SimulatedReviewInput(
    val receiptNumber: Int, val pointDifference: Int = 0,
    @GraphQLDescription("診療行為、医薬品、特定器材のコード") val itemCode: String? = null, val itemName: String? = null,
    val reasonCode: String? = null, val reason: String? = null,
    val newInsurerNumber: String? = null, val newSymbol: String? = null, val newNumber: String? = null, val insurerChangedOn: LocalDate? = null,
    @GraphQLDescription("患者番号を書かずに、元のレセプトが見つからない場面を再現する") val hidesPatientNumber: Boolean = false,
)

private const val MAX_REASON = 200

class OnlineClaimsSimulatorMutation(private val simulator: SimulatedOnlineClaims, private val storage: FileStorage, private val status: SimulatorStatuses) : Mutation {
    @GraphQLDescription("シミュレーター：受理の検査で、請求ファイルを差し戻す。理由を省くまで、確認したファイルをすべて差し戻す")
    fun setSimulatedClaimRejection(reason: String? = null): SimulatorStatus {
        if (reason != null && (reason.isBlank() || reason.length > MAX_REASON)) reject("差し戻す理由を、$MAX_REASON 字までで入力してください")
        simulator.setRejection(reason?.trim())
        return status.now()
    }

    @GraphQLDescription("シミュレーター：審査支払機関が、受理したファイルについて、増減点連絡書などの通知を出す。ファイルは架空の形")
    fun issueSimulatedNotice(claimFileId: Long, kind: ReviewNoticeKind, changes: List<SimulatedReviewInput> = emptyList(), paidAmount: BigDecimal? = null): ReviewNoticeOffer {
        val file = UkeFileTable.get(claimFileId)
        if (file.status != UkeFileStatus.受理) reject("受理したファイルではありません")
        if (file.payer == UkeFilePayer.労災) reject("労災の通知は作れません")
        return simulator.issue(storage.open(storage.get(file.storageKey!!)).use { it.readBytes() }, YearMonth.parse(file.claimMonth), kind, paidAmount, changes)
    }

    @GraphQLDescription("シミュレーター：審査支払機関が、受理したファイルの中のレセプトを返戻する")
    fun returnSimulatedReceipts(claimFileId: Long, claims: List<SimulatedReturnInput>): ReturnFileOffer {
        val file = UkeFileTable.get(claimFileId)
        if (file.status != UkeFileStatus.受理) reject("受理したファイルではありません")
        if (file.payer == UkeFilePayer.労災) reject("労災の返戻ファイルは作れません")
        return simulator.giveBack(storage.open(storage.get(file.storageKey!!)).use { it.readBytes() }, claims)
    }
}
