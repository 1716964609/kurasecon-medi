package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.karte.Accidents
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

const val STATEMENT = "statement { id accidentPaymentRouteId purpose version replacesId scope periodStart periodEnd actualDays accidentCertificateId technicalPoints medicinePoints totalAmount billedAmount status needsRevision sentOn dueOn patientFileId } " +
    "lines { categoryCode statementColumn name points amount times remark } amounts { technical medicine examination other total } header { recipientName patientName claimNumber diseaseNames institutionName } missing { kind message assignee }"
const val ACCIDENT_MONTH_ROW = "treatmentMonth scope route { id method } insurerName periodStart periodEnd actualDays amounts { total } billedAmount certificate { id } statement { id version status needsRevision } revisedAmount difference missing { kind assignee } isOngoing"
const val INSURER_CLAIM = "patient { patientNumber } accident { id } insurer { id name } claimNumber isLate month { $ACCIDENT_MONTH_ROW }"

/** 明細書の場面。6 月に一括対応で受診し、7 月に請求する。内容はすべて架空 */
class StatementScene(private val test: KuraseconTest, method: String? = "一括対応") {
    val certificates = Certificates(LiabilityScene(test))
    val base = certificates.base
    val clerk = base.clerk
    val route: Long
    val sessions = mutableListOf<Long>()
    val disease = certificates.disease()

    init {
        val view = if (method == "一括対応") Accidents.lumpSum(clerk, base.patient, base.accident) else Accidents.decide(clerk, base.accident, Accidents.route(method!!))
        route = view["routes"].rows.first()["route"].recordId
        test.drainQueue()
    }

    fun confirmAccounting(session: Long) = clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to base.id(session), select = "difference")

    /** 再診料（労災・自賠責）だけの受診。1,430 円の 1.2 倍で 1,716 円 */
    fun treated(day: String = "2026-06-15", hour: Int = 10): Long = certificates.treated("${day}T$hour:00:00+09:00").also { sessions += it; confirmAccounting(it) }
    fun certify(days: Int, from: String = "2026-06-15", to: String = "2026-06-30", vararg more: Pair<String, Any?>): Long =
        with(certificates) { confirm(save(input(disease, days, from, to, *more)).certificateId()).certificateId() }

    fun input(vararg more: Pair<String, Any?>) = mapOf<String, Any?>("paymentRouteId" to route, "scope" to "外来", "periodStart" to "2026-06-15", "periodEnd" to "2026-06-30") + more
    fun preview(vararg more: Pair<String, Any?>) = clerk.query("previewAccidentStatement", "input" to input(*more), select = STATEMENT)
    fun confirm(vararg more: Pair<String, Any?>) = clerk.mutate("confirmAccidentStatement", "input" to input(*more), select = STATEMENT)
    fun refuse(vararg more: Pair<String, Any?>) = clerk.refused("confirmAccidentStatement", "input" to input(*more), select = STATEMENT)
    fun months() = clerk.query("accidentMonths", "accidentId" to base.accident, select = ACCIDENT_MONTH_ROW).rows.toList()
    fun claims(vararg args: Pair<String, Any?>) = clerk.query("insurerClaims", *args, select = INSURER_CLAIM).rows.toList()

    /** 6 月に 2 日受診し、診断書を書き、7 月になった */
    fun ready(): StatementScene = apply {
        test.at("2026-06-30T10:00")
        treated("2026-06-15")
        treated("2026-06-20")
        certify(2)
        test.at("2026-07-06T10:00")
    }

    fun JsonNode.statementId() = this["statement"].recordId
    fun JsonNode.kinds() = this["missing"].rows.map { it.text("kind") }
}

class Uc084AccidentStatementsTest : KuraseconTest() {
    @BeforeTest
    fun clock() = at("2026-06-30T10:00")

    private fun JsonNode.yen(name: String) = text(name)!!.toBigDecimal().toInt()

