package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.medicine
import com.sunlightjetrans.kurasecon.medi.TestApp
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

/** 薬と、電子処方箋管理サービスは、すべて架空のもの */
class Uc036ElectronicPrescriptionsTest : KuraseconTest() {
    private val service get() = TestApp.koin.get<SimulatedElectronicPrescriptionService>()
    private val select = "prescription { id issueType exchangeNumber status signedBy registeredAt } notice sheet { title exchangeNumber lines insurerNumber insuranceSymbol insuranceNumber relationship }"

    private inner class Scene(val clinic: Clinic, val doctor: User, patient: Long = clinic.patient(), val medicine: Long = clinic.medicine("1", "架空錠")) {
        val header = mapOf<String, Any?>("sessionId" to clinic.session(patient, doctor, "${AppClock.today()}T10:00:00+09:00"))
        fun order(user: User = doctor, dispensing: String = "院外", select: String = "order { id }"): JsonNode {
            val rp = mapOf("dosageForm" to "内用", "usageNote" to "毎食後", "days" to 7, "items" to listOf(mapOf("facilityMedicineId" to medicine, "dose" to "3")))
            return user.mutate("orderPrescription", "header" to header + ("doctorId" to doctor.staffId), "input" to mapOf("dispensing" to dispensing, "rps" to listOf(rp)), select = select)
        }
        fun authenticate() = doctor.mutate("authenticateWithHpki", "pin" to "0000")
        fun issue(order: Long, type: String = "電子", user: User = doctor) = user.mutate("issuePrescription", "orderId" to order, "issueType" to type, select = select)
        fun refuse(order: Long, type: String = "電子", user: User = doctor) = user.refused("issuePrescription", "orderId" to order, "issueType" to type, select = select)
        fun history(order: Long) = doctor.query("prescriptionIssues", "orderId" to order, select = "id issueType status exchangeNumber").rows
        fun statuses(order: Long) = history(order).map { it.text("status") }
    }

    private fun scene(): Scene = clinic().let {
        Masters.register(it.admin, "2026-06-01", "medicines" to listOf(medicine("1")))
        Scene(it, it.doctor())
    }

    @Test
    fun `UC-036 電子で発行すると登録され、引換番号の付いた控えを印刷できる`() = with(scene()) {
        authenticate()
        val issued = issue(order()["order"].recordId)
        val prescription = issued["prescription"]
        assertEquals(listOf<String?>("電子", "登録済", "${doctor.staffId}"), listOf("issueType", "status", "signedBy").map(prescription::text))
        assertEquals(setOf(prescription.text("exchangeNumber")), service.registered.toSet<String?>(), "薬局が受け取れる")
        assertEquals("処方内容（控え）" to prescription.text("exchangeNumber"), issued["sheet"].let { it.text("title") to it.text("exchangeNumber") })
    }

    private fun Scene.status(order: Long) = doctor.query("order", "id" to order, select = "order { status }")["order"].text("status")
    private fun Scene.cancel(issued: JsonNode) = doctor.mutate("cancelPrescriptionIssue", "id" to issued["prescription"].recordId, select = "status")

    @Test
    fun `UC-036 BR-494 発行すると、紙でも電子でも「有効」になり、発行を取り消すと「未受諾」に戻る`() = with(scene()) {
        authenticate()
        for (type in listOf("電子", "紙（引換番号あり）", "紙（引換番号なし）")) {
            val order = order()["order"].recordId
            assertEquals("未受諾", status(order))
            val issued = issue(order, type)
            assertEquals("有効", status(order), type)
            cancel(issued)
            assertEquals("未受諾", status(order), type)
            val history = doctor.query("orderHistory", "orderId" to order, select = "status reason").rows.map { it.text("status") to it.text("reason") }
            assertEquals(listOf<Pair<String?, String?>>("未受諾" to null, "有効" to "処方箋の発行により有効", "未受諾" to "処方箋の発行の取消"), history)
        }
    }

    @Test
    fun `UC-036 BR-494 職員が受諾したオーダーは、発行を取り消しても「有効」のまま`() = with(scene()) {
        val order = order()["order"].recordId
        clinic.staff().mutate("acceptOrders", "ids" to listOf(order), select = "order { id }")
        cancel(issue(order, "紙（引換番号なし）"))
        assertEquals("有効", status(order))
    }

    @Test
    fun `UC-036 BR-494 発行に失敗したオーダーは、「未受諾」のまま`() = with(scene()) {
        val order = order()["order"].recordId
        service.failure = "架空の障害"
        issue(order, "紙（引換番号あり）")
        assertEquals("未受諾", status(order))
    }

