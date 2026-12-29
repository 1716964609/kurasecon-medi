package com.sunlightjetrans.henrypoc.karte

import com.sunlightjetrans.henrypoc.Clinic
import com.sunlightjetrans.henrypoc.HenryTest
import com.sunlightjetrans.henrypoc.User
import com.sunlightjetrans.henrypoc.recordId
import com.sunlightjetrans.henrypoc.rows
import com.sunlightjetrans.henrypoc.text
import com.sunlightjetrans.henrypoc.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

/** 正常範囲と評価表は、すべて架空のもの */
class Uc030MeasurementsTest : HenryTest() {
    private val view = "record { id recordedAt } recordedBy values { measurementItemId value abnormalFlag memo }"
    private val sheet = "patient { id } items { item { id name } isVisible normalRange { lowerLimit upperLimit } }"

    private fun User.categories() = query("measurementCategories", select = "category { id name isStandard } items { item { id name unit } options { label } normalRanges { ageGroup upperLimit } }").rows
    private fun User.category(name: String = "バイタルサイン") = categories().first { it["category"].text("name") == name }
    private fun JsonNode.id() = this["category"].recordId
    private fun JsonNode.item(name: String) = this["items"].rows.first { it["item"].text("name") == name }["item"].recordId

    private fun range(group: String, lower: String, upper: String) = mapOf("ageGroup" to group, "lowerLimit" to lower, "upperLimit" to upper)
    private fun Clinic.ranges(item: Long, vararg ranges: Map<String, Any?>, from: String = "2026-06-01") =
        admin.mutate("changeNormalRanges", "measurementItemId" to item, "effectiveFrom" to from, "ranges" to ranges.toList(), select = "id")

    private fun value(item: Long, value: String, memo: String? = null) = mapOf("measurementItemId" to item, "value" to value, "memo" to memo)
    private fun input(category: Long, vararg values: Map<String, Any?>, at: String? = null) =
        mapOf("measurementCategoryId" to category, "recordedAt" to at, "values" to values.toList())

    private fun User.save(patient: Long, input: Map<String, Any?>) = mutate("saveMeasurement", "patientId" to patient, "input" to input, select = view)
    private fun User.list(patient: Long, from: String = "2026-06-01", to: String = "2026-06-30") =
        query("measurements", "patientId" to patient, "from" to from, "to" to to, select = view)

    private fun Clinic.customCategory(vararg items: Map<String, Any?>): JsonNode {
        val id = admin.mutate("registerMeasurementCategory", "name" to "架空の評価表", "sortOrder" to 10, select = "id").recordId
        items.forEach { admin.mutate("registerMeasurementItem", "measurementCategoryId" to id, "input" to it, select = "id") }
        return admin.category("架空の評価表")
    }

