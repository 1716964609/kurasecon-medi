package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNull

val PatientHealthInsurance.period get() = Period(validFrom, validTo)
val PatientPublicSubsidy.period get() = Period(validFrom, validTo)

/** BR-039：末尾の桁は、その前の各桁に右から 2 と 1 を交互に掛け、各位の数を足し合わせて求める */
object CheckDigit {
    fun of(body: String): Int {
        val sum = body.reversed().mapIndexed { i, c -> (c.digitToInt() * if (i % 2 == 0) 2 else 1).let { it / 10 + it % 10 } }.sum()
        return (10 - sum % 10) % 10
    }

    fun isValid(number: String) = number.length >= 2 && number.all { it in '0'..'9' } && of(number.dropLast(1)) == number.last().digitToInt()

    /** 誤りがあっても保存はできるので、理由だけを返す */
    fun warning(label: String, number: String, vararg lengths: Int): String? = when {
        number.length !in lengths || !number.all { it in '0'..'9' } -> "${label}は ${lengths.joinToString("桁または ")}桁の数字にしてください"
        !isValid(number) -> "${label}の検証番号が合いません"
        else -> null
    }
}

object HealthInsurances {
    private val SPECIAL = setOf(PatientHealthInsuranceInsuranceSystem.`国保（特別療養費）`, PatientHealthInsuranceInsuranceSystem.`後期高齢者（特別療養費）`)
    private val ELDERLY = setOf(PatientHealthInsuranceInsuranceSystem.後期高齢者, PatientHealthInsuranceInsuranceSystem.`後期高齢者（特別療養費）`)
    private val WITH_AGE_RULE = setOf(
        PatientHealthInsuranceInsuranceSystem.協会, PatientHealthInsuranceInsuranceSystem.組合, PatientHealthInsuranceInsuranceSystem.共済,
        PatientHealthInsuranceInsuranceSystem.国保,
    )
    private val WITHOUT_INSURER = setOf(PatientHealthInsuranceInsuranceSystem.公害, PatientHealthInsuranceInsuranceSystem.自費)

    fun of(patientId: Long): List<PatientHealthInsurance> =
        PatientHealthInsuranceTable.list { PatientHealthInsuranceTable.patientId eq patientId }.sortedBy { it.validFrom }

    fun isSpecialCare(system: PatientHealthInsuranceInsuranceSystem) = system in SPECIAL

    /** 特別療養費と自費は、レセプトに含めない（UC-019 A2） */
    fun isClaimable(system: PatientHealthInsuranceInsuranceSystem) = system !in SPECIAL && system != PatientHealthInsuranceInsuranceSystem.自費

    /** 保存はできるが、確認が必要なこと（A4） */
    fun warnings(insurance: PatientHealthInsurance): List<String> =
        if (insurance.insuranceSystem in WITHOUT_INSURER || UnverifiedClaims.isUnknown(insurance)) emptyList() else listOfNotNull(CheckDigit.warning("保険者番号", insurance.insurerNumber, 6, 8))

    /** 特別療養費は 10 割で計算する（A2） */
    fun normalized(insurance: PatientHealthInsurance) = if (isSpecialCare(insurance.insuranceSystem)) insurance.copy(burdenRate = 10) else insurance

    fun check(insurance: PatientHealthInsurance) = validate {
        check(insurance.number.isNotBlank()) { "番号を入力してください" }
        check(insurance.insurerNumber.isNotBlank() || insurance.insuranceSystem in WITHOUT_INSURER) { "保険者番号を入力してください" }
        check(insurance.burdenRate in setOf(0, 1, 2, 3, 10)) { "負担割合は 0、1、2、3、10 割のどれかにしてください" }
        checkPeriod(insurance.period, of(insurance.patientId).filter { it.id != insurance.id }.map { it.period }, "保険")
    }

    fun Problems.checkPeriod(period: Period, others: List<Period>, label: String) {
        check(period.isOrdered) { "終了日が開始日より前です" }
        others.filter { it.overlaps(period) }.forEach { add("ほかの$label（${it.from}～${it.to ?: ""}）と期間が重なります") }
    }

