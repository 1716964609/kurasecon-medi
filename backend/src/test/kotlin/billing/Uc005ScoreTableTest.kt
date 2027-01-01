package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.demo.DemoScore
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 告示と通知から作った、見本の点数表とルール（令和 8 年 6 月）。患者、薬、病名は架空 */
class Uc005ScoreTableTest : KuraseconTest() {
    private val firstVisit = setOf("初診料", "電子的診療情報連携体制整備加算１（初診）", "外来・在宅ベースアップ評価料（Ⅰ）（初診時）", "外来・在宅物価対応料（初診時）")
    private val chemistry = listOf("1/総ビリルビン", "1/総蛋白", "1/尿素窒素", "1/クレアチニン", "1/尿酸", "1/グルコース", "1/中性脂肪", "3/アスパラギン酸アミノトランスフェラーゼ（ＡＳＴ）", "3/アラニンアミノトランスフェラーゼ（ＡＬＴ）", "1/カリウム").map { "D007/$it" }

    @Test
    fun `UC-058 かぜの初診で薬を 2 種類、院外処方にすると、初診料、加算、処方箋料が付く`(): Unit = with(ScoreScene(this)) {
        val patient = patient()
        val view = consult(patient, "2026-06-15") {
            disease(patient, "204", from = "2026-06-15")
            prescribe(it, rp(1, 2, days = 5), dispensing = "院外")
        }
        assertEquals(firstVisit + "処方箋料（その他）", view.charged())
        // 291 + 15 + 17 + 2 + 60
        assertEquals(385, view.total())
        assertEquals(emptyList(), view.messages("黄"))
    }

    @Test
    fun `UC-058 同じ日の 2 回目は再診料で、月 1 回の加算は重ねて付かない`(): Unit = with(ScoreScene(this)) {
        val patient = patient()
        consult(patient, "2026-06-15") { disease(patient, "204", from = "2026-06-15") }
        val second = consult(patient, "2026-06-15", "15:00", purpose = "架空の二度目")
        assertEquals(setOf("再診料", "外来管理加算", "外来・在宅ベースアップ評価料（Ⅰ）（再診時等）", "外来・在宅物価対応料（再診時等）"), second.charged() - "電子的診療情報連携体制整備加算（再診）")
        val third = consult(patient, "2026-06-20")
        assertFalse("電子的診療情報連携体制整備加算（再診）" in third.charged(), "再診の加算も月 1 回")
        // 76 + 52 + 4 + 2
        assertEquals(134, third.total())
    }

    @Test
    fun `BR-496 BR-499 高血圧の再診で療養計画書を渡した記録があれば知らせ、管理料を足すと、外来管理加算は含まれる`(): Unit = with(ScoreScene(this)) {
        clerk.mutate("updateMedicalInstitution", "input" to institutionInput("991", "架空病院") + ("hintStartedOn" to "2026-06-01"), select = "id")
        val patient = patient()
        val first = consult(patient, "2026-06-15", record = "療養計画書を渡した。") { disease(patient, "201", isMain = true, from = "2026-06-15") }
        assertEquals(emptyList(), first.messages("青").filter { "生活習慣病" in it }, "初診の月は算定できない")
        val view = consult(patient, "2026-07-15", record = "療養計画書を渡して説明した。")
        assertContains(view.messages("青"), "算定漏れのおそれ：療養計画書の記載がありますが、生活習慣病管理料（Ⅱ）が入っていません")
        assertTrue(view.messages("青").any { it.startsWith("「生活習慣病管理料（Ⅰ）（高血圧症を主病とする場合）」は、自動では算定していません") })
        val added = act("addCalculationUnit", "sessionAccountingId" to view["accounting"]["id"].asLong(), "input" to mapOf("items" to listOf(mapOf("procedureCode" to DemoScore.code("B001-3-3")))))
        assertTrue("生活習慣病管理料（Ⅱ）" in added.charged())
        assertEquals("管理料", added.bundled()["外来管理加算"])
        // 76 + 2 + 4 + 2 + 333
        assertEquals(417, added.total())
        assertEquals(emptyList(), added.messages("黄"))
    }

