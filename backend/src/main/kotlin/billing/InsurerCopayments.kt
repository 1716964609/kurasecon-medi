package com.sunlightjetrans.kurasecon.medi.billing

import java.math.BigDecimal
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList

/** 保険会社が患者の代わりに払う一部負担金。会計か入院の請求を確定したときに残す（BR-353） */
object InsurerCopayments {
    fun of(invoiceIds: Collection<Long>): Map<Long, List<InsurerCopayment>> =
        if (invoiceIds.isEmpty()) emptyMap() else InsurerCopaymentTable.list { InsurerCopaymentTable.invoiceId inList invoiceIds }.groupBy { it.invoiceId }

    private fun amountsOf(charges: List<AccidentCharge>): Map<Long, BigDecimal> =
        charges.filter { it.copayment != null }.groupBy({ it.paymentRouteId!! }, { it.copayment!! }).mapValues { it.value.fold(BigDecimal.ZERO, BigDecimal::add) }

    fun differs(invoice: Invoice, charges: List<AccidentCharge>): Boolean {
        val saved = InsurerCopaymentTable.list { InsurerCopaymentTable.invoiceId eq invoice.id }.associate { it.accidentPaymentRouteId to it.amount.stripTrailingZeros() }
        return saved != amountsOf(charges).mapValues { it.value.stripTrailingZeros() }
    }

    fun save(invoice: Invoice, charges: List<AccidentCharge>) {
        if (!differs(invoice, charges)) return
        InsurerCopaymentTable.list { InsurerCopaymentTable.invoiceId eq invoice.id }.forEach { InsurerCopaymentTable.remove(it.id) }
        InsurerCopaymentTable.addAll(amountsOf(charges).map { (routeId, amount) -> InsurerCopayment(0, invoice.id, routeId, amount) })
        AccidentStatements.review(invoice.patientId)
    }
}
