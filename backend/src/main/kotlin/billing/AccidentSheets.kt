package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.karte.AccidentCare
import com.sunlightjetrans.kurasecon.medi.karte.AccidentCertificate
import com.sunlightjetrans.kurasecon.medi.karte.AccidentCertificateStatus
import com.sunlightjetrans.kurasecon.medi.karte.AccidentCertificates
import com.sunlightjetrans.kurasecon.medi.karte.AccidentConsents
import com.sunlightjetrans.kurasecon.medi.karte.AccidentDocument
import com.sunlightjetrans.kurasecon.medi.karte.AccidentPaymentRoute
import com.sunlightjetrans.kurasecon.medi.karte.AccidentPaymentRouteCopaymentPayer
import com.sunlightjetrans.kurasecon.medi.karte.AccidentPaymentRouteMethod
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientTrafficAccident
import com.sunlightjetrans.kurasecon.medi.karte.PatientTrafficAccidentStatus
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import com.sunlightjetrans.kurasecon.medi.karte.StaffTable
import com.sunlightjetrans.kurasecon.medi.karte.TrafficAccidents
import com.sunlightjetrans.kurasecon.medi.karte.period
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.innerJoin
import org.jetbrains.exposed.v1.core.isNotNull
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.selectAll

@GraphQLDescription("明細書を作るために、足りないもの（UC-084 A1）")
enum class AccidentMissingKind { 会計が未確定, 計算基準がない, 診断書がない, 診断書が下書き, 同意書がない }

data class AccidentMissing(val kind: AccidentMissingKind, val message: String, @GraphQLDescription("頼む相手") val assignee: String)

/** 事故の分の算定単位と、それを行った日。入院は、日ごとの回数を持つ */
class AccidentUnit(val target: UnitWithItems, val counts: Map<LocalDate, Int>, val accounting: SessionAccounting?) {
    /** 期間の分だけの回数にする */
    fun within(from: LocalDate, to: LocalDate): UnitWithItems? {
        if (accounting != null) return target.takeIf { counts.keys.single() in from..to }
        val times = counts.filterKeys { it in from..to }.values.sum()
        return if (times == 0) null else target.copy(unit = target.unit.copy(times = times))
    }
}

/** 明細書 1 枚にまとめる分。事故、診療月、入外、支払方法の期間が同じもの（BR-335）。計算基準が変わる日でも分ける */
class AccidentSheet(
    val accident: PatientTrafficAccident, val route: AccidentPaymentRoute, val scope: ReceiptScope, val from: LocalDate, val to: LocalDate, val standard: AutoLiabilityStandard?,
    val units: List<UnitWithItems>, val accountings: List<SessionAccounting>, val calendarIds: Set<Long>, val careDates: Set<LocalDate>,
) {
    val month: YearMonth = YearMonth.from(from)
    val isHealthInsurance = route.method == AccidentPaymentRouteMethod.健康保険

    /** 保険会社が一部負担金を払う健康保険（UC-087 A2） */
    val isCopaymentCovered = route.copaymentPayer == AccidentPaymentRouteCopaymentPayer.保険会社

    /** 患者への請求を確定しないと、額が決まらない */
    val needsInvoice = route.method == AccidentPaymentRouteMethod.窓口で全額 || isCopaymentCovered
}

/** 事故の分の費用。いくつもの事故の、期間の分をまとめて 1 回だけ読む（NFR-005） */
class AccidentCosts(private val accidents: Collection<PatientTrafficAccident>, private val from: LocalDate, private val to: LocalDate) {
    private val ids = accidents.map { it.id }.toSet()
    val routes: Map<Long, List<AccidentPaymentRoute>> = TrafficAccidents.routesOf(ids)
    private val accidentOf: Map<Long, Long> = if (ids.isEmpty()) emptyMap() else InsuranceCombinationTable.list { InsuranceCombinationTable.patientTrafficAccidentId inList ids }.associate { it.id to it.patientTrafficAccidentId!! }
    private val standards = AutoLiabilityStandardTable.list { (AutoLiabilityStandardTable.validFrom lessEq to) and (AutoLiabilityStandardTable.validTo.isNull() or (AutoLiabilityStandardTable.validTo greaterEq from)) }
    private val units: Map<Long, List<AccidentUnit>> = load().groupBy { accidentOf.getValue(it.target.unit.insuranceCombinationId) }
    private val inpatientDates by lazy { AccidentCare.inpatientDatesOf(accidents, from, to) }
    val masters: ItemMasters = ItemMasters.of(units.values.flatten().flatMap { it.target.items })

