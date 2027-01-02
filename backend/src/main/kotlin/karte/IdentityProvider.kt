package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Base32
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.OffsetDateTime
import java.util.Base64
import java.util.HexFormat
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.min
import kotlin.math.pow
import tools.jackson.module.kotlin.jacksonObjectMapper
import tools.jackson.module.kotlin.readValue

/** ログインを確かめる外部のサービス（Cognito）。パスワードと第二の要素は、このシステムには保存しない（NFR-015） */
interface IdentityProvider {
    /** 招待メールを送る。すでにアカウントがある人は、所属する医療機関だけを増やす */
    fun invite(email: String, medicalInstitutionId: Long)

    /** 招待された人がパスワードを決める。ワンタイムパスワードのアプリに登録する鍵を、Base32 で返す。確認コードが正しくなければ null */
    fun acceptInvitation(email: String, invitationCode: String, password: String): String?

    /** アプリに出た最初のワンタイムパスワードを確かめ、アカウントを有効にする */
    fun activate(email: String, otp: String): Boolean

    fun signIn(email: String, password: String, otp: String): SignIn

    /** 更新用のトークンで、新しいアクセストークンを作る。更新用のトークンの期限は延びない（BR-274）。使えないトークンなら null */
    fun refresh(refreshToken: String): Refreshed?

    /** 更新用のトークンと、そこから作ったアクセストークンを使えなくする。知らないトークンなら何もしない */
    fun signOut(refreshToken: String)

    /** パスワードを再設定するための確認コードを送る */
    fun requestPasswordReset(email: String)

    /** 再設定できたら、その人のそれまでのトークンを、すべて使えなくする（BR-274） */
    fun resetPassword(email: String, code: String, password: String): Boolean

    /** 期限が切れたか、使えなくしたトークンなら null */
    fun identify(accessToken: String): Identity?

    /** 実施者の認証で使う（NFR-016） */
    fun checkPassword(email: String, password: String): Boolean

    fun removeFrom(email: String, medicalInstitutionId: Long)
}

data class Identity(val email: String, val medicalInstitutionIds: Set<Long>)

data class Refreshed(val accessToken: String, val identity: Identity) {
    override fun toString() = "Refreshed" // トークンをログに出さない
}

sealed interface SignIn {
    data class Succeeded(val accessToken: String, val refreshToken: String, val identity: Identity) : SignIn {
        override fun toString() = "Succeeded" // トークンをログに出さない
    }
    data object Failed : SignIn
    data class Locked(val until: OffsetDateTime) : SignIn
}

/**
 * Cognito の代わりにアプリの中で動く。本物には接続しない（C-003 と同じ考え方）。
 * メールは送らず、[SimulatedAccount.mailedCode] に残す。
 */
class SimulatedIdentityProvider(private val file: Path? = null, private val iterations: Int = 210_000) : IdentityProvider {
    data class SimulatedAccount(
        val email: String,
        val medicalInstitutionIds: Set<Long>,
        val mailedCode: String? = null,
        val salt: String = "",
        val passwordHash: String? = null,
        val otpSecret: String? = null,
        val isActive: Boolean = false,
        val failures: Int = 0,
        val lockedUntil: String? = null,
    )

    private class RefreshToken(val email: String, val expiresAt: OffsetDateTime)
    private class AccessToken(val email: String, val expiresAt: OffsetDateTime, val refreshToken: String)

    private val random = SecureRandom()
    private val json = jacksonObjectMapper()
    private val accounts = ConcurrentHashMap<String, SimulatedAccount>()
    private val accessTokens = ConcurrentHashMap<String, AccessToken>()
    private val refreshTokens = ConcurrentHashMap<String, RefreshToken>()

    init {
        if (file != null && Files.exists(file)) {
            json.readValue<List<SimulatedAccount>>(Files.readString(file)).forEach { accounts[it.email] = it }
        }
    }