    @Test
    fun `BR-086 UC-036 発行した処方箋と控えにも、保険の番号が入る`() = with(scene()) {
        val patient = clinic.patient()
        clinic.insurance(patient)
        val insured = Scene(clinic, doctor, patient, medicine)
        val sheet = insured.issue(insured.order()["order"].recordId, "紙（引換番号あり）")["sheet"]
        assertEquals(listOf<String?>("99999997", "架空", "1", "本人"), listOf("insurerNumber", "insuranceSymbol", "insuranceNumber", "relationship").map(sheet::text))
    }

    @Test
    fun `UC-036 紙は、引換番号のありとなしを選べ、処方箋を印刷できる`() = with(scene()) {
        val numbered = issue(order()["order"].recordId, "紙（引換番号あり）")
        assertEquals("処方箋" to numbered["prescription"].text("exchangeNumber"), numbered["sheet"].let { it.text("title") to it.text("exchangeNumber") })
        assertEquals(1, service.registered.size)
        val plain = issue(order()["order"].recordId, "紙（引換番号なし）")
        assertEquals("処方箋" to null, plain["sheet"].let { it.text("title") to it.text("exchangeNumber") })
        assertEquals(1, service.registered.size, "引換番号なしは登録しない")
    }

    @Test
    fun `UC-036 院内の処方、承認前の処方、発行済みの処方は発行できない`() = with(scene()) {
        refuse(order(dispensing = "院内")["order"].recordId, "紙（引換番号なし）")
        val unapproved = order(clinic.staff())["order"].recordId
        assertContains(refuse(unapproved, "紙（引換番号なし）").reasons.single(), "承認")
        val order = order()["order"].recordId
        issue(order, "紙（引換番号なし）")
        assertContains(refuse(order, "紙（引換番号あり）").reasons.single(), "発行済み")
        assertEquals("FORBIDDEN", refuse(order()["order"].recordId, "紙（引換番号なし）", clinic.staff()).code)
    }

    @Test
    fun `BR-093 UC-036 A1 HPKI 認証は電子のときだけ必要で、1 日で切れ、認証し直すと発行できる`() = with(scene()) {
        at("2026-06-14T18:00")
        authenticate()
        at("2026-06-15T18:00")
        val order = order()["order"].recordId
        assertRule("BR-093", refuse(order))
        assertEquals(0, history(order).size, "登録されていない")
        issue(order()["order"].recordId, "紙（引換番号あり）")
        doctor.refused("authenticateWithHpki", "pin" to "")
        authenticate()
        assertEquals("登録済", issue(order)["prescription"].text("status"))
    }

    @Test
    fun `UC-036 A2 登録に失敗したら原因を示し、やり直すか、紙に変えられる`() = with(scene()) {
        authenticate()
        val (first, second) = order()["order"].recordId to order()["order"].recordId
        service.failure = "架空の通信エラー"
        for (order in listOf(first, second)) {
            val failed = issue(order)
            assertEquals("失敗", failed["prescription"].text("status"))
            assertContains(failed.text("notice")!!, "架空の通信エラー")
            assertTrue(failed["sheet"].isNull)
        }
        assertEquals("登録済", issue(second, "紙（引換番号なし）")["prescription"].text("status"))
        service.failure = null
        issue(first)
        assertEquals(listOf<String?>("登録済", "失敗"), statuses(first))
    }

    @Test
    fun `UC-036 A2 C-003 管理サービスを故障させると登録に失敗し、復旧すると登録できる`() = with(scene()) {
        authenticate()
        val order = order()["order"].recordId
        val issued = order()["order"].recordId.also { issue(it) }
        fun isAvailable(user: User = doctor) = user.query("simulatorStatus", select = "isPrescriptionServiceAvailable")["isPrescriptionServiceAvailable"].asBoolean()
        val other = clinic("別の架空病院").admin
        assertTrue(isAvailable())
        doctor.mutate("setSimulatedPrescriptionService", "isAvailable" to false)
        assertEquals(false to true, isAvailable() to isAvailable(other), "ほかの医療機関には影響しない")
        val failed = issue(order)
        assertEquals("失敗", failed["prescription"].text("status"))
        assertContains(failed.text("notice")!!, "応答がありません")
        val id = doctor.query("prescriptionIssues", "orderId" to issued, select = "id")[0].recordId
        assertContains(doctor.refused("cancelPrescriptionIssue", "id" to id, select = "id").reasons.single(), "応答がありません")
        doctor.mutate("setSimulatedPrescriptionService", "isAvailable" to true)
        assertEquals("登録済", issue(order)["prescription"].text("status"))
    }

