// 施設基準の表（docs/entity-model.md）
package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

@GraphQLDescription("看護要員の 1 回の勤務の実績。")
data class NursingShiftRecord(
    val id: Long = 0,
    @GraphQLDescription("職員") val staffId: Long,
    @GraphQLDescription("病棟") val wardId: Long,
    @GraphQLDescription("開始") val startsAt: OffsetDateTime,
    @GraphQLDescription("終了") val endsAt: OffsetDateTime,
    @GraphQLDescription("夜勤帯の分数") val nightMinutes: Int,
    @GraphQLDescription("算入できない分数（病棟以外の勤務など）") val excludedMinutes: Int,
    @GraphQLDescription("夜勤専従かどうか") val isNightOnly: Boolean,
)

object NursingShiftRecordTable : RecordTable<NursingShiftRecord>("nursing_shift_record", "看護要員の 1 回の勤務の実績") {
    val staffId = long("staff_id")
    val wardId = long("ward_id")
    val startsAt = timestampWithTimeZone("starts_at")
    val endsAt = timestampWithTimeZone("ends_at")
    val nightMinutes = integer("night_minutes")
    val excludedMinutes = integer("excluded_minutes")
    val isNightOnly = bool("is_night_only")

    override fun idOf(record: NursingShiftRecord) = record.id
    override fun read(row: ResultRow) = NursingShiftRecord(
        row[id],
        row[staffId],
        row[wardId],
        row[startsAt],
        row[endsAt],
        row[nightMinutes],
        row[excludedMinutes],
        row[isNightOnly],
    )
    override fun write(to: UpdateBuilder<*>, record: NursingShiftRecord) {
        to[staffId] = record.staffId
        to[wardId] = record.wardId
        to[startsAt] = record.startsAt
        to[endsAt] = record.endsAt
        to[nightMinutes] = record.nightMinutes
        to[excludedMinutes] = record.excludedMinutes
        to[isNightOnly] = record.isNightOnly
    }
}

/** 様式9。病棟ごと、月ごとの看護配置：状態 */
enum class WardStaffingReportStatus { 未確定, 確定 }

@GraphQLDescription("様式9。病棟ごと、月ごとの看護配置。")
data class WardStaffingReport(
    val id: Long = 0,
    @GraphQLDescription("病棟") val wardId: Long,
    @GraphQLDescription("対象月") val yearMonth: String,
    @GraphQLDescription("1 日平均入院患者数") val averagePatients: Int,
    @GraphQLDescription("1 日看護配置数") val nursesPerDay: BigDecimal,
    @GraphQLDescription("必要人数") val requiredNurses: Int,
    @GraphQLDescription("月平均夜勤時間") val averageNightHours: BigDecimal,
    @GraphQLDescription("状態") val status: WardStaffingReportStatus,
)

object WardStaffingReportTable : RecordTable<WardStaffingReport>("ward_staffing_report", "様式9") {
    val wardId = long("ward_id")
    val yearMonth = varchar("year_month", 7)
    val averagePatients = integer("average_patients")
    val nursesPerDay = decimal("nurses_per_day", 5, 1)
    val requiredNurses = integer("required_nurses")
    val averageNightHours = decimal("average_night_hours", 5, 1)
    val status = enumerationByName("status", 10, WardStaffingReportStatus::class)

    override fun idOf(record: WardStaffingReport) = record.id
    override fun read(row: ResultRow) = WardStaffingReport(
        row[id],
        row[wardId],
        row[yearMonth],
        row[averagePatients],
        row[nursesPerDay],
        row[requiredNurses],
        row[averageNightHours],
        row[status],
    )
    override fun write(to: UpdateBuilder<*>, record: WardStaffingReport) {
        to[wardId] = record.wardId
        to[yearMonth] = record.yearMonth
        to[averagePatients] = record.averagePatients
        to[nursesPerDay] = record.nursesPerDay
        to[requiredNurses] = record.requiredNurses
        to[averageNightHours] = record.averageNightHours
        to[status] = record.status
    }
}

