package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.reject
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.concurrent.ConcurrentHashMap

data class PaymentMachineRequest(val invoiceId: Long, val patientNumber: String, val patientName: String, val amount: BigDecimal)

/** 精算機に送って、まだ結果を保存していない依頼 */
class PendingMachineRequest(val request: PaymentMachineRequest, val sentAt: OffsetDateTime, val paid: PaymentMachineResult.Paid?)

sealed interface PaymentMachineResult {
    data class Paid(val amount: BigDecimal, val paidAt: OffsetDateTime) : PaymentMachineResult

    /** 患者がまだ支払っていない */
    data object Waiting : PaymentMachineResult
    data object NotRequested : PaymentMachineResult
}

/** 自動精算機。患者と金額を送り、支払結果を受け取る */
interface PaymentMachine {
    /** 受け付けられなければ false */
    fun send(request: PaymentMachineRequest): Boolean
    fun resultOf(invoiceId: Long): PaymentMachineResult

    /** 結果をまだ保存していない依頼 */
    fun pending(): List<PendingMachineRequest>

    /** まだ支払っていない依頼を取り消す。患者は、もう支払えない。送っていなければ何もしない。支払い済みなら、取り消さずに false */
    fun cancel(invoiceId: Long): Boolean

    /** 結果を保存したので、同じ結果を二度と返さない */
    fun acknowledge(invoiceId: Long)
}

/** 窓口で全額を受け取る前に、精算機の依頼を取り消す。二重に受け取らないためである（BR-488） */
fun PaymentMachine.withdraw(invoiceId: Long) {
    if (!cancel(invoiceId)) reject("患者が自動精算機で支払っています。先に、精算機の結果を受け取ってください", "BR-488")
}

/** 本物には接続せず、受け取った依頼を覚えておく（C-003） */
class SimulatedPaymentMachine : PaymentMachine {
    private class State {
        @Volatile var isAvailable = true
        val requests = ConcurrentHashMap<Long, Pair<PaymentMachineRequest, OffsetDateTime>>()
        val payments = ConcurrentHashMap<Long, PaymentMachineResult.Paid>()
    }

    private val states = ConcurrentHashMap<Long, State>()
    private fun state(id: Long = institutionId()) = states.computeIfAbsent(id) { State() }

    fun reset() = states.clear()

    fun setAvailable(isAvailable: Boolean) { state().isAvailable = isAvailable }
    fun isAvailable(): Boolean = state().isAvailable

    /** 支払いと取消が重なっても、どちらか一方だけが通るようにする */
    fun pay(invoiceId: Long, amount: BigDecimal?) = state().let { state ->
        synchronized(state) {
            val request = state.requests[invoiceId] ?: reject("精算機に、この請求が届いていません")
            state.payments[invoiceId] = PaymentMachineResult.Paid(amount ?: request.first.amount, AppClock.now())
        }
    }

    override fun cancel(invoiceId: Long): Boolean = state().let { state ->
        synchronized(state) {
            (!state.payments.containsKey(invoiceId)).also { if (it) state.requests.remove(invoiceId) }
        }
    }

    override fun send(request: PaymentMachineRequest): Boolean {
        if (!state().isAvailable) return false
        state().requests[request.invoiceId] = request to AppClock.now()
        return true
    }

    override fun resultOf(invoiceId: Long): PaymentMachineResult =
        state().payments[invoiceId] ?: if (state().requests.containsKey(invoiceId)) PaymentMachineResult.Waiting else PaymentMachineResult.NotRequested

    override fun pending(): List<PendingMachineRequest> = state().let { state -> state.requests.values.map { (request, sentAt) -> PendingMachineRequest(request, sentAt, state.payments[request.invoiceId]) } }

    /** トランザクションが終わった後にも呼ばれるので、医療機関を調べ直さない。請求の番号は、すべての医療機関で重ならない */
    override fun acknowledge(invoiceId: Long) = states.values.forEach {
        it.requests.remove(invoiceId)
        it.payments.remove(invoiceId)
    }
}

class PaymentMachineSimulatorMutation(private val simulator: SimulatedPaymentMachine) : Mutation {
    @GraphQLDescription("シミュレーター：患者が精算機で支払う。金額を省けば、送られた額をすべて支払う")
    fun payAtSimulatedMachine(invoiceId: Long, amount: BigDecimal? = null): Boolean {
        simulator.pay(invoiceId, amount)
        return true
    }

    @GraphQLDescription("シミュレーター：自動精算機の故障と復旧")
    fun setSimulatedPaymentMachine(isAvailable: Boolean): Boolean {
        simulator.setAvailable(isAvailable)
        return isAvailable
    }
}
