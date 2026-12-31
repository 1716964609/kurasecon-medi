package com.sunlightjetrans.kurasecon.medi.common

import java.time.LocalDate
import org.jetbrains.exposed.v1.core.Column
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq

/**
 * 有効期間のある院内マスター。内容を変えるときは上書きせず、適用日から新しい 1 件を作る。
 * 過去の記録は古い 1 件を指し続けるので、当時の内容を表示する（BR-018、NFR-035）。
 */
class VersionedMaster<R : Any>(
    private val table: RecordTable<R>,
    private val name: (R) -> String,
    private val period: (R) -> Period,
    private val withPeriod: (R, Period) -> R,
    /** 期間の重なりを調べる単位。ふつうは名称 */
    private val key: (R) -> Any? = name,
    private val check: Problems.(R) -> Unit = {},
) {
    @Suppress("UNCHECKED_CAST")
    private fun <T> column(columnName: String) = table.columns.first { it.name == columnName } as Column<T>
    private val validFrom = column<LocalDate?>("valid_from")
    private val validTo = column<LocalDate?>("valid_to")
    private val nameColumn = column<String>("name")

    /** その日に使える内容 */
    fun usableOn(date: LocalDate, where: () -> Op<Boolean> = { Op.TRUE }): List<R> = table.list { isValidOn(validFrom, validTo, date) and where() }

    /** [date] がなければ今日。[includesAll] なら、終わったものと、これから始まるものも含める */
    fun list(date: LocalDate?, includesAll: Boolean): List<R> = if (includesAll) table.listAll() else usableOn(date ?: AppClock.today())

    fun requireUsable(id: Long, date: LocalDate): R =
        table.get(id).also { if (date !in period(it)) reject("${table.recordLabel}「${name(it)}」は、$date には使えません") }

    fun register(record: R): R {
        val label = table.recordLabel
        validate {
            check(name(record).isNotBlank()) { "${label}の名称を入力してください" }
            check(period(record).isOrdered) { "終了日が開始日より前です" }
            check(table.list { nameColumn eq name(record) }.none { key(it) == key(record) && period(it).overlaps(period(record)) }) {
                "同じ名称の${label}と期間が重なります"
            }
            check(record)
        }
        return table.add(record)
    }

    /** 適用日から新しい内容を使う。元の内容は前日で終わる */
    fun change(id: Long, effectiveFrom: LocalDate, record: R): R {
        val old = table.lock(id)
        val (from, to) = period(old)
        if (from != null && effectiveFrom <= from) reject("適用日は、いまの内容の開始日より後にしてください", "BR-018")
        if (to != null && effectiveFrom > to) reject("この内容は、$to で終わっています")
        table.save(withPeriod(old, Period(from, effectiveFrom.minusDays(1))))
        return register(withPeriod(record, Period(effectiveFrom, period(record).to)))
    }

    /** 使用を終える。終了日までは使える */
    fun end(id: Long, lastDay: LocalDate): R {
        val old = table.lock(id)
        val from = period(old).from
        if (from != null && lastDay < from) reject("終了日が開始日より前です")
        return table.save(withPeriod(old, Period(from, lastDay)))
    }
}
