package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.BusinessException
import com.sunlightjetrans.kurasecon.medi.common.ErrorCode
import com.sunlightjetrans.kurasecon.medi.common.FileStorage
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.SimplePdf
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.karte.AccidentCertificate
import com.sunlightjetrans.kurasecon.medi.karte.AccidentCertificateDiseaseTable
import com.sunlightjetrans.kurasecon.medi.karte.AccidentCertificateStatus
import com.sunlightjetrans.kurasecon.medi.karte.AccidentCertificates
import com.sunlightjetrans.kurasecon.medi.karte.AccidentConsents
import com.sunlightjetrans.kurasecon.medi.karte.AccidentDocument
import com.sunlightjetrans.kurasecon.medi.karte.AccidentPaymentRoute
import com.sunlightjetrans.kurasecon.medi.karte.AccidentPaymentRouteCopaymentPayer
import com.sunlightjetrans.kurasecon.medi.karte.AccidentPaymentRouteMethod
import com.sunlightjetrans.kurasecon.medi.karte.AccidentPaymentRouteTable
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitutionTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientFile
import com.sunlightjetrans.kurasecon.medi.karte.PatientFileTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientTrafficAccident
import com.sunlightjetrans.kurasecon.medi.karte.PatientTrafficAccidentTable
import com.sunlightjetrans.kurasecon.medi.karte.TrafficAccidentInsurerRole
import com.sunlightjetrans.kurasecon.medi.karte.TrafficAccidents
import com.sunlightjetrans.kurasecon.medi.karte.period
import com.sunlightjetrans.kurasecon.medi.order.NonInsuredService
import com.sunlightjetrans.kurasecon.medi.order.NonInsuredServiceTable
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.core.or
import tools.jackson.module.kotlin.jacksonObjectMapper
import tools.jackson.module.kotlin.readValue

@GraphQLDescription("作る明細書。期間は、accidentMonths か insurerClaims が返したものを、そのまま渡す")
data class AccidentStatementInput(
    @GraphQLDescription("支払方法の期間") val paymentRouteId: Long, val scope: ReceiptScope,
    @GraphQLDescription("対象の期間。続いた 2 か月をまとめるのは、診断書も 2 か月分のときだけ（BR-335）") val periodStart: LocalDate, val periodEnd: LocalDate,
    @GraphQLDescription("患者が受け取りを病院に任せたとき、請求する相手の自賠責の会社（UC-086 A3）。支払方法が「窓口で全額」のときだけ") val mandatedInsurerId: Long? = null,
    @GraphQLDescription("患者の委任状。患者ファイルに保存したもの。mandatedInsurerId と一緒に渡す。作り直すときに省けば、前の版と同じもの") val mandateFileId: Long? = null,
    @GraphQLDescription("健康保険で診療した事故の分の明細書を求めた保険会社（UC-087 手順 7）。保険会社が一部負担金を払うときは要らない") val recipientInsurerId: Long? = null,
    @GraphQLDescription("作り直すとき、置き換える版。確定すると、その版は「取消済」になる（BR-339）") val replacesId: Long? = null,
)

@GraphQLDescription("明細書に印刷する、送り先、患者、事故、病院。発行したときの内容（NFR-048）")
data class AccidentStatementHeader(
    @GraphQLDescription("送り先。患者に渡すものでは空") val recipientName: String?, val recipientDepartment: String?, val recipientPostalCode: String?, val recipientAddress: String?,
    @GraphQLDescription("事故の受付番号") val claimNumber: String?, @GraphQLDescription("証券番号または証明書番号") val policyNumber: String?, val contactPerson: String?,
    val patientNumber: String, val patientName: String, val patientBirthDate: LocalDate?, val accidentDate: LocalDate, val diseaseNames: List<String>,
    val institutionName: String, val institutionAddress: String, val institutionPhoneNumber: String,
)

data class AccidentStatementView(
    @GraphQLDescription("まだ確定していないものは、番号が 0 で、状態が「作成中」") val statement: AccidentStatement,
    val lines: List<AccidentStatementLine>,
    @GraphQLDescription("A～D と合計。A～D は、示すためだけに四捨五入した額（BR-323）") val amounts: StatementAmounts,
    val header: AccidentStatementHeader,
    @GraphQLDescription("足りないもの。空でなければ確定できない（A1）") val missing: List<AccidentMissing>,
    @GraphQLDescription("文書料の、患者への請求（UC-086 手順 4）。患者に交付する明細書を確定すると作る") val feeInvoice: InvoiceView?,
    @GraphQLDescription("作る前だけ。窓口で全額のとき、この期間の会計の、患者への請求と領収（UC-086 手順 2）") val patientPayment: AccidentPatientPayment? = null,
)

