package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull
import tools.jackson.databind.JsonNode

/**
 * 計算の式は、様式9（令和 8 年）による：必要数〔（Ａ／配置区分の数）×３〕、配置数〔Ｃ／（日数×８）〕、月平均夜勤時間数〔（Ｄ－Ｅ）／Ｂ〕。
 * https://kouseikyoku.mhlw.go.jp/kinki/r8-k09.pdf
 * 勤務と患者は、すべて架空のもの
 */
class Uc053NursingStaffingTest : KuraseconTest() {
    private val select = "report { id averagePatients nursesPerDay requiredNurses averageNightHours status } nursingRatio meetsRatio nightNurses nightExcessHours nightExcessMonths notice patientsFrom patientsTo " +
        "people { staff { id name } isNurse countedHours nightHours excludedHours nightExclusion shifts { id startsAt } }"

    private inner class Scene(ratio: Int? = 10) {
        val clinic = clinic()
        val chief = clinic.staff(occupation = "看護師")
        val nurses = (1..3).map { clinic.staff(occupation = "看護師") }
        val ward = clinic.ward(more = arrayOf("validFrom" to "2026-05-01"))
        val lines = mutableListOf<String>()

        init {
            if (ratio != null) file(ratio)
        }

        fun file(ratio: Int) = clinic.admin.mutate(
            "registerAcceptedStandard",
            "input" to mapOf("name" to "架空の入院基本料", "wardId" to ward, "nursingRatio" to ratio, "acceptanceNumber" to "架空1", "acceptedOn" to "2026-04-20", "validFrom" to "2026-05-01"), select = "id",
        )

        fun shift(user: User, from: String, to: String, excluded: Int = 0, excludedNight: Int = 0, isNightOnly: Boolean = false) {
            lines += "${user.email},$from,$to,$excluded,$excludedNight,${if (isNightOnly) "はい" else "いいえ"}"
        }

        /** 17:00 から翌 9:00 までの 16 時間の夜勤 */
        fun nights(user: User, days: IntRange, isNightOnly: Boolean = false, step: Int = 2) =
            (days step step).forEach { shift(user, "2026-06-%02d 17:00".format(it), "2026-06-%02d 09:00".format(it + 1), isNightOnly = isNightOnly) }
        fun days(user: User, days: IntRange) = days.forEach { shift(user, "2026-06-%02d 09:00".format(it), "2026-06-%02d 17:00".format(it)) }

        fun import(vararg more: Pair<String, Any?>): JsonNode = chief.mutate(
            "importNursingShifts", "wardId" to ward, "yearMonth" to "2026-06", "nightStartsAt" to "17:00",
            "csv" to (listOf("職員のメールアドレス,開始,終了,算入できない分,うち夜勤帯の分,夜勤専従") + lines).joinToString("\n"), *more, select = "registered rejected { line reasons }",
        )
        fun view(user: User = chief): JsonNode = user.query("wardStaffing", "wardId" to ward, "yearMonth" to "2026-06", select = select)
        fun person(user: User) = view()["people"].rows.first { it["staff"].recordId == user.staffId }
        fun confirm() = chief.mutate("confirmWardStaffing", "wardId" to ward, "yearMonth" to "2026-06", select = select)
    }

    @Test
    fun `BR-277 UC-053 月の途中で病棟の内容を変えても、前に取り込んだ勤務表と様式9 を、新しい番号で見て、確定できる`(): Unit = with(Scene()) {
        days(nurses[0], 1..14)
        import()
        val new = clinic.admin.mutate(
            "changeWard", "wardId" to ward, "effectiveFrom" to "2026-06-15", "input" to mapOf("name" to "架空病棟", "wardType" to "一般", "isCommunityCare" to false, "isDpc" to true), select = "id",
        ).recordId
        val month = arrayOf<Pair<String, Any?>>("wardId" to new, "yearMonth" to "2026-06")
        assertEquals(1, chief.query("wardStaffing", *month, select = select)["people"].size())
        assertEquals("確定", chief.mutate("confirmWardStaffing", *month, select = select)["report"].text("status"))
        chief.refused("confirmWardStaffing", "wardId" to ward, "yearMonth" to "2026-06", select = select)
        assertEquals("確定", view()["report"].text("status"))
    }

