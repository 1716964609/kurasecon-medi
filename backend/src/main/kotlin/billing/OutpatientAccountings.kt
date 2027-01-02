package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.billing.AccountingProblemReportSeverity.`赤（確定できない）` as RED
import com.sunlightjetrans.kurasecon.medi.billing.AccountingProblemReportSeverity.`青（要確認）` as BLUE
import com.sunlightjetrans.kurasecon.medi.billing.AccountingProblemReportSeverity.`黄（請求に問題のおそれ）` as YELLOW
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.serialize
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.karte.ClinicalDocumentStatus
import com.sunlightjetrans.kurasecon.medi.karte.ClinicalDocumentTable
import com.sunlightjetrans.kurasecon.medi.karte.DepartmentTable
import com.sunlightjetrans.kurasecon.medi.karte.Diseases
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinations
import com.sunlightjetrans.kurasecon.medi.karte.LicensedBeds
import com.sunlightjetrans.kurasecon.medi.karte.OutpatientRecords
import com.sunlightjetrans.kurasecon.medi.karte.PatientDiseaseScope
import com.sunlightjetrans.kurasecon.medi.karte.PatientDiseaseStatus
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.Session
import com.sunlightjetrans.kurasecon.medi.karte.SessionStatus
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import com.sunlightjetrans.kurasecon.medi.karte.Sessions
import com.sunlightjetrans.kurasecon.medi.karte.StaffTable
import com.sunlightjetrans.kurasecon.medi.karte.UnverifiedQualifications
import com.sunlightjetrans.kurasecon.medi.karte.VisitPurposeTable
import com.sunlightjetrans.kurasecon.medi.order.AccountedInsurance
import com.sunlightjetrans.kurasecon.medi.order.AdministrationRecord
import com.sunlightjetrans.kurasecon.medi.order.AdministrationRecordResult
import com.sunlightjetrans.kurasecon.medi.order.AdministrationRecordTable
import com.sunlightjetrans.kurasecon.medi.order.Injection
import com.sunlightjetrans.kurasecon.medi.order.Order
import com.sunlightjetrans.kurasecon.medi.order.OrderKind
import com.sunlightjetrans.kurasecon.medi.order.OrderRpDispensing
import com.sunlightjetrans.kurasecon.medi.order.OrderRps
import com.sunlightjetrans.kurasecon.medi.order.OrderScope
import com.sunlightjetrans.kurasecon.medi.order.OrderStatus
import com.sunlightjetrans.kurasecon.medi.order.OrderStatusHistoryTable
import com.sunlightjetrans.kurasecon.medi.order.OrderTable
import com.sunlightjetrans.kurasecon.medi.order.OrderView
import com.sunlightjetrans.kurasecon.medi.order.OrderViews
import com.sunlightjetrans.kurasecon.medi.order.Orders
import com.sunlightjetrans.kurasecon.medi.order.OtcSimilars
import com.sunlightjetrans.kurasecon.medi.order.Prescription
import com.sunlightjetrans.kurasecon.medi.order.RpView
import com.sunlightjetrans.kurasecon.medi.order.Task
import com.sunlightjetrans.kurasecon.medi.order.TaskTable
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNotNull
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.neq

/** 受付のオーダーと、最後に取り込んだときの記録 */
class OrderSync(
    val order: Order, val invocation: CostInvocation?, val request: CostSyncRequest?, val conflicts: List<CostSyncConflict>,
    /** 照射を部門で実施した日。まだなら空 */
    val performedOn: LocalDate? = null,
) {
    val openConflict get() = conflicts.firstOrNull { !it.isResolved }
}

/** 診療日に予定した 1 回の投与と、その実施の記録を取り込んだ記録 */
class AdministrationSync(val order: Order, val task: Task, val record: AdministrationRecord?, val invocation: CostInvocation?, val conflicts: List<CostSyncConflict>) {
    val openConflict get() = conflicts.firstOrNull { !it.isResolved }
    val isPerformed get() = record != null && record.canceledAt == null && record.result == AdministrationRecordResult.実施
}

/** 外来会計の取り込みと算定（UC-058）。計算の順序は、費用の取得、包括の判定、点数の計算（BR-153）。自己負担額は、見るたびに点数から求める */
object OutpatientAccountings {
    /** 金額には関わらない、赤の問題 */
    const val NO_RECORD = "医師が承認した診療録がありません（BR-149）"

    /** 医師の承認が済んでいる状態 */
    private val APPROVED = setOf(OrderStatus.未受諾, OrderStatus.有効, OrderStatus.取消未承認)
    private val FINISHED = setOf(SessionStatus.会計待, SessionStatus.会計済)

    fun ofSession(sessionId: Long): SessionAccounting? = SessionAccountingTable.list { SessionAccountingTable.sessionId eq sessionId }.singleOrNull()

