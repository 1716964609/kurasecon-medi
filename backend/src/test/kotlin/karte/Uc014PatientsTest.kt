package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

class Uc014PatientsTest : KuraseconTest() {
    private val select = "patient { id name birthDate } age hasSameName isExcludedFromClaim claimName canBeAccounted"

    private fun input(number: String, name: String = "架空 太郎", kana: String = "カクウ タロウ", vararg more: Pair<String, Any?>) = mapOf<String, Any?>(
        "patientNumber" to number, "name" to name, "kana" to kana, "birthDate" to "1980-04-01", "sex" to "男", "address" to "東京都架空区1-1",
        "phoneNumber" to "03-0000-0000",
    ) + more

    private fun User.register(input: Map<String, Any?>): JsonNode = mutate("registerPatient", "input" to input, select = select)

    @Test
    fun `UC-014 患者を登録すると、番号、氏名、読みで探せる`() {
        val staff = clinic().staff()
        val id = staff.register(input("1001"))["patient"].recordId
        for (word in listOf("1001", "架空", "タロウ")) {
            assertEquals(id, staff.query("patients", "search" to word, select = select)[0]["patient"].recordId)
        }
        assertEquals(0, staff.query("patients", "search" to "次郎", select = select).size())
    }

    @Test
    fun `UC-014 必須項目がないとき、患者番号が重なるときは登録できない`() {
        val staff = clinic().staff()
        assertEquals(2, staff.refused("registerPatient", "input" to input("", name = ""), select = select).reasons.size)
        staff.register(input("1001"))
        assertEquals(listOf("同じ患者番号の患者がいます"), staff.refused("registerPatient", "input" to input("1001"), select = select).reasons)
        assertEquals(1, staff.query("patients", select = select).size())
    }

    @Test
    fun `UC-014 A1 生年月日が空でも登録できるが、補うまで会計はできない`() {
        val staff = clinic().staff()
        val patient = staff.register(input("1", more = arrayOf("birthDate" to null)))
        assertFalse(patient["canBeAccounted"].asBoolean())
        val saved = staff.mutate("updatePatient", "id" to patient["patient"].recordId, "input" to input("1"), select = select)
        assertTrue(saved["canBeAccounted"].asBoolean())
    }

    @Test
    fun `UC-014 A2 テスト患者の印を付けると、請求から除外する`() {
        val patient = clinic().staff().register(input("1", name = "テスト 太郎", more = arrayOf("isTest" to true)))
        assertTrue(patient["isExcludedFromClaim"].asBoolean())
    }

    @Test
    fun `UC-014 A3 同姓同名の患者がいると、両方に印が付く`() {
        val staff = clinic().staff()
        val first = staff.register(input("1"))
        assertFalse(first["hasSameName"].asBoolean())
        assertTrue(staff.register(input("2"))["hasSameName"].asBoolean())
        assertTrue(staff.query("patient", "id" to first["patient"].recordId, select = select)["hasSameName"].asBoolean())
    }

    @Test
    fun `BR-024 漢字氏名または読みが同じなら、生年月日が違っても印を付ける`() {
        val staff = clinic().staff()
        staff.register(input("1"))
        val sameKana = staff.register(input("2", name = "仮空 太朗", more = arrayOf("birthDate" to "1999-12-31")))
        val sameName = staff.register(input("3", kana = "カソラ タロウ", more = arrayOf("birthDate" to "2001-01-01")))
        val different = staff.register(input("4", name = "架空 花子", kana = "カクウ ハナコ"))
        assertEquals(listOf(true, true, false), listOf(sameKana, sameName, different).map { it["hasSameName"].asBoolean() })
    }

    @Test
    fun `BR-024 氏名の空白の有無や、全角と半角の空白の違いがあっても、同姓同名とする`() {
        val staff = clinic().staff()
        staff.register(input("1", name = "架空　太郎", kana = "カクウ　タロウ"))
        assertTrue(staff.register(input("2", name = "架空太郎", kana = "ベツノ ヨミ"))["hasSameName"].asBoolean())
        assertTrue(staff.register(input("3", name = "別の 氏名", kana = "カクウ タロウ"))["hasSameName"].asBoolean())
    }

