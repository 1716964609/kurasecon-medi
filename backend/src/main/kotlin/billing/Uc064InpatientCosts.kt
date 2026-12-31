package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.BusinessException
import com.sunlightjetrans.kurasecon.medi.common.JobHandler
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.common.enqueue
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.institutionTransaction
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalization
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationStatus
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.order.AdministrationRecord
import com.sunlightjetrans.kurasecon.medi.order.Order
import com.sunlightjetrans.kurasecon.medi.order.OrderKind
import com.sunlightjetrans.kurasecon.medi.order.OrderTable
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.innerJoin
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.slf4j.LoggerFactory

@GraphQLDescription("患者一人の、費用の取り込みの結果")
data class InpatientCostSync(
    val patient: Patient,
    val request: CostSyncRequest,
    @GraphQLDescription("「失敗」なら、手動で取り込み直す（A1）") val status: CostSyncJobEntryStatus,
    val finishedAt: OffsetDateTime?,
)

object InpatientCostSyncs {
    private val log = LoggerFactory.getLogger(InpatientCostSyncs::class.java)
    private const val START_HOUR = 3
    private const val MAX_DAYS = 100L

    /** 3 時を過ぎたら前日、それまでは前々日の分までを取り込んでいるはずである */
    fun dueDate(now: OffsetDateTime): LocalDate = now.toLocalDate().minusDays(if (now.hour >= START_HOUR) 1 else 2)

    private fun stayingOn(patientId: Long, date: LocalDate) = Hospitalizations.ofPatient(patientId).filter { Hospitalizations.isStayingOn(it, date) }

    /** 手順 1：入院している患者ごとに、取り込みの依頼を作る */
    fun requestAll(date: LocalDate) {
        for (patientId in Hospitalizations.stayingOn(date).map { it.patientId }.distinct()) {
            val request = CostSyncRequestTable.add(CostSyncRequest(0, patientId, date, date, CostSyncRequestTrigger.毎日未明, AppClock.now()))
            enqueue(Topic.入院費用の取り込み, CostSyncJobEntryTable.add(CostSyncJobEntry(0, request.id, CostSyncJobEntryStatus.待機)).id)
        }
    }

    /** 手順 2～5。別のトランザクションで取り込むので、失敗すると、カレンダーは変わらずに、失敗の記録だけが残る（A1） */
    fun run(entryId: Long) {
        val entry = CostSyncJobEntryTable.lock(entryId)
        if (entry.status == CostSyncJobEntryStatus.完了) return
        val request = CostSyncRequestTable.get(entry.costSyncRequestId)
        val date = request.targetFrom
        val stays = stayingOn(request.patientId, date)
        val error = runCatching { institutionTransaction(institutionId()) { stays.forEach { InpatientAccountings.import(it, listOf(date), request, isRepeated = false) } } }.exceptionOrNull()
        CostSyncJobEntryTable.overwrite(entry.copy(status = if (error == null) CostSyncJobEntryStatus.完了 else CostSyncJobEntryStatus.失敗, finishedAt = AppClock.now()))
        if (error == null) return
        log.warn("入院費用の取り込みに失敗した：request={}, 種類={}", request.id, error.javaClass.simpleName)
        val reason = (error as? BusinessException)?.reasons?.joinToString("／") ?: "システムの中で問題が起きました"
        for (stay in stays) {
            val calendar = InpatientAccountings.calendarOf(stay, YearMonth.from(date))
            if (calendar.isLocked) continue
            val message = "費用を取り込めませんでした。原因を直してから、手動で取り込み直してください。$reason".take(AccountingWork.MAX_MESSAGE)
            AccountingProblemReportTable.add(AccountingProblemReport(0, null, calendar.id, AccountingProblemReportSeverity.`赤（確定できない）`, message, date, false))
        }
    }

