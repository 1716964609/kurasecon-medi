package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import tools.jackson.databind.JsonNode

const val INQUIRY = "inquiry { id status subject questionType question answer reply dueOn serviceDate previousInquiryId sessionAccountingId costCalendarId closedAt } patient { id } doctorName requestedByName repliedByName sessionId hospitalizationId source overdueDays"

/** 会計で分からないことを医師に聞く場面 */
class InquiryScene(private val hints: HintScene) {
    val clerk = hints.clerk
    val doctor = hints.doctor

    /** 治療計画の要点がないまま、診察を終えた受診 */
    fun finished(patient: Long = hints.clinic.patient(), at: String = "2026-06-15T10:00:00+09:00"): Long = with(hints) { tumorVisit(patient, at).also { hints(it) }.also { finish(it) } }

    fun problem(session: Long, word: String = PLAN): Long = with(hints) { accounting(session)["problems"].rows.first { word in it.text("message")!! }.recordId }
    fun input(vararg more: Pair<String, Any?>) = mapOf<String, Any?>("questionType" to "記録のどこにあるか", "doctorId" to doctor.staffId, "dueOn" to "2026-07-05") + more
    fun send(vararg more: Pair<String, Any?>): JsonNode = clerk.mutate("sendCalculationInquiry", "input" to input(*more), select = INQUIRY)
    fun refuse(vararg more: Pair<String, Any?>) = clerk.refused("sendCalculationInquiry", "input" to input(*more), select = INQUIRY)
    fun reply(id: Long, answer: String = "書いてある", text: String? = null, user: User = doctor): JsonNode = user.mutate("replyCalculationInquiry", "id" to id, "answer" to answer, "reply" to text, select = INQUIRY)
    fun act(operation: String, id: Long): JsonNode = clerk.mutate(operation, "id" to id, select = INQUIRY)
    fun draft(problem: Long): JsonNode = clerk.query("calculationInquiryDraft", "problemReportId" to problem, select = "patient { id } serviceDate subject source doctorId dueOn latestDueOn sentCount")
    fun list(vararg args: Pair<String, Any?>) = clerk.query("calculationInquiries", *args, select = INQUIRY).rows
    fun JsonNode.of(field: String) = this["inquiry"].text(field)
    val JsonNode.inquiryId get() = this["inquiry"].recordId
}

class Uc092CalculationInquiriesTest : KuraseconTest() {
    private val waiting = "医師の返事を待っています："

    private fun scene(block: InquiryScene.(HintScene) -> Unit) = HintScene(this).let { InquiryScene(it).block(it) }

    @Test
    fun `UC-092 問題の報告から下書きを作って送り、医師の答えを会計に戻し、直した後で完了にする`() = scene { hints ->
        val session = finished()
        val draft = draft(problem(session))
        assertEquals(listOf("2026-06-15", "「架空の腫瘍の管理料」：${PLAN}が、診療録に見つかりません", "架空の通知 第3", "${doctor.staffId}", "2026-07-05", "2026-07-10", "0"), listOf("serviceDate", "subject", "source", "doctorId", "dueOn", "latestDueOn", "sentCount").map { draft.text(it) })
        val sent = send("problemReportId" to problem(session), "question" to " 治療計画はどこですか ")
        assertEquals(listOf("返事待ち", draft.text("subject"), "治療計画はどこですか"), listOf("status", "subject", "question").map { sent.of(it) })
        assertEquals(session.toString() to "架空の通知 第3", sent.text("sessionId") to sent.text("source"))
        assertEquals(listOf(sent.inquiryId), list("statuses" to listOf("返事待ち"), "doctorId" to doctor.staffId).map { it.inquiryId })
        val replied = reply(sent.inquiryId, "記録を直した", "治療計画を書き足しました")
        assertEquals(listOf("返事あり", "記録を直した", "治療計画を書き足しました"), listOf("status", "answer", "reply").map { replied.of(it) })
        assertEquals(1, list("statuses" to listOf("返事あり")).size)
        assertEquals("完了", act("finishCalculationInquiry", sent.inquiryId).of("status"))
        assertEquals(0, list().size)
        val accounting = with(hints) { accounting(session)["accounting"].recordId }
        assertEquals(listOf<String?>("完了"), list("sessionAccountingId" to accounting).map { it.of("status") }, "答えは会計に残る")
    }

