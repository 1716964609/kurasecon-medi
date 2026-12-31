package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

const val ACCIDENT_MONTH = "id yearMonth scope outcome periodStart periodEnd actualDays newOrContinued claimCount"

/** 労災の請求の場面。患者、事業場、点数は、すべて架空 */
class AccidentScene(private val test: KuraseconTest) {
    val claims = ClaimScene(test)
    val scene = claims.scene
    val clerk = claims.clerk

    init {
        settings()
    }

    fun settings(vararg more: Pair<String, Any?>) =
        clerk.mutate("updateMedicalInstitution", "input" to test.institutionInput("1319999999", "架空病院") + mapOf("accidentInsuranceCode" to "1399999", "administratorName" to "架空 院長") + more, select = "id")

    fun insurance(patient: Long, vararg more: Pair<String, Any?>): Long = clerk.mutate(
        "registerAccidentInsurance", "patientId" to patient,
        "input" to mapOf(
            "kind" to "短期給付", "accidentType" to "業務災害", "injuredOn" to "2026-06-10", "laborInsuranceNumber" to "13199999999999", "businessName" to "架空工業", "businessAddress" to "東京都架空区2-2",
            "laborOffice" to "亀戸労働基準監督署",
        ) + more, select = "id",
    ).recordId

    fun month(vararg more: Pair<String, Any?>) =
        mapOf<String, Any?>("yearMonth" to "2026-06", "outcome" to "継続", "periodStart" to "2026-06-15", "periodEnd" to "2026-06-30", "newOrContinued" to "初診", "claimCount" to 1) + more
    fun save(insurance: Long, vararg more: Pair<String, Any?>): JsonNode = clerk.mutate("saveAccidentInsuranceMonth", "accidentInsuranceId" to insurance, "input" to month(*more), select = ACCIDENT_MONTH)

    fun combination(patient: Long) = scene.clinic.combination(patient, "労災")

    /** 労災を選んだ病名と症状詳記 */
    fun notes(patient: Long, scope: String = "外来", from: String = "2026-06-15") {
        val combination = combination(patient)
        scene.doctor.mutate("registerPatientDisease", "patientId" to patient, "input" to mapOf("diseaseCode" to "2", "scope" to scope, "startDate" to from, "insuranceCombinationId" to combination), select = "disease { id }")
        val texts = mapOf("clinicalSymptoms" to "架空の症状", "findings" to "架空の所見", "necessity" to "架空の必要性", "progress" to "架空の経過")
        clerk.mutate("registerSymptomDescriptions", "patientId" to patient, "input" to texts + mapOf("scope" to scope, "insuranceCombinationId" to combination, "monthFrom" to "2026-06"), select = "id")
    }

    /** 会計のすべての算定単位を、労災にする */
    fun toAccident(session: Long, patient: Long): JsonNode {
        with(scene) { accounting(session)["units"].rows.toList() }.forEach { scene.act("updateCalculationUnit", "calculationUnitId" to it["unit"].recordId, "input" to mapOf("insuranceCombinationId" to combination(patient))) }
        return scene.accounting(session)
    }

    /** 労災で受診し、会計を確定した患者。[month] が false なら、月の登録をしない */
    fun treated(patient: Long = scene.clinic.patient(), hasMonth: Boolean = true, claimCount: Int = 1, before: (Long) -> Unit = {}, vararg more: Pair<String, Any?>): Long {
        val insurance = insurance(patient, *more)
        if (hasMonth) save(insurance, "claimCount" to claimCount)
        notes(patient)
        val session = claims.visit(patient)
        toAccident(session, patient)
        before(session)
        claims.confirm(session)
        return patient
    }

    fun start(): List<JsonNode> = clerk.mutate("startAccidentClaimFiles", "claimMonth" to "2026-07", select = CLAIM_FILE).rows.toList()
    fun make(): List<JsonNode> = start().map { it["file"].recordId }.let { ids ->
        test.drainQueue()
        ids.map(claims::show)
    }
    fun records(view: JsonNode) = claims.records(view)
    fun refused() = clerk.refused("startAccidentClaimFiles", "claimMonth" to "2026-07", select = CLAIM_FILE)
}

