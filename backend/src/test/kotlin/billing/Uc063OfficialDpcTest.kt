package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.TestApp
import com.sunlightjetrans.kurasecon.medi.demo.DemoApi
import com.sunlightjetrans.kurasecon.medi.demo.DemoDpc
import com.sunlightjetrans.kurasecon.medi.demo.Transport
import com.sunlightjetrans.kurasecon.medi.karte.SimulatedIdentityProvider
import com.sunlightjetrans.kurasecon.medi.text
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 国の DPC 電子点数表（令和 8 年度、2026-12-14 更新）から作った分類と定義表で、分類が決まるか。出典は src/demo/resources/dpc/SOURCES.md */
class Uc063OfficialDpcTest : KuraseconTest() {
    private val from = LocalDate.parse("2026-06-01")
    private val classifications by lazy {
        DemoDpc.classifications.groupBy({ (it["code"] as String).take(6) }) { row ->
            fun number(name: String) = row[name] as Int
            DpcClassification(
                code = row["code"] as String, diseaseName = row["diseaseName"] as String, day1 = number("day1"), day2 = number("day2"), day3 = number("day3"),
                points1 = number("points1"), points2 = number("points2"), points3 = number("points3"), effectiveFrom = from,
                treatmentValues = row["treatmentValues"] as String?, isFeeForService = row["isFeeForService"] as Boolean,
            )
        }
    }
    private val definitions by lazy {
        DemoDpc.definitionRows.filter { it["kind"] != "ICD" }.groupBy({ it["majorCode"] as String }) { row ->
            fun text(name: String) = row[name] as String
            DpcDefinition(
                majorCode = text("majorCode"), kind = DpcDefinitionKind.valueOf(text("kind")), code = text("code"), name = text("name"), branchFlag = text("branchFlag"), effectiveFrom = from,
                priority = row["priority"] as Int?, rule = row["rule"] as String?, note = row["note"] as String?,
            )
        }
    }

    private fun candidates(major: String, age: Int?, vararg treatments: DpcTreatment, comorbidities: List<DpcComorbidity> = emptyList()) =
        DpcClassifier(classifications.getValue(major), definitions[major].orEmpty(), treatments.toList(), comorbidities, age).candidates()

    private fun codes(major: String, age: Int?, vararg treatments: DpcTreatment, comorbidities: List<DpcComorbidity> = emptyList()) = candidates(major, age, *treatments, comorbidities = comorbidities).map { it.classification.code }

    private fun surgery(section: String) = DpcTreatment("手術 $section", setOf(section), "500", false)
    private fun treatment(section: String) = DpcTreatment("処置 $section", setOf(section), "400", false)
    private fun medicine(listCode: String) = DpcTreatment("薬 $listCode", setOf(listCode), "300", true, listCode)

    @Test
    fun `BR-174 UC-063 大腿骨の骨折は、行った手術の中で、国の優先の順が先のものに決まる`() {
        assertEquals(listOf("160800xx99xxx0", "160800xx99xxx1"), codes("160800", 80), "転院かどうかは、医師が判断する")
        assertTrue(candidates("160800", 80).all { "転院" in it.judgements.single() })
        assertEquals(listOf("160800xx02xxxx"), codes("160800", 80, surgery("K0811")))
        assertEquals(listOf("160800xx01xxxx"), codes("160800", 80, surgery("K046-21")))
        assertEquals(listOf("160800xx97xxxx"), codes("160800", 80, surgery("K0485")))
        assertEquals(listOf("160800xx01xxxx"), codes("160800", 80, surgery("K0811"), surgery("K046-21"), surgery("K0485")))
    }

    @Test
    fun `BR-174 UC-063 手術・処置等１のいくつかの値を、国が一つの分類にまとめたときは、どの値でもその分類になる`() {
        assertEquals("01", classifications.getValue("050030").single { it.code == "050030xx03000x" }.treatmentValues)
        assertEquals(listOf("050030xx03000x"), codes("050030", 60, surgery("K5491")))
        val first = definitions.getValue("050030").first { it.kind == DpcDefinitionKind.`手術・処置等１` && it.branchFlag == "1" && it.rule == null && "+" !in it.code }
        assertEquals(listOf("050030xx03000x"), codes("050030", 60, surgery("K5491"), treatment(first.code)))
    }

