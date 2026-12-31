package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombination
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationSubsidyTable
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationTable
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinations
import com.sunlightjetrans.kurasecon.medi.karte.PatientHealthInsurance
import com.sunlightjetrans.kurasecon.medi.karte.PatientHealthInsuranceTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientPublicSubsidyTable
import org.jetbrains.exposed.v1.core.inList

/** 受付ごとに、会計で使った保険組合せ。会計は後ろのモジュールにあるので、billing が実装する（C-002） */
fun interface AccountedInsurance {
    /** 会計がないか、保険診療の分の組合せが一つに決まらない受付は、含めない */
    fun of(sessionIds: Collection<Long>): Map<Long, Long>
}

@GraphQLDescription("処方箋に印字する公費（BR-086）")
data class PrescriptionSubsidy(@GraphQLDescription("負担者番号") val payerNumber: String, @GraphQLDescription("受給者番号") val recipientNumber: String?) {
    /** 番号をログに出さない */
    override fun toString() = "PrescriptionSubsidy"
}

/** 処方日に使った保険組合せと、その部品 */
class PrescriptionInsurance(val combination: InsuranceCombination?, val health: PatientHealthInsurance?, val subsidies: List<PrescriptionSubsidy>)

object PrescriptionInsurances {
    /** オーダーで選んだもの、会計で使ったもの、会計の初期値（入院では入院の保険）の順に決める */
    fun of(orders: List<Order>, accounted: AccountedInsurance): Map<Long, PrescriptionInsurance> {
        val open = orders.filter { it.insuranceCombinationId == null }
        val used = accounted.of(open.mapNotNull { it.sessionId }.toSet())
        val stays = Hospitalizations.insurancesOf(open.mapNotNull { it.hospitalizationId }.toSet())
        val defaults = open.filter { it.hospitalizationId == null && it.sessionId !in used }.map { it.patientId to it.startDate!! }.distinct()
            .associateWith { (patient, date) -> InsuranceCombinations.defaultOf(InsuranceCombinations.usable(InsuranceCombinations.of(patient), date))?.record?.id }
        val chosen = orders.associate { order ->
            order.id to (
                order.insuranceCombinationId
                    ?: if (order.hospitalizationId != null) with(Hospitalizations) { stays[order.hospitalizationId].orEmpty().currentOn(order.startDate!!) }?.insuranceCombinationId
                    else used[order.sessionId] ?: defaults[order.patientId to order.startDate!!]
                )
        }
        val ids = chosen.values.filterNotNull().toSet()
        val combinations = InsuranceCombinationTable.listByIds(ids)
        val insurances = PatientHealthInsuranceTable.listByIds(combinations.values.mapNotNull { it.patientHealthInsuranceId }.toSet())
        val links = InsuranceCombinationSubsidyTable.list { InsuranceCombinationSubsidyTable.insuranceCombinationId inList ids }.sortedBy { it.priority }.groupBy { it.insuranceCombinationId }
        val subsidies = PatientPublicSubsidyTable.listByIds(links.values.flatten().map { it.patientPublicSubsidyId }.toSet())
        return chosen.mapValues { (_, id) ->
            val combination = combinations[id]
            // 自賠責、労災、自費の組合せには、医療保険も公費も入っていない（BR-364）
            PrescriptionInsurance(combination, combination?.patientHealthInsuranceId?.let(insurances::getValue), links[id].orEmpty().map { link -> subsidies.getValue(link.patientPublicSubsidyId).let { PrescriptionSubsidy(it.payerNumber, it.recipientNumber) } })
        }
    }
}
