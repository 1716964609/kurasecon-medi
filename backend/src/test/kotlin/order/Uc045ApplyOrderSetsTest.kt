package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.disease
import com.sunlightjetrans.kurasecon.medi.Masters.medicine
import com.sunlightjetrans.kurasecon.medi.Masters.procedure
import com.sunlightjetrans.kurasecon.medi.TestApp
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import tools.jackson.databind.JsonNode

/** 薬、病名、診療行為は、すべて架空のもの */
class Uc045ApplyOrderSetsTest : KuraseconTest() {
    private val select = "records { content } diseases { disease { displayName startDate scope } } orders { order { id kind startDate status } content { ... on Prescription { rps { rp { days } items { name } } } ... on AccountingRequestContent { items { name } } } }"

    private val prescription = """{"type":"処方","input":{"dispensing":"院外","rps":[{"dosageForm":"内用","usageNote":"毎食後","days":5,"items":[{"medicineCode":"1","dose":"3"}]}]}}"""
    private val cold = listOf(
        "記録" to "のどの痛みがある。", "傷病名" to """{"diseaseCode":"8000001","isSuspected":true}""", "オーダー" to prescription, "算定項目" to """{"procedureCode":"113000001"}""",
    )

    private inner class Scene(val clinic: Clinic, val doctor: User) {
        val medicine = clinic.medicine("1", "架空のかぜ薬")
        val patient = clinic.patient()
        val session = clinic.session(patient, doctor).also { doctor.mutate("openOutpatientRecord", "sessionId" to it, select = "session { id }") }
        val header = mapOf<String, Any?>("sessionId" to session)

        fun items(contents: List<Pair<String, String>>) = contents.map { (kind, content) -> mapOf("itemKind" to kind, "content" to content) }
        fun setInput(contents: List<Pair<String, String>>, name: String, kind: String, vararg more: Pair<String, Any?>) = mapOf<String, Any?>("name" to name, "kind" to kind, "items" to items(contents)) + more
        fun set(contents: List<Pair<String, String>> = cold, name: String = "架空のかぜセット", kind: String = "外来診療録", vararg more: Pair<String, Any?>): Long =
            doctor.mutate("registerOrderSet", "input" to setInput(contents, name, kind, *more), select = "orderSet { id }")["orderSet"].recordId
        fun expand(set: Long, vararg more: Pair<String, Any?>) = doctor.query("expandOrderSet", "orderSetId" to set, *more, select = "items { itemKind content unusableCodes }")["items"].rows
        fun apply(set: Long, contents: List<Pair<String, String>> = cold, header: Map<String, Any?> = this.header, vararg more: Pair<String, Any?>): JsonNode =
            doctor.mutate("applyOrderSet", "orderSetId" to set, "header" to header, "items" to items(contents), *more, select = select)
        fun refuse(set: Long, contents: List<Pair<String, String>> = cold, header: Map<String, Any?> = this.header, user: User = doctor) =
            user.refused("applyOrderSet", "orderSetId" to set, "header" to header, "items" to items(contents), select = select)
        fun orders() = doctor.query("orders", "sessionId" to session, select = "order { id }").size()
        fun diseases() = doctor.query("patientDiseases", "patientId" to patient, select = "disease { displayName }").size()
    }

    private fun scene(): Scene = clinic().let {
        Masters.register(
            it.admin, "2026-06-01", "medicines" to listOf(medicine("1"), medicine("2")), "diseases" to listOf(disease("8000001", "架空のかぜ")),
            "procedures" to listOf(procedure("113000001", "架空の指導"), procedure("113000002", "架空の別の指導")),
        )
        Scene(it, it.doctor())
    }

    @Test
    fun `UC-045 セットと開始日を選ぶと、記録、傷病名、オーダー、会計項目が展開され、まとめて登録できる`(): Unit = with(scene()) {
        val folder = doctor.mutate("registerOrderSetFolder", "name" to "かぜ", select = "id").recordId
        val set = set(more = arrayOf("orderSetFolderId" to folder))
        assertEquals(set to folder, doctor.query("orderSets", select = "orderSet { id orderSetFolderId }")[0]["orderSet"].let { it.recordId to it["orderSetFolderId"].asLong() })
        val expanded = expand(set)
        assertEquals(cold, expanded.map { it.text("itemKind") to it.text("content") })
        assertEquals(0, expanded.sumOf { it["unusableCodes"].size() })
        val saved = apply(set, cold.map { if (it.first == "オーダー") it.first to it.second.replace("\"days\":5", "\"days\":7") else it })
        assertContains(saved["records"][0].text("content")!!, "のどの痛み")
        assertEquals(listOf<String?>("架空のかぜの疑い", "2026-06-15", "外来"), saved["diseases"][0]["disease"].let { d -> listOf("displayName", "startDate", "scope").map(d::text) })
        assertEquals(listOf<String?>("処方", "会計依頼"), saved["orders"].rows.map { it["order"].text("kind") })
        assertEquals("7" to "架空のかぜ薬", saved["orders"][0]["content"]["rps"][0].let { it["rp"].text("days") to it["items"][0].text("name") }, "直した内容で登録する")
        assertEquals("架空の指導", saved["orders"][1]["content"]["items"][0].text("name"))
        assertEquals(2 to 1, orders() to diseases())
    }

