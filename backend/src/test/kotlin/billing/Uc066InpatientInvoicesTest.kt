package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.TestApp
import com.sunlightjetrans.kurasecon.medi.common.QueueWorker
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 点数、食事の標準負担額、公費は、すべて架空の値。高額療養費の上限額は、BR-192 と BR-193（C-026）の値 */
class Uc066InpatientInvoicesTest : KuraseconTest() {
    private val batch = "batch { id status finishedAt } succeeded failed remaining lines { patient { patientNumber } yearMonth item { result errorMessage } }"

    private fun InpatientScene.pay(invoice: Long, amount: Int) {
        val method = clerk.mutate("registerPaymentMethod", "input" to mapOf("name" to "架空の現金", "sortOrder" to 1), select = "id").recordId
        clerk.mutate("registerPayment", "invoiceId" to invoice, "input" to mapOf("amount" to "$amount", "paymentMethodId" to method), select = "pastUnpaid")
    }

    @Test
    fun `UC-066 一覧は、未作成、退院請求、定期請求、作成済み、作成後の変更を示す`(): Unit = with(InpatientScene(this)) {
        val staying = admit(clinic.patient())
        val discharged = finished()
        val created = finished()
        val changed = finished()
        create(created)
        create(changed)
        add(changed, "6", "2026-06-15")
        assertEquals(listOf<String?>("未作成", "退院請求の対象", "作成済み", "作成後に変更あり"), listOf(staying, discharged, created, changed).map { stateOf(it) })
        assertEquals(listOf(discharged), billings("2026-06", "退院請求の対象", "定期請求の対象").map { it["hospitalization"].recordId })
        at("2026-07-01T10:00")
        assertEquals("定期請求の対象", stateOf(staying), "月が終わると、入院中の患者の定期請求ができる")
    }

    @Test
    fun `UC-066 請求を作成し、確定し、最後の診療科と今日の発行日を入れて印刷する`(): Unit = with(InpatientScene(this)) {
        fees()
        val patient = clinic.patient("架空 花子")
        clinic.insurance(patient)
        val stay = admit(patient)
        treat(stay, "6")
        meal(stay)
        night("2026-06-16")
        at("2026-06-16T10:00")
        val plan = mapOf("startDate" to "2026-06-16", "departmentId" to clinic.department("外科"), "doctorId" to clinic.doctor().staffId)
        clerk.mutate("completeDepartmentChange", "id" to clerk.mutate("planDepartmentChange", "hospitalizationId" to stay, "input" to plan, select = "id").recordId, select = "hospitalization { id }")
        discharge(stay)
        import(stay, "2026-06-16", "2026-06-16")
        // 2,070 点の 3 割 6,210 円と、1 食 400 円（架空）の 3 食または 6 食
        val meals = calendar(stay).days("食事（Ⅱ）").values.sum()
        val created = create(stay)
        assertEquals("作成済（未確定）", created["invoice"]["invoice"].text("status"))
        assertEquals("${6210 + 400 * meals}", created.amount())
        assertEquals(listOf("2070", "6210", "${400 * meals}", "0"), created["burdens"].rows.single().let { row -> listOf("totalPoints", "insuranceBurden", "mealBurden", "privateBurden").map { row.yen(it) } })
        assertContains(clerk.refused("printInpatientInvoices", "invoiceIds" to listOf(created.invoiceId()), select = "skippedInvoiceIds").reasons.single(), "確定してから")
        assertEquals("確定済", confirm(created.invoiceId())[0]["invoice"]["invoice"].text("status"))
        at("2026-06-20T10:00")
        val document = print(created.invoiceId())["documents"].rows.single()
        assertEquals(listOf<String?>("架空　花子", "2026-06-15", "2026-06-16", "外科", "2026-06-20"), listOf("patientName", "from", "to", "departmentName", "issuedOn").map(document::text))
        assertEquals(mapOf<String?, String?>("処置" to "70", "入院料等" to "2000"), document["sections"].rows.associate { it.text("section") to it.text("points") })
        assertEquals("${6210 + 400 * meals}", document.yen("totalAmount"))
    }

    @Test
    fun `UC-025 退院日までの費用を取り込むと、退院請求の金額を表示する`(): Unit = with(InpatientScene(this)) {
        val patient = clinic.patient()
        clinic.insurance(patient)
        val stay = admit(patient)
        treat(stay, "6")
        night("2026-06-16")
        at("2026-06-16T10:00")
        discharge(stay)
        assertContains(clerk.refused("createInpatientInvoice", "costCalendarId" to calendarId(stay), select = "calendar { id }").reasons.single(), "費用を取り込んでいない日があります：2026-06-16")
        import(stay, "2026-06-16", "2026-06-16")
        assertEquals("6210", calendar(stay).yen("patientAmount"), "2 日分の入院料と処置で 2,070 点。3 割")
        assertEquals("退院請求の対象", stateOf(stay))
        assertEquals("6210", create(stay).amount())
    }

