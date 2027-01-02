package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.SampleMasters
import com.sunlightjetrans.kurasecon.medi.demo.DemoScore
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

/** 告示と通知から作った、見本の点数表とルール（令和 8 年 6 月）。患者、薬、病名は架空 */
class Uc005ScoreTableTest : KuraseconTest() {
    override val masters = SampleMasters.点数表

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
        val view = consult(patient, "2026-06-20") { request(it, mapOf("procedureCode" to DemoScore.code("J000/1"))) }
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

    private val confirmAfterHours = "表示する診療時間の外の受診で、医療機関の都合ではないか"

    @Test
    fun `BR-501 夜 9 時の初診では、病院は時間外加算だけを、診療所は夜間・早朝等加算も、確かめるよう知らせる`() {
        fun told(beds: Int, time: String, date: String = "2026-06-15", birthDate: String = "1980-04-01") = with(ScoreScene(this, beds)) {
            val view = consult(patient(birthDate), date, time)
            assertFalse(view.names().any { it.startsWith("時間外加算") || it.startsWith("夜間・早朝") }, "診療時間が分からないので、自動では付けない")
            // 紹介を受けた初診の加算など、受付の時刻と関係のないものは除く
            val times = listOf("時間外", "深夜", "休日", "夜間")
            view.messages("青").filter { "自動では算定していません" in it }.map { it.substringAfter("「").substringBefore("」") }.filter { name -> times.any { it in name } }.toSet()
        }
        assertEquals(setOf("時間外加算（初診）"), told(40, "21:00"))
        assertEquals(setOf("時間外加算（初診）", "夜間・早朝等加算（初診）"), told(0, "21:00"))
        assertEquals(setOf("深夜加算（初診）"), told(40, "23:00"))
        assertEquals(setOf("休日加算（初診）"), told(40, "10:00", date = "2026-06-14"))
        assertEquals(setOf("時間外加算（初診）"), told(40, "13:00", date = "2026-06-13"), "土曜日は正午から")
        assertEquals(setOf("乳幼児時間外加算（初診）"), told(40, "21:00", birthDate = "2022-06-10"))
        assertEquals(emptySet(), told(0, "10:00"))
    }

    @Test
    fun `BR-501 時間外加算と夜間・早朝等加算は、職員がどちらか一つを足す`() {
        with(ScoreScene(this, 0)) {
            val view = consult(patient(), "2026-06-15", "21:00")
            val one = view.add("A000/注9")
            assertEquals(view.total() + 50, one.total())
            assertEquals(emptyList(), one.messages("黄"))
            assertTrue(one.add("A000/注7/時間外").messages("黄").any { "「夜間・早朝等加算（初診）」と同時に算定できません" in it })
        }
        with(ScoreScene(this, 40)) {
            // 6 歳未満では、乳幼児加算 75 点の代わりに 200 点になる（A000 の注 6 のただし書）
            val child = consult(patient("2022-06-10"), "2026-06-15", "21:00")
            assertTrue("乳幼児加算（初診）" in child.charged())
            val night = child.add("A000/注7/乳幼児時間外")
            assertEquals(child.total() - 75 + 200, night.total())
        }
        with(ScoreScene(this, 40)) {
            val view = consult(patient(), "2026-06-15", "21:00")
            val added = view.add("A000/注7/時間外")
            assertEquals(view.total() + 85, added.total())
            assertTrue(added.messages("青").any { confirmAfterHours in it })
            assertTrue(view.add("A000/注9").messages("黄").any { "診療所だけが算定できます" in it }, "病院では算定できない")
        }
    }

