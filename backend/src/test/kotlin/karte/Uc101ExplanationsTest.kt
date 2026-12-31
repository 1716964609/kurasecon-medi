package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.Api
import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.TestApp
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import java.sql.SQLException
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

const val EXPLANATION_RECORD = "record { id patientId sessionId hospitalizationId explanationFormId explainedBy listener language interpretation interpreterName interpretationReason shownJapanese shownTranslation " +
    "addedText patientWords understanding decision decisionReason signatureFileId startedAt endedAt isLateEntry status previousRecordId correctionReason } formName formVersion isImportant questions missing"

/** 今日から使える説明文書を作り、番号を返す */
fun Clinic.usableForm(name: String = "架空の検査の説明", vararg more: Pair<String, Any?>): Long =
    admin.saveForm(name, more = more)["form"].recordId.also { doctor().approveForm(it) }

fun startInput(patient: Long, session: Long?, form: Long, vararg more: Pair<String, Any?>) = mapOf<String, Any?>(
    "patientId" to patient, "sessionId" to session, "explanationFormId" to form, "language" to "英語", "listener" to "本人", "interpretation" to "医療通訳（電話）", "interpreterName" to "架空通訳 1 番", "isLateEntry" to false,
) + more

fun Api.explain(patient: Long, session: Long?, form: Long, vararg more: Pair<String, Any?>): JsonNode =
    mutate("startExplanation", "input" to startInput(patient, session, form, *more), select = EXPLANATION_RECORD)

private val ANSWER = mapOf<String, Any?>("patientWords" to "I will have a tube inserted.", "understanding" to "確かめた", "decision" to "同意する")

fun Api.answer(record: Long, vararg more: Pair<String, Any?>): JsonNode = mutate("saveExplanation", "id" to record, "input" to ANSWER + more, select = EXPLANATION_RECORD)

class Uc101ExplanationsTest : KuraseconTest() {
    private inner class Scene(val clinic: Clinic = clinic()) {
        val doctor = clinic.doctor()
        val patient = clinic.patient("架空 暁明")
        val session = clinic.session(patient, doctor)
        val form = clinic.usableForm()

        fun start(vararg more: Pair<String, Any?>) = doctor.explain(patient, session, form, *more)
        fun confirm(record: Long, by: User = doctor) = by.mutate("confirmExplanation", "id" to record, select = EXPLANATION_RECORD)
        fun refusal(record: Long) = doctor.refused("confirmExplanation", "id" to record, select = "formName")
        fun records() = doctor.query("explanationRecords", "patientId" to patient, select = EXPLANATION_RECORD).rows
        fun confirmed(vararg answer: Pair<String, Any?>): Long = start()["record"].recordId.also { doctor.answer(it, *answer); confirm(it) }
        fun files() = doctor.query("patientFiles", "patientId" to patient, select = "id title mimeType storageKey").rows
        fun note() = doctor.query("outpatientRecord", "sessionId" to session, select = "record { content }")["record"]
        fun unagreed() = doctor.query("patientLanguage", "patientId" to patient, select = PATIENT_LANGUAGE)["unagreedExplanations"].rows.map { it.asString() }
    }

    private fun decoded(pdf: ByteArray): String {
        var font = "/F1"
        return Regex("(/F[0-9]) 10 Tf|<([0-9A-F]*)> Tj").findAll(String(pdf, Charsets.US_ASCII)).joinToString("") { m ->
            if (m.groupValues[1].isNotEmpty()) "".also { font = m.groupValues[1] }
            else String(m.groupValues[2].chunked(2).map { it.toInt(16).toByte() }.toByteArray(), if (font == "/F5") charset("windows-1252") else Charsets.UTF_16BE)
        }
    }

