package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import tools.jackson.databind.JsonNode

/** 患者の番号、氏名の空白、受付での検索。患者は、すべて架空 */
class Uc014PatientCandidatesTest : KuraseconTest() {
    private fun Clinic.register(number: String, name: String = "架空 太郎", vararg more: Pair<String, Any?>): JsonNode = admin.mutate(
        "registerPatient", "input" to mapOf("patientNumber" to number, "name" to name, "kana" to "カクウ  タロウ", "birthDate" to "1980-04-01", "sex" to "男") + more, select = "patient { id name kana formerName }",
    )["patient"]

    private fun Clinic.nextNumber() = admin.query("nextPatientNumber").asString()
    private fun Clinic.candidates(search: String? = null, limit: Int? = null): JsonNode =
        admin.query("patientCandidates", "search" to search, "limit" to limit, select = "rows { patient { patient { id patientNumber } } lastVisitedOn todayVisitPurposes isInHospital } total")
    private fun JsonNode.ids() = this["rows"].rows.map { it["patient"]["patient"].recordId }

    @Test
    fun `BR-489 次の患者番号は、数字だけの番号のうち、いちばん大きいものの次で、桁数を合わせ、空いた番号は使わない`() {
        val clinic = clinic()
        assertEquals("00001", clinic.nextNumber())
        for ((number, next) in listOf("00018" to "00019", "P900" to "00019", "7" to "00019", "00099" to "00100", "99999" to "100000")) {
            clinic.register(number)
            assertEquals(next, clinic.nextNumber(), number)
        }
        assertEquals("00001", clinic("別の架空病院").nextNumber())
    }

    @Test
    fun `BR-490 氏名、読み、旧姓、ほかの表記の空白は、漢字か仮名があれば全角、ローマ字だけなら半角の 1 個にそろえる`() {
        val clinic = clinic()
        val saved = clinic.register("1", "　架空  太郎 ", "formerName" to "旧姓 \u3000太郎")
        assertEquals(listOf("架空　太郎", "カクウ　タロウ", "旧姓　太郎"), listOf("name", "kana", "formerName").map { saved.text(it) })
        assertEquals("Kakuu Taro", clinic.register("2", "Kakuu　 Taro").text("name"))
        val names = clinic.admin.addName(saved.recordId, "Kakuu　Taro")["names"]
        assertEquals(listOf<String?>("Kakuu Taro"), names.texts("name"))
        assertEquals("架空　𠮷野", clinic.register("3", "架空 𠮷野").text("name"))
        assertEquals(clinic.admin.mutate("inviteStaff", "input" to mapOf("name" to "架空 医師", "email" to "name@example.com", "role" to "職員"), select = "name").text("name"), "架空 医師", "職員の氏名は変えない")
    }

    @Test
    fun `BR-490 UC-017 資格確認で返った氏名と、空白だけが違うときは、違いにしない`() {
        val clinic = clinic()
        val patient = clinic.patient("架空 花子").also { clinic.insurance(it) }
        val card = mapOf(
            "patientNumber" to "P1", "name" to "架空 花子", "birthDate" to "1980-04-01", "sex" to "女", "insuranceSystem" to "協会", "insurerNumber" to "99999997", "symbol" to "架空",
            "number" to "1", "relationship" to "本人", "burdenRate" to 3, "validFrom" to "2026-04-01",
        )
        clinic.admin.mutate("placeSimulatedCard", "qualification" to card)
        val result = clinic.admin.mutate("checkQualificationByCard", select = "patient { id } differences { item }")
        assertEquals(patient to 0, result["patient"].recordId to result["differences"].size())
    }

