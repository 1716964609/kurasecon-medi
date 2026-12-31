// 院内マスターの表（docs/entity-model.md）
package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

/** 保険外診療マスター（文書料、ワクチン、差額など）：保険外併用療養費の種類。一般の自費は空 */
enum class NonInsuredServiceSelectiveKind { 評価療養, 患者申出療養, 選定療養, 一部保険外療養 }

@GraphQLDescription("保険外診療マスター（文書料、ワクチン、差額など）。")
data class NonInsuredService(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("名称") val name: String,
    @GraphQLDescription("分類") val category: String? = null,
    @GraphQLDescription("保険外併用療養費の種類。一般の自費は空") val selectiveKind: NonInsuredServiceSelectiveKind? = null,
    @GraphQLDescription("文書による同意が必要か") val needsConsent: Boolean,
    @GraphQLDescription("院内とウェブサイトに掲示済みか") val isPosted: Boolean,
    @GraphQLDescription("税込金額。1 円単位に四捨五入する") val priceWithTax: BigDecimal,
    @GraphQLDescription("税率（%）") val taxRate: Int,
    @GraphQLDescription("開始日") val validFrom: LocalDate? = null,
    @GraphQLDescription("終了日") val validTo: LocalDate? = null,
)

object NonInsuredServiceTable : RecordTable<NonInsuredService>("non_insured_service", "保険外診療マスター") {
    val medicalInstitutionId = long("medical_institution_id")
    val name = varchar("name", 200)
    val category = varchar("category", 100).nullable()
    val selectiveKind = enumerationByName("selective_kind", 30, NonInsuredServiceSelectiveKind::class).nullable()
    val needsConsent = bool("needs_consent")
    val isPosted = bool("is_posted")
    val priceWithTax = decimal("price_with_tax", 10, 2)
    val taxRate = integer("tax_rate")
    val validFrom = date("valid_from").nullable()
    val validTo = date("valid_to").nullable()

    override fun idOf(record: NonInsuredService) = record.id
    override fun read(row: ResultRow) = NonInsuredService(
        row[id],
        row[medicalInstitutionId],
        row[name],
        row[category],
        row[selectiveKind],
        row[needsConsent],
        row[isPosted],
        row[priceWithTax],
        row[taxRate],
        row[validFrom],
        row[validTo],
    )
    override fun write(to: UpdateBuilder<*>, record: NonInsuredService) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[name] = record.name
        to[category] = record.category
        to[selectiveKind] = record.selectiveKind
        to[needsConsent] = record.needsConsent
        to[isPosted] = record.isPosted
        to[priceWithTax] = record.priceWithTax
        to[taxRate] = record.taxRate
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
    }
}

@GraphQLDescription("自院で使う薬。施設薬剤と採用薬。")
data class FacilityMedicine(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("国のマスター") val medicineMasterId: Long,
    @GraphQLDescription("院内での名称。国のマスター 1 件に複数を対応させられる") val name: String,
    @GraphQLDescription("検索用の読み") val kana: String? = null,
    @GraphQLDescription("検索キーワード") val searchKeyword: String? = null,
    @GraphQLDescription("選択できる剤形") val dosageForms: String,
    @GraphQLDescription("院内の単位") val unit: String,
    @GraphQLDescription("開始日") val validFrom: LocalDate? = null,
    @GraphQLDescription("終了日") val validTo: LocalDate? = null,
    @GraphQLDescription("血液製剤の種類。血液製剤のときだけ入る（BR-254）") val bloodKind: FacilityMedicineBloodKind? = null,
    @GraphQLDescription("1 袋の単位数") val bloodUnitsPerBag: Int? = null,
    @GraphQLDescription("1 袋の容量（mL）") val bloodVolumeMl: Int? = null,
    @GraphQLDescription("1 袋の原材料になった血液の量（mL）") val bloodSourceVolumeMl: Int? = null,
)

