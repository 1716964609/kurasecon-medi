package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

/** 費用と金額は、すべて架空のもの */
class Uc057UninsuredConsentsTest : KuraseconTest() {
    private val select = "consent { id amount consentedOn consentFileId notCollectedReason revokedOn } serviceName roomName explainedByName state"

    private inner class Scene {
        val clinic = clinic()
        val clerk = clinic.staff(input = mapOf("name" to "架空 医事"))
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        val stay = clinic.admit(patient, doctor)
        val ward = clinic.ward()
        val single = clinic.room(ward, "個室", "bedCount" to 1, "areaPerBed" to "12.5", "roomCharge" to "5000")
        val bed = service("架空の差額ベッド", "5500", "selectiveKind" to "選定療養")
        val diaper = service("架空のおむつ", "200")
        val gown = service("架空の病衣", "100")

        fun service(name: String, price: String, vararg more: Pair<String, Any?>): Long = clinic.admin.mutate(
            "registerNonInsuredService", "input" to mapOf("name" to name, "priceWithTax" to price, "taxRate" to 10, "needsConsent" to true, "isPosted" to true) + more, select = "id",
        ).recordId
        fun input(vararg charges: Pair<Long, Long?>, more: Map<String, Any?> = emptyMap()) = mapOf<String, Any?>(
            "patientId" to patient, "hospitalizationId" to stay, "charges" to charges.map { (service, room) -> mapOf("nonInsuredServiceId" to service, "roomId" to room) },
        ) + more
        fun explain(vararg charges: Pair<Long, Long?>): List<Long> = clerk.mutate("explainUninsuredCharges", "input" to input(*charges), select = select).rows.map { it["consent"].recordId }
        fun file(of: Long = patient): Long {
            val key = clerk.upload("架空の同意書".toByteArray(), "application/pdf").second.text("key")!!
            return clerk.mutate("savePatientFile", "patientId" to of, "storageKey" to key, "input" to mapOf("title" to "架空の同意書"), select = "id").recordId
        }
        fun agree(ids: List<Long>, on: String? = null, file: Long = file()) = clerk.mutate("recordUninsuredConsent", "ids" to ids, "patientFileId" to file, "consentedOn" to on, select = select).rows
        fun states() = clerk.query("uninsuredConsents", "patientId" to patient, select = select).rows.associate { it["consent"].recordId to it.text("state") }
        fun collectible(date: String) = clerk.query("collectibleConsents", "patientId" to patient, "date" to date, select = "id").rows.map { it.recordId }
    }

    @Test
    fun `UC-057 徴収できるかを確かめて説明し、署名した同意書を保存すると、同意日から計上できる`(): Unit = with(Scene()) {
        val check = clerk.query("uninsuredChargeCheck", "input" to input(bed to single), select = "amount canCollect reasons explanation").rows.single()
        assertEquals("true" to "5500.00", check.text("canCollect") to check.text("amount"))
        assertContains(check.text("explanation")!!, "1 日あたり 5500 円（税込）")
        val ids = explain(bed to single)
        assertEquals(mapOf<Long, String?>(ids.single() to "説明済"), states())
        val form = clerk.query("uninsuredConsentForm", "ids" to ids).asString()
        for (part in listOf("架空の差額ベッド", "病室：個室", "説明した人：架空 医事", "署名：")) assertContains(form, part)
        assertEquals(emptyList(), collectible("2026-06-15"), "同意書がなければ計上できない")
        at("2026-06-17T09:00")
        val agreed = agree(ids, "2026-06-16").single()
        assertEquals(listOf<String?>("同意済", "個室", "架空 医事"), listOf("state", "roomName", "explainedByName").map(agreed::text))
        assertEquals("2026-06-16", agreed["consent"].text("consentedOn"))
        assertEquals(listOf(emptyList(), ids), listOf("2026-06-15", "2026-06-16").map(::collectible))
    }

    @Test
    fun `BR-146 UC-057 A1 差額ベッドは、4 床以下で一人 6-4 ㎡以上の病室だけで徴収でき、できないときは理由を示す`(): Unit = with(Scene()) {
        fun room(name: String, beds: Int, area: String?) = clinic.room(ward, name, "bedCount" to beds, "areaPerBed" to area, "roomCharge" to "1000")
        fun reasons(room: Long, vararg more: Pair<String, Any?>) =
            clerk.query("uninsuredChargeCheck", "input" to input(bed to room, more = more.toMap()), select = "reasons").rows.single()["reasons"].rows.map { it.asString() }
        assertEquals(emptyList(), reasons(room("4 床", 4, "6.4")))
        assertContains(reasons(room("5 床", 5, "8")).single(), "4 床を超える")
        assertContains(reasons(room("狭い", 4, "6.39")).single(), "6.4 ㎡ 未満")
        assertContains(reasons(room("面積なし", 1, null)).single(), "面積が登録されていない")
        assertContains(reasons(single, "isMedicallyNecessary" to true).single(), "治療上")
        assertContains(reasons(single, "isForWardConvenience" to true).single(), "病棟管理の都合")
        assertRule("BR-146", clerk.refused("explainUninsuredCharges", "input" to input(bed to single, more = mapOf("isMedicallyNecessary" to true)), select = select))
        val hidden = service("架空の掲示なし", "100", "isPosted" to false)
        assertContains(clerk.refused("explainUninsuredCharges", "input" to input(hidden to null), select = select).reasons.single(), "掲示していない")
        assertEquals(emptyMap(), states())
    }

