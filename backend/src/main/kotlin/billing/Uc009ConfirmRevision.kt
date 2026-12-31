package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.isValidOn
import com.sunlightjetrans.kurasecon.medi.common.parseYearMonth
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationTable
import com.sunlightjetrans.kurasecon.medi.karte.MASTER_EDIT
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import com.sunlightjetrans.kurasecon.medi.order.MedicineMasterTable
import com.sunlightjetrans.kurasecon.medi.order.OtcSimilarMedicineTable
import com.sunlightjetrans.kurasecon.medi.order.OtcSimilars
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inSubQuery
import org.jetbrains.exposed.v1.core.innerJoin
import org.jetbrains.exposed.v1.core.isNotNull
import org.jetbrains.exposed.v1.jdbc.select

enum class ExampleKind { 診療行為の点数, 一部保険外療養, 長期収載品, 高額療養費, 食事の費用, DPC }

data class ExpectedAmount(val item: String, val amount: BigDecimal)

@GraphQLDescription("公式の計算例 1 件。種類によって使う欄が違う。expected の item は、計算結果の名前と合わせる")
data class OfficialExample(
    @GraphQLDescription("出典（文書と例の番号）") val source: String,
    val kind: ExampleKind,
    @GraphQLDescription("診療日。空なら版の適用開始日") val serviceDate: LocalDate? = null,
    val expected: List<ExpectedAmount>,
    @GraphQLDescription("診療行為の点数：コード") val procedureCodes: List<String> = emptyList(),
    @GraphQLDescription("薬：コード") val medicineCode: String? = null,
    @GraphQLDescription("薬：1 日分の数量") val quantityPerDay: BigDecimal? = null,
    @GraphQLDescription("薬：日数") val days: Int? = null,
    @GraphQLDescription("負担割合（割）") val burdenRate: Int? = null,
    val ageGroup: CopaymentLimitAgeGroup? = null,
    val incomeCategory: String? = null,
    val medicalCost: BigDecimal? = null,
    val isMultiple: Boolean = false,
    val mealKind: MealFeeKind? = null,
    val meals: Int? = null,
    val dpcCode: String? = null,
    @GraphQLDescription("DPC：入院の何日目からか") val fromDay: Int? = null,
    @GraphQLDescription("DPC：入院の何日目までか") val toDay: Int? = null,
    @GraphQLDescription("DPC：係数") val coefficient: BigDecimal? = null,
)

data class ExampleDifference(
    val source: String,
    val item: String,
    val expected: BigDecimal,
    @GraphQLDescription("計算できなければ空") val actual: BigDecimal?,
    @GraphQLDescription("計算に使ったルールと基準") val basis: String,
)

data class VerificationResult(val examples: Int, val differences: List<ExampleDifference>)
data class AccountingToRecalculate(
    val sessionAccountingId: Long? = null,
    val costCalendarId: Long? = null,
    val serviceDate: LocalDate? = null,
    val yearMonth: String? = null,
)

data class ConfirmedRevision(
    val revision: ScoreTableRevision,
    @GraphQLDescription("A2：適用日以後に計算済みで、再計算が必要な会計") val toRecalculate: List<AccountingToRecalculate>,
)

const val CONSUMPTION_TAX_PERCENT = 10

class ExampleVerifier(private val revision: ScoreTableRevision) {
    private val catalog = MasterCatalog(testing = revision)

    fun verify(examples: List<OfficialExample>) = VerificationResult(examples.size, examples.flatMap(::differences))

    private fun differences(example: OfficialExample): List<ExampleDifference> {
        val date = example.serviceDate ?: revision.effectiveFrom
        val (actual, basis) = calculate(example, date)
        if (example.expected.isEmpty()) reject("${example.source}：公式の答えを入力してください")
        // 1 円でも違えば異常とする（BR-015）
        return example.expected.filter { actual[it.item]?.compareTo(it.amount) != 0 }
            .map { ExampleDifference(example.source, it.item, it.amount, actual[it.item], basis) }
    }