    /** 処方箋に印字する保険のために、保険診療の分が一つの組合せだけの会計を示す（BR-086） */
    val accountedInsurance = AccountedInsurance { sessionIds ->
        val sessions = SessionAccountingTable.list { SessionAccountingTable.sessionId inList sessionIds }.associate { it.id to it.sessionId }
        CalculationUnitTable.list { (CalculationUnitTable.sessionAccountingId inList sessions.keys) and (CalculationUnitTable.categoryCode neq Categories.NON_INSURED) }
            .groupBy({ sessions.getValue(it.sessionAccountingId!!) }, { it.insuranceCombinationId }).mapNotNull { (session, ids) -> ids.distinct().singleOrNull()?.let { session to it } }.toMap()
    }

    fun unitsOf(accountingId: Long): List<UnitWithItems> = CalculationUnits.withItems(CalculationUnitTable.list { CalculationUnitTable.sessionAccountingId eq accountingId })

    /** 手順 1・2：会計がなければ作り、まだ取り込んでいないオーダーを取り込む */
    fun open(session: Session, trigger: CostSyncRequestTrigger): SessionAccounting {
        serialize("accounting:${session.id}")
        if (session.status !in FINISHED) reject("診察が終わってから、会計を開いてください")
        val old = ofSession(session.id)
        if (old != null && trigger == CostSyncRequestTrigger.手動) return old
        val accounting = old ?: create(session)
        val request = requestFor(session, trigger)
        edit(accounting.id, AccountingRevisionTrigger.自動取り込み) {
            importNew(request)
            refreshAutomatic()
        }
        return accounting
    }

    private fun create(session: Session) = SessionAccountingTable.add(SessionAccounting(0, session.id, SessionAccountingStatus.未確定, null, visitKindOf(session)))

    /**
     * 会計を試しに計算し、見つけた問題を返す。会計を開くとき（[open]、[edit]）と同じ取り込みと計算を通す（NFR-051）。
     * 会計の表に書き込むので、必ず rehearse の中で呼ぶ。
     * [importsRest] なら、会計を開いた後に出したオーダーも取り込む（UC-103）
     */
    fun calculateForTrial(session: Session, importsRest: Boolean = false): List<Problem> {
        serialize("accounting:${session.id}")
        val existing = ofSession(session.id)
        return Work(existing ?: create(session)).run {
            if (existing == null) {
                importNew(requestFor(session, CostSyncRequestTrigger.診察終了))
                refreshAutomatic()
            } else {
                detectChanges()
                if (importsRest) {
                    val before = units().size
                    importNew(requestFor(session, CostSyncRequestTrigger.手動))
                    // 新しいものがなければ、職員が直した自動の項目を元に戻さない
                    if (units().size != before) refreshAutomatic()
                }
            }
            finish()
        }
    }

    private fun requestFor(session: Session, trigger: CostSyncRequestTrigger): CostSyncRequest {
        val date = session.scheduledAt.toJstDate()
        return CostSyncRequestTable.add(CostSyncRequest(0, session.patientId, date, date, trigger, AppClock.now()))
    }

    /**
     * 同じ日に診察を終えた、前の受診があるか。同じ診療科なら再診（true）、違う診療科だけなら決められない（false）、なければ null（BR-485）。
     * 診療科は担当医のもので比べ、どちらかの医師に診療科がなければ、同じとみなす
     */
    private fun followsSameDepartment(session: Session): Boolean? {
        val earlier = Sessions.on(session.scheduledAt.toJstDate(), patientId = session.patientId)
            .filter { it.status in FINISHED && compareValuesBy(it, session, { s -> s.scheduledAt }, { s -> s.id }) < 0 }
        if (earlier.isEmpty()) return null
        val doctors = StaffTable.listByIds(earlier.map { it.doctorId } + session.doctorId)
        val own = doctors.getValue(session.doctorId).departmentId
        return earlier.any { visit -> doctors.getValue(visit.doctorId).departmentId.let { own == null || it == null || it == own } }
    }

    /** 同じ日の二度目か、診療中の病気が前の受診から続いていれば再診、そうでなければ初診とみなす。職員が直せる */
    private fun visitKindOf(session: Session): SessionAccountingVisitKind {
        if (followsSameDepartment(session) == true) return SessionAccountingVisitKind.再診
        val date = session.scheduledAt.toJstDate()
        val hasVisited = SessionTable.exists { (SessionTable.patientId eq session.patientId) and (SessionTable.scheduledAt less session.scheduledAt) and (SessionTable.status inList FINISHED) }
        val isContinuing = Diseases.of(session.patientId).any { it.status == PatientDiseaseStatus.承認済 && it.startDate < date && (it.endDate == null || it.endDate >= date) }
        return if (hasVisited && isContinuing) SessionAccountingVisitKind.再診 else SessionAccountingVisitKind.初診
    }

