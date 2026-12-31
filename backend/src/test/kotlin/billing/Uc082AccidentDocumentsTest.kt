package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.karte.Accidents
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import tools.jackson.databind.JsonNode

/** 事故の分の、処方箋、レセプト、未収（5 章）。点数は架空 */
class Uc082AccidentDocumentsTest : KuraseconTest() {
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
    fun `BR-364 自賠責と労災では保険の番号を印字せず、会計で自賠責に移した受診も同じにする`(): Unit = with(LiabilityScene(this)) {
        val doctor = scene.doctor
        val session = visit()
        fun order(insurance: Long?): Long {
            val header = mapOf("sessionId" to session, "doctorId" to doctor.staffId, "insuranceCombinationId" to insurance, "acceptsWarnings" to true)
            return doctor.mutate("orderPrescription", "header" to header, "input" to mapOf("dispensing" to "院外", "rps" to listOf(scene.rp(1))), select = "order { id }")["order"].recordId
        }
        fun JsonNode.printed() = text("insurerNumber") to this["remarks"].rows.map { it.asString() }.toList()
        val select = "insurerNumber remarks"
        fun printed(order: Long) = doctor.query("prescriptionSheet", "orderId" to order, select = select).printed()
        val liability = null to listOf("自賠責")
        assertEquals(liability, printed(order(combination)))
        clerk.mutate("registerAccidentInsurance", "patientId" to patient, "input" to mapOf("kind" to "短期給付"), select = "id")
        assertEquals(null to emptyList(), printed(order(clinic.combination(patient, "労災"))))
        // 医師が保険を選ばなかった処方。会計で事故の分にするまでは、健康保険になる
        val open = order(null)
        assertEquals("99999997" to emptyList(), printed(open))
        add(session, fee("R02"))
        assertEquals(liability, printed(open))
        assertEquals(liability, clerk.query("outpatientDocuments", "sessionId" to session, "kinds" to listOf("処方箋"), select = "prescriptions { $select }")["prescriptions"].rows.last().printed())
        // 健康保険の分もある受診では、一つに決まらないので、初期値に戻る
        scene.act("addCalculationUnit", "sessionAccountingId" to id(session), "input" to mapOf("items" to listOf(mapOf("procedureCode" to "6")), "insuranceCombinationId" to clinic.combination(patient, "協会")))
        assertEquals("99999997" to emptyList(), printed(open))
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
