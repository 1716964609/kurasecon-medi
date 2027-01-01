package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.karte.DiseaseView
import com.sunlightjetrans.kurasecon.medi.karte.Diseases
import com.sunlightjetrans.kurasecon.medi.karte.HealthInsurances
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinations
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitution
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitutionTable
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientDisease
import com.sunlightjetrans.kurasecon.medi.karte.PatientDiseaseScope
import com.sunlightjetrans.kurasecon.medi.karte.PatientHealthInsurance
import com.sunlightjetrans.kurasecon.medi.karte.PatientPublicSubsidy
import com.sunlightjetrans.kurasecon.medi.karte.PatientPublicSubsidyTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientRules
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.PublicSubsidy
import com.sunlightjetrans.kurasecon.medi.karte.PublicSubsidyTable
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import com.sunlightjetrans.kurasecon.medi.karte.UnverifiedClaims
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterItemKind
import com.sunlightjetrans.kurasecon.medi.order.OrderKind
import com.sunlightjetrans.kurasecon.medi.order.OrderRpDispensing
import com.sunlightjetrans.kurasecon.medi.order.OrderRps
import com.sunlightjetrans.kurasecon.medi.order.OrderStatus
import com.sunlightjetrans.kurasecon.medi.order.OrderTable
import com.sunlightjetrans.kurasecon.medi.order.Orders
import com.sunlightjetrans.kurasecon.medi.order.RpView
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.innerJoin
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.core.notInList
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.selectAll

data class ReceiptSubsidy(val subsidy: PatientPublicSubsidy, val system: PublicSubsidy)

data class ReceiptItem(
    val name: String, val code: String?, val quantity: BigDecimal,
    @GraphQLDescription("コメントに記入した値") val commentValue: String?, val isComment: Boolean, internal val item: CalculationItem,
    @GraphQLDescription("まとめの点数に含まれるので、名前だけを書く検査（BR-515）") val isCombined: Boolean = false,
)

@GraphQLDescription("同じ内容の算定をまとめた、レセプトの 1 行")
data class ReceiptLine(
    val insuranceCombinationId: Long, @GraphQLDescription("診療識別") val categoryCode: String, @GraphQLDescription("点数表の部（C-025）") val section: String,
    val items: List<ReceiptItem>, @GraphQLDescription("1 回の点数") val points: Int, @GraphQLDescription("1 か月の回数") val times: Int, val totalPoints: Int,
    @GraphQLDescription("算定した日と、その日の回数") val days: List<DailyCount>,
    @GraphQLDescription("労災の、金額の項目の 1 か月の額（BR-368）") val feeAmount: BigDecimal,
)

data class ReceiptMeal(val name: String, val count: Int, @GraphQLDescription("費用の額") val amount: BigDecimal, internal val kind: MealFeeKind)

data class ReceiptContent(
    val receipt: Receipt, val institution: MedicalInstitution, val patient: Patient,
    @GraphQLDescription("請求に使う氏名。使えない漢字を含むときは、カタカナ（BR-025）") val patientName: String,
    val payer: UkeFilePayer?, val insurance: PatientHealthInsurance?,
    @GraphQLDescription("医療保険の負担割合（割）。医療保険がなければ空") val burdenRate: Int?,
    @GraphQLDescription("レセプトに載せる公費。適用の順") val subsidies: List<ReceiptSubsidy>,
    val specialNotes: List<String>, val diseases: List<DiseaseView>, val lines: List<ReceiptLine>,
    @GraphQLDescription("DPC の包括の点数") val dpcPoints: Int, val totalPoints: Int, val meals: List<ReceiptMeal>,
    @GraphQLDescription("摘要欄のコメント（BR-200）") val remarks: List<ReceiptRemarksColumn>, val symptomDescriptions: List<SymptomDescription>,
)

object ReceiptContents {
    /** 一つの算定単位。[days] は日ごとの回数 */
    private class Charged(val patientId: Long, val scope: ReceiptScope, val target: UnitWithItems, val days: Map<LocalDate, Int>)

