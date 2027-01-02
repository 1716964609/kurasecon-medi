package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.SampleMasters
import com.sunlightjetrans.kurasecon.medi.demo.DemoScore
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import java.math.BigDecimal
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

/** 告示から作った見本の点数表で、区分番号と値を書いた会計依頼から、会計まで通す。患者は架空 */
class Uc043ProcedureChoicesTest : KuraseconTest() {
    override val masters = SampleMasters.点数表

    private val content = "order { id } content { ... on AccountingRequestContent { items { name code item { note } } undecided { sectionCode name choiceValues } } }"

    private fun section(code: String, vararg values: Pair<String, String>) = mapOf("sectionCode" to code, "values" to values.map { (name, value) -> mapOf("name" to name, "value" to value) })

    private fun ScoreScene.ask(session: Long, vararg items: Map<String, Any?>): JsonNode =
        doctor.mutate("requestAccounting", "header" to mapOf("sessionId" to session, "doctorId" to doctor.staffId), "input" to mapOf("items" to items.toList()), select = content)["content"]

    private fun ScoreScene.chosen(birthDate: String, vararg items: Map<String, Any?>): List<String?> = at("2026-06-15T10:00").let { ask(visit(patient(birthDate)), *items)["items"].texts("code") }

    @Test
    fun `UC-043 BR-527 面積、左右、部位、時間を書くと、その値の項目になり、会計に入る`(): Unit = with(ScoreScene(this)) {
        fun assertChosen(key: String, item: Map<String, Any?>) = assertEquals(listOf<String?>(DemoScore.code(key)), chosen("1980-04-01", item), key)
        assertChosen("J000/2", section("J000", "面積" to "300"))
        assertChosen("J000/1", section("J000", "面積" to "99.9"))
        assertChosen("J000/5", section("J000", "面積" to "6000"))
        assertChosen("K046/3", section("K046", "部位" to "大腿骨"))
        assertChosen("D218/2", section("D218", "時間" to "75"))
        assertChosen("D215-2", section("D215-2"))
        val bill = consult(patient(), "2026-06-15") { ask(it, section("J000", "面積" to "300")) }
        assertEquals(60, bill.pointsOf(DemoScore.procedures.single { it["code"] == DemoScore.code("J000/2") }["name"] as String))
    }

    @Test
    fun `UC-043 BR-527 患者の年齢で分かれる項目は、年齢で選ぶ`(): Unit = with(ScoreScene(this)) {
        val item = section("H007")
        assertEquals(listOf("H007/1", "H007/2", "H007/3").map { listOf<String?>(DemoScore.code(it)) }, listOf("2022-04-01", "2012-04-01", "1980-04-01").map { chosen(it, item) })
    }

    @Test
    fun `UC-043 BR-527 値が足りなければ選ばず、青の問題で示し、職員が項目を足すと消える`(): Unit = with(ScoreScene(this)) {
        val bill = consult(patient(), "2026-06-15") { ask(it, section("J000"), mapOf("procedureCode" to DemoScore.code("D208/1"))) }
        val message = bill.messages("青").single { "J000" in it }
        // 画面は、文の初めのここを読んで、値を入れる欄を出す。変えるときは、画面も直す
        assertTrue(Regex("^会計依頼の「.+」（J000）は、項目が決まらない").containsMatchIn(message), message)
        assertContains(message, "「面積」で分かれます")
        assertContains(message, "100cm2 未満")
        assertTrue(bill.items().none { it.text("name")!!.startsWith("創傷処置") })
        assertTrue(bill.add("J000/1").messages("青").none { "J000" in it })
    }

    @Test
    fun `UC-043 BR-527 一部の値だけを書いたときは、残りの項目だけを候補に示す`(): Unit = with(ScoreScene(this)) {
        val bill = consult(patient(), "2026-06-15") { ask(it, section("H007-4", "時間" to "65")) }
        val message = bill.messages("青").single { "H007-4" in it }
        assertContains(message, "「種類」で分かれます")
        assertTrue("４０分以上" !in message, message)
    }

    @Test
    fun `UC-043 BR-527 使えない値と、区分のない値は断る`(): Unit = with(ScoreScene(this)) {
        at("2026-06-15T10:00")
        val session = visit(patient())
        fun refuse(item: Map<String, Any?>) = doctor.refused("requestAccounting", "header" to mapOf("sessionId" to session, "doctorId" to doctor.staffId), "input" to mapOf("items" to listOf(item)), select = content).reasons.joinToString()
        assertContains(refuse(section("J000", "面積" to "広い")), "面積=広い")
        assertContains(refuse(section("K046", "部位" to "架空骨")), "部位=架空骨")
        assertContains(refuse(section("Z999")), "使えない項目")
        assertContains(refuse(mapOf("procedureCode" to DemoScore.code("J000/1"), "values" to listOf(mapOf("name" to "面積", "value" to "3")))), "区分番号と一緒に")
    }

