package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.karte.Accidents
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

const val LIABILITY_CHARGES = "charges { insuranceName points dpcPoints burdenRate insuranceAmount mealCost mealAmount limitAmount accident { method payer technicalPoints medicinePoints amounts { technical medicine examination other total } } } " +
    "problems { severity message } mealAmount patientAmount totalPoints missingDates rows { unit { id } insuranceName items { name item { id statementColumn isColumnManual } } }"

/** 6 月 1 日の事故の患者。3 割負担の健康保険も持つ */
class AccidentPatient(val clinic: Clinic, private val clerk: User) {
    val patient = clinic.patient().also { clinic.insurance(it) }
    private val registered = Accidents.register(clerk, patient, "accidentDate" to "2026-06-01", "firstVisitOn" to "2026-06-01")
    val accident = registered["accident"].recordId
    val name = registered["routes"].rows.first().text("insuranceName")!!

    fun total() = clerk.query("patientTrafficAccidents", "patientId" to patient, select = "calculatedTotal").rows.single().text("calculatedTotal")!!.toBigDecimal().toInt()
}

/** 点数は架空で、金額の項目は補足文書の UC-078 の表の値 */
class Uc082LiabilityInpatientTest : KuraseconTest() {
    @BeforeTest
    fun clock() = at("2026-06-01T10:00")

    private fun InpatientScene.prepare() = AccidentFeeItems.register(clerk, AccidentFeeItems.room, AccidentFeeItems.meal, AccidentFeeItems.admission).also { LiabilityStandards.register(clerk) }
    private fun InpatientScene.costs(stay: Long, month: String = "2026-06"): JsonNode = clerk.query("costCalendar", "id" to calendarId(stay, month), select = LIABILITY_CHARGES)
    private fun JsonNode.liability() = this["charges"].rows.filter { it.text("insuranceName")!!.startsWith("自賠責") }.toList()
    private fun JsonNode.int(name: String) = text(name)!!.toBigDecimal().toInt()
    private fun JsonNode.amounts() = this["accident"]["amounts"].let { all -> listOf("technical", "medicine", "examination", "other", "total").map { all.int(it) } }
    private fun InpatientScene.fee(stay: Long, code: String, on: String, price: Int) =
        clerk.mutate("addCalendarUnit", "calendarId" to calendarId(stay, on.take(7)), "dates" to listOf(on), "input" to mapOf("items" to listOf(mapOf("accidentFeeCode" to code, "unitPrice" to "$price"))), select = "totalPoints")

    /** 6 月 1 日から 10 日まで、自賠責で入院した */
    private fun InpatientScene.tenDays(person: AccidentPatient, order: (Long) -> Unit = {}): Long {
        at("2026-06-01T10:00")
        val stay = admit(person.patient, "2026-06-01")
        insure(stay, person.patient, person.name, "2026-06-01")
        order(stay)
        at("2026-06-10T20:00")
        discharge(stay)
        import(stay, "2026-06-01", "2026-06-10")
        return stay
    }

    @Test
    fun `NFR-047 BR-322 BR-324 検算例 4 の入院を計算し、文書料を除いた額になる`(): Unit = with(InpatientScene(this)) {
        prepare()
        val person = AccidentPatient(clinic, clerk)
        standard("食")
        fees()
        val stay = tenDays(person) { accept(meal(it, on = "2026-06-02")) }
        assertEquals(27, calendar(stay).days("食事（Ⅰ）（労災・自賠責）").values.sum())
        fee(stay, "R10", "2026-06-01", 2000)
        val charge = costs(stay).liability().single()
        // 文書料 8,000 円は明細書で足すので、D は 38,512 円から 8,000 円を引いた額になる
        assertEquals(listOf(187200, 0, 0, 38512 - 8000, 225712 - 8000), charge.amounts())
        assertEquals(listOf(13000, 0), listOf("technicalPoints", "medicinePoints").map { charge["accident"][it].asInt() })
        // 食事は D に入れたので、標準負担額として二重に足さない
        assertEquals(listOf(0, 0), listOf(charge.int("mealCost"), charge.int("mealAmount")))
        assertEquals(217712, person.total())
    }

    @Test
    fun `BR-325 一括対応の入院は患者の請求が 0 円、窓口で全額は 1 円単位のすべてで、上限額を当てない`(): Unit = with(InpatientScene(this)) {
        prepare()
        fun amount(decide: (AccidentPatient) -> Unit): Pair<String, String?> {
            at("2026-06-01T10:00")
            val person = AccidentPatient(clinic, clerk)
            ceiling(person.patient)
            val stay = tenDays(person)
            at("2026-06-16T10:00")
            decide(person)
            drainQueue()
            // 55 点の 12 円 1.2 倍で、1 円単位の端数が出る
            add(stay, "7", "2026-06-03")
            assertTrue(costs(stay).liability().single()["limitAmount"].isNull)
            return create(stay).amount() to costs(stay).liability().single()["accident"].text("payer")
        }
        assertEquals("0" to "架空損害保険", amount { Accidents.lumpSum(clerk, it.patient, it.accident) })
        assertEquals("${187200 + 792}" to "患者", amount { Accidents.decide(clerk, it.accident, Accidents.route("窓口で全額")) })
    }

