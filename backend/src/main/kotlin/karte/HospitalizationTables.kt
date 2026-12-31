// 入退院の表（docs/entity-model.md）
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

/** 過去 3 か月の他の医療機関での入院：根拠 */
enum class PriorHospitalizationSource { 退院証明書, `本人・家族`, 電話で照会 }

@GraphQLDescription("過去 3 か月の他の医療機関での入院。")
data class PriorHospitalization(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("医療機関名") val institutionName: String,
    @GraphQLDescription("医療機関コード") val institutionCode: String? = null,
    @GraphQLDescription("入院日") val admittedOn: LocalDate,
    @GraphQLDescription("退院日") val dischargedOn: LocalDate? = null,
    @GraphQLDescription("傷病名") val diseaseName: String? = null,
    @GraphQLDescription("入院料の種類") val feeKind: String? = null,
    @GraphQLDescription("選定療養の計算に使う日数") val selectiveDays: Int? = null,
    @GraphQLDescription("自院と特別の関係にあるか") val isSpecialRelation: Boolean,
    @GraphQLDescription("根拠") val source: PriorHospitalizationSource,
)

object PriorHospitalizationTable : RecordTable<PriorHospitalization>("prior_hospitalization", "過去 3 か月の他の医療機関での入院") {
    val patientId = long("patient_id")
    val institutionName = varchar("institution_name", 200)
    val institutionCode = varchar("institution_code", 10).nullable()
    val admittedOn = date("admitted_on")
    val dischargedOn = date("discharged_on").nullable()
    val diseaseName = varchar("disease_name", 300).nullable()
    val feeKind = varchar("fee_kind", 100).nullable()
    val selectiveDays = integer("selective_days").nullable()
    val isSpecialRelation = bool("is_special_relation")
    val sourceColumn = enumerationByName("source", 20, PriorHospitalizationSource::class)

    override fun idOf(record: PriorHospitalization) = record.id
    override fun read(row: ResultRow) = PriorHospitalization(
        row[id],
        row[patientId],
        row[institutionName],
        row[institutionCode],
        row[admittedOn],
        row[dischargedOn],
        row[diseaseName],
        row[feeKind],
        row[selectiveDays],
        row[isSpecialRelation],
        row[sourceColumn],
    )
    override fun write(to: UpdateBuilder<*>, record: PriorHospitalization) {
        to[patientId] = record.patientId
        to[institutionName] = record.institutionName
        to[institutionCode] = record.institutionCode
        to[admittedOn] = record.admittedOn
        to[dischargedOn] = record.dischargedOn
        to[diseaseName] = record.diseaseName
        to[feeKind] = record.feeKind
        to[selectiveDays] = record.selectiveDays
        to[isSpecialRelation] = record.isSpecialRelation
        to[sourceColumn] = record.source
    }
}

/** 1 回の入院。ドメイン図の Hospitalization：状態 */
enum class HospitalizationStatus { 入院予定, 入院中, 退院予定, 退院済 }

/** 1 回の入院。ドメイン図の Hospitalization：起算日の理由 */
enum class HospitalizationStartDateReason { 新規, 通算, 治癒後の再発, `３月以上の経過`, `難病等で１月以上の経過` }

@GraphQLDescription("1 回の入院。ドメイン図の Hospitalization。")
data class Hospitalization(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("状態") val status: HospitalizationStatus,
    @GraphQLDescription("入院日。予定の段階ではなくてもよい") val admittedOn: LocalDate? = null,
    @GraphQLDescription("退院日") val dischargedOn: LocalDate? = null,
    @GraphQLDescription("入院起算日。初期値は入院日と同じ") val feeStartDate: LocalDate? = null,
    @GraphQLDescription("起算日の理由") val startDateReason: HospitalizationStartDateReason? = null,
    @GraphQLDescription("以前の入院から通算した日数") val priorDays: Int? = null,
    @GraphQLDescription("地域包括ケアの算定対象かどうか") val isCommunityCareTarget: Boolean,
    @GraphQLDescription("90 日ルールの例外かどうか") val isOver90DaysExempt: Boolean,
    @GraphQLDescription("例外の理由") val over90DaysReason: String? = null,
    @GraphQLDescription("入院元") val admissionSource: String? = null,
    @GraphQLDescription("入院元の名称") val admissionSourceName: String? = null,
    @GraphQLDescription("緊急入院かどうか") val isEmergency: Boolean,
    @GraphQLDescription("退院先") val dischargeDestination: String? = null,
    @GraphQLDescription("退院した日時、または退院予定の日時。時刻が分からなければ空で、日付は dischargedOn にある") val dischargedAt: OffsetDateTime? = null,
)

