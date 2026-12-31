package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.TestApp
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 点数と薬価は、すべて架空の値。食事の 1 食の金額は、C-035 の値（2026-06-01 から） */
class Uc064InpatientCostsTest : KuraseconTest() {
    @Test
    fun `UC-064 毎日 3 時に、前の日のオーダー、実施、病棟の設定から費用を求めて、カレンダーに書き込む`(): Unit = with(InpatientScene(this)) {
        fees()
        standard("架空加算")
        val patient = clinic.patient()
        clinic.insurance(patient)
        val stay = admit(patient)
        treat(stay, "6")
        meal(stay)
        at("2026-06-16T02:59")
        runSchedules()
        assertEquals(emptyList(), calendar(stay).names(), "3 時になるまでは取り込まない")
        night("2026-06-16")
        val view = calendar(stay)
        assertEquals(setOf("架空の一般入院基本料", "架空の入院料加算", "架空の処置", "食事（Ⅱ）"), view.names("2026-06-15").toSet())
        assertEquals(1030, view.row("架空の入院料加算")["unit"]["points"].asInt(), "加算は、入院料と一緒に計算する")
        assertEquals("true" to "協会", view.row("架空の一般入院基本料").let { it["unit"].text("isAutoCalculated") to it.text("insuranceName") })
        assertEquals("1100" to "1788", view.text("totalPoints") to view.text("mealAmount"))
        assertEquals(emptyList(), view["missingDates"].rows)
        val sync = clerk.query("inpatientCostSyncs", "date" to "2026-06-15", select = "status request { trigger }").rows.single()
        assertEquals("完了" to "毎日未明", sync.text("status") to sync["request"].text("trigger"))
        night("2026-06-17")
        assertEquals(mapOf("15" to 1, "16" to 1), calendar(stay).days("架空の一般入院基本料"), "同じ費用は、一つの行に日ごとの回数で並ぶ")
        assertEquals(2, calendar(stay).row("架空の一般入院基本料")["unit"]["times"].asInt())
    }

    @Test
    fun `UC-064 同じ日の分を二度始めても、費用は重ならない`(): Unit = with(InpatientScene(this)) {
        val stay = admit(clinic.patient())
        treat(stay, "6")
        night("2026-06-16")
        at("2026-06-16T10:00")
        runSchedules()
        assertEquals(mapOf("15" to 1), calendar(stay).days("架空の処置"))
        assertEquals(mapOf("15" to 1), calendar(stay).days("架空の一般入院基本料"))
    }

    @Test
    fun `UC-064 月が変わると、新しい月のカレンダーに書き込む`(): Unit = with(InpatientScene(this)) {
        val stay = admit(clinic.patient())
        night("2026-07-01")
        night("2026-07-02")
        assertEquals(mapOf("30" to 1), calendar(stay).days("架空の一般入院基本料"))
        assertEquals(mapOf("01" to 1), calendar(stay, "2026-07").days("架空の一般入院基本料"))
        assertEquals((15..29).map { "2026-06-$it" }, calendar(stay)["missingDates"].rows.map { it.asString() }, "止まっていた間の日は、取り込んでいない日として示す")
    }

