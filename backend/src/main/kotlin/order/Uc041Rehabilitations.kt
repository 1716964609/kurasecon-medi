package com.sunlightjetrans.henrypoc.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.henrypoc.common.Problems
import com.sunlightjetrans.henrypoc.common.reject
import com.sunlightjetrans.henrypoc.common.toJstDate
import com.sunlightjetrans.henrypoc.common.validate
import com.sunlightjetrans.henrypoc.karte.Hospitalization
import com.sunlightjetrans.henrypoc.karte.HospitalizationTable
import com.sunlightjetrans.henrypoc.karte.PatientDisease
import com.sunlightjetrans.henrypoc.karte.PatientDiseaseTable
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList

data class RehabilitationInput(
    val diseaseCategory: RehabilitationOrderDetailDiseaseCategory,
    @GraphQLDescription("診断名") val patientDiseaseId: Long,
    @GraphQLDescription("起算日の種別") val startReason: RehabilitationOrderDetailStartReason,
    @GraphQLDescription("起算日") val startDateForLimit: LocalDate,
    val hasPt: Boolean = false,
    val hasOt: Boolean = false,
    val hasSt: Boolean = false,
    @GraphQLDescription("理学療法の内容と備考") val ptContent: String? = null,
    @GraphQLDescription("作業療法の内容と備考") val otContent: String? = null,
    @GraphQLDescription("言語聴覚療法の内容と備考") val stContent: String? = null,
    @GraphQLDescription("合併症") val complication: String? = null,
    @GraphQLDescription("禁忌・注意事項") val contraindication: String? = null,
    @GraphQLDescription("治療方針・ゴール") val goal: String? = null,
    @GraphQLDescription("実施場所") val location: String? = null,
    @GraphQLDescription("計画評価の実施日") val planEvaluatedOn: LocalDate? = null,
    @GraphQLDescription("期間の最後の日") val endDate: LocalDate? = null,
    @GraphQLDescription("加算の対象。省けば、早期加算の期限から判断する。外来では入れない（BR-105）") val additionTarget: RehabilitationOrderDetailAdditionTarget? = null,
    @GraphQLDescription("急性期リハビリテーション加算の対象となる状態") val acuteState: String? = null,
    @GraphQLDescription("加算の起算日。省けば、起算日") val additionStartDate: LocalDate? = null,
    @GraphQLDescription("早期加算に使う入院日。省けば、引き継ぐときは転院前の入院日、そうでなければ今回の入院日") val earlyAdditionAdmissionDate: LocalDate? = null,
    val previousAdmissionDate: LocalDate? = null,
    @GraphQLDescription("転院前のリハビリを引き継ぐか") val isTransferredIn: Boolean = false,
) : OrderInput {
    override fun plan(context: OrderContext, problems: Problems): OrderPlan {
        val detail = detail(context.patient.id, context.hospitalization, context.masterDate, problems)
        return OrderPlan(OrderKind.リハビリ, endDate) { RehabilitationOrderDetailTable.add(detail.copy(orderId = it)) }
    }

    fun detail(patientId: Long, stay: Hospitalization?, startDate: LocalDate, problems: Problems): RehabilitationOrderDetail {
        val disease = PatientDiseaseTable.get(patientDiseaseId)
        problems.check(disease.patientId == patientId) { "ほかの患者の傷病名です" }
        problems.check(hasPt || hasOt || hasSt) { "PT、OT、ST から一つ以上を選んでください" }
        for ((name, isChosen, text) in listOf(Triple("PT", hasPt, ptContent), Triple("OT", hasOt, otContent), Triple("ST", hasSt, stContent))) {
            problems.check(isChosen || text.isNullOrBlank()) { "$name の内容を書くときは、$name を選んでください" }
        }
        problems.check(startDateForLimit <= startDate) { "起算日が、オーダーの開始日より後です" }
        problems.check(endDate == null || endDate >= startDate) { "終了日が、開始日より前です" }
        val plain = RehabilitationOrderDetail(
            0, 0, diseaseCategory, patientDiseaseId, startReason, startDateForLimit, hasPt, hasOt, hasSt,
            ptContent.filled(), otContent.filled(), stContent.filled(), complication.filled(), contraindication.filled(), goal.filled(), location.filled(), planEvaluatedOn,
            previousAdmissionDate = previousAdmissionDate, isTransferredIn = isTransferredIn,
        )
        if (stay == null) {
            problems.check(additionTarget == null && acuteState == null && additionStartDate == null && earlyAdditionAdmissionDate == null, "BR-105") { "外来のリハビリの加算は、会計依頼で入力してください" }
            return plain
        }
        problems.check(!isTransferredIn || previousAdmissionDate != null) { "転院前の入院日を入力してください" }
        val countedFrom = additionStartDate ?: startDateForLimit
        val admission = earlyAdditionAdmissionDate ?: previousAdmissionDate.takeIf { isTransferredIn } ?: stay.admittedOn
        val isEarly = EarlyRehabilitation.periods(countedFrom, admission).any { it.to >= startDate && (endDate == null || it.from <= endDate) }
        val target = additionTarget ?: if (isEarly) RehabilitationOrderDetailAdditionTarget.早期リハ else RehabilitationOrderDetailAdditionTarget.対象外
        problems.check(target != RehabilitationOrderDetailAdditionTarget.早期リハ || isEarly, "BR-104") { "早期加算の期限を過ぎています" }
        problems.check(target != RehabilitationOrderDetailAdditionTarget.急性期リハ || !acuteState.isNullOrBlank()) { "急性期リハビリテーション加算の対象となる状態を入力してください" }
        return plain.copy(additionTarget = target, acuteState = acuteState?.ifBlank { null }, additionStartDate = countedFrom, earlyAdditionAdmissionDate = admission)
    }
}

