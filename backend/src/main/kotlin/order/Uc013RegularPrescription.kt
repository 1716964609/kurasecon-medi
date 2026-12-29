package com.sunlightjetrans.henrypoc.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.henrypoc.common.AppClock
import com.sunlightjetrans.henrypoc.common.JST
import com.sunlightjetrans.henrypoc.common.institutionId
import com.sunlightjetrans.henrypoc.common.isTimeOfDay
import com.sunlightjetrans.henrypoc.common.reject
import com.sunlightjetrans.henrypoc.common.requirePermission
import com.sunlightjetrans.henrypoc.common.validate
import com.sunlightjetrans.henrypoc.karte.StaffPermissionPermission
import com.sunlightjetrans.henrypoc.karte.WardCatalog
import com.sunlightjetrans.henrypoc.karte.WardTable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.temporal.TemporalAdjusters
import org.jetbrains.exposed.v1.core.eq

data class RegularPrescriptionScheduleInput(
    val name: String,
    @GraphQLDescription("周期。7 日または 14 日（BR-022）") val cycleDays: Int,
    val prescriptionWeekday: RegularPrescriptionSchedulePrescriptionWeekday,
    @GraphQLDescription("締切日が処方日の何日前か（1～7）") val deadlineDaysBefore: Int,
    @GraphQLDescription("締切時刻（例：17:00）") val deadlineTime: String,
    val appliedFrom: LocalDate,
    @GraphQLDescription("適用する病棟。複数の病棟を一度に選べる（A1）") val wardIds: List<Long>,
)

data class RegularPrescriptionPlan(val schedule: RegularPrescriptionSchedule, val wardIds: List<Long>, val dates: List<RegularPrescriptionDate>)

object RegularPrescriptions {
    fun wardIdsOf(scheduleId: Long): List<Long> =
        RegularPrescriptionScheduleWardTable.list { RegularPrescriptionScheduleWardTable.regularPrescriptionScheduleId eq scheduleId }.map { it.wardId }

    fun datesOf(scheduleId: Long): List<RegularPrescriptionDate> =
        RegularPrescriptionDateTable.list { RegularPrescriptionDateTable.regularPrescriptionScheduleId eq scheduleId }.sortedBy { it.prescriptionDate }

    /** 病棟にその日に適用されるルール。新しいルールの適用開始日からは、古いルールを使わない */
    fun scheduleOf(wardId: Long, date: LocalDate): RegularPrescriptionSchedule? {
        val name = WardTable.get(wardId).name
        val sameWards = WardTable.list { WardTable.name eq name }.map { it.id }.toSet()
        val ids = RegularPrescriptionScheduleWardTable.listAll().filter { it.wardId in sameWards }.map { it.regularPrescriptionScheduleId }.toSet()
        return RegularPrescriptionScheduleTable.listAll().filter { it.id in ids && it.appliedFrom <= date }.maxByOrNull { it.appliedFrom }
    }

    /** 締切に間に合う、次の定期処方日。医師が処方するときの初期値になる */
    fun nextFor(wardId: Long, now: OffsetDateTime): Pair<RegularPrescriptionSchedule, RegularPrescriptionDate>? {
        val today = now.atZoneSameInstant(JST).toLocalDate()
        val candidates = RegularPrescriptionScheduleTable.listAll().flatMap { schedule -> datesOf(schedule.id).map { schedule to it } }
        return candidates
            .filter { (schedule, date) ->
                date.prescriptionDate >= today && date.deadlineAt >= now && scheduleOf(wardId, date.prescriptionDate)?.id == schedule.id
            }
            .minByOrNull { it.second.prescriptionDate }
    }

    fun deadline(schedule: RegularPrescriptionSchedule, date: LocalDate): OffsetDateTime =
        date.minusDays(schedule.deadlineDaysBefore.toLong()).atTime(LocalTime.parse(schedule.deadlineTime)).atZone(JST).toOffsetDateTime()

    /** 適用開始日から 1 年分を展開する。祝日に当たっても調整しない（BR-023） */
    fun expand(schedule: RegularPrescriptionSchedule): List<RegularPrescriptionDate> {
        val weekday = DayOfWeek.of(schedule.prescriptionWeekday.ordinal + 1)
        val first = schedule.appliedFrom.with(TemporalAdjusters.nextOrSame(weekday))
        val end = schedule.appliedFrom.plusYears(1)
        return generateSequence(first) { it.plusDays(schedule.cycleDays.toLong()) }.takeWhile { it < end }
            .map { RegularPrescriptionDate(0, schedule.id, it, deadline(schedule, it), false) }.toList()
    }
}