    @Test
    fun `UC-030 バイタルサインを入力すると、異常の印が付き、ほかの職種も一覧で見られる`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val vitals = clinic.admin.category()
        assertEquals(listOf<String?>("体温", "収縮期血圧", "拡張期血圧", "脈拍", "呼吸", "SpO2"), vitals["items"].rows.map { it["item"].text("name") })
        val (temperature, pulse, oxygen) = listOf("体温", "脈拍", "SpO2").map { vitals.item(it) }
        clinic.ranges(temperature, range("成人", "35.5", "37.5"))
        clinic.ranges(pulse, range("成人", "50", "100"))
        clinic.ranges(oxygen, range("成人", "95", "100"))
        val nurse = clinic.staff(occupation = "看護師", input = mapOf("name" to "架空 看護師"))
        nurse.save(patient, input(vitals.id(), value(temperature, "38.2", "悪寒あり"), value(pulse, "100"), value(oxygen, "90")))
        val seen = clinic.doctor().list(patient)[0]
        assertEquals("架空 看護師", seen.text("recordedBy"))
        assertEquals("2026-06-15T09:00+09:00", seen["record"].text("recordedAt"))
        assertEquals(listOf("38.2" to "H", "100" to null, "90" to "L"), seen["values"].rows.map { it.text("value") to it.text("abnormalFlag") })
        assertEquals("悪寒あり", seen["values"][0].text("memo"))
    }

    @Test
    fun `BR-066 同じ値でも、成人、学童、幼児、乳児に分けて判定する`() {
        val clinic = clinic()
        val vitals = clinic.admin.category()
        val pulse = vitals.item("脈拍")
        clinic.ranges(pulse, range("成人", "50", "90"), range("学童", "60", "110"), range("幼児", "70", "130"), range("乳児", "121", "160"))
        // 出典：Q-050 の境。左から乳児の最後の日、幼児の最初の日、幼児の最後の日、学童の最初の日、学童の最後の日、成人の最初の日
        val births = listOf("2025-06-17", "2025-06-16", "2020-06-17", "2020-06-16", "2011-06-17", "2011-06-16")
        val flags = births.map { clinic.admin.save(clinic.patient(birthDate = it), input(vitals.id(), value(pulse, "120")))["values"][0].text("abnormalFlag") }
        assertEquals(listOf("L", null, null, "H", "H", "H"), flags)
    }

    @Test
    fun `BR-067 体温は 0-1 度単位で入力する`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val vitals = clinic.admin.category()
        val temperature = vitals.item("体温")
        val refusal = clinic.admin.refused("saveMeasurement", "patientId" to patient, "input" to input(vitals.id(), value(temperature, "36.55")), select = view)
        assertEquals(listOf("「体温」は小数 1 桁までで入力してください"), refusal.reasons)
        assertEquals(0, clinic.admin.list(patient).size(), "数値は登録されていない")
        assertEquals("36.0", clinic.admin.save(patient, input(vitals.id(), value(temperature, "36")))["values"][0].text("value"))
    }

    @Test
    fun `BR-069 生年月日がない患者には、正常範囲と異常の印を示さない`() {
        val clinic = clinic()
        val vitals = clinic.admin.category()
        val temperature = vitals.item("体温")
        clinic.ranges(temperature, range("成人", "35.5", "37.5"))
        fun shown(patient: Long) = clinic.admin.query("measurementSheet", "patientId" to patient, "measurementCategoryId" to vitals.id(), select = sheet)["items"][0]["normalRange"]
        assertEquals("37.50", shown(clinic.patient()).text("upperLimit"))
        val unknown = clinic.patient(birthDate = null)
        assertTrue(shown(unknown).isNull)
        assertEquals(null, clinic.admin.save(unknown, input(vitals.id(), value(temperature, "40.0")))["values"][0].text("abnormalFlag"))
    }

    @Test
    fun `UC-030 A1 病棟を選ぶと患者が並び、まとめて入力できる。誤りがあれば何も登録しない`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val ward = clinic.ward()
        val patients = List(2) { clinic.patient() }
        patients.forEachIndexed { i, patient -> clinic.admit(patient, doctor, "2026-06-15", "roomId" to clinic.room(ward, "10${2 - i}")) }
        val elsewhere = clinic.ward("別の病棟")
        clinic.admit(clinic.patient(), doctor, "2026-06-15", "wardId" to elsewhere, "roomId" to clinic.room(elsewhere))
        val vitals = clinic.admin.category()
        val sheets = clinic.admin.query("wardMeasurementSheets", "wardId" to ward, "measurementCategoryId" to vitals.id(), select = sheet).rows
        assertEquals(patients.reversed(), sheets.map { it["patient"].recordId }, "病室の順に並ぶ")

        fun rows(vararg temperatures: String) = patients.zip(temperatures).map { (patient, t) -> mapOf("patientId" to patient, "values" to listOf(value(vitals.item("体温"), t))) }
        val refusal = clinic.admin.refused("saveWardMeasurements", "measurementCategoryId" to vitals.id(), "rows" to rows("36.5", "高い"), select = view)
        assertEquals(listOf("患者番号 P2：「体温」は数字で入力してください"), refusal.reasons)
        assertEquals(0, clinic.admin.list(patients[0]).size())
        clinic.admin.mutate("saveWardMeasurements", "measurementCategoryId" to vitals.id(), "rows" to rows("36.5", "36.8"), select = view)
        assertEquals(listOf("36.5", "36.8"), patients.map { clinic.admin.list(it)[0]["values"][0].text("value") })
    }

    @Test
    fun `UC-030 A2 病院独自の評価表を作ると、すぐに使え、選択肢の点数を合計する`() {
        val clinic = clinic()
        val choices = listOf(mapOf("label" to "できる", "score" to 0), mapOf("label" to "一部できる", "score" to 1), mapOf("label" to "できない", "score" to 2))
        val form = clinic.customCategory(
            mapOf("section" to "動作", "name" to "起き上がり", "inputType" to "単一選択", "options" to choices, "isRequired" to true),
            mapOf("section" to "動作", "name" to "装具", "inputType" to "複数選択", "options" to listOf(mapOf("label" to "右", "score" to 3), mapOf("label" to "左", "score" to 4))),
            mapOf("section" to "動作", "name" to "合計点", "inputType" to "合計", "aggregateMethod" to "合計", "normalRanges" to listOf(range("成人", "0", "5"))),
            mapOf("section" to "そのほか", "name" to "回数", "inputType" to "数字"),
        )
        val patient = clinic.patient()
        val nurse = clinic.staff()
        val saved = nurse.save(patient, input(form.id(), value(form.item("起き上がり"), "できない"), value(form.item("装具"), "右\n左"), value(form.item("回数"), "50")))
        val total = saved["values"].rows.first { it["measurementItemId"].asLong() == form.item("合計点") }
        assertEquals("9" to "H", total.text("value") to total.text("abnormalFlag"))
        val refusal = nurse.refused(
            "saveMeasurement", "patientId" to patient, "input" to input(form.id(), value(form.item("合計点"), "1"), value(form.item("装具"), "上")), select = view,
        )
        assertEquals(3, refusal.reasons.size, "合計は入力できない、選択肢にない、必須の項目がない：${refusal.reasons}")
        assertEquals("FORBIDDEN", nurse.refused("registerMeasurementCategory", "name" to "別の表", "sortOrder" to 1, select = "id").code)
    }

    @Test
    fun `UC-030 A2 表示する項目は、患者ごとに決められる`() {
        val clinic = clinic()
        val vitals = clinic.admin.category()
        val nurse = clinic.staff()
        val (patient, other) = List(2) { clinic.patient() }
        nurse.mutate("setMeasurementItemVisibility", "patientId" to patient, "measurementItemId" to vitals.item("呼吸"), "isVisible" to false, select = "id")
        fun visible(id: Long) = nurse.query("measurementSheet", "patientId" to id, "measurementCategoryId" to vitals.id(), select = sheet)["items"].rows
            .filter { it["isVisible"].asBoolean() }.map { it["item"].text("name") }
        assertEquals(listOf("呼吸"), visible(other) - visible(patient).toSet())
        nurse.mutate("setMeasurementItemVisibility", "patientId" to patient, "measurementItemId" to vitals.item("呼吸"), "isVisible" to true, select = "id")
        assertEquals(visible(other), visible(patient))
    }

    @Test
    fun `UC-030 A3 BR-070 廃止した項目は入力できず、過去の値は残るが変更もできない`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val vitals = clinic.admin.category()
        val (temperature, pulse) = listOf("体温", "脈拍").map { vitals.item(it) }
        val record = clinic.admin.save(patient, input(vitals.id(), value(temperature, "36.5"), value(pulse, "70")))["record"].recordId
        clinic.admin.mutate("abolishMeasurementItem", "id" to pulse, select = "abolishedOn")
        assertRule("BR-070", clinic.admin.refused("saveMeasurement", "patientId" to patient, "input" to input(vitals.id(), value(pulse, "80")), select = view))
        assertRule("BR-070", clinic.admin.refused("updateMeasurement", "id" to record, "values" to listOf(value(pulse, "80")), select = view))
        val updated = clinic.admin.mutate("updateMeasurement", "id" to record, "values" to listOf(value(temperature, "36.9")), select = view)
        assertEquals(listOf<String?>("36.9", "70"), updated["values"].texts("value"))
        assertRule("BR-070", clinic.admin.refused("updateMeasurementItem", "id" to pulse, "input" to mapOf("name" to "別の名前"), select = "id"))
    }

    @Test
    fun `BR-070 登録した項目の入力形式と選択肢を変える方法はない`() {
        val clinic = clinic()
        val item = clinic.admin.category().item("体温")
        for (change in listOf("inputType" to "文字", "options" to listOf(mapOf("label" to "高い")))) {
            assertEquals("SCHEMA", clinic.admin.refused("updateMeasurementItem", "id" to item, "input" to mapOf("name" to "体温", change), select = "id").code)
        }
    }

    @Test
    fun `BR-071 基準を変えると最新のものを表示し、H と L は実施当時の基準で判定する`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val vitals = clinic.admin.category()
        val temperature = vitals.item("体温")
        clinic.ranges(temperature, range("成人", "35.0", "38.0"))
        clinic.ranges(temperature, range("成人", "35.0", "37.0"), from = "2026-06-15")
        assertEquals("37.00", clinic.admin.category()["items"][0]["normalRanges"].texts("upperLimit").single())
        val flags = listOf("2026-06-14T20:00:00+09:00", "2026-06-15T08:00:00+09:00").map {
            clinic.admin.save(patient, input(vitals.id(), value(temperature, "37.5"), at = it))["values"][0].text("abnormalFlag")
        }
        assertEquals(listOf(null, "H"), flags)
    }

    @Test
    fun `UC-030 A4 医療区分を期間とともに登録する`() {
        val clinic = clinic()
        val id = clinic.admit(clinic.patient(), clinic.doctor(), "2026-06-10")
        fun input(category: Int, from: String, to: String? = null) = mapOf("targetCategory" to "架空の対象", "medicalCategory" to category, "startDate" to from, "endDate" to to)
        val nurse = clinic.staff()
        val first = nurse.mutate("registerMedicalCategory", "hospitalizationId" to id, "input" to input(2, "2026-06-10"), select = "id").recordId
        val overlap = nurse.refused("registerMedicalCategory", "hospitalizationId" to id, "input" to input(3, "2026-06-15"), select = "id")
        assertContains(overlap.reasons.single(), "重なります")
        nurse.refused("registerMedicalCategory", "hospitalizationId" to id, "input" to input(4, "2026-06-01"), select = "id")
        nurse.mutate("updateMedicalCategory", "id" to first, "input" to input(2, "2026-06-10", "2026-06-14"), select = "id")
        nurse.mutate("registerMedicalCategory", "hospitalizationId" to id, "input" to input(3, "2026-06-15"), select = "id")
        val shown = nurse.query("medicalCategories", "hospitalizationId" to id, select = "medicalCategory startDate").rows
        assertEquals(listOf(2 to "2026-06-10", 3 to "2026-06-15"), shown.map { it["medicalCategory"].asInt() to it.text("startDate") })
    }

    @Test
    fun `BR-068 ADL と医療区分を毎日評価できる`() {
        val clinic = clinic()
        val patient = clinic.patient()
        clinic.admit(patient, clinic.doctor(), "2026-06-10")
        val adl = clinic.admin.category("ADL と医療区分")
        for (day in 13..15) {
            clinic.admin.save(patient, input(adl.id(), value(adl.item("ADL 区分"), "3"), value(adl.item("医療区分"), "2"), at = "2026-06-${day}T08:00:00+09:00"))
        }
        assertEquals(List(3) { listOf<String?>("3", "2") }, clinic.admin.list(patient).rows.map { it["values"].texts("value") })
    }

    @Test
    fun `UC-030 ほかの医療機関の数値と評価は見えず、記録もできない`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val vitals = clinic.admin.category()
        val temperature = value(vitals.item("体温"), "36.5")
        val record = clinic.admin.save(patient, input(vitals.id(), temperature))["record"].recordId
        val other = clinic("別の架空病院")
        val period = arrayOf("from" to "2026-06-01", "to" to "2026-06-30")
        assertEquals("NOT_FOUND", other.admin.refusedQuery("measurements", "patientId" to patient, *period, select = view).code)
        assertEquals("NOT_FOUND", other.admin.refused("updateMeasurement", "id" to record, "values" to listOf(temperature), select = view).code)
        assertEquals("NOT_FOUND", other.admin.refused("saveMeasurement", "patientId" to other.patient(), "input" to input(vitals.id(), temperature), select = view).code)
        assertTrue(other.admin.categories().none { it.id() == vitals.id() })
    }
}
