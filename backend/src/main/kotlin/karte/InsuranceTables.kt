// 保険・資格の表（docs/entity-model.md）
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

/** オンライン資格確認の 1 回の結果：方法 */
enum class QualificationCheckMethod { マイナンバーカード, 保険証番号 }

/** オンライン資格確認の 1 回の結果：結果 */
enum class QualificationCheckResult { 一致, 変更あり, 無効 }

@GraphQLDescription("オンライン資格確認の 1 回の結果。")
data class QualificationCheck(
    val id: Long = 0,
    @GraphQLDescription("確認した医療機関。該当する患者がまだ見つからない結果も保存できるようにする") val medicalInstitutionId: Long,
    @GraphQLDescription("確認後に対応する患者") val patientId: Long? = null,
    @GraphQLDescription("確認日時") val checkedAt: OffsetDateTime,
    @GraphQLDescription("方法") val method: QualificationCheckMethod,
    @GraphQLDescription("結果") val result: QualificationCheckResult,
    @GraphQLDescription("資格の終了日") val expiresOn: LocalDate? = null,
    @GraphQLDescription("患者情報に反映した日時") val appliedAt: OffsetDateTime? = null,
    @GraphQLDescription("取得した資格情報。職員が確認してから反映するために残す") val content: String? = null,
)

object QualificationCheckTable : RecordTable<QualificationCheck>("qualification_check", "オンライン資格確認の 1 回の結果") {
    val medicalInstitutionId = long("medical_institution_id")
    val patientId = long("patient_id").nullable()
    val checkedAt = timestampWithTimeZone("checked_at")
    val method = enumerationByName("method", 30, QualificationCheckMethod::class)
    val result = enumerationByName("result", 20, QualificationCheckResult::class)
    val expiresOn = date("expires_on").nullable()
    val appliedAt = timestampWithTimeZone("applied_at").nullable()
    val content = text("content").nullable()

    override fun idOf(record: QualificationCheck) = record.id
    override fun read(row: ResultRow) = QualificationCheck(
        row[id],
        row[medicalInstitutionId],
        row[patientId],
        row[checkedAt],
        row[method],
        row[result],
        row[expiresOn],
        row[appliedAt],
        row[content],
    )
    override fun write(to: UpdateBuilder<*>, record: QualificationCheck) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[patientId] = record.patientId
        to[checkedAt] = record.checkedAt
        to[method] = record.method
        to[result] = record.result
        to[expiresOn] = record.expiresOn
        to[appliedAt] = record.appliedAt
        to[content] = record.content
    }
}

/** 保険、公費、限度額などを確認した記録：対象 */
enum class InsuranceConfirmationTargetKind { 保険証, 公費, 限度額, 特定疾病, `減免・猶予`, 介護保険 }

/** 保険、公費、限度額などを確認した記録：方法 */
enum class InsuranceConfirmationMethod { 手動, マイナンバーカード, 保険証番号, データ移行 }

@GraphQLDescription("保険、公費、限度額などを確認した記録。")
data class InsuranceConfirmation(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("対象") val targetKind: InsuranceConfirmationTargetKind,
    @GraphQLDescription("確認日時") val confirmedAt: OffsetDateTime,
    @GraphQLDescription("確認者") val confirmedBy: Long? = null,
    @GraphQLDescription("方法") val method: InsuranceConfirmationMethod,
)

object InsuranceConfirmationTable : RecordTable<InsuranceConfirmation>("insurance_confirmation", "保険、公費、限度額などを確認した記録") {
    val patientId = long("patient_id")
    val targetKind = enumerationByName("target_kind", 30, InsuranceConfirmationTargetKind::class)
    val confirmedAt = timestampWithTimeZone("confirmed_at")
    val confirmedBy = long("confirmed_by").nullable()
    val method = enumerationByName("method", 30, InsuranceConfirmationMethod::class)

