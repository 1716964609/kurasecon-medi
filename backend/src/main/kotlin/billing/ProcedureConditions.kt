package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.karte.Ages
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMaster
import java.time.LocalDate

/** 国のマスターにある年齢の条件。6歳、生後28日、6歳の翌月（その月の 1 日から）、就学（小学校に入る 4 月 1 日から） */
internal class AgeLimit private constructor(private val number: Int, private val kind: String) {
    /** その年齢になる日 */
    fun reachedOn(birthDate: LocalDate): LocalDate = when (kind) {
        "歳" -> Ages.dateOfTurning(birthDate, number)
        "歳の翌月" -> Ages.dateOfTurning(birthDate, number).plusMonths(1).withDayOfMonth(1)
        "日" -> birthDate.plusDays(number.toLong())
        // 6 歳に達する日（誕生日の前の日）の後の、初めての 4 月 1 日
        else -> Ages.dateOfTurning(birthDate, SCHOOL_AGE).let { day -> LocalDate.of(day.year, 4, 1).let { if (it > day) it else it.plusYears(1) } }
    }

    companion object {
        private const val SCHOOL_AGE = 6
        private val YEARS = Regex("(\\d{1,3})(歳|歳の翌月)")
        private val DAYS = Regex("生後(\\d{1,3})日")

        fun parse(text: String): AgeLimit? = when {
            text == "就学" -> AgeLimit(0, text)
            else -> YEARS.matchEntire(text)?.let { AgeLimit(it.groupValues[1].toInt(), it.groupValues[2]) } ?: DAYS.matchEntire(text)?.let { AgeLimit(it.groupValues[1].toInt(), "日") }
        }

        fun describe(from: String?, to: String?): String? = when {
            from == null && to == null -> null
            to == null -> "${from}以上"
            from == null -> upTo(to)
            else -> "${from}以上${upTo(to)}"
        }

        private fun upTo(text: String) = when {
            text == "就学" -> "就学前"
            text.endsWith("の翌月") -> "${text.removeSuffix("の翌月")}の誕生月まで"
            else -> "${text}未満"
        }

        fun matches(birthDate: LocalDate?, date: LocalDate, from: String?, to: String?): Boolean {
            if (from == null && to == null) return true
            if (birthDate == null) return false
            return (from == null || parse(from)?.reachedOn(birthDate)?.let { date >= it } != false) && (to == null || parse(to)?.reachedOn(birthDate)?.let { date < it } != false)
        }
    }
}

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
