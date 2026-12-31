package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.contains
import com.sunlightjetrans.kurasecon.medi.common.enqueue
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import tools.jackson.module.kotlin.jacksonObjectMapper
import tools.jackson.module.kotlin.readValue

data class DiseaseModifierInput(val code: String, val name: String, val position: PatientDiseaseModifierPosition)

data class DiseaseInput(
    @GraphQLDescription("傷病名コード") val diseaseCode: String,
    @GraphQLDescription("修飾語。付ける順に渡す") val modifiers: List<DiseaseModifierInput> = emptyList(),
    val startDate: LocalDate,
    @GraphQLDescription("主病かどうか。特定疾患療養管理料などの判断に使う（BR-063）") val isMain: Boolean = false,
    val isSuspected: Boolean = false,
    val scope: PatientDiseaseScope,
    @GraphQLDescription("管理料の対象") val managementFee: String? = null,
    @GraphQLDescription("転帰（A1）") val outcome: PatientDiseaseOutcome? = null,
    @GraphQLDescription("転帰日") val endDate: LocalDate? = null,
    val showsOnReceipt: Boolean = true,
    @GraphQLDescription("この保険のレセプトだけに載せる。空なら「すべて」（BR-064）") val insuranceCombinationId: Long? = null,
    val dpcRole: PatientDiseaseDpcRole? = null,
    val isForStatistics: Boolean? = null,
    val isWorkRelated: PatientDiseaseIsWorkRelated? = null,
    @GraphQLDescription("原因となった事故。その事故を含むすべての保険組合せの文書に載り、支払方法を切り替えても作り直さない（BR-367）") val trafficAccidentId: Long? = null,
)

data class ComposedDisease(@GraphQLDescription("修飾語を付けた名称") val displayName: String, val icd10Code: String?)

data class DiseaseView(val disease: PatientDisease, val modifiers: List<PatientDiseaseModifier>, val master: DiseaseMaster)

object Diseases {
    private val json = jacksonObjectMapper()

    /** 職員の変更を破棄したときに戻す内容 */
    private data class Snapshot(val disease: PatientDisease, val modifiers: List<PatientDiseaseModifier>)

    fun masterOf(code: String): DiseaseMaster =
        DiseaseMasterTable.list { DiseaseMasterTable.code eq code }.singleOrNull() ?: reject("傷病名コードがマスターにありません：$code")

    fun modifiersOf(diseaseId: Long): List<PatientDiseaseModifier> =
        PatientDiseaseModifierTable.list { PatientDiseaseModifierTable.patientDiseaseId eq diseaseId }.sortedBy { it.sortOrder }

    fun of(patientId: Long): List<PatientDisease> =
        PatientDiseaseTable.list { PatientDiseaseTable.patientId eq patientId }.sortedWith(compareBy({ !it.isMain }, { it.startDate }, { it.id }))

    val PatientDisease.period get() = Period(startDate, endDate)

    fun view(disease: PatientDisease): DiseaseView = view(listOf(disease)).single()

    fun view(diseases: List<PatientDisease>): List<DiseaseView> {
        val modifiers = PatientDiseaseModifierTable.list { PatientDiseaseModifierTable.patientDiseaseId inList diseases.map { it.id } }
            .sortedBy { it.sortOrder }.groupBy { it.patientDiseaseId }
        val masters = DiseaseMasterTable.listByIds(diseases.map { it.diseaseMasterId })
        return diseases.map { DiseaseView(it, modifiers[it.id].orEmpty(), masters.getValue(it.diseaseMasterId)) }
    }

    fun displayName(master: DiseaseMaster, modifiers: List<DiseaseModifierInput>, isSuspected: Boolean): String = displayName(master.name, modifiers, isSuspected)

    fun displayName(name: String, modifiers: List<DiseaseModifierInput>, isSuspected: Boolean): String {
        val (before, after) = modifiers.partition { it.position == PatientDiseaseModifierPosition.接頭語 }
        return before.joinToString("") { it.name } + name + after.joinToString("") { it.name } + if (isSuspected) "の疑い" else ""
    }

