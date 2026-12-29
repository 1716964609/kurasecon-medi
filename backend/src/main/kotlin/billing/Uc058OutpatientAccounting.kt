package com.sunlightjetrans.henrypoc.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.henrypoc.common.JobHandler
import com.sunlightjetrans.henrypoc.common.Period
import com.sunlightjetrans.henrypoc.common.reject
import com.sunlightjetrans.henrypoc.common.toJstDate
import com.sunlightjetrans.henrypoc.common.validate
import com.sunlightjetrans.henrypoc.karte.InsuranceCombinationTable
import com.sunlightjetrans.henrypoc.karte.InsuranceCombinations
import com.sunlightjetrans.henrypoc.karte.Patient
import com.sunlightjetrans.henrypoc.karte.PatientTable
import com.sunlightjetrans.henrypoc.karte.Session
import com.sunlightjetrans.henrypoc.karte.SessionTable
import com.sunlightjetrans.henrypoc.order.NonInsuredServiceTable
import com.sunlightjetrans.henrypoc.order.OrderKind
import com.sunlightjetrans.henrypoc.order.OrderStatus
import com.sunlightjetrans.henrypoc.order.Orders
import java.math.BigDecimal
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList

@GraphQLDescription("会計に足す項目。診療行為、医薬品、器材、コメント、保険外診療のうち、一つだけを入れる")
data class CalculationItemInput(
    val procedureCode: String? = null,
    val medicineCode: String? = null,
    val equipmentCode: String? = null,
    val commentCode: String? = null,
    val nonInsuredServiceId: Long? = null,
    val quantity: BigDecimal = BigDecimal.ONE,
    @GraphQLDescription("コメントに記入する値") val commentValue: String? = null,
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
)

data class CalculationItemView(
    val item: CalculationItem, val name: String, val code: String?,
    @GraphQLDescription("包括などで、点数に入れないか") val isExcluded: Boolean,
)

data class CalculationUnitView(
    val unit: CalculationUnit,
    val insuranceName: String,
    val items: List<CalculationItemView>,
    @GraphQLDescription("1 回の点数 × 回数") val totalPoints: Int,
    @GraphQLDescription("根拠のオーダー") val orderId: Long?,
    @GraphQLDescription("コメントだけの算定単位。摘要欄にだけ送る（BR-156）") val isCommentOnly: Boolean,
)