    @Test
    fun `UC-045 一つでも登録できなければ、何も登録されない`(): Unit = with(scene()) {
        val set = set()
        refuse(set, cold + ("オーダー" to prescription.replace(",\"days\":5", "")))
        refuse(set, cold + ("オーダー" to """{"type":"処方","input":{"誤り":1}}"""))
        refuse(set, cold + ("オーダー" to """{"type":"架空の種類","input":{}}"""))
        assertEquals(0 to 0, orders() to diseases())
        assertEquals("null", doctor.query("outpatientRecord", "sessionId" to session, select = "record { content }")["record"].toString())
    }

    @Test
    fun `UC-045 A1 セットを複製して古いものに終了日を入れると、有効期間内のものだけが示される`(): Unit = with(scene()) {
        val old = set()
        val changed = setInput(cold.drop(1), "架空のかぜセット", "外来診療録")
        val new = doctor.mutate("changeOrderSet", "id" to old, "effectiveFrom" to "2026-07-01", "input" to changed, select = "orderSet { id }")["orderSet"].recordId
        fun shown(on: String) = doctor.query("orderSets", "on" to on, select = "orderSet { id }").rows.map { it["orderSet"].recordId }
        assertEquals(listOf(old) to listOf(new), shown("2026-06-30") to shown("2026-07-01"))
        assertContains(doctor.refusedQuery("expandOrderSet", "orderSetId" to old, "startDate" to "2026-07-01", select = "items { content }").reasons.single(), "使えないセット")
        assertEquals(3, expand(new, "startDate" to "2026-07-01").size)
    }

    @Test
    fun `UC-045 A2 廃止されたコードを含む項目を示し、新しい項目に替えると登録できる`(): Unit = with(scene()) {
        val test = clinic.admin.mutate("registerLabTest", "input" to mapOf("name" to "架空の検査"), select = "id").recordId
        val lab = "オーダー" to """{"type":"検体検査","input":{"items":[{"labTestId":$test}]}}"""
        val set = set(cold + lab)
        clinic.admin.mutate("endLabTest", "id" to test, "lastDay" to "2026-06-30", select = "id")
        Masters.register(clinic.admin, "2026-07-01", "procedures" to listOf(procedure("113000002", "架空の別の指導")), "abolishedCodes" to listOf("113000001"))
        at("2026-07-01T09:00")
        val session = clinic.session(patient, doctor, "2026-07-01T10:00:00+09:00")
        doctor.mutate("openOutpatientRecord", "sessionId" to session, select = "session { id }")
        val july = mapOf<String, Any?>("sessionId" to session)
        assertEquals(listOf(emptyList(), emptyList(), emptyList(), listOf("113000001"), listOf("検査項目の番号 $test")), expand(set).map { item -> item["unusableCodes"].rows.map { it.asString() } })
        assertContains(refuse(set, header = july).reasons.single(), "113000001")
        assertEquals(2, apply(set, cold.dropLast(1) + ("算定項目" to """{"procedureCode":"113000002"}"""), july)["orders"].size())
    }

    @Test
    fun `BR-273 UC-045 展開した項目とセットの一覧に、画面に出す名称が付く`(): Unit = with(scene()) {
        val admin = clinic.admin
        val test = admin.mutate("registerLabTest", "input" to mapOf("name" to "架空の血液検査"), select = "id").recordId
        val service = admin.mutate("registerNonInsuredService", "input" to mapOf("name" to "架空の診断書", "priceWithTax" to "3300", "taxRate" to 10), select = "id").recordId
        val injected = clinic.medicine("2", "架空の補液", form = "注射", unit = "mL")
        val prefix = """{"code":"9001","name":"急性","position":"接頭語"}"""
        fun order(kind: String, input: String) = "オーダー" to """{"type":"$kind","input":$input}"""
        val contents = listOf(
            ("記録" to "\n S: 架空の痛み\nO: 架空の所見") to "S: 架空の痛み",
            ("傷病名" to """{"diseaseCode":"8000001","modifiers":[$prefix],"isSuspected":true}""") to "急性架空のかぜの疑い",
            ("算定項目" to """{"procedureCode":"113000001"}""") to "架空の指導　数量 1",
            ("算定項目" to """{"nonInsuredServiceId":$service,"quantity":2.50}""") to "架空の診断書　数量 2.5",
            ("オーダー" to prescription) to "処方：架空のかぜ薬",
            order("注射", """{"days":1,"rps":[{"timings":[{"scheduledTime":"09:00"}],"items":[{"facilityMedicineId":$injected,"dose":"100"},{"medicineCode":"1","dose":"1"}]}]}""") to "注射：架空の補液、架空のかぜ薬",
            order("検体検査", """{"items":[{"labTestId":$test}]}""") to "検体検査：架空の血液検査",
            order("生体検査", """{"items":[{"procedureCode":"113000001"},{"procedureCode":"113000002"}]}""") to "生体検査：架空の指導、架空の別の指導",
            order("照射", """{"imagingDeviceId":${clinic.imagingDevice("架空の CT 装置")},"bodyPartOptionId":${clinic.bodyPart("胸部")}}""") to "照射：架空の CT 装置、胸部",
            order("リハビリ", """{"diseaseCategory":"運動器","patientDiseaseId":1,"startReason":"手術日","startDateForLimit":"2026-06-01","hasPt":true,"hasSt":true}""") to "リハビリ：運動器、PT、ST",
            order("食事", """{"startTiming":"朝","stapleItemId":${clinic.mealItem("主食", "米飯")}}""") to "食事：米飯",
            order("会計依頼", """{"items":[{"procedureCode":"113000002","quantity":3}]}""") to "会計依頼：架空の別の指導　数量 3",
            order("輸血", """{"facilityMedicineId":$injected,"units":2,"scheduledTime":"10:00","isBloodTypeConfirmed":true}""") to "輸血：架空の補液、2 単位",
            order("架空の種類", "{}") to "オーダー",
        )
        val set = set().also { TestApp.replaceSetItems(clinic.id, it, contents.map { item -> item.first }) }
        val names = contents.map { it.second as String? }
        assertEquals(names, doctor.query("expandOrderSet", "orderSetId" to set, select = "items { displayName }")["items"].texts("displayName"))
        val listed = doctor.query("orderSets", select = "items { __typename content displayName }")[0]["items"]
        assertEquals(contents.map { it.first.second } to names, listed.texts("content").map { it!! } to listed.texts("displayName"), "content は、登録したままである")
        assertEquals("OrderSetItem", listed[0].text("__typename"))
    }