    @Test
    fun `UC-064 A1 取り込みに失敗すると、カレンダーを変えずに失敗を記録し、手動で取り込み直せる`(): Unit = with(DpcScene(this)) {
        val patient = clinic.patient()
        val stay = admit(patient)
        disease(patient, "1", "医療資源を最も投入")
        treat(stay, "6")
        decide(stay)
        val calendar = clerk.query("costCalendars", "hospitalizationId" to stay, select = "id").rows.single().recordId
        fun view() = clerk.query("costCalendar", "id" to calendar, select = CALENDAR)
        // 係数のない日にするため、病院の係数を消す
        TestApp.empty("dpc_hospital_coefficient")
        at("2026-06-16T03:00")
        runSchedules()
        val failed = clerk.query("inpatientCostSyncs", "date" to "2026-06-15", "status" to "失敗", select = "patient { patientNumber } status").rows.single()
        assertEquals("P1", failed["patient"].text("patientNumber"))
        assertEquals(emptyList(), view()["rows"].rows)
        val problem = view()["problems"].rows.single()
        assertEquals("赤（確定できない）", problem.text("severity"))
        assertContains(problem.text("message")!!, "手動で取り込み直してください")
        clerk.mutate(
            "registerDpcHospitalCoefficient", "effectiveFrom" to "2026-04-01",
            "input" to mapOf("basic" to "1.0000", "function1" to "0.2000", "function2" to "0.0500", "emergency" to "0.0100", "transition" to "-0.0050"), select = "total",
        )
        clerk.mutate("importInpatientCosts", "hospitalizationId" to stay, "from" to "2026-06-15", "to" to "2026-06-15", select = "id")
        assertEquals(listOf("架空の検査"), view()["rows"].rows.flatMap { it["items"].rows }.map { it.text("name")!! })
        assertEquals(emptyList(), clerk.query("inpatientCostSyncs", "date" to "2026-06-15", "status" to "失敗", select = "status").rows)
        assertTrue(view()["problems"].rows.none { "手動で取り込み直してください" in it.text("message")!! })
    }

    @Test
    fun `UC-064 A2 同じ日に入院が二つあると、病棟の費用を競合にして、医事課が選んだ入院にだけ計上する`(): Unit = with(InpatientScene(this)) {
        val patient = clinic.patient()
        val first = admit(patient, "2026-06-14")
        treat(first, "6")
        at("2026-06-15T10:00")
        clerk.mutate("completeDischarge", "hospitalizationId" to first, "dischargeDestination" to "家庭", select = "hospitalization { id }")
        val second = admit(patient, "2026-06-15")
        night("2026-06-16")
        val conflicts = clerk.query("openInpatientCostConflicts", select = "conflict { id reason } hospitalizationId serviceDate").rows
        assertEquals(setOf(first, second), conflicts.map { it["hospitalizationId"].asLong() }.toSet())
        assertEquals(setOf<String?>("入院の重複"), conflicts.map { it["conflict"].text("reason") }.toSet())
        assertEquals(listOf("架空の処置"), calendar(first).names(), "オーダーの費用は、オーダーを出した入院に計上できる")
        assertEquals(emptyList(), calendar(second).names())
        assertContains(calendar(second).messages().joinToString(), "同じ日に入院が二つあります")
        fun resolve(stay: Long, how: String) = arrayOf<Pair<String, Any?>>("conflictId" to conflicts.first { it["hospitalizationId"].asLong() == stay }["conflict"].recordId, "resolution" to how)
        clerk.mutate("resolveInpatientCostConflict", *resolve(second, "会計に取り込む"), select = "totalPoints")
        assertEquals(mapOf("15" to 1), calendar(second).days("架空の一般入院基本料"))
        assertContains(clerk.refused("resolveInpatientCostConflict", *resolve(first, "会計に取り込む"), select = "totalPoints").reasons.single(), "もう一つの入院")
        clerk.mutate("resolveInpatientCostConflict", *resolve(first, "取り込まない"), select = "totalPoints")
        assertEquals(listOf("架空の処置"), calendar(first).names())
        assertEquals(0, clerk.query("openInpatientCostConflicts", select = "serviceDate").size())
    }

