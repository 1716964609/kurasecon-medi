package com.sunlightjetrans.kurasecon.medi

import com.sunlightjetrans.kurasecon.medi.billing.LongListedMedicineTable
import com.sunlightjetrans.kurasecon.medi.common.FileStorage
import com.sunlightjetrans.kurasecon.medi.common.JST
import com.sunlightjetrans.kurasecon.medi.demo.DemoData
import com.sunlightjetrans.kurasecon.medi.demo.DemoMasters
import com.sunlightjetrans.kurasecon.medi.demo.DemoPrices
import com.sunlightjetrans.kurasecon.medi.demo.DemoScore
import com.sunlightjetrans.kurasecon.medi.demo.Transport
import com.sunlightjetrans.kurasecon.medi.karte.SimulatedIdentityProvider
import com.sunlightjetrans.kurasecon.medi.order.EquipmentMasterTable
import com.sunlightjetrans.kurasecon.medi.order.MedicineMasterTable
import java.time.OffsetDateTime
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction

/** 画面を試すための架空のデータ（loadDemoData）を、テストのデータベースに入れて確かめる */
class DemoDataTest : KuraseconTest() {
    /** 見本の点数表は 2026-06-01 から使えるので、2 か月前の外来も作れる日にする */
    @BeforeTest
    fun setClock() = at("${TODAY}T09:00")

    private fun demo() = DemoData(Transport(TestApp::sendWith), TestApp.koin.get<SimulatedIdentityProvider>(), TestApp.SETUP_KEY, PASSWORD, TestApp.koin.get<FileStorage>(), includesShowcase = false, ::drainQueue)

    override val keptSample = SAMPLE

    /** TODAY の 9 時に入れたデータ */
    private fun loaded() = sample(SAMPLE) { demo().also { assertTrue(it.load()) } }

    private fun DemoData.user(email: String): User {
        val key = accounts.single { it.email == email }.otpKey
        val login = guest.mutate("login", "email" to email, "password" to PASSWORD, "otp" to SimulatedIdentityProvider.currentOtp(key), select = "medicalInstitutions { id }")
        return User(0, email, login["medicalInstitutions"][0].recordId, PASSWORD, key)
    }

    @Test
    fun `UC-003 架空のデータを入れると、すべての職員がすぐにログインでき、二つの医療機関に所属する医師は選べる`() {
        val demo = loaded()
        assertEquals(setOf("架空みなと病院", "架空やまのて病院"), demo.accounts.map { it.institution }.toSet())
        for (account in demo.accounts) demo.user(account.email).query("home", select = "staff { id }")
        val key = demo.accounts.single { it.email == "doctor1@minato.example" }.otpKey
        val login = guest.mutate("login", "email" to "doctor1@minato.example", "password" to PASSWORD, "otp" to SimulatedIdentityProvider.currentOtp(key), select = "medicalInstitutions { name }")
        assertEquals(setOf<String?>("架空みなと病院", "架空やまのて病院"), login["medicalInstitutions"].texts("name").toSet())
    }

    @Test
    fun `UC-014 UC-020 UC-025 どちらの医療機関にも、病棟、患者、受付、入院、すべての種類のオーダーがある`() {
        val demo = loaded()
        // DPC を試すほうの医療機関には、DPC の病棟と、そこに入院中の患者が一人ずつ多い。回復期リハと療養の病棟には、患者がいない
        for ((domain, visits, rooms) in listOf(Triple("minato.example", 6 to 4, listOf(2, 4, 2, 2, 1)), Triple("yamanote.example", 4 to 3, listOf(2, 4)))) {
            val clerk = demo.user("clerk@$domain")
            val wards = clerk.query("hospitalSettings", select = "wards { rooms { name } }")["wards"].rows
            assertEquals(rooms, wards.map { it["rooms"].size() })
            val sessions = clerk.query("sessions", "on" to TODAY, select = "session { id }").rows.map { it["session"].recordId }
            val stays = clerk.query("inpatients", select = "hospitalization { id }").rows.map { it["hospitalization"].recordId }
            assertEquals(visits, sessions.size to stays.size)
            assertEquals(1, clerk.query("plannedHospitalizations", "status" to "入院予定", select = "hospitalization { id }").size())
            val orders = sessions.flatMap { clerk.query("orders", "sessionId" to it, select = "order { kind status }").rows } + stays.flatMap { clerk.query("orders", "hospitalizationId" to it, select = "order { kind status }").rows }
            assertEquals(setOf<String?>("処方", "注射", "検体検査", "生体検査", "照射", "リハビリ", "食事", "輸血", "会計依頼"), orders.map { it["order"].text("kind") }.toSet())
            assertTrue(orders.map { it["order"].text("status") }.containsAll(listOf("未受諾", "有効")), "受諾を試せるように、未受諾のものも残す")
        }
    }

