package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.disease
import com.sunlightjetrans.kurasecon.medi.Masters.medicine
import com.sunlightjetrans.kurasecon.medi.Refusal
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import tools.jackson.databind.JsonNode

/** 薬、薬価、対象薬の一覧は、すべて架空のもの */
class Uc035OtcSimilarsTest : KuraseconTest() {
    private val select = "order { id status } content { ... on Prescription { rps { items { name item { id } otcSimilarJudgement { result exemptReason evidence useStartedOn judgedBy } } } } }"

    private inner class Scene(val clinic: Clinic, val doctor: User) {
        val tablet = clinic.medicine("1", "架空の対象錠")
        val ointment = clinic.medicine("2", "架空の対象軟膏", form = "外用", unit = "g")
        val ordinary = clinic.medicine("3", "架空の対象外の錠")
        val lactation = clinic.medicine("5", "架空の授乳婦が使えない錠")
        val listedOintment = clinic.medicine("4", "架空の保湿剤", form = "外用", unit = "g")

        /** 同じ日の受付は、使い回す */
        private val sessions = mutableMapOf<Pair<Long, String>, Long>()
        fun header(patient: Long, on: String) =
            mapOf<String, Any?>("sessionId" to sessions.getOrPut(patient to on) { clinic.session(patient, doctor, "${on}T10:00:00+09:00") })

        fun order(patient: Long, on: String = "2027-03-01", judgement: Map<String, Any?>? = null, medicine: Long = tablet, days: Int? = 7, form: String = "内用", more: Map<String, Any?> = emptyMap()) =
            doctor.mutate("orderPrescription", "header" to header(patient, on), "input" to input(judgement, medicine, days, form, more), select = select)

        fun refuse(patient: Long, on: String = "2027-03-01", judgement: Map<String, Any?>, medicine: Long = tablet, days: Int? = 7, form: String = "内用", more: Map<String, Any?> = emptyMap()): Refusal =
            doctor.refused("orderPrescription", "header" to header(patient, on), "input" to input(judgement, medicine, days, form, more), select = select)

        fun check(patient: Long, on: String = "2027-03-01", vararg medicines: Long = longArrayOf(tablet)) = doctor.query(
            "otcSimilarCheck", "patientId" to patient, "facilityMedicineIds" to medicines.toList(), "on" to on,
            select = "age automaticReason nationalSubsidyNames localSubsidyNames diseaseNames medicines { name usedSince longTermFrom suggestedResult previous { prescribedOn judgement { result exemptReason } } }",
        )
    }

    private fun input(judgement: Map<String, Any?>?, medicine: Long, days: Int?, form: String = "内用", more: Map<String, Any?> = emptyMap()) = mapOf(
        "dispensing" to "院外",
        "rps" to listOf(mapOf("dosageForm" to form, "usageNote" to "架空の用法", "days" to days, "items" to listOf(mapOf("facilityMedicineId" to medicine, "dose" to "1", "otcJudgement" to judgement))) + more),
    )

    private fun exempt(reason: String, vararg more: Pair<String, Any?>) = mapOf<String, Any?>("result" to "―", "exemptReason" to reason) + more
    private val pays = mapOf<String, Any?>("result" to "○")
    private fun JsonNode.item() = this["content"]["rps"][0]["items"][0]
    private fun JsonNode.judged() = item()["otcSimilarJudgement"].let { if (it.isNull) null else it.text("result") to it.text("exemptReason") }

    private fun scene(on: String = "2027-03-01T09:00"): Scene {
        at(on)
        val clinic = clinic()
        Masters.register(
            clinic.admin, "2026-06-01",
            "medicines" to listOf(medicine("1", price = "16.50"), medicine("2", price = "16.50", form = "外用"), medicine("3"), medicine("4", price = "16.50", form = "外用"), medicine("5", price = "16.50")),
            "diseases" to listOf(disease("8000001", "架空のがん", "icd10Code" to "C99"), disease("8000002", "架空の対象の病気"), disease("8000003", "架空の別の病気")),
        )
        fun row(code: String, vararg more: Pair<String, Any?>) = mapOf<String, Any?>("medicineCode" to code, "quarterPrice" to "4.13", "insuredPrice" to "12.37") + more
        clinic.admin.mutate(
            "updateOtcSimilarMedicines", "effectiveFrom" to "2027-03-01",
            "rows" to listOf(
                row("1", "isExemptForPregnancy" to true, "exemptIndications" to listOf(mapOf("indication" to "架空の効能", "diseaseCode" to "8000002"))),
                row("2"), row("5", "isExemptForLactation" to true), row("4", "longTermCondition" to "架空の皮膚の病気"),
            ),
            select = "id",
        )
        return Scene(clinic, clinic.doctor())
    }

