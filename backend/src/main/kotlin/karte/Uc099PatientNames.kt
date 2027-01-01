package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.IColumnType
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.TextColumnType
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.javatime.JavaLocalDateColumnType
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager
import org.jetbrains.exposed.v1.jdbc.update

@GraphQLDescription("患者の言語と、氏名のほかの表記（UC-099）")
data class PatientLanguage(
    val patientId: Long,
    @GraphQLDescription("話せる言語。空なら、聞いていないか日本語") val spokenLanguage: String?,
    @GraphQLDescription("通訳が必要か") val needsInterpreter: Boolean,
    @GraphQLDescription("配慮してほしいこと。本人が言ったことだけを書く（BR-459）") val careRequest: String?,
    @GraphQLDescription("公式の氏名のほかの表記") val names: List<PatientName>,
    @GraphQLDescription("資格確認で返った氏名のうち、どの表記とも違うもの（A2）") val suggestedName: String?,
    @GraphQLDescription("最後の答えが「同意しない」か「考えたい」の、説明文書の名前（UC-101 A5）") val unagreedExplanations: List<String>,
)

data class SimilarPatient(
    val patient: PatientView,
    @GraphQLDescription("当てはまった表記の種類。公式の氏名のときは空") val matchedKind: PatientNameKind?,
    val matchedName: String,
    val isSameBirthDate: Boolean,
)

data class PatientLanguageInput(val spokenLanguage: String? = null, val needsInterpreter: Boolean, val careRequest: String? = null)

data class PatientNameInput(val kind: PatientNameKind, val name: String, val source: PatientNameSource)

/** 患者の表のうち、言語の列だけを読み書きする。患者の情報の変更（UC-014）では、この列に触れない */
private object PatientLanguageColumns : Table("patient") {
    val id = long("id")
    val spokenLanguage = varchar("spoken_language", 20).nullable()
    val needsInterpreter = bool("needs_interpreter")
    val careRequest = varchar("care_request", 500).nullable()
}

/** 氏名の比べ方は、データベースの person_name_fold と person_name_key で決める（BR-456） */
object PatientNotations {
    fun of(patientIds: Collection<Long>): Map<Long, List<PatientName>> =
        if (patientIds.isEmpty()) emptyMap() else PatientNameTable.list { PatientNameTable.patientId inList patientIds }.groupBy { it.patientId }

    /** SQL の条件：[word] を含む表記がある患者。値は [WORD_VALUES] 個の [word] */
    const val HAS_WORD = "(person_name_fold(?) <> '' AND (strpos(p.name_fold, person_name_fold(?)) > 0 OR EXISTS (" +
        "SELECT 1 FROM patient_name n WHERE n.patient_id = p.id AND strpos(n.name_fold, person_name_fold(?)) > 0)))"
    const val WORD_VALUES = 3

    /** SQL の条件：患者番号、氏名、読み、表記のどれかに [word] を含む患者。値は [WORD_CONDITION_VALUES] 個の [word] */
    const val WORD_CONDITION = "(strpos(p.patient_number, ?) > 0 OR strpos(p.name, ?) > 0 OR strpos(p.kana, ?) > 0 OR $HAS_WORD)"
    const val WORD_CONDITION_VALUES = 3 + WORD_VALUES

    /** すべての言葉が、どれかの表記にある患者 */
    fun idsWithWords(words: List<String>, limit: Int): List<Long> {
        val where = words.joinToString(" AND ") { WORD_CONDITION }
        return query("SELECT p.id FROM patient p WHERE $where ORDER BY p.id LIMIT $limit", words.flatMap { word -> List(WORD_CONDITION_VALUES) { TextColumnType() to word } }) { it.getLong(1) }
    }

    /** 登録した表記が、ほかの患者の氏名、読み、表記と同じ患者（UC-014、BR-024） */
    fun sharedBy(patientIds: List<Long>): Set<Long> {
        if (patientIds.isEmpty()) return emptySet()
        val shown = patientIds.joinToString()
        return query(
            """
            SELECT p.id FROM patient_name n JOIN patient p ON p.id <> n.patient_id AND n.name_key IN (p.person_name_key, p.person_kana_key) WHERE p.id IN ($shown)
            UNION SELECT n.patient_id FROM patient_name n JOIN patient p ON p.id <> n.patient_id AND n.name_key IN (p.person_name_key, p.person_kana_key) WHERE n.patient_id IN ($shown)
            UNION SELECT n.patient_id FROM patient_name n JOIN patient_name o ON o.patient_id <> n.patient_id AND o.name_key = n.name_key WHERE n.patient_id IN ($shown)
            """,
        ) { it.getLong(1) }.toSet()
    }