    private fun calculate(example: OfficialExample, date: LocalDate): Pair<Map<String, BigDecimal>, String> = when (example.kind) {
        ExampleKind.診療行為の点数 -> {
            val rows = example.procedureCodes.map { catalog.procedureOn(it, date) ?: reject("${example.source}：$date に有効なコードがありません：$it") }
            mapOf("点数" to rows.sumOf { it.points }) to rows.joinToString { "${it.code} ${it.points}点" }
        }
        ExampleKind.一部保険外療養 -> {
            val medicine = medicineOf(example, date)
            val otc = OtcSimilars.targetsOn(listOf(medicine.code), date)[medicine.code]
                ?: reject("${example.source}：一部保険外療養の対象薬ではありません")
            val charged = charged(example, otc.quarterPrice, otc.insuredPrice)
            amounts(SpecialCharges.otcSimilar(listOf(charged)), charged, example) to "薬価 ${medicine.price}、四分の一 ${otc.quarterPrice}、保険 ${otc.insuredPrice}"
        }
        ExampleKind.長期収載品 -> {
            val medicine = medicineOf(example, date)
            val listed = SpecialChargeMedicines.longListedOn(listOf(medicine.code), date)[medicine.code]
                ?: reject("${example.source}：長期収載品の対象薬ではありません")
            val charged = charged(example, listed.halfDifference, listed.insuredPrice)
            amounts(SpecialCharges.longListed(listOf(charged), date, CONSUMPTION_TAX_PERCENT), charged, example) to
                "薬価 ${medicine.price}、差額の二分の一 ${listed.halfDifference}、保険 ${listed.insuredPrice}"
        }
        ExampleKind.高額療養費 -> {
            val limit = CopaymentLimitTable.list { isValidOn(CopaymentLimitTable.effectiveFrom, CopaymentLimitTable.effectiveTo, date) }
                .firstOrNull { it.ageGroup == example.ageGroup && it.incomeCategory == example.incomeCategory } ?: reject("${example.source}：$date に有効な上限額がありません")
            mapOf("上限額" to Calculators.highCostLimit(limit, required(example, example.medicalCost, "医療費"), example.isMultiple)) to
                "定額 ${limit.baseAmount}、医療費の基準 ${limit.baseMedicalCost}、多数回 ${limit.multipleAmount}"
        }
        ExampleKind.食事の費用 -> {
            val fee = MealFeeTable.list { isValidOn(MealFeeTable.effectiveFrom, MealFeeTable.effectiveTo, date) }
                .firstOrNull { it.kind == example.mealKind && it.incomeCategory == example.incomeCategory } ?: reject("${example.source}：$date に有効な食事の費用がありません")
            mapOf("金額" to fee.amount * BigDecimal(required(example, example.meals, "食数"))) to "${fee.kind} ${fee.amount}円"
        }
        ExampleKind.DPC -> {
            val classification = DpcMasters.classificationOn(required(example, example.dpcCode, "分類番号"), date) ?: reject("${example.source}：分類がありません")
            val coefficient = example.coefficient ?: DpcMasters.coefficientOn(date)?.total ?: reject("${example.source}：係数がありません")
            val days = Calculators.dpcDays(classification, required(example, example.fromDay, "開始日"), required(example, example.toDay, "終了日"))
            mapOf("点数" to Calculators.dpcPoints(classification, days, coefficient)) to "${classification.code}、係数 $coefficient、$days"
        }
    }

    private fun medicineOf(example: OfficialExample, date: LocalDate) = required(example, example.medicineCode, "薬のコード").let {
        catalog.medicineOn(it, date) ?: reject("${example.source}：$date に有効な薬がありません：$it")
    }

    private fun charged(example: OfficialExample, charge: BigDecimal, insured: BigDecimal) =
        ChargedMedicine(charge, insured, required(example, example.quantityPerDay, "1 日分の数量"), required(example, example.days, "日数"))

    private fun amounts(charge: SpecialCharges.Charge, medicine: ChargedMedicine, example: OfficialExample): Map<String, BigDecimal> {
        val burden = Calculators.counterBurden(SpecialCharges.insuredPoints(medicine), required(example, example.burdenRate, "負担割合"))
        return mapOf("特別の料金" to charge.total, "保険の自己負担" to burden, "合計" to charge.total + burden)
    }

