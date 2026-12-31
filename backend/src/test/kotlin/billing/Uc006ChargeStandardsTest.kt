package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.medicine
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class Uc006ChargeStandardsTest : KuraseconTest() {
    private fun limit(category: String, base: String) = mapOf("ageGroup" to "70歳未満", "incomeCategory" to category, "baseAmount" to base)

    private fun User.limits(from: String, vararg rows: Map<String, Any?>) =
        mutate("updateCopaymentLimits", "effectiveFrom" to from, "rows" to rows.toList(), select = "id")

    private fun User.amounts(on: String, kind: String, field: String) =
        query("chargeStandards", "on" to on, select = "$kind { $field }")[kind].texts(field)

    @Test
    fun `UC-006 食事の費用を入れ替えると、適用開始日の前後で別の金額になる`() {
        val admin = clinic().admin
        fun update(from: String, amount: String) =
            admin.mutate("updateMealFees", "effectiveFrom" to from, "rows" to listOf(mapOf("kind" to "食事（Ⅰ）", "amount" to amount)), select = "id")
        update("2026-01-01", "111") // 架空の金額
        update("2026-06-01", "730") // C-035
        assertEquals(listOf<String?>("111.00"), admin.amounts("2026-05-31", "mealFees", "amount"))
        assertEquals(listOf<String?>("730.00"), admin.amounts("2026-06-01", "mealFees", "amount"))
    }

    @Test
    fun `BR-012 高額療養費は 2026-08-01 と 2027-08-01 に変わり、三つの期間が分かれて有効になる`() {
        val admin = clinic().admin
        admin.limits("2026-01-01", limit("架空の区分", "80000"))
        admin.limits("2026-08-01", limit("架空の区分", "85000"))
        admin.limits("2027-08-01", limit("架空の区分", "90000"))
        val days = listOf("2026-07-31", "2026-08-01", "2027-07-31", "2027-08-01")
        assertEquals(listOf("80000.00", "85000.00", "85000.00", "90000.00"), days.map { admin.amounts(it, "copaymentLimits", "baseAmount").single() })
    }

    @Test
    fun `BR-012 OTC 類似薬の一覧は 4 月 1 日に入れ替え、外れた薬は前日で終わる`() {
        val admin = clinic().admin
        Masters.register(admin, "2026-06-01", "medicines" to listOf(medicine("6", price = "16.50"), medicine("7", price = "11.90")))
        fun otc(code: String, quarter: String, insured: String) = mapOf("medicineCode" to code, "quarterPrice" to quarter, "insuredPrice" to insured)
        admin.mutate("updateOtcSimilarMedicines", "effectiveFrom" to "2027-03-01", "rows" to listOf(otc("6", "4.13", "12.37"), otc("7", "2.98", "8.92")), select = "id")
        admin.mutate(
            "updateOtcSimilarMedicines", "effectiveFrom" to "2027-04-01", "rows" to listOf(otc("6", "4.13", "12.37")),
            "abolishedCodes" to listOf("7"), select = "id",
        )
        assertEquals(2, admin.amounts("2027-03-31", "otcSimilarMedicines", "quarterPrice").size)
        assertEquals(listOf<String?>("4.13"), admin.amounts("2027-04-01", "otcSimilarMedicines", "quarterPrice"))
    }

    @Test
    fun `UC-006 四分の一の価格が薬価に合わなければ登録できない`() {
        val admin = clinic().admin
        Masters.register(admin, "2026-06-01", "medicines" to listOf(medicine("6", price = "16.50")))
        val wrong = mapOf("medicineCode" to "6", "quarterPrice" to "5.00", "insuredPrice" to "11.50")
        val refusal = admin.refused("updateOtcSimilarMedicines", "effectiveFrom" to "2027-03-01", "rows" to listOf(wrong), select = "id")
        assertContains(refusal.reasons.single(), "四分の一")
    }

    @Test
    fun `UC-006 長期収載品の差額の二分の一を検査して登録する`() {
        val admin = clinic().admin
        Masters.register(admin, "2026-06-01", "medicines" to listOf(medicine("8", price = "100.00", more = arrayOf("isOriginalWithGeneric" to true))))
        // BR-163 の計算例の薬価
        val row = mapOf("medicineCode" to "8", "highestGenericPrice" to "49.30", "halfDifference" to "25.35", "insuredPrice" to "74.65")
        admin.refused("updateLongListedMedicines", "effectiveFrom" to "2026-06-01", "rows" to listOf(row + ("halfDifference" to "25")), select = "id")
        admin.mutate("updateLongListedMedicines", "effectiveFrom" to "2026-06-01", "rows" to listOf(row), select = "id")
        assertEquals(listOf<String?>("25.35"), admin.amounts("2026-06-01", "longListedMedicines", "halfDifference"))
    }

    @Test
    fun `UC-006 A1 OTC 薬にない効能と、該当する病名を登録する`() {
        val admin = clinic().admin
        Masters.register(
            admin, "2026-06-01", "medicines" to listOf(medicine("6", price = "16.50")),
            "diseases" to listOf(mapOf("code" to "1234567", "name" to "架空の病気")),
        )
        val id = admin.mutate(
            "updateOtcSimilarMedicines", "effectiveFrom" to "2027-03-01",
            "rows" to listOf(mapOf("medicineCode" to "6", "quarterPrice" to "4.13", "insuredPrice" to "12.37")), select = "id",
        )[0].recordId
        admin.mutate(
            "registerOtcExemptIndications", "otcSimilarMedicineId" to id,
            "indications" to listOf(mapOf("indication" to "架空の効能", "diseaseCode" to "1234567")), select = "id",
        )
        assertEquals(listOf<String?>("架空の効能"), admin.amounts("2027-03-01", "otcExemptIndications", "indication"))
    }

    @Test
    fun `UC-006 A2 期間の重なりと抜けは、対象と理由を示して断り、基準は変わらない`() {
        val admin = clinic().admin
        admin.limits("2026-06-01", limit("架空の区分1", "80000"), limit("架空の区分2", "50000"))
        val missing = admin.refused("updateCopaymentLimits", "effectiveFrom" to "2026-08-01", "rows" to listOf(limit("架空の区分1", "85000")), select = "id")
        assertEquals(listOf("70歳未満 架空の区分2：いま有効な内容が抜けています"), missing.reasons)

        val both = listOf(limit("架空の区分1", "1"), limit("架空の区分2", "1"))
        val overlap = admin.refused("updateCopaymentLimits", "effectiveFrom" to "2026-05-01", "rows" to both, select = "id")
        assertEquals(2, overlap.reasons.count { "重なります" in it })
        assertEquals(setOf<String?>("80000.00", "50000.00"), admin.amounts("2026-08-01", "copaymentLimits", "baseAmount").toSet())
    }

    @Test
    fun `UC-006 権限のない職員は基準を変えられない`() {
        val refusal = clinic().staff().refused("updateCopaymentLimits", "effectiveFrom" to "2026-08-01", "rows" to listOf(limit("架空", "1")), select = "id")
        assertEquals("FORBIDDEN", refusal.code)
    }
}
