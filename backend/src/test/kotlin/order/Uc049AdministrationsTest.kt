package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.medicine
import com.sunlightjetrans.kurasecon.medi.Refusal
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** 薬は、すべて架空のもの */
class Uc049AdministrationsTest : KuraseconTest() {
    private val select = "task { id } order { id status } status isOverdue performerName record { performedAt verifiedByBarcode comment }"

    private inner class Scene {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val nurse = clinic.staff(occupation = "看護師")
        val patient = clinic.patient()
        val stay = clinic.admit(patient, doctor)
        private val masters = Masters.register(clinic.admin, "2026-06-01", "medicines" to listOf(medicine("1", form = "注射"), medicine("2", form = "注射")))
        val medicine = clinic.medicine("1", "架空の注射薬", form = "注射", unit = "mL")
        val wristband = clinic.print("リストバンド", patient).single()
        fun inject(vararg times: String, days: Int = 1, medicineId: Long = medicine) = clinic.inject(doctor, stay, medicineId, *times, days = days)
        fun tasks(date: String = "2026-06-15") = nurse.query("scheduledTasks", "from" to date, select = select).rows
        fun task(order: Long, date: String = "2026-06-15") = tasks(date).first { it["order"].recordId == order }["task"].recordId
        fun label(task: Long, vararg more: Pair<String, Any?>) = clinic.print("注射ラベル", patient, "taskIds" to listOf(task), *more).single()
        fun authenticate(user: User = nurse) = user.mutate("verifyPerformer", "password" to PASSWORD).asString()
        fun administer(task: Long, label: String, band: String = wristband) = nurse.mutate("administer", "taskId" to task, "wristbandCode" to band, "labelCode" to label, select = select)
        fun refuse(task: Long, label: String, band: String = wristband): Refusal = nurse.refused("administer", "taskId" to task, "wristbandCode" to band, "labelCode" to label, select = select)
        fun manual(vararg more: Pair<String, Any?>) = mapOf("patientNumber" to "P1", "rpNumber" to 1, "reason" to "架空の読取機の故障") + more
        fun status(order: Long, date: String = "2026-06-15") = tasks(date).first { it["order"].recordId == order }.text("status")
    }

    @Test
    fun `BR-123 UC-049 本人のパスワード、リストバンド、注射ラベルを確かめて、実施を記録する`(): Unit = with(Scene()) {
        val task = task(inject())
        val label = label(task)
        assertEquals("2026-06-15T09:05+09:00", authenticate())
        nurse.query("verifyAdministration", "taskId" to task, "wristbandCode" to wristband, select = select)
        assertEquals("未投与", nurse.query("verifyAdministration", "taskId" to task, "wristbandCode" to wristband, "labelCode" to label, select = select).text("status"), "確かめるだけでは記録しない")
        val done = administer(task, label)
        assertEquals(listOf<String?>("実施済", "架空 職員2"), listOf(done.text("status"), done.text("performerName")))
        assertEquals("2026-06-15T09:00+09:00" to true, done["record"].text("performedAt") to done["record"]["verifiedByBarcode"].asBoolean())
        assertContains(refuse(task, label).reasons.single(), "すでに")
    }

    @Test
    fun `BR-124 UC-049 A2 実施者の認証は 5 分で失効し、入力し直すまで記録できない`(): Unit = with(Scene()) {
        val task = task(inject())
        val label = label(task)
        assertRule("BR-124", refuse(task, label))
        nurse.refused("verifyPerformer", "password" to "Machigai-2026")
        assertRule("BR-124", refuse(task, label))
        authenticate(doctor)
        assertRule("BR-124", refuse(task, label))
        authenticate()
        at("2026-06-15T09:05")
        assertRule("BR-124", nurse.refusedQuery("verifyAdministration", "taskId" to task, "wristbandCode" to wristband, select = select))
        assertRule("BR-124", refuse(task, label))
        authenticate()
        at("2026-06-15T09:09")
        assertEquals("実施済", administer(task, label).text("status"))
    }

