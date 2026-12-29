package com.sunlightjetrans.henrypoc.karte

import com.sunlightjetrans.henrypoc.common.toJstDate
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

/** ある日に、ある病棟にいた患者。退院の日を含む */
data class StayDay(val stay: Hospitalization, val date: LocalDate, val wardId: Long)

/** 病棟の入院患者数。その日の終わり（24 時）に病棟にいた患者を数え、退院した日は数えない */
object WardCensus {
    /** 内容を変えて新しい 1 件になった病棟も、同じ名前なら同じ病棟とみなす */
    fun sameWards(ward: Ward): List<Ward> = WardTable.list { WardTable.name eq ward.name }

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
        return stays.flatMap { stay ->
            val last = minOf(stay.dischargedOn.takeIf { stay.status == HospitalizationStatus.退院済 } ?: to, to)
            val places = moves[stay.id].orEmpty()
            generateSequence(maxOf(stay.admittedOn!!, from)) { it.plusDays(1) }.takeWhile { it <= last }
                .mapNotNull { date -> places.lastOrNull { it.movedAt!!.toJstDate() <= date }?.let { StayDay(stay, date, it.wardId) } }
                .filter { it.wardId in wardIds }.toList()
        }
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
