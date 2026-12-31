package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.reject
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/** 返戻ファイルの中の 1 件のレセプト */
class ReturnedClaim(val records: List<List<String>>, val reasons: List<Reason>, val history: List<String>) {
    /** 返戻理由レコード（HR） */
    class Reason(val category: Char, val code: String?, val text: String)

    private val common = records.first()
    private fun field(record: List<String>?, position: Int) = record?.getOrNull(position - 1)?.trim()?.ifEmpty { null }
    private val payer = records.firstOrNull { it[0] == "HO" }

    val number: Int = field(common, 2)?.toIntOrNull()?.takeIf { it > 0 } ?: malformed()

    /** 別表 5。最後の桁が奇数なら入院 */
    val scope: ReceiptScope = field(common, 3)?.toIntOrNull()?.let { if (it % 2 == 1) ReceiptScope.入院 else ReceiptScope.外来 } ?: malformed()
    val treatmentMonth: YearMonth = ReturnFileFormat.monthOf(field(common, 4))
    val patientName: String = field(common, 5) ?: malformed()
    val birthDate: String? = field(common, 7)
    val patientNumber: String? = field(common, 14)
    val searchNumber: String? = field(common, 19)
    val insurerNumber: String? = field(payer, 2)
    val points: Int? = field(payer ?: records.firstOrNull { it[0] == "KO" }, 6)?.toIntOrNull()
    val origin get() = ReturnedOrigin(searchNumber, history)

    private fun malformed(): Nothing = ReturnFileFormat.malformed("レセプト共通レコード")
}

class ReturnFileContent(val payer: ReturnFilePayer, val processedMonth: YearMonth, val institutionCode: String, val kind: ReturnFileKind, val claims: List<ReturnedClaim>)

/**
 * 返戻ファイルを読む。オンラインによる一次請求返戻ファイル及び再審査等返戻ファイル並びに再請求ファイルに係る
 * 記録条件仕様（医科用、令和 8 年 6 月版）による。
 */
object ReturnFileFormat {
    private val MONTH = DateTimeFormatter.ofPattern("yyyyMM")
    fun malformed(what: String): Nothing = reject("返戻ファイルの形式が正しくありません（$what）")
    fun monthOf(text: String?): YearMonth = text?.let { runCatching { YearMonth.parse(it, MONTH) }.getOrNull() } ?: malformed("年月")

    fun parse(bytes: ByteArray): ReturnFileContent {
        val text = bytes.toString(UkeText.CHARSET)
        // 履歴をそのまま書き写すので、元に戻せない文字があれば取り込まない
        if (!text.toByteArray(UkeText.CHARSET).contentEquals(bytes)) malformed("文字コード")
        val lines = text.removeSuffix("\u001A").split("\r\n").dropLastWhile { it.isEmpty() }
        val first = lines.firstOrNull()?.split(",")
        val last = lines.lastOrNull()?.split(",")
        if (first == null || first[0] != "HI" || first.size < 6) malformed("返戻医療機関レコード")
        if (last == null || last[0] != "HG") malformed("返戻合計レコード")
        val claims = claimsOf(lines.subList(1, lines.lastIndex))
        if (claims.isEmpty() || last.getOrNull(1) != "${claims.size}") malformed("レセプトの件数")
        val payer = when (first[1]) {
            "1" -> ReturnFilePayer.社会保険
            "2" -> ReturnFilePayer.国民健康保険
            else -> malformed("審査支払機関")
        }
        return ReturnFileContent(payer, monthOf(first[2]), first[3] + first[4] + first[5], kindOf(claims), claims)
    }

    /** BR-208。別表 5 返戻区分：1～3 は原審査、4～9 は再審査等 */
    private fun kindOf(claims: List<ReturnedClaim>): ReturnFileKind =
        claims.flatMap { it.reasons }.map {
            when (it.category) {
                in '1'..'3' -> ReturnFileKind.`原審査（HEN）`
                in '4'..'9' -> ReturnFileKind.`再審査（SAH）`
                else -> malformed("返戻区分")
            }
        }.distinct().singleOrNull() ?: malformed("原審査と再審査の返戻が混ざっています")

    private fun claimsOf(lines: List<String>): List<ReturnedClaim> {
        val starts = lines.indices.filter { lines[it].startsWith("RE,") }
        if (starts.firstOrNull() != 0) malformed("レセプト共通レコード")
        return starts.mapIndexed { i, start ->
            // 先頭が数字のレコードは、履歴管理ブロック
            val (history, own) = lines.subList(start, starts.getOrElse(i + 1) { lines.size }).partition { it.firstOrNull() in '0'..'9' }
            val (reasons, records) = own.map { it.split(",") }.partition { it[0] == "HR" }
            if (reasons.isEmpty()) malformed("返戻理由レコード")
            ReturnedClaim(records, reasons.map(::reasonOf), history)
        }
    }

    /** 理由と補足事項をつなぐ */
    private fun reasonOf(record: List<String>) = ReturnedClaim.Reason(
        record.getOrNull(2)?.singleOrNull() ?: malformed("返戻区分"), record.getOrNull(4)?.ifEmpty { null },
        listOfNotNull(record.getOrNull(5), record.getOrNull(6)).filter { it.isNotBlank() }.joinToString("／").ifEmpty { malformed("返戻理由") },
    )

    private operator fun CharRange.contains(char: Char?) = char != null && char in first..last
}