    @Test
    fun `BR-123 UC-049 A3 患者、薬剤、日付、時間のどれかが違えば、記録できない`(): Unit = with(Scene()) {
        val order = inject("09:00", "18:00", days = 2)
        val task = task(order)
        val other = clinic.patient()
        clinic.admit(other, doctor)
        val otherBand = clinic.print("リストバンド", other).single()
        val otherMedicine = label(task(inject(medicineId = clinic.medicine("2", "別の架空の注射薬", form = "注射", unit = "mL"))))
        val tomorrow = label(task(order, "2026-06-16"), "date" to "2026-06-16")
        val evening = label(tasks().filter { it["order"].recordId == order }[1]["task"].recordId)
        val label = label(task)
        authenticate()
        fun assertMismatch(word: String, refusal: Refusal) {
            assertRule("BR-123", refusal)
            assertContains(refusal.reasons.single(), "${word}が一致しません")
        }
        assertMismatch("患者", refuse(task, label, otherBand))
        assertMismatch("薬剤", refuse(task, otherMedicine))
        assertMismatch("日付", refuse(task, tomorrow))
        assertMismatch("時間", refuse(task, evening))
        assertMismatch("日付", refuse(task(order, "2026-06-16"), tomorrow))
        assertContains(refuse(task, wristband).reasons.single(), "注射ラベル")
        assertContains(refuse(task, label, label).reasons.single(), "リストバンド")
        assertEquals("未投与", status(order))
        administer(task, label)
    }

    @Test
    fun `BR-122 UC-049 A4 中止した投与のラベルは期限切れになり、残った投与のラベルは使える`(): Unit = with(Scene()) {
        val order = inject(days = 3)
        val label = label(task(order))
        val stopped = label(task(order, "2026-06-17"), "date" to "2026-06-17")
        nurse.mutate("discontinueOrder", "id" to order, "from" to "2026-06-17", select = "order { id }")
        doctor.mutate("approveOrders", "ids" to listOf(order), select = "order { id }")
        authenticate()
        assertRule("BR-122", refuse(task(order), stopped))
        administer(task(order), label)
    }

    @Test
    fun `UC-049 有効でないオーダーと、変更で取り消したオーダーの投与は、実施できない`(): Unit = with(Scene()) {
        val order = inject()
        val task = task(order)
        val label = label(task)
        doctor.mutate("changeInjection", "id" to order, "change" to emptyMap<String, Any?>(), "input" to clinic.injectionInput(medicine, dose = 200), select = "order { id }")
        authenticate()
        assertContains(refuse(task, label).reasons.single(), "取消済")
        val new = tasks().single()["task"].recordId
        assertContains(refuse(new, label(new)).reasons.single(), "未受諾")
    }

    @Test
    fun `BR-128 BR-129 UC-049 A1 スキャンできないときは、番号と理由を手で入れて実施し、時刻も変えられる`(): Unit = with(Scene()) {
        val order = inject()
        val task = task(order)
        at("2026-06-15T10:00")
        fun refuse(vararg more: Pair<String, Any?>) = nurse.refused("administerManually", "taskId" to task, "input" to manual(*more), select = select)
        assertRule("BR-124", refuse())
        authenticate()
        assertRule("BR-128", refuse("patientNumber" to "P"))
        refuse("rpNumber" to 2)
        assertRule("BR-129", refuse("reason" to " "))
        assertRule("BR-128", refuse("performedAt" to "2026-06-15T10:01:00+09:00"))
        assertRule("BR-123", refuse("performedAt" to "2026-06-14T09:00:00+09:00"))
        val done = nurse.mutate("administerManually", "taskId" to task, "input" to manual("performedAt" to "2026-06-15T09:10:00+09:00"), select = select)
        val record = done["record"]
        assertEquals(listOf<String?>("2026-06-15T09:10+09:00", "false", "架空の読取機の故障"), listOf(record.text("performedAt"), record["verifiedByBarcode"].toString(), record.text("comment")))
    }

    @Test
    fun `BR-125 実施の記録があるときだけ、その日の費用に計上される`(): Unit = with(Scene()) {
        val outpatient = clinic.patient()
        val session = clinic.session(outpatient, doctor)
        fun order(): Long = doctor.mutate("orderInjection", "header" to mapOf("sessionId" to session, "acceptsWarnings" to true), "input" to clinic.injectionInput(medicine), select = "order { id }")["order"].recordId
            .also { clinic.admin.mutate("acceptOrders", "ids" to listOf(it), select = "order { id }") }
        val performed = order()
        order()
        doctor.mutate("openOutpatientRecord", "sessionId" to session, select = "session { id }")
        doctor.mutate("saveOutpatientRecord", "sessionId" to session, "input" to mapOf("content" to "架空の主訴", "format" to "SOAP"), select = "id")
        doctor.mutate("finishConsultation", "sessionId" to session, select = "session { id }")
        drainQueue()
        val request = clinic.admin.query("costSyncRequests", "patientId" to outpatient, select = "id").rows.single().recordId
        fun invocations() = clinic.admin.query("costInvocations", "costSyncRequestId" to request, select = "sourceKind serviceDate").rows
        assertEquals(0, invocations().size)
        authenticate()
        nurse.mutate("administerManually", "taskId" to task(performed), "input" to manual("patientNumber" to "P2"), select = select)
        drainQueue()
        assertEquals("実施記録" to "2026-06-15", invocations().single().let { it.text("sourceKind") to it.text("serviceDate") })
    }

