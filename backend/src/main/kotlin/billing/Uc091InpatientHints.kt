package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.ErrorCode
import com.sunlightjetrans.kurasecon.medi.common.JobHandler
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalization
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationLocationTable
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationStatus
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations.at
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations.on
import com.sunlightjetrans.kurasecon.medi.karte.WardCatalog
import java.time.LocalDate
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.innerJoin
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.selectAll

/** 毎日の取り込みで見つけた、記録、評価、傷病名の不足を、書く職種の手がかりにする（UC-091） */
object InpatientHints {
    /** 退院してから、一覧に出す日数。前の月の締めまでを含む */
    private const val SHOWN_DAYS = 62L

    /** 手順 1：病棟で補えるものと、自院の手がかりだけ。回数や施設基準の問題は、会計の問題の報告にだけ示す */
    private fun isForWard(finding: Finding) = finding.kind == CalculationHintKind.記録の不足 || finding.condition in setOf(RuleEngine.DISEASE, RuleEngine.EVALUATION) || finding.institutionRuleId != null

    private fun of(stayId: Long) = CalculationHintTable.list { CalculationHintTable.hospitalizationId eq stayId }
    private val CalculationHint.lastDate get() = lastServiceDate ?: serviceDate

    /**
     * [date] の問題の報告を作り直した後に、手がかりを合わせる。新しく作るのは、費用を取り込んだとき（[isImported]）だけ。
     * 同じ不足は、入院ごとに 1 件とし、日付だけを足す（A3）
     */
    fun sync(stay: Hospitalization, date: LocalDate, problems: List<Problem>, isImported: Boolean) {
        val found = problems.filter { it.finding?.let(::isForWard) == true }.associateBy { it.finding!!.key }
        val old = of(stay.id)
        for (hint in old) if (hint.hintKey in found) extend(hint, date)
        val gone = old.filter { it.status == CalculationHintStatus.表示中 && it.hintKey !in found && date in it.serviceDate..it.lastDate }
        if (gone.isNotEmpty()) {
            val remaining = lackingDays(stay, gone).keys
            for (hint in gone) if (hint.hintKey !in remaining) change(hint, CalculationHintStatus.表示中) { it.copy(status = CalculationHintStatus.解消, resolvedAt = AppClock.now()) }
        }
        // まだ終わっていない日の記録は、これから書く
        if (!isImported || date >= AppClock.today()) return
        CalculationHintTable.addAll(
            (found - old.map { it.hintKey }.toSet()).values.map { problem ->
                val finding = problem.finding!!
                CalculationHint(
                    0, stay.patientId, null, stay.id, date, null, finding.key, finding.kind, problem.severity, finding.procedureCode, finding.ruleId, finding.requirementId,
                    finding.message.take(AccountingWork.MAX_MESSAGE), finding.source, finding.role, CalculationHintStatus.表示中, shownAt = AppClock.now(), institutionHintRuleId = finding.institutionRuleId,
                )
            },
        )
    }

    /** 見送ったものは変えない。答えは、答えたときに示していた日だけに当てはまる */
    private fun extend(hint: CalculationHint, date: LocalDate) {
        if (hint.status == CalculationHintStatus.表示中 && date !in hint.serviceDate..hint.lastDate) change(hint, hint.status) { it.covering(date) }
        // いったん解消した後の日にまた足りなければ、その日から数え直す
        if (hint.status == CalculationHintStatus.解消) {
            change(hint, hint.status) { (if (date > it.lastDate) it.copy(serviceDate = date, lastServiceDate = null) else it.covering(date)).copy(status = CalculationHintStatus.表示中, resolvedAt = null) }
        }
    }

    private fun CalculationHint.covering(date: LocalDate): CalculationHint {
        val (first, last) = minOf(serviceDate, date) to maxOf(lastDate, date)
        return copy(serviceDate = first, lastServiceDate = last.takeIf { it != first })
    }

    /** 同時に職員が答えていたら、その答えを残す */
    private fun change(hint: CalculationHint, expected: CalculationHintStatus, change: (CalculationHint) -> CalculationHint) {
        val locked = CalculationHintTable.lock(hint.id)
        if (locked.status == expected) CalculationHintTable.overwrite(change(locked))
    }

    /** 問題の報告に、まだ同じ不足が残っている日。ロックした月は調べ直せないので、数えない */
    private fun lackingDays(stay: Hospitalization, hints: List<CalculationHint>): Map<String, List<LocalDate>> {
        val calendars = CostCalendarTable.list { (CostCalendarTable.hospitalizationId eq stay.id) and (CostCalendarTable.isLocked eq false) }.map { it.id }
        if (calendars.isEmpty() || hints.isEmpty()) return emptyMap()
        return AccountingProblemReportTable.list { (AccountingProblemReportTable.costCalendarId inList calendars) and (AccountingProblemReportTable.hintKey inList hints.map { it.hintKey }) }
            .groupBy({ it.hintKey!! }, { it.serviceDate!! })
    }

