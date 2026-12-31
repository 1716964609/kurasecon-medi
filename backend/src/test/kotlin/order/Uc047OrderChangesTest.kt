package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.medicine
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import tools.jackson.databind.JsonNode

/** 薬は、すべて架空のもの */
class Uc047OrderChangesTest : KuraseconTest() {
    private val select = "order { id status startDate endDate previousOrderId }"

    private inner class Scene(val clinic: Clinic, val doctor: User) {
        val nurse = clinic.staff(occupation = "看護師")
        val stay = clinic.admit(clinic.patient(), doctor)
        val injected = clinic.medicine("1", "架空の注射薬", form = "注射", unit = "mL")
        val tablet = clinic.medicine("2", "架空錠")
        fun header(vararg more: Pair<String, Any?>) = mapOf<String, Any?>("hospitalizationId" to stay, "doctorId" to doctor.staffId) + more
        fun rp(dose: Int = 100, vararg more: Pair<String, Any?>) = mapOf(
            "injectionTechnique" to "点滴", "timings" to listOf(mapOf("scheduledTime" to "09:00")), "items" to listOf(mapOf("facilityMedicineId" to injected, "dose" to "$dose", "isWardStock" to true)),
        ) + more
        fun injection(vararg rps: Map<String, Any?>, days: Int = 5) = mapOf<String, Any?>("days" to days, "rps" to rps.toList())
        fun inject(vararg rps: Map<String, Any?> = arrayOf(rp()), user: User = doctor, days: Int = 5, header: Map<String, Any?> = header("acceptsWarnings" to true)): Long =
            user.mutate("orderInjection", "header" to header, "input" to injection(*rps, days = days), select = select)["order"].recordId
        fun imaging(user: User = doctor, vararg more: Pair<String, Any?>): Long =
            user.mutate("orderImaging", "header" to header(*more), "input" to clinic.imagingInput(), select = select)["order"].recordId
        /** 看護師が、配置薬を使って実施済みとして作ったオーダー */
        fun performed(): Long {
            val done = mapOf("administration" to mapOf("comment" to "架空の急変対応"))
            return nurse.mutate("orderInjection", "header" to header(), "input" to injection(rp(), days = 1) + done, select = select)["order"].recordId
        }
        fun order(id: Long): JsonNode = nurse.query("order", "id" to id, select = select)["order"]
        fun history(id: Long) = nurse.query("orderHistory", "orderId" to id, select = "status reason changes").rows
        fun tasks() = nurse.query("scheduledTasks", "from" to "2026-06-15", "to" to "2026-07-31", "hospitalizationId" to stay, select = "task { scheduledDate } order { id } rp { rp { rpNumber } }").rows
        fun cancel(id: Long, user: User = doctor) = user.mutate("cancelOrder", "id" to id, "reason" to "架空の理由", select = select)["order"].text("status")
        fun stop(id: Long, from: String, vararg more: Pair<String, Any?>, user: User = doctor) = user.mutate("discontinueOrder", "id" to id, "from" to from, *more, select = select)["order"]
        fun refuseStop(id: Long, from: String, vararg more: Pair<String, Any?>) = doctor.refused("discontinueOrder", "id" to id, "from" to from, *more, select = select)
    }

    private fun scene(): Scene = clinic().let {
        Masters.register(it.admin, "2026-06-01", "medicines" to listOf(medicine("1", form = "注射"), medicine("2")))
        Scene(it, it.doctor())
    }

