package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.billing.AccountingProblemReportSeverity.`黄（請求に問題のおそれ）` as YELLOW
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.ErrorCode
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requireDoctor
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import com.sunlightjetrans.kurasecon.medi.karte.StaffRole
import com.sunlightjetrans.kurasecon.medi.karte.StaffTable
import com.sunlightjetrans.kurasecon.medi.karte.employment
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.compoundAnd
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList

@GraphQLDescription("確認の依頼を、画面に示す形にしたもの")
data class CalculationInquiryView(
    val inquiry: CalculationInquiry, val patient: Patient, val doctorName: String, val requestedByName: String, val repliedByName: String?,
    @GraphQLDescription("外来の受診") val sessionId: Long?,
    @GraphQLDescription("入院") val hospitalizationId: Long?,
    @GraphQLDescription("元になった手がかりの根拠") val source: String?,
    @GraphQLDescription("期限を過ぎた日数。過ぎていなければ 0") val overdueDays: Int,
)

@GraphQLDescription("依頼を送る前の下書き（UC-092 手順 2）")
data class CalculationInquiryDraft(
    val patient: Patient, val serviceDate: LocalDate, val subject: String, val source: String?, val doctorId: Long, val dueOn: LocalDate,
    @GraphQLDescription("選べる最後の日（BR-419）。締切を当てはめない月の分では空") val latestDueOn: LocalDate?,
    @GraphQLDescription("この 3 か月に、同じ項目と条件で送った件数（A5）") val sentCount: Int,
)

data class CalculationInquiryInput(
    @GraphQLDescription("問題の報告。もう一度聞くときは空") val problemReportId: Long? = null,
    @GraphQLDescription("もう一度聞くときの、前の依頼。返事待ちなら取消、返事ありなら完了にする") val previousInquiryId: Long? = null,
    val questionType: CalculationInquiryQuestionType,
    @GraphQLDescription("質問の文。「その他」では必須") val question: String? = null,
    val doctorId: Long,
    val dueOn: LocalDate,
)

object CalculationInquiries {
    private val OPEN = listOf(CalculationInquiryStatus.返事待ち, CalculationInquiryStatus.返事あり)
    private const val DUE_DAY = 5
    private const val COUNTED_MONTHS = 3L
    private const val MAX_TEXT = 1000

    /** 終わった依頼は増え続けるので、新しいものだけを示す */
    private const val MAX_CLOSED = 200
    private const val WAITING = "医師の返事を待っています："

    // ここから、返事の期限（BR-419）

    /** 診療月の分を請求する締切。過ぎていれば、その月の分には締切を当てはめない */
    private fun latestDueOn(serviceDate: LocalDate): LocalDate? = ClaimFiles.deadlineOf(YearMonth.from(serviceDate).plusMonths(1)).takeIf { AppClock.today() <= it }

    /** 診療月の翌月 5 日。過ぎていれば締切の日、締切も過ぎていれば次の月の 5 日 */
    private fun firstDueOn(serviceDate: LocalDate): LocalDate {
        val today = AppClock.today()
        val usual = YearMonth.from(serviceDate).plusMonths(1).atDay(DUE_DAY)
        return if (today <= usual) usual else latestDueOn(serviceDate) ?: YearMonth.from(today).plusMonths(1).atDay(DUE_DAY)
    }

    // ここから、依頼の元になる問題

    /** 問題のあった受診か入院 */
    private class Target(val problem: AccountingProblemReport) {
        val accounting = problem.sessionAccountingId?.let(SessionAccountingTable::get)
        private val session = accounting?.let { SessionTable.get(it.sessionId) }
        private val calendar = problem.costCalendarId?.let(CostCalendarTable::get)
        private val stay = calendar?.let { HospitalizationTable.get(it.hospitalizationId) }
        /** 返事待ちの問題から、もう一度聞くときも、もとの問題の文を写す */
        val subject = problem.message.removePrefix(WAITING)
        val patientId = session?.patientId ?: stay!!.patientId
        val serviceDate: LocalDate = problem.serviceDate ?: session?.scheduledAt?.toJstDate() ?: maxOf(stay!!.admittedOn!!, YearMonth.parse(calendar!!.yearMonth).atDay(1))
        val doctorId: Long = session?.doctorId ?: (Hospitalizations.departmentOn(stay!!.id, serviceDate) ?: Hospitalizations.departments(stay.id).first()).doctorId
        val hint = problem.hintKey?.let { key ->
            CalculationHintTable.list { (if (session != null) CalculationHintTable.sessionId eq session.id else CalculationHintTable.hospitalizationId eq stay!!.id) and (CalculationHintTable.hintKey eq key) }.singleOrNull()
        }
    }

