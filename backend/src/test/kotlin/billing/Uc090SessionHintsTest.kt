package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.TestApp
import com.sunlightjetrans.kurasecon.medi.billing.OutpatientScene.Companion.rule
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

/** 確認の例は、算定ナビの文書の UC-090 の表。点数、ルール、項目の名前は、すべて架空のもの */
class Uc090SessionHintsTest : KuraseconTest() {
    private val missingPlan = "${PLAN}が、診療録に見つかりません"
    private val missingDisease = "この検査に対応する傷病名が登録されていません。診断したものがあれば登録してください"

    @Test
    fun `UC-090 例 1 BR-402 治療計画の要点が診療録になければ、足りないものと根拠を黄で示す`(): Unit = with(HintScene(this)) {
        val session = tumorVisit()
        write(session, "腫瘍マーカーを調べた。")
        val hint = hints(session).single()
        assertEquals(listOf("記録の不足", "黄（請求に問題のおそれ）", missingPlan, "架空の通知 第3", "表示中", "医師"), listOf("kind", "severity", "message", "source", "status", "responsibleRole").map { hint.of(it) })
        assertEquals("架空の腫瘍の管理料" to "true", hint.text("itemName") to hint.text("canAnswer"))
    }

    @Test
    fun `UC-090 例 2 A6 結果と治療計画を書くと解消し、消すとまた表示中に戻る`(): Unit = with(HintScene(this)) {
        val session = tumorVisit()
        write(session, "腫瘍マーカーを調べた。")
        val first = hints(session).single()
        write(session, "結果は安定。治療計画：経過を見る。")
        assertEquals(listOf(first.of("id") to "解消"), hints(session).map { it.of("id") to it.of("status") })
        write(session, "書き直した。")
        assertEquals(listOf(first.of("id") to "表示中"), hints(session).map { it.of("id") to it.of("status") })
    }

    @Test
    fun `UC-090 例 3 悪性腫瘍が疑いだけなら、何も示さない`(): Unit = with(HintScene(this)) {
        val patient = clinic.patient()
        doctor.mutate("registerPatientDisease", "patientId" to patient, "input" to mapOf("diseaseCode" to "11", "isMain" to false, "isSuspected" to true, "scope" to "外来", "startDate" to "2026-04-01"), select = "disease { id }")
        val session = visit(patient)
        request(session, mapOf("procedureCode" to "21"))
        write(session, "腫瘍マーカーを調べた。")
        assertEquals(emptyList(), hints(session))
    }