    /** 登録の画面で初めに選ばれる負担割合（割）。職員が直せる。年齢の区切りは [burdenRateOn] と同じ。生年月日がなければ決められない（BR-492） */
    fun defaultBurdenRate(system: PatientHealthInsuranceInsuranceSystem, birthDate: LocalDate?, validFrom: LocalDate): Int? = when {
        isSpecialCare(system) -> 10
        system in ELDERLY -> 1
        birthDate == null -> null
        validFrom < startOfNextMonth(Ages.dateOfTurning(birthDate, CHILD_AGE)) || validFrom >= startOfNextMonth(Ages.dateOfTurning(birthDate, OLD_AGE)) -> 2
        else -> 3
    }

    private const val CHILD_AGE = 6
    private const val OLD_AGE = 70

    private fun startOfNextMonth(date: LocalDate) = date.withDayOfMonth(1).plusMonths(1)

    /**
     * BR-037：年齢による自動の切り替え。切り替わる前に登録した保険だけを切り替えるので、
     * 所得の高い 70 歳以上の人は、切り替わる日から 3 割の保険を登録すれば 3 割のままになる。
     */
    fun burdenRateOn(insurance: PatientHealthInsurance, birthDate: LocalDate?, date: LocalDate): Int {
        if (birthDate == null || insurance.insuranceSystem !in WITH_AGE_RULE) return insurance.burdenRate
        var rate = insurance.burdenRate
        for ((age, before, after) in listOf(Triple(CHILD_AGE, 2, 3), Triple(OLD_AGE, 3, 2))) {
            val switchedOn = startOfNextMonth(Ages.dateOfTurning(birthDate, age))
            if (rate == before && insurance.validFrom < switchedOn && date >= switchedOn) rate = after
        }
        return rate
    }

    /** BR-038：75 歳になっても後期高齢者の保険に変わっていないとき */
    fun elderlyNotice(patient: Patient, insurances: List<PatientHealthInsurance>, date: LocalDate): String? {
        val birthDate = patient.birthDate ?: return null
        if (Ages.yearsOn(birthDate, date) < 75) return null
        val current = insurances.firstOrNull { date in it.period } ?: return null
        return if (current.insuranceSystem in ELDERLY) null else "75 歳以上だが、後期高齢者の保険に変わっていません"
    }
}

/** 会計で使う保険と公費の組合せ。部品が増えるたびに、足りない組合せだけを作る。使った組合せは消さない */
object InsuranceCombinations {
    private const val MAX_SUBSIDIES = 4
    const val PUBLIC_ASSISTANCE_LAW = "12"

    data class Combination(val record: InsuranceCombination, val subsidyIds: List<Long>)

    fun subsidyIdsOf(combinationId: Long): List<Long> =
        InsuranceCombinationSubsidyTable.list { InsuranceCombinationSubsidyTable.insuranceCombinationId eq combinationId }
            .sortedBy { it.priority }.map { it.patientPublicSubsidyId }


    fun of(patientId: Long): List<Combination> {
        val records = InsuranceCombinationTable.list { InsuranceCombinationTable.patientId eq patientId }
        val subsidies = InsuranceCombinationSubsidyTable.list { InsuranceCombinationSubsidyTable.insuranceCombinationId inList records.map { it.id } }
            .sortedBy { it.priority }.groupBy({ it.insuranceCombinationId }, { it.patientPublicSubsidyId })
        return records.map { Combination(it, subsidies[it.id].orEmpty()) }
    }

    /** 組合せの部品が、すべてその日に有効なもの */
    fun usable(combinations: List<Combination>, date: LocalDate): List<Combination> {
        val insurances = PatientHealthInsuranceTable.listByIds(combinations.mapNotNull { it.record.patientHealthInsuranceId })
        val subsidies = PatientPublicSubsidyTable.listByIds(combinations.flatMap { it.subsidyIds })
        val routes = TrafficAccidents.routesOf(combinations.mapNotNull { it.record.patientTrafficAccidentId }.toSet())
        return combinations.filter { combination ->
            // 事故を含む組合せは、その組合せを使う支払方法の期間にだけ選べる（BR-316）
            combination.record.patientTrafficAccidentId.let { it == null || routes[it].orEmpty().any { route -> route.insuranceCombinationId == combination.record.id && date in route.period } } &&
            combination.record.patientHealthInsuranceId.let { it == null || date in insurances.getValue(it).period } &&
                combination.subsidyIds.all { date in subsidies.getValue(it).period }
        }
    }

