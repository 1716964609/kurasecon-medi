package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import tools.jackson.databind.JsonNode

/**
 * 平均在院日数の式、一時的な変動、変更の届出の時期は、保医発 0305 第 7 号（令和 8 年 3 月 5 日）の第 3 と、別添 6 の別紙 4 による。
 * https://kouseikyoku.mhlw.go.jp/kyushu/000456074.pdf
 * 施設基準と基準値は、すべて架空のもの
 */
class Uc055FacilityCriteriaChecksTest : KuraseconTest() {
    private val select = "standard { id } mark tasks { kind dueOn graceUntil } " +
        "criteria { criterion { id name } mark isUnconfirmed isAutomatic margin unmetMonths toleratedMonths changeDueOn changeEffectiveFrom result { yearMonth numerator denominator value judgement decision } }"

    private inner class Scene(threshold: String = "20", formula: String = "架空の紹介率", comparison: String = "以上", tolerance: Int? = 3, period: String = "直近１月", rounding: String = "なし") {
        val clinic = clinic()
        val clerk = clinic.staff()
        val doctor = clinic.doctor()
        val ward = clinic.ward("架空の病棟")
        val room = clinic.room(ward, "201")
        val standard = file("架空急性")
        val criterion = criterion("架空急性", formula, threshold, comparison, tolerance, period, rounding)

        fun file(notation: String, vararg more: Pair<String, Any?>) = clinic.admin.mutate(
            "registerAcceptedStandard",
            "input" to mapOf("name" to "架空の$notation", "notation" to notation, "wardId" to ward, "acceptanceNumber" to "架空1", "acceptedOn" to "2026-03-20", "validFrom" to "2026-04-01") + more, select = "id",
        ).recordId
        fun criterion(notation: String, formula: String, threshold: String, comparison: String = "以上", tolerance: Int? = 3, period: String = "直近１月", rounding: String = "なし") = clinic.admin.mutate(
            "registerFacilityCriterion", "input" to mapOf(
                "notation" to notation, "name" to "架空の条件", "formula" to "$formula\n分子÷分母", "periodType" to period, "threshold" to threshold, "comparison" to comparison,
                "toleranceMonths" to tolerance, "rounding" to rounding, "effectiveFrom" to "2026-04-01",
            ), select = "id",
        ).recordId
        fun statuses(month: String? = null, by: User = clerk) = by.query("facilityCriteriaStatus", "yearMonth" to month, select = select).rows
        fun status(month: String? = null, of: Long = standard) = statuses(month).single { it["standard"].recordId == of }
        fun only(month: String? = null): JsonNode = status(month)["criteria"].rows.single()
        fun enter(month: String, numerator: String, denominator: String = "100", standardId: Long = standard, criterionId: Long = criterion) =
            clerk.mutate("enterCriterionResult", "facilityStandardId" to standardId, "facilityCriterionId" to criterionId, "yearMonth" to month, "numerator" to numerator, "denominator" to denominator, select = "value judgement")
        fun decide(month: String, decision: String) =
            clerk.mutate("decideFacilityCriterion", "facilityStandardId" to standard, "facilityCriterionId" to criterion, "yearMonth" to month, "decision" to decision, select = "decision")
        fun change(submittedOn: String, month: String = "2026-06") = clinic.admin.mutate(
            "submitFacilityChange", "facilityStandardId" to standard, "yearMonth" to month, "submittedOn" to submittedOn, "replacement" to mapOf("name" to "架空の低い入院料", "notation" to "架空急性２"),
            "formNumber" to "架空様式", select = "ended { id validTo } replacement { id status validFrom } stopped { id suspendedFrom }",
        )
        fun discharge(stay: Long, on: String) {
            clinic.admin.mutate("planDischarge", "hospitalizationId" to stay, "plannedOn" to on, select = "hospitalization { id }")
            clinic.admin.mutate("completeDischarge", "hospitalizationId" to stay, "dischargedOn" to on, "dischargeDestination" to "自宅", select = "hospitalization { id }")
        }
    }

