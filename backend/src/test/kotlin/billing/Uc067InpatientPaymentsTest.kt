package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

/** 点数と金額は、すべて架空のもの。1 日の入院は 1,000 点で、3 割の負担は 3,000 円 */
class Uc067InpatientPaymentsTest : KuraseconTest() {
    private val screen = "invoice { amount paidAmount balance balanceKind invoice { excludedFromCollection } } insuranceAmount mealAmount privateAmount " +
        "allocation { insurancePaid insuranceUnpaid privatePaid privateUnpaid } payments { payment { id amount paidAt receivedBy } methodName } pastUnpaid defaultPaymentMethodId"
    private val batch = "batch { id status } succeeded failed remaining lines { item { result errorMessage } }"
    private val receipt = "invoice { patientName departmentName yearMonth issuedOn insuranceAmount mealAmount privateLines { name amount } totalAmount } receivedAmount paidAt methodName paidAmount balance balanceKind"

    private inner class Desk {
        val scene = InpatientScene(this@Uc067InpatientPaymentsTest)
        val clerk: User = scene.clerk
        val cash = method("架空の現金", "isDefaultOutpatient" to true)
        val transfer = method("架空の振込", "isDefaultInpatient" to true)

        private fun method(name: String, vararg more: Pair<String, Any?>) =
            clerk.mutate("registerPaymentMethod", "input" to mapOf("name" to name, "sortOrder" to 1) + more, select = "id").recordId

        /** 確定した請求の番号 */
        fun billed(stay: Long = scene.finished()): Long = with(scene) { create(stay).invoiceId().also { confirm(it) } }

        fun input(amount: Int, method: Long? = transfer) = mapOf("amount" to "$amount", "paymentMethodId" to method)
        fun pay(invoice: Long, amount: Int, method: Long? = transfer) = clerk.mutate("registerPayment", "invoiceId" to invoice, "input" to input(amount, method), select = screen)
        fun view(invoice: Long) = clerk.query("invoicePayments", "invoiceId" to invoice, select = screen)
        fun JsonNode.payment(index: Int = 0) = this["payments"].rows[index]["payment"].recordId
        fun states(vararg wanted: String) = clerk.query("inpatientCollections", "yearMonth" to "2026-06", "states" to wanted.toList().ifEmpty { null }, select = "state invoice { invoice { id } }").rows
            .associate { it["invoice"]["invoice"].recordId to it.text("state") }
        fun start(vararg invoices: Long, more: Map<String, Any?> = emptyMap()): JsonNode {
            val id = clerk.mutate("startInpatientPaymentBatch", "invoiceIds" to invoices.toList(), *more.toList().toTypedArray(), select = batch)["batch"].recordId
            drainQueue()
            return clerk.query("invoiceBatch", "id" to id, select = batch)
        }
        fun csv(scope: String = "入院", user: User = clerk) = user.query("exportInvoiceBalances", "scope" to scope, "from" to "2026-06-01", "to" to "2026-06-30").asString().trim().split("\r\n").map { it.split(",") }
        fun exclude(invoice: Long, isExcluded: Boolean) = clerk.mutate("setInvoiceExcludedFromCollection", "invoiceId" to invoice, "isExcluded" to isExcluded, select = screen)
    }

    @Test
    fun `UC-067 一覧は未収、過入金、全額領収を示し、領収すると変わる`(): Unit = with(Desk()) {
        val invoices = List(4) { billed() }
        pay(invoices[1], 1000)
        pay(invoices[2], 3000)
        pay(invoices[3], 5000)
        assertEquals(invoices.zip(listOf<String?>("未収", "未収", "全額領収", "過入")).toMap(), states())
        assertEquals(setOf(invoices[3]), states("過入").keys)
        val done = pay(invoices[1], 2000)
        with(scene) { assertEquals("0" to "なし", done["invoice"].yen("balance") to done["invoice"].text("balanceKind")) }
        assertEquals("全額領収", states()[invoices[1]])
    }

