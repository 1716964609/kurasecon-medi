package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class Uc022PriorHospitalizationsTest : KuraseconTest() {
    private val proposal = "feeStartDate reason priorDays basis"
    private val view = "hospitalization { feeStartDate startDateReason priorDays } isStartDateUnverified dayNumber"

    private fun Clinic.prior(patient: Long, from: String, to: String?, vararg more: Pair<String, Any?>) = admin.mutate(
        "registerPriorHospitalization", "patientId" to patient,
        "input" to mapOf<String, Any?>("institutionName" to "架空第二病院", "admittedOn" to from, "dischargedOn" to to, "source" to "退院証明書") + more,
        select = "id source",
    )

    private fun Clinic.propose(id: Long, vararg facts: Pair<String, Any?>) =
        admin.query("proposeStartDate", "hospitalizationId" to id, "facts" to facts.toMap(), select = proposal)

    @Test
    fun `UC-022 以前の入院を入力すると起算日と通算日数を示し、確認すると入院に反映する`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val id = clinic.plan(patient, clinic.doctor())
        // 5 月 1 日から 10 日までの 10 日間
        clinic.prior(patient, "2026-05-01", "2026-05-10", "isSpecialRelation" to true, "diseaseName" to "架空の肺炎", "feeKind" to "一般病棟入院基本料")
        val shown = clinic.propose(id)
        assertEquals(listOf("2026-05-01", "通算"), listOf(shown.text("feeStartDate"), shown.text("reason")))
        assertEquals(10, shown["priorDays"].asInt())
        clinic.admin.mutate("confirmStartDate", "hospitalizationId" to id, select = view)
        val admitted = clinic.admin.mutate("completeAdmission", "id" to id, select = view)
        assertEquals("2026-05-01", admitted["hospitalization"].text("feeStartDate"))
        assertEquals(11, admitted["dayNumber"].asInt(), "家にいた日は数えない")
    }

    @Test
    fun `UC-022 入院したことのない患者でも、患者の番号から、他院の入院を新しい順に見られる`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val select = "institutionName admittedOn dischargedOn source"
        fun shown() = clinic.admin.query("priorHospitalizations", "patientId" to patient, select = select)
        assertEquals(0, shown().size())
        clinic.prior(patient, "2026-03-01", "2026-03-10")
        clinic.prior(patient, "2026-05-01", null)
        clinic.prior(clinic.patient(), "2026-04-01", "2026-04-10")
        assertEquals(listOf<String?>("2026-05-01", "2026-03-01"), shown().texts("admittedOn"))
        assertEquals("架空第二病院", shown()[0].text("institutionName"))
        assertEquals("NOT_FOUND", clinic("別の架空病院").admin.refusedQuery("priorHospitalizations", "patientId" to patient, select = select).code)
    }

    @Test
    fun `UC-022 自院の入院履歴を表示する`() {
        val clinic = clinic()
        val patient = clinic.patient()
        clinic.admit(patient, clinic.doctor())
        val next = clinic.plan(patient, clinic.doctor(), "2026-08-01")
        val sheet = clinic.admin.query("priorHospitalizationSheet", "hospitalizationId" to next, select = "ownHospitalizations { admittedOn } priorHospitalizations { id }")
        assertEquals(listOf<String?>("2026-06-15"), sheet["ownHospitalizations"].texts("admittedOn"))
    }

    @Test
    fun `UC-022 A1 患者が説明できなければ、電話で問い合わせた内容として登録する`() {
        val clinic = clinic()
        assertEquals("電話で照会", clinic.prior(clinic.patient(), "2026-05-01", "2026-05-10", "source" to "電話で照会").text("source"))
    }

    @Test
    fun `UC-022 A2 治癒後に再び発病したときは、根拠を示して新しく数え始める`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val id = clinic.plan(patient, clinic.doctor())
        clinic.prior(patient, "2026-05-01", "2026-05-10", "isSpecialRelation" to true)
        val shown = clinic.propose(id, "isRecurrenceAfterCure" to true)
        assertEquals(listOf("2026-06-15", "治癒後の再発"), listOf(shown.text("feeStartDate"), shown.text("reason")))
        assertContains(shown["basis"][0].asString(), "治癒後")
    }

    @Test
    fun `BR-048 3 か月以上、悪性腫瘍と指定難病は 1 か月以上離れていれば、新しく数え始める`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        fun reason(discharged: String, isSerious: Boolean): String? {
            val patient = clinic.patient()
            clinic.prior(patient, "2026-01-01", discharged, "isSpecialRelation" to true)
            return clinic.propose(clinic.plan(patient, doctor), "isMalignancyOrIntractableDisease" to isSerious).text("reason")
        }
        assertEquals("３月以上の経過", reason("2026-03-15", false))
        assertEquals("通算", reason("2026-03-16", false))
        assertEquals("難病等で１月以上の経過", reason("2026-05-15", true))
        assertEquals("通算", reason("2026-05-16", true))
    }

    @Test
    fun `BR-048 間に介護老人保健施設への入所があれば、3 か月離れたとみなさない`() {
        val clinic = clinic()
        val patient = clinic.patient()
        clinic.prior(patient, "2026-01-01", "2026-01-31", "isSpecialRelation" to true)
        clinic.prior(patient, "2026-02-01", "2026-05-31", "institutionName" to "架空の老健", "feeKind" to "介護老人保健施設")
        val shown = clinic.propose(clinic.plan(patient, clinic.doctor()))
        assertEquals("2026-01-01", shown.text("feeStartDate"))
        assertEquals(31, shown["priorDays"].asInt(), "入所の日数は入れない")
    }

    @Test
    fun `BR-049 特別の関係にある医療機関だけを、同じ医療機関とみなす`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val reasons = listOf(true, false).map { isRelated ->
            val patient = clinic.patient()
            clinic.prior(patient, "2026-06-01", null, "isSpecialRelation" to isRelated)
            clinic.propose(clinic.plan(patient, doctor)).let { it.text("reason") to it["priorDays"].asInt() }
        }
        assertEquals(listOf<Pair<String?, Int>>("通算" to 14, "新規" to 0), reasons)
    }

    @Test
    fun `UC-022 確認していなければ、起算日は入院日とし、未確認の印を付ける`() {
        val clinic = clinic()
        val id = clinic.admit(clinic.patient(), clinic.doctor())
        val before = clinic.admin.query("hospitalization", "id" to id, select = view)
        assertEquals("2026-06-15", before["hospitalization"].text("feeStartDate"))
        assertEquals(true, before["isStartDateUnverified"].asBoolean())
        assertEquals(false, clinic.admin.mutate("confirmStartDate", "hospitalizationId" to id, select = view)["isStartDateUnverified"].asBoolean())
    }

    @Test
    fun `UC-022 ほかの医療機関の患者と入院には使えない`() {
        val clinic = clinic()
        val other = clinic("架空の別の病院")
        val patient = clinic.patient()
        val id = clinic.plan(patient, clinic.doctor())
        assertEquals("NOT_FOUND", other.admin.refusedQuery("priorHospitalizationSheet", "hospitalizationId" to id, select = "isStartDateUnverified").code)
        assertEquals("NOT_FOUND", other.admin.refused("confirmStartDate", "hospitalizationId" to id, select = view).code)
        val input = mapOf("institutionName" to "架空", "admittedOn" to "2026-05-01", "source" to "退院証明書")
        assertEquals("NOT_FOUND", other.admin.refused("registerPriorHospitalization", "patientId" to patient, "input" to input, select = "id").code)
    }
}
