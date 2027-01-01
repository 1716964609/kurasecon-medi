package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.demo.DemoScore
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * ファイルの形式の出典：レセプト電算処理システム 電子レセプトの作成手引き 記録条件仕様（医科、令和 8 年 8 月版）
 * https://shinryohoshu.mhlw.go.jp/shinryohoshu/file/spec/R08bt1_1_kiroku.pdf
 * 患者、病名、点数は、すべて架空のもの。
 */
class Uc069ClaimFilesTest : KuraseconTest() {
    @Test
    fun `UC-069 社保と国保のファイルを別に作り、提出すると受理される`(): Unit = with(ClaimScene(this)) {
        settled()
        settled(patient(insurance = arrayOf("insuranceSystem" to "国保")))
        settled()
        val social = make("社会保険")
        val national = make("国民健康保険")
        assertEquals(listOf("作成済" to 2, "作成済" to 1), listOf(social, national).map { it.status() to it["file"]["receiptCount"].asInt() })
        assertEquals("RECEIPTC.UKE", social["file"].text("fileName"))
        assertEquals("2026-07-10", social.text("deadline"))
        at("2026-07-06T10:00")
        val submitted = submit(social.fileId())
        assertEquals("提出済", submitted.status())
        assertContains(submitted["file"].text("submittedAt")!!, "2026-07-06T10:00")
        assertEquals("受理", result(social.fileId()).status())
        assertEquals(listOf("2026-07", "2026-07"), receipts().filter { it.text("payer") == "社会保険" }.map { it.text("claimMonth") })
    }

    @Test
    fun `UC-069 C-039 ファイルは記録条件仕様の形で、最後は EOF で終わる`(): Unit = with(ClaimScene(this)) {
        settled()
        val file = make()
        val text = content(file)
        assertTrue(text.endsWith("\r\n\u001A"))
        assertFalse('"' in text)
        val days = List(31) { if (it == 14) "1" else "" }.joinToString(",")
        val blanks = { count: Int -> ",".repeat(count) }
        val expected = listOf(
            "IR,1,13,1,9999999,,架空病院,202607,00,03-0000-0000",
            // 医保単独、本人、入院外は 1112。女は 2。カルテ番号は 14 番目、カタカナは 37 番目で、全部で 38 項目
            "RE,1,1112,202606,架空　患者１,2,19800401,,,,,,,P1" + blanks(22) + ",カクウカンジャ１,",
            // 合計点数は 6 番目で、全部で 15 項目
            "HO,99999997,架空,1,1,100" + blanks(9),
            "JD,1,$days",
            "MF,00" + blanks(31),
            "SY,2,20260401,1,,,,",
            "SI,11,1,1,,100,1" + blanks(6) + ",$days",
            "GO,1,100,99",
        )
        assertEquals(expected, text.removeSuffix("\u001A").trim().split("\r\n"))
    }

    @Test
    fun `BR-515 見本の点数表で会計をすると、国のコードと点数がファイルに出て、まとめの点数に含まれる検査は、コードだけが出る`() {
        val score = ScoreScene(this)
        with(ClaimScene(this, score)) {
            val patient = patient()
            score.disease(patient, "204", from = "2026-06-15")
            val tests = arrayOf("D005/5", "D007/1/総蛋白", "D007/1/尿酸", "D007/1/カリウム", "D007/1/クレアチニン", "D007/1/グルコース")
            confirm(visit(patient) {
                score.perform(it, *tests)
                score.prescribe(it, score.rp(1, 2, days = 5), dispensing = "院外")
            })
            val items = records(make()).of("SI").associate { it[3] to it[5] }
            // 一緒に算定する初診料と加算は、最後の行に 291 + 15 点を書く。ほかは、末梢血液一般、採血、血液と生化学の判断料、処方箋料、ベースアップ評価料。コードは NDB オープンデータ、点数は告示
            val expected = mapOf("111000110" to "", DemoScore.code("A000/注16イ") to "306", "160008010" to "21", "160095710" to "40", "160061810" to "125", "160061910" to "144", "120002910" to "60", "180725710" to "17")
            assertEquals(expected, items.filterKeys { it in expected })
            assertEquals("93", items[DemoScore.code("D007/注イ")])
            // 検査の名前と、まとめの点数を、一つの算定として続けて書く。診療識別は先頭、点数は最後だけ
            val combined = records(make()).of("SI").let { all -> all.subList(all.indexOfFirst { it[3] == DemoScore.code("D007/1/総蛋白") }.coerceAtLeast(0), all.size) }.take(tests.size)
            assertEquals((tests.drop(1).map { DemoScore.code(it) }.sorted() + DemoScore.code("D007/注イ")).toSet(), combined.map { it[3] }.toSet())
            assertEquals(listOf("60") + List(tests.size - 1) { "" }, combined.map { it[1] })
            assertEquals(List(tests.size - 1) { "" } + "93", combined.map { it[5] })
        }
    }

