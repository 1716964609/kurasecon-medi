package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.procedure
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

/** 診療行為は、すべて架空のもの */
class Uc039PhysiologicalOrdersTest : KuraseconTest() {
    private val select = "order { id status kind startDate note } content { ... on PhysiologicalContent { items { procedure { name } item { comment } } } }"

    private inner class Scene(val clinic: Clinic, val doctor: User) {
        val header = mapOf<String, Any?>("sessionId" to clinic.session(clinic.patient(), doctor))
        private fun input(codes: Array<out String>) = mapOf("items" to codes.map { mapOf("procedureCode" to it, "comment" to "架空の備考") })
        fun order(vararg codes: String, header: Map<String, Any?> = this.header) = doctor.mutate("orderPhysiologicalTests", "header" to header, "input" to input(codes), select = select)
        fun refuse(vararg codes: String, user: User = doctor) = user.refused("orderPhysiologicalTests", "header" to header, "input" to input(codes), select = select)
    }

    private fun scene(vararg more: Map<String, Any?>) = clinic().let {
        val procedures = more.toList() + listOf(procedure("160000001", "架空の心電図", category = "60"), procedure("160000002", "架空の超音波", category = "60"), procedure("140000001", "架空の処置", category = "40"))
        Masters.register(it.admin, "2026-06-01", "procedures" to procedures)
        Scene(it, it.doctor())
    }

    @Test
    fun `UC-039 項目と実施日と備考を入れて出すと、依頼一覧に示される`() = with(scene()) {
        fun found(keyword: String) = doctor.query("searchPhysiologicalTests", "keyword" to keyword, select = "name").texts("name")
        assertEquals(listOf<String?>("架空の心電図", "架空の超音波"), found("架空"), "検査だけを示す")
        assertEquals(listOf<String?>("架空の超音波"), found("超音波"))
        val saved = order("160000001", "160000002", header = header + mapOf("startDate" to "2026-06-20", "note" to "架空の連絡"))
        assertEquals(listOf<String?>("未受諾", "生体検査", "2026-06-20", "架空の連絡"), listOf("status", "kind", "startDate", "note").map(saved["order"]::text))
        assertEquals(listOf<String?>("架空の備考", "架空の備考"), saved["content"]["items"].rows.map { it["item"].text("comment") })
        val requests = clinic.staff().query("orderRequests", "kinds" to listOf("生体検査"), "statuses" to listOf("未受諾"), select = "request { order { id } }")
        assertEquals(listOf(saved["order"].recordId), requests.rows.map { it["request"]["order"].recordId })
    }

    @Test
    fun `UC-039 診療識別が 3 桁でも 2 桁でも、先頭が 60 の検査だけが見つかる`() = with(
        scene(
            procedure("160000003", "架空の脳波", category = "600"), procedure("160000004", "架空の呼吸機能検査", category = "601"),
            procedure("160000005", "架空の手術", category = "500"), procedure("160000006", "架空の麻酔", category = "160"),
        ),
    ) {
        val found = doctor.query("searchPhysiologicalTests", "keyword" to "架空", select = "name").texts("name")
        assertEquals(setOf<String?>("架空の心電図", "架空の超音波", "架空の脳波", "架空の呼吸機能検査"), found.toSet())
        assertEquals("架空の脳波", order("160000003")["content"]["items"][0]["procedure"].text("name"))
    }

    @Test
    fun `BR-100 UC-039 A1 日付未定なら「準備中」になり、日付がないので会計に入らない`() = with(scene()) {
        val undecided = header + ("isDateUndecided" to true)
        val saved = order("160000001", header = undecided)["order"]
        assertEquals("準備中" to null, saved.text("status") to saved.text("startDate"))
        assertContains(
            doctor.refused("orderPhysiologicalTests", "header" to undecided + ("startDate" to "2026-06-20"), "input" to mapOf("items" to listOf(mapOf("procedureCode" to "160000001"))), select = select).reasons.single(),
            "日付未定",
        )
    }

    @Test
    fun `UC-039 項目がないか、有効でない項目なら、オーダーは出ない`() = with(scene()) {
        refuse()
        assertContains(refuse("160000009").reasons.single(), "160000009")
        assertEquals(0, doctor.query("orders", "sessionId" to header["sessionId"], select = "order { id }").size())
    }

    @Test
    fun `UC-039 ほかの医療機関の生体検査は見えず、患者も使えない`() = with(scene()) {
        val order = order("160000001")["order"].recordId
        val stranger = clinic("別の架空病院").doctor()
        assertEquals("NOT_FOUND", stranger.refusedQuery("order", "id" to order, select = "order { id }").code)
        assertEquals("NOT_FOUND", refuse("160000001", user = stranger).code)
    }
}
