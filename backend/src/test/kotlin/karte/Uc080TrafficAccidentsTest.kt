package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

const val TRAFFIC_ACCIDENT = "accident { id accidentDate accidentTime firstVisitOn workRelation counterpart status previousInstitution } insurers { accidentInsurer { id role claimNumber contactPerson } autoInsurer { name } } " +
    "routes { route { id method startDate endDate insuranceCombinationId coveredRange copaymentPayer illnessReportStatus illnessReportOn endReason } insuranceName insurerName explainedByName } consents { consent { id revokedOn } documents insurerName explainedByName } contacts { contact { id kind content } insurerName staffName } notices"

/** 交通事故の場面。事故、保険会社、患者は、すべて架空 */
object Accidents {
    fun input(vararg more: Pair<String, Any?>) = mapOf<String, Any?>("accidentDate" to "2026-06-10", "workRelation" to "どちらでもない", "counterpart" to "保険あり", "policeReport" to "人身事故", "firstVisitOn" to "2026-06-15") + more

    fun register(user: User, patient: Long, vararg more: Pair<String, Any?>, insurers: List<Map<String, Any?>> = emptyList(), accidentInsurance: Long? = null): JsonNode =
        user.mutate("registerTrafficAccident", "patientId" to patient, "input" to input(*more), "insurers" to insurers, "accidentInsuranceId" to accidentInsurance, select = TRAFFIC_ACCIDENT)

    fun file(user: User, patient: Long): Long =
        user.mutate("savePatientFile", "patientId" to patient, "storageKey" to user.upload("架空の同意書".toByteArray(), "application/pdf").second.text("key"), "input" to mapOf("title" to "架空の同意書"), select = "id").recordId
    fun consent(user: User, patient: Long, accident: Long, insurer: Long, vararg documents: String = arrayOf("診断書", "診療報酬明細書"), on: String = "2026-06-15"): JsonNode = user.mutate(
        "registerDisclosureConsent", "accidentId" to accident,
        "input" to mapOf("accidentInsurerId" to insurer, "documents" to documents.toList(), "consentedOn" to on, "signer" to "本人", "patientFileId" to file(user, patient)), select = TRAFFIC_ACCIDENT,
    )
    fun route(method: String, vararg more: Pair<String, Any?>) = mapOf<String, Any?>("method" to method) + more
    fun decide(user: User, accident: Long, input: Map<String, Any?>, from: String? = null): JsonNode = user.mutate("decidePaymentRoute", "accidentId" to accident, "input" to input, "startDate" to from, select = TRAFFIC_ACCIDENT)

    /** 保険会社を足し、同意を得て、一括対応にする */
    fun lumpSum(user: User, patient: Long, accident: Long, from: String? = null, company: String = "架空損害保険"): JsonNode {
        val insurer = user.mutate("addAccidentInsurer", "accidentId" to accident, "input" to link(insurer(user, company)), select = TRAFFIC_ACCIDENT)["insurers"].rows.last()["accidentInsurer"].recordId
        consent(user, patient, accident, insurer)
        return decide(user, accident, route("一括対応", "accidentInsurerId" to insurer, "explainedOn" to "2026-06-15", "coveredRange" to "架空の部位"), from)
    }

    fun insurer(user: User, name: String = "架空損害保険"): Long = user.mutate("registerAutoInsurer", "input" to mapOf("name" to name, "phoneNumber" to "03-0000-0000"), select = "id").recordId
    fun link(company: Long, vararg more: Pair<String, Any?>) = mapOf<String, Any?>("autoInsurerId" to company, "role" to "相手の任意保険", "claimNumber" to "架空-1", "contactPerson" to "架空 担当") + more
}

class Uc080TrafficAccidentsTest : KuraseconTest() {
    private fun Clinic.combinations(patient: Long, on: String = "2026-06-15") = admin.query("insuranceCombinations", "patientId" to patient, "on" to on, select = "name").rows.map { it.text("name") }

