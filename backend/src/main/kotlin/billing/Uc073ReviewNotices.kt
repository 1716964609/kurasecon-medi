package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.FileStorage
import com.sunlightjetrans.kurasecon.medi.common.JST
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.get
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.notFound
import com.sunlightjetrans.kurasecon.medi.common.parseYearMonth
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.serialize
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationDepartmentTable
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceChanges
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationTable
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitution
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitutionTable
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientHealthInsurance
import com.sunlightjetrans.kurasecon.medi.karte.PatientHealthInsuranceInsuranceSystem
import com.sunlightjetrans.kurasecon.medi.karte.PatientHealthInsuranceRelationship
import com.sunlightjetrans.kurasecon.medi.karte.PatientHealthInsuranceTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import com.sunlightjetrans.kurasecon.medi.karte.StaffTable
import com.sunlightjetrans.kurasecon.medi.order.OrderTable
import java.math.BigDecimal
import java.security.MessageDigest
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import org.jetbrains.exposed.v1.core.Expression
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.count
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.innerJoin
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.core.sum
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll

@GraphQLDescription("審査支払機関に置いてある通知")
data class ReviewNoticeOffer(val id: Long, val fileName: String, val kind: ReviewNoticeKind, val claimMonth: String, val payer: ReviewNoticePayer)

data class DownloadedNotice(val storageKey: String, val fileName: String)

@GraphQLDescription("審査支払機関が変えた保険の候補。職員が確認すると、患者の保険に反映する（A2）")
data class InsurerCandidate(val insurerNumber: String, val symbol: String?, val number: String?, val validFrom: LocalDate?, val currentInsurerNumber: String?, val isConfirmed: Boolean)

data class ReviewAdjustmentView(
    val adjustment: ReviewAdjustment, @GraphQLDescription("算定した受診またはオーダーの担当医") val doctorName: String?, val insurer: InsurerCandidate?,
    @GraphQLDescription("この変更箇所についての再審査の申出、またはレセプトの取下げ") val request: ReassessmentRequest?,
)

@GraphQLDescription("患者ごとの変更箇所。receipt が空なら未対応で、matchReviewAdjustment で選ぶ（A3）")
data class ReviewedReceiptView(
    val receipt: Receipt?, val patient: Patient?, val patientNumber: String?, val patientName: String, val treatmentMonth: String, val scope: ReviewAdjustmentScope,
    @GraphQLDescription("請求した点数") val claimedPoints: Int?,
    @GraphQLDescription("決定と再審査の結果を反映した点数。ほかの通知の分も含む") val receivablePoints: Int?,
    @GraphQLDescription("受け取るべき金額。患者の負担を含む医療費（1 点 10 円）で、食事を含まない") val receivableAmount: BigDecimal?,
    val adjustments: List<ReviewAdjustmentView>,
)

@GraphQLDescription("通知と、患者ごとの変更箇所")
data class ReviewNoticeView(val notice: ReviewNotice, @GraphQLDescription("すべての変更箇所に、対応を決めたか") val isProcessed: Boolean, val receipts: List<ReviewedReceiptView>)

@GraphQLDescription("請求の取下げの申出（FR-128）")
data class ClaimWithdrawal(
    val request: ReassessmentRequest, val receipt: Receipt, val patient: Patient, @GraphQLDescription("請求した月") val claimMonth: String,
    @GraphQLDescription("提出先。保険の内容が変わって決まらなければ空") val payer: ReviewNoticePayer?,
)

@GraphQLDescription("再審査の申出書、または取下げの依頼書の内容")
data class ReassessmentDocument(
    val request: ReassessmentRequest, val institution: MedicalInstitution, val receipt: Receipt, val patient: Patient, val payer: ReviewNoticePayer, val claimMonth: String, val insurerNumber: String?,
    val itemName: String?, val pointDifference: Int?, @GraphQLDescription("審査支払機関が示した、減点の理由") val reviewReason: String?,
)

data class ReviewStatistic(@GraphQLDescription("項目、理由、または医師の名前") val name: String, val code: String?, val count: Int, @GraphQLDescription("減点の合計。正の数で示す") val reducedPoints: Long)

