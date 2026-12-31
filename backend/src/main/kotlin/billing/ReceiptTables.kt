// レセプト・請求の表（docs/entity-model.md）
package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

/** 患者一人・1 か月・保険 1 種類ごとの診療報酬明細書（レセプト）：入外 */
enum class ReceiptScope { 外来, 入院 }

/** 患者一人・1 か月・保険 1 種類ごとの診療報酬明細書（レセプト）：状態 */
enum class ReceiptStatus { 通常, 請求保留, システム保留, 保留解除 }

@GraphQLDescription("患者一人・1 か月・保険 1 種類ごとの診療報酬明細書（レセプト）。")
data class Receipt(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("保険組合せ") val insuranceCombinationId: Long,
    @GraphQLDescription("診療月") val treatmentMonth: String,
    @GraphQLDescription("入外") val scope: ReceiptScope,
    @GraphQLDescription("状態") val status: ReceiptStatus,
    @GraphQLDescription("実際に請求する月") val claimMonth: String? = null,
    @GraphQLDescription("実日数") val actualDays: Int,
    @GraphQLDescription("合計点数") val totalPoints: Int,
    @GraphQLDescription("このレセプトの最初の日。特記事項が月の途中で始まるときに分ける（BR-198）") val periodStart: LocalDate,
    @GraphQLDescription("このレセプトの最後の日") val periodEnd: LocalDate,
    @GraphQLDescription("最後に入れた請求用のファイル。まだ請求していなければ空") val ukeFileId: Long? = null,
)

object ReceiptTable : RecordTable<Receipt>("receipt", "患者一人・1 か月・保険 1 種類ごとの診療報酬明細書") {
    val patientId = long("patient_id")
    val insuranceCombinationId = long("insurance_combination_id")
    val treatmentMonth = varchar("treatment_month", 7)
    val scope = enumerationByName("scope", 10, ReceiptScope::class)
    val status = enumerationByName("status", 20, ReceiptStatus::class)
    val claimMonth = varchar("claim_month", 7).nullable()
    val actualDays = integer("actual_days")
    val totalPoints = integer("total_points")
    val periodStart = date("period_start")
    val periodEnd = date("period_end")
    val ukeFileId = long("uke_file_id").nullable()

    override fun idOf(record: Receipt) = record.id
    override fun read(row: ResultRow) = Receipt(
        row[id],
        row[patientId],
        row[insuranceCombinationId],
        row[treatmentMonth],
        row[scope],
        row[status],
        row[claimMonth],
        row[actualDays],
        row[totalPoints],
        row[periodStart],
        row[periodEnd],
        row[ukeFileId],
    )
    override fun write(to: UpdateBuilder<*>, record: Receipt) {
        to[patientId] = record.patientId
        to[insuranceCombinationId] = record.insuranceCombinationId
        to[treatmentMonth] = record.treatmentMonth
        to[scope] = record.scope
        to[status] = record.status
        to[claimMonth] = record.claimMonth
        to[actualDays] = record.actualDays
        to[totalPoints] = record.totalPoints
        to[periodStart] = record.periodStart
        to[periodEnd] = record.periodEnd
        to[ukeFileId] = record.ukeFileId
    }
}

/** 摘要欄のコメント。ドメイン図の ReceiptRemarksColumn：入外 */
enum class ReceiptRemarksColumnScope { 外来, 入院 }

@GraphQLDescription("摘要欄のコメント。ドメイン図の ReceiptRemarksColumn。")
data class ReceiptRemarksColumn(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("選択式コメント") val commentMasterId: Long? = null,
    @GraphQLDescription("特定の保険のレセプトだけに載せる") val insuranceCombinationId: Long? = null,
    @GraphQLDescription("内容") val text: String,
    @GraphQLDescription("入外") val scope: ReceiptRemarksColumnScope,
    @GraphQLDescription("開始月") val monthFrom: String,
    @GraphQLDescription("終了月") val monthTo: String? = null,
    @GraphQLDescription("他医療機関受診（UC-026）から自動で作ったときの入院") val hospitalizationId: Long? = null,
    @GraphQLDescription("処方（UC-034 A4）から自動で作ったときのオーダー") val orderId: Long? = null,
)

