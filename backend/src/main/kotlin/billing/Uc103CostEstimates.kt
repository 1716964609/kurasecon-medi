package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.rehearse
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalization
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombination
import com.sunlightjetrans.kurasecon.medi.karte.MASTER_EDIT
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.Session
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import com.sunlightjetrans.kurasecon.medi.order.Order
import com.sunlightjetrans.kurasecon.medi.order.OrderDescriptions
import com.sunlightjetrans.kurasecon.medi.order.OrderKind
import com.sunlightjetrans.kurasecon.medi.order.OrderTable
import com.sunlightjetrans.kurasecon.medi.order.OrderViews
import com.sunlightjetrans.kurasecon.medi.order.Orders
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.notInList

data class SelfPayStandardInput(val yenPerPoint: BigDecimal, val validFrom: LocalDate, val validTo: LocalDate? = null)

@GraphQLDescription("会計と同じ計算で試算した額（BR-482）")
data class CostEstimatePreview(
    @GraphQLDescription("日本の公的な保険があるか（BR-480）") val hasJapaneseInsurance: Boolean,
    @GraphQLDescription("使う保険の組合せ。または「日本の公的な保険なし」") val insuranceName: String,
    @GraphQLDescription("1 点の単価（円）。日本の保険があれば 10") val yenPerPoint: BigDecimal,
    val points: BigDecimal,
    @GraphQLDescription("患者が払う額の試算（円）") val calculatedAmount: BigDecimal,
    @GraphQLDescription("高額療養費の、自己負担の上限（A4）") val burdenLimit: BigDecimal?,
    @GraphQLDescription("含まれるもの。オーダーの名前") val contents: List<String>,
    @GraphQLDescription("計算できなかったものなど") val problems: List<String>,
)

data class CostEstimateView(
    val estimate: CostEstimate,
    @GraphQLDescription("いまの会計の額（円）") val currentAmount: BigDecimal,
    @GraphQLDescription("上の額の 8 割を超えた（A2）") val isNearLimit: Boolean,
)

data class CostEstimateInput(
    val patientId: Long, val sessionId: Long? = null, val hospitalizationId: Long? = null, val calculatedAmount: BigDecimal, val lowAmount: BigDecimal, val highAmount: BigDecimal,
    val contents: String, val language: String, val answer: CostEstimateAnswer,
)

object CostEstimates {
    private const val NO_INSURANCE = "日本の公的な保険なし"
    private const val MAX_CONTENTS = 1000
    private const val MAX_LANGUAGE = 20

    /** 計算した分。[date] は、単価を選ぶ日 */
    private class Part(val combinationId: Long, val name: String, val points: Int, val counted: BigDecimal, val date: LocalDate)

    // ここから、試算（手順 2）

    /** 外来。承認待ちのものは承認され、まだ実施していないものは実施したことにして、会計を試算する */
    fun preview(session: Session): CostEstimatePreview {
        val date = session.scheduledAt.toJstDate()
        return rehearse {
            SessionHintTrials.assumeDone(session)
            OutpatientAccountings.calculateForTrial(session, importsRest = true)
            val view = OutpatientAccountingViews.of(OutpatientAccountings.ofSession(session.id)!!)
            val waiting = view.unimportedOrders.filter { !it.isOtherDepartment }
            val names = namesOf(OrderTable.listByIds((view.units.mapNotNull { it.orderId } + waiting.map { it.orderId }).toSet()).values)
            val included = view.units.mapNotNull { it.orderId }.distinct()
            previewOf(
                view.charges.map { Part(it.insuranceCombinationId, it.insuranceName, it.points, it.amount, date) }, SelfPayPrices.defaultOf(session), date,
                view.privateAmount + view.specialCharges.fold(BigDecimal.ZERO) { sum, it -> sum + it.total },
                view.charges.mapNotNull { it.limitAmount }.maxOrNull(), included.flatMap(names::getValue),
                waiting.map { "「${names.getValue(it.orderId).joinToString("、")}」は含まれていません。${it.reason}" } +
                    listOfNotNull(
                        "同じ日の、他の診療科のオーダーは含まれていません".takeIf { view.unimportedOrders.any { it.isOtherDepartment } },
                        "手で入れた項目と重なるか、取り込んだ後に変わったオーダーがあります。会計で確かめてください".takeIf { view.conflicts.isNotEmpty() },
                        "限度額適用の所得区分の上限額が登録されていないので、上限を示せません".takeIf { PatientBurdens.lacksLimit(view.patient, date) },
                    ) + view.problems.filter { it.severity == AccountingProblemReportSeverity.`赤（確定できない）` && it.message != OutpatientAccountings.NO_RECORD }.map { it.message },
            )
        }
    }

