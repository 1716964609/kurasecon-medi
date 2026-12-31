package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.karte.addName
import com.sunlightjetrans.kurasecon.medi.karte.decoded
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import java.io.File
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

private const val TRAVEL_STATEMENT = "institutionName institutionAddress institutionPhoneNumber patientNumber romanName officialName birthDate visitedOn issuedOn lines { section sectionInEnglish amount } diseaseNames totalAmount paidAmount"

/** 点数と金額は、すべて架空の値 */
class Uc104TravelInsuranceStatementsTest : KuraseconTest() {
    private fun JsonNode.yen(name: String) = text(name)!!.toBigDecimal().stripTrailingZeros().toPlainString()
    private fun JsonNode.lines() = this["lines"].rows.associate { it.text("section") to it.yen("amount") }

    private inner class Desk(burdenRate: Int? = 3) {
        val scene = OutpatientScene(this@Uc104TravelInsuranceStatementsTest)
        val clerk = scene.clerk
        val patient = scene.clinic.patient("架空 暁明").also { if (burdenRate != null) scene.clinic.insurance(it, burdenRate) }
        val cash = clerk.mutate("registerPaymentMethod", "input" to mapOf("name" to "架空の現金", "sortOrder" to 1), select = "id").recordId
        val certificate = clerk.mutate("registerNonInsuredService", "input" to mapOf("name" to "架空の診断書", "priceWithTax" to "1100", "taxRate" to 10, "needsConsent" to false, "isPosted" to true), select = "id").recordId

        /** 初診料 100 点、薬 35 点、処置 70 点、診断書 1,100 円 */
        fun finished(): Long = scene.visit(patient).also { session ->
            scene.disease(patient)
            scene.prescribe(session, scene.rp(1))
            scene.request(session, mapOf("procedureCode" to "6"), mapOf("nonInsuredServiceId" to certificate))
            scene.finish(session)
        }

        fun confirm(session: Long, vararg more: Pair<String, Any?>) = clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to scene.accounting(session)["accounting"].recordId, *more, select = "difference")
        fun invoice(session: Long) = clerk.query("sessionPayments", "sessionId" to session, select = "invoice { invoice { id } amount }")["invoice"]
        fun pay(session: Long, amount: Int) = clerk.mutate("registerPayment", "invoiceId" to invoice(session)["invoice"].recordId, "input" to mapOf("amount" to "$amount", "paymentMethodId" to cash), select = "pastUnpaid")
        fun statement(session: Long) = clerk.query("travelInsuranceStatement", "sessionId" to session, select = TRAVEL_STATEMENT)
        fun refusal(session: Long) = clerk.refusedQuery("travelInsuranceStatement", "sessionId" to session, select = TRAVEL_STATEMENT).reasons.single()
    }

    @Test
    fun `UC-104 BR-483 領収した額を、領収書と同じ分類に分け、分類だけを英語でも示す`(): Unit = with(Desk()) {
        clerk.addName(patient, "KAKUU SHAOMING")
        val session = finished()
        confirm(session)
        pay(session, 1720)
        at("2026-06-16T09:00")
        val shown = statement(session)
        assertEquals(listOf<String?>("架空病院", "KAKUU SHAOMING", "架空 暁明", "1980-04-01", "2026-06-15", "2026-06-16"), listOf("institutionName", "romanName", "officialName", "birthDate", "visitedOn", "issuedOn").map(shown::text))
        // 保険の負担 620 円を、1,000 円、350 円、700 円の割合で分け、1 円ずつの残りを端数の大きい順に足す
        assertEquals(mapOf<String?, String>("初・再診料" to "302", "投薬" to "106", "処置" to "212", "保険外負担" to "1100"), shown.lines())
        assertEquals(listOf<String?>("Charges not covered by insurance", "Consultation", "Medical procedures", "Medication"), shown["lines"].rows.map { it.text("sectionInEnglish") }.sortedBy { it })
        assertEquals("1720" to "1720", shown.yen("totalAmount") to shown.yen("paidAmount"))
        assertEquals(listOf("架空のかぜ"), shown["diseaseNames"].rows.map { it.asString() }, "病名は日本語のまま")
    }

    @Test
    fun `UC-104 確定して領収するまでは断る`(): Unit = with(Desk()) {
        val session = finished()
        assertContains(refusal(session), "会計を確定して領収してから")
        confirm(session)
        assertContains(refusal(session), "領収が終わっていません")
        pay(session, 1000)
        assertContains(refusal(session), "領収が終わっていません")
        pay(session, 720)
        statement(session)
    }

    @Test
    fun `UC-104 額を書き換えた会計と、保険のない患者の会計でも、分類の合計は請求した額と同じになる`() {
        with(Desk(burdenRate = null)) {
            val session = finished()
            confirm(session, "overriddenAmount" to "4111")
            pay(session, 5211)
            val shown = statement(session)
            assertEquals("5211", shown.yen("totalAmount"))
            assertEquals(5211, shown.lines().values.sumOf { it.toInt() })
            assertEquals("2005", shown.lines()["初・再診料"])
        }
    }

    @Test
    fun `UC-104 手順 4 BR-484 渡した明細を、日本語と英語の PDF で患者のファイルに残し、金額は円だけで書く`(): Unit = with(Desk()) {
        val session = finished()
        confirm(session)
        pay(session, 1720)
        assertNull(statement(session).text("romanName"))
        assertContains(clerk.refused("saveTravelInsuranceStatement", "sessionId" to session, select = "id").reasons.single(), "ローマ字の氏名がありません", message = "A2")
        assertEquals(0, clerk.query("patientFiles", "patientId" to patient, select = "id").size())
        clerk.addName(patient, "KAKUU XIAOMING", source = "本人の申し出")
        clerk.addName(patient, "KAKUU SHAOMING")
        val file = clerk.mutate("saveTravelInsuranceStatement", "sessionId" to session, select = "id title mimeType storageKey patientId")
        assertEquals(listOf<String?>("旅行保険の明細 2026-06-15", "application/pdf", "$patient"), listOf("title", "mimeType", "patientId").map(file::text))
        val content = clerk.download(file.text("storageKey")!!).second
        File("build/tmp/travel-insurance.pdf").apply { parentFile.mkdirs() }.writeBytes(content)
        val pdf = decoded(content)
        for (part in listOf("KAKUU SHAOMING", "架空 暁明", "初・再診料 / Consultation　302 円 / JPY 302", "合計 / Total　1,720 円 / JPY 1,720", "架空のかぜ")) assertContains(pdf, part)
        assertTrue(listOf("USD", "CNY", "$", "元").none { it in pdf })
    }

    @Test
    fun `UC-104 端数は、合計が変わらないように分ける`() {
        fun yen(value: Int) = BigDecimal(value)
        val divided = TravelInsuranceStatements.divide(yen(100), mapOf("初・再診料" to yen(1), "投薬" to yen(1), "検査" to yen(1)))
        assertEquals(listOf(34, 33, 33), divided.values.map { it.toInt() })
        assertEquals(emptyMap(), TravelInsuranceStatements.divide(yen(100), mapOf("投薬" to yen(0))))
    }

    @Test
    fun `UC-104 ほかの医療機関の会計の明細は出せない`(): Unit = with(Desk()) {
        val session = finished()
        confirm(session)
        pay(session, 1720)
        val other = clinic().admin
        assertEquals("NOT_FOUND", other.refusedQuery("travelInsuranceStatement", "sessionId" to session, select = TRAVEL_STATEMENT).code)
        assertEquals("NOT_FOUND", other.refused("saveTravelInsuranceStatement", "sessionId" to session, select = "id").code)
    }
}
