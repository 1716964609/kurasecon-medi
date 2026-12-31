package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMaster
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterPointType
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

/** 照射と輸血の費用。点数と計算例は docs/score-references.md の第 2、4、5 節。薬価と容量は架空の値 */
class Uc058OrderCostsTest : KuraseconTest() {
    private val xray = "架空の一般撮影装置"

    private fun scene(extraRules: (Long) -> List<Map<String, Any?>> = { emptyList() }) = OutpatientScene(this, hasOrderCosts = true, extraRules = extraRules)

    private fun OutpatientScene.image(session: Long, part: String = "胸部", device: String = xray, vararg more: Pair<String, Any?>, performs: Boolean = true): Long {
        val order = doctor.mutate("orderImaging", "header" to mapOf("sessionId" to session), "input" to clinic.imagingInput(part, device, *more), select = "order { id }")["order"].recordId
        return order.also { if (performs) clinic.perform(it) }
    }

    private fun OutpatientScene.device(name: String, method: String, performance: String, notation: String? = "架空の届出"): String = name.also {
        val input = mapOf("name" to name, "method" to method, "performance" to performance, "isDigital" to true, "facilityNotation" to notation)
        clerk.mutate("registerImagingDevice", "input" to input, select = "id")
    }

    private fun OutpatientScene.standard(notation: String = "架空の届出") = clerk.mutate(
        "registerAcceptedStandard", "input" to mapOf("name" to notation, "notation" to notation, "acceptanceNumber" to "架空1", "acceptedOn" to "2026-03-20", "validFrom" to "2026-04-01"), select = "id",
    )

    private fun OutpatientScene.transfuse(session: Long, product: Long, units: Int, time: String = "11:00", vararg more: Pair<String, Any?>): Long = doctor.mutate(
        "orderTransfusion", "header" to mapOf("sessionId" to session, "acceptsWarnings" to true),
        "input" to mapOf("facilityMedicineId" to product, "units" to units, "scheduledTime" to time, "isBloodTypeConfirmed" to true) + more, select = "order { id }",
    )["order"].recordId

    /** オーダーから取り込んだ、診療行為の点数 */
    private fun OutpatientScene.points(view: JsonNode, order: Long): Int =
        view["units"].rows.filter { it.text("orderId") == "$order" && it["items"].rows.none { item -> item.text("name")!!.startsWith("架空の薬") } }.sumOf { it.text("totalPoints")!!.toInt() }

    private fun OutpatientScene.points(session: Long, order: Long): Int = points(accounting(session), order)

    @Test
    fun `UC-058 きざみ値のある行為は、数量に応じて点数が変わり、上限で止まり、端数は最後に四捨五入する`() {
        val procedure = MedicalProcedureMaster(
            id = 1, code = "1", name = "架空の撮影", points = "85".toBigDecimal(), categoryCode = "700", pointType = MedicalProcedureMasterPointType.点数, validFrom = LocalDate.of(2026, 6, 1),
            stepFrom = 1, stepTo = 5, stepSize = 1, stepPoints = "42.5".toBigDecimal(),
        )
        val calculator = PointCalculator(ItemMasters(mapOf(1L to procedure), emptyMap(), emptyMap(), emptyMap(), emptyMap(), emptyMap()), emptyMap())
        fun points(quantity: Int, rate: Int? = null): Int {
            val unit = CalculationUnit(1, null, null, 0, null, "70", CalculationUnitClaimType.自動, false, null, 1, 0)
            val item = CalculationItem(1, 1, 1, quantity = quantity.toBigDecimal(), isBroughtIn = false, origin = CalculationItemOrigin.取り込み, ratePercent = rate)
            return calculator.pointsOf(listOf(UnitWithItems(unit, listOf(item)))).getValue(1)
        }
        assertEquals(listOf(85, 128, 170, 255, 255), listOf(1, 2, 3, 5, 7).map { points(it) })
        assertEquals(64, points(2, rate = 50), "127.5 点の半分を、最後に 1 回だけ四捨五入する")
        assertEquals(listOf(1, 5), listOf(true, false).map { PastCalculations.countOf("5".toBigDecimal(), 1, isStepped = it) }, "枚数は、算定の回数ではない")
    }

