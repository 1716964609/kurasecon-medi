package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.enqueue
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.core.or

data class HospitalizationInput(
    @GraphQLDescription("入院日。未定なら空にする（A1）") val admittedOn: LocalDate? = null,
    val wardId: Long,
    @GraphQLDescription("病室。未定なら空にする（A1）") val roomId: Long? = null,
    @GraphQLDescription("室内の位置") val bedPosition: Int? = null,
    @GraphQLDescription("室料差額。空なら、病室に登録した額を使う") val roomCharge: BigDecimal? = null,
    val departmentId: Long,
    @GraphQLDescription("担当医") val doctorId: Long,
    @GraphQLDescription("入院起算日。ほかの病院から日数を続けて数えるときに入力する（A2）") val feeStartDate: LocalDate? = null,
    @GraphQLDescription("入院元") val admissionSource: String? = null,
    val admissionSourceName: String? = null,
    val isEmergency: Boolean = false,
    val isCommunityCareTarget: Boolean = false,
    @GraphQLDescription("90 日ルールの例外かどうか") val isOver90DaysExempt: Boolean = false,
    val over90DaysReason: String? = null,
)

data class HospitalizationView(
    val hospitalization: Hospitalization,
    val patient: Patient,
    @GraphQLDescription("いまの病棟と病室。入院予定のときは、予定の場所") val location: HospitalizationLocation?,
    @GraphQLDescription("病棟の、今日（退院した患者では退院日、入院予定では予定日）の内容。途中で内容が変わっていれば、location の番号とは違う（BR-277）") val ward: Ward?,
    @GraphQLDescription("病室の内容。日付の選び方は ward と同じ（BR-277）") val room: Room?,
    @GraphQLDescription("いまの診療科と担当医") val department: Department?,
    val doctor: Staff?,
    @GraphQLDescription("いまの保険組合せの名前。設定がなければ自費（BR-052）") val insuranceName: String,
    @GraphQLDescription("入院起算日を確認していない印（UC-022）") val isStartDateUnverified: Boolean,
    @GraphQLDescription("起算日から数えた、今日の入院日数。入院予定のときは空") val dayNumber: Int?,
    @GraphQLDescription("氏名の横に出す、アレルギーと感染症の注意（BR-223）") val alerts: PatientAlerts,
)

/** 入る病棟と病室の、その日の版の番号 */
data class Bed(val wardId: Long, val roomId: Long?)

object Hospitalizations {
    val STAYING = setOf(HospitalizationStatus.入院中, HospitalizationStatus.退院予定)
    val LOCATION_ORDER = compareBy<HospitalizationLocation, OffsetDateTime?>(nullsLast()) { it.movedAt }.thenBy { it.id }
    private val DEPARTMENT_ORDER = compareBy<HospitalizationDepartment, LocalDate?>(nullsLast()) { it.startDate }.thenBy { it.id }

    fun ofPatient(patientId: Long): List<Hospitalization> =
        HospitalizationTable.list { HospitalizationTable.patientId eq patientId }.sortedWith(compareBy(nullsLast()) { it.admittedOn })

    fun locations(hospitalizationId: Long): List<HospitalizationLocation> =
        HospitalizationLocationTable.list { HospitalizationLocationTable.hospitalizationId eq hospitalizationId }
            .sortedWith(LOCATION_ORDER)

    fun departments(hospitalizationId: Long): List<HospitalizationDepartment> =
        HospitalizationDepartmentTable.list { HospitalizationDepartmentTable.hospitalizationId eq hospitalizationId }
            .sortedWith(DEPARTMENT_ORDER)

    fun departmentsOf(ids: Collection<Long>): Map<Long, List<HospitalizationDepartment>> =
        HospitalizationDepartmentTable.list { HospitalizationDepartmentTable.hospitalizationId inList ids }.sortedWith(DEPARTMENT_ORDER).groupBy { it.hospitalizationId }

