package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.MASTER_EDIT
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.deleteWhere

@GraphQLDescription("一緒に取れない二つの項目")
data class ExclusionRow(
    val procedureCode: String, val otherCode: String, val period: RelationPeriod, @GraphQLDescription("どちらを算定するか") val kept: ProcedureExclusionKept,
    @GraphQLDescription("条件によっては、両方を算定できるか") val hasException: Boolean = false, val source: String? = null,
)

@GraphQLDescription("ほかの項目を含む項目。含まれる項目は、グループで指す")
data class BundleRow(val procedureCode: String, val period: RelationPeriod, val groupCode: String, val source: String? = null)

@GraphQLDescription("グループに入る項目")
data class BundleMemberRow(val groupCode: String, val procedureCode: String, val hasException: Boolean = false)

data class CountLimitRow(
    val procedureCode: String, @GraphQLDescription("日、週、月、3月、2週、入院中、患者 など") val unit: String, val maxCount: Int, val hasException: Boolean = false, val source: String? = null,
)

@GraphQLDescription("入院料と、一緒に算定できる加算のグループ")
data class WardFeeRow(val procedureCode: String, val groupCode: String)

@GraphQLDescription("グループに入る、入院料の加算")
data class WardAdditionRow(val groupCode: String, val procedureCode: String, @GraphQLDescription("同じ値の加算どうしは、一つだけを算定する") val choice: String? = null)

data class ProcedureRelationFiles(
    val scoreTableRevisionId: Long,
    val exclusions: List<ExclusionRow> = emptyList(),
    val bundles: List<BundleRow> = emptyList(),
    val bundleMembers: List<BundleMemberRow> = emptyList(),
    val countLimits: List<CountLimitRow> = emptyList(),
    val wardFees: List<WardFeeRow> = emptyList(),
    val wardAdditions: List<WardAdditionRow> = emptyList(),
    @GraphQLDescription("大きい表を分けて送るときの、2 回目より後か。false なら、その版の表を初めから入れ直す") val continues: Boolean = false,
)

/** 一緒に取れない項目、含まれる項目、回数の表の登録。「準備中」の版だけを変えられる（BR-505） */
class ProcedureRelationImport(private val files: ProcedureRelationFiles) {
    fun register(): ScoreTableRevision {
        val revision = ScoreTableRevisionTable.lock(files.scoreTableRevisionId)
        if (revision.status == ScoreTableRevisionStatus.確定) reject("確定した版の表は変えられません。新しい版に登録してください", "BR-505")
        validate {
            files.exclusions.firstOrNull { it.procedureCode == it.otherCode }?.let { add("${it.procedureCode}：同じ項目どうしは登録できません", "BR-505") }
            files.countLimits.firstOrNull { !CountUnit.isKnown(it.unit) }?.let { add("${it.procedureCode}：回数の単位「${it.unit}」は使えません", "BR-505") }
        }
        if (!files.continues) clear(revision.id)
        ProcedureExclusionTable.addAll(files.exclusions.map { ProcedureExclusion(0, revision.id, it.procedureCode, it.otherCode, it.period, it.kept, it.hasException, it.source) })
        ProcedureBundleTable.addAll(files.bundles.map { ProcedureBundle(0, revision.id, it.procedureCode, it.period, it.groupCode, it.source) })
        ProcedureBundleMemberTable.addAll(files.bundleMembers.map { ProcedureBundleMember(0, revision.id, it.groupCode, it.procedureCode, it.hasException) })
        ProcedureCountLimitTable.addAll(files.countLimits.map { ProcedureCountLimit(0, revision.id, it.procedureCode, it.unit, it.maxCount, it.hasException, it.source) })
        ProcedureWardFeeTable.addAll(files.wardFees.map { ProcedureWardFee(0, revision.id, it.procedureCode, it.groupCode) })
        ProcedureWardAdditionTable.addAll(files.wardAdditions.map { ProcedureWardAddition(0, revision.id, it.groupCode, it.procedureCode, it.choice) })
        return ScoreTableRevisionTable.save(revision.copy(hasRelations = true))
    }

    private fun clear(revisionId: Long) {
        ProcedureExclusionTable.deleteWhere { scoreTableRevisionId eq revisionId }
        ProcedureBundleTable.deleteWhere { scoreTableRevisionId eq revisionId }
        ProcedureBundleMemberTable.deleteWhere { scoreTableRevisionId eq revisionId }
        ProcedureCountLimitTable.deleteWhere { scoreTableRevisionId eq revisionId }
        ProcedureWardFeeTable.deleteWhere { scoreTableRevisionId eq revisionId }
        ProcedureWardAdditionTable.deleteWhere { scoreTableRevisionId eq revisionId }
    }
}

class ProcedureRelationMutation : Mutation {
    @GraphQLDescription("UC-004：一緒に取れない項目、含まれる項目、回数の表を、「準備中」の版に登録する。登録しない版は、前の版の表を使い続ける")
    fun importProcedureRelations(files: ProcedureRelationFiles): ScoreTableRevision {
        requirePermission(MASTER_EDIT)
        return ProcedureRelationImport(files).register()
    }
}
