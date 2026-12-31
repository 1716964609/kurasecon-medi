package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.duplicatesBy
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.math.BigDecimal
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.eq

data class PublicSubsidyInput(
    val lawNumber: String? = null,
    val name: String,
    val issuer: String,
    val regionCode: String? = null,
    val appliesToOutpatient: Boolean,
    val appliesToInpatient: Boolean,
    val mealSubsidy: PublicSubsidyMealSubsidy = PublicSubsidyMealSubsidy.無,
    val isCeilingManaged: Boolean = false,
    val isRefundLater: Boolean = false,
    val showsOnReceipt: Boolean = true,
    val validFrom: LocalDate,
    val validTo: LocalDate? = null,
    val burdenRules: List<BurdenRuleInput>,
)

data class BurdenRuleInput(
    val scope: PublicSubsidyBurdenRuleScope,
    val incomeCategory: String? = null,
    val calculationType: PublicSubsidyBurdenRuleCalculationType,
    val burdenRate: Int? = null,
    val burdenNumerator: Int? = null,
    val burdenDenominator: Int? = null,
    val timeCondition: PublicSubsidyBurdenRuleTimeCondition = PublicSubsidyBurdenRuleTimeCondition.常に,
    val counterRounding: PublicSubsidyBurdenRuleCounterRounding,
    val claimRounding: PublicSubsidyBurdenRuleClaimRounding,
    val dailyLimit: BigDecimal? = null,
    val monthlyLimit: BigDecimal? = null,
    val monthlyDaysLimit: Int? = null,
    val benefitLimit: BigDecimal? = null,
)

data class SubsidyWithRules(val subsidy: PublicSubsidy, val burdenRules: List<PublicSubsidyBurdenRule>)

/** 計算方法ごとに必要な数値 */
private fun requiredNumbers(type: PublicSubsidyBurdenRuleCalculationType): List<String> = when (type) {
    PublicSubsidyBurdenRuleCalculationType.負担なし -> emptyList()
    PublicSubsidyBurdenRuleCalculationType.月上限 -> listOf("monthlyLimit")
    PublicSubsidyBurdenRuleCalculationType.日上限, PublicSubsidyBurdenRuleCalculationType.初診時のみ,
    PublicSubsidyBurdenRuleCalculationType.月初回のみ -> listOf("dailyLimit")
    PublicSubsidyBurdenRuleCalculationType.定率と上限 -> listOf("burdenRate")
    PublicSubsidyBurdenRuleCalculationType.医療費の分数 -> listOf("burdenNumerator", "burdenDenominator")
}

object SubsidyRegistry {
    fun add(input: PublicSubsidyInput): SubsidyWithRules {
        val period = Period(input.validFrom, input.validTo)
        validate {
            check(input.name.isNotBlank() && input.issuer.isNotBlank()) { "制度名と運営者を入力してください" }
            check(input.lawNumber == null || Regex("[0-9]{2}").matches(input.lawNumber)) { "法別番号は 2 桁の数字にしてください" }
            check(input.regionCode == null || Regex("[0-9]{2}([0-9]{3})?").matches(input.regionCode)) { "地域は、都道府県（2 桁）または市区町村（5 桁）のコードにしてください" }
            check(input.appliesToOutpatient || input.appliesToInpatient) { "外来と入院の少なくとも一方に適用してください" }
            check(period.isOrdered) { "終了日が開始日より前です" }
            PublicSubsidyTable.list { PublicSubsidyTable.name eq input.name }
                .filter { it.issuer == input.issuer && it.regionCode == input.regionCode && Period(it.validFrom, it.validTo).overlaps(period) }
                .forEach { add("同じ制度（${it.validFrom} から）と期間が重なります") }
            checkRules(input.burdenRules)
        }
        val subsidy = PublicSubsidyTable.add(
            PublicSubsidy(
                0, input.lawNumber, input.name, input.issuer, input.regionCode, input.appliesToOutpatient, input.appliesToInpatient, input.mealSubsidy,
                input.isCeilingManaged, input.isRefundLater, input.showsOnReceipt, input.validFrom, input.validTo,
            ),
        )
        input.burdenRules.forEach {
            PublicSubsidyBurdenRuleTable.add(
                PublicSubsidyBurdenRule(
                    0, subsidy.id, it.scope, it.incomeCategory, it.calculationType, it.burdenRate, it.burdenNumerator, it.burdenDenominator, it.timeCondition,
                    it.counterRounding, it.claimRounding, it.dailyLimit, it.monthlyLimit, it.monthlyDaysLimit, it.benefitLimit,
                ),
            )
        }
        return SubsidyWithRules(subsidy, rulesOf(subsidy.id))
    }

