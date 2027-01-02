package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.Authenticator
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.module

val karteModule = module {
    single<Authenticator> { StaffAuthenticator(get()) }

    single { HospitalSettingsQuery() } bind Query::class
    single { HospitalSettingsMutation(get(), get()) } bind Mutation::class
    single { AccountQuery() } bind Query::class
    single { AccountMutation(get()) } bind Mutation::class
    single { LoginQuery() } bind Query::class
    single { LoginMutation(get()) } bind Mutation::class
    single { PublicSubsidyQuery() } bind Query::class
    single { PublicSubsidyMutation() } bind Mutation::class
    single { HospitalMasterQuery() } bind Query::class
    single { HospitalMasterMutation() } bind Mutation::class
    single { RecordTemplateQuery() } bind Query::class
    single { RecordTemplateMutation() } bind Mutation::class
    single { PatientQuery() } bind Query::class
    single { PatientMutation() } bind Mutation::class
    single { PatientNameQuery() } bind Query::class
    single { PatientNameMutation() } bind Mutation::class
    single { ExplanationFormQuery() } bind Query::class
    single { ExplanationFormMutation() } bind Mutation::class
    single { ExplanationQuery() } bind Query::class
    single { ExplanationMutation(get()) } bind Mutation::class
    single { PatientFileQuery() } bind Query::class
    single { PatientFileMutation(get()) } bind Mutation::class
    single { SessionQuery() } bind Query::class
    single { SessionMutation() } bind Mutation::class
    single { QualificationStatusQuery() } bind Query::class
    single { QualificationQuery() } bind Query::class
    single { QualificationMutation(get()) } bind Mutation::class
    single { QualificationSimulatorMutation(get()) } bind Mutation::class
    single { QualificationDeclarationQuery() } bind Query::class
    single { QualificationDeclarationMutation() } bind Mutation::class
    single { InsuranceQuery() } bind Query::class
    single { InsuranceMutation() } bind Mutation::class
    single { PatientSubsidyQuery() } bind Query::class
    single { PatientSubsidyMutation() } bind Mutation::class
    single { PatientLimitQuery() } bind Query::class
    single { PatientLimitMutation() } bind Mutation::class
    single { HospitalizationQuery() } bind Query::class
    single(named("recordsOfHospitalization")) { recordsOfHospitalization }
    single { HospitalizationMutation(getAll()) } bind Mutation::class
    single { PriorHospitalizationQuery() } bind Query::class
    single { PriorHospitalizationMutation() } bind Mutation::class
    single { TransferQuery() } bind Query::class
    single { TransferMutation() } bind Mutation::class
    single { DischargeMutation() } bind Mutation::class
    single { OutsideVisitQuery() } bind Query::class
    single { OutsideVisitMutation() } bind Mutation::class
    single { OutpatientRecordQuery() } bind Query::class
    single { OutpatientRecordMutation() } bind Mutation::class
    single { PatientSessionQuery() } bind Query::class
    single { InpatientRecordQuery() } bind Query::class
    single { InpatientRecordMutation() } bind Mutation::class
    single { DiseaseQuery() } bind Query::class
    single { DiseaseMutation() } bind Mutation::class
    single { PrecautionQuery() } bind Query::class
    single { PrecautionMutation() } bind Mutation::class
    single { MeasurementQuery() } bind Query::class
    single { MeasurementMutation() } bind Mutation::class
    single { NursingPlanQuery() } bind Query::class
    single { NursingPlanMutation() } bind Mutation::class
    single { AiDraftQuery() } bind Query::class
    single { AiDraftMutation(get(), get(), get()) } bind Mutation::class
    single { AiDesk(get(), get(), get()) }
    single { AiUsageQuery(get()) } bind Query::class
    single { AiUsageMutation(get()) } bind Mutation::class
    single { PatientListQuery() } bind Query::class
    single { PatientCandidateQuery() } bind Query::class
    single { WardStatusQuery() } bind Query::class
    single { WardPlanQuery() } bind Query::class
    single { TrafficAccidentQuery(get()) } bind Query::class
    single { TrafficAccidentMutation() } bind Mutation::class
    single { AccidentCare(get()) }
    single { AccidentCertificateQuery(get()) } bind Query::class
    single { AccidentCertificateMutation(get(), get()) } bind Mutation::class
    single { PaymentRouteQuery() } bind Query::class
    single { PaymentRouteMutation() } bind Mutation::class
    single { RouteSwitchMutation(get()) } bind Mutation::class
    single { ResidualCertificateQuery(get()) } bind Query::class
    single { TreatmentEndMutation(get()) } bind Mutation::class
    single { WardStatusMutation() } bind Mutation::class
    single { WardPlanMutation() } bind Mutation::class
}