    /** BR-053：完了した移動だけが、居場所を決める */
    fun List<HospitalizationLocation>.at(time: OffsetDateTime): HospitalizationLocation? = lastOrNull { it.isCompleted && !it.movedAt!!.isAfter(time) }
    fun List<HospitalizationDepartment>.on(date: LocalDate): HospitalizationDepartment? = lastOrNull { it.isCompleted && it.startDate!! <= date }
    fun List<HospitalizationInsurance>.currentOn(date: LocalDate) =
        filter { it.startDate <= date }.maxWithOrNull(compareBy({ it.startDate }, { it.id }))

    fun insurancesOf(ids: Collection<Long>): Map<Long, List<HospitalizationInsurance>> =
        HospitalizationInsuranceTable.list { HospitalizationInsuranceTable.hospitalizationId inList ids }.groupBy { it.hospitalizationId }

    fun locationAt(hospitalizationId: Long, at: OffsetDateTime): HospitalizationLocation? = locations(hospitalizationId).at(at)

    /** その日の終わりにいた場所。病棟を移った日は、移った先の病棟で数える */
    fun locationOn(hospitalizationId: Long, date: LocalDate) = locationAt(hospitalizationId, date.plusDays(1).atJst().minusNanos(1000))

    fun departmentOn(hospitalizationId: Long, date: LocalDate): HospitalizationDepartment? = departments(hospitalizationId).on(date)

    /** BR-052：設定がないときは自費（null）として計算する */
    fun insuranceOn(hospitalizationId: Long, date: LocalDate): InsuranceCombination? =
        HospitalizationInsuranceTable.list { HospitalizationInsuranceTable.hospitalizationId eq hospitalizationId }
            .currentOn(date)?.let { InsuranceCombinationTable.get(it.insuranceCombinationId) }

    fun isStayingOn(record: Hospitalization, date: LocalDate): Boolean =
        record.status != HospitalizationStatus.入院予定 && record.admittedOn!! <= date &&
            (record.status != HospitalizationStatus.退院済 || date <= record.dischargedOn!!)

    /** その日に入院していた患者。退院の日も含む */
    fun stayingOn(date: LocalDate): List<Hospitalization> = HospitalizationTable.list {
        (HospitalizationTable.status neq HospitalizationStatus.入院予定) and (HospitalizationTable.admittedOn lessEq date) and
            ((HospitalizationTable.status neq HospitalizationStatus.退院済) or (HospitalizationTable.dischargedOn greaterEq date))
    }

    fun requireStaying(id: Long): Hospitalization {
        val record = HospitalizationTable.lock(id)
        if (record.status !in STAYING) reject("この患者は入院中ではありません")
        return record
    }

    /**
     * 入院何日目か。以前の入院から通算した日数が分かっていれば、入院していなかった日を数えない（UC-022）。
     */
    fun dayNumber(record: Hospitalization, date: LocalDate): Int {
        val admitted = record.admittedOn!!
        val prior = record.priorDays ?: ChronoUnit.DAYS.between(record.feeStartDate ?: admitted, admitted).toInt()
        return prior + ChronoUnit.DAYS.between(admitted, date).toInt() + 1
    }

    fun view(record: Hospitalization): HospitalizationView = view(listOf(record)).single()

