package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.limitWaiting
import com.sunlightjetrans.kurasecon.medi.common.rehearse
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.tryToSerialize
import com.sunlightjetrans.kurasecon.medi.karte.ClinicalDocumentStatus
import com.sunlightjetrans.kurasecon.medi.karte.ClinicalDocumentTable
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientDiseaseStatus
import com.sunlightjetrans.kurasecon.medi.karte.PatientDiseaseTable
import com.sunlightjetrans.kurasecon.medi.karte.Session
import com.sunlightjetrans.kurasecon.medi.karte.SessionStatus
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import com.sunlightjetrans.kurasecon.medi.order.AdministrationRecord
import com.sunlightjetrans.kurasecon.medi.order.AdministrationRecordResult
import com.sunlightjetrans.kurasecon.medi.order.AdministrationRecordTable
import com.sunlightjetrans.kurasecon.medi.order.DepartmentReception
import com.sunlightjetrans.kurasecon.medi.order.DepartmentReceptionDepartment
import com.sunlightjetrans.kurasecon.medi.order.DepartmentReceptionStatus
import com.sunlightjetrans.kurasecon.medi.order.DepartmentReceptionTable
import com.sunlightjetrans.kurasecon.medi.order.OrderKind
import com.sunlightjetrans.kurasecon.medi.order.OrderStatus
import com.sunlightjetrans.kurasecon.medi.order.OrderTable
import com.sunlightjetrans.kurasecon.medi.order.Orders
import com.sunlightjetrans.kurasecon.medi.order.TaskStatus
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.slf4j.LoggerFactory

@GraphQLDescription("外来の 1 回の受診の、算定の手がかり（UC-090）")
data class SessionHints(
    @GraphQLDescription("この診療日に、算定ナビを使っているか。使っていなければ、欄を出さない（NFR-056）") val isEnabled: Boolean,
    @GraphQLDescription("いまの内容で調べられたか。false なら「今は調べられません」と示す（A4）") val isAvailable: Boolean,
    @GraphQLDescription("示してよい順（BR-407）。解消と見送りも含む") val hints: List<CalculationHintView>,
)

/** 診察の途中の内容で会計を試算し、足りないものを手がかりにする（UC-090） */
object SessionHintTrials {
    private val log = LoggerFactory.getLogger(SessionHintTrials::class.java)
    private const val STATEMENT_MILLIS = 2000
    private const val LOCK_MILLIS = 500

    fun hintsOf(sessionId: Long) = CalculationHintTable.list { CalculationHintTable.sessionId eq sessionId }

    fun refresh(session: Session): SessionHints {
        val date = session.scheduledAt.toJstDate()
        if (!HintStart.isStartedOn(date)) return SessionHints(isEnabled = false, isAvailable = false, hints = emptyList())
        // 診察が始まるまでは、調べるものがない。受付の取消（UC-016 A2）も妨げない
        if (session.status == SessionStatus.受付) return SessionHints(isEnabled = true, isAvailable = false, hints = emptyList())
        // 前の試算が終わっていなければ、待たずにやめる（Q-410）
        val problems = if (tryToSerialize("hint:${session.id}")) tryOut(session) else null
        if (problems != null) {
            CalculationHints.sync(hintsOf(session.id), problems) { problem, finding ->
                CalculationHint(
                    0, session.patientId, session.id, null, date, null, finding.key, finding.kind, problem.severity, finding.procedureCode, finding.ruleId, finding.requirementId,
                    finding.message.take(AccountingWork.MAX_MESSAGE), finding.source, finding.role, CalculationHintStatus.表示中, shownAt = AppClock.now(), institutionHintRuleId = finding.institutionRuleId,
                )
            }
        }
        return SessionHints(isEnabled = true, isAvailable = problems != null, hints = CalculationHints.view(hintsOf(session.id)))
    }

