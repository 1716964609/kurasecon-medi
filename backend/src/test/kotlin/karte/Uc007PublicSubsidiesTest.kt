package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class Uc007PublicSubsidiesTest : KuraseconTest() {
    private fun rule(type: String, vararg more: Pair<String, Any?>) = mapOf<String, Any?>(
        "scope" to "外来", "calculationType" to type, "counterRounding" to "10円未満四捨五入", "claimRounding" to "1円未満四捨五入",
    ) + more

    private fun subsidy(vararg rules: Map<String, Any?>, from: String = "2026-04-01") = mapOf(
        "name" to "架空市こども医療費助成", "issuer" to "架空市", "regionCode" to "99999", "appliesToOutpatient" to true, "appliesToInpatient" to false,
        "validFrom" to from, "burdenRules" to rules.toList(),
    )

    private val select = "subsidy { id name validTo } burdenRules { calculationType dailyLimit timeCondition }"
    private fun User.register(input: Map<String, Any?>) = mutate("registerPublicSubsidy", "input" to input, select = select)

    @Test
    fun `BR-013 初めて出会った制度を登録すると、すぐに選べるようになる`() {
        val admin = clinic().admin
        assertEquals(0, admin.query("publicSubsidies", select = select).size())
        admin.register(subsidy(rule("日上限", "dailyLimit" to "500", "monthlyDaysLimit" to 2)))
        val found = admin.query("publicSubsidies", "on" to "2026-06-15", select = select)[0]
        assertEquals("架空市こども医療費助成", found["subsidy"].text("name"))
        assertEquals("500.00", found["burdenRules"][0].text("dailyLimit"))
    }

    @Test
    fun `UC-007 A1 制度の内容が変わると、古い制度は前日で終わり、新しい制度を使う`() {
        val admin = clinic().admin
        val old = admin.register(subsidy(rule("日上限", "dailyLimit" to "500")))["subsidy"]["id"].asLong()
        admin.mutate(
            "revisePublicSubsidy", "publicSubsidyId" to old, "input" to subsidy(rule("負担なし"), from = "2026-10-01"), select = select,
        )
        fun typeOn(day: String) = admin.query("publicSubsidies", "on" to day, select = select).rows.single()["burdenRules"][0].text("calculationType")
        assertEquals(listOf("日上限", "負担なし"), listOf(typeOn("2026-09-30"), typeOn("2026-10-01")))
    }

    @Test
    fun `UC-007 A2 時間外だけ違うときは、時間内と時間外を 1 件ずつ登録する`() {
        val admin = clinic().admin
        val daytime = rule("日上限", "dailyLimit" to "500", "timeCondition" to "時間内のみ")
        assertContains(admin.refused("registerPublicSubsidy", "input" to subsidy(daytime), select = select).reasons.single(), "1 件ずつ")
        val saved = admin.register(subsidy(daytime, rule("定率と上限", "burdenRate" to 2, "timeCondition" to "時間外のみ")))
        assertEquals(2, saved["burdenRules"].size())
    }

    @Test
    fun `UC-007 A3 必要な数値が足りない、または期間が重なるときは、理由を一覧にする`() {
        val admin = clinic().admin
        val missing = admin.refused("registerPublicSubsidy", "input" to subsidy(rule("月上限"), rule("医療費の分数", "scope" to "入院", "burdenNumerator" to 1)), select = select)
        assertEquals(2, missing.reasons.size)
        admin.register(subsidy(rule("負担なし")))
        val overlap = admin.refused("registerPublicSubsidy", "input" to subsidy(rule("負担なし"), from = "2027-04-01"), select = select)
        assertContains(overlap.reasons.single(), "期間が重なります")
        assertEquals(1, admin.query("publicSubsidies", select = select).size())
    }

    @Test
    fun `UC-007 権限のない職員は登録できない`() {
        val refusal = clinic().staff().refused("registerPublicSubsidy", "input" to subsidy(rule("負担なし")), select = select)
        assertEquals("FORBIDDEN", refusal.code)
    }
}
