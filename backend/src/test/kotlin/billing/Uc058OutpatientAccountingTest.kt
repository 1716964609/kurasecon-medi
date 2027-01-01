package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters.procedure
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.billing.OutpatientScene.Companion.rule
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

/** 点数、薬価、ルールは、すべて架空のもの */
class Uc058OutpatientAccountingTest : KuraseconTest() {
    private fun JsonNode.amounts() = listOf("totalPoints", "insuranceAmount", "privateAmount").map { text(it)!!.toBigDecimal().stripTrailingZeros().toPlainString() }
    private fun JsonNode.id() = this["accounting"].recordId

    @Test
    fun `UC-058 診察が終わると、オーダーを取り込んで基本診療料を算定し、点数と自己負担額を示す`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        clinic.insurance(patient)
        val session = visit(patient)
        val order = prescribe(session, rp(1))
        request(session, mapOf("procedureCode" to "6"))
        assertContains(refuse("openSessionAccounting", "sessionId" to session).reasons.single(), "診察が終わってから")
        finish(session)
        val view = accounting(session)
        assertEquals(setOf("架空の初診料", "架空の薬1", "架空の処置"), view.names().toSet())
        assertEquals("true", view.unit("架空の初診料")["unit"].text("isAutoCalculated"), "自動の算定には★を付ける")
        // 薬：16.50 円 × 3 錠 = 49.50 円 → 1 日 5 点 × 7 日。10 円未満は四捨五入（1,000 + 350 + 700 = 2,050 円の 3 割 = 615 円）
        assertEquals(listOf("5", "7"), view.unit("架空の薬1")["unit"].let { listOf(it.text("points"), it.text("times")) })
        assertEquals(order.toString(), view.unit("架空の薬1").text("orderId"))
        assertEquals(listOf("205", "620", "0"), view.amounts())
        assertEquals("未確定" to "true", view["accounting"].text("status") to view.text("canConfirm"))
        assertEquals(view.names(), act("openSessionAccounting", "sessionId" to session).names(), "会計を開いても、二重には取り込まない")
    }

    @Test
    fun `BR-485 同じ日に同じ診療科をもう一度受診すると、病名がなくても再診になる`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        finish(visit(patient))
        val second = visit(patient, "2026-06-15T15:00:00+09:00", "架空の二度目").also { finish(it) }
        val view = accounting(second)
        assertEquals("再診", view["accounting"].text("visitKind"))
        assertEquals(listOf("架空の再診料"), view.names())
        assertEquals(emptyList(), view.messages("青"))
        val next = visit(patient, "2026-06-16T10:00:00+09:00").also { finish(it) }
        assertEquals("初診", accounting(next)["accounting"].text("visitKind"), "次の日からは、病名で決める")
    }

    @Test
    fun `BR-504 減点の項目は同じ算定単位の点数から引き、引く元がなければ断る`(): Unit = with(OutpatientScene(this, extraProcedures = listOf(procedure("20", "架空の減点", 40, "400", "減点")))) {
        val session = visit(clinic.patient())
        request(session, mapOf("procedureCode" to "6"))
        finish(session)
        val view = accounting(session)
        val added = act("addCalculationItems", "calculationUnitId" to view.unit("架空の処置")["unit"].recordId, "items" to listOf(mapOf("procedureCode" to "20")))
        assertEquals("30", added.unit("架空の処置")["unit"].text("points"), "70 点から 40 点を引く")
        val refusal = refuse("addCalculationUnit", "sessionAccountingId" to view.id(), "input" to mapOf("items" to listOf(mapOf("procedureCode" to "20"))))
        assertRule("BR-504", refusal)
    }

    @Test
    fun `BR-485 前の受診の診察が終わっていなければ、再診にしない`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        visit(patient)
        val second = visit(patient, "2026-06-15T15:00:00+09:00", "架空の二度目").also { finish(it) }
        assertEquals("初診", accounting(second)["accounting"].text("visitKind"))
    }

    @Test
    fun `BR-485 同じ日に別の診療科を受診すると、区分は変えずに青の問題を出し、診療科のない医師は同じ診療科とみなす`(): Unit = with(OutpatientScene(this)) {
        val message = "同じ日に、別の診療科の受診があります。初診か再診かを確かめてください"
        fun doctorOf(department: String) = clinic.doctor(input = mapOf("departmentId" to clinic.department(department)))
        fun visit(patient: Long, doctor: User, hour: Int): Long = clinic.session(patient, doctor, "2026-06-15T$hour:00:00+09:00", "架空の目的$hour").also {
            doctor.mutate("openOutpatientRecord", "sessionId" to it, select = "session { id }")
            doctor.mutate("saveOutpatientRecord", "sessionId" to it, "input" to mapOf("content" to "架空の診療録"), select = "id")
            doctor.mutate("finishConsultation", "sessionId" to it, select = "session { id }")
            drainQueue()
        }
        val patient = clinic.patient()
        val internist = doctorOf("内科")
        val first = visit(patient, internist, 10)
        val other = accounting(visit(patient, doctorOf("架空の外科"), 11))
        assertEquals("初診" to listOf(message), other["accounting"].text("visitKind") to other.messages("青"))
        assertEquals(emptyList(), act("openSessionAccounting", "sessionId" to first).messages("青"), "先の受診には出さない")
        val again = accounting(visit(patient, internist, 12))
        assertEquals("再診" to emptyList<String>(), again["accounting"].text("visitKind") to again.messages("青"))
        val unknown = clinic.patient().also { visit(it, internist, 10) }
        assertEquals("再診", accounting(visit(unknown, doctor, 11))["accounting"].text("visitKind"))
    }

    @Test
    fun `BR-486 来院目的の初診と再診が会計と違えば青の問題を出し、職員が区分を選ぶと消える`(): Unit = with(OutpatientScene(this)) {
        val view = accounting(visit(clinic.patient(), purpose = "架空の再診").also { finish(it) })
        val message = "来院目的は「再診」ですが、会計は「初診」です。確かめてください"
        assertEquals(listOf(message), view.messages("青"))
        assertEquals(emptyList(), act("changeVisitKind", "sessionAccountingId" to view.id(), "visitKind" to "初診").messages("青"), "同じ区分を選んでも、確かめたことになる")
        for (purpose in listOf("架空の初診", "架空の初診と再診", "内科")) assertEquals(emptyList(), accounting(visit(clinic.patient(), purpose = purpose).also { finish(it) }).messages("青"), purpose)
    }

    @Test
    fun `UC-058 裏側の取り込みを待たずに会計を開いても、一度だけ取り込む`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        val session = visit(patient)
        request(session, mapOf("procedureCode" to "6"))
        doctor.mutate("saveOutpatientRecord", "sessionId" to session, "input" to mapOf("content" to "架空"), select = "id")
        doctor.mutate("finishConsultation", "sessionId" to session, select = "session { id }")
        assertEquals(2, act("openSessionAccounting", "sessionId" to session).items().size)
        drainQueue()
        assertEquals(2, accounting(session).items().size)
    }

    @Test
    fun `UC-058 未承認のオーダーは未取込として示し、処理するまで確定できない`(): Unit = with(OutpatientScene(this)) {
        val session = visit(clinic.patient())
        val staff = clinic.staff()
        val waiting = request(session, mapOf("procedureCode" to "6"), user = staff)
        val another = request(session, mapOf("procedureCode" to "7"), user = staff)
        finish(session)
        val view = accounting(session)
        assertEquals(listOf(waiting, another), view["unimportedOrders"].rows.map { it["orderId"].asLong() })
        assertEquals("false", view.text("canConfirm"))
        assertContains(refuse("handleOrderCost", "sessionAccountingId" to view.id(), "orderId" to waiting, "resolution" to "会計に取り込む").reasons.single(), "承認")
        doctor.mutate("approveOrders", "ids" to listOf(waiting), select = "order { id }")
        val imported = handle(view, waiting, "会計に取り込む")
        assertContains(imported.names(), "架空の処置")
        val done = handle(imported, another, "取り込まない")
        assertEquals(0 to "true", done["unimportedOrders"].size() to done.text("canConfirm"))
        assertFalse("架空の検査" in done.names())
    }

    @Test
    fun `UC-058 手で入れた項目と同じオーダーは、自動では取り込まず、重複として示す`(): Unit = with(OutpatientScene(this)) {
        val session = visit(clinic.patient())
        finish(session)
        val view = accounting(session)
        act("addCalculationUnit", "sessionAccountingId" to view.id(), "input" to mapOf("items" to listOf(mapOf("procedureCode" to "6"))))
        val order = request(session, mapOf("procedureCode" to "6"))
        val conflicted = act("reimportSessionAccounting", "sessionAccountingId" to view.id())
        assertEquals("手動入力との重複", conflicted["conflicts"].rows.single()["conflict"].text("reason"))
        assertEquals("false", conflicted.text("canConfirm"))
        assertEquals(1, conflicted.names().count { it == "架空の処置" })
        val declined = handle(conflicted, order, "取り込まない")
        assertEquals(listOf(0, 0), listOf(declined["conflicts"].size(), declined["unimportedOrders"].size()))
    }

    @Test
    fun `UC-058 問題は、赤、黄、青の順に示す`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        val service = clerk.mutate("registerNonInsuredService", "input" to mapOf("name" to "架空の費用", "priceWithTax" to "1100", "taxRate" to 10, "needsConsent" to true, "isPosted" to true), select = "id").recordId
        val session = visit(patient)
        request(session, mapOf("nonInsuredServiceId" to service))
        finish(session)
        val view = act("addCalculationUnit", "sessionAccountingId" to accounting(session).id(), "input" to mapOf("items" to listOf(mapOf("procedureCode" to "3"))))
        val severities = view["problems"].rows.map { it.text("severity")!!.first() }
        assertEquals(severities.sortedBy { "赤黄青".indexOf(it) }, severities)
        assertEquals(setOf('赤', '黄', '青'), severities.toSet())
        assertContains(view.messages("赤").single(), "同意がない")
        assertEquals("1100", view.amounts()[2])
    }

    @Test
    fun `UC-058 職員は、算定項目の追加、削除、移動、分割、統合ができ、そのたびに計算し直す`(): Unit = with(OutpatientScene(this)) {
        val session = visit(clinic.patient())
        finish(session)
        val opened = accounting(session)
        val added = act("addCalculationUnit", "sessionAccountingId" to opened.id(), "input" to mapOf("items" to listOf(mapOf("procedureCode" to "6", "quantity" to "2"), mapOf("procedureCode" to "7"))))
        assertEquals("295", added.text("totalPoints"))
        val split = act("splitCalculationItems", "calculationItemIds" to listOf(added.itemId("架空の検査")))
        assertEquals(3, split["units"].size())
        val moved = act("moveCalculationItems", "calculationItemIds" to listOf(split.itemId("架空の検査")), "calculationUnitId" to split.unit("架空の初診料")["unit"].recordId)
        assertEquals(2 to "155", moved["units"].size() to moved.unit("架空の初診料").text("totalPoints"))
        val apart = act("splitCalculationItems", "calculationItemIds" to listOf(moved.itemId("架空の検査")))
        assertTrue(refuse("mergeCalculationUnits", "calculationUnitIds" to listOf(apart.unit("架空の処置")["unit"].recordId, apart.unit("架空の検査")["unit"].recordId)).reasons.isNotEmpty(), "診療識別が違うものはまとめない")
        val merged = act("mergeCalculationUnits", "calculationUnitIds" to listOf(apart.unit("架空の初診料")["unit"].recordId, apart.unit("架空の検査")["unit"].recordId))
        assertEquals(2, merged["units"].size())
        val fewer = act("updateCalculationItem", "calculationItemId" to merged.itemId("架空の処置"), "quantity" to "1")
        assertEquals("225", fewer.text("totalPoints"))
        val removed = act("removeCalculationItems", "calculationItemIds" to listOf(fewer.itemId("架空の処置")))
        assertEquals(1 to "155", removed["units"].size() to removed.text("totalPoints"))
        val excluded = act("updateCalculationUnit", "calculationUnitId" to removed["units"][0]["unit"].recordId, "input" to mapOf("claimType" to "算定しない"))
        assertEquals("0", excluded.text("totalPoints"))
    }

    @Test
    fun `UC-058 A1 1 回の診察に 2 種類の保険があるとき、項目ごとに保険組合せを指定する`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        clinic.insurance(patient)
        clerk.mutate("registerAccidentInsurance", "patientId" to patient, "input" to mapOf("kind" to "短期給付", "accidentType" to "業務災害"), select = "id")
        val session = visit(patient)
        request(session, mapOf("procedureCode" to "6"), mapOf("procedureCode" to "7"))
        finish(session)
        val view = accounting(session)
        assertEquals(listOf("225", "680"), view.amounts().take(2))
        val both = act("splitCalculationItems", "calculationItemIds" to listOf(view.itemId("架空の処置")), "insuranceCombinationId" to clinic.combination(patient, "労災"))
        assertEquals(mapOf<String?, String?>("協会" to "155", "労災" to "70"), both["charges"].rows.associate { it.text("insuranceName") to it.text("points") })
        assertEquals(listOf("225", "470"), both.amounts().take(2), "労災の分には、自己負担がない")
        val other = clinic.patient()
        clinic.insurance(other)
        refuse("splitCalculationItems", "calculationItemIds" to listOf(both.itemId("架空の処置")), "insuranceCombinationId" to clinic.combination(other, "協会"))
    }

    @Test
    fun `BR-148 取り込み直すと、会計で足した項目は残り、同じ算定単位への削除と変更は元に戻る`(): Unit = with(OutpatientScene(this)) {
        val session = visit(clinic.patient())
        val order = prescribe(session, rp(1, 2))
        finish(session)
        val view = accounting(session)
        val unit = view.unit("架空の薬1")["unit"].recordId
        act("removeCalculationItems", "calculationItemIds" to listOf(view.itemId("架空の薬2")))
        act("updateCalculationUnit", "calculationUnitId" to unit, "input" to mapOf("times" to 3))
        act("addCalculationItems", "calculationUnitId" to unit, "items" to listOf(mapOf("medicineCode" to "3", "quantity" to "1")))
        val again = handle(view, order, "初期化して取り込み直す")
        val restored = again.unit("架空の薬1")
        assertEquals(listOf<String?>("架空の薬1", "架空の薬2", "架空の薬3"), restored["items"].rows.map { it.text("name") }.sortedBy { it })
        assertEquals("7", restored["unit"].text("times"))
        assertEquals(1, again.names().count { it == "架空の薬1" })
    }

    @Test
    fun `BR-148 UC-047 A5 取り込んだ後にオーダーが変わると示し、オーダーに合わせて取り込み直す`(): Unit = with(OutpatientScene(this)) {
        val session = visit(clinic.patient())
        val order = request(session, mapOf("procedureCode" to "6"))
        finish(session)
        at("2026-06-15T11:00")
        doctor.mutate("changeAccountingRequest", "id" to order, "change" to emptyMap<String, Any?>(), "input" to mapOf("items" to listOf(mapOf("procedureCode" to "7"))), select = "order { id }")
        drainQueue()
        val view = accounting(session)
        assertEquals("取り込み後のオーダー変更" to "false", view["conflicts"].rows.single().let { it["conflict"].text("reason") to it.text("isCanceled") })
        assertEquals("false", view.text("canConfirm"))
        assertContains(view.names(), "架空の処置")
        val updated = handle(view, order, "初期化して取り込み直す")
        assertEquals(setOf("架空の初診料", "架空の検査"), updated.names().toSet())
        assertEquals(0 to "true", updated["conflicts"].size() to updated.text("canConfirm"))
    }

    @Test
    fun `BR-149 承認した診療録がなければ赤、会計だけで足した項目は確認を促す`(): Unit = with(OutpatientScene(this)) {
        val session = visit(clinic.patient())
        finish(session)
        val added = act("addCalculationUnit", "sessionAccountingId" to accounting(session).id(), "input" to mapOf("items" to listOf(mapOf("procedureCode" to "6"))))
        assertTrue(added.messages("青").any { "架空の処置" in it && "診療録" in it })
        val staff = clinic.staff()
        staff.mutate("openOutpatientRecord", "sessionId" to session, select = "session { id }")
        staff.mutate("saveOutpatientRecord", "sessionId" to session, "input" to mapOf("content" to "職員の追記"), select = "id")
        drainQueue()
        val view = accounting(session)
        assertContains(view.messages("赤").single(), "診療録がありません")
        assertEquals("false", view.text("canConfirm"))
    }

    @Test
    fun `BR-150 取り込んだ後に取り消されたオーダーは、会計で手動で削除する`(): Unit = with(OutpatientScene(this)) {
        val session = visit(clinic.patient())
        val order = request(session, mapOf("procedureCode" to "6"))
        finish(session)
        at("2026-06-15T11:00")
        doctor.mutate("cancelOrder", "id" to order, "reason" to "架空の理由", select = "order { id }")
        drainQueue()
        val view = accounting(session)
        assertEquals("true", view["conflicts"].rows.single().text("isCanceled"))
        assertContains(view.names(), "架空の処置", "自動では消えない")
        for (resolution in listOf("初期化して取り込み直す", "変更を確認済み")) {
            assertRule("BR-150", refuse("handleOrderCost", "sessionAccountingId" to view.id(), "orderId" to order, "resolution" to resolution))
        }
        val removed = act("removeCalculationItems", "calculationItemIds" to listOf(view.itemId("架空の処置")))
        assertEquals(0 to "true", removed["conflicts"].size() to removed.text("canConfirm"))
    }

    @Test
    fun `BR-125 UC-058 注射は、実施の記録があるものだけを 1 回ずつ取り込む`(): Unit = with(OutpatientScene(this)) {
        val session = visit(clinic.patient())
        val order = inject(session, "09:00", "18:00")
        val (first, second) = tasks(order)
        finish(session)
        val before = accounting(session)
        assertFalse("架空の注射薬" in before.names().joinToString())
        assertEquals(listOf(order), before["unimportedOrders"].rows.map { it["orderId"].asLong() })
        assertRule("BR-125", refuse("handleOrderCost", "sessionAccountingId" to before.id(), "orderId" to order, "resolution" to "会計に取り込む"))
        administer(first)
        val half = accounting(session)
        // 16.50 円 × 100 = 1,650 円 → 165 点
        assertEquals(listOf("165"), half["units"].rows.filter { it["unit"].text("categoryCode") == "33" }.map { it["unit"].text("points") })
        assertEquals("false", half.text("canConfirm"), "残りの 1 回が、まだ実施もスキップもされていない")
        nurse.mutate("skipTask", "taskId" to second, "reason" to "架空の理由", select = "status")
        val done = accounting(session)
        assertEquals(0 to "true", done["unimportedOrders"].size() to done.text("canConfirm"))
        assertEquals(1, done["units"].rows.count { it["unit"].text("categoryCode") == "33" }, "スキップした回は費用にしない")
    }

    @Test
    fun `BR-150 UC-058 取り込んだ後に実施の記録が取り消されたら、会計で手動で削除する`(): Unit = with(OutpatientScene(this)) {
        val session = visit(clinic.patient())
        val order = inject(session)
        val task = tasks(order).single()
        administer(task)
        finish(session)
        val imported = accounting(session)
        assertEquals("true", imported.text("canConfirm"))
        nurse.mutate("cancelAdministration", "taskId" to task, "reason" to "架空の間違い", select = "status")
        drainQueue()
        val view = accounting(session)
        assertEquals(order, view["conflicts"].rows.single()["orderId"].asLong())
        val unit = view["units"].rows.single { it["unit"].text("categoryCode") == "33" }
        val removed = act("removeCalculationItems", "calculationItemIds" to unit["items"].rows.map { it["item"].recordId })
        assertEquals(listOf(0, 1), listOf(removed["conflicts"].size(), removed["unimportedOrders"].size()), "投与は、まだ行われていない状態に戻る")
        nurse.mutate("skipTask", "taskId" to task, "reason" to "架空の理由", select = "status")
        assertEquals("true", accounting(session).text("canConfirm"))
    }

    @Test
    fun `BR-151 赤の問題は解決済みにできず確定できない。黄と青は解決済みにできる`(): Unit = with(OutpatientScene(this)) {
        val session = visit(clinic.patient())
        finish(session)
        val view = act("addCalculationUnit", "sessionAccountingId" to accounting(session).id(), "input" to mapOf("items" to listOf(mapOf("procedureCode" to "3"))))
        assertTrue(view.messages("黄").isNotEmpty())
        assertEquals("true", view.text("canConfirm"), "黄は確定を妨げない")
        val yellow = view["problems"].rows.first { it.text("severity")!!.startsWith("黄") }.recordId
        clerk.mutate("dismissAccountingProblem", "id" to yellow, select = "id")
        val again = act("recalculateSessionAccounting", "sessionAccountingId" to view.id())
        assertEquals("true", again["problems"].rows.first { it.recordId == yellow }.text("isDismissed"), "同じ問題には、印が残る")
        val staff = clinic.staff()
        staff.mutate("openOutpatientRecord", "sessionId" to session, select = "session { id }")
        staff.mutate("saveOutpatientRecord", "sessionId" to session, "input" to mapOf("content" to "職員の追記"), select = "id")
        drainQueue()
        val red = accounting(session)["problems"].rows.first { it.text("severity")!!.startsWith("赤") }.recordId
        assertRule("BR-151", clerk.refused("dismissAccountingProblem", "id" to red, select = "id"))
    }

    @Test
    fun `BR-152 一つのルールで、条件を満たせば自動で算定し、満たさないのに算定していれば警告する`(): Unit = with(OutpatientScene(this)) {
        val child = visit(clinic.patient(birthDate = "2022-01-01"))
        finish(child)
        val young = accounting(child)
        assertEquals(listOf("架空の初診料", "架空の乳幼児加算"), young.unit("架空の初診料")["items"].rows.map { it.text("name") }, "前提となる行為と同じ算定単位に付く")
        assertEquals("130", young.text("totalPoints"))
        val without = act("removeCalculationItems", "calculationItemIds" to listOf(young.itemId("架空の乳幼児加算")))
        assertTrue(without.messages("青").any { "算定漏れ" in it && "架空の乳幼児加算" in it })

        val adult = visit(clinic.patient())
        finish(adult)
        val old = accounting(adult)
        assertFalse("架空の乳幼児加算" in old.names())
        val wrong = act("addCalculationItems", "calculationUnitId" to old.unit("架空の初診料")["unit"].recordId, "items" to listOf(mapOf("procedureCode" to "4")))
        assertTrue(wrong.messages("黄").any { "架空の乳幼児加算" in it && "年齢" in it })
    }

    @Test
    fun `BR-152 再診は、前の受診から続く病気があるときに算定し、職員が初診と再診を直せる`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        disease(patient, from = "2026-06-01")
        finish(visit(patient, "2026-06-15T10:00:00+09:00"))
        at("2026-06-16T09:00")
        val second = visit(patient, "2026-06-16T10:00:00+09:00")
        finish(second)
        val view = accounting(second)
        assertEquals("再診" to listOf("架空の再診料"), view["accounting"].text("visitKind") to view.names())
        val first = act("changeVisitKind", "sessionAccountingId" to view.id(), "visitKind" to "初診")
        assertEquals(listOf("架空の初診料"), first.names())
        assertEquals(emptyList(), act("changeVisitKind", "sessionAccountingId" to view.id(), "visitKind" to "なし").names())
    }

    @Test
    fun `BR-153 包括を判定してから点数を計算し、その点数から自己負担額を計算する`(): Unit = with(OutpatientScene(this) { listOf(rule(it, "6", "包括", "relatedProcedureCode" to "8"), rule(it, "7", "割合", "ratePercent" to 90)) }) {
        val patient = clinic.patient()
        clinic.insurance(patient)
        val session = visit(patient)
        request(session, mapOf("procedureCode" to "6"), mapOf("procedureCode" to "7"), mapOf("procedureCode" to "8"))
        finish(session)
        val view = accounting(session)
        val bundled = view.items().first { it.text("name") == "架空の処置" }
        assertEquals("手術" to "true", bundled["item"].text("bundledBy") to bundled.text("isExcluded"))
        // 55 点 × 90/100 = 49.5 → 50 点。初診 100 + 手術 1000 + 検査 50 = 1150 点、3 割 = 3,450 円
        assertEquals(listOf("1150", "3450"), view.amounts().take(2))
        val separate = act("updateCalculationUnit", "calculationUnitId" to view.unit("架空の処置")["unit"].recordId, "input" to mapOf("claimType" to "常に出来高"))
        assertEquals("1220", separate.text("totalPoints"))
    }

    @Test
    fun `BR-154 医療保険の負担割合が、公費の負担割合より大きいときだけ、公費の給付がある`(): Unit = with(OutpatientScene(this)) {
        val subsidy = clerk.mutate(
            "registerPublicSubsidy", "input" to mapOf(
                "name" to "架空の公費", "issuer" to "架空", "appliesToOutpatient" to true, "appliesToInpatient" to true, "validFrom" to "2026-04-01",
                "burdenRules" to listOf(mapOf("scope" to "外来", "calculationType" to "定率と上限", "burdenRate" to 2, "monthlyLimit" to "5000", "counterRounding" to "10円未満四捨五入", "claimRounding" to "1円未満四捨五入")),
            ), select = "subsidy { id }",
        )["subsidy"].recordId
        fun charge(rate: Int): JsonNode {
            val patient = clinic.patient()
            clinic.insurance(patient, rate)
            clerk.mutate("registerPatientSubsidy", "patientId" to patient, "input" to mapOf("publicSubsidyId" to subsidy, "payerNumber" to "99999997", "validFrom" to "2026-04-01"), select = "patientSubsidy { id }")
            val session = visit(patient)
            finish(session)
            val view = accounting(session)
            assertTrue(view.messages("青").any { "使える公費" in it })
            return act("updateCalculationUnit", "calculationUnitId" to view["units"][0]["unit"].recordId, "input" to mapOf("insuranceCombinationId" to clinic.combination(patient, "協会 + 架空の公費")))["charges"].rows.single()
        }
        // 医療費 1,000 円
        assertEquals("true" to 200, charge(3).let { it["subsidies"][0].text("hasBenefit") to it.text("amount")!!.toBigDecimal().toInt() })
        assertEquals("false" to 200, charge(2).let { it["subsidies"][0].text("hasBenefit") to it.text("amount")!!.toBigDecimal().toInt() })
        assertEquals("false" to 100, charge(1).let { it["subsidies"][0].text("hasBenefit") to it.text("amount")!!.toBigDecimal().toInt() })
    }

    @Test
    fun `UC-058 公費と限度額の月の上限は、同じ月の前の受診の負担と合わせて数える`(): Unit = with(OutpatientScene(this)) {
        clerk.mutate("updateCopaymentLimits", "effectiveFrom" to "2026-04-01", "rows" to listOf(mapOf("ageGroup" to "70歳未満", "incomeCategory" to "区分ウ", "baseAmount" to "500")), select = "id")
        val patient = clinic.patient()
        clinic.insurance(patient)
        clerk.mutate("saveCeilingAmount", "patientId" to patient, "input" to mapOf("incomeCategory" to "区分ウ", "validFrom" to "2026-04-01"), select = "id")
        val first = visit(patient)
        finish(first)
        assertEquals("300", accounting(first).amounts()[1])
        at("2026-06-16T09:00")
        val second = visit(patient, "2026-06-16T10:00:00+09:00")
        finish(second)
        assertEquals("200" to "true", accounting(second).let { it.amounts()[1] to it["charges"][0].text("isLimited") }, "上限 500 円から、すでに負担した 300 円を引く")
        at("2026-07-01T09:00")
        val next = visit(patient, "2026-07-01T10:00:00+09:00")
        finish(next)
        assertEquals("300", accounting(next).amounts()[1], "次の月は、最初から数える")
    }

    @Test
    fun `BR-155 内服薬が 7 種類以上のとき減算し、14 日以内の臨時の投薬は数えない`(): Unit = with(OutpatientScene(this)) {
        fun bill(vararg rps: Map<String, Any?>): JsonNode = visit(clinic.patient()).let { prescribe(it, *rps); finish(it); accounting(it) }
        // 7 種類 × 2 錠 × 16.50 円 = 231 円 → 23 点 × 10 日 = 230 点。その 10/100 を引く
        val reduced = bill(rp(1, 2, 3, 4, 5, 6, 7, days = 10, dose = 2))
        assertEquals("-23" to "307", reduced.unit("架空の多剤減算").text("totalPoints") to reduced.text("totalPoints"))
        assertFalse("架空の多剤減算" in bill(rp(1, 2, 3, 4, 5, 6)).names())
        val temporary = mapOf("isExcludedFromPolypharmacy" to true)
        assertFalse("架空の多剤減算" in bill(rp(1, 2, 3, 4, 5, 6), rp(7, days = 14, more = temporary)).names())
        assertTrue("架空の多剤減算" in bill(rp(1, 2, 3, 4, 5, 6), rp(7, days = 15, more = temporary)).names(), "14 日を超えれば数える")
    }

    @Test
    fun `BR-156 コメントだけの算定単位は摘要欄にだけ送り、実日数に数えない`(): Unit = with(OutpatientScene(this)) {
        val session = visit(clinic.patient())
        finish(session)
        val view = accounting(session)
        val input = mapOf("categoryCode" to "80", "items" to listOf(mapOf("commentCode" to "1", "commentValue" to "架空の値")))
        val refusal = refuse("addCalculationUnit", "sessionAccountingId" to view.id(), "input" to input + ("items" to listOf(mapOf("commentCode" to "1"))))
        assertContains(refusal.reasons.single(), "記入する値")
        val added = act("addCalculationUnit", "sessionAccountingId" to view.id(), "input" to input)
        assertEquals(listOf<String?>("true", "0"), added.unit("架空のコメント").let { listOf(it.text("isCommentOnly"), it.text("totalPoints")) })
        assertEquals("true", added.text("countsAsVisitDay"))
        val only = act("changeVisitKind", "sessionAccountingId" to view.id(), "visitKind" to "なし")
        assertEquals(listOf("架空のコメント") to "false", only.names() to only.text("countsAsVisitDay"))
    }

    @Test
    fun `BR-157 特定疾患療養管理料は、初診日から 1 か月以内は 0 点で表示し、同じ月の 3 回目以降は自動で算定しない`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        disease(patient, "1", isMain = true, from = "2026-06-15")
        fun fee(date: String): JsonNode? {
            at("${date}T09:00")
            val session = visit(patient, "${date}T10:00:00+09:00")
            finish(session)
            return accounting(session).items().firstOrNull { it.text("name") == "架空の管理料" }
        }
        fun isZero(date: String) = fee(date)!!.text("isExcluded")
        assertEquals("true", isZero("2026-06-15"), "初診の日")
        assertEquals("true", isZero("2026-07-14"), "1 か月以内")
        assertEquals("false", isZero("2026-07-15"))
        assertEquals("false", isZero("2026-07-16"))
        assertEquals(null, fee("2026-07-17"), "0 点の分を除いて、3 回目")
        assertEquals("false", isZero("2026-08-01"), "次の月")
    }

    @Test
    fun `UC-058 A2 照射に当てはまる診療行為がなければ、何が当てはまらないかを、手で項目を足すまで知らせる`(): Unit = with(OutpatientScene(this)) {
        val session = visit(clinic.patient())
        val order = doctor.mutate("orderImaging", "header" to mapOf("sessionId" to session), "input" to clinic.imagingInput(), select = "order { id }")["order"].recordId
        clinic.perform(order)
        finish(session)
        val view = accounting(session)
        assertTrue(view.messages("黄").any { "照射のオーダー（架空の CT 装置　胸部）" in it && "撮影の方法=CT" in it })
        val added = act("addCalculationUnit", "sessionAccountingId" to view.id(), "input" to mapOf("orderId" to order, "items" to listOf(mapOf("procedureCode" to "7"))))
        assertFalse(added.messages("黄").any { "照射のオーダー" in it })
    }

    @Test
    fun `UC-058 院外処方の薬剤料と持参薬は点数に入れない`(): Unit = with(OutpatientScene(this)) {
        val outside = visit(clinic.patient())
        prescribe(outside, rp(1), dispensing = "院外")
        finish(outside)
        assertEquals(listOf("架空の初診料"), accounting(outside).names())
        val brought = visit(clinic.patient())
        prescribe(brought, rp(1).let { it + ("items" to listOf(mapOf("facilityMedicineId" to medicines[0], "dose" to "3", "isBroughtIn" to true))) })
        finish(brought)
        assertEquals("100", accounting(brought).text("totalPoints"))
    }

    @Test
    fun `UC-058 ほかの医療機関の会計は見えず、直せない`(): Unit = with(OutpatientScene(this)) {
        val session = visit(clinic.patient())
        finish(session)
        val view = accounting(session)
        val stranger = clinic("架空の別の病院").admin
        assertEquals("NOT_FOUND", stranger.refusedQuery("sessionAccounting", "sessionId" to session, select = "totalPoints").code)
        assertEquals("NOT_FOUND", stranger.refused("removeCalculationItems", "calculationItemIds" to listOf(view.itemId("架空の初診料")), select = "totalPoints").code)
        assertEquals("NOT_FOUND", stranger.refused("recalculateSessionAccounting", "sessionAccountingId" to view.id(), select = "totalPoints").code)
    }
}