private fun String?.filled() = this?.trim()?.ifEmpty { null }

/** BR-237：標準的算定日数。起算日を 1 日目と数えて、その日数に達する日 */
object StandardRehabilitationDays {
    fun of(category: RehabilitationOrderDetailDiseaseCategory): Int = when (category) {
        RehabilitationOrderDetailDiseaseCategory.心大血管 -> 150
        RehabilitationOrderDetailDiseaseCategory.脳血管 -> 180
        RehabilitationOrderDetailDiseaseCategory.廃用症候群 -> 120
        RehabilitationOrderDetailDiseaseCategory.運動器 -> 150
        RehabilitationOrderDetailDiseaseCategory.呼吸器 -> 90
    }

    fun reachedOn(category: RehabilitationOrderDetailDiseaseCategory, startDate: LocalDate): LocalDate = startDate.plusDays(of(category) - 1L)
}

@GraphQLDescription("早期加算を算定できる期間")
data class EarlyRehabilitationPeriod(val label: String, val from: LocalDate, val to: LocalDate)

/** BR-104：早期加算の期限 */
object EarlyRehabilitation {
    private val REVISED_ON: LocalDate = LocalDate.of(2026, 6, 1)

    /** 2026 年 6 月からは入院日から 14 日以内、それより前は起算日から 30 日以内。月をまたぐときは、それぞれの日の規則を使う */
    fun periods(countedFrom: LocalDate, admittedOn: LocalDate?): List<EarlyRehabilitationPeriod> {
        val old = EarlyRehabilitationPeriod("起算日から 30 日以内", countedFrom, minOf(countedFrom.plusDays(29), REVISED_ON.minusDays(1)))
        val new = admittedOn?.let {
            listOf(EarlyRehabilitationPeriod("1～3 日", it, it.plusDays(2)), EarlyRehabilitationPeriod("4～14 日", it.plusDays(3), it.plusDays(13)))
        }.orEmpty().map { it.copy(from = maxOf(it.from, REVISED_ON)) }
        return (listOf(old) + new).filter { it.from <= it.to }
    }
}

data class RehabilitationContent(
    val detail: RehabilitationOrderDetail,
    val disease: PatientDisease,
    @GraphQLDescription("早期加算を算定できる期間（BR-104）。早期加算の対象でないときと、外来では空") val earlyPeriods: List<EarlyRehabilitationPeriod>,
    @GraphQLDescription("標準的算定日数に達する日。終了日を決めるときの目安（BR-237）") val standardLimitOn: LocalDate,
) : OrderContent

object Rehabilitations {
    fun of(orderIds: List<Long>): Map<Long, RehabilitationContent> {
        val details = RehabilitationOrderDetailTable.list { RehabilitationOrderDetailTable.orderId inList orderIds }
        val diseases = PatientDiseaseTable.listByIds(details.map { it.patientDiseaseId })
        return details.associate { detail ->
            val countedFrom = detail.additionStartDate.takeIf { detail.additionTarget == RehabilitationOrderDetailAdditionTarget.早期リハ }
            detail.orderId to RehabilitationContent(detail, diseases.getValue(detail.patientDiseaseId), countedFrom?.let { EarlyRehabilitation.periods(it, detail.earlyAdditionAdmissionDate) }.orEmpty(), StandardRehabilitationDays.reachedOn(detail.diseaseCategory, detail.startDateForLimit))
        }
    }

    fun recordedDates(orderId: Long): List<LocalDate> = RehabilitationRecordTable.list {
        (RehabilitationRecordTable.orderId eq orderId) and (RehabilitationRecordTable.isDeleted eq false)
    }.flatMap { listOf(it.startedAt.toJstDate(), it.endedAt.toJstDate()) }

    private fun lockOpen(orderId: Long): Order {
        val order = OrderTable.lock(orderId)
        if (order.kind != OrderKind.リハビリ) reject("リハビリのオーダーを選んでください")
        if (order.status in Orders.CLOSED) reject("取り消したオーダーは変えられません")
        return order
    }

