package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.karte.Accidents
import com.sunlightjetrans.kurasecon.medi.karte.TRAFFIC_ACCIDENT
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

const val RESIDUAL = "certificate { id version replacesId symptomFixedOn occupation diseaseNames inpatientDays outpatientFrom outpatientTo outpatientActualDays preExisting status handedOn handedTo patientFileId } findings { kind site movement passiveRight passiveLeft activeRight activeLeft description } doctorName needsRevision"
private const val ENDED = "$TRAFFIC_ACCIDENT ended: accident { status endedOn endChangedReason } deadlines { kind lastDay daysLeft } residualCertificates { $RESIDUAL }"

/** 6 月に 2 日受診した事故の、治療の終わり */
class EndScene(val scene: StatementScene) {
    val clerk = scene.clerk
    val doctor = scene.certificates.doctor
    val accident = scene.base.accident

    fun end(status: String, on: String, reason: String? = null): JsonNode = doctor.mutate("endAccidentTreatment", "accidentId" to accident, "status" to status, "on" to on, "changedReason" to reason, select = ENDED)
    fun refuseEnd(status: String, on: String, reason: String? = null) = doctor.refused("endAccidentTreatment", "accidentId" to accident, "status" to status, "on" to on, "changedReason" to reason, select = ENDED)
    fun resume(reason: String = "架空の理由"): JsonNode = doctor.mutate("resumeAccidentTreatment", "accidentId" to accident, "reason" to reason, select = ENDED)
    fun refuseResume(reason: String = "架空の理由", user: User = doctor) = user.refused("resumeAccidentTreatment", "accidentId" to accident, "reason" to reason, select = ENDED)
    fun diseases() = clerk.query("patientDiseases", "patientId" to scene.base.patient, select = "disease { id outcome endDate }").rows.map { it["disease"].text("outcome") to it["disease"].text("endDate") }.toList()

    fun motion(vararg more: Pair<String, Any?>) = mapOf<String, Any?>("kind" to "関節の可動域", "site" to "架空の右肩", "movement" to "屈曲", "passiveRight" to 90, "passiveLeft" to 180) + more
    fun input(vararg more: Pair<String, Any?>) = mapOf<String, Any?>(
        "diseaseNames" to "架空の傷病", "inpatientDays" to 0, "outpatientActualDays" to 2, "subjectiveSymptoms" to "架空の自覚症状", "objectiveFindings" to "架空の所見", "prospect" to "架空の見通し", "findings" to listOf(motion()),
    ) + more
    fun prepare() = doctor.query("prepareResidualCertificate", "accidentId" to accident, select = "certificate { id version symptomFixedOn diseaseNames outpatientFrom outpatientTo outpatientActualDays preExisting } existing { certificate { id } } accidentDate recorded { outpatientActualDays }")
    fun save(input: Map<String, Any?> = input(), id: Long? = null) = doctor.mutate("saveResidualCertificate", "accidentId" to accident, "input" to input, "id" to id, select = RESIDUAL)
    fun confirm(view: JsonNode) = doctor.mutate("confirmResidualCertificate", "id" to view.id(), select = RESIDUAL)
    fun JsonNode.id() = this["certificate"].recordId
    fun handOver(id: Long, to: String, on: String = "2026-07-06", insurer: Long? = null) = arrayOf<Pair<String, Any?>>("id" to id, "to" to to, "on" to on, "accidentInsurerId" to insurer)
}

class Uc089TreatmentEndTest : KuraseconTest() {
    @BeforeTest
    fun clock() = at("2026-06-30T10:00")

    private fun scene() = EndScene(StatementScene(this).ready())

