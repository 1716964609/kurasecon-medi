package com.sunlightjetrans.kurasecon.medi.demo

import java.util.zip.GZIPInputStream

/**
 * 薬価基準と材料価格基準から自分で作った、薬と器材の一覧（resources/price）。出典は SOURCES.md に書く。
 * 手元のフォルダに国のマスターがあれば、薬と器材はその全件を使う
 */
object DemoPrices {
    private val local: LocalMasters? = LocalMasters.fromEnvironment()?.takeIf { it.hasPrices }

    val isLocal: Boolean get() = local != null

    private val listed: List<Map<String, String>> by lazy { rows("medicines.csv.gz") }

    val medicines: List<Map<String, Any?>> by lazy {
        val own = listed.associateBy { it.getValue("listCode") }
        local?.medicines?.map { row -> own[row["listCode"]]?.let { row + mapOf("ingredient" to it["ingredient"], "isOriginalWithGeneric" to it.flag("hasGeneric")) } ?: row }
            ?: listed.map {
                mapOf(
                    "code" to it["code"], "name" to it["name"], "unit" to it["unit"], "price" to it["price"], "dosageForm" to it["dosageForm"], "isNarcotic" to it.flag("isNarcotic"),
                    "isOriginalWithGeneric" to it.flag("hasGeneric"), "listCode" to it["listCode"], "ingredient" to it["ingredient"],
                )
            }
    }

    val equipment: List<Map<String, Any?>> by lazy {
        local?.equipment ?: rows("equipment.csv.gz").map { mapOf("code" to it["code"], "name" to it["name"], "unit" to it.getValue("unit").ifEmpty { null }, "price" to it["price"]) }
    }

    private val codes: Set<String> by lazy { medicines.map { it.getValue("code") as String }.toSet() }

    /** 選定療養の対象になる長期収載品。手元のマスターにないコードは除く */
    val longListed: List<Map<String, Any?>> by lazy {
        rows("long-listed.csv.gz").filter { it["code"] in codes }
            .map { mapOf("medicineCode" to it["code"], "highestGenericPrice" to it["maxGenericPrice"], "halfDifference" to it["halfDifference"], "insuredPrice" to it["insuredPrice"]) }
    }

    /** 採用薬の見本。全国でよく使われている成分の、後発品か先発品を一つずつ（コード、名前）。選び方は Q-608 */
    val formulary: List<Pair<String, String>> by lazy { rows("formulary.csv").filter { it["code"] in codes }.map { it.getValue("code") to it.getValue("name") } }

    /** 採用薬を登録する CSV。「ワーファリン」を「ワルファリン」でも探せるように、成分名を検索キーワードにする */
    fun formularyCsv(): String {
        val byCode = medicines.associateBy { it["code"] }
        return (listOf("医薬品コード,名称,検索キーワード,剤形,単位") + formulary.map { (code, name) -> byCode.getValue(code).let { "$code,$name,${it["ingredient"] ?: ""},${it["dosageForm"]},${it["unit"]}" } }).joinToString("\n")
    }

    private fun Map<String, String>.flag(name: String) = getValue(name) == "1"

    /** 値に「,」を含む行は作らない */
    private fun rows(file: String): List<Map<String, String>> {
        val stream = checkNotNull(DemoPrices::class.java.getResourceAsStream("/price/$file")) { "見本のファイルがありません：$file" }
        val lines = (if (file.endsWith(".gz")) GZIPInputStream(stream) else stream).bufferedReader().use { it.readLines() }
        val names = lines.first().split(",")
        return lines.drop(1).map { line -> line.split(",").also { check(it.size == names.size) { "$file の列の数が合いません：$line" } }.let { names.zip(it).toMap() } }
    }
}
