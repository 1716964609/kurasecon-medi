package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.medicine
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

/** 薬は、すべて架空のもの */
class Uc050SkipsTest : KuraseconTest() {
    private val select = "task { id } status isOverdue performerName record { result comment performedAt }"

    private inner class Scene {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val nurse = clinic.staff(occupation = "看護師")
        val stay = clinic.admit(clinic.patient(), doctor)
        private val masters = Masters.register(clinic.admin, "2026-06-01", "medicines" to listOf(medicine("1", form = "注射")))
        val order = clinic.inject(doctor, stay, clinic.medicine("1", "架空の注射薬", form = "注射", unit = "mL"))
        fun shown() = nurse.query("scheduledTasks", "from" to "2026-06-15", select = select).rows.single()
        val task = shown()["task"].recordId
        fun act(name: String, reason: String) = nurse.mutate(name, "taskId" to task, "reason" to reason, select = select)
        fun refuse(name: String, reason: String) = nurse.refused(name, "taskId" to task, "reason" to reason, select = select)
        fun administer() {
            nurse.mutate("verifyPerformer", "password" to PASSWORD)
            nurse.mutate("administerManually", "taskId" to task, "input" to mapOf("patientNumber" to "P1", "rpNumber" to 1, "reason" to "架空の故障"), select = select)
        }
        fun history() = nurse.query("administrationHistory", "orderId" to order, select = "event task { id scheduledDate scheduledTime } rpNumber staffName occurredAt note verifiedByBarcode").rows
    }

    @Test
    fun `UC-050 投与をスキップすると、理由、操作者、日時が残る`(): Unit = with(Scene()) {
        at("2026-06-15T09:30")
        val skipped = act("skipTask", "架空の検査のため絶食")
        assertEquals(listOf<String?>("スキップ", "架空 職員2"), listOf(skipped.text("status"), skipped.text("performerName")))
        val record = skipped["record"]
        assertEquals(listOf<String?>("スキップ", "架空の検査のため絶食", "2026-06-15T09:30+09:00"), listOf("result", "comment", "performedAt").map(record::text))
        assertContains(refuse("skipTask", "もう一度").reasons.single(), "すでに")
    }

    @Test
    fun `BR-129 スキップと実施の取消は、理由がなければできず、状態も変わらない`(): Unit = with(Scene()) {
        assertRule("BR-129", refuse("skipTask", " "))
        assertEquals("未投与", shown().text("status"))
        administer()
        assertRule("BR-129", refuse("cancelAdministration", ""))
        assertEquals("実施済", shown().text("status"))
    }

    @Test
    fun `UC-050 実施を取り消すと未投与に戻り、取り消した人と理由が履歴に残る`(): Unit = with(Scene()) {
        refuse("cancelAdministration", "架空の理由")
        administer()
        at("2026-06-15T09:20")
        val canceled = act("cancelAdministration", "患者を間違えて記録した")
        assertEquals("未投与" to true, canceled.text("status") to canceled["record"].isNull)
        val entry = history().first()
        assertEquals(listOf<String?>("取消", "患者を間違えて記録した", "2026-06-15T09:20+09:00", "架空 職員2"), listOf("event", "note", "occurredAt", "staffName").map(entry::text))
        administer()
        assertEquals(3, history().size)
        assertEquals("実施済", shown().text("status"))
    }

    @Test
    fun `BR-119 UC-050 すべての実施記録を取り消すと、オーダーを取り消せる`(): Unit = with(Scene()) {
        administer()
        val cancel = arrayOf("id" to order, "reason" to "架空の理由")
        assertRule("BR-119", doctor.refused("cancelOrder", *cancel, select = "order { status }"))
        act("cancelAdministration", "架空の理由")
        assertEquals("取消済", doctor.mutate("cancelOrder", *cancel, select = "order { status }")["order"].text("status"))
        assertContains(refuse("skipTask", "架空の理由").reasons.single(), "取消済")
    }

    @Test
    fun `UC-050 A1 予定日を過ぎた投与は「予定日超過」と表示され、理由を書いてスキップできる`(): Unit = with(Scene()) {
        at("2026-06-16T08:00")
        assertEquals("予定日超過" to true, shown().let { it.text("status") to it["isOverdue"].asBoolean() })
        val skipped = act("skipTask", "架空の投与漏れ")
        assertEquals("スキップ" to false, skipped.text("status") to skipped["isOverdue"].asBoolean())
        assertEquals("予定日超過", act("cancelAdministration", "架空の間違い").text("status"))
    }

    @Test
    fun `UC-050 ほかの医療機関の投与は、スキップも取消もできない`(): Unit = with(Scene()) {
        val stranger = clinic("別の架空病院").admin
        for (name in listOf("skipTask", "cancelAdministration")) {
            assertEquals("NOT_FOUND", stranger.refused(name, "taskId" to task, "reason" to "架空の理由", select = select).code)
        }
        assertEquals("NOT_FOUND", stranger.refusedQuery("administrationHistory", "orderId" to order, select = "staffName").code)
    }

    @Test
    fun `UC-050 A2 BR-238 注射オーダーの実施、スキップ、取消を、取り消した記録も含めて新しい順に並べる`(): Unit = with(Scene()) {
        assertEquals(0, history().size)
        administer()
        at("2026-06-15T09:20")
        act("cancelAdministration", "架空の取り違え")
        at("2026-06-15T09:40")
        act("skipTask", "架空の絶食")
        assertEquals(
            listOf(listOf<String?>("スキップ", "2026-06-15T09:40+09:00", "架空の絶食"), listOf("取消", "2026-06-15T09:20+09:00", "架空の取り違え"), listOf("実施", "2026-06-15T09:00+09:00", "架空の故障")),
            history().map { entry -> listOf("event", "occurredAt", "note").map(entry::text) },
        )
        val first = history().last()
        assertEquals(listOf<String?>("1", "架空 職員2", "false"), listOf("rpNumber", "staffName", "verifiedByBarcode").map(first::text))
        assertEquals("$task" to "2026-06-15", first["task"].text("id") to first["task"].text("scheduledDate"))
    }
}
