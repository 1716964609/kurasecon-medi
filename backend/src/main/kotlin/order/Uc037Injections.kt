package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.eq

data class InjectionRpInput(
    @GraphQLDescription("手技（BR-097）") val injectionTechnique: String? = null,
    @GraphQLDescription("速度") val infusionRate: String? = null,
    val usageNote: String? = null,
    @GraphQLDescription("隔日投与のとき、間に空ける日数（A1）") val intervalDays: Int? = null,
    @GraphQLDescription("スケールによる指示か") val isSlidingScale: Boolean = false,
    @GraphQLDescription("1 日の中の投与。3 回まで") val timings: List<RpTimingInput> = emptyList(),
    val items: List<RpItemInput>,
)

@GraphQLDescription("A2：病棟の配置薬を使って、すでに投薬した記録")
data class DoneAdministrationInput(
    @GraphQLDescription("実施した日時。省けば、いま") val performedAt: OffsetDateTime? = null,
    @GraphQLDescription("バーコードの認証をしていない理由（BR-129）") val comment: String,
)

data class InjectionInput(
    @GraphQLDescription("期間の日数") val days: Int = 1,
    val rps: List<InjectionRpInput>,
    @GraphQLDescription("「実施済」として作るときだけ入れる（A2）") val administration: DoneAdministrationInput? = null,
) : OrderInput {
    override fun checkContent(date: LocalDate, problems: Problems) {
        content(date, problems)
    }

    private fun content(date: LocalDate, problems: Problems): Map<RpItemInput, OrderedItem> {
        val items = OrderRps.resolve(problems, rps.flatMap { it.items }, date)
        problems.check(rps.isNotEmpty()) { "Rp を一つ以上入力してください" }
        problems.check(rps.size <= 99) { "Rp は 99 までです" }
        problems.check(days in 1..999) { "期間の日数が正しくありません" }
        rps.forEachIndexed { i, rp -> checkRp(problems, "Rp ${i + 1}", rp, rp.items.mapNotNull(items::get)) }
        return items
    }

    override fun plan(context: OrderContext, problems: Problems): OrderPlan {
        val items = content(context.masterDate, problems)
        OrderRps.checkNarcotics(problems, items.values, context)
        if (administration != null) checkAdministration(problems, administration, context, items.values)
        if (rps.size > 1) context.warn("目的の異なる注射は、オーダーを分けることを勧めます（BR-098）")
        return OrderPlan(OrderKind.注射, context.date?.plusDays(days - 1L)) { orderId ->
            rps.forEachIndexed { i, rp ->
                val saved = OrderRps.store(
                    OrderRp(
                        0, orderId, i + 1, null, null, OrderRpDosageForm.注射, isAsNeeded = false, usageNote = rp.usageNote?.ifBlank { null }, isExcludedFromPolypharmacy = false,
                        days = days, intervalDays = rp.intervalDays, injectionTechnique = rp.injectionTechnique, infusionRate = rp.infusionRate?.ifBlank { null }, isSlidingScale = rp.isSlidingScale,
                    ),
                    rp.timings,
                ) { rpId -> rp.items.map { items.getValue(it).toRecord(rpId, null) } }
                if (administration != null) Injections.storeDone(saved, administration)
                else if (context.date != null) TaskTable.addAll(Tasks.expand(saved, OrderRpTimingTable.list { OrderRpTimingTable.orderRpId eq saved.id }, context.date))
            }
        }
    }

    private fun checkRp(problems: Problems, label: String, rp: InjectionRpInput, items: List<OrderedItem>) = with(problems) {
        val medicines = items.filter { it.medicine != null }
        check(!rp.injectionTechnique.isNullOrBlank(), "BR-097") { "$label：手技を入力してください" }
        check(rp.items.any { it.equipmentCode == null }) { "$label：薬品を 1 種類以上入れてください。器材だけでは保存できません" }
        check(medicines.all { OrderRpDosageForm.注射.name in it.facility!!.dosageForms.split("、") }) { "$label：注射薬ではない薬品が混ざっています" }
        check((rp.intervalDays ?: 0) in 0..99) { "$label：間に空ける日数が正しくありません" }
        check(rp.timings.isNotEmpty() || administration != null) { "$label：投与の時刻か時点を入力してください" }
        check(rp.items.none { it.otcJudgement != null }) { "$label：一部保険外療養の判断は、処方だけで入力できます" }
        OrderRps.checkTimings(this, rp.timings, MAX_TIMINGS)
    }

    private fun checkAdministration(problems: Problems, administration: DoneAdministrationInput, context: OrderContext, items: Collection<OrderedItem>) = with(problems) {
        val performedAt = administration.performedAt ?: AppClock.now()
        check(administration.comment.isNotBlank(), "BR-129") { "バーコードの認証をしていない理由を入力してください" }
        check(days == 1) { "「実施済」として作れるのは、1 日分だけです" }
        check(rps.all { it.timings.size <= 1 }) { "「実施済」として作れるのは、1 回分だけです" }
        check(!performedAt.isAfter(AppClock.now())) { "実施した日時が、いまより後です" }
        check(performedAt.toJstDate() == context.date) { "実施した日と、オーダーの日付が合いません" }
        check(items.all { it.medicine == null || it.input.isWardStock }) { "「実施済」として作れるのは、病棟の配置薬だけです" }
    }

    private companion object {
        const val MAX_TIMINGS = 3
    }
}

data class Injection(val rps: List<RpView>) : OrderContent

object Injections {
    /** A2：オーダーと一緒に、実施済の予定と記録を作る */
    fun storeDone(rp: OrderRp, input: DoneAdministrationInput) {
        val performedAt = input.performedAt ?: AppClock.now()
        val timing = OrderRpTimingTable.list { OrderRpTimingTable.orderRpId eq rp.id }.singleOrNull()
        val task = TaskTable.add(Task(0, rp.orderId, rp.id, performedAt.toJstDate(), timing?.scheduledTime, timing?.timing?.name, TaskStatus.実施済))
        Administrations.record(task, performedAt, verifiedByBarcode = false, comment = input.comment)
    }
}

class InjectionMutation : Mutation {
    @GraphQLDescription("UC-037：注射をオーダーする")
    fun orderInjection(header: OrderHeaderInput, input: InjectionInput): OrderView = OrderViews.of(Orders.place(header, input))
}