    @Test
    fun `UC-043 BR-527 選べる値を、区分ごとに示す`(): Unit = with(ScoreScene(this)) {
        val list = doctor.query("procedureChoices", "sectionCode" to "k046", "on" to "2026-06-15", select = "sectionCode values { name options } procedures { code }")
        assertEquals("K046", list.text("sectionCode"))
        assertContains(list["values"].rows.single()["options"].rows.map { it.asString() }, "大腿骨")
        assertEquals(15, list["procedures"].size())
    }

    /** 依頼 16 の 5.2：「あ」の項目から、外来で使えるものを無作為に選び、オーダーから会計まで通す。種は固定する */
    @Test
    fun `UC-043 UC-058 BR-527 行えば算定する項目を無作為に 100 件選ぶと、どれもオーダーから会計まで、項目と点数が合う`(): Unit = with(ScoreScene(this, 40)) {
        val acts = Files.readAllLines(Path.of("../docs/calculation-coverage.csv")).drop(1).map { it.split(",") }.filter { it[3] == "あ" }.map { it[1] }
        val rows = DemoScore.procedures.associateBy { it["code"] as String }
        val sample = acts.map { it to rows.getValue(DemoScore.code(it)) }.filter { (_, row) -> row["setting"] != "入院" && row["facilityKind"] != "診療所" && row["pointType"] in setOf(null, "点数") }.shuffled(Random(16)).take(100)
        assertEquals(100, sample.size)
        val wrong = sample.mapNotNull { (key, row) ->
            val (code, name) = row["code"] as String to row["name"] as String
            val bill = consult(patient(birthDateFor(row)), "2026-06-15") { session ->
                if (key.take(4) in "D000".."D024") orderLabTest(session, code, name)
                else ask(session, if (key.first() in "CD" && row["choiceCondition"] == null) mapOf("procedureCode" to code) else section(row["sectionCode"] as String, *valuesFor(row)) + ("quantity" to (row["stepFrom"] ?: 1)))
            }
            val found = bill.items().filter { it.text("code") == code }
            val expected = (row.getValue("points") as String).toBigDecimal()
            val unit = bill["units"].rows.firstOrNull { unit -> unit["items"].rows.any { it.text("code") == code } }?.get("unit")?.text("points")?.toBigDecimal()
            if (found.size != 1) "$key $name：項目が ${found.size} 件" else if (unit != null && unit < expected && row["stepFrom"] == null && found.single().text("isExcluded") == "false") "$key $name：$unit 点（表は $expected 点）" else null
        }
        assertEquals(emptyList<String>(), wrong)
    }

    private fun ScoreScene.orderLabTest(session: Long, code: String, name: String) {
        val test = clerk.mutate("registerLabTest", "input" to mapOf("name" to name.take(100), "procedureCode" to code, "validFrom" to "2026-06-01"), select = "id").recordId
        doctor.mutate("orderLabTests", "header" to mapOf("sessionId" to session), "input" to mapOf("items" to listOf(mapOf("labTestId" to test))), select = "order { id }")
    }

    /** 年齢の条件があれば、その範囲の中の誕生日 */
    private fun birthDateFor(row: Map<String, Any?>): String {
        val (from, to) = row["ageFrom"] as String? to row["ageTo"] as String?
        val date = LocalDate.parse("2026-06-10")
        fun years(text: String) = Regex("(\\d+)歳").find(text)?.groupValues?.get(1)?.toLong()
        return when {
            from != null -> date.minusYears(years(from) ?: 1)
            to != null -> years(to)?.let { date.minusYears(it - 1) } ?: date
            else -> LocalDate.parse("1980-04-01")
        }.toString()
    }

    /** 項目の条件に合う値 */
    private fun valuesFor(row: Map<String, Any?>): Array<Pair<String, String>> = (row["choiceCondition"] as String?).orEmpty().split("; ").filter { it.isNotEmpty() }
        .map { Regex("(.+?)(>=|<=|=)(.+)").matchEntire(it)!!.destructured.let { (name, operator, value) -> Triple(name, operator, value.substringBefore("|")) } }.groupBy { it.first }
        .map { (name, terms) -> name to (terms.firstOrNull { it.second != "<=" } ?: terms.first()).third.let { it.toBigDecimalOrNull()?.max(BigDecimal.ZERO)?.toPlainString() ?: it } }.toTypedArray()
}
