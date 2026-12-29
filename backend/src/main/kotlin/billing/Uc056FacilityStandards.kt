package com.sunlightjetrans.henrypoc.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.henrypoc.common.Period
import com.sunlightjetrans.henrypoc.common.institutionId
import com.sunlightjetrans.henrypoc.common.requirePermission
import com.sunlightjetrans.henrypoc.common.validate
import com.sunlightjetrans.henrypoc.karte.MASTER_EDIT
import com.sunlightjetrans.henrypoc.karte.WardTable
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList

@GraphQLDescription("すでに受理されている届出")
data class AcceptedStandardInput(
    val name: String,
    val notation: String? = null,
    val wardId: Long? = null,
    @GraphQLDescription("看護配置の区分。7 対 1 なら 7") val nursingRatio: Int? = null,
    val acceptanceNumber: String,
    val acceptedOn: LocalDate,
    val validFrom: LocalDate,
    val validTo: LocalDate? = null,
    val transitionalUntil: LocalDate? = null,
)

object FacilityStandards {
    fun addAccepted(input: AcceptedStandardInput): FacilityStandard {
        validate {
            check(input.name.isNotBlank()) { "施設基準の名称を入力してください" }
            check(input.acceptanceNumber.isNotBlank()) { "受理番号を入力してください" }
            check(Period(input.validFrom, input.validTo).isOrdered) { "終了日が開始日より前です" }
            check(input.nursingRatio == null || input.nursingRatio in 1..30) { "看護配置の区分は 1～30 で入力してください" }
        }
        input.wardId?.let(WardTable::get)
        return FacilityStandardTable.add(
            FacilityStandard(
                0, institutionId(), input.wardId, input.name.trim(), input.notation?.ifBlank { null }, input.nursingRatio, input.acceptanceNumber.trim(), input.acceptedOn,
                FacilityStandardStatus.受理, input.transitionalUntil, null, null, input.validFrom, input.validTo,
            ),
        )
    }

    /** その日に有効な、病棟の看護配置 */
    fun nursingRatioOn(wardIds: List<Long>, date: LocalDate): Int? = FacilityStandardTable.list {
        (FacilityStandardTable.wardId inList wardIds) and (FacilityStandardTable.status eq FacilityStandardStatus.受理)
    }.filter { it.nursingRatio != null && date in Period(it.validFrom, it.validTo) }.maxByOrNull { it.validFrom }?.nursingRatio
}

class FacilityStandardQuery : Query {
    @GraphQLDescription("UC-056：施設基準の届出の台帳")
    fun facilityStandards(): List<FacilityStandard> = FacilityStandardTable.listAll()
}

class FacilityStandardMutation : Mutation {
    @GraphQLDescription("UC-056：導入する前から受理されている届出を、台帳に入れる")
    fun registerAcceptedStandard(input: AcceptedStandardInput): FacilityStandard {
        requirePermission(MASTER_EDIT)
        return FacilityStandards.addAccepted(input)
    }
}
