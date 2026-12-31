package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.JST
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.isTimeOfDay
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.StaffPermissionPermission
import com.sunlightjetrans.kurasecon.medi.karte.WardCatalog
import com.sunlightjetrans.kurasecon.medi.karte.WardTable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList

data class RegularPrescriptionScheduleInput(
    val name: String,
    @GraphQLDescription("周期。7 日または 14 日（BR-022）") val cycleDays: Int,
    val prescriptionWeekday: RegularPrescriptionSchedulePrescriptionWeekday,
    @GraphQLDescription("締切日が処方日の何日前か（1～7）") val deadlineDaysBefore: Int,
    @GraphQLDescription("締切時刻（例：17:00）") val deadlineTime: String,
    val appliedFrom: LocalDate,
    @GraphQLDescription("適用する病棟。複数の病棟を一度に選べる（A1）") val wardIds: List<Long>,
)

data class PrescriptionDefaults(
    val prescriptionType: OrderRpPrescriptionType,
    val startDate: LocalDate,
    @GraphQLDescription("日数。次の定期処方日が決まっていなければ空") val days: Int?,
)

data class RegularPrescriptionPlan(val schedule: RegularPrescriptionSchedule, val wardIds: List<Long>, val dates: List<RegularPrescriptionDate>)

object RegularPrescriptions {
    fun datesOf(scheduleId: Long): List<RegularPrescriptionDate> =
        RegularPrescriptionDateTable.list { RegularPrescriptionDateTable.regularPrescriptionScheduleId eq scheduleId }.sortedBy { it.prescriptionDate }

    /** 病棟のルール。病棟の内容が変わった後も、同じ名前の病棟のルールを続けて使う */
    private fun schedulesOf(wardId: Long): List<RegularPrescriptionSchedule> {
        val sameWards = WardCatalog.sameWardIds(wardId)
        val ids = RegularPrescriptionScheduleWardTable.list { RegularPrescriptionScheduleWardTable.wardId inList sameWards }.map { it.regularPrescriptionScheduleId }
        return RegularPrescriptionScheduleTable.listByIds(ids).values.toList()
    }

    /** その日に適用されるルール。新しいルールの適用開始日からは、古いルールを使わない */
    private fun List<RegularPrescriptionSchedule>.on(date: LocalDate) = filter { it.appliedFrom <= date }.maxByOrNull { it.appliedFrom }

    /** 締切に間に合う、次の定期処方日。医師が処方するときの初期値になる */
    fun nextFor(wardId: Long, now: OffsetDateTime): Pair<RegularPrescriptionSchedule, RegularPrescriptionDate>? = openDates(wardId, now.toJstDate(), now).firstOrNull()

    /** [from] 以後の定期処方日のうち、締切に間に合うもの */
    private fun openDates(wardId: Long, from: LocalDate, now: OffsetDateTime): Sequence<Pair<RegularPrescriptionSchedule, RegularPrescriptionDate>> {
        val schedules = schedulesOf(wardId)
        return RegularPrescriptionDateTable.list {
            (RegularPrescriptionDateTable.regularPrescriptionScheduleId inList schedules.map { it.id }) and
                (RegularPrescriptionDateTable.prescriptionDate greaterEq from) and (RegularPrescriptionDateTable.deadlineAt greaterEq now)
        }.sortedBy { it.prescriptionDate }.asSequence().mapNotNull { date ->
            schedules.on(date.prescriptionDate)?.takeIf { it.id == date.regularPrescriptionScheduleId }?.let { it to date }
        }
    }

    /** BR-082：入院の処方の区分、開始日、日数の初期値。[start] は、医師が決めた開始日 */
    fun defaultsFor(wardId: Long, start: LocalDate?, now: OffsetDateTime): PrescriptionDefaults {
        val open = openDates(wardId, start ?: now.toJstDate(), now).take(2).toList()
        val regular = open.firstOrNull()?.takeIf { start == null || it.second.prescriptionDate == start }
        if (regular != null) return PrescriptionDefaults(OrderRpPrescriptionType.定期, regular.second.prescriptionDate, regular.first.cycleDays)
        val from = start ?: now.toJstDate()
        return PrescriptionDefaults(OrderRpPrescriptionType.臨時, from, open.firstOrNull()?.let { ChronoUnit.DAYS.between(from, it.second.prescriptionDate).toInt() })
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
    fun regularPrescriptionPlans(): List<RegularPrescriptionPlan> {
        val schedules = RegularPrescriptionScheduleTable.listAll()
        val ids = schedules.map { it.id }
        val wards = RegularPrescriptionScheduleWardTable.list { RegularPrescriptionScheduleWardTable.regularPrescriptionScheduleId inList ids }
            .groupBy({ it.regularPrescriptionScheduleId }, { it.wardId })
        val dates = RegularPrescriptionDateTable.list { RegularPrescriptionDateTable.regularPrescriptionScheduleId inList ids }
            .sortedBy { it.prescriptionDate }.groupBy { it.regularPrescriptionScheduleId }
        return schedules.map { RegularPrescriptionPlan(it, wards[it.id].orEmpty(), dates[it.id].orEmpty()) }
    }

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
            check(input.name.isNotBlank()) { "ルール名を入力してください" }
            check(input.cycleDays in setOf(7, 14), "BR-022") { "周期は 7 日または 14 日にしてください" }
            check(input.deadlineDaysBefore in 1..7) { "締切日は 1～7 日前にしてください" }
            check(isTimeOfDay(input.deadlineTime)) { "締切時刻は「17:00」の形で入力してください" }
            check(wardIds.isNotEmpty()) { "病棟を選んでください" }
        }
        val existing = RegularPrescriptionScheduleTable.list { RegularPrescriptionScheduleTable.appliedFrom eq input.appliedFrom }.let { schedules ->
            RegularPrescriptionScheduleWardTable.list { RegularPrescriptionScheduleWardTable.regularPrescriptionScheduleId inList schedules.map { it.id } }.map { it.wardId }
        }
        wardIds.forEach {
            WardCatalog.requireUsable(it, null, input.appliedFrom)
            if (it in existing) reject("病棟「${WardTable.get(it).name}」には、同じ日から適用するルールがあります")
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
            check(date >= schedule.appliedFrom) { "処方日が適用開始日より前です" }
            check(deadline.atZoneSameInstant(JST).toLocalDate() <= date) { "締切が処方日より後です" }
            check(RegularPrescriptions.datesOf(schedule.id).none { it.prescriptionDate == date && it.id != id }) { "$date は、すでに処方日です" }
        }
        return RegularPrescriptionDate(id, schedule.id, date, deadline, true)
    }
}
