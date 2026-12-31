package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

/** 後遺障害診断書：状態 */
enum class ResidualDisabilityCertificateStatus { 下書き, 確定, 差し替え済 }

/** 後遺障害診断書：渡した相手 */
enum class ResidualDisabilityCertificateHandedTo { 患者, 保険会社 }

@GraphQLDescription("後遺障害診断書。確定したときの内容をそのまま残す。")
data class ResidualDisabilityCertificate(
    val id: Long = 0,
    @GraphQLDescription("事故") val patientTrafficAccidentId: Long,
    @GraphQLDescription("版") val version: Int,
    @GraphQLDescription("置き換えた前の版") val replacesId: Long? = null,
    @GraphQLDescription("症状固定日") val symptomFixedOn: LocalDate,
    @GraphQLDescription("職業") val occupation: String? = null,
    @GraphQLDescription("傷病名") val diseaseNames: String,
    @GraphQLDescription("自院の入院の初日") val inpatientFrom: LocalDate? = null,
    @GraphQLDescription("自院の入院の末日") val inpatientTo: LocalDate? = null,
    @GraphQLDescription("入院の日数") val inpatientDays: Int,
    @GraphQLDescription("自院の通院の初日") val outpatientFrom: LocalDate? = null,
    @GraphQLDescription("自院の通院の末日") val outpatientTo: LocalDate? = null,
    @GraphQLDescription("通院の実日数") val outpatientActualDays: Int,
    @GraphQLDescription("前からあった障害。なければ「なし」") val preExisting: String,
    @GraphQLDescription("自覚症状") val subjectiveSymptoms: String,
    @GraphQLDescription("他覚的な所見と検査の結果") val objectiveFindings: String,
    @GraphQLDescription("症状が重くなる、または軽くなる見通し") val prospect: String,
    @GraphQLDescription("医師") val doctorId: Long,
    @GraphQLDescription("状態") val status: ResidualDisabilityCertificateStatus,
    @GraphQLDescription("確定した日時") val confirmedAt: OffsetDateTime? = null,
    @GraphQLDescription("渡した日") val handedOn: LocalDate? = null,
    @GraphQLDescription("渡した相手") val handedTo: ResidualDisabilityCertificateHandedTo? = null,
    @GraphQLDescription("発行した PDF") val patientFileId: Long? = null,
)

object ResidualDisabilityCertificateTable : RecordTable<ResidualDisabilityCertificate>("residual_disability_certificate", "後遺障害診断書") {
    val patientTrafficAccidentId = long("patient_traffic_accident_id")
    val version = integer("version")
    val replacesId = long("replaces_id").nullable()
    val symptomFixedOn = date("symptom_fixed_on")
    val occupation = varchar("occupation", 100).nullable()
    val diseaseNames = varchar("disease_names", 1000)
    val inpatientFrom = date("inpatient_from").nullable()
    val inpatientTo = date("inpatient_to").nullable()
    val inpatientDays = integer("inpatient_days")
    val outpatientFrom = date("outpatient_from").nullable()
    val outpatientTo = date("outpatient_to").nullable()
    val outpatientActualDays = integer("outpatient_actual_days")
    val preExisting = varchar("pre_existing", 1000)
    val subjectiveSymptoms = varchar("subjective_symptoms", 2000)
    val objectiveFindings = varchar("objective_findings", 2000)
    val prospect = varchar("prospect", 1000)
    val doctorId = long("doctor_id")
    val status = enumerationByName("status", 10, ResidualDisabilityCertificateStatus::class)
    val confirmedAt = timestampWithTimeZone("confirmed_at").nullable()
    val handedOn = date("handed_on").nullable()
    val handedTo = enumerationByName("handed_to", 10, ResidualDisabilityCertificateHandedTo::class).nullable()
    val patientFileId = long("patient_file_id").nullable()