    private fun checked(patientId: Long, input: DiseaseInput, id: Long): PatientDisease {
        val master = masterOf(input.diseaseCode)
        validate {
            check(input.modifiers.all { it.code.isNotBlank() && it.name.isNotBlank() }) { "修飾語のコードと名称を入力してください" }
            check((input.outcome == null) == (input.endDate == null)) { "転帰と転帰日は、両方を入力してください" }
            check(input.endDate == null || input.endDate >= input.startDate) { "転帰日が、開始日より前です" }
            check(input.insuranceCombinationId == null || InsuranceCombinationTable.get(input.insuranceCombinationId).patientId == patientId, "BR-064") { "ほかの患者の保険組合せです" }
            check(input.trafficAccidentId == null || PatientTrafficAccidentTable.get(input.trafficAccidentId).patientId == patientId, "BR-367") { "ほかの患者の事故です" }
        }
        return PatientDisease(
            id, patientId, master.id, displayName(master, input.modifiers, input.isSuspected), input.isMain, input.isSuspected, input.scope, input.dpcRole,
            input.managementFee, input.startDate, input.endDate, input.outcome, input.showsOnReceipt, input.isForStatistics, input.isWorkRelated,
            input.insuranceCombinationId, if (actor().isDoctor) PatientDiseaseStatus.承認済 else PatientDiseaseStatus.未承認, input.trafficAccidentId,
        )
    }

    fun register(patientId: Long, input: DiseaseInput, doctorId: Long?): PatientDisease {
        PatientTable.get(patientId)
        val saved = PatientDiseaseTable.add(checked(patientId, input, 0))
        replaceModifiers(saved.id, input.modifiers)
        confirm(saved, doctorId, null)
        return saved
    }

    fun update(id: Long, input: DiseaseInput, doctorId: Long?): PatientDisease {
        val old = PatientDiseaseTable.lock(id)
        val before = snapshot(old)
        val saved = PatientDiseaseTable.save(
            checked(old.patientId, input, id).let {
                // 転帰を自分で直したら、事故の治療の終わりとは切り離す
                it.copy(isEndedWithAccident = old.isEndedWithAccident && it.outcome == old.outcome && it.endDate == old.endDate && it.patientTrafficAccidentId == old.patientTrafficAccidentId)
            },
        )
        replaceModifiers(id, input.modifiers)
        confirm(saved, doctorId, before)
        return saved
    }

    /** 病名の内容はそのままで、一部だけを変える */
    fun change(id: Long, doctorId: Long?, change: (PatientDisease) -> PatientDisease): PatientDisease {
        val old = PatientDiseaseTable.lock(id)
        val before = snapshot(old)
        val saved = PatientDiseaseTable.save(change(old).copy(status = if (actor().isDoctor) PatientDiseaseStatus.承認済 else PatientDiseaseStatus.未承認))
        confirm(saved, doctorId, before)
        return saved
    }

    /** 同じ病名を、別の 1 件として複製する */
    fun duplicate(source: PatientDisease, doctorId: Long?, change: (PatientDisease) -> PatientDisease): PatientDisease {
        val saved = PatientDiseaseTable.add(change(source).copy(id = 0, status = if (actor().isDoctor) PatientDiseaseStatus.承認済 else PatientDiseaseStatus.未承認))
        PatientDiseaseModifierTable.addAll(modifiersOf(source.id).map { it.copy(id = 0, patientDiseaseId = saved.id) })
        confirm(saved, doctorId, null)
        return saved
    }

    /** 破棄して病名がなくなったら false */
    fun decide(id: Long, isApproved: Boolean, previous: String?): Boolean {
        val disease = PatientDiseaseTable.lock(id)
        enqueue(Topic.傷病名の変更, disease.patientId)
        if (isApproved) {
            PatientDiseaseTable.save(disease.copy(status = PatientDiseaseStatus.承認済))
            return true
        }
        PatientDiseaseModifierTable.list { PatientDiseaseModifierTable.patientDiseaseId eq id }.forEach { PatientDiseaseModifierTable.remove(it.id) }
        if (previous == null) {
            ConfirmationRequestTable.list { ConfirmationRequestTable.patientDiseaseId eq id }.forEach { ConfirmationRequestTable.save(it.copy(patientDiseaseId = null)) }
            PatientDiseaseTable.remove(id)
            return false
        }
        val snapshot = json.readValue<Snapshot>(previous)
        PatientDiseaseTable.save(snapshot.disease.copy(status = PatientDiseaseStatus.承認済))
        PatientDiseaseModifierTable.addAll(snapshot.modifiers)
        return true
    }

    private fun snapshot(disease: PatientDisease) = json.writeValueAsString(Snapshot(disease, modifiersOf(disease.id)))

    private fun confirm(disease: PatientDisease, doctorId: Long?, previous: String?) {
        enqueue(Topic.傷病名の変更, disease.patientId)
        if (actor().isDoctor) {
            Confirmations.openOfDisease(disease.id)?.let { Confirmations.close(it, ConfirmationRequestStatus.承認済) }
            return
        }
        val doctor = StaffTable.get(doctorId ?: reject("職員が入力するときは、確認を頼む担当医を選んでください"))
        if (doctor.role != StaffRole.医師) reject("担当医には医師を選んでください")
        Confirmations.requestForDisease(disease, doctor.id, previous)
    }

