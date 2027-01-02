package com.sunlightjetrans.kurasecon.medi.demo

import java.nio.charset.Charset
import java.nio.file.Files
import java.nio.file.Path
import java.text.Normalizer
import kotlin.io.path.name

/**
 * 手元のフォルダに置いた、国の診療行為、医薬品、特定器材のマスターと電子点数表を、もとの形のまま読む。
 * ファイルはリポジトリに入れない。行の中身を、ログにもエラーの文にも出さない。
 */
class LocalMasters(private val folder: Path) {
    /** 1 行の列。番号は、仕様説明書の項番 */
    class Row(private val values: List<String>) {
        operator fun get(number: Int) = values[number - 1]
    }

    private fun rows(path: Path): Sequence<Row> = sequence {
        Files.newBufferedReader(path, CHARSET).use { reader -> reader.lineSequence().filter { it.isNotEmpty() }.forEach { yield(Row(split(it))) } }
    }

    private fun table(name: String): Sequence<Row> = rows(
        checkNotNull(Files.list(folder.resolve("tensuhyo")).use { files -> files.filter { it.name.startsWith(name) && it.name.endsWith(".csv") }.findFirst().orElse(null) }) { "電子点数表のファイルがありません：$name" },
    )

    /** いちばん新しい日付のファイル。[prefix] は、s（診療行為）、y（医薬品）、t（特定器材） */
    private fun masterFile(prefix: String): Path? = if (!Files.isDirectory(folder)) null else
        Files.list(folder).use { files -> files.filter { MASTER.matchEntire(it.name)?.groupValues?.get(1) == prefix }.toList() }.maxByOrNull { it.name }

    private fun masterRows(prefix: String, label: String): Sequence<Row> = rows(checkNotNull(masterFile(prefix)) { "手元のフォルダに、${label}マスター（${prefix}_日付.csv）がありません" })

    val hasRelations: Boolean get() = Files.isDirectory(folder.resolve("tensuhyo"))

    /** 診療行為の全件を、登録する操作の入力の形にしたもの */
    val procedures: List<Map<String, Any?>> by lazy { masterRows("s", "診療行為").map(::procedureOf).toList() }

    val hasPrices: Boolean get() = masterFile("y") != null && masterFile("t") != null

    /** 医薬品の全件。点数で決まっている調剤料など、薬価でないものは除く */
    val medicines: List<Map<String, Any?>> by lazy { masterRows("y", "医薬品").filter { it[11] == "1" }.map(::medicineOf).toList() }
    val medicinesWithoutPrice: Int get() = masterRows("y", "医薬品").count { it[11] != "1" }

    /** 特定器材の全件 */
    val equipment: List<Map<String, Any?>> by lazy {
        masterRows("t", "特定器材").map { mapOf("code" to it[3], "name" to it[37].ifEmpty { it[5] }, "unit" to half(it[10]).ifEmpty { null }, "price" to it[12], "priceType" to PRICE_TYPES.getValue(it[11])) }.toList()
    }

    /** 傷病名の全件。廃止したものは除く */
    val diseases: List<Map<String, Any?>> get() = if (diseaseFile() == null) emptyList() else rows(diseaseFile()!!).filter { it[24].trim() in setOf("", "99999999") }
        .map { mapOf("code" to it[3], "name" to it[6], "icd10Code" to it[16].trim().ifEmpty { null }, "isSpecificDisease" to (it[21] in SPECIFIC_DISEASES)) }.toList()

    private fun diseaseFile(): Path? = if (!Files.isDirectory(folder)) null else Files.list(folder).use { files -> files.filter { DISEASE.matches(it.name) }.toList() }.maxByOrNull { it.name }

    private fun medicineOf(row: Row): Map<String, Any?> = mapOf(
        "code" to row[3], "name" to row[35].ifEmpty { row[5] }, "unit" to half(row[10]).ifEmpty { NO_UNIT }, "price" to row[12], "dosageForm" to FORMS.getValue(row[28]),
        "isNarcotic" to (row[14] == "1"), "listCode" to row[32].trim().ifEmpty { null },
    ).filterValues { it != null }

    private fun half(text: String) = Normalizer.normalize(text, Normalizer.Form.NFKC)

