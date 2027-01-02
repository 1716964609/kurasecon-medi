package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

/** 病棟の配置図：置くものの種類 */
enum class WardPlanItemKind { 病室, ナースステーション, その他 }

/** 病棟の配置図。[wardId] は、病棟の最初の版の番号（BR-277）。[isUsed] が false なら、自動の並びに戻してある */
data class WardPlanRecord(
    val id: Long = 0,
    val medicalInstitutionId: Long,
    val wardId: Long,
    val columns: Int,
    val rows: Int,
    val isUsed: Boolean,
    val version: Int,
    val savedAt: OffsetDateTime,
    val savedBy: Long,
)

object WardPlanTable : RecordTable<WardPlanRecord>("ward_plan", "病棟の配置図") {
    val medicalInstitutionId = long("medical_institution_id")
    val wardId = long("ward_id")
    val columnCount = integer("column_count")
    val rowCount = integer("row_count")
    val isUsed = bool("is_used")
    val version = integer("version")
    val savedAt = timestampWithTimeZone("saved_at")
    val savedBy = long("saved_by")

    override fun idOf(record: WardPlanRecord) = record.id
    override fun read(row: ResultRow) = WardPlanRecord(
        row[id],
        row[medicalInstitutionId],
        row[wardId],
        row[columnCount],
        row[rowCount],
        row[isUsed],
        row[version],
        row[savedAt],
        row[savedBy],
    )
    override fun write(to: UpdateBuilder<*>, record: WardPlanRecord) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[wardId] = record.wardId
        to[columnCount] = record.columns
        to[rowCount] = record.rows
        to[isUsed] = record.isUsed
        to[version] = record.version
        to[savedAt] = record.savedAt
        to[savedBy] = record.savedBy
    }
}

/** 配置図に置いたもの。左上の升目を 0, 0 とする。[roomId] は、病室の最初の版の番号（BR-277） */
data class WardPlanItemRecord(
    val id: Long = 0,
    val wardPlanId: Long,
    val kind: WardPlanItemKind,
    val roomId: Long? = null,
    val label: String? = null,
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

object WardPlanItemTable : RecordTable<WardPlanItemRecord>("ward_plan_item", "配置図に置いたもの") {
    val wardPlanId = long("ward_plan_id")
    val kind = enumerationByName("kind", 20, WardPlanItemKind::class)
    val roomId = long("room_id").nullable()
    val label = varchar("label", 20).nullable()
    val x = integer("x")
    val y = integer("y")
    val width = integer("width")
    val height = integer("height")

    override fun idOf(record: WardPlanItemRecord) = record.id
    override fun read(row: ResultRow) = WardPlanItemRecord(
        row[id],
        row[wardPlanId],
        row[kind],
        row[roomId],
        row[label],
        row[x],
        row[y],
        row[width],
        row[height],
    )
    override fun write(to: UpdateBuilder<*>, record: WardPlanItemRecord) {
        to[wardPlanId] = record.wardPlanId
        to[kind] = record.kind
        to[roomId] = record.roomId
        to[label] = record.label
        to[x] = record.x
        to[y] = record.y
        to[width] = record.width
        to[height] = record.height
    }
}