/** 倍率と単価の出典：厚生労働省「労災診療費算定基準について」（令和 8 年 6 月 1 日以降適用）。ファイルの形の出典：労災の記録条件仕様（医科用、令和 8 年 6 月版） */
class Uc072AccidentClaimsTest : KuraseconTest() {
    private fun JsonNode.pointsOf(category: String) = this["units"].rows.first { it["unit"].text("categoryCode") == category }["unit"]["points"].asInt()

    @Test
    fun `UC-072 当月の内容を登録し、労災の単価で計算したファイルを作り、提出する`(): Unit = with(AccidentScene(this)) {
        treated()
        val view = make().single()
        assertEquals("作成済", view["file"].text("status"))
        assertEquals("RREC0100.UKE", view["file"].text("fileName"))
        val records = records(view)
        assertEquals("IR", records.first()[0])
        val receipt = records.single { it[0] == "RE" }
        assertEquals(38, receipt.size)
        val accident = records.single { it[0] == "RR" }
        // 回数 1、業務災害 1、入院外 3、初診 1、継続 3、実日数 1。初診料は架空の 100 点で、1 点 12 円
        assertEquals(listOf("1", "1", "3", "", "13199999999999", "20260610", "1", "3", "20260615", "20260630", "1"), accident.subList(1, 12))
        assertEquals(listOf("架空の経過", "100", "1200", "0", "", "", "1200"), accident.subList(15, 22))
        assertEquals(44, records.first { it[0] == "RI" }.size)
        assertEquals(1, records.count { it[0] == "SY" })
        // 診療所 3、提出日、東京労働局 13 の亀戸 13（別表 21）、指定病院番号、単価、請求金額、枚数
        val last = records.last()
        assertEquals(listOf("RS", "3", "20260615", "13", "13", "1399999"), last.take(6))
        assertEquals(listOf("1200", "1200", "1", "99"), last.subList(9, 13))
        at("2026-07-06T10:00")
        claims.submit(view["file"].recordId)
        val result = claims.result(view["file"].recordId)
        assertEquals("受理", result["file"].text("status"), result["file"].text("resultMessage"))
    }

    @Test
    fun `UC-072 A1 労働保険番号が届いていなくても登録でき、後で補える`(): Unit = with(AccidentScene(this)) {
        val patient = treated(more = arrayOf("laborInsuranceNumber" to null))
        fun number() = records(make().single()).single { it[0] == "RR" }[5]
        // 記録条件仕様では、番号が不明なら 9 を 14 桁書く
        assertEquals("99999999999999", number())
        val insurance = clerk.query("accidentInsuranceMonths", "patientId" to patient, select = "insurance { id }").rows.single()["insurance"].recordId
        clerk.mutate(
            "updateAccidentInsurance", "id" to insurance,
            "input" to mapOf("kind" to "短期給付", "accidentType" to "業務災害", "injuredOn" to "2026-06-10", "laborInsuranceNumber" to "13100000000001", "laborOffice" to "亀戸労働基準監督署"), select = "id",
        )
        assertEquals("13100000000001", number())
    }

    @Test
    fun `UC-072 A2 BR-213 長期給付やアフターケアは、月の登録もファイルの作成もできない`(): Unit = with(AccidentScene(this)) {
        val patient = scene.clinic.patient()
        val insurance = insurance(patient, "kind" to "その他（UKE を出力しない）")
        assertRule("BR-213", clerk.refused("saveAccidentInsuranceMonth", "accidentInsuranceId" to insurance, "input" to month(), select = "id"))
        notes(patient)
        val session = claims.visit(patient)
        toAccident(session, patient)
        claims.confirm(session)
        assertRule("BR-213", refused())
        // 短期給付の患者がいれば、その分だけを作り、残りは一覧にする
        treated()
        val view = make().single()
        assertEquals(1, view["file"]["receiptCount"].asInt())
        assertContains(view["problems"].rows.single()["error"].text("message")!!, "短期給付ではない")
    }

