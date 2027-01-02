package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.billing.CalculationRuleRuleType.*
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.MASTER_EDIT
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMaster
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import com.sunlightjetrans.kurasecon.medi.order.MedicineMasterTable
import com.sunlightjetrans.kurasecon.medi.order.NationalMasterLookup
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Optional
import java.util.concurrent.ConcurrentHashMap
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greater
import org.jetbrains.exposed.v1.core.inList

data class CalculationRuleInput(
    val scoreTableRevisionId: Long,
    @GraphQLDescription("対象の行為のコード") val procedureCode: String,
    val ruleType: CalculationRuleRuleType,
    @GraphQLDescription("前提となる行為、または相手側の行為のコード") val relatedProcedureCode: String? = null,
    @GraphQLDescription("条件。「名前=値」を改行で並べると、すべてを満たすときという意味になる（例：「診察=初診」「内服薬の種類数>=7」）")
    val requirement: String? = null,
    val unit: CalculationRuleUnit? = null,
    val maxCount: Int? = null,
    val countScope: CalculationRuleCountScope? = null,
    val startPoint: CalculationRuleStartPoint? = null,
    val maxDays: Int? = null,
    @GraphQLDescription("BR-010：明記がなければ診療日とする")
    val referenceDate: CalculationRuleReferenceDate = CalculationRuleReferenceDate.診療日,
    val ratePercent: Int? = null,
    val ageFrom: Int? = null,
    val ageTo: Int? = null,
    val timeCondition: CalculationRuleTimeCondition? = null,
    val needsRecord: Boolean = false,
    val needsDocument: Boolean = false,
    val note: String? = null,
    @GraphQLDescription("根拠（区分番号、通知の項目、疑義解釈の問番号）") val source: String? = null,
)

data class RuleField(val name: String, val isRequired: Boolean, val meaning: String)
data class RuleCopyResult(
    val copied: Int,
    @GraphQLDescription("廃止されたコードを使うので、複製しなかったルール") val abolished: List<CalculationRule>,
    @GraphQLDescription("複製した、オーダーと診療行為の対応の件数") val copiedOrderCosts: Int,
    @GraphQLDescription("廃止されたコードを使うので、複製しなかった対応") val abolishedOrderCosts: List<OrderCostRule>,
)

data class FacilityCriterionInput(
    val notation: String,
    val name: String,
    val formula: String,
    val exclusion: String? = null,
    val periodType: FacilityCriterionPeriodType,
    val threshold: BigDecimal,
    val comparison: FacilityCriterionComparison,
    val toleranceMonths: Int? = null,
    @GraphQLDescription("届け出るときに使う様式") val formNumber: String? = null,
    val rounding: FacilityCriterionRounding,
    val effectiveFrom: LocalDate,
    val effectiveTo: LocalDate? = null,
)

data class NursingNeedItemInput(
    val itemCode: String,
    val procedureCode: String? = null,
    val medicineCode: String? = null,
    val points: Int,
    val maxDays: Int? = null,
    val effectiveFrom: LocalDate,
)

/** ルールの種類ごとに、入力する欄と、その意味（BR-011） */
object RuleForms {
    private fun required(name: String, meaning: String) = RuleField(name, true, meaning)
    private fun optional(name: String, meaning: String) = RuleField(name, false, meaning)