    @Test
    fun `UC-084 事故の分を欄ごとに集計し、文書料を加えた明細書を確定し、送付日と入金予定日を登録する`(): Unit = with(StatementScene(this).ready()) {
        val month = months().single()
        assertEquals(listOf<String?>("2026-06", "外来", "2026-06-15", "2026-06-30", "架空損害保険"), listOf("treatmentMonth", "scope", "periodStart", "periodEnd", "insurerName").map { month.text(it) })
        assertEquals(emptyList(), month.kinds())
        val preview = preview()
        assertEquals("作成中" to 0L, preview["statement"].text("status") to preview.statementId())
        // 1,430 円 × 2 日 × 1.2 ＝ 3,432 円、診断書料 5,000 円、明細書料 3,000 円
        assertEquals(listOf(0, 0, 3432, 8000, 11432), listOf("technical", "medicine", "examination", "other", "total").map { preview["amounts"].yen(it) })
        assertEquals(11432, month.yen("billedAmount"))
        assertEquals(listOf<Triple<String?, String?, Int>>(Triple("診察", "再診料（労災・自賠責）", 2), Triple("文書料", "架空の自賠責診断書料", 1), Triple("文書料", "架空の自賠責明細書料", 1)), preview["lines"].rows.map { Triple(it.text("statementColumn"), it.text("name"), it["times"].asInt()) }.toList())
        val made = confirm()
        assertEquals(listOf<String?>("確定", "一括対応の請求", "1", "2"), listOf("status", "purpose", "version", "actualDays").map { made["statement"].text(it) })
        assertEquals(listOf<String?>("架空損害保険", "架空-1"), listOf(made["header"].text("recipientName"), made["header"].text("claimNumber")))
        assertContains(clerk.query("patientFiles", "patientId" to base.patient, select = "title").rows.map { it.text("title")!! }.joinToString(), "自賠責の明細書 2026-06 外来")
        val sent = clerk.mutate("recordStatementSent", "id" to made.statementId(), "on" to "2026-07-06", select = "status sentOn dueOn")
        assertEquals(listOf<String?>("送付済", "2026-07-06", "2026-08-31"), listOf("status", "sentOn", "dueOn").map { sent.text(it) })
        assertEquals("2026-09-15", clerk.mutate("changeStatementDueDate", "id" to made.statementId(), "on" to "2026-09-15", select = "dueOn").text("dueOn"))
        assertRule("BR-337", clerk.refused("changeStatementDueDate", "id" to made.statementId(), "on" to "2026-07-01", select = "dueOn"))
    }

    @Test
    fun `UC-084 A1 会計、診断書、同意書の足りないものと、頼む相手を示し、そろうまで作れない`(): Unit = with(StatementScene(this)) {
        val open = certificates.treated("2026-06-15T10:00:00+09:00")
        val draft = with(certificates) { save(input(disease, 1)).certificateId() }
        at("2026-07-06T10:00")
        assertEquals(listOf<Pair<String?, String?>>("会計が未確定" to "医事課", "診断書が下書き" to base.scene.doctor.let { clerk.query("patientTrafficAccidents", "patientId" to base.patient, select = "certificates { doctorName }").rows.single()["certificates"].rows.single().text("doctorName") }), months().single()["missing"].rows.map { it.text("kind") to it.text("assignee") })
        assertEquals(2, refuse().reasons.size)
        confirmAccounting(open)
        certificates.confirm(draft)
        assertEquals(emptyList(), months().single().kinds())
        val consent = clerk.query("patientTrafficAccidents", "patientId" to base.patient, select = "consents { consent { id } }").rows.single()["consents"].rows.single()["consent"].recordId
        clerk.mutate("revokeDisclosureConsent", "id" to consent, "on" to "2026-07-06", select = "notices")
        assertEquals(listOf<String?>("同意書がない"), claims("treatmentMonth" to "2026-06").single()["month"].kinds())
        assertRule("BR-340", refuse())
    }

    @Test
    fun `UC-084 事前条件 診療中の月の明細書は作れない`(): Unit = with(StatementScene(this)) {
        treated("2026-06-15")
        certify(1, to = "2026-06-30")
        assertEquals(true, months().single()["isOngoing"].asBoolean())
        assertContains(refuse().reasons.single(), "診療月が終わってから")
        at("2026-07-01T10:00")
        assertEquals(false, months().single()["isOngoing"].asBoolean())
        confirm()
    }