    /** 会計を直す。終わりに、包括の判定、点数の計算、問題の報告をやり直し、変わっていれば履歴に残す（BR-158） */
    fun <R> edit(accountingId: Long, trigger: AccountingRevisionTrigger = AccountingRevisionTrigger.編集, block: Work.() -> R): R {
        val accounting = SessionAccountingTable.get(accountingId)
        serialize("accounting:${accounting.sessionId}")
        BatchSettlements.requireNotSettled(accountingId)
        return Work(SessionAccountingTable.lock(accountingId)).run {
            val before = AccountingSnapshot.of(units())
            detectChanges()
            block().also {
                finish()
                val after = AccountingSnapshot.of(units())
                if (after != before) AccountingRevisions.add(accountingId, trigger, before, after)
                Invoices.markChanged(accountingId, isEdited = after != before)
                CalculationInquiries.settle(accountingId, null, date, isConfirmed = SessionAccountingTable.get(accountingId).status == SessionAccountingStatus.確定)
                if (after != before) AccidentStatements.review(SessionTable.get(accounting.sessionId).patientId)
            }
        }
    }

    fun syncsOf(sessionId: Long): List<OrderSync> {
        return syncsOf(OrderTable.list { OrderTable.sessionId eq sessionId })
    }

    private fun syncsOf(orders: List<Order>): List<OrderSync> {
        val invocations = CostInvocationTable.list {
            (CostInvocationTable.sourceKind eq CostInvocationSourceKind.オーダー) and (CostInvocationTable.sourceId inList orders.map { it.id }) and CostInvocationTable.declinedSessionId.isNull()
        }
            .groupBy { it.sourceId }.mapValues { (_, all) -> all.maxBy { it.id } }
        val requests = CostSyncRequestTable.listByIds(invocations.values.map { it.costSyncRequestId })
        val conflicts = CostSyncConflictTable.list { CostSyncConflictTable.costInvocationId inList invocations.values.map { it.id } }.groupBy { it.costInvocationId }
        val performed = PerformedImagings.datesOf(orders.filter { it.kind == OrderKind.照射 }.map { it.id })
        return orders.map { order ->
            val invocation = invocations[order.id]
            OrderSync(order, invocation, invocation?.let { requests.getValue(it.costSyncRequestId) }, invocation?.let { conflicts[it.id] }.orEmpty(), performed[order.id])
        }
    }

    /**
     * 注射の、診療日の投与。注射は、実施の記録があるときだけ費用にする（BR-125）。
     * 何日も続く注射では、受付がない日の分を除き、その日の受付の会計に入れる
     */
    fun administrationsOf(session: Session): List<AdministrationSync> {
        val date = session.scheduledAt.toJstDate()
        val orders = OrderTable.list { (OrderTable.patientId eq session.patientId) and (OrderTable.kind eq OrderKind.注射) and (OrderTable.scope eq OrderScope.外来) and (OrderTable.startDate lessEq date) }.associateBy { it.id }
        val tasks = TaskTable.list { (TaskTable.orderId inList orders.keys) and (TaskTable.scheduledDate eq date) }
        val ordered = SessionTable.listByIds(orders.values.mapNotNull { it.sessionId })
        // 同じ日に受付が二つあれば、オーダーを出した受付に入れる
        val firstSession = Sessions.on(date, patientId = session.patientId).minOfOrNull { it.id }
        val own = tasks.filter { task ->
            val sessionId = orders.getValue(task.orderId).sessionId!!
            sessionId == session.id || (ordered.getValue(sessionId).scheduledAt.toJstDate() != date && session.id == firstSession)
        }
        return administrationSyncs(orders, own)
    }

    private fun administrationSyncs(orders: Map<Long, Order>, own: List<Task>): List<AdministrationSync> {
        val records = AdministrationRecordTable.list { AdministrationRecordTable.taskId inList own.map { it.id } }.groupBy { it.taskId }
        val invocations = CostInvocationTable.list { (CostInvocationTable.sourceKind eq CostInvocationSourceKind.実施記録) and (CostInvocationTable.sourceId inList records.values.flatten().map { it.id }) }
            .groupBy { it.sourceId }.mapValues { (_, all) -> all.maxBy { it.id } }
        val conflicts = CostSyncConflictTable.list { CostSyncConflictTable.costInvocationId inList invocations.values.map { it.id } }.groupBy { it.costInvocationId }
        return own.flatMap { task ->
            val order = orders.getValue(task.orderId)
            // 取り消した記録も、取り込んだものは残っているかを確かめる
            val shown = records[task.id].orEmpty().filter { it.canceledAt == null || it.id in invocations }
            shown.ifEmpty { listOf(null) }.map { record ->
                val invocation = record?.let { invocations[it.id] }
                AdministrationSync(order, task, record, invocation, invocation?.let { conflicts[it.id] }.orEmpty())
            }
        }
    }

