package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.Api
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull
import tools.jackson.databind.JsonNode

const val EXPLANATION_FORM = "form { id name version isImportant questions registeredBy approvedBy validFrom validTo } texts { id language content origin backTranslation status } state usedCount problems"

fun formText(language: String, content: String, origin: String = if (language == "日本語") "自院の日本語" else "専門家の翻訳", backTranslation: String? = null) =
    mapOf("language" to language, "content" to content, "origin" to origin, "backTranslation" to backTranslation)

val JAPANESE_TEXT = formText("日本語", "架空の管を入れます。\n\nまれに血が出ます。")
val ENGLISH_TEXT = formText("英語", "We insert a fictional tube.\n\nIn rare cases, bleeding may occur.")

fun formInput(name: String, texts: List<Map<String, Any?>> = listOf(JAPANESE_TEXT, ENGLISH_TEXT), vararg more: Pair<String, Any?>) =
    mapOf("name" to name, "isImportant" to true, "questions" to listOf("何をする検査ですか"), "validFrom" to "2026-06-15", "texts" to texts) + more

fun Api.saveForm(name: String = "架空の検査の説明", texts: List<Map<String, Any?>> = listOf(JAPANESE_TEXT, ENGLISH_TEXT), id: Long? = null, vararg more: Pair<String, Any?>): JsonNode =
    mutate("saveExplanationForm", "id" to id, "input" to formInput(name, texts, *more), select = EXPLANATION_FORM)

fun Api.approveForm(id: Long): JsonNode = mutate("approveExplanationForm", "id" to id, select = EXPLANATION_FORM)

class Uc102ExplanationFormsTest : KuraseconTest() {
    private fun Api.refusedForm(input: Map<String, Any?>, id: Long? = null) = refused("saveExplanationForm", "id" to id, "input" to input, select = "state")

    @Test
    fun `UC-102 登録した文書は、別の医師が承認すると、開始日から使える`() {
        val clinic = clinic()
        val saved = clinic.admin.saveForm(more = arrayOf("validFrom" to "2026-06-20", "questions" to listOf("何をする検査ですか", " ", "何が心配ですか")), texts = listOf(ENGLISH_TEXT, JAPANESE_TEXT))
        assertEquals("承認待ち", saved.text("state"))
        assertEquals(listOf<String?>("日本語", "英語"), saved["texts"].texts("language"), "日本語を先に返す")
        assertEquals(listOf<String?>("下書き", "下書き"), saved["texts"].texts("status"))
        assertEquals("何をする検査ですか\n何が心配ですか", saved["form"].text("questions"))
        assertEquals(1, saved["form"]["version"].asInt())

        val doctor = clinic.doctor()
        val approved = doctor.approveForm(saved["form"].recordId)
        assertEquals("開始前", approved.text("state"))
        assertEquals(listOf<String?>("承認済", "承認済"), approved["texts"].texts("status"))
        assertEquals("${doctor.staffId}", approved["form"].text("approvedBy"))
        at("2026-06-20T09:00")
        assertEquals("使用中", clinic.admin.query("explanationForms", select = EXPLANATION_FORM)[0].text("state"))
    }

    @Test
    fun `UC-102 手順 4 段落の数が日本語と合わない言語を示し、直すまで承認できない`() {
        val clinic = clinic()
        val saved = clinic.admin.saveForm(texts = listOf(JAPANESE_TEXT, formText("英語", "One paragraph.\nSame paragraph."), formText("中国語（簡体）", "一\n　\n二")))
        assertContains(saved["problems"].rows.single().asString(), "英語の段落の数（1）")
        val doctor = clinic.doctor()
        val id = saved["form"].recordId
        assertContains(doctor.refused("approveExplanationForm", "id" to id, select = "state").reasons.single(), "英語")
        assertEquals(0, clinic.admin.saveForm(id = id)["problems"].size())
        assertEquals("使用中", doctor.approveForm(id).text("state"))
    }

