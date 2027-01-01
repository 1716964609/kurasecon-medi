package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.module

val billingModule = module {
    single { NationalMasterQuery() } bind Query::class
    single { NationalMasterLookupQuery() } bind Query::class
    single { NationalMasterMutation() } bind Mutation::class
    single { ProcedureRelationMutation() } bind Mutation::class
    single { CalculationRuleQuery() } bind Query::class
    single { CalculationRuleMutation() } bind Mutation::class
    single { RecordRequirementQuery() } bind Query::class
    single { RecordRequirementMutation() } bind Mutation::class
    single { CalculationHintQuery() } bind Query::class
    single { CalculationHintMutation() } bind Mutation::class
    single { InpatientHintQuery() } bind Query::class
    single { InpatientHintMutation() } bind Mutation::class
    single { InstitutionHintQuery() } bind Query::class
    single { InstitutionHintMutation() } bind Mutation::class
    single { HintSettingQuery() } bind Query::class
    single { HintSettingMutation() } bind Mutation::class
    single { CalculationInquiryQuery() } bind Query::class
    single { CalculationInquiryMutation() } bind Mutation::class
    single { OrderCostRuleQuery() } bind Query::class
    single { OrderCostRuleMutation() } bind Mutation::class
    single { ChargeStandardQuery() } bind Query::class
    single { ChargeStandardMutation() } bind Mutation::class
    single { AccidentFeeItemQuery() } bind Query::class
    single { AccidentFeeItemMutation() } bind Mutation::class
    single { AutoLiabilityStandardQuery() } bind Query::class
    single { TrafficAccidentListQuery() } bind Query::class
    single { totalCostsOfAccidents }
    single { RouteSwitches.check }
    single { OutpatientAccountings.accountedInsurance }
    single { procedureUsage }
    single { RouteSwitchQuery() } bind Query::class
    single { StatementCancellationMutation() } bind Mutation::class
    single { AccidentStatementQuery() } bind Query::class
    single { InsurerPaymentQuery() } bind Query::class
    single { PatientClaimQuery() } bind Query::class
    single { AccidentStatementMutation(get()) } bind Mutation::class
    single { InsurerPaymentMutation() } bind Mutation::class
    single { visitDatesOfAccident }
    single { StatementColumnMutation() } bind Mutation::class
    single { AutoLiabilityStandardMutation() } bind Mutation::class
    single { DpcMasterQuery() } bind Query::class
    single { DpcMasterMutation() } bind Mutation::class
    single { RevisionConfirmationQuery() } bind Query::class
    single { RevisionConfirmationMutation() } bind Mutation::class
    single { PaymentMethodQuery() } bind Query::class
    single { PaymentMethodMutation() } bind Mutation::class
    single { CostCalendarQuery() } bind Query::class
    single(named("costsOfHospitalization")) { costsOfHospitalization }
    single { CostCalendarMutation() } bind Mutation::class
    single { ReceiptRemarkQuery() } bind Query::class
    single { CostSyncQuery() } bind Query::class
    single { OtherDepartmentOrderQuery() } bind Query::class
    single { OtherDepartmentOrderMutation() } bind Mutation::class
    single { FacilityStandardQuery() } bind Query::class
    single { FacilityStandardMutation(get()) } bind Mutation::class
    single { NursingStaffingQuery() } bind Query::class
    single { NursingStaffingMutation() } bind Mutation::class
    single { NursingNeedQuery() } bind Query::class
    single { NursingNeedMutation() } bind Mutation::class
    single { FacilityCheckQuery() } bind Query::class
    single { FacilityCheckMutation() } bind Mutation::class
    single { UninsuredConsentQuery() } bind Query::class
    single { UninsuredConsentMutation() } bind Mutation::class
    single { OutpatientAccountingQuery() } bind Query::class
    single { OutpatientAccountingMutation() } bind Mutation::class
    single { InvoiceQuery() } bind Query::class
    single { SpecialChargeQuery() } bind Query::class
    single { Payments(get()) }
    single { PaymentQuery(get()) } bind Query::class
    single { PaymentMutation(get()) } bind Mutation::class
    single { InvoiceListQuery() } bind Query::class
    single { PatientAccountingQuery() } bind Query::class
    single { PaymentMachineSimulatorMutation(get()) } bind Mutation::class
    single { OutpatientDocumentQuery() } bind Query::class
    single { BatchSettlementQuery(get()) } bind Query::class
    single { BatchSettlementMutation(get()) } bind Mutation::class
    single { AccountingConfirmationMutation() } bind Mutation::class
    single { DpcCodingQuery() } bind Query::class
    single { DpcCodingMutation() } bind Mutation::class
    single { InpatientCostQuery() } bind Query::class
    single { InpatientCostMutation() } bind Mutation::class
    single { CostCalendarEditingMutation() } bind Mutation::class
    single { CostCalendarEditingQuery() } bind Query::class
    single { InpatientInvoiceQuery() } bind Query::class
    single { InpatientInvoiceMutation() } bind Mutation::class
    single { InvoiceBatchQuery() } bind Query::class
    single { InvoiceBatchMutation() } bind Mutation::class
    single { InpatientPaymentQuery() } bind Query::class
    single { InpatientPaymentMutation(get()) } bind Mutation::class
    single { CostEstimateQuery() } bind Query::class
    single { CostEstimateMutation() } bind Mutation::class
    single { TravelInsuranceStatements(get()) }
    single { TravelInsuranceQuery() } bind Query::class
    single { TravelInsuranceMutation(get()) } bind Mutation::class
    single { ReceiptQuery() } bind Query::class
    single { ReceiptMutation() } bind Mutation::class
    single { ReceiptHoldQuery() } bind Query::class
    single { ReceiptHoldMutation() } bind Mutation::class
    single { ReturnFiles(get(), get(), get()) }
    single { ReturnFileQuery(get(), get()) } bind Query::class
    single { ReturnFileMutation(get(), get()) } bind Mutation::class
    single { OnlineClaimsSimulatorMutation(get(), get(), get()) } bind Mutation::class
    single { SimulatorStatuses(get(), get(), get(), get(), get()) }
    single { MedicineReadingSimulatorMutation(get(), get()) } bind Mutation::class
    single { SimulatorQuery(get()) } bind Query::class
    single { ClaimFiles(get(), get()) }
    single { ClaimFileQuery(get()) } bind Query::class
    single { ClaimFileMutation(get()) } bind Mutation::class
    single { AccidentClaimQuery() } bind Query::class
    single { ReviewNotices(get(), get(), get()) }
    single { ReviewNoticeQuery(get(), get()) } bind Query::class
    single { ReviewNoticeMutation(get()) } bind Mutation::class
    single { AccidentClaimMutation(get()) } bind Mutation::class
}
