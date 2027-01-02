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

/**
 * 見本の点数表（告示と通知から作ったもの）で、外来の会計をする場面。患者は架空。[beds] が 20 以上なら病院、少なければ診療所。
 * [standards] は、届け出た施設基準の略称
 */
class ScoreScene(private val test: KuraseconTest, beds: Int = 40, vararg standards: String = arrayOf("外医ＤＸ１", "外在ベⅠ"), includesPrices: Boolean = false) : VisitScene(test) {
    init {
        val token = test.guest.mutate("login", "email" to clerk.email, "password" to clerk.password, "otp" to SimulatedIdentityProvider.currentOtp(clerk.otpSecret), select = "accessToken").text("accessToken")
        // 点数表はすべての医療機関に共通なので、二つ目の医療機関では入れない
        if (clerk.query("scoreTableRevisions", select = "id").isEmpty) DemoMasters.register(DemoApi(Transport(TestApp::sendWith), token, clinic.id), includesPrices)
        if (beds > 0) clinic.room(clinic.ward(), "101", "bedCount" to beds)
        for ((i, notation) in standards.withIndex()) {
            val input = mapOf("name" to "架空の届出$i", "notation" to notation, "acceptanceNumber" to "架空 第 $i 号", "acceptedOn" to "2026-06-01", "validFrom" to "2026-06-01")
            clerk.mutate("registerAcceptedStandard", "input" to input, select = "id")
        }
    }

    override val medicines = listOf("101", "102", "103", "122", "123", "124", "127", "128", "129", "130").map { clinic.medicine(it) }

    /** 協会けんぽに入っている、架空の患者 */
    fun patient(birthDate: String = "1980-04-01"): Long = clinic.patient(birthDate = birthDate).also { clinic.insurance(it) }

    /** 区分番号と注の番号（「D005/9」など）で選んだ項目を、医師が依頼する */
    fun perform(session: Long, vararg keys: String) = request(session, *keys.map { mapOf("procedureCode" to DemoScore.code(it)) }.toTypedArray())

    /** [date] に受診し、[block] のオーダーを出して、診察を終えた後の会計 */
    fun consult(patient: Long, date: String, time: String = "10:00", record: String = "架空の診療録", purpose: String = "内科", block: (Long) -> Unit = {}): JsonNode {
        test.at("${date}T$time")
        val session = visit(patient, "${date}T$time:00+09:00", purpose)
        block(session)
        finish(session, record)
        return accounting(session)
    }

    /** 会計の担当者が、手で項目を足す */
    fun JsonNode.add(vararg keys: String) = act("addCalculationItems", "calculationUnitId" to this["units"].rows.first()["unit"].recordId, "items" to keys.map { mapOf("procedureCode" to DemoScore.code(it)) })

    /** 一般撮影を依頼し、放射線科で [images] 枚を撮る */
    fun xray(session: Long, part: String, images: Int, vararg more: Pair<String, Any?>) = clinic.perform(
        doctor.mutate("orderImaging", "header" to mapOf("sessionId" to session), "input" to clinic.imagingInput(part, "架空の一般撮影装置", "imageCount" to images, *more), select = "order { id }")["order"].recordId,
    )

    /** CT を依頼し、放射線科で撮る。装置は「イからニまで以外」のもの */
    fun ct(session: Long, vararg more: Pair<String, Any?>) = clinic.perform(
        doctor.mutate("orderImaging", "header" to mapOf("sessionId" to session), "input" to clinic.imagingInput(more = more), select = "order { id }")["order"].recordId,
    )

    /** [technique] の注射を依頼して、看護師が実施する */
    fun give(patient: Long, session: Long, technique: String, dose: Int, date: String, unit: String = "mL", medicineId: Long? = null) {
        val medicine = medicineId ?: injectables.getOrPut(unit) { clinic.medicine(if (unit == "mL") "105" else "121", form = "注射", unit = unit) }
        val rp = mapOf("injectionTechnique" to technique, "timings" to listOf(mapOf("scheduledTime" to "10:30")), "items" to listOf(mapOf("facilityMedicineId" to medicine, "dose" to "$dose")))
        val order = doctor.mutate("orderInjection", "header" to mapOf("sessionId" to session, "acceptsWarnings" to true), "input" to mapOf("days" to 1, "rps" to listOf(rp)), select = "order { id }")["order"].recordId
        clerk.mutate("acceptOrders", "ids" to listOf(order), select = "order { id }")
        tasks(order, date).forEach { administer(it, doctor.query("patient", "id" to patient, select = "patient { patientNumber }")["patient"].text("patientNumber")!!) }
    }

    private val injectables = mutableMapOf<String, Long>()

    /** 点数に入る項目の名前 */
    fun JsonNode.charged() = items().filter { it.text("isExcluded") == "false" }.map { it.text("name")!! }.toSet()

    /** 点数に入らない項目の名前と、その理由 */
    fun JsonNode.bundled() = items().filter { it.text("isExcluded") == "true" }.associate { it.text("name")!! to it["item"].text("bundledBy") }

    /** [name] の項目がある算定単位の点数 */
    fun JsonNode.pointsOf(name: String) = unit(name)["unit"].text("points")!!.toInt()

    fun JsonNode.total() = text("totalPoints")!!.toInt()
}
