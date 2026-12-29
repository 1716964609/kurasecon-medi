package com.sunlightjetrans.henrypoc.order

import com.sunlightjetrans.henrypoc.Clinic
import com.sunlightjetrans.henrypoc.HenryTest
import com.sunlightjetrans.henrypoc.Masters
import com.sunlightjetrans.henrypoc.Masters.disease
import com.sunlightjetrans.henrypoc.User
import com.sunlightjetrans.henrypoc.recordId
import com.sunlightjetrans.henrypoc.rows
import com.sunlightjetrans.henrypoc.text
import com.sunlightjetrans.henrypoc.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class Uc042MealsTest : HenryTest() {
    private val select = "order { id status kind startDate endDate } content { ... on MealContent { detail { startTiming endTiming dietType specialDietKind specialDietDisease stapleFood sideDish caution } } }"

    private inner class Scene(val clinic: Clinic, val doctor: User) {
        val patient = clinic.patient()
        val stay = clinic.admit(patient, doctor)
        val header = mapOf<String, Any?>("hospitalizationId" to stay)
        val meal = mapOf<String, Any?>("startTiming" to "昼", "stapleFood" to "架空の米飯")
        fun order(vararg more: Pair<String, Any?>, header: Map<String, Any?> = this.header) = doctor.mutate("orderMeal", "header" to header, "input" to meal + more, select = select)
        fun refuse(vararg more: Pair<String, Any?>, header: Map<String, Any?> = this.header, user: User = doctor) =
            user.refused("orderMeal", "header" to header, "input" to meal + more, select = select)
        fun end(order: Long) = doctor.query("order", "id" to order, select = select).let { it["order"].text("endDate") to it["content"]["detail"].text("endTiming") }
        fun disease(patient: Long = this.patient) = doctor.mutate(
            "registerPatientDisease", "patientId" to patient, "input" to mapOf("diseaseCode" to "8000001", "startDate" to "2026-05-01", "scope" to "入院"), select = "disease { id }",
        )["disease"].recordId
    }

    private fun scene(): Scene = clinic().let {
        Masters.register(it.admin, "2026-06-01", "diseases" to listOf(disease("8000001", "架空の糖の病気")))
        Scene(it, it.doctor())
    }

    @Test
    fun `UC-042 始める食事、内容、特別食加算と傷病名、注意事項を入れて出すと、栄養科に示される`(): Unit = with(scene()) {
        val saved = order("dietType" to "架空の治療食", "specialDietKind" to "治療食", "specialDietDiseaseId" to disease(), "sideDish" to "架空の軟菜", "caution" to "架空の注意")
        assertEquals("未受諾" to "2026-06-15", saved["order"].let { it.text("status") to it.text("startDate") })
        assertEquals(
            listOf<String?>("昼", "架空の治療食", "治療食", "架空の糖の病気", "架空の軟菜", "架空の注意"),
            listOf("startTiming", "dietType", "specialDietKind", "specialDietDisease", "sideDish", "caution").map(saved["content"]["detail"]::text),
        )
        val requests = clinic.staff(occupation = "管理栄養士").query("orderRequests", "kinds" to listOf("食事"), "statuses" to listOf("未受諾"), select = "wardName request { order { id } }").rows
        assertEquals(listOf(saved["order"].recordId to "架空病棟"), requests.map { it["request"]["order"].recordId to it.text("wardName") })
    }

    @Test
    fun `UC-042 入院予定の患者にも出せるが、入院日より前と外来では出せない`(): Unit = with(scene()) {
        val planned = clinic.plan(clinic.patient(), doctor, "2026-06-20")
        order(header = mapOf("hospitalizationId" to planned, "startDate" to "2026-06-20"))
        refuse(header = mapOf("hospitalizationId" to planned, "startDate" to "2026-06-19"))
        assertContains(refuse(header = mapOf("sessionId" to clinic.session(clinic.patient(), doctor))).reasons.single(), "入院")
    }

    @Test
    fun `BR-106 UC-042 A1 主食、副食、経管食、飲料のどれもなければ保存できない`(): Unit = with(scene()) {
        assertRule("BR-106", refuse("stapleFood" to null))
        assertRule("BR-106", refuse("stapleFood" to " ", "caution" to "架空の注意"))
        for (field in listOf("sideDish", "tubeFeeding", "drink")) order("stapleFood" to null, field to "架空の品")
    }

    @Test
    fun `BR-107 特別食加算は 2 種類で、要嚥下調整食は 2026 年 6 月 1 日以降に始まる食事だけで選べる`(): Unit = with(scene()) {
        val special = arrayOf<Pair<String, Any?>>("specialDietKind" to "要嚥下調整食", "specialDietDiseaseId" to disease())
        assertEquals("要嚥下調整食", order(*special)["content"]["detail"].text("specialDietKind"))
        val earlier = mapOf<String, Any?>("hospitalizationId" to clinic.admit(clinic.patient(), doctor, "2026-05-31"))
        val old = arrayOf<Pair<String, Any?>>("specialDietKind" to "要嚥下調整食", "specialDietDiseaseId" to disease(clinic.patient()))
        assertRule("BR-107", refuse(*old, header = earlier + ("startDate" to "2026-05-31")))
        assertContains(refuse("specialDietKind" to "治療食").reasons.single(), "傷病名")
        assertContains(refuse("specialDietKind" to "治療食", "specialDietDiseaseId" to disease(clinic.patient())).reasons.single(), "ほかの患者")
    }

    @Test
    fun `BR-054 BR-108 UC-042 A2 退院すると退院日の夕食で終わり、退院を取り消すと終了日は未設定に戻る`(): Unit = with(scene()) {
        val open = order()["order"].recordId
        val ended = order("endDate" to "2026-06-16", "endTiming" to "朝")["order"].recordId
        val later = order("endDate" to "2026-06-30", "endTiming" to "昼")["order"].recordId
        at("2026-06-20T10:00")
        clinic.admin.mutate("planDischarge", "hospitalizationId" to stay, "plannedOn" to "2026-06-20", select = "hospitalization { id }")
        drainQueue()
        assertEquals(null to null, end(open), "退院予定では止めない")
        clinic.admin.mutate("completeDischarge", "hospitalizationId" to stay, "dischargeDestination" to "自宅", select = "hospitalization { id }")
        drainQueue()
        assertEquals(listOf("2026-06-20" to "夕", "2026-06-16" to "朝", "2026-06-20" to "夕"), listOf(open, ended, later).map(::end))
        clinic.admin.mutate("cancelDischarge", "hospitalizationId" to stay, select = "hospitalization { id }")
        drainQueue()
        assertEquals(listOf(null to null, "2026-06-16" to "朝", null to null), listOf(open, ended, later).map(::end))
    }

    @Test
    fun `UC-042 終わりの食事は、始まりの食事より前にできない`(): Unit = with(scene()) {
        refuse("endDate" to "2026-06-15", "endTiming" to "朝")
        refuse("endDate" to "2026-06-15")
        order("endDate" to "2026-06-15", "endTiming" to "昼")
    }

    @Test
    fun `BR-224 食事では、食品のアレルギーと「未確認」であることを示す`(): Unit = with(scene()) {
        for ((category, name) in listOf("食品" to "架空の卵", "薬剤" to "架空の薬")) {
            val allergy = mapOf("category" to category, "name" to name, "startedOn" to "2026-06-01")
            clinic.admin.mutate("registerPatientAllergy", "patientId" to patient, "input" to allergy, select = "allergies { id }")
        }
        val shown = doctor.query("allergiesForOrder", "patientId" to patient, "kind" to "食事", select = "active { name } isUnconfirmed")
        assertEquals(listOf<String?>("架空の卵"), shown["active"].texts("name"))
        assertEquals("true", shown.text("isUnconfirmed"))
    }

    @Test
    fun `UC-042 ほかの医療機関の食事は見えず、患者も使えない`(): Unit = with(scene()) {
        val order = order()["order"].recordId
        val stranger = clinic("別の架空病院").doctor()
        assertEquals("NOT_FOUND", refuse(user = stranger).code)
        assertEquals("NOT_FOUND", stranger.refusedQuery("order", "id" to order, select = "order { id }").code)
    }
}