    @Test
    fun `BR-121 UC-047 注射の Rp を編集すると、新しい番号のオーダーになり、変更前との差分が依頼一覧に示される`(): Unit = with(scene()) {
        val old = inject()
        val new = nurse.mutate("changeInjection", "id" to old, "change" to emptyMap<String, Any?>(), "input" to injection(rp(200)), select = select)["order"]
        assertNotEquals(old, new.recordId)
        assertEquals(listOf<String?>("$old", "未承認", "2026-06-15"), listOf("previousOrderId", "status", "startDate").map(new::text))
        assertEquals("取消済", order(old).text("status"))
        val shown = doctor.query("orderRequests", select = "request { order { id } } previous { order { id } } changes").rows.single()
        assertEquals(new.recordId to old, shown["request"]["order"].recordId to shown["previous"]["order"].recordId)
        assertEquals("削除：Rp 1 の架空の注射薬　100mL\n追加：Rp 1 の架空の注射薬　200mL", shown.text("changes"))
        assertEquals(setOf(new.recordId), tasks().map { it["order"].recordId }.toSet(), "古いオーダーの投与は示さない")
    }

    @Test
    fun `UC-047 照射、検査、食事などは、同じ番号のまま内容が変わり、処理待ちに戻る`(): Unit = with(scene()) {
        val order = imaging()
        nurse.mutate("acceptOrders", "ids" to listOf(order), select = select)
        val changed = doctor.mutate("changeImaging", "id" to order, "change" to mapOf("startDate" to "2026-06-18"), "input" to clinic.imagingInput("腹部"), select = select)["order"]
        assertEquals(listOf<String?>("$order", "未受諾", "2026-06-18"), listOf("id", "status", "startDate").map(changed::text))
        val differences = history(order).last().text("changes")!!
        for (line in listOf("削除：開始日：2026-06-15", "追加：開始日：2026-06-18", "追加：照射：架空の CT 装置　腹部")) assertContains(differences, line)
        val test = clinic.admin.mutate("registerLabTest", "input" to mapOf("name" to "架空の検査"), select = "id").recordId
        val items = mapOf("items" to listOf(mapOf("labTestId" to test, "isUrgent" to true)))
        val lab = doctor.mutate("orderLabTests", "header" to header(), "input" to mapOf("items" to listOf(mapOf("labTestId" to test))), select = select)["order"].recordId
        doctor.mutate("changeLabTests", "id" to lab, "change" to emptyMap<String, Any?>(), "input" to items, select = select)
        val meal = doctor.mutate("orderMeal", "header" to header(), "input" to clinic.mealInput(), select = select)["order"].recordId
        doctor.mutate("changeMeal", "id" to meal, "change" to emptyMap<String, Any?>(), "input" to clinic.mealInput("startTiming" to "昼", "stapleItemId" to clinic.mealItem("主食", "全粥")), select = select)
        assertContains(history(meal).last().text("changes")!!, "全粥")
    }

    @Test
    fun `BR-118 BR-119 UC-047 A2 実施記録が 1 件でもあれば、編集も取消もできない`(): Unit = with(scene()) {
        val order = performed()
        assertRule("BR-118", doctor.refused("changeInjection", "id" to order, "change" to emptyMap<String, Any?>(), "input" to injection(rp(200)), select = select))
        for (user in listOf(doctor, nurse)) assertRule("BR-119", user.refused("cancelOrder", "id" to order, "reason" to "架空の理由", select = select))
        assertEquals("未承認", order(order).text("status"), "元のオーダーが残る")
    }

    @Test
    fun `BR-117 BR-120 中止は、今日以降のある日から後の投与だけを止める`(): Unit = with(scene()) {
        val order = inject()
        at("2026-06-16T10:00")
        assertRule("BR-120", refuseStop(order, "2026-06-15"))
        assertRule("BR-120", refuseStop(order, "2026-06-20"))
        val stopped = stop(order, "2026-06-18", "reason" to "架空の理由")
        assertEquals("未受諾" to "2026-06-17", stopped.text("status") to stopped.text("endDate"))
        assertEquals(listOf<String?>("2026-06-15", "2026-06-16", "2026-06-17"), tasks().map { it["task"].text("scheduledDate") })
        assertContains(history(order).last().text("reason")!!, "架空の理由")
    }

