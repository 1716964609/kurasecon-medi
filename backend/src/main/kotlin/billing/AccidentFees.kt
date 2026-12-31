package com.sunlightjetrans.henrypoc.billing

import com.sunlightjetrans.henrypoc.billing.AccountingProblemReportSeverity.`赤（確定できない）` as RED
import com.sunlightjetrans.henrypoc.billing.AccountingProblemReportSeverity.`黄（請求に問題のおそれ）` as YELLOW
import com.sunlightjetrans.henrypoc.common.isValidOn
import com.sunlightjetrans.henrypoc.common.toJstDate
import com.sunlightjetrans.henrypoc.karte.InsuranceCombination
import com.sunlightjetrans.henrypoc.karte.InsuranceCombinationTable
import com.sunlightjetrans.henrypoc.karte.SessionTable
import java.math.BigDecimal
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.innerJoin
import org.jetbrains.exposed.v1.core.isNotNull
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.selectAll

/** 健康保険の点数表のほかに、金額の項目を使う制度 */
enum class AccidentSystem(private val appliesTo: AccidentFeeItemAppliesTo) {
    労災(AccidentFeeItemAppliesTo.労災), 自賠責(AccidentFeeItemAppliesTo.自賠責);

    fun uses(item: AccidentFeeItem) = item.appliesTo == appliesTo || item.appliesTo == AccidentFeeItemAppliesTo.両方

    companion object {
        /** 事故に医療保険があれば健康保険、労災があれば労災の決まりで計算する（6.1 の 1） */
        fun of(combination: InsuranceCombination): AccidentSystem? = when {
            combination.patientAccidentInsuranceId != null -> 労災
            combination.patientTrafficAccidentId != null && combination.patientHealthInsuranceId == null -> 自賠責
            else -> null
        }

        /** SQL の条件：労災か自賠責の組合せ */
        fun isAccident(): Op<Boolean> = InsuranceCombinationTable.patientAccidentInsuranceId.isNotNull() or (InsuranceCombinationTable.patientTrafficAccidentId.isNotNull() and InsuranceCombinationTable.patientHealthInsuranceId.isNull())
    }
}

/** 労災と自賠責だけの項目を、会計に使う（BR-301～BR-303） */
class AccidentFees private constructor(val combinations: Map<Long, InsuranceCombination>, private val fees: List<AccidentFeeItem>) {
    private fun systemOf(unit: CalculationUnit) = combinations.getValue(unit.insuranceCombinationId).let(AccidentSystem::of)

    /** BR-302：健康保険の項目を、代わりに算定する項目に置き換える。労災でも自賠責でもなくなれば、元に戻す */
    fun replace(units: List<UnitWithItems>, masters: ItemMasters): List<UnitWithItems> = units.map { target ->
        val system = systemOf(target.unit)
        target.copy(items = target.items.map { item -> replaced(item, system, masters).also { if (it != item) CalculationItemTable.overwrite(it) } })
    }

    private fun replaced(item: CalculationItem, system: AccidentSystem?, masters: ItemMasters): CalculationItem {
        val original = masters.procedureOf(item)?.let { it.sectionCode.takeIf { _ -> "加算" !in it.name } } ?: item.mealFeeId?.let { masters.meals.getValue(it).kind.name }
        if (item.medicalProcedureMasterId == null && item.mealFeeId == null) return item
        val fee = fees.firstOrNull { original != null && it.replacesSectionCode == original && system?.uses(it) == true }
        if (fee?.id == item.accidentFeeItemId) return item
        val price = fee?.value?.takeIf { fee.valueType == AccidentFeeItemValueType.金額 } ?: item.mealFeeId?.let { masters.meals.getValue(it).amount }
        return item.copy(accidentFeeItemId = fee?.id, unitPrice = price)
    }

    /** 自賠責の分に明細書の欄を付け、それ以外からは消す。職員が選び直した欄は変えない（BR-308） */
    fun assignColumns(units: List<UnitWithItems>, masters: ItemMasters, date: LocalDate): List<UnitWithItems> {
        val columns = if (units.any { systemOf(it.unit) == AccidentSystem.自賠責 }) StatementColumns.on(date) else null
        return units.map { target ->
            val isLiability = systemOf(target.unit) == AccidentSystem.自賠責
            target.copy(items = target.items.map { item ->
                val new = when {
                    !isLiability -> item.copy(statementColumn = null, isColumnManual = null)
                    item.isColumnManual == true && item.statementColumn in StatementColumns.allowedFor(item, masters) -> item
                    else -> item.copy(statementColumn = columns!!.of(item, masters), isColumnManual = null)
                }
                if (new != item) CalculationItemTable.overwrite(new)
                new
            })
        }
    }

    fun usesLiability(units: List<UnitWithItems>) = units.any { systemOf(it.unit) == AccidentSystem.自賠責 }

