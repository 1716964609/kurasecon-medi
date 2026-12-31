package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date

@GraphQLDescription("手がかりの、自院での調整。項目と種類ごとに持つ。登録のないものは、国のルールのまま使う。")
data class HintSetting(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("項目の診療行為のコード") val procedureCode: String,
    @GraphQLDescription("手がかりの種類") val kind: CalculationHintKind,
    @GraphQLDescription("示すかどうか") val isEnabled: Boolean,
    @GraphQLDescription("自院の書き方に合わせて足す語句。1 行に一つ（BR-430）") val extraKeywords: String? = null,
    @GraphQLDescription("知らせる職種を変えるときの職種") val responsibleRole: ResponsibleRole? = null,
    @GraphQLDescription("変えた理由") val reason: String,
    @GraphQLDescription("変えた職員") val changedBy: Long,
    @GraphQLDescription("使い始める日") val validFrom: LocalDate,
    @GraphQLDescription("使い終わる日") val validTo: LocalDate? = null,
)

object HintSettingTable : RecordTable<HintSetting>("hint_setting", "手がかりの調整") {
    val medicalInstitutionId = long("medical_institution_id")
    val procedureCode = varchar("procedure_code", 9)
    val kind = enumerationByName("kind", 20, CalculationHintKind::class)
    val isEnabled = bool("is_enabled")
    val extraKeywords = varchar("extra_keywords", 1000).nullable()
    val responsibleRole = enumerationByName("responsible_role", 10, ResponsibleRole::class).nullable()
    val reason = varchar("reason", 500)
    val changedBy = long("changed_by")
    val validFrom = date("valid_from")
    val validTo = date("valid_to").nullable()

    override fun idOf(record: HintSetting) = record.id
    override fun read(row: ResultRow) = HintSetting(
        row[id],
        row[medicalInstitutionId],
        row[procedureCode],
        row[kind],
        row[isEnabled],
        row[extraKeywords],
        row[responsibleRole],
        row[reason],
        row[changedBy],
        row[validFrom],
        row[validTo],
    )
    override fun write(to: UpdateBuilder<*>, record: HintSetting) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[procedureCode] = record.procedureCode
        to[kind] = record.kind
        to[isEnabled] = record.isEnabled
        to[extraKeywords] = record.extraKeywords
        to[responsibleRole] = record.responsibleRole
        to[reason] = record.reason
        to[changedBy] = record.changedBy
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
    }
}

/** ある日に使う調整。国のルールの手がかりだけに使い、自院の手がかり（UC-094）には使わない */
class HintSettings(settings: List<HintSetting>) {
    private val byItem = settings.associateBy { it.procedureCode to it.kind }

    fun isEnabled(code: String, kind: CalculationHintKind): Boolean = byItem[code to kind]?.isEnabled != false
    fun roleOf(code: String, kind: CalculationHintKind): ResponsibleRole? = byItem[code to kind]?.responsibleRole

    /** 国のルールの語句と一緒に使う（BR-430） */
    fun wordsOf(code: String, kind: CalculationHintKind): List<String> = byItem[code to kind]?.extraKeywords?.let(SearchableText::wordsIn).orEmpty()

    companion object {
        val NONE = HintSettings(emptyList())
    }
}