data class UnimportedOrder(val orderId: Long, val kind: OrderKind, val status: OrderStatus, @GraphQLDescription("自動で取り込まなかった理由") val reason: String?)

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
        val charges = PatientBurdens.of(patient, accounting.id)
        val private = Invoices.privateAmountOf(units, masters)
        val invoice = Invoices.ofAccounting(accounting.id)?.let { Invoices.view(listOf(it)).single() }
        val insured = charges.fold(BigDecimal.ZERO) { sum, it -> sum + it.amount }
        val specials = OutpatientSpecialCharges.of(units, masters, session.scheduledAt.toJstDate())
        return SessionAccountingView(
            accounting, session, patient,
            units.map { target ->
                CalculationUnitView(
                    target.unit, insurances.getValue(target.unit.insuranceCombinationId).name,
                    target.items.map { CalculationItemView(it, masters.nameOf(it), masters.codeOf(it), !calculator.isCounted(target.unit, it)) },
                    target.unit.points * target.unit.times, target.unit.costInvocationId?.let(pending.sources::get), target.isCommentOnly,
                )
            },
            pending.unimported, pending.conflicts, problems, charges, charges.sumOf { it.points }, insured, private,
            specials, specials.fold(insured + private) { sum, it -> sum + it.total },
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
            val handled = syncs.filter { it.invocation != null }.map { it.order.id }.toSet()
            // 注射は、診療日の投与がまだのものを示す。すべて実施、またはスキップしていれば、処理は済んでいる
            val waiting = administrations.groupBy { it.task.id }.values
                .filter { all -> all.all { it.record == null || it.record.canceledAt != null } || all.any { it.isPerformed && it.invocation == null } }.map { it.first().order } +
                syncs.map { it.order }.filter { it.kind == OrderKind.注射 && it.startDate == null }
            val date = session.scheduledAt.toJstDate()
            return PendingOrders(
                (syncs.filter { it.order.kind != OrderKind.注射 }.map { it.order } + waiting).distinctBy { it.id }.filter { it.id !in handled && it.status !in Orders.CLOSED }
                    .map { UnimportedOrder(it.id, it.kind, it.status, OutpatientAccountings.obstacleOf(it, date)) },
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
        val items = resolve(input.items)
        input.insuranceCombinationId?.let { InsuranceCombinations.requireUsable(it, patient.id, date) }
        checkUnit(input.times, input.categoryCode)
        val invocationId = input.orderId?.let { id -> OutpatientAccountings.syncsOf(session.id).firstOrNull { it.order.id == id }?.invocation?.id ?: reject("この会計に取り込んだオーダーではありません") }
        val category = input.categoryCode ?: categoryOf(items.first())
        requireSeparate(category, items)
        addUnit(UnitDraft(category, input.times, items), input.insuranceCombinationId ?: defaultCombinationId, invocationId, input.claimType)
    }

    @GraphQLDescription("UC-058 手順 5：算定単位に項目を足す")
    fun addCalculationItems(calculationUnitId: Long, items: List<CalculationItemInput>): SessionAccountingView {
        val unit = CalculationUnitTable.get(calculationUnitId)
        return edit(accountingOf(listOf(unit))) {
            val added = resolve(items)
            requireSeparate(unit.categoryCode, added)
            CalculationItemTable.addAll(added.map { it.copy(calculationUnitId = unit.id) })
        }
    }

    @GraphQLDescription("UC-058 手順 5：算定単位の保険組合せ、診療識別、回数、包括の有無を変える。省いたものは変えない")
    fun updateCalculationUnit(calculationUnitId: Long, input: CalculationUnitChange): SessionAccountingView = edit(accountingOf(listOf(CalculationUnitTable.get(calculationUnitId)))) {
        val unit = CalculationUnitTable.lock(calculationUnitId)
        input.insuranceCombinationId?.let { InsuranceCombinations.requireUsable(it, patient.id, date) }
        checkUnit(input.times ?: unit.times, input.categoryCode)
        if (input.categoryCode != null && unit.categoryCode == Categories.NON_INSURED) reject("保険外の費用の診療識別は変えられません")
        CalculationUnitTable.overwrite(
            unit.copy(
                insuranceCombinationId = input.insuranceCombinationId ?: unit.insuranceCombinationId, categoryCode = input.categoryCode ?: unit.categoryCode,
                times = input.times ?: unit.times, claimType = input.claimType ?: unit.claimType,
            ),
        )
    }

    @GraphQLDescription("UC-058 手順 5：項目の数量と、コメントに記入した値を変える")
    fun updateCalculationItem(calculationItemId: Long, quantity: BigDecimal? = null, commentValue: String? = null): SessionAccountingView = editItems(listOf(calculationItemId)) { (item) ->
        quantity?.let(::checkQuantity)
        CalculationItemTable.overwrite(item.copy(quantity = quantity ?: item.quantity, commentValue = commentValue ?: item.commentValue))
    }

    @GraphQLDescription("UC-058 手順 5、BR-150：項目を削除する。項目がなくなった算定単位も消える")
    fun removeCalculationItems(calculationItemIds: List<Long>): SessionAccountingView = editItems(calculationItemIds) { removeItems(it) }

    @GraphQLDescription("UC-058 手順 5：項目を、ほかの算定単位に移す")
    fun moveCalculationItems(calculationItemIds: List<Long>, calculationUnitId: Long): SessionAccountingView = editItems(calculationItemIds) { items ->
        val target = units().firstOrNull { it.unit.id == calculationUnitId }?.unit ?: reject("同じ会計の算定単位を選んでください")
        requireSeparate(target.categoryCode, items)
        items.forEach { CalculationItemTable.overwrite(it.copy(calculationUnitId = target.id)) }
        removeEmptyUnits()
    }

    @GraphQLDescription("UC-058 手順 5、A1：項目を、新しい算定単位に分ける。保険組合せを渡すと、分けた項目だけに使う")
    fun splitCalculationItems(calculationItemIds: List<Long>, insuranceCombinationId: Long? = null): SessionAccountingView = editItems(calculationItemIds) { items ->
        val source = CalculationUnitTable.get(items.map { it.calculationUnitId }.distinct().singleOrNull() ?: reject("一つの算定単位の項目だけを選んでください"))
        insuranceCombinationId?.let { InsuranceCombinations.requireUsable(it, patient.id, date) }
        val created = CalculationUnitTable.add(source.copy(id = 0, insuranceCombinationId = insuranceCombinationId ?: source.insuranceCombinationId))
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
        return AccountingProblemReportTable.save(problem.copy(isDismissed = isDismissed))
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

    private fun checkUnit(times: Int, categoryCode: String?) = validate {
        check(times in 1..999) { "回数は 1～999 にしてください" }
        check(categoryCode == null || Regex("[1-9][0-9]").matches(categoryCode)) { "診療識別は 2 桁の数字にしてください" }
    }

    private fun checkQuantity(quantity: BigDecimal) {
        if (quantity.signum() <= 0 || quantity > BigDecimal(99999) || quantity.stripTrailingZeros().scale() > 5) reject("数量は 0 より大きく 99999 以下で、小数 5 桁までにしてください")
    }

    /** 保険外の費用は、保険の点数と分けて計算する */
    private fun requireSeparate(category: String, items: List<CalculationItem>) {
        if (items.any { (it.nonInsuredServiceId != null) != (category == Categories.NON_INSURED) }) reject("保険の項目と保険外の費用は、別の算定単位にしてください")
    }

    private fun OutpatientAccountings.Work.categoryOf(item: CalculationItem): String {
        val masters = ItemMasters.of(listOf(item))
        return when {
            item.nonInsuredServiceId != null -> Categories.NON_INSURED
            item.medicalProcedureMasterId != null -> Categories.of(masters.procedureOf(item)!!.categoryCode)
            else -> reject("診療識別を選んでください")
        }
    }

    private fun OutpatientAccountings.Work.resolve(inputs: List<CalculationItemInput>): List<CalculationItem> {
        val procedures = catalog.proceduresOn(inputs.mapNotNull { it.procedureCode }, date)
        val medicines = catalog.medicinesOn(inputs.mapNotNull { it.medicineCode }, date)
        val equipment = catalog.equipmentOn(inputs.mapNotNull { it.equipmentCode }, date)
        val comments = CommentMasterTable.list { CommentMasterTable.code inList inputs.mapNotNull { it.commentCode } }.associateBy { it.code }
        val services = NonInsuredServiceTable.listByIds(inputs.mapNotNull { it.nonInsuredServiceId }).filterValues { date in Period(it.validFrom, it.validTo) }
        validate {
            check(inputs.isNotEmpty()) { "項目を一つ以上選んでください" }
            for (input in inputs) {
                val given = listOfNotNull(input.procedureCode, input.medicineCode, input.equipmentCode, input.commentCode, input.nonInsuredServiceId?.toString())
                check(given.size == 1) { "項目を一つ選んでください" }
                val isFound = input.procedureCode in procedures || input.medicineCode in medicines || input.equipmentCode in equipment || input.commentCode in comments || input.nonInsuredServiceId in services
                check(given.size != 1 || isFound) { "$date に使えない項目です：${given.single()}" }
                check(input.commentCode?.let(comments::get)?.needsValue != true || !input.commentValue.isNullOrBlank()) { "コメント「${comments[input.commentCode]?.text}」に記入する値を入力してください" }
            }
        }
        return inputs.map {
            checkQuantity(it.quantity)
            CalculationItem(
                0, 0, it.procedureCode?.let(procedures::getValue)?.id, it.medicineCode?.let(medicines::getValue)?.id, it.equipmentCode?.let(equipment::getValue)?.id,
                it.commentCode?.let(comments::getValue)?.id, it.nonInsuredServiceId, null, null, it.quantity, it.commentValue?.ifBlank { null }, null, false, CalculationItemOrigin.手動,
            )
        }
    }
}
