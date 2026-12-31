package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.TestApp
import com.sunlightjetrans.kurasecon.medi.rows
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class Uc002AccountsTest : KuraseconTest() {
    private fun change(vararg changes: Pair<String, Any?>) =
        mapOf<String, Any?>("name" to "架空 花子", "occupation" to "看護師") + changes

    @Test
    fun `UC-002 招待された職員は、パスワードとワンタイムパスワードを設定すると仕事を始められる`() {
        val clinic = clinic()
        val nurse = clinic.staff(occupation = "看護師", input = mapOf("name" to "架空 花子", "joinedOn" to "2026-06-01"))
        val home = nurse.query("home", select = "staff { name occupation joinedOn } permissions")
        assertEquals("架空 花子", home["staff"]["name"].asString())
        assertEquals("看護師", home["staff"]["occupation"].asString())
        assertEquals(0, home["permissions"].size())
    }

    @Test
    fun `UC-002 アカウントを有効にするまではログインできない`() {
        val clinic = clinic()
        clinic.admin.mutate("inviteStaff", "input" to mapOf("name" to "架空", "email" to "new@example.com", "role" to "職員"), select = "id")
        val code = TestApp.koin.get<SimulatedIdentityProvider>().mailedCode("new@example.com")
        val secret = guest.mutate("acceptInvitation", "email" to "new@example.com", "invitationCode" to code, "password" to PASSWORD).asString()
        val refusal = guest.refused(
            "login", "email" to "new@example.com", "password" to PASSWORD, "otp" to SimulatedIdentityProvider.currentOtp(secret), select = "accessToken",
        )
        assertEquals("UNAUTHENTICATED", refusal.code)
    }

    @Test
    fun `UC-002 マスター編集の権限を付与すると設定を変えられ、取り消すと変えられない`() {
        val clinic = clinic()
        val clerk = clinic.staff(occupation = "医療事務")
        val ward = mapOf("name" to "3階", "wardType" to "一般", "isCommunityCare" to false)
        assertEquals("FORBIDDEN", clerk.refused("registerWard", "input" to ward, select = "id").code)

        clinic.admin.mutate("grantPermission", "staffId" to clerk.staffId, "permission" to "マスター編集", select = "permissions")
        clerk.mutate("registerWard", "input" to ward, select = "id")

        clinic.admin.mutate("revokePermission", "staffId" to clerk.staffId, "permission" to "マスター編集", select = "permissions")
        assertEquals("FORBIDDEN", clerk.refused("registerWard", "input" to ward + ("name" to "4階"), select = "id").code)
    }

    @Test
    fun `UC-002 招待の権限がない職員は招待できない`() {
        val nurse = clinic().staff(occupation = "看護師")
        val refusal = nurse.refused("inviteStaff", "input" to mapOf("name" to "架空", "email" to "x@example.com", "role" to "職員"), select = "id")
        assertEquals("FORBIDDEN", refusal.code)
    }

    @Test
    fun `UC-002 A1 退職日の翌日からログインを止め、記録は残す`() {
        val clinic = clinic()
        val nurse = clinic.staff(occupation = "看護師")
        clinic.admin.mutate("updateStaff", "staffId" to nurse.staffId, "input" to change("retiredOn" to "2026-06-15"), select = "id")
        nurse.query("home", select = "staff { id }")

        at("2026-06-16T00:00")
        val refusal = guest.refused(
            "login", "email" to nurse.email, "password" to PASSWORD, "otp" to SimulatedIdentityProvider.currentOtp(nurse.otpSecret), select = "accessToken",
        )
        assertEquals("UNAUTHENTICATED", refusal.code)
        assertEquals(2, clinic.admin.query("staffMembers", select = "staff { id }").size())
    }

    @Test
    fun `UC-002 A1 アカウントを削除すると、すぐに使えなくなり、職員の記録は残る`() {
        val clinic = clinic()
        val nurse = clinic.staff(occupation = "看護師")
        nurse.query("home", select = "staff { id }")
        clinic.admin.mutate("deleteStaffAccount", "staffId" to nurse.staffId, select = "id")
        assertEquals("FORBIDDEN", nurse.refusedQuery("home", select = "staff { id }").code)
        assertEquals(2, clinic.admin.query("staffMembers", select = "staff { id }").size())
    }

    @Test
    fun `UC-002 A2 姓が変わったときは氏名を修正する`() {
        val clinic = clinic()
        val nurse = clinic.staff(occupation = "看護師")
        clinic.admin.mutate("updateStaff", "staffId" to nurse.staffId, "input" to change("name" to "新姓 花子"), select = "id")
        assertEquals("新姓 花子", nurse.query("home", select = "staff { name }")["staff"]["name"].asString())
    }

    @Test
    fun `BR-002 ロールは医師と職員の 2 種類だけである`() {
        val refusal = clinic().admin.refused("inviteStaff", "input" to mapOf("name" to "架空", "email" to "x@example.com", "role" to "看護師"), select = "id")
        assertEquals("SCHEMA", refusal.code)
    }

    @Test
    fun `BR-004 メールアドレスとロールは変更できない`() {
        val clinic = clinic()
        val nurse = clinic.staff(occupation = "看護師")
        for (field in listOf("email" to "changed@example.com", "role" to "医師")) {
            val refusal = clinic.admin.refused("updateStaff", "staffId" to nurse.staffId, "input" to change(field), select = "id")
            assertEquals("SCHEMA", refusal.code)
        }
    }

    @Test
    fun `BR-005 医師・歯科医師と、その他の職種の間では変更できない`() {
        val clinic = clinic()
        val nurse = clinic.staff(occupation = "看護師")
        val doctor = clinic.doctor()
        fun change(user: Long, occupation: String) = arrayOf("staffId" to user, "input" to mapOf("name" to "架空", "occupation" to occupation))

        assertRule("BR-005", clinic.admin.refused("updateStaff", *change(nurse.staffId, "医師"), select = "id"))
        assertRule("BR-005", clinic.admin.refused("updateStaff", *change(doctor.staffId, "看護師"), select = "id"))
        clinic.admin.mutate("updateStaff", *change(doctor.staffId, "歯科医師"), select = "id")
        clinic.admin.mutate("updateStaff", *change(nurse.staffId, "薬剤師"), select = "id")
    }

    @Test
    fun `BR-005 職種は 29 種類から選び、まだ決めていなければ空でもよい`() {
        val clinic = clinic()
        val occupations = listOf("医師", "職員").associateWith { role -> clinic.admin.query("occupations", "role" to role).rows.map { it.asString() } }
        assertEquals(listOf("医師", "歯科医師"), occupations.getValue("医師"))
        assertEquals(29, occupations.values.sumOf { it.size })
        for ((role, names) in occupations) for (name in names) clinic.staff(role, name)
        val undecided = clinic.staff()
        val input = mapOf("name" to "架空", "email" to "new@example.com", "role" to "職員")
        assertRule("BR-005", clinic.admin.refused("inviteStaff", "input" to input + ("occupation" to "架空の職種"), select = "id"))
        assertRule("BR-005", clinic.admin.refused("inviteStaff", "input" to input + ("occupation" to "医師"), select = "id"))
        assertRule("BR-005", clinic.admin.refused("inviteStaff", "input" to input + mapOf("role" to "医師", "occupation" to "看護師"), select = "id"))
        assertRule("BR-005", clinic.admin.refused("updateStaff", "staffId" to undecided.staffId, "input" to mapOf("name" to "架空", "occupation" to "架空の職種"), select = "id"))
        clinic.admin.mutate("updateStaff", "staffId" to undecided.staffId, "input" to mapOf("name" to "架空", "occupation" to "言語聴覚士"), select = "id")
    }

    @Test
    fun `BR-006 在籍期間の変更は、ログイン中の人にも 3 時間以内に反映される`() {
        val clinic = clinic()
        val nurse = clinic.staff(occupation = "看護師")
        nurse.query("home", select = "staff { id }")
        clinic.admin.mutate("updateStaff", "staffId" to nurse.staffId, "input" to change("retiredOn" to "2026-06-14"), select = "id")
        assertEquals("UNAUTHENTICATED", nurse.refusedQuery("home", select = "staff { id }").code)
    }

    @Test
    fun `UC-002 ほかの医療機関の職員は見えず、変えられない`() {
        val a = clinic()
        val b = clinic("別の架空病院")
        val nurse = a.staff(occupation = "看護師")
        assertEquals(1, b.admin.query("staffMembers", select = "staff { id }").size())
        assertEquals("NOT_FOUND", b.admin.refused("updateStaff", "staffId" to nurse.staffId, "input" to change(), select = "id").code)
        assertNull(b.admin.query("staffMembers", select = "staff { id }").find { it["staff"]["id"].asLong() == nurse.staffId })
    }

    @Test
    fun `BR-003 定期処方締切の設定の権限は、医師だけが付与できる`() {
        val clinic = clinic()
        val pharmacist = clinic.staff(occupation = "薬剤師")
        val args = arrayOf<Pair<String, Any?>>("staffId" to pharmacist.staffId, "permission" to "定期処方締切の設定")
        assertRule("BR-003", clinic.admin.refused("grantPermission", *args, select = "permissions"))
        val granted = clinic.doctor("職員の招待").mutate("grantPermission", *args, select = "permissions")
        assertEquals("定期処方締切の設定", granted["permissions"][0].asString())
    }
}
