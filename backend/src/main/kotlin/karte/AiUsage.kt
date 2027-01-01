package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.visitorId
import io.ktor.server.config.ApplicationConfig
import java.sql.Connection
import java.time.LocalDate
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager

/** 回数を別々に数える、本物の AI の使い道 */
enum class AiFunction { 音声から記録, 薬の写真, 手引き }

/** 下書きと、写真を読んだ文字を作ったもの */
enum class AiSource {
    本物,

    /** 鍵がないので、代わりの実装で作った */
    見本,

    /** 回数を使い切ったので、代わりの実装で作った */
    上限で見本,

    /** AI が応答しなかったので、代わりの実装で作った */
    応答なしで見本,
}

data class AiRemaining(
    val function: AiFunction,
    @GraphQLDescription("今日、この人があと何回、本物の AI を使えるか。一人の残りと全体の残りの、少ないほう。空なら、このサーバーでは本物を使わない") val remaining: Int?,
)

/** 機能ごとの、1 日の上限。[total] はサーバー全体、[perVisitor] は一人 */
class AiLimits(val total: Int = 50, val perVisitor: Int = 5)

fun aiLimits(config: ApplicationConfig): AiLimits {
    fun limit(name: String, variable: String, default: Int): Int {
        val value = config.propertyOrNull("ai.$name")?.getString()?.trim().orEmpty().ifEmpty { return default }
        return checkNotNull(value.toIntOrNull()?.takeIf { it > 0 }) { "$variable には、1 以上の数を渡してください" }
    }
    val default = AiLimits()
    return AiLimits(limit("dailyLimit", "KURASECON_AI_DAILY_LIMIT", default.total), limit("dailyLimitPerVisitor", "KURASECON_AI_DAILY_LIMIT_PER_VISITOR", default.perVisitor))
}

/**
 * 本物の AI を使った回数。医療機関をまたいで数える。
 * [connect] は、数えるための新しい接続を開く。リクエストが使っている接続プールから 2 本目を借りると、同時に呼ばれたときに互いに待ち合って止まる。
 */
class AiUsage(private val limits: AiLimits, private val connect: () -> Connection) {
    /** 使ってよければ数えて true、使い切っていれば false。リクエストが取り消されても数が残るように、すぐに確定する */
    fun start(function: AiFunction): Boolean {
        val visitor = visitor()
        val today = today()
        return connect().use { connection ->
            connection.autoCommit = false
            connection.createStatement().use { it.execute("SELECT pg_advisory_xact_lock(hashtext('ai_usage'))") }
            connection.prepareStatement("DELETE FROM ai_usage WHERE counted_on < ?").use {
                it.setObject(1, today)
                it.executeUpdate()
            }
            val isAllowed = remaining(connection, today, visitor).getValue(function) > 0
            if (isAllowed) connection.prepareStatement(COUNT).use {
                it.setObject(1, today)
                it.setString(2, function.name)
                it.setString(3, visitor)
                it.executeUpdate()
            }
            connection.commit()
            isAllowed
        }
    }

    /** 機能ごとの残り。一人の残りと全体の残りの、少ないほう */
    fun remaining(): Map<AiFunction, Int> = remaining(TransactionManager.current().connection.connection as Connection, today(), visitor())

    private fun remaining(connection: Connection, today: LocalDate, visitor: String): Map<AiFunction, Int> = connection.prepareStatement(USED).use { statement ->
        statement.setString(1, visitor)
        statement.setObject(2, today)
        val left = statement.executeQuery().use { rows ->
            buildMap { while (rows.next()) put(rows.getString(1), minOf(limits.total - rows.getInt(2), limits.perVisitor - rows.getInt(3))) }
        }
        AiFunction.entries.associateWith { (left[it.name] ?: minOf(limits.total, limits.perVisitor)).coerceAtLeast(0) }
    }

    /** 見本の職員は共用なので、ブラウザごとの番号で分ける。なければ職員の番号を使う */
    private fun visitor(): String = visitorId()?.trim()?.lowercase()?.takeIf(UUID_FORM::matches) ?: "staff:${actor().staffId}"

    /** 見本のデータを作り直す朝 5 時に、日が変わる */
    private fun today(): LocalDate = AppClock.now().minusHours(5).toLocalDate()

