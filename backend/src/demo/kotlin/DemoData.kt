package com.sunlightjetrans.kurasecon.medi.demo

import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.FileStorage
import com.sunlightjetrans.kurasecon.medi.common.JST
import com.sunlightjetrans.kurasecon.medi.karte.SimulatedIdentityProvider
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import tools.jackson.databind.JsonNode

/** すぐにログインできる職員。[otpKey] は、認証アプリに登録する Base32 の鍵 */
data class DemoAccount(val institution: String, val occupation: String, val name: String, val email: String, val otpKey: String)

/**
 * 画面を試すための架空のデータを、ユースケースの操作を通して登録する。人も病院も、すべて架空である。
 * 日付は、入れた日を基準にする。[includesShowcase] が false なら、見せるための 6 人（DemoShowcase）を入れない。
 */
class DemoData(
    private val transport: Transport, private val identityProvider: SimulatedIdentityProvider,
    private val setupKey: String, private val password: String, private val files: FileStorage, private val includesShowcase: Boolean = true, private val drainQueue: () -> Unit,
) {
    /** 使えるようにした順の職員。途中で失敗しても、そこまでの分が残る */
    val accounts = mutableListOf<DemoAccount>()

    private val today: LocalDate = AppClock.today()

    /** すでに医療機関があれば何もせず、false を返す */
    fun load(): Boolean {
        if (hasData()) return false
        val main = Hospital("架空みなと病院", "1319910001", "minato.example")
        DemoMasters.register(main.admin, includesPrices = true)
        main.fill(PATIENTS.take(10), RETURNING, isMain = true)
        val second = Hospital("架空やまのて病院", "1319910002", "yamanote.example")
        second.fill(PATIENTS.drop(10))
        // 二つの医療機関に所属する医師。ログインの後に、医療機関を選ぶ画面が出る
        second.invite("架空 一郎", "カクウ イチロウ", "医師", "doctor1@minato.example")
        drainQueue()
        // 見本の予約や入院の予定が、次の版の期間に入らないように、3 か月より先の月の初めにする
        DemoMasters.registerNext(main.admin, today.plusMonths(4).withDayOfMonth(1))
        // ほかの見本の番号と予約を変えないように、最後に足す
        if (includesShowcase) main.showcase()
        DemoWardPlans.fill(main.admin, today)
        return true
    }

    /** 医療機関は行単位の制限で見えないので、キューの処理と同じ見方で数える */
    fun hasData(): Boolean = transaction {
        exec("SELECT set_config('app.queue_worker', 'on', true)") { it.next() }
        exec("SELECT EXISTS (SELECT 1 FROM medical_institution)") { it.next() && it.getBoolean(1) } ?: false
    }

    private fun activate(institution: String, occupation: String, name: String, email: String) {
        val guest = DemoApi(transport)
        val key = guest.mutate("acceptInvitation", "email" to email, "invitationCode" to identityProvider.mailedCode(email), "password" to password).asString()
        guest.mutate("activateAccount", "email" to email, "otp" to SimulatedIdentityProvider.currentOtp(key))
        accounts += DemoAccount(institution, occupation, name, email, key)
    }

    private inner class Hospital(val name: String, code: String, val domain: String) {
        private val id: Long
        private val institution = mapOf("institutionCode" to code, "name" to name, "address" to "東京都架空区1-1", "phoneNumber" to "03-0000-0000", "isTaxExempt" to false)
        val admin: DemoApi

        init {
            val email = "admin@$domain"
            val administrator = mapOf("name" to "架空 管理", "kana" to "カクウ カンリ", "email" to email, "role" to "職員", "occupation" to "システム管理者")
            id = DemoApi(transport).mutate("setUpMedicalInstitution", "setupKey" to setupKey, "medicalInstitution" to institution, "administrator" to administrator, select = "id").recordId
            activate(name, "システム管理者", "架空 管理", email)
            admin = signIn(email)
            // 食事の項目と撮影の装置の、最初の一覧を入れる
            drainQueue()
        }

        private fun signIn(email: String): DemoApi {
            val key = accounts.last { it.email == email }.otpKey
            val token = DemoApi(transport).mutate("login", "email" to email, "password" to password, "otp" to SimulatedIdentityProvider.currentOtp(key), select = "accessToken")["accessToken"].asString()
            return DemoApi(transport, token, id)
        }

        fun invite(name: String, kana: String, occupation: String, email: String): Long =
            admin.mutate("inviteStaff", "input" to mapOf("name" to name, "kana" to kana, "email" to email, "role" to if (occupation == "医師") "医師" else "職員", "occupation" to occupation), select = "id").recordId

        private fun staff(name: String, kana: String, occupation: String, account: String): Long =
            invite(name, kana, occupation, "$account@$domain").also { activate(this.name, occupation, name, "$account@$domain") }

        private fun register(operation: String, vararg input: Pair<String, Any?>): Long = admin.mutate(operation, "input" to mapOf(*input), select = "id").recordId

        /** [returning] は、前から通っている患者。今日の受付は作らない。[isMain] なら、交通事故と DPC の患者を作り、算定ナビを使い始める */
        fun fill(patients: List<DemoPatient>, returning: DemoPatient? = null, isMain: Boolean = false) {
            val doctorIds = listOf(staff("架空 一郎", "カクウ イチロウ", "医師", "doctor1"), staff("架空 桜", "カクウ サクラ", "医師", "doctor2"))
            for ((occupation, name, account) in STAFF) staff(name.first, name.second, occupation, account)
            val doctors = listOf("doctor1", "doctor2").map { signIn("$it@$domain") }
            val clerk = signIn("clerk@$domain")
            val nurse = signIn("nurse1@$domain")

            val departments = listOf("内科", "整形外科").map { register("registerDepartment", "name" to it) }
            val purposes = listOf("初診", "再診").mapIndexed { i, purpose -> register("registerVisitPurpose", "name" to purpose, "sortOrder" to i + 1) }
            val general = register("registerWard", "name" to "3 階一般病棟", "wardType" to "一般", "isCommunityCare" to false)
            val care = register("registerWard", "name" to "4 階地域包括ケア病棟", "wardType" to "地域包括ケア", "isCommunityCare" to true)
            fun room(ward: Long, name: String, beds: Int, vararg more: Pair<String, Any?>) = admin.mutate("registerRoom", "wardId" to ward, "input" to mapOf("name" to name, "bedCount" to beds, *more), select = "id").recordId
            val shared = room(general, "301", 4)
            val single = room(general, "302", 1, "areaPerBed" to "12.5", "roomCharge" to "5000")
            val careRoom = room(care, "401", 4)
            for (name in listOf("402", "403", "404")) room(care, name, 4)
            val masters = Masters()
            hospitalMasters(doctors[0], masters)
            wardStandard(general, "一般病棟入院基本料（急性期一般入院料６）", DemoMasters.WARD_STANDARD, 1, 10, "nursingNeedType" to "Ⅰ")
            wardStandard(care, "地域包括ケア病棟入院料４", "地包ケア４", 11, 13, "nursingNeedType" to "Ⅰ")

            fun enroll(i: Int, patient: DemoPatient): Long {
                val input = mapOf(
                    "patientNumber" to "%05d".format(i + 1), "name" to patient.name, "kana" to patient.kana, "birthDate" to patient.birthDate, "sex" to patient.sex,
                    "postalCode" to "000-0000", "address" to "東京都架空区2-${i + 1}", "phoneNumber" to "03-0000-${"%04d".format(i + 1)}",
                )
                val id = clerk.mutate("registerPatient", "input" to input, select = "patient { id }")["patient"].recordId
                val insurance = mapOf("insuranceSystem" to "協会", "insurerNumber" to "99999997", "symbol" to "架空", "number" to "${i + 1}", "relationship" to "本人", "burdenRate" to 3, "validFrom" to "2026-04-01")
                clerk.mutate("registerHealthInsurance", "patientId" to id, "input" to insurance, select = "insurance { id }")
                return id
            }
            val ids = patients.mapIndexed(::enroll)
            val (inpatients, outpatients) = ids.take(INPATIENTS) to ids.drop(INPATIENTS)

            fun visit(patient: Long, doctor: Int, purpose: Int, date: LocalDate, time: String) = clerk.mutate(
                "registerSession", "patientId" to patient, "input" to mapOf("visitPurposeId" to purposes[purpose], "doctorId" to doctorIds[doctor], "scheduledAt" to at(date, time)),
                select = "session { id }",
            )["session"].recordId
            // 受付の一覧の待ち時間が一度に延びないように、朝から夕方までに散らす
            val visits = outpatients.mapIndexed { i, patient -> visit(patient, i % 2, i % 2, today, VISIT_TIMES[i]) }
            visit(outpatients.first(), 0, 1, today.plusDays(7), "10:00")

            fun admission(patient: Long, doctor: Int, department: Int, on: LocalDate, ward: Long, room: Long, bed: Int) = clerk.mutate(
                "planHospitalization", "patientId" to patient,
                "input" to mapOf("admittedOn" to "$on", "wardId" to ward, "roomId" to room, "bedPosition" to bed, "departmentId" to departments[department], "doctorId" to doctorIds[doctor], "admissionSource" to "自宅"),
                select = "hospitalization { id }",
            )["hospitalization"].recordId
            fun admit(patient: Long, doctor: Int, department: Int, daysAgo: Long, ward: Long, room: Long, bed: Int): Long {
                val on = today.minusDays(daysAgo)
                val time = if (daysAgo == 0L) AppClock.now() else at(on, "10:00")
                return admission(patient, doctor, department, on, ward, room, bed).also { clerk.mutate("completeAdmission", "id" to it, "admittedAt" to time, select = "hospitalization { id }") }
            }
            val pneumonia = admit(inpatients[0], 0, 0, 3, general, shared, 1)
            val fracture = admit(inpatients[1], 1, 1, 5, general, single, 1)
            val recovering = admit(inpatients[2], 0, 0, 12, care, careRoom, 1)
            admission(inpatients[3], 1, 1, today.plusDays(3), general, shared, 2)
            drainQueue()

            // 外来のオーダー。受諾していないものも残し、受諾の画面を試せるようにする
            val outpatient = Orders(doctors[0], "sessionId" to visits[0])
            outpatient.disease(outpatients[0], "204", "外来", today)
            outpatient.prescribe("院外", null, masters.medicine("102"))
            nurse.accept(outpatient.order("orderLabTests", "items" to masters.labTests.map { mapOf("labTestId" to it) }))
            val orthopedic = Orders(doctors[1], "sessionId" to visits[1])
            orthopedic.disease(outpatients[1], "203", "外来", today)
            orthopedic.order("orderImaging", "imagingDeviceId" to masters.xray, "bodyPartOptionId" to masters.chest, "directions" to listOf("正面"), "imageCount" to 1)
            orthopedic.order("requestAccounting", "items" to listOf(mapOf("procedureCode" to DemoMasters.TREATMENT)))
            Orders(doctors[0], "sessionId" to visits[2]).order("orderPhysiologicalTests", "items" to listOf(mapOf("procedureCode" to DemoMasters.CARDIOGRAM)))

            // 入院のオーダー
            for ((stay, daysAgo) in listOf(pneumonia to 3L, fracture to 5L, recovering to 12L)) nurse.accept(Orders(doctors[0], "hospitalizationId" to stay).meals(today.minusDays(daysAgo), masters.rice))
            val internal = Orders(doctors[0], "hospitalizationId" to pneumonia)
            internal.disease(inpatients[0], "202", "入院", today.minusDays(3))
            nurse.accept(internal.inject(masters.medicine("105"), days = 3))
            internal.order("orderImaging", "imagingDeviceId" to masters.ct, "bodyPartOptionId" to masters.chest)
            internal.order("orderLabTests", "items" to masters.labTests.map { mapOf("labTestId" to it, "isUrgent" to true) })
            val surgical = Orders(doctors[1], "hospitalizationId" to fracture)
            val broken = surgical.disease(inpatients[1], "203", "入院", today.minusDays(5))
            nurse.accept(
                surgical.order(
                    "orderRehabilitation", "diseaseCategory" to "運動器", "patientDiseaseId" to broken, "startReason" to "手術日", "startDateForLimit" to "${today.minusDays(5)}",
                    "hasPt" to true, "ptContent" to "架空の歩行の訓練", "goal" to "架空の目標：杖で歩く",
                ),
            )
            surgical.order("orderTransfusion", "facilityMedicineId" to masters.medicine("106"), "units" to 2, "scheduledTime" to "14:00", "isBloodTypeConfirmed" to true)
            val chronic = Orders(doctors[0], "hospitalizationId" to recovering)
            chronic.disease(inpatients[2], "201", "入院", today.minusDays(12))
            nurse.accept(chronic.prescribe("院内", "定期", masters.medicine("101"), masters.medicine("103")))

            // 前から通っている患者。1 か月前と 2 か月前の、診察を終えた外来がある
            if (returning != null) {
                val patient = enroll(patients.size, returning)
                for ((purpose, monthsAgo) in listOf(2L, 1L).withIndex()) {
                    val date = today.minusMonths(monthsAgo)
                    val session = visit(patient, 0, purpose, date, "10:00")
                    val past = Orders(doctors[0], "sessionId" to session)
                    if (purpose == 0) past.disease(patient, "201", "外来", date)
                    past.examine("S: 架空の頭痛がある（$monthsAgo か月前）\nO: 血圧 150/90\nA: 架空の高血圧症\nP: 架空の降圧錠を続ける") { nurse.accept(past.prescribe("院外", null, masters.medicine("101"))) }
                }
            }
            drainQueue()
            if (isMain) {
                var next = patients.size + 1
                val desk = AccidentDesk(
                    admin, clerk, doctors[1], today, { name, kana, birthDate, sex -> enroll(next++, DemoPatient(name, kana, birthDate, sex)) },
                    { patient, isFirst, date -> visit(patient, 1, if (isFirst) 0 else 1, date, "11:00") }, { files.save(id, "application/pdf", it.inputStream()).key }, drainQueue,
                )
                DemoAccidents(desk).fill(inpatients[1], fracture, today.minusDays(5))

                // 患者を入れない病棟。画面から入院させて、病棟の種類と医療区分で変わる入院料を試す
                val recovery = register("registerWard", "name" to "6 階回復期リハ病棟", "wardType" to "回復期リハ", "isCommunityCare" to false)
                wardStandard(recovery, "回復期リハビリテーション病棟入院料５", "回５", 12, 15)
                room(recovery, "601", 4)
                room(recovery, "602", 1)
                val longTerm = register("registerWard", "name" to "7 階療養病棟", "wardType" to "療養", "isCommunityCare" to false)
                wardStandard(longTerm, "療養病棟入院基本料（療養病棟入院料２）", "療養入院", 13, 20)
                room(longTerm, "701", 4)
                room(longTerm, "702", 1, "areaPerBed" to "10.5", "roomCharge" to "4000")

                // DPC の対象病棟に入院中。分類を決め、昨日までの費用を取り込んである（UC-008、UC-063、UC-064）
                // 基礎係数と機能評価係数Ⅰは告示の値（resources/dpc/SOURCES.md）。機能評価係数Ⅱと救急補正係数は、病院ごとに決まるので、架空の値
                admin.mutate(
                    "registerDpcHospitalCoefficient", "effectiveFrom" to DemoMasters.FROM,
                    "input" to mapOf("basic" to "1.0283", "function1" to "0.0190", "function2" to "0.0500", "emergency" to "0.0100", "transition" to "0.0000"), select = "total",
                )
                val dpcWard = register("registerWard", "name" to "5 階 DPC 病棟", "wardType" to "一般", "isCommunityCare" to false, "isDpc" to true)
                wardStandard(dpcWard, "一般病棟入院基本料（急性期一般入院料６）", DemoMasters.WARD_STANDARD, 14, 10, "nursingNeedType" to "Ⅰ")
                val patient = enroll(next++, DemoPatient("架空 包括", "カクウ ホウカツ", "1952-03-15", "女"))
                val admittedOn = today.minusDays(6)
                val stay = admit(patient, 1, 1, 6, dpcWard, room(dpcWard, "501", 4), 1)
                nurse.accept(Orders(doctors[1], "hospitalizationId" to stay).meals(admittedOn, masters.rice))
                val disease = mapOf("diseaseCode" to DemoMasters.DPC_DISEASE, "isMain" to true, "scope" to "入院", "startDate" to admittedOn, "dpcRole" to "医療資源を最も投入")
                doctors[1].mutate("registerPatientDisease", "patientId" to patient, "input" to disease, select = "disease { id }")
                doctors[1].mutate(
                    "requestAccounting", "header" to mapOf("hospitalizationId" to stay, "startDate" to today.minusDays(4), "acceptsWarnings" to true),
                    "input" to mapOf("items" to listOf(mapOf("procedureCode" to DemoMasters.TREATMENT))), select = "order { id }",
                )
                drainQueue()
                doctors[1].mutate("decideDpcCoding", "hospitalizationId" to stay, "classificationCode" to DemoMasters.DPC_CLASSIFICATION, select = "periodStart")
                clerk.mutate("importInpatientCosts", "hospitalizationId" to stay, "from" to admittedOn, "to" to today.minusDays(1), select = "id")
                drainQueue()

                // 算定ナビは、この医療機関だけで使う（NFR-056）
                admin.mutate("updateMedicalInstitution", "input" to institution + ("hintStartedOn" to today.withDayOfMonth(1)), select = "id")
                val hints = DemoHints(clerk, today, drainQueue)
                fun target(i: Int) = HintVisit(doctors[i % 2], outpatients[i], visits[i])
                hints.withoutDisease(target(2))
                // 同じ月の 1 回目。1 日に入れたときは、今日の朝にする
                val earlier = if (today.dayOfMonth == 1) today to "08:30" else today.minusDays(1) to "10:00"
                hints.plan(target(3), visit(outpatients[3], 1, 0, earlier.first, earlier.second))
                // 初診料を算定した月は、生活習慣病管理料を算定できない（B001-3-3 の通知）ので、先月に初診がある患者にする
                hints.omission(target(5), visit(outpatients[5], 1, 0, today.minusMonths(1), "10:00"))
                DemoForeigners(admin, doctors[0], clerk, signIn("pharmacist@$domain"), today).fill(outpatients[3], masters.medicine("102"))
                drainQueue()
            }
            // 見本は毎朝 5 時に作り直すので、夜中の 0 時から 5 時までは、ここで作る翌日の受付が「今日の受付」になる
            for ((i, patient) in outpatients.withIndex()) visit(patient, i % 2, 1, today.plusDays(1), VISIT_TIMES[i])
        }

        fun showcase() = DemoShowcase(today, ShowcaseDesk(DemoShowcase.ACCOUNTS.associateWith { signIn("$it@$domain") }, password, { name, type -> files.save(id, type, DemoShowcase.image(name)).key }, drainQueue)).fill()

        /** 病棟の届出。入院料の区分は、病床の数と看護師の配置に合い、ほかの実績の条件が少ないものにする */
        private fun wardStandard(ward: Long, name: String, notation: String, number: Int, nursingRatio: Int, vararg more: Pair<String, Any?>) = register(
            "registerAcceptedStandard", "name" to name, "notation" to notation, "wardId" to ward, "nursingRatio" to nursingRatio,
            "acceptanceNumber" to "架空 第 $number 号", "acceptedOn" to DemoMasters.FROM, "validFrom" to DemoMasters.FROM, *more,
        )

        /** 支払方法、保険外診療、施設基準、セット、テンプレートなど。名称も金額も架空のもの */
        private fun hospitalMasters(doctor: DemoApi, masters: Masters) {
            for ((i, method) in listOf("現金", "クレジットカード").withIndex()) register("registerPaymentMethod", "name" to method, "sortOrder" to i + 1, "isDefaultOutpatient" to (i == 0), "isDefaultInpatient" to (i == 0))
            register("registerNonInsuredService", "name" to "架空の診断書", "category" to "文書料", "isPosted" to true, "priceWithTax" to "3300", "taxRate" to 10)
            register("registerNonInsuredService", "name" to "架空の個室の利用", "category" to "室料", "selectiveKind" to "選定療養", "needsConsent" to true, "isPosted" to true, "priceWithTax" to "5000", "taxRate" to 10)

            // 条件は国のマスターと同じく、すべての医療機関に共通で、DemoMasters が入れる
            register("registerAcceptedStandard", "name" to "架空の連携加算", "notation" to DemoMasters.HOSPITAL_STANDARD, "acceptanceNumber" to "架空 第 2 号", "acceptedOn" to DemoMasters.FROM, "validFrom" to DemoMasters.FROM)

            // 届出の略称は、基本診療料と特掲診療料の施設基準の届出に関する通知のもの
            for ((i, standard) in (listOf("電子的診療情報連携体制整備加算１" to "外医ＤＸ１", "外来・在宅ベースアップ評価料（Ⅰ）" to "外在ベⅠ", "運動器リハビリテーション料（Ⅰ）" to "運Ⅰ", "ＣＴ撮影及びＭＲＩ撮影" to "Ｃ・Ｍ") + INPATIENT_STANDARDS).withIndex())
                register("registerAcceptedStandard", "name" to standard.first, "notation" to standard.second, "acceptanceNumber" to "架空 第 ${i + 21} 号", "acceptedOn" to DemoMasters.FROM, "validFrom" to DemoMasters.FROM)

            admin.mutate("importFacilityMedicines", "csv" to DemoPrices.formularyCsv(), select = "registered").let { check(it["registered"].asInt() == DemoPrices.formulary.size) { "登録できない採用薬の見本があります" } }
            admin.mutate("registerLabTestGroup", "name" to "架空の炎症のセット", "labTestIds" to masters.labTests, select = "group { id }")
            for (folder in listOf("紹介状", "同意書", "検査結果")) admin.mutate("registerPatientFileFolder", "name" to folder, select = "id")
            register("registerNursingProblem", "largeItem" to "安全", "middleItem" to "転倒", "smallItem" to "歩くときのふらつき", "template" to "目標：架空の期間、転倒しない\n計画：移動のときに付き添う")
            register("registerNursingProblem", "largeItem" to "栄養", "middleItem" to "食事", "smallItem" to "食事の量が少ない", "template" to "目標：食事を半分以上とる\n計画：食事の量を毎食記録する")
            val types = admin.query("clinicalDocumentTypes", select = "id name").associate { it["name"].asString() to it.recordId }
            register("registerRecordTemplate", "clinicalDocumentTypeId" to types.getValue("入院"), "name" to "架空の入院時記録", "content" to "主訴：\n現病歴：\n身体所見：\n方針：")
            register("registerRecordTemplate", "clinicalDocumentTypeId" to types.getValue("看護"), "name" to "架空の看護記録", "content" to "観察：\n実施したこと：\n患者の反応：")

            fun folder(name: String, parent: Long? = null) = doctor.mutate("registerOrderSetFolder", "name" to name, "parentFolderId" to parent, select = "id").recordId
            fun set(name: String, kind: String, folder: Long, vararg items: Pair<String, String>) = doctor.mutate(
                "registerOrderSet", "input" to mapOf("name" to name, "kind" to kind, "orderSetFolderId" to folder, "items" to items.map { (itemKind, content) -> mapOf("itemKind" to itemKind, "content" to content) }),
                select = "orderSet { id }",
            )
            val common = folder("架空の共通セット")
            val prescription = """{"type":"処方","input":{"dispensing":"院外","rps":[{"dosageForm":"内用","usageNote":"1 日 3 回毎食後","days":5,"items":[{"facilityMedicineId":${masters.medicine("102")},"dose":"3"}]}]}}"""
            set("架空のかぜ", "外来診療録", folder("かぜ", common), "記録" to "S: 架空ののどの痛みがある\nP: 架空の解熱鎮痛錠を出す", "傷病名" to """{"diseaseCode":"204"}""", "オーダー" to prescription)
            val tests = """{"type":"検体検査","input":{"items":[${masters.labTests.joinToString(",") { """{"labTestId":$it}""" }}]}}"""
            set("架空の入院時の検査", "入院オーダー", folder("入院", common), "オーダー" to tests, "オーダー" to """{"type":"生体検査","input":{"items":[{"procedureCode":"${DemoMasters.CARDIOGRAM}"}]}}""")
            set("架空の処置", "会計", common, "算定項目" to """{"procedureCode":"${DemoMasters.TREATMENT}"}""")
            set("架空の処置の依頼", "会計依頼", common, "算定項目" to """{"procedureCode":"${DemoMasters.TREATMENT}"}""")
        }

        private fun DemoApi.accept(order: Long) = mutate("acceptOrders", "ids" to listOf(order), select = "order { id }")

        /** 院内マスター */
        private inner class Masters {
            private val medicines = DemoMasters.MEDICINES.associate { medicine ->
                val blood = if (medicine.unit == "袋") arrayOf<Pair<String, Any?>>("bloodKind" to "赤血球・全血", "bloodUnitsPerBag" to 2, "bloodVolumeMl" to 280, "bloodSourceVolumeMl" to 400) else emptyArray()
                medicine.code to register("registerFacilityMedicine", "medicineCode" to medicine.code, "name" to medicine.name, "dosageForms" to medicine.form, "unit" to medicine.unit, *blood)
            }
            val labTests = listOf(
                listOf("name" to "架空の白血球数", "testCode" to "K001", "unit" to "/μL", "maleLowerLimit" to "3000", "maleUpperLimit" to "9000", "femaleLowerLimit" to "3000", "femaleUpperLimit" to "9000"),
                listOf("name" to "架空の炎症反応", "testCode" to "K002", "unit" to "mg/dL", "decimalPlaces" to 2, "maleUpperLimit" to "0.30", "femaleUpperLimit" to "0.30"),
            ).mapIndexed { i, test -> register("registerLabTest", *test.toTypedArray(), "sortOrder" to i + 1, "procedureCode" to DemoScore.code(if (i == 0) "D005/5" else "D015/1")) }
            val xray = named("架空の一般撮影装置", admin.query("imagingDevices", select = "id name"))
            val ct = named("架空の CT 装置", admin.query("imagingDevices", select = "id name"))
            val chest = named("胸部", admin.query("imagingOptions", "kind" to "部位", select = "id name"))
            val rice = named("米飯", admin.query("mealItems", "category" to "主食", select = "id name"))

            init {
                // 画面では、登録した順に並ぶ
                for (name in INTERNAL_USAGES) register("registerDosageUsage", "name" to name, "isAsNeeded" to false)
                for (name in AS_NEEDED_USAGES) register("registerDosageUsage", "name" to name, "isAsNeeded" to true)
                for (name in EXTERNAL_USAGES) register("registerDosageUsage", "name" to name, "isAsNeeded" to false)
            }

            fun medicine(code: String) = medicines.getValue(code)
            private fun named(name: String, rows: JsonNode) = rows.first { it["name"].asString() == name }.recordId
        }
    }

    /** 医師が、一つの受付か入院に出すオーダー */
    private class Orders(private val doctor: DemoApi, private val target: Pair<String, Long>) {
        fun order(operation: String, vararg input: Pair<String, Any?>, from: LocalDate? = null): Long =
            doctor.mutate(operation, "header" to mapOf(target, "acceptsWarnings" to true) + listOfNotNull(from?.let { "startDate" to "$it" }), "input" to mapOf(*input), select = "order { id }")["order"].recordId

        /** 朝 10 時に入院した日の、昼からの食事 */
        fun meals(admittedOn: LocalDate, staple: Long): Long = order("orderMeal", "startTiming" to "昼", "stapleItemId" to staple, from = admittedOn)

        fun prescribe(dispensing: String, type: String?, vararg medicines: Long): Long {
            val rp = mapOf("dosageForm" to "内用", "days" to 7, "usageNote" to "1 日 3 回毎食後", "items" to medicines.map { mapOf("facilityMedicineId" to it, "dose" to "3") })
            return order("orderPrescription", "dispensing" to dispensing, "prescriptionType" to type, "rps" to listOf(rp))
        }

        /** 診療録を書き、[order] でオーダーを出してから、診察を終える */
        fun examine(record: String, order: () -> Unit) {
            doctor.mutate("openOutpatientRecord", target, select = "isEditable")
            doctor.mutate("saveOutpatientRecord", target, "input" to mapOf("content" to record), select = "id")
            order()
            doctor.mutate("finishConsultation", target, select = "session { id }")
        }

        fun inject(medicine: Long, days: Int): Long {
            val rp = mapOf("injectionTechnique" to "点滴", "timings" to listOf("09:00", "18:00").map { mapOf("scheduledTime" to it) }, "items" to listOf(mapOf("facilityMedicineId" to medicine, "dose" to "500")))
            return order("orderInjection", "days" to days, "rps" to listOf(rp))
        }

        fun disease(patient: Long, code: String, scope: String, from: LocalDate): Long = doctor.mutate(
            "registerPatientDisease", "patientId" to patient, "input" to mapOf("diseaseCode" to code, "isMain" to true, "scope" to scope, "startDate" to "$from"), select = "disease { id }",
        )["disease"].recordId
    }

    private data class DemoPatient(val name: String, val kana: String, val birthDate: String, val sex: String)

    private companion object {
        /** 先頭の 4 人は入院（3 人が入院中、1 人が予定）、ほかは外来 */
        const val INPATIENTS = 4

        /** 入院料の加算の届出。規模の小さい病院でも届け出られるもの。地域加算は届出の対象ではないが、級地をここで決める（Q-611） */
        val INPATIENT_STANDARDS = listOf(
            "診療録管理体制加算２" to "診療録２", "療養環境加算" to "療", "医療安全対策加算２" to "医療安全２", "感染対策向上加算３" to "感染対策３", "患者サポート体制充実加算" to "患サポ",
            "データ提出加算（データ提出加算２）" to "データ提", "地域加算（１級地）" to null,
            "継続的に賃上げに係る取組を実施している保険医療機関の基準" to "入減免",
        )

        val INTERNAL_USAGES = listOf("1 日 1 回朝食後", "1 日 1 回夕食後", "1 日 1 回就寝前", "1 日 2 回朝夕食後", "1 日 3 回毎食後", "1 日 3 回毎食前", "1 日 3 回毎食間")
        val AS_NEEDED_USAGES = listOf("痛いとき", "発熱時", "眠れないとき", "便秘時", "吐き気のとき")
        val EXTERNAL_USAGES = listOf("1 日 1 回貼付", "1 日 2 回塗布", "1 日 3 回塗布", "1 日 4 回点眼", "1 日 4 回うがい")

        val VISIT_TIMES = listOf("09:00", "10:30", "13:00", "14:30", "16:00", "17:00")

        fun at(date: LocalDate, time: String): OffsetDateTime = date.atTime(LocalTime.parse(time)).atZone(JST).toOffsetDateTime()

        val STAFF = listOf(
            Triple("看護師", "架空 花子" to "カクウ ハナコ", "nurse1"), Triple("看護師", "架空 次郎" to "カクウ ジロウ", "nurse2"), Triple("薬剤師", "架空 薫" to "カクウ カオル", "pharmacist"),
            Triple("臨床検査技師", "架空 検" to "カクウ ケン", "laboratory"), Triple("診療放射線技師", "架空 光" to "カクウ ヒカル", "radiology"), Triple("理学療法士", "架空 歩" to "カクウ アユム", "therapist"),
            Triple("管理栄養士", "架空 実" to "カクウ ミノリ", "dietitian"), Triple("医療事務", "架空 文" to "カクウ フミ", "clerk"),
        )

        val RETURNING = DemoPatient("架空 再来", "カクウ サイライ", "1960-09-09", "女")

        val PATIENTS = listOf(
            "イチ" to "1948-02-11", "ニ" to "1955-07-23", "サン" to "1939-11-02", "ヨン" to "1962-05-30", "ゴ" to "1980-04-01", "ロク" to "1991-09-15", "ナナ" to "1973-12-24", "ハチ" to "2001-01-08", "キュウ" to "1966-08-19", "ジュウ" to "1987-03-03",
            "ジュウイチ" to "1944-06-06", "ジュウニ" to "1958-10-10", "ジュウサン" to "1951-01-25", "ジュウヨン" to "1970-02-14", "ジュウゴ" to "1995-05-05", "ジュウロク" to "1983-07-07", "ジュウナナ" to "1977-11-11", "ジュウハチ" to "2010-04-20",
        ).mapIndexed { i, (kana, birthDate) -> DemoPatient("架空 患者${i + 1}", "カクウ カンジャ$kana", birthDate, if (i % 2 == 0) "女" else "男") }
    }
}