    @Test
    fun `UC-009 UC-016 見本を作り直す前の夜中でも、受付が並ぶ`() {
        startEmpty()
        val demo = demo()
        demo.load()
        at("2026-12-16T01:00")
        for ((domain, times) in listOf("minato.example" to listOf("09:00", "10:30", "13:00", "14:30", "16:00", "17:00"), "yamanote.example" to listOf("09:00", "10:30", "13:00", "14:30"))) {
            val rows = demo.user("clerk@$domain").query("sessions", "on" to "2026-12-16", select = "session { scheduledAt status } visitPurpose { name }").rows
            assertEquals(times, rows.map { it["session"].text("scheduledAt")!!.substring(11, 16) })
            assertEquals(setOf<Pair<String?, String?>>("受付" to "再診"), rows.map { it["session"].text("status") to it["visitPurpose"].text("name") }.toSet())
        }
    }

    @Test
    fun `UC-009 UC-058 院外処方を出した受診に、処方箋料が付く`() {
        val demo = loaded()
        val clerk = demo.user("clerk@minato.example")
        fun points(search: String, date: String): List<Int> {
            val patient = clerk.query("patients", "search" to search, select = "patient { id }").rows.single()["patient"].recordId
            val visits = clerk.query("patientSessions", "patientId" to patient, select = "sessions { session { id scheduledAt } }")["sessions"].rows.map { it["session"] }
            return visits.filter { it.text("scheduledAt")!!.startsWith(date) }.map { clerk.query("previewCostEstimate", "sessionId" to it.recordId, select = "points").text("points")!!.toBigDecimal().toInt() }
        }
        assertEquals(listOf(listOf(731), listOf(385), listOf(196)), listOf(points("00005", TODAY), points("00011", "2026-10-15"), points("00011", "2026-11-15")))
        // 初診 325、創傷処置 52、胸の撮影 85 + 68 + 57
        assertEquals(listOf(587), points("00006", TODAY), "院外処方のない受診は変わらない")
    }

    @Test
    fun `UC-027 UC-047 1 か月前と 2 か月前の外来に、診療録と処方がある患者が一人いる`() {
        val demo = loaded()
        val clerk = demo.user("clerk@minato.example")
        val patient = clerk.query("patients", "search" to "架空 再来", select = "patient { id }").rows.single()["patient"].recordId
        val visits = clerk.query("patientSessions", "patientId" to patient, select = "sessions { session { scheduledAt status } hasRecord }")["sessions"].rows
        assertEquals(listOf("2026-11-15", "2026-10-15"), visits.map { it["session"].text("scheduledAt")!!.take(10) })
        assertEquals(setOf("true" to "会計待"), visits.map { it.text("hasRecord")!! to it["session"].text("status")!! }.toSet())
        val orders = clerk.query("patientOrders", "patientId" to patient, select = "activeOrders { order { id } } endedOrders { order { kind startDate status } }")
        assertEquals(0, orders["activeOrders"].size())
        assertEquals(listOf<String?>("2026-11-15", "2026-10-15"), orders["endedOrders"].rows.map { it["order"].text("startDate") })
        assertEquals(setOf<String?>("処方"), orders["endedOrders"].rows.map { it["order"].text("kind") }.toSet())
    }

    @Test
    fun `UC-010 UC-011 UC-012 UC-056 どちらの医療機関にも、院内マスターとセットが一通りある`() {
        val demo = loaded()
        // 自賠責の計算基準を試すほうの医療機関には、自賠責の文書料が三つある
        for ((domain, services) in listOf("minato.example" to 5, "yamanote.example" to 2)) {
            val admin = demo.user("admin@$domain")
            fun count(query: String, select: String = "id") = admin.query(query, select = select).size()
            assertEquals(
                listOf(2, services, 2, 2, 3, 1),
                listOf(count("paymentMethods"), count("nonInsuredServices"), count("recordTemplates"), count("nursingProblems"), count("patientFileFolders"), count("labTestGroups", "group { id }")),
            )
            assertEquals(3, count("orderSetFolders"))
            val sets = admin.query("orderSets", select = "orderSet { id kind } items { displayName }").rows
            assertEquals(setOf<String?>("外来診療録", "入院オーダー", "会計", "会計依頼"), sets.map { it["orderSet"].text("kind") }.toSet())
            for (set in sets) assertEquals(0, admin.query("expandOrderSet", "orderSetId" to set["orderSet"].recordId, select = "items { unusableCodes }")["items"].rows.sumOf { it["unusableCodes"].size() })
            val statuses = admin.query("facilityCriteriaStatus", "yearMonth" to "2026-11", select = "standard { name } criteria { criterion { name } }").rows
            assertEquals(mapOf<String?, Int>("一般病棟入院基本料（急性期一般入院料６）" to 1, "架空の連携加算" to 1), statuses.associate { it["standard"].text("name") to it["criteria"].size() }.filterValues { it > 0 }, "条件を登録したもののほかは、届出だけ")
        }
    }

