package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.procedure
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.billing.OutpatientScene.Companion.rule
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

private fun exclusion(code: String, other: String, period: String = "日", kept: String = "どちらか", hasException: Boolean = false) =
    mapOf("procedureCode" to code, "otherCode" to other, "period" to period, "kept" to kept, "hasException" to hasException, "source" to "架空の注 1")

private fun limit(code: String, unit: String, max: Int, hasException: Boolean = false) = mapOf("procedureCode" to code, "unit" to unit, "maxCount" to max, "hasException" to hasException)

private fun importRelations(user: User, revision: Long, tables: Map<String, Any?>) =
    user.mutate("importProcedureRelations", "files" to tables + ("scoreTableRevisionId" to revision), select = "hasRelations")

private val PROCEDURES = listOf(
    procedure("31", "架空の創傷処置", 52, "400") + ("sectionCode" to "J900"), procedure("32", "架空の管理加算", 54, "120") + ("sectionCode" to "A901"),
    procedure("33", "架空の自動加算", 20, "800"),
)

/** 一緒に取れない項目などの表を持つ場面。点数と組合せは、すべて架空のもの */
private class RelationScene(test: KuraseconTest, vararg tables: Pair<String, Any?>, more: List<Map<String, Any?>> = emptyList(), rules: (Long) -> List<Map<String, Any?>> = { emptyList() }) :
    OutpatientScene(test, extraProcedures = PROCEDURES + more, prepare = { user, revision -> importRelations(user, revision, tables.toMap()) }, extraRules = rules) {

    fun billed(patient: Long, vararg codes: String, at: String = "2026-06-15T10:00:00+09:00", purpose: String = "内科"): JsonNode {
        val session = visit(patient, at, purpose)
        if (codes.isNotEmpty()) request(session, *codes.map { mapOf("procedureCode" to it) }.toTypedArray())
        finish(session)
        return accounting(session)
    }

    fun JsonNode.about(name: String, severity: String = "黄") = messages(severity).filter { "架空の$name" in it && "会計で追加" !in it }
}

class Uc058ProcedureRelationsTest : KuraseconTest() {
    @Test
    fun `BR-505 一緒に取れない二つの項目を、名前と区分番号で知らせる`(): Unit = with(RelationScene(this, "exclusions" to listOf(exclusion("31", "32")))) {
        assertEquals(listOf("「架空の創傷処置（J900）」と「架空の管理加算（A901）」は、同じ日に取れません"), billed(clinic.patient(), "31", "32").about("創傷処置"))
        assertEquals(emptyList(), billed(clinic.patient(), "31").about("創傷処置"), "一方だけなら知らせない")
    }

    @Test
    fun `BR-505 同じ日と同じ月の組は、ほかの会計で算定した分も見て、同時の組は同じ会計だけを見る`(): Unit = with(
        RelationScene(this, "exclusions" to listOf(exclusion("31", "32"), exclusion("6", "32", "月"), exclusion("7", "32", "同時"))),
    ) {
        val patient = clinic.patient()
        billed(patient, "32", at = "2026-06-15T09:00:00+09:00")
        val same = billed(patient, "31", "6", "7", at = "2026-06-15T15:00:00+09:00", purpose = "架空の二度目")
        assertContains(same.about("創傷処置").single(), "同じ日のほかの会計")
        assertEquals(1, same.about("処置（").size + same.about("処置」").size)
        assertEquals(emptyList(), same.about("検査"), "同時の組は、ほかの会計とは比べない")

        at("2026-06-25T09:00")
        val later = billed(patient, "31", "6", at = "2026-06-25T10:00:00+09:00")
        assertEquals(emptyList(), later.about("創傷処置"), "同じ日の組は、ほかの日とは比べない")
        assertContains(later.about("処置」").single(), "6 月 15 日")
        at("2026-07-01T09:00")
        assertEquals(emptyList(), billed(patient, "6", at = "2026-07-01T10:00:00+09:00").about("処置」"), "次の月とは比べない")
    }

    @Test
    fun `BR-505 同じ週の組は、日曜日から土曜日までの暦の週で見る`(): Unit = with(RelationScene(this, "exclusions" to listOf(exclusion("31", "32", "週")))) {
        val patient = clinic.patient()
        billed(patient, "32", at = "2026-06-15T10:00:00+09:00")
        at("2026-06-20T09:00")
        assertEquals(1, billed(patient, "31", at = "2026-06-20T10:00:00+09:00").about("創傷処置").size, "15 日は月曜日、20 日は土曜日")
        at("2026-06-21T09:00")
        assertEquals(emptyList(), billed(patient, "31", at = "2026-06-21T10:00:00+09:00").about("創傷処置"), "21 日は次の週の日曜日")
    }