    @Test
    fun `UC-064 A3 カレンダーがロックされていると、カレンダーを変えない`(): Unit = with(InpatientScene(this)) {
        val stay = admit(clinic.patient())
        treat(stay, "6")
        night("2026-06-16")
        clerk.mutate("lockCostCalendar", "id" to calendarId(stay), select = "isLocked")
        treat(stay, "7", on = "2026-06-15")
        drainQueue()
        val before = calendar(stay)
        night("2026-06-17")
        for (part in listOf("rows", "conflicts", "problems", "totalPoints")) assertEquals(before[part], calendar(stay)[part])
        assertEquals(listOf("2026-06-16"), calendar(stay)["missingDates"].rows.map { it.asString() })
        assertContains(clerk.refused("importInpatientCosts", "hospitalizationId" to stay, select = "id").reasons.single(), "ロックされています")
        assertEquals("失敗", clerk.query("inpatientCostSyncs", "date" to "2026-06-16", select = "status").rows.single().text("status"), "取り込んでいない日として、後で見つけられる")
        clerk.mutate("unlockCostCalendar", "id" to calendarId(stay), select = "isLocked")
        import(stay, "2026-06-16", "2026-06-16")
        assertEquals(mapOf("15" to 1, "16" to 1), calendar(stay).days("架空の一般入院基本料"))
    }

    @Test
    fun `BR-178 取り込んだ後に変えたオーダーは反映されず、問題の報告にだけ示される`(): Unit = with(InpatientScene(this)) {
        val stay = admit(clinic.patient())
        val canceled = treat(stay, "6")
        val changed = treat(stay, "7")
        night("2026-06-16")
        at("2026-06-16T10:00")
        doctor.mutate("changeAccountingRequest", "id" to changed, "change" to mapOf("acceptsWarnings" to true), "input" to mapOf("items" to listOf(mapOf("procedureCode" to "16"))), select = "order { id }")
        doctor.mutate("cancelOrder", "id" to canceled, "reason" to "架空の理由", select = "order { id }")
        treat(stay, "17", on = "2026-06-15")
        drainQueue()
        val view = calendar(stay)
        assertEquals(setOf("架空の一般入院基本料", "架空の処置", "架空の検査"), view.names().toSet())
        val messages = view.messages("2026-06-15").joinToString()
        for (part in listOf("会計依頼のオーダーが変わっています", "会計依頼のオーダーが取り消されています", "取り込んだ後に増えた費用があります")) assertContains(messages, part)
        night("2026-06-17")
        assertEquals(mapOf("15" to 1), calendar(stay).days("架空の処置"))
        import(stay, "2026-06-15", "2026-06-15")
        assertEquals(setOf("架空の一般入院基本料", "架空のリハビリテーション料", "架空の計画書管理料"), calendar(stay).names("2026-06-15").toSet(), "手動で取り込み直すと反映される")
        assertTrue(calendar(stay).messages("2026-06-15").none { "BR-178" in it })
    }

    @Test
    fun `BR-179 処方は開始日の翌日に、すべての日数をまとめて取り込む`(): Unit = with(InpatientScene(this)) {
        val stay = admit(clinic.patient())
        prescribe(stay, days = 7, on = "2026-06-16")
        prescribe(stay, days = 120, on = "2026-06-17")
        night("2026-06-16")
        assertEquals(emptyMap(), calendar(stay).days("架空の薬1"))
        night("2026-06-17")
        assertEquals(mapOf("16" to 7), calendar(stay).days("架空の薬1"))
        // 16.50 円 × 3 錠 = 49.5 円。15 円を超えるので、10 円で割って五捨五超入する
        assertEquals(5, calendar(stay).row("架空の薬1")["unit"]["points"].asInt())
        night("2026-06-18")
        assertEquals(120, calendar(stay)["rows"].rows.filter { it["days"].rows.any { day -> day.text("date") == "2026-06-17" } && it["items"][0].text("name") == "架空の薬1" }.sumOf { it["unit"]["times"].asInt() })
    }

