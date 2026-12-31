package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters.procedure
import com.sunlightjetrans.kurasecon.medi.karte.Accidents
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

/** 事故の外来の場面。点数は架空で、金額の項目は補足文書の UC-078 の表の値 */
class LiabilityScene(test: KuraseconTest, hasStandard: Boolean = true, extraProcedures: List<Map<String, Any?>> = emptyList()) {
    val scene = OutpatientScene(test, extraProcedures = extraProcedures)
    val clinic = scene.clinic
    val clerk = scene.clerk

    init {
        with(AccidentFeeItems) { register(clerk, firstVisit, revisit, guidance, special, room, admission) }
        if (hasStandard) LiabilityStandards.register(clerk)
    }

    val patient = clinic.patient().also { clinic.insurance(it) }
    private val registered = Accidents.register(clerk, patient)
    val accident = registered["accident"].recordId
    val combination = registered["routes"].rows.single()["route"]["insuranceCombinationId"].asLong()

    /** 自動の診察料が付かない受診 */
    fun visit(at: String = "2026-06-15T10:00:00+09:00"): Long = scene.visit(patient, at).also {
        scene.finish(it)
        clerk.mutate("changeVisitKind", "sessionAccountingId" to id(it), "visitKind" to "なし", select = "totalPoints")
    }

    fun id(session: Long) = scene.accounting(session)["accounting"].recordId
    fun add(session: Long, vararg items: Map<String, Any?>, more: Map<String, Any?> = emptyMap()): JsonNode =
        scene.act("addCalculationUnit", "sessionAccountingId" to id(session), "input" to mapOf("items" to items.toList(), "insuranceCombinationId" to combination) + more)

    fun fee(code: String, quantity: Int = 1) = mapOf("accidentFeeCode" to code, "quantity" to "$quantity")
    fun JsonNode.liability() = this["charges"].rows.single { it.text("insuranceName")!!.startsWith("自賠責") }

    /** A 技術、B 薬剤等、C 診察、D その他、合計 */
    fun JsonNode.amounts() = liability()["accident"]["amounts"].let { all -> listOf("technical", "medicine", "examination", "other", "total").map { all.text(it)!!.toBigDecimal().toInt() } }
    fun JsonNode.columns() = with(scene) { items() }.associate { it.text("name")!! to it["item"].text("statementColumn") }
}

class Uc082LiabilityOutpatientTest : KuraseconTest() {
    @BeforeTest
    fun clock() = at("2026-06-20T10:00")

    @Test
    fun `NFR-047 BR-322 検算例 1 を会計で計算する`(): Unit = with(LiabilityScene(this, extraProcedures = listOf(procedure("51", "架空の技術", 15519, "400")))) {
        val example = AccidentFeeItems.item("E1", "架空の診察の合計", 10120)
        AccidentFeeItems.register(clerk, example, AccidentFeeItems.item("E2", "架空のその他の合計", 21088, "その他", "80", "usesTechnicalRate" to false))
        val session = visit()
        add(session, mapOf("procedureCode" to "51"))
        add(session, mapOf("medicineCode" to "11", "quantity" to "14.8"), more = mapOf("categoryCode" to "21"))
        add(session, fee("E1"))
        assertEquals(listOf(223474, 1776, 12144, 21088, 258482), add(session, fee("E2")).amounts())
    }

    @Test
    fun `NFR-047 BR-301 検算例 2 の再診を会計で計算し、欄を分ける`(): Unit = with(LiabilityScene(this)) {
        val session = visit()
        add(session, fee("R02"))
        add(session, fee("R03"))
        add(session, fee("R08"))
        val view = add(session, mapOf("medicineCode" to "11", "quantity" to "3"), more = mapOf("categoryCode" to "21"))
        assertEquals(listOf(749, 360, 2820, 0, 3929), view.amounts())
        assertEquals(mapOf<String, String?>("再診料（労災・自賠責）" to "診察", "再診時療養指導管理料" to "診察", "外来管理加算の特例" to "技術", "架空の先発品" to "薬剤等"), view.columns())
        assertEquals(listOf(52, 30), listOf("technicalPoints", "medicinePoints").map { view.liability()["accident"][it].asInt() })
    }

