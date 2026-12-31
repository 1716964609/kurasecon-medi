package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.karte.Diseases
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationStatus
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations
import com.sunlightjetrans.kurasecon.medi.karte.PatientDisease
import com.sunlightjetrans.kurasecon.medi.karte.PatientDiseaseScope
import com.sunlightjetrans.kurasecon.medi.karte.PatientDiseaseStatus
import com.sunlightjetrans.kurasecon.medi.karte.PatientDiseaseTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientPublicSubsidyTable
import com.sunlightjetrans.kurasecon.medi.karte.PublicSubsidyTable
import com.sunlightjetrans.kurasecon.medi.karte.SessionStatus
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import com.sunlightjetrans.kurasecon.medi.karte.period
import com.sunlightjetrans.kurasecon.medi.order.OrderKind
import com.sunlightjetrans.kurasecon.medi.order.OrderTable
import com.sunlightjetrans.kurasecon.medi.order.Orders
import java.time.LocalDate
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.innerJoin
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.core.notExists
import org.jetbrains.exposed.v1.core.notInList
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll

/** 誤りの可能性。[blocks] なら、直すか保留にするまで、請求用のファイルに入れられない（UC-069 A2） */
enum class ReceiptProblemKind(internal val blocks: Boolean) {
    外来請求未確定(true),

    /** 入院は、確定しなくてもカレンダーの内容を請求できる（BR-203） */
    入院請求未確定(false),
    未取込オーダー(true), 入院保険組合せ未登録(true), 保険無効(true), 公費無効(true), 算定日なし(true), 必須コメントなし(true), 病名なし(false), 会計の問題(false),

    /** 請求用のファイルに書けない内容がある（UC-069） */
    記録不可(true),
}

data class ReceiptProblem(val kind: ReceiptProblemKind, val message: String, @GraphQLDescription("直すまで、請求用のファイルに入れられないか") val blocksClaim: Boolean = kind.blocks)

/** 患者と入外ごとに見つけた問題。[key] があれば、その保険のレセプトだけの問題 */
class ReceiptFinding(val patientId: Long, val scope: ReceiptScope, val problem: ReceiptProblem, val date: LocalDate? = null, val key: ClaimKey? = null) {
    constructor(patientId: Long, scope: ReceiptScope, kind: ReceiptProblemKind, message: String, date: LocalDate? = null, key: ClaimKey? = null) :
        this(patientId, scope, ReceiptProblem(kind, message), date, key)
}

/** 点検（UC-068 手順 6、UC-069 手順 2）。診療月ごとに、まとめて調べる */
object ReceiptChecks {
    fun of(receipts: List<Receipt>): Map<Long, List<ReceiptProblem>> = receipts.groupBy { it.treatmentMonth }.flatMap { (month, own) ->
        val shown = diseasesOf(own.map { it.patientId }.toSet(), YearMonth.parse(month))
        val groups = ClaimGroups(own.map { it.insuranceCombinationId } + shown.mapNotNull { it.insuranceCombinationId })
        val findings = MonthlyChecks(YearMonth.parse(month), own.map { it.patientId }.toSet().singleOrNull()).all().groupBy { it.patientId to it.scope }
        val diseases = shown.groupBy { it.patientId }
        val accidents = AccidentClaimKeys(shown)
        own.map { receipt ->
            val key = groups.keyOf(receipt.insuranceCombinationId)
            val found = findings[receipt.patientId to receipt.scope].orEmpty().filter { (it.key == null || it.key == key) && (it.date == null || it.date in receipt.periodStart..receipt.periodEnd) }.map { it.problem }
            receipt.id to (found + ownProblems(receipt, key, diseases[receipt.patientId].orEmpty().filter { groups.isFor(it, key, receipt, accidents) })).distinct().sortedBy { it.kind }
        }
    }.toMap()

