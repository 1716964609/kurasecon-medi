package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.isValidOn
import java.math.BigDecimal
import java.text.Normalizer
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.or

@GraphQLDescription("項目を選ぶための値。面積（平方センチメートル）、長径と長さ（センチメートル）、時間（分）、左右、部位、種類など")
data class ChoiceValueInput(@GraphQLDescription("値の名前（例：面積）") val name: String, @GraphQLDescription("値。数か、procedureChoices の options の一つ") val value: String)

data class ChoiceValue(val name: String, @GraphQLDescription("選べる値。空なら、数を入れる") val options: List<String>) {
    internal fun accepts(value: String) = if (options.isEmpty()) value.toBigDecimalOrNull()?.let { it.signum() >= 0 } == true else options.any { ChoiceCondition.normalize(it) == ChoiceCondition.normalize(value) }
}

@GraphQLDescription("一つの区分の中の項目と、選ぶときに使う値（BR-527）")
data class ProcedureChoiceList(val sectionCode: String, val values: List<ChoiceValue>, val procedures: List<MedicalProcedureMaster>)

/** 項目を選ぶ条件。「面積>=100; 面積<=499.99」のように書き、「部位=上腕|前腕」の「|」はどれか（BR-527） */
class ChoiceCondition(text: String?) {
    private class Term(val name: String, val operator: String, val value: String) {
        val options = value.split("|")

        fun isMetBy(given: String): Boolean = when (operator) {
            "=" -> normalize(given) in options.map(::normalize)
            else -> given.toBigDecimalOrNull()?.let { number -> BigDecimal(value).let { if (operator == ">=") number >= it else number <= it } } == true
        }
    }

    private val terms = text.orEmpty().split(";").map { it.trim() }.filter { it.isNotEmpty() }.map { part -> checkNotNull(TERM.matchEntire(part)) { "項目を選ぶ条件の書き方が正しくありません：$part" }.destructured.let { (name, operator, value) -> Term(name, operator, value) } }

    val names: List<String> get() = terms.map { it.name }.distinct()
    fun optionsOf(name: String): List<String> = terms.filter { it.name == name && it.operator == "=" }.flatMap { it.options }

    /** 条件の値がすべてあり、どれも合う */
    fun isMetBy(values: Map<String, String>) = terms.all { term -> values[term.name]?.let(term::isMetBy) == true }

    /** 書かれた値に反していない */
    fun isPossibleWith(values: Map<String, String>) = terms.all { term -> values[term.name]?.let(term::isMetBy) != false }

    companion object {
        private val TERM = Regex("([^=<>|;]+)(>=|<=|=)([^=<>;]+)")
        private val NUMBER = Regex("\\d+(\\.\\d+)?")

        fun isValid(text: String) = text.split(";").map { it.trim() }.all { part -> TERM.matchEntire(part)?.let { it.groupValues[2] == "=" || NUMBER.matches(it.groupValues[3]) } == true }
        fun normalize(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFKC).replace(" ", "")
    }
}

/** 区分番号と、オーダーに書いた値で、診療行為を選ぶ（BR-527）。一つに決まらなければ選ばない */
object ProcedureChoices {
    private val table = MedicalProcedureMasterTable

    /** 区分ごとの、選べる基本の項目。患者の年齢と、入院か外来かに合わないものは除く */
    fun candidates(sections: Collection<String>, date: LocalDate, birthDate: LocalDate? = null, setting: MedicalProcedureMasterSetting? = null): Map<String, List<MedicalProcedureMaster>> {
        if (sections.isEmpty()) return emptyMap()
        return table.list {
            (table.sectionCode inList sections.toSet()) and isValidOn(table.validFrom, table.validTo, date) and (table.itemKind.isNull() or (table.itemKind eq MedicalProcedureMasterItemKind.基本))
        }.filter { (birthDate == null || AgeLimit.matches(birthDate, date, it.ageFrom, it.ageTo)) && (setting == null || it.setting == null || it.setting == setting) }.sortedBy { it.id }.groupBy { it.sectionCode!! }
    }

    /** 一つに決まれば、その項目 */
    fun choose(candidates: List<MedicalProcedureMaster>, values: Map<String, String>): MedicalProcedureMaster? =
        candidates.singleOrNull() ?: candidates.filter { ChoiceCondition(it.choiceCondition).isMetBy(values) }.singleOrNull()

    /** 書かれた値に合うかもしれない項目 */
    fun remaining(candidates: List<MedicalProcedureMaster>, values: Map<String, String>): List<MedicalProcedureMaster> =
        candidates.filter { ChoiceCondition(it.choiceCondition).isPossibleWith(values) }.ifEmpty { candidates }

    fun listOf(section: String, candidates: List<MedicalProcedureMaster>): ProcedureChoiceList {
        val conditions = candidates.map { ChoiceCondition(it.choiceCondition) }
        return ProcedureChoiceList(section, conditions.flatMap { it.names }.distinct().map { name -> ChoiceValue(name, conditions.flatMap { it.optionsOf(name) }.distinct()) }, candidates)
    }

    /** まだ値が分からず、項目を分けるもの */
    fun lacking(candidates: List<MedicalProcedureMaster>, values: Map<String, String>): List<String> = remaining(candidates, values).flatMap { ChoiceCondition(it.choiceCondition).names }.distinct() - values.keys

    /** 「創傷処置（100cm2 未満）」の、かっこの前。区分の名前として示す */
    fun nameOf(candidates: List<MedicalProcedureMaster>): String = candidates.first().name.substringBefore("（")

    fun encode(values: Map<String, String>): String? = values.entries.joinToString("\n") { "${it.key}=${it.value}" }.ifEmpty { null }
    fun decode(text: String?): Map<String, String> = text.orEmpty().lines().filter { "=" in it }.associate { it.substringBefore("=") to it.substringAfter("=") }
    fun describe(values: Map<String, String>): String = values.entries.joinToString("、") { "${it.key} ${it.value}" }
}
