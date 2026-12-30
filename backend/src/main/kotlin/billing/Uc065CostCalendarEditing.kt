package com.sunlightjetrans.henrypoc.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.henrypoc.common.reject
import com.sunlightjetrans.henrypoc.common.serialize
import com.sunlightjetrans.henrypoc.karte.InsuranceCombinationTable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq

data class DailyCountInput(val date: LocalDate, val count: Int)

data class CalendarItemChange(
    val calculationItemId: Long, val quantity: BigDecimal? = null,
    @GraphQLDescription("コメントに記入した値") val commentValue: String? = null, val isRemoved: Boolean = false,
    @GraphQLDescription("点数に掛ける割合を外すか（BR-266、BR-267）") val removesRate: Boolean = false,
)

@GraphQLDescription("算定単位の変更。省いたものは変えない")
data class CalendarUnitChange(
    val calculationUnitId: Long,
    @GraphQLDescription("1 日の回数。0 にすると、その日の分が消える") val count: Int? = null,
    val insuranceCombinationId: Long? = null,
    val departmentId: Long? = null,
    @GraphQLDescription("診療識別（2 桁）") val categoryCode: String? = null,
    @GraphQLDescription("包括の有無（BR-184）") val claimType: CalculationUnitClaimType? = null,
    val items: List<CalendarItemChange> = emptyList(),
    val addedItems: List<CalculationItemInput> = emptyList(),
    @GraphQLDescription("UC-072 BR-214：労災の倍率を掛ける部位。処置、手術、リハビリだけ（「手」はリハビリを除く）") val accidentSite: CalculationUnitAccidentSite? = null,
    @GraphQLDescription("労災の倍率を掛けないようにする") val clearsAccidentSite: Boolean = false,
)

@GraphQLDescription("点数に入れない項目と、それを包括しているもの（FR-111）")
data class BundledItem(val calculationUnitId: Long, val calculationItemId: Long, val name: String, val bundledBy: CalculationItemBundledBy?, val containers: List<String>)

@GraphQLDescription("日別会計（A2）")
data class CostCalendarDay(
    val date: LocalDate,
    val units: List<CalculationUnitView>,
    @GraphQLDescription("その日の点数。DPC の包括の点数は含まない") val totalPoints: Int,
    val bundledItems: List<BundledItem>,
    val problems: List<AccountingProblemReport>,
)

object CostCalendarEditing {
    fun dayOf(calendar: CostCalendar, date: LocalDate): CostCalendarDay {
        val day = InpatientAccountings.Work(calendar).dayFor(date)
        val units = day.units()
        val masters = ItemMasters.of(units.flatMap { it.items })
        val calculator = PointCalculator(masters, emptyMap())
        val insurances = InsuranceCombinationTable.listByIds(units.map { it.unit.insuranceCombinationId })
        val orders = InpatientCostConflicts.orderIdsOf(CostInvocationTable.listByIds(units.mapNotNull { it.unit.costInvocationId }).values.toList())
        val views = units.map { target ->
            CalculationUnitView(
                target.unit, insurances.getValue(target.unit.insuranceCombinationId).name,
                target.items.map { CalculationItemView(it, masters.nameOf(it), masters.codeOf(it), !calculator.isCounted(target.unit, it)) },
                target.unit.points * target.unit.times, target.unit.costInvocationId?.let(orders::get), target.isCommentOnly,
            )
        }
        val problems = AccountingProblemReportTable.list { (AccountingProblemReportTable.costCalendarId eq calendar.id) and (AccountingProblemReportTable.serviceDate eq date) }
        return CostCalendarDay(date, views, views.sumOf { it.totalPoints }, day.bundledItems(), problems.sortedWith(compareBy({ it.isDismissed }, { it.severity }, { it.id })))
    }

    private fun calendarIdOf(unitId: Long): Long = CalculationUnitTable.get(unitId).costCalendarId ?: reject("入院の算定単位ではありません")

