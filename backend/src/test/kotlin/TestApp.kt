package com.sunlightjetrans.kurasecon.medi

import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.JST
import com.sunlightjetrans.kurasecon.medi.common.QueueWorker
import com.sunlightjetrans.kurasecon.medi.common.Scheduler
import com.sunlightjetrans.kurasecon.medi.billing.SimulatedOnlineClaims
import com.sunlightjetrans.kurasecon.medi.billing.SimulatedPaymentMachine
import com.sunlightjetrans.kurasecon.medi.karte.AiDesk
import com.sunlightjetrans.kurasecon.medi.karte.SimulatedAiAssistant
import com.sunlightjetrans.kurasecon.medi.order.SimulatedElectronicPrescriptionService
import com.sunlightjetrans.kurasecon.medi.karte.SimulatedIdentityProvider
import com.sunlightjetrans.kurasecon.medi.karte.SimulatedQualificationVerifier
import com.sunlightjetrans.kurasecon.medi.demo.DemoApi
import com.sunlightjetrans.kurasecon.medi.demo.DemoMasters
import com.sunlightjetrans.kurasecon.medi.demo.Transport
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.content.ByteArrayContent
import io.ktor.server.testing.TestApplication
import java.time.Clock
import java.time.LocalDateTime
import kotlin.test.BeforeTest
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.koin.core.Koin
import org.koin.ktor.ext.getKoin
import tools.jackson.databind.JsonNode
import tools.jackson.module.kotlin.jacksonObjectMapper

/** すべてのテストで共有するアプリ。データベースは kurasecon_medi_test だけを使う */
object TestApp {
    const val SETUP_KEY = "test-setup-key"
    val json = jacksonObjectMapper()

    private class Running(val app: TestApplication, val koin: Koin)

    /** object の初期化の中で起動すると、別のスレッドで動くアプリと待ち合ってしまうので、使うときに起動する */
    private val running: Running by lazy {
        TestDatabase.drop()
        var started: Koin? = null
        val app = TestApplication {
            configure("application-test.yaml")
            application { started = getKoin() }
        }
        runBlocking { app.start() }
        TestDatabase.install()
        Running(app, started!!)
    }

    val client get() = running.app.client
    val koin get() = running.koin

    private fun connect(block: (java.sql.Statement) -> Unit) = TestDatabase.connect(block)

    /** データベースを空にする前に、アプリに表を作らせる */
    fun start() {
        running
    }

    /** 1 リクエストを送る */
    /** 処理の失敗を起こすため、一つの表だけを空にする */
    fun empty(table: String) = connect { it.execute("TRUNCATE $table") }

    /** アプリを通さずに、一つの医療機関の範囲で SQL を実行し、変えた行の数を返す */
    fun execute(institutionId: Long, statement: String): Int {
        var changed = 0
        connect { sql ->
            sql.execute("SELECT set_config('app.medical_institution_id', '$institutionId', false)")
            changed = sql.executeUpdate(statement)
        }
        return changed
    }

    /** 検査（BR-278）ができる前に登録されたセットのように、中身を検査せずに置き換える */
    fun replaceSetItems(institutionId: Long, orderSetId: Long, items: List<Pair<String, String>>) = connect { sql ->
        fun quote(text: String) = "'${text.replace("'", "''")}'"
        sql.execute("SELECT set_config('app.medical_institution_id', '$institutionId', false)")
        sql.execute("DELETE FROM order_set_item WHERE order_set_id = $orderSetId")
        items.forEachIndexed { i, (kind, content) -> sql.execute("INSERT INTO order_set_item (order_set_id, item_kind, content, sort_order) VALUES ($orderSetId, ${quote(kind)}, ${quote(content)}, ${i + 1})") }
    }

    /** 表ごとの、行数と内容から作った値。ある操作が、どの表を変えたかを調べるために使う */
    fun contents(institutionId: Long): Map<String, String> = buildMap {
        connect { sql ->
            sql.execute("SELECT set_config('app.medical_institution_id', '$institutionId', false)")
            for (table in TestDatabase.tables) sql.executeQuery("SELECT count(*) || ':' || coalesce(md5(string_agg(t::text, '|' ORDER BY t::text)), '') FROM $table t").use { rows ->
                rows.next()
                put(table, rows.getString(1))
            }
        }
    }

