package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMaster
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterItemKind
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterPointType

/**
 * 割合の加算と減算を掛ける相手（BR-529）。「,」で並べ、「E200」は一つの区分、「K000～K617-6」は区分の続き、「K633/4」は区分の中の番号を指す。
 * 「-」で始まるものは除く。「-注」と書くと、注の加算を除く。決めていなければ、自分と同じ区分に掛ける
 */
class RateTargets(text: String) {
    private val terms = text.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    private val excludesNotes = EXCEPT_NOTES in terms
    private val included = terms.filter { !it.startsWith("-") }.map(::Target)
    private val excluded = terms.filter { it.startsWith("-") && it != EXCEPT_NOTES }.map { Target(it.drop(1)) }

    val isValid: Boolean get() = included.isNotEmpty() && (included + excluded).all { it.isValid }

    operator fun contains(procedure: MedicalProcedureMaster): Boolean {
        val section = procedure.sectionCode ?: return false
        if (procedure.pointType in SEPARATE || procedure.itemKind == MedicalProcedureMasterItemKind.通則加算) return false
        if (excludesNotes && procedure.itemKind == MedicalProcedureMasterItemKind.加算) return false
        return included.any { it.matches(section, procedure.itemNumber) } && excluded.none { it.matches(section, procedure.itemNumber) }
    }

    private class Target(text: String) {
        private val sections = SectionRanges(text.substringBefore("/"))
        private val number = text.substringAfter("/", "").ifEmpty { null }
        val isValid get() = sections.isValid

        /** 「4」は、4 と、その中の 4イ などを指す。40 は指さない */
        fun matches(section: String, item: String?) =
            section in sections && (number == null || item == number || item != null && item.startsWith(number) && !item[number.length].isDigit())
    }

    companion object {
        private const val EXCEPT_NOTES = "-注"
        private val SEPARATE = setOf(MedicalProcedureMasterPointType.割合加算, MedicalProcedureMasterPointType.割合減算, MedicalProcedureMasterPointType.減点)

        fun of(rate: MedicalProcedureMaster): RateTargets? = (rate.rateSections ?: rate.sectionCode)?.let(::RateTargets)
    }
}
