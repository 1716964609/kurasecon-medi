package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.FileStorage
import com.sunlightjetrans.kurasecon.medi.common.parseYearMonth
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.karte.AccidentCertificate
import com.sunlightjetrans.kurasecon.medi.karte.AccidentCertificateDocument
import com.sunlightjetrans.kurasecon.medi.karte.AccidentCertificateTable
import com.sunlightjetrans.kurasecon.medi.karte.AccidentCertificates
import com.sunlightjetrans.kurasecon.medi.karte.AccidentInsurerView
import com.sunlightjetrans.kurasecon.medi.karte.AccidentPaymentRoute
import com.sunlightjetrans.kurasecon.medi.karte.AccidentPaymentRouteMethod
import com.sunlightjetrans.kurasecon.medi.karte.AccidentPaymentRouteTable
import com.sunlightjetrans.kurasecon.medi.karte.AutoInsurer
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientTrafficAccident
import com.sunlightjetrans.kurasecon.medi.karte.PatientTrafficAccidentTable
import com.sunlightjetrans.kurasecon.medi.karte.TrafficAccidentInsurerTable
import com.sunlightjetrans.kurasecon.medi.karte.TrafficAccidents
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNotNull
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.core.notInList
import org.jetbrains.exposed.v1.core.or

@GraphQLDescription("事故の、診療月、入外、支払方法の期間ごとの分。明細書があれば、その 1 枚が 1 行になる")
data class AccidentMonth(
    @GraphQLDescription("診療月。2 か月分の明細書では、初めの月") val treatmentMonth: String, val scope: ReceiptScope,
    @GraphQLDescription("支払方法の期間") val route: AccidentPaymentRoute, @GraphQLDescription("支払う保険会社の名称") val insurerName: String?,
    @GraphQLDescription("明細書の対象の期間") val periodStart: LocalDate, val periodEnd: LocalDate, val actualDays: Int,
    @GraphQLDescription("A～D と合計。明細書を作っていなければ、いまの会計から計算した額。文書料を含む") val amounts: StatementAmounts,
    @GraphQLDescription("相手に請求する額") val billedAmount: BigDecimal,
    @GraphQLDescription("この期間の、確定した診断書") val certificate: AccidentCertificate?,
    @GraphQLDescription("作った明細書。取り消したものは含まない") val statement: AccidentStatement?,
    @GraphQLDescription("請求後変更のとき、いまの会計で作り直した請求額（UC-084 A2）") val revisedAmount: BigDecimal?,
    @GraphQLDescription("請求後変更のとき、作り直した請求額から、前の請求額を引いた差額") val difference: BigDecimal?,
    @GraphQLDescription("明細書を作るために、足りないもの。明細書があれば空（A1）") val missing: List<AccidentMissing>,
    @GraphQLDescription("診療中の月か。診療月が終わるか、治療か支払方法の期間が終わるまで、明細書は作れない。窓口で全額では、診療中でも、今日までの分を作れる（BR-347）") val isOngoing: Boolean,
    @GraphQLDescription("保険会社からの入金と、差額（UC-085）。明細書がないものと、患者に渡すものでは空") val collection: StatementCollection?,
    @GraphQLDescription("窓口で全額のとき、この期間の会計の、患者への請求と領収（UC-086 手順 2）。ほかの支払方法では空") val patientPayment: AccidentPatientPayment?,
)

@GraphQLDescription("保険会社への請求の一覧の 1 行（UC-084 手順 2）")
data class InsurerClaim(
    val patient: Patient, val accident: PatientTrafficAccident, @GraphQLDescription("送り先") val insurer: AutoInsurer, @GraphQLDescription("事故の受付番号") val claimNumber: String?,
    val month: AccidentMonth,
    @GraphQLDescription("診療月の翌月末を過ぎても、まだ送っていないか（BR-336）") val isLate: Boolean,
)

@GraphQLDescription("保険会社に送る 1 通分（UC-084 手順 6）")
data class InsurerMailing(
    @GraphQLDescription("送付状の宛先。明細書を確定したときの内容") val recipientName: String, val recipientDepartment: String?, val recipientPostalCode: String?, val recipientAddress: String?,
    val institutionName: String, val institutionAddress: String, val institutionPhoneNumber: String,
    val statements: List<AccidentStatementView>, @GraphQLDescription("一緒に送る診断書") val certificates: List<AccidentCertificateDocument>, @GraphQLDescription("請求額の合計") val totalAmount: BigDecimal,
)