    @Test
    fun `UC-025 A2 同じ日に再び入院した費用は競合になり、医事課が処理するまで請求できない`(): Unit = with(InpatientScene(this)) {
        val patient = clinic.patient()
        clinic.insurance(patient)
        val first = finished("2026-06-15", patient)
        val second = admit(patient)
        import(second)
        val conflict = clerk.query("openInpatientCostConflicts", select = "conflict { id } patient { patientNumber } serviceDate").rows.single()
        assertEquals("2026-06-15", conflict.text("serviceDate"))
        discharge(second)
        val waiting = listOf(first, second).filter { calendar(it)["conflicts"].rows.any() }
        assertTrue(waiting.isNotEmpty())
        for (stay in waiting) assertContains(clerk.refused("createInpatientInvoice", "costCalendarId" to calendarId(stay), select = "calendar { id }").reasons.joinToString(), "処理していない競合")
    }

    @Test
    fun `UC-066 赤い問題、取り込んでいない日、月の途中では、請求を作成できない`(): Unit = with(InpatientScene(this)) {
        fun reason(stay: Long) = clerk.refused("createInpatientInvoice", "costCalendarId" to calendarId(stay), select = "calendar { id }").reasons.joinToString()
        val staying = admit(clinic.patient())
        import(staying)
        assertContains(reason(staying), "月が終わるか、退院した後に")
        val missing = admit(clinic.patient())
        discharge(missing)
        assertContains(reason(missing), "費用を取り込んでいない日があります：2026-06-15")
        val red = finished()
        val service = clerk.mutate("registerNonInsuredService", "input" to mapOf("name" to "架空の文書料", "priceWithTax" to "3300", "taxRate" to 10, "needsConsent" to true, "isPosted" to true), select = "id").recordId
        clerk.mutate("addCalendarUnit", "calendarId" to calendarId(red), "dates" to listOf("2026-06-15"), "input" to mapOf("items" to listOf(mapOf("nonInsuredServiceId" to service))), select = "totalPoints")
        assertContains(reason(red), "同意がない")
        assertEquals("1", billings().single { it["hospitalization"].recordId == red }.text("redProblems"))
        assertTrue(billings().all { it["invoice"].isNull }, "失敗したときは、請求は作成されない")
    }

    @Test
    fun `UC-066 A1 FR-116 費用が変わった請求は、取り消して作り直す`(): Unit = with(InpatientScene(this)) {
        val stay = finished()
        val old = create(stay).invoiceId()
        confirm(old)
        add(stay, "6", "2026-06-15")
        assertEquals("作成後に変更あり", stateOf(stay))
        assertContains(clerk.refused("confirmInpatientInvoices", "invoiceIds" to listOf(old), select = INPATIENT_INVOICE).reasons.single(), "取り消して作り直してください")
        assertContains(clerk.refused("createInpatientInvoice", "costCalendarId" to calendarId(stay), select = "calendar { id }").reasons.single(), "先に取り消してください")
        assertEquals("取消済", clerk.mutate("cancelInpatientInvoice", "invoiceId" to old, select = INPATIENT_INVOICE)["invoice"]["invoice"].text("status"))
        assertEquals("退院請求の対象", stateOf(stay))
        assertEquals("3210", create(stay).amount(), "1,070 点の 3 割")
    }

    @Test
    fun `UC-066 A1 保険か限度額が変わると、請求後変更になる`(): Unit = with(InpatientScene(this)) {
        limits("2026-04-01", 500, null, null)
        val patients = (1..2).map { clinic.patient() }
        val insurances = patients.map { clinic.insurance(it) }
        val stays = patients.map { finished(patient = it) }
        stays.forEach { create(it) }
        ceiling(patients[0])
        clerk.mutate("updateHealthInsurance", "id" to insurances[1], "input" to clinic.insuranceInput(1), select = "isClaimable")
        drainQueue()
        assertEquals(listOf<String?>("作成後に変更あり", "作成後に変更あり"), stays.map { stateOf(it) })
        for ((stay, amount) in stays.zip(listOf("500", "1000"))) {
            clerk.mutate("cancelInpatientInvoice", "invoiceId" to clerk.query("inpatientBillings", "yearMonth" to "2026-06", select = "hospitalization { id } invoice { invoice { id } }").rows.first { it["hospitalization"].recordId == stay }.invoiceId(), select = "calendar { id }")
            assertEquals(amount, create(stay).amount())
        }
        // 金額が変わらない変更では、作り直さなくてよい
        clerk.mutate("saveCeilingAmount", "patientId" to patients[1], "input" to mapOf("incomeCategory" to "区分ウ", "validFrom" to "2026-07-01"), select = "id")
        drainQueue()
        assertEquals("作成済み", stateOf(stays[1]))
    }

