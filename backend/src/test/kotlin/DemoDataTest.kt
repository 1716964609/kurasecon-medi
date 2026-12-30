package com.sunlightjetrans.henrypoc

import com.sunlightjetrans.henrypoc.demo.DemoData
import com.sunlightjetrans.henrypoc.demo.Transport
import com.sunlightjetrans.henrypoc.karte.SimulatedIdentityProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 画面を試すための架空のデータ（loadDemoData）を、テストのデータベースに入れて確かめる */
class DemoDataTest : HenryTest() {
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
            val sessions = clerk.query("sessions", "on" to "2026-06-15", select = "session { id }").rows.map { it["session"].recordId }
            val stays = clerk.query("inpatients", select = "hospitalization { id }").rows.map { it["hospitalization"].recordId }
            assertEquals(listOf(visits, 3), listOf(sessions.size, stays.size))
            assertEquals(1, clerk.query("plannedHospitalizations", "status" to "入院予定", select = "hospitalization { id }").size())
            val orders = sessions.flatMap { clerk.query("orders", "sessionId" to it, select = "order { kind status }").rows } + stays.flatMap { clerk.query("orders", "hospitalizationId" to it, select = "order { kind status }").rows }
            assertEquals(setOf<String?>("処方", "注射", "検体検査", "生体検査", "照射", "リハビリ", "食事", "輸血", "会計依頼"), orders.map { it["order"].text("kind") }.toSet())
            assertTrue(orders.map { it["order"].text("status") }.containsAll(listOf("未受諾", "有効")), "受諾を試せるように、未受諾のものも残す")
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
}