/** 月ごとの一覧。画面 S41 と S42 で同じ判断を使う */
object AccidentClaimMonths {
    fun of(accident: PatientTrafficAccident): List<AccidentMonth> {
        val today = AppClock.today()
        return rowsOf(AccidentStatementWork(listOf(accident), accident.firstVisitOn, maxOf(accident.firstVisitOn, today)))[accident.id].orEmpty()
    }

    /** 事故ごとの行。明細書がある分は、明細書を 1 行にする */
    fun rowsOf(work: AccidentStatementWork): Map<Long, List<AccidentMonth>> {
        val names = TrafficAccidents.insurersOf(work.accidents.map { it.id }).associate { it.accidentInsurer.id to it.autoInsurer.name }
        val certificateIds = work.statements.mapNotNull { it.accidentCertificateId }.toSet()
        val certificates = AccidentCertificateTable.listByIds(certificateIds)
        val collections = StatementCollections.of(work.statements)
        return work.accidents.associate { accident ->
            val statements = work.statements.filter { it.patientTrafficAccidentId == accident.id }
            val made = statements.map { ofStatement(work, it, names, certificates, collections[it.id]) }
            val pending = work.sheets.getValue(accident.id).filter { AccidentStatements.canMake(it.route) }.flatMap { restOf(work, it, statements) }.map { sheet ->
                val draft = work.draft(sheet)
                AccidentMonth(
                    "${sheet.month}", sheet.scope, sheet.route, sheet.route.trafficAccidentInsurerId?.let(names::get), sheet.from, sheet.to, draft.statement.actualDays, AccidentStatements.amountsOf(draft.statement), draft.statement.billedAmount,
                    work.certificateFor(sheet), null, null, null, draft.missing, work.isOngoing(sheet), null, work.patientPaymentOf(sheet),
                )
            }
            accident.id to (made + pending).sortedWith(compareBy({ it.periodStart }, { it.scope }))
        }
    }

    /** 明細書をまだ作っていない期間。窓口で全額では、月の中で区切って作るので、残りの日が出る（BR-347） */
    private fun restOf(work: AccidentStatementWork, sheet: AccidentSheet, statements: List<AccidentStatement>): List<AccidentSheet> {
        val isByPatient = sheet.route.method == AccidentPaymentRouteMethod.窓口で全額
        val last = if (isByPatient) minOf(sheet.to, AppClock.today()) else sheet.to
        val made = statements.filter { AccidentStatements.isSameSheet(it, sheet) }.sortedBy { it.periodStart }
        if (made.isEmpty() && last == sheet.to) return listOf(sheet)
        val starts = listOf(sheet.from) + made.map { it.periodEnd.plusDays(1) }
        val ends = made.map { it.periodStart.minusDays(1) } + last
        return starts.zip(ends).filter { (from, to) -> from <= to }.map { (from, to) -> work.costs.sheet(sheet.accident, sheet.route, sheet.scope, from, to) }.filter { it.units.isNotEmpty() }
    }

    private fun ofStatement(work: AccidentStatementWork, statement: AccidentStatement, names: Map<Long, String>, certificates: Map<Long, AccidentCertificate>, collection: StatementCollection?): AccidentMonth {
        val current = work.currentOf(statement)
        val mandate = statement.mandateFileId?.let { StatementMandate(statement.trafficAccidentInsurerId!!, it) }
        val revised = if (statement.needsRevision) current?.takeIf { it.units.isNotEmpty() }?.let { work.draft(it, statement, mandate, statement.trafficAccidentInsurerId).statement.billedAmount } ?: BigDecimal.ZERO else null
        return AccidentMonth(
            "${YearMonth.from(statement.periodStart)}", statement.scope, work.routeOf(statement), statement.trafficAccidentInsurerId?.let(names::get), statement.periodStart, statement.periodEnd, statement.actualDays, AccidentStatements.amountsOf(statement),
            statement.billedAmount, statement.accidentCertificateId?.let(certificates::get), statement, revised, revised?.let { it - statement.billedAmount }, emptyList(), false, collection, current?.let(work::patientPaymentOf),
        )
    }

    private const val DEFAULT_MONTHS = 12L
    private const val MAX_ACCIDENTS = 1000

