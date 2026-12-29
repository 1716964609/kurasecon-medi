package com.sunlightjetrans.henrypoc.billing

import com.sunlightjetrans.henrypoc.billing.AccountingProblemReportSeverity.`赤（確定できない）` as RED
import com.sunlightjetrans.henrypoc.billing.AccountingProblemReportSeverity.`青（要確認）` as BLUE
import com.sunlightjetrans.henrypoc.billing.AccountingProblemReportSeverity.`黄（請求に問題のおそれ）` as YELLOW
import com.sunlightjetrans.henrypoc.common.AppClock
import com.sunlightjetrans.henrypoc.common.reject
import com.sunlightjetrans.henrypoc.common.serialize
import com.sunlightjetrans.henrypoc.common.toJstDate
import com.sunlightjetrans.henrypoc.karte.Ages
import com.sunlightjetrans.henrypoc.karte.ClinicalDocumentStatus
import com.sunlightjetrans.henrypoc.karte.ClinicalDocumentTable
import com.sunlightjetrans.henrypoc.karte.ClinicalDocumentTypeTable
import com.sunlightjetrans.henrypoc.karte.DepartmentTable
import com.sunlightjetrans.henrypoc.karte.DiseaseMasterTable
import com.sunlightjetrans.henrypoc.karte.Diseases
import com.sunlightjetrans.henrypoc.karte.Hospitalizations
import com.sunlightjetrans.henrypoc.karte.InsuranceCombinations
import com.sunlightjetrans.henrypoc.karte.OutpatientRecords
import com.sunlightjetrans.henrypoc.karte.PatientDisease
import com.sunlightjetrans.henrypoc.karte.PatientDiseaseScope
import com.sunlightjetrans.henrypoc.karte.PatientDiseaseStatus
import com.sunlightjetrans.henrypoc.karte.PatientTable
import com.sunlightjetrans.henrypoc.karte.Session
import com.sunlightjetrans.henrypoc.karte.SessionStatus
import com.sunlightjetrans.henrypoc.karte.SessionTable
import com.sunlightjetrans.henrypoc.karte.Sessions
import com.sunlightjetrans.henrypoc.karte.StaffTable
import com.sunlightjetrans.henrypoc.karte.UnverifiedQualifications
import com.sunlightjetrans.henrypoc.karte.VisitPurposeTable
import com.sunlightjetrans.henrypoc.order.AdministrationRecord
import com.sunlightjetrans.henrypoc.order.AdministrationRecordResult
import com.sunlightjetrans.henrypoc.order.AdministrationRecordTable
import com.sunlightjetrans.henrypoc.order.MedicalProcedureMasterPointType
import com.sunlightjetrans.henrypoc.order.Order
import com.sunlightjetrans.henrypoc.order.OrderKind
import com.sunlightjetrans.henrypoc.order.OrderRpDispensing
import com.sunlightjetrans.henrypoc.order.OrderRpDosageForm
import com.sunlightjetrans.henrypoc.order.OrderRps
import com.sunlightjetrans.henrypoc.order.OrderScope
import com.sunlightjetrans.henrypoc.order.OrderStatus
import com.sunlightjetrans.henrypoc.order.OrderStatusHistoryTable
import com.sunlightjetrans.henrypoc.order.OrderTable
import com.sunlightjetrans.henrypoc.order.OrderView
import com.sunlightjetrans.henrypoc.order.OrderViews
import com.sunlightjetrans.henrypoc.order.Orders
import com.sunlightjetrans.henrypoc.order.OtcSimilars
import com.sunlightjetrans.henrypoc.order.Prescription
import com.sunlightjetrans.henrypoc.order.Task
import com.sunlightjetrans.henrypoc.order.TaskTable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNotNull
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.lessEq

/** 受付のオーダーと、最後に取り込んだときの記録 */
class OrderSync(val order: Order, val invocation: CostInvocation?, val request: CostSyncRequest?, val conflicts: List<CostSyncConflict>) {
    val openConflict get() = conflicts.firstOrNull { !it.isResolved }
}

/** 診療日に予定した 1 回の投与と、その実施の記録を取り込んだ記録 */
class AdministrationSync(val order: Order, val task: Task, val record: AdministrationRecord?, val invocation: CostInvocation?, val conflicts: List<CostSyncConflict>) {
    val openConflict get() = conflicts.firstOrNull { !it.isResolved }
    val isPerformed get() = record != null && record.canceledAt == null && record.result == AdministrationRecordResult.実施
}

