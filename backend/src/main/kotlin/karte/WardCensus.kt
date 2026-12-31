package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.core.or

/** ある日に、ある病棟にいた患者。退院の日を含む。[wardId] は、その日の版の番号（BR-277） */
data class StayDay(val stay: Hospitalization, val date: LocalDate, val wardId: Long)

/** 病棟の延べ患者数と、新しく入った患者、出た患者の数 */
class WardTurnover(val patientDays: Int, val entered: Int, val left: Int)

/** 病棟の入院患者数。その日の終わり（24 時）に病棟にいた患者を数え、退院した日は数えない */
object WardCensus {
    /** 内容を変えて新しい 1 件になった病棟も、名前を変えても同じ病棟とみなす（BR-277） */
    fun sameWards(ward: Ward): List<Ward> = WardTable.list { (WardTable.id eq ward.placeId) or (WardTable.firstVersionId eq ward.placeId) }

    /** 期間の中に入院していた患者 */
    fun staysBetween(from: LocalDate, to: LocalDate): List<Hospitalization> = HospitalizationTable.list {
        (HospitalizationTable.status neq HospitalizationStatus.入院予定) and (HospitalizationTable.admittedOn lessEq to) and
            ((HospitalizationTable.status neq HospitalizationStatus.退院済) or HospitalizationTable.dischargedOn.isNull() or (HospitalizationTable.dischargedOn greaterEq from))
    }

    private fun movesOf(stays: List<Hospitalization>): Map<Long, List<HospitalizationLocation>> =
        HospitalizationLocationTable.list { (HospitalizationLocationTable.hospitalizationId inList stays.map { it.id }) and (HospitalizationLocationTable.isCompleted eq true) }
            .sortedWith(compareBy({ it.movedAt }, { it.id })).groupBy { it.hospitalizationId }

    /** 1 日ずつの在院。病棟を移った日は、その日の終わりにいた病棟で数える。退院の日は、最後にいた病棟になる */
    fun stayDays(wardIds: Collection<Long>, from: LocalDate, to: LocalDate): List<StayDay> {
        val stays = staysBetween(from, to)
        val moves = movesOf(stays)
        val versions = PlaceVersions.of(moves.values.flatten().map { it.wardId }.toSet(), emptyList())
        return stays.flatMap { stay ->
            val last = minOf(stay.dischargedOn.takeIf { stay.status == HospitalizationStatus.退院済 } ?: to, to)
            val places = moves[stay.id].orEmpty()
            generateSequence(maxOf(stay.admittedOn!!, from)) { it.plusDays(1) }.takeWhile { it <= last }
                .mapNotNull { date -> places.lastOrNull { it.movedAt!!.toJstDate() <= date }?.let { StayDay(stay, date, versions.wardOn(it.wardId, date).id) } }
                .filter { it.wardId in wardIds }.toList()
        }
    }

    /**
     * 平均在院日数の計算に使う数。入院した日に退院した患者も 1 日と数える。同じ入院の中では、1 回目の入棟と退棟だけを数える
     * 出典：保医発 0305 第 7 号（令和 8 年 3 月 5 日）別添 6 の別紙 4
     */
    fun turnover(wardIds: Collection<Long>, from: LocalDate, to: LocalDate): WardTurnover {
        val stays = staysBetween(from, to)
        val moves = movesOf(stays)
        val days = stayDays(wardIds, from, to).count { it.stay.status != HospitalizationStatus.退院済 || it.date != it.stay.dischargedOn || it.date == it.stay.admittedOn }
        val visits = stays.mapNotNull { stay ->
            val places = moves[stay.id].orEmpty()
            val first = places.indexOfFirst { it.wardId in wardIds }
            if (first < 0) return@mapNotNull null
            val left = places.drop(first).firstOrNull { it.wardId !in wardIds }?.movedAt?.toJstDate() ?: stay.dischargedOn.takeIf { stay.status == HospitalizationStatus.退院済 }
            places[first].movedAt!!.toJstDate() to left
        }
        return WardTurnover(days, visits.count { it.first in from..to }, visits.count { (_, left) -> left != null && left in from..to })
    }

    /** 期間の延べ入院患者数 */
    fun patientDays(wardIds: List<Long>, from: LocalDate, to: LocalDate): Long {
        val stays = staysBetween(from, to)
        val moves = movesOf(stays)
        return stays.sumOf { stay ->
            val left = stay.dischargedOn.takeIf { stay.status == HospitalizationStatus.退院済 } ?: to.plusDays(1)
            val places = moves[stay.id].orEmpty()
            places.indices.filter { places[it].wardId in wardIds }.sumOf { i ->
                val start = maxOf(places[i].movedAt!!.toJstDate(), from)
                val end = minOf(places.getOrNull(i + 1)?.movedAt?.toJstDate() ?: left, left, to.plusDays(1))
                ChronoUnit.DAYS.between(start, end).coerceAtLeast(0)
            }
        }
    }
}
