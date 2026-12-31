package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.medicine
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

/** 薬は、すべて架空のもの */
class Uc034PrescriptionsTest : KuraseconTest() {
    private val select = "order { id status scope startDate endDate refillCount } doctorName createdByName content { ... on Prescription { rps { usageName rp { prescriptionType dispensing dosageForm days repeatCount } items { name item { dose unit genericSubstitution isBroughtIn isWardStock } } } } }"

    private fun prepared(vararg more: Map<String, Any?>): Clinic = clinic().also {
        val medicines = listOf(
            medicine("1", "架空錠"), medicine("2", "架空軟膏", form = "外用"), medicine("3", "架空麻薬錠", more = arrayOf("isNarcotic" to true)),
            medicine("4", "架空貼付剤", form = "外用"), medicine("5", "架空の制限薬", more = arrayOf("maxDays" to 14)), medicine("6", "架空の注射薬", form = "注射"),
        ) + more
        Masters.register(it.admin, "2026-06-01", "medicines" to medicines, "equipment" to listOf(mapOf("code" to "71", "name" to "架空の器材", "unit" to "個", "price" to "10")))
    }

    private fun item(id: Long, dose: Any = 3, vararg more: Pair<String, Any?>) = mapOf<String, Any?>("facilityMedicineId" to id, "dose" to "$dose") + more
    private fun rp(vararg items: Map<String, Any?>, form: String = "内用", days: Int? = 7, note: String? = "毎食後", more: Map<String, Any?> = emptyMap()) =
        mapOf("dosageForm" to form, "usageNote" to note, "days" to days, "items" to items.toList()) + more
    private fun input(vararg rps: Map<String, Any?>, more: Map<String, Any?> = emptyMap()) = mapOf<String, Any?>("dispensing" to "院外", "rps" to rps.toList()) + more

    private fun User.order(header: Map<String, Any?>, input: Map<String, Any?>) = mutate("orderPrescription", "header" to header, "input" to input, select = select)
    private fun User.refuse(header: Map<String, Any?>, input: Map<String, Any?>) = refused("orderPrescription", "header" to header, "input" to input, select = select)
    private fun Clinic.outpatient(doctor: User, patient: Long = patient()) = mapOf<String, Any?>("sessionId" to session(patient, doctor))
    private fun JsonNode.items() = this["content"]["rps"].rows.flatMap { it["items"].rows }
    private fun User.requests(vararg args: Pair<String, Any?>) = query("orderRequests", *args, select = "patient { id } alerts { allergyNames } request { order { id status kind } }").rows

    @Test
    fun `UC-034 処方を出すと「未受諾」になり、薬剤部の依頼一覧に表示される`() {
        val clinic = prepared()
        val doctor = clinic.doctor(input = mapOf("name" to "架空 医師"))
        val medicine = clinic.medicine("1", "院内の架空錠")
        val saved = doctor.order(clinic.outpatient(doctor), input(rp(item(medicine), note = null, more = mapOf("dosageUsageId" to clinic.usage()))))
        assertEquals(listOf("未受諾", "外来", "2026-06-15", "2026-06-21"), listOf("status", "scope", "startDate", "endDate").map(saved["order"]::text))
        val rp = saved["content"]["rps"][0]
        assertEquals("1 日 3 回毎食後" to "外来", rp.text("usageName") to rp["rp"].text("prescriptionType"))
        assertEquals("院内の架空錠" to "錠", saved.items()[0].let { it.text("name") to it["item"].text("unit") })
        val requests = clinic.staff(occupation = "薬剤師").requests("kinds" to listOf("処方"), "statuses" to listOf("未受諾"))
        assertEquals(listOf(saved["order"].recordId), requests.map { it["request"]["order"].recordId })
    }

    @Test
    fun `UC-034 職員が代行入力した処方は「未承認」になり、担当医を選ぶ必要がある`() {
        val clinic = prepared()
        val doctor = clinic.doctor()
        val header = clinic.outpatient(doctor)
        val input = input(rp(item(clinic.medicine("1"))))
        val clerk = clinic.staff()
        clerk.refuse(header, input)
        assertEquals("未承認", clerk.order(header + ("doctorId" to doctor.staffId), input)["order"].text("status"))
        assertEquals(1, doctor.requests("doctorId" to doctor.staffId).size)
    }