    @Test
    fun `BR-266 単純撮影は、写真診断、撮影、電子画像管理加算を一つの算定単位にし、枚数で点数が変わる`(): Unit = with(scene()) {
        val examples = listOf(Triple("胸部", 2, emptyArray()), Triple("頭部", 3, emptyArray()), Triple("膝関節", 4, arrayOf<Pair<String, Any?>>("laterality" to "両側")))
        val points = examples.map { (part, images, more) ->
            val session = visit(clinic.patient())
            val order = image(session, part, xray, "imageCount" to images, *more)
            finish(session)
            val view = accounting(session)
            assertEquals(1, view["units"].rows.count { it.text("orderId") == "$order" }, "一つの算定単位にする")
            points(view, order)
        }
        assertEquals(listOf(287, 363, 335), points)
    }

    @Test
    fun `BR-266 同じ日に同じ部位を同じ方法で撮った分は、オーダーが違っても枚数をまとめる`(): Unit = with(scene()) {
        val session = visit(clinic.patient())
        val first = image(session, "胸部", xray, "imageCount" to 1)
        // 胸部と胸椎は、同一の部位とみなす
        val second = image(session, "胸椎", xray, "imageCount" to 1)
        val (right, left) = listOf("右", "左").map { image(session, "膝関節", xray, "imageCount" to 1, "laterality" to it) }
        finish(session)
        val view = accounting(session)
        assertEquals(listOf(287, 0), listOf(first, second).map { points(view, it) })
        assertTrue(view.messages("青").any { "胸椎" in it && "枚数をまとめて" in it })
        assertEquals(listOf(43 + 68 + 57, 43 + 68 + 57), listOf(right, left).map { points(view, it) }, "右と左の別々のオーダーは、別の部位とする")
    }

    @Test
    fun `BR-266 取り込んだ後に同じ部位を撮り足すと、取り込み直すように知らせる`(): Unit = with(scene()) {
        val session = visit(clinic.patient())
        val first = image(session, "胸部", xray, "imageCount" to 1)
        val second = image(session, "胸部", xray, "imageCount" to 1, performs = false)
        finish(session)
        val view = accounting(session)
        assertFalse(view.messages("黄").any { "取り込み直すか" in it })
        clinic.perform(second)
        val added = handle(view, second, "会計に取り込む")
        assertEquals(1, added.messages("黄").count { "取り込み直すか" in it && "$first" in it })
        val again = handle(view, first, "初期化して取り込み直す")
        assertEquals(287, points(again, first))
        assertFalse(again.messages("黄").any { "取り込み直すか" in it })
    }

    @Test
    fun `BR-266 同じ部位の 2 種類目の撮影は、写真診断を半分にし、電子画像管理加算を付けない。割合は職員が外せる`(): Unit = with(scene()) {
        val session = visit(clinic.patient())
        val main = image(session, "胸部", xray, "imageCount" to 2)
        val other = image(session, "胸部", "架空の断層撮影装置", "imageCount" to 4)
        finish(session)
        val view = accounting(session)
        assertEquals(listOf(287, 96 / 2 + 270), listOf(main, other).map { points(view, it) }, "特殊撮影は、枚数によらず一連で 1 回")
        assertTrue(view.messages("青").any { "割合を外してください" in it })
        val full = act("updateCalculationItem", "calculationItemId" to view.itemId("写真診断（特殊）"), "removesRate" to true)
        assertEquals(96 + 270, points(full, other))
    }

    @Test
    fun `BR-266 造影剤使用撮影には注入の手技が付き、造影剤の薬剤料は確かめるように知らせる`(): Unit = with(scene()) {
        val session = visit(clinic.patient())
        val contrast = arrayOf<Pair<String, Any?>>("imageCount" to 1, "contrastMethod" to "注腸", "contrastMedicineId" to clinic.medicine("9", "架空の造影剤", unit = "mL"), "contrastQuantity" to "100")
        val order = image(session, "腹部", "架空の造影撮影装置", *contrast)
        finish(session)
        val view = accounting(session)
        assertEquals(72 + 154 + 66 + 360, points(view, order))
        assertTrue(view.messages("黄").any { "造影剤の薬剤料" in it })
    }

    @Test
    fun `BR-266 透視は 1 回で算定し、補助として行ったかを確かめるように知らせる`(): Unit = with(scene()) {
        val session = visit(clinic.patient())
        val order = image(session, "腹部", "架空の透視装置")
        finish(session)
        val view = accounting(session)
        assertEquals(110, points(view, order))
        assertTrue(view.messages("青").any { "補助として行った透視" in it })
    }