    @Test
    fun `UC-066 A2 BR-190 複数の請求を裏側で 1 件ずつ作成し、失敗したものは原因を一覧にして続ける`(): Unit = with(InpatientScene(this)) {
        val first = finished()
        val missing = admit(clinic.patient())
        discharge(missing)
        val last = finished()
        val started = clerk.mutate("startInpatientInvoiceBatch", "costCalendarIds" to listOf(first, missing, last).map { calendarId(it) }, select = batch)
        assertEquals("処理中" to "3", started["batch"].text("status") to started.text("remaining"), "操作した画面は、終わるのを待たない")
        drainQueue()
        val result = clerk.query("invoiceBatch", "id" to started["batch"].recordId, select = batch)
        assertEquals(listOf<String?>("成功", "失敗", "成功"), result["lines"].rows.map { it["item"].text("result") })
        assertContains(result["lines"][1]["item"].text("errorMessage")!!, "費用を取り込んでいない日があります")
        assertEquals("完了" to true, result["batch"].text("status") to (result["batch"].text("finishedAt") != null))
        assertEquals(listOf<String?>("作成済み", "退院請求の対象", "作成済み"), listOf(first, missing, last).map { stateOf(it) })
    }

    @Test
    fun `UC-066 A3 一括処理を中断すると、作成済みのものは残り、残りは作成しない`(): Unit = with(InpatientScene(this)) {
        val stays = (1..2).map { finished() }
        val started = clerk.mutate("startInpatientInvoiceBatch", "costCalendarIds" to stays.map { calendarId(it) }, select = batch)["batch"].recordId
        val worker = TestApp.koin.get<QueueWorker>()
        worker.step()
        assertEquals("中断", clerk.mutate("stopInvoiceBatch", "id" to started, select = batch)["batch"].text("status"))
        drainQueue()
        val result = clerk.query("invoiceBatch", "id" to started, select = batch)
        assertEquals(listOf<String?>("1", "0", "1"), listOf("succeeded", "failed", "remaining").map(result::text))
        assertEquals(listOf<String?>("作成済み", "退院請求の対象"), stays.map { stateOf(it) })
        assertContains(clerk.refused("stopInvoiceBatch", "id" to started, select = "succeeded").reasons.single(), "すでに終わっています")
    }

    @Test
    fun `UC-066 A4 FR-115 退院日までの概算を見ても、請求もカレンダーも変わらない`(): Unit = with(InpatientScene(this)) {
        fees()
        val patient = clinic.patient()
        clinic.insurance(patient)
        val stay = admit(patient)
        treat(stay, "6")
        meal(stay)
        night("2026-06-16")
        val before = calendar(stay)
        val estimate = clerk.query("estimateInpatientCharges", "hospitalizationId" to stay, "through" to "2026-07-02", select = "totalAmount months { yearMonth points amount problems }")
        // 6 月は 16 日、7 月は 2 日。1 日 1,000 点と 3 食（400 円は架空）
        assertEquals(listOf("2026-06" to "${(16000 + 70) * 3 + 400 * 48}", "2026-07" to "${2000 * 3 + 400 * 6}"), estimate["months"].rows.map { it.text("yearMonth")!! to it.text("amount")!! })
        assertEquals("${(16070 + 2000) * 3 + 400 * 54}", estimate.text("totalAmount"))
        assertEquals(before, calendar(stay))
        assertEquals("入院中", clerk.query("hospitalization", "id" to stay, select = "hospitalization { status }")["hospitalization"].text("status"))
        assertEquals("未作成", stateOf(stay))
        assertEquals(1, clerk.query("costCalendars", "hospitalizationId" to stay, select = "id").size())
        clerk.refusedQuery("estimateInpatientCharges", "hospitalizationId" to stay, "through" to "2027-06-15", select = "totalAmount")
    }

