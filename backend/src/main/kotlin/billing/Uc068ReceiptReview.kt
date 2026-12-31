package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.parseYearMonth
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.serialize
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.AccidentPaymentRouteMethod
import com.sunlightjetrans.kurasecon.medi.karte.Ages
import com.sunlightjetrans.kurasecon.medi.karte.HealthInsurances
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationTable
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientCeilingAmountApplicationIncomeCategory
import com.sunlightjetrans.kurasecon.medi.karte.PatientCeilingAmountApplicationTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientHealthInsuranceInsuranceSystem
import com.sunlightjetrans.kurasecon.medi.karte.PatientLimitRules
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientTrafficAccident
import com.sunlightjetrans.kurasecon.medi.karte.TrafficAccidents
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.or

data class SpecialNoteCode(val code: String, val shortName: String) {
    @GraphQLDescription("登録に使う形（例：「10 第三」）") val label get() = "$code $shortName"
}

/** 特記事項（BR-198、BR-199） */
object SpecialNotes {
    /** 記録条件仕様（医科、令和 8 年 8 月版）の別表 9 */
    val CODES: List<SpecialNoteCode> = (
        "01 公,02 長,03 長処,04 後保,07 老併,08 老健,09 施,10 第三,11 薬治,12 器治,13 先進,14 制超,16 長２,21 高半,25 出産,26 区ア,27 区イ,28 区ウ,29 区エ,30 区オ," +
            "31 多ア,32 多イ,33 多ウ,34 多エ,35 多オ,36 加治,37 申出,38 医併,39 医療,41 区カ,42 区キ,43 多カ,44 多キ"
        ).split(",").map { SpecialNoteCode(it.substringBefore(' '), it.substringAfter(' ')) }
    const val THIRD_PARTY = "10 第三"
    private val INCOME = CODES.filter { it.shortName.startsWith("区") || (it.shortName.startsWith("多")) }.map { it.label }.toSet()
    private val GENERAL_INCOME = setOf(PatientCeilingAmountApplicationIncomeCategory.`一般Ⅰ`, PatientCeilingAmountApplicationIncomeCategory.`一般Ⅱ`)

    /** 記録条件仕様で、一つのレセプトに記録できる数 */
    const val MAX = 5

    /** レセプトごとの特記事項。登録したものと、自動で付けるもの */
    fun of(receipts: List<Receipt>, groups: ClaimGroups, patients: Map<Long, Patient>): Map<Long, List<String>> {
        if (receipts.isEmpty()) return emptyMap()
        val ids = patients.keys
        val registered = ReceiptSpecialNoteTable.list {
            (ReceiptSpecialNoteTable.patientId inList ids) and (ReceiptSpecialNoteTable.startDate lessEq receipts.maxOf { it.periodEnd }) and
                (ReceiptSpecialNoteTable.endDate.isNull() or (ReceiptSpecialNoteTable.endDate greaterEq receipts.minOf { it.periodStart }))
        }.groupBy { it.patientId }
        val ceilings = PatientCeilingAmountApplicationTable.list { PatientCeilingAmountApplicationTable.patientId inList ids }.groupBy { it.patientId }
        return receipts.associate { receipt ->
            val own = registered[receipt.patientId].orEmpty().filter { Period(it.startDate, it.endDate).overlaps(Period(receipt.periodStart, receipt.periodEnd)) }.map { it.code }
            val category = PatientLimitRules.ceilingOn(ceilings[receipt.patientId].orEmpty(), receipt.periodEnd)?.incomeCategory
            val automatic = if (own.any { it in INCOME }) null else automaticOf(receipt, groups, patients.getValue(receipt.patientId), category)
            receipt.id to (own + listOfNotNull(automatic)).distinct().sorted()
        }
    }

    /** 70 歳以上の一般所得。所得区分の登録がなければ、負担割合が 2 割以下の人を一般所得とみなす */
    private fun automaticOf(receipt: Receipt, groups: ClaimGroups, patient: Patient, category: PatientCeilingAmountApplicationIncomeCategory?): String? {
        val insurance = groups.combinations.getValue(receipt.insuranceCombinationId).patientHealthInsuranceId?.let(groups.insurances::getValue) ?: return null
        val birthDate = patient.birthDate ?: return null
        if (receipt.periodEnd < Ages.dateOfTurning(birthDate, 70).withDayOfMonth(1).plusMonths(1)) return null
        val rate = HealthInsurances.burdenRateOn(insurance, birthDate, receipt.periodEnd)
        if (rate !in 1..2 || (category != null && category !in GENERAL_INCOME)) return null
        return when {
            insurance.insuranceSystem != PatientHealthInsuranceInsuranceSystem.後期高齢者 -> "29 区エ"
            rate == 2 -> "41 区カ"
            else -> "42 区キ"
        }
    }