    private fun InpatientAccountings.Work.sourceOf(unitId: Long): Pair<UnitWithItems, Map<LocalDate, Int>> {
        val unit = CalculationUnitTable.get(unitId)
        return CalculationUnits.withItems(listOf(unit)).single() to InpatientAccountings.countsOf(listOf(unitId))[unitId].orEmpty().associate { it.serviceDate to it.count }
    }

    /** 1 行の、すべての日を同じように変える */
    fun changeRow(change: CalendarUnitChange): Long {
        if (change.count != null) reject("回数は、日を選んで変えてください")
        val calendarId = calendarIdOf(change.calculationUnitId)
        InpatientAccountings.edit(calendarId, AccountingRevisionTrigger.編集) { sourceOf(change.calculationUnitId).second.keys.forEach { date -> day(date) { change(change) } } }
        return calendarId
    }

    /** 日ごとの回数を変える。まだ算定していない日にも足せる */
    fun changeCounts(unitId: Long, counts: List<DailyCountInput>): Long {
        if (counts.isEmpty() || counts.distinctBy { it.date }.size != counts.size) reject("日を、重ならないように一つ以上選んでください")
        val calendarId = calendarIdOf(unitId)
        InpatientAccountings.edit(calendarId, AccountingRevisionTrigger.編集) {
            val (source, existing) = sourceOf(unitId)
            for ((date, count) in counts) day(date) { if (date in existing) change(CalendarUnitChange(unitId, count)) else repeat(source, count) }
        }
        return calendarId
    }

    fun removeItems(itemIds: List<Long>): Long {
        if (itemIds.isEmpty()) reject("項目を選んでください")
        val items = CalculationItemTable.getAll(itemIds.distinct())
        val calendarId = CalculationUnitTable.getAll(items.map { it.calculationUnitId }.distinct()).map { it.costCalendarId }.distinct().singleOrNull() ?: reject("一つのカレンダーの項目だけを選んでください")
        InpatientAccountings.edit(calendarId, AccountingRevisionTrigger.編集) {
            for ((unitId, all) in items.groupBy { it.calculationUnitId }) {
                val change = CalendarUnitChange(unitId, items = all.map { CalendarItemChange(it.id, isRemoved = true) })
                sourceOf(unitId).second.keys.forEach { date -> day(date) { change(change) } }
            }
        }
        return calendarId
    }

    /** A3：前の月と同じ日に、同じ項目を付ける。入院していない日と、すでに同じ項目がある日は飛ばす */
    fun copyPrevious(calendarId: Long, unitIds: List<Long>) {
        val calendar = CostCalendarTable.get(calendarId)
        val month = YearMonth.parse(calendar.yearMonth)
        val previous = CostCalendarTable.list { (CostCalendarTable.hospitalizationId eq calendar.hospitalizationId) and (CostCalendarTable.yearMonth eq month.minusMonths(1).toString()) }.singleOrNull()
            ?: reject("この入院には、前月のカレンダーがありません")
        if (unitIds.isEmpty()) reject("複製する算定単位を選んでください")
        val sources = CalculationUnits.withItems(CalculationUnitTable.getAll(unitIds.distinct()))
        if (sources.any { it.unit.costCalendarId != previous.id }) reject("前月のカレンダーの算定単位だけを選んでください")
        if (sources.any { source -> source.items.any { it.origin == CalculationItemOrigin.自動 || it.mealFeeId != null } }) reject("自動で算定する項目と食事は、取り込みで計上されるので、複製できません")
        val counts = InpatientAccountings.countsOf(sources.map { it.unit.id })
        InpatientAccountings.edit(calendarId, AccountingRevisionTrigger.編集) {
            val dates = InpatientAccountings.stayingDates(stay, month.atDay(1), month.atEndOfMonth()).associateBy { it.dayOfMonth }
            val planned = sources.flatMap { source -> counts[source.unit.id].orEmpty().mapNotNull { daily -> dates[daily.serviceDate.dayOfMonth]?.let { Triple(it, source, daily.count) } } }
            for ((date, all) in planned.groupBy { it.first }.toSortedMap()) day(date) { all.forEach { (_, source, count) -> if (!hasSame(source)) repeat(source, count) } }
        }
    }
}

