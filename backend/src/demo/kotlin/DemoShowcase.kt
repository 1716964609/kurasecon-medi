package com.sunlightjetrans.kurasecon.medi.demo

import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.JST
import java.io.InputStream
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import tools.jackson.databind.JsonNode
import tools.jackson.module.kotlin.jacksonObjectMapper
import tools.jackson.module.kotlin.readValue

/** 見せるための患者を登録する職員と、病院の仕組み。[saveFile] は、図の名前と形式を渡すと、置いた場所の鍵を返す */
internal class ShowcaseDesk(val staff: Map<String, DemoApi>, val password: String, val saveFile: (String, String) -> String, val drainQueue: () -> Unit)

/**
 * 画面に出せるものが一通り埋まった 6 人。筋書きは resources/showcase/showcase.json にあり、日付は入れた日を 0 とする日数で書いてある。
 * 人はすべて架空。図と画像の出典は、同じ場所の SOURCES.md にある。
 */
internal class DemoShowcase(private val today: LocalDate, private val desk: ShowcaseDesk) {
    private val scenario = scenario()
    private val admin = by("admin")
    private val clerk = by("clerk")
    private val masters by lazy { Masters() }

    private fun by(account: String) = desk.staff.getValue(account)
    private fun day(offset: Int): LocalDate = today.plusDays(offset.toLong())

    /** 「-11 14:30」を日時にする */
    private fun at(words: String): OffsetDateTime = words.split(" ").let { (day, time) -> day(day.toInt()).atTime(LocalTime.parse(time)).atZone(JST).toOffsetDateTime() }

    fun fill() {
        val first = scenario.patients.flatMap { patient -> patient.visits.map { it.day } + listOfNotNull(patient.stay?.day) }.min()
        check(day(first) >= LocalDate.parse(DemoMasters.FROM)) { "見せるための患者の受診が、見本の点数表の開始日（${DemoMasters.FROM}）より前になります" }
        masters
        scenario.patients.forEachIndexed { i, patient -> Registration(patient, enroll(i, patient)).fill() }
        desk.drainQueue()
    }

    private fun enroll(i: Int, patient: ShowcasePatient): Long {
        val number = clerk.query("nextPatientNumber", select = "").asString()
        val input = mapOf(
            "patientNumber" to number, "name" to patient.name, "kana" to patient.kana, "birthDate" to patient.birthDate, "sex" to patient.sex,
            "postalCode" to "000-0000", "address" to "東京都架空区3-${i + 1}", "phoneNumber" to "03-0000-10%02d".format(i),
        )
        val id = clerk.mutate("registerPatient", "input" to input, select = "patient { id }")["patient"].recordId
        val isElderly = patient.insurance.system == "後期高齢者"
        val insurance = mapOf(
            "insuranceSystem" to patient.insurance.system, "insurerNumber" to if (isElderly) "39999997" else "99999997", "symbol" to "架空".takeUnless { isElderly }, "number" to "${90000000 + i}",
            "relationship" to patient.insurance.relationship, "burdenRate" to patient.insurance.burdenRate, "validFrom" to "2025-04-01",
        )
        clerk.mutate("registerHealthInsurance", "patientId" to id, "input" to insurance, select = "insurance { id }")
        return id
    }

