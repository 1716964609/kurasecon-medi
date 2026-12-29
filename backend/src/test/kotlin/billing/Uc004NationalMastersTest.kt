package com.sunlightjetrans.henrypoc.billing

import com.sunlightjetrans.henrypoc.HenryTest
import com.sunlightjetrans.henrypoc.Masters
import com.sunlightjetrans.henrypoc.Masters.medicine
import com.sunlightjetrans.henrypoc.Masters.procedure
import com.sunlightjetrans.henrypoc.User
import com.sunlightjetrans.henrypoc.common.OperationLogTable
import com.sunlightjetrans.henrypoc.common.institutionTransaction
import com.sunlightjetrans.henrypoc.rows
import com.sunlightjetrans.henrypoc.text
import com.sunlightjetrans.henrypoc.texts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.selectAll

class Uc004NationalMastersTest : HenryTest() {
    private val preview = "problems differences { master code change before after }"

    private fun User.points(code: String, on: String) = query("procedureOn", "code" to code, "date" to on, select = "points").text("points")

    @Test
    fun `UC-004 点数、医薬品、器材、病名、コメントを一つの版として登録し、準備中とする`() {
        val admin = clinic().admin
        val saved = admin.mutate(
            "importNationalMasters",
            "files" to Masters.files(
                "2026-06-01", "架空の6月改定",
                "procedures" to listOf(procedure("111000001")), "medicines" to listOf(medicine("620000001")),
                "equipment" to listOf(mapOf("code" to "710000001", "name" to "架空の器材", "price" to "500")),
                "comments" to listOf(mapOf("code" to "810000001", "text" to "架空のコメント")),
                "diseases" to listOf(mapOf("code" to "1234567", "name" to "架空の病気", "icd10Code" to "A00")),
            ),
            select = "name status effectiveFrom",
        )
        assertEquals(listOf("架空の6月改定", "準備中", "2026-06-01"), listOf("name", "status", "effectiveFrom").map(saved::text))
    }

    @Test
    fun `UC-004 前の版との差分を、追加、変更、廃止に分けて見る`() {
        val admin = clinic().admin
        Masters.register(admin, "2026-06-01", "procedures" to listOf(procedure("1", points = 100), procedure("2"), procedure("3")))
        val next = Masters.files(
            "2027-06-01", "次", "procedures" to listOf(procedure("1", points = 120), procedure("2"), procedure("4")), "abolishedCodes" to listOf("3"),
        )
        val result = admin.query("previewNationalMasters", "files" to next, select = preview)
        assertEquals(0, result["problems"].size())
        assertEquals(setOf("1" to "変更", "3" to "廃止", "4" to "追加"), result["differences"].rows.map { it.text("code") to it.text("change") }.toSet())
    }

    @Test
    fun `UC-004 改定後も、以前の診療は以前の点数で計算する`() {
        val admin = clinic().admin
        Masters.confirm(admin, Masters.register(admin, "2026-06-01", "procedures" to listOf(procedure("1", points = 100))), "1", 100)
        Masters.confirm(admin, Masters.register(admin, "2027-06-01", "procedures" to listOf(procedure("1", points = 120))), "1", 120)
        assertEquals(listOf("100.00", "120.00"), listOf(admin.points("1", "2027-05-31"), admin.points("1", "2027-06-01")))
    }

    @Test
    fun `UC-004 A1 公表後に訂正があれば、同じ適用開始日で登録し直す`() {
        val admin = clinic().admin
        val first = Masters.register(admin, "2026-06-01", "procedures" to listOf(procedure("1", points = 100)))
        val again = Masters.register(admin, "2026-06-01", "procedures" to listOf(procedure("1", points = 105)))
        assertEquals(first, again)
        Masters.confirm(admin, again, "1", 105)
        assertEquals("105.00", admin.points("1", "2026-06-01"))
    }

    @Test
    fun `UC-004 A2 重複と抜けは、コードと理由を一覧にし、何も登録しない`() {
        val admin = clinic().admin
        Masters.register(admin, "2026-06-01", "procedures" to listOf(procedure("1"), procedure("2")))
        val broken = Masters.files("2027-06-01", "次", "procedures" to listOf(procedure("1"), procedure("1")))
        val refusal = admin.refused("importNationalMasters", "files" to broken, select = "id")
        assertEquals(setOf("点数 1：同じコードが 2 件以上あります", "点数 2：前の版にあるコードが抜けています"), refusal.reasons.toSet())
        assertEquals(1, admin.query("scoreTableRevisions", select = "id").size())
    }

    @Test
    fun `BR-009 同じコード・同じ変更日のものは 1 件だけとする`() {
        val admin = clinic().admin
        val twice = Masters.files("2026-06-01", "架空", "medicines" to listOf(medicine("6"), medicine("6")))
        assertRule("BR-009", admin.refused("importNationalMasters", "files" to twice, select = "id"))

        repeat(2) { Masters.register(admin, "2026-06-01", "medicines" to listOf(medicine("6"))) }
        val changes = admin.query("previewNationalMasters", "files" to Masters.files("2026-07-01", "次", "medicines" to listOf(medicine("6"))), select = preview)
        assertEquals(0, changes["differences"].size())
    }

    @Test
    fun `BR-009 マスター編集の権限を持つ人だけが更新し、だれが更新したかを記録に残す`() {
        val clinic = clinic()
        val files = Masters.files("2026-06-01", contents = arrayOf("procedures" to listOf(procedure("1"))))
        assertEquals("FORBIDDEN", clinic.staff().refused("importNationalMasters", "files" to files, select = "id").code)
        Masters.register(clinic.admin, "2026-06-01", "procedures" to listOf(procedure("1")))
        assertEquals(listOf<Long?>(clinic.admin.staffId), updatesSeenBy(clinic.admin))
    }

    /** 成功した取り込みの記録にある職員 */
    private fun updatesSeenBy(user: User): List<Long?> = institutionTransaction(user.institutionId) {
        OperationLogTable.selectAll()
            .where { (OperationLogTable.operation eq "importNationalMasters") and (OperationLogTable.isSucceeded eq true) }
            .map { it[OperationLogTable.staffId] }
    }

    @Test
    fun `UC-004 登録しただけの版は、施行日を過ぎてもまだ使われない`() {
        val admin = clinic().admin
        Masters.confirm(admin, Masters.register(admin, "2026-06-01", "procedures" to listOf(procedure("1", points = 100))), "1", 100)
        Masters.register(admin, "2026-06-10", "procedures" to listOf(procedure("1", points = 120)))
        assertEquals("100.00", admin.points("1", "2026-06-15"))
        assertTrue(admin.query("scoreTableRevisions", select = "id status").texts("status").contains("準備中"))
    }

    @Test
    fun `UC-004 国のマスターはすべての医療機関に共通だが、更新の記録はほかの医療機関から見えない`() {
        val a = clinic().admin
        val b = clinic("別の架空病院").admin
        Masters.register(a, "2026-06-01", "procedures" to listOf(procedure("1")))
        assertEquals(1, b.query("scoreTableRevisions", select = "id").size())
        assertEquals(emptyList(), updatesSeenBy(b))
    }
}
