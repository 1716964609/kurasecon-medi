package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.karte.ForeignMedicineReadingResult
import com.sunlightjetrans.kurasecon.medi.karte.SimulatedAiAssistant
import com.sunlightjetrans.kurasecon.medi.karte.SimulatedQualificationVerifier
import com.sunlightjetrans.kurasecon.medi.order.SimulatedElectronicPrescriptionService

@GraphQLDescription("相手側システムのシミュレーターの、今の状態。医療機関ごとに持つ（C-003）")
data class SimulatorStatus(
    @GraphQLDescription("オンライン資格確認システムが応答するか。setSimulatedQualificationSystem で変える") val isQualificationSystemAvailable: Boolean,
    @GraphQLDescription("電子処方箋管理サービスが応答するか。setSimulatedPrescriptionService で変える") val isPrescriptionServiceAvailable: Boolean,
    @GraphQLDescription("自動精算機が応答するか。setSimulatedPaymentMachine で変える") val isPaymentMachineAvailable: Boolean,
    @GraphQLDescription("請求ファイルを差し戻す理由。空なら、ファイルの内容だけで決める。setSimulatedClaimRejection で変える") val claimRejection: String?,
    @GraphQLDescription("薬の写真の文字を、どこまで読めるか（UC-100）。setSimulatedMedicineReading で変える") val medicineReading: ForeignMedicineReadingResult,
)

class SimulatorStatuses(
    private val qualification: SimulatedQualificationVerifier, private val prescriptions: SimulatedElectronicPrescriptionService, private val machine: SimulatedPaymentMachine, private val claims: SimulatedOnlineClaims,
    private val assistant: SimulatedAiAssistant,
) {
    fun now() = SimulatorStatus(qualification.isAvailable(), prescriptions.isAvailable(), machine.isAvailable(), claims.rejection(), assistant.reading())
}

class SimulatorQuery(private val status: SimulatorStatuses) : Query {
    @GraphQLDescription("シミュレーター：相手側システムの今の状態")
    fun simulatorStatus(): SimulatorStatus = status.now()
}

class MedicineReadingSimulatorMutation(private val assistant: SimulatedAiAssistant, private val status: SimulatorStatuses) : Mutation {
    @GraphQLDescription("シミュレーター：薬の写真の文字を、どこまで読めるかを変える（UC-100）")
    fun setSimulatedMedicineReading(result: ForeignMedicineReadingResult): SimulatorStatus {
        assistant.setReading(result)
        return status.now()
    }
}
