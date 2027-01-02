// 国のマスター・算定ルールの表（docs/entity-model.md）
package com.sunlightjetrans.kurasecon.medi.billing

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

/** 点数表の一つの版。2 年に 1 度の改定、または年の途中の改正：状態 */
enum class ScoreTableRevisionStatus { 準備中, 確定 }

@GraphQLDescription("点数表の一つの版。2 年に 1 度の改定、または年の途中の改正。")
data class ScoreTableRevision(
    val id: Long = 0,
    @GraphQLDescription("名称（例：「令和8年6月改定」）") val name: String,
    @GraphQLDescription("施行日") val effectiveFrom: LocalDate,
    @GraphQLDescription("状態") val status: ScoreTableRevisionStatus,
    @GraphQLDescription("確定した日時") val confirmedAt: OffsetDateTime? = null,
    @GraphQLDescription("一緒に取れない項目、含まれる項目、回数の表を持つか。持たない版は、前の版の表を使う") val hasRelations: Boolean = false,
)

object ScoreTableRevisionTable : RecordTable<ScoreTableRevision>("score_table_revision", "点数表の一つの版") {
    val name = varchar("name", 100)
    val effectiveFrom = date("effective_from")
    val status = enumerationByName("status", 10, ScoreTableRevisionStatus::class)
    val confirmedAt = timestampWithTimeZone("confirmed_at").nullable()
    val hasRelations = bool("has_relations")

    override fun idOf(record: ScoreTableRevision) = record.id
    override fun read(row: ResultRow) = ScoreTableRevision(
        row[id],
        row[name],
        row[effectiveFrom],
        row[status],
        row[confirmedAt],
        row[hasRelations],
    )
    override fun write(to: UpdateBuilder<*>, record: ScoreTableRevision) {
        to[name] = record.name
        to[effectiveFrom] = record.effectiveFrom
        to[status] = record.status
        to[confirmedAt] = record.confirmedAt
        to[hasRelations] = record.hasRelations
    }
}

@GraphQLDescription("レセプトのコメントマスター。")
data class CommentMaster(
    val id: Long = 0,
    @GraphQLDescription("コード") val code: String,
    @GraphQLDescription("文面") val text: String,
    @GraphQLDescription("日付や数字などの記入が必要か") val needsValue: Boolean,
)

object CommentMasterTable : RecordTable<CommentMaster>("comment_master", "レセプトのコメントマスター") {
    val code = varchar("code", 9)
    val text = varchar("text", 500)
    val needsValue = bool("needs_value")

    override fun idOf(record: CommentMaster) = record.id
    override fun read(row: ResultRow) = CommentMaster(
        row[id],
        row[code],
        row[text],
        row[needsValue],
    )
    override fun write(to: UpdateBuilder<*>, record: CommentMaster) {
        to[code] = record.code
        to[text] = record.text
        to[needsValue] = record.needsValue
    }
}

/** 算定ルール。加算の条件、包括、背反、回数など：種類。最初の 7 種類は Henry が書いたもので、残りは点数表に基づいて補足した */
enum class CalculationRuleRuleType { 加算, 包括, 背反, 算定回数, 施設基準, 病名, 年齢, 読み替え, 準用, 割合, 時間帯, 主たるもの, 建物の人数, 範囲の包括, 条件, 時間の加算 }

/** 算定ルール。加算の条件、包括、背反、回数など：回数の単位 */
enum class CalculationRuleUnit { 日, 週, 月, 入院中, 一連 }

/** 算定ルール。加算の条件、包括、背反、回数など：回数を合計する範囲 */
enum class CalculationRuleCountScope { 外来のみ, 入院のみ, 入外通算, 診療科ごと, 紹介先ごと }

/** 算定ルール。加算の条件、包括、背反、回数など：どの日から数えるか */
enum class CalculationRuleStartPoint { 入院日, 転棟日, 初回算定日, 発症日, 手術日, 計画作成日, 診療開始日 }

/** 算定ルール。加算の条件、包括、背反、回数など：新旧どちらのルールを適用するかを決める日。明記がなければ診療日 */
enum class CalculationRuleReferenceDate { 診療日, 入院日, 開始日, 手術日 }

/** 算定ルール。加算の条件、包括、背反、回数など：時間帯の条件 */
enum class CalculationRuleTimeCondition { 時間外, 休日, 深夜, `夜間・早朝` }

