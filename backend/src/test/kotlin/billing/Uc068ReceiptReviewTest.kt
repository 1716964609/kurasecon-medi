package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.karte.Accidents
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

private const val ROW = "receipt { id patientId scope status treatmentMonth actualDays totalPoints periodStart periodEnd } patient { patientNumber } insuranceName payer claimMonth specialNotes problems { kind message blocksClaim }"
const val RECEIPTS = "claimMonth receipts { $ROW } otherProblems { patient { patientNumber } problem { kind } }"
private const val PREVIEW = "purpose canBeClaimed problems { kind message } outsidePrescriptions { issuedOn rps { items { name } } } content { patientName payer insurance { insurerNumber } burdenRate subsidies { system { name } } " +
    "specialNotes diseases { disease { displayName } } lines { categoryCode section items { name code quantity commentValue } points times totalPoints days { date count } } dpcPoints totalPoints meals { name count amount } remarks { text } symptomDescriptions { category text } }"

/** 点数は、すべて架空のもの。外来の初診は 100 点 */
class Uc068ReceiptReviewTest : KuraseconTest() {
    private fun User.receipts(month: String = "2026-07", vararg more: Pair<String, Any?>): JsonNode = mutate("openReceipts", "claimMonth" to month, *more, select = RECEIPTS)
    private fun User.preview(id: Long, purpose: String = "請求用"): JsonNode = query("receiptPreview", "id" to id, "purpose" to purpose, select = PREVIEW)
    private fun JsonNode.ids() = this["receipts"].rows.map { it["receipt"].recordId }
    private fun JsonNode.kinds(index: Int = 0) = this["receipts"].rows[index]["problems"].rows.map { it.text("kind") }
    private fun JsonNode.notes() = this["receipts"].rows.map { row -> row["specialNotes"].rows.map { it.asString() } }
    private fun JsonNode.names() = this["content"]["lines"].rows.flatMap { it["items"].rows }.map { it.text("name") }

    private inner class Desk {
        val scene = OutpatientScene(this@Uc068ReceiptReviewTest)
        val clerk = scene.clerk

        fun patient(rate: Int = 3, birth: String = "1980-04-01", vararg more: Pair<String, Any?>): Long = scene.clinic.patient(birthDate = birth).also { scene.clinic.insurance(it, rate, *more) }
        fun treat(patient: Long, at: String = "2026-06-15T10:00:00+09:00", purpose: String = "内科", before: (Long) -> Unit = {}): Long = scene.visit(patient, at, purpose).also {
            before(it)
            scene.finish(it)
        }
        fun confirm(session: Long) = clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to accounting(session), select = "difference")
        fun accounting(session: Long) = scene.accounting(session)["accounting"].recordId

