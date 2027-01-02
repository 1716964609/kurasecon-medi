package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.order.AgeLimit
import com.sunlightjetrans.kurasecon.medi.Masters.procedure
import com.sunlightjetrans.kurasecon.medi.billing.OutpatientScene.Companion.rule
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.text
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

private fun item(code: String, name: String, section: String, points: Int = 10, type: String = "点数", vararg more: Pair<String, Any?>) =
    procedure(code, "架空の$name", points, "600", type) + ("sectionCode" to section) + more

private val PROCEDURES = listOf(
    item("41", "入院だけの項目", "Z901", more = arrayOf("setting" to "入院")), item("42", "病院だけの項目", "Z902", more = arrayOf("facilityKind" to "病院")),
    item("43", "乳幼児の項目", "Z903", more = arrayOf("ageTo" to "6歳")), item("44", "新生児の項目", "Z904", more = arrayOf("ageTo" to "生後28日")),
    item("45", "届出で変わる項目", "Z905", more = arrayOf("facilityCriterion" to "架空Ⅰ|架空Ⅱ")), item("46", "届出の要る項目", "Z906", more = arrayOf("needsNotification" to true)),
    item("47", "基本の項目", "Z907", more = arrayOf("itemKind" to "基本")), item("48", "注の加算", "Z907", more = arrayOf("itemKind" to "加算")),
    item("49", "価格で決まる項目", "Z908", 0, "手入力"),
    item("51", "検査一", "Z909", 11, more = arrayOf("testGroup" to "Z909", "judgmentGroup" to "架空の判断料", "blocksOutpatientManagement" to true)), item("52", "検査二", "Z909", 12, more = arrayOf("testGroup" to "Z909")),
    item("53", "まとめた検査", "Z909", 20, more = arrayOf("testGroup" to "Z909", "itemKind" to "まとめ")), item("54", "判断料", "Z910", 30), item("55", "外来の加算", "Z911", 5),
)

private class ConditionScene(test: KuraseconTest) : OutpatientScene(
    test, extraProcedures = PROCEDURES,
    extraRules = { revision ->
        listOf(
            rule(revision, "53", "加算", "requirement" to "含む項目の種類数>=2"), rule(revision, "54", "加算", "requirement" to "判断料=架空の判断料"),
            rule(revision, "55", "加算", "requirement" to "診察=初診\n外来管理加算!=算定できない"),
        )
    },
) {
    fun billed(patient: Long, vararg items: Pair<String, String>): JsonNode {
        val session = visit(patient, "2026-06-15T10:00:00+09:00", "内科")
        request(session, *items.map { (code, quantity) -> mapOf("procedureCode" to code, "quantity" to quantity) }.toTypedArray())
        finish(session)
        return accounting(session)
    }

    fun billed(patient: Long, vararg codes: String) = billed(patient, *codes.map { it to "1" }.toTypedArray())

    fun JsonNode.about(name: String, severity: String = "黄") = messages(severity).filter { "架空の$name" in it && "会計で追加" !in it }

    fun JsonNode.bills(name: String) = items().any { it.text("name") == "架空の$name" }
}

class Uc058ProcedureConditionsTest : KuraseconTest() {
    @Test
    fun `BR-509 マスターの列にある患者、医療機関、年齢、施設基準の条件に合わない項目を知らせる`(): Unit = with(ConditionScene(this)) {
        val view = billed(clinic.patient(), "41", "42", "43", "45")
        assertEquals(listOf("「架空の入院だけの項目」：入院の患者だけが算定できます"), view.about("入院だけの項目"))
        assertEquals(listOf("「架空の病院だけの項目」：病院だけが算定できます"), view.about("病院だけの項目"))
        assertEquals(listOf("「架空の乳幼児の項目」：年齢の条件（6歳未満）に合いません"), view.about("乳幼児の項目"))
        assertContains(view.about("届出で変わる項目").single(), "架空Ⅰ|架空Ⅱ")
        assertEquals(emptyList(), billed(clinic.patient(birthDate = "2021-01-01"), "43").about("乳幼児の項目"))
    }