    /** 職員が、期間を選んで取り込む。退院日が決まっていれば、退院日まで取り込める */
    fun importNow(stay: Hospitalization, from: LocalDate?, to: LocalDate?) {
        if (stay.status == HospitalizationStatus.入院予定) reject("まだ入院していません")
        val last = stay.dischargedOn ?: AppClock.today()
        val end = to ?: minOf(last, AppClock.today())
        val start = from ?: maxOf(stay.admittedOn!!, end.withDayOfMonth(1))
        validate {
            check(start <= end) { "終わりの日が、始まりの日より前です" }
            check(start >= stay.admittedOn && end <= last) { "${stay.admittedOn} から $last までの日を選んでください" }
            check(start.plusDays(MAX_DAYS) > end) { "一度に取り込める期間は、$MAX_DAYS 日までです" }
        }
        val request = CostSyncRequestTable.add(CostSyncRequest(0, stay.patientId, start, end, CostSyncRequestTrigger.手動, AppClock.now()))
        InpatientAccountings.import(stay, InpatientAccountings.stayingDates(stay, start, end), request, isRepeated = true)
        CostSyncJobEntryTable.add(CostSyncJobEntry(0, request.id, CostSyncJobEntryStatus.完了, AppClock.now()))
    }

    fun on(date: LocalDate, status: CostSyncJobEntryStatus?): List<InpatientCostSync> {
        val rows = CostSyncJobEntryTable.innerJoin(CostSyncRequestTable, { costSyncRequestId }, { id }).selectAll()
            .where { (CostSyncRequestTable.targetFrom lessEq date) and (CostSyncRequestTable.targetTo greaterEq date) }.map { CostSyncJobEntryTable.read(it) to CostSyncRequestTable.read(it) }
        // 患者ごとに、最後の結果だけを示す
        val latest = rows.groupBy { it.second.patientId }.values.map { all -> all.maxBy { it.first.id } }.filter { status == null || it.first.status == status }
        val patients = PatientTable.listByIds(latest.map { it.second.patientId })
        return latest.map { (entry, request) -> InpatientCostSync(patients.getValue(request.patientId), request, entry.status, entry.finishedAt) }.sortedBy { it.patient.patientNumber }
    }

    /** BR-125、BR-178：後から記録した実施は取り込み、取り消した実施は問題として示す */
    fun reviewAdministration(record: AdministrationRecord, order: Order) {
        val stay = HospitalizationTable.get(order.hospitalizationId!!)
        val date = record.performedAt.toJstDate()
        if (!Hospitalizations.isStayingOn(stay, date) || InpatientAccountings.importedDates(stay.patientId, date, date).isEmpty()) return
        if (record.canceledAt != null) return InpatientAccountings.review(stay, listOf(date))
        val calendar = InpatientAccountings.calendarOf(stay, YearMonth.from(date))
        if (calendar.isLocked) return
        val request = CostSyncRequestTable.list { (CostSyncRequestTable.patientId eq stay.patientId) and (CostSyncRequestTable.targetFrom lessEq date) and (CostSyncRequestTable.targetTo greaterEq date) }.last()
        InpatientAccountings.edit(calendar.id, AccountingRevisionTrigger.自動取り込み) { day(date) { importAdministration(request, record.id) } }
    }

    /** 変わったオーダーに関わる日の、問題の報告を作り直す */
    fun reviewOrder(order: Order) {
        val stay = HospitalizationTable.find(order.hospitalizationId ?: return) ?: return
        if (stay.status == HospitalizationStatus.入院予定) return
        val yesterday = AppClock.today().minusDays(1)
        val invoked = CostInvocationTable.list { (CostInvocationTable.sourceKind eq CostInvocationSourceKind.オーダー) and (CostInvocationTable.sourceId eq order.id) }.map { it.serviceDate }
        val covered = order.startDate?.let { start ->
            // 食事は、期間を延ばしたり縮めたりすると、取り込んだ日にも食い違いが出る（BR-180）
            val end = if (order.kind == OrderKind.食事) minOf(order.endDate ?: yesterday, yesterday) else minOf(start, yesterday)
            InpatientAccountings.datesBetween(maxOf(start, end.minusDays(REVIEW_DAYS)), end)
        }.orEmpty()
        InpatientAccountings.review(stay, (invoked.filter { it >= yesterday.minusDays(REVIEW_DAYS) } + covered).distinct())
    }

