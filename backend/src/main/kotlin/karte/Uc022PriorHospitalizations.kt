package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.common.enqueue
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.eq

data class PriorHospitalizationInput(
    val institutionName: String,
    val institutionCode: String? = null,
    val admittedOn: LocalDate,
    @GraphQLDescription("退院日。まだ入院していて、そこから直接移ってくるときは空にする") val dischargedOn: LocalDate? = null,
    val diseaseName: String? = null,
    @GraphQLDescription("入院料の種類。介護老人保健施設への入所は「介護老人保健施設」と書く") val feeKind: String? = null,
    @GraphQLDescription("選定療養の計算に使う日数") val selectiveDays: Int? = null,
    @GraphQLDescription("自院と特別の関係にあるか（BR-049）") val isSpecialRelation: Boolean = false,
    @GraphQLDescription("根拠。以前の医療機関に電話で問い合わせたときは「電話で照会」（A1）") val source: PriorHospitalizationSource,
) {
    internal fun toRecord(patientId: Long, id: Long) = PriorHospitalization(
        id, patientId, institutionName.trim(), institutionCode, admittedOn, dischargedOn, diseaseName, feeKind, selectiveDays, isSpecialRelation, source,
    )
}

data class StartDateFactsInput(
    @GraphQLDescription("前の病気が治った後に、再び発病した（A2）") val isRecurrenceAfterCure: Boolean = false,
    @GraphQLDescription("悪性腫瘍または指定難病である。間隔の基準が 1 か月になる（BR-048）") val isMalignancyOrIntractableDisease: Boolean = false,
)

data class StartDateProposal(
    val feeStartDate: LocalDate,
    val reason: HospitalizationStartDateReason,
    @GraphQLDescription("以前の入院から通算する日数。今回の入院日は含まない") val priorDays: Int,
    @GraphQLDescription("判断の根拠") val basis: List<String>,
)

data class PriorHospitalizationSheet(
    @GraphQLDescription("自院の入院履歴。この入院は含まない") val ownHospitalizations: List<Hospitalization>,
    val priorHospitalizations: List<PriorHospitalization>,
    val isStartDateUnverified: Boolean,
)

/** 起算日と通算日数の判断（BR-048、BR-049） */
object StartDateRules {
    const val CARE_FACILITY = "介護老人保健施設"

    /** [isSame]：自院か、自院とみなす医療機関での入院 */
    private data class Stay(val name: String, val from: LocalDate, val to: LocalDate, val isSame: Boolean)

    fun propose(target: Hospitalization, facts: StartDateFactsInput): StartDateProposal {
        val admitted = target.admittedOn ?: reject("入院日を決めてから、起算日を判断してください")
        val own = Hospitalizations.ofPatient(target.patientId)
            .filter { it.id != target.id && it.status != HospitalizationStatus.入院予定 && it.admittedOn!! <= admitted }
            .map { Stay("自院", it.admittedOn!!, minOf(it.dischargedOn ?: admitted, admitted), true) }
        val others = PriorHospitalizations.of(target.patientId).filter { it.admittedOn <= admitted }.map {
            Stay(it.institutionName, it.admittedOn, minOf(it.dischargedOn ?: admitted, admitted), it.isSpecialRelation && it.feeKind?.contains(CARE_FACILITY) != true)
        }
        val stays = (own + others).sortedByDescending { it.to }
        if (stays.isEmpty()) return new(admitted, HospitalizationStartDateReason.新規, "以前の入院の記録がありません")
        if (facts.isRecurrenceAfterCure) return new(admitted, HospitalizationStartDateReason.治癒後の再発, "治癒後に再び発病したので、新しく数え始めます")

        val months = if (facts.isMalignancyOrIntractableDisease) 1L else 3L
        val chain = mutableListOf<Stay>()
        var next = admitted
        for (stay in stays) {
            if (stay.to.plusMonths(months) <= next) break
            chain += stay
            next = minOf(next, stay.from)
        }
        val gap = stays.first()
        if (chain.isEmpty()) {
            val reason = if (months == 1L) HospitalizationStartDateReason.`難病等で１月以上の経過` else HospitalizationStartDateReason.`３月以上の経過`
            return new(admitted, reason, "最後の退院（${gap.name}、${gap.to}）から $months か月以上、入院も入所もありません")
        }
        val counted = chain.filter { it.isSame }
        if (counted.isEmpty()) return new(admitted, HospitalizationStartDateReason.新規, "以前の入院は、特別の関係のない医療機関だけです")
        // 転院の日のように、同じ日が二つの入院に入っても 1 日と数える
        val days = counted.flatMap { stay -> stay.from.datesUntil(stay.to.plusDays(1)).toList() }.filter { it < admitted }.toSet().size
        return StartDateProposal(
            counted.minOf { it.from }, HospitalizationStartDateReason.通算, days,
            counted.reversed().map { "${it.name}：${it.from}～${it.to}" } + "$months か月以上の間隔がないので、続けて数えます",
        )
    }

