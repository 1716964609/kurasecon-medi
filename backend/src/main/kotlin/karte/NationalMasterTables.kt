// 国のマスター・算定ルールの表（docs/entity-model.md）
package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.math.BigDecimal
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date

@GraphQLDescription("病名マスター。")
data class DiseaseMaster(
    val id: Long = 0,
    @GraphQLDescription("傷病名コード") val code: String,
    @GraphQLDescription("名称") val name: String,
    @GraphQLDescription("ICD-10") val icd10Code: String? = null,
    @GraphQLDescription("特定疾患療養管理料の対象かどうか") val isSpecificDisease: Boolean,
)

object DiseaseMasterTable : RecordTable<DiseaseMaster>("disease_master", "病名マスター") {
    val code = varchar("code", 7)
    val name = varchar("name", 300)
    val icd10Code = varchar("icd10_code", 10).nullable()
    val isSpecificDisease = bool("is_specific_disease")

    override fun idOf(record: DiseaseMaster) = record.id
    override fun read(row: ResultRow) = DiseaseMaster(
        row[id],
        row[code],
        row[name],
        row[icd10Code],
        row[isSpecificDisease],
    )
    override fun write(to: UpdateBuilder<*>, record: DiseaseMaster) {
        to[code] = record.code
        to[name] = record.name
        to[icd10Code] = record.icd10Code
        to[isSpecificDisease] = record.isSpecificDisease
    }
}

/** 公費制度そのもの（国、都道府県、市区町村）。ドメイン図の PublicSubsidy：食事費の助成 */
enum class PublicSubsidyMealSubsidy { 有, 無, 半額 }

@GraphQLDescription("公費制度そのもの（国、都道府県、市区町村）。ドメイン図の PublicSubsidy。")
data class PublicSubsidy(
    val id: Long = 0,
    @GraphQLDescription("法別番号。ない制度もある") val lawNumber: String? = null,
    @GraphQLDescription("制度名") val name: String,
    @GraphQLDescription("運営者") val issuer: String,
    @GraphQLDescription("都道府県または市区町村のコード。国の制度は空") val regionCode: String? = null,
    @GraphQLDescription("外来に適用するか") val appliesToOutpatient: Boolean,
    @GraphQLDescription("入院に適用するか") val appliesToInpatient: Boolean,
    @GraphQLDescription("食事費の助成") val mealSubsidy: PublicSubsidyMealSubsidy,
    @GraphQLDescription("上限額管理票を使うか") val isCeilingManaged: Boolean,
    @GraphQLDescription("償還払いか（自動償還）") val isRefundLater: Boolean,
    @GraphQLDescription("レセプトに記載するか") val showsOnReceipt: Boolean,
    @GraphQLDescription("開始日") val validFrom: LocalDate,
    @GraphQLDescription("終了日") val validTo: LocalDate? = null,
)

object PublicSubsidyTable : RecordTable<PublicSubsidy>("public_subsidy", "公費制度そのもの") {
    val lawNumber = varchar("law_number", 2).nullable()
    val name = varchar("name", 200)
    val issuer = varchar("issuer", 100)
    val regionCode = varchar("region_code", 5).nullable()
    val appliesToOutpatient = bool("applies_to_outpatient")
    val appliesToInpatient = bool("applies_to_inpatient")
    val mealSubsidy = enumerationByName("meal_subsidy", 10, PublicSubsidyMealSubsidy::class)
    val isCeilingManaged = bool("is_ceiling_managed")
    val isRefundLater = bool("is_refund_later")
    val showsOnReceipt = bool("shows_on_receipt")
    val validFrom = date("valid_from")
    val validTo = date("valid_to").nullable()

    override fun idOf(record: PublicSubsidy) = record.id
    override fun read(row: ResultRow) = PublicSubsidy(
        row[id],
        row[lawNumber],
        row[name],
        row[issuer],
        row[regionCode],
        row[appliesToOutpatient],
        row[appliesToInpatient],
        row[mealSubsidy],
        row[isCeilingManaged],
        row[isRefundLater],
        row[showsOnReceipt],
        row[validFrom],
        row[validTo],
    )
    override fun write(to: UpdateBuilder<*>, record: PublicSubsidy) {
        to[lawNumber] = record.lawNumber
        to[name] = record.name
        to[issuer] = record.issuer
        to[regionCode] = record.regionCode
        to[appliesToOutpatient] = record.appliesToOutpatient
        to[appliesToInpatient] = record.appliesToInpatient
        to[mealSubsidy] = record.mealSubsidy
        to[isCeilingManaged] = record.isCeilingManaged
        to[isRefundLater] = record.isRefundLater
        to[showsOnReceipt] = record.showsOnReceipt
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
    }
}

/** 公費制度の自己負担ルール。所得区分と入外ごとに分ける：入外 */
enum class PublicSubsidyBurdenRuleScope { 外来, 入院, 入外通算 }

/** 公費制度の自己負担ルール。所得区分と入外ごとに分ける：計算方法 */
enum class PublicSubsidyBurdenRuleCalculationType { 負担なし, 月上限, 日上限, 初診時のみ, 月初回のみ, 定率と上限, 医療費の分数 }

