package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.procedure
import com.sunlightjetrans.kurasecon.medi.TestApp
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientSex
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

const val HINT_STATISTIC = "procedureCode itemName kind shown resolved notDone notApplicable alreadyWritten proceeded confirmedPoints needsReview setting { id isEnabled extraKeywords responsibleRole validFrom }"
const val HINT_SETTING = "id procedureCode kind isEnabled extraKeywords responsibleRole reason changedBy validFrom validTo"

fun hintSetting(vararg more: Pair<String, Any?>) = mapOf<String, Any?>("procedureCode" to "22", "kind" to "記録の不足", "isEnabled" to true, "reason" to "架空の理由") + more

/** UC-095：手がかりの効き目を見て調整する */
class Uc095HintSettingsTest : KuraseconTest() {
    private val june = arrayOf<Pair<String, Any?>>("from" to "2026-06-01", "to" to "2026-06-30")

    private fun User.statistics(vararg more: Pair<String, Any?>) = query("calculationHintStatistics", *june, *more, select = HINT_STATISTIC).rows.toList()
    private fun User.trial(vararg more: Pair<String, Any?>) = query("tryHintSetting", "input" to hintSetting(*more), select = "shownBefore shownAfter").let { it.text("shownBefore") to it.text("shownAfter") }
    private fun User.set(vararg more: Pair<String, Any?>) = mutate("saveHintSetting", "input" to hintSetting(*more), select = HINT_SETTING)
    private fun User.settings() = query("hintSettings", select = "setting { $HINT_SETTING } itemName changedByName isAbolished").rows.toList()
    private fun User.excerpts(vararg more: Pair<String, Any?>) = query("hintExcerpts", *(mapOf<String, Any?>("procedureCode" to "22", "kind" to "記録の不足") + june + more).toList().toTypedArray(), select = "serviceDate text").rows.map { it.text("text")!! }
    private fun JsonNode.counts() = listOf("shown", "resolved", "notDone", "notApplicable", "alreadyWritten", "proceeded").map { text(it)!!.toInt() }

