package com.sunlightjetrans.kurasecon.medi.common

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class HolidaysTest {
    /** 出典：内閣府「令和 8 年（2026 年）及び令和 9 年（2027 年）の国民の祝日」 https://www8.cao.go.jp/chosei/shukujitsu/gaiyou.html */
    @Test
    fun `BR-262 祝日と休日が、内閣府の公表した 2 年分と一致する`() {
        val published = mapOf(
            2026 to "01-01 01-12 02-11 02-23 03-20 04-29 05-03 05-04 05-05 05-06 07-20 08-11 09-21 09-22 09-23 10-12 11-03 11-23",
            2027 to "01-01 01-11 02-11 02-23 03-21 03-22 04-29 05-03 05-04 05-05 07-19 08-11 09-20 09-23 10-11 11-03 11-23",
        )
        for ((year, days) in published) {
            val first = LocalDate.of(year, 1, 1)
            assertEquals(days.split(" ").map { LocalDate.parse("$year-$it") }, first.datesUntil(first.plusYears(1)).toList().filter(Holidays::isHoliday))
        }
    }
}