    @Test
    fun `UC-089 FR-153 症状固定を登録すると、後遺障害の請求の期限が出て、病名は終わらない`(): Unit = with(scene()) {
        val view = end("症状固定", "2026-06-30")
        assertEquals(listOf<String?>("症状固定", "2026-06-30", null), listOf("status", "endedOn", "endChangedReason").map { view["ended"].text(it) })
        assertEquals(listOf<Pair<String?, String?>>("傷害" to "2029-06-10", "後遺障害" to "2029-06-30"), view["deadlines"].rows.map { it.text("kind") to it.text("lastDay") }.toList())
        assertEquals(listOf<Pair<String?, String?>>(null to null), diseases())
        // まだ請求していない診療月
        assertTrue(scene.months().single()["statement"].isNull)
    }

    @Test
    fun `UC-089 A1 A2 治癒と転医では、事故の病名に転帰が付き、直すと病名も直る`(): Unit = with(scene()) {
        end("治癒", "2026-06-28")
        assertEquals(listOf<Pair<String?, String?>>("治癒" to "2026-06-28"), diseases())
        end("転医", "2026-06-30", "架空の理由")
        assertEquals(listOf<Pair<String?, String?>>("転医" to "2026-06-30"), diseases())
        end("症状固定", "2026-06-30", "架空の理由")
        assertEquals(listOf<Pair<String?, String?>>(null to null), diseases())
    }

    @Test
    fun `BR-359 BR-360 登録できるのは医師だけで、直すときは理由が要り、前の日付と理由が残る`(): Unit = with(scene()) {
        assertRule("BR-359", clerk.refused("endAccidentTreatment", "accidentId" to accident, "status" to "治癒", "on" to "2026-06-30", select = ENDED))
        refuseEnd("治療中", "2026-06-30")
        refuseEnd("治癒", "2026-06-14")
        refuseEnd("治癒", "2026-07-07")
        end("症状固定", "2026-06-28")
        assertRule("BR-360", refuseEnd("症状固定", "2026-06-30"))
        assertRule("BR-360", refuseEnd("症状固定", "2026-06-28", "架空の理由"))
        assertEquals("2026-07-06 2026-06-28 の「症状固定」を直した：架空の理由", end("症状固定", "2026-06-30", "架空の理由")["ended"].text("endChangedReason"))
    }

    @Test
    fun `UC-089 FR-158 記録から下書きを作り、確定して PDF を保存し、患者に渡した日を記録する`(): Unit = with(scene()) {
        doctor.refusedQuery("prepareResidualCertificate", "accidentId" to accident, select = "accidentDate")
        end("症状固定", "2026-06-30")
        val draft = prepare()
        assertEquals(listOf<String?>("0", "1", "2026-06-30", "2026-06-15", "2026-06-20", "2", "なし"), listOf("id", "version", "symptomFixedOn", "outpatientFrom", "outpatientTo", "outpatientActualDays", "preExisting").map { draft["certificate"].text(it) })
        assertTrue(draft["certificate"].text("diseaseNames")!!.isNotBlank())
        assertEquals("2026-06-10", draft.text("accidentDate"))
        val saved = save()
        clerk.refusedQuery("residualCertificate", "id" to saved.id(), select = "accidentDate")
        assertEquals(saved.id(), prepare()["existing"].id())
        val made = confirm(saved)
        assertEquals("確定", made["certificate"].text("status"))
        assertContains(clerk.query("patientFiles", "patientId" to scene.base.patient, select = "title").rows.map { it.text("title")!! }.joinToString(), "後遺障害診断書 2026-06-30（第 1 版）")
        val handed = clerk.mutate("recordResidualCertificateHandover", *handOver(made.id(), "患者"), select = RESIDUAL)["certificate"]
        assertEquals<Pair<String?, String?>>("患者" to "2026-07-06", handed.text("handedTo") to handed.text("handedOn"))
        assertEquals(1, clerk.query("patientTrafficAccidents", "patientId" to scene.base.patient, select = "residualCertificates { certificate { id } }").rows.single()["residualCertificates"].size())
    }

