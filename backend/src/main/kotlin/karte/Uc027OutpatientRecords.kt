package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.enqueue
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requireDoctor
import com.sunlightjetrans.kurasecon.medi.common.serialize
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.compoundAnd
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.neq

data class RecordInput(
    @GraphQLDescription("本文。図と写真は、患者のファイルとして保存し、本文の中に patient-file:番号 と書く") val content: String,
    val format: ClinicalDocumentFormat? = null,
)

data class DocumentRevisionView(val editedBy: Staff, val revision: ClinicalDocumentRevision)

data class OutpatientRecordView(
    val session: Session,
    val patient: Patient,
    @GraphQLDescription("今日の診療録。まだ書いていなければ空") val record: ClinicalDocument?,
    @GraphQLDescription("過去の外来診療録。新しい順に 20 件。続きは pastOutpatientRecords で見る") val pastRecords: List<ClinicalDocument>,
    @GraphQLDescription("いま編集している人の名前") val editorName: String?,
    @GraphQLDescription("自分が編集できるか。ほかの人が編集していれば、閲覧だけできる（A1）") val isEditable: Boolean,
    @GraphQLDescription("AI の下書きから作った部分があるとき、確認した人の名前（BR-073）") val aiConfirmedBy: String?,
    @GraphQLDescription("氏名の横に出す、アレルギーと感染症の注意（BR-223）") val alerts: PatientAlerts,
)

/** 本文に入れた図と写真（FR-041） */
object DocumentImages {
    private val REFERENCE = Regex("patient-file:([0-9]+)")

    fun check(content: String, patientId: Long) {
        val ids = REFERENCE.findAll(content).mapNotNull { it.groupValues[1].toLongOrNull() }.toSet()
        val files = PatientFileTable.listByIds(ids)
        for (id in ids) {
            val file = files[id]
            if (file == null || file.patientId != patientId) reject("本文に入れたファイルが、この患者のものではありません")
            if (!file.mimeType.startsWith("image/")) reject("本文に入れられるのは、図と写真だけです")
        }
    }
}

/** BR-057、BR-493：外来診療録の編集ロック。1 回の外来受診を対象にし、画面からの最後の知らせから 2 分だけ有効とする */
object OutpatientLocks {
    private const val VALID_MINUTES = 2L

    /** 自分のロックは、2 分を過ぎていても、ほかの人が取るまで有効とする */
    fun current(sessionId: Long): EditLock? = find(sessionId)?.takeIf { it.staffId == actor().staffId || it.lockedAt > AppClock.now().minusMinutes(VALID_MINUTES) }

    private fun find(sessionId: Long) = EditLockTable.list {
        (EditLockTable.targetKind eq EditLockTargetKind.診療記録) and (EditLockTable.targetId eq sessionId)
    }.singleOrNull()

    /** 取得できたか、すでに自分が持っていれば true */
    fun acquire(sessionId: Long): Boolean {
        val lock = current(sessionId)
        if (lock != null) return extend(lock)
        release(sessionId)
        EditLockTable.add(EditLock(0, EditLockTargetKind.診療記録, sessionId, actor().staffId, AppClock.now()))
        return true
    }

    /** 自分のロックなら、時刻を延ばす */
    fun extend(lock: EditLock?): Boolean {
        if (lock?.staffId != actor().staffId) return false
        EditLockTable.save(lock.copy(lockedAt = AppClock.now()))
        return true
    }

    /** ほかの人が後から取っていれば、そのロックが 2 分を過ぎていても断る。その人が書いた内容を、古い画面で消さないため */
    fun requireMine(sessionId: Long): EditLock {
        val lock = find(sessionId) ?: reject("診療録を開いてから編集してください", "BR-057")
        if (lock.staffId != actor().staffId) reject("${StaffTable.get(lock.staffId).name}が編集しています", "BR-057")
        return lock
    }

    fun release(sessionId: Long) {
        find(sessionId)?.let { EditLockTable.remove(it.id) }
    }
}

object OutpatientRecords {
    fun of(sessionId: Long): ClinicalDocument? = ClinicalDocumentTable.list {
        (ClinicalDocumentTable.sessionId eq sessionId) and ClinicalDocumentTable.clinicalDocumentTypeId.isNull() and
            (ClinicalDocumentTable.status neq ClinicalDocumentStatus.削除済)
    }.singleOrNull()

    /** 新しい順に、最大で [limit] 件 */
    fun pastOf(patientId: Long, exceptSessionId: Long, before: OffsetDateTime? = null, limit: Int = PAST_LIMIT): List<ClinicalDocument> =
        ClinicalDocumentTable.newest(ClinicalDocumentTable.performedAt, limit) {
            listOfNotNull(
                ClinicalDocumentTable.patientId eq patientId, ClinicalDocumentTable.clinicalDocumentTypeId.isNull(),
                ClinicalDocumentTable.status neq ClinicalDocumentStatus.削除済, ClinicalDocumentTable.sessionId neq exceptSessionId,
                before?.let { ClinicalDocumentTable.performedAt less it },
            ).compoundAnd()
        }