    private fun targetOf(problemReportId: Long) = Target(AccountingProblemReportTable.get(problemReportId)).also { requireStarted(it.serviceDate) }

    private fun requireStarted(date: LocalDate) {
        if (!HintStart.isStartedOn(date)) reject("この診療日には、算定ナビを使っていません")
    }

    fun draft(problemReportId: Long): CalculationInquiryDraft {
        val target = targetOf(problemReportId)
        val from = AppClock.today().minusMonths(COUNTED_MONTHS).atJst()
        val sent = CalculationInquiryTable.list { (CalculationInquiryTable.requestedAt greaterEq from) and (CalculationInquiryTable.subject eq target.subject) }.size
        return CalculationInquiryDraft(PatientTable.get(target.patientId), target.serviceDate, target.subject, target.hint?.source, target.doctorId, firstDueOn(target.serviceDate), latestDueOn(target.serviceDate), sent)
    }

    // ここから、依頼と返事

    fun send(input: CalculationInquiryInput): CalculationInquiry {
        if ((input.problemReportId == null) == (input.previousInquiryId == null)) reject("問題の報告か、前の依頼の、どちらか一つを選んでください")
        val previous = input.previousInquiryId?.let(CalculationInquiryTable::lock)
        if (previous != null && previous.status !in OPEN) reject("この依頼は、もう「${previous.status}」になっています", code = ErrorCode.CONFLICT)
        val base = previous?.also { requireStarted(it.serviceDate) } ?: targetOf(input.problemReportId!!).let { target ->
            CalculationInquiry(
                0, target.patientId, target.problem.sessionAccountingId, target.problem.costCalendarId, target.hint?.id, null, target.serviceDate, target.subject,
                input.questionType, null, 0, AppClock.now(), input.doctorId, input.dueOn, CalculationInquiryStatus.返事待ち, hintKey = target.problem.hintKey,
            )
        }
        val question = input.question?.trim()?.ifEmpty { null }
        check(input, question, base.serviceDate)
        if (previous != null) close(previous, if (previous.status == CalculationInquiryStatus.返事待ち) CalculationInquiryStatus.取消 else CalculationInquiryStatus.完了)
        val saved = CalculationInquiryTable.add(
            base.copy(
                id = 0, previousInquiryId = previous?.id, questionType = input.questionType, question = question, requestedBy = actor().staffId, requestedAt = AppClock.now(), doctorId = input.doctorId, dueOn = input.dueOn,
                status = CalculationInquiryStatus.返事待ち, answer = null, reply = null, repliedBy = null, repliedAt = null, closedAt = null,
            ),
        )
        return saved.also(::showWaiting)
    }

    private fun check(input: CalculationInquiryInput, question: String?, serviceDate: LocalDate) {
        val doctor = StaffTable.get(input.doctorId)
        val latest = latestDueOn(serviceDate)
        validate {
            check(doctor.role == StaffRole.医師 && AppClock.today() in doctor.employment) { "答える医師には、いま在籍している医師を選んでください" }
            check(input.questionType != CalculationInquiryQuestionType.その他 || question != null, "BR-417") { "「その他」を選んだときは、質問の文を入力してください" }
            check((question?.length ?: 0) <= MAX_TEXT) { "質問の文は $MAX_TEXT 文字までにしてください" }
            check(input.dueOn >= AppClock.today(), "BR-419") { "返事の期限には、今日か、今日より後の日を選んでください" }
            check(latest == null || input.dueOn <= latest, "BR-419") { "返事の期限には、レセプトの締切（$latest）までの日を選んでください" }
        }
    }

    private fun lock(id: Long, needed: CalculationInquiryStatus, operation: String): CalculationInquiry = CalculationInquiryTable.lock(id).also {
        if (it.status != needed) reject("「${it.status}」の依頼は、${operation}できません", code = ErrorCode.CONFLICT)
    }

    private fun close(inquiry: CalculationInquiry, status: CalculationInquiryStatus) = CalculationInquiryTable.save(inquiry.copy(status = status, closedAt = AppClock.now()))

