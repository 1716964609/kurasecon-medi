package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.SampleMasters
import com.sunlightjetrans.kurasecon.medi.demo.DemoPrices
import com.sunlightjetrans.kurasecon.medi.demo.DemoScore
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 告示と通知から作った、入院料と、入院料の加算のルール（令和 8 年 6 月）。患者は架空 */
class Uc064WardFeesTest : KuraseconTest() {
    override val masters = SampleMasters.点数表

    private val first = "2026-06-10"

    private companion object {
        const val WOUND = "K000/1/創傷処理（筋肉、臓器に達するもの（長径５センチメートル未満））"
    }

    @Test
    fun `UC-064 BR-520 一般病棟の入院料は、届け出た区分のものだけが毎日付く`(): Unit = with(WardScene(this)) {
        val divisions = listOf(
            "１イ" to "急性期病院Ａ一般入院料", "１ロ" to "急性期病院Ｂ一般入院料", "２イ" to "急性期一般入院料１", "２ロ" to "急性期一般入院料２", "２ハ" to "急性期一般入院料３", "２ニ" to "急性期一般入院料４", "２ホ" to "急性期一般入院料５",
            "２ヘ" to "急性期一般入院料６", "３イ" to "地域一般入院料１", "３ロ" to "地域一般入院料２", "３ハ" to "地域一般入院料３",
        )
        for ((key, division) in divisions) {
            val stay = admit(ward(division, "一般", "一般病棟入院基本料（$division）"))
            val fees = day(stay, first).fees.filter { "期間" !in it }
            assertEquals(listOf(name("A100/${key.replace('１', '1').replace('２', '2').replace('３', '3')}")), fees, division)
        }
        val unfiled = day(admit(ward("架空の届出のない病棟", "一般")), first)
        assertEquals(emptySet(), unfiled.fees, "届出がなければ、入院料も、期間の加算も付けない")
        assertTrue(unfiled.messages.any { it.startsWith("入院料が算定されていません") }, "${unfiled.messages}")
    }

    @Test
    fun `UC-064 一般病棟の入院の初期の加算は、14 日目までと 30 日目までで変わり、31 日目からは付かない`(): Unit = with(WardScene(this)) {
        val stay = admit(ward("架空病棟", "一般", "一般病棟入院基本料（急性期一般入院料６）"))
        val early = setOf(name("A100/注3イ"), name("A100/注3ロ"))
        fun additionOn(date: String) = day(stay, date).fees.intersect(early)
        assertEquals(setOf(name("A100/注3イ")), additionOn("2026-06-23"), "14 日目")
        assertEquals(setOf(name("A100/注3ロ")), additionOn("2026-06-24"), "15 日目")
        assertEquals(setOf(name("A100/注3ロ")), additionOn("2026-07-09"), "30 日目")
        assertEquals(emptySet(), additionOn("2026-07-10"), "31 日目")
    }

    @Test
    fun `BR-522 療養病棟の入院料は、二つの医療区分、ADL 区分、生活療養、届出の区分で決まる`(): Unit = with(WardScene(this)) {
        val kana = "イロハニホヘトチリヌルヲワカヨタレソツネナラムウヰノオクヤマ"
        for (type in 1..2) {
            val ward = ward("架空の療養$type", "療養", "療養病棟入院基本料（療養病棟入院料$type）")
            for (condition in 1..3) for (treatment in 1..3) for (adl in 1..3) {
                val isOld = (condition + treatment + adl) % 2 == 0
                val stay = admit(ward, birthDate = if (isOld) "1950-01-01" else "1970-01-01")
                evaluate(stay, CareKeys.CONDITION to condition, CareKeys.TREATMENT to treatment, "ADL 区分" to adl)
                val key = "A101/$type${kana[(3 - condition) * 9 + (3 - treatment) * 3 + (3 - adl)]}" + if (isOld) "/生活療養を受ける場合" else ""
                assertEquals(setOf(name(key)), day(stay, first).fees, "$condition $treatment $adl")
            }
        }
    }

    private object CareKeys {
        const val CONDITION = "医療区分（疾患・状態）"
        const val TREATMENT = "医療区分（処置等）"
    }