    @Test
    fun `UC-090 例 4 月 1 回までの検査を同じ月にもう一度出すと知らせ、オーダーは止めない`(): Unit = with(HintScene(this)) {
        val patient = clinic.patient()
        val first = visit(patient, "2026-06-01T10:00:00+09:00")
        request(first, mapOf("procedureCode" to "23"))
        finish(first)
        clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to accounting(first)["accounting"].recordId, select = "difference")
        val session = visit(patient)
        request(session, mapOf("procedureCode" to "23"))
        val hint = hints(session).single()
        assertEquals("請求できないおそれ" to "月 1 回までです。今月は算定済みです", hint.of("kind") to hint.of("message"))
        finish(session)
        assertContains(accounting(session).names(), "架空の月 1 回の検査")
    }

    @Test
    fun `UC-090 例 5 療養計画書の記載があるのに管理料が入っていなければ、青で示す`(): Unit = with(HintScene(this)) {
        clinic.room(clinic.ward())
        val patient = clinic.patient()
        disease(patient, "12")
        val session = visit(patient)
        write(session, "療養計画書を渡して説明した。")
        val hint = hints(session).single()
        assertEquals(listOf("算定漏れのおそれ", "青（要確認）", "療養計画書の記載がありますが、架空の生活習慣病の管理料が入っていません"), listOf("kind", "severity", "message").map { hint.of(it) })
        finish(session, "療養計画書を渡して説明した。")
        assertContains(accounting(session).messages("青"), "算定漏れのおそれ：${hint.of("message")}")
    }

    @Test
    fun `UC-090 例 6 BR-403 療養計画書の記載がなければ、計画書を勧めない`(): Unit = with(HintScene(this)) {
        val patient = clinic.patient()
        disease(patient, "12")
        val session = visit(patient)
        write(session, "血圧は安定している。")
        assertEquals(emptyList(), hints(session))
    }

    @Test
    fun `BR-404 試算に入っていない項目について、傷病名を付ければ算定できるとは示さない`(): Unit = with(HintScene(this)) {
        val session = visit(clinic.patient())
        write(session, "療養計画書を渡して説明した。")
        assertEquals(emptyList(), hints(session))
    }

    @Test
    fun `UC-090 例 7 BR-404 BR-405 対応する傷病名がなければ、病名の候補も点数も出さずに知らせる`(): Unit = with(HintScene(this)) {
        val patient = clinic.patient()
        val session = visit(patient)
        request(session, mapOf("procedureCode" to "25"))
        val hint = hints(session).single()
        assertEquals("請求できないおそれ" to missingDisease, hint.of("kind") to hint.of("message"))
        assertFalse(hint.toString().contains("架空の貧血\""), "病名を示さない")
        disease(patient, "13")
        assertEquals(listOf<String?>("解消"), hints(session).map { it.of("status") })
    }

    @Test
    fun `UC-090 例 8 BR-431 「行っていない」と答えた項目は、会計で自動では算定せず、答えを示す`(): Unit = with(HintScene(this)) {
        val session = tumorVisit()
        write(session, "腫瘍マーカーを調べた。")
        val answered = answer(hints(session).single(), "行っていない")
        assertEquals(listOf("見送り", "行っていない"), listOf("status", "answer").map { answered.of(it) })
        assertEquals(listOf<String?>("見送り"), hints(session).map { it.of("status") }, "二度と示さない")
        finish(session, "腫瘍マーカーを調べた。")
        val view = clerk.query("sessionAccounting", "sessionId" to session, select = "units { items { name } } problems { message hintKey }")
        assertFalse("架空の腫瘍の管理料" in view["units"].rows.flatMap { it["items"].rows }.map { it.text("name") })
        val problem = view["problems"].rows.single { it.text("hintKey") == answered.of("hintKey") }
        assertContains(problem.text("message")!!, "『行っていない』")
    }

    @Test
    fun `BR-431 会計で手で足したときも、「行っていない」と答えたことを黄で示す`(): Unit = with(HintScene(this)) {
        val session = tumorVisit()
        answer(hints(session).single(), "行っていない")
        finish(session)
        val view = act("addCalculationUnit", "sessionAccountingId" to accounting(session)["accounting"].recordId, "input" to mapOf("items" to listOf(mapOf("procedureCode" to "22"))))
        assertContains(view.messages("黄"), "「架空の腫瘍の管理料」：医師が『行っていない』と答えました（BR-431）")
    }

    @Test
    fun `BR-431 会計ができた後で「行っていない」と答えると、入っている項目は消さず、黄で示す`(): Unit = with(HintScene(this)) {
        val session = tumorVisit()
        val hint = hints(session).single()
        finish(session)
        answer(hint, "行っていない")
        drainQueue()
        val view = accounting(session)
        assertContains(view.names(), "架空の腫瘍の管理料")
        assertContains(view.messages("黄"), "「架空の腫瘍の管理料」：医師が『行っていない』と答えました（BR-431）")
    }

    @Test
    fun `BR-432 必要な記載を登録したルールでは、見つからないときだけ会計に示し、登録のないルールでは今までどおり示す`(): Unit =
        with(HintScene(this) { listOf(rule(it, "6", "算定回数", "unit" to "日", "maxCount" to 9, "needsRecord" to true)) }) {
            val note = "診療録への記載を確かめてください"
            val session = tumorVisit()
            request(session, mapOf("procedureCode" to "6"))
            finish(session, "治療計画を書いた。")
            val written = accounting(session)
            assertEquals(listOf("「架空の処置」：$note"), written.messages("青").filter { note in it })
            assertEquals(emptyList(), written.messages("黄").filter { "見つかりません" in it })
            doctor.mutate("openOutpatientRecord", "sessionId" to session, select = "session { id }")
            write(session, "書き直した。")
            drainQueue()
            assertContains(accounting(session).messages("黄"), "「架空の腫瘍の管理料」：$missingPlan")
        }

    @Test
    fun `BR-433 許可病床数には、診療日に有効な病棟の病床数の合計を使う`(): Unit = with(HintScene(this)) {
        val ward = clinic.ward()
        clinic.room(ward, "100", "bedCount" to 99)
        clinic.room(ward, "101", "bedCount" to 99)
        clinic.room(ward, "104", "bedCount" to 1)
        clinic.room(ward, "102", "bedCount" to 50, "validTo" to "2026-06-14")
        val patient = clinic.patient()
        disease(patient, "12")
        val session = visit(patient)
        write(session, "療養計画書を渡した。")
        assertEquals(1, hints(session).open().size)
        clinic.room(ward, "103", "bedCount" to 1)
        assertEquals(0, hints(session).open().size, "200 床では対象にならない")
    }

    @Test
    fun `UC-090 A1 BR-408 見送りの答えは 4 つで、答えた人と一緒に残り、答え直せない`(): Unit = with(HintScene(this)) {
        for (answer in listOf("行っていない", "当てはまらない", "書いてある", "このまま進める")) {
            val session = tumorVisit()
            val answered = answer(hints(session).single(), answer)
            assertEquals(listOf(answer, "見送り"), listOf("answer", "status").map { answered.of(it) })
            assertTrue(answered.text("answeredByName")!!.isNotEmpty())
            assertEquals("false", answered.text("canAnswer"))
            assertEquals("CONFLICT", doctor.refused("answerCalculationHint", "id" to answered["hint"].recordId, "answer" to answer, select = HINT).code)
            assertEquals(emptyList(), hints(session).open())
        }
    }

    @Test
    fun `UC-090 A5 医師でない職員には同じ手がかりを示すが、見送りは選ばせない`(): Unit = with(HintScene(this)) {
        val session = tumorVisit()
        val staff = clinic.staff(occupation = "医師事務作業補助者")
        val hint = hints(session, staff).single()
        assertEquals(missingPlan to "false", hint.of("message") to hint.text("canAnswer"))
        assertEquals("FORBIDDEN", staff.refused("answerCalculationHint", "id" to hint["hint"].recordId, "answer" to "書いてある", select = HINT).code)
    }

    @Test
    fun `UC-090 A2 BR-406 手がかりが残っていても診察を終えられ、残りは会計の問題と同じ文字列でつながる`(): Unit = with(HintScene(this)) {
        val session = tumorVisit()
        val hint = hints(session).single()
        finish(session)
        val problems = clerk.query("sessionAccounting", "sessionId" to session, select = "problems { message hintKey }")["problems"].rows
        assertEquals("「架空の腫瘍の管理料」：$missingPlan", problems.single { it.text("hintKey") == hint.of("hintKey") }.text("message"))
        assertEquals(listOf(hint.of("id")), clerk.query("calculationHints", "sessionId" to session, select = HINT).rows.map { it.of("id") })
    }

    @Test
    fun `BR-407 赤、黄、青の順に、同じ色では先に入力した診療から並べ、解消したものは後ろに置く`(): Unit = with(HintScene(this)) {
        val patient = clinic.patient()
        disease(patient, "12")
        val session = tumorVisit(patient)
        request(session, mapOf("procedureCode" to "25"))
        write(session, "療養計画書を渡した。")
        assertEquals(listOf(missingDisease, missingPlan, "療養計画書の記載がありますが、架空の生活習慣病の管理料が入っていません").sorted(), hints(session).messages().sorted())
        assertEquals(listOf("黄", "黄", "青"), hints(session).map { it.of("severity")!!.take(1) })
        write(session, "療養計画書と治療計画を渡した。")
        assertEquals(listOf("表示中", "表示中", "解消"), hints(session).map { it.of("status") })
    }

    @Test
    fun `BR-409 何度試算しても、同じ手がかりは増えない`(): Unit = with(HintScene(this)) {
        val session = tumorVisit()
        val ids = List(3) { hints(session).map { it.of("id") } }
        assertEquals(1, ids.distinct().size)
    }

    @Test
    fun `BR-411 承認を待っている診療録とオーダー、まだ実施していない注射と照射は、済んだものとして試算する`(): Unit = with(HintScene(this)) {
        val session = visit(clinic.patient())
        val staff = clinic.staff(occupation = "医師事務作業補助者")
        request(session, mapOf("procedureCode" to "25"), user = staff)
        inject(session, "09:00")
        doctor.mutate("orderImaging", "header" to mapOf("sessionId" to session), "input" to clinic.imagingInput(), select = "order { id }")
        doctor.mutate("closeOutpatientRecord", "sessionId" to session)
        staff.mutate("openOutpatientRecord", "sessionId" to session, select = "session { id }")
        write(session, "代行入力の記録。", staff)
        assertEquals(setOf(missingDisease, "注射の理由が、診療録に見つかりません", "撮影の目的が、診療録に見つかりません"), hints(session).messages().toSet())
        write(session, "注射の理由と、撮影の目的を書いた。", staff)
        assertEquals(listOf(missingDisease), hints(session).messages())
        assertEquals("未承認", doctor.query("outpatientRecord", "sessionId" to session, select = "record { status }")["record"].text("status"), "承認の状態は変わらない")
    }

    @Test
    fun `BR-412 労災の組合せの項目には、手がかりを出さない`(): Unit = with(HintScene(this)) {
        val patient = clinic.patient()
        clinic.admin.mutate(
            "registerAccidentInsurance", "patientId" to patient,
            "input" to mapOf(
                "kind" to "短期給付", "accidentType" to "業務災害", "injuredOn" to "2026-06-10", "laborInsuranceNumber" to "13199999999999", "businessName" to "架空工業", "businessAddress" to "東京都架空区2-2",
                "laborOffice" to "架空労働基準監督署",
            ),
            select = "id",
        )
        val session = visit(patient)
        request(session, mapOf("procedureCode" to "25"), more = mapOf("insuranceCombinationId" to clinic.combination(patient, "労災")))
        assertEquals(emptyList(), hints(session).messages())
        request(session, mapOf("procedureCode" to "25"))
        assertEquals(listOf(missingDisease), hints(session).messages(), "健康保険の分には出す")
    }

    @Test
    fun `NFR-051 診察を終えたときの手がかりと、直後に開いた会計の問題の報告は、同じ項目について食い違わない`(): Unit = with(HintScene(this)) {
        val patient = clinic.patient()
        disease(patient, "12")
        val session = tumorVisit(patient)
        for (code in listOf("23", "23", "25", "6")) request(session, mapOf("procedureCode" to code))
        val content = "療養計画書を渡した。"
        write(session, content)
        val shown = hints(session).open().map { it.of("hintKey") to it.of("severity") }.toSet()
        assertEquals(4, shown.size)
        finish(session, content)
        assertEquals(shown, clerk.query("sessionAccounting", "sessionId" to session, select = "problems { severity hintKey }")["problems"].rows.filter { it.text("hintKey") != null }.map { it.text("hintKey") to it.text("severity") }.toSet())
        assertEquals(shown, hints(session).open().map { it.of("hintKey") to it.of("severity") }.toSet(), "会計ができた後に調べても同じ")
    }

    @Test
    fun `NFR-052 試算は、手がかりと操作の記録のほかには何も書き込まない`(): Unit = with(HintScene(this)) {
        val session = tumorVisit()
        inject(session, "09:00")
        doctor.mutate("orderImaging", "header" to mapOf("sessionId" to session), "input" to clinic.imagingInput(), select = "order { id }")
        doctor.query("calculationHints", "sessionId" to session, select = HINT) // ログインの記録を済ませる
        val before = TestApp.contents(clinic.id)
        assertTrue(hints(session).isNotEmpty())
        val after = TestApp.contents(clinic.id)
        assertEquals(setOf("calculation_hint", "operation_log"), after.filter { (table, content) -> before[table] != content }.keys)
        finish(session)
        val accounted = TestApp.contents(clinic.id)
        hints(session)
        assertEquals(emptySet(), TestApp.contents(clinic.id).filter { (table, content) -> accounted[table] != content }.keys - setOf("calculation_hint", "operation_log"), "会計ができた後も同じ")
    }

    @Test
    fun `NFR-053 UC-090 A4 試算に失敗しても、保存した診療録は残り、前の手がかりと一緒に、調べられないことを返す`(): Unit = with(HintScene(this)) {
        val session = tumorVisit()
        val shown = hints(session).map { it.of("id") }
        for (key in listOf("accounting:$session", "hint:$session")) TestApp.whileSerialized(clinic.id, key) {
            write(session, "治療計画を書いた。$key")
            val answer = refresh(session)
            assertEquals(listOf("true", "false"), listOf("isEnabled", "isAvailable").map { answer.text(it) })
            assertEquals(shown, answer["hints"].rows.map { it.of("id") })
            assertContains(doctor.query("outpatientRecord", "sessionId" to session, select = "record { content }")["record"].text("content")!!, key)
        }
        assertEquals(emptyList(), hints(session).open())
    }

    @Test
    fun `NFR-056 使い始める日が空か、診療日より後なら、何も計算せず、会計も今までと同じである`(): Unit = with(HintScene(this, startedOn = null)) {
        fun problemsOf(session: Long) = clerk.query("sessionAccounting", "sessionId" to session, select = "totalPoints problems { severity message hintKey }")
        val results = listOf(null, "2026-06-16").map { start ->
            startHints(start)
            val session = tumorVisit()
            val answer = refresh(session)
            assertEquals(listOf("false", "false", "[]"), listOf(answer.text("isEnabled")!!, answer.text("isAvailable")!!, answer["hints"].toString()))
            finish(session)
            problemsOf(session)
        }
        for (result in results) {
            assertTrue(result["problems"].rows.all { it.text("hintKey") == null })
            assertContains(result["problems"].rows.map { it.text("message") }, "「架空の腫瘍の管理料」：診療録への記載を確かめてください")
        }
        assertEquals(results[0], results[1])
    }

    @Test
    fun `NFR-056 使い始める日を消すと、すぐに出なくなり、記録は残る`(): Unit = with(HintScene(this)) {
        val session = tumorVisit()
        assertEquals(1, hints(session).size)
        startHints(null)
        assertEquals("false", refresh(session).text("isEnabled"))
        assertEquals(0, doctor.query("calculationHints", "sessionId" to session, select = HINT).size())
        startHints("2026-04-01")
        assertEquals(1, doctor.query("calculationHints", "sessionId" to session, select = HINT).size())
    }

    @Test
    fun `NFR-011 UC-090 ほかの医療機関の手がかりは見えず、試算も答えもできない`(): Unit = with(HintScene(this)) {
        val session = tumorVisit()
        val hint: JsonNode = hints(session).single()
        val stranger = clinic("別の架空病院").doctor()
        assertEquals("NOT_FOUND", stranger.refused("refreshCalculationHints", "sessionId" to session, select = "isEnabled").code)
        assertEquals("NOT_FOUND", stranger.refusedQuery("calculationHints", "sessionId" to session, select = HINT).code)
        assertEquals("NOT_FOUND", stranger.refused("answerCalculationHint", "id" to hint["hint"].recordId, "answer" to "書いてある", select = HINT).code)
    }
}
