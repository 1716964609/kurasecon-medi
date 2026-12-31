package com.sunlightjetrans.kurasecon.medi.common

import org.jetbrains.exposed.v1.core.LongColumnType
import org.jetbrains.exposed.v1.core.Transaction
import org.jetbrains.exposed.v1.core.VarCharColumnType
import org.jetbrains.exposed.v1.core.statements.StatementInterceptor
import org.jetbrains.exposed.v1.jdbc.JdbcTransaction
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager
import org.jetbrains.exposed.v1.jdbc.transactions.inTopLevelTransaction

/** ログイン中の職員 */
data class Actor(
    val staffId: Long,
    val medicalInstitutionId: Long,
    val email: String,
    val isDoctor: Boolean,
    val occupation: String?,
    val permissions: Set<String>,
)

/** リクエストから本人を確かめる。カルテのモジュールが実装する */
fun interface Authenticator {
    /** 認証情報がなければ null。正しくなければ例外。トランザクションの中で呼ぶ */
    fun authenticate(accessToken: String?, medicalInstitutionId: Long?): Actor?
}

private val currentActor = ThreadLocal<Actor?>()

/** ログイン中の職員。ログインしていなければ断る */
fun actor(): Actor = currentActor.get() ?: reject("ログインが必要です", code = ErrorCode.UNAUTHENTICATED)
fun actorOrNull(): Actor? = currentActor.get()

/** 取り消せない処理は、トランザクションが確定した後に行う */
fun afterCommit(action: () -> Unit) {
    TransactionManager.current().registerInterceptor(object : StatementInterceptor {
        override fun afterCommit(transaction: Transaction) = action()
    })
}

fun requirePermission(permission: String) {
    if (permission !in actor().permissions) reject("「$permission」の権限がありません", code = ErrorCode.FORBIDDEN)
}

fun requireDoctor(operation: String, rule: String? = null) {
    if (!actor().isDoctor) reject("${operation}は医師だけができます", rule, ErrorCode.FORBIDDEN)
}

/**
 * 設定は SET LOCAL と同じで、トランザクションが終わると消える。接続プールの中に残らない（NFR-011）。
 */
private fun JdbcTransaction.setLocal(name: String, value: String) {
    exec(
        "SELECT set_config(?, ?, true)",
        listOf(VarCharColumnType() to name, VarCharColumnType() to value),
    ) { it.next() }
}

private fun JdbcTransaction.useInstitution(id: Long?) = setLocal("app.medical_institution_id", id?.toString().orEmpty())

/** 1 回のリクエストを一つのトランザクションで処理する。認証も同じトランザクションの中で行う */
fun <T> requestTransaction(authenticate: () -> Actor?, block: JdbcTransaction.() -> T): T = inTopLevelTransaction {
    maxAttempts = 1
    val actor = authenticate()
    currentActor.set(actor)
    try {
        useInstitution(actor?.medicalInstitutionId)
        block()
    } finally {
        currentActor.remove()
    }
}

/** 裏側の処理のために、一つの医療機関の範囲で、呼び出し元とは別のトランザクションを開く */
fun <T> institutionTransaction(medicalInstitutionId: Long, block: JdbcTransaction.() -> T): T = inTopLevelTransaction {
    maxAttempts = 1
    useInstitution(medicalInstitutionId)
    block()
}

/** ログインのときだけ使う。いまのトランザクションの中で、医療機関を一時的に切り替える */
fun <T> withInstitution(medicalInstitutionId: Long, block: () -> T): T {
    val tx = TransactionManager.current()
    val previous = tx.currentInstitutionId()
    tx.useInstitution(medicalInstitutionId)
    try {
        return block()
    } finally {
        tx.useInstitution(previous)
    }
}

private fun JdbcTransaction.currentInstitutionId(): Long? =
    exec("SELECT current_institution_id()") { rs -> if (rs.next()) rs.getLong(1).takeUnless { rs.wasNull() } else null }

fun institutionId(): Long = TransactionManager.current().currentInstitutionId()
    ?: reject("医療機関が選ばれていません", code = ErrorCode.UNAUTHENTICATED)

/** 番号の割り当てなど、同時に行うと壊れる処理を順番に行う。トランザクションの終わりまで有効 */
fun serialize(key: String) {
    TransactionManager.current().exec(
        "SELECT pg_advisory_xact_lock(hashtext(?), ?::int)",
        listOf(VarCharColumnType() to key, LongColumnType() to (institutionId() % Int.MAX_VALUE)),
    ) { it.next() }
}
