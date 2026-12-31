package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date

@GraphQLDescription("保険会社と共済組合。")
data class AutoInsurer(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("名称") val name: String,
    @GraphQLDescription("送付先の部署") val department: String? = null,
    @GraphQLDescription("郵便番号") val postalCode: String? = null,
    @GraphQLDescription("住所") val address: String? = null,
    @GraphQLDescription("電話番号") val phoneNumber: String? = null,
    @GraphQLDescription("使わなくなった日") val validTo: LocalDate? = null,
)

object AutoInsurerTable : RecordTable<AutoInsurer>("auto_insurer", "保険会社と共済組合") {
    val medicalInstitutionId = long("medical_institution_id")
    val name = varchar("name", 200)
    val department = varchar("department", 200).nullable()
    val postalCode = varchar("postal_code", 8).nullable()
    val address = varchar("address", 300).nullable()
    val phoneNumber = varchar("phone_number", 20).nullable()
    val validTo = date("valid_to").nullable()

    override fun idOf(record: AutoInsurer) = record.id
    override fun read(row: ResultRow) = AutoInsurer(
        row[id],
        row[medicalInstitutionId],
        row[name],
        row[department],
        row[postalCode],
        row[address],
        row[phoneNumber],
        row[validTo],
    )
    override fun write(to: UpdateBuilder<*>, record: AutoInsurer) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[name] = record.name
        to[department] = record.department
        to[postalCode] = record.postalCode
        to[address] = record.address
        to[phoneNumber] = record.phoneNumber
        to[validTo] = record.validTo
    }
}

/** 患者の交通事故：患者の状況 */
enum class PatientTrafficAccidentSituation { 歩行中, 自転車, 運転中, 同乗中, その他 }

/** 患者の交通事故：相手の状況 */
enum class PatientTrafficAccidentCounterpart { 保険あり, 保険なし, 逃げた, 相手がいない, 不明 }

/** 患者の交通事故：仕事中または通勤中かどうか */
enum class PatientTrafficAccidentWorkRelation { 仕事中, 通勤中, どちらでもない, 不明 }

/** 患者の交通事故：警察への届出 */
enum class PatientTrafficAccidentPoliceReport { 人身事故, 物損事故, 届出なし, 不明 }

/** 患者の交通事故：状態 */
enum class PatientTrafficAccidentStatus { 治療中, 治癒, 症状固定, 転医, 中止, 死亡 }

@GraphQLDescription("患者の交通事故。事故 1 回につき 1 件とする。")
data class PatientTrafficAccident(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("事故日（受傷日）") val accidentDate: LocalDate,
    @GraphQLDescription("時刻") val accidentTime: String? = null,
    @GraphQLDescription("場所") val place: String? = null,
    @GraphQLDescription("患者の状況") val situation: PatientTrafficAccidentSituation? = null,
    @GraphQLDescription("相手の状況") val counterpart: PatientTrafficAccidentCounterpart,
    @GraphQLDescription("仕事中または通勤中かどうか") val workRelation: PatientTrafficAccidentWorkRelation,
    @GraphQLDescription("警察への届出") val policeReport: PatientTrafficAccidentPoliceReport,
    @GraphQLDescription("けがをした部位") val injuredSite: String? = null,
    @GraphQLDescription("自院の初診日") val firstVisitOn: LocalDate,
    @GraphQLDescription("前に治療した医療機関") val previousInstitution: String? = null,
    @GraphQLDescription("前の医療機関の初診日") val previousFirstVisitOn: LocalDate? = null,
    @GraphQLDescription("状態") val status: PatientTrafficAccidentStatus,
    @GraphQLDescription("治癒、症状固定、転医、中止、死亡の日。治療中は空") val endedOn: LocalDate? = null,
    @GraphQLDescription("終わりを判断した医師") val endedBy: Long? = null,
    @GraphQLDescription("終わりを直したとき、または「治療中」に戻したときの、日、前の状態と日付、理由") val endChangedReason: String? = null,
    @GraphQLDescription("備考。文書には載せない") val memo: String? = null,
)

object PatientTrafficAccidentTable : RecordTable<PatientTrafficAccident>("patient_traffic_accident", "患者の交通事故") {
    val patientId = long("patient_id")
    val accidentDate = date("accident_date")
    val accidentTime = varchar("accident_time", 5).nullable()
    val place = varchar("place", 200).nullable()
    val situation = enumerationByName("situation", 20, PatientTrafficAccidentSituation::class).nullable()
    val counterpart = enumerationByName("counterpart", 20, PatientTrafficAccidentCounterpart::class)
    val workRelation = enumerationByName("work_relation", 20, PatientTrafficAccidentWorkRelation::class)
    val policeReport = enumerationByName("police_report", 20, PatientTrafficAccidentPoliceReport::class)
    val injuredSite = varchar("injured_site", 500).nullable()
    val firstVisitOn = date("first_visit_on")
    val previousInstitution = varchar("previous_institution", 200).nullable()
    val previousFirstVisitOn = date("previous_first_visit_on").nullable()
    val status = enumerationByName("status", 10, PatientTrafficAccidentStatus::class)
    val endedOn = date("ended_on").nullable()
    val endedBy = long("ended_by").nullable()
    val endChangedReason = varchar("end_changed_reason", 500).nullable()
    val memo = varchar("memo", 500).nullable()

