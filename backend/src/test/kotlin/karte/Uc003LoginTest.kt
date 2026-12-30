package com.sunlightjetrans.henrypoc.karte

import com.sunlightjetrans.henrypoc.Api
import com.sunlightjetrans.henrypoc.HenryTest
import com.sunlightjetrans.henrypoc.TestApp
import com.sunlightjetrans.henrypoc.User
import com.sunlightjetrans.henrypoc.common.AppClock
import com.sunlightjetrans.henrypoc.common.Base32
import com.sunlightjetrans.henrypoc.texts
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Uc003LoginTest : HenryTest() {
    private fun credentials(user: User, password: String = user.password, otp: String = SimulatedIdentityProvider.currentOtp(user.otpSecret)) =
        arrayOf("email" to user.email, "password" to password, "otp" to otp)

    private val institutions = "accessToken medicalInstitutions { id name }"

    @Test
    fun `UC-003 パスワードとワンタイムパスワードでログインし、ホーム画面を開く`() {
        val clinic = clinic()
        val result = guest.mutate("login", *credentials(clinic.admin), select = institutions)
        assertEquals("架空病院", result["medicalInstitutions"][0]["name"].asString())
        val home = Api({ result["accessToken"].asString() }, clinic.id).query("home", select = "staff { email } medicalInstitution { name }")
        assertEquals(clinic.admin.email, home["staff"]["email"].asString())
    }

    /** 出典：RFC 6238 の付録 B（SHA-1）。鍵は文字列「12345678901234567890」のバイト列で、8 桁の例の下 6 桁を使う */
    @Test
    fun `BR-008 ワンタイムパスワードは、Base32 を戻したバイト列から RFC 6238 のとおりに計算する`() {
        val secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"
        assertEquals("12345678901234567890", Base32.decode(secret).decodeToString())
        val examples = mapOf(59L to "287082", 1111111109L to "081804", 1111111111L to "050471", 1234567890L to "005924", 2000000000L to "279037", 20000000000L to "353130")
        assertEquals(examples, examples.mapValues { (seconds, _) -> SimulatedIdentityProvider.otpAt(secret, seconds / 30) })
    }

    /** 出典：RFC 4648 の第 10 節。末尾の「=」は除く */
    @Test
    fun `BR-008 認証アプリに登録する鍵は、20 バイトの Base32 である`() {
        val examples = mapOf("" to "", "f" to "MY", "fo" to "MZXQ", "foo" to "MZXW6", "foob" to "MZXW6YQ", "fooba" to "MZXW6YTB", "foobar" to "MZXW6YTBOI")
        assertEquals(examples, examples.mapValues { Base32.encode(it.key.toByteArray()) })
        examples.forEach { (plain, encoded) -> assertEquals(plain, Base32.decode(encoded).decodeToString()) }
        val secret = clinic().admin.otpSecret
        assertTrue(Regex("[A-Z2-7]{32}").matches(secret))
        assertEquals(20, Base32.decode(secret).size)
    }

    @Test
    fun `UC-003 複数の医療機関に所属するときは、使う医療機関を選ぶ`() {
        val a = clinic()
        val b = clinic("別の架空病院")
        val doctor = a.doctor()
        val other = b.admin.mutate(
            "inviteStaff", "input" to mapOf("name" to "架空 医師", "email" to doctor.email, "role" to "医師", "occupation" to "医師"), select = "id",
        )["id"].asLong()

        val result = guest.mutate("login", *credentials(doctor), select = institutions)
        assertEquals(listOf("架空病院", "別の架空病院"), result["medicalInstitutions"].texts("name"))
        val home = Api({ result["accessToken"].asString() }, b.id).query("home", select = "staff { id }")
        assertEquals(other, home["staff"]["id"].asLong())
    }

    @Test
    fun `UC-003 A2 続けて間違えるとロックし、時間は倍になり、最長 15 分である`() {
        val admin = clinic().admin
        val service = TestApp.koin.get<IdentityProvider>()
        repeat(4) { guest.refused("login", *credentials(admin, password = "wrong"), select = institutions) }
        val seconds = (1..12).map {
            val now = AppClock.now()
            val lock = service.signIn(admin.email, "wrong", "000000") as SignIn.Locked
            guest.refused("login", *credentials(admin), select = institutions)
            at(lock.until.toLocalDateTime().toString())
            Duration.between(now, lock.until).seconds
        }
        assertEquals(listOf(1L, 2, 4, 8, 16, 32, 64, 128, 256, 512, 900, 900), seconds)
        guest.mutate("login", *credentials(admin), select = institutions)
    }

    @Test
    fun `UC-003 A2 パスワードを忘れたときは再設定してログインする`() {
        val admin = clinic().admin
        guest.mutate("requestPasswordReset", "email" to admin.email)
        val code = TestApp.koin.get<SimulatedIdentityProvider>().mailedCode(admin.email)
        guest.mutate("resetPassword", "email" to admin.email, "code" to code, "password" to "Atarashii-2026")
        guest.refused("login", *credentials(admin), select = institutions)
        guest.mutate("login", *credentials(admin, password = "Atarashii-2026"), select = institutions)
    }

    @Test
    fun `UC-003 A3 入職日の前と退職日の後はログインできない`() {
        val clinic = clinic()
        val nurse = clinic.staff(occupation = "看護師", input = mapOf("joinedOn" to "2026-07-01"))
        assertEquals("UNAUTHENTICATED", guest.refused("login", *credentials(nurse), select = institutions).code)
        at("2026-07-01T00:00")
        guest.mutate("login", *credentials(nurse), select = institutions)

        clinic.admin.mutate(
            "updateStaff", "staffId" to nurse.staffId,
            "input" to mapOf("name" to "架空", "occupation" to "看護師", "joinedOn" to "2026-07-01", "retiredOn" to "2026-07-31"), select = "id",
        )
        at("2026-08-01T00:00")
        assertEquals("UNAUTHENTICATED", guest.refused("login", *credentials(nurse), select = institutions).code)
    }

    @Test
    fun `BR-007 同じ医療機関で、一つのメールアドレスを二人で使えない`() {
        val clinic = clinic()
        val nurse = clinic.staff(occupation = "看護師")
        val same = mapOf("name" to "架空 次郎", "email" to nurse.email.uppercase(), "role" to "職員")
        assertRule("BR-007", clinic.admin.refused("inviteStaff", "input" to same, select = "id"))
    }

    @Test
    fun `BR-008 パスワードが正しくても、ワンタイムパスワードが違えばログインできない`() {
        val admin = clinic().admin
        assertRule("BR-008", guest.refused("login", *credentials(admin, otp = "abcdef"), select = institutions))
    }

    @Test
    fun `UC-003 所属していない医療機関は選べない`() {
        val a = clinic()
        val b = clinic("別の架空病院")
        val token = guest.mutate("login", *credentials(a.admin), select = institutions)["accessToken"].asString()
        assertEquals("FORBIDDEN", Api({ token }, b.id).refusedQuery("home", select = "staff { id }").code)
    }
}
