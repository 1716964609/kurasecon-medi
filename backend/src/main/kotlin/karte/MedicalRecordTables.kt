// 電子カルテの表（docs/entity-model.md）
package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.generator.annotations.GraphQLIgnore
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

@GraphQLDescription("記録の分類（記録タブ）。入院、看護、リハビリ、手術は固定で、それ以外は独自に作る。")
data class ClinicalDocumentType(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("名称") val name: String,
    @GraphQLDescription("固定かどうか") val isFixed: Boolean,
    @GraphQLDescription("順序") val sortOrder: Int,
)

object ClinicalDocumentTypeTable : RecordTable<ClinicalDocumentType>("clinical_document_type", "記録の分類") {
    val medicalInstitutionId = long("medical_institution_id")
    val name = varchar("name", 100)
    val isFixed = bool("is_fixed")
    val sortOrder = integer("sort_order")

    override fun idOf(record: ClinicalDocumentType) = record.id
    override fun read(row: ResultRow) = ClinicalDocumentType(
        row[id],
        row[medicalInstitutionId],
        row[name],
        row[isFixed],
        row[sortOrder],
    )
    override fun write(to: UpdateBuilder<*>, record: ClinicalDocumentType) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[name] = record.name
        to[isFixed] = record.isFixed
        to[sortOrder] = record.sortOrder
    }
}

@GraphQLDescription("記録用のテンプレート。")
data class RecordTemplate(
    val id: Long = 0,
    @GraphQLDescription("分類") val clinicalDocumentTypeId: Long,
    @GraphQLDescription("名称") val name: String,
    @GraphQLDescription("内容") val content: String,
)

object RecordTemplateTable : RecordTable<RecordTemplate>("record_template", "記録用のテンプレート") {
    val clinicalDocumentTypeId = long("clinical_document_type_id")
    val name = varchar("name", 200)
    val content = text("content")

    override fun idOf(record: RecordTemplate) = record.id
    override fun read(row: ResultRow) = RecordTemplate(
        row[id],
        row[clinicalDocumentTypeId],
        row[name],
        row[content],
    )
    override fun write(to: UpdateBuilder<*>, record: RecordTemplate) {
        to[clinicalDocumentTypeId] = record.clinicalDocumentTypeId
        to[name] = record.name
        to[content] = record.content
    }
}

/** 1 件の診療記録（文書記録物）：状態 */
enum class ClinicalDocumentStatus { 未承認, 承認済, 削除済 }

/** 1 件の診療記録（文書記録物）：書き方の形式（標準仕様 別紙4） */
enum class ClinicalDocumentFormat { フリー, SOAP, フォーカス }

@GraphQLDescription("1 件の診療記録（文書記録物）。")
data class ClinicalDocument(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("分類。外来診療録には分類がない") val clinicalDocumentTypeId: Long? = null,
    @GraphQLDescription("外来受診") val sessionId: Long? = null,
    @GraphQLDescription("入院") val hospitalizationId: Long? = null,
    @GraphQLDescription("作成者") val authorId: Long,
    @GraphQLDescription("本文（書式付きの文書）") val content: String,
    @GraphQLDescription("実施日時") val performedAt: OffsetDateTime,
    @GraphQLDescription("状態") val status: ClinicalDocumentStatus,
    @GraphQLDescription("書き方の形式（標準仕様 別紙4）") val format: ClinicalDocumentFormat? = null,
    @GraphQLDescription("承認した医師") val approvedBy: Long? = null,
)

object ClinicalDocumentTable : RecordTable<ClinicalDocument>("clinical_document", "1 件の診療記録") {
    val patientId = long("patient_id")
    val clinicalDocumentTypeId = long("clinical_document_type_id").nullable()
    val sessionId = long("session_id").nullable()
    val hospitalizationId = long("hospitalization_id").nullable()
    val authorId = long("author_id")
    val content = text("content")
    val performedAt = timestampWithTimeZone("performed_at")
    val status = enumerationByName("status", 20, ClinicalDocumentStatus::class)
    val format = enumerationByName("format", 10, ClinicalDocumentFormat::class).nullable()
    val approvedBy = long("approved_by").nullable()

    override fun idOf(record: ClinicalDocument) = record.id
    override fun read(row: ResultRow) = ClinicalDocument(
        row[id],
        row[patientId],
        row[clinicalDocumentTypeId],
        row[sessionId],
        row[hospitalizationId],
        row[authorId],
        row[content],
        row[performedAt],
        row[status],
        row[format],
        row[approvedBy],
    )
    override fun write(to: UpdateBuilder<*>, record: ClinicalDocument) {
        to[patientId] = record.patientId
        to[clinicalDocumentTypeId] = record.clinicalDocumentTypeId
        to[sessionId] = record.sessionId
        to[hospitalizationId] = record.hospitalizationId
        to[authorId] = record.authorId
        to[content] = record.content
        to[performedAt] = record.performedAt
        to[status] = record.status
        to[format] = record.format
        to[approvedBy] = record.approvedBy
    }
}