    @Test
    fun `UC-067 UC-057 領収書を印刷し、差額ベッド代と食事の標準負担額を分けて記載する`(): Unit = with(Desk()) {
        with(scene) {
            fees()
            val patient = clinic.patient("架空 花子")
            clinic.insurance(patient)
            val room = privateRoom() // 税抜 5,000 円
            val stay = admit(patient, room = room)
            consent(patient, stay, room)
            meal(stay)
            discharge(stay)
            import(stay)
            val meals = calendar(stay).days("食事（Ⅱ）").values.sum() * 400
            val invoice = billed(stay)
            at("2026-06-20T10:00")
            val paid = pay(invoice, 4000)
            assertEquals(listOf("3000", "$meals", "5500"), listOf("insuranceAmount", "mealAmount", "privateAmount").map { paid.yen(it) })
            // 保険診療と食事に充ててから、保険外の費用に充てる
            assertEquals(listOf("${minOf(4000, 3000 + meals)}", "${maxOf(0, 1000 - meals)}"), listOf("insurancePaid", "privatePaid").map { paid["allocation"].yen(it) })
            val document = clerk.query("inpatientReceipt", "paymentId" to paid.payment(), select = receipt)
            assertEquals(listOf<String?>("架空 花子", "内科", "2026-06", "2026-06-20"), listOf("patientName", "departmentName", "yearMonth", "issuedOn").map(document["invoice"]::text))
            assertEquals(listOf("3000", "$meals", "${8500 + meals}"), listOf("insuranceAmount", "mealAmount", "totalAmount").map { document["invoice"].yen(it) })
            assertEquals("5500", document["invoice"]["privateLines"].rows.single().yen("amount"))
            assertEquals(listOf("4000", "4000", "${4500 + meals}"), listOf("receivedAmount", "paidAmount", "balance").map { document.yen(it) })
            assertEquals("架空の振込" to "未収", document.text("methodName") to document.text("balanceKind"))
        }
    }

    @Test
    fun `UC-067 A1 FR-119 入院と外来の未収と過入金を CSV に出力する`(): Unit = with(Desk()) {
        val unpaid = billed()
        val overpaid = billed()
        val settled = billed()
        pay(unpaid, 1000)
        pay(overpaid, 3500)
        pay(settled, 3000)
        scene.create(scene.finished()) // 確定していない請求は、まだ回収しない
        val lines = csv()
        assertEquals(listOf("区分", "患者番号", "氏名", "診療月", "請求日", "請求額", "領収額", "差額"), lines.first())
        assertEquals(listOf(listOf("未収", "2026-06", "2026-06-15", "3000", "1000", "2000"), listOf("過入", "2026-06", "2026-06-15", "3000", "3500", "500")), lines.drop(1).map { listOf(it[0]) + it.drop(3) })
        assertEquals(1, csv("外来").size, "入院の請求は、外来の一覧に入らない")
        assertContains(clerk.refusedQuery("exportInvoiceBalances", "scope" to "入院", "from" to "2025-06-01", "to" to "2026-06-01").reasons.single(), "1 年まで")
    }

