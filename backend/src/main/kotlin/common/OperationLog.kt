package com.sunlightjetrans.kurasecon.medi.common

import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone
import org.jetbrains.exposed.v1.jdbc.insert

/** アクセスと操作の記録（NFR-019）。患者の情報と入力の内容は書かない */
object OperationLogTable : Table("operation_log") {
    val medicalInstitutionId = long("medical_institution_id").nullable()
    val staffId = long("staff_id").nullable()
    val operation = varchar("operation", 200)
    val isSucceeded = bool("is_succeeded")
    val occurredAt = timestampWithTimeZone("occurred_at")
    // id を書かないのは、追加した行を読み返さないため。ログイン前の行は RLS で読めず、読み返すとエラーになる
}

/** いま選ばれている医療機関の範囲で書く */
fun writeOperationLog(actor: Actor?, operation: String, isSucceeded: Boolean) {
    OperationLogTable.insert {
        it[medicalInstitutionId] = actor?.medicalInstitutionId
        it[staffId] = actor?.staffId
        it[OperationLogTable.operation] = operation.take(200)
        it[OperationLogTable.isSucceeded] = isSucceeded
        it[occurredAt] = AppClock.now()
    }
}