    fun fieldsOf(type: CalculationRuleRuleType): List<RuleField> = when (type) {
        加算 -> listOf(
            optional("requirement", "自動で算定する条件。前提となる行為を決めないときは必要"),
            optional("relatedProcedureCode", "同じ日に必要な、前提となる行為"),
            optional("ageFrom", "年齢の下限"), optional("ageTo", "年齢の上限"),
        )
        包括 -> listOf(
            required("relatedProcedureCode", "対象の行為を含んでいる、相手側の行為"),
            optional("unit", "相手側を算定してから、いつまで含まれるか。空なら同じ日。「月」なら 1 か月以内"),
        )
        背反 -> listOf(required("relatedProcedureCode", "同時に算定できない行為"), optional("unit", "どの範囲で同時に算定できないか。空なら同じ日"))
        算定回数 -> listOf(
            required("unit", "回数の単位"), required("maxCount", "回数の上限"), optional("countScope", "回数を合計する範囲"),
            optional("requirement", "「上限を超えた分=算定しない」と書くと、前に上限まで算定していれば、点数に入れない。「数える期間=7日」「数える期間=3月」と書くと、単位の代わりに、その期間で数える"),
            optional("startPoint", "どの日から数えるか"), optional("maxDays", "起算日からの最大日数"),
        )
        施設基準 -> listOf(required("requirement", "必要な届出。「施設基準=略称」"))
        病名 -> listOf(required("requirement", "必要な病名。「病名=特定疾患」または「病名コード=…」"))
        年齢 -> listOf(optional("ageFrom", "年齢の下限"), optional("ageTo", "年齢の上限。下限と上限のどちらかは必要"))
        読み替え -> listOf(required("relatedProcedureCode", "読み替えた後の行為"), required("requirement", "読み替える条件"))
        準用 -> listOf(required("relatedProcedureCode", "点数を準用する行為"))
        割合 -> listOf(
            required("ratePercent", "割合。95 は 100 分の 95"), optional("requirement", "割合を掛ける条件"),
            optional("relatedProcedureCode", "相手側の行為"),
        )
        時間帯 -> listOf(required("timeCondition", "算定できる時間帯"))
        主たるもの -> listOf(required("requirement", "一つだけ算定するグループの名前。「グループ=…」"), optional("maxCount", "一つではなく、いくつまで算定できるか"))
        建物の人数 -> listOf(required("requirement", "同じ建物の人数の条件。「建物の人数>=2」など"))
        条件 -> listOf(required("requirement", "算定するときに満たしていること。自動で算定する条件は「加算」に書く。記録から判断できないことは「確認=…」と書く"))
        時間の加算 -> listOf(
            required("relatedProcedureCode", "実施した時間を数える、元になる行為"),
            required("requirement", "「基本の時間=120」（分。これを超えると付く）と「きざみの時間=30」（分。この時間かその端数ごとに 1 回）。時間を合わせて数える行為が複数あれば「グループ=…」"),
        )
        範囲の包括 -> listOf(required("requirement", "対象の行為に含まれる範囲。「含む区分=D|G|B000」と「含む項目=…」（コード）、除くものの「除く区分=…」「除く項目=…」（コード）"))
    }

    fun check(input: CalculationRuleInput, problems: Problems) {
        val values = mapOf(
            "requirement" to input.requirement?.takeIf { it.isNotBlank() }, "relatedProcedureCode" to input.relatedProcedureCode,
            "unit" to input.unit, "maxCount" to input.maxCount, "ratePercent" to input.ratePercent, "timeCondition" to input.timeCondition,
        )
        fieldsOf(input.ruleType).filter { it.isRequired && values[it.name] == null }
            .forEach { problems.add("「${input.ruleType}」のルールには ${it.name}（${it.meaning}）が必要です", "BR-011") }
        if (input.ruleType == 加算 && values["requirement"] == null && input.relatedProcedureCode == null) problems.add("「加算」のルールには requirement（自動で算定する条件）か relatedProcedureCode（前提となる行為）が必要です", "BR-011")
        if (input.ruleType == 年齢 && input.ageFrom == null && input.ageTo == null) problems.add("年齢の下限か上限が必要です", "BR-011")
        problems.check(input.ageFrom == null || input.ageTo == null || input.ageFrom <= input.ageTo) { "年齢の上限が下限より小さいです" }
        problems.check(!input.source.isNullOrBlank()) { "根拠を入力してください" }
        problems.check(input.relatedProcedureCode != input.procedureCode) { "対象の行為と相手側の行為が同じです" }
        val names = when (input.ruleType) {
            範囲の包括 -> RuleRequirement.RANGE
            算定回数 -> RuleRequirement.FACTS + RuleRequirement.EXCESS + RuleRequirement.PERIOD
            時間の加算 -> RuleRequirement.TIMED
            else -> RuleRequirement.FACTS
        }
        input.requirement?.let { text -> RuleRequirement.problemsIn(text, names).forEach { problems.add(it, "BR-011") } }
        if (input.ruleType == 時間の加算) problems.check(RuleRequirement.isTimed(input.requirement), "BR-528") { "「基本の時間」と「きざみの時間」に、1 以上の分の数を入れてください" }
    }
}

/**
 * ルールの条件。「名前=値」「名前>=数」「名前<=数」を 1 行に一つ書き、すべてを満たすときに成り立つ。
 * 値を「|」で区切ると、どれか一つに当てはまればよい。
 */
class RuleRequirement private constructor(val terms: List<Term>) {
    data class Term(val name: String, val operator: String, val value: String) {
        val ranges by lazy { SectionRanges(value) }

        /** 「|」で並べた値。一つのルールを何日分も調べるので、一度だけ分ける */
        private val values by lazy { value.split("|").map { it.trim() } }
        private val number by lazy { value.toBigDecimal() }

        fun isMet(actual: Set<String>): Boolean = when {
            name == CONFIRMATION -> true
            name == SECTION -> if (operator == "!=") actual.none { it in ranges } else actual.any { it in ranges }
            operator == "=" -> values.any { it in actual }
            operator == "!=" -> values.none { it in actual }
            else -> actual.mapNotNull { it.toBigDecimalOrNull() }.any { if (operator == ">=") it >= number else it <= number }
        }
    }