    @Test
    fun `UC-101 説明を始めてから確定するまでの日時、見せた文、患者の答えが残り、PDF と診療録の見出しができる`() {
        val scene = Scene()
        val started = scene.start()
        assertEquals("下書き", started["record"].text("status"))
        assertEquals("2026-06-15T09:00+09:00", started["record"].text("startedAt"))
        assertEquals(JAPANESE_TEXT["content"], started["record"].text("shownJapanese"))
        assertEquals(ENGLISH_TEXT["content"], started["record"].text("shownTranslation"))
        assertEquals("何をする検査ですか", started["questions"][0].asString())
        assertEquals(listOf("書き足した内容", "患者の言葉", "理解の確認", "同意するかどうか", "署名"), started["missing"].rows.map { it.asString() })

        at("2026-06-15T09:25")
        val id = started["record"].recordId
        scene.doctor.answer(id, "addedText" to "架空の補足")
        assertEquals(emptyList(), scene.files(), "確定するまで、何も残さない")
        val confirmed = scene.confirm(id)
        assertEquals(listOf("確定", "2026-06-15T09:25+09:00"), listOf("status", "endedAt").map(confirmed["record"]::text))

        val file = scene.files().single()
        assertEquals(listOf("説明の記録 2026-06-15 架空の検査の説明", "application/pdf"), listOf("title", "mimeType").map(file::text))
        val pdf = decoded(scene.doctor.download(file.text("storageKey")!!).second)
        for (part in listOf("架空 暁明", "第 1 版", "2026-06-15 09:00", "2026-06-15 09:25", "医療通訳（電話）　架空通訳 1 番", "まれに血が出ます。", "In rare cases, bleeding may occur.", "I will have a tube inserted.", "架空の補足", "患者の答え　同意する", "空の項目　署名")) assertContains(pdf, part)
        assertContains(scene.note().text("content")!!, "【説明の記録】架空の検査の説明（第 1 版）")
        assertEquals(1, scene.clinic.admin.query("explanationForms", select = EXPLANATION_FORM)[0]["usedCount"].asInt())
        scene.doctor.refused("deletePatientFile", "id" to file.recordId, "acceptsWarnings" to true)
    }

    @Test
    fun `BR-472 NFR-061 確定した記録は、画面からも、アプリを通さない SQL でも、変えられず消せない`() {
        val scene = Scene()
        val id = scene.confirmed()
        assertRule("BR-472", scene.doctor.refused("saveExplanation", "id" to id, "input" to mapOf("addedText" to "後から"), select = "formName"))
        assertRule("BR-472", scene.doctor.refused("discardExplanation", "id" to id))
        assertRule("BR-472", scene.doctor.refused("confirmExplanation", "id" to id, select = "formName"))
        fun sql(statement: String) = TestApp.execute(scene.clinic.id, statement)
        val changes = listOf(
            "UPDATE explanation_record SET patient_words = '別の答え' WHERE id = $id", "UPDATE explanation_record SET status = '下書き' WHERE id = $id",
            "UPDATE explanation_record SET status = '訂正済', decision = '同意しない' WHERE id = $id", "DELETE FROM explanation_record WHERE id = $id",
        )
        for (change in changes) assertContains(assertFailsWith<SQLException>(change) { sql(change) }.message!!, "確定した説明の記録は変更できない")
        assertEquals(1, sql("UPDATE explanation_record SET status = '訂正済' WHERE id = $id"))
        for (change in listOf(changes[0], "UPDATE explanation_record SET status = '確定' WHERE id = $id", changes[3])) assertFailsWith<SQLException>(change) { sql(change) }
        assertEquals("I will have a tube inserted.", scene.records().single()["record"].text("patientWords"))
    }

    @Test
    fun `UC-101 A1 患者の言語の文がなければ、ある言語を使うか、訳した内容を書き足す`() {
        val scene = Scene()
        val started = scene.start("language" to "ネパール語")
        assertNull(started["record"].text("shownTranslation"))
        assertContains(started["missing"].rows.map { it.asString() }, "ネパール語の文")
        scene.doctor.answer(started["record"].recordId, "addedText" to "電話通訳が訳した内容")
        assertEquals("確定", scene.confirm(started["record"].recordId)["record"].text("status"))
    }