@GraphQLDescription("算定ルール。加算の条件、包括、背反、回数など。")
data class CalculationRule(
    val id: Long = 0,
    @GraphQLDescription("改定の版") val scoreTableRevisionId: Long,
    @GraphQLDescription("対象の行為") val medicalProcedureMasterId: Long,
    @GraphQLDescription("種類。最初の 7 種類は Henry が書いたもので、残りは点数表に基づいて補足した") val ruleType: CalculationRuleRuleType,
    @GraphQLDescription("前提となる行為（例：乳幼児加算に対する初診料）、または相手側の行為") val relatedProcedureId: Long? = null,
    @GraphQLDescription("満たすべき条件。満たせば自動で算定し、満たさないのに算定していれば警告する") val requirement: String? = null,
    @GraphQLDescription("回数の単位") val unit: CalculationRuleUnit? = null,
    @GraphQLDescription("回数の上限") val maxCount: Int? = null,
    @GraphQLDescription("回数を合計する範囲") val countScope: CalculationRuleCountScope? = null,
    @GraphQLDescription("どの日から数えるか") val startPoint: CalculationRuleStartPoint? = null,
    @GraphQLDescription("最大日数") val maxDays: Int? = null,
    @GraphQLDescription("新旧どちらのルールを適用するかを決める日。明記がなければ診療日") val referenceDate: CalculationRuleReferenceDate,
    @GraphQLDescription("割合で加減するときの割合（95 は 100 分の 95）") val ratePercent: Int? = null,
    @GraphQLDescription("年齢の下限") val ageFrom: Int? = null,
    @GraphQLDescription("年齢の上限") val ageTo: Int? = null,
    @GraphQLDescription("時間帯の条件") val timeCondition: CalculationRuleTimeCondition? = null,
    @GraphQLDescription("診療録への記載が必要か") val needsRecord: Boolean,
    @GraphQLDescription("計画書、説明書、または同意書が必要か") val needsDocument: Boolean,
    @GraphQLDescription("データで表せない条件") val note: String? = null,
    @GraphQLDescription("根拠（区分番号、通知の項目、疑義解釈の問番号）") val source: String? = null,
)

object CalculationRuleTable : RecordTable<CalculationRule>("calculation_rule", "算定ルール") {
    val scoreTableRevisionId = long("score_table_revision_id")
    val medicalProcedureMasterId = long("medical_procedure_master_id")
    val ruleType = enumerationByName("rule_type", 20, CalculationRuleRuleType::class)
    val relatedProcedureId = long("related_procedure_id").nullable()
    val requirement = varchar("requirement", 1000).nullable()
    val unit = enumerationByName("unit", 20, CalculationRuleUnit::class).nullable()
    val maxCount = integer("max_count").nullable()
    val countScope = enumerationByName("count_scope", 20, CalculationRuleCountScope::class).nullable()
    val startPoint = enumerationByName("start_point", 30, CalculationRuleStartPoint::class).nullable()
    val maxDays = integer("max_days").nullable()
    val referenceDate = enumerationByName("reference_date", 20, CalculationRuleReferenceDate::class)
    val ratePercent = integer("rate_percent").nullable()
    val ageFrom = integer("age_from").nullable()
    val ageTo = integer("age_to").nullable()
    val timeCondition = enumerationByName("time_condition", 20, CalculationRuleTimeCondition::class).nullable()
    val needsRecord = bool("needs_record")
    val needsDocument = bool("needs_document")
    val note = varchar("note", 1000).nullable()
    val sourceColumn = varchar("source", 500).nullable()

    override fun idOf(record: CalculationRule) = record.id
    override fun read(row: ResultRow) = CalculationRule(
        row[id],
        row[scoreTableRevisionId],
        row[medicalProcedureMasterId],
        row[ruleType],
        row[relatedProcedureId],
        row[requirement],
        row[unit],
        row[maxCount],
        row[countScope],
        row[startPoint],
        row[maxDays],
        row[referenceDate],
        row[ratePercent],
        row[ageFrom],
        row[ageTo],
        row[timeCondition],
        row[needsRecord],
        row[needsDocument],
        row[note],
        row[sourceColumn],
    )
    override fun write(to: UpdateBuilder<*>, record: CalculationRule) {
        to[scoreTableRevisionId] = record.scoreTableRevisionId
        to[medicalProcedureMasterId] = record.medicalProcedureMasterId
        to[ruleType] = record.ruleType
        to[relatedProcedureId] = record.relatedProcedureId
        to[requirement] = record.requirement
        to[unit] = record.unit
        to[maxCount] = record.maxCount
        to[countScope] = record.countScope
        to[startPoint] = record.startPoint
        to[maxDays] = record.maxDays
        to[referenceDate] = record.referenceDate
        to[ratePercent] = record.ratePercent
        to[ageFrom] = record.ageFrom
        to[ageTo] = record.ageTo
        to[timeCondition] = record.timeCondition
        to[needsRecord] = record.needsRecord
        to[needsDocument] = record.needsDocument
        to[note] = record.note
        to[sourceColumn] = record.source
    }
}

