package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.billing.OutpatientScene
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import tools.jackson.databind.JsonNode

/** 薬と診療行為は、すべて架空のもの */
class Uc027OrderCopiesTest : KuraseconTest() {
    private val select = "order { id kind status startDate sessionId note previousOrderId } content { " +
        "... on Prescription { rps { rp { days dispensing usageNote } items { name item { dose unit comment } } } } " +
        "... on Injection { rps { rp { injectionTechnique } timings { scheduledTime } items { name } } } " +
        "... on LabTestContent { items { labTest { name } item { isUrgent } } } ... on PhysiologicalContent { items { procedure { code } item { comment } } } " +
        "... on ImagingContent { detail { modality bodyPart directions imageCount condition } } ... on RehabilitationContent { detail { goal hasPt startDateForLimit } disease { id } } " +
        "... on AccountingRequestContent { items { name item { quantity note } } } ... on TransfusionContent { detail { product units bloodTypeConfirmed consentFileId } } }"

    /** 5 月 11 日に受診し、6 月 15 日にもう一度受診した患者 */
    private fun OutpatientScene.twoVisits(): Triple<Long, Long, Long> {
        val patient = clinic.patient()
        at("2026-05-11T10:00")
        val past = visit(patient, "2026-05-11T10:00:00+09:00")
        at("2026-06-15T09:00")
        return Triple(patient, past, visit(patient))
    }

    private fun OutpatientScene.place(operation: String, session: Long, input: Map<String, Any?>) =
        doctor.mutate(operation, "header" to mapOf("sessionId" to session, "acceptsWarnings" to true), "input" to input, select = "order { id }")["order"].recordId

    private fun copy(user: User, order: Long, session: Long, vararg header: Pair<String, Any?>): JsonNode =
        user.mutate("copyOrder", "orderId" to order, "header" to mapOf("sessionId" to session, "acceptsWarnings" to true) + header, select = select)

    @Test
    fun `UC-027 A2 過去の診療録の処方を、今日の分に複製できる`(): Unit = with(OutpatientScene(this)) {
        val (_, past, today) = twoVisits()
        val medicine = mapOf("facilityMedicineId" to medicines[0], "dose" to "3", "comment" to "架空の一包化")
        val old = prescribe(past, rp(1, days = 14, more = mapOf("items" to listOf(medicine))), dispensing = "院外", more = mapOf("note" to "架空の備考"))
        assertEquals(listOf(old), doctor.query("orders", "sessionId" to past, select = "order { id }").rows.map { it["order"].recordId }, "過去の診療録のオーダーから選べる")
        val new = copy(doctor, old, today)
        assertEquals(listOf<String?>("処方", "未受諾", "2026-06-15", "架空の備考", null), listOf("kind", "status", "startDate", "note", "previousOrderId").map(new["order"]::text))
        val rp = new["content"]["rps"][0]
        assertEquals(listOf<String?>("14", "院外", "毎食後"), listOf("days", "dispensing", "usageNote").map(rp["rp"]::text))
        assertEquals("架空の一包化", rp["items"][0]["item"].text("comment"))
        val shown = doctor.query("orders", "sessionId" to today, select = "order { id }").rows.map { it["order"].recordId }
        assertEquals(listOf(new["order"].recordId), shown, "手順 6：今日の診療録に表示する")
        assertEquals(1, doctor.query("orders", "sessionId" to past, select = "order { id }").size(), "過去のオーダーは変わらない")
    }

    @Test
    fun `UC-027 A2 種類が違うオーダーも、内容をそのまま複製できる`(): Unit = with(OutpatientScene(this)) {
        val (patient, past, today) = twoVisits()
        val disease = disease(patient)["disease"].recordId
        val test = clerk.mutate("registerLabTest", "input" to mapOf("name" to "架空の検査項目"), select = "id").recordId
        fun copied(order: Long) = copy(doctor, order, today)["content"]

        val lab = copied(place("orderLabTests", past, mapOf("items" to listOf(mapOf("labTestId" to test, "isUrgent" to true)))))
        assertEquals("架空の検査項目" to true, lab["items"][0].let { it["labTest"].text("name") to it["item"]["isUrgent"].asBoolean() })
        val physiological = copied(place("orderPhysiologicalTests", past, mapOf("items" to listOf(mapOf("procedureCode" to "7", "comment" to "架空の注記")))))
        assertEquals("7" to "架空の注記", physiological["items"][0].let { it["procedure"].text("code") to it["item"].text("comment") })
        val imaging = copied(place("orderImaging", past, clinic.imagingInput(device = "架空の一般撮影装置", more = arrayOf("directions" to listOf("正面", "側面"), "condition" to "立位"))))
        assertEquals(listOf<String?>("架空の一般撮影装置", "胸部", "正面、側面", "2", "立位"), listOf("modality", "bodyPart", "directions", "imageCount", "condition").map(imaging["detail"]::text))
        val rehabilitation = copied(
            place("orderRehabilitation", past, mapOf("diseaseCategory" to "運動器", "patientDiseaseId" to disease, "startReason" to "発症日", "startDateForLimit" to "2026-05-01", "hasPt" to true, "goal" to "架空のゴール")),
        )
        assertEquals(listOf<String?>("架空のゴール", "true", "2026-05-01"), listOf("goal", "hasPt", "startDateForLimit").map(rehabilitation["detail"]::text))
        val request = copied(request(past, mapOf("procedureCode" to "6", "quantity" to "2", "note" to "架空の補足")))
        assertEquals("架空の処置" to "架空の補足", request["items"][0].let { it.text("name") to it["item"].text("note") })
        val injection = copied(inject(past, "10:00"))
        assertEquals(listOf<String?>("点滴", "10:00", "架空の注射薬"), injection["rps"][0].let { listOf(it["rp"].text("injectionTechnique"), it["timings"][0].text("scheduledTime"), it["items"][0].text("name")) })
    }

