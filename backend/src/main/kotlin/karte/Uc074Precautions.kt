package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.isValidOn
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.text.Normalizer
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList

data class AllergyInput(
    val category: PatientAllergyCategory,
    @GraphQLDescription("原因の物質。候補から選ぶか、自由に書く") val name: String,
    @GraphQLDescription("施設薬剤から選んだときの医薬品コード。種類が「薬剤」のときだけ入れる") val medicineCode: String? = null,
    val startedOn: LocalDate,
    val endedOn: LocalDate? = null,
)

data class InfectionInput(
    @GraphQLDescription("感染症名。候補から選ぶか、自由に書く") val name: String,
    @GraphQLDescription("疑い") val isSuspected: Boolean = false,
    @GraphQLDescription("告知済み") val isDisclosed: Boolean = false,
    val startedOn: LocalDate,
    val endedOn: LocalDate? = null,
)

@GraphQLDescription("氏名の横に出す注意。感染症は、周りの人に見えないように、あることだけを示す（BR-223）")
data class PatientAlerts(
    @GraphQLDescription("今日有効なアレルギーの物質名") val allergyNames: List<String>,
    @GraphQLDescription("今日有効な感染症があるか。病名は patientPrecautions で見る") val hasInfection: Boolean,
)

@GraphQLDescription("アレルギーの一つの種類の状況")
data class AllergyStatus(
    val category: PatientAllergyCategory,
    @GraphQLDescription("今日有効なアレルギー") val active: List<PatientAllergy>,
    @GraphQLDescription("「なし」と表示するか（BR-220）") val isNone: Boolean,
    @GraphQLDescription("「未確認」と表示するか（BR-220）") val isUnconfirmed: Boolean,
    @GraphQLDescription("取り消されていない、最後の記録") val lastRecord: PatientAllergyConfirmation?,
    @GraphQLDescription("最後の記録をした職員の名前") val lastRecordedBy: String?,
)

data class PatientPrecautions(
    @GraphQLDescription("登録したすべてのアレルギー。終わったものも含める") val allergies: List<PatientAllergy>,
    @GraphQLDescription("登録したすべての感染症。終わったものも含める") val infections: List<PatientInfection>,
    val statuses: List<AllergyStatus>,
)

object Precautions {
    /** BR-223：今日が期間の中にあるものだけを出す */
    fun alerts(patientIds: Collection<Long>, today: LocalDate = AppClock.today()): Map<Long, PatientAlerts> {
        val ids = patientIds.toSet()
        val allergies = PatientAllergyTable.list {
            (PatientAllergyTable.patientId inList ids) and isValidOn(PatientAllergyTable.startedOn, PatientAllergyTable.endedOn, today)
        }.groupBy({ it.patientId }, { it.name })
        val infected = PatientInfectionTable.list {
            (PatientInfectionTable.patientId inList ids) and isValidOn(PatientInfectionTable.startedOn, PatientInfectionTable.endedOn, today)
        }.map { it.patientId }.toSet()
        return ids.associateWith { PatientAlerts(allergies[it].orEmpty(), it in infected) }
    }

    fun allergiesOf(patientId: Long) = PatientAllergyTable.list { PatientAllergyTable.patientId eq patientId }
    fun infectionsOf(patientId: Long) = PatientInfectionTable.list { PatientInfectionTable.patientId eq patientId }

