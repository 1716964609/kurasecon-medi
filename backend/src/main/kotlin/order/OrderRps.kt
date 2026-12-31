package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.isValidOn
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.inList

@GraphQLDescription("1 日の中の、1 回の投与。時刻か時点のどちらかを入れる")
data class RpTimingInput(val scheduledTime: String? = null, val timing: OrderRpTimingTiming? = null)

@GraphQLDescription("Rp の中の薬品または器材。施設薬剤、医薬品コード、器材コードのうち、一つだけを入れる")
data class RpItemInput(
    val facilityMedicineId: Long? = null,
    @GraphQLDescription("国のマスターのコード。セットで使う。その薬の、最初に登録した施設薬剤になる") val medicineCode: String? = null,
    val equipmentCode: String? = null,
    @GraphQLDescription("用量") val dose: BigDecimal,
    @GraphQLDescription("単位。省けば、施設薬剤または器材の単位") val unit: String? = null,
    val billingQuantity: BigDecimal? = null,
    @GraphQLDescription("持参薬") val isBroughtIn: Boolean = false,
    @GraphQLDescription("病棟の配置薬") val isWardStock: Boolean = false,
    @GraphQLDescription("「変更不可」か「患者希望」の一方だけを選べる（BR-079）") val genericSubstitution: OrderRpItemGenericSubstitution? = null,
    @GraphQLDescription("変更不可の理由（A4）") val noSubstitutionReason: OrderRpItemNoSubstitutionReason? = null,
    @GraphQLDescription("医療上必要な理由") val selectedTreatmentReason: String? = null,
    @GraphQLDescription("自由コメント。一包化などを書く（BR-085）") val comment: String? = null,
    @GraphQLDescription("自由コメントを処方箋の備考欄に印字するか（BR-085）") val isCommentPrinted: Boolean = false,
    @GraphQLDescription("処方の対象薬で、一部保険外療養の判断（UC-035）。後から入力してもよい") val otcJudgement: OtcJudgementInput? = null,
)

data class RpItemView(
    val item: OrderRpItem,
    val name: String,
    @GraphQLDescription("国のマスターのコード") val code: String,
    val isNarcotic: Boolean,
    @GraphQLDescription("一部保険外療養の、最後の判断（UC-035）") val otcSimilarJudgement: OtcSimilarJudgement?,
)

data class RpView(val rp: OrderRp, val usageName: String?, val timings: List<OrderRpTiming>, val items: List<RpItemView>)

/** 使える薬。国のマスターは、その日に有効な版のもの */
class OrderedItem(val input: RpItemInput, val facility: FacilityMedicine?, val medicine: MedicineMaster?, val equipment: EquipmentMaster?) {
    val name get() = facility?.name ?: equipment!!.name
    val unit get() = input.unit?.ifBlank { null } ?: facility?.unit ?: equipment!!.unit ?: ""
    fun toRecord(rpId: Long, substitution: OrderRpItemGenericSubstitution?) = OrderRpItem(
        0, rpId, facility?.id, equipment?.id, input.dose, unit, input.billingQuantity, input.isBroughtIn, input.isWardStock, substitution,
        input.noSubstitutionReason, input.selectedTreatmentReason, input.comment?.ifBlank { null }, input.isCommentPrinted,
    )
}

/** 処方と注射に共通する Rp の部分 */
object OrderRps {
    /** 薬品と器材を、まとめて調べる。使えないものは問題として残す */
    fun resolve(problems: Problems, inputs: List<RpItemInput>, date: LocalDate): Map<RpItemInput, OrderedItem> {
        val codes = inputs.mapNotNull { it.medicineCode }.toSet()
        val idsOfCodes = MedicineMasterTable.list { MedicineMasterTable.code inList codes }.associate { it.id to it.code }
        val byCode = FacilityMedicineTable.list {
            (FacilityMedicineTable.medicineMasterId inList idsOfCodes.keys) and isValidOn(FacilityMedicineTable.validFrom, FacilityMedicineTable.validTo, date)
        }.groupBy { idsOfCodes.getValue(it.medicineMasterId) }.mapValues { it.value.first() }
        val byId = FacilityMedicineTable.listByIds(inputs.mapNotNull { it.facilityMedicineId })
        val facilities = byId.values + byCode.values
        val codeOf = MedicineMasterTable.listByIds(facilities.map { it.medicineMasterId }).mapValues { it.value.code }
        val medicines = NationalMasterLookup.medicinesOn(codeOf.values, date)
        val equipment = NationalMasterLookup.equipmentOn(inputs.mapNotNull { it.equipmentCode }, date)
        return inputs.distinct().mapNotNull { input ->
            val given = listOfNotNull(input.facilityMedicineId, input.medicineCode, input.equipmentCode)
            val facility = input.facilityMedicineId?.let(byId::get)?.takeIf { (it.validFrom == null || it.validFrom <= date) && (it.validTo == null || it.validTo >= date) }
                ?: input.medicineCode?.let(byCode::get)
            val medicine = facility?.let { medicines[codeOf[it.medicineMasterId]] }
            val tool = input.equipmentCode?.let(equipment::get)
            problems.check(input.dose.signum() > 0) { "用量は 0 より大きくしてください" }
            problems.check(input.dose.stripTrailingZeros().scale() <= 5) { "用量は小数 5 桁までにしてください" }
            when {
                given.size != 1 -> null.also { problems.add("薬品か器材を一つ選んでください") }
                medicine == null && tool == null -> null.also { problems.add("$date に使えない薬品または器材があります：${given.single()}") }
                else -> input to OrderedItem(input, facility, medicine, tool)
            }
        }.toMap()
    }