    @Test
    fun `UC-014 検索の言葉に記号が入っていても、その文字どおりに探す`() {
        val staff = clinic().staff()
        staff.register(input("1"))
        staff.register(input("2", name = "架空 100%"))
        fun found(word: String) = staff.query("patients", "search" to word, select = select).size()
        assertEquals(listOf(1, 0, 2), listOf(found("%"), found("_"), found("架空")))
    }

    @Test
    fun `BR-025 請求に使えない漢字を含むときは、請求ではカタカナを使う`() {
        val staff = clinic().staff()
        assertEquals("架空　太郎", staff.register(input("1")).text("claimName"))
        val patient = staff.register(input("2", name = "𠮷野 花子", kana = "ヨシノ ハナコ"))
        assertEquals("𠮷野　花子", patient["patient"].text("name"), "氏名は保険証のとおりに残す")
        assertEquals("ヨシノ　ハナコ", patient.text("claimName"))
    }

    @Test
    fun `BR-026 印に加えて、氏名の条件がそろったときだけ請求から除外する`() {
        val staff = clinic().staff()
        val cases = listOf(
            Triple("テスト 太郎", true, true), Triple("架空 test", true, true), Triple("12345", true, true),
            Triple("テスト太郎", true, false), Triple("架空 太郎", true, false), Triple("テスト 太郎", false, false),
        )
        cases.forEachIndexed { i, (name, mark, expected) ->
            val patient = staff.register(input("$i", name = name, more = arrayOf("isTest" to mark)))
            assertEquals(expected, patient["isExcludedFromClaim"].asBoolean(), "$name 印：$mark")
        }
    }

    @Test
    fun `BR-027 年齢は、1 歳未満は日まで、19 歳までは月まで、20 歳以上は歳だけを表示する`() {
        val staff = clinic().staff()
        fun age(number: String, birthDate: String) = staff.register(input(number, more = arrayOf("birthDate" to birthDate))).text("age")
        assertEquals("2か月5日", age("1", "2026-04-10"))
        assertEquals("1歳0か月", age("2", "2025-06-01"))
        assertEquals("19歳11か月", age("3", "2006-06-17"))
        assertEquals("20歳", age("4", "2006-06-16"), "誕生日の前日に満年齢になる")
        assertEquals("46歳", age("5", "1980-04-01"))
    }

    @Test
    fun `BR-027 満年齢になる日`() {
        assertEquals(69, Ages.yearsOn(LocalDate.parse("1956-04-01"), LocalDate.parse("2026-03-30")))
        assertEquals(70, Ages.yearsOn(LocalDate.parse("1956-04-01"), LocalDate.parse("2026-03-31")))
    }

    @Test
    fun `UC-014 ほかの医療機関の患者は見えず、同姓同名にも数えない`() {
        val id = clinic().staff().register(input("1"))["patient"].recordId
        val other = clinic("別の架空病院").staff()
        assertFalse(other.register(input("1"))["hasSameName"].asBoolean())
        assertEquals(1, other.query("patients", select = select).size())
        assertEquals("NOT_FOUND", other.refusedQuery("patient", "id" to id, select = select).code)
    }

    private val row = "patient { patient { id } } lastVisitedOn hospitalization { ward { name } room { name } doctor { name } dayNumber hospitalization { status } }"

    private fun User.found(category: String? = null, vararg more: Pair<String, Any?>) =
        query("patientList", *listOfNotNull(category?.let { "category" to it }).toTypedArray(), *more, select = row).rows

    @Test
    fun `UC-014 A4 入院中の患者を、氏名、患者番号、担当医、病棟で絞り込み、病棟、病室、担当医、入院何日目かと最後の来院日を見る`() {
        val clinic = clinic()
        val (doctor, other) = List(2) { clinic.doctor() }
        val (here, elsewhere) = List(2) { clinic.patient() }
        clinic.session(here, doctor, "2026-06-10T10:00:00+09:00")
        clinic.session(here, doctor, "2026-06-20T10:00:00+09:00", "再診")
        clinic.admit(here, doctor, "2026-06-13")
        val east = clinic.ward("架空の東病棟")
        clinic.admit(elsewhere, other, "2026-06-15", "wardId" to east, "roomId" to clinic.room(east, "201"))
        val shown = clinic.admin.found("入院中", "search" to "P1").single()
        assertEquals(here, shown["patient"]["patient"].recordId)
        assertEquals("2026-06-10", shown.text("lastVisitedOn"), "先の予約は来院に数えない")
        assertEquals(listOf<String?>("架空病棟", "101", "3"), shown["hospitalization"].let { listOf(it["ward"].text("name"), it["room"].text("name"), it.text("dayNumber")) })
        for (filter in listOf("wardId" to east, "doctorId" to other.staffId, "search" to "カンジャ2")) {
            assertEquals(listOf(elsewhere), clinic.admin.found("入院中", filter).map { it["patient"]["patient"].recordId }, filter.first)
        }
        assertEquals(0, clinic.admin.found("入院中", "wardId" to east, "doctorId" to doctor.staffId).size)
    }

