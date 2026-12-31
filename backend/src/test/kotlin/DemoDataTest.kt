package com.sunlightjetrans.henrypoc

import com.sunlightjetrans.henrypoc.demo.DemoData
import com.sunlightjetrans.henrypoc.demo.Transport
import com.sunlightjetrans.henrypoc.karte.SimulatedIdentityProvider
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 画面を試すための架空のデータ（loadDemoData）を、テストのデータベースに入れて確かめる */
class DemoDataTest : HenryTest() {
    /** 見本の点数表は 2026-06-01 から使えるので、2 か月前の外来も作れる日にする */
    @BeforeTest
    fun setClock() = at("${TODAY}T09:00")

    private fun demo() = DemoData(Transport(TestApp::send), TestApp.koin.get<SimulatedIdentityProvider>(), TestApp.SETUP_KEY, PASSWORD, ::drainQueue)

    private fun DemoData.user(email: String): User {
        val key = accounts.single { it.email == email }.otpKey
        val login = guest.mutate("login", "email" to email, "password" to PASSWORD, "otp" to SimulatedIdentityProvider.currentOtp(key), select = "medicalInstitutions { id }")
        return User(0, email, login["medicalInstitutions"][0].recordId, PASSWORD, key)
    }

    @Test
    fun `UC-003 架空のデータを入れると、すべての職員がすぐにログインでき、二つの医療機関に所属する医師は選べる`() {
        val demo = demo()
        assertTrue(demo.load())
        assertEquals(setOf("架空みなと病院", "架空やまのて病院"), demo.accounts.map { it.institution }.toSet())
        for (account in demo.accounts) demo.user(account.email).query("home", select = "staff { id }")
        val key = demo.accounts.single { it.email == "doctor1@minato.example" }.otpKey
        val login = guest.mutate("login", "email" to "doctor1@minato.example", "password" to PASSWORD, "otp" to SimulatedIdentityProvider.currentOtp(key), select = "medicalInstitutions { name }")
        assertEquals(setOf<String?>("架空みなと病院", "架空やまのて病院"), login["medicalInstitutions"].texts("name").toSet())
    }

    @Test
    fun `UC-014 UC-020 UC-025 どちらの医療機関にも、病棟、患者、受付、入院、すべての種類のオーダーがある`() {
        val demo = demo()
        demo.load()
        for ((domain, visits) in listOf("minato.example" to 6, "yamanote.example" to 4)) {
            val clerk = demo.user("clerk@$domain")
            val wards = clerk.query("hospitalSettings", select = "wards { rooms { name } }")["wards"].rows
            assertEquals(listOf(2, 2), wards.map { it["rooms"].size() })
            val sessions = clerk.query("sessions", "on" to TODAY, select = "session { id }").rows.map { it["session"].recordId }
            val stays = clerk.query("inpatients", select = "hospitalization { id }").rows.map { it["hospitalization"].recordId }
            assertEquals(listOf(visits, 3), listOf(sessions.size, stays.size))
            assertEquals(1, clerk.query("plannedHospitalizations", "status" to "入院予定", select = "hospitalization { id }").size())
            val orders = sessions.flatMap { clerk.query("orders", "sessionId" to it, select = "order { kind status }").rows } + stays.flatMap { clerk.query("orders", "hospitalizationId" to it, select = "order { kind status }").rows }
            assertEquals(setOf<String?>("処方", "注射", "検体検査", "生体検査", "照射", "リハビリ", "食事", "輸血", "会計依頼"), orders.map { it["order"].text("kind") }.toSet())
            assertTrue(orders.map { it["order"].text("status") }.containsAll(listOf("未受諾", "有効")), "受諾を試せるように、未受諾のものも残す")
        }
    }

    @Test
    fun `UC-027 UC-047 1 か月前と 2 か月前の外来に、診療録と処方がある患者が一人いる`() {
        val demo = demo()
        demo.load()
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
        val demo = demo()
        demo.load()
        for (domain in listOf("minato.example", "yamanote.example")) {
            val admin = demo.user("admin@$domain")
            fun count(query: String, select: String = "id") = admin.query(query, select = select).size()
            assertEquals(
                listOf(2, 2, 2, 2, 3, 1),
                listOf(count("paymentMethods"), count("nonInsuredServices"), count("recordTemplates"), count("nursingProblems"), count("patientFileFolders"), count("labTestGroups", "group { id }")),
            )
            assertEquals(3, count("orderSetFolders"))
            val sets = admin.query("orderSets", select = "orderSet { id kind } items { displayName }").rows
            assertEquals(setOf<String?>("外来診療録", "入院オーダー", "会計", "会計依頼"), sets.map { it["orderSet"].text("kind") }.toSet())
            for (set in sets) assertEquals(0, admin.query("expandOrderSet", "orderSetId" to set["orderSet"].recordId, select = "items { unusableCodes }")["items"].rows.sumOf { it["unusableCodes"].size() })
            val statuses = admin.query("facilityCriteriaStatus", "yearMonth" to "2026-11", select = "standard { name } criteria { criterion { name } }").rows
            assertEquals(listOf(1, 1), statuses.map { it["criteria"].size() }, "施設基準には、条件がある")
        }
    }

    @Test
    fun `UC-045 見本のセットを、今日の外来で使える`() {
        val demo = demo()
        demo.load()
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
        val demo = demo()
        demo.load()
        for (domain in listOf("minato.example", "yamanote.example")) {
            val clerk = demo.user("clerk@$domain")
            val file = clerk.mutate("startClaimFile", "claimMonth" to "2026-12", "payer" to "社会保険", "purpose" to "点検用", select = "file { status }")["file"]
            assertEquals("作成中", file.text("status"))
        }
    }

    @Test
    fun `UC-068 UC-023 選択式コメントを探せ、入院中の患者の病床の位置が分かる`() {
        val demo = demo()
        demo.load()
        val clerk = demo.user("clerk@minato.example")
        val comments = clerk.query("searchComments", "keyword" to "架空の", select = "text needsValue").rows
        assertEquals(listOf(false, false, true), comments.map { it["needsValue"].asBoolean() }.sorted())
        val locations = clerk.query("inpatients", select = "location { bedPosition }").rows.map { it["location"].text("bedPosition") }
        assertEquals(3, locations.filterNotNull().size)
    }

    @Test
    fun `UC-076 A1 検査会社の CSV を、検査コードで取り込める`() {
        val demo = demo()
        demo.load()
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
    fun `すでに医療機関があるときは、何もしない`() {
        val clinic = clinic()
        val demo = demo()
        assertFalse(demo.load())
        assertEquals(emptyList(), demo.accounts)
        assertEquals(1, clinic.admin.query("staffMembers", select = "staff { id }").size())
    }

    private companion object {
        const val TODAY = "2026-12-15"
    }
}