    @Test
    fun `UC-058 同じ月の 2 回目からの心電図と超音波検査は、100 分の 90 になる`(): Unit = with(ScoreScene(this)) {
        val patient = patient()
        fun pointsOn(date: String) = consult(patient, date) { perform(it, "D208/1", "D215/2ロ（1）") }.let { view -> listOf("心電図検査（四肢単極誘導及び胸部誘導を含む最低 12 誘導）", "超音波検査（断層撮影法）（胸腹部）").sumOf { view.pointsOf(it) } }
        assertEquals(listOf(660, 594, 660), listOf("2026-06-15", "2026-06-29", "2026-07-06").map(::pointsOn))
    }

    @Test
    fun `UC-058 院内処方では処方料と調剤料が付き、処方箋料は付かない`(): Unit = with(ScoreScene(this)) {
        val inside = consult(patient(), "2026-06-15") { prescribe(it, rp(1, 2, days = 5)) }
        assertEquals(setOf("処方料（その他）", "調剤料（内服薬、浸煎薬及び屯服薬）"), inside.charged().filter { "処方" in it || "調剤" in it }.toSet())
        assertEquals(53, inside.pointsOf("処方料（その他）") + 11)
        val many = consult(patient(), "2026-06-15") { prescribe(it, rp(1, 2, 3, 4, 5, 6, 7, days = 20)) }
        assertEquals(29, many.pointsOf("処方料（７種類以上の内服薬等）"))
        // 院内と院外の両方で出したときは、処方箋料だけになる（F400 の通知の（9））
        val both = consult(patient(), "2026-06-15") {
            prescribe(it, rp(1, days = 5))
            prescribe(it, rp(2, days = 5), dispensing = "院外")
        }
        assertEquals(setOf("処方箋料（その他）"), both.charged().filter { "処方" in it || "調剤" in it }.toSet())
    }

    @Test
    fun `BR-508 並べて書かれた検査の回数の上限も、それぞれの検査で数える`(): Unit = with(ScoreScene(this)) {
        // 通知 D001 (3)：トランスフェリン、アルブミン定量、Ⅳ型コラーゲンは、3 月に 1 回
        val patient = patient()
        fun warned(date: String) = consult(patient, date) { perform(it, "D001/10") }.let { view -> (view.messages("黄") + view.messages("青")).any { "アルブミン定量（尿）" in it && "1 回" in it } }
        assertEquals(listOf(false, true, false), listOf("2026-06-15", "2026-08-15", "2026-11-15").map(::warned))
    }

    @Test
    fun `BR-500 抗原の検査は、発症からの時間と、ぬぐい液を採ったかを確かめるよう知らせる`(): Unit = with(ScoreScene(this)) {
        val view = consult(patient(), "2026-06-15") { perform(it, "D000", "D012/22", "D012/28/ＳＡＲＳ－ＣｏＶ－２抗原定性") }
        assertEquals(listOf(26, 132, 150, 144), listOf("尿中一般物質定性半定量検査", "インフルエンザウイルス抗原定性", "ＳＡＲＳ－ＣｏＶ－２抗原定性", "免疫学的検査判断料").map { view.pointsOf(it) })
        assertFalse("尿・糞便等検査判断料" in view.charged(), "D000 には判断料がない")
        assertTrue(view.messages("青").any { "発症から 48 時間以内に行ったか" in it })
        assertEquals(1, view.messages("青").count { "「鼻腔・咽頭拭い液採取」は、自動では算定していません" in it })
        assertEquals(view.total() + 25, view.add("D419/6").total())
    }

