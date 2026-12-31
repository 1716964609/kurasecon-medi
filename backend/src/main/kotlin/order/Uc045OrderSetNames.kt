package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.karte.DiseaseMasterTable
import com.sunlightjetrans.kurasecon.medi.karte.DiseaseModifierInput
import com.sunlightjetrans.kurasecon.medi.karte.Diseases
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.inList
import tools.jackson.databind.DeserializationFeature
import tools.jackson.databind.JsonNode
import tools.jackson.module.kotlin.jacksonMapperBuilder
import tools.jackson.module.kotlin.treeToValue

/**
 * セットの項目を、画面に出す名称にする（BR-273）。
 * 使えなくなったコードも、何を替えればよいか分かるように名称で示す。形の正しくない内容でも断らない。
 */
object OrderSetNames {
    private val json = jacksonMapperBuilder().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build()

    private enum class Source { 診療行為, 医薬品, 器材, 病名, 検査項目, 施設薬剤, 保険外診療, 装置, 部位, 食事の項目 }

    private val SOURCES = mapOf(
        "procedureCode" to Source.診療行為, "medicineCode" to Source.医薬品, "equipmentCode" to Source.器材, "diseaseCode" to Source.病名,
        "labTestId" to Source.検査項目, "facilityMedicineId" to Source.施設薬剤, "contrastMedicineId" to Source.施設薬剤, "nonInsuredServiceId" to Source.保険外診療,
        "imagingDeviceId" to Source.装置, "bodyPartOptionId" to Source.部位,
        "dietItemId" to Source.食事の項目, "stapleItemId" to Source.食事の項目, "sideItemId" to Source.食事の項目, "tubeItemId" to Source.食事の項目, "drinkItemId" to Source.食事の項目,
    )
    private val MEALS = SOURCES.filterValues { it == Source.食事の項目 }.keys

    /** 渡した順に返す。[date] に有効な名称を使い、なければ最後の版の名称を使う */
    fun of(items: List<Pair<OrderSetItemItemKind, String>>, date: LocalDate): List<String> {
        val contents = items.map { (kind, content) -> if (kind == OrderSetItemItemKind.記録) null else runCatching { json.readTree(content) }.getOrNull() }
        val references = mutableSetOf<Pair<Source, String>>()
        contents.filterNotNull().forEach { collect(it, references) }
        val names = Names(references.groupBy({ it.first }, { it.second }).flatMap { (source, keys) -> namesOf(source, keys, date).map { (key, name) -> (source to key) to name } }.toMap())
        return items.zip(contents) { (kind, text), content ->
            when {
                kind == OrderSetItemItemKind.記録 -> text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
                content == null -> kind.name
                kind == OrderSetItemItemKind.傷病名 -> names.disease(content)
                kind == OrderSetItemItemKind.算定項目 -> names.accountingItem(content)
                else -> names.order(content)
            }
        }
    }

    private fun collect(node: JsonNode, found: MutableSet<Pair<Source, String>>) {
        if (node.isObject) node.properties().forEach { (key, value) ->
            val source = SOURCES[key]
            if (source != null && (value.isString || value.isNumber)) found += source to value.asString() else collect(value, found)
        }
        if (node.isArray) node.forEach { collect(it, found) }
    }

    /** 名称が見つからなければ、コードか番号をそのまま示す */
    private class Names(private val names: Map<Pair<Source, String>, String>) {
        private fun JsonNode.present(key: String): JsonNode? = this[key]?.takeUnless { it.isNull }
        private fun JsonNode.name(key: String): String? = present(key)?.asString()?.let { names[SOURCES.getValue(key) to it] ?: it }
        private fun JsonNode.firstName(vararg keys: String): String? = keys.firstNotNullOfOrNull { name(it) }

        fun disease(content: JsonNode): String {
            val name = content.firstName("diseaseCode") ?: return OrderSetItemItemKind.傷病名.name
            val modifiers = content.present("modifiers")?.let { runCatching { json.treeToValue<List<DiseaseModifierInput>>(it) }.getOrNull() }.orEmpty()
            return Diseases.displayName(name, modifiers, content.present("isSuspected")?.asBoolean(false) ?: false)
        }

        fun accountingItem(content: JsonNode): String {
            val name = content.firstName("procedureCode", "facilityMedicineId", "medicineCode", "equipmentCode", "nonInsuredServiceId") ?: return OrderSetItemItemKind.算定項目.name
            val quantity = content.present("quantity")?.asString()?.toBigDecimalOrNull()?.stripTrailingZeros()?.toPlainString() ?: "1"
            return "$name　数量 $quantity"
        }