    @Test
    fun `UC-069 公費を使った診療は、公費レコードと負担区分で分ける`(): Unit = with(ClaimScene(this)) {
        val program = mapOf(
            "name" to "架空の公費", "issuer" to "架空", "appliesToOutpatient" to true, "appliesToInpatient" to true, "validFrom" to "2026-04-01",
            "burdenRules" to listOf(mapOf("scope" to "外来", "calculationType" to "負担なし", "counterRounding" to "10円未満四捨五入", "claimRounding" to "1円未満四捨五入")),
        )
        val subsidy = clerk.mutate("registerPublicSubsidy", "input" to program, select = "subsidy { id }")["subsidy"].recordId
        val patient = patient()
        clerk.mutate("registerPatientSubsidy", "patientId" to patient, "input" to mapOf("publicSubsidyId" to subsidy, "payerNumber" to "99999997", "recipientNumber" to "12345", "validFrom" to "2026-04-01"), select = "patientSubsidy { id }")
        scene.disease(patient)
        val session = visit(patient) { scene.request(it, mapOf("procedureCode" to "6")) }
        val treatment = with(scene) { accounting(session).unit("架空の処置")["unit"].recordId }
        scene.act("updateCalculationUnit", "calculationUnitId" to treatment, "input" to mapOf("insuranceCombinationId" to clinic.combination(patient, "協会 + 架空の公費")))
        confirm(session)
        val records = records(make())
        // 医保と 1 種の公費の併用
        assertEquals("1122", records.of("RE").single()[2])
        assertEquals("170", records.of("HO").single()[5])
        val public = records.of("KO").single()
        assertEquals(listOf("99999997", "0012345", "1", "70", "0"), listOf(public[1], public[2], public[4], public[5], public[6]))
        // 負担区分は、医保だけが 1、医保と第一公費が 2
        assertEquals(setOf("1" to "1", "6" to "2"), records.of("SI").map { it[3] to it[2] }.toSet())
        assertEquals("170", records.of("GO").single()[2])
        assertEquals("受理", accepted().status())
    }

    @Test
    fun `UC-069 薬、コメント、摘要、症状詳記、特記事項、転帰を書く`(): Unit = with(ClaimScene(this)) {
        val patient = patient(rate = 2, birth = "1955-04-01")
        scene.doctor.mutate(
            "registerPatientDisease", "patientId" to patient,
            "input" to mapOf("diseaseCode" to "1", "isMain" to true, "scope" to "外来", "startDate" to "2026-06-01", "endDate" to "2026-06-15", "outcome" to "治癒", "modifiers" to listOf(mapOf("code" to "9999", "name" to "架空の", "position" to "接頭語"))),
            select = "disease { id }",
        )
        val session = visit(patient) { scene.prescribe(it, scene.rp(1, 2, days = 5)) }
        scene.act("addCalculationUnit", "sessionAccountingId" to scene.accounting(session)["accounting"].recordId, "input" to mapOf("items" to listOf(mapOf("procedureCode" to "6"), mapOf("commentCode" to "1", "commentValue" to "左足"))))
        confirm(session)
        clerk.mutate("registerReceiptRemark", "patientId" to patient, "input" to mapOf("text" to "架空の摘要", "scope" to "外来", "monthFrom" to "2026-06"), select = "id")
        clerk.mutate(
            "registerSymptomDescriptions", "patientId" to patient,
            "input" to mapOf("clinicalSymptoms" to "架空の症状\n次の段落", "findings" to "所見", "necessity" to "必要性", "progress" to "経過", "scope" to "外来", "monthFrom" to "2026-06"),
            select = "id",
        )
        val records = records(make())
        val common = records.of("RE").single()
        // 高齢受給者の一般は 8。特記事項は「29 区エ」
        assertEquals("1118" to "29", common[2] to common[11])
        assertEquals(listOf("SY", "1", "20260601", "2", "9999", "", "01", ""), records.of("SY").single())
        // 診療識別は最初の項目だけ、点数は最後の項目だけに書く。回数は日数
        val (first, second) = records.of("IY")
        assertEquals(listOf("21", "1", "3", "", "5"), listOf(first[1], first[3], first[4], first[5], first[6]))
        assertEquals(listOf("", "2", "3", "5"), listOf(second[1], second[3], second[4], second[6]))
        assertTrue(second[5].toInt() > 0)
        assertEquals(listOf(listOf("CO", "", "1", "1", "左足"), listOf("CO", "99", "1", "810000001", "架空の摘要")), records.of("CO"))
        assertEquals(listOf(listOf("SJ", "01", "架空の症状"), listOf("SJ", "", "次の段落"), listOf("SJ", "02", "所見"), listOf("SJ", "03", "必要性"), listOf("SJ", "04", "経過")), records.of("SJ"))
    }

