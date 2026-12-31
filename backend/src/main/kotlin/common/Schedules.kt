package com.sunlightjetrans.kurasecon.medi.common

import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction

/** 決まった日時に始まる仕事。dueDate は、その日時までに始めるべき、最後の回の日付 */
class Schedule(val topic: Topic, val dueDate: (now: OffsetDateTime) -> LocalDate)

/** 決まった日時の仕事を、医療機関ごとにキューに入れる。止まっていた間の分は、最後の 1 回だけを入れる */
class Scheduler(private val schedules: List<Schedule>) {
    private object Institutions : Table("medical_institution") {
        val id = long("id")
    }

    fun run() {
        val now = AppClock.now()
        val institutions = transaction {
            exec("SELECT set_config('app.queue_worker', 'on', true)") { it.next() }
            Institutions.select(Institutions.id).map { it[Institutions.id] }
        }
        for (institution in institutions) {
            institutionTransaction(institution) {
                serialize("schedule")
                for (schedule in schedules) {
                    val target = schedule.dueDate(now).toEpochDay()
                    val isDone = JobQueueTable.selectAll()
                        .where { (JobQueueTable.medicalInstitutionId eq institution) and (JobQueueTable.topic eq schedule.topic.name) and (JobQueueTable.targetId eq target) }.limit(1).any()
                    if (!isDone) enqueue(schedule.topic, target)
                }
            }
        }
    }
}
