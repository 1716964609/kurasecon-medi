// 一緒に取れない項目、含まれる項目、回数の表（docs/entity-model.md）
package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder

/** 二つの項目を見比べる期間。「同時」は、同じ会計の中だけ */
enum class RelationPeriod(internal val label: String) { 日("同じ日に"), 月("同じ月に"), 同時("同時に"), 週("同じ週に") }

/** 一緒に取れない組の、どちらを算定するか */
enum class ProcedureExclusionKept { この項目, 相手, どちらか }

data class ProcedureExclusion(
    val id: Long = 0, val scoreTableRevisionId: Long, val procedureCode: String, val otherCode: String, val period: RelationPeriod,
    val kept: ProcedureExclusionKept, val hasException: Boolean, val source: String? = null,
)

object ProcedureExclusionTable : RecordTable<ProcedureExclusion>("procedure_exclusion", "一緒に取れない項目") {
    val scoreTableRevisionId = long("score_table_revision_id")
    val procedureCode = varchar("procedure_code", 9)
    val otherCode = varchar("other_code", 9)
    val period = enumerationByName("period", 4, RelationPeriod::class)
    val kept = enumerationByName("kept", 5, ProcedureExclusionKept::class)
    val hasException = bool("has_exception")
    val sourceColumn = varchar("source", 200).nullable()

    override fun idOf(record: ProcedureExclusion) = record.id
    override fun read(row: ResultRow) = ProcedureExclusion(row[id], row[scoreTableRevisionId], row[procedureCode], row[otherCode], row[period], row[kept], row[hasException], row[sourceColumn])
    override fun write(to: UpdateBuilder<*>, record: ProcedureExclusion) {
        to[scoreTableRevisionId] = record.scoreTableRevisionId
        to[procedureCode] = record.procedureCode
        to[otherCode] = record.otherCode
        to[period] = record.period
        to[kept] = record.kept
        to[hasException] = record.hasException
        to[sourceColumn] = record.source
    }
}

data class ProcedureBundle(val id: Long = 0, val scoreTableRevisionId: Long, val procedureCode: String, val period: RelationPeriod, val groupCode: String, val source: String? = null)

object ProcedureBundleTable : RecordTable<ProcedureBundle>("procedure_bundle", "ほかの項目を含む項目") {
    val scoreTableRevisionId = long("score_table_revision_id")
    val procedureCode = varchar("procedure_code", 9)
    val period = enumerationByName("period", 4, RelationPeriod::class)
    val groupCode = varchar("group_code", 20)
    val sourceColumn = varchar("source", 200).nullable()

    override fun idOf(record: ProcedureBundle) = record.id
    override fun read(row: ResultRow) = ProcedureBundle(row[id], row[scoreTableRevisionId], row[procedureCode], row[period], row[groupCode], row[sourceColumn])
    override fun write(to: UpdateBuilder<*>, record: ProcedureBundle) {
        to[scoreTableRevisionId] = record.scoreTableRevisionId
        to[procedureCode] = record.procedureCode
        to[period] = record.period
        to[groupCode] = record.groupCode
        to[sourceColumn] = record.source
    }
}

data class ProcedureBundleMember(val id: Long = 0, val scoreTableRevisionId: Long, val groupCode: String, val procedureCode: String, val hasException: Boolean)

object ProcedureBundleMemberTable : RecordTable<ProcedureBundleMember>("procedure_bundle_member", "含まれる項目") {
    val scoreTableRevisionId = long("score_table_revision_id")
    val groupCode = varchar("group_code", 20)
    val procedureCode = varchar("procedure_code", 9)
    val hasException = bool("has_exception")

    override fun idOf(record: ProcedureBundleMember) = record.id
    override fun read(row: ResultRow) = ProcedureBundleMember(row[id], row[scoreTableRevisionId], row[groupCode], row[procedureCode], row[hasException])
    override fun write(to: UpdateBuilder<*>, record: ProcedureBundleMember) {
        to[scoreTableRevisionId] = record.scoreTableRevisionId
        to[groupCode] = record.groupCode
        to[procedureCode] = record.procedureCode
        to[hasException] = record.hasException
    }
}

data class ProcedureCountLimit(val id: Long = 0, val scoreTableRevisionId: Long, val procedureCode: String, val unit: String, val maxCount: Int, val hasException: Boolean, val source: String? = null)

object ProcedureCountLimitTable : RecordTable<ProcedureCountLimit>("procedure_count_limit", "回数の上限") {
    val scoreTableRevisionId = long("score_table_revision_id")
    val procedureCode = varchar("procedure_code", 9)
    val unit = varchar("unit", 20)
    val maxCount = integer("max_count")
    val hasException = bool("has_exception")
    val sourceColumn = varchar("source", 200).nullable()

    override fun idOf(record: ProcedureCountLimit) = record.id
    override fun read(row: ResultRow) = ProcedureCountLimit(row[id], row[scoreTableRevisionId], row[procedureCode], row[unit], row[maxCount], row[hasException], row[sourceColumn])
    override fun write(to: UpdateBuilder<*>, record: ProcedureCountLimit) {
        to[scoreTableRevisionId] = record.scoreTableRevisionId
        to[procedureCode] = record.procedureCode
        to[unit] = record.unit
        to[maxCount] = record.maxCount
        to[hasException] = record.hasException
        to[sourceColumn] = record.source
    }
}

/** 入院料と、一緒に算定できる加算のグループ（BR-512） */
data class ProcedureWardFee(val id: Long = 0, val scoreTableRevisionId: Long, val procedureCode: String, val groupCode: String)

object ProcedureWardFeeTable : RecordTable<ProcedureWardFee>("procedure_ward_fee", "入院料の加算のグループ") {
    val scoreTableRevisionId = long("score_table_revision_id")
    val procedureCode = varchar("procedure_code", 9)
    val groupCode = varchar("group_code", 20)

    override fun idOf(record: ProcedureWardFee) = record.id
    override fun read(row: ResultRow) = ProcedureWardFee(row[id], row[scoreTableRevisionId], row[procedureCode], row[groupCode])
    override fun write(to: UpdateBuilder<*>, record: ProcedureWardFee) {
        to[scoreTableRevisionId] = record.scoreTableRevisionId
        to[procedureCode] = record.procedureCode
        to[groupCode] = record.groupCode
    }
}

/** グループに入る加算。[choice] が同じものどうしは、一つだけを算定する */
data class ProcedureWardAddition(val id: Long = 0, val scoreTableRevisionId: Long, val groupCode: String, val procedureCode: String, val choice: String? = null)

object ProcedureWardAdditionTable : RecordTable<ProcedureWardAddition>("procedure_ward_addition", "入院料の加算") {
    val scoreTableRevisionId = long("score_table_revision_id")
    val groupCode = varchar("group_code", 20)
    val procedureCode = varchar("procedure_code", 9)
    val choice = varchar("choice", 10).nullable()

    override fun idOf(record: ProcedureWardAddition) = record.id
    override fun read(row: ResultRow) = ProcedureWardAddition(row[id], row[scoreTableRevisionId], row[groupCode], row[procedureCode], row[choice])
    override fun write(to: UpdateBuilder<*>, record: ProcedureWardAddition) {
        to[scoreTableRevisionId] = record.scoreTableRevisionId
        to[groupCode] = record.groupCode
        to[procedureCode] = record.procedureCode
        to[choice] = record.choice
    }
}