    @Test
    fun `UC-036 A3 登録履歴から 1 件を選んで取り消すと、管理サービスの登録も消える`() = with(scene()) {
        authenticate()
        val (kept, wrong) = List(2) { order()["order"].recordId }
        val number = issue(kept)["prescription"].text("exchangeNumber")!!
        issue(wrong)
        val id = history(wrong).single().recordId
        assertEquals("FORBIDDEN", clinic.staff().refused("cancelPrescriptionIssue", "id" to id, select = "status").code)
        service.cancelFailure = "調剤済みです"
        assertContains(doctor.refused("cancelPrescriptionIssue", "id" to id, select = "status").reasons.single(), "調剤済み")
        service.cancelFailure = null
        assertEquals("取消済", doctor.mutate("cancelPrescriptionIssue", "id" to id, select = "status").text("status"))
        doctor.refused("cancelPrescriptionIssue", "id" to id, select = "status")
        assertEquals(setOf(number), service.registered.toSet())
    }

    @Test
    fun `BR-094 登録できない薬を含むときと、登録の途中で取り消したときは、紙（引換番号なし）に変わる`() = with(scene()) {
        authenticate()
        service.unsupportedCodes = setOf("1")
        val unsupported = issue(order()["order"].recordId)
        assertEquals("紙（引換番号なし）" to null, unsupported["prescription"].let { it.text("issueType") to it.text("exchangeNumber") })
        assertContains(unsupported.text("notice")!!, "架空錠")
        service.unsupportedCodes = emptySet()
        service.isInterrupted = true
        val interrupted = issue(order()["order"].recordId, "紙（引換番号あり）")
        assertEquals("紙（引換番号なし）" to "処方箋", interrupted["prescription"].text("issueType") to interrupted["sheet"].text("title"))
    }

    @Test
    fun `BR-095 発行した後に処方の内容を変えると、自動で登録し直し、古いものは無効になる`() {
        at("2027-03-01T09:00")
        with(scene()) {
            clinic.admin.mutate(
                "updateOtcSimilarMedicines", "effectiveFrom" to "2027-03-01", "rows" to listOf(mapOf("medicineCode" to "1", "quarterPrice" to "2.50", "insuredPrice" to "7.50")), select = "id",
            )
            authenticate()
            val saved = order(select = "order { id } content { ... on Prescription { rps { items { item { id } } } } }")
            val order = saved["order"].recordId
            assertContains(refuse(order).reasons.single(), "未入力", message = "UC-035 A4")
            val item = saved["content"]["rps"][0]["items"][0]["item"].recordId
            fun judge(vararg judgement: Pair<String, Any?>) = doctor.mutate("judgeOtcSimilar", "orderRpItemId" to item, "input" to mapOf(*judgement), select = "order { id }")
            judge("result" to "○")
            val old = issue(order)["prescription"].text("exchangeNumber")
            judge("result" to "―", "exemptReason" to "がん", "evidence" to "架空の紹介状")
            assertEquals(listOf<String?>("登録済", "再登録により無効"), statuses(order))
            val new = history(order).first().text("exchangeNumber")
            assertNotEquals(old, new)
            assertEquals(setOf(new), service.registered.toSet<String?>())
        }
    }

    @Test
    fun `BR-096 電子は、医師本人が入力した処方だけで発行できる`() = with(scene()) {
        authenticate()
        assertRule("BR-096", refuse(order(clinic.staff())["order"].recordId))
        val another = clinic.doctor()
        another.mutate("authenticateWithHpki", "pin" to "0000")
        assertRule("BR-096", refuse(order()["order"].recordId, user = another))
    }

    @Test
    fun `UC-036 ほかの医療機関の処方は、発行も取消もできず、履歴も見えない`() = with(scene()) {
        val order = order()["order"].recordId
        issue(order, "紙（引換番号あり）")
        val stranger = clinic("別の架空病院").doctor()
        assertEquals("NOT_FOUND", refuse(order, "紙（引換番号なし）", stranger).code)
        assertEquals("NOT_FOUND", stranger.refusedQuery("prescriptionIssues", "orderId" to order, select = "id").code)
        assertEquals("NOT_FOUND", stranger.refused("cancelPrescriptionIssue", "id" to history(order).single().recordId, select = "id").code)
    }
}