    /** 健康保険で交通事故を診療する期間に「10 第三」を付ける。開始日の月の 1 日からにして、レセプトを分けない（BR-350、BR-352） */
    fun followRoutes(accident: PatientTrafficAccident) {
        val routes = TrafficAccidents.routesOf(listOf(accident.id))[accident.id].orEmpty()
        val old = ReceiptSpecialNoteTable.list { ReceiptSpecialNoteTable.accidentPaymentRouteId inList routes.map { it.id } }.associateBy { it.accidentPaymentRouteId }
        val wanted = routes.filter { it.method == AccidentPaymentRouteMethod.健康保険 }.associate { it.id to ReceiptSpecialNote(old[it.id]?.id ?: 0, accident.patientId, THIRD_PARTY, it.startDate.withDayOfMonth(1), it.endDate, it.id) }
        if (old.values.toSet() == wanted.values.toSet()) return
        old.filterKeys { it !in wanted }.values.forEach { ReceiptSpecialNoteTable.remove(it.id) }
        wanted.values.filter { it != old[it.accidentPaymentRouteId] }.forEach { if (it.id == 0L) ReceiptSpecialNoteTable.add(it) else ReceiptSpecialNoteTable.overwrite(it) }
        Receipts.syncPatient(accident.patientId)
    }

    fun requireManual(note: ReceiptSpecialNote) {
        if (note.accidentPaymentRouteId != null) reject("事故の支払方法から自動で付けた特記事項です。変えるときは、事故の支払方法を切り替えてください", "BR-350")
    }

    fun checked(patientId: Long, input: SpecialNoteInput, id: Long): ReceiptSpecialNote {
        PatientTable.get(patientId)
        serialize("receipt-notes:$patientId")
        val period = Period(input.startDate, input.endDate)
        val others = ReceiptSpecialNoteTable.list { ReceiptSpecialNoteTable.patientId eq patientId }.filter { it.id != id && Period(it.startDate, it.endDate).overlaps(period) }
        validate {
            check(CODES.any { it.label == input.code }) { "特記事項は「10 第三」のように、コードと略号で選んでください" }
            check(period.isOrdered) { "終了日が開始日より前です" }
            check(input.code != THIRD_PARTY || input.startDate.dayOfMonth == 1, "BR-199") { "「$THIRD_PARTY」は、当月 1 日から登録してください" }
            check(others.none { it.code == input.code }) { "同じ特記事項が、重なる期間に登録されています" }
            check(others.map { it.code }.distinct().size < MAX) { "一つのレセプトに載せる特記事項は、$MAX 個までです" }
        }
        return ReceiptSpecialNote(id, patientId, input.code, input.startDate, input.endDate)
    }
}

data class SpecialNoteInput(@GraphQLDescription("コードと略号（例：「10 第三」）") val code: String, val startDate: LocalDate, val endDate: LocalDate? = null)

data class ReceiptRemarkInput(
    @GraphQLDescription("選択式コメントのコード。省けば、自由記載") val commentCode: String? = null,
    @GraphQLDescription("コメントに記入する値") val commentValue: String? = null,
    @GraphQLDescription("自由記載の内容") val text: String? = null,
    val scope: ReceiptRemarksColumnScope,
    @GraphQLDescription("この保険のレセプトだけに載せる。空なら「すべて」（BR-201）") val insuranceCombinationId: Long? = null,
    @GraphQLDescription("開始月") val monthFrom: String,
    @GraphQLDescription("終了月。空なら、毎月載せる") val monthTo: String? = null,
)

@GraphQLDescription("症状詳記。四つの項目は、すべて必須（BR-200）")
data class SymptomDescriptionInput(
    @GraphQLDescription("主たる疾患の臨床症状") val clinicalSymptoms: String,
    @GraphQLDescription("主たる疾患の診察・検査所見") val findings: String,
    @GraphQLDescription("主な治療行為の必要性") val necessity: String,
    @GraphQLDescription("主な治療行為の経過") val progress: String,
    val scope: SymptomDescriptionScope,
    @GraphQLDescription("この保険のレセプトだけに載せる。空なら「すべて」（BR-201）") val insuranceCombinationId: Long? = null,
    val monthFrom: String, val monthTo: String? = null,
)

/** 摘要と症状詳記の登録（A1） */
object ReceiptNotes {
    /** 記録条件仕様の症状詳記区分 */
    val CATEGORIES = listOf("01 主たる疾患の臨床症状", "02 主たる疾患の診察・検査所見", "03 主な治療行為の必要性", "04 主な治療行為の経過")

    private fun Problems.checkTarget(patientId: Long, combinationId: Long?, monthFrom: String, monthTo: String?) {
        check(monthTo == null || parseYearMonth(monthTo) >= parseYearMonth(monthFrom)) { "終了月が開始月より前です" }
        parseYearMonth(monthFrom)
        check(combinationId == null || InsuranceCombinationTable.get(combinationId).patientId == patientId, "BR-201") { "ほかの患者の保険組合せです" }
    }

