package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Query
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.select

@GraphQLDescription("続きを読む位置。すでに読んだ中で、最後の受付の日時と番号")
data class SessionPositionInput(val scheduledAt: OffsetDateTime, val id: Long)

data class PatientSession(
    val session: Session,
    val visitPurpose: VisitPurpose,
    val doctor: Staff,
    @GraphQLDescription("外来診療録があるか。破棄したものは数えない") val hasRecord: Boolean,
)

data class PatientSessions(
    @GraphQLDescription("新しい順") val sessions: List<PatientSession>,
    @GraphQLDescription("続きがあるか。あれば、最後の受付の日時と番号を after に渡す") val hasMore: Boolean,
)

object SessionHistory {
    private const val MAX_LIMIT = 100

    /** 新しい順の受付と、続きがあるか */
    fun page(patientId: Long, after: SessionPositionInput?, limit: Int): Pair<List<Session>, Boolean> {
        val size = limit.coerceIn(1, MAX_LIMIT)
        // 続きがあるかを知るために、1 件多く読む
        val found = SessionTable.newest(SessionTable.scheduledAt, size + 1) {
            val mine = SessionTable.patientId eq patientId
            if (after == null) mine else mine and ((SessionTable.scheduledAt less after.scheduledAt) or ((SessionTable.scheduledAt eq after.scheduledAt) and (SessionTable.id less after.id)))
        }
        return found.take(size) to (found.size > size)
    }

    fun of(patientId: Long, after: SessionPositionInput?, limit: Int): PatientSessions {
        val (shown, hasMore) = page(patientId, after, limit)
        val purposes = VisitPurposeTable.listByIds(shown.map { it.visitPurposeId })
        val doctors = StaffTable.listByIds(shown.map { it.doctorId })
        val recorded = recordedAmong(shown.map { it.id })
        return PatientSessions(shown.map { PatientSession(it, purposes.getValue(it.visitPurposeId), doctors.getValue(it.doctorId), it.id in recorded) }, hasMore)
    }

    /** 外来診療録がある受付。本文は読まない */
    private fun recordedAmong(sessionIds: List<Long>): Set<Long> = ClinicalDocumentTable.select(ClinicalDocumentTable.sessionId).where {
        (ClinicalDocumentTable.sessionId inList sessionIds) and ClinicalDocumentTable.clinicalDocumentTypeId.isNull() and (ClinicalDocumentTable.status neq ClinicalDocumentStatus.削除済)
    }.mapNotNull { it[ClinicalDocumentTable.sessionId] }.toSet()
}

class PatientSessionQuery : Query {
    @GraphQLDescription("UC-027、UC-028：患者の外来の受付。過去のものも、これからのものも、新しい順に返す。limit は 100 件まで")
    fun patientSessions(patientId: Long, after: SessionPositionInput? = null, limit: Int = 20): PatientSessions {
        PatientTable.get(patientId)
        return SessionHistory.of(patientId, after, limit)
    }
}
