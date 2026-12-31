package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.disease
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class Uc042MealsTest : KuraseconTest() {
    private val select = "order { id status kind startDate endDate } content { ... on MealContent { detail { startTiming endTiming specialDietKind specialDietDisease caution } diet { name } staple { name } side { name } drink { name } } }"

    private inner class Scene(val clinic: Clinic, val doctor: User) {
        val patient = clinic.patient()
        val stay = clinic.admit(patient, doctor)
        val header = mapOf<String, Any?>("hospitalizationId" to stay)
        val meal = clinic.mealInput("startTiming" to "昼")
        val diabetic = "dietItemId" to item("治療食", "糖尿食")
        fun item(category: String, name: String) = clinic.mealItem(category, name)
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
        val saved = order(diabetic, "specialDietKind" to "治療食", "specialDietDiseaseId" to disease(), "sideItemId" to item("副食", "軟菜"), "caution" to "架空の注意")
        assertEquals("未受諾" to "2026-06-15", saved["order"].let { it.text("status") to it.text("startDate") })
        assertEquals(
            listOf<String?>("昼", "治療食", "架空の糖の病気", "架空の注意", "糖尿食", "米飯", "軟菜"),
            listOf("startTiming", "specialDietKind", "specialDietDisease", "caution").map(saved["content"]["detail"]::text) + listOf("diet", "staple", "side").map { saved["content"][it].text("name") },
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
    fun `BR-106 UC-042 A1 主食、副食、経管食、飲料のどれもなければ保存できず、「なし」は選んだことにしない`(): Unit = with(scene()) {
        assertRule("BR-106", refuse("stapleItemId" to null))
        val none = listOf("stapleItemId" to "主食", "sideItemId" to "副食", "tubeItemId" to "経管食", "drinkItemId" to "飲料").map { (field, category) -> field to item(category, "なし") }.toTypedArray()
        assertRule("BR-106", refuse(*none, "caution" to "架空の注意"))
        for ((field, id) in listOf("sideItemId" to item("副食", "常菜"), "tubeItemId" to item("経管食", "院内の経管食"), "drinkItemId" to item("飲料", "牛乳"))) order(*none, field to id)
    }

    @Test
    fun `BR-263 UC-042 A3 「治療食」の特別食加算は、対象の治療食を選んだときだけ選べる`(): Unit = with(scene()) {
        val addition = arrayOf<Pair<String, Any?>>("specialDietKind" to "治療食", "specialDietDiseaseId" to disease())
        assertRule("BR-263", refuse(*addition))
        assertRule("BR-263", refuse(*addition, "dietItemId" to item("治療食", "なし")))
        val refusal = refuse(*addition, "dietItemId" to item("治療食", "減塩食"))
        assertRule("BR-263", refusal)
        assertContains(refusal.reasons.single(), "減塩食")
        order("dietItemId" to item("治療食", "減塩食"))
        order(*addition, diabetic)
        val tube = arrayOf<Pair<String, Any?>>("stapleItemId" to null, "tubeItemId" to item("経管食", "市販の流動食"), "isOnlyTubeProduct" to true)
        assertRule("BR-263", refuse(*addition, diabetic, *tube))
        order(*tube, "stapleItemId" to item("主食", "なし"))
        refuse(*tube, "stapleItemId" to item("主食", "米飯"))
        order("specialDietKind" to "要嚥下調整食", addition[1], "sideItemId" to item("副食", "嚥下調整食"))
    }

    @Test
    fun `UC-042 項目は、同じ区分の、開始日に使えるものだけを選べる`(): Unit = with(scene()) {
        assertContains(refuse("sideItemId" to item("主食", "全粥")).reasons.single(), "副食の項目ではありません")
        val bread = item("主食", "パン")
        clinic.admin.mutate("endMealItem", "id" to bread, "lastDay" to "2026-06-14", select = "id")
        assertContains(refuse("stapleItemId" to bread).reasons.single(), "使えません")
        val foreign = clinic("ほかの架空病院").mealItem("主食", "米飯")
        assertEquals("NOT_FOUND", refuse("stapleItemId" to foreign).code)
    }

    @Test
    fun `BR-252 項目の名称を変えると、前に出した食事の表示も変わる`(): Unit = with(scene()) {
        val order = order()["order"].recordId
        clinic.admin.mutate("updateMealItem", "id" to item("主食", "米飯"), "input" to mapOf("name" to "架空のご飯"), select = "id")
        assertEquals("架空のご飯", doctor.query("order", "id" to order, select = select)["content"]["staple"].text("name"))
    }

    @Test
    fun `BR-107 特別食加算は 2 種類で、要嚥下調整食は 2026 年 6 月 1 日以降に始まる食事だけで選べる`(): Unit = with(scene()) {
        val special = arrayOf<Pair<String, Any?>>("specialDietKind" to "要嚥下調整食", "specialDietDiseaseId" to disease())
        assertEquals("要嚥下調整食", order(*special)["content"]["detail"].text("specialDietKind"))
        val earlier = mapOf<String, Any?>("hospitalizationId" to clinic.admit(clinic.patient(), doctor, "2026-05-31"))
        val old = arrayOf<Pair<String, Any?>>("specialDietKind" to "要嚥下調整食", "specialDietDiseaseId" to disease(clinic.patient()))
        assertRule("BR-107", refuse(*old, header = earlier + ("startDate" to "2026-05-31")))
        assertContains(refuse(diabetic, "specialDietKind" to "治療食").reasons.single(), "傷病名")
        assertContains(refuse(diabetic, "specialDietKind" to "治療食", "specialDietDiseaseId" to disease(clinic.patient())).reasons.single(), "ほかの患者")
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
