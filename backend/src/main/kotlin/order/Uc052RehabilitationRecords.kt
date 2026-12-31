package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.StaffTable
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit
import org.jetbrains.exposed.v1.core.eq

data class RehabilitationRecordInput(
    val startedAt: OffsetDateTime,
    val endedAt: OffsetDateTime,
    val content: String,
    @GraphQLDescription("入院のときに選ぶ費用の、診療行為コード。外来では会計依頼で入力する（BR-133）") val procedureCode: String? = null,
    @GraphQLDescription("単位数。入院のときは必須") val units: Int? = null,
)

data class RehabilitationRecordView(
    @GraphQLDescription("削除した記録でも、履歴として内容を返す") val record: RehabilitationRecord,
    val therapistName: String,
    @GraphQLDescription("選んだ費用") val procedure: MedicalProcedureMaster?,
    @GraphQLDescription("削除した記録に示す文") val notice: String?,
)

@GraphQLDescription("記録する前に示す、オーダーの期間、内容、残りの期限")
data class RehabilitationProgress(
    val order: OrderView,
    @GraphQLDescription("今日を含めた、オーダーの期間の残りの日数。終了日がなければ空") val remainingDays: Int?,
    @GraphQLDescription("今日を含めた、早期加算を算定できる残りの日数。対象でなければ空") val earlyAdditionRemainingDays: Int?,
    @GraphQLDescription("新しい順。削除したものを含む") val records: List<RehabilitationRecordView>,
)

object RehabilitationRecords {
    private const val MAX_UNITS = 24

    fun progress(orderId: Long): RehabilitationProgress {
        val order = OrderViews.of(OrderTable.get(orderId))
        val content = order.content as? RehabilitationContent ?: reject("リハビリのオーダーを選んでください")
        val records = RehabilitationRecordTable.list { RehabilitationRecordTable.orderId eq orderId }.sortedByDescending { it.startedAt }
        return RehabilitationProgress(order, order.order.endDate?.let(::remaining), content.earlyPeriods.maxOfOrNull { it.to }?.let(::remaining), view(records))
    }

    private fun remaining(last: LocalDate): Int = (ChronoUnit.DAYS.between(AppClock.today(), last) + 1).coerceAtLeast(0).toInt()

    fun view(records: List<RehabilitationRecord>): List<RehabilitationRecordView> {
        val staff = StaffTable.listByIds(records.map { it.therapistId })
        val procedures = MedicalProcedureMasterTable.listByIds(records.mapNotNull { it.medicalProcedureMasterId })
        return records.map { RehabilitationRecordView(it, staff.getValue(it.therapistId).name, it.medicalProcedureMasterId?.let(procedures::getValue), "記録は削除されました".takeIf { _ -> it.isDeleted }) }
    }

    fun add(orderId: Long, input: RehabilitationRecordInput): RehabilitationRecordView {
        val order = OrderTable.lock(orderId)
        if (order.kind != OrderKind.リハビリ) reject("リハビリのオーダーを選んでください")
        if (order.status != OrderStatus.有効) reject("オーダーが「${order.status}」なので、記録できません")
        val date = input.startedAt.toJstDate()
        val isInpatient = order.scope == OrderScope.入院
        validate {
            check(input.startedAt < input.endedAt) { "終了時刻を、開始時刻より後にしてください" }
            check(input.endedAt <= AppClock.now()) { "終了時刻が、いまより後です" }
            check(input.endedAt.toJstDate() == date) { "開始と終了は、同じ日にしてください" }
            check(order.startDate != null && date >= order.startDate && (order.endDate == null || date <= order.endDate)) {
                "オーダーの期間（${order.startDate} ～ ${order.endDate ?: "終了日なし"}）の中の時刻を入力してください"
            }
            check(input.content.isNotBlank()) { "内容を入力してください" }
            if (isInpatient) {
                check(input.procedureCode != null && input.units != null) { "費用と単位数を選んでください" }
                check(input.units == null || input.units in 1..MAX_UNITS) { "単位数は 1 から $MAX_UNITS までです" }
            } else {
                check(input.procedureCode == null && input.units == null, "BR-133") { "外来のリハビリの費用と単位数は、会計依頼で入力してください" }
            }
        }
        val procedure = input.procedureCode?.let { NationalMasterLookup.requireProcedure(it, date) }
        val saved = RehabilitationRecordTable.add(
            RehabilitationRecord(0, orderId, order.patientId, actor().staffId, input.startedAt, input.endedAt, input.units ?: 0, input.content, procedure?.id, isDeleted = false),
        )
        Orders.notify(order)
        return view(listOf(saved)).single()
    }

    /** BR-132：削除しても、履歴は残す */
    fun delete(recordId: Long): RehabilitationRecordView {
        val found = RehabilitationRecordTable.get(recordId)
        val order = found.orderId?.let(OrderTable::lock)
        val record = RehabilitationRecordTable.lock(recordId)
        if (record.isDeleted) reject("すでに削除した記録です")
        val saved = RehabilitationRecordTable.save(record.copy(isDeleted = true))
        if (order != null) {
            Orders.recordStatus(order, "${record.startedAt.toJstDate()} のリハビリの記録を削除")
            Orders.notify(order)
        }
        return view(listOf(saved)).single()
    }
}

class RehabilitationRecordQuery : Query {
    @GraphQLDescription("UC-052：リハビリのオーダーの期間、内容、残りの期限と、実施の記録")
    fun rehabilitationProgress(orderId: Long): RehabilitationProgress = RehabilitationRecords.progress(orderId)
}

class RehabilitationRecordMutation : Mutation {
    @GraphQLDescription("UC-052：リハビリの実施を記録する。療法士は、記録する本人になる")
    fun recordRehabilitation(orderId: Long, input: RehabilitationRecordInput): RehabilitationRecordView = RehabilitationRecords.add(orderId, input)

    @GraphQLDescription("UC-052：リハビリの記録を削除する。削除した後も履歴に残る（BR-132）")
    fun deleteRehabilitationRecord(id: Long): RehabilitationRecordView = RehabilitationRecords.delete(id)
}