    @Test
    fun `UC-080 事故と保険会社を登録すると、支払方法が「確認中」になり、会計で自賠責の組合せを選べる`() {
        val clinic = clinic()
        val patient = clinic.patient()
        clinic.insurance(patient)
        val company = Accidents.insurer(clinic.admin)
        val view = Accidents.register(clinic.admin, patient, "accidentTime" to "18:30", insurers = listOf(Accidents.link(company)))
        assertEquals("治療中", view["accident"].text("status"))
        assertEquals("架空損害保険", view["insurers"].rows.single()["autoInsurer"].text("name"))
        val route = view["routes"].rows.single()
        assertEquals(listOf<String?>("確認中", "2026-06-15", null), listOf("method", "startDate", "endDate").map { route["route"].text(it) })
        assertEquals("自賠責（2026-06-10）", route.text("insuranceName"))
        assertEquals(listOf<String?>("自費", "協会", "自賠責（2026-06-10）"), clinic.combinations(patient))
        // 自院の初診日より前には使えない（BR-316）
        assertEquals(listOf<String?>("自費", "協会"), clinic.combinations(patient, "2026-06-14"))
        assertContains(clinic.admin.refused("addAccidentInsurer", "accidentId" to view["accident"].recordId, "input" to Accidents.link(company), select = "notices").reasons.single(), "すでに登録")
    }

    @Test
    fun `BR-311 事故日と、仕事中や通勤中かどうかだけで登録でき、初診日は今日になる`() {
        val clinic = clinic()
        at("2026-06-15T10:00")
        val view = clinic.admin.mutate("registerTrafficAccident", "patientId" to clinic.patient(), "input" to mapOf("accidentDate" to "2026-06-14", "workRelation" to "不明"), select = TRAFFIC_ACCIDENT)
        assertEquals(listOf<String?>("2026-06-15", "不明"), listOf(view["accident"].text("firstVisitOn"), view["accident"].text("counterpart")))
        assertContains(view["notices"].rows.joinToString { it.asString() }, "健康保険を選べません")
        assertContains(clinic.admin.refused("registerTrafficAccident", "patientId" to clinic.patient(), "input" to mapOf("accidentDate" to "2026-06-16", "workRelation" to "不明"), select = "notices").reasons.joinToString(), "未来")
    }

