package com.sunlightjetrans.henrypoc.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.henrypoc.common.AppClock
import com.sunlightjetrans.henrypoc.common.Period
import com.sunlightjetrans.henrypoc.common.RecordTable
import com.sunlightjetrans.henrypoc.common.Timeline
import com.sunlightjetrans.henrypoc.common.duplicatesBy
import com.sunlightjetrans.henrypoc.common.reject
import com.sunlightjetrans.henrypoc.common.requirePermission
import com.sunlightjetrans.henrypoc.common.validate
import com.sunlightjetrans.henrypoc.karte.DiseaseMasterTable
import com.sunlightjetrans.henrypoc.karte.MASTER_EDIT
import com.sunlightjetrans.henrypoc.order.MedicineMaster
import com.sunlightjetrans.henrypoc.order.MedicineMasterTable
import com.sunlightjetrans.henrypoc.order.OtcExemptIndication
import com.sunlightjetrans.henrypoc.order.OtcExemptIndicationTable
import com.sunlightjetrans.henrypoc.order.OtcSimilarMedicine
import com.sunlightjetrans.henrypoc.order.OtcSimilarMedicineTable
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.eq

data class CopaymentLimitInput(
    val ageGroup: CopaymentLimitAgeGroup,
    val incomeCategory: String,
    val baseAmount: BigDecimal,
    val baseMedicalCost: BigDecimal? = null,
    val multipleAmount: BigDecimal? = null,
    val outpatientAmount: BigDecimal? = null,
    val outpatientAnnualAmount: BigDecimal? = null,
    val annualAmount: BigDecimal? = null,
)

data class MealFeeInput(val kind: MealFeeKind, val incomeCategory: String? = null, val amount: BigDecimal)

data class OtcExemptIndicationInput(val indication: String, val diseaseCode: String? = null)
data class OtcSimilarMedicineInput(
    val medicineCode: String,
    val quarterPrice: BigDecimal,
    val insuredPrice: BigDecimal,
    val isExemptForPregnancy: Boolean = false,
    val isExemptForLactation: Boolean = false,
    val longTermCondition: String? = null,
    @GraphQLDescription("A1：OTC 薬にない効能") val exemptIndications: List<OtcExemptIndicationInput> = emptyList(),
)

data class LongListedMedicineInput(
    val medicineCode: String,
    val highestGenericPrice: BigDecimal,
    val halfDifference: BigDecimal,
    val insuredPrice: BigDecimal,
)

data class ChargeStandards(
    val copaymentLimits: List<CopaymentLimit>,
    val mealFees: List<MealFee>,
    val otcSimilarMedicines: List<OtcSimilarMedicine>,
    val otcExemptIndications: List<OtcExemptIndication>,
    val longListedMedicines: List<LongListedMedicine>,
)

val copaymentLimitTimeline = Timeline(
    CopaymentLimitTable, { it.ageGroup to it.incomeCategory }, { Period(it.effectiveFrom, it.effectiveTo) },
    { r, p -> r.copy(effectiveFrom = p.from ?: LocalDate.EPOCH, effectiveTo = p.to) }, { r, id -> r.copy(id = id) },
)
val mealFeeTimeline = Timeline(
    MealFeeTable, { it.kind to it.incomeCategory }, { Period(it.effectiveFrom, it.effectiveTo) },
    { r, p -> r.copy(effectiveFrom = p.from ?: LocalDate.EPOCH, effectiveTo = p.to) }, { r, id -> r.copy(id = id) },
)

/** 薬は、薬価の改定で番号が変わるので、コードで同じ薬かどうかを決める */
private class MedicineCodes {
    private val codes = MedicineMasterTable.listAll().associate { it.id to it.code }
    fun of(medicineId: Long): String = codes[medicineId] ?: ""
}

private fun otcTimeline(codes: MedicineCodes) = Timeline(
    OtcSimilarMedicineTable, { codes.of(it.medicineMasterId) }, { Period(it.effectiveFrom, it.effectiveTo) },
    { r, p -> r.copy(effectiveFrom = p.from ?: LocalDate.EPOCH, effectiveTo = p.to) }, { r, id -> r.copy(id = id) },
)

private fun longListedTimeline(codes: MedicineCodes) = Timeline(
    LongListedMedicineTable, { codes.of(it.medicineMasterId) }, { Period(it.effectiveFrom, it.effectiveTo) },
    { r, p -> r.copy(effectiveFrom = p.from ?: LocalDate.EPOCH, effectiveTo = p.to) }, { r, id -> r.copy(id = id) },
)