    @Test
    fun `BR-420 もとの問題を解決済みにして隠すと、返事待ちを黄の問題として示し、会計は確定でき、返事があると消える`() = scene { hints ->
        val session = finished()
        val sent = send("problemReportId" to problem(session))
        val subject = sent.of("subject")
        with(hints) {
            assertEquals(1, accounting(session).messages("黄").count { subject!! in it }, "もとの問題が出ている間は、同じことを 2 件並べない")
            act("openSessionAccounting", "sessionId" to session)
            assertEquals(1, accounting(session).messages("黄").count { subject!! in it }, "計算し直しても 1 件のまま")
            val problem = problem(session)
            clerk.mutate("dismissAccountingProblem", "id" to problem, select = "id")
            assertEquals(listOf(waiting + subject), accounting(session).messages("黄").filter { it.startsWith(waiting) })
            act("openSessionAccounting", "sessionId" to session)
            assertEquals(1, accounting(session).messages("黄").count { it.startsWith(waiting) }, "計算し直しても残る")
            clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to accounting(session)["accounting"].recordId, select = "difference")
        }
        assertEquals(listOf<String?>("返事待ち"), list("statuses" to listOf("返事待ち")).map { it.of("status") }, "確定しても、依頼は残る")
        reply(sent.inquiryId)
        assertEquals(0, with(hints) { accounting(session).messages("黄").count { it.startsWith(waiting) } })
    }

    @Test
    fun `BR-420 解決済みの印を外すと、返事待ちの問題は消える`() = scene { hints ->
        val session = finished()
        val problem = problem(session)
        send("problemReportId" to problem)
        fun count(isDismissed: Boolean): Int {
            clerk.mutate("dismissAccountingProblem", "id" to problem, "isDismissed" to isDismissed, select = "id")
            return with(hints) { accounting(session).messages("黄").count { it.startsWith(waiting) } }
        }
        assertEquals(listOf(1, 0), listOf(count(true), count(false)))
    }

    /** 会計で貧血の検査を足し、病名がないという問題について、医師に確認を頼む */
    private fun InquiryScene.askAnemia(hints: HintScene, session: Long): Pair<Long, Long> = with(hints) {
        val added = act("addCalculationUnit", "sessionAccountingId" to accounting(session)["accounting"].recordId, "input" to mapOf("items" to listOf(mapOf("procedureCode" to "25"))))
        send("problemReportId" to problem(session, "架空の貧血の検査")).inquiryId to added.itemId("架空の貧血の検査")
    }

    @Test
    fun `UC-092 A6 もとの問題がなくなると、返事待ちの依頼は取消になり、医師の一覧からも消える`() = scene { hints ->
        val session = with(hints) { visit(clinic.patient()).also { finish(it) } }
        val before = with(hints) { accounting(session)["problems"].rows.map { it.text("message") } }
        val (asked, item) = askAnemia(hints, session)
        val view = with(hints) { act("removeCalculationItems", "calculationItemIds" to listOf(item)) }
        assertEquals(before, view["problems"].rows.map { it.text("message") }, "問題も、返事待ちも残らない")
        val canceled = list("statuses" to listOf("取消")).single()
        assertEquals(asked to "取消", canceled.inquiryId to canceled.of("status"))
        assertEquals(0, list("doctorId" to doctor.staffId).size)
    }

    @Test
    fun `UC-092 A6 返事のあった依頼は、もとの問題がなくなっても変えない`() = scene { hints ->
        val session = with(hints) { visit(clinic.patient()).also { finish(it) } }
        val (asked, item) = askAnemia(hints, session)
        reply(asked, "行っていない")
        with(hints) { act("removeCalculationItems", "calculationItemIds" to listOf(item)) }
        assertEquals(listOf<String?>("返事あり"), list().map { it.of("status") })
    }

    @Test
    fun `UC-092 A6 確定した会計の依頼は変えず、項目を消して要再確定になれば取り消す`() = scene { hints ->
        val session = finished()
        send("problemReportId" to problem(session))
        with(hints) {
            clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to accounting(session)["accounting"].recordId, select = "difference")
            doctor.mutate("openOutpatientRecord", "sessionId" to session, select = "session { id }")
            write(session, "架空の治療計画")
            drainQueue()
            assertFalse(accounting(session).messages("黄").any { PLAN in it }, "記録を直したので、問題はなくなった")
        }
        assertEquals(listOf<String?>("返事待ち"), list().map { it.of("status") })
        with(hints) { act("removeCalculationItems", "calculationItemIds" to listOf(accounting(session).itemId("架空の腫瘍の管理料"))) }
        assertEquals(0, list().size)
    }

    @Test
    fun `BR-418 医師の答えだけでは、見つからない記載の問題は消えない`() = scene { hints ->
        val session = finished()
        reply(send("problemReportId" to problem(session)).inquiryId, "書いてある")
        with(hints) {
            act("openSessionAccounting", "sessionId" to session)
            assertContains(accounting(session).messages("黄"), "「架空の腫瘍の管理料」：${PLAN}が、診療録に見つかりません")
        }
    }

    @Test
    fun `BR-417 質問は 4 種類で、「その他」には文が要る`() = scene {
        val problem = problem(finished())
        assertRule("BR-417", refuse("problemReportId" to problem, "questionType" to "その他", "question" to " "))
        for (type in listOf("行ったかどうか", "診断したものがあるか", "記録のどこにあるか")) assertEquals(type, send("problemReportId" to problem, "questionType" to type).of("questionType"))
        assertEquals("架空の質問", send("problemReportId" to problem, "questionType" to "その他", "question" to "架空の質問").of("question"))
    }

    @Test
    fun `BR-419 期限は翌月 5 日から始まり、締切の 10 日を過ぎた日は選べず、締切を過ぎた月の分には当てはめない`() = scene {
        val problem = problem(finished())
        fun dates() = draft(problem).let { it.text("dueOn") to it.text("latestDueOn") }
        assertRule("BR-419", refuse("problemReportId" to problem, "dueOn" to "2026-07-11"))
        assertRule("BR-419", refuse("problemReportId" to problem, "dueOn" to "2026-06-14"))
        assertEquals("2026-07-10", send("problemReportId" to problem, "dueOn" to "2026-07-10").of("dueOn"))
        at("2026-07-06T09:00")
        assertEquals("2026-07-10" to "2026-07-10", dates())
        at("2026-07-11T09:00")
        assertEquals("2026-08-05" to null, dates())
        assertEquals("2026-09-30", send("problemReportId" to problem, "dueOn" to "2026-09-30").of("dueOn"))
    }

    @Test
    fun `UC-092 A1 担当医の代わりに別の医師を選べ、頼まれた医師だけが答える`() = scene { hints ->
        val problem = problem(finished())
        val another = hints.clinic.doctor()
        val staff = hints.clinic.staff()
        assertContains(refuse("problemReportId" to problem, "doctorId" to staff.staffId).reasons.single(), "医師")
        val sent = send("problemReportId" to problem, "doctorId" to another.staffId).inquiryId
        assertEquals("FORBIDDEN", staff.refused("replyCalculationInquiry", "id" to sent, "answer" to "書いてある", select = INQUIRY).code)
        assertEquals("FORBIDDEN", doctor.refused("replyCalculationInquiry", "id" to sent, "answer" to "書いてある", select = INQUIRY).code)
        assertEquals("返事あり", reply(sent, user = another).of("status"))
    }

    @Test
    fun `UC-092 A2 FR-166 返事待ちは期限の近い順に並び、過ぎた日数を示し、もう一度送れる`() = scene {
        val problem = problem(finished())
        val later = send("problemReportId" to problem, "dueOn" to "2026-07-08").inquiryId
        val sooner = send("problemReportId" to problem, "dueOn" to "2026-07-05").inquiryId
        at("2026-07-07T09:00")
        assertEquals(listOf(sooner to "2", later to "0"), list("statuses" to listOf("返事待ち")).map { it.inquiryId to it.text("overdueDays") })
        val again = send("previousInquiryId" to sooner, "dueOn" to "2026-07-10")
        assertEquals("$sooner" to "返事待ち", again.of("previousInquiryId") to again.of("status"))
        assertEquals("取消", list("statuses" to listOf("取消")).single { it.inquiryId == sooner }.of("status"))
    }

    @Test
    fun `UC-092 A3 答えを読んでもう一度聞くと、前の依頼は完了になり、前の質問と答えは変わらない`() = scene {
        val first = send("problemReportId" to problem(finished()), "question" to "一つ目の質問").inquiryId
        reply(first, "書いてある", "二つ目の段落です")
        val second = send("previousInquiryId" to first, "question" to "二つ目の質問")
        assertEquals(listOf("返事待ち", null, null), listOf("status", "answer", "reply").map { second.of(it) })
        val old = list("statuses" to listOf("完了")).single()
        assertEquals(listOf("一つ目の質問", "書いてある", "二つ目の段落です"), listOf("question", "answer", "reply").map { old.of(it) })
        assertEquals("CONFLICT", refuse("previousInquiryId" to first).code)
        assertEquals("CONFLICT", doctor.refused("replyCalculationInquiry", "id" to first, "answer" to "行っていない", select = INQUIRY).code)
    }

    @Test
    fun `UC-092 A4 要らなくなった依頼を取り消すと、医師の一覧から外れ、返事のあった依頼は取り消せない`() = scene { hints ->
        val session = finished()
        val sent = send("problemReportId" to problem(session)).inquiryId
        assertEquals("CONFLICT", clerk.refused("finishCalculationInquiry", "id" to sent, select = INQUIRY).code)
        assertEquals("取消", act("cancelCalculationInquiry", sent).of("status"))
        assertEquals(0, list("doctorId" to doctor.staffId).size)
        assertEquals(0, with(hints) { accounting(session).messages("黄").count { it.startsWith(waiting) } })
        val replied = send("problemReportId" to problem(session)).inquiryId
        reply(replied)
        assertEquals("CONFLICT", clerk.refused("cancelCalculationInquiry", "id" to replied, select = INQUIRY).code)
    }

    @Test
    fun `UC-092 A5 この 3 か月に、同じ項目と条件で送った件数を示す`() = scene { hints ->
        repeat(2) { send("problemReportId" to problem(finished())) }
        val session = finished()
        assertEquals("2", draft(problem(session)).text("sentCount"))
        assertEquals("0", draft(problem(with(hints) { visit(clinic.patient()).also { request(it, mapOf("procedureCode" to "25")) }.also { finish(it) } }, "架空の貧血の検査")).text("sentCount"))
        at("2026-09-16T09:00")
        assertEquals("0", draft(problem(session)).text("sentCount"))
    }

    @Test
    fun `NFR-056 UC-092 算定ナビを使っていなければ、依頼を送れず、一覧は空になる`() = scene { hints ->
        val problem = problem(finished())
        send("problemReportId" to problem)
        hints.startHints(null)
        assertContains(refuse("problemReportId" to problem).reasons.single(), "使っていません")
        assertEquals(0, list().size)
    }

    @Test
    fun `UC-092 入院では、コストカレンダーの問題から、その日の担当医に送る`(): Unit = with(InpatientScene(this)) {
        clerk.mutate("updateMedicalInstitution", "input" to institutionInput("991", "架空病院") + ("hintStartedOn" to "2026-04-01"), select = "id")
        val stay = admit(clinic.patient())
        at("2026-06-16T09:00")
        clerk.mutate("importInpatientCosts", "hospitalizationId" to stay, "from" to "2026-06-15", "to" to "2026-06-15", select = "id")
        val calendar = clerk.query("costCalendars", "hospitalizationId" to stay, select = "id").rows.single().recordId
        fun problems() = clerk.query("costCalendar", "id" to calendar, select = CALENDAR)["problems"].rows
        val problem = problems().first()
        val input = mapOf("problemReportId" to problem.recordId, "questionType" to "行ったかどうか", "doctorId" to doctor.staffId, "dueOn" to "2026-07-05")
        assertEquals("${doctor.staffId}", clerk.query("calculationInquiryDraft", "problemReportId" to problem.recordId, select = "doctorId").text("doctorId"))
        val sent = clerk.mutate("sendCalculationInquiry", "input" to input, select = INQUIRY)
        assertEquals(listOf("$stay", null, "2026-06-15"), listOf(sent.text("hospitalizationId"), sent.text("sessionId"), sent["inquiry"].text("serviceDate")))
        assertEquals(0, problems().count { it.text("message")!!.startsWith(waiting) }, "もとの問題が出ている間は足さない")
        clerk.mutate("importInpatientCosts", "hospitalizationId" to stay, "from" to "2026-06-15", "to" to "2026-06-15", select = "id")
        assertEquals("返事待ち", clerk.query("calculationInquiries", "costCalendarId" to calendar, select = INQUIRY).rows.single()["inquiry"].text("status"), "問題が残っていれば、取り込み直しても残る")
        assertContains(clerk.refused("deleteCostCalendar", "id" to calendar).reasons.single(), "確認の記録")
    }

    @Test
    fun `UC-092 A6 入院でも、傷病名を登録して問題がなくなると、依頼は取消になる`(): Unit = with(InpatientHintScene(this)) {
        val patient = clinic.patient()
        val stay = imported("7", "6", patient = patient)
        fun ask(code: String): Long {
            val problem = clerk.query("costCalendar", "id" to base.calendarId(stay), select = "problems { id hintKey }")["problems"].rows.first { "|$code|" in it.text("hintKey").orEmpty() }.recordId
            val input = mapOf("problemReportId" to problem, "questionType" to "行ったかどうか", "doctorId" to doctor.staffId, "dueOn" to "2026-07-05")
            return clerk.mutate("sendCalculationInquiry", "input" to input, select = INQUIRY)["inquiry"].recordId
        }
        val (solved, left) = ask("7") to ask("6")
        disease(patient)
        val statuses = clerk.query("calculationInquiries", "costCalendarId" to base.calendarId(stay), select = INQUIRY).rows.associate { it["inquiry"].recordId to it["inquiry"].text("status") }
        assertEquals(mapOf<Long, String?>(solved to "取消", left to "返事待ち"), statuses)
    }

    @Test
    fun `NFR-011 UC-092 ほかの医療機関の問題は聞けず、依頼も見えない`() = scene {
        val problem = problem(finished())
        val sent = send("problemReportId" to problem).inquiryId
        val stranger = clinic("別の架空病院").also { it.admin.mutate("updateMedicalInstitution", "input" to institutionInput("992", "別の架空病院") + ("hintStartedOn" to "2026-04-01"), select = "id") }
        assertEquals("NOT_FOUND", stranger.admin.refused("sendCalculationInquiry", "input" to input("problemReportId" to problem), select = INQUIRY).code)
        assertEquals(0, stranger.admin.query("calculationInquiries", select = INQUIRY).size())
        assertEquals("NOT_FOUND", stranger.doctor().refused("replyCalculationInquiry", "id" to sent, "answer" to "書いてある", select = INQUIRY).code)
    }
}