    @Test
    fun `UC-080 A1 BR-312 仕事中の事故では、労災と合わせた組合せを作り、健康保険を使えないことを示す`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val workers = clinic.admin.mutate("registerAccidentInsurance", "patientId" to patient, "input" to mapOf("kind" to "短期給付"), select = "id").recordId
        val view = Accidents.register(clinic.admin, patient, "workRelation" to "仕事中", accidentInsurance = workers)
        val route = view["routes"].rows.single()
        assertEquals("労災", route["route"].text("method"))
        assertEquals("労災 + 交通事故（2026-06-10）", route.text("insuranceName"))
        assertContains(view["notices"].rows.joinToString { it.asString() }, "健康保険は使えません")
        assertRule("BR-312", clinic.admin.refused("registerTrafficAccident", "patientId" to patient, "input" to Accidents.input("accidentDate" to "2026-06-09"), "accidentInsuranceId" to workers, select = "notices"))
        assertRule("BR-312", clinic.admin.refused("changeTrafficAccident", "id" to view["accident"].recordId, "input" to Accidents.input(), select = "notices"))
    }

    @Test
    fun `UC-080 A2 相手がいない事故では、患者自身の保険を確かめるよう示す`() {
        val clinic = clinic()
        val notices = Accidents.register(clinic.admin, clinic.patient(), "counterpart" to "相手がいない")["notices"].rows.map { it.asString() }
        assertTrue(notices.any { "人身傷害保険" in it })
        assertTrue(notices.any { "相手の自賠責を使えません" in it })
    }

    @Test
    fun `UC-080 A4 A5 BR-310 同じ事故日なら確かめてから登録し、登録済みの事故には後から内容を足せる`() {
        val clinic = clinic()
        val user = clinic.admin
        val patient = clinic.patient()
        val id = Accidents.register(user, patient)["accident"].recordId
        assertRule("BR-310", user.refused("registerTrafficAccident", "patientId" to patient, "input" to Accidents.input(), select = "notices"))
        user.mutate("registerTrafficAccident", "patientId" to patient, "input" to Accidents.input(), "acceptsSameDate" to true, select = "notices")
        val changed = user.mutate("changeTrafficAccident", "id" to id, "input" to Accidents.input("accidentDate" to "2026-06-09", "firstVisitOn" to "2026-06-12", "previousInstitution" to "架空の前医", "previousFirstVisitOn" to "2026-06-09"), select = TRAFFIC_ACCIDENT)
        assertEquals("架空の前医", changed["accident"].text("previousInstitution"))
        val route = changed["routes"].rows.single()
        assertEquals("2026-06-12", route["route"].text("startDate"))
        assertEquals("自賠責（2026-06-09）", route.text("insuranceName"))
        assertEquals(2, user.query("patientTrafficAccidents", "patientId" to patient, select = TRAFFIC_ACCIDENT).rows.count())
    }

    @Test
    fun `UC-080 A3 使わなくなった保険会社は選べず、一覧にも出ない`() {
        val user = clinic().admin
        val company = Accidents.insurer(user)
        user.mutate("changeAutoInsurer", "id" to company, "input" to mapOf("name" to "架空損害保険", "validTo" to "2020-01-01"), select = "id")
        assertEquals(0, user.query("autoInsurers", select = "id").rows.count())
        assertEquals(1, user.query("autoInsurers", "includesAll" to true, select = "id").rows.count())
        assertContains(user.refused("registerAutoInsurer", "input" to mapOf("name" to " ", "phoneNumber" to "x"), select = "id").reasons.joinToString(), "名称")
    }

    @Test
    fun `BR-367 事故を指定した病名は、保険で分けられず、ほかの患者の事故は指定できない`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        clinic.insurance(patient)
        com.sunlightjetrans.kurasecon.medi.Masters.register(clinic.admin, "2026-04-01", "diseases" to listOf(com.sunlightjetrans.kurasecon.medi.Masters.disease("1", "架空の捻挫")))
        val view = Accidents.register(clinic.admin, patient)
        val accident = view["accident"].recordId
        val input = mapOf("diseaseCode" to "1", "scope" to "外来", "startDate" to "2026-06-10", "trafficAccidentId" to accident)
        val disease = doctor.mutate("registerPatientDisease", "patientId" to patient, "input" to input, select = "disease { id patientTrafficAccidentId }")["disease"]
        assertEquals(accident, disease["patientTrafficAccidentId"].asLong())
        val (own, health) = view["routes"].rows.single()["route"]["insuranceCombinationId"].asLong() to clinic.combination(patient, "協会")
        assertRule("BR-367", doctor.refused("splitDiseaseByInsurance", "id" to disease.recordId, "changedOn" to "2026-06-20", "oldCombinationId" to own, "newCombinationId" to health, select = "disease { id }"))
        assertRule("BR-367", doctor.refused("registerPatientDisease", "patientId" to clinic.patient(), "input" to input, select = "disease { id }"))
    }

    @Test
    fun `NFR-011 ほかの医療機関の事故と保険会社は見えない`() {
        val (own, other) = clinic() to clinic()
        val id = Accidents.register(own.admin, own.patient(), insurers = listOf(Accidents.link(Accidents.insurer(own.admin))))["accident"].recordId
        assertEquals(0, other.admin.query("autoInsurers", "includesAll" to true, select = "id").rows.count())
        assertContains(other.admin.refused("changeTrafficAccident", "id" to id, "input" to Accidents.input(), select = "notices").reasons.joinToString(), "見つかりません")
    }
}