object FacilityMedicineTable : RecordTable<FacilityMedicine>("facility_medicine", "自院で使う薬") {
    val medicalInstitutionId = long("medical_institution_id")
    val medicineMasterId = long("medicine_master_id")
    val name = varchar("name", 300)
    val kana = varchar("kana", 300).nullable()
    val searchKeyword = varchar("search_keyword", 300).nullable()
    val dosageForms = varchar("dosage_forms", 50)
    val unit = varchar("unit", 20)
    val validFrom = date("valid_from").nullable()
    val validTo = date("valid_to").nullable()
    val bloodKind = enumerationByName("blood_kind", 20, FacilityMedicineBloodKind::class).nullable()
    val bloodUnitsPerBag = integer("blood_units_per_bag").nullable()
    val bloodVolumeMl = integer("blood_volume_ml").nullable()
    val bloodSourceVolumeMl = integer("blood_source_volume_ml").nullable()

    override fun idOf(record: FacilityMedicine) = record.id
    override fun read(row: ResultRow) = FacilityMedicine(
        row[id],
        row[medicalInstitutionId],
        row[medicineMasterId],
        row[name],
        row[kana],
        row[searchKeyword],
        row[dosageForms],
        row[unit],
        row[validFrom],
        row[validTo],
        row[bloodKind],
        row[bloodUnitsPerBag],
        row[bloodVolumeMl],
        row[bloodSourceVolumeMl],
    )
    override fun write(to: UpdateBuilder<*>, record: FacilityMedicine) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[medicineMasterId] = record.medicineMasterId
        to[name] = record.name
        to[kana] = record.kana
        to[searchKeyword] = record.searchKeyword
        to[dosageForms] = record.dosageForms
        to[unit] = record.unit
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
        to[bloodKind] = record.bloodKind
        to[bloodUnitsPerBag] = record.bloodUnitsPerBag
        to[bloodVolumeMl] = record.bloodVolumeMl
        to[bloodSourceVolumeMl] = record.bloodSourceVolumeMl
    }
}

/** 食事の項目の区分 */
enum class MealItemCategory { 治療食, 主食, 副食, 経管食, 飲料 }

@GraphQLDescription("食事の項目。オーダーの画面で選ぶ治療食、主食、副食、経管食、飲料。")
data class MealItem(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("区分") val category: MealItemCategory,
    @GraphQLDescription("名称。変えると、過去の食事オーダーの表示も変わる（BR-252）") val name: String,
    @GraphQLDescription("「なし」を表す項目か。BR-106 では選んだことにしない") val isNone: Boolean,
    @GraphQLDescription("特別食加算の対象になる治療食か（BR-263）") val isSpecialDiet: Boolean,
    @GraphQLDescription("表示の順番") val displayOrder: Int,
    @GraphQLDescription("開始日") val validFrom: LocalDate? = null,
    @GraphQLDescription("終了日") val validTo: LocalDate? = null,
)

object MealItemTable : RecordTable<MealItem>("meal_item", "食事の項目") {
    val medicalInstitutionId = long("medical_institution_id")
    val category = enumerationByName("category", 10, MealItemCategory::class)
    val name = varchar("name", 100)
    val isNone = bool("is_none")
    val isSpecialDiet = bool("is_special_diet")
    val displayOrder = integer("display_order")
    val validFrom = date("valid_from").nullable()
    val validTo = date("valid_to").nullable()

    override fun idOf(record: MealItem) = record.id
    override fun read(row: ResultRow) = MealItem(
        row[id],
        row[medicalInstitutionId],
        row[category],
        row[name],
        row[isNone],
        row[isSpecialDiet],
        row[displayOrder],
        row[validFrom],
        row[validTo],
    )
    override fun write(to: UpdateBuilder<*>, record: MealItem) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[category] = record.category
        to[name] = record.name
        to[isNone] = record.isNone
        to[isSpecialDiet] = record.isSpecialDiet
        to[displayOrder] = record.displayOrder
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
    }
}

@GraphQLDescription("撮影の装置。性能によって点数が変わるので、装置ごとに登録する。")
data class ImagingDevice(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("画面に出す名称") val name: String,
    @GraphQLDescription("撮影の方法") val method: ImagingDeviceMethod,
    @GraphQLDescription("性能。CT と MRI だけに入る") val performance: String? = null,
    @GraphQLDescription("デジタル撮影で、画像を電子媒体に保存するか") val isDigital: Boolean,
    @GraphQLDescription("その性能の点数に必要な届出の略称") val facilityNotation: String? = null,
    @GraphQLDescription("表示の順番") val displayOrder: Int,
    @GraphQLDescription("開始日") val validFrom: LocalDate? = null,
    @GraphQLDescription("終了日") val validTo: LocalDate? = null,
)