    /** 入院した日から [through] まで。退院日までの概算（UC-066 A4）と同じ計算を使う */
    fun preview(stay: Hospitalization, through: LocalDate): CostEstimatePreview = InpatientInvoices.estimate(stay, stay.admittedOn, through) { estimate, calendars ->
        val views = calendars.map(CostCalendarViews::of)
        val orders = OrderTable.list { (OrderTable.hospitalizationId eq stay.id) and (OrderTable.status notInList Orders.CLOSED) }
        // 食事の算定単位は、どのオーダーのものかを持たない
        val meals = orders.filter { it.kind == OrderKind.食事 }.map { it.id }
        val servedMeals = CostInvocationTable.list { (CostInvocationTable.sourceKind eq CostInvocationSourceKind.オーダー) and (CostInvocationTable.sourceId inList meals) }.map { it.sourceId }
        val included = (views.flatMap { view -> view.rows.mapNotNull { it.orderId } } + servedMeals).distinct()
        val waiting = orders.filter { it.id !in included && (it.startDate == null || it.startDate <= through) }
        val names = namesOf(OrderTable.listByIds(included).values + waiting)
        val limits = estimate.months.mapNotNull { month -> month.charges.mapNotNull { it.limitAmount }.maxOrNull()?.let { month.yearMonth to it } }
        previewOf(
            estimate.months.flatMap { month ->
                val date = minOf(YearMonth.parse(month.yearMonth).atEndOfMonth(), through)
                month.charges.map { Part(it.insuranceCombinationId, it.insuranceName, it.points, it.insuranceAmount, date) }
            },
            SelfPayPrices.defaultOf(stay), through, estimate.months.flatMap { it.charges }.fold(BigDecimal.ZERO) { sum, it -> sum + it.mealAmount + it.privateAmount },
            limits.takeIf { it.isNotEmpty() }?.fold(BigDecimal.ZERO) { sum, it -> sum + it.second }, included.flatMap(names::getValue),
            waiting.map { "「${names.getValue(it.id).joinToString("、")}」は、まだ行っていないか、承認を待っているので、含まれていません" } +
                listOfNotNull("自己負担の上限は、月ごとの上限を足した額です（${limits.joinToString("、") { (month, amount) -> "$month は ${yen(amount)} 円" }}）".takeIf { limits.size > 1 }) +
                estimate.months.flatMap { it.problems } + views.flatMap { it.problems }.filter { it.severity == AccountingProblemReportSeverity.`赤（確定できない）` }.map { it.message },
        )
    }

    private fun previewOf(
        parts: List<Part>, default: InsuranceCombination?, date: LocalDate, others: BigDecimal, limit: BigDecimal?, contents: List<String>, problems: List<String>,
    ): CostEstimatePreview {
        val prices = SelfPayPrices.of(parts.map { it.combinationId } + listOfNotNull(default?.id))
        val (selfPay, insured) = parts.partition { prices.isSelfPay(it.combinationId) }
        val hasInsurance = if (parts.isEmpty()) default != null && !prices.isSelfPay(default.id) else insured.isNotEmpty()
        // 単価を決めるまでは、見込みを出せない（BR-479）
        selfPay.forEach { prices.requireOn(it.date) }
        val standard = if (hasInsurance) null else prices.requireOn(date)
        val mixed = selfPay.takeIf { hasInsurance }.orEmpty().map { "保険を使わない ${it.points} 点は、1 点 ${yen(prices.requireOn(it.date).yenPerPoint)} 円で計算しました" }
        val changed = selfPay.map { prices.requireOn(it.date).yenPerPoint }.distinct().takeIf { !hasInsurance && it.size > 1 }?.let { "期間の途中で単価が変わります（${it.joinToString("、") { price -> "${yen(price)} 円" }}）" }
        return CostEstimatePreview(
            hasInsurance, if (hasInsurance) insured.map { it.name }.distinct().joinToString("、").ifEmpty { default!!.name } else NO_INSURANCE, standard?.yenPerPoint ?: BigDecimal.TEN,
            BigDecimal(parts.sumOf { it.points }), parts.fold(others) { sum, it -> sum + prices.amountOf(it.combinationId, it.points, it.counted, it.date) }, limit, contents.distinct(), (problems + mixed + listOfNotNull(changed)).distinct(),
        )
    }