    override fun idOf(record: InsuranceConfirmation) = record.id
    override fun read(row: ResultRow) = InsuranceConfirmation(
        row[id],
        row[patientId],
        row[targetKind],
        row[confirmedAt],
        row[confirmedBy],
        row[method],
    )
    override fun write(to: UpdateBuilder<*>, record: InsuranceConfirmation) {
        to[patientId] = record.patientId
        to[targetKind] = record.targetKind
        to[confirmedAt] = record.confirmedAt
        to[confirmedBy] = record.confirmedBy
        to[method] = record.method
    }
}

/** 申立書に書かれた保険の種類 */
enum class QualificationDeclarationInsuranceKind { 社保, 国保, 後期, その他, わからない }

@GraphQLDescription("被保険者資格申立書。")
data class QualificationDeclaration(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("日付") val declaredOn: LocalDate,
    @GraphQLDescription("保険者の名称") val insurerName: String? = null,
    @GraphQLDescription("記入された内容") val content: String,
    @GraphQLDescription("口頭で確認したか") val isOral: Boolean,
    @GraphQLDescription("資格を確認できた日時") val resolvedAt: OffsetDateTime? = null,
    @GraphQLDescription("保険の種類") val insuranceKind: QualificationDeclarationInsuranceKind? = null,
    @GraphQLDescription("事業所名") val employerName: String? = null,
    @GraphQLDescription("住所。複数あるときは 1 行に一つ書く") val address: String? = null,
    @GraphQLDescription("連絡先") val phone: String? = null,
    @GraphQLDescription("患者に連絡した日") val contactedOn: LocalDate? = null,
    @GraphQLDescription("請求のために登録した、仮の保険（BR-255）") val claimInsuranceId: Long? = null,
)

object QualificationDeclarationTable : RecordTable<QualificationDeclaration>("qualification_declaration", "被保険者資格申立書") {
    val patientId = long("patient_id")
    val declaredOn = date("declared_on")
    val insurerName = varchar("insurer_name", 200).nullable()
    val content = varchar("content", 1000)
    val isOral = bool("is_oral")
    val resolvedAt = timestampWithTimeZone("resolved_at").nullable()
    val insuranceKind = enumerationByName("insurance_kind", 20, QualificationDeclarationInsuranceKind::class).nullable()
    val employerName = varchar("employer_name", 200).nullable()
    val address = varchar("address", 1000).nullable()
    val phone = varchar("phone", 50).nullable()
    val contactedOn = date("contacted_on").nullable()
    val claimInsuranceId = long("claim_insurance_id").nullable()

    override fun idOf(record: QualificationDeclaration) = record.id
    override fun read(row: ResultRow) = QualificationDeclaration(
        row[id],
        row[patientId],
        row[declaredOn],
        row[insurerName],
        row[content],
        row[isOral],
        row[resolvedAt],
        row[insuranceKind],
        row[employerName],
        row[address],
        row[phone],
        row[contactedOn],
        row[claimInsuranceId],
    )
    override fun write(to: UpdateBuilder<*>, record: QualificationDeclaration) {
        to[patientId] = record.patientId
        to[declaredOn] = record.declaredOn
        to[insurerName] = record.insurerName
        to[content] = record.content
        to[isOral] = record.isOral
        to[resolvedAt] = record.resolvedAt
        to[insuranceKind] = record.insuranceKind
        to[employerName] = record.employerName
        to[address] = record.address
        to[phone] = record.phone
        to[contactedOn] = record.contactedOn
        to[claimInsuranceId] = record.claimInsuranceId
    }
}

/** 患者の医療保険。ドメイン図の PatientHealthInsurance：保険制度 */
enum class PatientHealthInsuranceInsuranceSystem { 協会, 組合, 共済, 国保, 後期高齢者, `国保（特別療養費）`, `後期高齢者（特別療養費）`, 公害, 自費 }

/** 患者の医療保険。ドメイン図の PatientHealthInsurance：本人か家族か */
enum class PatientHealthInsuranceRelationship { 本人, 家族 }

@GraphQLDescription("患者の医療保険。ドメイン図の PatientHealthInsurance。")
data class PatientHealthInsurance(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("保険制度") val insuranceSystem: PatientHealthInsuranceInsuranceSystem,
    @GraphQLDescription("保険者番号") val insurerNumber: String,
    @GraphQLDescription("記号") val symbol: String? = null,
    @GraphQLDescription("番号") val number: String,
    @GraphQLDescription("本人か家族か") val relationship: PatientHealthInsuranceRelationship,
    @GraphQLDescription("負担割合（割）") val burdenRate: Int,
    @GraphQLDescription("開始日") val validFrom: LocalDate,
    @GraphQLDescription("終了日") val validTo: LocalDate? = null,
)

