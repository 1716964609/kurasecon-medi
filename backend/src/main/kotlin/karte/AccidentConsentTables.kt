package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

/** 診療の情報を保険会社に渡すことへの同意：署名した人 */
enum class AccidentDisclosureConsentSigner { 本人, 家族, 法定代理人 }

@GraphQLDescription("診療の情報を保険会社に渡すことへの同意。")
data class AccidentDisclosureConsent(
    val id: Long = 0,
    @GraphQLDescription("事故") val patientTrafficAccidentId: Long,
    @GraphQLDescription("渡す相手") val trafficAccidentInsurerId: Long,
    @GraphQLDescription("診断書を渡してよいか") val coversCertificate: Boolean,
    @GraphQLDescription("診療報酬明細書を渡してよいか") val coversStatement: Boolean,
    @GraphQLDescription("後遺障害診断書を渡してよいか") val coversResidualCertificate: Boolean,
    @GraphQLDescription("画像を渡してよいか") val coversImage: Boolean,
    @GraphQLDescription("照会に答えてよいか") val coversInquiry: Boolean,
    @GraphQLDescription("同意日") val consentedOn: LocalDate,
    @GraphQLDescription("署名した人") val signer: AccidentDisclosureConsentSigner,
    @GraphQLDescription("説明した職員") val explainedBy: Long,
    @GraphQLDescription("同意書") val patientFileId: Long,
    @GraphQLDescription("取消日") val revokedOn: LocalDate? = null,
)

object AccidentDisclosureConsentTable : RecordTable<AccidentDisclosureConsent>("accident_disclosure_consent", "診療の情報を保険会社に渡すことへの同意") {
    val patientTrafficAccidentId = long("patient_traffic_accident_id")
    val trafficAccidentInsurerId = long("traffic_accident_insurer_id")
    val coversCertificate = bool("covers_certificate")
    val coversStatement = bool("covers_statement")
    val coversResidualCertificate = bool("covers_residual_certificate")
    val coversImage = bool("covers_image")
    val coversInquiry = bool("covers_inquiry")
    val consentedOn = date("consented_on")
    val signer = enumerationByName("signer", 20, AccidentDisclosureConsentSigner::class)
    val explainedBy = long("explained_by")
    val patientFileId = long("patient_file_id")
    val revokedOn = date("revoked_on").nullable()

    override fun idOf(record: AccidentDisclosureConsent) = record.id
    override fun read(row: ResultRow) = AccidentDisclosureConsent(
        row[id],
        row[patientTrafficAccidentId],
        row[trafficAccidentInsurerId],
        row[coversCertificate],
        row[coversStatement],
        row[coversResidualCertificate],
        row[coversImage],
        row[coversInquiry],
        row[consentedOn],
        row[signer],
        row[explainedBy],
        row[patientFileId],
        row[revokedOn],
    )
    override fun write(to: UpdateBuilder<*>, record: AccidentDisclosureConsent) {
        to[patientTrafficAccidentId] = record.patientTrafficAccidentId
        to[trafficAccidentInsurerId] = record.trafficAccidentInsurerId
        to[coversCertificate] = record.coversCertificate
        to[coversStatement] = record.coversStatement
        to[coversResidualCertificate] = record.coversResidualCertificate
        to[coversImage] = record.coversImage
        to[coversInquiry] = record.coversInquiry
        to[consentedOn] = record.consentedOn
        to[signer] = record.signer
        to[explainedBy] = record.explainedBy
        to[patientFileId] = record.patientFileId
        to[revokedOn] = record.revokedOn
    }
}

/** 保険会社との連絡の記録：向き */
enum class InsurerContactDirection { 受けた, かけた }

/** 保険会社との連絡の記録：種類 */
enum class InsurerContactKind { 一括対応の開始, 一括対応の終了, 治療の照会, 減額の申し入れ, 入金の問い合わせ, その他 }

@GraphQLDescription("保険会社との連絡の記録。追加だけができ、書き換えない。")
data class InsurerContact(
    val id: Long = 0,
    @GraphQLDescription("事故") val patientTrafficAccidentId: Long,
    @GraphQLDescription("保険会社") val trafficAccidentInsurerId: Long? = null,
    @GraphQLDescription("向き") val direction: InsurerContactDirection,
    @GraphQLDescription("種類") val kind: InsurerContactKind,
    @GraphQLDescription("内容") val content: String,
    @GraphQLDescription("連絡した日時") val contactedAt: OffsetDateTime,
    @GraphQLDescription("記録した職員") val staffId: Long,
)

object InsurerContactTable : RecordTable<InsurerContact>("insurer_contact", "保険会社との連絡の記録") {
    val patientTrafficAccidentId = long("patient_traffic_accident_id")
    val trafficAccidentInsurerId = long("traffic_accident_insurer_id").nullable()
    val direction = enumerationByName("direction", 10, InsurerContactDirection::class)
    val kind = enumerationByName("kind", 30, InsurerContactKind::class)
    val content = varchar("content", 2000)
    val contactedAt = timestampWithTimeZone("contacted_at")
    val staffId = long("staff_id")

    override fun idOf(record: InsurerContact) = record.id
    override fun read(row: ResultRow) = InsurerContact(
        row[id],
        row[patientTrafficAccidentId],
        row[trafficAccidentInsurerId],
        row[direction],
        row[kind],
        row[content],
        row[contactedAt],
        row[staffId],
    )
    override fun write(to: UpdateBuilder<*>, record: InsurerContact) {
        to[patientTrafficAccidentId] = record.patientTrafficAccidentId
        to[trafficAccidentInsurerId] = record.trafficAccidentInsurerId
        to[direction] = record.direction
        to[kind] = record.kind
        to[content] = record.content
        to[contactedAt] = record.contactedAt
        to[staffId] = record.staffId
    }
}