/** オーダーの内容と診療行為の対応：オーダーの種類 */
enum class OrderCostRuleOrderKind { 照射, 輸血, リハビリ }

/** オーダーの内容と診療行為の対応：費用の中での役割。割合を掛ける相手と、月 1 回の相手を見分ける */
enum class OrderCostRuleRole {
    透視診断, 写真診断, 撮影, 造影剤注入手技, 造影剤使用加算, 年齢の加算, 電子画像管理加算, コンピューター断層診断, 輸血料, リハビリの加算, 起算日のコメント, 状態のコメント;

    /** 診療行為ではなく、選択式コメントを付ける役割か */
    @get:GraphQLIgnore
    val isComment get() = this == 起算日のコメント || this == 状態のコメント
}

/** オーダーの内容と診療行為の対応：数量の求め方 */
enum class OrderCostRuleQuantityBasis { `1回`, 枚数, `輸血量の最初の200mL`, 輸血量の残り, 単位数 }

@GraphQLDescription("オーダーの内容と診療行為の対応。診療行為のコードを持たない照射と輸血の費用と、リハビリの加算を、データで決める（BR-265、BR-269）")
data class OrderCostRule(
    val id: Long = 0,
    @GraphQLDescription("改定の版") val scoreTableRevisionId: Long,
    @GraphQLDescription("オーダーの種類") val orderKind: OrderCostRuleOrderKind,
    @GraphQLDescription("当てはまる条件。「名前=値」を 1 行に一つ書き、すべてを満たすときに当てはまる") val requirement: String,
    @GraphQLDescription("算定する行為。コメントを付ける役割では空") val medicalProcedureMasterId: Long?,
    @GraphQLDescription("費用の中での役割") val role: OrderCostRuleRole,
    @GraphQLDescription("数量の求め方") val quantityBasis: OrderCostRuleQuantityBasis,
    @GraphQLDescription("根拠（区分番号、通知の項目）") val source: String,
    @GraphQLDescription("付ける選択式コメント。行為を算定する役割では空") val commentMasterId: Long? = null,
)

object OrderCostRuleTable : RecordTable<OrderCostRule>("order_cost_rule", "オーダーと診療行為の対応") {
    val scoreTableRevisionId = long("score_table_revision_id")
    val orderKind = enumerationByName("order_kind", 20, OrderCostRuleOrderKind::class)
    val requirement = varchar("requirement", 1000)
    val medicalProcedureMasterId = long("medical_procedure_master_id").nullable()
    val role = enumerationByName("role", 30, OrderCostRuleRole::class)
    val quantityBasis = enumerationByName("quantity_basis", 20, OrderCostRuleQuantityBasis::class)
    val sourceColumn = varchar("source", 500)
    val commentMasterId = long("comment_master_id").nullable()

    override fun idOf(record: OrderCostRule) = record.id
    override fun read(row: ResultRow) = OrderCostRule(
        row[id],
        row[scoreTableRevisionId],
        row[orderKind],
        row[requirement],
        row[medicalProcedureMasterId],
        row[role],
        row[quantityBasis],
        row[sourceColumn],
        row[commentMasterId],
    )
    override fun write(to: UpdateBuilder<*>, record: OrderCostRule) {
        to[scoreTableRevisionId] = record.scoreTableRevisionId
        to[orderKind] = record.orderKind
        to[requirement] = record.requirement
        to[medicalProcedureMasterId] = record.medicalProcedureMasterId
        to[role] = record.role
        to[quantityBasis] = record.quantityBasis
        to[sourceColumn] = record.source
        to[commentMasterId] = record.commentMasterId
    }
}