    @Test
    fun `UC-072 A3 自動入力は、前月の転帰と新継再別を引き継ぎ、請求回数に 1 を足す`(): Unit = with(AccidentScene(this)) {
        val insurance = insurance(scene.clinic.patient())
        fun suggest(month: String) = clerk.query("suggestAccidentInsuranceMonth", "accidentInsuranceId" to insurance, "yearMonth" to month, select = "outcome periodStart periodEnd newOrContinued claimCount")
        assertContains(clerk.refusedQuery("suggestAccidentInsuranceMonth", "accidentInsuranceId" to insurance, "yearMonth" to "2026-07", select = "claimCount").reasons.single(), "前月の登録がない")
        save(insurance, "newOrContinued" to "再発", "claimCount" to 4)
        val july = suggest("2026-07")
        assertEquals(listOf("継続", "2026-07-01", "2026-07-31", "再発"), listOf("outcome", "periodStart", "periodEnd", "newOrContinued").map { july.text(it) })
        assertEquals(5, july["claimCount"].asInt())
    }

    @Test
    fun `UC-072 A4 必須のコメントがない 1 件だけを外して原因を一覧にし、補うと入る`(): Unit = with(AccidentScene(this)) {
        treated()
        var (visit, comment) = 0L to 0L
        treated(scene.clinic.patient("架空 次郎"), before = { session ->
            visit = session
            val item = scene.act("addCalculationItems", "calculationUnitId" to scene.accounting(session)["units"].rows.first()["unit"].recordId, "items" to listOf(mapOf("commentCode" to "1", "commentValue" to "仮")))
            comment = with(scene) { item.itemId("架空のコメント") }
            scene.act("updateCalculationItem", "calculationItemId" to comment, "commentValue" to "")
        })
        val view = make().single()
        assertEquals(1, view["file"]["receiptCount"].asInt())
        val problem = view["problems"].rows.single()
        assertEquals(listOf("P2", "必須コメントなし"), listOf(problem["patient"].text("patientNumber"), problem["error"].text("kind")))
        assertTrue(problem["isExcluded"].asBoolean())
        scene.act("updateCalculationItem", "calculationItemId" to comment, "commentValue" to "架空の値")
        claims.confirm(visit)
        val again = make().single()
        assertEquals(2, again["file"]["receiptCount"].asInt(), again.toString())
        assertTrue(again["problems"].rows.none())
    }

    @Test
    fun `UC-072 A4 当月の登録がないレセプトも外して、原因を一覧にする`(): Unit = with(AccidentScene(this)) {
        treated()
        treated(scene.clinic.patient("架空 次郎"), hasMonth = false)
        val problem = make().single()["problems"].rows.single()
        assertEquals("P2", problem["patient"].text("patientNumber"))
        assertContains(problem["error"].text("message")!!, "転帰")
    }

    @Test
    fun `UC-072 手順 1 月の登録は、同じ月と区分で 1 件だけで、負傷した月から当月までにする`(): Unit = with(AccidentScene(this)) {
        val patient = scene.clinic.patient()
        val insurance = insurance(patient)
        save(insurance)
        save(insurance, "claimCount" to 2)
        save(insurance, "scope" to "入院", "outcome" to "治ゆ")
        val months = clerk.query("accidentInsuranceMonths", "patientId" to patient, select = "months { $ACCIDENT_MONTH }").rows.single()["months"].rows
        assertEquals(listOf("入外共通" to 2, "入院" to 1), months.map { it.text("scope")!! to it["claimCount"].asInt() })
        fun refuse(vararg more: Pair<String, Any?>) = clerk.refused("saveAccidentInsuranceMonth", "accidentInsuranceId" to insurance, "input" to month(*more), select = "id").reasons.joinToString()
        assertContains(refuse("yearMonth" to "2026-05", "periodStart" to "2026-05-01", "periodEnd" to "2026-05-31"), "負傷した月より前")
        assertContains(refuse("yearMonth" to "2026-07", "periodStart" to "2026-07-01", "periodEnd" to "2026-07-31"), "当月より後")
        assertContains(refuse("periodEnd" to "2026-07-01"), "診療月の中")
        assertContains(refuse("claimCount" to 1000), "1～999")
    }

