package com.sunlightjetrans.kurasecon.medi.common

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.MonthDay
import java.time.temporal.TemporalAdjusters

/**
 * 国民の祝日と休日（国民の祝日に関する法律の第 2 条と第 3 条）。
 * 春分と秋分の日は、天文の計算の近似式（2099 年まで）で求める。臨時に法律で変わった年は、ここを直す
 */
object Holidays {
    private val FIXED = listOf(1 to 1, 2 to 11, 2 to 23, 4 to 29, 5 to 3, 5 to 4, 5 to 5, 8 to 11, 11 to 3, 11 to 23).map { (month, day) -> MonthDay.of(month, day) }.toSet()

    /** 月と、第何月曜日か。成人の日、海の日、敬老の日、スポーツの日 */
    private val MONDAYS = mapOf(1 to 2, 7 to 3, 9 to 3, 10 to 2)

    /** 1980 年の春分と秋分の時刻を日で表した値（1 万分の 1 日）と、1 年ごとの遅れ */
    private const val SPRING = 208431L
    private const val AUTUMN = 232488L
    private const val DRIFT = 2422L

    private fun equinox(year: Int, base: Long): Int = (year - 1980).let { ((base + DRIFT * it) / 10000 - it / 4).toInt() }

    private fun isNational(date: LocalDate): Boolean = MonthDay.from(date) in FIXED ||
        MONDAYS[date.monthValue]?.let { date == date.with(TemporalAdjusters.dayOfWeekInMonth(it, DayOfWeek.MONDAY)) } == true ||
        (date.monthValue == 3 && date.dayOfMonth == equinox(date.year, SPRING)) || (date.monthValue == 9 && date.dayOfMonth == equinox(date.year, AUTUMN))

    /** 祝日が日曜日に当たれば、その後の最初の祝日でない日も休む（第 3 条第 2 項） */
    private fun isSubstitute(date: LocalDate): Boolean = generateSequence(date.minusDays(1)) { it.minusDays(1) }.takeWhile(::isNational).any { it.dayOfWeek == DayOfWeek.SUNDAY }

    /** 祝日と、法律で休む日 */
    fun isHoliday(date: LocalDate): Boolean = isNational(date) || isSubstitute(date) || (isNational(date.minusDays(1)) && isNational(date.plusDays(1)))
}
