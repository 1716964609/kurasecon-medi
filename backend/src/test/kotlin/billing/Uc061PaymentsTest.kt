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
import tools.jackson.databind.JsonNode

/** 点数と金額は、すべて架空のもの */
class Uc061PaymentsTest : KuraseconTest() {
    private val screen = "patient { name } invoice { invoice { id status discountAmount } amount paidAmount balance balanceKind specialCharges { kind amount taxAmount } } insuranceAmount privateAmount " +
        "allocation { insurancePaid insuranceUnpaid privatePaid privateUnpaid } payments { payment { id amount paidAt } methodName receiverName isCanceled } pastUnpaid pastOverpaid defaultPaymentMethodId"
    private val header = "header { institutionName patientNumber patientName visitedOn }"
    private val medicineDocument = "$header medicines { name dose usage amount }"
    private val documents = "kinds receipt { $header charges { insuranceName burdenRate points } sections { section points } totalPoints insuranceAmount privateLines { name amount taxAmount } discountAmount totalAmount paidAmount balance paidAt } " +
        "statement { lines { section names points times } totalPoints privateLines { name amount } insuranceAmount } prescriptions { title lines narcoticLicenseNumber } medicineInformation { $medicineDocument } medicineNotebook { $medicineDocument }"

    private fun JsonNode.yen(name: String) = text(name)?.toBigDecimal()?.stripTrailingZeros()?.toPlainString()
    private fun JsonNode.balance() = this["invoice"].yen("balance") to this["invoice"].text("balanceKind")
    private fun JsonNode.payment(index: Int) = this["payments"].rows[index]["payment"].recordId

