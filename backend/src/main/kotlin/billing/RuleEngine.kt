package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.karte.Ages
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMaster
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterItemKind
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.like
import org.jetbrains.exposed.v1.core.notLike
import org.jetbrains.exposed.v1.core.or

/** 1 回の会計の中の、診療行為 1 種類 */
data class CountedProcedure(val code: String, val name: String, val categoryCode: String, val count: Int, val section: String? = null, val master: MedicalProcedureMaster? = null) {
    val testGroup: String? get() = master?.testGroup

    /** 区分番号と、区分の中の番号まで付けたもの（「K594」と「K594/4イ」） */
    val sections: List<String> by lazy { listOfNotNull(section, master?.itemNumber?.let { "$section/$it" }) }

    /** 検査の数でまとめて算定する項目か（BR-497） */
    val isCombined: Boolean get() = master?.itemKind == MedicalProcedureMasterItemKind.まとめ

    /** [other] を、まとめの点数に含むか */
    fun combines(other: CountedProcedure) = isCombined && !other.isCombined && testGroup != null && testGroup == other.testGroup

    companion object {
        fun of(master: MedicalProcedureMaster, count: Int = 1) = CountedProcedure(master.code, master.name, master.categoryCode, count, master.sectionCode, master)
    }
}

/** 会計に示す文と、同じことを診療の画面に示すときの内容。手がかりにしないものと、算定ナビを使わないときは [finding] が空 */
data class Judged(val message: String, val finding: Finding? = null)

/** ルールで調べた結果。[problems] は条件を満たさないこと、[lacks] は見つからない記載（BR-432）、[notes] は職員が確かめること */
data class RuleJudgement(val problems: List<Judged>, val lacks: List<Judged>, val notes: List<String>)

