package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Query
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.max
import org.jetbrains.exposed.v1.jdbc.select

@GraphQLDescription("資格確認の、取得した内容を除いた部分。内容は qualificationResult で見る")
data class LastQualificationCheck(val id: Long, val checkedAt: OffsetDateTime, val method: QualificationCheckMethod, @GraphQLDescription("確認したときの結果") val result: QualificationCheckResult)

data class QualificationStatus(
    @GraphQLDescription("最後の資格確認。一度もなければ空") val lastCheck: LastQualificationCheck?,
    @GraphQLDescription("保険証を最後に確認した日時。目で見て確認したものと、資格確認で一致または反映したものを含む") val insuranceConfirmedAt: OffsetDateTime?,
    @GraphQLDescription("資格を確認できていない申立てがあるか（UC-018）") val hasOpenDeclaration: Boolean,
)

/** 保険資格の状態（BR-272）。受付一覧で使うので、患者をまとめて読む */
object QualificationStatuses {
    fun of(patientId: Long): QualificationStatus = of(listOf(patientId)).getValue(patientId)

    fun of(patientIds: Collection<Long>): Map<Long, QualificationStatus> {
        val ids = patientIds.toSet()
        val checks = lastChecks(ids)
        val confirmed = lastConfirmations(ids)
        val declared = QualificationDeclarationTable.select(QualificationDeclarationTable.patientId)
            .where { (QualificationDeclarationTable.patientId inList ids) and QualificationDeclarationTable.resolvedAt.isNull() }
            .map { it[QualificationDeclarationTable.patientId] }.toSet()
        return ids.associateWith { QualificationStatus(checks[it], confirmed[it], it in declared) }
    }

    /** 患者ごとに、最後の 1 件だけを読む */
    private fun lastChecks(patientIds: Set<Long>): Map<Long, LastQualificationCheck> = with(QualificationCheckTable) {
        select(patientId, id, checkedAt, method, result).where { patientId inList patientIds }
            .withDistinctOn(patientId to SortOrder.ASC).orderBy(checkedAt to SortOrder.DESC, id to SortOrder.DESC)
            .associate { it[patientId]!! to LastQualificationCheck(it[id], it[checkedAt], it[method], it[result]) }
    }

    private fun lastConfirmations(patientIds: Set<Long>): Map<Long, OffsetDateTime> = with(InsuranceConfirmationTable) {
        val last = confirmedAt.max()
        select(patientId, last).where { (patientId inList patientIds) and (targetKind eq InsuranceConfirmationTargetKind.保険証) }
            .groupBy(patientId).associate { it[patientId] to it[last]!! }
    }
}

class QualificationStatusQuery : Query {
    @GraphQLDescription("UC-016、UC-017：患者の保険資格の状態（BR-272）。受付一覧の qualification と同じもの")
    fun patientQualificationStatus(patientId: Long): QualificationStatus {
        PatientTable.get(patientId)
        return QualificationStatuses.of(patientId)
    }
}
