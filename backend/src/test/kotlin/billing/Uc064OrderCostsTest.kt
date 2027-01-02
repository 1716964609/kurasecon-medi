package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

/** 入院のリハビリの加算、照射、輸血の費用。点数と計算例は docs/score-references.md の第 4 節から第 6 節 */
class Uc064OrderCostsTest : KuraseconTest() {
    private fun scene() = InpatientScene(this, hasOrderCosts = true).also { at("2026-06-01T09:00") }

    /** 6 月 1 日などに入院した患者の、リハビリのオーダー */
    private inner class Training(val scene: InpatientScene, val category: String, val code: String, vararg more: Pair<String, Any?>, admittedOn: String = "2026-06-01") {
        val patient = scene.clinic.patient()
        val stay = scene.admit(patient, admittedOn)
        private val disease = scene.doctor.mutate("registerPatientDisease", "patientId" to patient, "input" to mapOf("diseaseCode" to "1", "startDate" to "2026-06-01", "scope" to "入院"), select = "disease { id }")["disease"].recordId
        val input = mapOf("diseaseCategory" to category, "patientDiseaseId" to disease, "startReason" to "発症日", "startDateForLimit" to "2026-06-01", "hasPt" to true) + more
        val order = scene.accept(scene.doctor.mutate("orderRehabilitation", "header" to scene.header(stay), "input" to input, select = "order { id }")["order"].recordId)
        private val therapist = scene.clinic.staff()

        fun train(date: String, units: Int = 3, code: String = this.code) {
            at("${date}T17:00")
            therapist.mutate(
                "recordRehabilitation", "orderId" to order,
                "input" to mapOf("startedAt" to "${date}T10:00:00+09:00", "endedAt" to "${date}T12:00:00+09:00", "content" to "架空の訓練", "procedureCode" to code, "units" to units), select = "therapistName",
            )
        }

        /** その日の、リハビリの算定単位の行 */
        fun billed(date: String): JsonNode {
            scene.import(stay, date, date)
            return scene.calendar(stay)["rows"].rows.single { row -> row["days"].rows.any { it.text("date") == date } && row["unit"].text("categoryCode") == "80" }
        }

        fun names(date: String) = billed(date)["items"].rows.map { it.text("name")!! }
        fun points(date: String) = billed(date)["unit"]["points"].asInt()
    }

    private fun acute(vararg states: Pair<String, String>) = "acutePeriods" to states.map { (state, from) -> mapOf("state" to state, "startedOn" to from) }

    /** 計算例の出典：docs/score-references.md の第 6 節 */
    @Test
    fun `BR-269 早期、初期、急性期、休日の加算を実施日ごとに判断し、同じ算定単位に同じ単位数で付ける`(): Unit = with(scene()) {
        standard(OrderCostMasters.REHABILITATION_STANDARD)
        val training = Training(this, "脳血管", "801", acute("ア" to "2026-06-01"))
        val examples = mapOf("2026-06-02" to 1200, "2026-06-04" to 1095, "2026-06-06" to 1170, "2026-06-15" to 735)
        examples.keys.forEach { training.train(it) }
        assertEquals(examples, examples.mapValues { training.points(it.key) })
        val items = training.billed("2026-06-06")["items"].rows
        val procedures = items.filter { it.text("name")!!.let { name -> "加算（" in name || "料（" in name } && "日（" !in it.text("name")!! }
        assertEquals(setOf("脳血管疾患等リハビリテーション料（Ⅰ）", "早期加算（脳血管・4～14 日）", "初期加算（脳血管）", "急性期加算（脳血管）", "休日加算（脳血管）"), procedures.map { it.text("name") }.toSet())
        assertTrue(procedures.all { it["item"].text("quantity")!!.toBigDecimal().toInt() == 3 }, "その日の単位数と同じ数量")
    }