    /** 手順 5：頼まれた医師が答える。その医師が退職した後だけ、別の医師が答えられる（BR-113 と同じ） */
    fun reply(id: Long, answer: CalculationInquiryAnswer, reply: String?): CalculationInquiry {
        requireDoctor("算定の確認への返事")
        val inquiry = lock(id, CalculationInquiryStatus.返事待ち, "返事")
        if (actor().staffId != inquiry.doctorId && AppClock.today() in StaffTable.get(inquiry.doctorId).employment) reject("この依頼には、頼まれた医師が答えます", "BR-113", ErrorCode.FORBIDDEN)
        if ((reply?.length ?: 0) > MAX_TEXT) reject("答えの文は $MAX_TEXT 文字までにしてください")
        return CalculationInquiryTable.save(
            inquiry.copy(status = CalculationInquiryStatus.返事あり, answer = answer, reply = reply?.trim()?.ifEmpty { null }, repliedBy = actor().staffId, repliedAt = AppClock.now()),
        ).also(::showWaiting)
    }

    fun finish(id: Long): CalculationInquiry = close(lock(id, CalculationInquiryStatus.返事あり, "完了に"), CalculationInquiryStatus.完了)

    fun cancel(id: Long): CalculationInquiry = close(lock(id, CalculationInquiryStatus.返事待ち, "取り消し"), CalculationInquiryStatus.取消).also(::showWaiting)

    // ここから、会計の問題の報告（BR-420）

    private fun waiting(accountingId: Long?, calendarId: Long?, date: LocalDate): List<CalculationInquiry> = if (!HintStart.isStartedOn(date)) emptyList() else CalculationInquiryTable.list {
        (if (accountingId != null) CalculationInquiryTable.sessionAccountingId eq accountingId else CalculationInquiryTable.costCalendarId eq calendarId) and
            (CalculationInquiryTable.status eq CalculationInquiryStatus.返事待ち) and (CalculationInquiryTable.serviceDate eq date)
    }

    /** 依頼のもとになった問題か。同じ内容か、同じ手がかりのもの */
    private fun isOriginOf(inquiry: CalculationInquiry, report: AccountingProblemReport) =
        report.message == inquiry.subject.removePrefix(WAITING) || (inquiry.hintKey != null && report.hintKey == inquiry.hintKey)

    /** 会計を計算し直した後に呼ぶ。もとの問題がなくなった依頼を取り消す（A6）。確定した会計の依頼は変えない */
    fun settle(accountingId: Long?, calendarId: Long?, date: LocalDate, isConfirmed: Boolean) {
        val (told, reports) = reportsOf(accountingId, calendarId, date).partition(::isWaiting)
        val (kept, gone) = waiting(accountingId, calendarId, date).partition { inquiry -> isConfirmed || reports.any { isOriginOf(inquiry, it) } }
        // 医師が同時に答えたものは、残す
        gone.map { CalculationInquiryTable.lock(it.id) }.filter { it.status == CalculationInquiryStatus.返事待ち }.forEach { close(it, CalculationInquiryStatus.取消) }
        tell(accountingId, calendarId, date, told, reports, kept)
    }

    /** 会計を計算し直さずに、返事待ちの問題だけを、いまの依頼と「解決済み」の印に合わせる */
    fun refreshWaiting(accountingId: Long?, calendarId: Long?, date: LocalDate) {
        val (told, reports) = reportsOf(accountingId, calendarId, date).partition(::isWaiting)
        tell(accountingId, calendarId, date, told, reports, waiting(accountingId, calendarId, date))
    }

    private fun showWaiting(inquiry: CalculationInquiry) = refreshWaiting(inquiry.sessionAccountingId, inquiry.costCalendarId, inquiry.serviceDate)

    fun isWaiting(report: AccountingProblemReport) = report.message.startsWith(WAITING)

    private fun reportsOf(accountingId: Long?, calendarId: Long?, date: LocalDate) = AccountingProblemReportTable.list {
        if (accountingId != null) AccountingProblemReportTable.sessionAccountingId eq accountingId else (AccountingProblemReportTable.costCalendarId eq calendarId) and (AccountingProblemReportTable.serviceDate eq date)
    }

    /** もとの問題が画面に出ている間は、同じことが 2 件並ばないように、足さない。「解決済み」にして隠したときだけ、黄で示す */
    private fun tell(accountingId: Long?, calendarId: Long?, date: LocalDate, told: List<AccountingProblemReport>, reports: List<AccountingProblemReport>, inquiries: List<CalculationInquiry>) {
        val hidden = inquiries.filter { inquiry -> reports.filter { isOriginOf(inquiry, it) }.let { origins -> origins.isNotEmpty() && origins.all { it.isDismissed } } }
        val problems = hidden.map { YELLOW to (WAITING + it.subject.removePrefix(WAITING)).take(AccountingWork.MAX_MESSAGE) }.distinct()
        AccountingWork.replaceProblems(told, problems) { severity, message -> AccountingProblemReport(0, accountingId, calendarId, severity, message, date, false) }
    }

    // ここから、一覧