    fun view(records: List<Hospitalization>): List<HospitalizationView> {
        val today = AppClock.today()
        val ids = records.map { it.id }
        val locations = HospitalizationLocationTable.list { HospitalizationLocationTable.hospitalizationId inList ids }.sortedWith(LOCATION_ORDER).groupBy { it.hospitalizationId }
        val departments = HospitalizationDepartmentTable.list { HospitalizationDepartmentTable.hospitalizationId inList ids }.sortedWith(DEPARTMENT_ORDER).groupBy { it.hospitalizationId }
        val insurances = HospitalizationInsuranceTable.list { HospitalizationInsuranceTable.hospitalizationId inList ids }.groupBy { it.hospitalizationId }
        val current = records.associate { record ->
            val until = if (record.status == HospitalizationStatus.退院済) record.dischargedOn!! else today
            val isPlanned = record.status == HospitalizationStatus.入院予定
            record.id to Triple(
                locations[record.id].orEmpty().let { if (isPlanned) it.firstOrNull() else it.at(until.plusDays(1).atJst().minusNanos(1000)) },
                departments[record.id].orEmpty().let { if (isPlanned) it.firstOrNull() else it.on(until) },
                insurances[record.id].orEmpty().currentOn(until),
            )
        }
        val patients = PatientTable.listByIds(records.map { it.patientId })
        val places = PlaceVersions.of(current.values.mapNotNull { it.first?.wardId }, current.values.mapNotNull { it.first?.roomId })
        val departmentNames = DepartmentTable.listByIds(current.values.mapNotNull { it.second?.departmentId })
        val doctors = StaffTable.listByIds(current.values.mapNotNull { it.second?.doctorId })
        val combinations = InsuranceCombinationTable.listByIds(current.values.mapNotNull { it.third?.insuranceCombinationId })
        val alerts = Precautions.alerts(patients.keys)
        return records.map { record ->
            val (location, department, insurance) = current.getValue(record.id)
            val shownOn = when (record.status) {
                HospitalizationStatus.退院済 -> record.dischargedOn!!
                HospitalizationStatus.入院予定 -> maxOf(record.admittedOn ?: today, today)
                else -> today
            }
            HospitalizationView(
                record, patients.getValue(record.patientId), location, location?.let { places.wardOn(it.wardId, shownOn) }, location?.roomId?.let { places.roomOn(it, shownOn) },
                department?.let { departmentNames[it.departmentId] }, department?.let { doctors[it.doctorId] },
                insurance?.let { combinations[it.insuranceCombinationId]?.name } ?: InsuranceCombinations.SELF_PAY, record.startDateReason == null,
                if (record.status == HospitalizationStatus.入院予定) null else dayNumber(record, if (record.status == HospitalizationStatus.退院済) record.dischargedOn!! else today),
                alerts.getValue(record.patientId),
            )
        }
    }

    fun requireDoctorOn(doctorId: Long, date: LocalDate) {
        val doctor = StaffTable.get(doctorId)
        if (doctor.role != StaffRole.医師 || date !in doctor.employment) reject("担当医には、その日に在籍している医師を選んでください")
    }

    /** BR-051：有効期間外の病棟と病室には入れない。前の版の番号を渡されても、その日の版を返す（BR-277） */
    fun requireUsableBed(wardId: Long, roomId: Long?, bedPosition: Int?, date: LocalDate): Bed {
        val ward = WardCatalog.wardOn(wardId, date)
        val usedRoom = roomId?.let { WardCatalog.roomOn(it, date) }
        validate {
            check(date in ward.period, "BR-051") { "病棟が有効期間外です" }
            check(roomId != null || bedPosition == null) { "室内の位置を選ぶときは、病室も選んでください" }
            usedRoom?.let { room ->
                check(room.wardId == ward.id) { "病室が、選んだ病棟のものではありません" }
                check(date in room.period, "BR-051") { "病室が有効期間外です" }
                check(bedPosition == null || bedPosition in 1..room.bedCount) { "室内の位置が、病床数を超えています" }
            }
        }
        return Bed(ward.id, usedRoom?.id)
    }
}

class HospitalizationQuery : Query {
    @GraphQLDescription("UC-023：入院の内容")
    fun hospitalization(id: Long): HospitalizationView = Hospitalizations.view(HospitalizationTable.get(id))

    @GraphQLDescription("UC-023：患者の入院の履歴と予定")
    fun hospitalizations(patientId: Long): List<HospitalizationView> {
        PatientTable.get(patientId)
        return Hospitalizations.view(Hospitalizations.ofPatient(patientId))
    }

