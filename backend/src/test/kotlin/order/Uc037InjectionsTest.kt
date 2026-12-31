package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.medicine
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

/** 薬は、すべて架空のもの */
class Uc037InjectionsTest : KuraseconTest() {
    private val select = "order { id status kind startDate endDate } content { ... on Injection { rps { rp { injectionTechnique infusionRate days intervalDays } items { name item { dose unit } } } } }"
    private val taskSelect = "task { id scheduledDate scheduledTime timing status } order { id status } rp { rp { injectionTechnique } items { name } } patient { id } wardName record { result performerId performedAt verifiedByBarcode comment }"

    private inner class Scene(val clinic: Clinic, val doctor: User) {
        val nurse = clinic.staff(occupation = "看護師")
        val patient = clinic.patient()
        val stay = clinic.admit(patient, doctor)
        val header = mapOf<String, Any?>("hospitalizationId" to stay, "doctorId" to doctor.staffId)
        val medicine = clinic.medicine("1", "架空の注射薬", form = "注射", unit = "mL")

        fun item(vararg more: Pair<String, Any?>, id: Long = medicine) = mapOf<String, Any?>("facilityMedicineId" to id, "dose" to "100") + more
        fun rp(vararg more: Pair<String, Any?>) =
            mapOf("injectionTechnique" to "点滴", "timings" to listOf(mapOf("scheduledTime" to "09:00")), "items" to listOf(item())) + more

        fun order(vararg rps: Map<String, Any?>, days: Int = 1, more: Map<String, Any?> = emptyMap(), header: Map<String, Any?> = this.header, user: User = doctor) =
            user.mutate("orderInjection", "header" to header, "input" to mapOf("days" to days, "rps" to rps.toList()) + more, select = select)

        fun refuse(vararg rps: Map<String, Any?>, days: Int = 1, more: Map<String, Any?> = emptyMap(), header: Map<String, Any?> = this.header, user: User = doctor) =
            user.refused("orderInjection", "header" to header, "input" to mapOf("days" to days, "rps" to rps.toList()) + more, select = select)

        fun tasks(from: String = "2026-06-15", to: String? = null, stay: Long? = this.stay, user: User = nurse) =
            user.query("scheduledTasks", "from" to from, "to" to to, "hospitalizationId" to stay, select = taskSelect).rows
    }

    private fun scene(): Scene = clinic().let {
        val medicines = listOf(medicine("1", form = "注射"), medicine("2"), medicine("3", form = "注射", more = arrayOf("isNarcotic" to true)))
        Masters.register(it.admin, "2026-06-01", "medicines" to medicines, "equipment" to listOf(mapOf("code" to "71", "name" to "架空の器材", "unit" to "個", "price" to "10")))
        Scene(it, it.doctor())
    }

    @Test
    fun `UC-037 期間、用量、手技、速度、時刻を入れて出すと、毎日の投与が薬剤師と看護師に示される`() = with(scene()) {
        val times = listOf(mapOf("scheduledTime" to "09:00"), mapOf("scheduledTime" to "21:00"))
        val saved = order(rp("infusionRate" to "60 mL/h", "timings" to times), days = 3)
        assertEquals(listOf<String?>("未受諾", "注射", "2026-06-15", "2026-06-17"), listOf("status", "kind", "startDate", "endDate").map(saved["order"]::text))
        val rp = saved["content"]["rps"][0]
        assertEquals("点滴" to "60 mL/h", rp["rp"].let { it.text("injectionTechnique") to it.text("infusionRate") })
        for (user in listOf(nurse, clinic.staff(occupation = "薬剤師"))) {
            val shown = tasks("2026-06-15", "2026-06-30", user = user).map { it["task"] }
            assertEquals(listOf("15", "16", "17").flatMap { listOf("2026-06-$it 09:00", "2026-06-$it 21:00") }, shown.map { "${it.text("scheduledDate")} ${it.text("scheduledTime")}" })
            assertEquals(setOf<String?>("未投与"), shown.map { it.text("status") }.toSet())
        }
        val today = tasks(stay = null)
        assertEquals(listOf(patient to "架空病棟"), today.map { it["patient"].recordId to it.text("wardName") }.distinct())
    }

    @Test
    fun `UC-037 A1 隔日投与では、該当する日の投与だけが展開される`() = with(scene()) {
        order(rp("intervalDays" to 1), days = 6)
        assertEquals(listOf<String?>("2026-06-15", "2026-06-17", "2026-06-19"), tasks("2026-06-15", "2026-06-30").map { it["task"].text("scheduledDate") })
    }