    private fun replaceModifiers(diseaseId: Long, modifiers: List<DiseaseModifierInput>) {
        modifiersOf(diseaseId).forEach { PatientDiseaseModifierTable.remove(it.id) }
        PatientDiseaseModifierTable.addAll(modifiers.mapIndexed { i, m -> PatientDiseaseModifier(0, diseaseId, m.code, m.name, m.position, i + 1) })
    }
}

class DiseaseQuery : Query {
    @GraphQLDescription("UC-029：病名を、名称の一部またはコードで検索する")
    fun searchDiseases(keyword: String): List<DiseaseMaster> {
        val word = keyword.trim()
        if (word.isEmpty()) reject("検索する言葉を入力してください")
        return (DiseaseMasterTable.list { DiseaseMasterTable.code eq word } + DiseaseMasterTable.list(100) { DiseaseMasterTable.name contains word })
            .distinct().sortedBy { it.name.length }
    }

    @GraphQLDescription("UC-029：修飾語を組み合わせた病名と、ICD-10 を示す。まだ保存しない")
    fun composeDisease(diseaseCode: String, modifiers: List<DiseaseModifierInput> = emptyList(), isSuspected: Boolean = false): ComposedDisease {
        val master = Diseases.masterOf(diseaseCode)
        return ComposedDisease(Diseases.displayName(master, modifiers, isSuspected), master.icd10Code)
    }

    @GraphQLDescription("UC-029：患者の傷病名。主病を先に並べる")
    fun patientDiseases(patientId: Long): List<DiseaseView> {
        PatientTable.get(patientId)
        return Diseases.view(Diseases.of(patientId))
    }
}

class DiseaseMutation : Mutation {
    @GraphQLDescription("UC-029：傷病名を登録する。職員が入力したものは「未承認」になり、担当医が確認する（A3）")
    fun registerPatientDisease(patientId: Long, input: DiseaseInput, doctorId: Long? = null): DiseaseView = Diseases.view(Diseases.register(patientId, input, doctorId))

    @GraphQLDescription("UC-029：傷病名を直す。治癒または中止したときは、転帰と日付を入れる（A1）")
    fun updatePatientDisease(id: Long, input: DiseaseInput, doctorId: Long? = null): DiseaseView = Diseases.view(Diseases.update(id, input, doctorId))

    @GraphQLDescription("UC-029 A2：複数の傷病名の転帰を、まとめて更新する")
    fun updateDiseaseOutcomes(ids: List<Long>, outcome: PatientDiseaseOutcome, endDate: LocalDate, doctorId: Long? = null): List<DiseaseView> {
        if (ids.isEmpty()) reject("病名を選んでください")
        return Diseases.view(
            ids.distinct().map { id ->
                Diseases.change(id, doctorId) {
                    if (endDate < it.startDate) reject("「${it.displayName}」の転帰日が、開始日より前です")
                    it.copy(outcome = outcome, endDate = endDate)
                }
            },
        )
    }

    @GraphQLDescription("UC-029 BR-065：保険の種類が変わったとき、変更日以降の病名を別に作り、新しい保険を指定する。元の病名には、元の保険を指定する")
    fun splitDiseaseByInsurance(id: Long, changedOn: LocalDate, oldCombinationId: Long, newCombinationId: Long, doctorId: Long? = null): List<DiseaseView> {
        val source = PatientDiseaseTable.lock(id)
        val old = InsuranceCombinations.requireUsable(oldCombinationId, source.patientId, changedOn.minusDays(1))
        val new = InsuranceCombinations.requireUsable(newCombinationId, source.patientId, changedOn)
        if (source.patientTrafficAccidentId != null) reject("事故による病名は、支払方法を切り替えても分けずに使えます", "BR-367")
        validate {
            check(
                old.patientHealthInsuranceId != new.patientHealthInsuranceId || old.patientAccidentInsuranceId != new.patientAccidentInsuranceId, "BR-065",
            ) { "公費だけが変わったときは、病名を分けず、保険に「すべて」を選んでください" }
            check(changedOn > source.startDate && (source.endDate == null || source.endDate >= changedOn), "BR-065") { "変更日が、病名の期間の中にありません" }
        }
        val added = Diseases.duplicate(source, doctorId) { it.copy(startDate = changedOn, insuranceCombinationId = new.id) }
        val kept = Diseases.change(id, doctorId) { it.copy(insuranceCombinationId = old.id) }
        return Diseases.view(listOf(kept, added))
    }
}
