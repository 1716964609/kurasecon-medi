package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import com.sunlightjetrans.kurasecon.medi.order.ProcedureUsage
import com.sunlightjetrans.kurasecon.medi.order.UsedProcedures
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.count
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greater
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.jdbc.select

private const val RECENT_MONTHS = 3L

/** 診療行為を探すときの並べ方の材料（BR-513）。ほかの医療機関の分は、RLS で見えない */
internal val procedureUsage = ProcedureUsage { date ->
    val times = CalculationHistoryTable.id.count()
    // 履歴は多いので、番号のまま数えてからコードに直す。版が変わった項目は、番号が二つになる
    val byId = CalculationHistoryTable.select(CalculationHistoryTable.medicalProcedureMasterId, times)
        .where { (CalculationHistoryTable.calculatedOn greater date.minusMonths(RECENT_MONTHS)) and (CalculationHistoryTable.calculatedOn lessEq date) }
        .groupBy(CalculationHistoryTable.medicalProcedureMasterId).associate { it[CalculationHistoryTable.medicalProcedureMasterId] to it[times].toInt() }
    val counts = MedicalProcedureMasterTable.select(MedicalProcedureMasterTable.id, MedicalProcedureMasterTable.code).where { MedicalProcedureMasterTable.id inList byId.keys }
        .map { it[MedicalProcedureMasterTable.code] to byId.getValue(it[MedicalProcedureMasterTable.id]) }.groupBy({ it.first }, { it.second }).mapValues { (_, all) -> all.sum() }
    val common = MasterCatalog().revisionOn(date)?.let { revision ->
        CalculationRuleTable.join(MedicalProcedureMasterTable, JoinType.INNER, CalculationRuleTable.medicalProcedureMasterId, MedicalProcedureMasterTable.id)
            .select(MedicalProcedureMasterTable.code).where { (CalculationRuleTable.scoreTableRevisionId eq revision.id) and (CalculationRuleTable.ruleType eq CalculationRuleRuleType.加算) }
            .map { it[MedicalProcedureMasterTable.code] }.toSet()
    }.orEmpty()
    UsedProcedures(counts, common)
}