    @Test
    fun `BR-497 管理料（Ⅰ）は検査を含み、管理料（Ⅱ）は含まない`(): Unit = with(ScoreScene(this)) {
        val patient = patient()
        consult(patient, "2026-06-15") { disease(patient, "201", isMain = true, from = "2026-06-15") }
        val first = consult(patient, "2026-07-15") { perform(it, "D005/5", "B001-3/2") }
        assertEquals(setOf("末梢血液一般検査", "血液採取（静脈）", "血液学的検査判断料", "外来管理加算"), first.bundled().filterValues { it == "管理料" }.keys)
        val second = consult(patient, "2026-08-15") { perform(it, "D005/5", "B001-3-3") }
        assertEquals(setOf("外来管理加算"), second.bundled().keys)
        assertTrue("末梢血液一般検査" in second.charged())
    }

    @Test
    fun `UC-058 内服薬が 7 種類なら、処方箋料は低いほうになる`(): Unit = with(ScoreScene(this)) {
        val patient = patient()
        val view = consult(patient, "2026-06-15") { prescribe(it, rp(1, 2, 3, 4, 5, 6, 7), dispensing = "院外") }
        assertEquals(setOf("処方箋料（７種類以上の内服薬等）"), view.charged().filter { "処方箋料" in it }.toSet())
        assertTrue(view.messages("青").any { "「処方箋料（３種類以上の抗不安薬等）」は、自動では算定していません" in it }, "薬の種類からは分からないので、確かめてもらう（BR-496）")
        val corrected = act("addCalculationUnit", "sessionAccountingId" to view["accounting"]["id"].asLong(), "input" to mapOf("items" to listOf(mapOf("procedureCode" to DemoScore.code("F400/1")))))
        assertTrue(corrected.messages("黄").any { it.startsWith("「処方箋料（７種類以上の内服薬等）」：条件を満たしていません") && "処方箋料（３種類以上の抗不安薬等）" in it }, "どちらかを消すよう、名前で知らせる（BR-495）")
    }

    @Test
    fun `BR-497 BR-498 血液の検査をまとめて行うと、採血は 1 回、血液化学は一つの点数になり、同じ月の 2 回目は判断料とＨｂＡ１ｃが付かない`(): Unit = with(ScoreScene(this)) {
        val patient = patient()
        val tests = (listOf("D005/5", "D005/9") + chemistry).toTypedArray()
        val first = consult(patient, "2026-06-15") {
            disease(patient, "204", from = "2026-06-15")
            perform(it, *tests)
        }
        assertEquals(103, first.pointsOf("血液化学検査（10 項目以上）"))
        assertEquals(10, first.bundled().values.count { it == "まとめ" })
        assertEquals(1, first.items().count { it.text("name") == "血液採取（静脈）" })
        assertEquals(setOf("血液学的検査判断料", "生化学的検査（Ⅰ）判断料"), first.charged().filter { "判断料" in it }.toSet())
        // 325 + 21 + 49 + 103 + 40 + 125 + 144
        assertEquals(807, first.total())
        val second = consult(patient, "2026-06-25") { perform(it, *tests) }
        assertEquals(emptyList(), second.charged().filter { "判断料" in it })
        assertEquals("回数の上限", second.bundled()["ヘモグロビンＡ１ｃ（ＨｂＡ１ｃ）"])
        assertTrue(setOf("末梢血液一般検査", "血液採取（静脈）", "血液化学検査（10 項目以上）").all { it in second.charged() })
        val next = consult(patient, "2026-07-02") { perform(it, *tests) }
        assertTrue("ヘモグロビンＡ１ｃ（ＨｂＡ１ｃ）" in next.charged() && "血液学的検査判断料" in next.charged())
    }

