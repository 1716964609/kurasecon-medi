// 患者・受付の表（docs/entity-model.md）
package com.sunlightjetrans.henrypoc.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.henrypoc.common.RecordTable
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

/** 診療を受ける人。ドメイン図の Patient：性別 */
enum class PatientSex { 男, 女, 不明 }

@GraphQLDescription("診療を受ける人。ドメイン図の Patient。")
data class Patient(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("患者番号") val patientNumber: String,
    @GraphQLDescription("氏名（保険証のとおりに書く）") val name: String,
    @GraphQLDescription("読み") val kana: String,
    @GraphQLDescription("生年月日。登録時はなくてもよいが、会計の前に必要") val birthDate: LocalDate? = null,
    @GraphQLDescription("性別") val sex: PatientSex,
    @GraphQLDescription("郵便番号") val postalCode: String? = null,
    @GraphQLDescription("住所") val address: String? = null,
    @GraphQLDescription("電話番号") val phoneNumber: String? = null,
    @GraphQLDescription("備考") val note: String? = null,
    @GraphQLDescription("テスト患者かどうか") val isTest: Boolean,
    @GraphQLDescription("旧氏名（標準仕様 別紙4）") val formerName: String? = null,
    @GraphQLDescription("死亡日時（標準仕様 別紙4）") val diedAt: OffsetDateTime? = null,
)

object PatientTable : RecordTable<Patient>("patient", "診療を受ける人") {
    val medicalInstitutionId = long("medical_institution_id")
    val patientNumber = varchar("patient_number", 20)
    val name = varchar("name", 100)
    val kana = varchar("kana", 100)
    val birthDate = date("birth_date").nullable()
    val sex = enumerationByName("sex", 10, PatientSex::class)
    val postalCode = varchar("postal_code", 8).nullable()
    val address = varchar("address", 300).nullable()
    val phoneNumber = varchar("phone_number", 20).nullable()
    val note = varchar("note", 2000).nullable()
    val isTest = bool("is_test")
    val formerName = varchar("former_name", 100).nullable()
    val diedAt = timestampWithTimeZone("died_at").nullable()

    override fun idOf(record: Patient) = record.id
    override fun read(row: ResultRow) = Patient(
        row[id],
        row[medicalInstitutionId],
        row[patientNumber],
        row[name],
        row[kana],
        row[birthDate],
        row[sex],
        row[postalCode],
        row[address],
        row[phoneNumber],
        row[note],
        row[isTest],
        row[formerName],
        row[diedAt],
    )
    override fun write(to: UpdateBuilder<*>, record: Patient) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[patientNumber] = record.patientNumber
        to[name] = record.name
        to[kana] = record.kana
        to[birthDate] = record.birthDate
        to[sex] = record.sex
        to[postalCode] = record.postalCode
        to[address] = record.address
        to[phoneNumber] = record.phoneNumber
        to[note] = record.note
        to[isTest] = record.isTest
        to[formerName] = record.formerName
        to[diedAt] = record.diedAt
    }
}

@GraphQLDescription("患者のファイル（スキャンした文書、写真、動画、文書）。")
data class PatientFile(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("フォルダ") val patientFileFolderId: Long? = null,
    @GraphQLDescription("タイトル") val title: String,
    @GraphQLDescription("備考") val memo: String? = null,
    @GraphQLDescription("種類") val mimeType: String,
    @GraphQLDescription("S3 でのファイルの場所") val storageKey: String,
    @GraphQLDescription("アップロード日時") val uploadedAt: OffsetDateTime,
)

object PatientFileTable : RecordTable<PatientFile>("patient_file", "患者のファイル") {
    val patientId = long("patient_id")
    val patientFileFolderId = long("patient_file_folder_id").nullable()
    val title = varchar("title", 200)
    val memo = varchar("memo", 500).nullable()
    val mimeType = varchar("mime_type", 50)
    val storageKey = varchar("storage_key", 500)
    val uploadedAt = timestampWithTimeZone("uploaded_at")

    override fun idOf(record: PatientFile) = record.id
    override fun read(row: ResultRow) = PatientFile(
        row[id],
        row[patientId],
        row[patientFileFolderId],
        row[title],
        row[memo],
        row[mimeType],
        row[storageKey],
        row[uploadedAt],
    )
    override fun write(to: UpdateBuilder<*>, record: PatientFile) {
        to[patientId] = record.patientId
        to[patientFileFolderId] = record.patientFileFolderId
        to[title] = record.title
        to[memo] = record.memo
        to[mimeType] = record.mimeType
        to[storageKey] = record.storageKey
        to[uploadedAt] = record.uploadedAt
    }
}

/** 1 回の外来受診。受付から会計まで一貫して使う。ドメイン図の Session：状態 */
enum class SessionStatus { 受付, 診察中, 会計待, 会計済 }

@GraphQLDescription("1 回の外来受診。受付から会計まで一貫して使う。ドメイン図の Session。")
data class Session(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("来院目的") val visitPurposeId: Long,
    @GraphQLDescription("担当医") val doctorId: Long,
    @GraphQLDescription("診療日時") val scheduledAt: OffsetDateTime,
    @GraphQLDescription("状態") val status: SessionStatus,
    @GraphQLDescription("当日の患者備考") val patientMemo: String? = null,
    @GraphQLDescription("実日数に数えるか") val countsAsVisitDay: Boolean,
)

object SessionTable : RecordTable<Session>("session", "1 回の外来受診") {
    val patientId = long("patient_id")
    val visitPurposeId = long("visit_purpose_id")
    val doctorId = long("doctor_id")
    val scheduledAt = timestampWithTimeZone("scheduled_at")
    val status = enumerationByName("status", 20, SessionStatus::class)
    val patientMemo = varchar("patient_memo", 500).nullable()
    val countsAsVisitDay = bool("counts_as_visit_day")

    override fun idOf(record: Session) = record.id
    override fun read(row: ResultRow) = Session(
        row[id],
        row[patientId],
        row[visitPurposeId],
        row[doctorId],
        row[scheduledAt],
        row[status],
        row[patientMemo],
        row[countsAsVisitDay],
    )
    override fun write(to: UpdateBuilder<*>, record: Session) {
        to[patientId] = record.patientId
        to[visitPurposeId] = record.visitPurposeId
        to[doctorId] = record.doctorId
        to[scheduledAt] = record.scheduledAt
        to[status] = record.status
        to[patientMemo] = record.patientMemo
        to[countsAsVisitDay] = record.countsAsVisitDay
    }
}
