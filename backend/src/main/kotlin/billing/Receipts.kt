package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import com.sunlightjetrans.kurasecon.medi.common.serialize
import com.sunlightjetrans.kurasecon.medi.karte.HealthInsurances
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombination
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationSubsidyTable
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationTable
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientDisease
import com.sunlightjetrans.kurasecon.medi.karte.PatientHealthInsurance
import com.sunlightjetrans.kurasecon.medi.karte.PatientHealthInsuranceInsuranceSystem
import com.sunlightjetrans.kurasecon.medi.karte.PatientHealthInsuranceTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.TrafficAccidents
import com.sunlightjetrans.kurasecon.medi.karte.period
import java.time.LocalDate
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.LongColumnType
import org.jetbrains.exposed.v1.core.VarCharColumnType
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager

/** 1 日の、一つの保険組合せの点数 */
class LedgerDay(val patientId: Long, val combinationId: Long, val scope: ReceiptScope, val date: LocalDate, val points: Long, val countsAsDay: Boolean)

/** 1 か月の点数を、患者、保険組合せ、入外、日ごとに集める。会計で計算した点数を足すだけで、計算し直さない（NFR-006） */
object ReceiptLedger {
    fun of(month: YearMonth, patientId: Long? = null): List<LedgerDay> = outpatient(month, patientId) + inpatient(month, patientId)

    private val TEXT = VarCharColumnType()
    private fun patientCondition(column: String, patientId: Long?) = if (patientId == null) "" else " AND $column = ?"
    private fun patientArgument(patientId: Long?) = listOfNotNull(patientId?.let { LongColumnType() to it })

    private fun outpatient(month: YearMonth, patientId: Long?): List<LedgerDay> = TransactionManager.current().exec(
        """
        SELECT s.patient_id, u.insurance_combination_id, CAST(s.scheduled_at AT TIME ZONE 'Asia/Tokyo' AS date) AS day, sum(u.points::bigint * u.times),
            bool_or(s.counts_as_visit_day AND EXISTS (SELECT 1 FROM calculation_item i WHERE i.calculation_unit_id = u.id AND i.comment_master_id IS NULL))
        FROM session s JOIN session_accounting a ON a.session_id = s.id JOIN calculation_unit u ON u.session_accounting_id = a.id
        WHERE s.scheduled_at >= CAST(? AS timestamp) AT TIME ZONE 'Asia/Tokyo' AND s.scheduled_at < CAST(? AS timestamp) AT TIME ZONE 'Asia/Tokyo'
            AND u.category_code <> '自費' AND u.claim_type <> '算定しない'${patientCondition("s.patient_id", patientId)}
        GROUP BY 1, 2, 3
        """.trimIndent(),
        listOf(TEXT to month.atDay(1).toString(), TEXT to month.plusMonths(1).atDay(1).toString()) + patientArgument(patientId),
    ) { rs ->
        buildList { while (rs.next()) add(LedgerDay(rs.getLong(1), rs.getLong(2), ReceiptScope.外来, rs.getObject(3, LocalDate::class.java), rs.getLong(4), rs.getBoolean(5))) }
    }.orEmpty()

    /** 食事は点数ではないので、日数だけに使う */
    private fun inpatient(month: YearMonth, patientId: Long?): List<LedgerDay> = TransactionManager.current().exec(
        """
        SELECT h.patient_id, u.insurance_combination_id, d.service_date, sum(CASE WHEN u.category_code = '97' THEN 0 ELSE u.points::bigint * d.count END)
        FROM cost_calendar c JOIN hospitalization h ON h.id = c.hospitalization_id JOIN calculation_unit u ON u.cost_calendar_id = c.id JOIN calculation_daily_count d ON d.calculation_unit_id = u.id
        WHERE c.year_month = ? AND u.category_code <> '自費' AND u.claim_type <> '算定しない'${patientCondition("h.patient_id", patientId)}
        GROUP BY 1, 2, 3
        """.trimIndent(),
        listOf(TEXT to month.toString()) + patientArgument(patientId),
    ) { rs ->
        buildList { while (rs.next()) add(LedgerDay(rs.getLong(1), rs.getLong(2), ReceiptScope.入院, rs.getObject(3, LocalDate::class.java), rs.getLong(4), true)) }
    }.orEmpty() + bundled(month, patientId)