    /** [key] の順番待ちを、ほかの処理が先に使っている間に、[block] を行う */
    fun <T> whileSerialized(institutionId: Long, key: String, block: () -> T): T {
        var result: Result<T>? = null
        connect { sql ->
            sql.execute("SELECT pg_advisory_lock(hashtext('$key'), $institutionId)")
            result = runCatching(block)
        }
        return result!!.getOrThrow()
    }

    fun send(document: String, token: String? = null, institutionId: Long? = null, visitorId: String? = null): JsonNode = sendWith(document, emptyMap(), token, institutionId, visitorId)

    /** 見本のデータを入れるときに使う */
    fun sendWith(document: String, variables: Map<String, Any?>, token: String?, institutionId: Long?): JsonNode = sendWith(document, variables, token, institutionId, null)

    private fun sendWith(document: String, variables: Map<String, Any?>, token: String?, institutionId: Long?, visitorId: String?): JsonNode = runBlocking {
        val response = client.post("/graphql") {
            token?.let { header("Authorization", "Bearer $it") }
            institutionId?.let { header("X-Medical-Institution-Id", it.toString()) }
            visitorId?.let { header("X-Visitor-Id", it) }
            setBody(json.writeValueAsString(mapOf("query" to document, "variables" to variables)))
        }
        json.readTree(response.bodyAsText())
    }

    /** Kotlin の値を GraphQL の書き方に変える */
    fun literal(value: Any?): String = when (value) {
        null -> "null"
        is Map<*, *> -> value.entries.joinToString(", ", "{", "}") { "${it.key}: ${literal(it.value)}" }
        is Iterable<*> -> value.joinToString(", ", "[", "]") { literal(it) }
        is Int, is Long, is Boolean -> value.toString()
        is JsonNode -> if (value.isNumber || value.isBoolean) value.toString() else literal(value.asString())
        else -> json.writeValueAsString(value.toString())
    }
}

/** 配列の中身 */
val JsonNode.rows: List<JsonNode> get() = toList()
fun JsonNode.texts(field: String): List<String?> = rows.map { row -> row[field].takeUnless { it.isNull }?.asString() }
fun JsonNode.text(field: String): String? = this[field].takeUnless { it.isNull }?.asString()
val JsonNode.recordId: Long get() = this["id"].asLong()

data class Refusal(val code: String, val rule: String?, val reasons: List<String>, val message: String)

/** 業務の操作を、GraphQL の API を通して行う（NFR-043） */
open class Api(private val token: () -> String?, private val institutionId: Long?) {
    /** BFF が送る、ブラウザごとの番号 */
    var visitorId: String? = null

    private fun send(kind: String, name: String, args: Map<String, Any?>, select: String): JsonNode {
        val arguments = if (args.isEmpty()) "" else args.entries.joinToString(", ", "(", ")") { "${it.key}: ${TestApp.literal(it.value)}" }
        val fields = if (select.isEmpty()) "" else " { $select }"
        return TestApp.send("$kind { $name$arguments$fields }", token(), institutionId, visitorId)
    }

    private fun succeed(kind: String, name: String, args: Map<String, Any?>, select: String): JsonNode {
        val response = send(kind, name, args, select)
        assertTrue(response["errors"] == null, "$name に失敗した：${response["errors"]}")
        return response["data"][name]
    }

    fun query(name: String, vararg args: Pair<String, Any?>, select: String = "") = succeed("query", name, args.toMap(), select)
    fun mutate(name: String, vararg args: Pair<String, Any?>, select: String = "") = succeed("mutation", name, args.toMap(), select)

    fun refusedQuery(name: String, vararg args: Pair<String, Any?>, select: String = "") = refused("query", name, args.toMap(), select)
    fun refused(name: String, vararg args: Pair<String, Any?>, select: String = "") = refused("mutation", name, args.toMap(), select)

    private fun refused(kind: String, name: String, args: Map<String, Any?>, select: String): Refusal {
        val error = assertNotNull(send(kind, name, args, select)["errors"], "$name は断られるはずである")[0]
        val extensions = error["extensions"]
        return Refusal(
            extensions?.get("code")?.asString() ?: "SCHEMA",
            extensions?.get("rule")?.asString(),
            extensions?.get("reasons")?.rows?.map { it.asString() }.orEmpty(),
            error["message"].asString(),
        )
    }
}

