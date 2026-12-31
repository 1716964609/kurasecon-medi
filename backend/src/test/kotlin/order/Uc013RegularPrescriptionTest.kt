package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertEquals
import tools.jackson.databind.JsonNode

class Uc013RegularPrescriptionTest : KuraseconTest() {
    private val select = "schedule { id } wardIds dates { id prescriptionDate deadlineAt isModified }"

    private fun Clinic.ward(name: String) =
        admin.mutate("registerWard", "input" to mapOf("name" to name, "wardType" to "一般", "isCommunityCare" to false), select = "id").recordId

    /** 権限は医師が付与する */
    private fun Clinic.pharmacist(): User = staff(occupation = "薬剤師").also {
        doctor("職員の招待").mutate("grantPermission", "staffId" to it.staffId, "permission" to "定期処方締切の設定", select = "permissions")
    }

    private fun rule(vararg wardIds: Long, cycle: Int = 7, from: String = "2026-06-15") = mapOf(
        "name" to "水曜の定期処方", "cycleDays" to cycle, "prescriptionWeekday" to "水", "deadlineDaysBefore" to 2, "deadlineTime" to "17:00",
        "appliedFrom" to from, "wardIds" to wardIds.toList(),
    )

    private fun User.register(rule: Map<String, Any?>) = mutate("registerRegularPrescriptionSchedule", "input" to rule, select = select)
    private fun User.next(ward: Long): JsonNode = query("nextRegularPrescriptionDate", "wardId" to ward, select = "prescriptionDate deadlineAt")
    private fun JsonNode.days(count: Int) = this["dates"].texts("prescriptionDate").take(count)

    @Test
    fun `UC-013 ルールに従って、以後の処方日と締切日時を展開する`() {
        val clinic = clinic()
        val plan = clinic.pharmacist().register(rule(clinic.ward("架空1病棟")))
        assertEquals(listOf<String?>("2026-06-17", "2026-06-24", "2026-07-01"), plan.days(3))
        assertEquals("2026-06-15T17:00+09:00", plan["dates"][0].text("deadlineAt"))
    }

    @Test
    fun `UC-013 締切を過ぎると、次の処方日が初期値になる`() {
        val clinic = clinic()
        val ward = clinic.ward("架空1病棟")
        val user = clinic.pharmacist()
        user.register(rule(ward))
        assertEquals("2026-06-17", user.next(ward).text("prescriptionDate"))
        at("2026-06-15T17:01")
        assertEquals("2026-06-24", user.next(ward).text("prescriptionDate"))
    }

    @Test
    fun `UC-013 特定の日を変更、追加、削除する`() {
        val clinic = clinic()
        val ward = clinic.ward("架空1病棟")
        val user = clinic.pharmacist()
        val plan = user.register(rule(ward))
        user.mutate("changeRegularPrescriptionDate", "id" to plan["dates"][0].recordId, "date" to "2026-06-18", select = "id")
        user.mutate("removeRegularPrescriptionDate", "id" to plan["dates"][1].recordId)
        user.mutate("addRegularPrescriptionDate", "scheduleId" to plan["schedule"].recordId, "date" to "2026-06-26", "deadlineAt" to "2026-06-25T12:00:00+09:00", select = "id")
        val dates = user.query("regularPrescriptionPlans", select = select)[0]
        assertEquals(listOf<String?>("2026-06-18", "2026-06-26", "2026-07-01"), dates.days(3))
        assertEquals("2026-06-16T17:00+09:00", dates["dates"][0].text("deadlineAt"), "締切もルールどおりに動く")
    }

    @Test
    fun `UC-013 A1 複数の病棟で同じルールを使う。一つの病棟に同時に適用できるのは 1 件だけ`() {
        val clinic = clinic()
        val (a, b) = clinic.ward("架空1病棟") to clinic.ward("架空2病棟")
        val user = clinic.pharmacist()
        user.register(rule(a, b))
        assertEquals(user.next(a), user.next(b))
        user.refused("registerRegularPrescriptionSchedule", "input" to rule(b), select = select)
        user.register(rule(b, cycle = 14, from = "2026-06-18"))
        assertEquals("2026-06-17", user.next(b).text("prescriptionDate"))
        at("2026-06-20T09:00")
        assertEquals("2026-06-24", user.next(b).text("prescriptionDate"))
        at("2026-06-23T09:00")
        assertEquals(listOf<String?>("2026-07-01", "2026-07-08"), listOf(user.next(a), user.next(b)).map { it.text("prescriptionDate") })
    }

    @Test
    fun `BR-022 周期は 7 日または 14 日だけとする`() {
        val clinic = clinic()
        val ward = clinic.ward("架空1病棟")
        val user = clinic.pharmacist()
        assertRule("BR-022", user.refused("registerRegularPrescriptionSchedule", "input" to rule(ward, cycle = 10), select = select))
        assertEquals(listOf<String?>("2026-06-17", "2026-07-01"), user.register(rule(ward, cycle = 14)).days(2))
    }

    @Test
    fun `BR-023 祝日に当たっても、自動では調整しない`() {
        val clinic = clinic()
        val plan = clinic.pharmacist().register(rule(clinic.ward("架空1病棟"), from = "2026-09-20"))
        assertEquals("2026-09-23", plan.days(1).single(), "2026-09-23 は秋分の日")
    }

    @Test
    fun `UC-013 権限のない職員は設定できず、ほかの医療機関のルールは見えない`() {
        val clinic = clinic()
        val ward = clinic.ward("架空1病棟")
        assertEquals("FORBIDDEN", clinic.admin.refused("registerRegularPrescriptionSchedule", "input" to rule(ward), select = select).code)
        clinic.pharmacist().register(rule(ward))
        val other = clinic("別の架空病院")
        assertEquals(0, other.admin.query("regularPrescriptionPlans", select = select).size())
        assertEquals("NOT_FOUND", other.pharmacist().refused("registerRegularPrescriptionSchedule", "input" to rule(ward), select = select).code)
    }
}
