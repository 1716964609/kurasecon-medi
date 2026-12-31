package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 点数、薬価、標準負担額は、すべて架空の値 */
class Uc065CostCalendarEditingTest : KuraseconTest() {
    private val dayOf = "date totalPoints units { unit { id times points claimType } insuranceName items { name item { id quantity } } } bundledItems { name bundledBy containers } problems { message }"

    /** 入院した日と次の日の費用を取り込んだ入院。3 割負担 */
    private fun InpatientScene.stayOfTwoDays(vararg codes: String = arrayOf("6")): Long {
        val patient = clinic.patient()
        clinic.insurance(patient)
        val stay = admit(patient)
        treat(stay, *codes)
        night("2026-06-16")
        night("2026-06-17")
        at("2026-06-17T10:00")
        return stay
    }

    @Test
    fun `UC-065 1 か月の算定単位を、日ごとの回数、保険、診療科と一緒に示し、問題を重要度の順に並べる`(): Unit = with(InpatientScene(this)) {
        val stay = stayOfTwoDays()
        val service = clerk.mutate("registerNonInsuredService", "input" to mapOf("name" to "架空の文書料", "priceWithTax" to "3300", "taxRate" to 10, "needsConsent" to true, "isPosted" to true), select = "id").recordId
        clerk.mutate("addCalendarUnit", "calendarId" to calendarId(stay), "dates" to listOf("2026-06-15"), "input" to mapOf("items" to listOf(mapOf("nonInsuredServiceId" to service))), select = "totalPoints")
        val view = calendar(stay)
        val row = view.row("架空の一般入院基本料")
        assertEquals(listOf<String?>("協会", "内科"), listOf(row.text("insuranceName"), row.text("departmentName")))
        assertEquals(mapOf("15" to 1, "16" to 1), view.days("架空の一般入院基本料"))
        val severities = view["problems"].texts("severity")
        assertEquals("赤（確定できない）", severities.first(), "同意のない保険外の費用は、確定できない")
        assertEquals(severities.sortedBy { listOf("赤", "黄", "青").indexOf(it!!.take(1)) }, severities)
    }

    @Test
    fun `UC-065 FR-109 今日まで、指定した期間、退院日までの費用を取り込める`(): Unit = with(InpatientScene(this)) {
        val stay = admit(clinic.patient())
        at("2026-06-18T10:00")
        import(stay, "2026-06-15", "2026-06-16")
        assertEquals(mapOf("15" to 1, "16" to 1), calendar(stay).days("架空の一般入院基本料"))
        import(stay)
        assertEquals(setOf("15", "16", "17", "18"), calendar(stay).days("架空の一般入院基本料").keys)
        for ((from, to) in listOf("2026-06-14" to "2026-06-15", "2026-06-15" to "2026-06-19", "2026-06-17" to "2026-06-16")) {
            clerk.refused("importInpatientCosts", "hospitalizationId" to stay, "from" to from, "to" to to, select = "id")
        }
        val discharged = admit(clinic.patient(), "2026-06-17")
        clerk.mutate("completeDischarge", "hospitalizationId" to discharged, "dischargeDestination" to "家庭", select = "hospitalization { id }")
        at("2026-06-20T10:00")
        import(discharged)
        assertEquals(setOf("17", "18"), calendar(discharged).days("架空の一般入院基本料").keys, "退院した日の分までを取り込む")
    }

    @Test
    fun `UC-065 回数を変えると、点数と自己負担額の概算が変わる`(): Unit = with(InpatientScene(this)) {
        val stay = stayOfTwoDays()
        assertEquals("2070" to "6210", calendar(stay).let { it.text("totalPoints") to it.text("patientAmount") }, "20,700 円の 3 割")
        val counts = listOf(mapOf("date" to "2026-06-15", "count" to 2), mapOf("date" to "2026-06-17", "count" to 1))
        clerk.mutate("changeCalendarCounts", "calculationUnitId" to calendar(stay).unitId("架空の処置"), "counts" to counts, select = "totalPoints")
        assertEquals(mapOf("15" to 2, "17" to 1), calendar(stay).days("架空の処置"))
        assertEquals("2210" to "6630", calendar(stay).let { it.text("totalPoints") to it.text("patientAmount") })
        val none = calendar(stay)["rows"].rows.filter { it["items"][0].text("name") == "架空の処置" }.map { it["unit"].recordId to it["days"].rows.map { day -> day.text("date")!! } }
        for ((id, dates) in none) clerk.mutate("changeCalendarCounts", "calculationUnitId" to id, "counts" to dates.map { mapOf("date" to it, "count" to 0) }, select = "totalPoints")
        assertEquals("2000", calendar(stay).text("totalPoints"))
        assertTrue("架空の処置" !in calendar(stay).names())
        val over = listOf(mapOf("date" to "2026-06-15", "count" to 100))
        assertContains(clerk.refused("changeCalendarCounts", "calculationUnitId" to calendar(stay).unitId("架空の一般入院基本料"), "counts" to over, select = "totalPoints").reasons.single(), "0～99")
    }

