package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.common.enqueue
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.eq

data class HealthInsuranceInput(
    val insuranceSystem: PatientHealthInsuranceInsuranceSystem,
    val insurerNumber: String,
    val symbol: String? = null,
    val number: String,
    val relationship: PatientHealthInsuranceRelationship,
    @GraphQLDescription("負担割合（割）。特別療養費は、いつも 10 割になる") val burdenRate: Int,
    val validFrom: LocalDate,
    val validTo: LocalDate? = null,
) {
    internal fun toRecord(id: Long, patientId: Long) = HealthInsurances.normalized(
        PatientHealthInsurance(id, patientId, insuranceSystem, insurerNumber, symbol, number, relationship, burdenRate, validFrom, validTo),
    )
}

data class AccidentInsuranceInput(
    val kind: PatientAccidentInsuranceKind,
    @GraphQLDescription("まだ届いていなければ空のままでよい（A1）") val laborInsuranceNumber: String? = null,
    val businessName: String? = null,
    val businessAddress: String? = null,
    val accidentType: PatientAccidentInsuranceAccidentType? = null,
    val injuredOn: LocalDate? = null,
    val laborOffice: String? = null,
    val memo: String? = null,
) {
    internal fun toRecord(id: Long, patientId: Long) = PatientAccidentInsurance(
        id, patientId, kind, laborInsuranceNumber, businessName, businessAddress, accidentType, injuredOn, laborOffice, memo,
    )
}

data class SavedHealthInsurance(
    val insurance: PatientHealthInsurance,
    @GraphQLDescription("保存はできたが、確認が必要なこと（A4）") val warnings: List<String>,
    @GraphQLDescription("レセプトに含めるか") val isClaimable: Boolean,
)

data class HealthInsuranceOnDate(
    val insurance: PatientHealthInsurance,
    @GraphQLDescription("その日の負担割合（割）。年齢で切り替わる（BR-037）") val burdenRate: Int,
)

data class PatientInsurances(
    val healthInsurances: List<SavedHealthInsurance>,
    val accidentInsurances: List<PatientAccidentInsurance>,
    @GraphQLDescription("その日に有効な医療保険") val current: HealthInsuranceOnDate?,
    val notices: List<String>,
)

class InsuranceQuery : Query {
    @GraphQLDescription("UC-019 BR-492：医療保険を登録するときの、負担割合（割）の初めの値。生年月日が分からなければ空。職員が直せる")
    fun defaultBurdenRate(patientId: Long, insuranceSystem: PatientHealthInsuranceInsuranceSystem, validFrom: LocalDate): Int? =
        HealthInsurances.defaultBurdenRate(insuranceSystem, PatientTable.get(patientId).birthDate, validFrom)

    @GraphQLDescription("UC-019：患者の保険。日を省けば今日の内容と通知を返す")
    fun patientInsurances(patientId: Long, on: LocalDate? = null): PatientInsurances {
        val patient = PatientTable.get(patientId)
        val date = on ?: AppClock.today()
        val insurances = HealthInsurances.of(patientId)
        return PatientInsurances(
            insurances.map(::saved), PatientAccidentInsuranceTable.list { PatientAccidentInsuranceTable.patientId eq patientId },
            insurances.firstOrNull { date in it.period }?.let { HealthInsuranceOnDate(it, HealthInsurances.burdenRateOn(it, patient.birthDate, date)) },
            listOfNotNull(HealthInsurances.elderlyNotice(patient, insurances, date)),
        )
    }

    @GraphQLDescription("UC-019：その日（省けば今日）の会計で選べる保険組合せ")
    fun insuranceCombinations(patientId: Long, on: LocalDate? = null): List<InsuranceCombination> {
        PatientTable.get(patientId)
        val date = on ?: AppClock.today()
        return InsuranceCombinations.usable(InsuranceCombinations.of(patientId), date).map { it.record }
    }
}

private fun saved(insurance: PatientHealthInsurance) =
    SavedHealthInsurance(insurance, HealthInsurances.warnings(insurance), HealthInsurances.isClaimable(insurance.insuranceSystem))

object InsuranceChanges {
    /** 会計で選べる組合せをそろえ、作成済みの請求に関わることを知らせる */
    fun changed(patientId: Long) {
        InsuranceCombinations.sync(patientId)
        enqueue(Topic.患者の負担の変更, patientId)
        enqueue(Topic.患者の保険の変更, patientId)
    }

