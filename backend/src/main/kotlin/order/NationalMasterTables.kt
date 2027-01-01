// 国のマスター・算定ルールの表（docs/entity-model.md）
package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.math.BigDecimal
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date

/** 診療行為マスター（厚生労働省、支払基金）：点数の意味 */
enum class MedicalProcedureMasterPointType { 点数, 金額, 割合加算, 割合減算, 減点 }

@GraphQLDescription("診療行為マスター（厚生労働省、支払基金）。")
data class MedicalProcedureMaster(
    val id: Long = 0,
    @GraphQLDescription("診療行為コード") val code: String,
    @GraphQLDescription("名称") val name: String,
    @GraphQLDescription("点数、金額、または割合") val points: BigDecimal,
    @GraphQLDescription("点数の意味") val pointType: MedicalProcedureMasterPointType,
    @GraphQLDescription("診療識別") val categoryCode: String,
    @GraphQLDescription("開始日") val validFrom: LocalDate,
    @GraphQLDescription("廃止日") val validTo: LocalDate? = null,
    @GraphQLDescription("点数表の区分番号（K○○○ など）。DPC の定義表と照らし合わせる") val sectionCode: String? = null,
    @GraphQLDescription("DPC の点数に含まれるか（国のマスターの DPC 適用区分。0 は含まれ、1 は出来高）。空なら、診療識別で見分ける") val isDpcBundled: Boolean? = null,
    @GraphQLDescription("きざみ値の下限値。数量で点数が変わる行為だけに入る") val stepFrom: Int? = null,
    @GraphQLDescription("きざみ値の上限値") val stepTo: Int? = null,
    @GraphQLDescription("きざみ値") val stepSize: Int? = null,
    @GraphQLDescription("きざみ点数") val stepPoints: BigDecimal? = null,
)

object MedicalProcedureMasterTable : RecordTable<MedicalProcedureMaster>("medical_procedure_master", "診療行為マスター") {
    val code = varchar("code", 9)
    val name = varchar("name", 300)
    val points = decimal("points", 10, 2)
    val pointType = enumerationByName("point_type", 20, MedicalProcedureMasterPointType::class)
    val categoryCode = varchar("category_code", 3)
    val validFrom = date("valid_from")
    val validTo = date("valid_to").nullable()
    val sectionCode = varchar("section_code", 20).nullable()
    val isDpcBundled = bool("is_dpc_bundled").nullable()
    val stepFrom = integer("step_from").nullable()
    val stepTo = integer("step_to").nullable()
    val stepSize = integer("step_size").nullable()
    val stepPoints = decimal("step_points", 10, 2).nullable()

    override fun idOf(record: MedicalProcedureMaster) = record.id
    override fun read(row: ResultRow) = MedicalProcedureMaster(
        row[id],
        row[code],
        row[name],
        row[points],
        row[pointType],
        row[categoryCode],
        row[validFrom],
        row[validTo],
        row[sectionCode],
        row[isDpcBundled],
        row[stepFrom],
        row[stepTo],
        row[stepSize],
        row[stepPoints],
    )
    override fun write(to: UpdateBuilder<*>, record: MedicalProcedureMaster) {
        to[code] = record.code
        to[name] = record.name
        to[points] = record.points
        to[pointType] = record.pointType
        to[categoryCode] = record.categoryCode
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
        to[sectionCode] = record.sectionCode
        to[isDpcBundled] = record.isDpcBundled
        to[stepFrom] = record.stepFrom
        to[stepTo] = record.stepTo
        to[stepSize] = record.stepSize
        to[stepPoints] = record.stepPoints
    }
}

/** 医薬品マスター（薬価基準）：剤形 */
enum class MedicineMasterDosageForm { 内用, 外用, 注射, 歯科 }