    /** A2：職員も編集できる（BR-102）。前後の差分を履歴に残す */
    fun update(orderId: Long, startDate: LocalDate, note: String?, input: RehabilitationInput): Order {
        val order = lockOpen(orderId)
        val before = of(listOf(orderId)).getValue(orderId)
        val stay = order.hospitalizationId?.let(HospitalizationTable::get)
        val dates = recordedDates(orderId)
        lateinit var detail: RehabilitationOrderDetail
        validate {
            detail = input.detail(order.patientId, stay, startDate, this)
            check(stay?.admittedOn == null || startDate >= stay.admittedOn) { "開始日が入院日より前です" }
            check(dates.all { it >= startDate }) { "開始日を、実施記録より後にはできません" }
            check(input.endDate == null || dates.all { it <= input.endDate }) { "終了日を、実施記録より前にはできません" }
        }
        RehabilitationOrderDetailTable.overwrite(detail.copy(id = before.detail.id, orderId = orderId))
        val edited = OrderTable.save(
            order.copy(startDate = startDate, endDate = input.endDate, note = note?.ifBlank { null }, status = Orders.pending()),
        )
        Orders.recordStatus(edited, null, differences(order, before, edited, of(listOf(orderId)).getValue(orderId)))
        Orders.notify(edited)
        return edited
    }

    /** A3：職員も取り消せる（BR-102） */
    fun cancel(orderId: Long, reason: String): Order {
        val order = lockOpen(orderId)
        if (reason.isBlank()) reject("取り消す理由を入力してください")
        if (recordedDates(orderId).isNotEmpty()) reject("実施記録があるので取り消せません。先に記録を削除してください", "BR-132")
        return Orders.close(order, OrderStatus.取消済, reason)
    }

    private fun differences(oldOrder: Order, old: RehabilitationContent, newOrder: Order, new: RehabilitationContent): String? {
        val before = describe(oldOrder, old)
        val after = describe(newOrder, new)
        return before.keys.filter { before[it] != after[it] }.joinToString("\n") { "$it：${before[it] ?: "なし"} → ${after[it] ?: "なし"}" }.ifEmpty { null }
    }

    private fun describe(order: Order, content: RehabilitationContent): Map<String, String?> = with(content.detail) {
        linkedMapOf(
            "疾患別の区分" to diseaseCategory.name, "診断名" to content.disease.displayName, "起算日の種別" to startReason.name, "起算日" to "$startDateForLimit",
            "内容" to listOfNotNull("PT".takeIf { hasPt }, "OT".takeIf { hasOt }, "ST".takeIf { hasSt }).joinToString("、"),
            "PT の内容" to ptContent, "OT の内容" to otContent, "ST の内容" to stContent, "合併症" to complication, "禁忌・注意事項" to contraindication,
            "治療方針・ゴール" to goal, "実施場所" to location, "計画評価の実施日" to planEvaluatedOn?.toString(), "開始日" to order.startDate?.toString(),
            "終了日" to order.endDate?.toString(), "備考" to order.note, "加算の対象" to additionTarget?.name, "加算の対象となる状態" to acuteState,
            "加算の起算日" to additionStartDate?.toString(), "早期加算に使う入院日" to earlyAdditionAdmissionDate?.toString(),
            "転院前の入院日" to previousAdmissionDate?.toString(), "転院前の引き継ぎ" to if (isTransferredIn) "あり" else "なし",
        )
    }
}

class StandardRehabilitationQuery : Query {
    @GraphQLDescription("UC-041 手順 4：標準的算定日数に達する日。期間の初期値ではなく、目安として示す（BR-237）")
    fun standardRehabilitationLimit(diseaseCategory: RehabilitationOrderDetailDiseaseCategory, startDateForLimit: LocalDate): LocalDate =
        StandardRehabilitationDays.reachedOn(diseaseCategory, startDateForLimit)
}

class RehabilitationMutation : Mutation {
    @GraphQLDescription("UC-041：リハビリをオーダーする")
    fun orderRehabilitation(header: OrderHeaderInput, input: RehabilitationInput): OrderView = OrderViews.of(Orders.place(header, input))

    @GraphQLDescription("UC-041 A2：リハビリのオーダーを編集する。職員もできる（BR-102）")
    fun updateRehabilitation(orderId: Long, startDate: LocalDate, note: String? = null, input: RehabilitationInput): OrderView =
        OrderViews.of(Rehabilitations.update(orderId, startDate, note, input))

    @GraphQLDescription("UC-041 A3：リハビリのオーダーを取り消す。職員もできる（BR-102）")
    fun cancelRehabilitation(orderId: Long, reason: String): OrderView = OrderViews.of(Rehabilitations.cancel(orderId, reason))
}
