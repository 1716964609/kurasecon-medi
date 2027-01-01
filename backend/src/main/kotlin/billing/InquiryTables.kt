package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.generator.annotations.GraphQLIgnore
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

/** 算定の確認の依頼：質問の種類（BR-417）。記録や病名の書き方は頼まない */
enum class CalculationInquiryQuestionType { 行ったかどうか, 診断したものがあるか, 記録のどこにあるか, その他 }

/** 算定の確認の依頼：状態 */
enum class CalculationInquiryStatus { 返事待ち, 返事あり, 完了, 取消 }

/** 算定の確認の依頼：答え */
enum class CalculationInquiryAnswer { 記録を直した, 行っていない, 当てはまらない, 書いてある }

@GraphQLDescription("医事課から医師への、算定の確認の依頼と返事の 1 往復。")
data class CalculationInquiry(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("外来会計") val sessionAccountingId: Long? = null,
    @GraphQLDescription("コストカレンダー") val costCalendarId: Long? = null,
    @GraphQLDescription("元になった手がかり") val calculationHintId: Long? = null,
    @GraphQLDescription("もう一度聞いたときの、前の依頼（A3）") val previousInquiryId: Long? = null,
    @GraphQLDescription("診療日") val serviceDate: LocalDate,
    @GraphQLDescription("項目と足りない条件。送ったときの問題の報告を写す") val subject: String,
    @GraphQLDescription("質問の種類（BR-417）") val questionType: CalculationInquiryQuestionType,
    @GraphQLDescription("質問の文") val question: String? = null,
    @GraphQLDescription("頼んだ職員") val requestedBy: Long,
    @GraphQLDescription("頼んだ日時") val requestedAt: OffsetDateTime,
    @GraphQLDescription("答える医師") val doctorId: Long,
    @GraphQLDescription("返事の期限（BR-419）") val dueOn: LocalDate,
    @GraphQLDescription("状態") val status: CalculationInquiryStatus,
    @GraphQLDescription("答え") val answer: CalculationInquiryAnswer? = null,
    @GraphQLDescription("答えの文") val reply: String? = null,
    @GraphQLDescription("答えた医師") val repliedBy: Long? = null,
    @GraphQLDescription("答えた日時") val repliedAt: OffsetDateTime? = null,
    @GraphQLDescription("完了または取消の日時") val closedAt: OffsetDateTime? = null,
    /** もとになった問題の、手がかりの文字列。文が変わっても、同じ問題だと分かる（A6） */
    @get:GraphQLIgnore val hintKey: String? = null,
)

object CalculationInquiryTable : RecordTable<CalculationInquiry>("calculation_inquiry", "確認の依頼") {
    val patientId = long("patient_id")
    val sessionAccountingId = long("session_accounting_id").nullable()
    val costCalendarId = long("cost_calendar_id").nullable()
    val calculationHintId = long("calculation_hint_id").nullable()
    val previousInquiryId = long("previous_inquiry_id").nullable()
    val serviceDate = date("service_date")
    val subject = varchar("subject", 500)
    val questionType = enumerationByName("question_type", 20, CalculationInquiryQuestionType::class)
    val question = varchar("question", 1000).nullable()
    val requestedBy = long("requested_by")
    val requestedAt = timestampWithTimeZone("requested_at")
    val doctorId = long("doctor_id")
    val dueOn = date("due_on")
    val status = enumerationByName("status", 10, CalculationInquiryStatus::class)
    val answer = enumerationByName("answer", 20, CalculationInquiryAnswer::class).nullable()
    val reply = varchar("reply", 1000).nullable()
    val repliedBy = long("replied_by").nullable()
    val repliedAt = timestampWithTimeZone("replied_at").nullable()
    val closedAt = timestampWithTimeZone("closed_at").nullable()
    val hintKey = varchar("hint_key", 300).nullable()

    override fun idOf(record: CalculationInquiry) = record.id
    override fun read(row: ResultRow) = CalculationInquiry(
        row[id],
        row[patientId],
        row[sessionAccountingId],
        row[costCalendarId],
        row[calculationHintId],
        row[previousInquiryId],
        row[serviceDate],
        row[subject],
        row[questionType],
        row[question],
        row[requestedBy],
        row[requestedAt],
        row[doctorId],
        row[dueOn],
        row[status],
        row[answer],
        row[reply],
        row[repliedBy],
        row[repliedAt],
        row[closedAt],
        row[hintKey],
    )
    override fun write(to: UpdateBuilder<*>, record: CalculationInquiry) {
        to[patientId] = record.patientId
        to[sessionAccountingId] = record.sessionAccountingId
        to[costCalendarId] = record.costCalendarId
        to[calculationHintId] = record.calculationHintId
        to[previousInquiryId] = record.previousInquiryId
        to[serviceDate] = record.serviceDate
        to[subject] = record.subject
        to[questionType] = record.questionType
        to[question] = record.question
        to[requestedBy] = record.requestedBy
        to[requestedAt] = record.requestedAt
        to[doctorId] = record.doctorId
        to[dueOn] = record.dueOn
        to[status] = record.status
        to[answer] = record.answer
        to[reply] = record.reply
        to[repliedBy] = record.repliedBy
        to[repliedAt] = record.repliedAt
        to[closedAt] = record.closedAt
        to[hintKey] = record.hintKey
    }
}