    private class Match(val patientId: Long, val kind: PatientNameKind?, val name: String, val isSameBirthDate: Boolean)

    /**
     * 同じか、よく似た氏名の患者。次のどれかに当てはまる表記を探す。
     * 1. 大文字と小文字、空白、記号、姓と名の順をそろえると同じ（BR-456）
     * 2. 探す言葉のすべてを含む
     * 3. 生年月日が同じで、探す言葉のどれかを含む。漢字の字体が違っても見つけるため（BR-457）
     */
    fun similarTo(name: String, birthDate: LocalDate?): List<SimilarPatient> {
        val words = name.split(SEPARATORS).filter { it.isNotEmpty() }
        val known = words.filter { it.length > 1 || Character.isIdeographic(it.codePointAt(0)) }
        val contains = "strpos(x.name_fold, person_name_fold(?)) > 0"
        val values = mutableListOf<Pair<IColumnType<*>, Any?>>(JavaLocalDateColumnType() to birthDate, TextColumnType() to name)
        val conditions = mutableListOf("x.name_key = q.name_key")
        conditions += words.joinToString(" AND ", "(", ")") { contains }.also { values += words.map { TextColumnType() to it } }
        if (birthDate != null && known.isNotEmpty()) {
            conditions += known.joinToString(" OR ", "(p.birth_date = q.birth_date AND (", "))") { contains }
            values += known.map { TextColumnType() to it }
        }
        val matches = query(
            """
            SELECT * FROM (
                SELECT DISTINCT ON (p.id) p.id, x.kind, x.name, p.birth_date IS NOT DISTINCT FROM q.birth_date AND q.birth_date IS NOT NULL AS same_birth, x.name_key = q.name_key AS same_name
                FROM (SELECT b.birth_date, person_name_key(b.name) AS name_key FROM (VALUES (?::date, ?::text)) b(birth_date, name)) q
                CROSS JOIN patient p
                JOIN LATERAL (
                    SELECT 0 AS priority, NULL AS kind, p.name, p.name_fold, p.person_name_key AS name_key
                    UNION ALL SELECT 1, n.kind, n.name, n.name_fold, n.name_key FROM patient_name n WHERE n.patient_id = p.id
                    UNION ALL SELECT 2, '${PatientNameKind.読み}', p.kana, person_name_fold(p.kana), p.person_kana_key
                    UNION ALL SELECT 3, '${PatientNameKind.以前の氏名}', p.former_name, person_name_fold(p.former_name), p.former_name_key WHERE p.former_name IS NOT NULL
                ) x ON ${conditions.joinToString(" OR ")}
                ORDER BY p.id, x.name_key = q.name_key DESC, x.priority, x.name
            ) found ORDER BY same_birth DESC, same_name DESC, id LIMIT $SIMILAR_LIMIT
            """,
            values,
        ) { Match(it.getLong(1), it.getString(2)?.let(PatientNameKind::valueOf), it.getString(3), it.getBoolean(4)) }
        val patients = PatientRules.view(PatientTable.getAll(matches.map { it.patientId }))
        return matches.zip(patients) { match, patient -> SimilarPatient(patient, match.kind, match.name, match.isSameBirthDate) }
    }

    /** 氏名として比べられる文字があるか。記号だけなら空になる */
    fun isComparable(name: String): Boolean = query("SELECT person_name_key(?)", listOf(TextColumnType() to name)) { it.getString(1) }.single().isNotEmpty()

    /** 資格確認で最後に返った氏名のうち、公式の氏名とも、どの表記とも違うもの（A2） */
    fun suggestedNames(patientIds: List<Long>): Map<Long, String> {
        if (patientIds.isEmpty()) return emptyMap()
        return query(
            """
            SELECT p.id, c.name FROM patient p
            JOIN LATERAL (
                SELECT q.content::jsonb ->> 'name' AS name FROM qualification_check q WHERE q.patient_id = p.id AND q.content IS NOT NULL ORDER BY q.checked_at DESC, q.id DESC LIMIT 1
            ) c ON c.name IS NOT NULL AND person_name_key(c.name) NOT IN ('', p.person_name_key)
            WHERE p.id IN (${patientIds.joinToString()}) AND NOT EXISTS (SELECT 1 FROM patient_name n WHERE n.patient_id = p.id AND n.name_key = person_name_key(c.name))
            """,
        ) { it.getLong(1) to it.getString(2) }.toMap()
    }

    private fun <T> query(sql: String, values: List<Pair<IColumnType<*>, Any?>> = emptyList(), read: (java.sql.ResultSet) -> T): List<T> =
        TransactionManager.current().exec(sql, values) { rows -> buildList { while (rows.next()) add(read(rows)) } }.orEmpty()

