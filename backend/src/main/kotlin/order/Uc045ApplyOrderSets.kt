package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.karte.ClinicalDocument
import com.sunlightjetrans.kurasecon.medi.karte.DiseaseInput
import com.sunlightjetrans.kurasecon.medi.karte.DiseaseModifierInput
import com.sunlightjetrans.kurasecon.medi.karte.DiseaseView
import com.sunlightjetrans.kurasecon.medi.karte.Diseases
import com.sunlightjetrans.kurasecon.medi.karte.InpatientRecordInput
import com.sunlightjetrans.kurasecon.medi.karte.InpatientRecords
import com.sunlightjetrans.kurasecon.medi.karte.OutpatientRecords
import com.sunlightjetrans.kurasecon.medi.karte.PatientDiseaseScope
import java.time.LocalDate
import kotlin.reflect.KClass
import tools.jackson.databind.JsonNode
import tools.jackson.databind.node.ObjectNode
import tools.jackson.module.kotlin.jacksonObjectMapper

@GraphQLDescription("展開したセットの 1 項目")
data class ExpandedSetItem(
    val itemKind: OrderSetItemItemKind,
    val content: String,
    @GraphQLDescription("開始日に使えないコード。新しい項目に替えてから登録する（A2）") val unusableCodes: List<String>,
    @GraphQLDescription("画面に出す名称（BR-273）") val displayName: String,
)

data class ExpandedOrderSet(val orderSet: OrderSet, val items: List<ExpandedSetItem>)

data class AppliedOrderSet(val records: List<ClinicalDocument>, val diseases: List<DiseaseView>, val orders: List<OrderView>)

/** セットの傷病名の内容 */
private data class SetDisease(val diseaseCode: String, val modifiers: List<DiseaseModifierInput> = emptyList(), val isMain: Boolean = false, val isSuspected: Boolean = false)

object OrderSetApplication {
    private val json = jacksonObjectMapper()

    fun expand(orderSetId: Long, startDate: LocalDate, patientId: Long?): ExpandedOrderSet {
        val set = usable(orderSetId, startDate, patientId)
        val items = OrderSets.itemsOf(orderSetId)
        val unusable = OrderSetContent.invalidCodes(items.map { it.itemKind to it.content }, startDate)
        val names = OrderSetNames.of(items.map { it.itemKind to it.content }, startDate)
        return ExpandedOrderSet(set, items.indices.map { i -> ExpandedSetItem(items[i].itemKind, items[i].content, unusable[i], names[i]) })
    }

    private fun usable(orderSetId: Long, date: LocalDate, patientId: Long?): OrderSet {
        val set = OrderSetTable.get(orderSetId)
        if ((set.validFrom != null && date < set.validFrom) || (set.validTo != null && date > set.validTo)) reject("$date に使えないセットです")
        if (set.patientId != null && set.patientId != patientId) reject("ほかの患者のセットです")
        return set
    }

    /** すべてを一つのトランザクションで登録する。一つでも断られたら、何も残らない */
    fun apply(orderSetId: Long, header: OrderHeaderInput, items: List<OrderSetItemInput>, clinicalDocumentTypeId: Long?): AppliedOrderSet {
        val context = Orders.contextOf(header, acceptsPlannedStay = false)
        val date = context.date ?: reject("セットの開始日を入力してください")
        val set = usable(orderSetId, date, context.patient.id)
        if (items.isEmpty()) reject("登録する項目がありません")
        val unusable = OrderSetContent.invalidCodes(items.map { it.itemKind to it.content }, date).flatten().distinct()
        if (unusable.isNotEmpty()) reject("$date に使えないコードがあります。新しい項目に替えてください：${unusable.joinToString("、")}")
        OrderSetContent.requireScope(set.kind, items)
        val byKind = items.groupBy({ it.itemKind }) { it.content }
        val diseases = byKind[OrderSetItemItemKind.傷病名].orEmpty().map { content ->
            val disease = read(content, SetDisease::class)
            val scope = if (context.session != null) PatientDiseaseScope.外来 else PatientDiseaseScope.入院
            Diseases.register(context.patient.id, DiseaseInput(disease.diseaseCode, disease.modifiers, date, disease.isMain, disease.isSuspected, scope), context.doctor.id)
        }
        val records = byKind[OrderSetItemItemKind.記録].orEmpty().let { contents ->
            when {
                contents.isEmpty() -> emptyList()
                context.session != null -> listOf(OutpatientRecords.append(OutpatientRecords.editable(context.session.id), contents.joinToString("\n"), null))
                else -> {
                    val type = clinicalDocumentTypeId ?: reject("入院記録の分類を選んでください")
                    contents.map { InpatientRecords.add(context.hospitalization!!, InpatientRecordInput(type, it)) }
                }
            }
        }
        val requested = byKind[OrderSetItemItemKind.算定項目]?.map(AccountingRequests::parse)?.let(::AccountingRequestInput)
        val inputs = byKind[OrderSetItemItemKind.オーダー].orEmpty().map(::orderInput) + listOfNotNull(requested)
        val orders = inputs.map { Orders.place(header.copy(startDate = date), it) }
        return AppliedOrderSet(records, Diseases.view(diseases), OrderViews.of(orders))
    }

