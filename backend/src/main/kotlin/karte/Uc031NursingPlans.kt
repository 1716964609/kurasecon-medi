package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.eq

data class NursingPlanInput(
    val nursingProblemId: Long,
    @GraphQLDescription("計画の内容。省けば、看護問題のひな型の文章を入れる") val plan: String? = null,
    @GraphQLDescription("開始日時。省けば今") val startedAt: OffsetDateTime? = null,
)

data class NursingPlanView(val plan: NursingPlan, val problem: NursingProblem)

class NursingPlanQuery : Query {
    @GraphQLDescription("UC-031：患者の看護計画。続いているものを先に、開始日時の順で返す")
    fun nursingPlans(patientId: Long): List<NursingPlanView> {
        PatientTable.get(patientId)
        val plans = NursingPlanTable.list { NursingPlanTable.patientId eq patientId }.sortedWith(compareBy({ it.endedAt != null }, { it.startedAt }, { it.id }))
        val problems = NursingProblemTable.listByIds(plans.map { it.nursingProblemId })
        return plans.map { NursingPlanView(it, problems.getValue(it.nursingProblemId)) }
    }
}

class NursingPlanMutation : Mutation {
    @GraphQLDescription("UC-031：看護計画を始める")
    fun registerNursingPlan(patientId: Long, input: NursingPlanInput): NursingPlanView {
        PatientTable.get(patientId)
        val problem = NursingProblemTable.get(input.nursingProblemId)
        val now = AppClock.now()
        val plan = NursingPlan(0, patientId, problem.id, input.plan ?: problem.template.orEmpty(), input.startedAt ?: now)
        validate {
            check(plan.plan.isNotBlank()) { "計画の内容を入力してください" }
            check(!plan.startedAt.isAfter(now)) { "まだ来ていない日時は、開始日時にできません" }
        }
        return NursingPlanView(NursingPlanTable.add(plan), problem)
    }

    @GraphQLDescription("UC-031：評価に合わせて、計画の内容を直す")
    fun updateNursingPlan(id: Long, plan: String): NursingPlanView = change(id) {
        if (it.endedAt != null) reject("終了した計画は変更できません。先に再開してください")
        if (plan.isBlank()) reject("計画の内容を入力してください")
        it.copy(plan = plan)
    }

    @GraphQLDescription("UC-031 A1：問題が解決したので、計画を終了する")
    fun endNursingPlan(id: Long, reason: String, endedAt: OffsetDateTime? = null): NursingPlanView = change(id) {
        val now = AppClock.now()
        val at = endedAt ?: now
        validate {
            check(it.endedAt == null) { "この計画は、終了済みです" }
            check(reason.isNotBlank()) { "終了の理由を入力してください" }
            check(!at.isBefore(it.startedAt)) { "終了日時が開始日時より前です" }
            check(!at.isAfter(now)) { "まだ来ていない日時は、終了日時にできません" }
        }
        it.copy(endedAt = at, endReason = reason)
    }

    @GraphQLDescription("UC-031 A2：問題が再び現れたので、計画を再開する。終了日時と理由は消える")
    fun reopenNursingPlan(id: Long): NursingPlanView = change(id) {
        if (it.endedAt == null) reject("この計画は、終了していません")
        it.copy(endedAt = null, endReason = null)
    }

    private fun change(id: Long, edit: (NursingPlan) -> NursingPlan): NursingPlanView {
        val saved = NursingPlanTable.save(edit(NursingPlanTable.lock(id)))
        return NursingPlanView(saved, NursingProblemTable.get(saved.nursingProblemId))
    }
}
