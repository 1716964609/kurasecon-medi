package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.order.AccountingRequestContent
import com.sunlightjetrans.kurasecon.medi.order.ImagingContent
import com.sunlightjetrans.kurasecon.medi.order.Injection
import com.sunlightjetrans.kurasecon.medi.order.LabTestContent
import com.sunlightjetrans.kurasecon.medi.order.MealContent
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMaster
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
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
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.notInList

/** 入院中に行った、または予定している治療の一つ。分岐を決めるために、定義表のコードと照らし合わせる */
data class DpcTreatment(val name: String, val codes: Set<String>, val category: String, val isBundled: Boolean) {
    val isSurgery get() = category.take(2) == "50"
    fun matches(pattern: String) = codes.any { DpcCodes.matches(pattern, it) }
}

/** DPC の点数に含まれるもの（保医発0318第4号 第3の1(3)） */
object DpcScope {
    private val BUNDLED = setOf("2", "3", "4", "6", "7", "9")

    /** 国のマスターの DPC 適用区分に従う。区分がなければ、投薬、注射、処置、検査、画像診断、入院料を含まれるものとする */
    fun isBundled(procedure: MedicalProcedureMaster): Boolean = procedure.isDpcBundled ?: isBundled(procedure.categoryCode)

    fun isBundled(categoryCode: String): Boolean = categoryCode.take(1) in BUNDLED
}

object DpcTreatments {
    /** 医師がまだ承認していないものと、取り消したものは除く */
    fun of(hospitalizationIds: Collection<Long>): List<DpcTreatment> {
        val excluded = Orders.CLOSED + OrderStatus.未承認
        val views = OrderViews.of(OrderTable.list { (OrderTable.hospitalizationId inList hospitalizationIds) and (OrderTable.status notInList excluded) })
        val procedures = MedicalProcedureMasterTable.listByIds(views.flatMap(::procedureIdsOf))
        return views.flatMap { treatmentsOf(it, procedures) }.distinct()
    }

    private fun procedureIdsOf(view: OrderView): List<Long> = when (val content = view.content) {
        is LabTestContent -> content.billedTests.mapNotNull { it.medicalProcedureMasterId }
        is AccountingRequestContent -> content.items.mapNotNull { it.item.medicalProcedureMasterId }
        else -> emptyList()
    }

    private fun treatmentsOf(view: OrderView, procedures: Map<Long, MedicalProcedureMaster>): List<DpcTreatment> = when (val content = view.content) {
        // 退院時処方は、投入した医療資源に含めず、薬剤料を別に算定する（保医発0318第4号 第3の1(11)）
        is Prescription -> medicinesOf(content.rps.filter { it.rp.prescriptionType != OrderRpPrescriptionType.退院時 }, Categories.INTERNAL, true) +
            medicinesOf(content.rps.filter { it.rp.prescriptionType == OrderRpPrescriptionType.退院時 }, Categories.INTERNAL, false).map { it.copy(codes = emptySet()) }
        is Injection -> medicinesOf(content.rps, Categories.INJECTION, true)
        is LabTestContent -> procedureIdsOf(view).map { treatmentOf(procedures.getValue(it)) }
        is PhysiologicalContent -> content.items.map { treatmentOf(it.procedure) }
        is AccountingRequestContent -> requestedItemsOf(content, procedures)
        is ImagingContent, is RehabilitationContent, is MealContent, is TransfusionContent -> emptyList()
    }

    private fun medicinesOf(rps: List<RpView>, category: String, isBundled: Boolean) =
        rps.flatMap { it.items }.map { DpcTreatment(it.name, setOf(it.code), category, isBundled) }

    private fun treatmentOf(procedure: MedicalProcedureMaster) =
        DpcTreatment(procedure.name, setOfNotNull(procedure.code, procedure.sectionCode), procedure.categoryCode, DpcScope.isBundled(procedure))

    /** 薬と器材は、一緒に依頼した行為と同じ扱いにする。行為がなければ、処置の薬として含まれるものとする */
    private fun requestedItemsOf(content: AccountingRequestContent, procedures: Map<Long, MedicalProcedureMaster>): List<DpcTreatment> {
        val main = content.items.firstNotNullOfOrNull { it.item.medicalProcedureMasterId }?.let(procedures::getValue)
        return content.items.mapNotNull { view ->
            val item = view.item
            when {
                item.medicalProcedureMasterId != null -> treatmentOf(procedures.getValue(item.medicalProcedureMasterId))
                item.nonInsuredServiceId != null -> null
                else -> DpcTreatment(view.name, setOfNotNull(view.code), Categories.TREATMENT, main == null || DpcScope.isBundled(main))
            }
        }
    }
}
