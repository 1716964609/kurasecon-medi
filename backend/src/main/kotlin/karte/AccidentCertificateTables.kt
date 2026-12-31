package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

/** 自賠責の診断書：後遺障害の見込み */
enum class AccidentCertificateResidualDisability { なし, あり, 未定 }

/** 自賠責の診断書：転帰 */
enum class AccidentCertificateOutcome { 治癒, 継続, 転医, 中止, 死亡 }

/** 自賠責の診断書：状態 */
enum class AccidentCertificateStatus { 下書き, 確定, 差し替え済 }

@GraphQLDescription("自賠責の診断書。確定したときの内容をそのまま残す。")
data class AccidentCertificate(
    val id: Long = 0,
    @GraphQLDescription("事故") val patientTrafficAccidentId: Long,
    @GraphQLDescription("版") val version: Int,
    @GraphQLDescription("置き換えた前の版") val replacesId: Long? = null,
    @GraphQLDescription("対象の期間の初日") val periodStart: LocalDate,
    @GraphQLDescription("対象の期間の末日") val periodEnd: LocalDate,
    @GraphQLDescription("治療の開始日") val treatmentStartedOn: LocalDate,
    @GraphQLDescription("症状の経過、治療の内容、今後の見通し") val course: String,
    @GraphQLDescription("主な検査の所見") val findings: String? = null,
    @GraphQLDescription("初診時の意識障害。なければ「なし」") val initialConsciousness: String,
    @GraphQLDescription("前からの病気と障害。なければ「なし」") val preExisting: String,
    @GraphQLDescription("後遺障害の見込み") val residualDisability: AccidentCertificateResidualDisability,
    @GraphQLDescription("入院の初日") val inpatientFrom: LocalDate? = null,
    @GraphQLDescription("入院の末日") val inpatientTo: LocalDate? = null,
    @GraphQLDescription("入院の日数") val inpatientDays: Int,
    @GraphQLDescription("通院の初日") val outpatientFrom: LocalDate? = null,
    @GraphQLDescription("通院の末日") val outpatientTo: LocalDate? = null,
    @GraphQLDescription("通院の実日数") val outpatientActualDays: Int,
    @GraphQLDescription("固定具の種類") val fixationKind: String? = null,
    @GraphQLDescription("固定した初日") val fixationFrom: LocalDate? = null,
    @GraphQLDescription("固定した末日") val fixationTo: LocalDate? = null,
    @GraphQLDescription("付き添いが必要だった理由。必要がなければ空") val attendantReason: String? = null,
    @GraphQLDescription("付き添いの初日") val attendantFrom: LocalDate? = null,
    @GraphQLDescription("付き添いの末日") val attendantTo: LocalDate? = null,
    @GraphQLDescription("転帰") val outcome: AccidentCertificateOutcome,
    @GraphQLDescription("治癒した日、または治癒の見込みの日") val healedOn: LocalDate? = null,
    @GraphQLDescription("医師") val doctorId: Long,
    @GraphQLDescription("状態") val status: AccidentCertificateStatus,
    @GraphQLDescription("確定した日時") val confirmedAt: OffsetDateTime? = null,
    @GraphQLDescription("発行した PDF") val patientFileId: Long? = null,
)

object AccidentCertificateTable : RecordTable<AccidentCertificate>("accident_certificate", "自賠責の診断書") {
    val patientTrafficAccidentId = long("patient_traffic_accident_id")
    val version = integer("version")
    val replacesId = long("replaces_id").nullable()
    val periodStart = date("period_start")
    val periodEnd = date("period_end")
    val treatmentStartedOn = date("treatment_started_on")
    val course = varchar("course", 2000)
    val findings = varchar("findings", 2000).nullable()
    val initialConsciousness = varchar("initial_consciousness", 500)
    val preExisting = varchar("pre_existing", 500)
    val residualDisability = enumerationByName("residual_disability", 10, AccidentCertificateResidualDisability::class)
    val inpatientFrom = date("inpatient_from").nullable()
    val inpatientTo = date("inpatient_to").nullable()
    val inpatientDays = integer("inpatient_days")
    val outpatientFrom = date("outpatient_from").nullable()
    val outpatientTo = date("outpatient_to").nullable()
    val outpatientActualDays = integer("outpatient_actual_days")
    val fixationKind = varchar("fixation_kind", 100).nullable()
    val fixationFrom = date("fixation_from").nullable()
    val fixationTo = date("fixation_to").nullable()
    val attendantReason = varchar("attendant_reason", 500).nullable()
    val attendantFrom = date("attendant_from").nullable()
    val attendantTo = date("attendant_to").nullable()
    val outcome = enumerationByName("outcome", 10, AccidentCertificateOutcome::class)
    val healedOn = date("healed_on").nullable()
    val doctorId = long("doctor_id")
    val status = enumerationByName("status", 10, AccidentCertificateStatus::class)
    val confirmedAt = timestampWithTimeZone("confirmed_at").nullable()
    val patientFileId = long("patient_file_id").nullable()

