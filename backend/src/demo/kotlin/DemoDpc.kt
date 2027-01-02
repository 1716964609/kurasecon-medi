package com.sunlightjetrans.kurasecon.medi.demo

import java.util.zip.GZIPInputStream

/** 国の DPC 電子点数表から作った、分類と定義表（resources/dpc）。出典は SOURCES.md に書く（UC-008） */
object DemoDpc {
    /** 定義表にある ICD-10 と、その名称。コードは ICD-10 をそのまま使う、見本のもの */
    val diseases: List<Map<String, Any?>> by lazy {
        definitions.filter { it["kind"] == "ICD" && "!" !in it.getValue("code") }.map { row -> row.getValue("code").removeSuffix("$").let { mapOf("code" to it, "name" to row["name"], "icd10Code" to it) } }.distinctBy { it["code"] }
    }

    val classifications: List<Map<String, Any?>> by lazy { rows("classifications.csv.gz").map(::classificationOf) }
    val definitionRows: List<Map<String, Any?>> get() = definitions.map(::definitionOf)
    private val definitions by lazy { rows("definitions.csv.gz") }

    /** 一度に送ると、サーバーのメモリー（-Xmx256m）に入らないので、分けて送る。初めに、分類と ICD の行を送る */
    fun register(admin: DemoApi, from: String) {
        val (icd, others) = definitions.partition { it["kind"] == "ICD" }
        fun send(vararg files: Pair<String, Any?>) = admin.mutateLarge("importDpcMasters", "files" to mapOf("effectiveFrom" to from, *files), "DpcFilesInput", select = "definitions")
        send("classifications" to classifications, "definitions" to icd.map(::definitionOf))
        others.chunked(ROWS).forEach { part -> send("classifications" to emptyList<Any>(), "definitions" to part.map(::definitionOf), "continues" to true) }
    }

    private fun classificationOf(row: Map<String, String>) = row.mapValues { (name, value) ->
        when (name) {
            "code", "diseaseName" -> value
            "treatmentValues" -> value.ifEmpty { null }
            "isFeeForService" -> value == "1"
            else -> value.toInt()
        }
    }

    private fun definitionOf(row: Map<String, String>) = row.mapValues { (name, value) ->
        when (name) {
            "priority" -> value.toIntOrNull()
            "rule", "note" -> value.ifEmpty { null }
            else -> value
        }
    }

    private const val ROWS = 6000

    /** 値に「,」を含む行は作らない */
    private fun rows(file: String): List<Map<String, String>> {
        val stream = checkNotNull(DemoDpc::class.java.getResourceAsStream("/dpc/$file")) { "見本のファイルがありません：$file" }
        val lines = GZIPInputStream(stream).bufferedReader().use { it.readLines() }
        val names = lines.first().split(",")
        return lines.drop(1).map { line -> line.split(",").also { check(it.size == names.size) { "$file の列の数が合いません：$line" } }.let { names.zip(it).toMap() } }
    }
}
