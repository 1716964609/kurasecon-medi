package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.disease
import com.sunlightjetrans.kurasecon.medi.Masters.medicine
import com.sunlightjetrans.kurasecon.medi.Masters.procedure
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import tools.jackson.databind.JsonNode

const val CALENDAR = "calendar { id yearMonth isLocked } rows { unit { id points times claimType categoryCode isAutoCalculated } insuranceName departmentName items { name isExcluded item { id quantity bundledBy origin unitPrice } } " +
    "days { date count } totalPoints orderId } conflicts { conflict { id reason } serviceDate orderKind } problems { id severity message serviceDate isDismissed } missingDates totalPoints mealAmount privateAmount patientAmount burdenProblems charges { insuranceName points burdenRate isLimited insuranceAmount mealAmount privateAmount limitAmount subsidies { name burden } }"

const val INPATIENT_INVOICE = "invoice { amount balance invoice { id status issuedOn totalPoints insuranceAmount mealAmount privateAmount overriddenAmount } } burdens { totalPoints insuranceBurden mealBurden privateBurden }"

/** [hasOrderCosts] なら、照射、輸血、リハビリの対応も登録する。架空の点数表とルールを持つ病院の入院。点数と薬価は、すべて架空の値。食事の金額だけは C-035 の値 */
class InpatientScene(private val test: KuraseconTest, hasOrderCosts: Boolean = false, extraRules: (Long) -> List<Map<String, Any?>> = { emptyList() }, prepare: (User, Long) -> Unit = { _, _ -> }) {
    val clinic: Clinic = test.clinic()
    val clerk: User = clinic.admin
    val doctor: User = clinic.doctor()
    val nurse: User by lazy { clinic.staff(occupation = "看護師") }

    init {
        val revision = Masters.register(
            clerk, "2026-01-01",
            "procedures" to listOf(
                procedure("10", "架空の一般入院基本料", 1000, "900") + ("sectionCode" to "A100"), procedure("11", "架空の特定入院基本料", 600, "900"), procedure("12", "架空の地域包括ケア入院料", 2000, "920"),
                procedure("13", "架空の療養入院基本料１", 1500, "900"), procedure("14", "架空の療養入院基本料２", 800, "900"), procedure("15", "架空の入院料加算", 30, "900"),
                procedure("6", "架空の処置", 70, "400"), procedure("7", "架空の検査", 55, "600"), procedure("16", "架空のリハビリテーション料", 200, "800"),
                procedure("17", "架空の計画書管理料", 130, "130"), procedure("18", "架空の輸血料", 500, "500"),
            ) + if (hasOrderCosts) OrderCostMasters.procedures else emptyList(),
            "medicines" to listOf(medicine("1", price = "16.50"), medicine("9", price = "16.50", form = "注射")),
            "diseases" to listOf(disease("1", "架空の骨折")),
            "comments" to if (hasOrderCosts) OrderCostMasters.comments else null,
        )
        fun rule(code: String, type: String, vararg more: Pair<String, Any?>) = OutpatientScene.rule(revision, code, type, *more)
        val rules = listOf(
            rule("10", "加算", "requirement" to "入外=入院\n病棟の種別=一般\n90 日ルール=対象外"), rule("11", "加算", "requirement" to "入外=入院\n病棟の種別=一般\n90 日ルール=対象"),
            rule("12", "加算", "requirement" to "病棟の種別=地域包括ケア"), rule("13", "加算", "requirement" to "病棟の種別=療養\n医療区分=3\nADL 区分=2|3"), rule("14", "加算", "requirement" to "病棟の種別=療養\n医療区分=1"),
            rule("15", "加算", "requirement" to "施設基準=架空加算", "relatedProcedureCode" to "10"), rule("17", "加算", "requirement" to "入外=入院\n記録=架空の計画書"), rule("17", "算定回数", "unit" to "月", "maxCount" to 1),
            rule("18", "加算", "requirement" to "入外=入院\n実施=輸血"), rule("7", "包括", "relatedProcedureCode" to "12"),
        ) + extraRules(revision)
        rules.forEach { clerk.mutate("registerCalculationRule", "input" to it, select = "id") }
        if (hasOrderCosts) OrderCostMasters.register(clerk, revision)
        prepare(clerk, revision)
        Masters.confirm(clerk, revision, "6", 70)
    }

