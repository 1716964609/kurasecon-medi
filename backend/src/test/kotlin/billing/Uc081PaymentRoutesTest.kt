package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.karte.Accidents
import com.sunlightjetrans.kurasecon.medi.karte.TRAFFIC_ACCIDENT
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

const val ACCIDENT_LIST = "accidents { patient { id } accident { id } route { route { method } insurerName } tasks { kind message days } } hasMore"

class Uc081PaymentRoutesTest : KuraseconTest() {
    @BeforeTest
    fun clock() = at("2026-06-20T10:00")

    private fun JsonNode.periods() = this["routes"].rows.map { it["route"] }.map { listOf(it.text("method"), it.text("startDate"), it.text("endDate"), it.text("endReason")) }

    @Test
    fun `UC-081 同意を得て説明すると、開始日から一括対応になり、前日までは確認中のまま残る`() {
        val clinic = clinic()
        val user = clinic.admin
        val patient = clinic.patient()
        val accident = Accidents.register(user, patient)["accident"].recordId
        val view = Accidents.lumpSum(user, patient, accident, "2026-06-18")
        assertEquals(listOf(listOf("確認中", "2026-06-15", "2026-06-17", "決定"), listOf("一括対応", "2026-06-18", null, null)), view.periods())
        val route = view["routes"].rows.last()
        assertEquals("架空損害保険", route.text("insurerName"))
        assertEquals("架空の部位", route["route"].text("coveredRange"))
        // 残った「確認中」も、後から決められる
        val all = Accidents.decide(user, accident, Accidents.route("窓口で全額"))
        assertEquals(listOf(listOf("窓口で全額", "2026-06-15", "2026-06-17", "決定"), listOf("一括対応", "2026-06-18", null, null)), all.periods())
        assertRule("BR-316", user.refused("decidePaymentRoute", "accidentId" to accident, "input" to Accidents.route("窓口で全額"), select = "notices"))
    }

    @Test
    fun `BR-315 BR-318 BR-319 一括対応には、保険会社、説明した日、診断書と明細書への同意が要る`() {
        val clinic = clinic()
        val user = clinic.admin
        val patient = clinic.patient()
        val view = Accidents.register(user, patient, insurers = listOf(Accidents.link(Accidents.insurer(user))))
        val accident = view["accident"].recordId
        val insurer = view["insurers"].rows.single()["accidentInsurer"].recordId
        fun refused(vararg more: Pair<String, Any?>) = user.refused("decidePaymentRoute", "accidentId" to accident, "input" to Accidents.route("一括対応", *more), select = "notices")
        assertRule("BR-315", refused("explainedOn" to "2026-06-15"))
        assertRule("BR-318", refused("accidentInsurerId" to insurer))
        assertRule("BR-319", refused("accidentInsurerId" to insurer, "explainedOn" to "2026-06-15"))
        // 診断書への同意だけでは足りない
        Accidents.consent(user, patient, accident, insurer, "診断書")
        assertContains(refused("accidentInsurerId" to insurer, "explainedOn" to "2026-06-15").reasons.single(), "「診療報酬明細書」")
        fun documents() = user.query("paymentRouteDocuments", "accidentInsurerId" to insurer, "method" to "一括対応", select = "document hasConsent").rows.map { it.text("document") to it["hasConsent"].asBoolean() }
        assertEquals(listOf<Pair<String?, Boolean>>("診断書" to true, "診療報酬明細書" to false), documents())
        val consented = Accidents.consent(user, patient, accident, insurer, "診療報酬明細書")
        Accidents.decide(user, accident, Accidents.route("一括対応", "accidentInsurerId" to insurer, "explainedOn" to "2026-06-15"))
        // A5：取り消した日から、文書を渡せない
        user.mutate("revokeDisclosureConsent", "id" to consented["consents"].rows.last()["consent"].recordId, "on" to "2026-06-20", select = "notices")
        assertEquals(listOf<Pair<String?, Boolean>>("診断書" to true, "診療報酬明細書" to false), documents())
        val tasks = user.query("trafficAccidentList", "onlyWithTasks" to true, select = ACCIDENT_LIST)["accidents"].rows.single()["tasks"].rows
        assertEquals("同意書がない", tasks.single().text("kind"))
    }

    @Test
    fun `BR-319 渡す内容のない同意と、ほかの患者のファイルは登録できない`() {
        val clinic = clinic()
        val user = clinic.admin
        val patient = clinic.patient()
        val view = Accidents.register(user, patient, insurers = listOf(Accidents.link(Accidents.insurer(user))))
        val insurer = view["insurers"].rows.single()["accidentInsurer"].recordId
        fun refused(documents: List<String>, file: Long) = user.refused(
            "registerDisclosureConsent", "accidentId" to view["accident"].recordId,
            "input" to mapOf("accidentInsurerId" to insurer, "documents" to documents, "consentedOn" to "2026-06-15", "signer" to "本人", "patientFileId" to file), select = "notices",
        )
        assertRule("BR-319", refused(emptyList(), Accidents.file(user, patient)))
        assertContains(refused(listOf("診断書"), Accidents.file(user, clinic.patient())).reasons.single(), "ほかの患者")
    }

