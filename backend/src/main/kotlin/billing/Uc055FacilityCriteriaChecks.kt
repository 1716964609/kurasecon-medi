package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.JobHandler
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.parseYearMonth
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.common.serialize
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.MASTER_EDIT
import com.sunlightjetrans.kurasecon.medi.karte.StaffTable
import com.sunlightjetrans.kurasecon.medi.karte.Ward
import com.sunlightjetrans.kurasecon.medi.karte.WardTable
import com.sunlightjetrans.kurasecon.medi.karte.placeId
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.lessEq

/** 並びは、よいものから悪いものへ */
@GraphQLDescription("色の印。緑は適合、黄は一時的変動、赤は不適合、灰は未確認")
enum class CriterionMark { 緑, 黄, 灰, 赤 }

@GraphQLDescription("施設基準の一つの条件の、ある月の状態")
data class CriterionStatus(
    val criterion: FacilityCriterion,
    val mark: CriterionMark,
    @GraphQLDescription("その月の結果。まだなければ、引き継いだ前月の結果") val result: FacilityCriterionResult?,
    @GraphQLDescription("その月の結果がなく、前月の状態を引き継いでいる") val isUnconfirmed: Boolean,
    @GraphQLDescription("システムが計算する条件か。違えば、職員が分子と分母を入れる") val isAutomatic: Boolean,
    @GraphQLDescription("基準までの余裕。足りないときは負の数") val margin: BigDecimal?,
    @GraphQLDescription("続けて満たしていない月の数（A1）") val unmetMonths: Int,
    @GraphQLDescription("認められる月数（BR-140）。規定がなければ 0") val toleratedMonths: Int,
    @GraphQLDescription("このまま満たさないときの、変更の届出の期限") val changeDueOn: LocalDate?,
    @GraphQLDescription("期限までに届け出たとき、新しい入院料に変わる日") val changeEffectiveFrom: LocalDate?,
)

@GraphQLDescription("届け出ている施設基準の、ある月の状態")
data class StandardStatus(
    val standard: FacilityStandard,
    val ward: Ward?,
    @GraphQLDescription("条件の中で、いちばん悪い印") val mark: CriterionMark,
    val criteria: List<CriterionStatus>,
    @GraphQLDescription("まだ終わっていない用件") val tasks: List<FacilityTask>,
)

@GraphQLDescription("期限が近い用件")
data class FacilityTaskNotice(
    val task: FacilityTask,
    val standard: FacilityStandard?,
    @GraphQLDescription("期限までの日数。過ぎていれば負の数") val daysLeft: Int,
    @GraphQLDescription("何日前の知らせか。30、7、1 のどれか") val stage: Int,
)

data class FacilityTaskInput(
    val kind: FacilityTaskKind,
    val facilityStandardId: Long? = null,
    val formNumber: String? = null,
    val dueOn: LocalDate,
    val graceUntil: LocalDate? = null,
    val staffId: Long? = null,
)

@GraphQLDescription("変更の届出で、新しく算定する入院料")
data class ReplacementStandardInput(
    val name: String,
    val notation: String? = null,
    val nursingRatio: Int? = null,
    val nursingNeedType: FacilityStandardNursingNeedType? = null,
)

@GraphQLDescription("変更の届出の結果")
data class FacilityChange(
    @GraphQLDescription("前の入院料。終了日が入る") val ended: FacilityStandard,
    @GraphQLDescription("新しい入院料。受理番号を登録するまでは審査中") val replacement: FacilityStandard,
    @GraphQLDescription("条件を満たさないので、算定を止めた施設基準") val stopped: List<FacilityStandard>,
)

object FacilityChecks {
    private val STAGES = listOf(1, 7, 30)

    fun requireFinished(yearMonth: String): YearMonth = parseYearMonth(yearMonth).also { if (it > YearMonth.from(AppClock.today())) reject("まだ来ていない月です") }

    /** 手順 1：前の月の実績を計算し、近い期限の用件を作る */
    fun run(today: LocalDate) {
        val month = YearMonth.from(today).minusMonths(1).toString()
        serialize("facility-criteria")
        WardTable.listAll().filter(NursingNeeds::isTarget).distinctBy { it.placeId }.forEach { NursingNeeds.store(it, month) }
        FacilityCriteria.calculateAll(month)
        FacilityTasks.prepare(today)
    }