    private inner class Desk {
        val scene = OutpatientScene(this@Uc061PaymentsTest)
        val clinic = scene.clinic
        val clerk = scene.clerk
        val patient = clinic.patient().also { clinic.insurance(it) }
        val cash = clerk.mutate("registerPaymentMethod", "input" to mapOf("name" to "架空の現金", "sortOrder" to 1, "isDefaultOutpatient" to true), select = "id").recordId
        val certificate = clerk.mutate("registerNonInsuredService", "input" to mapOf("name" to "架空の診断書", "priceWithTax" to "1100", "taxRate" to 10, "needsConsent" to false, "isPosted" to true), select = "id").recordId

        /** 初診料 100 点（3 割で 300 円）と、診断書 1,100 円の会計を確定する。請求の番号を返す */
        fun invoice(at: String = "2026-06-15T10:00:00+09:00", prepare: (Long) -> Unit = {}): Pair<Long, Long> {
            val session = scene.visit(patient, at)
            scene.request(session, mapOf("nonInsuredServiceId" to certificate))
            prepare(session)
            scene.finish(session)
            confirm(session)
            return session to view(session)["invoice"]["invoice"].recordId
        }

        fun confirm(session: Long) = clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to scene.accounting(session)["accounting"].recordId, select = "difference")
        fun view(session: Long) = clerk.query("sessionPayments", "sessionId" to session, select = screen)
        fun input(amount: Int, method: Long? = cash) = mapOf("amount" to "$amount", "paymentMethodId" to method)
        fun pay(invoice: Long, amount: Int, method: Long? = cash) = clerk.mutate("registerPayment", "invoiceId" to invoice, "input" to input(amount, method), select = screen)
        fun act(name: String, vararg args: Pair<String, Any?>) = clerk.mutate(name, *args, select = screen)
        fun refuse(name: String, vararg args: Pair<String, Any?>) = clerk.refused(name, *args, select = screen).reasons.single()
        fun documents(session: Long, vararg kinds: String) = clerk.query("outpatientDocuments", "sessionId" to session, "kinds" to kinds.toList().ifEmpty { null }, select = documents)
    }

    @Test
    fun `UC-061 請求の内訳と過去の未収を示し、領収すると未収がなくなる`(): Unit = with(Desk()) {
        val (first, _) = invoice()
        at("2026-06-16T09:00")
        val (session, invoice) = invoice("2026-06-16T10:00:00+09:00")
        val before = view(session)
        assertEquals(listOf("300", "1100", "1400", "1400"), listOf(before.yen("insuranceAmount"), before.yen("privateAmount"), before["invoice"].yen("amount"), before.yen("pastUnpaid")))
        assertEquals(cash, before["defaultPaymentMethodId"].asLong(), "最初に選ばれる支払方法")
        val paid = pay(invoice, 1400)
        assertEquals("0" to "なし", paid.balance())
        assertEquals(listOf("架空の現金", "false"), paid["payments"].rows.single().let { listOf(it.text("methodName"), it.text("isCanceled")) })
        assertEquals("0" to "1400", view(first).yen("pastUnpaid") to view(first)["invoice"].yen("balance"))
    }

    @Test
    fun `BR-488 窓口で全額を領収すると精算機の依頼を取り消し、精算機で支払い済みなら窓口では受け取らない`(): Unit = with(Desk()) {
        val (_, first) = invoice()
        fun pending() = clerk.query("pendingMachinePayments", select = "sentAmount").size()
        act("sendToPaymentMachine", "invoiceId" to first)
        pay(first, 400)
        assertEquals(1, pending(), "一部だけなら、まだ精算機で支払える")
        pay(first, 1000)
        assertEquals(0, pending())
        at("2026-06-16T09:00")
        val (_, second) = invoice("2026-06-16T10:00:00+09:00")
        act("sendToPaymentMachine", "invoiceId" to second)
        clerk.mutate("payAtSimulatedMachine", "invoiceId" to second)
        assertRule("BR-488", clerk.refused("registerPayment", "invoiceId" to second, "input" to input(1400), select = screen))
        assertEquals("0" to "なし", act("receivePaymentMachineResult", "invoiceId" to second).balance())
    }

    @Test
    fun `UC-061 A2 画面を閉じても、自動精算機に送って支払いを待っている請求が分かる`(): Unit = with(Desk()) {
        val shown = "patient { id } invoice { invoice { id } balance } sentAmount sentAt paidAmount paidAt"
        fun pending(user: User = clerk) = user.query("pendingMachinePayments", select = shown).rows
        val (_, first) = invoice()
        at("2026-06-16T09:00")
        val (_, second) = invoice("2026-06-16T10:00:00+09:00")
        assertEquals(0, pending().size)
        act("sendToPaymentMachine", "invoiceId" to second)
        at("2026-06-16T12:00")
        act("sendToPaymentMachine", "invoiceId" to first)
        val sent = pending()
        assertEquals(listOf(second, first), sent.map { it["invoice"]["invoice"].recordId }, "送った順")
        assertEquals(listOf("$patient", "1400", "2026-06-16T12:00+09:00", null), sent.last().let { listOf(it["patient"].text("id"), it.yen("sentAmount"), it.text("sentAt"), it.text("paidAmount")) })
        assertEquals(0, pending(clinic("別の架空病院").admin).size, "ほかの医療機関からは見えない")

        clerk.mutate("payAtSimulatedMachine", "invoiceId" to first)
        assertEquals("1400" to "2026-06-16T12:00+09:00", pending().last().let { it.yen("paidAmount") to it.text("paidAt") }, "支払った後も、領収にするまで残る")
        act("receivePaymentMachineResult", "invoiceId" to first)
        assertEquals(listOf(second), pending().map { it["invoice"]["invoice"].recordId })
    }

    @Test
    fun `UC-061 確定していない会計と、変更して確定し直していない会計は領収できない`(): Unit = with(Desk()) {
        val (session, invoice) = invoice()
        scene.act("addCalculationUnit", "sessionAccountingId" to scene.accounting(session)["accounting"].recordId, "input" to mapOf("items" to listOf(mapOf("procedureCode" to "6"))))
        assertContains(refuse("registerPayment", "invoiceId" to invoice, "input" to input(1400)), "もう一度確定")
        confirm(session)
        assertEquals("210" to "未収", pay(invoice, 1400).balance())
    }

    @Test
    fun `UC-061 領収の額と支払方法を確かめる。0 円の領収には支払方法を付けない`(): Unit = with(Desk()) {
        val (_, invoice) = invoice()
        assertContains(refuse("registerPayment", "invoiceId" to invoice, "input" to input(-1)), "0 円以上")
        assertContains(refuse("registerPayment", "invoiceId" to invoice, "input" to input(100, null)), "支払方法")
        assertContains(refuse("registerPayment", "invoiceId" to invoice, "input" to input(0)), "支払方法を付けられません")
        assertContains(refuse("registerPayment", "invoiceId" to invoice, "input" to input(100) + ("paidAt" to "2026-06-15T09:01:00+09:00")), "いまより後")
        assertEquals("1400" to "未収", pay(invoice, 0, null).balance(), "未収のまま登録する")
    }

    @Test
    fun `UC-061 A1 特別の料金と保険の自己負担額を分けて示し、合計を請求額とする`() {
        at("2027-03-10T09:00")
        with(Desk()) {
            clerk.mutate("updateOtcSimilarMedicines", "effectiveFrom" to "2027-03-01", "rows" to listOf(mapOf("medicineCode" to "1", "quarterPrice" to "4.13", "insuredPrice" to "12.37")), select = "id")
            val (session, _) = invoice("2027-03-10T10:00:00+09:00") {
                scene.prescribe(it, scene.rp(1, days = 30, dose = 2).let { rp -> rp + ("items" to listOf(mapOf("facilityMedicineId" to scene.medicines[0], "dose" to "2", "otcJudgement" to mapOf("result" to "○")))) })
            }
            val view = view(session)
            // 初診料 100 点と薬 60 点の 3 割 = 480 円、特別の料金 250 円、診断書 1,100 円
            assertEquals(listOf("480", "1100", "250", "1830"), listOf(view.yen("insuranceAmount"), view.yen("privateAmount"), view["invoice"]["specialCharges"].rows.single().yen("amount"), view["invoice"].yen("amount")))
            val receipt = documents(session)["receipt"]
            assertEquals(listOf<Pair<String?, String?>>("一部保険外療養　架空の薬1（類）" to "250", "架空の診断書" to "1100"), receipt["privateLines"].rows.map { it.text("name") to it.yen("amount") }, "特別の料金は、独立した 1 行にする")
        }
    }

    @Test
    fun `UC-061 A2 自動精算機に患者と金額を送り、支払結果から領収を登録する`(): Unit = with(Desk()) {
        val (session, invoice) = invoice()
        assertContains(refuse("receivePaymentMachineResult", "invoiceId" to invoice), "送っていません")
        clerk.mutate("setSimulatedPaymentMachine", "isAvailable" to false)
        assertContains(refuse("sendToPaymentMachine", "invoiceId" to invoice), "応答がありません")
        clerk.mutate("setSimulatedPaymentMachine", "isAvailable" to true)
        act("sendToPaymentMachine", "invoiceId" to invoice)
        assertContains(refuse("receivePaymentMachineResult", "invoiceId" to invoice), "まだ支払っていません")
        clerk.mutate("payAtSimulatedMachine", "invoiceId" to invoice)
        val paid = act("receivePaymentMachineResult", "invoiceId" to invoice)
        assertEquals("0" to "なし", paid.balance())
        assertEquals(listOf(null, null), paid["payments"].rows.single().let { listOf(it.text("methodName"), it.text("receiverName")) }, "精算機の領収には、支払方法も登録者もない")
        assertContains(refuse("receivePaymentMachineResult", "invoiceId" to invoice), "送っていません", message = "同じ結果を二度受け取らない")
        assertEquals(1, view(session)["payments"].size())
        assertContains(refuse("sendToPaymentMachine", "invoiceId" to invoice), "支払う額がありません")
    }

    @Test
    fun `BR-168 UC-061 A3 一部だけを支払うと、保険診療の分から充て、差額を未収にする`(): Unit = with(Desk()) {
        val (_, invoice) = invoice()
        fun JsonNode.allocation() = this["allocation"].let { listOf(it.yen("insurancePaid"), it.yen("insuranceUnpaid"), it.yen("privatePaid"), it.yen("privateUnpaid")) }
        val first = pay(invoice, 200)
        assertEquals(("1200" to "未収") to listOf<String?>("200", "100", "0", "1100"), first.balance() to first.allocation())
        assertEquals(listOf<String?>("300", "0", "300", "800"), pay(invoice, 400).allocation())
        val over = pay(invoice, 1000)
        assertEquals(("-200" to "過入") to listOf<String?>("300", "0", "1100", "0"), over.balance() to over.allocation())
    }

    @Test
    fun `UC-061 A4 領収の前に、税込の割引額を入力する`(): Unit = with(Desk()) {
        val (session, invoice) = invoice()
        assertContains(refuse("setInvoiceDiscount", "invoiceId" to invoice, "amount" to "1101"), "保険外の費用")
        assertEquals("1300", act("setInvoiceDiscount", "invoiceId" to invoice, "amount" to "100")["invoice"].yen("amount"))
        pay(invoice, 1300)
        assertContains(refuse("setInvoiceDiscount", "invoiceId" to invoice, "amount" to "0"), "領収の前")
        assertEquals("100" to "1300", documents(session)["receipt"].let { it.yen("discountAmount") to it.yen("totalAmount") })
    }

    @Test
    fun `UC-061 A5 領収を取り消すと、マイナスの領収を 1 件登録する`(): Unit = with(Desk()) {
        val (_, invoice) = invoice()
        val payment = pay(invoice, 1400).payment(0)
        at("2026-06-15T11:00")
        val canceled = act("cancelPayment", "paymentId" to payment)
        assertEquals(listOf<Pair<String?, String?>>("1400" to "true", "-1400" to "false"), canceled["payments"].rows.map { it["payment"].yen("amount") to it.text("isCanceled") })
        assertEquals("1400" to "未収", canceled.balance())
        for (id in listOf(payment, canceled.payment(1))) assertContains(refuse("cancelPayment", "paymentId" to id), "取り消した領収")
        assertEquals("0" to "なし", pay(invoice, 1400).balance())
    }

    @Test
    fun `UC-061 A6 間違えた領収を、直すか削除する`(): Unit = with(Desk()) {
        val (_, invoice) = invoice()
        val payment = pay(invoice, 140).payment(0)
        assertEquals("0" to "なし", act("updatePayment", "paymentId" to payment, "input" to input(1400)).balance())
        act("cancelPayment", "paymentId" to payment)
        val removed = act("deletePayment", "paymentId" to payment)
        assertEquals(0 to ("1400" to "未収"), removed["payments"].size() to removed.balance(), "履歴も残らない")
        assertEquals("NOT_FOUND", clerk.refused("updatePayment", "paymentId" to payment, "input" to input(1), select = screen).code)
    }

    @Test
    fun `BR-167 保険の負担額は 10 円単位、自費は税込の単価を 1 円単位にする`(): Unit = with(Desk()) {
        val odd = clerk.mutate("registerNonInsuredService", "input" to mapOf("name" to "架空の材料", "priceWithTax" to "33", "taxRate" to 10, "needsConsent" to false, "isPosted" to true), select = "id").recordId
        // 初診料 100 点と検査 55 点の 3 割 = 465 円 → 470 円
        val (session, _) = invoice { scene.request(it, mapOf("procedureCode" to "7"), mapOf("nonInsuredServiceId" to odd, "quantity" to "3")) }
        assertEquals("470" to "1199", view(session).let { it.yen("insuranceAmount") to it.yen("privateAmount") })
    }

    @Test
    fun `BR-169 C-025 自己負担が 0 円でも、明細書を発行する。領収書は点数表の部ごとに分ける`(): Unit = with(Desk()) {
        clerk.mutate("saveBurdenExemption", "patientId" to patient, "input" to mapOf("kind" to "免除", "validFrom" to "2026-04-01"), select = "id")
        val (session, _) = invoice { scene.prescribe(it, scene.rp(1)); scene.request(it, mapOf("procedureCode" to "7")) }
        val papers = documents(session)
        assertEquals("0", papers["statement"].yen("insuranceAmount"))
        assertEquals(setOf<List<Any?>>(listOf("初・再診料", "架空の初診料", 100, 1), listOf("投薬", "架空の薬1 × 3", 5, 7), listOf("検査", "架空の検査", 55, 1)), papers["statement"]["lines"].rows.map { listOf(it.text("section"), it["names"].rows.single().asString(), it["points"].asInt(), it["times"].asInt()) }.toSet())
        assertEquals(mapOf<String?, Int>("初・再診料" to 100, "投薬" to 35, "検査" to 55), papers["receipt"]["sections"].rows.associate { it.text("section") to it["points"].asInt() })
    }

    @Test
    fun `UC-061 病院の初期設定の帳票を、まとめて印刷する。院外の処方箋と、院内の薬の説明を分ける`(): Unit = with(Desk()) {
        val (session, _) = invoice {
            scene.prescribe(it, scene.rp(1))
            scene.prescribe(it, scene.rp(2), dispensing = "院外")
        }
        val all = documents(session)
        assertEquals(listOf("領収書", "明細書", "処方箋", "薬剤情報", "お薬手帳のシール"), all["kinds"].rows.map { it.asString() })
        assertContains(all["prescriptions"].rows.single()["lines"].toString(), "架空の薬2")
        for (paper in listOf("medicineInformation", "medicineNotebook")) {
            assertEquals(listOf<String?>("架空の薬1", "3錠", "毎食後", "7日分"), all[paper]["medicines"].rows.single().let { listOf(it.text("name"), it.text("dose"), it.text("usage"), it.text("amount")) })
        }
        clerk.mutate("updateMedicalInstitution", "input" to institutionInput("991", "架空病院") + ("outpatientDocuments" to listOf("明細書")), select = "id")
        val few = documents(session)
        assertEquals(listOf(1, 0, 0), listOf(few["kinds"].size(), few["receipt"].size(), few["prescriptions"].size()))
        assertEquals(1, documents(session, "処方箋")["prescriptions"].size(), "設定と違う帳票も選べる")
    }

    @Test
    fun `UC-061 領収書と明細書は、会計を確定してから印刷する`(): Unit = with(Desk()) {
        val session = scene.visit(patient)
        scene.finish(session)
        assertContains(clerk.refusedQuery("outpatientDocuments", "sessionId" to session, select = documents).reasons.single(), "確定してから")
        assertFalse(documents(session, "処方箋")["prescriptions"].rows.any(), "処方がなければ、処方箋もない")
    }

    @Test
    fun `BR-170 UC-059 A5 請求を削除するには、先に領収を削除する。削除すると会計は未確定に戻る`(): Unit = with(Desk()) {
        val (session, invoice) = invoice()
        val payment = pay(invoice, 1400).payment(0)
        val accounting = scene.accounting(session)["accounting"].recordId
        fun cancel() = clerk.mutate("cancelAccountingConfirmation", "sessionAccountingId" to accounting, select = "accounting { status } session { status }")
        assertContains(clerk.refused("cancelAccountingConfirmation", "sessionAccountingId" to accounting, select = "totalPoints").reasons.single(), "先に領収を削除")
        act("deletePayment", "paymentId" to payment)
        assertEquals("未確定" to "会計待", cancel().let { it["accounting"].text("status") to it["session"].text("status") })
        assertEquals(0, view(session).size())
    }

    @Test
    fun `UC-059 A4 領収した後に会計を減らして確定し直すと、過入になる`(): Unit = with(Desk()) {
        val (session, invoice) = invoice()
        pay(invoice, 1400)
        val view = scene.accounting(session)
        with(scene) { act("removeCalculationItems", "calculationItemIds" to listOf(view.itemId("架空の診断書"))) }
        confirm(session)
        assertEquals("-1100" to "過入", view(session).balance())
    }

    @Test
    fun `UC-061 ほかの医療機関の請求は見えず、領収できない`(): Unit = with(Desk()) {
        val (session, invoice) = invoice()
        val payment = pay(invoice, 100).payment(0)
        val stranger = clinic("架空の別の病院").admin
        assertEquals("NOT_FOUND", stranger.refusedQuery("sessionPayments", "sessionId" to session, select = "pastUnpaid").code)
        assertEquals("NOT_FOUND", stranger.refusedQuery("outpatientDocuments", "sessionId" to session, select = "kinds").code)
        assertEquals("NOT_FOUND", stranger.refused("registerPayment", "invoiceId" to invoice, "input" to mapOf("amount" to "0"), select = "pastUnpaid").code)
        assertEquals("NOT_FOUND", stranger.refused("deletePayment", "paymentId" to payment, select = "pastUnpaid").code)
    }
}
