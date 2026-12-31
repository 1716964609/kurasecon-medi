package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.common.enqueue
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.math.BigDecimal
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList

/** 生活保護の 3 種類（BR-040）。患者の公費の所得区分に、この名前で残す */
enum class PublicAssistanceKind { 本人支払額なし, `本人支払額あり（入外合算）`, `本人支払額あり（入外別）` }

data class PatientSubsidyInput(
    val publicSubsidyId: Long,
    @GraphQLDescription("負担者番号。医療券がまだ届いていなければ、仮の番号にして患者の備考に書く（A3）") val payerNumber: String,
    val recipientNumber: String? = null,
    val incomeCategory: String? = null,
    @GraphQLDescription("自己負担の上限額。上限額管理票を使う制度と、生活保護の本人支払額で使う") val ceilingAmount: BigDecimal? = null,
    @GraphQLDescription("生活保護のときに選ぶ（A4）") val publicAssistanceKind: PublicAssistanceKind? = null,
    val validFrom: LocalDate,
    val validTo: LocalDate? = null,
)

data class SubsidyFields(
    @GraphQLDescription("選べる所得区分") val incomeCategories: List<String>,
    val needsCeilingAmount: Boolean,
    val needsPublicAssistanceKind: Boolean,
)

data class PatientSubsidyView(
    val patientSubsidy: PatientPublicSubsidy,
    val subsidy: PublicSubsidy,
    val otherInstitutionPayments: List<OtherInstitutionPayment>,
    @GraphQLDescription("保存はできたが、確認が必要なこと（A5、BR-042）") val warnings: List<String>,
)

data class SubsidyVisitInput(
    val date: LocalDate,
    @GraphQLDescription("医療費（10 割）の額") val medicalCost: BigDecimal,
    @GraphQLDescription("医療保険の負担割合（割）") val burdenRate: Int,
    val isAfterHours: Boolean = false,
    val isFirstVisit: Boolean = false,
)

data class SubsidyEstimate(
    val date: LocalDate,
    @GraphQLDescription("窓口で徴収する額") val counterAmount: BigDecimal,
    @GraphQLDescription("レセプトに書く額") val claimAmount: BigDecimal,
)

object PatientSubsidies {
    fun of(patientId: Long): List<PatientPublicSubsidy> = PatientPublicSubsidyTable.list { PatientPublicSubsidyTable.patientId eq patientId }

    fun isPublicAssistance(subsidy: PublicSubsidy) = subsidy.lawNumber == InsuranceCombinations.PUBLIC_ASSISTANCE_LAW

    /** 外来と入院で、同じ上限を使うか */
    fun isCombined(patientSubsidy: PatientPublicSubsidy): Boolean =
        patientSubsidy.incomeCategory == PublicAssistanceKind.`本人支払額あり（入外合算）`.name ||
            SubsidyRegistry.rulesOf(patientSubsidy.publicSubsidyId).any { it.scope == PublicSubsidyBurdenRuleScope.入外通算 }

    fun paymentsElsewhere(patientSubsidyId: Long): List<OtherInstitutionPayment> =
        OtherInstitutionPaymentTable.list { OtherInstitutionPaymentTable.patientPublicSubsidyId eq patientSubsidyId }

    fun view(record: PatientPublicSubsidy): PatientSubsidyView = view(PatientTable.get(record.patientId), listOf(record)).single()

    fun view(patient: Patient, records: List<PatientPublicSubsidy>): List<PatientSubsidyView> {
        val subsidies = PublicSubsidyTable.listByIds(records.map { it.publicSubsidyId })
        val payments = OtherInstitutionPaymentTable.list { OtherInstitutionPaymentTable.patientPublicSubsidyId inList records.map { it.id } }
            .groupBy { it.patientPublicSubsidyId }
        val hospital = Prefectures.find(MedicalInstitutionTable.get(patient.medicalInstitutionId).address)
        return records.map {
            val subsidy = subsidies.getValue(it.publicSubsidyId)
            PatientSubsidyView(it, subsidy, payments[it.id].orEmpty(), warnings(it, subsidy, patient, hospital))
        }
    }