/** 患者一人・1 日ごとの看護必要度：対象外の理由 */
enum class NursingNeedAssessmentExcludedReason { `15歳未満`, 産科, 短期滞在手術, その他 }

@GraphQLDescription("患者一人・1 日ごとの看護必要度。")
data class NursingNeedAssessment(
    val id: Long = 0,
    @GraphQLDescription("入院") val hospitalizationId: Long,
    @GraphQLDescription("日付") val date: LocalDate,
    @GraphQLDescription("B の各項目に入力した状態と介助") val bDetail: String? = null,
    @GraphQLDescription("A 得点") val aPoints: Int,
    @GraphQLDescription("B 得点。今日評価しなくてよいときは前回を引き継ぐ") val bPoints: Int,
    @GraphQLDescription("C 得点") val cPoints: Int,
    @GraphQLDescription("基準に該当するか") val meetsStandard: Boolean,
    @GraphQLDescription("対象外の理由") val excludedReason: NursingNeedAssessmentExcludedReason? = null,
    @GraphQLDescription("評価者") val assessedBy: Long? = null,
)

object NursingNeedAssessmentTable : RecordTable<NursingNeedAssessment>("nursing_need_assessment", "患者一人・1 日ごとの看護必要度") {
    val hospitalizationId = long("hospitalization_id")
    val date = date("date")
    val bDetail = varchar("b_detail", 1000).nullable()
    val aPoints = integer("a_points")
    val bPoints = integer("b_points")
    val cPoints = integer("c_points")
    val meetsStandard = bool("meets_standard")
    val excludedReason = enumerationByName("excluded_reason", 30, NursingNeedAssessmentExcludedReason::class).nullable()
    val assessedBy = long("assessed_by").nullable()

    override fun idOf(record: NursingNeedAssessment) = record.id
    override fun read(row: ResultRow) = NursingNeedAssessment(
        row[id],
        row[hospitalizationId],
        row[date],
        row[bDetail],
        row[aPoints],
        row[bPoints],
        row[cPoints],
        row[meetsStandard],
        row[excludedReason],
        row[assessedBy],
    )
    override fun write(to: UpdateBuilder<*>, record: NursingNeedAssessment) {
        to[hospitalizationId] = record.hospitalizationId
        to[date] = record.date
        to[bDetail] = record.bDetail
        to[aPoints] = record.aPoints
        to[bPoints] = record.bPoints
        to[cPoints] = record.cPoints
        to[meetsStandard] = record.meetsStandard
        to[excludedReason] = record.excludedReason
        to[assessedBy] = record.assessedBy
    }
}

/** 自院の 1 か月分の計算結果：判断 */
enum class FacilityCriterionResultJudgement { 適合, 一時的変動, 不適合 }

/** 自院の 1 か月分の計算結果：対応 */
enum class FacilityCriterionResultDecision { 経過観察, 改善, 変更届 }

@GraphQLDescription("自院の 1 か月分の計算結果。")
data class FacilityCriterionResult(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("条件") val facilityCriterionId: Long,
    @GraphQLDescription("対象の病棟") val wardId: Long? = null,
    @GraphQLDescription("対象月") val yearMonth: String,
    @GraphQLDescription("分子") val numerator: BigDecimal,
    @GraphQLDescription("分母") val denominator: BigDecimal,
    @GraphQLDescription("結果") val value: BigDecimal,
    @GraphQLDescription("判断") val judgement: FacilityCriterionResultJudgement,
    @GraphQLDescription("対応") val decision: FacilityCriterionResultDecision? = null,
)

object FacilityCriterionResultTable : RecordTable<FacilityCriterionResult>("facility_criterion_result", "自院の 1 か月分の計算結果") {
    val medicalInstitutionId = long("medical_institution_id")
    val facilityCriterionId = long("facility_criterion_id")
    val wardId = long("ward_id").nullable()
    val yearMonth = varchar("year_month", 7)
    val numerator = decimal("numerator", 10, 2)
    val denominator = decimal("denominator", 10, 2)
    val value = decimal("value", 10, 3)
    val judgement = enumerationByName("judgement", 20, FacilityCriterionResultJudgement::class)
    val decision = enumerationByName("decision", 20, FacilityCriterionResultDecision::class).nullable()

