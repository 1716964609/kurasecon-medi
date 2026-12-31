package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.disease
import com.sunlightjetrans.kurasecon.medi.Masters.medicine
import com.sunlightjetrans.kurasecon.medi.Masters.procedure
import com.sunlightjetrans.kurasecon.medi.Masters.steps
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.common.OperationLogTable
import com.sunlightjetrans.kurasecon.medi.common.institutionTransaction
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.selectAll

class Uc004NationalMastersTest : KuraseconTest() {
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
    fun `UC-004 数量で点数が変わる行為は、きざみ値の四つの列も読み、変わると差分に出る`() {
        val admin = clinic().admin
        val select = "stepFrom stepTo stepSize stepPoints"
        Masters.confirm(admin, Masters.register(admin, "2026-06-01", "procedures" to listOf(procedure("1", more = steps(1, 5, 1, "42.5")), procedure("2"))), "2", 100)
        val found = admin.query("procedureOn", "code" to "1", "date" to "2026-06-15", select = select)
        assertEquals(listOf<String?>("1", "5", "1", "42.50"), select.split(" ").map(found::text))
        val plain = admin.query("procedureOn", "code" to "2", "date" to "2026-06-15", select = select)
        assertTrue(select.split(" ").all { plain.text(it) == null })

        val next = Masters.files("2027-06-01", "次", "procedures" to listOf(procedure("1", more = steps(1, 5, 1, "45")), procedure("2")))
        assertEquals(listOf<String?>("1"), admin.query("previewNationalMasters", "files" to next, select = preview)["differences"].texts("code"))
    }

