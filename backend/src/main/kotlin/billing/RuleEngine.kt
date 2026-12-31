package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMaster
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.or

/** 1 回の会計の中の、診療行為 1 種類 */
data class CountedProcedure(val code: String, val name: String, val categoryCode: String, val count: Int)

/** ルールで調べた結果。[problems] は条件を満たさないこと、[notes] は職員が確かめること */
data class RuleJudgement(val problems: List<String>, val notes: List<String>)

/** 一つのルールを、自動の算定と警告の両方に使う（BR-152） */
class RuleEngine(
    private val catalog: MasterCatalog, private val date: LocalDate, private val patientId: Long, private val accountingId: Long, private val age: Int?,
    /** 診療の記録から求めた事実。「実施」と「当月の回数」は、ここで足す */
    private val facts: Map<String, Set<String>>,
) {
    private val revision = catalog.revisionOn(date)
    private val codes = mutableMapOf<Long, String>()
    private val names = mutableMapOf<String, String>()

    /** 行為のコードで書き直したルール */
    class Rule(val record: CalculationRule, val code: String, val related: String?) {
        val requirement = RuleRequirement.parse(record.requirement)
    }

    /** 今ある行為のルールと、自動で算定できるかもしれない加算のルール */
    private fun rulesFor(present: Set<String>): List<Rule> {
        if (revision == null) return emptyList()
        val ids = MedicalProcedureMasterTable.list { MedicalProcedureMasterTable.code inList present }.map { it.id }
        val records = CalculationRuleTable.list {
            (CalculationRuleTable.scoreTableRevisionId eq revision.id) and (
                (CalculationRuleTable.medicalProcedureMasterId inList ids) or (CalculationRuleTable.relatedProcedureId inList ids) or
                    ((CalculationRuleTable.ruleType eq CalculationRuleRuleType.加算) and CalculationRuleTable.relatedProcedureId.isNull())
                )
        }
        MedicalProcedureMasterTable.listByIds(records.flatMap { listOfNotNull(it.medicalProcedureMasterId, it.relatedProcedureId) } - codes.keys).values.forEach {
            codes[it.id] = it.code
            names[it.code] = it.name
        }
        return records.map { Rule(it, codes.getValue(it.medicalProcedureMasterId), it.relatedProcedureId?.let(codes::getValue)) }
    }

    private fun factsOf(code: String, present: Collection<CountedProcedure>, past: PastCalculations): Map<String, Set<String>> {
        val performed = facts["実施"].orEmpty() + present.map { it.code }
        val count = past.count(code, date.withDayOfMonth(1), date, null) + (present.firstOrNull { it.code == code }?.count ?: 0)
        return facts + mapOf("実施" to performed, "当月の回数" to setOf(count.toString()))
    }

    private fun describe(terms: List<RuleRequirement.Term>) = terms.joinToString("、") { "${it.name}${it.operator}${it.value}" }

    private fun nameOf(code: String) = names[code] ?: code

    private fun isInAge(rule: CalculationRule) =
        (rule.ageFrom == null && rule.ageTo == null) || (age != null && (rule.ageFrom == null || age >= rule.ageFrom) && (rule.ageTo == null || age <= rule.ageTo))

    /** 加算のルールの、足りない条件。満たせば空 */
    private fun missing(rule: Rule, present: Collection<CountedProcedure>, past: PastCalculations): List<String> = buildList {
        val unmet = rule.requirement.unmet(factsOf(rule.code, present, past))
        if (unmet.isNotEmpty()) add(describe(unmet))
        if (rule.related != null && present.none { it.code == rule.related }) add("前提となる「${nameOf(rule.related)}」がありません")
        if (!isInAge(rule.record)) add("年齢の条件に合いません")
    }

    /** [target] を [present] と一緒に算定できるか。[present] は [target] を含んでもよい */
    private fun judge(target: CountedProcedure, present: Collection<CountedProcedure>, rules: List<Rule>, past: PastCalculations): RuleJudgement {
        val problems = mutableListOf<String>()
        val notes = mutableListOf<String>()
        val own = rules.filter { it.code == target.code }
        val others = present.filter { it.code != target.code }
        val withTarget = others + target
        val known = factsOf(target.code, withTarget, past)
        val additions = own.filter { it.record.ruleType == CalculationRuleRuleType.加算 }.map { missing(it, withTarget, past) }
        if (additions.isNotEmpty() && additions.none { it.isEmpty() }) problems += "条件を満たしていません（${additions.first().joinToString("、")}）"
        for (rule in own) when (rule.record.ruleType) {
            CalculationRuleRuleType.施設基準, CalculationRuleRuleType.病名, CalculationRuleRuleType.建物の人数 -> {
                val unmet = rule.requirement.unmet(known)
                if (unmet.isNotEmpty()) problems += "${rule.record.ruleType}の条件を満たしていません（${describe(unmet)}）"
            }
            CalculationRuleRuleType.年齢 -> if (!isInAge(rule.record)) problems += "年齢の条件に合いません"
            CalculationRuleRuleType.算定回数 -> checkCount(rule, target, past, problems, notes)
            CalculationRuleRuleType.時間帯 -> notes += "時間帯（${rule.record.timeCondition}）の条件を確かめてください"
            CalculationRuleRuleType.主たるもの -> {
                val group = rule.requirement.valueOf("グループ")
                val same = rules.filter { it.record.ruleType == CalculationRuleRuleType.主たるもの && it.requirement.valueOf("グループ") == group }.map { it.code }.toSet()
                val others = others.filter { it.code in same }
                if (others.isNotEmpty()) problems += "「$group」の中で算定できるのは一つだけです（${others.joinToString("、") { it.name }}）"
            }
            else -> {}
        }
        for (rule in rules.filter { it.record.ruleType == CalculationRuleRuleType.背反 && it.related != null }) {
            val other = if (rule.code == target.code) rule.related!! else if (rule.related == target.code) rule.code else continue
            val isTogether = others.any { it.code == other } || windowOf(rule.record.unit)?.let { past.count(other, it, date, null) > 0 } == true
            if (isTogether) problems += "「${nameOf(other)}」と同時に算定できません"
        }
        if (own.any { it.record.needsRecord }) notes += "診療録への記載を確かめてください"
        if (own.any { it.record.needsDocument }) notes += "計画書、説明書、または同意書を確かめてください"
        return RuleJudgement(problems.distinct(), notes.distinct())
    }

    /** 週は日曜日から、月は 1 日から */
    private fun windowOf(unit: CalculationRuleUnit?): LocalDate? = when (unit) {
        null, CalculationRuleUnit.日 -> date
        CalculationRuleUnit.週 -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
        CalculationRuleUnit.月 -> date.withDayOfMonth(1)
        CalculationRuleUnit.入院中, CalculationRuleUnit.一連 -> null
    }

    private fun checkCount(rule: Rule, target: CountedProcedure, past: PastCalculations, problems: MutableList<String>, notes: MutableList<String>) {
        val record = rule.record
        val from = windowOf(record.unit)
        if (from == null) notes += "${record.unit}に ${record.maxCount} 回までです。回数を確かめてください"
        else if (past.count(target.code, from, date, record.countScope) + target.count > record.maxCount!!) problems += "${record.unit} ${record.maxCount} 回までの上限を超えています"
        if (record.maxDays == null) return
        if (record.startPoint == CalculationRuleStartPoint.初回算定日) {
            val first = past.datesOf(target.code).firstOrNull()
            if (first != null && date >= first.plusDays(record.maxDays.toLong())) problems += "初めて算定した日（$first）から ${record.maxDays} 日までの期間を過ぎています"
        } else {
            notes += "${record.startPoint ?: "起算日"}から ${record.maxDays} 日までです。期間を確かめてください"
        }
    }

    private fun pastOf(present: Collection<CountedProcedure>, rules: List<Rule>) =
        PastCalculations.of(patientId, present.map { it.code }.toSet() + rules.flatMap { listOfNotNull(it.code, it.related) }, date, accountingId)

    /** 条件を満たすのに、まだない行為。[Suggestion.related] は、前提となる行為のコード */
    data class Suggestion(val code: String, val related: String?)

    fun suggestions(present: Collection<CountedProcedure>): List<Suggestion> {
        val first = rulesFor(present.map { it.code }.toSet())
        val candidates = first.filter { it.record.ruleType == CalculationRuleRuleType.加算 && present.none { p -> p.code == it.code } }
        if (candidates.isEmpty()) return emptyList()
        // 候補の行為そのものにも、回数や病名のルールがある
        val rules = rulesFor(present.map { it.code }.toSet() + candidates.map { it.code })
        val past = pastOf(present, rules)
        val masters = catalog.proceduresOn(candidates.map { it.code }, date)
        val groups = mutableSetOf<String>()
        return candidates.sortedWith(compareByDescending<Rule> { masters[it.code]?.points }.thenBy { it.code }).filter { rule ->
            val master = masters[rule.code] ?: return@filter false
            val target = CountedProcedure(master.code, master.name, master.categoryCode, 1)
            val hasUnknown = rules.any { it.code == rule.code && it.record.ruleType == CalculationRuleRuleType.時間帯 }
            val group = rules.firstOrNull { it.code == rule.code && it.record.ruleType == CalculationRuleRuleType.主たるもの }?.requirement?.valueOf("グループ")
            !hasUnknown && missing(rule, present + target, past).isEmpty() && judge(target, present, rules, past).problems.isEmpty() && (group == null || groups.add(group))
        }.distinctBy { it.code }.sortedBy { it.record.id }.map { Suggestion(it.code, it.related) }
    }

    fun judgeAll(present: Collection<CountedProcedure>): Map<String, RuleJudgement> {
        val rules = rulesFor(present.map { it.code }.toSet())
        val past = pastOf(present, rules)
        return present.associate { it.code to judge(it, present, rules, past) }
    }

    /** 読み替えた後の行為のコード */
    fun replacements(present: Collection<CountedProcedure>): Map<String, String> {
        val rules = rulesFor(present.map { it.code }.toSet()).filter { it.record.ruleType == CalculationRuleRuleType.読み替え && present.any { p -> p.code == it.code } }
        if (rules.isEmpty()) return emptyMap()
        val past = pastOf(present, rules)
        return rules.filter { it.requirement.unmet(factsOf(it.code, present, past)).isEmpty() }.associate { it.code to it.related!! }
    }

    /** 包括される行為と、それを含む行為の種類 */
    fun bundles(present: Collection<CountedProcedure>): Map<String, CalculationItemBundledBy> = containers(present).mapValues { (_, all) -> bundledBy(all.last().categoryCode) }

    /** 包括される行為と、それを含む行為 */
    fun containers(present: Collection<CountedProcedure>): Map<String, List<MedicalProcedureMaster>> {
        val rules = rulesFor(present.map { it.code }.toSet()).filter { it.record.ruleType == CalculationRuleRuleType.包括 && present.any { p -> p.code == it.code } }
        if (rules.isEmpty()) return emptyMap()
        val past = pastOf(present, rules)
        val related = catalog.proceduresOn(rules.mapNotNull { it.related }, date)
        return rules.filter { rule ->
            val code = rule.related!!
            present.any { it.code == code } || when (rule.record.unit) {
                CalculationRuleUnit.月 -> past.datesOf(code).any { date < it.plusMonths(1) }
                CalculationRuleUnit.週 -> past.datesOf(code).any { date < it.plusWeeks(1) }
                else -> past.count(code, date, date, null) > 0
            }
        }.mapNotNull { rule -> related[rule.related]?.let { rule.code to it } }.groupBy({ it.first }, { it.second })
    }

    private fun bundledBy(category: String) = when {
        category.startsWith("9") -> CalculationItemBundledBy.入院料
        category.startsWith("5") -> CalculationItemBundledBy.手術
        else -> CalculationItemBundledBy.管理料
    }

    /** 準用と割合 */
    fun adjustments(present: Collection<CountedProcedure>): Map<String, PointAdjustment> {
        val rules = rulesFor(present.map { it.code }.toSet()).filter { rule -> present.any { it.code == rule.code } && rule.record.ruleType in setOf(CalculationRuleRuleType.準用, CalculationRuleRuleType.割合) }
        if (rules.isEmpty()) return emptyMap()
        val past = pastOf(present, rules)
        val borrowed = catalog.proceduresOn(rules.filter { it.record.ruleType == CalculationRuleRuleType.準用 }.mapNotNull { it.related }, date)
        return rules.groupBy { it.code }.mapValues { (_, own) ->
            PointAdjustment(
                own.firstOrNull { it.record.ruleType == CalculationRuleRuleType.準用 }?.let { borrowed[it.related]?.points },
                own.filter { it.record.ruleType == CalculationRuleRuleType.割合 && missing(it, present, past).isEmpty() }.map { it.record.ratePercent!! },
            )
        }
    }
}