    @Test
    fun `UC-101 A2 BR-468 大事な説明を家族か知人が訳したときは、理由がなければ確定できない`() {
        val scene = Scene()
        val family = arrayOf<Pair<String, Any?>>("interpretation" to "家族や知人", "interpreterName" to "架空の姉")
        val without = scene.start(*family)["record"].recordId
        scene.doctor.answer(without)
        assertRule("BR-468", scene.refusal(without))
        val with = scene.start(*family, "interpretationReason" to "電話通訳につながらなかった")["record"].recordId
        scene.doctor.answer(with)
        assertEquals("確定", scene.confirm(with)["record"].text("status"))
    }

    @Test
    fun `UC-101 A3 BR-469 大事な説明は翻訳機器だけでは確定できず、それ以外の説明なら確定できる`() {
        val scene = Scene()
        val machine = arrayOf<Pair<String, Any?>>("interpretation" to "翻訳機器", "interpretationReason" to "急いでいた")
        val important = scene.start(*machine)["record"].recordId
        scene.doctor.answer(important)
        assertRule("BR-469", scene.refusal(important))
        val daily = scene.doctor.explain(scene.patient, scene.session, scene.clinic.usableForm("架空の案内", "isImportant" to false), "interpretation" to "翻訳機器")["record"].recordId
        scene.doctor.answer(daily)
        assertEquals("確定", scene.confirm(daily)["record"].text("status"))
    }

    @Test
    fun `UC-101 A4 BR-471 理解を確かめられなければ、同意は選べず、理由が要る`() {
        val scene = Scene()
        val id = scene.start()["record"].recordId
        scene.doctor.answer(id, "understanding" to "確かめられなかった")
        assertEquals(2, scene.refusal(id).reasons.size, "同意と理由の、二つの問題を一度に示す")
        scene.doctor.answer(id, "understanding" to "確かめられなかった", "decision" to null, "decisionReason" to "ひどく眠そうだった")
        assertEquals("確定", scene.confirm(id)["record"].text("status"))
    }

    @Test
    fun `UC-101 確定できない理由は、一度にすべて示す`() {
        val scene = Scene()
        val id = scene.start("interpretation" to "翻訳機器")["record"].recordId
        scene.doctor.answer(id, "understanding" to null, "decision" to "考えたい")
        assertEquals(4, scene.refusal(id).reasons.size)
        assertEquals("下書き", scene.records().single()["record"].text("status"))
    }

    @Test
    fun `UC-101 A5 BR-473 同意しない、考えたいという答えを残し、最後の答えだけを患者の帯に示す`() {
        val scene = Scene()
        val first = scene.start()["record"].recordId
        scene.doctor.answer(first, "decision" to "同意しない")
        assertRule("BR-467", scene.refusal(first))
        scene.doctor.answer(first, "decision" to "同意しない", "decisionReason" to "家族と話したい")
        assertEquals(emptyList(), scene.unagreed(), "下書きは、答えとして数えない")
        scene.confirm(first)
        assertEquals(listOf("架空の検査の説明"), scene.unagreed())
        scene.doctor.mutate("openOutpatientRecord", "sessionId" to scene.session, select = "isEditable") // 同意しなくても診療を続けられる

        at("2026-06-15T10:00")
        scene.confirmed()
        assertEquals(emptyList(), scene.unagreed())
        at("2026-06-15T10:30")
        val corrected = scene.doctor.mutate("correctExplanation", "id" to first, "reason" to "理由の書き間違い", select = EXPLANATION_RECORD)["record"].recordId
        scene.confirm(corrected)
        assertEquals(emptyList(), scene.unagreed(), "前の説明の記録を後から直しても、最後の答えは変わらない")
    }

