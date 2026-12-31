package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertEquals

class Uc011LabTestsTest : KuraseconTest() {
    private val jlac10 = "3A010000002327101" // 架空の 17 桁
    private val select = "id name parentTestId medicalProcedureMasterId isClaimable validTo"

    @Test
    fun `UC-011 検査を追加すると、オーダーできる検査項目に入る`() {
        val admin = clinic().admin
        Masters.register(admin, "2026-06-01", "procedures" to listOf(Masters.procedure("160000001")))
        val parent = admin.mutate("registerLabTest", "input" to mapOf("name" to "架空の血算", "jlac10Code" to jlac10, "procedureCode" to "160000001"), select = select)
        admin.mutate("registerLabTest", "input" to mapOf("name" to "白血球", "parentTestId" to parent.recordId, "isOrderable" to false), select = select)
        assertEquals(listOf<String?>("架空の血算"), admin.query("labTests", "onlyOrderable" to true, select = select).texts("name"))
        assertEquals(2, admin.query("labTests", select = select).size())
        val group = admin.mutate("registerLabTestGroup", "name" to "入院時", "labTestIds" to listOf(parent.recordId), select = "labTests { name }")
        assertEquals(listOf<String?>("架空の血算"), group["labTests"].texts("name"))
    }

    @Test
    fun `UC-011 A1 名称を変えると、古い項目は前日で終わり、過去の名称が残る`() {
        val admin = clinic().admin
        val old = admin.mutate("registerLabTest", "input" to mapOf("name" to "旧名称"), select = select).recordId
        val child = admin.mutate("registerLabTest", "input" to mapOf("name" to "子項目", "parentTestId" to old), select = select).recordId
        val new = admin.mutate("changeLabTest", "id" to old, "effectiveFrom" to "2026-07-01", "input" to mapOf("name" to "新名称"), select = select).recordId
        val all = admin.query("labTests", "includesAll" to true, select = select).rows.associateBy { it.recordId }
        assertEquals("旧名称", all.getValue(old).text("name"))
        assertEquals("2026-06-30", all.getValue(old).text("validTo"))
        assertEquals(old, all.getValue(child)["parentTestId"].asLong(), "過去の親子は変わらない")
        val july = admin.query("labTests", "on" to "2026-07-01", select = select).rows.associate { it.text("name") to it.text("parentTestId") }
        assertEquals(mapOf<String?, String?>("新名称" to null, "子項目" to new.toString()), july)
    }

    @Test
    fun `UC-011 A2 請求しない検査は、診療行為を空欄にするか、請求しない設定にする`() {
        val admin = clinic().admin
        val blank = admin.mutate("registerLabTest", "input" to mapOf("name" to "院内の確認用"), select = select)
        assertEquals(null, blank.text("medicalProcedureMasterId"))
        val off = admin.mutate("registerLabTest", "input" to mapOf("name" to "請求しない検査", "isClaimable" to false), select = select)
        assertEquals(false, off["isClaimable"].asBoolean())
    }

    @Test
    fun `BR-019 JLAC10 は 17 桁でなければ登録できない`() {
        val admin = clinic().admin
        for (code in listOf(jlac10.dropLast(1), jlac10 + "0")) {
            assertRule("BR-019", admin.refused("registerLabTest", "input" to mapOf("name" to "架空", "jlac10Code" to code), select = select))
        }
        assertEquals(0, admin.query("labTests", "includesAll" to true, select = select).size(), "マスターは変わらない")
    }

    @Test
    fun `BR-020 検査機関は登録後に変えられず、古い項目を終えて新しく作る`() {
        val admin = clinic().admin
        val input = mapOf("name" to "架空の外注検査", "isExternal" to true, "laboratoryName" to "架空検査センターA")
        val id = admin.mutate("registerLabTest", "input" to input, select = select).recordId
        val moved = input + ("laboratoryName" to "架空検査センターB")
        assertRule("BR-020", admin.refused("changeLabTest", "id" to id, "effectiveFrom" to "2026-07-01", "input" to moved, select = select))
        admin.mutate("endLabTest", "id" to id, "lastDay" to "2026-06-30", select = select)
        admin.mutate("registerLabTest", "input" to moved + ("validFrom" to "2026-07-01"), select = select)
        assertEquals(1, admin.query("labTests", "on" to "2026-07-01", select = select).size())
    }

    @Test
    fun `UC-011 ほかの医療機関の検査項目は見えず、親項目にも選べない`() {
        val id = clinic().admin.mutate("registerLabTest", "input" to mapOf("name" to "架空"), select = select).recordId
        val other = clinic("別の架空病院").admin
        assertEquals(0, other.query("labTests", "includesAll" to true, select = select).size())
        assertEquals("NOT_FOUND", other.refused("registerLabTest", "input" to mapOf("name" to "子", "parentTestId" to id), select = select).code)
    }

    private val limits = "id unit decimalPlaces resultCategory sortOrder maleLowerLimit maleUpperLimit femaleLowerLimit femaleUpperLimit validTo"

    @Test
    fun `UC-011 単位、桁数、結果の分類と表示順を登録し、表示順に示す`() {
        val admin = clinic().admin
        val input = mapOf("name" to "架空の検査B", "unit" to "g/dL", "decimalPlaces" to 1, "resultCategory" to "架空の血液", "sortOrder" to 2)
        val saved = admin.mutate("registerLabTest", "input" to input, select = limits)
        assertEquals(listOf<String?>("g/dL", "1", "架空の血液", "2"), listOf("unit", "decimalPlaces", "resultCategory", "sortOrder").map(saved::text))
        admin.mutate("registerLabTest", "input" to mapOf("name" to "架空の検査A", "sortOrder" to 1), select = limits)
        assertEquals(listOf<String?>("架空の検査A", "架空の検査B"), admin.query("labTests", select = select).texts("name"))
        admin.refused("registerLabTest", "input" to mapOf("name" to "架空", "decimalPlaces" to 6), select = limits)
    }

    @Test
    fun `BR-240 基準値は男女それぞれに登録し、片方だけでもよく、変えるときは新しい項目になる`() {
        val admin = clinic().admin
        val old = admin.mutate("registerLabTest", "input" to mapOf("name" to "架空", "maleLowerLimit" to "13.5", "maleUpperLimit" to "17.5", "femaleUpperLimit" to "15.0"), select = limits)
        assertEquals(listOf<String?>("13.5000", "17.5000", null, "15.0000"), listOf("maleLowerLimit", "maleUpperLimit", "femaleLowerLimit", "femaleUpperLimit").map(old::text))
        assertRule("BR-240", admin.refused("registerLabTest", "input" to mapOf("name" to "架空2", "maleLowerLimit" to "2", "maleUpperLimit" to "1"), select = limits))
        admin.mutate("changeLabTest", "id" to old.recordId, "effectiveFrom" to "2026-07-01", "input" to mapOf("name" to "架空", "maleUpperLimit" to "18"), select = limits)
        val all = admin.query("labTests", "includesAll" to true, select = limits).rows
        assertEquals(listOf("17.5000" to "2026-06-30", "18.0000" to null), all.sortedBy { it.recordId }.map { it.text("maleUpperLimit") to it.text("validTo") })
    }
}