    @Test
    fun `BR-081 薬品の検索は 3 文字以上とし、自院で使える薬だけを示す`() {
        val clinic = prepared()
        clinic.medicine("1", "院内の架空錠")
        assertRule("BR-081", clinic.admin.refusedQuery("searchMedicines", "keyword" to "架空", select = "medicine { code }"))
        val found = clinic.admin.query("searchMedicines", "keyword" to "架空錠", select = "facilityMedicine { name } medicine { code }")
        assertEquals(listOf<String?>("1"), found.rows.map { it["medicine"].text("code") })
        assertEquals(0, clinic.admin.query("searchMedicines", "keyword" to "架空軟膏", select = "medicine { code }").size(), "採用していない薬")
    }

    @Test
    fun `BR-077 UC-034 A5 一つの Rp に異なる剤形が混ざっていると保存できない`() {
        val clinic = prepared()
        val doctor = clinic.doctor()
        val header = clinic.outpatient(doctor)
        val (tablet, ointment) = clinic.medicine("1") to clinic.medicine("2", form = "外用", unit = "g")
        assertRule("BR-077", doctor.refuse(header, input(rp(item(tablet), item(ointment)))))
        assertEquals(0, doctor.query("orders", "sessionId" to header["sessionId"], select = "order { id }").size(), "処方は出ていない")
        assertEquals(2, doctor.order(header, input(rp(item(tablet)), rp(item(ointment), form = "外用", days = null)))["content"]["rps"].size())
    }

    @Test
    fun `BR-078 UC-034 A5 薬品、用法、日数または回数がなければ保存できない`() {
        val clinic = prepared()
        val doctor = clinic.doctor()
        val header = clinic.outpatient(doctor)
        val tablet = item(clinic.medicine("1"))
        val equipment = mapOf("equipmentCode" to "71", "dose" to "1")
        val asNeeded = mapOf("isAsNeeded" to true)
        for (rp in listOf(rp(equipment), rp(tablet, note = null), rp(tablet, days = null), rp(tablet, more = asNeeded))) assertRule("BR-078", doctor.refuse(header, input(rp)))
        val saved = doctor.order(header, input(rp(tablet, equipment), rp(tablet, days = null, more = asNeeded + ("repeatCount" to 5))))
        assertEquals(listOf(7 to null, null to 5), saved["content"]["rps"].rows.map { it["rp"] }.map { it.text("days")?.toInt() to it.text("repeatCount")?.toInt() })
    }

    @Test
    fun `BR-079 UC-034 A4 後発品の指定は一方だけを選べ、変更不可には理由が必要で、理由を摘要に送る`() {
        val clinic = prepared()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        val header = clinic.outpatient(doctor, patient)
        val medicine = clinic.medicine("1", "院内の架空錠")
        fun fixed(vararg more: Pair<String, Any?>) = input(rp(item(medicine, 3, "genericSubstitution" to "変更不可", *more)))
        assertEquals("SCHEMA", doctor.refuse(header, input(rp(item(medicine, 3, "genericSubstitution" to listOf("変更不可", "患者希望"))))).code)
        assertRule("BR-086", doctor.refuse(header, fixed()))
        val order = doctor.order(header, fixed("noSubstitutionReason" to "剤形"))["order"].recordId
        drainQueue()
        val remarks = doctor.query("receiptRemarks", "patientId" to patient, select = "text").texts("text")
        assertContains(remarks.single()!!, "院内の架空錠　理由：剤形")
        val sheet = doctor.query("prescriptionSheet", "orderId" to order, select = "remarks")
        assertContains(sheet["remarks"][0].asString(), "変更不可の理由：剤形")
    }

    @Test
    fun `BR-083 UC-034 A1 「（選）」の付いた薬は患者希望とみなし、変更不可にはできない`() {
        val clinic = prepared()
        val doctor = clinic.doctor()
        val header = clinic.outpatient(doctor)
        val selected = clinic.medicine("1", "（選）架空錠")
        val fixed = item(selected, 3, "genericSubstitution" to "変更不可", "noSubstitutionReason" to "剤形")
        assertRule("BR-083", doctor.refuse(header, input(rp(fixed))))
        val chosen = item(clinic.medicine("1", "ふつうの架空錠"), 3, "genericSubstitution" to "患者希望")
        val saved = doctor.order(header, input(rp(item(selected), chosen)))
        assertEquals(listOf<String?>("患者希望", "患者希望"), saved.items().map { it["item"].text("genericSubstitution") })
    }