    /** 足りない条件を返す。すべて満たせば空 */
    fun unmet(facts: Map<String, Set<String>>): List<Term> = terms.filterNot { it.isMet(facts[it.name].orEmpty()) }

    /** 一緒に行う行為で変わらない条件を、すべて満たすか */
    fun isPossible(facts: Map<String, Set<String>>): Boolean = terms.all { it.name in VARIABLE || it.isMet(facts[it.name].orEmpty()) }

    /** [sections] の行為と一緒にまだない行為を足すとき、条件を満たすかもしれないか。ほかの条件を調べる前に、対象を減らす */
    fun isPossible(facts: Map<String, Set<String>>, sections: Set<String>): Boolean =
        terms.all { if (it.name == SECTION) it.isMet(sections) else it.name in VARIABLE || it.isMet(facts[it.name].orEmpty()) }

    fun valueOf(name: String): String? = terms.firstOrNull { it.name == name }?.value

    /** 「|」で並べたコード */
    fun codesOf(name: String): Set<String> = valueOf(name).orEmpty().split("|").map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    /** 記録から判断できないので、職員が確かめること（BR-496）。なければ null */
    val confirmation: String? get() = valueOf(CONFIRMATION)

    /** 上限を超えた分を、点数に入れないか（BR-498） */
    val excludesExcess: Boolean get() = valueOf(EXCESS) == "算定しない"

    /**
     * 回数を数え始める日（BR-530）。日数は、今日を入れて数える。月数は、今月を入れた暦の月で数える。
     * 決めていなければ null で、ルールの単位で数える
     */
    fun periodStart(date: LocalDate): LocalDate? = valueOf(PERIOD)?.let { PERIOD_FORMAT.find(it) }?.destructured?.let { (count, unit) ->
        if (unit == "日") date.minusDays(count.toLong() - 1) else date.withDayOfMonth(1).minusMonths(count.toLong() - 1)
    }

    companion object {
        /** 会計が、診療の記録から求められる事実の名前 */
        val FACTS = setOf(
            "診察", "入外", "病名", "病名コード", "施設基準", "実施", "記録", "内服薬の種類数", "グループ", "建物の人数",
            "病棟の種別", "入院日数", "診療科", "医療区分", "ADL 区分", "90 日ルール", "診療の方法", "初診からの日数", "当月の回数", "許可病床数",
            "主病", "医療機関の種別", "一般病床数", "実施区分", "含む項目の種類数", "処方日数", "退院からの月数", "確認",
            "届出の区分", "病棟での日数", "生活療養", "医療区分（疾患・状態）", "医療区分（処置等）", "退院の日", "室料差額の病室",
            "時間帯", "院内処方の剤形", "注射の方法", "点滴の量", "皮内・皮下・筋肉内注射の回数", "静脈内注射の回数", "疾患別リハビリの単位数", "外来管理加算", "判断料", "診療年月",
            "院内処方の薬", "投薬の日", "投薬の日の薬", "同じ日の別の診療科の受診", "病名の分類", HOME_VISITS,
            AdmissionEvidence.ROUTE, AdmissionEvidence.HOME, AdmissionEvidence.INTENSIVE,
        )
        const val CONFIRMATION = "確認"
        const val HOME_VISITS = "今月の訪問診療の回数"

        /** 一緒に行った行為の、区分番号 */
        const val SECTION = "実施区分"
        const val EXCESS = "上限を超えた分"
        const val PERIOD = "数える期間"
        private val PERIOD_FORMAT = Regex("^([1-9][0-9]{0,2})(日|月)$")
        const val INCLUDED_SECTIONS = "含む区分"
        const val EXCEPT_SECTIONS = "除く区分"
        const val EXCEPT_PROCEDURES = "除く項目"
        const val INCLUDED_PROCEDURES = "含む項目"

        /** 時間で増える加算の数え方（BR-528） */
        const val GROUP = "グループ"
        const val BASE_MINUTES = "基本の時間"
        const val STEP_MINUTES = "きざみの時間"
        val TIMED = setOf(GROUP, BASE_MINUTES, STEP_MINUTES)
        fun isTimed(text: String?) = text.orEmpty().lines().mapNotNull(::term).let { terms -> listOf(BASE_MINUTES, STEP_MINUTES).all { name -> terms.any { it.name == name && it.operator == "=" && (it.value.toIntOrNull() ?: 0) > 0 } } }

        private val SECTIONS = setOf(SECTION, INCLUDED_SECTIONS, EXCEPT_SECTIONS)
        val RANGE = setOf(INCLUDED_SECTIONS, INCLUDED_PROCEDURES, EXCEPT_SECTIONS, EXCEPT_PROCEDURES)

        /** 一緒に行った行為で変わる条件。ほかの条件は、その日の記録だけで決まる */
        private val VARIABLE = setOf("実施", SECTION, "記録", "外来管理加算", "判断料", "当月の回数", "含む項目の種類数", "疾患別リハビリの単位数", HOME_VISITS)
        private val TERM = Regex("^(.+?)(>=|<=|!=|=)(.+)$")

        fun parse(text: String?): RuleRequirement =
            RuleRequirement(text.orEmpty().lines().filter { it.isNotBlank() }.map { term(it) ?: reject("条件の書き方が正しくありません：$it") })

        private fun term(line: String) =
            TERM.find(line.trim())?.destructured?.let { (name, operator, value) -> Term(name.trim(), operator, value.trim()) }

        fun problemsIn(text: String, names: Set<String> = FACTS): List<String> = text.lines().filter { it.isNotBlank() }.mapNotNull { line ->
            val term = term(line)
            when {
                term == null -> "条件の書き方が正しくありません：$line"
                term.name !in names -> "条件に使えない名前です：${term.name}"
                term.name == PERIOD && (term.operator != "=" || !PERIOD_FORMAT.matches(term.value)) -> "期間の書き方が正しくありません。「7日」や「3月」と書いてください：$line"
                term.name in SECTIONS && SectionRanges(term.value).let { !it.isValid || term.name != SECTION && it.hasItems } -> "区分番号の書き方が正しくありません：$line"
                term.operator in setOf(">=", "<=") && term.value.toBigDecimalOrNull() == null -> "数で比べる条件に、数ではない値があります：$line"
                else -> null
            }
        }
    }
}

