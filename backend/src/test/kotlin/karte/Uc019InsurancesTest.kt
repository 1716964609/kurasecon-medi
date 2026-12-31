package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class Uc019InsurancesTest : KuraseconTest() {
    private val select = "insurance { id burdenRate } warnings isClaimable"

    private fun User.rateOn(patient: Long, on: String) =
        query("patientInsurances", "patientId" to patient, "on" to on, select = "current { burdenRate }")["current"]["burdenRate"].asInt()

    private fun User.combinations(patient: Long, on: String = "2026-06-15") =
        query("insuranceCombinations", "patientId" to patient, "on" to on, select = "name").texts("name")

    @Test
    fun `UC-019 医療保険を登録すると、会計で選べる保険組合せができる`() {
        val clinic = clinic()
        val patient = clinic.patient()
        assertEquals(emptyList(), clinic.admin.combinations(patient))
        clinic.insurance(patient)
        assertEquals(setOf<String?>("自費", "協会"), clinic.admin.combinations(patient).toSet())
        assertEquals(listOf<String?>("自費"), clinic.admin.combinations(patient, "2026-03-31"), "保険の期間の外では選べない")
    }

    @Test
    fun `UC-019 A1 労災かどうかが決まらなくても登録し、後で番号を補うか、健康保険に戻す`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val clerk = clinic.staff()
        val id = clerk.mutate("registerAccidentInsurance", "patientId" to patient, "input" to mapOf("kind" to "短期給付"), select = "id").recordId
        assertContains(clerk.combinations(patient), "労災")
        val input = mapOf("kind" to "短期給付", "laborInsuranceNumber" to "99999999999999", "accidentType" to "業務災害", "injuredOn" to "2026-06-14")
        assertEquals("業務災害", clerk.mutate("updateAccidentInsurance", "id" to id, "input" to input, select = "accidentType").text("accidentType"))
        clerk.mutate("removeAccidentInsurance", "id" to id)
        assertEquals(listOf<String?>("自費"), clerk.combinations(patient))
    }

    @Test
    fun `UC-019 A2 特別療養費は 10 割で計算し、レセプトには含めない`() {
        val clinic = clinic()
        val input = clinic.insuranceInput(3, "insuranceSystem" to "国保（特別療養費）", "insurerNumber" to "12345674")
        val saved = clinic.admin.mutate("registerHealthInsurance", "patientId" to clinic.patient(), "input" to input, select = select)
        assertEquals(10, saved["insurance"]["burdenRate"].asInt())
        assertEquals(false, saved["isClaimable"].asBoolean())
    }

    @Test
    fun `UC-019 A3 期間が重なる、または終了日が開始日より前なら保存できない`() {
        val clinic = clinic()
        val patient = clinic.patient()
        clinic.insurance(patient, 3, "validTo" to "2026-06-30")
        for (input in listOf(clinic.insuranceInput(3, "validFrom" to "2026-06-30"), clinic.insuranceInput(3, "validFrom" to "2026-08-01", "validTo" to "2026-07-01"))) {
            clinic.admin.refused("registerHealthInsurance", "patientId" to patient, "input" to input, select = select)
        }
        clinic.insurance(patient, 3, "validFrom" to "2026-07-01")
    }

    @Test
    fun `UC-019 A4 番号の桁数や検証番号が合わなければ知らせるが、保存はできる`() {
        val clinic = clinic()
        fun warnings(number: String) = clinic.admin.mutate(
            "registerHealthInsurance", "patientId" to clinic.patient(), "input" to clinic.insuranceInput(3, "insurerNumber" to number), select = select,
        )["warnings"].rows.map { it.asString() }
        assertEquals(emptyList(), warnings("99999997"))
        assertContains(warnings("99999998").single(), "検証番号")
        assertContains(warnings("9999").single(), "桁")
    }

    @Test
    fun `BR-037 6 歳になると 2 割から 3 割に、70 歳になった翌月に 3 割から 2 割に変わる`() {
        val clinic = clinic()
        val child = clinic.patient(birthDate = "2020-06-15").also { clinic.insurance(it, 2) }
        assertEquals(listOf(2, 3), listOf("2026-06-30", "2026-07-01").map { clinic.admin.rateOn(child, it) })
        val elder = clinic.patient(birthDate = "1956-07-01").also { clinic.insurance(it, 3) }
        // 誕生日の前日の 6 月 30 日に 70 歳になるので、7 月から変わる（BR-027）
        assertEquals(listOf(3, 2), listOf("2026-06-30", "2026-07-01").map { clinic.admin.rateOn(elder, it) })
    }

    @Test
    fun `BR-037 所得の高い 70 歳以上の患者は手動で 3 割にし、過去の割合は変わらない`() {
        val clinic = clinic()
        val patient = clinic.patient(birthDate = "1956-05-10")
        val id = clinic.insurance(patient, 3)
        clinic.admin.mutate("changeBurdenRate", "id" to id, "effectiveFrom" to "2026-08-01", "burdenRate" to 3, select = select)
        assertEquals(listOf(3, 2, 3), listOf("2026-05-31", "2026-07-31", "2026-08-01").map { clinic.admin.rateOn(patient, it) })
    }

    @Test
    fun `BR-038 75 歳になっても後期高齢者の保険に変わっていなければ知らせる`() {
        val clinic = clinic()
        fun notices(patient: Long, on: String) = clinic.admin.query("patientInsurances", "patientId" to patient, "on" to on, select = "notices")["notices"].size()
        val patient = clinic.patient(birthDate = "1951-06-20").also { clinic.insurance(it) }
        assertEquals(listOf(0, 1), listOf(notices(patient, "2026-06-18"), notices(patient, "2026-06-19")))
        val moved = clinic.patient(birthDate = "1951-06-20").also { clinic.insurance(it, 1, "insuranceSystem" to "後期高齢者") }
        assertEquals(0, notices(moved, "2026-06-20"))
    }

    @Test
    fun `BR-039 末尾の桁は、右から 2 と 1 を交互に掛け、各位の数を足し合わせて求める`() {
        // 1234567 → 7×2=14(1+4)、6、5×2=10(1+0)、4、3×2=6、2、1×2=2 の合計 26 → 30－26＝4
        assertEquals(4, CheckDigit.of("1234567"))
        // 各桁が 9 → 9×2=18(1+8)=9 と 9 が 7 桁で 63 → 70－63＝7
        assertEquals(7, CheckDigit.of("9999999"))
        assertEquals(0, CheckDigit.of("0000000"))
    }

    @Test
    fun `UC-019 ほかの医療機関の患者の保険は見えず、登録もできない`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val id = clinic.insurance(patient)
        val other = clinic("別の架空病院")
        assertEquals("NOT_FOUND", other.admin.refusedQuery("patientInsurances", "patientId" to patient, select = "notices").code)
        assertEquals("NOT_FOUND", other.admin.refused("registerHealthInsurance", "patientId" to patient, "input" to other.insuranceInput(), select = select).code)
        assertEquals("NOT_FOUND", other.admin.refused("updateHealthInsurance", "id" to id, "input" to other.insuranceInput(), select = select).code)
    }
}