    override fun idOf(record: PatientTrafficAccident) = record.id
    override fun read(row: ResultRow) = PatientTrafficAccident(
        row[id],
        row[patientId],
        row[accidentDate],
        row[accidentTime],
        row[place],
        row[situation],
        row[counterpart],
        row[workRelation],
        row[policeReport],
        row[injuredSite],
        row[firstVisitOn],
        row[previousInstitution],
        row[previousFirstVisitOn],
        row[status],
        row[endedOn],
        row[endedBy],
        row[endChangedReason],
        row[memo],
    )
    override fun write(to: UpdateBuilder<*>, record: PatientTrafficAccident) {
        to[patientId] = record.patientId
        to[accidentDate] = record.accidentDate
        to[accidentTime] = record.accidentTime
        to[place] = record.place
        to[situation] = record.situation
        to[counterpart] = record.counterpart
        to[workRelation] = record.workRelation
        to[policeReport] = record.policeReport
        to[injuredSite] = record.injuredSite
        to[firstVisitOn] = record.firstVisitOn
        to[previousInstitution] = record.previousInstitution
        to[previousFirstVisitOn] = record.previousFirstVisitOn
        to[status] = record.status
        to[endedOn] = record.endedOn
        to[endedBy] = record.endedBy
        to[endChangedReason] = record.endChangedReason
        to[memo] = record.memo
    }
}

/** 事故に関わる保険会社：役割 */
enum class TrafficAccidentInsurerRole { 相手の任意保険, 相手の自賠責, 患者の人身傷害保険 }

@GraphQLDescription("事故に関わる保険会社。一つの事故に複数あってよい。")
data class TrafficAccidentInsurer(
    val id: Long = 0,
    @GraphQLDescription("事故") val patientTrafficAccidentId: Long,
    @GraphQLDescription("保険会社") val autoInsurerId: Long,
    @GraphQLDescription("役割") val role: TrafficAccidentInsurerRole,
    @GraphQLDescription("証券番号または証明書番号") val policyNumber: String? = null,
    @GraphQLDescription("事故の受付番号") val claimNumber: String? = null,
    @GraphQLDescription("担当者") val contactPerson: String? = null,
    @GraphQLDescription("担当者の電話番号") val contactPhone: String? = null,
)

object TrafficAccidentInsurerTable : RecordTable<TrafficAccidentInsurer>("traffic_accident_insurer", "事故に関わる保険会社") {
    val patientTrafficAccidentId = long("patient_traffic_accident_id")
    val autoInsurerId = long("auto_insurer_id")
    val role = enumerationByName("role", 20, TrafficAccidentInsurerRole::class)
    val policyNumber = varchar("policy_number", 50).nullable()
    val claimNumber = varchar("claim_number", 50).nullable()
    val contactPerson = varchar("contact_person", 100).nullable()
    val contactPhone = varchar("contact_phone", 20).nullable()

    override fun idOf(record: TrafficAccidentInsurer) = record.id
    override fun read(row: ResultRow) = TrafficAccidentInsurer(
        row[id],
        row[patientTrafficAccidentId],
        row[autoInsurerId],
        row[role],
        row[policyNumber],
        row[claimNumber],
        row[contactPerson],
        row[contactPhone],
    )
    override fun write(to: UpdateBuilder<*>, record: TrafficAccidentInsurer) {
        to[patientTrafficAccidentId] = record.patientTrafficAccidentId
        to[autoInsurerId] = record.autoInsurerId
        to[role] = record.role
        to[policyNumber] = record.policyNumber
        to[claimNumber] = record.claimNumber
        to[contactPerson] = record.contactPerson
        to[contactPhone] = record.contactPhone
    }
}

/** 診療費の支払方法：支払方法 */
enum class AccidentPaymentRouteMethod { 確認中, 一括対応, 窓口で全額, 健康保険, 労災 }

/** 診療費の支払方法：健康保険の一部負担金を払う人 */
enum class AccidentPaymentRouteCopaymentPayer { 患者, 保険会社 }

/** 診療費の支払方法：第三者行為による傷病届の状況 */
enum class AccidentPaymentRouteIllnessReportStatus { 未提出, 提出済 }