    /** 手順 7：不足が残っている日だけを調べ直す。カレンダーの項目は変えない（BR-416）。記録を直したか消したとき（[isRewritten]）は、解消した日も確かめる */
    fun review(stay: Hospitalization, isRewritten: Boolean) {
        if (HintStart.date() == null) return
        val hints = of(stay.id)
        val waiting = lackingDays(stay, hints.filter { it.status == CalculationHintStatus.表示中 }).values.flatten()
        val resolved = if (isRewritten) hints.filter { it.status == CalculationHintStatus.解消 }.flatMap { InpatientAccountings.datesBetween(it.serviceDate, it.lastDate) } else emptyList()
        InpatientAccountings.review(stay, (waiting + resolved).toSet())
    }

    fun reviewAnswered(hint: CalculationHint) {
        val stay = HospitalizationTable.get(hint.hospitalizationId ?: return)
        InpatientAccountings.review(stay, InpatientAccountings.datesBetween(hint.serviceDate, hint.lastDate))
    }

    /** 手順 4：まだ対応していない、[role] の手がかり。[doctorId] なら、その医師がいま担当する患者だけ */
    fun open(role: ResponsibleRole, doctorId: Long?, wardId: Long?): List<CalculationHint> {
        val hints = CalculationHintTable.innerJoin(HospitalizationTable, { hospitalizationId }, { id }).selectAll().where {
            (CalculationHintTable.status eq CalculationHintStatus.表示中) and (CalculationHintTable.responsibleRole eq role) and
                ((HospitalizationTable.status neq HospitalizationStatus.退院済) or (HospitalizationTable.dischargedOn greaterEq AppClock.today().minusDays(SHOWN_DAYS)))
        }.map(CalculationHintTable::read)
        val stays = hints.map { it.hospitalizationId!! }.toSet()
        if (stays.isEmpty()) return emptyList()
        // 月をロックした後は、書き足しても会計は変わらない
        val locked = CostCalendarTable.list { (CostCalendarTable.hospitalizationId inList stays) and (CostCalendarTable.isLocked eq true) }.map { it.hospitalizationId to it.yearMonth }.toSet()
        val attended = doctorId?.let { id ->
            Hospitalizations.departmentsOf(stays).filterValues { it.on(AppClock.today())?.doctorId == id }.keys
        }
        val inWard = wardId?.let { ward ->
            val wards = WardCatalog.sameWardIds(ward)
            HospitalizationLocationTable.list { HospitalizationLocationTable.hospitalizationId inList stays }.sortedWith(Hospitalizations.LOCATION_ORDER).groupBy { it.hospitalizationId }
                .filterValues { it.at(AppClock.now())?.wardId in wards }.keys
        }
        return hints.filter { hint ->
            (hint.hospitalizationId!! to YearMonth.from(hint.lastDate).toString()) !in locked && (attended == null || hint.hospitalizationId in attended) && (inWard == null || hint.hospitalizationId in inWard)
        }
    }

    /** A2：答えられる職種に渡す */
    fun reassign(id: Long, role: ResponsibleRole): CalculationHint {
        val hint = CalculationHintTable.lock(id)
        if (HintStart.date() == null) reject("算定ナビを使っていません")
        if (hint.hospitalizationId == null) reject("外来の手がかりは、医師だけが答えます。職種は変えられません")
        if (hint.status != CalculationHintStatus.表示中) reject("この手がかりは、もう「${hint.status}」になっています", code = ErrorCode.CONFLICT)
        if (CalculationHints.roleOf(actor()) == null) reject("職種を変えられるのは、医師、看護師、療法士です", code = ErrorCode.FORBIDDEN)
        if (hint.responsibleRole == role) reject("この手がかりは、もう${role}に振り分けられています")
        return CalculationHintTable.save(hint.copy(responsibleRole = role))
    }
}

val reviewInpatientHints = JobHandler { stayId -> HospitalizationTable.find(stayId)?.let { InpatientHints.review(it, isRewritten = false) } }
val reviewRewrittenRecords = JobHandler { stayId -> HospitalizationTable.find(stayId)?.let { InpatientHints.review(it, isRewritten = true) } }
val reviewPatientHints = JobHandler { patientId -> Hospitalizations.ofPatient(patientId).filter { it.status != HospitalizationStatus.入院予定 }.forEach { InpatientHints.review(it, isRewritten = true) } }
val reviewAnsweredHint = JobHandler { hintId -> CalculationHintTable.find(hintId)?.let(InpatientHints::reviewAnswered) }

class InpatientHintQuery : Query {
    @GraphQLDescription("UC-091 手順 4：入院の、表示中の手がかり。患者ごとに並べる。responsibleRole を省けば自分の職種で、医師なら自分が担当する患者だけ。算定ナビを使っていなければ空")
    fun openCalculationHints(responsibleRole: ResponsibleRole? = null, wardId: Long? = null): List<CalculationHintView> {
        val role = responsibleRole ?: CalculationHints.roleOf(actor())
        if (HintStart.date() == null || role == null) return emptyList()
        val doctorId = actor().staffId.takeIf { responsibleRole == null && role == ResponsibleRole.医師 }
        return CalculationHints.view(InpatientHints.open(role, doctorId, wardId)).sortedBy { it.patient.patientNumber }
    }
}

class InpatientHintMutation : Mutation {
    @GraphQLDescription("UC-091 A2：自分の職種では答えられない入院の手がかりを、別の職種に振り分け直す")
    fun reassignCalculationHint(id: Long, responsibleRole: ResponsibleRole): CalculationHintView = CalculationHints.view(listOf(InpatientHints.reassign(id, responsibleRole))).single()
}