    @Test
    fun `UC-004 UC-006 UC-010 薬価基準と材料価格基準の全件、選定療養の対象、採用薬の見本が入る`() {
        val demo = loaded()
        val counts = transaction { listOf(MedicineMasterTable, EquipmentMasterTable, LongListedMedicineTable).map { it.selectAll().count().toInt() } }
        // 件数は、厚生労働省の一覧にあるもの。17 は、ほかに残した架空の薬
        if (DemoPrices.isLocal) println("手元の国のマスターで作ったので、件数の確認を飛ばしました") else assertEquals(listOf(12_590 + 17, 1_055, 776), counts)
        for (domain in listOf("minato.example", "yamanote.example")) {
            val medicines = demo.user("clerk@$domain").query("facilityMedicines", select = "facilityMedicine { name } medicine { dosageForm listCode }").rows
            val real = medicines.filter { it["medicine"].text("listCode") != null }
            assertEquals(mapOf<String?, Int>("内用" to 200, "外用" to 50, "注射" to 50), real.groupingBy { it["medicine"].text("dosageForm") }.eachCount())
            assertTrue(medicines.any { it["facilityMedicine"].text("name") == "架空の降圧錠" })
        }
    }

    @Test
    fun `UC-010 UC-034 よく使われる薬を、成分の名前で、診察の画面から探せる`() {
        val doctor = loaded().user("doctor1@minato.example")
        val common = listOf("アムロジピン", "ロキソプロフェン", "アセトアミノフェン", "メトホルミン", "ランソプラゾール", "フロセミド", "酸化マグネシウム", "レバミピド", "ワルファリン").associateWith { "内用" } + ("セフトリアキソン" to "注射")
        // 見本には、成分が一つだけの薬が要る。配合剤は数えない
        val missing = common.filter { (ingredient, form) ->
            doctor.query("searchMedicines", "keyword" to ingredient, select = "facilityMedicine { searchKeyword } medicine { dosageForm }").rows
                .none { it["medicine"].text("dosageForm") == form && it["facilityMedicine"].text("searchKeyword").let { found -> found != null && found.startsWith(ingredient) && "・" !in found } }
        }
        assertEquals(emptyMap(), missing)
    }

    @Test
    fun `UC-010 UC-034 用法は、内用、頓用、外用の順に選べる`() {
        val usages = loaded().user("doctor1@minato.example").query("dosageUsages", select = "name isAsNeeded").rows
        assertEquals(
            listOf<String?>(
                "1 日 1 回朝食後", "1 日 1 回夕食後", "1 日 1 回就寝前", "1 日 2 回朝夕食後", "1 日 3 回毎食後", "1 日 3 回毎食前", "1 日 3 回毎食間",
                "痛いとき", "発熱時", "眠れないとき", "便秘時", "吐き気のとき",
                "1 日 1 回貼付", "1 日 2 回塗布", "1 日 3 回塗布", "1 日 4 回点眼", "1 日 4 回うがい",
            ),
            usages.map { it.text("name") },
        )
        assertEquals(listOf<String?>("痛いとき", "発熱時", "眠れないとき", "便秘時", "吐き気のとき"), usages.filter { it["isAsNeeded"].asBoolean() }.map { it.text("name") })
    }

    @Test
    fun `UC-045 見本のセットを、今日の外来で使える`() {
        val demo = loaded()
        val doctor = demo.user("doctor1@minato.example")
        val set = doctor.query("orderSets", "kind" to "外来診療録", select = "orderSet { id } items { itemKind content }")[0]
        val session = doctor.query("sessions", "on" to TODAY, select = "session { id } doctor { id }").rows.last { it["doctor"].recordId == doctor.query("home", select = "staff { id }")["staff"].recordId }["session"].recordId
        doctor.mutate("openOutpatientRecord", "sessionId" to session, select = "isEditable")
        val items = set["items"].rows.map { mapOf("itemKind" to it.text("itemKind"), "content" to it.text("content")) }
        val applied = doctor.mutate("applyOrderSet", "orderSetId" to set["orderSet"].recordId, "header" to mapOf("sessionId" to session), "items" to items, select = "records { id } diseases { disease { id } } orders { order { kind } }")
        assertEquals(listOf(1, 1, 1), listOf("records", "diseases", "orders").map { applied[it].size() })
    }

    @Test
    fun `UC-069 見本の医療機関番号は 10 桁で、請求ファイルの作成を始められる`() {
        val demo = loaded()
        for (domain in listOf("minato.example", "yamanote.example")) {
            val clerk = demo.user("clerk@$domain")
            val file = clerk.mutate("startClaimFile", "claimMonth" to "2026-12", "payer" to "社会保険", "purpose" to "点検用", select = "file { status }")["file"]
            assertEquals("作成中", file.text("status"))
        }
    }

