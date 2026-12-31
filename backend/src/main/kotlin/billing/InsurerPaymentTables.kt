package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

@GraphQLDescription("保険会社からの 1 回の入金。")
data class InsurerPayment(
    val id: Long = 0,
    @GraphQLDescription("保険会社") val autoInsurerId: Long,
    @GraphQLDescription("入金日") val paidOn: LocalDate,
    @GraphQLDescription("金額。取消のときはマイナス") val amount: BigDecimal,
    @GraphQLDescription("振込の名義") val transferName: String? = null,
    @GraphQLDescription("取り消した入金。取消のマイナスの入金だけが持つ") val canceledPaymentId: Long? = null,
    @GraphQLDescription("登録した職員") val registeredBy: Long,
    @GraphQLDescription("登録した日時") val registeredAt: OffsetDateTime,
)

object InsurerPaymentTable : RecordTable<InsurerPayment>("insurer_payment", "保険会社からの 1 回の入金") {
    val autoInsurerId = long("auto_insurer_id")
    val paidOn = date("paid_on")
    val amount = decimal("amount", 12, 0)
    val transferName = varchar("transfer_name", 200).nullable()
    val canceledPaymentId = long("canceled_payment_id").nullable()
    val registeredBy = long("registered_by")
    val registeredAt = timestampWithTimeZone("registered_at")

    override fun idOf(record: InsurerPayment) = record.id
    override fun read(row: ResultRow) = InsurerPayment(
        row[id],
        row[autoInsurerId],
        row[paidOn],
        row[amount],
        row[transferName],
        row[canceledPaymentId],
        row[registeredBy],
        row[registeredAt],
    )
    override fun write(to: UpdateBuilder<*>, record: InsurerPayment) {
        to[autoInsurerId] = record.autoInsurerId
        to[paidOn] = record.paidOn
        to[amount] = record.amount
        to[transferName] = record.transferName
        to[canceledPaymentId] = record.canceledPaymentId
        to[registeredBy] = record.registeredBy
        to[registeredAt] = record.registeredAt
    }
}

@GraphQLDescription("入金を明細書に割り当てた額。")
data class InsurerPaymentAllocation(
    val id: Long = 0,
    @GraphQLDescription("入金") val insurerPaymentId: Long,
    @GraphQLDescription("明細書") val accidentStatementId: Long,
    @GraphQLDescription("割り当てた額") val amount: BigDecimal,
)

object InsurerPaymentAllocationTable : RecordTable<InsurerPaymentAllocation>("insurer_payment_allocation", "入金を明細書に割り当てた額") {
    val insurerPaymentId = long("insurer_payment_id")
    val accidentStatementId = long("accident_statement_id")
    val amount = decimal("amount", 12, 0)

    override fun idOf(record: InsurerPaymentAllocation) = record.id
    override fun read(row: ResultRow) = InsurerPaymentAllocation(
        row[id],
        row[insurerPaymentId],
        row[accidentStatementId],
        row[amount],
    )
    override fun write(to: UpdateBuilder<*>, record: InsurerPaymentAllocation) {
        to[insurerPaymentId] = record.insurerPaymentId
        to[accidentStatementId] = record.accidentStatementId
        to[amount] = record.amount
    }
}
