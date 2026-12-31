package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import tools.jackson.databind.JsonNode

/** 減算の割合の出典：docs/use-cases/UC-026 の BR-055 */
class Uc026OutsideVisitsTest : KuraseconTest() {
    private val select = "outsideVisit { id deductionPercent settlement } explanation"

    private fun input(vararg claim: Pair<String, Any?>, date: String = "2026-06-15") = mapOf(
        "visitedOn" to date, "institutionName" to "架空眼科", "institutionCode" to "9999999", "departmentName" to "眼科", "reason" to "架空の専門的な検査",
        "claim" to claim.toMap(),
    )

    private fun Clinic.admitTo(type: String, isDpc: Boolean = false): Long {
        val ward = ward("$type$isDpc", type, "isDpc" to isDpc)
        return admit(patient(), doctor(), "2026-06-10", "wardId" to ward, "roomId" to room(ward))
    }

    private fun Clinic.visit(id: Long, input: Map<String, Any?>) =
        admin.mutate("registerOutsideVisit", "hospitalizationId" to id, "input" to input, select = select)

    @Test
    fun `BR-055 病棟の種別と、相手が算定した内容で減算の割合が決まる`() {
        val clinic = clinic()
        val bundled = "includesBundledServices" to true
        val scan = "includesExpensiveScan" to true
        fun percents(type: String) = clinic.admitTo(type).let { id ->
            listOf(input(), input(scan), input(bundled), input(bundled, scan)).map { clinic.visit(id, it)["outsideVisit"]["deductionPercent"].asInt() }
        }
        assertEquals(listOf(10, 5, 10, 5), percents("一般"))
        assertEquals(listOf(10, 5, 40, 35), percents("地域包括ケア"))
        assertEquals(listOf(10, 5, 20, 15), percents("療養"))
        assertEquals(listOf(10, 5, 20, 15), percents("精神"))
    }

    @Test
    fun `UC-026 持参する診療情報提供書と減算を示し、相手に渡す説明を作る`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val id = clinic.admit(patient, clinic.doctor(), "2026-06-10")
        val key = clinic.admin.upload("%PDF-1.4 架空".toByteArray(), "application/pdf").second.text("key")!!
        clinic.admin.mutate("savePatientFile", "patientId" to patient, "storageKey" to key, "input" to mapOf("title" to "診療情報提供書 眼科あて"), select = "id")
        val shown = clinic.admin.query(
            "prepareOutsideVisit", "hospitalizationId" to id, "visitedOn" to "2026-06-15", select = "deductionPercent referralLetters { title }",
        )
        assertEquals(10, shown["deductionPercent"].asInt())
        assertEquals(listOf<String?>("診療情報提供書 眼科あて"), shown["referralLetters"].texts("title"))
        val explanation = clinic.visit(id, input()).text("explanation")!!
        assertContains(explanation, "入院中")
        assertContains(explanation, "貴院から請求")
    }

    @Test
    fun `UC-026 A1 DPC の対象病棟では、当院がまとめて請求し減算しない`() {
        val clinic = clinic()
        val saved = clinic.visit(clinic.admitTo("一般", isDpc = true), input("includesBundledServices" to true))
        assertEquals(0, saved["outsideVisit"]["deductionPercent"].asInt())
        assertEquals("当院が請求し合議", saved["outsideVisit"].text("settlement"))
    }

    @Test
    fun `UC-026 A2 相手が請求しないときは減算せず、合議による精算にする`() {
        val clinic = clinic()
        val saved = clinic.visit(clinic.admitTo("療養"), input("isSettledByAgreement" to true))
        assertEquals(0, saved["outsideVisit"]["deductionPercent"].asInt())
        assertEquals("当院が請求し合議", saved["outsideVisit"].text("settlement"))
        assertContains(saved.text("explanation")!!, "合議")
    }

    @Test
    fun `BR-056 摘要に理由、診療科、受診日数、相手のコードを書き、受診を消すと摘要も消える`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val id = clinic.admit(patient, clinic.doctor(), "2026-06-10")
        val visits = listOf("2026-06-12", "2026-06-15").map { clinic.visit(id, input(date = it))["outsideVisit"].recordId }
        drainQueue()
        fun remarks() = clinic.admin.query("receiptRemarks", "patientId" to patient, select = "text monthFrom scope")
        val remark = remarks().single()
        assertEquals("2026-06", remark.text("monthFrom"))
        listOf("架空の専門的な検査", "眼科", "2日", "9999999").forEach { assertContains(remark.text("text")!!, it) }
        visits.forEach { clinic.admin.mutate("removeOutsideVisit", "id" to it) }
        drainQueue()
        assertEquals(0, remarks().size())
        assertRule("BR-056", clinic.admin.refused("registerOutsideVisit", "hospitalizationId" to id, "input" to input() + ("reason" to ""), select = select))
    }

    @Test
    fun `UC-026 ほかの医療機関の患者の受診は、見えず、登録もできない`() {
        val clinic = clinic()
        val other = clinic("架空の別の病院")
        val id = clinic.admitTo("一般")
        clinic.visit(id, input())
        assertEquals("NOT_FOUND", other.admin.refusedQuery("outsideVisits", "hospitalizationId" to id, select = select).code)
        assertEquals("NOT_FOUND", other.admin.refused("registerOutsideVisit", "hospitalizationId" to id, "input" to input(), select = select).code)
    }

    @Test
    fun `UC-026 相手が算定した内容を残し、直すときに前の内容を読める`() {
        val clinic = clinic()
        val shown = "outsideVisit { id deductionPercent claim { includesBundledServices includesExpensiveScan isSettledByAgreement } }"
        val id = clinic.admitTo("療養")
        fun claim(visit: JsonNode) = visit["outsideVisit"]["claim"].let { listOf("includesBundledServices", "includesExpensiveScan", "isSettledByAgreement").map { name -> it[name].asBoolean() } }
        val input = input("includesBundledServices" to true, "includesExpensiveScan" to true)
        val visit = clinic.admin.mutate("registerOutsideVisit", "hospitalizationId" to id, "input" to input, select = shown)
        assertEquals(listOf(true, true, false), claim(visit))
        assertEquals(listOf(true, true, false), claim(clinic.admin.query("outsideVisits", "hospitalizationId" to id, select = shown)[0]))
        clinic.admin.mutate("updateOutsideVisit", "id" to visit["outsideVisit"].recordId, "input" to input("isSettledByAgreement" to true), select = shown)
        assertEquals(listOf(false, false, true), claim(clinic.admin.query("outsideVisits", "hospitalizationId" to id, select = shown)[0]))
    }
}