    @Test
    fun `UC-068 UC-023 選択式コメントを探せ、入院中の患者の病床の位置が分かる`() {
        val demo = loaded()
        val clerk = demo.user("clerk@minato.example")
        val comments = clerk.query("searchComments", "keyword" to "架空の", select = "text needsValue").rows
        assertEquals(listOf(false, false, true), comments.map { it["needsValue"].asBoolean() }.sorted())
        val locations = clerk.query("inpatients", select = "location { bedPosition }").rows.map { it["location"].text("bedPosition") }
        assertEquals(4, locations.filterNotNull().size)
    }

    @Test
    fun `UC-076 A1 検査会社の CSV を、検査コードで取り込める`() {
        val demo = loaded()
        for (domain in listOf("minato.example", "yamanote.example")) {
            val technician = demo.user("laboratory@$domain")
            val order = technician.query("sessions", "on" to TODAY, select = "session { id }").rows
                .flatMap { technician.query("orders", "sessionId" to it["session"].recordId, "kind" to "検体検査", select = "order { id status }").rows }.map { it["order"] }.single { it.text("status") == "有効" }.recordId
            val csv = "オーダー番号,検査コード,値,コメント\n$order,K001,12000,\n$order,K002,0.10,"
            val result = technician.mutate("importLabTestResults", "csv" to csv, select = "accepted { labTestName abnormalFlag } rejected { reasons }")
            assertEquals(0, result["rejected"].size())
            assertEquals(listOf("架空の白血球数" to "H", "架空の炎症反応" to null), result["accepted"].rows.map { it.text("labTestName") to it.text("abnormalFlag") })
        }
    }

    @Test
    fun `UC-080 から UC-089 交通事故の画面を試せる七つの事故がある`() {
        val demo = loaded()
        val clerk = demo.user("clerk@minato.example")
        val rows = clerk.query("trafficAccidentList", select = "accidents { patient { id name } accident { id status } route { route { method illnessReportStatus } } tasks { kind days } }")["accidents"].rows.associateBy { it["patient"].text("name")!! }
        assertEquals(
            mapOf<String, String?>("架空　追突" to "一括対応", "架空　確認中" to "確認中", "架空　切替" to "健康保険", "架空　窓口" to "窓口で全額", "架空　通勤" to "労災", "架空　固定" to "一括対応", "架空　患者2" to "一括対応"),
            rows.mapValues { it.value["route"]["route"].text("method") },
        )
        fun tasks(name: String) = rows.getValue(name)["tasks"].rows.associate { it.text("kind") to it.text("days") }
        fun months(name: String) = clerk.query("accidentMonths", "accidentId" to rows.getValue(name)["accident"].recordId, select = "treatmentMonth scope route { method } missing { kind } statement { id status } collection { remainingAmount paidAmount }").rows.toList()
        assertEquals(listOf<String?>("診断書がない"), months("架空　追突").single()["missing"].rows.map { it.text("kind") }.toList())
        assertTrue(tasks("架空　確認中").getValue("支払方法が未定")!!.toInt() > 31)
        assertTrue("傷病届が未提出" in tasks("架空　切替"))
        val claimed = months("架空　切替").single { it["statement"].isObject }
        assertEquals("一部入金", claimed["statement"].text("status"))
        assertTrue(listOf("remainingAmount", "paidAmount").all { claimed["collection"].text(it)!!.toBigDecimal().signum() > 0 })
        assertTrue("書類が未交付" in tasks("架空　窓口"))
        assertEquals("確定", months("架空　窓口").single()["statement"].text("status"))
        val lines = clerk.query("accidentStatement", "id" to months("架空　窓口").single()["statement"].recordId, select = "lines { name amount }")["lines"].rows.associate { it.text("name") to it.text("amount")?.toBigDecimal()?.toInt() }
        assertEquals(listOf<Int?>(3850, 1430), listOf("初診料（労災・自賠責）", "再診料（労災・自賠責）").map { lines[it] })
        assertEquals("症状固定", rows.getValue("架空　固定")["accident"].text("status"))
        val residual = clerk.query("patientTrafficAccidents", "patientId" to rows.getValue("架空　固定")["patient"].recordId, select = "residualCertificates { certificate { status } }").rows.single()["residualCertificates"]
        assertEquals(listOf<String?>("下書き"), residual.rows.map { it["certificate"].text("status") }.toList())
        assertEquals(listOf<String?>("入院"), months("架空　患者2").map { it.text("scope") })
        assertEquals(3, clerk.query("autoInsurers", select = "id").size())
        assertEquals(15, clerk.query("accidentFeeItems", select = "id").size())
    }

