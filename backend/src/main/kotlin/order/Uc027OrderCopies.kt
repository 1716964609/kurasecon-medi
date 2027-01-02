package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable

/** UC-027 A2：過去のオーダーを、今日の分に複製する。今日のマスターと規則で、初めから確かめ直す */
object OrderCopies {
    fun copy(orderId: Long, header: OrderHeaderInput): Order {
        val session = SessionTable.get(header.sessionId ?: reject("外来の受付を選んでください"))
        val source = OrderTable.get(orderId)
        if (source.patientId != session.patientId) reject("ほかの患者のオーダーは複製できません")
        return Orders.place(header.copy(note = header.note ?: source.note), inputOf(OrderViews.of(source)))
    }

    /** 中止した日、実施の記録、そのときだけの確認（一部保険外療養の判断、輸血の同意など）は引き継がない */
    private fun inputOf(view: OrderView): OrderInput = when (val content = view.content) {
        is Prescription -> PrescriptionInput(
            content.rps.first().rp.dispensing!!, refillCount = view.order.refillCount,
            rps = content.rps.map { (rp, _, timings, items) ->
                PrescriptionRpInput(
                    rp.dosageForm, rp.dosageUsageId, rp.usageNote, rp.isAsNeeded, rp.days, rp.repeatCount, rp.intervalDays, rp.isExcludedFromPolypharmacy, rp.dispensingInstruction, rp.bodySite,
                    rp.excessReason, timings.map(::timingOf), items.map(::itemOf),
                )
            },
        )
        is Injection -> InjectionInput(
            content.rps.first().rp.days ?: 1,
            content.rps.map { (rp, _, timings, items) ->
                InjectionRpInput(rp.injectionTechnique, rp.infusionRate, rp.usageNote, rp.intervalDays, rp.isSlidingScale, timings.map(::timingOf), items.map(::itemOf))
            },
        )
        is LabTestContent -> LabTestOrderInput(content.items.map { LabTestOrderItemInput(it.labTest.id, it.item.isUrgent) })
        is PhysiologicalContent -> PhysiologicalOrderInput(content.items.map { PhysiologicalOrderItemInput(it.procedure.code, it.item.comment) })
        is ImagingContent -> with(content.detail) {
            if (imagingDeviceId == null || bodyPartOptionId == null) reject("装置と部位を一覧から選ぶ前の照射オーダーなので、複製できません。新しく出してください")
            ImagingOrderInput(
                imagingDeviceId, bodyPartOptionId, laterality, directions?.split("、").orEmpty(), imageCount, condition, contrastMethod, contrastMedicineId, contrastQuantity?.stripTrailingZeros(), supplement,
            )
        }
        is RehabilitationContent -> with(content.detail) {
            RehabilitationInput(diseaseCategory, patientDiseaseId, startReason, startDateForLimit, hasPt, hasOt, hasSt, ptContent, otContent, stContent, complication, contraindication, goal, location)
        }
        is AccountingRequestContent -> AccountingRequestInput(
            content.items.map { (item, _, code) ->
                AccountingRequestItemInput(
                    procedureCode = code.takeIf { item.medicalProcedureMasterId != null }, facilityMedicineId = item.facilityMedicineId, equipmentCode = code.takeIf { item.equipmentMasterId != null },
                    nonInsuredServiceId = item.nonInsuredServiceId, quantity = item.quantity, note = item.note, minutes = item.minutes,
                )
            } + content.undecided.map { AccountingRequestItemInput(quantity = it.quantity, note = it.note, sectionCode = it.sectionCode, values = ProcedureChoices.decode(it.choiceValues).map { (name, value) -> ChoiceValueInput(name, value) }) },
        )
        is TransfusionContent -> with(content.detail) {
            TransfusionInput(facilityMedicineId ?: reject("製剤を一覧から選ぶ前の輸血オーダーなので、複製できません。新しく出してください"), units, scheduledTime.orEmpty(), isBloodTypeConfirmed = false)
        }
        is MealContent -> reject("食事は、外来の分に複製できません")
    }

    private fun timingOf(timing: OrderRpTiming) = RpTimingInput(timing.scheduledTime, timing.timing)

    private fun itemOf(view: RpItemView) = with(view.item) {
        RpItemInput(
            facilityMedicineId, equipmentCode = view.code.takeIf { equipmentMasterId != null }, dose = dose, unit = unit, billingQuantity = billingQuantity, isBroughtIn = isBroughtIn, isWardStock = isWardStock,
            genericSubstitution = genericSubstitution, noSubstitutionReason = noSubstitutionReason, selectedTreatmentReason = selectedTreatmentReason, comment = comment, isCommentPrinted = isCommentPrinted,
        )
    }
}

class OrderCopyMutation : Mutation {
    @GraphQLDescription("UC-027 A2：過去のオーダーを、今日の分に複製する。今日使えない薬や項目があれば断る。編集ロックは要らない（BR-057）")
    fun copyOrder(orderId: Long, header: OrderHeaderInput): OrderView = OrderViews.of(OrderCopies.copy(orderId, header))
}
