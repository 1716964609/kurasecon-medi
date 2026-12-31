package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greater
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.or

/** BR-249。性別が分からない患者がいて決められないときは「不明」 */
enum class RoomSex { 男, 女, 混, 不明 }

enum class WardMovementKind { 入院, 移動, 退院 }

data class WardPatient(
    val hospitalizationId: Long,
    val patient: Patient,
    @GraphQLDescription("氏名の横に出す、アレルギーと感染症の注意（BR-223）") val alerts: PatientAlerts,
    val department: Department?,
    val doctor: Staff?,
    @GraphQLDescription("室内の位置") val bedPosition: Int?,
    @GraphQLDescription("選んだ日に、入院何日目か") val dayNumber: Int,
    val plannedDischargeOn: LocalDate?,
    @GraphQLDescription("選んだ日から退院予定日までの日数") val daysUntilDischarge: Int?,
)

data class RoomStatus(
    @GraphQLDescription("病床数、室料差額、備考を含む") val room: Room,
    @GraphQLDescription("使用中の病床数（BR-246）") val occupiedBeds: Int,
    @GraphQLDescription("在室している患者の男女。誰もいなければ空（BR-249）") val sex: RoomSex?,
    val patients: List<WardPatient>,
)

data class WardOccupancy(val ward: Ward, val bedCount: Int, @GraphQLDescription("使用中の病床数（BR-246）") val occupiedBeds: Int, @GraphQLDescription("空き") val vacantBeds: Int)

@GraphQLDescription("すべての病棟の使用中の病床と空き")
data class WardOverview(
    val date: LocalDate,
    val wards: List<WardOccupancy>,
    val bedCount: Int,
    val occupiedBeds: Int,
    @GraphQLDescription("稼働率（%、小数 1 桁）。使用中の病床数の合計を病床数の合計で割る（BR-247）。病床がなければ空") val occupancyRate: BigDecimal?,
)

data class WardDetail(val occupancy: WardOccupancy, val rooms: List<RoomStatus>)

@GraphQLDescription("これからの入院、移動、退院。完了したものは出さない（BR-248）")
data class WardMovement(
    val kind: WardMovementKind,
    val hospitalizationId: Long,
    val patient: Patient,
    @GraphQLDescription("予定の日。入院日が未定なら空") val plannedOn: LocalDate?,
    val fromWard: Ward?,
    val fromRoom: Room?,
    val toWard: Ward?,
    val toRoom: Room?,
)

data class WardStatus(
    val date: LocalDate,
    @GraphQLDescription("選んだ病棟。省けば、すべての病棟（A2）") val wards: List<WardDetail>,
    @GraphQLDescription("病床未割当：病棟または病室が決まっていない入院予定の患者") val unassigned: List<WardMovement>,
    @GraphQLDescription("入室予定") val arrivals: List<WardMovement>,
    @GraphQLDescription("退室予定") val departures: List<WardMovement>,
)

/** その日の病棟の状況。患者が増えても、決まった本数の SQL で読む */
private class WardBoard(private val date: LocalDate) {
    private val isFuture = date > AppClock.today()
    private val endOfDay: OffsetDateTime = date.plusDays(1).atJst()

    private val allWards = WardTable.listAll().associateBy { it.id }
    private val allRooms = RoomTable.listAll().associateBy { it.id }
    private val stays = HospitalizationTable.list {
        (HospitalizationTable.status inList Hospitalizations.STAYING + HospitalizationStatus.入院予定) or
            ((HospitalizationTable.status eq HospitalizationStatus.退院済) and (HospitalizationTable.dischargedOn greater date))
    }
    private val locations = HospitalizationLocationTable.list { HospitalizationLocationTable.hospitalizationId inList stays.map { it.id } }
        .sortedWith(compareBy(nullsLast<OffsetDateTime>()) { l: HospitalizationLocation -> l.movedAt }.thenBy { it.id }).groupBy { it.hospitalizationId }
    private val departments = HospitalizationDepartmentTable.list { HospitalizationDepartmentTable.hospitalizationId inList stays.map { it.id } }
        .sortedWith(compareBy(nullsLast<LocalDate>()) { d: HospitalizationDepartment -> d.startDate }.thenBy { it.id }).groupBy { it.hospitalizationId }
    private val patients = PatientTable.listByIds(stays.map { it.patientId })