    const val PAST_LIMIT = 20

    fun view(session: Session): OutpatientRecordView {
        val lock = OutpatientLocks.current(session.id)
        val record = of(session.id)
        return OutpatientRecordView(
            session, PatientTable.get(session.patientId), record, pastOf(session.patientId, session.id),
            lock?.let { StaffTable.get(it.staffId).name }, lock?.staffId == actor().staffId, AiDrafts.confirmersOf(listOfNotNull(record?.id)).values.singleOrNull(),
            Precautions.alerts(listOf(session.patientId)).getValue(session.patientId),
        )
    }

    fun revise(document: ClinicalDocument) {
        ClinicalDocumentRevisionTable.add(ClinicalDocumentRevision(0, document.id, actor().staffId, AppClock.now(), document.content))
    }

    /** ロックを確かめた後に呼ぶ。職員の入力は未承認とし、担当医に確認を頼む（BR-059） */
    fun write(session: Session, content: String, format: ClinicalDocumentFormat?): ClinicalDocument {
        if (content.isBlank()) reject("本文を入力してください")
        DocumentImages.check(content, session.patientId)
        val old = of(session.id)
        val isDoctor = actor().isDoctor
        val status = if (isDoctor) ClinicalDocumentStatus.承認済 else ClinicalDocumentStatus.未承認
        val approver = if (isDoctor) actor().staffId else null
        val saved = if (old == null) {
            ClinicalDocumentTable.add(
                ClinicalDocument(0, session.patientId, null, session.id, null, actor().staffId, content, session.scheduledAt, status, format, approver),
            )
        } else {
            ClinicalDocumentTable.save(old.copy(content = content, format = format ?: old.format, status = status, approvedBy = approver))
        }
        revise(saved)
        if (isDoctor) {
            // 医師が編集して保存すると、職員が書いた部分も確認したことになる
            Confirmations.openOfDocument(saved.id)?.let { Confirmations.close(it, ConfirmationRequestStatus.承認済) }
        } else {
            Confirmations.requestForDocument(saved, session.doctorId, old?.content)
        }
        if (session.status == SessionStatus.会計待 || session.status == SessionStatus.会計済) enqueue(Topic.外来会計の内容変更, session.id)
        return saved
    }

    /** 今日の診療録の後ろに足す */
    fun append(session: Session, content: String, format: ClinicalDocumentFormat?): ClinicalDocument {
        val today = of(session.id)
        return write(session, listOfNotNull(today?.content, content).joinToString("\n"), today?.format ?: format)
    }

    /** 編集ロックを自分が持っている受付。ロックの時刻も延ばす（BR-493） */
    fun editable(sessionId: Long): Session {
        serialize("record:$sessionId")
        val session = SessionTable.lock(sessionId)
        OutpatientLocks.extend(OutpatientLocks.requireMine(sessionId))
        return session
    }

    fun decide(documentId: Long, isApproved: Boolean, previous: String?) {
        val document = ClinicalDocumentTable.lock(documentId)
        val decided = when {
            isApproved -> document.copy(status = ClinicalDocumentStatus.承認済, approvedBy = actor().staffId)
            previous == null -> document.copy(status = ClinicalDocumentStatus.削除済)
            else -> document.copy(content = previous, status = ClinicalDocumentStatus.承認済, approvedBy = actor().staffId)
        }
        revise(ClinicalDocumentTable.save(decided))
    }
}

class OutpatientRecordQuery : Query {
    @GraphQLDescription("UC-027：外来診療録を見る。編集ロックはかけない")
    fun outpatientRecord(sessionId: Long): OutpatientRecordView = OutpatientRecords.view(SessionTable.get(sessionId))

    @GraphQLDescription("UC-027：もっと前の外来診療録。before より前のものを、新しい順に返す")
    fun pastOutpatientRecords(sessionId: Long, before: OffsetDateTime): List<ClinicalDocument> =
        OutpatientRecords.pastOf(SessionTable.get(sessionId).patientId, sessionId, before)

    @GraphQLDescription("UC-027 BR-058、UC-028 A2：記録の変更履歴。誰が、いつ、どの内容にしたか")
    fun documentRevisions(clinicalDocumentId: Long): List<DocumentRevisionView> {
        ClinicalDocumentTable.get(clinicalDocumentId)
        val revisions = ClinicalDocumentRevisionTable.list { ClinicalDocumentRevisionTable.clinicalDocumentId eq clinicalDocumentId }
        val editors = StaffTable.listByIds(revisions.map { it.editedBy })
        return revisions.map { DocumentRevisionView(editors.getValue(it.editedBy), it) }
    }