    @GraphQLDescription("UC-023：病棟の一覧。いま入院している患者")
    fun inpatients(wardId: Long? = null): List<HospitalizationView> {
        val wards = wardId?.let(WardCatalog::sameWardIds)
        return Hospitalizations.view(HospitalizationTable.list { HospitalizationTable.status inList Hospitalizations.STAYING }).filter { wards == null || it.ward?.id in wards }
    }

    @GraphQLDescription("UC-023、UC-025：入院予定、または退院予定の患者")
    fun plannedHospitalizations(status: HospitalizationStatus): List<HospitalizationView> {
        if (status != HospitalizationStatus.入院予定 && status != HospitalizationStatus.退院予定) reject("入院予定か退院予定を選んでください")
        return Hospitalizations.view(HospitalizationTable.list { HospitalizationTable.status eq status })
    }
}

/** 入院の登録を使っている記録を調べる。オーダーと会計は後ろのモジュールにあるので、それぞれのモジュールが用意する */
fun interface HospitalizationUsage {
    /** 残っている記録と、先にすること。なければ空 */
    fun remaining(hospitalizationId: Long): List<String>
}

val recordsOfHospitalization = HospitalizationUsage { id ->
    listOfNotNull(
        "入院の診療記録があります。診療記録のある入院は取り消せません".takeIf { ClinicalDocumentTable.exists { ClinicalDocumentTable.hospitalizationId eq id } },
        "説明の記録があります。説明の記録のある入院は取り消せません".takeIf { ExplanationRecordTable.exists { ExplanationRecordTable.hospitalizationId eq id } },
        "他院の受診の記録が残っています。先に、他院の受診を削除してください".takeIf { OutsideVisitTable.exists { OutsideVisitTable.hospitalizationId eq id } },
    )
}

class HospitalizationMutation(private val usages: List<HospitalizationUsage>) : Mutation {
    @GraphQLDescription("UC-023：入院の予定を登録する")
    fun planHospitalization(patientId: Long, input: HospitalizationInput): HospitalizationView {
        PatientTable.lock(patientId)
        val bed = check(input)
        val record = BedOccupancy.guarding(null, {
            HospitalizationTable.add(applied(input, Hospitalization(0, patientId, HospitalizationStatus.入院予定, isCommunityCareTarget = false, isOver90DaysExempt = false, isEmergency = false)))
                .also { HospitalizationLocationTable.add(location(input, bed, HospitalizationLocation(0, it.id, bed.wardId, isCompleted = false))) }
        }) { it.id }
        HospitalizationDepartmentTable.add(HospitalizationDepartment(0, record.id, input.departmentId, input.doctorId, input.admittedOn, false))
        return Hospitalizations.view(record)
    }

    @GraphQLDescription("UC-023：入院の内容を直す。入院した後の転棟と転科は、UC-024 の操作を使う")
    fun updateHospitalization(id: Long, input: HospitalizationInput): HospitalizationView {
        val old = HospitalizationTable.lock(id)
        val bed = check(input)
        val isPlanned = old.status == HospitalizationStatus.入院予定
        val first = Hospitalizations.locations(id).first()
        val department = Hospitalizations.departments(id).first()
        if (!isPlanned) checkActual(old, input, first, department)
        val record = BedOccupancy.guarding(id) {
            HospitalizationLocationTable.save(location(input, bed, first))
            HospitalizationTable.save(applied(input, old))
        }
        HospitalizationDepartmentTable.save(department.copy(departmentId = input.departmentId, doctorId = input.doctorId, startDate = input.admittedOn))
        if (!isPlanned) enqueue(Topic.入院の内容変更, id)
        return Hospitalizations.view(record)
    }