    /** DPC の包括の点数。その月の最後の日の保険で請求する */
    fun bundled(month: YearMonth, patientId: Long?): List<LedgerDay> {
        val calendars = CostCalendarTable.list { CostCalendarTable.yearMonth eq month.toString() }
        val stays = HospitalizationTable.list { HospitalizationTable.id inList calendars.map { it.hospitalizationId } }.filter { patientId == null || it.patientId == patientId }.associateBy { it.id }
        val points = DpcCodings.pointsIn(stays.keys, month.toString()).filterValues { it != 0 }
        val insurances = Hospitalizations.insurancesOf(points.keys)
        val liability = AccidentAccountings.liabilityOf(insurances.values.flatten().map { it.insuranceCombinationId })
        return points.mapNotNull { (id, amount) ->
            val stay = stays.getValue(id)
            val date = listOfNotNull(stay.dischargedOn, month.atEndOfMonth()).min()
            DpcCodings.insuranceFor(insurances[id].orEmpty(), liability, date)?.let { LedgerDay(stay.patientId, it, ReceiptScope.入院, date, amount.toLong(), false) }
        }
    }
}

/** レセプトを分ける単位。同じ医療保険なら、公費が違っても一つにまとめる */
data class ClaimKey(
    val patientId: Long, val healthInsuranceId: Long?, val accidentInsuranceId: Long?,
    /** 事故だけの組合せ。医療保険か労災があれば、そのレセプトに入れるので空（BR-365） */
    val trafficAccidentId: Long? = null,
) {
    companion object {
        fun of(combination: InsuranceCombination) = with(combination) {
            ClaimKey(patientId, patientHealthInsuranceId, patientAccidentInsuranceId, patientTrafficAccidentId.takeIf { patientHealthInsuranceId == null && patientAccidentInsuranceId == null })
        }
    }
}

/** 保険組合せと、それを請求するレセプトの対応 */
class ClaimGroups(combinationIds: Collection<Long>) {
    val combinations: Map<Long, InsuranceCombination> = InsuranceCombinationTable.listByIds(combinationIds.toSet())

    /** 公費の資格。適用の順 */
    val subsidyIds: Map<Long, List<Long>> = InsuranceCombinationSubsidyTable.list { InsuranceCombinationSubsidyTable.insuranceCombinationId inList combinations.keys }
        .sortedBy { it.priority }.groupBy({ it.insuranceCombinationId }, { it.patientPublicSubsidyId })
    val insurances: Map<Long, PatientHealthInsurance> = PatientHealthInsuranceTable.listByIds(combinations.values.mapNotNull { it.patientHealthInsuranceId })

    fun keyOf(combinationId: Long): ClaimKey = ClaimKey.of(combinations.getValue(combinationId))

    /** BR-201、BR-211：病名や摘要に選んだ保険が、[key] のレセプトのものか。選んでいなければ、労災のほかのすべてに載せる */
    fun isFor(chosen: Long?, key: ClaimKey): Boolean = if (chosen == null) key.accidentInsuranceId == null else keyOf(chosen) == key

    /** BR-367：事故による病名は、診療した期間に、その事故を含む組合せで請求するレセプトのすべてに載せる */
    fun isFor(disease: PatientDisease, key: ClaimKey, receipt: Receipt, accidents: AccidentClaimKeys): Boolean =
        if (disease.patientTrafficAccidentId == null) isFor(disease.insuranceCombinationId, key) else accidents.isClaimedBy(disease.patientTrafficAccidentId, key, receipt.periodStart, receipt.periodEnd)

