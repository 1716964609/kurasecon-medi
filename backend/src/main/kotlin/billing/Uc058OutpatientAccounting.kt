package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.JobHandler
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationTable
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinations
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.Session
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import com.sunlightjetrans.kurasecon.medi.order.OrderKind
import com.sunlightjetrans.kurasecon.medi.order.OrderStatus
import com.sunlightjetrans.kurasecon.medi.order.Orders
import java.math.BigDecimal
import org.jetbrains.exposed.v1.core.eq

@GraphQLDescription("会計に足す項目。診療行為、医薬品、器材、コメント、保険外診療、労災と自賠責だけの項目のうち、一つだけを入れる")
data class CalculationItemInput(
    val procedureCode: String? = null,
    val medicineCode: String? = null,
    val equipmentCode: String? = null,
    val commentCode: String? = null,
    val nonInsuredServiceId: Long? = null,
    val quantity: BigDecimal = BigDecimal.ONE,
    @GraphQLDescription("コメントに記入する値") val commentValue: String? = null,
    @GraphQLDescription("労災と自賠責だけの項目の番号（UC-078）") val accidentFeeCode: String? = null,
    @GraphQLDescription("労災と自賠責だけの項目のうち、上限のあるものの、実際の 1 回の額") val unitPrice: BigDecimal? = null,
)

data class CalculationUnitInput(
    val items: List<CalculationItemInput>,
    @GraphQLDescription("省けば、医療保険だけの組合せ") val insuranceCombinationId: Long? = null,
    @GraphQLDescription("診療識別（2 桁）。省けば、最初の項目から決める") val categoryCode: String? = null,
    @GraphQLDescription("回数。内服薬では日数") val times: Int = 1,
    val claimType: CalculationUnitClaimType = CalculationUnitClaimType.自動,
    @GraphQLDescription("コードのないオーダー（照射など）の算定単位にするとき") val orderId: Long? = null,
)

data class CalculationUnitChange(
    val insuranceCombinationId: Long? = null, val categoryCode: String? = null, val times: Int? = null, val claimType: CalculationUnitClaimType? = null,
    @GraphQLDescription("UC-072 BR-214：労災の倍率を掛ける部位。処置、手術、リハビリだけ（「手」はリハビリを除く）") val accidentSite: CalculationUnitAccidentSite? = null,
    @GraphQLDescription("労災の倍率を掛けないようにする") val clearsAccidentSite: Boolean = false,
)

data class CalculationItemView(
    val item: CalculationItem, val name: String, val code: String?,
    @GraphQLDescription("包括などで、点数に入れないか") val isExcluded: Boolean,
    @GraphQLDescription("労災と自賠責の金額の項目の額（円）。1 回の額 × 数量 × 回数。点数の項目では空（BR-301）") val feeAmount: BigDecimal?,
) {
    companion object {
        internal fun of(target: UnitWithItems, masters: ItemMasters, calculator: PointCalculator) = target.items.map { item ->
            val fee = item.unitPrice?.takeIf { item.accidentFeeItemId != null }?.let { it * item.quantity * BigDecimal(target.unit.times) }
            CalculationItemView(item, masters.nameOf(item), masters.codeOf(item), !calculator.isCounted(target.unit, item), fee?.let(Calculators::roundToYen))
        }
    }
}

data class CalculationUnitView(
    val unit: CalculationUnit,
    val insuranceName: String,
    val items: List<CalculationItemView>,
    @GraphQLDescription("1 回の点数 × 回数") val totalPoints: Int,
    @GraphQLDescription("根拠のオーダー") val orderId: Long?,
    @GraphQLDescription("コメントだけの算定単位。摘要欄にだけ送る（BR-156）") val isCommentOnly: Boolean,
)

data class UnimportedOrder(
    val orderId: Long, val kind: OrderKind, val status: OrderStatus, @GraphQLDescription("自動で取り込まなかった理由") val reason: String?,
    @GraphQLDescription("同じ日の、他の診療科のオーダーか。この会計では「取り込まない」だけを選べる（UC-027 A5）") val isOtherDepartment: Boolean = false,
)

data class OrderConflict(
    val orderId: Long, val kind: OrderKind, val conflict: CostSyncConflict,
    @GraphQLDescription("オーダーが取り消されたか。会計の項目を手で削除する（BR-150）") val isCanceled: Boolean,
)

