package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.VersionedMaster
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.karte.MASTER_EDIT
import java.math.BigDecimal
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.eq

data class AccidentFeeItemInput(
    val code: String, val name: String, val appliesTo: AccidentFeeItemAppliesTo, val valueType: AccidentFeeItemValueType,
    @GraphQLDescription("金額（円）または点数。上限のある項目では上限") val value: BigDecimal,
    val isUpperLimit: Boolean = false,
    @GraphQLDescription("労災だけの項目では省ける") val statementColumn: StatementColumn? = null,
    val usesTechnicalRate: Boolean = false,
    @GraphQLDescription("診療識別（2 桁）") val categoryCode: String,
    @GraphQLDescription("代わりに算定する、健康保険の区分番号。食事では「食事（Ⅰ）」「特別食」などの種類（BR-302）") val replacesSectionCode: String? = null,
    val maxDays: Int? = null, val maxTimes: Int? = null, val basis: String,
    @GraphQLDescription("登録するときの適用開始日。変えるときは effectiveFrom を使う") val validFrom: LocalDate? = null,
    val validTo: LocalDate? = null,
) {
    internal fun toRecord(from: LocalDate) = AccidentFeeItem(
        0, code.trim(), name.trim(), appliesTo, valueType, value, isUpperLimit, statementColumn, usesTechnicalRate, categoryCode.trim(), replacesSectionCode?.trim()?.ifEmpty { null }, maxDays, maxTimes, basis.trim(), from, validTo,
    )
}

private val YEN_COLUMNS = setOf(StatementColumn.診察, StatementColumn.その他, StatementColumn.食事)
private val POINT_COLUMNS = setOf(StatementColumn.技術, StatementColumn.薬剤等)

val accidentFeeItemMaster = VersionedMaster(
    AccidentFeeItemTable, { it.name }, { Period(it.validFrom, it.validTo) }, { r, p -> r.copy(validFrom = p.from ?: r.validFrom, validTo = p.to) }, { it.code },
) { item ->
    check(item.code.isNotEmpty() && item.code.length <= 20) { "項目の番号を 20 文字までで入力してください" }
    check(item.basis.isNotEmpty() && item.basis.length <= 300) { "根拠となる文書と項目を入力してください" }
    check(item.value.signum() >= 0 && item.value <= BigDecimal(9999999)) { "金額または点数は 0～9999999 にしてください" }
    check(item.value.stripTrailingZeros().scale() <= 0) { "金額は 1 円、点数は 1 点の単位で入力してください" }
    check(Regex("[1-9][0-9]").matches(item.categoryCode)) { "診療識別は 2 桁の数字にしてください" }
    check(listOfNotNull(item.maxDays, item.maxTimes).all { it in 1..999 }) { "日数と回数の上限は 1～999 にしてください" }
    if (item.appliesTo != AccidentFeeItemAppliesTo.労災 && item.statementColumn == null) add("自賠責で使う項目には、明細書の欄を選んでください", "BR-304")
    val allowed = if (item.valueType == AccidentFeeItemValueType.金額) YEN_COLUMNS else POINT_COLUMNS
    if (item.statementColumn != null && item.statementColumn !in allowed) add("${item.valueType}の項目の欄は、${allowed.joinToString("、")}のどれかにしてください", "BR-301")
    check(!item.isUpperLimit || item.valueType == AccidentFeeItemValueType.金額) { "上限にできるのは、金額の項目だけです" }
    if (item.isUpperLimit && item.replacesSectionCode != null) add("上限のある項目は、実際の額を会計で入力するので、健康保険の項目との置き換えには使えません", "BR-302")
    // 食事は、食事のオーダーから取り込んだものを置き換えるだけにする
    check((item.categoryCode == Categories.MEAL) == (item.statementColumn == StatementColumn.食事 || item.replacesSectionCode in MEAL_KINDS) || item.statementColumn == null && item.replacesSectionCode == null) { "食事の項目は、診療識別を ${Categories.MEAL}、欄を食事にしてください" }
    val overlapping = AccidentFeeItemTable.listAll().filter { Period(it.validFrom, it.validTo).overlaps(Period(item.validFrom, item.validTo)) }
    check(overlapping.none { it.code == item.code }) { "同じ番号の項目と期間が重なります" }
    val rival = overlapping.firstOrNull { it.replacesSectionCode != null && it.replacesSectionCode == item.replacesSectionCode && it.code != item.code && AccidentSystem.entries.any { system -> system.uses(it) && system.uses(item) } }
    if (rival != null) add("区分番号「${item.replacesSectionCode}」は、同じ期間の「${rival.name}」が置き換えています", "BR-302")
}

internal val MEAL_KINDS = MealFeeKind.entries.map { it.name }.toSet()

class AccidentFeeItemQuery : Query {
    @GraphQLDescription("UC-078：労災と自賠責だけの項目。その日（省けば今日）に使えるもの。includesAll なら、すべての版")
    fun accidentFeeItems(on: LocalDate? = null, includesAll: Boolean = false): List<AccidentFeeItem> = accidentFeeItemMaster.list(on, includesAll).sortedWith(compareBy({ it.code }, { it.validFrom }))

    @GraphQLDescription("UC-078 A2：この日以後に計算済みで、計算し直しが必要な労災と自賠責の会計")
    fun accidentAccountingsToRecalculate(since: LocalDate): List<AccountingToRecalculate> = accountingsSince(since, isAccidentOnly = true)
}

class AccidentFeeItemMutation : Mutation {
    @GraphQLDescription("UC-078：労災と自賠責だけの項目を登録する")
    fun registerAccidentFeeItem(input: AccidentFeeItemInput): AccidentFeeItem {
        requirePermission(MASTER_EDIT)
        return accidentFeeItemMaster.register(input.toRecord(input.validFrom ?: reject("適用開始日を入力してください")))
    }

    @GraphQLDescription("UC-078：項目の内容を、適用日から変える。前の版は残る（NFR-035）")
    fun changeAccidentFeeItem(id: Long, effectiveFrom: LocalDate, input: AccidentFeeItemInput): AccidentFeeItem {
        requirePermission(MASTER_EDIT)
        if (AccidentFeeItemTable.list { AccidentFeeItemTable.id eq id }.any { it.code != input.code.trim() }) reject("項目の番号は変えられません。別の項目として登録してください")
        return accidentFeeItemMaster.change(id, effectiveFrom, input.toRecord(effectiveFrom))
    }

    @GraphQLDescription("UC-078 A1：項目の使用を終える。終了日までは使える")
    fun endAccidentFeeItem(id: Long, lastDay: LocalDate): AccidentFeeItem {
        requirePermission(MASTER_EDIT)
        return accidentFeeItemMaster.end(id, lastDay)
    }
}