    @Test
    fun `UC-057 A2 患者が同意しなければ、理由を残し、計上しない`(): Unit = with(Scene()) {
        val ids = explain(bed to single)
        clerk.refused("declineUninsuredConsent", "ids" to ids, "reason" to " ", select = select)
        clerk.mutate("declineUninsuredConsent", "ids" to ids, "reason" to "通常の病室を希望", select = select)
        assertEquals("同意しない", states()[ids.single()])
        clerk.refused("recordUninsuredConsent", "ids" to ids, "patientFileId" to file(), select = select)
        assertEquals(emptyList(), collectible("2026-06-15"))
    }

    @Test
    fun `UC-057 A3 金額か内容が変わると、その日から以前の同意は無効になり、もう一度説明する`(): Unit = with(Scene()) {
        val (first, unchanged) = explain(diaper to null, gown to null)
        agree(listOf(first, unchanged))
        val changed = mapOf("name" to "架空のおむつ", "priceWithTax" to "250", "taxRate" to 10, "needsConsent" to true, "isPosted" to true)
        val new = clinic.admin.mutate("changeNonInsuredService", "id" to diaper, "effectiveFrom" to "2026-06-20", "input" to changed, select = "id").recordId
        assertEquals(setOf(first, unchanged), collectible("2026-06-19").toSet())
        assertEquals(listOf(unchanged), collectible("2026-06-20"))
        at("2026-06-20T09:00")
        assertEquals("無効" to "同意済", states().let { it[first] to it[unchanged] })
        val again = explain(new to null)
        assertEquals("250.00", agree(again).single()["consent"].text("amount"))
        assertEquals(setOf(unchanged, again.single()), collectible("2026-06-20").toSet())
        assertEquals(setOf(first, unchanged), collectible("2026-06-19").toSet(), "前の日の分は、前の同意で計上できるまま残る")
    }

    @Test
    fun `UC-057 A3 病室の差額が変わったときも、差額ベッドの同意は無効になる`(): Unit = with(Scene()) {
        val ids = explain(bed to single)
        agree(ids)
        clinic.admin.mutate("changeRoom", "roomId" to single, "effectiveFrom" to "2026-07-01", "input" to mapOf("name" to "個室", "bedCount" to 1, "areaPerBed" to "12.5", "roomCharge" to "6000"), select = "id")
        assertEquals(listOf(ids, emptyList()), listOf("2026-06-30", "2026-07-01").map(::collectible))
    }

    @Test
    fun `BR-147 複数の費用の同意を、一枚の同意書で一度に得られる`(): Unit = with(Scene()) {
        val ids = explain(diaper to null, gown to null)
        val form = clerk.query("uninsuredConsentForm", "ids" to ids).asString()
        assertContains(form, "1. 費用：架空のおむつ")
        assertContains(form, "2. 費用：架空の病衣")
        assertEquals(1, agree(ids).map { it["consent"].text("consentFileId") }.distinct().size)
        assertEquals(ids.toSet(), collectible("2026-06-15").toSet())
    }

    @Test
    fun `UC-057 同意日は説明した日から今日までで、この患者の同意書だけを使え、取り消すと計上できない`(): Unit = with(Scene()) {
        val ids = explain(diaper to null)
        val file = file()
        fun refuse(vararg more: Pair<String, Any?>) = clerk.refused("recordUninsuredConsent", *(mapOf<String, Any?>("ids" to ids, "patientFileId" to file) + more).toList().toTypedArray(), select = select)
        refuse("consentedOn" to "2026-06-14")
        refuse("consentedOn" to "2026-06-16")
        refuse("patientFileId" to file(clinic.patient()))
        agree(ids, file = file)
        refuse()
        at("2026-06-18T09:00")
        clerk.mutate("revokeUninsuredConsent", "id" to ids.single(), select = select)
        assertEquals(listOf(ids, emptyList()), listOf("2026-06-17", "2026-06-18").map(::collectible))
    }

    @Test
    fun `BR-234 UC-057 同意書として使っているファイルは削除できない`(): Unit = with(Scene()) {
        val file = file()
        agree(explain(diaper to null), file = file)
        assertRule("BR-234", clerk.refused("deletePatientFile", "id" to file, "acceptsWarnings" to true))
        assertEquals(1, clerk.query("patientFiles", "patientId" to patient, select = "id").size())
    }

    @Test
    fun `UC-057 ほかの医療機関の同意は見えず、記録もできない`(): Unit = with(Scene()) {
        val ids = explain(diaper to null)
        val stranger = clinic("別の架空病院").admin
        stranger.refusedQuery("uninsuredConsents", "patientId" to patient, select = select)
        stranger.refusedQuery("uninsuredConsentForm", "ids" to ids)
        stranger.refused("declineUninsuredConsent", "ids" to ids, "reason" to "架空", select = select)
    }
}
