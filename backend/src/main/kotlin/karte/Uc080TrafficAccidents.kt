package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.isValidAfter
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.neq

@GraphQLDescription("交通事故の内容。加害者の氏名、住所、車両番号は登録しない（BR-314）")
data class TrafficAccidentInput(
    val accidentDate: LocalDate,
    @GraphQLDescription("時刻（例：18:30）") val accidentTime: String? = null,
    val place: String? = null, val situation: PatientTrafficAccidentSituation? = null,
    val counterpart: PatientTrafficAccidentCounterpart = PatientTrafficAccidentCounterpart.不明,
    val workRelation: PatientTrafficAccidentWorkRelation,
    val policeReport: PatientTrafficAccidentPoliceReport = PatientTrafficAccidentPoliceReport.不明,
    val injuredSite: String? = null,
    @GraphQLDescription("自院の初診日。省けば今日") val firstVisitOn: LocalDate? = null,
    val previousInstitution: String? = null, val previousFirstVisitOn: LocalDate? = null,
    @GraphQLDescription("備考。文書には載せない") val memo: String? = null,
)

data class AccidentInsurerInput(
    val autoInsurerId: Long, val role: TrafficAccidentInsurerRole,
    @GraphQLDescription("証券番号または証明書番号") val policyNumber: String? = null, @GraphQLDescription("事故の受付番号") val claimNumber: String? = null,
    val contactPerson: String? = null, val contactPhone: String? = null,
) {
    internal fun toRecord(id: Long, accidentId: Long) = TrafficAccidentInsurer(id, accidentId, autoInsurerId, role, policyNumber.clean(), claimNumber.clean(), contactPerson.clean(), contactPhone.clean())
}

data class AutoInsurerInput(
    val name: String, @GraphQLDescription("送付先の部署") val department: String? = null, val postalCode: String? = null, val address: String? = null, val phoneNumber: String? = null,
    @GraphQLDescription("使わなくなった日。この日までは選べる") val validTo: LocalDate? = null,
)

private fun String?.clean() = this?.trim()?.ifEmpty { null }

class TrafficAccidentQuery(private val totals: AccidentTotals) : Query {
    @GraphQLDescription("UC-080：患者の交通事故。新しい順")
    fun patientTrafficAccidents(patientId: Long): List<TrafficAccidentView> {
        PatientTable.get(patientId)
        val accidents = TrafficAccidents.of(patientId)
        return TrafficAccidents.view(accidents, totals.of(accidents.map { it.id }))
    }

    @GraphQLDescription("UC-080：保険会社と共済組合。includesAll なら、使わなくなったものも返す")
    fun autoInsurers(includesAll: Boolean = false): List<AutoInsurer> =
        (if (includesAll) AutoInsurerTable.listAll() else AutoInsurerTable.list { isValidAfter(AutoInsurerTable.validTo, AppClock.today()) }).sortedBy { it.name }
}

class TrafficAccidentMutation : Mutation {
    @GraphQLDescription("UC-080：事故を登録し、支払方法を「確認中」にする。仕事中か通勤中の事故で労災保険を選ぶと「労災」にする（A1）。同じ事故日の事故があれば、acceptsSameDate を付けたときだけ別の事故として登録する（A4）")
    fun registerTrafficAccident(patientId: Long, input: TrafficAccidentInput, insurers: List<AccidentInsurerInput> = emptyList(), accidentInsuranceId: Long? = null, acceptsSameDate: Boolean = false): TrafficAccidentView {
        PatientTable.lock(patientId)
        val record = recordOf(input, PatientTrafficAccident(0, patientId, input.accidentDate, counterpart = input.counterpart, workRelation = input.workRelation, policeReport = input.policeReport, firstVisitOn = input.firstVisitOn ?: AppClock.today(), status = PatientTrafficAccidentStatus.治療中))
        if (!acceptsSameDate && TrafficAccidents.of(patientId).any { it.accidentDate == input.accidentDate }) {
            reject("事故日が ${input.accidentDate} の事故は、すでに登録されています。同じ事故なら、登録済みの事故に足りない内容を足してください。違う事故なら、別の事故として登録してください", "BR-310")
        }
        val accident = PatientTrafficAccidentTable.add(record)
        insurers.forEach { addInsurer(accident, it) }
        val workers = accidentInsuranceId?.let { TrafficAccidents.requireWorkersInsurance(accident, it) }
        // 事故だけの組合せは、労災のときも作っておく。労災と自賠責のどちらを先に使うかは、患者が選ぶ（BR-312）
        val own = TrafficAccidents.combinationFor(accident)
        val route = if (workers == null) TrafficAccidents.newRoute(accident, AccidentPaymentRouteMethod.確認中, own, accident.firstVisitOn)
        else TrafficAccidents.newRoute(accident, AccidentPaymentRouteMethod.労災, TrafficAccidents.combinationFor(accident, workers = workers), accident.firstVisitOn)
        AccidentPaymentRouteTable.add(route)
        InsuranceChanges.changed(patientId)
        return view(accident.id)
    }