    fun rulesOf(subsidyId: Long) = PublicSubsidyBurdenRuleTable.list { PublicSubsidyBurdenRuleTable.publicSubsidyId eq subsidyId }

    private fun Problems.checkRules(rules: List<BurdenRuleInput>) {
        check(rules.isNotEmpty()) { "自己負担ルールを 1 件以上入力してください" }
        for (rule in rules) {
            val label = "${rule.scope} ${rule.incomeCategory ?: "全区分"} ${rule.calculationType}"
            val given = mapOf(
                "monthlyLimit" to rule.monthlyLimit, "dailyLimit" to rule.dailyLimit, "burdenRate" to rule.burdenRate,
                "burdenNumerator" to rule.burdenNumerator, "burdenDenominator" to rule.burdenDenominator,
            )
            requiredNumbers(rule.calculationType).filter { given[it] == null }.forEach { add("$label：$it が必要です") }
            val isFraction = rule.calculationType == PublicSubsidyBurdenRuleCalculationType.医療費の分数
            check(isFraction || (rule.burdenNumerator == null && rule.burdenDenominator == null)) { "$label：分子と分母は「医療費の分数」だけに使えます" }
            check(rule.burdenNumerator == null || rule.burdenDenominator == null || rule.burdenNumerator <= rule.burdenDenominator) { "$label：分子が分母より大きいです" }
        }
        rules.groupBy { it.scope to it.incomeCategory }.forEach { (key, same) ->
            val conditions = same.map { it.timeCondition }
            val label = "${key.first} ${key.second ?: "全区分"}"
            conditions.duplicatesBy { it }.forEach { add("$label：「$it」のルールが 2 件以上あります") }
            val always = PublicSubsidyBurdenRuleTimeCondition.常に
            check(always !in conditions || conditions.size == 1) { "$label：「常に」と、時間内・時間外のルールを一緒に登録できません" }
            check(always in conditions || conditions.toSet().size == 2) { "$label：時間内と時間外のルールを 1 件ずつ登録してください" }
        }
    }
}

class PublicSubsidyQuery : Query {
    @GraphQLDescription("UC-007：公費制度の一覧。日を渡すと、その日に有効なものだけを返す")
    fun publicSubsidies(on: LocalDate? = null): List<SubsidyWithRules> {
        val rules = PublicSubsidyBurdenRuleTable.listAll().groupBy { it.publicSubsidyId }
        return PublicSubsidyTable.listAll().filter { on == null || on in Period(it.validFrom, it.validTo) }
            .map { SubsidyWithRules(it, rules[it.id].orEmpty()) }
    }

    @GraphQLDescription("UC-007：計算方法ごとに必要な数値")
    fun subsidyRuleFields(calculationType: PublicSubsidyBurdenRuleCalculationType): List<String> = requiredNumbers(calculationType)
}

class PublicSubsidyMutation : Mutation {
    @GraphQLDescription("UC-007：公費制度と自己負担ルールを登録する")
    fun registerPublicSubsidy(input: PublicSubsidyInput): SubsidyWithRules {
        requirePermission(MASTER_EDIT)
        return SubsidyRegistry.add(input)
    }

    @GraphQLDescription("UC-007 A1：制度の内容が変わった。古い制度に終了日を設定し、適用開始日から新しい制度を使う")
    fun revisePublicSubsidy(publicSubsidyId: Long, input: PublicSubsidyInput): SubsidyWithRules {
        requirePermission(MASTER_EDIT)
        val old = PublicSubsidyTable.lock(publicSubsidyId)
        if (input.validFrom <= old.validFrom) reject("新しい制度の開始日は、古い制度の開始日より後にしてください")
        PublicSubsidyTable.save(old.copy(validTo = input.validFrom.minusDays(1)))
        return SubsidyRegistry.add(input)
    }
}