object ReceiptRemarksColumnTable : RecordTable<ReceiptRemarksColumn>("receipt_remarks_column", "摘要欄のコメント") {
    val patientId = long("patient_id")
    val commentMasterId = long("comment_master_id").nullable()
    val insuranceCombinationId = long("insurance_combination_id").nullable()
    val text = varchar("text", 1000)
    val scope = enumerationByName("scope", 10, ReceiptRemarksColumnScope::class)
    val monthFrom = varchar("month_from", 7)
    val monthTo = varchar("month_to", 7).nullable()
    val hospitalizationId = long("hospitalization_id").nullable()
    val orderId = long("order_id").nullable()

    override fun idOf(record: ReceiptRemarksColumn) = record.id
    override fun read(row: ResultRow) = ReceiptRemarksColumn(
        row[id],
        row[patientId],
        row[commentMasterId],
        row[insuranceCombinationId],
        row[text],
        row[scope],
        row[monthFrom],
        row[monthTo],
        row[hospitalizationId],
        row[orderId],
    )
    override fun write(to: UpdateBuilder<*>, record: ReceiptRemarksColumn) {
        to[patientId] = record.patientId
        to[commentMasterId] = record.commentMasterId
        to[insuranceCombinationId] = record.insuranceCombinationId
        to[text] = record.text
        to[scope] = record.scope
        to[monthFrom] = record.monthFrom
        to[monthTo] = record.monthTo
        to[hospitalizationId] = record.hospitalizationId
        to[orderId] = record.orderId
    }
}

/** 症状詳記。ドメイン図の SymptomDescription：入外 */
enum class SymptomDescriptionScope { 外来, 入院 }

@GraphQLDescription("症状詳記。ドメイン図の SymptomDescription。")
data class SymptomDescription(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("特定の保険のレセプトだけに載せる") val insuranceCombinationId: Long? = null,
    @GraphQLDescription("詳記の区分。四つの項目はすべて必須") val category: String,
    @GraphQLDescription("内容") val text: String,
    @GraphQLDescription("入外") val scope: SymptomDescriptionScope,
    @GraphQLDescription("開始月") val monthFrom: String,
    @GraphQLDescription("終了月") val monthTo: String? = null,
)

object SymptomDescriptionTable : RecordTable<SymptomDescription>("symptom_description", "症状詳記") {
    val patientId = long("patient_id")
    val insuranceCombinationId = long("insurance_combination_id").nullable()
    val category = varchar("category", 50)
    val text = varchar("text", 2000)
    val scope = enumerationByName("scope", 10, SymptomDescriptionScope::class)
    val monthFrom = varchar("month_from", 7)
    val monthTo = varchar("month_to", 7).nullable()

    override fun idOf(record: SymptomDescription) = record.id
    override fun read(row: ResultRow) = SymptomDescription(
        row[id],
        row[patientId],
        row[insuranceCombinationId],
        row[category],
        row[text],
        row[scope],
        row[monthFrom],
        row[monthTo],
    )
    override fun write(to: UpdateBuilder<*>, record: SymptomDescription) {
        to[patientId] = record.patientId
        to[insuranceCombinationId] = record.insuranceCombinationId
        to[category] = record.category
        to[text] = record.text
        to[scope] = record.scope
        to[monthFrom] = record.monthFrom
        to[monthTo] = record.monthTo
    }
}

@GraphQLDescription("特記事項。")
data class ReceiptSpecialNote(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("コード（例：「10 第三」「09 施」）") val code: String,
    @GraphQLDescription("開始日") val startDate: LocalDate,
    @GraphQLDescription("終了日") val endDate: LocalDate? = null,
    @GraphQLDescription("支払方法から自動で付けた特記事項のとき、その支払方法の期間（BR-350）。支払方法が変わると、一緒に変わる") val accidentPaymentRouteId: Long? = null,
)