/**
 * 点数表の区分番号の範囲。「D」は部の全体、「D005」は一つの区分、「D215～D217」は枝番も含めた続き。「|」で並べる。
 * 「K594/4イ」のように、区分の中の番号でも指せる。「4」は、4 と、その中の 4イ などを指す。続きの両端は「K524/2～K526/3」と書く
 */
class SectionRanges(text: String) {
    private data class Section(val part: Char, val numbers: List<Int>, val item: String? = null) : Comparable<Section> {
        /** 区分の中の番号の、初めの数 */
        val itemNumber get() = item?.takeWhile { it.isDigit() }?.toIntOrNull()

        fun isSameSection(other: Section) = part == other.part && numbers == other.numbers

        /** [number] か、その中の番号か */
        fun isWithin(number: String) = item != null && item.startsWith(number) && item.getOrNull(number.length)?.isDigit() != true

        override fun compareTo(other: Section): Int = compareValuesBy(this, other, { it.part }, { it.numbers.getOrElse(0) { 0 } }, { it.numbers.getOrElse(1) { 0 } }, { it.numbers.getOrElse(2) { 0 } })
    }

    private val ranges = text.split("|").map { it.trim() }.filter { it.isNotEmpty() }.map { range -> range.split("～").map(::parse) }

    operator fun contains(section: String): Boolean = SECTIONS.getOrPut(section) { Optional.ofNullable(parse(section)) }.orElse(null)?.let { target -> ranges.any { range -> isIn(target, range.first(), range.last()) } } ?: false

    /** 部の全体を含むか */
    fun hasWhole(part: Char): Boolean = ranges.any { range -> range.size == 1 && range.single()?.let { it.part == part && it.numbers.isEmpty() } == true }

    /** 書き方が正しいか */
    val isValid: Boolean get() = ranges.isNotEmpty() && ranges.all { range -> range.size <= 2 && range.all { it != null } && (range.size == 1 || range.all { it?.item?.all(Char::isDigit) != false }) }

    /** 区分の中の番号で指しているか */
    val hasItems: Boolean get() = ranges.any { range -> range.any { it?.item != null } }

    private fun isIn(target: Section, from: Section?, to: Section?): Boolean = when {
        from == null || to == null -> false
        from.numbers.isEmpty() -> target.part == from.part
        from == to -> target.isSameSection(from) && (from.item == null || target.isWithin(from.item))
        else -> isAfter(target, from) && isBefore(target, to)
    }

    private fun isAfter(target: Section, from: Section) =
        if (from.itemNumber == null || !target.isSameSection(from)) target >= from else target.itemNumber?.let { it >= from.itemNumber!! } == true

    private fun isBefore(target: Section, to: Section) = when {
        to.itemNumber == null -> target <= to || target.part == to.part && target.numbers.take(to.numbers.size) == to.numbers
        target.isSameSection(to) -> target.itemNumber?.let { it <= to.itemNumber!! } == true
        else -> target <= to
    }

