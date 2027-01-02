package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.demo.DemoScore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 加算を自動で付けるとき、前に算定した分と、職員が確かめることの示し方（BR-536、BR-537） */
class Uc058ConfirmationsTest : KuraseconTest() {
    private fun name(key: String) = DemoScore.procedures.single { it["code"] == DemoScore.code(key) }.getValue("name").toString()

    @Test
    fun `BR-537 月 1 回の加算は、今月すでに算定していれば自動では付かず、次の月には付く`(): Unit = with(ScoreScene(this, 0, "外来感染", "連携強化")) {
        val patient = patient()
        val (first, again) = name("A000/注11/外来感染対策向上加算") to name("A001/注15/外来感染対策向上加算")
        // 続いている病気があるので、2 回目からは再診になる
        assertTrue(first in consult(patient, "2026-06-15") { disease(patient, "201", isMain = true, from = "2026-06-15") }.charged())
        val second = consult(patient, "2026-06-22")
        assertTrue(name("A001") in second.charged(), "${second.charged()}")
        assertTrue(again !in second.charged(), "初診のときの加算と、同じ月には一緒に取れない")
        assertTrue(second.messages("青").none { again in it } && second.messages("黄").none { again in it }, "取れないものは、知らせもしない")
        val next = consult(patient, "2026-07-06").charged()
        assertTrue(again in next && name("A001/注16") in next, "$next")
        assertTrue(again !in consult(patient, "2026-07-13").charged(), "同じ月の 2 回目")
    }

    @Test
    fun `BR-536 一つの行為に、確かめる加算がいくつもあれば、一つの知らせにまとめる`(): Unit = with(ScoreScene(this)) {
        val view = consult(patient(), "2026-06-15") { perform(it, "D206/1") }
        val told = view.messages("青").filter { "BR-536" in it }
        assertTrue(told.isNotEmpty() && told.all { name("D206/1") in it && it.length <= 500 }, "$told")
        for (key in listOf("D206/注4", "D206/注5", "D206/注10")) assertEquals(1, told.count { name(key) in it }, key)
        assertEquals(emptyList(), view.messages("青").filter { "BR-496" in it && name("D206/注4") in it }, "同じことを、二度は知らせない")
        assertTrue(name("D206/注4") !in view.charged())
    }

    @Test
    fun `UC-064 BR-538 入院中の調剤料は、薬を使う日に 1 日 1 回付き、使わない日には付かない`(): Unit = with(WardScene(this)) {
        val stay = admit(ward("架空の一般", "一般", "一般病棟入院基本料（急性期一般入院料６）"))
        val medicine = clinic.medicine("101")
        prescribe(stay, "2026-06-11", medicine, days = 3)
        prescribe(stay, "2026-06-12", medicine, type = "臨時", days = 1)
        val fee = name("F000/2")
        assertEquals(listOf(false, true, true, true, false), (10..14).map { fee in day(stay, "2026-06-$it").points })
    }
}