/** 施設基準ごとに満たすべき条件と計算方法：どの期間の実績を使うか */
enum class FacilityCriterionPeriodType { `直近１月`, `直近３月`, `直近４月`, `直近６月`, `直近１年`, `前年１～１２月`, 前年度 }

/** 施設基準ごとに満たすべき条件と計算方法：比較の方法 */
enum class FacilityCriterionComparison { 以上, 以下, 未満 }

/** 施設基準ごとに満たすべき条件と計算方法：端数処理 */
enum class FacilityCriterionRounding { 切上げ, 切捨て, 四捨五入, なし }

@GraphQLDescription("施設基準ごとに満たすべき条件と計算方法。")
data class FacilityCriterion(
    val id: Long = 0,
    @GraphQLDescription("略称") val notation: String,
    @GraphQLDescription("条件（例：「直近３月の平均在院日数」）") val name: String,
    @GraphQLDescription("分子と分母の定義") val formula: String,
    @GraphQLDescription("計算から除く患者または日") val exclusion: String? = null,
    @GraphQLDescription("どの期間の実績を使うか") val periodType: FacilityCriterionPeriodType,
    @GraphQLDescription("基準値") val threshold: BigDecimal,
    @GraphQLDescription("比較の方法") val comparison: FacilityCriterionComparison,
    @GraphQLDescription("一時的な変動が認められる月数。この規定がなければ空") val toleranceMonths: Int? = null,
    @GraphQLDescription("届け出るときに使う様式") val formNumber: String? = null,
    @GraphQLDescription("端数処理") val rounding: FacilityCriterionRounding,
    @GraphQLDescription("適用開始日") val effectiveFrom: LocalDate,
    @GraphQLDescription("適用終了日") val effectiveTo: LocalDate? = null,
)

object FacilityCriterionTable : RecordTable<FacilityCriterion>("facility_criterion", "施設基準ごとに満たすべき条件と計算方法") {
    val notation = varchar("notation", 50)
    val name = varchar("name", 300)
    val formula = varchar("formula", 2000)
    val exclusion = varchar("exclusion", 2000).nullable()
    val periodType = enumerationByName("period_type", 30, FacilityCriterionPeriodType::class)
    val threshold = decimal("threshold", 10, 3)
    val comparison = enumerationByName("comparison", 10, FacilityCriterionComparison::class)
    val toleranceMonths = integer("tolerance_months").nullable()
    val formNumber = varchar("form_number", 20).nullable()
    val rounding = enumerationByName("rounding", 20, FacilityCriterionRounding::class)
    val effectiveFrom = date("effective_from")
    val effectiveTo = date("effective_to").nullable()

    override fun idOf(record: FacilityCriterion) = record.id
    override fun read(row: ResultRow) = FacilityCriterion(
        row[id],
        row[notation],
        row[name],
        row[formula],
        row[exclusion],
        row[periodType],
        row[threshold],
        row[comparison],
        row[toleranceMonths],
        row[formNumber],
        row[rounding],
        row[effectiveFrom],
        row[effectiveTo],
    )
    override fun write(to: UpdateBuilder<*>, record: FacilityCriterion) {
        to[notation] = record.notation
        to[name] = record.name
        to[formula] = record.formula
        to[exclusion] = record.exclusion
        to[periodType] = record.periodType
        to[threshold] = record.threshold
        to[comparison] = record.comparison
        to[toleranceMonths] = record.toleranceMonths
        to[formNumber] = record.formNumber
        to[rounding] = record.rounding
        to[effectiveFrom] = record.effectiveFrom
        to[effectiveTo] = record.effectiveTo
    }
}

@GraphQLDescription("看護必要度の A・C 項目とレセプト電算コードの対応。")
data class NursingNeedItem(
    val id: Long = 0,
    @GraphQLDescription("項目（例：A2、C15）") val itemCode: String,
    @GraphQLDescription("診療行為") val medicalProcedureMasterId: Long? = null,
    @GraphQLDescription("医薬品") val medicineMasterId: Long? = null,
    @GraphQLDescription("点数") val points: Int,
    @GraphQLDescription("実施日から何日数えるか") val maxDays: Int? = null,
    @GraphQLDescription("適用開始日") val effectiveFrom: LocalDate,
)