    @Test
    fun `UC-037 A2 病棟の配置薬をすでに投薬したときは、実施済のオーダーと実施記録が同時にできる`() = with(scene()) {
        at("2026-06-15T10:30")
        fun done(comment: String = "架空の急変対応", at: String = "2026-06-15T10:00:00+09:00") = mapOf("administration" to mapOf("performedAt" to at, "comment" to comment))
        val stock = rp("timings" to emptyList<Any>(), "items" to listOf(item("isWardStock" to true)))
        val saved = order(stock, more = done(), user = nurse)
        assertEquals("未承認", saved["order"].text("status"))
        val task = tasks().single()
        assertEquals("実施済", task["task"].text("status"))
        val record = task["record"]
        assertEquals(listOf<String?>("実施", "${nurse.staffId}", "2026-06-15T10:00+09:00", "false", "架空の急変対応"), listOf("result", "performerId", "performedAt", "verifiedByBarcode", "comment").map(record::text))
        assertRule("BR-129", refuse(stock, more = done(comment = " "), user = nurse))
        assertContains(refuse(rp(), more = done(), user = nurse).reasons.single(), "配置薬")
        refuse(stock, more = done(at = "2026-06-15T10:31:00+09:00"), user = nurse)
        refuse(stock, more = done(), days = 2, user = nurse)
        assertEquals(1, tasks().size, "断ったものは残らない")
    }

    @Test
    fun `BR-097 手技がなければ保存できない`() = with(scene()) {
        assertRule("BR-097", refuse(rp("injectionTechnique" to null)))
        assertRule("BR-097", refuse(rp("injectionTechnique" to " ")))
        assertEquals(0, tasks().size, "オーダーは出ていない")
    }

    @Test
    fun `UC-037 すべての投与に予定が必要で、1 日 3 回まで、薬品は注射薬だけである`() = with(scene()) {
        assertContains(refuse(rp("timings" to emptyList<Any>())).reasons.single(), "時刻か時点")
        assertContains(refuse(rp("timings" to List(4) { mapOf("scheduledTime" to "0$it:00") })).reasons.single(), "3 回まで")
        assertContains(refuse(rp("items" to listOf(item(id = clinic.medicine("2"))))).reasons.single(), "注射薬ではない")
        assertContains(refuse(rp("items" to listOf(mapOf("equipmentCode" to "71", "dose" to "1")))).reasons.single(), "器材だけ")
        order(rp("timings" to listOf(mapOf("timing" to "夕"), mapOf("timing" to "朝"))))
        assertEquals(listOf<String?>("朝", "夕"), tasks().map { it["task"].text("timing") })
    }

    @Test
    fun `BR-098 Rp が二つ以上なら、目的ごとにオーダーを分けることを勧め、確認すれば続けられる`() = with(scene()) {
        val notice = refuse(rp(), rp())
        assertEquals("NEEDS_CONFIRMATION", notice.code)
        assertContains(notice.reasons.single(), "分けることを勧めます")
        assertEquals(2, order(rp(), rp(), header = header + ("acceptsWarnings" to true))["content"]["rps"].size())
    }

    @Test
    fun `BR-080 麻薬の注射は、免許番号のある医師だけがオーダーできる`() = with(scene()) {
        val narcotic = rp("items" to listOf(item(id = clinic.medicine("3", form = "注射", unit = "mL"))))
        assertRule("BR-080", refuse(narcotic))
        assertRule("BR-080", refuse(narcotic, user = nurse))
        val licensed = clinic.doctor(input = mapOf("narcoticLicenseNumber" to "架空-123"))
        order(narcotic, user = licensed)
        assertEquals(1, tasks().size)
    }

    @Test
    fun `UC-037 外来の受付でも注射を出せて、日付未定なら投与を展開しない`() = with(scene()) {
        val outpatient = mapOf<String, Any?>("sessionId" to clinic.session(clinic.patient(), doctor))
        val today = order(rp(), header = outpatient)["order"].recordId
        assertEquals("準備中", order(rp(), header = outpatient + ("isDateUndecided" to true))["order"].text("status"))
        assertEquals(listOf(today), tasks(stay = null).map { it["order"].recordId })
    }

    @Test
    fun `BR-224 注射では、薬剤のアレルギーと「未確認」であることを示す`() = with(scene()) {
        val allergy = mapOf("category" to "薬剤", "name" to "架空の造影剤", "startedOn" to "2026-06-01")
        clinic.admin.mutate("registerPatientAllergy", "patientId" to patient, "input" to allergy, select = "allergies { id }")
        val shown = doctor.query("allergiesForOrder", "patientId" to patient, "kind" to "注射", select = "active { name } isUnconfirmed")
        assertEquals(listOf<String?>("架空の造影剤"), shown["active"].texts("name"))
        assertEquals("true", shown.text("isUnconfirmed"))
    }

    @Test
    fun `UC-037 ほかの医療機関の注射と投与の予定は見えず、オーダーも出せない`() = with(scene()) {
        val order = order(rp())["order"].recordId
        val stranger = clinic("別の架空病院").doctor()
        assertEquals("NOT_FOUND", stranger.refusedQuery("order", "id" to order, select = "order { id }").code)
        assertEquals("NOT_FOUND", refuse(rp(), user = stranger).code)
        assertEquals(0, tasks(user = stranger).size + tasks(stay = null, user = stranger).size)
    }
}