    private fun procedureOf(row: Row): Map<String, Any?> = buildMap {
        val type = POINT_TYPES.getValue(row[11])
        put("code", row[3])
        put("name", row[5])
        put("points", if (type == "手入力") "0" else row[12])
        put("pointType", type)
        put("categoryCode", row[15])
        put("sectionCode", sectionOf(row))
        put("itemNumber", row[94].toIntOrNull()?.takeIf { it > 0 }?.toString())
        // 2～4 は DPC だけの項目、9 は対象にならない項目
        put("isDpcBundled", when (row[18]) { "0" -> true; "1" -> false; else -> null })
        if (row[30] == "1") { put("stepFrom", row[31].toInt()); put("stepTo", row[32].toInt()); put("stepSize", row[33].toInt()); put("stepPoints", row[34]) }
        put("kana", Normalizer.normalize(row[7], Normalizer.Form.NFKC).ifEmpty { null })
        put("itemKind", when (row[68]) { "7" -> "加算"; "9" -> "通則加算"; else -> "基本" })
        put("setting", when (row[13]) { "1" -> "入院"; "2" -> "外来"; else -> null })
        put("facilityKind", when (row[19]) { "1" -> "病院"; "2" -> "診療所"; else -> null })
        put("ageFrom", ageOf(row[41]))
        put("ageTo", ageOf(row[42]))
        put("blocksOutpatientManagement", row[56] == "1")
        // 判断料そのものと、判断料の加算にも番号があるので、実施の項目だけを使う
        put("judgmentGroup", JUDGMENTS[row[51]].takeIf { row[50] != "2" })
        put("testGroup", TEST_GROUPS[row[16]])
        put("needsNotification", (72..81).any { row[it].trim('0').isNotEmpty() })
    }.filterValues { it != null }

    private fun sectionOf(row: Row): String? = if (row[85].isBlank() || row[85] == "-") null else row[85] + row[92] + row[93].toInt().let { if (it == 0) "" else "-$it" }

    private fun ageOf(text: String): String? = when {
        text == "00" -> null
        text in AGES -> AGES.getValue(text)
        else -> "${checkNotNull(text.toIntOrNull()) { "年齢の書き方が分かりません" }}歳"
    }

    /** 電子点数表を、少しずつに分けて登録する操作の入力にする。全件を一度に持たない */
    fun relationInputs(revision: Long): Sequence<Map<String, Any?>> = sequence {
        suspend fun SequenceScope<Map<String, Any?>>.send(name: String, rows: Sequence<Map<String, Any?>>) = yieldAll(inParts(name, rows))

        for ((number, period) in listOf("03-1" to "日", "03-2" to "月", "03-3" to "同時", "03-4" to "週")) {
            // 組は両方の向きで書いてあるので、片方だけを入れる
            send("exclusions", table(number).filter { it[2] < it[4] }.map { mapOf("procedureCode" to it[2], "otherCode" to it[4], "period" to period, "kept" to KEPT.getValue(it[6]), "hasException" to (it[7] == "1"), "source" to SOURCE) })
        }
        val supplements = table("01").toList()
        send("bundles", supplements.asSequence().flatMap { row -> listOf(4, 6, 8).filter { row[it].trim('0').isNotEmpty() }.map { mapOf("procedureCode" to row[2], "period" to BUNDLE_PERIODS.getValue(row[it].toInt()), "groupCode" to row[it + 1], "source" to SOURCE) } })
        send("bundleMembers", table("02").map { mapOf("groupCode" to it[2], "procedureCode" to it[3], "hasException" to (it[5] == "1")) })
        send("wardFees", supplements.asSequence().filter { it[20].trim('0').isNotEmpty() }.map { mapOf("procedureCode" to it[2], "groupCode" to it[20]) })
        send("wardAdditions", table("04").map { mapOf("groupCode" to it[2], "procedureCode" to it[3], "choice" to it[5].trim('0').ifEmpty { null }) })
        send("countLimits", table("05").mapNotNull { row -> unitOf(row[5])?.let { mapOf("procedureCode" to row[2], "unit" to it, "maxCount" to row[6].toInt(), "hasException" to (row[7] == "1"), "source" to SOURCE) } })
    }.let { numbered(it, revision) }