data class SessionAccountingView(
    val accounting: SessionAccounting,
    val session: Session,
    val patient: Patient,
    val units: List<CalculationUnitView>,
    @GraphQLDescription("未取込のオーダー（FR-087）") val unimportedOrders: List<UnimportedOrder>,
    @GraphQLDescription("変更されたか、手で入れた項目と重なるオーダー") val conflicts: List<OrderConflict>,
    @GraphQLDescription("重要度の順（手順 4）") val problems: List<AccountingProblemReport>,
    val charges: List<InsuranceCharge>,
    val totalPoints: Int,
    @GraphQLDescription("保険診療の自己負担額") val insuranceAmount: BigDecimal,
    @GraphQLDescription("保険外の金額（税込）") val privateAmount: BigDecimal,
    @GraphQLDescription("薬の特別の料金。保険の自己負担額とは分けて示す（UC-060）") val specialCharges: List<SpecialChargeView>,
    @GraphQLDescription("保険診療、保険外、特別の料金の合計") val patientAmount: BigDecimal,
    @GraphQLDescription("実日数に数えるか。コメントだけなら数えない（BR-156）") val countsAsVisitDay: Boolean,
    @GraphQLDescription("未処理のオーダーと、赤い問題がないか") val canConfirm: Boolean,
    @GraphQLDescription("確定して作った請求。まだなければ空（UC-059）") val invoice: InvoiceView?,
)

/** 一つの外来会計の、点数と患者の負担額 */
class OutpatientAmounts private constructor(val charges: List<InsuranceCharge>, val privateAmount: BigDecimal, val specialCharges: List<SpecialChargeView>) {
    val totalPoints = charges.sumOf { it.points }
    val insuranceAmount: BigDecimal = charges.fold(BigDecimal.ZERO) { sum, it -> sum + it.amount }
    val patientAmount: BigDecimal = specialCharges.fold(insuranceAmount + privateAmount) { sum, it -> sum + it.total }

    companion object {
        /** 会計の番号ごとの金額。[units] と [masters] は、すべての会計の分をまとめて渡す */
        fun of(patient: Patient, sessions: Map<Long, Session>, units: List<UnitWithItems>, masters: ItemMasters): Map<Long, OutpatientAmounts> {
            val charges = PatientBurdens.of(patient, sessions)
            val prices = SpecialPrices.History(units.flatMap { it.items }, masters.medicines)
            val unitsOf = units.groupBy { it.unit.sessionAccountingId }
            return sessions.mapValues { (id, session) ->
                val mine = unitsOf[id].orEmpty()
                val date = session.scheduledAt.toJstDate()
                OutpatientAmounts(charges.getValue(id), Invoices.privateAmountOf(mine, masters), OutpatientSpecialCharges.of(mine, masters, date, prices.on(date)))
            }
        }
    }
}

object OutpatientAccountingViews {
    fun of(accounting: SessionAccounting): SessionAccountingView {
        val session = SessionTable.get(accounting.sessionId)
        val patient = PatientTable.get(session.patientId)
        val units = OutpatientAccountings.unitsOf(accounting.id)
        val masters = ItemMasters.of(units.flatMap { it.items })
        val calculator = PointCalculator(masters, emptyMap())
        val insurances = InsuranceCombinationTable.listByIds(units.map { it.unit.insuranceCombinationId })
        val pending = PendingOrders.of(session)
        val problems = AccountingProblemReportTable.list { AccountingProblemReportTable.sessionAccountingId eq accounting.id }.sortedWith(compareBy({ it.isDismissed }, { it.severity }, { it.id }))
        val amounts = OutpatientAmounts.of(patient, mapOf(accounting.id to session), units, masters).getValue(accounting.id)
        val invoice = Invoices.ofAccounting(accounting.id)?.let { Invoices.view(listOf(it)).single() }
        return SessionAccountingView(
            accounting, session, patient,
            units.map { target ->
                CalculationUnitView(
                    target.unit, insurances.getValue(target.unit.insuranceCombinationId).name,
                    CalculationItemView.of(target, masters, calculator),
                    target.unit.points * target.unit.times, target.unit.costInvocationId?.let(pending.sources::get), target.isCommentOnly,
                )
            },
            pending.unimported, pending.conflicts, problems, amounts.charges, amounts.totalPoints, amounts.insuranceAmount, amounts.privateAmount,
            amounts.specialCharges, amounts.patientAmount,
            session.countsAsVisitDay && units.any { !it.isCommentOnly },
            pending.isEmpty && problems.none { it.severity == AccountingProblemReportSeverity.`赤（確定できない）` }, invoice,
        )
    }
}