    /** BR-080 */
    fun checkNarcotics(problems: Problems, items: Collection<OrderedItem>, context: OrderContext) {
        if (items.none { it.medicine?.isNarcotic == true }) return
        problems.check(actor().isDoctor, "BR-080") { "麻薬は、職員が代行入力できません" }
        problems.check(!context.doctor.narcoticLicenseNumber.isNullOrBlank(), "BR-080") { "麻薬施用者免許番号を登録した医師だけが、麻薬をオーダーできます" }
    }

    fun checkTimings(problems: Problems, timings: List<RpTimingInput>, max: Int) {
        problems.check(timings.size <= max) { "1 日の投与は $max 回までです" }
        problems.check(timings.all { it.scheduledTime != null || it.timing != null }) { "投与の時刻か時点を入力してください" }
        problems.check(timings.mapNotNull { it.scheduledTime }.all { TIME.matches(it) && runCatching { LocalTime.parse(it) }.isSuccess }) { "時刻は「09:00」の形で入力してください" }
    }

    fun store(rp: OrderRp, timings: List<RpTimingInput>, items: (Long) -> List<OrderRpItem>): OrderRp {
        val saved = OrderRpTable.add(rp)
        OrderRpTimingTable.addAll(timings.mapIndexed { i, it -> OrderRpTiming(0, saved.id, i + 1, it.scheduledTime, it.timing) })
        OrderRpItemTable.addAll(items(saved.id))
        return saved
    }

    /** 隔日投与では、間に空ける日数の分だけ長くなる */
    fun lastDay(start: LocalDate, days: Int, intervalDays: Int?): LocalDate = start.plusDays((days - 1L) * ((intervalDays ?: 0) + 1))

    /** Rp の最後の日。中止したときは、その前の日 */
    fun endOf(kind: OrderKind, rp: OrderRp, start: LocalDate): LocalDate? {
        val end = rp.days?.let { if (kind == OrderKind.注射) start.plusDays(it - 1L) else lastDay(start, it, rp.intervalDays) }
        return listOfNotNull(end, rp.discontinuedFrom?.minusDays(1)).minOrNull()
    }

    fun of(orderIds: List<Long>): Map<Long, List<RpView>> {
        val rps = OrderRpTable.list { OrderRpTable.orderId inList orderIds }.sortedBy { it.rpNumber }
        val ids = rps.map { it.id }
        val timings = OrderRpTimingTable.list { OrderRpTimingTable.orderRpId inList ids }.sortedBy { it.timingNumber }.groupBy { it.orderRpId }
        val items = OrderRpItemTable.list { OrderRpItemTable.orderRpId inList ids }
        val facilities = FacilityMedicineTable.listByIds(items.mapNotNull { it.facilityMedicineId })
        val medicines = MedicineMasterTable.listByIds(facilities.values.map { it.medicineMasterId })
        val equipment = EquipmentMasterTable.listByIds(items.mapNotNull { it.equipmentMasterId })
        val usages = DosageUsageTable.listByIds(rps.mapNotNull { it.dosageUsageId })
        val judgements = OtcSimilars.latestOf(items.map { it.id })
        val views = items.map { item ->
            val facility = item.facilityMedicineId?.let(facilities::getValue)
            val medicine = facility?.let { medicines.getValue(it.medicineMasterId) }
            val tool = item.equipmentMasterId?.let(equipment::getValue)
            RpItemView(item, facility?.name ?: tool!!.name, medicine?.code ?: tool!!.code, medicine?.isNarcotic ?: false, judgements[item.id])
        }.groupBy { it.item.orderRpId }
        val byOrder = rps.groupBy({ it.orderId }) { rp -> RpView(rp, rp.dosageUsageId?.let { usages.getValue(it).name }, timings[rp.id].orEmpty(), views[rp.id].orEmpty()) }
        return orderIds.associateWith { byOrder[it].orEmpty() }
    }

    private val TIME = Regex("[0-2][0-9]:[0-5][0-9]")
}