    @Test
    fun `BR-273 UC-045 A2 使えなくなったコードも、最後の版の名称で示す`(): Unit = with(scene()) {
        val set = set()
        Masters.register(
            clinic.admin, "2026-07-01", "medicines" to listOf(medicine("1"), medicine("2")), "procedures" to listOf(procedure("113000002", "架空の別の指導")), "abolishedCodes" to listOf("113000001"),
        )
        val item = doctor.query("expandOrderSet", "orderSetId" to set, "startDate" to "2026-07-01", select = "items { unusableCodes displayName }")["items"].rows.last()
        assertEquals("113000001" to "架空の指導　数量 1", item["unusableCodes"][0].asString() to item.text("displayName"))
    }

    @Test
    fun `UC-045 ほかの医療機関のセットは見えず、展開もできない`(): Unit = with(scene()) {
        val set = set()
        val stranger = clinic("別の架空病院").doctor()
        assertEquals(0, stranger.query("orderSets", select = "items { displayName }").size())
        assertEquals("NOT_FOUND", stranger.refusedQuery("expandOrderSet", "orderSetId" to set, select = "items { displayName }").code)
    }

    @Test
    fun `BR-112 入院のセットには、リハビリと食事を入れられない`(): Unit = with(scene()) {
        val meal = "オーダー" to """{"type":"食事","input":{"startTiming":"朝","stapleItemId":${clinic.mealItem("主食", "米飯")}}}"""
        val rehabilitation = "オーダー" to """{"type":"リハビリ","input":{}}"""
        for (excluded in listOf(meal, rehabilitation)) {
            assertRule("BR-112", doctor.refused("registerOrderSet", "input" to setInput(listOf(excluded), "架空の入院セット", "入院オーダー"), select = "orderSet { id }"))
        }
        val set = set(listOf("オーダー" to prescription), "架空の入院セット", "入院オーダー")
        val stay = clinic.admit(clinic.patient(), doctor)
        val header = mapOf<String, Any?>("hospitalizationId" to stay)
        assertRule("BR-112", refuse(set, listOf(meal), header))
        val type = doctor.query("clinicalDocumentTypes", select = "id name")[0].recordId
        val saved = apply(set, listOf("記録" to "架空の入院時の記録", "オーダー" to prescription), header, "clinicalDocumentTypeId" to type)
        assertEquals("架空の入院時の記録" to "処方", saved["records"][0].text("content") to saved["orders"][0]["order"].text("kind"))
    }

    @Test
    fun `UC-045 患者だけのセットは、ほかの患者に使えない`(): Unit = with(scene()) {
        val set = set(more = arrayOf("patientId" to clinic.patient()))
        assertContains(refuse(set).reasons.single(), "ほかの患者のセット")
    }

    @Test
    fun `UC-045 ほかの医療機関のセットと患者は使えない`(): Unit = with(scene()) {
        val set = set()
        val other = clinic("別の架空病院")
        val stranger = other.doctor()
        assertEquals("NOT_FOUND", stranger.refusedQuery("expandOrderSet", "orderSetId" to set, select = "items { content }").code)
        assertEquals("NOT_FOUND", refuse(set, user = stranger).code)
        assertEquals("NOT_FOUND", refuse(set, header = mapOf("sessionId" to other.session(other.patient(), stranger)), user = stranger).code)
        assertEquals(0, stranger.query("orderSets", select = "orderSet { name }").size())
    }
}
