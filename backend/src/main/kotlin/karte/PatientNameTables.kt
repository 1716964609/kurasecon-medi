// 氏名の表記の表（docs/kurasecon-medi-gaikokujin-v1.0.md の 6 章）
package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

/** 氏名の表記：種類（BR-454） */
enum class PatientNameKind { ローマ字, 漢字, 読み, 通称, 以前の氏名 }

/** 氏名の表記：確かめたもの */
enum class PatientNameSource { 在留カード, 旅券, 保険の資格確認, ほかの身分証, 本人の申し出 }

@GraphQLDescription("患者の氏名の、公式の氏名のほかの表記（UC-099）。")
data class PatientName(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("種類（BR-454）") val kind: PatientNameKind,
    @GraphQLDescription("表記") val name: String,
    @GraphQLDescription("確かめたもの") val source: PatientNameSource,
    @GraphQLDescription("確かめた職員") val confirmedBy: Long,
    @GraphQLDescription("確かめた日時") val confirmedAt: OffsetDateTime,
)

object PatientNameTable : RecordTable<PatientName>("patient_name", "氏名の表記") {
    val patientId = long("patient_id")
    val kind = enumerationByName("kind", 20, PatientNameKind::class)
    val name = varchar("name", 200)
    val confirmedWith = enumerationByName("source", 30, PatientNameSource::class)
    val confirmedBy = long("confirmed_by")
    val confirmedAt = timestampWithTimeZone("confirmed_at")

    override fun idOf(record: PatientName) = record.id
    override fun read(row: ResultRow) = PatientName(row[id], row[patientId], row[kind], row[name], row[confirmedWith], row[confirmedBy], row[confirmedAt])
    override fun write(to: UpdateBuilder<*>, record: PatientName) {
        to[patientId] = record.patientId
        to[kind] = record.kind
        to[name] = record.name
        to[confirmedWith] = record.source
        to[confirmedBy] = record.confirmedBy
        to[confirmedAt] = record.confirmedAt
    }
}