    @Test
    fun `BR-179 注射は、実施した日の分ずつ、毎日取り込む`(): Unit = with(InpatientScene(this)) {
        val stay = admit(clinic.patient())
        val order = inject(stay, "09:00", "18:00", days = 2)
        val first = administer(order)
        night("2026-06-16")
        assertEquals(mapOf("15" to 1), calendar(stay).days("架空の薬9"))
        assertContains(calendar(stay).messages("2026-06-15").joinToString(), "実施の記録がないものがあります（BR-125）")
        at("2026-06-16T10:00")
        repeat(2) { administer(order, date = "2026-06-16") }
        night("2026-06-17")
        assertEquals(3, calendar(stay)["rows"].rows.filter { it["items"][0].text("name") == "架空の薬9" }.sumOf { it["unit"]["times"].asInt() }, "実施した回数だけ計上する")
        nurse.mutate("cancelAdministration", "taskId" to first, "reason" to "架空の間違い", select = "status")
        drainQueue()
        assertContains(calendar(stay).messages().joinToString(), "注射の実施が取り消されています")
    }

    @Test
    fun `BR-179 検査は、部門で実施した日の翌日に取り込む`(): Unit = with(InpatientScene(this)) {
        val stay = admit(clinic.patient())
        val order = test(stay)
        night("2026-06-16")
        assertEquals(listOf("架空の一般入院基本料"), calendar(stay).names())
        assertContains(calendar(stay).messages().joinToString(), "生体検査のオーダーに、部門の実施の記録がない")
        at("2026-06-16T10:00")
        clerk.mutate("receiveAtDepartment", "orderId" to order, select = "wardName")
        clerk.mutate("performAtDepartment", "orderId" to order, select = "wardName")
        night("2026-06-17")
        assertEquals(mapOf("16" to 1), calendar(stay).days("架空の検査"))
    }

    @Test
    fun `BR-179 リハビリは、療法士が記録した費用と単位数を、実施日の翌日に取り込む`(): Unit = with(InpatientScene(this)) {
        val patient = clinic.patient()
        val stay = admit(patient)
        val disease = doctor.mutate("registerPatientDisease", "patientId" to patient, "input" to mapOf("diseaseCode" to "1", "startDate" to "2026-06-15", "scope" to "入院"), select = "disease { id }")["disease"].recordId
        val input = mapOf("diseaseCategory" to "運動器", "patientDiseaseId" to disease, "startReason" to "手術日", "startDateForLimit" to "2026-06-15", "hasPt" to true)
        val order = accept(doctor.mutate("orderRehabilitation", "header" to header(stay), "input" to input, select = "order { id }")["order"].recordId)
        fun record(hour: Int, units: Int) = clinic.staff().mutate(
            "recordRehabilitation", "orderId" to order,
            "input" to mapOf("startedAt" to "2026-06-15T0$hour:00:00+09:00", "endedAt" to "2026-06-15T0$hour:40:00+09:00", "content" to "架空の訓練", "procedureCode" to "16", "units" to units), select = "therapistName",
        )
        record(7, 2)
        record(8, 1)
        night("2026-06-16")
        assertEquals(600, calendar(stay).row("架空のリハビリテーション料")["unit"]["points"].asInt())
        record(6, 1)
        drainQueue()
        assertContains(calendar(stay).messages().joinToString(), "記録では 4、カレンダーでは 3")
    }

    @Test
    fun `BR-180 食事の期間を後から変えても、取り込んだ日の食事は増えも減りもしない`(): Unit = with(InpatientScene(this)) {
        fees()
        val stay = admit(clinic.patient())
        val order = meal(stay)
        night("2026-06-16")
        night("2026-06-17")
        assertEquals(mapOf("15" to 3, "16" to 3), calendar(stay).days("食事（Ⅱ）"))
        at("2026-06-17T10:00")
        val shorter = clinic.mealInput("endDate" to "2026-06-15", "endTiming" to "夕")
        doctor.mutate("changeMeal", "id" to order, "change" to mapOf("acceptsWarnings" to true), "input" to shorter, select = "order { id }")
        drainQueue()
        assertEquals(mapOf("15" to 3, "16" to 3), calendar(stay).days("食事（Ⅱ）"))
        assertContains(calendar(stay).messages("2026-06-16").joinToString(), "オーダーでは 0 食、カレンダーでは 3 食")
        night("2026-06-18")
        assertEquals(mapOf("15" to 3, "16" to 3), calendar(stay).days("食事（Ⅱ）"))
    }

