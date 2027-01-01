package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.medicine
import com.sunlightjetrans.kurasecon.medi.Masters.procedure
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

/** 診療行為、薬、器材は、すべて架空のもの */
class Uc043AccountingRequestsTest : KuraseconTest() {
    private val select = "order { id status kind startDate } content { ... on AccountingRequestContent { items { name code item { quantity note } } } }"
    private val sheet = mapOf<String, Any?>("procedureCode" to "140000001")

    private inner class Scene(val clinic: Clinic, val doctor: User) {
        val nurse = clinic.staff(occupation = "看護師")
        val header = mapOf<String, Any?>("sessionId" to clinic.session(clinic.patient(), doctor), "doctorId" to doctor.staffId)
        fun request(vararg items: Map<String, Any?>, header: Map<String, Any?> = this.header) = nurse.mutate("requestAccounting", "header" to header, "input" to mapOf("items" to items.toList()), select = select)
        fun refuse(vararg items: Map<String, Any?>, header: Map<String, Any?> = this.header, user: User = nurse) =
            user.refused("requestAccounting", "header" to header, "input" to mapOf("items" to items.toList()), select = select)
        fun count() = nurse.query("orders", "sessionId" to header["sessionId"], select = "order { id }").size()
    }

    private fun scene(): Scene = clinic().let {
        Masters.register(
            it.admin, "2026-06-01", "procedures" to listOf(procedure("140000001", "架空の創傷処置"), procedure("113000001", "架空の指導")),
            "medicines" to listOf(medicine("1", form = "外用")), "equipment" to listOf(mapOf("code" to "71", "name" to "架空のカテーテル", "unit" to "本", "price" to "10")),
        )
        Scene(it, it.doctor())
    }

    @Test
    fun `UC-043 診療行為、医薬品、器材、保険外診療を探して選び、数量と実施日を入れると、医師の承認を待つ`(): Unit = with(scene()) {
        val medicine = clinic.medicine("1", "架空の消毒薬", form = "外用", unit = "mL")
        val service = clinic.admin.mutate("registerNonInsuredService", "input" to mapOf("name" to "架空の文書料", "priceWithTax" to "1100", "taxRate" to 10), select = "id").recordId
        val found = nurse.query("searchAccountingItems", "keyword" to "架空の", select = "procedures { name } medicines { facilityMedicine { name } } equipment { name } nonInsuredServices { name }")
        assertEquals(listOf<String?>("架空の指導", "架空の創傷処置"), found["procedures"].texts("name"), "名前の短い順に並べる（BR-513）")
        assertEquals(listOf(1, 1, 1), listOf("medicines", "equipment", "nonInsuredServices").map { found[it].size() })
        val saved = request(
            sheet + mapOf("quantity" to "2", "note" to "右前腕"), mapOf("facilityMedicineId" to medicine, "quantity" to "10.5"), mapOf("equipmentCode" to "71"), mapOf("nonInsuredServiceId" to service),
            header = header + ("startDate" to "2026-06-14"),
        )
        assertEquals(listOf<String?>("未承認", "会計依頼", "2026-06-14"), listOf("status", "kind", "startDate").map(saved["order"]::text))
        val items = saved["content"]["items"]
        assertEquals(listOf<String?>("架空の創傷処置", "架空の消毒薬", "架空のカテーテル", "架空の文書料"), items.texts("name"))
        assertEquals(listOf("2", "10.5", "1", "1"), items.rows.map { it["item"].text("quantity")!!.toBigDecimal().stripTrailingZeros().toPlainString() })
        assertEquals("右前腕", items[0]["item"].text("note"))
        assertEquals(1, doctor.query("orderRequests", "doctorId" to doctor.staffId, select = "request { order { id } }").size())
    }

    @Test
    fun `UC-043 A1 フォルダのセットから選ぶと、項目がまとめて入り、使えない項目は分かる`(): Unit = with(scene()) {
        val folder = doctor.mutate("registerOrderSetFolder", "name" to "処置", select = "id").recordId
        val items = listOf("""{"procedureCode":"140000001","quantity":2}""", """{"equipmentCode":"71"}""").map { mapOf("itemKind" to "算定項目", "content" to it) }
        val set = doctor.mutate("registerOrderSet", "input" to mapOf("name" to "架空の処置セット", "kind" to "会計依頼", "orderSetFolderId" to folder, "items" to items), select = "orderSet { id }")["orderSet"].recordId
        assertEquals(set, nurse.query("orderSets", "kind" to "会計依頼", select = "orderSet { id orderSetFolderId }")[0]["orderSet"].recordId)
        val chosen = nurse.query("accountingItemsOfSet", "orderSetId" to set, select = "procedureCode equipmentCode quantity isUnusable").rows
        assertEquals(listOf("false", "false"), chosen.map { it.text("isUnusable") })
        val saved = request(*chosen.map { mapOf("procedureCode" to it.text("procedureCode"), "equipmentCode" to it.text("equipmentCode"), "quantity" to it.text("quantity")) }.toTypedArray())
        assertEquals(listOf<String?>("架空の創傷処置", "架空のカテーテル"), saved["content"]["items"].texts("name"))
        Masters.register(clinic.admin, "2027-06-01", "procedures" to listOf(procedure("113000001", "架空の指導")), "abolishedCodes" to listOf("140000001"))
        val later = nurse.query("accountingItemsOfSet", "orderSetId" to set, "on" to "2027-06-01", select = "isUnusable")
        assertEquals(listOf<String?>("true", "false"), later.texts("isUnusable"))
    }

    @Test
    fun `BR-109 UC-043 A2 まだ来ていない日と日付未定では登録できず、当日と過去の日は登録できる`(): Unit = with(scene()) {
        assertRule("BR-109", refuse(sheet, header = header + ("startDate" to "2026-06-16")))
        assertRule("BR-109", refuse(sheet, header = header + ("isDateUndecided" to true)))
        assertEquals(0, count())
        for (date in listOf("2026-06-15", "2026-06-01")) request(sheet, header = header + ("startDate" to date))
        assertEquals(2, count())
    }

    @Test
    fun `UC-043 項目が一つに決まらないとき、使えない項目、正しくない数量では登録されない`(): Unit = with(scene()) {
        refuse()
        refuse(emptyMap())
        refuse(sheet + ("equipmentCode" to "71"))
        assertContains(refuse(mapOf("procedureCode" to "140000009")).reasons.single(), "140000009")
        refuse(sheet + ("quantity" to "0"))
        assertEquals(0, count())
    }

    @Test
    fun `UC-043 ほかの医療機関の会計依頼と院内の項目は見えず、使えない`(): Unit = with(scene()) {
        val medicine = clinic.medicine("1", form = "外用")
        val order = request(sheet)["order"].recordId
        val other = clinic("別の架空病院")
        val stranger = other.doctor()
        assertEquals("NOT_FOUND", refuse(sheet, user = stranger).code)
        assertEquals("NOT_FOUND", stranger.refusedQuery("order", "id" to order, select = "order { id }").code)
        val own = mapOf("sessionId" to other.session(other.patient(), stranger))
        assertContains(refuse(mapOf("facilityMedicineId" to medicine), header = own, user = stranger).reasons.single(), "使えない項目")
        assertEquals(0, stranger.query("searchAccountingItems", "keyword" to "架空の薬", select = "medicines { medicine { code } }")["medicines"].size())
    }
}
