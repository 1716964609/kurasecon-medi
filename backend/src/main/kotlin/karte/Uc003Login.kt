package com.sunlightjetrans.henrypoc.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.henrypoc.common.Actor
import com.sunlightjetrans.henrypoc.common.AppClock
import com.sunlightjetrans.henrypoc.common.Authenticator
import com.sunlightjetrans.henrypoc.common.ErrorCode
import com.sunlightjetrans.henrypoc.common.PublicOperation
import com.sunlightjetrans.henrypoc.common.actor
import com.sunlightjetrans.henrypoc.common.reject
import com.sunlightjetrans.henrypoc.common.withInstitution
import org.jetbrains.exposed.v1.core.eq

data class LoginResult(
    @GraphQLDescription("以後のリクエストの Authorization ヘッダーに付ける") val accessToken: String,
    @GraphQLDescription("働ける医療機関。選んだ番号を X-Medical-Institution-Id ヘッダーに付ける")
    val medicalInstitutions: List<MedicalInstitution>,
)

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
        val institutions = signIn.identity.medicalInstitutionIds.sorted().mapNotNull { id ->
            withInstitution(id) { employedStaff(signIn.identity.email)?.let { MedicalInstitutionTable.get(id) } }
        }
        if (institutions.isEmpty()) reject("在籍期間の外なので、ログインできません", code = ErrorCode.UNAUTHENTICATED)
        return LoginResult(signIn.accessToken, institutions)
    }

    @PublicOperation
    @GraphQLDescription("UC-003 A2：パスワードを再設定するための確認コードを送る。アカウントがなくても同じ答えを返す")
    fun requestPasswordReset(email: String): Boolean {
        identityProvider.requestPasswordReset(email)
        return true
    }

    @PublicOperation
    @GraphQLDescription("UC-003 A2：パスワードを再設定する")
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