    /** BR-220：「なし」は、最後の記録が「確認」で、有効なものがないときだけ */
    fun statuses(patientId: Long, allergies: List<PatientAllergy> = allergiesOf(patientId), today: LocalDate = AppClock.today()): List<AllergyStatus> {
        val last = PatientAllergyConfirmationTable.list {
            (PatientAllergyConfirmationTable.patientId eq patientId) and PatientAllergyConfirmationTable.cancelledAt.eq(null)
        }.groupBy { it.category }.mapValues { (_, records) -> records.maxWith(compareBy({ it.recordedAt }, { it.id })) }
        val staff = StaffTable.listByIds(last.values.map { it.recordedBy })
        return PatientAllergyCategory.entries.map { category ->
            val active = allergies.filter { it.category == category && today in Period(it.startedOn, it.endedOn) }
            val record = last[PatientAllergyConfirmationCategory.valueOf(category.name)]
            val isConfirmed = record?.kind == PatientAllergyConfirmationKind.確認
            AllergyStatus(category, active, isConfirmed && active.isEmpty(), !isConfirmed, record, record?.let { staff.getValue(it.recordedBy).name })
        }
    }

    fun view(patientId: Long): PatientPrecautions {
        val allergies = allergiesOf(patientId)
        return PatientPrecautions(allergies, infectionsOf(patientId), statuses(patientId, allergies))
    }

    fun record(patientId: Long, category: PatientAllergyCategory, kind: PatientAllergyConfirmationKind) = PatientAllergyConfirmationTable.add(
        PatientAllergyConfirmation(0, patientId, PatientAllergyConfirmationCategory.valueOf(category.name), kind, actor().staffId, AppClock.now()),
    )

    /** 空白と、全角と半角の違いだけなら、同じ物質とする */
    private fun keyOf(name: String) = Normalizer.normalize(name, Normalizer.Form.NFKC).filterNot { it.isWhitespace() }.lowercase()

    private fun Problems.checkCommon(name: String, period: Period) {
        check(name.isNotBlank()) { "名称を入力してください" }
        check(name.length <= 300) { "名称は 300 文字以内にしてください" }
        check(period.isOrdered) { "終了日が開始日より前です" }
    }

    fun check(allergy: PatientAllergy) {
        val period = Period(allergy.startedOn, allergy.endedOn)
        validate {
            checkCommon(allergy.name, period)
            check(allergy.medicineCode == null || allergy.category == PatientAllergyCategory.薬剤) { "医薬品コードは、薬剤のアレルギーにだけ入れてください" }
            check((allergy.medicineCode?.length ?: 0) <= 9) { "医薬品コードは 9 桁までです" }
        }
        val same = allergiesOf(allergy.patientId).firstOrNull {
            it.id != allergy.id && Period(it.startedOn, it.endedOn).overlaps(period) &&
                (keyOf(it.name) == keyOf(allergy.name) || (it.medicineCode != null && it.medicineCode == allergy.medicineCode))
        }
        if (same != null) reject("「${same.name}」は、${same.startedOn} から登録済みです", "BR-222")
    }

    fun check(infection: PatientInfection) {
        val period = Period(infection.startedOn, infection.endedOn)
        validate { checkCommon(infection.name, period) }
        val same = infectionsOf(infection.patientId).firstOrNull {
            it.id != infection.id && Period(it.startedOn, it.endedOn).overlaps(period) && keyOf(it.name) == keyOf(infection.name)
        }
        if (same != null) reject("「${same.name}」は、${same.startedOn} から登録済みです", "BR-222")
    }
}

class PrecautionQuery : Query {
    @GraphQLDescription("UC-074：患者のアレルギーと感染症、種類ごとの確認の状況")
    fun patientPrecautions(patientId: Long): PatientPrecautions {
        PatientTable.get(patientId)
        return Precautions.view(patientId)
    }

    @GraphQLDescription("UC-074 BR-221：確認と変更の記録。取り消したものも含め、新しい順に最大 100 件")
    fun allergyConfirmations(patientId: Long): List<PatientAllergyConfirmation> {
        PatientTable.get(patientId)
        return PatientAllergyConfirmationTable.newest(PatientAllergyConfirmationTable.recordedAt, 100) { PatientAllergyConfirmationTable.patientId eq patientId }
    }
}

