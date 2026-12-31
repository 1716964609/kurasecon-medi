package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.parseYearMonth
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.time.LocalDate
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.neq

data class QualificationDeclarationInput(
    @GraphQLDescription("保険者の名称。分からなければ空") val insurerName: String? = null,
    @GraphQLDescription("申立書に書かれた内容、または口頭で確認した内容") val content: String,
    @GraphQLDescription("申立書を省略し、口頭で確認したか（BR-035）") val isOral: Boolean = false,
    @GraphQLDescription("保険の種類") val insuranceKind: QualificationDeclarationInsuranceKind? = null,
    @GraphQLDescription("事業所名") val employerName: String? = null,
    @GraphQLDescription("住所。複数あるときは 1 行に一つ書く") val address: String? = null,
    @GraphQLDescription("連絡先") val phone: String? = null,
    @GraphQLDescription("患者に連絡した日") val contactedOn: LocalDate? = null,
) {
    internal fun applyTo(declaration: QualificationDeclaration): QualificationDeclaration {
        fun String?.orNull() = this?.trim()?.ifEmpty { null }
        return declaration.copy(
            insurerName = insurerName.orNull(), content = content, isOral = isOral, insuranceKind = insuranceKind, employerName = employerName.orNull(), address = address.orNull(), phone = phone.orNull(),
            contactedOn = contactedOn,
        )
    }
}

data class MissingQualification(
    @GraphQLDescription("過去に登録した保険") val registeredInsurances: List<PatientHealthInsurance>,
    @GraphQLDescription("患者に確認する項目") val itemsToConfirm: List<String>,
    @GraphQLDescription("申立書を省略し、口頭の確認だけでよいか（BR-035）") val canConfirmOrally: Boolean,
    @GraphQLDescription("資格を確認できていない申立て。空でなければ「資格未確認」の印を付ける") val openDeclarations: List<QualificationDeclaration>,
)

/** 資格が分からないまま月末になったときの、請求の書き方。この順に当てはめる（FR-022） */
enum class UnverifiedClaimKind { 現在の資格, 過去の資格, 資格不詳 }

data class UnverifiedClaim(
    val kind: UnverifiedClaimKind,
    @GraphQLDescription("請求に使う保険。不詳で、まだ登録していなければ空") val insurance: PatientHealthInsurance?,
    @GraphQLDescription("請求に書く保険者番号") val insurerNumber: String,
    @GraphQLDescription("請求に書く記号。不詳なら空") val symbol: String?,
    @GraphQLDescription("請求に書く番号") val number: String,
    @GraphQLDescription("摘要欄に書く内容。1 行ずつ、この順に書く") val remarks: List<String>,
    @GraphQLDescription("摘要欄に必要なのに、申立書に入力されていない項目（A1 手順 2）") val missingItems: List<String>,
)

data class UnverifiedInsuranceInput(
    @GraphQLDescription("保険制度。不詳のときに、レセプトの種類と提出先を決めるために選ぶ。過去の資格なら省く") val insuranceSystem: PatientHealthInsuranceInsuranceSystem? = null,
    @GraphQLDescription("本人か家族か。不詳のときに選ぶ") val relationship: PatientHealthInsuranceRelationship? = null,
    @GraphQLDescription("負担割合。不詳のときに選ぶ。過去の資格なら省くと、過去と同じにする") val burdenRate: Int? = null,
    @GraphQLDescription("過去の資格で請求して返戻になったか。不詳の書き方に変える（BR-255）") val isReturned: Boolean = false,
)

/** 資格を確認できないまま請求するときの書き方（BR-255）。文言と順番は docs/score-references.md の第 8 節 */
object UnverifiedClaims {
    private const val UNKNOWN_INSURER = "77777777"
    private const val UNKNOWN_NUMBER = "777777777"
    private const val UNKNOWN_ELDERLY_NUMBER = "77777777"
    private const val PAST = "旧資格情報"
    private const val UNKNOWN = "不詳"

    /** 不詳の書き方で登録した保険か */
    fun isUnknown(insurance: PatientHealthInsurance) = insurance.insurerNumber == UNKNOWN_INSURER

    private fun unknownNumber(isElderly: Boolean) = if (isElderly) UNKNOWN_ELDERLY_NUMBER else UNKNOWN_NUMBER

    internal fun latestOf(patientId: Long, month: YearMonth): QualificationDeclaration? =
        UnverifiedQualifications.openOf(patientId).filter { YearMonth.from(it.declaredOn) <= month }.maxByOrNull { it.id }

