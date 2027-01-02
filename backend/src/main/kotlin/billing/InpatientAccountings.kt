package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.serialize
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalization
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations.at
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations.on
import com.sunlightjetrans.kurasecon.medi.karte.LicensedBeds
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.WardTable
import com.sunlightjetrans.kurasecon.medi.karte.WardWardType
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.innerJoin
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.selectAll

/** 入院の会計。1 か月のカレンダーに、算定単位と、日ごとの回数を持つ（UC-064、UC-065） */
object InpatientAccountings {
    /** 一つの算定単位の、1 日の回数の上限 */
    const val MAX_DAILY = 99
    const val MAX_TIMES = 999

    fun unitsOf(calendarId: Long): List<UnitWithItems> = CalculationUnits.withItems(CalculationUnitTable.list { CalculationUnitTable.costCalendarId eq calendarId })

    fun countsOf(unitIds: Collection<Long>): Map<Long, List<CalculationDailyCount>> =
        CalculationDailyCountTable.list { CalculationDailyCountTable.calculationUnitId inList unitIds }.sortedBy { it.serviceDate }.groupBy { it.calculationUnitId }

    /** その月のカレンダー。なければ作る */
    fun calendarOf(stay: Hospitalization, month: YearMonth): CostCalendar {
        serialize("calendars:${stay.id}")
        return CostCalendarTable.list { (CostCalendarTable.hospitalizationId eq stay.id) and (CostCalendarTable.yearMonth eq month.toString()) }.singleOrNull()
            ?: CostCalendarTable.add(CostCalendar(0, stay.id, month.toString(), false))
    }

    /** 費用を取り込んだ日 */
    fun importedDates(patientId: Long, from: LocalDate, to: LocalDate): Set<LocalDate> = importedDatesOf(listOf(patientId), from, to)[patientId].orEmpty()

    fun importedDatesOf(patientIds: Collection<Long>, from: LocalDate, to: LocalDate): Map<Long, Set<LocalDate>> =
        CostSyncRequestTable.innerJoin(CostSyncJobEntryTable, { id }, { costSyncRequestId }).selectAll()
            .where {
                (CostSyncRequestTable.patientId inList patientIds) and (CostSyncRequestTable.targetTo greaterEq from) and (CostSyncRequestTable.targetFrom lessEq to) and
                    (CostSyncJobEntryTable.status eq CostSyncJobEntryStatus.完了)
            }.map(CostSyncRequestTable::read).groupBy { it.patientId }.mapValues { (_, all) -> all.flatMap { datesBetween(maxOf(it.targetFrom, from), minOf(it.targetTo, to)) }.toSet() }

    fun datesBetween(from: LocalDate, to: LocalDate): List<LocalDate> = generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.toList()

    fun stayingDates(stay: Hospitalization, from: LocalDate, to: LocalDate) = datesBetween(from, to).filter { Hospitalizations.isStayingOn(stay, it) }

    /** ロックしたカレンダーは、だれも変えられない（FR-113） */
    fun requireUnlocked(calendarId: Long): CostCalendar = CostCalendarTable.lock(calendarId).also {
        if (it.isLocked) reject("${it.yearMonth} のカレンダーはロックされています。先に、ロックを外してください")
    }

    /** カレンダーを直す。変わっていれば、履歴に残す（BR-188） */
    fun <R> edit(calendarId: Long, trigger: AccountingRevisionTrigger, block: Work.() -> R): R {
        serialize("calendar:$calendarId")
        val calendar = requireUnlocked(calendarId)
        val before = snapshot(calendarId)
        val work = Work(calendar, trigger)
        return work.block().also {
            val after = snapshot(calendarId)
            if (after != before) {
                AccountingRevisions.add(null, trigger, before, after, calendarId)
                InpatientInvoices.markChanged(calendar)
                AccidentStatements.review(HospitalizationTable.get(calendar.hospitalizationId).patientId)
            }
            if (work.calculated.isNotEmpty()) {
                val isConfirmed = Invoices.ofCalendar(calendarId)?.status == InvoiceStatus.確定済
                work.calculated.forEach { date -> CalculationInquiries.settle(null, calendarId, date, isConfirmed) }
            }
        }
    }

