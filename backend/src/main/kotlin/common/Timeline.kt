package com.sunlightjetrans.kurasecon.medi.common

import java.time.LocalDate

/**
 * 有効期間ごとに保存するマスターの更新。古い内容は上書きせず、適用開始日の前日で終える（NFR-035、NFR-036）。
 */
class Timeline<R : Any, K : Any>(
    private val table: RecordTable<R>,
    private val key: (R) -> K,
    private val period: (R) -> Period,
    private val withPeriod: (R, Period) -> R,
    private val withId: (R, Long) -> R,
) {
    data class Change<R : Any>(val before: R?, val after: R?)

    private fun content(record: R) = withId(withPeriod(record, Period(null, null)), 0)

    /** 適用開始日より前から有効で、適用開始日にも有効な内容 */
    fun currentOn(existing: List<R>, date: LocalDate): Map<K, R> = existing.filter { date in period(it) }.associateBy(key)

    /** 前の内容との違い。同じ内容の行は含めない。existing は、適用開始日の前日か、それより後に有効な行 */
    fun changes(existing: List<R>, incoming: List<R>, from: LocalDate): List<Change<R>> {
        val before = currentOn(existing.filter { (period(it).from ?: LocalDate.MIN) < from }, from.minusDays(1))
        return incoming.mapNotNull { row ->
            val old = before[key(row)]
            if (old != null && content(old) == content(row)) null else Change(old, row)
        }
    }

    /**
     * 適用開始日から新しい内容を使う。同じ開始日の行があれば、まだ使われていない訂正として置き換える。
     * 内容が前と同じ行は、そのまま続ける。
     */
    fun replace(existing: List<R>, incoming: List<R>, from: LocalDate) {
        val byKey = existing.groupBy(key)
        val added = mutableListOf<R>()
        for (row in incoming) {
            val sameKey = byKey[key(row)].orEmpty()
            val sameStart = sameKey.firstOrNull { period(it).from == from }
            val old = sameKey.firstOrNull { (period(it).from ?: LocalDate.MIN) < from && (period(it).to == null || period(it).to!! >= from) }
            when {
                sameStart != null -> table.overwrite(withId(row, table.idOf(sameStart)))
                old != null && content(old) == content(row) && period(row).to == null -> Unit
                else -> {
                    if (old != null) table.overwrite(withPeriod(old, Period(period(old).from, from.minusDays(1))))
                    added += row
                }
            }
        }
        table.addAll(added)
    }

    /** 適用開始日の前日で終える */
    fun end(records: List<R>, from: LocalDate) =
        records.forEach { table.overwrite(withPeriod(it, Period(period(it).from, from.minusDays(1)))) }

    /** 適用開始日より後に始まる行があると、期間が重なる */
    fun overlapping(existing: List<R>, incoming: List<R>, from: LocalDate): Set<K> {
        val keys = incoming.map(key).toSet()
        return existing.filter { key(it) in keys && (period(it).from ?: LocalDate.MIN) > from }.map(key).toSet()
    }
}

fun <T, K> List<T>.duplicatesBy(key: (T) -> K): Set<K> = groupingBy(key).eachCount().filterValues { it > 1 }.keys