    @Test
    fun `UC-101 A6 直すときは新しい版を作り、確定すると前の版を「訂正済」にして両方を残す`() {
        val scene = Scene()
        val photo = scene.doctor.upload(byteArrayOf(1), "image/png").second.text("key")
        val signature = scene.doctor.mutate("savePatientFile", "patientId" to scene.patient, "storageKey" to photo, "input" to mapOf("title" to "署名"), select = "id").recordId
        val first = scene.confirmed("signatureFileId" to signature)
        fun correct(reason: String) = scene.doctor.mutate("correctExplanation", "id" to first, "reason" to reason, select = EXPLANATION_RECORD)["record"]
        assertRule("BR-472", scene.doctor.refused("correctExplanation", "id" to first, "reason" to " ", select = "formName"))
        at("2026-06-15T11:00")
        val draft = correct("患者の言葉を書き間違えた")
        assertNull(draft.text("signatureFileId"), "署名は写さない")
        assertEquals(listOf("$first", "患者の言葉を書き間違えた", "2026-06-15T11:00+09:00", "true", "I will have a tube inserted."), listOf("previousRecordId", "correctionReason", "startedAt", "isLateEntry", "patientWords").map(draft::text))
        assertEquals("確定", scene.records().last()["record"].text("status"), "新しいほうを確定するまで、前の記録は変わらない")
        scene.doctor.refused("correctExplanation", "id" to first, "reason" to "もう一つ", select = "formName")

        scene.doctor.answer(draft.recordId, "patientWords" to "直した言葉")
        scene.confirm(draft.recordId)
        assertEquals(listOf("確定" to "直した言葉", "訂正済" to "I will have a tube inserted."), scene.records().map { it["record"].text("status") to it["record"].text("patientWords") })
        assertRule("BR-472", scene.doctor.refused("correctExplanation", "id" to first, "reason" to "もう一度", select = "formName"))
        assertEquals(2, scene.files().count { it.text("mimeType") == "application/pdf" })
        assertContains(scene.note().text("content")!!, "（番号 $first）を直したもの")
    }

    @Test
    fun `UC-101 A7 本人に説明できないときは、説明した相手と関係を残す`() {
        val scene = Scene()
        assertEquals("長女 架空 花子", scene.start("listener" to "長女 架空 花子")["record"].text("listener"))
        scene.doctor.refused("startExplanation", "input" to startInput(scene.patient, scene.session, scene.form, "listener" to " "), select = "formName")
    }

    @Test
    fun `BR-470 始めと終わりの日時は、入力から受け取らず、後から書いたことを記録に示す`() {
        val schema = java.nio.file.Files.readString(java.nio.file.Path.of("schema.graphql"))
        for (input in listOf("ExplanationStartInput", "ExplanationAnswerInput")) assertEquals(false, "DateTime" in schema.substringAfter("input $input {").substringBefore("}"), input)
        val scene = Scene()
        val id = scene.start("isLateEntry" to true)["record"].recordId
        scene.doctor.answer(id)
        scene.confirm(id)
        assertContains(decoded(scene.doctor.download(scene.files().single().text("storageKey")!!).second), "後から記録")
        assertContains(scene.note().text("content")!!, "後から記録")
    }

    @Test
    fun `BR-475 日本語の患者にも、訳した人なしで同じ記録を作れる`() {
        val scene = Scene()
        val started = scene.start("language" to "日本語", "interpretation" to "通訳なし", "interpreterName" to null)
        assertNull(started["record"].text("shownTranslation"))
        assertEquals(false, started["missing"].rows.any { it.asString() in listOf("訳した人の氏名", "日本語の文") })
        scene.doctor.answer(started["record"].recordId)
        scene.confirm(started["record"].recordId)
    }

    @Test
    fun `UC-101 BR-474 始めた後で文書が変わっても、見せた文の写しは変わらず、承認していない版では始められない`() {
        val scene = Scene()
        val id = scene.start()["record"].recordId
        val next = scene.clinic.admin.saveForm(id = scene.form, texts = listOf(formText("日本語", "直した文。\n\n二つ目。")), more = arrayOf("validFrom" to "2026-06-16"))["form"].recordId
        scene.doctor.refused("startExplanation", "input" to startInput(scene.patient, scene.session, next), select = "formName")
        scene.clinic.doctor().approveForm(next)
        at("2026-06-16T09:00")
        assertEquals(JAPANESE_TEXT["content"], scene.records().single { it["record"].recordId == id }["record"].text("shownJapanese"))
        scene.doctor.refused("startExplanation", "input" to startInput(scene.patient, scene.session, scene.form), select = "formName")
    }

