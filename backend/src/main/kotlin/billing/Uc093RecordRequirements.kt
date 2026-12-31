package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.contains
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.MASTER_EDIT
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.innerJoin
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.jdbc.selectAll

data class RecordRequirementInput(
    val calculationRuleId: Long,
    val role: RecordRequirementRole,
    @GraphQLDescription("画面に示す名前（例：「治療計画の要点」）") val name: String,
    @GraphQLDescription("探す語句。1 行に一つ書き、どれか一つがあれば見つかったとする（BR-422）") val keywords: String,
    val recordKind: RecordRequirementRecordKind,
    @GraphQLDescription("書く職種（BR-413）") val responsibleRole: ResponsibleRole,
    @GraphQLDescription("根拠（通知の項目、疑義解釈の問番号）。必ず入れる（BR-424）") val source: String,
)

@GraphQLDescription("語句が見つかった位置。start と end は、渡した文章の中の位置（end は含まない）")
data class KeywordMatch(val keyword: String, val start: Int, val end: Int)

@GraphQLDescription("文章で語句を試した結果（UC-093 手順 4・5）")
data class KeywordTrial(val found: List<KeywordMatch>, val missing: List<String>, @GraphQLDescription("広すぎるおそれのある語句（A2）") val warnings: List<String>)

object RecordRequirements {
    private const val SHORT = 2
    private const val MANY_RULES = 5

    fun ofRules(ruleIds: Collection<Long>): List<RecordRequirement> =
        if (ruleIds.isEmpty()) emptyList() else RecordRequirementTable.list { RecordRequirementTable.calculationRuleId inList ruleIds }

    fun ofRevision(revisionId: Long): List<RecordRequirement> = RecordRequirementTable.innerJoin(CalculationRuleTable, { calculationRuleId }, { id }).selectAll()
        .where { CalculationRuleTable.scoreTableRevisionId eq revisionId }.map(RecordRequirementTable::read).sortedWith(compareBy({ it.calculationRuleId }, { it.id }))

    /** ルールと合わない役割には登録できない */
    fun check(rule: CalculationRule, role: RecordRequirementRole, problems: Problems) = when (role) {
        RecordRequirementRole.必要な記載 -> problems.check(rule.needsRecord || rule.needsDocument, "BR-421") { "「必要な記載」は、記載または文書が必要なルールにだけ登録できます" }
        RecordRequirementRole.行ったことを示す語句 -> problems.check(rule.ruleType == CalculationRuleRuleType.加算, "BR-421") { "「行ったことを示す語句」は、種類が「加算」のルールにだけ登録できます" }
    }

    /** 確定した版のものは変えられない（A3） */
    private fun openRule(ruleId: Long): CalculationRule {
        val rule = CalculationRuleTable.get(ruleId)
        if (ScoreTableRevisionTable.lock(rule.scoreTableRevisionId).status != ScoreTableRevisionStatus.準備中) {
            reject("確定した版の必要な記載は変えられません。自院の書き方に合わせるときは、算定ナビの調整で語句を足してください")
        }
        return rule
    }

    fun save(id: Long?, input: RecordRequirementInput): RecordRequirement {
        val old = id?.let(RecordRequirementTable::get)
        val rule = openRule(input.calculationRuleId)
        if (old != null && old.calculationRuleId != rule.id) reject("必要な記載を、ほかのルールに移すことはできません")
        val words = SearchableText.wordsIn(input.keywords)
        val name = input.name.trim()
        validate {
            check(this, rule, input, words, name)
            val isTaken = RecordRequirementTable.exists {
                (RecordRequirementTable.calculationRuleId eq rule.id) and (RecordRequirementTable.role eq input.role) and (RecordRequirementTable.name eq name) and (RecordRequirementTable.id neq (id ?: 0))
            }
            check(!isTaken) { "同じルールに、同じ役割と名前のものがあります" }
        }
        val record = RecordRequirement(id ?: 0, rule.id, input.role, name, words.joinToString("\n"), input.recordKind, input.responsibleRole, input.source.trim())
        return if (old == null) RecordRequirementTable.add(record) else RecordRequirementTable.save(record)
    }