    @Test
    fun `BR-080 UC-034 A6 麻薬は免許番号のある医師だけが処方でき、処方箋に番号と住所を印字する`() {
        val clinic = prepared()
        val licensed = clinic.doctor(input = mapOf("narcoticLicenseNumber" to "架空-123"))
        val patient = clinic.patient(more = arrayOf("address" to "東京都架空区2-2"))
        val header = clinic.outpatient(licensed, patient)
        val input = input(rp(item(clinic.medicine("3"))), more = mapOf("dispensing" to "院内"))
        assertRule("BR-080", clinic.doctor().refuse(header, input))
        assertRule("BR-080", clinic.staff().refuse(header + ("doctorId" to licensed.staffId), input))
        fun sheet(id: Long) = licensed.query("prescriptionSheet", "orderId" to id, select = "narcoticLicenseNumber patientAddress").let { it.text("narcoticLicenseNumber") to it.text("patientAddress") }
        assertEquals("架空-123" to "東京都架空区2-2", sheet(licensed.order(header, input)["order"].recordId))
        assertEquals(null to null, sheet(licensed.order(header, input(rp(item(clinic.medicine("1")))))["order"].recordId))
    }

    @Test
    fun `BR-082 締切前は定期、締切後は臨時を初期値にし、病棟の設定から開始日と日数を入れる`() {
        val clinic = prepared()
        val doctor = clinic.doctor("職員の招待")
        val stay = clinic.admit(clinic.patient(), doctor)
        val pharmacist = clinic.staff(occupation = "薬剤師")
        doctor.mutate("grantPermission", "staffId" to pharmacist.staffId, "permission" to "定期処方締切の設定", select = "permissions")
        // 処方日は水曜の 6 月 17 日と 24 日。17 日の締切は 6 月 15 日 17 時
        val schedule = mapOf(
            "name" to "架空の定期処方", "cycleDays" to 7, "prescriptionWeekday" to "水", "deadlineDaysBefore" to 2, "deadlineTime" to "17:00", "appliedFrom" to "2026-06-15",
            "wardIds" to listOf(clinic.ward()),
        )
        pharmacist.mutate("registerRegularPrescriptionSchedule", "input" to schedule, select = "schedule { id }")
        fun defaults(vararg start: Pair<String, Any?>) = doctor.query("prescriptionDefaults", "hospitalizationId" to stay, *start, select = "prescriptionType startDate days")
            .let { Triple(it.text("prescriptionType"), it.text("startDate"), it.text("days")) }
        assertEquals(Triple("定期", "2026-06-17", "7"), defaults())
        at("2026-06-15T17:01")
        assertEquals(Triple("定期", "2026-06-24", "7"), defaults())
        assertEquals(Triple("臨時", "2026-06-17", "7"), defaults("startDate" to "2026-06-17"))
        assertEquals(Triple("臨時", "2026-06-20", "4"), defaults("startDate" to "2026-06-20"))
        val medicine = clinic.medicine("1")
        fun typeOf(start: String) = doctor.order(mapOf("hospitalizationId" to stay, "startDate" to start), input(rp(item(medicine))))["content"]["rps"][0]["rp"].text("prescriptionType")
        assertEquals(listOf("臨時", "定期"), listOf("2026-06-17", "2026-06-24").map(::typeOf))
    }

    @Test
    fun `BR-084 リフィルは病院が有効にした場合だけ、3 回まで選べ、回数を印字する`() {
        val clinic = prepared(medicine("9", "架空のリフィル薬", more = arrayOf("isRefillable" to true)))
        val doctor = clinic.doctor()
        val header = clinic.outpatient(doctor)
        val refillable = item(clinic.medicine("9"))
        fun refill(count: Int, item: Map<String, Any?> = refillable) = input(rp(item), more = mapOf("refillCount" to count))
        assertRule("BR-084", doctor.refuse(header, refill(2)))
        clinic.admin.mutate("updateMedicalInstitution", "input" to institutionInput("991", "架空病院") + ("isRefillEnabled" to true), select = "id")
        assertRule("BR-084", doctor.refuse(header, refill(4)))
        assertRule("BR-084", doctor.refuse(header, refill(2, item(clinic.medicine("1")))))
        val order = doctor.order(header, refill(3))["order"].recordId
        assertEquals(3, doctor.query("prescriptionSheet", "orderId" to order, select = "refillCount")["refillCount"].asInt())
    }

