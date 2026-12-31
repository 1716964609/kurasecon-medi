package com.sunlightjetrans.henrypoc.billing

import com.sunlightjetrans.henrypoc.HenryTest
import com.sunlightjetrans.henrypoc.karte.Accidents
import com.sunlightjetrans.henrypoc.recordId
import com.sunlightjetrans.henrypoc.rows
import com.sunlightjetrans.henrypoc.text
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** 事故の分の、処方箋、レセプト、未収（5 章）。点数は架空 */
class Uc082AccidentDocumentsTest : HenryTest() {
    @BeforeTest
    fun clock() = at("2026-06-20T10:00")

    private fun LiabilityScene.confirm(session: Long) = clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to id(session), select = "difference")
    private fun LiabilityScene.candidates() =
        clerk.query("settlementCandidates", "patientId" to patient, "from" to "2026-06-01", "to" to "2026-06-30", select = "lines { sessionId }")["lines"].rows.map { it["sessionId"].asLong() }

    @Test
    fun `BR-364 自賠責の組合せで出した院外処方箋の備考に「自賠責」と印刷する`(): Unit = with(LiabilityScene(this)) {
        val doctor = scene.doctor
        val session = scene.visit(patient)
        fun remarks(insurance: Long?): List<String> {
            val header = mapOf("sessionId" to session, "doctorId" to doctor.staffId, "insuranceCombinationId" to insurance, "acceptsWarnings" to true)
            val input = mapOf("dispensing" to "院外", "rps" to listOf(scene.rp(1)))
            val order = doctor.mutate("orderPrescription", "header" to header, "input" to input, select = "order { id }")["order"].recordId
            return doctor.query("prescriptionSheet", "orderId" to order, select = "remarks")["remarks"].rows.map { it.asString() }
        }
        assertEquals(listOf("自賠責"), remarks(combination))
        assertEquals(emptyList(), remarks(clinic.combination(patient, "協会")))
        assertEquals(emptyList(), remarks(null))
    }

    @Test
    fun `BR-365 事故だけの組合せからは、レセプトも UKE も作らない`(): Unit = with(LiabilityScene(this)) {
        Accidents.decide(clerk, accident, Accidents.route("窓口で全額"))
        drainQueue()
        val session = visit()
        add(session, fee("R02"))
        confirm(session)
        fun receipts() = clerk.mutate("openReceipts", "claimMonth" to "2026-07", select = "receipts { insuranceName receipt { totalPoints } } otherProblems { patient { patientNumber } problem { kind } }")
        val none = receipts()
        assertEquals(listOf(0, 0), listOf("receipts", "otherProblems").map { none[it].size() })
        // 同じ受診に健康保険の分があれば、その分だけをレセプトにする
        scene.act("addCalculationUnit", "sessionAccountingId" to id(session), "input" to mapOf("items" to listOf(mapOf("procedureCode" to "6")), "insuranceCombinationId" to clinic.combination(patient, "協会")))
        confirm(session)
        assertEquals(listOf("協会" to 70), receipts()["receipts"].rows.map { it.text("insuranceName") to it["receipt"]["totalPoints"].asInt() })
    }

    @Test
    fun `BR-344 BR-366 保険会社が払う分は、患者の未収にも、まとめての精算にも入れない`(): Unit = with(LiabilityScene(this)) {
        Accidents.lumpSum(clerk, patient, accident)
        drainQueue()
        val session = visit()
        add(session, fee("R02"))
        confirm(session)
        assertEquals(emptyList(), candidates())
        val owed = clerk.query("sessionPayments", "sessionId" to session, select = "invoice { balance }")["invoice"].text("balance")!!.toBigDecimal().toInt()
        assertEquals(0, owed)
        // 健康保険の分は、今までどおり患者の未収に入る
        val other = visit("2026-06-16T10:00:00+09:00")
        scene.act("addCalculationUnit", "sessionAccountingId" to id(other), "input" to mapOf("items" to listOf(mapOf("procedureCode" to "6")), "insuranceCombinationId" to clinic.combination(patient, "協会")))
        confirm(other)
        assertEquals(listOf(other), candidates())
    }
}