    private const val SIMILAR_LIMIT = 50
    private val SEPARATORS = Regex("[\\s\\p{P}\\p{S}\u3000]+")
}

object PatientLanguages {
    /** 言語か通訳の要否を登録した患者だけを返す。渡した順に並べる */
    fun registered(patientIds: List<Long>): List<PatientLanguage> = view(patientIds.distinct()).filter { it.spokenLanguage != null || it.needsInterpreter }

    fun of(patientId: Long): PatientLanguage = view(listOf(PatientTable.get(patientId).id)).single()

    private fun view(patientIds: List<Long>): List<PatientLanguage> {
        if (patientIds.isEmpty()) return emptyList()
        val rows = with(PatientLanguageColumns) { select(id, spokenLanguage, needsInterpreter, careRequest).where { id inList patientIds }.associateBy { it[id] } }
        val names = PatientNotations.of(rows.keys)
        val unagreed = Explanations.unagreed(rows.keys)
        val suggested = PatientNotations.suggestedNames(rows.keys.toList())
        return patientIds.mapNotNull { id ->
            rows[id]?.let {
                PatientLanguage(
                    id, it[PatientLanguageColumns.spokenLanguage], it[PatientLanguageColumns.needsInterpreter], it[PatientLanguageColumns.careRequest], names[id].orEmpty(), suggested[id], unagreed[id].orEmpty(),
                )
            }
        }
    }

    fun save(patientId: Long, input: PatientLanguageInput) {
        PatientTable.lock(patientId)
        PatientLanguageColumns.update({ PatientLanguageColumns.id eq patientId }) {
            it[spokenLanguage] = input.spokenLanguage?.trim()?.ifEmpty { null }
            it[needsInterpreter] = input.needsInterpreter
            it[careRequest] = input.careRequest?.trim()?.ifEmpty { null }
        }
    }
}

class PatientNameQuery : Query {
    @GraphQLDescription("UC-099、UC-101 A5：患者の言語、氏名のほかの表記、同意していない説明")
    fun patientLanguage(patientId: Long): PatientLanguage = PatientLanguages.of(patientId)

    @GraphQLDescription("UC-099 手順 7：渡した患者のうち、言語か通訳の要否を登録した人だけを返す。受付の一覧で使う")
    fun patientLanguages(patientIds: List<Long>): List<PatientLanguage> {
        if (patientIds.size > MAX_PATIENTS) reject("一度に調べられる患者は $MAX_PATIENTS 人までです")
        return PatientLanguages.registered(patientIds)
    }

    @GraphQLDescription("UC-099 手順 2、BR-456、BR-457：公式の氏名とすべての表記から、同じか、よく似た患者を探す。50 件まで")
    fun similarPatients(name: String, birthDate: LocalDate? = null): List<SimilarPatient> {
        if (!PatientNotations.isComparable(name)) reject("探す氏名を入力してください")
        return PatientNotations.similarTo(name, birthDate)
    }

    private companion object {
        const val MAX_PATIENTS = 1000
    }
}

class PatientNameMutation : Mutation {
    @GraphQLDescription("UC-099 手順 5・6：話せる言語、通訳の要否、配慮してほしいことを登録する")
    fun savePatientLanguage(patientId: Long, input: PatientLanguageInput): PatientLanguage {
        PatientLanguages.save(patientId, input)
        return PatientLanguages.of(patientId)
    }

    @GraphQLDescription("UC-099 手順 4：氏名のほかの表記を足す。id を渡すと直す")
    fun savePatientName(patientId: Long, input: PatientNameInput, id: Long? = null): PatientLanguage {
        PatientTable.get(patientId)
        val old = id?.let(PatientNameTable::lock)
        if (old != null && old.patientId != patientId) reject("ほかの患者の表記です")
        val name = PersonNames.tidy(input.name)
        validate {
            check(PatientNotations.isComparable(name)) { "氏名の表記を入力してください" }
            check(UNREADABLE !in name) { "「$UNREADABLE」を含む氏名は登録できません。身分証を見て、正しい字を入力してください" }
        }
        val record = PatientName(id ?: 0, patientId, input.kind, name, input.source, actor().staffId, AppClock.now())
        if (old == null) PatientNameTable.add(record) else PatientNameTable.save(record)
        return PatientLanguages.of(patientId)
    }

    @GraphQLDescription("UC-099：間違えて足した表記を消す")
    fun deletePatientName(id: Long): PatientLanguage {
        val name = PatientNameTable.lock(id)
        PatientNameTable.remove(id)
        return PatientLanguages.of(name.patientId)
    }

    private companion object {
        /** 資格確認で、表示できない漢字の代わりに返る文字（A3） */
        const val UNREADABLE = '●'
    }
}
