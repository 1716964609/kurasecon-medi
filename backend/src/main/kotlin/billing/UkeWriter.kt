package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.karte.Ages
import com.sunlightjetrans.kurasecon.medi.karte.DiseaseView
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationLocationTable
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationStatus
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitution
import com.sunlightjetrans.kurasecon.medi.karte.PatientBurdenExemptionKind
import com.sunlightjetrans.kurasecon.medi.karte.PatientBurdenExemptionTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientCeilingAmountApplication
import com.sunlightjetrans.kurasecon.medi.karte.PatientCeilingAmountApplicationIncomeCategory
import com.sunlightjetrans.kurasecon.medi.karte.PatientCeilingAmountApplicationTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientDiseaseOutcome
import com.sunlightjetrans.kurasecon.medi.karte.PatientHealthInsuranceInsuranceSystem
import com.sunlightjetrans.kurasecon.medi.karte.PatientHealthInsuranceRelationship
import com.sunlightjetrans.kurasecon.medi.karte.PatientLimitRules
import com.sunlightjetrans.kurasecon.medi.karte.PatientRules
import com.sunlightjetrans.kurasecon.medi.karte.PatientSex
import com.sunlightjetrans.kurasecon.medi.karte.PlaceVersions
import com.sunlightjetrans.kurasecon.medi.karte.WardWardType
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.neq

/** 再請求で引き継ぐ、返戻ファイルの内容。履歴は、審査支払機関が書いたままにする */
class ReturnedOrigin(val searchNumber: String?, val history: List<String>)

/** 請求ファイルの 1 種類の形。医療保険と労災で違う */
interface ClaimWriter {
    /** 書けない内容があれば、何も足さずに [UnwritableReceipt] を投げる */
    fun add(content: ReceiptContent, details: ClaimDetails, outside: List<OutsidePrescription>, origin: ReturnedOrigin?)
    fun finish(): ByteArray
}

/** ファイルに書けない理由。そのレセプトだけを外す */
class UnwritableReceipt(message: String) : Exception(message)

