package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.math.BigDecimal
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date

/** 労災と自賠責だけの項目：使う制度 */
enum class AccidentFeeItemAppliesTo { 労災, 自賠責, 両方 }

/** 労災と自賠責だけの項目：値の意味。金額には 1 点の単価を掛けない（BR-301） */
enum class AccidentFeeItemValueType { 金額, 点数 }

/** 自賠責の明細書の欄 */
enum class StatementColumn { 技術, 薬剤等, 診察, その他, 食事 }

@GraphQLDescription("労災と自賠責だけの項目。健康保険の点数表にない金額と点数を持つ。")
data class AccidentFeeItem(
    val id: Long = 0,
    @GraphQLDescription("項目の番号。自院の中で決める") val code: String,
    @GraphQLDescription("名称") val name: String,
    @GraphQLDescription("使う制度") val appliesTo: AccidentFeeItemAppliesTo,
    @GraphQLDescription("値の意味。金額には 1 点の単価を掛けない（BR-301）") val valueType: AccidentFeeItemValueType,
    @GraphQLDescription("金額または点数。上限のある項目では上限") val value: BigDecimal,
    @GraphQLDescription("値が上限かどうか。上限なら、実際の額を会計で入力する") val isUpperLimit: Boolean,
    @GraphQLDescription("自賠責の明細書の欄。労災だけの項目では空") val statementColumn: StatementColumn? = null,
    @GraphQLDescription("自賠責で加算率を掛けるか") val usesTechnicalRate: Boolean,
    @GraphQLDescription("診療識別") val categoryCode: String,
    @GraphQLDescription("代わりに算定する、健康保険の区分番号。食事では、食事の費用の種類（BR-302）") val replacesSectionCode: String? = null,
    @GraphQLDescription("算定できる日数の上限") val maxDays: Int? = null,
    @GraphQLDescription("1 回の事故または 1 回の労災で算定できる回数の上限") val maxTimes: Int? = null,
    @GraphQLDescription("根拠となる文書と項目") val basis: String,
    @GraphQLDescription("適用開始日") val validFrom: LocalDate,
    @GraphQLDescription("適用終了日") val validTo: LocalDate? = null,
)

object AccidentFeeItemTable : RecordTable<AccidentFeeItem>("accident_fee_item", "労災と自賠責だけの項目") {
    val code = varchar("code", 20)
    val name = varchar("name", 200)
    val appliesTo = enumerationByName("applies_to", 10, AccidentFeeItemAppliesTo::class)
    val valueType = enumerationByName("value_type", 10, AccidentFeeItemValueType::class)
    val value = decimal("value", 10, 2)
    val isUpperLimit = bool("is_upper_limit")
    val statementColumn = enumerationByName("statement_column", 10, StatementColumn::class).nullable()
    val usesTechnicalRate = bool("uses_technical_rate")
    val categoryCode = varchar("category_code", 3)
    val replacesSectionCode = varchar("replaces_section_code", 20).nullable()
    val maxDays = integer("max_days").nullable()
    val maxTimes = integer("max_times").nullable()
    val basis = varchar("basis", 300)
    val validFrom = date("valid_from")
    val validTo = date("valid_to").nullable()

    override fun idOf(record: AccidentFeeItem) = record.id
    override fun read(row: ResultRow) = AccidentFeeItem(
        row[id], row[code], row[name], row[appliesTo], row[valueType], row[value], row[isUpperLimit], row[statementColumn], row[usesTechnicalRate],
        row[categoryCode], row[replacesSectionCode], row[maxDays], row[maxTimes], row[basis], row[validFrom], row[validTo],
    )
    override fun write(to: UpdateBuilder<*>, record: AccidentFeeItem) {
        to[code] = record.code
        to[name] = record.name
        to[appliesTo] = record.appliesTo
        to[valueType] = record.valueType
        to[value] = record.value
        to[isUpperLimit] = record.isUpperLimit
        to[statementColumn] = record.statementColumn
        to[usesTechnicalRate] = record.usesTechnicalRate
        to[categoryCode] = record.categoryCode
        to[replacesSectionCode] = record.replacesSectionCode
        to[maxDays] = record.maxDays
        to[maxTimes] = record.maxTimes
        to[basis] = record.basis
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
    }
}