object PatientHealthInsuranceTable : RecordTable<PatientHealthInsurance>("patient_health_insurance", "患者の医療保険") {
    val patientId = long("patient_id")
    val insuranceSystem = enumerationByName("insurance_system", 50, PatientHealthInsuranceInsuranceSystem::class)
    val insurerNumber = varchar("insurer_number", 8)
    val symbol = varchar("symbol", 50).nullable()
    val number = varchar("number", 50)
    val relationship = enumerationByName("relationship", 10, PatientHealthInsuranceRelationship::class)
    val burdenRate = integer("burden_rate")
    val validFrom = date("valid_from")
    val validTo = date("valid_to").nullable()

    override fun idOf(record: PatientHealthInsurance) = record.id
    override fun read(row: ResultRow) = PatientHealthInsurance(
        row[id],
        row[patientId],
        row[insuranceSystem],
        row[insurerNumber],
        row[symbol],
        row[number],
        row[relationship],
        row[burdenRate],
        row[validFrom],
        row[validTo],
    )
    override fun write(to: UpdateBuilder<*>, record: PatientHealthInsurance) {
        to[patientId] = record.patientId
        to[insuranceSystem] = record.insuranceSystem
        to[insurerNumber] = record.insurerNumber
        to[symbol] = record.symbol
        to[number] = record.number
        to[relationship] = record.relationship
        to[burdenRate] = record.burdenRate
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
    }
}

/** 労災保険：種類 */
enum class PatientAccidentInsuranceKind { 短期給付, `その他（UKE を出力しない）` }

/** 労災保険：区分 */
enum class PatientAccidentInsuranceAccidentType { 業務災害, 通勤災害 }

@GraphQLDescription("労災保険。")
data class PatientAccidentInsurance(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("種類") val kind: PatientAccidentInsuranceKind,
    @GraphQLDescription("労働保険番号") val laborInsuranceNumber: String? = null,
    @GraphQLDescription("事業の名称") val businessName: String? = null,
    @GraphQLDescription("事業場の所在地") val businessAddress: String? = null,
    @GraphQLDescription("区分") val accidentType: PatientAccidentInsuranceAccidentType? = null,
    @GraphQLDescription("負傷または発病の日") val injuredOn: LocalDate? = null,
    @GraphQLDescription("初回の請求を提出した労働基準監督署") val laborOffice: String? = null,
    @GraphQLDescription("備考。請求には記載しない") val memo: String? = null,
)

object PatientAccidentInsuranceTable : RecordTable<PatientAccidentInsurance>("patient_accident_insurance", "労災保険") {
    val patientId = long("patient_id")
    val kind = enumerationByName("kind", 20, PatientAccidentInsuranceKind::class)
    val laborInsuranceNumber = varchar("labor_insurance_number", 14).nullable()
    val businessName = varchar("business_name", 200).nullable()
    val businessAddress = varchar("business_address", 300).nullable()
    val accidentType = enumerationByName("accident_type", 10, PatientAccidentInsuranceAccidentType::class).nullable()
    val injuredOn = date("injured_on").nullable()
    val laborOffice = varchar("labor_office", 100).nullable()
    val memo = varchar("memo", 500).nullable()

    override fun idOf(record: PatientAccidentInsurance) = record.id
    override fun read(row: ResultRow) = PatientAccidentInsurance(
        row[id],
        row[patientId],
        row[kind],
        row[laborInsuranceNumber],
        row[businessName],
        row[businessAddress],
        row[accidentType],
        row[injuredOn],
        row[laborOffice],
        row[memo],
    )
    override fun write(to: UpdateBuilder<*>, record: PatientAccidentInsurance) {
        to[patientId] = record.patientId
        to[kind] = record.kind
        to[laborInsuranceNumber] = record.laborInsuranceNumber
        to[businessName] = record.businessName
        to[businessAddress] = record.businessAddress
        to[accidentType] = record.accidentType
        to[injuredOn] = record.injuredOn
        to[laborOffice] = record.laborOffice
        to[memo] = record.memo
    }
}