/** レセプトの内容のほかに、請求ファイルに書くもの */
class ClaimDetails(
    val admittedOn: LocalDate?, val wardCodes: List<String>, val burdens: List<ReceiptBurden>, val ceiling: PatientCeilingAmountApplication?, val exemption: PatientBurdenExemptionKind?,
) {
    companion object {
        private val WARD_CODES = mapOf(WardWardType.精神 to "01", WardWardType.療養 to "07")

        fun of(contents: List<ReceiptContent>): Map<Long, ClaimDetails> {
            if (contents.isEmpty()) return emptyMap()
            val patientIds = contents.map { it.patient.id }.toSet()
            val inpatientIds = contents.filter { it.receipt.scope == ReceiptScope.入院 }.map { it.patient.id }.toSet()
            val stays = HospitalizationTable.list {
                (HospitalizationTable.patientId inList inpatientIds) and (HospitalizationTable.status neq HospitalizationStatus.入院予定) and (HospitalizationTable.admittedOn lessEq contents.maxOf { it.receipt.periodEnd })
            }
            val locations = HospitalizationLocationTable.list { (HospitalizationLocationTable.hospitalizationId inList stays.map { it.id }) and (HospitalizationLocationTable.isCompleted eq true) }.sortedBy { it.movedAt!!.toInstant() }.groupBy { it.hospitalizationId }
            val places = PlaceVersions.of(locations.values.flatten().map { it.wardId }.toSet(), emptyList())
            val ceilings = PatientCeilingAmountApplicationTable.list { PatientCeilingAmountApplicationTable.patientId inList patientIds }.groupBy { it.patientId }
            val exemptions = PatientBurdenExemptionTable.list { PatientBurdenExemptionTable.patientId inList patientIds }.groupBy { it.patientId }
            val calendars = CostCalendarTable.list { (CostCalendarTable.hospitalizationId inList stays.map { it.id }) and (CostCalendarTable.yearMonth inList contents.map { it.receipt.treatmentMonth }.toSet()) }.groupBy { it.hospitalizationId to it.yearMonth }
            return contents.associate { content ->
                val receipt = content.receipt
                val own = if (receipt.scope == ReceiptScope.外来) emptyList() else stays.filter { it.patientId == receipt.patientId && (it.dischargedOn == null || it.dischargedOn >= receipt.periodStart) && it.admittedOn!! <= receipt.periodEnd }.sortedBy { it.admittedOn }
                val moves = own.flatMap { stay ->
                    val all = locations[stay.id].orEmpty().filter { it.movedAt!!.toJstDate() <= receipt.periodEnd }
                    all.withIndex().filter { (i, _) -> i == all.lastIndex || all[i + 1].movedAt!!.toJstDate() > receipt.periodStart }.flatMap { (i, location) ->
                        val from = maxOf(location.movedAt!!.toJstDate(), receipt.periodStart)
                        val until = maxOf(from, minOf(all.getOrNull(i + 1)?.movedAt?.toJstDate()?.minusDays(1) ?: receipt.periodEnd, stay.dischargedOn ?: receipt.periodEnd, receipt.periodEnd))
                        places.wardsBetween(location.wardId, Period(from, until))
                    }
                }
                val burdens = if (receipt.scope == ReceiptScope.外来) PatientBurdens.monthly(content.patient, YearMonth.parse(receipt.treatmentMonth)).filter { it.date in receipt.periodStart..receipt.periodEnd }
                // 入院の負担額は月ごとなので、分けたレセプトでは最後のものに書く
                else if (receipt.periodEnd != YearMonth.parse(receipt.treatmentMonth).atEndOfMonth()) emptyList()
                else own.flatMap { calendars[it.id to receipt.treatmentMonth].orEmpty() }.flatMap { InpatientBurdens.of(content.patient, it).receiptBurdens }
                receipt.id to ClaimDetails(
                    own.firstOrNull()?.admittedOn, moves.mapNotNull { WARD_CODES[it.wardType] }.fold(emptyList<String>()) { all, code -> if (all.lastOrNull() == code) all else all + code }.take(4), burdens,
                    PatientLimitRules.ceilingOn(ceilings[receipt.patientId].orEmpty(), receipt.periodEnd), exemptions[receipt.patientId].orEmpty().firstOrNull { receipt.periodEnd in Period(it.validFrom, it.validTo) }?.kind,
                )
            }
        }
    }
}

/**
 * レセプト電算処理システムの記録条件仕様（医科、令和 8 年 8 月版）に従って、請求ファイルを書く（C-039）。
 * 資格確認レコードは任意で、枝番を持っていないので書かない。
 */
class UkeWriter(private val institution: MedicalInstitution, private val claimMonth: YearMonth, private val payer: UkeFilePayer) : ClaimWriter {
    private val records = mutableListOf<String>()
    var count = 0
        private set
    var totalPoints = 0L
        private set

    init {
        record(
            "IR", if (payer == UkeFilePayer.社会保険) "1" else "2", institution.institutionCode.take(2), institution.institutionCode.substring(2, 3), institution.institutionCode.takeLast(7), null,
            UkeText.wide(institution.name, 20), claimMonth.format(MONTH), "00", institution.phoneNumber.filter { it in '0'..'9' || it in "-()" }.take(15),
        )
    }

    private fun record(vararg fields: String?) = record(fields.toList())
    private fun record(fields: List<String?>) { records += fields.joinToString(",") { it.orEmpty() } }

