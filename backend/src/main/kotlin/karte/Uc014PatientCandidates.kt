package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import java.sql.ResultSet
import java.text.Normalizer
import java.time.DateTimeException
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.chrono.JapaneseDate
import java.time.chrono.JapaneseEra
import org.jetbrains.exposed.v1.core.IColumnType
import org.jetbrains.exposed.v1.core.IntegerColumnType
import org.jetbrains.exposed.v1.core.TextColumnType
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.javatime.JavaLocalDateColumnType
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager

@GraphQLDescription("受付で探した患者の 1 人（BR-491）")
data class PatientCandidate(
    val patient: PatientView,
    @GraphQLDescription("今日までの、最後の外来の受付の日") val lastVisitedOn: LocalDate?,
    @GraphQLDescription("今日の受付の来院目的の名前。受付の順。なければ空の配列") val todayVisitPurposes: List<String>,
    @GraphQLDescription("いま入院しているか（入院中、退院予定）") val isInHospital: Boolean,
)

data class PatientCandidates(
    val rows: List<PatientCandidate>,
    @GraphQLDescription("条件に合う患者の数。rows より多ければ、画面が「ほかにも○件」と示す") val total: Int,
)

/** 探す言葉を、生年月日として読む */
object BirthDateWords {
    private val WESTERN = Regex("([0-9]{4})([-/])([0-9]{1,2})\\2([0-9]{1,2})")
    private val DIGITS = Regex("([0-9]{4})([0-9]{2})([0-9]{2})")
    private val ERA = Regex("([MTSHR])([0-9]{1,2})[./-]([0-9]{1,2})[./-]([0-9]{1,2})")
    private val ERA_KANJI = Regex("(明治|大正|昭和|平成|令和)([0-9]{1,2}|元)年([0-9]{1,2})月([0-9]{1,2})日")
    private val ERAS = mapOf(
        "M" to JapaneseEra.MEIJI, "T" to JapaneseEra.TAISHO, "S" to JapaneseEra.SHOWA, "H" to JapaneseEra.HEISEI, "R" to JapaneseEra.REIWA,
        "明治" to JapaneseEra.MEIJI, "大正" to JapaneseEra.TAISHO, "昭和" to JapaneseEra.SHOWA, "平成" to JapaneseEra.HEISEI, "令和" to JapaneseEra.REIWA,
    )

    /** 日付の形でなければ、または、ない日なら空 */
    fun parse(word: String): LocalDate? {
        val text = Normalizer.normalize(word, Normalizer.Form.NFKC).uppercase()
        return try {
            WESTERN.matchEntire(text)?.destructured?.let { (year, _, month, day) -> LocalDate.of(year.toInt(), month.toInt(), day.toInt()) }
                ?: DIGITS.matchEntire(text)?.destructured?.let { (year, month, day) -> LocalDate.of(year.toInt(), month.toInt(), day.toInt()) }
                ?: (ERA.matchEntire(text) ?: ERA_KANJI.matchEntire(text))?.destructured?.let { (era, year, month, day) ->
                    LocalDate.from(JapaneseDate.of(ERAS.getValue(era), if (year == "元") 1 else year.toInt(), month.toInt(), day.toInt()))
                }
        } catch (_: DateTimeException) {
            null
        }
    }
}

private object PatientSearches {
    private const val FIRST_NUMBER = "00001"

    /** 数字だけの患者番号のうち、いちばん大きいものの次。桁数は、その番号に合わせる（BR-489） */
    fun nextNumber(): String {
        val sql = "SELECT patient_number FROM patient WHERE patient_number ~ '^[0-9]+$' ORDER BY patient_number::numeric DESC, length(patient_number) DESC LIMIT 1"
        val last = read(sql, emptyList()) { it.getString(1) }.singleOrNull() ?: return FIRST_NUMBER
        return last.toBigInteger().inc().toString().padStart(last.length, '0')
    }

    private class Found(val id: Long, val lastVisitedAt: OffsetDateTime?, val total: Int)

    fun find(search: String?, limit: Int): PatientCandidates {
        val today = AppClock.today()
        val words = search.orEmpty().split(Regex("[\\s\u3000]+")).filter { it.isNotEmpty() }
        val values = mutableListOf<Pair<IColumnType<*>, Any?>>(TextColumnType() to today.plusDays(1).atJst().toString())
        val conditions = words.map { word ->
            repeat(PatientNotations.WORD_CONDITION_VALUES) { values += TextColumnType() to word }
            val birthDate = BirthDateWords.parse(word)
            if (birthDate == null) PatientNotations.WORD_CONDITION else "(${PatientNotations.WORD_CONDITION} OR p.birth_date = ?)".also { values += JavaLocalDateColumnType() to birthDate }
        }
        // 来たことのない患者は、登録の新しい順で後ろに並べる
        val sql = """
            SELECT p.id, v.last_visited_at, count(*) OVER () FROM patient p
            LEFT JOIN LATERAL (SELECT max(s.scheduled_at) AS last_visited_at FROM session s WHERE s.patient_id = p.id AND s.scheduled_at < ?::timestamptz) v ON true
            ${if (conditions.isEmpty()) "" else "WHERE ${conditions.joinToString(" AND ")}"}
            ORDER BY v.last_visited_at DESC NULLS LAST, p.id DESC LIMIT ?"""
        val found = read(sql, values + (IntegerColumnType() to limit)) { Found(it.getLong(1), it.getObject(2, OffsetDateTime::class.java), it.getInt(3)) }
        val ids = found.map { it.id }
        val patients = PatientRules.view(PatientTable.getAll(ids))
        val sessions = SessionTable.list {
            (SessionTable.patientId inList ids) and Sessions.isOn(today)
        }.sortedWith(compareBy({ it.scheduledAt }, { it.id }))
        val purposes = VisitPurposeTable.listByIds(sessions.map { it.visitPurposeId })
        val visits = sessions.groupBy({ it.patientId }, { purposes.getValue(it.visitPurposeId).name })
        val staying = HospitalizationTable.list { (HospitalizationTable.patientId inList ids) and (HospitalizationTable.status inList Hospitalizations.STAYING) }.map { it.patientId }.toSet()
        val rows = found.zip(patients) { it, patient -> PatientCandidate(patient, it.lastVisitedAt?.toJstDate(), visits[it.id].orEmpty(), it.id in staying) }
        return PatientCandidates(rows, found.firstOrNull()?.total ?: 0)
    }

    private fun <T> read(sql: String, values: List<Pair<IColumnType<*>, Any?>>, map: (ResultSet) -> T): List<T> =
        TransactionManager.current().exec(sql, values) { rows -> buildList { while (rows.next()) add(map(rows)) } }.orEmpty()
}

class PatientCandidateQuery : Query {
    @GraphQLDescription("UC-016 手順 1・2、BR-491：受付で患者を探す。患者番号、氏名、読み、氏名のほかの表記の一部と、生年月日（1990-05-24、1990/5/24、19900524、H2.5.24、平成2年5月24日）で探せる。最後に来た日の新しい順。limit を省けば 8、最大 50")
    fun patientCandidates(search: String? = null, limit: Int? = null): PatientCandidates = PatientSearches.find(search, (limit ?: 8).coerceIn(1, 50))

    @GraphQLDescription("UC-014 BR-489：次の患者番号。数字だけの番号のうち、いちばん大きいものに 1 を足す。患者がいなければ 00001。違う番号で登録してもよい")
    fun nextPatientNumber(): String = PatientSearches.nextNumber()
}