    @Test
    fun `BR-362 可動域は左右の両方が要り、自動の値だけのときは理由が要る`(): Unit = with(scene()) {
        end("症状固定", "2026-06-30")
        val draft = save().id()
        fun refused(vararg findings: Map<String, Any?>): Int {
            save(input("findings" to findings.toList()), draft)
            val refusal = doctor.refused("confirmResidualCertificate", "id" to draft, select = RESIDUAL)
            assertRule("BR-362", refusal)
            return refusal.reasons.size
        }
        val active = motion("passiveRight" to null, "passiveLeft" to null, "activeRight" to 80, "activeLeft" to 170)
        assertEquals(4, refused(motion("passiveLeft" to null), motion("movement" to null), active, mapOf("kind" to "変形", "site" to "架空の部位")))
        assertRule("BR-362", doctor.refused("saveResidualCertificate", "accidentId" to accident, "input" to input("findings" to listOf(motion("passiveRight" to 361))), "id" to draft, select = RESIDUAL))
        save(input("findings" to listOf(active + ("description" to "架空の理由"), mapOf("kind" to "変形", "site" to "架空の部位", "description" to "架空の所見"))), draft)
        assertEquals(listOf("関節の可動域", "変形"), confirm(prepare()["existing"])["findings"].rows.map { it.text("kind") }.toList())
    }

    @Test
    fun `UC-089 手順 6 必須の欄が空では確定できず、書いた医師だけが確定できる`(): Unit = with(scene()) {
        end("症状固定", "2026-06-30")
        assertRule("BR-359", clerk.refused("saveResidualCertificate", "accidentId" to accident, "input" to input(), select = RESIDUAL))
        val draft = save(input("subjectiveSymptoms" to "", "objectiveFindings" to " ", "prospect" to "", "preExisting" to "", "diseaseNames" to "")).id()
        assertEquals(5, doctor.refused("confirmResidualCertificate", "id" to draft, select = RESIDUAL).reasons.size)
        scene.base.clinic.doctor().refused("confirmResidualCertificate", "id" to draft, select = RESIDUAL)
        // 同じ事故に、二つ目の下書きは作れない
        doctor.refused("saveResidualCertificate", "accidentId" to accident, "input" to input(), select = RESIDUAL)
    }

    @Test
    fun `UC-089 A4 BR-360 NFR-048 症状固定日を直すと新しい版が必要だと示し、前の版は変わらない`(): Unit = with(scene()) {
        end("症状固定", "2026-06-28")
        val first = confirm(save()).id()
        val changed = end("症状固定", "2026-06-30", "架空の理由")
        assertEquals(true, changed["residualCertificates"].rows.single()["needsRevision"].asBoolean())
        assertContains(changed["notices"].rows.joinToString { it.asString() }, "新しい版")
        val second = confirm(save(input("prospect" to "架空の新しい見通し"), first))
        assertEquals(listOf("2", "$first", "2026-06-30"), listOf("version", "replacesId", "symptomFixedOn").map { second["certificate"].text(it) })
        assertEquals(false, second["needsRevision"].asBoolean())
        val old = clerk.query("residualCertificate", "id" to first, select = "certificate { $RESIDUAL }")["certificate"]["certificate"]
        assertEquals<Pair<String?, String?>>("差し替え済" to "2026-06-28", old.text("status") to old.text("symptomFixedOn"))
    }

