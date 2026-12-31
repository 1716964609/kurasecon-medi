package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.enqueue
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.IdentityProvider
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientAlerts
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.Precautions
import com.sunlightjetrans.kurasecon.medi.karte.StaffTable
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.eq

@GraphQLDescription("BR-127：リストバンドまたはベッドネームから開く、患者の認証画面")
data class WristbandView(
    val patient: Patient,
    val alerts: PatientAlerts,
    @GraphQLDescription("今日の投与") val tasks: List<TaskView>,
    @GraphQLDescription("実施者の認証の期限。認証していないか、切れていれば空") val performerVerifiedUntil: OffsetDateTime?,
)

@GraphQLDescription("A1：スキャンできないときに、手で入れる内容")
data class ManualAdministrationInput(
    @GraphQLDescription("患者番号。完全に一致しなければならない（BR-128）") val patientNumber: String,
    val rpNumber: Int,
    @GraphQLDescription("スキャンできない理由（BR-129）") val reason: String,
    @GraphQLDescription("実施した日時。省けば、いま") val performedAt: OffsetDateTime? = null,
)

object Administrations {
    private const val VALID_MINUTES = 5L

    /** 実施者の認証の期限。切れていれば null（BR-124） */
    fun verifiedUntil(): OffsetDateTime? = StaffTable.get(actor().staffId).performerVerifiedAt?.plusMinutes(VALID_MINUTES)?.takeIf { AppClock.now() < it }

    private fun requireVerifiedPerformer() {
        verifiedUntil() ?: reject("実施者の認証が切れています。パスワードを入力してください", "BR-124")
    }

    /** 実施できる投与だけを返す */
    private fun requireReady(task: Task, performedAt: OffsetDateTime): TaskView {
        val view = Tasks.view(task)
        val stoppedFrom = view.rp?.rp?.discontinuedFrom
        validate {
            check(view.order.status == OrderStatus.有効) { "オーダーが「${view.order.status}」なので、実施できません" }
            check(stoppedFrom == null || task.scheduledDate < stoppedFrom) { "この投与は中止されています" }
            check(task.status == TaskStatus.未投与) { "この投与は、すでに「${task.status}」です" }
            check(task.scheduledDate == performedAt.toJstDate(), "BR-123") { "日付が一致しません。この投与の予定日は ${task.scheduledDate} です" }
        }
        return view
    }

    /** 手順 3、4 */
    private fun checkPatient(view: TaskView, code: String) {
        val label = labelOf(code)
        if (label.kind != BarcodeLabelKind.リストバンド) reject("患者のリストバンドを読み取ってください")
        if (label.patientId != view.patient.id) reject("患者が一致しません。投薬を止めて、原因を調べてください", "BR-123")
    }

    /** 手順 5、6。ラベルは投与 1 回ごとに作るので、同じ投与なら、薬剤、用量、用法もオーダーと同じである */
    private fun checkLabel(view: TaskView, code: String) {
        val label = labelOf(code)
        if (label.kind != BarcodeLabelKind.注射ラベル) reject("注射ラベルを読み取ってください")
        if (label.patientId != view.patient.id) reject("患者が一致しません。投薬を止めて、原因を調べてください", "BR-123")
        if (label.invalidatedAt != null) reject("ラベルの期限が切れています。新しいラベルを印刷してください", "BR-122")
        val labeled = TaskTable.get(label.taskId!!)
        if (labeled.orderRpId != view.task.orderRpId) reject("薬剤が一致しません。投薬を止めて、原因を調べてください", "BR-123")
        if (labeled.scheduledDate != view.task.scheduledDate) reject("日付が一致しません。このラベルは ${labeled.scheduledDate} の分です", "BR-123")
        if (labeled.id != view.task.id) reject("時間が一致しません。このラベルは ${labeled.scheduledTime ?: labeled.timing} の分です", "BR-123")
    }

    private fun labelOf(code: String): BarcodeLabel = BarcodeLabelTable.list { BarcodeLabelTable.code eq code }.singleOrNull() ?: reject("このバーコードは登録されていません")

    /** オーダーの変更や取消と、同時に行われないようにする */
    fun lock(taskId: Long): Task {
        OrderTable.lock(TaskTable.get(taskId).orderId)
        return TaskTable.lock(taskId)
    }

