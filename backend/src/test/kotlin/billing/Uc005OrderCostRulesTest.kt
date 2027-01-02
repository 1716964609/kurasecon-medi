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

class Uc005OrderCostRulesTest : KuraseconTest() {
    private fun User.revision(from: String = "2026-06-01", vararg codes: String = arrayOf("1", "2")) =
        Masters.register(this, from, "procedures" to codes.map { procedure(it) })

    private fun rule(revision: Long, vararg more: Pair<String, Any?>) = mapOf<String, Any?>(
        "scoreTableRevisionId" to revision, "orderKind" to "照射", "requirement" to "撮影の方法=単純撮影\n部位の区分=頭部・胸部・腹部・脊椎", "procedureCode" to "1",
        "role" to "写真診断", "quantityBasis" to "枚数", "source" to "架空の告示 E001",
    ) + more

    private fun User.register(rule: Map<String, Any?>) = mutate("registerOrderCostRule", "input" to rule, select = "id requirement role quantityBasis source")
    private fun User.refuse(rule: Map<String, Any?>) = refused("registerOrderCostRule", "input" to rule, select = "id")
    private fun User.rules(revision: Long) = query("orderCostRules", "scoreTableRevisionId" to revision, select = "id orderKind requirement role quantityBasis source medicalProcedureMasterId")

    @Test
    fun `UC-005 A4 オーダーの内容と診療行為の対応を、根拠とともに準備中の版に登録し、直し、削除する`() {
        val admin = clinic().admin
        val revision = admin.revision()
        val saved = admin.register(rule(revision))
        assertEquals(listOf<String?>("写真診断", "枚数", "架空の告示 E001"), listOf("role", "quantityBasis", "source").map(saved::text))
        admin.mutate("updateOrderCostRule", "ruleId" to saved.recordId, "input" to rule(revision, "requirement" to "撮影の方法=特殊撮影", "quantityBasis" to "1回"), select = "id")
        assertEquals(listOf<String?>("撮影の方法=特殊撮影"), admin.rules(revision).texts("requirement"))
        admin.mutate("deleteOrderCostRule", "ruleId" to saved.recordId)
        assertEquals(0, admin.rules(revision).size())
    }

    @Test
    fun `BR-265 条件に使える名前と値は、オーダーの種類ごとに決まっている`() {
        val admin = clinic().admin
        val revision = admin.revision()
        fun names(kind: String) = admin.query("orderCostConditions", "orderKind" to kind, select = "name values").texts("name")
        assertEquals(listOf<String?>("撮影の方法", "部位の区分", "デジタル", "装置の性能", "造影", "造影の方法", "年齢の区分", "施設基準"), names("照射"))
        assertEquals(listOf<String?>("製剤の種類", "施設基準"), names("輸血"))
        assertEquals(listOf<String?>("疾患別の区分", "区分番号", "加算", "加算の起算日の種別", "急性期の状態", "施設基準"), names("リハビリ"))
        for (wrong in listOf("製剤の種類=血漿", "撮影の方法=知らない方法", "撮影の方法>=1", "条件ではない文", " ")) assertRule("BR-265", admin.refuse(rule(revision, "requirement" to wrong)))
        for (right in listOf("撮影の方法=CT|MRI\n造影=あり", "撮影の方法=CT\n装置の性能=16 列以上 64 列未満\n施設基準=架空の届出")) admin.register(rule(revision, "requirement" to right))
    }

    @Test
    fun `BR-265 役割と数量の求め方は、オーダーの種類に合うものだけを選べる`() {
        val admin = clinic().admin
        val revision = admin.revision()
        val blood = arrayOf<Pair<String, Any?>>("orderKind" to "輸血", "requirement" to "製剤の種類=赤血球・全血|血小板")
        assertRule("BR-265", admin.refuse(rule(revision, *blood)))
        assertRule("BR-265", admin.refuse(rule(revision, *blood, "role" to "輸血料")))
        assertRule("BR-265", admin.refuse(rule(revision, "quantityBasis" to "輸血量の残り")))
        admin.register(rule(revision, *blood, "role" to "輸血料", "quantityBasis" to "輸血量の最初の200mL"))
        admin.register(rule(revision, *blood, "role" to "輸血料", "quantityBasis" to "輸血量の残り", "procedureCode" to "2"))
    }

