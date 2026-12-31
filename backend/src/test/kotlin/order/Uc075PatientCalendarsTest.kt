package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.disease
import com.sunlightjetrans.kurasecon.medi.Masters.medicine
import com.sunlightjetrans.kurasecon.medi.Masters.procedure
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import tools.jackson.databind.JsonNode

/** 薬、病名、正常範囲は、すべて架空のもの */
class Uc075PatientCalendarsTest : KuraseconTest() {
    private val doses = "doses { task { id scheduledDate scheduledTime } status performerName record { performedAt comment verifiedByBarcode } }"
    private val rows = "rows { order { id kind status } rp { rp { rpNumber injectionTechnique days } timings { scheduledTime } items { name item { dose unit } } } " +
        "content { ... on ImagingContent { detail { bodyPart } } } startDate endDate isOpenEnded $doses }"
    private val measurements = "measurements { categoryName item { name } normalRange { upperLimit } values { recordedAt value abnormalFlag recordedByName } }"
    private val documents = "documents { document { id content performedAt } typeName authorName }"

    private inner class Scene {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val nurse = clinic.staff(occupation = "看護師")
        val patient = clinic.patient()
        val stay = clinic.admit(patient, doctor)
        private val masters = Masters.register(
            clinic.admin, "2026-06-01", "medicines" to listOf(medicine("1"), medicine("2", form = "外用"), medicine("3", form = "注射")),
            "procedures" to listOf(procedure("1")), "diseases" to listOf(disease("8000001", "架空の骨折")),
        )
        val tablet = clinic.medicine("1", "架空錠")
        val ointment = clinic.medicine("2", "架空軟膏", form = "外用", unit = "g")
        val injected = clinic.medicine("3", "架空の注射薬", form = "注射", unit = "mL")

        fun rp(medicine: Long = tablet, form: String = "内用", days: Int? = 7, vararg more: Pair<String, Any?>) =
            mapOf("dosageForm" to form, "usageNote" to "毎食後", "days" to days, "items" to listOf(mapOf("facilityMedicineId" to medicine, "dose" to "3"))) + more
        fun prescribe(vararg rps: Map<String, Any?>, start: String = "2026-06-15"): Long = order("orderPrescription", mapOf("dispensing" to "院内", "rps" to rps.toList()), "startDate" to start)
        fun order(name: String, input: Map<String, Any?>, vararg header: Pair<String, Any?>): Long =
            doctor.mutate(name, "header" to mapOf("hospitalizationId" to stay, "acceptsWarnings" to true) + header, "input" to input, select = "order { id }")["order"].recordId
        fun imaging(vararg header: Pair<String, Any?>) = order("orderImaging", clinic.imagingInput(), *header)
        fun accept(order: Long) = order.also { nurse.mutate("acceptOrders", "ids" to listOf(it), select = "order { id }") }
        fun discontinue(order: Long, from: String, vararg more: Pair<String, Any?>) = doctor.mutate("discontinueOrder", "id" to order, "from" to from, *more, select = "order { id }")
        fun calendar(select: String = rows, from: String = "2026-06-15", to: String = "2026-06-23"): JsonNode =
            nurse.query("patientCalendar", "patientId" to patient, "from" to from, "to" to to, select = select)
        fun bars(from: String = "2026-06-15", to: String = "2026-06-23") = calendar(rows, from, to)["rows"].rows.map { "${it["order"].text("id")} ${it.text("startDate")!!.takeLast(2)}-${it.text("endDate")!!.takeLast(2)}" }
        fun doses() = calendar()["rows"].rows.flatMap { it["doses"].rows }
    }

    @Test
    fun `UC-075 今日を中央にして日付を並べ、入院中の日には入院何日目かを示す`(): Unit = with(Scene()) {
        val days = calendar("patient { patientNumber } days { date hospitalizationId dayNumber }", "2026-06-13", "2026-06-17")
        assertEquals("P1", days["patient"].text("patientNumber"))
        assertEquals(listOf("13" to null, "14" to null, "15" to "1", "16" to "2", "17" to "3"), days["days"].rows.map { it.text("date")!!.takeLast(2) to it.text("dayNumber") })
        nurse.mutate("planDischarge", "hospitalizationId" to stay, "plannedOn" to "2026-06-16", select = "hospitalization { id }")
        assertEquals(listOf("1", "2", null), calendar("days { dayNumber }", to = "2026-06-17")["days"].rows.map { it.text("dayNumber") }, "退院の予定日の後には示さない")
    }