    private fun HintScene.confirm(session: Long) = clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to accounting(session)["accounting"].recordId, select = "difference")

    @Test
    fun `UC-095 手順 2 項目と種類ごとに、示した件数、解消した件数、答えごとの件数を示す`(): Unit = with(HintScene(this)) {
        for (answer in listOf("行っていない", "当てはまらない", "書いてある", "書いてある", "このまま進める")) answer(hints(tumorVisit()).single(), answer)
        val resolved = tumorVisit()
        hints(resolved)
        write(resolved, "治療計画を書いた。")
        hints(resolved)
        hints(tumorVisit())
        val other = visit(clinic.patient())
        request(other, mapOf("procedureCode" to "25"))
        hints(other)
        val (first, second) = clerk.statistics()
        assertEquals(listOf("22", "架空の腫瘍の管理料", "記録の不足", "false"), listOf("procedureCode", "itemName", "kind", "needsReview").map { first.text(it) })
        assertEquals(listOf(7, 1, 1, 1, 2, 1), first.counts())
        assertEquals(listOf("25", "請求できないおそれ"), listOf("procedureCode", "kind").map { second.text(it) })
        assertEquals(listOf(1, 0, 0, 0, 0, 0), second.counts())
        assertEquals(emptyList(), clerk.query("calculationHintStatistics", "from" to "2026-05-01", "to" to "2026-06-14", select = HINT_STATISTIC).rows.toList(), "期間の外は数えない")
        assertContains(clerk.refusedQuery("calculationHintStatistics", "from" to "2026-06-02", "to" to "2026-06-01", select = HINT_STATISTIC).reasons.single(), "期間")
    }

    @Test
    fun `BR-427 20 件以上で、解消が 2 割に満たないか、「書いてある」が 1 割を超えるものに印を付ける`() {
        assertFalse(HintStatistics.needsReview(shown = 19, resolved = 0, alreadyWritten = 19))
        assertTrue(HintStatistics.needsReview(shown = 20, resolved = 3, alreadyWritten = 0))
        assertFalse(HintStatistics.needsReview(shown = 20, resolved = 4, alreadyWritten = 2))
        assertTrue(HintStatistics.needsReview(shown = 20, resolved = 4, alreadyWritten = 3))
    }

    @Test
    fun `BR-429 点数は、解消した後に確定した会計に、その項目が入った分だけを数える`(): Unit = with(HintScene(this)) {
        fun points() = clerk.statistics().single().text("confirmedPoints")
        // 解消しないまま確定した分は数えない
        val left = tumorVisit()
        hints(left)
        finish(left)
        confirm(left)
        assertEquals("0", points())
        val session = tumorVisit()
        hints(session)
        write(session, "治療計画を書いた。")
        hints(session)
        finish(session, "治療計画を書いた。")
        assertEquals("0", points(), "確定するまでは数えない")
        at("2026-06-15T18:00")
        confirm(session)
        assertEquals("300", points(), "管理料の分だけを数え、検査の点数は入れない")
    }

    @Test
    fun `BR-429 入院は、月をロックした後に、手がかりの日の分を数える`(): Unit = with(InpatientHintScene(this)) {
        val stay = imported("6")
        write(stay, "看護", "処置の結果は良好")
        fun row() = clerk.statistics("isInpatient" to true).single { it.text("procedureCode") == "6" }
        assertEquals(listOf("1", "1", "0"), listOf("shown", "resolved", "confirmedPoints").map { row().text(it) })
        val unit = base.calendar(stay)["rows"].rows.first { row -> row["items"].rows.any { it.text("name") == "架空の処置" } }["unit"].text("points")
        clerk.mutate("lockCostCalendar", "id" to base.calendarId(stay), select = "id")
        assertEquals(unit, row().text("confirmedPoints"))
    }

    @Test
    fun `BR-428 診療科と入外で絞れるが、医師の名前は返さない`(): Unit = with(InpatientHintScene(this)) {
        imported("6")
        fun shown(vararg more: Pair<String, Any?>) = clerk.statistics(*more).sumOf { it.text("shown")!!.toInt() }
        assertEquals(listOf(1, 1, 0), listOf(shown(), shown("isInpatient" to true), shown("isInpatient" to false)))
        assertEquals(1, shown("departmentId" to clinic.department()))
        assertEquals(0, shown("departmentId" to clinic.department("架空の外科")))
        val fields = clerk.query("__type", "name" to "HintStatistic", select = "fields { name }")["fields"].rows.map { it.text("name")!! }
        assertTrue(fields.none { "doctor" in it.lowercase() || "staff" in it.lowercase() })
    }

    @Test
    fun `BR-428 外来は、担当医の診療科で絞る`(): Unit = with(HintScene(this)) {
        val surgery = clinic.department("架空の外科")
        val surgeon = clinic.doctor(input = mapOf("departmentId" to surgery))
        val patient = clinic.patient()
        val session = clinic.session(patient, surgeon, "2026-06-15T10:00:00+09:00", "内科")
        surgeon.mutate("openOutpatientRecord", "sessionId" to session, select = "session { id }")
        surgeon.mutate("requestAccounting", "header" to mapOf("sessionId" to session, "doctorId" to surgeon.staffId), "input" to mapOf("items" to listOf(mapOf("procedureCode" to "25"))), select = "order { id }")
        hints(session, surgeon)
        hints(tumorVisit())
        assertEquals(listOf<String?>("25"), clerk.statistics("departmentId" to surgery).map { it.text("procedureCode") })
        assertEquals(2, clerk.statistics("isInpatient" to false).size)
    }

    @Test
    fun `UC-095 手順 4 「書いてある」と答えた記録の、近い文を示し、患者の名前は出さない`(): Unit = with(HintScene(this)) {
        val session = tumorVisit(clinic.patient("架空 花子"))
        write(session, "腫瘍マーカーを調べた。架空　花子さん（P1）に治療の方針を説明した。\n次は来月。")
        val hint = hints(session).single()
        assertEquals(emptyList(), clerk.excerpts())
        answer(hint, "書いてある")
        val text = clerk.excerpts().single()
        assertContains(text, "治療の方針を説明した")
        assertContains(text, "（患者）さん")
        for (name in listOf("架空", "花子")) assertFalse(name in text, "名前を出さない")
        // ほかの答えのものは出さない
        val other = tumorVisit()
        write(other, "治療を続けない。")
        answer(hints(other).single(), "当てはまらない")
        assertEquals(1, clerk.excerpts().size)
        assertEquals(emptyList(), clerk.excerpts("kind" to "算定漏れのおそれ"))
    }

    @Test
    fun `UC-095 手順 4 名前は、読み、空白のない書き方、敬称の付いた 1 文字の姓も隠す`() {
        fun hide(name: String, kana: String, text: String) = NameMask(Patient(medicalInstitutionId = 1, patientNumber = "P1", name = name, kana = kana, sex = PatientSex.女, isTest = false)).hide(text)
        assertEquals("（患者）様は安定。", hide("架空太郎", "カクウ タロウ", "架空太郎様は安定。"))
        assertEquals("（患者）さん", hide("架空 太郎", "カクウ タロウ", "かくうたろうさん"))
        assertEquals("（患者）さんと森の話をした。（患者）", hide("森 太郎", "モリ タロウ", "森さんと森の話をした。森太郎"))
    }

    @Test
    fun `UC-095 手順 5～7 BR-430 足した語句は、国のルールの語句と一緒に、翌日の診察から使う`(): Unit = with(HintScene(this)) {
        val written = tumorVisit()
        write(written, "今後の予定を説明した。")
        val keywords = "extraKeywords" to " 今後の予定 \n\n今後の予定"
        hints(written)
        hints(tumorVisit())
        assertEquals<Pair<String?, String?>>("2" to "1", clerk.trial(keywords))
        assertEquals(emptyList(), clerk.settings(), "試しても保存しない")
        val setting = clerk.set(keywords)
        assertEquals(listOf("今後の予定", "2026-06-16", null, "true"), listOf("extraKeywords", "validFrom", "validTo", "isEnabled").map { setting.text(it) })
        assertEquals(1, hints(written).open().size, "今日の診察は、前の設定のまま")
        at("2026-06-16T09:00")
        fun openOn(content: String): Int {
            val session = tumorVisit(at = "2026-06-16T10:00:00+09:00")
            write(session, content)
            val count = hints(session).open().size
            finish(session, content)
            assertEquals(count, accounting(session).messages("黄").count { "見つかりません" in it }, "会計とも食い違わない（NFR-051）")
            return count
        }
        assertEquals(listOf(0, 0, 1), listOf("今後の予定を説明した。", "治療計画を説明した。", "説明した。").map(::openOn))
        assertEquals(setting.text("id"), clerk.statistics().single { it.text("procedureCode") == "22" }["setting"].text("id"))
    }

    @Test
    fun `UC-095 A1 止めると翌日から出さず、会計は登録のないルールと同じに戻る。戻すと、また出る`(): Unit = with(HintScene(this)) {
        hints(tumorVisit())
        assertEquals<Pair<String?, String?>>("1" to "0", clerk.trial("isEnabled" to false))
        clerk.set("isEnabled" to false)
        at("2026-06-16T09:00")
        val session = tumorVisit(at = "2026-06-16T10:00:00+09:00")
        assertEquals(emptyList(), hints(session).toList())
        finish(session)
        val view = accounting(session)
        assertContains(view.names(), "架空の腫瘍の管理料")
        assertEquals(emptyList(), view.messages("黄").filter { "見つかりません" in it })
        assertContains(view.messages("青"), "「架空の腫瘍の管理料」：診療録への記載を確かめてください")
        val stopped = clerk.settings().single()
        assertEquals(listOf("架空の腫瘍の管理料", "false"), listOf("itemName", "isAbolished").map { stopped.text(it) })
        assertTrue(!stopped.text("changedByName").isNullOrBlank())
        clerk.set("reason" to "架空の理由で戻す")
        assertEquals(emptyList(), clerk.settings(), "国のルールのままに戻したものは、調整の一覧に出さない")
        at("2026-06-17T09:00")
        assertEquals(1, hints(tumorVisit(at = "2026-06-17T10:00:00+09:00")).open().size)
    }

    @Test
    fun `UC-095 請求できないおそれを止めても、会計の問題の報告には残る`(): Unit = with(HintScene(this)) {
        clerk.set("procedureCode" to "25", "kind" to "請求できないおそれ", "isEnabled" to false)
        at("2026-06-16T09:00")
        val session = visit(clinic.patient(), "2026-06-16T10:00:00+09:00")
        request(session, mapOf("procedureCode" to "25"))
        assertEquals(emptyList(), hints(session).toList())
        finish(session)
        assertTrue(accounting(session).messages("黄").any { "架空の貧血の検査" in it && "病名の条件" in it })
    }

    @Test
    fun `UC-095 算定漏れのおそれにも、行ったことを示す語句を足せる`(): Unit = with(HintScene(this)) {
        clinic.room(clinic.ward())
        clerk.set("procedureCode" to "24", "kind" to "算定漏れのおそれ", "extraKeywords" to "生活の手引き")
        at("2026-06-16T09:00")
        val patient = clinic.patient()
        disease(patient, "12")
        val session = visit(patient, "2026-06-16T10:00:00+09:00")
        write(session, "生活の手引きを渡した。")
        assertEquals(listOf<String?>("算定漏れのおそれ"), hints(session).open().map { it.of("kind") })
    }

    @Test
    fun `UC-095 手順 5 知らせる職種を変えると、翌日の分から、その職種の一覧に出る`(): Unit = with(InpatientHintScene(this)) {
        clerk.set("procedureCode" to "6", "responsibleRole" to "療法士")
        val stay = imported("6")
        assertEquals("看護師", hint(stay).text("responsibleRole"), "15 日の分は変わらない")
        at("2026-06-16T10:00")
        val other = base.admit(clinic.patient(), "2026-06-16", room = clinic.room(base.ward, "201"))
        base.treat(other, "6", on = "2026-06-16")
        at("2026-06-17T09:00")
        base.import(other, "2026-06-16", "2026-06-16")
        assertEquals("療法士", hint(other).text("responsibleRole"))
    }

    @Test
    fun `UC-095 手順 7 変えるときは前の 1 件を今日で終え、同じ日のうちは書き直す`(): Unit = with(HintScene(this)) {
        val first = clerk.set("extraKeywords" to "今後の予定")
        val corrected = clerk.set("extraKeywords" to "今後の方針")
        assertEquals(first.text("id"), corrected.text("id"))
        at("2026-06-20T09:00")
        val next = clerk.set("isEnabled" to false)
        assertTrue(first.text("id") != next.text("id"))
        assertEquals(listOf("2026-06-21", null), listOf("validFrom", "validTo").map { next.text(it) })
        assertEquals(listOf(next.text("id")), clerk.settings().map { it["setting"].text("id") })
        // 今日の診察には、まだ前の調整を使う
        val session = tumorVisit(at = "2026-06-20T10:00:00+09:00")
        assertEquals(1, hints(session).open().size)
        write(session, "今後の方針を説明した。")
        assertEquals(0, hints(session).open().size)
    }

    @Test
    fun `UC-095 A2 新しい版で廃止されたコードの調整を示す`(): Unit = with(HintScene(this)) {
        clerk.set("isEnabled" to false)
        clerk.set("procedureCode" to "1", "kind" to "請求できないおそれ", "isEnabled" to false)
        assertEquals(listOf<String?>("false", "false"), clerk.settings().map { it.text("isAbolished") })
        val abolished = ((2..8) + (21..27)).map { "$it" } + OrderCostMasters.procedures.map { it["code"].toString() }
        val revision = Masters.register(clerk, "2026-07-01", "procedures" to listOf(procedure("1", "架空の初診料", 100, "110")), "abolishedCodes" to abolished)
        assertEquals(listOf<String?>("false", "false"), clerk.settings().map { it.text("isAbolished") }, "確定するまでは変わらない")
        Masters.confirm(clerk, revision, "1", 100)
        assertEquals(mapOf<String?, String?>("1" to "false", "22" to "true"), clerk.settings().associate { it["setting"].text("procedureCode") to it.text("isAbolished") })
        // 終わりにする
        clerk.set()
        assertEquals(listOf<String?>("1"), clerk.settings().map { it["setting"].text("procedureCode") })
    }

    @Test
    fun `UC-095 A3 使い始める日を消しても、集計は残る`(): Unit = with(HintScene(this)) {
        hints(tumorVisit())
        startHints(null)
        assertEquals("1", clerk.statistics().single().text("shown"))
    }

    @Test
    fun `UC-095 自院の手がかりは、調整では止まらない`() = with(InstitutionHintScene(this)) {
        activate(save().ruleId())
        clerk.set("procedureCode" to "1", "kind" to "請求できないおそれ", "isEnabled" to false)
        at("2026-07-07T09:00")
        val session = scene.visit(scene.clinic.patient(), "2026-07-07T10:00:00+09:00")
        assertEquals(1, told(session).size)
        assertEquals<Pair<String?, String?>>("1" to "1", clerk.trial("procedureCode" to "1", "kind" to "請求できないおそれ", "isEnabled" to false))
    }

    @Test
    fun `UC-095 調整の誤りを断り、マスター編集の権限がなければ変えられない`(): Unit = with(HintScene(this)) {
        fun reasons(vararg more: Pair<String, Any?>) = clerk.refused("saveHintSetting", "input" to hintSetting(*more), select = HINT_SETTING).reasons.toString()
        assertContains(reasons("isEnabled" to false, "procedureCode" to "999"), "マスターにない")
        assertContains(reasons("isEnabled" to false, "reason" to " "), "理由")
        assertContains(reasons("extraKeywords" to "あ".repeat(1001)), "1000 文字")
        assertContains(reasons("procedureCode" to "25", "kind" to "請求できないおそれ", "extraKeywords" to "架空"), "語句を足せません")
        assertContains(reasons("procedureCode" to "24", "extraKeywords" to "架空"), "語句を足せません")
        assertContains(reasons(), "調整がありません")
        assertEquals("FORBIDDEN", clinic.staff().refused("saveHintSetting", "input" to hintSetting("isEnabled" to false), select = HINT_SETTING).code)
    }

    @Test
    fun `UC-095 手順 6 試しても、何も変わらない`(): Unit = with(HintScene(this)) {
        hints(tumorVisit())
        clerk.settings()
        val before = TestApp.contents(clinic.id)
        clerk.trial("extraKeywords" to "腫瘍")
        assertEquals(emptySet(), TestApp.contents(clinic.id).filter { (table, content) -> before[table] != content }.keys - "operation_log")
    }

    @Test
    fun `NFR-011 UC-095 ほかの医療機関の集計、記録、調整は見えず、調整も効かない`(): Unit = with(HintScene(this)) {
        val session = tumorVisit()
        write(session, "治療の方針を説明した。")
        answer(hints(session).single(), "書いてある")
        clerk.set("isEnabled" to false)
        val stranger = clinic("別の架空病院").admin
        assertEquals(emptyList(), stranger.statistics())
        assertEquals(emptyList(), stranger.excerpts())
        assertEquals(emptyList(), stranger.settings())
        assertEquals<Pair<String?, String?>>("0" to "0", stranger.trial("isEnabled" to false))
        assertEquals("NOT_FOUND", stranger.refusedQuery("calculationHintStatistics", *june, "departmentId" to clinic.department(), select = HINT_STATISTIC).code)
        stranger.set("extraKeywords" to "架空")
        assertEquals("false", clerk.settings().single()["setting"].text("isEnabled"))
    }
}
