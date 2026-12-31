package com.sunlightjetrans.kurasecon.medi.demo

import tools.jackson.databind.JsonNode
import tools.jackson.module.kotlin.jacksonObjectMapper

/** GraphQL の文を、トークンと医療機関の番号を付けて送り、答えを返す */
fun interface Transport {
    fun send(document: String, token: String?, institutionId: Long?): JsonNode
}

/** ログインした職員として、業務の操作を行う。断られたら、そこで止まる */
class DemoApi(private val transport: Transport, private val token: String? = null, private val institutionId: Long? = null) {
    fun query(name: String, vararg args: Pair<String, Any?>, select: String) = run("query", name, args.toMap(), select)
    fun mutate(name: String, vararg args: Pair<String, Any?>, select: String = "") = run("mutation", name, args.toMap(), select)

    private fun run(kind: String, name: String, args: Map<String, Any?>, select: String): JsonNode {
        val arguments = if (args.isEmpty()) "" else args.entries.joinToString(", ", "(", ")") { "${it.key}: ${literal(it.value)}" }
        val response = transport.send("$kind { $name$arguments${if (select.isEmpty()) "" else " { $select }"} }", token, institutionId)
        val errors = response["errors"]
        // 引数にはパスワードがあるので、エラーには操作の名前と理由だけを出す
        check(errors == null || errors.isEmpty) { "$name に失敗しました：${errors!!.joinToString("、") { error -> error["extensions"]?.get("reasons")?.takeIf { !it.isEmpty }?.joinToString("、") { it.asString() } ?: error["message"].asString() }}" }
        return response["data"][name]
    }

    private fun literal(value: Any?): String = when (value) {
        null -> "null"
        is Map<*, *> -> value.entries.joinToString(", ", "{", "}") { "${it.key}: ${literal(it.value)}" }
        is Iterable<*> -> value.joinToString(", ", "[", "]") { literal(it) }
        is Int, is Long, is Boolean -> value.toString()
        else -> JSON.writeValueAsString(value.toString())
    }

    private companion object {
        val JSON = jacksonObjectMapper()
    }
}

internal val JsonNode.recordId: Long get() = this["id"].asLong()