    @Test
    fun `UC-101 入院中の説明は入院記録に見出しを足し、退院した後に直しても入院中の説明として残る`() {
        val scene = Scene()
        val stay = scene.clinic.admit(scene.patient, scene.doctor)
        val id = scene.start("sessionId" to null, "hospitalizationId" to stay)["record"].recordId
        scene.doctor.answer(id)
        scene.confirm(id)
        fun notes() = scene.doctor.query("inpatientRecords", "hospitalizationId" to stay, select = "record { content performedAt } type { name }").rows
        assertEquals("入院", notes().single()["type"].text("name"))
        assertContains(notes().single()["record"].text("content")!!, "【説明の記録】")
        scene.doctor.refused("startExplanation", "input" to startInput(scene.patient, scene.session, scene.form, "hospitalizationId" to stay), select = "formName")
        scene.doctor.refused("startExplanation", "input" to startInput(scene.patient, null, scene.form), select = "formName")
        scene.doctor.refused("startExplanation", "input" to startInput(scene.clinic.patient(), null, scene.form, "hospitalizationId" to stay), select = "formName")
    }

    @Test
    fun `UC-101 医師だけが始められ、説明した医師だけが書き、捨て、確定できる`() {
        val scene = Scene()
        assertRule("BR-467", scene.clinic.staff().refused("startExplanation", "input" to startInput(scene.patient, scene.session, scene.form), select = "formName"))
        val id = scene.start()["record"].recordId
        val other = scene.clinic.doctor()
        assertEquals("FORBIDDEN", other.refused("saveExplanation", "id" to id, "input" to mapOf("addedText" to "x"), select = "formName").code)
        assertEquals("FORBIDDEN", other.refused("confirmExplanation", "id" to id, select = "formName").code)
        assertEquals("FORBIDDEN", other.refused("discardExplanation", "id" to id).code)
        scene.doctor.mutate("discardExplanation", "id" to id)
        assertTrue(scene.records().isEmpty())
    }

    @Test
    fun `UC-101 別の人が診療録を開いている間は、見出しが消えないように確定を断る`() {
        val scene = Scene()
        val id = scene.start()["record"].recordId
        scene.doctor.answer(id)
        val other = scene.clinic.doctor()
        other.mutate("openOutpatientRecord", "sessionId" to scene.session, select = "isEditable")
        assertRule("BR-057", scene.refusal(id))
        assertEquals("下書き", scene.records().single()["record"].text("status"))
        other.mutate("closeOutpatientRecord", "sessionId" to scene.session)
        scene.confirm(id)
    }

    @Test
    fun `UC-101 署名には、その患者の画像だけを使える`() {
        val scene = Scene()
        val id = scene.start()["record"].recordId
        fun file(patient: Long, type: String): Long = scene.doctor.mutate(
            "savePatientFile", "patientId" to patient, "storageKey" to scene.doctor.upload(byteArrayOf(1), type).second.text("key"), "input" to mapOf("title" to "架空"), select = "id",
        ).recordId
        for (wrong in listOf(file(scene.clinic.patient(), "image/png"), file(scene.patient, "application/pdf"))) {
            scene.doctor.refused("saveExplanation", "id" to id, "input" to mapOf("signatureFileId" to wrong), select = "formName")
        }
        assertEquals(false, "署名" in scene.doctor.answer(id, "signatureFileId" to file(scene.patient, "image/png"))["missing"].rows.map { it.asString() })
    }

    @Test
    fun `UC-101 ほかの医療機関の記録は見えず、変えられない`() {
        val scene = Scene()
        val id = scene.start()["record"].recordId
        val other = clinic()
        assertEquals("NOT_FOUND", other.admin.refusedQuery("explanationRecords", "patientId" to scene.patient, select = "formName").code)
        assertEquals("NOT_FOUND", other.doctor().refused("saveExplanation", "id" to id, "input" to mapOf("addedText" to "x"), select = "formName").code)
        assertEquals("NOT_FOUND", other.doctor().refused("correctExplanation", "id" to id, "reason" to "x", select = "formName").code)
    }
}