    @Test
    fun `UC-065 項目を足す、数量を変える、削除する`(): Unit = with(InpatientScene(this)) {
        val stay = stayOfTwoDays()
        val added = mapOf("items" to listOf(mapOf("procedureCode" to "7", "quantity" to "2")))
        clerk.mutate("addCalendarUnit", "calendarId" to calendarId(stay), "dates" to listOf("2026-06-15", "2026-06-16"), "input" to added, select = "totalPoints")
        assertEquals(mapOf("15" to 1, "16" to 1), calendar(stay).days("架空の検査"))
        assertEquals("${2070 + 110 * 2}", calendar(stay).text("totalPoints"))
        val change = mapOf("calculationUnitId" to calendar(stay).unitId("架空の検査"), "items" to listOf(mapOf("calculationItemId" to calendar(stay).itemId("架空の検査"), "quantity" to "3")), "addedItems" to listOf(mapOf("procedureCode" to "16")))
        clerk.mutate("changeCalendarRow", "change" to change, select = "totalPoints")
        assertEquals("${2070 + (165 + 200) * 2}", calendar(stay).text("totalPoints"))
        clerk.mutate("removeCalendarItems", "calculationItemIds" to listOf(calendar(stay).itemId("架空の検査"), calendar(stay).itemId("架空の処置")), select = "totalPoints")
        assertEquals("${2000 + 200 * 2}", calendar(stay).text("totalPoints"))
        assertEquals(setOf("架空の一般入院基本料", "架空のリハビリテーション料"), calendar(stay).names().toSet())
    }

    @Test
    fun `UC-065 適用する保険と診療科を変えると、組合せごとの自己負担額が変わる`(): Unit = with(InpatientScene(this)) {
        val stay = stayOfTwoDays()
        val patient = clerk.query("hospitalization", "id" to stay, select = "hospitalization { patientId }")["hospitalization"]["patientId"].asLong()
        val change = mapOf("calculationUnitId" to calendar(stay).unitId("架空の処置"), "insuranceCombinationId" to clinic.combination(patient, "自費"), "departmentId" to clinic.department("外科"))
        clerk.mutate("changeCalendarRow", "change" to change, select = "totalPoints")
        assertEquals("外科", calendar(stay).row("架空の処置").text("departmentName"))
        val charges = calendar(stay)["charges"].rows.associate { it.text("insuranceName") to listOf(it.text("points"), it.text("burdenRate"), it.text("insuranceAmount")) }
        assertEquals(mapOf<String?, List<String?>>("協会" to listOf("2000", "3", "6000"), "自費" to listOf("70", "10", "700")), charges)
    }

    @Test
    fun `UC-065 A1 黄と青の問題には解決済みの印を付けられ、取り込み直しても残る`(): Unit = with(InpatientScene(this)) {
        val stay = admit(clinic.patient())
        treat(stay, "6", user = clerk)
        night("2026-06-16")
        fun problem() = calendar(stay)["problems"].rows.first { "未承認" in it.text("message")!! }
        clerk.mutate("dismissAccountingProblem", "id" to problem().recordId, select = "isDismissed")
        assertEquals("true", problem().text("isDismissed"))
        assertEquals("true", calendar(stay)["problems"].rows.last().text("isDismissed"), "解決済みのものは、後ろに並べる")
        import(stay, "2026-06-15", "2026-06-15")
        assertEquals("true", problem().text("isDismissed"))
    }

