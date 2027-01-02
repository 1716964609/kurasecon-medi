package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterPointType
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import java.math.BigDecimal
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.innerJoin
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.like
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.select

/**
 * 患者が、いつ何を何回算定したか。確定した会計の履歴（CALCULATION_HISTORY）と、まだ確定していない外来会計を合わせる。
 * 同じ日の同じ行為は、多い方の回数を使うので、二重には数えない。
 */
class PastCalculations private constructor(private val counts: Map<Pair<String, LocalDate>, Counts>) {
    /** [bundled] は、DPC の点数に含めた回数。[outpatient] と [inpatient] には入れない */
    private data class Counts(val outpatient: Int, val inpatient: Int, val bundled: Int = 0) {
        val isCharged get() = outpatient + inpatient > 0
    }

    private val byCode by lazy { counts.entries.groupBy({ it.key.first }, { it.key.second to it.value }) }

    private fun countsOf(code: String, from: LocalDate, to: LocalDate): List<Counts> = byCode[code].orEmpty().filter { (date) -> date in from..to }.map { it.second }

    fun count(code: String, from: LocalDate, to: LocalDate, scope: CalculationRuleCountScope?): Int =
        countsOf(code, from, to).sumOf {
            when (scope) {
                CalculationRuleCountScope.外来のみ -> it.outpatient
                CalculationRuleCountScope.入院のみ -> it.inpatient
                else -> it.outpatient + it.inpatient
            }
        }

    /** DPC の点数に含めた回数 */
    fun bundledCount(code: String, from: LocalDate, to: LocalDate): Int = countsOf(code, from, to).sumOf { it.bundled }

    val codes: Set<String> get() = counts.filterValues { it.isCharged }.keys.map { it.first }.toSet()

    fun datesOf(code: String): List<LocalDate> = byCode[code].orEmpty().filter { it.second.isCharged }.map { it.first }.sorted()

    /** 別の行為の分を合わせる */
    operator fun plus(other: PastCalculations) = PastCalculations(counts + other.counts)

    companion object {
        val NONE = PastCalculations(emptyMap())

        /** [exceptAccountingId] の会計と、[until] より後を除く */
        fun of(patientId: Long, codes: Set<String>, until: LocalDate, exceptAccountingId: Long): PastCalculations {
            if (codes.isEmpty()) return PastCalculations(emptyMap())
            return read(patientId, until, exceptAccountingId) { MedicalProcedureMasterTable.code inList codes }
        }

        /** [from] から [until] までに算定した、すべての行為。短い期間だけで使う */
        fun since(patientId: Long, from: LocalDate, until: LocalDate, exceptAccountingId: Long): PastCalculations = read(patientId, until, exceptAccountingId, from) { Op.TRUE }

        /** 最後に初診料（診療識別 11）を算定した日 */
        fun lastFirstVisit(patientId: Long, until: LocalDate, exceptAccountingId: Long): LocalDate? =
            read(patientId, until, exceptAccountingId) { MedicalProcedureMasterTable.categoryCode like "$FIRST_VISIT%" }.counts.filterValues { it.isCharged }.keys.maxOfOrNull { it.second }

        const val FIRST_VISIT = "11"
        private const val MAX_COUNT = 999

        /** 一つの項目を、何回の算定と数えるか。枚数や量で点数が変わる行為（[isStepped]）の数量は、回数ではない */
        fun countOf(quantity: BigDecimal, times: Int, isStepped: Boolean): Int = ((if (isStepped) BigDecimal.ONE else quantity).toLong().coerceIn(1, MAX_COUNT.toLong()) * times).coerceAtMost(MAX_COUNT.toLong()).toInt()

        private fun read(patientId: Long, until: LocalDate, exceptAccountingId: Long, from: LocalDate? = null, procedures: () -> Op<Boolean>): PastCalculations {
            val exceptDate = SessionAccountingTable.innerJoin(SessionTable, { sessionId }, { id }).select(SessionTable.scheduledAt).where { SessionAccountingTable.id eq exceptAccountingId }.singleOrNull()?.get(SessionTable.scheduledAt)?.toJstDate()
            val confirmed = CalculationHistoryTable.innerJoin(MedicalProcedureMasterTable, { medicalProcedureMasterId }, { id })
                .select(MedicalProcedureMasterTable.code, CalculationHistoryTable.calculatedOn, CalculationHistoryTable.scope, CalculationHistoryTable.isDpcBundled)
                .where { (CalculationHistoryTable.patientId eq patientId) and (CalculationHistoryTable.calculatedOn lessEq until) and (from?.let { CalculationHistoryTable.calculatedOn greaterEq it } ?: Op.TRUE) and procedures() }
                .toList()
            val (bundled, charged) = confirmed.partition { it[CalculationHistoryTable.isDpcBundled] }
            fun countsOf(rows: List<ResultRow>) = rows.groupingBy { it[MedicalProcedureMasterTable.code] to it[CalculationHistoryTable.calculatedOn] }.eachCount()
            val current = SessionTable.innerJoin(SessionAccountingTable, { id }, { sessionId }).innerJoin(CalculationUnitTable, { SessionAccountingTable.id }, { sessionAccountingId })
                .innerJoin(CalculationItemTable, { CalculationUnitTable.id }, { calculationUnitId }).innerJoin(MedicalProcedureMasterTable, { CalculationItemTable.medicalProcedureMasterId }, { id })
                .select(MedicalProcedureMasterTable.code, SessionTable.scheduledAt, CalculationItemTable.quantity, CalculationUnitTable.times, MedicalProcedureMasterTable.stepSize, MedicalProcedureMasterTable.pointType)
                .where {
                    (SessionTable.patientId eq patientId) and (SessionAccountingTable.id neq exceptAccountingId) and (SessionTable.scheduledAt less until.plusDays(1).atJst()) and (from?.let { SessionTable.scheduledAt greaterEq it.atJst() } ?: Op.TRUE) and
                        (CalculationItemTable.bundledBy.isNull() or (CalculationItemTable.bundledBy eq CalculationItemBundledBy.なし)) and (CalculationUnitTable.claimType neq CalculationUnitClaimType.算定しない) and procedures()
                }
                .map { (it[MedicalProcedureMasterTable.code] to it[SessionTable.scheduledAt].toJstDate()) to countOf(it[CalculationItemTable.quantity], it[CalculationUnitTable.times], it[MedicalProcedureMasterTable.stepSize] != null || it[MedicalProcedureMasterTable.pointType] == MedicalProcedureMasterPointType.手入力) }
            val currentCounts = current.groupBy({ it.first }, { it.second }).mapValues { (_, counts) -> counts.sum() }
            // この会計を以前に確定したときの履歴は、数えない。ほかの会計が同じ日にあれば、そちらの項目から数える
            val outpatient = countsOf(charged.filter { it[CalculationHistoryTable.scope] == CalculationHistoryScope.外来 && it[CalculationHistoryTable.calculatedOn] != exceptDate })
            val inpatient = countsOf(charged.filter { it[CalculationHistoryTable.scope] == CalculationHistoryScope.入院 })
            val inDpc = countsOf(bundled)
            return PastCalculations((currentCounts.keys + outpatient.keys + inpatient.keys + inDpc.keys).associateWith { Counts(maxOf(currentCounts[it] ?: 0, outpatient[it] ?: 0), inpatient[it] ?: 0, inDpc[it] ?: 0) })
        }
    }
}