    /** 未取込のオーダー。注射は、診療日の投与がまだのものを示す。すべて実施、またはスキップしていれば、処理は済んでいる */
    fun waitingOf(syncs: List<OrderSync>, administrations: List<AdministrationSync>): List<Order> {
        val handled = syncs.filter { it.invocation != null }.map { it.order.id }.toSet()
        val injections = administrations.groupBy { it.task.id }.values
            .filter { all -> all.all { it.record == null || it.record.canceledAt != null } || all.any { it.isPerformed && it.invocation == null } }.map { it.first().order } +
            syncs.map { it.order }.filter { it.kind == OrderKind.注射 && it.startDate == null }
        return (syncs.filter { it.order.kind != OrderKind.注射 }.map { it.order } + injections).distinctBy { it.id }.filter { it.id !in handled && it.status !in Orders.CLOSED }
    }

    /** UC-027 A5：同じ日の、他の診療科の受付で出した未取込のオーダー。この受付で取り込まないと決めたものは除く */
    fun otherDepartmentOrders(session: Session): List<UnimportedOrder> {
        val date = session.scheduledAt.toJstDate()
        val others = Sessions.on(date, patientId = session.patientId).filter { it.id != session.id }.associateBy { it.id }
        if (others.isEmpty()) return emptyList()
        val declined = CostInvocationTable.list { CostInvocationTable.declinedSessionId eq session.id }.map { it.sourceId }.toSet()
        val orders = OrderTable.list { OrderTable.sessionId inList others.keys }.filter { it.id !in declined }
        val injections = orders.filter { it.kind == OrderKind.注射 }.associateBy { it.id }
        val tasks = TaskTable.list { (TaskTable.orderId inList injections.keys) and (TaskTable.scheduledDate eq date) }
        val purposes = VisitPurposeTable.listByIds(others.values.map { it.visitPurposeId })
        return waitingOf(syncsOf(orders), administrationSyncs(injections, tasks)).map {
            val purpose = purposes.getValue(others.getValue(it.sessionId!!).visitPurposeId).name
            UnimportedOrder(it.id, it.kind, it.status, "同じ日の、他の診療科（$purpose）のオーダーです", isOtherDepartment = true)
        }
    }

    /** UC-027 A5：今回の会計に取り込まない。オーダーを出した診療科の会計には、影響しない */
    fun declineOtherDepartmentOrder(session: Session, orderId: Long) {
        if (otherDepartmentOrders(session).none { it.orderId == orderId }) reject("他の診療科の、未取込のオーダーではありません")
        val request = requestFor(session, CostSyncRequestTrigger.手動)
        CostInvocationTable.add(CostInvocation(0, request.id, CostInvocationSourceKind.オーダー, orderId, session.scheduledAt.toJstDate(), session.id))
    }

    /** 自動で取り込めない理由。取り込めるなら null */
    fun obstacleOf(order: Order, date: LocalDate, performedOn: LocalDate? = null): String? = when {
        order.status == OrderStatus.未承認 -> "医師の承認を待っています"
        order.status !in APPROVED || order.startDate == null -> "日付が決まっていません"
        order.kind == OrderKind.注射 -> "投与の実施の記録がありません（BR-125）"
        order.kind == OrderKind.照射 && performedOn == null -> "部門の実施の記録がありません（BR-266）"
        order.kind == OrderKind.照射 && performedOn != date -> "実施日（$performedOn）が、診療日と違います"
        order.kind != OrderKind.照射 && order.startDate != date -> "実施日（${order.startDate}）が、診療日と違います"
        else -> null
    }

    /** 一つの会計を直す間だけ使う */
    class Work private constructor(private var accounting: SessionAccounting, val session: Session) : AccountingWork(PatientTable.get(session.patientId), session.scheduledAt.toJstDate(), MasterCatalog()) {
        constructor(accounting: SessionAccounting) : this(accounting, SessionTable.get(accounting.sessionId))

        override val accountingId get() = accounting.id
        private val notations by lazy { FacilityStandards.notationsOn(date, null) }
        private val licensedBeds by lazy { LicensedBeds() }
        private val orderCosts = OrderCosts(catalog, date, patient) { notations }

        override fun units() = unitsOf(accounting.id)

        private fun departmentId() = StaffTable.get(session.doctorId).departmentId

        /** 前の受診と同じ組合せが使えればそれを、なければ医療保険だけの組合せを使う */
        override val defaultCombinationId: Long by lazy {
            if (InsuranceCombinations.of(patient.id).isEmpty()) InsuranceCombinations.sync(patient.id)
            InsuranceCombinations.defaultOf(InsuranceCombinations.usable(InsuranceCombinations.of(patient.id), date))!!.record.id
        }