    private fun Scene.disease(patient: Long, code: String, isSuspected: Boolean = false) = doctor.mutate(
        "registerPatientDisease", "patientId" to patient,
        "input" to mapOf("diseaseCode" to code, "startDate" to "2027-02-01", "scope" to "外来", "isSuspected" to isSuspected), select = "disease { id }",
    )

    private fun Scene.subsidy(patient: Long, name: String, regionCode: String? = null) {
        val rule = mapOf("scope" to "外来", "calculationType" to "負担なし", "counterRounding" to "10円未満四捨五入", "claimRounding" to "1円未満四捨五入")
        val program = mapOf(
            "name" to name, "issuer" to "架空", "appliesToOutpatient" to true, "appliesToInpatient" to true, "validFrom" to "2026-04-01", "regionCode" to regionCode, "burdenRules" to listOf(rule),
        )
        val id = clinic.admin.mutate("registerPublicSubsidy", "input" to program, select = "subsidy { id }")["subsidy"].recordId
        clinic.admin.mutate(
            "registerPatientSubsidy", "patientId" to patient, "input" to mapOf("publicSubsidyId" to id, "payerNumber" to "99999997", "validFrom" to "2026-04-01"), select = "patientSubsidy { id }",
        )
    }

    @Test
    fun `UC-035 判断を処方箋の「一部保険外療養」欄に印字し、支払わない理由を摘要に送る`() = with(scene()) {
        val patient = clinic.patient()
        val paid = order(patient, judgement = pays)
        assertEquals("○" to null, paid.judged())
        assertEquals(doctor.staffId, paid.item()["otcSimilarJudgement"]["judgedBy"].asLong())
        val exempted = order(patient, judgement = exempt("がん", "evidence" to "架空の紹介状"))
        fun line(order: JsonNode) = doctor.query("prescriptionSheet", "orderId" to order["order"].recordId, select = "lines")["lines"][1].asString()
        assertContains(line(paid), "一部保険外療養 ○")
        assertContains(line(exempted), "一部保険外療養 ―")
        drainQueue()
        val remarks = doctor.query("receiptRemarks", "patientId" to patient, select = "text").texts("text")
        assertContains(remarks.single()!!, "架空の対象錠　理由：がん")
    }

    @Test
    fun `UC-035 判断の前に、年齢、公費、病名、過去の使用、前回の判断と理由を示す`() = with(scene()) {
        val patient = clinic.patient()
        disease(patient, "8000001")
        subsidy(patient, "架空の国の制度")
        subsidy(patient, "架空市の助成", "13999")
        order(patient, "2027-03-01", exempt("がん"), days = 30)
        at("2027-03-31T09:00")
        val shown = check(patient, "2027-03-31", tablet, ordinary)
        assertEquals("46", shown.text("age"))
        assertEquals(listOf("架空の国の制度", "架空市の助成", "架空のがん"), listOf("nationalSubsidyNames", "localSubsidyNames", "diseaseNames").map { shown[it][0].asString() })
        val medicine = shown["medicines"].rows.single()
        assertEquals(listOf<String?>("架空の対象錠", "2027-03-01", "2027-09-01", "○"), listOf("name", "usedSince", "longTermFrom", "suggestedResult").map(medicine::text), "対象外の薬は示さない")
        assertEquals("2027-03-01" to "がん", medicine["previous"].text("prescribedOn") to medicine["previous"]["judgement"].text("exemptReason"))
    }

    @Test
    fun `BR-087 UC-035 A1 18 歳に達した日以後の最初の 3 月 31 日までは、自動で「―」になり理由を求めない`() = with(scene()) {
        // 4 月 1 日生まれは、前日の 3 月 31 日に 18 歳に達する
        for ((birthDate, on, expected) in listOf(
            Triple("2009-04-01", "2027-03-31", "―" to "18歳年度末まで"), Triple("2009-04-01", "2027-04-01", null), Triple("2009-04-02", "2028-03-31", "―" to "18歳年度末まで"),
            Triple("2009-04-02", "2028-04-01", null),
        )) {
            assertEquals(expected, order(clinic.patient(birthDate = birthDate), on).judged(), "$birthDate 生まれ、$on の処方")
        }
        assertRule("BR-087", refuse(clinic.patient(), judgement = exempt("18歳年度末まで")))
    }