@GraphQLDescription("患者が持つ公費の資格。ドメイン図の PatientPublicSubsidy。")
data class PatientPublicSubsidy(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("制度") val publicSubsidyId: Long,
    @GraphQLDescription("負担者番号") val payerNumber: String,
    @GraphQLDescription("受給者番号。地方公費ではさらに長いことがある") val recipientNumber: String? = null,
    @GraphQLDescription("所得区分") val incomeCategory: String? = null,
    @GraphQLDescription("自己負担の上限額。上限額管理票を使う制度だけ登録する") val ceilingAmount: BigDecimal? = null,
    @GraphQLDescription("開始日") val validFrom: LocalDate,
    @GraphQLDescription("終了日") val validTo: LocalDate? = null,
)

object PatientPublicSubsidyTable : RecordTable<PatientPublicSubsidy>("patient_public_subsidy", "患者が持つ公費の資格") {
    val patientId = long("patient_id")
    val publicSubsidyId = long("public_subsidy_id")
    val payerNumber = varchar("payer_number", 8)
    val recipientNumber = varchar("recipient_number", 20).nullable()
    val incomeCategory = varchar("income_category", 50).nullable()
    val ceilingAmount = decimal("ceiling_amount", 10, 2).nullable()
    val validFrom = date("valid_from")
    val validTo = date("valid_to").nullable()

    override fun idOf(record: PatientPublicSubsidy) = record.id
    override fun read(row: ResultRow) = PatientPublicSubsidy(
        row[id],
        row[patientId],
        row[publicSubsidyId],
        row[payerNumber],
        row[recipientNumber],
        row[incomeCategory],
        row[ceilingAmount],
        row[validFrom],
        row[validTo],
    )
    override fun write(to: UpdateBuilder<*>, record: PatientPublicSubsidy) {
        to[patientId] = record.patientId
        to[publicSubsidyId] = record.publicSubsidyId
        to[payerNumber] = record.payerNumber
        to[recipientNumber] = record.recipientNumber
        to[incomeCategory] = record.incomeCategory
        to[ceilingAmount] = record.ceilingAmount
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
    }
}

@GraphQLDescription("他の医療機関で支払済みの公費の自己負担額（他一部負担）。")
data class OtherInstitutionPayment(
    val id: Long = 0,
    @GraphQLDescription("公費の資格") val patientPublicSubsidyId: Long,
    @GraphQLDescription("日付") val paidOn: LocalDate,
    @GraphQLDescription("金額") val amount: BigDecimal,
)

object OtherInstitutionPaymentTable : RecordTable<OtherInstitutionPayment>("other_institution_payment", "他の医療機関で支払済みの公費の自己負担額") {
    val patientPublicSubsidyId = long("patient_public_subsidy_id")
    val paidOn = date("paid_on")
    val amount = decimal("amount", 10, 2)

    override fun idOf(record: OtherInstitutionPayment) = record.id
    override fun read(row: ResultRow) = OtherInstitutionPayment(
        row[id],
        row[patientPublicSubsidyId],
        row[paidOn],
        row[amount],
    )
    override fun write(to: UpdateBuilder<*>, record: OtherInstitutionPayment) {
        to[patientPublicSubsidyId] = record.patientPublicSubsidyId
        to[paidOn] = record.paidOn
        to[amount] = record.amount
    }
}

@GraphQLDescription("1 回の会計で使う保険と公費の組合せ。ドメイン図の InsuranceCombination。")
data class InsuranceCombination(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("主保険") val patientHealthInsuranceId: Long? = null,
    @GraphQLDescription("労災") val patientAccidentInsuranceId: Long? = null,
    @GraphQLDescription("表示名（例：「協会 + マル障」）") val name: String,
    @GraphQLDescription("事故。事故だけなら自賠責の基準、医療保険もあれば第三者行為、労災もあれば労災で計算する") val patientTrafficAccidentId: Long? = null,
) {
    /** 保険も事故も含まない */
    internal val isWithoutInsurance get() = patientHealthInsuranceId == null && patientAccidentInsuranceId == null && patientTrafficAccidentId == null

    /** 事故だけを含み、自賠責の基準で計算する */
    internal val isAutoLiability get() = patientTrafficAccidentId != null && patientHealthInsuranceId == null && patientAccidentInsuranceId == null
}