/** 外来会計の取り込みと算定（UC-058）。計算の順序は、費用の取得、包括の判定、点数の計算（BR-153）。自己負担額は、見るたびに点数から求める */
object OutpatientAccountings {
    /** 医師の承認が済んでいる状態 */
    private val APPROVED = setOf(OrderStatus.未受諾, OrderStatus.有効, OrderStatus.取消未承認)
    private val FINISHED = setOf(SessionStatus.会計待, SessionStatus.会計済)

    fun ofSession(sessionId: Long): SessionAccounting? = SessionAccountingTable.list { SessionAccountingTable.sessionId eq sessionId }.singleOrNull()

    fun unitsOf(accountingId: Long): List<UnitWithItems> = CalculationUnits.withItems(CalculationUnitTable.list { CalculationUnitTable.sessionAccountingId eq accountingId })

    /** 手順 1・2：会計がなければ作り、まだ取り込んでいないオーダーを取り込む */
    fun open(session: Session, trigger: CostSyncRequestTrigger): SessionAccounting {
        serialize("accounting:${session.id}")
        if (session.status !in FINISHED) reject("診察が終わってから、会計を開いてください")
        val old = ofSession(session.id)
        if (old != null && trigger == CostSyncRequestTrigger.手動) return old
        val accounting = old ?: SessionAccountingTable.add(SessionAccounting(0, session.id, SessionAccountingStatus.未確定, null, visitKindOf(session)))
        val request = requestFor(session, trigger)
        edit(accounting.id, AccountingRevisionTrigger.自動取り込み) {
            importNew(request)
            refreshAutomatic()
        }
        return accounting
    }

    private fun requestFor(session: Session, trigger: CostSyncRequestTrigger): CostSyncRequest {
        val date = session.scheduledAt.toJstDate()
        return CostSyncRequestTable.add(CostSyncRequest(0, session.patientId, date, date, trigger, AppClock.now()))
    }

