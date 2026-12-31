package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import java.security.SecureRandom

/** 医師の HPKI 認証（C-011） */
interface HpkiAuthenticator {
    /** 暗証番号は保存せず、記録にも出さない */
    fun verify(staffId: Long, pin: String): Boolean
}

/** 管理サービスに送る内容 */
class PrescriptionRegistration(val sheet: PrescriptionSheet, val medicines: List<RpItemView>, val isElectronic: Boolean)

sealed interface RegistrationResult {
    class Registered(val exchangeNumber: String) : RegistrationResult

    /** 登録できない薬を含む */
    class Unsupported(val medicineNames: List<String>) : RegistrationResult

    /** 登録の途中で、医師が取り消した */
    data object Interrupted : RegistrationResult
    class Failed(val cause: String) : RegistrationResult
}

/** 電子処方箋管理サービス */
interface ElectronicPrescriptionService {
    fun register(registration: PrescriptionRegistration): RegistrationResult

    /** 取り消せなければ、その理由を返す */
    fun cancel(exchangeNumber: String): String?
}

/** アプリの中の代わりの実装（C-003）。空でない暗証番号なら通す */
class SimulatedHpkiAuthenticator : HpkiAuthenticator {
    override fun verify(staffId: Long, pin: String): Boolean = pin.isNotBlank()
}

/** アプリの中の代わりの実装（C-003）。外部には何も送らない。失敗などは、テストで設定する */
class SimulatedElectronicPrescriptionService : ElectronicPrescriptionService {
    private val random = SecureRandom()

    /** 登録できない薬の医薬品コード */
    var unsupportedCodes = emptySet<String>()
    var failure: String? = null
    var isInterrupted = false
    var cancelFailure: String? = null

    /** 画面から故障させた医療機関 */
    private val unavailable: MutableSet<Long> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    fun setAvailable(isAvailable: Boolean) {
        if (isAvailable) unavailable -= institutionId() else unavailable += institutionId()
    }

    fun isAvailable(): Boolean = institutionId() !in unavailable

    /** 薬局が受け取れる引換番号 */
    val registered: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    fun reset() {
        unsupportedCodes = emptySet()
        failure = null
        isInterrupted = false
        cancelFailure = null
        registered.clear()
        unavailable.clear()
    }

    override fun register(registration: PrescriptionRegistration): RegistrationResult {
        val unsupported = registration.medicines.filter { it.code in unsupportedCodes }.map { it.name }.distinct()
        return when {
            !isAvailable() -> RegistrationResult.Failed(NO_ANSWER)
            isInterrupted -> RegistrationResult.Interrupted
            unsupported.isNotEmpty() -> RegistrationResult.Unsupported(unsupported)
            else -> failure?.let(RegistrationResult::Failed) ?: RegistrationResult.Registered(newNumber())
        }
    }

    private fun newNumber(): String = generateSequence { "%06d".format(random.nextInt(1_000_000)) }.first(registered::add)

    override fun cancel(exchangeNumber: String): String? = NO_ANSWER.takeUnless { isAvailable() } ?: cancelFailure ?: null.also { registered -= exchangeNumber }

    private companion object {
        const val NO_ANSWER = "電子処方箋管理サービスから応答がありません"
    }
}

class PrescriptionServiceSimulatorMutation(private val simulator: SimulatedElectronicPrescriptionService) : Mutation {
    @GraphQLDescription("シミュレーター：電子処方箋管理サービスの故障と復旧。故障の間は、処方箋の登録と取消が失敗する")
    fun setSimulatedPrescriptionService(isAvailable: Boolean): Boolean {
        simulator.setAvailable(isAvailable)
        return isAvailable
    }
}
