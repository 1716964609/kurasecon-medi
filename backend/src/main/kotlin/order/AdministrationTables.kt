// 実施・部門の表（docs/entity-model.md）
package com.sunlightjetrans.henrypoc.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.henrypoc.common.RecordTable
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

/** オーダーから展開した、ある時刻に行うべき一つの作業。ドメイン図の Task：状態 */
enum class TaskStatus { 未投与, 予定日超過, 実施済, スキップ }

@GraphQLDescription("オーダーから展開した、ある時刻に行うべき一つの作業。ドメイン図の Task。")
data class Task(
    val id: Long = 0,
    @GraphQLDescription("オーダー") val orderId: Long,
    @GraphQLDescription("Rp") val orderRpId: Long? = null,
    @GraphQLDescription("予定日") val scheduledDate: LocalDate,
    @GraphQLDescription("予定時刻") val scheduledTime: String? = null,
    @GraphQLDescription("時点（朝、夕など）") val timing: String? = null,
    @GraphQLDescription("状態") val status: TaskStatus,
)

object TaskTable : RecordTable<Task>("task", "オーダーから展開した、ある時刻に行うべき一つの作業") {
    val orderId = long("order_id")
    val orderRpId = long("order_rp_id").nullable()
    val scheduledDate = date("scheduled_date")
    val scheduledTime = varchar("scheduled_time", 5).nullable()
    val timing = varchar("timing", 20).nullable()
    val status = enumerationByName("status", 20, TaskStatus::class)

    override fun idOf(record: Task) = record.id
    override fun read(row: ResultRow) = Task(
        row[id],
        row[orderId],
        row[orderRpId],
        row[scheduledDate],
        row[scheduledTime],
        row[timing],
        row[status],
    )
    override fun write(to: UpdateBuilder<*>, record: Task) {
        to[orderId] = record.orderId
        to[orderRpId] = record.orderRpId
        to[scheduledDate] = record.scheduledDate
        to[scheduledTime] = record.scheduledTime
        to[timing] = record.timing
        to[status] = record.status
    }
}

/** 注射ラベル、リストバンド、ベッドネーム：種類 */
enum class BarcodeLabelKind { 注射ラベル, リストバンド, ベッドネーム }

@GraphQLDescription("注射ラベル、リストバンド、ベッドネーム。")
data class BarcodeLabel(
    val id: Long = 0,
    @GraphQLDescription("種類") val kind: BarcodeLabelKind,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("対応する投与") val taskId: Long? = null,
    @GraphQLDescription("バーコードの内容") val code: String,
    @GraphQLDescription("印刷日時") val printedAt: OffsetDateTime,
    @GraphQLDescription("無効にした日時") val invalidatedAt: OffsetDateTime? = null,
)

object BarcodeLabelTable : RecordTable<BarcodeLabel>("barcode_label", "注射ラベル、リストバンド、ベッドネーム") {
    val kind = enumerationByName("kind", 20, BarcodeLabelKind::class)
    val patientId = long("patient_id")
    val taskId = long("task_id").nullable()
    val code = varchar("code", 50)
    val printedAt = timestampWithTimeZone("printed_at")
    val invalidatedAt = timestampWithTimeZone("invalidated_at").nullable()

    override fun idOf(record: BarcodeLabel) = record.id
    override fun read(row: ResultRow) = BarcodeLabel(
        row[id],
        row[kind],
        row[patientId],
        row[taskId],
        row[code],
        row[printedAt],
        row[invalidatedAt],
    )
    override fun write(to: UpdateBuilder<*>, record: BarcodeLabel) {
        to[kind] = record.kind
        to[patientId] = record.patientId
        to[taskId] = record.taskId
        to[code] = record.code
        to[printedAt] = record.printedAt
        to[invalidatedAt] = record.invalidatedAt
    }
}

/** 1 回の実施またはスキップの記録：結果 */
enum class AdministrationRecordResult { 実施, スキップ }

@GraphQLDescription("1 回の実施またはスキップの記録。")
data class AdministrationRecord(
    val id: Long = 0,
    @GraphQLDescription("タスク") val taskId: Long,
    @GraphQLDescription("結果") val result: AdministrationRecordResult,
    @GraphQLDescription("実施者") val performerId: Long,
    @GraphQLDescription("実施日時") val performedAt: OffsetDateTime,
    @GraphQLDescription("三点認証を経たか") val verifiedByBarcode: Boolean,
    @GraphQLDescription("備考。スキップのときと認証していないときは必須") val comment: String? = null,
    @GraphQLDescription("取消日時") val canceledAt: OffsetDateTime? = null,
    @GraphQLDescription("取消の理由") val cancelReason: String? = null,
    @GraphQLDescription("取り消した職員") val canceledBy: Long? = null,
)

object AdministrationRecordTable : RecordTable<AdministrationRecord>("administration_record", "1 回の実施またはスキップの記録") {
    val taskId = long("task_id")
    val result = enumerationByName("result", 10, AdministrationRecordResult::class)
    val performerId = long("performer_id")
    val performedAt = timestampWithTimeZone("performed_at")
    val verifiedByBarcode = bool("verified_by_barcode")
    val comment = varchar("comment", 1000).nullable()
    val canceledAt = timestampWithTimeZone("canceled_at").nullable()
    val cancelReason = varchar("cancel_reason", 500).nullable()
    val canceledBy = long("canceled_by").nullable()