    override fun idOf(record: ResidualDisabilityCertificate) = record.id
    override fun read(row: ResultRow) = ResidualDisabilityCertificate(
        row[id],
        row[patientTrafficAccidentId],
        row[version],
        row[replacesId],
        row[symptomFixedOn],
        row[occupation],
        row[diseaseNames],
        row[inpatientFrom],
        row[inpatientTo],
        row[inpatientDays],
        row[outpatientFrom],
        row[outpatientTo],
        row[outpatientActualDays],
        row[preExisting],
        row[subjectiveSymptoms],
        row[objectiveFindings],
        row[prospect],
        row[doctorId],
        row[status],
        row[confirmedAt],
        row[handedOn],
        row[handedTo],
        row[patientFileId],
    )
    override fun write(to: UpdateBuilder<*>, record: ResidualDisabilityCertificate) {
        to[patientTrafficAccidentId] = record.patientTrafficAccidentId
        to[version] = record.version
        to[replacesId] = record.replacesId
        to[symptomFixedOn] = record.symptomFixedOn
        to[occupation] = record.occupation
        to[diseaseNames] = record.diseaseNames
        to[inpatientFrom] = record.inpatientFrom
        to[inpatientTo] = record.inpatientTo
        to[inpatientDays] = record.inpatientDays
        to[outpatientFrom] = record.outpatientFrom
        to[outpatientTo] = record.outpatientTo
        to[outpatientActualDays] = record.outpatientActualDays
        to[preExisting] = record.preExisting
        to[subjectiveSymptoms] = record.subjectiveSymptoms
        to[objectiveFindings] = record.objectiveFindings
        to[prospect] = record.prospect
        to[doctorId] = record.doctorId
        to[status] = record.status
        to[confirmedAt] = record.confirmedAt
        to[handedOn] = record.handedOn
        to[handedTo] = record.handedTo
        to[patientFileId] = record.patientFileId
    }
}

/** 後遺障害診断書の、部位ごとの所見：種類 */
enum class ResidualDisabilityFindingKind { 関節の可動域, 短縮, 変形, 欠損, 傷あと, 神経と精神, 視力, 聴力, その他 }

@GraphQLDescription("後遺障害診断書の、部位ごとの所見。")
data class ResidualDisabilityFinding(
    val id: Long = 0,
    @GraphQLDescription("後遺障害診断書") val residualDisabilityCertificateId: Long,
    @GraphQLDescription("種類") val kind: ResidualDisabilityFindingKind,
    @GraphQLDescription("部位") val site: String,
    @GraphQLDescription("運動の種類（屈曲、伸展など）。可動域だけで使う") val movement: String? = null,
    @GraphQLDescription("他動の右（度）") val passiveRight: Int? = null,
    @GraphQLDescription("他動の左（度）") val passiveLeft: Int? = null,
    @GraphQLDescription("自動の右（度）") val activeRight: Int? = null,
    @GraphQLDescription("自動の左（度）") val activeLeft: Int? = null,
    @GraphQLDescription("所見、または他動で測れなかった理由") val description: String? = null,
    @GraphQLDescription("順序") val sortOrder: Int,
)

object ResidualDisabilityFindingTable : RecordTable<ResidualDisabilityFinding>("residual_disability_finding", "後遺障害診断書の、部位ごとの所見") {
    val residualDisabilityCertificateId = long("residual_disability_certificate_id")
    val kind = enumerationByName("kind", 20, ResidualDisabilityFindingKind::class)
    val site = varchar("site", 100)
    val movement = varchar("movement", 50).nullable()
    val passiveRight = integer("passive_right").nullable()
    val passiveLeft = integer("passive_left").nullable()
    val activeRight = integer("active_right").nullable()
    val activeLeft = integer("active_left").nullable()
    val description = varchar("description", 1000).nullable()
    val sortOrder = integer("sort_order")

    override fun idOf(record: ResidualDisabilityFinding) = record.id
    override fun read(row: ResultRow) = ResidualDisabilityFinding(
        row[id],
        row[residualDisabilityCertificateId],
        row[kind],
        row[site],
        row[movement],
        row[passiveRight],
        row[passiveLeft],
        row[activeRight],
        row[activeLeft],
        row[description],
        row[sortOrder],
    )
    override fun write(to: UpdateBuilder<*>, record: ResidualDisabilityFinding) {
        to[residualDisabilityCertificateId] = record.residualDisabilityCertificateId
        to[kind] = record.kind
        to[site] = record.site
        to[movement] = record.movement
        to[passiveRight] = record.passiveRight
        to[passiveLeft] = record.passiveLeft
        to[activeRight] = record.activeRight
        to[activeLeft] = record.activeLeft
        to[description] = record.description
        to[sortOrder] = record.sortOrder
    }
}