    @Test
    fun `UC-008 UC-063 UC-064 DPC の対象病棟に 6 日前から入院中の患者がいて、分類が決まり、昨日までの費用がある`() {
        val demo = loaded()
        val (doctor, clerk) = listOf("doctor2", "clerk").map { demo.user("$it@minato.example") }
        val stay = clerk.query("inpatients", select = "hospitalization { id admittedOn } patient { name } ward { name isDpc }").rows.single { it["ward"]["isDpc"].asBoolean() }
        assertEquals("架空　包括" to "2026-12-09", stay["patient"].text("name") to stay["hospitalization"].text("admittedOn"))
        val id = stay["hospitalization"].recordId
        fun coding() = doctor.query("dpcCoding", "hospitalizationId" to id, select = "coding { status } classification { code } candidates { classification { code } } obstacles doubts stage { dayNumber period } diseases { disease { dpcRole } }")
        val decided = coding()
        assertEquals("暫定" to "160800xx99xxx0", decided["coding"].text("status") to decided["classification"].text("code"))
        assertEquals(listOf(0, 0), listOf("obstacles", "doubts").map { decided[it].size() })
        assertEquals("7" to "Ⅱ", decided["stage"].text("dayNumber") to decided["stage"].text("period"))
        val month = clerk.query("costCalendars", "hospitalizationId" to id, select = "id").rows.single().recordId
        val calendar = clerk.query("costCalendar", "id" to month, select = "missingDates dpcPoints problems { severity message } rows { days { date } }")
        val dates = calendar["rows"].rows.flatMap { it["days"].rows }.map { it.text("date")!! }.toSet()
        assertEquals((9..14).map { "2026-12-%02d".format(it) }.toSet(), dates)
        assertEquals(emptyList(), calendar["problems"].rows.filter { it.text("severity")!!.startsWith("赤") }.map { it.text("message") }.toList())
        assertTrue(calendar["dpcPoints"].asInt() > 0)
        // 手術を足すと、手術ごとに決まる分類が候補になる
        fun candidateAfter(code: String): String? {
            doctor.mutate("requestAccounting", "header" to mapOf("hospitalizationId" to id, "acceptsWarnings" to true), "input" to mapOf("items" to listOf(mapOf("procedureCode" to code))), select = "order { id }")
            return coding()["candidates"].rows.single()["classification"].text("code")
        }
        // 骨折観血的手術（大腿骨）と、インプラント周囲骨折に対する骨折観血的整復固定術（大腿骨）
        assertEquals(listOf<String?>("160800xx02xxxx", "160800xx01xxxx"), listOf("K046/3", "K046-2/3").map { candidateAfter(DemoScore.code(it)) })
    }