/** 公費制度の自己負担ルール。所得区分と入外ごとに分ける：適用する時間。時間外の受診のときだけルールが変わる市がある */
enum class PublicSubsidyBurdenRuleTimeCondition { 常に, 時間内のみ, 時間外のみ }

/** 公費制度の自己負担ルール。所得区分と入外ごとに分ける：窓口で徴収するときの端数処理 */
enum class PublicSubsidyBurdenRuleCounterRounding { `10円未満四捨五入`, `1円未満四捨五入`, なし }

/** 公費制度の自己負担ルール。所得区分と入外ごとに分ける：請求時の端数処理。制度によって異なるため、窓口とは分ける */
enum class PublicSubsidyBurdenRuleClaimRounding { `10円未満四捨五入`, `1円未満四捨五入`, なし }

@GraphQLDescription("公費制度の自己負担ルール。所得区分と入外ごとに分ける。")
data class PublicSubsidyBurdenRule(
    val id: Long = 0,
    @GraphQLDescription("制度") val publicSubsidyId: Long,
    @GraphQLDescription("入外") val scope: PublicSubsidyBurdenRuleScope,
    @GraphQLDescription("所得区分") val incomeCategory: String? = null,
    @GraphQLDescription("計算方法") val calculationType: PublicSubsidyBurdenRuleCalculationType,
    @GraphQLDescription("負担割合（割）") val burdenRate: Int? = null,
    @GraphQLDescription("医療費の何分のいくつかを負担するときの分子（三分の一なら 1）") val burdenNumerator: Int? = null,
    @GraphQLDescription("同じく分母（三分の一なら 3）") val burdenDenominator: Int? = null,
    @GraphQLDescription("適用する時間。時間外の受診のときだけルールが変わる市がある") val timeCondition: PublicSubsidyBurdenRuleTimeCondition,
    @GraphQLDescription("窓口で徴収するときの端数処理") val counterRounding: PublicSubsidyBurdenRuleCounterRounding,
    @GraphQLDescription("請求時の端数処理。制度によって異なるため、窓口とは分ける") val claimRounding: PublicSubsidyBurdenRuleClaimRounding,
    @GraphQLDescription("1 日の上限") val dailyLimit: BigDecimal? = null,
    @GraphQLDescription("1 か月の上限") val monthlyLimit: BigDecimal? = null,
    @GraphQLDescription("1 か月に徴収する日数の上限") val monthlyDaysLimit: Int? = null,
    @GraphQLDescription("現物給付の上限") val benefitLimit: BigDecimal? = null,
)

object PublicSubsidyBurdenRuleTable : RecordTable<PublicSubsidyBurdenRule>("public_subsidy_burden_rule", "公費制度の自己負担ルール") {
    val publicSubsidyId = long("public_subsidy_id")
    val scope = enumerationByName("scope", 10, PublicSubsidyBurdenRuleScope::class)
    val incomeCategory = varchar("income_category", 50).nullable()
    val calculationType = enumerationByName("calculation_type", 30, PublicSubsidyBurdenRuleCalculationType::class)
    val burdenRate = integer("burden_rate").nullable()
    val burdenNumerator = integer("burden_numerator").nullable()
    val burdenDenominator = integer("burden_denominator").nullable()
    val timeCondition = enumerationByName("time_condition", 10, PublicSubsidyBurdenRuleTimeCondition::class)
    val counterRounding = enumerationByName("counter_rounding", 20, PublicSubsidyBurdenRuleCounterRounding::class)
    val claimRounding = enumerationByName("claim_rounding", 20, PublicSubsidyBurdenRuleClaimRounding::class)
    val dailyLimit = decimal("daily_limit", 10, 2).nullable()
    val monthlyLimit = decimal("monthly_limit", 10, 2).nullable()
    val monthlyDaysLimit = integer("monthly_days_limit").nullable()
    val benefitLimit = decimal("benefit_limit", 10, 2).nullable()

    override fun idOf(record: PublicSubsidyBurdenRule) = record.id
    override fun read(row: ResultRow) = PublicSubsidyBurdenRule(
        row[id],
        row[publicSubsidyId],
        row[scope],
        row[incomeCategory],
        row[calculationType],
        row[burdenRate],
        row[burdenNumerator],
        row[burdenDenominator],
        row[timeCondition],
        row[counterRounding],
        row[claimRounding],
        row[dailyLimit],
        row[monthlyLimit],
        row[monthlyDaysLimit],
        row[benefitLimit],
    )
    override fun write(to: UpdateBuilder<*>, record: PublicSubsidyBurdenRule) {
        to[publicSubsidyId] = record.publicSubsidyId
        to[scope] = record.scope
        to[incomeCategory] = record.incomeCategory
        to[calculationType] = record.calculationType
        to[burdenRate] = record.burdenRate
        to[burdenNumerator] = record.burdenNumerator
        to[burdenDenominator] = record.burdenDenominator
        to[timeCondition] = record.timeCondition
        to[counterRounding] = record.counterRounding
        to[claimRounding] = record.claimRounding
        to[dailyLimit] = record.dailyLimit
        to[monthlyLimit] = record.monthlyLimit
        to[monthlyDaysLimit] = record.monthlyDaysLimit
        to[benefitLimit] = record.benefitLimit
    }
}