    @Test
    fun `UC-053 勤務表を取り込むと配置と夜勤時間が計算され、届け出た配置と比べて確定し、様式9 を出力できる`(): Unit = with(Scene()) {
        days(nurses[0], 1..30)
        days(nurses[1], 1..30)
        nights(nurses[2], 1..7)
        val imported = import()
        assertEquals(64 to 0, imported["registered"].asInt() to imported["rejected"].size())
        val shown = view()
        // C＝240＋240＋64＝544 時間、544÷(30×8)＝2.26… → 2.2。夜勤は 64 時間÷1 人
        assertEquals(listOf<String?>("2.2", "64.0", "未確定"), listOf("nursesPerDay", "averageNightHours", "status").map(shown["report"]::text))
        assertEquals("10" to true, shown.text("nursingRatio") to shown["meetsRatio"].asBoolean())
        chief.refusedQuery("exportForm9", "wardId" to ward, "yearMonth" to "2026-06")
        assertEquals("確定", confirm()["report"].text("status"))
        val form = chief.query("exportForm9", "wardId" to ward, "yearMonth" to "2026-06").asString()
        for (line in listOf("\"配置区分\",\"10対1\"", "\"月平均1日当たり看護職員配置数\",\"2.2\"", "\"月平均夜勤時間数\",\"64.0\"")) assertContains(form, line)
        chief.refused("confirmWardStaffing", "wardId" to ward, "yearMonth" to "2026-06", select = select)
    }

    @Test
    fun `BR-134 BR-136 1 日平均患者数は直近 1 年間から切り上げ、配置数は第 2 位を切り捨て、必要人数は切り上げる`(): Unit = with(Scene(ratio = 7)) {
        val doctor = clinic.doctor()
        repeat(3) { clinic.admit(clinic.patient(), doctor, "2026-06-01", "wardId" to ward) }
        at("2026-06-20T09:00")
        val leaving = clinic.admit(clinic.patient(), doctor, "2026-06-20", "wardId" to ward)
        at("2026-06-22T09:00")
        chief.mutate("planDischarge", "hospitalizationId" to leaving, "plannedOn" to "2026-06-22", select = "hospitalization { id }")
        chief.mutate("completeDischarge", "hospitalizationId" to leaving, "dischargedOn" to "2026-06-22", "dischargeDestination" to "自宅", select = "hospitalization { id }")
        days(nurses[0], 1..29)
        import()
        val shown = view()
        // 病棟を開いた 5/1 から 6/30 までの 61 日。3 人×30 日＋2 日＝92 人日、92÷61＝1.5… → 2 人
        assertEquals("2026-05-01" to "2026-06-30", shown.text("patientsFrom") to shown.text("patientsTo"))
        assertEquals("2", shown["report"].text("averagePatients"))
        // 2÷7×3＝0.85… → 1 人。232÷240＝0.96… → 0.9
        assertEquals("1" to "0.9", shown["report"].text("requiredNurses") to shown["report"].text("nursesPerDay"))
        assertEquals(false, shown["meetsRatio"].asBoolean())
    }

    @Test
    fun `BR-135 UC-053 手順 3 算入できない時間を除いて計算し、直すと計算し直す`(): Unit = with(Scene()) {
        days(nurses[0], 1..30)
        shift(nurses[1], "2026-06-01 09:00", "2026-06-01 17:00", excluded = 480)
        nights(nurses[2], 1..7)
        import()
        assertEquals("0" to "8", person(nurses[1]).let { it.text("countedHours")!!.substringBefore(".") to it.text("excludedHours")!!.substringBefore(".") })
        assertEquals("1.2", view()["report"].text("nursesPerDay"), "（240＋64）÷240＝1.26…")
        val night = person(nurses[2])["shifts"][0].recordId
        val corrected = chief.mutate("correctNursingShift", "id" to night, "excludedMinutes" to 240, "nightMinutes" to 720, select = select)
        assertEquals("60.0", corrected["report"].text("averageNightHours"), "夜勤のうち 4 時間を除く")
        chief.refused("correctNursingShift", "id" to night, "excludedMinutes" to 240, "nightMinutes" to 721, select = select)
        confirm()
        chief.refused("correctNursingShift", "id" to night, "excludedMinutes" to 0, "nightMinutes" to 960, select = select)
    }

    @Test
    fun `UC-053 A1 夜勤専従者と、月の夜勤が 16 時間未満の人を、夜勤の人数から除く`(): Unit = with(Scene()) {
        nights(nurses[0], 1..7)
        nights(nurses[1], 2..24, isNightOnly = true)
        shift(nurses[2], "2026-06-01 17:00", "2026-06-02 08:59")
        import()
        assertEquals(listOf(null, "夜勤専従者", "月の夜勤が 16 時間未満"), nurses.map { person(it).text("nightExclusion") })
        assertEquals("64.0" to "1", view()["report"].text("averageNightHours") to view().text("nightNurses")!!.substringBefore("."))
        lines.clear()
        shift(nurses[2], "2026-06-01 17:00", "2026-06-02 09:00")
        import()
        assertNull(person(nurses[2]).text("nightExclusion"), "ちょうど 16 時間なら数える")
    }