    @Test
    fun `UC-064 BR-068 回復期リハ病棟と療養病棟に 10 日前から入院させると、病棟の種類と医療区分に合う入院料が毎日付く`() {
        val demo = loaded()
        val (doctor, clerk) = listOf("doctor1", "clerk").map { demo.user("$it@minato.example") }
        val wards = clerk.query("hospitalSettings", select = "wards { ward { id name wardType } rooms { id name bedCount roomCharge } }")["wards"].rows.associateBy { it["ward"].text("name") }
        assertEquals(listOf("回復期リハ", "療養"), listOf("6 階回復期リハ病棟", "7 階療養病棟").map { wards.getValue(it)["ward"].text("wardType") })
        assertEquals(listOf<Pair<Int, Int?>>(4 to null, 1 to 4000), wards.getValue("7 階療養病棟")["rooms"].rows.map { it["bedCount"].asInt() to it.text("roomCharge")?.toBigDecimal()?.toInt()?.takeIf { charge -> charge > 0 } }.toList())
        val department = clerk.query("departments", select = "id").rows.first().recordId
        val doctorId = doctor.query("home", select = "staff { id }")["staff"].recordId
        var number = 900

        fun admit(ward: String, bed: Int): Long {
            val input = mapOf("patientNumber" to "%05d".format(++number), "name" to "架空 入院$number", "kana" to "カクウ ニュウイン", "birthDate" to "1950-01-01", "sex" to "女")
            val patient = clerk.mutate("registerPatient", "input" to input, select = "patient { id }")["patient"].recordId
            val place = mapOf("admittedOn" to "2026-12-05", "wardId" to wards.getValue(ward)["ward"].recordId, "roomId" to wards.getValue(ward)["rooms"][0].recordId, "bedPosition" to bed, "departmentId" to department, "doctorId" to doctorId)
            val stay = clerk.mutate("planHospitalization", "patientId" to patient, "input" to place, select = "hospitalization { id }")["hospitalization"].recordId
            clerk.mutate("completeAdmission", "id" to stay, "admittedAt" to "2026-12-05T10:00:00+09:00", select = "hospitalization { id }")
            return stay
        }

        /** 入院料の名前から日付へと、問題の報告 */
        fun calendar(stay: Long): Pair<Map<String, List<String>>, List<String>> {
            drainQueue()
            clerk.mutate("importInpatientCosts", "hospitalizationId" to stay, "from" to "2026-12-05", "to" to "2026-12-14", select = "id")
            drainQueue()
            val id = clerk.query("costCalendars", "hospitalizationId" to stay, select = "id").rows.single().recordId
            val view = clerk.query("costCalendar", "id" to id, select = "problems { message } rows { unit { categoryCode } items { name } days { date } }")
            val fees = view["rows"].rows.filter { it["unit"].text("categoryCode")!!.startsWith("9") }.flatMap { row -> row["items"].rows.flatMap { item -> row["days"].rows.map { item.text("name")!! to it.text("date")!! } } }
            return fees.groupBy({ it.first }, { it.second }).mapValues { it.value.sorted() } to view["problems"].rows.map { it.text("message")!! }.toList()
        }

        val days = (5..14).map { "2026-12-%02d".format(it) }
        fun name(key: String) = DemoScore.code(key).let { code -> DemoScore.procedures.first { it["code"] == code }["name"] as String }
        val (rehabilitation, others) = calendar(admit("6 階回復期リハ病棟", 1)).first.entries.partition { it.key == name("A308/5") }
        assertEquals(listOf(days), rehabilitation.map { it.value })
        // 告示 Ａ３０８ 注３ で、回復期リハビリテーション病棟でも算定できる加算。診療録管理体制加算と療養環境加算は付かない
        assertEquals(mapOf(name("A218/1") to days) + listOf("A234/2", "A234-2/3", "A234-3", "A245/2ロ").associate { name(it) to days.take(1) }, others.associate { it.key to it.value })

        // 療養病棟。65 歳以上なので、生活療養を受ける場合の点数になる。医療区分は、疾患・状態と処置等の二つで見る
        val category = clerk.query("measurementCategories", select = "category { id name } items { item { id name } }").rows.first { it["category"].text("name") == "ADL と医療区分" }
        val items = category["items"].rows.associate { it["item"].text("name")!! to it["item"].recordId }
        fun evaluate(stay: Long, vararg grades: Pair<String, Int>) {
            val patient = clerk.query("hospitalization", "id" to stay, select = "patient { id }")["patient"].recordId
            doctor.mutate(
                "saveMeasurement", "patientId" to patient,
                "input" to mapOf("measurementCategoryId" to category["category"].recordId, "values" to grades.map { (name, grade) -> mapOf("measurementItemId" to items.getValue(name), "value" to "$grade") }, "recordedAt" to "2026-12-05T11:00:00+09:00"),
                select = "recordedBy",
            )
        }
        val first = admit("7 階療養病棟", 1)
        val (none, problems) = calendar(first)
        assertEquals(emptyMap(), none, "入院料が決まるまでは、加算も付けない")
        assertTrue(problems.any { "医療区分とADL 区分の評価がないので、入院料を決められません（BR-068）" in it }, "$problems")
        // 全体が 1 なら、二つとも 1 に決まる
        evaluate(first, "医療区分" to 1, "ADL 区分" to 2)
        assertEquals(days, calendar(first).first[name("A101/2ノ/生活療養を受ける場合")])
        val second = admit("7 階療養病棟", 2)
        evaluate(second, "医療区分" to 3, "ADL 区分" to 2)
        val undecided = calendar(second)
        assertEquals(emptyMap(), undecided.first)
        assertTrue(undecided.second.any { "二つとも記録してください（BR-522）" in it }, "${undecided.second}")
        val third = admit("7 階療養病棟", 3)
        evaluate(third, "医療区分（疾患・状態）" to 2, "医療区分（処置等）" to 1, "ADL 区分" to 3)
        assertEquals(days, calendar(third).first[name("A101/2タ/生活療養を受ける場合")])
    }

    @Test
    fun `UC-090 確認の例 1、4、5、7 の手がかりが、使い始めた医療機関の今日の診察だけに出る`() {
        val demo = loaded()
        fun hintsOf(domain: String): List<Pair<String, String>> {
            val doctor = demo.user("doctor2@$domain")
            return doctor.query("sessions", "on" to TODAY, select = "session { id }").rows.map { it["session"].recordId }
                .flatMap { doctor.query("calculationHints", "sessionId" to it, select = "hint { kind message status } patient { id }").rows }
                .map { it["hint"] }.onEach { assertEquals("表示中", it.text("status")) }.map { it.text("kind")!! to it.text("message")!! }
        }
        assertEquals(
            setOf(
                "記録の不足" to "検査の結果と治療計画の要点が、診療録に見つかりません",
                "請求できないおそれ" to "月 1 回までです。今月は算定済みです",
                "算定漏れのおそれ" to "療養計画書の記載がありますが、生活習慣病管理料（Ⅱ）が入っていません",
                "請求できないおそれ" to "この検査に対応する傷病名が登録されていません。診断したものがあれば登録してください",
            ),
            hintsOf("minato.example").also { assertEquals(4, it.size) }.toSet(),
        )
        assertEquals(emptyList(), hintsOf("yamanote.example"))
        val started = listOf("minato.example", "yamanote.example").map { demo.user("admin@$it").query("hospitalSettings", select = "medicalInstitution { hintStartedOn }")["medicalInstitution"].text("hintStartedOn") }
        assertEquals(listOf("2026-12-01", null), started)
    }

