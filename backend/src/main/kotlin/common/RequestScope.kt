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

private val currentVisitor = ThreadLocal<String?>()

/** BFF が X-Visitor-Id で送る、ブラウザごとの番号。届いたままの文字なので、形を確かめてから使う。ログに出さない */
fun visitorId(): String? = currentVisitor.get()

private val isRehearsing = ThreadLocal<Boolean?>()

/** 取り消せない処理は、トランザクションが確定した後に行う */
fun afterCommit(action: () -> Unit) {
    // 登録はセーブポイントまで戻しても消えないので、試すだけの処理の中では断る
    check(isRehearsing.get() != true) { "試すだけの処理の中で、確定した後の処理を登録しようとした" }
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

/** [block] を試しに動かし、結果を読んだら、データベースへの書き込みをすべて元に戻す。失敗しても、いまのトランザクションは続けられる */
fun <T> rehearse(block: () -> T): T {
    val connection = TransactionManager.current().connection
    val savepoint = connection.setSavepoint("rehearsal")
    val previous = isRehearsing.get()
    isRehearsing.set(true)
    try {
        return block()
    } finally {
        isRehearsing.set(previous)
        connection.rollback(savepoint)
    }
}

/** 1 本の SQL と、ロックを待つ時間に上限を付ける。[rehearse] の中で使うと、終わったときに元に戻る */
fun limitWaiting(statementMillis: Int, lockMillis: Int) = TransactionManager.current().run {
    setLocal("statement_timeout", "$statementMillis")
    setLocal("lock_timeout", "$lockMillis")
}

/** 1 回のリクエストを一つのトランザクションで処理する。認証も同じトランザクションの中で行う */
fun <T> requestTransaction(authenticate: () -> Actor?, visitorId: String? = null, block: JdbcTransaction.() -> T): T = inTopLevelTransaction {
    maxAttempts = 1
    val actor = authenticate()
    currentActor.set(actor)
    currentVisitor.set(visitorId)
    try {
        useInstitution(actor?.medicalInstitutionId)
        block()
    } finally {
        currentActor.remove()
        currentVisitor.remove()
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

/** [serialize] と同じ順番待ちに入る。ほかの処理が先に入っていれば、待たずに false を返す */
fun tryToSerialize(key: String): Boolean = TransactionManager.current().exec(
    "SELECT pg_try_advisory_xact_lock(hashtext(?), ?::int)",
    listOf(VarCharColumnType() to key, LongColumnType() to (institutionId() % Int.MAX_VALUE)),
) { it.next() && it.getBoolean(1) } == true