    @Test
    fun `BR-266 部門で実施済みの照射だけを算定し、未実施は未取込のまま示す`(): Unit = with(scene()) {
        val session = visit(clinic.patient())
        val order = image(session, "胸部", xray, "imageCount" to 2, performs = false)
        finish(session)
        val view = accounting(session)
        assertEquals("$order" to true, view["unimportedOrders"].rows.single().let { it.text("orderId") to ("部門の実施の記録がありません" in it.text("reason")!!) })
        assertContains(refuse("handleOrderCost", "sessionAccountingId" to view["accounting"].recordId, "orderId" to order, "resolution" to "会計に取り込む").reasons.single(), "部門の実施の記録がありません")
        clinic.perform(order)
        assertEquals(287, points(handle(view, order, "会計に取り込む"), order))
    }

    @Test
    fun `BR-267 CT は、月の 1 回目に断層診断が付き、2 回目からは CT と MRI を合わせて撮影が 100 分の 80 になる`(): Unit = with(scene()) {
        standard()
        val ct = device("架空の 16 列 CT", "CT", "16 列以上 64 列未満")
        val mri = device("架空の 1.5 テスラ MRI", "MRI", "1.5 テスラ以上 3 テスラ未満")
        val patient = clinic.patient()
        at("2026-06-10T10:00")
        val first = visit(patient, "2026-06-10T10:00:00+09:00").let { it to image(it, "胸部", ct) }
        finish(first.first)
        at("2026-06-15T10:00")
        val session = visit(patient)
        val second = image(session, "頭部", ct, "contrastMedicineId" to clinic.medicine("9", "架空の造影剤", unit = "mL"), "contrastQuantity" to "100")
        val third = image(session, "頭部", mri)
        finish(session)
        assertEquals(1470, points(first.first, first.second))
        assertEquals(listOf(1340, 1330 * 8 / 10 + 120), listOf(second, third).map { points(session, it) })
        // 月が変われば、また 1 回目になる
        at("2026-07-01T10:00")
        val july = visit(patient, "2026-07-01T10:00:00+09:00")
        val fourth = image(july, "頭部", mri)
        finish(july)
        assertEquals(1900, points(july, fourth))
    }

    @Test
    fun `BR-267 入院中に撮った CT も、同じ月の回数に数える`(): Unit = with(scene()) {
        val patient = clinic.patient()
        at("2026-06-02T10:00")
        val stay = clinic.admit(patient, doctor, "2026-06-02")
        clinic.perform(doctor.mutate("orderImaging", "header" to mapOf("hospitalizationId" to stay), "input" to clinic.imagingInput(), select = "order { id }")["order"].recordId)
        clerk.mutate("completeDischarge", "hospitalizationId" to stay, "dischargeDestination" to "家庭", select = "hospitalization { id }")
        at("2026-06-15T10:00")
        val session = visit(patient)
        val order = image(session, "胸部", "架空の CT 装置")
        finish(session)
        assertEquals(560 * 8 / 10 + 120, points(session, order))
    }

    @Test
    fun `BR-267 UC-058 A2 装置の性能に必要な届出がなければ算定せず、黄で知らせる`(): Unit = with(scene()) {
        val session = visit(clinic.patient())
        val order = image(session, "胸部", device("架空の 16 列 CT", "CT", "16 列以上 64 列未満"))
        finish(session)
        val view = accounting(session)
        assertEquals(0, points(view, order))
        assertTrue(view.messages("黄").any { "必要な届出（架空の届出）がない" in it })
        standard()
        assertEquals(1470, points(handle(view, order, "初期化して取り込み直す"), order))
    }

    @Test
    fun `UC-058 6 歳未満の撮影では、年齢の加算を確かめるように知らせる`(): Unit = with(scene()) {
        val session = visit(clinic.patient(birthDate = "2022-04-01"))
        image(session, "胸部", xray, "imageCount" to 1)
        finish(session)
        assertTrue(accounting(session).messages("黄").any { "6 歳未満の撮影の加算" in it })
    }

    @Test
    fun `BR-268 輸血は、注入した量と原材料の量の少ないほうを 200 mL ごとに数え、製剤の薬価を別に加える`(): Unit = with(scene()) {
        val points = listOf(30 to 200, 230 to 200, 280 to 400).mapIndexed { i, (volume, source) ->
            val session = visit(clinic.patient())
            val order = transfuse(session, clinic.bloodProduct("${i + 1}", "架空の製剤$i", volume = volume, source = source), 1)
            finish(session)
            val view = accounting(session)
            assertEquals("$order", view.unit("架空の薬${i + 1}").text("orderId"), "製剤の薬価")
            assertTrue(view.messages("青").any { "交叉試験" in it })
            points(view, order)
        }
        assertEquals(listOf(450, 450, 800), points)
    }