@GraphQLDescription("記録の変更履歴。")
data class ClinicalDocumentRevision(
    val id: Long = 0,
    @GraphQLDescription("記録") val clinicalDocumentId: Long,
    @GraphQLDescription("編集者") val editedBy: Long,
    @GraphQLDescription("編集日時") val editedAt: OffsetDateTime,
    @GraphQLDescription("当時の本文") val content: String,
)

object ClinicalDocumentRevisionTable : RecordTable<ClinicalDocumentRevision>("clinical_document_revision", "記録の変更履歴") {
    val clinicalDocumentId = long("clinical_document_id")
    val editedBy = long("edited_by")
    val editedAt = timestampWithTimeZone("edited_at")
    val content = text("content")

    override fun idOf(record: ClinicalDocumentRevision) = record.id
    override fun read(row: ResultRow) = ClinicalDocumentRevision(
        row[id],
        row[clinicalDocumentId],
        row[editedBy],
        row[editedAt],
        row[content],
    )
    override fun write(to: UpdateBuilder<*>, record: ClinicalDocumentRevision) {
        to[clinicalDocumentId] = record.clinicalDocumentId
        to[editedBy] = record.editedBy
        to[editedAt] = record.editedAt
        to[content] = record.content
    }
}

/** 編集中のロック。互いの上書きを防ぐ：対象 */
enum class EditLockTargetKind { 診療記録, オーダー }

@GraphQLDescription("編集中のロック。互いの上書きを防ぐ。")
data class EditLock(
    val id: Long = 0,
    @GraphQLDescription("対象") val targetKind: EditLockTargetKind,
    @GraphQLDescription("対象の ID") val targetId: Long,
    @GraphQLDescription("編集者") val staffId: Long,
    @GraphQLDescription("取得日時") val lockedAt: OffsetDateTime,
)

object EditLockTable : RecordTable<EditLock>("edit_lock", "編集中のロック") {
    val targetKind = enumerationByName("target_kind", 20, EditLockTargetKind::class)
    val targetId = long("target_id")
    val staffId = long("staff_id")
    val lockedAt = timestampWithTimeZone("locked_at")

    override fun idOf(record: EditLock) = record.id
    override fun read(row: ResultRow) = EditLock(
        row[id],
        row[targetKind],
        row[targetId],
        row[staffId],
        row[lockedAt],
    )
    override fun write(to: UpdateBuilder<*>, record: EditLock) {
        to[targetKind] = record.targetKind
        to[targetId] = record.targetId
        to[staffId] = record.staffId
        to[lockedAt] = record.lockedAt
    }
}

/** 患者の傷病名。ドメイン図の PatientReceiptDisease：入外区分 */
enum class PatientDiseaseScope { 外来, 入院, `入院・外来` }

/** 患者の傷病名。ドメイン図の PatientReceiptDisease：DPC での役割 */
enum class PatientDiseaseDpcRole { 主傷病, 入院の契機, 医療資源を最も投入, `医療資源を２番目に投入`, 入院時併存症, 入院後発症疾患 }

/** 患者の傷病名。ドメイン図の PatientReceiptDisease：転帰 */
enum class PatientDiseaseOutcome { 治癒, 軽快, 中止, 死亡, 転医 }

/** 患者の傷病名。ドメイン図の PatientReceiptDisease：職務上の傷病かどうか（標準仕様 別紙4） */
enum class PatientDiseaseIsWorkRelated { 不明, 職務上, 職務外 }

/** 患者の傷病名。ドメイン図の PatientReceiptDisease：状態 */
enum class PatientDiseaseStatus { 未承認, 承認済 }

