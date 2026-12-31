package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.TestApp
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Uc001HospitalSettingsTest : KuraseconTest() {
    private fun User.ward(name: String = "3階病棟", from: String? = null, to: String? = null) = mutate(
        "registerWard",
        "input" to mapOf("name" to name, "wardType" to "一般", "isCommunityCare" to false, "validFrom" to from, "validTo" to to),
        select = "id",
    )["id"].asLong()

    private fun room(charge: String? = "5500", from: String? = null, name: String = "301") =
        mapOf("name" to name, "bedCount" to 4, "roomCharge" to charge, "validFrom" to from)

    private fun User.availableRooms(on: String) = query("availableWards", "on" to on, select = "ward { name } rooms { name bedCount roomCharge }")
        .rows.flatMap { it["rooms"].rows }

    @Test
    fun `UC-001 病棟と病室の種別、病床数、差額、有効期間を登録する`() {
        val admin = clinic().admin
        val ward = admin.ward(from = "2026-06-01")
        admin.mutate("registerRoom", "wardId" to ward, "input" to room(from = "2026-06-01"), select = "id")

        val settings = admin.query("hospitalSettings", select = "wards { ward { name wardType validFrom } rooms { name bedCount roomCharge } }")
        val saved = settings["wards"][0]
        assertEquals("一般", saved["ward"]["wardType"].asString())
        assertEquals("2026-06-01", saved["ward"]["validFrom"].asString())
        assertEquals(4, saved["rooms"][0]["bedCount"].asInt())
        assertEquals("5500.00", saved["rooms"][0]["roomCharge"].asString())
    }

    @Test
    fun `UC-001 医療機関の情報を変える`() {
        val admin = clinic().admin
        admin.mutate("updateMedicalInstitution", "input" to institutionInput("991", "架空総合病院"), select = "id")
        val settings = admin.query("hospitalSettings", select = "medicalInstitution { name }")
        assertEquals("架空総合病院", settings["medicalInstitution"]["name"].asString())
    }

    @Test
    fun `UC-001 同じ名前の病棟と病室は、期間が重なると登録できない`() {
        val admin = clinic().admin
        val ward = admin.ward(from = "2026-06-01", to = "2026-12-31")
        val again = mapOf("name" to "3階病棟", "wardType" to "一般", "isCommunityCare" to false, "validFrom" to "2026-12-31")
        assertEquals(listOf("同じ名前の病棟と期間が重なります"), admin.refused("registerWard", "input" to again, select = "id").reasons)

        admin.mutate("registerRoom", "wardId" to ward, "input" to room(), select = "id")
        val refusal = admin.refused("registerRoom", "wardId" to ward, "input" to room(from = "2026-08-01"), select = "id")
        assertEquals(listOf("同じ名前の病室と期間が重なります"), refusal.reasons)
    }

    @Test
    fun `UC-001 差額を変えても、適用日の前は元の差額のままである`() {
        val admin = clinic().admin
        val ward = admin.ward()
        val roomId = admin.mutate("registerRoom", "wardId" to ward, "input" to room("5500"), select = "id")["id"].asLong()
        admin.mutate("changeRoom", "roomId" to roomId, "effectiveFrom" to "2026-07-01", "input" to room("6600"), select = "id")

        assertEquals(listOf("5500.00"), admin.availableRooms("2026-06-30").map { it["roomCharge"].asString() })
        assertEquals(listOf("6600.00"), admin.availableRooms("2026-07-01").map { it["roomCharge"].asString() })
    }

    @Test
    fun `UC-001 病棟の種別を変えると、病室も適用日から新しい病棟に移る`() {
        val admin = clinic().admin
        val ward = admin.ward()
        admin.mutate("registerRoom", "wardId" to ward, "input" to room(), select = "id")
        admin.mutate(
            "changeWard", "wardId" to ward, "effectiveFrom" to "2026-07-01",
            "input" to mapOf("name" to "3階病棟", "wardType" to "地域包括ケア", "isCommunityCare" to true), select = "id",
        )
        fun typeOn(day: String) = admin.query("availableWards", "on" to day, select = "ward { wardType } rooms { name }")
            .rows.map { it["ward"]["wardType"].asString() to it["rooms"].size() }
        assertEquals(listOf("一般" to 1), typeOn("2026-06-30"))
        assertEquals(listOf("地域包括ケア" to 1), typeOn("2026-07-01"))
    }

    @Test
    fun `UC-001 A1 病室の使用を停止すると、終了日の翌日から患者を入れられない`() {
        val admin = clinic().admin
        val roomId = admin.mutate("registerRoom", "wardId" to admin.ward(), "input" to room(), select = "id")["id"].asLong()
        admin.mutate("endRoom", "roomId" to roomId, "lastDay" to "2026-06-30", select = "id")
        assertEquals(1, admin.availableRooms("2026-06-30").size)
        assertEquals(0, admin.availableRooms("2026-07-01").size)
    }

    @Test
    fun `BR-001 有効期間外の病棟と病室は、患者を入れる先に出ない`() {
        val admin = clinic().admin
        val ward = admin.ward(from = "2026-07-01", to = "2026-12-31")
        admin.mutate("registerRoom", "wardId" to ward, "input" to room(), select = "id")
        fun wards(day: String) = admin.query("availableWards", "on" to day, select = "ward { id }").size()
        assertEquals(listOf(0, 1, 1, 0), listOf("2026-06-30", "2026-07-01", "2026-12-31", "2027-01-01").map(::wards))
    }

    @Test
    fun `UC-001 設定の権限がない職員は変えられない`() {
        val nurse = clinic().staff(occupation = "看護師")
        val refusal = nurse.refused("registerWard", "input" to mapOf("name" to "4階", "wardType" to "一般", "isCommunityCare" to false), select = "id")
        assertEquals("FORBIDDEN", refusal.code)
    }

    @Test
    fun `UC-001 設定用の鍵を知らない人は、医療機関を登録できない`() {
        val refusal = guest.refused(
            "setUpMedicalInstitution", "setupKey" to "wrong", "medicalInstitution" to institutionInput("1", "架空"),
            "administrator" to mapOf("name" to "架空", "email" to "a@example.com", "role" to "職員"), select = "id",
        )
        assertEquals("FORBIDDEN", refusal.code)
    }

    @Test
    fun `UC-001 ほかの医療機関の病棟と病室は見えず、変えられない`() {
        val a = clinic().admin
        val b = clinic("別の架空病院").admin
        val ward = a.ward()
        val roomId = a.mutate("registerRoom", "wardId" to ward, "input" to room(), select = "id")["id"].asLong()

        assertEquals(0, b.query("hospitalSettings", select = "wards { ward { id } }")["wards"].size())
        assertEquals("NOT_FOUND", b.refused("endRoom", "roomId" to roomId, "lastDay" to "2026-06-30", select = "id").code)
        assertEquals("NOT_FOUND", b.refused("registerRoom", "wardId" to ward, "input" to room(name = "302"), select = "id").code)
        val asOther = TestApp.send("{ home { staff { id } } }", token = null, institutionId = a.institutionId)
        assertTrue(asOther["errors"] != null)
    }
}
