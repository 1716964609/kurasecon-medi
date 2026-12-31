package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.common.enqueue
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.time.LocalDate
import java.time.OffsetDateTime

class DischargeMutation : Mutation {
    @GraphQLDescription("UC-025：退院予定日を登録する。予定が変わったときも使う（A1）。同じ日に次の患者が入るときは、時刻も plannedAt に入れる（BR-280）")
    fun planDischarge(hospitalizationId: Long, plannedOn: LocalDate, plannedAt: OffsetDateTime? = null): HospitalizationView {
        val record = Hospitalizations.requireStaying(hospitalizationId)
        if (plannedOn < record.admittedOn!!) reject("退院予定日が、入院日より前です")
        if (plannedAt != null && plannedAt.toJstDate() != plannedOn) reject("退院予定の日付と日時が合いません")
        return save(record.copy(status = HospitalizationStatus.退院予定, dischargedOn = plannedOn, dischargedAt = plannedAt))
    }

    @GraphQLDescription("UC-025：退院先を入れて、退院を完了する。食事は当日の夕食で止まる（BR-054）。日時を dischargedAt に入れる。日付も日時も省けば今。日付だけを入れると、時刻は残らない")
    fun completeDischarge(hospitalizationId: Long, dischargeDestination: String, dischargedOn: LocalDate? = null, dischargedAt: OffsetDateTime? = null): HospitalizationView {
        val record = Hospitalizations.requireStaying(hospitalizationId)
        val at = dischargedAt ?: AppClock.now().takeIf { dischargedOn == null }
        val date = dischargedOn ?: at!!.toJstDate()
        val locations = Hospitalizations.locations(record.id)
        val departments = Hospitalizations.departments(record.id)
        validate {
            check(dischargeDestination.isNotBlank()) { "退院先を入力してください" }
            check(date <= AppClock.today()) { "まだ来ていない日では、退院を完了できません" }
            check(at == null || !at.isAfter(AppClock.now()) || date > AppClock.today()) { "まだ来ていない日時では、退院を完了できません" }
            check(at == null || at.toJstDate() == date) { "退院の日付と日時が合いません" }
            check(date >= record.admittedOn!!) { "退院日が、入院日より前です" }
            check(locations.all { it.isCompleted } && departments.all { it.isCompleted }) { "予定のままの転棟または転科があります。完了するか、予定を削除してください" }
            check(at == null || locations.none { it.isCompleted && it.movedAt!!.toJstDate() == date && it.movedAt.isAfter(at) }) { "退院の日時が、入院または最後の移動より前です" }
            check(locations.none { it.isCompleted && it.movedAt!!.toJstDate() > date } && departments.none { it.isCompleted && it.startDate!! > date }) { "退院日より後に、転棟または転科があります" }
        }
        return save(record.copy(status = HospitalizationStatus.退院済, dischargedOn = date, dischargedAt = at, dischargeDestination = dischargeDestination.trim()))
    }

    @GraphQLDescription("UC-025 A3：退院、または退院の予定を取り消し、入院中に戻す。退院で止めた食事は、続く状態に戻る")
    fun cancelDischarge(hospitalizationId: Long): HospitalizationView {
        val record = HospitalizationTable.lock(hospitalizationId)
        if (record.status != HospitalizationStatus.退院済 && record.status != HospitalizationStatus.退院予定) reject("退院も、退院の予定も登録されていません")
        return save(record.copy(status = HospitalizationStatus.入院中, dischargedOn = null, dischargedAt = null, dischargeDestination = null))
    }

    private fun save(record: Hospitalization): HospitalizationView {
        val saved = BedOccupancy.guarding(record.id) { HospitalizationTable.save(record) }
        enqueue(Topic.入院の内容変更, saved.id)
        return Hospitalizations.view(saved)
    }
}