@GraphQLDescription("患者の傷病名。ドメイン図の PatientReceiptDisease。")
data class PatientDisease(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("病名") val diseaseMasterId: Long,
    @GraphQLDescription("修飾語を付けた後の名称") val displayName: String,
    @GraphQLDescription("主病かどうか") val isMain: Boolean,
    @GraphQLDescription("疑いかどうか") val isSuspected: Boolean,
    @GraphQLDescription("入外区分") val scope: PatientDiseaseScope,
    @GraphQLDescription("DPC での役割") val dpcRole: PatientDiseaseDpcRole? = null,
    @GraphQLDescription("管理料の対象") val managementFee: String? = null,
    @GraphQLDescription("開始日") val startDate: LocalDate,
    @GraphQLDescription("転帰日") val endDate: LocalDate? = null,
    @GraphQLDescription("転帰") val outcome: PatientDiseaseOutcome? = null,
    @GraphQLDescription("レセプトに載せるか") val showsOnReceipt: Boolean,
    @GraphQLDescription("統計用の病名かどうか（標準仕様 別紙4）") val isForStatistics: Boolean? = null,
    @GraphQLDescription("職務上の傷病かどうか（標準仕様 別紙4）") val isWorkRelated: PatientDiseaseIsWorkRelated? = null,
    @GraphQLDescription("特定の保険のレセプトだけに載せる") val insuranceCombinationId: Long? = null,
    @GraphQLDescription("状態") val status: PatientDiseaseStatus,
    @GraphQLDescription("原因となった事故。その事故を含むすべての保険組合せの文書に載る（BR-367）") val patientTrafficAccidentId: Long? = null,
    /** 転帰を、事故の治療の終わりと一緒に付けたか（UC-089 A6） */
    @get:GraphQLIgnore val isEndedWithAccident: Boolean = false,
)

object PatientDiseaseTable : RecordTable<PatientDisease>("patient_disease", "患者の傷病名") {
    val patientId = long("patient_id")
    val diseaseMasterId = long("disease_master_id")
    val displayName = varchar("display_name", 300)
    val isMain = bool("is_main")
    val isSuspected = bool("is_suspected")
    val scope = enumerationByName("scope", 10, PatientDiseaseScope::class)
    val dpcRole = enumerationByName("dpc_role", 30, PatientDiseaseDpcRole::class).nullable()
    val managementFee = varchar("management_fee", 50).nullable()
    val startDate = date("start_date")
    val endDate = date("end_date").nullable()
    val outcome = enumerationByName("outcome", 10, PatientDiseaseOutcome::class).nullable()
    val showsOnReceipt = bool("shows_on_receipt")
    val isForStatistics = bool("is_for_statistics").nullable()
    val isWorkRelated = enumerationByName("is_work_related", 10, PatientDiseaseIsWorkRelated::class).nullable()
    val insuranceCombinationId = long("insurance_combination_id").nullable()
    val status = enumerationByName("status", 20, PatientDiseaseStatus::class)
    val patientTrafficAccidentId = long("patient_traffic_accident_id").nullable()
    val isEndedWithAccident = bool("is_ended_with_accident")

    override fun idOf(record: PatientDisease) = record.id
    override fun read(row: ResultRow) = PatientDisease(
        row[id],
        row[patientId],
        row[diseaseMasterId],
        row[displayName],
        row[isMain],
        row[isSuspected],
        row[scope],
        row[dpcRole],
        row[managementFee],
        row[startDate],
        row[endDate],
        row[outcome],
        row[showsOnReceipt],
        row[isForStatistics],
        row[isWorkRelated],
        row[insuranceCombinationId],
        row[status],
        row[patientTrafficAccidentId],
        row[isEndedWithAccident],
    )
    override fun write(to: UpdateBuilder<*>, record: PatientDisease) {
        to[patientId] = record.patientId
        to[diseaseMasterId] = record.diseaseMasterId
        to[displayName] = record.displayName
        to[isMain] = record.isMain
        to[isSuspected] = record.isSuspected
        to[scope] = record.scope
        to[dpcRole] = record.dpcRole
        to[managementFee] = record.managementFee
        to[startDate] = record.startDate
        to[endDate] = record.endDate
        to[outcome] = record.outcome
        to[showsOnReceipt] = record.showsOnReceipt
        to[isForStatistics] = record.isForStatistics
        to[isWorkRelated] = record.isWorkRelated
        to[insuranceCombinationId] = record.insuranceCombinationId
        to[status] = record.status
        to[patientTrafficAccidentId] = record.patientTrafficAccidentId
        to[isEndedWithAccident] = record.isEndedWithAccident
    }
}

/** 傷病名の修飾語（例：「急性」「右側」）：病名の前に付けるか後に付けるか */
enum class PatientDiseaseModifierPosition { 接頭語, 接尾語 }

@GraphQLDescription("傷病名の修飾語（例：「急性」「右側」）。")
data class PatientDiseaseModifier(
    val id: Long = 0,
    @GraphQLDescription("傷病名") val patientDiseaseId: Long,
    @GraphQLDescription("修飾語のコード") val modifierCode: String,
    @GraphQLDescription("修飾語") val name: String,
    @GraphQLDescription("病名の前に付けるか後に付けるか") val position: PatientDiseaseModifierPosition,
    @GraphQLDescription("順序") val sortOrder: Int,
)

