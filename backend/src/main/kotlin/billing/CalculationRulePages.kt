package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.contains
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMaster
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import com.sunlightjetrans.kurasecon.medi.order.ProcedureSearch
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.alias
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.select

@GraphQLDescription("算定ルールの 1 ページ")
data class CalculationRulePage(
    @GraphQLDescription("絞った後の全体の件数") val total: Int,
    val rows: List<CalculationRuleRow>,
)

@GraphQLDescription("算定ルールと、その行為")
data class CalculationRuleRow(
    val rule: CalculationRule,
    @GraphQLDescription("対象の行為") val procedure: MedicalProcedureMaster,
    @GraphQLDescription("前提となる行為か、相手側の行為") val relatedProcedure: MedicalProcedureMaster?,
)

/** 版のルールを、絞って、並べて、1 ページ分だけ読む（BR-546） */
object CalculationRulePages {
    private const val MAX_SIZE = 100

    /** 探すためだけの列。ルールを読むたびに運ばないように、CalculationRuleTable には入れない */
    private object SearchColumn : Table("calculation_rule") {
        val id = long("id")
        val searchText = text("search_text").nullable()
    }

    private val rules = CalculationRuleTable
    private val target = MedicalProcedureMasterTable.alias("target")
    private val other = MedicalProcedureMasterTable.alias("other")
    private val text = SearchColumn.alias("text")
    private val section = target[MedicalProcedureMasterTable.sectionCode]

    fun page(revisionId: Long, page: Int, size: Int, keyword: String?, ruleType: CalculationRuleRuleType?, needsRecordOrDocument: Boolean?): CalculationRulePage {
        validate {
            check(page >= 0) { "ページの番号は 0 以上にしてください" }
            check(size in 1..MAX_SIZE) { "1 ページの件数は 1～$MAX_SIZE にしてください" }
        }
        val conditions = listOfNotNull(
            rules.scoreTableRevisionId eq revisionId, ruleType?.let { rules.ruleType eq it },
            if (needsRecordOrDocument == true) (rules.needsRecord eq true) or (rules.needsDocument eq true) else null,
        ) + ProcedureSearch.normalize(keyword.orEmpty()).split(' ').filter { it.isNotEmpty() }.map(::matches)
        val found = rules.join(target, JoinType.INNER, rules.medicalProcedureMasterId, target[MedicalProcedureMasterTable.id])
            .join(other, JoinType.LEFT, rules.relatedProcedureId, other[MedicalProcedureMasterTable.id])
            .join(text, JoinType.INNER, rules.id, text[SearchColumn.id])
            .select(rules.id).where(conditions.reduce { all, next -> all and next })
        val total = found.count().toInt()
        // 番号は重ならないので、並びはいつも一つに決まる
        val ids = found.orderBy(section to SortOrder.ASC_NULLS_LAST, rules.ruleType to SortOrder.ASC, rules.id to SortOrder.ASC).limit(size).offset(page.toLong() * size).map { it[rules.id] }
        val records = rules.listByIds(ids)
        val procedures = MedicalProcedureMasterTable.listByIds(records.values.flatMap { listOfNotNull(it.medicalProcedureMasterId, it.relatedProcedureId) })
        return CalculationRulePage(total, ids.map(records::getValue).map { rule -> CalculationRuleRow(rule, procedures.getValue(rule.medicalProcedureMasterId), rule.relatedProcedureId?.let(procedures::getValue)) })
    }

    /** [word] は、そろえた後の文字。区分番号は大文字で入っている */
    private fun matches(word: String): Op<Boolean> = listOf(target, other).flatMap { procedure ->
        listOf(procedure[MedicalProcedureMasterTable.searchText] contains word, procedure[MedicalProcedureMasterTable.sectionCode] contains word.uppercase())
    }.fold<Op<Boolean>, Op<Boolean>>(text[SearchColumn.searchText] contains word) { all, next -> all or next }
}