    @Test
    fun `UC-067 A1 外来の未収は、受診日とともに出力する`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        clinic.insurance(patient)
        val session = visit(patient)
        finish(session)
        clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to accounting(session)["accounting"].recordId, select = "difference")
        val lines = clerk.query("exportInvoiceBalances", "scope" to "外来", "from" to "2026-06-15", "to" to "2026-06-15").asString().trim().split("\r\n").map { it.split(",") }
        assertEquals("受診日", lines[0][3])
        assertEquals(listOf("未収", "2026-06-15", "2026-06-15", "300", "0", "300"), listOf(lines[1][0]) + lines[1].drop(3))
        assertEquals(2, lines.size)
    }

    @Test
    fun `UC-067 A2 BR-194 選んだ請求をまとめて全額領収にし、0 円の請求も全額領収として扱う`(): Unit = with(Desk()) {
        val patient = scene.clinic.patient()
        scene.clinic.insurance(patient)
        clerk.mutate("saveBurdenExemption", "patientId" to patient, "input" to mapOf("kind" to "免除", "validFrom" to "2026-04-01"), select = "id")
        val zero = billed(scene.finished(patient = patient))
        val full = billed()
        val partial = billed()
        pay(partial, 1000)
        val done = billed()
        pay(done, 3000)
        val paidAt = "2026-06-15T09:30+09:00"
        val result = start(zero, full, partial, done, more = mapOf("paidAt" to "2026-06-15T09:30:00+09:00"))
        assertEquals(listOf<String?>("成功", "成功", "成功", "失敗"), result["lines"].rows.map { it["item"].text("result") })
        assertContains(result["lines"][3]["item"].text("errorMessage")!!, "すでに全額を領収")
        assertEquals(setOf<String?>("全額領収"), states().values.toSet())
        with(scene) {
            fun last(invoice: Long) = view(invoice)["payments"].rows.last().let { Triple(it["payment"].yen("amount"), it.text("methodName"), it["payment"].text("paidAt")) }
            assertEquals(listOf<Triple<String, String?, String?>>(Triple("0", null, paidAt), Triple("3000", "架空の振込", paidAt), Triple("2000", "架空の振込", paidAt)), listOf(zero, full, partial).map(::last), "支払方法は、入院の初期値になる")
            assertEquals(clerk.staffId, view(full)["payments"][0]["payment"]["receivedBy"].asLong(), "一括処理を始めた職員が、登録者になる")
        }
    }

    @Test
    fun `BR-194 過入金を含むものは、一括で登録できない`(): Unit = with(Desk()) {
        val unpaid = billed()
        val overpaid = billed()
        pay(overpaid, 5000)
        val refusal = clerk.refused("startInpatientPaymentBatch", "invoiceIds" to listOf(unpaid, overpaid), select = batch)
        assertEquals("BR-194", refusal.rule)
        assertContains(refusal.reasons.single(), "患者番号 P2")
        drainQueue()
        assertEquals("未収", states()[unpaid], "一つも登録しない")
    }

    @Test
    fun `UC-067 A3 回収対象外の印を付けた請求は、未収の一覧に出ず、領収もできない`(): Unit = with(Desk()) {
        val invoice = billed()
        assertEquals("true", exclude(invoice, true)["invoice"]["invoice"].text("excludedFromCollection"))
        assertEquals(1, csv().size)
        assertContains(clerk.refused("registerPayment", "invoiceId" to invoice, "input" to input(3000), select = screen).reasons.single(), "回収対象外")
        exclude(invoice, false)
        assertEquals(2, csv().size)
        assertEquals("なし", pay(invoice, 3000)["invoice"].text("balanceKind"))
    }

    @Test
    fun `BR-195 支払方法の初期値は外来と入院で別で、入院の領収の支払方法は登録し直して変える`(): Unit = with(Desk()) {
        val invoice = billed()
        assertEquals(transfer, view(invoice)["defaultPaymentMethodId"].asLong())
        val payment = pay(invoice, 3000).payment()
        assertEquals("BR-195", clerk.refused("updatePayment", "paymentId" to payment, "input" to input(3000, cash), select = screen).rule)
        with(scene) { assertEquals("2000", clerk.mutate("updatePayment", "paymentId" to payment, "input" to input(2000), select = screen)["invoice"].yen("paidAmount"), "金額だけなら直せる") }
        clerk.mutate("deletePayment", "paymentId" to payment, select = screen)
        assertEquals("架空の現金", pay(invoice, 3000, cash)["payments"].rows.single().text("methodName"))
    }

    @Test
    fun `BR-196 取消のマイナスの領収書は、入院では印刷できない`(): Unit = with(Desk()) {
        val invoice = billed()
        val payment = pay(invoice, 3000).payment()
        val minus = clerk.mutate("cancelPayment", "paymentId" to payment, select = screen).payment(1)
        val refusal = clerk.refusedQuery("inpatientReceipt", "paymentId" to minus, select = receipt)
        assertEquals("BR-196", refusal.rule)
        assertContains(refusal.reasons.single(), "手書き")
        assertContains(clerk.refusedQuery("inpatientReceipt", "paymentId" to payment, select = receipt).reasons.single(), "取り消した領収")
    }

    @Test
    fun `UC-067 確定していない請求と、作成した後に変わった請求は領収できず、未収のまま残る`(): Unit = with(Desk()) {
        val stay = scene.finished()
        val invoice = with(scene) { create(stay).invoiceId() }
        fun reason() = clerk.refused("registerPayment", "invoiceId" to invoice, "input" to input(3000), select = screen).reasons.single()
        assertContains(reason(), "確定した請求だけ")
        scene.confirm(invoice)
        scene.add(stay, "6", "2026-06-15")
        assertContains(reason(), "作り直してから")
        assertEquals("失敗", start(invoice)["lines"][0]["item"].text("result"))
        assertEquals("未収", states()[invoice])
        assertFalse(view(invoice)["payments"].rows.any())
    }

    @Test
    fun `NFR-011 UC-067 ほかの医療機関の請求と領収は見えず、領収もできない`(): Unit = with(Desk()) {
        val invoice = billed()
        val payment = pay(invoice, 1000).payment()
        val stranger = clinic("架空の別の病院").admin
        assertTrue(stranger.query("inpatientCollections", "yearMonth" to "2026-06", select = "state").rows.none())
        assertEquals(1, csv(user = stranger).size)
        val refusals = listOf(
            stranger.refusedQuery("invoicePayments", "invoiceId" to invoice, select = screen), stranger.refusedQuery("inpatientReceipt", "paymentId" to payment, select = receipt),
            stranger.refused("startInpatientPaymentBatch", "invoiceIds" to listOf(invoice), select = batch), stranger.refused("setInvoiceExcludedFromCollection", "invoiceId" to invoice, "isExcluded" to true, select = screen),
        )
        assertEquals(setOf("NOT_FOUND"), refusals.map { it.code }.toSet())
    }
}
