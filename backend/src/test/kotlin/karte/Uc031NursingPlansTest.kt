package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertEquals

/** 看護問題と計画は、すべて架空のもの */
class Uc031NursingPlansTest : KuraseconTest() {
    private val select = "plan { id plan startedAt endedAt endReason } problem { largeItem middleItem smallItem }"

    private fun Clinic.problem(): Long = admin.mutate(
        "registerNursingProblem",
        "input" to mapOf("largeItem" to "栄養", "middleItem" to "食事", "smallItem" to "架空の食欲低下", "template" to "架空のひな型：食事の量を観察する"), select = "id",
    ).recordId

    private fun User.start(patient: Long, problem: Long, plan: String? = null) =
        mutate("registerNursingPlan", "patientId" to patient, "input" to mapOf("nursingProblemId" to problem, "plan" to plan), select = select)["plan"]
    private fun User.plan(patient: Long) = query("nursingPlans", "patientId" to patient, select = select)[0]

    @Test
    fun `UC-031 看護問題を選ぶとひな型の文章が入り、直して保存した計画を、すべての看護師が見られる`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val nurse = clinic.staff(occupation = "看護師")
        val id = nurse.start(patient, clinic.problem()).recordId
        assertEquals("架空のひな型：食事の量を観察する", nurse.plan(patient)["plan"].text("plan"))
        nurse.mutate("updateNursingPlan", "id" to id, "plan" to "毎食、食事の量を観察する", select = select)
        val seen = clinic.staff(occupation = "看護師").plan(patient)
        assertEquals(listOf("毎食、食事の量を観察する", "2026-06-15T09:00+09:00"), listOf("plan", "startedAt").map(seen["plan"]::text))
        assertEquals(listOf("栄養", "食事", "架空の食欲低下"), listOf("largeItem", "middleItem", "smallItem").map(seen["problem"]::text))
    }

    @Test
    fun `UC-031 A1 終了日時と理由を入れて、計画を終了する`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val id = clinic.admin.start(patient, clinic.problem()).recordId
        clinic.admin.refused("endNursingPlan", "id" to id, "reason" to "", select = select)
        clinic.admin.refused("endNursingPlan", "id" to id, "reason" to "解決", "endedAt" to "2026-06-14T09:00:00+09:00", select = select)
        assertEquals(null, clinic.admin.plan(patient)["plan"].text("endedAt"), "計画は変わらない")
        at("2026-06-20T10:00")
        clinic.admin.mutate("endNursingPlan", "id" to id, "reason" to "食事を全量とれた", "endedAt" to "2026-06-19T18:00:00+09:00", select = select)
        val ended = clinic.admin.plan(patient)["plan"]
        assertEquals(listOf("2026-06-19T18:00+09:00", "食事を全量とれた"), listOf("endedAt", "endReason").map(ended::text))
        clinic.admin.refused("updateNursingPlan", "id" to id, "plan" to "変更", select = select)
    }

    @Test
    fun `UC-031 A2 終了した計画を再開すると、終了日時と理由が消える`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val id = clinic.admin.start(patient, clinic.problem()).recordId
        clinic.admin.mutate("endNursingPlan", "id" to id, "reason" to "解決", select = select)
        clinic.admin.mutate("reopenNursingPlan", "id" to id, select = select)
        val plan = clinic.admin.plan(patient)["plan"]
        assertEquals(listOf(null, null, "2026-06-15T09:00+09:00"), listOf("endedAt", "endReason", "startedAt").map(plan::text))
    }

    @Test
    fun `BR-072 患者に使用済みの看護問題は、改名も削除もできない`() {
        val clinic = clinic()
        val problem = clinic.problem()
        val rename = mapOf("largeItem" to "別の名前")
        clinic.admin.mutate("updateNursingProblem", "id" to problem, "input" to rename, select = "id")
        clinic.admin.start(clinic.patient(), problem, "架空の計画")
        assertRule("BR-072", clinic.admin.refused("updateNursingProblem", "id" to problem, "input" to rename, select = "id"))
        assertRule("BR-072", clinic.admin.refused("removeNursingProblem", "id" to problem))
        assertEquals(1, clinic.admin.query("nursingProblems", select = "id").size())
    }

    @Test
    fun `UC-031 ほかの医療機関の看護計画は見えず、変えられない`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val problem = clinic.problem()
        val id = clinic.admin.start(patient, problem).recordId
        val other = clinic("別の架空病院")
        assertEquals("NOT_FOUND", other.admin.refusedQuery("nursingPlans", "patientId" to patient, select = select).code)
        assertEquals("NOT_FOUND", other.admin.refused("endNursingPlan", "id" to id, "reason" to "解決", select = select).code)
        val input = mapOf("nursingProblemId" to problem, "plan" to "架空")
        assertEquals("NOT_FOUND", other.admin.refused("registerNursingPlan", "patientId" to other.patient(), "input" to input, select = select).code)
    }
}