    @Test
    fun `BR-363 BR-340 保険会社に渡すときだけ、後遺障害診断書を含む同意が要る`(): Unit = with(scene()) {
        end("症状固定", "2026-06-30")
        val made = confirm(save()).id()
        val insurer = clerk.query("patientTrafficAccidents", "patientId" to scene.base.patient, select = TRAFFIC_ACCIDENT).rows.single()["insurers"].rows.single()["accidentInsurer"].recordId
        // 一括対応の同意には、後遺障害診断書が入っていない
        assertRule("BR-340", clerk.refused("recordResidualCertificateHandover", *handOver(made, "保険会社"), select = RESIDUAL))
        assertRule("BR-340", clerk.refusedQuery("residualCertificate", "id" to made, "accidentInsurerId" to insurer, select = "accidentDate"))
        Accidents.consent(clerk, scene.base.patient, accident, insurer, "後遺障害診断書")
        clerk.query("residualCertificate", "id" to made, "accidentInsurerId" to insurer, select = "accidentDate")
        assertEquals("保険会社", clerk.mutate("recordResidualCertificateHandover", *handOver(made, "保険会社", insurer = insurer), select = RESIDUAL)["certificate"].text("handedTo"))
        clerk.refused("recordResidualCertificateHandover", *handOver(made, "患者", "2026-07-07"), select = RESIDUAL)
        clerk.refused("recordResidualCertificateHandover", *handOver(made, "患者", "2026-07-05"), select = RESIDUAL)
    }

    @Test
    fun `UC-089 A5 Q-310 症状固定の後の会計に事故の組合せがあれば、黄の問題として示し、確定は止めない`(): Unit = with(scene()) {
        fun yellow(session: Long) = with(scene.base.scene) { accounting(session).messages("黄") }.any { "症状固定" in it }
        end("症状固定", "2026-06-20")
        drainQueue()
        assertEquals(listOf(false, false), scene.sessions.map(::yellow))
        val later = scene.treated("2026-07-02")
        assertTrue(yellow(later))
        // 日付を直すと、前の会計にも示し直す
        end("症状固定", "2026-06-18", "架空の理由")
        drainQueue()
        assertEquals(listOf(false, true, true), scene.sessions.map(::yellow))
    }

    @Test
    fun `NFR-050 後遺障害の請求の期限は、30 日前から一覧に出し、診断書を渡すと消える`(): Unit = with(scene()) {
        end("症状固定", "2026-06-30")
        val made = confirm(save()).id()
        at("2029-06-05T10:00")
        val staff = clerk
        fun kinds() = staff.query("trafficAccidentList", select = "accidents { tasks { kind days } }")["accidents"].rows.single()["tasks"].rows.map { it.text("kind") }.toList()
        assertContains(kinds(), "請求の期限が近い")
        staff.mutate("recordResidualCertificateHandover", *handOver(made, "患者", "2029-06-05"), select = RESIDUAL)
        assertTrue("請求の期限が近い" !in kinds())
    }

    @Test
    fun `UC-089 A6 BR-359 BR-360 医師が理由を書いて「治療中」に戻し、前の状態と日付が残る`(): Unit = with(scene()) {
        refuseResume()
        end("症状固定", "2026-06-28")
        assertRule("BR-359", refuseResume(user = clerk))
        assertRule("BR-360", refuseResume(" "))
        refuseResume("あ".repeat(301))
        val view = resume("架空の痛みが戻った")
        assertEquals(listOf<String?>("治療中", null, "2026-07-06 2026-06-28 の「症状固定」を治療中に戻した：架空の痛みが戻った"), listOf("status", "endedOn", "endChangedReason").map { view["ended"].text(it) })
        assertEquals(listOf<String?>("傷害"), view["deadlines"].rows.map { it.text("kind") }.toList())
        // もう一度終えるときは、直すときの理由は要らず、前の記録も残る
        assertContains(end("治癒", "2026-07-01")["ended"].text("endChangedReason")!!, "架空の痛みが戻った")
    }