    private companion object {
        /** 調べた区分番号。マスターにある区分番号だけなので、増え続けない */
        val SECTIONS = ConcurrentHashMap<String, Optional<Section>>()
        val FORM = Regex("([A-Z])((?:[0-9]+(?:-[0-9]+)*)?)(?:/(.+))?")
        fun parse(text: String): Section? = FORM.matchEntire(text.trim())?.destructured?.let { (part, numbers, item) ->
            Section(part.single(), numbers.split("-").filter { it.isNotEmpty() }.map { it.toInt() }, item.ifEmpty { null }).takeIf { it.item == null || numbers.isNotEmpty() }
        }
    }
}

private val scopedCounts = setOf(算定回数)

/** 一度に登録できるルールの数 */
private const val MAX_RULES = 500

/** ルールを複製するとき、一度に読み書きするルールの数 */
private const val COPIED_RULES = 1_000

object RuleBook {
    fun rulesOf(revisionId: Long) = CalculationRuleTable.list { CalculationRuleTable.scoreTableRevisionId eq revisionId }

    fun rulesOf(revisionId: Long, procedureIds: List<Long>) =
        CalculationRuleTable.list { (CalculationRuleTable.scoreTableRevisionId eq revisionId) and (CalculationRuleTable.medicalProcedureMasterId inList procedureIds) }

    /** 番号の順に分けたルール。並びは、先に合ったルールを選ぶときに使うので、変えない */
    fun pagesOf(revisionId: Long): Sequence<List<CalculationRule>> = generateSequence(pageAfter(revisionId, 0)) { pageAfter(revisionId, it.last().id) }.takeWhile { it.isNotEmpty() }

    private fun pageAfter(revisionId: Long, id: Long) = CalculationRuleTable.list(COPIED_RULES) { (CalculationRuleTable.scoreTableRevisionId eq revisionId) and (CalculationRuleTable.id greater id) }

    /** [rule] と重複か矛盾をするかもしれない、同じ行為か、相手側の行為のルール */
    fun near(rule: CalculationRule): List<CalculationRule> = CalculationRuleTable.list {
        (CalculationRuleTable.scoreTableRevisionId eq rule.scoreTableRevisionId) and (CalculationRuleTable.medicalProcedureMasterId inList listOfNotNull(rule.medicalProcedureMasterId, rule.relatedProcedureId))
    }

    fun openRevision(revisionId: Long): ScoreTableRevision {
        val revision = ScoreTableRevisionTable.lock(revisionId)
        if (revision.status != ScoreTableRevisionStatus.準備中) reject("確定した版のルールは変えられません。新しい版を作ってください")
        return revision
    }

    private fun periodOf(rule: CalculationRule) = RuleRequirement.parse(rule.requirement).valueOf(RuleRequirement.PERIOD)

    /** ほかのルールとの重複と矛盾（UC-005 A3） */
    fun conflicts(rule: CalculationRule, others: List<CalculationRule>): List<String> = others.filter { it.id != rule.id }.mapNotNull { other ->
        val isSamePair = other.medicalProcedureMasterId == rule.medicalProcedureMasterId && other.relatedProcedureId == rule.relatedProcedureId
        val isReversed = rule.relatedProcedureId != null && other.medicalProcedureMasterId == rule.relatedProcedureId &&
            other.relatedProcedureId == rule.medicalProcedureMasterId
        val types = setOf(rule.ruleType, other.ruleType)
        val content = rule.copy(id = 0, note = null, source = null)
        when {
            content == other.copy(id = 0, note = null, source = null) -> "重複：ルール ${other.id} と同じ内容です（根拠：${other.source}）"
            isSamePair && rule.ruleType == other.ruleType && rule.ruleType in scopedCounts &&
                rule.unit == other.unit && rule.countScope == other.countScope && periodOf(rule) == periodOf(other) -> "矛盾：ルール ${other.id} に、同じ範囲で別の上限があります（根拠：${other.source}）"
            isSamePair && rule.ruleType == other.ruleType && rule.ruleType == 準用 -> "重複：ルール ${other.id} と同じ準用です（根拠：${other.source}）"
            isReversed && types == setOf(包括) -> "矛盾：ルール ${other.id} と、互いに相手を含んでいます（根拠：${other.source}）"
            isReversed && types == setOf(背反) -> "重複：ルール ${other.id} と、向きが逆の同じ背反です（根拠：${other.source}）"
            isSamePair && rule.relatedProcedureId != null && types == setOf(加算, 背反) ->
                "矛盾：ルール ${other.id} と、同時に必要と同時に算定できないが両方あります（根拠：${other.source}）"
            else -> null
        }
    }
}

