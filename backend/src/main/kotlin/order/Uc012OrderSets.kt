package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.generator.annotations.GraphQLName
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import com.sunlightjetrans.kurasecon.medi.common.VersionedMaster
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.DiseaseMasterTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import tools.jackson.databind.JsonNode
import tools.jackson.module.kotlin.jacksonObjectMapper

data class OrderSetItemInput(
    val itemKind: OrderSetItemItemKind,
    @GraphQLDescription(
        "記録は文章、ほかは JSON。算定項目と傷病名は {\"procedureCode\":\"…\"}、{\"diseaseCode\":\"…\"} など。" +
            "オーダーは {\"type\":\"処方\",\"input\":{そのオーダーの入力}}",
    ) val content: String,
)

data class OrderSetInput(
    val name: String,
    val kind: OrderSetKind,
    val orderSetFolderId: Long? = null,
    @GraphQLDescription("特定の患者だけに使うとき") val patientId: Long? = null,
    val accountingScope: OrderSetAccountingScope? = null,
    val validFrom: LocalDate? = null,
    val validTo: LocalDate? = null,
    val items: List<OrderSetItemInput>,
) {
    internal fun toRecord() = OrderSet(0, institutionId(), patientId, orderSetFolderId, name, kind, accountingScope, validFrom, validTo)
}

@GraphQLName("OrderSetItem")
@GraphQLDescription("セットの中の 1 項目。")
data class OrderSetItemView(
    val id: Long,
    @GraphQLDescription("セット") val orderSetId: Long,
    @GraphQLDescription("種類") val itemKind: OrderSetItemItemKind,
    @GraphQLDescription("内容") val content: String,
    @GraphQLDescription("順序") val sortOrder: Int,
    @GraphQLDescription("画面に出す名称（BR-273）") val displayName: String,
)

data class OrderSetWithItems(val orderSet: OrderSet, val items: List<OrderSetItemView>)
data class AbolishedCodeInSet(val orderSet: OrderSet, @GraphQLDescription("その日に使えないコード") val codes: List<String>)

/** セットの内容に書かれたコード */
object OrderSetContent {
    private val json = jacksonObjectMapper()
    private enum class Master(val isId: Boolean = false) { 診療行為, 医薬品, 器材, 病名, 検査項目(true), 施設薬剤(true), 用法(true), 保険外診療(true) }
    private val KEYS = mapOf(
        "procedureCode" to Master.診療行為, "medicineCode" to Master.医薬品, "equipmentCode" to Master.器材, "diseaseCode" to Master.病名,
        "labTestId" to Master.検査項目, "facilityMedicineId" to Master.施設薬剤, "dosageUsageId" to Master.用法, "nonInsuredServiceId" to Master.保険外診療,
    )

    fun parse(content: String): JsonNode =
        runCatching { json.readTree(content) }.getOrNull()?.takeIf { it.isObject } ?: reject("セットの内容が JSON の形になっていません")

    /** 内容に書かれたコードのうち、[date] に使えないもの。内容ごとに、渡した順で返す */
    fun invalidCodes(items: List<Pair<OrderSetItemItemKind, String>>, date: LocalDate): List<List<String>> {
        val found = items.map { (kind, content) ->
            mutableListOf<Pair<Master, String>>().also { if (kind != OrderSetItemItemKind.記録) collect(parse(content), it) }
        }
        val valid = found.flatten().groupBy({ it.first }, { it.second }).flatMap { (master, codes) -> validCodes(master, codes, date).map { master to it } }.toSet()
        return found.map { codes -> codes.filter { it !in valid }.map { (master, code) -> if (master.isId) "${master.name}の番号 $code" else code } }
    }

    fun kindOf(node: JsonNode): OrderKind? = node["type"]?.takeIf { it.isString }?.asString()?.let { name -> OrderKind.entries.firstOrNull { it.name == name } }

    /** BR-112：入院セットには、リハビリと食事を含まない */
    fun requireScope(kind: OrderSetKind, items: List<OrderSetItemInput>) {
        if (kind != OrderSetKind.入院オーダー) return
        val excluded = items.filter { it.itemKind == OrderSetItemItemKind.オーダー }.mapNotNull { kindOf(parse(it.content)) }.filter { it == OrderKind.リハビリ || it == OrderKind.食事 }
        if (excluded.isNotEmpty()) reject("入院のセットには、${excluded.distinct().joinToString("と")}を入れられません", "BR-112")
    }