    @Test
    fun `BR-225 一度に見られる期間は 14 日までで、基準日を動かして別の期間を見られる（A1）`(): Unit = with(Scene()) {
        val order = prescribe(rp(days = 3))
        assertEquals(1, bars(to = "2026-06-28").size)
        assertRule("BR-225", nurse.refusedQuery("patientCalendar", "patientId" to patient, "from" to "2026-06-15", "to" to "2026-06-29", select = "undatedOrderCount"))
        nurse.refusedQuery("patientCalendar", "patientId" to patient, "from" to "2026-06-15", "to" to "2026-06-14", select = "undatedOrderCount")
        assertEquals(listOf("$order 15-17"), bars("2026-06-17", "2026-06-25"))
        assertEquals(emptyList(), bars("2026-06-18", "2026-06-26"))
    }

    @Test
    fun `BR-226 処方と注射は Rp ごとに 1 行とし、開始日の早い順、同じ日なら作成の早い順に並べる`(): Unit = with(Scene()) {
        val later = prescribe(rp(days = 2), start = "2026-06-17")
        val first = prescribe(rp(days = 2), rp(days = 5))
        val second = clinic.inject(doctor, stay, injected, days = 2)
        val shown = calendar()["rows"].rows
        assertEquals(listOf(first to "1", first to "2", second to "1", later to "1"), shown.map { it["order"].recordId to it["rp"]["rp"].text("rpNumber") })
        assertEquals(listOf("$first 15-16", "$first 15-19", "$second 15-16", "$later 17-18"), bars())
    }

    @Test
    fun `BR-227 期間の前に始まり、期間の中まで続く処方が出る`(): Unit = with(Scene()) {
        val order = prescribe(rp(days = 7), rp(days = 3))
        assertEquals(listOf("$order 15-21"), bars("2026-06-20", "2026-06-28"))
    }

    @Test
    fun `BR-227 日数のない外用薬と頓用薬は、処方日だけに出る`(): Unit = with(Scene()) {
        val order = prescribe(rp(ointment, "外用", null), rp(tablet, "内用", null, "isAsNeeded" to true, "repeatCount" to 5), rp(days = 4))
        assertEquals(listOf("$order 15-15", "$order 15-15", "$order 15-18"), bars())
        assertEquals(listOf("$order 15-18"), bars("2026-06-16", "2026-06-24"))
    }

    @Test
    fun `BR-227 中止した Rp は中止日の前日で終わり、開始日から中止した Rp は出ない`(): Unit = with(Scene()) {
        val prescription = prescribe(rp(days = 7), rp(days = 7))
        discontinue(prescription, "2026-06-18", "rpNumber" to 2)
        assertEquals(listOf("$prescription 15-21", "$prescription 15-17"), bars())
        discontinue(prescription, "2026-06-15", "rpNumber" to 2)
        assertEquals(listOf("$prescription 15-21"), bars())
        val injection = clinic.inject(doctor, stay, injected, days = 4)
        discontinue(injection, "2026-06-17")
        assertEquals("$injection 15-16", bars().last())
        assertEquals(listOf<String?>("2026-06-15", "2026-06-16"), doses().map { it["task"].text("scheduledDate") })
    }

