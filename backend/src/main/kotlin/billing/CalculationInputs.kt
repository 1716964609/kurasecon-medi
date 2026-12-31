package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.isValidOn
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.order.NonInsuredServiceTable
import java.math.BigDecimal
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.inList

/** 会計の項目の入力。外来と入院に共通 */
object CalculationInputs {
    fun checkUnit(times: Int, categoryCode: String?) = validate {
        check(times in 1..999) { "回数は 1～999 にしてください" }
        check(categoryCode == null || Regex("[1-9][0-9]").matches(categoryCode)) { "診療識別は 2 桁の数字にしてください" }
    }

    fun checkQuantity(quantity: BigDecimal) {
        if (quantity.signum() <= 0 || quantity > BigDecimal(99999) || quantity.stripTrailingZeros().scale() > 5) reject("数量は 0 より大きく 99999 以下で、小数 5 桁までにしてください")
    }

    /** 保険外の費用は、保険の点数と分けて計算する */
    fun requireSeparate(category: String, items: List<CalculationItem>) {
        if (items.any { (it.nonInsuredServiceId != null) != (category == Categories.NON_INSURED) }) reject("保険の項目と保険外の費用は、別の算定単位にしてください")
    }

    fun categoryOf(item: CalculationItem): String {
        val masters = ItemMasters.of(listOf(item))
        return when {
            item.nonInsuredServiceId != null -> Categories.NON_INSURED
            item.accidentFeeItemId != null -> Categories.of(masters.feeOf(item)!!.categoryCode)
            item.medicalProcedureMasterId != null -> Categories.of(masters.procedureOf(item)!!.categoryCode)
            else -> reject("診療識別を選んでください")
        }
    }

    /** 診療日に使えるマスターを選び、手で足す項目にする */
    fun resolve(work: AccountingWork, inputs: List<CalculationItemInput>): List<CalculationItem> {
        val procedures = work.catalog.proceduresOn(inputs.mapNotNull { it.procedureCode }, work.date)
        val medicines = work.catalog.medicinesOn(inputs.mapNotNull { it.medicineCode }, work.date)
        val equipment = work.catalog.equipmentOn(inputs.mapNotNull { it.equipmentCode }, work.date)
        val comments = CommentMasterTable.list { CommentMasterTable.code inList inputs.mapNotNull { it.commentCode } }.associateBy { it.code }
        val services = NonInsuredServiceTable.listByIds(inputs.mapNotNull { it.nonInsuredServiceId }).filterValues { work.date in Period(it.validFrom, it.validTo) }
        val fees = AccidentFeeItemTable.list { (AccidentFeeItemTable.code inList inputs.mapNotNull { it.accidentFeeCode }) and isValidOn(AccidentFeeItemTable.validFrom, AccidentFeeItemTable.validTo, work.date) }.associateBy { it.code }
        validate {
            check(inputs.isNotEmpty()) { "項目を一つ以上選んでください" }
            for (input in inputs) {
                val given = listOfNotNull(input.procedureCode, input.medicineCode, input.equipmentCode, input.commentCode, input.nonInsuredServiceId?.toString(), input.accidentFeeCode)
                check(given.size == 1) { "項目を一つ選んでください" }
                val isFound = input.procedureCode in procedures || input.medicineCode in medicines || input.equipmentCode in equipment || input.commentCode in comments || input.nonInsuredServiceId in services || input.accidentFeeCode in fees
                check(given.size != 1 || isFound) { "${work.date} に使えない項目です：${given.single()}" }
                check(input.commentCode?.let(comments::get)?.needsValue != true || !input.commentValue.isNullOrBlank()) { "コメント「${comments[input.commentCode]?.text}」に記入する値を入力してください" }
                checkPrice(input, fees[input.accidentFeeCode])
            }
        }
        return inputs.map {
            checkQuantity(it.quantity)
            CalculationItem(
                0, 0, it.procedureCode?.let(procedures::getValue)?.id, it.medicineCode?.let(medicines::getValue)?.id, it.equipmentCode?.let(equipment::getValue)?.id,
                it.commentCode?.let(comments::getValue)?.id, it.nonInsuredServiceId, null, it.accidentFeeCode?.let(fees::getValue)?.let { fee -> priceOf(fee, it.unitPrice) }, it.quantity, it.commentValue?.ifBlank { null }, null, false, CalculationItemOrigin.手動,
                accidentFeeItemId = it.accidentFeeCode?.let(fees::getValue)?.id,
            )
        }
    }

    /** 上限のある項目には、実際の額が要る（BR-301） */
    private fun Problems.checkPrice(input: CalculationItemInput, fee: AccidentFeeItem?) {
        check(input.unitPrice == null || fee?.isUpperLimit == true) { "実際の額は、上限のある項目にだけ入力してください" }
        if (fee?.isUpperLimit != true) return
        check(input.unitPrice != null) { "「${fee.name}」の実際の額を入力してください" }
        check(input.unitPrice == null || input.unitPrice.signum() >= 0 && input.unitPrice.stripTrailingZeros().scale() <= 0) { "実際の額は、1 円の単位で入力してください" }
        if (input.unitPrice != null && input.unitPrice > fee.value) add("「${fee.name}」は ${fee.value.toBigInteger()} 円までです", "BR-301")
    }

    private fun priceOf(fee: AccidentFeeItem, actual: BigDecimal?): BigDecimal? = if (fee.valueType == AccidentFeeItemValueType.点数) null else actual ?: fee.value

    /** 前に算定した項目を、診療日に有効な版のマスターに置き換える */
    fun renewed(work: AccountingWork, items: List<CalculationItem>): List<CalculationItem> {
        val masters = ItemMasters.of(items)
        val procedures = work.catalog.proceduresOn(masters.procedures.values.map { it.code }, work.date)
        val medicines = work.catalog.medicinesOn(masters.medicines.values.map { it.code }, work.date)
        val equipment = work.catalog.equipmentOn(masters.equipment.values.map { it.code }, work.date)
        val fees = AccidentFeeItemTable.list { (AccidentFeeItemTable.code inList masters.accidentFees.values.map { it.code }) and isValidOn(AccidentFeeItemTable.validFrom, AccidentFeeItemTable.validTo, work.date) }.associateBy { it.code }
        val renewed = items.map { item ->
            val code = masters.originalCodeOf(item)
            when {
                item.medicalProcedureMasterId != null -> procedures[code]?.let { item.copy(medicalProcedureMasterId = it.id, accidentFeeItemId = null, unitPrice = null) }
                item.medicineMasterId != null -> medicines[code]?.let { item.copy(medicineMasterId = it.id) }
                item.equipmentMasterId != null -> equipment[code]?.let { item.copy(equipmentMasterId = it.id) }
                item.nonInsuredServiceId != null -> item.takeIf { masters.services.getValue(it.nonInsuredServiceId!!).let { service -> work.date in Period(service.validFrom, service.validTo) } }
                // 上限のある項目は、前に入れた額を使う
                item.accidentFeeItemId != null && item.mealFeeId == null -> fees[masters.codeOf(item)]?.let { fee -> item.copy(accidentFeeItemId = fee.id, unitPrice = priceOf(fee, item.unitPrice?.min(fee.value)?.takeIf { fee.isUpperLimit })) }
                else -> item
            }
        }
        val missing = items.zip(renewed).filter { it.second == null }.map { masters.nameOf(it.first) }.distinct()
        if (missing.isNotEmpty()) reject("${work.date} に使えない項目です：${missing.joinToString("、")}")
        return renewed.filterNotNull()
    }
}