    /** 傷病名を、このレセプトに載せるか。保険の指定（BR-201）は [ClaimGroups.isFor] で見る */
    fun isShown(disease: PatientDisease, receipt: Receipt) =
        (disease.scope == PatientDiseaseScope.`入院・外来` || disease.scope.name == receipt.scope.name) && disease.startDate <= receipt.periodEnd && (disease.endDate == null || disease.endDate >= receipt.periodStart)

    /** 同じ診療月の、いくつかのレセプトの内容 */
    fun of(receipts: List<Receipt>): List<ReceiptContent> = receipts.groupBy { it.treatmentMonth }.flatMap { (month, own) -> of(YearMonth.parse(month), own) }

    private fun of(month: YearMonth, receipts: List<Receipt>): List<ReceiptContent> {
        val institution = MedicalInstitutionTable.get(institutionId())
        val patients = PatientTable.listByIds(receipts.map { it.patientId }.toSet())
        val charged = outpatient(month, patients.keys) + inpatient(month, patients.keys)
        val masters = ItemMasters.of(charged.flatMap { it.target.items })
        val calculator = PointCalculator(masters, emptyMap())
        val remarks = ReceiptRemarksColumnTable.list { (ReceiptRemarksColumnTable.patientId inList patients.keys) and (ReceiptRemarksColumnTable.monthFrom lessEq month.toString()) and (ReceiptRemarksColumnTable.monthTo.isNull() or (ReceiptRemarksColumnTable.monthTo greaterEq month.toString())) }.sortedBy { it.id }
        val descriptions = SymptomDescriptionTable.list { (SymptomDescriptionTable.patientId inList patients.keys) and (SymptomDescriptionTable.monthFrom lessEq month.toString()) and (SymptomDescriptionTable.monthTo.isNull() or (SymptomDescriptionTable.monthTo greaterEq month.toString())) }.sortedBy { it.id }
        val diseases = Diseases.view(ReceiptChecks.diseasesOf(patients.keys, month).sortedWith(compareBy({ !it.isMain }, { it.startDate }, { it.id }))).groupBy { it.disease.patientId }
        val bundled = if (receipts.any { it.scope == ReceiptScope.入院 }) ReceiptLedger.bundled(month, patients.keys.singleOrNull()) else emptyList()
        val chosen = remarks.map { it.insuranceCombinationId } + descriptions.map { it.insuranceCombinationId } + diseases.values.flatten().map { it.disease.insuranceCombinationId }
        val groups = ClaimGroups(receipts.map { it.insuranceCombinationId } + charged.map { it.target.unit.insuranceCombinationId } + bundled.map { it.combinationId } + chosen.filterNotNull())
        val subsidies = InsuranceCombinations.inOrder(PatientPublicSubsidyTable.listByIds(groups.subsidyIds.values.flatten().toSet()).values.toList())
        val systems = PublicSubsidyTable.listByIds(subsidies.map { it.publicSubsidyId }.toSet())
        val accidents = AccidentClaimKeys(diseases.values.flatten().map { it.disease })
        val notes = SpecialNotes.of(receipts, groups, patients)
        val unverified = UnverifiedClaims.remarksByInsurance(groups.insurances.values, patients)

        return receipts.map { receipt ->
            val key = groups.keyOf(receipt.insuranceCombinationId)
            val patient = patients.getValue(receipt.patientId)
            val period = receipt.periodStart..receipt.periodEnd

            fun isFor(combinationId: Long?) = groups.isFor(combinationId, key)
            val own = charged.filter { it.patientId == receipt.patientId && it.scope == receipt.scope && groups.keyOf(it.target.unit.insuranceCombinationId) == key }
                .mapNotNull { one -> one.days.filterKeys { it in period }.takeIf { it.isNotEmpty() }?.let { Charged(one.patientId, one.scope, one.target, it) } }
            val (meals, medical) = own.partition { it.target.unit.categoryCode == Categories.MEAL }
            val lines = linesOf(medical, masters, calculator)
            val dpc = bundled.filter { receipt.scope == ReceiptScope.入院 && it.patientId == receipt.patientId && it.date in period && groups.keyOf(it.combinationId) == key }.sumOf { it.points }.toInt()
            val used = (own.map { it.target.unit.insuranceCombinationId } + receipt.insuranceCombinationId).flatMap { groups.subsidyIds[it].orEmpty() }.toSet()
            val insurance = key.healthInsuranceId?.let(groups.insurances::getValue)
            val lastDate = own.flatMap { it.days.keys }.maxOrNull() ?: receipt.periodEnd
            ReceiptContent(
                receipt, institution, patient, PatientRules.claimName(patient), groups.payerOf(receipt.insuranceCombinationId), insurance, insurance?.let { HealthInsurances.burdenRateOn(it, patient.birthDate, lastDate) },
                subsidies.filter { it.id in used }.map { ReceiptSubsidy(it, systems.getValue(it.publicSubsidyId)) }.filter { it.system.showsOnReceipt }, notes.getValue(receipt.id),
                diseases[receipt.patientId].orEmpty().filter { isShown(it.disease, receipt) && groups.isFor(it.disease, key, receipt, accidents) }, lines, dpc, lines.sumOf { it.totalPoints } + dpc, mealsOf(meals, masters),
                // 資格を確認できないときの書き方は、摘要欄の先頭に書く（BR-255）
                unverified[key.healthInsuranceId].orEmpty().map { ReceiptRemarksColumn(0, receipt.patientId, null, receipt.insuranceCombinationId, it, ReceiptRemarksColumnScope.valueOf(receipt.scope.name), "$month") } +
                    remarks.filter { it.patientId == receipt.patientId && it.scope.name == receipt.scope.name && isFor(it.insuranceCombinationId) },
                descriptions.filter { it.patientId == receipt.patientId && it.scope.name == receipt.scope.name && isFor(it.insuranceCombinationId) },
            )
        }
    }