    /** 自費と特別療養費は、レセプトにしない（UC-019 A2） */
    fun isClaimed(combinationId: Long): Boolean {
        val combination = combinations.getValue(combinationId)
        val system = combination.patientHealthInsuranceId?.let { insurances.getValue(it).insuranceSystem }
        return if (system != null) HealthInsurances.isClaimable(system) else combination.patientAccidentInsuranceId != null || subsidyIds[combinationId] != null
    }

    /** 提出先。公害の医療には、UKE の提出先がない */
    fun payerOf(combinationId: Long): UkeFilePayer? {
        val combination = combinations.getValue(combinationId)
        if (combination.patientAccidentInsuranceId != null) return UkeFilePayer.労災
        return when (combination.patientHealthInsuranceId?.let { insurances.getValue(it).insuranceSystem }) {
            null, PatientHealthInsuranceInsuranceSystem.協会, PatientHealthInsuranceInsuranceSystem.組合, PatientHealthInsuranceInsuranceSystem.共済 -> UkeFilePayer.社会保険
            PatientHealthInsuranceInsuranceSystem.国保, PatientHealthInsuranceInsuranceSystem.後期高齢者 -> UkeFilePayer.国民健康保険
            else -> null
        }
    }

    /** レセプトを代表する組合せ。公費の最も多いもの */
    fun representativeOf(combinationIds: Collection<Long>): Long = combinationIds.distinct().sortedWith(compareBy({ -(subsidyIds[it]?.size ?: 0) }, { it })).first()
}

/** 病名にひも付いた事故を、どのレセプトで請求するか。支払方法の期間ごとに決まる */
class AccidentClaimKeys(diseases: Collection<PatientDisease>) {
    private val routes = TrafficAccidents.routesOf(diseases.mapNotNull { it.patientTrafficAccidentId }.toSet())
    private val keys = InsuranceCombinationTable.listByIds(routes.values.flatten().map { it.insuranceCombinationId }.toSet()).mapValues { ClaimKey.of(it.value) }

    fun isClaimedBy(accidentId: Long, key: ClaimKey, from: LocalDate, to: LocalDate) = routes[accidentId].orEmpty().any { it.period.overlaps(Period(from, to)) && keys[it.insuranceCombinationId] == key }
}

@GraphQLDescription("レセプト一覧の 1 行（UC-068 手順 2）")
data class ReceiptView(
    val receipt: Receipt, val patient: Patient, val insuranceName: String,
    @GraphQLDescription("提出先。公害の医療では空") val payer: UkeFilePayer?,
    @GraphQLDescription("実際に請求する月。決めていなければ、診療月の翌月") val claimMonth: String,
    @GraphQLDescription("特記事項。自動で付けたものを含む（BR-198）") val specialNotes: List<String>,
    @GraphQLDescription("誤りの可能性があるもの（手順 6）") val problems: List<ReceiptProblem>,
)

data class PatientProblem(val patient: Patient, val problem: ReceiptProblem)

data class ReceiptList(
    val claimMonth: String, val receipts: List<ReceiptView>,
    @GraphQLDescription("まだレセプトになっていない受診と入院の問題") val otherProblems: List<PatientProblem>,
)

object Receipts {
    fun claimMonthOf(receipt: Receipt): YearMonth = receipt.claimMonth?.let(YearMonth::parse) ?: YearMonth.parse(receipt.treatmentMonth).plusMonths(1)

    private class Draft(val key: ClaimKey, val scope: ReceiptScope, val period: ClosedRange<LocalDate>, val combinationId: Long, val days: Int, val points: Int)