    @Test
    fun `UC-047 A3 一つの Rp だけを中止できる`(): Unit = with(scene()) {
        val order = inject(rp(), rp(50), days = 3)
        val stopped = stop(order, "2026-06-16", "rpNumber" to 2, user = nurse)
        assertEquals("未承認" to "2026-06-17", stopped.text("status") to stopped.text("endDate"))
        assertEquals(listOf(3, 1), listOf("1", "2").map { number -> tasks().count { it["rp"]["rp"].text("rpNumber") == number } })
        assertContains(refuseStop(order, "2026-06-16", "rpNumber" to 3).reasons.single(), "Rp 3")
    }

    @Test
    fun `BR-120 UC-047 A3 開始日から止めた Rp は、終了日の計算に入れない`(): Unit = with(scene()) {
        val regular = mapOf("dosageForm" to "内用", "usageNote" to "毎食後", "days" to 7, "items" to listOf(mapOf("facilityMedicineId" to tablet, "dose" to "3")))
        val asNeeded = mapOf("dosageForm" to "内用", "usageNote" to "痛いとき", "isAsNeeded" to true, "repeatCount" to 5, "items" to listOf(mapOf("facilityMedicineId" to tablet, "dose" to "1")))
        fun prescribe(vararg rps: Map<String, Any?>) =
            doctor.mutate("orderPrescription", "header" to header(), "input" to mapOf("dispensing" to "院内", "rps" to rps.toList()), select = select)["order"].recordId

        val mixed = prescribe(regular, asNeeded)
        assertEquals("2026-06-21", order(mixed).text("endDate"))
        assertEquals("2026-06-15" to null, stop(mixed, "2026-06-15", "rpNumber" to 1).let { it.text("startDate") to it.text("endDate") }, "残りは、日数のない頓用だけである")
        assertContains(refuseStop(mixed, "2026-06-15", "rpNumber" to 2).reasons.single(), "取消")
        assertEquals("2026-06-17", stop(mixed, "2026-06-18", "rpNumber" to 2).text("endDate"))

        val two = prescribe(regular, regular + ("days" to 3))
        assertEquals("2026-06-17", stop(two, "2026-06-15", "rpNumber" to 1).text("endDate"), "残りの Rp の最後の日になる")
        assertContains(refuseStop(two, "2026-06-15", "rpNumber" to 2).reasons.single(), "取消")
    }

    @Test
    fun `UC-047 食事の中止は前の日の夕食で終わり、期間のないオーダーは取消を使う`(): Unit = with(scene()) {
        val meal = doctor.mutate("orderMeal", "header" to header(), "input" to clinic.mealInput(), select = select)["order"].recordId
        stop(meal, "2026-06-20")
        val detail = nurse.query("order", "id" to meal, select = "order { endDate } content { ... on MealContent { detail { endTiming } } }")
        assertEquals("2026-06-19" to "夕", detail["order"].text("endDate") to detail["content"]["detail"].text("endTiming"))
        assertContains(refuseStop(imaging(), "2026-06-16").reasons.single(), "取消")
        assertContains(refuseStop(inject(), "2026-06-15").reasons.single(), "取消")
    }

    @Test
    fun `UC-047 A4 職員が取り消すと「取消未承認」になり、医師が承認すると「取消済」になる`(): Unit = with(scene()) {
        val order = inject()
        nurse.refused("cancelOrder", "id" to order, "reason" to " ", select = select)
        assertEquals("取消未承認", cancel(order, nurse))
        assertEquals(listOf(order), doctor.query("orderRequests", select = "request { order { id } }").rows.map { it["request"]["order"].recordId })
        assertEquals("取消済", doctor.mutate("approveOrders", "ids" to listOf(order), select = select)[0]["order"].text("status"))
        assertEquals(0, tasks().size)
        assertEquals("架空の理由", history(order)[1].text("reason"))
    }