object ImagingDeviceTable : RecordTable<ImagingDevice>("imaging_device", "撮影の装置") {
    val medicalInstitutionId = long("medical_institution_id")
    val name = varchar("name", 50)
    val method = enumerationByName("method", 20, ImagingDeviceMethod::class)
    val performance = varchar("performance", 50).nullable()
    val isDigital = bool("is_digital")
    val facilityNotation = varchar("facility_notation", 50).nullable()
    val displayOrder = integer("display_order")
    val validFrom = date("valid_from").nullable()
    val validTo = date("valid_to").nullable()

    override fun idOf(record: ImagingDevice) = record.id
    override fun read(row: ResultRow) = ImagingDevice(
        row[id],
        row[medicalInstitutionId],
        row[name],
        row[method],
        row[performance],
        row[isDigital],
        row[facilityNotation],
        row[displayOrder],
        row[validFrom],
        row[validTo],
    )
    override fun write(to: UpdateBuilder<*>, record: ImagingDevice) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[name] = record.name
        to[method] = record.method
        to[performance] = record.performance
        to[isDigital] = record.isDigital
        to[facilityNotation] = record.facilityNotation
        to[displayOrder] = record.displayOrder
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
    }
}

/** 照射オーダーで選ぶ選択肢の種類 */
enum class ImagingOptionKind { 部位, 方向, 条件 }

@GraphQLDescription("照射オーダーで選ぶ部位、方向、条件。")
data class ImagingOption(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("種類") val kind: ImagingOptionKind,
    @GraphQLDescription("どの撮影の方法で使うか。空ならすべて") val method: ImagingDeviceMethod? = null,
    @GraphQLDescription("名称") val name: String,
    @GraphQLDescription("写真診断の区分。部位だけに入る") val diagnosisClass: ImagingOptionDiagnosisClass? = null,
    @GraphQLDescription("同一の部位とみなすまとまりの名前。空なら、その部位だけ") val partGroup: String? = null,
    @GraphQLDescription("左右があるか") val hasLaterality: Boolean,
    @GraphQLDescription("表示の順番") val displayOrder: Int,
    @GraphQLDescription("開始日") val validFrom: LocalDate? = null,
    @GraphQLDescription("終了日") val validTo: LocalDate? = null,
)

object ImagingOptionTable : RecordTable<ImagingOption>("imaging_option", "撮影の選択肢") {
    val medicalInstitutionId = long("medical_institution_id")
    val kind = enumerationByName("kind", 10, ImagingOptionKind::class)
    val method = enumerationByName("method", 20, ImagingDeviceMethod::class).nullable()
    val name = varchar("name", 100)
    val diagnosisClass = enumerationByName("diagnosis_class", 30, ImagingOptionDiagnosisClass::class).nullable()
    val partGroup = varchar("part_group", 50).nullable()
    val hasLaterality = bool("has_laterality")
    val displayOrder = integer("display_order")
    val validFrom = date("valid_from").nullable()
    val validTo = date("valid_to").nullable()

    override fun idOf(record: ImagingOption) = record.id
    override fun read(row: ResultRow) = ImagingOption(
        row[id],
        row[medicalInstitutionId],
        row[kind],
        row[method],
        row[name],
        row[diagnosisClass],
        row[partGroup],
        row[hasLaterality],
        row[displayOrder],
        row[validFrom],
        row[validTo],
    )
    override fun write(to: UpdateBuilder<*>, record: ImagingOption) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[kind] = record.kind
        to[method] = record.method
        to[name] = record.name
        to[diagnosisClass] = record.diagnosisClass
        to[partGroup] = record.partGroup
        to[hasLaterality] = record.hasLaterality
        to[displayOrder] = record.displayOrder
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
    }
}