@GraphQLDescription("減点の集計。減点の多い順（BR-219）")
data class ReviewStatistics(val byItem: List<ReviewStatistic>, val byReason: List<ReviewStatistic>, val byDoctor: List<ReviewStatistic>, val totalCount: Int, val totalReducedPoints: Long)

/** 項目を算定した診療行為と、その担当医 */
private object BilledItems {
    class Billed(val patientId: Long, val month: String, val scope: ReceiptScope, val code: String?, val procedureId: Long?, val doctorId: Long?)

    fun of(receipts: Collection<Receipt>): List<Billed> = receipts.groupBy { it.treatmentMonth }.flatMap { (month, own) ->
        val patientIds = own.map { it.patientId }.toSet()
        val from = YearMonth.parse(month)
        val outpatient = CalculationItemTable.innerJoin(CalculationUnitTable, { calculationUnitId }, { id }).innerJoin(SessionAccountingTable, { CalculationUnitTable.sessionAccountingId }, { id })
            .innerJoin(SessionTable, { SessionAccountingTable.sessionId }, { id }).selectAll().where {
                (SessionTable.patientId inList patientIds) and (SessionTable.scheduledAt greaterEq from.atDay(1).atJst()) and (SessionTable.scheduledAt less from.plusMonths(1).atDay(1).atJst())
            }.map { Row(it[SessionTable.patientId], ReceiptScope.外来, CalculationItemTable.read(it), it[CalculationUnitTable.costInvocationId], it[SessionTable.doctorId]) }
        val stayed = CalculationItemTable.innerJoin(CalculationUnitTable, { calculationUnitId }, { id }).innerJoin(CostCalendarTable, { CalculationUnitTable.costCalendarId }, { id })
            .innerJoin(HospitalizationTable, { CostCalendarTable.hospitalizationId }, { id }).selectAll().where { (HospitalizationTable.patientId inList patientIds) and (CostCalendarTable.yearMonth eq month) }
            .map { it[HospitalizationTable.id] to Row(it[HospitalizationTable.patientId], ReceiptScope.入院, CalculationItemTable.read(it), it[CalculationUnitTable.costInvocationId], null) }
        val attending = HospitalizationDepartmentTable.list {
            (HospitalizationDepartmentTable.hospitalizationId inList stayed.map { it.first }.toSet()) and (HospitalizationDepartmentTable.isCompleted eq true) and (HospitalizationDepartmentTable.startDate lessEq from.atEndOfMonth())
        }.groupBy { it.hospitalizationId }.mapValues { (_, all) -> all.maxBy { it.startDate!! }.doctorId }
        val rows = outpatient + stayed.map { (stay, row) -> row.copy(doctorId = attending[stay]) }
        val invocations = CostInvocationTable.listByIds(rows.mapNotNull { it.invocationId }.toSet()).filterValues { it.sourceKind == CostInvocationSourceKind.オーダー }
        val orders = OrderTable.listByIds(invocations.values.map { it.sourceId }.toSet())
        val masters = ItemMasters.of(rows.map { it.item })
        rows.map { row -> Billed(row.patientId, month, row.scope, masters.codeOf(row.item), row.item.medicalProcedureMasterId, row.invocationId?.let(invocations::get)?.let { orders[it.sourceId]?.doctorId } ?: row.doctorId) }
    }

    private data class Row(val patientId: Long, val scope: ReceiptScope, val item: CalculationItem, val invocationId: Long?, val doctorId: Long?)

    fun List<Billed>.find(receipt: Receipt, code: String?): Billed? =
        if (code == null) null else firstOrNull { it.patientId == receipt.patientId && it.month == receipt.treatmentMonth && it.scope == receipt.scope && it.code == code }
}

/** 審査支払機関の通知の処理（UC-073） */
class ReviewNotices(private val storage: FileStorage, private val claimFiles: ClaimFiles, private val online: OnlineClaims) {
    private fun read(key: String) = storage.open(storage.get(key)).use { it.readBytes() }

    fun download(offerId: Long): DownloadedNotice {
        val offer = online.notices().find { it.id == offerId } ?: notFound("通知")
        return DownloadedNotice(storage.save(institutionId(), ClaimFiles.MIME_TYPE, online.downloadNotice(offerId).inputStream()).key, offer.fileName)
    }

