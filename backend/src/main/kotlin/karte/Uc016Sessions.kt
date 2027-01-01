package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.serialize
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.compoundAnd
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.less

data class SessionInput(
    val visitPurposeId: Long,
    val doctorId: Long,
    val scheduledAt: OffsetDateTime,
    @GraphQLDescription("当日の備考。この受付だけで有効（BR-031）") val patientMemo: String? = null,
    @GraphQLDescription("実日数に数えるか") val countsAsVisitDay: Boolean = true,
    @GraphQLDescription("同じ日の同じ来院目的で、もう一度受け付ける。省けば断る（BR-030）") val isRepeatVisit: Boolean? = null,
)

data class SessionView(
    val session: Session,
    val patient: Patient,
    val visitPurpose: VisitPurpose,
    val doctor: Staff,
    @GraphQLDescription("氏名の横に出す、アレルギーと感染症の注意（BR-223）") val alerts: PatientAlerts,
    @GraphQLDescription("保険資格の状態（BR-272）") val qualification: QualificationStatus,
)

object Sessions {
    fun isOn(date: LocalDate): Op<Boolean> = (SessionTable.scheduledAt greaterEq date.atJst()) and (SessionTable.scheduledAt less date.plusDays(1).atJst())

    fun on(date: LocalDate, doctorId: Long? = null, patientId: Long? = null, status: SessionStatus? = null): List<Session> = SessionTable.list {
        listOfNotNull(
            isOn(date),
            doctorId?.let { SessionTable.doctorId eq it }, patientId?.let { SessionTable.patientId eq it }, status?.let { SessionTable.status eq it },
        ).compoundAnd()
    }

    fun view(sessions: List<Session>): List<SessionView> {
        val patients = PatientTable.listByIds(sessions.map { it.patientId })
        val purposes = VisitPurposeTable.listByIds(sessions.map { it.visitPurposeId })
        val doctors = StaffTable.listByIds(sessions.map { it.doctorId })
        val alerts = Precautions.alerts(patients.keys)
        val qualifications = QualificationStatuses.of(patients.keys)
        return sessions.map {
            SessionView(
                it, patients.getValue(it.patientId), purposes.getValue(it.visitPurposeId), doctors.getValue(it.doctorId), alerts.getValue(it.patientId), qualifications.getValue(it.patientId),
            )
        }
    }
}

class SessionQuery : Query {
    @GraphQLDescription("UC-016：受付一覧。医師を渡すと、その医師の患者だけを返す")
    fun sessions(
        on: LocalDate? = null,
        doctorId: Long? = null,
        patientId: Long? = null,
        status: SessionStatus? = null,
    ): List<SessionView> = Sessions.on(on ?: AppClock.today(), doctorId, patientId, status)
        .sortedWith(compareBy({ it.scheduledAt }, { it.id })).let(Sessions::view)
}

class SessionMutation : Mutation {
    @GraphQLDescription("UC-016：外来患者を受け付ける。診療科が複数あるときは 1 件ずつ作る（BR-030）")
    fun registerSession(patientId: Long, input: SessionInput): SessionView {
        PatientTable.get(patientId)
        check(patientId, input, 0)
        return view(
            SessionTable.add(
                Session(0, patientId, input.visitPurposeId, input.doctorId, input.scheduledAt, SessionStatus.受付, input.patientMemo, input.countsAsVisitDay),
            ),
        )
    }

    @GraphQLDescription("UC-016：受付の内容を変える。診察が始まった後は、備考と実日数だけを変えられる")
    fun updateSession(id: Long, input: SessionInput): SessionView {
        val old = SessionTable.lock(id)
        val new = old.copy(
            visitPurposeId = input.visitPurposeId, doctorId = input.doctorId, scheduledAt = input.scheduledAt,
            patientMemo = input.patientMemo, countsAsVisitDay = input.countsAsVisitDay,
        )
        val isMoved = new.visitPurposeId != old.visitPurposeId || new.doctorId != old.doctorId || !new.scheduledAt.isEqual(old.scheduledAt)
        if (isMoved) {
            if (old.status != SessionStatus.受付) reject("診察が始まった受付の、日時、来院目的、担当医は変えられません")
            // 来院目的と日が同じなら、もう一度受け付けてよいことは確かめてある
            val isSameVisit = new.visitPurposeId == old.visitPurposeId && new.scheduledAt.toJstDate() == old.scheduledAt.toJstDate()
            check(old.patientId, if (isSameVisit) input.copy(isRepeatVisit = true) else input, id)
        }
        return view(SessionTable.save(new))
    }

    @GraphQLDescription("UC-016 A2：間違えた受付を取り消す。診察が始まっていれば取り消せない")
    fun cancelSession(id: Long): Boolean {
        val session = SessionTable.lock(id)
        if (session.status != SessionStatus.受付) reject("診察が始まった受付は取り消せません")
        SessionTable.remove(id)
        return true
    }

    private fun check(patientId: Long, input: SessionInput, id: Long) {
        val date = input.scheduledAt.toJstDate()
        val purpose = visitPurposeMaster.requireUsable(input.visitPurposeId, date)
        val doctor = StaffTable.get(input.doctorId)
        if (doctor.role != StaffRole.医師 || date !in doctor.employment) reject("担当医には、その日に在籍している医師を選んでください")
        serialize("session:$patientId")
        if (input.isRepeatVisit != true && Sessions.on(date, patientId = patientId).any { it.visitPurposeId == purpose.id && it.id != id }) {
            reject("この患者は、同じ日に「${purpose.name}」で受付済みです", "BR-030")
        }
    }

    private fun view(session: Session) = Sessions.view(listOf(session)).single()
}