    /** レセプトがまだない患者の、請求の漏れになる問題 */
    fun withoutReceipt(month: YearMonth, receipts: List<Receipt>): List<ReceiptFinding> {
        val known = receipts.filter { it.treatmentMonth == month.toString() }.map { it.patientId to it.scope }.toSet()
        return MonthlyChecks(month, null).let { it.unimported() + it.withoutInsurance() }.filter { it.patientId to it.scope !in known }.distinctBy { it.patientId to it.problem }
    }

    private fun ownProblems(receipt: Receipt, key: ClaimKey, diseases: List<PatientDisease>) = listOfNotNull(
        ReceiptProblem(ReceiptProblemKind.算定日なし, "実日数に数える日がありません").takeIf { receipt.actualDays == 0 },
        ReceiptProblem(
            ReceiptProblemKind.病名なし,
            if (key.accidentInsuranceId == null) "診療した期間に、レセプトに載せる病名がありません" else "診療した期間に、労災を選んだ病名がありません。労災を選んでいない病名は、労災のレセプトに載りません",
        ).takeIf {
            receipt.actualDays != 0 && diseases.none { ReceiptContents.isShown(it, receipt) }
        },
    )

    fun diseasesOf(patientIds: Collection<Long>, month: YearMonth): List<PatientDisease> = PatientDiseaseTable.list {
        (PatientDiseaseTable.patientId inList patientIds) and (PatientDiseaseTable.status eq PatientDiseaseStatus.承認済) and (PatientDiseaseTable.showsOnReceipt eq true) and
            (PatientDiseaseTable.startDate lessEq month.atEndOfMonth()) and (PatientDiseaseTable.endDate.isNull() or (PatientDiseaseTable.endDate greaterEq month.atDay(1)))
    }
}

private class MonthlyChecks(private val month: YearMonth, private val patientId: Long?) {
    private val from = month.atDay(1)
    private val to = month.atEndOfMonth()

    fun all() = unconfirmedVisits() + unconfirmedStays() + unimported() + withoutInsurance() + invalidInsurances() + missingComments() + reported()

    private fun visited(): Op<Boolean> = ((SessionTable.scheduledAt greaterEq from.atJst()) and (SessionTable.scheduledAt less to.plusDays(1).atJst())).let { if (patientId == null) it else it and (SessionTable.patientId eq patientId) }
    private fun stayed(): Op<Boolean> = (CostCalendarTable.yearMonth eq month.toString()).let { if (patientId == null) it else it and (HospitalizationTable.patientId eq patientId) }

    /** 「6/15」の形 */
    private fun LocalDate.short() = "$monthValue/$dayOfMonth"

    private fun unconfirmedVisits() = SessionTable.innerJoin(SessionAccountingTable, { id }, { sessionId }).selectAll().where { visited() and (SessionAccountingTable.status neq SessionAccountingStatus.確定) }.map {
        val date = it[SessionTable.scheduledAt].toJstDate()
        ReceiptFinding(it[SessionTable.patientId], ReceiptScope.外来, ReceiptProblemKind.外来請求未確定, "${date.short()} の会計が「${it[SessionAccountingTable.status]}」です", date)
    }

    private fun unconfirmedStays(): List<ReceiptFinding> {
        val confirmed = InvoiceTable.select(InvoiceTable.id).where { (InvoiceTable.costCalendarId eq CostCalendarTable.id) and (InvoiceTable.status eq InvoiceStatus.確定済) }
        return CostCalendarTable.innerJoin(HospitalizationTable, { hospitalizationId }, { id }).selectAll().where { stayed() and notExists(confirmed) }
            .map { ReceiptFinding(it[HospitalizationTable.patientId], ReceiptScope.入院, ReceiptProblemKind.入院請求未確定, "$month の入院の請求が確定していません。請求用のファイルには、カレンダーの内容を入れます") }
    }