    /** 手順 1・2 */
    fun import(storageKey: String): ReviewNotice {
        val bytes = read(storageKey)
        serialize("review-notices")
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()
        ReviewNoticeTable.list { ReviewNoticeTable.contentHash eq hash }.firstOrNull()?.let { reject("このファイルは、${it.receivedAt.atZoneSameInstant(JST).format(DATE_TIME)} に取り込み済みです") }
        val content = KakuuNoticeFormat.parse(bytes)
        if (content.institutionCode != claimFiles.requireInstitutionCode().institutionCode) reject("ほかの医療機関の通知です")
        val references = content.rows.associateWith { ClaimReference(it.patientNumber, "${it.treatmentMonth}", it.scope, it.insurerNumber, null) }
        val receipts = AcceptedReceipts.find(references.values, UkeFilePayer.valueOf(content.payer.name))
        val billed = BilledItems.of(receipts.values.toSet())
        val notice = ReviewNoticeTable.add(ReviewNotice(0, institutionId(), content.kind, "${content.claimMonth}", content.payer, storageKey, AppClock.now(), hash, content.paidAmount))
        ReviewAdjustmentTable.addAll(
            content.rows.map { row ->
                val receipt = receipts[references.getValue(row)]
                val item = receipt?.let { with(BilledItems) { billed.find(it, row.itemCode) } }
                // コードが見つからなくても、項目の名前に残して集計できるようにする
                val name = row.itemName ?: row.itemCode
                ReviewAdjustment(
                    0, notice.id, receipt?.id, item?.procedureId, row.pointDifference, row.reasonCode, row.reason, row.newInsurerNumber, row.newSymbol, row.newNumber, row.insurerChangedOn, false,
                    row.patientNumber, row.patientName, "${row.treatmentMonth}", ReviewAdjustmentScope.valueOf(row.scope.name), name, item?.doctorId, ReviewAdjustmentDecision.未処理,
                )
            },
        )
        return notice
    }

    private fun requestsOf(receiptIds: Collection<Long>) = ReassessmentRequestTable.list { ReassessmentRequestTable.receiptId inList receiptIds.toSet() }

    fun view(notices: List<ReviewNotice>): List<ReviewNoticeView> {
        val own = ReviewAdjustmentTable.list { ReviewAdjustmentTable.reviewNoticeId inList notices.map { it.id } }
        val receipts = ReceiptTable.listByIds(own.mapNotNull { it.receiptId }.toSet())
        // 一つのレセプトに、いくつもの通知が届くことがある
        val all = ReviewAdjustmentTable.list { ReviewAdjustmentTable.receiptId inList receipts.keys }.groupBy { it.receiptId }
        val months = ReviewNoticeTable.listByIds(all.values.flatten().map { it.reviewNoticeId }.toSet()).mapValues { it.value.claimMonth }
        val requests = requestsOf(receipts.keys).groupBy { it.receiptId }
        val patients = PatientTable.listByIds(receipts.values.map { it.patientId }.toSet())
        val doctors = StaffTable.listByIds(own.mapNotNull { it.doctorId }.toSet())
        val groups = ClaimGroups(receipts.values.map { it.insuranceCombinationId })
        return notices.map { notice ->
            val adjustments = own.filter { it.reviewNoticeId == notice.id }
            val views = adjustments.groupBy { it.receiptId to (if (it.receiptId == null) listOf(it.patientNumber, it.patientName, it.treatmentMonth, it.scope) else null) }.values.map { same ->
                val first = same.first()
                val receipt = first.receiptId?.let(receipts::getValue)
                val filed = receipt?.let { requests[it.id] }.orEmpty()
                val current = receipt?.let { groups.combinations.getValue(it.insuranceCombinationId).patientHealthInsuranceId }?.let(groups.insurances::getValue)
                val points = receipt?.let { receivableOf(it, all[it.id].orEmpty(), filed, months) }
                ReviewedReceiptView(
                    receipt, receipt?.let { patients.getValue(it.patientId) }, first.patientNumber, first.patientName, first.treatmentMonth, first.scope, receipt?.totalPoints, points, points?.let { Calculators.medicalCost(BigDecimal(it)) },
                    same.map { ReviewAdjustmentView(it, it.doctorId?.let(doctors::getValue)?.name, candidateOf(it, current), requestOf(it, filed)) },
                )
            }
            ReviewNoticeView(notice, adjustments.none { it.decision == ReviewAdjustmentDecision.未処理 }, views)
        }
    }

