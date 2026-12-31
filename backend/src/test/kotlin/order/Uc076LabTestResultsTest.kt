package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

/** 検査項目、基準値、結果は、すべて架空のもの */
class Uc076LabTestResultsTest : KuraseconTest() {
    private val sheet = "order { id } entries { category isWaiting enteredByName labTest { id name unit } range { lowerLimit upperLimit } result { value abnormalFlag comment source enteredAt } }"
    private val table = "name rows { labTest { name } range { upperLimit } cells { orderId testedOn isWaiting result { value abnormalFlag } } }"

    private inner class Scene(sex: String = "女") {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val technician = clinic.staff(occupation = "臨床検査技師", input = mapOf("name" to "架空 検査技師"))
        val patient = clinic.patient(more = arrayOf("sex" to sex))
        val visit = clinic.session(patient, doctor)

        fun test(name: String, vararg more: Pair<String, Any?>) = clinic.admin.mutate("registerLabTest", "input" to mapOf<String, Any?>("name" to name) + more, select = "id").recordId
        fun order(vararg tests: Long, on: String = "2026-06-15"): Long {
            val id = doctor.mutate(
                "orderLabTests", "header" to mapOf("sessionId" to visit, "startDate" to on, "acceptsWarnings" to true),
                "input" to mapOf("items" to tests.map { mapOf("labTestId" to it) }), select = "order { id }",
            )["order"].recordId
            technician.mutate("acceptOrders", "ids" to listOf(id), select = "order { id }")
            return id
        }

        private fun inputs(values: Array<out Pair<Long, String?>>) = values.map { (test, value) -> mapOf("labTestId" to test, "value" to value) }
        fun enter(order: Long, vararg values: Pair<Long, String?>, user: User = technician) = user.mutate("enterLabTestResults", "orderId" to order, "results" to inputs(values), select = sheet)["entries"].rows
        fun refuse(order: Long, vararg values: Pair<Long, String?>, user: User = technician) = user.refused("enterLabTestResults", "orderId" to order, "results" to inputs(values), select = sheet)
        fun entries(order: Long, user: User = doctor) = user.query("labTestResultSheet", "orderId" to order, select = sheet)["entries"].rows
        fun results(user: User = doctor) = user.query("labTestResults", "patientId" to patient, "from" to "2026-06-01", "to" to "2026-06-30", select = table).rows
        fun history(order: Long, test: Long) = doctor.query("labTestResultHistory", "orderId" to order, "labTestId" to test, select = "enteredByName result { value comment enteredAt replacedAt }").rows
        fun import(vararg lines: String, isCheckOnly: Boolean = false) = technician.mutate(
            "importLabTestResults", "csv" to (listOf("オーダー番号,検査コード,値,コメント") + lines).joinToString("\n"), "isCheckOnly" to isCheckOnly,
            select = "accepted { line orderId labTestName value abnormalFlag } rejected { line reasons }",
        )
    }

    private fun JsonNode.name() = this["labTest"].text("name")
    private fun JsonNode.outcome() = this["result"].text("value") to this["result"].text("abnormalFlag")

    @Test
    fun `UC-076 検査技師が値を入れると、性別に合う基準値で H と L が付き、医師が分類ごと、日ごとに見られる`(): Unit = with(Scene()) {
        val limits = arrayOf("maleLowerLimit" to "14", "maleUpperLimit" to "18", "femaleLowerLimit" to "12", "femaleUpperLimit" to "16")
        val a = test("架空の検査A", "unit" to "g/dL", "decimalPlaces" to 1, "resultCategory" to "架空の血液", *limits)
        val b = test("架空の検査B", "resultCategory" to "架空の血液", *limits)
        val c = test("架空の検査C", "resultCategory" to "架空の血液", *limits)
        val order = order(a, b, c)
        val blank = entries(order, technician).first()
        assertEquals(listOf<String?>("g/dL", "12.0000", "16.0000"), listOf(blank["labTest"].text("unit"), blank["range"].text("lowerLimit"), blank["range"].text("upperLimit")))
        val entered = enter(order, a to "13", b to "16.1", c to "11.9")
        assertEquals(listOf("13.0" to null, "16.1" to "H", "11.9" to "L"), entered.map { it.outcome() })
        assertEquals(listOf<String?>("架空 検査技師", "2026-06-15T09:00+09:00", "入力"), entered[0].let { listOf(it.text("enteredByName"), it["result"].text("enteredAt"), it["result"].text("source")) })
        val second = order(a, on = "2026-06-14")
        enter(second, a to "17")
        val shown = results().single()
        assertEquals("架空の血液", shown.text("name"))
        assertEquals(listOf("架空の検査A", "架空の検査B", "架空の検査C"), shown["rows"].rows.map { it.name() })
        assertEquals(listOf(Triple<String?, String?, String?>("2026-06-14", "17.0", "H"), Triple("2026-06-15", "13.0", null)), shown["rows"][0]["cells"].rows.map { Triple(it.text("testedOn"), it.outcome().first, it.outcome().second) })
    }

