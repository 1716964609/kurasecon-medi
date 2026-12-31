package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertEquals

class Uc028InpatientRecordsTest : KuraseconTest() {
    private val select = "record { id content status performedAt } type { name } author { id }"

    private fun Clinic.type(name: String) = admin.query("clinicalDocumentTypes", select = "id name").rows.first { it.text("name") == name }.recordId
    private fun Clinic.write(user: User, id: Long, type: String, content: String, at: String = "2026-06-15T08:00:00+09:00") = user.mutate(
        "addInpatientRecord", "hospitalizationId" to id, "input" to mapOf("clinicalDocumentTypeId" to type(type), "content" to content, "performedAt" to at), select = select,
    )
    private fun Clinic.contents(id: Long, vararg more: Pair<String, Any?>) =
        admin.query("inpatientRecords", "hospitalizationId" to id, *more, select = select).rows.map { it["record"].text("content") }

    @Test
    fun `UC-028 各職種の記録を、実施した時刻の順に一か所で見られる`() {
        val clinic = clinic()
        val id = clinic.admit(clinic.patient(), clinic.doctor(), "2026-06-14")
        clinic.write(clinic.staff(occupation = "看護師"), id, "看護", "夜間の様子", "2026-06-15T06:00:00+09:00")
        clinic.write(clinic.doctor(), id, "入院", "回診", "2026-06-14T17:00:00+09:00")
        assertEquals(listOf<String?>("回診", "夜間の様子"), clinic.contents(id))
    }

    @Test
    fun `UC-028 A1 分類で絞り込める`() {
        val clinic = clinic()
        val id = clinic.admit(clinic.patient(), clinic.doctor(), "2026-06-14")
        clinic.write(clinic.admin, id, "看護", "看護の記録")
        clinic.write(clinic.admin, id, "リハビリ", "リハビリの記録")
        assertEquals(listOf<String?>("看護の記録"), clinic.contents(id, "clinicalDocumentTypeIds" to listOf(clinic.type("看護"))))
    }

    @Test
    fun `UC-028 A2 削除した記録は一覧から消えるが、履歴では見られる`() {
        val clinic = clinic()
        val id = clinic.admit(clinic.patient(), clinic.doctor(), "2026-06-14")
        val record = clinic.write(clinic.admin, id, "看護", "間違えた記録")["record"].recordId
        assertEquals("削除済", clinic.admin.mutate("deleteInpatientRecord", "id" to record, select = select)["record"].text("status"))
        assertEquals(emptyList(), clinic.contents(id))
        assertEquals(listOf<String?>("間違えた記録"), clinic.contents(id, "includesDeleted" to true))
    }

    @Test
    fun `UC-028 A3 記録を直すと、変更前の内容が残る`() {
        val clinic = clinic()
        val id = clinic.admit(clinic.patient(), clinic.doctor(), "2026-06-14")
        val record = clinic.write(clinic.admin, id, "看護", "直す前")["record"].recordId
        val input = mapOf("clinicalDocumentTypeId" to clinic.type("看護"), "content" to "直した後")
        val updated = clinic.admin.mutate("updateInpatientRecord", "id" to record, "input" to input, select = select)["record"]
        assertEquals("2026-06-15T08:00+09:00", updated.text("performedAt"), "実施日時は変わらない")
        val history = clinic.admin.query("documentRevisions", "clinicalDocumentId" to record, select = "revision { content }")
        assertEquals(listOf<String?>("直す前", "直した後"), history.rows.map { it["revision"].text("content") })
    }

    @Test
    fun `UC-028 A4 BR-061 独自の分類を足せるが、固定の 4 分類は改名も削除もできない`() {
        val clinic = clinic()
        val id = clinic.admit(clinic.patient(), clinic.doctor(), "2026-06-14")
        val own = clinic.admin.mutate("addClinicalDocumentType", "name" to "栄養", "sortOrder" to 5, select = "id").recordId
        val fixed = clinic.admin.query("clinicalDocumentTypes", select = "id name isFixed").rows.filter { it["isFixed"].asBoolean() }
        assertEquals(listOf<String?>("入院", "看護", "リハビリ", "手術"), fixed.map { it.text("name") })
        assertRule("BR-061", clinic.admin.refused("updateClinicalDocumentType", "id" to fixed[0].recordId, "name" to "別名", "sortOrder" to 1, select = "id"))
        assertRule("BR-061", clinic.admin.refused("deleteClinicalDocumentType", "id" to fixed[0].recordId))
        clinic.write(clinic.admin, id, "栄養", "栄養の記録")
        assertRule("BR-061", clinic.admin.refused("deleteClinicalDocumentType", "id" to own))
        val unused = clinic.admin.mutate("addClinicalDocumentType", "name" to "使わない分類", "sortOrder" to 6, select = "id").recordId
        clinic.admin.mutate("deleteClinicalDocumentType", "id" to unused)
    }

    @Test
    fun `UC-028 入院していない日の記録は追加できない`() {
        val clinic = clinic()
        val id = clinic.admit(clinic.patient(), clinic.doctor(), "2026-06-14")
        for (at in listOf("2026-06-13T10:00:00+09:00", "2026-06-16T10:00:00+09:00")) {
            val input = mapOf("clinicalDocumentTypeId" to clinic.type("看護"), "content" to "記録", "performedAt" to at)
            clinic.admin.refused("addInpatientRecord", "hospitalizationId" to id, "input" to input, select = select)
        }
        assertEquals(emptyList(), clinic.contents(id))
    }

    @Test
    fun `UC-028 ほかの医療機関の記録は見えず、追加もできない`() {
        val clinic = clinic()
        val other = clinic("架空の別の病院")
        val id = clinic.admit(clinic.patient(), clinic.doctor(), "2026-06-14")
        val record = clinic.write(clinic.admin, id, "看護", "記録")["record"].recordId
        assertEquals("NOT_FOUND", other.admin.refusedQuery("inpatientRecords", "hospitalizationId" to id, select = select).code)
        assertEquals("NOT_FOUND", other.admin.refused("deleteInpatientRecord", "id" to record, select = select).code)
        val input = mapOf("clinicalDocumentTypeId" to other.type("看護"), "content" to "記録")
        assertEquals("NOT_FOUND", other.admin.refused("addInpatientRecord", "hospitalizationId" to id, "input" to input, select = select).code)
    }
}