@GraphQLDescription("医薬品マスター（薬価基準）。")
data class MedicineMaster(
    val id: Long = 0,
    @GraphQLDescription("医薬品コード") val code: String,
    @GraphQLDescription("名称") val name: String,
    @GraphQLDescription("単位") val unit: String,
    @GraphQLDescription("薬価") val price: BigDecimal,
    @GraphQLDescription("剤形") val dosageForm: MedicineMasterDosageForm,
    @GraphQLDescription("麻薬かどうか") val isNarcotic: Boolean,
    @GraphQLDescription("後発品のある先発品かどうか") val isOriginalWithGeneric: Boolean,
    @GraphQLDescription("投薬日数の上限（14、30、90 日）。上限がなければ空") val maxDays: Int? = null,
    @GraphQLDescription("リフィルが可能か") val isRefillable: Boolean,
    @GraphQLDescription("在宅自己注射の対象かどうか") val isSelfInjectable: Boolean,
    @GraphQLDescription("バイオ後続品かどうか") val isBiosimilar: Boolean,
    @GraphQLDescription("開始日") val validFrom: LocalDate,
    @GraphQLDescription("廃止日") val validTo: LocalDate? = null,
)

object MedicineMasterTable : RecordTable<MedicineMaster>("medicine_master", "医薬品マスター") {
    val code = varchar("code", 9)
    val name = varchar("name", 300)
    val unit = varchar("unit", 20)
    val price = decimal("price", 10, 2)
    val dosageForm = enumerationByName("dosage_form", 10, MedicineMasterDosageForm::class)
    val isNarcotic = bool("is_narcotic")
    val isOriginalWithGeneric = bool("is_original_with_generic")
    val maxDays = integer("max_days").nullable()
    val isRefillable = bool("is_refillable")
    val isSelfInjectable = bool("is_self_injectable")
    val isBiosimilar = bool("is_biosimilar")
    val validFrom = date("valid_from")
    val validTo = date("valid_to").nullable()

    override fun idOf(record: MedicineMaster) = record.id
    override fun read(row: ResultRow) = MedicineMaster(
        row[id],
        row[code],
        row[name],
        row[unit],
        row[price],
        row[dosageForm],
        row[isNarcotic],
        row[isOriginalWithGeneric],
        row[maxDays],
        row[isRefillable],
        row[isSelfInjectable],
        row[isBiosimilar],
        row[validFrom],
        row[validTo],
    )
    override fun write(to: UpdateBuilder<*>, record: MedicineMaster) {
        to[code] = record.code
        to[name] = record.name
        to[unit] = record.unit
        to[price] = record.price
        to[dosageForm] = record.dosageForm
        to[isNarcotic] = record.isNarcotic
        to[isOriginalWithGeneric] = record.isOriginalWithGeneric
        to[maxDays] = record.maxDays
        to[isRefillable] = record.isRefillable
        to[isSelfInjectable] = record.isSelfInjectable
        to[isBiosimilar] = record.isBiosimilar
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
    }
}

@GraphQLDescription("特定器材マスター。")
data class EquipmentMaster(
    val id: Long = 0,
    @GraphQLDescription("コード") val code: String,
    @GraphQLDescription("名称") val name: String,
    @GraphQLDescription("単位") val unit: String? = null,
    @GraphQLDescription("単価") val price: BigDecimal,
    @GraphQLDescription("開始日") val validFrom: LocalDate,
    @GraphQLDescription("廃止日") val validTo: LocalDate? = null,
)

object EquipmentMasterTable : RecordTable<EquipmentMaster>("equipment_master", "特定器材マスター") {
    val code = varchar("code", 9)
    val name = varchar("name", 300)
    val unit = varchar("unit", 20).nullable()
    val price = decimal("price", 10, 2)
    val validFrom = date("valid_from")
    val validTo = date("valid_to").nullable()

    override fun idOf(record: EquipmentMaster) = record.id
    override fun read(row: ResultRow) = EquipmentMaster(
        row[id],
        row[code],
        row[name],
        row[unit],
        row[price],
        row[validFrom],
        row[validTo],
    )
    override fun write(to: UpdateBuilder<*>, record: EquipmentMaster) {
        to[code] = record.code
        to[name] = record.name
        to[unit] = record.unit
        to[price] = record.price
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
    }
}

