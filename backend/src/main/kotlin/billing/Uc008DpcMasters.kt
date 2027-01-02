package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import com.sunlightjetrans.kurasecon.medi.common.duplicatesBy
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.isValidOn
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.MASTER_EDIT
import java.math.BigDecimal
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.Column
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.max
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.core.substring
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
    @GraphQLDescription("手術・処置等１の桁にまとめた値") val treatmentValues: String? = null,
    @GraphQLDescription("医科点数表で算定する分類か。入院日と点数は 0 にする") val isFeeForService: Boolean = false,
)

data class DpcDefinitionRow(
    @GraphQLDescription("分類 1 件だけに関わるときの分類番号") val classificationCode: String? = null,
    val majorCode: String,
    val kind: DpcDefinitionKind,
    val code: String,
    val name: String,
    val branchFlag: String,
    val priority: Int? = null,
    @GraphQLDescription("薬や療法の見分け方") val rule: String? = null,
    @GraphQLDescription("自動では確かめられない条件") val note: String? = null,
)

data class CodingCheckRow(val kind: CodingCheckRuleKind, val icdPattern: String, val message: String, val severity: CodingCheckRuleSeverity)

data class DpcFiles(
    val effectiveFrom: LocalDate,
    val classifications: List<DpcClassificationRow>,
    val definitions: List<DpcDefinitionRow>,
    val codingChecks: List<CodingCheckRow> = emptyList(),
    @GraphQLDescription("大きいファイルを分けて送るときの、2 回目より後か。同じ適用開始日の分類に足す") val continues: Boolean = false,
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

    /** 疾病（先頭の 6 桁）ごとの分類。分類番号の順 */
    fun classificationsOf(majorCodes: Collection<String>, date: LocalDate): List<DpcClassification> = DpcClassificationTable.list {
        isValidOn(DpcClassificationTable.effectiveFrom, DpcClassificationTable.effectiveTo, date) and
            (DpcClassificationTable.code.substring(1, 6) inList majorCodes.toSet())
    }.sortedBy { it.code }

    /** 定義表と点検ルールには終了日がないので、その日までに始まった最新の一式を使う */
    fun codingChecksOn(date: LocalDate): List<CodingCheckRule> =
        startOn(CodingCheckRuleTable, CodingCheckRuleTable.effectiveFrom, date)?.let { from -> CodingCheckRuleTable.list { CodingCheckRuleTable.effectiveFrom eq from } }.orEmpty()

    /** ICD-10 から、疾病（先頭の 6 桁）を求める。定義表の「$」は、その前までが同じならすべてに当てはまる */
    fun majorCodesOf(icds: Collection<String>, date: LocalDate): Map<String, Set<String>> {
        val from = startOn(DpcDefinitionTable, DpcDefinitionTable.effectiveFrom, date) ?: return emptyMap()
        val rows = DpcDefinitionTable.list {
            (DpcDefinitionTable.effectiveFrom eq from) and (DpcDefinitionTable.kind eq DpcDefinitionKind.ICD) and (DpcDefinitionTable.code inList icds.flatMap { DpcCodes.patternsOf(it) + DpcCodes.restOf(it) }.toSet())
        }
        return icds.associateWith { icd -> rows.filter { it.code in DpcCodes.patternsOf(icd) }.ifEmpty { rows.filter { it.code == DpcCodes.restOf(icd) } }.map { it.majorCode }.toSet() }
    }

    /** 分岐を決める定義。ICD の行は除く */
    fun branchesOf(majorCodes: Collection<String>, date: LocalDate): List<DpcDefinition> {
        val from = startOn(DpcDefinitionTable, DpcDefinitionTable.effectiveFrom, date) ?: return emptyList()
        return DpcDefinitionTable.list {
            (DpcDefinitionTable.effectiveFrom eq from) and (DpcDefinitionTable.majorCode inList majorCodes.toSet()) and (DpcDefinitionTable.kind neq DpcDefinitionKind.ICD)
        }
    }

    /** 分類によらず、包括の対象から外す手術など（五号告示、臓器の移植術） */
    fun excludedOn(date: LocalDate): List<DpcDefinition> {
        val from = startOn(DpcDefinitionTable, DpcDefinitionTable.effectiveFrom, date) ?: return emptyList()
        return DpcDefinitionTable.list { (DpcDefinitionTable.effectiveFrom eq from) and (DpcDefinitionTable.kind eq DpcDefinitionKind.出来高) }
    }

    private fun startOn(table: RecordTable<*>, from: Column<LocalDate>, date: LocalDate): LocalDate? =
        table.select(from.max()).where { from lessEq date }.single()[from.max()]
}