    /** {"type":"処方","input":{そのオーダーの入力}} */
    private fun orderInput(content: String): OrderInput = orderInput(content) { _, input -> input }

    private fun orderInput(content: String, complete: (OrderKind, JsonNode) -> JsonNode): OrderInput {
        val node = OrderSetContent.parse(content)
        val input = node["input"]?.takeIf { it.isObject } ?: reject("セットのオーダーに内容がありません")
        val kind = OrderSetContent.kindOf(node) ?: reject("セットのオーダーの種類が正しくありません")
        return read(complete(kind, input), kind.inputType())
    }

    /** BR-278：セットを登録するときの検査。患者を選んでから決まることは調べない */
    fun check(items: List<OrderSetItemInput>, date: LocalDate, problems: Problems) {
        for (item in items.filter { it.itemKind == OrderSetItemItemKind.オーダー }) {
            val kind = OrderSetContent.kindOf(OrderSetContent.parse(item.content))
            check("オーダー（${kind ?: "種類の誤り"}）", orderInput(item.content) { type, input -> withPatientFields(type, input, date) }, date, problems)
        }
        val requested = items.filter { it.itemKind == OrderSetItemItemKind.算定項目 }.map { AccountingRequests.parse(it.content) }
        if (requested.isNotEmpty()) check("算定項目", AccountingRequestInput(requested), date, problems)
    }

    private fun check(label: String, input: OrderInput, date: LocalDate, problems: Problems) =
        Problems().also { input.checkContent(date, it) }.forEachReason { reason, rule -> problems.add("$label：$reason", rule) }

    /** 患者ごとに違うので、セットに書いてなくてもよい必須の項目。形を確かめるためだけに、仮の値を入れる */
    private fun withPatientFields(kind: OrderKind, input: JsonNode, date: LocalDate): JsonNode {
        val fields = when (kind) {
            OrderKind.リハビリ -> mapOf("patientDiseaseId" to "0", "startDateForLimit" to "$date", "startReason" to RehabilitationOrderDetailStartReason.entries.first().name)
            OrderKind.輸血 -> mapOf("scheduledTime" to "00:00", "isBloodTypeConfirmed" to "false")
            else -> return input
        }
        return (input.deepCopy() as ObjectNode).also { copy -> fields.filterKeys { copy[it] == null || copy[it].isNull }.forEach { (name, value) -> copy.put(name, value) } }
    }

    private fun OrderKind.inputType(): KClass<out OrderInput> = when (this) {
        OrderKind.処方 -> PrescriptionInput::class
        OrderKind.注射 -> InjectionInput::class
        OrderKind.検体検査 -> LabTestOrderInput::class
        OrderKind.生体検査 -> PhysiologicalOrderInput::class
        OrderKind.照射 -> ImagingOrderInput::class
        OrderKind.リハビリ -> RehabilitationInput::class
        OrderKind.食事 -> MealOrderInput::class
        OrderKind.会計依頼 -> AccountingRequestInput::class
        OrderKind.輸血 -> TransfusionInput::class
    }

    private fun <T : Any> read(content: String, type: KClass<T>): T = read(OrderSetContent.parse(content), type)

    private fun <T : Any> read(node: JsonNode, type: KClass<T>): T =
        runCatching { json.treeToValue(node, type.java) }.getOrNull() ?: reject("セットの内容が、入力の形に合っていません")
}

class ApplyOrderSetQuery : Query {
    @GraphQLDescription("UC-045：セットを展開する。開始日に使えないコードも示す（A2）")
    fun expandOrderSet(orderSetId: Long, startDate: LocalDate? = null, patientId: Long? = null): ExpandedOrderSet =
        OrderSetApplication.expand(orderSetId, startDate ?: AppClock.today(), patientId)
}

class ApplyOrderSetMutation : Mutation {
    @GraphQLDescription("UC-045：展開して直した内容を、まとめて登録する。外来の記録には編集ロックが必要。入院の記録には分類を選ぶ")
    fun applyOrderSet(orderSetId: Long, header: OrderHeaderInput, items: List<OrderSetItemInput>, clinicalDocumentTypeId: Long? = null): AppliedOrderSet =
        OrderSetApplication.apply(orderSetId, header, items, clinicalDocumentTypeId)
}