    @Test
    fun `UC-004 A2 きざみ値の四つの列がそろわない行は、コードと理由を示して断る`() {
        val admin = clinic().admin
        fun refuse(vararg steps: Pair<String, Any?>) =
            admin.refused("importNationalMasters", "files" to Masters.files("2026-06-01", "架空", "procedures" to listOf(procedure("7", more = steps))), select = "id").reasons.single()
        assertTrue(refuse("stepFrom" to 1, "stepTo" to 5).startsWith("点数 7：きざみ値の下限値、上限値"))
        assertEquals("点数 7：きざみ値の範囲が正しくありません", refuse(*steps(5, 1, 1, "42.5")))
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
    fun `UC-004 点数、医薬品、コメント、病名を、番号でまとめて読める。準備中の版と終わった版の内容も読める`() {
        val admin = clinic().admin
        Masters.confirm(
            admin,
            Masters.register(
                admin, "2026-06-01", "procedures" to listOf(procedure("1", points = 100)), "medicines" to listOf(medicine("6", price = "10.00")),
                "comments" to listOf("8" to "架空のコメント", "9" to "架空の別のコメント").map { (code, text) -> mapOf("code" to code, "text" to text) }, "diseases" to listOf(disease("5")),
            ),
            "1", 100,
        )
        Masters.register(admin, "2027-06-01", "procedures" to listOf(procedure("1", points = 120)), "medicines" to listOf(medicine("6", price = "12.00")))
        fun read(name: String, select: String, vararg ids: Int) = admin.query(name, "ids" to ids.toList(), select = select).rows.map { row -> select.split(" ").joinToString(" ") { row.text(it)!! } }

        assertEquals(listOf("2 1 120.00 2027-06-01", "1 1 100.00 2026-06-01"), read("medicalProcedures", "id code points validFrom", 2, 1, 2), "渡した順に、1 件ずつ返す")
        assertEquals(listOf("6 10.00", "6 12.00"), read("medicines", "code price", 1, 2))
        assertEquals(listOf("9 架空の別のコメント"), read("comments", "code text", 2, 999), "ない番号は、結果に入らない")
        assertEquals(listOf("5 架空の病気5"), read("diseases", "code name", 1))
        assertEquals(emptyList(), read("medicines", "code"))
    }

    @Test
    fun `UC-004 UC-010 国の医薬品とコメントを名称で探し、見つけたコードで採用薬を登録できる`() {
        val clinic = clinic()
        val admin = clinic.admin
        val comments = listOf("8" to "架空の実施日", "9" to "別の文面").map { (code, text) -> mapOf("code" to code, "text" to text) }
        Masters.register(admin, "2026-06-01", "medicines" to listOf(medicine("61", "架空錠 100%"), medicine("62", "架空散"), medicine("63", "別の薬")), "comments" to comments)
        Masters.register(admin, "2026-07-01", "medicines" to listOf(medicine("61", "架空錠 100%"), medicine("63", "別の薬"), medicine("64", "架空の新薬")), "abolishedCodes" to listOf("62"))
        fun codes(keyword: String, vararg on: Pair<String, Any?>) = admin.query("searchNationalMedicines", "keyword" to keyword, *on, select = "code").texts("code")

        assertEquals(listOf<String?>("61", "62"), codes(" 架空 "))
        assertEquals(listOf<String?>("61", "64"), codes("架空", "on" to "2026-07-01"), "廃止された薬は出ず、新しい薬が出る")
        assertEquals(listOf<String?>("61"), codes("0%"), "記号も、ただの文字として探す")
        clinic.medicine(codes("架空錠").single()!!)
        assertEquals(listOf<String?>("8"), admin.query("searchComments", "keyword" to "実施日", select = "code").texts("code"))
        for (name in listOf("searchNationalMedicines", "searchComments")) admin.refusedQuery(name, "keyword" to " ", select = "code")
    }

    @Test
    fun `UC-004 名称で探した医薬品とコメントは、50 件まで返す`() {
        val admin = clinic().admin
        Masters.register(
            admin, "2026-06-01", "medicines" to (1..51).map { medicine("$it") }, "comments" to (1..51).map { mapOf("code" to "$it", "text" to "架空のコメント") },
        )
        for (name in listOf("searchNationalMedicines", "searchComments")) assertEquals(50, admin.query(name, "keyword" to "架空", select = "code").size())
    }

    @Test
    fun `BR-276 UC-004 差分には、名称と点数のほかに変わった項目も書き、前と後が同じ文字にならない`() {
        val admin = clinic().admin
        fun contents(isNew: Boolean) = arrayOf<Pair<String, Any?>>(
            "procedures" to listOf(
                procedure("1", more = arrayOf("sectionCode" to if (isNew) "K002" else "K001", "isDpcBundled" to if (isNew) false else null)), procedure("2", category = if (isNew) "120" else "110"),
            ),
            "medicines" to listOf(medicine("6", more = arrayOf("maxDays" to if (isNew) 14 else null, "isNarcotic" to isNew))),
            "equipment" to listOf(mapOf("code" to "7", "name" to "架空の器材", "price" to "500", "unit" to if (isNew) "個" else null)),
            "comments" to listOf(mapOf("code" to "8", "text" to "架空のコメント", "needsValue" to isNew)),
            "diseases" to listOf(disease("5", more = arrayOf("icd10Code" to if (isNew) "Z98" else "Z99")), disease("4")),
        )
        Masters.register(admin, "2026-06-01", *contents(false))
        val differences = admin.query("previewNationalMasters", "files" to Masters.files("2027-06-01", "次", *contents(true)), select = preview)["differences"].rows
        assertEquals(
            mapOf<String?, Pair<String?, String?>>(
                "1" to ("架空の行為1 100.00（点数）、区分番号：K001、DPC：なし" to "架空の行為1 100.00（点数）、区分番号：K002、DPC：出来高"),
                "2" to ("架空の行為2 100.00（点数）、診療識別：110" to "架空の行為2 100.00（点数）、診療識別：120"),
                "6" to ("架空の薬6 10.00円/錠、麻薬：いいえ、投薬日数の上限：なし" to "架空の薬6 10.00円/錠、麻薬：はい、投薬日数の上限：14 日"),
                "7" to ("架空の器材 500.00円、単位：なし" to "架空の器材 500.00円、単位：個"),
                "8" to ("架空のコメント、記入：不要" to "架空のコメント、記入：必要"),
                "5" to ("架空の病気5、ICD-10：Z99" to "架空の病気5、ICD-10：Z98"),
            ),
            differences.associate { it.text("code") to (it.text("before") to it.text("after")) },
        )
        assertEquals(setOf<String?>("変更"), differences.map { it.text("change") }.toSet())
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
