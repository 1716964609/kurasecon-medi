package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.Actor
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Authenticator
import com.sunlightjetrans.kurasecon.medi.common.ErrorCode
import com.sunlightjetrans.kurasecon.medi.common.PublicOperation
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.withInstitution
import org.jetbrains.exposed.v1.core.eq

data class LoginResult(
    @GraphQLDescription("以後のリクエストの Authorization ヘッダーに付ける。1 時間で切れる（BR-274）") val accessToken: String,
    @GraphQLDescription("更新用のトークン。refreshLogin と logout に渡す。ログインから 12 時間で切れ、更新しても延びない（BR-274）") val refreshToken: String,
    @GraphQLDescription("働ける医療機関。選んだ番号を X-Medical-Institution-Id ヘッダーに付ける")
    val medicalInstitutions: List<MedicalInstitution>,
) {
    override fun toString() = "LoginResult" // トークンをログに出さない
}

data class LoginRefresh(@GraphQLDescription("新しいアクセストークン。1 時間で切れる。更新用のトークンは、前と同じものを使い続ける") val accessToken: String) {
    override fun toString() = "LoginRefresh" // トークンをログに出さない
}

data class Home(val staff: Staff, val medicalInstitution: MedicalInstitution, val permissions: List<StaffPermissionPermission>)

/** 毎回、在籍期間を確かめる。退職は次のリクエストから反映される（BR-006 の 3 時間より早い） */
class StaffAuthenticator(private val identityProvider: IdentityProvider) : Authenticator {
    override fun authenticate(accessToken: String?, medicalInstitutionId: Long?): Actor? {
        if (accessToken == null) return null
        val identity = identityProvider.identify(accessToken)
            ?: reject("ログインの期限が切れています", code = ErrorCode.UNAUTHENTICATED)
        val institutionId = medicalInstitutionId ?: return null
        if (institutionId !in identity.medicalInstitutionIds) reject("この医療機関には所属していません", code = ErrorCode.FORBIDDEN)
        return withInstitution(institutionId) {
            val staff = employedStaff(identity.email)
                ?: reject("在籍期間の外なので、ログインできません", code = ErrorCode.UNAUTHENTICATED)
            Actor(
                staff.id, institutionId, staff.email, staff.role == StaffRole.医師, staff.occupation,
                StaffRegistry.permissionsOf(staff.id).map { it.name }.toSet(),
            )
        }
    }
}

private fun employedStaff(email: String): Staff? =
    StaffTable.list { StaffTable.email eq email }.singleOrNull()?.takeIf { AppClock.today() in it.employment }

class LoginMutation(private val identityProvider: IdentityProvider) : Mutation {
    @PublicOperation
    @GraphQLDescription("UC-003：メールアドレス、パスワード、ワンタイムパスワードでログインする")
    fun login(email: String, password: String, otp: String): LoginResult {
        val signIn = when (val result = identityProvider.signIn(email, password, otp)) {
            is SignIn.Succeeded -> result
            is SignIn.Locked -> reject("続けて間違えたため、${result.until.toLocalTime().withNano(0)} までロックしています", code = ErrorCode.UNAUTHENTICATED)
            SignIn.Failed -> reject("メールアドレス、パスワード、ワンタイムパスワードのどれかが正しくありません", "BR-008", ErrorCode.UNAUTHENTICATED)
        }
        return LoginResult(signIn.accessToken, signIn.refreshToken, workplacesOf(signIn.identity))
    }

    /** いま働ける医療機関。一つもなければ断る（A3） */
    private fun workplacesOf(identity: Identity): List<MedicalInstitution> {
        val institutions = identity.medicalInstitutionIds.sorted().mapNotNull { id ->
            withInstitution(id) { employedStaff(identity.email)?.let { MedicalInstitutionTable.get(id) } }
        }
        if (institutions.isEmpty()) reject("在籍期間の外なので、ログインできません", code = ErrorCode.UNAUTHENTICATED)
        return institutions
    }

    @PublicOperation
    @GraphQLDescription("UC-003 A4：更新用のトークンで、アクセストークンを新しくする。前のアクセストークンが切れていても使える（BR-274）")
    fun refreshLogin(refreshToken: String): LoginRefresh {
        val refreshed = identityProvider.refresh(refreshToken) ?: reject("ログインの期限が切れています。もう一度ログインしてください", "BR-274", ErrorCode.UNAUTHENTICATED)
        workplacesOf(refreshed.identity)
        return LoginRefresh(refreshed.accessToken)
    }

    @PublicOperation
    @GraphQLDescription("UC-003 A5：ログアウトする。更新用のトークンと、そこから作ったアクセストークンを使えなくする。すでに使えないトークンでも true を返す")
    fun logout(refreshToken: String): Boolean {
        identityProvider.signOut(refreshToken)
        return true
    }

    @PublicOperation
    @GraphQLDescription("UC-003 A2：パスワードを再設定するための確認コードを送る。アカウントがなくても同じ答えを返す")
    fun requestPasswordReset(email: String): Boolean {
        identityProvider.requestPasswordReset(email)
        return true
    }

    @PublicOperation
    @GraphQLDescription("UC-003 A2：パスワードを再設定する。それまでのトークンは、すべて使えなくなる（BR-274）")
    fun resetPassword(email: String, code: String, password: String): Boolean {
        requireStrong(password)
        if (!identityProvider.resetPassword(email, code, password)) reject("確認コードが正しくありません")
        return true
    }
}

class LoginQuery : Query {
    @GraphQLDescription("UC-003：ホーム画面。ログイン中の本人と、選んだ医療機関")
    fun home() = Home(
        StaffTable.get(actor().staffId),
        MedicalInstitutionTable.get(actor().medicalInstitutionId),
        StaffRegistry.permissionsOf(actor().staffId),
    )
}