    @Test
    fun `UC-076 有効でないオーダーには結果を入れられない`(): Unit = with(Scene()) {
        val a = test("架空の検査A")
        val pending = doctor.mutate("orderLabTests", "header" to mapOf("sessionId" to visit), "input" to mapOf("items" to listOf(mapOf("labTestId" to a))), select = "order { id }")["order"].recordId
        assertContains(refuse(pending, a to "1").reasons.single(), "有効")
        assertTrue(entries(pending).single()["result"].isNull)
    }

    @Test
    fun `UC-076 A1 検査会社のファイルは、判定した内容を確かめてから登録する`(): Unit = with(Scene()) {
        val a = test("架空の外注A", "testCode" to "A01", "isExternal" to true, "laboratoryName" to "架空検査センター", "femaleUpperLimit" to "10")
        val order = order(a)
        val preview = import("$order,A01,12,架空のコメント", isCheckOnly = true)
        assertEquals(listOf<String?>("2", "$order", "架空の外注A", "12", "H"), listOf("line", "orderId", "labTestName", "value", "abnormalFlag").map(preview["accepted"][0]::text))
        assertTrue(entries(order).single()["result"].isNull, "確かめるだけなら登録しない")
        import("$order,A01,12,架空のコメント")
        val result = entries(order).single()["result"]
        assertEquals(listOf<String?>("12", "H", "架空のコメント", "取り込み"), listOf("value", "abnormalFlag", "comment", "source").map(result::text))
    }

    @Test
    fun `UC-076 A2 オーダーと対応しない行は理由とともに一覧にし、残りだけを登録する`(): Unit = with(Scene()) {
        val a = test("架空の外注A", "testCode" to "A01", "decimalPlaces" to 1)
        val order = order(a)
        val others = clinic("別の架空病院")
        val result = import("999999,A01,1,", "$order,ZZZ,1,", "$order,A01,,", "$order,A01,1.23,", "$order,A01,1.2,", "$order,A01,1.3,")
        assertEquals(listOf<String?>("6"), result["accepted"].texts("line"))
        val reasons = result["rejected"].rows.associate { it.text("line") to it["reasons"][0].asString() }
        assertEquals(setOf<String?>("2", "3", "4", "5", "7"), reasons.keys)
        for ((line, word) in mapOf("2" to "見つかりません", "3" to "ZZZ", "4" to "値", "5" to "小数 1 桁", "7" to "二つ以上")) assertContains(reasons.getValue(line), word)
        assertEquals("1.2", entries(order).single()["result"].text("value"))
        val stranger = others.admin.mutate("importLabTestResults", "csv" to "オーダー番号,検査コード,値,コメント\n$order,A01,9,", select = "accepted { line } rejected { reasons }")
        assertEquals(0 to 1, stranger["accepted"].size() to stranger["rejected"].size())
    }

    @Test
    fun `UC-076 A3 空のまま保存した項目は「結果待ち」と示し、後から入れられる`(): Unit = with(Scene()) {
        val (a, b) = test("架空の検査A") to test("架空の検査B")
        val order = order(a, b)
        assertEquals(listOf(false, true), enter(order, a to "1", b to "").map { it["isWaiting"].asBoolean() })
        assertEquals(listOf(false, true), results().single()["rows"].rows.map { it["cells"][0]["isWaiting"].asBoolean() })
        assertEquals(listOf(false, false), enter(order, b to "2").map { it["isWaiting"].asBoolean() })
        assertContains(refuse(order, a to "").reasons.single(), "空にはできません")
    }

    @Test
    fun `UC-076 A4 BR-245 結果を直すと新しい値を示し、直す前の値と、誰がいつ直したかが残る`(): Unit = with(Scene()) {
        val a = test("架空の検査A", "femaleUpperLimit" to "10")
        val order = order(a)
        enter(order, a to "100")
        enter(order, a to "100")
        assertEquals(1, history(order, a).size, "同じ値なら、直したことにしない")
        at("2026-06-15T11:00")
        val colleague = clinic.staff(occupation = "臨床検査技師", input = mapOf("name" to "架空 同僚"))
        assertEquals("9" to null, enter(order, a to "9", user = colleague).single().outcome())
        val (new, old) = history(order, a)
        assertEquals(listOf("架空 同僚", "9", "2026-06-15T11:00+09:00", null), listOf(new.text("enteredByName"), new["result"].text("value"), new["result"].text("enteredAt"), new["result"].text("replacedAt")))
        assertEquals(listOf<String?>("架空 検査技師", "100", "2026-06-15T09:00+09:00", "2026-06-15T11:00+09:00"), listOf(old.text("enteredByName"), old["result"].text("value"), old["result"].text("enteredAt"), old["result"].text("replacedAt")))
        assertEquals("9", results().single()["rows"][0]["cells"].rows.single()["result"].text("value"))
    }