    private fun new(admitted: LocalDate, reason: HospitalizationStartDateReason, basis: String) = StartDateProposal(admitted, reason, 0, listOf(basis))
}

object PriorHospitalizations {
    fun of(patientId: Long): List<PriorHospitalization> =
        PriorHospitalizationTable.list { PriorHospitalizationTable.patientId eq patientId }.sortedByDescending { it.admittedOn }
}

class PriorHospitalizationQuery : Query {
    @GraphQLDescription("UC-022：自院の入院履歴と、入力した他院の入院")
    fun priorHospitalizationSheet(hospitalizationId: Long): PriorHospitalizationSheet {
        val target = HospitalizationTable.get(hospitalizationId)
        return PriorHospitalizationSheet(
            Hospitalizations.ofPatient(target.patientId).filter { it.id != target.id && it.status != HospitalizationStatus.入院予定 },
            PriorHospitalizations.of(target.patientId), target.startDateReason == null,
        )
    }

    @GraphQLDescription("UC-022：患者の、入力した他院の入院。入院日の新しい順。まだ入院したことのない患者でも読める")
    fun priorHospitalizations(patientId: Long): List<PriorHospitalization> {
        PatientTable.get(patientId)
        return PriorHospitalizations.of(patientId)
    }

    @GraphQLDescription("UC-022：続けて数えるか、新しく数え始めるかを判断し、起算日と通算日数を根拠とともに示す")
    fun proposeStartDate(hospitalizationId: Long, facts: StartDateFactsInput = StartDateFactsInput()): StartDateProposal =
        StartDateRules.propose(HospitalizationTable.get(hospitalizationId), facts)
}

class PriorHospitalizationMutation : Mutation {
    @GraphQLDescription("UC-022：他の医療機関での入院を登録する")
    fun registerPriorHospitalization(patientId: Long, input: PriorHospitalizationInput): PriorHospitalization {
        PatientTable.get(patientId)
        return PriorHospitalizationTable.add(checked(input, patientId, 0))
    }

    @GraphQLDescription("UC-022：他の医療機関での入院を直す")
    fun updatePriorHospitalization(id: Long, input: PriorHospitalizationInput): PriorHospitalization =
        PriorHospitalizationTable.save(checked(input, PriorHospitalizationTable.lock(id).patientId, id))

    @GraphQLDescription("UC-022：間違えて登録した、他の医療機関での入院を消す")
    fun removePriorHospitalization(id: Long): Boolean {
        PriorHospitalizationTable.remove(id)
        return true
    }

    @GraphQLDescription("UC-022：起算日と通算日数を確認し、入院に反映する。算定済みの内容は変えない（BR-050）")
    fun confirmStartDate(hospitalizationId: Long, facts: StartDateFactsInput = StartDateFactsInput()): HospitalizationView {
        val target = HospitalizationTable.lock(hospitalizationId)
        val proposal = StartDateRules.propose(target, facts)
        val record = HospitalizationTable.save(
            target.copy(feeStartDate = proposal.feeStartDate, startDateReason = proposal.reason, priorDays = proposal.priorDays),
        )
        if (record.status != HospitalizationStatus.入院予定) enqueue(Topic.入院の内容変更, record.id)
        return Hospitalizations.view(record)
    }

    private fun checked(input: PriorHospitalizationInput, patientId: Long, id: Long): PriorHospitalization {
        validate {
            check(input.institutionName.isNotBlank()) { "医療機関名を入力してください" }
            check(input.dischargedOn == null || input.dischargedOn >= input.admittedOn) { "退院日が入院日より前です" }
            check(input.selectiveDays == null || input.selectiveDays >= 0) { "選定療養の日数は 0 以上にしてください" }
        }
        return input.toRecord(patientId, id)
    }
}
