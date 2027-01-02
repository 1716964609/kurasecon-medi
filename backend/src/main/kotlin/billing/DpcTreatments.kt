package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.order.AccountingRequestContent
import com.sunlightjetrans.kurasecon.medi.order.ImagingContent
import com.sunlightjetrans.kurasecon.medi.order.Injection
import com.sunlightjetrans.kurasecon.medi.order.LabTestContent
import com.sunlightjetrans.kurasecon.medi.order.MealContent
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMaster
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterItemKind
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterPointType
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import com.sunlightjetrans.kurasecon.medi.order.MedicineMasterTable
import com.sunlightjetrans.kurasecon.medi.order.OrderRpPrescriptionType
import com.sunlightjetrans.kurasecon.medi.order.OrderStatus
import com.sunlightjetrans.kurasecon.medi.order.OrderTable
import com.sunlightjetrans.kurasecon.medi.order.OrderView
import com.sunlightjetrans.kurasecon.medi.order.OrderViews
import com.sunlightjetrans.kurasecon.medi.order.Orders
import com.sunlightjetrans.kurasecon.medi.order.PhysiologicalContent
import com.sunlightjetrans.kurasecon.medi.order.Prescription
import com.sunlightjetrans.kurasecon.medi.order.RehabilitationContent
import com.sunlightjetrans.kurasecon.medi.order.RpView
import com.sunlightjetrans.kurasecon.medi.order.TransfusionContent
import java.math.BigDecimal
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.notInList

/** 入院中に行った、または予定している治療の一つ。分岐を決めるために、定義表のコードと照らし合わせる。[medicineCode] は、薬価基準収載医薬品コード */
data class DpcTreatment(val name: String, val codes: Set<String>, val category: String, val isBundled: Boolean, val medicineCode: String? = null) {
    /** 手術等管理料（K914～K917-5）と輸血管理料（K920-2）は、手術に数えない（保医発0318第4号 第2の3(8)） */
    val isSurgery get() = category.take(2) == "50" && codes.none(MANAGEMENT::matches)
    fun matches(pattern: String) = codes.any { DpcCodes.matches(pattern, it) }

    private companion object {
        val MANAGEMENT = Regex("K91[4-7](-\\d+)?|K920-2.*")
    }
}

/** DPC の点数に含まれるもの（保医発0318第4号 第3の1(3)） */
object DpcScope {
    private val BUNDLED = setOf("2", "3", "4", "6", "7", "9")
    private const val TREATMENT = "4"

    /** 第 9 部 処置の「ギプス」 */
    private val CASTS = SectionRanges("J122～J129-4")
    private val MAX_BUNDLED_CAST = BigDecimal(1000)

    /** 国のマスターの DPC 適用区分に従う。区分がなければ、投薬、注射、処置、検査、画像診断、入院料を含まれるものとする */
    fun isBundled(procedure: MedicalProcedureMaster): Boolean = procedure.isDpcBundled ?: isBundled(procedure.categoryCode)

    /**
     * 一緒に算定する行為 [together] も見て決める。処置の加算と減算は、元の処置と同じ扱いにする。ギプスは、シャーレとして使った
     * ときなどの「100 分の 20」で 1,000 点より少なくなれば、含まれるものとする（疑義解釈 その 2 DPC 問 6-20、6-21。BR-532）
     */
    fun isBundled(procedure: MedicalProcedureMaster, together: List<MedicalProcedureMaster>): Boolean {
        if (procedure.categoryCode.take(1) != TREATMENT) return isBundled(procedure)
        val base = together.firstOrNull { it.categoryCode.take(1) == TREATMENT && it.itemKind == MedicalProcedureMasterItemKind.基本 } ?: return isBundled(procedure)
        val target = if (procedure.itemKind == MedicalProcedureMasterItemKind.基本) procedure else base
        if (isBundled(target)) return true
        val reductions = together.filter { it.pointType == MedicalProcedureMasterPointType.割合減算 }
        if (reductions.isEmpty() || target.sectionCode?.let { it in CASTS } != true) return false
        return reductions.fold(target.points) { points, it -> points * (BigDecimal.ONE - it.points.movePointLeft(2)) } < MAX_BUNDLED_CAST
    }

    fun isBundled(categoryCode: String): Boolean = categoryCode.take(1) in BUNDLED
}