    @Test
    fun `BR-181 地域包括ケアの入院料は、60 日目まで自動で算定し、超えると警告する`(): Unit = with(InpatientScene(this)) {
        val ward = clinic.ward("架空の包括ケア病棟", "地域包括ケア", "isCommunityCare" to true)
        at("2026-06-15T09:00")
        val stay = admit(clinic.patient(), "2026-04-17", ward)
        night("2026-06-16")
        assertEquals(mapOf("15" to 1), calendar(stay).days("架空の地域包括ケア入院料"), "4 月 17 日から数えて 60 日目")
        assertTrue(calendar(stay).messages("2026-06-15").none { "BR-181" in it })
        night("2026-06-17")
        assertEquals(mapOf("15" to 1), calendar(stay).days("架空の地域包括ケア入院料"))
        assertContains(calendar(stay).messages("2026-06-16").joinToString(), "61 日目")
    }

    @Test
    fun `BR-182 入院が 90 日を超えると特定入院基本料に切り替え、理由のある例外では切り替えない`(): Unit = with(InpatientScene(this)) {
        val long = admit(clinic.patient(), "2026-03-18")
        val exempt = admit(clinic.patient(), "2026-03-18", more = arrayOf("isOver90DaysExempt" to true, "over90DaysReason" to "架空の難病"))
        night("2026-06-16")
        night("2026-06-17")
        assertEquals(listOf("架空の一般入院基本料") to listOf("架空の特定入院基本料"), calendar(long).let { it.names("2026-06-15") to it.names("2026-06-16") })
        assertContains(calendar(long).messages("2026-06-16").joinToString(), "90 日を超えた")
        assertEquals(mapOf("15" to 1, "16" to 1), calendar(exempt).days("架空の一般入院基本料"))
        assertContains(calendar(exempt).messages("2026-06-16").joinToString(), "架空の難病")
    }

    @Test
    fun `BR-183 食事（Ⅰ）は 730 円、流動食は 665 円で、特別食と食堂を加算する`(): Unit = with(InpatientScene(this)) {
        fees()
        standard("食")
        standard("食堂", ward)
        val patient = clinic.patient()
        val special = admit(patient)
        val disease = doctor.mutate("registerPatientDisease", "patientId" to patient, "input" to mapOf("diseaseCode" to "1", "startDate" to "2026-06-15", "scope" to "入院"), select = "disease { id }")["disease"].recordId
        meal(special, "startTiming" to "昼", "dietItemId" to clinic.mealItem("治療食", "糖尿食"), "specialDietKind" to "治療食", "specialDietDiseaseId" to disease)
        val tube = admit(clinic.patient())
        meal(tube, "stapleItemId" to null, "tubeItemId" to clinic.mealItem("経管食", "市販の流動食"), "isOnlyTubeProduct" to true)
        night("2026-06-16")
        val view = calendar(special)
        assertEquals(listOf(mapOf("15" to 2), mapOf("15" to 2), mapOf("15" to 1)), listOf("食事（Ⅰ）", "特別食", "食堂").map { view.days(it) })
        assertEquals("${730 * 2 + 76 * 2 + 50}", view.text("mealAmount"))
        assertEquals("${665 * 3 + 50}", calendar(tube).text("mealAmount"))
        assertEquals("0" to "1000", view.row("食事（Ⅰ）").text("totalPoints") to view.text("totalPoints"), "食事の費用は、点数に入れない")
    }