object ReceiptSpecialNoteTable : RecordTable<ReceiptSpecialNote>("receipt_special_note", "特記事項") {
    val patientId = long("patient_id")
    val code = varchar("code", 5)
    val startDate = date("start_date")
    val endDate = date("end_date").nullable()
    val accidentPaymentRouteId = long("accident_payment_route_id").nullable()

    override fun idOf(record: ReceiptSpecialNote) = record.id
    override fun read(row: ResultRow) = ReceiptSpecialNote(
        row[id],
        row[patientId],
        row[code],
        row[startDate],
        row[endDate],
        row[accidentPaymentRouteId],
    )
    override fun write(to: UpdateBuilder<*>, record: ReceiptSpecialNote) {
        to[patientId] = record.patientId
        to[code] = record.code
        to[startDate] = record.startDate
        to[endDate] = record.endDate
        to[accidentPaymentRouteId] = record.accidentPaymentRouteId
    }
}

/** 請求ファイル（UKE）：提出先 */
enum class UkeFilePayer { 社会保険, 国民健康保険, 労災 }

/** 請求ファイル（UKE）：用途 */
enum class UkeFilePurpose { 請求用, 点検用 }

/** 請求ファイル（UKE）：範囲 */
enum class UkeFileScope { 入外両方, 入院のみ, 外来のみ }

/** 請求ファイル（UKE）：状態。差戻しは、受理のときにエラーが見つかったもの */
enum class UkeFileStatus { 作成中, 作成済, 失敗, 提出済, 受理, 差戻し }

@GraphQLDescription("請求ファイル（UKE）。")
data class UkeFile(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("請求月") val claimMonth: String,
    @GraphQLDescription("提出先") val payer: UkeFilePayer,
    @GraphQLDescription("用途") val purpose: UkeFilePurpose,
    @GraphQLDescription("範囲") val scope: UkeFileScope,
    @GraphQLDescription("労災の提出先（労働基準監督署）") val laborOffice: String? = null,
    @GraphQLDescription("ファイル名（例：RECEIPTC.UKE）") val fileName: String,
    @GraphQLDescription("S3 でのファイル（Shift_JIS）の場所。作成が終わるまで空") val storageKey: String? = null,
    @GraphQLDescription("状態。差戻しは、受理のときにエラーが見つかったもの") val status: UkeFileStatus,
    @GraphQLDescription("入れたレセプトの件数") val receiptCount: Int,
    @GraphQLDescription("入れたレセプトの合計点数") val totalPoints: Long,
    @GraphQLDescription("オンライン請求システムで提出した日時") val submittedAt: OffsetDateTime? = null,
    @GraphQLDescription("作成に失敗した理由、または受理の検査の結果") val resultMessage: String? = null,
    @GraphQLDescription("再請求のもとになった返戻ファイル。最初の請求では空") val returnFileId: Long? = null,
    @GraphQLDescription("作成日時") val generatedAt: OffsetDateTime,
)

object UkeFileTable : RecordTable<UkeFile>("uke_file", "請求ファイル") {
    val medicalInstitutionId = long("medical_institution_id")
    val claimMonth = varchar("claim_month", 7)
    val payer = enumerationByName("payer", 20, UkeFilePayer::class)
    val purpose = enumerationByName("purpose", 10, UkeFilePurpose::class)
    val scope = enumerationByName("scope", 20, UkeFileScope::class)
    val laborOffice = varchar("labor_office", 100).nullable()
    val fileName = varchar("file_name", 100)
    val storageKey = varchar("storage_key", 500).nullable()
    val status = enumerationByName("status", 10, UkeFileStatus::class)
    val receiptCount = integer("receipt_count")
    val totalPoints = long("total_points")
    val submittedAt = timestampWithTimeZone("submitted_at").nullable()
    val resultMessage = varchar("result_message", 1000).nullable()
    val returnFileId = long("return_file_id").nullable()
    val generatedAt = timestampWithTimeZone("generated_at")