    @Test
    fun `BR-087 UC-035 A1 入院中と退院時の処方は、自動で「―」になる`() = with(scene()) {
        val stay = clinic.admit(clinic.patient(), doctor, "2027-03-01")
        val prescription = input(null, tablet, 7) + ("prescriptionType" to "退院時")
        val saved = doctor.mutate("orderPrescription", "header" to mapOf("hospitalizationId" to stay), "input" to prescription, select = select)
        assertEquals("―" to "入院時", saved.judged())
        assertRule("BR-087", refuse(clinic.patient(), judgement = exempt("入院時")))
    }

    @Test
    fun `BR-087 「―」には理由が必要で、理由と登録内容が合わなければ保存できない`() = with(scene()) {
        val patient = clinic.patient()
        assertRule("BR-087", refuse(patient, judgement = mapOf("result" to "―")))
        assertRule("BR-087", refuse(patient, judgement = pays + ("exemptReason" to "がん")))
        for (reason in listOf("がん", "指定難病・小児慢性", "国の公費", "OTCにない効能")) assertRule("BR-087", refuse(patient, judgement = exempt(reason)))
        disease(patient, "8000001", isSuspected = true)
        disease(patient, "8000003")
        for (reason in listOf("がん", "OTCにない効能")) assertRule("BR-087", refuse(patient, judgement = exempt(reason)))
        disease(patient, "8000001")
        disease(patient, "8000002")
        subsidy(patient, "架空の国の制度")
        for (reason in listOf("がん", "指定難病・小児慢性", "国の公費", "OTCにない効能")) assertEquals("―" to reason, order(patient, judgement = exempt(reason)).judged())
        assertRule("BR-087", refuse(patient, judgement = exempt("OTCにない効能", "evidence" to "架空の効能"), medicine = ointment, form = "外用"))
    }

    private fun Scene.answer(patient: Long, pregnancy: String, isLactating: Boolean = false, vararg more: Pair<String, Any?>, user: User = doctor) =
        user.mutate("recordPregnancyAnswer", "patientId" to patient, "input" to mapOf("pregnancy" to pregnancy, "isLactating" to isLactating, "method" to "問診票") + more, select = "id")

    @Test
    fun `BR-256 妊婦と授乳婦の理由は、当てはまる回答があり、薬が対象の一覧にあるときだけ選べる`() = with(scene()) {
        val reason = exempt("妊婦・授乳婦")
        val patient = clinic.patient()
        assertRule("BR-256", refuse(patient, judgement = reason))
        answer(patient, "していない", isLactating = true)
        assertRule("BR-256", refuse(patient, judgement = reason)) // 授乳婦の除外の対象ではない薬
        assertEquals("―" to "妊婦・授乳婦", order(patient, judgement = reason, medicine = lactation).judged())
        answer(patient, "妊娠中", user = clinic.staff())
        assertEquals("―" to "妊婦・授乳婦", order(patient, judgement = reason).judged())
        assertRule("BR-256", refuse(patient, judgement = reason, medicine = lactation))
        assertRule("BR-256", refuse(patient, judgement = reason, medicine = ointment, form = "外用"))
        val man = clinic.patient(more = arrayOf("sex" to "男"))
        assertRule("BR-256", refuse(man, judgement = reason))
        assertRule("BR-256", doctor.refused("recordPregnancyAnswer", "patientId" to man, "input" to mapOf("pregnancy" to "していない", "isLactating" to false, "method" to "口頭"), select = "id"))
    }

    @Test
    fun `BR-256 回答は確かめるたびに 1 件ずつ残し、間違いは新しい回答を足して直す`() = with(scene()) {
        val patient = clinic.patient()
        answer(patient, "妊娠中", false, "answeredOn" to "2027-02-01")
        answer(patient, "可能性がある")
        answer(patient, "していない")
        val all = doctor.query("pregnancyAnswers", "patientId" to patient, select = "answeredOn pregnancy method recordedBy").rows
        assertEquals(listOf("2027-03-01" to "していない", "2027-03-01" to "可能性がある", "2027-02-01" to "妊娠中"), all.map { it.text("answeredOn") to it.text("pregnancy") })
        assertRule("BR-256", refuse(patient, judgement = exempt("妊婦・授乳婦")))
        val tomorrow = mapOf("pregnancy" to "していない", "isLactating" to false, "method" to "口頭", "answeredOn" to "2027-03-02")
        assertRule("BR-256", doctor.refused("recordPregnancyAnswer", "patientId" to patient, "input" to tomorrow, select = "id"))
        val stranger = clinic("別の架空病院").doctor()
        assertEquals("NOT_FOUND", stranger.refusedQuery("pregnancyAnswers", "patientId" to patient, select = "id").code)
        assertEquals("NOT_FOUND", stranger.refused("recordPregnancyAnswer", "patientId" to patient, "input" to tomorrow, select = "id").code)
    }