    private val stays by lazy {
        HospitalizationTable.list {
            (
                (HospitalizationTable.status neq HospitalizationStatus.入院予定) and (HospitalizationTable.admittedOn lessEq to) and
                    ((HospitalizationTable.status neq HospitalizationStatus.退院済) or (HospitalizationTable.dischargedOn greaterEq from))
                ).let { if (patientId == null) it else it and (HospitalizationTable.patientId eq patientId) }
        }
    }

    fun unimported(): List<ReceiptFinding> = unimportedOrders() + conflicts() + missingDays()

    private fun unimportedOrders(): List<ReceiptFinding> {
        val imported = CostInvocationTable.select(CostInvocationTable.id).where { (CostInvocationTable.sourceKind eq CostInvocationSourceKind.オーダー) and (CostInvocationTable.sourceId eq OrderTable.id) }
        return OrderTable.innerJoin(SessionTable, { sessionId }, { id }).selectAll().where {
            // 注射は、実施の記録を取り込む（BR-125）
            visited() and (SessionTable.status inList listOf(SessionStatus.会計待, SessionStatus.会計済)) and (OrderTable.kind neq OrderKind.注射) and (OrderTable.status notInList Orders.CLOSED) and notExists(imported)
        }.map {
            val date = it[SessionTable.scheduledAt].toJstDate()
            ReceiptFinding(it[SessionTable.patientId], ReceiptScope.外来, ReceiptProblemKind.未取込オーダー, "${date.short()} の${it[OrderTable.kind]}のオーダーを、会計に取り込んでいません", date)
        }
    }

    private fun conflicts(): List<ReceiptFinding> {
        val rows = CostSyncConflictTable.innerJoin(CostInvocationTable, { costInvocationId }, { id }).innerJoin(CostSyncRequestTable, { CostInvocationTable.costSyncRequestId }, { id }).selectAll().where {
            ((CostSyncConflictTable.isResolved eq false) and (CostInvocationTable.serviceDate greaterEq from) and (CostInvocationTable.serviceDate lessEq to)).let { if (patientId == null) it else it and (CostSyncRequestTable.patientId eq patientId) }
        }.map { CostInvocationTable.read(it) to it[CostSyncRequestTable.patientId] }
        val inpatient = InpatientCostConflicts.stayOf(rows.map { it.first })
        return rows.map { (invocation, patient) ->
            val scope = if (invocation.id in inpatient) ReceiptScope.入院 else ReceiptScope.外来
            ReceiptFinding(patient, scope, ReceiptProblemKind.未取込オーダー, "${invocation.serviceDate.short()} の費用に、処理していない変更または重複があります", invocation.serviceDate)
        }
    }

    private fun missingDays(): List<ReceiptFinding> {
        val end = minOf(to, AppClock.today().minusDays(1))
        val imported = InpatientAccountings.importedDatesOf(stays.map { it.patientId }.toSet(), from, to)
        return stays.flatMap { stay ->
            (InpatientAccountings.stayingDates(stay, from, end) - imported[stay.patientId].orEmpty()).map { ReceiptFinding(stay.patientId, ReceiptScope.入院, ReceiptProblemKind.未取込オーダー, "${it.short()} の入院の費用を取り込んでいません", it) }
        }
    }

    fun withoutInsurance(): List<ReceiptFinding> {
        val insurances = Hospitalizations.insurancesOf(stays.map { it.id })
        return stays.filter { stay -> insurances[stay.id].orEmpty().none { it.startDate <= listOfNotNull(stay.dischargedOn, to).min() } }
            .map { ReceiptFinding(it.patientId, ReceiptScope.入院, ReceiptProblemKind.入院保険組合せ未登録, "${it.admittedOn} からの入院に、保険組合せが登録されていません") }
    }