    @Test
    fun `UC-089 A6 終わりと一緒に付けた転帰だけを消し、別に付けた転帰は、同じ日と転帰でも変えない`(): Unit = with(scene()) {
        fun input(vararg more: Pair<String, Any?>) = mapOf("diseaseCode" to "2", "scope" to "外来", "startDate" to "2026-06-15", "trafficAccidentId" to accident) + more
        fun add(vararg more: Pair<String, Any?>) = doctor.mutate("registerPatientDisease", "patientId" to scene.base.patient, "input" to input(*more), select = "disease { id }")["disease"].recordId
        val separate = add("outcome" to "治癒", "endDate" to "2026-06-28")
        val edited = add()
        fun outcomes() = clerk.query("patientDiseases", "patientId" to scene.base.patient, select = "disease { id outcome endDate }").rows.associate { it["disease"].recordId to it["disease"].text("outcome") }
        end("治癒", "2026-06-28")
        assertEquals(setOf<String?>("治癒"), outcomes().values.toSet())
        // 一緒に付けた後で、医師が病名の転帰を直した
        doctor.mutate("updatePatientDisease", "id" to edited, "input" to input("outcome" to "軽快", "endDate" to "2026-06-28"), select = "disease { id }")
        resume()
        assertEquals(mapOf<Long, String?>(separate to "治癒", edited to "軽快"), outcomes().filterValues { it != null })
        assertEquals(3, outcomes().size)
    }

    @Test
    fun `UC-089 A6 後遺障害診断書を確定していたら戻せず、下書きだけなら戻せる`(): Unit = with(scene()) {
        end("症状固定", "2026-06-30")
        val draft = save()
        resume()
        doctor.refused("confirmResidualCertificate", "id" to draft.id(), select = RESIDUAL)
        end("症状固定", "2026-07-02")
        // 下書きは残っていて、新しい症状固定日で保存し直すと確定できる
        assertEquals(draft.id(), prepare()["existing"].id())
        confirm(save(id = draft.id()))
        assertRule("BR-360", refuseResume())
    }

    @Test
    fun `UC-089 A5 A6 「治療中」に戻すと、症状固定の後の会計の確認を示し直す`(): Unit = with(scene()) {
        fun messages(session: Long, color: String) = with(scene.base.scene) { accounting(session).messages(color) }
        fun yellow(session: Long) = messages(session, "黄").any { "症状固定" in it }
        fun blue(session: Long) = messages(session, "青").any { "治療中" in it }
        end("症状固定", "2026-06-15")
        drainQueue()
        assertEquals(listOf(false, true), scene.sessions.map(::yellow))
        // 事故の分を選んでいない、症状固定の後の受診。治療が終わっている間は、事故の分かを確かめなくてよい
        val later = with(scene.base) { scene.visit(patient, "2026-07-02T10:00:00+09:00").also { scene.finish(it) } }
        assertEquals(false, blue(later))
        resume()
        drainQueue()
        assertEquals(listOf(false, false), scene.sessions.map(::yellow))
        assertEquals(true, blue(later))
        end("治癒", "2026-06-30")
        drainQueue()
        assertEquals(false, blue(later))
    }

    @Test
    fun `NFR-011 ほかの医療機関の事故は終えられず、診断書も見えない`(): Unit = with(scene()) {
        end("症状固定", "2026-06-30")
        val made = confirm(save()).id()
        val other = clinic("架空の別の病院")
        val stranger = other.doctor()
        assertEquals("NOT_FOUND", stranger.refused("endAccidentTreatment", "accidentId" to accident, "status" to "治癒", "on" to "2026-06-30", select = ENDED).code)
        assertEquals("NOT_FOUND", stranger.refused("resumeAccidentTreatment", "accidentId" to accident, "reason" to "架空の理由", select = ENDED).code)
        assertEquals("NOT_FOUND", stranger.refused("saveResidualCertificate", "accidentId" to accident, "input" to input(), select = RESIDUAL).code)
        assertEquals("NOT_FOUND", stranger.refused("confirmResidualCertificate", "id" to made, select = RESIDUAL).code)
        assertEquals("NOT_FOUND", stranger.refused("recordResidualCertificateHandover", *handOver(made, "患者"), select = RESIDUAL).code)
        assertEquals("NOT_FOUND", stranger.refusedQuery("residualCertificate", "id" to made, select = "accidentDate").code)
        assertEquals("NOT_FOUND", stranger.refusedQuery("prepareResidualCertificate", "accidentId" to accident, select = "accidentDate").code)
    }
}