    @Test
    fun `UC-069 A1 ほかの人が作成している間は、後でやり直すよう伝える`(): Unit = with(ClaimScene(this)) {
        settled()
        val first = start()
        val colleague = clinic.staff()
        fun again() = colleague.refused("startClaimFile", "claimMonth" to "2026-07", "payer" to "国民健康保険", "purpose" to "請求用", select = CLAIM_FILE)
        assertContains(again().reasons.single(), "ほかの職員が")
        assertEquals("作成中", show(first).status())
        drainQueue()
        assertEquals("作成済", show(first).status())
        assertEquals("作成中", colleague.mutate("startClaimFile", "claimMonth" to "2026-07", "payer" to "国民健康保険", "purpose" to "請求用", select = CLAIM_FILE).status())
    }

    @Test
    fun `UC-069 A2 エラーのあるレセプトは入れずに、患者と種類を一覧にし、直すと入る`(): Unit = with(ClaimScene(this)) {
        settled()
        val patient = patient()
        scene.disease(patient)
        val session = visit(patient)
        clinic.admit(clinic.patient(), scene.doctor)
        val before = make()
        assertEquals(setOf<Pair<String?, String?>>("P2" to "外来請求未確定", "P3" to "入院保険組合せ未登録"), before.kinds().toSet())
        assertTrue(before["problems"].rows.all { it["isExcluded"].asBoolean() })
        assertEquals(1, records(before).of("RE").size)
        confirm(session)
        assertEquals(2, records(make()).of("RE").size)
    }

    @Test
    fun `UC-069 A2 すべてのレセプトにエラーがあれば、提出できるファイルはない`(): Unit = with(ClaimScene(this)) {
        visit(patient())
        val file = make()
        assertEquals("失敗", file.status())
        assertNull(file["file"].text("storageKey"))
        assertContains(clerk.refused("submitClaimFile", "id" to file.fileId(), select = CLAIM_FILE).reasons.single(), "作成済み")
    }

    @Test
    fun `UC-069 A2 性別が分からない患者は、ファイルに書けないことを一覧に示す`(): Unit = with(ClaimScene(this)) {
        settled()
        settled(clinic.patient("架空 不詳", "1980-04-01", "sex" to "不明").also { clinic.insurance(it) })
        val file = make()
        assertEquals(1, file["file"]["receiptCount"].asInt())
        assertEquals<List<Pair<String?, String?>>>(listOf("P2" to "記録不可"), file.kinds())
        assertContains(file["problems"][0]["error"].text("message")!!, "性別")
    }

    @Test
    fun `UC-069 A3 受理のときにエラーが見つかれば、直して作り直す`(): Unit = with(ClaimScene(this)) {
        val patient = patient()
        confirm(visit(patient))
        val returned = accepted()
        assertEquals("差戻し", returned.status())
        assertContains(returned["file"].text("resultMessage")!!, "レセプト番号 1：傷病名がありません")
        scene.disease(patient)
        assertEquals("受理", accepted().status())
    }

    @Test
    fun `UC-069 作成した後に会計が変わったファイルは、提出できない`(): Unit = with(ClaimScene(this)) {
        val patient = settled()
        val file = make().fileId()
        confirm(visit(patient, "2026-06-14"))
        at("2026-07-06T10:00")
        assertContains(clerk.refused("submitClaimFile", "id" to file, select = CLAIM_FILE).reasons.single(), "作り直して")
    }