    @Test
    fun `UC-090 月の初日に入れても、今月 2 回目の検査の手がかりが出る`() {
        at("2026-12-01T09:00")
        startEmpty()
        val demo = demo()
        demo.load()
        val doctor = demo.user("doctor2@minato.example")
        val messages = doctor.query("sessions", "on" to "2026-12-01", select = "session { id }").rows
            .flatMap { doctor.query("calculationHints", "sessionId" to it["session"].recordId, select = "hint { message }").rows }.map { it["hint"].text("message") }
        assertEquals(1, messages.count { it == "月 1 回までです。今月は算定済みです" })
        assertEquals(4, messages.size)
    }

    @Test
    fun `UC-025 今日の受付の時刻は、朝から夕方までに散らばっている`() {
        val demo = loaded()
        val times = demo.user("clerk@minato.example").query("sessions", "on" to TODAY, select = "session { scheduledAt }").rows.map { OffsetDateTime.parse(it["session"].text("scheduledAt")!!).atZoneSameInstant(JST).toLocalTime().toString() }
        assertEquals(listOf("09:00", "10:30", "13:00", "14:30", "16:00", "17:00"), times.sorted())
    }

    @Test
    fun `UC-099 から UC-104 患者 8 で、説明、海外の薬、費用の見込みを、何も登録せずに試せる`() {
        val demo = loaded()
        val (doctor, clerk) = listOf("doctor2", "clerk").map { demo.user("$it@minato.example") }
        val row = clerk.query("sessions", "on" to TODAY, select = "session { id } patient { id name }").rows.single { it["patient"].text("name") == "架空　患者8" }
        val (session, patient) = row["session"].recordId to row["patient"].recordId
        val language = clerk.query("patientLanguage", "patientId" to patient, select = "spokenLanguage needsInterpreter names { kind name }")
        assertEquals("中国語（簡体）" to true, language.text("spokenLanguage") to language["needsInterpreter"].asBoolean())
        assertEquals(listOf<String?>("ローマ字"), language["names"].rows.map { it.text("kind") }.toList())

        val form = doctor.query("explanationForms", select = "form { id name isImportant approvedBy registeredBy questions } texts { language content status } state problems").rows.single()
        assertEquals("架空の胃カメラの説明" to true, form["form"].text("name") to form["form"]["isImportant"].asBoolean())
        assertEquals(listOf("日本語" to 3, "英語" to 3, "中国語（簡体）" to 3), form["texts"].rows.map { it.text("language")!! to it.text("content")!!.split("\n\n").size }.toList())
        assertEquals(listOf(2, 0), listOf(form["form"].text("questions")!!.lines().size, form["problems"].size()))
        val start = mapOf(
            "patientId" to patient, "sessionId" to session, "explanationFormId" to form["form"].recordId, "language" to "中国語（簡体）",
            "listener" to "本人", "interpretation" to "医療通訳（電話）", "interpreterName" to "架空の通訳", "isLateEntry" to false,
        )
        assertTrue(doctor.mutate("startExplanation", "input" to start, select = "record { id }")["record"].recordId > 0)

        val medicine = clerk.query("patientForeignMedicines", "patientId" to patient, select = "record { status } matches { facilityMedicineName }").rows.single()
        assertEquals("確認済", medicine["record"].text("status"))
        assertEquals(listOf<String?>("架空の解熱鎮痛錠"), medicine["matches"].rows.map { it.text("facilityMedicineName") }.toList())
        assertEquals(1, clerk.query("selfPayStandards", select = "id").size())
        assertEquals(0, demo.user("clerk@yamanote.example").query("selfPayStandards", select = "id").size())
    }

