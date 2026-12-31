package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.medicine
import com.sunlightjetrans.kurasecon.medi.Masters.pointExample
import com.sunlightjetrans.kurasecon.medi.Masters.procedure
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class Uc009ConfirmRevisionTest : KuraseconTest() {
    private val confirmed = "revision { status } toRecalculate { sessionAccountingId }"

    private fun amounts(vararg expected: Pair<String, Any>) = expected.map { mapOf("item" to it.first, "amount" to it.second.toString()) }

    private fun User.differences(revision: Long, vararg examples: Map<String, Any?>) =
        query("verifyRevision", "revisionId" to revision, "examples" to examples.toList(), select = "examples differences { source item expected actual basis }")["differences"]

    /** 薬価は docs/use-cases/UC-060 の BR-161～163 にある計算例の値 */
    private fun User.exampleMedicines(): Long {
        val revision = Masters.register(
            this, "2027-03-01",
            "medicines" to listOf(medicine("610000001", price = "16.50"), medicine("660000001", price = "11.90", form = "外用"), medicine("610000002", price = "100.00")),
        )
        mutate(
            "updateOtcSimilarMedicines", "effectiveFrom" to "2027-03-01",
            "rows" to listOf(
                mapOf("medicineCode" to "610000001", "quarterPrice" to "4.13", "insuredPrice" to "12.37"),
                mapOf("medicineCode" to "660000001", "quarterPrice" to "2.98", "insuredPrice" to "8.92"),
            ),
            select = "id",
        )
        return revision
    }

    @Test
    fun `UC-009 公式の計算例と一致すれば確定し、適用開始日から使う`() {
        val admin = clinic().admin
        val old = Masters.register(admin, "2026-04-01", "procedures" to listOf(procedure("1", points = 100)))
        Masters.confirm(admin, old, "1", 100)
        val new = Masters.register(admin, "2026-06-01", "procedures" to listOf(procedure("1", points = 120)))
        assertEquals(0, admin.differences(new, pointExample("1", 120)).size())
        assertEquals("確定", Masters.confirm(admin, new, "1", 120)["revision"].text("status"))
        val points = listOf("2026-05-31", "2026-06-01").map { admin.query("procedureOn", "code" to "1", "date" to it, select = "points").text("points") }
        assertEquals(listOf<String?>("100.00", "120.00"), points)
    }

    @Test
    fun `UC-009 A1 公式の答えと異なるときは、使った基準を示し、確定させない`() {
        val admin = clinic().admin
        val revision = Masters.register(admin, "2026-06-01", "procedures" to listOf(procedure("1", points = 120)))
        val difference = admin.differences(revision, pointExample("1", 121)).rows.single()
        assertEquals(listOf<String?>("121", "120.00"), listOf(difference.text("expected"), difference.text("actual")))
        assertContains(difference.text("basis")!!, "120")
        assertRule("BR-015", admin.refused("confirmRevision", "revisionId" to revision, "examples" to listOf(pointExample("1", 121)), select = confirmed))
    }

    @Test
    fun `BR-015 一部保険外療養の公式の計算例と 1 円も違わない`() {
        val admin = clinic().admin
        val revision = admin.exampleMedicines()
        // 出典：BR-161、BR-162（厚生労働省の事務連絡 2026-09-30 の計算例）
        val tablets = mapOf(
            "source" to "計算例1", "kind" to "一部保険外療養", "medicineCode" to "610000001", "quantityPerDay" to "2", "days" to 30, "burdenRate" to 3,
            "expected" to amounts("特別の料金" to 250, "保険の自己負担" to 180, "合計" to 430),
        )
        val ointment = mapOf(
            "source" to "計算例2", "kind" to "一部保険外療養", "medicineCode" to "660000001", "quantityPerDay" to "50", "days" to 1, "burdenRate" to 3,
            "expected" to amounts("特別の料金" to 150, "保険の自己負担" to 140, "合計" to 290),
        )
        assertEquals(emptyList(), admin.differences(revision, tablets, ointment).texts("item"))
    }

    @Test
    fun `BR-015 長期収載品の公式の計算例と 1 円も違わない`() {
        val admin = clinic().admin
        val revision = Masters.register(admin, "2026-06-01", "medicines" to listOf(medicine("610000002", price = "100.00")))
        val row = mapOf("medicineCode" to "610000002", "highestGenericPrice" to "49.30", "halfDifference" to "25.35", "insuredPrice" to "74.65")
        admin.mutate("updateLongListedMedicines", "effectiveFrom" to "2026-06-01", "rows" to listOf(row), select = "id")
        // 出典：BR-163
        val example = mapOf(
            "source" to "長期収載品の計算例", "kind" to "長期収載品", "medicineCode" to "610000002", "quantityPerDay" to "2", "days" to 30, "burdenRate" to 3,
            "expected" to amounts("合計" to 3000),
        )
        assertEquals(0, admin.differences(revision, example).size())
    }

    @Test
    fun `BR-015 高額療養費の公式の計算例と 1 円も違わない`() {
        val admin = clinic().admin
        val revision = Masters.register(admin, "2026-08-01", "procedures" to listOf(procedure("1")))
        // 出典：BR-192、BR-193、C-026
        val limit = mapOf(
            "ageGroup" to "70歳未満", "incomeCategory" to "区分ウ", "baseAmount" to "85800", "baseMedicalCost" to "286000", "multipleAmount" to "44400",
            "annualAmount" to "530000",
        )
        admin.mutate("updateCopaymentLimits", "effectiveFrom" to "2026-08-01", "rows" to listOf(limit), select = "id")
        fun example(isMultiple: Boolean, amount: Int) = mapOf(
            "source" to "高額療養費", "kind" to "高額療養費", "ageGroup" to "70歳未満", "incomeCategory" to "区分ウ", "medicalCost" to "1000000",
            "isMultiple" to isMultiple, "expected" to amounts("上限額" to amount),
        )
        assertEquals(0, admin.differences(revision, example(false, 92940), example(true, 44400)).size())
    }

    @Test
    fun `BR-016 改定で廃止されたコードのルールは、次の版に複製されずに一覧に出る`() {
        val admin = clinic().admin
        val old = Masters.register(admin, "2026-06-01", "procedures" to listOf(procedure("1"), procedure("2")))
        val rule = mapOf("scoreTableRevisionId" to old, "procedureCode" to "2", "ruleType" to "算定回数", "unit" to "月", "maxCount" to 1, "source" to "架空")
        admin.mutate("registerCalculationRule", "input" to rule, select = "id")
        val new = Masters.register(admin, "2027-06-01", "procedures" to listOf(procedure("1")), "abolishedCodes" to listOf("2"))
        val result = admin.mutate("copyCalculationRules", "fromRevisionId" to old, "toRevisionId" to new, select = "abolished { id }")
        assertEquals(1, result["abolished"].size())
    }

    @Test
    fun `BR-017 準備中の版は計算に使わない`() {
        val admin = clinic().admin
        Masters.register(admin, "2026-06-01", "procedures" to listOf(procedure("1")))
        assertEquals(true, admin.query("procedureOn", "code" to "1", "date" to "2026-06-15", select = "points").isNull)
    }

    @Test
    fun `UC-009 計算例を選ばずに確定することはできず、権限も必要である`() {
        val clinic = clinic()
        val revision = Masters.register(clinic.admin, "2026-06-01", "procedures" to listOf(procedure("1")))
        assertRule("BR-015", clinic.admin.refused("confirmRevision", "revisionId" to revision, "examples" to emptyList<Any>(), select = confirmed))
        assertEquals("FORBIDDEN", clinic.staff().refused("confirmRevision", "revisionId" to revision, "examples" to listOf(pointExample("1", 100)), select = confirmed).code)
    }

    @Test
    fun `UC-009 A2 版が適用日より遅れて確定したら、計算済みの会計を一覧にし、再計算すると差額が分かる`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        clinic.insurance(patient)
        val session = visit(patient)
        finish(session)
        val accounting = accounting(session)["accounting"].recordId
        clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to accounting, select = "difference")
        val late = Masters.register(clerk, "2026-06-01", "procedures" to listOf(procedure("1", "架空の初診料", 200, "110")), "abolishedCodes" to (2..8).map { "$it" })
        clerk.mutate("copyCalculationRules", "fromRevisionId" to clerk.query("scoreTableRevisions", select = "id effectiveFrom").rows.first { it.recordId != late }.recordId, "toRevisionId" to late, select = "abolished { id }")
        Masters.confirm(clerk, late, "1", 200)
        assertEquals(accounting, clerk.query("accountingsToRecalculate", "revisionId" to late, select = "sessionAccountingId costCalendarId").rows.single()["sessionAccountingId"].asLong())
        clerk.mutate("recalculateSessionAccounting", "sessionAccountingId" to accounting, select = "totalPoints")
        assertEquals("300.00", clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to accounting, select = "difference").text("difference"), "1,000 円が 2,000 円になり、3 割の差は 300 円")
    }

    @Test
    fun `UC-009 A2 入院のカレンダーも一覧にし、取り込み直すと差額が分かる`(): Unit = with(InpatientScene(this)) {
        val stay = admit(clinic.patient())
        night("2026-06-16")
        at("2026-06-16T10:00")
        val late = Masters.register(clerk, "2026-06-01", "procedures" to listOf(procedure("10", "架空の一般入院基本料", 1100, "900")), "abolishedCodes" to listOf("6", "7") + (11..18).map { "$it" })
        clerk.mutate("copyCalculationRules", "fromRevisionId" to clerk.query("scoreTableRevisions", select = "id effectiveFrom").rows.first { it.recordId != late }.recordId, "toRevisionId" to late, select = "abolished { id }")
        Masters.confirm(clerk, late, "10", 1100)
        assertEquals(calendarId(stay), clerk.query("accountingsToRecalculate", "revisionId" to late, select = "sessionAccountingId costCalendarId").rows.single()["costCalendarId"].asLong())
        import(stay, "2026-06-15", "2026-06-15")
        val latest = clerk.query("costCalendarRevisions", "calendarId" to calendarId(stay), select = "revision { pointDifference }").rows.first()
        assertEquals(100, latest["revision"]["pointDifference"].asInt())
    }
}