    @Test
    fun `BR-183 FR-107 療養病棟の 65 歳以上は生活療養で計算し、転棟した日は転棟先の病棟ですべての食事を計算する`(): Unit = with(InpatientScene(this)) {
        fees()
        standard("食")
        val care = clinic.ward("架空の療養病棟", "療養")
        val stay = admit(clinic.patient(birthDate = "1950-04-01"))
        meal(stay)
        at("2026-06-16T18:30")
        move(stay, care, "2026-06-16T18:00:00+09:00")
        night("2026-06-16")
        night("2026-06-17")
        val view = calendar(stay)
        assertEquals(mapOf("15" to 3) to mapOf("16" to 3), view.days("食事（Ⅰ）") to view.days("生活療養（Ⅰ）"))
        assertEquals(mapOf("16" to 1), view.days("温度・照明・給水"))
    }

    @Test
    fun `BR-068 療養病棟の入院料は、ADL と医療区分の評価で決まる`(): Unit = with(InpatientScene(this)) {
        val care = clinic.ward("架空の療養病棟", "療養")
        val patient = clinic.patient()
        val stay = admit(patient, ward = care)
        night("2026-06-16")
        assertEquals(emptyList(), calendar(stay).names())
        assertContains(calendar(stay).messages("2026-06-15").joinToString(), "医療区分とADL 区分の評価がない")
        at("2026-06-16T10:00")
        evaluate(patient, medical = 3, adl = 2)
        night("2026-06-17")
        at("2026-06-17T10:00")
        evaluate(patient, medical = 1, adl = 1)
        night("2026-06-18")
        assertEquals(mapOf("16" to 1) to mapOf("17" to 1), calendar(stay).let { it.days("架空の療養入院基本料１") to it.days("架空の療養入院基本料２") })
    }

    @Test
    fun `BR-062 承認した記録があると、記録から求める費用を自動で算定する`(): Unit = with(InpatientScene(this)) {
        val stay = admit(clinic.patient())
        val type = clerk.mutate("addClinicalDocumentType", "name" to "架空の計画書", "sortOrder" to 50, select = "id").recordId
        doctor.mutate("addInpatientRecord", "hospitalizationId" to stay, "input" to mapOf("clinicalDocumentTypeId" to type, "content" to "架空の計画"), select = "record { status }")
        night("2026-06-16")
        assertEquals(mapOf("15" to 1), calendar(stay).days("架空の計画書管理料"))
        at("2026-06-16T10:00")
        doctor.mutate("addInpatientRecord", "hospitalizationId" to stay, "input" to mapOf("clinicalDocumentTypeId" to type, "content" to "架空の計画"), select = "record { status }")
        night("2026-06-17")
        assertEquals(mapOf("15" to 1), calendar(stay).days("架空の計画書管理料"), "月 1 回までの費用は、前の日の算定を数える")
    }

    @Test
    fun `BR-110 輸血のオーダーがあると、ルールで決めた費用を自動で算定する`(): Unit = with(InpatientScene(this)) {
        val stay = admit(clinic.patient())
        doctor.mutate("orderTransfusion", "header" to header(stay), "input" to mapOf("facilityMedicineId" to clinic.bloodProduct("9"), "units" to 1, "scheduledTime" to "09:00", "isBloodTypeConfirmed" to true), select = "order { id }")
        night("2026-06-16")
        assertEquals(mapOf("15" to 1), calendar(stay).days("架空の輸血料"))
    }

    @Test
    fun `FR-106 室料差額は、同意があるときだけ、病室ごとの額に税を足して毎日計上する`(): Unit = with(InpatientScene(this)) {
        val patient = clinic.patient()
        val room = privateRoom()
        val stay = admit(patient, room = room)
        night("2026-06-16")
        assertEquals("0", calendar(stay).text("privateAmount"))
        assertContains(calendar(stay).messages("2026-06-15").joinToString(), "室料差額の同意がない")
        at("2026-06-16T10:00")
        consent(patient, stay, room)
        night("2026-06-17")
        night("2026-06-18")
        assertEquals(mapOf("16" to 1, "17" to 1), calendar(stay).days("架空の差額ベッド"))
        assertEquals("11000", calendar(stay).text("privateAmount"))
    }