    @GraphQLDescription("UC-027 A4、UC-046 A1：職員が変更した診療録と傷病名の、確認の依頼。一覧に出す内容も返す（BR-275）")
    fun confirmationRequests(doctorId: Long? = null, status: ConfirmationRequestStatus = ConfirmationRequestStatus.未確認): List<ConfirmationRequestView> = Confirmations.view(
        ConfirmationRequestTable.list {
            listOfNotNull(ConfirmationRequestTable.status eq status, doctorId?.let { ConfirmationRequestTable.doctorId eq it }).compoundAnd()
        },
    )
}

class OutpatientRecordMutation : Mutation {
    @GraphQLDescription("UC-027：患者の今日の診療録を開き、編集ロックをかける。医師が開くと「診察中」になる")
    fun openOutpatientRecord(sessionId: Long): OutpatientRecordView {
        serialize("record:$sessionId")
        val session = SessionTable.lock(sessionId)
        if (!OutpatientLocks.acquire(sessionId)) return OutpatientRecords.view(session)
        val starts = session.status == SessionStatus.受付 && actor().isDoctor
        return OutpatientRecords.view(if (starts) SessionTable.save(session.copy(status = SessionStatus.診察中)) else session)
    }

    @GraphQLDescription("UC-027 BR-493：診療録の画面が開いている間、30 秒ごとに呼び、自分の編集ロックを延ばす。自分のロックがもうなければ、何も変えずに false を返す")
    fun keepOutpatientRecordOpen(sessionId: Long): Boolean {
        serialize("record:$sessionId")
        SessionTable.get(sessionId)
        return OutpatientLocks.extend(OutpatientLocks.current(sessionId))
    }

    @GraphQLDescription("UC-027：編集をやめ、編集ロックを外す")
    fun closeOutpatientRecord(sessionId: Long): Boolean {
        SessionTable.get(sessionId)
        OutpatientLocks.requireMine(sessionId)
        OutpatientLocks.release(sessionId)
        return true
    }

    @GraphQLDescription("UC-027：今日の診療録を保存する。職員が保存したものは「未承認」になり、担当医に確認の依頼が届く（A4）")
    fun saveOutpatientRecord(sessionId: Long, input: RecordInput): ClinicalDocument {
        val session = OutpatientRecords.editable(sessionId)
        return OutpatientRecords.write(session, input.content, input.format)
    }

    @GraphQLDescription("UC-027 A2：過去の診療録を、今日の診療録の後ろに複製する")
    fun quoteRecord(sessionId: Long, clinicalDocumentId: Long): ClinicalDocument {
        val session = OutpatientRecords.editable(sessionId)
        val source = ClinicalDocumentTable.get(clinicalDocumentId)
        validate {
            check(source.patientId == session.patientId) { "ほかの患者の記録は引用できません" }
            check(source.status != ClinicalDocumentStatus.削除済) { "削除した記録は引用できません" }
        }
        return OutpatientRecords.append(session, source.content, source.format)
    }

    @GraphQLDescription("UC-027 A3：テンプレートの内容を、今日の診療録の後ろに入れる")
    fun insertRecordTemplate(sessionId: Long, recordTemplateId: Long): ClinicalDocument {
        val session = OutpatientRecords.editable(sessionId)
        return OutpatientRecords.append(session, RecordTemplateTable.get(recordTemplateId).content, null)
    }

    @GraphQLDescription("UC-027：診察を終えて送信する。「会計待」になり、内容が会計に取り込まれる（BR-060）")
    fun finishConsultation(sessionId: Long): OutpatientRecordView {
        requireDoctor("診察終了")
        val session = OutpatientRecords.editable(sessionId)
        val record = OutpatientRecords.of(sessionId)
        validate {
            check(session.status == SessionStatus.診察中) { "診察中の患者だけを、診察終了にできます" }
            check(record != null) { "診療録を書いてから、診察を終えてください" }
            check(record?.status != ClinicalDocumentStatus.未承認, "BR-059") { "職員が代行入力した内容を、承認するか破棄してください" }
        }
        val saved = SessionTable.save(session.copy(status = SessionStatus.会計待))
        OutpatientLocks.release(sessionId)
        enqueue(Topic.診察終了, sessionId)
        return OutpatientRecords.view(saved)
    }

    @GraphQLDescription("UC-027 A4、UC-046 A1：職員の変更を承認する（isApproved = true）か、破棄して変更前に戻す")
    fun decideConfirmation(id: Long, isApproved: Boolean): ConfirmationRequestView = Confirmations.view(Confirmations.decide(id, isApproved))
}