    @Test
    fun `UC-084 A2 BR-338 BR-339 会計が変わると請求後変更になり、新しい版を作っても文書料は二度加えない`(): Unit = with(StatementScene(this).ready()) {
        val session = sessions.first()
        val first = confirm()
        clerk.mutate("recordStatementSent", "id" to first.statementId(), "on" to "2026-07-06", select = "status")
        base.add(session, base.fee("R03"))
        val changed = months().single()
        assertEquals(true, changed["statement"]["needsRevision"].asBoolean())
        // 920 円の 1.2 倍
        assertEquals(listOf(11432 + 1104, 1104), listOf(changed.yen("revisedAmount"), changed.yen("difference")))
        assertContains(refuse("replacesId" to first.statementId()).reasons.single(), "会計")
        confirmAccounting(session)
        assertRule("BR-339", refuse())
        val second = confirm("replacesId" to first.statementId())
        assertEquals(listOf("2", "${first.statementId()}"), listOf(second["statement"].text("version"), second["statement"].text("replacesId")))
        assertEquals(11432 + 1104, second["statement"].yen("totalAmount"))
        val old = clerk.query("accidentStatement", "id" to first.statementId(), select = STATEMENT)
        assertEquals("取消済" to 11432, old["statement"].text("status") to old["statement"].yen("totalAmount"))
        assertRule("BR-339", refuse("replacesId" to first.statementId()))
        assertEquals(listOf(second.statementId()), months().map { it["statement"].recordId })
    }

    @Test
    fun `UC-084 A2 会計を元に戻すと、請求後変更の印を外す`(): Unit = with(StatementScene(this).ready()) {
        val session = sessions.first()
        confirm()
        val view = base.add(session, base.fee("R03"))
        fun isChanged() = months().single()["statement"]["needsRevision"].asBoolean()
        assertTrue(isChanged())
        val item = with(base.scene) { view.unit("再診時療養指導管理料")["items"].rows.single()["item"].recordId }
        base.scene.act("removeCalculationItems", "calculationItemIds" to listOf(item))
        assertEquals(false, isChanged())
    }

    @Test
    fun `NFR-048 確定した明細書は、保険会社、傷病名、料金が変わっても、同じ内容を返す`(): Unit = with(StatementScene(this).ready()) {
        val made = confirm()
        val company = claims().single()["insurer"].recordId
        clerk.mutate("changeAutoInsurer", "id" to company, "input" to mapOf("name" to "架空の新しい損害保険"), select = "id")
        base.scene.doctor.mutate("updatePatientDisease", "id" to disease, "input" to mapOf("diseaseCode" to "2", "scope" to "外来", "startDate" to "2026-06-15", "trafficAccidentId" to base.accident), select = "disease { id }")
        assertEquals(made, clerk.query("accidentStatement", "id" to made.statementId(), select = STATEMENT))
    }

    @Test
    fun `BR-335 期間は診療月ごとにし、2 か月分は、診断書も 2 か月分のときだけまとめられる`(): Unit = with(StatementScene(this)) {
        treated("2026-06-15")
        at("2026-07-31T10:00")
        treated("2026-07-10")
        assertRule("BR-335", refuse("periodEnd" to "2026-06-20"))
        assertRule("BR-335", refuse("periodStart" to "2026-06-10"))
        val june = certify(1)
        assertRule("BR-335", refuse("periodEnd" to "2026-07-31"))
        // 2 か月分の診断書に差し替える
        with(certificates) { confirm(save(input(disease, 2, to = "2026-07-31", more = arrayOf("outcome" to "治癒", "healedOn" to "2026-07-31")), june).certificateId()) }
        at("2026-08-03T10:00")
        val both = confirm("periodEnd" to "2026-07-31")
        assertEquals(listOf("2", "${1716 * 2 + 8000}"), listOf(both["statement"].text("actualDays"), "${both["statement"].yen("totalAmount")}"))
        assertEquals(1, months().size)
        assertRule("BR-339", refuse())
    }

