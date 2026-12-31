package com.sunlightjetrans.kurasecon.medi.common

import java.sql.SQLException

/** NEEDS_CONFIRMATION は、利用者が注意を確かめて送り直せば続けられることを示す */
enum class ErrorCode { UNAUTHENTICATED, FORBIDDEN, NOT_FOUND, INVALID, CONFLICT, NEEDS_CONFIRMATION }

/** 利用者に理由を示して操作を断る。患者の氏名などの個人情報を入れない（NFR-022） */
class BusinessException(
    val code: ErrorCode,
    val reasons: List<String>,
    val rule: String? = null,
) : RuntimeException(reasons.joinToString("／"))

fun reject(reason: String, rule: String? = null, code: ErrorCode = ErrorCode.INVALID): Nothing =
    throw BusinessException(code, listOf(reason), rule)

fun notFound(label: String): Nothing = reject("${label}が見つかりません", code = ErrorCode.NOT_FOUND)

/** 問題をすべて集めてから、まとめて示す（NFR-031） */
class Problems {
    private val reasons = mutableListOf<String>()
    private var rule: String? = null

    fun add(reason: String, rule: String? = null) {
        reasons += reason
        if (this.rule == null) this.rule = rule
    }

    fun check(isValid: Boolean, rule: String? = null, reason: () -> String) {
        if (!isValid) add(reason(), rule)
    }

    fun forEachReason(block: (String, String?) -> Unit) = reasons.forEach { block(it, rule) }

    fun throwIfAny() {
        if (reasons.isNotEmpty()) throw BusinessException(ErrorCode.INVALID, reasons.toList(), rule)
    }
}

fun validate(block: Problems.() -> Unit) = Problems().apply(block).throwIfAny()

/** データベースの制約に反したときは、値を見せずに理由だけを伝える。業務上の理由でなければ null */
fun toBusinessException(cause: Throwable): BusinessException? = when {
    cause is BusinessException -> cause
    // 長すぎる文字列は、SQL を送る前に Exposed が見つける
    cause is IllegalArgumentException && cause.stackTrace.firstOrNull()?.className.orEmpty().endsWith("CharColumnType") ->
        BusinessException(ErrorCode.INVALID, listOf("入力した文字が長すぎます"))
    cause !is SQLException -> null
    cause.sqlState == "23505" -> BusinessException(ErrorCode.CONFLICT, listOf("同じ内容がすでに登録されています"))
    cause.sqlState == "23P01" -> BusinessException(ErrorCode.CONFLICT, listOf("期間がほかの登録と重なります"))
    cause.sqlState == "23503" -> BusinessException(ErrorCode.INVALID, listOf("指定した対象が見つからないか、ほかから使われています"))
    cause.sqlState in setOf("23514", "23502", "22001", "22003") ->
        BusinessException(ErrorCode.INVALID, listOf("入力した値が、決められた範囲または組合せに合いません"))
    else -> null
}
