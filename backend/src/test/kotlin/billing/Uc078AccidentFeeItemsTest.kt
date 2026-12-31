package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull
import tools.jackson.databind.JsonNode

const val FEE_ITEM = "id code name appliesTo valueType value isUpperLimit statementColumn usesTechnicalRate replacesSectionCode maxDays maxTimes validFrom validTo"

/** 労災と自賠責だけの項目。金額は、自賠責の補足文書の UC-078 の表にある値 */
object AccidentFeeItems {
    fun item(code: String, name: String, value: Int, column: String? = "診察", category: String = "11", vararg more: Pair<String, Any?>) = mapOf<String, Any?>(
        "code" to code, "name" to name, "appliesTo" to "両方", "valueType" to "金額", "value" to "$value", "statementColumn" to column, "usesTechnicalRate" to true, "categoryCode" to category,
        "basis" to "労災の手引き 2026 年 10 月版", "validFrom" to "2026-04-01",
    ) + more

    val firstVisit = item("R01", "初診料（労災・自賠責）", 3850, more = arrayOf("replacesSectionCode" to "A000"))
    val revisit = item("R02", "再診料（労災・自賠責）", 1430, category = "12", more = arrayOf("replacesSectionCode" to "A001"))
    val guidance = item("R03", "再診時療養指導管理料", 920, category = "13")
    val emergency = item("R05", "救急医療管理加算（入院）", 6900, category = "90", more = arrayOf("maxDays" to 7))
    val room = item("R06", "入院室料加算（個室）", 11000, "その他", "90", "isUpperLimit" to true)
    val meal = item("R07", "食事（Ⅰ）（労災・自賠責）", 880, "食事", "97", "replacesSectionCode" to "食事（Ⅰ）")
    val special = item("R08", "52 点", 52, "技術", "12", "valueType" to "点数") + ("name" to "外来管理加算の特例")
    val claimForm = item("R09", "療養の給付請求書取扱料", 2200, null, "80", "appliesTo" to "労災", "usesTechnicalRate" to false)
    val admission = item("R10", "初回入院時諸費用", 2000, "その他", "90", "appliesTo" to "自賠責", "usesTechnicalRate" to false, "isUpperLimit" to true, "maxTimes" to 1)

    fun register(user: User, vararg items: Map<String, Any?>): List<JsonNode> = items.map { user.mutate("registerAccidentFeeItem", "input" to it, select = FEE_ITEM) }
}

class Uc078AccidentFeeItemsTest : KuraseconTest() {
    private fun User.items(on: String) = query("accidentFeeItems", "on" to on, select = FEE_ITEM).rows.map { it.text("name") to it.text("value")!!.toBigDecimal().toInt() }

    @Test
    fun `UC-078 適用日ごとに値を分け、前の版を残す`() {
        val user = clinic().admin
        val old = AccidentFeeItems.register(user, AccidentFeeItems.firstVisit).single()
        val new = user.mutate("changeAccidentFeeItem", "id" to old.recordId, "effectiveFrom" to "2026-10-01", "input" to AccidentFeeItems.firstVisit + ("value" to "3900"), select = FEE_ITEM)
        assertEquals("2026-10-01", new.text("validFrom"))
        assertEquals(listOf<Pair<String?, Int>>("初診料（労災・自賠責）" to 3850), user.items("2026-09-30"))
        assertEquals(listOf<Pair<String?, Int>>("初診料（労災・自賠責）" to 3900), user.items("2026-10-01"))
        assertEquals(2, user.query("accidentFeeItems", "includesAll" to true, select = FEE_ITEM).rows.count())
        assertContains(user.refused("changeAccidentFeeItem", "id" to new.recordId, "effectiveFrom" to "2026-11-01", "input" to AccidentFeeItems.firstVisit + ("code" to "X"), select = "id").reasons.single(), "番号は変えられません")
    }

    @Test
    fun `UC-078 A1 A3 使用を終えられ、同じ番号の期間は重ねられない`() {
        val user = clinic().admin
        val id = AccidentFeeItems.register(user, AccidentFeeItems.guidance).single().recordId
        assertContains(user.refused("registerAccidentFeeItem", "input" to AccidentFeeItems.guidance + ("name" to "別の名前"), select = "id").reasons.joinToString(), "期間が重なります")
        user.mutate("endAccidentFeeItem", "id" to id, "lastDay" to "2026-06-30", select = "id")
        assertEquals(emptyList(), user.items("2026-07-01"))
        AccidentFeeItems.register(user, AccidentFeeItems.guidance + ("validFrom" to "2026-07-01"))
        assertEquals(1, user.items("2026-07-01").size)
    }

