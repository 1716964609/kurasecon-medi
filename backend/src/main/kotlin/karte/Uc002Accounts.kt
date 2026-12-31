package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.ErrorCode
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.PublicOperation
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requireDoctor
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.Occupations.checkOccupation
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq

data class StaffInput(
    val name: String,
    val kana: String? = null,
    val email: String,
    val role: StaffRole,
    val occupation: String? = null,
    val departmentId: Long? = null,
    val narcoticLicenseNumber: String? = null,
    val joinedOn: LocalDate? = null,
)

@GraphQLDescription("変更できる内容だけを持つ。メールアドレスとロールは変更できない（BR-004）")
data class StaffChange(
    val name: String,
    val kana: String? = null,
    val occupation: String? = null,
    val departmentId: Long? = null,
    val narcoticLicenseNumber: String? = null,
    val joinedOn: LocalDate? = null,
    val retiredOn: LocalDate? = null,
)

data class StaffWithPermissions(val staff: Staff, val permissions: List<StaffPermissionPermission>)

private const val INVITE = "職員の招待"

/** 選べる職種（BR-005）。医師と歯科医師は「医師」のロール、それ以外は「職員」のロールにする */
object Occupations {
    private val PHYSICIANS = listOf("医師", "歯科医師")
    private val OTHERS = listOf(
        "看護師", "准看護師", "助産師", "保健師", "看護助手", "薬剤師", "理学療法士", "作業療法士", "言語聴覚士", "視能訓練士", "診療放射線技師", "臨床検査技師", "臨床工学技士",
        "救急救命士", "管理栄養士", "栄養士", "公認心理師・臨床心理士", "精神保健福祉士", "社会福祉士", "介護福祉士", "歯科衛生士", "医療事務", "医師事務作業補助者", "診療情報管理士",
        "一般事務", "システム管理者", "その他",
    )

    fun of(role: StaffRole) = if (role == StaffRole.医師) PHYSICIANS else OTHERS

    /** まだ決めていなければ空でもよい */
    internal fun Problems.checkOccupation(occupation: String?, role: StaffRole) {
        if (occupation == null || occupation in of(role)) return
        val message = if (occupation in PHYSICIANS + OTHERS) "職種「$occupation」は、「${role.name}」のロールでは選べません。医師・歯科医師と、その他の職種の間では変更できません"
        else "職種「$occupation」は選べません。一覧から選んでください"
        check(false, "BR-005") { message }
    }
}

private val EMAIL = Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")

val Staff.employment get() = Period(joinedOn, retiredOn)

object StaffRegistry {
    fun add(input: StaffInput): Staff {
        validate {
            check(input.name.isNotBlank()) { "氏名を入力してください" }
            check(EMAIL.matches(input.email)) { "メールアドレスの形が正しくありません" }
            checkOccupation(input.occupation, input.role)
        }
        val email = input.email.lowercase()
        if (StaffTable.list { StaffTable.email eq email }.isNotEmpty()) {
            reject("このメールアドレスは、すでに使われています", "BR-007", ErrorCode.CONFLICT)
        }
        input.departmentId?.let(DepartmentTable::get)
        return StaffTable.add(
            Staff(
                medicalInstitutionId = institutionId(), departmentId = input.departmentId, name = input.name, kana = input.kana,
                email = email, role = input.role, occupation = input.occupation,
                narcoticLicenseNumber = input.narcoticLicenseNumber, joinedOn = input.joinedOn,
            ),
        )
    }

    fun permissionsOf(staffId: Long) =
        StaffPermissionTable.list { StaffPermissionTable.staffId eq staffId }.map { it.permission }
}

class AccountQuery : Query {
    @GraphQLDescription("UC-002 BR-005：そのロールで選べる職種")
    fun occupations(role: StaffRole): List<String> = Occupations.of(role)

    @GraphQLDescription("UC-002：職員と、付与された権限の一覧")
    fun staffMembers(): List<StaffWithPermissions> {
        val permissions = StaffPermissionTable.listAll().groupBy({ it.staffId }, { it.permission })
        return StaffTable.listAll().map { StaffWithPermissions(it, permissions[it.id].orEmpty()) }
    }
}