    @Test
    fun `BR-522 全体の医療区分だけを記録したときは、決まる分だけ補い、決まらなければ入院料を付けずに知らせる`(): Unit = with(WardScene(this)) {
        val ward = ward("架空の療養", "療養", "療養病棟入院基本料（療養病棟入院料２）")
        fun feesOf(vararg grades: Pair<String, Int>) = admit(ward).let { evaluate(it, *grades, "ADL 区分" to 1); day(it, first) }
        assertEquals(setOf(name("A101/2オ")), feesOf("医療区分" to 1).fees, "1 なら、二つとも 1")
        assertEquals(setOf(name("A101/2ソ")), feesOf("医療区分" to 2, CareKeys.TREATMENT to 1).fees, "処置等が 1 で全体が 2 なら、疾患・状態が 2")
        val undecided = feesOf("医療区分" to 2)
        assertEquals(emptySet(), undecided.fees)
        assertTrue(undecided.messages.any { "BR-522" in it }, "${undecided.messages}")
    }

    @Test
    fun `BR-521 BR-181 地域包括ケアの入院料は、その病棟に入った日から数えて、40 日、60 日で変わる`(): Unit = with(WardScene(this)) {
        val general = ward("架空の一般", "一般", "一般病棟入院基本料（急性期一般入院料６）")
        val care = ward("架空の地域包括ケア", "地域包括ケア", "地域包括ケア病棟入院料４")
        val stay = admit(general, "2026-06-10")
        at("2026-12-28T10:00")
        move(stay, care, "2026-06-20T10:00:00+09:00")
        assertTrue(name("A100/2ヘ") in day(stay, "2026-06-19").fees)
        assertEquals(setOf(name("A308-3/7イ")), day(stay, "2026-06-20").fees, "1 日目")
        assertEquals(setOf(name("A308-3/7イ")), day(stay, "2026-07-29").fees, "40 日目")
        assertEquals(setOf(name("A308-3/7ロ")), day(stay, "2026-07-30").fees, "41 日目")
        assertEquals(setOf(name("A308-3/7ロ")), day(stay, "2026-08-18").fees, "60 日目")
        val beyond = day(stay, "2026-08-19")
        assertEquals(emptySet(), beyond.fees, "61 日目")
        assertTrue(beyond.messages.any { "61 日目" in it && "BR-181" in it }, "${beyond.messages}")
    }

    @Test
    fun `BR-521 回復期リハの入院料は届出の区分で決まり、日数の上限になりうる日を過ぎると知らせる`(): Unit = with(WardScene(this)) {
        for (level in 1..5) {
            val stay = admit(ward("架空の回復期$level", "回復期リハ", "回復期リハビリテーション病棟入院料$level"))
            assertEquals(setOf(name("A308/$level")), day(stay, first).fees)
            if (level == 5) {
                assertFalse(day(stay, "2026-08-08").messages.any { "BR-521" in it }, "60 日目")
                assertTrue(day(stay, "2026-08-09").messages.any { "60 日を過ぎました" in it && "BR-521" in it }, "61 日目")
            }
        }
    }

    /** 届出の名前、略称、付く加算、入院の何日目か */
    private val additions = listOf(
        listOf("急性期総合体制加算５", "急総５", "A200/5イ", "1", "no"), listOf("診療録管理体制加算１", "診療録１", "A207/1", "1"), listOf("医師事務作業補助体制加算１（20対１補助体制加算）", "事補１", "A207-2/1ロ", "1"),
        listOf("急性期看護補助体制加算（25対１急性期看護補助体制加算（看護補助者５割以上））", "急性看補", "A207-3/1", "1"), listOf("看護職員夜間配置加算（看護職員夜間12対１配置加算１）", "看夜配", "A207-4/1イ", "1"), listOf("地域加算（３級地）", "", "A218/3", "1"),
        listOf("療養環境加算", "療", "A219", "1"), listOf("医療安全対策加算１（医療安全対策地域連携加算１）", "医療安全１", "A234/1", "1"), listOf("感染対策向上加算１（指導強化加算）", "感染対策１", "A234-2/1", "1"),
        listOf("患者サポート体制充実加算", "患サポ", "A234-3", "1"), listOf("データ提出加算（データ提出加算１）", "データ提", "A245/1ロ", "1"), listOf("病棟薬剤業務実施加算１", "病棟薬１", "A244/1", "1"),
        listOf("地域支援・医薬品供給対応体制加算１", "地薬供１", "A243/1", "1"),
    )