    /** 会計の内容から、診療月のレセプトを作り直す。保留の状態と、請求する月は変えない */
    fun sync(month: YearMonth, patientId: Long? = null) {
        serialize("receipts:$month")
        val days = ReceiptLedger.of(month, patientId)
        val existing = ReceiptTable.list { (ReceiptTable.treatmentMonth eq month.toString()).let { if (patientId == null) it else it and (ReceiptTable.patientId eq patientId) } }
        val groups = ClaimGroups(days.map { it.combinationId } + existing.map { it.insuranceCombinationId })
        // 提出したファイルに入れたものは、返戻か取下げまで変えない（UC-069）
        val submitted = submittedOf(existing)
        val fixed = submitted.groupBy { groups.keyOf(it.insuranceCombinationId) to it.scope }
        val drafts = draftsOf(month, days.filter { groups.isClaimed(it.combinationId) }, groups).filter { draft ->
            fixed[draft.key to draft.scope].orEmpty().none { it.periodStart <= draft.period.endInclusive && it.periodEnd >= draft.period.start }
        }
        val old = (existing - submitted.toSet()).associateBy { Triple(groups.keyOf(it.insuranceCombinationId), it.scope, it.periodStart) }.toMutableMap()
        val wanted = drafts.map { Triple(it.key, it.scope, it.period.start) }.toSet()
        val new = mutableListOf<Receipt>()
        val changed = mutableListOf<Receipt>()
        for (draft in drafts) {
            val before = old.remove(Triple(draft.key, draft.scope, draft.period.start))
            // 保留中に保険が変わり、費用が別の保険に移ったレセプト。保留を失わないように引き継ぐ（BR-206）
            val moved = if (before != null) null else old.entries.firstOrNull { (key, it) -> it.status in ReceiptHolds.HELD && key !in wanted && key.second == draft.scope && key.first.patientId == draft.key.patientId && key.third == draft.period.start }
            if (moved != null) {
                old.remove(moved.key)
                changed += moved.value.copy(status = ReceiptStatus.システム保留, insuranceCombinationId = draft.combinationId, actualDays = draft.days, totalPoints = draft.points, periodEnd = draft.period.endInclusive)
                continue
            }
            val after = (before ?: Receipt(0, draft.key.patientId, draft.combinationId, month.toString(), draft.scope, ReceiptStatus.通常, null, 0, 0, draft.period.start, draft.period.endInclusive))
                .copy(insuranceCombinationId = draft.combinationId, actualDays = draft.days, totalPoints = draft.points, periodEnd = draft.period.endInclusive)
            if (before == null) new += after else if (after != before) changed += after
        }
        // 費用がなくなったレセプト。保留したものと、請求したものは、職員が確かめるまで残す
        val (removed, kept) = old.values.partition { it.status == ReceiptStatus.通常 && it.ukeFileId == null }
        removed.forEach { ReceiptTable.remove(it.id) }
        (changed + kept.filter { it.totalPoints != 0 || it.actualDays != 0 }.map { it.copy(actualDays = 0, totalPoints = 0) }).forEach(ReceiptTable::overwrite)
        ReceiptTable.addAll(new)
    }

    /** 提出して、受理の結果を待っているか、受理されたレセプト */
    fun submittedOf(receipts: List<Receipt>): List<Receipt> {
        val files = UkeFileTable.listByIds(receipts.mapNotNull { it.ukeFileId }.toSet()).filterValues { it.status == UkeFileStatus.提出済 || it.status == UkeFileStatus.受理 }
        return receipts.filter { it.ukeFileId in files }
    }

    /** 返戻の再請求ファイルに入れたレセプト。最初の請求のファイルには入れない（UC-071） */
    fun reclaimedOf(receipts: List<Receipt>): List<Receipt> {
        val files = UkeFileTable.listByIds(receipts.mapNotNull { it.ukeFileId }.toSet()).filterValues { it.returnFileId != null }
        return receipts.filter { it.ukeFileId in files }
    }

