package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.common.institutionTransaction
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import org.jetbrains.exposed.v1.core.eq
import tools.jackson.databind.JsonNode

class Uc040ImagingOrdersTest : KuraseconTest() {
    private val fields = listOf("modality", "bodyPart", "laterality", "directions", "imageCount", "condition", "contrastMethod", "contrastQuantity", "supplement")
    private val select = "order { id status kind } content { ... on ImagingContent { detail { ${fields.joinToString(" ")} } contrastMedicine { name } } }"
    private val requests = arrayOf("kinds" to listOf("照射"), "statuses" to listOf("未受諾"))

    private inner class Scene(val clinic: Clinic, val doctor: User) {
        val header = mapOf<String, Any?>("sessionId" to clinic.session(clinic.patient(), doctor))
        val contrast: Long by lazy {
            Masters.register(clinic.admin, "2026-06-01", "medicines" to listOf(Masters.medicine("1", "架空の造影剤", form = "注射")))
            clinic.medicine("1", "架空の造影剤", form = "注射", unit = "mL")
        }
        fun input(part: String, device: String, vararg more: Pair<String, Any?>) = clinic.imagingInput(part, device, *more)
        fun order(input: Map<String, Any?>): JsonNode = doctor.mutate("orderImaging", "header" to header, "input" to input, select = select)
        fun refuse(input: Map<String, Any?>, user: User = doctor) = user.refused("orderImaging", "header" to header, "input" to input, select = select)
        fun JsonNode.detail(name: String) = this["content"]["detail"].text(name)
    }

    private fun scene() = clinic().let { Scene(it, it.doctor()) }

    @Test
    fun `UC-040 装置、部位、左右、方向、枚数、条件、補足を入れて出すと、放射線科の依頼一覧に示される`(): Unit = with(scene()) {
        val knee = input("膝関節", XRAY, "laterality" to "右", "directions" to listOf("正面", "側面"), "imageCount" to 3, "condition" to "立位", "supplement" to "架空の補足")
        val saved = order(knee)
        assertEquals("未受諾" to "照射", saved["order"].let { it.text("status") to it.text("kind") })
        val shown = clinic.staff(occupation = "診療放射線技師").query("orderRequests", *requests, select = "request { $select }").rows.single()["request"]
        assertEquals(saved["order"].recordId, shown["order"].recordId)
        assertEquals(listOf(XRAY, "膝関節", "右", "正面、側面", "3", "立位", null, null, "架空の補足"), fields.map { shown.detail(it) })
    }

    @Test
    fun `BR-101 装置が異なるときは、オーダーを 1 件ずつ分けて出す`(): Unit = with(scene()) {
        val both = input("胸部", CT) + ("imagingDeviceId" to listOf(clinic.imagingDevice(CT), clinic.imagingDevice(XRAY)))
        assertEquals("SCHEMA", refuse(both).code, "一つのオーダーに、装置は一つだけ")
        order(input("胸部", XRAY, "imageCount" to 1))
        order(input("胸部", CT))
        assertEquals(2, doctor.query("orderRequests", *requests, select = "request { order { id } }").size())
    }

    @Test
    fun `BR-257 エックス線では枚数が必要で、方向を選ぶと方向の数を初期値にする`(): Unit = with(scene()) {
        assertEquals("2", order(input("胸部", XRAY, "directions" to listOf("正面", "側面"))).detail("imageCount"))
        assertRule("BR-257", refuse(input("胸部", XRAY)))
        for (count in listOf(0, 100)) assertRule("BR-257", refuse(input("胸部", XRAY, "imageCount" to count)))
        for (device in listOf(CT, "架空の MRI 装置", "架空の透視装置")) {
            assertRule("BR-257", refuse(input("胸部", device, "imageCount" to 1)))
            assertEquals(null, order(input("胸部", device, "directions" to listOf("正面"))).detail("imageCount"))
        }
        assertContains(refuse(input("胸部", XRAY, "directions" to listOf("架空の方向"))).reasons.single(), "架空の方向")
    }

    @Test
    fun `BR-257 左右がある部位では、右、左、両側のどれかを選ぶ`(): Unit = with(scene()) {
        assertRule("BR-257", refuse(input("膝関節", XRAY, "imageCount" to 2)))
        for (side in listOf("右", "左", "両側")) assertEquals(side, order(input("膝関節", XRAY, "imageCount" to 2, "laterality" to side)).detail("laterality"))
        assertRule("BR-257", refuse(input("胸部", XRAY, "imageCount" to 2, "laterality" to "右")))
    }