class User(val staffId: Long, val email: String, val institutionId: Long, val password: String, val otpSecret: String) :
    Api({ Tokens.of(email, password, otpSecret) }, institutionId) {
    /** ファイルを送り、状態コードと答えを返す */
    fun upload(content: ByteArray, mimeType: String): Pair<Int, JsonNode> = runBlocking {
        val response = TestApp.client.post("/files") {
            header("Authorization", "Bearer ${Tokens.of(email, password, otpSecret)}")
            header("X-Medical-Institution-Id", institutionId.toString())
            setBody(ByteArrayContent(content, ContentType.parse(mimeType)))
        }
        response.status.value to TestApp.json.readTree(response.bodyAsText())
    }

    /** 話した内容を録音として送り、置き場所を返す。代わりの AI は、録音の中の文章を話した内容とする */
    fun record(spoken: String): String = upload(spoken.toByteArray(), "audio/webm").second.text("key")!!

    fun download(key: String): Pair<Int, ByteArray> = runBlocking {
        val response = TestApp.client.get("/files/$key") {
            header("Authorization", "Bearer ${Tokens.of(email, password, otpSecret)}")
            header("X-Medical-Institution-Id", institutionId.toString())
        }
        response.status.value to response.bodyAsBytes()
    }
}

/** 時計を動かすとログインの期限が切れるので、そのときはログインし直す */
private object Tokens {
    private val cache = mutableMapOf<String, Pair<String, java.time.OffsetDateTime>>()

    fun clear() = cache.clear()

    fun of(email: String, password: String, secret: String): String {
        val now = AppClock.now()
        cache[email]?.takeIf { (_, at) -> now >= at && now < at.plusMinutes(55) }?.let { return it.first }
        val token = Api({ null }, null).mutate(
            "login", "email" to email, "password" to password, "otp" to SimulatedIdentityProvider.currentOtp(secret), select = "accessToken",
        )["accessToken"].asString()
        cache[email] = token to now
        return token
    }
}

/** 架空の医療機関と、そのシステム管理者 */
class Clinic(val id: Long, val admin: User) {
    private var sequence = 0

    /** 職員を招待し、ログインできるようにする */
    fun staff(role: String = "職員", occupation: String? = null, vararg permissions: String, input: Map<String, Any?> = emptyMap()): User {
        val email = "staff${++sequence}@clinic$id.example"
        val staffId = admin.mutate(
            "inviteStaff",
            "input" to mapOf("name" to "架空 職員$sequence", "email" to email, "role" to role, "occupation" to occupation) + input,
            select = "id",
        )["id"].asLong()
        permissions.forEach { admin.mutate("grantPermission", "staffId" to staffId, "permission" to it, select = "permissions") }
        return KuraseconTest.activate(staffId, email, id)
    }

    private var patients = 0

    /** 架空の患者を登録し、番号を返す */
    fun patient(name: String = "架空 患者${patients + 1}", birthDate: String? = "1980-04-01", vararg more: Pair<String, Any?>): Long {
        val number = ++patients
        val input = mapOf("patientNumber" to "P$number", "name" to name, "kana" to "カクウ カンジャ$number", "birthDate" to birthDate, "sex" to "女") + more
        return admin.mutate("registerPatient", "input" to input, select = "patient { id }")["patient"].recordId
    }

    /** 架空の医療保険を登録し、番号を返す */
    fun insurance(patientId: Long, burdenRate: Int = 3, vararg more: Pair<String, Any?>): Long = admin.mutate(
        "registerHealthInsurance", "patientId" to patientId, "input" to insuranceInput(burdenRate, *more), select = "insurance { id }",
    )["insurance"].recordId

    fun insuranceInput(burdenRate: Int = 3, vararg more: Pair<String, Any?>) = mapOf<String, Any?>(
        "insuranceSystem" to "協会", "insurerNumber" to "99999997", "symbol" to "架空", "number" to "1", "relationship" to "本人", "burdenRate" to burdenRate,
        "validFrom" to "2026-04-01",
    ) + more

    /** 名前で保険組合せを選び、番号を返す */
    fun combination(patientId: Long, name: String, on: String? = null): Long =
        admin.query("insuranceCombinations", "patientId" to patientId, "on" to on, select = "id name").rows.first { it.text("name") == name }.recordId

    fun visitPurpose(name: String = "内科"): Long =
        admin.query("visitPurposes", select = "id name").rows.firstOrNull { it.text("name") == name }?.recordId
            ?: admin.mutate("registerVisitPurpose", "input" to mapOf("name" to name, "sortOrder" to 1), select = "id").recordId

