package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.TestApp
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

const val HINT_RULE = "rule { id status requirement message responsibleRole procedureCode medicineCode checkedBy validFrom stoppedOn stopReason } itemName checkedByName registeredByName origin"

/** 架空の初診料が 30 点減点された後の場面。算定ナビは 2026-04-01 から使っている */
class InstitutionHintScene(private val test: KuraseconTest) {
    val notices = NoticeScene(test)
    val scene = notices.scene
    val clerk = notices.clerk
    val doctor = scene.doctor
    val notice: JsonNode
    val adjustment: Long

    init {
        start("2026-04-01")
        notice = notices.received()
        adjustment = with(notices) { notice.first() }
    }

    fun start(on: String?) = clerk.mutate("updateMedicalInstitution", "input" to test.institutionInput("1319999999", "架空病院") + ("hintStartedOn" to on), select = "id")

    val told = "この項目は、傷病名を確かめずに請求して減点されたことがあります"
    fun input(vararg more: Pair<String, Any?>) = mapOf<String, Any?>("reviewAdjustmentId" to adjustment, "procedureCode" to "1", "requirement" to "病名!=架空の特定疾患", "message" to told, "responsibleRole" to "医師") + more
    fun save(vararg more: Pair<String, Any?>, id: Long? = null) = clerk.mutate("saveInstitutionHintRule", "id" to id, "input" to input(*more), select = HINT_RULE)
    fun JsonNode.ruleId() = this["rule"].recordId
    fun activate(id: Long, from: String = "2026-07-06") = clerk.mutate("activateInstitutionHintRule", "id" to id, "checkedBy" to doctor.staffId, "validFrom" to from, select = HINT_RULE)
    fun tryOut(vararg more: Pair<String, Any?>) = clerk.query("tryInstitutionHintRule", "input" to input(*more), select = "matched total isTooMany includesOriginal examples { patient { id } serviceDate sessionId hospitalizationId }")
    fun hints(session: Long, user: User = doctor) = user.mutate("refreshCalculationHints", "sessionId" to session, select = "isAvailable hints { $HINT }").also { check(it["isAvailable"].asBoolean()) }["hints"].rows.toList()
    fun told(session: Long) = hints(session).filter { it["hint"].text("message") == told }
}

/** UC-094：減点と返戻から自院の手がかりを作る */
class Uc094InstitutionHintsTest : KuraseconTest() {
    private fun scene(block: InstitutionHintScene.() -> Unit) = InstitutionHintScene(this).block()

    @Test
    fun `UC-094 手順 1・2 減点から、項目、理由、この 1 年の件数と点数を入れた下書きを作る`() = scene {
        val draft = clerk.query("institutionHintRuleDraft", "reviewAdjustmentId" to adjustment, select = "procedureCode medicineCode itemName origin requirement message responsibleRole pastCount pastPoints nationalRules { ruleType requirement }")
        assertEquals(listOf("1", null, "架空の初診料", "", "医師", "1", "30"), listOf("procedureCode", "medicineCode", "itemName", "requirement", "responsibleRole", "pastCount", "pastPoints").map { draft.text(it) })
        assertContains(draft.text("origin")!!, "2026-07 請求分の減点：B 架空の過剰")
        assertContains(draft.text("message")!!, "架空の過剰")
        // A1：同じ項目の算定ルールも示す
        assertEquals(listOf("診察=初診"), draft["nationalRules"].rows.map { it.text("requirement") })
        assertContains(clerk.refusedQuery("institutionHintRuleDraft", select = "origin").reasons.single(), "どちらか一つ")
    }

    @Test
    fun `UC-094 手順 3～6 医師が確かめて有効にすると、開始日から診察の手がかりに出る`() = scene {
        val id = save().ruleId()
        fun visitOn(day: String) = scene.visit(scene.clinic.patient(), "${day}T10:00:00+09:00")
        // 下書きのうちは出ない（事後条件）
        assertEquals(0, told(visitOn("2026-07-06")).size)
        val active = activate(id, "2026-07-07")
        assertEquals(listOf("有効", "2026-07-07"), listOf(active["rule"].text("status"), active["rule"].text("validFrom")))
        assertTrue(!active.text("checkedByName").isNullOrBlank())
        assertEquals(0, told(visitOn("2026-07-06")).size)
        at("2026-07-07T09:00")
        val session = visitOn("2026-07-07")
        val hint = told(session).single()
        assertEquals(listOf("請求できないおそれ", "黄（請求に問題のおそれ）", "自院の手がかり：2026-07 請求分の減点"), listOf("kind", "severity", "source").map { hint["hint"].text(it) })
        assertEquals("架空の初診料", hint.text("itemName"))
        // 会計にも、同じことを黄で示す（NFR-051、BR-425）
        scene.finish(session)
        with(scene) {
            val accounting = accounting(session)
            assertTrue(accounting.messages("黄").any { told in it })
            assertTrue(accounting.messages("赤").none { told in it })
            assertTrue("架空の初診料" in accounting.names())
        }
    }

    @Test
    fun `BR-425 条件に合わない診療には出さない`() = scene {
        activate(save("requirement" to "病名=架空の特定疾患").ruleId())
        val patient = scene.clinic.patient()
        val session = scene.visit(patient, "2026-07-06T10:00:00+09:00")
        assertEquals(0, told(session).size)
        scene.disease(patient, "1")
        assertEquals(1, told(session).size)
    }