object NursingNeedItemTable : RecordTable<NursingNeedItem>("nursing_need_item", "看護必要度の A・C 項目とレセプト電算コードの対応") {
    val itemCode = varchar("item_code", 10)
    val medicalProcedureMasterId = long("medical_procedure_master_id").nullable()
    val medicineMasterId = long("medicine_master_id").nullable()
    val points = integer("points")
    val maxDays = integer("max_days").nullable()
    val effectiveFrom = date("effective_from")

    override fun idOf(record: NursingNeedItem) = record.id
    override fun read(row: ResultRow) = NursingNeedItem(
        row[id],
        row[itemCode],
        row[medicalProcedureMasterId],
        row[medicineMasterId],
        row[points],
        row[maxDays],
        row[effectiveFrom],
    )
    override fun write(to: UpdateBuilder<*>, record: NursingNeedItem) {
        to[itemCode] = record.itemCode
        to[medicalProcedureMasterId] = record.medicalProcedureMasterId
        to[medicineMasterId] = record.medicineMasterId
        to[points] = record.points
        to[maxDays] = record.maxDays
        to[effectiveFrom] = record.effectiveFrom
    }
}

/** 高額療養費の上限額。診療月と所得区分ごとに持つ：年齢 */
enum class CopaymentLimitAgeGroup { `70歳未満`, `70歳以上` }

@GraphQLDescription("高額療養費の上限額。診療月と所得区分ごとに持つ。")
data class CopaymentLimit(
    val id: Long = 0,
    @GraphQLDescription("年齢") val ageGroup: CopaymentLimitAgeGroup,
    @GraphQLDescription("所得区分") val incomeCategory: String,
    @GraphQLDescription("定額の部分") val baseAmount: BigDecimal,
    @GraphQLDescription("医療費がいくらを超えると 1% を加えるか。なければ空") val baseMedicalCost: BigDecimal? = null,
    @GraphQLDescription("多数回該当の額") val multipleAmount: BigDecimal? = null,
    @GraphQLDescription("70 歳以上の外来（個人）の月の上限") val outpatientAmount: BigDecimal? = null,
    @GraphQLDescription("同じく年間上限") val outpatientAnnualAmount: BigDecimal? = null,
    @GraphQLDescription("8 月から翌年 7 月までの年間上限") val annualAmount: BigDecimal? = null,
    @GraphQLDescription("適用開始日") val effectiveFrom: LocalDate,
    @GraphQLDescription("適用終了日") val effectiveTo: LocalDate? = null,
)

object CopaymentLimitTable : RecordTable<CopaymentLimit>("copayment_limit", "高額療養費の上限額") {
    val ageGroup = enumerationByName("age_group", 20, CopaymentLimitAgeGroup::class)
    val incomeCategory = varchar("income_category", 50)
    val baseAmount = decimal("base_amount", 10, 2)
    val baseMedicalCost = decimal("base_medical_cost", 10, 2).nullable()
    val multipleAmount = decimal("multiple_amount", 10, 2).nullable()
    val outpatientAmount = decimal("outpatient_amount", 10, 2).nullable()
    val outpatientAnnualAmount = decimal("outpatient_annual_amount", 10, 2).nullable()
    val annualAmount = decimal("annual_amount", 10, 2).nullable()
    val effectiveFrom = date("effective_from")
    val effectiveTo = date("effective_to").nullable()

    override fun idOf(record: CopaymentLimit) = record.id
    override fun read(row: ResultRow) = CopaymentLimit(
        row[id],
        row[ageGroup],
        row[incomeCategory],
        row[baseAmount],
        row[baseMedicalCost],
        row[multipleAmount],
        row[outpatientAmount],
        row[outpatientAnnualAmount],
        row[annualAmount],
        row[effectiveFrom],
        row[effectiveTo],
    )
    override fun write(to: UpdateBuilder<*>, record: CopaymentLimit) {
        to[ageGroup] = record.ageGroup
        to[incomeCategory] = record.incomeCategory
        to[baseAmount] = record.baseAmount
        to[baseMedicalCost] = record.baseMedicalCost
        to[multipleAmount] = record.multipleAmount
        to[outpatientAmount] = record.outpatientAmount
        to[outpatientAnnualAmount] = record.outpatientAnnualAmount
        to[annualAmount] = record.annualAmount
        to[effectiveFrom] = record.effectiveFrom
        to[effectiveTo] = record.effectiveTo
    }
}