@GraphQLDescription("まとめて作ったときの、1 件ごとの結果（UC-084 A4）")
data class AccidentStatementResult(val paymentRouteId: Long, val scope: ReceiptScope, val periodStart: LocalDate, @GraphQLDescription("作れなかったときは空") val statement: AccidentStatementView?, @GraphQLDescription("作れなかった理由") val reasons: List<String>)

private val json = jacksonObjectMapper()

/** 患者が受け取りを病院に任せたときの、送り先と委任状（UC-086 A3） */
class StatementMandate(val insurerId: Long, val fileId: Long)

/** 作る前の明細書。まだ保存していない（7.4） */
class StatementDraft(val sheet: AccidentSheet, val statement: AccidentStatement, val lines: List<AccidentStatementLine>, val missing: List<AccidentMissing>)

/** いくつもの事故の、期間の分の明細書を計算する。使うものを、まとめて 1 回だけ読む（NFR-005） */
class AccidentStatementWork(val accidents: Collection<PatientTrafficAccident>, from: LocalDate, to: LocalDate) {
    private val ids = accidents.map { it.id }.toSet()
    val costs = AccidentCosts(accidents, from, to)
    val sheets: Map<Long, List<AccidentSheet>> = accidents.associate { it.id to costs.sheetsOf(it) }
    /** 取り消していない明細書 */
    val statements: List<AccidentStatement> = AccidentStatements.live(ids)
    private val feeNames = if (statements.isEmpty()) emptyMap() else
        AccidentStatementLineTable.list { (AccidentStatementLineTable.accidentStatementId inList statements.map { it.id }) and (AccidentStatementLineTable.statementColumn eq AccidentStatementLineStatementColumn.文書料) }.groupBy({ it.accidentStatementId }, { it.name })
    private val checks by lazy { AccidentSheetChecks(sheets.values.flatten()) }
    private val certificates by lazy { checks.certificates.values.flatten().associateBy { it.id } }
    /** 文書料の、すべての版。金額が変わると版が増えるので、名称で選ぶ */
    private val services: List<NonInsuredService> by lazy {
        val chosen = NonInsuredServiceTable.listByIds(sheets.values.flatten().mapNotNull { if (it.isHealthInsurance) costs.standardOn(it.to) else it.standard }.flatMap { listOfNotNull(it.certificateServiceId, it.statementServiceId) }.toSet()).values
        if (chosen.isEmpty()) emptyList() else NonInsuredServiceTable.list { NonInsuredServiceTable.name inList chosen.map { it.name }.distinct() }
    }

    fun routeOf(statement: AccidentStatement): AccidentPaymentRoute = costs.routes.getValue(statement.patientTrafficAccidentId).single { it.id == statement.accidentPaymentRouteId }

    fun certificateFor(sheet: AccidentSheet) = checks.certificateFor(sheet)
    fun isOngoing(sheet: AccidentSheet) = checks.isOngoing(sheet)

    /** 前に作った明細書の期間の、いまの内容。支払方法が切り替わったら、残った期間の分。何も残らなければ空 */
    fun currentOf(statement: AccidentStatement): AccidentSheet? {
        val route = routeOf(statement)
        val last = listOfNotNull(statement.periodEnd, route.endDate).min()
        val first = maxOf(statement.periodStart, route.startDate)
        return if (first > last) null else costs.sheet(accidents.single { it.id == statement.patientTrafficAccidentId }, route, statement.scope, first, last)
    }

    fun linesOf(sheet: AccidentSheet): List<AccidentStatementLine> = StatementLines(costs.masters, ratesOf(sheet)).of(sheet.units)

    private fun ratesOf(sheet: AccidentSheet) = if (sheet.isHealthInsurance) HEALTH_INSURANCE_RATES else sheet.standard?.let { StatementRates(it) } ?: NO_RATES