    @Test
    fun `UC-066 A4 DPC の患者の概算は、退院日までの包括の点数を含む`(): Unit = with(DpcScene(this)) {
        val patient = clinic.patient()
        clinic.insurance(patient)
        val stay = admit(patient)
        disease(patient, "1", "医療資源を最も投入")
        decide(stay)
        val estimate = clerk.query("estimateInpatientCharges", "hospitalizationId" to stay, "through" to "2026-06-20", select = "months { points charges { dpcPoints insuranceAmount } }")["months"].rows.single()
        // 分類の 1～5 日目は 3,001 点、6 日目は 2,000 点。係数は 1.2550（DpcScene の架空の値）
        val points = BigDecimal(3001 * 5 + 2000).multiply(BigDecimal("1.2550")).setScale(0, RoundingMode.HALF_UP).toInt()
        assertEquals("$points", estimate["charges"][0].text("dpcPoints"))
        assertEquals(1, show(stay)["monthlyAmounts"].rows.single()["days1"].asInt(), "決めた分類の計算は変わらない")
    }

    @Test
    fun `UC-066 A5 領収済みの請求は、作り直せない`(): Unit = with(InpatientScene(this)) {
        val stay = finished()
        val invoice = create(stay).invoiceId()
        confirm(invoice)
        pay(invoice, 3000)
        assertContains(clerk.refused("createInpatientInvoice", "costCalendarId" to calendarId(stay), select = "calendar { id }").reasons.single(), "すでに領収した請求")
        assertContains(clerk.refused("cancelInpatientInvoice", "invoiceId" to invoice, select = "calendar { id }").reasons.single(), "領収済み")
    }

    @Test
    fun `BR-191 0 円の請求書を印刷しない設定にできる`(): Unit = with(InpatientScene(this)) {
        val patient = clinic.patient()
        clinic.insurance(patient)
        clerk.mutate("saveBurdenExemption", "patientId" to patient, "input" to mapOf("kind" to "免除", "validFrom" to "2026-04-01"), select = "id")
        val zero = create(finished(patient = patient)).also { assertEquals("0", it.amount()) }.invoiceId()
        val other = create(finished()).invoiceId()
        confirm(zero, other)
        assertEquals(2, print(zero, other)["documents"].size())
        clerk.mutate("updateMedicalInstitution", "input" to institutionInput("9999999", "架空病院") + ("skipsZeroInvoice" to true), select = "id")
        val printed = print(zero, other)
        assertEquals(1 to listOf(zero), printed["documents"].size() to printed["skippedInvoiceIds"].rows.map { it.asLong() })
    }

    @Test
    fun `BR-192 BR-193 FR-117 区分ウで医療費が 100 万円のとき、2026 年 8 月の上限は 92,940 円、多数回該当は 44,400 円`(): Unit = with(InpatientScene(this)) {
        limits("2026-04-01", 70000, 200000, 40000) // 7 月までの額は、架空の値
        limits("2026-08-01", 85800, 286000, 44400)
        fun bill(on: String, vararg more: Pair<String, Any?>): String? {
            val patient = clinic.patient()
            clinic.insurance(patient)
            ceiling(patient, "区分ウ", *more)
            val stay = finished(on, patient)
            add(stay, "18", on, 198) // 入院料 1,000 点と 500 点 × 198 で、10 万点
            return create(stay, on.take(7)).amount()
        }
        assertEquals("78000", bill("2026-07-31"), "診療月の 7 月の上限を使う。70,000 円 +（100 万円 - 20 万円）× 1%")
        assertEquals("92940", bill("2026-08-01"))
        assertEquals("44400", bill("2026-08-02", "isMultipleApplicable" to true))
    }

    @Test
    fun `FR-117 同じ月に二度入院しても、上限は 1 か月分だけにする`(): Unit = with(InpatientScene(this)) {
        limits("2026-04-01", 4000, null, null)
        val patient = clinic.patient()
        clinic.insurance(patient)
        ceiling(patient)
        val first = finished("2026-06-10", patient)
        val second = finished("2026-06-15", patient)
        assertEquals(listOf<String?>("3000", "1000"), listOf(first, second).map { create(it).amount() })
        assertEquals("true", calendar(second)["charges"][0].text("isLimited"))
        add(first, "18", "2026-06-10")
        assertEquals(listOf("作成後に変更あり", "作成後に変更あり"), listOf(first, second).map { stateOf(it) }, "先の入院の費用が増えると、後の入院の負担額も変わる")
    }

