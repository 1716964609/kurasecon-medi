package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription

@GraphQLDescription("分岐の判定。[value] は 14 桁の中の値、[names] は根拠になった治療または病名")
data class DpcBranch(val label: String, val value: String, val names: List<String>)

data class DpcCandidate(
    val classification: DpcClassification,
    @GraphQLDescription("分岐の判定と、その根拠") val branches: List<DpcBranch>,
    @GraphQLDescription("システムでは決められず、医師が判断する項目（病態、年齢、重症度など）。この分類になる条件を示す") val judgements: List<String>,
)

/** 副傷病。疑いは含まない */
data class DpcComorbidity(val name: String, val icd: String, val majorCodes: Set<String>)

/** 薬や療法の見分け方。「|」はどれか、「&」はすべて、「!」は行っていないこと */
class DpcRule(text: String) {
    private val ways = text.split('|').map { way -> way.split('&').map { Term(it.startsWith("!"), it.removePrefix("!")) } }

    private class Term(val isAbsent: Boolean, text: String) {
        val kind = text.take(1)
        val value = text.drop(1)
        fun isMetBy(treatment: DpcTreatment) = if (kind == MEDICINE) treatment.medicineCode?.startsWith(value) == true else treatment.matches(value)
    }

    /** 当てはまった治療の名前。当てはまらなければ null */
    fun namesIn(treatments: List<DpcTreatment>): List<String>? = ways.mapNotNull { terms ->
        val found = terms.map { term -> term to treatments.filter(term::isMetBy).map { it.name } }
        if (found.all { (term, names) -> names.isEmpty() == term.isAbsent }) found.flatMap { it.second } else null
    }.takeIf { it.isNotEmpty() }?.flatten()

    companion object {
        private const val MEDICINE = "M"
        private val TERM = Regex("!?(M[0-9A-Z]+|P[^|&!]+)")
        fun isValid(text: String) = text.split('|', '&').all(TERM::matches)
    }
}

/**
 * 病名、手術、処置、副傷病の順に分岐をたどり、14 桁の分類の候補を求める（BR-174）。点数は見ない。
 * 桁の意味：1～6 疾病、7 病態等、8 年齢等、9～10 手術、11 手術・処置等１、12 手術・処置等２、13 定義副傷病、14 重症度等。「x」は分岐に使わない。
 */