    /** 自院の基準で決めた料金を、発行した枚数に掛ける。同じ診断書を 2 枚の明細書に付けても、診断書料は 1 回だけ（BR-338） */
    private fun documentLines(sheet: AccidentSheet, certificate: AccidentCertificate?, replacesId: Long?): List<AccidentStatementLine> {
        // 健康保険の計算には使わないが、文書料は自院の基準で決めている
        val standard = (if (sheet.isHealthInsurance) costs.standardOn(sheet.to) else sheet.standard) ?: return emptyList()
        fun line(serviceId: Long): AccidentStatementLine {
            val chosen = services.single { it.id == serviceId }
            val service = services.firstOrNull { it.name == chosen.name && sheet.to in Period(it.validFrom, it.validTo) } ?: chosen
            return AccidentStatementLine(0, 0, null, AccidentStatementLineStatementColumn.文書料, service.name, null, service.priceWithTax.setScale(2, RoundingMode.HALF_UP), 1, null, 1)
        }
        val certificateLine = certificate?.let { line(standard.certificateServiceId) }
        val isCharged = certificateLine != null && statements.any { other ->
            other.id != replacesId && other.patientTrafficAccidentId == sheet.accident.id && certificateLine.name in feeNames[other.id].orEmpty() &&
                other.accidentCertificateId?.let(certificates::get)?.let { Period(it.periodStart, it.periodEnd).overlaps(Period(certificate.periodStart, certificate.periodEnd)) } == true
        }
        return listOfNotNull(certificateLine.takeIf { !isCharged }, standard.statementServiceId?.let(::line))
    }

    private val patientInvoices: Map<Long, InvoiceView> by lazy {
        val own = sheets.values.flatten().filter { it.needsInvoice }
        val accountings = own.flatMap { sheet -> sheet.accountings.map { it.id } }
        val calendars = own.flatMap { it.calendarIds }
        if (own.isEmpty()) emptyMap() else Invoices.view(InvoiceTable.list { ((InvoiceTable.sessionAccountingId inList accountings) or (InvoiceTable.costCalendarId inList calendars)) and (InvoiceTable.status neq InvoiceStatus.取消済) }).associateBy { it.invoice.id }
    }

    private val copayments: Map<Long, List<InsurerCopayment>> by lazy { InsurerCopayments.of(patientInvoices.keys) }

    private fun invoicesOf(sheet: AccidentSheet): List<InvoiceView> {
        val accountings = sheet.accountings.map { it.id }.toSet()
        return patientInvoices.values.filter { it.invoice.sessionAccountingId in accountings || it.invoice.costCalendarId in sheet.calendarIds }
    }

    /** 会計を確定したときの、保険会社が払う一部負担金（BR-353） */
    fun copaymentOf(sheet: AccidentSheet): BigDecimal =
        if (!sheet.isCopaymentCovered) BigDecimal.ZERO else invoicesOf(sheet).flatMap { copayments[it.invoice.id].orEmpty() }.filter { it.accidentPaymentRouteId == sheet.route.id }.fold(BigDecimal.ZERO) { sum, it -> sum + it.amount }

    /** UC-086 手順 2：窓口で全額のとき、その分の会計の、患者への請求と領収 */
    fun patientPaymentOf(sheet: AccidentSheet): AccidentPatientPayment? {
        if (sheet.route.method != AccidentPaymentRouteMethod.窓口で全額) return null
        val own = invoicesOf(sheet)
        fun total(amount: (InvoiceView) -> BigDecimal) = own.fold(BigDecimal.ZERO) { sum, it -> sum + amount(it) }
        return AccidentPatientPayment(total { it.amount }, total { it.paidAmount }, total { it.insurerPaidAmount }, total { it.balance })
    }

    fun draft(sheet: AccidentSheet, replaced: AccidentStatement? = null, mandate: StatementMandate? = null, recipientId: Long? = null): StatementDraft {
        val route = sheet.route
        val purpose = if (mandate != null) AccidentStatementPurpose.委任による請求 else AccidentStatements.purposeOf(route)
        val insurerId = mandate?.insurerId ?: route.trafficAccidentInsurerId ?: recipientId
        val certificate = checks.certificateFor(sheet).takeIf { !sheet.isHealthInsurance }
        val rates = ratesOf(sheet)
        val lines = (linesOf(sheet) + documentLines(sheet, certificate, replaced?.id)).mapIndexed { i, it -> it.copy(sortOrder = i + 1) }
        val basis = StatementLines.basisOf(lines)
        val totals = basis.totals(rates)
        // 写しは診療費の請求ではないので、文書料だけを請求する（Q-366）
        val fees = AccidentStatements.feesOf(lines)
        val billed = if (sheet.isHealthInsurance) (copaymentOf(sheet) + fees).setScale(0, RoundingMode.HALF_UP) else totals.total
        val statement = AccidentStatement(
            0, sheet.accident.id, route.id, purpose, insurerId, (replaced?.version ?: 0) + 1, replaced?.id, sheet.scope, sheet.from, sheet.to, sheet.careDates.size, certificate?.id, sheet.standard?.id,
            rates.technicalUnitPrice, rates.medicineUnitPrice, rates.technicalRatePercent, basis.technicalPoints, basis.medicinePoints, basis.examination, totals.technical, totals.medicine, totals.examination, totals.other,
            totals.total, billed, AccidentStatementStatus.作成中, false, header = "", mandateFileId = mandate?.fileId,
        )
        return StatementDraft(sheet, statement, lines, checks.missingOf(sheet, insurerId))
    }

