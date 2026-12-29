package com.sunlightjetrans.henrypoc.order

import com.sunlightjetrans.henrypoc.Clinic
import com.sunlightjetrans.henrypoc.HenryTest
import com.sunlightjetrans.henrypoc.Masters
import com.sunlightjetrans.henrypoc.Masters.disease
import com.sunlightjetrans.henrypoc.User
import com.sunlightjetrans.henrypoc.recordId
import com.sunlightjetrans.henrypoc.rows
import com.sunlightjetrans.henrypoc.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import tools.jackson.databind.JsonNode

/** 病名は、すべて架空のもの */
class Uc041RehabilitationsTest : HenryTest() {
    private val select = "order { id status kind startDate endDate note } content { ... on RehabilitationContent { " +
        "detail { diseaseCategory startReason startDateForLimit hasPt hasOt hasSt additionTarget additionStartDate earlyAdditionAdmissionDate } disease { displayName } earlyPeriods { label from to } } }"

    private inner class Scene(val clinic: Clinic, val doctor: User, admittedOn: String) {
        val patient = clinic.patient()
        val stay = clinic.admit(patient, doctor, admittedOn)
        val header = mapOf<String, Any?>("hospitalizationId" to stay)
        fun disease(code: String, patient: Long = this.patient) = doctor.mutate(
            "registerPatientDisease", "patientId" to patient, "input" to mapOf("diseaseCode" to code, "startDate" to "2026-05-01", "scope" to "入院・外来"), select = "disease { id }",
        )["disease"].recordId
        val fracture = disease("8000001")
        val input = mapOf<String, Any?>(
            "diseaseCategory" to "運動器", "patientDiseaseId" to fracture, "startReason" to "手術日", "startDateForLimit" to admittedOn, "hasPt" to true,
        )
        fun order(vararg more: Pair<String, Any?>, header: Map<String, Any?> = this.header) = doctor.mutate("orderRehabilitation", "header" to header, "input" to input + more, select = select)
        fun refuse(vararg more: Pair<String, Any?>, header: Map<String, Any?> = this.header, user: User = doctor) =
            user.refused("orderRehabilitation", "header" to header, "input" to input + more, select = select)
    }

    private fun scene(admittedOn: String = "2026-06-15"): Scene = clinic().let {
        Masters.register(it.admin, "2026-06-01", "diseases" to listOf(disease("8000001", "架空の骨折"), disease("8000002", "架空の麻痺")))
        Scene(it, it.doctor(), admittedOn)
    }

    private fun JsonNode.target() = this["content"]["detail"].text("additionTarget")
    private fun JsonNode.periods() = this["content"]["earlyPeriods"].rows.map { "${it.text("label")} ${it.text("from")} ${it.text("to")}" }

    @Test
    fun `UC-041 区分、起算日、診断名、内容、期間を入れて出すと、療法士に示される`(): Unit = with(scene()) {
        val saved = order("hasSt" to true, "endDate" to "2026-07-14")
        assertEquals(listOf<String?>("未受諾", "リハビリ", "2026-06-15", "2026-07-14"), listOf("status", "kind", "startDate", "endDate").map(saved["order"]::text))
        assertEquals("架空の骨折", saved["content"]["disease"].text("displayName"))
        assertEquals(listOf<String?>("true", "false", "true"), listOf("hasPt", "hasOt", "hasSt").map(saved["content"]["detail"]::text))
        val requests = clinic.staff(occupation = "理学療法士").query("orderRequests", "kinds" to listOf("リハビリ"), "statuses" to listOf("未受諾"), select = "request { order { id } }")
        assertEquals(listOf(saved["order"].recordId), requests.rows.map { it["request"]["order"].recordId })
    }

    @Test
    fun `UC-041 傷病名はその患者のものに限り、内容と日付が正しくなければオーダーは出ない`(): Unit = with(scene()) {
        val others = disease("8000001", clinic.patient())
        assertContains(refuse("patientDiseaseId" to others).reasons.single(), "ほかの患者")
        assertContains(refuse("hasPt" to false).reasons.single(), "PT、OT、ST")
        refuse("startDateForLimit" to "2026-06-16")
        refuse("endDate" to "2026-06-14")
        assertEquals(0, doctor.query("orders", "hospitalizationId" to stay, select = "order { id }").size())
    }