    @Test
    fun `BR-268 同じ日の輸血は量を合わせ、7 日以内に続けた輸血は 2 回目以降として数える`(): Unit = with(scene()) {
        val product = clinic.bloodProduct("1", unitsPerBag = 2, volume = 280, source = 400)
        val patient = clinic.patient()
        val session = visit(patient)
        val both = transfuse(session, product, 4)
        finish(session)
        assertEquals(1150, points(session, both))
        fun next(day: String): Int {
            at("${day}T10:00")
            val later = visit(patient, "${day}T10:00:00+09:00")
            return transfuse(later, product, 2).let { order -> finish(later).let { points(later, order) } }
        }
        assertEquals(700, next("2026-06-16"))
        assertEquals(700, next("2026-06-23"), "前の輸血から 7 日以内")
        assertEquals(800, next("2026-07-01"), "8 日たてば、新しい一連の輸血になる")
        val other = visit(clinic.patient(), "2026-07-01T10:00:00+09:00")
        val (first, second) = listOf("12:00", "11:00").map { transfuse(other, product, 2, it) }
        finish(other)
        assertEquals(listOf(0, 1150), listOf(first, second).map { points(other, it) }, "二つのオーダーの量を、早いほうに合わせる")
    }

    @Test
    fun `BR-268 血漿の製剤は薬価だけを付け、注射の手技を足すように知らせる`(): Unit = with(scene()) {
        val session = visit(clinic.patient())
        val order = transfuse(session, clinic.bloodProduct("1", "架空の血漿製剤", kind = "血漿"), 1)
        finish(session)
        val view = accounting(session)
        assertEquals(0, points(view, order))
        assertEquals("33", view.unit("架空の薬1")["unit"].text("categoryCode"))
        assertTrue(view.messages("黄").any { "注射の手技を足してください" in it })
    }

    @Test
    fun `BR-268 輸血の説明の文書がなければ黄で知らせる`(): Unit = with(scene()) {
        val patient = clinic.patient()
        val product = clinic.bloodProduct("1")
        fun warns(day: String, vararg more: Pair<String, Any?>): Boolean {
            at("${day}T10:00")
            val session = visit(patient, "${day}T10:00:00+09:00")
            transfuse(session, product, 1, "11:00", *more)
            finish(session)
            return accounting(session).messages("黄").any { "説明の文書" in it }
        }
        assertTrue(warns("2026-06-15"))
        val key = doctor.upload("架空の同意書".toByteArray(), "application/pdf").second.text("key")
        val file = doctor.mutate("savePatientFile", "patientId" to patient, "storageKey" to key, "input" to mapOf("title" to "架空の輸血同意書"), select = "id").recordId
        assertFalse(warns("2026-06-16", "consentFileId" to file))
        assertFalse(warns("2026-06-17"), "説明は、一連の輸血につき 1 回でよい")
    }

    @Test
    fun `BR-268 乳幼児加算と輸血管理料は、算定ルールで自動で付く`(): Unit = with(
        scene {
            listOf(
                OutpatientScene.rule(it, "503", "加算", "requirement" to "実施=輸血", "relatedProcedureCode" to "501", "ageTo" to 5),
                OutpatientScene.rule(it, "504", "加算", "requirement" to "実施=輸血\n施設基準=架空の届出"), OutpatientScene.rule(it, "504", "算定回数", "unit" to "月", "maxCount" to 1),
            )
        },
    ) {
        standard()
        val product = clinic.bloodProduct("1")
        fun names(birthDate: String): List<String> {
            val session = visit(clinic.patient(birthDate = birthDate))
            transfuse(session, product, 1)
            finish(session)
            return accounting(session).names()
        }
        assertTrue(names("2022-04-01").containsAll(listOf("輸血の乳幼児加算", "輸血管理料Ⅱ")))
        assertFalse("輸血の乳幼児加算" in names("1980-04-01"))
    }

    @Test
    fun `NFR-011 UC-058 ほかの医療機関の照射は、同じ月の回数に数えない`(): Unit = with(scene()) {
        val other = clinic("別の架空病院")
        val stranger = other.doctor()
        val theirs = other.session(other.patient(), stranger)
        stranger.mutate("openOutpatientRecord", "sessionId" to theirs, select = "session { id }")
        other.perform(stranger.mutate("orderImaging", "header" to mapOf("sessionId" to theirs), "input" to other.imagingInput(), select = "order { id }")["order"].recordId)
        val session = visit(clinic.patient())
        val order = image(session, "胸部", "架空の CT 装置")
        finish(session)
        assertEquals(560 + 450 + 120, points(session, order))
        assertEquals("NOT_FOUND", stranger.refusedQuery("sessionAccounting", "sessionId" to session, select = ACCOUNTING).code)
    }
}