    /** 保険会社に請求するもの。[month] を省くと、この 12 か月の診療の分と、それより前の、まだ終わっていない請求 */
    fun insurerClaims(month: YearMonth?, autoInsurerId: Long?): List<InsurerClaim> {
        val today = AppClock.today()
        val from = (month ?: YearMonth.from(today).minusMonths(DEFAULT_MONTHS)).atDay(1)
        val to = month?.atEndOfMonth() ?: today
        val insurerIds = autoInsurerId?.let { id -> TrafficAccidentInsurerTable.list { TrafficAccidentInsurerTable.autoInsurerId eq id }.map { it.id }.toSet() }
        if (insurerIds?.isEmpty() == true) return emptyList()
        val routes = AccidentPaymentRouteTable.list(MAX_ACCIDENTS + 1) {
            val isInPeriod = AccidentPaymentRouteTable.trafficAccidentInsurerId.isNotNull() and (AccidentPaymentRouteTable.startDate lessEq to) and (AccidentPaymentRouteTable.endDate.isNull() or (AccidentPaymentRouteTable.endDate greaterEq from))
            if (insurerIds == null) isInPeriod else isInPeriod and (AccidentPaymentRouteTable.trafficAccidentInsurerId inList insurerIds)
        }
        if (routes.size > MAX_ACCIDENTS) reject("対象が多すぎます。診療月か保険会社で絞ってください")
        val statements = AccidentStatementTable.list {
            val isSent = AccidentStatementTable.trafficAccidentInsurerId.isNotNull() and (AccidentStatementTable.status neq AccidentStatementStatus.取消済)
            val isInPeriod = (AccidentStatementTable.periodStart lessEq to) and (AccidentStatementTable.periodEnd greaterEq from)
            isSent and if (month == null) isInPeriod or isOpen() else isInPeriod
        }.filter { insurerIds == null || it.trafficAccidentInsurerId in insurerIds }
        val accidents = PatientTrafficAccidentTable.listByIds((routes.map { it.patientTrafficAccidentId } + statements.map { it.patientTrafficAccidentId }).toSet()).values
        if (accidents.isEmpty()) return emptyList()
        // 作り直す額と、患者の領収を計算するものは、前の月の明細書の期間も読む
        val changed = statements.filter { it.needsRevision || it.mandateFileId != null }
        val work = AccidentStatementWork(accidents, (changed.map { it.periodStart } + from).min(), (changed.map { it.periodEnd } + to).max())
        val insurers = TrafficAccidents.insurersOf(accidents.map { it.id }).associateBy { it.accidentInsurer.id }
        val patients = PatientTable.listByIds(accidents.map { it.patientId }.toSet())
        val shown = statements.map { it.id }.toSet()
        val rows = rowsOf(work)
        return accidents.flatMap { accident -> rows.getValue(accident.id).map { accident to it } }
            .filter { (_, row) -> if (row.statement != null) row.statement.id in shown else row.periodStart <= to && row.periodEnd >= from }
            .mapNotNull { (accident, row) ->
                val insurer = (row.statement?.trafficAccidentInsurerId ?: row.route.trafficAccidentInsurerId)?.let(insurers::get)?.takeIf { insurerIds == null || it.accidentInsurer.id in insurerIds } ?: return@mapNotNull null
                claimOf(patients.getValue(accident.patientId), accident, insurer, row, today)
            }.sortedWith(compareBy({ it.month.periodStart }, { it.patient.patientNumber }, { it.month.scope }))
    }

    private fun claimOf(patient: Patient, accident: PatientTrafficAccident, insurer: AccidentInsurerView, row: AccidentMonth, today: LocalDate): InsurerClaim {
        val isUnsent = row.statement == null || row.statement.status == AccidentStatementStatus.確定
        return InsurerClaim(patient, accident, insurer.autoInsurer, insurer.accidentInsurer.claimNumber, row, isUnsent && !row.isOngoing && today > YearMonth.from(row.periodEnd).plusMonths(1).atEndOfMonth())
    }

    /** まだ送っていないか、入金を待っている。差額の扱いを決めて閉じたものは含まない（BR-341） */
    private fun isOpen() = (AccidentStatementTable.status inList listOf(AccidentStatementStatus.確定, AccidentStatementStatus.送付済, AccidentStatementStatus.一部入金)) and
        (AccidentStatementTable.shortfallHandling.isNull() or (AccidentStatementTable.shortfallHandling notInList StatementCollections.CLOSING))

