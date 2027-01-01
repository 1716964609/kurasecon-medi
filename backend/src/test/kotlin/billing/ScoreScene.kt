package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.TestApp
import com.sunlightjetrans.kurasecon.medi.demo.DemoApi
import com.sunlightjetrans.kurasecon.medi.demo.DemoMasters
import com.sunlightjetrans.kurasecon.medi.demo.DemoScore
import com.sunlightjetrans.kurasecon.medi.demo.Transport
import com.sunlightjetrans.kurasecon.medi.karte.SimulatedIdentityProvider
import com.sunlightjetrans.kurasecon.medi.text
import tools.jackson.databind.JsonNode

/**
 * 見本の点数表（告示と通知から作ったもの）で、外来の会計をする場面。患者は架空。[beds] が 20 以上なら病院、少なければ診療所。
 * [standards] は、届け出た施設基準の略称
 */
class ScoreScene(private val test: KuraseconTest, beds: Int = 40, vararg standards: String = arrayOf("外医ＤＸ１", "外在ベⅠ")) : VisitScene(test) {
    init {
        val token = test.guest.mutate("login", "email" to clerk.email, "password" to clerk.password, "otp" to SimulatedIdentityProvider.currentOtp(clerk.otpSecret), select = "accessToken").text("accessToken")
        // 点数表はすべての医療機関に共通なので、二つ目の医療機関では入れない
        if (clerk.query("scoreTableRevisions", select = "id").isEmpty) DemoMasters.register(DemoApi(Transport(TestApp::send), token, clinic.id))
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

    /** 点数に入る項目の名前 */
    fun JsonNode.charged() = items().filter { it.text("isExcluded") == "false" }.map { it.text("name")!! }.toSet()

    /** 点数に入らない項目の名前と、その理由 */
    fun JsonNode.bundled() = items().filter { it.text("isExcluded") == "true" }.associate { it.text("name")!! to it["item"].text("bundledBy") }

    /** [name] の項目がある算定単位の点数 */
    fun JsonNode.pointsOf(name: String) = unit(name)["unit"].text("points")!!.toInt()

    fun JsonNode.total() = text("totalPoints")!!.toInt()
}