    /** 古い保険を、新しい保険の開始前日で終える。同じ日か後に始まる保険は、登録の誤りとして新しい内容に直す */
    fun replace(new: PatientHealthInsurance): PatientHealthInsurance {
        val (started, later) = HealthInsurances.of(new.patientId).filter { it.period.overlaps(new.period) }.partition { it.validFrom < new.validFrom }
        started.forEach { PatientHealthInsuranceTable.save(it.copy(validTo = new.validFrom.minusDays(1))) }
        if (later.size > 1) reject("取得した期間に、登録済みの保険が 2 件以上あります。先に保険を整理してください")
        val corrected = later.singleOrNull()
        val record = HealthInsurances.normalized(new.copy(id = corrected?.id ?: 0))
        HealthInsurances.check(record)
        return (if (corrected == null) PatientHealthInsuranceTable.add(record) else PatientHealthInsuranceTable.save(record)).also { changed(new.patientId) }
    }
}

class InsuranceMutation : Mutation {
    private fun changed(patientId: Long) = InsuranceChanges.changed(patientId)

    @GraphQLDescription("UC-019：医療保険を登録し、会計で選べる組合せを作る")
    fun registerHealthInsurance(patientId: Long, input: HealthInsuranceInput): SavedHealthInsurance {
        PatientTable.lock(patientId)
        val record = input.toRecord(0, patientId)
        HealthInsurances.check(record)
        return saved(PatientHealthInsuranceTable.add(record)).also { changed(patientId) }
    }

    @GraphQLDescription("UC-019：登録した医療保険の誤りを直す")
    fun updateHealthInsurance(id: Long, input: HealthInsuranceInput): SavedHealthInsurance {
        val old = PatientHealthInsuranceTable.lock(id)
        val record = input.toRecord(id, old.patientId)
        HealthInsurances.check(record)
        return saved(PatientHealthInsuranceTable.save(record)).also { changed(old.patientId) }
    }

    @GraphQLDescription("UC-019 BR-037：負担割合を、適用日から手動で変える。それより前の会計は古い割合のまま")
    fun changeBurdenRate(id: Long, effectiveFrom: LocalDate, burdenRate: Int): SavedHealthInsurance {
        val old = PatientHealthInsuranceTable.lock(id)
        if (effectiveFrom <= old.validFrom || (old.validTo != null && effectiveFrom > old.validTo)) reject("適用日は、保険の期間の中で、開始日より後にしてください")
        PatientHealthInsuranceTable.save(old.copy(validTo = effectiveFrom.minusDays(1)))
        val new = HealthInsurances.normalized(old.copy(id = 0, burdenRate = burdenRate, validFrom = effectiveFrom))
        HealthInsurances.check(new)
        return saved(PatientHealthInsuranceTable.add(new)).also { changed(old.patientId) }
    }

    @GraphQLDescription("UC-019：労災保険を登録する。番号は後で補える（A1）")
    fun registerAccidentInsurance(patientId: Long, input: AccidentInsuranceInput): PatientAccidentInsurance {
        PatientTable.lock(patientId)
        check(input)
        return PatientAccidentInsuranceTable.add(input.toRecord(0, patientId)).also { changed(patientId) }
    }

    @GraphQLDescription("UC-019 A1：労災保険の番号などを補う")
    fun updateAccidentInsurance(id: Long, input: AccidentInsuranceInput): PatientAccidentInsurance {
        val old = PatientAccidentInsuranceTable.lock(id)
        check(input)
        return PatientAccidentInsuranceTable.save(input.toRecord(id, old.patientId)).also { changed(old.patientId) }
    }

    @GraphQLDescription("UC-019 A1：労災ではなかったので、健康保険に戻す。会計で使っていれば消せない")
    fun removeAccidentInsurance(id: Long): Boolean {
        PatientAccidentInsuranceTable.lock(id)
        InsuranceCombinationTable.list { InsuranceCombinationTable.patientAccidentInsuranceId eq id }.forEach { InsuranceCombinationTable.remove(it.id) }
        PatientAccidentInsuranceTable.remove(id)
        return true
    }

    private fun check(input: AccidentInsuranceInput) = validate {
        check(input.laborInsuranceNumber == null || Regex("[0-9]{1,14}").matches(input.laborInsuranceNumber)) { "労働保険番号は 14 桁までの数字にしてください" }
        check(input.injuredOn == null || input.injuredOn <= AppClock.today()) { "負傷の日が未来の日付です" }
    }
}