    /** 制度に合わない項目と、日数や回数の上限を超えた項目 */
    fun problems(units: List<UnitWithItems>, masters: ItemMasters, date: LocalDate): List<Problem> = buildList {
        val used = units.filter { it.unit.claimType != CalculationUnitClaimType.算定しない }.flatMap { target -> target.items.mapNotNull { item -> masters.feeOf(item)?.let { target.unit to it } } }
        for ((unit, fee) in used) {
            if (systemOf(unit)?.uses(fee) != true) add(RED to "「${fee.name}」は、${if (fee.appliesTo == AccidentFeeItemAppliesTo.両方) "労災か自賠責" else fee.appliesTo}の会計だけで算定できます（BR-303）")
            else if (date < fee.validFrom || fee.validTo?.let { date > it } == true) add(YELLOW to "「${fee.name}」は、診療日に合わない版の値です。入れ直してください")
        }
        val limited = used.filter { (_, fee) -> fee.maxDays != null || fee.maxTimes != null }.distinctBy { (unit, fee) -> accidentOf(unit) to fee.code }
        if (limited.isEmpty()) return@buildList
        val counts = countsUntil(limited.map { it.second.code }.toSet(), limited.map { accidentOf(it.first) }.toSet(), date)
        for ((unit, fee) in limited) {
            val own = counts.filter { it.accident == accidentOf(unit) && it.code == fee.code }
            val days = own.map { it.date }.distinct().size
            val times = own.sumOf { it.times }
            if (fee.maxDays != null && days > fee.maxDays) add(YELLOW to "「${fee.name}」は ${fee.maxDays} 日までです（$days 日目）")
            if (fee.maxTimes != null && times > fee.maxTimes) add(YELLOW to "「${fee.name}」は、1 回の事故で ${fee.maxTimes} 回までです（$times 回目。BR-303）")
        }
    }

    private class Counted(val accident: Pair<AccidentSystem, Long>?, val code: String, val date: LocalDate, val times: Int)

    private fun accidentOf(unit: CalculationUnit): Pair<AccidentSystem, Long>? = accidentOf(combinations.getValue(unit.insuranceCombinationId))
    private fun accidentOf(combination: InsuranceCombination): Pair<AccidentSystem, Long>? = when (AccidentSystem.of(combination)) {
        AccidentSystem.労災 -> AccidentSystem.労災 to combination.patientAccidentInsuranceId!!
        AccidentSystem.自賠責 -> AccidentSystem.自賠責 to combination.patientTrafficAccidentId!!
        null -> null
    }

    /** 同じ労災か事故で、この日までに算定した回数 */
    private fun countsUntil(codes: Set<String>, accidents: Set<Pair<AccidentSystem, Long>?>, date: LocalDate): List<Counted> {
        fun idsOf(system: AccidentSystem) = accidents.filterNotNull().filter { it.first == system }.map { it.second }
        fun isSameAccident() = (InsuranceCombinationTable.patientAccidentInsuranceId inList idsOf(AccidentSystem.労災)) or
            ((InsuranceCombinationTable.patientTrafficAccidentId inList idsOf(AccidentSystem.自賠責)) and AccidentSystem.isAccident())
        val units = CalculationItemTable.innerJoin(AccidentFeeItemTable, { accidentFeeItemId }, { id }).innerJoin(CalculationUnitTable, { CalculationItemTable.calculationUnitId }, { id })
            .innerJoin(InsuranceCombinationTable, { CalculationUnitTable.insuranceCombinationId }, { id })
        fun isCounted() = (AccidentFeeItemTable.code inList codes) and isSameAccident() and (CalculationUnitTable.claimType neq CalculationUnitClaimType.算定しない)
        val outpatient = units.innerJoin(SessionAccountingTable, { CalculationUnitTable.sessionAccountingId }, { id }).innerJoin(SessionTable, { SessionAccountingTable.sessionId }, { id }).selectAll().where { isCounted() }
            .map { Counted(accidentOf(InsuranceCombinationTable.read(it)), it[AccidentFeeItemTable.code], it[SessionTable.scheduledAt].toJstDate(), it[CalculationItemTable.quantity].toInt() * it[CalculationUnitTable.times]) }
        val inpatient = units.innerJoin(CalculationDailyCountTable, { CalculationUnitTable.id }, { calculationUnitId }).selectAll().where { isCounted() }
            .map { Counted(accidentOf(InsuranceCombinationTable.read(it)), it[AccidentFeeItemTable.code], it[CalculationDailyCountTable.serviceDate], it[CalculationItemTable.quantity].toInt() * it[CalculationDailyCountTable.count]) }
        return (outpatient + inpatient).filter { it.date <= date && it.times > 0 }
    }

    companion object {
        /** 労災と自賠責の算定単位があるか、置き換えた項目が残っているときだけ使う */
        fun of(units: List<UnitWithItems>, date: LocalDate): AccidentFees? {
            val combinations = InsuranceCombinationTable.listByIds(units.map { it.unit.insuranceCombinationId }.toSet())
            if (combinations.values.none { AccidentSystem.of(it) != null } && units.flatMap { it.items }.none { it.accidentFeeItemId != null || it.statementColumn != null }) return null
            val fees = AccidentFeeItemTable.list { isValidOn(AccidentFeeItemTable.validFrom, AccidentFeeItemTable.validTo, date) and AccidentFeeItemTable.replacesSectionCode.isNotNull() }
            return AccidentFees(combinations, fees)
        }

        /** 金額の項目の、1 回の額。食事は含まない */
        fun yenOf(items: List<CalculationItem>): BigDecimal = items.filter { it.accidentFeeItemId != null && it.mealFeeId == null && it.unitPrice != null }.fold(BigDecimal.ZERO) { sum, it -> sum + it.unitPrice!! * it.quantity }
    }
}