    @Test
    fun `BR-227 食事とリハビリは終了日まで、終了日がなければ期間の端まで伸ばす`(): Unit = with(Scene()) {
        val meal = order("orderMeal", clinic.mealInput())
        val diseaseId = doctor.mutate(
            "registerPatientDisease", "patientId" to patient, "input" to mapOf("diseaseCode" to "8000001", "startDate" to "2026-06-15", "scope" to "入院・外来"), select = "disease { id }",
        )["disease"].recordId
        val rehabilitation = order(
            "orderRehabilitation", mapOf("diseaseCategory" to "運動器", "patientDiseaseId" to diseaseId, "startReason" to "手術日", "startDateForLimit" to "2026-06-15", "hasPt" to true, "endDate" to "2026-06-18"),
        )
        assertEquals(listOf("$meal 15-23", "$rehabilitation 15-18"), bars())
        assertEquals(listOf(true, false), calendar()["rows"].rows.map { it["isOpenEnded"].asBoolean() })
        assertEquals(listOf("$meal 15-30"), bars("2026-06-20", "2026-06-30"))
    }

    @Test
    fun `BR-229 注射には、手技、投与時刻、日数、薬剤、用量を示す`(): Unit = with(Scene()) {
        clinic.inject(doctor, stay, injected, "09:00", "18:00", days = 2)
        val rp = calendar()["rows"].rows.single()["rp"]
        assertEquals("点滴" to "2", rp["rp"].let { it.text("injectionTechnique") to it.text("days") })
        assertEquals(listOf<String?>("09:00", "18:00"), rp["timings"].rows.map { it.text("scheduledTime") })
        assertEquals(listOf("架空の注射薬", "mL"), rp["items"][0].let { listOf(it.text("name"), it["item"].text("unit")) })
    }

    @Test
    fun `BR-228 UC-075 A6 投与の印は、実施、スキップ、予定日超過、未投与を分け、記録と取消がすぐに反映される`(): Unit = with(Scene()) {
        clinic.inject(doctor, stay, injected, "09:00", "18:00", days = 2)
        val tasks = doses().map { it["task"].recordId }
        at("2026-06-15T09:20")
        nurse.mutate("verifyPerformer", "password" to PASSWORD)
        nurse.mutate("administerManually", "taskId" to tasks[0], "input" to mapOf("patientNumber" to "P1", "rpNumber" to 1, "reason" to "架空の故障", "performedAt" to "2026-06-15T09:10:00+09:00"), select = "status")
        nurse.mutate("skipTask", "taskId" to tasks[2], "reason" to "架空の絶食", select = "status")
        at("2026-06-16T08:00")
        assertEquals(listOf<String?>("実施済", "予定日超過", "スキップ", "未投与"), doses().map { it.text("status") })
        val done = doses()[0]
        assertEquals(listOf("09:00", "2026-06-15T09:10+09:00", "架空 職員2"), listOf(done["task"].text("scheduledTime"), done["record"].text("performedAt"), done.text("performerName")))
        assertEquals("架空の絶食", doses()[2]["record"].text("comment"))
        for (task in listOf(tasks[0], tasks[2])) nurse.mutate("cancelAdministration", "taskId" to task, "reason" to "架空の間違い", select = "status")
        assertEquals(listOf<String?>("予定日超過", "予定日超過", "未投与", "未投与"), doses().map { it.text("status") })
        assertEquals(true, doses().all { it["record"].isNull && it["performerName"].isNull })
    }