    fun remark(patientId: Long, input: ReceiptRemarkInput, id: Long): ReceiptRemarksColumn {
        PatientTable.get(patientId)
        val comment = input.commentCode?.let { code -> CommentMasterTable.list { CommentMasterTable.code eq code }.singleOrNull() ?: reject("コメントのコードがマスターにありません：$code") }
        val value = input.commentValue?.trim().orEmpty()
        val text = if (comment == null) input.text?.trim().orEmpty() else comment.text + value
        validate {
            check((comment == null) != input.text.isNullOrBlank()) { "選択式コメントか、自由記載のどちらか一つを入力してください" }
            check(comment?.needsValue != true || value.isNotEmpty()) { "コメント「${comment?.text}」に記入する値を入力してください" }
            check(comment?.needsValue == true || value.isEmpty()) { "このコメントには、値を記入できません" }
            checkTarget(patientId, input.insuranceCombinationId, input.monthFrom, input.monthTo)
        }
        return ReceiptRemarksColumn(id, patientId, comment?.id, input.insuranceCombinationId, text, input.scope, input.monthFrom, input.monthTo)
    }

    /** 記録と処方から作ったものは、元の内容が変わるたびに作り直される */
    fun lockManual(id: Long): ReceiptRemarksColumn = ReceiptRemarksColumnTable.lock(id).also {
        if (it.hospitalizationId != null || it.orderId != null) reject("自動で作った摘要です。他医療機関受診の記録、または処方を直してください")
    }

    /** 一緒に登録した四つ */
    fun setOf(id: Long): List<SymptomDescription> {
        val one = SymptomDescriptionTable.lock(id)
        return SymptomDescriptionTable.list { (SymptomDescriptionTable.patientId eq one.patientId) and (SymptomDescriptionTable.monthFrom eq one.monthFrom) and (SymptomDescriptionTable.scope eq one.scope) }
            .filter { it.insuranceCombinationId == one.insuranceCombinationId }.sortedBy { it.category }
    }

    fun saveDescriptions(patientId: Long, input: SymptomDescriptionInput, replaced: List<SymptomDescription>): List<SymptomDescription> {
        PatientTable.get(patientId)
        serialize("receipt-notes:$patientId")
        val texts = listOf(input.clinicalSymptoms, input.findings, input.necessity, input.progress).map { it.trim() }
        val others = SymptomDescriptionTable.list { SymptomDescriptionTable.patientId eq patientId }.filter { it.id !in replaced.map(SymptomDescription::id) && it.scope == input.scope && it.insuranceCombinationId == input.insuranceCombinationId }
        validate {
            CATEGORIES.zip(texts).filter { it.second.isEmpty() }.forEach { add("「${it.first.drop(3)}」を入力してください", "BR-200") }
            checkTarget(patientId, input.insuranceCombinationId, input.monthFrom, input.monthTo)
            check(others.none { (it.monthTo == null || it.monthTo >= input.monthFrom) && (input.monthTo == null || it.monthFrom <= input.monthTo) }) { "重なる期間に、症状詳記が登録されています。登録済みのものを直してください" }
        }
        replaced.forEach { SymptomDescriptionTable.remove(it.id) }
        return CATEGORIES.zip(texts).map { (category, text) -> SymptomDescriptionTable.add(SymptomDescription(0, patientId, input.insuranceCombinationId, category, text, input.scope, input.monthFrom, input.monthTo)) }
    }
}

@GraphQLDescription("レセプトのプレビュー")
data class ReceiptPreview(
    val purpose: UkeFilePurpose,
    @GraphQLDescription("請求に使えるか。点検用は使えない（BR-197）") val canBeClaimed: Boolean,
    val content: ReceiptContent,
    @GraphQLDescription("院外処方。点検用だけに載せる（BR-197）") val outsidePrescriptions: List<OutsidePrescription>,
    @GraphQLDescription("誤りの可能性があるもの（手順 6）") val problems: List<ReceiptProblem>,
)

class ReceiptQuery : Query {
    @GraphQLDescription("UC-068 手順 1・2・6：請求年月のレセプトの一覧と、誤りの可能性があるもの")
    fun receipts(claimMonth: String, scope: ReceiptScope? = null, payer: UkeFilePayer? = null): ReceiptList = Receipts.list(parseYearMonth(claimMonth), scope, payer)