    @Test
    fun `BR-174 UC-063 肺炎は、年齢で分かれ、市中肺炎かどうかと重症度は医師が判断する`() {
        assertEquals(listOf("0400801099x0xx"), codes("040080", 0))
        assertEquals(listOf("0400801199x0xx"), codes("040080", 14))
        val adult = candidates("040080", 15)
        assertContains(adult.map { it.classification.code }, "0400800x99x0xx")
        assertTrue(adult.filter { it.classification.code.startsWith("0400802") }.let { rows -> rows.isNotEmpty() && rows.all { it.classification.code[7] == '2' && it.judgements.any { text -> "市中肺炎" in text } && it.judgements.any { text -> "A-DROP" in text } } })
        assertTrue(codes("040080", 75).any { it.startsWith("04008024") })
    }

    @Test
    fun `BR-174 UC-063 使った薬は、薬価基準のコードで見分ける`() {
        assertEquals(listOf("010010xx9900xx"), codes("010010", 50))
        assertEquals(listOf("010010xx9909xx"), codes("010010", 50, medicine("4291413A1022")))
        assertEquals(listOf("010010xx990Axx"), codes("010010", 50, medicine("4291413A1022"), medicine("4219404D1020")).filter { "990A" in it }, "優先の順は、大きいほうが先")
    }

    @Test
    fun `BR-526 UC-063 疑義解釈 その 2 DPC 問 3-3-9 後発医薬品を使っても、先発医薬品と同じ分岐になる`() {
        val (brand, generic) = listOf("4229401D1020", "4229401D1046").map { codes("040040", 60, medicine(it)) }
        assertTrue(brand.isNotEmpty() && brand != codes("040040", 60))
        assertEquals(brand, generic)
    }

    @Test
    fun `BR-174 UC-063 リポソームの製剤は、同じ成分のほかの製剤と分ける`() {
        val flag = definitions.getValue("120010").single { it.code == "0101" }.branchFlag
        fun branches(code: String) = candidates("120010", 60, medicine(code)).map { row -> row.branches.single { it.label == "手術・処置等２" }.value }.toSet()
        assertEquals(setOf(flag), branches("4235402A1025"))
        assertTrue(flag !in branches("4235402A3028"))
    }

    @Test
    fun `UC-063 どの疾病も、手術と処置がなければ、どの年齢でも分類の候補がある`() {
        val missing = classifications.keys.flatMap { major -> listOf(0, 1, 10, 40, 70, 90).filter { codes(major, it).isEmpty() }.map { age -> "$major $age 歳" } }
        assertEquals(emptyList<String>(), missing)
    }

    @Test
    fun `UC-063 どの手術の定義も、その手術を行えば、その値か、さらに優先する値の分類になる`() {
        val wrong = definitions.values.flatten().filter { it.kind == DpcDefinitionKind.手術 && it.rule == null && it.note == null }.filter { row ->
            val parts = row.code.split("+").map(::surgery).toTypedArray()
            val found = candidates(row.majorCode, null, *parts)
            val isUsed = classifications.getValue(row.majorCode).any { it.code.substring(8, 10) == row.branchFlag }
            isUsed && found.none { it.classification.code.substring(8, 10).let { value -> value == row.branchFlag || value == "xx" } } && parts.size == 1
        }
        assertEquals(emptyList<String>(), wrong.map { "${it.majorCode} ${it.code} ${it.branchFlag}" })
    }

    @Test
    fun `BR-175 UC-063 国の分類を全件取り込み、医科点数表で算定する分類を選ぶと、出来高に切り替わる`(): Unit = with(DpcScene(this)) {
        val token = guest.mutate("login", "email" to clerk.email, "password" to clerk.password, "otp" to SimulatedIdentityProvider.currentOtp(clerk.otpSecret), select = "accessToken").text("accessToken")
        DemoDpc.register(DemoApi(Transport(TestApp::sendWith), token, clerk.institutionId), "2026-06-01")
        val patient = clinic.patient()
        val stay = admit(patient)
        val main = "医療資源を最も投入"
        val id = disease(patient, "8", main)
        assertEquals(listOf<String?>("010010xx9900xx"), show(stay).codes())
        val decided = decide(stay)
        assertEquals("09", decided["coding"].text("feeForServiceReason"))
        assertEquals("0", decided.months().single()[4])
        changeRole(id, "9", main)
        assertEquals(listOf<String?>("160800xx99xxx0", "160800xx99xxx1"), show(stay).codes())
        assertEquals(null, decide(stay, "160800xx99xxx0")["coding"].text("feeForServiceReason"))
    }
}