    @Test
    fun `BR-512 その入院料で算定できない加算と、一つしか算定できない加算を知らせる`(): Unit = with(
        RelationScene(
            this, "wardFees" to listOf(mapOf("procedureCode" to "32", "groupCode" to "架空1")),
            "wardAdditions" to listOf(Triple("架空1", "31", "1"), Triple("架空1", "6", "1"), Triple("架空1", "8", "2"), Triple("架空2", "7", null)).map { (group, code, choice) -> mapOf("groupCode" to group, "procedureCode" to code, "choice" to choice) },
        ),
    ) {
        assertEquals(listOf("「架空の検査」は、「架空の管理加算（A901）」では算定できません"), billed(clinic.patient(), "32", "7").about("検査"))
        assertContains(billed(clinic.patient(), "32", "31", "6").about("創傷処置").single(), "算定できるのは一つだけです")
        assertEquals(emptyList(), billed(clinic.patient(), "32", "31", "8").about("創傷処置"))
        assertEquals(emptyList(), billed(clinic.patient(), "7").about("検査"), "入院料がなければ調べない")
    }

    @Test
    fun `BR-505 含まれる項目は、点数に入れない`(): Unit = with(
        RelationScene(this, "bundles" to listOf(mapOf("procedureCode" to "32", "period" to "月", "groupCode" to "架空1")), "bundleMembers" to listOf("31", "32").map { mapOf("groupCode" to "架空1", "procedureCode" to it) }),
    ) {
        fun JsonNode.isExcluded(name: String) = items().first { it.text("name") == name }.text("isExcluded")
        val patient = clinic.patient()
        val view = billed(patient, "31", "32")
        assertEquals("true" to "false", view.isExcluded("架空の創傷処置") to view.isExcluded("架空の管理加算"), "自分を含むグループでも、自分どうしは比べない")
        assertEquals("管理料", view.items().first { it.text("name") == "架空の創傷処置" }["item"].text("bundledBy"))
        // 初診 100 + 管理加算 54
        assertEquals("154", view.text("totalPoints"))
        assertEquals(emptyList(), view.about("創傷処置"), "点数に入れないので、知らせない")

        at("2026-06-25T09:00")
        assertEquals("true", billed(patient, "31", at = "2026-06-25T10:00:00+09:00").isExcluded("架空の創傷処置"), "同じ月の前の会計に、含むほうがある")
        at("2026-07-01T09:00")
        assertEquals("false", billed(patient, "31", at = "2026-07-01T10:00:00+09:00").isExcluded("架空の創傷処置"))
        at("2026-07-10T09:00")
        assertContains(billed(patient, "32", at = "2026-07-10T10:00:00+09:00").about("創傷処置").single(), "「架空の管理加算（A901）」に含まれます（もう一方は、7 月 1 日に算定しています）")
    }

    @Test
    fun `BR-505 互いに含み合う組は、どちらも点数に入れたまま知らせる`(): Unit = with(
        RelationScene(
            this, "bundles" to listOf("32" to "架空1", "31" to "架空2").map { (code, group) -> mapOf("procedureCode" to code, "period" to "日", "groupCode" to group) },
            "bundleMembers" to listOf("31" to "架空1", "32" to "架空2").map { (code, group) -> mapOf("groupCode" to group, "procedureCode" to code) },
        ),
    ) {
        val view = billed(clinic.patient(), "31", "32")
        assertEquals("206", view.text("totalPoints"))
        assertEquals(1, view.about("創傷処置", "青").size)
    }

    @Test
    fun `BR-506 例外のある組と回数は、青で確かめるように知らせる`(): Unit = with(
        RelationScene(this, "exclusions" to listOf(exclusion("31", "32", hasException = true)), "countLimits" to listOf(limit("6", "日", 1, hasException = true))),
    ) {
        val view = billed(clinic.patient(), "31", "32", "6", "6")
        assertEquals(emptyList(), view.about("創傷処置"))
        assertTrue(view.about("創傷処置", "青").single().endsWith("例外があるので、確かめてください"))
        assertContains(view.about("処置」", "青").single(), "1 日 1 回まで")
    }

    @Test
    fun `BR-507 自動で付ける項目どうしが一緒に取れなければ、決まったほうだけを付ける`() {
        val pairs = listOf("41" to "42", "43" to "44", "45" to "46", "47" to "48")
        val kinds = listOf("この項目", "相手", "どちらか", "どちらか")
        val scene = RelationScene(
            this, "exclusions" to pairs.zip(kinds) { (one, other), kept -> exclusion(one, other, kept = kept, hasException = one == "47") },
            // 番号の大きいほうの点数を高くする
            more = pairs.flatMap { it.toList() }.map { procedure(it, "架空の自動$it", it, "800") },
        ) { revision -> pairs.flatMap { it.toList() }.map { rule(revision, it, "加算", "requirement" to "診察=初診") } }
        with(scene) {
            val names = billed(clinic.patient()).names().filter { "架空の自動" in it }
            assertEquals(setOf("架空の自動41", "架空の自動44", "架空の自動46", "架空の自動47", "架空の自動48"), names.toSet(), "決まっていなければ点数の高いほうを付け、例外のある組は付けたまま知らせる")
        }
    }

