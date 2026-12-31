package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.time.LocalDate
import java.time.OffsetDateTime

data class DisclosureConsentInput(
    @GraphQLDescription("渡す相手。事故に登録した保険会社") val accidentInsurerId: Long,
    @GraphQLDescription("渡してよい内容。一つ以上（BR-319）") val documents: List<AccidentDocument>,
    val consentedOn: LocalDate, val signer: AccidentDisclosureConsentSigner,
    @GraphQLDescription("署名した同意書。患者ファイルに保存したもの") val patientFileId: Long,
)

data class InsurerContactInput(
    val accidentInsurerId: Long? = null, val direction: InsurerContactDirection, val kind: InsurerContactKind, val content: String,
    @GraphQLDescription("連絡した日時。省けば今") val contactedAt: OffsetDateTime? = null,
)

data class RequiredDocument(val document: AccidentDocument, @GraphQLDescription("有効な同意があるか") val hasConsent: Boolean)

class PaymentRouteQuery : Query {
    @GraphQLDescription("UC-081 手順 4：その支払方法で保険会社に渡す文書と、いま有効な同意があるか")
    fun paymentRouteDocuments(accidentInsurerId: Long, method: AccidentPaymentRouteMethod): List<RequiredDocument> {
        val insurer = TrafficAccidentInsurerTable.get(accidentInsurerId)
        val documents = PaymentRoutes.documentsFor(method)
        val missing = AccidentConsents.missing(AccidentConsents.ofAccidents(listOf(insurer.patientTrafficAccidentId)), insurer.id, documents, AppClock.today())
        return documents.map { RequiredDocument(it, it !in missing) }
    }
}

class PaymentRouteMutation : Mutation {
    @GraphQLDescription("UC-081：「確認中」の期間を、input の支払方法に決める。startDate を省けば「確認中」の始まりから。それより後なら、前日までは「確認中」のまま残る")
    fun decidePaymentRoute(accidentId: Long, input: PaymentRouteInput, startDate: LocalDate? = null): TrafficAccidentView {
        val accident = PatientTrafficAccidentTable.lock(accidentId)
        val undecided = TrafficAccidents.routesOf(listOf(accidentId))[accidentId].orEmpty().filter { it.method == AccidentPaymentRouteMethod.確認中 }
        if (undecided.isEmpty()) reject("支払方法は、もう決まっています。変えるときは、切り替えてください", "BR-316")
        val start = startDate ?: undecided.first().startDate
        val target = undecided.firstOrNull { start in it.period } ?: reject("開始日は、支払方法が「確認中」の期間（${undecided.joinToString("、") { "${it.startDate}～${it.endDate ?: ""}" }}）の中にしてください", "BR-316")
        PaymentRoutes.replace(target, PaymentRoutes.check(accident, input, start).toRoute(), AccidentPaymentRouteEndReason.決定, null)
        return view(accidentId)
    }

    @GraphQLDescription("UC-087 手順 3：第三者行為による傷病届を、患者が保険者に出した日を登録する。空にすると「未提出」に戻す。会計とレセプトは、出していなくても止めない（A3）")
    fun recordIllnessReport(routeId: Long, on: LocalDate? = null): TrafficAccidentView {
        val route = AccidentPaymentRouteTable.lock(routeId)
        val accident = PatientTrafficAccidentTable.get(route.patientTrafficAccidentId)
        if (route.method != AccidentPaymentRouteMethod.健康保険) reject("傷病届は、健康保険で診療している期間にだけ登録できます")
        if (on != null && on !in accident.accidentDate..AppClock.today()) reject("傷病届を出した日を、事故日から今日までの日付にしてください")
        AccidentPaymentRouteTable.overwrite(route.copy(illnessReportStatus = if (on == null) AccidentPaymentRouteIllnessReportStatus.未提出 else AccidentPaymentRouteIllnessReportStatus.提出済, illnessReportOn = on))
        return view(accident.id)
    }

    @GraphQLDescription("UC-081 手順 5・6：同意書を登録する。書いていない相手と内容には使えない（BR-319）")
    fun registerDisclosureConsent(accidentId: Long, input: DisclosureConsentInput): TrafficAccidentView {
        val accident = PatientTrafficAccidentTable.lock(accidentId)
        TrafficAccidents.insurerOf(accidentId, input.accidentInsurerId)
        validate {
            check(input.documents.isNotEmpty(), "BR-319") { "渡してよい内容を一つ以上選んでください" }
            check(input.consentedOn <= AppClock.today()) { "同意日が未来の日付です" }
            check(input.consentedOn >= accident.accidentDate) { "同意日が、事故日より前です" }
            check(PatientFileTable.get(input.patientFileId).patientId == accident.patientId) { "ほかの患者のファイルです" }
        }
        AccidentDisclosureConsentTable.add(
            AccidentDisclosureConsent(
                0, accidentId, input.accidentInsurerId, coversCertificate = AccidentDocument.診断書 in input.documents, coversStatement = AccidentDocument.診療報酬明細書 in input.documents,
                coversResidualCertificate = AccidentDocument.後遺障害診断書 in input.documents, coversImage = AccidentDocument.画像 in input.documents, coversInquiry = AccidentDocument.照会への回答 in input.documents,
                consentedOn = input.consentedOn, signer = input.signer, explainedBy = actor().staffId, patientFileId = input.patientFileId,
            ),
        )
        return view(accidentId)
    }

    @GraphQLDescription("UC-081 A5：同意の取消日を登録する。その日から、この同意では文書を渡せない")
    fun revokeDisclosureConsent(id: Long, on: LocalDate): TrafficAccidentView {
        val consent = AccidentDisclosureConsentTable.lock(id)
        validate {
            check(consent.revokedOn == null) { "この同意は、すでに取り消されています" }
            check(on >= consent.consentedOn) { "取消日が、同意日より前です" }
            check(on <= AppClock.today()) { "取消日が未来の日付です" }
        }
        AccidentDisclosureConsentTable.overwrite(consent.copy(revokedOn = on))
        return view(consent.patientTrafficAccidentId)
    }

    @GraphQLDescription("UC-081 手順 1・2：保険会社との連絡を記録する。書き換えはできない")
    fun recordInsurerContact(accidentId: Long, input: InsurerContactInput): TrafficAccidentView {
        PatientTrafficAccidentTable.get(accidentId)
        input.accidentInsurerId?.let { TrafficAccidents.insurerOf(accidentId, it) }
        val at = input.contactedAt ?: AppClock.now()
        validate {
            check(input.content.isNotBlank() && input.content.length <= 2000) { "内容を 2000 文字までで入力してください" }
            check(at <= AppClock.now()) { "連絡した日時が未来です" }
        }
        InsurerContactTable.add(InsurerContact(0, accidentId, input.accidentInsurerId, input.direction, input.kind, input.content.trim(), at, actor().staffId))
        return view(accidentId)
    }

    private fun view(id: Long) = TrafficAccidents.view(listOf(PatientTrafficAccidentTable.get(id))).single()
}
