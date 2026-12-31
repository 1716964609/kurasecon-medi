package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.Csv
import com.sunlightjetrans.kurasecon.medi.common.CsvImportResult
import com.sunlightjetrans.kurasecon.medi.common.CsvRow
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.VersionedMaster
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.eq

data class DepartmentInput(val name: String, val validFrom: LocalDate? = null, val validTo: LocalDate? = null) {
    internal fun toRecord() = Department(0, institutionId(), name, validFrom, validTo)

    internal companion object {
        val HEADERS = listOf("名称")
        fun from(row: CsvRow) = DepartmentInput(row.required("名称"), row.date("開始日"), row.date("終了日"))
    }
}

data class VisitPurposeInput(val name: String, val sortOrder: Int, val validFrom: LocalDate? = null, val validTo: LocalDate? = null) {
    internal fun toRecord() = VisitPurpose(0, institutionId(), name, sortOrder, validFrom, validTo)

    internal companion object {
        val HEADERS = listOf("名称", "順序")
        fun from(row: CsvRow) = VisitPurposeInput(row.required("名称"), row.int("順序") ?: 1, row.date("開始日"), row.date("終了日"))
    }
}

data class NursingProblemInput(
    val largeItem: String,
    val middleItem: String? = null,
    val smallItem: String? = null,
    val template: String? = null,
) {
    internal fun toRecord(id: Long = 0) = NursingProblem(id, institutionId(), largeItem, middleItem, smallItem, template)

    internal companion object {
        val HEADERS = listOf("大項目", "中項目", "小項目", "ひな型")
        fun from(row: CsvRow) = NursingProblemInput(row.required("大項目"), row.text("中項目"), row.text("小項目"), row.text("ひな型"))
    }
}

val departmentMaster = VersionedMaster(
    DepartmentTable, { it.name }, { Period(it.validFrom, it.validTo) }, { r, p -> r.copy(validFrom = p.from, validTo = p.to) },
)

val visitPurposeMaster = VersionedMaster(
    VisitPurposeTable, { it.name }, { Period(it.validFrom, it.validTo) }, { r, p -> r.copy(validFrom = p.from, validTo = p.to) },
)

class HospitalMasterQuery : Query {
    @GraphQLDescription("UC-010：診療科。その日（省けば今日）に使えるものだけを返す")
    fun departments(on: LocalDate? = null, includesAll: Boolean = false): List<Department> = departmentMaster.list(on, includesAll)

    @GraphQLDescription("UC-010：来院目的。その日（省けば今日）に使えるものだけを返す")
    fun visitPurposes(on: LocalDate? = null, includesAll: Boolean = false): List<VisitPurpose> = visitPurposeMaster.list(on, includesAll).sortedBy { it.sortOrder }

    @GraphQLDescription("UC-010：看護問題")
    fun nursingProblems(): List<NursingProblem> = NursingProblemTable.listAll()

    @GraphQLDescription("UC-010：患者ファイルのフォルダ")
    fun patientFileFolders(): List<PatientFileFolder> = PatientFileFolderTable.listAll()
}

class HospitalMasterMutation : Mutation {
    @GraphQLDescription("UC-010：診療科を登録する")
    fun registerDepartment(input: DepartmentInput): Department {
        requirePermission(MASTER_EDIT)
        return departmentMaster.register(input.toRecord())
    }

    @GraphQLDescription("UC-010 BR-018：診療科の内容を、適用日から変える。過去の記録は当時の内容のまま")
    fun changeDepartment(id: Long, effectiveFrom: LocalDate, input: DepartmentInput): Department {
        requirePermission(MASTER_EDIT)
        return departmentMaster.change(id, effectiveFrom, input.toRecord())
    }

    @GraphQLDescription("UC-010：診療科の使用を終える。終了日までは使える")
    fun endDepartment(id: Long, lastDay: LocalDate): Department {
        requirePermission(MASTER_EDIT)
        return departmentMaster.end(id, lastDay)
    }

    @GraphQLDescription("UC-010 A1：診療科を CSV でまとめて登録し、登録できない行を一覧にする。isCheckOnly なら検査だけを行う")
    fun importDepartments(csv: String, isCheckOnly: Boolean = false): CsvImportResult {
        requirePermission(MASTER_EDIT)
        return Csv.import(csv, DepartmentInput.HEADERS, isCheckOnly) { departmentMaster.register(DepartmentInput.from(it).toRecord()) }
    }

    @GraphQLDescription("UC-010：来院目的を登録する")
    fun registerVisitPurpose(input: VisitPurposeInput): VisitPurpose {
        requirePermission(MASTER_EDIT)
        return visitPurposeMaster.register(input.toRecord())
    }

