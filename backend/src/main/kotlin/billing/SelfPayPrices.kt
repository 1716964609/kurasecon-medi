package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.serialize
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalization
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombination
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationSubsidyTable
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationTable
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinations
import com.sunlightjetrans.kurasecon.medi.karte.PatientHealthInsuranceInsuranceSystem
import com.sunlightjetrans.kurasecon.medi.karte.PatientHealthInsuranceTable
import com.sunlightjetrans.kurasecon.medi.karte.Session
import java.math.BigDecimal
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList

private val SelfPayStandard.period get() = Period(validFrom, validTo)

/** 日本の公的な保険がない患者の、1 点の単価（BR-479） */
object SelfPayStandards {
    private val MAX = BigDecimal(1000)

    fun all(): List<SelfPayStandard> = SelfPayStandardTable.listAll().sortedByDescending { it.validFrom }

    fun save(id: Long?, input: SelfPayStandardInput): SelfPayStandard {
        serialize("self-pay-standard:${institutionId()}")
        val old = id?.let(SelfPayStandardTable::lock)
        val record = SelfPayStandard(id ?: 0, institutionId(), input.yenPerPoint, input.validFrom, input.validTo)
        val overlapping = all().filter { it.id != id && it.period.overlaps(record.period) }
        val used = if (old == null) emptyList() else CostEstimateTable.list { CostEstimateTable.selfPayStandardId eq old.id }
        validate {
            if (input.yenPerPoint.signum() <= 0 || input.yenPerPoint > MAX || input.yenPerPoint.stripTrailingZeros().scale() > 2) add("1 点の単価は、0 より大きく 1000 円以下で、1 銭の単位にしてください", "BR-479")
            check(record.period.isOrdered, "BR-479") { "終了日が開始日より前です" }
            overlapping.forEach { add("ほかの単価（${it.validFrom}～${it.validTo ?: ""}）と期間が重なります。前の単価に終了日を付けてください", "BR-479") }
            if (old != null && used.isNotEmpty()) {
                check(old.yenPerPoint.compareTo(record.yenPerPoint) == 0 && old.validFrom == record.validFrom, "BR-479") { "患者に伝えた見込みに使った単価です。変えられるのは終了日だけです。新しい単価は、別に登録してください" }
                val lastUsed = used.maxOf { it.presentedAt.toJstDate() }
                check(record.validTo == null || record.validTo >= lastUsed, "BR-479") { "$lastUsed の見込みに使っているので、終了日をそれより前にできません" }
            }
        }
        return if (old == null) SelfPayStandardTable.add(record) else SelfPayStandardTable.save(record)
    }

    fun remove(id: Long) {
        SelfPayStandardTable.lock(id)
        if (CostEstimateTable.exists { CostEstimateTable.selfPayStandardId eq id }) reject("患者に伝えた見込みに使った単価なので、消せません。終了日を付けてください", "BR-479")
        SelfPayStandardTable.remove(id)
    }
}

/**
 * 日本の公的な保険を使わない分を、自院の単価に直す（BR-480）。会計の点数はそのまま使い、1 点の額だけを変える（BR-482）。
 * 公的な保険には、医療保険のほか、労災、自賠責、公費を含める
 */
class SelfPayPrices(combinations: Collection<InsuranceCombination>) {
    private val standards by lazy { SelfPayStandards.all() }
    private val selfPay: Set<Long>

    init {
        val insurances = PatientHealthInsuranceTable.listByIds(combinations.mapNotNull { it.patientHealthInsuranceId }.toSet())
        val subsidized = InsuranceCombinationSubsidyTable.list { InsuranceCombinationSubsidyTable.insuranceCombinationId inList combinations.map { it.id } }.map { it.insuranceCombinationId }.toSet()
        selfPay = combinations.filter { combination ->
            val system = combination.patientHealthInsuranceId?.let(insurances::getValue)?.insuranceSystem
            combination.id !in subsidized && combination.patientAccidentInsuranceId == null && combination.patientTrafficAccidentId == null && (system == null || system == PatientHealthInsuranceInsuranceSystem.自費)
        }.map { it.id }.toSet()
    }

    fun isSelfPay(combinationId: Long) = combinationId in selfPay
    fun standardOn(date: LocalDate): SelfPayStandard? = standards.firstOrNull { date in it.period }
    fun requireOn(date: LocalDate): SelfPayStandard = standardOn(date) ?: reject("保険のない患者の単価を、設定で決めてください", "BR-479")

    /** 保険診療の分の額。端数は、窓口の額と同じ段階で、同じように処理する。単価がなければ、会計の額のまま */
    fun amountOf(combinationId: Long, points: Int, counted: BigDecimal, date: LocalDate): BigDecimal {
        val standard = if (isSelfPay(combinationId)) standardOn(date) else null
        return if (standard == null) counted else Calculators.roundToTen(BigDecimal(points) * standard.yenPerPoint)
    }

    companion object {
        /** 会計が初めに使う組合せ。まだ何も計算していないときに、保険の有無を調べる。なければ、保険はない */
        fun defaultOf(session: Session): InsuranceCombination? =
            InsuranceCombinations.defaultOf(InsuranceCombinations.usable(InsuranceCombinations.of(session.patientId), session.scheduledAt.toJstDate()))?.record

        fun defaultOf(stay: Hospitalization): InsuranceCombination? = Hospitalizations.insuranceOn(stay.id, maxOf(AppClock.today(), stay.admittedOn ?: LocalDate.MIN))

        fun of(combinationIds: Collection<Long>) = SelfPayPrices(InsuranceCombinationTable.listByIds(combinationIds).values)
    }
}
