package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

class Uc077WardStatusTest : KuraseconTest() {
    private val movement = "kind plannedOn patient { id } fromWard { name } fromRoom { name } toWard { name } toRoom { name }"
    private val select = "date wards { occupancy { ward { name } bedCount occupiedBeds vacantBeds } rooms { occupiedBeds sex room { id name bedCount roomCharge memo } " +
        "patients { patient { id } department { name } doctor { name } dayNumber plannedDischargeOn daysUntilDischarge } } } " +
        "unassigned { $movement } arrivals { $movement } departures { $movement }"

    private inner class Scene {
        val clinic = clinic()
        val doctor = clinic.doctor(input = mapOf("name" to "架空 担当医"))
        val nurse = clinic.staff(occupation = "看護師")
        val east = clinic.ward("架空病棟")
        val west = clinic.ward("架空の西病棟")
        val e1 = clinic.room(east, "101", "bedCount" to 2, "roomCharge" to "5500", "memo" to "架空の備考")
        val e2 = clinic.room(east, "102", "bedCount" to 1)
        val w1 = clinic.room(west, "201", "bedCount" to 7)

        fun place(ward: Long, room: Long?) = arrayOf<Pair<String, Any?>>("wardId" to ward, "roomId" to room)
        fun patient(sex: String = "女") = clinic.patient(more = arrayOf("sex" to sex))
        fun admit(ward: Long, room: Long, on: String = "2026-06-15", sex: String = "女"): Pair<Long, Long> = patient(sex).let { it to clinic.admit(it, doctor, on, *place(ward, room)) }
        fun status(ward: Long? = null, date: String? = null): JsonNode = nurse.query("wardStatus", "wardId" to ward, "date" to date, select = select)
        fun overview(date: String? = null): JsonNode = nurse.query("wardOverview", "date" to date, select = "bedCount occupiedBeds occupancyRate wards { ward { name } bedCount occupiedBeds vacantBeds }")
        fun move(stay: Long, ward: Long, room: Long?, at: String) =
            clinic.admin.mutate("planTransfer", "hospitalizationId" to stay, "input" to mapOf("movedAt" to at, "wardId" to ward, "roomId" to room), select = "id").recordId
        fun complete(move: Long) = clinic.admin.mutate("completeTransfer", "id" to move, select = "hospitalization { id }")
        fun leave(stay: Long, on: String) = clinic.admin.mutate("planDischarge", "hospitalizationId" to stay, "plannedOn" to on, select = "hospitalization { id }")
        fun discharge(stay: Long, on: String) = clinic.admin.mutate("completeDischarge", "hospitalizationId" to stay, "dischargeDestination" to "自宅", "dischargedOn" to on, select = "hospitalization { id }")
    }

    private fun JsonNode.room(name: String) = this["wards"].rows.flatMap { it["rooms"].rows }.first { it["room"].text("name") == name }
    private fun JsonNode.patients(name: String) = room(name)["patients"].rows.map { it["patient"].recordId }
    private fun JsonNode.moves(list: String) = this[list].rows.map { it.text("kind") to it["patient"].recordId }

    @Test
    fun `UC-077 病棟ごとの使用中の病床と空きを見て、病棟を選ぶと、病室ごとに患者と、退院までの日数が分かる`(): Unit = with(Scene()) {
        val (first, stay) = admit(east, e1, "2026-06-13")
        admit(west, w1)
        leave(stay, "2026-06-20")
        assertEquals(
            listOf(listOf<String?>("架空病棟", "3", "1", "2"), listOf("架空の西病棟", "7", "1", "6")),
            overview()["wards"].rows.map { listOf(it["ward"].text("name"), it.text("bedCount"), it.text("occupiedBeds"), it.text("vacantBeds")) },
        )
        val shown = status(east)
        assertEquals("2026-06-15" to 1, shown.text("date") to shown["wards"].size())
        val room = shown.room("101")
        assertEquals(listOf<String?>("1", "女", "架空の備考", "5500.00"), listOf(room.text("occupiedBeds"), room.text("sex"), room["room"].text("memo"), room["room"].text("roomCharge")))
        val patient = room["patients"][0]
        assertEquals(first, patient["patient"].recordId)
        assertEquals(
            listOf<String?>("内科", "架空 担当医", "3", "2026-06-20", "5"),
            listOf(patient["department"].text("name"), patient["doctor"].text("name"), patient.text("dayNumber"), patient.text("plannedDischargeOn"), patient.text("daysUntilDischarge")),
        )
        assertEquals("0" to null, shown.room("102").let { it.text("occupiedBeds") to it.text("sex") })
    }

    @Test
    fun `UC-077 A1 BR-246 過去の日は完了した移動だけで、退院した日は数えず、未来の日は予定も当てはめる`(): Unit = with(Scene()) {
        val (moved, movedStay) = admit(east, e1, "2026-06-10")
        complete(move(movedStay, west, w1, "2026-06-12T10:00:00+09:00"))
        val (left, leftStay) = admit(east, e1, "2026-06-10")
        discharge(leftStay, "2026-06-13")
        val (leaving, leavingStay) = admit(east, e2, "2026-06-10")
        leave(leavingStay, "2026-06-18")
        move(movedStay, east, e1, "2026-06-17T10:00:00+09:00")
        val coming = patient().also { clinic.plan(it, doctor, "2026-06-18", *place(east, e2)) }

        assertEquals(listOf(moved, left), status(date = "2026-06-11").patients("101"))
        assertEquals(listOf(left) to listOf(moved), status(date = "2026-06-12").let { it.patients("101") to it.patients("201") })
        assertEquals(emptyList(), status(date = "2026-06-13").patients("101"), "退院した日は数えない")
        assertEquals(listOf(listOf(), listOf(leaving), listOf(moved)), status().let { now -> listOf("101", "102", "201").map { now.patients(it) } }, "今日は、予定を当てはめない")
        assertEquals(listOf(listOf(moved), listOf(leaving), listOf()), status(date = "2026-06-17").let { day -> listOf("101", "102", "201").map { day.patients(it) } })
        val future = status(date = "2026-06-18")
        assertEquals(listOf(moved) to listOf(coming), future.patients("101") to future.patients("102"))
        assertEquals("1", future.room("102")["patients"][0].text("dayNumber"))
    }