    @Test
    fun `BR-507 職員が足した項目は、一緒に取れなくても消さずに知らせる`(): Unit = with(
        RelationScene(this, "exclusions" to listOf(exclusion("33", "31", kept = "この項目"))) { listOf(rule(it, "33", "加算", "requirement" to "診察=初診|再診")) },
    ) {
        val view = billed(clinic.patient())
        val added = act("addCalculationUnit", "sessionAccountingId" to view["accounting"].recordId, "input" to mapOf("items" to listOf(mapOf("procedureCode" to "31"))))
        assertTrue(added.names().containsAll(listOf("架空の自動加算", "架空の創傷処置")))
        assertEquals(1, added.about("創傷処置").size)
    }

    @Test
    fun `BR-508 回数の上限は、前の会計で算定した分も数える`(): Unit = with(RelationScene(this, "countLimits" to listOf(limit("31", "3月", 1), limit("6", "患者", 1), limit("7", "日", 1), limit("8", "入院中", 1)))) {
        val patient = clinic.patient()
        assertEquals(emptyList(), billed(patient, "31", "6", "7", "8").messages("黄").filter { "回まで" in it })
        at("2026-08-31T09:00")
        val august = billed(patient, "31", "7", "8", at = "2026-08-31T10:00:00+09:00")
        assertEquals(listOf("「架空の創傷処置（J900）」は、3 か月に 1 回までです。この期間に、前に 1 回算定しています"), august.messages("黄").filter { "回まで" in it }, "外来では、入院中の回数は調べない")
        at("2026-12-01T09:00")
        val december = billed(patient, "31", "6", "7", "7", at = "2026-12-01T10:00:00+09:00").messages("黄").filter { "回まで" in it }
        assertEquals(setOf("「架空の検査」は、1 日 1 回までです。今回の分で超えます", "「架空の処置」は、1 人の患者に 1 回までです。この期間に、前に 1 回算定しています"), december.toSet())
    }

    @Test
    fun `BR-505 算定ルールで知らせる組と回数は、二度は知らせない`(): Unit = with(
        RelationScene(this, "exclusions" to listOf(exclusion("31", "32")), "countLimits" to listOf(limit("7", "日", 1))) {
            listOf(rule(it, "31", "背反", "relatedProcedureCode" to "32", "unit" to "日"), rule(it, "7", "算定回数", "unit" to "日", "maxCount" to 1))
        },
    ) {
        val view = billed(clinic.patient(), "31", "32", "7", "7")
        // 算定ルールの文は、組の両方の項目に付く
        assertEquals(2, view.messages("黄").count { "と同時に算定できません" in it })
        assertEquals(listOf("「架空の検査」：日 1 回までの上限を超えています"), view.about("検査"))
        assertEquals(emptyList(), (view.messages("黄") + view.messages("青")).filter { "取れません" in it || "回までです" in it }, "表の文は出さない")
    }

    @Test
    fun `BR-505 表は準備中の版にだけ登録でき、表を持たない次の版は、前の版の表を使う`(): Unit = with(RelationScene(this, "exclusions" to listOf(exclusion("31", "32")))) {
        fun refused(revision: Long, vararg tables: Pair<String, Any?>) = clerk.refused("importProcedureRelations", "files" to mapOf("scoreTableRevisionId" to revision) + tables, select = "id")
        val next = Masters.register(clerk, "2026-07-01", "comments" to emptyList<Any>())
        assertRule("BR-505", refused(next, "exclusions" to listOf(exclusion("31", "31"))))
        assertRule("BR-505", refused(next, "countLimits" to listOf(limit("31", "架空の単位", 1))))
        Masters.confirm(clerk, next, "31", 52)
        assertRule("BR-505", refused(next, "exclusions" to listOf(exclusion("31", "32"))))
        at("2026-07-02T09:00")
        assertEquals(1, billed(clinic.patient(), "31", "32", at = "2026-07-02T10:00:00+09:00").about("創傷処置").size)
    }

    @Test
    fun `BR-505 大きい表は分けて送れ、続きでなければ初めから入れ直す`(): Unit = with(RelationScene(this)) {
        val next = Masters.register(clerk, "2026-07-01", "comments" to emptyList<Any>())
        importRelations(clerk, next, mapOf("exclusions" to listOf(exclusion("6", "7"))))
        importRelations(clerk, next, mapOf("exclusions" to listOf(exclusion("31", "32"))))
        importRelations(clerk, next, mapOf("exclusions" to listOf(exclusion("31", "33")), "continues" to true))
        Masters.confirm(clerk, next, "31", 52)
        at("2026-07-02T09:00")
        val view = billed(clinic.patient(), "6", "7", "31", "32", "33", at = "2026-07-02T10:00:00+09:00")
        assertEquals(2, view.about("創傷処置").size)
        assertEquals(emptyList(), view.about("検査"), "入れ直す前の組は残らない")
    }
}