class CalculationRuleQuery : Query {
    @GraphQLDescription("UC-005：選んだルールの種類で入力する欄")
    fun ruleFields(ruleType: CalculationRuleRuleType): List<RuleField> = RuleForms.fieldsOf(ruleType)

    @GraphQLDescription("UC-005：版に登録されたルール")
    fun calculationRules(scoreTableRevisionId: Long): List<CalculationRule> = RuleBook.rulesOf(scoreTableRevisionId)

    @GraphQLDescription("UC-005：版に登録されたルールを、1 ページずつ返す")
    fun calculationRulePage(
        scoreTableRevisionId: Long,
        @GraphQLDescription("0 から数える") page: Int,
        @GraphQLDescription("1 ページの件数。1～100") size: Int,
        @GraphQLDescription("対象か相手の行為の名前、読み、区分番号、条件、根拠のどれかに含まれる文字。空なら、すべて") keyword: String? = null,
        ruleType: CalculationRuleRuleType? = null,
        @GraphQLDescription("診療録への記載か、計画書や同意書の要るルールだけ") needsRecordOrDocument: Boolean? = null,
    ): CalculationRulePage = CalculationRulePages.page(scoreTableRevisionId, page, size, keyword, ruleType, needsRecordOrDocument)

    @GraphQLDescription("UC-005 BR-010：行為とルールの種類について、判断する日に合うルール。日はルールごとに、診療日・入院日・開始日・手術日のどれかを使う")
    fun applicableRules(
        procedureCode: String, serviceDate: LocalDate, admissionDate: LocalDate? = null, startDate: LocalDate? = null, surgeryDate: LocalDate? = null,
    ): List<CalculationRule> =
        RuleSelector(MasterCatalog()).rulesFor(procedureCode, ReferenceDates(serviceDate, admissionDate, startDate, surgeryDate))

    fun facilityCriteria(): List<FacilityCriterion> = FacilityCriterionTable.listAll()
    fun nursingNeedItems(): List<NursingNeedItem> = NursingNeedItemTable.listAll()
}

data class ReferenceDates(val service: LocalDate, val admission: LocalDate? = null, val start: LocalDate? = null, val surgery: LocalDate? = null) {
    /** 判断する日が分からないときは、原則どおり診療日を使う */
    fun of(reference: CalculationRuleReferenceDate): LocalDate = when (reference) {
        CalculationRuleReferenceDate.診療日 -> service
        CalculationRuleReferenceDate.入院日 -> admission ?: service
        CalculationRuleReferenceDate.開始日 -> start ?: service
        CalculationRuleReferenceDate.手術日 -> surgery ?: service
    }
}

/** 新旧どちらの版のルールを使うかを、ルールごとの日で選ぶ（BR-010） */
class RuleSelector(private val catalog: MasterCatalog) {
    private val rules = mutableMapOf<Long, List<CalculationRule>>()

    fun allRules(dates: ReferenceDates): List<CalculationRule> = CalculationRuleReferenceDate.entries.flatMap { reference ->
        val revision = catalog.revisionOn(dates.of(reference)) ?: return@flatMap emptyList()
        rules.getOrPut(revision.id) { RuleBook.rulesOf(revision.id) }.filter { it.referenceDate == reference }
    }

    fun rulesFor(code: String, dates: ReferenceDates): List<CalculationRule> {
        val ids = MedicalProcedureMasterTable.list { MedicalProcedureMasterTable.code eq code }.map { it.id }
        return CalculationRuleReferenceDate.entries.flatMap { reference ->
            val revision = catalog.revisionOn(dates.of(reference)) ?: return@flatMap emptyList()
            CalculationRuleTable.list {
                (CalculationRuleTable.scoreTableRevisionId eq revision.id) and (CalculationRuleTable.referenceDate eq reference) and
                    (CalculationRuleTable.medicalProcedureMasterId inList ids)
            }
        }
    }
}

class CalculationRuleMutation : Mutation {
    @GraphQLDescription("UC-005：算定ルールを「準備中」の版に登録する")
    fun registerCalculationRule(input: CalculationRuleInput): CalculationRule {
        requirePermission(MASTER_EDIT)
        return CalculationRuleTable.add(checked(input, 0))
    }

