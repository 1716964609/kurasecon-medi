package com.sunlightjetrans.kurasecon.medi.common

import java.time.Clock
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.YearMonth
import java.time.ZoneId

val JST: ZoneId = ZoneId.of("Asia/Tokyo")

/** 業務の日付は日本時間で決まる。テストでは時計を差し替える */
object AppClock {
    @Volatile
    var clock: Clock = Clock.system(JST)

    fun now(): OffsetDateTime = OffsetDateTime.now(clock).atZoneSameInstant(JST).toOffsetDateTime()
    fun today(): LocalDate = now().toLocalDate()
}

fun OffsetDateTime.toJstDate(): LocalDate = atZoneSameInstant(JST).toLocalDate()
fun LocalDate.atJst(hour: Int = 0, minute: Int = 0): OffsetDateTime = atTime(hour, minute).atZone(JST).toOffsetDateTime()

/** 終了日を含む期間。終了日がなければ、ずっと続く */
data class Period(val from: LocalDate?, val to: LocalDate?) {
    operator fun contains(date: LocalDate) = (from == null || date >= from) && (to == null || date <= to)

    fun overlaps(other: Period) =
        (from == null || other.to == null || from <= other.to) && (other.from == null || to == null || other.from <= to)

    val isOrdered get() = from == null || to == null || from <= to
}

fun parseYearMonth(value: String): YearMonth =
    runCatching { YearMonth.parse(value) }.getOrElse { reject("年月は「2026-06」の形で入力してください") }

private val TIME_OF_DAY = Regex("([01][0-9]|2[0-3]):[0-5][0-9]")
fun isTimeOfDay(value: String) = TIME_OF_DAY.matches(value)