    @Test
    fun `UC-102 A1 BR-477 機械翻訳には逆翻訳が要り、大事な説明には使えない`() {
        val clinic = clinic()
        val machine = formText("英語", "A\n\nB", "機械翻訳")
        assertRule("BR-477", clinic.admin.refusedForm(formInput("架空の説明", listOf(JAPANESE_TEXT, machine))))
        val texts = listOf(JAPANESE_TEXT, machine + ("backTranslation" to "あ\n\nい"))
        val important = clinic.admin.saveForm("架空の説明", texts)
        assertContains(important["problems"].rows.single().asString(), "大事な説明には使えません")
        val doctor = clinic.doctor()
        doctor.refused("approveExplanationForm", "id" to important["form"].recordId, select = "state")
        val daily = clinic.admin.saveForm("架空の案内", texts, more = arrayOf("isImportant" to false))
        assertEquals("使用中", doctor.approveForm(daily["form"].recordId).text("state"))
        assertRule("BR-477", clinic.admin.refusedForm(formInput("架空", listOf(formText("日本語", "あ", "機械翻訳", "あ")))))
        assertRule("BR-477", clinic.admin.refusedForm(formInput("架空", listOf(JAPANESE_TEXT, formText("英語", "A", "自院の日本語")))))
    }

    @Test
    fun `UC-102 A2 直すと新しい版になり、承認するまで前の版を使い、承認すると前日で終わる`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val first = clinic.admin.saveForm()["form"].recordId
        doctor.approveForm(first)
        assertContains(clinic.admin.refusedForm(formInput("架空の検査の説明"), first).reasons.single(), "開始日")
        val second = clinic.admin.saveForm(id = first, more = arrayOf("validFrom" to "2026-07-01"))
        assertEquals(2, second["form"]["version"].asInt())
        fun states() = clinic.admin.query("explanationForms", select = EXPLANATION_FORM).rows.map { Triple(it["form"]["version"].asInt(), it.text("state"), it["form"].text("validTo")) }
        assertEquals(listOf(Triple(2, "承認待ち", null), Triple(1, "使用中", null)), states())
        assertContains(clinic.admin.refusedForm(formInput("架空の検査の説明", more = arrayOf("validFrom" to "2026-07-02")), first).reasons.single(), "承認を待っている版")