    @Test
    fun `BR-335 BR-338 外来と入院は別の明細書にし、同じ診断書の診断書料は 1 回だけ加える`(): Unit = with(StatementScene(this)) {
        treated("2026-06-15")
        at("2026-06-20T10:00")
        val ward = base.clinic.ward("架空の一般病棟")
        val stay = base.clinic.admit(base.patient, base.scene.doctor, "2026-06-20", "wardId" to ward, "roomId" to base.clinic.room(ward))
        clerk.mutate("setHospitalizationInsurance", "hospitalizationId" to stay, "insuranceCombinationId" to base.combination, "startDate" to "2026-06-20", select = "hospitalization { id }")
        at("2026-06-22T10:00")
        clerk.mutate("completeDischarge", "hospitalizationId" to stay, "dischargeDestination" to "家庭", select = "hospitalization { id }")
        clerk.mutate("importInpatientCosts", "hospitalizationId" to stay, "from" to "2026-06-20", "to" to "2026-06-22", select = "id")
        val calendar = clerk.query("costCalendars", "hospitalizationId" to stay, select = "id").rows.single().recordId
        clerk.mutate("addCalendarUnit", "calendarId" to calendar, "dates" to listOf("2026-06-20", "2026-06-21"), "input" to mapOf("items" to listOf(base.fee("R06") + ("unitPrice" to "5000"))), select = "totalPoints")
        at("2026-06-30T10:00")
        certify(1, more = arrayOf("inpatientDays" to 3))
        at("2026-07-06T10:00")
        assertEquals(listOf<String?>("外来", "入院"), months().map { it.text("scope") })
        val outpatient = confirm()
        val inpatient = confirm("scope" to "入院")
        assertEquals(1716 + 8000, outpatient["statement"].yen("totalAmount"))
        // 室料 5,000 円の 1.2 倍を 2 日。診断書料は、外来の明細書に入れた
        assertEquals(12000 + 3000, inpatient["statement"].yen("totalAmount"))
        assertEquals("3", inpatient["statement"].text("actualDays"), "入院した日と退院した日を、それぞれ 1 日と数える")
        // 外来の明細書を作り直しても、診断書料は外来に残る
        assertEquals(1716 + 8000, preview("replacesId" to outpatient.statementId())["statement"].yen("totalAmount"))
    }

    @Test
    fun `BR-308 BR-322 薬の名前と量、部位を摘要に書き、行の合計が欄の合計と一致する`(): Unit = with(StatementScene(this)) {
        val session = certificates.treated("2026-06-15T10:00:00+09:00")
        base.add(session, mapOf("medicineCode" to "11", "quantity" to "3"), more = mapOf("categoryCode" to "21"))
        base.add(session, mapOf("procedureCode" to "6"))
        confirmAccounting(session)
        certify(1)
        at("2026-07-01T10:00")
        val made = confirm()
        val lines = made["lines"].rows.toList()
        assertContains(lines.single { it.text("statementColumn") == "薬剤等" }.text("remark")!!, "架空の先発品 × 3")
        for ((column, total) in listOf("技術" to "technicalPoints", "薬剤等" to "medicinePoints")) {
            assertEquals(made["statement"][total].asInt(), lines.filter { it.text("statementColumn") == column }.sumOf { it["points"].asInt() * it["times"].asInt() })
        }
        assertTrue(lines.all { it["points"].isNull != it["amount"].isNull })
    }

    @Test
    fun `UC-084 A4 複数の患者をまとめて作り、作れなかったものは理由を返して続ける`(): Unit = with(StatementScene(this).ready()) {
        val results = clerk.mutate(
            "confirmAccidentStatements", "inputs" to listOf(input("periodStart" to "2026-06-16"), input(), input()), select = "periodStart statement { statement { id status } } reasons",
        ).rows.toList()
        assertEquals(listOf(false, true, false), results.map { !it["statement"].isNull })
        assertContains(results[0]["reasons"][0].asString(), "診療月ごと")
        assertContains(results[2]["reasons"][0].asString(), "すでにあります")
        assertEquals("確定", months().single()["statement"].text("status"))
    }

