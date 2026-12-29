// 院内マスターの表（docs/entity-model.md）
package com.sunlightjetrans.henrypoc.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.henrypoc.common.RecordTable
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder

@GraphQLDescription("支払方法（現金、クレジットカード、振込など）。")
data class PaymentMethod(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("名称") val name: String,
    @GraphQLDescription("順序") val sortOrder: Int,
    @GraphQLDescription("外来の初期値かどうか") val isDefaultOutpatient: Boolean,
    @GraphQLDescription("入院の初期値かどうか") val isDefaultInpatient: Boolean,
)

object PaymentMethodTable : RecordTable<PaymentMethod>("payment_method", "支払方法") {
    val medicalInstitutionId = long("medical_institution_id")
    val name = varchar("name", 50)
    val sortOrder = integer("sort_order")
    val isDefaultOutpatient = bool("is_default_outpatient")
    val isDefaultInpatient = bool("is_default_inpatient")

    override fun idOf(record: PaymentMethod) = record.id
    override fun read(row: ResultRow) = PaymentMethod(
        row[id],
        row[medicalInstitutionId],
        row[name],
        row[sortOrder],
        row[isDefaultOutpatient],
        row[isDefaultInpatient],
    )
    override fun write(to: UpdateBuilder<*>, record: PaymentMethod) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[name] = record.name
        to[sortOrder] = record.sortOrder
        to[isDefaultOutpatient] = record.isDefaultOutpatient
        to[isDefaultInpatient] = record.isDefaultInpatient
    }
}