    private companion object {
        const val USED = "SELECT ai_function, sum(used_count), coalesce(sum(used_count) FILTER (WHERE visitor = ?), 0) FROM ai_usage WHERE counted_on = ? GROUP BY ai_function"
        const val COUNT = "INSERT INTO ai_usage (counted_on, ai_function, visitor, used_count) VALUES (?, ?, ?, 1) " +
            "ON CONFLICT (counted_on, ai_function, visitor) DO UPDATE SET used_count = ai_usage.used_count + 1"
        val UUID_FORM = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")
    }
}

/** [source] は、外に送らず、見本も使わなかったときだけ null */
data class MadeByAi<T>(val content: T, val source: AiSource?)

data class SpokenRecord(val transcript: String, val speech: SpeechDraft)

/**
 * 本物の AI と、代わりの実装を使い分ける。回数を使い切ったときと、AI が応答しないときは、断らずに [sample] で答える。
 * [assistant] は、鍵がなければ [sample] と同じもの。テストでは差し替える。
 */
class AiDesk(@Volatile var assistant: AiAssistant, private val sample: SimulatedAiAssistant, private val usage: AiUsage) {
    private val usesReal get() = assistant !== sample

    fun requireSafe() {
        if (assistant.learnsFromInput) reject("データを学習に使う設定の AI は使えません", "BR-074")
    }

    fun remaining(): List<AiRemaining> {
        val left = if (usesReal) usage.remaining() else emptyMap()
        return AiFunction.entries.map { AiRemaining(it, left[it]) }
    }

    fun recordFromSpeech(kind: AiDraftKind, recordings: List<ByteArray>): MadeByAi<SpokenRecord> {
        fun by(assistant: AiAssistant): SpokenRecord {
            val transcript = assistant.transcribe(kind, recordings)
            if (transcript.isBlank()) reject(NOT_HEARD)
            return SpokenRecord(transcript, assistant.draftFromSpeech(kind, transcript))
        }
        if (!canUseReal(AiFunction.音声から記録)) return bySample(::by)
        if (recordings.sumOf { it.size.toLong() } > MAX_RECORDING_BYTES) reject("録音は 1 分までです。短く録り直してください")
        if (!assistant.canTranscribe(recordings)) reject(NOT_HEARD)
        return byReal(AiFunction.音声から記録, ::by)
    }

    fun readPhoto(photo: ByteArray, mimeType: String): MadeByAi<PhotoText> {
        fun by(assistant: AiAssistant) = assistant.readPhoto(photo, mimeType)
        if (!canUseReal(AiFunction.薬の写真)) return bySample(::by)
        if (!assistant.canReadPhoto(mimeType)) return MadeByAi(PhotoText(ForeignMedicineReadingResult.読めない, emptyList()), null)
        return byReal(AiFunction.薬の写真, ::by)
    }

    private fun canUseReal(function: AiFunction) = usesReal && usage.remaining().getValue(function) > 0

    private fun <T> bySample(make: (AiAssistant) -> T) = MadeByAi(make(sample), if (usesReal) AiSource.上限で見本 else AiSource.見本)

    /** 残りを見てから数えるまでの間に、ほかの人が使い切ることがある */
    private fun <T> byReal(function: AiFunction, make: (AiAssistant) -> T): MadeByAi<T> {
        if (!usage.start(function)) return bySample(make)
        return try {
            MadeByAi(make(assistant), AiSource.本物)
        } catch (_: AiUnavailableException) {
            MadeByAi(make(sample), AiSource.応答なしで見本)
        }
    }

    private companion object {
        /** 画面は 1 分で録音を止め、64 kbps で送るので、ふつうは約 0.5 MB になる */
        const val MAX_RECORDING_BYTES = 1024 * 1024
    }
}

class AiUsageQuery(private val desk: AiDesk) : Query {
    @GraphQLDescription("本物の AI を使える残りの回数。三つの機能を、いつも全部返す")
    fun aiRemaining(): List<AiRemaining> = desk.remaining()
}

class AiUsageMutation(private val usage: AiUsage) : Mutation {
    @GraphQLDescription("手引きの AI を 1 回使う。BFF が、外に聞く前に呼ぶ。true なら聞いてよい。false なら、回数を使い切っている。鍵のないサーバーでも数える")
    fun startGuideAi(): Boolean = usage.start(AiFunction.手引き)
}
