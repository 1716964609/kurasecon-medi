// 医療機関・アカウントの表（docs/entity-model.md）
package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

@GraphQLDescription("医療機関そのもの。テナントの単位でもある（医療機関、施設ID）。")
data class MedicalInstitution(
    val id: Long = 0,
    @GraphQLDescription("医療機関番号") val institutionCode: String,
    @GraphQLDescription("医療機関名") val name: String,
    @GraphQLDescription("住所") val address: String,
    @GraphQLDescription("電話番号") val phoneNumber: String,
    @GraphQLDescription("労災保険指定機関番号") val accidentInsuranceCode: String? = null,
    @GraphQLDescription("非課税の医療機関かどうか（労災の単価が異なる）") val isTaxExempt: Boolean,
    @GraphQLDescription("非課税の適用開始日") val taxExemptFrom: LocalDate? = null,
    @GraphQLDescription("医療機関の責任者") val administratorName: String? = null,
    @GraphQLDescription("リフィル処方を使うか") val isRefillEnabled: Boolean,
    @GraphQLDescription("予定時刻から何分過ぎたら、予定超過の印を付けるか（BR-126）") val overdueAfterMinutes: Int? = null,
    @GraphQLDescription("直近 1 年間の救急搬送の受入件数。入院しなかった場合を含む。看護必要度の指数に使う（BR-139）") val annualAmbulanceCount: Int? = null,
    @GraphQLDescription("外来の会計で最初に印刷する帳票。読点で区切る（UC-061）") val outpatientDocuments: String,
    @GraphQLDescription("0 円の入院の請求書を印刷しないか（BR-191）") val skipsZeroInvoice: Boolean,
    @GraphQLDescription("算定ナビを使い始める日。空なら使わない（NFR-056）") val hintStartedOn: LocalDate? = null,
)

object MedicalInstitutionTable : RecordTable<MedicalInstitution>("medical_institution", "医療機関そのもの") {
    val institutionCode = varchar("institution_code", 10)
    val name = varchar("name", 200)
    val address = varchar("address", 300)
    val phoneNumber = varchar("phone_number", 20)
    val accidentInsuranceCode = varchar("accident_insurance_code", 20).nullable()
    val isTaxExempt = bool("is_tax_exempt")
    val taxExemptFrom = date("tax_exempt_from").nullable()
    val administratorName = varchar("administrator_name", 100).nullable()
    val isRefillEnabled = bool("is_refill_enabled")
    val overdueAfterMinutes = integer("overdue_after_minutes").nullable()
    val annualAmbulanceCount = integer("annual_ambulance_count").nullable()
    val outpatientDocuments = varchar("outpatient_documents", 200)
    val skipsZeroInvoice = bool("skips_zero_invoice")
    val hintStartedOn = date("hint_started_on").nullable()

    override fun idOf(record: MedicalInstitution) = record.id
    override fun read(row: ResultRow) = MedicalInstitution(
        row[id],
        row[institutionCode],
        row[name],
        row[address],
        row[phoneNumber],
        row[accidentInsuranceCode],
        row[isTaxExempt],
        row[taxExemptFrom],
        row[administratorName],
        row[isRefillEnabled],
        row[overdueAfterMinutes],
        row[annualAmbulanceCount],
        row[outpatientDocuments],
        row[skipsZeroInvoice],
        row[hintStartedOn],
    )
    override fun write(to: UpdateBuilder<*>, record: MedicalInstitution) {
        to[institutionCode] = record.institutionCode
        to[name] = record.name
        to[address] = record.address
        to[phoneNumber] = record.phoneNumber
        to[accidentInsuranceCode] = record.accidentInsuranceCode
        to[isTaxExempt] = record.isTaxExempt
        to[taxExemptFrom] = record.taxExemptFrom
        to[administratorName] = record.administratorName
        to[isRefillEnabled] = record.isRefillEnabled
        to[overdueAfterMinutes] = record.overdueAfterMinutes
        to[annualAmbulanceCount] = record.annualAmbulanceCount
        to[outpatientDocuments] = record.outpatientDocuments
        to[skipsZeroInvoice] = record.skipsZeroInvoice
        to[hintStartedOn] = record.hintStartedOn
    }
}