class RegularPrescriptionQuery : Query {
    @GraphQLDescription("UC-013：定期処方の締切ルールと、展開した処方日")
    fun regularPrescriptionPlans(): List<RegularPrescriptionPlan> = RegularPrescriptionScheduleTable.listAll()
        .map { RegularPrescriptionPlan(it, RegularPrescriptions.wardIdsOf(it.id), RegularPrescriptions.datesOf(it.id)) }

    @GraphQLDescription("UC-013：病棟の、締切に間に合う次の定期処方日。入院中の内服薬の初期値に使う（BR-022）")
    fun nextRegularPrescriptionDate(wardId: Long): RegularPrescriptionDate? = RegularPrescriptions.nextFor(wardId, AppClock.now())?.second
}

class RegularPrescriptionMutation : Mutation {
    private fun requireAllowed() = requirePermission(StaffPermissionPermission.定期処方締切の設定.name)

    @GraphQLDescription("UC-013：締切のルールを登録し、以後の処方日と締切日時を展開する")
    fun registerRegularPrescriptionSchedule(input: RegularPrescriptionScheduleInput): RegularPrescriptionPlan {
        requireAllowed()
        val wardIds = input.wardIds.distinct()
        validate {
            check(input.name.isNotBlank()) { "ルール名を入力する" }
            check(input.cycleDays in setOf(7, 14), "BR-022") { "周期は 7 日または 14 日とする" }
            check(input.deadlineDaysBefore in 1..7) { "締切日は 1～7 日前とする" }
            check(isTimeOfDay(input.deadlineTime)) { "締切時刻は「17:00」の形で入力する" }
            check(wardIds.isNotEmpty()) { "病棟を選ぶ" }
        }
        val existing = RegularPrescriptionScheduleTable.listAll().filter { it.appliedFrom == input.appliedFrom }.flatMap { RegularPrescriptions.wardIdsOf(it.id) }
        wardIds.forEach {
            WardCatalog.requireUsable(it, null, input.appliedFrom)
            if (it in existing) reject("病棟「${WardTable.get(it).name}」には、同じ日から適用するルールがある")
        }
        val schedule = RegularPrescriptionScheduleTable.add(
            RegularPrescriptionSchedule(
                0, institutionId(), input.name, input.cycleDays, input.prescriptionWeekday, input.deadlineDaysBefore, input.deadlineTime, input.appliedFrom,
            ),
        )
        wardIds.forEach { RegularPrescriptionScheduleWardTable.add(RegularPrescriptionScheduleWard(0, schedule.id, it)) }
        RegularPrescriptionDateTable.addAll(RegularPrescriptions.expand(schedule))
        return RegularPrescriptionPlan(schedule, wardIds, RegularPrescriptions.datesOf(schedule.id))
    }

    @GraphQLDescription("UC-013：祝日などに合わせて、特定の処方日を動かす。締切を省くと、ルールどおりに決まる")
    fun changeRegularPrescriptionDate(id: Long, date: LocalDate, deadlineAt: OffsetDateTime? = null): RegularPrescriptionDate {
        requireAllowed()
        val old = RegularPrescriptionDateTable.lock(id)
        val schedule = RegularPrescriptionScheduleTable.get(old.regularPrescriptionScheduleId)
        return RegularPrescriptionDateTable.save(checked(schedule, date, deadlineAt, id))
    }

    @GraphQLDescription("UC-013：処方日を追加する。締切を省くと、ルールどおりに決まる")
    fun addRegularPrescriptionDate(scheduleId: Long, date: LocalDate, deadlineAt: OffsetDateTime? = null): RegularPrescriptionDate {
        requireAllowed()
        return RegularPrescriptionDateTable.add(checked(RegularPrescriptionScheduleTable.lock(scheduleId), date, deadlineAt, 0))
    }

    @GraphQLDescription("UC-013：処方日を削除する")
    fun removeRegularPrescriptionDate(id: Long): Boolean {
        requireAllowed()
        RegularPrescriptionDateTable.remove(id)
        return true
    }

    private fun checked(schedule: RegularPrescriptionSchedule, date: LocalDate, deadlineAt: OffsetDateTime?, id: Long): RegularPrescriptionDate {
        val deadline = deadlineAt ?: RegularPrescriptions.deadline(schedule, date)
        validate {
            check(date >= schedule.appliedFrom) { "処方日が適用開始日より前である" }
            check(deadline.atZoneSameInstant(JST).toLocalDate() <= date) { "締切が処方日より後である" }
            check(RegularPrescriptions.datesOf(schedule.id).none { it.prescriptionDate == date && it.id != id }) { "$date は、すでに処方日である" }
        }
        return RegularPrescriptionDate(id, schedule.id, date, deadline, true)
    }
}