    @GraphQLDescription("UC-080 A4、A5：事故の内容を直す。治療の終わりは変えない")
    fun changeTrafficAccident(id: Long, input: TrafficAccidentInput): TrafficAccidentView {
        val old = PatientTrafficAccidentTable.lock(id)
        val new = recordOf(input, old.copy(firstVisitOn = input.firstVisitOn ?: old.firstVisitOn))
        val routes = TrafficAccidents.routesOf(listOf(id))[id].orEmpty()
        validate {
            if (new.workRelation != PatientTrafficAccidentWorkRelation.どちらでもない && routes.any { it.method == AccidentPaymentRouteMethod.健康保険 }) add("支払方法が「健康保険」の期間があるので、「${new.workRelation}」には変えられません", "BR-312")
            if (!TrafficAccidents.isAtWork(new.workRelation) && routes.any { it.method == AccidentPaymentRouteMethod.労災 }) add("支払方法が「労災」の期間があるので、「${new.workRelation}」には変えられません", "BR-312")
            val first = routes.first()
            check(first.endDate == null || new.firstVisitOn <= first.endDate, "BR-316") { "初診日が、最初の支払方法の終了日より後です" }
            check(new.endedOn == null || new.endedOn >= new.firstVisitOn) { "治療の終わりの日が、初診日より前です" }
        }
        PatientTrafficAccidentTable.overwrite(new)
        // 最初の期間は、自院の初診日から始まる（BR-316）
        if (new.firstVisitOn != old.firstVisitOn) AccidentPaymentRouteTable.overwrite(routes.first().copy(startDate = new.firstVisitOn))
        if (new.accidentDate != old.accidentDate) TrafficAccidents.renameCombinations(new)
        if (new.firstVisitOn != old.firstVisitOn) {
            InsuranceChanges.changed(old.patientId)
            PaymentRoutes.changed(id)
        }
        return view(id)
    }

    @GraphQLDescription("UC-080 A3：保険会社を登録する")
    fun registerAutoInsurer(input: AutoInsurerInput): AutoInsurer = AutoInsurerTable.add(insurerOf(0, input))

    @GraphQLDescription("UC-080：保険会社の連絡先を直す。使わなくなったときは validTo を入れる")
    fun changeAutoInsurer(id: Long, input: AutoInsurerInput): AutoInsurer {
        AutoInsurerTable.lock(id)
        return AutoInsurerTable.save(insurerOf(id, input))
    }

    @GraphQLDescription("UC-080 手順 5：事故に保険会社を足す。一つの事故に複数あってよい")
    fun addAccidentInsurer(accidentId: Long, input: AccidentInsurerInput): TrafficAccidentView {
        addInsurer(PatientTrafficAccidentTable.lock(accidentId), input)
        return view(accidentId)
    }

    @GraphQLDescription("UC-080 手順 5：事故の保険会社の、受付番号や担当者を直す")
    fun changeAccidentInsurer(id: Long, input: AccidentInsurerInput): TrafficAccidentView {
        val old = TrafficAccidentInsurerTable.lock(id)
        check(input, old.patientTrafficAccidentId, id)
        TrafficAccidentInsurerTable.overwrite(input.toRecord(id, old.patientTrafficAccidentId))
        return view(old.patientTrafficAccidentId)
    }