    @Test
    fun `UC-065 A2 1 日だけをまとめて変えても、ほかの日は変わらない`(): Unit = with(InpatientScene(this)) {
        val stay = stayOfTwoDays()
        val before = calendar(stay)
        val changes = listOf(
            mapOf("calculationUnitId" to before.unitId("架空の一般入院基本料"), "claimType" to "算定しない"),
            mapOf("calculationUnitId" to before.unitId("架空の処置"), "count" to 3),
        )
        val day = clerk.mutate("editCalendarDay", "calendarId" to calendarId(stay), "date" to "2026-06-15", "changes" to changes, "additions" to listOf(mapOf("items" to listOf(mapOf("procedureCode" to "7")))), select = dayOf)
        assertEquals("${70 * 3 + 55}", day["units"].rows.filter { it["unit"].text("claimType") != "算定しない" }.sumOf { it["unit"]["points"].asInt() * it["unit"]["times"].asInt() }.toString())
        assertEquals("${70 * 3 + 55}", day.text("totalPoints"))
        assertEquals("1000", clerk.query("costCalendarDay", "calendarId" to calendarId(stay), "date" to "2026-06-16", select = dayOf).text("totalPoints"))
        assertEquals("${70 * 3 + 55 + 1000}", calendar(stay).text("totalPoints"))
        assertContains(clerk.refusedQuery("costCalendarDay", "calendarId" to calendarId(stay), "date" to "2026-07-01", select = dayOf).reasons.single(), "入院の日ではありません")
    }

    @Test
    fun `UC-065 A3 前月から選んだ項目を同じ日に複製し、二度複製しても重ならない`(): Unit = with(InpatientScene(this)) {
        val stay = admit(clinic.patient())
        at("2026-07-02T10:00")
        import(stay, "2026-06-15", "2026-07-01")
        for ((code, dates) in listOf("6" to listOf("2026-06-15", "2026-06-20"), "7" to listOf("2026-06-30"))) {
            clerk.mutate("addCalendarUnit", "calendarId" to calendarId(stay), "dates" to dates, "input" to mapOf("items" to listOf(mapOf("procedureCode" to code)), "times" to 2), select = "totalPoints")
        }
        val june = calendar(stay)
        fun copy(vararg names: String) = arrayOf<Pair<String, Any?>>("calendarId" to calendarId(stay, "2026-07"), "calculationUnitIds" to names.map { june.unitId(it) })
        repeat(2) { clerk.mutate("copyFromPreviousMonth", *copy("架空の処置"), select = "totalPoints") }
        assertEquals(mapOf("15" to 2, "20" to 2), calendar(stay, "2026-07").days("架空の処置"))
        assertTrue("架空の検査" !in calendar(stay, "2026-07").names(), "選ばなかった項目は複製しない")
        assertContains(clerk.refused("copyFromPreviousMonth", *copy("架空の一般入院基本料"), select = "totalPoints").reasons.single(), "自動で算定する項目")
        assertContains(clerk.refused("copyFromPreviousMonth", "calendarId" to calendarId(stay), "calculationUnitIds" to listOf(june.unitId("架空の処置")), select = "totalPoints").reasons.single(), "前月のカレンダーがありません")
    }

    @Test
    fun `UC-065 A4 BR-184 包括の理由と包括している項目を示し、出来高に変えられる`(): Unit = with(InpatientScene(this)) {
        val ward = clinic.ward("架空の包括ケア病棟", "地域包括ケア", "isCommunityCare" to true)
        val stay = admit(clinic.patient(), ward = ward)
        treat(stay, "7")
        treat(stay, "6")
        night("2026-06-16")
        fun bundled() = clerk.query("costCalendarDay", "calendarId" to calendarId(stay), "date" to "2026-06-15", select = dayOf)["bundledItems"].rows.map { listOf(it.text("name"), it.text("bundledBy"), it["containers"][0].asString()) }
        assertEquals(listOf(listOf<String?>("架空の検査", "入院料", "架空の地域包括ケア入院料")), bundled())
        assertEquals("2070", calendar(stay).text("totalPoints"))
        fun change(name: String, type: String) = clerk.mutate("changeCalendarRow", "change" to mapOf("calculationUnitId" to calendar(stay).unitId(name), "claimType" to type), select = "totalPoints").text("totalPoints")
        assertEquals("2125", change("架空の検査", "常に出来高"))
        assertEquals("2055", change("架空の処置", "入院料に包括"))
        assertEquals(listOf<String?>("架空の処置"), bundled().map { it.first() })
        assertEquals("2000", change("架空の検査", "算定しない"))
        assertEquals("2000", change("架空の検査", "自動"), "自動に戻すと、システムが判定する")
    }

    @Test
    fun `BR-185 取り込み直すと、取り込んだ項目への変更は元に戻り、手で足した項目は残る`(): Unit = with(InpatientScene(this)) {
        val stay = stayOfTwoDays()
        clerk.mutate("changeCalendarCounts", "calculationUnitId" to calendar(stay).unitId("架空の処置"), "counts" to listOf(mapOf("date" to "2026-06-15", "count" to 5)), select = "totalPoints")
        clerk.mutate("addCalendarUnit", "calendarId" to calendarId(stay), "dates" to listOf("2026-06-15"), "input" to mapOf("items" to listOf(mapOf("procedureCode" to "7"))), select = "totalPoints")
        import(stay, "2026-06-15", "2026-06-15")
        assertEquals(mapOf("15" to 1), calendar(stay).days("架空の処置"))
        assertEquals(mapOf("15" to 1), calendar(stay).days("架空の検査"))
    }