object DpcTreatments {
    /** 医師がまだ承認していないものと、取り消したものは除く */
    fun of(hospitalizationIds: Collection<Long>): List<DpcTreatment> {
        val excluded = Orders.CLOSED + OrderStatus.未承認
        val views = OrderViews.of(OrderTable.list { (OrderTable.hospitalizationId inList hospitalizationIds) and (OrderTable.status notInList excluded) })
        val procedures = MedicalProcedureMasterTable.listByIds(views.flatMap(::procedureIdsOf))
        val treatments = views.flatMap { treatmentsOf(it, procedures) }.distinct()
        val medicines = treatments.filter { it.medicineCode != null }.mapNotNull { it.medicineCode }.toSet()
        val listCodes = if (medicines.isEmpty()) emptyMap() else MedicineMasterTable.list { MedicineMasterTable.code inList medicines }.mapNotNull { row -> row.listCode?.let { row.code to it } }.toMap()
        return treatments.map { it.copy(medicineCode = it.medicineCode?.let(listCodes::get)) }.distinct()
    }

    private fun procedureIdsOf(view: OrderView): List<Long> = when (val content = view.content) {
        is LabTestContent -> content.billedTests.mapNotNull { it.medicalProcedureMasterId }
        is AccountingRequestContent -> content.items.mapNotNull { it.item.medicalProcedureMasterId }
        else -> emptyList()
    }

    private fun treatmentsOf(view: OrderView, procedures: Map<Long, MedicalProcedureMaster>): List<DpcTreatment> = when (val content = view.content) {
        // 退院時処方は、投入した医療資源に含めず、薬剤料を別に算定する（保医発0318第4号 第3の1(11)）
        is Prescription -> medicinesOf(content.rps.filter { it.rp.prescriptionType != OrderRpPrescriptionType.退院時 }, Categories.INTERNAL, true) +
            medicinesOf(content.rps.filter { it.rp.prescriptionType == OrderRpPrescriptionType.退院時 }, Categories.INTERNAL, false).map { it.copy(codes = emptySet(), medicineCode = null) }
        is Injection -> medicinesOf(content.rps, Categories.INJECTION, true)
        is LabTestContent -> procedureIdsOf(view).map { treatmentOf(procedures.getValue(it)) }
        is PhysiologicalContent -> content.items.map { treatmentOf(it.procedure) }
        is AccountingRequestContent -> requestedItemsOf(content, procedures)
        is RehabilitationContent -> listOf(DpcTreatment("リハビリテーション", setOf("H"), Categories.OTHER, false))
        is TransfusionContent -> listOf(DpcTreatment(content.medicine?.name ?: "輸血", setOf("K920"), Categories.TRANSFUSION, false))
        is ImagingContent, is MealContent -> emptyList()
    }

    private fun medicinesOf(rps: List<RpView>, category: String, isBundled: Boolean) =
        rps.flatMap { it.items }.map { DpcTreatment(it.name, setOf(it.code), category, isBundled, it.code) }

    private fun treatmentOf(procedure: MedicalProcedureMaster) =
        DpcTreatment(procedure.name, setOfNotNull(procedure.code, procedure.sectionCode, procedure.sectionCode?.let { section -> procedure.itemNumber?.let { section + it } }), procedure.categoryCode, DpcScope.isBundled(procedure))

    /** 薬と器材は、一緒に依頼した行為と同じ扱いにする。行為がなければ、処置の薬として含まれるものとする */
    private fun requestedItemsOf(content: AccountingRequestContent, procedures: Map<Long, MedicalProcedureMaster>): List<DpcTreatment> {
        val main = content.items.firstNotNullOfOrNull { it.item.medicalProcedureMasterId }?.let(procedures::getValue)
        return content.items.mapNotNull { view ->
            val item = view.item
            when {
                item.medicalProcedureMasterId != null -> treatmentOf(procedures.getValue(item.medicalProcedureMasterId))
                item.nonInsuredServiceId != null -> null
                // 手術中に使った薬は、化学療法などに数えない（保医発0318第4号 第2の3(5)①）
                else -> DpcTreatment(view.name, setOfNotNull(view.code), Categories.TREATMENT, main == null || DpcScope.isBundled(main), view.code.takeIf { main == null || !treatmentOf(main).isSurgery })
            }
        }
    }
}