    /** 診療中の病気が前の受診から続いていれば再診、そうでなければ初診とみなす。職員が直せる */
    private fun visitKindOf(session: Session): SessionAccountingVisitKind {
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
            }
        }
    }

    fun syncsOf(sessionId: Long): List<OrderSync> {
        val orders = OrderTable.list { OrderTable.sessionId eq sessionId }
        val invocations = CostInvocationTable.list { (CostInvocationTable.sourceKind eq CostInvocationSourceKind.オーダー) and (CostInvocationTable.sourceId inList orders.map { it.id }) }
            .groupBy { it.sourceId }.mapValues { (_, all) -> all.maxBy { it.id } }
        val requests = CostSyncRequestTable.listByIds(invocations.values.map { it.costSyncRequestId })
        val conflicts = CostSyncConflictTable.list { CostSyncConflictTable.costInvocationId inList invocations.values.map { it.id } }.groupBy { it.costInvocationId }
        return orders.map { order ->
            val invocation = invocations[order.id]
            OrderSync(order, invocation, invocation?.let { requests.getValue(it.costSyncRequestId) }, invocation?.let { conflicts[it.id] }.orEmpty())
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

    /** 自動で取り込めない理由。取り込めるなら null */
    fun obstacleOf(order: Order, date: LocalDate): String? = when {
        order.status == OrderStatus.未承認 -> "医師の承認を待っています"
        order.status !in APPROVED || order.startDate == null -> "日付が決まっていません"
        order.kind == OrderKind.注射 -> "投与の実施の記録がありません（BR-125）"
        order.startDate != date -> "実施日（${order.startDate}）が、診療日と違います"
        else -> null
    }

    /** 一つの会計を直す間だけ使う */
    class Work(private var accounting: SessionAccounting) {
        val session = SessionTable.get(accounting.sessionId)
        val date: LocalDate = session.scheduledAt.toJstDate()
        val patient = PatientTable.get(session.patientId)
        val catalog = MasterCatalog()
        private val orderCosts = OrderCosts(catalog, date)
        val accountingId get() = accounting.id

        fun units() = unitsOf(accounting.id)

        private fun departmentId() = StaffTable.get(session.doctorId).departmentId

        /** 前の受診と同じ組合せが使えればそれを、なければ医療保険だけの組合せを使う */
        val defaultCombinationId: Long by lazy {
            if (InsuranceCombinations.of(patient.id).isEmpty()) InsuranceCombinations.sync(patient.id)
            val usable = InsuranceCombinations.usable(InsuranceCombinations.of(patient.id), date)
            (
                usable.firstOrNull { it.record.patientHealthInsuranceId != null && it.subsidyIds.isEmpty() } ?: usable.firstOrNull { it.subsidyIds.isNotEmpty() }
                    ?: usable.first { it.record.patientHealthInsuranceId == null && it.record.patientAccidentInsuranceId == null }
                ).record.id
        }

        fun addUnit(draft: UnitDraft, combinationId: Long, invocationId: Long?, claimType: CalculationUnitClaimType = CalculationUnitClaimType.自動): CalculationUnit {
            val unit = CalculationUnitTable.add(CalculationUnit(0, accounting.id, null, combinationId, departmentId(), draft.categoryCode, claimType, false, invocationId, draft.times, 0))
            CalculationItemTable.addAll(draft.items.map { it.copy(calculationUnitId = unit.id) })
            return unit
        }

        fun removeItems(items: List<CalculationItem>) {
            items.forEach { CalculationItemTable.remove(it.id) }
            removeEmptyUnits()
        }

        fun removeEmptyUnits() = units().filter { it.items.isEmpty() }.forEach { CalculationUnitTable.remove(it.unit.id) }

        /** 承認が済み、診療日のオーダーを取り込む */
        fun importNew(request: CostSyncRequest) {
            val orders = syncsOf(session.id).filter { it.invocation == null && it.order.status !in Orders.CLOSED && obstacleOf(it.order, date) == null }.map { it.order }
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

        private fun combinationFor(order: Order) = order.insuranceCombinationId ?: defaultCombinationId

        private fun sourceOf(item: CalculationItem) = listOfNotNull(item.medicalProcedureMasterId, item.medicineMasterId, item.equipmentMasterId, item.nonInsuredServiceId).singleOrNull()
            ?.let { listOf(item.medicalProcedureMasterId, item.medicineMasterId, item.equipmentMasterId, item.nonInsuredServiceId) }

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
            val sync = syncsOf(session.id).firstOrNull { it.order.id == orderId } ?: reject("この受診のオーダーではありません")
            val order = sync.order
            val isClosed = order.status in Orders.CLOSED
            val existing = sync.invocation?.let { unitsFrom(it.id) }.orEmpty()
            when (resolution) {
                CostSyncConflictResolution.会計に取り込む, CostSyncConflictResolution.初期化して取り込み直す -> {
                    if (isClosed) reject("取り消されたオーダーです。会計の項目を手で削除してください", "BR-150")
                    if (order.status == OrderStatus.未承認 || order.startDate == null) reject("取り込めません。${obstacleOf(order, date)}")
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
            accounting = SessionAccountingTable.save(accounting.copy(visitKind = kind))
            refreshAutomatic()
        }

        // ここから、ルールによる算定

        private val diseases: List<PatientDisease> by lazy {
            Diseases.of(patient.id).filter {
                it.status == PatientDiseaseStatus.承認済 && !it.isSuspected && it.scope != PatientDiseaseScope.入院 && it.startDate <= date && (it.endDate == null || it.endDate >= date)
            }
        }

        private fun importedViews(): List<OrderView> {
            val withUnits = units().mapNotNull { it.unit.costInvocationId }.toSet()
            val orders = syncsOf(session.id).filter { it.invocation != null && it.order.status !in Orders.CLOSED && (it.invocation.id in withUnits || it.conflicts.isEmpty()) }.map { it.order }
            val injected = administrationsOf(session).filter { it.isPerformed && it.invocation?.id in withUnits }.map { it.order }
            return OrderViews.of((orders + injected).distinctBy { it.id })
        }

        private fun factsOf(views: List<OrderView>): Map<String, Set<String>> {
            val masters = DiseaseMasterTable.listByIds(diseases.map { it.diseaseMasterId })
            // BR-063：特定疾患は、主病のときだけ当てはまる
            val isSpecific = diseases.any { it.isMain && masters.getValue(it.diseaseMasterId).isSpecificDisease }
            val types = ClinicalDocumentTable.list { (ClinicalDocumentTable.sessionId eq session.id) and (ClinicalDocumentTable.status eq ClinicalDocumentStatus.承認済) }.map { it.clinicalDocumentTypeId }
            val dispensing = views.flatMap { (it.content as? Prescription)?.rps.orEmpty() }.mapNotNull { it.rp.dispensing }.toSet()
            val firstVisit = if (accounting.visitKind == SessionAccountingVisitKind.初診) date else PastCalculations.lastFirstVisit(patient.id, date, accounting.id)
            return mapOf(
                "診察" to setOf(accounting.visitKind.name).minus(SessionAccountingVisitKind.なし.name),
                "入外" to setOf("外来"),
                "病名" to diseases.flatMap { listOf(it.displayName, masters.getValue(it.diseaseMasterId).name) }.toSet() + setOfNotNull("特定疾患".takeIf { isSpecific }),
                "病名コード" to masters.values.map { it.code }.toSet(),
                "施設基準" to FacilityStandards.notationsOn(date, null),
                "実施" to views.map { it.order.kind.name }.toSet() + dispensing.map { if (it == OrderRpDispensing.院内) "院内処方" else "院外処方" },
                "記録" to ClinicalDocumentTypeTable.listByIds(types.filterNotNull()).values.map { it.name }.toSet() + setOfNotNull("診療録".takeIf { null in types }),
                "内服薬の種類数" to setOf(internalMedicines(views).toString()),
                "診療科" to setOfNotNull(departmentId()?.let { DepartmentTable.get(it).name }, VisitPurposeTable.get(session.visitPurposeId).name),
                "初診からの日数" to setOfNotNull(firstVisit?.let { ChronoUnit.DAYS.between(it, date).toString() }),
            )
        }

        /** BR-155：頓用を除く内服薬の種類。14 日以内の臨時の投薬は数えない */
        private fun internalMedicines(views: List<OrderView>): Int = views.flatMap { (it.content as? Prescription)?.rps.orEmpty() }
            .filter { it.rp.dosageForm == OrderRpDosageForm.内用 && !it.rp.isAsNeeded && !(it.rp.isExcludedFromPolypharmacy && (it.rp.days ?: 0) <= TEMPORARY_DAYS) }
            .flatMap { rp -> rp.items.filter { it.item.facilityMedicineId != null }.map { it.code } }.distinct().size

        private fun engine(views: List<OrderView>) = RuleEngine(catalog, date, patient.id, accounting.id, patient.birthDate?.let { Ages.yearsOn(it, date) }, factsOf(views))

        private fun presentIn(units: List<UnitWithItems>, masters: ItemMasters): List<CountedProcedure> = units.filter { it.unit.claimType != CalculationUnitClaimType.算定しない }
            .flatMap { target -> target.items.mapNotNull { item -> masters.procedureOf(item)?.let { it to PastCalculations.countOf(item.quantity, target.unit.times) } } }
            .groupBy { it.first.code }.map { (code, all) -> CountedProcedure(code, all.first().first.name, all.first().first.categoryCode, all.sumOf { it.second }) }

        /** 自動で付けた項目（★）をいったん外し、条件を満たすものを付け直す */
        fun refreshAutomatic() {
            removeItems(units().flatMap { it.items }.filter { it.origin == CalculationItemOrigin.自動 })
            val engine = engine(importedViews())
            // 自動で付けた行為が、次の加算の前提になることがある
            repeat(MAX_CHAIN) {
                val units = units()
                val masters = ItemMasters.of(units.flatMap { it.items })
                val present = presentIn(units, masters)
                replaceProcedures(engine, units, masters, present)
                val found = engine.suggestions(present)
                if (found.isEmpty()) return
                val procedures = catalog.proceduresOn(found.map { it.code }, date)
                for (suggestion in found) {
                    val procedure = procedures.getValue(suggestion.code)
                    val item = CalculationItem(0, 0, procedure.id, null, null, null, null, BigDecimal.ONE, null, null, false, CalculationItemOrigin.自動)
                    // 前提となる行為があれば、同じ算定単位に入れる
                    val base = suggestion.related?.let { code -> units.firstOrNull { unit -> unit.items.any { masters.procedureOf(it)?.code == code } } }
                    val category = Categories.of(procedure.categoryCode)
                    if (base != null) {
                        CalculationItemTable.add(item.copy(calculationUnitId = base.unit.id))
                    } else if (procedure.pointType == MedicalProcedureMasterPointType.割合加算 || procedure.pointType == MedicalProcedureMasterPointType.割合減算) {
                        // 割合は、同じ診療識別の算定単位の合計に、保険組合せごとに掛ける
                        units.filter { it.unit.categoryCode == category }.map { it.unit.insuranceCombinationId }.distinct().forEach { addUnit(UnitDraft(category, 1, listOf(item)), it, null) }
                    } else {
                        addUnit(UnitDraft(category, 1, listOf(item)), units.firstOrNull { it.unit.categoryCode != Categories.NON_INSURED }?.unit?.insuranceCombinationId ?: defaultCombinationId, null)
                    }
                }
            }
        }

        private fun replaceProcedures(engine: RuleEngine, units: List<UnitWithItems>, masters: ItemMasters, present: List<CountedProcedure>) {
            val replacements = engine.replacements(present)
            if (replacements.isEmpty()) return
            val procedures = catalog.proceduresOn(replacements.values, date)
            for (item in units.flatMap { it.items }.filter { it.origin != CalculationItemOrigin.手動 }) {
                val new = replacements[masters.procedureOf(item)?.code]?.let(procedures::get) ?: continue
                CalculationItemTable.overwrite(item.copy(medicalProcedureMasterId = new.id))
            }
        }

        /** 包括の判定、点数の計算、問題の報告。直した後は、いつも最後に呼ぶ */
        fun finish() {
            resolveCanceled()
            val views = importedViews()
            val engine = engine(views)
            val before = units()
            val masters = ItemMasters.of(before.flatMap { it.items })
            val present = presentIn(before, masters)
            val bundles = engine.bundles(present)
            val bundled = before.map { target ->
                target.copy(
                    items = target.items.map { item ->
                        val bundle = if (target.unit.claimType == CalculationUnitClaimType.常に出来高) null else bundles[masters.procedureOf(item)?.code]
                        if (bundle == item.bundledBy) item else item.copy(bundledBy = bundle).also(CalculationItemTable::overwrite)
                    },
                )
            }
            val points = PointCalculator(masters, engine.adjustments(present), SpecialPrices.of(before.flatMap { it.items }, masters.medicines, date)).pointsOf(bundled)
            for (target in bundled) {
                val unit = target.unit.copy(points = points.getValue(target.unit.id), isAutoCalculated = target.items.isNotEmpty() && target.items.all { it.origin == CalculationItemOrigin.自動 })
                if (unit != target.unit) CalculationUnitTable.overwrite(unit)
            }
            report(bundled, masters, present, engine, views)
        }

        /** BR-150：取り消されたオーダーの項目を、すべて手で削除した */
        private fun resolveCanceled() {
            val withUnits = units().mapNotNull { it.unit.costInvocationId }.toSet()
            val orders = syncsOf(session.id).filter { it.order.status in Orders.CLOSED && it.invocation?.id !in withUnits }.mapNotNull { it.openConflict }
            val administrations = administrationsOf(session).filter { !it.isPerformed && it.invocation?.id !in withUnits }.mapNotNull { it.openConflict }
            (orders + administrations)
                .forEach { CostSyncConflictTable.overwrite(it.copy(resolution = CostSyncConflictResolution.変更を確認済み, isResolved = true)) }
        }

        /** BR-151：問題を作り直す。前と同じ内容なら、解決済みの印を残す */
        private fun report(units: List<UnitWithItems>, masters: ItemMasters, present: List<CountedProcedure>, engine: RuleEngine, views: List<OrderView>) {
            val found = problemsOf(units, masters, present, engine, views).map { (severity, message) -> severity to message.take(MAX_MESSAGE) }.toSet()
            val old = AccountingProblemReportTable.list { AccountingProblemReportTable.sessionAccountingId eq accounting.id }
            old.filter { (it.severity to it.message) !in found }.forEach { AccountingProblemReportTable.remove(it.id) }
            AccountingProblemReportTable.addAll((found - old.map { it.severity to it.message }.toSet()).map { (severity, message) -> AccountingProblemReport(0, accounting.id, null, severity, message, date, false) })
        }

        private fun problemsOf(
            units: List<UnitWithItems>, masters: ItemMasters, present: List<CountedProcedure>, engine: RuleEngine, views: List<OrderView>,
        ): List<Pair<AccountingProblemReportSeverity, String>> = buildList {
            val items = units.flatMap { it.items }
            if (OutpatientRecords.of(session.id)?.status != ClinicalDocumentStatus.承認済) add(RED to "医師が承認した診療録がありません（BR-149）")
            addAll(masterProblems(items, masters))
            val combinations = InsuranceCombinations.of(patient.id)
            val usable = InsuranceCombinations.usable(combinations, date)
            val used = units.map { it.unit.insuranceCombinationId }.toSet()
            combinations.filter { it.record.id in used && it !in usable }.forEach { add(RED to "保険組合せ「${it.record.name}」は、診療日に使えません") }
            val unconsented = items.mapNotNull { it.nonInsuredServiceId }.map(masters.services::getValue).filter { it.needsConsent }.distinct()
            if (unconsented.isNotEmpty()) {
                val consented = UninsuredConsents.collectibleOn(patient.id, date).map { it.nonInsuredServiceId }
                unconsented.filter { it.id !in consented }.forEach { add(RED to "「${it.name}」の同意がないので、徴収できません") }
            }
            for ((code, judgement) in engine.judgeAll(present)) {
                val name = present.first { it.code == code }.name
                judgement.problems.forEach { add(YELLOW to "「$name」：$it") }
                judgement.notes.forEach { add(BLUE to "「$name」：$it") }
            }
            val costs = OrderCosts(catalog, date).of(views)
            val withUnits = units.mapNotNull { it.unit.costInvocationId }.toSet()
            val invocations = syncsOf(session.id).associate { it.order.id to it.invocation?.id }
            for (view in views) {
                costs.getValue(view.order.id).notes.forEach { add(YELLOW to it) }
                if (view.order.kind in WITHOUT_CODE && invocations[view.order.id] !in withUnits) add(YELLOW to "${view.order.kind}のオーダーには、診療行為のコードがありません。算定する項目を手で追加してください")
            }
            val prescribed = views.flatMap { (it.content as? Prescription)?.rps.orEmpty() }.filter { it.rp.dispensing == OrderRpDispensing.院内 }.flatMap { it.items }.filter { it.item.facilityMedicineId != null && !it.item.isBroughtIn }
            val targets = OtcSimilars.targetsOn(prescribed.map { it.code }, date)
            prescribed.filter { it.code in targets && it.otcSimilarJudgement == null }.map { it.name }.distinct()
                .forEach { add(RED to "「$it」は一部保険外療養の対象薬ですが、「○」か「―」が選ばれていません（BR-087）") }
            if (Hospitalizations.ofPatient(patient.id).any { Hospitalizations.isStayingOn(it, date) }) add(YELLOW to "この患者は、診療日に入院しています")
            val suggested = engine.suggestions(present).map { it.code }
            catalog.proceduresOn(suggested, date).values.forEach { add(BLUE to "算定漏れのおそれ：「${it.name}」の条件を満たしています") }
            items.filter { it.origin == CalculationItemOrigin.手動 && it.commentMasterId == null }.map(masters::nameOf).distinct().forEach { add(BLUE to "「$it」は会計で追加した項目です。診療録に記載があるか確かめてください（BR-149）") }
            if (usable.any { it.subsidyIds.isNotEmpty() } && usable.none { it.record.id in used && it.subsidyIds.isNotEmpty() }) add(BLUE to "使える公費があります。保険組合せを確かめてください")
            if (UnverifiedQualifications.openOf(patient.id).isNotEmpty()) add(BLUE to "資格を確認できていません")
            if (PatientBurdens.lacksLimit(patient, date)) add(BLUE to "限度額の区分に合う上限額が登録されていないので、上限を計算していません")
        }

        private fun masterProblems(items: List<CalculationItem>, masters: ItemMasters): List<Pair<AccountingProblemReportSeverity, String>> {
            val procedures = catalog.proceduresOn(masters.procedures.values.map { it.code }, date).mapValues { it.value.id }
            val medicines = catalog.medicinesOn(masters.medicines.values.map { it.code }, date).mapValues { it.value.id }
            val equipment = catalog.equipmentOn(masters.equipment.values.map { it.code }, date).mapValues { it.value.id }
            return items.mapNotNull { item ->
                val code = masters.codeOf(item)
                val (used, current) = when {
                    item.medicalProcedureMasterId != null -> item.medicalProcedureMasterId to procedures[code]
                    item.medicineMasterId != null -> item.medicineMasterId to medicines[code]
                    item.equipmentMasterId != null -> item.equipmentMasterId to equipment[code]
                    else -> return@mapNotNull null
                }
                when (current) {
                    used -> null
                    null -> RED to "「${masters.nameOf(item)}」は、診療日に使えないコードです"
                    else -> YELLOW to "「${masters.nameOf(item)}」は、診療日に合わない版の点数です。取り込み直すか、入れ直してください"
                }
            }.distinct()
        }
    }

    private val WITHOUT_CODE = setOf(OrderKind.照射, OrderKind.リハビリ, OrderKind.輸血)
    private const val TEMPORARY_DAYS = 14
    private const val MAX_CHAIN = 5
    private const val MAX_MESSAGE = 500
}