class ChargeStandardQuery : Query {
    @GraphQLDescription("UC-006：その日に有効な、自己負担と特別の料金の基準")
    fun chargeStandards(on: LocalDate): ChargeStandards {
        val otc = OtcSimilarMedicineTable.listAll().filter { on in Period(it.effectiveFrom, it.effectiveTo) }
        val otcIds = otc.map { it.id }.toSet()
        return ChargeStandards(
            CopaymentLimitTable.listAll().filter { on in Period(it.effectiveFrom, it.effectiveTo) },
            MealFeeTable.listAll().filter { on in Period(it.effectiveFrom, it.effectiveTo) },
            otc,
            OtcExemptIndicationTable.listAll().filter { it.otcSimilarMedicineId in otcIds },
            LongListedMedicineTable.listAll().filter { on in Period(it.effectiveFrom, it.effectiveTo) },
        )
    }
}

class ChargeStandardMutation : Mutation {
    @GraphQLDescription("UC-006：高額療養費の上限額を、適用開始日から入れ替える。その日に有効な区分をすべて渡す")
    fun updateCopaymentLimits(effectiveFrom: LocalDate, rows: List<CopaymentLimitInput>, abolishedCategories: List<String> = emptyList()): List<CopaymentLimit> {
        requirePermission(MASTER_EDIT)
        val records = rows.map {
            CopaymentLimit(
                0, it.ageGroup, it.incomeCategory, it.baseAmount.yen(), it.baseMedicalCost?.yen(), it.multipleAmount?.yen(), it.outpatientAmount?.yen(),
                it.outpatientAnnualAmount?.yen(), it.annualAmount?.yen(), effectiveFrom,
            )
        }
        validate {
            for (row in rows) {
                val amounts = listOfNotNull(
                    row.baseAmount, row.baseMedicalCost, row.multipleAmount, row.outpatientAmount, row.outpatientAnnualAmount, row.annualAmount,
                )
                check(amounts.all { it.signum() >= 0 }) { "${row.incomeCategory}：金額は 0 円以上とする" }
                check(row.multipleAmount == null || row.multipleAmount <= row.baseAmount) { "${row.incomeCategory}：多数回該当の額が、定額の部分より大きい" }
            }
        }
        apply(CopaymentLimitTable, copaymentLimitTimeline, records, effectiveFrom, { "${it.first} ${it.second}" }) { it.second in abolishedCategories }
        return CopaymentLimitTable.listAll().filter { effectiveFrom in Period(it.effectiveFrom, it.effectiveTo) }
    }

    @GraphQLDescription("UC-006：食事と生活療養の費用を、適用開始日から入れ替える。負担区分のない行は費用そのもの、ある行は標準負担額")
    fun updateMealFees(effectiveFrom: LocalDate, rows: List<MealFeeInput>, abolishedCategories: List<String> = emptyList()): List<MealFee> {
        requirePermission(MASTER_EDIT)
        validate { rows.forEach { row -> check(row.amount.signum() >= 0) { "${row.kind}：金額は 0 円以上とする" } } }
        val records = rows.map { MealFee(0, it.kind, it.incomeCategory, it.amount.yen(), effectiveFrom) }
        apply(MealFeeTable, mealFeeTimeline, records, effectiveFrom, { "${it.first} ${it.second ?: "費用"}" }) { it.second in abolishedCategories }
        return MealFeeTable.listAll().filter { effectiveFrom in Period(it.effectiveFrom, it.effectiveTo) }
    }

    @GraphQLDescription("UC-006：一部保険外療養の対象薬の一覧を、適用開始日から入れ替える（BR-012：毎年 4 月 1 日）")
    fun updateOtcSimilarMedicines(effectiveFrom: LocalDate, rows: List<OtcSimilarMedicineInput>, abolishedCodes: List<String> = emptyList()): List<OtcSimilarMedicine> {
        requirePermission(MASTER_EDIT)
        val medicines = medicinesOn(rows.map { it.medicineCode }, effectiveFrom)
        validate {
            for (row in rows) {
                val price = medicines.getValue(row.medicineCode).price
                val quarters = listOf(2, 1).map { price.divide(BigDecimal(4), it, RoundingMode.HALF_UP) }
                check(quarters.any { it.compareTo(row.quarterPrice) == 0 }) { "${row.medicineCode}：四分の一の価格が薬価と合わない" }
                check((price - row.quarterPrice).compareTo(row.insuredPrice) == 0) { "${row.medicineCode}：保険の価格が、薬価から四分の一を引いた額と合わない" }
            }
        }
        val records = rows.map {
            OtcSimilarMedicine(
                0, medicines.getValue(it.medicineCode).id, it.quarterPrice.yen(), it.insuredPrice.yen(), it.isExemptForPregnancy,
                it.isExemptForLactation, it.longTermCondition, effectiveFrom,
            )
        }
        val codes = MedicineCodes()
        apply(OtcSimilarMedicineTable, otcTimeline(codes), records, effectiveFrom, { it }) { it in abolishedCodes }
        val current = OtcSimilarMedicineTable.listAll().filter { effectiveFrom in Period(it.effectiveFrom, it.effectiveTo) }
        val byCode = current.associateBy { codes.of(it.medicineMasterId) }
        rows.forEach { storeIndications(byCode.getValue(it.medicineCode).id, it.exemptIndications) }
        return current
    }

