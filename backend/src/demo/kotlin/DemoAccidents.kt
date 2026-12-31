package com.sunlightjetrans.kurasecon.medi.demo

import com.sunlightjetrans.kurasecon.medi.common.SimplePdf
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import tools.jackson.databind.JsonNode

/** 事故の場面で使う医療機関。[enroll] は患者を登録し、[visit] は受付を作り、[store] は PDF を置いて場所を返す */
internal class AccidentDesk(
    val admin: DemoApi, val clerk: DemoApi, val doctor: DemoApi, val today: LocalDate,
    val enroll: (name: String, kana: String, birthDate: String, sex: String) -> Long, val visit: (patient: Long, isFirst: Boolean, date: LocalDate) -> Long,
    val store: (ByteArray) -> String, val drainQueue: () -> Unit,
)

/**
 * 画面を一通り試すための、架空の交通事故。人も保険会社も、文書料も架空である。
 * 項目の金額は、docs/kurasecon-medi-jibaiseki-v1.0.md の UC-078 の表の値だけを使う。
 */
internal class DemoAccidents(private val desk: AccidentDesk) {
    private val clerk = desk.clerk
    private val doctor = desk.doctor
    private val today = desk.today
    private val lastMonth = YearMonth.from(today).minusMonths(1)
    private val companies: List<Long>

    init {
        fun service(name: String, price: Int) =
            desk.admin.mutate("registerNonInsuredService", "input" to mapOf("name" to name, "category" to "文書料", "isPosted" to true, "priceWithTax" to "$price", "taxRate" to 10), select = "id").recordId
        val standard = mapOf(
            "method" to "自賠責の基準", "technicalRatePercent" to 20, "certificateServiceId" to service("架空の自賠責診断書", 4400), "statementServiceId" to service("架空の自賠責明細書", 2200),
            "residualCertificateServiceId" to service("架空の後遺障害診断書", 6600),
        )
        desk.admin.mutate("registerAutoLiabilityStandard", "effectiveFrom" to DemoMasters.FROM, "input" to standard, select = "registeredByName")
        companies = listOf("架空あおぞら損害保険", "架空みらい火災", "架空共済組合").mapIndexed { i, name ->
            val input = mapOf("name" to name, "department" to "架空の損害サービス課", "postalCode" to "000-0000", "address" to "東京都架空区${i + 5}-1", "phoneNumber" to "03-0000-900${i + 1}")
            clerk.mutate("registerAutoInsurer", "input" to input, select = "id").recordId
        }
    }

    /** [admittedPatient] は、一括対応で入院中にする患者 */
    fun fill(admittedPatient: Long, stay: Long, admittedOn: LocalDate) {
        ongoing()
        undecided()
        stopped()
        paidByPatient()
        commuting()
        fixed()
        inHospital(admittedPatient, stay, admittedOn)
        desk.drainQueue()
    }

    /** 一括対応で治療中。先月分の会計は確定済みで、診断書はまだない */
    private fun ongoing() = person("架空 追突", "カクウ ツイトツ", "1985-06-12", "男", lastMonth.atDay(3), "架空の頸部").run {
        coverAll(companies[0])
        for (day in listOf(4, 11, 18)) treat(lastMonth.atDay(day))
    }

    /** 支払方法が「確認中」のまま、1 か月以上たった */
    private fun undecided() = person("架空 確認中", "カクウ カクニンチュウ", "1992-02-20", "女", today.minusDays(40), "架空の右膝").run {
        treat(today.minusDays(39), isConfirmed = false)
        contact("一括対応にするかを問い合わせた。架空の返事を待っている", "その他")
    }

