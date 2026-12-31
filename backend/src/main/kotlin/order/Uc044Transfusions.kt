package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.contains
import com.sunlightjetrans.kurasecon.medi.common.isTimeOfDay
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.karte.PatientFile
import com.sunlightjetrans.kurasecon.medi.karte.PatientFileTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.SessionStatus
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.notInList
import org.jetbrains.exposed.v1.jdbc.select

@GraphQLDescription("輸血。開始日が予定日になる")
data class TransfusionInput(
    @GraphQLDescription("採用薬の血液製剤。facilityMedicines の bloodKind があるもの") val facilityMedicineId: Long,
    @GraphQLDescription("単位数") val units: Int,
    @GraphQLDescription("予定時刻。「09:00」の形") val scheduledTime: String,
    @GraphQLDescription("血液型が確定しているか。医師が確認して入れる") val isBloodTypeConfirmed: Boolean,
    @GraphQLDescription("保存した同意書") val consentFileId: Long? = null,
    @GraphQLDescription("緊急の理由。緊急のときに入れる（A2）") val emergencyReason: String? = null,
) : OrderInput {
    override fun checkContent(date: LocalDate, problems: Problems) {
        product(date, problems)
    }

    private fun product(date: LocalDate, problems: Problems): FacilityMedicine {
        val product = facilityMedicineMaster.requireUsable(facilityMedicineId, date)
        val unitsPerBag = product.bloodUnitsPerBag ?: reject("「${product.name}」は血液製剤ではありません。採用薬の血液製剤から選んでください")
        problems.check(units in 1..99) { "単位数は 1 から 99 までです" }
        problems.check(units % unitsPerBag == 0, "BR-264") { "「${product.name}」は 1 袋が $unitsPerBag 単位です。単位数は $unitsPerBag の倍数にしてください" }
        return product
    }

    override fun plan(context: OrderContext, problems: Problems): OrderPlan {
        val isEmergency = emergencyReason != null
        val product = product(context.masterDate, problems)
        problems.check(context.session == null || context.session.status == SessionStatus.診察中) { "外来の輸血は、診察中の患者だけに出せます" }
        problems.check(context.date != null && isTimeOfDay(scheduledTime)) { "予定日と、「09:00」の形の予定時刻を入力してください" }
        problems.check(!isEmergency || emergencyReason.isNotBlank()) { "緊急の理由を入力してください" }
        problems.check(consentFileId == null || PatientFileTable.get(consentFileId).patientId == context.patient.id) { "ほかの患者の同意書です" }
        if (!isEmergency) {
            if (!isBloodTypeConfirmed) context.warn("血液型が確定していません。先に血液型検査をオーダーしてください（BR-111）")
            if (consentFileId == null) context.warn("同意書が保存されていません（BR-110）")
        }
        return OrderPlan(OrderKind.輸血, context.date) { orderId ->
            TransfusionOrderDetailTable.add(TransfusionOrderDetail(0, orderId, product.id, product.name.take(100), units, isBloodTypeConfirmed, isEmergency, consentFileId, scheduledTime, emergencyReason?.trim()))
        }
    }
}

data class TransfusionContent(
    val detail: TransfusionOrderDetail,
    @GraphQLDescription("選んだ血液製剤。一覧から選ぶ前のオーダーは空") val medicine: FacilityMedicine?,
    @GraphQLDescription("袋の数（BR-264）。一覧から選ぶ前のオーダーは空") val bags: Int?,
    @GraphQLDescription("実施までに手配すること（BR-111）") val arrangements: List<String> = listOf("実施するときに、二人で照合する", "開始した後に、患者を観察する"),
) : OrderContent

@GraphQLDescription("輸血の前に確かめること")
data class TransfusionReadiness(
    @GraphQLDescription("これまでの輸血で、血液型の確定を確認しているか") val wasBloodTypeConfirmed: Boolean,
    @GraphQLDescription("保存されている同意書") val consentFiles: List<PatientFile>,
)

object Transfusions {
    private const val CONSENT = "同意書"

    fun of(orderIds: List<Long>): Map<Long, TransfusionContent> {
        val details = TransfusionOrderDetailTable.list { TransfusionOrderDetailTable.orderId inList orderIds }
        val medicines = FacilityMedicineTable.listByIds(details.mapNotNull { it.facilityMedicineId }.distinct())
        return details.associate { detail ->
            val medicine = medicines[detail.facilityMedicineId]
            detail.orderId to TransfusionContent(detail, medicine, medicine?.bloodUnitsPerBag?.let { detail.units / it })
        }
    }

    fun readiness(patientId: Long): TransfusionReadiness {
        PatientTable.get(patientId)
        val wasConfirmed = !TransfusionOrderDetailTable.join(OrderTable, JoinType.INNER, TransfusionOrderDetailTable.orderId, OrderTable.id).select(TransfusionOrderDetailTable.id)
            .where { (OrderTable.patientId eq patientId) and (OrderTable.status notInList Orders.CLOSED) and (TransfusionOrderDetailTable.bloodTypeConfirmed eq true) }.limit(1).empty()
        val files = PatientFileTable.list { (PatientFileTable.patientId eq patientId) and (PatientFileTable.title contains CONSENT) }
        return TransfusionReadiness(wasConfirmed, files.sortedByDescending { it.uploadedAt })
    }
}

class TransfusionQuery : Query {
    @GraphQLDescription("UC-044：血液型の確定と、同意書の保存を確かめる")
    fun transfusionReadiness(patientId: Long): TransfusionReadiness = Transfusions.readiness(patientId)
}

class TransfusionMutation : Mutation {
    @GraphQLDescription("UC-044：輸血をオーダーする")
    fun orderTransfusion(header: OrderHeaderInput, input: TransfusionInput): OrderView = OrderViews.of(Orders.place(header, input))
}