@GraphQLDescription("用法マスター。")
data class DosageUsage(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long? = null,
    @GraphQLDescription("用法（例：「1 日 3 回毎食後」）") val name: String,
    @GraphQLDescription("頓用かどうか") val isAsNeeded: Boolean,
    @GraphQLDescription("開始日") val validFrom: LocalDate? = null,
    @GraphQLDescription("終了日") val validTo: LocalDate? = null,
)

object DosageUsageTable : RecordTable<DosageUsage>("dosage_usage", "用法マスター") {
    val medicalInstitutionId = long("medical_institution_id").nullable()
    val name = varchar("name", 200)
    val isAsNeeded = bool("is_as_needed")
    val validFrom = date("valid_from").nullable()
    val validTo = date("valid_to").nullable()

    override fun idOf(record: DosageUsage) = record.id
    override fun read(row: ResultRow) = DosageUsage(
        row[id],
        row[medicalInstitutionId],
        row[name],
        row[isAsNeeded],
        row[validFrom],
        row[validTo],
    )
    override fun write(to: UpdateBuilder<*>, record: DosageUsage) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[name] = record.name
        to[isAsNeeded] = record.isAsNeeded
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
    }
}

@GraphQLDescription("検体検査項目マスター。")
data class LabTestMaster(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("検査の名称") val name: String,
    @GraphQLDescription("読み") val kana: String? = null,
    @GraphQLDescription("正式名称") val formalName: String? = null,
    @GraphQLDescription("JLAC10") val jlac10Code: String? = null,
    @GraphQLDescription("検査システムと対応するコード") val testCode: String? = null,
    @GraphQLDescription("親項目。親項目の費用だけを計算する") val parentTestId: Long? = null,
    @GraphQLDescription("オーダーできるか") val isOrderable: Boolean,
    @GraphQLDescription("診療行為") val medicalProcedureMasterId: Long? = null,
    @GraphQLDescription("院外検査かどうか") val isExternal: Boolean,
    @GraphQLDescription("検査機関。登録後は変更できない") val laboratoryName: String? = null,
    @GraphQLDescription("結果の分類") val resultCategory: String? = null,
    @GraphQLDescription("結果の表示順") val sortOrder: Int? = null,
    @GraphQLDescription("結果の単位") val unit: String? = null,
    @GraphQLDescription("結果の小数点以下の桁数") val decimalPlaces: Int? = null,
    @GraphQLDescription("男性の基準値の下限") val maleLowerLimit: BigDecimal? = null,
    @GraphQLDescription("男性の基準値の上限") val maleUpperLimit: BigDecimal? = null,
    @GraphQLDescription("女性の基準値の下限") val femaleLowerLimit: BigDecimal? = null,
    @GraphQLDescription("女性の基準値の上限") val femaleUpperLimit: BigDecimal? = null,
    @GraphQLDescription("請求するか") val isClaimable: Boolean,
    @GraphQLDescription("開始日") val validFrom: LocalDate? = null,
    @GraphQLDescription("終了日") val validTo: LocalDate? = null,
)

object LabTestMasterTable : RecordTable<LabTestMaster>("lab_test_master", "検体検査項目マスター") {
    val medicalInstitutionId = long("medical_institution_id")
    val name = varchar("name", 200)
    val kana = varchar("kana", 200).nullable()
    val formalName = varchar("formal_name", 300).nullable()
    val jlac10Code = varchar("jlac10_code", 17).nullable()
    val testCode = varchar("test_code", 50).nullable()
    val parentTestId = long("parent_test_id").nullable()
    val isOrderable = bool("is_orderable")
    val medicalProcedureMasterId = long("medical_procedure_master_id").nullable()
    val isExternal = bool("is_external")
    val laboratoryName = varchar("laboratory_name", 200).nullable()
    val resultCategory = varchar("result_category", 100).nullable()
    val sortOrder = integer("sort_order").nullable()
    val unit = varchar("unit", 20).nullable()
    val decimalPlaces = integer("decimal_places").nullable()
    val maleLowerLimit = decimal("male_lower_limit", 12, 4).nullable()
    val maleUpperLimit = decimal("male_upper_limit", 12, 4).nullable()
    val femaleLowerLimit = decimal("female_lower_limit", 12, 4).nullable()
    val femaleUpperLimit = decimal("female_upper_limit", 12, 4).nullable()
    val isClaimable = bool("is_claimable")
    val validFrom = date("valid_from").nullable()
    val validTo = date("valid_to").nullable()