    override fun idOf(record: AdministrationRecord) = record.id
    override fun read(row: ResultRow) = AdministrationRecord(
        row[id],
        row[taskId],
        row[result],
        row[performerId],
        row[performedAt],
        row[verifiedByBarcode],
        row[comment],
        row[canceledAt],
        row[cancelReason],
        row[canceledBy],
    )
    override fun write(to: UpdateBuilder<*>, record: AdministrationRecord) {
        to[taskId] = record.taskId
        to[result] = record.result
        to[performerId] = record.performerId
        to[performedAt] = record.performedAt
        to[verifiedByBarcode] = record.verifiedByBarcode
        to[comment] = record.comment
        to[canceledAt] = record.canceledAt
        to[cancelReason] = record.cancelReason
        to[canceledBy] = record.canceledBy
    }
}

/** 患者が放射線や検査などの部門に来たときの受付：部門 */
enum class DepartmentReceptionDepartment { 放射, 検査 }

/** 患者が放射線や検査などの部門に来たときの受付：状態 */
enum class DepartmentReceptionStatus { 受付済, 実施済, 取消 }

@GraphQLDescription("患者が放射線や検査などの部門に来たときの受付。")
data class DepartmentReception(
    val id: Long = 0,
    @GraphQLDescription("照射または検査のオーダー") val orderId: Long,
    @GraphQLDescription("部門") val department: DepartmentReceptionDepartment,
    @GraphQLDescription("受付日時") val receivedAt: OffsetDateTime,
    @GraphQLDescription("受け付けた技師") val receivedBy: Long,
    @GraphQLDescription("実施日時") val performedAt: OffsetDateTime? = null,
    @GraphQLDescription("実施した技師") val performedBy: Long? = null,
    @GraphQLDescription("状態") val status: DepartmentReceptionStatus,
)

object DepartmentReceptionTable : RecordTable<DepartmentReception>("department_reception", "患者が放射線や検査などの部門に来たときの受付") {
    val orderId = long("order_id")
    val department = enumerationByName("department", 20, DepartmentReceptionDepartment::class)
    val receivedAt = timestampWithTimeZone("received_at")
    val receivedBy = long("received_by")
    val performedAt = timestampWithTimeZone("performed_at").nullable()
    val performedBy = long("performed_by").nullable()
    val status = enumerationByName("status", 20, DepartmentReceptionStatus::class)

    override fun idOf(record: DepartmentReception) = record.id
    override fun read(row: ResultRow) = DepartmentReception(
        row[id],
        row[orderId],
        row[department],
        row[receivedAt],
        row[receivedBy],
        row[performedAt],
        row[performedBy],
        row[status],
    )
    override fun write(to: UpdateBuilder<*>, record: DepartmentReception) {
        to[orderId] = record.orderId
        to[department] = record.department
        to[receivedAt] = record.receivedAt
        to[receivedBy] = record.receivedBy
        to[performedAt] = record.performedAt
        to[performedBy] = record.performedBy
        to[status] = record.status
    }
}

@GraphQLDescription("リハビリの実施記録。")
data class RehabilitationRecord(
    val id: Long = 0,
    @GraphQLDescription("リハビリオーダー") val orderId: Long? = null,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("療法士") val therapistId: Long,
    @GraphQLDescription("開始日時") val startedAt: OffsetDateTime,
    @GraphQLDescription("終了日時") val endedAt: OffsetDateTime,
    @GraphQLDescription("単位数") val units: Int,
    @GraphQLDescription("内容") val content: String,
    @GraphQLDescription("入院のときに選ぶ費用") val medicalProcedureMasterId: Long? = null,
    @GraphQLDescription("削除済みかどうか") val isDeleted: Boolean,
)

object RehabilitationRecordTable : RecordTable<RehabilitationRecord>("rehabilitation_record", "リハビリの実施記録") {
    val orderId = long("order_id").nullable()
    val patientId = long("patient_id")
    val therapistId = long("therapist_id")
    val startedAt = timestampWithTimeZone("started_at")
    val endedAt = timestampWithTimeZone("ended_at")
    val units = integer("units")
    val content = text("content")
    val medicalProcedureMasterId = long("medical_procedure_master_id").nullable()
    val isDeleted = bool("is_deleted")

    override fun idOf(record: RehabilitationRecord) = record.id
    override fun read(row: ResultRow) = RehabilitationRecord(
        row[id],
        row[orderId],
        row[patientId],
        row[therapistId],
        row[startedAt],
        row[endedAt],
        row[units],
        row[content],
        row[medicalProcedureMasterId],
        row[isDeleted],
    )
    override fun write(to: UpdateBuilder<*>, record: RehabilitationRecord) {
        to[orderId] = record.orderId
        to[patientId] = record.patientId
        to[therapistId] = record.therapistId
        to[startedAt] = record.startedAt
        to[endedAt] = record.endedAt
        to[units] = record.units
        to[content] = record.content
        to[medicalProcedureMasterId] = record.medicalProcedureMasterId
        to[isDeleted] = record.isDeleted
    }
}
