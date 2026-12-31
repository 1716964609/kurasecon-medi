package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertEquals

/** 病棟や病室の内容を変えると新しい 1 件になるが、入院は変える前の番号を指したままになる */
class Uc001WardVersionsTest : KuraseconTest() {
    private val select = "ward { id isDpc } room { id bedCount }"

    /** 6 月 10 日から入院している患者がいて、6 月 15 日に病棟が DPC の対象になる */
    private inner class Scene {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val nurse = clinic.staff(occupation = "看護師")
        val old = clinic.ward()
        val oldRoom = clinic.room(old)
        val patient = clinic.patient()
        val stay = clinic.admit(patient, doctor, "2026-06-10")
        val new by lazy { change("2026-06-15") }
        val newRoom by lazy { roomOf(new) }

        fun change(from: String, name: String = "架空病棟", id: Long = old): Long = clinic.admin.mutate(
            "changeWard", "wardId" to id, "effectiveFrom" to from, "input" to mapOf("name" to name, "wardType" to "一般", "isCommunityCare" to false, "isDpc" to true), select = "id",
        ).recordId
        fun roomOf(ward: Long) = clinic.admin.query("hospitalSettings", select = "wards { rooms { id wardId } }")["wards"].rows.flatMap { it["rooms"].rows }.first { it["wardId"].asLong() == ward }.recordId
        fun view(id: Long = stay) = clinic.admin.query("hospitalization", "id" to id, select = select)
    }

    private fun Clinic.places(vararg filter: Pair<String, Any?>) = admin.query("inpatients", *filter, select = "hospitalization { id }").rows.map { it["hospitalization"].recordId }

    @Test
    fun `BR-277 UC-001 病棟の内容を変えた後も、入院中の患者は新しい病棟の一覧に出て、新しい内容で示される`(): Unit = with(Scene()) {
        assertEquals(listOf(new, newRoom), view().let { listOf(it["ward"].recordId, it["room"].recordId) })
        assertEquals("true", view()["ward"].text("isDpc"))
        for (ward in listOf(new, old)) assertEquals(listOf(stay), clinic.places("wardId" to ward), "どちらの番号で引いても、同じ病棟とみなす")
        assertEquals(emptyList(), clinic.places("wardId" to clinic.ward("別の病棟")))
    }

    @Test
    fun `BR-277 UC-001 病室だけを変えた後も、入院中の患者は新しい病室で示される`(): Unit = with(Scene()) {
        val room = clinic.admin.mutate("changeRoom", "roomId" to oldRoom, "effectiveFrom" to "2026-06-15", "input" to mapOf("name" to "101", "bedCount" to 2), select = "id").recordId
        assertEquals(room to "2", view()["room"].let { it.recordId to it.text("bedCount") })
    }

    @Test
    fun `BR-277 UC-001 まだ来ていない日からの変更では、今の内容を示し、退院した患者には退院の日の内容を示す`(): Unit = with(Scene()) {
        val future = change("2026-07-01")
        assertEquals(old, view()["ward"].recordId)
        clinic.admin.mutate("completeDischarge", "hospitalizationId" to stay, "dischargeDestination" to "自宅", select = "hospitalization { id }")
        at("2026-07-01T09:00")
        assertEquals(old, view()["ward"].recordId)
        assertEquals(future, view(clinic.admit(clinic.patient(), doctor, "2026-07-01", "wardId" to future, "roomId" to roomOf(future)))["ward"].recordId)
    }

    @Test
    fun `BR-277 病棟の番号で絞る一覧は、変えた後の番号でも、前からいる患者を返す`(): Unit = with(Scene()) {
        val header = mapOf("hospitalizationId" to stay)
        val order = nurse.mutate("orderInjection", "header" to header + ("doctorId" to doctor.staffId), "input" to injection(), select = "order { id }")["order"].recordId
        val category = nurse.query("measurementCategories", select = "category { id }")[0]["category"].recordId
        for ((ward, room) in listOf(new to newRoom, old to oldRoom)) {
            assertEquals(listOf(patient), nurse.query("wardMeasurementSheets", "wardId" to ward, "measurementCategoryId" to category, select = "patient { id }").rows.map { it["patient"].recordId })
            assertEquals(listOf(patient), nurse.query("patientList", "category" to "入院中", "wardId" to ward, select = "patient { patient { id } }").rows.map { it["patient"]["patient"].recordId })
            assertEquals("1", nurse.query("patientListCounts", "wardId" to ward, select = "category count").rows.first { it.text("category") == "入院中" }.text("count"))
            assertEquals(listOf(order), nurse.query("orderRequests", "wardId" to ward, "roomId" to room, select = "request { order { id } }").rows.map { it["request"]["order"].recordId })
            assertEquals(1, nurse.query("scheduledTasks", "from" to "2026-06-15", "wardId" to ward, select = "task { id }").size())
        }
        assertEquals(0, nurse.query("scheduledTasks", "from" to "2026-06-15", "wardId" to clinic.ward("別の病棟"), select = "task { id }").size())
    }