    /** この 6 人のために足す、院内のマスター */
    private inner class Masters {
        private fun ids(query: String, vararg args: Pair<String, Any?>) = admin.query(query, *args, select = "id name").associate { it["name"].asString() to it.recordId }

        private val medicines = DemoMasters.SHOWCASE_MEDICINES.associate {
            it.name to admin.mutate("registerFacilityMedicine", "input" to mapOf("medicineCode" to it.code, "name" to it.name, "dosageForms" to it.form, "unit" to it.unit), select = "id").recordId
        } + DemoMasters.MEDICINES.associate { medicine ->
            medicine.name to admin.query("searchMedicines", "keyword" to medicine.name, select = "facilityMedicine { id name }").first { it["facilityMedicine"]["name"].asString() == medicine.name }["facilityMedicine"].recordId
        }
        private val externals = (DemoMasters.SHOWCASE_MEDICINES + DemoMasters.MEDICINES).filter { it.form == "外用" }.associate { it.name to it.unit }

        /** 診療行為のコードは、点数表の項目（showcase.json の procedure）から引く */
        val labTests = scenario.tests.withIndex().associate { (i, test) ->
            val input = mapOf(
                "name" to test.name, "testCode" to test.code, "procedureCode" to DemoScore.code(test.procedure), "unit" to test.unit.ifEmpty { null }, "resultCategory" to test.category, "sortOrder" to 100 + i,
                "maleLowerLimit" to test.male[0], "maleUpperLimit" to test.male[1], "femaleLowerLimit" to test.female[0], "femaleUpperLimit" to test.female[1],
            ) + listOfNotNull(test.decimalPlaces?.let { "decimalPlaces" to it })
            test.code to admin.mutate("registerLabTest", "input" to input, select = "id").recordId
        }
        private val categories: Map<String, Pair<Long, Map<String, Long>>>
        val problems: Map<String, Long>
        val documentTypes: Map<String, Long>
        val folders: Map<String, Long>
        val ward = admin.query("availableWards", "on" to today, select = "ward { id name }").associate { it["ward"]["name"].asString() to it["ward"].recordId }
        val room = admin.mutate("registerRoom", "wardId" to ward.getValue(WARD), "input" to mapOf("name" to ROOM, "bedCount" to 4), select = "id").recordId
        val doctors = admin.query("staffMembers", select = "staff { id name }").associate { it["staff"]["name"].asString() to it["staff"].recordId }.let { mapOf("doctor1" to it.getValue("架空 一郎"), "doctor2" to it.getValue("架空 桜")) }
        val departments = ids("departments")
        val purposes = ids("visitPurposes")
        val devices = ids("imagingDevices")
        val bodyParts = ids("imagingOptions", "kind" to "部位")
        val rice = ids("mealItems", "category" to "主食").getValue("米飯")
        val cash = ids("paymentMethods").getValue("現金")

        init {
            scenario.categories.forEachIndexed { i, category ->
                val id = admin.mutate("registerMeasurementCategory", "name" to category.name, "sortOrder" to 10 + i, select = "id").recordId
                for (item in category.items) admin.mutate("registerMeasurementItem", "measurementCategoryId" to id, "input" to item.input(), select = "id")
            }
            categories = admin.query("measurementCategories", select = "category { id name } items { item { id name } }").associate { row ->
                row["category"]["name"].asString() to (row["category"].recordId to row["items"].associate { it["item"]["name"].asString() to it["item"].recordId })
            }
            for ((large, middle, small, template) in scenario.problems) admin.mutate("registerNursingProblem", "input" to mapOf("largeItem" to large, "middleItem" to middle, "smallItem" to small, "template" to template), select = "id")
            problems = admin.query("nursingProblems", select = "id smallItem").associate { it["smallItem"].asString() to it.recordId }
            listOf("栄養", "薬剤").forEachIndexed { i, name -> admin.mutate("addClinicalDocumentType", "name" to name, "sortOrder" to 10 + i, select = "id") }
            documentTypes = ids("clinicalDocumentTypes")
            admin.mutate("registerPatientFileFolder", "name" to "画像", select = "id")
            folders = ids("patientFileFolders")
        }

        private fun ShowcaseItem.input(): Map<String, Any?> = mapOf("name" to name, "inputType" to inputType) + listOfNotNull(
            unit?.ifEmpty { null }?.let { "unit" to it }, decimalPlaces?.let { "decimalPlaces" to it }, aggregateMethod?.let { "aggregateMethod" to it },
            range?.takeIf { limits -> limits.any { it != null } }?.let { (lower, upper) -> "normalRanges" to listOf(mapOf("ageGroup" to "成人", "lowerLimit" to lower, "upperLimit" to upper)) },
            options?.let { rows -> "options" to rows.map { mapOf("label" to it[0].asString(), "score" to it[1].takeUnless { score -> score.isNull }?.asInt()) } },
        )

        fun category(name: String) = categories.getValue(name)
        fun medicine(name: String) = medicines.getValue(name)
        fun isExternal(name: String) = name in externals

        /** 用法マスター（DemoData）にある名前。吸入薬の用法はマスターにないので、自由に書く */
        fun usage(name: String, dose: String) = when (externals[name]) {
            "枚" -> "1 日 1 回貼付"
            "本" -> "1 日 1 回吸入"
            null -> when (dose) {
                "1" -> "1 日 1 回朝食後"
                "2" -> "1 日 2 回朝夕食後"
                else -> "1 日 3 回毎食後"
            }
            else -> "1 日 2 回塗布"
        }
    }