    @Test
    fun `UC-055 毎月 1 日に前の月の実績を計算し、職員は色の印と余裕を見て対応を選ぶ`(): Unit = with(Scene("5", "平均在院日数", "以下", period = "直近３月", rounding = "切上げ")) {
        at("2026-06-20T09:00")
        val short = clinic.admit(clinic.patient(), doctor, "2026-06-10", "wardId" to ward, "roomId" to room)
        discharge(short, "2026-06-14")
        val sameDay = clinic.admit(clinic.patient(), doctor, "2026-06-15", "wardId" to ward, "roomId" to room)
        discharge(sameDay, "2026-06-15")
        clinic.admit(clinic.patient(), doctor, "2026-06-19", "wardId" to ward, "roomId" to room)
        at("2026-07-01T00:10")
        runSchedules()
        // 在院 4 日＋入退院が同じ日の 1 日＋6/19～6/30 の 12 日＝17。（新入棟 3＋新退棟 2）÷2＝2.5。17÷2.5＝6.8 を切り上げて 7
        val shown = only()
        assertEquals(listOf<String?>("2026-06", "17.00", "2.50", "7.000", "不適合"), listOf("yearMonth", "numerator", "denominator", "value", "judgement").map(shown["result"]::text))
        assertEquals("赤" to "-2.000", shown.text("mark") to shown.text("margin"))
        assertEquals("true" to "赤", shown.text("isAutomatic") to status().text("mark"))
        assertEquals("2026-07-31" to "2026-08-01", shown.text("changeDueOn") to shown.text("changeEffectiveFrom"))
        decide("2026-06", "改善")
        assertEquals("改善", only()["result"].text("decision"))
        assertEquals(listOf<Pair<String?, String?>>("変更届" to "2026-07-31"), status()["tasks"].rows.map { it.text("kind") to it.text("dueOn") })
        // 同じ月には、もう一度始まらない。選んだ対応は、計算し直しても残る
        runSchedules()
        clerk.mutate("recalculateFacilityCriteria", "yearMonth" to "2026-06", select = "mark")
        assertEquals("改善", only()["result"].text("decision"))
        clerk.refused("enterCriterionResult", "facilityStandardId" to standard, "facilityCriterionId" to criterion, "yearMonth" to "2026-06", "numerator" to "1", "denominator" to "1", select = "id")
    }

    @Test
    fun `UC-055 平均在院日数は、病棟を移った日を移った先で数え、同じ入院の再入棟を数えない`(): Unit = with(Scene("5", "平均在院日数", "以下", period = "直近３月", rounding = "切上げ")) {
        val other = clinic.ward("架空の別の病棟")
        val otherRoom = clinic.room(other, "301")
        val stay = clinic.admit(clinic.patient(), doctor, "2026-06-01", "wardId" to ward, "roomId" to room)
        fun move(on: String, toWard: Long, toRoom: Long) {
            at("${on}T10:00")
            val plan = clinic.admin.mutate("planTransfer", "hospitalizationId" to stay, "input" to mapOf("movedAt" to "${on}T10:00:00+09:00", "wardId" to toWard, "roomId" to toRoom), select = "id").recordId
            clinic.admin.mutate("completeTransfer", "id" to plan, select = "hospitalization { id }")
        }
        move("2026-06-05", other, otherRoom)
        move("2026-06-10", ward, room)
        at("2026-06-12T10:00")
        discharge(stay, "2026-06-12")
        at("2026-07-01T09:00")
        runSchedules()
        // 6/1～4 の 4 日と 6/10・11 の 2 日。入棟と退棟は 1 回ずつ
        assertEquals("6.00" to "1.00", only()["result"].let { it.text("numerator") to it.text("denominator") })
    }

    @Test
    fun `UC-055 失敗したときのとおり、結果がない月は前月の状態を引き継ぎ、未確認の印を付ける`(): Unit = with(Scene()) {
        at("2026-07-10T09:00")
        enter("2026-05", "25")
        val shown = only("2026-06")
        assertEquals("灰" to "true", shown.text("mark") to shown.text("isUnconfirmed"))
        assertEquals("2026-05" to "25.000", shown["result"].let { it.text("yearMonth") to it.text("value") })
        enter("2026-06", "30")
        assertEquals("緑" to "false", only("2026-06").let { it.text("mark") to it.text("isUnconfirmed") })
        clerk.refused("enterCriterionResult", "facilityStandardId" to standard, "facilityCriterionId" to criterion, "yearMonth" to "2026-08", "numerator" to "1", "denominator" to "1", select = "id")
        clerk.refused("decideFacilityCriterion", "facilityStandardId" to standard, "facilityCriterionId" to criterion, "yearMonth" to "2026-07", "decision" to "改善", select = "id")
    }