    override fun idOf(record: LabTestMaster) = record.id
    override fun read(row: ResultRow) = LabTestMaster(
        row[id],
        row[medicalInstitutionId],
        row[name],
        row[kana],
        row[formalName],
        row[jlac10Code],
        row[testCode],
        row[parentTestId],
        row[isOrderable],
        row[medicalProcedureMasterId],
        row[isExternal],
        row[laboratoryName],
        row[resultCategory],
        row[sortOrder],
        row[unit],
        row[decimalPlaces],
        row[maleLowerLimit],
        row[maleUpperLimit],
        row[femaleLowerLimit],
        row[femaleUpperLimit],
        row[isClaimable],
        row[validFrom],
        row[validTo],
    )
    override fun write(to: UpdateBuilder<*>, record: LabTestMaster) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[name] = record.name
        to[kana] = record.kana
        to[formalName] = record.formalName
        to[jlac10Code] = record.jlac10Code
        to[testCode] = record.testCode
        to[parentTestId] = record.parentTestId
        to[isOrderable] = record.isOrderable
        to[medicalProcedureMasterId] = record.medicalProcedureMasterId
        to[isExternal] = record.isExternal
        to[laboratoryName] = record.laboratoryName
        to[resultCategory] = record.resultCategory
        to[sortOrder] = record.sortOrder
        to[unit] = record.unit
        to[decimalPlaces] = record.decimalPlaces
        to[maleLowerLimit] = record.maleLowerLimit
        to[maleUpperLimit] = record.maleUpperLimit
        to[femaleLowerLimit] = record.femaleLowerLimit
        to[femaleUpperLimit] = record.femaleUpperLimit
        to[isClaimable] = record.isClaimable
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
    }
}

@GraphQLDescription("検査項目のグループ。")
data class LabTestGroup(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("グループ名") val name: String,
)

object LabTestGroupTable : RecordTable<LabTestGroup>("lab_test_group", "検査項目のグループ") {
    val medicalInstitutionId = long("medical_institution_id")
    val name = varchar("name", 100)

    override fun idOf(record: LabTestGroup) = record.id
    override fun read(row: ResultRow) = LabTestGroup(
        row[id],
        row[medicalInstitutionId],
        row[name],
    )
    override fun write(to: UpdateBuilder<*>, record: LabTestGroup) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[name] = record.name
    }
}

@GraphQLDescription("グループと項目の対応。")
data class LabTestGroupMember(
    val id: Long = 0,
    @GraphQLDescription("グループ") val labTestGroupId: Long,
    @GraphQLDescription("項目") val labTestMasterId: Long,
)

object LabTestGroupMemberTable : RecordTable<LabTestGroupMember>("lab_test_group_member", "グループと項目の対応") {
    val labTestGroupId = long("lab_test_group_id")
    val labTestMasterId = long("lab_test_master_id")

    override fun idOf(record: LabTestGroupMember) = record.id
    override fun read(row: ResultRow) = LabTestGroupMember(
        row[id],
        row[labTestGroupId],
        row[labTestMasterId],
    )
    override fun write(to: UpdateBuilder<*>, record: LabTestGroupMember) {
        to[labTestGroupId] = record.labTestGroupId
        to[labTestMasterId] = record.labTestMasterId
    }
}

@GraphQLDescription("セットのフォルダ。階層を分けられる。")
data class OrderSetFolder(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("一つ上のフォルダ") val parentFolderId: Long? = null,
    @GraphQLDescription("名称") val name: String,
)

object OrderSetFolderTable : RecordTable<OrderSetFolder>("order_set_folder", "セットのフォルダ") {
    val medicalInstitutionId = long("medical_institution_id")
    val parentFolderId = long("parent_folder_id").nullable()
    val name = varchar("name", 200)

    override fun idOf(record: OrderSetFolder) = record.id
    override fun read(row: ResultRow) = OrderSetFolder(
        row[id],
        row[medicalInstitutionId],
        row[parentFolderId],
        row[name],
    )
    override fun write(to: UpdateBuilder<*>, record: OrderSetFolder) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[parentFolderId] = record.parentFolderId
        to[name] = record.name
    }
}

