package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.serialize
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.innerJoin
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.select

/** 病床を使い始める、または空ける時点。[time] がなければ、日付だけが分かっている */
private data class Moment(val date: LocalDate, val time: OffsetDateTime?) {
    /** 同じ日で、どちらかの時刻が分からなければ、前後を決められないので false */
    fun isBefore(other: Moment) = if (date != other.date) date < other.date else time != null && other.time != null && time.isBefore(other.time)

    companion object {
        /** 日付だけを入力した予定は、その日の 0 時になっている */
        fun of(at: OffsetDateTime) = Moment(at.toJstDate(), at.takeIf { !it.isEqual(it.toJstDate().atJst()) })
    }
}

/** 一人の患者が、一つの病床を使う期間。[to] がなければ、空く日が決まっていない */
private data class BedUse(val hospitalizationId: Long, val roomId: Long, val position: Int, val from: Moment, val to: Moment?, val isActual: Boolean, val hasLeft: Boolean) {
    /** 実際に使っていて、まだ空けていない */
    private val isInUse = isActual && !hasLeft

    fun overlaps(other: BedUse): Boolean = from.isBeforeEnd(other.endAgainst(this)) && other.from.isBeforeEnd(endAgainst(other))

    private fun Moment.isBeforeEnd(end: Moment?) = end == null || isBefore(end)

    /** 実際に入る患者に対しては、空ける予定があっても、空けるまでは使っているとみなす */
    private fun endAgainst(other: BedUse) = if (isInUse && other.isActual) null else to
}

/** 二人の患者を、同じ期間に同じ病床へ割り当てない（BR-280） */
object BedOccupancy {
    private data class Conflict(val otherId: Long, val room: String, val position: Int, val use: BedUse, val isInUse: Boolean) {
        /** 予定どうしの重なりと、実際に二人が使う重なりは、別に数える。予定の時刻が過ぎて重なっていても、実際に入るときは断る */
        val key = listOf(otherId, room, position, isInUse)
    }

    /** [action] で、新しい重なりができたら断る。前から重なっていた登録を直したり、退院させたりすることは妨げない */
    fun <T> guarding(hospitalizationId: Long?, action: () -> T, idOf: (T) -> Long): T {
        serialize("beds")
        val before = hospitalizationId?.let(::conflictsOf).orEmpty().map { it.key }.toSet()
        val result = action()
        val conflict = conflictsOf(idOf(result)).firstOrNull { it.key !in before } ?: return result
        val patient = PatientTable.get(HospitalizationTable.get(conflict.otherId).patientId)
        val end = conflict.use.to?.let { "${it.date} まで" } ?: "空く日が決まらないまま"
        val state = if (conflict.use.isActual) "使っています" else "使う予定です"
        reject("病室「${conflict.room}」の ${conflict.position} 番の病床は、患者番号 ${patient.patientNumber} の患者が、${conflict.use.from.date} から$end$state", "BR-280")
    }

    fun <T> guarding(hospitalizationId: Long, action: () -> T): T = guarding(hospitalizationId, action) { hospitalizationId }

    private fun conflictsOf(hospitalizationId: Long): List<Conflict> {
        val stay = HospitalizationTable.find(hospitalizationId) ?: return emptyList()
        val own = usesOf(listOf(stay), Hospitalizations.locations(stay.id))
        if (own.isEmpty()) return emptyList()
        // 病棟と病室の内容を変えた後の、版の違う病室も、同じ病室とみなす（BR-277）
        val places = PlaceVersions.of(emptyList(), own.map { it.roomId }.toSet())
        val since = own.minOf { it.from.date }
        val others = HospitalizationLocationTable.innerJoin(HospitalizationTable, { this.hospitalizationId }, { id }).select(HospitalizationTable.columns).where {
            (HospitalizationLocationTable.roomId inList places.roomIds) and (HospitalizationTable.id neq stay.id) and
                ((HospitalizationTable.status neq HospitalizationStatus.退院済) or HospitalizationTable.dischargedOn.isNull() or (HospitalizationTable.dischargedOn greaterEq since))
        }.map(HospitalizationTable::read).distinctBy { it.id }
        val locations = HospitalizationLocationTable.list { HospitalizationLocationTable.hospitalizationId inList others.map { it.id } }
        val uses = usesOf(others, locations).filter { it.roomId in places.roomIds }
        return own.flatMap { mine ->
            uses.filter { it.position == mine.position && places.isSameRoom(it.roomId, mine.roomId) && it.overlaps(mine) }
                .map { Conflict(it.hospitalizationId, places.nameOf(mine.roomId), mine.position, it, mine.isActual && it.isActual) }
        }
    }

    private fun usesOf(stays: List<Hospitalization>, locations: List<HospitalizationLocation>): List<BedUse> {
        val rooms = RoomTable.listByIds(locations.filter { it.bedPosition == null }.mapNotNull { it.roomId }.toSet())
        val moves = locations.filter { it.movedAt != null }.groupBy { it.hospitalizationId }
        val now = Moment.of(AppClock.now())
        return stays.flatMap { stay ->
            val own = moves[stay.id].orEmpty().sortedWith(compareBy({ it.movedAt }, { it.id }))
            val discharge = stay.dischargedAt?.let(Moment::of) ?: stay.dischargedOn?.let { Moment(it, null) }
            own.mapIndexedNotNull { i, location ->
                // 病室か位置が決まっていなければ、どの病床か分からない。病床が一つの病室では、位置がなくても決まる
                val roomId = location.roomId ?: return@mapIndexedNotNull null
                val position = location.bedPosition ?: 1.takeIf { rooms.getValue(roomId).bedCount == 1 } ?: return@mapIndexedNotNull null
                val next = own.getOrNull(i + 1)
                val hasLeft = if (next != null) next.isCompleted else stay.status == HospitalizationStatus.退院済
                val end = next?.movedAt?.let(Moment::of) ?: discharge
                // 空ける予定の日を過ぎても、まだ使っている
                val actualEnd = if (location.isCompleted && !hasLeft && end != null && end.isBefore(now)) now else end
                BedUse(stay.id, roomId, position, Moment.of(location.movedAt!!), actualEnd, location.isCompleted, hasLeft)
            }
        }
    }
}