    /** 投薬の前に、読み取ったものを一つずつ確かめる。何も記録しない */
    fun verify(taskId: Long, wristbandCode: String, labelCode: String?): TaskView {
        val task = TaskTable.get(taskId)
        requireVerifiedPerformer()
        val view = requireReady(task, AppClock.now())
        checkPatient(view, wristbandCode)
        if (labelCode != null) checkLabel(view, labelCode)
        return view
    }

    fun administer(taskId: Long, wristbandCode: String, labelCode: String): TaskView {
        val task = lock(taskId)
        verify(taskId, wristbandCode, labelCode)
        return finish(task, AppClock.now(), verifiedByBarcode = true, comment = null)
    }

    /** A1 */
    fun administerManually(taskId: Long, input: ManualAdministrationInput): TaskView {
        val task = lock(taskId)
        requireVerifiedPerformer()
        val performedAt = input.performedAt ?: AppClock.now()
        val view = requireReady(task, performedAt)
        if (input.patientNumber != view.patient.patientNumber) reject("患者番号が一致しません", "BR-128")
        if (input.rpNumber != view.rp?.rp?.rpNumber) reject("Rp 番号が一致しません", "BR-123")
        if (input.reason.isBlank()) reject("バーコードの認証をしていない理由を入力してください", "BR-129")
        if (performedAt > AppClock.now()) reject("実施した日時が、いまより後です", "BR-128")
        return finish(task, performedAt, verifiedByBarcode = false, comment = input.reason)
    }

    private fun finish(task: Task, performedAt: OffsetDateTime, verifiedByBarcode: Boolean, comment: String?): TaskView {
        val done = TaskTable.save(task.copy(status = TaskStatus.実施済))
        record(done, performedAt, verifiedByBarcode, comment)
        return Tasks.view(done)
    }

    /** 実施を記録し、会計に知らせる（BR-125） */
    fun record(task: Task, performedAt: OffsetDateTime, verifiedByBarcode: Boolean, comment: String?) {
        val record = AdministrationRecordTable.add(AdministrationRecord(0, task.id, AdministrationRecordResult.実施, actor().staffId, performedAt, verifiedByBarcode, comment))
        enqueue(Topic.投与の実施, record.id)
    }

    fun openFrom(code: String): WristbandView {
        val label = labelOf(code)
        if (label.kind == BarcodeLabelKind.注射ラベル) reject("リストバンドまたはベッドネームを読み取ってください")
        val today = AppClock.today()
        return WristbandView(
            PatientTable.get(label.patientId), Precautions.alerts(listOf(label.patientId)).getValue(label.patientId), Tasks.list(today, today, patientId = label.patientId), verifiedUntil(),
        )
    }
}

class AdministrationQuery : Query {
    @GraphQLDescription("UC-049 BR-127：リストバンドまたはベッドネームのバーコードから、その患者の認証画面を開く")
    fun patientByWristband(code: String): WristbandView = Administrations.openFrom(code)

    @GraphQLDescription("UC-049：患者と、注射ラベルが、投与の予定と一致するかを確かめる。labelCode を省けば、患者だけを確かめる")
    fun verifyAdministration(taskId: Long, wristbandCode: String, labelCode: String? = null): TaskView = Administrations.verify(taskId, wristbandCode, labelCode)
}

class AdministrationMutation(private val identityProvider: IdentityProvider) : Mutation {
    @GraphQLDescription("UC-049：実施者が自分のパスワードを入力する。認証の期限を返す（BR-124）")
    fun verifyPerformer(password: String): OffsetDateTime {
        if (!identityProvider.checkPassword(actor().email, password)) reject("パスワードが正しくありません")
        StaffTable.overwrite(StaffTable.lock(actor().staffId).copy(performerVerifiedAt = AppClock.now()))
        return Administrations.verifiedUntil()!!
    }

    @GraphQLDescription("UC-049：三点認証をして、実施を記録する")
    fun administer(taskId: Long, wristbandCode: String, labelCode: String): TaskView = Administrations.administer(taskId, wristbandCode, labelCode)

    @GraphQLDescription("UC-049 A1：スキャンできないときに、患者番号と Rp 番号を手で入れて、実施を記録する")
    fun administerManually(taskId: Long, input: ManualAdministrationInput): TaskView = Administrations.administerManually(taskId, input)
}