/** 食事と生活療養の費用と標準負担額：種類 */
enum class MealFeeKind { `食事（Ⅰ）`, `食事（Ⅰ）流動食のみ`, `食事（Ⅱ）`, `食事（Ⅱ）流動食のみ`, 特別食, 食堂, `温度・照明・給水`, `生活療養（Ⅰ）`, `生活療養（Ⅰ）流動食のみ`, `生活療養（Ⅱ）` }

@GraphQLDescription("食事と生活療養の費用と標準負担額。")
data class MealFee(
    val id: Long = 0,
    @GraphQLDescription("種類") val kind: MealFeeKind,
    @GraphQLDescription("負担区分。費用そのものの行は空") val incomeCategory: String? = null,
    @GraphQLDescription("金額") val amount: BigDecimal,
    @GraphQLDescription("適用開始日") val effectiveFrom: LocalDate,
    @GraphQLDescription("適用終了日") val effectiveTo: LocalDate? = null,
)

object MealFeeTable : RecordTable<MealFee>("meal_fee", "食事と生活療養の費用と標準負担額") {
    val kind = enumerationByName("kind", 30, MealFeeKind::class)
    val incomeCategory = varchar("income_category", 50).nullable()
    val amount = decimal("amount", 10, 2)
    val effectiveFrom = date("effective_from")
    val effectiveTo = date("effective_to").nullable()

    override fun idOf(record: MealFee) = record.id
    override fun read(row: ResultRow) = MealFee(
        row[id],
        row[kind],
        row[incomeCategory],
        row[amount],
        row[effectiveFrom],
        row[effectiveTo],
    )
    override fun write(to: UpdateBuilder<*>, record: MealFee) {
        to[kind] = record.kind
        to[incomeCategory] = record.incomeCategory
        to[amount] = record.amount
        to[effectiveFrom] = record.effectiveFrom
        to[effectiveTo] = record.effectiveTo
    }
}

@GraphQLDescription("長期収載品の特別の料金（国の一覧）。")
data class LongListedMedicine(
    val id: Long = 0,
    @GraphQLDescription("先発品") val medicineMasterId: Long,
    @GraphQLDescription("後発品の最高価") val highestGenericPrice: BigDecimal,
    @GraphQLDescription("差額の二分の一") val halfDifference: BigDecimal,
    @GraphQLDescription("保険の計算に使う価格") val insuredPrice: BigDecimal,
    @GraphQLDescription("適用開始日") val effectiveFrom: LocalDate,
    @GraphQLDescription("適用終了日") val effectiveTo: LocalDate? = null,
)

object LongListedMedicineTable : RecordTable<LongListedMedicine>("long_listed_medicine", "長期収載品の特別の料金") {
    val medicineMasterId = long("medicine_master_id")
    val highestGenericPrice = decimal("highest_generic_price", 10, 2)
    val halfDifference = decimal("half_difference", 10, 2)
    val insuredPrice = decimal("insured_price", 10, 2)
    val effectiveFrom = date("effective_from")
    val effectiveTo = date("effective_to").nullable()

    override fun idOf(record: LongListedMedicine) = record.id
    override fun read(row: ResultRow) = LongListedMedicine(
        row[id],
        row[medicineMasterId],
        row[highestGenericPrice],
        row[halfDifference],
        row[insuredPrice],
        row[effectiveFrom],
        row[effectiveTo],
    )
    override fun write(to: UpdateBuilder<*>, record: LongListedMedicine) {
        to[medicineMasterId] = record.medicineMasterId
        to[highestGenericPrice] = record.highestGenericPrice
        to[halfDifference] = record.halfDifference
        to[insuredPrice] = record.insuredPrice
        to[effectiveFrom] = record.effectiveFrom
        to[effectiveTo] = record.effectiveTo
    }
}

@GraphQLDescription("診断群分類（14 桁）と 1 日あたりの点数。")
data class DpcClassification(
    val id: Long = 0,
    @GraphQLDescription("分類番号") val code: String,
    @GraphQLDescription("傷病名") val diseaseName: String,
    @GraphQLDescription("入院日Ⅰ") val day1: Int,
    @GraphQLDescription("入院日Ⅱ") val day2: Int,
    @GraphQLDescription("入院日Ⅲ") val day3: Int,
    @GraphQLDescription("入院日Ⅰまでの点数") val points1: Int,
    @GraphQLDescription("入院日Ⅱまでの点数") val points2: Int,
    @GraphQLDescription("入院日Ⅲまでの点数") val points3: Int,
    @GraphQLDescription("適用開始日") val effectiveFrom: LocalDate,
    @GraphQLDescription("適用終了日") val effectiveTo: LocalDate? = null,
    @GraphQLDescription("手術・処置等１の桁にまとめた値。「013」は、0、1、3 のどれでもこの分類になる。空なら、桁のとおり") val treatmentValues: String? = null,
    @GraphQLDescription("医科点数表で算定する分類か。入院日と点数は 0") val isFeeForService: Boolean = false,
)

