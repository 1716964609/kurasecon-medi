package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.IColumnType
import org.jetbrains.exposed.v1.core.IntegerColumnType
import org.jetbrains.exposed.v1.core.LikePattern
import org.jetbrains.exposed.v1.core.LongColumnType
import org.jetbrains.exposed.v1.core.TextColumnType
import org.jetbrains.exposed.v1.core.VarCharColumnType
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.max
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager

/** BR-233 */
enum class PatientListCategory { すべて, 入院中, 入院予定, 退院済み }

data class PatientListRow(
    val patient: PatientView,
    @GraphQLDescription("今日までの、最後の外来の受付の日") val lastVisitedOn: LocalDate?,
    @GraphQLDescription("今の入院。なければ最後の入院。「入院予定」では予定の入院。病棟、病室、担当医、入院何日目かを含む") val hospitalization: HospitalizationView?,
)

data class PatientListCount(val category: PatientListCategory, val count: Int)

/** 一覧と件数の両方で使う絞り込み */
private class PatientFilter(val words: List<String>, val doctorId: Long?, val wardId: Long?) {
    companion object {
        fun of(search: String?, doctorId: Long?, wardId: Long?): PatientFilter {
            doctorId?.let(StaffTable::get)
            wardId?.let(WardTable::get)
            return PatientFilter(search.orEmpty().trim().split(Regex("[\\s\u3000]+")).filter { it.isNotEmpty() }, doctorId, wardId)
        }
    }
}

private object PatientLists {
    /**
     * 患者ごとに、区分で見る入院を 1 件選ぶ。今の入院を先に、なければ最後の入院を選ぶ。
     * 病棟と担当医は、完了した最後の移動のもの（BR-053）。入院予定では、予定のもの。
     * v.planned は、予定の入院を見るか。
     */
    private const val STAY = """
        CROSS JOIN patient p
        LEFT JOIN LATERAL (
            SELECT x.id, x.status FROM hospitalization x
            WHERE x.patient_id = p.id AND (x.status = '入院予定') = v.planned
            ORDER BY (x.status = '退院済'), CASE WHEN x.status = '入院予定' THEN x.admitted_on END ASC NULLS LAST, x.admitted_on DESC NULLS LAST, x.id DESC LIMIT 1
        ) h ON true"""
    /** 病棟の内容を変えて新しい 1 件になっていても、同じ名前なら同じ病棟とみなす（BR-277） */
    private const val WARD = """(
            SELECT l.ward_id FROM hospitalization_location l WHERE l.hospitalization_id = h.id AND (l.is_completed OR h.status = '入院予定')
            ORDER BY CASE WHEN h.status = '入院予定' THEN l.moved_at END ASC, l.moved_at DESC, l.id DESC LIMIT 1) IN (SELECT w.id FROM ward w WHERE w.name = (SELECT n.name FROM ward n WHERE n.id = ?))"""
    private const val DOCTOR = """(
            SELECT d.doctor_id FROM hospitalization_department d WHERE d.hospitalization_id = h.id AND (d.is_completed OR h.status = '入院予定')
            ORDER BY CASE WHEN h.status = '入院予定' THEN d.start_date END ASC, d.start_date DESC, d.id DESC LIMIT 1) = ?"""
    private const val WORD = "(p.patient_number LIKE ? OR p.name LIKE ? OR p.kana LIKE ? OR ${PatientNotations.HAS_WORD})"

    private fun isPlanned(category: PatientListCategory) = category == PatientListCategory.入院予定

    /** 区分に入る患者（BR-233） */
    private fun belongsTo(category: PatientListCategory) = when (category) {
        PatientListCategory.すべて -> "true"
        PatientListCategory.入院中 -> "h.status IN ('入院中', '退院予定')"
        PatientListCategory.入院予定 -> "h.id IS NOT NULL"
        PatientListCategory.退院済み -> "h.status = '退院済'"
    }

