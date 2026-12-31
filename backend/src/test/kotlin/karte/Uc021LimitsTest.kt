package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertEquals

class Uc021LimitsTest : KuraseconTest() {
    private val select = "currentCeilingAmount { incomeCategory isMultipleApplicable isLongTerm } isBurdenZero careCertification careInsurances { careLevel }"

    private fun User.limits(patient: Long, on: String = "2026-06-15") = query("patientLimits", "patientId" to patient, "on" to on, select = select)

    private fun User.ceiling(patient: Long, vararg input: Pair<String, Any?>) =
        mutate("saveCeilingAmount", "patientId" to patient, "input" to mapOf("incomeCategory" to "区分ウ", *input), select = "id").recordId

    @Test
    fun `UC-021 限度額認定を登録すると、その期間の計算に使う`() {
        val clinic = clinic()
        val patient = clinic.patient()
        clinic.admin.ceiling(patient, "validFrom" to "2026-06-01", "validTo" to "2026-07-31", "isLongTerm" to true)
        assertEquals("区分ウ", clinic.admin.limits(patient)["currentCeilingAmount"].text("incomeCategory"))
        assertEquals(true, clinic.admin.limits(patient, "2026-08-01")["currentCeilingAmount"].isNull)
    }

    @Test
    fun `BR-045 UC-021 A1 多数回該当は、該当した月から別の 1 件として登録する`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val first = clinic.admin.ceiling(patient, "validFrom" to "2026-04-01")
        val ended = mapOf("incomeCategory" to "区分ウ", "validFrom" to "2026-04-01", "validTo" to "2026-06-30")
        clinic.admin.mutate("saveCeilingAmount", "patientId" to patient, "id" to first, "input" to ended, select = "id")
        clinic.admin.ceiling(patient, "validFrom" to "2026-07-01", "isMultipleApplicable" to true, "highCostCount" to 3)
        val flags = listOf("2026-06-30", "2026-07-01").map { clinic.admin.limits(patient, it)["currentCeilingAmount"]["isMultipleApplicable"].asBoolean() }
        assertEquals(listOf(false, true), flags)
    }

    @Test
    fun `BR-045 住民税非課税Ⅱの多数回該当は、2026-08-01 から登録できる`() {
        val clinic = clinic()
        val patient = clinic.patient(birthDate = "1950-01-01")
        val input = mapOf("incomeCategory" to "住民税非課税Ⅱ", "isMultipleApplicable" to true, "validFrom" to "2026-07-01")
        assertRule("BR-045", clinic.admin.refused("saveCeilingAmount", "patientId" to patient, "input" to input, select = "id"))
        clinic.admin.mutate("saveCeilingAmount", "patientId" to patient, "input" to input + ("validFrom" to "2026-08-01"), select = "id")
    }

    @Test
    fun `UC-021 A2 期間が重なる、または終了日が開始日より前なら保存できない`() {
        val clinic = clinic()
        val patient = clinic.patient()
        clinic.admin.ceiling(patient, "validFrom" to "2026-06-01")
        fun refuse(from: String, to: String?) = clinic.admin.refused(
            "saveCeilingAmount", "patientId" to patient, "input" to mapOf("incomeCategory" to "区分エ", "validFrom" to from, "validTo" to to), select = "id",
        )
        refuse("2026-07-01", null)
        refuse("2026-05-01", "2026-04-01")
        assertEquals("区分ウ", clinic.admin.limits(patient)["currentCeilingAmount"].text("incomeCategory"))
    }

    @Test
    fun `BR-046 免除と支払猶予は 0 円として計算し、減額は自動では計算しない`() {
        val clinic = clinic()
        val result = listOf("免除", "支払猶予", "減額").map { kind ->
            val patient = clinic.patient()
            val input = mapOf("kind" to kind, "validFrom" to "2026-06-01", "validTo" to "2026-06-30")
            clinic.admin.mutate("saveBurdenExemption", "patientId" to patient, "input" to input, select = "id")
            assertEquals(false, clinic.admin.limits(patient, "2026-07-01")["isBurdenZero"].asBoolean())
            clinic.admin.limits(patient)["isBurdenZero"].asBoolean()
        }
        assertEquals(listOf(true, true, false), result)
    }

    @Test
    fun `BR-047 介護保険は登録だけを行う。40 歳以上で登録がなければ不明とする`() {
        val clinic = clinic()
        val patient = clinic.patient(birthDate = "1950-01-01")
        assertEquals("不明", clinic.admin.limits(patient).text("careCertification"))
        assertEquals(null, clinic.admin.limits(clinic.patient(birthDate = "2000-01-01")).text("careCertification"))
        val input = mapOf("careLevel" to "要介護2", "certificationStatus" to "有", "validFrom" to "2026-06-01")
        clinic.admin.mutate("saveCareInsurance", "patientId" to patient, "input" to input, select = "id")
        assertEquals("有", clinic.admin.limits(patient).text("careCertification"))
        assertEquals(0, clinic.admin.query("insuranceCombinations", "patientId" to patient, select = "id").size(), "会計の組合せには入らない")
    }

    @Test
    fun `UC-021 ほかの医療機関の患者には登録できず、内容も見えない`() {
        val patient = clinic().patient()
        val other = clinic("別の架空病院").admin
        assertEquals("NOT_FOUND", other.refusedQuery("patientLimits", "patientId" to patient, select = select).code)
        val input = mapOf("kind" to "免除", "validFrom" to "2026-06-01")
        assertEquals("NOT_FOUND", other.refused("saveBurdenExemption", "patientId" to patient, "input" to input, select = "id").code)
    }
}
