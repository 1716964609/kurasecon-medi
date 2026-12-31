package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Uc008DpcMastersTest : KuraseconTest() {
    private val code = "999999xx99xxxx" // 架空の分類

    private fun classification(points: Int = 3000, code: String = this.code, day1: Int = 5) = mapOf(
        "code" to code, "diseaseName" to "架空の疾病", "day1" to day1, "day2" to 10, "day3" to 30, "points1" to points, "points2" to 2000, "points3" to 1500,
    )

    private fun files(from: String, vararg rows: Map<String, Any?>) = mapOf(
        "effectiveFrom" to from, "classifications" to rows.toList(),
        "definitions" to listOf(mapOf("majorCode" to "999999", "kind" to "ICD", "code" to "A00", "name" to "架空", "branchFlag" to "0")),
    )

    private fun User.import(files: Map<String, Any?>) = mutate("importDpcMasters", "files" to files, select = "classifications definitions")
    private fun User.points(on: String) = query("dpcClassification", "code" to code, "on" to on, select = "points1").text("points1")

    private fun User.coefficient(from: String, basic: String) = mutate(
        "registerDpcHospitalCoefficient", "effectiveFrom" to from,
        "input" to mapOf("basic" to basic, "function1" to "0.2000", "function2" to "0.0500", "emergency" to "0.0100", "transition" to "-0.0050"),
        select = "total",
    )

    private fun User.total(on: String) = query("dpcHospitalCoefficient", "on" to on, select = "total").let { if (it.isNull) null else it.text("total") }

    @Test
    fun `UC-008 分類と定義表を取り込み、適用開始日から使う`() {
        val admin = clinic().admin
        admin.import(files("2026-06-01", classification(3000)))
        admin.import(files("2027-04-01", classification(3100)))
        assertEquals(listOf("3000", "3100"), listOf(admin.points("2027-03-31"), admin.points("2027-04-01")))
    }

    @Test
    fun `UC-008 A1 年の途中で係数だけを変えられる`() {
        val admin = clinic().admin
        admin.import(files("2026-06-01", classification()))
        admin.coefficient("2026-06-01", "1.0000")
        admin.coefficient("2026-10-01", "1.1000")
        assertEquals(listOf("1.2550", "1.3550"), listOf(admin.total("2026-09-30"), admin.total("2026-10-01")))
        assertEquals("3000", admin.points("2026-10-01"))
    }

    @Test
    fun `UC-008 A2 コードの誤りと抜けを一覧にし、元の分類を使い続ける`() {
        val admin = clinic().admin
        admin.import(files("2026-06-01", classification(3000)))
        val broken = files("2027-04-01", classification(3100, code = "999999xx"), classification(3100, code = "888888xx99xxxx", day1 = 20))
        val reasons = admin.refused("importDpcMasters", "files" to broken, select = "classifications").reasons
        assertTrue(reasons.any { "14 桁" in it } && reasons.any { "順になっていません" in it } && reasons.any { "ICD がありません" in it }, "$reasons")
        assertEquals("3000", admin.points("2027-04-01"))
    }

    @Test
    fun `BR-014 自院の係数は、五つの係数の合計である`() {
        // 架空の係数：1.0 + 0.2 + 0.05 + 0.01 - 0.005
        assertEquals("1.2550", clinic().admin.coefficient("2026-06-01", "1.0000").text("total"))
    }

    @Test
    fun `UC-008 ほかの医療機関の係数は見えない`() {
        clinic().admin.coefficient("2026-06-01", "1.0000")
        assertEquals(null, clinic("別の架空病院").admin.total("2026-06-15"))
    }
}