    @Test
    fun `UC-027 A2 BR-110 BR-111 輸血を複製しても、血液型と同意書は確かめ直す`(): Unit = with(OutpatientScene(this)) {
        val (_, past, today) = twoVisits()
        val old = place("orderTransfusion", past, mapOf("facilityMedicineId" to clinic.bloodProduct("9", "架空の血液製剤"), "units" to 2, "scheduledTime" to "11:00", "isBloodTypeConfirmed" to true))
        val refused = doctor.refused("copyOrder", "orderId" to old, "header" to mapOf("sessionId" to today), select = select)
        assertEquals("NEEDS_CONFIRMATION" to 2, refused.code to refused.reasons.size)
        val new = copy(doctor, old, today)["content"]["detail"]
        assertEquals(listOf<String?>("架空の血液製剤", "2", "false"), listOf("product", "units", "bloodTypeConfirmed").map(new::text))
    }

    @Test
    fun `UC-027 A2 今日は使えない検査項目を含むオーダーは、複製できない`(): Unit = with(OutpatientScene(this)) {
        val (_, past, today) = twoVisits()
        val test = clerk.mutate("registerLabTest", "input" to mapOf("name" to "架空の終わる検査"), select = "id").recordId
        val old = place("orderLabTests", past, mapOf("items" to listOf(mapOf("labTestId" to test))))
        clerk.mutate("endLabTest", "id" to test, "lastDay" to "2026-06-14", select = "id")
        assertContains(doctor.refused("copyOrder", "orderId" to old, "header" to mapOf("sessionId" to today), select = select).reasons.single(), "オーダーできない検査項目")
        assertEquals(0, doctor.query("orders", "sessionId" to today, select = "order { id }").size())
    }

    @Test
    fun `UC-027 A4 BR-057 職員が複製したオーダーは未承認になり、ほかの人が診療録を編集していても出せる`(): Unit = with(OutpatientScene(this)) {
        val (_, past, today) = twoVisits()
        val old = prescribe(past, rp(1))
        // 今日の診療録は、医師が開いてロックしている
        assertEquals("未承認", copy(clerk, old, today, "doctorId" to doctor.staffId)["order"].text("status"))
    }

    @Test
    fun `UC-027 A2 ほかの患者と、ほかの医療機関のオーダーは複製できない`(): Unit = with(OutpatientScene(this)) {
        val (_, past, _) = twoVisits()
        val old = prescribe(past, rp(1))
        val stranger = visit(clinic.patient())
        assertContains(doctor.refused("copyOrder", "orderId" to old, "header" to mapOf("sessionId" to stranger), select = select).reasons.single(), "ほかの患者")
        val other = clinic("架空の別の病院")
        val outsider = other.doctor()
        assertEquals("NOT_FOUND", outsider.refused("copyOrder", "orderId" to old, "header" to mapOf("sessionId" to other.session(other.patient(), outsider)), select = select).code)
    }

    @Test
    fun `UC-027 A3 セットを選ぶと、記録、オーダー、会計項目、傷病名が、今日の診療録に一度に入る`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        val today = visit(patient)
        val items = listOf(
            "記録" to "架空のセットの所見", "傷病名" to """{"diseaseCode":"2"}""", "算定項目" to """{"procedureCode":"6"}""",
            "オーダー" to """{"type":"処方","input":{"dispensing":"院内","rps":[{"dosageForm":"内用","usageNote":"毎食後","days":5,"items":[{"medicineCode":"1","dose":"3"}]}]}}""",
        ).map { (kind, content) -> mapOf("itemKind" to kind, "content" to content) }
        val set = doctor.mutate("registerOrderSet", "input" to mapOf("name" to "架空のセット", "kind" to "外来診療録", "items" to items), select = "orderSet { id }")["orderSet"].recordId
        doctor.mutate("applyOrderSet", "orderSetId" to set, "header" to mapOf("sessionId" to today), "items" to items, select = "orders { order { id } }")
        assertEquals("架空のセットの所見", doctor.query("outpatientRecord", "sessionId" to today, select = "record { content }")["record"].text("content"))
        assertEquals(setOf<String?>("処方", "会計依頼"), doctor.query("orders", "sessionId" to today, select = "order { kind }").rows.map { it["order"].text("kind") }.toSet())
        assertEquals("架空のかぜ", doctor.query("patientDiseases", "patientId" to patient, select = "disease { displayName }").rows.single()["disease"].text("displayName"))
    }
}