    /** 受付を作り、番号を返す */
    fun session(patientId: Long, doctor: User, at: String = "2026-06-15T10:00:00+09:00", purpose: String = "内科"): Long = admin.mutate(
        "registerSession", "patientId" to patientId,
        "input" to mapOf("visitPurposeId" to visitPurpose(purpose), "doctorId" to doctor.staffId, "scheduledAt" to at), select = "session { id }",
    )["session"].recordId

    fun ward(name: String = "架空病棟", type: String = "一般", vararg more: Pair<String, Any?>): Long = admin.query("hospitalSettings", select = "wards { ward { id name } }")["wards"]
        .rows.firstOrNull { it["ward"].text("name") == name }?.get("ward")?.recordId
        ?: admin.mutate("registerWard", "input" to mapOf("name" to name, "wardType" to type, "isCommunityCare" to false) + more, select = "id").recordId

    fun room(wardId: Long, name: String = "101", vararg more: Pair<String, Any?>): Long = admin.query("hospitalSettings", select = "wards { rooms { id wardId name } }")["wards"]
        .rows.flatMap { it["rooms"].rows }.firstOrNull { it["wardId"].asLong() == wardId && it.text("name") == name }?.recordId
        ?: admin.mutate("registerRoom", "wardId" to wardId, "input" to mapOf<String, Any?>("name" to name, "bedCount" to 4) + more, select = "id").recordId

    fun department(name: String = "内科"): Long =
        admin.query("departments", select = "id name").rows.firstOrNull { it.text("name") == name }?.recordId
            ?: admin.mutate("registerDepartment", "input" to mapOf("name" to name), select = "id").recordId

    fun admissionInput(doctor: User, admittedOn: String?, vararg more: Pair<String, Any?>): Map<String, Any?> {
        val ward = ward()
        return mapOf("admittedOn" to admittedOn, "wardId" to ward, "roomId" to room(ward), "departmentId" to department(), "doctorId" to doctor.staffId) + more
    }

    fun plan(patientId: Long, doctor: User, admittedOn: String? = "2026-06-15", vararg more: Pair<String, Any?>): Long =
        admin.mutate("planHospitalization", "patientId" to patientId, "input" to admissionInput(doctor, admittedOn, *more), select = "hospitalization { id }")["hospitalization"].recordId

    /** 入院を登録し、午前 9 時に到着したことにする */
    fun admit(patientId: Long, doctor: User, on: String = "2026-06-15", vararg more: Pair<String, Any?>): Long = plan(patientId, doctor, on, *more).also {
        admin.mutate("completeAdmission", "id" to it, "admittedAt" to "${on}T09:00:00+09:00", select = "hospitalization { id }")
    }

    /** 国のマスターにある薬を、施設薬剤として登録し、番号を返す */
    fun medicine(code: String, name: String = "架空の薬$code", form: String = "内用", unit: String = "錠"): Long = admin.mutate(
        "registerFacilityMedicine", "input" to mapOf("medicineCode" to code, "name" to name, "dosageForms" to form, "unit" to unit), select = "id",
    ).recordId

    /** 国のマスターにある薬を、血液製剤として登録する。初めの値は、1 袋が 1 単位で、200mL の血液から作った 140mL の赤血球 */
    fun bloodProduct(code: String, name: String = "架空の赤血球製剤", kind: String = "赤血球・全血", unitsPerBag: Int = 1, volume: Int = 140, source: Int = 200): Long = admin.mutate(
        "registerFacilityMedicine",
        "input" to mapOf(
            "medicineCode" to code, "name" to name, "dosageForms" to "注射", "unit" to "袋", "bloodKind" to kind, "bloodUnitsPerBag" to unitsPerBag, "bloodVolumeMl" to volume, "bloodSourceVolumeMl" to source,
        ),
        select = "id",
    ).recordId

    fun imagingDevice(name: String): Long = admin.query("imagingDevices", select = "id name").rows.first { it.text("name") == name }.recordId
    fun bodyPart(name: String): Long = admin.query("imagingOptions", "kind" to "部位", select = "id name").rows.first { it.text("name") == name }.recordId