    private fun view(id: Long) = TrafficAccidents.view(listOf(PatientTrafficAccidentTable.get(id))).single()

    private fun addInsurer(accident: PatientTrafficAccident, input: AccidentInsurerInput) {
        check(input, accident.id, 0)
        TrafficAccidentInsurerTable.add(input.toRecord(0, accident.id))
    }

    private fun check(input: AccidentInsurerInput, accidentId: Long, id: Long) {
        val company = AutoInsurerTable.get(input.autoInsurerId)
        validate {
            check(id != 0L || company.validTo == null || company.validTo >= AppClock.today()) { "「${company.name}」は、使わなくなった保険会社です" }
            check(input.contactPhone.clean()?.let(::isPhoneNumber) != false) { "担当者の電話番号が正しくありません" }
            check(listOfNotNull(input.policyNumber, input.claimNumber).all { it.length <= 50 } && (input.contactPerson?.length ?: 0) <= 100) { "証券番号と受付番号は 50 文字、担当者は 100 文字までにしてください" }
            check(!TrafficAccidentInsurerTable.exists {
                (TrafficAccidentInsurerTable.patientTrafficAccidentId eq accidentId) and (TrafficAccidentInsurerTable.autoInsurerId eq input.autoInsurerId) and (TrafficAccidentInsurerTable.role eq input.role) and (TrafficAccidentInsurerTable.id neq id)
            }) { "「${company.name}」は、「${input.role}」としてすでに登録されています" }
        }
    }

    private fun insurerOf(id: Long, input: AutoInsurerInput): AutoInsurer {
        validate {
            check(input.name.isNotBlank() && input.name.length <= 200) { "保険会社の名称を 200 文字までで入力してください" }
            check(input.phoneNumber.clean()?.let(::isPhoneNumber) != false) { "電話番号が正しくありません" }
            check((input.department?.length ?: 0) <= 200 && (input.address?.length ?: 0) <= 300) { "部署は 200 文字、住所は 300 文字までにしてください" }
            check((input.postalCode.clean()?.length ?: 0) <= 8) { "郵便番号が正しくありません" }
        }
        return AutoInsurer(id, institutionId(), input.name.trim(), input.department.clean(), input.postalCode.clean(), input.address.clean(), input.phoneNumber.clean(), input.validTo)
    }

    private fun recordOf(input: TrafficAccidentInput, base: PatientTrafficAccident): PatientTrafficAccident {
        validate {
            check(input.accidentDate <= AppClock.today()) { "事故日が未来の日付です" }
            check(base.firstVisitOn >= input.accidentDate) { "初診日が、事故日より前です" }
            check(input.accidentTime.clean()?.let(TIME::matches) != false) { "時刻は「18:30」の形で入力してください" }
            check(input.previousFirstVisitOn == null || input.previousFirstVisitOn >= input.accidentDate) { "前の医療機関の初診日が、事故日より前です" }
            check(input.previousFirstVisitOn == null || input.previousFirstVisitOn <= base.firstVisitOn) { "前の医療機関の初診日が、自院の初診日より後です" }
            check(listOfNotNull(input.place, input.previousInstitution).all { it.length <= 200 }) { "場所と前の医療機関は 200 文字までにしてください" }
            check(listOfNotNull(input.injuredSite, input.memo).all { it.length <= 500 }) { "けがをした部位と備考は 500 文字までにしてください" }
        }
        return base.copy(
            accidentDate = input.accidentDate, accidentTime = input.accidentTime.clean(), place = input.place.clean(), situation = input.situation, counterpart = input.counterpart, workRelation = input.workRelation,
            policeReport = input.policeReport, injuredSite = input.injuredSite.clean(), previousInstitution = input.previousInstitution.clean(), previousFirstVisitOn = input.previousFirstVisitOn, memo = input.memo.clean(),
        )
    }

    private companion object {
        val TIME = Regex("([01][0-9]|2[0-3]):[0-5][0-9]")
    }
}
