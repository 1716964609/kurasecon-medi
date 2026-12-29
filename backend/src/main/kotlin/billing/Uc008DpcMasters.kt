package com.sunlightjetrans.henrypoc.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.henrypoc.common.Period
import com.sunlightjetrans.henrypoc.common.RecordTable
import com.sunlightjetrans.henrypoc.common.duplicatesBy
import com.sunlightjetrans.henrypoc.common.institutionId
import com.sunlightjetrans.henrypoc.common.isValidOn
import com.sunlightjetrans.henrypoc.common.requirePermission
import com.sunlightjetrans.henrypoc.common.validate
import com.sunlightjetrans.henrypoc.karte.MASTER_EDIT
import java.math.BigDecimal
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.Column
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.max
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.update

data class DpcClassificationRow(
    val code: String,
    val diseaseName: String,
    val day1: Int,
    val day2: Int,
    val day3: Int,
    val points1: Int,
    val points2: Int,
    val points3: Int,
)

data class DpcDefinitionRow(
    @GraphQLDescription("分類 1 件だけに関わるときの分類番号") val classificationCode: String? = null,
    val majorCode: String,
    val kind: DpcDefinitionKind,
    val code: String,
    val name: String,
    val branchFlag: String,
)

data class CodingCheckRow(val kind: CodingCheckRuleKind, val icdPattern: String, val message: String, val severity: CodingCheckRuleSeverity)

data class DpcFiles(
    val effectiveFrom: LocalDate,
    val classifications: List<DpcClassificationRow>,
    val definitions: List<DpcDefinitionRow>,
    val codingChecks: List<CodingCheckRow> = emptyList(),
)

data class CoefficientInput(
    val basic: BigDecimal,
    val function1: BigDecimal,
    val function2: BigDecimal,
    val emergency: BigDecimal,
    val transition: BigDecimal,
)

/** BR-014：五つの係数を足して、自院の係数とする */
val DpcHospitalCoefficient.total: BigDecimal get() = basic + function1 + function2 + emergency + transition

data class CoefficientView(val coefficient: DpcHospitalCoefficient, val total: BigDecimal)
data class DpcImportResult(val classifications: Int, val definitions: Int, val codingChecks: Int)

object DpcMasters {
    fun classificationOn(code: String, date: LocalDate): DpcClassification? =
        DpcClassificationTable.list { DpcClassificationTable.code eq code }.firstOrNull { date in Period(it.effectiveFrom, it.effectiveTo) }

    fun coefficientOn(date: LocalDate): DpcHospitalCoefficient? =
        DpcHospitalCoefficientTable.listAll().firstOrNull { date in Period(it.effectiveFrom, it.effectiveTo) }

    /** 定義表と点検ルールには終了日がないので、その日までに始まった最新の一式を使う */
    fun definitionsOn(date: LocalDate): List<DpcDefinition> = latest(DpcDefinitionTable, DpcDefinitionTable.effectiveFrom, date)
    fun codingChecksOn(date: LocalDate): List<CodingCheckRule> = latest(CodingCheckRuleTable, CodingCheckRuleTable.effectiveFrom, date)

    private fun <R : Any> latest(table: RecordTable<R>, from: Column<LocalDate>, date: LocalDate): List<R> {
        val start = table.select(from.max()).where { from lessEq date }.single()[from.max()] ?: return emptyList()
        return table.list { from eq start }
    }
}

class DpcMasterQuery : Query {
    @GraphQLDescription("UC-008：その日に有効な分類")
    fun dpcClassification(code: String, on: LocalDate): DpcClassification? = DpcMasters.classificationOn(code, on)

    @GraphQLDescription("UC-008 BR-014：その日に有効な自院の係数と、その合計")
    fun dpcHospitalCoefficient(on: LocalDate): CoefficientView? = DpcMasters.coefficientOn(on)?.let { CoefficientView(it, it.total) }
}