    /** 確認できていない印がなければ null */
    fun of(patient: Patient, month: YearMonth): UnverifiedClaim? {
        val declaration = latestOf(patient.id, month) ?: return null
        val (provisional, insurances) = HealthInsurances.of(patient.id).partition { it.id == declaration.claimInsuranceId }
        val claimed = provisional.singleOrNull()
        val current = insurances.lastOrNull { it.validFrom <= month.atEndOfMonth() && (it.validTo == null || it.validTo >= month.atDay(1)) }
        val past = insurances.lastOrNull { it.validTo != null && it.validTo < month.atDay(1) }
        val kind = when {
            current != null -> UnverifiedClaimKind.現在の資格
            claimed != null && isUnknown(claimed) -> UnverifiedClaimKind.資格不詳
            past != null -> UnverifiedClaimKind.過去の資格
            else -> UnverifiedClaimKind.資格不詳
        }
        val insurance = current ?: claimed ?: past
        return UnverifiedClaim(
            kind, insurance, insurance?.insurerNumber ?: UNKNOWN_INSURER, insurance?.symbol, insurance?.number ?: unknownNumber(declaration.insuranceKind == QualificationDeclarationInsuranceKind.後期),
            remarksOf(kind, patient, declaration), if (kind == UnverifiedClaimKind.資格不詳) missingOf(patient, declaration) else emptyList(),
        )
    }

    private fun remarksOf(kind: UnverifiedClaimKind, patient: Patient, declaration: QualificationDeclaration): List<String> = when (kind) {
        UnverifiedClaimKind.現在の資格 -> emptyList()
        UnverifiedClaimKind.過去の資格 -> listOf(PAST)
        UnverifiedClaimKind.資格不詳 -> listOf(UNKNOWN) + entriesOf(patient, declaration).flatMap { (_, value) -> value?.lines().orEmpty() }.map { it.trim() }.filter { it.isNotEmpty() }
    }

    /** 「不詳」の下に書く項目と、その値。この順に書く */
    private fun entriesOf(patient: Patient, declaration: QualificationDeclaration): List<Pair<String, String?>> = listOf(
        "患者のカナ氏名" to PatientRules.toKatakana(patient.kana).ifBlank { null }, "保険の種類" to declaration.insuranceKind?.name, "保険者の名称" to declaration.insurerName, "事業所名" to declaration.employerName,
        "住所" to declaration.address, "連絡先" to declaration.phone, "患者に連絡した日" to declaration.contactedOn?.let { "${it.year}年${it.monthValue}月${it.dayOfMonth}日" },
    )

    /** 事業所名は、勤め先の保険のときだけ求める */
    private fun missingOf(patient: Patient, declaration: QualificationDeclaration): List<String> =
        entriesOf(patient, declaration).filter { (item, value) -> value == null && (item != "事業所名" || declaration.insuranceKind == QualificationDeclarationInsuranceKind.社保) }.map { it.first }

    /**
     * 仮の保険で請求するレセプトの、摘要欄の内容。保険の番号ごとに返す。
     * 正しい保険に直ったものは含めない。「7」のままなら、資格を確認した後も書く
     */
    fun remarksByInsurance(insurances: Collection<PatientHealthInsurance>, patients: Map<Long, Patient>): Map<Long, List<String>> {
        val byId = insurances.associateBy { it.id }
        return QualificationDeclarationTable.list { QualificationDeclarationTable.claimInsuranceId inList byId.keys }.sortedBy { it.id }.mapNotNull { declaration ->
            val insurance = byId.getValue(declaration.claimInsuranceId!!)
            val kind = when {
                isUnknown(insurance) -> UnverifiedClaimKind.資格不詳
                declaration.resolvedAt == null -> UnverifiedClaimKind.過去の資格
                else -> return@mapNotNull null
            }
            insurance.id to remarksOf(kind, patients.getValue(insurance.patientId), declaration)
        }.toMap()
    }

