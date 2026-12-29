package com.sunlightjetrans.henrypoc.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.henrypoc.common.AppClock
import com.sunlightjetrans.henrypoc.common.Period
import com.sunlightjetrans.henrypoc.common.institutionId
import com.sunlightjetrans.henrypoc.common.isValidOn
import com.sunlightjetrans.henrypoc.common.reject
import com.sunlightjetrans.henrypoc.common.requirePermission
import com.sunlightjetrans.henrypoc.common.validate
import com.sunlightjetrans.henrypoc.karte.MASTER_EDIT
import com.sunlightjetrans.henrypoc.karte.Ward
import com.sunlightjetrans.henrypoc.karte.WardCensus
import com.sunlightjetrans.henrypoc.karte.WardTable
import java.time.LocalDate
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq

@GraphQLDescription("すでに受理されている届出")
data class AcceptedStandardInput(
    val name: String,
    val notation: String? = null,
    val wardId: Long? = null,
    @GraphQLDescription("看護配置の区分。7 対 1 なら 7") val nursingRatio: Int? = null,
    @GraphQLDescription("看護必要度の評価票の種類") val nursingNeedType: FacilityStandardNursingNeedType? = null,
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
        val added = FacilityStandardTable.add(
            FacilityStandard(
                0, institutionId(), input.wardId, input.name.trim(), input.notation?.ifBlank { null }, input.nursingRatio, input.nursingNeedType, input.acceptanceNumber.trim(), input.acceptedOn,
                FacilityStandardStatus.受理, input.transitionalUntil, null, null, input.validFrom, input.validTo,
            ),
        )
        FacilityTasks.prepare(AppClock.today())
        return added
    }

    /** その日に算定できる届出。算定を止めている月のものは含まない */
    fun acceptedOn(date: LocalDate): List<FacilityStandard> = FacilityStandardTable.list {
        (FacilityStandardTable.status eq FacilityStandardStatus.受理) and isValidOn(FacilityStandardTable.validFrom, FacilityStandardTable.validTo, date)
    }.filterNot { it.isSuspendedOn(date) }.sortedByDescending { it.validFrom }

    /** その日に算定できる、病棟の届出 */
    fun acceptedOn(wardIds: List<Long>, date: LocalDate): List<FacilityStandard> = acceptedOn(date).filter { it.wardId in wardIds }

    private fun FacilityStandard.isSuspendedOn(date: LocalDate): Boolean {
        val month = YearMonth.from(date).toString()
        return suspendedFrom != null && suspendedFrom <= month && (suspendedTo == null || month <= suspendedTo)
    }

    fun nursingRatioOn(wardIds: List<Long>, date: LocalDate): Int? = acceptedOn(wardIds, date).firstNotNullOfOrNull { it.nursingRatio }

    fun nursingNeedTypeOn(wardIds: List<Long>, date: LocalDate): FacilityStandardNursingNeedType? = acceptedOn(wardIds, date).firstNotNullOfOrNull { it.nursingNeedType }

    /** BR-138：切り替えた日から、新しい 1 件にする */
    fun changeNursingNeedType(ward: Ward, type: FacilityStandardNursingNeedType, from: LocalDate): FacilityStandard {
        if (from.dayOfMonth != 1 || (from.monthValue != 4 && from.monthValue != 10)) reject("Ⅰ と Ⅱ の切り替えは、4 月 1 日か 10 月 1 日からにしてください", "BR-138")
        val found = acceptedOn(WardCensus.sameWards(ward).map { it.id }, from).firstOrNull { it.nursingNeedType != null || it.nursingRatio != null } ?: reject("${ward.name}の届出が、施設基準の台帳にありません")
        val old = FacilityStandardTable.lock(found.id)
        if (old.nursingNeedType == type) reject("すでに $type で評価しています")
        if (old.validFrom >= from) return FacilityStandardTable.save(old.copy(nursingNeedType = type))
        FacilityStandardTable.overwrite(old.copy(validTo = from.minusDays(1)))
        return FacilityStandardTable.add(old.copy(id = 0, nursingNeedType = type, validFrom = from))
    }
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
