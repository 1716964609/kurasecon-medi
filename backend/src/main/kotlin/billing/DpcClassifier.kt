package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription

@GraphQLDescription("分岐の判定。[value] は 14 桁の中の値、[names] は根拠になった治療または病名")
data class DpcBranch(val label: String, val value: String, val names: List<String>)

data class DpcCandidate(
    val classification: DpcClassification,
    @GraphQLDescription("分岐の判定と、その根拠") val branches: List<DpcBranch>,
    @GraphQLDescription("システムでは決められず、医師が判断する項目（病態、年齢、重症度など）") val judgements: List<String>,
)

/** 副傷病。疑いは含まない */
data class DpcComorbidity(val name: String, val icd: String, val majorCodes: Set<String>)

/**
 * 病名、手術、処置、副傷病の順に分岐をたどり、14 桁の分類の候補を求める（BR-174）。点数は見ない。
 * 桁の意味：1～6 疾病、7 病態等、8 年齢等、9～10 手術、11 手術・処置等１、12 手術・処置等２、13 定義副傷病、14 重症度等。「x」は分岐に使わない。
 */
class DpcClassifier(private val classifications: List<DpcClassification>, private val definitions: List<DpcDefinition>, private val treatments: List<DpcTreatment>, private val comorbidities: List<DpcComorbidity>) {
    private val hasSurgery = treatments.any { it.isSurgery }

    /** 分類 1 件の中の、一つの分岐。[ranks] は優先する順に並べた値と根拠 */
    private class Step(val label: String, val value: String, val ranks: List<Pair<String, List<String>>>) {
        val isUnused = value.all { it == 'x' }
        val rank = if (isUnused) 0 else ranks.indexOfFirst { it.first == value }
        val branch get() = if (isUnused) null else DpcBranch(label, value, ranks[rank].second)
    }

    /**
     * 複数の分岐に当てはまるときは、ツリー図の下にあるものを選ぶ（保医発0318第4号 第2の1(5)）。
     * ツリー図では、手術は 99、97、03、02、01 の順、処置等は なし、1、2、3 の順に下へ並ぶ。
     */
    fun candidates(): List<DpcCandidate> {
        val possible = classifications.associateWith(::stepsOf).filterValues { steps -> steps.all { it.rank >= 0 } }
        // 病態等と年齢等は医師が判断するので、その値ごとにツリー図をたどる
        return possible.entries.groupBy { it.key.code.take(8) }.values.flatMap { rows ->
            var remaining = rows
            for (index in 0..3) {
                val best = remaining.minOf { it.value[index].rank }
                remaining = remaining.filter { it.value[index].rank == best }
            }
            remaining.map { (row, steps) -> DpcCandidate(row, steps.mapNotNull { it.branch }, judgementsOf(row)) }
        }.sortedBy { it.classification.code }
    }

    /** その疾病の定義にない手術（A2） */
    fun undefinedSurgeries(): List<String> {
        val defined = definitions.filter { it.kind == DpcDefinitionKind.手術 }
        return treatments.filter { surgery -> surgery.isSurgery && defined.none { d -> partsOf(d).any(surgery::matches) } }.map { it.name }
    }

    fun hasDefinedSurgery() = hasDefined(DpcDefinitionKind.手術)
    fun hasDefinedTreatment() = hasDefined(DpcDefinitionKind.`手術・処置等１`) || hasDefined(DpcDefinitionKind.`手術・処置等２`)
    private fun hasDefined(kind: DpcDefinitionKind) = definitions.any { it.kind == kind && namesOf(it) != null }

    private fun stepsOf(row: DpcClassification): List<Step> {
        val own = definitions.filter { it.majorCode == row.code.take(6) && (it.dpcClassificationId == null || it.dpcClassificationId == row.id) }
        return listOf(
            Step("手術", row.code.substring(8, 10), surgeryRanks(own)),
            Step("手術・処置等１", row.code.substring(10, 11), treatmentRanks(own, DpcDefinitionKind.`手術・処置等１`)),
            Step("手術・処置等２", row.code.substring(11, 12), treatmentRanks(own, DpcDefinitionKind.`手術・処置等２`)),
            Step("定義副傷病", row.code.substring(12, 13), comorbidityRanks(own)),
        )
    }

    private fun matched(own: List<DpcDefinition>, kind: DpcDefinitionKind): Map<String, List<String>> =
        own.filter { it.kind == kind }.mapNotNull { row -> namesOf(row)?.let { row.branchFlag to it } }.groupBy({ it.first }, { it.second }).mapValues { it.value.flatten().distinct() }

    private fun surgeryRanks(own: List<DpcDefinition>): List<Pair<String, List<String>>> {
        val surgeries = treatments.filter { it.isSurgery }.map { it.name }
        val rest = if (hasSurgery) OTHER_SURGERY to surgeries else NO_SURGERY to emptyList()
        return (matched(own, DpcDefinitionKind.手術).toSortedMap().toList() + rest).distinctBy { it.first }
    }

    private fun treatmentRanks(own: List<DpcDefinition>, kind: DpcDefinitionKind) = matched(own, kind).toSortedMap(reverseOrder()).toList() + (NONE to emptyList())

    /** フラグ 1 は手術の有無によらず、2 は手術なし、3 は手術ありのときだけ数える（保医発0318第4号 第2の2(2)） */
    private fun comorbidityRanks(own: List<DpcDefinition>): List<Pair<String, List<String>>> {
        val flags = setOf("1", if (hasSurgery) "3" else "2")
        val names = matched(own, DpcDefinitionKind.定義副傷病).filterKeys { it in flags }.values.flatten().distinct()
        return if (names.isEmpty()) listOf(NONE to names) else listOf("1" to names, NONE to emptyList())
    }

    private fun partsOf(definition: DpcDefinition) = definition.code.split('+', '＋')

    /** 定義に当てはまった治療または病名。「＋」で並ぶ手術は、すべて行ったときだけ当てはまる */
    private fun namesOf(definition: DpcDefinition): List<String>? {
        val found = partsOf(definition).map { part ->
            if (definition.kind == DpcDefinitionKind.定義副傷病) comorbidities.filter { DpcCodes.matches(part, it.icd) || it.majorCodes.any { major -> DpcCodes.matches(part, major) } }.map { it.name }
            else treatments.filter { it.matches(part) }.map { it.name }
        }
        return if (found.all { it.isNotEmpty() }) found.flatten() else null
    }

    private fun judgementsOf(row: DpcClassification) =
        listOf("病態等" to 6, "年齢、出生時体重等" to 7, "重症度等" to 13).filter { (_, index) -> row.code[index] != 'x' }.map { it.first }

    private companion object {
        const val OTHER_SURGERY = "97"
        const val NO_SURGERY = "99"
        const val NONE = "0"
    }
}
