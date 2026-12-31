package com.sunlightjetrans.kurasecon.medi.common

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import java.math.BigDecimal
import java.time.LocalDate
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager

data class CsvRejection(@GraphQLDescription("ファイルの何行目か。見出しが 1 行目") val line: Int, val reasons: List<String>)
data class CsvImportResult(val registered: Int, val rejected: List<CsvRejection>)

/** 見出しの名前で値を取り出す 1 行。値の誤りは、まとめて示せるように集める */
class CsvRow(val line: Int, private val values: Map<String, String>, private val problems: Problems) {
    fun text(name: String): String? = values[name]?.trim()?.ifEmpty { null }
    fun required(name: String): String = text(name) ?: "".also { problems.add("「$name」を入力してください") }

    private fun <T> parsed(name: String, parse: (String) -> T?): T? {
        val value = text(name) ?: return null
        return runCatching { parse(value) }.getOrNull().also { if (it == null) problems.add("「$name」の値が正しくありません") }
    }

    fun date(name: String): LocalDate? = parsed(name) { LocalDate.parse(it) }
    fun int(name: String): Int? = parsed(name) { it.toIntOrNull() }
    fun decimal(name: String): BigDecimal? = parsed(name) { it.toBigDecimalOrNull() }
    fun flag(name: String): Boolean = parsed(name) { mapOf("はい" to true, "いいえ" to false)[it] } ?: false
    fun <E : Enum<E>> choice(name: String, values: Collection<E>): E? = parsed(name) { v -> values.firstOrNull { it.name == v } }
}

object Csv {
    /** コンマ、引用符、改行を含む値だけを、引用符で囲む */
    fun format(rows: List<List<Any?>>): String = rows.joinToString("") { row ->
        row.joinToString(",", postfix = "\r\n") { value ->
            val text = value?.toString().orEmpty()
            if (text.any { it in ",\"\r\n" }) "\"${text.replace("\"", "\"\"")}\"" else text
        }
    }

    /** 引用符で囲んだ値の中では、改行とコンマも使える */
    fun parse(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var isQuoted = false
        var i = 0
        val source = text.removePrefix("\uFEFF").replace("\r\n", "\n")
        fun endField() { row += field.toString(); field.clear() }
        fun endRow() { endField(); rows += row; row = mutableListOf() }
        while (i < source.length) {
            val c = source[i]
            when {
                isQuoted && c == '"' && source.getOrNull(i + 1) == '"' -> { field.append('"'); i++ }
                c == '"' -> isQuoted = !isQuoted
                !isQuoted && c == ',' -> endField()
                !isQuoted && c == '\n' -> endRow()
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }

    /**
     * 1 行ずつ登録し、登録できない行と理由を一覧にする。1 行の失敗は、ほかの行に影響しない。
     * [isCheckOnly] なら検査だけを行い、何も残さない。
     */
    fun import(csv: String, headers: List<String>, isCheckOnly: Boolean, register: (CsvRow) -> Unit): CsvImportResult {
        val lines = parse(csv)
        val names = lines.firstOrNull()?.map { it.trim() } ?: reject("CSV に内容がありません")
        (headers - names.toSet()).takeIf { it.isNotEmpty() }?.let { reject("CSV に見出しがありません：${it.joinToString("、")}") }
        val rejected = mutableListOf<CsvRejection>()
        var registered = 0
        val all = savepoint("csv")
        lines.drop(1).forEachIndexed { index, values ->
            if (values.all { it.isBlank() }) return@forEachIndexed
            val row = savepoint("csv_row")
            try {
                val problems = Problems()
                val record = CsvRow(index + 2, names.zip(values).toMap(), problems)
                if (values.size != names.size) problems.add("列の数が見出しと違います")
                problems.throwIfAny()
                val result = runCatching { register(record) }
                problems.throwIfAny()
                result.getOrThrow()
                registered++
            } catch (e: Exception) {
                row.rollback()
                val reasons = generateSequence<Throwable>(e) { it.cause }.take(10).firstNotNullOfOrNull(::toBusinessException)?.reasons ?: throw e
                rejected += CsvRejection(index + 2, reasons)
            }
        }
        if (isCheckOnly) all.rollback()
        return CsvImportResult(registered, rejected)
    }

    private class Savepoint(val rollback: () -> Unit)

    private fun savepoint(name: String): Savepoint {
        val connection = TransactionManager.current().connection
        val point = connection.setSavepoint(name)
        return Savepoint { connection.rollback(point) }
    }
}
