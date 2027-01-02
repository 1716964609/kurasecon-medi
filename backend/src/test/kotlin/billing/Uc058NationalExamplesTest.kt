package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.SampleMasters
import com.sunlightjetrans.kurasecon.medi.demo.DemoScore
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.text
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

/**
 * 国の資料で答えが決まっている計算の例（外来）。患者は架空。どの資料のどこかは、docs/national-examples.md にまとめる。
 * 「通知」は、診療報酬の算定方法の一部改正に伴う実施上の留意事項について（令和 8 年 3 月 5 日 保医発 0305 第 6 号）
 */
class Uc058NationalExamplesTest : KuraseconTest() {
    override val masters = SampleMasters.点数表

    private val names = DemoScore.procedures.associate { it.getValue("code") as String to it.getValue("name") as String }
    private fun name(key: String) = names.getValue(DemoScore.code(key))

    private val image = "電子画像管理加算（単純撮影）"
    private val newborn = "2026-06-01"

    private fun ScoreScene.taken(part: String, images: Int, birthDate: String = "1980-04-01") = consult(patient(birthDate), "2026-06-15") { xray(it, part, images) }

    private fun ScoreScene.device(name: String, method: String, isDigital: Boolean) =
        clerk.mutate("registerImagingDevice", "input" to mapOf("name" to name, "method" to method, "isDigital" to isDigital), select = "id").recordId

    private fun ScoreScene.take(session: Long, device: Long, part: String, vararg more: Pair<String, Any?>) = clinic.perform(
        doctor.mutate("orderImaging", "header" to mapOf("sessionId" to session), "input" to clinic.imagingInput(part, "架空の一般撮影装置", *more) + ("imagingDeviceId" to device), select = "order { id }")["order"].recordId,
    )

    /** [name] の項目がある算定単位に、職員が項目を足す */
    private fun ScoreScene.addTo(view: JsonNode, name: String, vararg keys: String) =
        act("addCalculationItems", "calculationUnitId" to with(view) { unit(name) }["unit"].recordId, "items" to keys.map { mapOf("procedureCode" to DemoScore.code(it)) })

    @Test
    fun `UC-058 BR-266 通知 452 ページ 頭部の単純デジタル撮影 2 枚は、診断 128 点、撮影 102 点`(): Unit = with(ScoreScene(this)) {
        assertEquals(128 + 102 + 57, taken("頭部", 2).pointsOf(image))
    }

    @Test
    fun `UC-058 BR-266 通知 452 ページ 頭部の単純デジタル撮影 3 枚は、診断 170 点、撮影 136 点`(): Unit = with(ScoreScene(this)) {
        assertEquals(170 + 136 + 57, taken("頭部", 3).pointsOf(image))
    }

    @Test
    fun `UC-058 BR-529 通知 452～453 ページ 胸部のアナログ間接撮影 2 枚は、診断 64 点、撮影 45 点`(): Unit = with(ScoreScene(this)) {
        val device = device("架空のアナログ装置", "単純撮影", isDigital = false)
        fun indirect(images: Int): Int {
            val view = consult(patient(), "2026-06-15") { take(it, device, "胸部", "imageCount" to images) }
            return addTo(view, name("E002/1イ"), "E001/注", "E002/注1").pointsOf(name("E002/1イ"))
        }
        assertEquals(64 + 45, indirect(2))
        // 1 枚は 42.5 点 → 43 点と 30 点。4 枚は 106.25 点 → 106 点と 75 点
        assertEquals(listOf(43 + 30, 106 + 75), listOf(indirect(1), indirect(4)))
    }

    @Test
    fun `UC-058 BR-529 通知 454～455 ページ 新生児の単純デジタル撮影は、1 枚で 122 点、3 枚で 245 点`(): Unit = with(ScoreScene(this)) {
        assertEquals(85 + 122 + 57, taken("胸部", 1, newborn).pointsOf(image))
        assertEquals(170 + 245 + 57, taken("胸部", 3, newborn).pointsOf(image))
    }

    @Test
    fun `UC-058 BR-529 通知 454 ページ 乳幼児と幼児の加算も、撮影だけに掛け、端数は最後に直す`(): Unit = with(ScoreScene(this)) {
        // 68 × 1.5 = 102、68 × 1.3 = 88.4 → 88
        assertEquals(listOf(85 + 102 + 57, 85 + 88 + 57, 85 + 68 + 57), listOf("2025-06-01", "2022-06-01", "2020-06-01").map { taken("胸部", 1, it).pointsOf(image) })
    }