    @Test
    fun `UC-035 A5 妊娠と授乳を今回の受診で確かめていなければ、前回の回答と日付を示して知らせる`() = with(scene()) {
        val patient = clinic.patient()
        fun shown(target: Long = patient, medicine: Long = tablet) =
            doctor.query("otcSimilarCheck", "patientId" to target, "facilityMedicineIds" to listOf(medicine), "on" to "2027-03-01", select = "pregnancyAnswer { answeredOn } pregnancyNotice")
        assertContains(shown().text("pregnancyNotice")!!, "まだ確かめていません")
        answer(patient, "妊娠中", true, "answeredOn" to "2027-02-01")
        val notice = shown().text("pregnancyNotice")!!
        for (part in listOf("2027-02-01", "妊娠：妊娠中", "授乳：している")) assertContains(notice, part)
        answer(patient, "妊娠中")
        assertEquals("2027-03-01" to null, shown().let { it["pregnancyAnswer"].text("answeredOn") to it.text("pregnancyNotice") })
        assertEquals(null, shown(clinic.patient(more = arrayOf("sex" to "男"))).text("pregnancyNotice"))
        assertEquals(null, shown(clinic.patient(), ointment).text("pregnancyNotice"), "除外の対象でない薬だけなら、確かめなくてよい")
    }

    @Test
    fun `BR-087 UC-035 A3 検査、処置、手術の当日の処方は、14 日以内だけが対象になる`() = with(scene()) {
        val patient = clinic.patient()
        val refusal = refuse(patient, judgement = exempt("検査・処置・手術"), days = 15)
        assertRule("BR-087", refusal)
        assertContains(refusal.reasons.single(), "14 日以内")
        assertEquals("―" to "検査・処置・手術", order(patient, judgement = exempt("検査・処置・手術"), days = 14).judged())
        assertEquals("○" to null, order(patient, judgement = pays, days = 15).judged())
    }

    @Test
    fun `BR-088 UC-035 A2 使用が 6 か月未満なら達する日を示し、お薬手帳で確認した使用日を加えれば「―」にできる`() = with(scene()) {
        val patient = clinic.patient()
        order(patient, "2027-03-01", pays, days = 30)
        val refusal = refuse(patient, "2027-03-31", exempt("長期使用"))
        assertRule("BR-088", refusal)
        assertContains(refusal.reasons.single(), "2027-09-01")
        assertEquals("○", check(patient, "2027-03-31")["medicines"][0].text("suggestedResult"))
        assertRule("BR-088", refuse(patient, "2027-03-31", exempt("長期使用", "useStartedOn" to "2026-09-30")))
        assertRule("BR-088", refuse(patient, "2027-03-31", exempt("長期使用", "useStartedOn" to "2026-10-01", "evidence" to "架空のお薬手帳")))
        val saved = order(patient, "2027-03-31", exempt("長期使用", "useStartedOn" to "2026-09-30", "evidence" to "架空のお薬手帳"))
        assertEquals("2026-09-30" to "架空のお薬手帳", saved.item()["otcSimilarJudgement"].let { it.text("useStartedOn") to it.text("evidence") })
    }

    @Test
    fun `BR-088 中断が 1 か月以内なら続けて使ったとみなし、頓服は含めない`() = with(scene("2026-08-01T09:00")) {
        val (steady, interrupted, asNeeded) = List(3) { clinic.patient() }
        // 2026-08-29 に飲み終わり、次は 9 月 29 日（1 か月）と 30 日（1 か月を超える）
        for ((patient, next) in listOf(steady to "2026-09-29", interrupted to "2026-09-30")) {
            order(patient, "2026-08-01", days = 29)
            order(patient, next, days = 150)
        }
        order(asNeeded, "2026-08-01", days = null, more = mapOf("isAsNeeded" to true, "repeatCount" to 200))
        assertEquals(listOf<String?>("2026-08-01", "2026-09-30", null), listOf(steady, interrupted, asNeeded).map { check(it)["medicines"][0].text("usedSince") })
        assertEquals("―" to "長期使用", order(steady, judgement = exempt("長期使用")).judged())
        assertRule("BR-088", refuse(interrupted, judgement = exempt("長期使用")))
        val longUse = exempt("長期使用", "useStartedOn" to "2026-01-01", "evidence" to "架空のお薬手帳")
        assertRule("BR-088", refuse(asNeeded, judgement = longUse, days = null, more = mapOf("isAsNeeded" to true, "repeatCount" to 5)))
    }