    override fun idOf(record: UkeFile) = record.id
    override fun read(row: ResultRow) = UkeFile(
        row[id],
        row[medicalInstitutionId],
        row[claimMonth],
        row[payer],
        row[purpose],
        row[scope],
        row[laborOffice],
        row[fileName],
        row[storageKey],
        row[status],
        row[receiptCount],
        row[totalPoints],
        row[submittedAt],
        row[resultMessage],
        row[returnFileId],
        row[generatedAt],
    )
    override fun write(to: UpdateBuilder<*>, record: UkeFile) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[claimMonth] = record.claimMonth
        to[payer] = record.payer
        to[purpose] = record.purpose
        to[scope] = record.scope
        to[laborOffice] = record.laborOffice
        to[fileName] = record.fileName
        to[storageKey] = record.storageKey
        to[status] = record.status
        to[receiptCount] = record.receiptCount
        to[totalPoints] = record.totalPoints
        to[submittedAt] = record.submittedAt
        to[resultMessage] = record.resultMessage
        to[returnFileId] = record.returnFileId
        to[generatedAt] = record.generatedAt
    }
}

/** UKE の作成時に見つかった問題：種類。「記録不可」は、ファイルに書けない内容があるもの */
enum class UkeGenerationErrorKind { 外来請求未確定, 入院請求未確定, 未取込オーダー, 入院保険組合せ未登録, 保険無効, 公費無効, 算定日なし, 必須コメントなし, 記録不可 }

@GraphQLDescription("UKE の作成時に見つかった問題。")
data class UkeGenerationError(
    val id: Long = 0,
    @GraphQLDescription("ファイル") val ukeFileId: Long,
    @GraphQLDescription("患者") val patientId: Long? = null,
    @GraphQLDescription("種類。「記録不可」は、ファイルに書けない内容があるもの") val kind: UkeGenerationErrorKind,
    @GraphQLDescription("内容") val message: String,
)

object UkeGenerationErrorTable : RecordTable<UkeGenerationError>("uke_generation_error", "UKE の作成時に見つかった問題") {
    val ukeFileId = long("uke_file_id")
    val patientId = long("patient_id").nullable()
    val kind = enumerationByName("kind", 50, UkeGenerationErrorKind::class)
    val message = varchar("message", 500)

    override fun idOf(record: UkeGenerationError) = record.id
    override fun read(row: ResultRow) = UkeGenerationError(
        row[id],
        row[ukeFileId],
        row[patientId],
        row[kind],
        row[message],
    )
    override fun write(to: UpdateBuilder<*>, record: UkeGenerationError) {
        to[ukeFileId] = record.ukeFileId
        to[patientId] = record.patientId
        to[kind] = record.kind
        to[message] = record.message
    }
}

/** 審査支払機関からダウンロードした返戻ファイル：種類 */
enum class ReturnFileKind { `原審査（HEN）`, `再審査（SAH）` }

/** 審査支払機関からダウンロードした返戻ファイル：保険 */
enum class ReturnFilePayer { 社会保険, 国民健康保険 }

@GraphQLDescription("審査支払機関からダウンロードした返戻ファイル。")
data class ReturnFile(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("種類") val kind: ReturnFileKind,
    @GraphQLDescription("診療月。いくつもあるときは、最も古い月") val treatmentMonth: String,
    @GraphQLDescription("保険") val payer: ReturnFilePayer,
    @GraphQLDescription("審査支払機関が返戻した年月") val processedMonth: String,
    @GraphQLDescription("同じファイルを見分けるための、内容のハッシュ（SHA-256）") val contentHash: String,
    @GraphQLDescription("S3 での元のファイルの場所。再請求で、履歴をそのまま書き写す") val storageKey: String,
    @GraphQLDescription("アップロード日時") val uploadedAt: OffsetDateTime,
    @GraphQLDescription("再請求の提出日時") val submittedAt: OffsetDateTime? = null,
)