    /** 手順 6：保険会社ごとにまとめる。同意は、1 枚ずつ確かめる（BR-340） */
    fun mailingsOf(ids: List<Long>): List<InsurerMailing> {
        val statements = AccidentStatementTable.getAll(ids.distinct())
        if (statements.any { it.trafficAccidentInsurerId == null }) reject("患者に渡す明細書は、保険会社に送れません", "BR-334")
        if (statements.any { it.status == AccidentStatementStatus.取消済 }) reject("新しい版に置き換えた明細書は、送れません", "BR-339")
        statements.forEach { AccidentStatements.requireConsent(it, AppClock.today()) }
        val insurers = TrafficAccidentInsurerTable.listByIds(statements.map { it.trafficAccidentInsurerId!! }.toSet())
        val views = AccidentStatements.view(statements).groupBy { insurers.getValue(it.statement.trafficAccidentInsurerId!!).autoInsurerId }
        return views.values.map { own ->
            val header = own.first().header
            InsurerMailing(
                header.recipientName!!, header.recipientDepartment, header.recipientPostalCode, header.recipientAddress, header.institutionName, header.institutionAddress, header.institutionPhoneNumber, own,
                own.mapNotNull { it.statement.accidentCertificateId }.distinct().map { AccidentCertificates.documentOf(AccidentCertificateTable.get(it)) }, own.fold(BigDecimal.ZERO) { sum, it -> sum + it.statement.billedAmount },
            )
        }.sortedBy { it.recipientName }
    }
}

class AccidentStatementQuery : Query {
    @GraphQLDescription("UC-084：事故の、診療月、入外、支払方法の期間ごとの請求の状況。古い順。支払方法が確認中の分と、労災の分は含まない。健康保険で患者が一部負担金を払う分は、保険会社から求められたときだけ明細書を作る（UC-087 手順 7）")
    fun accidentMonths(accidentId: Long): List<AccidentMonth> = AccidentClaimMonths.of(PatientTrafficAccidentTable.get(accidentId))

    @GraphQLDescription("UC-084 手順 1・2：保険会社への請求の一覧。送る前のものと、作った明細書を一緒に返す。treatmentMonth を省くと、この 12 か月の診療の分と、それより前の、まだ終わっていない請求を返す")
    fun insurerClaims(treatmentMonth: String? = null, autoInsurerId: Long? = null): List<InsurerClaim> = AccidentClaimMonths.insurerClaims(treatmentMonth?.let(::parseYearMonth), autoInsurerId)

    @GraphQLDescription("UC-084 手順 4：作る前の明細書を計算して示す。保存はしない")
    fun previewAccidentStatement(input: AccidentStatementInput): AccidentStatementView = AccidentStatements.preview(input)

    @GraphQLDescription("UC-084 手順 6：印刷する明細書。確定したときの内容。保険会社に送るものは、有効な同意がなければ断る（BR-340）")
    fun accidentStatement(id: Long): AccidentStatementView {
        val statement = AccidentStatementTable.get(id)
        AccidentStatements.requireConsent(statement, AppClock.today())
        return AccidentStatements.view(listOf(statement)).single()
    }

    @GraphQLDescription("UC-084 手順 6：送付状、明細書、診断書を、保険会社ごとにまとめて返す。一つでも有効な同意がなければ断る（BR-340）")
    fun insurerMailings(statementIds: List<Long>): List<InsurerMailing> = AccidentClaimMonths.mailingsOf(statementIds)
}

class AccidentStatementMutation(private val storage: FileStorage) : Mutation {
    @GraphQLDescription("UC-084 手順 5・6：明細書を確定し、PDF を患者ファイルに保存する。replacesId を付けると、前の版は「取消済」になる（A2）")
    fun confirmAccidentStatement(input: AccidentStatementInput): AccidentStatementView = AccidentStatements.confirm(input, storage)

    @GraphQLDescription("UC-084 A4：いくつもの明細書をまとめて確定する。作れなかったものは、理由を返して続ける")
    fun confirmAccidentStatements(inputs: List<AccidentStatementInput>): List<AccidentStatementResult> = AccidentStatements.confirmAll(inputs, storage)

    @GraphQLDescription("UC-084 手順 7・8：保険会社への送付日を登録し、入金予定日を翌月末にする。患者に渡す明細書では、渡した日になる（UC-086 手順 6）")
    fun recordStatementSent(id: Long, on: LocalDate): AccidentStatement = AccidentStatements.recordSent(id, on)

    @GraphQLDescription("UC-084 BR-337：入金予定日を変える")
    fun changeStatementDueDate(id: Long, on: LocalDate): AccidentStatement = AccidentStatements.changeDueDate(id, on)
}
