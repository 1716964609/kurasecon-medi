package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.demo.DemoScore
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

/** 薬剤料と特定保険医療材料料の、価格から点数への直し方。品目と価格は架空 */
class Uc058PriceRulesTest : KuraseconTest() {
    private fun scene() = OutpatientScene(this, prepare = { user, _ ->
        Masters.register(
            user, "2026-04-01",
            "equipment" to listOf(
                equipment("71", "架空のカテーテル", "1244"), equipment("72", "架空のフィルム", "94"), equipment("73", "架空の買った酸素", "0", "購入価格"),
                equipment("74", "架空の割合の加算", "10", "割合加算"), equipment("75", "架空の補正率", "0", "乗算割合"),
            ),
        )
    })

    private fun equipment(code: String, name: String, price: String, priceType: String? = null) = mapOf("code" to code, "name" to name, "price" to price, "priceType" to priceType)

    /** 架空の処置（70 点）と一緒に使ったもの */
    private fun OutpatientScene.treat(vararg supplies: Map<String, Any?>): JsonNode =
        visit(clinic.patient()).let { request(it, mapOf("procedureCode" to "6"), *supplies); finish(it); accounting(it) }

    private fun OutpatientScene.pointsOfTreatment(vararg supplies: Map<String, Any?>) = treat(*supplies).unit("架空の処置")["unit"].text("points")!!.toInt() - 70
    private fun medicine(id: Long, quantity: String) = mapOf("facilityMedicineId" to id, "quantity" to quantity)
    private fun supply(code: String, quantity: String) = mapOf("equipmentCode" to code, "quantity" to quantity)

    @Test
    fun `UC-058 BR-516 15 円以下の薬は、投薬なら 1 点、処置なら 0 点にする`(): Unit = with(scene()) {
        val cheap = medicine(medicines[0], "0.5")
        assertEquals(0, pointsOfTreatment(cheap), "8.25 円の処置の薬")
        assertEquals(2, pointsOfTreatment(medicine(medicines[0], "1")), "16.50 円は、15 円を超える 1.50 円も 1 点に数える")
        // 一緒に使った薬は、合わせてから 15 円と比べる
        assertEquals(2, pointsOfTreatment(cheap, medicine(medicines[1], "0.5")))
        val session = visit(clinic.patient())
        prescribe(session, rp(1, days = 3, dose = 1, more = mapOf("items" to listOf(mapOf("facilityMedicineId" to medicines[0], "dose" to "0.5")))))
        finish(session)
        assertEquals("1", accounting(session).unit("架空の薬1")["unit"].text("points"))
    }

    @Test
    fun `UC-058 BR-517 器材の価格は 10 円で割って四捨五入し、割合の加算は価格に掛けてから割る`(): Unit = with(scene()) {
        assertEquals(124, pointsOfTreatment(supply("71", "1")), "1,244 円")
        assertEquals(9, pointsOfTreatment(supply("72", "1")), "94 円")
        // 94 円 × 1.1 = 103.4 円
        assertEquals(10, pointsOfTreatment(supply("72", "1"), supply("74", "1")))
    }

    @Test
    fun `UC-058 BR-517 購入価格の器材は、数量に入れた円で計算し、入れるまで確定できない`(): Unit = with(scene()) {
        val missing = treat(supply("73", "1"))
        assertContains(missing.messages("赤").single { "価格が決まっていません" in it }, "架空の買った酸素")
        // 87.5 円 × 1.3 = 113.75 円 → 114 円 → 11.4 点
        val filled = treat(supply("73", "87.5"), supply("75", "1.3"))
        assertEquals("81", filled.unit("架空の処置")["unit"].text("points"))
        assertTrue(filled.messages("赤").none { "価格が決まっていません" in it })
    }

    @Test
    fun `UC-058 BR-155 1 日分の薬価が 205 円以下の剤は、薬がいくつあっても 1 種類と数える`(): Unit = with(scene()) {
        fun bill(dose: Int) = visit(clinic.patient()).let { prescribe(it, rp(1, 2, 3, 4, 5, 6, 7, days = 10, dose = dose)); finish(it); accounting(it) }
        assertFalse("架空の多剤減算" in bill(1).names(), "16.50 円 × 7 = 115.50 円")
        assertTrue("架空の多剤減算" in bill(2).names(), "16.50 円 × 2 × 7 = 231 円")
    }

    @Test
    fun `UC-058 BR-155 見本の点数表で、7 種類以上の院内処方は、内服薬の薬剤料だけを 100 分の 90 にする`(): Unit = with(ScoreScene(this)) {
        fun items(vararg numbers: Int) = mapOf<String, Any?>("dosageForm" to "内用", "days" to 10, "usageNote" to "毎食後", "items" to numbers.map { mapOf("facilityMedicineId" to medicines[it], "dose" to "3") })
        val patient = patient()
        val many = consult(patient, "2026-06-15") { prescribe(it, items(0, 1, 2, 3, 4, 5, 6)) }
        // 10.40＋6.10＋12.30＋38.50＋10.40＋14.20＋96.30＝188.20 円。3 錠で 564.60 円 → 56 点。10 日で 560 点
        val reduction = many.unit(NAME)
        assertEquals("-56", reduction.text("totalPoints"))
        assertTrue(many.names().any { it.startsWith("処方料（７種類以上") })
        val few = consult(patient, "2026-07-15") { prescribe(it, items(0, 1, 2, 3, 4, 5)) }
        assertFalse(NAME in few.names())
        assertEquals(DemoScore.code("F200/注3"), many.items().single { it.text("name") == NAME }.text("code"))
    }

    private companion object {
        const val NAME = "薬剤料の減算（外来の、７種類以上の内服薬）"
    }
}