@GraphQLDescription("一部保険外療養の対象薬（国が毎年 4 月 1 日に更新）。")
data class OtcSimilarMedicine(
    val id: Long = 0,
    @GraphQLDescription("医薬品") val medicineMasterId: Long,
    @GraphQLDescription("薬価の四分の一") val quarterPrice: BigDecimal,
    @GraphQLDescription("保険の計算に使う価格") val insuredPrice: BigDecimal,
    @GraphQLDescription("妊婦を除外するか") val isExemptForPregnancy: Boolean,
    @GraphQLDescription("授乳婦を除外するか") val isExemptForLactation: Boolean,
    @GraphQLDescription("長期使用のときに除外する条件") val longTermCondition: String? = null,
    @GraphQLDescription("適用開始日") val effectiveFrom: LocalDate,
    @GraphQLDescription("適用終了日") val effectiveTo: LocalDate? = null,
)

object OtcSimilarMedicineTable : RecordTable<OtcSimilarMedicine>("otc_similar_medicine", "一部保険外療養の対象薬") {
    val medicineMasterId = long("medicine_master_id")
    val quarterPrice = decimal("quarter_price", 10, 2)
    val insuredPrice = decimal("insured_price", 10, 2)
    val isExemptForPregnancy = bool("is_exempt_for_pregnancy")
    val isExemptForLactation = bool("is_exempt_for_lactation")
    val longTermCondition = varchar("long_term_condition", 500).nullable()
    val effectiveFrom = date("effective_from")
    val effectiveTo = date("effective_to").nullable()

    override fun idOf(record: OtcSimilarMedicine) = record.id
    override fun read(row: ResultRow) = OtcSimilarMedicine(
        row[id],
        row[medicineMasterId],
        row[quarterPrice],
        row[insuredPrice],
        row[isExemptForPregnancy],
        row[isExemptForLactation],
        row[longTermCondition],
        row[effectiveFrom],
        row[effectiveTo],
    )
    override fun write(to: UpdateBuilder<*>, record: OtcSimilarMedicine) {
        to[medicineMasterId] = record.medicineMasterId
        to[quarterPrice] = record.quarterPrice
        to[insuredPrice] = record.insuredPrice
        to[isExemptForPregnancy] = record.isExemptForPregnancy
        to[isExemptForLactation] = record.isExemptForLactation
        to[longTermCondition] = record.longTermCondition
        to[effectiveFrom] = record.effectiveFrom
        to[effectiveTo] = record.effectiveTo
    }
}

@GraphQLDescription("OTC 薬にない効能。これらの疾病に使うときは特別の料金を徴収しない。")
data class OtcExemptIndication(
    val id: Long = 0,
    @GraphQLDescription("対象薬") val otcSimilarMedicineId: Long,
    @GraphQLDescription("効能") val indication: String,
    @GraphQLDescription("該当する病名（参考）") val diseaseMasterId: Long? = null,
)

object OtcExemptIndicationTable : RecordTable<OtcExemptIndication>("otc_exempt_indication", "OTC 薬にない効能") {
    val otcSimilarMedicineId = long("otc_similar_medicine_id")
    val indication = varchar("indication", 500)
    val diseaseMasterId = long("disease_master_id").nullable()

    override fun idOf(record: OtcExemptIndication) = record.id
    override fun read(row: ResultRow) = OtcExemptIndication(
        row[id],
        row[otcSimilarMedicineId],
        row[indication],
        row[diseaseMasterId],
    )
    override fun write(to: UpdateBuilder<*>, record: OtcExemptIndication) {
        to[otcSimilarMedicineId] = record.otcSimilarMedicineId
        to[indication] = record.indication
        to[diseaseMasterId] = record.diseaseMasterId
    }
}