    private fun snapshot(calendarId: Long): AccountingSnapshot {
        val units = unitsOf(calendarId)
        return AccountingSnapshot.of(units, countsOf(units.map { it.unit.id }).mapValues { (_, counts) -> counts.associate { it.serviceDate.toString() to it.count } })
    }

    /** 期間の費用を取り込む。[request] の依頼として記録する。ロックした月があれば断る */
    fun import(stay: Hospitalization, dates: List<LocalDate>, request: CostSyncRequest, isRepeated: Boolean) {
        val trigger = if (isRepeated) AccountingRevisionTrigger.手動取り込み else AccountingRevisionTrigger.自動取り込み
        for ((month, days) in dates.sorted().groupBy { YearMonth.from(it) }) {
            edit(calendarOf(stay, month).id, trigger) { days.forEach { date -> day(date, isRebuilt = isRepeated) { if (isRepeated) reimport(request) else importNew(request) } } }
        }
        DpcCodings.review(stay)
    }

    /** 取り込んだ日の、包括の判定と問題の報告をやり直す。ロックした月は変えない（A3） */
    fun review(stay: Hospitalization, dates: Collection<LocalDate>) {
        if (dates.isEmpty()) return
        val imported = importedDates(stay.patientId, dates.min(), dates.max())
        for ((month, days) in dates.filter { it in imported && Hospitalizations.isStayingOn(stay, it) }.distinct().sorted().groupBy { YearMonth.from(it) }) {
            val calendar = calendarOf(stay, month)
            if (!calendar.isLocked) edit(calendar.id, AccountingRevisionTrigger.自動算定) { days.forEach { day(it) {} } }
        }
    }

    /** 一つのカレンダーを直す間だけ使う。日によって変わる病棟、診療科、保険を、まとめて読んでおく */
    class Work(val calendar: CostCalendar, val trigger: AccountingRevisionTrigger? = null) {
        val stay = HospitalizationTable.get(calendar.hospitalizationId)
        val patient = PatientTable.get(stay.patientId)
        val catalog = MasterCatalog()

        /** 計算し直した日 */
        val calculated = sortedSetOf<LocalDate>()
        val licensedBeds by lazy { LicensedBeds() }
        private val locations = Hospitalizations.locations(stay.id)
        private val departments = Hospitalizations.departments(stay.id)

        /** その日の終わりにいた場所。転棟した日は、転棟先で計算する */
        fun locationOn(date: LocalDate) = locations.at(date.plusDays(1).atJst().minusNanos(1000))
        fun departmentOn(date: LocalDate) = departments.on(date)

        private val wardTypes by lazy { WardTable.listByIds(locations.map { it.wardId }).mapValues { it.value.wardType } }

        /** [type] の病棟に、この入院で最初に入った日からの日数。入院したときからその種類なら、入院の日数と同じに数える（BR-521） */
        fun daysInWardType(type: WardWardType, date: LocalDate): Int {
            val completed = locations.filter { it.isCompleted }
            val entered = completed.firstOrNull { wardTypes.getValue(it.wardId) == type && it.movedAt!!.toJstDate() <= date } ?: return Hospitalizations.dayNumber(stay, date)
            return if (entered == completed.first()) Hospitalizations.dayNumber(stay, date) else ChronoUnit.DAYS.between(entered.movedAt!!.toJstDate(), date).toInt() + 1
        }

        fun dayFor(date: LocalDate): InpatientDay {
            if (YearMonth.from(date).toString() != calendar.yearMonth || !Hospitalizations.isStayingOn(stay, date)) reject("$date は、このカレンダーの入院の日ではありません")
            return InpatientDay(this, date)
        }

        /** 一日の分だけを取り出して直し、同じ内容になった算定単位を、ほかの日とまとめ直す */
        fun <R> day(date: LocalDate, isRebuilt: Boolean = false, block: InpatientDay.() -> R): R = dayFor(date).run {
            separate(isRebuilt)
            block().also {
                finish()
                merge()
                calculated += date
            }
        }
    }

    fun removeUnits(unitIds: Collection<Long>) {
        if (unitIds.isEmpty()) return
        CalculationDailyCountTable.deleteWhere { calculationUnitId inList unitIds }
        CalculationItemTable.deleteWhere { calculationUnitId inList unitIds }
        CalculationUnitTable.removeAll(unitIds)
    }

}
