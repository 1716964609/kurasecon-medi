package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.karte.DiseaseView
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitution
import com.sunlightjetrans.kurasecon.medi.karte.PatientAccidentInsurance
import com.sunlightjetrans.kurasecon.medi.karte.PatientAccidentInsuranceAccidentType
import com.sunlightjetrans.kurasecon.medi.karte.PatientAccidentInsuranceKind
import com.sunlightjetrans.kurasecon.medi.karte.PatientRules
import com.sunlightjetrans.kurasecon.medi.karte.PatientSex
import java.math.BigDecimal
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/** 労災のレセプトに書く、労災保険とその月の登録 */
class AccidentClaim(val insurance: PatientAccidentInsurance, val month: AccidentInsuranceMonth?)

/** 労災のファイルの、請求書の部分に書くもの */
class AccidentClaimHeader(val treatmentMonth: YearMonth, val isTaxExempt: Boolean, val bedCount: Int, /** 初回分で、監督署のコードが分かるときだけ */ val office: LaborOffice?)

/** 労災レセプト電算処理システムの記録条件仕様（医科用、令和 8 年 6 月版）に従って、請求ファイルを書く */
class AccidentUkeWriter(private val institution: MedicalInstitution, private val header: AccidentClaimHeader, private val claims: Map<Long, AccidentClaim>) : ClaimWriter {
    private val records = mutableListOf<String>()
    private var count = 0
    private var amount = BigDecimal.ZERO

    init {
        record(
            "IR", null, institution.institutionCode.take(2), institution.institutionCode.substring(2, 3), institution.institutionCode.takeLast(7), null, UkeText.wide(institution.name, 20),
            header.treatmentMonth.format(MONTH), "00", institution.phoneNumber.filter { it in '0'..'9' || it in "-()" }.take(15),
        )
    }

    private fun record(vararg fields: String?) = record(fields.toList())
    private fun record(fields: List<String?>) { records += fields.joinToString(",") { it.orEmpty() } }

    override fun add(content: ReceiptContent, details: ClaimDetails, outside: List<OutsidePrescription>, origin: ReturnedOrigin?) {
        val claim = claims.getValue(content.receipt.id)
        val (insurance, month) = checked(content, claim)
        count++
        val isInpatient = content.receipt.scope == ReceiptScope.入院
        common(content, details, isInpatient)
        accident(content, insurance, month, isInpatient)
        content.diseases.forEach(::disease)
        content.lines.forEach(::line)
        remarks(content.remarks)
        content.symptomDescriptions.forEach { description ->
            description.text.lines().filter { it.isNotBlank() }.flatMap { UkeText.wide(it).chunked(UkeWriter.SYMPTOM) }.forEachIndexed { i, text -> record("SJ", description.category.take(2).takeIf { i == 0 }, text) }
        }
    }

    /** 書けない理由は、すべてまとめて示す */
    private fun checked(content: ReceiptContent, claim: AccidentClaim): Pair<PatientAccidentInsurance, AccidentInsuranceMonth> {
        val insurance = claim.insurance
        val problems = listOfNotNull(
            "短期給付ではないので、請求ファイルを作れません。別の方法で請求してください（BR-213）".takeIf { insurance.kind != PatientAccidentInsuranceKind.短期給付 },
            "当月の転帰、療養期間、新継再別、請求回数が登録されていません".takeIf { claim.month == null },
            "生年月日が登録されていません".takeIf { content.patient.birthDate == null },
            "性別が登録されていません".takeIf { content.patient.sex == PatientSex.不明 },
            "労災保険の区分（業務災害か通勤災害）が登録されていません".takeIf { insurance.accidentType == null },
            "負傷または発病の日が登録されていません".takeIf { insurance.injuredOn == null },
            "労働保険番号は 14 桁の数字で登録してください".takeIf { insurance.laborInsuranceNumber?.matches(LABOR_INSURANCE_NUMBER) == false },
            "労災保険を選んだ病名がありません".takeIf { content.diseases.isEmpty() },
            "傷病の経過がありません。労災保険を選んだ症状詳記を登録してください".takeIf { progressOf(content).isEmpty() },
            "DPC の包括評価のレセプトは、このファイルに入れられません".takeIf { content.dpcPoints != 0 },
        )
        if (problems.isNotEmpty()) throw UnwritableReceipt(problems.joinToString("／"))
        return insurance to claim.month!!
    }

    private fun progressOf(content: ReceiptContent) = content.symptomDescriptions.filter { it.category.startsWith(PROGRESS) }.joinToString("\u3000") { it.text.trim() }

    private fun common(content: ReceiptContent, details: ClaimDetails, isInpatient: Boolean) {
        val departments = List(15) { null }
        record(
            listOf(
                "RE", "$count", null, null, UkeText.wide(content.patientName.trim().replace(SPACES, " "), 20), if (content.patient.sex == PatientSex.男) "1" else "2", content.patient.birthDate!!.format(DAY), null,
                details.admittedOn?.takeIf { isInpatient }?.format(DAY), details.wardCodes.joinToString("").takeIf { isInpatient }, null, null, null, content.patient.patientNumber.takeIf { it.matches(PATIENT_NUMBER) },
                null, null, null, null, null, null, null,
            ) + departments + listOf(null, null),
        )
    }

