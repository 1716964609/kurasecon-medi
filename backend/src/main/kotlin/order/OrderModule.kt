package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.module

val orderModule = module {
    single { HospitalOrderMasterQuery() } bind Query::class
    single { HospitalOrderMasterMutation() } bind Mutation::class
    single { MealAndImagingMasterQuery() } bind Query::class
    single { MealAndImagingMasterMutation() } bind Mutation::class
    single { LabTestQuery() } bind Query::class
    single { LabTestMutation() } bind Mutation::class
    single { OrderSetQuery() } bind Query::class
    single { OrderSetMutation() } bind Mutation::class
    single { RegularPrescriptionQuery() } bind Query::class
    single { RegularPrescriptionMutation() } bind Mutation::class
    single { OrderQuery() } bind Query::class
    single { PatientOrderQuery() } bind Query::class
    single { PrescriptionQuery(get()) } bind Query::class
    single { PrescriptionMutation() } bind Mutation::class
    single { OtcSimilarQuery() } bind Query::class
    single { OtcSimilarMutation(get()) } bind Mutation::class
    single { ElectronicPrescriptions(get(), get(), get()) }
    single { ElectronicPrescriptionQuery() } bind Query::class
    single { ElectronicPrescriptionMutation(get()) } bind Mutation::class
    single { PrescriptionServiceSimulatorMutation(get()) } bind Mutation::class
    single(named("ordersOfHospitalization")) { ordersOfHospitalization }
    single { InjectionMutation() } bind Mutation::class
    single { TaskQuery() } bind Query::class
    single { LabTestOrderMutation() } bind Mutation::class
    single { PhysiologicalOrderQuery(get()) } bind Query::class
    single { PhysiologicalOrderMutation() } bind Mutation::class
    single { ImagingOrderMutation() } bind Mutation::class
    single { RehabilitationMutation() } bind Mutation::class
    single { MealOrderMutation() } bind Mutation::class
    single { AccountingRequestQuery(get()) } bind Query::class
    single { AccountingRequestMutation() } bind Mutation::class
    single { TransfusionQuery() } bind Query::class
    single { TransfusionMutation() } bind Mutation::class
    single { ApplyOrderSetQuery() } bind Query::class
    single { ApplyOrderSetMutation() } bind Mutation::class
    single { OrderCopyMutation() } bind Mutation::class
    single { OrderChanges(get()) }
    single { OrderApprovals(get()) }
    single { OrderApprovalMutation(get()) } bind Mutation::class
    single { OrderChangeMutation(get()) } bind Mutation::class
    single { BarcodeLabelQuery() } bind Query::class
    single { BarcodeLabelMutation() } bind Mutation::class
    single { AdministrationQuery() } bind Query::class
    single { AdministrationMutation(get()) } bind Mutation::class
    single { AdministrationHistoryQuery() } bind Query::class
    single { SkipMutation() } bind Mutation::class
    single { DepartmentReceptionQuery() } bind Query::class
    single { DepartmentReceptionMutation() } bind Mutation::class
    single { RehabilitationRecordQuery() } bind Query::class
    single { RehabilitationRecordMutation() } bind Mutation::class
    single { PatientCalendarQuery() } bind Query::class
    single { StandardRehabilitationQuery() } bind Query::class
    single { ForeignMedicineQuery() } bind Query::class
    single { ForeignMedicineMutation(get(), get()) } bind Mutation::class
    single { LabTestResultQuery() } bind Query::class
    single { LabTestResultMutation() } bind Mutation::class
}
