package com.sunlightjetrans.kurasecon.medi

import com.sunlightjetrans.kurasecon.medi.common.LocalFileStorage
import com.sunlightjetrans.kurasecon.medi.demo.DemoData
import com.sunlightjetrans.kurasecon.medi.demo.Transport
import com.sunlightjetrans.kurasecon.medi.karte.SimulatedIdentityProvider
import io.ktor.server.config.ApplicationConfig
import java.nio.file.Path
import java.time.LocalDate
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode
import tools.jackson.module.kotlin.jacksonObjectMapper

/** 見せるための 6 人（DemoShowcase）が、筋書き（showcase.json）のとおりに入ること */
class DemoShowcaseTest : KuraseconTest() {
    private val scenario = jacksonObjectMapper().readTree(DemoData::class.java.getResourceAsStream("/showcase/showcase.json"))

    /** 見本は毎朝 5 時に作り直す。いちばん古い受診（205 日前）が、見本の点数表の開始日より後になる日にする */
    @BeforeTest
    fun setClock() = at("2027-01-04T05:00")

    /** テストの設定の上限は、見本の PDF より小さい。アプリと同じ場所に、上限を上げて置く */
    private val storage = LocalFileStorage(Path.of(ApplicationConfig("application-test.yaml").property("simulator.fileDirectory").getString()), maxBytes = 1_000_000)

    private fun demo() = DemoData(Transport(TestApp::sendWith), TestApp.koin.get<SimulatedIdentityProvider>(), TestApp.SETUP_KEY, PASSWORD, storage, drainQueue = ::drainQueue)

    override val keptSample = "showcase"

    private fun loaded() = sample(keptSample) { demo().also { it.load() } }

    private fun DemoData.user(email: String): User {
        val key = accounts.single { it.email == email }.otpKey
        val login = guest.mutate("login", "email" to email, "password" to PASSWORD, "otp" to SimulatedIdentityProvider.currentOtp(key), select = "medicalInstitutions { id }")
        return User(0, email, login["medicalInstitutions"][0].recordId, PASSWORD, key)
    }

    private fun JsonNode.list(name: String): List<JsonNode> = this[name]?.toList().orEmpty()
    private fun JsonNode.labs(): List<JsonNode> = list("labs") + list("visits").mapNotNull { it["labs"] }

    @Test
    fun `UC-009 見せるための 6 人の、受診、入院、記録、検査、測定、ファイルが、筋書きのとおりに入る`() {
        val demo = loaded()
        val doctor = demo.user("doctor1@minato.example")
        val patients = doctor.query("patients", "limit" to 50, select = "patient { id patientNumber name }").rows.map { it["patient"] }
        val others = patients.filter { patient -> scenario["patients"].none { it["name"].asString().replace(' ', '　') == patient.text("name") } }
        assertEquals((1..18).map { "%05d".format(it) }, others.map { it.text("patientNumber")!! }.sorted(), "ほかの見本の患者番号は変わらない")

        val shown = scenario["patients"].toList().mapIndexed { i, expected ->
            val patient = patients.single { it.text("name") == expected["name"].asString().replace(' ', '　') }
            assertEquals("%05d".format(19 + i), patient.text("patientNumber"))
            assertTrue(others.all { it.recordId < patient.recordId })
            val id = patient.recordId
            val name = expected["name"].asString()
            val visits = doctor.query("patientSessions", "patientId" to id, "limit" to 50, select = "sessions { session { id } hasRecord }")["sessions"].rows
            assertEquals(expected.list("visits").size, visits.size, name)
            assertTrue(visits.all { it["hasRecord"].asBoolean() }, name)
            val stays = doctor.query("inpatients", select = "hospitalization { id } patient { id }").rows.filter { it["patient"].recordId == id }.map { it["hospitalization"].recordId }
            assertEquals(if (expected.has("stay")) 1 else 0, stays.size, name)
            val files = doctor.query("patientFiles", "patientId" to id, select = "id title").rows
            assertEquals(expected.list("files").map { it["title"].asString() }.sorted(), files.map { it.text("title")!! }.sorted(), name)
            val contents = visits.map { doctor.query("outpatientRecord", "sessionId" to it["session"].recordId, select = "record { content }")["record"].text("content")!! } +
                stays.flatMap { stay -> doctor.query("inpatientRecords", "hospitalizationId" to stay, select = "record { content }").rows.map { it["record"].text("content")!! } }
            assertEquals(expected.list("visits").size + expected.list("records").size, contents.size, name)
            val references = contents.flatMap { Regex("patient-file:([0-9]+)").findAll(it).map { match -> match.groupValues[1].toLong() } }
            assertEquals((expected.list("visits") + expected.list("records")).sumOf { it.list("images").size }, references.size, name)
            assertTrue(files.map { it.recordId }.containsAll(references), "$name の記録の図は、本人のファイルを指す")
            val results = doctor.query("labTestResults", "patientId" to id, "from" to "2026-06-01", "to" to "2027-01-04", select = "rows { cells { result { value } } }").rows.flatMap { it["rows"].rows }.flatMap { it["cells"].rows }.filter { it["result"].isObject }
            assertEquals(expected.labs().sumOf { it["values"].size() }, results.size, name)
            val measured = doctor.query("measurements", "patientId" to id, "from" to "2026-06-01", "to" to "2027-01-04", select = "record { id }").size()
            val atVisits = expected.list("visits").sumOf { visit -> listOf("vitals", "breath", "body", "pain").count { visit.has(it) } + (visit["after"]?.let { after -> listOf("vitals", "breath").count { after.has(it) } } ?: 0) }
            assertEquals(expected.list("measures").sumOf { it["rows"].size() } + atVisits, measured, name)
            assertEquals(expected.list("plans").size, doctor.query("nursingPlans", "patientId" to id, select = "plan { id }").size(), name)
            name to id
        }.toMap()

        val clerk = demo.user("clerk@minato.example")
        val paid = clerk.query("patientInvoices", "patientId" to shown.getValue("架空 達也"), "onlyUnsettled" to false, select = "invoice { amount balance }").rows
        assertEquals(7, paid.size)
        assertTrue(paid.all { it["invoice"].text("amount")!!.toBigDecimal().signum() > 0 && it["invoice"].text("balance")!!.toBigDecimal().signum() == 0 })
    }

