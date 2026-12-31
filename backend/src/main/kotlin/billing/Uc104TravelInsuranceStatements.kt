package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.FileStorage
import com.sunlightjetrans.kurasecon.medi.common.SimplePdf
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.karte.Diseases
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitutionTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientDiseaseScope
import com.sunlightjetrans.kurasecon.medi.karte.PatientDiseaseStatus
import com.sunlightjetrans.kurasecon.medi.karte.PatientFile
import com.sunlightjetrans.kurasecon.medi.karte.PatientFileTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientName
import com.sunlightjetrans.kurasecon.medi.karte.PatientNameKind
import com.sunlightjetrans.kurasecon.medi.karte.PatientNameSource
import com.sunlightjetrans.kurasecon.medi.karte.PatientNotations
import com.sunlightjetrans.kurasecon.medi.karte.Session
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.time.LocalDate

@GraphQLDescription("旅行保険に出す明細（UC-104）")
data class TravelInsuranceStatement(
    val institutionName: String, val institutionAddress: String?, val institutionPhoneNumber: String?, val patientNumber: String,
    @GraphQLDescription("旅券と同じローマ字の氏名。登録がなければ空（A2）") val romanName: String?,
    @GraphQLDescription("保険の資格にある氏名") val officialName: String,
    val birthDate: LocalDate?, val visitedOn: LocalDate, val issuedOn: LocalDate,
    @GraphQLDescription("診察、投薬などの分類ごとの額") val lines: List<TravelInsuranceLine>,
    @GraphQLDescription("公式の英語名がないので、日本語のまま（BR-483）") val diseaseNames: List<String>,
    val totalAmount: BigDecimal, val paidAmount: BigDecimal,
)

data class TravelInsuranceLine(val section: String, @GraphQLDescription("分類の英語") val sectionInEnglish: String, val amount: BigDecimal)

class TravelInsuranceStatements(private val storage: FileStorage) {
    /** 手順 4。渡すたびに 1 枚残す */
    fun save(session: Session): PatientFile {
        val statement = of(session)
        if (statement.romanName == null) reject("ローマ字の氏名がありません。氏名の表記を登録してから、もう一度選んでください")
        val stored = storage.save(institutionId(), "application/pdf", SimplePdf.multilingual(TITLE, printed(statement)).inputStream())
        return PatientFileTable.add(PatientFile(0, session.patientId, null, "$TITLE ${statement.visitedOn}", null, stored.mimeType, stored.key, AppClock.now()))
    }

    /** 金額は円だけ（BR-484） */
    private fun printed(statement: TravelInsuranceStatement): List<String> = with(statement) {
        listOfNotNull(
            "$TITLE / Medical Statement for Travel Insurance", "", institutionName, institutionAddress, institutionPhoneNumber?.let { "電話 / Phone　$it" }, "発行日 / Date of issue　$issuedOn", "",
            "患者番号 / Patient number　$patientNumber", "氏名 / Name　$romanName", "保険の資格にある氏名 / Registered name　$officialName", birthDate?.let { "生年月日 / Date of birth　$it" }, "診療日 / Date of visit　$visitedOn", "",
            "分類ごとの額 / Charges by category",
        ) + lines.map { "　${it.section} / ${it.sectionInEnglish}　${yen(it.amount)}" } + listOf(
            "合計 / Total　${yen(totalAmount)}", "領収した額 / Amount paid　${yen(paidAmount)}",
            "　分類ごとの額は、患者に請求した額を、分類ごとの費用の割合で分けたものです。", "　The amount billed to the patient is divided among the categories in proportion to their cost.", "",
            "病名（日本語） / Diagnosis (in Japanese)",
        ) + diseaseNames.map { "　$it" }.ifEmpty { listOf("　なし / None") }
    }

    private fun yen(amount: BigDecimal) = DecimalFormat("#,##0.##").format(amount).let { "$it 円 / JPY $it" }