    private fun warnings(record: PatientPublicSubsidy, subsidy: PublicSubsidy, patient: Patient, hospital: String?): List<String> {
        val region = subsidy.regionCode?.let { Prefectures.nameOf(it.take(2)) }
        val home = patient.address?.let(Prefectures::find)
        return listOfNotNull(
            CheckDigit.warning("負担者番号", record.payerNumber, 8),
            record.recipientNumber?.let { if (region == null) CheckDigit.warning("受給者番号", it, 7) else null },
            if (region != null && home != region) "地方の制度は、患者の住所地のルールを適用します。患者の住所が${region}か確かめてください（BR-042）" else null,
            if (region != null && hospital != null && hospital != region) "都道府県をまたぐので、償還払いになることがあります（BR-042）" else null,
        )
    }
}

/** 都道府県コード（JIS X 0401）の順 */
object Prefectures {
    private val NAMES = (
        "北海道 青森県 岩手県 宮城県 秋田県 山形県 福島県 茨城県 栃木県 群馬県 埼玉県 千葉県 東京都 神奈川県 新潟県 富山県 石川県 福井県 山梨県 長野県 " +
            "岐阜県 静岡県 愛知県 三重県 滋賀県 京都府 大阪府 兵庫県 奈良県 和歌山県 鳥取県 島根県 岡山県 広島県 山口県 徳島県 香川県 愛媛県 高知県 福岡県 " +
            "佐賀県 長崎県 熊本県 大分県 宮崎県 鹿児島県 沖縄県"
        ).split(" ")

    fun nameOf(code: String): String? = code.toIntOrNull()?.let { NAMES.getOrNull(it - 1) }
    fun find(address: String): String? = NAMES.firstOrNull { address.trim().startsWith(it) }
}

class PatientSubsidyQuery : Query {
    @GraphQLDescription("UC-020：制度を選んだときに入力する欄")
    fun subsidyFields(publicSubsidyId: Long): SubsidyFields {
        val subsidy = PublicSubsidyTable.get(publicSubsidyId)
        return SubsidyFields(
            SubsidyRegistry.rulesOf(subsidy.id).mapNotNull { it.incomeCategory }.distinct(), subsidy.isCeilingManaged,
            PatientSubsidies.isPublicAssistance(subsidy),
        )
    }

    @GraphQLDescription("UC-020：患者の公費")
    fun patientSubsidies(patientId: Long): List<PatientSubsidyView> {
        val patient = PatientTable.get(patientId)
        return PatientSubsidies.view(patient, PatientSubsidies.of(patientId))
    }

    @GraphQLDescription("UC-020：この公費を使ったときの外来の自己負担額を試算する。受診の順に渡す。他院で支払った額も、当月の上限に算入する")
    fun estimateSubsidyBurden(patientSubsidyId: Long, visits: List<SubsidyVisitInput>): List<SubsidyEstimate> {
        val record = PatientPublicSubsidyTable.get(patientSubsidyId)
        val amounts = SubsidyBurden.of(record, isInpatient = false).calculate(
            visits.map { SubsidyVisit(it.date, it.medicalCost, it.medicalCost * BigDecimal(it.burdenRate).movePointLeft(1), it.isAfterHours, it.isFirstVisit) },
            PatientSubsidies.paymentsElsewhere(record.id).map { it.paidOn to it.amount },
        )
        return visits.zip(amounts) { visit, amount -> SubsidyEstimate(visit.date, amount.counter, amount.claim) }
    }
}

class PatientSubsidyMutation : Mutation {
    @GraphQLDescription("UC-020：患者の公費を登録し、保険との組合せを適用の順に作る")
    fun registerPatientSubsidy(patientId: Long, input: PatientSubsidyInput): PatientSubsidyView {
        PatientTable.lock(patientId)
        val record = PatientPublicSubsidyTable.add(checked(input, patientId, 0))
        InsuranceCombinations.sync(patientId)
        enqueue(Topic.患者の負担の変更, patientId)
        enqueue(Topic.患者の保険の変更, patientId)
        return PatientSubsidies.view(record)
    }

