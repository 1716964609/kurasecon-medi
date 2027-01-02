package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.procedure
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class Uc005CalculationRulesTest : KuraseconTest() {
    private fun rule(revision: Long, code: String, type: String, vararg more: Pair<String, Any?>) =
        mapOf<String, Any?>("scoreTableRevisionId" to revision, "procedureCode" to code, "ruleType" to type, "source" to "架空の通知 第1") + more

    private fun User.register(rule: Map<String, Any?>) = mutate("registerCalculationRule", "input" to rule, select = "id referenceDate source")
    private fun User.refuse(rule: Map<String, Any?>) = refused("registerCalculationRule", "input" to rule, select = "id")

    private fun User.revision(from: String = "2026-06-01", vararg codes: String = arrayOf("1", "2", "3")) =
        Masters.register(this, from, "procedures" to codes.map { procedure(it) })

    @Test
    fun `UC-005 種類を選ぶと入力する欄が出て、根拠とともに準備中の版に登録する`() {
        val admin = clinic().admin
        val revision = admin.revision()
        val fields = admin.query("ruleFields", "ruleType" to "算定回数", select = "name isRequired")
        assertContains(fields.texts("name"), "maxCount")
        val saved = admin.register(rule(revision, "1", "算定回数", "unit" to "月", "maxCount" to 2))
        assertEquals("架空の通知 第1", saved.text("source"))
        assertEquals(1, admin.query("calculationRules", "scoreTableRevisionId" to revision, select = "id").size())
    }

    @Test
    fun `UC-005 根拠のないルールは登録できない`() {
        val admin = clinic().admin
        val refusal = admin.refuse(rule(admin.revision(), "1", "割合", "ratePercent" to 95, "source" to null))
        assertEquals(listOf("根拠を入力してください"), refusal.reasons)
    }

    @Test
    fun `UC-005 A1 前の版から一括で複製し、廃止されたコードのルールを一覧にする`() {
        val admin = clinic().admin
        val old = admin.revision()
        admin.register(rule(old, "1", "算定回数", "unit" to "月", "maxCount" to 2))
        val gone = admin.register(rule(old, "2", "包括", "relatedProcedureCode" to "3")).recordId
        val new = Masters.register(admin, "2027-06-01", "procedures" to listOf(procedure("1"), procedure("2")), "abolishedCodes" to listOf("3"))
        val result = admin.mutate("copyCalculationRules", "fromRevisionId" to old, "toRevisionId" to new, select = "copied abolished { id }")
        assertEquals(1, result["copied"].asInt())
        assertEquals(listOf(gone), result["abolished"].texts("id").map { it!!.toLong() })
    }

    @Test
    fun `UC-005 A2 施設基準の条件は、経過措置の前後で 2 件持てるが、期間は重ならない`() {
        val admin = clinic().admin
        fun criterion(from: String, to: String?, threshold: String) = mapOf(
            "notation" to "架空基準", "name" to "直近３月の平均在院日数", "formula" to "在院延べ日数÷入退院数", "periodType" to "直近３月",
            "threshold" to threshold, "comparison" to "以下", "rounding" to "切上げ", "effectiveFrom" to from, "effectiveTo" to to,
        )
        admin.mutate("registerFacilityCriterion", "input" to criterion("2026-06-01", "2026-12-31", "21"), select = "id")
        admin.mutate("registerFacilityCriterion", "input" to criterion("2027-01-01", null, "18"), select = "id")
        val refusal = admin.refused("registerFacilityCriterion", "input" to criterion("2026-12-31", null, "18"), select = "id")
        assertEquals(2, refusal.reasons.size)
        assertEquals(2, admin.query("facilityCriteria", select = "id").size())
    }

    @Test
    fun `UC-005 A2 看護必要度の評価項目とコードの対応を登録する`() {
        val admin = clinic().admin
        admin.revision()
        val item = mapOf("itemCode" to "A2", "procedureCode" to "1", "points" to 1, "effectiveFrom" to "2026-06-01")
        admin.mutate("registerNursingNeedItem", "input" to item, select = "id")
        admin.refused("registerNursingNeedItem", "input" to item, select = "id")
        admin.refused("registerNursingNeedItem", "input" to item + ("procedureCode" to "999"), select = "id")
        assertEquals(listOf<String?>("A2"), admin.query("nursingNeedItems", select = "itemCode").texts("itemCode"))
    }

    @Test
    fun `UC-005 A3 重複または矛盾するルールは、相手のルールと理由を示して断る`() {
        val admin = clinic().admin
        val revision = admin.revision()
        val count = rule(revision, "1", "算定回数", "unit" to "月", "maxCount" to 2)
        admin.register(count)
        assertContains(admin.refuse(count).reasons.single(), "重複")
        assertContains(admin.refuse(count + ("maxCount" to 3)).reasons.single(), "矛盾")
        admin.register(rule(revision, "1", "包括", "relatedProcedureCode" to "2"))
        assertContains(admin.refuse(rule(revision, "2", "包括", "relatedProcedureCode" to "1")).reasons.single(), "互いに相手を含んでいます")
    }

    @Test
    fun `BR-530 回数は、ルールに書いた期間で数え、期間が違う上限は矛盾としない`() {
        fun start(text: String) = RuleRequirement.parse("数える期間=$text").periodStart(java.time.LocalDate.parse("2026-07-03"))?.toString()
        assertEquals(listOf("2026-06-27", "2026-07-01", "2026-05-01"), listOf("7日", "1月", "3月").map(::start))
        val admin = clinic().admin
        val revision = admin.revision()
        val count = rule(revision, "1", "算定回数", "unit" to "月", "maxCount" to 1)
        admin.register(count)
        admin.register(count + ("requirement" to "数える期間=7日"))
        for (text in listOf("7", "0日", "7週", ">=7日")) assertRule("BR-011", admin.refuse(rule(revision, "2", "算定回数", "unit" to "月", "maxCount" to 1, "requirement" to "数える期間=$text")))
        assertRule("BR-011", admin.refuse(rule(revision, "2", "加算", "requirement" to "数える期間=7日")))
    }

    @Test
    fun `BR-528 時間の加算には、元になる行為と、基本の時間と、きざみの時間が要る`() {
        val admin = clinic().admin
        val revision = admin.revision()
        fun timed(requirement: String) = rule(revision, "1", "時間の加算", "relatedProcedureCode" to "2", "requirement" to requirement)
        assertRule("BR-528", admin.refuse(timed("基本の時間=120")))
        assertRule("BR-528", admin.refuse(timed("基本の時間=120\nきざみの時間=0")))
        admin.register(timed("基本の時間=120\nきざみの時間=30"))
    }

    @Test
    fun `UC-005 確定した版のルールは変えられない`() {
        val admin = clinic().admin
        val revision = admin.revision()
        Masters.confirm(admin, revision, "1", 100)
        admin.refuse(rule(revision, "1", "算定回数", "unit" to "月", "maxCount" to 2))
    }

    @Test
    fun `BR-010 原則は診療日の版で選び、入院日で判断するルールは入院日の版で選ぶ`() {
        val admin = clinic().admin
        val old = admin.revision()
        admin.register(rule(old, "1", "算定回数", "unit" to "月", "maxCount" to 1))
        admin.register(rule(old, "1", "割合", "ratePercent" to 90, "referenceDate" to "入院日"))
        Masters.confirm(admin, old, "1", 100)
        val new = admin.revision("2027-06-01")
        admin.register(rule(new, "1", "算定回数", "unit" to "月", "maxCount" to 2))
        admin.register(rule(new, "1", "割合", "ratePercent" to 80, "referenceDate" to "入院日"))
        Masters.confirm(admin, new, "1", 100)

        val found = admin.query(
            "applicableRules", "procedureCode" to "1", "serviceDate" to "2027-06-02", "admissionDate" to "2027-05-20", select = "maxCount ratePercent",
        )
        assertEquals(setOf("2", null), found.texts("maxCount").toSet())
        assertEquals(setOf(null, "90"), found.texts("ratePercent").toSet())
    }

    @Test
    fun `BR-011 13 種類のルールは、それぞれに必要な欄がそろわないと登録できない`() {
        val admin = clinic().admin
        val revision = admin.revision()
        val required = mapOf(
            "加算" to ("requirement" to "診察=初診"), "包括" to ("relatedProcedureCode" to "2"), "背反" to ("relatedProcedureCode" to "3"),
            "算定回数" to ("maxCount" to 1), "施設基準" to ("requirement" to "施設基準=架空"), "病名" to ("requirement" to "病名=特定疾患"),
            "年齢" to ("ageTo" to 5), "読み替え" to ("requirement" to "診療の方法=オンライン"), "準用" to ("relatedProcedureCode" to "2"),
            "割合" to ("ratePercent" to 95), "時間帯" to ("timeCondition" to "深夜"), "主たるもの" to ("requirement" to "グループ=架空の処置"),
            "建物の人数" to ("requirement" to "建物の人数>=2"),
        )
        assertEquals(13, required.size)
        for ((type, field) in required) {
            assertRule("BR-011", admin.refuse(rule(revision, "1", type)))
            val extra = when (type) {
                "算定回数" -> arrayOf(field, "unit" to "月")
                "読み替え" -> arrayOf(field, "relatedProcedureCode" to "2")
                else -> arrayOf(field)
            }
            admin.register(rule(revision, "1", type, *extra))
        }
        assertRule("BR-011", admin.refuse(rule(revision, "2", "加算", "requirement" to "知らない条件=1")))
    }

    @Test
    fun `UC-005 マスター編集の権限がなければ登録できない`() {
        val clinic = clinic()
        val revision = clinic.admin.revision()
        assertEquals("FORBIDDEN", clinic.staff().refuse(rule(revision, "1", "算定回数", "unit" to "月", "maxCount" to 2)).code)
    }
}