/** 一つのルールを、自動の算定と警告の両方に使う（BR-152） */
class RuleEngine(
    private val catalog: MasterCatalog, private val date: LocalDate, private val patientId: Long, private val accountingId: Long, private val birthDate: LocalDate?,
    /** 診療の記録から求めた事実。「実施」と「当月の回数」は、ここで足す */
    recorded: Map<String, Set<String>>,
    /** その日の記録の本文。算定ナビを使わないときは空で、結果は使う前と変わらない（NFR-056） */
    private val records: RecordTexts? = null,
    /** 手がかりの、自院での調整（UC-095） */
    private val settings: HintSettings = HintSettings.NONE,
) {
    private val standards = widthsOf(recorded["施設基準"].orEmpty())
    private val facts = recorded + mapOf("施設基準" to standards, "診療年月" to setOf("%d%02d".format(date.year, date.monthValue)))
    private val revision = catalog.revisionOn(date)
    private val age: Int? = birthDate?.let { Ages.yearsOn(it, date) }
    private val cache = revision?.let { catalog.rulesOf(it.id) } ?: RuleCache()
    private val codes = cache.codes
    private val names = cache.names

    /** 前提となる行為を決めていない加算のルールのうち、この日の条件を満たすかもしれないもの */
    private val standing by lazy { allStanding.filter { it.requirement.isPossible(facts) } }

    /** 算定ルールごとの、必要な記載と、行ったことを示す語句 */
    private val requirements = mutableMapOf<Long, List<RecordRequirement>>()

    /** 行為のコードで書き直したルール */
    class Rule(val record: CalculationRule, val code: String, val related: String?) {
        val requirement = RuleRequirement.parse(record.requirement)
    }

    /** 施設基準の条件で始まるルールは多いので、届け出たものだけを読む。外来では入院だけの、入院では外来だけのルールも読まない */
    private val allStanding: List<Rule> by lazy {
        if (revision == null) emptyList()
        else cache.standing.getOrPut(standards + facts["入外"].orEmpty()) {
            val requirement = CalculationRuleTable.requirement
            val isOpen = requirement.isNull() or (requirement notLike "$STANDARD%")
            val otherSettings = setOf("入院", "外来").minus(facts["入外"].orEmpty()).takeIf { it.size == 1 }.orEmpty()
            val isHere = otherSettings.fold<String, Op<Boolean>>(Op.TRUE) { all, other -> all and (requirement.isNull() or (requirement notLike "$SETTING$other%")) }
            val isNotified = standards.fold<String, Op<Boolean>>(isOpen) { any, name -> any or (requirement like "$STANDARD%$name%") }
            rulesOf(CalculationRuleTable.list {
                (CalculationRuleTable.scoreTableRevisionId eq revision.id) and (CalculationRuleTable.ruleType eq CalculationRuleRuleType.加算) and CalculationRuleTable.relatedProcedureId.isNull() and isNotified and isHere
            })
        }
    }

    private fun rulesOf(records: List<CalculationRule>): List<Rule> {
        MedicalProcedureMasterTable.listByIds(records.flatMap { listOfNotNull(it.medicalProcedureMasterId, it.relatedProcedureId) } - codes.keys).values.forEach {
            codes[it.id] = it.code
            names[it.code] = it.name
        }
        return records.map { Rule(it, codes.getValue(it.medicalProcedureMasterId), it.relatedProcedureId?.let(codes::getValue)) }
    }

    /** 今ある行為のルールと、自動で算定できるかもしれない加算のルール */
    private fun rulesFor(present: Set<String>): List<Rule> = if (revision == null) emptyList() else selected.getOrPut(present) {
        (touching(present) + standing).distinctBy { it.record.id }.also { rules -> if (records != null) loadRequirements(rules.map { it.record }) }
    }

    /** 行為の組ごとの、選んだルールと、読んだ前の算定。一つの計算の間に、同じ組を何度も調べる */
    private val selected = mutableMapOf<Set<String>, List<Rule>>()
    private var past = PastCalculations.NONE
    private val pastCodes = mutableSetOf<String>()

    /** [present] の行為か、相手側の行為が [present] にあるルール。計算の間に何度も調べるので、読んだものを覚える */
    private fun touching(present: Set<String>): List<Rule> {
        val unread = present - cache.touching.keys
        if (unread.isNotEmpty()) {
            val ids = MedicalProcedureMasterTable.list { MedicalProcedureMasterTable.code inList unread }.map { it.id }
            val found = rulesOf(CalculationRuleTable.list {
                (CalculationRuleTable.scoreTableRevisionId eq revision!!.id) and ((CalculationRuleTable.medicalProcedureMasterId inList ids) or (CalculationRuleTable.relatedProcedureId inList ids))
            })
            val byCode = (found.map { it.code to it } + found.mapNotNull { rule -> rule.related?.let { it to rule } }).groupBy({ it.first }, { it.second })
            unread.forEach { cache.touching[it] = byCode[it].orEmpty() }
        }
        return present.flatMap(cache.touching::getValue).distinctBy { it.record.id }.sortedBy { it.record.id }
    }

    private fun loadRequirements(rules: List<CalculationRule>) {
        val new = rules.filter { it.needsRecord || it.needsDocument || it.ruleType == CalculationRuleRuleType.加算 }.map { it.id } - requirements.keys
        val found = RecordRequirements.ofRules(new).groupBy { it.calculationRuleId }
        new.forEach { requirements[it] = found[it].orEmpty().sortedBy { requirement -> requirement.id } }
    }

    private fun requirementsOf(rule: Rule, role: RecordRequirementRole) = requirements[rule.record.id].orEmpty().filter { it.role == role }

    /** 根拠を示せないものは、手がかりにしない（1.8 の 4） */
    private fun finding(rule: Rule, code: String, condition: String, message: String): Finding? {
        val source = rule.record.source
        val kind = CalculationHintKind.請求できないおそれ
        if (records == null || source.isNullOrBlank() || !settings.isEnabled(code, kind)) return null
        return Finding(kind, code, condition, message, source, settings.roleOf(code, kind) ?: ResponsibleRole.医師, ruleId = rule.record.id)
    }

    /** 国のマスターの列の条件（BR-509）による手がかり。根拠は、区分番号で示す */
    private fun masterFinding(target: CountedProcedure, condition: String, message: String): Finding? {
        val kind = CalculationHintKind.請求できないおそれ
        if (records == null || target.section == null || !settings.isEnabled(target.code, kind)) return null
        return Finding(kind, target.code, "$condition:マスター", message, "点数表の区分 ${target.section}（診療行為マスターの条件）", settings.roleOf(target.code, kind) ?: ResponsibleRole.医師)
    }

    /** BR-404：病名の候補は示さない */
    private fun diseaseFinding(rule: Rule, target: CountedProcedure) =
        finding(rule, target.code, DISEASE, "この${if (target.categoryCode.startsWith(EXAMINATION)) "検査" else "項目"}に対応する傷病名が登録されていません。診断したものがあれば登録してください")

    /** 自院の手がかりの条件を、すべて満たすか（UC-094）。[code] は診療行為のコードで、医薬品なら null */
    fun meets(requirement: RuleRequirement, code: String?, present: Collection<CountedProcedure>): Boolean {
        val known = if (code == null) facts + performed(present) else factsOf(code, present, PastCalculations.of(patientId, setOf(code), date, accountingId), rulesFor(present.map { it.code }.toSet()))
        return requirement.unmet(known).isEmpty()
    }

    /** 入院料を決める評価の不足（UC-091 手順 1）。根拠は、[lacking] だけが足りない入院料のルール。どの入院料になるかは決まっていないので、項目は示さない */
    fun evaluationFinding(lacking: List<String>): Finding? {
        if (records == null) return null
        val rule = allStanding.filter { !it.record.source.isNullOrBlank() }.sortedBy { it.record.id }
            .firstOrNull { rule -> rule.requirement.unmet(facts).let { unmet -> unmet.isNotEmpty() && unmet.all { it.name in lacking } } } ?: return null
        val message = "${lacking.joinToString("と")}の評価が見つかりません。評価した結果があれば記録してください"
        return Finding(CalculationHintKind.請求できないおそれ, null, EVALUATION, message, rule.record.source!!, ResponsibleRole.看護師, rule.record.id)
    }

    private fun performed(present: Collection<CountedProcedure>) =
        mapOf("実施" to facts["実施"].orEmpty() + present.map { it.code }, RuleRequirement.SECTION to sectionsOf(present))

    /** [code] に包括される項目のうち、一緒に行ったものの種類の数。「主たるもの 2 つ」のようなグループは、算定できる数までしか数えない（BR-497） */
    private fun includedKinds(code: String, present: Collection<CountedProcedure>, rules: List<Rule>): Int {
        val codes = present.map { it.code }.toSet()
        val combined = present.firstOrNull { it.code == code }
        val included = rules.filter { it.record.ruleType == CalculationRuleRuleType.包括 && it.related == code && it.code in codes }.map { it.code }.toSet() + present.filter { combined?.combines(it) == true }.map { it.code }
        val groups = rules.filter { it.record.ruleType == CalculationRuleRuleType.主たるもの && it.code in included }.groupBy { it.requirement.valueOf("グループ") }.values
            .map { group -> group.map { it.code }.toSet() to limitOf(group.first()) }
        return mostAllowed(included, groups)
    }

    /** どのグループでも上限を超えないように選べる、いちばん多い数。一つの検査が、いくつものグループに入ることがある */
    private fun mostAllowed(codes: Set<String>, groups: List<Pair<Set<String>, Int>>): Int {
        val (crowded) = groups.firstOrNull { (group, limit) -> group.count { it in codes } > limit } ?: return codes.size
        // 上限を超えたグループから、どれか一つを外す
        return crowded.filter { it in codes }.maxOf { mostAllowed(codes - it, groups) }
    }

    /** 「主たるもの」のグループの中で、算定できる数 */
    private fun limitOf(rule: Rule) = rule.record.maxCount ?: 1

    private fun factsOf(code: String, present: Collection<CountedProcedure>, past: PastCalculations, rules: List<Rule>): Map<String, Set<String>> {
        val count = past.count(code, date.withDayOfMonth(1), date, null) + (present.firstOrNull { it.code == code }?.count ?: 0)
        val others = present.filter { it.code != code }
        return facts + performed(present) + mapOf(
            // 自分の区分番号は入れない。注の加算が、元の項目なしで付いてしまう
            RuleRequirement.SECTION to sectionsOf(others),
            // ほかの項目の、国のマスターの列から求める
            "外来管理加算" to setOfNotNull("算定できない".takeIf { others.any { it.master?.blocksOutpatientManagement == true } }), "判断料" to others.mapNotNull { it.master?.judgmentGroup }.toSet(),
            "当月の回数" to setOf(count.toString()), "含む項目の種類数" to setOf(includedKinds(code, present, rules).toString()), "疾患別リハビリの単位数" to setOf(rehabilitationUnits(present).toString()),
            RuleRequirement.HOME_VISITS to setOf(homeVisits(present).toString()),
        )
    }

    /** 早期、初期、急性期、休日の加算も、単位の数だけ付く。加算の分は、単位数に入れない（BR-503） */
    private fun rehabilitationUnits(present: Collection<CountedProcedure>): Int = present.filter { it.section in REHABILITATION && it.master?.itemKind == MedicalProcedureMasterItemKind.基本 }.sumOf { it.count }

    private fun sectionsOf(present: Collection<CountedProcedure>): Set<String> = present.flatMapTo(mutableSetOf()) { it.sections }

    /** 今月、今日までの訪問診療の回数。今日、訪問診療がなければ 0 で、前の日は読まない */
    private fun homeVisits(present: Collection<CountedProcedure>): Int {
        val today = present.filter { it.master?.let(::isHomeVisit) == true }.sumOf { it.count }
        return if (today == 0) 0 else today + earlierHomeVisits
    }

    private val earlierHomeVisits by lazy {
        catalog.proceduresOn(recent.codes, date).filterValues(::isHomeVisit).keys.sumOf { recent.count(it, date.withDayOfMonth(1), date, null) }
    }

    /** 在宅患者訪問診療料（Ⅰ）の 1 と（Ⅱ）。ほかの医療機関の求めで行う（Ⅰ）の 2 と、加算は数えない */
    private fun isHomeVisit(master: MedicalProcedureMaster) =
        master.itemKind == MedicalProcedureMasterItemKind.基本 && (master.sectionCode == "C001-2" || master.sectionCode == "C001" && master.itemNumber?.startsWith("1") == true)

    private fun describe(terms: List<RuleRequirement.Term>) = terms.joinToString("、") { "${it.name}${it.operator}${it.value}" }

    /** 画面に出す文。行為は、コードではなく名前で書く（BR-495） */
    private fun explain(terms: List<RuleRequirement.Term>): String {
        val values = terms.filter { it.name == "実施" }.flatMap { term -> term.value.split("|").map { it.trim() } }
        names += catalog.proceduresOn(values - names.keys, date).mapValues { it.value.name }
        return describe(terms.map { term -> if (term.name == "実施") term.copy(value = term.value.split("|").joinToString("|") { nameOf(it.trim()) }) else term })
    }

    private fun nameOf(code: String) = names[code] ?: code

    private fun isInAge(rule: CalculationRule) =
        (rule.ageFrom == null && rule.ageTo == null) || (age != null && (rule.ageFrom == null || age >= rule.ageFrom) && (rule.ageTo == null || age <= rule.ageTo))

    /** 加算のルールの、足りない条件。満たせば空。[ignored] の名前の条件と、知らせるかどうかだけに使う手がかり（BR-545）は調べない */
    private fun missing(rule: Rule, present: Collection<CountedProcedure>, past: PastCalculations, rules: List<Rule>, ignored: String? = null): List<String> = buildList {
        val unmet = rule.requirement.unmet(factsOf(rule.code, present, past, rules)).filter { it.name != ignored && it.name !in AdmissionEvidence.NAMES }
        if (unmet.isNotEmpty()) add(explain(unmet))
        if (rule.related != null && present.none { it.code == rule.related }) add("前提となる「${nameOf(rule.related)}」がありません")
        if (!isInAge(rule.record)) add("年齢の条件に合いません")
    }

    /** 加算のルールの条件を、すべて満たすか。文を作らないので、名前を読まない */
    private fun isMet(rule: Rule, present: Collection<CountedProcedure>, past: PastCalculations, rules: List<Rule>, ignored: String?): Boolean =
        isInAge(rule.record) && (rule.related == null || present.any { it.code == rule.related }) && rule.requirement.unmet(factsOf(rule.code, present, past, rules)).none { it.name != ignored }

    /** [target] を [present] と一緒に算定できるか。[present] は [target] を含んでもよい */
    private fun judge(target: CountedProcedure, present: Collection<CountedProcedure>, rules: List<Rule>, past: PastCalculations, ignored: String? = null): RuleJudgement {
        val problems = mutableListOf<Judged>()
        val notes = mutableListOf<String>()
        val own = rules.filter { it.code == target.code }
        val others = present.filter { it.code != target.code }
        val withTarget = others + target
        val known = factsOf(target.code, withTarget, past, rules)
        val additions = own.filter { it.record.ruleType == CalculationRuleRuleType.加算 }.associateWith { missing(it, withTarget, past, rules, if (isToldInRecords(it)) RECORD else ignored) }
        if (additions.isNotEmpty() && additions.values.none { it.isEmpty() }) {
            val (rule, lacking) = additions.entries.first()
            val message = "条件を満たしていません（${lacking.joinToString("、")}）"
            problems += Judged(message, additionFinding(rule, target, message, rule.requirement.unmet(known), present))
        }
        target.master?.let { master ->
            for ((condition, message) in ProcedureConditions.unmet(master, facts, birthDate, date)) problems += Judged(message, masterFinding(target, condition, message))
        }
        for (rule in own) when (rule.record.ruleType) {
            CalculationRuleRuleType.施設基準, CalculationRuleRuleType.病名, CalculationRuleRuleType.建物の人数 -> {
                val unmet = rule.requirement.unmet(known)
                if (unmet.isNotEmpty()) {
                    val message = "${rule.record.ruleType}の条件を満たしていません（${explain(unmet)}）"
                    problems += Judged(message, if (rule.record.ruleType == CalculationRuleRuleType.病名) diseaseFinding(rule, target) else finding(rule, target.code, "${rule.record.ruleType}:${describe(unmet)}", message))
                }
            }
            CalculationRuleRuleType.年齢 -> if (!isInAge(rule.record)) problems += Judged("年齢の条件に合いません", finding(rule, target.code, "年齢", "年齢の条件に合いません"))
            CalculationRuleRuleType.算定回数 -> checkCount(rule, target, past, problems, notes)
            CalculationRuleRuleType.条件 -> {
                val unmet = rule.requirement.unmet(known)
                if (unmet.isNotEmpty()) "条件を満たしていません（${explain(unmet)}）".let { problems += Judged(it, finding(rule, target.code, "条件:${describe(unmet)}", it)) }
                rule.requirement.confirmation?.let { notes += "次のことを確かめてください：$it" }
            }
            CalculationRuleRuleType.時間帯 -> notes += "時間帯（${rule.record.timeCondition}）の条件を確かめてください"
            // まとめの点数に含まれていれば、数はまとめのほうで数えている
            CalculationRuleRuleType.主たるもの -> if (own.none { it.record.ruleType == CalculationRuleRuleType.包括 && others.any { other -> other.code == it.related } } && others.none { it.combines(target) }) {
                val group = rule.requirement.valueOf("グループ")
                val same = rules.filter { it.record.ruleType == CalculationRuleRuleType.主たるもの && it.requirement.valueOf("グループ") == group }.map { it.code }.toSet()
                val others = others.filter { it.code in same }
                if (others.size >= limitOf(rule)) {
                    val message = "「$group」の中で算定できるのは${if (limitOf(rule) == 1) "一つ" else " ${limitOf(rule)} つ"}だけです（${others.joinToString("、") { it.name }}）"
                    problems += Judged(message, finding(rule, target.code, "主たるもの:$group", message))
                }
            }
            else -> {}
        }
        for (rule in rules.filter { it.record.ruleType == CalculationRuleRuleType.背反 && it.related != null }) {
            val other = if (rule.code == target.code) rule.related!! else if (rule.related == target.code) rule.code else continue
            val isTogether = others.any { it.code == other } || windowOf(rule.record.unit)?.let { past.count(other, it, date, null) > 0 } == true
            if (isTogether) "「${nameOf(other)}」と同時に算定できません".let { problems += Judged(it, finding(rule, target.code, "同時:$other", it)) }
        }
        // ほかのルールで条件を満たしていれば、確かめなくてよい
        additions.filterValues { it.isEmpty() }.keys.map { it.requirement.confirmation }.takeIf { null !in it }?.firstOrNull()?.let { notes += "次のことを確かめてください：$it" }
        // 加算のルールがいくつもあるときは、条件を満たしたルールの記載だけを見る
        val unused = if (additions.values.any { it.isEmpty() }) additions.filterValues { it.isNotEmpty() }.keys else emptySet()
        val written = own.filter { it.record.needsRecord || it.record.needsDocument }
            // 止めたものは、登録がないときと同じに扱う（UC-095、BR-432）
            .associateWith { if (settings.isEnabled(target.code, CalculationHintKind.記録の不足)) requirementsOf(it, RecordRequirementRole.必要な記載) else emptyList() }
        val extra = settings.wordsOf(target.code, CalculationHintKind.記録の不足)
        if (own.any { it.record.needsRecord && written[it].isNullOrEmpty() }) notes += "診療録への記載を確かめてください"
        if (own.any { it.record.needsDocument && (it.record.needsRecord || written[it].isNullOrEmpty()) }) notes += "計画書、説明書、または同意書を確かめてください"
        val lacks = (written - unused).values.flatten().filter { !records!!.has(it, extra) }.map { lackOf(it, target.code) }
        return RuleJudgement(problems.distinct(), lacks.distinct(), notes.distinct())
    }

    /** 行ったことを示す語句が、記録にあるか。あれば、職員が足した項目の「記録=…」の条件は、満たしたものとする（BR-499） */
    private fun isToldInRecords(rule: Rule) = records != null && requirementsOf(rule, RecordRequirementRole.行ったことを示す語句).any { records.has(it, settings.wordsOf(rule.code, CalculationHintKind.算定漏れのおそれ)) }

    /** 検査や記録を新しく行わなければ満たせない条件は、手がかりにしない（BR-403） */
    private fun additionFinding(rule: Rule, target: CountedProcedure, message: String, unmet: List<RuleRequirement.Term>, present: Collection<CountedProcedure>): Finding? = when {
        unmet.any { it.name in ACTS } || (rule.related != null && present.none { it.code == rule.related }) -> null
        unmet.any { it.name in DISEASES } -> diseaseFinding(rule, target)
        else -> finding(rule, target.code, "加算:${describe(unmet).ifEmpty { "年齢" }}", message)
    }

    private fun lackOf(requirement: RecordRequirement, code: String): Judged {
        val place = if (requirement.recordKind == RecordRequirementRecordKind.すべて) "記録" else requirement.recordKind.name
        val message = "${requirement.name}が、${place}に見つかりません"
        return Judged(message, Finding(CalculationHintKind.記録の不足, code, "記載:${requirement.name}", message, requirement.source, settings.roleOf(code, CalculationHintKind.記録の不足) ?: requirement.responsibleRole, requirement.calculationRuleId, requirement.id))
    }

    /** 週は日曜日から、月は 1 日から */
    private fun windowOf(unit: CalculationRuleUnit?): LocalDate? = when (unit) {
        null, CalculationRuleUnit.日 -> date
        CalculationRuleUnit.週 -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
        CalculationRuleUnit.月 -> date.withDayOfMonth(1)
        CalculationRuleUnit.入院中, CalculationRuleUnit.一連 -> null
    }

    /** 回数を数え始める日。単位では表せない期間は、条件に書く（BR-530） */
    private fun countedFrom(rule: Rule): LocalDate? = rule.requirement.periodStart(date) ?: windowOf(rule.record.unit)

    private fun checkCount(rule: Rule, target: CountedProcedure, past: PastCalculations, problems: MutableList<Judged>, notes: MutableList<String>) {
        val record = rule.record
        val from = countedFrom(rule)
        if (from == null) notes += "${record.unit}に ${record.maxCount} 回までです。回数を確かめてください"
        else {
            val before = past.count(target.code, from, date, record.countScope) + inDpc(rule, past, from)
            if (isExcess(rule, past)) notes += "${countMessage(rule, before)}。点数に入れていません"
            else if (before + target.count > record.maxCount!!) problems += Judged("${rule.requirement.valueOf(RuleRequirement.PERIOD)?.let { "${it}に" } ?: "${record.unit} "}${record.maxCount} 回までの上限を超えています", finding(rule, target.code, "回数:${rule.requirement.valueOf(RuleRequirement.PERIOD) ?: record.unit}${record.maxCount}", countMessage(rule, before)))
        }
        if (record.maxDays == null) return
        if (record.startPoint == CalculationRuleStartPoint.初回算定日) {
            val first = past.datesOf(target.code).firstOrNull()
            if (first != null && date >= first.plusDays(record.maxDays.toLong())) {
                "初めて算定した日（$first）から ${record.maxDays} 日までの期間を過ぎています".let { problems += Judged(it, finding(rule, target.code, "期間:${record.maxDays}", it)) }
            }
        } else {
            notes += "${record.startPoint ?: "起算日"}から ${record.maxDays} 日までです。期間を確かめてください"
        }
    }

    /** 前に上限まで算定していて、点数に入れないもの（BR-498） */
    private fun isExcess(rule: Rule, past: PastCalculations): Boolean {
        if (rule.record.ruleType != CalculationRuleRuleType.算定回数 || !rule.requirement.excludesExcess) return false
        val from = countedFrom(rule) ?: return false
        return past.count(rule.code, from, date, rule.record.countScope) + inDpc(rule, past, from) >= rule.record.maxCount!!
    }

    /** 退院した月の外来では、DPC の点数に含まれた月 1 回の点数を、もう算定したものとして数える（BR-531） */
    private fun inDpc(rule: Rule, past: PastCalculations, from: LocalDate): Int {
        val isMonthly = rule.record.unit == CalculationRuleUnit.月 && rule.record.maxCount == 1 && rule.requirement.valueOf(RuleRequirement.PERIOD) == null
        return if (isMonthly && "外来" in facts["入外"].orEmpty()) past.bundledCount(rule.code, from, date) else 0
    }

    private fun countMessage(rule: Rule, before: Int): String {
        val record = rule.record
        rule.requirement.valueOf(RuleRequirement.PERIOD)?.let { return "${it}に ${record.maxCount} 回までです。その間に $before 回算定しています" }
        val (unit, now) = when (record.unit) {
            CalculationRuleUnit.月 -> "月" to "今月"
            CalculationRuleUnit.週 -> "週" to "今週"
            else -> "1 日" to "今日"
        }
        val state = when {
            before >= record.maxCount!! -> "${now}は算定済みです"
            before > 0 -> "${now}は $before 回算定済みです"
            else -> "今回の分で超えます"
        }
        return "$unit ${record.maxCount} 回までです。$state"
    }

    private fun pastOf(present: Collection<CountedProcedure>, rules: List<Rule>): PastCalculations {
        val codes = present.map { it.code }.toSet() + rules.flatMap { listOfNotNull(it.code, it.related) }
        // まだ読んでいない行為の分だけを足す。行為ごとに数えるので、ほかの行為の分が入っていても、結果は変わらない
        val unread = codes - pastCodes
        if (unread.isNotEmpty()) {
            past += PastCalculations.of(patientId, unread, date, accountingId)
            pastCodes += unread
        }
        return past
    }

    /** 条件を満たすのに、まだない行為。[Suggestion.related] は、前提となる行為のコード */
    data class Suggestion(val code: String, val related: String?)

    /** ほかの項目に包括されるものも出す。0 点の項目として示すためである（BR-157） */
    fun suggestions(present: Collection<CountedProcedure>): List<Suggestion> = addable(present, null) { true }.map { Suggestion(it.code, it.related) }

    /** 職員が確かめること。[related] は、前提となる行為のコード */
    data class Confirmation(val text: String, val related: String?)

    /** 記録から判断できないことのほかは、条件を満たしている、まだない行為と、職員が確かめること（BR-496） */
    fun unconfirmed(present: Collection<CountedProcedure>): Map<String, Confirmation> =
        withoutBundled(present, addable(present, null, needsConfirmation = true) { true }).associate { it.code to Confirmation(it.requirement.confirmation!!, it.related) }

    private fun withoutBundled(present: Collection<CountedProcedure>, found: List<Rule>): List<Rule> {
        if (found.isEmpty()) return found
        val bundled = containers(present + catalog.proceduresOn(found.map { it.code }, date).values.map(::countedOnce)).keys
        return found.filter { it.code !in bundled }
    }

    private fun countedOnce(master: MedicalProcedureMaster) = CountedProcedure.of(master)

    /** 行ったことを示す語句が記録にあり、記録の種類のほかの条件も満たすのに、まだない行為（BR-402 の「算定漏れのおそれ」） */
    fun omissions(present: Collection<CountedProcedure>): Map<String, Finding> {
        val records = records ?: return emptyMap()
        val kind = CalculationHintKind.算定漏れのおそれ
        fun wordOf(rule: Rule) = if (settings.isEnabled(rule.code, kind)) requirementsOf(rule, RecordRequirementRole.行ったことを示す語句).firstOrNull { records.has(it, settings.wordsOf(rule.code, kind)) } else null
        val found = addable(present, RECORD) { wordOf(it) != null }
        if (found.isEmpty()) return emptyMap()
        // ほかの項目に包括されるものは、足しても請求できない（BR-412）
        val masters = catalog.proceduresOn(found.map { it.code }, date)
        val bundled = containers(present + found.map { rule -> countedOnce(masters.getValue(rule.code)) }).keys
        return found.filter { it.code !in bundled }.associate { rule ->
            val word = wordOf(rule)!!
            val message = "${word.name}の記載がありますが、${masters.getValue(rule.code).name}が入っていません"
            rule.code to Finding(kind, rule.code, "算定漏れ", message, word.source, settings.roleOf(rule.code, kind) ?: word.responsibleRole, rule.record.id, word.id)
        }
    }

    /** 加算のルールの条件を満たす、まだない行為。[ignored] の名前の条件は調べない */
    private fun addable(present: Collection<CountedProcedure>, ignored: String?, needsConfirmation: Boolean = false, isTarget: (Rule) -> Boolean): List<Rule> {
        val first = rulesFor(present.map { it.code }.toSet())
        val (codes, sections) = present.map { it.code }.toSet() to sectionsOf(present)
        val found = first.filter { it.record.ruleType == CalculationRuleRuleType.加算 && (it.requirement.confirmation != null) == needsConfirmation && it.code !in codes && isInAge(it.record) && it.requirement.isPossible(facts, sections) && isTarget(it) }
        val candidates = found.filter { it.code !in refusedByWard(present, found) }
        if (candidates.isEmpty()) return emptyList()
        // 候補の行為そのものにも、回数や病名のルールがある
        val rules = rulesFor(present.map { it.code }.toSet() + candidates.map { it.code })
        val past = pastOf(present, rules)
        val masters = catalog.proceduresOn(candidates.map { it.code }, date)
        val groups = mutableSetOf<String>()
        val spent = spentBefore(candidates.map { it.code }.toSet(), rules)
        return candidates.filter { it.code !in spent }.sortedWith(compareByDescending<Rule> { masters[it.code]?.points }.thenBy { it.code }).filter { rule ->
            val master = masters[rule.code] ?: return@filter false
            val target = countedOnce(master)
            // 通則の割合は、掛ける相手がなければ付けない（BR-529）
            val targets = master.rateSections?.let(::RateTargets)
            if (targets != null && present.none { it.master != null && it.master in targets }) return@filter false
            val hasUnknown = rules.any { it.code == rule.code && it.record.ruleType == CalculationRuleRuleType.時間帯 }
            val group = rules.firstOrNull { it.code == rule.code && it.record.ruleType == CalculationRuleRuleType.主たるもの }?.requirement?.valueOf("グループ")
            !hasUnknown && isMet(rule, present + target, past, rules, ignored) && judge(target, present, rules, past, ignored).problems.isEmpty() &&
                // 確かめるときは、どれに当たるかを職員が選ぶので、一つに絞らない
                (needsConfirmation || group == null || groups.add(group))
        }.distinctBy { it.code }.sortedBy { it.record.id }
    }

    /** 今月などに、もう上限まで算定したか、一緒に取れないものを算定したので、自動では付けないもの（BR-537）。回数のルールがある行為は、ルールで調べる */
    private fun spentBefore(codes: Set<String>, rules: List<Rule>): Set<String> {
        val relations = catalog.relationsOn(date) ?: return emptySet()
        val countedByRules = rules.filter { it.record.ruleType == CalculationRuleRuleType.算定回数 }.map { it.code }.toSet()
        return RelationCheck(relations, catalog, patientId, accountingId, date).spentBefore(codes, recent, countedByRules)
    }

    /** 入院料の加算のうち、今ある入院料では算定できないもの。入院料がまだなければ、どの加算も付けない（BR-518） */
    private fun refusedByWard(present: Collection<CountedProcedure>, candidates: List<Rule>): Set<String> {
        val relations = catalog.relationsOn(date) ?: return emptySet()
        val additions = relations.wardAdditionsOf(candidates.map { it.code }.toSet())
        if (additions.isEmpty()) return emptySet()
        val groups = relations.wardFeesOf(present.map { it.code }.toSet()).map { it.groupCode }.toSet()
        return additions.filterValues { all -> all.none { it.groupCode in groups } }.keys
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
        return rules.filter { it.requirement.unmet(factsOf(it.code, present, past, rules)).isEmpty() }.associate { it.code to it.related!! }
    }

    /** 包括される行為と、それを含む行為の種類 */
    fun bundles(present: Collection<CountedProcedure>): Map<String, CalculationItemBundledBy> =
        excesses(present).associateWith { CalculationItemBundledBy.回数の上限 } + containers(present).mapValues { (_, all) -> bundledBy(all.last().categoryCode) }

    private fun excesses(present: Collection<CountedProcedure>): List<String> {
        val rules = rulesFor(present.map { it.code }.toSet()).filter { rule -> rule.record.ruleType == CalculationRuleRuleType.算定回数 && rule.requirement.excludesExcess && present.any { it.code == rule.code } }
        if (rules.isEmpty()) return emptyList()
        val past = pastOf(present, rules)
        return rules.filter { isExcess(it, past) }.map { it.code }
    }

    /** 算定ルールで見ている組。一緒に取れない項目などの表（BR-505）では、二度は知らせない */
    fun knownPairs(present: Collection<CountedProcedure>): Set<Set<String>> {
        val rules = rulesFor(present.map { it.code }.toSet())
        val related = rules.filter { it.related != null && it.record.ruleType in setOf(CalculationRuleRuleType.背反, CalculationRuleRuleType.包括) }.map { setOf(it.code, it.related!!) }
        val groups = rules.filter { it.record.ruleType == CalculationRuleRuleType.主たるもの }.groupBy { it.requirement.valueOf("グループ") }.values.flatMap { group -> group.flatMap { one -> group.filter { it.code > one.code }.map { setOf(one.code, it.code) } } }
        return (related + groups).toSet() + combinedContainers(present).flatMap { (code, all) -> all.map { setOf(code, it.code) } } + rangeContainers(present, rules).flatMap { (code, all) -> all.map { setOf(code, it.code) } }
    }

    /** 算定ルールに、回数の上限がある行為 */
    fun countedByRules(present: Collection<CountedProcedure>): Set<String> = rulesFor(present.map { it.code }.toSet()).filter { it.record.ruleType == CalculationRuleRuleType.算定回数 }.map { it.code }.toSet()

    /** 包括される行為と、それを含む行為 */
    fun containers(present: Collection<CountedProcedure>): Map<String, List<MedicalProcedureMaster>> {
        val all = rulesFor(present.map { it.code }.toSet())
        val rules = all.filter { it.record.ruleType == CalculationRuleRuleType.包括 && present.any { p -> p.code == it.code } }
        val ranged = listOf(combinedContainers(present), rangeContainers(present, all), tableContainers(present)).flatMap { it.entries }.groupBy({ it.key }, { it.value }).mapValues { (_, found) -> found.flatten().distinctBy { it.code } }
        if (rules.isEmpty()) return ranged
        val past = pastOf(present, rules)
        val related = catalog.proceduresOn(rules.mapNotNull { it.related }, date)
        val paired = rules.filter { rule ->
            val code = rule.related!!
            present.any { it.code == code } || when (rule.record.unit) {
                CalculationRuleUnit.月 -> past.datesOf(code).any { date < it.plusMonths(1) }
                CalculationRuleUnit.週 -> past.datesOf(code).any { date < it.plusWeeks(1) }
                else -> past.count(code, date, date, null) > 0
            }
        }.mapNotNull { rule -> related[rule.related]?.let { rule.code to it } }.groupBy({ it.first }, { it.second })
        return (paired.keys + ranged.keys).associateWith { paired[it].orEmpty() + ranged[it].orEmpty() }
    }

    /** 検査の数でまとめて算定する項目に含まれる検査（BR-497） */
    private fun combinedContainers(present: Collection<CountedProcedure>): Map<String, List<MedicalProcedureMaster>> {
        val combined = present.filter { it.isCombined }
        return present.associate { target -> target.code to combined.filter { it.combines(target) }.mapNotNull { it.master } }.filterValues { it.isNotEmpty() }
    }

    /** 算定ルールで、施設基準を見ている行為 */
    fun checkedStandards(present: Collection<CountedProcedure>): Set<String> =
        rulesFor(present.map { it.code }.toSet()).filter { rule -> rule.requirement.terms.any { it.name == "施設基準" } }.map { it.code }.toSet()

    /** 含まれる項目の表（BR-505）で、ほかの行為を含む行為。同じ日、同じ週、同じ月の組は、前に算定した行為も見る。例外のある組は、職員が決める */
    private fun tableContainers(present: Collection<CountedProcedure>): Map<String, List<MedicalProcedureMaster>> {
        val relations = catalog.relationsOn(date) ?: return emptyMap()
        val here = present.map { it.code }.toSet()
        if (here.isEmpty()) return emptyMap()
        val found = relations.bundlesAmong(here + recent.codes).filter { pair ->
            pair.code in here && !pair.hasException &&
                (pair.other in here || (pair.period != RelationPeriod.同時 && recent.count(pair.other, ProcedureRelations.startOf(pair.period, date), date, null) > 0))
        }
        if (found.isEmpty()) return emptyMap()
        val containers = catalog.proceduresOn(found.map { it.other }, date)
        return found.mapNotNull { pair -> containers[pair.other]?.let { pair.code to it } }.groupBy({ it.first }, { it.second })
    }

    /** 今月（今週）に、ほかの日と、ほかの会計で算定した行為 */
    val recent: PastCalculations by lazy { PastCalculations.since(patientId, minOf(ProcedureRelations.startOf(RelationPeriod.月, date), ProcedureRelations.startOf(RelationPeriod.週, date)), date, accountingId) }

    /** 区分番号の範囲で、同じ会計のほかの行為を含む行為（BR-497） */
    private fun rangeContainers(present: Collection<CountedProcedure>, rules: List<Rule>): Map<String, List<MedicalProcedureMaster>> {
        val ranges = rules.filter { it.record.ruleType == CalculationRuleRuleType.範囲の包括 && present.any { p -> p.code == it.code } }
        if (ranges.isEmpty()) return emptyMap()
        val containers = catalog.proceduresOn(ranges.map { it.code }, date)
        return ranges.flatMap { rule ->
            val included = SectionRanges(rule.requirement.valueOf(RuleRequirement.INCLUDED_SECTIONS).orEmpty())
            val excepted = SectionRanges(rule.requirement.valueOf(RuleRequirement.EXCEPT_SECTIONS).orEmpty())
            val procedures = rule.requirement.codesOf(RuleRequirement.EXCEPT_PROCEDURES)
            val listed = rule.requirement.codesOf(RuleRequirement.INCLUDED_PROCEDURES)
            present.filter { it.code != rule.code && it.code !in procedures && (it.code in listed || it.section != null && it.section in included && it.section !in excepted) }.mapNotNull { target -> containers[rule.code]?.let { target.code to it } }
        }.groupBy({ it.first }, { it.second })
    }

    /** 部の全体を含む入院料（BR-519）。行為のない薬と器材は、どの部のものかで見分ける */
    fun wardFeesIncluding(present: Collection<CountedProcedure>): Map<Char, List<MedicalProcedureMaster>> {
        val fees = present.filter { it.master != null && it.categoryCode.startsWith("9") }.associateBy { it.code }
        val rules = rulesFor(present.map { it.code }.toSet()).filter { it.record.ruleType == CalculationRuleRuleType.範囲の包括 && it.code in fees }
        if (rules.isEmpty()) return emptyMap()
        return PARTS.associateWith { part -> rules.filter { SectionRanges(it.requirement.valueOf(RuleRequirement.INCLUDED_SECTIONS).orEmpty()).hasWhole(part) }.map { fees.getValue(it.code).master!! } }.filterValues { it.isNotEmpty() }
    }

    companion object {
        private val PARTS = 'B'..'N'
        private const val STANDARD = "施設基準="
        private const val SETTING = "入外="

        /** 届出の略称の数字は、全角でも半角でも同じものとする（BR-533） */
        private fun widthsOf(names: Set<String>): Set<String> =
            names.flatMap { name -> listOf(name, name.map { if (it in '0'..'9') it + ('０' - '0') else it }.joinToString(""), name.map { if (it in '０'..'９') it - ('０' - '0') else it }.joinToString("")) }.toSet()

        /** 疾患別リハビリテーション料の区分番号。1 単位を 1 回として数える */
        val REHABILITATION = setOf("H000", "H001", "H001-2", "H002", "H003")
        /** 足りない条件を表す言葉 */
        const val DISEASE = "病名"
        const val EVALUATION = "評価"
        private const val EXAMINATION = "6"
        private const val RECORD = "記録"
        private val DISEASES = setOf("病名", "病名コード", "病名の分類")
        private val ACTS = setOf("実施", RECORD)
    }

    private fun bundledBy(category: String) = when {
        category.startsWith("9") -> CalculationItemBundledBy.入院料
        category.startsWith("5") -> CalculationItemBundledBy.手術
        category.startsWith(EXAMINATION) -> CalculationItemBundledBy.まとめ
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
                own.filter { it.record.ruleType == CalculationRuleRuleType.割合 && missing(it, present, past, rules).isEmpty() }.map { it.record.ratePercent!! },
            )
        }
    }
}