    private fun <T : Any> required(example: OfficialExample, value: T?, label: String): T = value ?: reject("${example.source}：$label を入力してください")
}

/** 適用日以後に計算済みの会計（NFR-039）。[isAccidentOnly] なら、労災と自賠責の算定単位があるものだけ */
internal fun accountingsSince(date: LocalDate, isAccidentOnly: Boolean = false): List<AccountingToRecalculate> {
    fun isAccident(): Op<Boolean> = if (isAccidentOnly) CalculationUnitTable.insuranceCombinationId inSubQuery InsuranceCombinationTable.select(InsuranceCombinationTable.id).where { AccidentSystem.isAccident() } else Op.TRUE
    fun accidentAccountings() = CalculationUnitTable.select(CalculationUnitTable.sessionAccountingId).where { CalculationUnitTable.sessionAccountingId.isNotNull() and isAccident() }
    val outpatient = SessionAccountingTable.innerJoin(SessionTable, { sessionId }, { id })
        .select(SessionAccountingTable.id, SessionTable.scheduledAt).where { (SessionTable.scheduledAt greaterEq date.atJst()) and (if (isAccidentOnly) SessionAccountingTable.id inSubQuery accidentAccountings() else Op.TRUE) }.orderBy(SessionAccountingTable.id)
        .map { AccountingToRecalculate(sessionAccountingId = it[SessionAccountingTable.id], serviceDate = it[SessionTable.scheduledAt].toJstDate()) }
    val inpatient = CostCalendarTable.innerJoin(CalculationUnitTable, { id }, { costCalendarId }).innerJoin(CalculationDailyCountTable, { CalculationUnitTable.id }, { calculationUnitId })
        .select(CostCalendarTable.id, CostCalendarTable.yearMonth).where { (CalculationDailyCountTable.serviceDate greaterEq date) and isAccident() }.withDistinct().orderBy(CostCalendarTable.id)
        .map { AccountingToRecalculate(costCalendarId = it[CostCalendarTable.id], yearMonth = it[CostCalendarTable.yearMonth]) }
    return outpatient + inpatient
}

class RevisionConfirmationQuery : Query {
    @GraphQLDescription("UC-009：「準備中」の版で公式の計算例を計算し、公式の答えとの差を一覧にする")
    fun verifyRevision(revisionId: Long, examples: List<OfficialExample>): VerificationResult {
        requirePermission(MASTER_EDIT)
        return ExampleVerifier(ScoreTableRevisionTable.get(revisionId)).verify(examples)
    }

    @GraphQLDescription("UC-009 A2：版の適用開始日以後に計算済みの会計")
    fun accountingsToRecalculate(revisionId: Long): List<AccountingToRecalculate> =
        accountingsSince(ScoreTableRevisionTable.get(revisionId).effectiveFrom)
}

class RevisionConfirmationMutation : Mutation {
    @GraphQLDescription("UC-009：公式の計算例との差がないときだけ、版を確定する")
    fun confirmRevision(revisionId: Long, examples: List<OfficialExample>): ConfirmedRevision {
        requirePermission(MASTER_EDIT)
        val revision = ScoreTableRevisionTable.lock(revisionId)
        if (revision.status == ScoreTableRevisionStatus.確定) reject("この版は、すでに確定しています")
        if (examples.isEmpty()) reject("公式の計算例を 1 件以上選んでください", "BR-015")
        val result = ExampleVerifier(revision).verify(examples)
        Problems().apply {
            result.differences.forEach { add("${it.source} ${it.item}：公式 ${it.expected}、計算 ${it.actual ?: "なし"}（${it.basis}）", "BR-015") }
        }.throwIfAny()
        val confirmed = ScoreTableRevisionTable.save(revision.copy(status = ScoreTableRevisionStatus.確定, confirmedAt = AppClock.now()))
        return ConfirmedRevision(confirmed, accountingsSince(confirmed.effectiveFrom))
    }
}
