package com.sunlightjetrans.kurasecon.medi

import tools.jackson.databind.JsonNode

/** 架空のマスター。点数と薬価は、本物の値ではない */
object Masters {
    fun procedure(code: String, name: String = "架空の行為$code", points: Any = 100, category: String = "110", type: String = "点数", vararg more: Pair<String, Any?>) =
        mapOf<String, Any?>("code" to code, "name" to name, "points" to points.toString(), "categoryCode" to category, "pointType" to type) + more

    /** 数量で点数が変わる行為に足す、きざみ値の四つの値 */
    fun steps(from: Int, to: Int, size: Int, points: Any) = arrayOf("stepFrom" to from, "stepTo" to to, "stepSize" to size, "stepPoints" to points.toString())

    fun medicine(code: String, name: String = "架空の薬$code", price: String = "10.00", form: String = "内用", vararg more: Pair<String, Any?>) =
        mapOf("code" to code, "name" to name, "unit" to "錠", "price" to price, "dosageForm" to form) + more

    fun disease(code: String, name: String = "架空の病気$code", vararg more: Pair<String, Any?>) =
        mapOf<String, Any?>("code" to code, "name" to name, "icd10Code" to "Z99", "isSpecificDisease" to false) + more

    fun files(from: String, name: String = "架空の改定 $from", vararg contents: Pair<String, Any?>) =
        mapOf<String, Any?>("name" to name, "effectiveFrom" to from) + contents

    /** 版を登録し、番号を返す */
    fun register(user: User, from: String, vararg contents: Pair<String, Any?>): Long =
        user.mutate("importNationalMasters", "files" to files(from, contents = contents), select = "id").recordId

    /** 架空の計算例 1 件で確定する */
    fun confirm(user: User, revisionId: Long, code: String, points: Any): JsonNode = user.mutate(
        "confirmRevision", "revisionId" to revisionId,
        "examples" to listOf(pointExample(code, points)), select = "revision { status } toRecalculate { sessionAccountingId costCalendarId }",
    )

    fun pointExample(code: String, points: Any) = mapOf(
        "source" to "架空の計算例", "kind" to "診療行為の点数", "procedureCodes" to listOf(code),
        "expected" to listOf(mapOf("item" to "点数", "amount" to points.toString())),
    )
}
