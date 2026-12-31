package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

/** 点数と金額は、すべて架空のもの */
class Uc058PatientAccountingsTest : KuraseconTest() {
    private val select = "accountings { session { id scheduledAt } accounting { id status } state totalPoints patientAmount redProblems invoice { amount } } hasMore"

    private fun User.accountings(patient: Long, vararg more: Pair<String, Any?>): JsonNode = query("patientAccountings", "patientId" to patient, *more, select = select)
    private fun JsonNode.sessions() = this["accountings"].rows.map { it["session"].recordId }

    @Test
    fun `BR-282 患者 1 人の外来会計を、月をまたいで新しい順にまとめて返し、金額は会計の画面と同じになる`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient().also { clinic.insurance(it) }
        at("2026-07-10T09:00")
        val first = visit(patient, "2026-06-15T10:00:00+09:00").also { finish(it) }
        val second = visit(patient, "2026-06-20T10:00:00+09:00")
        prescribe(second, rp(1, 2))
        finish(second)
        val third = visit(patient, "2026-07-03T10:00:00+09:00").also { finish(it) }
        val waiting = visit(patient, "2026-07-10T10:00:00+09:00")
        val service = clerk.mutate("registerNonInsuredService", "input" to mapOf("name" to "架空の文書料", "priceWithTax" to "1100", "taxRate" to 10), select = "id").recordId
        val added = accounting(third)["accounting"].recordId
        act("addCalculationUnit", "sessionAccountingId" to added, "input" to mapOf("items" to listOf(mapOf("nonInsuredServiceId" to service))))
        clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to accounting(first)["accounting"].recordId, select = "difference")

        val list = clerk.accountings(patient)
        assertEquals(listOf(waiting, third, second, first), list.sessions())
        assertEquals(listOf(null, "未確定", "未確定", "未収"), list["accountings"].rows.map { it.text("state") })
        assertTrue(list["accountings"][0].let { it["accounting"].isNull && it["totalPoints"].isNull && it["patientAmount"].isNull })
        for (row in list["accountings"].rows.drop(1)) {
            val view = clerk.query("sessionAccounting", "sessionId" to row["session"].recordId, select = "totalPoints patientAmount problems { severity }")
            assertEquals(view.text("totalPoints") to view.text("patientAmount"), row.text("totalPoints") to row.text("patientAmount"))
            assertEquals(view["problems"].rows.count { it.text("severity")!!.startsWith("赤") }.toString(), row.text("redProblems"))
        }
        assertEquals(listOf(true, true, false), list["accountings"].rows.drop(1).map { it["invoice"].isNull })
    }

    @Test
    fun `BR-282 月の上限額と、ほかの医療機関に払った公費の額は、受診した日までの分だけを使う`(): Unit = with(OutpatientScene(this)) {
        at("2026-07-10T09:00")
        val patient = clinic.patient().also { clinic.insurance(it) }
        clerk.mutate("updateCopaymentLimits", "effectiveFrom" to "2026-04-01", "rows" to listOf(mapOf("ageGroup" to "70歳未満", "incomeCategory" to "区分ウ", "baseAmount" to "80000", "outpatientAmount" to "500")), select = "id")
        clerk.mutate("saveCeilingAmount", "patientId" to patient, "input" to mapOf("incomeCategory" to "区分ウ", "validFrom" to "2026-04-01"), select = "id")
        val sessions = listOf("2026-06-15", "2026-06-16", "2026-07-03").map { day -> visit(patient, "${day}T10:00:00+09:00").also { finish(it) } }
        val amounts = clerk.accountings(patient)["accountings"].rows.reversed().map { it.text("patientAmount") }
        assertEquals(sessions.map { clerk.query("sessionAccounting", "sessionId" to it, select = "patientAmount").text("patientAmount") }, amounts)
    }

    @Test
    fun `BR-282 続きは、最後の受診の日時と番号を渡して読み、ほかの医療機関の患者は読めない`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        val sessions = listOf("09:00", "10:00", "10:30").map { visit(patient, "2026-06-15T$it:00+09:00", purpose = "架空の目的$it") }.reversed()
        val first = clerk.accountings(patient, "limit" to 2)
        assertEquals(sessions.take(2) to "true", first.sessions() to first.text("hasMore"))
        val last = first["accountings"][1]["session"]
        val rest = clerk.accountings(patient, "limit" to 2, "after" to mapOf("scheduledAt" to last.text("scheduledAt"), "id" to last.recordId))
        assertEquals(sessions.drop(2) to "false", rest.sessions() to rest.text("hasMore"))
        assertEquals("NOT_FOUND", clinic("別の架空病院").admin.refusedQuery("patientAccountings", "patientId" to patient, select = select).code)
    }
}