    @GraphQLDescription("UC-005：算定ルールを「準備中」の版に、まとめて登録する。結果は、渡した順に返す")
    fun registerCalculationRules(inputs: List<CalculationRuleInput>): List<CalculationRule> {
        requirePermission(MASTER_EDIT)
        if (inputs.isEmpty() || inputs.size > MAX_RULES) reject("一度に登録できるルールは、1～$MAX_RULES 件です")
        val codes = inputs.flatMap { listOfNotNull(it.procedureCode, it.relatedProcedureCode) }.toSet()
        val revisions = inputs.map { it.scoreTableRevisionId }.distinct().associateWith { id -> RuleBook.openRevision(id).let { it to NationalMasterLookup.proceduresOn(codes, it.effectiveFrom) } }
        // 1 件ずつ読み直すと、件数の 2 乗で遅くなる。今あるルールを 1 回だけ読み、足した分を加えていく
        val procedureIds = revisions.values.flatMap { (_, procedures) -> procedures.values.map { it.id } }.toSet()
        val present = CalculationRuleTable.list { (CalculationRuleTable.scoreTableRevisionId inList revisions.keys) and (CalculationRuleTable.medicalProcedureMasterId inList procedureIds) }
            .groupByTo(mutableMapOf()) { it.scoreTableRevisionId to it.medicalProcedureMasterId }
        return inputs.map { input ->
            val (revision, procedures) = revisions.getValue(input.scoreTableRevisionId)
            val rule = checked(input, 0, revision, { rule -> listOfNotNull(rule.medicalProcedureMasterId, rule.relatedProcedureId).distinct().flatMap { present[revision.id to it].orEmpty() } }, procedures::get)
            CalculationRuleTable.add(rule).also { present.getOrPut(revision.id to it.medicalProcedureMasterId, ::mutableListOf) += it }
        }
    }

    @GraphQLDescription("UC-005：「準備中」の版のルールを直す")
    fun updateCalculationRule(ruleId: Long, input: CalculationRuleInput): CalculationRule {
        requirePermission(MASTER_EDIT)
        RuleBook.openRevision(CalculationRuleTable.get(ruleId).scoreTableRevisionId)
        return CalculationRuleTable.save(checked(input, ruleId).also(RecordRequirements::checkRemaining))
    }

    @GraphQLDescription("UC-005：「準備中」の版のルールを削除する")
    fun deleteCalculationRule(ruleId: Long): Boolean {
        requirePermission(MASTER_EDIT)
        RuleBook.openRevision(CalculationRuleTable.get(ruleId).scoreTableRevisionId)
        RecordRequirements.removeOf(ruleId)
        CalculationRuleTable.remove(ruleId)
        return true
    }

    @GraphQLDescription("UC-005 A1：前の版のルールと、オーダーと診療行為の対応を、「準備中」の版に一括で複製する。必要な記載も一緒に複製する（UC-093 A1）")
    fun copyCalculationRules(fromRevisionId: Long, toRevisionId: Long): RuleCopyResult {
        requirePermission(MASTER_EDIT)
        val target = RuleBook.openRevision(toRevisionId)
        val source = ScoreTableRevisionTable.get(fromRevisionId)
        val abolished = mutableListOf<CalculationRule>()
        val renewed = mutableMapOf<Long, Long>()
        var copied = 0
        // ルールは何万件もあるので、分けて読み書きする（NFR-005）
        for (rules in RuleBook.pagesOf(source.id)) {
            // 行為の番号は版ごとに違うので、同じコードの新しい番号に置き換える
            val codes = MedicalProcedureMasterTable.listByIds(rules.flatMap { listOfNotNull(it.medicalProcedureMasterId, it.relatedProcedureId) }).mapValues { it.value.code }
            val successors = NationalMasterLookup.proceduresOn(codes.values, target.effectiveFrom)
            fun successorOf(procedureId: Long) = successors[codes.getValue(procedureId)]?.id
            val (kept, lost) = rules.partition { rule -> successorOf(rule.medicalProcedureMasterId) != null && (rule.relatedProcedureId == null || successorOf(rule.relatedProcedureId) != null) }
            abolished += lost
            val copies = kept.associate { rule ->
                rule.id to rule.copy(id = 0, scoreTableRevisionId = target.id, medicalProcedureMasterId = successorOf(rule.medicalProcedureMasterId)!!, relatedProcedureId = rule.relatedProcedureId?.let(::successorOf))
            }
            val newIds = copies.values.map { it.medicalProcedureMasterId }.distinct()
            val present = RuleBook.rulesOf(target.id, newIds).map { it.copy(id = 0) }.toSet()
            val added = copies.values.filter { it !in present }
            CalculationRuleTable.addAll(added)
            copied += added.size
            val saved = RuleBook.rulesOf(target.id, newIds).associate { it.copy(id = 0) to it.id }
            renewed += copies.mapValues { saved.getValue(it.value) }
        }
        RecordRequirements.copy(renewed)
        val (orderCosts, abolishedOrderCosts) = OrderCostRules.copy(fromRevisionId, target)
        return RuleCopyResult(copied, abolished, orderCosts, abolishedOrderCosts)
    }