    @Test
    fun `UC-075 手順 6 検査、照射、リハビリの実施を、行った人と日時とともに示す`(): Unit = with(Scene()) {
        val image = accept(imaging("startDate" to "2026-06-15"))
        at("2026-06-16T10:00")
        nurse.mutate("receiveAtDepartment", "orderId" to image, select = "wardName")
        nurse.mutate("performAtDepartment", "orderId" to image, select = "wardName")
        val diseaseId = doctor.mutate(
            "registerPatientDisease", "patientId" to patient, "input" to mapOf("diseaseCode" to "8000001", "startDate" to "2026-06-15", "scope" to "入院・外来"), select = "disease { id }",
        )["disease"].recordId
        val rehabilitation = accept(
            order("orderRehabilitation", mapOf("diseaseCategory" to "運動器", "patientDiseaseId" to diseaseId, "startReason" to "手術日", "startDateForLimit" to "2026-06-15", "hasPt" to true), "startDate" to "2026-06-15"),
        )
        val record = nurse.mutate(
            "recordRehabilitation", "orderId" to rehabilitation,
            "input" to mapOf("startedAt" to "2026-06-16T09:00:00+09:00", "endedAt" to "2026-06-16T09:20:00+09:00", "content" to "架空の訓練", "procedureCode" to "1", "units" to 1), select = "record { id }",
        )["record"].recordId
        val select = "rows { content { ... on ImagingContent { detail { bodyPart } } } } receptions { orderId kind reception { status performedAt } performedByName } rehabilitations { record { content } therapistName }"
        val shown = calendar(select, from = "2026-06-16")
        val reception = shown["receptions"].rows.single()
        assertEquals(listOf("$image", "照射", "架空 職員2", "2026-06-16T10:00+09:00"), listOf(reception.text("orderId"), reception.text("kind"), reception.text("performedByName"), reception["reception"].text("performedAt")))
        assertEquals("架空の訓練" to "架空 職員2", shown["rehabilitations"].rows.single().let { it["record"].text("content") to it.text("therapistName") })
        assertEquals("胸部", calendar(select)["rows"][0]["content"]["detail"].text("bodyPart"))
        nurse.mutate("deleteRehabilitationRecord", "id" to record, select = "notice")
        nurse.mutate("cancelDepartmentReception", "orderId" to image, "reason" to "架空の間違い", select = "wardName")
        val after = calendar(select)
        assertEquals(0 to 0, after["receptions"].size() to after["rehabilitations"].size())
    }

    @Test
    fun `BR-231 処理待ちのオーダーは状態を添えて示し、取り消したものは出ず、日付未定は件数だけを示す`(): Unit = with(Scene()) {
        val pending = prescribe(rp())
        val effective = accept(prescribe(rp()))
        val asked = accept(prescribe(rp()))
        val canceled = prescribe(rp())
        nurse.mutate("cancelOrder", "id" to asked, "reason" to "架空の理由", select = "order { id }")
        doctor.mutate("cancelOrder", "id" to canceled, "reason" to "架空の理由", select = "order { id }")
        imaging("isDateUndecided" to true)
        val dropped = imaging("isDateUndecided" to true)
        doctor.mutate("cancelOrder", "id" to dropped, "reason" to "架空の理由", select = "order { id }")
        val shown = calendar("undatedOrderCount $rows")
        assertEquals(listOf(pending to "未受諾", effective to "有効", asked to "取消未承認"), shown["rows"].rows.map { it["order"].recordId to it["order"].text("status") })
        assertEquals(1, shown["undatedOrderCount"].asInt())
        nurse.mutate("confirmOrderCancellation", "id" to canceled, select = "order { id }")
        assertEquals(3, calendar()["rows"].size())
    }

    @Test
    fun `UC-075 文書記録を実施した日時で示し、削除した記録は出さない`(): Unit = with(Scene()) {
        val type = nurse.query("clinicalDocumentTypes", select = "id name").rows.first { it.text("name") == "看護" }.recordId
        fun write(content: String) = nurse.mutate("addInpatientRecord", "hospitalizationId" to stay, "input" to mapOf("clinicalDocumentTypeId" to type, "content" to content), select = "record { id }")["record"].recordId
        write("架空の観察")
        val deleted = write("架空の誤記")
        nurse.mutate("deleteInpatientRecord", "id" to deleted, select = "record { id }")
        val shown = calendar(documents)["documents"].rows.single()
        assertEquals(listOf("看護", "架空 職員2", "架空の観察", "2026-06-15T09:00+09:00"), listOf(shown.text("typeName"), shown.text("authorName"), shown["document"].text("content"), shown["document"].text("performedAt")))
        assertEquals(0, calendar(documents, from = "2026-06-16")["documents"].size())
    }

