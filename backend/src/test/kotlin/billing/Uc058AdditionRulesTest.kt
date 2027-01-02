package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.SampleMasters
import com.sunlightjetrans.kurasecon.medi.common.institutionTransaction
import com.sunlightjetrans.kurasecon.medi.demo.DemoScore
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * 点数表の加算のルールを、条件に合う例と、合わない例の 1 件ずつで確かめる。
 * 例は src/test/resources/score/additions.tsv にあり、tools/score-table/examples.py が、条件と年齢の境目から作る
 */
class Uc058AdditionRulesTest : KuraseconTest() {
    override val masters = SampleMasters.点数表

    private class Example(line: String) {
        private val cells = line.split("\t")
        val item = cells[0]
        val answer = cells[1]
        val birthDate: LocalDate = LocalDate.parse(cells[2])
        val date: LocalDate = LocalDate.parse(cells[3])
        val facts = cells[4].split("; ").filter { it.isNotEmpty() }.associate { fact -> fact.substringBefore('=') to fact.substringAfter('=').split("|").toSet() }
        /** 一緒に行ったものと、その回数 */
        val present = cells[5].split(" ").filter { it.isNotEmpty() }.groupingBy { it }.eachCount()

        override fun toString() = "$item（$birthDate 生まれ、$date、$facts、$present）は「$answer」"
    }

    private val examples = javaClass.getResource("/score/additions.tsv")!!.readText().lines().filter { it.isNotBlank() && !it.startsWith("#") }.map(::Example)

    @Test
    fun `UC-058 UC-064 BR-496 BR-533 加算は、条件に合う例だけに付き、記録から判断できない条件があれば、確かめるよう知らせる`(): Unit = with(ScoreScene(this)) {
        val patient = patient()
        val wrong = institutionTransaction(clinic.id) {
            // 届出の組み合わせごとにルールを覚えるので、少しずつ新しくする
            examples.chunked(SHARED).flatMap { some ->
                val catalog = MasterCatalog()
                some.mapNotNull { example ->
                    val masters = catalog.proceduresOn(example.present.keys.map(DemoScore::code), example.date)
                    val present = example.present.map { (key, count) -> CountedProcedure.of(masters.getValue(DemoScore.code(key)), count) }
                    val engine = RuleEngine(catalog, example.date, patient, 0, example.birthDate, example.facts)
                    val code = DemoScore.code(example.item)
                    val answer = if (engine.suggestions(present).any { it.code == code }) "付く" else if (code in engine.unconfirmed(present)) "確かめる" else "付かない"
                    if (answer == example.answer) null else "$answer ← $example"
                }
            }
        }
        assertEquals(emptyList(), wrong.take(SHOWN), "${examples.size} 件のうち ${wrong.size} 件が違う")
    }

    private companion object {
        const val SHOWN = 30
        const val SHARED = 25
    }
}
