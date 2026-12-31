package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters.procedure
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

/** 事故を健康保険（3 割）で診療する場面。[isCovered] なら、保険会社が一部負担金を払う。点数は架空 */
class ThirdPartyScene(private val test: KuraseconTest, isCovered: Boolean = false, vararg more: Pair<String, Any?>) {
    val base = LiabilityScene(test, extraProcedures = listOf(procedure("60", "架空の大きな処置", 2000, "400")))
    val clerk = base.clerk
    val insurer = clerk.mutate("addAccidentInsurer", "accidentId" to base.accident, "input" to Accidents.link(Accidents.insurer(clerk)), select = TRAFFIC_ACCIDENT)["insurers"].rows.last()["accidentInsurer"].recordId
    val view: JsonNode
    val route: Long
    val combination: Long
    val name = "協会（第三者行為 2026-06-10）"

    init {
        val payer = if (isCovered) {
            Accidents.consent(clerk, base.patient, base.accident, insurer, "診療報酬明細書")
            arrayOf<Pair<String, Any?>>("copaymentPayer" to "保険会社", "accidentInsurerId" to insurer)
        } else emptyArray()
        view = Accidents.decide(clerk, base.accident, Accidents.route("健康保険", *payer, *more))
        val decided = view["routes"].rows.single()["route"]
        route = decided.recordId
        combination = decided["insuranceCombinationId"].asLong()
        test.drainQueue()
    }

    fun item(code: String = "6") = mapOf("procedureCode" to code)
    fun treat(day: String = "2026-06-15", code: String = "6", with: Long = combination): Long = base.visit("${day}T10:00:00+09:00").also { base.add(it, item(code), more = mapOf("insuranceCombinationId" to with)) }
    fun confirmAccounting(session: Long) = clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to base.id(session), select = "sessionAccounting { invoice { amount } }")["sessionAccounting"]["invoice"].yen("amount")
    fun charge(session: Long) = base.scene.accounting(session)["charges"].rows.single { it.text("insuranceName") == name }
    fun input(vararg more: Pair<String, Any?>) = mapOf<String, Any?>("paymentRouteId" to route, "scope" to "外来", "periodStart" to "2026-06-15", "periodEnd" to "2026-06-30") + more
    fun confirm(vararg more: Pair<String, Any?>) = clerk.mutate("confirmAccidentStatement", "input" to input(*more), select = STATEMENT)
    fun refuse(vararg more: Pair<String, Any?>) = clerk.refused("confirmAccidentStatement", "input" to input(*more), select = STATEMENT)
    fun months() = clerk.query("accidentMonths", "accidentId" to base.accident, select = ACCIDENT_MONTH_ROW).rows.toList()
    fun notes() = clerk.query("receiptSpecialNotes", "patientId" to base.patient, select = "id code startDate endDate accidentPaymentRouteId").rows.toList()
    fun tasks() = clerk.query("trafficAccidentList", select = ACCIDENT_LIST)["accidents"].rows.flatMap { it["tasks"].rows }.map { it.text("kind") }.toList()
    fun JsonNode.yen(name: String) = text(name)!!.toBigDecimal().toInt()
}

class Uc087ThirdPartyTreatmentTest : KuraseconTest() {
    @BeforeTest
    fun clock() = at("2026-06-30T10:00")

    @Test
    fun `UC-087 BR-350 健康保険に決めると、第三者行為の組合せと月の初めからの特記事項ができ、傷病届を後から登録できる`(): Unit = with(ThirdPartyScene(this)) {
        val decided = view["routes"].rows.single()
        assertEquals(listOf<String?>("健康保険", "患者", "未提出", null, name), listOf("method", "copaymentPayer", "illnessReportStatus", "illnessReportOn").map { decided["route"].text(it) } + decided.text("insuranceName"))
        val note = notes().single()
        assertEquals(listOf("10 第三", "2026-06-01", null, "$route"), listOf("code", "startDate", "endDate", "accidentPaymentRouteId").map { note.text(it) })
        // 自動で付けたものは、手で消せない
        assertRule("BR-350", clerk.refused("removeSpecialNote", "id" to note.recordId))
        assertContains(tasks(), "傷病届が未提出")
        clerk.refused("recordIllnessReport", "routeId" to route, "on" to "2026-07-01", select = TRAFFIC_ACCIDENT)
        clerk.refused("recordIllnessReport", "routeId" to route, "on" to "2026-06-09", select = TRAFFIC_ACCIDENT)
        val reported = clerk.mutate("recordIllnessReport", "routeId" to route, "on" to "2026-06-25", select = TRAFFIC_ACCIDENT)["routes"].rows.single()["route"]
        assertEquals("提出済" to "2026-06-25", reported.text("illnessReportStatus") to reported.text("illnessReportOn"))
        assertTrue("傷病届が未提出" !in tasks())
    }