    @Test
    fun `UC-069 受理されたレセプトは、後で会計を変えても変わらず、次のファイルにも入らない`(): Unit = with(ClaimScene(this)) {
        val patient = settled()
        accepted()
        confirm(visit(patient, "2026-06-14"))
        assertEquals(100, receipts().single()["receipt"]["totalPoints"].asInt())
        assertEquals("失敗", make().status())
    }

    @Test
    fun `BR-202 締切は翌月 10 日で、土曜日でも延びない`(): Unit = with(ClaimScene(this)) {
        at("2026-09-15T09:00")
        val patient = patient()
        settled(patient, "2026-09-15")
        val file = make(month = "2026-10").fileId()
        assertContains(clerk.refused("submitClaimFile", "id" to file, select = CLAIM_FILE).reasons.single(), "診療月が終わってから")
        // 2026 年 10 月 10 日は土曜日
        at("2026-10-11T00:01")
        assertRule("BR-202", clerk.refused("submitClaimFile", "id" to file, select = CLAIM_FILE))
        at("2026-10-10T23:59")
        assertEquals("提出済", submit(file).status())
    }

    @Test
    fun `BR-203 外来は先に確定が必要で、入院は確定しなくてもカレンダーの内容を入れる`(): Unit = with(InpatientScene(this)) {
        clerk.mutate("updateMedicalInstitution", "input" to institutionInput("1319999999", "架空病院"), select = "id")
        val patient = clinic.patient().also { clinic.insurance(it) }
        doctor.mutate("registerPatientDisease", "patientId" to patient, "input" to mapOf("diseaseCode" to "1", "scope" to "入院・外来", "startDate" to "2026-06-15"), select = "disease { id }")
        val stay = finished(patient = patient, insurance = "協会")
        add(stay, "6", "2026-06-15")
        val session = clinic.session(patient, doctor, "2026-06-15T16:00:00+09:00")
        doctor.mutate("openOutpatientRecord", "sessionId" to session, select = "session { id }")
        doctor.mutate("saveOutpatientRecord", "sessionId" to session, "input" to mapOf("content" to "架空の診療録"), select = "id")
        doctor.mutate("finishConsultation", "sessionId" to session, select = "session { id }")
        val accounting = clerk.mutate("openSessionAccounting", "sessionId" to session, select = "accounting { id }")["accounting"].recordId
        clerk.mutate("addCalculationUnit", "sessionAccountingId" to accounting, "input" to mapOf("items" to listOf(mapOf("procedureCode" to "6"))), select = "totalPoints")
        fun make(scope: String): Pair<List<List<String>>, Map<String?, Boolean>> {
            val id = clerk.mutate("startClaimFile", "claimMonth" to "2026-07", "payer" to "社会保険", "purpose" to "請求用", "scope" to scope, select = CLAIM_FILE)["file"].recordId
            drainQueue()
            val view = clerk.query("claimFile", "id" to id, select = CLAIM_FILE)
            val key = view["file"].text("storageKey")
            val records = if (key == null) emptyList() else clerk.download(key).second.toString(charset("Shift_JIS")).trim().split("\r\n").map { it.split(",") }
            return records to view["problems"].rows.associate { it["error"].text("kind") to it["isExcluded"].asBoolean() }
        }
        val (both, problems) = make("入外両方")
        assertEquals(mapOf<String?, Boolean>("外来請求未確定" to true, "入院請求未確定" to false), problems)
        val common = both.single { it[0] == "RE" }
        assertEquals("1111" to "20260615", common[2] to common[8])
        assertEquals("1070", both.single { it[0] == "HO" }[5])
        assertEquals(setOf("90" to "10", "40" to "6"), both.filter { it[0] == "SI" }.map { it[1] to it[3] }.toSet())
        clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to accounting, select = "difference")
        assertEquals(listOf("1112"), make("外来のみ").first.filter { it[0] == "RE" }.map { it[2] })
        assertEquals(listOf("1111"), make("入院のみ").first.filter { it[0] == "RE" }.map { it[2] })
    }

    @Test
    fun `BR-204 機種依存文字を、受理される文字に置き換える`(): Unit = with(ClaimScene(this)) {
        rename("架空病院㈱")
        val patient = settled()
        clerk.mutate("registerReceiptRemark", "patientId" to patient, "input" to mapOf("text" to "①髙\"ｶﾞ,A～", "scope" to "外来", "monthFrom" to "2026-06"), select = "id")
        val records = records(make())
        assertEquals("架空病院（株）", records.of("IR").single()[6])
        assertEquals("１高”ガ，Ａ〜", records.of("CO").single()[4])
    }

    @Test
    fun `BR-025 UC-069 使えない漢字を含む氏名は、カタカナで書く`(): Unit = with(ClaimScene(this)) {
        settled(patient("髙架 空子"))
        assertEquals("カクウ　カンジャ１", records(make()).of("RE").single()[4])
    }

    @Test
    fun `BR-205 テスト患者は、請求ファイルに入れない`(): Unit = with(ClaimScene(this)) {
        settled()
        val tester = clinic.patient("テスト 架空", "1980-04-01", "isTest" to true).also { clinic.insurance(it) }
        settled(tester)
        val file = make()
        assertEquals(1, file["file"]["receiptCount"].asInt())
        assertTrue(file["problems"].rows.none())
    }

    @Test
    fun `BR-197 点検用のファイルは院外処方を含み、請求には使えない`(): Unit = with(ClaimScene(this)) {
        settled { scene.prescribe(it, scene.rp(1, days = 5), dispensing = "院外") }
        assertTrue(records(make()).of("IY").isEmpty())
        val check = make(purpose = "点検用")
        val medicine = records(check).of("IY").single()
        assertEquals(listOf("21", "1", "3", "0", "5"), listOf(medicine[1], medicine[3], medicine[4], medicine[5], medicine[6]))
        at("2026-07-06T10:00")
        assertRule("BR-197", clerk.refused("submitClaimFile", "id" to check.fileId(), select = CLAIM_FILE))
    }

    @Test
    fun `UC-069 医療機関番号が 10 桁の数字でなければ、作成を始めない`(): Unit = with(ClaimScene(this)) {
        rename("架空病院", "991")
        assertContains(clerk.refused("startClaimFile", "claimMonth" to "2026-07", "payer" to "社会保険", "purpose" to "請求用", select = CLAIM_FILE).reasons.single(), "10 桁")
    }

    @Test
    fun `NFR-011 UC-069 ほかの医療機関の請求ファイルは見えず、ダウンロードも提出もできない`(): Unit = with(ClaimScene(this)) {
        settled()
        val file = make()
        val stranger = clinic("架空の別の病院").admin
        assertTrue(stranger.query("claimFiles", "claimMonth" to "2026-07", select = CLAIM_FILE).rows.none())
        assertEquals(setOf("NOT_FOUND"), listOf(stranger.refusedQuery("claimFile", "id" to file.fileId(), select = CLAIM_FILE), stranger.refused("submitClaimFile", "id" to file.fileId(), select = CLAIM_FILE)).map { it.code }.toSet())
        assertEquals(404, stranger.download(file["file"].text("storageKey")!!).first)
        assertEquals(1, clerk.query("claimFiles", "claimMonth" to "2026-07", select = CLAIM_FILE).rows.count())
    }

    @Test
    fun `UC-069 A3 C-003 シミュレーターで請求ファイルを差し戻し、今の状態を読める`(): Unit = with(ClaimScene(this)) {
        val shown = "isQualificationSystemAvailable isPrescriptionServiceAvailable isPaymentMachineAvailable claimRejection"
        fun status(user: User = clerk) = user.query("simulatorStatus", select = shown).let { view -> shown.split(" ").map(view::text) }
        val normal = listOf<String?>("true", "true", "true", null)
        val other = clinic("別の架空病院").admin
        assertEquals(normal, status())
        for (system in listOf("setSimulatedQualificationSystem", "setSimulatedPaymentMachine")) clerk.mutate(system, "isAvailable" to false)
        clerk.refused("setSimulatedClaimRejection", "reason" to " ", select = shown)
        clerk.mutate("setSimulatedClaimRejection", "reason" to "架空の差戻しの理由", select = shown)
        assertEquals(listOf<String?>("false", "true", "false", "架空の差戻しの理由"), status())
        assertEquals(normal, status(other), "ほかの医療機関には影響しない")

        settled()
        val returned = accepted()
        assertEquals("差戻し" to "架空の差戻しの理由", returned.status() to returned["file"].text("resultMessage"))
        clerk.mutate("setSimulatedClaimRejection", select = shown)
        assertEquals("受理", accepted().status())
    }
}