    @Test
    fun `BR-320 支払方法が確認中の入院は、赤の問題として請求を作らせない`(): Unit = with(InpatientScene(this)) {
        prepare()
        val stay = tenDays(AccidentPatient(clinic, clerk))
        assertTrue(costs(stay)["problems"].rows.any { it.text("severity")!!.startsWith("赤") && "支払方法が決まっていません" in it.text("message")!! })
        clerk.refused("createInpatientInvoice", "costCalendarId" to calendarId(stay), select = INPATIENT_INVOICE)
    }

    @Test
    fun `BR-325 月の途中で支払方法が決まると、払う人ごとに分けて計算する`(): Unit = with(InpatientScene(this)) {
        prepare()
        val person = AccidentPatient(clinic, clerk)
        at("2026-06-10T09:00")
        Accidents.decide(clerk, person.accident, Accidents.route("窓口で全額"), "2026-06-06")
        val charges = costs(tenDays(person)).liability()
        // 同じ組合せの 10 日を、5 日ずつに分ける
        assertEquals(listOf(null to 93600, "患者" to 93600), charges.map { it["accident"].text("payer") to it.amounts().last() })
        assertEquals(187200, person.total())
    }

    @Test
    fun `UC-082 A2 入院のコストカレンダーでも、欄を選び直せる`(): Unit = with(InpatientScene(this)) {
        prepare()
        val stay = tenDays(AccidentPatient(clinic, clerk))
        add(stay, "6", "2026-06-03")
        val before = costs(stay).liability().single().amounts()
        val item = costs(stay)["rows"].rows.flatMap { it["items"].rows }.single { it.text("name") == "架空の処置" }["item"].recordId
        clerk.mutate("changeStatementColumn", "calculationItemId" to item, "column" to "薬剤等")
        val after = costs(stay).liability().single().amounts()
        assertEquals(listOf(before[0] - 1008, 840), after.take(2))
    }

    @Test
    fun `BR-329 事故だけの入院は、DPC の対象病棟でも出来高で計算し、コードがないことを問題にしない`(): Unit = with(DpcScene(this)) {
        LiabilityStandards.register(clerk)
        val person = AccidentPatient(clinic, clerk)
        val stay = admit(person.patient, "2026-06-01")
        fun insure(name: String, on: String) = clerk.mutate(
            "setHospitalizationInsurance", "hospitalizationId" to stay, "insuranceCombinationId" to clinic.combination(person.patient, name, on), "startDate" to on, select = "hospitalization { id }",
        ).also { drainQueue() }
        fun import(from: String, to: String) = clerk.mutate("importInpatientCosts", "hospitalizationId" to stay, "from" to from, "to" to to, select = "id")
        fun show() = clerk.query("costCalendar", "id" to clerk.query("costCalendars", "hospitalizationId" to stay, select = "id").rows.single().recordId, select = LIABILITY_CHARGES)
        fun messages() = show()["problems"].rows.map { it.text("message")!! }.filter { "DPC" in it }
        import("2026-06-01", "2026-06-01")
        assertTrue(messages().isNotEmpty(), "健康保険の入院では、コードがないことを問題にする")
        insure(person.name, "2026-06-01")
        treat(stay, "6")
        import("2026-06-01", "2026-06-01")
        assertEquals(emptyList(), messages())
        val charge = show().liability().single()
        assertEquals(listOf(0, 50), listOf(charge["dpcPoints"].asInt(), charge["accident"]["technicalPoints"].asInt()))
        // 別の病気のために健康保険に戻すと、その日から DPC の点数になる。日数は入院した日から数える
        at("2026-06-03T10:00")
        disease(person.patient, "1", "医療資源を最も投入")
        insure("協会", "2026-06-03")
        decide(stay)
        import("2026-06-02", "2026-06-03")
        val months = with(this) { show(stay).months() }
        assertEquals(listOf<String?>("2026-06", "1"), months.single().take(2))
        assertEquals("3", show(stay)["stage"].text("dayNumber"))
        val charges = show()["charges"].rows
        assertEquals(0, charges.single { it.text("insuranceName") == person.name }["dpcPoints"].asInt())
        assertTrue(charges.single { it.text("insuranceName") == "協会" }["dpcPoints"].asInt() > 0)
    }
}