    @Test
    fun `BR-211 労災を選んでいない病名、症状詳記、摘要は、労災のファイルに入らない`(): Unit = with(AccidentScene(this)) {
        val patient = scene.clinic.patient()
        scene.disease(patient, "1")
        clerk.mutate("registerReceiptRemark", "patientId" to patient, "input" to mapOf("text" to "健保の摘要", "scope" to "外来", "monthFrom" to "2026-06"), select = "id")
        treated(patient)
        clerk.mutate("registerReceiptRemark", "patientId" to patient, "input" to mapOf("text" to "労災の摘要", "scope" to "外来", "monthFrom" to "2026-06", "insuranceCombinationId" to combination(patient)), select = "id")
        val records = records(make().single())
        assertEquals(listOf("2"), records.filter { it[0] == "SY" }.map { it[1] })
        assertEquals(listOf("労災の摘要"), records.filter { it[0] == "CO" }.map { it[4] })
        assertEquals(4, records.count { it[0] == "SJ" })
    }

    @Test
    fun `BR-211 労災を選んだ病名がない労災のレセプトに、「病名なし」の問題を出す`(): Unit = with(AccidentScene(this)) {
        fun missing(patient: Long) = clerk.mutate("openReceipts", "claimMonth" to "2026-07", select = "receipts { receipt { patientId } problems { kind message } }")["receipts"].rows
            .filter { it["receipt"]["patientId"].asLong() == patient }.flatMap { it["problems"].rows }.filter { it.text("kind") == "病名なし" }.map { it.text("message")!! }
        val patient = scene.clinic.patient()
        scene.disease(patient, "1")
        insurance(patient)
        val session = claims.visit(patient)
        toAccident(session, patient)
        claims.confirm(session)
        assertContains(missing(patient).single(), "労災を選んだ病名がありません")
        notes(patient)
        assertEquals(emptyList(), missing(patient))

        // 反対に、労災だけの病名は、健康保険のレセプトの病名に数えない
        val insured = claims.patient()
        insurance(insured)
        notes(insured)
        claims.confirm(claims.visit(insured))
        assertContains(missing(insured).single(), "レセプトに載せる病名がありません")
    }

    @Test
    fun `BR-212 1 点を 12 円とし、非課税の医療機関では 11 円 50 銭とする`(): Unit = with(AccidentScene(this)) {
        val patient = scene.clinic.patient()
        insurance(patient)
        val session = claims.visit(patient)
        toAccident(session, patient)
        // 初診 100 点と検査 55 点で 155 点。11.5 円では 1782.5 円になり、1 円未満を切り捨てる
        scene.act("addCalculationUnit", "sessionAccountingId" to scene.accounting(session)["accounting"].recordId, "input" to mapOf("items" to listOf(mapOf("procedureCode" to "7")), "insuranceCombinationId" to combination(patient)))
        fun cost() = clerk.query("sessionAccounting", "sessionId" to session, select = "charges { points medicalCost amount }")["charges"].rows.single().let { Triple(it["points"].asInt(), it.text("medicalCost")!!.toBigDecimal().toInt(), it.text("amount")!!.toBigDecimal().toInt()) }
        assertEquals(Triple(155, 1860, 0), cost())
        settings("isTaxExempt" to true, "taxExemptFrom" to "2026-07-01")
        assertEquals(1860, cost().second)
        settings("isTaxExempt" to true)
        assertEquals(1782, cost().second)
        val other = scene.clinic.patient("架空 次郎")
        treated(other)
        val records = records(make().single())
        assertEquals("1150", records.last()[9])
        assertEquals("1150", records.single { it[0] == "RR" }.last())
    }