    @Test
    fun `BR-183 UC-066 食事の標準負担額は、所得区分と長期入院で変わり、公費の助成があれば 0 円になる`(): Unit = with(InpatientScene(this)) {
        fees()
        limits("2026-04-01", 99999, null, null)
        clerk.mutate("updateCopaymentLimits", "effectiveFrom" to "2026-05-01", "rows" to listOf("区分ウ", "区分オ").map { mapOf("ageGroup" to "70歳未満", "incomeCategory" to it, "baseAmount" to "99999") }, select = "id")
        fun mealBurden(prepare: (Long) -> String): String? {
            val patient = clinic.patient()
            clinic.insurance(patient)
            val insurance = prepare(patient)
            val stay = admit(patient)
            insure(stay, patient, insurance)
            meal(stay)
            import(stay)
            return calendar(stay)["charges"][0].text("mealAmount")
        }
        assertEquals("1200", mealBurden { "協会" })
        assertEquals("600", mealBurden { ceiling(it, "区分オ").let { "協会" } })
        assertEquals("450", mealBurden { ceiling(it, "区分オ", "isLongTerm" to true).let { "協会" } })
        assertEquals("0", mealBurden { subsidy(it, "架空の食事も助成する公費", "有", mapOf("scope" to "入院", "calculationType" to "負担なし")) })
        assertEquals("600", mealBurden { subsidy(it, "架空の食事を半額にする公費", "半額", mapOf("scope" to "入院", "calculationType" to "負担なし")) })
    }

    @Test
    fun `UC-066 公費の月の上限は外来と入院を通算し、1 日の上限は日ごとに計算する`(): Unit = with(InpatientScene(this)) {
        val combined = clinic.patient()
        clinic.insurance(combined)
        val monthly = subsidy(combined, "架空の月額の公費", "無", mapOf("scope" to "入外通算", "calculationType" to "月上限", "monthlyLimit" to "2500"))
        val session = clinic.session(combined, doctor)
        doctor.mutate("openOutpatientRecord", "sessionId" to session, select = "session { id }")
        doctor.mutate("saveOutpatientRecord", "sessionId" to session, "input" to mapOf("content" to "架空の診療録"), select = "id")
        doctor.mutate("finishConsultation", "sessionId" to session, select = "session { id }")
        drainQueue()
        val accounting = clerk.mutate("openSessionAccounting", "sessionId" to session, select = "accounting { id }")["accounting"].recordId
        clerk.mutate("addCalculationUnit", "sessionAccountingId" to accounting, "input" to mapOf("insuranceCombinationId" to clinic.combination(combined, monthly), "items" to listOf(mapOf("procedureCode" to "18"))), select = "totalPoints")
        assertEquals("1000", create(finished(patient = combined, insurance = monthly)).amount(), "上限 2,500 円のうち、外来で 1,500 円を受け取った")
        val daily = clinic.patient()
        clinic.insurance(daily)
        val byDay = subsidy(daily, "架空の日額の公費", "無", mapOf("scope" to "入院", "calculationType" to "日上限", "dailyLimit" to "500"))
        at("2026-06-17T10:00")
        val stay = admit(daily, "2026-06-15")
        insure(stay, daily, byDay)
        discharge(stay)
        import(stay)
        assertEquals("1500", create(stay).amount(), "1 日 500 円までで、3 日分")
    }

    @Test
    fun `FR-092 UC-066 負担額と食事の標準負担額を書き換えて請求できる`(): Unit = with(InpatientScene(this)) {
        val stay = finished()
        val invoice = create(stay, "2026-06", "overriddenAmount" to "1000", "overriddenMealAmount" to "200")
        assertEquals("1200", invoice.amount())
        assertEquals("3000", invoice["invoice"]["invoice"].yen("insuranceAmount"), "計算した額は、そのまま残る")
    }

    @Test
    fun `NFR-011 UC-066 ほかの医療機関の請求は見えず、作成も取消もできない`(): Unit = with(InpatientScene(this)) {
        val stay = finished()
        val invoice = create(stay).invoiceId()
        val started = clerk.mutate("startInpatientInvoiceBatch", "costCalendarIds" to listOf(calendarId(stay)), select = batch)["batch"].recordId
        val calendar = calendarId(stay)
        val stranger = clinic("架空の別の病院").admin
        assertEquals(0, stranger.query("inpatientBillings", "yearMonth" to "2026-06", select = "state").size())
        val refusals = listOf(
            stranger.refused("createInpatientInvoice", "costCalendarId" to calendar, select = "calendar { id }"), stranger.refused("cancelInpatientInvoice", "invoiceId" to invoice, select = "calendar { id }"),
            stranger.refused("startInpatientInvoiceBatch", "costCalendarIds" to listOf(calendar), select = "succeeded"), stranger.refusedQuery("invoiceBatch", "id" to started, select = "succeeded"),
            stranger.refusedQuery("estimateInpatientCharges", "hospitalizationId" to stay, "through" to "2026-06-15", select = "totalAmount"),
        )
        assertEquals(setOf("NOT_FOUND"), refusals.map { it.code }.toSet())
    }
}