    @Test
    fun `BR-301 BR-304 自賠責で使う項目には欄が要り、値の種類と欄を合わせる`() {
        val clinic = clinic()
        fun refuse(item: Map<String, Any?>) = clinic.admin.refused("registerAccidentFeeItem", "input" to item, select = "id")
        assertRule("BR-304", refuse(AccidentFeeItems.guidance + ("statementColumn" to null)))
        assertRule("BR-301", refuse(AccidentFeeItems.guidance + ("statementColumn" to "技術")))
        assertRule("BR-302", refuse(AccidentFeeItems.room + ("replacesSectionCode" to "A000")))
        assertContains(clinic.doctor().refused("registerAccidentFeeItem", "input" to AccidentFeeItems.guidance, select = "id").reasons.joinToString(), "権限")
        AccidentFeeItems.register(clinic.admin, AccidentFeeItems.firstVisit)
        assertRule("BR-302", refuse(AccidentFeeItems.firstVisit + mapOf("code" to "Z1", "name" to "別の初診料")))
    }

    @Test
    fun `BR-302 BR-368 労災の会計では、初診料を金額の項目に置き換え、請求ファイルに金額を書く`(): Unit = with(AccidentScene(this)) {
        AccidentFeeItems.register(clerk, AccidentFeeItems.firstVisit, AccidentFeeItems.claimForm)
        treated(before = { session ->
            with(scene) {
                val view = accounting(session)
                assertEquals(listOf("初診料（労災・自賠責）"), view.names())
                assertEquals(0, view["totalPoints"].asInt())
                assertEquals(3850, view.items().single().text("feeAmount")!!.toBigDecimal().toInt())
                val accounting = view["accounting"].recordId
                act("addCalculationUnit", "sessionAccountingId" to accounting, "input" to mapOf("insuranceCombinationId" to combination(view["accounting"].let { patientOf(session) }), "items" to listOf(mapOf("accidentFeeCode" to "R09"))))
                act("addCalculationUnit", "sessionAccountingId" to accounting, "input" to mapOf("insuranceCombinationId" to combination(patientOf(session)), "items" to listOf(mapOf("procedureCode" to "6"))))
                assertEquals(0, accounting(session)["insuranceAmount"].asInt())
            }
        })
        val records = records(make().single())
        // 70 点 × 12 円と、3,850 円、2,200 円
        assertEquals(listOf("70", "840", "6050", "", "", "6890"), records.single { it[0] == "RR" }.subList(16, 22))
        assertEquals(listOf("RI", "11", "R01", "", "", "3850", "1"), records.first { it[0] == "RI" }.take(7))
        assertEquals("6890", records.last()[10])
    }

    private fun AccidentScene.patientOf(session: Long) = clerk.query("sessionAccounting", "sessionId" to session, select = "patient { id }")["patient"].recordId

    @Test
    fun `BR-302 労災から健康保険に戻すと、元の点数に戻る。加算は置き換えない`(): Unit = with(AccidentScene(this)) {
        AccidentFeeItems.register(clerk, AccidentFeeItems.firstVisit)
        val patient = scene.clinic.patient(birthDate = "2023-01-01")
        insurance(patient)
        val session = claims.visit(patient)
        val before = scene.accounting(session)
        with(scene) {
            assertEquals(listOf("架空の初診料", "架空の乳幼児加算"), before.names())
            assertEquals(130, before["totalPoints"].asInt())
            val replaced = toAccident(session, patient)
            assertEquals(listOf("初診料（労災・自賠責）", "架空の乳幼児加算"), replaced.names())
            assertEquals(30, replaced["totalPoints"].asInt())
            val old = before["units"].rows.first()["unit"]["insuranceCombinationId"].asLong()
            replaced["units"].rows.forEach { act("updateCalculationUnit", "calculationUnitId" to it["unit"].recordId, "input" to mapOf("insuranceCombinationId" to old)) }
            assertEquals(130, accounting(session)["totalPoints"].asInt())
            assertEquals(before["insuranceAmount"].asInt(), accounting(session)["insuranceAmount"].asInt())
            assertNull(accounting(session).items().first().text("feeAmount"))
        }
    }