    @GraphQLDescription("UC-020：患者の公費を直す。届いた医療券の番号を補うときも使う（A3）")
    fun updatePatientSubsidy(id: Long, input: PatientSubsidyInput): PatientSubsidyView {
        val old = PatientPublicSubsidyTable.lock(id)
        if (old.publicSubsidyId != input.publicSubsidyId) reject("制度は変えられません。期間を終えて、別の公費として登録してください")
        val record = PatientPublicSubsidyTable.save(checked(input, old.patientId, id))
        InsuranceCombinations.sync(old.patientId)
        enqueue(Topic.患者の負担の変更, old.patientId)
        enqueue(Topic.患者の保険の変更, old.patientId)
        return PatientSubsidies.view(record)
    }

    @GraphQLDescription("UC-020 A2：ほかの医療機関で支払った自己負担額を記録し、当月の上限に算入する")
    fun recordOtherInstitutionPayment(patientSubsidyId: Long, paidOn: LocalDate, amount: BigDecimal): OtherInstitutionPayment {
        val record = PatientPublicSubsidyTable.lock(patientSubsidyId)
        validate {
            check(amount > BigDecimal.ZERO) { "支払済み額は 0 円より大きくしてください" }
            check(paidOn in record.period) { "日付が、公費の期間の外です" }
        }
        enqueue(Topic.患者の負担の変更, record.patientId)
        return OtherInstitutionPaymentTable.add(OtherInstitutionPayment(0, record.id, paidOn, amount))
    }

    @GraphQLDescription("UC-020 A2：間違えて入力した、ほかの医療機関での支払いを消す")
    fun removeOtherInstitutionPayment(id: Long): Boolean {
        val payment = OtherInstitutionPaymentTable.lock(id)
        OtherInstitutionPaymentTable.remove(id)
        enqueue(Topic.患者の負担の変更, PatientPublicSubsidyTable.get(payment.patientPublicSubsidyId).patientId)
        return true
    }

    private fun checked(input: PatientSubsidyInput, patientId: Long, id: Long): PatientPublicSubsidy {
        val subsidy = PublicSubsidyTable.get(input.publicSubsidyId)
        val period = Period(input.validFrom, input.validTo)
        val isAssistance = PatientSubsidies.isPublicAssistance(subsidy)
        val categories = SubsidyRegistry.rulesOf(subsidy.id)
        val income = if (isAssistance) input.publicAssistanceKind?.name else input.incomeCategory
        validate {
            check(input.payerNumber.isNotBlank()) { "負担者番号を入力してください。届いていなければ仮の番号にしてください" }
            check(period.isOrdered) { "終了日が開始日より前です" }
            check(input.validFrom in Period(subsidy.validFrom, subsidy.validTo)) { "この制度は、${input.validFrom} には使えません" }
            check(PatientSubsidies.of(patientId).none { it.id != id && it.publicSubsidyId == subsidy.id && it.period.overlaps(period) }) { "同じ制度の公費と期間が重なります" }
            check(!isAssistance || input.publicAssistanceKind != null, "BR-040") { "生活保護では、本人支払額の有無と、外来・入院を合算するかを選んでください" }
            check(isAssistance || input.publicAssistanceKind == null, "BR-040") { "本人支払額の区分は、生活保護だけに使えます" }
            val needsAmount = isAssistance && input.publicAssistanceKind != null && input.publicAssistanceKind != PublicAssistanceKind.本人支払額なし
            check(!needsAmount || input.ceilingAmount != null, "BR-040") { "本人支払額を入力してください" }
            check(input.publicAssistanceKind != PublicAssistanceKind.本人支払額なし || input.ceilingAmount == null, "BR-040") { "本人支払額がないときは、金額を入力しないでください" }
            check(input.ceilingAmount == null || isAssistance || subsidy.isCeilingManaged) { "上限額は、上限額管理票を使う制度だけに登録してください" }
            check(isAssistance || income == null || categories.any { it.incomeCategory == income }) { "この制度にない所得区分です" }
            check(isAssistance || income != null || categories.any { it.incomeCategory == null }) { "所得区分を選んでください" }
        }
        return PatientPublicSubsidy(id, patientId, subsidy.id, input.payerNumber, input.recipientNumber, income, input.ceilingAmount, input.validFrom, input.validTo)
    }
}