    @Test
    fun `BR-269 起算日の種別と、急性期の対象の状態に合う選択式コメントを、年月日とともに付ける`(): Unit = with(scene()) {
        standard(OrderCostMasters.REHABILITATION_STANDARD)
        val training = Training(this, "脳血管", "801", "startReason" to "手術日", acute("ア" to "2026-06-01", "ウ" to "2026-06-06"))
        listOf("2026-06-02", "2026-06-06", "2026-06-15").forEach { training.train(it) }
        fun comments(date: String): Map<String, String?> {
            training.billed(date)
            val receipt = "rows { days { date } items { name item { commentValue commentMasterId } } }"
            val row = clerk.query("costCalendar", "id" to calendarId(training.stay), select = receipt)["rows"].rows.single { row -> row["days"].rows.any { it.text("date") == date } && row["items"].rows.any { "脳血管" in it.text("name")!! } }
            return row["items"].rows.filter { it["item"].text("commentMasterId") != null }.associate { it.text("name")!! to it["item"].text("commentValue") }
        }
        val start = "令和08年06月01日"
        assertEquals(mapOf("手術日（初期・脳血管）" to start, "手術日（急性期・脳血管）" to start, "要件ア（脳血管）" to "令和08年06月02日"), comments("2026-06-02"))
        assertEquals(
            mapOf("手術日（初期・脳血管）" to start, "手術日（急性期・脳血管）" to start, "手術日（休日・脳血管）" to start, "要件ア（脳血管）" to "令和08年06月06日", "要件ウ（脳血管）" to "令和08年06月06日"),
            comments("2026-06-06"), "状態は、実施した日ごとに書く",
        )
        assertEquals(emptyMap(), comments("2026-06-15"))
    }

    @Test
    fun `BR-260 BR-261 届出がないと、初期と急性期の加算もコメントも付けない`(): Unit = with(scene()) {
        val training = Training(this, "脳血管", "801", acute("ア" to "2026-06-01"))
        training.train("2026-06-02")
        assertEquals(listOf("脳血管疾患等リハビリテーション料（Ⅰ）", "早期加算（脳血管・1～3 日）"), training.names("2026-06-02"))
        assertEquals((245 + 60) * 3, training.points("2026-06-02"))
        assertTrue(calendar(training.stay).messages().none { "リハビリの加算" in it })
    }

    @Test
    fun `BR-269 加算の行為は疾患別の区分ごとに選び、対象の状態でない日の急性期と、疾患別でない訓練には付けない`(): Unit = with(scene()) {
        standard(OrderCostMasters.REHABILITATION_STANDARD)
        val training = Training(this, "運動器", "802", acute("イ" to "2026-06-03"))
        training.train("2026-06-02", units = 2)
        assertEquals(listOf("運動器リハビリテーション料（Ⅰ）", "早期加算（運動器・1～3 日）", "初期加算（運動器）", "発症日（初期・運動器）"), training.names("2026-06-02"))
        assertEquals((185 + 60 + 45) * 2, training.points("2026-06-02"))
        training.train("2026-06-03", code = "809")
        assertEquals(listOf("架空の疾患別ではない訓練"), training.names("2026-06-03"))
    }

    @Test
    fun `BR-269 疑義解釈 その 2 問 70③ 5 月 31 日に入院し、6 月 2 日に始めたリハビリの早期加算は、2 日が 60 点、3 日から 13 日までが 25 点`(): Unit = with(scene()) {
        val training = Training(this, "心大血管", "804", "startReason" to "急性増悪日", "startDateForLimit" to "2026-05-31", admittedOn = "2026-05-31")
        // 13 日は土曜日、14 日は日曜日で、休日の加算 25 点も付く
        val added = mapOf("2026-06-02" to 60, "2026-06-03" to 25, "2026-06-12" to 25, "2026-06-13" to 25 + 25, "2026-06-14" to 0 + 25, "2026-06-15" to 0)
        added.keys.forEach { training.train(it, units = 1) }
        assertEquals(added, added.mapValues { training.points(it.key) - 205 })
        assertEquals(listOf(true, false), listOf("2026-06-13", "2026-06-14").map { date -> training.names(date).any { it.startsWith("早期加算") } })
    }

    @Test
    fun `BR-259 BR-269 心大血管で治療開始日のほうが早いときは、治療開始日のコメントを付ける`(): Unit = with(scene()) {
        standard(OrderCostMasters.REHABILITATION_STANDARD)
        val training = Training(this, "心大血管", "804", "startDateForLimit" to "2026-05-30")
        training.train("2026-06-02", units = 1)
        assertContains(training.names("2026-06-02"), "治療開始日（初期・心大血管）")
        val late = Training(this, "心大血管", "804", "startDateForLimit" to "2026-05-20")
        late.train("2026-06-03", units = 1)
        assertContains(late.names("2026-06-03"), "発症日（初期・心大血管）")
    }