    @Test
    fun `UC-094 医薬品にも作れる`() = scene {
        activate(save("procedureCode" to null, "medicineCode" to "1", "requirement" to "入外=外来").ruleId())
        val session = scene.visit(scene.clinic.patient(), "2026-07-06T10:00:00+09:00")
        scene.prescribe(session, scene.rp(1))
        val hint = told(session).single()
        assertEquals(null, hint["hint"].text("procedureCode"))
        assertTrue(!hint.text("itemName").isNullOrBlank())
    }

    @Test
    fun `UC-094 手順 4 A2 A3 この 3 か月の会計に当てはめ、出すぎと、元の減点に当てはまらないことを示す`() = scene {
        val all = tryOut()
        assertEquals(listOf("1", "1", "true", "true"), listOf("matched", "total", "isTooMany", "includesOriginal").map { all.text(it) })
        assertEquals("2026-06-15", all["examples"].rows.single().text("serviceDate"))
        val none = tryOut("requirement" to "病名=架空の特定疾患")
        assertEquals(listOf("0", "1", "false", "false"), listOf("matched", "total", "isTooMany", "includesOriginal").map { none.text(it) })
        // 試しても、何も保存しない
        assertEquals(0, clerk.query("institutionHintRules", select = HINT_RULE).size())
    }

    @Test
    fun `UC-094 手順 4 会計を試しても、会計は変わらない`() = scene {
        val before = TestApp.contents(scene.clinic.id)
        assertEquals("1", tryOut().text("matched"))
        assertEquals(setOf("operation_log"), TestApp.contents(scene.clinic.id).filter { (table, content) -> before[table] != content }.keys)
    }

    @Test
    fun `UC-094 A4 停止にすると、翌日から示さない。前に示した記録は残る`() = scene {
        val id = save().ruleId()
        activate(id)
        val session = scene.visit(scene.clinic.patient(), "2026-07-06T10:00:00+09:00")
        assertEquals(1, told(session).size)
        assertContains(clerk.refused("stopInstitutionHintRule", "id" to id, "reason" to " ", select = HINT_RULE).reasons.single(), "理由")
        val stopped = clerk.mutate("stopInstitutionHintRule", "id" to id, "reason" to "架空の理由", select = HINT_RULE)
        assertEquals(listOf("停止", "2026-07-06", "架空の理由"), listOf("status", "stoppedOn", "stopReason").map { stopped["rule"].text(it) })
        at("2026-07-07T09:00")
        assertEquals(0, told(scene.visit(scene.clinic.patient(), "2026-07-07T10:00:00+09:00")).size)
        assertEquals(1, doctor.query("calculationHints", "sessionId" to session, select = HINT).rows.count { it["hint"].text("message") == told })
    }

    @Test
    fun `BR-426 患者の名前を書けず、医師が確かめるまで有効にできず、有効にした後は変えられない`() = scene {
        val name = notice["receipts"].rows.single().text("patientName")!!
        val refused = clerk.refused("saveInstitutionHintRule", "input" to input("message" to "${name}さんの分が減点されました"), select = HINT_RULE)
        assertContains(refused.reasons.single(), "患者の名前")
        val id = save().ruleId()
        assertEquals("下書き", save("message" to "$told。", id = id)["rule"].text("status"))
        assertContains(clerk.refused("activateInstitutionHintRule", "id" to id, "checkedBy" to scene.nurse.staffId, "validFrom" to "2026-07-06", select = HINT_RULE).reasons.single(), "医師")
        assertContains(clerk.refused("activateInstitutionHintRule", "id" to id, "checkedBy" to doctor.staffId, "validFrom" to "2026-07-05", select = HINT_RULE).reasons.single(), "今日以降")
        activate(id)
        assertEquals("CONFLICT", clerk.refused("saveInstitutionHintRule", "id" to id, "input" to input(), select = HINT_RULE).code)
        assertEquals("CONFLICT", clerk.refused("activateInstitutionHintRule", "id" to id, "checkedBy" to doctor.staffId, "validFrom" to "2026-07-06", select = HINT_RULE).code)
    }

    @Test
    fun `UC-094 項目と条件の誤りを断る`() = scene {
        fun reasons(vararg more: Pair<String, Any?>) = clerk.refused("saveInstitutionHintRule", "input" to input(*more), select = HINT_RULE).reasons.toString()
        assertContains(reasons("medicineCode" to "1"), "どちらか一つ")
        assertContains(reasons("procedureCode" to "999"), "マスターにない")
        assertContains(reasons("requirement" to " "), "条件を")
        assertContains(reasons("requirement" to "架空の名前=1"), "使えない名前")
        assertContains(reasons("procedureCode" to null, "medicineCode" to "1", "requirement" to "当月の回数>=2"), "当月の回数")
    }

    @Test
    fun `NFR-011 UC-094 ほかの医療機関の手がかりと減点は見えない`() = scene {
        val id = save().ruleId()
        val stranger = clinic("別の架空病院")
        assertEquals(0, stranger.admin.query("institutionHintRules", select = HINT_RULE).size())
        assertEquals("NOT_FOUND", stranger.admin.refused("stopInstitutionHintRule", "id" to id, "reason" to "架空", select = HINT_RULE).code)
        assertEquals("NOT_FOUND", stranger.admin.refusedQuery("institutionHintRuleDraft", "reviewAdjustmentId" to adjustment, select = "origin").code)
        assertEquals("NOT_FOUND", stranger.admin.refusedQuery("tryInstitutionHintRule", "input" to input(), select = "total").code)
    }
}