    @Test
    fun `BR-214 四肢の処置、手術、リハビリは 1点5倍、手の処置と手術は 2 倍にする`(): Unit = with(AccidentScene(this)) {
        val patient = scene.clinic.patient()
        insurance(patient)
        val session = claims.visit(patient)
        val accounting = toAccident(session, patient)["accounting"].recordId
        val accident = combination(patient)
        fun add(code: String, category: String? = null) = scene.act("addCalculationUnit", "sessionAccountingId" to accounting, "input" to mapOf("items" to listOf(mapOf("procedureCode" to code)), "categoryCode" to category, "insuranceCombinationId" to accident))
        fun unit(category: String) = scene.accounting(session)["units"].rows.first { it["unit"].text("categoryCode") == category }["unit"].recordId
        fun change(category: String, vararg input: Pair<String, Any?>) = scene.act("updateCalculationUnit", "calculationUnitId" to unit(category), "input" to mapOf(*input))
        add("7", "40")
        add("8")
        add("6", "80")
        // 55 点の 1.5 倍は 82.5 点。1 点未満は切り上げる
        assertEquals(83, change("40", "accidentSite" to "四肢").pointsOf("40"))
        assertEquals(110, change("40", "accidentSite" to "手").pointsOf("40"))
        assertEquals(2000, change("50", "accidentSite" to "手").pointsOf("50"))
        assertEquals(105, change("80", "accidentSite" to "四肢").pointsOf("80"))
        fun refuse(category: String, site: String) = scene.refuse("updateCalculationUnit", "calculationUnitId" to unit(category), "input" to mapOf("accidentSite" to site))
        assertRule("BR-214", refuse("80", "手"))
        assertRule("BR-214", refuse("11", "四肢"))
        assertEquals(1000, change("50", "clearsAccidentSite" to true).pointsOf("50"))
        // 健保に変えると、倍率はなくなる
        scene.clinic.insurance(patient)
        assertEquals(55, change("40", "insuranceCombinationId" to scene.clinic.combination(patient, "協会")).pointsOf("40"))
        assertRule("BR-214", refuse("40", "四肢"))
    }

    @Test
    fun `BR-214 入院基本料は、入院 2 週間以内を 1点3倍、その後を 1点01倍にし、加算には掛けない`(): Unit = with(InpatientScene(this)) {
        standard("架空加算")
        at("2026-06-01T10:00")
        val patient = clinic.patient().also { clinic.insurance(it) }
        val stay = admit(patient, "2026-06-01")
        clerk.mutate("registerAccidentInsurance", "patientId" to patient, "input" to mapOf("kind" to "短期給付"), select = "id")
        insure(stay, patient, "労災", "2026-06-01")
        at("2026-06-20T10:00")
        import(stay, "2026-06-01", "2026-06-16")
        fun points(date: String) = clerk.query("costCalendarDay", "calendarId" to calendarId(stay), "date" to date, select = "units { unit { categoryCode points } }")["units"].rows.filter { it["unit"].text("categoryCode") == "90" }.sumOf { it["unit"]["points"].asInt() }
        assertEquals(1330, points("2026-06-14"))
        assertEquals(1040, points("2026-06-15"))
    }

    @Test
    fun `BR-215 労働基準監督署ごとにファイルを分け、初回分だけに監督署のコードを書く`(): Unit = with(AccidentScene(this)) {
        treated()
        treated(scene.clinic.patient("架空 次郎"), more = arrayOf("laborOffice" to "札幌中央労働基準監督署"))
        treated(scene.clinic.patient("架空 三郎"), claimCount = 2, more = arrayOf("laborOffice" to "札幌中央労働基準監督署"))
        val files = make()
        assertEquals(listOf("RREC0100.UKE", "RREC0200.UKE", "RREC0300.UKE"), files.map { it["file"].text("fileName") })
        val codes = files.map { records(it).last().subList(3, 5) }
        assertEquals(setOf(listOf("01", "01"), listOf("", ""), listOf("13", "13")), codes.toSet())
    }

    @Test
    fun `BR-215 監督署が未登録のものが 1 件でもあれば、どのファイルも作れない`(): Unit = with(AccidentScene(this)) {
        treated()
        treated(scene.clinic.patient("架空 次郎"), more = arrayOf("laborOffice" to null))
        val refusal = refused()
        assertRule("BR-215", refusal)
        assertContains(refusal.reasons.single(), "P2")
        assertTrue(clerk.query("claimFiles", "claimMonth" to "2026-07", select = "file { id }").rows.none())
    }