        override fun combinationForAutomatic(units: List<UnitWithItems>) = units.firstOrNull { it.unit.categoryCode != Categories.NON_INSURED }?.unit?.insuranceCombinationId ?: defaultCombinationId

        override fun addUnit(draft: UnitDraft, combinationId: Long, invocationId: Long?, claimType: CalculationUnitClaimType): CalculationUnit {
            val unit = CalculationUnitTable.add(CalculationUnit(0, accounting.id, null, combinationId, departmentId(), draft.categoryCode, claimType, false, invocationId, draft.times, 0))
            CalculationItemTable.addAll(draft.items.map { it.copy(calculationUnitId = unit.id) })
            return unit
        }

        override fun removeEmptyUnits() = units().filter { it.items.isEmpty() }.forEach { CalculationUnitTable.remove(it.unit.id) }

        /** 承認が済み、診療日のオーダーを取り込む */
        fun importNew(request: CostSyncRequest) {
            val orders = syncsOf(session.id).filter { it.invocation == null && it.order.status !in Orders.CLOSED && obstacleOf(it.order, date, it.performedOn) == null }.map { it.order }
            import(orders, request, checksManual = true)
            importNewAdministrations(request)
        }

        /** BR-125：実施の記録を、1 回ずつ算定単位にする */
        fun importAdministrations(request: CostSyncRequest, administrations: List<AdministrationSync>): Map<Long, CostInvocation> {
            val performed = administrations.filter { it.isPerformed && it.order.status in APPROVED }
            if (performed.isEmpty()) return emptyMap()
            val drafts = orderCosts.ofAdministrations(OrderViews.of(performed.map { it.order }.distinctBy { it.id }))
            return performed.associate { administration ->
                val invocation = CostInvocationTable.add(CostInvocation(0, request.id, CostInvocationSourceKind.実施記録, administration.record!!.id, date))
                addUnit(drafts.getValue(administration.task.orderRpId!!), combinationFor(administration.order), invocation.id)
                administration.record.id to invocation
            }
        }

        fun importNewAdministrations(request: CostSyncRequest) = importAdministrations(request, administrationsOf(session).filter { it.invocation == null })

        /** [checksManual] のとき、手で入れた項目と同じものがあれば、取り込まずに競合にする */
        private fun import(orders: List<Order>, request: CostSyncRequest, checksManual: Boolean): Map<Long, List<CalculationUnit>> {
            if (orders.isEmpty()) return emptyMap()
            val costs = orderCosts.of(OrderViews.of(orders))
            val manual = units().flatMap { it.items }.filter { it.origin == CalculationItemOrigin.手動 }.mapNotNull(::sourceOf).toSet()
            return orders.associate { order ->
                val invocation = CostInvocationTable.add(CostInvocation(0, request.id, CostInvocationSourceKind.オーダー, order.id, date))
                val drafts = costs.getValue(order.id).units
                if (checksManual && drafts.flatMap { it.items }.any { sourceOf(it) in manual }) {
                    CostSyncConflictTable.add(CostSyncConflict(0, invocation.id, CostSyncConflictReason.手動入力との重複, null, false))
                    order.id to emptyList()
                } else {
                    order.id to drafts.map { addUnit(it, combinationFor(order), invocation.id) }
                }
            }
        }

        private fun combinationFor(order: Order) = order.insuranceCombinationId?.let(::currentCombination) ?: defaultCombinationId

        private fun unitsFrom(invocationId: Long) = units().filter { it.unit.costInvocationId == invocationId }

        /** 取り込んだ後に変わったオーダーを、競合にする（UC-047 A5） */
        fun detectChanges() {
            val syncs = syncsOf(session.id).filter { it.invocation != null && it.openConflict == null }
            val changes = OrderStatusHistoryTable.list { (OrderStatusHistoryTable.orderId inList syncs.map { it.order.id }) and OrderStatusHistoryTable.changes.isNotNull() }.groupBy { it.orderId }
            val withUnits = units().mapNotNull { it.unit.costInvocationId }.toSet()
            val judged = OrderRps.of(syncs.filter { it.order.kind == OrderKind.処方 }.map { it.order.id })
                .mapValues { (_, rps) -> rps.flatMap { it.items }.mapNotNull { it.otcSimilarJudgement?.judgedAt }.maxOrNull() }
            for (sync in syncs) {
                val requestedAt = sync.request!!.requestedAt
                val isChanged = if (sync.order.status in Orders.CLOSED) {
                    sync.invocation!!.id in withUnits
                } else {
                    changes[sync.order.id].orEmpty().any { it.changedAt > requestedAt } || judged[sync.order.id]?.let { it > requestedAt } == true
                }
                if (isChanged) CostSyncConflictTable.add(CostSyncConflict(0, sync.invocation!!.id, CostSyncConflictReason.取り込み後のオーダー変更, null, false))
            }
            administrationsOf(session).filter { it.invocation != null && !it.isPerformed && it.openConflict == null && it.invocation.id in withUnits }
                .forEach { CostSyncConflictTable.add(CostSyncConflict(0, it.invocation!!.id, CostSyncConflictReason.取り込み後のオーダー変更, null, false)) }
        }