    @Test
    fun `UC-077 A2 すべての病棟を選ぶと、病棟名を添えて全病棟の患者を示す`(): Unit = with(Scene()) {
        val (inEast, _) = admit(east, e1)
        val (inWest, _) = admit(west, w1)
        val shown = status()
        assertEquals(listOf<String?>("架空病棟", "架空の西病棟"), shown["wards"].rows.map { it["occupancy"]["ward"].text("name") })
        assertEquals(listOf(inEast) to listOf(inWest), shown.patients("101") to shown.patients("201"))
    }

    @Test
    fun `UC-077 A3 病棟職員が病室の備考を直すと、病室に示される`(): Unit = with(Scene()) {
        nurse.mutate("updateRoomMemo", "roomId" to e2, "memo" to "窓の修理中", select = "id")
        assertEquals("窓の修理中", status(east).room("102")["room"].text("memo"))
        nurse.mutate("updateRoomMemo", "roomId" to e2, "memo" to "", select = "id")
        assertEquals(null, status(east).room("102")["room"].text("memo"))
    }

    @Test
    fun `BR-247 すべての病棟の稼働率は、使用中の合計を病床数の合計で割り、病棟ごとの率を平均しない`(): Unit = with(Scene()) {
        admit(east, e1)
        admit(east, e1)
        admit(east, e2)
        // 東は 3/3、西は 0/7。病棟ごとの平均なら 50% だが、合計では 3/10
        assertEquals(listOf<String?>("10", "3", "30.0"), listOf("bedCount", "occupiedBeds", "occupancyRate").map(overview()::text))
    }

    @Test
    fun `BR-248 病床未割当、入室予定、退室予定を分けて示し、完了したものは出さない`(): Unit = with(Scene()) {
        val undecided = patient().also { clinic.plan(it, doctor, null, *place(west, null)) }
        val coming = patient().also { clinic.plan(it, doctor, "2026-06-16", *place(east, e2)) }
        val (transferred, toWest) = admit(east, e1)
        move(toWest, west, w1, "2026-06-17T10:00:00+09:00")
        val (discharged, leaving) = admit(east, e1)
        leave(leaving, "2026-06-18")
        val (inWest, toEast) = admit(west, w1)
        val arriving = move(toEast, east, e1, "2026-06-15T09:00:01+09:00")
        val shown = status(east)
        assertEquals(listOf<Pair<String?, Long>>("入院" to undecided), shown.moves("unassigned"))
        assertEquals(listOf<Pair<String?, Long>>("移動" to inWest, "入院" to coming), shown.moves("arrivals"))
        assertEquals(listOf<Pair<String?, Long>>("移動" to transferred, "退院" to discharged), shown.moves("departures"))
        val move = shown["departures"][0]
        assertEquals(listOf<String?>("2026-06-17", "架空病棟", "101", "架空の西病棟", "201"), listOf(move.text("plannedOn"), move["fromWard"].text("name"), move["fromRoom"].text("name"), move["toWard"].text("name"), move["toRoom"].text("name")))
        at("2026-06-15T10:00")
        discharge(leaving, "2026-06-15")
        complete(arriving)
        val after = status(east)
        assertEquals(listOf<Pair<String?, Long>>("入院" to coming), after.moves("arrivals"))
        assertEquals(listOf<Pair<String?, Long>>("移動" to transferred), after.moves("departures"))
        assertEquals(3, status()["arrivals"].size(), "すべての病棟では、西への移動と、病室が未定の入院も入る")
    }

    @Test
    fun `BR-249 病室の男女を、男、女、混で示し、誰もいなければ示さない`(): Unit = with(Scene()) {
        admit(east, e1, sex = "男")
        admit(east, e2, sex = "女")
        fun sexes() = status().let { shown -> listOf("101", "102", "201").map { shown.room(it).text("sex") } }
        assertEquals(listOf("男", "女", null), sexes())
        admit(east, e1, sex = "女")
        assertEquals(listOf("混", "女", null), sexes())
    }

    @Test
    fun `UC-077 病床数を変えて病室が新しい 1 件になっても、在室している患者はそのまま示される`(): Unit = with(Scene()) {
        val (patient, _) = admit(east, e1, "2026-06-10")
        clinic.admin.mutate("changeRoom", "roomId" to e1, "effectiveFrom" to "2026-06-15", "input" to mapOf("name" to "101", "bedCount" to 4), select = "id")
        assertEquals(listOf(patient) to "4", status(east).let { it.patients("101") to it.room("101")["room"].text("bedCount") })
        assertEquals("2", status(east, "2026-06-14").room("101")["room"].text("bedCount"))
    }

    @Test
    fun `UC-077 ほかの医療機関の病棟は見えず、備考も書けない`(): Unit = with(Scene()) {
        admit(east, e1)
        val stranger = clinic("別の架空病院").admin
        assertEquals("NOT_FOUND", stranger.refusedQuery("wardStatus", "wardId" to east, select = select).code)
        assertTrue(stranger.query("wardStatus", select = select)["wards"].isEmpty)
        assertEquals("NOT_FOUND", stranger.refused("updateRoomMemo", "roomId" to e1, "memo" to "x", select = "id").code)
    }
}