    /** 返事の期限の近い順。期限を過ぎたものが一番上に来る（A2） */
    fun list(statuses: List<CalculationInquiryStatus>?, doctorId: Long?, accountingId: Long?, calendarId: Long?): List<CalculationInquiryView> {
        if (HintStart.date() == null) return emptyList()
        val wanted = (statuses ?: if (accountingId != null || calendarId != null) CalculationInquiryStatus.entries else OPEN).toSet()
        fun where(chosen: Collection<CalculationInquiryStatus>) = listOfNotNull(
            CalculationInquiryTable.status inList chosen, doctorId?.let { CalculationInquiryTable.doctorId eq it },
            accountingId?.let { CalculationInquiryTable.sessionAccountingId eq it }, calendarId?.let { CalculationInquiryTable.costCalendarId eq it },
        ).compoundAnd()
        val (open, closed) = wanted.partition { it in OPEN }
        val shown = (if (open.isEmpty()) emptyList() else CalculationInquiryTable.list { where(open) }.sortedWith(compareBy({ it.status }, { it.dueOn }, { it.id }))) +
            if (closed.isEmpty()) emptyList() else CalculationInquiryTable.newest(CalculationInquiryTable.requestedAt, MAX_CLOSED) { where(closed) }
        return view(shown)
    }

    fun view(inquiries: List<CalculationInquiry>): List<CalculationInquiryView> {
        val patients = PatientTable.listByIds(inquiries.map { it.patientId })
        val staff = StaffTable.listByIds(inquiries.flatMap { listOfNotNull(it.doctorId, it.requestedBy, it.repliedBy) })
        val sessions = SessionAccountingTable.listByIds(inquiries.mapNotNull { it.sessionAccountingId }).mapValues { it.value.sessionId }
        val stays = CostCalendarTable.listByIds(inquiries.mapNotNull { it.costCalendarId }).mapValues { it.value.hospitalizationId }
        val hints = CalculationHintTable.listByIds(inquiries.mapNotNull { it.calculationHintId })
        val today = AppClock.today()
        return inquiries.map {
            CalculationInquiryView(
                it, patients.getValue(it.patientId), staff.getValue(it.doctorId).name, staff.getValue(it.requestedBy).name, it.repliedBy?.let { id -> staff.getValue(id).name },
                it.sessionAccountingId?.let(sessions::getValue), it.costCalendarId?.let(stays::getValue), it.calculationHintId?.let(hints::getValue)?.source,
                if (it.status == CalculationInquiryStatus.返事待ち) maxOf(0, ChronoUnit.DAYS.between(it.dueOn, today).toInt()) else 0,
            )
        }
    }
}

class CalculationInquiryQuery : Query {
    @GraphQLDescription("UC-092 手順 4・6：確認の依頼。返事の期限の近い順。statuses を省けば、返事待ちと返事あり（会計を選んだときは、すべて）。終わった依頼は、新しい 200 件まで")
    fun calculationInquiries(statuses: List<CalculationInquiryStatus>? = null, doctorId: Long? = null, sessionAccountingId: Long? = null, costCalendarId: Long? = null): List<CalculationInquiryView> =
        CalculationInquiries.list(statuses, doctorId, sessionAccountingId, costCalendarId)

    @GraphQLDescription("UC-092 手順 2：問題の報告から作る、依頼の下書き")
    fun calculationInquiryDraft(problemReportId: Long): CalculationInquiryDraft = CalculationInquiries.draft(problemReportId)
}

class CalculationInquiryMutation : Mutation {
    private fun view(inquiry: CalculationInquiry) = CalculationInquiries.view(listOf(inquiry)).single()

    @GraphQLDescription("UC-092 手順 3・A2・A3：医師に確認を頼む。もう一度聞くときは、前の依頼を渡す")
    fun sendCalculationInquiry(input: CalculationInquiryInput): CalculationInquiryView = view(CalculationInquiries.send(input))

    @GraphQLDescription("UC-092 手順 5：頼まれた医師が答える。答えは診療録の代わりにならない（BR-418）")
    fun replyCalculationInquiry(id: Long, answer: CalculationInquiryAnswer, reply: String? = null): CalculationInquiryView = view(CalculationInquiries.reply(id, answer, reply))

    @GraphQLDescription("UC-092 手順 7：会計を直した後で、返事のあった依頼を完了にする")
    fun finishCalculationInquiry(id: Long): CalculationInquiryView = view(CalculationInquiries.finish(id))

    @GraphQLDescription("UC-092 A4：要らなくなった依頼を取り消す")
    fun cancelCalculationInquiry(id: Long): CalculationInquiryView = view(CalculationInquiries.cancel(id))
}