    @Test
    fun `BR-085 一包化は薬品の自由コメントに書き、選んだときだけ処方箋の備考欄に印字する`() {
        val clinic = prepared()
        val doctor = clinic.doctor()
        val (a, b) = clinic.medicine("1", "院内薬A") to clinic.medicine("1", "院内薬B")
        val order = doctor.order(
            clinic.outpatient(doctor), input(rp(item(a, 1, "comment" to "一包化", "isCommentPrinted" to true), item(b, 1, "comment" to "院内の連絡"))),
        )["order"].recordId
        assertEquals(listOf("院内薬A 一包化"), doctor.query("prescriptionSheet", "orderId" to order, select = "remarks")["remarks"].rows.map { it.asString() })
    }

    @Test
    fun `BR-086 処方日に使った保険組合せの、保険者番号、記号、番号、本人か家族か、公費を印字する`() {
        val clinic = prepared()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        clinic.insurance(patient, 3, "number" to "111", "relationship" to "家族", "validFrom" to "2026-04-01", "validTo" to "2026-06-15")
        clinic.insurance(patient, 3, "number" to "222", "validFrom" to "2026-06-16")
        val burden = mapOf("scope" to "外来", "calculationType" to "負担なし", "counterRounding" to "10円未満四捨五入", "claimRounding" to "1円未満四捨五入")
        val subsidy = mapOf("name" to "架空の助成", "issuer" to "架空", "appliesToOutpatient" to true, "appliesToInpatient" to true, "validFrom" to "2026-04-01", "burdenRules" to listOf(burden))
        val id = clinic.admin.mutate("registerPublicSubsidy", "input" to subsidy, select = "subsidy { id }")["subsidy"].recordId
        clinic.admin.mutate("registerPatientSubsidy", "patientId" to patient, "input" to mapOf("publicSubsidyId" to id, "payerNumber" to "99999997", "recipientNumber" to "9999991", "validFrom" to "2026-04-01"), select = "patientSubsidy { id }")
        val header = clinic.outpatient(doctor, patient)
        val medicine = clinic.medicine("1")
        fun printed(header: Map<String, Any?>): Pair<List<String?>, List<Pair<String?, String?>>> {
            val order = doctor.order(header, input(rp(item(medicine))))["order"].recordId
            val sheet = doctor.query("prescriptionSheet", "orderId" to order, select = "insurerNumber insuranceSymbol insuranceNumber relationship subsidies { payerNumber recipientNumber }")
            return listOf("insurerNumber", "insuranceSymbol", "insuranceNumber", "relationship").map(sheet::text) to sheet["subsidies"].rows.map { it.text("payerNumber") to it.text("recipientNumber") }.toList()
        }
        val health = listOf<String?>("99999997", "架空", "111", "家族")
        val nothing = List<String?>(4) { null }
        // 選んでいなければ、会計の初期値と同じ、処方日に有効な医療保険だけの組合せ
        assertEquals(health to emptyList(), printed(header))
        assertEquals(health to listOf<Pair<String?, String?>>("99999997" to "9999991"), printed(header + ("insuranceCombinationId" to clinic.combination(patient, "協会 + 架空の助成", "2026-06-15"))))
        assertEquals(nothing to emptyList(), printed(header + ("insuranceCombinationId" to clinic.combination(patient, "自費", "2026-06-15"))))
        // 保険を登録していない患者
        assertEquals(nothing to emptyList(), printed(clinic.outpatient(doctor, clinic.patient())))
        // 入院では、その日の入院の保険。入院したときは主保険が入り、途中で変えられる
        val stay = clinic.admit(patient, doctor)
        val inpatient = mapOf<String, Any?>("hospitalizationId" to stay, "startDate" to "2026-06-16")
        assertEquals(health to emptyList(), printed(inpatient + ("startDate" to "2026-06-15")))
        clinic.admin.mutate("setHospitalizationInsurance", "hospitalizationId" to stay, "insuranceCombinationId" to clinic.combination(patient, "協会", "2026-06-16"), "startDate" to "2026-06-16", select = "hospitalization { id }")
        assertEquals(listOf<String?>("99999997", "架空", "222", "本人"), printed(inpatient).first)
    }