object InsuranceCombinationTable : RecordTable<InsuranceCombination>("insurance_combination", "1 回の会計で使う保険と公費の組合せ") {
    val patientId = long("patient_id")
    val patientHealthInsuranceId = long("patient_health_insurance_id").nullable()
    val patientAccidentInsuranceId = long("patient_accident_insurance_id").nullable()
    val name = varchar("name", 200)
    val patientTrafficAccidentId = long("patient_traffic_accident_id").nullable()

    override fun idOf(record: InsuranceCombination) = record.id
    override fun read(row: ResultRow) = InsuranceCombination(
        row[id],
        row[patientId],
        row[patientHealthInsuranceId],
        row[patientAccidentInsuranceId],
        row[name],
        row[patientTrafficAccidentId],
    )
    override fun write(to: UpdateBuilder<*>, record: InsuranceCombination) {
        to[patientId] = record.patientId
        to[patientHealthInsuranceId] = record.patientHealthInsuranceId
        to[patientAccidentInsuranceId] = record.patientAccidentInsuranceId
        to[name] = record.name
        to[patientTrafficAccidentId] = record.patientTrafficAccidentId
    }
}

@GraphQLDescription("組合せに含まれる公費と適用の順序。")
data class InsuranceCombinationSubsidy(
    val id: Long = 0,
    @GraphQLDescription("セット") val insuranceCombinationId: Long,
    @GraphQLDescription("公費の資格") val patientPublicSubsidyId: Long,
    @GraphQLDescription("適用の順序") val priority: Int,
)

object InsuranceCombinationSubsidyTable : RecordTable<InsuranceCombinationSubsidy>("insurance_combination_subsidy", "組合せに含まれる公費と適用の順序") {
    val insuranceCombinationId = long("insurance_combination_id")
    val patientPublicSubsidyId = long("patient_public_subsidy_id")
    val priority = integer("priority")

    override fun idOf(record: InsuranceCombinationSubsidy) = record.id
    override fun read(row: ResultRow) = InsuranceCombinationSubsidy(
        row[id],
        row[insuranceCombinationId],
        row[patientPublicSubsidyId],
        row[priority],
    )
    override fun write(to: UpdateBuilder<*>, record: InsuranceCombinationSubsidy) {
        to[insuranceCombinationId] = record.insuranceCombinationId
        to[patientPublicSubsidyId] = record.patientPublicSubsidyId
        to[priority] = record.priority
    }
}

/** 限度額適用認定。ドメイン図の PatientCeilingAmountApplication：所得区分 */
enum class PatientCeilingAmountApplicationIncomeCategory { 区分ア, 区分イ, 区分ウ, 区分エ, 区分オ, `区分オ（境）`, `現役並みⅠ`, `現役並みⅡ`, `現役並みⅢ`, `一般Ⅰ`, `一般Ⅱ`, `住民税非課税Ⅰ`, `住民税非課税Ⅰ（境）`, `住民税非課税Ⅰ（老福）`, `住民税非課税Ⅱ` }

@GraphQLDescription("限度額適用認定。ドメイン図の PatientCeilingAmountApplication。")
data class PatientCeilingAmountApplication(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("所得区分") val incomeCategory: PatientCeilingAmountApplicationIncomeCategory,
    @GraphQLDescription("多数回該当") val isMultipleApplicable: Boolean,
    @GraphQLDescription("長期入院該当") val isLongTerm: Boolean,
    @GraphQLDescription("直近 12 か月に上限に達した回数") val highCostCount: Int? = null,
    @GraphQLDescription("開始日") val validFrom: LocalDate,
    @GraphQLDescription("終了日") val validTo: LocalDate? = null,
)