    private inner class Registration(private val patient: ShowcasePatient, private val id: Long) {
        private val files: Map<String, Long>

        init {
            for (allergy in patient.allergies) by("nurse1").mutate("registerPatientAllergy", "patientId" to id, "input" to allergy, select = "__typename")
            files = patient.files.associate { file ->
                val input = mapOf("title" to file.title, "memo" to file.memo, "patientFileFolderId" to file.folder?.let(masters.folders::getValue))
                file.key to by("nurse1").mutate("savePatientFile", "patientId" to id, "storageKey" to desk.saveFile(file.file, MIME_TYPES.getValue(file.file.substringAfterLast('.'))), "input" to input, select = "id").recordId
            }
        }

        fun fill() {
            patient.stay?.let(::admit)
            patient.visits.forEach(::visit)
            for (measure in patient.measures) measure(measure.category, measure.by, measure.items, measure.rows.map { row -> row.toList().map { value -> value.takeUnless { it.isNull }?.asString() } })
        }

        private fun body(text: String, images: List<String>) = (listOf(text) + images.map { "patient-file:${files.getValue(it)}" }).joinToString("\n")

        private fun registerDiseases(doctor: String, diseases: List<ShowcaseDisease>, scope: String, day: Int) {
            for (disease in diseases) {
                val input = mapOf("diseaseCode" to DemoMasters.diseaseCode(disease.name), "isMain" to disease.main, "scope" to scope, "startDate" to day(disease.day ?: day))
                by(doctor).mutate("registerPatientDisease", "patientId" to id, "input" to input, select = "disease { id }")
            }
        }

        /** 未来になる測定は飛ばす。まとめて登録して、見本を作る時間を延ばさない */
        private fun measure(category: String, by: String, items: List<String>, rows: List<List<Any?>>) {
            val (categoryId, itemIds) = masters.category(category)
            val inputs = rows.map { at(it.first().toString()) to it.drop(1) }.filter { (recordedAt) -> recordedAt <= AppClock.now() }.map { (recordedAt, values) ->
                mapOf("patientId" to id, "recordedAt" to recordedAt, "values" to items.zip(values).filter { it.second != null }.map { (item, value) -> mapOf("measurementItemId" to itemIds.getValue(item), "value" to "$value") })
            }
            if (inputs.isNotEmpty()) by(by).mutate("saveWardMeasurements", "measurementCategoryId" to categoryId, "rows" to inputs, select = "record { id }")
        }

        private fun order(doctor: String, operation: String, header: Map<String, Any?>, vararg input: Pair<String, Any?>): Long =
            by(doctor).mutate(operation, "header" to header + ("acceptsWarnings" to true), "input" to mapOf(*input), select = "order { id }")["order"].recordId
                .also { by("nurse1").mutate("acceptOrders", "ids" to listOf(it), select = "order { id }") }

        /** 部門が受け付けて、[at] に行ったと記録する */
        private fun perform(order: Long, by: String, at: OffsetDateTime) {
            by(by).mutate("receiveAtDepartment", "orderId" to order, select = "order { order { id } }")
            by(by).mutate("performAtDepartment", "orderId" to order, "performedAt" to minOf(at, AppClock.now()), select = "order { order { id } }")
        }

        private fun examineSamples(doctor: String, header: Map<String, Any?>, labs: ShowcaseLabs, at: OffsetDateTime) {
            val order = order(doctor, "orderLabTests", header, "items" to labs.values.keys.map { mapOf("labTestId" to masters.labTests.getValue(it), "isUrgent" to labs.urgent) })
            perform(order, "laboratory", at)
            val results = labs.values.map { (code, value) -> mapOf("labTestId" to masters.labTests.getValue(code), "value" to value, "comment" to labs.comments[code]) }
            by("laboratory").mutate("enterLabTestResults", "orderId" to order, "results" to results, select = "order { id }")
        }

        private fun prescribe(doctor: String, header: Map<String, Any?>, dispensing: String, type: String?, days: Int, medicines: List<List<String>>) {
            val rps = medicines.map { (name, dose) ->
                val items = "items" to listOf(mapOf("facilityMedicineId" to masters.medicine(name), "dose" to dose))
                if (masters.isExternal(name)) mapOf("dosageForm" to "外用", "usageNote" to masters.usage(name, dose), items)
                else mapOf("dosageForm" to "内用", "usageNote" to masters.usage(name, dose), "days" to days, items)
            }
            order(doctor, "orderPrescription", header, "dispensing" to dispensing, "prescriptionType" to type, "rps" to rps)
        }

        private fun admit(stay: ShowcaseStay) {
            val plan = mapOf(
                "admittedOn" to day(stay.day), "wardId" to masters.ward.getValue(stay.ward), "roomId" to masters.room, "bedPosition" to stay.bed, "departmentId" to masters.departments.getValue(stay.department),
                "doctorId" to masters.doctors.getValue(stay.doctor), "isEmergency" to stay.isEmergency, "admissionSource" to "自宅",
            )
            val stayId = clerk.mutate("planHospitalization", "patientId" to id, "input" to plan, select = "hospitalization { id }")["hospitalization"].recordId
            clerk.mutate("completeAdmission", "id" to stayId, "admittedAt" to at("${stay.day} ${stay.time}"), select = "hospitalization { id }")
            val header = mapOf("hospitalizationId" to stayId)
            registerDiseases(stay.doctor, patient.diseases, "入院", stay.day)
            for (record in patient.records) {
                val input = mapOf(
                    "clinicalDocumentTypeId" to masters.documentTypes.getValue(record.type), "content" to body(record.text, record.images), "performedAt" to at(record.at),
                    "format" to if (record.text.startsWith("S: ")) "SOAP" else "フリー",
                )
                by(record.by).mutate("addInpatientRecord", "hospitalizationId" to stayId, "input" to input, select = "__typename")
            }
            for (labs in patient.labs) examineSamples(stay.doctor, header + ("startDate" to day(labs.at!!.substringBefore(' ').toInt())), labs, at(labs.at))
            for (plan in patient.plans) {
                val planId = by(plan.by).mutate("registerNursingPlan", "patientId" to id, "input" to mapOf("nursingProblemId" to masters.problems.getValue(plan.problem), "startedAt" to at(plan.at)), select = "plan { id }")["plan"].recordId
                if (plan.end != null) by(plan.by).mutate("endNursingPlan", "id" to planId, "endedAt" to at(plan.end), "reason" to plan.reason, select = "plan { id }")
            }
            for (need in patient.nursingNeeds) assess(stayId, need)
            for (order in patient.orders) carryOut(order, header, stay)
            stay.plannedDischarge?.let { clerk.mutate("planDischarge", "hospitalizationId" to stayId, "plannedOn" to day(it), select = "hospitalization { id }") }
        }

        private fun assess(stayId: Long, need: ShowcaseNeed) {
            val (rollingOver, transfer, oralCare, eating, dressing) = need.values
            val assisted = mapOf("isTransferAssisted" to transfer, "isOralCareAssisted" to oralCare, "isEatingAssisted" to eating, "isDressingAssisted" to dressing).filterValues { it != "自立" }.mapValues { true }
            val input = mapOf<String, Any?>(
                "rollingOver" to rollingOver, "transfer" to transfer, "oralCare" to oralCare, "eating" to eating, "dressing" to dressing, "followsInstructions" to true, "hasDangerousBehavior" to false,
            ) + assisted
            by(need.by).mutate("assessNursingNeed", "hospitalizationId" to stayId, "date" to day(need.day), "input" to input, select = "__typename")
        }

        private fun carryOut(order: ShowcaseOrder, target: Map<String, Any?>, stay: ShowcaseStay) {
            val header = if (order.day == null) target else target + ("startDate" to day(order.day))
            val admittedAt = at("${stay.day} ${stay.time}")
            // 入院した日は、入院の後に行う
            fun timeOn(date: LocalDate, time: String) = maxOf(date.atTime(LocalTime.parse(time)).atZone(JST).toOffsetDateTime(), admittedAt.plusMinutes(MINUTES_TO_START))
            when (order.kind) {
                "食事" -> order(order.by, "orderMeal", target + ("startDate" to day(stay.day)), "startTiming" to firstMealAfter(LocalTime.parse(stay.time)), "stapleItemId" to masters.rice)
                "注射" -> {
                    val rp = mapOf("injectionTechnique" to "点滴", "timings" to order.times.map { mapOf("scheduledTime" to it) }, "items" to listOf(mapOf("facilityMedicineId" to masters.medicine(order.medicine!!), "dose" to order.dose)))
                    giveInjections(order(order.by, "orderInjection", header, "days" to order.days, "rps" to listOf(rp)), target.getValue("hospitalizationId"), day(stay.day), ::timeOn)
                }
                "処方" -> prescribe(order.by, header, "院内", order.type, order.days!!, order.medicines)
                "照射" -> {
                    val directions = order.directions?.let { arrayOf<Pair<String, Any?>>("directions" to it, "imageCount" to it.size) }.orEmpty()
                    val image = order(
                        order.by, "orderImaging", header, "imagingDeviceId" to masters.devices.getValue(order.device!!), "bodyPartOptionId" to masters.bodyParts.getValue(order.part!!), "laterality" to order.laterality, *directions,
                    )
                    perform(image, order.done!!, timeOn(day(order.day!!), "09:00"))
                }
                "生体検査" -> perform(order(order.by, "orderPhysiologicalTests", header, "items" to listOf(mapOf("procedureCode" to DemoMasters.CARDIOGRAM))), order.done!!, timeOn(day(order.day!!), "09:00"))
                "リハビリ" -> rehabilitate(order, header)
                else -> error("知らないオーダー：${order.kind}")
            }
        }

        /** 予定の時刻を過ぎた注射に、看護師の実施の記録を入れる */
        private fun giveInjections(order: Long, stayId: Any?, from: LocalDate, timeOn: (LocalDate, String) -> OffsetDateTime) {
            val nurse = by("nurse1")
            nurse.mutate("verifyPerformer", "password" to desk.password)
            val number = nurse.query("patient", "id" to id, select = "patient { patientNumber }")["patient"]["patientNumber"].asString()
            val tasks = nurse.query("scheduledTasks", "from" to from, "to" to today, "hospitalizationId" to stayId, select = "task { id scheduledDate scheduledTime } order { id }").filter { it["order"].recordId == order }.map { it["task"] }
            for (task in tasks) {
                val at = timeOn(LocalDate.parse(task["scheduledDate"].asString()), task["scheduledTime"].asString())
                if (at > AppClock.now()) continue
                nurse.mutate("administerManually", "taskId" to task.recordId, "input" to mapOf("patientNumber" to number, "rpNumber" to 1, "reason" to "読取機の故障（架空）", "performedAt" to at), select = "status")
            }
        }

        private fun rehabilitate(order: ShowcaseOrder, header: Map<String, Any?>) {
            val disease = by(order.by).query("patientDiseases", "patientId" to id, select = "disease { id } master { name }").first { it["master"]["name"].asString() == order.disease }["disease"].recordId
            val rehabilitation = order(
                order.by, "orderRehabilitation", header, "diseaseCategory" to order.category, "patientDiseaseId" to disease, "startReason" to order.reason, "startDateForLimit" to day(order.limitFrom!!),
                "hasPt" to true, "ptContent" to order.ptContent, "goal" to order.goal, "location" to "リハビリ室",
            )
            for (record in order.records) {
                val start = at(record.at)
                val input = mapOf("startedAt" to start, "endedAt" to start.plusMinutes(record.minutes), "content" to record.text, "units" to record.units, "procedureCode" to DemoMasters.EXERCISE_THERAPY)
                by("therapist").mutate("recordRehabilitation", "orderId" to rehabilitation, "input" to input, select = "record { id }")
            }
        }

        private fun visit(visit: ShowcaseVisit) {
            fun after(minutes: Long) = "${visit.day} ${LocalTime.parse(visit.time).plusMinutes(minutes).format(DateTimeFormatter.ofPattern("HH:mm"))}"
            val input = mapOf("visitPurposeId" to masters.purposes.getValue(visit.purpose), "doctorId" to masters.doctors.getValue(visit.doctor), "scheduledAt" to at(after(0)))
            val session = clerk.mutate("registerSession", "patientId" to id, "input" to input, select = "session { id }")["session"].recordId
            val header = mapOf("sessionId" to session)
            registerDiseases(visit.doctor, visit.diseases, "外来", visit.day)
            fun measureOnce(minutes: Long, category: String, items: List<String>, values: List<Any?>?) {
                if (values != null) measure(category, "nurse1", items, listOf(listOf<Any?>(after(minutes)) + values))
            }
            measureOnce(-10, "バイタルサイン", VITALS, visit.vitals)
            measureOnce(-10, "呼吸", BREATH, visit.breath)
            measureOnce(-10, "身体計測", BODY, visit.body)
            measureOnce(-10, "意識と痛み", PAIN, visit.pain)
            measureOnce(50, "バイタルサイン", VITALS, visit.after?.vitals)
            measureOnce(50, "呼吸", BREATH, visit.after?.breath)

            val doctor = by(visit.doctor)
            doctor.mutate("openOutpatientRecord", "sessionId" to session, select = "isEditable")
            doctor.mutate("saveOutpatientRecord", "sessionId" to session, "input" to mapOf("content" to body(visit.text, visit.images), "format" to "SOAP"), select = "id")
            visit.labs?.let { examineSamples(visit.doctor, header, it, at(after(15))) }
            if (visit.ecg) perform(order(visit.doctor, "orderPhysiologicalTests", header, "items" to listOf(mapOf("procedureCode" to DemoMasters.CARDIOGRAM))), "laboratory", at(after(20)))
            if (visit.treatment) order(visit.doctor, "requestAccounting", header, "items" to listOf(mapOf("procedureCode" to DemoMasters.TREATMENT)))
            if (visit.medicines.isNotEmpty()) prescribe(visit.doctor, header, "院外", null, visit.days!!, visit.medicines)
            doctor.mutate("finishConsultation", "sessionId" to session, select = "session { id }")
            if (visit.isPaid) pay(session, at(after(40)))
        }

        private fun pay(session: Long, paidAt: OffsetDateTime) {
            desk.drainQueue()
            val accounting = clerk.query("sessionAccounting", "sessionId" to session, select = "accounting { id }")["accounting"].recordId
            val invoice = clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to accounting, select = "sessionAccounting { invoice { amount invoice { id } } }")["sessionAccounting"]["invoice"]
            val input = mapOf("amount" to invoice["amount"].asString(), "paymentMethodId" to masters.cash, "paidAt" to paidAt)
            clerk.mutate("registerPayment", "invoiceId" to invoice["invoice"].recordId, "input" to input, select = "pastUnpaid")
        }
    }

    companion object {
        /** 入院してから、検査や点滴を始めるまでの分 */
        private const val MINUTES_TO_START = 20L

        /** 朝 7 時、昼 12 時、夕 18 時の食事のうち、入院の後の最初のもの */
        private fun firstMealAfter(time: LocalTime) = listOf("朝" to 7, "昼" to 12).firstOrNull { (_, hour) -> time < LocalTime.of(hour, 0) }?.first ?: "夕"

        private const val FOLDER = "/showcase"
        private const val WARD = "3 階一般病棟"
        private const val ROOM = "303"
        private val MIME_TYPES = mapOf("png" to "image/png", "jpg" to "image/jpeg", "pdf" to "application/pdf")
        private val VITALS = listOf("体温", "収縮期血圧", "拡張期血圧", "脈拍", "呼吸", "SpO2")
        private val BREATH = listOf("酸素の流量", "ピークフロー")
        private val BODY = listOf("身長", "体重", "BMI", "腹囲")
        private val PAIN = listOf("意識（JCS）", "痛みの強さ（0～10）", "痛む場所")

        /** この患者にかかわる職員 */
        val ACCOUNTS = listOf("admin", "clerk", "doctor1", "doctor2", "nurse1", "nurse2", "pharmacist", "laboratory", "radiology", "therapist", "dietitian")

        private fun open(path: String): InputStream = checkNotNull(DemoShowcase::class.java.getResourceAsStream("$FOLDER/$path")) { "見本のファイルがありません：$path" }
        fun image(name: String): InputStream = open("images/$name")
        fun scenario(): ShowcaseScenario = open("showcase.json").use { jacksonObjectMapper().readValue(it) }
    }
}