    @Test
    fun `BR-086 使用期間は 4 日とし、63 枚を超える貼付剤と日数の上限を超える投与には理由が必要である`() {
        val clinic = prepared()
        val doctor = clinic.doctor()
        val header = clinic.outpatient(doctor)
        val patch = clinic.medicine("4", form = "外用", unit = "枚")
        val limited = clinic.medicine("5")
        val reason = mapOf("excessReason" to "架空の理由")
        fun patches(count: Int, more: Map<String, Any?> = emptyMap()) = rp(item(patch, count), form = "外用", days = null, more = more)
        assertRule("BR-086", doctor.refuse(header, input(patches(64))))
        assertRule("BR-086", doctor.refuse(header, input(patches(40), patches(24))))
        assertRule("BR-086", doctor.refuse(header, input(rp(item(limited), days = 15))))
        doctor.order(header, input(patches(63), rp(item(limited), days = 14)))
        val order = doctor.order(header, input(patches(64, reason), rp(item(limited), days = 15, more = reason)))["order"].recordId
        val sheet = doctor.query("prescriptionSheet", "orderId" to order, select = "issuedOn validUntil remarks")
        assertEquals("2026-06-15" to "2026-06-18", sheet.text("issuedOn") to sheet.text("validUntil"))
        assertEquals(2, sheet["remarks"].size())
    }

    @Test
    fun `UC-034 A3 持参薬と病棟の配置薬であることを示せる`() {
        val clinic = prepared()
        val doctor = clinic.doctor()
        val stay = clinic.admit(clinic.patient(), doctor)
        val medicine = clinic.medicine("1")
        val saved = doctor.order(mapOf("hospitalizationId" to stay), input(rp(item(medicine, 1, "isBroughtIn" to true)), rp(item(medicine, 1, "isWardStock" to true)), more = mapOf("dispensing" to "院内")))
        assertEquals(listOf(true to false, false to true), saved.items().map { it["item"]["isBroughtIn"].asBoolean() to it["item"]["isWardStock"].asBoolean() })
    }

    @Test
    fun `UC-034 A7 入院中の患者に外来の処方を出すと知らせ、入院のオーダーに変えて出せる`() {
        val clinic = prepared()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        val outpatient = clinic.outpatient(doctor, patient)
        val stay = clinic.admit(patient, doctor)
        val input = input(rp(item(clinic.medicine("1"))))
        val notice = doctor.refuse(outpatient, input)
        assertEquals("NEEDS_CONFIRMATION", notice.code)
        assertContains(notice.reasons.single(), "入院中です")
        assertEquals("入院", doctor.order(mapOf("hospitalizationId" to stay), input)["order"].text("scope"))
    }

    @Test
    fun `BR-224 処方では、薬剤の有効なアレルギーと「未確認」であることを示す`() {
        val clinic = prepared()
        val patient = clinic.patient()
        for ((category, name) in listOf("薬剤" to "架空の抗菌薬", "食品" to "架空の卵")) {
            clinic.admin.mutate(
                "registerPatientAllergy", "patientId" to patient, "input" to mapOf("category" to category, "name" to name, "startedOn" to "2026-06-01"), select = "allergies { id }",
            )
        }
        val shown = clinic.doctor().query("allergiesForOrder", "patientId" to patient, "kind" to "処方", select = "active { name } isUnconfirmed")
        assertEquals(listOf<String?>("架空の抗菌薬"), shown["active"].texts("name"))
        assertTrue(shown["isUnconfirmed"].asBoolean())
    }

    @Test
    fun `UC-034 ほかの医療機関の処方は見えず、薬も患者も使えない`() {
        val clinic = prepared()
        val doctor = clinic.doctor()
        val header = clinic.outpatient(doctor)
        val medicine = clinic.medicine("1")
        val order = doctor.order(header, input(rp(item(medicine))))["order"].recordId
        val other = clinic("別の架空病院")
        val stranger = other.doctor()
        assertEquals("NOT_FOUND", stranger.refusedQuery("order", "id" to order, select = "order { id }").code)
        assertEquals("NOT_FOUND", stranger.refuse(header, input(rp(item(medicine)))).code)
        assertContains(stranger.refuse(other.outpatient(stranger), input(rp(item(medicine)))).reasons.first(), "使えない薬品")
        assertEquals(0, stranger.requests("statuses" to listOf("未受諾")).size)
    }
}