/** 病棟：病棟の種別 */
enum class WardWardType { 一般, 療養, 地域包括ケア, 回復期リハ, 障害者施設等, 緩和ケア, 精神, その他 }

@GraphQLDescription("病棟。")
data class Ward(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("病棟名") val name: String,
    @GraphQLDescription("地域包括ケアの対象かどうか") val isCommunityCare: Boolean,
    @GraphQLDescription("病棟の種別") val wardType: WardWardType,
    @GraphQLDescription("DPC の対象病棟かどうか") val isDpc: Boolean,
    @GraphQLDescription("開始日") val validFrom: LocalDate? = null,
    @GraphQLDescription("終了日") val validTo: LocalDate? = null,
    @GraphQLDescription("最初の版の番号。最初の版では空。内容や名前を変えても、同じ病棟の版はこの番号が同じになる（BR-277）") val firstVersionId: Long? = null,
)

object WardTable : RecordTable<Ward>("ward", "病棟") {
    val medicalInstitutionId = long("medical_institution_id")
    val name = varchar("name", 100)
    val isCommunityCare = bool("is_community_care")
    val wardType = enumerationByName("ward_type", 50, WardWardType::class)
    val isDpc = bool("is_dpc")
    val validFrom = date("valid_from").nullable()
    val validTo = date("valid_to").nullable()
    val firstVersionId = long("first_version_id").nullable()

    override fun idOf(record: Ward) = record.id
    override fun read(row: ResultRow) = Ward(
        row[id],
        row[medicalInstitutionId],
        row[name],
        row[isCommunityCare],
        row[wardType],
        row[isDpc],
        row[validFrom],
        row[validTo],
        row[firstVersionId],
    )
    override fun write(to: UpdateBuilder<*>, record: Ward) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[name] = record.name
        to[isCommunityCare] = record.isCommunityCare
        to[wardType] = record.wardType
        to[isDpc] = record.isDpc
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
        to[firstVersionId] = record.firstVersionId
    }
}

@GraphQLDescription("病室。")
data class Room(
    val id: Long = 0,
    @GraphQLDescription("病棟") val wardId: Long,
    @GraphQLDescription("病室名") val name: String,
    @GraphQLDescription("病床数") val bedCount: Int,
    @GraphQLDescription("一人あたりの面積（㎡）。差額ベッドにできるかの判定に使う（BR-146）") val areaPerBed: BigDecimal? = null,
    @GraphQLDescription("室料差額（税抜）") val roomCharge: BigDecimal? = null,
    @GraphQLDescription("病室の備考") val memo: String? = null,
    @GraphQLDescription("開始日") val validFrom: LocalDate? = null,
    @GraphQLDescription("終了日") val validTo: LocalDate? = null,
    @GraphQLDescription("最初の版の番号。最初の版では空。内容や名前を変えても、同じ病室の版はこの番号が同じになる（BR-277）") val firstVersionId: Long? = null,
)

object RoomTable : RecordTable<Room>("room", "病室") {
    val wardId = long("ward_id")
    val name = varchar("name", 50)
    val bedCount = integer("bed_count")
    val areaPerBed = decimal("area_per_bed", 5, 2).nullable()
    val roomCharge = decimal("room_charge", 10, 2).nullable()
    val memo = varchar("memo", 500).nullable()
    val validFrom = date("valid_from").nullable()
    val validTo = date("valid_to").nullable()
    val firstVersionId = long("first_version_id").nullable()

    override fun idOf(record: Room) = record.id
    override fun read(row: ResultRow) = Room(
        row[id],
        row[wardId],
        row[name],
        row[bedCount],
        row[areaPerBed],
        row[roomCharge],
        row[memo],
        row[validFrom],
        row[validTo],
        row[firstVersionId],
    )
    override fun write(to: UpdateBuilder<*>, record: Room) {
        to[wardId] = record.wardId
        to[name] = record.name
        to[bedCount] = record.bedCount
        to[areaPerBed] = record.areaPerBed
        to[roomCharge] = record.roomCharge
        to[memo] = record.memo
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
        to[firstVersionId] = record.firstVersionId
    }
}