    private companion object {
        /** 健康保険は、1 点 10 円で、加算率を使わない（BR-354） */
        val HEALTH_INSURANCE_RATES = StatementRates(BigDecimal.TEN, BigDecimal.TEN, 0)

        /** 計算基準がまだないとき。金額は 0 円になり、確定できない */
        val NO_RATES = StatementRates(BigDecimal.ZERO, BigDecimal.ZERO, 0)
    }
}

/** 自賠責の診療報酬明細書（UC-084） */
object AccidentStatements {
    fun live(accidentIds: Collection<Long>): List<AccidentStatement> = if (accidentIds.isEmpty()) emptyList() else
        AccidentStatementTable.list { (AccidentStatementTable.patientTrafficAccidentId inList accidentIds) and (AccidentStatementTable.status neq AccidentStatementStatus.取消済) }.sortedWith(compareBy({ it.periodStart }, { it.id }))

    fun isSameSheet(statement: AccidentStatement, sheet: AccidentSheet) =
        statement.accidentPaymentRouteId == sheet.route.id && statement.scope == sheet.scope && Period(statement.periodStart, statement.periodEnd).overlaps(Period(sheet.from, sheet.to))

    /** 明細書を作る支払方法か */
    fun canMake(route: AccidentPaymentRoute) = purposeFor(route) != null

    fun purposeOf(route: AccidentPaymentRoute): AccidentStatementPurpose = purposeFor(route) ?: reject("支払方法が「${route.method}」の期間の明細書は作れません", "BR-334")

    private fun purposeFor(route: AccidentPaymentRoute): AccidentStatementPurpose? = when (route.method) {
        AccidentPaymentRouteMethod.一括対応 -> AccidentStatementPurpose.一括対応の請求
        AccidentPaymentRouteMethod.窓口で全額 -> AccidentStatementPurpose.患者に交付
        AccidentPaymentRouteMethod.健康保険 -> if (route.copaymentPayer == AccidentPaymentRouteCopaymentPayer.保険会社) AccidentStatementPurpose.一部負担金の請求 else AccidentStatementPurpose.第三者行為の写し
        else -> null
    }

    fun amountsOf(statement: AccidentStatement) = StatementTotals(statement.technicalTotal, statement.medicineTotal, statement.examinationTotal, statement.otherTotal).rounded()

    fun view(statements: List<AccidentStatement>): List<AccidentStatementView> {
        val lines = if (statements.isEmpty()) emptyMap() else AccidentStatementLineTable.list { AccidentStatementLineTable.accidentStatementId inList statements.map { it.id } }.sortedBy { it.sortOrder }.groupBy { it.accidentStatementId }
        val handed = statements.filter { it.purpose == AccidentStatementPurpose.患者に交付 }.map { it.id }
        val fees = if (handed.isEmpty()) emptyMap() else Invoices.view(StatementFees.ofStatements(handed)).associateBy { it.invoice.accidentStatementId }
        return statements.map { AccidentStatementView(it, lines[it.id].orEmpty(), amountsOf(it), json.readValue<AccidentStatementHeader>(it.header), emptyList(), fees[it.id]) }
    }

    private class Prepared(val draft: StatementDraft, val replaced: AccidentStatement?, val header: AccidentStatementHeader, val patientPayment: AccidentPatientPayment?) {
        fun view() = AccidentStatementView(draft.statement, draft.lines, amountsOf(draft.statement), header, draft.missing, null, patientPayment)
    }

    fun preview(input: AccidentStatementInput): AccidentStatementView = prepare(input).view()