object PatientDiseaseModifierTable : RecordTable<PatientDiseaseModifier>("patient_disease_modifier", "傷病名の修飾語") {
    val patientDiseaseId = long("patient_disease_id")
    val modifierCode = varchar("modifier_code", 10)
    val name = varchar("name", 100)
    val position = enumerationByName("position", 10, PatientDiseaseModifierPosition::class)
    val sortOrder = integer("sort_order")

    override fun idOf(record: PatientDiseaseModifier) = record.id
    override fun read(row: ResultRow) = PatientDiseaseModifier(
        row[id],
        row[patientDiseaseId],
        row[modifierCode],
        row[name],
        row[position],
        row[sortOrder],
    )
    override fun write(to: UpdateBuilder<*>, record: PatientDiseaseModifier) {
        to[patientDiseaseId] = record.patientDiseaseId
        to[modifierCode] = record.modifierCode
        to[name] = record.name
        to[position] = record.position
        to[sortOrder] = record.sortOrder
    }
}

/** 職員が診療録または傷病名を変更した後、担当医に送る確認の依頼：状態 */
enum class ConfirmationRequestStatus { 未確認, 承認済, 破棄済 }

@GraphQLDescription("職員が診療録または傷病名を変更した後、担当医に送る確認の依頼。")
data class ConfirmationRequest(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("対象の記録") val clinicalDocumentId: Long? = null,
    @GraphQLDescription("対象の傷病名") val patientDiseaseId: Long? = null,
    @GraphQLDescription("変更した職員") val requestedBy: Long,
    @GraphQLDescription("担当医") val doctorId: Long,
    @GraphQLDescription("状態") val status: ConfirmationRequestStatus,
    @GraphQLDescription("処理日時") val decidedAt: OffsetDateTime? = null,
    @GraphQLDescription("変更前の内容。破棄したときに戻す。新しく作ったものなら空") val previousContent: String? = null,
    @GraphQLDescription("職員が最後に変更した日時") val editedAt: OffsetDateTime? = null,
)

object ConfirmationRequestTable : RecordTable<ConfirmationRequest>("confirmation_request", "職員が診療録または傷病名を変更した後、担当医に送る確認の依頼") {
    val patientId = long("patient_id")
    val clinicalDocumentId = long("clinical_document_id").nullable()
    val patientDiseaseId = long("patient_disease_id").nullable()
    val requestedBy = long("requested_by")
    val doctorId = long("doctor_id")
    val status = enumerationByName("status", 20, ConfirmationRequestStatus::class)
    val decidedAt = timestampWithTimeZone("decided_at").nullable()
    val previousContent = text("previous_content").nullable()
    val editedAt = timestampWithTimeZone("edited_at").nullable()

    override fun idOf(record: ConfirmationRequest) = record.id
    override fun read(row: ResultRow) = ConfirmationRequest(
        row[id],
        row[patientId],
        row[clinicalDocumentId],
        row[patientDiseaseId],
        row[requestedBy],
        row[doctorId],
        row[status],
        row[decidedAt],
        row[previousContent],
        row[editedAt],
    )
    override fun write(to: UpdateBuilder<*>, record: ConfirmationRequest) {
        to[patientId] = record.patientId
        to[clinicalDocumentId] = record.clinicalDocumentId
        to[patientDiseaseId] = record.patientDiseaseId
        to[requestedBy] = record.requestedBy
        to[doctorId] = record.doctorId
        to[status] = record.status
        to[decidedAt] = record.decidedAt
        to[previousContent] = record.previousContent
        to[editedAt] = record.editedAt
    }
}

@GraphQLDescription("数値と評価の分類（標準分類と独自の分類）。")
data class MeasurementCategory(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("名称（例：「バイタルサイン」「GLIM基準」）") val name: String,
    @GraphQLDescription("標準分類かどうか") val isStandard: Boolean,
    @GraphQLDescription("順序") val sortOrder: Int,
)

object MeasurementCategoryTable : RecordTable<MeasurementCategory>("measurement_category", "数値と評価の分類") {
    val medicalInstitutionId = long("medical_institution_id")
    val name = varchar("name", 200)
    val isStandard = bool("is_standard")
    val sortOrder = integer("sort_order")