internal data class ShowcaseScenario(val tests: List<ShowcaseTest>, val categories: List<ShowcaseCategory>, val problems: List<List<String>>, val medicines: List<List<String>>, val patients: List<ShowcasePatient>)
internal data class ShowcaseTest(val category: String, val name: String, val code: String, val procedure: String, val unit: String, val decimalPlaces: Int?, val male: List<String?>, val female: List<String?>)
internal data class ShowcaseCategory(val name: String, val items: List<ShowcaseItem>)

/** [options] は、選択肢の名前と点数の組 */
internal data class ShowcaseItem(
    val name: String, val inputType: String, val unit: String? = null, val decimalPlaces: Int? = null, val aggregateMethod: String? = null, val range: List<String?>? = null, val options: List<JsonNode>? = null,
)

internal data class ShowcasePatient(
    val key: String, val name: String, val kana: String, val birthDate: String, val sex: String, val insurance: ShowcaseInsurance, val allergies: List<Map<String, String>> = emptyList(), val files: List<ShowcaseFile> = emptyList(),
    val stay: ShowcaseStay? = null, val diseases: List<ShowcaseDisease> = emptyList(), val records: List<ShowcaseRecord> = emptyList(), val labs: List<ShowcaseLabs> = emptyList(), val plans: List<ShowcasePlan> = emptyList(),
    val nursingNeeds: List<ShowcaseNeed> = emptyList(), val orders: List<ShowcaseOrder> = emptyList(), val visits: List<ShowcaseVisit> = emptyList(), val measures: List<ShowcaseMeasure> = emptyList(),
)