    private fun isClaimed(unit: CalculationUnit) = unit.categoryCode != Categories.NON_INSURED && unit.claimType != CalculationUnitClaimType.算定しない

    private fun outpatient(month: YearMonth, patientIds: Collection<Long>): List<Charged> {
        val rows = CalculationUnitTable.innerJoin(SessionAccountingTable, { sessionAccountingId }, { id }).innerJoin(SessionTable, { SessionAccountingTable.sessionId }, { id }).selectAll().where {
            (SessionTable.patientId inList patientIds) and (SessionTable.scheduledAt greaterEq month.atDay(1).atJst()) and (SessionTable.scheduledAt less month.plusMonths(1).atDay(1).atJst())
        }.map { Triple(it[SessionTable.patientId], it[SessionTable.scheduledAt].toJstDate(), CalculationUnitTable.read(it)) }.filter { isClaimed(it.third) }
        return rows.zip(CalculationUnits.withItems(rows.map { it.third })).map { (row, target) -> Charged(row.first, ReceiptScope.外来, target, mapOf(row.second to target.unit.times)) }
    }

    private fun inpatient(month: YearMonth, patientIds: Collection<Long>): List<Charged> {
        val rows = CalculationUnitTable.innerJoin(CostCalendarTable, { costCalendarId }, { id }).innerJoin(HospitalizationTable, { CostCalendarTable.hospitalizationId }, { id }).selectAll()
            .where { (HospitalizationTable.patientId inList patientIds) and (CostCalendarTable.yearMonth eq month.toString()) }.map { it[HospitalizationTable.patientId] to CalculationUnitTable.read(it) }.filter { isClaimed(it.second) }
        val counts = InpatientAccountings.countsOf(rows.map { it.second.id })
        return rows.zip(CalculationUnits.withItems(rows.map { it.second })).map { (row, target) -> Charged(row.first, ReceiptScope.入院, target, counts[target.unit.id].orEmpty().associate { it.serviceDate to it.count }) }
    }

