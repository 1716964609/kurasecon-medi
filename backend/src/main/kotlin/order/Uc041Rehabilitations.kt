package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.Holidays
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalization
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientDisease
import com.sunlightjetrans.kurasecon.medi.karte.PatientDiseaseTable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.MonthDay
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList

@GraphQLDescription("急性期リハビリテーション加算の対象の状態と期間（BR-261）")
data class RehabilitationAcutePeriodInput(
    val state: RehabilitationAcutePeriodState,
    @GraphQLDescription("感染症の疑いか。エだけで使い、開始日だけを対象にする") val isSuspected: Boolean = false,
    val startedOn: LocalDate,
    @GraphQLDescription("続いていれば空") val endedOn: LocalDate? = null,
) {
    internal fun toRecord(orderId: Long) = RehabilitationAcutePeriod(0, orderId, state, isSuspected, startedOn, endedOn)
}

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
    @GraphQLDescription("早期、初期、急性期、休日の加算の対象か。省けば、加算の期限から判断する。外来では入れない（BR-105）") val additionTarget: RehabilitationOrderDetailAdditionTarget? = null,
    @GraphQLDescription("加算の起算日の種別。省けば、起算日の種別と同じ") val additionStartReason: RehabilitationOrderDetailAdditionStartReason? = null,
    @GraphQLDescription("加算の起算日。省けば、起算日。心大血管と呼吸器では、7 日目を数えるもとの日（BR-259）") val additionStartDate: LocalDate? = null,
    @GraphQLDescription("急性期の対象の状態と期間。いくつでも登録できる") val acutePeriods: List<RehabilitationAcutePeriodInput> = emptyList(),
    @GraphQLDescription("早期加算に使う入院日。省けば、引き継ぐときは転院前の入院日、そうでなければ今回の入院日") val earlyAdditionAdmissionDate: LocalDate? = null,
    val previousAdmissionDate: LocalDate? = null,
    @GraphQLDescription("転院前のリハビリを引き継ぐか") val isTransferredIn: Boolean = false,
) : OrderInput {
    override fun checkContent(date: LocalDate, problems: Problems) {
        problems.check(hasPt || hasOt || hasSt) { "PT、OT、ST から一つ以上を選んでください" }
        for ((name, isChosen, text) in listOf(Triple("PT", hasPt, ptContent), Triple("OT", hasOt, otContent), Triple("ST", hasSt, stContent))) {
            problems.check(isChosen || text.isNullOrBlank()) { "$name の内容を書くときは、$name を選んでください" }
        }
    }

    override fun plan(context: OrderContext, problems: Problems): OrderPlan {
        val detail = detail(context.patient.id, context.hospitalization, context.masterDate, problems)
        return OrderPlan(OrderKind.リハビリ, endDate) {
            RehabilitationOrderDetailTable.add(detail.copy(orderId = it))
            storeAcutePeriods(it)
        }
    }

    fun storeAcutePeriods(orderId: Long) = RehabilitationAcutePeriodTable.addAll(acutePeriods.map { it.toRecord(orderId) })

    fun detail(patientId: Long, stay: Hospitalization?, startDate: LocalDate, problems: Problems): RehabilitationOrderDetail {
        val disease = PatientDiseaseTable.get(patientDiseaseId)
        problems.check(disease.patientId == patientId) { "ほかの患者の傷病名です" }
        checkContent(startDate, problems)
        problems.check(startDateForLimit <= startDate) { "起算日が、オーダーの開始日より後です" }
        problems.check(endDate == null || endDate >= startDate) { "終了日が、開始日より前です" }
        val plain = RehabilitationOrderDetail(
            0, 0, diseaseCategory, patientDiseaseId, startReason, startDateForLimit, hasPt, hasOt, hasSt,
            ptContent.filled(), otContent.filled(), stContent.filled(), complication.filled(), contraindication.filled(), goal.filled(), location.filled(), planEvaluatedOn,
            previousAdmissionDate = previousAdmissionDate, isTransferredIn = isTransferredIn,
        )
        if (stay == null) {
            val hasAddition = additionTarget != null || additionStartReason != null || additionStartDate != null || earlyAdditionAdmissionDate != null || acutePeriods.isNotEmpty()
            problems.check(!hasAddition, "BR-105") { "外来のリハビリの加算は、会計依頼で入力してください" }
            return plain
        }
        problems.check(!isTransferredIn || previousAdmissionDate != null) { "転院前の入院日を入力してください" }
        val reason = additionStartReason ?: RehabilitationOrderDetailAdditionStartReason.entries.firstOrNull { it.name == startReason.name }
        val eventOn = additionStartDate ?: startDateForLimit
        val admission = earlyAdditionAdmissionDate ?: previousAdmissionDate.takeIf { isTransferredIn } ?: stay.admittedOn
        val candidate = plain.copy(
            additionTarget = RehabilitationOrderDetailAdditionTarget.対象, additionStartReason = reason, additionStartDate = eventOn, earlyAdditionAdmissionDate = admission,
        )
        val isOpen = reason != null && RehabilitationAdditions.periods(candidate, startDate, emptyList()).any { it.to >= startDate && (endDate == null || it.from <= endDate) }
        val target = additionTarget ?: if (isOpen) RehabilitationOrderDetailAdditionTarget.対象 else RehabilitationOrderDetailAdditionTarget.対象外
        if (target == RehabilitationOrderDetailAdditionTarget.対象) {
            problems.check(reason != null, "BR-259") { "加算の起算日の種別（発症日、手術日、急性増悪日）を選んでください" }
            problems.check(reason == null || isOpen, "BR-104") { "加算の期限を過ぎています" }
            problems.check(eventOn <= startDate, "BR-259") { "加算の起算日が、オーダーの開始日より後です" }
        }
        checkAcutePeriods(problems, target)
        return candidate.copy(additionTarget = target)
    }

    private fun checkAcutePeriods(problems: Problems, target: RehabilitationOrderDetailAdditionTarget) {
        problems.check(acutePeriods.isEmpty() || target == RehabilitationOrderDetailAdditionTarget.対象, "BR-261") { "急性期の状態を入れるのは、加算の対象のときだけです" }
        for (one in acutePeriods) {
            problems.check(one.endedOn == null || one.endedOn >= one.startedOn, "BR-261") { "状態「${one.state}」の終了日が、開始日より前です" }
            problems.check(!one.isSuspected || one.state == RehabilitationAcutePeriodState.エ, "BR-261") { "疑いを付けられるのは、感染症（エ）だけです" }
        }
        val overlapping = acutePeriods.groupBy { it.state }.filterValues { same ->
            same.map { it.toRecord(0).coverage }.sortedBy { it.from }.zipWithNext().any { (a, b) -> a.overlaps(b) }
        }.keys
        problems.check(overlapping.isEmpty(), "BR-261") { "同じ状態の期間が重なっています：${overlapping.joinToString("、")}" }
    }
}