    @Test
    fun `NFR-047 BR-321 検算例 3 の四肢の処置は、倍率を掛けた点数に単価を掛ける`(): Unit = with(LiabilityScene(this, extraProcedures = listOf(procedure("52", "架空の創傷処置", 101, "400")))) {
        val session = visit()
        add(session, fee("R02"))
        val unit = with(scene) { add(session, mapOf("procedureCode" to "52")).unit("架空の創傷処置")["unit"].recordId }
        val view = scene.act("updateCalculationUnit", "calculationUnitId" to unit, "input" to mapOf("accidentSite" to "四肢"))
        assertEquals(listOf(2189, 0, 1716, 0, 3905), view.amounts())
    }

    @Test
    fun `NFR-047 BR-323 検算例 5 は、非課税の単価で計算し、合計で 1 回だけ四捨五入する`(): Unit = with(LiabilityScene(this, hasStandard = false, extraProcedures = listOf(procedure("53", "架空の処置料", 331, "400")))) {
        clerk.mutate("updateMedicalInstitution", "input" to institutionInput("1319999999", "架空病院") + mapOf("isTaxExempt" to true), select = "id")
        LiabilityStandards.register(clerk)
        val session = visit()
        add(session, mapOf("procedureCode" to "53"))
        assertEquals(listOf(4568, 886, 0, 0, 5453), add(session, mapOf("medicineCode" to "11", "quantity" to "7.7"), more = mapOf("categoryCode" to "21")).amounts())
    }