    @Test
    fun `BR-140 UC-055 A1 1 割以内なら 3 か月まで一時的変動とし、何か月目かを数え、4 か月目は不適合にする`(): Unit = with(Scene("20")) {
        at("2026-12-10T09:00")
        for (month in listOf("2026-06", "2026-07", "2026-08", "2026-09")) enter(month, "18")
        val seen = listOf("2026-06", "2026-07", "2026-08", "2026-09").map { only(it).let { c -> "${c.text("mark")}${c.text("unmetMonths")}" } }
        assertEquals(listOf("黄1", "黄2", "黄3", "赤4"), seen)
        // 7 月に対応を選んでも、認められる 8 月までは待てる。9 月も満たさなければ、10 月末までに届け出る
        assertEquals("2026-10-31", only("2026-07").text("changeDueOn"))
        decide("2026-07", "経過観察")
        assertEquals("2026-10-31", status("2026-07")["tasks"].rows.single().text("dueOn"))
        assertEquals("不適合", enter("2026-11", "17.9").text("judgement"), "1 割を超えると、1 か月目でも認めない")
    }

    @Test
    fun `BR-140 看護必要度には一時的な変動を認めず、1 割以内でも不適合にする`(): Unit = with(Scene()) {
        val needs = file("架空看護", "nursingNeedType" to "Ⅱ")
        criterion("架空看護", "看護必要度Ⅱの割合", "26")
        Masters.register(clinic.admin, "2026-06-01", "procedures" to listOf(Masters.procedure("150000001")))
        clinic.admin.mutate("registerNursingNeedItem", "input" to mapOf("itemCode" to "C21", "points" to 1, "procedureCode" to "150000001", "effectiveFrom" to "2026-06-01"), select = "id")
        at("2026-06-30T09:00")
        val stay = clinic.admit(clinic.patient(), doctor, "2026-06-27", "wardId" to ward, "roomId" to room)
        val order = doctor.mutate("requestAccounting", "header" to mapOf("hospitalizationId" to stay), "input" to mapOf("items" to listOf(mapOf("procedureCode" to "150000001"))), select = "order { id }")["order"].recordId
        clinic.admin.mutate("acceptOrders", "ids" to listOf(order), select = "order { id }")
        val input = mapOf("rollingOver" to "できる", "transfer" to "自立", "oralCare" to "自立", "eating" to "自立", "dressing" to "自立", "followsInstructions" to true, "hasDangerousBehavior" to false)
        for (day in 27..30) clerk.mutate("assessNursingNeed", "hospitalizationId" to stay, "date" to "2026-06-$day", "input" to input, select = "state")
        at("2026-07-01T09:00")
        runSchedules()
        val shown = status("2026-06", needs)["criteria"].rows.single()
        assertEquals(listOf<String?>("25.000", "不適合"), listOf("value", "judgement").map(shown["result"]::text))
        assertEquals("0", shown.text("toleratedMonths"))
    }

    @Test
    fun `UC-055 A2 経過措置の期限の 30 日前、7 日前、1 日前に知らせ、猶予される提出日を示す`(): Unit = with(Scene()) {
        val limited = file("架空経過", "transitionalUntil" to "2026-07-31")
        fun notices(on: String): List<Pair<String?, String?>> {
            at("${on}T09:00")
            return clerk.query("facilityTaskNotices", select = "stage daysLeft task { kind } standard { id }").rows.filter { it["task"].text("kind") == "経過措置の再届出" }.map { it.text("stage") to it.text("daysLeft") }
        }
        assertEquals(emptyList(), notices("2026-06-30"))
        assertEquals(listOf<Pair<String?, String?>>("30" to "30"), notices("2026-07-01"))
        assertEquals(listOf<Pair<String?, String?>>("7" to "7"), notices("2026-07-24"))
        assertEquals(listOf<Pair<String?, String?>>("1" to "1"), notices("2026-07-30"))
        // 8 月 1 日と 2 日は土曜日と日曜日なので、最初の開庁日は 3 日
        val task = clerk.query("facilityTasks", select = "id kind graceUntil facilityStandardId").rows.single { it.text("facilityStandardId") == "$limited" }
        assertEquals("2026-08-03", task.text("graceUntil"))
        val input = mapOf("kind" to "経過措置の再届出", "facilityStandardId" to limited, "dueOn" to "2026-07-31", "formNumber" to "架空様式")
        clerk.mutate("updateFacilityTask", "id" to task.recordId, "input" to input + ("graceUntil" to "2026-08-12"), select = "id")
        clerk.refused("updateFacilityTask", "id" to task.recordId, "input" to input + ("graceUntil" to "2026-07-30"), select = "id")
        clerk.mutate("completeFacilityTask", "id" to task.recordId, select = "completedOn")
        clerk.refused("completeFacilityTask", "id" to task.recordId, select = "completedOn")
        assertEquals(emptyList(), notices("2026-07-31"))
        at("2026-08-01T09:00")
        runSchedules()
        assertEquals(1, clerk.query("facilityTasks", "includesCompleted" to true, select = "kind").texts("kind").count { it == "経過措置の再届出" })
    }