    private fun candidateOf(adjustment: ReviewAdjustment, current: PatientHealthInsurance?) =
        adjustment.newInsurerNumber?.let { InsurerCandidate(it, adjustment.newSymbol, adjustment.newNumber, adjustment.insurerChangedOn, current?.insurerNumber, adjustment.isInsuranceConfirmed) }

    private fun requestOf(adjustment: ReviewAdjustment, filed: List<ReassessmentRequest>): ReassessmentRequest? = when (adjustment.decision) {
        ReviewAdjustmentDecision.再審査 -> filed.lastOrNull { it.reviewAdjustmentId == adjustment.id }
        ReviewAdjustmentDecision.修正して再請求 -> filed.lastOrNull { it.kind == ReassessmentRequestKind.取下げ }
        else -> null
    }

    /** 手順 4、A4。受け入れたものと、再審査で認められなかったものだけを引く。取り下げた請求は、もう一度請求するまで 0 点 */
    private fun receivableOf(receipt: Receipt, adjustments: List<ReviewAdjustment>, filed: List<ReassessmentRequest>, months: Map<Long, String>): Int {
        val isWithdrawn = filed.any { it.result == ReassessmentRequestResult.取下げ済 }
        if (isWithdrawn && receipt.ukeFileId == null) return 0
        // 取り下げる前の通知は、請求し直したレセプトには当てはまらない
        val current = if (isWithdrawn) adjustments.filter { months.getValue(it.reviewNoticeId) >= "${Receipts.claimMonthOf(receipt)}" } else adjustments
        val rejected = filed.filter { it.result == ReassessmentRequestResult.原審どおり }.mapNotNull { it.reviewAdjustmentId }.toSet()
        return receipt.totalPoints + current.filter { it.decision == ReviewAdjustmentDecision.受け入れ || (it.decision == ReviewAdjustmentDecision.再審査 && it.id in rejected) }.sumOf { it.pointDifference }
    }

    private fun lockWithNotice(adjustmentId: Long): Pair<ReviewAdjustment, ReviewNotice> {
        val notice = ReviewNoticeTable.lock(ReviewAdjustmentTable.get(adjustmentId).reviewNoticeId)
        return ReviewAdjustmentTable.lock(adjustmentId) to notice
    }

    /** 手順 3・4。申し出る前なら、決め直せる */
    fun decide(adjustmentId: Long, decision: ReviewAdjustmentDecision, reason: String?): ReviewNotice {
        val (adjustment, notice) = lockWithNotice(adjustmentId)
        if (decision == ReviewAdjustmentDecision.未処理) reject("受け入れ、再審査、修正して再請求のどれかを選んでください")
        val needsRequest = decision != ReviewAdjustmentDecision.受け入れ
        if (needsRequest && adjustment.receiptId == null) reject("元のレセプトが見つかっていません。先に、レセプトを選んでください")
        if (needsRequest && reason.isNullOrBlank()) reject("申出の理由を入力してください")
        val filed = adjustment.receiptId?.let { requestsOf(listOf(it)) }.orEmpty()
        val old = requestOf(adjustment, filed)
        if (old != null && old.status != ReassessmentRequestStatus.作成中) reject("すでに申し出ているので、対応を変えられません")
        if (old != null) {
            // 取下げは、レセプトに一つ。ほかの箇所でも使っていれば残す
            val isShared = old.kind == ReassessmentRequestKind.取下げ &&
                ReviewAdjustmentTable.exists { (ReviewAdjustmentTable.receiptId eq old.receiptId) and (ReviewAdjustmentTable.id neq adjustment.id) and (ReviewAdjustmentTable.decision eq ReviewAdjustmentDecision.修正して再請求) }
            if (!isShared) ReassessmentRequestTable.remove(old.id)
        }
        ReviewAdjustmentTable.save(adjustment.copy(decision = decision))
        when (decision) {
            ReviewAdjustmentDecision.再審査 -> {
                if (requestsOf(listOf(adjustment.receiptId!!)).any { it.kind == ReassessmentRequestKind.取下げ && it.status != ReassessmentRequestStatus.結果済 }) reject("取下げを申し出るレセプトなので、再審査は求められません")
                addRequest(adjustment.receiptId, adjustment.id, ReassessmentRequestKind.再審査, reason!!)
            }
            ReviewAdjustmentDecision.修正して再請求 -> withdraw(adjustment.receiptId!!, reason!!)
            else -> Unit
        }
        return notice
    }