    companion object {
        private const val TITLE = "旅行保険の明細"
        private const val UNINSURED = "保険外負担"
        private const val OTHER = "その他"

        /** 分類の英語（BR-483）。ここにない分類は Other にする */
        private val ENGLISH = mapOf(
            "初・再診料" to "Consultation", "医学管理等" to "Medical management", "在宅医療" to "Home medical care", "投薬" to "Medication", "注射" to "Injections", "処置" to "Medical procedures", "手術" to "Surgery", "麻酔" to "Anesthesia",
            "検査" to "Laboratory and other tests", "病理診断" to "Pathology", "画像診断" to "Diagnostic imaging", "リハビリテーション、精神科専門療法、放射線治療など" to "Rehabilitation and other therapies", OTHER to "Other",
            UNINSURED to "Charges not covered by insurance",
        )

        fun of(session: Session): TravelInsuranceStatement {
            val accounting = OutpatientAccountings.ofSession(session.id)?.let(OutpatientAccountingViews::of)
            val invoice = accounting?.invoice
            if (invoice == null || invoice.invoice.status != InvoiceStatus.確定済) reject("会計を確定して領収してから、旅行保険の明細を出してください")
            if (invoice.balance.signum() > 0 || Payments.paymentsOf(invoice.invoice.id).isEmpty()) reject("領収が終わっていません。領収してから、旅行保険の明細を出してください")
            val institution = MedicalInstitutionTable.get(institutionId())
            val patient = accounting.patient
            val date = session.scheduledAt.toJstDate()
            return TravelInsuranceStatement(
                institution.name, institution.address.ifBlank { null }, institution.phoneNumber.ifBlank { null }, patient.patientNumber, romanNameOf(PatientNotations.of(listOf(patient.id))[patient.id].orEmpty()), patient.name, patient.birthDate,
                date, AppClock.today(), linesOf(accounting, invoice), diseasesOn(patient.id, date), invoice.amount, invoice.paidAmount,
            )
        }

        /** 旅券で確かめたものを先に選ぶ */
        private fun romanNameOf(names: List<PatientName>): String? =
            names.filter { it.kind == PatientNameKind.ローマ字 }.maxWithOrNull(compareBy({ it.source == PatientNameSource.旅券 }, { it.confirmedAt }, { it.id }))?.name

        private fun diseasesOn(patientId: Long, date: LocalDate): List<String> = Diseases.of(patientId).filter {
            it.status == PatientDiseaseStatus.承認済 && it.scope != PatientDiseaseScope.入院 && it.startDate <= date && (it.endDate == null || it.endDate >= date)
        }.sortedBy { !it.isMain }.map { it.displayName }.distinct()

        /**
         * 患者に請求した額を、領収書と同じ区分に分ける。負担割合と公費で変わるので、保険組合せごとに、費用の割合で分ける。
         * 合計は、請求した額と 1 円も違わない
         */
        private fun linesOf(accounting: SessionAccountingView, view: InvoiceView): List<TravelInsuranceLine> {
            val invoice = view.invoice
            val insured = invoice.overriddenAmount ?: invoice.insuranceAmount
            val charges = accounting.charges.associateBy { it.insuranceCombinationId }
            val units = OutpatientDocumentBuilder.insuredUnits(accounting)
            fun costOf(unit: CalculationUnitView) = Calculators.medicalCost(BigDecimal(unit.totalPoints)) + unit.unit.feeAmount * BigDecimal(unit.unit.times)
            val costs = units.groupBy { it.unit.insuranceCombinationId }.mapValues { (_, all) -> all.fold(BigDecimal.ZERO) { sum, it -> sum + costOf(it) } }
            val shares = units.groupBy { OutpatientDocumentBuilder.sectionOf(it.unit.categoryCode) }.mapValues { (_, all) ->
                all.fold(BigDecimal.ZERO) { sum, it ->
                    val cost = costs.getValue(it.unit.insuranceCombinationId)
                    if (cost.signum() == 0) sum else sum + (charges[it.unit.insuranceCombinationId]?.amount ?: BigDecimal.ZERO) * costOf(it).divide(cost, SCALE, RoundingMode.HALF_UP)
                }
            }
            // 保険の負担が 0 円の会計で額を書き換えたときは、費用の割合だけで分ける
            val weights = if (shares.values.any { it.signum() > 0 }) shares else units.groupBy { OutpatientDocumentBuilder.sectionOf(it.unit.categoryCode) }.mapValues { (_, all) -> all.fold(BigDecimal.ZERO) { sum, it -> sum + costOf(it) } }
            val lines = divide(insured, weights).ifEmpty { if (insured.signum() > 0) mapOf(OTHER to insured) else emptyMap() }
            val others = view.amount - insured
            return (lines.toList() + listOf(UNINSURED to others).filter { others.signum() != 0 }).map { (section, amount) -> TravelInsuranceLine(section, ENGLISH[section] ?: ENGLISH.getValue(OTHER), amount) }
        }

        /** 1 円単位に切り捨てて分け、残りを、端数の大きいものから 1 円ずつ足す */
        fun divide(total: BigDecimal, weights: Map<String, BigDecimal>): Map<String, BigDecimal> {
            val sum = weights.values.fold(BigDecimal.ZERO, BigDecimal::add)
            if (sum.signum() == 0) return emptyMap()
            val exact = weights.mapValues { total * it.value.divide(sum, SCALE, RoundingMode.HALF_UP) }
            val floors = exact.mapValues { it.value.setScale(0, RoundingMode.DOWN) }
            val left = (total - floors.values.fold(BigDecimal.ZERO, BigDecimal::add)).toInt()
            val raised = exact.keys.sortedByDescending { exact.getValue(it) - floors.getValue(it) }.take(left).toSet()
            return floors.mapValues { (section, amount) -> if (section in raised) amount + BigDecimal.ONE else amount }
        }

        private const val SCALE = 12
    }
}

class TravelInsuranceQuery : Query {
    @GraphQLDescription("UC-104 手順 2：旅行保険に出す明細。領収していなければ断る")
    fun travelInsuranceStatement(sessionId: Long): TravelInsuranceStatement = TravelInsuranceStatements.of(SessionTable.get(sessionId))
}

class TravelInsuranceMutation(private val statements: TravelInsuranceStatements) : Mutation {
    @GraphQLDescription("UC-104 手順 4：渡した明細を PDF にして、患者のファイルに保存する")
    fun saveTravelInsuranceStatement(sessionId: Long): PatientFile = statements.save(SessionTable.get(sessionId))
}