object PatientCeilingAmountApplicationTable : RecordTable<PatientCeilingAmountApplication>("patient_ceiling_amount_application", "限度額適用認定") {
    val patientId = long("patient_id")
    val incomeCategory = enumerationByName("income_category", 50, PatientCeilingAmountApplicationIncomeCategory::class)
    val isMultipleApplicable = bool("is_multiple_applicable")
    val isLongTerm = bool("is_long_term")
    val highCostCount = integer("high_cost_count").nullable()
    val validFrom = date("valid_from")
    val validTo = date("valid_to").nullable()

    override fun idOf(record: PatientCeilingAmountApplication) = record.id
    override fun read(row: ResultRow) = PatientCeilingAmountApplication(
        row[id],
        row[patientId],
        row[incomeCategory],
        row[isMultipleApplicable],
        row[isLongTerm],
        row[highCostCount],
        row[validFrom],
        row[validTo],
    )
    override fun write(to: UpdateBuilder<*>, record: PatientCeilingAmountApplication) {
        to[patientId] = record.patientId
        to[incomeCategory] = record.incomeCategory
        to[isMultipleApplicable] = record.isMultipleApplicable
        to[isLongTerm] = record.isLongTerm
        to[highCostCount] = record.highCostCount
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
    }
}

/** 自己負担の減免・徴収猶予の証明：区分。減額は自動では計算しない */
enum class PatientBurdenExemptionKind { 減額, 免除, 支払猶予 }

@GraphQLDescription("自己負担の減免・徴収猶予の証明。")
data class PatientBurdenExemption(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("区分。減額は自動では計算しない") val kind: PatientBurdenExemptionKind,
    @GraphQLDescription("開始日") val validFrom: LocalDate,
    @GraphQLDescription("終了日") val validTo: LocalDate? = null,
)

object PatientBurdenExemptionTable : RecordTable<PatientBurdenExemption>("patient_burden_exemption", "自己負担の減免・徴収猶予の証明") {
    val patientId = long("patient_id")
    val kind = enumerationByName("kind", 10, PatientBurdenExemptionKind::class)
    val validFrom = date("valid_from")
    val validTo = date("valid_to").nullable()

    override fun idOf(record: PatientBurdenExemption) = record.id
    override fun read(row: ResultRow) = PatientBurdenExemption(
        row[id],
        row[patientId],
        row[kind],
        row[validFrom],
        row[validTo],
    )
    override fun write(to: UpdateBuilder<*>, record: PatientBurdenExemption) {
        to[patientId] = record.patientId
        to[kind] = record.kind
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
    }
}

/** 介護保険の認定。登録だけを行い、請求はしない：認定の有無。40 歳以上で登録がないときは不明とする */
enum class PatientCareInsuranceCertificationStatus { 有, 無, 不明 }

@GraphQLDescription("介護保険の認定。登録だけを行い、請求はしない。")
data class PatientCareInsurance(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("要介護度") val careLevel: String,
    @GraphQLDescription("認定の有無。40 歳以上で登録がないときは不明とする") val certificationStatus: PatientCareInsuranceCertificationStatus,
    @GraphQLDescription("開始日") val validFrom: LocalDate? = null,
    @GraphQLDescription("終了日") val validTo: LocalDate? = null,
)

object PatientCareInsuranceTable : RecordTable<PatientCareInsurance>("patient_care_insurance", "介護保険の認定") {
    val patientId = long("patient_id")
    val careLevel = varchar("care_level", 20)
    val certificationStatus = enumerationByName("certification_status", 10, PatientCareInsuranceCertificationStatus::class)
    val validFrom = date("valid_from").nullable()
    val validTo = date("valid_to").nullable()

    override fun idOf(record: PatientCareInsurance) = record.id
    override fun read(row: ResultRow) = PatientCareInsurance(
        row[id],
        row[patientId],
        row[careLevel],
        row[certificationStatus],
        row[validFrom],
        row[validTo],
    )
    override fun write(to: UpdateBuilder<*>, record: PatientCareInsurance) {
        to[patientId] = record.patientId
        to[careLevel] = record.careLevel
        to[certificationStatus] = record.certificationStatus
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
    }
}