    private fun check(problems: Problems, rule: CalculationRule, input: RecordRequirementInput, words: List<String>, name: String) {
        check(rule, input.role, problems)
        problems.check(name.length in 1..200) { "名前を 200 文字までで入力してください" }
        problems.check(words.isNotEmpty()) { "探す語句を、1 行に一つ入力してください" }
        problems.check(words.joinToString("\n").length <= 1000) { "探す語句は、合わせて 1000 文字までにしてください" }
        problems.check(input.source.isNotBlank(), "BR-424") { "根拠（通知の項目、または疑義解釈の問番号）を入力してください" }
        problems.check(input.source.length <= 500) { "根拠は 500 文字までにしてください" }
    }

    fun remove(id: Long) {
        openRule(RecordRequirementTable.get(id).calculationRuleId)
        RecordRequirementTable.remove(id)
    }

    fun removeOf(ruleId: Long) = ofRules(listOf(ruleId)).forEach { RecordRequirementTable.remove(it.id) }

    /** 直した後のルールに合わない役割が残っていないか */
    fun checkRemaining(rule: CalculationRule) = validate { ofRules(listOf(rule.id)).map { it.role }.distinct().forEach { check(rule, it, this) } }

    /** UC-005 A1、UC-093 A1：前の版の必要な記載を、複製したルールに付ける。[pairs] は、前の版のルールと、新しい版の同じルール */
    fun copy(pairs: Map<Long, Long>) {
        val present = ofRules(pairs.values).map { Triple(it.calculationRuleId, it.role, it.name) }.toSet()
        RecordRequirementTable.addAll(ofRules(pairs.keys).map { it.copy(id = 0, calculationRuleId = pairs.getValue(it.calculationRuleId)) }.filter { Triple(it.calculationRuleId, it.role, it.name) !in present })
    }

    fun tryOn(keywords: String, text: String): KeywordTrial {
        val words = SearchableText.wordsIn(keywords)
        if (words.isEmpty()) reject("探す語句を、1 行に一つ入力してください")
        val target = SearchableText(text)
        val matches = words.associateWith(target::positionsOf)
        return KeywordTrial(
            matches.flatMap { (word, all) -> all.map { KeywordMatch(word, it.first, it.last + 1) } }.sortedBy { it.start }, matches.filterValues { it.isEmpty() }.keys.toList(),
            words.filter { it.length <= SHORT }.map { "「$it」は短いので、関係のない文にも当てはまるおそれがあります" } +
                words.mapNotNull { word -> rulesUsing(word).takeIf { it >= MANY_RULES }?.let { "「$word」は、ほかの $it 件のルールでも使っています" } },
        )
    }

    /** 語句を使っているルールの数。同じルールの前の版を二重に数えないように、版ごとに数え、多い方をとる */
    private fun rulesUsing(word: String): Int = RecordRequirementTable.innerJoin(CalculationRuleTable, { calculationRuleId }, { id }).selectAll()
        .where { RecordRequirementTable.keywords contains word }.map { RecordRequirementTable.read(it) to it[CalculationRuleTable.scoreTableRevisionId] }
        .filter { (record, _) -> SearchableText.wordsIn(record.keywords).any { SearchableText.unify(it) == SearchableText.unify(word) } }
        .groupBy({ it.second }, { it.first.calculationRuleId }).values.maxOfOrNull { it.distinct().size } ?: 0
}

class RecordRequirementQuery : Query {
    @GraphQLDescription("UC-093 手順 2：版に登録された、必要な記載と、行ったことを示す語句")
    fun recordRequirements(scoreTableRevisionId: Long): List<RecordRequirement> = RecordRequirements.ofRevision(ScoreTableRevisionTable.get(scoreTableRevisionId).id)

    @GraphQLDescription("UC-093 手順 4・5：試すための文章の、どこに語句があるか。保存はしない")
    fun tryRecordKeywords(keywords: String, text: String): KeywordTrial = RecordRequirements.tryOn(keywords, text)
}

class RecordRequirementMutation : Mutation {
    @GraphQLDescription("UC-093 手順 3・6：「準備中」の版のルールに、必要な記載を登録する。id を渡すと直す")
    fun saveRecordRequirement(id: Long? = null, input: RecordRequirementInput): RecordRequirement {
        requirePermission(MASTER_EDIT)
        return RecordRequirements.save(id, input)
    }

    @GraphQLDescription("UC-093：「準備中」の版の、必要な記載を削除する")
    fun removeRecordRequirement(id: Long): Boolean {
        requirePermission(MASTER_EDIT)
        RecordRequirements.remove(id)
        return true
    }
}
