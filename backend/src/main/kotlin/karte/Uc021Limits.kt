package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.common.enqueue
import com.sunlightjetrans.kurasecon.medi.common.notFound
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.HealthInsurances.checkPeriod
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.eq

data class CeilingAmountInput(
    val incomeCategory: PatientCeilingAmountApplicationIncomeCategory,
    @GraphQLDescription("多数回該当。該当した月から別の 1 件として登録する（BR-045）") val isMultipleApplicable: Boolean = false,
    @GraphQLDescription("長期入院該当") val isLongTerm: Boolean = false,
    @GraphQLDescription("直近 12 か月に上限に達した回数。保険者が変わったら最初から数える") val highCostCount: Int? = null,
    val validFrom: LocalDate,
    val validTo: LocalDate? = null,
)

data class BurdenExemptionInput(val kind: PatientBurdenExemptionKind, val validFrom: LocalDate, val validTo: LocalDate? = null)

data class CareInsuranceInput(
    val careLevel: String,
    val certificationStatus: PatientCareInsuranceCertificationStatus,
    val validFrom: LocalDate? = null,
    val validTo: LocalDate? = null,
)

data class PatientLimits(
    val ceilingAmounts: List<PatientCeilingAmountApplication>,
    val burdenExemptions: List<PatientBurdenExemption>,
    val careInsurances: List<PatientCareInsurance>,
    @GraphQLDescription("その日に有効な限度額認定") val currentCeilingAmount: PatientCeilingAmountApplication?,
    @GraphQLDescription("その日の自己負担を 0 円として計算するか（BR-046）") val isBurdenZero: Boolean,
    @GraphQLDescription("その日の要介護認定の有無。40 歳以上で登録がなければ「不明」、40 歳未満なら空") val careCertification: PatientCareInsuranceCertificationStatus?,
)

object PatientLimitRules {
    fun ceilingsOf(patientId: Long) = PatientCeilingAmountApplicationTable.list { PatientCeilingAmountApplicationTable.patientId eq patientId }
    fun ceilingOn(patientId: Long, date: LocalDate) = ceilingOn(ceilingsOf(patientId), date)
    fun ceilingOn(applications: List<PatientCeilingAmountApplication>, date: LocalDate) = applications.firstOrNull { date in Period(it.validFrom, it.validTo) }

    fun exemptionsOf(patientId: Long) = PatientBurdenExemptionTable.list { PatientBurdenExemptionTable.patientId eq patientId }

    /** BR-046：免除と支払猶予だけを 0 円とする。減額は自動では計算しない */
    fun isBurdenZeroOn(patientId: Long, date: LocalDate) = isBurdenZeroOn(exemptionsOf(patientId), date)
    fun isBurdenZeroOn(exemptions: List<PatientBurdenExemption>, date: LocalDate) =
        exemptions.any { it.kind != PatientBurdenExemptionKind.減額 && date in Period(it.validFrom, it.validTo) }

    fun careOf(patientId: Long) = PatientCareInsuranceTable.list { PatientCareInsuranceTable.patientId eq patientId }

    fun careCertificationOn(patient: Patient, date: LocalDate): PatientCareInsuranceCertificationStatus? =
        careOf(patient.id).firstOrNull { date in Period(it.validFrom, it.validTo) }?.certificationStatus
            ?: PatientCareInsuranceCertificationStatus.不明.takeIf { patient.birthDate != null && Ages.yearsOn(patient.birthDate, date) >= 40 }

    /** この日から、70 歳以上の低所得Ⅱにも多数回該当がある */
    val LOW_INCOME_MULTIPLE_FROM: LocalDate = LocalDate.of(2026, 8, 1)
}