    val ward: Long by lazy { clinic.ward("架空の一般病棟") }

    fun fees() = clerk.mutate(
        "updateMealFees", "effectiveFrom" to "2026-06-01",
        "rows" to listOf("食事（Ⅰ）" to 730, "食事（Ⅰ）流動食のみ" to 665, "食事（Ⅱ）" to 596, "特別食" to 76, "食堂" to 50, "生活療養（Ⅰ）" to 684, "温度・照明・給水" to 398).map { (kind, amount) -> mapOf("kind" to kind, "amount" to "$amount") } +
            // 標準負担額は、架空の値
            listOf(Triple("食事（Ⅰ）", "一般", 400), Triple("食事（Ⅱ）", "一般", 400), Triple("食事（Ⅱ）", "区分オ", 200), Triple("食事（Ⅱ）", "区分オ（長期入院該当）", 150), Triple("食事（Ⅱ）", "区分ウ", 400))
                .map { (kind, category, amount) -> mapOf("kind" to kind, "incomeCategory" to category, "amount" to "$amount") },
        select = "id",
    )

    fun standard(notation: String, ward: Long? = null) = clerk.mutate(
        "registerAcceptedStandard",
        "input" to mapOf("name" to "架空の届出 $notation", "notation" to notation, "wardId" to ward, "acceptanceNumber" to "架空$notation", "acceptedOn" to "2026-03-20", "validFrom" to "2026-04-01"), select = "id",
    )

    fun admit(patient: Long, on: String = "2026-06-15", ward: Long = this.ward, room: Long = clinic.room(ward), vararg more: Pair<String, Any?>): Long =
        clinic.admit(patient, doctor, on, "wardId" to ward, "roomId" to room, *more).also { test.drainQueue() }

    fun move(stay: Long, to: Long, at: String) {
        val plan = clerk.mutate("planTransfer", "hospitalizationId" to stay, "input" to mapOf("movedAt" to at, "wardId" to to, "roomId" to clinic.room(to)), select = "id").recordId
        clerk.mutate("completeTransfer", "id" to plan, select = "hospitalization { id }")
    }

    fun header(stay: Long, vararg more: Pair<String, Any?>) = mapOf("hospitalizationId" to stay, "acceptsWarnings" to true) + more
    private fun order(operation: String, stay: Long, input: Map<String, Any?>, more: Map<String, Any?>, user: User = doctor) =
        user.mutate(operation, "header" to header(stay, "doctorId" to doctor.staffId) + more, "input" to input, select = "order { id }")["order"].recordId

    fun accept(order: Long) = order.also { clerk.mutate("acceptOrders", "ids" to listOf(it), select = "order { id }") }

    fun treat(stay: Long, vararg codes: String, on: String? = null, user: User = doctor) = order("requestAccounting", stay, mapOf("items" to codes.map { mapOf("procedureCode" to it) }), mapOf("startDate" to on), user)
    fun test(stay: Long, on: String? = null) = accept(order("orderPhysiologicalTests", stay, mapOf("items" to listOf(mapOf("procedureCode" to "7"))), mapOf("startDate" to on)))

    private val tablet by lazy { clinic.medicine("1") }
    fun prescribe(stay: Long, days: Int = 7, on: String? = null) = order(
        "orderPrescription", stay,
        mapOf("dispensing" to "院内", "prescriptionType" to "定期", "rps" to listOf(mapOf("dosageForm" to "内用", "days" to days, "usageNote" to "毎食後", "items" to listOf(mapOf("facilityMedicineId" to tablet, "dose" to "3"))))),
        mapOf("startDate" to on),
    )

    fun meal(stay: Long, vararg more: Pair<String, Any?>, on: String? = null) = order("orderMeal", stay, clinic.mealInput(*more), mapOf("startDate" to on))

    private val injectable by lazy { clinic.medicine("9", "架空の注射薬", form = "注射", unit = "mL") }
    fun inject(stay: Long, vararg times: String, days: Int = 1) = clinic.inject(doctor, stay, injectable, *times, days = days)
    fun administer(order: Long, patientNumber: String = "P1", date: String = "2026-06-15"): Long {
        nurse.mutate("verifyPerformer", "password" to KuraseconTest.PASSWORD)
        val task = nurse.query("scheduledTasks", "from" to date, select = "task { id scheduledDate status } order { id }").rows.first { it["order"].recordId == order && it["task"].text("scheduledDate") == date && it["task"].text("status") != "実施済" }["task"].recordId
        nurse.mutate("administerManually", "taskId" to task, "input" to mapOf("patientNumber" to patientNumber, "rpNumber" to 1, "reason" to "架空の読取機の故障"), select = "status")
        return task
    }