    /** 区分を除いた条件と、その値 */
    private fun conditionsOf(filter: PatientFilter): Pair<List<String>, List<Pair<IColumnType<*>, Any?>>> {
        val conditions = mutableListOf("true")
        val values = mutableListOf<Pair<IColumnType<*>, Any?>>()
        for (word in filter.words) {
            conditions += WORD
            repeat(3) { values += VarCharColumnType() to "%${LikePattern.ofLiteral(word).pattern}%" }
            repeat(PatientNotations.WORD_VALUES) { values += TextColumnType() to word }
        }
        filter.wardId?.let { conditions += WARD; values += LongColumnType() to it }
        filter.doctorId?.let { conditions += DOCTOR; values += LongColumnType() to it }
        return conditions to values
    }

    /** 患者の番号と、見る入院の番号 */
    fun find(category: PatientListCategory, filter: PatientFilter, limit: Int): List<Pair<Long, Long?>> {
        val (conditions, values) = conditionsOf(filter)
        val where = (conditions + belongsTo(category)).joinToString(" AND ")
        val sql = "SELECT p.id, h.id FROM (VALUES (${isPlanned(category)})) v(planned) $STAY WHERE $where ORDER BY p.id LIMIT ?"
        return TransactionManager.current().exec(sql, values + (IntegerColumnType() to limit)) { rs ->
            buildList { while (rs.next()) add(rs.getLong(1) to rs.getLong(2).takeUnless { rs.wasNull() }) }
        }.orEmpty()
    }

    /** すべての区分を、一つの SQL で数える */
    fun count(filter: PatientFilter): List<PatientListCount> {
        val (conditions, values) = conditionsOf(filter)
        val categories = PatientListCategory.entries
        val counts = categories.joinToString { "count(*) FILTER (WHERE v.planned = ${isPlanned(it)} AND ${belongsTo(it)})" }
        return TransactionManager.current().exec("SELECT $counts FROM (VALUES (false), (true)) v(planned) $STAY WHERE ${conditions.joinToString(" AND ")}", values) { rs ->
            rs.next()
            categories.mapIndexed { i, category -> PatientListCount(category, rs.getInt(i + 1)) }
        }!!
    }

    fun lastVisits(patientIds: List<Long>): Map<Long, LocalDate> {
        val last = SessionTable.scheduledAt.max()
        return SessionTable.select(SessionTable.patientId, last)
            .where { (SessionTable.patientId inList patientIds) and (SessionTable.scheduledAt less AppClock.today().plusDays(1).atJst()) }
            .groupBy(SessionTable.patientId).associate { it[SessionTable.patientId] to it[last]!!.toJstDate() }
    }
}

class PatientListQuery : Query {
    @GraphQLDescription("UC-014 A4：登録済みの患者を探す。氏名とほかの表記（UC-099）、読み、患者番号の一部、担当医、病棟で絞り込む（BR-233）")
    fun patientList(
        category: PatientListCategory = PatientListCategory.すべて, search: String? = null, doctorId: Long? = null, wardId: Long? = null, limit: Int = 100,
    ): List<PatientListRow> {
        val found = PatientLists.find(category, PatientFilter.of(search, doctorId, wardId), limit.coerceIn(1, 1000))
        val ids = found.map { it.first }
        val patients = PatientRules.view(PatientTable.getAll(ids))
        val stays = Hospitalizations.view(HospitalizationTable.listByIds(found.mapNotNull { it.second }).values.toList()).associateBy { it.hospitalization.id }
        val visits = PatientLists.lastVisits(ids)
        return patients.zip(found) { patient, (id, stayId) -> PatientListRow(patient, visits[id], stayId?.let(stays::getValue)) }
    }

    @GraphQLDescription("UC-014 A4：患者一覧の、区分ごとの件数（BR-233）。条件は patientList と同じ。すべての区分を返す")
    fun patientListCounts(search: String? = null, doctorId: Long? = null, wardId: Long? = null): List<PatientListCount> =
        PatientLists.count(PatientFilter.of(search, doctorId, wardId))
}