    private fun collect(node: JsonNode, found: MutableList<Pair<Master, String>>) {
        if (node.isObject) node.properties().forEach { (key, value) ->
            val master = KEYS[key]
            if (master != null && (value.isString || (master.isId && value.isNumber))) found += master to value.asString() else collect(value, found)
        }
        if (node.isArray) node.forEach { collect(it, found) }
    }

    private fun validCodes(master: Master, codes: List<String>, date: LocalDate): Set<String> = when (master) {
        Master.診療行為 -> NationalMasterLookup.proceduresOn(codes, date).keys
        Master.医薬品 -> NationalMasterLookup.medicinesOn(codes, date).keys
        Master.器材 -> NationalMasterLookup.equipmentOn(codes, date).keys
        Master.病名 -> DiseaseMasterTable.list { DiseaseMasterTable.code inList codes.toSet() }.map { it.code }.toSet()
        Master.検査項目 -> validIds(LabTestMasterTable, codes) { it.isOrderable && date in Period(it.validFrom, it.validTo) }
        Master.施設薬剤 -> validIds(FacilityMedicineTable, codes) { date in Period(it.validFrom, it.validTo) }
        Master.用法 -> validIds(DosageUsageTable, codes) { date in Period(it.validFrom, it.validTo) }
        Master.保険外診療 -> validIds(NonInsuredServiceTable, codes) { date in Period(it.validFrom, it.validTo) }
    }
}

private fun <R : Any> validIds(table: RecordTable<R>, ids: List<String>, isValid: (R) -> Boolean): Set<String> =
    table.listByIds(ids.mapNotNull { it.toLongOrNull() }).filterValues(isValid).keys.map { it.toString() }.toSet()

val orderSetMaster = VersionedMaster(
    OrderSetTable, { it.name }, { Period(it.validFrom, it.validTo) }, { r, p -> r.copy(validFrom = p.from, validTo = p.to) },
    key = { listOf(it.name, it.kind, it.orderSetFolderId, it.patientId) },
    check = { check(it.accountingScope == null || it.kind == OrderSetKind.会計) { "使用範囲は、会計のセットにだけ設定してください" } },
)

object OrderSets {
    fun itemsOf(ids: List<Long>): Map<Long, List<OrderSetItem>> =
        OrderSetItemTable.list { OrderSetItemTable.orderSetId inList ids }.sortedBy { it.sortOrder }.groupBy { it.orderSetId }

    fun itemsOf(id: Long): List<OrderSetItem> = OrderSetItemTable.list { OrderSetItemTable.orderSetId eq id }.sortedBy { it.sortOrder }

    /** 項目に、画面に出す名称を付ける。いくつのセットでも、まとめて調べる */
    fun view(sets: List<Pair<OrderSet, List<OrderSetItem>>>, date: LocalDate): List<OrderSetWithItems> {
        val names = OrderSetNames.of(sets.flatMap { it.second }.map { it.itemKind to it.content }, date).iterator()
        return sets.map { (set, items) -> OrderSetWithItems(set, items.map { OrderSetItemView(it.id, it.orderSetId, it.itemKind, it.content, it.sortOrder, names.next()) }) }
    }

    /** その日に、この患者に使えるセット */
    fun usable(date: LocalDate, patientId: Long?): List<OrderSet> = of(patientId) { orderSetMaster.usableOn(date) }

    /** ほかの患者だけのセットを除く */
    fun of(patientId: Long?, sets: () -> List<OrderSet>): List<OrderSet> = sets().filter { it.patientId == null || it.patientId == patientId }
}

class OrderSetQuery : Query {
    @GraphQLDescription("UC-012：セットのフォルダ")
    fun orderSetFolders(): List<OrderSetFolder> = OrderSetFolderTable.listAll()

    @GraphQLDescription("UC-012：その日（省けば今日）に使えるセット。患者を渡すと、その患者だけのセットも返す。includesAll なら、終わったものと、これから始まるものも返す")
    fun orderSets(kind: OrderSetKind? = null, patientId: Long? = null, on: LocalDate? = null, includesAll: Boolean = false): List<OrderSetWithItems> {
        val date = on ?: AppClock.today()
        val sets = OrderSets.of(patientId) { orderSetMaster.list(date, includesAll) }.filter { kind == null || it.kind == kind }
        val items = OrderSets.itemsOf(sets.map { it.id })
        return OrderSets.view(sets.map { it to items[it.id].orEmpty() }, date)
    }

