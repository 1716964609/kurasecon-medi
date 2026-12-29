package com.sunlightjetrans.henrypoc.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.henrypoc.common.AppClock
import com.sunlightjetrans.henrypoc.common.Period
import com.sunlightjetrans.henrypoc.common.VersionedMaster
import com.sunlightjetrans.henrypoc.common.institutionId
import com.sunlightjetrans.henrypoc.common.reject
import com.sunlightjetrans.henrypoc.common.validate
import com.sunlightjetrans.henrypoc.karte.DiseaseMasterTable
import com.sunlightjetrans.henrypoc.karte.PatientTable
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.eq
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

data class OrderSetWithItems(val orderSet: OrderSet, val items: List<OrderSetItem>)
data class AbolishedCodeInSet(val orderSet: OrderSet, @GraphQLDescription("その日に使えないコード") val codes: List<String>)

/** セットの内容に書かれたコード */
object OrderSetContent {
    private val json = jacksonObjectMapper()
    private enum class Master { 診療行為, 医薬品, 器材, 病名 }
    private val KEYS = mapOf(
        "procedureCode" to Master.診療行為, "medicineCode" to Master.医薬品, "equipmentCode" to Master.器材, "diseaseCode" to Master.病名,
    )

    fun parse(content: String): JsonNode =
        runCatching { json.readTree(content) }.getOrNull()?.takeIf { it.isObject } ?: reject("セットの内容が JSON の形になっていない")

    /** [date] に使えないコード */
    fun invalidCodes(kind: OrderSetItemItemKind, content: String, date: LocalDate): List<String> {
        if (kind == OrderSetItemItemKind.記録) return emptyList()
        val found = mutableListOf<Pair<Master, String>>()
        collect(parse(content), found)
        return found.filterNot { (master, code) -> isValid(master, code, date) }.map { it.second }
    }

    private fun collect(node: JsonNode, found: MutableList<Pair<Master, String>>) {
        if (node.isObject) node.properties().forEach { (key, value) ->
            val master = KEYS[key]
            if (master != null && value.isString) found += master to value.asString() else collect(value, found)
        }
        if (node.isArray) node.forEach { collect(it, found) }
    }

    private fun isValid(master: Master, code: String, date: LocalDate) = when (master) {
        Master.診療行為 -> NationalMasterLookup.procedureOn(code, date) != null
        Master.医薬品 -> NationalMasterLookup.medicineOn(code, date) != null
        Master.器材 -> NationalMasterLookup.equipmentOn(code, date) != null
        Master.病名 -> DiseaseMasterTable.list { DiseaseMasterTable.code eq code }.isNotEmpty()
    }
}

val orderSetMaster = VersionedMaster(
    OrderSetTable, { it.name }, { Period(it.validFrom, it.validTo) }, { r, p -> r.copy(validFrom = p.from, validTo = p.to) },
    key = { listOf(it.name, it.kind, it.orderSetFolderId, it.patientId) },
    check = { check(it.accountingScope == null || it.kind == OrderSetKind.会計) { "使用範囲は、会計のセットにだけ設定する" } },
)

object OrderSets {
    fun itemsOf(id: Long): List<OrderSetItem> = OrderSetItemTable.list { OrderSetItemTable.orderSetId eq id }.sortedBy { it.sortOrder }

    /** その日に、この患者に使えるセット */
    fun usable(date: LocalDate, patientId: Long?): List<OrderSet> =
        orderSetMaster.usableOn(date).filter { it.patientId == null || it.patientId == patientId }
}

class OrderSetQuery : Query {
    @GraphQLDescription("UC-012：セットのフォルダ")
    fun orderSetFolders(): List<OrderSetFolder> = OrderSetFolderTable.listAll()

    @GraphQLDescription("UC-012：その日（省けば今日）に使えるセット。患者を渡すと、その患者だけのセットも返す")
    fun orderSets(kind: OrderSetKind? = null, patientId: Long? = null, on: LocalDate? = null): List<OrderSetWithItems> =
        OrderSets.usable(on ?: AppClock.today(), patientId).filter { kind == null || it.kind == kind }
            .map { OrderSetWithItems(it, OrderSets.itemsOf(it.id)) }

    @GraphQLDescription("UC-012 A1：その日（省けば今日）に使えないコードを含むセットを探す")
    fun orderSetsWithAbolishedCodes(on: LocalDate? = null): List<AbolishedCodeInSet> {
        val date = on ?: AppClock.today()
        return orderSetMaster.usableOn(date).mapNotNull { set ->
            val codes = OrderSets.itemsOf(set.id).flatMap { OrderSetContent.invalidCodes(it.itemKind, it.content, date) }.distinct()
            if (codes.isEmpty()) null else AbolishedCodeInSet(set, codes)
        }
    }
}

class OrderSetMutation : Mutation {
    @GraphQLDescription("UC-012：セットのフォルダを作る。階層を分けられる")
    fun registerOrderSetFolder(name: String, parentFolderId: Long? = null): OrderSetFolder {
        if (name.isBlank()) reject("フォルダの名称を入力する")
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
            reject("使用中のセットは直接変えられない。複製して新しいセットを作る", "BR-021")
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
        val date = from ?: AppClock.today()
        validate {
            check(input.items.isNotEmpty()) { "セットの内容を 1 件以上入力する" }
            check(input.items.none { it.content.isBlank() }) { "内容が空の項目がある" }
            input.items.flatMap { OrderSetContent.invalidCodes(it.itemKind, it.content, date) }.distinct()
                .forEach { add("$date に使えないコード：$it") }
        }
    }

    private fun withItems(set: OrderSet, input: OrderSetInput) = OrderSetWithItems(
        set, input.items.mapIndexed { i, item -> OrderSetItemTable.add(OrderSetItem(0, set.id, item.itemKind, item.content, i + 1)) },
    )
}
