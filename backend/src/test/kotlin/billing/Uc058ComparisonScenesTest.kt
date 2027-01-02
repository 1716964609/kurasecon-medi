package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.common.Csv
import com.sunlightjetrans.kurasecon.medi.demo.DemoMasters
import com.sunlightjetrans.kurasecon.medi.demo.DemoPrices
import com.sunlightjetrans.kurasecon.medi.demo.DemoScore
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import tools.jackson.databind.JsonNode

/**
 * ほかのレセコンと比べるための 50 場面（src/test/resources/comparison/scenes.csv）。患者は架空で、薬と点数は本物。
 * 「入れるもの」を入れて計算し、「コード」から右の列と比べる。点数表や計算を変えたときは、環境変数 KURASECON_WRITE_COMPARISON=1 で
 * 書き直し、変わった行が正しいかを、根拠の資料で確かめてからコミットする。
 */
class Uc058ComparisonScenesTest : KuraseconTest() {
    private val file = File("src/test/resources/comparison/scenes.csv")
    private val procedures = DemoScore.procedures.associateBy { it.getValue("code") as String }
    private val prices = DemoPrices.medicines.associateBy { it.getValue("code") as String }

    private class Result(val codes: String, val items: String, val points: String, val payment: String)

    @Test
    fun `UC-058 UC-064 ほかのレセコンと比べる 50 場面の、項目、点数、患者の支払い`() {
        val (header, rows) = Csv.parse(file.readText()).let { it.first() to it.drop(1) }
        val hospital = ScoreScene(this, beds = 40, includesPrices = true)
        val clinic = ScoreScene(this, beds = 0)
        val inpatient = WardScene(this)
        val results = rows.map { values ->
            val row = header.zip(values).toMap()
            val result = runCatching { if (row.getValue("退院日").isNotEmpty()) inpatient.stay(row) else (if (row["医療機関"] == "病院") hospital else clinic).visit(row) }
                .getOrElse { throw AssertionError("場面 ${row["番号"]}「${row["場面"]}」：${it.message}", it) }
            row + mapOf("コード" to result.codes, "項目と点数" to result.items, "合計点数" to result.points, "患者の支払い" to result.payment)
        }
        val text = (listOf(header) + results.map { row -> header.map(row::getValue) }).joinToString("") { line -> line.joinToString(",", postfix = "\n") { if (it.any { c -> c in ",\"\n" }) "\"${it.replace("\"", "\"\"")}\"" else it } }
        if (System.getenv("KURASECON_WRITE_COMPARISON") == "1") file.writeText(text)
        assertEquals(50, rows.size)
        assertEquals(file.readText(), text)
    }

    private fun entries(row: Map<String, String>) = row.getValue("入れるもの").split("; ").filter { it.isNotBlank() }

    private fun labelOf(code: String): String = procedures[code]?.let { "$code ${it["name"]}${if (code.startsWith("9")) "（コードは見本）" else ""}" } ?: prices.getValue(code).let { "$code ${it["name"]}" }

    /** 点数に入る項目を、算定単位ごとに書く。同じ内容の算定単位は、回数を合わせる */
    private fun describe(units: List<JsonNode>, timesOf: (JsonNode) -> Int): String =
        units.map { unit -> unit["items"].rows.filter { it.text("isExcluded") == "false" }.joinToString("＋") { it.text("name")!! } + " ${unit["unit"].text("points")}" to timesOf(unit) }
            .filterNot { it.first.startsWith(" ") }.groupBy({ it.first }, { it.second }).entries.joinToString(" | ") { (items, times) -> "$items×${times.sum()}" }

    private fun yen(text: String?) = text!!.toBigDecimal().stripTrailingZeros().toPlainString()

    // ここから、外来

    private val registered = mutableMapOf<Pair<Any, String>, Long>()

    private fun ScoreScene.drug(code: String): Long = registered.getOrPut(this to code) {
        val master = prices.getValue(code)
        clinic.medicine(code, master.getValue("name") as String, form = master.getValue("dosageForm") as String, unit = master.getValue("unit") as String)
    }

    private fun ScoreScene.visit(row: Map<String, String>): Result {
        val patient = clinic.patient(birthDate = row.getValue("生年月日"), more = arrayOf("sex" to row.getValue("性別")))
        val rate = row.getValue("負担割合").toInt()
        if (rate == 1) clinic.insurance(patient, 1, "insuranceSystem" to "後期高齢者", "insurerNumber" to "39999996") else clinic.insurance(patient, rate)
        val date = row.getValue("診療日")
        val before = row.getValue("前の受診日")
        val name = row.getValue("病名")
        // 「J00 急性鼻咽頭炎」は、ICD のコードで選ぶ。前の受診から続く病気がなければ、次の受診も初診になる
        if (name.isNotEmpty()) at("${before.ifEmpty { date }.take(10)}T09:00").also { disease(patient, if (' ' in name) name.substringBefore(' ') else DemoMasters.diseaseCode(name), isMain = true) }
        if (before.isNotEmpty()) consult(patient, before.take(10)) { if (before.endsWith("CT")) ct(it) }
        val codes = mutableListOf<String>()
        val view = consult(patient, date) { session -> order(patient, session, date, entries(row), codes) }
        return Result(codes.distinct().joinToString(" | ") { labelOf(it) }, describe(view["units"].rows) { it["unit"]["times"].asInt() }, view.text("totalPoints")!!, yen(view.text("insuranceAmount")))
    }

    private fun ScoreScene.order(patient: Long, session: Long, date: String, entries: List<String>, codes: MutableList<String>) {
        // 「処方院内 内用 …; 内用 …」は、一つの処方箋の Rp にする
        val rps = mutableListOf<Map<String, Any?>>()
        var dispensing = "院内"
        val requested = mutableListOf<String>()
        for (entry in entries) {
            val words = entry.split(" ")
            when {
                words[0].startsWith("処方") || words[0] in setOf("内用", "外用") -> {
                    if (words[0].startsWith("処方")) dispensing = words[0].removePrefix("処方")
                    val (form, drugs, dose, days) = words.takeLast(4)
                    codes += drugs.split("+")
                    rps += mapOf("dosageForm" to form, "days" to days.removeSuffix("日").toInt(), "usageNote" to "毎食後", "items" to drugs.split("+").map { mapOf("facilityMedicineId" to drug(it), "dose" to dose) })
                }
                words[0] == "撮影" -> xray(session, words[1], words[2].toInt())
                words[0] == "CT" -> ct(session)
                words[0] == "注射" -> give(patient, session, words[1], words[3].toInt(), date, medicineId = drug(words[2])).also { codes += words[2] }
                else -> requested += entry
            }
        }
        for (items in requested.map { it.split("+").map(::itemOf) }) {
            codes += items.map { it.first }
            request(session, *items.map { (code, more) -> if (code in procedures) more + ("procedureCode" to code) else more + ("facilityMedicineId" to drug(code)) }.toTypedArray())
        }
        if (rps.isNotEmpty()) prescribe(session, *rps.toTypedArray(), dispensing = dispensing)
    }

    // ここから、入院

    private val wards = mutableMapOf<String, Long>()

    private fun WardScene.drug(code: String): Long = registered.getOrPut(this to code) {
        val master = prices.getValue(code)
        clinic.medicine(code, master.getValue("name") as String, form = master.getValue("dosageForm") as String, unit = master.getValue("unit") as String)
    }

    private fun WardScene.wardOf(kind: String): Long = wards.getOrPut(kind) {
        val (type, standard) = if (kind.startsWith("地域包括")) "地域包括ケア" to kind else "一般" to "一般病棟入院基本料（${kind.removePrefix("DPC ")}）"
        val isDpc = kind.startsWith("DPC")
        if (isDpc) clerk.mutate("registerDpcHospitalCoefficient", "effectiveFrom" to "2026-06-01", "input" to mapOf("basic" to "1.0283", "function1" to "0", "function2" to "0", "emergency" to "0", "transition" to "0"), select = "total")
        clinic.ward(kind, type, "isDpc" to isDpc).also {
            clinic.room(it, "$kind 1", "bedCount" to 90)
            standard(standard, null, it)
        }
    }

    private fun WardScene.stay(row: Map<String, String>): Result {
        val (from, to) = listOf("診療日", "退院日").map { LocalDate.parse(row.getValue(it)) }
        at("2026-12-28T10:00")
        val stay = admit(wardOf(row.getValue("医療機関")), "$from", row.getValue("生年月日"))
        if (row.getValue("医療機関").startsWith("DPC")) {
            doctor.mutate("registerPatientDisease", "patientId" to patientOf(stay), "input" to mapOf("diseaseCode" to DemoMasters.DPC_DISEASE, "isMain" to true, "scope" to "入院", "startDate" to "$from", "dpcRole" to "医療資源を最も投入"), select = "disease { id }")
            doctor.mutate("decideDpcCoding", "hospitalizationId" to stay, "classificationCode" to DemoMasters.DPC_CLASSIFICATION, select = "periodStart")
        }
        val codes = mutableListOf<String>()
        val added = mutableListOf<Pair<LocalDate, List<String>>>()
        for (entry in entries(row)) {
            val (days, what) = entry.split(" ", limit = 2)
            val (first, last) = days.split("～").map { it.split("/").let { (month, day) -> LocalDate.of(from.year, month.toInt(), day.toInt()) } }.let { it.first() to it.last() }
            for (date in first.datesUntil(last.plusDays(1))) {
                val words = what.split(" ")
                when {
                    // 実施した日の費用になるので、その日に撮る
                    what.startsWith("撮影") -> at("${date}T10:00").also { clinic.perform(
                        doctor.mutate("orderImaging", "header" to header(stay, date), "input" to clinic.imagingInput(words[1], "架空の一般撮影装置", "imageCount" to words[2].toInt()), select = "order { id }")["order"].recordId,
                    ) }.also { at("2026-12-28T10:00") }
                    what.startsWith("処方院内") -> prescribe(stay, "$date", drug(words[1]), days = words[3].removeSuffix("日").toInt(), dose = words[2]).also { codes += words[1] }
                    what.startsWith("足す") -> added += date to words[1].split("+")
                    else -> {
                        val items = what.split("+", "・").map(::itemOf)
                        codes += items.map { it.first }
                        doctor.mutate("requestAccounting", "header" to header(stay, date), "input" to mapOf("items" to items.map { (code, more) -> if (code in procedures) more + ("procedureCode" to code) else more + ("facilityMedicineId" to drug(code)) }), select = "order { id }")
                    }
                }
            }
        }
        clerk.mutate("completeDischarge", "hospitalizationId" to stay, "dischargeDestination" to "家庭", "dischargedOn" to "$to", select = "hospitalization { id }")
        drainQueue()
        val calendar = clerk.query("costCalendars", "hospitalizationId" to stay, select = "id").rows.single().recordId
        for ((date, keys) in added) {
            codes += keys.map(DemoScore::code)
            clerk.mutate("addCalendarUnit", "calendarId" to calendar, "dates" to listOf("$date"), "input" to mapOf("items" to keys.map { mapOf("procedureCode" to DemoScore.code(it)) }), select = "totalPoints")
        }
        clerk.mutate("importInpatientCosts", "hospitalizationId" to stay, "from" to "$from", "to" to "$to", select = "id")
        val view = clerk.query("costCalendar", "id" to calendar, select = "totalPoints rows { unit { points categoryCode } items { name isExcluded } days { count } }")
        val items = describe(view["rows"].rows) { unit -> unit["days"].rows.sumOf { it["count"].asInt() } }
        val dpc = if (row.getValue("医療機関").startsWith("DPC")) clerk.query("dpcCoding", "hospitalizationId" to stay, select = "monthlyAmounts { points days1 days2 days3 }")["monthlyAmounts"].rows else emptyList()
        val bundled = dpc.map { "DPC ${DemoMasters.DPC_CLASSIFICATION}（Ⅰ ${it.text("days1")} 日、Ⅱ ${it.text("days2")} 日、Ⅲ ${it.text("days3")} 日） ${it.text("points")}×1" }
        val invoice = clerk.mutate("createInpatientInvoice", "costCalendarId" to calendar, select = INPATIENT_INVOICE)["invoice"]["invoice"]
        return Result(codes.distinct().joinToString(" | ") { labelOf(it) }, (bundled + items).filter { it.isNotEmpty() }.joinToString(" | "), invoice.text("totalPoints")!!, yen(invoice.text("insuranceAmount")))
    }

    /** 「L004@60分」「K142/18*0.5」「薬 621987301*2」を、コードと数に分ける */
    private fun itemOf(text: String): Pair<String, Map<String, Any?>> {
        val minutes = Regex("@(\\d+)分$").find(text)
        val quantity = Regex("\\*([0-9.]+)$").find(text)
        val key = text.removePrefix("薬 ").removeSuffix(minutes?.value.orEmpty()).removeSuffix(quantity?.value.orEmpty())
        return (if (text.startsWith("薬 ")) key else DemoScore.code(key)) to listOfNotNull(minutes?.let { "minutes" to it.groupValues[1].toInt() }, quantity?.let { "quantity" to it.groupValues[1] }).toMap()
    }

    private fun WardScene.header(stay: Long, on: LocalDate) = mapOf("hospitalizationId" to stay, "startDate" to "$on", "acceptsWarnings" to true, "doctorId" to doctor.staffId)
}