    @Test
    fun `BR-104 2026 年 6 月からの早期加算は入院日から 14 日以内で、1～3 日と 4～14 日に分かれる`(): Unit = with(scene("2026-06-02")) {
        val inTime = order(header = header + ("startDate" to "2026-06-15"))
        assertEquals("早期リハ", inTime.target())
        assertEquals(listOf("1～3 日 2026-06-02 2026-06-04", "4～14 日 2026-06-05 2026-06-15"), inTime.periods())
        val late = order(header = header + ("startDate" to "2026-06-16"))
        assertEquals("対象外" to emptyList(), late.target() to late.periods())
        assertRule("BR-104", refuse("additionTarget" to "早期リハ", header = header + ("startDate" to "2026-06-16")))
    }

    @Test
    fun `BR-104 2026 年 5 月までの早期加算は起算日から 30 日以内で、月をまたぐと 6 月の分から新しい期限になる`(): Unit = with(scene("2026-05-25")) {
        val saved = order("startDateForLimit" to "2026-05-20", header = header + ("startDate" to "2026-05-25"))
        assertEquals(listOf("起算日から 30 日以内 2026-05-20 2026-05-31", "4～14 日 2026-06-01 2026-06-07"), saved.periods())
        val old = order("startDateForLimit" to "2026-04-26", "endDate" to "2026-05-31", header = header + ("startDate" to "2026-05-25"))
        assertEquals("起算日から 30 日以内 2026-04-26 2026-05-25", old.periods().first())
        assertEquals("対象外", order("startDateForLimit" to "2026-04-25", "endDate" to "2026-05-31", header = header + ("startDate" to "2026-05-25")).target())
    }

    @Test
    fun `UC-041 転院前のリハビリを引き継ぐときは、転院前の入院日から早期加算の期限を数える`(): Unit = with(scene()) {
        refuse("isTransferredIn" to true)
        val saved = order("isTransferredIn" to true, "previousAdmissionDate" to "2026-06-05", "startDateForLimit" to "2026-06-05")
        assertEquals("2026-06-05", saved["content"]["detail"].text("earlyAdditionAdmissionDate"))
        assertEquals("4～14 日 2026-06-08 2026-06-18", saved.periods().last())
    }

    @Test
    fun `UC-041 急性期リハは、対象となる状態を入れて選ぶ`(): Unit = with(scene()) {
        refuse("additionTarget" to "急性期リハ")
        assertEquals("急性期リハ", order("additionTarget" to "急性期リハ", "acuteState" to "架空の状態").target())
    }

    @Test
    fun `BR-105 外来では加算を判断せず、標準的算定日数を超えても知らせない`(): Unit = with(scene()) {
        val outpatient = clinic.patient()
        val session = mapOf("sessionId" to clinic.session(outpatient, doctor))
        val disease = disease("8000001", outpatient)
        val saved = order("patientDiseaseId" to disease, "startDateForLimit" to "2025-01-01", header = session)
        assertEquals(null to emptyList(), saved.target() to saved.periods())
        assertRule("BR-105", refuse("patientDiseaseId" to disease, "additionTarget" to "早期リハ", header = session))
    }

    @Test
    fun `BR-102 UC-041 A2 職員も診断名と内容を変えられ、変更日時、変更者、前後の差分が残る`(): Unit = with(scene()) {
        val order = order()["order"].recordId
        val paralysis = disease("8000002")
        val therapist = clinic.staff(occupation = "作業療法士", input = mapOf("name" to "架空 療法士"))
        at("2026-06-16T11:00")
        val edited = therapist.mutate(
            "updateRehabilitation", "orderId" to order, "startDate" to "2026-06-15", "input" to input + mapOf("patientDiseaseId" to paralysis, "hasOt" to true), select = select,
        )
        assertEquals("未承認" to "架空の麻痺", edited["order"].text("status") to edited["content"]["disease"].text("displayName"))
        val history = therapist.query("orderHistory", "orderId" to order, select = "status changedBy changedAt changes").rows
        assertEquals(listOf<String?>("未受諾", "未承認"), history.map { it.text("status") })
        assertEquals("架空 療法士" to "2026-06-16T11:00+09:00", history.last().let { it.text("changedBy") to it.text("changedAt") })
        assertEquals("診断名：架空の骨折 → 架空の麻痺\n内容：PT → PT、OT", history.last().text("changes"))
    }