    @GraphQLDescription("UC-068 手順 3・4：レセプトのプレビュー")
    fun receiptPreview(id: Long, purpose: UkeFilePurpose): ReceiptPreview {
        val receipt = ReceiptTable.get(id)
        val problems = ReceiptChecks.of(listOf(receipt)).getValue(id)
        val isForClaim = purpose == UkeFilePurpose.請求用
        return ReceiptPreview(
            purpose, isForClaim && problems.none { it.blocksClaim }, ReceiptContents.of(listOf(receipt)).single(), if (isForClaim) emptyList() else ReceiptContents.outsidePrescriptionsOf(receipt), problems,
        )
    }

    @GraphQLDescription("UC-068 A1：患者の症状詳記")
    fun symptomDescriptions(patientId: Long): List<SymptomDescription> {
        PatientTable.get(patientId)
        return SymptomDescriptionTable.list { SymptomDescriptionTable.patientId eq patientId }.sortedWith(compareBy({ it.monthFrom }, { it.category }))
    }

    @GraphQLDescription("UC-068 A1：患者に登録した特記事項")
    fun receiptSpecialNotes(patientId: Long): List<ReceiptSpecialNote> {
        PatientTable.get(patientId)
        return ReceiptSpecialNoteTable.list { ReceiptSpecialNoteTable.patientId eq patientId }.sortedBy { it.startDate }
    }

    @GraphQLDescription("UC-068 A1：特記事項の選択肢")
    fun specialNoteCodes(): List<SpecialNoteCode> = SpecialNotes.CODES
}

class ReceiptMutation : Mutation {
    @GraphQLDescription("UC-068 手順 1：請求年月のレセプトを、会計の最新の内容で作り直して開く。会計または病名を直した後も使う")
    fun openReceipts(claimMonth: String, scope: ReceiptScope? = null, payer: UkeFilePayer? = null): ReceiptList {
        val month = parseYearMonth(claimMonth)
        Receipts.sync(month.minusMonths(1))
        return Receipts.list(month, scope, payer)
    }

    @GraphQLDescription("UC-068 A1：摘要欄のコメントを登録する（BR-200）")
    fun registerReceiptRemark(patientId: Long, input: ReceiptRemarkInput): ReceiptRemarksColumn = ReceiptRemarksColumnTable.add(ReceiptNotes.remark(patientId, input, 0))

    @GraphQLDescription("UC-068 A1：摘要欄のコメントを直す")
    fun updateReceiptRemark(id: Long, input: ReceiptRemarkInput): ReceiptRemarksColumn = ReceiptRemarksColumnTable.save(ReceiptNotes.remark(ReceiptNotes.lockManual(id).patientId, input, id))

    @GraphQLDescription("UC-068 A1：摘要欄のコメントを削除する")
    fun removeReceiptRemark(id: Long): Boolean {
        ReceiptRemarksColumnTable.remove(ReceiptNotes.lockManual(id).id)
        return true
    }

    @GraphQLDescription("UC-068 A1：症状詳記の四つの項目を登録する（BR-200）")
    fun registerSymptomDescriptions(patientId: Long, input: SymptomDescriptionInput): List<SymptomDescription> = ReceiptNotes.saveDescriptions(patientId, input, emptyList())

    @GraphQLDescription("UC-068 A1：症状詳記を直す。id は、四つのうちのどれでもよい")
    fun updateSymptomDescriptions(id: Long, input: SymptomDescriptionInput): List<SymptomDescription> = ReceiptNotes.setOf(id).let { ReceiptNotes.saveDescriptions(it.first().patientId, input, it) }

    @GraphQLDescription("UC-068 A1：症状詳記の四つの項目をまとめて削除する。元に戻せない（BR-200）")
    fun removeSymptomDescriptions(id: Long): Boolean {
        ReceiptNotes.setOf(id).forEach { SymptomDescriptionTable.remove(it.id) }
        return true
    }

    @GraphQLDescription("UC-068 A1：特記事項を登録する。月の途中から始めると、その月のレセプトを分ける（BR-198）")
    fun registerSpecialNote(patientId: Long, input: SpecialNoteInput): ReceiptSpecialNote = ReceiptSpecialNoteTable.add(SpecialNotes.checked(patientId, input, 0)).also { Receipts.syncPatient(patientId) }

    @GraphQLDescription("UC-068 A1：特記事項を直す")
    fun updateSpecialNote(id: Long, input: SpecialNoteInput): ReceiptSpecialNote {
        val old = ReceiptSpecialNoteTable.lock(id)
        SpecialNotes.requireManual(old)
        return ReceiptSpecialNoteTable.save(SpecialNotes.checked(old.patientId, input, id)).also { Receipts.syncPatient(old.patientId) }
    }

    @GraphQLDescription("UC-068 A1：特記事項を削除する")
    fun removeSpecialNote(id: Long): Boolean {
        val old = ReceiptSpecialNoteTable.lock(id)
        SpecialNotes.requireManual(old)
        ReceiptSpecialNoteTable.remove(id)
        Receipts.syncPatient(old.patientId)
        return true
    }
}