class CostCalendarEditingQuery : Query {
    @GraphQLDescription("UC-065 A2：日別会計。その日の算定単位、包括の理由（A4）、問題")
    fun costCalendarDay(calendarId: Long, date: LocalDate): CostCalendarDay = CostCalendarEditing.dayOf(CostCalendarTable.get(calendarId), date)

    @GraphQLDescription("UC-065 BR-188：カレンダーの変更履歴。新しい順")
    fun costCalendarRevisions(calendarId: Long): List<AccountingRevisionView> {
        CostCalendarTable.get(calendarId)
        return AccountingRevisions.view(AccountingRevisionTable.list { AccountingRevisionTable.costCalendarId eq calendarId })
    }
}

class CostCalendarEditingMutation : Mutation {
    private fun view(id: Long) = CostCalendarViews.of(CostCalendarTable.get(id))

    @GraphQLDescription("UC-065 手順 5：1 行の保険、診療科、診療識別、包括の有無、項目を、1 か月の全部の日について変える")
    fun changeCalendarRow(change: CalendarUnitChange): CostCalendarView = view(CostCalendarEditing.changeRow(change))

    @GraphQLDescription("UC-065 手順 5：日ごとの回数を変える。まだ算定していない日にも足せる")
    fun changeCalendarCounts(calculationUnitId: Long, counts: List<DailyCountInput>): CostCalendarView = view(CostCalendarEditing.changeCounts(calculationUnitId, counts))

    @GraphQLDescription("UC-065 手順 5：算定単位を足す。選んだ日のすべてに、同じ内容で付ける")
    fun addCalendarUnit(calendarId: Long, dates: List<LocalDate>, input: CalculationUnitInput): CostCalendarView {
        if (dates.isEmpty()) reject("日を一つ以上選んでください")
        InpatientAccountings.edit(calendarId, AccountingRevisionTrigger.編集) { dates.distinct().sorted().forEach { date -> day(date) { add(input) } } }
        return view(calendarId)
    }

    @GraphQLDescription("UC-065 手順 5：項目を、1 か月の全部の日から削除する")
    fun removeCalendarItems(calculationItemIds: List<Long>): CostCalendarView = view(CostCalendarEditing.removeItems(calculationItemIds))

    @GraphQLDescription("UC-065 A2：1 日の項目を、まとめて変える。ほかの日は変わらない")
    fun editCalendarDay(calendarId: Long, date: LocalDate, changes: List<CalendarUnitChange> = emptyList(), additions: List<CalculationUnitInput> = emptyList()): CostCalendarDay {
        InpatientAccountings.edit(calendarId, AccountingRevisionTrigger.編集) {
            day(date) {
                changes.forEach(::change)
                additions.forEach(::add)
            }
        }
        return CostCalendarEditing.dayOf(CostCalendarTable.get(calendarId), date)
    }

    @GraphQLDescription("UC-065 A3：前月の算定単位を選んで、同じ日に複製する")
    fun copyFromPreviousMonth(calendarId: Long, calculationUnitIds: List<Long>): CostCalendarView {
        CostCalendarEditing.copyPrevious(calendarId, calculationUnitIds)
        return view(calendarId)
    }

    @GraphQLDescription("UC-065 手順 7・8：点検が終わったカレンダーをロックする。ロックしている間は、取り込みも編集もできない（FR-113）")
    fun lockCostCalendar(id: Long): CostCalendar = setLock(id, true)

    @GraphQLDescription("UC-065：カレンダーのロックを外す")
    fun unlockCostCalendar(id: Long): CostCalendar = setLock(id, false)

    private fun setLock(id: Long, isLocked: Boolean): CostCalendar {
        serialize("calendar:$id")
        return CostCalendarTable.save(CostCalendarTable.lock(id).copy(isLocked = isLocked))
    }
}