    private fun prepare(input: AccidentStatementInput): Prepared {
        val route = AccidentPaymentRouteTable.get(input.paymentRouteId)
        val accident = PatientTrafficAccidentTable.get(route.patientTrafficAccidentId)
        purposeOf(route)
        // 患者は、治療の途中でも、払うたびに請求できる（BR-347）
        val isByPatient = route.method == AccidentPaymentRouteMethod.窓口で全額
        if (input.mandatedInsurerId != null && !isByPatient) reject("受け取りを任されて請求できるのは、支払方法が「窓口で全額」のときだけです", "BR-349")
        if (isByPatient && input.periodEnd > AppClock.today()) reject("期間の末日を、今日までの日付にしてください", "BR-347")
        if (input.periodStart > input.periodEnd) reject("期間の末日が、初日より前です")
        if (input.periodStart !in route.period || input.periodEnd !in route.period) reject("期間を、支払方法の期間（${route.startDate}～${route.endDate ?: ""}）の中にしてください", "BR-335")
        if (YearMonth.from(input.periodStart).plusMonths(1) < YearMonth.from(input.periodEnd)) reject("1 枚の明細書にまとめられるのは、続いた 2 か月までです", "BR-335")
        val work = AccidentStatementWork(listOf(accident), YearMonth.from(input.periodStart).atDay(1), YearMonth.from(input.periodEnd).atEndOfMonth())
        val replaced = input.replacesId?.let(AccidentStatementTable::get)
        if (replaced != null) requireReplaceable(replaced, route, input)
        val mandate = input.mandatedInsurerId?.let { mandateOf(accident, it, input.mandateFileId ?: replaced?.mandateFileId) }
        requireWholePeriod(work, route, input, isFree = isByPatient)
        val sheet = work.costs.sheet(accident, route, input.scope, input.periodStart, input.periodEnd)
        if (sheet.units.isEmpty()) reject("この期間に、${input.scope}の事故の分の会計がありません")
        val other = work.statements.firstOrNull { it.id != replaced?.id && isSameSheet(it, sheet) }
        if (other != null) reject("${other.periodStart}～${other.periodEnd} の明細書が、すでにあります。会計が変わったときは、その明細書の新しい版を作ってください", "BR-339")
        val recipientId = (input.recipientInsurerId ?: replaced?.trafficAccidentInsurerId)?.takeIf { sheet.isHealthInsurance }?.also { TrafficAccidents.insurerOf(accident.id, it) }
        val draft = work.draft(sheet, replaced, mandate, recipientId)
        if (replaced != null && replaced.purpose != draft.statement.purpose && replaced.status != AccidentStatementStatus.確定) reject("すでに渡した明細書は、目的を変えられません", "BR-339")
        return Prepared(draft, replaced, headerOf(accident, draft.statement), work.patientPaymentOf(sheet))
    }

    /** UC-086 A3：相手の自賠責の会社と、患者の委任状 */
    private fun mandateOf(accident: PatientTrafficAccident, insurerId: Long, fileId: Long?): StatementMandate {
        if (TrafficAccidents.insurerOf(accident.id, insurerId).role != TrafficAccidentInsurerRole.相手の自賠責) reject("受け取りを任されたときの送り先は、相手の自賠責の会社にしてください", "BR-349")
        if (fileId == null) reject("患者の委任状を、患者ファイルに保存して選んでください", "BR-349")
        if (PatientFileTable.get(fileId).patientId != accident.patientId) reject("ほかの患者のファイルです")
        return StatementMandate(insurerId, fileId)
    }

    /** 1 か月分をすべて入れる。[isFree] なら、月の中で区切ってよい。計算基準が月の途中で変わるときは、その日で分ける */
    private fun requireWholePeriod(work: AccidentStatementWork, route: AccidentPaymentRoute, input: AccidentStatementInput, isFree: Boolean) {
        val first = work.costs.spanOf(route, input.periodStart)
        val last = work.costs.spanOf(route, input.periodEnd)
        if (!isFree && (input.periodStart != first.first || input.periodEnd != last.second)) reject("期間を、${first.first}～${last.second} にしてください。明細書は、診療月ごとに作ります", "BR-335")
        if (first == last) return
        if (work.costs.standardOn(input.periodStart)?.id != work.costs.standardOn(input.periodEnd)?.id) reject("期間の途中で計算基準が変わるので、分けて作ってください", "BR-335")
        val covers = AccidentCertificates.of(listOf(route.patientTrafficAccidentId)).any { it.periodStart <= first.second && it.periodEnd >= last.first && it.status == AccidentCertificateStatus.確定 }
        if (!covers) reject("2 か月分をまとめられるのは、診断書も 2 か月分のときだけです", "BR-335")
    }