        /** 手順 3：未取込、変更、重複を処理する（BR-148、BR-150） */
        fun handle(orderId: Long, resolution: CostSyncConflictResolution) {
            val administrations = administrationsOf(session).filter { it.order.id == orderId }
            if (administrations.isNotEmpty() && resolution != CostSyncConflictResolution.取り込まない) return handleAdministrations(administrations, resolution)
            val sync = syncsOf(session.id).firstOrNull { it.order.id == orderId }
            if (sync == null) {
                if (OrderTable.get(orderId).patientId != patient.id) reject("この受診のオーダーではありません")
                if (resolution != CostSyncConflictResolution.取り込まない) reject("他の受付のオーダーは、その受付の会計に取り込んでください")
                return declineOtherDepartmentOrder(session, orderId)
            }
            val order = sync.order
            val isClosed = order.status in Orders.CLOSED
            val existing = sync.invocation?.let { unitsFrom(it.id) }.orEmpty()
            when (resolution) {
                CostSyncConflictResolution.会計に取り込む, CostSyncConflictResolution.初期化して取り込み直す -> {
                    if (isClosed) reject("取り消されたオーダーです。会計の項目を手で削除してください", "BR-150")
                    if (order.status == OrderStatus.未承認 || order.startDate == null || (order.kind == OrderKind.照射 && sync.performedOn == null)) {
                        reject("取り込めません。${obstacleOf(order, date, sync.performedOn)}")
                    }
                    if (resolution == CostSyncConflictResolution.会計に取り込む && existing.isNotEmpty()) reject("すでに取り込んでいます。変わったときは、初期化して取り込み直してください")
                    reimport(order, existing)
                }
                CostSyncConflictResolution.取り込まない -> {
                    if (existing.isNotEmpty()) reject("すでに取り込んでいます。変更を取り込まないときは「変更を確認済み」にしてください")
                    val invocation = CostInvocationTable.add(CostInvocation(0, requestFor(session, CostSyncRequestTrigger.手動).id, CostInvocationSourceKind.オーダー, orderId, date))
                    CostSyncConflictTable.add(CostSyncConflict(0, invocation.id, CostSyncConflictReason.手動入力との重複, resolution, true))
                }
                CostSyncConflictResolution.変更を確認済み -> {
                    if (sync.openConflict?.reason != CostSyncConflictReason.取り込み後のオーダー変更) reject("取り込んだ後に変わったオーダーではありません")
                    if (isClosed && existing.isNotEmpty()) reject("取り消されたオーダーです。会計の項目を手で削除してください", "BR-150")
                    val invocation = CostInvocationTable.add(CostInvocation(0, requestFor(session, CostSyncRequestTrigger.手動).id, CostInvocationSourceKind.オーダー, orderId, date))
                    existing.forEach { CalculationUnitTable.overwrite(it.unit.copy(costInvocationId = invocation.id)) }
                }
            }
            sync.openConflict?.let { CostSyncConflictTable.overwrite(it.copy(resolution = resolution, isResolved = true)) }
        }

        private fun handleAdministrations(administrations: List<AdministrationSync>, resolution: CostSyncConflictResolution) {
            val canceled = administrations.filter { it.invocation != null && !it.isPerformed }
            if (canceled.any { unitsFrom(it.invocation!!.id).isNotEmpty() }) reject("取り消された実施の記録です。会計の項目を手で削除してください", "BR-150")
            val targets = administrations.filter { it.isPerformed && (resolution == CostSyncConflictResolution.初期化して取り込み直す || it.invocation == null) }
            if (targets.isEmpty()) reject("取り込む実施の記録がありません", "BR-125")
            val existing = targets.associateWith { target -> target.invocation?.let { unitsFrom(it.id) }.orEmpty() }
            val invocations = importAdministrations(requestFor(session, CostSyncRequestTrigger.手動), targets)
            existing.forEach { (target, old) -> invocations[target.record!!.id]?.let { replaceUnits(old, unitsFrom(it.id).map { unit -> unit.unit }, it.id) } }
            refreshAutomatic()
        }

        /** 手で足した項目は残し、取り込んだ項目への削除と変更は元に戻す（BR-148） */
        private fun reimport(order: Order, existing: List<UnitWithItems>) {
            val created = import(listOf(order), requestFor(session, CostSyncRequestTrigger.手動), checksManual = false).getValue(order.id)
            replaceUnits(existing, created, syncsOf(session.id).first { it.order.id == order.id }.invocation!!.id)
            refreshAutomatic()
        }

