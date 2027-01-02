package com.sunlightjetrans.kurasecon.medi.billing

import kotlin.test.Test
import kotlin.test.assertEquals

/** ルールの条件で、区分番号と、区分の中の番号を指す書き方（UC-005、BR-496） */
class Uc005SectionRangesTest {
    private fun matched(range: String, vararg items: String) = SectionRanges(range).let { ranges -> items.filter { it in ranges } }

    @Test
    fun `UC-005 BR-496 区分番号は、その区分と、その中の番号のすべてを指す`() {
        assertEquals(listOf("K594", "K594/4イ"), matched("K594", "K594", "K594/4イ", "K594-2", "K595"))
        assertEquals(listOf("D215", "D216-2/1", "D217-3"), matched("D215～D217", "D214/2", "D215", "D216-2/1", "D217-3", "D218"))
        assertEquals(listOf("K000", "K939/1"), matched("K", "K000", "K939/1", "J000"))
    }

    @Test
    fun `UC-005 BR-496 区分の中の番号は、その番号と、その中のものだけを指す`() {
        assertEquals(listOf("K594/4", "K594/4イ"), matched("K594/4", "K594", "K594/4", "K594/4イ", "K594/40", "K594/3", "K594-2/4"))
        assertEquals(listOf("K594/4イ"), matched("K594/4イ", "K594/4", "K594/4イ", "K594/4ロ"))
    }

    @Test
    fun `UC-005 BR-496 番号から番号までの範囲は、両端の区分では番号を比べる`() {
        assertEquals(listOf("K524/2", "K524-2", "K525/1", "K526/3イ"), matched("K524/2～K526/3", "K524", "K524/1", "K524/2", "K524-2", "K525/1", "K526/3イ", "K526/4", "K526", "K526-2"))
        assertEquals(listOf("K675/2", "K675/5"), matched("K675/2～K675/5", "K675/1", "K675/2", "K675/5", "K675/6", "K675-2/3"))
    }

    @Test
    fun `UC-005 BR-011 番号の書き方の誤りを見つける`() {
        for (good in listOf("K594/4イ", "K524/2～K526/3", "K524/2～K525-3", "D")) assertEquals(true, SectionRanges(good).isValid, good)
        for (bad in listOf("", "K/2", "594", "K594/", "K594/2イ～K594/4ロ")) assertEquals(false, SectionRanges(bad).isValid, bad)
        assertEquals(listOf("区分番号の書き方が正しくありません：含む区分=K594/4"), RuleRequirement.problemsIn("含む区分=K594/4", RuleRequirement.RANGE))
        assertEquals(emptyList(), RuleRequirement.problemsIn("実施区分=K594/4"))
    }
}
