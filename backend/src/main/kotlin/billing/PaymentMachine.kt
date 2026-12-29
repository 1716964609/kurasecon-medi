package com.sunlightjetrans.henrypoc.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.sunlightjetrans.henrypoc.common.AppClock
import com.sunlightjetrans.henrypoc.common.institutionId
import com.sunlightjetrans.henrypoc.common.reject
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.concurrent.ConcurrentHashMap

data class PaymentMachineRequest(val invoiceId: Long, val patientNumber: String, val patientName: String, val amount: BigDecimal)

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

    /** 結果を保存したので、同じ結果を二度と返さない */
    fun acknowledge(invoiceId: Long)
}

/** 本物には接続せず、受け取った依頼を覚えておく（C-003） */
class SimulatedPaymentMachine : PaymentMachine {
    private class State {
        @Volatile var isAvailable = true
        val requests = ConcurrentHashMap<Long, PaymentMachineRequest>()
        val payments = ConcurrentHashMap<Long, PaymentMachineResult.Paid>()
    }

    private val states = ConcurrentHashMap<Long, State>()
    private fun state(id: Long = institutionId()) = states.computeIfAbsent(id) { State() }

    fun reset() = states.clear()

    fun setAvailable(isAvailable: Boolean) { state().isAvailable = isAvailable }

    fun pay(invoiceId: Long, amount: BigDecimal?) {
        val request = state().requests[invoiceId] ?: reject("精算機に、この請求が届いていません")
        state().payments[invoiceId] = PaymentMachineResult.Paid(amount ?: request.amount, AppClock.now())
    }

    override fun send(request: PaymentMachineRequest): Boolean {
        if (!state().isAvailable) return false
        state().requests[request.invoiceId] = request
        return true
    }

    override fun resultOf(invoiceId: Long): PaymentMachineResult =
        state().payments[invoiceId] ?: if (state().requests.containsKey(invoiceId)) PaymentMachineResult.Waiting else PaymentMachineResult.NotRequested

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
