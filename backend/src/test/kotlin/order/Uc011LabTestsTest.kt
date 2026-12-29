package com.sunlightjetrans.henrypoc.order

import com.sunlightjetrans.henrypoc.HenryTest
import com.sunlightjetrans.henrypoc.Masters
import com.sunlightjetrans.henrypoc.recordId
import com.sunlightjetrans.henrypoc.rows
import com.sunlightjetrans.henrypoc.text
import com.sunlightjetrans.henrypoc.texts
import kotlin.test.Test
import kotlin.test.assertEquals

class Uc011LabTestsTest : HenryTest() {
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
}
