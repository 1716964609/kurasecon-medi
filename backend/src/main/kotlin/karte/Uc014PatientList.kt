package com.sunlightjetrans.henrypoc.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.henrypoc.common.AppClock
import com.sunlightjetrans.henrypoc.common.atJst
import com.sunlightjetrans.henrypoc.common.toJstDate
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.BooleanColumnType
import org.jetbrains.exposed.v1.core.IColumnType
import org.jetbrains.exposed.v1.core.IntegerColumnType
import org.jetbrains.exposed.v1.core.LikePattern
import org.jetbrains.exposed.v1.core.LongColumnType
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

private object PatientLists {
    /**
     * 患者ごとに、区分で見る入院を 1 件選ぶ。今の入院を先に、なければ最後の入院を選ぶ。
     * 病棟と担当医は、完了した最後の移動のもの（BR-053）。入院予定では、予定のもの。
     */
    private const val STAY = """
        SELECT p.id, h.id FROM patient p
        LEFT JOIN LATERAL (
            SELECT x.id, x.status FROM hospitalization x
            WHERE x.patient_id = p.id AND (x.status = '入院予定') = ?
            ORDER BY (x.status = '退院済'), CASE WHEN x.status = '入院予定' THEN x.admitted_on END ASC NULLS LAST, x.admitted_on DESC NULLS LAST, x.id DESC LIMIT 1
        ) h ON true"""
    private const val WARD = """(
            SELECT l.ward_id FROM hospitalization_location l WHERE l.hospitalization_id = h.id AND (l.is_completed OR h.status = '入院予定')
            ORDER BY CASE WHEN h.status = '入院予定' THEN l.moved_at END ASC, l.moved_at DESC, l.id DESC LIMIT 1) = ?"""
    private const val DOCTOR = """(
            SELECT d.doctor_id FROM hospitalization_department d WHERE d.hospitalization_id = h.id AND (d.is_completed OR h.status = '入院予定')
            ORDER BY CASE WHEN h.status = '入院予定' THEN d.start_date END ASC, d.start_date DESC, d.id DESC LIMIT 1) = ?"""
    private const val WORD = "(p.patient_number LIKE ? OR p.name LIKE ? OR p.kana LIKE ?)"

    /** 患者の番号と、見る入院の番号 */
    fun find(category: PatientListCategory, words: List<String>, doctorId: Long?, wardId: Long?, limit: Int): List<Pair<Long, Long?>> {
        val conditions = mutableListOf("true")
        val values = mutableListOf<Pair<IColumnType<*>, Any?>>(BooleanColumnType() to (category == PatientListCategory.入院予定))
        when (category) {
            PatientListCategory.すべて -> {}
            PatientListCategory.入院中 -> conditions += "h.status IN ('入院中', '退院予定')"
            PatientListCategory.入院予定 -> conditions += "h.id IS NOT NULL"
            PatientListCategory.退院済み -> conditions += "h.status = '退院済'"
        }
        for (word in words) {
            conditions += WORD
            repeat(3) { values += VarCharColumnType() to "%${LikePattern.ofLiteral(word).pattern}%" }
        }
        wardId?.let { conditions += WARD; values += LongColumnType() to it }
        doctorId?.let { conditions += DOCTOR; values += LongColumnType() to it }
        values += IntegerColumnType() to limit
        return TransactionManager.current().exec("$STAY WHERE ${conditions.joinToString(" AND ")} ORDER BY p.id LIMIT ?", values) { rs ->
            buildList { while (rs.next()) add(rs.getLong(1) to rs.getLong(2).takeUnless { rs.wasNull() }) }
        }.orEmpty()
    }

    fun lastVisits(patientIds: List<Long>): Map<Long, LocalDate> {
        val last = SessionTable.scheduledAt.max()
        return SessionTable.select(SessionTable.patientId, last)
            .where { (SessionTable.patientId inList patientIds) and (SessionTable.scheduledAt less AppClock.today().plusDays(1).atJst()) }
            .groupBy(SessionTable.patientId).associate { it[SessionTable.patientId] to it[last]!!.toJstDate() }
    }
}

class PatientListQuery : Query {
    @GraphQLDescription("UC-014 A4：登録済みの患者を探す。氏名、読み、患者番号の一部、担当医、病棟で絞り込む（BR-233）")
    fun patientList(
        category: PatientListCategory = PatientListCategory.すべて, search: String? = null, doctorId: Long? = null, wardId: Long? = null, limit: Int = 100,
    ): List<PatientListRow> {
        doctorId?.let(StaffTable::get)
        wardId?.let(WardTable::get)
        val words = search.orEmpty().trim().split(Regex("[\\s\u3000]+")).filter { it.isNotEmpty() }
        val found = PatientLists.find(category, words, doctorId, wardId, limit.coerceIn(1, 1000))
        val ids = found.map { it.first }
        val patients = PatientRules.view(PatientTable.getAll(ids))
        val stays = Hospitalizations.view(HospitalizationTable.listByIds(found.mapNotNull { it.second }).values.toList()).associateBy { it.hospitalization.id }
        val visits = PatientLists.lastVisits(ids)
        return patients.zip(found) { patient, (id, stayId) -> PatientListRow(patient, visits[id], stayId?.let(stays::getValue)) }
    }
}
