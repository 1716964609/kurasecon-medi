package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.SampleMasters
import com.sunlightjetrans.kurasecon.medi.common.institutionTransaction
import com.sunlightjetrans.kurasecon.medi.demo.DemoScore
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalization
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationStatus
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** 職員に確かめてもらう加算を、記録で分かることで絞る（BR-545）。患者は架空 */
class Uc064AdmissionEvidenceTest : KuraseconTest() {
    override val masters = SampleMasters.点数表

    private val first = "2026-06-10"

    private fun WardScene.general() = ward("架空の一般", "一般", "一般病棟入院基本料（急性期一般入院料６）")

    /** 入院した日に、確かめるよう知らせる加算のうち、調べるもの */
    private fun WardScene.asked(stay: Long, on: String = first): Set<String> = day(stay, on).messages.filter { "自動では算定していません" in it }.let { told -> ADDITIONS.filter { name -> told.any { name in it } }.toSet() }

    private fun WardScene.write(stay: Long, content: String) {
        val nurse = clinic.staff(occupation = "看護師")
        val type = nurse.query("clinicalDocumentTypes", select = "id name").rows.first { it.text("name") == "看護" }.recordId
        nurse.mutate("addInpatientRecord", "hospitalizationId" to stay, "input" to mapOf("clinicalDocumentTypeId" to type, "content" to content, "performedAt" to "${first}T11:00:00+09:00"), select = "record { id }")
    }

    @Test
    fun `BR-545 自宅から歩いて入院した大人には、在宅と超重症児の加算を聞かない`(): Unit = with(WardScene(this)) {
        val general = general()
        for (source in listOf("自宅", "家庭", null)) assertEquals(emptySet(), asked(admit(general, more = arrayOf("admissionSource" to source))), "$source")
    }

    @Test
    fun `BR-545 人工呼吸などの記録がある患者には、超重症児（者）の加算を確かめるよう知らせる`(): Unit = with(WardScene(this)) {
        val general = general()
        fun stay() = admit(general, more = arrayOf("admissionSource" to "自宅"))
        assertEquals(setOf(INTENSIVE), asked(stay().also { request(it, first, "J045/3イ") }), "行った処置")
        assertEquals(setOf(INTENSIVE), asked(stay().also { write(it, "気管切開の部位を消毒し、ガーゼを替えた") }), "看護の記録")
        assertEquals(setOf(INTENSIVE), asked(stay().also { evaluate(it, "医療区分（処置等）" to 3) }), "医療区分の評価")
        // どの項目も点数が低く、合わせても基準に届かない
        assertEquals(emptySet(), asked(stay().also { write(it, "体位交換を 2 時間ごとに行い、食事を全介助した") }), "体位交換だけ")
    }

    @Test
    fun `BR-545 ほかの医療機関から紹介された入院には、在宅患者緊急入院診療加算を確かめるよう知らせる`(): Unit = with(WardScene(this)) {
        val general = general()
        fun asked(source: String?, name: String?) = asked(admit(general, more = arrayOf("admissionSource" to source, "admissionSourceName" to name)))
        assertEquals(setOf(HOME), asked("他の病院", null))
        assertEquals(setOf(HOME), asked("自宅", "架空の在宅クリニック"))
        assertEquals(emptySet(), asked("介護施設", "架空の老人ホーム"))
    }

    @Test
    fun `BR-545 前の月に在宅の管理料を算定した患者にも、在宅患者緊急入院診療加算を確かめるよう知らせる`(): Unit = with(ScoreScene(this)) {
        val patient = patient()
        at("2026-06-15T10:00")
        visit(patient, "2026-06-15T10:00:00+09:00").also { request(it, mapOf("procedureCode" to DemoScore.code("C109"))) }.also(::finish)
        val evidence = institutionTransaction(clinic.id) { AdmissionEvidence(stay(patient, "2026-07-10"), MasterCatalog(), LocalDate.parse("2026-07-10")).hasHomeCare() to AdmissionEvidence(stay(patient, "2026-08-10"), MasterCatalog(), LocalDate.parse("2026-08-10")).hasHomeCare() }
        assertEquals(true to false, evidence)
    }

    private fun stay(patient: Long, on: String) = Hospitalization(
        patientId = patient, status = HospitalizationStatus.入院中, admittedOn = LocalDate.parse(on), isCommunityCareTarget = false, isOver90DaysExempt = false, isEmergency = false, admissionSource = "自宅",
    )

    @Test
    fun `BR-545 地域包括ケア病棟の初期加算は、入院の経路に合うものだけを知らせ、経路が分からなければすべてを知らせる`(): Unit = with(WardScene(this)) {
        val care = ward("架空の地域包括ケア", "地域包括ケア", "地域包括ケア病棟入院料（地域包括ケア病棟入院料２）")
        fun asked(source: String?) = asked(admit(care, more = arrayOf("admissionSource" to source))) - HOME
        assertEquals(setOf(FROM_HOME), asked("自宅"))
        assertEquals(setOf(FROM_FACILITY, FROM_HOME), asked("介護施設"))
        assertEquals(setOf(FROM_HOSPITAL, FROM_WARD), asked("他の病院"))
        assertEquals(setOf(FROM_HOSPITAL, FROM_WARD, FROM_FACILITY, FROM_HOME), asked(null))
        val moved = admit(general(), more = arrayOf("admissionSource" to "自宅")).also { move(it, care, "2026-06-12T10:00:00+09:00") }
        assertEquals(setOf(FROM_WARD), asked(moved, "2026-06-12"))
    }

    @Test
    fun `BR-545 入院の経路は、入院元に書いた語句で見分ける`() {
        val expected = mapOf(
            "自宅" to AdmissionRoute.自宅, "他の病院" to AdmissionRoute.他の医療機関, "介護施設" to AdmissionRoute.介護施設, "架空の介護医療院" to AdmissionRoute.介護施設, "架空クリニック" to AdmissionRoute.他の医療機関,
            "その他" to AdmissionRoute.不明, null to AdmissionRoute.不明,
        )
        assertEquals(expected, expected.mapValues { AdmissionRoute.of(it.key) })
    }

    private companion object {
        const val HOME = "在宅患者緊急入院診療加算"
        const val INTENSIVE = "超重症児"
        const val FROM_HOSPITAL = "急性期医療を担うほかの病院の一般病棟から転院した患者か"
        const val FROM_WARD = "急性期医療を担うこの病院の一般病棟から転棟した患者などか"
        const val FROM_FACILITY = "介護老人保健施設から緊急に入院し"
        const val FROM_HOME = "自宅から緊急に入院し"
        val ADDITIONS = listOf(HOME, INTENSIVE, FROM_HOSPITAL, FROM_WARD, FROM_FACILITY, FROM_HOME)
    }
}