    /** 請求月のレセプト。保留したものも含む */
    fun ofClaimMonth(claimMonth: YearMonth): List<Receipt> = ReceiptTable.list {
        (ReceiptTable.claimMonth eq claimMonth.toString()) or (ReceiptTable.claimMonth.isNull() and (ReceiptTable.treatmentMonth eq claimMonth.minusMonths(1).toString()))
    }

    /** 特記事項が変わったときに、その患者の、作ってあるレセプトを分け直す */
    fun syncPatient(patientId: Long) =
        ReceiptTable.list { ReceiptTable.patientId eq patientId }.map { YearMonth.parse(it.treatmentMonth) }.distinct().sorted().forEach { sync(it, patientId) }

    private fun draftsOf(month: YearMonth, days: List<LedgerDay>, groups: ClaimGroups): List<Draft> {
        val starts = ReceiptSpecialNoteTable.list { (ReceiptSpecialNoteTable.startDate greaterEq month.atDay(2)) and (ReceiptSpecialNoteTable.startDate lessEq month.atEndOfMonth()) }.groupBy({ it.patientId }, { it.startDate })
        return days.groupBy { groups.keyOf(it.combinationId) to it.scope }.flatMap { (target, all) ->
            val boundaries = (listOf(month.atDay(1)) + starts[target.first.patientId].orEmpty()).distinct().sorted()
            boundaries.mapIndexedNotNull { i, start ->
                val end = boundaries.getOrNull(i + 1)?.minusDays(1) ?: month.atEndOfMonth()
                val own = all.filter { it.date in start..end }
                if (own.isEmpty()) return@mapIndexedNotNull null
                Draft(
                    target.first, target.second, start..end, groups.representativeOf(own.map { it.combinationId }), own.filter { it.countsAsDay }.map { it.date }.distinct().size,
                    own.sumOf { it.points }.coerceAtLeast(0).toInt(),
                )
            }
        }.sortedWith(compareBy({ it.key.patientId }, { it.scope }, { it.combinationId }, { it.period.start }))
    }

    fun list(claimMonth: YearMonth, scope: ReceiptScope?, payer: UkeFilePayer?): ReceiptList {
        val treated = claimMonth.minusMonths(1)
        val receipts = ofClaimMonth(claimMonth)
        val groups = ClaimGroups(receipts.map { it.insuranceCombinationId })
        val shown = receipts.filter { (scope == null || it.scope == scope) && (payer == null || groups.payerOf(it.insuranceCombinationId) == payer) }
        val checks = ReceiptChecks.of(shown)
        val rest = if (payer == null) ReceiptChecks.withoutReceipt(treated, receipts).filter { scope == null || it.scope == scope } else emptyList()
        val patients = PatientTable.listByIds((shown.map { it.patientId } + rest.map { it.patientId }).toSet())
        return ReceiptList(
            claimMonth.toString(), view(shown, groups, patients, checks).sortedWith(compareBy({ it.patient.patientNumber }, { it.receipt.treatmentMonth }, { it.receipt.scope }, { it.receipt.id })),
            rest.map { PatientProblem(patients.getValue(it.patientId), it.problem) }.sortedBy { it.patient.patientNumber },
        )
    }

    fun view(receipts: List<Receipt>): List<ReceiptView> =
        view(receipts, ClaimGroups(receipts.map { it.insuranceCombinationId }), PatientTable.listByIds(receipts.map { it.patientId }.toSet()), ReceiptChecks.of(receipts))

    private fun view(receipts: List<Receipt>, groups: ClaimGroups, patients: Map<Long, Patient>, problems: Map<Long, List<ReceiptProblem>>): List<ReceiptView> {
        val notes = SpecialNotes.of(receipts, groups, patients)
        return receipts.map {
            ReceiptView(
                it, patients.getValue(it.patientId), groups.combinations.getValue(it.insuranceCombinationId).name, groups.payerOf(it.insuranceCombinationId), claimMonthOf(it).toString(),
                notes.getValue(it.id), problems[it.id].orEmpty(),
            )
        }
    }
}