/** 診療費の支払方法：終わった理由 */
enum class AccidentPaymentRouteEndReason { 決定, 保険会社がやめた, 患者が希望した, 登録を間違えた, 治療が終わった, その他 }

@GraphQLDescription("診療費の支払方法。事故の中の期間ごとに 1 件を持つ。")
data class AccidentPaymentRoute(
    val id: Long = 0,
    @GraphQLDescription("事故") val patientTrafficAccidentId: Long,
    @GraphQLDescription("支払方法") val method: AccidentPaymentRouteMethod,
    @GraphQLDescription("会計で使う保険組合せ") val insuranceCombinationId: Long,
    @GraphQLDescription("支払う保険会社。一括対応では必ず要る") val trafficAccidentInsurerId: Long? = null,
    @GraphQLDescription("開始日") val startDate: LocalDate,
    @GraphQLDescription("終了日。続いていれば空") val endDate: LocalDate? = null,
    @GraphQLDescription("保険会社が認めた傷病と部位") val coveredRange: String? = null,
    @GraphQLDescription("健康保険の一部負担金を払う人") val copaymentPayer: AccidentPaymentRouteCopaymentPayer? = null,
    @GraphQLDescription("第三者行為による傷病届の状況。健康保険だけで使う") val illnessReportStatus: AccidentPaymentRouteIllnessReportStatus? = null,
    @GraphQLDescription("傷病届を出した日") val illnessReportOn: LocalDate? = null,
    @GraphQLDescription("途中で止まることがあると患者に説明した日（BR-318）") val explainedOn: LocalDate? = null,
    @GraphQLDescription("説明した職員") val explainedBy: Long? = null,
    @GraphQLDescription("終わった理由") val endReason: AccidentPaymentRouteEndReason? = null,
    @GraphQLDescription("終わった理由の補足") val endNote: String? = null,
    @GraphQLDescription("登録した職員") val registeredBy: Long,
    @GraphQLDescription("登録を間違えて、開始日から置き換えたときの、日付、前の支払方法、理由（BR-358）") val correctionNote: String? = null,
)

object AccidentPaymentRouteTable : RecordTable<AccidentPaymentRoute>("accident_payment_route", "診療費の支払方法") {
    val patientTrafficAccidentId = long("patient_traffic_accident_id")
    val method = enumerationByName("method", 20, AccidentPaymentRouteMethod::class)
    val insuranceCombinationId = long("insurance_combination_id")
    val trafficAccidentInsurerId = long("traffic_accident_insurer_id").nullable()
    val startDate = date("start_date")
    val endDate = date("end_date").nullable()
    val coveredRange = varchar("covered_range", 500).nullable()
    val copaymentPayer = enumerationByName("copayment_payer", 10, AccidentPaymentRouteCopaymentPayer::class).nullable()
    val illnessReportStatus = enumerationByName("illness_report_status", 10, AccidentPaymentRouteIllnessReportStatus::class).nullable()
    val illnessReportOn = date("illness_report_on").nullable()
    val explainedOn = date("explained_on").nullable()
    val explainedBy = long("explained_by").nullable()
    val endReason = enumerationByName("end_reason", 30, AccidentPaymentRouteEndReason::class).nullable()
    val endNote = varchar("end_note", 500).nullable()
    val registeredBy = long("registered_by")
    val correctionNote = varchar("correction_note", 2000).nullable()

    override fun idOf(record: AccidentPaymentRoute) = record.id
    override fun read(row: ResultRow) = AccidentPaymentRoute(
        row[id],
        row[patientTrafficAccidentId],
        row[method],
        row[insuranceCombinationId],
        row[trafficAccidentInsurerId],
        row[startDate],
        row[endDate],
        row[coveredRange],
        row[copaymentPayer],
        row[illnessReportStatus],
        row[illnessReportOn],
        row[explainedOn],
        row[explainedBy],
        row[endReason],
        row[endNote],
        row[registeredBy],
        row[correctionNote],
    )
    override fun write(to: UpdateBuilder<*>, record: AccidentPaymentRoute) {
        to[patientTrafficAccidentId] = record.patientTrafficAccidentId
        to[method] = record.method
        to[insuranceCombinationId] = record.insuranceCombinationId
        to[trafficAccidentInsurerId] = record.trafficAccidentInsurerId
        to[startDate] = record.startDate
        to[endDate] = record.endDate
        to[coveredRange] = record.coveredRange
        to[copaymentPayer] = record.copaymentPayer
        to[illnessReportStatus] = record.illnessReportStatus
        to[illnessReportOn] = record.illnessReportOn
        to[explainedOn] = record.explainedOn
        to[explainedBy] = record.explainedBy
        to[endReason] = record.endReason
        to[endNote] = record.endNote
        to[registeredBy] = record.registeredBy
        to[correctionNote] = record.correctionNote
    }
}