    @Test
    fun `BR-269 対応がない加算と、廃用症候群の疾患名のコメントは、推測せずに知らせる`(): Unit = with(scene()) {
        standard(OrderCostMasters.REHABILITATION_STANDARD)
        val unknown = Training(this, "呼吸器", "801")
        unknown.train("2026-06-02")
        assertEquals(listOf("脳血管疾患等リハビリテーション料（Ⅰ）"), unknown.names("2026-06-02"))
        assertContains(calendar(unknown.stay).messages("2026-06-02").joinToString(), "リハビリの加算「初期」（呼吸器）に当てはまる診療行為がありません")
        val disuse = Training(this, "廃用症候群", "803")
        disuse.train("2026-06-03")
        assertContains(disuse.names("2026-06-03"), "初期加算（廃用症候群）")
        assertContains(calendar(disuse.stay).messages("2026-06-03").joinToString(), "疾患名のコメントが必要です")
    }

    @Test
    fun `BR-178 BR-269 取り込んだ後に急性期の状態や単位数が変わると、直さずに知らせる`(): Unit = with(scene()) {
        standard(OrderCostMasters.REHABILITATION_STANDARD)
        val training = Training(this, "脳血管", "801")
        training.train("2026-06-02")
        val before = training.points("2026-06-02")
        doctor.mutate("updateRehabilitation", "orderId" to training.order, "startDate" to "2026-06-01", "input" to training.input + acute("ア" to "2026-06-01"), select = "order { id }")
        drainQueue()
        val view = calendar(training.stay)
        assertEquals(before, view.row("初期加算（脳血管）")["unit"]["points"].asInt())
        assertContains(view.messages("2026-06-02").joinToString(), "リハビリのオーダーの費用が、いまの実施の内容から求めたものと違います")
        assertEquals(before + 150, training.points("2026-06-02"))
        assertTrue(calendar(training.stay).messages("2026-06-02").none { "BR-178" in it })
    }

    /** 点数の出典：docs/score-references.md の第 4 節と第 5 節 */
    @Test
    fun `BR-179 入院の照射と輸血も、外来と同じ決まりで求め、実施していない照射は取り込まない`(): Unit = with(scene()) {
        val stay = admit(clinic.patient(), "2026-06-01")
        fun image(part: String) = doctor.mutate("orderImaging", "header" to header(stay), "input" to clinic.imagingInput(part, "架空の一般撮影装置", "imageCount" to 2), select = "order { id }")["order"].recordId
        clinic.perform(image("胸部"))
        image("腹部")
        doctor.mutate(
            "orderTransfusion", "header" to header(stay),
            "input" to mapOf("facilityMedicineId" to clinic.bloodProduct("9"), "units" to 1, "scheduledTime" to "09:00", "isBloodTypeConfirmed" to true), select = "order { id }",
        )
        import(stay, "2026-06-01", "2026-06-01")
        val view = calendar(stay)
        // 写真診断 127.5 → 128、撮影 102、電子画像管理加算 57
        assertEquals(287, view.row("撮影（単純・デジタル）")["unit"]["points"].asInt())
        assertEquals(1, view.names().count { it == "撮影（単純・デジタル）" }, "腹部は、まだ実施していない")
        assertContains(view.messages().joinToString(), "照射のオーダーに、部門の実施の記録がない")
        assertContains(view.names(), "保存血液輸血（1 回目）")
    }

    @Test
    fun `NFR-011 BR-269 ほかの医療機関からは、リハビリの費用も取り込みも見えない`(): Unit = with(scene()) {
        val training = Training(this, "脳血管", "801")
        training.train("2026-06-02")
        training.billed("2026-06-02")
        val stranger = clinic("架空の別の病院").admin
        assertEquals("NOT_FOUND", stranger.refusedQuery("costCalendar", "id" to calendarId(training.stay), select = "totalPoints").code)
    }
}