    @Test
    fun `BR-233 初めはすべてを示し、入院中は退院予定を含み、退院済みは今は入院していない患者とする`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val (outpatient, staying, leaving, planned, left) = List(5) { clinic.patient() }
        val back = clinic.patient()
        val east = clinic.ward("架空の東病棟")
        fun discharge(stay: Long, on: String) =
            clinic.admin.mutate("completeDischarge", "hospitalizationId" to stay, "dischargeDestination" to "自宅", "dischargedOn" to on, select = "hospitalization { id }")
        clinic.admit(staying, doctor)
        clinic.admin.mutate("planDischarge", "hospitalizationId" to clinic.admit(leaving, doctor), "plannedOn" to "2026-06-20", select = "hospitalization { id }")
        clinic.plan(planned, doctor, "2026-06-20", "wardId" to east, "roomId" to clinic.room(east, "201"))
        discharge(clinic.admit(left, doctor, "2026-06-01", "wardId" to east, "roomId" to clinic.room(east, "201")), "2026-06-10")
        discharge(clinic.admit(back, doctor, "2026-06-01", "wardId" to east, "roomId" to clinic.room(east, "201")), "2026-06-10")
        clinic.admit(back, doctor, "2026-06-12")
        fun ids(category: String?, vararg more: Pair<String, Any?>) = clinic.admin.found(category, *more).map { it["patient"]["patient"].recordId }
        assertEquals(listOf(outpatient, staying, leaving, planned, left, back), ids(null))
        assertEquals(listOf(staying, leaving, back), ids("入院中"))
        assertEquals(listOf(planned), ids("入院予定"))
        assertEquals(listOf(left), ids("退院済み"))
        assertEquals(listOf(left), ids("退院済み", "wardId" to east), "最後の入院の病棟で絞り込む")
        assertEquals(listOf(planned), ids("入院予定", "wardId" to east))
        assertEquals(listOf(left), ids(null, "wardId" to east), "今の入院が別の病棟なら、前の入院の病棟では出ない")

        fun counts(vararg more: Pair<String, Any?>) = clinic.admin.query("patientListCounts", *more, select = "category count").rows.associate { it.text("category") to it["count"].asInt() }
        assertEquals(mapOf<String?, Int>("すべて" to 6, "入院中" to 3, "入院予定" to 1, "退院済み" to 1), counts())
        val stranger = clinic.doctor()
        for (filter in listOf(emptyList(), listOf("wardId" to east), listOf("wardId" to clinic.ward()), listOf("doctorId" to doctor.staffId), listOf("doctorId" to stranger.staffId), listOf("search" to "P1"), listOf("search" to "カンジャ 架空"), listOf("search" to "%"), listOf("search" to "カンジャ5", "wardId" to east, "doctorId" to doctor.staffId))) {
            val more = filter.toTypedArray<Pair<String, Any?>>()
            assertEquals(listOf("すべて", "入院中", "入院予定", "退院済み").associate { it as String? to ids(it, *more).size }, counts(*more), "$filter：一覧と同じ条件で数える")
        }
    }

    @Test
    fun `UC-014 A4 ほかの医療機関の患者は、一覧に出ない`() {
        val clinic = clinic()
        clinic.admit(clinic.patient(), clinic.doctor())
        val stranger = clinic("別の架空病院").admin
        assertEquals(0, stranger.found().size)
        assertEquals(listOf(0, 0, 0, 0), stranger.query("patientListCounts", select = "count").rows.map { it["count"].asInt() })
        assertEquals("NOT_FOUND", stranger.refusedQuery("patientListCounts", "wardId" to clinic.ward(), select = "count").code)
        assertEquals("NOT_FOUND", stranger.refusedQuery("patientList", "wardId" to clinic.ward(), select = row).code)
    }
}