object DpcClassificationTable : RecordTable<DpcClassification>("dpc_classification", "診断群分類") {
    val code = varchar("code", 14)
    val diseaseName = varchar("disease_name", 300)
    val day1 = integer("day_1")
    val day2 = integer("day_2")
    val day3 = integer("day_3")
    val points1 = integer("points_1")
    val points2 = integer("points_2")
    val points3 = integer("points_3")
    val effectiveFrom = date("effective_from")
    val effectiveTo = date("effective_to").nullable()
    val treatmentValues = varchar("treatment_values", 10).nullable()
    val isFeeForService = bool("is_fee_for_service")

    override fun idOf(record: DpcClassification) = record.id
    override fun read(row: ResultRow) = DpcClassification(
        row[id],
        row[code],
        row[diseaseName],
        row[day1],
        row[day2],
        row[day3],
        row[points1],
        row[points2],
        row[points3],
        row[effectiveFrom],
        row[effectiveTo],
        row[treatmentValues],
        row[isFeeForService],
    )
    override fun write(to: UpdateBuilder<*>, record: DpcClassification) {
        to[code] = record.code
        to[diseaseName] = record.diseaseName
        to[day1] = record.day1
        to[day2] = record.day2
        to[day3] = record.day3
        to[points1] = record.points1
        to[points2] = record.points2
        to[points3] = record.points3
        to[effectiveFrom] = record.effectiveFrom
        to[effectiveTo] = record.effectiveTo
        to[treatmentValues] = record.treatmentValues
        to[isFeeForService] = record.isFeeForService
    }
}

/** 定義表。どの ICD、手術、処置、副傷病がどの分岐に入るか：種類 */
enum class DpcDefinitionKind { ICD, 病態等, 年齢等, 手術, `手術・処置等１`, `手術・処置等２`, 定義副傷病, 重症度等, 出来高 }

@GraphQLDescription("定義表。どの ICD、手術、処置、副傷病がどの分岐に入るか。")
data class DpcDefinition(
    val id: Long = 0,
    @GraphQLDescription("分類") val dpcClassificationId: Long? = null,
    @GraphQLDescription("先頭の 6 桁（MDC と疾病）") val majorCode: String,
    @GraphQLDescription("種類") val kind: DpcDefinitionKind,
    @GraphQLDescription("コード") val code: String,
    @GraphQLDescription("名称") val name: String,
    @GraphQLDescription("分岐の値") val branchFlag: String,
    @GraphQLDescription("適用開始日") val effectiveFrom: LocalDate,
    @GraphQLDescription("国が決めた優先の順。手術は小さいほう、手術・処置等は大きいほうを先にする") val priority: Int? = null,
    @GraphQLDescription("薬や療法の見分け方。「|」はどれか、「&」はすべて、「!」は行っていないこと。M は薬価基準収載医薬品コードの先頭、P は区分番号") val rule: String? = null,
    @GraphQLDescription("自動では確かめられない条件。医師が判断する") val note: String? = null,
)

object DpcDefinitionTable : RecordTable<DpcDefinition>("dpc_definition", "定義表") {
    val dpcClassificationId = long("dpc_classification_id").nullable()
    val majorCode = varchar("major_code", 6)
    val kind = enumerationByName("kind", 20, DpcDefinitionKind::class)
    val code = varchar("code", 100)
    val name = varchar("name", 300)
    val branchFlag = varchar("branch_flag", 5)
    val effectiveFrom = date("effective_from")
    val priority = integer("priority").nullable()
    val rule = text("rule").nullable()
    val note = varchar("note", 300).nullable()