class AccountMutation(private val identityProvider: IdentityProvider) : Mutation {
    @GraphQLDescription("UC-002：職員を招待する。認証サービスが招待メールを送る")
    fun inviteStaff(input: StaffInput): Staff {
        requirePermission(INVITE)
        val staff = StaffRegistry.add(input)
        identityProvider.invite(staff.email, staff.medicalInstitutionId)
        return staff
    }

    @PublicOperation
    @GraphQLDescription("UC-002：招待された職員がパスワードを決める。ワンタイムパスワードのアプリに登録する鍵を、Base32 で返す")
    fun acceptInvitation(email: String, invitationCode: String, password: String): String {
        requireStrong(password)
        return identityProvider.acceptInvitation(email, invitationCode, password) ?: reject("招待の確認コードが正しくありません")
    }

    @PublicOperation
    @GraphQLDescription("UC-002：最初のワンタイムパスワードを確かめ、アカウントを有効にする")
    fun activateAccount(email: String, otp: String): Boolean {
        if (!identityProvider.activate(email, otp)) reject("ワンタイムパスワードが正しくありません")
        return true
    }

    @GraphQLDescription("UC-002 A1・A2：職員の内容を変える。氏名を変えると、過去の記録の表示も変わる（NFR-035 の例外）")
    fun updateStaff(staffId: Long, input: StaffChange): Staff {
        requirePermission(INVITE)
        val staff = StaffTable.lock(staffId)
        validate {
            check(input.name.isNotBlank()) { "氏名を入力してください" }
            check(Period(input.joinedOn, input.retiredOn).isOrdered) { "退職日が入職日より前です" }
            checkOccupation(input.occupation, staff.role)
        }
        input.departmentId?.let(DepartmentTable::get)
        return StaffTable.save(
            staff.copy(
                name = input.name, kana = input.kana, occupation = input.occupation, departmentId = input.departmentId,
                narcoticLicenseNumber = input.narcoticLicenseNumber, joinedOn = input.joinedOn, retiredOn = input.retiredOn,
            ),
        )
    }

    @GraphQLDescription("UC-002 A1：アカウントを削除する。ログインを止め、過去の記録は残す")
    fun deleteStaffAccount(staffId: Long): Staff {
        requirePermission(INVITE)
        if (staffId == actor().staffId) reject("自分のアカウントは削除できません")
        val staff = StaffTable.lock(staffId)
        val today = AppClock.today()
        val saved = StaffTable.save(staff.copy(retiredOn = minOf(staff.retiredOn ?: today, maxOf(today, staff.joinedOn ?: today))))
        identityProvider.removeFrom(staff.email, staff.medicalInstitutionId)
        return saved
    }

    @GraphQLDescription("UC-002：権限を付与する")
    fun grantPermission(staffId: Long, permission: StaffPermissionPermission): StaffWithPermissions {
        requirePermission(INVITE)
        // UC-013 の事前条件：定期処方の締切の権限は、医師が付与する
        if (permission == StaffPermissionPermission.定期処方締切の設定) requireDoctor("「$permission」の権限の付与", "BR-003")
        val staff = StaffTable.lock(staffId)
        if (permission !in StaffRegistry.permissionsOf(staffId)) {
            StaffPermissionTable.add(StaffPermission(0, staffId, permission, actor().staffId))
        }
        return StaffWithPermissions(staff, StaffRegistry.permissionsOf(staffId))
    }

    @GraphQLDescription("UC-002：権限を取り消す")
    fun revokePermission(staffId: Long, permission: StaffPermissionPermission): StaffWithPermissions {
        requirePermission(INVITE)
        val staff = StaffTable.lock(staffId)
        StaffPermissionTable
            .list { (StaffPermissionTable.staffId eq staffId) and (StaffPermissionTable.permission eq permission) }
            .forEach { StaffPermissionTable.remove(it.id) }
        return StaffWithPermissions(staff, StaffRegistry.permissionsOf(staffId))
    }
}

/** Cognito の標準の条件と同じにする（8 文字以上で、英大文字・英小文字・数字・記号を含む） */
internal fun requireStrong(password: String) {
    val isStrong = password.length >= 8 && password.any { it in 'A'..'Z' } && password.any { it in 'a'..'z' } &&
        password.any { it in '0'..'9' } && password.any { !it.isLetterOrDigit() }
    if (!isStrong) reject("パスワードは 8 文字以上で、英大文字、英小文字、数字、記号を含めてください")
}
