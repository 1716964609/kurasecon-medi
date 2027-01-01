package com.sunlightjetrans.kurasecon.medi.demo

/**
 * 告示と通知から自分で作った、医科の点数表の全項目と算定ルール（resources/score）。項目は、部ごとのファイル（items/A.csv など）に分ける。出典は SOURCES.md に書く。
 * ルールは、コードではなく、区分番号と注の番号（「A001/注8」など）で項目を指す。
 */
object DemoScore {
    data class Item(val key: String, val code: String, val name: String, val points: Int, val pointType: String, val categoryCode: String, val sectionCode: String, val basis: String, val others: Map<String, Any>) {
        fun toRow() = mapOf("code" to code, "name" to name, "points" to "$points", "pointType" to pointType, "categoryCode" to categoryCode, "sectionCode" to sectionCode) + others
    }

    /** 点数表の部。A 基本診療料、B 医学管理等、C 在宅、D 検査、E 画像、F 投薬、G 注射、H リハビリ、I 精神、J 処置、K 手術と輸血、L 麻酔、M 放射線、N 病理、O その他 */
    private val CHAPTERS = 'A'..'O'

    private val items: List<Item> = CHAPTERS.flatMap { rows("items/$it.csv") }.map { Item(it.getValue("key"), it.getValue("code"), it.getValue("name"), it.getValue("points").toInt(), it.getValue("pointType"), it.getValue("categoryCode"), it.getValue("sectionCode"), it.getValue("basis"), othersOf(it)) }
    /** 数量で点数が変わる項目の列と、計算と検査に使う条件の列 */
    private fun othersOf(row: Map<String, String>): Map<String, Any> = buildMap {
        for ((name, value) in row) if (value.isNotEmpty()) when (name) {
            "stepFrom", "stepTo", "stepSize" -> put(name, value.toInt())
            "stepPoints", "kana", "itemKind", "setting", "ageFrom", "ageTo", "judgmentGroup", "testGroup" -> put(name, value)
            "facility" -> put("facilityKind", value)
            "criterion" -> put("facilityCriterion", value)
            "blocksOutpatientManagement", "needsNotification" -> put(name, value == "1")
        }
    }

    private val byKey = items.associateBy { it.key }
    private val rules = rows("rules.csv")
    private val REFERENCE = Regex("\\{(.+?)}")

    val procedures: List<Map<String, Any?>> = items.map { it.toRow() }

    /** 国のマスターにあるコードと、告示から読んだ点数。見本のコードは入れない */
    fun officialPoints(): Map<String, java.math.BigDecimal> = items.filter { it.code.startsWith("1") }.associate { it.code to it.points.toBigDecimal() }

    fun code(key: String): String = item(key).code

    private fun item(key: String): Item = checkNotNull(byKey[key]) { "点数表に項目がありません：$key" }

    /** 空白で並べた項目。末尾の「*」は、その前が同じ項目のすべて */
    private fun codesOf(keys: String): List<String> = keys.split(" ").filter { it.isNotEmpty() }.flatMap { key ->
        if (key.endsWith("*")) items.filter { it.key.startsWith(key.dropLast(1)) }.map { it.code }.also { check(it.isNotEmpty()) { "点数表に項目がありません：$key" } } else listOf(code(key))
    }

    /** 登録する操作の入力を 1 件ずつ。一つの行に項目を並べたものは、項目ごとのルールに分ける */
    fun ruleInputs(revision: Long): List<Map<String, Any?>> = rules.flatMap { row ->
        fun text(name: String) = row.getValue(name).ifEmpty { null }
        val requirement = text("requirement")?.split("; ")?.joinToString("\n") { term -> REFERENCE.replace(term) { code(it.groupValues[1]) } }
        val related = text("related")?.let(::codesOf) ?: listOf(null)
        codesOf(row.getValue("items")).flatMap { code ->
            related.map { other ->
                mapOf(
                    "scoreTableRevisionId" to revision, "procedureCode" to code, "ruleType" to text("type"), "requirement" to requirement, "relatedProcedureCode" to other, "unit" to text("unit"),
                    "maxCount" to text("maxCount")?.toInt(), "countScope" to text("countScope"), "ageFrom" to text("ageFrom")?.toInt(), "ageTo" to text("ageTo")?.toInt(), "needsRecord" to (text("record") != null), "source" to text("source"), "ratePercent" to text("ratePercent")?.toInt(),
                ).filterValues { it != null }
            }
        }
    }

