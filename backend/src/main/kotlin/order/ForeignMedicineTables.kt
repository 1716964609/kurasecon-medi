// 海外の薬の表（docs/kurasecon-medi-gaikokujin-v1.0.md の 6 章）
package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

@GraphQLDescription("院内の辞書にある、薬剤師が確かめた海外の薬（UC-100）。")
data class ForeignMedicine(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("国と地域") val country: String,
    @GraphQLDescription("箱に書かれた商品名") val name: String,
    @GraphQLDescription("箱に書かれた一般名") val genericName: String? = null,
    @GraphQLDescription("承認番号（BR-461）") val approvalNumber: String? = null,
    @GraphQLDescription("剤形") val dosageForm: String? = null,
    @GraphQLDescription("伝統薬か") val isTraditional: Boolean,
    @GraphQLDescription("確かめた資料") val sourceName: String,
    @GraphQLDescription("資料の URL") val sourceUrl: String? = null,
    @GraphQLDescription("確かめた薬剤師") val checkedBy: Long,
    @GraphQLDescription("確かめた日") val checkedOn: LocalDate,
)

object ForeignMedicineTable : RecordTable<ForeignMedicine>("foreign_medicine", "辞書の海外の薬") {
    val medicalInstitutionId = long("medical_institution_id")
    val country = varchar("country", 50)
    val name = varchar("name", 300)
    val genericName = varchar("generic_name", 300).nullable()
    val approvalNumber = varchar("approval_number", 50).nullable()
    val dosageForm = varchar("dosage_form", 50).nullable()
    val isTraditional = bool("is_traditional")
    val sourceName = varchar("source_name", 300)
    val sourceUrl = varchar("source_url", 500).nullable()
    val checkedBy = long("checked_by")
    val checkedOn = date("checked_on")

    override fun idOf(record: ForeignMedicine) = record.id
    override fun read(row: ResultRow) = ForeignMedicine(
        row[id],
        row[medicalInstitutionId],
        row[country],
        row[name],
        row[genericName],
        row[approvalNumber],
        row[dosageForm],
        row[isTraditional],
        row[sourceName],
        row[sourceUrl],
        row[checkedBy],
        row[checkedOn],
    )
    override fun write(to: UpdateBuilder<*>, record: ForeignMedicine) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[country] = record.country
        to[name] = record.name
        to[genericName] = record.genericName
        to[approvalNumber] = record.approvalNumber
        to[dosageForm] = record.dosageForm
        to[isTraditional] = record.isTraditional
        to[sourceName] = record.sourceName
        to[sourceUrl] = record.sourceUrl
        to[checkedBy] = record.checkedBy
        to[checkedOn] = record.checkedOn
    }
}

@GraphQLDescription("海外の薬の成分。二つ以上あることもある（UC-100）。")
data class ForeignMedicineIngredient(
    val id: Long = 0,
    @GraphQLDescription("海外の薬") val foreignMedicineId: Long,
    @GraphQLDescription("成分の国際的な一般名（INN）。伝統薬では生薬の名前") val name: String,
    @GraphQLDescription("1 単位あたりの含量") val strength: String? = null,
    @GraphQLDescription("同じ成分の採用薬。薬剤師が選ぶ") val facilityMedicineId: Long? = null,
    /** 表にはない。画面に返すときに入れる */
    @GraphQLDescription("同じ成分の採用薬の名前") val facilityMedicineName: String? = null,
)

object ForeignMedicineIngredientTable : RecordTable<ForeignMedicineIngredient>("foreign_medicine_ingredient", "海外の薬の成分") {
    val foreignMedicineId = long("foreign_medicine_id")
    val name = varchar("name", 200)
    val strength = varchar("strength", 50).nullable()
    val facilityMedicineId = long("facility_medicine_id").nullable()

    override fun idOf(record: ForeignMedicineIngredient) = record.id
    override fun read(row: ResultRow) = ForeignMedicineIngredient(row[id], row[foreignMedicineId], row[name], row[strength], row[facilityMedicineId])
    override fun write(to: UpdateBuilder<*>, record: ForeignMedicineIngredient) {
        to[foreignMedicineId] = record.foreignMedicineId
        to[name] = record.name
        to[strength] = record.strength
        to[facilityMedicineId] = record.facilityMedicineId
    }
}

/** 患者が飲んでいる海外の薬：状態（BR-462） */
enum class PatientForeignMedicineStatus { 確認待ち, 患者確認済, 確認済, 成分不明 }

@GraphQLDescription("患者が飲んでいる海外の薬（UC-100）。")
data class PatientForeignMedicine(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("辞書の薬。成分が不明なら空") val foreignMedicineId: Long? = null,
    @GraphQLDescription("写真") val photoFileId: Long? = null,
    @GraphQLDescription("写真から読んだ文字。または、手で入力した名前") val readText: String? = null,
    @GraphQLDescription("患者が言った飲み方と目的") val usageByPatient: String? = null,
    @GraphQLDescription("状態（BR-462）") val status: PatientForeignMedicineStatus,
    @GraphQLDescription("患者が確かめた日時") val patientConfirmedAt: OffsetDateTime? = null,
    @GraphQLDescription("確かめた薬剤師") val checkedBy: Long? = null,
    @GraphQLDescription("薬剤師が確かめた日時") val checkedAt: OffsetDateTime? = null,
    @GraphQLDescription("飲み終わった日") val endedOn: LocalDate? = null,
)

object PatientForeignMedicineTable : RecordTable<PatientForeignMedicine>("patient_foreign_medicine", "患者の海外の薬") {
    val patientId = long("patient_id")
    val foreignMedicineId = long("foreign_medicine_id").nullable()
    val photoFileId = long("photo_file_id").nullable()
    val readText = varchar("read_text", 2000).nullable()
    val usageByPatient = varchar("usage_by_patient", 500).nullable()
    val status = enumerationByName("status", 20, PatientForeignMedicineStatus::class)
    val patientConfirmedAt = timestampWithTimeZone("patient_confirmed_at").nullable()
    val checkedBy = long("checked_by").nullable()
    val checkedAt = timestampWithTimeZone("checked_at").nullable()
    val endedOn = date("ended_on").nullable()

    override fun idOf(record: PatientForeignMedicine) = record.id
    override fun read(row: ResultRow) = PatientForeignMedicine(
        row[id],
        row[patientId],
        row[foreignMedicineId],
        row[photoFileId],
        row[readText],
        row[usageByPatient],
        row[status],
        row[patientConfirmedAt],
        row[checkedBy],
        row[checkedAt],
        row[endedOn],
    )
    override fun write(to: UpdateBuilder<*>, record: PatientForeignMedicine) {
        to[patientId] = record.patientId
        to[foreignMedicineId] = record.foreignMedicineId
        to[photoFileId] = record.photoFileId
        to[readText] = record.readText
        to[usageByPatient] = record.usageByPatient
        to[status] = record.status
        to[patientConfirmedAt] = record.patientConfirmedAt
        to[checkedBy] = record.checkedBy
        to[checkedAt] = record.checkedAt
        to[endedOn] = record.endedOn
    }
}