class DpcClassifier(
    private val classifications: List<DpcClassification>, private val definitions: List<DpcDefinition>, private val treatments: List<DpcTreatment>, private val comorbidities: List<DpcComorbidity>,
    /** 分類を適用する入院のときの年齢（保医発0318第4号 第2の3(3)） */
    private val age: Int? = null,
) {
    private val hasSurgery = treatments.any { it.isSurgery }
    private val byMajor = definitions.groupBy { it.majorCode }
    private val found = definitions.filter { it.kind in MATCHED }.associateWith(::namesOf)

    /** 条件を医師が確かめる薬や療法。使っていないものは除く（使ったかどうかも分からないものは残す） */
    private val uncertain = found.filter { (definition, names) -> definition.note != null && (definition.rule == null || names != null) }.keys

    /** 分類 1 件の中の、一つの分岐。[ranks] は優先する順に並べた値と根拠。[values] は、この分類に入る値 */
    private class Step(val label: String, val value: String, val ranks: List<Pair<String, List<String>>>, values: Set<String> = setOf(value)) {
        val isUnused = value.all { it == 'x' }
        val rank = if (isUnused) 0 else ranks.indexOfFirst { it.first in values }
        val branch get() = if (isUnused) null else DpcBranch(label, value, ranks[rank].second)
    }

    /** 医師が確かめる条件があるときは、当てはまる場合とそうでない場合の両方を示す */
    fun candidates(): List<DpcCandidate> {
        val plain = candidatesWith(null)
        val more = uncertain.distinctBy { Triple(it.kind, it.code, it.branchFlag) }.flatMap { assumed ->
            candidatesWith(assumed).map { it.copy(judgements = it.judgements + "${assumed.kind}：${assumed.note}") }
        }
        return (plain + more).distinctBy { it.classification.code }.sortedBy { it.classification.code }
    }

    /**
     * 複数の分岐に当てはまるときは、ツリー図の下にあるものを選ぶ（保医発0318第4号 第2の1(5)）。
     * 定義表に優先の順があれば、それに従う。なければ、手術は 99、97、03、02、01 の順、処置等は なし、1、2、3 の順に下へ並ぶものとする。
     */
    private fun candidatesWith(assumed: DpcDefinition?): List<DpcCandidate> {
        val ranks = HashMap<String, List<List<Pair<String, List<String>>>>>()
        val possible = classifications.filter { row -> conditionsOf(row).all { it.isPossible } }.associateWith { row ->
            val major = row.code.take(6)
            val whole = ranks.getOrPut(major) { ranksOf(definitionsOf(row).filter { it.dpcClassificationId == null }, assumed) }
            val own = definitionsOf(row)
            stepsOf(row, if (own.all { it.dpcClassificationId == null }) whole else ranksOf(own, assumed))
        }.filterValues { steps -> steps.all { it.rank >= 0 } }
        // 病態等と年齢等は、年齢で決まらなければ医師が判断するので、その値ごとにツリー図をたどる
        return possible.entries.groupBy { it.key.code.take(8) }.values.flatMap { rows ->
            var remaining = rows
            for (index in 0..3) {
                val best = remaining.minOf { it.value[index].rank }
                remaining = remaining.filter { it.value[index].rank == best }
            }
            remaining.map { (row, steps) ->
                val conditions = conditionsOf(row)
                DpcCandidate(row, conditions.mapNotNull { it.branch } + steps.mapNotNull { it.branch }, conditions.mapNotNull { it.judgement })
            }
        }
    }

    /** その疾病の定義にない手術（A2） */
    fun undefinedSurgeries(): List<String> {
        val defined = definitions.filter { it.kind == DpcDefinitionKind.手術 }.flatMap(::partsOf)
        return treatments.filter { surgery -> surgery.isSurgery && defined.none(surgery::matches) }.map { it.name }
    }

    fun hasDefinedSurgery() = hasDefined(DpcDefinitionKind.手術)
    fun hasDefinedTreatment() = hasDefined(DpcDefinitionKind.`手術・処置等１`) || hasDefined(DpcDefinitionKind.`手術・処置等２`)
    private fun hasDefined(kind: DpcDefinitionKind) = found.any { (definition, names) -> definition.kind == kind && names != null }

    private fun definitionsOf(row: DpcClassification) = byMajor[row.code.take(6)].orEmpty().filter { it.dpcClassificationId == null || it.dpcClassificationId == row.id }

    private fun ranksOf(own: List<DpcDefinition>, assumed: DpcDefinition?) = listOf(
        surgeryRanks(matched(own, DpcDefinitionKind.手術, assumed)), treatmentRanks(matched(own, DpcDefinitionKind.`手術・処置等１`, assumed)),
        treatmentRanks(matched(own, DpcDefinitionKind.`手術・処置等２`, assumed)), comorbidityRanks(matched(own, DpcDefinitionKind.定義副傷病, assumed)),
    )

    private fun stepsOf(row: DpcClassification, ranks: List<List<Pair<String, List<String>>>>): List<Step> = listOf(
        Step("手術", row.code.substring(8, 10), ranks[0]),
        Step("手術・処置等１", row.code.substring(10, 11), ranks[1], row.treatmentValues?.map { it.toString() }?.toSet() ?: setOf(row.code.substring(10, 11))),
        Step("手術・処置等２", row.code.substring(11, 12), ranks[2]),
        Step("定義副傷病", row.code.substring(12, 13), ranks[3]),
    )

    /** 当てはまった定義。医師が確かめるものは、[assumed] のときだけ数える */
    private fun matched(own: List<DpcDefinition>, kind: DpcDefinitionKind, assumed: DpcDefinition?): List<Pair<DpcDefinition, List<String>>> = own.filter { it.kind == kind }.mapNotNull { row ->
        val isSame = assumed != null && row.kind == assumed.kind && row.code == assumed.code && row.branchFlag == assumed.branchFlag
        if (row in uncertain) (row to found[row].orEmpty()).takeIf { isSame } else found[row]?.let { row to it }
    }

    private fun ranked(rows: List<Pair<DpcDefinition, List<String>>>) = rows.groupBy({ it.first.branchFlag }, { it.second }).map { (flag, names) -> flag to names.flatten().distinct() }

    private fun surgeryRanks(rows: List<Pair<DpcDefinition, List<String>>>): List<Pair<String, List<String>>> {
        val surgeries = treatments.filter { it.isSurgery }.map { it.name }
        val rest = if (hasSurgery) OTHER_SURGERY to surgeries else NO_SURGERY to emptyList()
        return (ranked(rows.sortedWith(compareBy({ it.first.priority ?: 0 }, { it.first.branchFlag }))) + rest).distinctBy { it.first }
    }

    private fun treatmentRanks(rows: List<Pair<DpcDefinition, List<String>>>) =
        (ranked(rows.sortedWith(compareByDescending<Pair<DpcDefinition, List<String>>> { it.first.priority ?: 0 }.thenByDescending { it.first.branchFlag })) + (NONE to emptyList())).distinctBy { it.first }

    /** フラグ 1 は手術の有無によらず、2 は手術なし、3 は手術ありのときだけ数える（保医発0318第4号 第2の2(2)） */
    private fun comorbidityRanks(rows: List<Pair<DpcDefinition, List<String>>>): List<Pair<String, List<String>>> {
        val flags = setOf("1", if (hasSurgery) "3" else "2")
        val names = rows.filter { it.first.branchFlag in flags }.flatMap { it.second }.distinct()
        return if (names.isEmpty()) listOf(NONE to names) else listOf("1" to names, NONE to emptyList())
    }

    private fun partsOf(definition: DpcDefinition) = definition.code.split('+', '＋')

    /** 定義に当てはまった治療または病名。「＋」で並ぶ手術は、すべて行ったときだけ当てはまる */
    private fun namesOf(definition: DpcDefinition): List<String>? {
        if (definition.rule != null) return DpcRule(definition.rule).namesIn(treatments)
        val found = partsOf(definition).map { part ->
            if (definition.kind == DpcDefinitionKind.定義副傷病) comorbidities.filter { DpcCodes.matches(part, it.icd) || it.majorCodes.any { major -> DpcCodes.matches(part, major) } }.map { it.name }
            else treatments.filter { it.matches(part) }.map { it.name }
        }
        return if (found.all { it.isNotEmpty() }) found.flatten() else null
    }

    /** 病態等、年齢等、重症度等の一つの桁。年齢で決まるものは決め、残りは医師が判断する */
    private class Condition(val isPossible: Boolean, val branch: DpcBranch?, val judgement: String?)

    private fun conditionsOf(row: DpcClassification): List<Condition> = CONDITIONS.mapNotNull { (kind, label, index) ->
        val value = row.code[index].toString()
        if (value == "x") return@mapNotNull null
        val rows = definitionsOf(row).filter { it.kind == kind }
        val fitting = rows.filter { isFitting(it) }
        val names = fitting.filter { it.branchFlag == value }.map { it.name }.distinct()
        when {
            rows.isEmpty() -> Condition(true, null, label)
            names.isEmpty() -> Condition(false, null, null)
            fitting.all { it.branchFlag == value } && age != null -> Condition(true, DpcBranch(label, value, listOf("年齢 $age 歳")), null)
            else -> Condition(true, null, "$label：${names.joinToString("、または ")}")
        }
    }

    /** 年齢の範囲から外れる行を除く */
    private fun isFitting(definition: DpcDefinition): Boolean {
        val (from, to) = AGE.matchEntire(definition.code)?.destructured ?: return true
        return age == null || age in from.toInt() until to.toInt()
    }

    private companion object {
        const val OTHER_SURGERY = "97"
        const val NO_SURGERY = "99"
        const val NONE = "0"
        val AGE = Regex("1:(\\d+)-(\\d+)")
        val MATCHED = setOf(DpcDefinitionKind.手術, DpcDefinitionKind.`手術・処置等１`, DpcDefinitionKind.`手術・処置等２`, DpcDefinitionKind.定義副傷病)
        val CONDITIONS = listOf(Triple(DpcDefinitionKind.病態等, "病態等", 6), Triple(DpcDefinitionKind.年齢等, "年齢、出生時体重等", 7), Triple(DpcDefinitionKind.重症度等, "重症度等", 13))
    }
}