    /** 保険会社が一括対応をやめ、先月から健康保険にした。傷病届は未提出。一括対応の分は、1 か月分に一部だけ入金がある */
    private fun stopped() = person("架空 切替", "カクウ キリカエ", "1978-08-08", "男", lastMonth.minusMonths(1).atDay(5), "架空の腰部").run {
        val insurer = coverAll(companies[1])
        val month = lastMonth.minusMonths(1)
        for (day in listOf(6, 13, 20)) treat(month.atDay(day))
        certify(month)
        val statement = claim(month)
        clerk.mutate("recordStatementSent", "id" to statement.recordId, "on" to today, select = "id")
        val paid = statement["billedAmount"].asString().toBigDecimal().divideToIntegralValue(BigDecimal(2))
        val payment = mapOf("autoInsurerId" to companies[1], "paidOn" to today, "amount" to paid, "transferName" to "カクウミライカサイ", "allocations" to listOf(mapOf("statementId" to statement.recordId, "amount" to paid)))
        clerk.mutate("registerInsurerPayment", "input" to payment, select = "isCanceled")
        contact("治療が長いので、先月から一括対応をやめると連絡があった", "一括対応の終了", insurer, "受けた")
        val switched = mapOf("method" to "健康保険", "copaymentPayer" to "患者")
        clerk.mutate("switchPaymentRoute", "accidentId" to accident, "startDate" to lastMonth.atDay(1), "input" to switched, "reason" to "保険会社がやめた", "note" to "架空の連絡による", select = "notices")
        desk.drainQueue()
        for (day in listOf(2, 16)) treat(lastMonth.atDay(day))
    }

    /** 窓口で全額を払った。診断書と明細書は作ったが、まだ渡していない */
    private fun paidByPatient() = person("架空 窓口", "カクウ マドグチ", "1969-03-17", "女", lastMonth.atDay(6), "架空の左手首").run {
        decide("窓口で全額")
        val cash = clerk.query("paymentMethods", select = "id name").first { it["name"].asString() == "現金" }.recordId
        for (day in listOf(7, 14)) {
            val invoice = treat(lastMonth.atDay(day))!!
            clerk.mutate("registerPayment", "invoiceId" to invoice["invoice"].recordId, "input" to mapOf("amount" to invoice["amount"].asString(), "paymentMethodId" to cash), select = "pastUnpaid")
        }
        certify(lastMonth)
        claim(lastMonth)
    }

    /** 通勤中の事故で、労災 */
    private fun commuting() {
        val patient = desk.enroll("架空 通勤", "カクウ ツウキン", "1990-10-05", "男")
        val on = today.minusDays(6)
        val insurance = mapOf("kind" to "短期給付", "accidentType" to "通勤災害", "injuredOn" to on, "businessName" to "架空商事", "businessAddress" to "東京都架空区9-1")
        val workers = clerk.mutate("registerAccidentInsurance", "patientId" to patient, "input" to insurance, select = "id").recordId
        Case(patient, register(patient, on, "架空の右足首", "通勤中", workers), on).treat(on)
    }

    /** 症状固定になり、後遺障害診断書は下書き */
    private fun fixed() = person("架空 固定", "カクウ コテイ", "1957-12-01", "女", lastMonth.minusMonths(1).atDay(2), "架空の右肩").run {
        coverAll(companies[2], "診断書", "診療報酬明細書", "後遺障害診断書")
        for (date in listOf(lastMonth.minusMonths(1).atDay(3), lastMonth.atDay(5), lastMonth.atDay(19))) treat(date)
        doctor.mutate("endAccidentTreatment", "accidentId" to accident, "status" to "症状固定", "on" to lastMonth.atDay(19), select = "notices")
        val draft = doctor.query("prepareResidualCertificate", "accidentId" to accident, select = "certificate { diseaseNames inpatientDays outpatientFrom outpatientTo outpatientActualDays }")["certificate"]
        val input = mapOf(
            "occupation" to "架空の事務職", "diseaseNames" to draft["diseaseNames"].asString(), "inpatientDays" to draft["inpatientDays"].asInt(), "outpatientFrom" to draft["outpatientFrom"].asString(),
            "outpatientTo" to draft["outpatientTo"].asString(), "outpatientActualDays" to draft["outpatientActualDays"].asInt(), "subjectiveSymptoms" to "架空の症状：腕を上げると肩が痛む", "objectiveFindings" to "架空の所見",
            "findings" to listOf(mapOf("kind" to "関節の可動域", "site" to "架空の肩関節", "movement" to "屈曲", "passiveRight" to 110, "passiveLeft" to 180, "activeRight" to 90, "activeLeft" to 180)),
        )
        doctor.mutate("saveResidualCertificate", "accidentId" to accident, "input" to input, select = "doctorName")
    }