    override fun idOf(record: AccidentCertificate) = record.id
    override fun read(row: ResultRow) = AccidentCertificate(
        row[id],
        row[patientTrafficAccidentId],
        row[version],
        row[replacesId],
        row[periodStart],
        row[periodEnd],
        row[treatmentStartedOn],
        row[course],
        row[findings],
        row[initialConsciousness],
        row[preExisting],
        row[residualDisability],
        row[inpatientFrom],
        row[inpatientTo],
        row[inpatientDays],
        row[outpatientFrom],
        row[outpatientTo],
        row[outpatientActualDays],
        row[fixationKind],
        row[fixationFrom],
        row[fixationTo],
        row[attendantReason],
        row[attendantFrom],
        row[attendantTo],
        row[outcome],
        row[healedOn],
        row[doctorId],
        row[status],
        row[confirmedAt],
        row[patientFileId],
    )
    override fun write(to: UpdateBuilder<*>, record: AccidentCertificate) {
        to[patientTrafficAccidentId] = record.patientTrafficAccidentId
        to[version] = record.version
        to[replacesId] = record.replacesId
        to[periodStart] = record.periodStart
        to[periodEnd] = record.periodEnd
        to[treatmentStartedOn] = record.treatmentStartedOn
        to[course] = record.course
        to[findings] = record.findings
        to[initialConsciousness] = record.initialConsciousness
        to[preExisting] = record.preExisting
        to[residualDisability] = record.residualDisability
        to[inpatientFrom] = record.inpatientFrom
        to[inpatientTo] = record.inpatientTo
        to[inpatientDays] = record.inpatientDays
        to[outpatientFrom] = record.outpatientFrom
        to[outpatientTo] = record.outpatientTo
        to[outpatientActualDays] = record.outpatientActualDays
        to[fixationKind] = record.fixationKind
        to[fixationFrom] = record.fixationFrom
        to[fixationTo] = record.fixationTo
        to[attendantReason] = record.attendantReason
        to[attendantFrom] = record.attendantFrom
        to[attendantTo] = record.attendantTo
        to[outcome] = record.outcome
        to[healedOn] = record.healedOn
        to[doctorId] = record.doctorId
        to[status] = record.status
        to[confirmedAt] = record.confirmedAt
        to[patientFileId] = record.patientFileId
    }
}

@GraphQLDescription("診断書に載せた傷病名。")
data class AccidentCertificateDisease(
    val id: Long = 0,
    @GraphQLDescription("診断書") val accidentCertificateId: Long,
    @GraphQLDescription("元の傷病名") val patientDiseaseId: Long,
    @GraphQLDescription("発行したときの名称") val displayName: String,
    @GraphQLDescription("治療の開始日") val startedOn: LocalDate,
    @GraphQLDescription("順序") val sortOrder: Int,
)

object AccidentCertificateDiseaseTable : RecordTable<AccidentCertificateDisease>("accident_certificate_disease", "診断書に載せた傷病名") {
    val accidentCertificateId = long("accident_certificate_id")
    val patientDiseaseId = long("patient_disease_id")
    val displayName = varchar("display_name", 300)
    val startedOn = date("started_on")
    val sortOrder = integer("sort_order")

    override fun idOf(record: AccidentCertificateDisease) = record.id
    override fun read(row: ResultRow) = AccidentCertificateDisease(
        row[id],
        row[accidentCertificateId],
        row[patientDiseaseId],
        row[displayName],
        row[startedOn],
        row[sortOrder],
    )
    override fun write(to: UpdateBuilder<*>, record: AccidentCertificateDisease) {
        to[accidentCertificateId] = record.accidentCertificateId
        to[patientDiseaseId] = record.patientDiseaseId
        to[displayName] = record.displayName
        to[startedOn] = record.startedOn
        to[sortOrder] = record.sortOrder
    }
}
