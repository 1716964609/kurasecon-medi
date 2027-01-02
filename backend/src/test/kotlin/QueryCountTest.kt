package com.sunlightjetrans.kurasecon.medi

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.AppenderBase
import com.sunlightjetrans.kurasecon.medi.Masters.disease
import com.sunlightjetrans.kurasecon.medi.Masters.medicine
import com.sunlightjetrans.kurasecon.medi.Masters.procedure
import com.sunlightjetrans.kurasecon.medi.billing.ACCIDENT_LIST
import com.sunlightjetrans.kurasecon.medi.billing.ACCIDENT_MONTH
import com.sunlightjetrans.kurasecon.medi.billing.ACCIDENT_MONTH_ROW
import com.sunlightjetrans.kurasecon.medi.billing.ACCOUNTING
import com.sunlightjetrans.kurasecon.medi.billing.AccidentScene
import com.sunlightjetrans.kurasecon.medi.billing.CALENDAR
import com.sunlightjetrans.kurasecon.medi.billing.CERTIFICATE
import com.sunlightjetrans.kurasecon.medi.billing.COST_ESTIMATE
import com.sunlightjetrans.kurasecon.medi.billing.Certificates
import com.sunlightjetrans.kurasecon.medi.billing.ClaimScene
import com.sunlightjetrans.kurasecon.medi.billing.DPC
import com.sunlightjetrans.kurasecon.medi.billing.DpcScene
import com.sunlightjetrans.kurasecon.medi.billing.HINT
import com.sunlightjetrans.kurasecon.medi.billing.HINT_RULE
import com.sunlightjetrans.kurasecon.medi.billing.HINT_SETTING
import com.sunlightjetrans.kurasecon.medi.billing.HINT_STATISTIC
import com.sunlightjetrans.kurasecon.medi.billing.HintScene
import com.sunlightjetrans.kurasecon.medi.billing.INQUIRY
import com.sunlightjetrans.kurasecon.medi.billing.INSURER_CLAIM
import com.sunlightjetrans.kurasecon.medi.billing.INSURER_PAYMENT
import com.sunlightjetrans.kurasecon.medi.billing.InpatientHintScene
import com.sunlightjetrans.kurasecon.medi.billing.InpatientScene
import com.sunlightjetrans.kurasecon.medi.billing.InquiryScene
import com.sunlightjetrans.kurasecon.medi.billing.InstitutionHintScene
import com.sunlightjetrans.kurasecon.medi.billing.LiabilityScene
import com.sunlightjetrans.kurasecon.medi.billing.NOTICE
import com.sunlightjetrans.kurasecon.medi.billing.NoticeScene
import com.sunlightjetrans.kurasecon.medi.billing.OutpatientScene
import com.sunlightjetrans.kurasecon.medi.billing.PatientClaimScene
import com.sunlightjetrans.kurasecon.medi.billing.PaymentScene
import com.sunlightjetrans.kurasecon.medi.billing.RESIDUAL
import com.sunlightjetrans.kurasecon.medi.billing.ROUTE_SWITCH
import com.sunlightjetrans.kurasecon.medi.billing.StatementScene
import com.sunlightjetrans.kurasecon.medi.billing.ThirdPartyScene
import com.sunlightjetrans.kurasecon.medi.billing.estimateInput
import com.sunlightjetrans.kurasecon.medi.billing.hintSetting
import com.sunlightjetrans.kurasecon.medi.karte.Accidents
import com.sunlightjetrans.kurasecon.medi.karte.EXPLANATION_FORM
import com.sunlightjetrans.kurasecon.medi.karte.EXPLANATION_RECORD
import com.sunlightjetrans.kurasecon.medi.karte.PATIENT_LANGUAGE
import com.sunlightjetrans.kurasecon.medi.karte.TRAFFIC_ACCIDENT
import com.sunlightjetrans.kurasecon.medi.karte.addName
import com.sunlightjetrans.kurasecon.medi.karte.answer
import com.sunlightjetrans.kurasecon.medi.karte.explain
import com.sunlightjetrans.kurasecon.medi.karte.saveForm
import com.sunlightjetrans.kurasecon.medi.karte.speak
import com.sunlightjetrans.kurasecon.medi.karte.usableForm
import com.sunlightjetrans.kurasecon.medi.order.MedicineScene
import com.sunlightjetrans.kurasecon.medi.order.PATIENT_FOREIGN_MEDICINE
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.slf4j.LoggerFactory
import tools.jackson.databind.JsonNode

/** NFR-005：データが増えても、一覧と詳細で発行する SQL の本数は増えない */
class QueryCountTest : KuraseconTest() {
    private val statements = CopyOnWriteArrayList<String>()
    private val logger = LoggerFactory.getLogger("Exposed") as Logger
    private val counter = object : AppenderBase<ILoggingEvent>() {
        override fun append(event: ILoggingEvent) {
            statements += event.formattedMessage
        }
    }

    @BeforeTest
    fun startCounting() {
        counter.start()
        logger.addAppender(counter)
        logger.isAdditive = false
        logger.level = Level.DEBUG
    }

    @AfterTest
    fun stopCounting() {
        logger.level = null
        logger.isAdditive = true
        logger.detachAppender(counter)
    }

    private inner class Reading(private val user: User, private val name: String, private val select: String, private val args: Array<out Pair<String, Any?>>) {
        fun run(): Pair<Int, List<String>> {
            user.query(name, *args, select = select) // ログインの記録など、1 回目だけの SQL を除く
            statements.clear()
            val answer = user.query(name, *args, select = select).toString()
            assertTrue(statements.isNotEmpty(), "SQL を数えられていない")
            return answer.length to statements.toList()
        }

        fun assertConstant(before: Pair<Int, List<String>>) {
            val after = run()
            assertTrue(after.first > before.first, "$name：データが増えていない")
            assertEquals(before.second.size, after.second.size, "$name の SQL が増えた：\n${after.second.joinToString("\n") { it.take(200) }}")
        }
    }

    private fun User.reading(name: String, vararg args: Pair<String, Any?>, select: String = "") = Reading(this, name, select, args)

    /** [add] で 1 件作ったときと、さらに 3 件増やしたときの本数を比べる */
    private fun assertConstant(vararg readings: Reading, add: (Int) -> Unit) {
        add(1)
        val before = readings.map { it.run() }
        (2..4).forEach(add)
        readings.zip(before).forEach { (reading, first) -> reading.assertConstant(first) }
    }

    @Test
    fun `NFR-005 UC-014 患者の一覧と詳細`() {
        val clinic = clinic()
        assertConstant(clinic.admin.reading("patients", select = "patient { id name } hasSameName age")) { clinic.patient() }
    }

    @Test
    fun `NFR-005 UC-099 患者の言語と表記、似た氏名の患者`() {
        val clinic = clinic()
        val ids = (1L..20L).toList()
        assertConstant(
            clinic.admin.reading("patientLanguages", "patientIds" to ids, select = PATIENT_LANGUAGE), clinic.admin.reading("similarPatients", "name" to "KAKUU Taro", select = "patient { patient { id } hasSameName } matchedName"),
        ) {
            val patient = clinic.patient("架空 表記$it")
            clinic.admin.addName(patient, "KAKUU Taro")
            clinic.admin.speak(patient, "英語")
        }
    }

    @Test
    fun `NFR-005 UC-102 説明文書`() {
        val clinic = clinic()
        assertConstant(clinic.admin.reading("explanationForms", select = EXPLANATION_FORM)) { clinic.admin.saveForm("架空の説明$it") }
    }