    override fun idOf(record: MeasurementCategory) = record.id
    override fun read(row: ResultRow) = MeasurementCategory(
        row[id],
        row[medicalInstitutionId],
        row[name],
        row[isStandard],
        row[sortOrder],
    )
    override fun write(to: UpdateBuilder<*>, record: MeasurementCategory) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[name] = record.name
        to[isStandard] = record.isStandard
        to[sortOrder] = record.sortOrder
    }
}

/** 分類の中の 1 項目：入力形式 */
enum class MeasurementItemInputType { 文字, 数字, 日付, 日時, 時刻, 単一選択, 複数選択, ファイル, 合計 }

/** 分類の中の 1 項目：合計の方法 */
enum class MeasurementItemAggregateMethod { 合計, 平均, 最大, 最小 }

@GraphQLDescription("分類の中の 1 項目。")
data class MeasurementItem(
    val id: Long = 0,
    @GraphQLDescription("分類") val measurementCategoryId: Long,
    @GraphQLDescription("セクション") val section: String? = null,
    @GraphQLDescription("項目名") val name: String,
    @GraphQLDescription("入力形式") val inputType: MeasurementItemInputType,
    @GraphQLDescription("単位") val unit: String? = null,
    @GraphQLDescription("入力時の説明") val description: String? = null,
    @GraphQLDescription("小数点以下の桁数") val decimalPlaces: Int? = null,
    @GraphQLDescription("測定器の「Hi」と「Lo」を受け付けるか。血糖だけに使う（BR-251）") val acceptsOutOfRange: Boolean,
    @GraphQLDescription("合計の方法") val aggregateMethod: MeasurementItemAggregateMethod? = null,
    @GraphQLDescription("初期状態で表示するか") val isVisibleByDefault: Boolean,
    @GraphQLDescription("必須かどうか") val isRequired: Boolean,
    @GraphQLDescription("廃止日。以後は入力できず、過去の値も変更できない") val abolishedOn: LocalDate? = null,
)

object MeasurementItemTable : RecordTable<MeasurementItem>("measurement_item", "分類の中の 1 項目") {
    val measurementCategoryId = long("measurement_category_id")
    val section = varchar("section", 200).nullable()
    val name = varchar("name", 200)
    val inputType = enumerationByName("input_type", 20, MeasurementItemInputType::class)
    val unit = varchar("unit", 20).nullable()
    val description = varchar("description", 500).nullable()
    val decimalPlaces = integer("decimal_places").nullable()
    val acceptsOutOfRange = bool("accepts_out_of_range")
    val aggregateMethod = enumerationByName("aggregate_method", 10, MeasurementItemAggregateMethod::class).nullable()
    val isVisibleByDefault = bool("is_visible_by_default")
    val isRequired = bool("is_required")
    val abolishedOn = date("abolished_on").nullable()

    override fun idOf(record: MeasurementItem) = record.id
    override fun read(row: ResultRow) = MeasurementItem(
        row[id],
        row[measurementCategoryId],
        row[section],
        row[name],
        row[inputType],
        row[unit],
        row[description],
        row[decimalPlaces],
        row[acceptsOutOfRange],
        row[aggregateMethod],
        row[isVisibleByDefault],
        row[isRequired],
        row[abolishedOn],
    )
    override fun write(to: UpdateBuilder<*>, record: MeasurementItem) {
        to[measurementCategoryId] = record.measurementCategoryId
        to[section] = record.section
        to[name] = record.name
        to[inputType] = record.inputType
        to[unit] = record.unit
        to[description] = record.description
        to[decimalPlaces] = record.decimalPlaces
        to[acceptsOutOfRange] = record.acceptsOutOfRange
        to[aggregateMethod] = record.aggregateMethod
        to[isVisibleByDefault] = record.isVisibleByDefault
        to[isRequired] = record.isRequired
        to[abolishedOn] = record.abolishedOn
    }
}

@GraphQLDescription("単一選択と複数選択の選択肢。")
data class MeasurementItemOption(
    val id: Long = 0,
    @GraphQLDescription("項目") val measurementItemId: Long,
    @GraphQLDescription("表示") val label: String,
    @GraphQLDescription("点数") val score: Int? = null,
)

object MeasurementItemOptionTable : RecordTable<MeasurementItemOption>("measurement_item_option", "単一選択と複数選択の選択肢") {
    val measurementItemId = long("measurement_item_id")
    val label = varchar("label", 200)
    val score = integer("score").nullable()

    override fun idOf(record: MeasurementItemOption) = record.id
    override fun read(row: ResultRow) = MeasurementItemOption(
        row[id],
        row[measurementItemId],
        row[label],
        row[score],
    )
    override fun write(to: UpdateBuilder<*>, record: MeasurementItemOption) {
        to[measurementItemId] = record.measurementItemId
        to[label] = record.label
        to[score] = record.score
    }
}