internal data class ShowcaseInsurance(val system: String, val burdenRate: Int, val relationship: String = "本人")
internal data class ShowcaseFile(val key: String, val file: String, val title: String, val folder: String? = null, val memo: String? = null)
internal data class ShowcaseStay(
    val day: Int, val time: String, val ward: String, val room: String, val bed: Int, val doctor: String, val department: String, val isEmergency: Boolean, val plannedDischarge: Int? = null,
)
internal data class ShowcaseDisease(val name: String, val main: Boolean = false, val day: Int? = null)
internal data class ShowcaseRecord(val at: String, val by: String, val type: String, val text: String, val images: List<String> = emptyList())
internal data class ShowcaseLabs(val at: String? = null, val urgent: Boolean = false, val values: Map<String, String>, val comments: Map<String, String> = emptyMap())
internal data class ShowcasePlan(val problem: String, val by: String, val at: String, val end: String? = null, val reason: String? = null)
internal data class ShowcaseNeed(val day: Int, val by: String, val values: List<String>)
internal data class ShowcaseMeasure(val category: String, val by: String, val items: List<String>, val rows: List<JsonNode>)
internal data class ShowcaseExercise(val at: String, val minutes: Long, val units: Int, val text: String)
internal data class ShowcaseOrder(
    val kind: String, val by: String, val day: Int? = null, val days: Int? = null, val medicine: String? = null, val dose: String? = null, val times: List<String> = emptyList(), val type: String? = null,
    val medicines: List<List<String>> = emptyList(), val device: String? = null, val part: String? = null, val directions: List<String>? = null, val laterality: String? = null, val procedure: String? = null, val done: String? = null,
    val category: String? = null, val disease: String? = null, val reason: String? = null, val limitFrom: Int? = null, val ptContent: String? = null, val goal: String? = null, val records: List<ShowcaseExercise> = emptyList(),
)
internal data class ShowcaseVisit(
    val day: Int, val time: String, val doctor: String, val purpose: String, val text: String, val days: Int? = null, val images: List<String> = emptyList(), val diseases: List<ShowcaseDisease> = emptyList(),
    val vitals: List<Any?>? = null, val breath: List<Any?>? = null, val body: List<Any?>? = null, val pain: List<Any?>? = null, val after: ShowcaseAfter? = null, val labs: ShowcaseLabs? = null,
    val medicines: List<List<String>> = emptyList(), val isPaid: Boolean = false, val ecg: Boolean = false, val treatment: Boolean = false,
)
internal data class ShowcaseAfter(val time: String, val vitals: List<Any?>? = null, val breath: List<Any?>? = null)