    @Test
    fun `UC-058 BR-266 通知 453 ページ 胸部の単純撮影と断層撮影は、写真診断を 2 回算定し、告示 通則 2 で 2 回目を半分にする`(): Unit = with(ScoreScene(this)) {
        val view = consult(patient(), "2026-06-15") {
            xray(it, "胸部", 1)
            take(it, device("架空の断層の装置", "特殊撮影", isDigital = true), "胸部", "imageCount" to 1)
        }
        assertEquals(85 + 68 + 57, view.pointsOf(image))
        assertEquals(48 + 270, view.pointsOf(name("E001/2")))
    }

    @Test
    fun `UC-058 BR-266 告示 第 4 部 第 1 節 通則 3 6 枚目からの写真診断と撮影は算定しない`(): Unit = with(ScoreScene(this)) {
        assertEquals(listOf(255 + 204 + 57, 255 + 204 + 57), listOf(5, 7).map { taken("腹部", it).pointsOf(image) })
    }

    @Test
    fun `UC-058 BR-267 通知 466 ページ 同じ月の 2 回目の CT は、撮影だけが 100 分の 80 で、造影剤使用加算は減らさない`(): Unit = with(ScoreScene(this)) {
        val contrast = clinic.medicine("105", "架空の造影剤", form = "注射", unit = "mL")
        val more = arrayOf<Pair<String, Any?>>("contrastMedicineId" to contrast, "contrastQuantity" to 50)
        val patient = patient()
        val (first, second) = listOf("2026-06-15", "2026-06-22").map { date -> consult(patient, date) { ct(it, *more) }.pointsOf(name("E200/1ホ")) }
        assertEquals(560 + 500 + 120 + 450, first)
        assertEquals(448 + 500 + 120, second)
    }

    @Test
    fun `UC-058 BR-529 通知 466 ページ 幼児の CT の加算は、造影剤使用加算を含めた点数に掛け、診断には掛けない`(): Unit = with(ScoreScene(this)) {
        val contrast = clinic.medicine("105", "架空の造影剤", form = "注射", unit = "mL")
        fun points(vararg more: Pair<String, Any?>) = consult(patient("2022-06-01"), "2026-06-15") { ct(it, *more) }.pointsOf(name("E200/1ホ"))
        assertEquals(560 + 168 + 120 + 450, points())
        // (560 + 500) × 1.3 = 1,378
        assertEquals(1378 + 120 + 450, points("contrastMedicineId" to contrast, "contrastQuantity" to 50))
    }

    @Test
    fun `UC-058 通知 471 ページ 1 日 6 錠 3 日分のトローチ剤は、18 錠分を 1 調剤の外用薬とする`(): Unit = with(ScoreScene(this)) {
        val troche = clinic.medicine("126", "架空のトローチ", form = "外用", unit = "枚")
        val view = consult(patient(), "2026-06-15") { prescribe(it, mapOf("dosageForm" to "外用", "days" to 3, "usageNote" to "1 日 6 回", "items" to listOf(mapOf("facilityMedicineId" to troche, "dose" to "6")))) }
        // 27.60 円 × 18 = 496.80 円 → 50 点。1 日分ずつなら 17 点 × 3
        val medicine = "架空の気道を広げる貼り薬"
        assertEquals(listOf("50", "1", "23"), with(view) { unit(medicine)["unit"] }.let { unit -> listOf("points", "times", "categoryCode").map(unit::text) })
    }

    @Test
    fun `UC-058 通知 471 ページ 外来の調剤料は、剤の数と日数にかかわらず、1 回の処方に 1 回`(): Unit = with(ScoreScene(this)) {
        val view = consult(patient(), "2026-06-15") { prescribe(it, rp(1, days = 7), rp(2, days = 14), rp(3, days = 28)) }
        assertEquals(1, view.names().count { it == name("F000/1イ") })
        assertEquals(1, view.names().count { it == name("F100/3") })
    }

    @Test
    fun `UC-058 疑義解釈 その 1 問 37 やむを得ず院内と院外で薬を出した日は、調剤料と処方料を算定せず、処方箋料と薬剤料を算定する`(): Unit = with(ScoreScene(this)) {
        val view = consult(patient(), "2026-06-15") {
            prescribe(it, rp(1, days = 5))
            prescribe(it, rp(2, days = 5), dispensing = "院外")
        }
        val charged = view.charged()
        assertContains(charged, name("F400/3"))
        assertContains(charged, "架空の降圧錠")
        assertTrue(listOf("F100/3", "F000/1イ").none { name(it) in charged }, "$charged")
    }