    override fun idOf(record: FacilityCriterionResult) = record.id
    override fun read(row: ResultRow) = FacilityCriterionResult(
        row[id],
        row[medicalInstitutionId],
        row[facilityCriterionId],
        row[wardId],
        row[yearMonth],
        row[numerator],
        row[denominator],
        row[value],
        row[judgement],
        row[decision],
    )
    override fun write(to: UpdateBuilder<*>, record: FacilityCriterionResult) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[facilityCriterionId] = record.facilityCriterionId
        to[wardId] = record.wardId
        to[yearMonth] = record.yearMonth
        to[numerator] = record.numerator
        to[denominator] = record.denominator
        to[value] = record.value
        to[judgement] = record.judgement
        to[decision] = record.decision
    }
}

/** 医療機関が地方厚生局に届け出る施設基準。特定の加算を算定できるかどうかを決める：看護必要度の評価票の種類。切り替えは 4 月と 10 月だけにできる（BR-138） */
enum class FacilityStandardNursingNeedType { `Ⅰ`, `Ⅱ` }

/** 医療機関が地方厚生局に届け出る施設基準。特定の加算を算定できるかどうかを決める：届出の状態 */
enum class FacilityStandardStatus { 準備中, 審査中, 受理, 停止中, 辞退 }

@GraphQLDescription("医療機関が地方厚生局に届け出る施設基準。特定の加算を算定できるかどうかを決める。")
data class FacilityStandard(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("適用する病棟") val wardId: Long? = null,
    @GraphQLDescription("施設基準の名称") val name: String,
    @GraphQLDescription("略称（例：「療養１」「感染対策１」）") val notation: String? = null,
    @GraphQLDescription("看護配置の区分。患者何人に看護職員 1 人か（7 対 1 なら 7）") val nursingRatio: Int? = null,
    @GraphQLDescription("看護必要度の評価票の種類。切り替えは 4 月と 10 月だけにできる（BR-138）") val nursingNeedType: FacilityStandardNursingNeedType? = null,
    @GraphQLDescription("この届出で算定できる、同じグループのほかの区分の略称。改行で区切る（BR-143）") val coveredNotations: String? = null,
    @GraphQLDescription("変更の届出で置き換えた、前の施設基準") val previousStandardId: Long? = null,
    @GraphQLDescription("提出日") val submittedOn: LocalDate? = null,
    @GraphQLDescription("補正または不受理の理由") val returnedReason: String? = null,
    @GraphQLDescription("届出書と添付資料の写しの場所（BR-145）") val copyStorageKey: String? = null,
    @GraphQLDescription("受理番号") val acceptanceNumber: String? = null,
    @GraphQLDescription("受理日") val acceptedOn: LocalDate? = null,
    @GraphQLDescription("届出の状態") val status: FacilityStandardStatus? = null,
    @GraphQLDescription("経過措置の期限") val transitionalUntil: LocalDate? = null,
    @GraphQLDescription("算定を止める最初の月（データの提出遅れなど）") val suspendedFrom: String? = null,
    @GraphQLDescription("算定を止める最後の月") val suspendedTo: String? = null,
    @GraphQLDescription("開始日") val validFrom: LocalDate,
    @GraphQLDescription("終了日") val validTo: LocalDate? = null,
)

object FacilityStandardTable : RecordTable<FacilityStandard>("facility_standard", "医療機関が地方厚生局に届け出る施設基準") {
    val medicalInstitutionId = long("medical_institution_id")
    val wardId = long("ward_id").nullable()
    val name = varchar("name", 200)
    val notation = varchar("notation", 50).nullable()
    val nursingRatio = integer("nursing_ratio").nullable()
    val nursingNeedType = enumerationByName("nursing_need_type", 1, FacilityStandardNursingNeedType::class).nullable()
    val coveredNotations = varchar("covered_notations", 500).nullable()
    val previousStandardId = long("previous_standard_id").nullable()
    val submittedOn = date("submitted_on").nullable()
    val returnedReason = varchar("returned_reason", 500).nullable()
    val copyStorageKey = varchar("copy_storage_key", 500).nullable()
    val acceptanceNumber = varchar("acceptance_number", 20).nullable()
    val acceptedOn = date("accepted_on").nullable()
    val status = enumerationByName("status", 20, FacilityStandardStatus::class).nullable()
    val transitionalUntil = date("transitional_until").nullable()
    val suspendedFrom = varchar("suspended_from", 7).nullable()
    val suspendedTo = varchar("suspended_to", 7).nullable()
    val validFrom = date("valid_from")
    val validTo = date("valid_to").nullable()