    /** ファイルの行の数 */
    fun countOf(name: String): Int = table(name).count()

    companion object {
        /** この環境変数で、手元のフォルダを指定したときだけ使う */
        const val VARIABLE = "KURASECON_LOCAL_MASTERS"
        private const val SOURCE = "医科電子点数表"
        private const val CHUNK = 10_000
        private val CHARSET = Charset.forName("windows-31j")
        private val MASTER = Regex("([syt])_\\d{8}\\.csv")
        /** 特定疾患等対象区分。05 は特定疾患療養管理料、08 は特定疾患療養管理料とてんかん指導料 */
        private val SPECIFIC_DISEASES = setOf("05", "08")
        private val DISEASE = Regex("b_\\d{8}\\.txt")
        private val POINT_TYPES = mapOf("1" to "金額", "3" to "点数", "4" to "手入力", "5" to "割合加算", "6" to "割合減算", "7" to "減点", "8" to "減点")
        private const val NO_UNIT = "単位なし"
        private val FORMS = mapOf("1" to "内用", "4" to "注射", "6" to "外用", "8" to "歯科")
        private val PRICE_TYPES = mapOf("1" to "金額", "2" to "購入価格", "5" to "割合加算", "9" to "乗算割合")
        private val JUDGMENTS = mapOf("1" to "尿・糞便等検査", "2" to "血液学的検査", "3" to "生化学的検査（Ⅰ）", "4" to "生化学的検査（Ⅱ）", "5" to "免疫学的検査", "6" to "微生物学的検査", "17" to "遺伝子関連・染色体検査")
        private val TEST_GROUPS = mapOf("6" to "D006", "1" to "D007", "2" to "D008", "5" to "D009", "3" to "D013", "7" to "D014", "15" to "D006-27の1", "16" to "D006-27の2")
        private val AGES = mapOf("AA" to "生後28日", "AE" to "生後90日", "B3" to "3歳の翌月", "B6" to "6歳の翌月", "BF" to "15歳の翌月", "BK" to "20歳の翌月", "MG" to "就学")
        private val KEPT = mapOf("1" to "この項目", "2" to "相手", "3" to "どちらか")

        /** 5 は手術の前の 1 週間、6 は 1 回の手術 */
        private val BUNDLE_PERIODS = mapOf(1 to "日", 2 to "月", 3 to "同時", 5 to "週", 6 to "同時")
        private val UNITS = Regex("(\\d{1,3})?(日|週|月|入院中|一連)")

        /** 回数を数えられる単位だけを使う。部位や手術ごとの上限は、会計の項目からは分からない */
        fun unitOf(text: String): String? = Normalizer.normalize(text, Normalizer.Form.NFKC).let { unit ->
            when {
                UNITS.matches(unit) -> unit
                unit == "患者当り" -> "患者"
                unit == "5年" -> "60月"
                unit in setOf("入院初日", "退院時") -> "入院中"
                else -> null
            }
        }

        /** 大きい表は分けて送る。一度に送ると、サーバーのメモリー（-Xmx256m）に入らない */
        fun inParts(name: String, rows: Sequence<Map<String, Any?>>): Sequence<Map<String, Any?>> = rows.chunked(CHUNK).map { mapOf(name to it) }

        fun numbered(parts: Sequence<Map<String, Any?>>, revision: Long): Sequence<Map<String, Any?>> =
            parts.withIndex().map { (i, tables) -> tables + mapOf("scoreTableRevisionId" to revision, "continues" to (i > 0)) }

        fun fromEnvironment(): LocalMasters? = System.getenv(VARIABLE)?.takeIf { it.isNotBlank() }?.let { LocalMasters(Path.of(it)) }

        /** 「"」で囲んだ値の中の「,」は区切りにしない */
        private fun split(line: String): List<String> {
            val values = mutableListOf<String>()
            val value = StringBuilder()
            var isQuoted = false
            for (c in line) when {
                c == '"' -> isQuoted = !isQuoted
                c == ',' && !isQuoted -> { values += value.toString(); value.clear() }
                else -> value.append(c)
            }
            return values + value.toString()
        }
    }
}