        private fun replaceUnits(existing: List<UnitWithItems>, created: List<CalculationUnit>, invocationId: Long) {
            existing.forEachIndexed { i, old ->
                val (manual, imported) = old.items.partition { it.origin == CalculationItemOrigin.手動 }
                imported.forEach { CalculationItemTable.remove(it.id) }
                val target = created.getOrNull(i)
                when {
                    manual.isEmpty() -> CalculationUnitTable.remove(old.unit.id)
                    target != null -> {
                        manual.forEach { CalculationItemTable.overwrite(it.copy(calculationUnitId = target.id)) }
                        CalculationUnitTable.remove(old.unit.id)
                    }
                    else -> CalculationUnitTable.overwrite(old.unit.copy(costInvocationId = invocationId))
                }
            }
        }

        /** 取り込んだオーダーを、すべて初めから取り込み直す */
        fun reimportAll() {
            val current = units()
            syncsOf(session.id).filter { sync -> sync.order.status !in Orders.CLOSED && current.any { it.unit.costInvocationId != null && it.unit.costInvocationId == sync.invocation?.id } }
                .forEach { handle(it.order.id, CostSyncConflictResolution.初期化して取り込み直す) }
            administrationsOf(session).filter { it.isPerformed && it.invocation != null }.map { it.order.id }.distinct().forEach { handle(it, CostSyncConflictResolution.初期化して取り込み直す) }
            importNew(requestFor(session, CostSyncRequestTrigger.手動))
            refreshAutomatic()
        }

        fun changeVisitKind(kind: SessionAccountingVisitKind) {
            accounting = SessionAccountingTable.save(accounting.copy(visitKind = kind, isVisitKindChosen = true))
            refreshAutomatic()
        }

        // ここから、ルールによる算定

        /** 取り込んだオーダーと、実施した注射の Rp（実施の記録 1 件に一つ） */
        private inner class Imported(val views: List<OrderView>, administered: List<Long>) {
            val injections: List<RpView> = views.flatMap { (it.content as? Injection)?.rps.orEmpty() }.associateBy { it.rp.id }.let { rps -> administered.mapNotNull(rps::get) }
        }

        private fun imported(): Imported {
            val withUnits = units().mapNotNull { it.unit.costInvocationId }.toSet()
            val orders = syncsOf(session.id).filter { it.invocation != null && it.order.status !in Orders.CLOSED && (it.invocation.id in withUnits || it.conflicts.isEmpty()) }.map { it.order }
            val injected = administrationsOf(session).filter { it.isPerformed && it.invocation?.id in withUnits }
            return Imported(OrderViews.of((orders + injected.map { it.order }).distinctBy { it.id }), injected.mapNotNull { it.task.orderRpId })
        }

        private fun documents() = ClinicalDocumentTable.list { (ClinicalDocumentTable.sessionId eq session.id) and (ClinicalDocumentTable.status eq ClinicalDocumentStatus.承認済) }

        override fun recordTexts() = RecordTexts(documents())

        override fun notDoneHints() = CalculationHintTable.list { (CalculationHintTable.sessionId eq session.id) and (CalculationHintTable.answer eq CalculationHintAnswer.行っていない) }

        /** 同じ日に、別の診療科の受診だけが先にあるか（BR-485） */
        private val followsOtherDepartment by lazy { followsSameDepartment(session) == false }

        private fun factsOf(imported: Imported): Map<String, Set<String>> {
            val types = documents().map { it.clinicalDocumentTypeId }
            val firstVisit = if (accounting.visitKind == SessionAccountingVisitKind.初診) date else PastCalculations.lastFirstVisit(patient.id, date, accounting.id)
            return diseaseFacts(diseasesOf(PatientDiseaseScope.入院)) + orderFacts(imported.views, types) + injectionFacts(imported.injections) + institutionFacts(licensedBeds) + elapsedFacts(firstVisit) + mapOf(
                "時間帯" to VisitHours.of(session.scheduledAt),
                "診察" to setOf(accounting.visitKind.name).minus(SessionAccountingVisitKind.なし.name),
                "入外" to setOf("外来"),
                "同じ日の別の診療科の受診" to setOf(if (followsOtherDepartment) "対象" else "対象外"),
                "施設基準" to notations,
                "診療科" to setOfNotNull(departmentId()?.let { DepartmentTable.get(it).name }, VisitPurposeTable.get(session.visitPurposeId).name),
            )
        }

        private fun engine(imported: Imported) = RuleEngine(catalog, date, patient.id, accounting.id, patient.birthDate, factsOf(imported), records, hintSettings)

        override fun currentEngine() = engine(imported())

        /** 自動で付けた項目（★）を付け直す */
        fun refreshAutomatic() = refreshAutomatic { engine(imported()) }