    @GraphQLDescription("UC-012 A1：その日（省けば今日）に使えないコードを含むセットを探す")
    fun orderSetsWithAbolishedCodes(on: LocalDate? = null): List<AbolishedCodeInSet> {
        val date = on ?: AppClock.today()
        val sets = orderSetMaster.usableOn(date).associateBy { it.id }
        val items = OrderSets.itemsOf(sets.keys.toList()).values.flatten()
        val codes = items.zip(OrderSetContent.invalidCodes(items.map { it.itemKind to it.content }, date)).groupBy({ it.first.orderSetId }, { it.second })
        return sets.values.mapNotNull { set -> codes[set.id].orEmpty().flatten().distinct().takeIf { it.isNotEmpty() }?.let { AbolishedCodeInSet(set, it) } }
    }
}

class OrderSetMutation : Mutation {
    @GraphQLDescription("UC-012：セットのフォルダを作る。階層を分けられる")
    fun registerOrderSetFolder(name: String, parentFolderId: Long? = null): OrderSetFolder {
        if (name.isBlank()) reject("フォルダの名称を入力してください")
        parentFolderId?.let(OrderSetFolderTable::get)
        return OrderSetFolderTable.add(OrderSetFolder(0, institutionId(), parentFolderId, name))
    }

    @GraphQLDescription("UC-012：セットを登録する")
    fun registerOrderSet(input: OrderSetInput): OrderSetWithItems {
        checkInput(input, input.validFrom)
        return withItems(orderSetMaster.register(input.toRecord()), input)
    }

    @GraphQLDescription("UC-012 BR-021：使用中のセットを変える。複製して新しいセットを作り、古いものは適用日の前日で終わる")
    fun changeOrderSet(id: Long, effectiveFrom: LocalDate, input: OrderSetInput): OrderSetWithItems {
        checkInput(input, effectiveFrom)
        return withItems(orderSetMaster.change(id, effectiveFrom, input.toRecord()), input)
    }

    @GraphQLDescription("UC-012：まだ使い始めていないセットを直す。使用中のセットは直せない（BR-021）")
    fun updateOrderSet(id: Long, input: OrderSetInput): OrderSetWithItems {
        val old = OrderSetTable.lock(id)
        if (old.validFrom == null || old.validFrom <= AppClock.today()) {
            reject("使用中のセットは直接変えられません。複製して新しいセットを作ってください", "BR-021")
        }
        checkInput(input, input.validFrom)
        OrderSets.itemsOf(id).forEach { OrderSetItemTable.remove(it.id) }
        return withItems(OrderSetTable.save(input.toRecord().copy(id = id)), input)
    }

    @GraphQLDescription("UC-012：セットの使用を終える。終了日までは使える")
    fun endOrderSet(id: Long, lastDay: LocalDate): OrderSet = orderSetMaster.end(id, lastDay)

    private fun checkInput(input: OrderSetInput, from: LocalDate?) {
        input.orderSetFolderId?.let(OrderSetFolderTable::get)
        input.patientId?.let(PatientTable::get)
        OrderSetContent.requireScope(input.kind, input.items)
        val date = from ?: AppClock.today()
        validate {
            check(input.items.isNotEmpty()) { "セットの内容を 1 件以上入力してください" }
            check(input.items.none { it.content.isBlank() }) { "内容が空の項目があります" }
            OrderSetContent.invalidCodes(input.items.map { it.itemKind to it.content }, date).flatten().distinct()
                .forEach { add("$date に使えないコードがあります：$it") }
        }
        validate { OrderSetApplication.check(input.items, date, this) }
    }

    private fun withItems(set: OrderSet, input: OrderSetInput): OrderSetWithItems {
        val items = input.items.mapIndexed { i, item -> OrderSetItemTable.add(OrderSetItem(0, set.id, item.itemKind, item.content, i + 1)) }
        return OrderSets.view(listOf(set to items), set.validFrom ?: AppClock.today()).single()
    }
}