    @GraphQLDescription("UC-023：患者の到着後に入院を完了する。保険組合せを自動で作り、当月のコストカレンダーの作成を知らせる")
    fun completeAdmission(id: Long, admittedAt: OffsetDateTime? = null): HospitalizationView {
        val plan = HospitalizationTable.lock(id)
        if (plan.status != HospitalizationStatus.入院予定) reject("入院予定ではありません")
        val at = admittedAt ?: AppClock.now()
        val date = at.toJstDate()
        val location = Hospitalizations.locations(id).first()
        val department = Hospitalizations.departments(id).first()
        validate {
            check(!at.isAfter(AppClock.now())) { "まだ来ていない日時では、入院を完了できません" }
            check(location.roomId != null) { "病室を決めてから、入院を完了してください" }
        }
        val bed = Hospitalizations.requireUsableBed(location.wardId, location.roomId, location.bedPosition, date)
        departmentMaster.requireUsable(department.departmentId, date)
        Hospitalizations.requireDoctorOn(department.doctorId, date)
        val feeStart = plan.feeStartDate?.takeIf { it != plan.admittedOn } ?: date
        if (feeStart > date) reject("入院起算日は、入院日より後にできません", "BR-050")
        val record = BedOccupancy.guarding(id) {
            HospitalizationLocationTable.save(location.copy(wardId = bed.wardId, roomId = bed.roomId, movedAt = at, isCompleted = true, roomCharge = location.roomCharge ?: RoomTable.get(bed.roomId!!).roomCharge))
            HospitalizationTable.save(plan.copy(status = HospitalizationStatus.入院中, admittedOn = date, feeStartDate = feeStart))
        }
        HospitalizationDepartmentTable.save(department.copy(startDate = date, isCompleted = true))
        useMainInsurance(record)
        enqueue(Topic.入院の内容変更, id)
        return Hospitalizations.view(record)
    }

    @GraphQLDescription("UC-023 BR-052：入院の保険組合せを、開始日から変える。保険が変わっても自動では変わらないので、職員が選ぶ")
    fun setHospitalizationInsurance(hospitalizationId: Long, insuranceCombinationId: Long, startDate: LocalDate): HospitalizationView {
        val record = HospitalizationTable.lock(hospitalizationId)
        if (record.status == HospitalizationStatus.入院予定) reject("入院を完了してから、保険組合せを選んでください")
        if (!Hospitalizations.isStayingOn(record, startDate)) reject("開始日が、入院の期間の外です")
        InsuranceCombinations.requireUsable(insuranceCombinationId, record.patientId, startDate)
        val same = HospitalizationInsuranceTable.list { HospitalizationInsuranceTable.hospitalizationId eq record.id }.firstOrNull { it.startDate == startDate }
        if (same == null) HospitalizationInsuranceTable.add(HospitalizationInsurance(0, record.id, insuranceCombinationId, startDate))
        else HospitalizationInsuranceTable.save(same.copy(insuranceCombinationId = insuranceCombinationId))
        enqueue(Topic.入院の内容変更, record.id)
        return Hospitalizations.view(record)
    }

    @GraphQLDescription("UC-023 A3：入院を取り消し、登録を削除する。医事課が、先にコストカレンダーを削除しておく")
    fun cancelHospitalization(id: Long): Boolean {
        val record = HospitalizationTable.lock(id)
        if (record.status == HospitalizationStatus.退院済) reject("退院を取り消してから、入院を取り消してください")
        validate { usages.flatMap { it.remaining(id) }.forEach { add(it, "BR-279") } }
        Hospitalizations.locations(id).forEach { HospitalizationLocationTable.remove(it.id) }
        Hospitalizations.departments(id).forEach { HospitalizationDepartmentTable.remove(it.id) }
        HospitalizationInsuranceTable.list { HospitalizationInsuranceTable.hospitalizationId eq id }.forEach { HospitalizationInsuranceTable.remove(it.id) }
        HospitalizationTable.remove(id)
        return true
    }