    @Test
    fun `BR-303 労災か自賠責だけの項目を、ほかの保険で算定すると赤い問題になる`(): Unit = with(AccidentScene(this)) {
        AccidentFeeItems.register(clerk, AccidentFeeItems.claimForm, AccidentFeeItems.admission)
        val patient = scene.clinic.patient()
        insurance(patient)
        val session = claims.visit(patient)
        val accounting = scene.accounting(session)["accounting"].recordId
        with(scene) {
            val insured = act("addCalculationUnit", "sessionAccountingId" to accounting, "input" to mapOf("items" to listOf(mapOf("accidentFeeCode" to "R09"))))
            assertContains(insured.messages("赤").joinToString(), "労災の会計だけ")
            fun add(price: Int?) = mapOf("insuranceCombinationId" to combination(patient), "items" to listOf(mapOf("accidentFeeCode" to "R10", "unitPrice" to price?.toString())))
            assertContains(refuse("addCalculationUnit", "sessionAccountingId" to accounting, "input" to add(null)).reasons.joinToString(), "実際の額を入力")
            assertRule("BR-301", refuse("addCalculationUnit", "sessionAccountingId" to accounting, "input" to add(2001)))
            assertContains(act("addCalculationUnit", "sessionAccountingId" to accounting, "input" to add(1500)).messages("赤").joinToString(), "自賠責の会計だけ")
        }
    }

    @Test
    fun `BR-301 点数の項目は点数に足し、回数の上限を超えると黄の問題になる`(): Unit = with(AccidentScene(this)) {
        AccidentFeeItems.register(clerk, AccidentFeeItems.special + ("maxTimes" to 1))
        val patient = scene.clinic.patient()
        insurance(patient)
        val session = claims.visit(patient)
        toAccident(session, patient)
        val accounting = scene.accounting(session)["accounting"].recordId
        val unit = mapOf("insuranceCombinationId" to combination(patient), "items" to listOf(mapOf("accidentFeeCode" to "R08")))
        with(scene) {
            val once = act("addCalculationUnit", "sessionAccountingId" to accounting, "input" to unit)
            assertEquals(152, once["totalPoints"].asInt())
            assertEquals(emptyList(), once.messages("黄").filter { "回まで" in it })
            assertContains(act("addCalculationUnit", "sessionAccountingId" to accounting, "input" to unit + ("times" to 2)).messages("黄").joinToString(), "1 回まで")
        }
    }

    @Test
    fun `UC-078 A2 適用開始日の後に計算した労災の会計だけを一覧にする`(): Unit = with(AccidentScene(this)) {
        val patient = scene.clinic.patient()
        insurance(patient)
        val session = claims.visit(patient)
        claims.visit(scene.clinic.patient("架空 次郎"))
        fun listed(since: String) = clerk.query("accidentAccountingsToRecalculate", "since" to since, select = "sessionAccountingId").rows.map { it["sessionAccountingId"].asLong() }
        assertEquals(emptyList(), listed("2026-06-01"))
        val accounting = toAccident(session, patient)["accounting"].recordId
        assertEquals(listOf(accounting), listed("2026-06-01"))
        assertEquals(emptyList(), listed("2026-07-01"))
    }

    @Test
    fun `BR-302 入院の食事も置き換えて合計に入れ、日数の上限を超えた日を黄の問題にする`(): Unit = with(InpatientScene(this)) {
        AccidentFeeItems.register(clerk, AccidentFeeItems.meal, AccidentFeeItems.emergency + ("maxDays" to 2))
        standard("食")
        fees()
        at("2026-06-15T10:00")
        val patient = clinic.patient().also { clinic.insurance(it) }
        val stay = admit(patient, "2026-06-15")
        clerk.mutate("registerAccidentInsurance", "patientId" to patient, "input" to mapOf("kind" to "短期給付"), select = "id")
        insure(stay, patient, "労災", "2026-06-15")
        accept(meal(stay))
        at("2026-06-18T10:00")
        import(stay, "2026-06-15", "2026-06-17")
        val meals = calendar(stay)["rows"].rows.filter { it["unit"].text("categoryCode") == "97" }.flatMap { it["items"].rows }
        assertEquals(setOf("食事（Ⅰ）（労災・自賠責）"), meals.map { it.text("name") }.toSet())
        val dates = listOf("2026-06-15", "2026-06-16", "2026-06-17")
        val input = mapOf("items" to listOf(mapOf("accidentFeeCode" to "R05")))
        clerk.mutate("addCalendarUnit", "calendarId" to calendarId(stay), "dates" to dates, "input" to input, select = "totalPoints")
        val view = clerk.query("costCalendar", "id" to calendarId(stay), select = "problems { message serviceDate } charges { medicalCost mealCost insuranceAmount }")
        assertEquals(listOf("2026-06-17"), view["problems"].rows.filter { "2 日まで" in it.text("message")!! }.map { it.text("serviceDate") })
        val charge = view["charges"].rows.single()
        // 入院料 1,000 点の 1.3 倍を 12 円で 3 日と、6,900 円の 3 日
        assertEquals(67500, charge.text("medicalCost")!!.toBigDecimal().toInt())
        assertEquals(0, charge.text("mealCost")!!.toBigDecimal().toInt() % 880)
        assertEquals(0, charge.text("insuranceAmount")!!.toBigDecimal().toInt())
    }
}
