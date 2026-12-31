package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.reject
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

/** 通知の中の 1 行 */
class NoticeRow(
    val patientNumber: String?, val patientName: String, val treatmentMonth: YearMonth, val scope: ReceiptScope, val insurerNumber: String?, val itemCode: String?, val itemName: String?, val pointDifference: Int,
    val reasonCode: String?, val reason: String?, val newInsurerNumber: String?, val newSymbol: String?, val newNumber: String?, val insurerChangedOn: LocalDate?,
)

class NoticeContent(val kind: ReviewNoticeKind, val claimMonth: YearMonth, val payer: ReviewNoticePayer, val institutionCode: String, val paidAmount: BigDecimal?, val rows: List<NoticeRow>)

/**
 * 架空の通知ファイルの形。審査支払機関の本物の形は公表資料で確かめられなかったので、シミュレーターと取り込みのために決めた。
 * Shift_JIS の CSV で、KH（見出し）、KD（1 行に 1 件）、KE（件数）の順に並べる。
 */
object KakuuNoticeFormat {
    private const val FIELDS = 15
    private const val MAX_POINTS = 99_999_999

    fun write(content: NoticeContent): ByteArray {
        fun line(vararg fields: Any?) = fields.joinToString(",") { it?.toString()?.replace(',', '，')?.lines()?.joinToString(" ").orEmpty() }
        val header = line("KH", content.kind.name, content.claimMonth, content.payer.name, content.institutionCode, content.paidAmount?.toPlainString())
        val rows = content.rows.map {
            line(
                "KD", it.patientNumber, it.patientName, it.treatmentMonth, it.scope.name, it.insurerNumber, it.itemCode, it.itemName, it.pointDifference, it.reasonCode, it.reason, it.newInsurerNumber, it.newSymbol, it.newNumber,
                it.insurerChangedOn,
            )
        }
        return (listOf(header) + rows + line("KE", content.rows.size)).joinToString("") { "$it\r\n" }.toByteArray(UkeText.CHARSET)
    }

    private fun malformed(what: String): Nothing = reject("通知のファイルの形式が正しくありません（$what）")
    private fun <T> read(what: String, block: () -> T): T = runCatching(block).getOrElse { malformed(what) }

    fun parse(bytes: ByteArray): NoticeContent {
        val lines = bytes.toString(UkeText.CHARSET).trimEnd().split("\r\n").map { line -> line.split(",").map { it.trim() } }
        val header = lines.first()
        if (header.size != 6 || header[0] != "KH") malformed("見出し")
        if (lines.size < 2 || lines.last() != listOf("KE", "${lines.size - 2}")) malformed("件数")
        val rows = lines.drop(1).dropLast(1).mapIndexed { i, fields ->
            if (fields.size != FIELDS || fields[0] != "KD") malformed("${i + 1} 件目")
            fun text(at: Int, max: Int) = fields[at].ifEmpty { null }?.also { if (it.length > max) malformed("${i + 1} 件目") }
            read("${i + 1} 件目") {
                NoticeRow(
                    text(1, 20), text(2, 100)!!, YearMonth.parse(fields[3]), ReceiptScope.valueOf(fields[4]), text(5, 8), text(6, 20), text(7, 200), fields[8].toInt().also { require(it in -MAX_POINTS..MAX_POINTS) },
                    text(9, 5), text(10, 500), text(11, 8), text(12, 50), text(13, 50), text(14, 10)?.let(LocalDate::parse),
                )
            }
        }
        return read("見出し") { NoticeContent(ReviewNoticeKind.valueOf(header[1]), YearMonth.parse(header[2]), ReviewNoticePayer.valueOf(header[3]), header[4], header[5].ifEmpty { null }?.toBigDecimal(), rows) }
    }
}
