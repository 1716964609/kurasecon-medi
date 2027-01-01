package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.Holidays
import com.sunlightjetrans.kurasecon.medi.common.JST
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.MonthDay
import java.time.OffsetDateTime

/**
 * 受付の時刻がどの時間帯に当たるか（A000 の通知の（18）～（20）、（23））。医療機関が表示する診療時間は登録していないので、標準の時間で見分ける。
 * 時間外、休日、深夜はどれか一つで、どれでもなければ時間内とする
 */
object VisitHours {
    private val MORNING = LocalTime.of(8, 0)
    private val EVENING = LocalTime.of(18, 0)
    private val MIDNIGHT_FROM = LocalTime.of(22, 0)
    private val MIDNIGHT_TO = LocalTime.of(6, 0)

    /** 祝日のほかに、休日として扱う年末年始 */
    private val YEAR_END = listOf(1 to 2, 1 to 3, 12 to 29, 12 to 30, 12 to 31).map { (month, day) -> MonthDay.of(month, day) }.toSet()

    fun of(at: OffsetDateTime): Set<String> {
        val local = at.atZoneSameInstant(JST)
        val (date, time) = local.toLocalDate() to local.toLocalTime()
        val closing = if (date.dayOfWeek == DayOfWeek.SATURDAY) LocalTime.NOON else EVENING
        val extra = when {
            time >= MIDNIGHT_FROM || time < MIDNIGHT_TO -> "深夜"
            isHoliday(date) -> "休日"
            time < MORNING || time >= closing -> "時間外"
            else -> return setOf("時間内")
        }
        return setOf(extra, "夜間・早朝")
    }

    private fun isHoliday(date: LocalDate) = date.dayOfWeek == DayOfWeek.SUNDAY || Holidays.isHoliday(date) || MonthDay.from(date) in YEAR_END
}

/** 注射の手技（BR-097）は自由に書く文なので、言葉から見分ける。点数の決まりが違うものだけを分ける */
enum class InjectionMethod(val label: String, private vararg val words: String) {
    中心静脈("中心静脈", "中心静脈", "CV"), 点滴("点滴", "点滴"), 静脈内("静脈内", "静脈", "静注"), 皮下など("皮内・皮下・筋肉内", "皮内", "皮下", "筋肉", "筋注");

    companion object {
        /** どの言葉もなければ null。先に書いたものを優先する */
        fun of(technique: String?): InjectionMethod? = technique?.let { text -> entries.firstOrNull { method -> method.words.any { it in text } } }
    }
}