    @GraphQLDescription("UC-005 A2：施設基準の条件（分子、分母、基準値）を登録する")
    fun registerFacilityCriterion(input: FacilityCriterionInput): FacilityCriterion {
        requirePermission(MASTER_EDIT)
        val period = Period(input.effectiveFrom, input.effectiveTo)
        validate {
            check(input.notation.isNotBlank() && input.name.isNotBlank() && input.formula.isNotBlank()) { "略称、条件、分子と分母の定義を入力してください" }
            check(period.isOrdered) { "適用終了日が適用開始日より前です" }
            val same = FacilityCriterionTable.list { (FacilityCriterionTable.notation eq input.notation) and (FacilityCriterionTable.name eq input.name) }
            same.filter { Period(it.effectiveFrom, it.effectiveTo).overlaps(period) }
                .forEach { add("同じ条件と期間が重なります（${it.effectiveFrom} から）") }
        }
        return FacilityCriterionTable.add(
            FacilityCriterion(
                0, input.notation, input.name, input.formula, input.exclusion, input.periodType, input.threshold, input.comparison,
                input.toleranceMonths, input.formNumber?.ifBlank { null }, input.rounding, input.effectiveFrom, input.effectiveTo,
            ),
        )
    }

    @GraphQLDescription("UC-005 A2：施設基準の条件に終了日を設定する")
    fun endFacilityCriterion(id: Long, effectiveTo: LocalDate): FacilityCriterion {
        requirePermission(MASTER_EDIT)
        val criterion = FacilityCriterionTable.lock(id)
        if (effectiveTo < criterion.effectiveFrom) reject("適用終了日が適用開始日より前です")
        return FacilityCriterionTable.save(criterion.copy(effectiveTo = effectiveTo))
    }

    @GraphQLDescription("UC-005 A2：看護必要度の評価項目と、レセプト電算コードの対応を登録する")
    fun registerNursingNeedItem(input: NursingNeedItemInput): NursingNeedItem {
        requirePermission(MASTER_EDIT)
        if ((input.procedureCode == null) == (input.medicineCode == null)) reject("診療行為と医薬品のどちらか一つを選んでください")
        val procedure = input.procedureCode?.let { procedureAt(it, input.effectiveFrom) ?: reject("診療行為のコードがマスターにありません：$it") }
        val medicine = input.medicineCode?.let { code ->
            MedicineMasterTable.list { MedicineMasterTable.code eq code }
                .firstOrNull { input.effectiveFrom in Period(it.validFrom, it.validTo) } ?: reject("医薬品のコードがマスターにありません：$code")
        }
        val item = NursingNeedItem(0, input.itemCode, procedure?.id, medicine?.id, input.points, input.maxDays, input.effectiveFrom)
        val isDuplicate = NursingNeedItemTable.list { NursingNeedItemTable.itemCode eq input.itemCode }.any {
            it.medicalProcedureMasterId == item.medicalProcedureMasterId && it.medicineMasterId == item.medicineMasterId &&
                it.effectiveFrom == item.effectiveFrom
        }
        if (isDuplicate) reject("同じ項目、コード、適用開始日の対応がすでにあります")
        return NursingNeedItemTable.add(item)
    }

    private fun checked(input: CalculationRuleInput, id: Long): CalculationRule {
        val revision = RuleBook.openRevision(input.scoreTableRevisionId)
        return checked(input, id, revision, RuleBook::near) { procedureAt(it, revision.effectiveFrom) }
    }

    private fun checked(input: CalculationRuleInput, id: Long, revision: ScoreTableRevision, othersOf: (CalculationRule) -> List<CalculationRule>, procedureOf: (String) -> MedicalProcedureMaster?): CalculationRule {
        val problems = Problems()
        RuleForms.check(input, problems)
        val procedure = procedureOf(input.procedureCode)
        if (procedure == null) problems.add("この版にないコードです：${input.procedureCode}")
        val related = input.relatedProcedureCode?.let { code ->
            procedureOf(code).also { if (it == null) problems.add("この版にないコードです：$code") }
        }
        problems.throwIfAny()
        val rule = CalculationRule(
            id, revision.id, procedure!!.id, input.ruleType, related?.id, input.requirement?.trim(), input.unit, input.maxCount, input.countScope,
            input.startPoint, input.maxDays, input.referenceDate, input.ratePercent, input.ageFrom, input.ageTo, input.timeCondition,
            input.needsRecord, input.needsDocument, input.note, input.source,
        )
        validate { RuleBook.conflicts(rule, othersOf(rule)).forEach { add(it) } }
        return rule
    }
}

/** 「準備中」の版の内容も含めて、その日に有効なコード */
internal fun procedureAt(code: String, on: LocalDate): MedicalProcedureMaster? =
    MedicalProcedureMasterTable.list { MedicalProcedureMasterTable.code eq code }.firstOrNull { on in Period(it.validFrom, it.validTo) }