    private fun requireReplaceable(replaced: AccidentStatement, route: AccidentPaymentRoute, input: AccidentStatementInput) {
        if (replaced.accidentPaymentRouteId != route.id || replaced.scope != input.scope) reject("置き換える明細書と、支払方法の期間か入外が違います", "BR-339")
        when (replaced.status) {
            AccidentStatementStatus.取消済 -> reject("この版は、すでに新しい版に置き換えられています", "BR-339")
            AccidentStatementStatus.一部入金, AccidentStatementStatus.入金済 -> reject("入金のある明細書は置き換えられません。先に入金を取り消すか、差額の扱いを選んでください", "BR-339")
            else -> Unit
        }
    }

    private fun headerOf(accident: PatientTrafficAccident, statement: AccidentStatement): AccidentStatementHeader {
        val patient = PatientTable.get(accident.patientId)
        val institution = MedicalInstitutionTable.get(institutionId())
        val insurer = statement.trafficAccidentInsurerId?.let { id -> TrafficAccidents.insurersOf(listOf(accident.id)).single { it.accidentInsurer.id == id } }
        // 診断書と同じ傷病名にする
        val diseases = statement.accidentCertificateId?.let { id -> AccidentCertificateDiseaseTable.list { AccidentCertificateDiseaseTable.accidentCertificateId eq id }.sortedBy { it.sortOrder }.map { it.displayName } }
            ?: AccidentCertificates.diseasesOf(accident).filter { it.startDate <= statement.periodEnd }.map { it.displayName }
        return AccidentStatementHeader(
            insurer?.autoInsurer?.name, insurer?.autoInsurer?.department, insurer?.autoInsurer?.postalCode, insurer?.autoInsurer?.address, insurer?.accidentInsurer?.claimNumber, insurer?.accidentInsurer?.policyNumber, insurer?.accidentInsurer?.contactPerson,
            patient.patientNumber, patient.name, patient.birthDate, accident.accidentDate, diseases, institution.name, institution.address, institution.phoneNumber,
        )
    }

    /** 手順 5・6 */
    fun confirm(input: AccidentStatementInput, storage: FileStorage): AccidentStatementView {
        val accidentId = AccidentPaymentRouteTable.get(input.paymentRouteId).patientTrafficAccidentId
        PatientTrafficAccidentTable.lock(accidentId)
        input.replacesId?.let(AccidentStatementTable::lock)
        val prepared = prepare(input)
        val draft = prepared.draft
        if (draft.sheet.isHealthInsurance && draft.statement.trafficAccidentInsurerId == null) reject("明細書を渡す保険会社を選んでください", "BR-340")
        if (draft.missing.isNotEmpty()) {
            val rule = if (draft.missing.any { it.kind == AccidentMissingKind.同意書がない }) "BR-340" else null
            throw BusinessException(ErrorCode.INVALID, draft.missing.map { "${it.message}（担当：${it.assignee}）" }, rule)
        }
        if (draft.sheet.route.method != AccidentPaymentRouteMethod.窓口で全額 && draft.sheet.isTreatmentMonthOpen()) reject("診療月が終わってから、明細書を作ってください")
        requireImported(draft.sheet)
        prepared.replaced?.let { AccidentStatementTable.save(it.copy(status = AccidentStatementStatus.取消済)) }
        val now = AppClock.now()
        val saved = AccidentStatementTable.add(draft.statement.copy(status = AccidentStatementStatus.確定, confirmedBy = actor().staffId, confirmedAt = now, header = json.writeValueAsString(prepared.header)))
        val lines = draft.lines.map { it.copy(accidentStatementId = saved.id) }
        AccidentStatementLineTable.addAll(lines)
        StatementFees.follow(draft.sheet.accident.patientId, prepared.replaced, saved, lines)
        val view = AccidentStatementView(saved, lines, amountsOf(saved), prepared.header, emptyList(), null)
        val stored = storage.save(institutionId(), "application/pdf", SimplePdf.of(if (draft.sheet.isHealthInsurance) "交通事故（第三者行為）の診療報酬明細書（${saved.scope}）" else "自動車損害賠償責任保険診療報酬明細書（${saved.scope}）", printed(view)).inputStream())
        val file = PatientFileTable.add(PatientFile(0, draft.sheet.accident.patientId, null, "${if (draft.sheet.isHealthInsurance) "事故の分の明細書" else "自賠責の明細書"} ${draft.sheet.month} ${saved.scope}（第 ${saved.version} 版）", null, stored.mimeType, stored.key, now))
        return view(listOf(AccidentStatementTable.save(saved.copy(patientFileId = file.id)))).single()
    }