/** 対象になる期間。感染症の疑いは初日だけ（BR-261） */
val RehabilitationAcutePeriod.coverage get() = Period(startedOn, if (isSuspected) startedOn else endedOn)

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
    const val BEFORE_REVISION = "起算日から 30 日以内"
    const val FIRST_DAYS = "1～3 日"
    const val LATER_DAYS = "4～14 日"

    /** 2026 年 6 月からは入院日から 14 日以内、それより前は起算日から 30 日以内。月をまたぐときは、それぞれの日の規則を使う */
    fun periods(countedFrom: LocalDate, admittedOn: LocalDate?): List<EarlyRehabilitationPeriod> {
        val old = EarlyRehabilitationPeriod(BEFORE_REVISION, countedFrom, minOf(countedFrom.plusDays(29), REVISED_ON.minusDays(1)))
        val new = admittedOn?.let {
            listOf(EarlyRehabilitationPeriod(FIRST_DAYS, it, it.plusDays(2)), EarlyRehabilitationPeriod(LATER_DAYS, it.plusDays(3), it.plusDays(13)))
        }.orEmpty().map { it.copy(from = maxOf(it.from, REVISED_ON)) }
        return (listOf(old) + new).filter { it.from <= it.to }
    }
}

/** 入院のリハビリに付く四つの加算 */
enum class RehabilitationAddition { 早期, 初期, 急性期, 休日 }