    @Test
    fun `BR-509 年齢の条件は、日、月、就学の区切りでも比べる`() {
        fun isMet(birth: String, on: String, from: String?, to: String?) = AgeLimit.matches(LocalDate.parse(birth), LocalDate.parse(on), from, to)
        assertEquals(listOf(true, false), listOf("2026-06-28", "2026-06-29").map { isMet("2026-06-01", it, null, "生後28日") })
        assertEquals(listOf(true, false), listOf("2026-06-14", "2026-06-15").map { isMet("2020-06-16", it, null, "6歳") }, "誕生日の前の日に年を取る")
        assertEquals(listOf(true, false), listOf("2026-06-30", "2026-07-01").map { isMet("2023-06-16", it, null, "3歳の翌月") })
        assertEquals(listOf(true, false), listOf("2027-03-31", "2027-04-01").map { isMet("2021-04-01", it, null, "就学") }, "4 月 1 日生まれは早生まれ")
        assertTrue(isMet("2021-04-02", "2027-04-01", null, "就学"), "4 月 2 日生まれは次の年に就学する")
        assertTrue(!isMet("2021-04-02", "2026-06-15", "6歳", null))
        assertNull(AgeLimit.parse("六歳"))
        assertEquals(listOf("6歳以上15歳未満", "就学前", "3歳の誕生月まで"), listOf(AgeLimit.describe("6歳", "15歳"), AgeLimit.describe(null, "就学"), AgeLimit.describe(null, "3歳の翌月")))
    }

    @Test
    fun `BR-509 施設基準の届出が要る項目は、一つにまとめて青で知らせる`(): Unit = with(ConditionScene(this)) {
        assertEquals(listOf("施設基準の届出が要る項目です。届け出ているか確かめてください：架空の届出の要る項目（BR-509）"), billed(clinic.patient(), "46").about("届出の要る項目", "青"))
    }

    @Test
    fun `BR-510 元になる項目のない加算を知らせる`(): Unit = with(ConditionScene(this)) {
        assertEquals(listOf("「架空の注の加算」は加算ですが、元になる Z907 の項目がありません（BR-510）"), billed(clinic.patient(), "48").about("注の加算"))
        assertEquals(emptyList(), billed(clinic.patient(), "47", "48").about("注の加算"))
    }

    @Test
    fun `BR-511 点数を計算できない項目は、数量に点数を入れるまで、赤で知らせる`(): Unit = with(ConditionScene(this)) {
        assertContains(billed(clinic.patient(), "49").about("価格で決まる項目", "赤").single(), "数量に点数を入れてください")
        val view = billed(clinic.patient(), "49" to "123")
        assertEquals(emptyList(), view.about("価格で決まる項目", "赤"))
        // 初診 100 + 外来の加算 5 + 手で入れた 123
        assertEquals("228", view.text("totalPoints"))
    }

    @Test
    fun `BR-497 まとめの検査、判断料、外来管理加算を、マスターの列で決める`(): Unit = with(ConditionScene(this)) {
        val view = billed(clinic.patient(), "51", "52")
        assertEquals(listOf("true", "true", "false"), listOf("検査一", "検査二", "まとめた検査").map { name -> view.items().first { it.text("name") == "架空の$name" }.text("isExcluded") })
        assertEquals(true to false, view.bills("判断料") to view.bills("外来の加算"))
        // 初診 100 + まとめ 20 + 判断料 30
        assertEquals("150", view.text("totalPoints"))

        val single = billed(clinic.patient(), "52")
        assertEquals(listOf(false, false, true), listOf("まとめた検査", "判断料", "外来の加算").map { single.bills(it) })
    }

    @Test
    fun `BR-514 コードが同じ検査は、一つのオーダーで 1 回だけ算定し、オーダーを分けると別に数える`(): Unit = with(ConditionScene(this)) {
        fun test(name: String, code: String) = clerk.mutate("registerLabTest", "input" to mapOf("name" to name, "procedureCode" to code), select = "id").recordId
        val (white, red, sugar) = listOf(test("架空の白血球数", "51"), test("架空の赤血球数", "51"), test("架空の血糖", "52"))
        fun countOf(vararg orders: List<Long>): Map<String?, Int> {
            val session = visit(clinic.patient(), "2026-06-15T10:00:00+09:00", "内科")
            orders.forEach { tests ->
                val input = mapOf("items" to tests.map { mapOf("labTestId" to it, "isUrgent" to false) })
                val order = doctor.mutate("orderLabTests", "header" to mapOf("sessionId" to session, "acceptsWarnings" to true), "input" to input, select = "order { id }")["order"].recordId
                clerk.mutate("acceptOrders", "ids" to listOf(order), select = "order { id }")
            }
            finish(session)
            return accounting(session).items().groupingBy { it.text("name") }.eachCount().filterKeys { it in setOf("架空の検査一", "架空の検査二") }
        }
        assertEquals(mapOf<String?, Int>("架空の検査一" to 1, "架空の検査二" to 1), countOf(listOf(white, red, sugar)))
        assertEquals(mapOf<String?, Int>("架空の検査一" to 2), countOf(listOf(white), listOf(red)))
    }
}
