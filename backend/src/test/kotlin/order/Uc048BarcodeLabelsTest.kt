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
import kotlin.test.assertNotNull

/** 薬は、すべて架空のもの */
class Uc048BarcodeLabelsTest : KuraseconTest() {
    private val select = "kind patient { patientNumber name } stay { ward { name } } task { task { id scheduledTime } rp { rp { rpNumber injectionTechnique } items { name item { dose unit } } } } label { id code printedAt } isAlreadyPrinted"

    private inner class Scene {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val pharmacist = clinic.staff(occupation = "薬剤師")
        val patient = clinic.patient()
        val stay = clinic.admit(patient, doctor)
        val medicine = Masters.register(clinic.admin, "2026-06-01", "medicines" to listOf(medicine("1", form = "注射"))).let { clinic.medicine("1", "架空の注射薬", form = "注射", unit = "mL") }
        fun preview(kind: String, vararg more: Pair<String, Any?>) = pharmacist.query("labelPreview", "kind" to kind, "patientId" to patient, *more, select = select).rows
        fun print(kind: String, vararg more: Pair<String, Any?>) = pharmacist.mutate("printLabels", "kind" to kind, "patientId" to patient, *more, select = select).rows
        fun inject(vararg times: String, days: Int = 1) = clinic.inject(doctor, stay, medicine, *times, days = days)
    }

    @Test
    fun `UC-048 注射ラベルを確かめてから、投与 1 回ごとにバーコードを付けて印刷する`(): Unit = with(Scene()) {
        inject("09:00", "18:00", days = 2)
        val shown = preview("注射ラベル")
        assertEquals(listOf<String?>("09:00", "18:00"), shown.map { it["task"]["task"].text("scheduledTime") })
        assertEquals(listOf(true, true), shown.map { it["label"].isNull && !it["isAlreadyPrinted"].asBoolean() }, "見るだけでは、ラベルは作られない")
        val rp = shown[0]["task"]["rp"]
        assertEquals(listOf("P1", "架空の注射薬", "点滴"), listOf(shown[0]["patient"].text("patientNumber"), rp["items"][0].text("name"), rp["rp"].text("injectionTechnique")))
        val printed = print("注射ラベル")
        assertEquals(2, printed.map { assertNotNull(it["label"].text("code")) }.toSet().size)
        assertEquals("2026-06-15T09:00+09:00", printed[0]["label"].text("printedAt"))
        assertEquals(listOf(true, true), preview("注射ラベル").map { it["isAlreadyPrinted"].asBoolean() })
        assertEquals(1, print("注射ラベル", "taskIds" to listOf(shown[1]["task"]["task"].recordId)).size, "1 回分だけを刷り直せる")
        assertEquals(2, print("注射ラベル", "date" to "2026-06-16").size)
    }

    @Test
    fun `UC-048 リストバンドとベッドネームを、入院中の患者に印刷する`(): Unit = with(Scene()) {
        val codes = listOf("リストバンド", "ベッドネーム").map { kind ->
            assertEquals("架空病棟", preview(kind).single()["stay"]["ward"].text("name"))
            print(kind).single()["label"].text("code")
        }
        assertEquals(2, codes.toSet().size)
    }

    @Test
    fun `UC-048 入院もオーダーもない患者には印刷できない`(): Unit = with(Scene()) {
        val outpatient = clinic.patient()
        for (kind in listOf("リストバンド", "ベッドネーム")) pharmacist.refused("printLabels", "kind" to kind, "patientId" to outpatient, select = select)
        val refusal = pharmacist.refused("printLabels", "kind" to "注射ラベル", "patientId" to outpatient, select = select)
        assertContains(refusal.reasons.single(), "印刷する投与がありません")
        val header = mapOf("sessionId" to clinic.session(outpatient, doctor))
        doctor.mutate("orderInjection", "header" to header, "input" to clinic.injectionInput(medicine), select = "order { id }")
        assertEquals(1, pharmacist.mutate("printLabels", "kind" to "リストバンド", "patientId" to outpatient, select = select).size(), "外来でも、注射があれば印刷できる")
    }

    @Test
    fun `BR-122 UC-048 A1 オーダーを変更すると古いラベルは無効になり、新しい投与のラベルを刷り直す`(): Unit = with(Scene()) {
        val order = inject()
        val old = print("注射ラベル").single()
        doctor.mutate("changeInjection", "id" to order, "change" to emptyMap<String, Any?>(), "input" to clinic.injectionInput(medicine, dose = 200), select = "order { id }")
        val shown = preview("注射ラベル").single()
        assertEquals(false, shown["isAlreadyPrinted"].asBoolean())
        val new = print("注射ラベル").single()
        assertEquals(200.0, new["task"]["rp"]["items"][0]["item"]["dose"].asString().toDouble())
        assertEquals(false, old["label"].text("code") == new["label"].text("code"))
        val refusal = pharmacist.refused("printLabels", "kind" to "注射ラベル", "patientId" to patient, "taskIds" to listOf(old["task"]["task"].recordId), select = select)
        assertContains(refusal.reasons.single(), "印刷できない")
    }

    @Test
    fun `UC-048 ほかの医療機関の患者のラベルは、見ることも印刷もできない`(): Unit = with(Scene()) {
        inject()
        val stranger = clinic("別の架空病院").admin
        for (kind in listOf("注射ラベル", "リストバンド")) {
            assertEquals("NOT_FOUND", stranger.refusedQuery("labelPreview", "kind" to kind, "patientId" to patient, select = select).code)
            assertEquals("NOT_FOUND", stranger.refused("printLabels", "kind" to kind, "patientId" to patient, select = select).code)
        }
    }
}
