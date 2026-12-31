package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

/** 正常範囲と評価表は、すべて架空のもの */
class Uc030MeasurementsTest : KuraseconTest() {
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
        assertEquals(listOf<String?>("体温", "収縮期血圧", "拡張期血圧", "脈拍", "呼吸", "SpO2", "血糖"), vitals["items"].rows.map { it["item"].text("name") })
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
        // 出典：BR-066 の境。左から乳児の最後の日、幼児の最初の日、幼児の最後の日、学童の最初の日、学童の最後の日、成人の最初の日
        val births = listOf("2025-06-17", "2025-06-16", "2019-06-17", "2019-06-16", "2013-06-17", "2013-06-16")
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

    @Test
    fun `BR-066 バイタルサインには、年齢区分ごとの初期値が入っている`() {
        val vitals = clinic().admin.query("measurementCategories", select = "category { name } items { item { name } normalRanges { ageGroup lowerLimit upperLimit } }").rows.first { it["category"].text("name") == "バイタルサイン" }
        fun ranges(name: String) = vitals["items"].rows.first { it["item"].text("name") == name }["normalRanges"].rows
            .associate { it.text("ageGroup") to (it.text("lowerLimit")?.toBigDecimal()?.stripTrailingZeros()?.toPlainString() to it.text("upperLimit")?.toBigDecimal()?.stripTrailingZeros()?.toPlainString()) }
        val groups = listOf("成人", "学童", "幼児", "乳児")
        fun expected(vararg values: Pair<String?, String?>) = groups.zip(values).toMap()
        assertEquals<Map<*, *>>(expected("35.8" to "37.2", "35.6" to "37.3", "35.8" to "37.5", "36.3" to "37.5"), ranges("体温"))
        assertEquals<Map<*, *>>(expected("80" to "140", "70" to "120", "70" to "110", "70" to "110"), ranges("収縮期血圧"))
        assertEquals<Map<*, *>>(expected(null to "100"), ranges("拡張期血圧"))
        assertEquals<Map<*, *>>(expected("50" to "100", "60" to "110", "80" to "130", "100" to "150"), ranges("脈拍"))
        assertEquals<Map<*, *>>(expected("12" to "20", "12" to "22", "25" to "40", "35" to "50"), ranges("呼吸"))
        assertEquals<Map<*, *>>(expected("92" to null, "92" to null, "92" to null, "92" to null), ranges("SpO2"))
    }

    private val edited = "record { id recordedAt updatedAt isDeleted } recordedBy updatedBy values { value abnormalFlag memo }"
    private fun User.revisions(record: Long) = query("measurementRevisions", "measurementRecordId" to record, select = "editedBy revision { editedAt content }").rows

    @Test
    fun `UC-030 A5 BR-235 値、備考、記録日時を直すと、最後に編集した職員と日時を示し、直す前の内容が履歴に残る`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val vitals = clinic.admin.category()
        val temperature = vitals.item("体温")
        val (first, second) = listOf("看護師甲", "看護師乙").map { clinic.staff(occupation = "看護師", input = mapOf("name" to it)) }
        val record = first.save(patient, input(vitals.id(), value(temperature, "38.6", "架空の備考"), at = "2026-06-15T08:00:00+09:00"))["record"].recordId
        val before = first.query("measurements", "patientId" to patient, "from" to "2026-06-15", "to" to "2026-06-15", select = edited)[0]
        assertEquals(null to 0, before.text("updatedBy") to first.revisions(record).size)
        second.mutate("updateMeasurement", "id" to record, "values" to listOf(value(temperature, "38.6", "架空の備考")), select = edited)
        assertEquals(0, first.revisions(record).size, "何も変わらなければ、直したことにしない")

