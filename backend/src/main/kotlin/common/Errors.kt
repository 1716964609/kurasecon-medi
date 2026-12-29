package com.sunlightjetrans.henrypoc.common

enum class ErrorCode { UNAUTHENTICATED, FORBIDDEN, NOT_FOUND, INVALID, CONFLICT }

/** 利用者に理由を示して操作を断る。患者の氏名などの個人情報を入れない（NFR-022） */
class BusinessException(
    val code: ErrorCode,
    val reasons: List<String>,
    val rule: String? = null,
) : RuntimeException(reasons.joinToString("／"))

fun reject(reason: String, rule: String? = null, code: ErrorCode = ErrorCode.INVALID): Nothing =
    throw BusinessException(code, listOf(reason), rule)

fun notFound(label: String): Nothing = reject("${label}が見つからない", code = ErrorCode.NOT_FOUND)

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

    fun throwIfAny() {
        if (reasons.isNotEmpty()) throw BusinessException(ErrorCode.INVALID, reasons.toList(), rule)
    }
}

fun validate(block: Problems.() -> Unit) = Problems().apply(block).throwIfAny()