    fun recalculate(yearMonth: String) {
        requireFinished(yearMonth)
        serialize("facility-criteria")
        FacilityCriteria.calculateAll(yearMonth)
    }

    /** 手順 2、3 */
    fun statuses(yearMonth: String): List<StandardStatus> {
        val month = parseYearMonth(yearMonth)
        val standards = FacilityStandards.acceptedOn(month.atEndOfMonth())
        val criteria = FacilityCriteria.criteriaOn(standards.mapNotNull { it.notation }.distinct(), month.atEndOfMonth())
        val results = FacilityCriteria.recent(criteria.map { it.id }, month).groupBy { it.facilityCriterionId to it.wardId }
        val tasks = FacilityTaskTable.list { (FacilityTaskTable.facilityStandardId inList standards.map { it.id }) and FacilityTaskTable.completedOn.isNull() }.sortedBy { it.dueOn }.groupBy { it.facilityStandardId }
        val wards = WardTable.listByIds(standards.mapNotNull { it.wardId })
        val byNotation = criteria.sortedBy { it.id }.groupBy { it.notation }
        return standards.sortedBy { it.id }.map { standard ->
            val own = byNotation[standard.notation].orEmpty().map { status(it, results[it.id to standard.wardId].orEmpty(), month) }
            StandardStatus(standard, standard.wardId?.let(wards::getValue), own.maxOfOrNull { it.mark } ?: CriterionMark.灰, own, tasks[standard.id].orEmpty())
        }
    }

    private fun status(criterion: FacilityCriterion, results: List<FacilityCriterionResult>, month: YearMonth): CriterionStatus {
        val current = results.singleOrNull { it.yearMonth == month.toString() }
        val shown = current ?: results.singleOrNull { it.yearMonth == month.minusMonths(1).toString() }
        val mark = when (current?.judgement) {
            FacilityCriterionResultJudgement.適合 -> CriterionMark.緑
            FacilityCriterionResultJudgement.一時的変動 -> CriterionMark.黄
            FacilityCriterionResultJudgement.不適合 -> CriterionMark.赤
            null -> CriterionMark.灰
        }
        val due = current?.takeIf { it.judgement != FacilityCriterionResultJudgement.適合 }?.let { changeDue(criterion, it, results, month) }
        val margin = shown?.let { if (criterion.comparison == FacilityCriterionComparison.以上) it.value - criterion.threshold else criterion.threshold - it.value }
        return CriterionStatus(
            criterion, mark, shown, current == null, FacilityCriteria.isAutomatic(criterion), margin, FacilityCriteria.unmetMonths(results, month), FacilityCriteria.toleratedMonths(criterion),
            due, due?.let { YearMonth.from(it).plusMonths(1).atDay(1) },
        )
    }

    /**
     * 満たさなくなった月の翌月に届け出る。一時的変動の間は、認められる最後の月の次の月に満たさなくなったとして数える
     * 出典：保医発 0305 第 7 号（令和 8 年 3 月 5 日）第 3 の 1 と 2
     */
    private fun changeDue(criterion: FacilityCriterion, result: FacilityCriterionResult, results: List<FacilityCriterionResult>, month: YearMonth): LocalDate {
        val remaining = if (result.judgement == FacilityCriterionResultJudgement.一時的変動) FacilityCriteria.toleratedMonths(criterion) - FacilityCriteria.unmetMonths(results, month) + 1 else 0
        return month.plusMonths(remaining + 1L).atEndOfMonth()
    }

    private fun requireStandard(standardId: Long, month: YearMonth): FacilityStandard {
        val standard = FacilityStandardTable.lock(standardId)
        if (FacilityStandards.acceptedOn(month.atEndOfMonth()).none { it.id == standard.id }) reject("$month に算定している施設基準ではありません")
        return standard
    }

    private fun requireCriterion(criterionId: Long, standard: FacilityStandard): FacilityCriterion =
        FacilityCriterionTable.get(criterionId).also { if (it.notation != standard.notation) reject("${standard.name}の条件ではありません") }