object HospitalizationTable : RecordTable<Hospitalization>("hospitalization", "1 回の入院") {
    val patientId = long("patient_id")
    val status = enumerationByName("status", 20, HospitalizationStatus::class)
    val admittedOn = date("admitted_on").nullable()
    val dischargedOn = date("discharged_on").nullable()
    val feeStartDate = date("fee_start_date").nullable()
    val startDateReason = enumerationByName("start_date_reason", 30, HospitalizationStartDateReason::class).nullable()
    val priorDays = integer("prior_days").nullable()
    val isCommunityCareTarget = bool("is_community_care_target")
    val isOver90DaysExempt = bool("is_over_90_days_exempt")
    val over90DaysReason = varchar("over_90_days_reason", 500).nullable()
    val admissionSource = varchar("admission_source", 50).nullable()
    val admissionSourceName = varchar("admission_source_name", 200).nullable()
    val isEmergency = bool("is_emergency")
    val dischargeDestination = varchar("discharge_destination", 50).nullable()
    val dischargedAt = timestampWithTimeZone("discharged_at").nullable()

    override fun idOf(record: Hospitalization) = record.id
    override fun read(row: ResultRow) = Hospitalization(
        row[id],
        row[patientId],
        row[status],
        row[admittedOn],
        row[dischargedOn],
        row[feeStartDate],
        row[startDateReason],
        row[priorDays],
        row[isCommunityCareTarget],
        row[isOver90DaysExempt],
        row[over90DaysReason],
        row[admissionSource],
        row[admissionSourceName],
        row[isEmergency],
        row[dischargeDestination],
        row[dischargedAt],
    )
    override fun write(to: UpdateBuilder<*>, record: Hospitalization) {
        to[patientId] = record.patientId
        to[status] = record.status
        to[admittedOn] = record.admittedOn
        to[dischargedOn] = record.dischargedOn
        to[feeStartDate] = record.feeStartDate
        to[startDateReason] = record.startDateReason
        to[priorDays] = record.priorDays
        to[isCommunityCareTarget] = record.isCommunityCareTarget
        to[isOver90DaysExempt] = record.isOver90DaysExempt
        to[over90DaysReason] = record.over90DaysReason
        to[admissionSource] = record.admissionSource
        to[admissionSourceName] = record.admissionSourceName
        to[isEmergency] = record.isEmergency
        to[dischargeDestination] = record.dischargeDestination
        to[dischargedAt] = record.dischargedAt
    }
}

@GraphQLDescription("どの病棟・病室にいたかを示す移動歴。")
data class HospitalizationLocation(
    val id: Long = 0,
    @GraphQLDescription("入院") val hospitalizationId: Long,
    @GraphQLDescription("病棟") val wardId: Long,
    @GraphQLDescription("病室。予定の段階ではなくてもよい") val roomId: Long? = null,
    @GraphQLDescription("室内の位置") val bedPosition: Int? = null,
    @GraphQLDescription("移動日時。入院日が未定の予定ではなくてもよい") val movedAt: OffsetDateTime? = null,
    @GraphQLDescription("完了したか") val isCompleted: Boolean,
    @GraphQLDescription("変更後の室料差額") val roomCharge: BigDecimal? = null,
)

object HospitalizationLocationTable : RecordTable<HospitalizationLocation>("hospitalization_location", "どの病棟・病室にいたかを示す移動歴") {
    val hospitalizationId = long("hospitalization_id")
    val wardId = long("ward_id")
    val roomId = long("room_id").nullable()
    val bedPosition = integer("bed_position").nullable()
    val movedAt = timestampWithTimeZone("moved_at").nullable()
    val isCompleted = bool("is_completed")
    val roomCharge = decimal("room_charge", 10, 2).nullable()

    override fun idOf(record: HospitalizationLocation) = record.id
    override fun read(row: ResultRow) = HospitalizationLocation(
        row[id],
        row[hospitalizationId],
        row[wardId],
        row[roomId],
        row[bedPosition],
        row[movedAt],
        row[isCompleted],
        row[roomCharge],
    )
    override fun write(to: UpdateBuilder<*>, record: HospitalizationLocation) {
        to[hospitalizationId] = record.hospitalizationId
        to[wardId] = record.wardId
        to[roomId] = record.roomId
        to[bedPosition] = record.bedPosition
        to[movedAt] = record.movedAt
        to[isCompleted] = record.isCompleted
        to[roomCharge] = record.roomCharge
    }
}

@GraphQLDescription("入院中の診療科。ドメイン図の HospitalizationDepartment。")
data class HospitalizationDepartment(
    val id: Long = 0,
    @GraphQLDescription("入院") val hospitalizationId: Long,
    @GraphQLDescription("診療科") val departmentId: Long,
    @GraphQLDescription("担当医") val doctorId: Long,
    @GraphQLDescription("開始日（転科日）。入院日が未定の予定ではなくてもよい") val startDate: LocalDate? = null,
    @GraphQLDescription("完了したか。予定の間は、診療科を変えない") val isCompleted: Boolean,
)

object HospitalizationDepartmentTable : RecordTable<HospitalizationDepartment>("hospitalization_department", "入院中の診療科") {
    val hospitalizationId = long("hospitalization_id")
    val departmentId = long("department_id")
    val doctorId = long("doctor_id")
    val startDate = date("start_date").nullable()
    val isCompleted = bool("is_completed")