    /** ログインの状態を消し、アカウントを [saved] だけにする */
    fun reset(saved: List<SimulatedAccount> = emptyList()) {
        accounts.clear()
        accessTokens.clear()
        refreshTokens.clear()
        saved.forEach { accounts[it.email] = it }
    }

    /** いまのアカウント。[reset] に渡すと、この状態に戻る */
    fun savedAccounts(): List<SimulatedAccount> = accounts.values.toList()

    /** 届いたはずのメールの確認コード */
    fun mailedCode(email: String): String? = accounts[key(email)]?.mailedCode

    @Synchronized
    override fun invite(email: String, medicalInstitutionId: Long) {
        val account = accounts[key(email)]
            ?: SimulatedAccount(key(email), emptySet(), mailedCode = newCode(), salt = newSecret())
        store(account.copy(medicalInstitutionIds = account.medicalInstitutionIds + medicalInstitutionId))
    }

    @Synchronized
    override fun acceptInvitation(email: String, invitationCode: String, password: String): String? {
        val account = accounts[key(email)] ?: return null
        if (account.isActive || account.mailedCode == null || account.mailedCode != invitationCode) return null
        val secret = Base32.encode(ByteArray(OTP_KEY_BYTES).also(random::nextBytes))
        store(account.copy(passwordHash = hash(password, account.salt), otpSecret = secret))
        return secret
    }

    @Synchronized
    override fun activate(email: String, otp: String): Boolean {
        val account = accounts[key(email)] ?: return false
        if (account.isActive || account.otpSecret == null || !isValidOtp(account.otpSecret, otp)) return false
        store(account.copy(isActive = true, mailedCode = null))
        return true
    }

    @Synchronized
    override fun signIn(email: String, password: String, otp: String): SignIn {
        val account = accounts[key(email)] ?: return SignIn.Failed
        val now = AppClock.now()
        val lockedUntil = account.lockedUntil?.let(OffsetDateTime::parse)
        if (lockedUntil != null && now < lockedUntil) return SignIn.Locked(lockedUntil)
        val isValid = account.isActive && matches(account, password) && isValidOtp(account.otpSecret!!, otp)
        if (!isValid) return registerFailure(account, now)
        store(account.copy(failures = 0, lockedUntil = null))
        forgetExpired(now)
        val refreshToken = newSecret()
        refreshTokens[refreshToken] = RefreshToken(account.email, now.plusHours(REFRESH_TOKEN_HOURS))
        return SignIn.Succeeded(issueAccessToken(account.email, refreshToken, now), refreshToken, Identity(account.email, account.medicalInstitutionIds))
    }

    @Synchronized
    override fun refresh(refreshToken: String): Refreshed? {
        val now = AppClock.now()
        forgetExpired(now)
        val account = refreshTokens[refreshToken]?.let { accounts[it.email] } ?: return null
        return Refreshed(issueAccessToken(account.email, refreshToken, now), Identity(account.email, account.medicalInstitutionIds))
    }

    @Synchronized
    override fun signOut(refreshToken: String) {
        refreshTokens.remove(refreshToken)
        accessTokens.values.removeIf { it.refreshToken == refreshToken }
    }

    private fun issueAccessToken(email: String, refreshToken: String, now: OffsetDateTime): String =
        newSecret().also { accessTokens[it] = AccessToken(email, now.plusHours(ACCESS_TOKEN_HOURS), refreshToken) }

    private fun forgetExpired(now: OffsetDateTime) {
        refreshTokens.values.removeIf { now >= it.expiresAt }
        accessTokens.values.removeIf { now >= it.expiresAt }
    }

    /** 続けて 5 回間違えるとロックする。時間は 1 秒から倍になり、最長 15 分とする */
    private fun registerFailure(account: SimulatedAccount, now: OffsetDateTime): SignIn {
        val failures = account.failures + 1
        if (failures < FAILURES_BEFORE_LOCK) {
            store(account.copy(failures = failures))
            return SignIn.Failed
        }
        val seconds = min(2.0.pow(failures - FAILURES_BEFORE_LOCK).toLong(), MAX_LOCK_SECONDS)
        val until = now.plusSeconds(seconds)
        store(account.copy(failures = failures, lockedUntil = until.toString()))
        return SignIn.Locked(until)
    }

