package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.karte.ClinicalDocument
import com.sunlightjetrans.kurasecon.medi.karte.ClinicalDocumentTypeTable
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitutionTable
import java.security.MessageDigest
import java.time.LocalDate

/** 医療機関ごとの、算定ナビを使い始める日（NFR-056） */
object HintStart {
    fun date(): LocalDate? = MedicalInstitutionTable.get(institutionId()).hintStartedOn

    fun isStartedOn(date: LocalDate): Boolean = this.date()?.let { date >= it } == true
}

/**
 * 会計のルールで見つけた、算定に足りないものの 1 件。会計の問題の報告と、診察と病棟の手がかりの、両方の元になる。
 * [condition] は足りない条件を表す短い言葉、[message] は診療の画面に示す文。点数も、病名の候補も入れない（BR-404、BR-405）
 */
data class Finding(
    val kind: CalculationHintKind, val procedureCode: String?, val condition: String, val message: String, val source: String,
    val role: ResponsibleRole = ResponsibleRole.医師, val ruleId: Long? = null, val requirementId: Long? = null, val institutionRuleId: Long? = null,
) {
    /** 問題の報告と手がかりをつなぐ文字列（BR-409、6.1 の 5） */
    val key: String = "$kind|${procedureCode.orEmpty()}|$condition".let { if (it.length <= MAX_KEY) it else it.take(MAX_KEY - HASH) + digest(it) }

    private companion object {
        const val MAX_KEY = 300
        const val HASH = 64

        fun digest(text: String) = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}

/** その日の記録の本文から、語句を探す（BR-422） */
class RecordTexts(private val documents: List<ClinicalDocument>, private val knownTypes: Map<Long, String>? = null) {
    private val types by lazy { knownTypes ?: ClinicalDocumentTypeTable.listByIds(documents.mapNotNull { it.clinicalDocumentTypeId }).mapValues { it.value.name } }
    private val texts by lazy { documents.map { it.clinicalDocumentTypeId?.let(types::get) to SearchableText(it.content) } }

    /** [extra] は、自院で足した語句（BR-430） */
    fun has(requirement: RecordRequirement, extra: List<String> = emptyList()): Boolean = hasAny(requirement.recordKind, SearchableText.wordsIn(requirement.keywords) + extra)

    fun hasAny(kind: RecordRequirementRecordKind, words: List<String>): Boolean =
        texts.any { (type, text) -> isIn(kind, type) && words.any { it in text } }

    /** 外来の診療録には分類がない。入院の診療録は「入院」に書く */
    private fun isIn(kind: RecordRequirementRecordKind, type: String?) = when (kind) {
        RecordRequirementRecordKind.診療録 -> type == null || type == "入院"
        RecordRequirementRecordKind.看護記録 -> type == "看護"
        RecordRequirementRecordKind.リハビリ記録 -> type == "リハビリ"
        RecordRequirementRecordKind.手術記録 -> type == "手術"
        RecordRequirementRecordKind.すべて -> true
    }
}