    @Test
    fun `BR-325 BR-326 一括対応の患者負担は 0 円、窓口で全額は 1 円単位で、10 円に丸めない`(): Unit = with(LiabilityScene(this)) {
        val session = visit()
        add(session, fee("R02"))
        fun charge() = scene.accounting(session).liability().let { listOf(it.text("amount")!!.toBigDecimal().toInt(), it["burdenRate"].asInt(), it["accident"].text("payer")) }
        // 1,430 円の 1.2 倍。支払方法が決まるまでも、金額は見られる（BR-320）
        assertEquals(listOf(1716, 10, null), charge())
        Accidents.decide(clerk, accident, Accidents.route("窓口で全額"))
        drainQueue()
        assertEquals(listOf(1716, 10, "患者"), charge())
        val confirmed = clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to id(session), select = "sessionAccounting { invoice { amount } }")["sessionAccounting"]
        assertEquals(1716, confirmed["invoice"].text("amount")!!.toBigDecimal().toInt())
    }

    @Test
    fun `BR-320 支払方法が確認中の間は、赤の問題として確定させず、一括対応に決めると確定できる`(): Unit = with(LiabilityScene(this)) {
        val session = visit()
        val view = add(session, fee("R02"))
        assertTrue(with(scene) { view.messages("赤") }.any { "支払方法が決まっていません" in it })
        assertContains(clerk.refused("confirmSessionAccounting", "sessionAccountingId" to id(session), select = "difference").reasons.joinToString(), "赤")
        Accidents.lumpSum(clerk, patient, accident)
        drainQueue()
        val after = scene.accounting(session)
        assertEquals(emptyList(), with(scene) { after.messages("赤") })
        val charge = after.liability()
        assertEquals(listOf(0, "架空損害保険"), listOf(charge.text("amount")!!.toBigDecimal().toInt(), charge["accident"].text("payer")))
        assertEquals(0, clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to id(session), select = "sessionAccounting { invoice { amount } }")["sessionAccounting"]["invoice"].text("amount")!!.toBigDecimal().toInt())
    }

    @Test
    fun `UC-082 A2 BR-308 欄を選び直すと計算し直し、取り込み直しても残る`(): Unit = with(LiabilityScene(this)) {
        val session = visit()
        val view = add(session, mapOf("procedureCode" to "6"))
        assertEquals(1008, view.amounts().last())
        val item = with(scene) { view.itemId("架空の処置") }
        assertRule("BR-322", clerk.refused("changeStatementColumn", "calculationItemId" to item, "column" to "診察"))
        clerk.mutate("changeStatementColumn", "calculationItemId" to item, "column" to "薬剤等")
        val changed = add(session, fee("R02"))
        assertEquals(listOf(0, 840, 1716, 0, 2556), changed.amounts())
        assertEquals(true, with(scene) { changed.items() }.first { it.text("name") == "架空の処置" }["item"]["isColumnManual"].asBoolean())
        clerk.mutate("changeStatementColumn", "calculationItemId" to item)
        assertEquals(1008 + 1716, scene.accounting(session).amounts().last())
    }

    @Test
    fun `BR-308 欄の例外の登録を、初期値より優先する`(): Unit = with(LiabilityScene(this)) {
        val standard = clerk.query("autoLiabilityStandards", select = STANDARD).rows.single()["standard"].recordId
        clerk.mutate("setStatementColumnExceptions", "standardId" to standard, "exceptions" to listOf(mapOf("procedureCode" to "6", "statementColumn" to "薬剤等")), select = STANDARD)
        assertEquals("薬剤等", add(visit(), mapOf("procedureCode" to "6")).columns()["架空の処置"])
    }

    @Test
    fun `UC-082 事故かどうかを決めていない項目は、治療中の事故がある患者にだけ青で示す`(): Unit = with(LiabilityScene(this)) {
        fun blue(target: Long): List<String> {
            val session = scene.visit(target)
            scene.finish(session)
            return with(scene) { accounting(session).messages("青") }.filter { "交通事故" in it }
        }
        assertContains(blue(patient).single(), "架空の初診料")
        assertEquals(emptyList(), blue(clinic.patient()))
    }

    @Test
    fun `BR-303 事故の組合せでは健康保険の初診料を置き換え、協会に戻すと元に戻る`(): Unit = with(LiabilityScene(this)) {
        val session = scene.visit(patient)
        scene.finish(session)
        val unit = with(scene) { accounting(session).unit("架空の初診料")["unit"].recordId }
        val changed = scene.act("updateCalculationUnit", "calculationUnitId" to unit, "input" to mapOf("insuranceCombinationId" to combination))
        assertEquals("診察", changed.columns()["初診料（労災・自賠責）"])
        assertEquals(4620, changed.amounts().last())
        val back = scene.act("updateCalculationUnit", "calculationUnitId" to unit, "input" to mapOf("insuranceCombinationId" to clinic.combination(patient, "協会")))
        assertNull(back.columns().getValue("架空の初診料"))
        assertEquals(300, back["insuranceAmount"].asString().toBigDecimal().toInt())
    }

    @Test
    fun `BR-305 計算基準がなければ、赤の問題として示す`(): Unit = with(LiabilityScene(this, hasStandard = false)) {
        val view = add(visit(), fee("R02"))
        assertTrue(with(scene) { view.messages("赤") }.any { "計算基準が登録されていない" in it })
    }

    @Test
    fun `BR-328 累計は、受診ごとの額を合わせ、事故でない分を含めない`(): Unit = with(LiabilityScene(this)) {
        val session = visit()
        add(session, fee("R02"))
        fun total() = clerk.query("patientTrafficAccidents", "patientId" to patient, select = "calculatedTotal").rows.single().text("calculatedTotal")!!.toBigDecimal().toInt()
        assertEquals(1716, total())
        scene.act("addCalculationUnit", "sessionAccountingId" to id(session), "input" to mapOf("items" to listOf(mapOf("procedureCode" to "6")), "insuranceCombinationId" to clinic.combination(patient, "協会")))
        assertEquals(1716, total())
        val second = visit("2026-06-16T10:00:00+09:00")
        add(second, fee("R02"))
        assertEquals(1716 * 2, total())
        assertContains(clinic().admin.refusedQuery("patientTrafficAccidents", "patientId" to patient, select = "calculatedTotal").reasons.single(), "見つかりません")
    }
}