    @Test
    fun `UC-005 UC-009 UC-093 「準備中」の次の版で、ルールを直し、照合して確定でき、施行日の前の計算は変わらない`() {
        val demo = loaded()
        val (admin, doctor, clerk) = listOf("admin", "doctor2", "clerk").map { demo.user("$it@minato.example") }
        val (current, next) = admin.query("scoreTableRevisions", select = "id name effectiveFrom status").rows.toList()
        assertEquals(listOf<String?>("見本の点数表（令和8年6月）", "確定"), listOf("name", "status").map(current::text))
        assertEquals(listOf<String?>("架空の点数表（次の版）", "2027-04-01", "準備中"), listOf("name", "effectiveFrom", "status").map(next::text))

        // 前の版のルールと、必要な記載が、すべて写してある
        fun rules(revision: Long) = admin.query("calculationRules", "scoreTableRevisionId" to revision, select = "id ruleType requirement").rows.toList()
        assertEquals(rules(current.recordId).map { it.text("ruleType") to it.text("requirement") }, rules(next.recordId).map { it.text("ruleType") to it.text("requirement") })
        fun costRules(revision: Long) = admin.query("orderCostRules", "scoreTableRevisionId" to revision, select = "id").size()
        assertEquals(costRules(current.recordId), costRules(next.recordId))
        fun requirements(revision: Long) = admin.query("recordRequirements", "scoreTableRevisionId" to revision, select = "name keywords").rows.map { it.text("name") to it.text("keywords") }.toSet()
        assertEquals(3, requirements(next.recordId).size)
        assertEquals(requirements(current.recordId), requirements(next.recordId))

        val sessions = clerk.query("sessions", "on" to TODAY, select = "session { id }").rows.map { it["session"].recordId }
        val stay = clerk.query("inpatients", select = "hospitalization { id } ward { isDpc }").rows.single { it["ward"]["isDpc"].asBoolean() }["hospitalization"].recordId

        fun receipts() = listOf("2026-10", "2026-11", "2026-12", "2027-01").flatMap { month ->
            clerk.mutate("openReceipts", "claimMonth" to month, select = "receipts { receipt { patientId treatmentMonth totalPoints actualDays status } problems { message } }")["receipts"].rows.toList()
        }
        assertTrue(receipts().isNotEmpty(), "比べるレセプトがある")

        /** 今日の会計の試算、手がかり、レセプト、昨日までの入院の費用を取り込み直した結果、今日のルール */
        fun results(): List<String> {
            clerk.mutate("importInpatientCosts", "hospitalizationId" to stay, "from" to "2026-12-09", "to" to "2026-12-14", select = "id")
            drainQueue()
            val calendar = clerk.query("costCalendars", "hospitalizationId" to stay, select = "id").rows.single().recordId
            return sessions.map { clerk.query("previewCostEstimate", "sessionId" to it, select = "calculatedAmount points contents problems").toString() } +
                sessions.map { doctor.query("calculationHints", "sessionId" to it, select = "hint { kind message status }").toString() } +
                clerk.query("costCalendar", "id" to calendar, select = "totalPoints dpcPoints mealAmount patientAmount problems { message }").toString() +
                receipts().map { it.toString() } +
                clerk.query("procedureOn", "code" to DemoMasters.FIRST_VISIT, "date" to TODAY, select = "points").toString() +
                clerk.query("applicableRules", "procedureCode" to DemoMasters.FIRST_VISIT, "serviceDate" to TODAY, select = "id").toString()
        }
        val before = results()
        assertEquals("291", clerk.query("procedureOn", "code" to DemoMasters.FIRST_VISIT, "date" to "2027-04-01", select = "points").text("points")?.toBigDecimal()?.toInt().toString(), "準備中の内容は、施行日を過ぎても使わない")

        val rule = rules(next.recordId).first { it.text("requirement") == "病名=架空の心不全" }.recordId
        assertTrue(admin.mutate("deleteCalculationRule", "ruleId" to rule).asBoolean())
        val example = mapOf("source" to "架空の計算例", "kind" to "診療行為の点数", "procedureCodes" to listOf(DemoMasters.FIRST_VISIT), "expected" to listOf(mapOf("item" to "点数", "amount" to "310")))
        val verified = admin.query("verifyRevision", "revisionId" to next.recordId, "examples" to listOf(example), select = "examples differences { item }")
        assertEquals(listOf(1, 0), listOf(verified["examples"].asInt(), verified["differences"].size()))
        val confirmed = admin.mutate("confirmRevision", "revisionId" to next.recordId, "examples" to listOf(example), select = "revision { status } toRecalculate { sessionAccountingId costCalendarId }")
        assertEquals("確定" to 0, confirmed["revision"].text("status") to confirmed["toRecalculate"].size())

        assertEquals(before, results())
        assertEquals(listOf(291, 310), listOf("2027-03-31", "2027-04-01").map { clerk.query("procedureOn", "code" to DemoMasters.FIRST_VISIT, "date" to it, select = "points").text("points")!!.toBigDecimal().toInt() })
    }

    @Test
    fun `すでに医療機関があるときは、何もしない`() {
        startEmpty()
        val clinic = clinic()
        val demo = demo()
        assertFalse(demo.load())
        assertEquals(emptyList(), demo.accounts)
        assertEquals(1, clinic.admin.query("staffMembers", select = "staff { id }").size())
    }

    private companion object {
        const val TODAY = "2026-12-15"
        const val SAMPLE = "demo"
    }
}
