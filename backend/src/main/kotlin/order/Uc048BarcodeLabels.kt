package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationView
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import java.security.SecureRandom
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.notInList
import org.jetbrains.exposed.v1.jdbc.update

@GraphQLDescription("1 枚のラベルに印字する内容。バーコードの絵は、code から画面で作る")
data class LabelSheet(
    val kind: BarcodeLabelKind,
    val patient: Patient,
    @GraphQLDescription("入院中のときだけ") val stay: HospitalizationView?,
    @GraphQLDescription("注射ラベルのときの、対応する投与") val task: TaskView?,
    @GraphQLDescription("印刷したラベル。プレビューのときは空") val label: BarcodeLabel?,
    @GraphQLDescription("すでに印刷した、使えるラベルがあるか") val isAlreadyPrinted: Boolean,
)

object BarcodeLabels {
    private val random = SecureRandom()

    fun preview(kind: BarcodeLabelKind, patientId: Long, date: LocalDate, taskIds: List<Long>?): List<LabelSheet> {
        val patient = PatientTable.get(patientId)
        val stay = Hospitalizations.view(HospitalizationTable.list { (HospitalizationTable.patientId eq patientId) and (HospitalizationTable.status inList Hospitalizations.STAYING) }).firstOrNull()
        val printed = BarcodeLabelTable.list {
            (BarcodeLabelTable.patientId eq patientId) and (BarcodeLabelTable.kind eq kind) and BarcodeLabelTable.invalidatedAt.isNull()
        }
        if (kind != BarcodeLabelKind.注射ラベル) {
            requireUsed(kind, patientId, stay != null)
            return listOf(LabelSheet(kind, patient, stay, null, null, printed.isNotEmpty()))
        }
        val labeled = printed.mapNotNull { it.taskId }.toSet()
        val tasks = Tasks.list(date, date, patientId = patientId).filter { it.task.status == TaskStatus.未投与 && (taskIds == null || it.task.id in taskIds) }
        if (taskIds != null && tasks.size != taskIds.distinct().size) reject("選んだ投与の中に、$date のラベルを印刷できないものがあります")
        return tasks.map { LabelSheet(kind, patient, stay, it, null, it.task.id in labeled) }
    }

    /** ベッドネームは入院中の患者だけ。リストバンドは、外来で注射をする患者にも使う */
    private fun requireUsed(kind: BarcodeLabelKind, patientId: Long, isStaying: Boolean) {
        if (isStaying) return
        if (kind == BarcodeLabelKind.ベッドネーム) reject("ベッドネームは、入院中の患者だけに印刷できます")
        val hasInjection = OrderTable.exists { (OrderTable.patientId eq patientId) and (OrderTable.kind eq OrderKind.注射) and (OrderTable.status notInList Orders.CLOSED) }
        if (!hasInjection) reject("入院中か、注射のオーダーがある患者だけに印刷できます")
    }

    fun print(kind: BarcodeLabelKind, patientId: Long, date: LocalDate, taskIds: List<Long>?): List<LabelSheet> {
        val sheets = preview(kind, patientId, date, taskIds)
        if (sheets.isEmpty()) reject("$date に印刷する投与がありません")
        val labels = sheets.map { BarcodeLabel(0, kind, patientId, it.task?.task?.id, newCode(kind), AppClock.now()) }
        BarcodeLabelTable.addAll(labels)
        val saved = BarcodeLabelTable.list { BarcodeLabelTable.code inList labels.map { it.code } }.associateBy { it.code }
        return sheets.zip(labels) { sheet, label -> sheet.copy(label = saved.getValue(label.code)) }
    }

    /** 患者番号などを含めず、読み取っても意味の分からない番号にする */
    private fun newCode(kind: BarcodeLabelKind): String {
        val head = when (kind) {
            BarcodeLabelKind.注射ラベル -> "I"
            BarcodeLabelKind.リストバンド -> "W"
            BarcodeLabelKind.ベッドネーム -> "B"
        }
        return head + "%016X".format(random.nextLong())
    }

    /** BR-122：オーダーを変更、取消したときは全部、中止したときは止めた投与のラベルを使えなくする */
    fun invalidate(orderId: Long, from: LocalDate? = null, rpId: Long? = null) {
        val tasks = TaskTable.list { TaskTable.orderId eq orderId }
            .filter { (from == null || it.scheduledDate >= from) && (rpId == null || it.orderRpId == rpId) }.map { it.id }
        if (tasks.isEmpty()) return
        BarcodeLabelTable.update({ (BarcodeLabelTable.taskId inList tasks) and BarcodeLabelTable.invalidatedAt.isNull() }) { it[invalidatedAt] = AppClock.now() }
    }
}

class BarcodeLabelQuery : Query {
    @GraphQLDescription("UC-048：印刷する前の確認。注射ラベルは、その日の投与 1 回ごとに 1 枚になる。日付を省けば今日")
    fun labelPreview(kind: BarcodeLabelKind, patientId: Long, date: LocalDate? = null, taskIds: List<Long>? = null): List<LabelSheet> =
        BarcodeLabels.preview(kind, patientId, date ?: AppClock.today(), taskIds)
}

class BarcodeLabelMutation : Mutation {
    @GraphQLDescription("UC-048：ラベルを作る。返した内容を画面から印刷する")
    fun printLabels(kind: BarcodeLabelKind, patientId: Long, date: LocalDate? = null, taskIds: List<Long>? = null): List<LabelSheet> =
        BarcodeLabels.print(kind, patientId, date ?: AppClock.today(), taskIds)
}
