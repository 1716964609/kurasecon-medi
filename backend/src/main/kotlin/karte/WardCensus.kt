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

/** 病棟の入院患者数。その日の終わり（24 時）に病棟にいた患者を数え、退院した日は数えない */
object WardCensus {
    /** 内容を変えて新しい 1 件になった病棟も、同じ名前なら同じ病棟とみなす */
    fun sameWards(ward: Ward): List<Ward> = WardTable.list { WardTable.name eq ward.name }

    /** 期間の延べ入院患者数 */
    fun patientDays(wardIds: List<Long>, from: LocalDate, to: LocalDate): Long {
        val stays = HospitalizationTable.list {
            (HospitalizationTable.status neq HospitalizationStatus.入院予定) and (HospitalizationTable.admittedOn lessEq to) and
                ((HospitalizationTable.status neq HospitalizationStatus.退院済) or HospitalizationTable.dischargedOn.isNull() or (HospitalizationTable.dischargedOn greaterEq from))
        }
        val moves = HospitalizationLocationTable.list { (HospitalizationLocationTable.hospitalizationId inList stays.map { it.id }) and (HospitalizationLocationTable.isCompleted eq true) }
            .sortedWith(compareBy({ it.movedAt }, { it.id })).groupBy { it.hospitalizationId }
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