    @Test
    fun `BR-185 FR-113 ロックしたカレンダーは、だれも編集できず、外すと編集できる`(): Unit = with(InpatientScene(this)) {
        val stay = stayOfTwoDays()
        treat(stay, "7", on = "2026-06-15", user = clerk)
        drainQueue()
        val before = calendar(stay)
        val id = calendarId(stay)
        assertEquals("true", clerk.mutate("lockCostCalendar", "id" to id, select = "isLocked").text("isLocked"))
        val unit = before.unitId("架空の処置")
        val other = clinic.staff()
        val refusals = listOf(
            other.refused("changeCalendarRow", "change" to mapOf("calculationUnitId" to unit, "claimType" to "算定しない"), select = "totalPoints"),
            other.refused("changeCalendarCounts", "calculationUnitId" to unit, "counts" to listOf(mapOf("date" to "2026-06-15", "count" to 2)), select = "totalPoints"),
            other.refused("removeCalendarItems", "calculationItemIds" to listOf(before.itemId("架空の処置")), select = "totalPoints"),
            other.refused("editCalendarDay", "calendarId" to id, "date" to "2026-06-15", select = "date"),
            other.refused("dismissAccountingProblem", "id" to before["problems"][0].recordId, select = "id"),
            other.refused("importInpatientCosts", "hospitalizationId" to stay, select = "id"),
            other.refused("deleteCostCalendar", "id" to id),
        )
        refusals.forEach { assertContains(it.reasons.single(), "ロック") }
        assertEquals(before["rows"], calendar(stay)["rows"])
        clerk.mutate("unlockCostCalendar", "id" to id, select = "isLocked")
        other.mutate("changeCalendarRow", "change" to mapOf("calculationUnitId" to unit, "claimType" to "算定しない"), select = "totalPoints")
    }

    @Test
    fun `BR-186 転科しても、取り込み済みの費用は元の診療科のまま`(): Unit = with(InpatientScene(this)) {
        val stay = stayOfTwoDays()
        val surgeon = clinic.doctor()
        val plan = mapOf("startDate" to "2026-06-17", "departmentId" to clinic.department("外科"), "doctorId" to surgeon.staffId)
        val change = clerk.mutate("planDepartmentChange", "hospitalizationId" to stay, "input" to plan, select = "id").recordId
        clerk.mutate("completeDepartmentChange", "id" to change, select = "hospitalization { id }")
        night("2026-06-18")
        val departments = calendar(stay)["rows"].rows.filter { it["items"][0].text("name") == "架空の一般入院基本料" }.associate { it.text("departmentName") to it["days"].texts("date") }
        assertEquals(mapOf<String?, List<String?>>("内科" to listOf("2026-06-15", "2026-06-16"), "外科" to listOf("2026-06-17")), departments)
    }

    @Test
    fun `BR-187 室料差額の単価を変えても過去は変わらず、削除してから取り込むと新しい単価になる`(): Unit = with(InpatientScene(this)) {
        val patient = clinic.patient()
        val room = privateRoom("5000")
        val stay = admit(patient, room = room)
        consent(patient, stay, room)
        night("2026-06-16")
        night("2026-06-17")
        at("2026-06-17T10:00")
        val lower = clinic.admissionInput(doctor, "2026-06-15", "wardId" to ward, "roomId" to room, "roomCharge" to "4000")
        clerk.mutate("updateHospitalization", "id" to stay, "input" to lower, select = "hospitalization { id }")
        import(stay, "2026-06-15", "2026-06-16")
        assertEquals("11000", calendar(stay).text("privateAmount"), "取り込み直しても、前の単価のまま")
        clerk.mutate("removeCalendarItems", "calculationItemIds" to listOf(calendar(stay).itemId("架空の差額ベッド")), select = "totalPoints")
        import(stay, "2026-06-15", "2026-06-16")
        assertEquals("8800", calendar(stay).text("privateAmount"))
    }

