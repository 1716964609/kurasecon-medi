package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.common.enqueue
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime

data class TransferInput(
    @GraphQLDescription("移動する日時") val movedAt: OffsetDateTime,
    val wardId: Long,
    @GraphQLDescription("病室。予定の段階では空でもよい") val roomId: Long? = null,
    val bedPosition: Int? = null,
    @GraphQLDescription("変更後の室料差額。空なら、病室に登録した額を使う") val roomCharge: BigDecimal? = null,
)

data class DepartmentChangeInput(
    @GraphQLDescription("転科日") val startDate: LocalDate,
    val departmentId: Long,
    val doctorId: Long,
)

@GraphQLDescription("移動歴。完了していないものは予定")
data class MovementHistory(val locations: List<HospitalizationLocation>, val departments: List<HospitalizationDepartment>)

class TransferQuery : Query {
    @GraphQLDescription("UC-024：転棟、転室、転科の履歴と予定")
    fun movementHistory(hospitalizationId: Long): MovementHistory {
        HospitalizationTable.get(hospitalizationId)
        return MovementHistory(Hospitalizations.locations(hospitalizationId), Hospitalizations.departments(hospitalizationId))
    }
}

class TransferMutation : Mutation {
    @GraphQLDescription("UC-024：転棟または転室の予定を登録する。完了するまで、居場所も費用も変わらない（BR-053）")
    fun planTransfer(hospitalizationId: Long, input: TransferInput): HospitalizationLocation {
        val record = Hospitalizations.requireStaying(hospitalizationId)
        checkTransfer(record, input.movedAt)
        if (input.roomCharge != null && input.roomCharge < BigDecimal.ZERO) reject("室料差額は 0 円以上にしてください")
        val bed = Hospitalizations.requireUsableBed(input.wardId, input.roomId, input.bedPosition, input.movedAt.toJstDate())
        return BedOccupancy.guarding(record.id) {
            HospitalizationLocationTable.add(HospitalizationLocation(0, record.id, bed.wardId, bed.roomId, input.bedPosition, input.movedAt, false, input.roomCharge ?: chargeOf(bed.roomId)))
        }
    }

    @GraphQLDescription("UC-024：移動の後に完了し、居場所を確定する。予定と違ったときは、実際の内容を渡す")
    fun completeTransfer(id: Long, actual: TransferInput? = null): HospitalizationView {
        val plan = HospitalizationLocationTable.lock(id)
        if (plan.isCompleted) reject("この移動は完了しています")
        val record = Hospitalizations.requireStaying(plan.hospitalizationId)
        val new = if (actual == null) plan else plan.copy(
            wardId = actual.wardId, roomId = actual.roomId, bedPosition = actual.bedPosition, movedAt = actual.movedAt, roomCharge = actual.roomCharge ?: chargeOf(actual.roomId),
        )
        val at = new.movedAt!!
        checkTransfer(record, at)
        validate {
            check(!at.isAfter(AppClock.now())) { "まだ来ていない日時の移動は、完了できません" }
            check(new.roomId != null) { "病室を決めてから、移動を完了してください" }
        }
        val bed = Hospitalizations.requireUsableBed(new.wardId, new.roomId, new.bedPosition, at.toJstDate())
        BedOccupancy.guarding(record.id) { HospitalizationLocationTable.save(new.copy(wardId = bed.wardId, roomId = bed.roomId, isCompleted = true)) }
        enqueue(Topic.入院の内容変更, record.id)
        return Hospitalizations.view(record)
    }

    @GraphQLDescription("UC-024 A1：転棟または転室の予定を削除する")
    fun cancelTransfer(id: Long): Boolean {
        val plan = HospitalizationLocationTable.lock(id)
        if (plan.isCompleted) reject("完了した移動は削除できません")
        requireNotAdmissionPlan(plan.hospitalizationId)
        // 移動しなければ、いまの病床を使い続ける
        BedOccupancy.guarding(plan.hospitalizationId) { HospitalizationLocationTable.remove(id) }
        return true
    }

    @GraphQLDescription("UC-024：転科または担当医の変更の予定を登録する")
    fun planDepartmentChange(hospitalizationId: Long, input: DepartmentChangeInput): HospitalizationDepartment {
        val record = Hospitalizations.requireStaying(hospitalizationId)
        checkDepartment(record, input.departmentId, input.doctorId, input.startDate)
        return HospitalizationDepartmentTable.add(HospitalizationDepartment(0, record.id, input.departmentId, input.doctorId, input.startDate, false))
    }

    @GraphQLDescription("UC-024：転科または担当医の変更を完了する。その日から、新しい診療科になる")
    fun completeDepartmentChange(id: Long, actual: DepartmentChangeInput? = null): HospitalizationView {
        val plan = HospitalizationDepartmentTable.lock(id)
        if (plan.isCompleted) reject("この転科は完了しています")
        val record = Hospitalizations.requireStaying(plan.hospitalizationId)
        val new = if (actual == null) plan else plan.copy(departmentId = actual.departmentId, doctorId = actual.doctorId, startDate = actual.startDate)
        checkDepartment(record, new.departmentId, new.doctorId, new.startDate!!)
        if (new.startDate > AppClock.today()) reject("まだ来ていない日の転科は、完了できません")
        HospitalizationDepartmentTable.save(new.copy(isCompleted = true))
        enqueue(Topic.入院の内容変更, record.id)
        return Hospitalizations.view(record)
    }

    @GraphQLDescription("UC-024 A1：転科または担当医の変更の予定を削除する")
    fun cancelDepartmentChange(id: Long): Boolean {
        val plan = HospitalizationDepartmentTable.lock(id)
        if (plan.isCompleted) reject("完了した転科は削除できません")
        requireNotAdmissionPlan(plan.hospitalizationId)
        HospitalizationDepartmentTable.remove(id)
        return true
    }

    private fun chargeOf(roomId: Long?) = roomId?.let { RoomTable.get(it).roomCharge }

    /** 入院の予定の病棟と診療科は、入院の登録の一部である */
    private fun requireNotAdmissionPlan(hospitalizationId: Long) {
        if (HospitalizationTable.get(hospitalizationId).status == HospitalizationStatus.入院予定) reject("入院の予定は、入院の登録で直してください")
    }

    private fun checkTransfer(record: Hospitalization, at: OffsetDateTime) {
        val last = Hospitalizations.locations(record.id).last { it.isCompleted }
        if (!at.isAfter(last.movedAt)) reject("移動の日時は、最後に完了した移動より後にしてください")
    }

    private fun checkDepartment(record: Hospitalization, departmentId: Long, doctorId: Long, date: LocalDate) {
        val last = Hospitalizations.departments(record.id).last { it.isCompleted }
        if (date < last.startDate!!) reject("転科日は、最後に完了した転科より前にできません")
        departmentMaster.requireUsable(departmentId, date)
        Hospitalizations.requireDoctorOn(doctorId, date)
    }
}