    private fun accident(content: ReceiptContent, insurance: PatientAccidentInsurance, month: AccidentInsuranceMonth, isInpatient: Boolean) {
        val converted = AccidentPrice.yen(BigDecimal(content.totalPoints), header.isTaxExempt)
        val meals = if (isInpatient) content.meals else emptyList()
        val mealAmount = meals.fold(BigDecimal.ZERO) { sum, it -> sum + it.amount }
        val feeAmount = content.lines.fold(BigDecimal.ZERO) { sum, it -> sum + it.feeAmount }
        val total = converted + feeAmount + mealAmount
        amount += total
        record(
            "RR", "${month.claimCount}", if (insurance.accidentType == PatientAccidentInsuranceAccidentType.業務災害) "1" else "3", if (isInpatient) "2" else "3", null, insurance.laborInsuranceNumber ?: UNKNOWN_NUMBER,
            insurance.injuredOn!!.format(DAY), AccidentContinuation.valueOf(month.newOrContinued).code, AccidentOutcome.valueOf(month.outcome).code, month.periodStart.format(DAY), month.periodEnd.format(DAY),
            "${month.actualDays ?: content.receipt.actualDays}", UkeText.wide(PatientRules.toKatakana(content.patient.kana).trim().replace(SPACES, " "), 20), insurance.businessName?.let { UkeText.wide(it, 20) },
            insurance.businessAddress?.let { UkeText.wide(it, 40) }, UkeText.wide(progressOf(content).lines().joinToString(" "), 50), "${content.totalPoints}", UkeText.number(converted),
            UkeText.number(feeAmount), "${meals.filterNot { it.kind in UkeWriter.NOT_MEALS }.sumOf { it.count }}".takeIf { isInpatient }, UkeText.number(mealAmount).takeIf { isInpatient }, UkeText.number(total),
        )
    }

    private fun disease(view: DiseaseView) {
        val codes = view.modifiers.map { it.modifierCode }
        val isCoded = UkeWriter.isCoded(view)
        record(
            "SY", if (isCoded) view.master.code else UkeWriter.UNCODED, view.disease.startDate.format(DAY), null, codes.joinToString("").takeIf { isCoded }, if (isCoded) null else UkeText.wide(view.disease.displayName, 20),
            "01".takeIf { view.disease.isMain }, null,
        )
    }

    private fun line(line: ReceiptLine) {
        val (comments, items) = line.items.partition { it.isComment }
        val counts = line.days.associate { it.date.dayOfMonth to "${it.count}" }
        val days = List(6) { null } + (1..31).map { counts[it] }
        // 金額の項目は、点数の代わりに、金額を書く（BR-368）
        val lastWithPoints = items.indexOfLast { !it.isYen }
        items.forEachIndexed { i, item ->
            val category = line.categoryCode.takeIf { i == 0 }
            val points = "${line.points}".takeIf { i == lastWithPoints }
            val quantity = UkeText.number(item.quantity)
            when {
                item.isYen -> record(listOf("RI", category, item.code, quantity.takeIf { it != "1" }, null, UkeText.number(item.item.unitPrice!! * item.quantity), "${line.times}") + days)
                item.item.medicalProcedureMasterId != null || item.item.accidentFeeItemId != null -> record(listOf("RI", category, item.code, quantity.takeIf { it != "1" }, points, null, "${line.times}") + days)
                item.item.medicineMasterId != null -> record(listOf("IY", category, null, item.code, quantity, points, "${line.times}") + days)
                else -> record(listOf("TO", category, null, item.code, quantity, points, "${line.times}", null, null, null, null) + days)
            }
        }
        comments.forEachIndexed { i, comment -> record("CO", line.categoryCode.takeIf { items.isEmpty() && i == 0 }, null, comment.code, comment.commentValue?.let { UkeText.wide(it, UkeWriter.COMMENT) }) }
    }

    private val ReceiptItem.isYen get() = item.accidentFeeItemId != null && item.unitPrice != null

    private fun remarks(remarks: List<ReceiptRemarksColumn>) {
        val masters = CommentMasterTable.listByIds(remarks.mapNotNull { it.commentMasterId }.toSet())
        remarks.flatMap { remark -> UkeWriter.commentsOf(remark, remark.commentMasterId?.let(masters::getValue)) }.forEachIndexed { i, (code, text) -> record("CO", UkeWriter.WHOLE.takeIf { i == 0 }, null, code, text) }
    }

    override fun finish(): ByteArray {
        val category = if (header.bedCount >= LARGE) "1" else if (header.bedCount >= HOSPITAL) "2" else "3"
        record(
            "RS", category, AppClock.today().format(DAY), header.office?.bureauCode, header.office?.code, institution.accidentInsuranceCode, null, UkeText.wide(institution.address, 40),
            UkeText.alphanumericOrWide(institution.administratorName!!.trim().replace(SPACES, " "), 20), if (header.isTaxExempt) "1150" else "1200", UkeText.number(amount), "$count", "99",
        )
        return (records.joinToString("") { "$it\r\n" } + "\u001A").toByteArray(UkeText.CHARSET)
    }

    private companion object {
        val MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMM")
        val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")
        val SPACES = Regex("[\\s\u3000]+")
        val PATIENT_NUMBER = Regex("[0-9A-Za-z-]{1,20}")
        val LABOR_INSURANCE_NUMBER = Regex("[0-9]{14}")
        const val UNKNOWN_NUMBER = "99999999999999"

        /** 症状詳記の「主な治療行為の経過」 */
        const val PROGRESS = "04"
        const val LARGE = 200
        const val HOSPITAL = 20
    }
}