    @Test
    fun `UC-009 見本の薬と検査の名前が、筋書きと同じ`() {
        val demo = loaded()
        val admin = demo.user("admin@minato.example")
        for (medicine in scenario["medicines"]) {
            val found = admin.query("searchMedicines", "keyword" to medicine[0].asString(), select = "facilityMedicine { name unit dosageForms }").rows.map { it["facilityMedicine"] }.single { it.text("name") == medicine[0].asString() }
            assertEquals(medicine[1].asString(), found.text("unit"))
        }
        assertEquals(scenario["tests"].size() + 2, admin.query("labTests", select = "id").size())
    }

    @Test
    fun `UC-010 UC-034 見本の患者の処方の用法は、用法のマスターから選べる`() {
        val doctor = loaded().user("doctor1@minato.example")
        val usages = doctor.query("dosageUsages", select = "name").rows.map { it.text("name") }.toSet()
        val patients = doctor.query("patients", "limit" to 50, select = "patient { id }").rows.map { it["patient"].recordId }
        val content = "order { id } content { ... on Prescription { rps { rp { usageNote } } } }"
        val used = patients.flatMap { patient -> doctor.query("patientOrders", "patientId" to patient, select = "activeOrders { $content } endedOrders { $content }").let { it["activeOrders"].rows + it["endedOrders"].rows } }
            .flatMap { it["content"]["rps"]?.rows.orEmpty() }.map { it["rp"].text("usageNote") }.toSet()
        assertTrue(used.size > 3, "$used")
        // 吸入薬の用法は、マスターにない
        assertEquals(setOf<String?>("1 日 1 回吸入"), used - usages)
    }

    /** 食事は入院の後の最初の食事から。過ぎた日の検査、照射、注射には、実施の記録がある */
    @Test
    fun `UC-009 UC-064 入院中の見本の患者は、入院した日から昨日まで、食事の費用があり、実施の記録がない日がない`() {
        val demo = loaded()
        val clerk = demo.user("clerk@minato.example")
        val stays = clerk.query("inpatients", select = "hospitalization { id admittedOn } patient { name }").rows
        val asked = mutableMapOf<String, List<String>>()
        assertEquals(6, stays.size, "${stays.map { it["patient"].text("name") }}")
        for (stay in stays) {
            val name = stay["patient"].text("name")!!
            val id = stay["hospitalization"].recordId
            val admittedOn = LocalDate.parse(stay["hospitalization"].text("admittedOn"))
            clerk.mutate("importInpatientCosts", "hospitalizationId" to id, "from" to admittedOn, "to" to "2027-01-03", select = "id")
            val calendars = clerk.query("costCalendars", "hospitalizationId" to id, select = "id").rows.map {
                clerk.query("costCalendar", "id" to it.recordId, select = "rows { items { name } unit { categoryCode } days { date count } } problems { message serviceDate }")
            }
            val messages = calendars.flatMap { it["problems"].rows }.map { it.text("message")!! }
            assertEquals(emptyList(), messages.filter { "実施の記録がない" in it || "食事の回数" in it || "回までです" in it || "リハビリの加算「" in it }.distinct(), name)
            assertEquals(emptyList(), messages.filter { "届け出ているか" in it && ("ＣＴ" in it || "電子画像" in it) }.distinct(), name)
            // BR-545：自宅から入院し、判定基準の項目の記録もない患者には聞かない
            asked[name] = listOf("在宅患者緊急入院診療加算", "超重症児").filter { addition -> messages.any { addition in it } }
            val meals = calendars.flatMap { it["rows"].rows }.filter { row -> row["items"].rows.any { "食事（" in it.text("name")!! } }.flatMap { it["days"].rows }.groupBy({ it.text("date")!! }, { it["count"].asInt() }).mapValues { it.value.sum() }
            val first = if (name == "架空　千代") 1 else 2
            val days = admittedOn.datesUntil(LocalDate.parse("2027-01-04")).toList()
            assertEquals(days.associate { "$it" to if (it == admittedOn) first else 3 }, meals.filterKeys { it <= "2027-01-03" }, name)
        }
        assertEquals(emptyMap(), asked.filterValues { it.isNotEmpty() })
    }
}