    @Test
    fun `BR-269 リハビリでは、加算は行為を、コメントは選択式コメントを指し、次の版にも複製される`() {
        val admin = clinic().admin
        val revision = Masters.register(admin, "2026-06-01", "procedures" to listOf(procedure("1")), "comments" to listOf(mapOf("code" to "91", "text" to "架空の発症年月日", "needsValue" to true)))
        val addition = arrayOf<Pair<String, Any?>>("orderKind" to "リハビリ", "requirement" to "疾患別の区分=脳血管\n加算=早期（1～3 日）", "role" to "リハビリの加算", "quantityBasis" to "単位数")
        val comment = arrayOf<Pair<String, Any?>>("orderKind" to "リハビリ", "requirement" to "加算=初期\n加算の起算日の種別=発症日", "role" to "起算日のコメント", "quantityBasis" to "1回", "procedureCode" to null, "commentCode" to "91")
        for (wrong in listOf(rule(revision, *addition, "quantityBasis" to "1回"), rule(revision, *addition, "commentCode" to "91"), rule(revision, *addition, "requirement" to "加算=早期"), rule(revision, *comment, "procedureCode" to "1"), rule(revision, "role" to "リハビリの加算"))) {
            assertRule("BR-265", admin.refuse(wrong))
        }
        assertContains(admin.refuse(rule(revision, *comment, "commentCode" to "92")).reasons.single(), "コメントのコードがマスターにありません")
        admin.register(rule(revision, *addition))
        admin.register(rule(revision, *comment))
        assertContains(admin.refuse(rule(revision, *comment)).reasons.single(), "重複")
        val next = Masters.register(admin, "2027-06-01", "procedures" to listOf(procedure("1", points = 120)))
        assertEquals(2, admin.mutate("copyCalculationRules", "fromRevisionId" to revision, "toRevisionId" to next, select = "copiedOrderCosts")["copiedOrderCosts"].asInt())
    }

    @Test
    fun `UC-005 A3 同じ条件と行為の対応は、相手と理由を示して断る`() {
        val admin = clinic().admin
        val revision = admin.revision()
        admin.register(rule(revision))
        val reordered = "requirement" to "部位の区分=頭部・胸部・腹部・脊椎\n撮影の方法=単純撮影"
        assertContains(admin.refuse(rule(revision, reordered)).reasons.single(), "重複")
        assertContains(admin.refuse(rule(revision, "quantityBasis" to "1回")).reasons.single(), "矛盾")
        admin.register(rule(revision, "procedureCode" to "2"))
    }

    @Test
    fun `UC-005 A1 前の版から対応も複製し、廃止されたコードの対応を一覧にする`() {
        val admin = clinic().admin
        val old = admin.revision()
        admin.register(rule(old))
        val gone = admin.register(rule(old, "procedureCode" to "2")).recordId
        val new = Masters.register(admin, "2027-06-01", "procedures" to listOf(procedure("1", points = 120)), "abolishedCodes" to listOf("2"))
        val copy = { admin.mutate("copyCalculationRules", "fromRevisionId" to old, "toRevisionId" to new, select = "copiedOrderCosts abolishedOrderCosts { id }") }
        val result = copy()
        assertEquals(1 to listOf(gone), result["copiedOrderCosts"].asInt() to result["abolishedOrderCosts"].rows.map { it.recordId })
        assertEquals(0, copy()["copiedOrderCosts"].asInt(), "もう一度複製しても、重ならない")
        assertEquals(1, admin.rules(new).size())
    }

    @Test
    fun `UC-005 確定した版の対応は変えられず、権限のない職員は登録できない`() {
        val clinic = clinic()
        val admin = clinic.admin
        val revision = admin.revision()
        val id = admin.register(rule(revision)).recordId
        assertEquals("FORBIDDEN", clinic.staff().refuse(rule(revision, "procedureCode" to "2")).code)
        admin.refuse(rule(revision, "procedureCode" to "9"))
        admin.refuse(rule(revision, "procedureCode" to "2", "source" to " "))
        Masters.confirm(admin, revision, "1", 100)
        admin.refuse(rule(revision, "procedureCode" to "2"))
        admin.refused("updateOrderCostRule", "ruleId" to id, "input" to rule(revision), select = "id")
        admin.refused("deleteOrderCostRule", "ruleId" to id)
        assertEquals(1, admin.rules(revision).size())
    }
}