    /** 病棟と病室は、内容を変えると新しい 1 件になる。名前を変えても、同じ場所とみなす（BR-277） */
    private fun placeOf(room: Room) = room.placeId

    /** BR-246：退院した日は数えない。未来の日付では、入院と退院の予定も当てはめる */
    private fun isPresent(stay: Hospitalization): Boolean {
        val admittedOn = stay.admittedOn ?: return false
        if (admittedOn > date) return false
        return when (stay.status) {
            HospitalizationStatus.入院予定 -> isFuture
            HospitalizationStatus.入院中 -> true
            HospitalizationStatus.退院予定 -> !isFuture || stay.dischargedOn!! > date
            HospitalizationStatus.退院済 -> stay.dischargedOn!! > date
        }
    }

    private fun locationOf(stay: Hospitalization) = locations[stay.id].orEmpty().lastOrNull { (it.isCompleted || isFuture) && it.movedAt != null && it.movedAt.isBefore(endOfDay) }

    private val present: Map<Long, List<Pair<Hospitalization, HospitalizationLocation>>> = stays.filter(::isPresent)
        .mapNotNull { stay -> locationOf(stay)?.takeIf { it.roomId != null }?.let { stay to it } }
        .groupBy { (_, location) -> placeOf(allRooms.getValue(location.roomId!!)) }

    /** その日に有効な病室。使用を終えた病室にも、患者がいるうちは示す */
    private val rooms: Map<Ward, List<Room>> = run {
        val usable = allRooms.values.filter { date in it.period && date in allWards.getValue(it.wardId).period }
        val places = usable.map(::placeOf).toSet()
        val closed = present.filterKeys { it !in places }.values.map { allRooms.getValue(it.first().second.roomId!!) }
        val wards = allWards.values.filter { date in it.period }
        val byWard = (usable + closed).groupBy { allWards.getValue(it.wardId).placeId }
        val closedWards = closed.map { allWards.getValue(it.wardId) }.filter { ward -> wards.none { it.placeId == ward.placeId } }.distinctBy { it.placeId }
        (wards + closedWards).sortedBy { it.id }.associateWith { ward -> byWard[ward.placeId].orEmpty().sortedWith(compareBy({ it.name }, { it.id })) }
    }

    private fun occupancy(ward: Ward): WardOccupancy {
        val beds = rooms.getValue(ward).sumOf { it.bedCount }
        val occupied = rooms.getValue(ward).sumOf { present[placeOf(it)].orEmpty().size }
        return WardOccupancy(ward, beds, occupied, maxOf(beds - occupied, 0))
    }

    fun overview(): WardOverview {
        val wards = rooms.keys.map(::occupancy)
        val beds = wards.sumOf { it.bedCount }
        val occupied = wards.sumOf { it.occupiedBeds }
        return WardOverview(date, wards, beds, occupied, if (beds == 0) null else BigDecimal(occupied * 100).divide(BigDecimal(beds), 1, RoundingMode.HALF_UP))
    }