    @Test
    fun `BR-230 数値と評価に、実施した日の基準による H と L を付け、非表示の項目は出さない`(): Unit = with(Scene()) {
        val vitals = nurse.query("measurementCategories", select = "category { id name } items { item { id name } }").rows.first { it["category"].text("name") == "バイタルサイン" }
        fun item(name: String) = vitals["items"].rows.first { it["item"].text("name") == name }["item"].recordId
        fun range(from: String, upper: String) = clinic.admin.mutate(
            "changeNormalRanges", "measurementItemId" to item("体温"), "effectiveFrom" to from, "ranges" to listOf(mapOf("ageGroup" to "成人", "lowerLimit" to "35.5", "upperLimit" to upper)), select = "id",
        )
        fun save(vararg values: Pair<String, String>) = nurse.mutate(
            "saveMeasurement", "patientId" to patient, "input" to mapOf("measurementCategoryId" to vitals["category"].recordId, "values" to values.map { mapOf("measurementItemId" to item(it.first), "value" to it.second) }), select = "recordedBy",
        )
        range("2026-06-01", "37.5")
        save("体温" to "38.2", "脈拍" to "80")
        at("2026-06-15T15:00")
        save("体温" to "35.0")
        at("2026-06-16T09:00")
        range("2026-06-16", "39.0")
        save("体温" to "38.2")
        nurse.mutate("setMeasurementItemVisibility", "patientId" to patient, "measurementItemId" to item("脈拍"), "isVisible" to false, select = "id")
        val shown = calendar(measurements)["measurements"].rows.single()
        assertEquals(listOf<String?>("体温", "バイタルサイン"), listOf(shown["item"].text("name"), shown.text("categoryName")))
        assertEquals(listOf("38.2" to "H", "35.0" to "L", "38.2" to null), shown["values"].rows.map { it.text("value") to it.text("abnormalFlag") })
        assertEquals("架空 職員2", shown["values"][0].text("recordedByName"))
        assertEquals("39", shown["normalRange"].text("upperLimit")!!.substringBefore("."))
    }

    @Test
    fun `UC-075 A4 期間の中に何もない種類では、それより前で最も新しい日付を返す`(): Unit = with(Scene()) {
        prescribe(rp(days = 3))
        prescribe(rp(days = 2))
        imaging("startDate" to "2026-06-16")
        doctor.mutate("cancelOrder", "id" to imaging("startDate" to "2026-06-18"), "reason" to "架空の理由", select = "order { id }")
        val vitals = nurse.query("measurementCategories", select = "category { id } items { item { id } }").rows[0]
        nurse.mutate(
            "saveMeasurement", "patientId" to patient,
            "input" to mapOf("measurementCategoryId" to vitals["category"].recordId, "values" to listOf(mapOf("measurementItemId" to vitals["items"][0]["item"].recordId, "value" to "36.5"))), select = "recordedBy",
        )
        val type = nurse.query("clinicalDocumentTypes", select = "id name").rows.first { it.text("name") == "看護" }.recordId
        nurse.mutate("addInpatientRecord", "hospitalizationId" to stay, "input" to mapOf("clinicalDocumentTypeId" to type, "content" to "架空の観察"), select = "record { id }")
        val latest = calendar("rows { startDate } latestBefore { subject name date }", "2026-06-20", "2026-06-28")
        assertEquals(0, latest["rows"].size())
        assertEquals(
            setOf("処方 2026-06-17", "照射 2026-06-16", "バイタルサイン 2026-06-15", "看護 2026-06-15"), latest["latestBefore"].rows.map { "${it.text("name")} ${it.text("date")}" }.toSet(),
        )
        assertEquals(0, calendar("latestBefore { name }")["latestBefore"].size())
    }

    @Test
    fun `UC-075 A5 1 日だけを選ぶと、その日に有効なものだけがまとまる`(): Unit = with(Scene()) {
        val long = prescribe(rp(days = 7))
        prescribe(rp(days = 1))
        clinic.inject(doctor, stay, injected, days = 3)
        val day = calendar(from = "2026-06-17", to = "2026-06-17")["rows"].rows
        assertEquals(listOf("処方", "注射"), day.map { it["order"].text("kind") })
        assertEquals(long, day[0]["order"].recordId)
        assertEquals(listOf<String?>("2026-06-17"), day[1]["doses"].rows.map { it["task"].text("scheduledDate") })
        assertNull(day[0]["content"].takeUnless { it.isNull }, "処方の内容は Rp ごとに示す")
    }