    @GraphQLDescription("UC-006 A1：対象薬に、OTC 薬にない効能と、該当する病名を登録する")
    fun registerOtcExemptIndications(otcSimilarMedicineId: Long, indications: List<OtcExemptIndicationInput>): List<OtcExemptIndication> {
        requirePermission(MASTER_EDIT)
        OtcSimilarMedicineTable.get(otcSimilarMedicineId)
        storeIndications(otcSimilarMedicineId, indications)
        return OtcExemptIndicationTable.list { OtcExemptIndicationTable.otcSimilarMedicineId eq otcSimilarMedicineId }
    }

    @GraphQLDescription("UC-006：長期収載品の一覧を、適用開始日から入れ替える")
    fun updateLongListedMedicines(effectiveFrom: LocalDate, rows: List<LongListedMedicineInput>, abolishedCodes: List<String> = emptyList()): List<LongListedMedicine> {
        requirePermission(MASTER_EDIT)
        val medicines = medicinesOn(rows.map { it.medicineCode }, effectiveFrom)
        validate {
            for (row in rows) {
                val price = medicines.getValue(row.medicineCode).price
                check(row.highestGenericPrice < price) { "${row.medicineCode}：後発品の最高価が、先発品の薬価以上である" }
                val half = (price - row.highestGenericPrice).divide(BigDecimal(2), 2, RoundingMode.HALF_UP)
                check(half.compareTo(row.halfDifference) == 0) { "${row.medicineCode}：差額の二分の一が、薬価と後発品の最高価に合わない" }
                check(row.insuredPrice.signum() >= 0 && row.insuredPrice <= price) { "${row.medicineCode}：保険の価格が薬価より高い" }
            }
        }
        val records = rows.map {
            LongListedMedicine(
                0, medicines.getValue(it.medicineCode).id, it.highestGenericPrice.yen(), it.halfDifference.yen(), it.insuredPrice.yen(), effectiveFrom,
            )
        }
        apply(LongListedMedicineTable, longListedTimeline(MedicineCodes()), records, effectiveFrom, { it }) { it in abolishedCodes }
        return LongListedMedicineTable.listAll().filter { effectiveFrom in Period(it.effectiveFrom, it.effectiveTo) }
    }

    /** 重複、重なり、抜けを検査し（A2）、古い内容に終了日を付けてから新しい内容を入れる */
    private fun <R : Any, K : Any> apply(
        table: RecordTable<R>, timeline: Timeline<R, K>, incoming: List<R>, from: LocalDate, describe: (K) -> String, isAbolished: (K) -> Boolean,
    ) {
        val existing = table.listAll()
        val key = { record: R -> timeline.currentOn(listOf(record), from).keys.single() }
        val keys = incoming.map(key)
        val current = timeline.currentOn(existing, from.minusDays(1))
        val restarting = timeline.currentOn(existing, from).filterKeys { it !in current }
        val sameDay = timeline.currentOn(existing, from).filter { (k, record) -> current[k] != record }
        validate {
            check(incoming.isNotEmpty()) { "内容を入力する" }
            keys.duplicatesBy { it }.forEach { add("${describe(it)}：同じものが 2 件以上ある") }
            timeline.overlapping(existing, incoming, from).forEach { add("${describe(it)}：より後に始まる内容と期間が重なる") }
            if (from <= AppClock.today()) sameDay.keys.intersect(keys.toSet()).forEach { add("${describe(it)}：$from からの内容は、すでに使われているので重ねられない") }
            (current.keys + restarting.keys - keys.toSet()).filterNot(isAbolished).forEach { add("${describe(it)}：いま有効な内容が抜けている") }
        }
        timeline.end(current.filterKeys { isAbolished(it) && it !in keys }.values.toList(), from)
        timeline.replace(existing, incoming, from)
    }

    private fun medicinesOn(codes: List<String>, on: LocalDate): Map<String, MedicineMaster> {
        val found = MedicineMasterTable.listAll().filter { it.code in codes && on in Period(it.validFrom, it.validTo) }.associateBy { it.code }
        validate { (codes.toSet() - found.keys).forEach { add("$it：$on に有効な医薬品がマスターにない") } }
        return found
    }

    private fun storeIndications(medicineId: Long, indications: List<OtcExemptIndicationInput>) {
        val existing = OtcExemptIndicationTable.list { OtcExemptIndicationTable.otcSimilarMedicineId eq medicineId }
        for (input in indications) {
            val disease = input.diseaseCode?.let { code ->
                DiseaseMasterTable.list { DiseaseMasterTable.code eq code }.firstOrNull() ?: reject("病名のコードがマスターにない：$code")
            }
            if (existing.none { it.indication == input.indication && it.diseaseMasterId == disease?.id }) {
                OtcExemptIndicationTable.add(OtcExemptIndication(0, medicineId, input.indication, disease?.id))
            }
        }
    }
}