    /** 請求の目的が、今の支払方法に合うか。支払方法を切り替えると、変わることがある */
    private fun fits(statement: AccidentStatement, route: AccidentPaymentRoute) =
        if (statement.purpose == AccidentStatementPurpose.委任による請求) route.method == AccidentPaymentRouteMethod.窓口で全額 else statement.purpose == purposeFor(route) && (statement.trafficAccidentInsurerId == route.trafficAccidentInsurerId || route.trafficAccidentInsurerId == null)

    /** UC-088 A1：切り替えて、新しい版を作れなくなった明細書を取り消す */
    fun cancel(id: Long): AccidentStatement {
        val statement = AccidentStatementTable.get(id)
        val accident = PatientTrafficAccidentTable.lock(statement.patientTrafficAccidentId)
        val locked = AccidentStatementTable.lock(id)
        if (locked.status == AccidentStatementStatus.取消済) reject("この明細書は、すでに取り消されています", "BR-339")
        if (StatementCollections.of(listOf(locked))[id]?.paidAmount?.signum()?.let { it != 0 } == true) reject("入金のある明細書は取り消せません。先に入金を取り消してください", "BR-339")
        if (locked.shortfallInvoiceId != null) reject("差額を患者に請求しています。先に、差額の扱いを変えてください", "BR-341")
        val work = AccidentStatementWork(listOf(accident), locked.periodStart, locked.periodEnd)
        val hasRest = work.currentOf(locked)?.units?.isNotEmpty() == true
        if (hasRest && fits(locked, work.routeOf(locked))) reject("この明細書は、新しい版を作れます。取り消さずに、作り直してください", "BR-339")
        StatementFees.cancel(locked)
        return AccidentStatementTable.save(locked.copy(status = AccidentStatementStatus.取消済))
    }

    private fun AccidentSheet.isTreatmentMonthOpen() = AccidentSheetChecks(listOf(this)).isOngoing(this)

    /** 入院の費用に、取り込んでいない日があれば、請求が漏れる */
    private fun requireImported(sheet: AccidentSheet) {
        if (sheet.scope != ReceiptScope.入院) return
        val missing = sheet.careDates - InpatientAccountings.importedDates(sheet.accident.patientId, sheet.from, sheet.to)
        if (missing.isNotEmpty()) reject("費用を取り込んでいない日があります：${missing.sorted().joinToString("、")}")
    }

    /** A4：1 件ずつ作り、作れなかったものは理由を残して続ける */
    fun confirmAll(inputs: List<AccidentStatementInput>, storage: FileStorage): List<AccidentStatementResult> = inputs.map { input ->
        // 断る理由は、書き込む前にすべて確かめるので、前の 1 件までは残る
        try {
            AccidentStatementResult(input.paymentRouteId, input.scope, input.periodStart, confirm(input, storage), emptyList())
        } catch (e: BusinessException) {
            AccidentStatementResult(input.paymentRouteId, input.scope, input.periodStart, null, e.reasons)
        }
    }

    /** BR-340、NFR-049：保険会社に渡すものは、読み出す直前に同意を確かめる */
    fun requireConsent(statement: AccidentStatement, on: LocalDate) {
        val insurerId = statement.trafficAccidentInsurerId ?: return
        AccidentConsents.require(statement.patientTrafficAccidentId, insurerId, listOfNotNull(AccidentDocument.診断書.takeIf { statement.accidentCertificateId != null }, AccidentDocument.診療報酬明細書), on)
    }

    fun recordSent(id: Long, on: LocalDate): AccidentStatement {
        val statement = AccidentStatementTable.lock(id)
        val isForPatient = statement.purpose == AccidentStatementPurpose.患者に交付
        val done = if (isForPatient) AccidentStatementStatus.交付済 else AccidentStatementStatus.送付済
        if (statement.status != AccidentStatementStatus.確定 && statement.status != done) reject("「${statement.status}」の明細書の${if (isForPatient) "交付日" else "送付日"}は登録できません")
        if (on > AppClock.today()) reject("日付が未来です")
        if (on < statement.confirmedAt!!.toLocalDate()) reject("明細書を確定した日より後の日付にしてください")
        requireConsent(statement, on)
        return AccidentStatementTable.save(statement.copy(status = done, sentOn = on, dueOn = if (isForPatient) null else YearMonth.from(on).plusMonths(1).atEndOfMonth()))
    }