    /** 過去の資格または不詳の番号で、会計と請求に使う仮の保険を登録する */
    fun registerInsurance(patient: Patient, month: YearMonth, input: UnverifiedInsuranceInput): PatientHealthInsurance {
        val declaration = latestOf(patient.id, month) ?: reject("資格を確認できていない申立てがありません")
        val claim = of(patient, month)!!
        if (claim.kind == UnverifiedClaimKind.現在の資格) reject("現在の資格が登録されています。その番号で請求してください", "BR-255")
        val registered = claim.insurance?.takeIf { it.id == declaration.claimInsuranceId }
        val isPast = claim.kind == UnverifiedClaimKind.過去の資格 && !input.isReturned
        if (registered != null && isPast) reject("請求に使う保険は、すでに登録しています")
        val from = registered?.validFrom ?: declaration.declaredOn
        // 後の期間の保険が登録されていれば、その前の日までにする
        val to = registered?.validTo ?: HealthInsurances.of(patient.id).filter { it.validFrom > from }.minOfOrNull { it.validFrom }?.minusDays(1)
        val new = if (isPast) claim.insurance!!.let { it.copy(id = 0, burdenRate = input.burdenRate ?: it.burdenRate, validFrom = from, validTo = to) }
        else {
            val system = input.insuranceSystem ?: registered?.insuranceSystem ?: reject("保険制度を選んでください", "BR-255")
            val relationship = input.relationship ?: registered?.relationship ?: reject("本人か家族かを選んでください", "BR-255")
            val rate = input.burdenRate ?: registered?.burdenRate ?: reject("負担割合を選んでください", "BR-255")
            if (!HealthInsurances.isClaimable(system) || system == PatientHealthInsuranceInsuranceSystem.公害) reject("保険制度「$system」では請求できません", "BR-255")
            val number = unknownNumber(system == PatientHealthInsuranceInsuranceSystem.後期高齢者)
            PatientHealthInsurance(registered?.id ?: 0, patient.id, system, UNKNOWN_INSURER, null, number, relationship, rate, from, to)
        }
        HealthInsurances.check(new)
        val saved = if (new.id == 0L) PatientHealthInsuranceTable.add(new) else PatientHealthInsuranceTable.save(new)
        QualificationDeclarationTable.save(declaration.copy(claimInsuranceId = saved.id))
        InsuranceChanges.changed(patient.id)
        return saved
    }
}

class QualificationDeclarationQuery : Query {
    @GraphQLDescription("UC-018：資格情報がないときに、過去の保険と、確認する項目を見る")
    fun missingQualification(patientId: Long): MissingQualification {
        val patient = PatientTable.get(patientId)
        return MissingQualification(
            HealthInsurances.of(patientId),
            listOf("保険者の名称", "記号・番号", "本人か家族か", "負担割合", "資格に変更がないか") + if (patient.birthDate == null) listOf("生年月日") else emptyList(),
            Declarations.hasVisited(patientId), UnverifiedQualifications.openOf(patientId),
        )
    }

    @GraphQLDescription("UC-018 A1：月末になっても資格が分からないときの、請求の書き方。印がなければ空")
    fun unverifiedClaim(patientId: Long, yearMonth: String): UnverifiedClaim? {
        return UnverifiedClaims.of(PatientTable.get(patientId), parseYearMonth(yearMonth))
    }
}

private object Declarations {
    /** 今日より前に来院したことがあるか */
    fun hasVisited(patientId: Long): Boolean =
        SessionTable.exists {
            (SessionTable.patientId eq patientId) and (SessionTable.status neq SessionStatus.受付) and (SessionTable.scheduledAt less AppClock.today().atJst())
        } || HospitalizationTable.exists { (HospitalizationTable.patientId eq patientId) and (HospitalizationTable.status eq HospitalizationStatus.退院済) }
}

class QualificationDeclarationMutation : Mutation {
    private fun check(patientId: Long, input: QualificationDeclarationInput) = validate {
        check(input.content.isNotBlank()) { "申立書の内容を入力してください" }
        check(!input.isOral || Declarations.hasVisited(patientId), "BR-035") { "初めて来院した患者には、申立書の記入を求めてください" }
    }

    @GraphQLDescription("UC-018：被保険者資格申立書の内容を記録し、「資格未確認」の印を付ける。会計は通常の負担割合で行う")
    fun declareQualification(patientId: Long, input: QualificationDeclarationInput): QualificationDeclaration {
        PatientTable.lock(patientId)
        check(patientId, input)
        return QualificationDeclarationTable.add(input.applyTo(QualificationDeclaration(0, patientId, AppClock.today(), null, input.content, input.isOral, null)))
    }

    @GraphQLDescription("UC-018 A1：請求に必要な項目を、後から申立書の記録に足す")
    fun updateQualificationDeclaration(id: Long, input: QualificationDeclarationInput): QualificationDeclaration {
        val declaration = QualificationDeclarationTable.lock(id)
        if (declaration.resolvedAt != null) reject("資格を確認した後の申立書は、変えられません")
        check(declaration.patientId, input)
        return QualificationDeclarationTable.save(input.applyTo(declaration))
    }

    @GraphQLDescription("UC-018 A1 BR-255：過去の資格または不詳の番号で、請求に使う仮の保険を登録する。資格を確認できたら、UC-017 で正しい保険に直す")
    fun registerUnverifiedInsurance(patientId: Long, yearMonth: String, input: UnverifiedInsuranceInput): PatientHealthInsurance =
        UnverifiedClaims.registerInsurance(PatientTable.lock(patientId), parseYearMonth(yearMonth), input)
}