        /** 病名があり、確定した受診 */
        fun settled(patient: Long = patient(), at: String = "2026-06-15T10:00:00+09:00"): Long {
            scene.disease(patient)
            treat(patient, at).also(::confirm)
            return patient
        }
        fun note(patient: Long, code: String, from: String, to: String? = null) = clerk.mutate("registerSpecialNote", "patientId" to patient, "input" to mapOf("code" to code, "startDate" to from, "endDate" to to), select = "id code").recordId
        fun remark(vararg more: Pair<String, Any?>) = mapOf("scope" to "外来", "monthFrom" to "2026-06") + more
        fun descriptions(vararg more: Pair<String, Any?>) =
            mapOf("clinicalSymptoms" to "架空の症状", "findings" to "架空の所見", "necessity" to "架空の必要性", "progress" to "架空の経過", "scope" to "外来", "monthFrom" to "2026-06") + more
    }

    @Test
    fun `UC-068 請求年月を選ぶと、前の月に診療したレセプトを、患者、保険、入外、状態とともに示す`(): Unit = with(Desk()) {
        val first = settled()
        settled(patient(2, "1980-04-01", "insuranceSystem" to "国保"), "2026-06-14T10:00:00+09:00")
        confirm(treat(first, "2026-06-15T15:00:00+09:00", "架空の外科"))
        val shown = clerk.receipts()
        val rows = shown["receipts"].rows
        assertEquals(listOf<List<Any?>>(listOf("P1", "協会", "外来", "通常", "社会保険", "2026-07"), listOf("P2", "国保", "外来", "通常", "国民健康保険", "2026-07")), rows.map { listOf(it["patient"].text("patientNumber"), it.text("insuranceName"), it["receipt"].text("scope"), it["receipt"].text("status"), it.text("payer"), it.text("claimMonth")) })
        // 同じ日の 2 回の受診は、1 日と数える
        assertEquals(1, rows[0]["receipt"]["actualDays"].asInt())
        assertEquals(listOf("P2"), clerk.receipts(more = arrayOf("payer" to "国民健康保険"))["receipts"].rows.map { it["patient"].text("patientNumber") })
        assertTrue(clerk.receipts("2026-08")["receipts"].rows.none())
        assertEquals(shown, clerk.query("receipts", "claimMonth" to "2026-07", select = RECEIPTS))
    }

    @Test
    fun `BR-030 UC-068 同じ日に同じ来院目的で 2 回受診しても、実日数は 1 日と数え、2 回目は再診になる`(): Unit = with(Desk()) {
        val patient = settled()
        val input = mapOf("visitPurposeId" to scene.clinic.visitPurpose(), "doctorId" to scene.doctor.staffId, "scheduledAt" to "2026-06-15T15:00:00+09:00", "isRepeatVisit" to true)
        val second = clerk.mutate("registerSession", "patientId" to patient, "input" to input, select = "session { id }")["session"].recordId
        scene.doctor.mutate("openOutpatientRecord", "sessionId" to second, select = "session { id }")
        scene.finish(second)
        confirm(second)
        val receipt = clerk.receipts()["receipts"].rows.single()["receipt"]
        assertEquals(1 to 150, receipt["actualDays"].asInt() to receipt["totalPoints"].asInt())
    }

    @Test
    fun `UC-068 プレビューで、病名、摘要、点数を照合できる`(): Unit = with(Desk()) {
        val patient = patient()
        scene.disease(patient)
        listOf("2026-06-14T10:00:00+09:00", "2026-06-15T10:00:00+09:00").forEach { at -> confirm(treat(patient, at) { scene.request(it, mapOf("procedureCode" to "6")) }) }
        clerk.mutate("registerReceiptRemark", "patientId" to patient, "input" to remark("text" to "架空の摘要"), select = "id")
        val list = clerk.receipts()
        val preview = clerk.preview(list.ids().single())
        val content = preview["content"]
        assertEquals(listOf<String?>("架空のかぜ"), content["diseases"].rows.map { it["disease"].text("displayName") })
        assertEquals(listOf<String?>("架空の摘要"), content["remarks"].rows.map { it.text("text") })
        // 同じ処置は、2 日分を 1 行にまとめる
        val treatment = content["lines"].rows.single { it.text("section") == "処置" }
        assertEquals(listOf(70, 2, 140), listOf("points", "times", "totalPoints").map { treatment[it].asInt() })
        assertEquals(listOf<String?>("2026-06-14", "2026-06-15"), treatment["days"].rows.map { it.text("date") })
        assertEquals(content["lines"].rows.sumOf { it["totalPoints"].asInt() }, content["totalPoints"].asInt())
        assertEquals(list["receipts"][0]["receipt"]["totalPoints"].asInt(), content["totalPoints"].asInt())
        assertEquals(2, list["receipts"][0]["receipt"]["actualDays"].asInt())
        assertTrue(preview["canBeClaimed"].asBoolean())
    }

    @Test
    fun `UC-068 誤りの可能性があるものを示し、会計と病名を直すと消える`(): Unit = with(Desk()) {
        val patient = patient()
        val session = treat(patient)
        val before = clerk.receipts()
        assertEquals(setOf<String?>("外来請求未確定", "病名なし"), before.kinds().toSet())
        assertFalse(clerk.preview(before.ids().single())["canBeClaimed"].asBoolean())
        scene.disease(patient)
        confirm(session)
        val after = clerk.receipts()
        assertTrue(after.kinds().isEmpty(), "${after.kinds()}")
        assertEquals(before.ids(), after.ids())
        assertTrue(clerk.preview(after.ids().single())["canBeClaimed"].asBoolean())
    }

    @Test
    fun `UC-068 未取込のオーダー、有効期間を外れた保険、レセプトのない入院を示す`(): Unit = with(Desk()) {
        val patient = patient()
        scene.disease(patient)
        treat(patient) { scene.request(it, mapOf("procedureCode" to "6"), user = scene.clinic.staff()) }
        assertContains(clerk.receipts().kinds(), "未取込オーダー")
        val insurance = clerk.query("patientInsurances", "patientId" to patient, select = "healthInsurances { insurance { id } }")["healthInsurances"][0]["insurance"].recordId
        clerk.mutate("updateHealthInsurance", "id" to insurance, "input" to scene.clinic.insuranceInput(3, "validTo" to "2026-06-10"), select = "insurance { id }")
        drainQueue()
        assertContains(clerk.receipts().kinds(), "保険無効")
        scene.clinic.admit(scene.clinic.patient(), scene.doctor)
        drainQueue()
        assertEquals(listOf<List<String?>>(listOf("P2", "入院保険組合せ未登録")), clerk.receipts()["otherProblems"].rows.map { listOf(it["patient"].text("patientNumber"), it["problem"].text("kind")) })
    }

    @Test
    fun `UC-068 入院のレセプトは、請求を確定していなくても、カレンダーの内容で作る`(): Unit = with(InpatientScene(this)) {
        val patient = clinic.patient().also { clinic.insurance(it) }
        doctor.mutate("registerPatientDisease", "patientId" to patient, "input" to mapOf("diseaseCode" to "1", "scope" to "入院", "startDate" to "2026-06-15"), select = "disease { id }")
        val stay = finished(patient = patient)
        insure(stay, patient, "協会")
        drainQueue()
        import(stay, "2026-06-15", "2026-06-15")
        val list = clerk.receipts()
        val row = list["receipts"].rows.single()
        assertEquals(listOf<Any?>("入院", 1, 1000), listOf(row["receipt"].text("scope"), row["receipt"]["actualDays"].asInt(), row["receipt"]["totalPoints"].asInt()))
        assertEquals(listOf<Pair<String?, Boolean>>("入院請求未確定" to false), row["problems"].rows.map { it.text("kind") to it["blocksClaim"].asBoolean() })
        assertTrue(clerk.preview(list.ids().single())["canBeClaimed"].asBoolean())
        confirm(create(stay).invoiceId())
        assertTrue(clerk.receipts().kinds().isEmpty())
    }

    @Test
    fun `UC-068 自費と特別療養費は、レセプトにしない`(): Unit = with(Desk()) {
        treat(scene.clinic.patient())
        treat(patient(3, "1980-04-01", "insuranceSystem" to "国保（特別療養費）"))
        assertTrue(clerk.receipts()["receipts"].rows.none())
    }

    @Test
    fun `UC-068 A1 摘要、症状詳記、特記事項を登録すると、プレビューに載る`(): Unit = with(Desk()) {
        val patient = settled()
        val id = clerk.receipts().ids().single()
        clerk.mutate("registerReceiptRemark", "patientId" to patient, "input" to remark("commentCode" to "1", "commentValue" to "架空の値"), select = "id")
        clerk.mutate("registerSymptomDescriptions", "patientId" to patient, "input" to descriptions(), select = "id")
        note(patient, "09 施", "2026-06-01")
        val content = clerk.preview(id)["content"]
        assertEquals("架空のコメント架空の値", content["remarks"][0].text("text"))
        assertEquals(listOf<String?>("架空の症状", "架空の所見", "架空の必要性", "架空の経過"), content["symptomDescriptions"].rows.map { it.text("text") })
        assertEquals(listOf("09 施"), content["specialNotes"].rows.map { it.asString() })
        assertContains(clerk.refused("registerReceiptRemark", "patientId" to patient, "input" to remark("commentCode" to "1"), select = "id").reasons.single(), "値を入力")
    }

    @Test
    fun `BR-197 点検用は院外処方を含み、請求には使えない`(): Unit = with(Desk()) {
        val patient = patient()
        scene.disease(patient)
        confirm(treat(patient) { scene.prescribe(it, scene.rp(1), dispensing = "院外") })
        val id = clerk.receipts().ids().single()
        val check = clerk.preview(id, "点検用")
        assertEquals(listOf<String?>("架空の薬1"), check["outsidePrescriptions"].rows.flatMap { it["rps"].rows }.flatMap { it["items"].rows }.map { it.text("name") })
        assertFalse(check["canBeClaimed"].asBoolean())
        val claim = clerk.preview(id)
        assertTrue(claim["outsidePrescriptions"].rows.none() && claim["canBeClaimed"].asBoolean())
        // 院外処方の薬は、点数に入らない
        assertEquals(claim["content"]["totalPoints"], check["content"]["totalPoints"])
        assertFalse("架空の薬1" in claim.names())
    }

    @Test
    fun `BR-198 特記事項が月の途中で始まるときは、同じ月のレセプトを 2 件に分ける`(): Unit = with(Desk()) {
        val patient = settled(at = "2026-06-05T10:00:00+09:00")
        confirm(treat(patient, "2026-06-15T10:00:00+09:00"))
        val whole = clerk.receipts()["receipts"].rows.single()["receipt"]
        val note = note(patient, "02 長", "2026-06-10")
        val split = clerk.receipts()["receipts"].rows
        assertEquals(listOf("2026-06-01" to "2026-06-09", "2026-06-10" to "2026-06-30"), split.map { it["receipt"].text("periodStart")!! to it["receipt"].text("periodEnd")!! })
        assertEquals(listOf(emptyList(), listOf("02 長")), split.map { row -> row["specialNotes"].rows.map { it.asString() } })
        assertEquals(whole["totalPoints"].asInt(), split.sumOf { it["receipt"]["totalPoints"].asInt() })
        assertEquals(listOf(1, 1), split.map { it["receipt"]["actualDays"].asInt() })
        clerk.mutate("removeSpecialNote", "id" to note)
        assertEquals(1, clerk.query("receipts", "claimMonth" to "2026-07", select = RECEIPTS)["receipts"].rows.count())
    }

    @Test
    fun `BR-198 70 歳以上の一般所得では、特記事項を自動で付ける`(): Unit = with(Desk()) {
        settled(patient(2, "1955-04-01"))
        settled(patient(3, "1955-04-01", "validFrom" to "2026-05-01"))
        settled(patient(2, "1950-04-01", "insuranceSystem" to "後期高齢者"))
        settled(patient(1, "1945-04-01", "insuranceSystem" to "後期高齢者"))
        settled(patient(3))
        assertEquals(listOf(listOf("29 区エ"), emptyList(), listOf("41 区カ"), listOf("42 区キ"), emptyList()), clerk.receipts().notes())
    }

    @Test
    fun `BR-198 低所得の区分がある人と、区分を手で登録した人には、自動の特記事項を付けない`(): Unit = with(Desk()) {
        val low = settled(patient(2, "1955-04-01"))
        clerk.mutate("saveCeilingAmount", "patientId" to low, "input" to mapOf("incomeCategory" to "住民税非課税Ⅱ", "validFrom" to "2026-04-01"), select = "id")
        note(settled(patient(2, "1955-04-01")), "30 区オ", "2026-06-01")
        assertEquals(listOf(emptyList(), listOf("30 区オ")), clerk.receipts().notes())
    }

    @Test
    fun `BR-199 「10 第三」は当月 1 日から登録し、同じ日の他の診療とは受付を分けられる`(): Unit = with(Desk()) {
        val patient = settled()
        val input = mapOf("code" to "10 第三", "startDate" to "2026-06-15")
        assertRule("BR-199", clerk.refused("registerSpecialNote", "patientId" to patient, "input" to input, select = "id"))
        note(patient, "10 第三", "2026-06-01")
        assertEquals(listOf(listOf("10 第三")), clerk.receipts().notes())
        val second = treat(patient, "2026-06-15T14:00:00+09:00", "架空の交通事故")
        assertTrue(scene.accounting(second)["units"].rows.any())
    }

    @Test
    fun `BR-200 摘要は月ごとに設定でき、終了月がなければ毎月表示する`(): Unit = with(Desk()) {
        val patient = settled(at = "2026-05-15T10:00:00+09:00")
        confirm(treat(patient))
        clerk.mutate("registerReceiptRemark", "patientId" to patient, "input" to remark("text" to "毎月の架空の摘要", "monthFrom" to "2026-05"), select = "id")
        clerk.mutate("registerReceiptRemark", "patientId" to patient, "input" to remark("text" to "6 月だけの架空の摘要", "monthTo" to "2026-06"), select = "id")
        fun texts(month: String) = clerk.preview(clerk.receipts(month).ids().single())["content"]["remarks"].rows.map { it.text("text")!! }
        assertEquals(listOf("毎月の架空の摘要"), texts("2026-06"))
        assertEquals(listOf("毎月の架空の摘要", "6 月だけの架空の摘要"), texts("2026-07"))
    }

    @Test
    fun `BR-200 症状詳記の四つの項目はすべて必須で、削除すると四つとも消える`(): Unit = with(Desk()) {
        val patient = settled()
        assertRule("BR-200", clerk.refused("registerSymptomDescriptions", "patientId" to patient, "input" to descriptions("progress" to " "), select = "id"))
        val saved = clerk.mutate("registerSymptomDescriptions", "patientId" to patient, "input" to descriptions(), select = "id category").rows
        assertEquals(4, saved.map { it.text("category") }.distinct().size)
        val changed = clerk.mutate("updateSymptomDescriptions", "id" to saved[2].recordId, "input" to descriptions("progress" to "直した架空の経過"), select = "id text").rows
        assertEquals("直した架空の経過", changed.last().text("text"))
        clerk.mutate("removeSymptomDescriptions", "id" to changed[1].recordId)
        assertTrue(clerk.query("symptomDescriptions", "patientId" to patient, select = "id").rows.none())
    }

    @Test
    fun `BR-201 特定の保険だけに使う病名、症状詳記、摘要は、その保険のレセプトだけに載せる`(): Unit = with(Desk()) {
        val patient = patient()
        clerk.mutate("registerAccidentInsurance", "patientId" to patient, "input" to mapOf("kind" to "短期給付"), select = "id")
        val (health, accident) = listOf("協会", "労災").map { scene.clinic.combination(patient, it) }
        val session = treat(patient)
        scene.act("addCalculationUnit", "sessionAccountingId" to accounting(session), "input" to mapOf("items" to listOf(mapOf("procedureCode" to "6")), "insuranceCombinationId" to accident))
        for ((combination, name) in listOf(health to "健保", accident to "労災", null to "全部")) {
            clerk.mutate("registerReceiptRemark", "patientId" to patient, "input" to remark("text" to name, "insuranceCombinationId" to combination), select = "id")
            clerk.mutate("registerSymptomDescriptions", "patientId" to patient, "input" to descriptions("clinicalSymptoms" to name, "insuranceCombinationId" to combination), select = "id")
        }
        scene.doctor.mutate("registerPatientDisease", "patientId" to patient, "input" to mapOf("diseaseCode" to "1", "scope" to "外来", "startDate" to "2026-06-15", "insuranceCombinationId" to accident), select = "disease { id }")
        scene.disease(patient)
        val contents = clerk.receipts()["receipts"].rows.associate { it.text("insuranceName")!! to clerk.preview(it["receipt"].recordId)["content"] }
        fun JsonNode.shown() = Triple(this["remarks"].rows.map { it.text("text")!! }, this["symptomDescriptions"].rows.filter { it.text("category")!!.startsWith("01") }.map { it.text("text")!! }, this["diseases"].rows.map { it["disease"].text("displayName")!! })
        assertEquals(Triple(listOf("健保", "全部"), listOf("健保", "全部"), listOf("架空のかぜ")), contents.getValue("協会").shown())
        // 労災のレセプトには、労災を選んだものだけを載せる（BR-211）
        assertEquals(Triple(listOf("労災"), listOf("労災"), listOf("架空の特定疾患")), contents.getValue("労災").shown())
    }

    @Test
    fun `BR-367 事故の病名は、その事故を含む組合せのレセプトだけに載せ、健康保険のレセプトには載せない`(): Unit = with(Desk()) {
        val patient = patient()
        val workers = clerk.mutate("registerAccidentInsurance", "patientId" to patient, "input" to mapOf("kind" to "短期給付"), select = "id").recordId
        val view = Accidents.register(clerk, patient, "workRelation" to "仕事中", accidentInsurance = workers)
        val session = treat(patient)
        val combination = view["routes"].rows.single()["route"]["insuranceCombinationId"].asLong()
        scene.act("addCalculationUnit", "sessionAccountingId" to accounting(session), "input" to mapOf("items" to listOf(mapOf("procedureCode" to "6")), "insuranceCombinationId" to combination))
        scene.disease(patient)
        scene.doctor.mutate("registerPatientDisease", "patientId" to patient, "input" to mapOf("diseaseCode" to "1", "scope" to "外来", "startDate" to "2026-06-15", "trafficAccidentId" to view["accident"].recordId), select = "disease { id }")
        val shown = clerk.receipts()["receipts"].rows.associate { row -> row.text("insuranceName")!! to clerk.preview(row["receipt"].recordId)["content"]["diseases"].rows.map { it["disease"].text("displayName") } }
        assertEquals(mapOf<String, List<String?>>("協会" to listOf("架空のかぜ"), "労災 + 交通事故（2026-06-10）" to listOf("架空の特定疾患")), shown)
    }

    @Test
    fun `UC-068 自動で作った摘要は、手で直したり削除したりできない`(): Unit = with(Desk()) {
        val patient = patient()
        treat(patient) { scene.prescribe(it, scene.rp(1).let { rp -> rp + ("items" to listOf(mapOf("facilityMedicineId" to scene.medicines[0], "dose" to "3", "genericSubstitution" to "変更不可", "noSubstitutionReason" to "剤形")))}, dispensing = "院外") }
        val made = clerk.query("receiptRemarks", "patientId" to patient, select = "id text").rows.single().recordId
        assertContains(clerk.refused("removeReceiptRemark", "id" to made).reasons.single(), "自動で作った")
    }

    @Test
    fun `NFR-011 UC-068 ほかの医療機関のレセプトと登録は見えず、直せない`(): Unit = with(Desk()) {
        val patient = settled()
        val id = clerk.receipts().ids().single()
        val note = note(patient, "09 施", "2026-06-01")
        val stranger = clinic("架空の別の病院").admin
        assertTrue(stranger.receipts()["receipts"].rows.none())
        val refusals = listOf(
            stranger.refusedQuery("receiptPreview", "id" to id, "purpose" to "請求用", select = PREVIEW), stranger.refused("removeSpecialNote", "id" to note),
            stranger.refused("registerReceiptRemark", "patientId" to patient, "input" to remark("text" to "架空"), select = "id"), stranger.refusedQuery("symptomDescriptions", "patientId" to patient, select = "id"),
        )
        assertEquals(setOf("NOT_FOUND"), refusals.map { it.code }.toSet())
        assertEquals(1, clerk.receipts().ids().size)
    }
}
