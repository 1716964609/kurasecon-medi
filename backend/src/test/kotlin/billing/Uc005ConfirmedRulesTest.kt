package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.procedure
import com.sunlightjetrans.kurasecon.medi.SqlLog
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.common.institutionTransaction
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.text
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 確定した版の算定ルールは、一度読んだら、次の計算でも使う。変えられる版は、そのつど読む */
class Uc005ConfirmedRulesTest : KuraseconTest() {
    private val sql = SqlLog()

    @BeforeTest
    fun startCounting() = sql.start()

    @AfterTest
    fun stopCounting() = sql.stop()

    /** [block] の間に、算定ルールを読んだ回数 */
    private fun readsOfRules(block: () -> Unit): Int {
        sql.statements.clear()
        block()
        assertTrue(sql.statements.isNotEmpty(), "SQL を数えられていない")
        return sql.statements.count { "FROM calculation_rule" in it }
    }

    private fun rule(revision: Long, code: String, requirement: String) =
        mapOf<String, Any?>("scoreTableRevisionId" to revision, "procedureCode" to code, "ruleType" to "加算", "requirement" to requirement, "source" to "架空の通知 第1")

    private fun User.addRule(revision: Long, code: String, requirement: String) =
        mutate("registerCalculationRule", "input" to rule(revision, code, requirement), select = "id").recordId

    /** [from] から使う版。[code] だけを、初診のときに自動で算定する */
    private fun User.revision(from: String, code: String): Long {
        val codes = listOf("1", "2")
        val revision = Masters.register(this, from, "procedures" to codes.map { procedure(it) })
        addRule(revision, code, "診察=初診")
        return revision
    }

    /** 初診の日に、自動で算定する項目 */
    private fun suggested(institution: Long, patient: Long, date: String, testing: Long? = null): List<String> = institutionTransaction(institution) {
        val catalog = MasterCatalog(testing?.let(ScoreTableRevisionTable::get))
        RuleEngine(catalog, LocalDate.parse(date), patient, 0, null, mapOf("診察" to setOf("初診"))).suggestions(emptyList()).map { it.code }
    }

    @Test
    fun `UC-005 UC-058 確定した版で 2 回続けて計算すると、2 回目は算定ルールを読まない`(): Unit = with(OutpatientScene(this)) {
        val session = visit(clinic.patient().also { clinic.insurance(it) })
        request(session, mapOf("procedureCode" to "6"))
        finish(session)
        val accounting = accounting(session)["accounting"].recordId
        fun calculate() = act("recalculateSessionAccounting", "sessionAccountingId" to accounting).let { it.names() to it.text("totalPoints") }
        ConfirmedRuleStore.clear()
        assertEquals(1, readsOfRules { calculate() })
        val before = calculate()
        assertEquals(0, readsOfRules { assertEquals(before, calculate()) })
    }

    @Test
    fun `UC-005 UC-009 準備中の版のルールを直すと、次の照合にすぐ出る`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val revision = Masters.register(clinic.admin, "2026-06-01", "procedures" to listOf(procedure("1"), procedure("2")))
        val rule = clinic.admin.addRule(revision, "1", "診察=初診")
        assertEquals(listOf("1"), suggested(clinic.id, patient, "2026-06-15", revision))
        clinic.admin.mutate("updateCalculationRule", "ruleId" to rule, "input" to rule(revision, "1", "診察=再診"), select = "id")
        clinic.admin.addRule(revision, "2", "診察=初診")
        assertEquals(listOf("2"), suggested(clinic.id, patient, "2026-06-15", revision))
        // 確定していなければ、会計の計算には使わない
        assertEquals(emptyList(), suggested(clinic.id, patient, "2026-06-15"))
    }

    @Test
    fun `UC-005 BR-017 診療日が違えば、それぞれの版のルールで計算する`() {
        val clinic = clinic()
        val patient = clinic.patient()
        for ((from, code) in listOf("2026-04-01" to "1", "2026-06-01" to "2")) Masters.confirm(clinic.admin, clinic.admin.revision(from, code), "1", 100)
        repeat(2) {
            assertEquals(listOf("1"), suggested(clinic.id, patient, "2026-05-31"))
            assertEquals(listOf("2"), suggested(clinic.id, patient, "2026-06-01"))
        }
    }

    @Test
    fun `UC-005 NFR-011 二つの医療機関で、届出の違いが混ざらない`() {
        fun ScoreScene.hasAddition() = with(this) { consult(patient(), "2026-06-15").names().any { it.startsWith("電子的診療情報連携体制整備加算") } }
        val (notified, other) = ScoreScene(this, standards = arrayOf("外医ＤＸ１")) to ScoreScene(this, standards = emptyArray())
        repeat(2) {
            assertTrue(notified.hasAddition())
            assertFalse(other.hasAddition())
        }
    }

    @Test
    fun `UC-005 同時に二つの計算が始まっても、版のルールを読むのは 1 回だけ`() {
        val clinic = clinic()
        val patient = clinic.patient()
        Masters.confirm(clinic.admin, clinic.admin.revision("2026-04-01", "1"), "1", 100)
        val start = CountDownLatch(1)
        val found = java.util.Collections.synchronizedList(mutableListOf<List<String>>())
        val reads = readsOfRules {
            val calculations = List(4) { thread { start.await(); found += suggested(clinic.id, patient, "2026-06-15") } }
            start.countDown()
            calculations.forEach(Thread::join)
        }
        assertEquals(1, reads)
        assertEquals(List(4) { listOf("1") }, found.toList())
    }

    @Test
    fun `UC-005 置いておくのは、新しく使った三つの版まで`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val months = listOf("2026-02", "2026-03", "2026-04", "2026-05")
        for (month in months) Masters.confirm(clinic.admin, clinic.admin.revision("$month-01", "1"), "1", 100)
        fun calculate(month: String) = readsOfRules { suggested(clinic.id, patient, "$month-15") }
        assertEquals(listOf(1, 1, 1), months.take(3).map(::calculate))
        // いちばん前に使ったのは、3 月の版になる
        assertEquals(listOf(0, 1), listOf(calculate("2026-02"), calculate("2026-05")))
        assertEquals(listOf(0, 0, 1), listOf("2026-04", "2026-02", "2026-03").map(::calculate))
    }
}