    fun enter(standardId: Long, criterionId: Long, yearMonth: String, numerator: BigDecimal, denominator: BigDecimal): FacilityCriterionResult {
        val month = requireFinished(yearMonth)
        // 届け出る前の施設基準にも、実績を入れられる（UC-056 手順 2）
        val standard = FacilityStandardTable.get(standardId).takeIf { it.status == FacilityStandardStatus.準備中 } ?: requireStandard(standardId, month)
        val criterion = requireCriterion(criterionId, standard)
        if (FacilityCriteria.isAutomatic(criterion)) reject("この条件は、実績から自動で計算します")
        if (numerator.signum() < 0 || denominator.signum() <= 0) reject("分子は 0 以上、分母は 0 より大きい数にしてください")
        return FacilityCriteria.enter(criterion, standard.wardId, month, numerator, denominator)
    }

    /** 手順 4、5 */
    fun decide(standardId: Long, criterionId: Long, yearMonth: String, decision: FacilityCriterionResultDecision): FacilityCriterionResult {
        val month = parseYearMonth(yearMonth)
        val standard = requireStandard(standardId, month)
        val criterion = requireCriterion(criterionId, standard)
        val results = FacilityCriteria.recent(listOf(criterionId), month).filter { it.wardId == standard.wardId }
        val current = results.singleOrNull { it.yearMonth == yearMonth } ?: reject("$yearMonth の結果がまだありません。計算するか、入力してください")
        if (current.judgement != FacilityCriterionResultJudgement.適合) {
            val due = if (decision == FacilityCriterionResultDecision.変更届) month.plusMonths(1).atEndOfMonth() else changeDue(criterion, current, results, month)
            FacilityTasks.setChangeDue(standard, due, actor().staffId)
        }
        return FacilityCriterionResultTable.save(current.copy(decision = decision))
    }

    /** A3 */
    fun change(standardId: Long, yearMonth: String, submittedOn: LocalDate, input: ReplacementStandardInput, formNumber: String?): FacilityChange {
        validate {
            check(submittedOn <= AppClock.today()) { "提出日が、まだ来ていない日です" }
            check(YearMonth.from(submittedOn) >= parseYearMonth(yearMonth)) { "提出日が、条件を満たさなくなった月より前です" }
            check(input.name.isNotBlank()) { "新しい入院料の名称を入力してください" }
            check(input.nursingRatio == null || input.nursingRatio in 1..30) { "看護配置の区分は 1～30 で入力してください" }
        }
        val month = parseYearMonth(yearMonth)
        val old = requireStandard(standardId, month)
        val from = OpenDays.startOf(submittedOn)
        if (from <= old.validFrom || (old.validTo != null && old.validTo < from)) reject("$from には、この施設基準を算定していません")
        val unmet = statuses(yearMonth).filter { status -> status.standard.id != old.id && status.standard.wardId == old.wardId && status.criteria.any { it.mark == CriterionMark.赤 } }
        val stopped = unmet.map { FacilityStandardTable.save(it.standard.copy(suspendedFrom = YearMonth.from(from).toString(), suspendedTo = null)) }
        val ended = FacilityStandardTable.save(old.copy(validTo = from.minusDays(1)))
        val replacement = FacilityStandardTable.add(
            FacilityStandard(
                0, institutionId(), old.wardId, input.name.trim(), input.notation?.ifBlank { null }, input.nursingRatio, input.nursingNeedType, previousStandardId = old.id,
                submittedOn = submittedOn, status = FacilityStandardStatus.審査中, validFrom = from,
            ),
        )
        FacilityTasks.completeChange(old, submittedOn, formNumber?.ifBlank { null }, actor().staffId)
        return FacilityChange(ended, replacement, stopped)
    }

    fun notices(): List<FacilityTaskNotice> {
        val today = AppClock.today()
        val until = today.plusDays(STAGES.last().toLong())
        val tasks = FacilityTaskTable.list { FacilityTaskTable.completedOn.isNull() and (FacilityTaskTable.dueOn lessEq until) }.sortedWith(compareBy({ it.dueOn }, { it.id }))
        val standards = FacilityStandardTable.listByIds(tasks.mapNotNull { it.facilityStandardId })
        return tasks.map { task ->
            val days = ChronoUnit.DAYS.between(today, task.dueOn).toInt()
            FacilityTaskNotice(task, task.facilityStandardId?.let(standards::getValue), days, STAGES.first { days <= it })
        }
    }