    /** 会計の初期値：公費を含まない医療保険、公費を含むもの、自費の順に選ぶ */
    fun defaultOf(usable: List<Combination>): Combination? =
        usable.firstOrNull { it.record.patientHealthInsuranceId != null && it.record.patientTrafficAccidentId == null && it.subsidyIds.isEmpty() } ?: usable.firstOrNull { it.subsidyIds.isNotEmpty() }
            ?: usable.firstOrNull { it.record.isWithoutInsurance }

    fun requireUsable(combinationId: Long, patientId: Long, date: LocalDate): InsuranceCombination {
        val record = InsuranceCombinationTable.get(combinationId)
        if (record.patientId != patientId) reject("ほかの患者の保険組合せです")
        if (usable(listOf(Combination(record, subsidyIdsOf(record.id))), date).isEmpty()) reject("保険組合せ「${record.name}」は、$date には使えません")
        return record
    }

    /** 適用の順序：国の制度を法別番号の順に、次に都道府県、最後に市区町村 */
    fun inOrder(subsidies: List<PatientPublicSubsidy>): List<PatientPublicSubsidy> {
        val masters = PublicSubsidyTable.listByIds(subsidies.map { it.publicSubsidyId })
        return subsidies.sortedWith(
            compareBy({ masters.getValue(it.publicSubsidyId).regionCode?.length ?: 0 }, { masters.getValue(it.publicSubsidyId).lawNumber ?: "99" }, { it.id }),
        )
    }

    fun sync(patientId: Long) {
        val existing = of(patientId).filter { it.record.patientTrafficAccidentId == null }.map { Triple(it.record.patientHealthInsuranceId, it.record.patientAccidentInsuranceId, it.subsidyIds) }.toMutableSet()
        val insurances = HealthInsurances.of(patientId)
        val accidents = PatientAccidentInsuranceTable.list { PatientAccidentInsuranceTable.patientId eq patientId }
        val subsidies = PatientPublicSubsidyTable.list { PatientPublicSubsidyTable.patientId eq patientId }
        val names = PublicSubsidyTable.listByIds(subsidies.map { it.publicSubsidyId })

        fun create(insurance: PatientHealthInsurance?, accident: PatientAccidentInsurance?, chosen: List<PatientPublicSubsidy>) {
            val ordered = inOrder(chosen).take(MAX_SUBSIDIES)
            if (!existing.add(Triple(insurance?.id, accident?.id, ordered.map { it.id }))) return
            val parts = listOfNotNull(insurance?.insuranceSystem?.name, accident?.let { "労災" }) + ordered.map { names.getValue(it.publicSubsidyId).name }
            val name = parts.joinToString(" + ").ifEmpty { SELF_PAY }.take(200)
            val record = InsuranceCombinationTable.add(InsuranceCombination(0, patientId, insurance?.id, accident?.id, name))
            ordered.forEachIndexed { i, s -> InsuranceCombinationSubsidyTable.add(InsuranceCombinationSubsidy(0, record.id, s.id, i + 1)) }
        }

        create(null, null, emptyList())
        for (insurance in insurances) {
            create(insurance, null, emptyList())
            val together = subsidies.filter { it.period.overlaps(insurance.period) }
            together.forEach { create(insurance, null, listOf(it)) }
            if (together.size > 1) create(insurance, null, together)
        }
        accidents.forEach { create(null, it, emptyList()) }
        // 生活保護は、医療保険がなくても使える
        subsidies.filter { names.getValue(it.publicSubsidyId).lawNumber == PUBLIC_ASSISTANCE_LAW }.forEach { create(null, null, listOf(it)) }
    }

    const val SELF_PAY = "自費"
}

/** 資格を確認できていない印（UC-018） */
object UnverifiedQualifications {
    fun openOf(patientId: Long): List<QualificationDeclaration> = QualificationDeclarationTable.list {
        (QualificationDeclarationTable.patientId eq patientId) and QualificationDeclarationTable.resolvedAt.isNull()
    }

    fun resolve(patientId: Long) = openOf(patientId).forEach { QualificationDeclarationTable.save(it.copy(resolvedAt = AppClock.now())) }
}

fun recordConfirmation(patientId: Long, kind: InsuranceConfirmationTargetKind, method: InsuranceConfirmationMethod): InsuranceConfirmation =
    InsuranceConfirmationTable.add(InsuranceConfirmation(0, patientId, kind, AppClock.now(), actor().staffId, method))