    private fun Scene.injection(): Map<String, Any?> {
        Masters.register(clinic.admin, "2026-06-01", "medicines" to listOf(Masters.medicine("61", form = "注射")))
        return clinic.injectionInput(clinic.medicine("61", form = "注射", unit = "mL"))
    }

    @Test
    fun `BR-277 UC-001 UC-077 病棟と病室の名前を変えても、入院中の患者は同じ病棟と病室にいる`(): Unit = with(Scene()) {
        val renamed = change("2026-06-15", "架空の新しい病棟")
        val moved = roomOf(renamed)
        val room = clinic.admin.mutate("changeRoom", "roomId" to moved, "effectiveFrom" to "2026-06-16", "input" to mapOf("name" to "501", "bedCount" to 2), select = "id").recordId
        assertEquals(listOf(renamed, moved), view().let { listOf(it["ward"].recordId, it["room"].recordId) })
        at("2026-06-16T09:00")
        assertEquals(room, view()["room"].recordId)
        for (ward in listOf(renamed, old)) assertEquals(listOf(stay), clinic.places("wardId" to ward))
        val status = clinic.admin.query("wardStatus", "wardId" to renamed, select = "wards { rooms { room { id name } patients { hospitalizationId } } }")["wards"][0]["rooms"].rows.single()
        assertEquals("501" to listOf(stay), status["room"].text("name") to status["patients"].rows.map { it["hospitalizationId"].asLong() })
        // 前の名前で新しく登録した病棟は、別の病棟になる
        assertEquals(emptyList(), clinic.places("wardId" to clinic.admin.mutate("registerWard", "input" to mapOf("name" to "架空病棟", "wardType" to "一般", "isCommunityCare" to false, "validFrom" to "2026-06-15"), select = "id").recordId))
    }

    @Test
    fun `BR-277 UC-001 先に始まる内容があるとき、名前を変えて期間を重ねることはできない`(): Unit = with(Scene()) {
        change("2026-07-01")
        val input = mapOf("name" to "架空の別の名前", "wardType" to "一般", "isCommunityCare" to false)
        clinic.admin.refused("changeWard", "wardId" to old, "effectiveFrom" to "2026-06-20", "input" to input, select = "id")
    }

    @Test
    fun `BR-277 UC-026 他の医療機関を受診した日の病棟の内容で、説明を書く`(): Unit = with(Scene()) {
        new
        fun isDpc(on: String) = clinic.admin.query("prepareOutsideVisit", "hospitalizationId" to stay, "visitedOn" to on, select = "ward { isDpc }")["ward"].text("isDpc")
        assertEquals(listOf<String?>("false", "true"), listOf("2026-06-14", "2026-06-15").map(::isDpc))
    }

    @Test
    fun `BR-277 UC-023 UC-024 病棟を変える前に立てた予定も、変えた後の病棟で完了できる`(): Unit = with(Scene()) {
        val planned = clinic.plan(clinic.patient(), doctor, "2026-06-16")
        val room = clinic.room(old, "102")
        val move = clinic.admin.mutate(
            "planTransfer", "hospitalizationId" to stay, "input" to mapOf("movedAt" to "2026-06-16T10:00:00+09:00", "wardId" to old, "roomId" to room), select = "id",
        ).recordId
        new
        at("2026-06-16T12:00")
        assertEquals(new, clinic.admin.mutate("completeAdmission", "id" to planned, select = select)["ward"].recordId)
        assertEquals(new, clinic.admin.mutate("completeTransfer", "id" to move, select = select)["ward"].recordId)
        assertEquals(listOf(stay, planned).sorted(), clinic.places("wardId" to new).sorted())
    }

    @Test
    fun `BR-277 UC-023 画面に出ている新しい病棟の番号のまま、前からの入院の内容を直せる`(): Unit = with(Scene()) {
        val input = clinic.admissionInput(doctor, "2026-06-10", "wardId" to new, "roomId" to newRoom, "admissionSource" to "家庭")
        val saved = clinic.admin.mutate("updateHospitalization", "id" to stay, "input" to input, select = "$select hospitalization { admissionSource } location { wardId roomId }")
        assertEquals("家庭", saved["hospitalization"].text("admissionSource"))
        assertEquals(new, saved["ward"].recordId)
        assertEquals(listOf(old, oldRoom), listOf("wardId", "roomId").map { saved["location"][it].asLong() }, "入院した日の病棟と病室を指す")
        assertEquals(listOf<String?>("$old"), clinic.admin.query("movementHistory", "hospitalizationId" to stay, select = "locations { wardId }")["locations"].texts("wardId"))
    }
}