    override fun idOf(record: DpcDefinition) = record.id
    override fun read(row: ResultRow) = DpcDefinition(
        row[id],
        row[dpcClassificationId],
        row[majorCode],
        row[kind],
        row[code],
        row[name],
        row[branchFlag],
        row[effectiveFrom],
        row[priority],
        row[rule],
        row[note],
    )
    override fun write(to: UpdateBuilder<*>, record: DpcDefinition) {
        to[dpcClassificationId] = record.dpcClassificationId
        to[majorCode] = record.majorCode
        to[kind] = record.kind
        to[code] = record.code
        to[name] = record.name
        to[branchFlag] = record.branchFlag
        to[effectiveFrom] = record.effectiveFrom
        to[priority] = record.priority
        to[rule] = record.rule
        to[note] = record.note
    }
}

@GraphQLDescription("自院の係数。")
data class DpcHospitalCoefficient(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("基礎係数") val basic: BigDecimal,
    @GraphQLDescription("機能評価係数Ⅰの合計") val function1: BigDecimal,
    @GraphQLDescription("機能評価係数Ⅱ") val function2: BigDecimal,
    @GraphQLDescription("救急補正係数") val emergency: BigDecimal,
    @GraphQLDescription("激変緩和係数") val transition: BigDecimal,
    @GraphQLDescription("適用開始日") val effectiveFrom: LocalDate,
    @GraphQLDescription("適用終了日") val effectiveTo: LocalDate? = null,
)

object DpcHospitalCoefficientTable : RecordTable<DpcHospitalCoefficient>("dpc_hospital_coefficient", "自院の係数") {
    val medicalInstitutionId = long("medical_institution_id")
    val basic = decimal("basic", 6, 4)
    val function1 = decimal("function_1", 6, 4)
    val function2 = decimal("function_2", 6, 4)
    val emergency = decimal("emergency", 6, 4)
    val transition = decimal("transition", 6, 4)
    val effectiveFrom = date("effective_from")
    val effectiveTo = date("effective_to").nullable()

    override fun idOf(record: DpcHospitalCoefficient) = record.id
    override fun read(row: ResultRow) = DpcHospitalCoefficient(
        row[id],
        row[medicalInstitutionId],
        row[basic],
        row[function1],
        row[function2],
        row[emergency],
        row[transition],
        row[effectiveFrom],
        row[effectiveTo],
    )
    override fun write(to: UpdateBuilder<*>, record: DpcHospitalCoefficient) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[basic] = record.basic
        to[function1] = record.function1
        to[function2] = record.function2
        to[emergency] = record.emergency
        to[transition] = record.transition
        to[effectiveFrom] = record.effectiveFrom
        to[effectiveTo] = record.effectiveTo
    }
}

/** 病名コーディングの点検ルール：種類 */
enum class CodingCheckRuleKind { 原則使用不可, 詳細不明, 疑いの確認, 手術との不一致, 処置との不一致, 根拠の値が必要 }

/** 病名コーディングの点検ルール：重要度 */
enum class CodingCheckRuleSeverity { 不可, 警告 }

@GraphQLDescription("病名コーディングの点検ルール。")
data class CodingCheckRule(
    val id: Long = 0,
    @GraphQLDescription("種類") val kind: CodingCheckRuleKind,
    @GraphQLDescription("対象の ICD-10") val icdPattern: String,
    @GraphQLDescription("メッセージ") val message: String,
    @GraphQLDescription("重要度") val severity: CodingCheckRuleSeverity,
    @GraphQLDescription("適用開始日") val effectiveFrom: LocalDate,
)

object CodingCheckRuleTable : RecordTable<CodingCheckRule>("coding_check_rule", "病名コーディングの点検ルール") {
    val kind = enumerationByName("kind", 30, CodingCheckRuleKind::class)
    val icdPattern = varchar("icd_pattern", 50)
    val message = varchar("message", 500)
    val severity = enumerationByName("severity", 10, CodingCheckRuleSeverity::class)
    val effectiveFrom = date("effective_from")

    override fun idOf(record: CodingCheckRule) = record.id
    override fun read(row: ResultRow) = CodingCheckRule(
        row[id],
        row[kind],
        row[icdPattern],
        row[message],
        row[severity],
        row[effectiveFrom],
    )
    override fun write(to: UpdateBuilder<*>, record: CodingCheckRule) {
        to[kind] = record.kind
        to[icdPattern] = record.icdPattern
        to[message] = record.message
        to[severity] = record.severity
        to[effectiveFrom] = record.effectiveFrom
    }
}