    @Test
    fun `UC-087 BR-351 BR-354 健康保険の点数、単価、負担割合、上限額で計算し、自賠責との差額を求めない`(): Unit = with(ThirdPartyScene(this)) {
        clerk.mutate("updateCopaymentLimits", "effectiveFrom" to "2026-04-01", "rows" to listOf(mapOf("ageGroup" to "70歳未満", "incomeCategory" to "区分ウ", "baseAmount" to "500")), select = "id")
        val first = treat()
        assertEquals(listOf<Any?>(70, 3, 210, "患者"), charge(first).let { listOf(it["points"].asInt(), it["burdenRate"].asInt(), it.yen("amount"), it["accident"].text("payer")) })
        assertTrue(charge(first)["accident"]["amounts"].isNull)
        clerk.mutate("saveCeilingAmount", "patientId" to base.patient, "input" to mapOf("incomeCategory" to "区分ウ", "validFrom" to "2026-04-01"), select = "id")
        val second = treat("2026-06-20", "60")
        assertEquals(listOf<Any?>(true, 500 - 210), charge(second).let { listOf(it["isLimited"].asBoolean(), it.yen("amount")) })
        // 労災と自賠責だけの項目があると、赤の問題になり、確定できない
        val wrong = base.add(second, base.fee("R02"), more = mapOf("insuranceCombinationId" to combination))
        assertTrue(with(base.scene) { wrong.messages("赤") }.any { "BR-303" in it })
    }

    @Test
    fun `UC-087 A2 BR-353 保険会社が一部負担金を払うと、窓口は 0 円で、一部負担金と文書料だけを保険会社に請求する`(): Unit = with(ThirdPartyScene(this, isCovered = true)) {
        val session = treat()
        assertEquals(listOf<Any?>(3, 0, "架空損害保険"), charge(session).let { listOf(it["burdenRate"].asInt(), it.yen("amount"), it["accident"].text("payer")) })
        at("2026-07-06T10:00")
        assertContains(months().single()["missing"].rows.map { it.text("kind") }, "会計が未確定")
        assertEquals(0, confirmAccounting(session))
        assertEquals(emptyList(), months().single()["missing"].rows.toList())
        val made = confirm()
        // 70 点 × 10 円 × 3 割 ＝ 210 円と、明細書料 3,000 円
        assertEquals(listOf<Any?>("一部負担金の請求", 3210, null), made["statement"].let { listOf(it.text("purpose"), it.yen("billedAmount"), it.text("accidentCertificateId")) })
        assertEquals(700, made["amounts"].yen("technical"))
        assertEquals("架空損害保険", made["header"].text("recipientName"))
        val id = made["statement"].recordId
        assertEquals(3210, clerk.query("insurerClaims", select = INSURER_CLAIM).rows.single()["month"].yen("billedAmount"))
        clerk.mutate("recordStatementSent", "id" to id, "on" to "2026-07-06", select = "status")
        val company = clerk.query("insurerClaims", select = INSURER_CLAIM).rows.single()["insurer"].recordId
        clerk.mutate("registerInsurerPayment", "input" to mapOf("autoInsurerId" to company, "paidOn" to "2026-07-06", "amount" to "3210", "allocations" to listOf(mapOf("statementId" to id, "amount" to "3210"))), select = INSURER_PAYMENT)
        assertEquals("入金済", clerk.query("accidentStatement", "id" to id, select = STATEMENT)["statement"].text("status"))
    }

    @Test
    fun `UC-087 A2 BR-339 会計を直して一部負担金が変わると、請求後変更になる`(): Unit = with(ThirdPartyScene(this, isCovered = true)) {
        val session = treat()
        confirmAccounting(session)
        at("2026-07-06T10:00")
        val first = confirm()["statement"].recordId
        base.add(session, item("7"), more = mapOf("insuranceCombinationId" to combination))
        confirmAccounting(session)
        assertEquals(true, months().single()["statement"]["needsRevision"].asBoolean())
        // 125 点の 3 割は 375 円で、10 円単位にして 380 円
        assertEquals(3380, confirm("replacesId" to first)["statement"].yen("billedAmount"))
    }

    @Test
    fun `UC-087 A2 保険会社が払っても、同じ月の上限額とレセプトは、患者が払うときと同じ`(): Unit = with(ThirdPartyScene(this, isCovered = true)) {
        clerk.mutate("updateCopaymentLimits", "effectiveFrom" to "2026-04-01", "rows" to listOf(mapOf("ageGroup" to "70歳未満", "incomeCategory" to "区分ウ", "baseAmount" to "500")), select = "id")
        clerk.mutate("saveCeilingAmount", "patientId" to base.patient, "input" to mapOf("incomeCategory" to "区分ウ", "validFrom" to "2026-04-01"), select = "id")
        confirmAccounting(treat())
        // 事故でない受診の負担も、保険会社が払った 210 円と合わせて 500 円まで
        val own = treat("2026-06-20", "60", base.clinic.combination(base.patient, "協会"))
        assertEquals(500 - 210, base.scene.accounting(own)["charges"].rows.single { it.text("insuranceName") == "協会" }.yen("amount"))
    }