    @Test
    fun `UC-084 手順 1 BR-336 保険会社への請求の一覧を、診療月と保険会社で絞り、翌月末を過ぎても送っていないものを示す`(): Unit = with(StatementScene(this).ready()) {
        val claim = claims().single()
        assertEquals("架空損害保険" to false, claim["insurer"].text("name") to claim["isLate"].asBoolean())
        assertEquals(1, claims("treatmentMonth" to "2026-06", "autoInsurerId" to claim["insurer"].recordId).size)
        assertEquals(0, claims("treatmentMonth" to "2026-07").size)
        assertEquals(0, claims("autoInsurerId" to Accidents.insurer(clerk, "架空の別の保険")).size)
        at("2026-08-01T10:00")
        assertEquals(true, claims().single()["isLate"].asBoolean())
        // 1 年より前でも、終わっていない請求は残る
        val made = confirm()
        clerk.mutate("recordStatementSent", "id" to made.statementId(), "on" to "2026-08-01", select = "status")
        at("2027-12-01T10:00")
        assertEquals(listOf(made.statementId()), claims().map { it["month"]["statement"].recordId })
    }

    @Test
    fun `UC-084 手順 6 BR-340 保険会社ごとに、明細書と診断書をまとめ、同意が取り消されていれば読み出せない`(): Unit = with(StatementScene(this).ready()) {
        val made = confirm().statementId()
        fun mailing() = clerk.query("insurerMailings", "statementIds" to listOf(made), select = "recipientName totalAmount statements { statement { id } } certificates { patientName }")
        val sheet = mailing().rows.single()
        assertEquals(Triple<String?, Int, Int>("架空損害保険", 11432, 1), Triple(sheet.text("recipientName"), sheet.yen("totalAmount"), sheet["certificates"].size()))
        val consent = clerk.query("patientTrafficAccidents", "patientId" to base.patient, select = "consents { consent { id } }").rows.single()["consents"].rows.single()["consent"].recordId
        clerk.mutate("revokeDisclosureConsent", "id" to consent, "on" to "2026-07-06", select = "notices")
        assertRule("BR-340", clerk.refusedQuery("accidentStatement", "id" to made, select = STATEMENT))
        assertRule("BR-340", clerk.refusedQuery("insurerMailings", "statementIds" to listOf(made), select = "recipientName"))
        assertRule("BR-340", clerk.refused("recordStatementSent", "id" to made, "on" to "2026-07-06", select = "status"))
    }

    @Test
    fun `UC-079 BR-305 明細書に使った計算基準は、同じ適用開始日で置き換えられない`(): Unit = with(StatementScene(this).ready()) {
        val service = LiabilityStandards.service(clerk, "架空の別の診断書料", 5500)
        val input = mapOf("method" to "自賠責の基準", "technicalRatePercent" to 10, "certificateServiceId" to service, "statementServiceId" to service, "residualCertificateServiceId" to service)
        confirm()
        assertRule("BR-305", clerk.refused("registerAutoLiabilityStandard", "effectiveFrom" to "2026-04-01", "input" to input, select = STANDARD))
    }

    @Test
    fun `NFR-011 ほかの医療機関の明細書は見えず、作れない`(): Unit = with(StatementScene(this).ready()) {
        val made = confirm().statementId()
        val stranger = clinic("架空の別の病院").admin
        assertEquals(0, stranger.query("insurerClaims", select = "isLate").size())
        for ((name, args) in listOf("accidentStatement" to ("id" to made), "accidentMonths" to ("accidentId" to base.accident), "previewAccidentStatement" to ("input" to input()))) {
            assertEquals("NOT_FOUND", stranger.refusedQuery(name, args, select = if (name == "accidentMonths") "scope" else "statement { id }").code, name)
        }
        assertEquals("NOT_FOUND", stranger.refused("recordStatementSent", "id" to made, "on" to "2026-07-06", select = "id").code)
        assertEquals("確定", months().single()["statement"].text("status"))
    }
}
