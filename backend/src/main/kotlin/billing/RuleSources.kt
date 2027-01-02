package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.select

/** 一つの版の算定ルールを引くところ */
interface RuleSource {
    /** 行為のコードごとの、その行為か、その行為を相手にするルール */
    fun touching(codes: Set<String>): Map<String, List<RuleEngine.Rule>>

    /** 前提となる行為を決めていない加算のルール */
    val standing: List<RuleEngine.Rule>

    object None : RuleSource {
        override fun touching(codes: Set<String>) = codes.associateWith { emptyList<RuleEngine.Rule>() }
        override val standing = emptyList<RuleEngine.Rule>()
    }
}

/** 変えられる版（「準備中」と、UC-009 の照合）。使う分だけを、そのつどデータベースから読む */
class OpenRules(private val revisionId: Long) : RuleSource {
    override fun touching(codes: Set<String>): Map<String, List<RuleEngine.Rule>> {
        val ids = MedicalProcedureMasterTable.list { MedicalProcedureMasterTable.code inList codes }.map { it.id }
        return byCode(read(CalculationRuleTable.list {
            (CalculationRuleTable.scoreTableRevisionId eq revisionId) and ((CalculationRuleTable.medicalProcedureMasterId inList ids) or (CalculationRuleTable.relatedProcedureId inList ids))
        }))
    }

    override val standing: List<RuleEngine.Rule> by lazy {
        read(CalculationRuleTable.list {
            (CalculationRuleTable.scoreTableRevisionId eq revisionId) and (CalculationRuleTable.ruleType eq CalculationRuleRuleType.加算) and CalculationRuleTable.relatedProcedureId.isNull()
        })
    }

    companion object {
        /** 一度に番号で引く数 */
        private const val CHUNK = 10_000

        /** 行為の番号を、コードに直す。番号のコードは変わらない。同じ条件や根拠を持つルールが多いので、同じ文字は一つだけ持つ */
        fun read(records: List<CalculationRule>): List<RuleEngine.Rule> {
            val codes = records.flatMapTo(mutableSetOf()) { listOfNotNull(it.medicalProcedureMasterId, it.relatedProcedureId) }.chunked(CHUNK).flatMap { ids ->
                MedicalProcedureMasterTable.select(MedicalProcedureMasterTable.id, MedicalProcedureMasterTable.code).where { MedicalProcedureMasterTable.id inList ids }
                    .map { it[MedicalProcedureMasterTable.id] to it[MedicalProcedureMasterTable.code] }
            }.toMap()
            val texts = mutableMapOf<String, String>()
            val requirements = mutableMapOf<String?, RuleRequirement>()
            fun one(text: String?) = text?.let { texts.getOrPut(it) { it } }
            return records.map {
                val record = it.copy(requirement = one(it.requirement), source = one(it.source), note = one(it.note))
                RuleEngine.Rule(record, codes.getValue(it.medicalProcedureMasterId), it.relatedProcedureId?.let(codes::getValue), requirements.getOrPut(record.requirement) { RuleRequirement.parse(record.requirement) })
            }
        }

        fun byCode(rules: List<RuleEngine.Rule>): Map<String, List<RuleEngine.Rule>> =
            (rules.map { it.code to it } + rules.mapNotNull { rule -> rule.related?.let { it to rule } }).groupBy({ it.first }, { it.second })
    }
}

/** 確定した版のルール。変わらないので、一度にまとめて読み、次の計算でも使う */
private class ConfirmedRules(all: List<RuleEngine.Rule>) : RuleSource {
    private val byCode = OpenRules.byCode(all)
    override val standing = all.filter { it.record.ruleType == CalculationRuleRuleType.加算 && it.related == null }
    override fun touching(codes: Set<String>) = codes.associateWith { byCode[it].orEmpty() }
}

/**
 * 確定した版の算定ルールを置くところ。置くのは、すべての医療機関に共通のルールだけで、患者、会計、届出、採用薬は置かない（NFR-011）。
 * 診療行為のマスターは、次の版を取り込むと有効期間が変わるので、置かない。
 */
object ConfirmedRuleStore {
    /** 置いておく版の数。新しく使ったものから残す */
    private const val LIMIT = 3

    /** 確定を取り消した（失敗して元に戻った）版を、確定した日時で見分ける */
    private class Entry(val confirmedAt: OffsetDateTime?, val rules: Lazy<RuleSource>)

    private val entries = LinkedHashMap<Long, Entry>(LIMIT * 2, 0.75f, true)

    /** 初めてのときだけ読む。同時に呼ばれたときは、先の一つが読み終わるのを待つ */
    fun of(revision: ScoreTableRevision): RuleSource {
        check(revision.status == ScoreTableRevisionStatus.確定) { "確定していない版は置かない" }
        val entry = synchronized(entries) {
            entries[revision.id]?.takeIf { it.confirmedAt == revision.confirmedAt } ?: Entry(revision.confirmedAt, lazy { read(revision.id) }).also {
                entries[revision.id] = it
                while (entries.size > LIMIT) entries.remove(entries.keys.first())
            }
        }
        return entry.rules.value
    }

    private fun read(revisionId: Long): RuleSource = ConfirmedRules(OpenRules.read(CalculationRuleTable.list { CalculationRuleTable.scoreTableRevisionId eq revisionId }))

    /** データベースを入れ直したときに使う */
    fun clear() = synchronized(entries) { entries.clear() }
}