/** まだ処理していないオーダー。残っていれば、会計を確定できない（UC-059 A2） */
class PendingOrders private constructor(
    val unimported: List<UnimportedOrder>, val conflicts: List<OrderConflict>,
    /** 取り込みの記録から、根拠のオーダーへ */
    val sources: Map<Long, Long>,
) {
    val isEmpty get() = unimported.isEmpty() && conflicts.isEmpty()

    companion object {
        fun of(session: Session): PendingOrders {
            val syncs = OutpatientAccountings.syncsOf(session.id)
            val administrations = OutpatientAccountings.administrationsOf(session)
            val performedOn = syncs.associate { it.order.id to it.performedOn }
            val date = session.scheduledAt.toJstDate()
            return PendingOrders(
                OutpatientAccountings.waitingOf(syncs, administrations).map { UnimportedOrder(it.id, it.kind, it.status, OutpatientAccountings.obstacleOf(it, date, performedOn[it.id])) } +
                    OutpatientAccountings.otherDepartmentOrders(session),
                syncs.mapNotNull { sync -> sync.openConflict?.let { OrderConflict(sync.order.id, sync.order.kind, it, sync.order.status in Orders.CLOSED) } } +
                    administrations.mapNotNull { sync -> sync.openConflict?.let { OrderConflict(sync.order.id, sync.order.kind, it, isCanceled = true) } },
                syncs.mapNotNull { sync -> sync.invocation?.let { it.id to sync.order.id } }.toMap() + administrations.mapNotNull { sync -> sync.invocation?.let { it.id to sync.order.id } },
            )
        }
    }
}

/** UC-027 BR-060：診察終了を選んだときだけ、その日の費用を取り込む */
val requestOutpatientCosts = JobHandler { id ->
    SessionTable.find(id)?.let { OutpatientAccountings.open(it, CostSyncRequestTrigger.診察終了) }
}

/** 取り込んだ後の、オーダーと診療録の変更を会計に示す */
val reviewOutpatientAccounting = JobHandler { id ->
    OutpatientAccountings.ofSession(id)?.takeIf { !BatchSettlements.isSettled(it.id) }?.let { OutpatientAccountings.edit(it.id, AccountingRevisionTrigger.自動取り込み) {} }
}

class OutpatientAccountingQuery : Query {
    @GraphQLDescription("UC-058：外来会計の内容、問題、自己負担額。まだ開いていなければ空")
    fun sessionAccounting(sessionId: Long): SessionAccountingView? {
        SessionTable.get(sessionId)
        return OutpatientAccountings.ofSession(sessionId)?.let(OutpatientAccountingViews::of)
    }
}

class OutpatientAccountingMutation : Mutation {
    @GraphQLDescription("UC-058 手順 1・2：会計を開く。まだ取り込んでいなければ、オーダーを取り込み、基本診療料などを算定する")
    fun openSessionAccounting(sessionId: Long): SessionAccountingView {
        val accounting = OutpatientAccountings.open(SessionTable.get(sessionId), CostSyncRequestTrigger.手動)
        return if (BatchSettlements.isSettled(accounting.id)) OutpatientAccountingViews.of(accounting) else edit(accounting.id) {}
    }

    @GraphQLDescription("UC-058 手順 3：未取込のオーダー、変更されたオーダー、手で入れた項目と重なるオーダーを処理する")
    fun handleOrderCost(sessionAccountingId: Long, orderId: Long, resolution: CostSyncConflictResolution): SessionAccountingView =
        edit(sessionAccountingId, if (resolution == CostSyncConflictResolution.初期化して取り込み直す) AccountingRevisionTrigger.初期化して取り込み直し else AccountingRevisionTrigger.手動取り込み) { handle(orderId, resolution) }

    @GraphQLDescription("UC-058 BR-148：すべてのオーダーを取り込み直す。手で足した項目は残り、取り込んだ項目への削除と変更は元に戻る")
    fun reimportSessionAccounting(sessionAccountingId: Long): SessionAccountingView = edit(sessionAccountingId, AccountingRevisionTrigger.初期化して取り込み直し) { reimportAll() }

    @GraphQLDescription("UC-058：初診と再診を直し、自動の算定をやり直す")
    fun changeVisitKind(sessionAccountingId: Long, visitKind: SessionAccountingVisitKind): SessionAccountingView = edit(sessionAccountingId) { changeVisitKind(visitKind) }