    private fun addRequest(receiptId: Long, adjustmentId: Long?, kind: ReassessmentRequestKind, reason: String): ReassessmentRequest {
        if (reason.length > MAX_REASON) reject("理由は $MAX_REASON 字までにしてください")
        return ReassessmentRequestTable.add(ReassessmentRequest(0, receiptId, adjustmentId, kind, reason.trim(), ReassessmentRequestStatus.作成中))
    }

    /** FR-128：請求の取下げ。作成中のものがあれば、理由だけを直す */
    fun withdraw(receiptId: Long, reason: String): ReassessmentRequest {
        val receipt = ReceiptTable.lock(receiptId)
        if (reason.isBlank()) reject("取下げの理由を入力してください")
        val file = receipt.ukeFileId?.let(UkeFileTable::get)
        if (file == null || file.status != UkeFileStatus.受理) reject("審査支払機関が受理した請求だけを取り下げられます")
        if (file.payer == UkeFilePayer.労災) reject("労災の請求の取下げは、ここでは作成できません")
        val open = requestsOf(listOf(receiptId)).filter { it.status != ReassessmentRequestStatus.結果済 }
        if (open.any { it.kind == ReassessmentRequestKind.再審査 }) reject("再審査を求めているレセプトです。先に、再審査の結果を入力するか、対応を変えてください")
        val old = open.firstOrNull() ?: return addRequest(receiptId, null, ReassessmentRequestKind.取下げ, reason)
        if (old.status != ReassessmentRequestStatus.作成中) reject("すでに取下げを申し出ています")
        if (reason.length > MAX_REASON) reject("理由は $MAX_REASON 字までにしてください")
        return ReassessmentRequestTable.save(old.copy(reason = reason.trim()))
    }

    /** 取下げの申出。新しい順。結果が出たものは増え続けるので、診療月で絞る */
    fun withdrawals(statuses: List<ReassessmentRequestStatus>, month: YearMonth?): List<ClaimWithdrawal> {
        if (month == null && ReassessmentRequestStatus.結果済 in statuses) reject("結果が出た取下げを見るときは、診療月を選んでください")
        val rows = ReassessmentRequestTable.innerJoin(ReceiptTable, { receiptId }, { id }).selectAll().where {
            val isChosen = (ReassessmentRequestTable.kind eq ReassessmentRequestKind.取下げ) and (ReassessmentRequestTable.status inList statuses)
            if (month == null) isChosen else isChosen and (ReceiptTable.treatmentMonth eq month.toString())
        }.map { ReassessmentRequestTable.read(it) to ReceiptTable.read(it) }.sortedByDescending { it.first.id }
        val patients = PatientTable.listByIds(rows.map { it.second.patientId }.toSet())
        val groups = ClaimGroups(rows.map { it.second.insuranceCombinationId })
        return rows.map { (request, receipt) ->
            ClaimWithdrawal(request, receipt, patients.getValue(receipt.patientId), "${Receipts.claimMonthOf(receipt)}", groups.payerOf(receipt.insuranceCombinationId)?.let { ReviewNoticePayer.valueOf(it.name) })
        }
    }

    /** 手順 5・6 */
    fun submit(requestId: Long): ReassessmentDocument {
        val request = ReassessmentRequestTable.lock(requestId)
        if (request.status != ReassessmentRequestStatus.作成中) reject("すでに申し出ています")
        return document(ReassessmentRequestTable.save(request.copy(status = ReassessmentRequestStatus.申出中, submittedOn = AppClock.today())))
    }

    fun document(request: ReassessmentRequest): ReassessmentDocument {
        val receipt = ReceiptTable.get(request.receiptId)
        val adjustment = request.reviewAdjustmentId?.let(ReviewAdjustmentTable::get)
        val groups = ClaimGroups(listOf(receipt.insuranceCombinationId))
        val insurance = groups.insurances.values.singleOrNull()
        val payer = groups.payerOf(receipt.insuranceCombinationId) ?: reject("このレセプトには、提出先がありません")
        return ReassessmentDocument(
            request, MedicalInstitutionTable.get(institutionId()), receipt, PatientTable.get(receipt.patientId), ReviewNoticePayer.valueOf(payer.name), "${Receipts.claimMonthOf(receipt)}", insurance?.insurerNumber,
            adjustment?.itemName, adjustment?.pointDifference, adjustment?.reason,
        )
    }