    override fun idOf(record: FacilityStandard) = record.id
    override fun read(row: ResultRow) = FacilityStandard(
        row[id],
        row[medicalInstitutionId],
        row[wardId],
        row[name],
        row[notation],
        row[nursingRatio],
        row[nursingNeedType],
        row[coveredNotations],
        row[previousStandardId],
        row[submittedOn],
        row[returnedReason],
        row[copyStorageKey],
        row[acceptanceNumber],
        row[acceptedOn],
        row[status],
        row[transitionalUntil],
        row[suspendedFrom],
        row[suspendedTo],
        row[validFrom],
        row[validTo],
    )
    override fun write(to: UpdateBuilder<*>, record: FacilityStandard) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[wardId] = record.wardId
        to[name] = record.name
        to[notation] = record.notation
        to[nursingRatio] = record.nursingRatio
        to[nursingNeedType] = record.nursingNeedType
        to[coveredNotations] = record.coveredNotations
        to[previousStandardId] = record.previousStandardId
        to[submittedOn] = record.submittedOn
        to[returnedReason] = record.returnedReason
        to[copyStorageKey] = record.copyStorageKey
        to[acceptanceNumber] = record.acceptanceNumber
        to[acceptedOn] = record.acceptedOn
        to[status] = record.status
        to[transitionalUntil] = record.transitionalUntil
        to[suspendedFrom] = record.suspendedFrom
        to[suspendedTo] = record.suspendedTo
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
    }
}

/** 届出に関する用件と期限（再届出、定例報告、変更の届出、実績報告）：種類 */
enum class FacilityTaskKind { 経過措置の再届出, `８月の定例報告`, 変更届, 実績報告 }

@GraphQLDescription("届出に関する用件と期限（再届出、定例報告、変更の届出、実績報告）。")
data class FacilityTask(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("施設基準") val facilityStandardId: Long? = null,
    @GraphQLDescription("種類") val kind: FacilityTaskKind,
    @GraphQLDescription("様式の番号") val formNumber: String? = null,
    @GraphQLDescription("提出期限") val dueOn: LocalDate,
    @GraphQLDescription("猶予される提出日") val graceUntil: LocalDate? = null,
    @GraphQLDescription("完了日") val completedOn: LocalDate? = null,
    @GraphQLDescription("担当者") val staffId: Long? = null,
)

object FacilityTaskTable : RecordTable<FacilityTask>("facility_task", "届出に関する用件と期限") {
    val medicalInstitutionId = long("medical_institution_id")
    val facilityStandardId = long("facility_standard_id").nullable()
    val kind = enumerationByName("kind", 30, FacilityTaskKind::class)
    val formNumber = varchar("form_number", 20).nullable()
    val dueOn = date("due_on")
    val graceUntil = date("grace_until").nullable()
    val completedOn = date("completed_on").nullable()
    val staffId = long("staff_id").nullable()

    override fun idOf(record: FacilityTask) = record.id
    override fun read(row: ResultRow) = FacilityTask(
        row[id],
        row[medicalInstitutionId],
        row[facilityStandardId],
        row[kind],
        row[formNumber],
        row[dueOn],
        row[graceUntil],
        row[completedOn],
        row[staffId],
    )
    override fun write(to: UpdateBuilder<*>, record: FacilityTask) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[facilityStandardId] = record.facilityStandardId
        to[kind] = record.kind
        to[formNumber] = record.formNumber
        to[dueOn] = record.dueOn
        to[graceUntil] = record.graceUntil
        to[completedOn] = record.completedOn
        to[staffId] = record.staffId
    }
}