    @Test
    fun `BR-126 予定時刻から病院の決めた時間を過ぎた投与に、予定超過の印を付ける`(): Unit = with(Scene()) {
        val order = inject("09:00", "18:00")
        fun marks() = tasks().filter { it["order"].recordId == order }.map { it["isOverdue"].asBoolean() }
        at("2026-06-15T10:01")
        assertEquals(listOf(false, false), marks(), "病院が時間を決めるまでは、日が過ぎたものだけに付ける")
        clinic.admin.mutate("updateMedicalInstitution", "input" to institutionInput("991", "架空病院") + ("overdueAfterMinutes" to 60), select = "id")
        assertEquals(listOf(true, false), marks())
        at("2026-06-15T10:00")
        assertEquals(listOf(false, false), marks())
        authenticate()
        nurse.mutate("administerManually", "taskId" to task(order), "input" to manual(), select = select)
        at("2026-06-16T00:30")
        assertEquals(listOf(false, true), marks())
    }

    @Test
    fun `BR-127 リストバンドかベッドネームを読み取ると、その患者の認証画面が開く`(): Unit = with(Scene()) {
        val order = inject()
        for (code in listOf(wristband, clinic.print("ベッドネーム", patient).single())) {
            val opened = nurse.query("patientByWristband", "code" to code, select = "patient { patientNumber } performerVerifiedUntil tasks { order { id } }")
            assertEquals("P1", opened["patient"].text("patientNumber"))
            assertEquals(listOf<String?>("$order"), opened["tasks"].rows.map { it["order"] }.flatMap { listOf(it.text("id")) })
            assertNull(opened.text("performerVerifiedUntil"))
        }
        nurse.refusedQuery("patientByWristband", "code" to label(task(order)), select = "patient { id }")
        authenticate()
        assertEquals("2026-06-15T09:05+09:00", nurse.query("patientByWristband", "code" to wristband, select = "performerVerifiedUntil").text("performerVerifiedUntil"))
    }

    @Test
    fun `BR-118 BR-119 BR-120 何日か実施した後は、編集も取消もできず、最後の実施日の翌日からだけ中止できる`(): Unit = with(Scene()) {
        val order = inject(days = 4)
        for (day in 15..16) {
            at("2026-06-${day}T09:00")
            authenticate()
            nurse.mutate("administerManually", "taskId" to task(order, "2026-06-$day"), "input" to manual(), select = select)
        }
        val change = arrayOf("id" to order, "change" to emptyMap<String, Any?>(), "input" to clinic.injectionInput(medicine))
        assertRule("BR-118", doctor.refused("changeInjection", *change, select = "order { id }"))
        assertRule("BR-119", doctor.refused("cancelOrder", "id" to order, "reason" to "架空の理由", select = "order { id }"))
        assertRule("BR-120", doctor.refused("discontinueOrder", "id" to order, "from" to "2026-06-16", select = "order { id }"))
        assertEquals("2026-06-16", doctor.mutate("discontinueOrder", "id" to order, "from" to "2026-06-17", select = "order { endDate }")["order"].text("endDate"))
        assertEquals(0, tasks("2026-06-17").size)
    }

    @Test
    fun `UC-049 ほかの医療機関の投与は、見ることも実施することもできない`(): Unit = with(Scene()) {
        val task = task(inject())
        val label = label(task)
        val stranger = clinic("別の架空病院").staff(occupation = "看護師")
        authenticate(stranger)
        assertEquals("NOT_FOUND", stranger.refused("administer", "taskId" to task, "wristbandCode" to wristband, "labelCode" to label, select = select).code)
        assertEquals("NOT_FOUND", stranger.refused("administerManually", "taskId" to task, "input" to manual(), select = select).code)
        stranger.refusedQuery("patientByWristband", "code" to wristband, select = "patient { id }")
        assertEquals(emptyList(), stranger.query("scheduledTasks", "from" to "2026-06-15", select = "status").texts("status"))
    }
}