    private fun load(): List<AccidentUnit> {
        if (accidentOf.isEmpty()) return emptyList()
        fun isOwn() = (CalculationUnitTable.insuranceCombinationId inList accidentOf.keys) and (CalculationUnitTable.categoryCode neq Categories.NON_INSURED)
        val outpatient = CalculationUnitTable.innerJoin(SessionAccountingTable, { sessionAccountingId }, { id }).innerJoin(SessionTable, { SessionAccountingTable.sessionId }, { id }).selectAll()
            .where { isOwn() and (SessionTable.scheduledAt greaterEq from.atJst()) and (SessionTable.scheduledAt less to.plusDays(1).atJst()) }
            .map { Triple(CalculationUnitTable.read(it), SessionAccountingTable.read(it), it[SessionTable.scheduledAt].toJstDate()) }
        val inpatient = CalculationUnitTable.innerJoin(CostCalendarTable, { costCalendarId }, { id }).selectAll()
            .where { isOwn() and (CostCalendarTable.yearMonth greaterEq "${YearMonth.from(from)}") and (CostCalendarTable.yearMonth lessEq "${YearMonth.from(to)}") }.map(CalculationUnitTable::read)
        val counts = if (inpatient.isEmpty()) emptyMap() else InpatientAccountings.countsOf(inpatient.map { it.id })
        val items = CalculationUnits.withItems(outpatient.map { it.first } + inpatient).associateBy { it.unit.id }
        return outpatient.map { (unit, accounting, date) -> AccidentUnit(items.getValue(unit.id), mapOf(date to unit.times), accounting) } +
            inpatient.map { unit -> AccidentUnit(items.getValue(unit.id), counts[unit.id].orEmpty().filter { it.count > 0 && it.serviceDate in from..to }.associate { it.serviceDate to it.count }, null) }.filter { it.counts.isNotEmpty() }
    }

    fun standardOn(date: LocalDate) = standards.firstOrNull { date in Period(it.validFrom, it.validTo) }

    /** 月、入外、支払方法の期間ごと。支払方法が確認中の分と、労災の分は、明細書を作らないので含めない */
    fun sheetsOf(accident: PatientTrafficAccident): List<AccidentSheet> {
        val claimed = routes[accident.id].orEmpty().filter { it.method != AccidentPaymentRouteMethod.確認中 && it.method != AccidentPaymentRouteMethod.労災 }
        return claimed.flatMap { route ->
            val dated = units[accident.id].orEmpty().filter { it.target.unit.insuranceCombinationId == route.insuranceCombinationId }
            ReceiptScope.entries.flatMap { scope ->
                dated.filter { (it.accounting != null) == (scope == ReceiptScope.外来) }.flatMap { it.counts.keys }.filter { it in route.period }.map { date -> spanOf(route, date) }.distinct()
                    .map { (first, last) -> sheet(accident, route, scope, first, last) }
            }
        }.sortedWith(compareBy({ it.from }, { it.scope }))
    }

    /** [date] を含む、明細書 1 枚の期間 */
    fun spanOf(route: AccidentPaymentRoute, date: LocalDate): Pair<LocalDate, LocalDate> {
        val month = YearMonth.from(date)
        val standard = standardOn(date).takeIf { route.method != AccidentPaymentRouteMethod.健康保険 }
        return listOfNotNull(month.atDay(1), route.startDate, standard?.validFrom).max() to listOfNotNull(month.atEndOfMonth(), route.endDate, standard?.validTo).min()
    }

    /** 決めた期間の分。[first] と [last] は、支払方法の期間の中にする */
    fun sheet(accident: PatientTrafficAccident, route: AccidentPaymentRoute, scope: ReceiptScope, first: LocalDate, last: LocalDate): AccidentSheet {
        val own = units[accident.id].orEmpty().filter { it.target.unit.insuranceCombinationId == route.insuranceCombinationId && (it.accounting != null) == (scope == ReceiptScope.外来) }
            .mapNotNull { unit -> unit.within(first, last)?.let { unit to it } }
        val dates = own.flatMap { it.first.counts.keys }.filter { it in first..last }.toSet()
        val careDates = if (scope == ReceiptScope.外来) dates else inpatientDates[accident.id].orEmpty().filter { it in first..last }.toSet().ifEmpty { dates }
        return AccidentSheet(accident, route, scope, first, last, standardOn(first).takeIf { route.method != AccidentPaymentRouteMethod.健康保険 }, own.map { it.second }, own.mapNotNull { it.first.accounting }.distinctBy { it.id }, own.mapNotNull { it.first.target.unit.costCalendarId }.toSet(), careDates)
    }
}

