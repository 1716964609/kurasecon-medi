package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

/** 検査項目は、すべて架空のもの */
class Uc038LabTestOrdersTest : KuraseconTest() {
    private val select = "order { id status kind startDate } content { ... on LabTestContent { items { item { isUrgent } labTest { name } } billedTests { name } } }"

    private inner class Scene(val clinic: Clinic, val doctor: User) {
        val header = mapOf<String, Any?>("sessionId" to clinic.session(clinic.patient(), doctor))
        val confirmed = header + ("acceptsWarnings" to true)

        fun test(name: String, vararg more: Pair<String, Any?>) = clinic.admin.mutate("registerLabTest", "input" to mapOf<String, Any?>("name" to name) + more, select = "id").recordId
        private fun input(tests: LongArray, urgent: Long?) = mapOf("items" to tests.map { mapOf("labTestId" to it, "isUrgent" to (it == urgent)) })
        fun order(vararg tests: Long, header: Map<String, Any?> = this.header, urgent: Long? = null) =
            doctor.mutate("orderLabTests", "header" to header, "input" to input(tests, urgent), select = select)
        fun refuse(vararg tests: Long, header: Map<String, Any?> = this.header, user: User = doctor) =
            user.refused("orderLabTests", "header" to header, "input" to input(tests, null), select = select)
    }

    private fun scene() = clinic().let { Scene(it, it.doctor()) }

    @Test
    fun `UC-038 グループから項目と至急を選んで出すと、採取日とともに検査科の依頼一覧に示される`() = with(scene()) {
        val (blood, urine) = test("架空の血算") to test("架空の尿検査")
        clinic.admin.mutate("registerLabTestGroup", "name" to "入院時", "labTestIds" to listOf(blood, urine), select = "group { id }")
        assertEquals(listOf<String?>("架空の血算", "架空の尿検査"), doctor.query("labTestGroups", select = "labTests { name }")[0]["labTests"].texts("name"))
        val saved = order(blood, urine, header = header + ("startDate" to "2026-06-17"), urgent = blood)
        assertEquals("未受諾" to "2026-06-17", saved["order"].let { it.text("status") to it.text("startDate") })
        assertEquals(listOf("架空の血算" to true, "架空の尿検査" to false), saved["content"]["items"].rows.map { it["labTest"].text("name") to it["item"]["isUrgent"].asBoolean() })
        val requests = clinic.staff(occupation = "臨床検査技師").query("orderRequests", "kinds" to listOf("検体検査"), "statuses" to listOf("未受諾"), select = "request { order { id } }")
        assertEquals(listOf(saved["order"].recordId), requests.rows.map { it["request"]["order"].recordId })
    }

    @Test
    fun `UC-038 A1 重複する項目を知らせ、確認すれば続けられる`() = with(scene()) {
        val (blood, urine) = test("架空の血算") to test("架空の尿検査")
        val twice = refuse(blood, blood, urine)
        assertEquals("NEEDS_CONFIRMATION", twice.code)
        assertContains(twice.reasons.single(), "架空の血算")
        assertEquals(listOf<String?>("架空の血算", "架空の尿検査"), order(blood, blood, urine, header = confirmed)["content"]["items"].rows.map { it["labTest"].text("name") }, "一つにまとまる")
        val again = refuse(blood)
        assertEquals("NEEDS_CONFIRMATION", again.code)
        assertContains(again.reasons.single(), "同じ採取日")
        order(blood, header = confirmed)
        order(blood, header = header + ("startDate" to "2026-06-16"))
        assertEquals(3, doctor.query("orders", "sessionId" to header["sessionId"], select = "order { id }").size())
    }

    @Test
    fun `BR-099 親項目があるときは、親項目の費用だけを計算する`() = with(scene()) {
        val parent = test("架空の血算")
        val (white, red) = test("白血球", "parentTestId" to parent) to test("赤血球", "parentTestId" to parent)
        val free = test("請求しない検査", "isClaimable" to false)
        fun billed(vararg tests: Long, date: String) = order(*tests, header = confirmed + ("startDate" to date))["content"]["billedTests"].texts("name")
        assertEquals(listOf<String?>("架空の血算"), billed(parent, white, red, date = "2026-06-16"))
        assertEquals(listOf<String?>("架空の血算"), billed(white, red, free, date = "2026-06-17"))
        assertContains(refuse(parent, white).reasons.single(), "親項目に含まれる")
    }

    @Test
    fun `UC-038 項目がないとき、オーダーできない項目、終わった項目では、オーダーが出ない`() = with(scene()) {
        val hidden = test("子だけの項目", "isOrderable" to false)
        val ended = test("終わった項目", "validTo" to "2026-06-14")
        refuse()
        for (test in listOf(hidden, ended)) assertContains(refuse(test).reasons.single(), "オーダーできない")
        assertEquals(0, doctor.query("orders", "sessionId" to header["sessionId"], select = "order { id }").size())
    }

    @Test
    fun `UC-038 ほかの医療機関の検査は見えず、項目も患者も使えない`() = with(scene()) {
        val test = test("架空の血算")
        val order = order(test)["order"].recordId
        val other = clinic("別の架空病院")
        val stranger = other.doctor()
        assertEquals("NOT_FOUND", stranger.refusedQuery("order", "id" to order, select = "order { id }").code)
        assertEquals("NOT_FOUND", refuse(test, user = stranger).code)
        val own = mapOf("sessionId" to other.session(other.patient(), stranger))
        assertContains(refuse(test, header = own, user = stranger).reasons.single(), "オーダーできない")
    }
}
