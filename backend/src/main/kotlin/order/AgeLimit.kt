package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.karte.Ages
import java.time.LocalDate

/** 国のマスターにある年齢の条件。6歳、生後28日、6歳の翌月（その月の 1 日から）、就学（小学校に入る 4 月 1 日から） */
class AgeLimit private constructor(private val number: Int, private val kind: String) {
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