    /** 最初の一覧にある装置と部位を使う、照射の入力。CT と胸部なら、ほかに必要な項目はない */
    fun imagingInput(part: String = "胸部", device: String = "架空の CT 装置", vararg more: Pair<String, Any?>) =
        mapOf<String, Any?>("imagingDeviceId" to imagingDevice(device), "bodyPartOptionId" to bodyPart(part)) + more

    /** 部門で受け付け、実施済みにする */
    fun perform(order: Long): Long = order.also {
        admin.mutate("acceptOrders", "ids" to listOf(it), select = "order { id }")
        for (operation in listOf("receiveAtDepartment", "performAtDepartment")) admin.mutate(operation, "orderId" to it, select = "order { order { id } }")
    }

    /** 食事の項目の番号。最初の一覧にある名称を使う */
    fun mealItem(category: String, name: String): Long = admin.query("mealItems", "category" to category, select = "id name").rows.first { it.text("name") == name }.recordId

    fun mealInput(vararg more: Pair<String, Any?>) = mapOf<String, Any?>("startTiming" to "朝", "stapleItemId" to mealItem("主食", "米飯")) + more

    fun injectionInput(medicineId: Long, vararg times: String, days: Int = 1, dose: Int = 100) = mapOf(
        "days" to days,
        "rps" to listOf(
            mapOf(
                "injectionTechnique" to "点滴", "timings" to times.ifEmpty { arrayOf("09:00") }.map { mapOf("scheduledTime" to it) },
                "items" to listOf(mapOf("facilityMedicineId" to medicineId, "dose" to "$dose")),
            ),
        ),
    )

    /** 入院の注射をオーダーし、職員が受諾する。番号を返す */
    fun inject(doctor: User, stayId: Long, medicineId: Long, vararg times: String, days: Int = 1): Long {
        val header = mapOf("hospitalizationId" to stayId, "acceptsWarnings" to true)
        val order = doctor.mutate("orderInjection", "header" to header, "input" to injectionInput(medicineId, *times, days = days), select = "order { id }")["order"].recordId
        admin.mutate("acceptOrders", "ids" to listOf(order), select = "order { id }")
        return order
    }

    /** ラベルを印刷し、バーコードの中身を返す */
    fun print(kind: String, patientId: Long, vararg more: Pair<String, Any?>): List<String> =
        admin.mutate("printLabels", "kind" to kind, "patientId" to patientId, *more, select = "label { code }").rows.map { it["label"].text("code")!! }

    fun usage(name: String = "1 日 3 回毎食後", isAsNeeded: Boolean = false): Long =
        admin.query("dosageUsages", select = "id name").rows.firstOrNull { it.text("name") == name }?.recordId
            ?: admin.mutate("registerDosageUsage", "input" to mapOf("name" to name, "isAsNeeded" to isAsNeeded), select = "id").recordId

    fun doctor(vararg permissions: String, input: Map<String, Any?> = emptyMap()) =
        staff("医師", "医師", *permissions, input = input)
}

/** 見本の点数表（告示と通知から作ったもの）。[includesPrices] なら、薬と器材の一覧と、DPC の分類も入れる */
enum class SampleMasters(val includesPrices: Boolean) { 点数表(false), 点数表と薬価(true) }

abstract class KuraseconTest {
    /** ログインしていない人 */
    val guest = Api({ null }, null)

    /** このクラスのテストで使う、見本の点数表。入れたままにしておくので、テストごとに入れ直さない。null なら、空から始める */
    protected open val masters: SampleMasters? = null

    @BeforeTest
    fun prepare() {
        TestApp.start()
        masters?.let(::use) ?: TestDatabase.clear(keptSample)
        reset()
    }

    /** 見本の点数表だけが入った状態にする。一つ目の医療機関を作る前に呼ぶ。二つ目からは、点数表がもう入っているので、何もしない */
    fun useMasters(masters: SampleMasters) {
        if (clinics > 0) return check(TestDatabase.isLoaded) { "見本の点数表は、医療機関を作る前に入れてください" }
        if (TestDatabase.hasLoaded(masters.name)) return
        val clock = AppClock.clock
        use(masters)
        reset()
        AppClock.clock = clock
    }

