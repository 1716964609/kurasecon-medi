package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.Csv
import com.sunlightjetrans.kurasecon.medi.common.CsvImportResult
import com.sunlightjetrans.kurasecon.medi.common.CsvRow
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.VersionedMaster
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.karte.MASTER_EDIT
import java.time.LocalDate

data class PaymentMethodInput(
    val name: String,
    val sortOrder: Int,
    @GraphQLDescription("外来で最初に選ばれるか") val isDefaultOutpatient: Boolean = false,
    @GraphQLDescription("入院で最初に選ばれるか") val isDefaultInpatient: Boolean = false,
    val validFrom: LocalDate? = null,
    val validTo: LocalDate? = null,
) {
    internal fun toRecord() = PaymentMethod(0, institutionId(), name, sortOrder, isDefaultOutpatient, isDefaultInpatient, validFrom, validTo)

    internal companion object {
        val HEADERS = listOf("名称", "順序")
        fun from(row: CsvRow) = PaymentMethodInput(
            row.required("名称"), row.int("順序") ?: 1, row.flag("外来の初期値"), row.flag("入院の初期値"), row.date("開始日"), row.date("終了日"),
        )
    }
}

val paymentMethodMaster = VersionedMaster(
    PaymentMethodTable, { it.name }, { Period(it.validFrom, it.validTo) }, { r, p -> r.copy(validFrom = p.from, validTo = p.to) },
)

class PaymentMethodQuery : Query {
    @GraphQLDescription("UC-010：支払方法。その日（省けば今日）に使えるものだけを返す")
    fun paymentMethods(on: LocalDate? = null, includesAll: Boolean = false): List<PaymentMethod> = paymentMethodMaster.list(on, includesAll).sortedBy { it.sortOrder }
}

class PaymentMethodMutation : Mutation {
    @GraphQLDescription("UC-010：支払方法を登録する")
    fun registerPaymentMethod(input: PaymentMethodInput): PaymentMethod {
        requirePermission(MASTER_EDIT)
        return paymentMethodMaster.register(input.toRecord())
    }

    @GraphQLDescription("UC-010 BR-018：支払方法の内容を、適用日から変える。過去の記録は当時の内容のまま")
    fun changePaymentMethod(id: Long, effectiveFrom: LocalDate, input: PaymentMethodInput): PaymentMethod {
        requirePermission(MASTER_EDIT)
        return paymentMethodMaster.change(id, effectiveFrom, input.toRecord())
    }

    @GraphQLDescription("UC-010：支払方法の使用を終える。終了日までは使える")
    fun endPaymentMethod(id: Long, lastDay: LocalDate): PaymentMethod {
        requirePermission(MASTER_EDIT)
        return paymentMethodMaster.end(id, lastDay)
    }

    @GraphQLDescription("UC-010 A1：支払方法を CSV でまとめて登録し、登録できない行を一覧にする。isCheckOnly なら検査だけを行う")
    fun importPaymentMethods(csv: String, isCheckOnly: Boolean = false): CsvImportResult {
        requirePermission(MASTER_EDIT)
        return Csv.import(csv, PaymentMethodInput.HEADERS, isCheckOnly) { paymentMethodMaster.register(PaymentMethodInput.from(it).toRecord()) }
    }
}