    private fun namesOf(orders: Collection<Order>): Map<Long, List<String>> = OrderViews.of(orders.toList()).associate { it.order.id to OrderDescriptions.namesOf(it.content) }
    private fun yen(value: BigDecimal) = value.stripTrailingZeros().toPlainString()

    // ここから、伝えた見込み（手順 7）

    fun save(input: CostEstimateInput): CostEstimate {
        PatientTable.get(input.patientId)
        val session = input.sessionId?.let(SessionTable::get)
        val stay = input.hospitalizationId?.let(HospitalizationTable::get)
        val contents = input.contents.trim()
        val language = input.language.trim()
        validate {
            check((session == null) != (stay == null)) { "外来の受診か入院の、どちらか一つを選んでください" }
            check((session?.patientId ?: input.patientId) == input.patientId && (stay?.patientId ?: input.patientId) == input.patientId) { "ほかの患者の受診か入院です" }
            check(input.lowAmount <= input.highAmount, "BR-481") { "幅の上の額は、下の額以上にしてください" }
            check(contents.isNotEmpty() && contents.length <= MAX_CONTENTS) { "含まれるものを、$MAX_CONTENTS 文字までで入力してください" }
            check(language.isNotEmpty() && language.length <= MAX_LANGUAGE) { "使った言語を選んでください" }
        }
        listOf(input.calculatedAmount, input.lowAmount, input.highAmount).forEach(Invoices::requireWholeYen)
        val default = if (session != null) SelfPayPrices.defaultOf(session) else SelfPayPrices.defaultOf(stay!!)
        val prices = SelfPayPrices(listOfNotNull(default))
        val standard = if (default == null || prices.isSelfPay(default.id)) prices.requireOn(session?.scheduledAt?.toJstDate() ?: AppClock.today()) else null
        return CostEstimateTable.add(
            CostEstimate(
                0, input.patientId, input.sessionId, input.hospitalizationId, input.calculatedAmount, input.lowAmount, input.highAmount, contents, language, actor().staffId, AppClock.now(), input.answer, standard?.id,
            ),
        )
    }

    /** [estimates] は、一人の患者の分 */
    fun view(estimates: List<CostEstimate>): List<CostEstimateView> {
        val sessions = sessionAmounts(estimates.mapNotNull { it.sessionId }.toSet())
        val stays = stayAmounts(estimates.mapNotNull { it.hospitalizationId }.toSet())
        return estimates.map {
            val current = (if (it.sessionId != null) sessions[it.sessionId] else stays[it.hospitalizationId]) ?: BigDecimal.ZERO
            CostEstimateView(it, current, current * BigDecimal(10) > it.highAmount * BigDecimal(8))
        }
    }

    /** 確定した請求があれば、その額。なければ、いまの会計を、見込みと同じ単価で計算した額 */
    private fun sessionAmounts(ids: Set<Long>): Map<Long, BigDecimal> {
        val accountings = SessionAccountingTable.list { SessionAccountingTable.sessionId inList ids }
        val sessions = SessionTable.listByIds(ids)
        val invoices = InvoiceTable.list { (InvoiceTable.sessionAccountingId inList accountings.map { it.id }) and (InvoiceTable.status eq InvoiceStatus.確定済) }
        val billed = Invoices.view(invoices).associate { it.invoice.sessionAccountingId to it.amount }
        val open = accountings.filter { it.id !in billed }
        val amounts = if (open.isEmpty()) emptyMap() else {
            val units = CalculationUnits.withItems(CalculationUnitTable.list { CalculationUnitTable.sessionAccountingId inList open.map { it.id } })
            OutpatientAmounts.of(PatientTable.get(sessions.values.first().patientId), open.associate { it.id to sessions.getValue(it.sessionId) }, units, ItemMasters.of(units.flatMap { it.items }))
        }
        val prices = SelfPayPrices.of(amounts.values.flatMap { all -> all.charges.map { it.insuranceCombinationId } }.toSet())
        return accountings.associate { accounting ->
            accounting.sessionId to (billed[accounting.id] ?: amounts.getValue(accounting.id).let { all ->
                val date = sessions.getValue(accounting.sessionId).scheduledAt.toJstDate()
                all.charges.fold(all.patientAmount) { sum, it -> sum - it.amount + prices.amountOf(it.insuranceCombinationId, it.points, it.amount, date) }
            })
        }
    }