    fun evaluate(patient: Long, medical: Int, adl: Int, at: String? = null) {
        val category = clerk.query("measurementCategories", select = "category { id name } items { item { id name } }").rows.first { it["category"].text("name") == "ADL と医療区分" }
        val values = category["items"].rows.map { mapOf("measurementItemId" to it["item"].recordId, "value" to if (it["item"].text("name") == "医療区分") "$medical" else "$adl") }
        nurse.mutate("saveMeasurement", "patientId" to patient, "input" to mapOf("measurementCategoryId" to category["category"].recordId, "values" to values, "recordedAt" to at), select = "recordedBy")
    }

    private val service by lazy {
        clerk.mutate(
            "registerNonInsuredService", "input" to mapOf("name" to "架空の差額ベッド", "priceWithTax" to "5500", "taxRate" to 10, "needsConsent" to true, "isPosted" to true, "selectiveKind" to "選定療養"), select = "id",
        ).recordId
    }

    /** 差額のある個室と、患者の同意 */
    fun privateRoom(charge: String = "5000", ward: Long = this.ward) = clinic.room(ward, "個室", "bedCount" to 1, "areaPerBed" to "12.5", "roomCharge" to charge)
    fun consent(patient: Long, stay: Long, room: Long) {
        val input = mapOf("patientId" to patient, "hospitalizationId" to stay, "charges" to listOf(mapOf("nonInsuredServiceId" to service, "roomId" to room)))
        val ids = clerk.mutate("explainUninsuredCharges", "input" to input, select = "consent { id }").rows.map { it["consent"].recordId }
        val key = clerk.upload("架空の同意書".toByteArray(), "application/pdf").second.text("key")!!
        val file = clerk.mutate("savePatientFile", "patientId" to patient, "storageKey" to key, "input" to mapOf("title" to "架空の同意書"), select = "id").recordId
        clerk.mutate("recordUninsuredConsent", "ids" to ids, "patientFileId" to file, select = "state")
    }

    /** その日の 3 時になり、前の日の費用を取り込む */
    fun night(morning: String) {
        test.at("${morning}T03:00")
        test.runSchedules()
    }

    fun calendarId(stay: Long, month: String = "2026-06", user: User = clerk): Long = user.query("costCalendars", "hospitalizationId" to stay, select = "id yearMonth").rows.first { it.text("yearMonth") == month }.recordId
    fun calendar(stay: Long, month: String = "2026-06"): JsonNode = clerk.query("costCalendar", "id" to calendarId(stay, month), select = CALENDAR)
    fun import(stay: Long, from: String? = null, to: String? = null): JsonNode = clerk.mutate("importInpatientCosts", "hospitalizationId" to stay, "from" to from, "to" to to, select = "id")

    fun discharge(stay: Long) {
        clerk.mutate("completeDischarge", "hospitalizationId" to stay, "dischargeDestination" to "家庭", select = "hospitalization { id }")
        test.drainQueue()
    }

    fun add(stay: Long, code: String, on: String, quantity: Int = 1) =
        clerk.mutate("addCalendarUnit", "calendarId" to calendarId(stay, on.take(7)), "dates" to listOf(on), "input" to mapOf("items" to listOf(mapOf("procedureCode" to code, "quantity" to "$quantity"))), select = "totalPoints")

    /** 3 割負担の患者が、[on] に入院し、その日に退院して、費用を取り込んだ */
    fun finished(on: String = "2026-06-15", patient: Long = clinic.patient().also { clinic.insurance(it) }, insurance: String? = null): Long {
        test.at("${on}T10:00")
        return admit(patient, on).also {
            if (insurance != null) insure(it, patient, insurance, on)
            discharge(it)
            import(it, on, on)
        }
    }