    override fun idOf(record: HospitalizationDepartment) = record.id
    override fun read(row: ResultRow) = HospitalizationDepartment(
        row[id],
        row[hospitalizationId],
        row[departmentId],
        row[doctorId],
        row[startDate],
        row[isCompleted],
    )
    override fun write(to: UpdateBuilder<*>, record: HospitalizationDepartment) {
        to[hospitalizationId] = record.hospitalizationId
        to[departmentId] = record.departmentId
        to[doctorId] = record.doctorId
        to[startDate] = record.startDate
        to[isCompleted] = record.isCompleted
    }
}

@GraphQLDescription("入院の保険組合せ。")
data class HospitalizationInsurance(
    val id: Long = 0,
    @GraphQLDescription("入院") val hospitalizationId: Long,
    @GraphQLDescription("保険組合せ") val insuranceCombinationId: Long,
    @GraphQLDescription("開始日") val startDate: LocalDate,
)

object HospitalizationInsuranceTable : RecordTable<HospitalizationInsurance>("hospitalization_insurance", "入院の保険組合せ") {
    val hospitalizationId = long("hospitalization_id")
    val insuranceCombinationId = long("insurance_combination_id")
    val startDate = date("start_date")

    override fun idOf(record: HospitalizationInsurance) = record.id
    override fun read(row: ResultRow) = HospitalizationInsurance(
        row[id],
        row[hospitalizationId],
        row[insuranceCombinationId],
        row[startDate],
    )
    override fun write(to: UpdateBuilder<*>, record: HospitalizationInsurance) {
        to[hospitalizationId] = record.hospitalizationId
        to[insuranceCombinationId] = record.insuranceCombinationId
        to[startDate] = record.startDate
    }
}

/** 入院中の他医療機関受診：費用の請求方法 */
enum class OutsideVisitSettlement { 他院が請求, 当院が請求し合議 }

@GraphQLDescription("入院中の他医療機関受診。")
data class OutsideVisit(
    val id: Long = 0,
    @GraphQLDescription("入院") val hospitalizationId: Long,
    @GraphQLDescription("受診日") val visitedOn: LocalDate,
    @GraphQLDescription("医療機関名") val institutionName: String,
    @GraphQLDescription("医療機関コード") val institutionCode: String? = null,
    @GraphQLDescription("診療科") val departmentName: String,
    @GraphQLDescription("理由") val reason: String,
    @GraphQLDescription("入院料の減算の割合") val deductionPercent: Int,
    @GraphQLDescription("費用の請求方法") val settlement: OutsideVisitSettlement,
    @GraphQLDescription("相手の医療機関が算定した内容。内容を残す前に登録した受診では空") val claim: OutsideClaim? = null,
)

@GraphQLDescription("他の医療機関が算定した内容")
data class OutsideClaim(
    @GraphQLDescription("入院料に包括された内容を、相手が算定したか") val includesBundledServices: Boolean,
    @GraphQLDescription("PET などの高額な検査をしたか") val includesExpensiveScan: Boolean,
    @GraphQLDescription("相手が自分では請求せず、合議で精算するか") val isSettledByAgreement: Boolean,
)

object OutsideVisitTable : RecordTable<OutsideVisit>("outside_visit", "入院中の他医療機関受診") {
    val hospitalizationId = long("hospitalization_id")
    val visitedOn = date("visited_on")
    val institutionName = varchar("institution_name", 200)
    val institutionCode = varchar("institution_code", 10).nullable()
    val departmentName = varchar("department_name", 100)
    val reason = varchar("reason", 500)
    val deductionPercent = integer("deduction_percent")
    val settlement = enumerationByName("settlement", 20, OutsideVisitSettlement::class)
    val includesBundledServices = bool("includes_bundled_services").nullable()
    val includesExpensiveScan = bool("includes_expensive_scan").nullable()
    val isSettledByAgreement = bool("is_settled_by_agreement").nullable()

    override fun idOf(record: OutsideVisit) = record.id
    override fun read(row: ResultRow) = OutsideVisit(
        row[id],
        row[hospitalizationId],
        row[visitedOn],
        row[institutionName],
        row[institutionCode],
        row[departmentName],
        row[reason],
        row[deductionPercent],
        row[settlement],
        row[includesBundledServices]?.let { OutsideClaim(it, row[includesExpensiveScan]!!, row[isSettledByAgreement]!!) },
    )
    override fun write(to: UpdateBuilder<*>, record: OutsideVisit) {
        to[hospitalizationId] = record.hospitalizationId
        to[visitedOn] = record.visitedOn
        to[institutionName] = record.institutionName
        to[institutionCode] = record.institutionCode
        to[departmentName] = record.departmentName
        to[reason] = record.reason
        to[deductionPercent] = record.deductionPercent
        to[settlement] = record.settlement
        to[includesBundledServices] = record.claim?.includesBundledServices
        to[includesExpensiveScan] = record.claim?.includesExpensiveScan
        to[isSettledByAgreement] = record.claim?.isSettledByAgreement
    }
}
