package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMaster
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import java.math.BigDecimal
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList

/**
 * 実施時間が基本の時間を超えると増える加算（BR-528）。麻酔の区分を途中で変えたときは、通知（Ｌ００８ (12)）のとおり、
 * 点数の高い区分から基本の時間に充て、残りを区分ごとに数え、端数は合わせてから、長い区分の順に数える
 */
class TimedAdditions(private val catalog: MasterCatalog, private val date: LocalDate) {
    /** 同じ麻酔として、時間を合わせて数えるもの */
    class Part<T>(val item: T, val points: BigDecimal, val minutes: Int)

    /** 元になる項目の加算と、その数え方。[group] が同じ項目は、時間を合わせて数える */
    class Addition(val procedure: MedicalProcedureMaster, val group: String, val base: Int, val step: Int)

    /** [bases] の項目ごとの、時間の加算。コードで引く */
    fun of(bases: Collection<MedicalProcedureMaster>): Map<String, Addition> {
        val revision = catalog.revisionOn(date) ?: return emptyMap()
        if (bases.isEmpty()) return emptyMap()
        val codes = MedicalProcedureMasterTable.list { MedicalProcedureMasterTable.code inList bases.map { it.code }.toSet() }.associate { it.id to it.code }
        val rules = CalculationRuleTable.list {
            (CalculationRuleTable.scoreTableRevisionId eq revision.id) and (CalculationRuleTable.ruleType eq CalculationRuleRuleType.時間の加算) and (CalculationRuleTable.relatedProcedureId inList codes.keys)
        }
        val added = MedicalProcedureMasterTable.listByIds(rules.map { it.medicalProcedureMasterId })
        val current = catalog.proceduresOn(added.values.map { it.code }, date)
        return rules.associate { rule ->
            val requirement = RuleRequirement.parse(rule.requirement)
            val procedure = added.getValue(rule.medicalProcedureMasterId).let { current[it.code] ?: it }
            codes.getValue(rule.relatedProcedureId!!) to
                Addition(procedure, requirement.valueOf(RuleRequirement.GROUP) ?: procedure.code, requirement.valueOf(RuleRequirement.BASE_MINUTES)!!.toInt(), requirement.valueOf(RuleRequirement.STEP_MINUTES)!!.toInt())
        }
    }

    companion object {
        /** 区分ごとの加算の回数 */
        fun <T> countsOf(parts: List<Part<T>>, base: Int, step: Int): Map<T, Int> {
            var room = base
            val left = parts.sortedByDescending { it.points }.map { part -> part to part.minutes - minOf(room, part.minutes).also { room -= it } }
            val counts = left.associate { (part, minutes) -> part.item to minutes / step }.toMutableMap()
            val rests = left.map { (part, minutes) -> part to minutes % step }.filter { it.second > 0 }.sortedWith(compareByDescending<Pair<Part<T>, Int>> { it.second }.thenByDescending { it.first.points })
            for ((part, _) in rests.take((rests.sumOf { it.second } + step - 1) / step)) counts.merge(part.item, 1, Int::plus)
            return counts
        }
    }
}
