package com.sunlightjetrans.kurasecon.medi.common

import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.vendors.ForUpdateOption
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import org.slf4j.LoggerFactory

object JobQueueTable : Table("job_queue") {
    val id = long("id").autoIncrement()
    val medicalInstitutionId = long("medical_institution_id")
    val topic = varchar("topic", 50)
    val targetId = long("target_id")
    val enqueuedAt = timestampWithTimeZone("enqueued_at")
    val finishedAt = timestampWithTimeZone("finished_at").nullable()
    val attempts = integer("attempts")
    val lastError = varchar("last_error", 500).nullable()
    override val primaryKey = PrimaryKey(id)
}

/** キューに入れる仕事の種類。前のモジュールは、誰が受け取るかを知らない（C-002） */
enum class Topic {
    /** 対象は医療機関 */
    医療機関の登録,
    診察終了,
    外来会計の内容変更,
    オーダーの内容変更,
    入院の内容変更,

    /** 入院の記録か評価を、直したか消した。対象は入院 */
    入院の記録の変更,

    /** 登録、変更、承認、破棄。対象は患者 */
    傷病名の変更,

    /** 「行っていない」と答えた。対象は手がかり */
    入院の手がかりへの答え,
    投与の実施,

    /** 保険、公費、限度額、減免の変更。対象は患者 */
    患者の負担の変更,

    /** 医療保険、労災・自賠責、公費の変更。対象は患者 */
    患者の保険の変更,

    /** 事故の支払方法を決めた、または変えた。対象は事故 */
    事故の支払方法の変更,
    入院費用の取り込み,
    入院費用の再計算,
    入院一括処理,
    請求ファイル作成,

    /** 対象は、始める日（1970-01-01 からの日数） */
    施設基準の毎月の確認,

    /** 対象は、費用を取り込む日（1970-01-01 からの日数） */
    入院費用の毎日の取り込み,
}

fun interface JobHandler {
    /** 医療機関の範囲のトランザクションの中で呼ばれる */
    fun handle(targetId: Long)
}

class JobHandlers(val byTopic: Map<Topic, List<JobHandler>>)

/** 呼び出し元と同じトランザクションで書く。取り消されれば、通知も消える */
fun enqueue(topic: Topic, targetId: Long) {
    val institution = institutionId()
    JobQueueTable.insert {
        it[medicalInstitutionId] = institution
        it[JobQueueTable.topic] = topic.name
        it[JobQueueTable.targetId] = targetId
        it[enqueuedAt] = AppClock.now()
        it[attempts] = 0
    }
}

class QueueWorker(private val handlers: JobHandlers) {
    private val log = LoggerFactory.getLogger(QueueWorker::class.java)

    /** 待っている仕事を古い順にすべて処理する。処理した数を返す */
    fun drain(): Int {
        var count = 0
        while (runNext()) count++
        return count
    }

    /** 待っている仕事を、一つだけ処理する */
    fun step(): Boolean = runNext()

    private data class Job(val id: Long, val institutionId: Long, val topic: String, val targetId: Long, val attempts: Int)

    private fun runNext(): Boolean = transaction {
        maxAttempts = 1
        exec("SELECT set_config('app.queue_worker', 'on', true)") { it.next() }
        val job = JobQueueTable.selectAll()
            .where { JobQueueTable.finishedAt.isNull() and (JobQueueTable.attempts less MAX_ATTEMPTS) }
            .orderBy(JobQueueTable.id)
            .limit(1)
            .forUpdate(ForUpdateOption.PostgreSQL.ForUpdate(ForUpdateOption.PostgreSQL.MODE.SKIP_LOCKED))
            .singleOrNull()
            ?.let {
                Job(
                    it[JobQueueTable.id],
                    it[JobQueueTable.medicalInstitutionId],
                    it[JobQueueTable.topic],
                    it[JobQueueTable.targetId],
                    it[JobQueueTable.attempts],
                )
            } ?: return@transaction false
        // 別のトランザクションで処理するので、失敗しても仕事の記録は残る
        val error = runCatching { run(job) }.exceptionOrNull()
        if (error != null) log.error("キューの仕事に失敗した：id={}, topic={}, 種類={}", job.id, job.topic, error.javaClass.simpleName)
        val finished: OffsetDateTime? = if (error == null) AppClock.now() else null
        JobQueueTable.update({ JobQueueTable.id eq job.id }) {
            it[finishedAt] = finished
            it[attempts] = job.attempts + 1
            it[lastError] = error?.javaClass?.simpleName
        }
        true
    }

    private fun run(job: Job) {
        for (handler in handlers.byTopic[Topic.valueOf(job.topic)].orEmpty()) {
            institutionTransaction(job.institutionId) { handler.handle(job.targetId) }
        }
    }

    private companion object {
        const val MAX_ATTEMPTS = 5
    }
}