class PatientLimitQuery : Query {
    @GraphQLDescription("UC-021：患者の限度額、減免、介護保険。日を省けば今日の内容を返す")
    fun patientLimits(patientId: Long, on: LocalDate? = null): PatientLimits {
        val patient = PatientTable.get(patientId)
        val date = on ?: AppClock.today()
        return PatientLimits(
            PatientLimitRules.ceilingsOf(patientId), PatientLimitRules.exemptionsOf(patientId), PatientLimitRules.careOf(patientId),
            PatientLimitRules.ceilingOn(patientId, date), PatientLimitRules.isBurdenZeroOn(patientId, date), PatientLimitRules.careCertificationOn(patient, date),
        )
    }
}

class PatientLimitMutation : Mutation {
    @GraphQLDescription("UC-021：限度額適用認定を登録する。id を渡すと、その 1 件を直す")
    fun saveCeilingAmount(patientId: Long, input: CeilingAmountInput, id: Long? = null): PatientCeilingAmountApplication {
        val record = PatientCeilingAmountApplication(
            id ?: 0, patientId, input.incomeCategory, input.isMultipleApplicable, input.isLongTerm, input.highCostCount, input.validFrom, input.validTo,
        )
        return save(patientId, id, PatientCeilingAmountApplicationTable, record, { it.patientId }) {
            check(input.highCostCount == null || input.highCostCount in 0..12) { "上限に達した回数は 0～12 にしてください" }
            check(
                !input.isMultipleApplicable || input.incomeCategory != PatientCeilingAmountApplicationIncomeCategory.`住民税非課税Ⅱ` ||
                    input.validFrom >= PatientLimitRules.LOW_INCOME_MULTIPLE_FROM,
                "BR-045",
            ) { "住民税非課税Ⅱの多数回該当は、2026-08-01 から登録できます" }
            val others = PatientLimitRules.ceilingsOf(patientId).filter { it.id != record.id }
            checkPeriod(Period(input.validFrom, input.validTo), others.map { Period(it.validFrom, it.validTo) }, "限度額認定")
        }
    }

    @GraphQLDescription("UC-021：自己負担の減額、免除、支払猶予を登録する。id を渡すと、その 1 件を直す")
    fun saveBurdenExemption(patientId: Long, input: BurdenExemptionInput, id: Long? = null): PatientBurdenExemption {
        val record = PatientBurdenExemption(id ?: 0, patientId, input.kind, input.validFrom, input.validTo)
        return save(patientId, id, PatientBurdenExemptionTable, record, { it.patientId }) {
            val others = PatientLimitRules.exemptionsOf(patientId).filter { it.id != record.id }
            checkPeriod(Period(input.validFrom, input.validTo), others.map { Period(it.validFrom, it.validTo) }, "減免")
        }
    }

    @GraphQLDescription("UC-021 BR-047：介護保険の認定を登録する。請求には使わない。id を渡すと、その 1 件を直す")
    fun saveCareInsurance(patientId: Long, input: CareInsuranceInput, id: Long? = null): PatientCareInsurance {
        val record = PatientCareInsurance(id ?: 0, patientId, input.careLevel, input.certificationStatus, input.validFrom, input.validTo)
        return save(patientId, id, PatientCareInsuranceTable, record, { it.patientId }) {
            check(input.careLevel.isNotBlank()) { "要介護度を入力してください" }
            val others = PatientLimitRules.careOf(patientId).filter { it.id != record.id }
            checkPeriod(Period(input.validFrom, input.validTo), others.map { Period(it.validFrom, it.validTo) }, "介護保険")
        }
    }

    private fun <R : Any> save(
        patientId: Long,
        id: Long?,
        table: RecordTable<R>,
        record: R,
        patientOf: (R) -> Long,
        check: Problems.() -> Unit,
    ): R {
        PatientTable.lock(patientId)
        if (id != null && patientOf(table.lock(id)) != patientId) notFound(table.recordLabel)
        validate(check)
        enqueue(Topic.患者の負担の変更, patientId)
        return if (id == null) table.add(record) else table.save(record)
    }
}