/** このシステムを使う職員（ユーザー）：ロール */
enum class StaffRole { 医師, 職員 }

@GraphQLDescription("このシステムを使う職員（ユーザー）。")
data class Staff(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("医師が所属する診療科") val departmentId: Long? = null,
    @GraphQLDescription("氏名") val name: String,
    @GraphQLDescription("読み") val kana: String? = null,
    @GraphQLDescription("ログイン用のメールアドレス") val email: String,
    @GraphQLDescription("ロール") val role: StaffRole,
    @GraphQLDescription("職種（29 種類。看護師、薬剤師、医療事務など）") val occupation: String? = null,
    @GraphQLDescription("麻薬施用者免許番号") val narcoticLicenseNumber: String? = null,
    @GraphQLDescription("直近の HPKI 認証の日時。1 日有効") val hpkiVerifiedAt: OffsetDateTime? = null,
    @GraphQLDescription("直近に、実施者としてパスワードを確かめた日時。5 分有効（NFR-016）") val performerVerifiedAt: OffsetDateTime? = null,
    @GraphQLDescription("入職日") val joinedOn: LocalDate? = null,
    @GraphQLDescription("退職日") val retiredOn: LocalDate? = null,
)

object StaffTable : RecordTable<Staff>("staff", "このシステムを使う職員") {
    val medicalInstitutionId = long("medical_institution_id")
    val departmentId = long("department_id").nullable()
    val name = varchar("name", 100)
    val kana = varchar("kana", 100).nullable()
    val email = varchar("email", 254)
    val role = enumerationByName("role", 20, StaffRole::class)
    val occupation = varchar("occupation", 50).nullable()
    val narcoticLicenseNumber = varchar("narcotic_license_number", 20).nullable()
    val hpkiVerifiedAt = timestampWithTimeZone("hpki_verified_at").nullable()
    val performerVerifiedAt = timestampWithTimeZone("performer_verified_at").nullable()
    val joinedOn = date("joined_on").nullable()
    val retiredOn = date("retired_on").nullable()

    override fun idOf(record: Staff) = record.id
    override fun read(row: ResultRow) = Staff(
        row[id],
        row[medicalInstitutionId],
        row[departmentId],
        row[name],
        row[kana],
        row[email],
        row[role],
        row[occupation],
        row[narcoticLicenseNumber],
        row[hpkiVerifiedAt],
        row[performerVerifiedAt],
        row[joinedOn],
        row[retiredOn],
    )
    override fun write(to: UpdateBuilder<*>, record: Staff) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[departmentId] = record.departmentId
        to[name] = record.name
        to[kana] = record.kana
        to[email] = record.email
        to[role] = record.role
        to[occupation] = record.occupation
        to[narcoticLicenseNumber] = record.narcoticLicenseNumber
        to[hpkiVerifiedAt] = record.hpkiVerifiedAt
        to[performerVerifiedAt] = record.performerVerifiedAt
        to[joinedOn] = record.joinedOn
        to[retiredOn] = record.retiredOn
    }
}

/** 個人ごとに付与する権限：権限 */
enum class StaffPermissionPermission { 職員の招待, 定期処方締切の設定, マスター編集 }

@GraphQLDescription("個人ごとに付与する権限。")
data class StaffPermission(
    val id: Long = 0,
    @GraphQLDescription("職員") val staffId: Long,
    @GraphQLDescription("権限") val permission: StaffPermissionPermission,
    @GraphQLDescription("権限を付与した人") val grantedBy: Long,
)

object StaffPermissionTable : RecordTable<StaffPermission>("staff_permission", "個人ごとに付与する権限") {
    val staffId = long("staff_id")
    val permission = enumerationByName("permission", 50, StaffPermissionPermission::class)
    val grantedBy = long("granted_by")

    override fun idOf(record: StaffPermission) = record.id
    override fun read(row: ResultRow) = StaffPermission(
        row[id],
        row[staffId],
        row[permission],
        row[grantedBy],
    )
    override fun write(to: UpdateBuilder<*>, record: StaffPermission) {
        to[staffId] = record.staffId
        to[permission] = record.permission
        to[grantedBy] = record.grantedBy
    }
}