    private fun use(masters: SampleMasters) {
        if (!TestDatabase.hasSaved(masters.name)) {
            TestDatabase.clear()
            reset()
            val clerk = clinic().admin
            val token = guest.mutate("login", "email" to clerk.email, "password" to clerk.password, "otp" to SimulatedIdentityProvider.currentOtp(clerk.otpSecret), select = "accessToken").text("accessToken")
            DemoMasters.register(DemoApi(Transport(TestApp::sendWith), token, clerk.institutionId), masters.includesPrices)
            TestDatabase.save(masters.name, isWhole = false)
        }
        TestDatabase.load(masters.name)
    }

    /** [sample] を使うクラスで、その名前。次のテストでも使うので、共通の表を残しておく */
    protected open val keptSample: String? = null

    /** [build] で作ったデータを、[name] として覚えておき、次からは、作り直さずにその状態に戻す。データを変えないところまでを [build] に書く */
    protected fun <T> sample(name: String, build: () -> T): T {
        @Suppress("UNCHECKED_CAST")
        samples[name]?.let { (built, accounts) ->
            TestDatabase.load(name)
            TestApp.koin.get<SimulatedIdentityProvider>().reset(accounts)
            return built as T
        }
        return build().also {
            TestDatabase.save(name, isWhole = true)
            samples[name] = it to TestApp.koin.get<SimulatedIdentityProvider>().savedAccounts()
        }
    }

    /** 共通の表を残すクラスの中で、空のデータベースから始める */
    protected fun startEmpty() = TestDatabase.clear()

    /** アプリの中の、データベースの外にあるものを、初めの状態に戻す */
    private fun reset() {
        clinics = 0
        TestApp.koin.get<SimulatedIdentityProvider>().reset()
        TestApp.koin.get<SimulatedQualificationVerifier>().reset()
        TestApp.koin.get<SimulatedAiAssistant>().reset()
        TestApp.koin.get<AiDesk>().assistant = TestApp.koin.get<SimulatedAiAssistant>()
        TestApp.koin.get<SimulatedPaymentMachine>().reset()
        TestApp.koin.get<SimulatedOnlineClaims>().reset()
        TestApp.koin.get<SimulatedElectronicPrescriptionService>().reset()
        Tokens.clear()
        at("2026-06-15T09:00")
    }

    /** 日本時間で時計を合わせる */
    fun at(dateTime: String) {
        AppClock.clock = Clock.fixed(LocalDateTime.parse(dateTime).atZone(JST).toInstant(), JST)
    }

    /** 決まった日時の仕事を始め、終わるまで進める */
    fun runSchedules() {
        TestApp.koin.get<Scheduler>().run()
        drainQueue()
    }

    fun drainQueue() = TestApp.koin.get<QueueWorker>().drain()

    private var clinics = 0

    fun clinic(name: String = "架空病院"): Clinic {
        val number = ++clinics
        val email = "admin$number@example.com"
        val id = guest.mutate(
            "setUpMedicalInstitution",
            "setupKey" to TestApp.SETUP_KEY,
            "medicalInstitution" to institutionInput("99$number", name),
            "administrator" to mapOf("name" to "架空 管理者", "email" to email, "role" to "職員", "occupation" to "医療事務"),
            select = "id",
        )["id"].asLong()
        drainQueue() // 院内マスターの最初の一覧を入れる
        return Clinic(id, activate(0, email, id))
    }

    fun institutionInput(code: String, name: String) = mapOf(
        "institutionCode" to code, "name" to name, "address" to "東京都架空区1-1", "phoneNumber" to "03-0000-0000", "isTaxExempt" to false,
    )

    fun assertRule(rule: String, refusal: Refusal) = assertEquals(rule, refusal.rule, "理由：${refusal.reasons}")

    companion object {
        private val samples = mutableMapOf<String, Pair<Any?, List<SimulatedIdentityProvider.SimulatedAccount>>>()

        const val PASSWORD = "Kakuu-2026"

        fun activate(staffId: Long, email: String, institutionId: Long): User {
            val guest = Api({ null }, null)
            val code = TestApp.koin.get<SimulatedIdentityProvider>().mailedCode(email)
            val secret = guest.mutate("acceptInvitation", "email" to email, "invitationCode" to code, "password" to PASSWORD).asString()
            guest.mutate("activateAccount", "email" to email, "otp" to SimulatedIdentityProvider.currentOtp(secret))
            val user = User(staffId, email, institutionId, PASSWORD, secret)
            if (staffId != 0L) return user
            return User(user.query("home", select = "staff { id }")["staff"]["id"].asLong(), email, institutionId, PASSWORD, secret)
        }
    }
}