    @Test
    fun `UC-053 A2 月平均夜勤時間が 72 時間を超えると、超過分と、1 割以内・3 か月以内の規定を示す`(): Unit = with(Scene()) {
        nights(nurses[0], 1..9)
        import()
        val shown = view()
        assertEquals(listOf<String?>("80.0", "8.0", "1"), listOf(shown["report"].text("averageNightHours"), shown.text("nightExcessHours"), shown.text("nightExcessMonths")))
        assertContains(shown.text("notice")!!, "1 割以内")
        assertContains(shown.text("notice")!!, "3 か月以内")
        assertContains(shown.text("notice")!!, "範囲を超えています")
        confirm()
        lines.clear()
        nights(nurses[0], 1..7)
        shift(nurses[0], "2026-06-10 17:00", "2026-06-11 01:00")
        val july = lines.joinToString("\n") { it.replace("2026-06", "2026-07") }
        fun july(name: String, vararg more: Pair<String, Any?>, select: String) = chief.mutate(name, "wardId" to ward, "yearMonth" to "2026-07", *more, select = select)
        july("importNursingShifts", "nightStartsAt" to "17:00", "csv" to "職員のメールアドレス,開始,終了,算入できない分,うち夜勤帯の分,夜勤専従\n$july", select = "registered")
        assertNull(july("confirmWardStaffing", select = select).text("notice"), "ちょうど 72 時間は超えていない")
    }

    @Test
    fun `UC-053 看護職員でない人の勤務は、看護配置に数えない`(): Unit = with(Scene()) {
        val aide = clinic.staff(occupation = "看護助手")
        days(nurses[0], 1..30)
        days(aide, 1..30)
        import()
        assertEquals("1.0" to false, view()["report"].text("nursesPerDay") to person(aide)["isNurse"].asBoolean())
    }

    @Test
    fun `UC-053 取り込めない行と理由を示し、取り込み直すと入れ替わる`(): Unit = with(Scene()) {
        days(nurses[0], 1..2)
        lines += "daremo@example.com,2026-06-01 09:00,2026-06-01 17:00,0,0,いいえ"
        lines += "${nurses[1].email},2026-05-31 09:00,2026-05-31 17:00,0,0,いいえ"
        lines += "${nurses[1].email},2026-06-01 09:00,2026-06-01 17:00,481,0,いいえ"
        lines += "${nurses[0].email},2026-06-02 16:00,2026-06-02 20:00,0,0,いいえ"
        assertEquals(2, import("isCheckOnly" to true)["registered"].asInt())
        assertContains(chief.refusedQuery("wardStaffing", "wardId" to ward, "yearMonth" to "2026-06", select = select).reasons.single(), "取り込まれていません")
        val result = import()
        assertEquals(listOf("4", "5", "6", "7"), result["rejected"].rows.map { it.text("line") })
        for ((index, word) in listOf("職員ではありません", "2026-06 の勤務", "長く", "重なります").withIndex()) assertContains(result["rejected"][index]["reasons"][0].asString(), word)
        lines.clear()
        days(nurses[0], 1..3)
        import()
        assertEquals(3, person(nurses[0])["shifts"].size())
    }

    @Test
    fun `UC-053 看護配置の届出が台帳になければ計算しない`(): Unit = with(Scene(ratio = null)) {
        days(nurses[0], 1..2)
        val refusal = chief.refused("importNursingShifts", "wardId" to ward, "yearMonth" to "2026-06", "nightStartsAt" to "17:00", "csv" to "職員のメールアドレス,開始,終了,算入できない分,うち夜勤帯の分,夜勤専従\n${lines[0]}", select = "registered")
        assertContains(refusal.reasons.single(), "届出")
    }

    @Test
    fun `UC-053 ほかの医療機関の勤務と様式9 は見えない`(): Unit = with(Scene()) {
        days(nurses[0], 1..2)
        import()
        val stranger = clinic("別の架空病院").admin
        assertEquals("NOT_FOUND", stranger.refusedQuery("wardStaffing", "wardId" to ward, "yearMonth" to "2026-06", select = select).code)
        assertEquals("NOT_FOUND", stranger.refused("correctNursingShift", "id" to person(nurses[0])["shifts"][0].recordId, "excludedMinutes" to 0, "nightMinutes" to 0, select = select).code)
        assertEquals(0, stranger.query("facilityStandards", select = "id").size())
    }
}