    @Test
    fun `UC-058 注射の点数は、手技と、1 日の点滴の量と、年齢で決まる`(): Unit = with(ScoreScene(this)) {
        fun given(technique: String, dose: Int, birthDate: String = "1980-04-01", unit: String = "mL"): JsonNode {
            val patient = patient(birthDate)
            return consult(patient, "2026-06-15") { give(patient, it, technique, dose, "2026-06-15", unit) }
        }
        fun JsonNode.techniques() = charged().filter { "注射" in it }.toSet()
        assertEquals(setOf("皮内、皮下及び筋肉内注射"), given("皮下注射", 1).techniques())
        assertEquals(setOf("点滴注射（１日分の注射量が 500mL 以上）"), given("点滴", 500).techniques())
        assertEquals(setOf("点滴注射（その他の場合）"), given("点滴", 100).techniques())
        assertEquals(setOf("点滴注射（６歳未満、１日分の注射量が 100mL 以上）", "乳幼児加算（点滴注射）"), given("点滴", 100, "2022-06-10").techniques())
        assertEquals(setOf("点滴注射（その他の場合）", "乳幼児加算（点滴注射）"), given("点滴", 50, "2022-06-10").techniques())
        val unknown = given("点滴", 1, unit = "瓶")
        assertEquals(emptySet(), unknown.techniques())
        assertTrue(unknown.messages("青").any { "１日の注射量が 500 mL 以上か" in it })
    }

    @Test
    fun `UC-058 単純撮影は、部位で写真診断の点数が変わり、2 枚目から 5 枚目までが半分になる`(): Unit = with(ScoreScene(this)) {
        fun taken(part: String, images: Int, vararg more: Pair<String, Any?>) = consult(patient(), "2026-06-15") { xray(it, part, images, *more) }.pointsOf("電子画像管理加算（単純撮影）")
        // 通知の例：2 枚は 128 + 102、3 枚は 170 + 136。電子画像管理加算は 57
        assertEquals(listOf(85 + 68, 128 + 102, 170 + 136, 255 + 204, 255 + 204).map { it + 57 }, listOf(1, 2, 3, 5, 6).map { taken("胸部", it) })
        // 43 + 21.5 = 64.5
        assertEquals(65 + 102 + 57, taken("膝関節", 2, "laterality" to "右"))
    }

    @Test
    fun `UC-058 創傷処置は、面積を合わせた一つの点数だけを算定する`(): Unit = with(ScoreScene(this)) {
        val sizes = (1..5).map { size -> consult(patient(), "2026-06-15") { perform(it, "J000/$size") } }
        assertEquals(listOf(52, 60, 90, 160, 275), sizes.mapIndexed { i, view -> view.total() - 325 })
        assertTrue(consult(patient(), "2026-06-15") { perform(it, "J000/1", "J000/2") }.messages("黄").any { "創傷処置（面積は合わせて数える）" in it })
    }

    @Test
    fun `UC-058 診療情報提供書を渡した記録があれば、診療情報提供料の算定漏れを知らせる`(): Unit = with(ScoreScene(this)) {
        clerk.mutate("updateMedicalInstitution", "input" to institutionInput("991", "架空病院") + ("hintStartedOn" to "2026-06-01"), select = "id")
        val view = consult(patient(), "2026-06-15", record = "専門の病院あての診療情報提供書を渡した")
        assertTrue((view.messages("黄") + view.messages("青")).any { "診療情報提供料（Ⅰ）" in it })
        val added = view.add("B009")
        assertEquals(view.total() + 250, added.total())
        assertTrue(added.messages("青").any { "同じ紹介先には今月初めてか" in it })
    }

    @Test
    fun `UC-058 CT の撮影は月の 2 回目から 100 分の 80、診断は月 1 回になる`(): Unit = with(ScoreScene(this)) {
        val patient = patient()
        val (first, second) = listOf("2026-06-15", "2026-06-22").map { date -> consult(patient, date) { ct(it) } }
        fun JsonNode.tomography() = pointsOf("ＣＴ撮影（その他の機器）")
        assertEquals(560 + 120 + 450, first.tomography())
        assertEquals(448 + 120, second.tomography())
        assertFalse("コンピューター断層診断" in second.charged())
        assertTrue(second.add("E203").messages("黄").any { "「コンピューター断層診断」：月 1 回まで" in it })
    }