        doctor.approveForm(second["form"].recordId)
        assertEquals(listOf(Triple(2, "開始前", null), Triple(1, "使用中", "2026-06-30")), states())
        at("2026-07-01T09:00")
        assertEquals(listOf(Triple(2, "使用中", null), Triple(1, "終了", "2026-06-30")), states())
    }

    @Test
    fun `UC-102 A2 開始日を過ぎてから承認したときは、承認した日から使う`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val first = clinic.admin.saveForm()["form"].recordId
        doctor.approveForm(first)
        val second = clinic.admin.saveForm(id = first, more = arrayOf("validFrom" to "2026-06-20"))["form"].recordId
        at("2026-06-25T09:00")
        assertEquals("2026-06-25", doctor.approveForm(second)["form"].text("validFrom"))
        assertEquals("2026-06-24", clinic.admin.query("explanationForms", select = EXPLANATION_FORM)[1]["form"].text("validTo"))
    }

    @Test
    fun `UC-102 A3 日本語の文を直した版では、送らなかった言語を写さず、送った言語は承認を待つ`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val first = clinic.admin.saveForm(texts = listOf(JAPANESE_TEXT, ENGLISH_TEXT, formText("中国語（簡体）", "一\n\n二")))["form"].recordId
        doctor.approveForm(first)
        val second = clinic.admin.saveForm(id = first, texts = listOf(formText("日本語", "直した文です。\n\n二つ目です。"), ENGLISH_TEXT), more = arrayOf("validFrom" to "2026-06-16"))
        assertEquals(listOf("日本語" to "下書き", "英語" to "下書き"), second["texts"].rows.map { it.text("language") to it.text("status") })
        assertEquals(listOf<String?>("承認済", "承認済", "承認済"), clinic.admin.query("explanationForms", select = EXPLANATION_FORM)[1]["texts"].texts("status"))
    }

    @Test
    fun `BR-476 日本語は必ず一つ、ほかの言語は一つずつにする`() {
        val clinic = clinic()
        assertRule("BR-476", clinic.admin.refusedForm(formInput("架空", listOf(ENGLISH_TEXT))))
        assertRule("BR-476", clinic.admin.refusedForm(formInput("架空", listOf(JAPANESE_TEXT, JAPANESE_TEXT))))
        assertRule("BR-476", clinic.admin.refusedForm(formInput("架空", listOf(JAPANESE_TEXT, ENGLISH_TEXT, ENGLISH_TEXT))))
    }

    @Test
    fun `UC-102 手順 2・5 足りない内容と、4 問目の質問は断り、理由をまとめて示す`() {
        val clinic = clinic()
        val refusal = clinic.admin.refusedForm(formInput(" ", listOf(formText("日本語", " ")), "questions" to List(4) { "質問$it" }))
        assertEquals(3, refusal.reasons.size, "${refusal.reasons}")
        clinic.admin.saveForm("架空の説明")
        assertContains(clinic.admin.refusedForm(formInput("架空の説明")).reasons.single(), "同じ名前")
    }

    @Test
    fun `BR-478 医師だけが承認でき、登録した人と同じ人は承認できない`() {
        val clinic = clinic()
        val author = clinic.doctor("マスター編集")
        val id = author.saveForm()["form"].recordId
        assertRule("BR-478", clinic.admin.refused("approveExplanationForm", "id" to id, select = "state"))
        assertRule("BR-478", author.refused("approveExplanationForm", "id" to id, select = "state"))
        val other = clinic.doctor()
        other.approveForm(id)
        other.refused("approveExplanationForm", "id" to id, select = "state")
    }

    @Test
    fun `BR-478 承認を待つ間に文を直した医師も、その版を承認できない`() {
        val clinic = clinic()
        val editor = clinic.doctor("マスター編集")
        val id = clinic.admin.saveForm()["form"].recordId
        editor.saveForm(id = id)
        assertRule("BR-478", editor.refused("approveExplanationForm", "id" to id, select = "state"))
    }

    @Test
    fun `UC-102 登録と削除には「マスター編集」の権限が要り、承認した版は消せない`() {
        val clinic = clinic()
        val clerk = clinic.staff()
        assertEquals("FORBIDDEN", clerk.refusedForm(formInput("架空")).code)
        val id = clinic.admin.saveForm()["form"].recordId
        assertEquals("FORBIDDEN", clerk.refused("deleteExplanationForm", "id" to id).code)
        clinic.admin.mutate("deleteExplanationForm", "id" to id)
        assertEquals(0, clinic.admin.query("explanationForms", select = "state").size())
        val approved = clinic.admin.saveForm()["form"].recordId
        clinic.doctor().approveForm(approved)
        clinic.admin.refused("deleteExplanationForm", "id" to approved)
        assertNull(clinic.admin.refusedForm(formInput("別の名前", more = arrayOf("validFrom" to "2026-07-01")), approved).rule)
    }

    @Test
    fun `UC-102 ほかの医療機関の説明文書は見えず、直せない`() {
        val id = clinic().admin.saveForm()["form"].recordId
        val other = clinic()
        assertEquals(0, other.admin.query("explanationForms", select = "state").size())
        assertEquals("NOT_FOUND", other.admin.refusedForm(formInput("架空"), id).code)
        assertEquals("NOT_FOUND", other.doctor().refused("approveExplanationForm", "id" to id, select = "state").code)
    }
}