    @Test
    fun `UC-055 A3 変更の届出を出すと、定められた月から新しい入院料に切り替わり、条件を満たさない加算が止まる`(): Unit = with(Scene()) {
        val unmet = file("架空加算")
        val met = file("架空加算２")
        val unmetCriterion = criterion("架空加算", "架空の率", "50", tolerance = null)
        val metCriterion = criterion("架空加算２", "架空の率", "50", tolerance = null)
        at("2026-07-10T09:00")
        enter("2026-06", "10")
        enter("2026-06", "10", standardId = unmet, criterionId = unmetCriterion)
        enter("2026-06", "60", standardId = met, criterionId = metCriterion)
        decide("2026-06", "変更届")
        clerk.refused("submitFacilityChange", "facilityStandardId" to standard, "yearMonth" to "2026-06", "submittedOn" to "2026-07-10", "replacement" to mapOf("name" to "架空"), select = "ended { id }")
        val changed = change("2026-07-10")
        assertEquals("2026-07-31", changed["ended"].text("validTo"))
        assertEquals("審査中" to "2026-08-01", changed["replacement"].let { it.text("status") to it.text("validFrom") })
        assertEquals(listOf("$unmet" to "2026-08"), changed["stopped"].rows.map { it.text("id") to it.text("suspendedFrom") })
        assertEquals("2026-07-10", clerk.query("facilityTasks", "includesCompleted" to true, select = "kind completedOn").rows.single { it.text("kind") == "変更届" }.text("completedOn"))
        assertEquals(setOf(standard, unmet, met), statuses("2026-07").map { it["standard"].recordId }.toSet(), "7 月までは、前のまま算定する")
        assertEquals(setOf(met), statuses("2026-08").map { it["standard"].recordId }.toSet())
    }

    @Test
    fun `UC-055 A3 月の最初の開庁日に届け出ると、その月の 1 日から切り替わる`(): Unit = with(Scene()) {
        at("2026-08-03T09:00")
        enter("2026-07", "10")
        assertEquals("2026-08-01", change("2026-08-03", "2026-07")["replacement"].text("validFrom"))
    }

    @Test
    fun `BR-141 8 月 1 日の定例報告の用件を、30 日前までに一度だけ作る`(): Unit = at("2026-05-01T09:00").let { with(Scene()) {
        fun reports() = clerk.query("facilityTasks", "includesCompleted" to true, select = "kind dueOn").rows.filter { it.text("kind") == "８月の定例報告" }.map { it.text("dueOn") }
        runSchedules()
        assertEquals(emptyList(), reports())
        at("2026-07-01T09:00")
        runSchedules()
        assertEquals(listOf<String?>("2026-08-01"), reports())
        at("2026-08-01T09:00")
        runSchedules()
        assertEquals(1, reports().size)
    } }

    @Test
    fun `UC-055 ほかの医療機関の結果は見えず、毎月の計算は医療機関ごとに行う`(): Unit = with(Scene()) {
        val stranger = clinic("別の架空病院")
        at("2026-07-01T09:00")
        enter("2026-06", "25")
        runSchedules()
        assertEquals(emptyList(), statuses(by = stranger.admin))
        assertEquals(1, stranger.admin.query("facilityTasks", select = "id").size())
        stranger.admin.refused("decideFacilityCriterion", "facilityStandardId" to standard, "facilityCriterionId" to criterion, "yearMonth" to "2026-06", "decision" to "改善", select = "id")
        assertNull(only("2026-06")["result"].text("decision"))
    }
}