    @Test
    fun `BR-011 マルチスライス型の CT は、届出がなければ問題で知らせる`() {
        fun problems(scene: ScoreScene) = with(scene) { consult(patient(), "2026-06-15") { perform(it, "E200/1ハ") }.messages("黄").filter { "ＣＴ撮影" in it } }
        assertEquals(1, problems(ScoreScene(this)).size)
        assertEquals(emptyList(), problems(ScoreScene(this, 40, "外医ＤＸ１", "外在ベⅠ", "Ｃ・Ｍ")))
    }

    @Test
    fun `UC-058 静脈内注射は外来で自動で付き、6 歳未満は加算が付く`(): Unit = with(ScoreScene(this)) {
        fun given(birthDate: String, vararg techniques: String): JsonNode {
            val patient = patient(birthDate)
            return consult(patient, "2026-06-15") { for (technique in techniques) give(patient, it, technique, 10, "2026-06-15") }
        }
        assertEquals(37, given("1980-04-01", "静脈内注射").let { it.pointsOf("静脈内注射") })
        assertEquals(listOf(37, 52), given("2022-06-10", "静脈内注射").let { view -> listOf("静脈内注射", "乳幼児加算（静脈内注射）").map { view.pointsOf(it) } })
        assertEquals(setOf("点滴注射（その他の場合）"), given("1980-04-01", "静脈内注射", "点滴").charged().filter { "注射" in it }.toSet(), "同じ日は主たるものだけ")
        for (technique in listOf("静脈内注射", "皮下注射")) {
            val twice = given("1980-04-01", technique, technique)
            assertEquals(emptySet(), twice.charged().filter { "注射" in it }.toSet(), "回数を決められないので、自動では付けない")
            assertEquals(1, twice.messages("青").count { "2 回以上の実施がある" in it })
        }
    }

    @Test
    fun `UC-058 消炎鎮痛等処置は一つだけを算定し、湿布処置は診療所の外来だけで算定する`() {
        with(ScoreScene(this)) {
            assertEquals(325 + 35, consult(patient(), "2026-06-15") { perform(it, "J119/2") }.total())
            assertTrue(consult(patient(), "2026-06-15") { perform(it, "J119/1", "J119/2") }.messages("黄").any { "「消炎鎮痛等処置」の中で算定できるのは一つだけです" in it })
            assertTrue(consult(patient(), "2026-06-15") { perform(it, "J119/3") }.messages("黄").any { "診療所だけが算定できます" in it })
        }
        with(ScoreScene(this, beds = 0)) {
            val view = consult(patient(), "2026-06-15") { perform(it, "J119/3") }
            assertFalse(view.messages("黄").any { "湿布処置" in it })
            assertTrue(view.messages("青").any { "半肢の大部か" in it })
        }
    }

    @Test
    fun `UC-058 運動器リハビリテーション料は、届出の区分と 1 日 6 単位までを調べ、消炎鎮痛等処置を含む`(): Unit = with(ScoreScene(this, 40, "外医ＤＸ１", "外在ベⅠ", "運Ⅱ")) {
        fun trained(key: String, units: Int, vararg more: String) = consult(patient(), "2026-06-15") {
            request(it, mapOf("procedureCode" to DemoScore.code(key), "quantity" to units), *more.map { other -> mapOf("procedureCode" to DemoScore.code(other)) }.toTypedArray())
        }
        val two = trained("H002/2イ", 2, "J119/2")
        assertEquals(170 * 2, two.pointsOf("運動器リハビリテーション料（Ⅱ）（理学療法士）"))
        assertTrue("消炎鎮痛等処置（器具等による療法）" in two.bundled())
        assertEquals(emptyList(), two.messages("黄").filter { "運動器" in it })
        assertTrue(two.messages("青").any { "150 日以内か" in it })
        assertTrue(trained("H002/2イ", 7).messages("黄").any { "疾患別リハビリの単位数<=6" in it })
        assertTrue(trained("H002/1イ", 1).messages("黄").any { "施設基準=運Ⅰ" in it })
        assertEquals(emptyList(), trained("H002/3ニ", 1).messages("黄").filter { "運動器" in it })
    }
}