    @Test
    fun `UC-075 ほかの医療機関の患者のカレンダーは見えない`(): Unit = with(Scene()) {
        prescribe(rp())
        val stranger = clinic("別の架空病院").admin
        assertEquals("NOT_FOUND", stranger.refusedQuery("patientCalendar", "patientId" to patient, "from" to "2026-06-15", "to" to "2026-06-23", select = "undatedOrderCount").code)
    }

    @Test
    fun `UC-075 手順 4 検体検査の結果をその日の値で示し、期間になければ最も新しい日付を示す`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        val test = clinic.admin.mutate("registerLabTest", "input" to mapOf("name" to "架空の検査", "unit" to "g/dL", "femaleUpperLimit" to "10"), select = "id").recordId
        val header = mapOf("sessionId" to clinic.session(patient, doctor), "startDate" to "2026-06-14")
        val order = doctor.mutate("orderLabTests", "header" to header, "input" to mapOf("items" to listOf(mapOf("labTestId" to test))), select = "order { id }")["order"].recordId
        clinic.admin.mutate("acceptOrders", "ids" to listOf(order), select = "order { id }")
        fun calendar(from: String, to: String) = doctor.query(
            "patientCalendar", "patientId" to patient, "from" to from, "to" to to,
            select = "labTestResults { name rows { labTest { name unit } range { upperLimit } cells { testedOn result { value abnormalFlag } } } } latestBefore { subject date }",
        )
        assertEquals(0, calendar("2026-06-11", "2026-06-19")["labTestResults"].size(), "結果待ちの項目は、オーダーの行だけに示す")
        clinic.admin.mutate("enterLabTestResults", "orderId" to order, "results" to listOf(mapOf("labTestId" to test, "value" to "12")), select = "order { id }")
        val row = calendar("2026-06-11", "2026-06-19")["labTestResults"][0]["rows"][0]
        assertEquals(listOf<String?>("架空の検査", "g/dL", "10.0000"), listOf(row["labTest"].text("name"), row["labTest"].text("unit"), row["range"].text("upperLimit")))
        assertEquals(listOf<String?>("2026-06-14", "12", "H"), row["cells"][0].let { listOf(it.text("testedOn"), it["result"].text("value"), it["result"].text("abnormalFlag")) })
        val latest = calendar("2026-06-15", "2026-06-19")["latestBefore"].rows.associate { it.text("subject") to it.text("date") }
        assertEquals("2026-06-14", latest["検体検査の結果"])
    }

    @Test
    fun `BR-239 体温、血圧、脈拍の、1 回ごとの値と時刻と正常範囲を返し、生年月日がなければ範囲を返さない`() {
        val clinic = clinic()
        val vitals = clinic.admin.query("measurementCategories", select = "category { id name } items { item { id name } }").rows.first { it["category"].text("name") == "バイタルサイン" }
        val values = mapOf("体温" to "36.5", "収縮期血圧" to "120", "拡張期血圧" to "70", "脈拍" to "60")
        fun shown(patient: Long) = clinic.admin.run {
            for (time in listOf("06:00", "08:30")) {
                val entered = values.map { (name, value) -> mapOf("measurementItemId" to vitals["items"].rows.first { it["item"].text("name") == name }["item"].recordId, "value" to value) }
                val input = mapOf("measurementCategoryId" to vitals["category"].recordId, "recordedAt" to "2026-06-15T$time:00+09:00", "values" to entered)
                mutate("saveMeasurement", "patientId" to patient, "input" to input, select = "record { id }")
            }
            query("patientCalendar", "patientId" to patient, "from" to "2026-06-15", "to" to "2026-06-15", select = "measurements { item { name } normalRange { lowerLimit upperLimit } values { value recordedAt } }")["measurements"].rows
        }
        val known = shown(clinic.patient())
        assertEquals(values.keys.toList<String?>(), known.map { it["item"].text("name") })
        assertEquals(listOf("36.5" to "2026-06-15T06:00+09:00", "36.5" to "2026-06-15T08:30+09:00"), known[0]["values"].rows.map { it.text("value") to it.text("recordedAt") })
        assertEquals("35.80" to "37.20", known[0]["normalRange"].let { it.text("lowerLimit") to it.text("upperLimit") })
        assertEquals(List(4) { true }, shown(clinic.patient(birthDate = null)).map { it["normalRange"].isNull })
    }

    private val printed = "measurements { categoryName item { name } values { recordedAt value abnormalFlag } } labTestResults { rows { labTest { name } cells { testedOn result { value enteredAt } } } }"

    @Test
    fun `BR-250 UC-075 A7 印刷する 1 日から 14 日までの期間で、同じ日の値を時刻を添えてすべて返し、値のない行と非表示の項目は返さない`(): Unit = with(Scene()) {
        val admin = clinic.admin
        val vitals = admin.query("measurementCategories", select = "category { id name } items { item { id name } }").rows.first { it["category"].text("name") == "バイタルサイン" }
        fun item(name: String) = vitals["items"].rows.first { it["item"].text("name") == name }["item"].recordId
        fun save(at: String, vararg values: Pair<String, String>) = nurse.mutate(
            "saveMeasurement", "patientId" to patient, "input" to mapOf(
                "measurementCategoryId" to vitals["category"].recordId, "recordedAt" to "$at:00+09:00", "values" to values.map { (name, value) -> mapOf("measurementItemId" to item(name), "value" to value) },
            ), select = "record { id }",
        )
        at("2026-06-28T20:00")
        save("2026-06-15T06:00", "体温" to "36.5", "脈拍" to "60")
        save("2026-06-28T06:00", "体温" to "36.8", "血糖" to "Hi")
        save("2026-06-28T18:30", "体温" to "38.0", "脈拍" to "70")
        admin.mutate("setMeasurementItemVisibility", "patientId" to patient, "measurementItemId" to item("脈拍"), "isVisible" to false, select = "id")
        fun print(from: String, to: String) = nurse.query("patientCalendar", "patientId" to patient, "from" to from, "to" to to, select = printed)["measurements"].rows
            .associate { row -> row["item"].text("name") to row["values"].rows.map { "${it.text("recordedAt")!!.substring(5, 16)} ${it.text("value")}${it.text("abnormalFlag").orEmpty()}" } }
        assertEquals(mapOf<String?, List<String>>("体温" to listOf("06-28T06:00 36.8", "06-28T18:30 38.0H"), "血糖" to listOf("06-28T06:00 HiH")), print("2026-06-28", "2026-06-28"))
        assertEquals(listOf("06-15T06:00 36.5", "06-28T06:00 36.8", "06-28T18:30 38.0H"), print("2026-06-15", "2026-06-28")["体温"])
        assertRule("BR-225", nurse.refusedQuery("patientCalendar", "patientId" to patient, "from" to "2026-06-14", "to" to "2026-06-28", select = printed))
    }

    @Test
    fun `BR-250 UC-075 A7 同じ日に二度調べた検体検査の結果も、それぞれの時刻を添えて返す`(): Unit = with(Scene()) {
        val test = clinic.admin.mutate("registerLabTest", "input" to mapOf("name" to "架空の検査"), select = "id").recordId
        for ((time, value) in listOf("10:00" to "5", "16:00" to "7")) {
            val order = accept(order("orderLabTests", mapOf("items" to listOf(mapOf("labTestId" to test)))))
            at("2026-06-15T$time")
            nurse.mutate("enterLabTestResults", "orderId" to order, "results" to listOf(mapOf("labTestId" to test, "value" to value)), select = "order { id }")
        }
        val cells = calendar(printed, "2026-06-13", "2026-06-15")["labTestResults"][0]["rows"][0]["cells"].rows
        assertEquals(listOf<Pair<String?, String?>>("2026-06-15T10:00+09:00" to "5", "2026-06-15T16:00+09:00" to "7"), cells.map { it["result"].text("enteredAt") to it["result"].text("value") })
    }
}