/** 定義表のコードの書き方。「I60$」は I60 で始まるすべて、「K1691」はそのコードだけ、「＋」は両方が必要 */
object DpcCodes {
    fun normalize(code: String) = code.replace(".", "").trim().uppercase()

    fun patternsOf(code: String): Set<String> = normalize(code).let { value -> (1..value.length).map { value.take(it) + "$" }.toSet() + value }

    /** 「M!!!!」は、ほかの行にない M のコードのすべて */
    fun restOf(code: String): String = normalize(code).take(1) + "!!!!"

    fun matches(pattern: String, code: String): Boolean = normalize(pattern) in patternsOf(code)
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
        if (!files.continues) DpcClassificationTable.update({ isValidOn(DpcClassificationTable.effectiveFrom, DpcClassificationTable.effectiveTo, from) }) {
            it[effectiveTo] = from.minusDays(1)
        }
        DpcClassificationTable.addAll(
            files.classifications.map { DpcClassification(0, it.code, it.diseaseName, it.day1, it.day2, it.day3, it.points1, it.points2, it.points3, from, null, it.treatmentValues, it.isFeeForService) },
        )
        val ids = DpcClassificationTable.list { DpcClassificationTable.effectiveFrom eq from }.associate { it.code to it.id }
        DpcDefinitionTable.addAll(
            files.definitions.map { DpcDefinition(0, it.classificationCode?.let(ids::getValue), it.majorCode, it.kind, DpcCodes.normalize(it.code), it.name, it.branchFlag, from, it.priority, it.rule, it.note) },
        )
        CodingCheckRuleTable.addAll(files.codingChecks.map { CodingCheckRule(0, it.kind, it.icdPattern, it.message, it.severity, from) })
        return DpcImportResult(files.classifications.size, files.definitions.size, files.codingChecks.size)
    }

    private fun check(files: DpcFiles) = validate {
        val from = files.effectiveFrom
        val earlier = if (files.continues) DpcClassificationTable.list { DpcClassificationTable.effectiveFrom eq from }.map { it.code }.toSet() else emptySet()
        if (files.continues) check(earlier.isNotEmpty()) { "$from に始まる分類がないので、続きを足せません" }
        else {
            check(files.classifications.isNotEmpty()) { "分類が 1 件もありません" }
            check(!DpcClassificationTable.exists { DpcClassificationTable.effectiveFrom greaterEq from }) { "$from 以後に始まる分類がすでにあります" }
        }
        files.classifications.filter { it.code in earlier }.forEach { add("${it.code}：すでに取り込んだ分類番号です") }
        files.classifications.duplicatesBy { it.code }.forEach { add("$it：同じ分類番号が 2 件以上あります") }
        for (row in files.classifications) {
            check(row.code.length == 14) { "${row.code}：分類番号は 14 桁にしてください" }
            if (row.isFeeForService) check(listOf(row.day1, row.day2, row.day3, row.points1, row.points2, row.points3).all { it == 0 }) { "${row.code}：医科点数表で算定する分類の入院日と点数は、0 にしてください" }
            // 入院期間Ⅱのない分類では、入院日ⅠとⅡが同じ日で、Ⅱの点数は 0 になる
            else check((row.day1 < row.day2 || row.day1 == row.day2 && row.points2 == 0) && row.day2 < row.day3) { "${row.code}：入院日Ⅰ、Ⅱ、Ⅲの順になっていません" }
            check(minOf(row.points1, row.points2, row.points3) >= 0) { "${row.code}：点数が正しくありません" }
        }
        val newMajors = files.classifications.map { it.code.take(6) }.toSet()
        val codes = files.classifications.map { it.code }.toSet() + earlier
        val majors = codes.map { it.take(6) }.toSet()
        files.definitions.filter { it.rule != null && !DpcRule.isValid(it.rule) }.forEach { add("${it.majorCode} ${it.code}：見分け方の書き方が正しくありません") }
        for (row in files.definitions) {
            if (row.kind == DpcDefinitionKind.出来高) continue
            check(row.majorCode in majors) { "${row.majorCode}：定義表にあるが、分類がありません" }
            check(row.classificationCode == null || row.classificationCode in codes) { "${row.classificationCode}：定義表にあるが、分類がありません" }
        }
        val defined = files.definitions.filter { it.kind == DpcDefinitionKind.ICD }.map { it.majorCode }.toSet()
        (newMajors - defined).forEach { add("$it：定義表に ICD がありません") }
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
