package com.sunlightjetrans.henrypoc.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.henrypoc.common.AppClock
import com.sunlightjetrans.henrypoc.common.atJst
import com.sunlightjetrans.henrypoc.common.parseYearMonth
import com.sunlightjetrans.henrypoc.common.validate
import java.time.LocalDate
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.neq

data class QualificationDeclarationInput(
    @GraphQLDescription("保険者の名称。分からなければ空") val insurerName: String? = null,
    @GraphQLDescription("申立書に書かれた内容、または口頭で確認した内容") val content: String,
    @GraphQLDescription("申立書を省略し、口頭で確認したか（BR-035）") val isOral: Boolean = false,
)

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
    @GraphQLDescription("請求に使う保険。不詳なら空") val insurance: PatientHealthInsurance?,
    @GraphQLDescription("摘要欄に書く内容") val remarks: String,
)

object UnverifiedClaims {
    /** 確認できていない印がなければ null */
    fun of(patientId: Long, month: YearMonth): UnverifiedClaim? {
        val declarations = UnverifiedQualifications.openOf(patientId).filter { YearMonth.from(it.declaredOn) <= month }
        val latest = declarations.maxByOrNull { it.id } ?: return null
        val insurances = HealthInsurances.of(patientId)
        val current = insurances.lastOrNull { it.validFrom <= month.atEndOfMonth() && (it.validTo == null || it.validTo >= month.atDay(1)) }
        val past = insurances.lastOrNull { it.validTo != null && it.validTo < month.atDay(1) }
        val kind = when {
            current != null -> UnverifiedClaimKind.現在の資格
            past != null -> UnverifiedClaimKind.過去の資格
            else -> UnverifiedClaimKind.資格不詳
        }
        val remarks = listOfNotNull("資格未確認（${kind.name}）", latest.insurerName?.let { "保険者：$it" }, "申立て：${latest.content}")
        return UnverifiedClaim(kind, current ?: past, remarks.joinToString("、"))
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
        PatientTable.get(patientId)
        return UnverifiedClaims.of(patientId, parseYearMonth(yearMonth))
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
    @GraphQLDescription("UC-018：被保険者資格申立書の内容を記録し、「資格未確認」の印を付ける。会計は通常の負担割合で行う")
    fun declareQualification(patientId: Long, input: QualificationDeclarationInput): QualificationDeclaration {
        PatientTable.lock(patientId)
        validate {
            check(input.content.isNotBlank()) { "申立書の内容を入力してください" }
            check(!input.isOral || Declarations.hasVisited(patientId), "BR-035") { "初めて来院した患者には、申立書の記入を求めてください" }
        }
        return QualificationDeclarationTable.add(
            QualificationDeclaration(0, patientId, AppClock.today(), input.insurerName, input.content, input.isOral, null),
        )
    }
}