        fun order(content: JsonNode): String {
            val kind = OrderSetContent.kindOf(content) ?: return OrderSetItemItemKind.オーダー.name
            val input = content.present("input") ?: return kind.name
            val items = input.present("items")?.toList().orEmpty()
            val details = when (kind) {
                OrderKind.処方, OrderKind.注射 -> input.present("rps")?.toList().orEmpty().flatMap { it.present("items")?.toList().orEmpty() }.map { it.firstName("facilityMedicineId", "medicineCode", "equipmentCode") }
                OrderKind.検体検査 -> items.map { it.firstName("labTestId") }
                OrderKind.生体検査 -> items.map { it.firstName("procedureCode") }
                OrderKind.照射 -> listOf(input.firstName("imagingDeviceId"), input.firstName("bodyPartOptionId"), input.present("laterality")?.asString(), input.firstName("contrastMedicineId"))
                OrderKind.リハビリ -> listOf(input.present("diseaseCategory")?.asString()) + listOf("PT", "OT", "ST").map { type -> type.takeIf { input.present("has${type[0]}t")?.asBoolean(false) == true } }
                OrderKind.食事 -> MEALS.map { input.firstName(it) }
                OrderKind.会計依頼 -> items.map(::accountingItem)
                OrderKind.輸血 -> listOf(input.firstName("facilityMedicineId"), input.present("units")?.let { "${it.asString()} 単位" })
            }.filterNotNull()
            return if (details.isEmpty()) kind.name else "$kind：${details.joinToString("、")}"
        }
    }

    private fun namesOf(source: Source, keys: List<String>, date: LocalDate): Map<String, String> = when (source) {
        Source.診療行為 -> MedicalProcedureMasterTable.list { MedicalProcedureMasterTable.code inList keys }.named(date, { it.code }, { it.name }, { Period(it.validFrom, it.validTo) })
        Source.器材 -> EquipmentMasterTable.list { EquipmentMasterTable.code inList keys }.named(date, { it.code }, { it.name }, { Period(it.validFrom, it.validTo) })
        Source.医薬品 -> medicineNames(keys, date)
        Source.病名 -> DiseaseMasterTable.list { DiseaseMasterTable.code inList keys }.associate { it.code to it.name }
        Source.検査項目 -> LabTestMasterTable.listByIds(ids(keys)).values.associate { "${it.id}" to it.name }
        Source.施設薬剤 -> FacilityMedicineTable.listByIds(ids(keys)).values.associate { "${it.id}" to it.name }
        Source.保険外診療 -> NonInsuredServiceTable.listByIds(ids(keys)).values.associate { "${it.id}" to it.name }
        Source.装置 -> ImagingDeviceTable.listByIds(ids(keys)).values.associate { "${it.id}" to it.name }
        Source.部位 -> ImagingOptionTable.listByIds(ids(keys)).values.associate { "${it.id}" to it.name }
        Source.食事の項目 -> MealItemTable.listByIds(ids(keys)).values.associate { "${it.id}" to it.name }
    }

    /** オーダーにすると、その薬の最初の施設薬剤になる（OrderRps.resolve）。名称も同じものを示す */
    private fun medicineNames(codes: List<String>, date: LocalDate): Map<String, String> {
        val versions = MedicineMasterTable.list { MedicineMasterTable.code inList codes }
        val codeOf = versions.associate { it.id to it.code }
        val facilities = FacilityMedicineTable.list { FacilityMedicineTable.medicineMasterId inList codeOf.keys }
        val usable = facilities.sortedBy { it.id }.groupBy { codeOf.getValue(it.medicineMasterId) }
            .mapValues { (_, all) -> (all.firstOrNull { date in Period(it.validFrom, it.validTo) } ?: all.last()).name }
        return versions.named(date, { it.code }, { it.name }, { Period(it.validFrom, it.validTo) }) + usable
    }

    private fun ids(keys: List<String>) = keys.mapNotNull { it.toLongOrNull() }

    private fun <R> List<R>.named(date: LocalDate, code: (R) -> String, name: (R) -> String, period: (R) -> Period): Map<String, String> =
        groupBy(code).mapValues { (_, versions) -> name(versions.firstOrNull { date in period(it) } ?: versions.maxBy { period(it).from ?: LocalDate.MIN }) }
}
