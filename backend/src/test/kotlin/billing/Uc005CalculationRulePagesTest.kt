package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.procedure
import com.sunlightjetrans.kurasecon.medi.SampleMasters
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

/** 算定ルールを、絞って、1 ページずつ返す（BR-546） */
class Uc005CalculationRulePagesTest : KuraseconTest() {
    private fun User.page(revision: Long, page: Int, size: Int, vararg more: Pair<String, Any?>, select: String = NAMES): JsonNode =
        query("calculationRulePage", "scoreTableRevisionId" to revision, "page" to page, "size" to size, *more, select = select)

    private fun JsonNode.ids() = this["rows"].rows.map { it["rule"].recordId }

    @Test
    fun `BR-546 見本の点数表のルールは、全部のページをつなぐと全件になり、最後のページでも応答が 200 KB より小さい`() {
        useMasters(SampleMasters.点数表)
        val admin = clinic().admin
        val revision = admin.query("scoreTableRevisions", select = "id").rows.first().recordId
        val all = admin.query("calculationRules", "scoreTableRevisionId" to revision, select = "id").rows.map { it.recordId }
        val first = admin.page(revision, 0, 100)
        assertEquals(all.size, first["total"].asInt())
        val last = (all.size - 1) / 100
        val pages = (0..last).map { admin.page(revision, it, 100) }
        val found = pages.flatMap { it.ids() }
        assertEquals(found.size, found.toSet().size, "同じルールが二度出る")
        assertEquals(all.toSet(), found.toSet())
        val sections = pages.flatMap { it["rows"].rows }.mapNotNull { it["procedure"].text("sectionCode") }
        assertEquals(sections.distinct().size, sections.zipWithNext().count { (a, b) -> a != b } + 1, "同じ区分番号が離れている")
        for (number in listOf(0, last / 2, last)) assertTrue(admin.page(revision, number, 100, select = WHOLE).toString().toByteArray().size < 200_000, "$number ページの応答が大きい")
        assertEquals(all.size to 0, admin.page(revision, last + 1, 100).let { it["total"].asInt() to it["rows"].size() })
    }

    @Test
    fun `BR-546 名前、読み、区分番号、条件、根拠、相手の行為で探し、全角と半角を区別しない`() {
        val admin = clinic().admin
        val revision = Masters.register(admin, "2026-06-01", "procedures" to listOf(
            procedure("1", name = "架空のＣＴ撮影") + mapOf("kana" to "カクウノシーティーサツエイ", "sectionCode" to "E200"), procedure("2", name = "架空の加算") + mapOf("sectionCode" to "A001"), procedure("3", name = "架空の処置") + mapOf("sectionCode" to "J000"),
        ))
        fun rule(code: String, type: String, vararg more: Pair<String, Any?>) =
            admin.mutate("registerCalculationRule", "input" to mapOf("scoreTableRevisionId" to revision, "procedureCode" to code, "ruleType" to type, "source" to "架空の通知") + more, select = "id").recordId
        val count = rule("1", "算定回数", "unit" to "月", "maxCount" to 1, "needsRecord" to true)
        val addition = rule("2", "加算", "requirement" to "施設基準=架空Ａ１", "needsDocument" to true)
        val bundle = rule("3", "包括", "relatedProcedureCode" to "1", "source" to "架空の告示 第５")
        fun found(vararg more: Pair<String, Any?>) = admin.page(revision, 0, 10, *more).let { page -> page.ids().also { assertEquals(it.size, page["total"].asInt()) } }

        assertEquals(listOf(addition, count, bundle), found(), "区分番号の順")
        for (word in listOf("CT", "ｃｔ", "しーてぃー", "ｼｰﾃｨｰ", "e200", "Ｅ２００")) assertEquals(listOf(count, bundle), found("keyword" to word), word)
        assertEquals(listOf(addition), found("keyword" to "架空A1"))
        assertEquals(listOf(bundle), found("keyword" to "告示　第5"))
        assertEquals(listOf(bundle), found("keyword" to "処置 CT"), "語句を分けて書くと、すべてを含むもの")
        assertEquals(emptyList(), found("keyword" to "%"), "記号も、ただの文字として探す")
        assertEquals(listOf(count), found("keyword" to "CT", "ruleType" to "算定回数"))
        assertEquals(listOf(addition, count), found("needsRecordOrDocument" to true))
        assertEquals(3, found("needsRecordOrDocument" to false, "keyword" to " ").size)
        val row = admin.page(revision, 2, 1)["rows"].rows.single()
        assertEquals(listOf("架空の処置", "架空のＣＴ撮影"), listOf(row["procedure"].text("name"), row["relatedProcedure"].text("name")))
        assertEquals(3 to 0, admin.page(revision, 9, 10).let { it["total"].asInt() to it["rows"].size() })
        for ((page, size) in listOf(-1 to 10, 0 to 0, 0 to 101)) admin.refusedQuery("calculationRulePage", "scoreTableRevisionId" to revision, "page" to page, "size" to size, select = "total")
    }

    private companion object {
        const val NAMES = "total rows { rule { id } procedure { name sectionCode } relatedProcedure { name } }"
        const val RULE = "id scoreTableRevisionId medicalProcedureMasterId ruleType relatedProcedureId requirement unit maxCount countScope startPoint maxDays referenceDate ratePercent ageFrom ageTo timeCondition needsRecord needsDocument note source"
        const val PROCEDURE = "id code name points sectionCode"
        const val WHOLE = "total rows { rule { $RULE } procedure { $PROCEDURE } relatedProcedure { $PROCEDURE } }"
    }
}