    /** 一括対応で入院中 */
    private fun inHospital(patient: Long, stay: Long, admittedOn: LocalDate) = Case(patient, register(patient, admittedOn, "架空の大腿部"), admittedOn).run {
        coverAll(companies[0])
        clerk.mutate("setHospitalizationInsurance", "hospitalizationId" to stay, "insuranceCombinationId" to combinationOn(admittedOn), "startDate" to admittedOn, select = "hospitalization { id }")
        disease("入院")
        desk.drainQueue()
        clerk.mutate("importInpatientCosts", "hospitalizationId" to stay, "from" to admittedOn, "to" to today, select = "id")
    }

    private fun person(name: String, kana: String, birthDate: String, sex: String, on: LocalDate, site: String): Case {
        val patient = desk.enroll(name, kana, birthDate, sex)
        return Case(patient, register(patient, on, site), on).also { it.disease("外来") }
    }

    /** 初診は、事故の次の日。通勤中の事故と入院は、その日 */
    private fun register(patient: Long, on: LocalDate, site: String, workRelation: String = "どちらでもない", workers: Long? = null): Long {
        val isSameDay = workers != null || workRelation == "通勤中" || on > today.minusDays(6)
        val input = mapOf(
            "accidentDate" to on, "accidentTime" to "08:15", "place" to "東京都架空区の交差点", "situation" to if (workers == null) "運転中" else "自転車", "counterpart" to "保険あり", "workRelation" to workRelation, "policeReport" to "人身事故",
            "injuredSite" to site, "firstVisitOn" to if (isSameDay) on else on.plusDays(1),
        )
        return clerk.mutate("registerTrafficAccident", "patientId" to patient, "input" to input, "accidentInsuranceId" to workers, select = "accident { id }")["accident"].recordId
    }