    @Test
    fun `BR-102 UC-041 A3 職員も理由を書いて取り消せる`(): Unit = with(scene()) {
        val order = order()["order"].recordId
        val therapist = clinic.staff(occupation = "理学療法士")
        therapist.refused("cancelRehabilitation", "orderId" to order, "reason" to " ", select = select)
        assertEquals("取消済", therapist.mutate("cancelRehabilitation", "orderId" to order, "reason" to "架空の理由", select = select)["order"].text("status"))
        assertEquals("架空の理由", therapist.query("orderHistory", "orderId" to order, select = "reason").rows.last().text("reason"))
        therapist.refused("updateRehabilitation", "orderId" to order, "startDate" to "2026-06-15", "input" to input, select = select)
    }

    @Test
    fun `UC-041 ほかの医療機関のリハビリは見えず、編集も取消もできない`(): Unit = with(scene()) {
        val order = order()["order"].recordId
        val stranger = clinic("別の架空病院").doctor()
        assertEquals("NOT_FOUND", refuse(user = stranger).code)
        assertEquals("NOT_FOUND", stranger.refusedQuery("orderHistory", "orderId" to order, select = "status").code)
        assertEquals("NOT_FOUND", stranger.refused("updateRehabilitation", "orderId" to order, "startDate" to "2026-06-15", "input" to input, select = select).code)
        assertEquals("NOT_FOUND", stranger.refused("cancelRehabilitation", "orderId" to order, "reason" to "架空の理由", select = select).code)
    }

    private val detail = "order { id } content { ... on RehabilitationContent { standardLimitOn detail { ptContent otContent stContent complication contraindication goal location planEvaluatedOn } } }"

    @Test
    fun `UC-041 PT、OT、ST の内容と、合併症、禁忌、方針、場所、計画評価の日を書いて出し、直すと差分が残る`(): Unit = with(scene()) {
        val written = mapOf<String, Any?>(
            "hasSt" to true, "ptContent" to "架空の歩行訓練", "stContent" to "架空の嚥下訓練", "complication" to "架空の合併症", "contraindication" to "架空の禁忌",
            "goal" to "架空の目標", "location" to "架空の訓練室", "planEvaluatedOn" to "2026-06-20",
        )
        val saved = doctor.mutate("orderRehabilitation", "header" to header, "input" to input + written, select = detail)
        val shown = saved["content"]["detail"]
        for ((name, value) in written - "hasSt") assertEquals(value, shown.text(name), name)
        assertContains(refuse("otContent" to "架空の作業").reasons.single(), "OT を選んで")
        val id = saved["order"].recordId
        doctor.mutate("updateRehabilitation", "orderId" to id, "startDate" to "2026-06-15", "input" to input + written + ("goal" to "新しい目標"), select = detail)
        val history = doctor.query("orderHistory", "orderId" to id, select = "changes").rows.mapNotNull { it.text("changes") }
        assertEquals(listOf("治療方針・ゴール：架空の目標 → 新しい目標"), history)
    }

    @Test
    fun `BR-237 標準的算定日数に達する日を、起算日から数えて区分ごとに示し、終了日の初期値にはしない`(): Unit = with(scene()) {
        // 出典：BR-237。起算日 6/15 を 1 日目と数える
        val expected = mapOf("心大血管" to "2026-11-11", "脳血管" to "2026-12-11", "廃用症候群" to "2026-10-12", "運動器" to "2026-11-11", "呼吸器" to "2026-09-12")
        for ((category, date) in expected) {
            assertEquals(date, doctor.query("standardRehabilitationLimit", "diseaseCategory" to category, "startDateForLimit" to "2026-06-15", select = "").asString(), category)
        }
        val saved = doctor.mutate("orderRehabilitation", "header" to header, "input" to input, select = "order { endDate } $detail")
        assertEquals("2026-11-11" to null, saved["content"].text("standardLimitOn") to saved["order"].text("endDate"))
        doctor.mutate("orderRehabilitation", "header" to header, "input" to input + ("endDate" to "2027-01-31"), select = detail)
    }
}
