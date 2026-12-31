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
import kotlin.test.assertEquals
import tools.jackson.databind.JsonNode

/** 薬は、すべて架空のもの */
class Uc047PatientOrdersTest : KuraseconTest() {
    private val select = "activeOrders { order { id scope } } endedOrders { order { id scope status } content { ... on Prescription { rps { items { name } } } } } hasMoreEnded"

    /** 6 月 15 日にオーダーを出し、7 月 10 日に見る */
    private inner class Scene(val clinic: Clinic, val doctor: User) {
        val patient = clinic.patient()
        val session = clinic.session(patient, doctor)
        val stay = clinic.admit(patient, doctor)
        val tablet = clinic.medicine("1", "架空錠")
        val outpatient = mapOf<String, Any?>("sessionId" to session, "acceptsWarnings" to true)
        val inpatient = mapOf<String, Any?>("hospitalizationId" to stay)

        fun imaging(header: Map<String, Any?>, vararg more: Pair<String, Any?>): Long =
            doctor.mutate("orderImaging", "header" to header + more, "input" to clinic.imagingInput(), select = "order { id }")["order"].recordId
        fun meal(vararg more: Pair<String, Any?>): Long =
            doctor.mutate("orderMeal", "header" to inpatient, "input" to clinic.mealInput(*more), select = "order { id }")["order"].recordId
        fun prescribe(header: Map<String, Any?>, days: Int?): Long {
            val period = if (days == null) mapOf("isAsNeeded" to true, "repeatCount" to 5) else mapOf("days" to days)
            val rp = mapOf("dosageForm" to "内用", "usageNote" to "架空の用法", "items" to listOf(mapOf("facilityMedicineId" to tablet, "dose" to "1"))) + period
            return doctor.mutate("orderPrescription", "header" to header, "input" to mapOf("dispensing" to "院内", "rps" to listOf(rp)), select = "order { id }")["order"].recordId
        }
        fun cancel(id: Long) = id.also { doctor.mutate("cancelOrder", "id" to it, "reason" to "架空の理由", select = "order { id }") }
        fun read(vararg more: Pair<String, Any?>): JsonNode = doctor.query("patientOrders", "patientId" to patient, *more, select = select)
    }

    private fun scene(): Scene = clinic().let {
        Masters.register(it.admin, "2026-06-01", "medicines" to listOf(medicine("1")))
        Scene(it, it.doctor())
    }

    private fun JsonNode.ids(field: String) = this[field].rows.map { it["order"].recordId }

    @Test
    fun `BR-271 UC-047 外来と入院のオーダーを、続いているものと終わったものに分けて返す`(): Unit = with(scene()) {
        val meal = meal()
        val finishedMeal = meal("endDate" to "2026-06-16", "endTiming" to "夕")
        val undecided = imaging(outpatient, "isDateUndecided" to true)
        val taken = imaging(outpatient)
        val long = prescribe(inpatient, 26)
        val short = prescribe(outpatient, 25)
        val asNeeded = prescribe(outpatient, null)
        val future = imaging(inpatient, "startDate" to "2026-07-20")
        val other = clinic.patient()
        doctor.mutate("orderImaging", "header" to mapOf("sessionId" to clinic.session(other, doctor)), "input" to clinic.imagingInput(), select = "order { id }")

        at("2026-07-10T09:00")
        val shown = clinic.staff(occupation = "看護師").query("patientOrders", "patientId" to patient, select = select)
        assertEquals(listOf(meal, long, future, undecided), shown.ids("activeOrders"), "7 月 10 日が最後の日の処方は、まだ続いている")
        assertEquals(listOf(short, finishedMeal, asNeeded, taken), shown.ids("endedOrders"), "終了日のない頓用は、処方日で終わる")
        assertEquals(setOf<String?>("外来", "入院"), shown["endedOrders"].rows.map { it["order"].text("scope") }.toSet())
        assertEquals("架空錠", shown["endedOrders"][0]["content"]["rps"][0]["items"][0].text("name"))
        assertEquals("false", shown.text("hasMoreEnded"))
    }

    @Test
    fun `BR-271 UC-047 続いているものは件数を限らず、終わったものは続きを読んでも、抜けも重なりもない`(): Unit = with(scene()) {
        val ended = listOf("2026-06-15", "2026-06-16").flatMap { day -> List(3) { imaging(inpatient, "startDate" to day) } }
        val waiting = List(4) { imaging(inpatient, "startDate" to "2026-07-20") }
        at("2026-07-10T09:00")
        val first = read("limit" to 4)
        assertEquals(waiting, first.ids("activeOrders"))
        assertEquals("true", first.text("hasMoreEnded"))
        val second = read("limit" to 4, "after" to first.ids("endedOrders").last())
        assertEquals(emptyList(), second.ids("activeOrders"), "続きでは、終わったものだけを返す")
        assertEquals("false", second.text("hasMoreEnded"))
        assertEquals(ended.reversed(), first.ids("endedOrders") + second.ids("endedOrders"))
        val other = clinic.patient()
        doctor.refusedQuery("patientOrders", "patientId" to other, "after" to ended.first(), select = select)
    }

    @Test
    fun `BR-271 UC-047 種類で絞り込み、取り消したものは求めたときだけ、終わったものとして返す`(): Unit = with(scene()) {
        val prescription = prescribe(inpatient, 3)
        val taken = imaging(inpatient)
        val cancelled = cancel(imaging(inpatient, "startDate" to "2026-07-20"))
        val undecided = cancel(imaging(inpatient, "isDateUndecided" to true))
        at("2026-07-10T09:00")
        assertEquals(listOf(prescription, taken), read().ids("endedOrders"))
        assertEquals(listOf(prescription), read("kind" to "処方").ids("endedOrders"))
        val all = read("includesCancelled" to true)
        assertEquals(emptyList(), all.ids("activeOrders"))
        assertEquals(listOf(cancelled, prescription, taken, undecided), all.ids("endedOrders"), "日付未定のまま取り消したものは、最後に並べる")
        assertEquals(listOf(undecided), read("includesCancelled" to true, "after" to taken).ids("endedOrders"))
        assertEquals(emptyList(), read("includesCancelled" to true, "after" to undecided).ids("endedOrders"))
    }

    @Test
    fun `UC-047 ほかの医療機関の患者のオーダーは見えない`(): Unit = with(scene()) {
        val order = imaging(inpatient)
        val other = clinic("別の架空病院")
        assertEquals("NOT_FOUND", other.admin.refusedQuery("patientOrders", "patientId" to patient, select = select).code)
        assertEquals("NOT_FOUND", other.admin.refusedQuery("patientOrders", "patientId" to other.patient(), "after" to order, select = select).code)
    }
}