    fun record(id: Long?, input: FacilityTaskInput): FacilityTask {
        if (input.graceUntil != null && input.graceUntil < input.dueOn) reject("猶予される提出日が、期限より前です")
        input.facilityStandardId?.let(FacilityStandardTable::get)
        input.staffId?.let(StaffTable::get)
        val old = id?.let(FacilityTaskTable::lock)
        if (old?.completedOn != null) reject("終わった用件は変えられません")
        val task = FacilityTask(id ?: 0, institutionId(), input.facilityStandardId, input.kind, input.formNumber?.ifBlank { null }, input.dueOn, input.graceUntil, null, input.staffId)
        return if (old == null) FacilityTaskTable.add(task) else FacilityTaskTable.save(task)
    }

    fun complete(id: Long, completedOn: LocalDate?): FacilityTask {
        val task = FacilityTaskTable.lock(id)
        val date = completedOn ?: AppClock.today()
        if (task.completedOn != null) reject("この用件はもう終わっています")
        if (date > AppClock.today()) reject("完了日が、まだ来ていない日です")
        return FacilityTaskTable.save(task.copy(completedOn = date))
    }
}

/** 毎月 1 日の計算（手順 1） */
val checkFacilityCriteria = JobHandler { FacilityChecks.run(LocalDate.ofEpochDay(it)) }

class FacilityCheckQuery : Query {
    @GraphQLDescription("UC-055：届け出ている施設基準の、ある月の状態。月を省けば前の月")
    fun facilityCriteriaStatus(yearMonth: String? = null): List<StandardStatus> = FacilityChecks.statuses(yearMonth ?: YearMonth.from(AppClock.today()).minusMonths(1).toString())

    @GraphQLDescription("UC-055：届出の用件。includesCompleted なら、終わったものも含む")
    fun facilityTasks(includesCompleted: Boolean = false): List<FacilityTask> =
        (if (includesCompleted) FacilityTaskTable.listAll() else FacilityTaskTable.list { FacilityTaskTable.completedOn.isNull() }).sortedWith(compareBy({ it.dueOn }, { it.id }))

    @GraphQLDescription("UC-055 A2：期限の 30 日前、7 日前、1 日前からの知らせ")
    fun facilityTaskNotices(): List<FacilityTaskNotice> = FacilityChecks.notices()
}

class FacilityCheckMutation : Mutation {
    @GraphQLDescription("UC-055：遅れて入った記録を反映するために、ある月の結果を計算し直す")
    fun recalculateFacilityCriteria(yearMonth: String): List<StandardStatus> {
        FacilityChecks.recalculate(yearMonth)
        return FacilityChecks.statuses(yearMonth)
    }

    @GraphQLDescription("UC-055：自動で計算できない条件の、分子と分母を入れる")
    fun enterCriterionResult(facilityStandardId: Long, facilityCriterionId: Long, yearMonth: String, numerator: BigDecimal, denominator: BigDecimal): FacilityCriterionResult =
        FacilityChecks.enter(facilityStandardId, facilityCriterionId, yearMonth, numerator, denominator)

    @GraphQLDescription("UC-055：対応を選ぶ。満たしていない条件には、変更の届出の期限を設定する")
    fun decideFacilityCriterion(facilityStandardId: Long, facilityCriterionId: Long, yearMonth: String, decision: FacilityCriterionResultDecision): FacilityCriterionResult =
        FacilityChecks.decide(facilityStandardId, facilityCriterionId, yearMonth, decision)

    @GraphQLDescription("UC-055 A3：変更の届出を提出した。yearMonth は、条件を満たさなかった月")
    fun submitFacilityChange(facilityStandardId: Long, yearMonth: String, submittedOn: LocalDate, replacement: ReplacementStandardInput, formNumber: String? = null): FacilityChange {
        requirePermission(MASTER_EDIT)
        return FacilityChecks.change(facilityStandardId, yearMonth, submittedOn, replacement, formNumber)
    }

    @GraphQLDescription("UC-055：届出の用件を登録する")
    fun registerFacilityTask(input: FacilityTaskInput): FacilityTask = FacilityChecks.record(null, input)

    @GraphQLDescription("UC-055：届出の用件の期限、様式、担当者を変える")
    fun updateFacilityTask(id: Long, input: FacilityTaskInput): FacilityTask = FacilityChecks.record(id, input)

    @GraphQLDescription("UC-055：届出の用件を終える")
    fun completeFacilityTask(id: Long, completedOn: LocalDate? = null): FacilityTask = FacilityChecks.complete(id, completedOn)
}