/** 年齢区分ごとの正常範囲。変わっても上書きせず、実施した日の範囲で異常を判定する（BR-071）※：区分 */
enum class NormalRangeAgeGroup { 成人, 学童, 幼児, 乳児 }

@GraphQLDescription("年齢区分ごとの正常範囲。変わっても上書きせず、実施した日の範囲で異常を判定する（BR-071）※。")
data class NormalRange(
    val id: Long = 0,
    @GraphQLDescription("項目") val measurementItemId: Long,
    @GraphQLDescription("区分") val ageGroup: NormalRangeAgeGroup,
    @GraphQLDescription("下限") val lowerLimit: BigDecimal? = null,
    @GraphQLDescription("上限") val upperLimit: BigDecimal? = null,
    @GraphQLDescription("使い始める日") val validFrom: LocalDate,
    @GraphQLDescription("使い終わる日") val validTo: LocalDate? = null,
)

object NormalRangeTable : RecordTable<NormalRange>("normal_range", "年齢区分ごとの正常範囲") {
    val measurementItemId = long("measurement_item_id")
    val ageGroup = enumerationByName("age_group", 10, NormalRangeAgeGroup::class)
    val lowerLimit = decimal("lower_limit", 10, 2).nullable()
    val upperLimit = decimal("upper_limit", 10, 2).nullable()
    val validFrom = date("valid_from")
    val validTo = date("valid_to").nullable()

    override fun idOf(record: NormalRange) = record.id
    override fun read(row: ResultRow) = NormalRange(
        row[id],
        row[measurementItemId],
        row[ageGroup],
        row[lowerLimit],
        row[upperLimit],
        row[validFrom],
        row[validTo],
    )
    override fun write(to: UpdateBuilder<*>, record: NormalRange) {
        to[measurementItemId] = record.measurementItemId
        to[ageGroup] = record.ageGroup
        to[lowerLimit] = record.lowerLimit
        to[upperLimit] = record.upperLimit
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
    }
}

@GraphQLDescription("患者ごとに、どの項目を表示するかを決める。")
data class PatientMeasurementItemVisibility(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("項目") val measurementItemId: Long,
    @GraphQLDescription("表示するか") val isVisible: Boolean,
)

object PatientMeasurementItemVisibilityTable : RecordTable<PatientMeasurementItemVisibility>("patient_measurement_item_visibility", "患者ごとに、どの項目を表示するかを決める") {
    val patientId = long("patient_id")
    val measurementItemId = long("measurement_item_id")
    val isVisible = bool("is_visible")

    override fun idOf(record: PatientMeasurementItemVisibility) = record.id
    override fun read(row: ResultRow) = PatientMeasurementItemVisibility(
        row[id],
        row[patientId],
        row[measurementItemId],
        row[isVisible],
    )
    override fun write(to: UpdateBuilder<*>, record: PatientMeasurementItemVisibility) {
        to[patientId] = record.patientId
        to[measurementItemId] = record.measurementItemId
        to[isVisible] = record.isVisible
    }
}

@GraphQLDescription("1 回の入力（数値記録物）。")
data class MeasurementRecord(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("分類") val measurementCategoryId: Long,
    @GraphQLDescription("記録日時") val recordedAt: OffsetDateTime,
    @GraphQLDescription("入力者") val recordedBy: Long,
    @GraphQLDescription("最後に編集した職員") val updatedBy: Long? = null,
    @GraphQLDescription("最後に編集した日時") val updatedAt: OffsetDateTime? = null,
    @GraphQLDescription("削除したか") val isDeleted: Boolean,
)

object MeasurementRecordTable : RecordTable<MeasurementRecord>("measurement_record", "1 回の入力") {
    val patientId = long("patient_id")
    val measurementCategoryId = long("measurement_category_id")
    val recordedAt = timestampWithTimeZone("recorded_at")
    val recordedBy = long("recorded_by")
    val updatedBy = long("updated_by").nullable()
    val updatedAt = timestampWithTimeZone("updated_at").nullable()
    val isDeleted = bool("is_deleted")

    override fun idOf(record: MeasurementRecord) = record.id
    override fun read(row: ResultRow) = MeasurementRecord(
        row[id],
        row[patientId],
        row[measurementCategoryId],
        row[recordedAt],
        row[recordedBy],
        row[updatedBy],
        row[updatedAt],
        row[isDeleted],
    )
    override fun write(to: UpdateBuilder<*>, record: MeasurementRecord) {
        to[patientId] = record.patientId
        to[measurementCategoryId] = record.measurementCategoryId
        to[recordedAt] = record.recordedAt
        to[recordedBy] = record.recordedBy
        to[updatedBy] = record.updatedBy
        to[updatedAt] = record.updatedAt
        to[isDeleted] = record.isDeleted
    }
}