    @Test
    fun `BR-497 血液化学検査の点数は項目の数で変わり、5 項目より少なければ一つずつの点数になる`(): Unit = with(ScoreScene(this)) {
        fun summary(count: Int) = consult(patient(), "2026-06-15") { perform(it, *chemistry.take(count).toTypedArray()) }.charged().filter { "血液化学検査" in it || "蛋白" in it }.toSet()
        assertEquals(listOf(setOf("総蛋白"), setOf("血液化学検査（５項目以上７項目以下）"), setOf("血液化学検査（８項目又は９項目）"), setOf("血液化学検査（10 項目以上）")), listOf(4, 7, 9, 10).map(::summary))
        // コレステロールの 3 種類は、二つまでしか数えない
        val cholesterol = arrayOf("D007/3/ＨＤＬ－コレステロール", "D007/3/総コレステロール", "D007/4/ＬＤＬ－コレステロール")
        val four = consult(patient(), "2026-06-15") { perform(it, *cholesterol, "D007/1/尿酸", "D007/1/カリウム") }
        assertEquals(emptyList(), four.charged().filter { "血液化学検査" in it })
        assertEquals(3, four.messages("黄").count { "算定できるのは 2 つだけです" in it })
    }

    @Test
    fun `UC-058 創傷処置をした再診には、外来管理加算が付かない`(): Unit = with(ScoreScene(this)) {
        val patient = patient()
        consult(patient, "2026-06-15") { disease(patient, "205", from = "2026-06-15") }
        val view = consult(patient, "2026-06-20") { request(it, mapOf("procedureCode" to "41")) }
        assertFalse("外来管理加算" in view.names())
        assertTrue("再診料" in view.charged())
    }

    @Test
    fun `UC-058 乳幼児加算は 6 歳未満だけに付く`(): Unit = with(ScoreScene(this)) {
        fun total(birthDate: String) = consult(patient(birthDate), "2026-06-15").let { ("乳幼児加算（初診）" in it.charged()) to it.total() }
        assertEquals(true to 400, total("2021-06-10"), "5 歳")
        assertEquals(false to 325, total("2020-06-10"), "6 歳")
        assertEquals(false to 325, total("1956-06-10"), "70 歳")
    }

    @Test
    fun `UC-058 診療所だけの加算は、診療所の届出に合わせて付き、病院では付かない`() {
        val patientViews = listOf(0, 40).map { beds ->
            with(ScoreScene(this, beds, "時間外２", "明細書発行体制等")) {
                val patient = patient()
                consult(patient, "2026-06-15") { disease(patient, "204", from = "2026-06-15") }
                consult(patient, "2026-06-20").charged()
            }
        }
        assertEquals(setOf("再診料", "外来管理加算", "時間外対応体制加算２", "明細書発行体制等加算", "外来・在宅物価対応料（再診時等）"), patientViews[0])
        assertEquals(setOf("再診料", "外来管理加算", "外来・在宅物価対応料（再診時等）"), patientViews[1])
    }

    @Test
    fun `BR-496 特定疾患の管理料は、管理をしたかを確かめるよう知らせ、28 日以上の処方には加算が付く`() {
        for ((beds, name) in listOf(0 to "特定疾患療養管理料（診療所）", 40 to "特定疾患療養管理料（100 床未満の病院）", 99 to "特定疾患療養管理料（100 床未満の病院）")) with(ScoreScene(this, beds)) {
            val patient = patient()
            consult(patient, "2026-06-15") { disease(patient, "218", isMain = true, from = "2026-06-15") }.let { view -> assertFalse(view.messages("青").any { "特定疾患療養管理料" in it }, "初診から 1 か月以内") }
            val view = consult(patient, "2026-07-20") { prescribe(it, rp(1, days = 28), dispensing = "院外") }
            assertEquals(listOf("「$name」は、自動では算定していません。次のことを確かめて、当てはまれば足してください：治療計画に基づく療養上の管理を行い、要点を診療録に書いたか（BR-496）"), view.messages("青").filter { "特定疾患療養管理料" in it })
            assertTrue("特定疾患処方管理加算（処方箋料）" in view.charged())
        }
    }

    @Test
    fun `BR-496 一般名処方加算は、届け出た医療機関で、一般名で書いたかを確かめるよう知らせる`(): Unit = with(ScoreScene(this, 40, "一般名処方")) {
        val view = consult(patient(), "2026-06-15") { prescribe(it, rp(1), dispensing = "院外") }
        assertEquals(2, view.messages("青").count { "一般名処方加算" in it })
        assertFalse(view.names().any { "一般名処方加算" in it })
    }
}
