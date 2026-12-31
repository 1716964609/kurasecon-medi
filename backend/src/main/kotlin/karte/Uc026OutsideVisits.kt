package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.contains
import com.sunlightjetrans.kurasecon.medi.common.enqueue
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq

data class OutsideClaimInput(
    @GraphQLDescription("入院料に包括された内容を、相手が算定したか") val includesBundledServices: Boolean = false,
    @GraphQLDescription("PET などの高額な検査をしたか") val includesExpensiveScan: Boolean = false,
    @GraphQLDescription("相手が自分では請求せず、合議で精算するか（A2）") val isSettledByAgreement: Boolean = false,
)

data class OutsideVisitInput(
    val visitedOn: LocalDate,
    val institutionName: String,
    @GraphQLDescription("医療機関コード。摘要に書くので必要（BR-056）") val institutionCode: String,
    val departmentName: String,
    val reason: String,
    @GraphQLDescription("相手の医療機関が算定した内容") val claim: OutsideClaimInput = OutsideClaimInput(),
)

data class OutsideVisitPreparation(
    @GraphQLDescription("受診の日にいた病棟") val ward: Ward,
    @GraphQLDescription("持参する診療情報提供書。患者のファイルから選ぶ") val referralLetters: List<PatientFile>,
    val deductionPercent: Int,
    val settlement: OutsideVisitSettlement,
)

data class OutsideVisitView(
    val outsideVisit: OutsideVisit,
    @GraphQLDescription("相手の医療機関に渡す説明") val explanation: String,
)

/** 入院料の減算（BR-055） */
object OutsideVisitRules {
    private const val LETTER = "診療情報提供書"

    fun of(hospitalizationId: Long): List<OutsideVisit> =
        OutsideVisitTable.list { OutsideVisitTable.hospitalizationId eq hospitalizationId }.sortedWith(compareBy({ it.visitedOn }, { it.id }))

    fun isBilledByUs(ward: Ward, claim: OutsideClaimInput) = ward.isDpc || claim.isSettledByAgreement

    fun deductionPercent(ward: Ward, claim: OutsideClaimInput): Int {
        if (isBilledByUs(ward, claim)) return 0
        val base = when {
            // 出来高の病棟では、相手が何を算定しても 1 割とする
            ward.wardType == WardWardType.一般 || !claim.includesBundledServices -> 10
            ward.wardType == WardWardType.療養 || ward.wardType == WardWardType.精神 -> 20
            else -> 40
        }
        return if (claim.includesExpensiveScan) base - 5 else base
    }

    fun wardOn(record: Hospitalization, date: LocalDate): Ward {
        if (!Hospitalizations.isStayingOn(record, date)) reject("受診日に、この患者は入院していません")
        return WardCatalog.wardOn(Hospitalizations.locationOn(record.id, date)!!.wardId, date)
    }

    fun letters(patientId: Long) = PatientFileTable.list { (PatientFileTable.patientId eq patientId) and (PatientFileTable.title contains LETTER) }

    fun view(record: OutsideVisit): OutsideVisitView = view(record.hospitalizationId, listOf(record)).single()

    fun view(hospitalizationId: Long, records: List<OutsideVisit>): List<OutsideVisitView> {
        if (records.isEmpty()) return emptyList()
        val locations = Hospitalizations.locations(hospitalizationId)
        val departments = Hospitalizations.departments(hospitalizationId)
        val places = PlaceVersions.of(locations.map { it.wardId }, emptyList())
        val names = DepartmentTable.listByIds(departments.map { it.departmentId })
        val hospital = MedicalInstitutionTable.get(institutionId())
        return records.map { record ->
            val ward = places.wardOn(with(Hospitalizations) { locations.at(record.visitedOn.plusDays(1).atJst().minusNanos(1000)) }!!.wardId, record.visitedOn)
            val department = with(Hospitalizations) { departments.on(record.visitedOn) }?.let { names[it.departmentId]?.name }
            OutsideVisitView(record, explanation(record, ward, department, hospital))
        }
    }