    private fun check(input: HospitalizationInput): Bed {
        val date = input.admittedOn ?: AppClock.today()
        val feeStart = input.feeStartDate
        validate {
            check(feeStart == null || input.admittedOn == null || feeStart <= input.admittedOn, "BR-050") { "入院起算日は、入院日より後にできません" }
            check(!input.isOver90DaysExempt || !input.over90DaysReason.isNullOrBlank()) { "90 日ルールの例外にする理由を入力してください" }
            check(input.roomCharge == null || input.roomCharge >= BigDecimal.ZERO) { "室料差額は 0 円以上にしてください" }
        }
        val bed = Hospitalizations.requireUsableBed(input.wardId, input.roomId, input.bedPosition, date)
        departmentMaster.requireUsable(input.departmentId, date)
        Hospitalizations.requireDoctorOn(input.doctorId, date)
        return bed
    }

    private fun checkActual(old: Hospitalization, input: HospitalizationInput, first: HospitalizationLocation, department: HospitalizationDepartment) {
        val moves = Hospitalizations.locations(old.id).filter { it.id != first.id }.mapNotNull { it.movedAt?.toJstDate() } +
            Hospitalizations.departments(old.id).filter { it.id != department.id }.mapNotNull { it.startDate }
        validate {
            check(input.admittedOn != null && input.admittedOn <= AppClock.today()) { "入院した日を、今日までの日付で入力してください" }
            check(input.roomId != null) { "入院中の患者には、病室が必要です" }
            check(input.admittedOn == null || moves.all { it >= input.admittedOn }) { "入院日が、転棟または転科より後になります" }
        }
    }

    /** 起算日の初期値は入院日とする。確認するまで、理由は空のままにする（UC-022） */
    private fun applied(input: HospitalizationInput, old: Hospitalization): Hospitalization {
        val isDateChanged = old.admittedOn != input.admittedOn
        val isStartGiven = input.feeStartDate != null && input.feeStartDate != input.admittedOn
        val isKept = !isDateChanged && (input.feeStartDate == null || input.feeStartDate == old.feeStartDate)
        return old.copy(
            admittedOn = input.admittedOn,
            feeStartDate = if (isKept) old.feeStartDate ?: input.admittedOn else input.feeStartDate ?: input.admittedOn,
            startDateReason = when {
                isKept && old.startDateReason != null -> old.startDateReason
                isStartGiven -> HospitalizationStartDateReason.通算
                else -> null
            },
            priorDays = if (isKept) old.priorDays else null,
            isCommunityCareTarget = input.isCommunityCareTarget, isOver90DaysExempt = input.isOver90DaysExempt, over90DaysReason = input.over90DaysReason,
            admissionSource = input.admissionSource, admissionSourceName = input.admissionSourceName, isEmergency = input.isEmergency,
        )
    }

    private fun location(input: HospitalizationInput, bed: Bed, old: HospitalizationLocation) = old.copy(
        wardId = bed.wardId, roomId = bed.roomId, bedPosition = input.bedPosition,
        movedAt = if (old.movedAt?.toJstDate() == input.admittedOn) old.movedAt else input.admittedOn?.atJst(),
        roomCharge = input.roomCharge ?: bed.roomId?.let { RoomTable.get(it).roomCharge },
    )

    private fun useMainInsurance(record: Hospitalization) {
        val date = record.admittedOn!!
        val insurance = HealthInsurances.of(record.patientId).firstOrNull { date in it.period } ?: return
        val combination = InsuranceCombinations.of(record.patientId)
            .first { it.record.patientHealthInsuranceId == insurance.id && it.record.patientAccidentInsuranceId == null && it.record.patientTrafficAccidentId == null && it.subsidyIds.isEmpty() }
        HospitalizationInsuranceTable.add(HospitalizationInsurance(0, record.id, combination.record.id, date))
    }
}