/** 明細書を作れるかの判断（UC-084 手順 2、A1）。いくつもの分に使うものを、まとめて読む */
class AccidentSheetChecks(sheets: Collection<AccidentSheet>) {
    private val today = AppClock.today()
    private val accidents = sheets.map { it.accident.id }.toSet()
    val certificates: Map<Long, List<AccidentCertificate>> = if (accidents.isEmpty()) emptyMap() else AccidentCertificates.of(accidents).groupBy { it.patientTrafficAccidentId }
    private val doctors = StaffTable.listByIds(certificates.values.flatten().map { it.doctorId }.toSet())
    private val consents = if (accidents.isEmpty()) emptyList() else AccidentConsents.ofAccidents(accidents)
    private val calendars = sheets.flatMap { it.calendarIds }.toSet()
    private val redDates: Map<Long, List<LocalDate?>> = if (calendars.isEmpty()) emptyMap() else AccountingProblemReportTable.list {
        (AccountingProblemReportTable.costCalendarId inList calendars) and (AccountingProblemReportTable.severity eq AccountingProblemReportSeverity.`赤（確定できない）`)
    }.filter { !it.isDismissed }.groupBy({ it.costCalendarId!! }, { it.serviceDate })
    private val confirmedCalendars = if (calendars.isEmpty()) emptySet() else InvoiceTable.list { InvoiceTable.costCalendarId.isNotNull() and (InvoiceTable.costCalendarId inList calendars) and (InvoiceTable.status eq InvoiceStatus.確定済) }.map { it.costCalendarId!! }.toSet()

    /** 事故の分を行った日を、すべて含む診断書。確定したものだけ */
    fun certificateFor(sheet: AccidentSheet): AccidentCertificate? = certificates[sheet.accident.id].orEmpty().lastOrNull { it.status == AccidentCertificateStatus.確定 && covers(it, sheet) }

    private fun covers(certificate: AccidentCertificate, sheet: AccidentSheet) = sheet.careDates.isNotEmpty() && sheet.careDates.all { it in certificate.periodStart..certificate.periodEnd }

    fun documentsFor(sheet: AccidentSheet): List<AccidentDocument> = if (sheet.isHealthInsurance) listOf(AccidentDocument.診療報酬明細書) else listOf(AccidentDocument.診断書, AccidentDocument.診療報酬明細書)

    /** [insurerId] は、送り先の保険会社。患者に渡すときは空で、同意は要らない */
    fun missingOf(sheet: AccidentSheet, insurerId: Long?): List<AccidentMissing> = buildList {
        if (!isSettled(sheet)) add(AccidentMissing(AccidentMissingKind.会計が未確定, if (sheet.scope == ReceiptScope.外来) "外来の会計が確定していません" else if (sheet.needsInvoice) "入院の請求が確定していません" else "コストカレンダーに赤の問題が残っています", CLERK))
        if (!sheet.isHealthInsurance) {
            if (sheet.standard == null) add(AccidentMissing(AccidentMissingKind.計算基準がない, "診療日に使う自賠責の計算基準が登録されていません", CLERK))
            if (certificateFor(sheet) == null) {
                val draft = certificates[sheet.accident.id].orEmpty().lastOrNull { it.status == AccidentCertificateStatus.下書き && covers(it, sheet) }
                add(
                    if (draft == null) AccidentMissing(AccidentMissingKind.診断書がない, "この期間の診断書がありません", DOCTOR)
                    else AccidentMissing(AccidentMissingKind.診断書が下書き, "診断書を、医師がまだ確定していません", doctors.getValue(draft.doctorId).name),
                )
            }
        }
        if (insurerId != null) {
            val missing = AccidentConsents.missing(consents.filter { it.patientTrafficAccidentId == sheet.accident.id }, insurerId, documentsFor(sheet), today)
            if (missing.isNotEmpty()) add(AccidentMissing(AccidentMissingKind.同意書がない, "${missing.joinToString("と") { "「$it」" }}をこの保険会社に渡すことへの、有効な同意がありません", CLERK))
        }
    }

    /** 入院は、患者への請求から額が決まるときだけ、請求の確定を待つ。保険会社に請求するときは、赤の問題がなければよい */
    private fun isSettled(sheet: AccidentSheet): Boolean = when {
        sheet.scope == ReceiptScope.外来 -> sheet.accountings.all { it.status == SessionAccountingStatus.確定 }
        sheet.needsInvoice -> sheet.calendarIds.all { it in confirmedCalendars }
        else -> sheet.calendarIds.all { id -> redDates[id].orEmpty().none { it == null || it in sheet.from..sheet.to } }
    }

    /** 診療月が終わらず、治療も支払方法も続いている */
    fun isOngoing(sheet: AccidentSheet) = sheet.to >= today && sheet.accident.status == PatientTrafficAccidentStatus.治療中 && sheet.route.endDate.let { it == null || it >= today }

    private companion object {
        const val CLERK = "医事課"
        const val DOCTOR = "医師"
    }
}