class DpcMasterMutation : Mutation {
    @GraphQLDescription("UC-008：分類、定義表、コーディングの点検ルールを取り込む。前の内容は適用開始日の前日で終わる")
    fun importDpcMasters(files: DpcFiles): DpcImportResult {
        requirePermission(MASTER_EDIT)
        check(files)
        val from = files.effectiveFrom
        DpcClassificationTable.update({ isValidOn(DpcClassificationTable.effectiveFrom, DpcClassificationTable.effectiveTo, from) }) {
            it[effectiveTo] = from.minusDays(1)
        }
        DpcClassificationTable.addAll(
            files.classifications.map { DpcClassification(0, it.code, it.diseaseName, it.day1, it.day2, it.day3, it.points1, it.points2, it.points3, from) },
        )
        val ids = DpcClassificationTable.list { DpcClassificationTable.effectiveFrom eq from }.associate { it.code to it.id }
        DpcDefinitionTable.addAll(
            files.definitions.map { DpcDefinition(0, it.classificationCode?.let(ids::getValue), it.majorCode, it.kind, it.code, it.name, it.branchFlag, from) },
        )
        CodingCheckRuleTable.addAll(files.codingChecks.map { CodingCheckRule(0, it.kind, it.icdPattern, it.message, it.severity, from) })
        return DpcImportResult(files.classifications.size, files.definitions.size, files.codingChecks.size)
    }

    private fun check(files: DpcFiles) = validate {
        val from = files.effectiveFrom
        check(files.classifications.isNotEmpty()) { "分類が 1 件もありません" }
        check(!DpcClassificationTable.exists { DpcClassificationTable.effectiveFrom greaterEq from }) { "$from 以後に始まる分類がすでにあります" }
        files.classifications.duplicatesBy { it.code }.forEach { add("$it：同じ分類番号が 2 件以上あります") }
        for (row in files.classifications) {
            check(row.code.length == 14) { "${row.code}：分類番号は 14 桁にしてください" }
            check(row.day1 < row.day2 && row.day2 < row.day3) { "${row.code}：入院日Ⅰ、Ⅱ、Ⅲの順になっていません" }
            check(minOf(row.points1, row.points2, row.points3) >= 0) { "${row.code}：点数が正しくありません" }
        }
        val majors = files.classifications.map { it.code.take(6) }.toSet()
        val codes = files.classifications.map { it.code }.toSet()
        for (row in files.definitions) {
            check(row.majorCode in majors) { "${row.majorCode}：定義表にあるが、分類がありません" }
            check(row.classificationCode == null || row.classificationCode in codes) { "${row.classificationCode}：定義表にあるが、分類がありません" }
        }
        val defined = files.definitions.filter { it.kind == DpcDefinitionKind.ICD }.map { it.majorCode }.toSet()
        (majors - defined).forEach { add("$it：定義表に ICD がありません") }
    }

    @GraphQLDescription("UC-008：自院の係数を入力する。年の途中に係数だけを変えるときも同じ（A1）")
    fun registerDpcHospitalCoefficient(effectiveFrom: LocalDate, input: CoefficientInput): CoefficientView {
        requirePermission(MASTER_EDIT)
        val existing = DpcHospitalCoefficientTable.listAll()
        validate { check(existing.none { it.effectiveFrom >= effectiveFrom }) { "$effectiveFrom 以後に始まる係数がすでにあります" } }
        existing.filter { effectiveFrom in Period(it.effectiveFrom, it.effectiveTo) }
            .forEach { DpcHospitalCoefficientTable.save(it.copy(effectiveTo = effectiveFrom.minusDays(1))) }
        val saved = DpcHospitalCoefficientTable.add(
            DpcHospitalCoefficient(0, institutionId(), input.basic, input.function1, input.function2, input.emergency, input.transition, effectiveFrom),
        )
        return CoefficientView(saved, saved.total)
    }
}