    @Test
    fun `BR-258 造影剤使用撮影では、造影の方法、造影剤、量が必要である`(): Unit = with(scene()) {
        val full = input("腹部", CONTRAST, "imageCount" to 2, "contrastMethod" to "点滴注射", "contrastMedicineId" to contrast, "contrastQuantity" to "50.5")
        for (missing in listOf("contrastMethod", "contrastMedicineId", "contrastQuantity")) assertRule("BR-258", refuse(full - missing))
        assertRule("BR-258", refuse(full + ("contrastQuantity" to "0")))
        val saved = order(full)
        assertEquals("点滴注射" to "架空の造影剤", saved.detail("contrastMethod") to saved["content"]["contrastMedicine"].text("name"))
        assertRule("BR-258", refuse(full + ("imagingDeviceId" to clinic.imagingDevice(XRAY))))
    }

    @Test
    fun `BR-258 CT と MRI は、造影ありなら造影剤と量が必要で、造影の方法は尋ねない`(): Unit = with(scene()) {
        val contrasted = arrayOf<Pair<String, Any?>>("contrastMedicineId" to contrast, "contrastQuantity" to "100")
        for (device in listOf(CT, "架空の MRI 装置")) {
            order(input("腹部", device))
            order(input("腹部", device, *contrasted))
            for (one in contrasted) assertRule("BR-258", refuse(input("腹部", device, one)))
            assertRule("BR-258", refuse(input("腹部", device, *contrasted, "contrastMethod" to "点滴注射")))
        }
    }

    @Test
    fun `UC-040 A1 足りない項目をまとめて示し、オーダーは出ない`(): Unit = with(scene()) {
        val refusal = refuse(input("膝関節", CONTRAST))
        for (part in listOf("枚数", "右、左、両側", "造影の方法", "造影剤を選んで", "造影剤の量")) assertContains(refusal.reasons.joinToString(), part)
        assertEquals(0, doctor.query("orderRequests", *requests, select = "request { order { id } }").size())
    }

    @Test
    fun `UC-040 使用を終えた装置と、ほかの撮影の方法だけの部位は選べない`(): Unit = with(scene()) {
        clinic.admin.mutate("registerImagingOption", "input" to mapOf("kind" to "部位", "method" to "乳房撮影", "name" to "架空の乳房", "diagnosisClass" to "その他"), select = "id")
        assertContains(refuse(input("架空の乳房", CT)).reasons.single(), "架空の乳房")
        val old = input("胸部", CT)
        clinic.admin.mutate("endImagingDevice", "id" to clinic.imagingDevice(CT), "lastDay" to "2026-06-14", select = "id")
        assertContains(refuse(old).reasons.single(), CT)
    }

    @Test
    fun `UC-040 一覧から選ぶ前の古いオーダーは、そのまま見え、複製はできない`(): Unit = with(scene()) {
        val order = order(input("胸部", CT))["order"].recordId
        // V62 より前のオーダーと同じ形にする
        institutionTransaction(clinic.id) {
            val detail = ImagingOrderDetailTable.list { ImagingOrderDetailTable.orderId eq order }.single()
            ImagingOrderDetailTable.save(detail.copy(modality = "昔の装置", bodyPart = "昔の部位", imagingDeviceId = null, bodyPartOptionId = null))
        }
        assertEquals("昔の装置" to "昔の部位", doctor.query("order", "id" to order, select = select).let { it.detail("modality") to it.detail("bodyPart") })
        assertContains(doctor.refused("copyOrder", "orderId" to order, "header" to header, select = "order { id }").reasons.single(), "一覧から選ぶ前")
    }

    @Test
    fun `UC-040 ほかの医療機関の照射は見えず、患者も装置も使えない`(): Unit = with(scene()) {
        val chest = input("胸部", CT)
        val order = order(chest)["order"].recordId
        val other = clinic("別の架空病院")
        val stranger = other.doctor()
        assertEquals("NOT_FOUND", stranger.refusedQuery("order", "id" to order, select = "order { id }").code)
        assertEquals("NOT_FOUND", refuse(chest, stranger).code)
        val own = mapOf("sessionId" to other.session(other.patient(), stranger))
        assertEquals("NOT_FOUND", stranger.refused("orderImaging", "header" to own, "input" to chest, select = select).code)
        assertEquals(0, stranger.query("orderRequests", *requests, select = "request { order { id } }").size())
    }

    private companion object {
        const val XRAY = "架空の一般撮影装置"
        const val CONTRAST = "架空の造影撮影装置"
        const val CT = "架空の CT 装置"
    }
}