        at("2026-06-15T09:30")
        val saved = second.mutate("updateMeasurement", "id" to record, "values" to listOf(value(temperature, "36.8")), "recordedAt" to "2026-06-15T08:30:00+09:00", select = edited)
        assertEquals(listOf<String?>("2026-06-15T08:30+09:00", "2026-06-15T09:30+09:00"), listOf("recordedAt", "updatedAt").map(saved["record"]::text))
        assertEquals("看護師甲" to "看護師乙", saved.text("recordedBy") to saved.text("updatedBy"))
        assertEquals("36.8" to null, saved["values"][0].let { it.text("value") to it.text("abnormalFlag") })
        val revision = first.revisions(record).single()
        assertEquals("看護師乙" to "記録日時：2026-06-15 08:00\n体温：38.6 H（架空の備考）", revision.text("editedBy") to revision["revision"].text("content"))
        first.mutate("updateMeasurement", "id" to record, "values" to listOf(value(temperature, "36.9")), select = edited)
        assertEquals(listOf<String?>("看護師甲", "看護師乙"), first.revisions(record).map { it.text("editedBy") }, "新しい順")
        first.refused("updateMeasurement", "id" to record, "values" to listOf(value(temperature, "36.9")), "recordedAt" to "2026-06-16T08:00:00+09:00", select = edited)
    }

    @Test
    fun `BR-236 記録日時を直すと、直した後の日の年齢と正常範囲で判定し直す`() {
        val clinic = clinic()
        val vitals = clinic.admin.category()
        val (pulse, breath) = listOf("脈拍", "呼吸").map { vitals.item(it) }
        // 6/14 に 13 歳になる（誕生日の前日。BR-027）。脈拍 105 は、学童では範囲内、成人では高い
        val patient = clinic.patient(birthDate = "2013-06-15")
        val record = clinic.admin.save(patient, input(vitals.id(), value(pulse, "105"), value(breath, "21"), at = "2026-06-14T08:00:00+09:00"))
        assertEquals(listOf<String?>("H", "H"), record["values"].texts("abnormalFlag"))
        clinic.admin.mutate("abolishMeasurementItem", "id" to breath, select = "id")
        fun move(to: String) = clinic.admin.mutate("updateMeasurement", "id" to record["record"].recordId, "values" to listOf(value(pulse, "105")), "recordedAt" to to, select = view)["values"].texts("abnormalFlag")
        assertEquals(listOf<String?>(null, null), move("2026-06-13T08:00:00+09:00"), "廃止した項目も、値は変えずに判定し直す")
        clinic.ranges(pulse, range("成人", "50", "110"), from = "2026-06-15")
        assertEquals(listOf<String?>("H", "H"), move("2026-06-14T08:00:00+09:00"))
        assertEquals(listOf<String?>(null, "H"), move("2026-06-15T08:00:00+09:00"))
    }

    @Test
    fun `UC-030 A6 BR-235 間違えた記録を削除すると一覧とカレンダーに出ず、記録と履歴は残る`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val vitals = clinic.admin.category()
        val temperature = vitals.item("体温")
        val record = clinic.admin.save(patient, input(vitals.id(), value(temperature, "36.5")))["record"].recordId
        clinic.admin.mutate("updateMeasurement", "id" to record, "values" to listOf(value(temperature, "36.6")), select = view)
        val deleted = clinic.admin.mutate("deleteMeasurement", "id" to record, select = edited)
        assertEquals("true" to "36.6", deleted["record"].text("isDeleted") to deleted["values"][0].text("value"))
        assertEquals(0, clinic.admin.list(patient).size())
        fun calendar(from: String, to: String) = clinic.admin.query("patientCalendar", "patientId" to patient, "from" to from, "to" to to, select = "measurements { categoryName } latestBefore { name }")
        assertEquals(0, calendar("2026-06-10", "2026-06-16")["measurements"].size())
        assertEquals(0, calendar("2026-06-20", "2026-06-22")["latestBefore"].size())
        assertEquals(1, clinic.admin.revisions(record).size)
        assertContains(clinic.admin.refused("updateMeasurement", "id" to record, "values" to listOf(value(temperature, "36.7")), select = view).reasons.single(), "削除済")
        clinic.admin.refused("deleteMeasurement", "id" to record, select = edited)
    }

    @Test
    fun `UC-030 ほかの医療機関の記録は、削除も、履歴の表示もできない`() {
        val clinic = clinic()
        val vitals = clinic.admin.category()
        val record = clinic.admin.save(clinic.patient(), input(vitals.id(), value(vitals.item("体温"), "36.5")))["record"].recordId
        val stranger = clinic("別の架空病院").admin
        assertEquals("NOT_FOUND", stranger.refused("deleteMeasurement", "id" to record, select = edited).code)
        assertEquals("NOT_FOUND", stranger.refusedQuery("measurementRevisions", "measurementRecordId" to record, select = "editedBy").code)
    }

    @Test
    fun `BR-251 血糖は標準の項目に入っていて、正常範囲を持たず、mg-dL の整数で入力する`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val vitals = clinic.admin.category()
        val glucose = vitals.item("血糖")
        val shown = vitals["items"].rows.first { it["item"].recordId == glucose }
        assertEquals("mg/dL" to 0, shown["item"].text("unit") to shown["normalRanges"].size())
        val saved = clinic.admin.save(patient, input(vitals.id(), value(glucose, "350")))["values"][0]
        assertEquals("350" to null, saved.text("value") to saved.text("abnormalFlag"))
        clinic.admin.refused("saveMeasurement", "patientId" to patient, "input" to input(vitals.id(), value(glucose, "98.5")), select = view)
        clinic.admin.refused("saveMeasurement", "patientId" to patient, "input" to input(vitals.id(), value(glucose, "高い")), select = view)
        // 病院が範囲を決めれば、数字はその範囲で判定する
        clinic.ranges(glucose, range("成人", "70", "200"))
        assertEquals("H", clinic.admin.save(patient, input(vitals.id(), value(glucose, "201")))["values"][0].text("abnormalFlag"))
    }

    @Test
    fun `BR-251 個別の入力では Hi と Lo をその文字のまま登録し、H と L の印を付ける`() {
        val clinic = clinic()
        val vitals = clinic.admin.category()
        val glucose = vitals.item("血糖")
        // 正常範囲のない項目で、生年月日がない患者にも印を付ける
        val patient = clinic.patient(birthDate = null)
        fun JsonNode.shown() = this["values"].rows.map { it.text("value") to it.text("abnormalFlag") }
        val high = clinic.admin.save(patient, input(vitals.id(), value(glucose, "Hi")))
        assertEquals(listOf<Pair<String?, String?>>("Hi" to "H"), high.shown())
        assertEquals(listOf<Pair<String?, String?>>("Lo" to "L"), clinic.admin.save(patient, input(vitals.id(), value(glucose, "Lo"))).shown())
        val corrected = clinic.admin.mutate("updateMeasurement", "id" to high["record"].recordId, "values" to listOf(value(glucose, "Lo")), select = view)
        assertEquals(listOf<Pair<String?, String?>>("Lo" to "L"), corrected.shown())
        clinic.admin.refused("saveMeasurement", "patientId" to patient, "input" to input(vitals.id(), value(vitals.item("体温"), "Hi")), select = view)
        clinic.admin.mutate("abolishMeasurementItem", "id" to glucose, select = "id")
        val kept = clinic.admin.mutate("updateMeasurement", "id" to high["record"].recordId, "values" to listOf(value(vitals.item("脈拍"), "60")), select = view)
        assertEquals(setOf<Pair<String?, String?>>("60" to null, "Lo" to "L"), kept.shown().toSet(), "廃止した後に、同じ記録のほかの値を直しても残る")
    }

    @Test
    fun `BR-251 UC-030 A1 一括入力の血糖は、数字だけを受け付ける`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val vitals = clinic.admin.category()
        fun rows(entered: String) = arrayOf<Pair<String, Any?>>("measurementCategoryId" to vitals.id(), "rows" to listOf(mapOf("patientId" to patient, "values" to listOf(value(vitals.item("血糖"), entered)))))
        assertEquals(listOf("「血糖」は数字で入力してください"), clinic.admin.refused("saveWardMeasurements", *rows("Hi"), select = view).reasons)
        assertEquals("120", clinic.admin.mutate("saveWardMeasurements", *rows("120"), select = view)[0]["values"][0].text("value"))
    }
}