object ReturnFileTable : RecordTable<ReturnFile>("return_file", "審査支払機関からダウンロードした返戻ファイル") {
    val medicalInstitutionId = long("medical_institution_id")
    val kind = enumerationByName("kind", 10, ReturnFileKind::class)
    val treatmentMonth = varchar("treatment_month", 7)
    val payer = enumerationByName("payer", 20, ReturnFilePayer::class)
    val processedMonth = varchar("processed_month", 7)
    val contentHash = varchar("content_hash", 64)
    val storageKey = varchar("storage_key", 500)
    val uploadedAt = timestampWithTimeZone("uploaded_at")
    val submittedAt = timestampWithTimeZone("submitted_at").nullable()

    override fun idOf(record: ReturnFile) = record.id
    override fun read(row: ResultRow) = ReturnFile(
        row[id],
        row[medicalInstitutionId],
        row[kind],
        row[treatmentMonth],
        row[payer],
        row[processedMonth],
        row[contentHash],
        row[storageKey],
        row[uploadedAt],
        row[submittedAt],
    )
    override fun write(to: UpdateBuilder<*>, record: ReturnFile) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[kind] = record.kind
        to[treatmentMonth] = record.treatmentMonth
        to[payer] = record.payer
        to[processedMonth] = record.processedMonth
        to[contentHash] = record.contentHash
        to[storageKey] = record.storageKey
        to[uploadedAt] = record.uploadedAt
        to[submittedAt] = record.submittedAt
    }
}

/** 差し戻されたレセプトの理由 1 件分：入外 */
enum class ReturnReasonScope { 外来, 入院 }

@GraphQLDescription("差し戻されたレセプトの理由 1 件分。")
data class ReturnReason(
    val id: Long = 0,
    @GraphQLDescription("返戻ファイル") val returnFileId: Long,
    @GraphQLDescription("元のレセプト") val receiptId: Long? = null,
    @GraphQLDescription("入外") val scope: ReturnReasonScope,
    @GraphQLDescription("理由") val reason: String,
    @GraphQLDescription("修正済かどうか") val isFixed: Boolean,
    @GraphQLDescription("返戻ファイルの中のレセプト番号") val receiptNumber: Int,
    @GraphQLDescription("レセプトの診療月") val treatmentMonth: String,
    @GraphQLDescription("ファイルに書かれた氏名。元のレセプトが見つからないときに示す") val patientName: String,
    @GraphQLDescription("返戻事由コード") val code: String? = null,
    @GraphQLDescription("最後に出力した再請求ファイル") val ukeFileId: Long? = null,
)

object ReturnReasonTable : RecordTable<ReturnReason>("return_reason", "差し戻されたレセプトの理由 1 件分") {
    val returnFileId = long("return_file_id")
    val receiptId = long("receipt_id").nullable()
    val scope = enumerationByName("scope", 10, ReturnReasonScope::class)
    val reason = varchar("reason", 1000)
    val isFixed = bool("is_fixed")
    val receiptNumber = integer("receipt_number")
    val treatmentMonth = varchar("treatment_month", 7)
    val patientName = varchar("patient_name", 100)
    val code = varchar("code", 5).nullable()
    val ukeFileId = long("uke_file_id").nullable()

    override fun idOf(record: ReturnReason) = record.id
    override fun read(row: ResultRow) = ReturnReason(
        row[id],
        row[returnFileId],
        row[receiptId],
        row[scope],
        row[reason],
        row[isFixed],
        row[receiptNumber],
        row[treatmentMonth],
        row[patientName],
        row[code],
        row[ukeFileId],
    )
    override fun write(to: UpdateBuilder<*>, record: ReturnReason) {
        to[returnFileId] = record.returnFileId
        to[receiptId] = record.receiptId
        to[scope] = record.scope
        to[reason] = record.reason
        to[isFixed] = record.isFixed
        to[receiptNumber] = record.receiptNumber
        to[treatmentMonth] = record.treatmentMonth
        to[patientName] = record.patientName
        to[code] = record.code
        to[ukeFileId] = record.ukeFileId
    }
}

/** 労災保険の診療月ごとの内容：区分 */
enum class AccidentInsuranceMonthScope { 入外共通, 外来, 入院 }