/** よく使うオーダーの組合せ（セット）：用途 */
enum class OrderSetKind { 外来診療録, 入院オーダー, 会計, 会計依頼 }

/** よく使うオーダーの組合せ（セット）：会計セットの使用範囲 */
enum class OrderSetAccountingScope { 外来のみ, 入院のみ, 入外共通 }

@GraphQLDescription("よく使うオーダーの組合せ（セット）。")
data class OrderSet(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("特定の患者だけに使う") val patientId: Long? = null,
    @GraphQLDescription("フォルダ") val orderSetFolderId: Long? = null,
    @GraphQLDescription("名称") val name: String,
    @GraphQLDescription("用途") val kind: OrderSetKind,
    @GraphQLDescription("会計セットの使用範囲") val accountingScope: OrderSetAccountingScope? = null,
    @GraphQLDescription("開始日") val validFrom: LocalDate? = null,
    @GraphQLDescription("終了日") val validTo: LocalDate? = null,
)

object OrderSetTable : RecordTable<OrderSet>("order_set", "よく使うオーダーの組合せ") {
    val medicalInstitutionId = long("medical_institution_id")
    val patientId = long("patient_id").nullable()
    val orderSetFolderId = long("order_set_folder_id").nullable()
    val name = varchar("name", 200)
    val kind = enumerationByName("kind", 20, OrderSetKind::class)
    val accountingScope = enumerationByName("accounting_scope", 10, OrderSetAccountingScope::class).nullable()
    val validFrom = date("valid_from").nullable()
    val validTo = date("valid_to").nullable()

    override fun idOf(record: OrderSet) = record.id
    override fun read(row: ResultRow) = OrderSet(
        row[id],
        row[medicalInstitutionId],
        row[patientId],
        row[orderSetFolderId],
        row[name],
        row[kind],
        row[accountingScope],
        row[validFrom],
        row[validTo],
    )
    override fun write(to: UpdateBuilder<*>, record: OrderSet) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[patientId] = record.patientId
        to[orderSetFolderId] = record.orderSetFolderId
        to[name] = record.name
        to[kind] = record.kind
        to[accountingScope] = record.accountingScope
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
    }
}

/** セットの中の 1 項目：種類 */
enum class OrderSetItemItemKind { 記録, オーダー, 算定項目, 傷病名 }

@GraphQLDescription("セットの中の 1 項目。")
data class OrderSetItem(
    val id: Long = 0,
    @GraphQLDescription("セット") val orderSetId: Long,
    @GraphQLDescription("種類") val itemKind: OrderSetItemItemKind,
    @GraphQLDescription("内容") val content: String,
    @GraphQLDescription("順序") val sortOrder: Int,
)

object OrderSetItemTable : RecordTable<OrderSetItem>("order_set_item", "セットの中の 1 項目") {
    val orderSetId = long("order_set_id")
    val itemKind = enumerationByName("item_kind", 20, OrderSetItemItemKind::class)
    val content = text("content")
    val sortOrder = integer("sort_order")

    override fun idOf(record: OrderSetItem) = record.id
    override fun read(row: ResultRow) = OrderSetItem(
        row[id],
        row[orderSetId],
        row[itemKind],
        row[content],
        row[sortOrder],
    )
    override fun write(to: UpdateBuilder<*>, record: OrderSetItem) {
        to[orderSetId] = record.orderSetId
        to[itemKind] = record.itemKind
        to[content] = record.content
        to[sortOrder] = record.sortOrder
    }
}

/** 定期処方の締切ルール。複数の病棟で共用できる：定期処方の曜日 */
enum class RegularPrescriptionSchedulePrescriptionWeekday { 月, 火, 水, 木, 金, 土, 日 }

@GraphQLDescription("定期処方の締切ルール。複数の病棟で共用できる。")
data class RegularPrescriptionSchedule(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("ルール名") val name: String,
    @GraphQLDescription("処方の周期（日）") val cycleDays: Int,
    @GraphQLDescription("定期処方の曜日") val prescriptionWeekday: RegularPrescriptionSchedulePrescriptionWeekday,
    @GraphQLDescription("締切日が何日前か") val deadlineDaysBefore: Int,
    @GraphQLDescription("締切時刻") val deadlineTime: String,
    @GraphQLDescription("適用開始日") val appliedFrom: LocalDate,
)