    /** A4。取下げが済んだレセプトは、直せるように請求から外す */
    fun finish(requestId: Long, result: ReassessmentRequestResult): ReassessmentRequest {
        val request = ReassessmentRequestTable.lock(requestId)
        if (request.status != ReassessmentRequestStatus.申出中) reject("申出中のものにだけ、結果を入力できます")
        if ((request.kind == ReassessmentRequestKind.取下げ) != (result == ReassessmentRequestResult.取下げ済)) reject("取下げの結果は「取下げ済」、再審査の結果は「復活」か「原審どおり」にしてください")
        if (request.kind == ReassessmentRequestKind.取下げ) {
            serialize("receipts:${ReceiptTable.get(request.receiptId).treatmentMonth}")
            ReceiptTable.save(ReceiptTable.lock(request.receiptId).copy(status = ReceiptStatus.請求保留, ukeFileId = null))
        }
        return ReassessmentRequestTable.save(request.copy(status = ReassessmentRequestStatus.結果済, result = result))
    }

    /** A3：選べるレセプト。通知と同じ診療月、入外、提出先の、受理されたもの */
    fun candidates(adjustmentId: Long): List<ReceiptView> {
        val adjustment = ReviewAdjustmentTable.get(adjustmentId)
        val payer = UkeFilePayer.valueOf(ReviewNoticeTable.get(adjustment.reviewNoticeId).payer.name)
        val receipts = ReceiptTable.list { (ReceiptTable.treatmentMonth eq adjustment.treatmentMonth) and (ReceiptTable.scope eq ReceiptScope.valueOf(adjustment.scope.name)) }
        return Receipts.view(AcceptedReceipts.acceptedOf(receipts, payer))
    }

    /** A3：同じ通知の、同じレセプトの変更箇所を、まとめて対応させる */
    fun match(adjustmentId: Long, receiptId: Long): ReviewNotice {
        val (adjustment, notice) = lockWithNotice(adjustmentId)
        if (adjustment.receiptId != null) reject("すでに元のレセプトと対応しています")
        val receipt = ReceiptTable.get(receiptId)
        if (receipt.treatmentMonth != adjustment.treatmentMonth || receipt.scope.name != adjustment.scope.name) reject("診療月と入外が、通知と同じレセプトを選んでください")
        if (AcceptedReceipts.acceptedOf(listOf(receipt), UkeFilePayer.valueOf(notice.payer.name)).isEmpty()) reject("この提出先が受理したレセプトではありません")
        val billed = BilledItems.of(listOf(receipt))
        val codes = KakuuNoticeFormat.parse(read(notice.storageKey)).rows
        ReviewAdjustmentTable.list { ReviewAdjustmentTable.reviewNoticeId eq notice.id }.zip(codes)
            .filter { (it) -> it.receiptId == null && it.patientNumber == adjustment.patientNumber && it.patientName == adjustment.patientName && it.treatmentMonth == adjustment.treatmentMonth && it.scope == adjustment.scope }
            .forEach { (it, row) ->
                val item = with(BilledItems) { billed.find(receipt, row.itemCode) }
                ReviewAdjustmentTable.overwrite(it.copy(receiptId = receiptId, medicalProcedureMasterId = item?.procedureId, doctorId = item?.doctorId))
            }
        return notice
    }