    /** 1 人の患者の、一つの事故 */
    private inner class Case(val patient: Long, val accident: Long, val on: LocalDate) {
        private var isTreated = false

        fun disease(scope: String) = doctor.mutate(
            "registerPatientDisease", "patientId" to patient, "input" to mapOf("diseaseCode" to "205", "isMain" to true, "scope" to scope, "startDate" to on, "trafficAccidentId" to accident), select = "disease { id }",
        )

        fun decide(method: String, vararg more: Pair<String, Any?>) {
            clerk.mutate("decidePaymentRoute", "accidentId" to accident, "input" to mapOf("method" to method, *more), select = "notices")
            desk.drainQueue()
        }

        /** 保険会社を足し、同意書を登録し、一括対応にする */
        fun coverAll(company: Long, vararg documents: String = arrayOf("診断書", "診療報酬明細書")): Long {
            val link = mapOf("autoInsurerId" to company, "role" to "相手の任意保険", "claimNumber" to "架空-%04d".format(accident), "contactPerson" to "架空 担当", "contactPhone" to "03-0000-9100")
            val insurer = clerk.mutate("addAccidentInsurer", "accidentId" to accident, "input" to link, select = "insurers { accidentInsurer { id } }")["insurers"].last()["accidentInsurer"].recordId
            val key = desk.store(SimplePdf.of("架空の同意書", listOf("診療の情報を、保険会社に渡すことに同意します。", "この同意書は、画面を試すための架空のものです。")))
            val file = clerk.mutate("savePatientFile", "patientId" to patient, "storageKey" to key, "input" to mapOf("title" to "架空の同意書"), select = "id").recordId
            val consent = mapOf("accidentInsurerId" to insurer, "documents" to documents.toList(), "consentedOn" to on.plusDays(1).coerceAtMost(today), "signer" to "本人", "patientFileId" to file)
            clerk.mutate("registerDisclosureConsent", "accidentId" to accident, "input" to consent, select = "notices")
            contact("一括対応にすると連絡があった", "一括対応の開始", insurer, "受けた")
            decide("一括対応", "accidentInsurerId" to insurer, "coveredRange" to "架空の部位", "explainedOn" to on.plusDays(1).coerceAtMost(today))
            return insurer
        }

        fun contact(content: String, kind: String, insurer: Long? = null, direction: String = "かけた") =
            clerk.mutate("recordInsurerContact", "accidentId" to accident, "input" to mapOf("accidentInsurerId" to insurer, "direction" to direction, "kind" to kind, "content" to content), select = "notices")

        fun combinationOn(date: LocalDate): Long = clerk.query("patientTrafficAccidents", "patientId" to patient, select = "routes { route { insuranceCombinationId startDate } }").first()["routes"].toList()
            .map { it["route"] }.last { LocalDate.parse(it["startDate"].asString()) <= date }["insuranceCombinationId"].asLong()

        /** 診察を終え、会計を事故の分にして確定する。確定した請求を返す */
        fun treat(date: LocalDate, isConfirmed: Boolean = true): JsonNode? {
            val session = desk.visit(patient, !isTreated, date)
            isTreated = true
            val target = "sessionId" to session
            doctor.mutate("openOutpatientRecord", target, select = "isEditable")
            doctor.mutate("saveOutpatientRecord", target, "input" to mapOf("content" to "S: 架空の痛みがある\nO: 架空の所見\nP: 架空の処置を続ける"), select = "id")
            doctor.mutate("requestAccounting", "header" to mapOf(target), "input" to mapOf("items" to listOf(mapOf("procedureCode" to DemoMasters.TREATMENT))), select = "order { id }")
            doctor.mutate("finishConsultation", target, select = "session { id }")
            desk.drainQueue()
            val view = clerk.query("sessionAccounting", target, select = "accounting { id } units { unit { id } }")
            val combination = combinationOn(date)
            for (unit in view["units"]) clerk.mutate("updateCalculationUnit", "calculationUnitId" to unit["unit"].recordId, "input" to mapOf("insuranceCombinationId" to combination), select = "totalPoints")
            if (!isConfirmed) return null
            return clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to view["accounting"].recordId, select = "sessionAccounting { invoice { amount invoice { id } } }")["sessionAccounting"]["invoice"]
        }

        /** その月の診断書を、記録から数えた日数で書いて確定する */
        fun certify(month: YearMonth) {
            val draft = doctor.query("prepareAccidentCertificate", "accidentId" to accident, "from" to month.atDay(1), "to" to month.atEndOfMonth(), select = "certificate { periodStart periodEnd treatmentStartedOn outpatientActualDays } diseases { patientDiseaseId }")
            val initial = draft["certificate"]
            val input = mapOf(
                "periodStart" to initial["periodStart"].asString(), "periodEnd" to initial["periodEnd"].asString(), "treatmentStartedOn" to initial["treatmentStartedOn"].asString(), "patientDiseaseIds" to draft["diseases"].toList().map { it["patientDiseaseId"].asLong() },
                "course" to "架空の経過：痛みは少しずつ軽くなっている", "outcome" to "継続", "inpatientDays" to 0, "outpatientActualDays" to initial["outpatientActualDays"].asInt(),
            )
            val saved = doctor.mutate("saveAccidentCertificate", "accidentId" to accident, "input" to input, select = "certificate { id }")["certificate"].recordId
            doctor.mutate("confirmAccidentCertificate", "id" to saved, select = "doctorName")
        }

        /** その月の明細書を確定する */
        fun claim(month: YearMonth): JsonNode {
            val row = clerk.query("accidentMonths", "accidentId" to accident, select = "treatmentMonth scope periodStart periodEnd route { id }").first { it["treatmentMonth"].asString() == "$month" }
            val input = mapOf("paymentRouteId" to row["route"].recordId, "scope" to row["scope"].asString(), "periodStart" to row["periodStart"].asString(), "periodEnd" to row["periodEnd"].asString())
            return clerk.mutate("confirmAccidentStatement", "input" to input, select = "statement { id billedAmount }")["statement"]
        }
    }
}