    @Test
    fun `BR-089 外用薬の長期使用は、定められた薬だけで、条件を確認したものが必要である`() = with(scene()) {
        val patient = clinic.patient()
        val confirmed = exempt("長期使用", "evidence" to "架空の診断書")
        assertRule("BR-089", refuse(patient, judgement = confirmed, medicine = ointment, form = "外用"))
        val refusal = refuse(patient, judgement = exempt("長期使用"), medicine = listedOintment, form = "外用")
        assertRule("BR-089", refusal)
        assertContains(refusal.reasons.single(), "架空の皮膚の病気")
        assertEquals("―" to "長期使用", order(patient, judgement = confirmed, medicine = listedOintment, form = "外用").judged())
    }

    @Test
    fun `BR-090 地方の公費だけでは例外にならない`() = with(scene()) {
        val patient = clinic.patient()
        subsidy(patient, "架空市の助成", "13999")
        assertRule("BR-090", refuse(patient, judgement = exempt("国の公費")))
        assertEquals("○" to null, order(patient, judgement = pays).judged())
    }

    @Test
    fun `BR-091 UC-035 A4 欄が未入力なら薬を示して処方箋を発行させず、処方する医師が後から判断する`() = with(scene()) {
        val header = header(clinic.patient(), "2027-03-01")
        val clerk = clinic.staff()
        val byClerk = header + ("doctorId" to doctor.staffId)
        assertRule("BR-091", clerk.refused("orderPrescription", "header" to byClerk, "input" to input(pays, tablet, 7), select = select))
        val saved = doctor.mutate("orderPrescription", "header" to header, "input" to input(null, tablet, 7), select = select)
        val order = saved["order"].recordId
        val refusal = doctor.refusedQuery("prescriptionSheet", "orderId" to order, select = "lines")
        assertContains(refusal.reasons.single(), "架空の対象錠")
        val args = arrayOf("orderRpItemId" to saved.item()["item"].recordId, "input" to pays)
        for (other in listOf(clerk, clinic.doctor())) assertRule("BR-091", other.refused("judgeOtcSimilar", *args, select = select))
        assertEquals("○" to null, doctor.mutate("judgeOtcSimilar", *args, select = select).judged())
        assertContains(doctor.query("prescriptionSheet", "orderId" to order, select = "lines")["lines"][1].asString(), "○")
        val changed = doctor.mutate("judgeOtcSimilar", args[0], "input" to exempt("がん", "evidence" to "架空の紹介状"), select = select)
        assertEquals("―" to "がん", changed.judged(), "最後の判断を使う")
    }

    @Test
    fun `BR-092 2027 年 3 月 1 日より前の処方と、対象ではない薬には、判断を求めない`() = with(scene("2027-02-28T09:00")) {
        val patient = clinic.patient()
        val before = order(patient, "2027-02-28")
        assertEquals(null, before.judged())
        assertRule("BR-092", refuse(patient, "2027-02-28", pays))
        at("2027-03-05T09:00")
        doctor.query("prescriptionSheet", "orderId" to before["order"].recordId, select = "lines")
        assertRule("BR-092", doctor.refused("judgeOtcSimilar", "orderRpItemId" to before.item()["item"].recordId, "input" to pays, select = select))
        doctor.query("prescriptionSheet", "orderId" to order(patient, medicine = ordinary)["order"].recordId, select = "lines")
        assertRule("BR-092", refuse(patient, judgement = pays, medicine = ordinary))
    }

    @Test
    fun `UC-035 ほかの医療機関の患者と処方は見えず、判断もできない`() = with(scene()) {
        val patient = clinic.patient()
        val item = order(patient).item()["item"].recordId
        val stranger = clinic("別の架空病院").doctor()
        assertEquals("NOT_FOUND", stranger.refusedQuery("otcSimilarCheck", "patientId" to patient, "facilityMedicineIds" to listOf(tablet), select = "age").code)
        assertEquals("NOT_FOUND", stranger.refused("judgeOtcSimilar", "orderRpItemId" to item, "input" to pays, select = select).code)
    }
}