    /** A2、BR-218：日付で分けて振り替えられたときも、変更先ごとに反映する。請求したレセプトは変えない */
    fun confirmInsurer(adjustmentId: Long, input: InsurerConfirmationInput): ReviewNotice {
        val (adjustment, notice) = lockWithNotice(adjustmentId)
        val insurerNumber = adjustment.newInsurerNumber ?: reject("保険の変更の通知ではありません")
        if (adjustment.isInsuranceConfirmed) reject("すでに確認しています")
        val receipt = ReceiptTable.get(adjustment.receiptId ?: reject("元のレセプトが見つかっていません。先に、レセプトを選んでください"))
        val current = InsuranceCombinationTable.get(receipt.insuranceCombinationId).patientHealthInsuranceId?.let(PatientHealthInsuranceTable::get)
        val number = input.number ?: adjustment.newNumber ?: reject("新しい保険の番号を入力してください")
        val validFrom = input.validFrom ?: adjustment.insurerChangedOn ?: reject("新しい保険の開始日を入力してください")
        InsuranceChanges.replace(
            PatientHealthInsurance(
                0, receipt.patientId, input.insuranceSystem ?: current?.insuranceSystem ?: reject("保険制度を選んでください"), insurerNumber, input.symbol ?: adjustment.newSymbol, number,
                input.relationship ?: current?.relationship ?: reject("本人か家族かを選んでください"), input.burdenRate ?: current?.burdenRate ?: reject("負担割合を入力してください"), validFrom, null,
            ),
        )
        ReviewAdjustmentTable.save(adjustment.copy(isInsuranceConfirmed = true))
        return notice
    }

    /** A1、BR-219。増減点連絡書で減点されたものだけを数える */
    fun statistics(from: YearMonth, to: YearMonth): ReviewStatistics {
        if (from > to) reject("期間の終わりが、始まりより前です")
        val points = ReviewAdjustmentTable.pointDifference.sum()
        val count = ReviewAdjustmentTable.id.count()
        fun <T> grouped(vararg keys: Expression<*>, read: (ResultRow) -> T): List<Triple<T, Int, Long>> =
            ReviewAdjustmentTable.innerJoin(ReviewNoticeTable, { reviewNoticeId }, { id }).select(keys.toList() + listOf(points, count)).where {
                (ReviewNoticeTable.claimMonth greaterEq "$from") and (ReviewNoticeTable.claimMonth lessEq "$to") and (ReviewNoticeTable.kind eq ReviewNoticeKind.増減点連絡書) and (ReviewAdjustmentTable.pointDifference less 0)
            }.groupBy(*keys).map { Triple(read(it), it[count].toInt(), -(it[points] ?: 0).toLong()) }
        val doctors = grouped(ReviewAdjustmentTable.doctorId) { it[ReviewAdjustmentTable.doctorId] }
        val names = StaffTable.listByIds(doctors.mapNotNull { it.first })
        fun List<ReviewStatistic>.sorted() = sortedWith(compareByDescending<ReviewStatistic> { it.reducedPoints }.thenBy { it.name })
        return ReviewStatistics(
            grouped(ReviewAdjustmentTable.itemName) { it[ReviewAdjustmentTable.itemName] }.map { (name, count, sum) -> ReviewStatistic(name ?: "項目の指定なし", null, count, sum) }.sorted(),
            grouped(ReviewAdjustmentTable.reasonCode, ReviewAdjustmentTable.reason) { it[ReviewAdjustmentTable.reasonCode] to it[ReviewAdjustmentTable.reason] }
                .map { (key, count, sum) -> ReviewStatistic(key.second ?: "理由の記載なし", key.first, count, sum) }.sorted(),
            doctors.map { (id, count, sum) -> ReviewStatistic(id?.let(names::getValue)?.name ?: "医師が分からないもの", null, count, sum) }.sorted(), doctors.sumOf { it.second }, doctors.sumOf { it.third },
        )
    }

    private companion object {
        const val MAX_REASON = 2000
        val DATE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    }
}

@GraphQLDescription("新しい保険の内容。省いたものは、通知の候補と、請求したときの保険から補う")
data class InsurerConfirmationInput(
    val insuranceSystem: PatientHealthInsuranceInsuranceSystem? = null, val symbol: String? = null, val number: String? = null, val relationship: PatientHealthInsuranceRelationship? = null, val burdenRate: Int? = null,
    val validFrom: LocalDate? = null,
)

class ReviewNoticeQuery(private val notices: ReviewNotices, private val online: OnlineClaims) : Query {
    @GraphQLDescription("UC-073：審査支払機関に置いてある通知（シミュレーター）")
    fun availableReviewNotices(): List<ReviewNoticeOffer> = online.notices()

