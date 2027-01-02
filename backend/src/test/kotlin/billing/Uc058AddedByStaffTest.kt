package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.SampleMasters
import com.sunlightjetrans.kurasecon.medi.common.institutionTransaction
import com.sunlightjetrans.kurasecon.medi.demo.DemoScore
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 行ったことが記録に残らず、職員が足す項目。足したときに、届出を調べ、確かめることを示す（BR-496） */
class Uc058AddedByStaffTest : KuraseconTest() {
    override val masters = SampleMasters.点数表

    private class Added(row: Map<String, String>) {
        val items = row.getValue("items").split(" ")
        private val terms = row.getValue("requirement").split("; ")
        val confirmation = terms.single { it.startsWith("$CONFIRMATION=") }.substringAfter("=")

        /** 届出などの、満たすべきこと。なければ空 */
        val facts = (terms - "$CONFIRMATION=$confirmation").filter { "!=" !in it }.groupBy({ it.substringBefore("=") }, { it.substringAfter("=").substringBefore("|") }).mapValues { it.value.toSet() }
    }

    private val added = DemoScore.rows("rules-additions.csv").filter { it["type"] == "条件" }.map(::Added)

    @Test
    fun `UC-058 BR-496 職員が足した項目は、届出があれば確かめることだけを示し、届出がなければ条件を満たさないと示す`(): Unit = with(ScoreScene(this)) {
        val patient = patient()
        val date = LocalDate.parse("2026-12-15")
        assertTrue(added.size > 100)
        val wrong = institutionTransaction(clinic.id) {
            added.chunked(100).flatMap { some ->
                val catalog = MasterCatalog()
                some.flatMap { rule ->
                    rule.items.flatMap { item ->
                        val code = DemoScore.code(item)
                        val present = listOf(CountedProcedure.of(catalog.proceduresOn(listOf(code), date).getValue(code)))
                        fun judge(facts: Map<String, Set<String>>) = RuleEngine(catalog, date, patient, 0, LocalDate.parse("1986-12-15"), facts).judgeAll(present).getValue(code)
                        fun RuleJudgement.isRefused() = problems.any { "条件を満たしていません" in it.message }
                        val (good, bad) = judge(rule.facts) to judge(emptyMap())
                        listOfNotNull(
                            "$item：確かめることを示さない ${good.notes}".takeIf { good.notes.none { rule.confirmation in it } },
                            "$item：届出があるのに断った ${good.problems.map { it.message }}".takeIf { good.isRefused() },
                            "$item：届出がないのに断らない".takeIf { rule.facts.isNotEmpty() && !bad.isRefused() },
                        )
                    }
                }
            }
        }
        assertEquals(emptyList(), wrong.take(20), "${wrong.size} 件が違う")
    }

    private companion object {
        const val CONFIRMATION = "確認"
    }
}