@GraphQLDescription("加算を算定できる期間。休日の加算は、この期間の中の休日だけに付く")
data class RehabilitationAdditionPeriod(
    val addition: RehabilitationAddition,
    @GraphQLDescription("早期は日数の区分、急性期は状態の記号。ほかは空") val label: String?,
    val from: LocalDate, val to: LocalDate,
)

/** BR-104、BR-259～262：加算の期限 */
object RehabilitationAdditions {
    /** 早期の加算の、日数の区分 */
    val EARLY_LABELS = listOf(EarlyRehabilitation.BEFORE_REVISION, EarlyRehabilitation.FIRST_DAYS, EarlyRehabilitation.LATER_DAYS)
    private const val DAYS_FROM_START = 14L
    private const val DAYS_FOR_HOLIDAY = 30L
    private const val DAYS_TO_WAIT = 7L
    private val HOLIDAY_STARTS_ON: LocalDate = LocalDate.of(2026, 6, 1)
    private val WAITING = setOf(RehabilitationOrderDetailDiseaseCategory.心大血管, RehabilitationOrderDetailDiseaseCategory.呼吸器)
    private val YEAR_END = setOf(MonthDay.of(12, 29), MonthDay.of(12, 30), MonthDay.of(12, 31), MonthDay.of(1, 2), MonthDay.of(1, 3))

    /** 治療開始日。起算日の種別が治療開始日ならその日、そうでなければオーダーの開始日 */
    private fun treatmentStartedOn(detail: RehabilitationOrderDetail, orderStart: LocalDate) =
        if (detail.startReason == RehabilitationOrderDetailStartReason.治療開始日) detail.startDateForLimit else orderStart

    /** BR-259：加算の起算日。心大血管と呼吸器では、発症日などから 7 日目と、治療開始日の、早いほう */
    fun countedFrom(detail: RehabilitationOrderDetail, orderStart: LocalDate): LocalDate? = detail.additionStartDate?.let {
        if (detail.diseaseCategory in WAITING) minOf(waitedFrom(detail.diseaseCategory, it), treatmentStartedOn(detail, orderStart)) else it
    }

    /** 発症日などだけから決まる起算日。心大血管と呼吸器では 7 日目 */
    fun waitedFrom(category: RehabilitationOrderDetailDiseaseCategory, eventOn: LocalDate): LocalDate = if (category in WAITING) eventOn.plusDays(DAYS_TO_WAIT - 1) else eventOn

    /** 四つの加算の期限。対象でなければ空 */
    fun periods(detail: RehabilitationOrderDetail, orderStart: LocalDate, acute: List<RehabilitationAcutePeriod>): List<RehabilitationAdditionPeriod> {
        val from = countedFrom(detail, orderStart)
        if (detail.additionTarget != RehabilitationOrderDetailAdditionTarget.対象 || from == null) return emptyList()
        val limit = from.plusDays(DAYS_FROM_START - 1)
        val early = EarlyRehabilitation.periods(from, detail.earlyAdditionAdmissionDate).map { RehabilitationAdditionPeriod(RehabilitationAddition.早期, it.label, it.from, it.to) }
        val states = acute.sortedWith(compareBy({ it.startedOn }, { it.state })).map { RehabilitationAdditionPeriod(RehabilitationAddition.急性期, it.state.name, maxOf(from, it.startedOn), minOf(limit, it.coverage.to ?: limit)) }
        val holiday = RehabilitationAdditionPeriod(RehabilitationAddition.休日, null, maxOf(from, HOLIDAY_STARTS_ON), from.plusDays(DAYS_FOR_HOLIDAY - 1))
        return (early + RehabilitationAdditionPeriod(RehabilitationAddition.初期, null, from, limit) + states + holiday).filter { it.from <= it.to }
    }

