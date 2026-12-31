package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

@GraphQLDescription("オンライン資格確認で得られる内容")
data class Qualification(
    val patientNumber: String? = null,
    val name: String,
    val kana: String? = null,
    val birthDate: LocalDate,
    val sex: PatientSex,
    val insuranceSystem: PatientHealthInsuranceInsuranceSystem,
    val insurerNumber: String,
    val symbol: String? = null,
    val number: String,
    val relationship: PatientHealthInsuranceRelationship,
    val burdenRate: Int,
    val validFrom: LocalDate,
    val validTo: LocalDate? = null,
    @GraphQLDescription("資格を喪失していれば false") val isValid: Boolean = true,
    @GraphQLDescription("生活保護が、この医療機関に未委託か（BR-036）") val isUncommissioned: Boolean = false,
)

data class QualificationInquiry(val insurerNumber: String, val symbol: String? = null, val number: String, val birthDate: LocalDate? = null)

sealed interface QualificationAnswer {
    data class Found(val qualification: Qualification) : QualificationAnswer
    data object NotFound : QualificationAnswer
    data object NoAnswer : QualificationAnswer
}

/** オンライン資格確認システムとカードリーダー */
interface QualificationVerifier {
    fun readCard(): QualificationAnswer
    fun inquire(inquiry: QualificationInquiry): QualificationAnswer
}

/** 本物には接続せず、置かれた架空のカードの内容を返す（C-003） */
class SimulatedQualificationVerifier : QualificationVerifier {
    private class State {
        @Volatile var card: Qualification? = null
        @Volatile var isAvailable = true
        val known = ConcurrentHashMap<Pair<String, String>, Qualification>()
    }

    private val states = ConcurrentHashMap<Long, State>()
    private fun state() = states.computeIfAbsent(institutionId()) { State() }

    fun reset() = states.clear()

    fun placeCard(qualification: Qualification) = state().let {
        it.card = qualification
        it.known[qualification.insurerNumber to qualification.number] = qualification
    }

    fun setAvailable(isAvailable: Boolean) { state().isAvailable = isAvailable }
    fun isAvailable(): Boolean = state().isAvailable

    override fun readCard() = answer { it.card }

    override fun inquire(inquiry: QualificationInquiry) = answer { state ->
        state.known[inquiry.insurerNumber to inquiry.number]
            ?.takeIf { (inquiry.symbol == null || it.symbol == inquiry.symbol) && (inquiry.birthDate == null || it.birthDate == inquiry.birthDate) }
    }

    private fun answer(find: (State) -> Qualification?): QualificationAnswer {
        val state = state()
        if (!state.isAvailable) return QualificationAnswer.NoAnswer
        return find(state)?.let(QualificationAnswer::Found) ?: QualificationAnswer.NotFound
    }
}

class QualificationSimulatorMutation(private val simulator: SimulatedQualificationVerifier) : Mutation {
    @GraphQLDescription("シミュレーター：架空のマイナンバーカードを、カードリーダーに置く")
    fun placeSimulatedCard(qualification: Qualification): Boolean {
        simulator.placeCard(qualification)
        return true
    }

    @GraphQLDescription("シミュレーター：オンライン資格確認システムの故障と復旧")
    fun setSimulatedQualificationSystem(isAvailable: Boolean): Boolean {
        simulator.setAvailable(isAvailable)
        return isAvailable
    }
}