    @GraphQLDescription("UC-010 BR-018：来院目的の内容を、適用日から変える。過去の記録は当時の内容のまま")
    fun changeVisitPurpose(id: Long, effectiveFrom: LocalDate, input: VisitPurposeInput): VisitPurpose {
        requirePermission(MASTER_EDIT)
        return visitPurposeMaster.change(id, effectiveFrom, input.toRecord())
    }

    @GraphQLDescription("UC-010：来院目的の使用を終える。終了日までは使える")
    fun endVisitPurpose(id: Long, lastDay: LocalDate): VisitPurpose {
        requirePermission(MASTER_EDIT)
        return visitPurposeMaster.end(id, lastDay)
    }

    @GraphQLDescription("UC-010 A1：来院目的を CSV でまとめて登録し、登録できない行を一覧にする。isCheckOnly なら検査だけを行う")
    fun importVisitPurposes(csv: String, isCheckOnly: Boolean = false): CsvImportResult {
        requirePermission(MASTER_EDIT)
        return Csv.import(csv, VisitPurposeInput.HEADERS, isCheckOnly) { visitPurposeMaster.register(VisitPurposeInput.from(it).toRecord()) }
    }

    @GraphQLDescription("UC-010：看護問題を登録する")
    fun registerNursingProblem(input: NursingProblemInput): NursingProblem {
        requirePermission(MASTER_EDIT)
        return addNursingProblem(input)
    }

    @GraphQLDescription("UC-010：看護問題を変える。患者の計画に使用済みなら変えられない")
    fun updateNursingProblem(id: Long, input: NursingProblemInput): NursingProblem {
        requirePermission(MASTER_EDIT)
        requireUnused(id)
        checkNursingProblem(input, id)
        return NursingProblemTable.save(input.toRecord(id))
    }

    @GraphQLDescription("UC-010：看護問題を削除する。患者の計画に使用済みなら削除できない")
    fun removeNursingProblem(id: Long): Boolean {
        requirePermission(MASTER_EDIT)
        requireUnused(id)
        NursingProblemTable.remove(id)
        return true
    }

    @GraphQLDescription("UC-010 A1：看護問題を CSV でまとめて登録し、登録できない行を一覧にする。isCheckOnly なら検査だけを行う")
    fun importNursingProblems(csv: String, isCheckOnly: Boolean = false): CsvImportResult {
        requirePermission(MASTER_EDIT)
        return Csv.import(csv, NursingProblemInput.HEADERS, isCheckOnly) { addNursingProblem(NursingProblemInput.from(it)) }
    }

    @GraphQLDescription("UC-010：患者ファイルのフォルダを登録する。全患者で共通とし、階層はない（BR-028）")
    fun registerPatientFileFolder(name: String): PatientFileFolder {
        requirePermission(MASTER_EDIT)
        checkFolder(name, 0)
        return PatientFileFolderTable.add(PatientFileFolder(0, institutionId(), name))
    }

    @GraphQLDescription("UC-010：フォルダの名前を変える")
    fun renamePatientFileFolder(id: Long, name: String): PatientFileFolder {
        requirePermission(MASTER_EDIT)
        checkFolder(name, id)
        return PatientFileFolderTable.save(PatientFileFolderTable.lock(id).copy(name = name))
    }

    @GraphQLDescription("UC-010：空のフォルダを削除する")
    fun removePatientFileFolder(id: Long): Boolean {
        requirePermission(MASTER_EDIT)
        PatientFileFolderTable.remove(id)
        return true
    }

    private fun checkFolder(name: String, id: Long) = validate {
        check(name.isNotBlank()) { "フォルダの名称を入力してください" }
        check(PatientFileFolderTable.listAll().none { it.name == name && it.id != id }) { "同じ名称のフォルダがあります" }
    }

    private fun addNursingProblem(input: NursingProblemInput): NursingProblem {
        checkNursingProblem(input, 0)
        return NursingProblemTable.add(input.toRecord())
    }

    private fun checkNursingProblem(input: NursingProblemInput, id: Long) = validate {
        check(input.largeItem.isNotBlank()) { "大項目を入力してください" }
        check(input.smallItem == null || input.middleItem != null) { "小項目には中項目が必要です" }
        check(
            NursingProblemTable.list { NursingProblemTable.largeItem eq input.largeItem }.none {
                it.id != id && it.middleItem == input.middleItem && it.smallItem == input.smallItem
            },
        ) { "同じ看護問題があります" }
    }

    private fun requireUnused(id: Long) {
        NursingProblemTable.lock(id)
        if (NursingPlanTable.exists { NursingPlanTable.nursingProblemId eq id }) {
            reject("患者の計画に使用済みの看護問題は、変えることも削除することもできません", "BR-072")
        }
    }
}