object RegularPrescriptionScheduleTable : RecordTable<RegularPrescriptionSchedule>("regular_prescription_schedule", "定期処方の締切ルール") {
    val medicalInstitutionId = long("medical_institution_id")
    val name = varchar("name", 100)
    val cycleDays = integer("cycle_days")
    val prescriptionWeekday = enumerationByName("prescription_weekday", 10, RegularPrescriptionSchedulePrescriptionWeekday::class)
    val deadlineDaysBefore = integer("deadline_days_before")
    val deadlineTime = varchar("deadline_time", 5)
    val appliedFrom = date("applied_from")

    override fun idOf(record: RegularPrescriptionSchedule) = record.id
    override fun read(row: ResultRow) = RegularPrescriptionSchedule(
        row[id],
        row[medicalInstitutionId],
        row[name],
        row[cycleDays],
        row[prescriptionWeekday],
        row[deadlineDaysBefore],
        row[deadlineTime],
        row[appliedFrom],
    )
    override fun write(to: UpdateBuilder<*>, record: RegularPrescriptionSchedule) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[name] = record.name
        to[cycleDays] = record.cycleDays
        to[prescriptionWeekday] = record.prescriptionWeekday
        to[deadlineDaysBefore] = record.deadlineDaysBefore
        to[deadlineTime] = record.deadlineTime
        to[appliedFrom] = record.appliedFrom
    }
}

@GraphQLDescription("締切ルールを適用する病棟。")
data class RegularPrescriptionScheduleWard(
    val id: Long = 0,
    @GraphQLDescription("ルール") val regularPrescriptionScheduleId: Long,
    @GraphQLDescription("病棟") val wardId: Long,
)

object RegularPrescriptionScheduleWardTable : RecordTable<RegularPrescriptionScheduleWard>("regular_prescription_schedule_ward", "締切ルールを適用する病棟") {
    val regularPrescriptionScheduleId = long("regular_prescription_schedule_id")
    val wardId = long("ward_id")

    override fun idOf(record: RegularPrescriptionScheduleWard) = record.id
    override fun read(row: ResultRow) = RegularPrescriptionScheduleWard(
        row[id],
        row[regularPrescriptionScheduleId],
        row[wardId],
    )
    override fun write(to: UpdateBuilder<*>, record: RegularPrescriptionScheduleWard) {
        to[regularPrescriptionScheduleId] = record.regularPrescriptionScheduleId
        to[wardId] = record.wardId
    }
}

@GraphQLDescription("カレンダーに展開した処方日。日ごとに変更、追加、削除できる。")
data class RegularPrescriptionDate(
    val id: Long = 0,
    @GraphQLDescription("ルール") val regularPrescriptionScheduleId: Long,
    @GraphQLDescription("処方日") val prescriptionDate: LocalDate,
    @GraphQLDescription("締切日時") val deadlineAt: OffsetDateTime,
    @GraphQLDescription("手動で変更したか") val isModified: Boolean,
)

object RegularPrescriptionDateTable : RecordTable<RegularPrescriptionDate>("regular_prescription_date", "カレンダーに展開した処方日") {
    val regularPrescriptionScheduleId = long("regular_prescription_schedule_id")
    val prescriptionDate = date("prescription_date")
    val deadlineAt = timestampWithTimeZone("deadline_at")
    val isModified = bool("is_modified")

    override fun idOf(record: RegularPrescriptionDate) = record.id
    override fun read(row: ResultRow) = RegularPrescriptionDate(
        row[id],
        row[regularPrescriptionScheduleId],
        row[prescriptionDate],
        row[deadlineAt],
        row[isModified],
    )
    override fun write(to: UpdateBuilder<*>, record: RegularPrescriptionDate) {
        to[regularPrescriptionScheduleId] = record.regularPrescriptionScheduleId
        to[prescriptionDate] = record.prescriptionDate
        to[deadlineAt] = record.deadlineAt
        to[isModified] = record.isModified
    }
}
