package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMaster
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import com.sunlightjetrans.kurasecon.medi.order.RehabilitationAddition
import com.sunlightjetrans.kurasecon.medi.order.RehabilitationAdditions
import com.sunlightjetrans.kurasecon.medi.order.RehabilitationContent
import com.sunlightjetrans.kurasecon.medi.order.RehabilitationOrderDetailDiseaseCategory
import com.sunlightjetrans.kurasecon.medi.order.RehabilitationOrderDetailStartReason
import java.math.BigDecimal
import java.time.LocalDate
import java.time.chrono.JapaneseDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoField
import java.util.Locale

/**
 * 入院のリハビリに付く、早期、初期、急性期、休日の加算と、選択式コメント（BR-269）。
 * 加算の期限はオーダーの内容から（BR-104、BR-259～262）、行為とコメントは確定した版の ORDER_COST_RULE から決める
 */
class RehabilitationCosts(private val catalog: MasterCatalog, private val date: LocalDate, private val notations: Set<String>) {
    private class Rule(val record: OrderCostRule, val procedure: MedicalProcedureMaster?, val comment: CommentMaster?) {
        val requirement = RuleRequirement.parse(record.requirement)
    }

    private val rules: List<Rule> by lazy {
        val records = catalog.revisionOn(date)?.let { OrderCostRules.of(it.id) }.orEmpty().filter { it.orderKind == OrderCostRuleOrderKind.リハビリ }.sortedBy { it.id }
        val masters = MedicalProcedureMasterTable.listByIds(records.mapNotNull { it.medicalProcedureMasterId })
        val current = catalog.proceduresOn(masters.values.map { it.code }, date)
        val comments = CommentMasterTable.listByIds(records.mapNotNull { it.commentMasterId })
        records.map { record -> Rule(record, record.medicalProcedureMasterId?.let { id -> masters.getValue(id).let { current[it.code] ?: it } }, record.commentMasterId?.let(comments::getValue)) }
    }

    private val foundNotes = mutableListOf<String>()
    private val foundInfos = mutableListOf<String>()
    val notes: List<String> get() = foundNotes
    val infos: List<String> get() = foundInfos

    /** 加算として登録されている行為 */
    val additionIds: Set<Long> get() = rules.mapNotNull { it.procedure?.id }.toSet()

    /** [procedure] を [units] 単位行った日の、加算とコメント */
    fun additionsTo(procedure: MedicalProcedureMaster, units: BigDecimal, content: RehabilitationContent): List<CalculationItem> {
        val periods = RehabilitationAdditions.on(date, content.additionPeriods)
        if (periods.isEmpty()) return emptyList()
        val detail = content.detail
        val startedOn = startOf(content) ?: return emptyList()
        val facts = mapOf(
            OrderCostConditions.DISEASE_CATEGORY to setOf(detail.diseaseCategory.name),
            OrderCostConditions.SECTION to setOfNotNull(procedure.sectionCode),
            OrderCostConditions.START_REASON to setOf(startedOn.first.name),
            OrderCostConditions.ACUTE_STATE to periods.filter { it.addition == RehabilitationAddition.急性期 }.mapNotNull { it.label }.toSet(),
            OrderCostConditions.FACILITY_STANDARD to notations,
        )
        val names = periods.map { nameOf(it.addition, it.label) }.distinct()
        val billed = names.associateWith { name -> additionsFor(name, facts, detail.diseaseCategory) }.filterValues { it.isNotEmpty() }
        val additions = billed.values.flatten().distinctBy { it.procedure!!.id }.map { item(units, procedureId = it.procedure!!.id) }
        // コメントは、算定した加算の分だけを付ける
        val comments = billed.keys.flatMap { name -> matching(facts + (OrderCostConditions.ADDITION to setOf(name))) { it.record.role.isComment } }.distinctBy { it.comment!!.id }.map { rule ->
            val on = if (rule.record.role == OrderCostRuleRole.状態のコメント) date else startedOn.second
            item(BigDecimal.ONE, commentId = rule.comment!!.id, commentValue = if (rule.comment.needsValue) japaneseDate(on) else null)
        }
        if (detail.diseaseCategory == RehabilitationOrderDetailDiseaseCategory.廃用症候群 && billed.keys.any { !it.startsWith(RehabilitationAddition.早期.name) }) {
            foundInfos += "廃用症候群のリハビリの加算には、もとになった急性疾患などの疾患名のコメントが必要です。自動では付けないので、確かめて足してください（オーダー ${detail.orderId}）"
        }
        return additions + comments
    }

    private fun matching(facts: Map<String, Set<String>>, isWanted: (Rule) -> Boolean) = rules.filter { isWanted(it) && it.requirement.unmet(facts).isEmpty() }

    private fun additionsFor(name: String, facts: Map<String, Set<String>>, category: RehabilitationOrderDetailDiseaseCategory): List<Rule> {
        val own = facts + (OrderCostConditions.ADDITION to setOf(name))
        val found = matching(own) { !it.record.role.isComment }
        if (found.isEmpty()) {
            // 届出だけが足りないなら、算定できない加算なので知らせない
            val lacksOnlyStandard = rules.any { rule -> !rule.record.role.isComment && rule.requirement.unmet(own).all { it.name == OrderCostConditions.FACILITY_STANDARD } }
            if (!lacksOnlyStandard) foundNotes += "リハビリの加算「$name」（$category）に当てはまる診療行為がありません。算定する項目を手で追加してください（BR-269）"
        }
        return found
    }

    /** 加算の起算日の種別と、コメントに書く年月日。治療開始日のほうが早ければ、治療開始日とする（BR-259） */
    private fun startOf(content: RehabilitationContent): Pair<RehabilitationOrderDetailStartReason, LocalDate>? {
        val eventOn = content.detail.additionStartDate ?: return null
        val reason = content.detail.additionStartReason ?: return null
        val countedFrom = content.additionCountedFrom ?: return null
        val waited = RehabilitationAdditions.waitedFrom(content.detail.diseaseCategory, eventOn)
        return if (countedFrom < waited) RehabilitationOrderDetailStartReason.治療開始日 to countedFrom else RehabilitationOrderDetailStartReason.valueOf(reason.name) to eventOn
    }

    private fun item(quantity: BigDecimal, procedureId: Long? = null, commentId: Long? = null, commentValue: String? = null) =
        CalculationItem(0, 0, procedureId, commentMasterId = commentId, quantity = quantity, commentValue = commentValue, isBroughtIn = false, origin = CalculationItemOrigin.取り込み)

    companion object {
        private fun nameOf(addition: RehabilitationAddition, label: String?) = if (addition == RehabilitationAddition.早期) "$addition（$label）" else addition.name

        /** 条件「加算」に使える値 */
        val ADDITIONS: List<String> = RehabilitationAdditions.EARLY_LABELS.map { nameOf(RehabilitationAddition.早期, it) } + (RehabilitationAddition.entries - RehabilitationAddition.早期).map { it.name }

        /** 記載要領の別表Ⅰの書き方。「(元号)yy年mm月dd日」 */
        fun japaneseDate(date: LocalDate): String = JapaneseDate.from(date).let {
            "${it.era.getDisplayName(TextStyle.FULL, Locale.JAPANESE)}${"%02d".format(it.get(ChronoField.YEAR_OF_ERA))}年${date.format(MONTH_DAY)}"
        }
        private val MONTH_DAY = DateTimeFormatter.ofPattern("MM月dd日")
    }
}