    /** 包括された項目を除き、同じ内容の算定を 1 行にまとめる。まとめの点数にした検査は、その行の先頭に名前を書く（BR-515） */
    private fun linesOf(charged: List<Charged>, masters: ItemMasters, calculator: PointCalculator): List<ReceiptLine> {
        fun receiptItem(item: CalculationItem, isCombined: Boolean = false) =
            ReceiptItem(masters.nameOf(item), masters.codeOf(item), item.quantity.stripTrailingZeros().let { q -> if (q.scale() < 0) q.setScale(0) else q }, item.commentValue, item.commentMasterId != null, item, isCombined)
        val tests = charged.flatMap { one -> one.target.items.filter { it.bundledBy == CalculationItemBundledBy.まとめ }.mapNotNull { item -> masters.procedureOf(item)?.testGroup?.let { Triple(it, one, item) } } }.groupBy { it.first }
        fun testsIn(one: Charged, items: List<CalculationItem>): List<ReceiptItem> = items.mapNotNull(masters::procedureOf).filter { it.itemKind == MedicalProcedureMasterItemKind.まとめ }.flatMap { combined ->
            tests[combined.testGroup].orEmpty().filter { (_, other, _) -> other.target.unit.insuranceCombinationId == one.target.unit.insuranceCombinationId && other.days.keys.any { it in one.days } }
                .map { receiptItem(it.third, isCombined = true) }.distinctBy { it.code }.sortedBy { it.code }
        }
        val rows = charged.mapNotNull { one ->
            val counted = one.target.items.filter { calculator.isCounted(one.target.unit, it) && !calculator.isTooCheap(one.target, it) }
            val items = testsIn(one, counted) + counted.map { receiptItem(it) }
            if (items.isEmpty()) null else one to items
        }
        return rows.groupBy { (one, items) -> listOf(one.target.unit.insuranceCombinationId, one.target.unit.categoryCode, one.target.unit.points, items.map { listOf(it.code, it.quantity, it.commentValue, it.name, it.item.unitPrice) }) }.values.map { same ->
            val unit = same.first().first.target.unit
            val days = same.flatMap { it.first.days.entries }.groupBy({ it.key }, { it.value }).map { (date, counts) -> DailyCount(date, counts.sum()) }.sortedBy { it.date }
            val times = days.sumOf { it.count }
            ReceiptLine(unit.insuranceCombinationId, unit.categoryCode, OutpatientDocumentBuilder.sectionOf(unit.categoryCode), same.first().second, unit.points, times, unit.points * times, days, unit.feeAmount * BigDecimal(times))
        }.sortedWith(compareBy({ it.categoryCode }, { it.days.first().date }, { it.items.first().code }))
    }

    private fun mealsOf(charged: List<Charged>, masters: ItemMasters): List<ReceiptMeal> = charged.flatMap { one ->
        one.target.items.filter { it.mealFeeId != null }.map { item -> Triple(masters.nameOf(item) to masters.meals.getValue(item.mealFeeId!!).kind, one.days.values.sum() * item.quantity.toInt(), item.unitPrice!!) }
    }.groupBy { it.first }.map { (meal, all) -> ReceiptMeal(meal.first, all.sumOf { it.second }, all.fold(BigDecimal.ZERO) { sum, it -> sum + it.third * BigDecimal(it.second) }, meal.second) }.sortedBy { it.name }

    /** 点検用にだけ示す、院外処方（BR-197） */
    fun outsidePrescriptionsOf(receipt: Receipt): List<OutsidePrescription> {
        val orders = OrderTable.list {
            (OrderTable.patientId eq receipt.patientId) and (OrderTable.kind eq OrderKind.処方) and (OrderTable.startDate greaterEq receipt.periodStart) and (OrderTable.startDate lessEq receipt.periodEnd) and
                (OrderTable.status notInList Orders.CLOSED) and (OrderTable.status neq OrderStatus.未承認)
        }.filter { it.scope.name == receipt.scope.name }.sortedBy { it.startDate }
        val rps = OrderRps.of(orders.map { it.id })
        return orders.mapNotNull { order -> rps[order.id].orEmpty().filter { it.rp.dispensing == OrderRpDispensing.院外 }.takeIf { it.isNotEmpty() }?.let { OutsidePrescription(order.id, order.startDate!!, it) } }
    }
}

data class OutsidePrescription(val orderId: Long, val issuedOn: LocalDate, val rps: List<RpView>)