    @Test
    fun `UC-058 BR-497 通知 330 ページ ＣＥＡ とＣＡ19-9 は 2 項目の点数になり、外来迅速検体検査加算は 2 項目分の 20 点`(): Unit = with(ScoreScene(this)) {
        val view = consult(patient(), "2026-06-15") { perform(it, "D009/3", "D009/9/CA19―9") }
        assertContains(view.charged(), name("D009/注2イ"))
        assertEquals(230, view.pointsOf(name("D009/注2イ")))
        val added = act("addCalculationItems", "calculationUnitId" to view["units"].get(0)["unit"].recordId, "items" to listOf(mapOf("procedureCode" to DemoScore.code("D/第1節第1款通則3"), "quantity" to 2)))
        assertEquals(20, added.total() - view.total())
    }

    @Test
    fun `UC-058 BR-497 通知 365～368 ページ 併せて測っても一つしか数えない腫瘍マーカーは、選べるいちばん多い数で数える`(): Unit = with(ScoreScene(this)) {
        val (psa, ratio, phi) = listOf("D009/9/前立腺特異抗原（PSA）", DemoScore.procedures.first { (it["name"] as String).startsWith("遊離型ＰＳＡ比") }["code"] as String, "D009/32")
        fun points(vararg keys: String) = consult(patient(), "2026-06-15") { session -> request(session, *keys.map { mapOf("procedureCode" to if (it == ratio) it else DemoScore.code(it)) }.toTypedArray()) }
        // phi は、PSA とも F/T 比とも一緒に数えない。PSA と F/T 比は、別に数える
        assertEquals(230, points(psa, ratio).pointsOf(name("D009/注2イ")))
        assertEquals(230, points(psa, ratio, phi).pointsOf(name("D009/注2イ")))
        assertEquals(290, points(psa, ratio, phi, "D009/3").pointsOf(name("D009/注2ロ")))
        assertTrue(points(psa, phi).names().none { it == name("D009/注2イ") })
    }

    @Test
    fun `UC-058 BR-505 通知 157 ページ 腫瘍マーカーの管理料と内分泌学的検査では、管理料に 2 つの検査の判断料を足さない`(): Unit = with(ScoreScene(this)) {
        val view = consult(patient(), "2026-06-15") { perform(it, "B001/3ロ（1）", "D009/2", "D008/11") }
        assertContains(view.charged(), name("B001/3ロ（1）"))
        assertContains(view.bundled().keys, name("D009/2"), "腫瘍マーカーの検査は、管理料に含まれる")
        assertEquals(1, view.names().count { it == name("D026/5") }, "内分泌学的検査の分の判断料は、算定する")
    }

    @Test
    fun `UC-058 通知 202 ページ 手術前医学管理料は、前の手術で算定してから 1 週間以内の、翌月の手術では算定しない`(): Unit = with(ScoreScene(this)) {
        val patient = patient()
        fun managed(date: String) = consult(patient, date) { perform(it, "B001-4", "L004", "K005/1") }
        assertTrue(managed("2026-06-29").messages("黄").none { name("B001-4") in it })
        assertTrue(managed("2026-07-03").messages("黄").any { name("B001-4") in it })
        assertTrue(managed("2026-08-03").messages("黄").none { name("B001-4") in it })
    }

    @Test
    fun `UC-058 BR-516 告示 F200 注 1 と通知 592 ページ 15 円以下の薬は、投薬なら 1 点、手術なら 0 点。超えれば 10 円ごとに 1 点`() {
        assertEquals(listOf(1, 1, 2, 2, 3), listOf("3.0", "15.0", "15.1", "25.0", "25.1").map { Calculators.medicinePoints(BigDecimal(it), hasMinimum = true).toInt() })
        assertEquals(listOf(0, 2), listOf("15.0", "15.1").map { Calculators.medicinePoints(BigDecimal(it), hasMinimum = false).toInt() })
    }

    @Test
    fun `UC-058 BR-155 通知 476 ページ 1 日分の薬価が 205 円以下の剤は 1 種類と数えるので、7 つの薬でも減らさない`(): Unit = with(ScoreScene(this)) {
        val view = consult(patient(), "2026-06-15") { prescribe(it, rp(1, 2, 3, 4, 5, 6, 7, dose = 1)) }
        assertContains(view.charged(), name("F100/3"))
        assertFalse(name("F100/2") in view.charged())
    }

    @Test
    fun `UC-058 健康保険法 75 条 窓口の負担は、5 円未満を切り捨て、5 円以上を 10 円に切り上げる`(): Unit = with(ScoreScene(this)) {
        val view = consult(patient(), "2026-06-15")
        val points = view.total()
        val burden = BigDecimal(points * 3).divide(BigDecimal.TEN, 0, java.math.RoundingMode.HALF_UP).toInt() * 10
        assertEquals("$burden", view.text("insuranceAmount"))
    }
}