    @Test
    fun `UC-047 A6 医師が取り消すとすぐに「取消済」になり、実施する職員が確認すると「取消確認済」になる`(): Unit = with(scene()) {
        val order = inject()
        assertEquals("取消済", cancel(order))
        fun unconfirmed() = nurse.query("orderRequests", "statuses" to listOf("取消済"), select = "request { order { id } }").rows.map { it["request"]["order"].recordId }
        assertEquals(listOf(order), unconfirmed())
        doctor.refused("confirmOrderCancellation", "id" to order, select = select)
        assertEquals("取消確認済", nurse.mutate("confirmOrderCancellation", "id" to order, select = select)["order"].text("status"))
        assertEquals(emptyList(), unconfirmed())
        assertRule("BR-115", doctor.refused("cancelOrder", "id" to order, "reason" to "架空の理由", select = select))
    }

    @Test
    fun `UC-047 A1 日付未定のオーダーの日付を決めると、「準備中」から「有効」になる`(): Unit = with(scene()) {
        val order = imaging(more = arrayOf("isDateUndecided" to true))
        assertEquals("準備中", order(order).text("status"))
        nurse.refused("decideOrderDate", "id" to order, "date" to "2026-06-20", select = select)
        doctor.refused("decideOrderDate", "id" to order, "date" to "2026-06-14", select = select)
        val decided = doctor.mutate("decideOrderDate", "id" to order, "date" to "2026-06-20", select = select)["order"]
        assertEquals("有効" to "2026-06-20", decided.text("status") to decided.text("startDate"))
        val injection = inject(days = 2, header = header("isDateUndecided" to true))
        assertEquals(0, tasks().size)
        assertEquals("2026-06-21", doctor.mutate("decideOrderDate", "id" to injection, "date" to "2026-06-20", select = select)["order"].text("endDate"))
        assertEquals(listOf<String?>("2026-06-20", "2026-06-21"), tasks().map { it["task"].text("scheduledDate") })
    }

    @Test
    fun `BR-095 発行した処方を変更すると登録し直し、取り消すと登録も取り消される`(): Unit = with(scene()) {
        val session = clinic.session(clinic.patient(), doctor)
        fun prescription(days: Int) = mapOf(
            "dispensing" to "院外", "rps" to listOf(mapOf("dosageForm" to "内用", "usageNote" to "毎食後", "days" to days, "items" to listOf(mapOf("facilityMedicineId" to tablet, "dose" to "3")))),
        )
        doctor.mutate("authenticateWithHpki", "pin" to "0000")
        val old = doctor.mutate("orderPrescription", "header" to mapOf("sessionId" to session), "input" to prescription(7), select = select)["order"].recordId
        doctor.mutate("issuePrescription", "orderId" to old, "issueType" to "電子", select = "notice")
        fun issues(id: Long) = doctor.query("prescriptionIssues", "orderId" to id, select = "issueType status").rows.map { it.text("issueType") to it.text("status") }
        val new = doctor.mutate("changePrescription", "id" to old, "change" to emptyMap<String, Any?>(), "input" to prescription(14), select = select)["order"].recordId
        assertEquals(listOf<Pair<String?, String?>>("電子" to "再登録により無効") to listOf<Pair<String?, String?>>("電子" to "登録済"), issues(old) to issues(new))
        cancel(new)
        assertEquals(listOf<Pair<String?, String?>>("電子" to "取消済"), issues(new))
    }

    @Test
    fun `UC-047 ほかの医療機関のオーダーは、変更も中止も取消もできない`(): Unit = with(scene()) {
        val order = inject()
        val other = clinic("別の架空病院")
        val stranger = other.doctor()
        val refusals = listOf(
            stranger.refused("changeInjection", "id" to order, "change" to emptyMap<String, Any?>(), "input" to injection(rp()), select = select),
            stranger.refused("discontinueOrder", "id" to order, "from" to "2026-06-16", select = select),
            stranger.refused("cancelOrder", "id" to order, "reason" to "架空の理由", select = select),
            stranger.refused("decideOrderDate", "id" to order, "date" to "2026-06-16", select = select),
            other.staff().refused("confirmOrderCancellation", "id" to order, select = select),
        )
        assertEquals(setOf("NOT_FOUND"), refusals.map { it.code }.toSet())
    }
}