    fun create(stay: Long, month: String = "2026-06", vararg more: Pair<String, Any?>): JsonNode = clerk.mutate("createInpatientInvoice", "costCalendarId" to calendarId(stay, month), *more, select = INPATIENT_INVOICE)
    fun confirm(vararg invoices: Long) = clerk.mutate("confirmInpatientInvoices", "invoiceIds" to invoices.toList(), select = INPATIENT_INVOICE)
    fun print(vararg invoices: Long) = clerk.mutate(
        "printInpatientInvoices", "invoiceIds" to invoices.toList(),
        select = "documents { patientName yearMonth from to departmentName issuedOn sections { section points } totalPoints insuranceAmount mealAmount privateLines { name amount } totalAmount } skippedInvoiceIds",
    )
    fun billings(month: String = "2026-06", vararg states: String) =
        clerk.query("inpatientBillings", "yearMonth" to month, "states" to states.toList().ifEmpty { null }, select = "state patient { patientNumber } hospitalization { id } redProblems invoice { amount }").rows
    fun stateOf(stay: Long, month: String = "2026-06") = billings(month).single { it["hospitalization"].recordId == stay }.text("state")
    fun JsonNode.invoiceId() = this["invoice"]["invoice"].recordId
    fun JsonNode.amount() = this["invoice"].yen("amount")

    /** 保存した後は「300.00」のように出るので、整数の形にそろえる。円未満があれば、そのまま残る */
    fun JsonNode.yen(name: String): String = text(name)!!.toBigDecimal().stripTrailingZeros().toPlainString()

    fun insure(stay: Long, patient: Long, name: String, on: String = "2026-06-15") =
        clerk.mutate("setHospitalizationInsurance", "hospitalizationId" to stay, "insuranceCombinationId" to clinic.combination(patient, name, on), "startDate" to on, select = "hospitalization { id }")

    fun ceiling(patient: Long, category: String = "区分ウ", vararg more: Pair<String, Any?>) =
        clerk.mutate("saveCeilingAmount", "patientId" to patient, "input" to mapOf("incomeCategory" to category, "validFrom" to "2026-04-01") + more, select = "id")

    fun limits(from: String, base: Int, cost: Int?, multiple: Int?) = clerk.mutate(
        "updateCopaymentLimits", "effectiveFrom" to from,
        "rows" to listOf(mapOf("ageGroup" to "70歳未満", "incomeCategory" to "区分ウ", "baseAmount" to "$base", "baseMedicalCost" to cost?.toString(), "multipleAmount" to multiple?.toString())), select = "id",
    )

    /** 架空の公費を、患者に登録する。会計で使う保険組合せの名前を返す */
    fun subsidy(patient: Long, name: String, meal: String, vararg rules: Map<String, Any?>): String {
        val rounding = mapOf("counterRounding" to "10円未満四捨五入", "claimRounding" to "1円未満四捨五入")
        val program = mapOf(
            "name" to name, "issuer" to "架空", "appliesToOutpatient" to true, "appliesToInpatient" to true, "mealSubsidy" to meal, "validFrom" to "2026-04-01", "burdenRules" to rules.map { it + rounding },
        )
        val id = clerk.mutate("registerPublicSubsidy", "input" to program, select = "subsidy { id }")["subsidy"].recordId
        clerk.mutate("registerPatientSubsidy", "patientId" to patient, "input" to mapOf("publicSubsidyId" to id, "payerNumber" to "99999997", "validFrom" to "2026-04-01"), select = "patientSubsidy { id }")
        return "協会 + $name"
    }

    fun JsonNode.unitId(name: String) = row(name)["unit"].recordId
    fun JsonNode.itemId(name: String) = row(name)["items"].rows.first { it.text("name") == name }["item"].recordId
    fun JsonNode.names(date: String? = null) = this["rows"].rows.filter { row -> date == null || row["days"].rows.any { it.text("date") == date } }.flatMap { it["items"].rows }.map { it.text("name")!! }
    fun JsonNode.row(name: String) = this["rows"].rows.first { row -> row["items"].rows.any { it.text("name") == name } }
    fun JsonNode.days(name: String) = this["rows"].rows.filter { row -> row["items"].rows.any { it.text("name") == name } }.flatMap { it["days"].rows }.associate { it.text("date")!!.takeLast(2) to it["count"].asInt() }.toSortedMap().toMap()
    fun JsonNode.messages(date: String? = null) = this["problems"].rows.filter { date == null || it.text("serviceDate") == date }.map { it.text("message")!! }
}