    override fun add(content: ReceiptContent, details: ClaimDetails, outside: List<OutsidePrescription>, origin: ReturnedOrigin?) {
        val birthDate = content.patient.birthDate ?: throw UnwritableReceipt("生年月日が登録されていません")
        if (content.patient.sex == PatientSex.不明) throw UnwritableReceipt("性別が登録されていません")
        if (content.dpcPoints != 0) throw UnwritableReceipt("DPC の包括評価のレセプトは、別の記録条件仕様で請求します。このファイルには入れられません")
        if (content.insurance == null && content.subsidies.isEmpty()) throw UnwritableReceipt("請求先の保険または公費がありません")
        count++
        val single = Single(content, details, birthDate, origin?.searchNumber)
        single.write(outside)
        records += origin?.history.orEmpty()
        totalPoints += single.claimedPoints
    }

    /** ファイルの内容。最後に EOF（1A）を付ける */
    override fun finish(): ByteArray {
        record("GO", "$count", "$totalPoints", "99")
        return (records.joinToString("") { "$it\r\n" } + "\u001A").toByteArray(UkeText.CHARSET)
    }

    /** 一つのレセプト */
    private inner class Single(private val content: ReceiptContent, private val details: ClaimDetails, private val birthDate: LocalDate, private val searchNumber: String?) {
        private val receipt = content.receipt
        private val isInpatient = receipt.scope == ReceiptScope.入院
        private val subsidies = content.subsidies.take(MAX_SUBSIDIES)
        private val links = ClaimGroups(content.lines.map { it.insuranceCombinationId } + receipt.insuranceCombinationId).subsidyIds
        private val isElderly = content.insurance?.insuranceSystem == PatientHealthInsuranceInsuranceSystem.後期高齢者

        /** 主保険の点数。公費だけなら、最初の公費の点数 */
        val claimedPoints: Int get() = if (content.insurance != null) content.totalPoints else pointsOf(subsidies.first())

        private fun linesOf(subsidy: ReceiptSubsidy) = content.lines.filter { subsidy.subsidy.id in links[it.insuranceCombinationId].orEmpty() }
        private fun pointsOf(subsidy: ReceiptSubsidy) = linesOf(subsidy).sumOf { it.totalPoints }
        private fun daysOf(lines: List<ReceiptLine>) = lines.filter { line -> line.items.any { !it.isComment } }.flatMap { line -> line.days.map { it.date } }.distinct().sorted()

        fun write(outside: List<OutsidePrescription>) {
            common()
            insurer()
            subsidies.forEach(::subsidy)
            visits()
            limits()
            diseases()
            content.lines.forEach(::line)
            outside.forEach(::outside)
            remarks()
            symptoms()
        }

        /** 別表 5 */
        private fun kind(): String {
            val payers = subsidies.size + if (content.insurance == null) 0 else 1
            val inpatient = if (isInpatient) 1 else 0
            if (content.insurance == null) return "12$payers" + if (isInpatient) "1" else "2"
            fun turned(age: Int) = Ages.dateOfTurning(birthDate, age).withDayOfMonth(1).plusMonths(1)
            val person = when {
                isElderly || receipt.periodEnd >= turned(70) -> if (content.burdenRate == 3) (if (isInpatient) 9 else 0) else 8 - inpatient
                receipt.periodEnd < turned(6) -> 4 - inpatient
                content.insurance.relationship == PatientHealthInsuranceRelationship.本人 -> 2 - inpatient
                else -> 6 - inpatient
            }
            return (if (isElderly) "13" else "11") + payers + person
        }

        private fun common() {
            val isNational = content.insurance?.insuranceSystem == PatientHealthInsuranceInsuranceSystem.国保
            val departments = List(15) { null }
            record(
                listOf(
                    "RE", "$count", kind(), YearMonth.parse(receipt.treatmentMonth).format(MONTH), UkeText.wide(content.patientName.trim().replace(SPACES, " "), 20), if (content.patient.sex == PatientSex.男) "1" else "2", birthDate.format(DAY),
                    if (isNational) "${100 - content.burdenRate!! * 10}" else null, details.admittedOn?.takeIf { isInpatient }?.format(DAY), details.wardCodes.joinToString("").takeIf { isInpatient }, limitCategory(),
                    content.specialNotes.take(SpecialNotes.MAX).joinToString("") { it.take(2) }, null, content.patient.patientNumber.takeIf { it.matches(PATIENT_NUMBER) }, null, null, null, null, searchNumber, null, null,
                ) + departments + listOf(UkeText.wide(PatientRules.toKatakana(content.patient.kana).replace(SPACES, ""), 40), null),
            )
        }

        /** 別表 8。外来では、高額療養費を窓口で使ったときだけ書く */
        private fun limitCategory(): String? {
            val ceiling = details.ceiling ?: return null
            if (!isInpatient && details.burdens.none { it.isLimited }) return null
            return when (ceiling.incomeCategory) {
                PatientCeilingAmountApplicationIncomeCategory.区分オ, PatientCeilingAmountApplicationIncomeCategory.`区分オ（境）`, PatientCeilingAmountApplicationIncomeCategory.`住民税非課税Ⅱ` -> if (isInpatient && ceiling.isLongTerm) "2" else "1"
                PatientCeilingAmountApplicationIncomeCategory.`住民税非課税Ⅰ`, PatientCeilingAmountApplicationIncomeCategory.`住民税非課税Ⅰ（境）` -> "3"
                PatientCeilingAmountApplicationIncomeCategory.`住民税非課税Ⅰ（老福）` -> if (isInpatient) "4" else "3"
                else -> null
            }
        }

        private val mealCount get() = content.meals.filterNot { it.kind in NOT_MEALS }.sumOf { it.count }
        private val mealAmount get() = content.meals.fold(BigDecimal.ZERO) { sum, it -> sum + it.amount }

        private fun insurer() {
            val insurance = content.insurance ?: return
            val insured = details.burdens.filter { burden -> content.lines.any { it.insuranceCombinationId == burden.combinationId } }
            val amount = insured.fold(BigDecimal.ZERO) { sum, it -> sum + it.insured }.takeIf { insured.any { it.isLimited } || details.exemption != null }
            record(
                "HO", insurance.insurerNumber.padStart(8), insurance.symbol?.let { UkeText.alphanumericOrWide(it, 19) }, UkeText.alphanumericOrWide(insurance.number, 19), "${receipt.actualDays}", "${content.totalPoints}", null,
                "$mealCount".takeIf { isInpatient }, UkeText.number(mealAmount).takeIf { isInpatient }, null, null, amount?.let { UkeText.number(Calculators.roundToYen(it)) },
                details.exemption?.let { mapOf(PatientBurdenExemptionKind.減額 to "1", PatientBurdenExemptionKind.免除 to "2", PatientBurdenExemptionKind.支払猶予 to "3").getValue(it) }, null, null,
            )
        }

        private fun subsidy(subsidy: ReceiptSubsidy) {
            val lines = linesOf(subsidy)
            val used = details.burdens.filter { burden -> lines.any { it.insuranceCombinationId == burden.combinationId } }.mapNotNull { it.subsidies[subsidy.subsidy.id] }
            // 食事は、保険組合せごとに分けて持っていないので、入院のすべての食事に使った公費として書く
            record(
                "KO", subsidy.subsidy.payerNumber.padStart(8), subsidy.subsidy.recipientNumber?.padStart(7, '0'), null, "${daysOf(lines).size}", "${pointsOf(subsidy)}", used.takeIf { it.isNotEmpty() }?.fold(BigDecimal.ZERO, BigDecimal::add)?.let { UkeText.number(Calculators.roundToYen(it)) },
                null, null, null, "$mealCount".takeIf { isInpatient }, UkeText.number(mealAmount).takeIf { isInpatient },
            )
        }

        private fun daily(counts: Map<Int, String>) = (1..31).map { counts[it] }

        /** 負担者ごとの受診日 */
        private fun visits() {
            fun days(bearer: String, lines: List<ReceiptLine>) = record(listOf("JD", bearer) + daily(daysOf(lines).associate { it.dayOfMonth to "1" }))
            if (receipt.actualDays == 0) return
            if (content.insurance != null) days("1", content.lines)
            subsidies.forEachIndexed { i, it -> days("${i + 2}", linesOf(it)) }
        }

        private fun limits() {
            val isLimited = details.burdens.any { it.isLimited }
            record(listOf("MF", if (!isLimited) "00" else if (details.ceiling?.isMultipleApplicable == true) "02" else "01") + List(31) { null })
        }

        private fun diseases() = content.diseases.forEach { view ->
            val disease = view.disease
            val codes = view.modifiers.map { it.modifierCode }
            val isCoded = isCoded(view)
            record(
                "SY", if (isCoded) view.master.code else UNCODED, disease.startDate.format(DAY), outcomeOf(disease.outcome.takeIf { disease.endDate != null && disease.endDate <= receipt.periodEnd }),
                codes.joinToString("").takeIf { isCoded }, if (isCoded) null else UkeText.wide(disease.displayName, 20), "01".takeIf { disease.isMain }, null,
            )
        }

        /** 別表 18 */
        private fun outcomeOf(outcome: PatientDiseaseOutcome?) = when (outcome) {
            PatientDiseaseOutcome.治癒 -> "2"
            PatientDiseaseOutcome.死亡 -> "3"
            PatientDiseaseOutcome.中止, PatientDiseaseOutcome.転医 -> "4"
            PatientDiseaseOutcome.軽快, null -> "1"
        }

        /** 別表 21。請求する点数のある負担者の組合せ */
        private fun bearerOf(combinationId: Long): String {
            val own = links[combinationId].orEmpty()
            val key = listOfNotNull(0.takeIf { content.insurance != null }) + subsidies.indices.filter { subsidies[it].subsidy.id in own }.map { it + 1 }
            return BEARERS[key] ?: throw UnwritableReceipt("負担区分を決められません")
        }

        /** 一つの算定単位。診療識別は最初のレコードだけ、点数は最後の項目だけに書く */
        private fun line(line: ReceiptLine) {
            val (comments, items) = line.items.partition { it.isComment }
            val bearer = bearerOf(line.insuranceCombinationId)
            val days = daily(line.days.associate { it.date.dayOfMonth to "${it.count}" })
            items.forEachIndexed { i, item -> item(item, line.categoryCode.takeIf { i == 0 }, bearer, "${line.points}".takeIf { i == items.lastIndex }, line.times, days) }
            comments.forEachIndexed { i, comment -> record("CO", line.categoryCode.takeIf { items.isEmpty() && i == 0 }, bearer, comment.code, comment.commentValue?.let { UkeText.wide(it, COMMENT) }) }
        }

        private fun item(item: ReceiptItem, category: String?, bearer: String, points: String?, times: Int, days: List<String?>) {
            val quantity = UkeText.number(item.quantity)
            val noComments = List(6) { null }
            when {
                item.item.medicalProcedureMasterId != null -> record(listOf("SI", category, bearer, item.code, quantity.takeIf { it != "1" }, points, "$times") + noComments + days)
                item.item.medicineMasterId != null -> record(listOf("IY", category, bearer, item.code, quantity, points, "$times") + noComments + days)
                else -> record(listOf("TO", category, bearer, item.code, quantity, points, "$times", null, null, null, null) + noComments + days)
            }
        }

        /** 点検用のファイルだけに入れる、院外処方（BR-197）。点数は 0 にする */
        private fun outside(prescription: OutsidePrescription) = prescription.rps.forEach { rp ->
            val bearer = bearerOf(receipt.insuranceCombinationId)
            val times = rp.rp.days ?: rp.rp.repeatCount ?: 1
            val category = when {
                rp.rp.isAsNeeded -> Categories.AS_NEEDED
                rp.rp.dosageForm.name == "外用" -> Categories.EXTERNAL
                else -> Categories.INTERNAL
            }
            rp.items.forEachIndexed { i, item ->
                record(listOf("IY", category.takeIf { i == 0 }, bearer, item.code, UkeText.number(item.item.dose), "0".takeIf { i == rp.items.lastIndex }, "$times") + List(6) { null } + daily(mapOf(prescription.issuedOn.dayOfMonth to "$times")))
            }
        }

        private fun remarks() {
            val masters = CommentMasterTable.listByIds(content.remarks.mapNotNull { it.commentMasterId }.toSet())
            val bearer = bearerOf(receipt.insuranceCombinationId)
            content.remarks.flatMap { remark -> commentsOf(remark, remark.commentMasterId?.let(masters::getValue)) }.forEachIndexed { i, (code, text) -> record("CO", WHOLE.takeIf { i == 0 }, bearer, code, text) }
        }

        /** 段落ごとにレコードを分け、続きのレコードには区分を書かない */
        private fun symptoms() = content.symptomDescriptions.forEach { description ->
            description.text.lines().filter { it.isNotBlank() }.flatMap { UkeText.wide(it).chunked(SYMPTOM) }.forEachIndexed { i, text -> record("SJ", description.category.take(2).takeIf { i == 0 }, text) }
        }
    }