    /** 月ごとに、請求があればその額。なければ、いまのカレンダーを計算した額 */
    private fun stayAmounts(ids: Set<Long>): Map<Long, BigDecimal> {
        val calendars = CostCalendarTable.list { CostCalendarTable.hospitalizationId inList ids }
        if (calendars.isEmpty()) return emptyMap()
        val stays = HospitalizationTable.listByIds(ids)
        val patient = PatientTable.get(stays.values.first().patientId)
        val invoices = InvoiceTable.list { (InvoiceTable.costCalendarId inList calendars.map { it.id }) and (InvoiceTable.status inList listOf(InvoiceStatus.確定済, InvoiceStatus.`作成済（未確定）`)) }
        val billed = Invoices.view(invoices).associate { it.invoice.costCalendarId to it.amount }
        val open = calendars.filter { it.id !in billed }.associateWith { InpatientBurdens.of(patient, it) }
        val prices = SelfPayPrices.of(open.values.flatMap { burden -> burden.charges.map { it.insuranceCombinationId } }.toSet())
        return calendars.groupBy({ it.hospitalizationId }) { calendar ->
            billed[calendar.id] ?: open.getValue(calendar).let { burden ->
                val date = listOfNotNull(YearMonth.parse(calendar.yearMonth).atEndOfMonth(), stays.getValue(calendar.hospitalizationId).dischargedOn).min()
                burden.charges.fold(burden.total) { sum, it -> sum - it.insuranceAmount + prices.amountOf(it.insuranceCombinationId, it.points, it.insuranceAmount, date) }
            }
        }.mapValues { (_, all) -> all.fold(BigDecimal.ZERO, BigDecimal::add) }
    }
}

class CostEstimateQuery : Query {
    @GraphQLDescription("UC-103：日本の公的な保険がない患者の、1 点の単価。新しい順")
    fun selfPayStandards(): List<SelfPayStandard> = SelfPayStandards.all()

    @GraphQLDescription("UC-103 手順 2、BR-482：会計と同じ計算で試算する。会計には残さない。外来は sessionId、入院は hospitalizationId と through を渡す")
    fun previewCostEstimate(sessionId: Long? = null, hospitalizationId: Long? = null, through: LocalDate? = null): CostEstimatePreview {
        if ((sessionId == null) == (hospitalizationId == null)) reject("外来の受診か入院の、どちらか一つを選んでください")
        if (sessionId != null) return CostEstimates.preview(SessionTable.get(sessionId))
        return CostEstimates.preview(HospitalizationTable.get(hospitalizationId!!), through ?: reject("いつまでの費用を試算するかを選んでください"))
    }

    @GraphQLDescription("UC-103：患者に伝えた見込み。新しい順")
    fun costEstimates(patientId: Long): List<CostEstimateView> {
        PatientTable.get(patientId)
        return CostEstimates.view(CostEstimateTable.list { CostEstimateTable.patientId eq patientId }.sortedWith(compareByDescending<CostEstimate> { it.presentedAt }.thenByDescending { it.id }))
    }
}

class CostEstimateMutation : Mutation {
    @GraphQLDescription("UC-103：1 点の単価を登録する。id を渡すと直す")
    fun saveSelfPayStandard(id: Long? = null, input: SelfPayStandardInput): SelfPayStandard {
        requirePermission(MASTER_EDIT)
        return SelfPayStandards.save(id, input)
    }

    @GraphQLDescription("UC-103：まだ使っていない単価を消す")
    fun deleteSelfPayStandard(id: Long): Boolean {
        requirePermission(MASTER_EDIT)
        SelfPayStandards.remove(id)
        return true
    }

    @GraphQLDescription("UC-103 手順 7：伝えた見込みと、患者の答えを残す")
    fun saveCostEstimate(input: CostEstimateInput): CostEstimateView = CostEstimates.view(listOf(CostEstimates.save(input))).single()
}