        /** 包括の判定、点数の計算、問題の報告。直した後は、いつも最後に呼ぶ */
        fun finish(): List<Problem> {
            resolveCanceled()
            val imported = imported()
            val views = imported.views
            val calculated = calculate(engine(imported))
            val old = AccountingProblemReportTable.list { AccountingProblemReportTable.sessionAccountingId eq accounting.id }.filterNot(CalculationInquiries::isWaiting)
            val found = problemsOf(calculated, views)
            replaceProblems(old, found) { severity, message -> AccountingProblemReport(0, accounting.id, null, severity, message, date, false) }
            return found
        }

        /** BR-150：取り消されたオーダーの項目を、すべて手で削除した */
        private fun resolveCanceled() {
            val withUnits = units().mapNotNull { it.unit.costInvocationId }.toSet()
            val orders = syncsOf(session.id).filter { it.order.status in Orders.CLOSED && it.invocation?.id !in withUnits }.mapNotNull { it.openConflict }
            val administrations = administrationsOf(session).filter { !it.isPerformed && it.invocation?.id !in withUnits }.mapNotNull { it.openConflict }
            (orders + administrations)
                .forEach { CostSyncConflictTable.overwrite(it.copy(resolution = CostSyncConflictResolution.変更を確認済み, isResolved = true)) }
        }

        /** 初診か再診かを、職員に確かめてもらうこと（BR-485、BR-486） */
        private fun visitKindProblems(): List<Problem> = buildList {
            if (followsOtherDepartment) add(BLUE to "同じ日に、別の診療科の受診があります。初診か再診かを確かめてください")
            if (accounting.isVisitKindChosen) return@buildList
            val purpose = VisitPurposeTable.get(session.visitPurposeId).name
            val told = listOf(SessionAccountingVisitKind.初診, SessionAccountingVisitKind.再診).filter { it.name in purpose }.singleOrNull() ?: return@buildList
            if (told != accounting.visitKind) add(BLUE to "来院目的は「$told」ですが、会計は「${accounting.visitKind}」です。確かめてください")
        }

        private fun problemsOf(calculated: Calculated, views: List<OrderView>): List<Problem> = buildList {
            val units = calculated.units
            if (OutpatientRecords.of(session.id)?.status != ClinicalDocumentStatus.承認済) add(RED to NO_RECORD)
            addAll(visitKindProblems())
            addAll(commonProblems(calculated))
            val combinations = InsuranceCombinations.of(patient.id)
            val usable = InsuranceCombinations.usable(combinations, date)
            val used = units.map { it.unit.insuranceCombinationId }.toSet()
            addAll(insuranceProblems(units, combinations, usable))
            addAll(SelfPayProblems.of(units, combinations.map { it.record }, date))
            val costs = orderCosts.of(views)
            val withUnits = units.mapNotNull { it.unit.costInvocationId }.toSet()
            val invocations = syncsOf(session.id).associate { it.order.id to it.invocation?.id }
            for (view in views) {
                val cost = costs.getValue(view.order.id)
                val invocation = invocations[view.order.id]
                cost.notes.forEach { add(YELLOW to it) }
                cost.infos.forEach { add(BLUE to it) }
                addAll(undecidedProblems(cost.choices, calculated))
                if (invocation !in withUnits) cost.missing.forEach { add(YELLOW to it) }
                changedCost(view.order, cost.units, units.filter { invocation != null && it.unit.costInvocationId == invocation })?.let { add(YELLOW to it) }
            }
            val prescribed = views.flatMap { (it.content as? Prescription)?.rps.orEmpty() }.filter { it.rp.dispensing == OrderRpDispensing.院内 }.flatMap { it.items }.filter { it.item.facilityMedicineId != null && !it.item.isBroughtIn }
            val targets = OtcSimilars.targetsOn(prescribed.map { it.code }, date)
            prescribed.filter { it.code in targets && it.otcSimilarJudgement == null }.map { it.name }.distinct()
                .forEach { add(RED to "「$it」は一部保険外療養の対象薬ですが、「○」か「―」が選ばれていません（BR-087）") }
            if (Hospitalizations.ofPatient(patient.id).any { Hospitalizations.isStayingOn(it, date) }) add(YELLOW to "この患者は、診療日に入院しています")
            if (usable.any { it.subsidyIds.isNotEmpty() } && usable.none { it.record.id in used && it.subsidyIds.isNotEmpty() }) add(BLUE to "使える公費があります。保険組合せを確かめてください")
            if (UnverifiedQualifications.openOf(patient.id).isNotEmpty()) add(BLUE to "資格を確認できていません")
            if (PatientBurdens.lacksLimit(patient, date)) add(BLUE to "限度額の区分に合う上限額が登録されていないので、上限を計算していません")
        }
    }
}
