package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.procedure
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class Uc051DepartmentReceptionsTest : KuraseconTest() {
    private val select = "patient { patientNumber } wardName order { order { id status } content { ... on ImagingContent { detail { bodyPart } } } } reception { status receivedAt performedAt } receivedByName performedByName"

    private inner class Scene {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val technician = clinic.staff(occupation = "診療放射線技師")
        val stay = clinic.admit(clinic.patient(), doctor)
        fun accept(order: Long) = order.also { technician.mutate("acceptOrders", "ids" to listOf(it), select = "order { id }") }
        fun imaging(vararg header: Pair<String, Any?>) = doctor.mutate(
            "orderImaging", "header" to mapOf("hospitalizationId" to stay) + header, "input" to clinic.imagingInput(), select = "order { id }",
        )["order"].recordId
        fun act(name: String, order: Long, vararg more: Pair<String, Any?>) = technician.mutate(name, "orderId" to order, *more, select = select)
        fun refuse(name: String, order: Long, vararg more: Pair<String, Any?>, user: User = technician) = user.refused(name, "orderId" to order, *more, select = select)
        fun list(department: String = "放射", vararg more: Pair<String, Any?>, user: User = technician) = user.query("departmentOrders", "department" to department, *more, select = select).rows
        fun ids(department: String, vararg more: Pair<String, Any?>) = list(department, *more).map { it["order"]["order"].recordId }
    }

    @Test
    fun `UC-051 依頼一覧から患者を受け付け、撮影の後に実施済みにすると、人と日時が残る`(): Unit = with(Scene()) {
        val order = accept(imaging())
        val waiting = list().single()
        assertEquals(listOf("P1", "架空病棟", "胸部"), listOf(waiting["patient"].text("patientNumber"), waiting.text("wardName"), waiting["order"]["content"]["detail"].text("bodyPart")))
        assertEquals(true, waiting["reception"].isNull)
        at("2026-06-15T10:00")
        assertEquals("受付済", act("receiveAtDepartment", order)["reception"].text("status"))
        assertContains(refuse("receiveAtDepartment", order).reasons.single(), "すでに")
        at("2026-06-15T10:20")
        val done = act("performAtDepartment", order)
        assertEquals(listOf<String?>("実施済", "2026-06-15T10:00+09:00", "2026-06-15T10:20+09:00"), listOf("status", "receivedAt", "performedAt").map(done["reception"]::text))
        assertEquals(listOf<String?>("架空 職員2", "架空 職員2"), listOf("receivedByName", "performedByName").map(done::text))
        refuse("performAtDepartment", order)
    }

    @Test
    fun `BR-130 受付を登録しなければ、実施を記録できない`(): Unit = with(Scene()) {
        val order = accept(imaging())
        assertRule("BR-130", refuse("performAtDepartment", order))
        act("receiveAtDepartment", order)
        act("cancelDepartmentReception", order)
        assertRule("BR-130", refuse("performAtDepartment", order))
    }

    @Test
    fun `BR-534 後から記録するときは、実際に行った日時を入れられ、いまより後と、オーダーの開始日より前は断る`(): Unit = with(Scene()) {
        val order = accept(imaging())
        at("2026-06-16T10:00")
        act("receiveAtDepartment", order)
        fun perform(at: String) = arrayOf<Pair<String, Any?>>("orderId" to order, "performedAt" to at)
        for (wrong in listOf("2026-06-16T10:01:00+09:00", "2026-06-14T23:59:00+09:00")) assertRule("BR-534", technician.refused("performAtDepartment", *perform(wrong), select = "wardName"))
        val done = technician.mutate("performAtDepartment", *perform("2026-06-15T10:20:00+09:00"), select = "reception { status performedAt }")["reception"]
        assertEquals(listOf<String?>("実施済", "2026-06-15T10:20+09:00"), listOf("status", "performedAt").map(done::text))
    }

    @Test
    fun `BR-131 検体検査、生体検査、照射は、どれも同じ状態で管理する`(): Unit = with(Scene()) {
        Masters.register(clinic.admin, "2026-06-01", "procedures" to listOf(procedure("1")))
        val test = clinic.admin.mutate("registerLabTest", "input" to mapOf("name" to "架空の検査"), select = "id").recordId
        val header = mapOf("hospitalizationId" to stay)
        val lab = doctor.mutate("orderLabTests", "header" to header, "input" to mapOf("items" to listOf(mapOf("labTestId" to test))), select = "order { id }")["order"].recordId
        val physiological = doctor.mutate("orderPhysiologicalTests", "header" to header, "input" to mapOf("items" to listOf(mapOf("procedureCode" to "1"))), select = "order { id }")["order"].recordId
        val image = imaging()
        assertEquals(listOf(lab, physiological) to listOf(image), ids("検査") to ids("放射"))
        for (order in listOf(lab, physiological, image)) {
            accept(order)
            assertEquals("受付済", act("receiveAtDepartment", order)["reception"].text("status"))
            assertEquals("実施済", act("performAtDepartment", order)["reception"].text("status"))
        }
        val meal = doctor.mutate("orderMeal", "header" to header, "input" to clinic.mealInput(), select = "order { id }")["order"].recordId
        assertContains(refuse("receiveAtDepartment", accept(meal)).reasons.single(), "検体検査、生体検査、照射だけ")
    }

    @Test
    fun `UC-051 A1 来ていない患者は、受付のないまま、その日の一覧に残る`(): Unit = with(Scene()) {
        val today = accept(imaging())
        val tomorrow = accept(imaging("startDate" to "2026-06-16"))
        imaging("isDateUndecided" to true)
        assertEquals(listOf(today), ids("放射"))
        assertEquals(listOf(tomorrow), ids("放射", "date" to "2026-06-16"))
        assertEquals(emptyList(), ids("放射", "patientId" to clinic.patient()))
    }

    @Test
    fun `UC-051 有効でないオーダーは受け付けられない`(): Unit = with(Scene()) {
        val order = imaging()
        assertContains(refuse("receiveAtDepartment", order).reasons.single(), "未受諾")
        doctor.mutate("cancelOrder", "id" to order, "reason" to "架空の理由", select = "order { id }")
        assertContains(refuse("receiveAtDepartment", order).reasons.single(), "取消済")
        assertEquals(emptyList(), ids("放射"))
    }

    @Test
    fun `UC-051 A2 間違えた受付を取り消すと、受付のない状態に戻り、受け付け直せる`(): Unit = with(Scene()) {
        val order = accept(imaging())
        refuse("cancelDepartmentReception", order)
        act("receiveAtDepartment", order)
        assertEquals(true, act("cancelDepartmentReception", order)["reception"].isNull)
        assertEquals("受付済", act("receiveAtDepartment", order)["reception"].text("status"))
    }

    @Test
    fun `BR-119 BR-129 部門で実施したオーダーは、理由を書いて実施を取り消すまで、編集も取消もできない`(): Unit = with(Scene()) {
        val order = accept(imaging())
        act("receiveAtDepartment", order)
        act("performAtDepartment", order)
        val cancel = arrayOf("id" to order, "reason" to "架空の理由")
        assertRule("BR-119", doctor.refused("cancelOrder", *cancel, select = "order { id }"))
        assertRule("BR-118", refuse("requestOrderRevision", order, "reason" to "架空の理由"))
        assertRule("BR-129", refuse("cancelDepartmentReception", order))
        act("cancelDepartmentReception", order, "reason" to "架空の撮り直し")
        val history = clinic.admin.query("orderHistory", "orderId" to order, select = "reason changedBy").rows.last()
        assertEquals(listOf<String?>("部門の実施を取消：架空の撮り直し", "架空 職員2"), listOf("reason", "changedBy").map(history::text))
        doctor.mutate("cancelOrder", *cancel, select = "order { id }")
    }

    @Test
    fun `UC-051 A3 内容が違うときは医師に修正を頼み、直って受諾されるまで実施できない`(): Unit = with(Scene()) {
        val order = accept(imaging())
        act("receiveAtDepartment", order)
        refuse("requestOrderRevision", order, "reason" to " ")
        act("requestOrderRevision", order, "reason" to "腹部の撮影に見える")
        assertEquals(listOf(order), doctor.query("orderRequests", select = "request { order { id } }").rows.map { it["request"]["order"].recordId })
        assertContains(refuse("performAtDepartment", order).reasons.single(), "未承認")
        doctor.mutate("changeImaging", "id" to order, "change" to emptyMap<String, Any?>(), "input" to clinic.imagingInput("腹部"), select = "order { id }")
        accept(order)
        val done = act("performAtDepartment", order)
        assertEquals("腹部" to "実施済", done["order"]["content"]["detail"].text("bodyPart") to done["reception"].text("status"))
    }

    @Test
    fun `UC-051 ほかの医療機関の依頼は、見ることも受け付けることもできない`(): Unit = with(Scene()) {
        val order = accept(imaging())
        val stranger = clinic("別の架空病院").staff()
        assertEquals(emptyList(), list(user = stranger))
        for (name in listOf("receiveAtDepartment", "performAtDepartment", "cancelDepartmentReception")) assertEquals("NOT_FOUND", refuse(name, order, user = stranger).code)
    }
}
