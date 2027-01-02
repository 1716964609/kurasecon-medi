package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.TestApp
import com.sunlightjetrans.kurasecon.medi.demo.DemoApi
import com.sunlightjetrans.kurasecon.medi.demo.DemoMasters
import com.sunlightjetrans.kurasecon.medi.demo.DemoScore
import com.sunlightjetrans.kurasecon.medi.demo.Transport
import com.sunlightjetrans.kurasecon.medi.karte.SimulatedIdentityProvider
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import tools.jackson.databind.JsonNode

/** 見本の点数表（告示と通知から作ったもの）で、入院の費用を求める場面。患者と届出の番号は架空 */
class WardScene(private val test: KuraseconTest, includesPrices: Boolean = false, raisesWages: Boolean = true) {
    val clinic = test.clinic()
    val clerk = clinic.admin
    val doctor = clinic.doctor()
    private val nurse by lazy { clinic.staff(occupation = "看護師") }
    private var number = 0
    private val births = mutableMapOf<Long, Long>()

    init {
        test.at("2026-12-28T10:00")
        val token = test.guest.mutate("login", "email" to clerk.email, "password" to clerk.password, "otp" to SimulatedIdentityProvider.currentOtp(clerk.otpSecret), select = "accessToken").text("accessToken")
        // 点数表はすべての医療機関に共通なので、二つ目の医療機関では入れない
        if (clerk.query("scoreTableRevisions", select = "id").isEmpty) DemoMasters.register(DemoApi(Transport(TestApp::sendWith), token, clinic.id), includesPrices)
        // 届け出ていないと、入院料から賃上げの減算を引く（第2部 通則11）
        if (raisesWages) standard("継続的に賃上げに係る取組を実施している保険医療機関の基準", "入減免")
    }

    /** [standard] の入院料を届け出た病棟 */
    fun ward(name: String, type: String, standard: String? = null, beds: Int = 90, vararg room: Pair<String, Any?>): Long = clinic.ward(name, type).also {
        clinic.room(it, "$name 1", "bedCount" to beds, *room)
        if (standard != null) standard(standard, null, it)
    }

    fun standard(name: String, notation: String?, ward: Long? = null, covered: List<String> = emptyList()) = clerk.mutate(
        "registerAcceptedStandard",
        "input" to mapOf("coveredNotations" to covered, "name" to name, "notation" to notation, "wardId" to ward, "acceptanceNumber" to "架空 第 ${++number} 号", "acceptedOn" to "2026-06-01", "validFrom" to "2026-06-01"), select = "id",
    )

    private fun roomOf(ward: Long) = clerk.query("hospitalSettings", select = "wards { ward { id } rooms { id } }")["wards"].rows.single { it["ward"].recordId == ward }["rooms"].rows.first().recordId

    fun admit(ward: Long, on: String = "2026-06-10", birthDate: String = "1980-01-01", vararg more: Pair<String, Any?>): Long {
        val patient = clinic.patient("W${++number}", birthDate = birthDate).also { clinic.insurance(it) }
        return clinic.admit(patient, doctor, on, "wardId" to ward, "roomId" to roomOf(ward), *more).also { births[it] = patient }
    }

    fun patientOf(stay: Long) = births.getValue(stay)

    fun move(stay: Long, to: Long, at: String) {
        val plan = clerk.mutate("planTransfer", "hospitalizationId" to stay, "input" to mapOf("movedAt" to at, "wardId" to to, "roomId" to roomOf(to)), select = "id").recordId
        clerk.mutate("completeTransfer", "id" to plan, select = "hospitalization { id }")
    }

    private val evaluation by lazy { clerk.query("measurementCategories", select = "category { id name } items { item { id name } }").rows.first { it["category"].text("name") == "ADL と医療区分" } }

    fun evaluate(stay: Long, vararg grades: Pair<String, Int>, on: String = "2026-06-10") {
        val items = evaluation["items"].rows.associate { it["item"].text("name")!! to it["item"].recordId }
        val values = grades.map { (name, grade) -> mapOf("measurementItemId" to items.getValue(name), "value" to "$grade") }
        nurse.mutate("saveMeasurement", "patientId" to patientOf(stay), "input" to mapOf("measurementCategoryId" to evaluation["category"].recordId, "values" to values, "recordedAt" to "${on}T10:00:00+09:00"), select = "recordedBy")
    }

    private fun header(stay: Long, on: String) = mapOf("hospitalizationId" to stay, "startDate" to on, "acceptsWarnings" to true, "doctorId" to doctor.staffId)

    fun request(stay: Long, on: String, vararg keys: String) =
        doctor.mutate("requestAccounting", "header" to header(stay, on), "input" to mapOf("items" to keys.map { mapOf("procedureCode" to DemoScore.code(it)) }), select = "order { id }")

    fun prescribe(stay: Long, on: String, medicine: Long, type: String = "定期", days: Int = 3, dose: String = "3") = doctor.mutate(
        "orderPrescription", "header" to header(stay, on),
        "input" to mapOf("dispensing" to "院内", "prescriptionType" to type, "rps" to listOf(mapOf("dosageForm" to "内用", "days" to days, "usageNote" to "毎食後", "items" to listOf(mapOf("facilityMedicineId" to medicine, "dose" to dose))))),
        select = "order { id }",
    )["order"].recordId.also { clerk.mutate("acceptOrders", "ids" to listOf(it), select = "order { id }") }

    /** 一日の、費用と問題 */
    class Day(val fees: Set<String>, val excluded: Map<String, String?>, val messages: List<String>, val points: Map<String, Int>)

    /** その日の費用を取り込み直して、入院の診療識別の項目、点数に入らない項目、問題を返す */
    fun day(stay: Long, on: String): Day {
        test.drainQueue()
        clerk.mutate("importInpatientCosts", "hospitalizationId" to stay, "from" to on, "to" to on, select = "id")
        val id = clerk.query("costCalendars", "hospitalizationId" to stay, select = "id yearMonth").rows.first { it.text("yearMonth") == on.take(7) }.recordId
        val view = clerk.query("costCalendar", "id" to id, select = "rows { unit { points categoryCode } items { name isExcluded item { bundledBy medicalProcedureMasterId } } days { date } } problems { message serviceDate }")
        val rows = view["rows"].rows.filter { row -> row["days"].rows.any { it.text("date") == on } }
        val items = rows.flatMap { it["items"].rows }
        return Day(
            rows.filter { it["unit"].text("categoryCode")!!.startsWith("9") }.flatMap { it["items"].rows }.filter { !it["isExcluded"].asBoolean() }.map { it.text("name")!! }.toSet(),
            items.filter { it["isExcluded"].asBoolean() }.associate { it.text("name")!! to it["item"].text("bundledBy") },
            view["problems"].rows.filter { it.text("serviceDate") == on }.map { it.text("message")!! },
            rows.flatMap { row -> row["items"].rows.map { it.text("name")!! to row["unit"]["points"].asInt() } }.toMap(),
        )
    }

    fun calendar(stay: Long, month: String, select: String): JsonNode =
        clerk.query("costCalendar", "id" to clerk.query("costCalendars", "hospitalizationId" to stay, select = "id yearMonth").rows.first { it.text("yearMonth") == month }.recordId, select = select)

    /** 点数表の項目の名前 */
    fun name(key: String): String = DemoScore.code(key).let { code -> names.getValue(code) }

    private val names by lazy { DemoScore.procedures.associate { it.getValue("code") as String to it.getValue("name") as String } }
}