@GraphQLDescription("労災保険の診療月ごとの内容。")
data class AccidentInsuranceMonth(
    val id: Long = 0,
    @GraphQLDescription("労災保険") val patientAccidentInsuranceId: Long,
    @GraphQLDescription("診療月") val yearMonth: String,
    @GraphQLDescription("区分") val scope: AccidentInsuranceMonthScope,
    @GraphQLDescription("転帰") val outcome: String,
    @GraphQLDescription("療養期間の初日") val periodStart: LocalDate,
    @GraphQLDescription("療養期間の末日") val periodEnd: LocalDate,
    @GraphQLDescription("診療実日数") val actualDays: Int? = null,
    @GraphQLDescription("新継再別") val newOrContinued: String,
    @GraphQLDescription("請求回数") val claimCount: Int,
)

object AccidentInsuranceMonthTable : RecordTable<AccidentInsuranceMonth>("accident_insurance_month", "労災保険の診療月ごとの内容") {
    val patientAccidentInsuranceId = long("patient_accident_insurance_id")
    val yearMonth = varchar("year_month", 7)
    val scope = enumerationByName("scope", 10, AccidentInsuranceMonthScope::class)
    val outcome = varchar("outcome", 20)
    val periodStart = date("period_start")
    val periodEnd = date("period_end")
    val actualDays = integer("actual_days").nullable()
    val newOrContinued = varchar("new_or_continued", 20)
    val claimCount = integer("claim_count")

    override fun idOf(record: AccidentInsuranceMonth) = record.id
    override fun read(row: ResultRow) = AccidentInsuranceMonth(
        row[id],
        row[patientAccidentInsuranceId],
        row[yearMonth],
        row[scope],
        row[outcome],
        row[periodStart],
        row[periodEnd],
        row[actualDays],
        row[newOrContinued],
        row[claimCount],
    )
    override fun write(to: UpdateBuilder<*>, record: AccidentInsuranceMonth) {
        to[patientAccidentInsuranceId] = record.patientAccidentInsuranceId
        to[yearMonth] = record.yearMonth
        to[scope] = record.scope
        to[outcome] = record.outcome
        to[periodStart] = record.periodStart
        to[periodEnd] = record.periodEnd
        to[actualDays] = record.actualDays
        to[newOrContinued] = record.newOrContinued
        to[claimCount] = record.claimCount
    }
}

/** 審査支払機関から届く通知：種類 */
enum class ReviewNoticeKind { 受付処理結果, 増減点連絡書, 資格確認結果連絡書, 枝番特定結果, 支払通知 }

/** 審査支払機関から届く通知：提出先 */
enum class ReviewNoticePayer { 社会保険, 国民健康保険 }

@GraphQLDescription("審査支払機関から届く通知。")
data class ReviewNotice(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("種類") val kind: ReviewNoticeKind,
    @GraphQLDescription("請求月") val claimMonth: String,
    @GraphQLDescription("提出先") val payer: ReviewNoticePayer,
    @GraphQLDescription("S3 でのダウンロードしたファイルの場所") val storageKey: String,
    @GraphQLDescription("取得日時") val receivedAt: OffsetDateTime,
    @GraphQLDescription("同じファイルを二重に取り込まないための、内容のハッシュ") val contentHash: String,
    @GraphQLDescription("支払通知に書かれた、支払が確定した額") val paidAmount: BigDecimal? = null,
)

object ReviewNoticeTable : RecordTable<ReviewNotice>("review_notice", "審査支払機関から届く通知") {
    val medicalInstitutionId = long("medical_institution_id")
    val kind = enumerationByName("kind", 30, ReviewNoticeKind::class)
    val claimMonth = varchar("claim_month", 7)
    val payer = enumerationByName("payer", 20, ReviewNoticePayer::class)
    val storageKey = varchar("storage_key", 500)
    val receivedAt = timestampWithTimeZone("received_at")
    val contentHash = varchar("content_hash", 64)
    val paidAmount = decimal("paid_amount", 12, 2).nullable()

