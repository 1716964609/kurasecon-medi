package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.BusinessException
import com.sunlightjetrans.kurasecon.medi.common.JobHandler
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.enqueue
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.institutionTransaction
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.slf4j.LoggerFactory

data class InvoiceBatchLine(val item: InvoiceBatchItem, val patient: Patient, val yearMonth: String)

data class InvoiceBatchView(val batch: InvoiceBatch, val lines: List<InvoiceBatchLine>, val succeeded: Int, val failed: Int, val remaining: Int)

/** 入院の一括処理。1 件ずつキューで進めるので、画面を閉じても続く（BR-190） */
object InvoiceBatches {
    private val log = LoggerFactory.getLogger(InvoiceBatches::class.java)
    private const val MAX_ITEMS = 1000
    private const val MAX_MESSAGE = 500

    fun start(kind: InvoiceBatchKind, calendarIds: List<Long>, paymentMethodId: Long? = null, paidAt: OffsetDateTime? = null): InvoiceBatch {
        val ids = calendarIds.distinct()
        if (ids.isEmpty()) reject("患者を一人以上選んでください")
        if (ids.size > MAX_ITEMS) reject("一度に処理できるのは $MAX_ITEMS 件までです")
        CostCalendarTable.getAll(ids)
        val batch = InvoiceBatchTable.add(InvoiceBatch(0, institutionId(), actor().staffId, kind, InvoiceBatchStatus.処理中, AppClock.now(), null, paymentMethodId, paidAt))
        ids.forEach { enqueue(Topic.入院一括処理, InvoiceBatchItemTable.add(InvoiceBatchItem(0, batch.id, it, InvoiceBatchItemResult.未処理)).id) }
        return batch
    }

    /** 1 件を、別のトランザクションで処理する。失敗しても、原因を残して次に進む（A2） */
    fun process(itemId: Long, machine: PaymentMachine) {
        val batch = InvoiceBatchTable.lock(InvoiceBatchItemTable.get(itemId).invoiceBatchId)
        val item = InvoiceBatchItemTable.lock(itemId)
        // 中断した後の分は、未処理のまま残す（A3）
        if (batch.status != InvoiceBatchStatus.処理中 || item.result != InvoiceBatchItemResult.未処理) return
        val error = runCatching {
            institutionTransaction(institutionId()) {
                when (batch.kind) {
                    InvoiceBatchKind.請求 -> InpatientInvoices.create(item.costCalendarId)
                    InvoiceBatchKind.領収 -> Payments.payInFull(machine, item.costCalendarId, batch.paymentMethodId, batch.paidAt!!, batch.requestedBy)
                    InvoiceBatchKind.印刷 -> error("この種類の一括処理は、ここでは行わない")
                }
            }
        }.exceptionOrNull()
        if (error != null && error !is BusinessException) log.warn("一括処理の 1 件に失敗した：item={}, 種類={}", itemId, error.javaClass.simpleName)
        val message = error?.let { (it as? BusinessException)?.reasons?.joinToString("／") ?: "システムの中で問題が起きました" }
        InvoiceBatchItemTable.overwrite(item.copy(result = if (error == null) InvoiceBatchItemResult.成功 else InvoiceBatchItemResult.失敗, errorMessage = message?.take(MAX_MESSAGE)))
        val hasMore = InvoiceBatchItemTable.exists { (InvoiceBatchItemTable.invoiceBatchId eq batch.id) and (InvoiceBatchItemTable.result eq InvoiceBatchItemResult.未処理) }
        if (!hasMore) InvoiceBatchTable.overwrite(batch.copy(status = InvoiceBatchStatus.完了, finishedAt = AppClock.now()))
    }

    fun stop(batchId: Long): InvoiceBatch {
        val batch = InvoiceBatchTable.lock(batchId)
        if (batch.status != InvoiceBatchStatus.処理中) reject("この一括処理は、すでに終わっています")
        return InvoiceBatchTable.save(batch.copy(status = InvoiceBatchStatus.中断, finishedAt = AppClock.now()))
    }

    fun view(batch: InvoiceBatch): InvoiceBatchView {
        val items = InvoiceBatchItemTable.list { InvoiceBatchItemTable.invoiceBatchId eq batch.id }.sortedBy { it.id }
        val calendars = CostCalendarTable.listByIds(items.map { it.costCalendarId })
        val stays = HospitalizationTable.listByIds(calendars.values.map { it.hospitalizationId })
        val patients = PatientTable.listByIds(stays.values.map { it.patientId })
        val lines = items.map { item -> calendars.getValue(item.costCalendarId).let { InvoiceBatchLine(item, patients.getValue(stays.getValue(it.hospitalizationId).patientId), it.yearMonth) } }
        fun count(result: InvoiceBatchItemResult) = items.count { it.result == result }
        return InvoiceBatchView(batch, lines, count(InvoiceBatchItemResult.成功), count(InvoiceBatchItemResult.失敗), count(InvoiceBatchItemResult.未処理))
    }
}

fun processInvoiceBatchItem(machine: PaymentMachine) = JobHandler { itemId -> InvoiceBatches.process(itemId, machine) }

class InvoiceBatchQuery : Query {
    @GraphQLDescription("UC-066 A2：一括処理の進み具合と、失敗した原因")
    fun invoiceBatch(id: Long): InvoiceBatchView = InvoiceBatches.view(InvoiceBatchTable.get(id))
}

class InvoiceBatchMutation : Mutation {
    @GraphQLDescription("UC-066 A2：選んだ患者の請求を、1 件ずつ作成する。進み具合は invoiceBatch で見る")
    fun startInpatientInvoiceBatch(costCalendarIds: List<Long>): InvoiceBatchView = InvoiceBatches.view(InvoiceBatches.start(InvoiceBatchKind.請求, costCalendarIds))

    @GraphQLDescription("UC-066 A3：一括処理を中断する。処理が済んだ分は残る")
    fun stopInvoiceBatch(id: Long): InvoiceBatchView = InvoiceBatches.view(InvoiceBatches.stop(id))
}