    /** 会計に使った保険と公費が、診療日に有効か。会計の後で、期間を直すことがある */
    private fun invalidInsurances(): List<ReceiptFinding> {
        val days = ReceiptLedger.of(month, patientId)
        val groups = ClaimGroups(days.map { it.combinationId })
        val subsidies = PatientPublicSubsidyTable.listByIds(groups.subsidyIds.values.flatten().toSet())
        val names = PublicSubsidyTable.listByIds(subsidies.values.map { it.publicSubsidyId }.toSet()).mapValues { it.value.name }
        return days.filter { groups.isClaimed(it.combinationId) }.flatMap { day ->
            fun finding(kind: ReceiptProblemKind, name: String, period: Period) =
                ReceiptFinding(day.patientId, day.scope, kind, "${day.date.short()} は、「$name」の有効期間（${period.from}～${period.to ?: ""}）に入っていません", day.date, groups.keyOf(day.combinationId))
            val insurance = groups.combinations.getValue(day.combinationId).patientHealthInsuranceId?.let(groups.insurances::getValue)
            listOfNotNull(insurance?.takeIf { day.date !in it.period }?.let { finding(ReceiptProblemKind.保険無効, it.insuranceSystem.name, it.period) }) +
                groups.subsidyIds[day.combinationId].orEmpty().map(subsidies::getValue).filter { day.date !in it.period }.map { finding(ReceiptProblemKind.公費無効, names.getValue(it.publicSubsidyId), it.period) }
        }
    }

    /** 値の記入が必要なコメントに、値がない */
    private fun missingComments(): List<ReceiptFinding> {
        val lacking = CalculationItemTable.innerJoin(CommentMasterTable, { commentMasterId }, { id }).innerJoin(CalculationUnitTable, { CalculationItemTable.calculationUnitId }, { id })
        val isLacking = (CommentMasterTable.needsValue eq true) and (CalculationItemTable.commentValue.isNull() or (CalculationItemTable.commentValue eq ""))
        fun message(text: String) = "コメント「$text」に、記入する値がありません"
        return lacking.innerJoin(SessionAccountingTable, { CalculationUnitTable.sessionAccountingId }, { id }).innerJoin(SessionTable, { SessionAccountingTable.sessionId }, { id }).selectAll().where { visited() and isLacking }.map {
            ReceiptFinding(it[SessionTable.patientId], ReceiptScope.外来, ReceiptProblemKind.必須コメントなし, message(it[CommentMasterTable.text]), it[SessionTable.scheduledAt].toJstDate())
        } + lacking.innerJoin(CostCalendarTable, { CalculationUnitTable.costCalendarId }, { id }).innerJoin(HospitalizationTable, { CostCalendarTable.hospitalizationId }, { id }).selectAll().where { stayed() and isLacking }.map {
            ReceiptFinding(it[HospitalizationTable.patientId], ReceiptScope.入院, ReceiptProblemKind.必須コメントなし, message(it[CommentMasterTable.text]))
        }
    }

    /** 会計で報告した、赤と黄の問題 */
    private fun reported(): List<ReceiptFinding> {
        val isOpen = (AccountingProblemReportTable.isDismissed eq false) and (AccountingProblemReportTable.severity neq AccountingProblemReportSeverity.`青（要確認）`)
        return AccountingProblemReportTable.innerJoin(SessionAccountingTable, { sessionAccountingId }, { id }).innerJoin(SessionTable, { SessionAccountingTable.sessionId }, { id }).selectAll().where { visited() and isOpen }.map {
            ReceiptFinding(it[SessionTable.patientId], ReceiptScope.外来, ReceiptProblemKind.会計の問題, it[AccountingProblemReportTable.message], it[SessionTable.scheduledAt].toJstDate())
        } + AccountingProblemReportTable.innerJoin(CostCalendarTable, { costCalendarId }, { id }).innerJoin(HospitalizationTable, { CostCalendarTable.hospitalizationId }, { id }).selectAll().where { stayed() and isOpen }.map {
            ReceiptFinding(it[HospitalizationTable.patientId], ReceiptScope.入院, ReceiptProblemKind.会計の問題, it[AccountingProblemReportTable.message], it[AccountingProblemReportTable.serviceDate])
        }
    }
}