class PrecautionMutation : Mutation {
    @GraphQLDescription("UC-074：アレルギーを登録する")
    fun registerPatientAllergy(patientId: Long, input: AllergyInput): PatientPrecautions {
        PatientTable.lock(patientId)
        PatientAllergyTable.add(input.toRecord(0, patientId).also(Precautions::check))
        return changed(patientId, input.category)
    }

    @GraphQLDescription("UC-074 A4：アレルギーを直す。終わったときは終了日を入れる")
    fun updatePatientAllergy(id: Long, input: AllergyInput): PatientPrecautions {
        val patientId = PatientAllergyTable.get(id).patientId
        PatientTable.lock(patientId)
        val old = PatientAllergyTable.get(id)
        PatientAllergyTable.save(input.toRecord(id, patientId).also(Precautions::check))
        return changed(patientId, old.category, input.category)
    }

    @GraphQLDescription("UC-074 A4：間違えて登録したアレルギーを削除する")
    fun deletePatientAllergy(id: Long): PatientPrecautions {
        val old = PatientAllergyTable.lock(id)
        PatientAllergyTable.remove(id)
        return changed(old.patientId, old.category)
    }

    @GraphQLDescription("UC-074：聞き取った種類の、確認日時を記録する")
    fun confirmAllergies(patientId: Long, category: PatientAllergyCategory): PatientPrecautions {
        PatientTable.lock(patientId)
        Precautions.record(patientId, category, PatientAllergyConfirmationKind.確認)
        return Precautions.view(patientId)
    }

    @GraphQLDescription("UC-074 A3：自分が記録した確認を取り消す。記録は残す（BR-221）")
    fun cancelAllergyConfirmation(id: Long): PatientPrecautions {
        val record = PatientAllergyConfirmationTable.lock(id)
        if (record.kind != PatientAllergyConfirmationKind.確認) reject("変更の記録は取り消せません", "BR-221")
        if (record.recordedBy != actor().staffId) reject("確認を取り消せるのは、記録した本人だけです", "BR-221")
        if (record.cancelledAt != null) reject("この確認は、取り消し済みです", "BR-221")
        PatientAllergyConfirmationTable.save(record.copy(cancelledAt = AppClock.now()))
        return Precautions.view(record.patientId)
    }

    @GraphQLDescription("UC-074 A1：感染症を登録する")
    fun registerPatientInfection(patientId: Long, input: InfectionInput): PatientPrecautions {
        PatientTable.lock(patientId)
        PatientInfectionTable.add(input.toRecord(0, patientId).also(Precautions::check))
        return Precautions.view(patientId)
    }

    @GraphQLDescription("UC-074 A4：感染症を直す。終わったときは終了日を入れる")
    fun updatePatientInfection(id: Long, input: InfectionInput): PatientPrecautions {
        val patientId = PatientInfectionTable.get(id).patientId
        PatientTable.lock(patientId)
        PatientInfectionTable.save(input.toRecord(id, patientId).also(Precautions::check))
        return Precautions.view(patientId)
    }

    @GraphQLDescription("UC-074 A4：間違えて登録した感染症を削除する")
    fun deletePatientInfection(id: Long): PatientPrecautions {
        val old = PatientInfectionTable.lock(id)
        PatientInfectionTable.remove(id)
        return Precautions.view(old.patientId)
    }

    /** 登録、修正、終了、削除のたびに、その種類の「変更」を記録する */
    private fun changed(patientId: Long, vararg categories: PatientAllergyCategory): PatientPrecautions {
        categories.distinct().forEach { Precautions.record(patientId, it, PatientAllergyConfirmationKind.変更) }
        return Precautions.view(patientId)
    }

    private fun AllergyInput.toRecord(id: Long, patientId: Long) =
        PatientAllergy(id, patientId, category, name.trim(), medicineCode?.ifBlank { null }, startedOn, endedOn)

    private fun InfectionInput.toRecord(id: Long, patientId: Long) = PatientInfection(id, patientId, name.trim(), isSuspected, isDisclosed, startedOn, endedOn)
}
