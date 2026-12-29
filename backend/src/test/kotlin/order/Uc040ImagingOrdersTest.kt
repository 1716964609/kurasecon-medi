package com.sunlightjetrans.henrypoc.order

import com.sunlightjetrans.henrypoc.HenryTest
import com.sunlightjetrans.henrypoc.recordId
import com.sunlightjetrans.henrypoc.rows
import com.sunlightjetrans.henrypoc.text
import kotlin.test.Test
import kotlin.test.assertEquals

class Uc040ImagingOrdersTest : HenryTest() {
    private val select = "order { id status kind } content { ... on ImagingContent { detail { modality bodyPart laterality condition supplement } } }"
    private val chest = mapOf<String, Any?>("modality" to "一般撮影", "bodyPart" to "膝", "laterality" to "右", "condition" to "正面、側面", "supplement" to "架空の補足")
    private val requests = arrayOf("kinds" to listOf("照射"), "statuses" to listOf("未受諾"))

    @Test
    fun `UC-040 装置、部位、左右、条件、補足を入れて出すと、放射線科の依頼一覧に示される`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val saved = doctor.mutate("orderImaging", "header" to mapOf("sessionId" to clinic.session(clinic.patient(), doctor)), "input" to chest, select = select)
        assertEquals("未受諾" to "照射", saved["order"].let { it.text("status") to it.text("kind") })
        val shown = clinic.staff(occupation = "診療放射線技師").query("orderRequests", *requests, select = "request { $select }").rows.single()["request"]
        assertEquals(saved["order"].recordId, shown["order"].recordId)
        assertEquals(chest.values.toList(), chest.keys.map { shown["content"]["detail"].text(it) })
    }

    @Test
    fun `BR-101 装置が異なるときは、オーダーを 1 件ずつ分けて出す`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val header = mapOf("sessionId" to clinic.session(clinic.patient(), doctor))
        assertRule("BR-101", doctor.refused("orderImaging", "header" to header, "input" to chest + ("modality" to "一般撮影、CT"), select = select))
        for (modality in listOf("一般撮影", "CT")) doctor.mutate("orderImaging", "header" to header, "input" to chest + ("modality" to modality), select = select)
        assertEquals(2, doctor.query("orderRequests", *requests, select = "request { order { id } }").size())
    }

    @Test
    fun `UC-040 装置と部位がなければ、オーダーは出ない`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val header = mapOf("sessionId" to clinic.session(clinic.patient(), doctor))
        for (blank in listOf("modality", "bodyPart")) doctor.refused("orderImaging", "header" to header, "input" to chest + (blank to " "), select = select)
        assertEquals(0, doctor.query("orderRequests", *requests, select = "request { order { id } }").size())
    }

    @Test
    fun `UC-040 ほかの医療機関の照射は見えず、患者も使えない`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val header = mapOf("sessionId" to clinic.session(clinic.patient(), doctor))
        val order = doctor.mutate("orderImaging", "header" to header, "input" to chest, select = select)["order"].recordId
        val stranger = clinic("別の架空病院").doctor()
        assertEquals("NOT_FOUND", stranger.refusedQuery("order", "id" to order, select = "order { id }").code)
        assertEquals("NOT_FOUND", stranger.refused("orderImaging", "header" to header, "input" to chest, select = select).code)
        assertEquals(0, stranger.query("orderRequests", *requests, select = "request { order { id } }").size())
    }
}
