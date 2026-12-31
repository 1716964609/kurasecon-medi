package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.math.BigDecimal
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder

@GraphQLDescription("健康保険の一部負担金のうち、患者の代わりに保険会社が払う分。会計か入院の請求を確定したときの額を残す（BR-353、Q-365）。")
data class InsurerCopayment(
    val id: Long = 0,
    @GraphQLDescription("患者への請求。保険会社が払う分は、患者の請求額には入らない") val invoiceId: Long,
    @GraphQLDescription("支払方法の期間") val accidentPaymentRouteId: Long,
    @GraphQLDescription("一部負担金。入院では、食事の標準負担額を含む") val amount: BigDecimal,
)

object InsurerCopaymentTable : RecordTable<InsurerCopayment>("insurer_copayment", "健康保険の一部負担金のうち、患者の代わりに保険会社が払う分") {
    val invoiceId = long("invoice_id")
    val accidentPaymentRouteId = long("accident_payment_route_id")
    val amount = decimal("amount", 10, 2)

    override fun idOf(record: InsurerCopayment) = record.id
    override fun read(row: ResultRow) = InsurerCopayment(
        row[id],
        row[invoiceId],
        row[accidentPaymentRouteId],
        row[amount],
    )
    override fun write(to: UpdateBuilder<*>, record: InsurerCopayment) {
        to[invoiceId] = record.invoiceId
        to[accidentPaymentRouteId] = record.accidentPaymentRouteId
        to[amount] = record.amount
    }
}