    @Test
    fun `FR-106 患者ごとに変えた室料差額を使い、同意した額を超えるときは計上しない`(): Unit = with(InpatientScene(this)) {
        val (lower, higher) = listOf("3000", "8000").map { charge ->
            val room = clinic.room(ward, "個室 $charge", "bedCount" to 1, "areaPerBed" to "12.5", "roomCharge" to "5000")
            val patient = clinic.patient()
            admit(patient, room = room, more = arrayOf("roomCharge" to charge)).also { consent(patient, it, room) }
        }
        night("2026-06-16")
        assertEquals("3300" to "0", calendar(lower).text("privateAmount") to calendar(higher).text("privateAmount"))
        assertContains(calendar(higher).messages().joinToString(), "同意した額を超える")
    }

    @Test
    fun `UC-064 手順 3 医師が承認していないオーダーは取り込まない`(): Unit = with(InpatientScene(this)) {
        val stay = admit(clinic.patient())
        treat(stay, "6", user = clerk)
        night("2026-06-16")
        assertEquals(listOf("架空の一般入院基本料"), calendar(stay).names())
        assertContains(calendar(stay).messages().joinToString(), "会計依頼のオーダーが「未承認」")
    }

    @Test
    fun `UC-064 手順 3 入院料に包括される費用は、点数に入れない`(): Unit = with(InpatientScene(this)) {
        val ward = clinic.ward("架空の包括ケア病棟", "地域包括ケア", "isCommunityCare" to true)
        val stay = admit(clinic.patient(), ward = ward)
        treat(stay, "7")
        night("2026-06-16")
        val item = calendar(stay).row("架空の検査")["items"].rows.single()
        assertEquals("入院料" to "true", item["item"].text("bundledBy") to item.text("isExcluded"))
        assertEquals("2000", calendar(stay).text("totalPoints"))
    }

    @Test
    fun `UC-063 UC-064 DPC の分類を決めると、点数に含まれる費用が包括になる`(): Unit = with(DpcScene(this)) {
        val patient = clinic.patient()
        val stay = admit(patient)
        disease(patient, "1", "医療資源を最も投入")
        treat(stay, "6", "5")
        at("2026-06-16T03:00")
        runSchedules()
        val calendar = clerk.query("costCalendars", "hospitalizationId" to stay, select = "id").rows.single().recordId
        fun view() = clerk.query("costCalendar", "id" to calendar, select = CALENDAR)
        assertEquals("1250", view().text("totalPoints"))
        assertContains(view()["problems"].rows.joinToString { it.text("message")!! }, "DPC の分類が決まっていない")
        decide(stay)
        drainQueue()
        assertEquals("1200", view().text("totalPoints"), "マスターで包括の対象外とした処置だけが出来高で残る")
        assertTrue(view()["problems"].rows.none { "DPC の分類" in it.text("message")!! })
    }

    @Test
    fun `UC-023 請求のないコストカレンダーは、取り込んだ費用ごと削除できる`(): Unit = with(InpatientScene(this)) {
        val stay = admit(clinic.patient())
        treat(stay, "6")
        night("2026-06-16")
        clerk.mutate("deleteCostCalendar", "id" to calendarId(stay))
        assertEquals(0, clerk.query("costCalendars", "hospitalizationId" to stay, select = "id").size())
    }

    @Test
    fun `NFR-011 UC-064 ほかの医療機関の費用は見えず、取り込みもできない`(): Unit = with(InpatientScene(this)) {
        val stay = admit(clinic.patient())
        treat(stay, "6")
        night("2026-06-16")
        val stranger = clinic("架空の別の病院").admin
        assertEquals("NOT_FOUND", stranger.refusedQuery("costCalendar", "id" to calendarId(stay), select = "totalPoints").code)
        assertEquals("NOT_FOUND", stranger.refused("importInpatientCosts", "hospitalizationId" to stay, select = "id").code)
        assertEquals(0, stranger.query("inpatientCostSyncs", "date" to "2026-06-15", select = "status").size())
    }
}