    @Test
    fun `NFR-005 UC-101 患者の説明の記録と、同意していない説明`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        clinic.admin.speak(patient, "英語")
        val session = clinic.session(patient, doctor)
        assertConstant(
            doctor.reading("explanationRecords", "patientId" to patient, select = EXPLANATION_RECORD), doctor.reading("patientLanguages", "patientIds" to listOf(patient), select = PATIENT_LANGUAGE),
            doctor.reading("explanationForms", select = EXPLANATION_FORM),
        ) {
            val record = doctor.explain(patient, session, clinic.usableForm("架空の説明$it"))["record"].recordId
            doctor.answer(record, "decision" to "同意しない", "decisionReason" to "架空の理由")
            doctor.mutate("confirmExplanation", "id" to record, select = "formName")
        }
    }

    @Test
    fun `NFR-005 UC-100 患者の海外の薬と、院内の辞書`() {
        val scene = MedicineScene(clinic())
        assertConstant(
            scene.pharmacist.reading("patientForeignMedicines", "patientId" to scene.patient, select = PATIENT_FOREIGN_MEDICINE),
            scene.pharmacist.reading("foreignMedicines", "search" to "架空", select = "medicine { id name } ingredients { name facilityMedicineName } needsReview"),
        ) {
            scene.checked("name" to "架空薬$it")
            scene.prescribe(scene.painkiller)
        }
    }

    @Test
    fun `NFR-005 UC-103 患者に伝えた費用の見込み`() {
        val scene = OutpatientScene(this)
        val patient = scene.clinic.patient()
        scene.clinic.insurance(patient)
        assertConstant(scene.clerk.reading("costEstimates", "patientId" to patient, select = COST_ESTIMATE)) {
            val session = scene.visit(patient, "2026-06-${10 + it}T10:00:00+09:00")
            scene.finish(session)
            scene.clerk.mutate("saveCostEstimate", "input" to estimateInput(patient, "sessionId" to session), select = COST_ESTIMATE)
        }
    }

    @Test
    fun `NFR-005 UC-080 UC-081 患者の交通事故と、事故の一覧`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val readings = arrayOf(clinic.admin.reading("patientTrafficAccidents", "patientId" to patient, select = TRAFFIC_ACCIDENT), clinic.admin.reading("trafficAccidentList", select = ACCIDENT_LIST))
        assertConstant(*readings) {
            val accident = Accidents.register(clinic.admin, patient, "accidentDate" to "2026-06-0$it")["accident"].recordId
            Accidents.lumpSum(clinic.admin, patient, accident, company = "架空損害保険 $it")
            clinic.admin.mutate("recordInsurerContact", "accidentId" to accident, "input" to mapOf("direction" to "かけた", "kind" to "その他", "content" to "架空"), select = "notices")
        }
    }

    @Test
    fun `NFR-005 UC-016 受付一覧`() {
        val clinic = clinic()
        val select = "session { id } patient { name } visitPurpose { name } doctor { name } qualification { lastCheck { id result } insuranceConfirmedAt hasOpenDeclaration }"
        assertConstant(clinic.admin.reading("sessions", select = select)) {
            val patient = clinic.patient("架空 資格$it")
            clinic.session(patient, clinic.doctor(), purpose = "架空の目的$it")
            val card = mapOf("name" to "架空 資格$it", "birthDate" to "1980-04-01", "sex" to "女", "insuranceSystem" to "協会", "insurerNumber" to "99999997", "number" to "$it", "relationship" to "本人", "burdenRate" to 3, "validFrom" to "2026-04-01")
            clinic.admin.mutate("placeSimulatedCard", "qualification" to card)
            repeat(2) { clinic.admin.mutate("checkQualificationByCard", select = "check { id }") }
            clinic.admin.mutate("confirmInsuranceManually", "patientId" to patient, "targetKind" to "保険証", select = "id")
            clinic.admin.mutate("declareQualification", "patientId" to patient, "input" to mapOf("content" to "架空の申立て"), select = "id")
        }
    }

    @Test
    fun `NFR-005 UC-001 UC-002 UC-010 UC-013 病院の設定と、院内のマスター`() {
        val clinic = clinic()
        val admin = clinic.admin
        val nursing = admin.query("clinicalDocumentTypes", select = "id name").rows.first { it.text("name") == "看護" }.recordId
        val names = listOf("departments", "visitPurposes", "dosageUsages", "nonInsuredServices", "paymentMethods", "nursingProblems", "patientFileFolders", "recordTemplates")
        val readings = names.map { admin.reading(it, select = "id") } + listOf(
            admin.reading("hospitalSettings", select = "wards { ward { name } rooms { name } }"),
            admin.reading("availableWards", "on" to "2026-06-15", select = "ward { name } rooms { name }"),
            admin.reading("staffMembers", select = "staff { name } permissions"),
            admin.reading("regularPrescriptionPlans", select = "schedule { name } wardIds dates { prescriptionDate }"),
        )
        assertConstant(*readings.toTypedArray()) {
            admin.mutate("registerDosageUsage", "input" to mapOf("name" to "架空の用法$it"), select = "id")
            admin.mutate("registerNonInsuredService", "input" to mapOf("name" to "架空の文書$it", "priceWithTax" to "1000", "taxRate" to 10), select = "id")
            admin.mutate("registerPaymentMethod", "input" to mapOf("name" to "架空の支払$it", "sortOrder" to it), select = "id")
            admin.mutate("registerNursingProblem", "input" to mapOf("largeItem" to "架空$it", "middleItem" to "架空"), select = "id")
            admin.mutate("registerPatientFileFolder", "name" to "架空のフォルダ$it", select = "id")
            admin.mutate("registerRecordTemplate", "input" to mapOf("clinicalDocumentTypeId" to nursing, "name" to "架空の型$it", "content" to "S:"), select = "id")
            clinic.department("架空の科$it")
            clinic.visitPurpose("架空の目的$it")
            val ward = clinic.ward("架空病棟$it")
            clinic.room(ward)
            val pharmacist = clinic.staff(occupation = "薬剤師")
            clinic.doctor("職員の招待").mutate("grantPermission", "staffId" to pharmacist.staffId, "permission" to "定期処方締切の設定", select = "permissions")
            val rule = mapOf(
                "name" to "架空の定期処方$it", "cycleDays" to 7, "prescriptionWeekday" to "水", "deadlineDaysBefore" to 2, "deadlineTime" to "17:00",
                "appliedFrom" to "2026-06-15", "wardIds" to listOf(ward),
            )
            pharmacist.mutate("registerRegularPrescriptionSchedule", "input" to rule, select = "schedule { id }")
        }
    }

    @Test
    fun `NFR-005 UC-007 UC-019 UC-020 UC-021 制度と、患者の保険と公費`() {
        val clinic = clinic()
        val admin = clinic.admin
        val patient = clinic.patient()
        val burden = mapOf("scope" to "外来", "calculationType" to "負担なし", "counterRounding" to "10円未満四捨五入", "claimRounding" to "1円未満四捨五入")
        assertConstant(
            admin.reading("publicSubsidies", select = "subsidy { name } burdenRules { calculationType }"),
            admin.reading("patientSubsidies", "patientId" to patient, select = "patientSubsidy { id } subsidy { name } warnings"),
            admin.reading("insuranceCombinations", "patientId" to patient, "on" to "2026-04-10", select = "id name"),
            admin.reading("patientInsurances", "patientId" to patient, select = "healthInsurances { insurance { id } }"),
            admin.reading("patientLimits", "patientId" to patient, select = "ceilingAmounts { id }"),
        ) {
            val month = "2026-0${it + 3}"
            clinic.insurance(patient, 3, "number" to "$it", "validFrom" to "$month-01", "validTo" to "$month-28")
            admin.mutate("saveCeilingAmount", "patientId" to patient, "input" to mapOf("incomeCategory" to "区分ウ", "validFrom" to "$month-01", "validTo" to "$month-28"), select = "id")
            val subsidy = mapOf(
                "name" to "架空の制度$it", "issuer" to "架空", "lawNumber" to "9$it", "appliesToOutpatient" to true, "appliesToInpatient" to true,
                "validFrom" to "2026-04-01", "burdenRules" to listOf(burden),
            )
            val id = admin.mutate("registerPublicSubsidy", "input" to subsidy, select = "subsidy { id }")["subsidy"].recordId
            admin.mutate(
                "registerPatientSubsidy", "patientId" to patient,
                "input" to mapOf("publicSubsidyId" to id, "payerNumber" to "99999997", "validFrom" to "2026-04-01"), select = "patientSubsidy { id }",
            )
        }
    }

    @Test
    fun `NFR-005 UC-023 入院中と入院予定の一覧`() {
        val clinic = clinic()
        val select = "hospitalization { id } patient { name } ward { name } room { name } department { name } doctor { name } insuranceName dayNumber"
        assertConstant(
            clinic.admin.reading("inpatients", select = select),
            clinic.admin.reading("plannedHospitalizations", "status" to "入院予定", select = select),
        ) {
            val ward = clinic.ward("架空病棟$it")
            val more = arrayOf("wardId" to ward, "roomId" to clinic.room(ward), "departmentId" to clinic.department("架空の科$it"))
            clinic.admit(clinic.patient(), clinic.doctor(), "2026-06-15", *more)
            clinic.plan(clinic.patient(), clinic.doctor(), "2026-06-20", *more)
        }
    }

    @Test
    fun `NFR-005 UC-015 UC-022 UC-024 UC-026 UC-028 入院の履歴、移動、他院の受診、記録`() {
        val clinic = clinic()
        val admin = clinic.admin
        val patient = clinic.patient()
        val id = clinic.admit(patient, clinic.doctor(), "2026-06-10")
        val type = admin.query("clinicalDocumentTypes", select = "id name").rows.first { it.text("name") == "看護" }.recordId
        val record = admin.mutate(
            "addInpatientRecord", "hospitalizationId" to id, "input" to mapOf("clinicalDocumentTypeId" to type, "content" to "初め"), select = "record { id }",
        )["record"].recordId
        assertConstant(
            admin.reading("inpatientRecords", "hospitalizationId" to id, select = "record { content } type { name } author { name }"),
            admin.reading("documentRevisions", "clinicalDocumentId" to record, select = "revision { content } editedBy { name }"),
            admin.reading("movementHistory", "hospitalizationId" to id, select = "locations { id } departments { id }"),
            admin.reading("outsideVisits", "hospitalizationId" to id, select = "outsideVisit { id } explanation"),
            admin.reading("priorHospitalizations", "patientId" to patient, select = "id institutionName"),
            admin.reading("priorHospitalizationSheet", "hospitalizationId" to id, select = "priorHospitalizations { id }"),
            admin.reading("patientFiles", "patientId" to patient, select = "id title"),
            admin.reading("receiptRemarks", "patientId" to patient, select = "text"),
        ) {
            val nurse = clinic.staff(occupation = "看護師")
            val content = mapOf("clinicalDocumentTypeId" to type, "content" to "架空の記録$it")
            nurse.mutate("addInpatientRecord", "hospitalizationId" to id, "input" to content, select = "record { id }")
            nurse.mutate("updateInpatientRecord", "id" to record, "input" to content, select = "record { id }")
            val ward = clinic.ward("移動先$it")
            val move = mapOf("movedAt" to "2026-06-1${it}T10:00:00+09:00", "wardId" to ward, "roomId" to clinic.room(ward))
            val plan = admin.mutate("planTransfer", "hospitalizationId" to id, "input" to move, select = "id").recordId
            admin.mutate("completeTransfer", "id" to plan, select = "hospitalization { id }")
            val visit = mapOf(
                "visitedOn" to "2026-06-1$it", "institutionName" to "架空眼科$it", "institutionCode" to "999999$it", "departmentName" to "眼科", "reason" to "架空の検査",
                "claim" to emptyMap<String, Any?>(),
            )
            admin.mutate("registerOutsideVisit", "hospitalizationId" to id, "input" to visit, select = "outsideVisit { id }")
            val prior = mapOf("institutionName" to "架空第二病院", "admittedOn" to "2025-0$it-01", "dischargedOn" to "2025-0$it-05", "source" to "退院証明書")
            admin.mutate("registerPriorHospitalization", "patientId" to patient, "input" to prior, select = "id")
            val key = admin.upload("架空$it".toByteArray(), "image/png").second.text("key")
            admin.mutate("savePatientFile", "patientId" to patient, "storageKey" to key, "input" to mapOf("title" to "写真$it"), select = "id")
            drainQueue()
        }
    }

    @Test
    fun `NFR-005 UC-027 UC-029 外来診療録、確認の依頼、病名`() {
        val clinic = clinic()
        val admin = clinic.admin
        Masters.register(admin, "2026-04-01", "diseases" to (1..4).map { disease("999900$it", "架空炎$it") })
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        val today = clinic.session(patient, doctor, "2026-06-15T18:00:00+09:00", "今日の目的")
        assertConstant(
            doctor.reading("outpatientRecord", "sessionId" to today, select = "record { id } pastRecords { content }"),
            doctor.reading("patientSessions", "patientId" to patient, select = "sessions { visitPurpose { name } doctor { name } hasRecord } hasMore"),
            doctor.reading("patientDiseases", "patientId" to patient, select = "disease { displayName } modifiers { name } master { icd10Code }"),
            doctor.reading("searchDiseases", "keyword" to "架空", select = "name"),
            doctor.reading("confirmationRequests", "doctorId" to doctor.staffId, select = "patient { name } alerts { allergyNames } requestedByName currentContent diseaseName diseaseStartDate"),
        ) {
            val session = clinic.session(patient, doctor, "2026-06-15T1$it:00:00+09:00", "架空の目的$it")
            doctor.mutate("openOutpatientRecord", "sessionId" to session, select = "isEditable")
            doctor.mutate("saveOutpatientRecord", "sessionId" to session, "input" to mapOf("content" to "架空の記録$it"), select = "id")
            val modifiers = listOf(mapOf("code" to "900$it", "name" to "急性$it", "position" to "接頭語"))
            val input = mapOf("diseaseCode" to "999900$it", "startDate" to "2026-06-01", "scope" to "入院・外来", "modifiers" to modifiers)
            clinic.staff().mutate("registerPatientDisease", "patientId" to patient, "input" to input, "doctorId" to doctor.staffId, select = "disease { id }")
            // 別の患者の、職員が書いた診療録
            val other = clinic.session(clinic.patient(), doctor)
            val clerk = clinic.staff()
            clerk.mutate("openOutpatientRecord", "sessionId" to other, select = "isEditable")
            clerk.mutate("saveOutpatientRecord", "sessionId" to other, "input" to mapOf("content" to "架空の代行入力$it"), select = "id")
            if (it > 1) Masters.register(admin, "2026-0${it + 5}-01", "diseases" to listOf(disease("888800$it", "架空症$it")))
        }
    }

    @Test
    fun `NFR-005 UC-010 UC-011 UC-012 採用薬、検査、オーダーセット`() {
        val clinic = clinic()
        val admin = clinic.admin
        Masters.register(
            admin, "2026-06-01", "medicines" to (1..4).map { medicine("$it") }, "procedures" to (1..4).map { procedure("$it") },
        )
        val old = clinic.doctor()
        assertConstant(
            admin.reading("facilityMedicines", "search" to "架空", select = "facilityMedicine { name } medicine { name }"),
            admin.reading("facilityMedicines", "includesAll" to true, select = "facilityMedicine { name } medicine { name } isUsable"),
            admin.reading("orderSets", "includesAll" to true, select = "orderSet { name } items { content displayName }"),
            admin.reading("labTests", select = "name"),
            admin.reading("labTestGroups", select = "group { name } labTests { name }"),
            admin.reading("orderSets", select = "orderSet { name } items { content displayName }"),
            admin.reading("mealItems", select = "name"),
            admin.reading("imagingDevices", select = "name"),
            admin.reading("imagingOptions", select = "name"),
        ) {
            admin.mutate("registerMealItem", "input" to mapOf("category" to "主食", "name" to "架空の主食$it"), select = "id")
            admin.mutate("registerImagingDevice", "input" to mapOf("name" to "架空の装置$it", "method" to "透視", "isDigital" to true), select = "id")
            admin.mutate("registerImagingOption", "input" to mapOf("kind" to "方向", "name" to "架空の方向$it"), select = "id")
            val input = mapOf("medicineCode" to "$it", "name" to "架空の採用薬$it", "kana" to "カクウ", "dosageForms" to "内用", "unit" to "錠")
            admin.mutate("registerFacilityMedicine", "input" to input, select = "id")
            val test = admin.mutate("registerLabTest", "input" to mapOf("name" to "架空の検査$it", "procedureCode" to "$it"), select = "id").recordId
            admin.mutate("registerLabTestGroup", "name" to "架空の組$it", "labTestIds" to listOf(test), select = "labTests { id }")
            old.mutate("registerOrderSet", "input" to orderSet("架空のセット$it", "$it"), select = "orderSet { id }")
        }
    }

    @Test
    fun `NFR-005 UC-045 展開したセットと、項目の名称`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        Masters.register(
            clinic.admin, "2026-06-01", "procedures" to (1..4).map { procedure("$it") }, "medicines" to (1..4).map { medicine("$it") }, "diseases" to (1..4).map { disease("999900$it") },
        )
        val tests = (1..4).map { clinic.admin.mutate("registerLabTest", "input" to mapOf("name" to "架空の検査$it"), select = "id").recordId }
        val medicines = (1..4).map { clinic.medicine("$it") }
        fun input(count: Int) = mapOf(
            "name" to "架空のセット", "kind" to "外来診療録", "validFrom" to "2026-07-01",
            "items" to (1..count).flatMap {
                listOf(
                    "算定項目" to """{"procedureCode":"$it"}""", "傷病名" to """{"diseaseCode":"999900$it"}""", "オーダー" to """{"type":"検体検査","input":{"items":[{"labTestId":${tests[it - 1]}}]}}""",
                    "オーダー" to """{"type":"処方","input":{"dispensing":"院内","rps":[{"dosageForm":"内用","usageNote":"毎食後","days":5,"items":[{"medicineCode":"$it","dose":"1"},{"facilityMedicineId":${medicines[it - 1]},"dose":"1"}]}]}}""",
                ).map { (kind, content) -> mapOf("itemKind" to kind, "content" to content) }
            },
        )
        val set = doctor.mutate("registerOrderSet", "input" to input(1), select = "orderSet { id }")["orderSet"].recordId
        assertConstant(
            doctor.reading("expandOrderSet", "orderSetId" to set, "startDate" to "2026-07-01", select = "items { displayName unusableCodes }"),
            doctor.reading("orderSets", "on" to "2026-07-01", select = "items { displayName }"),
        ) { doctor.mutate("updateOrderSet", "id" to set, "input" to input(it), select = "orderSet { id }") }
    }

    private fun orderSet(name: String, code: String) =
        mapOf("name" to name, "kind" to "外来診療録", "items" to listOf(mapOf("itemKind" to "算定項目", "content" to """{"procedureCode":"$code"}""")))

    @Test
    fun `NFR-005 UC-012 A1 使えなくなったコードを含むセットの一覧`() {
        val clinic = clinic()
        val codes = (1..4).map { "$it" }
        Masters.register(clinic.admin, "2026-06-01", "procedures" to (codes + "5").map { procedure(it) })
        Masters.register(clinic.admin, "2027-06-01", "procedures" to listOf(procedure("5")), "abolishedCodes" to codes)
        assertConstant(clinic.admin.reading("orderSetsWithAbolishedCodes", "on" to "2027-06-01", select = "orderSet { name } codes")) {
            clinic.doctor().mutate("registerOrderSet", "input" to orderSet("架空のセット$it", "$it"), select = "orderSet { id }")
        }
    }

    @Test
    fun `NFR-005 UC-005 UC-006 UC-009 算定ルール、薬の特別の料金、改定で計算し直す会計`() {
        val clinic = clinic()
        val admin = clinic.admin
        val revision = Masters.register(
            admin, "2026-06-01", "procedures" to (1..4).map { procedure("$it") }, "medicines" to (1..4).map { medicine("$it", price = "100.00") },
        )
        val service = admin.mutate("registerNonInsuredService", "input" to mapOf("name" to "架空の文書料", "priceWithTax" to "3300", "taxRate" to 10, "needsConsent" to false, "isPosted" to true), select = "id").recordId
        assertConstant(
            admin.reading("calculationRules", "scoreTableRevisionId" to revision, select = "id source"),
            admin.reading("calculationRulePage", "scoreTableRevisionId" to revision, "page" to 0, "size" to 100, "keyword" to "架空", select = "total rows { rule { id } procedure { name } relatedProcedure { name } }"),
            admin.reading("chargeStandards", "on" to "2026-06-15", select = "longListedMedicines { id } copaymentLimits { id } mealFees { id }"),
            admin.reading("accountingsToRecalculate", "revisionId" to revision, select = "costCalendarId serviceDate"),
        ) {
            val rule = mapOf(
                "scoreTableRevisionId" to revision, "procedureCode" to "$it", "ruleType" to "算定回数", "unit" to "月", "maxCount" to 1, "source" to "架空の通知",
            )
            admin.mutate("registerCalculationRule", "input" to rule, select = "id")
            val listed = (1..it).map { code -> mapOf("medicineCode" to "$code", "highestGenericPrice" to "49.30", "halfDifference" to "25.35", "insuredPrice" to "74.65") }
            admin.mutate("updateLongListedMedicines", "effectiveFrom" to "2026-06-0$it", "rows" to listed, select = "id")
            // 計算済みのカレンダーだけが、計算し直す会計になる
            val stay = clinic.admit(clinic.patient(), clinic.doctor())
            drainQueue()
            val calendar = admin.query("costCalendars", "hospitalizationId" to stay, select = "id").rows.single().recordId
            admin.mutate("addCalendarUnit", "calendarId" to calendar, "dates" to listOf("2026-06-15"), "input" to mapOf("items" to listOf(mapOf("nonInsuredServiceId" to service))), select = "totalPoints")
        }
    }

    @Test
    fun `NFR-005 UC-074 アレルギーと感染症`() {
        val clinic = clinic()
        val patient = clinic.patient()
        assertConstant(
            clinic.admin.reading("patients", select = "alerts { allergyNames hasInfection }"),
            clinic.admin.reading("patientPrecautions", "patientId" to patient, select = "allergies { name } infections { name } statuses { lastRecordedBy active { name } }"),
            clinic.admin.reading("allergyConfirmations", "patientId" to patient, select = "id kind"),
        ) {
            for (id in listOf(patient, clinic.patient())) {
                val category = listOf("薬剤", "食品", "その他")[it % 3]
                val nurse = clinic.staff()
                nurse.mutate("registerPatientAllergy", "patientId" to id, "input" to mapOf("category" to category, "name" to "架空$it", "startedOn" to "2026-06-01"), select = "allergies { id }")
                nurse.mutate("registerPatientInfection", "patientId" to id, "input" to mapOf("name" to "架空$it", "startedOn" to "2026-06-01"), select = "infections { id }")
            }
        }
    }

    @Test
    fun `NFR-005 UC-030 数値と評価`() {
        val clinic = clinic()
        val admin = clinic.admin
        val patient = clinic.patient()
        val ward = clinic.ward()
        val stay = clinic.admit(patient, clinic.doctor(), "2026-06-01")
        val vitals = admin.query("measurementCategories", select = "category { id } items { item { id } }")[0]
        val category = vitals["category"].recordId
        val item = vitals["items"][0]["item"].recordId
        assertConstant(
            admin.reading("measurementCategories", select = "category { name } items { item { name } options { label } normalRanges { id } }"),
            admin.reading("measurementSheet", "patientId" to patient, "measurementCategoryId" to category, select = "items { item { name } isVisible normalRange { id } }"),
            admin.reading("wardMeasurementSheets", "wardId" to ward, "measurementCategoryId" to category, select = "patient { name } items { item { name } }"),
            admin.reading("measurements", "patientId" to patient, "from" to "2026-06-01", "to" to "2026-06-30", select = "recordedBy values { value }"),
            admin.reading("medicalCategories", "hospitalizationId" to stay, select = "id"),
        ) {
            val new = admin.mutate("registerMeasurementCategory", "name" to "架空の表$it", "sortOrder" to 10, select = "id").recordId
            for (id in listOf(category, new)) {
                val input = mapOf("name" to "架空の項目$it", "inputType" to "単一選択", "options" to listOf(mapOf("label" to "あり")))
                admin.mutate("registerMeasurementItem", "measurementCategoryId" to id, "input" to input, select = "id")
            }
            val value = mapOf("measurementCategoryId" to category, "values" to listOf(mapOf("measurementItemId" to item, "value" to "36.5")))
            clinic.staff().mutate("saveMeasurement", "patientId" to patient, "input" to value, select = "recordedBy")
            clinic.admit(clinic.patient(), clinic.doctor())
            val grade = mapOf("targetCategory" to "架空", "medicalCategory" to 1, "startDate" to "2026-06-0$it", "endDate" to "2026-06-0$it")
            admin.mutate("registerMedicalCategory", "hospitalizationId" to stay, "input" to grade, select = "id")
        }
    }

    @Test
    fun `NFR-005 UC-031 看護計画`() {
        val clinic = clinic()
        val patient = clinic.patient()
        assertConstant(clinic.admin.reading("nursingPlans", "patientId" to patient, select = "plan { plan } problem { largeItem }")) {
            val problem = clinic.admin.mutate("registerNursingProblem", "input" to mapOf("largeItem" to "架空$it"), select = "id").recordId
            clinic.admin.mutate("registerNursingPlan", "patientId" to patient, "input" to mapOf("nursingProblemId" to problem, "plan" to "架空"), select = "plan { id }")
        }
    }

    @Test
    fun `NFR-005 UC-032 AI の下書きと、下書きから作った記録`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val stay = clinic.admit(patient, clinic.doctor(), "2026-06-10")
        assertConstant(
            clinic.admin.reading("aiDrafts", "patientId" to patient, select = "draft { draft } vitals { name measurementItemId }"),
            clinic.admin.reading("aiDrafts", "patientId" to patient, "status" to "確認済", select = "confirmedBy"),
            clinic.admin.reading("inpatientRecords", "hospitalizationId" to stay, select = "record { content } aiConfirmedBy"),
        ) {
            val nurse = clinic.staff()
            val ids = List(2) {
                nurse.mutate("draftFromRecording", "patientId" to patient, "kind" to "看護記録", "recordingKeys" to listOf(nurse.record("体温36.5。")), select = "draft { id }")["draft"].recordId
            }
            nurse.mutate("confirmAiDraft", "id" to ids[0], "input" to mapOf("hospitalizationId" to stay), select = "confirmedBy")
        }
    }

    @Test
    fun `NFR-005 UC-034 UC-046 処方と依頼一覧`() {
        val clinic = clinic()
        Masters.register(clinic.admin, "2026-06-01", "medicines" to (1..4).map { medicine("$it") })
        val patient = clinic.patient()
        val stay = clinic.admit(patient, clinic.doctor(), "2026-06-01")
        val content = "order { id } doctorName createdByName content { ... on Prescription { rps { usageName timings { timing } items { name code } } } }"
        assertConstant(
            clinic.admin.reading("orders", "hospitalizationId" to stay, select = content),
            clinic.admin.reading("patientOrders", "patientId" to patient, select = "activeOrders { $content } endedOrders { $content }"),
            clinic.admin.reading("orderRequests", "statuses" to listOf("未受諾"), select = "patient { name } wardName roomName alerts { hasInfection } request { $content }"),
            clinic.admin.reading("searchMedicines", "keyword" to "架空の", select = "medicine { name }"),
        ) {
            val item = mapOf("facilityMedicineId" to clinic.medicine("$it"), "dose" to "1")
            val rp = mapOf("dosageForm" to "内用", "dosageUsageId" to clinic.usage("架空の用法$it"), "days" to 7, "timings" to listOf(mapOf("timing" to "朝")), "items" to listOf(item))
            for (id in listOf(stay, clinic.admit(clinic.patient(), clinic.doctor(), "2026-06-01"))) {
                clinic.doctor().mutate("orderPrescription", "header" to mapOf("hospitalizationId" to id), "input" to mapOf("dispensing" to "院内", "rps" to listOf(rp, rp)), select = "order { id }")
            }
            // もう終わった処方
            clinic.doctor().mutate("orderPrescription", "header" to mapOf("hospitalizationId" to stay, "startDate" to "2026-06-01"), "input" to mapOf("dispensing" to "院内", "rps" to listOf(rp)), select = "order { id }")
        }
    }

    @Test
    fun `NFR-005 UC-035 一部保険外療養の判断に使う情報`() {
        at("2027-03-01T09:00")
        val clinic = clinic()
        Masters.register(clinic.admin, "2026-06-01", "medicines" to listOf(medicine("1")), "diseases" to (1..4).map { disease("800000$it") })
        clinic.admin.mutate(
            "updateOtcSimilarMedicines", "effectiveFrom" to "2027-03-01", "rows" to listOf(mapOf("medicineCode" to "1", "quarterPrice" to "2.50", "insuredPrice" to "7.50")), select = "id",
        )
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        val medicine = clinic.medicine("1")
        val select = "diseaseNames nationalSubsidyNames medicines { usedSince previous { prescribedOn } }"
        assertConstant(doctor.reading("otcSimilarCheck", "patientId" to patient, "facilityMedicineIds" to listOf(medicine), "on" to "2027-03-30", select = select)) {
            val disease = mapOf("diseaseCode" to "800000$it", "startDate" to "2027-03-01", "scope" to "外来")
            doctor.mutate("registerPatientDisease", "patientId" to patient, "input" to disease, select = "disease { id }")
            val item = mapOf("facilityMedicineId" to medicine, "dose" to "1", "otcJudgement" to mapOf("result" to "○"))
            val rp = mapOf("dosageForm" to "内用", "usageNote" to "架空の用法", "days" to 7, "items" to listOf(item))
            val session = clinic.session(patient, doctor, "2027-03-0${it}T10:00:00+09:00")
            doctor.mutate("orderPrescription", "header" to mapOf("sessionId" to session), "input" to mapOf("dispensing" to "院外", "rps" to listOf(rp)), select = "order { id }")
        }
    }

    @Test
    fun `NFR-005 UC-037 注射のオーダーと投与の予定`() {
        val clinic = clinic()
        Masters.register(clinic.admin, "2026-06-01", "medicines" to (1..4).map { medicine("$it", form = "注射") })
        val stay = clinic.admit(clinic.patient(), clinic.doctor())
        val content = "order { id } content { ... on Injection { rps { timings { timing } items { name } } } }"
        assertConstant(
            clinic.admin.reading("orders", "hospitalizationId" to stay, select = content),
            clinic.admin.reading("scheduledTasks", "from" to "2026-06-15", select = "task { id } patient { name } alerts { hasInfection } wardName rp { items { name } } record { id }"),
        ) {
            val rp = mapOf("injectionTechnique" to "点滴", "timings" to listOf(mapOf("timing" to "朝")), "items" to listOf(mapOf("facilityMedicineId" to clinic.medicine("$it", form = "注射"), "dose" to "1")))
            for (id in listOf(stay, clinic.admit(clinic.patient(), clinic.doctor()))) {
                clinic.doctor().mutate("orderInjection", "header" to mapOf("hospitalizationId" to id), "input" to mapOf("rps" to listOf(rp)), select = "order { id }")
            }
        }
    }

    @Test
    fun `NFR-005 UC-038 検体検査のオーダー`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val stay = clinic.admit(patient, clinic.doctor())
        assertConstant(clinic.admin.reading("orders", "hospitalizationId" to stay, select = "order { id } content { ... on LabTestContent { items { labTest { name } } billedTests { name } } }")) {
            val parent = clinic.admin.mutate("registerLabTest", "input" to mapOf("name" to "架空の親$it"), select = "id").recordId
            val child = clinic.admin.mutate("registerLabTest", "input" to mapOf("name" to "架空の子$it", "parentTestId" to parent), select = "id").recordId
            clinic.doctor().mutate("orderLabTests", "header" to mapOf("hospitalizationId" to stay), "input" to mapOf("items" to listOf(mapOf("labTestId" to child))), select = "order { id }")
        }
    }

    @Test
    fun `NFR-005 UC-039 生体検査のオーダー`() {
        val clinic = clinic()
        Masters.register(clinic.admin, "2026-06-01", "procedures" to (1..4).map { procedure("16000000$it", category = "60") })
        val stay = clinic.admit(clinic.patient(), clinic.doctor())
        assertConstant(clinic.admin.reading("orders", "hospitalizationId" to stay, select = "order { id } content { ... on PhysiologicalContent { items { procedure { name } } } }")) {
            val input = mapOf("items" to listOf(mapOf("procedureCode" to "16000000$it")))
            clinic.doctor().mutate("orderPhysiologicalTests", "header" to mapOf("hospitalizationId" to stay), "input" to input, select = "order { id }")
        }
    }

    @Test
    fun `NFR-005 UC-040 照射のオーダー`() {
        val clinic = clinic()
        val stay = clinic.admit(clinic.patient(), clinic.doctor())
        assertConstant(clinic.admin.reading("orders", "hospitalizationId" to stay, select = "order { id } content { ... on ImagingContent { detail { bodyPart } } }")) {
            clinic.doctor().mutate("orderImaging", "header" to mapOf("hospitalizationId" to stay), "input" to clinic.imagingInput(), select = "order { id }")
        }
    }

    @Test
    fun `NFR-005 UC-041 リハビリのオーダーと履歴`() {
        val clinic = clinic()
        Masters.register(clinic.admin, "2026-06-01", "diseases" to listOf(disease("8000001")))
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        val stay = clinic.admit(patient, doctor)
        fun input(): Map<String, Any?> {
            val disease = mapOf("diseaseCode" to "8000001", "startDate" to "2026-06-01", "scope" to "入院")
            val id = doctor.mutate("registerPatientDisease", "patientId" to patient, "input" to disease, select = "disease { id }")["disease"].recordId
            return mapOf("diseaseCategory" to "運動器", "patientDiseaseId" to id, "startReason" to "手術日", "startDateForLimit" to "2026-06-15", "hasPt" to true)
        }
        val order = doctor.mutate("orderRehabilitation", "header" to mapOf("hospitalizationId" to stay), "input" to input(), select = "order { id }")["order"].recordId
        assertConstant(
            clinic.admin.reading("orders", "hospitalizationId" to stay, select = "order { id } content { ... on RehabilitationContent { disease { displayName } } }"),
            clinic.admin.reading("orderHistory", "orderId" to order, select = "status changedBy"),
        ) {
            doctor.mutate("orderRehabilitation", "header" to mapOf("hospitalizationId" to stay), "input" to input(), select = "order { id }")
            clinic.staff().mutate("updateRehabilitation", "orderId" to order, "startDate" to "2026-06-15", "input" to input(), select = "order { id }")
        }
    }

    @Test
    fun `NFR-005 UC-042 食事のオーダー`() {
        val clinic = clinic()
        val stay = clinic.admit(clinic.patient(), clinic.doctor())
        assertConstant(clinic.admin.reading("orders", "hospitalizationId" to stay, select = "order { id } content { ... on MealContent { detail { startTiming } staple { name } drink { name } } }")) {
            clinic.doctor().mutate("orderMeal", "header" to mapOf("hospitalizationId" to stay), "input" to clinic.mealInput(), select = "order { id }")
        }
    }

    @Test
    fun `NFR-005 UC-043 会計依頼と項目の検索`() {
        val clinic = clinic()
        Masters.register(clinic.admin, "2026-06-01", "procedures" to (1..4).map { procedure("$it") }, "medicines" to (1..4).map { medicine("$it", form = "外用") })
        val stay = clinic.admit(clinic.patient(), clinic.doctor())
        assertConstant(
            clinic.admin.reading("orders", "hospitalizationId" to stay, select = "order { id } content { ... on AccountingRequestContent { items { name code } } }"),
            clinic.admin.reading("searchAccountingItems", "keyword" to "架空の薬", select = "medicines { medicine { name } }"),
        ) {
            val items = listOf(mapOf("procedureCode" to "$it"), mapOf("facilityMedicineId" to clinic.medicine("$it", form = "外用")))
            clinic.doctor().mutate("requestAccounting", "header" to mapOf("hospitalizationId" to stay), "input" to mapOf("items" to items), select = "order { id }")
        }
    }

    @Test
    fun `NFR-005 UC-044 輸血のオーダーと、同意書の確認`() {
        val clinic = clinic()
        Masters.register(clinic.admin, "2026-06-01", "medicines" to listOf(medicine("1")))
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        val stay = clinic.admit(patient, doctor)
        assertConstant(
            clinic.admin.reading("orders", "hospitalizationId" to stay, select = "order { id } content { ... on TransfusionContent { detail { product } medicine { name } bags } }"),
            clinic.admin.reading("transfusionReadiness", "patientId" to patient, select = "wasBloodTypeConfirmed consentFiles { title }"),
        ) {
            val key = doctor.upload("架空$it".toByteArray(), "application/pdf").second.text("key")
            val file = doctor.mutate("savePatientFile", "patientId" to patient, "storageKey" to key, "input" to mapOf("title" to "架空の同意書$it"), select = "id").recordId
            val input = mapOf("facilityMedicineId" to clinic.bloodProduct("1", "架空の製剤$it"), "units" to 1, "scheduledTime" to "09:00", "isBloodTypeConfirmed" to true, "consentFileId" to file)
            doctor.mutate("orderTransfusion", "header" to mapOf("hospitalizationId" to stay), "input" to input, select = "order { id }")
        }
    }

    @Test
    fun `NFR-005 UC-045 セットの展開`() {
        val clinic = clinic()
        Masters.register(clinic.admin, "2026-06-01", "procedures" to (1..4).map { procedure("$it") }, "diseases" to (1..4).map { disease("800000$it") })
        fun input(count: Int): Map<String, Any?> {
            val items = (1..count).flatMap { listOf("算定項目" to """{"procedureCode":"$it"}""", "傷病名" to """{"diseaseCode":"800000$it"}""") }
            return mapOf("name" to "架空のセット", "kind" to "会計", "validFrom" to "2026-07-01", "items" to items.map { mapOf("itemKind" to it.first, "content" to it.second) })
        }
        val set = clinic.admin.mutate("registerOrderSet", "input" to input(1), select = "orderSet { id }")["orderSet"].recordId
        assertConstant(clinic.admin.reading("expandOrderSet", "orderSetId" to set, "startDate" to "2026-07-01", select = "items { content unusableCodes }")) {
            clinic.admin.mutate("updateOrderSet", "id" to set, "input" to input(it), select = "orderSet { id }")
        }
    }

    @Test
    fun `NFR-005 UC-047 変更したオーダーの依頼一覧`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val stay = clinic.admit(clinic.patient(), doctor)
        Masters.register(clinic.admin, "2026-06-01", "medicines" to listOf(Masters.medicine("1", form = "注射")))
        val medicine = clinic.medicine("1", "架空の注射薬", form = "注射", unit = "mL")
        fun input(dose: Int) = mapOf(
            "days" to 1,
            "rps" to listOf(
                mapOf("injectionTechnique" to "点滴", "timings" to listOf(mapOf("scheduledTime" to "09:00")), "items" to listOf(mapOf("facilityMedicineId" to medicine, "dose" to "$dose", "isWardStock" to true))),
            ),
        )
        assertConstant(clinic.admin.reading("orderRequests", "statuses" to listOf("未受諾"), select = "request { order { id } } previous { order { id } } changes")) {
            val header = mapOf("hospitalizationId" to stay, "acceptsWarnings" to true)
            val order = doctor.mutate("orderInjection", "header" to header, "input" to input(100), select = "order { id }")["order"].recordId
            doctor.mutate("changeInjection", "id" to order, "change" to mapOf("acceptsWarnings" to true), "input" to input(200), select = "order { id }")
        }
    }

    @Test
    fun `NFR-005 UC-048 注射ラベルのプレビュー`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        val stay = clinic.admit(patient, doctor)
        assertConstant(clinic.admin.reading("labelPreview", "kind" to "注射ラベル", "patientId" to patient, select = "patient { name } task { rp { items { name } } } isAlreadyPrinted")) {
            Masters.register(clinic.admin, "2026-06-0$it", "medicines" to (1..it).map { n -> Masters.medicine("$n", form = "注射") })
            clinic.inject(doctor, stay, clinic.medicine("$it", "架空の注射薬$it", form = "注射", unit = "mL"))
            clinic.admin.mutate("printLabels", "kind" to "注射ラベル", "patientId" to patient, select = "label { code }")
        }
    }

    @Test
    fun `NFR-005 UC-049 リストバンドから開く投与の一覧`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        val stay = clinic.admit(patient, doctor)
        Masters.register(clinic.admin, "2026-06-01", "medicines" to (1..4).map { Masters.medicine("$it", form = "注射") })
        val wristband = clinic.print("リストバンド", patient).single()
        val tasks = "task { id } status isOverdue performerName record { performedAt } rp { items { name } }"
        assertConstant(
            clinic.admin.reading("patientByWristband", "code" to wristband, select = "tasks { $tasks }"),
            clinic.admin.reading("scheduledTasks", "from" to "2026-06-15", select = tasks),
        ) {
            val nurse = clinic.staff(occupation = "看護師")
            clinic.inject(doctor, stay, clinic.medicine("$it", "架空の注射薬$it", form = "注射", unit = "mL"))
            val task = clinic.admin.query("scheduledTasks", "from" to "2026-06-15", select = tasks).rows.first { it["record"].isNull }["task"].recordId
            nurse.mutate("verifyPerformer", "password" to PASSWORD)
            nurse.mutate("administerManually", "taskId" to task, "input" to mapOf("patientNumber" to "P1", "rpNumber" to 1, "reason" to "架空の故障"), select = "status")
        }
    }

    @Test
    fun `NFR-005 UC-050 投与の記録の履歴`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val stay = clinic.admit(clinic.patient(), doctor)
        Masters.register(clinic.admin, "2026-06-01", "medicines" to listOf(Masters.medicine("1", form = "注射")))
        val order = clinic.inject(doctor, stay, clinic.medicine("1", "架空の注射薬", form = "注射", unit = "mL"))
        val task = clinic.admin.query("scheduledTasks", "from" to "2026-06-15", select = "task { id }").rows.single()["task"].recordId
        assertConstant(clinic.admin.reading("administrationHistory", "orderId" to order, select = "event staffName note task { scheduledDate }")) {
            val nurse = clinic.staff(occupation = "看護師")
            nurse.mutate("skipTask", "taskId" to task, "reason" to "架空の理由", select = "status")
            nurse.mutate("cancelAdministration", "taskId" to task, "reason" to "架空の理由", select = "status")
        }
    }

    @Test
    fun `NFR-005 UC-051 部門の依頼一覧`() {
        val clinic = clinic()
        assertConstant(clinic.admin.reading("departmentOrders", "department" to "放射", select = "patient { name } wardName order { doctorName } reception { status } receivedByName performedByName")) {
            val doctor = clinic.doctor()
            val header = mapOf("hospitalizationId" to clinic.admit(clinic.patient(), doctor))
            val order = doctor.mutate("orderImaging", "header" to header, "input" to clinic.imagingInput(), select = "order { id }")["order"].recordId
            val technician = clinic.staff()
            technician.mutate("acceptOrders", "ids" to listOf(order), select = "order { id }")
            technician.mutate("receiveAtDepartment", "orderId" to order, select = "wardName")
            technician.mutate("performAtDepartment", "orderId" to order, select = "wardName")
        }
    }

    @Test
    fun `NFR-005 UC-052 リハビリの記録`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        Masters.register(clinic.admin, "2026-06-01", "diseases" to listOf(disease("8000001")), "procedures" to (1..4).map { procedure("$it") })
        val diseaseId = doctor.mutate(
            "registerPatientDisease", "patientId" to patient, "input" to mapOf("diseaseCode" to "8000001", "startDate" to "2026-06-15", "scope" to "入院・外来"), select = "disease { id }",
        )["disease"].recordId
        val input = mapOf("diseaseCategory" to "運動器", "patientDiseaseId" to diseaseId, "startReason" to "手術日", "startDateForLimit" to "2026-06-15", "hasPt" to true)
        val order = doctor.mutate("orderRehabilitation", "header" to mapOf("hospitalizationId" to clinic.admit(patient, doctor)), "input" to input, select = "order { id }")["order"].recordId
        clinic.admin.mutate("acceptOrders", "ids" to listOf(order), select = "order { id }")
        assertConstant(clinic.admin.reading("rehabilitationProgress", "orderId" to order, select = "records { therapistName procedure { name } record { units } }")) {
            val record = mapOf("startedAt" to "2026-06-15T08:0$it:00+09:00", "endedAt" to "2026-06-15T08:30:00+09:00", "content" to "架空の訓練", "procedureCode" to "$it", "units" to 1)
            clinic.staff().mutate("recordRehabilitation", "orderId" to order, "input" to record, select = "therapistName")
        }
    }

    @Test
    fun `NFR-005 BR-232 UC-075 患者のカレンダーは、件数や日数が増えても SQL の本数が増えない`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        val stay = clinic.admit(patient, doctor)
        val header = mapOf("hospitalizationId" to stay, "acceptsWarnings" to true)
        Masters.register(
            clinic.admin, "2026-06-01", "medicines" to (1..4).flatMap { listOf(medicine("$it"), medicine("1$it", form = "注射")) }, "procedures" to (1..4).map { procedure("$it") },
            "diseases" to listOf(disease("8000001")),
        )
        val diseaseId = doctor.mutate(
            "registerPatientDisease", "patientId" to patient, "input" to mapOf("diseaseCode" to "8000001", "startDate" to "2026-06-15", "scope" to "入院・外来"), select = "disease { id }",
        )["disease"].recordId
        val vitals = clinic.admin.query("measurementCategories", select = "category { id } items { item { id } }").rows[0]
        val type = clinic.admin.query("clinicalDocumentTypes", select = "id").rows[0].recordId
        val select = "days { dayNumber } rows { order { id status } doctorName rp { items { name } } content { ... on ImagingContent { detail { bodyPart } } ... on MealContent { detail { startTiming } staple { name } drink { name } } } " +
            "doses { status performerName record { performedAt } } } undatedOrderCount receptions { receivedByName performedByName } rehabilitations { therapistName procedure { name } } " +
            "documents { typeName authorName document { content } } measurements { item { name } normalRange { id } values { value recordedByName } } latestBefore { name date }"
        fun reading(to: String) = clinic.admin.reading("patientCalendar", "patientId" to patient, "from" to "2026-06-15", "to" to to, select = select)
        assertConstant(reading("2026-06-15"), reading("2026-06-28")) {
            val nurse = clinic.staff(occupation = "看護師")
            val technician = clinic.staff(occupation = "診療放射線技師")
            fun order(name: String, input: Map<String, Any?>): Long =
                clinic.doctor().mutate(name, "header" to header, "input" to input, select = "order { id }")["order"].recordId.also { order -> nurse.mutate("acceptOrders", "ids" to listOf(order), select = "order { id }") }
            val rp = mapOf("dosageForm" to "内用", "usageNote" to "毎食後", "days" to it + 3, "items" to listOf(mapOf("facilityMedicineId" to clinic.medicine("$it"), "dose" to "3")))
            order("orderPrescription", mapOf("dispensing" to "院内", "rps" to listOf(rp)))
            val injection = order("orderInjection", clinic.injectionInput(clinic.medicine("1$it", form = "注射", unit = "mL"), days = it + 3))
            val task = nurse.query("scheduledTasks", "from" to "2026-06-15", select = "task { id } order { id }").rows.first { row -> row["order"].recordId == injection }["task"].recordId
            nurse.mutate("skipTask", "taskId" to task, "reason" to "架空の理由", select = "status")
            order("orderMeal", clinic.mealInput())
            val image = order("orderImaging", clinic.imagingInput())
            technician.mutate("receiveAtDepartment", "orderId" to image, select = "wardName")
            technician.mutate("performAtDepartment", "orderId" to image, select = "wardName")
            val rehabilitation = order("orderRehabilitation", mapOf("diseaseCategory" to "運動器", "patientDiseaseId" to diseaseId, "startReason" to "手術日", "startDateForLimit" to "2026-06-15", "hasPt" to true))
            val session = mapOf("startedAt" to "2026-06-15T08:0$it:00+09:00", "endedAt" to "2026-06-15T08:30:00+09:00", "content" to "架空の訓練", "procedureCode" to "$it", "units" to 1)
            technician.mutate("recordRehabilitation", "orderId" to rehabilitation, "input" to session, select = "therapistName")
            nurse.mutate("addInpatientRecord", "hospitalizationId" to stay, "input" to mapOf("clinicalDocumentTypeId" to type, "content" to "架空の観察"), select = "record { id }")
            val values = listOf(mapOf("measurementItemId" to vitals["items"][0]["item"].recordId, "value" to "36.$it"))
            nurse.mutate("saveMeasurement", "patientId" to patient, "input" to mapOf("measurementCategoryId" to vitals["category"].recordId, "values" to values), select = "recordedBy")
        }
        assertEquals(reading("2026-06-15").run().second.size, reading("2026-06-28").run().second.size, "日数が増えても、SQL の本数は同じである")
    }

    @Test
    fun `NFR-005 UC-053 様式9 の計算`() {
        val clinic = clinic()
        val ward = clinic.ward()
        val doctor = clinic.doctor()
        val standard = mapOf("name" to "架空の入院基本料", "wardId" to ward, "nursingRatio" to 10, "acceptanceNumber" to "架空1", "acceptedOn" to "2026-04-20", "validFrom" to "2026-05-01")
        clinic.admin.mutate("registerAcceptedStandard", "input" to standard, select = "id")
        val lines = mutableListOf("職員のメールアドレス,開始,終了,算入できない分,うち夜勤帯の分,夜勤専従")
        assertConstant(clinic.admin.reading("wardStaffing", "wardId" to ward, "yearMonth" to "2026-06", select = "report { averagePatients nursesPerDay } people { staff { name } nightHours shifts { id } }")) {
            clinic.admit(clinic.patient(), doctor)
            lines += "${clinic.staff(occupation = "看護師").email},2026-06-01 17:00,2026-06-02 09:00,0,0,いいえ"
            clinic.admin.mutate("importNursingShifts", "wardId" to ward, "yearMonth" to "2026-06", "nightStartsAt" to "17:00", "csv" to lines.joinToString("\n"), select = "registered")
        }
    }

    @Test
    fun `NFR-005 UC-014 患者の一覧の絞り込み`() {
        val clinic = clinic()
        val select = "patient { hasSameName alerts { __typename } } lastVisitedOn hospitalization { ward { name } room { name } doctor { name } dayNumber }"
        val counts = clinic.admin.reading("patientListCounts", "search" to "架空", "wardId" to clinic.ward(), select = "category count")
        assertConstant(clinic.admin.reading("patientList", "category" to "入院中", "wardId" to clinic.ward(), select = select)) {
            val doctor = clinic.doctor()
            val patient = clinic.patient()
            clinic.session(patient, doctor)
            clinic.admit(patient, doctor)
        }
        assertEquals(1, counts.run().second.count { "count(*)" in it }, "区分ごとに SQL を分けない")
        val before = counts.run().second.size
        repeat(3) { clinic.admit(clinic.patient(), clinic.doctor()) }
        assertEquals(before, counts.run().second.size)
    }

    @Test
    fun `NFR-005 UC-016 受付で探す患者の候補`() {
        val clinic = clinic()
        val select = "rows { patient { hasSameName alerts { __typename } } lastVisitedOn todayVisitPurposes isInHospital } total"
        assertConstant(clinic.admin.reading("patientCandidates", "search" to "架空", select = select)) {
            val doctor = clinic.doctor()
            val patient = clinic.patient()
            clinic.session(patient, doctor, purpose = "架空の目的${clinic.patient()}")
            clinic.admit(patient, doctor)
        }
    }

    @Test
    fun `NFR-005 UC-030 数値の変更履歴`() {
        val clinic = clinic()
        val vitals = clinic.admin.query("measurementCategories", select = "category { id name } items { item { id name } }").rows.first { it["category"].text("name") == "バイタルサイン" }
        fun values(temperature: Int) = listOf(mapOf("measurementItemId" to vitals["items"][0]["item"].recordId, "value" to "$temperature"))
        val input = mapOf("measurementCategoryId" to vitals["category"].recordId, "values" to values(35))
        val record = clinic.admin.mutate("saveMeasurement", "patientId" to clinic.patient(), "input" to input, select = "record { id }")["record"].recordId
        assertConstant(clinic.admin.reading("measurementRevisions", "measurementRecordId" to record, select = "editedBy revision { content }")) {
            clinic.staff().mutate("updateMeasurement", "id" to record, "values" to values(36 + it), select = "record { id }")
        }
    }

    @Test
    fun `NFR-005 UC-076 検体検査の結果`() {
        val clinic = clinic()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        val visit = clinic.session(patient, doctor)
        fun test(name: String, code: String, parent: Long? = null) =
            clinic.admin.mutate("registerLabTest", "input" to mapOf("name" to name, "testCode" to code, "parentTestId" to parent, "femaleUpperLimit" to "1"), select = "id").recordId
        val parent = test("架空の親", "P")
        var last = 0L
        var number = 0
        fun add() {
            val child = test("架空の子${++number}", "C$number", parent)
            last = doctor.mutate(
                "orderLabTests", "header" to mapOf("sessionId" to visit, "acceptsWarnings" to true), "input" to mapOf("items" to listOf(mapOf("labTestId" to parent))), select = "order { id }",
            )["order"].recordId
            clinic.admin.mutate("acceptOrders", "ids" to listOf(last), select = "order { id }")
            clinic.staff().mutate("enterLabTestResults", "orderId" to last, "results" to listOf(mapOf("labTestId" to child, "value" to "2")), select = "order { id }")
        }
        val period = arrayOf<Pair<String, Any?>>("patientId" to patient, "from" to "2026-06-10", "to" to "2026-06-16")
        val select = "name rows { range { upperLimit } cells { enteredByName result { value } } }"
        assertConstant(clinic.admin.reading("labTestResults", *period, select = select), clinic.admin.reading("patientCalendar", *period, select = "labTestResults { $select }")) { add() }
        assertConstant(clinic.admin.reading("labTestResultSheet", "orderId" to last, select = "entries { enteredByName range { upperLimit } }")) {
            val child = test("架空の子${++number}", "C$number", parent)
            clinic.staff().mutate("enterLabTestResults", "orderId" to last, "results" to listOf(mapOf("labTestId" to child, "value" to "2")), select = "order { id }")
        }
    }

    @Test
    fun `NFR-005 UC-077 病棟の状況`() {
        val clinic = clinic()
        val select = "wards { occupancy { occupiedBeds } rooms { patients { patient { name } alerts { allergyNames } department { name } doctor { name } } } } arrivals { toRoom { name } } departures { fromRoom { name } }"
        assertConstant(clinic.admin.reading("wardStatus", select = select)) {
            val doctor = clinic.doctor()
            val ward = clinic.ward("架空の病棟$it")
            val place = arrayOf<Pair<String, Any?>>("wardId" to ward, "roomId" to clinic.room(ward))
            val stay = clinic.admit(clinic.patient(), doctor, "2026-06-15", *place)
            clinic.admin.mutate("planDischarge", "hospitalizationId" to stay, "plannedOn" to "2026-06-20", select = "hospitalization { id }")
            clinic.plan(clinic.patient(), doctor, "2026-06-20", *place)
        }
    }

    @Test
    fun `NFR-005 UC-054 看護必要度の一覧と割合`() {
        val clinic = clinic()
        Masters.register(clinic.admin, "2026-06-01", "procedures" to (1..4).map { procedure("15000000$it") })
        val ward = clinic.ward()
        val period = arrayOf<Pair<String, Any?>>("from" to "2026-06-10", "to" to "2026-06-15")
        assertConstant(
            clinic.admin.reading("nursingNeeds", "wardId" to ward, select = "patient { name } state items"),
            clinic.admin.reading("nursingNeedSummary", "wardId" to ward, *period, select = "matchingDays unassessedDays ratio index"),
        ) {
            clinic.admin.mutate("registerNursingNeedItem", "input" to mapOf("itemCode" to "C$it", "points" to 1, "procedureCode" to "15000000$it", "maxDays" to 5, "effectiveFrom" to "2026-06-01"), select = "id")
            val stay = clinic.admit(clinic.patient(), clinic.doctor(), "2026-06-10")
            val items = mapOf("items" to listOf(mapOf("procedureCode" to "15000000$it")))
            clinic.doctor().mutate("requestAccounting", "header" to mapOf("hospitalizationId" to stay), "input" to items, select = "order { id }")
                .let { order -> clinic.admin.mutate("acceptOrders", "ids" to listOf(order["order"].recordId), select = "order { id }") }
            clinic.admin.mutate("excludeFromNursingNeed", "hospitalizationId" to clinic.admit(clinic.patient(), clinic.doctor(), "2026-06-12"), "date" to "2026-06-13", "reason" to "その他", select = "state")
        }
    }

    @Test
    fun `NFR-005 UC-055 施設基準の状態と用件`() {
        val clinic = clinic()
        at("2026-07-01T09:00")
        assertConstant(
            clinic.admin.reading("facilityCriteriaStatus", "yearMonth" to "2026-06", select = "standard { name } ward { name } mark criteria { result { value } } tasks { kind }"),
            clinic.admin.reading("facilityTaskNotices", select = "task { kind } standard { name }"),
        ) {
            val standard = clinic.admin.mutate(
                "registerAcceptedStandard",
                "input" to mapOf(
                    "name" to "架空の基準$it", "notation" to "架空$it", "wardId" to clinic.ward("架空の病棟$it"), "acceptanceNumber" to "架空$it", "acceptedOn" to "2026-03-20", "validFrom" to "2026-04-01",
                    "transitionalUntil" to "2026-07-31",
                ),
                select = "id",
            ).recordId
            val criterion = clinic.admin.mutate(
                "registerFacilityCriterion", "input" to mapOf(
                    "notation" to "架空$it", "name" to "架空の条件", "formula" to "架空の率", "periodType" to "直近１月", "threshold" to "50", "comparison" to "以上", "rounding" to "なし", "effectiveFrom" to "2026-04-01",
                ), select = "id",
            ).recordId
            clinic.admin.mutate("enterCriterionResult", "facilityStandardId" to standard, "facilityCriterionId" to criterion, "yearMonth" to "2026-06", "numerator" to "10", "denominator" to "100", select = "id")
        }
    }

    @Test
    fun `NFR-005 UC-056 届出の条件と実績`() {
        val clinic = clinic()
        val filing = clinic.admin.mutate("prepareFacilityFiling", "input" to mapOf("name" to "架空の加算", "notation" to "架空加算"), select = "standard { id }")["standard"].recordId
        assertConstant(clinic.admin.reading("facilityFiling", "id" to filing, select = "criteria { criterion { name } result { value } shortage }")) {
            val criterion = clinic.admin.mutate(
                "registerFacilityCriterion", "input" to mapOf(
                    "notation" to "架空加算", "name" to "架空の条件$it", "formula" to "架空の率", "periodType" to "直近１月", "threshold" to "50", "comparison" to "以上", "rounding" to "なし", "effectiveFrom" to "2026-04-01",
                ), select = "id",
            ).recordId
            clinic.admin.mutate("enterCriterionResult", "facilityStandardId" to filing, "facilityCriterionId" to criterion, "yearMonth" to "2026-05", "numerator" to "10", "denominator" to "100", select = "id")
        }
    }

    @Test
    fun `NFR-005 UC-057 保険外費用の同意`() {
        val clinic = clinic()
        val patient = clinic.patient()
        assertConstant(
            clinic.admin.reading("uninsuredConsents", "patientId" to patient, select = "serviceName roomName explainedByName state"),
            clinic.admin.reading("collectibleConsents", "patientId" to patient, "date" to "2026-06-15", select = "id"),
        ) {
            val service = clinic.admin.mutate("registerNonInsuredService", "input" to mapOf("name" to "架空の費用$it", "priceWithTax" to "100", "taxRate" to 10, "isPosted" to true), select = "id").recordId
            val staff = clinic.staff()
            val consent = staff.mutate("explainUninsuredCharges", "input" to mapOf("patientId" to patient, "charges" to listOf(mapOf("nonInsuredServiceId" to service))), select = "consent { id }").rows.single()["consent"].recordId
            val key = staff.upload("架空の同意書".toByteArray(), "application/pdf").second.text("key")!!
            val file = staff.mutate("savePatientFile", "patientId" to patient, "storageKey" to key, "input" to mapOf("title" to "架空"), select = "id").recordId
            staff.mutate("recordUninsuredConsent", "ids" to listOf(consent), "patientFileId" to file, select = "state")
        }
    }

    @Test
    fun `NFR-005 UC-027 A5 同じ日の、他の診療科のオーダー`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        val today = visit(patient)
        prescribe(visit(patient, "2026-06-15T11:00:00+09:00", "架空の科 0"), rp(1))
        assertConstant(clerk.reading("otherDepartmentOrders", "sessionId" to today, select = "orderId reason")) {
            prescribe(visit(patient, "2026-06-15T11:00:00+09:00", "架空の科 ${it + 1}"), rp(1))
        }
    }

    @Test
    fun `NFR-005 UC-058 外来会計`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        clinic.insurance(patient)
        val session = visit(patient)
        prescribe(session, rp(1))
        finish(session)
        assertConstant(clerk.reading("sessionAccounting", "sessionId" to session, select = ACCOUNTING)) {
            prescribe(session, rp(it + 1))
            clerk.mutate("reimportSessionAccounting", "sessionAccountingId" to accounting(session)["accounting"].recordId, select = "totalPoints")
        }
    }

    @Test
    fun `NFR-005 UC-059 会計の変更履歴と算定履歴`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        val session = visit(patient)
        finish(session)
        val id = accounting(session)["accounting"].recordId
        fun confirm() = clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to id, select = "difference")
        confirm()
        assertConstant(
            clerk.reading("accountingRevisions", "sessionAccountingId" to id, select = "staffName revision { snapshot }"),
            clerk.reading("calculationHistories", "patientId" to patient, "from" to "2026-06-01", "to" to "2026-06-30", select = "procedureName history { calculatedOn }"),
        ) {
            act("addCalculationUnit", "sessionAccountingId" to id, "input" to mapOf("items" to listOf(mapOf("procedureCode" to "${it % 3 + 6}"))))
            confirm()
        }
    }

    @Test
    fun `NFR-005 UC-060 処方の特別の料金`(): Unit = with(OutpatientScene(this)) {
        at("2027-03-10T09:00")
        clerk.mutate("updateOtcSimilarMedicines", "effectiveFrom" to "2027-03-01", "rows" to (1..8).map { mapOf("medicineCode" to "$it", "quarterPrice" to "4.13", "insuredPrice" to "12.37") }, select = "id")
        val session = visit(clinic.patient(), "2027-03-10T10:00:00+09:00")
        fun paid(count: Int) = prescribe(session, rp(1) + ("items" to medicines.take(count).map { mapOf("facilityMedicineId" to it, "dose" to "1", "otcJudgement" to mapOf("result" to "○")) }))
        val (few, many) = listOf(1, 3).map { paid(it) }.map { clerk.reading("prescriptionSpecialCharges", "orderId" to it, select = "medicineNames amount") }
        many.assertConstant(few.run())
    }

    @Test
    fun `NFR-005 UC-061 請求と領収の画面、帳票`(): Unit = with(OutpatientScene(this)) {
        // 保険のない患者の、請求ごとに残した単価も、まとめて読む
        clerk.mutate("saveSelfPayStandard", "input" to mapOf("yenPerPoint" to "13", "validFrom" to "2026-04-01"), select = "id")
        val patient = clinic.patient()
        val session = visit(patient)
        finish(session)
        fun confirm(id: Long) = clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to accounting(id)["accounting"].recordId, select = "difference")
        confirm(session)
        val sheet = "medicines { name dose usage }"
        assertConstant(
            clerk.reading("sessionPayments", "sessionId" to session, select = "pastUnpaid payments { methodName receiverName payment { amount } }"),
            clerk.reading("outpatientBillings", "from" to "2026-06-15", "to" to "2026-06-15", select = "patient { name } state redProblems invoice { amount }"),
            clerk.reading("patientInvoices", "patientId" to patient, select = "state invoice { amount } session { id } calendar { id }"),
            clerk.reading("patientAccountings", "patientId" to patient, select = "accountings { session { id } state totalPoints patientAmount redProblems invoice { amount } } hasMore"),
            clerk.reading("pendingMachinePayments", select = "patient { name } invoice { amount } sentAmount"),
            clerk.reading("outpatientDocuments", "sessionId" to session, select = "statement { lines { section names } } prescriptions { doctorName lines insurerNumber subsidies { payerNumber } } medicineInformation { $sheet } medicineNotebook { $sheet }"),
        ) {
            prescribe(session, rp(it))
            prescribe(session, rp(it + 1), dispensing = "院外")
            clerk.mutate("reimportSessionAccounting", "sessionAccountingId" to accounting(session)["accounting"].recordId, select = "totalPoints")
            confirm(session)
            val invoice = clerk.query("sessionPayments", "sessionId" to session, select = "invoice { invoice { id } }")["invoice"]["invoice"].recordId
            clerk.mutate("registerPayment", "invoiceId" to invoice, "input" to mapOf("amount" to "0"), select = "pastUnpaid")
            val other = visit(patient, "2026-06-15T1$it:00:00+09:00", purpose = "架空の目的$it")
            finish(other)
            confirm(other)
            val sent = clerk.query("sessionPayments", "sessionId" to other, select = "invoice { invoice { id } }")["invoice"]["invoice"].recordId
            clerk.mutate("sendToPaymentMachine", "invoiceId" to sent, select = "pastUnpaid")
        }
    }

    @Test
    fun `NFR-005 UC-062 一括精算の対象と領収書`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient()
        val cash = clerk.mutate("registerPaymentMethod", "input" to mapOf("name" to "架空の現金", "sortOrder" to 1), select = "id").recordId
        val period = arrayOf<Pair<String, Any?>>("patientId" to patient, "from" to "2026-06-01", "to" to "2026-06-30")
        fun visits(count: Int) = repeat(count) {
            val session = visit(patient, "2026-06-15T10:0$it:00+09:00", purpose = "架空の目的$count$it")
            finish(session)
            clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to accounting(session)["accounting"].recordId, select = "difference")
        }
        val lines = "lines { visitedOn invoice { balance } }"
        val candidates = clerk.reading("settlementCandidates", *period, select = lines)
        fun settle(): Long = clerk.mutate("settleInvoices", *period, "paymentMethodId" to cash, "confirmedTotal" to clerk.query("settlementCandidates", *period, select = "totalAmount").text("totalAmount"), select = "settlement { id }")["settlement"].recordId
        visits(1)
        val few = candidates.run()
        val fewReceipt = clerk.reading("settlementReceipt", "id" to settle(), select = lines).run()
        visits(3)
        candidates.assertConstant(few)
        clerk.reading("settlementReceipt", "id" to settle(), select = lines).assertConstant(fewReceipt)
        clerk.query("batchSettlements", "patientId" to patient, select = "id")
    }

    @Test
    fun `NFR-005 UC-063 DPC の分類`(): Unit = with(DpcScene(this)) {
        val patient = clinic.patient()
        val stay = admit(patient)
        disease(patient, "1", "医療資源を最も投入")
        disease(patient, "2", "入院時併存症")
        treat(stay, "6")
        decide(stay)
        assertConstant(clerk.reading("dpcCoding", "hospitalizationId" to stay, select = DPC)) {
            disease(patient, "${it % 2 + 5}", "入院後発症疾患")
            treat(stay, "${it % 5 + 1}")
        }
    }

    @Test
    fun `NFR-005 UC-064 コストカレンダーと取り込みの一覧`(): Unit = with(InpatientScene(this)) {
        fees()
        val stay = admit(clinic.patient())
        treat(stay, "6")
        prescribe(stay)
        meal(stay)
        night("2026-06-16")
        val calendar = clerk.reading("costCalendar", "id" to calendarId(stay), select = CALENDAR)
        val syncs = clerk.reading("inpatientCostSyncs", "date" to "2026-06-15", select = "patient { patientNumber } status")
        val before = calendar.run() to syncs.run()
        repeat(3) {
            treat(stay, "7", "16", on = "2026-06-15")
            prescribe(stay, days = it + 1, on = "2026-06-15")
            admit(clinic.patient(), "2026-06-15")
        }
        import(stay, "2026-06-15", "2026-06-15")
        calendar.assertConstant(before.first)
        night("2026-06-17")
        clerk.reading("inpatientCostSyncs", "date" to "2026-06-16", select = "patient { patientNumber } status").assertConstant(before.second)
    }

    @Test
    fun `NFR-005 UC-064 費用の競合の一覧`(): Unit = with(InpatientScene(this)) {
        val conflicts = clerk.reading("openInpatientCostConflicts", select = "conflict { id } patient { patientNumber } serviceDate orderKind")
        fun overlap() {
            val patient = clinic.patient()
            val first = admit(patient, "2026-06-14")
            clerk.mutate("completeDischarge", "hospitalizationId" to first, "dischargeDestination" to "家庭", select = "hospitalization { id }")
            import(admit(patient, "2026-06-15"), "2026-06-15", "2026-06-15")
        }
        overlap()
        val few = conflicts.run()
        repeat(3) { overlap() }
        conflicts.assertConstant(few)
    }

    @Test
    fun `NFR-005 UC-065 日別会計と変更履歴`(): Unit = with(InpatientScene(this)) {
        val stay = admit(clinic.patient())
        treat(stay, "6")
        night("2026-06-16")
        val id = calendarId(stay)
        val day = clerk.reading("costCalendarDay", "calendarId" to id, "date" to "2026-06-15", select = "units { items { name } insuranceName orderId } bundledItems { name } problems { message }")
        val revisions = clerk.reading("costCalendarRevisions", "calendarId" to id, select = "staffName revision { trigger }")
        fun edit(staff: User, code: String) =
            staff.mutate("editCalendarDay", "calendarId" to id, "date" to "2026-06-15", "additions" to listOf(mapOf("items" to listOf(mapOf("procedureCode" to code)))), select = "date")
        edit(clinic.staff(), "7")
        val before = day.run() to revisions.run()
        listOf("16", "17", "18").forEach { edit(clinic.staff(), it) }
        day.assertConstant(before.first)
        revisions.assertConstant(before.second)
    }

    @Test
    fun `NFR-005 UC-066 入院請求の一覧と一括処理の結果`(): Unit = with(InpatientScene(this)) {
        fun start(stays: List<Long>) = clerk.mutate("startInpatientInvoiceBatch", "costCalendarIds" to stays.map { calendarId(it) }, select = "batch { id }")["batch"].recordId.also { drainQueue() }
        fun lines(batch: Long) = clerk.reading("invoiceBatch", "id" to batch, select = "lines { item { result errorMessage } patient { patientNumber } yearMonth }")
        val billings = clerk.reading("inpatientBillings", "yearMonth" to "2026-06", select = "state patient { patientNumber } hospitalization { id } redProblems invoice { amount }")
        val few = lines(start(listOf(finished()))).run()
        val before = billings.run()
        lines(start((1..3).map { finished() })).assertConstant(few)
        billings.assertConstant(before)
    }

    @Test
    fun `NFR-005 UC-082 事故の会計、コストカレンダー、累計`(): Unit = with(LiabilityScene(this)) {
        at("2026-06-20T10:00")
        val session = visit()
        add(session, fee("R02"))
        val accounting = clerk.reading("sessionAccounting", "sessionId" to session, select = "charges { insuranceName accident { payer amounts { total } } } units { items { item { statementColumn } } }")
        val totals = clerk.reading("patientTrafficAccidents", "patientId" to patient, select = "calculatedTotal accident { id }")
        assertConstant(accounting, totals) { count ->
            add(session, fee("R03"))
            add(session, mapOf("procedureCode" to "${count % 3 + 6}"))
            add(visit("2026-06-${15 + count}T1$count:30:00+09:00"), fee("R02"))
        }
    }

    @Test
    fun `NFR-005 UC-083 診断書の一覧と、確認を待つ診断書`(): Unit = with(Certificates(LiabilityScene(this))) {
        at("2026-12-31T10:00")
        val disease = disease()
        assertConstant(
            base.clerk.reading("patientTrafficAccidents", "patientId" to base.patient, select = "certificates { $CERTIFICATE }"),
            doctor.reading("accidentCertificatesToConfirm", select = "patient { name } accident { id } certificate { $CERTIFICATE }"),
        ) { count -> save(input(disease, 0, "2026-0${count + 5}-15", "2026-0${count + 5}-20")) }
    }

    @Test
    fun `NFR-005 UC-084 事故の月ごとの一覧と、保険会社への請求の一覧`(): Unit = with(StatementScene(this)) {
        at("2026-12-31T10:00")
        treated("2026-06-15")
        certify(1)
        confirm()
        assertConstant(clerk.reading("accidentMonths", "accidentId" to base.accident, select = ACCIDENT_MONTH_ROW)) { treated("2026-${"%02d".format(it + 6)}-10") }
        assertConstant(clerk.reading("insurerClaims", select = INSURER_CLAIM)) { count ->
            val patient = base.clinic.patient()
            val accident = Accidents.register(clerk, patient)["accident"].recordId
            val route = Accidents.lumpSum(clerk, patient, accident, company = "架空の保険$count")["routes"].rows.single()["route"]
            val session = base.scene.visit(patient, "2026-06-15T10:00:00+09:00").also { base.scene.finish(it) }
            base.scene.act("addCalculationUnit", "sessionAccountingId" to base.id(session), "input" to mapOf("items" to listOf(base.fee("R02")), "insuranceCombinationId" to route["insuranceCombinationId"].asLong()))
        }
    }

    @Test
    fun `NFR-005 UC-085 保険会社からの入金の記録`(): Unit = with(PaymentScene(this)) {
        pay(100)
        assertConstant(clerk.reading("insurerPayments", "from" to "2026-07-01", "to" to "2026-07-31", select = INSURER_PAYMENT)) { pay(100, mapOf(another() to 100)) }
    }

    @Test
    fun `NFR-005 UC-086 受け取りを任された請求がある患者の請求の一覧と、窓口で全額の事故の一覧`(): Unit = with(PatientClaimScene(this)) {
        at("2026-06-30T10:00")
        ready()
        val made = confirm(period("2026-06-15", "2026-06-20") + mandate())["statement"].recordId
        clerk.mutate("recordStatementSent", "id" to made, "on" to "2026-06-30", select = "status")
        at("2026-07-06T10:00")
        insurerPays(made, 100)
        assertConstant(clerk.reading("patientInvoices", "patientId" to base.patient, select = "state invoice { balance insurerPaidAmount }")) { scene.treated("2026-06-${"%02d".format(it + 20)}") }
        assertConstant(clerk.reading("trafficAccidentList", select = "accidents { tasks { kind } }")) {
            val patient = base.clinic.patient()
            val route = Accidents.decide(clerk, Accidents.register(clerk, patient)["accident"].recordId, Accidents.route("窓口で全額"))["routes"].rows.single()["route"]
            val session = base.scene.visit(patient, "2026-06-15T10:00:00+09:00").also { id -> base.scene.finish(id) }
            base.scene.act("addCalculationUnit", "sessionAccountingId" to base.id(session), "input" to mapOf("items" to listOf(base.fee("R02")), "insuranceCombinationId" to route["insuranceCombinationId"].asLong()))
        }
    }

    @Test
    fun `NFR-005 UC-087 健康保険の事故の月ごとの一覧と、保険会社への一部負担金の請求`(): Unit = with(ThirdPartyScene(this, isCovered = true)) {
        at("2026-12-31T10:00")
        fun settled(day: String) = confirmAccounting(treat(day))
        settled("2026-06-15")
        assertConstant(clerk.reading("accidentMonths", "accidentId" to base.accident, select = ACCIDENT_MONTH_ROW)) { settled("2026-${"%02d".format(it + 6)}-10") }
        assertConstant(clerk.reading("insurerClaims", "treatmentMonth" to "2026-06", select = INSURER_CLAIM)) { count ->
            val patient = base.clinic.patient().also { base.clinic.insurance(it) }
            val accident = Accidents.register(clerk, patient)["accident"].recordId
            val insurer = clerk.mutate("addAccidentInsurer", "accidentId" to accident, "input" to Accidents.link(Accidents.insurer(clerk, "架空の保険$count")), select = TRAFFIC_ACCIDENT)["insurers"].rows.last()["accidentInsurer"].recordId
            Accidents.consent(clerk, patient, accident, insurer)
            val route = Accidents.decide(clerk, accident, Accidents.route("健康保険", "copaymentPayer" to "保険会社", "accidentInsurerId" to insurer))["routes"].rows.single()["route"]
            val session = base.scene.visit(patient, "2026-06-15T10:00:00+09:00").also { id -> base.scene.finish(id) }
            base.scene.act("addCalculationUnit", "sessionAccountingId" to base.id(session), "input" to mapOf("items" to listOf(item()), "insuranceCombinationId" to route["insuranceCombinationId"].asLong()))
            confirmAccounting(session)
        }
    }

    @Test
    fun `NFR-005 UC-088 支払方法を切り替える前の確認`(): Unit = with(StatementScene(this)) {
        at("2026-12-31T10:00")
        treated("2026-06-15")
        certify(1)
        confirm()
        assertConstant(clerk.reading("previewRouteSwitch", "accidentId" to base.accident, "startDate" to "2026-06-15", "input" to Accidents.route("窓口で全額"), select = ROUTE_SWITCH)) { treated("2026-${"%02d".format(it + 6)}-10") }
    }

    @Test
    fun `NFR-005 UC-089 後遺障害診断書がある事故の一覧`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val doctor = clinic.doctor()
        fun fixed(day: Int) {
            val accident = Accidents.register(clinic.admin, patient, "accidentDate" to "2026-06-0$day")["accident"].recordId
            doctor.mutate("endAccidentTreatment", "accidentId" to accident, "status" to "症状固定", "on" to "2026-06-15", select = "notices")
            val input = mapOf("diseaseNames" to "架空", "inpatientDays" to 0, "outpatientActualDays" to 0, "findings" to listOf(mapOf("kind" to "変形", "site" to "架空")))
            doctor.mutate("saveResidualCertificate", "accidentId" to accident, "input" to input, select = RESIDUAL)
        }
        fixed(5)
        assertConstant(
            clinic.admin.reading("patientTrafficAccidents", "patientId" to patient, select = "residualCertificates { $RESIDUAL } deadlines { lastDay }"), clinic.admin.reading("trafficAccidentList", select = ACCIDENT_LIST),
        ) { fixed(it) }
    }

    @Test
    fun `NFR-005 UC-067 入院の請求と領収の一覧と、未収の CSV`(): Unit = with(InpatientScene(this)) {
        val method = clerk.mutate("registerPaymentMethod", "input" to mapOf("name" to "架空の現金", "sortOrder" to 1), select = "id").recordId
        fun billed() = create(finished()).invoiceId().also {
            confirm(it)
            clerk.mutate("registerPayment", "invoiceId" to it, "input" to mapOf("amount" to "1000", "paymentMethodId" to method), select = "pastUnpaid")
        }
        billed()
        assertConstant(
            clerk.reading("inpatientCollections", "yearMonth" to "2026-06", select = "state patient { patientNumber } calendar { yearMonth } invoice { amount paidAmount }"),
            clerk.reading("exportInvoiceBalances", "scope" to "入院", "from" to "2026-06-01", "to" to "2026-06-30"),
        ) { billed() }
    }

    @Test
    fun `NFR-005 UC-068 レセプトの一覧とプレビュー`(): Unit = with(OutpatientScene(this)) {
        val patient = clinic.patient().also { clinic.insurance(it) }
        disease(patient)
        fun treat(of: Long, day: Int) = finish(visit(of, "2026-06-%02dT10:00:00+09:00".format(day)).also { request(it, mapOf("procedureCode" to "6")) })
        treat(patient, 1)
        val id = clerk.mutate("openReceipts", "claimMonth" to "2026-07", select = "receipts { receipt { id } }")["receipts"][0]["receipt"].recordId
        assertConstant(
            clerk.reading("receipts", "claimMonth" to "2026-07", select = "receipts { patient { patientNumber } specialNotes problems { message } }"),
            clerk.reading("receiptPreview", "id" to id, "purpose" to "点検用", select = "content { lines { items { name } days { date } } diseases { disease { displayName } } } problems { message }"),
        ) {
            treat(patient, it + 2)
            val another = clinic.patient().also { one -> clinic.insurance(one) }
            disease(another)
            treat(another, 1)
            clerk.mutate("openReceipts", "claimMonth" to "2026-07", select = "claimMonth")
        }
    }
    @Test
    fun `NFR-005 UC-069 請求ファイルの一覧と詳細`(): Unit = with(ClaimScene(this)) {
        visit(patient())
        val problems = "file { id status } problems { patient { patientNumber } error { kind message } }"
        val before = make()["file"].recordId
        val list = clerk.reading("claimFiles", "claimMonth" to "2026-07", select = problems)
        val first = clerk.reading("claimFile", "id" to before, select = problems).run()
        assertConstant(list) {
            visit(patient())
            visit(patient())
            make()
        }
        val last = clerk.query("claimFiles", "claimMonth" to "2026-07", select = "file { id }")[0]["file"].recordId
        clerk.reading("claimFile", "id" to last, select = problems).assertConstant(first)
    }
    @Test
    fun `NFR-005 UC-070 保留中のレセプト`(): Unit = with(ClaimScene(this)) {
        assertConstant(clerk.reading("heldReceipts", select = "receipt { id } patient { patientNumber } problems { message }")) {
            settled()
            receipts().filter { row -> row["receipt"]["status"].asString() == "通常" }.forEach { row -> clerk.mutate("holdReceipt", "id" to row["receipt"].recordId, select = "claimMonth") }
        }
    }
    @Test
    fun `NFR-005 UC-071 返戻ファイルの一覧と詳細`(): Unit = with(ClaimScene(this)) {
        fun giveBack(patients: Int): Long {
            repeat(patients) { settled() }
            val claims = (1..patients).map { mapOf("receiptNumber" to it, "reasons" to listOf(mapOf("category" to 1, "code" to "S1011", "text" to "架空の理由"))) }
            val offer = clerk.mutate("returnSimulatedReceipts", "claimFileId" to accepted()["file"].recordId, "claims" to claims, select = "id").recordId
            val key = clerk.mutate("downloadReturnFile", "id" to offer, select = "storageKey").text("storageKey")
            return clerk.mutate("importReturnFile", "storageKey" to key, select = "file { id }")["file"].recordId
        }
        val select = "file { id } receipts { patient { patientNumber } receipt { status } state reasons { reason } }"
        val one = clerk.reading("returnFile", "id" to giveBack(1), select = select).run()
        val many = clerk.reading("returnFile", "id" to giveBack(2), select = select)
        many.assertConstant(one)
        assertConstant(clerk.reading("returnFiles", "from" to "2026-07", "to" to "2026-07", select = select)) { giveBack(1) }
    }
    @Test
    fun `NFR-005 UC-072 労災の月ごとの登録とエラーの一覧`(): Unit = with(AccidentScene(this)) {
        val patient = scene.clinic.patient()
        assertConstant(clerk.reading("accidentInsuranceMonths", "patientId" to patient, select = "insurance { id } months { $ACCIDENT_MONTH }")) { save(insurance(patient)) }
        treated(hasMonth = false)
        val problems = "problems { patient { patientNumber } error { message } }"
        val first = clerk.reading("claimFile", "id" to make().single()["file"].recordId, select = problems).run()
        repeat(2) { treated(hasMonth = false) }
        clerk.reading("claimFile", "id" to make().single()["file"].recordId, select = problems).assertConstant(first)
    }
    @Test
    fun `NFR-005 UC-073 通知の一覧と詳細、対応させる候補`(): Unit = with(NoticeScene(this)) {
        fun issue(patients: Int): JsonNode {
            repeat(patients) { claims.settled() }
            val file = claims.accepted().let { it["file"].recordId }
            return import(issue(file, (1..patients).map { reduced(it) } + reduced(1, "hidesPatientNumber" to true)))
        }
        val first = issue(1)
        val one = clerk.reading("reviewNotice", "id" to first["notice"].recordId, select = NOTICE).run()
        val candidates = clerk.reading("reviewMatchCandidates", "adjustmentId" to first.unmatched(), select = "receipt { id } patient { patientNumber } problems { message }")
        val few = candidates.run()
        val list = clerk.reading("reviewNotices", "from" to "2026-07", "to" to "2026-07", select = NOTICE)
        val short = list.run()
        val statistics = clerk.reading("reviewStatistics", "from" to "2026-07", "to" to "2026-07", select = "byItem { name } byReason { name } byDoctor { name } totalCount").run()
        val second = issue(2)
        clerk.reading("reviewNotice", "id" to second["notice"].recordId, select = NOTICE).assertConstant(one)
        list.assertConstant(short)
        candidates.assertConstant(few)
        assertEquals(statistics.second.size, clerk.reading("reviewStatistics", "from" to "2026-07", "to" to "2026-07", select = "byItem { name } byReason { name } byDoctor { name } totalCount").run().second.size)
    }

    @Test
    fun `NFR-005 UC-073 請求の取下げの一覧`(): Unit = with(NoticeScene(this)) {
        repeat(4) { claims.settled() }
        claims.accepted()
        val receipts = claims.receipts().map { it["receipt"].recordId }
        assertConstant(clerk.reading("claimWithdrawals", select = "request { id } receipt { id } patient { name } claimMonth payer")) {
            clerk.mutate("createClaimWithdrawal", "receiptId" to receipts[it - 1], "reason" to "架空の理由", select = "id")
        }
    }

    @Test
    fun `NFR-005 UC-094 自院の手がかりの一覧の SQL は、件数が増えても増えない`(): Unit = with(InstitutionHintScene(this)) {
        assertConstant(clerk.reading("institutionHintRules", select = HINT_RULE)) { i ->
            activate(save("procedureCode" to "$i").ruleId())
            activate(save("procedureCode" to null, "medicineCode" to "$i").ruleId())
        }
    }

    @Test
    fun `NFR-005 UC-091 病棟の手がかりの一覧の SQL は、患者が増えても増えない`(): Unit = with(InpatientHintScene(this)) {
        assertConstant(nurse.reading("openCalculationHints", "wardId" to base.ward, select = HINT), doctor.reading("openCalculationHints", select = HINT)) {
            at("2026-06-${15 + it}T10:00")
            val stay = base.admit(clinic.patient("架空 患者$it"), "2026-06-${15 + it}", room = clinic.room(base.ward, "20$it"))
            base.treat(stay, "6", "7", on = "2026-06-${15 + it}")
            at("2026-06-${16 + it}T09:00")
            base.import(stay, "2026-06-${15 + it}", "2026-06-${15 + it}")
        }
    }

    @Test
    fun `NFR-005 UC-090 手がかりの一覧の SQL は、手がかりが増えても増えない`(): Unit = with(HintScene(this)) {
        val patient = clinic.patient()
        val session = visit(patient)
        assertConstant(doctor.reading("calculationHints", "sessionId" to session, select = HINT)) { i ->
            when (i) {
                1 -> request(session, mapOf("procedureCode" to "25"))
                2 -> request(session, mapOf("procedureCode" to "23"), mapOf("procedureCode" to "23"))
                3 -> {
                    disease(patient, "11")
                    request(session, mapOf("procedureCode" to "21"))
                }
                else -> inject(session, "09:00")
            }
            answer(hints(session).first { it.text("canAnswer") == "true" }, "当てはまらない")
        }
    }

    @Test
    fun `NFR-005 UC-092 確認の依頼の一覧の SQL は、依頼が増えても増えない`(): Unit = with(HintScene(this)) {
        val inquiries = InquiryScene(this)
        assertConstant(clerk.reading("calculationInquiries", "statuses" to listOf("返事待ち", "返事あり"), select = INQUIRY)) {
            val sent = with(inquiries) { send("problemReportId" to problem(finished())).inquiryId }
            inquiries.reply(sent)
        }
    }

    @Test
    fun `NFR-005 UC-095 効き目の集計、抜き出し、試し、調整の一覧の SQL は、手がかりが増えても増えない`(): Unit = with(HintScene(this)) {
        val period = arrayOf<Pair<String, Any?>>("from" to "2026-06-01", "to" to "2026-06-30")
        val item = arrayOf<Pair<String, Any?>>("procedureCode" to "22", "kind" to "記録の不足")
        assertConstant(
            clerk.reading("calculationHintStatistics", *period, select = HINT_STATISTIC), clerk.reading("hintExcerpts", *item, *period, select = "serviceDate text"),
            clerk.reading("tryHintSetting", "input" to hintSetting("extraKeywords" to "架空の語句"), select = "shownBefore shownAfter"),
            clerk.reading("hintSettings", select = "setting { $HINT_SETTING } itemName changedByName isAbolished"),
        ) {
            val written = tumorVisit()
            write(written, "治療の方針を説明した。")
            answer(hints(written).single(), "書いてある")
            val resolved = tumorVisit()
            hints(resolved)
            write(resolved, "治療計画を書いた。")
            hints(resolved)
            finish(resolved, "治療計画を書いた。")
            clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to accounting(resolved)["accounting"].recordId, select = "difference")
            if (it > 1) hints(tumorVisit())
            clerk.mutate("saveHintSetting", "input" to hintSetting("procedureCode" to "$it", "isEnabled" to false), select = "id")
        }
    }
}
