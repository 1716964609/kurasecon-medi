// 院内マスターの表（docs/entity-model.md）
package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date

@GraphQLDescription("診療科。")
data class Department(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("診療科名") val name: String,
    @GraphQLDescription("開始日") val validFrom: LocalDate? = null,
    @GraphQLDescription("終了日") val validTo: LocalDate? = null,
)

object DepartmentTable : RecordTable<Department>("department", "診療科") {
    val medicalInstitutionId = long("medical_institution_id")
    val name = varchar("name", 100)
    val validFrom = date("valid_from").nullable()
    val validTo = date("valid_to").nullable()

    override fun idOf(record: Department) = record.id
    override fun read(row: ResultRow) = Department(
        row[id],
        row[medicalInstitutionId],
        row[name],
        row[validFrom],
        row[validTo],
    )
    override fun write(to: UpdateBuilder<*>, record: Department) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[name] = record.name
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
    }
}

@GraphQLDescription("来院目的。多くは診療科に対応する。")
data class VisitPurpose(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("名称") val name: String,
    @GraphQLDescription("順序") val sortOrder: Int,
    @GraphQLDescription("開始日") val validFrom: LocalDate? = null,
    @GraphQLDescription("終了日") val validTo: LocalDate? = null,
)

object VisitPurposeTable : RecordTable<VisitPurpose>("visit_purpose", "来院目的") {
    val medicalInstitutionId = long("medical_institution_id")
    val name = varchar("name", 100)
    val sortOrder = integer("sort_order")
    val validFrom = date("valid_from").nullable()
    val validTo = date("valid_to").nullable()

    override fun idOf(record: VisitPurpose) = record.id
    override fun read(row: ResultRow) = VisitPurpose(
        row[id],
        row[medicalInstitutionId],
        row[name],
        row[sortOrder],
        row[validFrom],
        row[validTo],
    )
    override fun write(to: UpdateBuilder<*>, record: VisitPurpose) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[name] = record.name
        to[sortOrder] = record.sortOrder
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
    }
}

@GraphQLDescription("看護問題のマスター。大・中・小の三層。")
data class NursingProblem(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("大項目") val largeItem: String,
    @GraphQLDescription("中項目") val middleItem: String? = null,
    @GraphQLDescription("小項目") val smallItem: String? = null,
    @GraphQLDescription("計画のひな型の文章") val template: String? = null,
)

object NursingProblemTable : RecordTable<NursingProblem>("nursing_problem", "看護問題のマスター") {
    val medicalInstitutionId = long("medical_institution_id")
    val largeItem = varchar("large_item", 200)
    val middleItem = varchar("middle_item", 200).nullable()
    val smallItem = varchar("small_item", 200).nullable()
    val template = varchar("template", 2000).nullable()

    override fun idOf(record: NursingProblem) = record.id
    override fun read(row: ResultRow) = NursingProblem(
        row[id],
        row[medicalInstitutionId],
        row[largeItem],
        row[middleItem],
        row[smallItem],
        row[template],
    )
    override fun write(to: UpdateBuilder<*>, record: NursingProblem) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[largeItem] = record.largeItem
        to[middleItem] = record.middleItem
        to[smallItem] = record.smallItem
        to[template] = record.template
    }
}

@GraphQLDescription("患者ファイルのフォルダ。全患者で共通とし、階層は分けない。")
data class PatientFileFolder(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("名称") val name: String,
)

object PatientFileFolderTable : RecordTable<PatientFileFolder>("patient_file_folder", "患者ファイルのフォルダ") {
    val medicalInstitutionId = long("medical_institution_id")
    val name = varchar("name", 100)

    override fun idOf(record: PatientFileFolder) = record.id
    override fun read(row: ResultRow) = PatientFileFolder(
        row[id],
        row[medicalInstitutionId],
        row[name],
    )
    override fun write(to: UpdateBuilder<*>, record: PatientFileFolder) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[name] = record.name
    }
}