    @Test
    fun `BR-491 受付で探すと、最後に来た日の新しい順、来たことのない患者は登録の新しい順に並び、件数と今日の受付も分かる`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val (old, recent, never, newest) = List(4) { clinic.patient() }
        clinic.session(old, doctor, "2026-06-10T10:00:00+09:00")
        clinic.session(recent, doctor, "2026-06-15T15:00:00+09:00", "架空の外科")
        clinic.session(recent, doctor, "2026-06-15T10:00:00+09:00", "内科")
        clinic.session(never, doctor, "2026-06-20T10:00:00+09:00")
        clinic.admit(old, doctor)
        val found = clinic.candidates()
        assertEquals(listOf(recent, old, newest, never), found.ids(), "先の予約だけの患者は、まだ来ていない")
        assertEquals(listOf<String?>("2026-06-15", "2026-06-10", null, null), found["rows"].texts("lastVisitedOn"))
        assertEquals(listOf("内科", "架空の外科"), found["rows"][0]["todayVisitPurposes"].rows.map { it.asString() })
        assertEquals(listOf<String?>("false", "true", "false", "false"), found["rows"].texts("isInHospital"))
        assertEquals(listOf(recent) to 4, clinic.candidates(limit = 1).let { it.ids() to it["total"].asInt() })
        assertEquals(0 to 0, clinic.candidates("いない人").let { it["rows"].size() to it["total"].asInt() })
        repeat(6) { clinic.patient() }
        assertEquals(8 to 10, clinic.candidates().let { it["rows"].size() to it["total"].asInt() })
        assertEquals(0, clinic("別の架空病院").candidates()["total"].asInt())
    }

    @Test
    fun `BR-491 氏名、番号のほかに生年月日でも探せ、数字だけの語は患者番号の一部としても探す`() {
        val clinic = clinic()
        val born = clinic.patient("架空 花子", "1990-05-24")
        val numbered = clinic.register("A19900524B")["id"].asLong()
        clinic.patient("架空 次郎", "1990-05-25")
        for (word in listOf("1990-05-24", "1990/5/24", "H2.5.24", "h2.5.24", "平成2年5月24日", "花子 1990/5/24", "Ｈ２．５．２４")) assertEquals(listOf(born), clinic.candidates(word).ids(), word)
        assertEquals(setOf(born, numbered), clinic.candidates("19900524").ids().toSet())
        assertEquals(0, clinic.candidates("次郎 1990/5/24")["total"].asInt())
    }

    @Test
    fun `BR-491 生年月日の書き方を読み、ない日は読まない`() {
        for ((word, date) in listOf("S64.1.7" to "1989-01-07", "令和元年5月1日" to "2019-05-01", "T10.12.3" to "1921-12-03", "明治45年1月1日" to "1912-01-01")) assertEquals(LocalDate.parse(date), BirthDateWords.parse(word), word)
        for (word in listOf("1990-02-30", "19901301", "1990-5/24", "S65.1.1", "1990", "花子")) assertNull(BirthDateWords.parse(word), word)
    }

    @Test
    fun `BR-492 負担割合の初めの値は、保険の種類と、適用する日の年齢の区切りで決まる`() {
        val clinic = clinic()
        fun rate(patient: Long, system: String = "協会", from: String = "2026-06-01") = clinic.admin.query("defaultBurdenRate", "patientId" to patient, "insuranceSystem" to system, "validFrom" to from).let { if (it.isNull) null else it.asInt() }
        val adult = clinic.patient()
        assertEquals(listOf<Int?>(3, 3, 1, 10, 10), listOf("協会", "国保", "後期高齢者", "国保（特別療養費）", "後期高齢者（特別療養費）").map { rate(adult, it) })
        val child = clinic.patient(birthDate = "2020-06-15")
        assertEquals(listOf<Int?>(2, 3), listOf("2026-06-30", "2026-07-01").map { rate(child, from = it) })
        val elder = clinic.patient(birthDate = "1956-07-01")
        assertEquals(listOf<Int?>(3, 2), listOf("2026-06-30", "2026-07-01").map { rate(elder, from = it) })
        val unknown = clinic.patient(birthDate = null)
        assertEquals(listOf<Int?>(null, 1, 10), listOf("協会", "後期高齢者", "国保（特別療養費）").map { rate(unknown, it) })
    }
}
