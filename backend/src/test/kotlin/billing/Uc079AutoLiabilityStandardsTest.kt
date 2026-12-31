package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

const val STANDARD = "standard { id method technicalUnitPrice medicineUnitPrice technicalRatePercent validFrom validTo } certificateService { name } statementService { name } registeredByName exceptions { name code itemClass { statementColumn note } }"

/** 文書料の額は、架空の値 */
object LiabilityStandards {
    fun service(user: User, name: String, price: Int): Long =
        user.mutate("registerNonInsuredService", "input" to mapOf("name" to name, "priceWithTax" to "$price", "taxRate" to 10, "isPosted" to true), select = "id").recordId

    fun input(user: User, vararg more: Pair<String, Any?>) = mapOf(
        "method" to "自賠責の基準", "technicalRatePercent" to 20, "certificateServiceId" to service(user, "架空の自賠責診断書料", 5000), "statementServiceId" to service(user, "架空の自賠責明細書料", 3000),
        "residualCertificateServiceId" to service(user, "架空の後遺障害診断書料", 9000),
    ) + more

    fun register(user: User, input: Map<String, Any?> = input(user), from: String = "2026-04-01"): JsonNode = user.mutate("registerAutoLiabilityStandard", "effectiveFrom" to from, "input" to input, select = STANDARD)
}

class Uc079AutoLiabilityStandardsTest : KuraseconTest() {
    private fun User.standards() = query("autoLiabilityStandards", select = STANDARD).rows.toList()
    private fun User.refuse(input: Map<String, Any?>, from: String = "2026-04-01") = refused("registerAutoLiabilityStandard", "effectiveFrom" to from, "input" to input, select = STANDARD)

    @Test
    fun `NFR-047 検算例の 5 件を、1 円も違わずに計算する`() {
        val totals = StatementExample.ALL.map { it.calculate(it.rates) }
        assertEquals(StatementExample.ALL.map { it.expected }, totals)
        assertEquals(listOf(258482, 3929, 3905, 225712, 5453), totals.map { it.total.toInt() })
    }

    @Test
    fun `UC-079 BR-307 1 点の単価を課税区分から決め、途中で変えると前の基準を前日で終える`() {
        val user = clinic().admin
        val input = LiabilityStandards.input(user)
        val first = LiabilityStandards.register(user, input)
        assertEquals("12.00", first["standard"].text("technicalUnitPrice"))
        assertEquals("架空の自賠責診断書料", first["certificateService"].text("name"))
        user.mutate("updateMedicalInstitution", "input" to institutionInput("1319999999", "架空病院") + mapOf("isTaxExempt" to true), select = "id")
        val second = LiabilityStandards.register(user, input + ("technicalRatePercent" to 15), "2026-07-01")
        assertEquals("11.50", second["standard"].text("medicineUnitPrice"))
        assertEquals(listOf<Pair<String?, String?>>("2026-07-01" to null, "2026-04-01" to "2026-06-30"), user.standards().map { it["standard"].text("validFrom") to it["standard"].text("validTo") })
        // 同じ開始日なら、訂正として置き換える
        LiabilityStandards.register(user, input + ("technicalRatePercent" to 10), "2026-07-01")
        assertEquals(listOf(10, 20), user.standards().map { it["standard"]["technicalRatePercent"].asInt() })
        assertRule("BR-305", user.refuse(input, "2026-05-01"))
    }

    @Test
    fun `UC-079 A1 A2 BR-306 加算率は 20 パーセントまでで、自院の単価では加算率を使わない`() {
        val clinic = clinic()
        val user = clinic.admin
        val input = LiabilityStandards.input(user)
        assertRule("BR-306", user.refuse(input + ("technicalRatePercent" to 21)))
        val own = input + mapOf("method" to "自院の単価", "technicalRatePercent" to null, "technicalUnitPrice" to "15", "medicineUnitPrice" to "10.5")
        assertContains(user.refuse(own + ("medicineUnitPrice" to null)).reasons.joinToString(), "単価を入力")
        val standard = LiabilityStandards.register(user, own)["standard"]
        assertEquals(listOf<String?>("15.00", "10.50"), listOf(standard.text("technicalUnitPrice"), standard.text("medicineUnitPrice")))
        assertEquals(0, standard["technicalRatePercent"].asInt())
        assertContains(clinic.doctor().refuse(input).reasons.joinToString(), "権限")
    }

    @Test
    fun `UC-079 手順 6 検算例の答えと、入力した基準で計算した額を返す`() {
        val user = clinic().admin
        val input = LiabilityStandards.input(user, "technicalRatePercent" to 0)
        val rows = user.query("verifyAutoLiabilityStandard", "input" to input, select = "number isMatched expected { total } actual { technical total } withStandard { total }").rows.toList()
        assertEquals(5, rows.size)
        assertTrue(rows.all { it["isMatched"].asBoolean() })
        // 加算率が 0% なら、(15,519 ＋ 148) × 12 ＋ 10,120 ＋ 21,088
        assertEquals("219212", rows.first()["withStandard"].text("total"))
        assertNotEquals(rows.first()["actual"].text("total"), rows.first()["withStandard"].text("total"))
        assertEquals(emptyList(), user.standards())
    }

    @Test
    fun `BR-308 欄の例外は一つずつ選び、新しい基準に引き継ぐ`() {
        val user = clinic().admin
        val revision = Masters.register(user, "2026-04-01", "procedures" to listOf(Masters.procedure("1", "架空の固定帯加算")))
        Masters.confirm(user, revision, "1", 100)
        val input = LiabilityStandards.input(user)
        val id = LiabilityStandards.register(user, input)["standard"].recordId
        fun set(vararg rows: Map<String, Any?>) = "exceptions" to rows.toList()
        val saved = user.mutate("setStatementColumnExceptions", "standardId" to id, set(mapOf("procedureCode" to "1", "statementColumn" to "技術", "note" to "架空の取り決め"), mapOf("sectionCode" to "J900", "statementColumn" to "薬剤等")), select = STANDARD)
        assertEquals(listOf<Pair<String?, String?>>("架空の固定帯加算" to "技術", "J900" to "薬剤等"), saved["exceptions"].rows.map { it.text("name") to it["itemClass"].text("statementColumn") })
        assertRule("BR-308", user.refused("setStatementColumnExceptions", "standardId" to id, set(mapOf("sectionCode" to "J900", "statementColumn" to "診察")), select = STANDARD))
        assertContains(user.refused("setStatementColumnExceptions", "standardId" to id, set(mapOf("procedureCode" to "1", "sectionCode" to "J900", "statementColumn" to "技術")), select = STANDARD).reasons.joinToString(), "一つだけ")
        assertEquals(2, LiabilityStandards.register(user, input, "2026-07-01")["exceptions"].rows.count())
    }

    @Test
    fun `NFR-011 ほかの医療機関の計算基準は見えない`() {
        val (own, other) = clinic().admin to clinic().admin
        val id = LiabilityStandards.register(own)["standard"].recordId
        assertEquals(emptyList(), other.standards())
        assertContains(other.refused("setStatementColumnExceptions", "standardId" to id, "exceptions" to emptyList<Any>(), select = STANDARD).reasons.joinToString(), "見つかりません")
    }
}
