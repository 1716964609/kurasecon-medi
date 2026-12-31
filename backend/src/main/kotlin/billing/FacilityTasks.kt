package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.institutionId
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.MonthDay
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.lessEq

/** 厚生局の開庁日。月の初めに当たる祝日は、日付の決まったものだけなので、その日付で調べる */
object OpenDays {
    private val WEEKEND = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
    private val CLOSED = setOf(1 to 1, 1 to 2, 1 to 3, 5 to 3, 5 to 4, 5 to 5, 11 to 3).map { (month, day) -> MonthDay.of(month, day) }.toSet()

    fun firstOf(month: YearMonth): LocalDate = generateSequence(month.atDay(1)) { it.plusDays(1) }.first { it.dayOfWeek !in WEEKEND && MonthDay.from(it) !in CLOSED }

    /** BR-142：月の最初の開庁日までなら、その月の 1 日から。それより後は、翌月の 1 日から */
    fun startOf(acceptedOn: LocalDate): LocalDate = YearMonth.from(acceptedOn).let { month -> if (acceptedOn <= firstOf(month)) month.atDay(1) else month.plusMonths(1).atDay(1) }
}

object FacilityTasks {
    private const val LOOK_AHEAD_DAYS = 62L

    /** 近づいた経過措置の期限（A2）と、8 月の定例報告（BR-141）の用件を作る。もうあれば作らない */
    fun prepare(today: LocalDate) {
        val until = today.plusDays(LOOK_AHEAD_DAYS)
        val expiring = FacilityStandardTable.list { (FacilityStandardTable.status eq FacilityStandardStatus.受理) and (FacilityStandardTable.transitionalUntil greaterEq today) and (FacilityStandardTable.transitionalUntil lessEq until) }
        val existing = FacilityTaskTable.list { (FacilityTaskTable.kind eq FacilityTaskKind.経過措置の再届出) and (FacilityTaskTable.facilityStandardId inList expiring.map { it.id }) }.map { it.facilityStandardId }.toSet()
        for (standard in expiring.filter { it.id !in existing }) {
            val end = standard.transitionalUntil!!
            FacilityTaskTable.add(FacilityTask(0, institutionId(), standard.id, FacilityTaskKind.経過措置の再届出, null, end, OpenDays.firstOf(YearMonth.from(end.plusDays(1)))))
        }
        val report = LocalDate.of(today.year, 8, 1)
        if (report in today..until && !FacilityTaskTable.exists { (FacilityTaskTable.kind eq FacilityTaskKind.`８月の定例報告`) and (FacilityTaskTable.dueOn greaterEq report) }) {
            FacilityTaskTable.add(FacilityTask(0, institutionId(), null, FacilityTaskKind.`８月の定例報告`, null, report))
        }
    }

    /** 変更届の期限。まだ出していない用件があれば、日付だけを直す */
    fun setChangeDue(standard: FacilityStandard, dueOn: LocalDate, staffId: Long) {
        val open = FacilityTaskTable.list { openChangeOf(standard.id) }.singleOrNull()
        if (open == null) FacilityTaskTable.add(FacilityTask(0, institutionId(), standard.id, FacilityTaskKind.変更届, null, dueOn, null, null, staffId))
        else FacilityTaskTable.overwrite(open.copy(dueOn = dueOn, staffId = staffId))
    }

    fun completeChange(standard: FacilityStandard, on: LocalDate, formNumber: String?, staffId: Long) {
        val open = FacilityTaskTable.list { openChangeOf(standard.id) }.singleOrNull()
        val task = FacilityTask(open?.id ?: 0, institutionId(), standard.id, FacilityTaskKind.変更届, formNumber, open?.dueOn ?: on, null, on, staffId)
        if (open == null) FacilityTaskTable.add(task) else FacilityTaskTable.overwrite(task)
    }

    private fun openChangeOf(standardId: Long) =
        (FacilityTaskTable.facilityStandardId eq standardId) and (FacilityTaskTable.kind eq FacilityTaskKind.変更届) and FacilityTaskTable.completedOn.isNull()
}