    @Test
    fun `UC-087 A5 BR-340 患者が払うときは、求めた保険会社を選び、同意があるときだけ、事故の分だけの明細書を渡せる`(): Unit = with(ThirdPartyScene(this)) {
        val session = treat()
        base.add(session, item("7"), more = mapOf("insuranceCombinationId" to base.clinic.combination(base.patient, "協会")))
        confirmAccounting(session)
        assertRule("BR-340", refuse())
        assertRule("BR-340", refuse("recipientInsurerId" to insurer))
        Accidents.consent(clerk, base.patient, base.accident, insurer, "診療報酬明細書")
        assertContains(refuse("recipientInsurerId" to insurer).reasons.joinToString(), "診療月が終わってから")
        at("2026-07-06T10:00")
        val made = confirm("recipientInsurerId" to insurer)
        assertEquals(listOf("架空の処置", "架空の自賠責明細書料"), made["lines"].rows.map { it.text("name") }.toList())
        // 写しなので、診療費は請求しない
        assertEquals(listOf<Any?>("第三者行為の写し", 3700, 3000), made["statement"].let { listOf(it.text("purpose"), it.yen("totalAmount"), it.yen("billedAmount")) })
        assertEquals(700, made["amounts"].yen("technical"))
    }

    @Test
    fun `UC-087 A1 BR-312 仕事中、通勤中、不明の事故と、保険がない日には、健康保険を選べない`() {
        val clinic = clinic()
        val clerk = clinic.admin
        fun refused(patient: Long, work: String) = clerk.refused("decidePaymentRoute", "accidentId" to Accidents.register(clerk, patient, "workRelation" to work)["accident"].recordId, "input" to Accidents.route("健康保険"), select = TRAFFIC_ACCIDENT)
        for (work in listOf("仕事中", "通勤中", "不明")) assertRule("BR-312", refused(clinic.patient().also { clinic.insurance(it) }, work))
        assertRule("BR-312", refused(clinic.patient(), "どちらでもない"))
    }

    @Test
    fun `BR-340 同意がないと、保険会社が一部負担金を払う支払方法にできない`(): Unit = with(LiabilityScene(this)) {
        val insurer = clerk.mutate("addAccidentInsurer", "accidentId" to accident, "input" to Accidents.link(Accidents.insurer(clerk)), select = TRAFFIC_ACCIDENT)["insurers"].rows.last()["accidentInsurer"].recordId
        fun refused(vararg more: Pair<String, Any?>) = clerk.refused("decidePaymentRoute", "accidentId" to accident, "input" to Accidents.route("健康保険", "copaymentPayer" to "保険会社", *more), select = TRAFFIC_ACCIDENT)
        assertRule("BR-315", refused())
        assertRule("BR-319", refused("accidentInsurerId" to insurer))
    }

    @Test
    fun `UC-087 A4 BR-198 BR-352 事故の分とそれ以外があっても、レセプトは 1 枚で「10」が付く`(): Unit = with(ThirdPartyScene(this)) {
        base.scene.disease(base.patient)
        val session = treat()
        base.add(session, item("7"), more = mapOf("insuranceCombinationId" to base.clinic.combination(base.patient, "協会")))
        confirmAccounting(session)
        at("2026-07-06T10:00")
        val receipt = clerk.mutate("openReceipts", "claimMonth" to "2026-07", select = RECEIPTS)["receipts"].rows.single()
        assertEquals(125, receipt["receipt"]["totalPoints"].asInt())
        assertContains(receipt["specialNotes"].rows.joinToString { it.asString() }, "10")
    }

    @Test
    fun `UC-070 BR-206 保留中のレセプトは、支払方法を決めると、保険を確かめるまで解除できない`(): Unit = with(ClaimScene(this)) {
        val patient = settled()
        val receipt = receipts().single()["receipt"].recordId
        val accident = Accidents.register(clerk, patient)["accident"].recordId
        drainQueue()
        clerk.mutate("holdReceipt", "id" to receipt, select = "receipt { id }")
        Accidents.decide(clerk, accident, Accidents.route("健康保険"))
        drainQueue()
        assertEquals("システム保留", clerk.query("heldReceipts", select = "receipt { status }").rows.single()["receipt"].text("status"))
    }