    @Test
    fun `UC-081 A2 支払方法が決まっていない事故を、日数とともに一覧に示し、問い合わせを記録する`() {
        val clinic = clinic()
        val user = clinic.admin
        val (first, second) = clinic.patient() to clinic.patient()
        val accident = Accidents.register(user, first)["accident"].recordId
        val decided = Accidents.register(user, second)["accident"].recordId
        Accidents.decide(user, decided, Accidents.route("窓口で全額"))
        fun list(vararg args: Pair<String, Any?>) = user.query("trafficAccidentList", *args, select = ACCIDENT_LIST)["accidents"].rows
        assertEquals(listOf(decided, accident), list().map { it["accident"].recordId })
        assertEquals(listOf(accident), list("methods" to listOf("確認中")).map { it["accident"].recordId })
        val task = list("onlyWithTasks" to true).single()["tasks"].rows.single()
        assertEquals("支払方法が未定" to 6, task.text("kind") to task["days"].asInt())
        val view = user.mutate("recordInsurerContact", "accidentId" to accident, "input" to mapOf("direction" to "かけた", "kind" to "その他", "content" to "架空の問い合わせ"), select = TRAFFIC_ACCIDENT)
        assertEquals("架空の問い合わせ", view["contacts"].rows.single()["contact"].text("content"))
        assertEquals(0, clinic().admin.query("trafficAccidentList", select = ACCIDENT_LIST)["accidents"].rows.count())
    }

    @Test
    fun `UC-081 UC-080 A1 労災に決めると、事故の分の会計が労災の組合せに移る`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        clinic.insurance(patient)
        val view = Accidents.register(clerk, patient, "workRelation" to "通勤中")
        val accident = view["accident"].recordId
        val session = visit(patient)
        finish(session)
        val own = view["routes"].rows.single()["route"]["insuranceCombinationId"].asLong()
        act("addCalculationUnit", "sessionAccountingId" to accounting(session)["accounting"].recordId, "input" to mapOf("items" to listOf(mapOf("procedureCode" to "6")), "insuranceCombinationId" to own))
        assertEquals("自賠責（2026-06-10）", accounting(session).unit("架空の処置").text("insuranceName"))
        assertRule("BR-312", clerk.refused("decidePaymentRoute", "accidentId" to accident, "input" to Accidents.route("労災"), select = "notices"))
        val workers = clerk.mutate("registerAccidentInsurance", "patientId" to patient, "input" to mapOf("kind" to "短期給付"), select = "id").recordId
        Accidents.decide(clerk, accident, Accidents.route("労災", "accidentInsuranceId" to workers))
        drainQueue()
        val after = accounting(session)
        assertEquals("労災 + 交通事故（2026-06-10）", after.unit("架空の処置").text("insuranceName"))
        // 事故以外の分は動かない
        assertEquals("協会", after.unit("架空の初診料").text("insuranceName"))
        assertTrue(after.messages("赤").none { "使えません" in it })
    }

    @Test
    fun `UC-081 入院中に労災に決めると、入院の保険組合せも日ごとの費用も移る`(): Unit = with(InpatientScene(this)) {
        val patient = clinic.patient()
        clinic.insurance(patient)
        val view = Accidents.register(clerk, patient, "workRelation" to "仕事中")
        val stay = admit(patient)
        insure(stay, patient, "自賠責（2026-06-10）")
        at("2026-06-18T10:00")
        import(stay, "2026-06-15", "2026-06-17")
        drainQueue()
        val workers = clerk.mutate("registerAccidentInsurance", "patientId" to patient, "input" to mapOf("kind" to "短期給付"), select = "id").recordId
        Accidents.decide(clerk, view["accident"].recordId, Accidents.route("労災", "accidentInsuranceId" to workers), "2026-06-17")
        drainQueue()
        val names = calendar(stay)["rows"].rows.flatMap { row -> row["days"].rows.map { it.text("date")!! to row.text("insuranceName")!! } }.groupBy({ it.first }, { it.second }).mapValues { it.value.toSet() }
        assertEquals(mapOf("2026-06-15" to setOf("自賠責（2026-06-10）"), "2026-06-16" to setOf("自賠責（2026-06-10）"), "2026-06-17" to setOf("労災 + 交通事故（2026-06-10）")), names.toSortedMap().toMap())
    }

    @Test
    fun `NFR-011 ほかの医療機関の事故には、支払方法も同意も登録できない`() {
        val own = clinic()
        val accident = Accidents.register(own.admin, own.patient())["accident"].recordId
        assertContains(clinic().admin.refused("decidePaymentRoute", "accidentId" to accident, "input" to Accidents.route("窓口で全額"), select = "notices").reasons.single(), "見つかりません")
    }
}