    companion object {
        private val MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMM")
        private val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")
        private val SPACES = Regex("[\\s\u3000]+")
        private val PATIENT_NUMBER = Regex("[0-9A-Za-z-]{1,20}")
        private const val MAX_SUBSIDIES = 4
        private const val MAX_MODIFIERS = 20

        /** 疑いの病名と、4 桁の修飾語コードがない病名は、名称で書く */
        fun isCoded(view: DiseaseView) = view.modifiers.map { it.modifierCode }.let { codes -> !view.disease.isSuspected && codes.size <= MAX_MODIFIERS && codes.all { it.length == 4 } }

        /** 摘要の 1 件の、コメントコードと文字 */
        fun commentsOf(remark: ReceiptRemarksColumn, master: CommentMaster?): List<Pair<String, String>> =
            if (master != null) listOf(master.code to UkeText.wide(remark.text.removePrefix(master.text), COMMENT)) else UkeText.wide(remark.text).chunked(COMMENT).map { FREE_COMMENT to it }
        const val UNCODED = "0000999"
        private const val FREE_COMMENT = "810000001"

        /** 摘要欄の最後に書く、全体に係る識別コード */
        const val WHOLE = "99"
        const val COMMENT = 38
        const val SYMPTOM = 1200
        val NOT_MEALS = setOf(MealFeeKind.特別食, MealFeeKind.食堂, MealFeeKind.`温度・照明・給水`)

        /** 別表 21。0 は医療保険、1～4 は第一公費から第四公費 */
        private val BEARERS: Map<List<Int>, String> = mapOf(
            listOf(0) to "1", listOf(1) to "5", listOf(2) to "6", listOf(3) to "B", listOf(4) to "C",
            listOf(0, 1) to "2", listOf(0, 2) to "3", listOf(0, 3) to "E", listOf(0, 4) to "G", listOf(1, 2) to "7", listOf(1, 3) to "H", listOf(1, 4) to "I", listOf(2, 3) to "J", listOf(2, 4) to "K", listOf(3, 4) to "L",
            listOf(0, 1, 2) to "4", listOf(0, 1, 3) to "M", listOf(0, 1, 4) to "N", listOf(0, 2, 3) to "O", listOf(0, 2, 4) to "P", listOf(0, 3, 4) to "Q", listOf(1, 2, 3) to "R", listOf(1, 2, 4) to "S", listOf(1, 3, 4) to "T", listOf(2, 3, 4) to "U",
            listOf(0, 1, 2, 3) to "V", listOf(0, 1, 2, 4) to "W", listOf(0, 1, 3, 4) to "X", listOf(0, 2, 3, 4) to "Y", listOf(1, 2, 3, 4) to "Z", listOf(0, 1, 2, 3, 4) to "9",
        )
    }
}
