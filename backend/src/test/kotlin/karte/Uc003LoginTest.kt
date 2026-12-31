package com.sunlightjetrans.kurasecon.medi.karte

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.AppenderBase
import com.sunlightjetrans.kurasecon.medi.Api
import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.TestApp
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Base32
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.slf4j.LoggerFactory

class Uc003LoginTest : KuraseconTest() {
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

    private val tokens = "accessToken refreshToken"
    private fun login(user: User) = guest.mutate("login", *credentials(user), select = tokens)
    private fun Clinic.with(accessToken: String?) = Api({ accessToken }, id)
    private fun Clinic.opens(accessToken: String?) = TestApp.send("{ home { staff { id } } }", accessToken, id)["errors"] == null

    @Test
    fun `BR-274 UC-003 A4 アクセストークンは 1 時間で切れ、更新用のトークンで、ログインし直さずに続けられる`() {
        val clinic = clinic()
        val login = login(clinic.admin)
        val (old, refreshToken) = login.text("accessToken") to login.text("refreshToken")
        at("2026-06-15T09:59:59")
        assertTrue(clinic.opens(old))
        at("2026-06-15T10:00")
        assertFalse(clinic.opens(old))
        // 画面は、期限の切れたトークンをヘッダーに付けたまま更新する
        val new = clinic.with(old).mutate("refreshLogin", "refreshToken" to refreshToken, select = "accessToken").text("accessToken")
        assertTrue(clinic.opens(new))
        assertFalse(clinic.opens(old))
        assertFalse(clinic.opens(refreshToken), "更新用のトークンでは、操作できない")
    }

    @Test
    fun `BR-274 UC-003 A4 更新用のトークンは、ログインから 12 時間で切れ、更新しても延びない`() {
        val clinic = clinic()
        val refreshToken = login(clinic.admin).text("refreshToken")
        fun refresh() = guest.mutate("refreshLogin", "refreshToken" to refreshToken, select = "accessToken").text("accessToken")
        at("2026-06-15T15:00")
        refresh()
        at("2026-06-15T20:59:59")
        assertTrue(clinic.opens(refresh()))
        at("2026-06-15T21:00")
        val refusal = guest.refused("refreshLogin", "refreshToken" to refreshToken, select = "accessToken")
        assertRule("BR-274", refusal)
        assertEquals("UNAUTHENTICATED", refusal.code)
    }

    @Test
    fun `BR-274 UC-003 A5 ログアウトすると、そのログインのトークンだけが使えなくなる`() {
        val clinic = clinic()
        val (mine, elsewhere) = List(2) { login(clinic.admin) }
        val renewed = guest.mutate("refreshLogin", "refreshToken" to mine.text("refreshToken"), select = "accessToken").text("accessToken")
        at("2026-06-15T09:30")
        clinic.with(mine.text("accessToken")).mutate("logout", "refreshToken" to mine.text("refreshToken"))
        assertEquals("UNAUTHENTICATED", guest.refused("refreshLogin", "refreshToken" to mine.text("refreshToken"), select = "accessToken").code)
        assertEquals(listOf(false, false, true), listOf(mine.text("accessToken"), renewed, elsewhere.text("accessToken")).map { clinic.opens(it) })

        at("2026-06-15T10:30")
        assertFalse(clinic.opens(elsewhere.text("accessToken")))
        clinic.with(elsewhere.text("accessToken")).mutate("logout", "refreshToken" to elsewhere.text("refreshToken"))
        guest.refused("refreshLogin", "refreshToken" to elsewhere.text("refreshToken"), select = "accessToken")
        assertTrue(guest.mutate("logout", "refreshToken" to elsewhere.text("refreshToken")).asBoolean(), "二度押しても、エラーにしない")
    }

    @Test
    fun `BR-274 UC-003 A2 パスワードを再設定すると、それまでのトークンがすべて使えなくなる`() {
        val clinic = clinic()
        val nurse = clinic.staff()
        val logins = List(2) { login(clinic.admin) }
        val other = login(nurse)
        guest.mutate("requestPasswordReset", "email" to clinic.admin.email)
        assertTrue(clinic.opens(logins[0].text("accessToken")), "確認コードを頼んだだけでは変わらない")
        val code = TestApp.koin.get<SimulatedIdentityProvider>().mailedCode(clinic.admin.email)
        guest.mutate("resetPassword", "email" to clinic.admin.email, "code" to code, "password" to "Atarashii-2026")
        for (login in logins) {
            assertFalse(clinic.opens(login.text("accessToken")))
            guest.refused("refreshLogin", "refreshToken" to login.text("refreshToken"), select = "accessToken")
        }
        assertTrue(clinic.opens(other.text("accessToken")), "ほかの職員のトークンは、そのまま使える")
    }

    @Test
    fun `UC-003 A3 退職日の後は、ログインを更新できない`() {
        val clinic = clinic()
        val nurse = clinic.staff(occupation = "看護師")
        at("2026-06-15T20:00")
        val refreshToken = login(nurse).text("refreshToken")
        val change = mapOf("name" to "架空", "occupation" to "看護師", "retiredOn" to "2026-06-15")
        clinic.admin.mutate("updateStaff", "staffId" to nurse.staffId, "input" to change, select = "id")
        at("2026-06-16T00:00")
        assertEquals("UNAUTHENTICATED", guest.refused("refreshLogin", "refreshToken" to refreshToken, select = "accessToken").code)
    }

    @Test
    fun `UC-003 ログインが要る操作は、更新やログアウトと一緒に送っても、期限の切れたトークンでは使えない`() {
        val clinic = clinic()
        val login = login(clinic.admin)
        at("2026-06-15T10:30")
        val document = """mutation { logout(refreshToken: "架空") registerVisitPurpose(input: { name: "架空", sortOrder: 1 }) { id } }"""
        for (token in listOf(login.text("accessToken"), null)) {
            assertEquals("UNAUTHENTICATED", TestApp.send(document, token, clinic.id)["errors"][0]["extensions"].text("code"))
        }
    }

    @Test
    fun `NFR-022 BR-274 トークンは、ログにも操作の記録にも残らない`() {
        val clinic = clinic()
        val events = CopyOnWriteArrayList<String>()
        val appender = object : AppenderBase<ILoggingEvent>() {
            override fun append(event: ILoggingEvent) {
                events += event.formattedMessage + event.throwableProxy?.message.orEmpty()
            }
        }
        val root = LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME) as Logger
        val sql = LoggerFactory.getLogger("Exposed") as Logger
        appender.start()
        root.addAppender(appender)
        sql.level = Level.DEBUG
        val login = try {
            login(clinic.admin).also {
                val new = guest.mutate("refreshLogin", "refreshToken" to it.text("refreshToken"), select = "accessToken").text("accessToken")!!
                clinic.opens(new)
                guest.mutate("logout", "refreshToken" to it.text("refreshToken"))
                guest.refused("refreshLogin", "refreshToken" to it.text("refreshToken"), select = "accessToken")
                assertTrue(events.none { event -> new in event })
            }
        } finally {
            sql.level = null
            root.detachAppender(appender)
        }
        assertTrue(events.any { "operation_log" in it }, "ログを集められていない")
        for (field in listOf("accessToken", "refreshToken")) assertTrue(events.none { login.text(field)!! in it }, field)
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