    override fun idOf(record: ReviewNotice) = record.id
    override fun read(row: ResultRow) = ReviewNotice(
        row[id],
        row[medicalInstitutionId],
        row[kind],
        row[claimMonth],
        row[payer],
        row[storageKey],
        row[receivedAt],
        row[contentHash],
        row[paidAmount],
    )
    override fun write(to: UpdateBuilder<*>, record: ReviewNotice) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[kind] = record.kind
        to[claimMonth] = record.claimMonth
        to[payer] = record.payer
        to[storageKey] = record.storageKey
        to[receivedAt] = record.receivedAt
        to[contentHash] = record.contentHash
        to[paidAmount] = record.paidAmount
    }
}

/** レセプトの変更箇所 1 件分：入外 */
enum class ReviewAdjustmentScope { 外来, 入院 }

/** レセプトの変更箇所 1 件分：対応 */
enum class ReviewAdjustmentDecision { 未処理, 受け入れ, 再審査, 修正して再請求 }

@GraphQLDescription("レセプトの変更箇所 1 件分。")
data class ReviewAdjustment(
    val id: Long = 0,
    @GraphQLDescription("通知") val reviewNoticeId: Long,
    @GraphQLDescription("レセプト") val receiptId: Long? = null,
    @GraphQLDescription("診療行為") val medicalProcedureMasterId: Long? = null,
    @GraphQLDescription("増減した点数") val pointDifference: Int,
    @GraphQLDescription("理由のコード") val reasonCode: String? = null,
    @GraphQLDescription("理由") val reason: String? = null,
    @GraphQLDescription("変更先の保険者番号") val newInsurerNumber: String? = null,
    @GraphQLDescription("変更先の記号") val newSymbol: String? = null,
    @GraphQLDescription("変更先の番号") val newNumber: String? = null,
    @GraphQLDescription("変更先の保険が始まる日") val insurerChangedOn: LocalDate? = null,
    @GraphQLDescription("変更先の保険を職員が確認し、患者の保険に反映したか（A2）") val isInsuranceConfirmed: Boolean,
    @GraphQLDescription("通知に書かれた患者番号（カルテ番号）") val patientNumber: String? = null,
    @GraphQLDescription("通知に書かれた氏名。元のレセプトが見つからないときに示す") val patientName: String,
    @GraphQLDescription("レセプトの診療月") val treatmentMonth: String,
    @GraphQLDescription("入外") val scope: ReviewAdjustmentScope,
    @GraphQLDescription("通知に書かれた項目の名前") val itemName: String? = null,
    @GraphQLDescription("項目を算定した受診またはオーダーの担当医。減点の集計に使う") val doctorId: Long? = null,
    @GraphQLDescription("対応") val decision: ReviewAdjustmentDecision,
)

object ReviewAdjustmentTable : RecordTable<ReviewAdjustment>("review_adjustment", "レセプトの変更箇所 1 件分") {
    val reviewNoticeId = long("review_notice_id")
    val receiptId = long("receipt_id").nullable()
    val medicalProcedureMasterId = long("medical_procedure_master_id").nullable()
    val pointDifference = integer("point_difference")
    val reasonCode = varchar("reason_code", 5).nullable()
    val reason = varchar("reason", 500).nullable()
    val newInsurerNumber = varchar("new_insurer_number", 8).nullable()
    val newSymbol = varchar("new_symbol", 50).nullable()
    val newNumber = varchar("new_number", 50).nullable()
    val insurerChangedOn = date("insurer_changed_on").nullable()
    val isInsuranceConfirmed = bool("is_insurance_confirmed")
    val patientNumber = varchar("patient_number", 20).nullable()
    val patientName = varchar("patient_name", 100)
    val treatmentMonth = varchar("treatment_month", 7)
    val scope = enumerationByName("scope", 10, ReviewAdjustmentScope::class)
    val itemName = varchar("item_name", 200).nullable()
    val doctorId = long("doctor_id").nullable()
    val decision = enumerationByName("decision", 20, ReviewAdjustmentDecision::class)