    /** 手順 2：いまの内容で会計を試算し、必ず元に戻す（NFR-052）。失敗したら null を返し、リクエストは続ける（A4） */
    private fun tryOut(session: Session): List<Problem>? = try {
        rehearse {
            limitWaiting(STATEMENT_MILLIS, LOCK_MILLIS)
            assumeDone(session)
            OutpatientAccountings.calculateForTrial(session)
        }
    } catch (e: Exception) {
        // 例外の文には、患者の情報が入ることがある（NFR-022）
        log.warn("算定の手がかりを調べられなかった：session={}, 種類={}", session.id, e.javaClass.simpleName)
        null
    }

    /** BR-411：承認を待っているものは承認され、まだ実施していないものは、今日実施したことにする */
    internal fun assumeDone(session: Session) {
        val date = session.scheduledAt.toJstDate()
        ClinicalDocumentTable.list { (ClinicalDocumentTable.sessionId eq session.id) and (ClinicalDocumentTable.status eq ClinicalDocumentStatus.未承認) }
            .forEach { ClinicalDocumentTable.overwrite(it.copy(status = ClinicalDocumentStatus.承認済)) }
        PatientDiseaseTable.list { (PatientDiseaseTable.patientId eq session.patientId) and (PatientDiseaseTable.status eq PatientDiseaseStatus.未承認) }
            .forEach { PatientDiseaseTable.overwrite(it.copy(status = PatientDiseaseStatus.承認済)) }
        val administrations = OutpatientAccountings.administrationsOf(session)
        val orders = (OrderTable.list { OrderTable.sessionId eq session.id } + administrations.map { it.order }).distinctBy { it.id }
        orders.filter { it.status == OrderStatus.未承認 }.forEach { OrderTable.overwrite(it.copy(status = OrderStatus.未受諾)) }
        assumeImaged(session, date)
        AdministrationRecordTable.addAll(
            administrations.filter { (it.record == null || it.record.canceledAt != null) && it.task.status != TaskStatus.スキップ && it.order.status !in Orders.CLOSED }.distinctBy { it.task.id }
                .map { AdministrationRecord(0, it.task.id, AdministrationRecordResult.実施, session.doctorId, session.scheduledAt, true) },
        )
    }

    private fun assumeImaged(session: Session, date: LocalDate) {
        val waiting = OutpatientAccountings.syncsOf(session.id).filter { it.order.kind == OrderKind.照射 && it.order.startDate == date && it.order.status !in Orders.CLOSED && it.performedOn == null }
        DepartmentReceptionTable.addAll(waiting.map { DepartmentReception(0, it.order.id, DepartmentReceptionDepartment.放射, session.scheduledAt, session.doctorId, session.scheduledAt, session.doctorId, DepartmentReceptionStatus.実施済) })
    }
}

class CalculationHintQuery : Query {
    @GraphQLDescription("UC-090 手順 8、UC-091 手順 5：1 回の受診、または 1 回の入院の手がかり。解消と見送りも含む。算定ナビを使っていなければ空")
    fun calculationHints(sessionId: Long? = null, hospitalizationId: Long? = null): List<CalculationHintView> {
        if ((sessionId == null) == (hospitalizationId == null)) reject("受診か入院の、どちらか一つを選んでください")
        val hints = if (sessionId != null) {
            SessionHintTrials.hintsOf(SessionTable.get(sessionId).id)
        } else {
            val stay = HospitalizationTable.get(hospitalizationId!!)
            CalculationHintTable.list { CalculationHintTable.hospitalizationId eq stay.id }
        }
        return if (HintStart.date() == null) emptyList() else CalculationHints.view(hints)
    }
}

class CalculationHintMutation : Mutation {
    @GraphQLDescription("UC-090 手順 2・3・6：いまの内容で会計を試算し、手がかりを直す。診療録、オーダー、傷病名を保存した後に、画面が呼ぶ。会計には何も残さない")
    fun refreshCalculationHints(sessionId: Long): SessionHints = SessionHintTrials.refresh(SessionTable.get(sessionId))

    @GraphQLDescription("UC-090 A1、UC-091 A1：答えを選んで、手がかりを見送る（BR-408）")
    fun answerCalculationHint(id: Long, answer: CalculationHintAnswer): CalculationHintView = CalculationHints.view(listOf(CalculationHints.answer(id, answer))).single()
}
