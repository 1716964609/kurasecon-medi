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
enum class MedicalProcedureMasterPointType { 点数, 金額, 割合加算, 割合減算, 減点, 手入力 }

/** 診療行為マスター：項目の種類。「まとめ」は、検査の数でまとめて算定する項目 */
enum class MedicalProcedureMasterItemKind { 基本, 加算, 通則加算, まとめ }

/** 診療行為マスター：算定できる患者 */
enum class MedicalProcedureMasterSetting { 入院, 外来 }

/** 診療行為マスター：算定できる医療機関 */
enum class MedicalProcedureMasterFacilityKind { 病院, 診療所 }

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
    @GraphQLDescription("名称の読み（全角カタカナ）") val kana: String? = null,
    @GraphQLDescription("項目の種類") val itemKind: MedicalProcedureMasterItemKind? = null,
    @GraphQLDescription("入院か外来の一方でだけ算定できるとき、そのほう") val setting: MedicalProcedureMasterSetting? = null,
    @GraphQLDescription("病院か診療所の一方でだけ算定できるとき、そのほう") val facilityKind: MedicalProcedureMasterFacilityKind? = null,
    @GraphQLDescription("年齢の下限（この年齢から）。6歳、生後28日 など") val ageFrom: String? = null,
    @GraphQLDescription("年齢の上限（この年齢になる前の日まで）。6歳、生後28日、6歳の翌月、就学 など") val ageTo: String? = null,
    @GraphQLDescription("行うと、外来管理加算を算定できないか") val blocksOutpatientManagement: Boolean? = null,
    @GraphQLDescription("検体検査判断料の種類。例：生化学的検査（Ⅰ）") val judgmentGroup: String? = null,
    @GraphQLDescription("項目の数でまとめて算定する検査のグループ") val testGroup: String? = null,
    @GraphQLDescription("施設基準の届出が要るか") val needsNotification: Boolean? = null,
    @GraphQLDescription("要る施設基準の略称。「|」で区切ったどれか一つ") val facilityCriterion: String? = null,
    @GraphQLDescription("区分番号の中の項目の番号（1、3イ、注3 など）。DPC の定義表と照らし合わせる") val itemNumber: String? = null,
    @GraphQLDescription("同じ区分の中で、この項目を選ぶ条件（例：「面積>=100; 面積<=499.99」）") val choiceCondition: String? = null,
    @GraphQLDescription("割合の加算と減算を掛ける区分番号。「,」で並べる。「K000～K617-6」は続き、「K633/4」は区分の中の番号、「-」で始まるものは除くもの。空なら、この項目と同じ区分") val rateSections: String? = null,
) {
    /** 数量が、回数ではなく、枚数や量や点数を表すか */
    internal val isMeasured: Boolean get() = stepSize != null || pointType == MedicalProcedureMasterPointType.手入力
}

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
    val kana = varchar("kana", 500).nullable()
    val itemKind = enumerationByName("item_kind", 10, MedicalProcedureMasterItemKind::class).nullable()
    val setting = enumerationByName("setting", 2, MedicalProcedureMasterSetting::class).nullable()
    val facilityKind = enumerationByName("facility_kind", 3, MedicalProcedureMasterFacilityKind::class).nullable()
    val ageFrom = varchar("age_from", 10).nullable()
    val ageTo = varchar("age_to", 10).nullable()
    val blocksOutpatientManagement = bool("blocks_outpatient_management").nullable()
    val judgmentGroup = varchar("judgment_group", 30).nullable()
    val testGroup = varchar("test_group", 20).nullable()
    val needsNotification = bool("needs_notification").nullable()
    val facilityCriterion = varchar("facility_criterion", 100).nullable()
    val itemNumber = varchar("item_number", 20).nullable()
    val choiceCondition = varchar("choice_condition", 500).nullable()
    val rateSections = varchar("rate_sections", 1000).nullable()

    /** 探すための文字。名前と読みから、データベースが作る */
    val searchText = text("search_text").nullable()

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
        row[kana],
        row[itemKind],
        row[setting],
        row[facilityKind],
        row[ageFrom],
        row[ageTo],
        row[blocksOutpatientManagement],
        row[judgmentGroup],
        row[testGroup],
        row[needsNotification],
        row[facilityCriterion],
        row[itemNumber],
        row[choiceCondition],
        row[rateSections],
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
        to[kana] = record.kana
        to[itemKind] = record.itemKind
        to[setting] = record.setting
        to[facilityKind] = record.facilityKind
        to[ageFrom] = record.ageFrom
        to[ageTo] = record.ageTo
        to[blocksOutpatientManagement] = record.blocksOutpatientManagement
        to[judgmentGroup] = record.judgmentGroup
        to[testGroup] = record.testGroup
        to[needsNotification] = record.needsNotification
        to[facilityCriterion] = record.facilityCriterion
        to[itemNumber] = record.itemNumber
        to[choiceCondition] = record.choiceCondition
        to[rateSections] = record.rateSections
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
    @GraphQLDescription("薬価基準収載医薬品コード（12 桁）") val listCode: String? = null,
    @GraphQLDescription("成分名。DPC の定義表の薬と照らし合わせる") val ingredient: String? = null,
)