    @GraphQLDescription("UC-058 BR-152：自動の算定（★）をやり直す")
    fun recalculateSessionAccounting(sessionAccountingId: Long): SessionAccountingView = edit(sessionAccountingId, AccountingRevisionTrigger.自動算定) { refreshAutomatic() }

    @GraphQLDescription("UC-058 手順 5：算定単位を足す")
    fun addCalculationUnit(sessionAccountingId: Long, input: CalculationUnitInput): SessionAccountingView = edit(sessionAccountingId) {
        val items = CalculationInputs.resolve(this, input.items)
        input.insuranceCombinationId?.let { InsuranceCombinations.requireUsable(it, patient.id, date) }
        CalculationInputs.checkUnit(input.times, input.categoryCode)
        val invocationId = input.orderId?.let { id -> OutpatientAccountings.syncsOf(session.id).firstOrNull { it.order.id == id }?.invocation?.id ?: reject("この会計に取り込んだオーダーではありません") }
        val category = input.categoryCode ?: CalculationInputs.categoryOf(items.first())
        CalculationInputs.requireSeparate(category, items)
        addUnit(UnitDraft(category, input.times, items), input.insuranceCombinationId ?: defaultCombinationId, invocationId, input.claimType)
    }

    @GraphQLDescription("UC-058 手順 5：算定単位に項目を足す")
    fun addCalculationItems(calculationUnitId: Long, items: List<CalculationItemInput>): SessionAccountingView {
        val unit = CalculationUnitTable.get(calculationUnitId)
        return edit(accountingOf(listOf(unit))) {
            val added = CalculationInputs.resolve(this, items)
            CalculationInputs.requireSeparate(unit.categoryCode, added)
            CalculationItemTable.addAll(added.map { it.copy(calculationUnitId = unit.id) })
        }
    }

    @GraphQLDescription("UC-058 手順 5：算定単位の保険組合せ、診療識別、回数、包括の有無を変える。省いたものは変えない")
    fun updateCalculationUnit(calculationUnitId: Long, input: CalculationUnitChange): SessionAccountingView = edit(accountingOf(listOf(CalculationUnitTable.get(calculationUnitId)))) {
        val unit = CalculationUnitTable.lock(calculationUnitId)
        input.insuranceCombinationId?.let { InsuranceCombinations.requireUsable(it, patient.id, date) }
        CalculationInputs.checkUnit(input.times ?: unit.times, input.categoryCode)
        if (input.categoryCode != null && unit.categoryCode == Categories.NON_INSURED) reject("保険外の費用の診療識別は変えられません")
        CalculationUnitTable.overwrite(
            unit.copy(
                insuranceCombinationId = input.insuranceCombinationId ?: unit.insuranceCombinationId, categoryCode = input.categoryCode ?: unit.categoryCode,
                times = input.times ?: unit.times, claimType = input.claimType ?: unit.claimType,
                accidentSite = AccidentRates.siteOf(unit, input.accidentSite, input.clearsAccidentSite, input.insuranceCombinationId, input.categoryCode),
            ),
        )
    }

    @GraphQLDescription("UC-058 手順 5：項目の数量と、コメントに記入した値を変える。removesRate は、点数に掛ける割合を外す（BR-266、BR-267）")
    fun updateCalculationItem(calculationItemId: Long, quantity: BigDecimal? = null, commentValue: String? = null, removesRate: Boolean = false): SessionAccountingView = editItems(listOf(calculationItemId)) { (item) ->
        quantity?.let(CalculationInputs::checkQuantity)
        CalculationItemTable.overwrite(item.copy(quantity = quantity ?: item.quantity, commentValue = commentValue ?: item.commentValue, ratePercent = item.ratePercent.takeIf { !removesRate }))
    }

    @GraphQLDescription("UC-058 手順 5、BR-150：項目を削除する。項目がなくなった算定単位も消える")
    fun removeCalculationItems(calculationItemIds: List<Long>): SessionAccountingView = editItems(calculationItemIds) { removeItems(it) }