@GraphQLDescription("数値記録物の変更履歴。直す前の内容を 1 件ずつ残す（BR-235）。")
data class MeasurementRecordRevision(
    val id: Long = 0,
    @GraphQLDescription("記録") val measurementRecordId: Long,
    @GraphQLDescription("編集者") val editedBy: Long,
    @GraphQLDescription("編集日時") val editedAt: OffsetDateTime,
    @GraphQLDescription("直す前の記録日時、値、備考") val content: String,
)

object MeasurementRecordRevisionTable : RecordTable<MeasurementRecordRevision>("measurement_record_revision", "数値記録物の変更履歴") {
    val measurementRecordId = long("measurement_record_id")
    val editedBy = long("edited_by")
    val editedAt = timestampWithTimeZone("edited_at")
    val content = text("content")

    override fun idOf(record: MeasurementRecordRevision) = record.id
    override fun read(row: ResultRow) = MeasurementRecordRevision(
        row[id],
        row[measurementRecordId],
        row[editedBy],
        row[editedAt],
        row[content],
    )
    override fun write(to: UpdateBuilder<*>, record: MeasurementRecordRevision) {
        to[measurementRecordId] = record.measurementRecordId
        to[editedBy] = record.editedBy
        to[editedAt] = record.editedAt
        to[content] = record.content
    }
}

/** 1 回の入力に含まれる各項目の値：異常の印 */
enum class MeasurementValueAbnormalFlag { H, L }

@GraphQLDescription("1 回の入力に含まれる各項目の値。")
data class MeasurementValue(
    val id: Long = 0,
    @GraphQLDescription("入力") val measurementRecordId: Long,
    @GraphQLDescription("項目") val measurementItemId: Long,
    @GraphQLDescription("値") val value: String,
    @GraphQLDescription("異常の印") val abnormalFlag: MeasurementValueAbnormalFlag? = null,
    @GraphQLDescription("備考") val memo: String? = null,
)

object MeasurementValueTable : RecordTable<MeasurementValue>("measurement_value", "1 回の入力に含まれる各項目の値") {
    val measurementRecordId = long("measurement_record_id")
    val measurementItemId = long("measurement_item_id")
    val value = varchar("value", 1000)
    val abnormalFlag = enumerationByName("abnormal_flag", 1, MeasurementValueAbnormalFlag::class).nullable()
    val memo = varchar("memo", 500).nullable()

    override fun idOf(record: MeasurementValue) = record.id
    override fun read(row: ResultRow) = MeasurementValue(
        row[id],
        row[measurementRecordId],
        row[measurementItemId],
        row[value],
        row[abnormalFlag],
        row[memo],
    )
    override fun write(to: UpdateBuilder<*>, record: MeasurementValue) {
        to[measurementRecordId] = record.measurementRecordId
        to[measurementItemId] = record.measurementItemId
        to[value] = record.value
        to[abnormalFlag] = record.abnormalFlag
        to[memo] = record.memo
    }
}

@GraphQLDescription("障害者施設等入院料などに使う医療区分。期間ごとに持つ。")
data class HospitalizationMedicalCategory(
    val id: Long = 0,
    @GraphQLDescription("入院") val hospitalizationId: Long,
    @GraphQLDescription("対象区分") val targetCategory: String,
    @GraphQLDescription("医療区分") val medicalCategory: Int,
    @GraphQLDescription("開始日") val startDate: LocalDate,
    @GraphQLDescription("終了日") val endDate: LocalDate? = null,
)

object HospitalizationMedicalCategoryTable : RecordTable<HospitalizationMedicalCategory>("hospitalization_medical_category", "障害者施設等入院料などに使う医療区分") {
    val hospitalizationId = long("hospitalization_id")
    val targetCategory = varchar("target_category", 50)
    val medicalCategory = integer("medical_category")
    val startDate = date("start_date")
    val endDate = date("end_date").nullable()

    override fun idOf(record: HospitalizationMedicalCategory) = record.id
    override fun read(row: ResultRow) = HospitalizationMedicalCategory(
        row[id],
        row[hospitalizationId],
        row[targetCategory],
        row[medicalCategory],
        row[startDate],
        row[endDate],
    )
    override fun write(to: UpdateBuilder<*>, record: HospitalizationMedicalCategory) {
        to[hospitalizationId] = record.hospitalizationId
        to[targetCategory] = record.targetCategory
        to[medicalCategory] = record.medicalCategory
        to[startDate] = record.startDate
        to[endDate] = record.endDate
    }
}