    /** 一緒に取れない項目、含まれる項目、回数の表（resources/score/relations）を、登録する操作の入力にする（UC-004） */
    fun relationInput(revision: Long): Map<String, Any?> {
        val rows = CHAPTERS.flatMap { rows("relations/$it.csv") }
        fun exception(row: Map<String, String>) = row.getValue("exception").isNotEmpty()
        // 同じ組は、先に書いたものだけを登録する
        val exclusions = rows.filter { it["kind"] == "背反" }.flatMap { row ->
            matching(row.getValue("item")).flatMap { one -> matching(row.getValue("other")).filter { it != one }.map { other -> Triple(one, other, row) } }
        }.distinctBy { (one, other, row) -> setOf(one, other) to row["period"] }.map { (one, other, row) ->
            mapOf("procedureCode" to one, "otherCode" to other, "period" to row["period"], "kept" to row["keeps"], "hasException" to exception(row), "source" to row["basis"])
        }
        val bundles = rows.filter { it["kind"] == "包括" }
        // 含まれる項目の並びが同じなら、同じグループにする
        val groups = bundles.map { it["other"] to exception(it) }.distinct().withIndex().associate { (i, key) -> key to "G%03d".format(i + 1) }
        return mapOf(
            "scoreTableRevisionId" to revision, "exclusions" to exclusions,
            "bundles" to bundles.flatMap { row -> matching(row.getValue("item")).map { mapOf("procedureCode" to it, "period" to row["period"], "groupCode" to groups.getValue(row["other"] to exception(row)), "source" to row["basis"]) } },
            "bundleMembers" to groups.flatMap { (key, group) -> matchingAll(key.first!!).map { mapOf("groupCode" to group, "procedureCode" to it, "hasException" to key.second) } },
            "countLimits" to rows.filter { it["kind"] == "回数" }.flatMap { row -> matching(row.getValue("item")).map { Triple(it, row["period"], row) } }.distinctBy { it.first to it.second }
                .map { (code, unit, row) -> mapOf("procedureCode" to code, "unit" to unit, "maxCount" to row.getValue("count").toInt(), "hasException" to exception(row), "source" to row["basis"]) },
        )
    }

    private fun matchingAll(names: String): List<String> {
        val (excluded, included) = names.split("、").partition { it.startsWith("-") }
        return (included.flatMap(::matching).toSet() - excluded.flatMap { matching(it.drop(1)) }.toSet()).toList()
    }

    /**
     * 表のキーが指す項目のコード。区分番号や部を指したときは、注と通則の加算を入れない。
     * 「=」で始まればその項目だけ、「/注*」で終われば、その区分の注の加算のすべて。読み方は tools/score-table/relations.py と同じ
     */
    private fun matching(key: String): List<String> = matched.getOrPut(key) {
        fun isUnder(item: Item) = item.key.startsWith(key) && item.key.getOrNull(key.length)?.isDigit() != true
        val isAddition = { item: Item -> "/注" in item.key || "通則" in item.key }
        when {
            key.startsWith("=") -> items.filter { it.key == key.drop(1) }
            key.endsWith("/注*") -> items.filter { it.key.startsWith(key.dropLast(1)) }
            "/注" in key || "通則" in key -> items.filter(::isUnder)
            key.length == 1 -> items.filter { it.sectionCode.startsWith(key) && !isAddition(it) }
            "/" !in key -> items.filter { it.sectionCode == key && !isAddition(it) }
            else -> items.filter { isUnder(it) && !isAddition(it) }
        }.map { it.code }.also { check(it.isNotEmpty()) { "点数表に項目がありません：$key" } }
    }

    private val matched = mutableMapOf<String, List<String>>()

    /** 値に「,」を含む行は作らない */
    private fun rows(file: String): List<Map<String, String>> {
        val lines = checkNotNull(DemoScore::class.java.getResourceAsStream("/score/$file")) { "見本のファイルがありません：$file" }.bufferedReader().use { it.readLines() }
        val names = lines.first().split(",")
        return lines.drop(1).map { line -> line.split(",").also { check(it.size == names.size) { "$file の列の数が合いません：$line" } }.let { names.zip(it).toMap() } }
    }
}
