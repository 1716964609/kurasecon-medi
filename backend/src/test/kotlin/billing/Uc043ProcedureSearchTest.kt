package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters.procedure
import com.sunlightjetrans.kurasecon.medi.billing.OutpatientScene.Companion.rule
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertEquals

private fun item(code: String, name: String, section: String? = null, vararg more: Pair<String, Any?>) = procedure(code, name, 10, "600") + ("sectionCode" to section) + more

private val PROCEDURES = listOf(
    item("160900001", "架空血液検査（ＣＲＰ）", "D915", "kana" to "カクウケツエキケンサ(CRP)"), item("160900002", "架空血液検査", "D915-2", "kana" to "カクウケツエキケンサ"),
    item("160900003", "精密架空血液検査", "D916"), item("160900004", "架空血液検査の長い名前", "D917"), item("160900005", "架空血液検査のさらに長い名前", "D917"),
    item("160900006", "入院架空血液検査", "D918", "setting" to "入院"), item("160900007", "外来架空血液検査", "D918", "setting" to "外来"),
) + (1..60).map { item("1610000%02d".format(it), "架空の多い項目$it", "D920") }

class Uc043ProcedureSearchTest : KuraseconTest() {
    private fun scene() = OutpatientScene(this, extraProcedures = PROCEDURES, extraRules = { listOf(rule(it, "160900005", "加算", "requirement" to "確認=架空の確認")) })

    private fun OutpatientScene.found(keyword: String, vararg more: Pair<String, Any?>) =
        doctor.query("searchAccountingItems", "keyword" to keyword, "on" to "2026-06-15", *more, select = "totalProcedures procedures { code name }")

    private fun OutpatientScene.codes(keyword: String, vararg more: Pair<String, Any?>) = found(keyword, *more)["procedures"].texts("code").map { it!!.takeLast(1) }.toList()

    @Test
    fun `BR-513 診療行為を、名前、読み、区分番号、コードの先頭で探す`(): Unit = with(scene()) {
        assertEquals(listOf("1"), codes("crp"), "全角と半角、大文字と小文字を区別しない")
        assertEquals(setOf("1", "2"), codes("かくうけつえき").toSet(), "ひらがなでも読みで探せる")
        assertEquals(setOf("1", "2"), codes("D915").toSet())
        assertEquals(listOf("2"), codes("ｄ９１５－２"))
        assertEquals(listOf("3"), codes("160900003"))
        assertEquals(listOf("1"), codes("血液　CRP"), "空白で区切った語は、すべて含む")
        assertEquals(emptyList(), codes("血液 架空にない語"))
        assertEquals(listOf("1", "2").toSet(), doctor.query("searchPhysiologicalTests", "keyword" to "D915", "on" to "2026-06-15", select = "code").texts("code").map { it!!.takeLast(1) }.toSet())
    }

    @Test
    fun `BR-513 算定したもの、算定ルールのあるもの、語で始まるもの、名前の短いものの順に並べる`(): Unit = with(scene()) {
        assertEquals(listOf("5", "2", "1", "4", "3", "6", "7"), codes("架空血液検査"))
        val session = visit(clinic.patient())
        request(session, mapOf("procedureCode" to "160900003"))
        finish(session)
        clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to accounting(session)["accounting"].recordId, select = "difference")
        assertEquals(listOf("3", "5", "2"), codes("架空血液検査").take(3), "最近 3 か月に算定したものが先")
        assertEquals(listOf("5", "2"), codes("架空血液検査", "on" to "2026-09-30").take(2), "3 か月を過ぎたものは数えない")
    }

    @Test
    fun `BR-513 入院か外来の一方だけの項目を除き、50 件までと、当てはまる数を返す`(): Unit = with(scene()) {
        assertEquals(setOf("7"), codes("架空血液検査", "setting" to "外来").toSet() - codes("架空血液検査", "setting" to "入院").toSet())
        val many = found("架空の多い項目")
        assertEquals(50 to "60", many["procedures"].size() to many.text("totalProcedures"))
    }
}