    @Test
    fun `BR-216 入院分は、請求を確定しなくても、作成したときのカレンダーの内容で請求する`(): Unit = with(InpatientScene(this)) {
        val input = institutionInput("1319999999", "架空病院") + mapOf("accidentInsuranceCode" to "1399999", "administratorName" to "架空 院長")
        clerk.mutate("updateMedicalInstitution", "input" to input, select = "id")
        val patient = clinic.patient().also { clinic.insurance(it) }
        val accident = clerk.mutate(
            "registerAccidentInsurance", "patientId" to patient,
            "input" to mapOf("kind" to "短期給付", "accidentType" to "通勤災害", "injuredOn" to "2026-06-15", "laborOffice" to "亀戸"), select = "id",
        ).recordId
        val month = mapOf("yearMonth" to "2026-06", "outcome" to "治ゆ", "periodStart" to "2026-06-15", "periodEnd" to "2026-06-15", "newOrContinued" to "初診", "claimCount" to 1)
        clerk.mutate("saveAccidentInsuranceMonth", "accidentInsuranceId" to accident, "input" to month, select = "id")
        val stay = finished(patient = patient, insurance = "労災")
        val combination = clinic.combination(patient, "労災")
        doctor.mutate("registerPatientDisease", "patientId" to patient, "input" to mapOf("diseaseCode" to "1", "scope" to "入院", "startDate" to "2026-06-15", "insuranceCombinationId" to combination), select = "disease { id }")
        val texts = mapOf("clinicalSymptoms" to "架空の症状", "findings" to "架空の所見", "necessity" to "架空の必要性", "progress" to "架空の経過", "scope" to "入院", "insuranceCombinationId" to combination, "monthFrom" to "2026-06")
        clerk.mutate("registerSymptomDescriptions", "patientId" to patient, "input" to texts, select = "id")
        fun make(): List<String> {
            val id = clerk.mutate("startAccidentClaimFiles", "claimMonth" to "2026-07", select = CLAIM_FILE).rows.single()["file"].recordId
            drainQueue()
            val view = clerk.query("claimFile", "id" to id, select = CLAIM_FILE)
            assertEquals("作成済", view["file"].text("status"), view.toString())
            return clerk.download(view["file"].text("storageKey")!!).second.toString(charset("Shift_JIS")).split("\r\n").first { it.startsWith("RR,") }.split(",")
        }
        // 1000 点の 1.3 倍。通勤災害は 3、入院の帳票は 2
        val first = make()
        assertEquals(listOf("3", "2"), first.subList(2, 4))
        assertEquals(listOf("1300", "15600"), first.subList(16, 18))
        add(stay, "7", "2026-06-15")
        assertEquals("1355", make()[16])
    }

    @Test
    fun `UC-072 会計が変わったファイルは提出できず、労災は医療保険のファイルに入らない`(): Unit = with(AccidentScene(this)) {
        treated()
        val file = make().single()["file"].recordId
        claims.settled(claims.patient("架空 次郎"))
        val health = claims.make()
        assertEquals(1, health["file"]["receiptCount"].asInt())
        assertContains(clerk.refused("startClaimFile", "claimMonth" to "2026-07", "payer" to "労災", "purpose" to "請求用", select = CLAIM_FILE).reasons.single(), "労災請求")
        make()
        at("2026-07-06T10:00")
        assertContains(clerk.refused("submitClaimFile", "id" to file, select = CLAIM_FILE).reasons.single(), "作り直して")
    }

    @Test
    fun `NFR-011 UC-072 ほかの医療機関の労災の登録は見えず、直せず、請求もできない`(): Unit = with(AccidentScene(this)) {
        val patient = treated()
        val insurance = clerk.query("accidentInsuranceMonths", "patientId" to patient, select = "insurance { id }").rows.single()["insurance"].recordId
        val stranger = clinic("架空の別の病院").admin
        stranger.mutate("updateMedicalInstitution", "input" to institutionInput("1318888888", "架空の別の病院") + mapOf("accidentInsuranceCode" to "1388888", "administratorName" to "架空 別人"), select = "id")
        val refusals = listOf(
            stranger.refusedQuery("accidentInsuranceMonths", "patientId" to patient, select = "insurance { id }"),
            stranger.refusedQuery("suggestAccidentInsuranceMonth", "accidentInsuranceId" to insurance, "yearMonth" to "2026-07", select = "claimCount"),
            stranger.refused("saveAccidentInsuranceMonth", "accidentInsuranceId" to insurance, "input" to month(), select = "id"),
        )
        refusals.forEach { assertContains(it.reasons.single(), "見つかりません") }
        assertContains(stranger.refused("startAccidentClaimFiles", "claimMonth" to "2026-07", select = CLAIM_FILE).reasons.single(), "労災のレセプトがありません")
    }
}