    @GraphQLDescription("UC-073 手順 2：取り込んだ通知。請求月で絞る。新しい順")
    fun reviewNotices(from: String, to: String): List<ReviewNoticeView> {
        val (first, last) = parseYearMonth(from).toString() to parseYearMonth(to).toString()
        return notices.view(ReviewNoticeTable.list { (ReviewNoticeTable.claimMonth greaterEq first) and (ReviewNoticeTable.claimMonth lessEq last) }.sortedByDescending { it.id })
    }

    @GraphQLDescription("UC-073 手順 2：一つの通知の、患者ごとの変更箇所")
    fun reviewNotice(id: Long): ReviewNoticeView = notices.view(listOf(ReviewNoticeTable.get(id))).single()

    @GraphQLDescription("UC-073 A3：未対応の変更箇所に、対応させられるレセプト")
    fun reviewMatchCandidates(adjustmentId: Long): List<ReceiptView> = notices.candidates(adjustmentId)

    @GraphQLDescription("UC-073、FR-128：請求の取下げの申出。通知から作ったものも含む。新しい順。省けば、結果を待っているものだけ。結果が出たものを見るときは、診療月（YYYY-MM）が要る")
    fun claimWithdrawals(
        statuses: List<ReassessmentRequestStatus> = listOf(ReassessmentRequestStatus.作成中, ReassessmentRequestStatus.申出中), treatmentMonth: String? = null,
    ): List<ClaimWithdrawal> = notices.withdrawals(statuses, treatmentMonth?.let(::parseYearMonth))

    @GraphQLDescription("UC-073 手順 6：再審査の申出書、または取下げの依頼書を、もう一度見る")
    fun reassessmentDocument(requestId: Long): ReassessmentDocument = notices.document(ReassessmentRequestTable.get(requestId))

    @GraphQLDescription("UC-073 A1、BR-219：請求月の期間の減点を、項目、理由、医師ごとに集計する")
    fun reviewStatistics(from: String, to: String): ReviewStatistics = notices.statistics(parseYearMonth(from), parseYearMonth(to))
}

class ReviewNoticeMutation(private val notices: ReviewNotices) : Mutation {
    private fun view(notice: ReviewNotice) = notices.view(listOf(notice)).single()

    @GraphQLDescription("UC-073：オンライン請求システム（シミュレーター）から通知をダウンロードする")
    fun downloadReviewNotice(id: Long): DownloadedNotice = notices.download(id)

    @GraphQLDescription("UC-073 手順 1・2：通知を取り込み、元のレセプトと対応させる")
    fun importReviewNotice(storageKey: String): ReviewNoticeView = view(notices.import(storageKey))

    @GraphQLDescription("UC-073 手順 3・4：変更箇所ごとの対応を決める。再審査と、修正して再請求（請求の取下げ）では、理由が要る")
    fun decideReviewAdjustment(id: Long, decision: ReviewAdjustmentDecision, reason: String? = null): ReviewNoticeView = view(notices.decide(id, decision, reason))

    @GraphQLDescription("UC-073 A3：元のレセプトを手で選ぶ。同じ通知の、同じ患者の変更箇所をまとめて対応させる")
    fun matchReviewAdjustment(id: Long, receiptId: Long): ReviewNoticeView = view(notices.match(id, receiptId))

    @GraphQLDescription("UC-073 A2：審査支払機関が変えた保険を確認し、患者の保険に反映する")
    fun confirmReviewedInsurer(id: Long, input: InsurerConfirmationInput = InsurerConfirmationInput()): ReviewNoticeView = view(notices.confirmInsurer(id, input))

    @GraphQLDescription("UC-073、FR-128：通知とは別に、受理された請求の取下げを作成する")
    fun createClaimWithdrawal(receiptId: Long, reason: String): ReassessmentRequest = notices.withdraw(receiptId, reason)

    @GraphQLDescription("UC-073 手順 5・6：再審査の申出書、または取下げの依頼書を出力し、「申出中」にする")
    fun submitReassessment(requestId: Long): ReassessmentDocument = notices.submit(requestId)

    @GraphQLDescription("UC-073 A4：結果を入力し、「結果済」にする。取り下げたレセプトは「請求保留」になり、直して UC-070 で請求し直す")
    fun recordReassessmentResult(requestId: Long, result: ReassessmentRequestResult): ReassessmentRequest = notices.finish(requestId, result)
}