/** 明細書の行を作る。行の合計が、そのまま計算の式（BR-322）に入る */
class StatementLines(private val masters: ItemMasters, private val rates: StatementRates) {
    fun of(units: List<UnitWithItems>): List<AccidentStatementLine> = units.flatMap(::linesOf)
        .groupBy { listOf(it.categoryCode, it.statementColumn, it.name, it.points, it.amount, it.remark) }.values.map { same -> same.first().copy(times = same.sumOf { it.times }) }
        .sortedWith(compareBy({ it.categoryCode }, { it.statementColumn }))

    private fun linesOf(target: UnitWithItems): List<AccidentStatementLine> {
        val (unit, all) = target
        val items = all.filter { it.commentMasterId == null && PointCalculator.isCounted(unit, it) }
        val comments = all.filter { it.commentMasterId != null }.map { listOfNotNull(masters.nameOf(it), it.commentValue).joinToString("　") }
        val (yen, pointed) = items.partition { it.unitPrice != null && (it.mealFeeId != null || masters.feeOf(it)?.valueType == AccidentFeeItemValueType.金額) }
        val (medicines, technical) = pointed.partition(::isMedicine)
        // 健康保険では欄を付けていないので、薬と器材だけの算定単位を、薬剤等とする
        val medicinePoints = if (pointed.any { it.statementColumn != null }) unit.medicinePoints else if (technical.isEmpty()) unit.points else 0
        fun line(column: AccidentStatementLineStatementColumn, own: List<CalculationItem>, points: Int): AccidentStatementLine? {
            if (points == 0) return null
            val quantities = own.filter { it.medicineMasterId != null || it.equipmentMasterId != null || it.quantity.compareTo(BigDecimal.ONE) != 0 }.map { "${masters.nameOf(it)} × ${it.quantity.stripTrailingZeros().toPlainString()}" }
            val remark = listOfNotNull(unit.accidentSite?.let { "部位　$it" }) + quantities + comments
            return AccidentStatementLine(0, 0, unit.categoryCode, column, own.joinToString("、", transform = masters::nameOf).take(MAX_NAME), points, null, unit.times, remark.joinToString("、").take(MAX_REMARK).ifEmpty { null }, 1)
        }
        // 点数が両方の欄にまたがらないときは、すべての項目の名前を出す
        return listOfNotNull(
            line(AccidentStatementLineStatementColumn.技術, technical.ifEmpty { pointed }, unit.points - medicinePoints), line(AccidentStatementLineStatementColumn.薬剤等, medicines.ifEmpty { pointed }, medicinePoints),
        ) + yen.map { amountLine(unit, it) }
    }

    private fun isMedicine(item: CalculationItem) = item.statementColumn?.let { it == StatementColumn.薬剤等 } ?: (item.medicineMasterId != null || item.equipmentMasterId != null)

    /** 食事と室料は加算率を掛けた後の額、診察は掛ける前の額（BR-324） */
    private fun amountLine(unit: CalculationUnit, item: CalculationItem): AccidentStatementLine {
        val fee = masters.feeOf(item)
        val column = AccidentStatementLineStatementColumn.valueOf((item.statementColumn ?: if (item.mealFeeId != null) StatementColumn.食事 else StatementColumn.その他).name)
        val price = if (column == AccidentStatementLineStatementColumn.診察 || fee?.usesTechnicalRate == false) item.unitPrice!! else rates.withRate(item.unitPrice!!)
        val isWhole = item.quantity.signum() > 0 && item.quantity.stripTrailingZeros().scale() <= 0
        val (amount, times) = if (isWhole) price to unit.times * item.quantity.intValueExact() else price * item.quantity to unit.times
        return AccidentStatementLine(0, 0, unit.categoryCode, column, masters.nameOf(item).take(MAX_NAME), null, amount.setScale(2, RoundingMode.HALF_UP), times, null, 1)
    }

    companion object {
        private const val MAX_NAME = 300
        private const val MAX_REMARK = 1000

        fun basisOf(lines: List<AccidentStatementLine>): StatementBasis {
            fun points(column: AccidentStatementLineStatementColumn) = lines.filter { it.statementColumn == column }.sumOf { (it.points ?: 0) * it.times }
            fun yen(isOwn: (AccidentStatementLineStatementColumn) -> Boolean) = lines.filter { it.amount != null && isOwn(it.statementColumn) }.fold(BigDecimal.ZERO) { sum, it -> sum + it.amount!! * BigDecimal(it.times) }
            return StatementBasis(points(AccidentStatementLineStatementColumn.技術), points(AccidentStatementLineStatementColumn.薬剤等), yen { it == AccidentStatementLineStatementColumn.診察 }, yen { it != AccidentStatementLineStatementColumn.診察 })
        }
    }
}
