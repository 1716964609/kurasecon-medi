package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder

@GraphQLDescription("算定ナビで、記録を書く職種、または知らせる職種")
enum class ResponsibleRole { 医師, 看護師, 療法士 }

/** 算定ルールに必要な記載：役割（BR-421） */
enum class RecordRequirementRole { 必要な記載, 行ったことを示す語句 }

/** 算定ルールに必要な記載：探す記録 */
enum class RecordRequirementRecordKind { 診療録, 看護記録, リハビリ記録, 手術記録, すべて }

@GraphQLDescription("算定ルールごとの、必要な記載と、行ったことを示す語句。")
data class RecordRequirement(
    val id: Long = 0,
    @GraphQLDescription("算定ルール") val calculationRuleId: Long,
    @GraphQLDescription("役割（BR-421）") val role: RecordRequirementRole,
    @GraphQLDescription("画面に示す名前（例：「治療計画の要点」）") val name: String,
    @GraphQLDescription("探す語句。1 行に一つ書き、どれか一つがあれば見つかったとする（BR-422）") val keywords: String,
    @GraphQLDescription("探す記録") val recordKind: RecordRequirementRecordKind,
    @GraphQLDescription("書く職種（BR-413）") val responsibleRole: ResponsibleRole,
    @GraphQLDescription("根拠（通知の項目、疑義解釈の問番号）") val source: String,
)

object RecordRequirementTable : RecordTable<RecordRequirement>("record_requirement", "必要な記載") {
    val calculationRuleId = long("calculation_rule_id")
    val role = enumerationByName("role", 20, RecordRequirementRole::class)
    val name = varchar("name", 200)
    val keywords = varchar("keywords", 1000)
    val recordKind = enumerationByName("record_kind", 20, RecordRequirementRecordKind::class)
    val responsibleRole = enumerationByName("responsible_role", 10, ResponsibleRole::class)
    val sourceColumn = varchar("source", 500)

    override fun idOf(record: RecordRequirement) = record.id
    override fun read(row: ResultRow) = RecordRequirement(
        row[id],
        row[calculationRuleId],
        row[role],
        row[name],
        row[keywords],
        row[recordKind],
        row[responsibleRole],
        row[sourceColumn],
    )
    override fun write(to: UpdateBuilder<*>, record: RecordRequirement) {
        to[calculationRuleId] = record.calculationRuleId
        to[role] = record.role
        to[name] = record.name
        to[keywords] = record.keywords
        to[recordKind] = record.recordKind
        to[responsibleRole] = record.responsibleRole
        to[sourceColumn] = record.source
    }
}