    @Test
    fun `BR-518 BR-520 入院料の加算は、届け出たものが、その入院料で算定できるときだけ付く`(): Unit = with(WardScene(this)) {
        val general = admit(ward("架空の一般", "一般", "一般病棟入院基本料（急性期一般入院料６）"))
        val recovery = admit(ward("架空の回復期", "回復期リハ", "回復期リハビリテーション病棟入院料５"))
        // 告示 Ａ３０８ 注３ が、回復期リハビリテーション病棟入院料に含まれないとしている加算
        val allowedInRecovery = setOf("A207-2/1ロ", "A218/3", "A234/1", "A234-2/1", "A234-3", "A245/1ロ")
        val always = setOf(name("A100/2ヘ"), name("A100/注3イ"))
        assertEquals(always, day(general, first).fees)
        val filed = mutableListOf<String>()
        for (addition in additions) {
            val (title, notation, key) = addition
            val isAllowed = addition.size == 4
            val before = day(general, first).fees
            assertFalse(name(key) in before, "$title を届け出る前")
            standard(title, notation.ifEmpty { null })
            assertEquals(isAllowed, name(key) in day(general, first).fees, "$title を届け出た後")
            filed += key
        }
        val fees = day(recovery, first).fees
        assertEquals(allowedInRecovery.map(::name).toSet(), filed.map(::name).filter { it in fees }.toSet())
        // 名前のかっこの中の区分で、注の加算も決まる
        assertTrue(setOf(name("A234/注2イ"), name("A234-2/注2")).all { it in day(general, first).fees })
        // 入院初日の加算は、2 日目には付かない。14 日目までの加算は、15 日目には付かない
        val second = day(general, "2026-06-11").fees
        assertEquals(setOf("A207-3/1", "A207-4/1イ", "A218/3", "A219").map(::name).toSet(), filed.map(::name).filter { it in second }.toSet())
        val later = day(general, "2026-06-24").fees
        assertEquals(setOf("A218/3", "A219", "A244/1").map(::name).toSet(), filed.map(::name).filter { it in later }.toSet())
    }

    @Test
    fun `BR-519 療養病棟では、検査、投薬、注射を入院料に含め、手術と退院時に出した薬は含めない`(): Unit = with(WardScene(this)) {
        val stay = admit(ward("架空の療養", "療養", "療養病棟入院基本料（療養病棟入院料２）"))
        evaluate(stay, "医療区分" to 1, "ADL 区分" to 1)
        val medicine = clinic.medicine("101", "架空の降圧錠")
        request(stay, first, "D005/5", WOUND)
        prescribe(stay, first, medicine)
        prescribe(stay, "2026-06-12", medicine, type = "退院時")
        val day = day(stay, first)
        assertEquals("入院料", day.excluded[name("D005/5")])
        assertFalse(name(WOUND) in day.excluded)
        val medicineName = "架空の降圧錠"
        assertEquals("入院料", day.excluded[medicineName])
        assertFalse(medicineName in day(stay, "2026-06-12").excluded, "退院時に出した薬")
        // 一般病棟では含めない
        val general = admit(ward("架空の一般", "一般", "一般病棟入院基本料（急性期一般入院料６）"))
        request(general, first, "D005/5")
        prescribe(general, first, medicine)
        assertEquals(emptyMap(), day(general, first).excluded)
    }

    @Test
    fun `BR-519 入院料に含めた薬が、別に算定できる薬かもしれないときは知らせる`(): Unit = with(WardScene(this, includesPrices = true)) {
        val stay = admit(ward("架空の療養", "療養", "療養病棟入院基本料（療養病棟入院料２）"))
        evaluate(stay, "医療区分" to 1, "ADL 区分" to 1)
        prescribe(stay, first, clinic.medicine("101", "架空の降圧錠"))
        assertFalse(day(stay, first).messages.any { "入院料に含まれない薬" in it })
        // 抗悪性腫瘍剤の錠剤
        val anticancer = DemoPrices.medicines.first { (it["listCode"] as String).startsWith("42") && it["unit"] == "錠" }
        prescribe(stay, "2026-06-12", clinic.medicine(anticancer.getValue("code") as String, "架空の名前の薬"))
        assertTrue(day(stay, "2026-06-12").messages.any { "「${anticancer["name"]}」は、入院料に含まれない薬" in it })
    }