    @Test
    fun `BR-241 親項目には結果を入れず、子項目ごとに入れる`(): Unit = with(Scene()) {
        val parent = test("架空の血算")
        val (white, red) = listOf("架空の白血球", "架空の赤血球").map { test(it, "parentTestId" to parent, "isOrderable" to false) }
        val order = order(parent)
        assertEquals(setOf("架空の白血球", "架空の赤血球"), entries(order).map { it.name() }.toSet())
        assertRule("BR-241", refuse(order, parent to "1"))
        assertEquals(setOf("1", "2"), enter(order, white to "1", red to "2").map { it["result"].text("value") }.toSet())
        assertContains(refuse(order, test("オーダーにない項目") to "1").reasons.single(), "このオーダーにない")
    }

    @Test
    fun `BR-242 分類の順、表示順に並べ、分類のない項目は最後の「未分類」にまとめる`(): Unit = with(Scene()) {
        val none = test("分類なし", "sortOrder" to 1)
        val late = test("架空の尿", "resultCategory" to "架空の尿検査", "sortOrder" to 30)
        val second = test("架空の血液2", "resultCategory" to "架空の血液", "sortOrder" to 20)
        val first = test("架空の血液1", "resultCategory" to "架空の血液", "sortOrder" to 10)
        val order = order(none, late, second, first)
        val expected = listOf("架空の血液" to "架空の血液1", "架空の血液" to "架空の血液2", "架空の尿検査" to "架空の尿", "未分類" to "分類なし")
        assertEquals(expected, entries(order).map { it.text("category") to it.name() })
        enter(order, none to "1", late to "1", second to "1", first to "1")
        assertEquals(expected, results().flatMap { category -> category["rows"].rows.map { category.text("name") to it.name() } })
    }

    @Test
    fun `BR-242 BR-243 作り直した項目は同じ行に示し、基準値は最新、H と L は検査した日の項目で決める`(): Unit = with(Scene()) {
        val old = test("旧名称", "testCode" to "A01", "femaleUpperLimit" to "10")
        val new = clinic.admin.mutate("changeLabTest", "id" to old, "effectiveFrom" to "2026-06-15", "input" to mapOf("name" to "新名称", "testCode" to "A01", "femaleUpperLimit" to "20"), select = "id").recordId
        enter(order(old, on = "2026-06-14"), old to "15")
        enter(order(new), new to "15")
        val row = results().single()["rows"].rows.single()
        assertEquals("新名称" to "20.0000", row.name() to row["range"].text("upperLimit"))
        assertEquals(listOf<String?>("H", null), row["cells"].rows.map { it.outcome().second })
    }

    @Test
    fun `BR-243 数字でない値と、基準値のない項目と、性別に合う基準値がない患者は判定しない`(): Unit = with(Scene(sex = "男")) {
        val (limited, free, female) = listOf(test("基準値あり", "maleUpperLimit" to "1"), test("基準値なし"), test("女性だけ", "femaleUpperLimit" to "1"))
        val entered = enter(order(limited, free, female), limited to "陽性", free to "999", female to "999")
        assertEquals(listOf<String?>(null, null, null), entered.map { it.outcome().second })
        assertEquals("H", enter(order(limited, on = "2026-06-14"), limited to "1.01").single().outcome().second)
    }

    @Test
    fun `BR-244 UC-047 結果が 1 件でもあれば、オーダーの変更と取消はできない`(): Unit = with(Scene()) {
        val (a, b) = test("架空の検査A") to test("架空の検査B")
        val order = order(a, b)
        enter(order, a to "1")
        val change = arrayOf("id" to order, "change" to emptyMap<String, Any?>(), "input" to mapOf("items" to listOf(mapOf("labTestId" to b))))
        assertRule("BR-118", doctor.refused("changeLabTests", *change, select = "order { id }"))
        assertRule("BR-119", doctor.refused("cancelOrder", "id" to order, "reason" to "架空の理由", select = "order { id }"))
        assertRule("BR-119", technician.refused("cancelOrder", "id" to order, "reason" to "架空の理由", select = "order { id }"))
    }

    @Test
    fun `UC-076 ほかの医療機関の結果は見えず、入れることもできない`(): Unit = with(Scene()) {
        val a = test("架空の検査A")
        val order = order(a)
        enter(order, a to "1")
        val stranger = clinic("別の架空病院").admin
        assertEquals("NOT_FOUND", stranger.refusedQuery("labTestResultSheet", "orderId" to order, select = sheet).code)
        assertEquals("NOT_FOUND", stranger.refusedQuery("labTestResultHistory", "orderId" to order, "labTestId" to a, select = "enteredByName").code)
        assertEquals("NOT_FOUND", stranger.refusedQuery("labTestResults", "patientId" to patient, "from" to "2026-06-01", "to" to "2026-06-30", select = table).code)
        assertEquals("NOT_FOUND", refuse(order, a to "2", user = stranger).code)
    }
}