    private fun explanation(record: OutsideVisit, ward: Ward, department: String?, hospital: MedicalInstitution): String {
        val billing = when (record.settlement) {
            OutsideVisitSettlement.他院が請求 -> "費用は、貴院から請求してください。当院は当日の入院料を ${record.deductionPercent}% 減算します。"
            OutsideVisitSettlement.当院が請求し合議 -> "費用は、当院がまとめて請求します。貴院からは請求せず、当院との合議で精算してください。"
        }
        return listOf(
            "${record.institutionName} ${record.departmentName} 御中", "この患者は、当院に入院中です。",
            "入院している医療機関：${hospital.name}（医療機関コード ${hospital.institutionCode}）", "病棟の種別：${ward.wardType}${if (ward.isDpc) "（DPC の対象）" else ""}",
            "診療科：${department.orEmpty()}", "受診日：${record.visitedOn}", "受診の理由：${record.reason}", billing,
        ).joinToString("\n")
    }
}

class OutsideVisitQuery : Query {
    @GraphQLDescription("UC-026：持参する診療情報提供書と、病棟に応じた減算の割合を示す。まだ保存しない")
    fun prepareOutsideVisit(hospitalizationId: Long, visitedOn: LocalDate, claim: OutsideClaimInput = OutsideClaimInput()): OutsideVisitPreparation {
        val record = HospitalizationTable.get(hospitalizationId)
        val ward = OutsideVisitRules.wardOn(record, visitedOn)
        return OutsideVisitPreparation(ward, OutsideVisitRules.letters(record.patientId), OutsideVisitRules.deductionPercent(ward, claim), settlement(ward, claim))
    }

    @GraphQLDescription("UC-026：入院中に受診した、他の医療機関の記録")
    fun outsideVisits(hospitalizationId: Long): List<OutsideVisitView> {
        HospitalizationTable.get(hospitalizationId)
        return OutsideVisitRules.view(hospitalizationId, OutsideVisitRules.of(hospitalizationId))
    }
}

private fun settlement(ward: Ward, claim: OutsideClaimInput) =
    if (OutsideVisitRules.isBilledByUs(ward, claim)) OutsideVisitSettlement.当院が請求し合議 else OutsideVisitSettlement.他院が請求

class OutsideVisitMutation : Mutation {
    @GraphQLDescription("UC-026：他の医療機関の受診を登録し、入院料の減算の割合を決める。摘要と、相手に渡す説明も作る")
    fun registerOutsideVisit(hospitalizationId: Long, input: OutsideVisitInput): OutsideVisitView =
        save(HospitalizationTable.lock(hospitalizationId), input, 0)

    @GraphQLDescription("UC-026：相手の算定の内容が分かったときなどに、受診の記録を直す")
    fun updateOutsideVisit(id: Long, input: OutsideVisitInput): OutsideVisitView =
        save(HospitalizationTable.lock(OutsideVisitTable.lock(id).hospitalizationId), input, id)

    @GraphQLDescription("UC-026：間違えて登録した受診を消す")
    fun removeOutsideVisit(id: Long): Boolean {
        val record = OutsideVisitTable.lock(id)
        OutsideVisitTable.remove(id)
        enqueue(Topic.入院の内容変更, record.hospitalizationId)
        return true
    }

    private fun save(hospitalization: Hospitalization, input: OutsideVisitInput, id: Long): OutsideVisitView {
        validate {
            check(input.institutionName.isNotBlank()) { "医療機関名を入力してください" }
            check(input.institutionCode.isNotBlank(), "BR-056") { "摘要に書くので、医療機関コードを入力してください" }
            check(input.departmentName.isNotBlank(), "BR-056") { "摘要に書くので、診療科を入力してください" }
            check(input.reason.isNotBlank(), "BR-056") { "摘要に書くので、受診の理由を入力してください" }
        }
        val ward = OutsideVisitRules.wardOn(hospitalization, input.visitedOn)
        val record = OutsideVisit(
            id, hospitalization.id, input.visitedOn, input.institutionName.trim(), input.institutionCode.trim(), input.departmentName.trim(), input.reason.trim(),
            OutsideVisitRules.deductionPercent(ward, input.claim), settlement(ward, input.claim),
            OutsideClaim(input.claim.includesBundledServices, input.claim.includesExpensiveScan, input.claim.isSettledByAgreement),
        )
        val saved = if (id == 0L) OutsideVisitTable.add(record) else OutsideVisitTable.save(record)
        enqueue(Topic.入院の内容変更, hospitalization.id)
        return OutsideVisitRules.view(saved)
    }
}