    @Test
    fun `BR-183 FR-106 食事と室料差額は、本物の入院料と一緒でも、別の費用として並ぶ`(): Unit = with(WardScene(this)) {
        standard("入院時食事療養（Ⅰ）", "食")
        val ward = ward("架空の一般", "一般", "一般病棟入院基本料（急性期一般入院料６）")
        val stay = admit(ward)
        val order = doctor.mutate("orderMeal", "header" to mapOf("hospitalizationId" to stay, "startDate" to first, "acceptsWarnings" to true, "doctorId" to doctor.staffId), "input" to clinic.mealInput(), select = "order { id }")["order"].recordId
        clerk.mutate("acceptOrders", "ids" to listOf(order), select = "order { id }")
        val day = day(stay, first)
        assertTrue(setOf("A100/2ヘ", "A100/注3イ").all { name(it) in day.fees }, "${day.fees}")
        assertTrue("食事（Ⅰ）" in day.fees, "${day.fees}")
        val total = calendar(stay, "2026-06", "totalPoints mealAmount")
        // 入院料のほかに、その区分の入院物価対応料が付く（O100 の 2）
        assertEquals(DemoScore.procedures.filter { it["name"] in setOf(name("A100/2ヘ"), name("A100/注3イ"), name("O100/2ヌ")) }.sumOf { it.getValue("points").toString().toInt() }, total["totalPoints"].asInt())
        assertEquals(0, total["mealAmount"].asInt() % 730)
    }

    private fun List<String>.limits() = filter { "回までです" in it || "取れない" in it || "取れません" in it }

    @Test
    fun `BR-506 1 日 1 回までの入院料と加算は、1 回なら知らせず、同じ日に 2 回算定したときだけ知らせる`(): Unit = with(WardScene(this)) {
        val stay = admit(ward("架空の一般", "一般", "一般病棟入院基本料（急性期一般入院料６）"))
        standard("地域加算（３級地）", null)
        val once = day(stay, first)
        assertTrue(setOf(name("A100/2ヘ"), name("A218/3")).all { it in once.fees }, "${once.fees}")
        assertEquals(emptyList(), once.messages.limits())
        val again = day(stay, first)
        assertEquals(once.fees to once.messages, again.fees to again.messages, "取り込み直しても同じ")
        assertEquals(emptyList(), day(stay, "2026-06-11").messages.limits(), "前の日の分は、次の日には数えない")

        val rows = calendar(stay, "2026-06", "rows { unit { id } items { name } }")["rows"].rows
        val regional = rows.first { row -> row["items"].rows.any { it.text("name") == name("A218/3") } }["unit"].recordId
        val calendar = calendar(stay, "2026-06", "calendar { id }")["calendar"].recordId
        val change = mapOf("calculationUnitId" to regional, "count" to 2)
        clerk.mutate("editCalendarDay", "calendarId" to calendar, "date" to first, "changes" to listOf(change), select = "date")
        val twice = calendar(stay, "2026-06", "problems { message serviceDate }")["problems"].rows.filter { it.text("serviceDate") == first }.map { it.text("message")!! }.limits()
        assertTrue(twice.any { "A218" in it && it.contains("1 日 1 回までです。今回の分で超えます") }, "$twice")
    }

    @Test
    fun `BR-506 週と月の上限と、同じ月に取れない組は、この日の分を前の分に数えない`(): Unit = with(WardScene(this)) {
        val stay = admit(ward("架空の一般", "一般", "一般病棟入院基本料（急性期一般入院料６）"))
        val (later, last) = "2026-06-12" to "2026-06-13"
        request(stay, first, "D287/1ロ", "D005/9", "A242")
        request(stay, later, "D287/1ロ")
        request(stay, last, "D007/17/グリコアルブミン")
        for (times in 1..2) {
            assertEquals(emptyList(), day(stay, first).messages.limits(), "$times 回目の取り込み")
            val over = day(stay, later).messages.limits()
            assertTrue(over.single().let { "D287" in it && "月 1 回までです。この期間に、前に 1 回算定しています" in it }, "$over")
            val pair = day(stay, last).messages.limits()
            assertTrue(pair.single().let { "グリコアルブミン" in it && "6 月 10 日に算定しています" in it }, "$pair")
        }
    }

    @Test
    fun `BR-501 第2部 通則11 賃上げの取組を届け出ていなければ、入院料の種類ごとの減算を引く`() {
        for (raisesWages in listOf(true, false)) with(WardScene(this, raisesWages = raisesWages)) {
            val stay = admit(ward("架空の一般", "一般", "一般病棟入院基本料（急性期一般入院料６）"))
            val fees = day(stay, first).fees
            assertTrue(name("A100/2ヘ") in fees, "$fees")
            assertEquals(!raisesWages, name("A/第2部通則11ロ") in fees, "$fees")
            assertFalse(name("A/第2部通則11イ") in fees, "$fees")
        }
    }
}
