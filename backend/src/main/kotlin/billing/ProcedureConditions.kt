package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.order.AgeLimit
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMaster
import java.time.LocalDate

/** 国のマスターの列に書いてある、算定できる患者と医療機関の条件（BR-509） */
internal object ProcedureConditions {
    /** 条件の名前と、合わない理由。[facts] は、算定ルールと同じ、診療の記録から求めた事実 */
    fun unmet(master: MedicalProcedureMaster, facts: Map<String, Set<String>>, birthDate: LocalDate?, date: LocalDate): List<Pair<String, String>> = buildList {
        fun isOther(name: String, needed: String) = facts[name]?.let { it.isNotEmpty() && needed !in it } == true
        master.setting?.name?.let { if (isOther("入外", it)) add("入外" to "${if (it == "入院") "入院" else "外来"}の患者だけが算定できます") }
        master.facilityKind?.name?.let { if (isOther("医療機関の種別", it)) add("医療機関の種別" to "${it}だけが算定できます") }
        if (!AgeLimit.matches(birthDate, date, master.ageFrom, master.ageTo)) add("年齢" to "年齢の条件（${AgeLimit.describe(master.ageFrom, master.ageTo)}）に合いません")
        master.facilityCriterion?.let { needed -> if (facts["施設基準"].orEmpty().none { it in needed.split("|") }) add("施設基準" to "施設基準の条件を満たしていません（施設基準=$needed）") }
    }
}
