package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.procedure
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class Uc093RecordRequirementsTest : KuraseconTest() {
    private fun User.revision(from: String = "2026-06-01", codes: Int = 7) = Masters.register(this, from, "procedures" to (1..codes).map { procedure("$it") })

    private fun User.rule(revision: Long, code: String = "1", type: String = "加算", needsRecord: Boolean = true, vararg more: Pair<String, Any?>): Long = mutate(
        "registerCalculationRule",
        "input" to mapOf("scoreTableRevisionId" to revision, "procedureCode" to code, "ruleType" to type, "source" to "架空の通知 第1", "requirement" to "診察=再診", "needsRecord" to needsRecord) + more, select = "id",
    ).recordId

    private fun input(rule: Long, vararg more: Pair<String, Any?>) = mapOf<String, Any?>(
        "calculationRuleId" to rule, "role" to "必要な記載", "name" to "治療計画の要点", "keywords" to "治療計画\n治療方針", "recordKind" to "診療録", "responsibleRole" to "医師", "source" to "架空の通知 第2",
    ) + more

    private fun User.save(input: Map<String, Any?>, id: Long? = null) = mutate("saveRecordRequirement", "id" to id, "input" to input, select = FIELDS)
    private fun User.refuse(input: Map<String, Any?>, id: Long? = null) = refused("saveRecordRequirement", "id" to id, "input" to input, select = "id")
    private fun User.names(revision: Long) = query("recordRequirements", "scoreTableRevisionId" to revision, select = FIELDS).texts("name")
    private fun User.trial(keywords: String, text: String) = query("tryRecordKeywords", "keywords" to keywords, "text" to text, select = "found { keyword start end } missing warnings")

    @Test
    fun `UC-093 記載の要るルールに、役割、名前、語句、記録、職種、根拠を登録し、直して消せる`() {
        val admin = clinic().admin
        val revision = admin.revision()
        val rule = admin.rule(revision)
        val saved = admin.save(input(rule, "keywords" to " 治療計画 \n\n治療方針\n治療計画"))
        assertEquals("治療計画\n治療方針", saved.text("keywords"))
        assertEquals(listOf("必要な記載", "診療録", "医師", "架空の通知 第2"), listOf("role", "recordKind", "responsibleRole", "source").map { saved.text(it) })
        admin.save(input(rule, "name" to "検査の結果"), saved.recordId)
        assertEquals(listOf<String?>("検査の結果"), admin.names(revision))
        admin.mutate("removeRecordRequirement", "id" to saved.recordId)
        assertEquals(emptyList(), admin.names(revision))
    }

    @Test
    fun `UC-093 登録と削除には「マスター編集」の権限が要る`() {
        val clinic = clinic()
        val rule = clinic.admin.rule(clinic.admin.revision())
        val saved = clinic.admin.save(input(rule)).recordId
        val clerk = clinic.staff()
        assertEquals("FORBIDDEN", clerk.refuse(input(rule, "name" to "別の記載")).code)
        assertEquals("FORBIDDEN", clerk.refused("removeRecordRequirement", "id" to saved).code)
    }

    @Test
    fun `UC-093 手順 5 文章のどこに語句があったかと、見つからなかった語句を示す`() {
        val trial = clinic().admin.trial("治療計画\n結果説明", "今日の治療計画。次の治療計画も書いた。")
        assertEquals(listOf(3 to 7, 10 to 14), trial["found"].rows.map { it["start"].asInt() to it["end"].asInt() })
        assertEquals(listOf("結果説明"), trial["missing"].rows.map { it.asString() })
        assertEquals(0, trial["warnings"].size())
    }

    @Test
    fun `BR-422 全角と半角、大文字と小文字、ひらがなとカタカナの違いを無視し、元の文章の位置を返す`() {
        val admin = clinic().admin
        val text = "ｶﾞﾝのﾏｰｶｰ、ＣＥＡを確認"
        val found = admin.trial("がん\nマーカー\ncea", text)["found"].rows
        assertEquals(listOf("ｶﾞﾝ", "ﾏｰｶｰ", "ＣＥＡ"), found.map { text.substring(it["start"].asInt(), it["end"].asInt()) })
    }

    @Test
    fun `BR-422 本文に入れた図と写真の行は、探す対象にしない`() {
        assertEquals(1, clinic().admin.trial("file", "所見\npatient-file:12")["missing"].size())
    }

    @Test
    fun `UC-093 A1 算定ルールを複製すると、必要な記載も一緒に複製する`() {
        val admin = clinic().admin
        val old = admin.revision()
        val rule = admin.rule(old)
        admin.save(input(rule))
        admin.save(input(rule, "role" to "行ったことを示す語句", "name" to "療養計画書", "keywords" to "療養計画書"))
        val new = admin.revision("2027-06-01")
        repeat(2) { admin.mutate("copyCalculationRules", "fromRevisionId" to old, "toRevisionId" to new, select = "copied") }
        assertEquals(listOf<String?>("治療計画の要点", "療養計画書"), admin.names(new))
        assertEquals(2, admin.names(old).size)
    }

    @Test
    fun `UC-093 A2 2 文字以下の語句と、ほかの 5 件以上のルールで使っている語句に印を付ける`() {
        val admin = clinic().admin
        val revision = admin.revision()
        (1..5).forEach { admin.save(input(admin.rule(revision, "$it"))) }
        val warnings = admin.trial("治療計画\n説明\n治療方針を話した", "架空")["warnings"].rows.map { it.asString() }
        assertEquals(2, warnings.size)
        assertContains(warnings[0], "「説明」")
        assertContains(warnings[1], "「治療計画」は、ほかの 5 件")
    }

    @Test
    fun `UC-093 A3 確定した版の必要な記載は変えられず、自院の語句を足す方法を示す`() {
        val admin = clinic().admin
        val revision = admin.revision()
        val rule = admin.rule(revision)
        val saved = admin.save(input(rule)).recordId
        Masters.confirm(admin, revision, "2", 100)
        assertContains(admin.refuse(input(rule, "name" to "別の記載")).message, "語句を足してください")
        admin.refuse(input(rule), saved)
        admin.refused("removeRecordRequirement", "id" to saved)
        assertEquals(1, admin.names(revision).size)
    }

    @Test
    fun `BR-421 必要な記載は記載か文書の要るルールに、行ったことを示す語句は加算のルールにだけ登録できる`() {
        val admin = clinic().admin
        val revision = admin.revision()
        assertEquals("BR-421", admin.refuse(input(admin.rule(revision, "1", needsRecord = false))).rule)
        val document = admin.rule(revision, "2", needsRecord = false, more = arrayOf("needsDocument" to true))
        admin.save(input(document))
        val count = admin.rule(revision, "3", "算定回数", more = arrayOf("requirement" to null, "unit" to "月", "maxCount" to 1))
        assertEquals("BR-421", admin.refuse(input(count, "role" to "行ったことを示す語句")).rule)
    }

    @Test
    fun `BR-421 必要な記載が残っているルールは、記載の要らないルールに直せない。ルールを消すと一緒に消える`() {
        val admin = clinic().admin
        val revision = admin.revision()
        val rule = admin.rule(revision)
        admin.save(input(rule))
        val changed = mapOf("scoreTableRevisionId" to revision, "procedureCode" to "1", "ruleType" to "加算", "source" to "架空の通知", "requirement" to "診察=再診", "needsRecord" to false)
        assertEquals("BR-421", admin.refused("updateCalculationRule", "ruleId" to rule, "input" to changed, select = "id").rule)
        admin.mutate("deleteCalculationRule", "ruleId" to rule)
        assertEquals(emptyList(), admin.names(revision))
    }

    @Test
    fun `BR-424 根拠と語句のないもの、同じ役割と名前のものは登録できない`() {
        val admin = clinic().admin
        val rule = admin.rule(admin.revision())
        assertEquals("BR-424", admin.refuse(input(rule, "source" to " ")).rule)
        assertEquals(1, admin.refuse(input(rule, "keywords" to " \n ")).reasons.size)
        admin.save(input(rule))
        assertContains(admin.refuse(input(rule)).message, "同じ役割と名前")
    }

    @Test
    fun `UC-093 必要な記載は国のルールの一部なので、どの医療機関からも同じものが見える`() {
        val admin = clinic().admin
        val revision = admin.revision()
        admin.save(input(admin.rule(revision)))
        assertEquals(listOf<String?>("治療計画の要点"), clinic().admin.names(revision))
    }

    private companion object {
        const val FIELDS = "id calculationRuleId role name keywords recordKind responsibleRole source"
    }
}
