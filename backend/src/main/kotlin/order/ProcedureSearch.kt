package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.common.contains
import com.sunlightjetrans.kurasecon.medi.common.isValidOn
import java.text.Normalizer
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.LikePattern
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.like
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.select

/** 診療行為の使われ方。会計と算定ルールは後ろのモジュールにあるので、billing が実装する（C-002） */
fun interface ProcedureUsage {
    fun on(date: LocalDate): UsedProcedures
}

/** [counts] は、この医療機関が最近 3 か月に算定した回数。[common] は、算定ルールのある、よく使う項目 */
class UsedProcedures(val counts: Map<String, Int>, val common: Set<String>)

/** 当てはまる数と、その中で先に見せるもの */
class FoundProcedures(val total: Int, val procedures: List<MedicalProcedureMaster>)

/** 診療行為を、名前、読み、区分番号、コードで探す（BR-513） */
object ProcedureSearch {
    private const val MAX_FOUND = 50
    private val SECTION = Regex("[a-z]\\d{1,3}(-\\d*)*")
    private val CODE = Regex("\\d{3,9}")
    private const val KATAKANA_GAP = 'ァ' - 'ぁ'

    fun search(keyword: String, date: LocalDate, usage: ProcedureUsage, setting: MedicalProcedureMasterSetting? = null, limits: Op<Boolean>? = null): FoundProcedures {
        val words = normalize(keyword).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return FoundProcedures(0, emptyList())
        val table = MedicalProcedureMasterTable
        val conditions = words.map(::matches) + listOfNotNull(
            isValidOn(table.validFrom, table.validTo, date), limits, setting?.let { table.setting.isNull() or (table.setting eq it) },
        )
        // 並べるのに使う列だけを読み、見せる分だけを全部読む
        val found = table.select(table.id, table.code, table.name).where(conditions.reduce { all, next -> all and next }).map { Candidate(it[table.id], it[table.code], normalize(it[table.name])) }
        val used = usage.on(date)
        val first = found.sortedWith(
            compareByDescending<Candidate> { used.counts[it.code] ?: 0 }.thenByDescending { it.code in used.common }.thenByDescending { it.name.startsWith(words.first()) }.thenBy { it.name.length }.thenBy { it.code },
        ).take(MAX_FOUND)
        val records = table.listByIds(first.map { it.id })
        return FoundProcedures(found.size, first.map { records.getValue(it.id) })
    }

    private class Candidate(val id: Long, val code: String, val name: String)

    private fun matches(word: String): Op<Boolean> {
        val table = MedicalProcedureMasterTable
        val inText = table.searchText contains word
        return when {
            SECTION.matches(word) -> inText or (table.sectionCode like LikePattern.ofLiteral(word.uppercase()) + "%")
            CODE.matches(word) -> inText or (table.code like LikePattern.ofLiteral(word) + "%")
            else -> inText
        }
    }

    /** 全角と半角、大文字と小文字、ひらがなとカタカナを区別しない形。表の search_text と同じにする */
    fun normalize(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase().map { if (it in 'ぁ'..'ゖ') it + KATAKANA_GAP else it }.joinToString("").replace(Regex("\\s+"), " ").trim()
}