    @Test
    fun `BR-187 FR-106 病室の差額が変わると、同意を取り直した後の、変わった日からの分だけが新しい単価になる`(): Unit = with(InpatientScene(this)) {
        val patient = clinic.patient()
        val room = privateRoom("5000")
        val stay = admit(patient, room = room)
        consent(patient, stay, room)
        night("2026-06-16")
        at("2026-06-16T10:00")
        val change = mapOf("name" to "個室", "bedCount" to 1, "areaPerBed" to "12.5", "roomCharge" to "6000")
        val new = clerk.mutate("changeRoom", "roomId" to room, "effectiveFrom" to "2026-06-16", "input" to change, select = "id").recordId
        night("2026-06-17")
        assertContains(calendar(stay).messages("2026-06-16").joinToString(), "室料差額の同意がない")
        at("2026-06-17T10:00")
        consent(patient, stay, new)
        night("2026-06-18")
        assertEquals(listOf("5500.00" to listOf("2026-06-15"), "6600.00" to listOf("2026-06-17")), calendar(stay)["rows"].rows.filter { it["items"][0].text("name") == "架空の差額ベッド" }.map { it["items"][0]["item"].text("unitPrice") to it["days"].rows.map { day -> day.text("date") } })
    }

    @Test
    fun `BR-188 FR-093 だれがいつ何を変え、何点の差が出たかを見られる`(): Unit = with(InpatientScene(this)) {
        val stay = stayOfTwoDays()
        at("2026-06-17T11:00")
        clerk.mutate("changeCalendarCounts", "calculationUnitId" to calendar(stay).unitId("架空の処置"), "counts" to listOf(mapOf("date" to "2026-06-15", "count" to 3)), select = "totalPoints")
        val revisions = clerk.query("costCalendarRevisions", "calendarId" to calendarId(stay), select = "staffName revision { editedAt trigger pointDifference snapshot }").rows
        assertEquals(listOf<String?>("編集", "自動取り込み", "自動取り込み"), revisions.map { it["revision"].text("trigger") })
        val latest = revisions.first()
        assertEquals(140, latest["revision"]["pointDifference"].asInt())
        assertEquals("2026-06-17T11:00+09:00", latest["revision"].text("editedAt"))
        assertContains(latest["revision"].text("snapshot")!!, "架空の処置")
        assertTrue(latest.text("staffName") != null && revisions.last().text("staffName") == null, "自動の取り込みには、操作者がいない")
    }

    @Test
    fun `BR-189 入院の保険組合せがない日は、自費として計算する`(): Unit = with(InpatientScene(this)) {
        val patient = clinic.patient()
        val stay = admit(patient)
        night("2026-06-16")
        clinic.insurance(patient, 3, "validFrom" to "2026-06-16")
        clerk.mutate("setHospitalizationInsurance", "hospitalizationId" to stay, "insuranceCombinationId" to clinic.combination(patient, "協会", "2026-06-16"), "startDate" to "2026-06-16", select = "hospitalization { id }")
        night("2026-06-17")
        val charges = calendar(stay)["charges"].rows.associate { it.text("insuranceName") to it.text("insuranceAmount") }
        assertEquals(mapOf<String?, String?>("自費" to "10000", "協会" to "3000"), charges)
        assertContains(calendar(stay).messages("2026-06-15").joinToString(), "自費として計算しています")
    }

    @Test
    fun `UC-065 変更を断ったときは、前に保存した内容のまま`(): Unit = with(InpatientScene(this)) {
        val stay = stayOfTwoDays()
        val before = calendar(stay)
        val changes = listOf(mapOf("calculationUnitId" to before.unitId("架空の処置"), "count" to 9))
        val refusal = clerk.refused("editCalendarDay", "calendarId" to calendarId(stay), "date" to "2026-06-15", "changes" to changes, "additions" to listOf(mapOf("items" to listOf(mapOf("procedureCode" to "999")))), select = "date")
        assertContains(refusal.reasons.single(), "使えない項目です")
        assertEquals(before, calendar(stay))
    }

    @Test
    fun `NFR-011 UC-065 ほかの医療機関のカレンダーは、見ることも変えることもできない`(): Unit = with(InpatientScene(this)) {
        val stay = stayOfTwoDays()
        val id = calendarId(stay)
        val unit = calendar(stay).unitId("架空の処置")
        val stranger = clinic("架空の別の病院").admin
        assertEquals("NOT_FOUND", stranger.refusedQuery("costCalendarDay", "calendarId" to id, "date" to "2026-06-15", select = "date").code)
        assertEquals("NOT_FOUND", stranger.refusedQuery("costCalendarRevisions", "calendarId" to id, select = "staffName").code)
        assertEquals("NOT_FOUND", stranger.refused("changeCalendarRow", "change" to mapOf("calculationUnitId" to unit), select = "totalPoints").code)
        assertEquals("NOT_FOUND", stranger.refused("lockCostCalendar", "id" to id, select = "id").code)
    }
}
