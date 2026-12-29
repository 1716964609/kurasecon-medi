package com.sunlightjetrans.henrypoc.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.sunlightjetrans.henrypoc.common.AppClock
import com.sunlightjetrans.henrypoc.common.Topic
import com.sunlightjetrans.henrypoc.common.enqueue
import com.sunlightjetrans.henrypoc.common.reject
import com.sunlightjetrans.henrypoc.common.toJstDate
import com.sunlightjetrans.henrypoc.common.validate
import java.time.LocalDate

class DischargeMutation : Mutation {
    @GraphQLDescription("UC-025：退院予定日を登録する。予定が変わったときも使う（A1）")
    fun planDischarge(hospitalizationId: Long, plannedOn: LocalDate): HospitalizationView {
        val record = Hospitalizations.requireStaying(hospitalizationId)
        if (plannedOn < record.admittedOn!!) reject("退院予定日が、入院日より前です")
        return save(record.copy(status = HospitalizationStatus.退院予定, dischargedOn = plannedOn))
    }

    @GraphQLDescription("UC-025：退院先を入れて、退院を完了する。食事は当日の夕食で止まる（BR-054）")
    fun completeDischarge(hospitalizationId: Long, dischargeDestination: String, dischargedOn: LocalDate? = null): HospitalizationView {
        val record = Hospitalizations.requireStaying(hospitalizationId)
        val date = dischargedOn ?: AppClock.today()
        val locations = Hospitalizations.locations(record.id)
        val departments = Hospitalizations.departments(record.id)
        validate {
            check(dischargeDestination.isNotBlank()) { "退院先を入力してください" }
            check(date <= AppClock.today()) { "まだ来ていない日では、退院を完了できません" }
            check(date >= record.admittedOn!!) { "退院日が、入院日より前です" }
            check(locations.all { it.isCompleted } && departments.all { it.isCompleted }) { "予定のままの転棟または転科があります。完了するか、予定を削除してください" }
            check(locations.none { it.isCompleted && it.movedAt!!.toJstDate() > date } && departments.none { it.isCompleted && it.startDate!! > date }) { "退院日より後に、転棟または転科があります" }
        }
        return save(record.copy(status = HospitalizationStatus.退院済, dischargedOn = date, dischargeDestination = dischargeDestination.trim()))
    }

    @GraphQLDescription("UC-025 A3：退院、または退院の予定を取り消し、入院中に戻す。退院で止めた食事は、続く状態に戻る")
    fun cancelDischarge(hospitalizationId: Long): HospitalizationView {
        val record = HospitalizationTable.lock(hospitalizationId)
        if (record.status != HospitalizationStatus.退院済 && record.status != HospitalizationStatus.退院予定) reject("退院も、退院の予定も登録されていません")
        return save(record.copy(status = HospitalizationStatus.入院中, dischargedOn = null, dischargeDestination = null))
    }

    private fun save(record: Hospitalization): HospitalizationView {
        val saved = HospitalizationTable.save(record)
        enqueue(Topic.入院の内容変更, saved.id)
        return Hospitalizations.view(saved)
    }
}