    /** BR-262：休日の加算が付く日 */
    fun isHoliday(date: LocalDate) = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY || MonthDay.from(date) in YEAR_END || Holidays.isHoliday(date)

    /** その日の実施に付く加算 */
    fun on(date: LocalDate, periods: List<RehabilitationAdditionPeriod>): List<RehabilitationAdditionPeriod> =
        periods.filter { date in it.from..it.to && (it.addition != RehabilitationAddition.休日 || isHoliday(date)) }
}

data class RehabilitationContent(
    val detail: RehabilitationOrderDetail,
    val disease: PatientDisease,
    @GraphQLDescription("早期加算を算定できる期間（BR-104）。加算の対象でないときと、外来では空") val earlyPeriods: List<EarlyRehabilitationPeriod>,
    @GraphQLDescription("標準的算定日数に達する日。終了日を決めるときの目安（BR-237）") val standardLimitOn: LocalDate,
    @GraphQLDescription("急性期の対象の状態と期間") val acutePeriods: List<RehabilitationAcutePeriod>,
    @GraphQLDescription("加算の起算日。心大血管と呼吸器では、7 日目と治療開始日の早いほう（BR-259）") val additionCountedFrom: LocalDate?,
    @GraphQLDescription("早期、初期、急性期、休日の加算の期限。加算の対象でないときと、外来では空") val additionPeriods: List<RehabilitationAdditionPeriod>,
) : OrderContent

object Rehabilitations {
    fun of(orderIds: List<Long>): Map<Long, RehabilitationContent> {
        val details = RehabilitationOrderDetailTable.list { RehabilitationOrderDetailTable.orderId inList orderIds }
        val diseases = PatientDiseaseTable.listByIds(details.map { it.patientDiseaseId })
        val starts = OrderTable.listByIds(orderIds).mapValues { it.value.startDate }
        val acute = RehabilitationAcutePeriodTable.list { RehabilitationAcutePeriodTable.orderId inList orderIds }.sortedWith(compareBy({ it.startedOn }, { it.state }, { it.id })).groupBy { it.orderId }
        return details.associate { detail ->
            val start = starts[detail.orderId] ?: detail.startDateForLimit
            val states = acute[detail.orderId].orEmpty()
            val periods = RehabilitationAdditions.periods(detail, start, states)
            detail.orderId to RehabilitationContent(
                detail, diseases.getValue(detail.patientDiseaseId), periods.filter { it.addition == RehabilitationAddition.早期 }.map { EarlyRehabilitationPeriod(it.label!!, it.from, it.to) },
                StandardRehabilitationDays.reachedOn(detail.diseaseCategory, detail.startDateForLimit), states, RehabilitationAdditions.countedFrom(detail, start), periods,
            )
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
        // 記号に分けられなかった古い状態は、新しい状態を入れるまで残す
        RehabilitationOrderDetailTable.overwrite(detail.copy(id = before.detail.id, orderId = orderId, acuteState = before.detail.acuteState.takeIf { input.acutePeriods.isEmpty() }))
        before.acutePeriods.forEach { RehabilitationAcutePeriodTable.remove(it.id) }
        input.storeAcutePeriods(orderId)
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
            "終了日" to order.endDate?.toString(), "備考" to order.note, "加算の対象" to additionTarget?.name, "加算の対象となる状態" to (content.acutePeriods.map(::describe) + listOfNotNull(acuteState)).joinToString("、").ifEmpty { null },
            "加算の起算日の種別" to additionStartReason?.name,
            "加算の起算日" to additionStartDate?.toString(), "早期加算に使う入院日" to earlyAdditionAdmissionDate?.toString(),
            "転院前の入院日" to previousAdmissionDate?.toString(), "転院前の引き継ぎ" to if (isTransferredIn) "あり" else "なし",
        )
    }
}

private fun describe(period: RehabilitationAcutePeriod): String = with(period) { if (isSuspected) "$state（疑い）$startedOn" else "$state $startedOn～${endedOn ?: ""}" }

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