    @Synchronized
    override fun requestPasswordReset(email: String) {
        val account = accounts[key(email)] ?: return
        if (account.isActive) store(account.copy(mailedCode = newCode()))
    }

    @Synchronized
    override fun resetPassword(email: String, code: String, password: String): Boolean {
        val account = accounts[key(email)] ?: return false
        if (!account.isActive || account.mailedCode == null || account.mailedCode != code) return false
        store(account.copy(passwordHash = hash(password, account.salt), mailedCode = null, failures = 0, lockedUntil = null))
        refreshTokens.values.removeIf { it.email == account.email }
        accessTokens.values.removeIf { it.email == account.email }
        return true
    }

    override fun identify(accessToken: String): Identity? {
        val token = accessTokens[accessToken]?.takeIf { AppClock.now() < it.expiresAt } ?: return null
        return accounts[token.email]?.let { Identity(it.email, it.medicalInstitutionIds) }
    }

    override fun checkPassword(email: String, password: String): Boolean =
        accounts[key(email)]?.let { it.isActive && matches(it, password) } ?: false

    @Synchronized
    override fun removeFrom(email: String, medicalInstitutionId: Long) {
        val account = accounts[key(email)] ?: return
        store(account.copy(medicalInstitutionIds = account.medicalInstitutionIds - medicalInstitutionId))
    }

    private fun store(account: SimulatedAccount) {
        accounts[account.email] = account
        if (file != null) {
            Files.createDirectories(file.toAbsolutePath().parent)
            Files.writeString(file, json.writeValueAsString(accounts.values.toList()))
        }
    }

    private fun key(email: String) = email.lowercase()
    private fun newSecret() = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(24).also(random::nextBytes))
    private fun newCode() = random.nextInt(1_000_000).toString().padStart(6, '0')

    private fun hash(password: String, salt: String): String {
        val spec = PBEKeySpec(password.toCharArray(), salt.toByteArray(), iterations, 256)
        return HexFormat.of().formatHex(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded)
    }

    private fun matches(account: SimulatedAccount, password: String) = account.passwordHash != null &&
        MessageDigest.isEqual(account.passwordHash.toByteArray(), hash(password, account.salt).toByteArray())

    private fun isValidOtp(secret: String, otp: String): Boolean {
        val step = AppClock.now().toEpochSecond() / OTP_STEP_SECONDS
        return (step - 1..step + 1).any { otpAt(secret, it) == otp }
    }

    companion object {
        /** BR-274 */
        private const val ACCESS_TOKEN_HOURS = 1L
        private const val REFRESH_TOKEN_HOURS = 12L
        private const val FAILURES_BEFORE_LOCK = 5
        private const val MAX_LOCK_SECONDS = 900L
        private const val OTP_STEP_SECONDS = 30L

        /** HMAC-SHA-1 の出力と同じ長さ（RFC 4226 の第 4 節） */
        private const val OTP_KEY_BYTES = 20

        /** RFC 6238 の時刻によるワンタイムパスワード（6 桁） */
        fun currentOtp(secret: String): String = otpAt(secret, AppClock.now().toEpochSecond() / OTP_STEP_SECONDS)

        internal fun otpAt(secret: String, step: Long): String {
            val mac = Mac.getInstance("HmacSHA1").apply { init(SecretKeySpec(Base32.decode(secret), "HmacSHA1")) }
            val digest = mac.doFinal(ByteBuffer.allocate(Long.SIZE_BYTES).putLong(step).array())
            val offset = digest.last().toInt() and 0x0f
            val number = ByteBuffer.wrap(digest, offset, Int.SIZE_BYTES).int and Int.MAX_VALUE
            return (number % 1_000_000).toString().padStart(6, '0')
        }
    }
}
