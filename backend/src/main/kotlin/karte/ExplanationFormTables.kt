// 説明文書の表（docs/kurasecon-medi-gaikokujin-v1.0.md の 6 章）
package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date

@GraphQLDescription("説明文書の一つの版。言語ごとの文は ExplanationFormText に置く（UC-102）。")
data class ExplanationForm(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("名前") val name: String,
    @GraphQLDescription("版") val version: Int,
    @GraphQLDescription("大事な説明か（BR-469）") val isImportant: Boolean,
    @GraphQLDescription("理解を確かめる質問。1 行に一つ、3 問まで") val questions: String? = null,
    @GraphQLDescription("登録した職員") val registeredBy: Long,
    @GraphQLDescription("承認した医師") val approvedBy: Long? = null,
    @GraphQLDescription("開始日") val validFrom: LocalDate,
    @GraphQLDescription("終了日") val validTo: LocalDate? = null,
)

object ExplanationFormTable : RecordTable<ExplanationForm>("explanation_form", "説明文書") {
    val medicalInstitutionId = long("medical_institution_id")
    val name = varchar("name", 200)
    val version = integer("version")
    val isImportant = bool("is_important")
    val questions = varchar("questions", 1000).nullable()
    val registeredBy = long("registered_by")
    val approvedBy = long("approved_by").nullable()
    val validFrom = date("valid_from")
    val validTo = date("valid_to").nullable()

    override fun idOf(record: ExplanationForm) = record.id
    override fun read(row: ResultRow) = ExplanationForm(
        row[id],
        row[medicalInstitutionId],
        row[name],
        row[version],
        row[isImportant],
        row[questions],
        row[registeredBy],
        row[approvedBy],
        row[validFrom],
        row[validTo],
    )
    override fun write(to: UpdateBuilder<*>, record: ExplanationForm) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[name] = record.name
        to[version] = record.version
        to[isImportant] = record.isImportant
        to[questions] = record.questions
        to[registeredBy] = record.registeredBy
        to[approvedBy] = record.approvedBy
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
    }
}

/** 説明文書の文：出どころ（BR-477） */
enum class ExplanationFormTextOrigin { 国の説明資料, 専門家の翻訳, 自院の日本語, 機械翻訳 }

/** 説明文書の文：状態 */
enum class ExplanationFormTextStatus { 下書き, 承認済, 日本語と不一致 }

@GraphQLDescription("説明文書の、一つの言語の文（UC-102）。")
data class ExplanationFormText(
    val id: Long = 0,
    @GraphQLDescription("説明文書") val explanationFormId: Long,
    @GraphQLDescription("言語") val language: String,
    @GraphQLDescription("文。段落は空の行で分ける") val content: String,
    @GraphQLDescription("出どころ（BR-477）") val origin: ExplanationFormTextOrigin,
    @GraphQLDescription("逆翻訳した日本語") val backTranslation: String? = null,
    @GraphQLDescription("状態") val status: ExplanationFormTextStatus,
)

object ExplanationFormTextTable : RecordTable<ExplanationFormText>("explanation_form_text", "説明文書の文") {
    val explanationFormId = long("explanation_form_id")
    val language = varchar("language", 20)
    val content = text("content")
    val origin = enumerationByName("origin", 20, ExplanationFormTextOrigin::class)
    val backTranslation = text("back_translation").nullable()
    val status = enumerationByName("status", 20, ExplanationFormTextStatus::class)

    override fun idOf(record: ExplanationFormText) = record.id
    override fun read(row: ResultRow) = ExplanationFormText(row[id], row[explanationFormId], row[language], row[content], row[origin], row[backTranslation], row[status])
    override fun write(to: UpdateBuilder<*>, record: ExplanationFormText) {
        to[explanationFormId] = record.explanationFormId
        to[language] = record.language
        to[content] = record.content
        to[origin] = record.origin
        to[backTranslation] = record.backTranslation
        to[status] = record.status
    }
}
