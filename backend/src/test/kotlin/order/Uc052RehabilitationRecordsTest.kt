package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.disease
import com.sunlightjetrans.kurasecon.medi.Masters.procedure
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

/** 病名と診療行為は、すべて架空のもの */
class Uc052RehabilitationRecordsTest : KuraseconTest() {
    private val select = "record { id startedAt endedAt units content isDeleted } therapistName procedure { code } notice"

    private inner class Scene {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val therapist = clinic.staff(occupation = "理学療法士")
        val patient = clinic.patient()
        private val masters = Masters.register(clinic.admin, "2026-06-01", "diseases" to listOf(disease("8000001", "架空の骨折")), "procedures" to listOf(procedure("1", "架空のリハビリ")))
        private val fracture = doctor.mutate(
            "registerPatientDisease", "patientId" to patient, "input" to mapOf("diseaseCode" to "8000001", "startDate" to "2026-05-01", "scope" to "入院・外来"), select = "disease { id }",
        )["disease"].recordId
        fun orderFor(vararg header: Pair<String, Any?>): Long {
            val input = mapOf("diseaseCategory" to "運動器", "patientDiseaseId" to fracture, "startReason" to "手術日", "startDateForLimit" to "2026-06-15", "hasPt" to true, "endDate" to "2026-06-19")
            return doctor.mutate("orderRehabilitation", "header" to header.toMap(), "input" to input, select = "order { id }")["order"].recordId
        }
        fun accept(order: Long) = order.also { therapist.mutate("acceptOrders", "ids" to listOf(it), select = "order { id }") }
        val order by lazy { accept(orderFor("hospitalizationId" to clinic.admit(patient, doctor))) }
        fun input(day: Int = 15, vararg more: Pair<String, Any?>) = mapOf<String, Any?>(
            "startedAt" to "2026-06-${day}T10:00:00+09:00", "endedAt" to "2026-06-${day}T10:40:00+09:00", "content" to "架空の歩行訓練", "procedureCode" to "1", "units" to 2,
        ) + more
        fun record(input: Map<String, Any?> = input(), order: Long = this.order) = therapist.mutate("recordRehabilitation", "orderId" to order, "input" to input, select = select)
        fun refuse(input: Map<String, Any?>, order: Long = this.order) = therapist.refused("recordRehabilitation", "orderId" to order, "input" to input, select = select)
        fun progress() = therapist.query("rehabilitationProgress", "orderId" to order, select = "order { order { startDate endDate } } remainingDays earlyAdditionRemainingDays records { $select }")
    }

    @Test
    fun `UC-052 期間と残りの期限を見て、時刻、内容、費用、単位数を記録する`(): Unit = with(Scene()) {
        order
        at("2026-06-17T12:00")
        val shown = progress()
        assertEquals("2026-06-15" to "2026-06-19", shown["order"]["order"].let { it.text("startDate") to it.text("endDate") })
        assertEquals("3" to "12", shown.text("remainingDays") to shown.text("earlyAdditionRemainingDays"))
        val saved = record(input(17))
        assertEquals(listOf<String?>("2026-06-17T10:00+09:00", "2026-06-17T10:40+09:00", "2", "架空の歩行訓練"), listOf("startedAt", "endedAt", "units", "content").map(saved["record"]::text))
        assertEquals("架空 職員2" to "1", saved.text("therapistName") to saved["procedure"].text("code"))
        assertEquals(1, progress()["records"].size())
    }

    @Test
    fun `UC-052 A1 時刻がオーダーの期間の外なら記録できない`(): Unit = with(Scene()) {
        order
        at("2026-06-20T12:00")
        for (day in listOf(14, 20)) assertContains(refuse(input(day)).reasons.single(), "期間")
        record(input(15))
        record(input(19))
        assertEquals(2, progress()["records"].size())
    }

    @Test
    fun `UC-052 時刻の前後、単位数、費用、内容が正しくなければ記録できない`(): Unit = with(Scene()) {
        order
        at("2026-06-15T12:00")
        assertContains(refuse(input(more = arrayOf("endedAt" to "2026-06-15T09:00:00+09:00"))).reasons.single(), "開始時刻より後")
        assertContains(refuse(input(16)).reasons.single(), "いまより後")
        assertContains(refuse(input(more = arrayOf("content" to " "))).reasons.single(), "内容")
        for (units in listOf(0, 25)) assertContains(refuse(input(more = arrayOf("units" to units))).reasons.single(), "単位数")
        assertContains(refuse(input(more = arrayOf("units" to null))).reasons.single(), "費用と単位数")
        assertContains(refuse(input(more = arrayOf("procedureCode" to "9"))).reasons.single(), "有効な診療行為がありません")
        assertEquals(0, progress()["records"].size())
    }

    @Test
    fun `UC-052 有効でないオーダーには記録できない`(): Unit = with(Scene()) {
        val pending = orderFor("hospitalizationId" to clinic.admit(patient, doctor))
        at("2026-06-15T12:00")
        assertContains(refuse(input(), pending).reasons.single(), "未受諾")
    }

    @Test
    fun `BR-132 UC-041 A1 記録があれば取り消せず、記録を削除すると取り消せる。削除した記録は履歴に残る`(): Unit = with(Scene()) {
        order
        at("2026-06-15T12:00")
        val id = record()["record"].recordId
        fun cancel() = arrayOf("orderId" to order, "reason" to "架空の理由")
        assertRule("BR-132", therapist.refused("cancelRehabilitation", *cancel(), select = "order { id }"))
        assertEquals("記録は削除されました", therapist.mutate("deleteRehabilitationRecord", "id" to id, select = select).text("notice"))
        therapist.refused("deleteRehabilitationRecord", "id" to id, select = select)
        val kept = progress()["records"].rows.single()
        assertEquals("記録は削除されました" to "架空の歩行訓練", kept.text("notice") to kept["record"].text("content"))
        val history = therapist.query("orderHistory", "orderId" to order, select = "reason changedBy").rows
        assertContains(history.map { it.text("reason") }, "2026-06-15 のリハビリの記録を削除")
        assertEquals("取消済", therapist.mutate("cancelRehabilitation", *cancel(), select = "order { status }")["order"].text("status"))
    }

    @Test
    fun `BR-133 外来のリハビリは、時刻と内容だけを記録し、費用は会計依頼で入力する`(): Unit = with(Scene()) {
        val outpatient = accept(orderFor("sessionId" to clinic.session(patient, doctor)))
        at("2026-06-15T12:00")
        assertRule("BR-133", refuse(input(), outpatient))
        val saved = record(input() - "procedureCode" - "units", outpatient)
        assertEquals("0" to true, saved["record"].text("units") to saved["procedure"].isNull)
    }

    @Test
    fun `UC-052 ほかの医療機関のリハビリは、見ることも記録することもできない`(): Unit = with(Scene()) {
        order
        at("2026-06-15T12:00")
        val id = record()["record"].recordId
        val stranger = clinic("別の架空病院").staff(occupation = "理学療法士")
        assertEquals("NOT_FOUND", stranger.refusedQuery("rehabilitationProgress", "orderId" to order, select = "remainingDays").code)
        assertEquals("NOT_FOUND", stranger.refused("recordRehabilitation", "orderId" to order, "input" to input(), select = select).code)
        assertEquals("NOT_FOUND", stranger.refused("deleteRehabilitationRecord", "id" to id, select = select).code)
    }
}