    fun status(selected: Ward?): WardStatus {
        val wards = rooms.keys.filter { selected == null || it.placeId == selected.placeId }
        val shown = wards.flatMap { rooms.getValue(it) }.flatMap { present[placeOf(it)].orEmpty() }.map { it.first }
        val current = shown.associate { stay -> stay.id to departments[stay.id].orEmpty().lastOrNull { (it.isCompleted || isFuture) && it.startDate != null && it.startDate <= date } }
        val departmentNames = DepartmentTable.listByIds(current.values.mapNotNull { it?.departmentId })
        val doctors = StaffTable.listByIds(current.values.mapNotNull { it?.doctorId })
        val alerts = Precautions.alerts(shown.map { it.patientId })
        fun patient(stay: Hospitalization, location: HospitalizationLocation): WardPatient {
            val leaving = stay.dischargedOn.takeIf { stay.status == HospitalizationStatus.退院予定 }
            return WardPatient(
                stay.id, patients.getValue(stay.patientId), alerts.getValue(stay.patientId), current[stay.id]?.let { departmentNames[it.departmentId] }, current[stay.id]?.let { doctors[it.doctorId] },
                location.bedPosition, Hospitalizations.dayNumber(stay, date), leaving, leaving?.let { ChronoUnit.DAYS.between(date, it).toInt() },
            )
        }
        val details = wards.map { ward ->
            WardDetail(occupancy(ward), rooms.getValue(ward).map { room ->
                val here = present[placeOf(room)].orEmpty().sortedWith(compareBy({ it.second.bedPosition ?: Int.MAX_VALUE }, { it.first.id })).map { (stay, location) -> patient(stay, location) }
                RoomStatus(room, here.size, sexOf(here.map { it.patient.sex }.toSet()), here)
            })
        }
        val movements = movements()
        fun isSelected(ward: Ward?) = selected == null || ward?.name == selected.name
        return WardStatus(
            date, details,
            movements.filter { it.kind == WardMovementKind.入院 && it.toRoom == null },
            movements.filter { it.kind != WardMovementKind.退院 && isSelected(it.toWard) },
            movements.filter { it.kind != WardMovementKind.入院 && isSelected(it.fromWard) && (selected == null || it.toWard?.name != selected.name) },
        )
    }

    private fun sexOf(sexes: Set<PatientSex>): RoomSex? = when {
        sexes.isEmpty() -> null
        sexes.containsAll(setOf(PatientSex.男, PatientSex.女)) -> RoomSex.混
        PatientSex.不明 in sexes -> RoomSex.不明
        else -> if (PatientSex.男 in sexes) RoomSex.男 else RoomSex.女
    }

    /** BR-248：完了していない予定。未来の日付では、その日より前の予定は済んだものとして出さない */
    private fun movements(): List<WardMovement> = stays.flatMap { stay ->
        val patient = patients.getValue(stay.patientId)
        val places = locations[stay.id].orEmpty()
        val now = places.lastOrNull { it.isCompleted }
        fun movement(kind: WardMovementKind, on: LocalDate?, from: HospitalizationLocation?, to: HospitalizationLocation?) = WardMovement(
            kind, stay.id, patient, on, from?.let { allWards.getValue(it.wardId) }, from?.roomId?.let(allRooms::getValue), to?.let { allWards.getValue(it.wardId) }, to?.roomId?.let(allRooms::getValue),
        )
        when (stay.status) {
            HospitalizationStatus.退院済 -> emptyList()
            HospitalizationStatus.入院予定 -> listOf(movement(WardMovementKind.入院, stay.admittedOn, null, places.firstOrNull()))
            else -> places.filter { !it.isCompleted }.map { movement(WardMovementKind.移動, it.movedAt?.toJstDate(), now, it) } +
                listOfNotNull(stay.dischargedOn.takeIf { stay.status == HospitalizationStatus.退院予定 }?.let { movement(WardMovementKind.退院, it, now, null) })
        }
    }.filter { !isFuture || it.plannedOn == null || it.plannedOn >= date }.sortedWith(compareBy(nullsLast<LocalDate>()) { m: WardMovement -> m.plannedOn }.thenBy { it.hospitalizationId })
}

class WardStatusQuery : Query {
    @GraphQLDescription("UC-077 手順 2：病棟ごとの使用中の病床数と空き、すべての病棟の稼働率。日付を省けば今日")
    fun wardOverview(date: LocalDate? = null): WardOverview = WardBoard(date ?: AppClock.today()).overview()

    @GraphQLDescription("UC-077 手順 4～6：病室ごとの患者と、病床未割当、入室予定、退室予定。病棟を省けば、すべての病棟（A2）")
    fun wardStatus(wardId: Long? = null, date: LocalDate? = null): WardStatus = WardBoard(date ?: AppClock.today()).status(wardId?.let(WardTable::get))
}

class WardStatusMutation : Mutation {
    @GraphQLDescription("UC-077 A3：病室の備考を直す。空なら消す")
    fun updateRoomMemo(roomId: Long, memo: String? = null): Room = RoomTable.save(RoomTable.lock(roomId).copy(memo = memo?.trim()?.ifEmpty { null }))
}