    @Test
    fun `UC-087 健康保険の元にできるのは、医療保険を含むふだんの保険組合せだけ`(): Unit = with(LiabilityScene(this)) {
        val plain = clinic.combination(patient, "協会")
        val route = Accidents.decide(clerk, accident, Accidents.route("健康保険", "insuranceCombinationId" to plain))["routes"].rows.single()
        assertEquals("協会（第三者行為 2026-06-10）", route.text("insuranceName"))
        // 自賠責の組合せは、元にできない
        val other = Accidents.register(clerk, patient, "accidentDate" to "2026-06-11")
        val liability = other["routes"].rows.single()["route"]["insuranceCombinationId"].asLong()
        clerk.refused("decidePaymentRoute", "accidentId" to other["accident"].recordId, "input" to Accidents.route("健康保険", "insuranceCombinationId" to liability), select = TRAFFIC_ACCIDENT)
    }

    @Test
    fun `UC-087 A2 保険会社が払う入院は、公費も合わせてふだんどおり計算し、患者の請求は 0 円で、食事の負担も保険会社に請求する`(): Unit = with(InpatientScene(this.also { at("2026-06-15T10:00") })) {
        LiabilityStandards.register(clerk)
        standard("食")
        fees()
        val patient = clinic.patient().also { clinic.insurance(it) }
        val name = subsidy(patient, "架空の公費", "無", mapOf("scope" to "入外通算", "calculationType" to "月上限", "monthlyLimit" to "500"))
        val accident = Accidents.register(clerk, patient)["accident"].recordId
        val insurer = clerk.mutate("addAccidentInsurer", "accidentId" to accident, "input" to Accidents.link(Accidents.insurer(clerk)), select = TRAFFIC_ACCIDENT)["insurers"].rows.last()["accidentInsurer"].recordId
        Accidents.consent(clerk, patient, accident, insurer, "診療報酬明細書")
        val decided = Accidents.decide(clerk, accident, Accidents.route("健康保険", "copaymentPayer" to "保険会社", "accidentInsurerId" to insurer, "insuranceCombinationId" to clinic.combination(patient, name)))["routes"].rows.single()
        assertEquals("協会 + 架空の公費（第三者行為 2026-06-10）", decided.text("insuranceName"))
        // 同じ内容で、事故でない入院の負担と比べる
        val other = clinic.patient().also { clinic.insurance(it) }
        val program = clerk.query("publicSubsidies", select = "subsidy { id }").rows.first()["subsidy"].recordId
        clerk.mutate("registerPatientSubsidy", "patientId" to other, "input" to mapOf("publicSubsidyId" to program, "payerNumber" to "99999997", "validFrom" to "2026-04-01"), select = "patientSubsidy { id }")
        val stays = listOf(patient to decided.text("insuranceName")!!, other to name).map { (person, insurance) ->
            admit(person, "2026-06-15").also {
                insure(it, person, insurance, "2026-06-15")
                accept(meal(it, on = "2026-06-15"))
            }
        }
        at("2026-06-16T20:00")
        stays.forEach {
            discharge(it)
            import(it, "2026-06-15", "2026-06-16")
        }
        val stay = stays.first()
        val charge = clerk.query("costCalendar", "id" to calendarId(stay), select = "charges { insuranceAmount mealAmount accident { copayment } }")["charges"].rows.single()
        fun JsonNode.yen(name: String) = text(name)!!.toBigDecimal().toInt()
        assertEquals(listOf(0, 0), listOf(charge.yen("insuranceAmount"), charge.yen("mealAmount")))
        val plain = clerk.query("costCalendar", "id" to calendarId(stays.last()), select = "charges { insuranceAmount mealAmount }")["charges"].rows.single()
        assertTrue(plain.yen("mealAmount") > 0 && plain.yen("insuranceAmount") > 0)
        val copayment = plain.yen("insuranceAmount") + plain.yen("mealAmount")
        assertEquals(copayment, charge["accident"].yen("copayment"))
        at("2026-07-06T10:00")
        val input = mapOf("paymentRouteId" to decided["route"].recordId, "scope" to "入院", "periodStart" to "2026-06-15", "periodEnd" to "2026-06-30")
        val invoice = create(stay)
        assertEquals(0, invoice["invoice"].yen("amount"))
        assertContains(clerk.refused("confirmAccidentStatement", "input" to input, select = STATEMENT).reasons.joinToString(), "入院の請求")
        confirm(invoice["invoice"]["invoice"].recordId)
        assertEquals(copayment + 3000, clerk.mutate("confirmAccidentStatement", "input" to input, select = STATEMENT)["statement"].yen("billedAmount"))
    }

    @Test
    fun `NFR-011 ほかの医療機関の傷病届は登録できない`(): Unit = with(ThirdPartyScene(this)) {
        assertEquals("NOT_FOUND", clinic("架空の別の病院").admin.refused("recordIllnessReport", "routeId" to route, "on" to "2026-06-25", select = TRAFFIC_ACCIDENT).code)
    }
}