    fun changeDueDate(id: Long, on: LocalDate): AccidentStatement {
        val statement = AccidentStatementTable.lock(id)
        if (statement.status != AccidentStatementStatus.送付済 && statement.status != AccidentStatementStatus.一部入金) reject("入金を待っている明細書だけ、入金予定日を変えられます", "BR-337")
        if (on < statement.sentOn) reject("入金予定日が、送付日より前です", "BR-337")
        return AccidentStatementTable.save(statement.copy(dueOn = on))
    }

    /** A2：会計が変わったら、確定した明細書と比べ、「請求後変更」の印を付ける。元に戻れば外す */
    fun review(patientId: Long) {
        val accidents = TrafficAccidents.of(patientId)
        if (accidents.isEmpty()) return
        val statements = live(accidents.map { it.id })
        if (statements.isEmpty()) return
        val work = AccidentStatementWork(accidents, statements.minOf { it.periodStart }, statements.maxOf { it.periodEnd })
        val lines = AccidentStatementLineTable.list { AccidentStatementLineTable.accidentStatementId inList statements.map { it.id } }.groupBy { it.accidentStatementId }
        fun content(all: List<AccidentStatementLine>) = all.filter { it.statementColumn != AccidentStatementLineStatementColumn.文書料 }.map { listOf(it.categoryCode, it.statementColumn, it.name, it.points, it.amount?.stripTrailingZeros(), it.times, it.remark) }.toSet()
        for (statement in statements) {
            val current = work.currentOf(statement)
            val isChanged = current == null || !fits(statement, work.routeOf(statement)) || current.from != statement.periodStart || current.to != statement.periodEnd || current.careDates.size != statement.actualDays || content(work.linesOf(current)) != content(lines[statement.id].orEmpty()) ||
                (current.isCopaymentCovered && work.copaymentOf(current).compareTo(statement.billedAmount - feesOf(lines[statement.id].orEmpty())) != 0)
            if (isChanged != statement.needsRevision) AccidentStatementTable.overwrite(statement.copy(needsRevision = isChanged))
        }
    }

    fun feesOf(lines: List<AccidentStatementLine>) = lines.filter { it.statementColumn == AccidentStatementLineStatementColumn.文書料 }.fold(BigDecimal.ZERO) { sum, it -> sum + it.amount!! * BigDecimal(it.times) }

    private fun printed(view: AccidentStatementView): List<String> {
        val statement = view.statement
        val header = view.header
        fun yen(value: BigDecimal) = "%,d 円".format(value.setScale(0, RoundingMode.HALF_UP).toLong())
        return listOfNotNull(
            header.recipientName?.let { "$it　${header.recipientDepartment ?: ""}　御中" }, header.claimNumber?.let { "事故の受付番号　$it" }, header.policyNumber?.let { "証明書番号　$it" },
            "氏名　${header.patientName}（${header.patientNumber}）", "生年月日　${header.patientBirthDate ?: ""}", "受傷日　${header.accidentDate}", "傷病名　${header.diseaseNames.joinToString("、")}",
            "診療期間　${statement.periodStart}～${statement.periodEnd}　実日数 ${statement.actualDays} 日", "",
        ) + view.lines.map { line ->
            "${line.categoryCode ?: "　"}　${line.statementColumn}　${line.name}　${line.points?.let { "$it 点" } ?: "${line.amount!!.stripTrailingZeros().toPlainString()} 円"} × ${line.times}" + (line.remark?.let { "　（$it）" } ?: "")
        } + listOf(
            "", "技術の単価 ${statement.technicalUnitPrice.toPlainString()} 円　薬剤等の単価 ${statement.medicineUnitPrice.toPlainString()} 円　加算率 ${statement.technicalRatePercent}%",
            "A 技術　${statement.technicalPoints} 点　${yen(view.amounts.technical)}", "B 薬剤等　${statement.medicinePoints} 点　${yen(view.amounts.medicine)}", "C 診察　${yen(view.amounts.examination)}", "D その他　${yen(view.amounts.other)}",
            "合計　${yen(statement.totalAmount)}", "請求額　${yen(statement.billedAmount)}", "", "${statement.confirmedAt?.toLocalDate() ?: ""}", header.institutionAddress, "${header.institutionName}　${header.institutionPhoneNumber}",
        )
    }
}