@GraphQLDescription("患者の看護計画。")
data class NursingPlan(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("看護問題") val nursingProblemId: Long,
    @GraphQLDescription("計画の内容") val plan: String,
    @GraphQLDescription("開始日時") val startedAt: OffsetDateTime,
    @GraphQLDescription("終了日時") val endedAt: OffsetDateTime? = null,
    @GraphQLDescription("終了の理由") val endReason: String? = null,
)

object NursingPlanTable : RecordTable<NursingPlan>("nursing_plan", "患者の看護計画") {
    val patientId = long("patient_id")
    val nursingProblemId = long("nursing_problem_id")
    val plan = varchar("plan", 2000)
    val startedAt = timestampWithTimeZone("started_at")
    val endedAt = timestampWithTimeZone("ended_at").nullable()
    val endReason = varchar("end_reason", 500).nullable()

    override fun idOf(record: NursingPlan) = record.id
    override fun read(row: ResultRow) = NursingPlan(
        row[id],
        row[patientId],
        row[nursingProblemId],
        row[plan],
        row[startedAt],
        row[endedAt],
        row[endReason],
    )
    override fun write(to: UpdateBuilder<*>, record: NursingPlan) {
        to[patientId] = record.patientId
        to[nursingProblemId] = record.nursingProblemId
        to[plan] = record.plan
        to[startedAt] = record.startedAt
        to[endedAt] = record.endedAt
        to[endReason] = record.endReason
    }
}

/** AI が音声または記録から作った下書き：種類 */
enum class AiDraftKind { 診察SOAP, 看護記録, リハビリ記録, IC, 退院サマリー, 看護サマリー, リハビリサマリー }

/** AI が音声または記録から作った下書き：状態 */
enum class AiDraftStatus { 下書き, 確認済, 破棄済 }

@GraphQLDescription("AI が音声または記録から作った下書き。")
data class AiDraft(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("採用後に作られた記録") val clinicalDocumentId: Long? = null,
    @GraphQLDescription("種類") val kind: AiDraftKind,
    @GraphQLDescription("文字起こし") val transcript: String? = null,
    @GraphQLDescription("下書き") val draft: String,
    @GraphQLDescription("状態") val status: AiDraftStatus,
    @GraphQLDescription("確認者") val confirmedBy: Long? = null,
    @GraphQLDescription("確認日時") val confirmedAt: OffsetDateTime? = null,
    @GraphQLDescription("聞き取ったバイタルサイン。1 行に一つ、「体温=36.5」の形") val vitals: String? = null,
    @GraphQLDescription("録音の保存場所。区切りごとに 1 行") val recordingKeys: String? = null,
    @get:GraphQLIgnore val madeBy: AiSource = AiSource.見本,
)

object AiDraftTable : RecordTable<AiDraft>("ai_draft", "AI が音声または記録から作った下書き") {
    val patientId = long("patient_id")
    val clinicalDocumentId = long("clinical_document_id").nullable()
    val kind = enumerationByName("kind", 30, AiDraftKind::class)
    val transcript = text("transcript").nullable()
    val draft = text("draft")
    val status = enumerationByName("status", 20, AiDraftStatus::class)
    val confirmedBy = long("confirmed_by").nullable()
    val confirmedAt = timestampWithTimeZone("confirmed_at").nullable()
    val vitals = text("vitals").nullable()
    val recordingKeys = text("recording_keys").nullable()
    val madeBy = enumerationByName("made_by", 20, AiSource::class)

    override fun idOf(record: AiDraft) = record.id
    override fun read(row: ResultRow) = AiDraft(
        row[id],
        row[patientId],
        row[clinicalDocumentId],
        row[kind],
        row[transcript],
        row[draft],
        row[status],
        row[confirmedBy],
        row[confirmedAt],
        row[vitals],
        row[recordingKeys],
        row[madeBy],
    )
    override fun write(to: UpdateBuilder<*>, record: AiDraft) {
        to[patientId] = record.patientId
        to[clinicalDocumentId] = record.clinicalDocumentId
        to[kind] = record.kind
        to[transcript] = record.transcript
        to[draft] = record.draft
        to[status] = record.status
        to[confirmedBy] = record.confirmedBy
        to[confirmedAt] = record.confirmedAt
        to[vitals] = record.vitals
        to[recordingKeys] = record.recordingKeys
        to[madeBy] = record.madeBy
    }
}