object MedicineMasterTable : RecordTable<MedicineMaster>("medicine_master", "医薬品マスター") {
    val code = varchar("code", 9)
    val name = varchar("name", 300)
    val unit = varchar("unit", 20)
    val price = decimal("price", 12, 2)
    val dosageForm = enumerationByName("dosage_form", 10, MedicineMasterDosageForm::class)
    val isNarcotic = bool("is_narcotic")
    val isOriginalWithGeneric = bool("is_original_with_generic")
    val maxDays = integer("max_days").nullable()
    val isRefillable = bool("is_refillable")
    val isSelfInjectable = bool("is_self_injectable")
    val isBiosimilar = bool("is_biosimilar")
    val validFrom = date("valid_from")
    val validTo = date("valid_to").nullable()
    val listCode = varchar("list_code", 12).nullable()
    val ingredient = varchar("ingredient", 300).nullable()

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
        row[listCode],
        row[ingredient],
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
        to[listCode] = record.listCode
        to[ingredient] = record.ingredient
    }
}

/** 特定器材マスター：価格の意味。「購入価格」は買った価格を数量に入れ、「割合加算」は同じ算定単位の器材の価格に足す割合、「乗算割合」は掛ける数（気圧）を数量に入れる */
enum class EquipmentMasterPriceType { 金額, 購入価格, 割合加算, 乗算割合 }

@GraphQLDescription("特定器材マスター。")
data class EquipmentMaster(
    val id: Long = 0,
    @GraphQLDescription("コード") val code: String,
    @GraphQLDescription("名称") val name: String,
    @GraphQLDescription("単位") val unit: String? = null,
    @GraphQLDescription("単価") val price: BigDecimal,
    @GraphQLDescription("開始日") val validFrom: LocalDate,
    @GraphQLDescription("廃止日") val validTo: LocalDate? = null,
    @GraphQLDescription("価格の意味。空なら金額") val priceType: EquipmentMasterPriceType? = null,
)

object EquipmentMasterTable : RecordTable<EquipmentMaster>("equipment_master", "特定器材マスター") {
    val code = varchar("code", 9)
    val name = varchar("name", 300)
    val unit = varchar("unit", 20).nullable()
    val price = decimal("price", 10, 2)
    val validFrom = date("valid_from")
    val validTo = date("valid_to").nullable()
    val priceType = enumerationByName("price_type", 10, EquipmentMasterPriceType::class).nullable()

    override fun idOf(record: EquipmentMaster) = record.id
    override fun read(row: ResultRow) = EquipmentMaster(
        row[id],
        row[code],
        row[name],
        row[unit],
        row[price],
        row[validFrom],
        row[validTo],
        row[priceType],
    )
    override fun write(to: UpdateBuilder<*>, record: EquipmentMaster) {
        to[code] = record.code
        to[name] = record.name
        to[unit] = record.unit
        to[price] = record.price
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
        to[priceType] = record.priceType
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