    @GraphQLDescription("UC-058 手順 5：項目を、ほかの算定単位に移す")
    fun moveCalculationItems(calculationItemIds: List<Long>, calculationUnitId: Long): SessionAccountingView = editItems(calculationItemIds) { items ->
        val target = units().firstOrNull { it.unit.id == calculationUnitId }?.unit ?: reject("同じ会計の算定単位を選んでください")
        CalculationInputs.requireSeparate(target.categoryCode, items)
        items.forEach { CalculationItemTable.overwrite(it.copy(calculationUnitId = target.id)) }
        removeEmptyUnits()
    }

    @GraphQLDescription("UC-058 手順 5、A1：項目を、新しい算定単位に分ける。保険組合せを渡すと、分けた項目だけに使う")
    fun splitCalculationItems(calculationItemIds: List<Long>, insuranceCombinationId: Long? = null): SessionAccountingView = editItems(calculationItemIds) { items ->
        val source = CalculationUnitTable.get(items.map { it.calculationUnitId }.distinct().singleOrNull() ?: reject("一つの算定単位の項目だけを選んでください"))
        insuranceCombinationId?.let { InsuranceCombinations.requireUsable(it, patient.id, date) }
        val created = CalculationUnitTable.add(source.copy(id = 0, insuranceCombinationId = insuranceCombinationId ?: source.insuranceCombinationId, accidentSite = AccidentRates.siteOf(source, null, false, insuranceCombinationId, null)))
        items.forEach { CalculationItemTable.overwrite(it.copy(calculationUnitId = created.id)) }
        removeEmptyUnits()
    }

    @GraphQLDescription("UC-058 手順 5：算定単位を、最初の一つにまとめる")
    fun mergeCalculationUnits(calculationUnitIds: List<Long>): SessionAccountingView {
        val ids = calculationUnitIds.distinct()
        if (ids.size < 2) reject("まとめる算定単位を二つ以上選んでください")
        return edit(accountingOf(CalculationUnitTable.getAll(ids))) {
            val units = units().associateBy { it.unit.id }.let { all -> ids.map(all::getValue) }
            val target = units.first().unit
            validate {
                check(units.distinctBy { it.unit.insuranceCombinationId }.size == 1) { "保険組合せが違う算定単位は、まとめられません" }
                check(units.distinctBy { it.unit.times }.size == 1) { "回数が違う算定単位は、まとめられません" }
                check(units.distinctBy { it.unit.categoryCode }.size == 1) { "診療識別が違う算定単位は、まとめられません" }
            }
            units.drop(1).flatMap { it.items }.forEach { CalculationItemTable.overwrite(it.copy(calculationUnitId = target.id)) }
            removeEmptyUnits()
        }
    }

    @GraphQLDescription("UC-058 BR-151：黄と青の問題に、解決済みの印を付ける。赤には付けられない")
    fun dismissAccountingProblem(id: Long, isDismissed: Boolean = true): AccountingProblemReport {
        val problem = AccountingProblemReportTable.lock(id)
        if (problem.severity == AccountingProblemReportSeverity.`赤（確定できない）`) reject("赤の問題は、直すまで確定できません", "BR-151")
        problem.sessionAccountingId?.let(BatchSettlements::requireNotSettled)
        problem.costCalendarId?.let(InpatientAccountings::requireUnlocked)
        // もとの問題を隠すと、返事待ちを示し、戻すと消す（BR-420）
        return AccountingProblemReportTable.save(problem.copy(isDismissed = isDismissed)).also { saved ->
            saved.serviceDate?.let { CalculationInquiries.refreshWaiting(saved.sessionAccountingId, saved.costCalendarId, it) }
        }
    }

    private fun edit(accountingId: Long, trigger: AccountingRevisionTrigger = AccountingRevisionTrigger.編集, block: OutpatientAccountings.Work.() -> Unit): SessionAccountingView {
        OutpatientAccountings.edit(accountingId, trigger, block)
        return OutpatientAccountingViews.of(SessionAccountingTable.get(accountingId))
    }

    private fun editItems(ids: List<Long>, block: OutpatientAccountings.Work.(List<CalculationItem>) -> Unit): SessionAccountingView {
        if (ids.isEmpty()) reject("項目を選んでください")
        val units = CalculationUnitTable.getAll(CalculationItemTable.getAll(ids.distinct()).map { it.calculationUnitId }.distinct())
        return edit(accountingOf(units)) { block(CalculationItemTable.getAll(ids.distinct())) }
    }

    private fun accountingOf(units: List<CalculationUnit>): Long =
        units.map { it.sessionAccountingId }.distinct().singleOrNull() ?: reject("一つの外来会計の算定単位だけを選んでください")
}