    override fun idOf(record: ReviewAdjustment) = record.id
    override fun read(row: ResultRow) = ReviewAdjustment(
        row[id],
        row[reviewNoticeId],
        row[receiptId],
        row[medicalProcedureMasterId],
        row[pointDifference],
        row[reasonCode],
        row[reason],
        row[newInsurerNumber],
        row[newSymbol],
        row[newNumber],
        row[insurerChangedOn],
        row[isInsuranceConfirmed],
        row[patientNumber],
        row[patientName],
        row[treatmentMonth],
        row[scope],
        row[itemName],
        row[doctorId],
        row[decision],
    )
    override fun write(to: UpdateBuilder<*>, record: ReviewAdjustment) {
        to[reviewNoticeId] = record.reviewNoticeId
        to[receiptId] = record.receiptId
        to[medicalProcedureMasterId] = record.medicalProcedureMasterId
        to[pointDifference] = record.pointDifference
        to[reasonCode] = record.reasonCode
        to[reason] = record.reason
        to[newInsurerNumber] = record.newInsurerNumber
        to[newSymbol] = record.newSymbol
        to[newNumber] = record.newNumber
        to[insurerChangedOn] = record.insurerChangedOn
        to[isInsuranceConfirmed] = record.isInsuranceConfirmed
        to[patientNumber] = record.patientNumber
        to[patientName] = record.patientName
        to[treatmentMonth] = record.treatmentMonth
        to[scope] = record.scope
        to[itemName] = record.itemName
        to[doctorId] = record.doctorId
        to[decision] = record.decision
    }
}

/** 再審査の申出と請求の取下げ：種類 */
enum class ReassessmentRequestKind { 再審査, 取下げ }

/** 再審査の申出と請求の取下げ：状態 */
enum class ReassessmentRequestStatus { 作成中, 申出中, 結果済 }

/** 再審査の申出と請求の取下げ：結果 */
enum class ReassessmentRequestResult { 復活, 原審どおり, 取下げ済 }

@GraphQLDescription("再審査の申出と請求の取下げ。")
data class ReassessmentRequest(
    val id: Long = 0,
    @GraphQLDescription("レセプト") val receiptId: Long,
    @GraphQLDescription("再審査を求める変更箇所。取下げでは空") val reviewAdjustmentId: Long? = null,
    @GraphQLDescription("種類") val kind: ReassessmentRequestKind,
    @GraphQLDescription("理由") val reason: String,
    @GraphQLDescription("状態") val status: ReassessmentRequestStatus,
    @GraphQLDescription("申出日") val submittedOn: LocalDate? = null,
    @GraphQLDescription("結果") val result: ReassessmentRequestResult? = null,
)

object ReassessmentRequestTable : RecordTable<ReassessmentRequest>("reassessment_request", "再審査の申出と請求の取下げ") {
    val receiptId = long("receipt_id")
    val reviewAdjustmentId = long("review_adjustment_id").nullable()
    val kind = enumerationByName("kind", 10, ReassessmentRequestKind::class)
    val reason = varchar("reason", 2000)
    val status = enumerationByName("status", 10, ReassessmentRequestStatus::class)
    val submittedOn = date("submitted_on").nullable()
    val result = enumerationByName("result", 20, ReassessmentRequestResult::class).nullable()

    override fun idOf(record: ReassessmentRequest) = record.id
    override fun read(row: ResultRow) = ReassessmentRequest(
        row[id],
        row[receiptId],
        row[reviewAdjustmentId],
        row[kind],
        row[reason],
        row[status],
        row[submittedOn],
        row[result],
    )
    override fun write(to: UpdateBuilder<*>, record: ReassessmentRequest) {
        to[receiptId] = record.receiptId
        to[reviewAdjustmentId] = record.reviewAdjustmentId
        to[kind] = record.kind
        to[reason] = record.reason
        to[status] = record.status
        to[submittedOn] = record.submittedOn
        to[result] = record.result
    }
}
