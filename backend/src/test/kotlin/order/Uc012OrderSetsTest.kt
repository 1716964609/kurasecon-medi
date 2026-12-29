package com.sunlightjetrans.henrypoc.order

import com.sunlightjetrans.henrypoc.HenryTest
import com.sunlightjetrans.henrypoc.Masters
import com.sunlightjetrans.henrypoc.User
import com.sunlightjetrans.henrypoc.recordId
import com.sunlightjetrans.henrypoc.text
import com.sunlightjetrans.henrypoc.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class Uc012OrderSetsTest : HenryTest() {
    private val select = "orderSet { id name validTo } items { itemKind content }"

    private fun set(name: String, vararg items: Pair<String, String>) =
        mapOf("name" to name, "kind" to "外来診療録", "items" to items.map { mapOf("itemKind" to it.first, "content" to it.second) })

    private fun User.masters() = Masters.register(
        this, "2026-06-01", "procedures" to listOf(Masters.procedure("1"), Masters.procedure("2")), "medicines" to listOf(Masters.medicine("6")),
        "diseases" to listOf(mapOf("code" to "1234567", "name" to "架空の病気")),
    )

    private fun User.names(on: String) = query("orderSets", "on" to on, select = select).toList().map { it["orderSet"].text("name") }

    @Test
    fun `UC-012 記録、オーダー、会計項目、傷病名をセットにして、病院全体で使う`() {
        val clinic = clinic()
        clinic.admin.masters()
        val doctor = clinic.doctor()
        val folder = doctor.mutate("registerOrderSetFolder", "name" to "かぜ", select = "id").recordId
        val input = set(
            "架空のかぜセット", "記録" to "のどの痛みがある。", "オーダー" to """{"type":"処方","input":{"items":[{"medicineCode":"6"}]}}""",
            "算定項目" to """{"procedureCode":"1"}""", "傷病名" to """{"diseaseCode":"1234567"}""",
        )
        doctor.mutate("registerOrderSet", "input" to input + ("orderSetFolderId" to folder), select = select)
        val seen = clinic.staff().query("orderSets", "kind" to "外来診療録", select = select)[0]
        assertEquals(listOf<String?>("記録", "オーダー", "算定項目", "傷病名"), seen["items"].texts("itemKind"))
    }

    @Test
    fun `UC-012 使えないコードを含むセットは保存できない`() {
        val doctor = clinic().run { admin.masters(); doctor() }
        val refusal = doctor.refused("registerOrderSet", "input" to set("誤り", "オーダー" to """{"type":"処方","input":{"items":[{"medicineCode":"9"}]}}"""), select = select)
        assertContains(refusal.reasons.single(), "使えないコードがあります：9")
        assertEquals(emptyList(), doctor.names("2026-06-15"))
    }

    @Test
    fun `UC-012 A1 改定で廃止されたコードを含むセットを探し、新しいコードに置き換える`() {
        val doctor = clinic().run { admin.masters(); doctor() }
        val id = doctor.mutate("registerOrderSet", "input" to set("処置セット", "算定項目" to """{"procedureCode":"1"}"""), select = select)["orderSet"].recordId
        Masters.register(clinic("改定を取り込む架空病院").admin, "2027-06-01", "procedures" to listOf(Masters.procedure("2")), "abolishedCodes" to listOf("1"))

        val found = doctor.query("orderSetsWithAbolishedCodes", "on" to "2027-06-01", select = "orderSet { id } codes")
        assertEquals(id, found[0]["orderSet"].recordId)
        assertEquals("1", found[0]["codes"][0].asString())
        doctor.mutate("changeOrderSet", "id" to id, "effectiveFrom" to "2027-06-01", "input" to set("処置セット", "算定項目" to """{"procedureCode":"2"}"""), select = select)
        assertEquals(0, doctor.query("orderSetsWithAbolishedCodes", "on" to "2027-06-01", select = "codes").size())
    }

    @Test
    fun `BR-021 使用中のセットは直接変えず、新しいセットを作って古いものを終える`() {
        val doctor = clinic().doctor()
        val id = doctor.mutate("registerOrderSet", "input" to set("旧", "記録" to "旧い文章"), select = select)["orderSet"].recordId
        assertRule("BR-021", doctor.refused("updateOrderSet", "id" to id, "input" to set("新", "記録" to "新しい文章"), select = select))
        doctor.mutate("changeOrderSet", "id" to id, "effectiveFrom" to "2026-07-01", "input" to set("新", "記録" to "新しい文章"), select = select)
        assertEquals(listOf<String?>("旧"), doctor.names("2026-06-30"))
        assertEquals(listOf<String?>("新"), doctor.names("2026-07-01"))
    }

    @Test
    fun `UC-012 まだ使い始めていないセットは、そのまま直せる`() {
        val doctor = clinic().doctor()
        val input = set("準備中", "記録" to "下書き") + ("validFrom" to "2026-07-01")
        val id = doctor.mutate("registerOrderSet", "input" to input, select = select)["orderSet"].recordId
        val saved = doctor.mutate("updateOrderSet", "id" to id, "input" to set("完成", "記録" to "清書") + ("validFrom" to "2026-07-01"), select = select)
        assertEquals(listOf<String?>("清書"), saved["items"].texts("content"))
    }

    @Test
    fun `UC-012 記録テンプレートを分類ごとに登録する`() {
        val staff = clinic().staff()
        val types = staff.query("clinicalDocumentTypes", select = "id name")
        assertEquals(listOf<String?>("入院", "看護", "リハビリ", "手術"), types.texts("name"))
        val nursing = types[1].recordId
        staff.mutate("registerRecordTemplate", "input" to mapOf("clinicalDocumentTypeId" to nursing, "name" to "申し送り", "content" to "S:\nO:"), select = "id")
        assertEquals(1, staff.query("recordTemplates", "clinicalDocumentTypeId" to nursing, select = "name").size())
        assertEquals(0, staff.query("recordTemplates", "clinicalDocumentTypeId" to types[0].recordId, select = "name").size())
    }

    @Test
    fun `UC-012 ほかの医療機関のセットとテンプレートは見えない`() {
        val a = clinic().doctor()
        a.mutate("registerOrderSet", "input" to set("架空", "記録" to "文章"), select = select)
        val type = a.query("clinicalDocumentTypes", select = "id")[0].recordId
        a.mutate("registerRecordTemplate", "input" to mapOf("clinicalDocumentTypeId" to type, "name" to "架空", "content" to "文章"), select = "id")
        val b = clinic("別の架空病院").admin
        assertEquals(0, b.query("orderSets", select = select).size())
        assertEquals(0, b.query("recordTemplates", select = "id").size())
    }
}