    /** オーダーが変わったときに確かめる日数。前の月の締めまでを含む */
    private const val REVIEW_DAYS = 62L

    /** DPC の分類が変わったら、この入院の包括の判定をやり直す */
    fun recalculate(stay: Hospitalization) {
        val calendars = CostCalendarTable.list { (CostCalendarTable.hospitalizationId eq stay.id) and (CostCalendarTable.isLocked eq false) }
        val months = calendars.map { YearMonth.parse(it.yearMonth) }.ifEmpty { return }
        InpatientAccountings.review(stay, months.flatMap { InpatientAccountings.stayingDates(stay, it.atDay(1), it.atEndOfMonth()) })
    }
}

val requestInpatientCosts = JobHandler { day -> InpatientCostSyncs.requestAll(LocalDate.ofEpochDay(day)) }
val importInpatientCosts = JobHandler { entryId -> InpatientCostSyncs.run(entryId) }
val recalculateInpatientCosts = JobHandler { id -> HospitalizationTable.find(id)?.let(InpatientCostSyncs::recalculate) }
val reviewInpatientOrder = JobHandler { id -> OrderTable.find(id)?.let(InpatientCostSyncs::reviewOrder) }

class InpatientCostQuery : Query {
    @GraphQLDescription("UC-064：その日の費用の、患者ごとの取り込みの結果。status で「失敗」だけに絞れる（A1）")
    fun inpatientCostSyncs(date: LocalDate, status: CostSyncJobEntryStatus? = null): List<InpatientCostSync> = InpatientCostSyncs.on(date, status)

    @GraphQLDescription("UC-064 A2：医事課の処理を待っている、入院費用の競合")
    fun openInpatientCostConflicts(): List<InpatientCostConflict> = InpatientCostConflicts.open()

    @GraphQLDescription("UC-064、UC-065 手順 1・2：1 か月のカレンダー")
    fun costCalendar(id: Long): CostCalendarView = CostCalendarViews.of(CostCalendarTable.get(id))
}

class InpatientCostMutation : Mutation {
    @GraphQLDescription("UC-064 A1、UC-065 手順 3・4：費用を手動で取り込む。取り込んだ項目への変更は元に戻る（BR-185）。期間を省けば、今月の今日まで")
    fun importInpatientCosts(hospitalizationId: Long, from: LocalDate? = null, to: LocalDate? = null): List<CostCalendar> {
        InpatientCostSyncs.importNow(HospitalizationTable.get(hospitalizationId), from, to)
        return CostCalendars.of(hospitalizationId)
    }

    @GraphQLDescription("UC-064 A2：競合を、「会計に取り込む」か「取り込まない」で処理する")
    fun resolveInpatientCostConflict(conflictId: Long, resolution: CostSyncConflictResolution): CostCalendarView {
        val conflict = CostSyncConflictTable.lock(conflictId)
        if (conflict.isResolved) reject("すでに処理した競合です")
        val invocation = CostInvocationTable.get(conflict.costInvocationId)
        val stay = InpatientCostConflicts.stayOf(listOf(invocation))[invocation.id] ?: reject("入院の費用の競合ではありません")
        val calendar = InpatientAccountings.calendarOf(stay, YearMonth.from(invocation.serviceDate))
        InpatientAccountings.edit(calendar.id, AccountingRevisionTrigger.手動取り込み) { day(invocation.serviceDate) { resolve(conflict, invocation, resolution) } }
        return CostCalendarViews.of(CostCalendarTable.get(calendar.id))
    }
}
