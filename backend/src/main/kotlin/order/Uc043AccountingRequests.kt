package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.contains
import com.sunlightjetrans.kurasecon.medi.common.isValidOn
import com.sunlightjetrans.kurasecon.medi.common.reject
import java.math.BigDecimal
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import tools.jackson.databind.DeserializationFeature
import tools.jackson.module.kotlin.jacksonMapperBuilder
import tools.jackson.module.kotlin.readValue

@GraphQLDescription("実施した項目。診療行為、医薬品、器材、保険外診療のうち、一つだけを入れる")
data class AccountingRequestItemInput(
    val procedureCode: String? = null,
    val facilityMedicineId: Long? = null,
    @GraphQLDescription("国のマスターのコード。セットで使う") val medicineCode: String? = null,
    val equipmentCode: String? = null,
    val nonInsuredServiceId: Long? = null,
    val quantity: BigDecimal = BigDecimal.ONE,
    @GraphQLDescription("補足") val note: String? = null,
    @GraphQLDescription("区分番号（例：J000）。診療行為のコードの代わりに入れると、values で項目を選ぶ。決まらなければ、会計の画面で選ぶように知らせる（BR-527）") val sectionCode: String? = null,
    @GraphQLDescription("項目を選ぶための値。名前と選べる値は procedureChoices で分かる") val values: List<ChoiceValueInput> = emptyList(),
    @GraphQLDescription("実施した時間（分）。麻酔などの、時間で増える加算を計算する。麻酔の区分を途中で変えたら、区分ごとに 1 項目ずつ入れる（BR-528）") val minutes: Int? = null,
) {
    internal val valueMap: Map<String, String> get() = values.associate { it.name.trim() to it.value.trim() }
}

@GraphQLDescription("実施した処置、指導、器材など。開始日が実施日になる")
data class AccountingRequestInput(val items: List<AccountingRequestItemInput>) : OrderInput {
    override fun checkContent(date: LocalDate, problems: Problems) {
        content(date, problems, null)
    }

    private fun content(date: LocalDate, problems: Problems, context: OrderContext?): List<RequestedItem?> {
        problems.check(items.isNotEmpty()) { "項目を一つ以上選んでください" }
        val setting = context?.let { if (it.session != null) MedicalProcedureMasterSetting.外来 else MedicalProcedureMasterSetting.入院 }
        val found = AccountingRequests.request(items, date, context?.patient?.birthDate, setting, problems)
        items.zip(found).forEach { (input, item) ->
            problems.check(item != null) { "$date に使えない項目があります：${AccountingRequests.keyOf(input) ?: "項目を一つ選んでください"}" }
            problems.check(input.quantity.signum() > 0 && input.quantity.stripTrailingZeros().scale() <= 2) { "数量は 0 より大きく、小数 2 桁までにしてください" }
            problems.check(input.minutes == null || input.minutes in 1..MAX_MINUTES && (input.procedureCode != null || input.sectionCode != null), "BR-528") { "実施した時間は、診療行為にだけ、1 分から $MAX_MINUTES 分までで入力してください" }
        }
        return found
    }

    private companion object {
        const val MAX_MINUTES = 2880
    }

    override fun plan(context: OrderContext, problems: Problems): OrderPlan {
        problems.check(context.date != null, "BR-109") { "実施した日を入力してください" }
        problems.check(context.masterDate <= AppClock.today(), "BR-109") { "まだ来ていない日の実施は登録できません" }
        val found = content(context.masterDate, problems, context)
        return OrderPlan(OrderKind.会計依頼, context.date) { orderId ->
            AccountingRequestItemTable.addAll(found.mapNotNull { it!!.item?.copy(orderId = orderId) })
            AccountingRequestChoiceTable.addAll(found.mapNotNull { it!!.choice?.copy(orderId = orderId) })
        }
    }
}

data class AccountingRequestItemView(
    val item: AccountingRequestItem,
    val name: String,
    @GraphQLDescription("国のマスターのコード。保険外診療では空") val code: String?,
)

data class AccountingRequestContent(
    val items: List<AccountingRequestItemView>,
    @GraphQLDescription("値が足りず、診療行為が一つに決まっていないもの。点数には入らない（BR-527）") val undecided: List<AccountingRequestChoice> = emptyList(),
) : OrderContent

/** 登録する 1 項目。診療行為が決まらなければ [choice] */
internal class RequestedItem(val item: AccountingRequestItem?, val choice: AccountingRequestChoice? = null)

@GraphQLDescription("会計依頼で選べる項目。種類ごとに 50 件まで")
data class AccountingItemSearch(
    val procedures: List<MedicalProcedureMaster>, val medicines: List<UsableMedicine>, val equipment: List<EquipmentMaster>, val nonInsuredServices: List<NonInsuredService>,
    @GraphQLDescription("当てはまる診療行為の数。procedures より多ければ、画面が「ほかに○件」と示す") val totalProcedures: Int,
)

@GraphQLDescription("セットの中の会計項目。そのまま会計依頼の入力に使える")
data class AccountingSetItem(
    val procedureCode: String?, val facilityMedicineId: Long?, val medicineCode: String?, val equipmentCode: String?, val nonInsuredServiceId: Long?,
    val quantity: BigDecimal, val note: String?, @GraphQLDescription("その日に使えないか") val isUnusable: Boolean,
    @GraphQLDescription("区分番号。会計依頼で、値を入れて項目を選ぶ") val sectionCode: String? = null,
)

object AccountingRequests {
    private const val MAX_FOUND = 50
    private val json = jacksonMapperBuilder().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build()

    fun parse(content: String): AccountingRequestItemInput =
        runCatching { json.readValue<AccountingRequestItemInput>(content) }.getOrNull() ?: reject("セットの会計項目の内容が正しくありません")

    fun keyOf(input: AccountingRequestItemInput): String? =
        listOfNotNull(input.procedureCode, input.medicineCode, input.equipmentCode, input.facilityMedicineId?.toString(), input.nonInsuredServiceId?.toString(), input.sectionCode).singleOrNull()

    /** 区分番号で頼んだものは、値で項目を選ぶ。[birthDate] と [setting] は、患者が決まっているときだけ渡す */
    internal fun request(inputs: List<AccountingRequestItemInput>, date: LocalDate, birthDate: LocalDate?, setting: MedicalProcedureMasterSetting?, problems: Problems): List<RequestedItem?> {
        val candidates = ProcedureChoices.candidates(inputs.mapNotNull { it.sectionCode }, date, birthDate, setting)
        return inputs.zip(resolve(inputs, date)).map { (input, found) ->
            if (input.sectionCode == null) {
                problems.check(input.values.isEmpty(), "BR-527") { "項目を選ぶ値は、区分番号と一緒に入れてください" }
                return@map found?.let { RequestedItem(it) }
            }
            if (keyOf(input) == null) return@map null
            val procedures = candidates[input.sectionCode] ?: return@map null
            val (values, note) = input.valueMap to input.note?.ifBlank { null }
            val known = ProcedureChoices.listOf(input.sectionCode, procedures).values.associateBy { it.name }
            for ((name, value) in values) problems.check(known[name]?.accepts(value) != false && (name in known || procedures.size == 1), "BR-527") { "「${input.sectionCode}」を選ぶ値として使えません：$name=$value" }
            val chosen = ProcedureChoices.choose(procedures, values)
            if (chosen != null) {
                val described = listOfNotNull(ProcedureChoices.describe(values).ifEmpty { null }, note).joinToString("　").ifEmpty { null }
                RequestedItem(AccountingRequestItem(0, 0, chosen.id, quantity = input.quantity, note = described, minutes = input.minutes))
            } else RequestedItem(null, AccountingRequestChoice(0, 0, input.sectionCode, ProcedureChoices.nameOf(procedures), ProcedureChoices.encode(values), input.quantity, listOfNotNull(input.minutes?.let { "実施時間 $it 分" }, note).joinToString("　").ifEmpty { null }))
        }
    }

    /** まとめて調べる。使えない項目は null */
    fun resolve(inputs: List<AccountingRequestItemInput>, date: LocalDate): List<AccountingRequestItem?> {
        val procedures = NationalMasterLookup.proceduresOn(inputs.mapNotNull { it.procedureCode }, date)
        val equipment = NationalMasterLookup.equipmentOn(inputs.mapNotNull { it.equipmentCode }, date)
        val services = NonInsuredServiceTable.listByIds(inputs.mapNotNull { it.nonInsuredServiceId }).filterValues { date in Period(it.validFrom, it.validTo) }
        val medicineInputs = inputs.associateWith { RpItemInput(it.facilityMedicineId, it.medicineCode, dose = BigDecimal.ONE) }.filterKeys { it.facilityMedicineId != null || it.medicineCode != null }
        val medicines = OrderRps.resolve(Problems(), medicineInputs.values.toList(), date)
        return inputs.map { input ->
            if (keyOf(input) == null) return@map null
            val item = AccountingRequestItem(
                0, 0, input.procedureCode?.let(procedures::get)?.id, medicineInputs[input]?.let(medicines::get)?.facility?.id, input.equipmentCode?.let(equipment::get)?.id,
                input.nonInsuredServiceId?.let(services::get)?.id, input.quantity, input.note?.ifBlank { null }, input.minutes.takeIf { input.procedureCode != null },
            )
            item.takeIf { listOfNotNull(it.medicalProcedureMasterId, it.facilityMedicineId, it.equipmentMasterId, it.nonInsuredServiceId).size == 1 }
        }
    }

    fun search(keyword: String, date: LocalDate, found: FoundProcedures) = AccountingItemSearch(
        found.procedures,
        FacilityMedicines.usable(date, keyword).take(MAX_FOUND),
        EquipmentMasterTable.list(MAX_FOUND) { (EquipmentMasterTable.name contains keyword) and isValidOn(EquipmentMasterTable.validFrom, EquipmentMasterTable.validTo, date) },
        NonInsuredServiceTable.list(MAX_FOUND) { (NonInsuredServiceTable.name contains keyword) and isValidOn(NonInsuredServiceTable.validFrom, NonInsuredServiceTable.validTo, date) },
        found.total,
    )

    /** A1：セットの中の会計項目 */
    fun itemsOfSet(orderSetId: Long, date: LocalDate): List<AccountingSetItem> {
        val set = OrderSetTable.get(orderSetId)
        if (date !in Period(set.validFrom, set.validTo)) reject("$date に使えないセットです")
        val inputs = OrderSetItemTable.list { OrderSetItemTable.orderSetId eq orderSetId }.sortedBy { it.sortOrder }
            .filter { it.itemKind == OrderSetItemItemKind.算定項目 }.map { parse(it.content) }
        val sections = ProcedureChoices.candidates(inputs.mapNotNull { it.sectionCode }, date).keys
        return inputs.zip(resolve(inputs, date)).map { (input, found) ->
            AccountingSetItem(input.procedureCode, input.facilityMedicineId, input.medicineCode, input.equipmentCode, input.nonInsuredServiceId, input.quantity, input.note, found == null && (input.sectionCode == null || input.sectionCode !in sections), input.sectionCode)
        }
    }

    fun of(orderIds: List<Long>): Map<Long, AccountingRequestContent> {
        val items = AccountingRequestItemTable.list { AccountingRequestItemTable.orderId inList orderIds }
        val procedures = MedicalProcedureMasterTable.listByIds(items.mapNotNull { it.medicalProcedureMasterId })
        val facilities = FacilityMedicineTable.listByIds(items.mapNotNull { it.facilityMedicineId })
        val medicines = MedicineMasterTable.listByIds(facilities.values.map { it.medicineMasterId })
        val equipment = EquipmentMasterTable.listByIds(items.mapNotNull { it.equipmentMasterId })
        val services = NonInsuredServiceTable.listByIds(items.mapNotNull { it.nonInsuredServiceId })
        val byOrder = items.groupBy({ it.orderId }) { item ->
            val procedure = item.medicalProcedureMasterId?.let(procedures::getValue)
            val facility = item.facilityMedicineId?.let(facilities::getValue)
            val tool = item.equipmentMasterId?.let(equipment::getValue)
            AccountingRequestItemView(
                item, procedure?.name ?: facility?.name ?: tool?.name ?: services.getValue(item.nonInsuredServiceId!!).name,
                procedure?.code ?: facility?.let { medicines.getValue(it.medicineMasterId).code } ?: tool?.code,
            )
        }
        val undecided = AccountingRequestChoiceTable.list { AccountingRequestChoiceTable.orderId inList orderIds }.groupBy { it.orderId }
        return orderIds.associateWith { AccountingRequestContent(byOrder[it].orEmpty(), undecided[it].orEmpty()) }
    }
}

class AccountingRequestQuery(private val usage: ProcedureUsage) : Query {
    @GraphQLDescription("UC-043：診療行為、医薬品、器材、保険外診療を名称で探す。診療行為は、読み、区分番号、コードの先頭でも探せる（BR-513）")
    fun searchAccountingItems(
        keyword: String, on: LocalDate? = null,
        @GraphQLDescription("会計する患者が、入院か外来か。渡すと、もう一方だけの診療行為を除く") setting: MedicalProcedureMasterSetting? = null,
    ): AccountingItemSearch {
        if (keyword.isBlank()) reject("名称を入力してください")
        val date = on ?: AppClock.today()
        return AccountingRequests.search(keyword.trim(), date, ProcedureSearch.search(keyword, date, usage, setting))
    }

    @GraphQLDescription("UC-043：区分の中の項目と、項目を選ぶときに入れる値（BR-527）")
    fun procedureChoices(sectionCode: String, on: LocalDate? = null, setting: MedicalProcedureMasterSetting? = null): ProcedureChoiceList {
        val section = sectionCode.trim().uppercase()
        return ProcedureChoices.listOf(section, ProcedureChoices.candidates(listOf(section), on ?: AppClock.today(), setting = setting)[section] ?: reject("この日に使える項目がありません：$section"))
    }

    @GraphQLDescription("UC-043 A1：セットの中の会計項目")
    fun accountingItemsOfSet(orderSetId: Long, on: LocalDate? = null): List<AccountingSetItem> = AccountingRequests.itemsOfSet(orderSetId, on ?: AppClock.today())
}

class AccountingRequestMutation : Mutation {
    @GraphQLDescription("UC-043：実施した処置、指導、器材などを会計に依頼する。職員が登録したものは、医師が承認した後に会計に入る")
    fun requestAccounting(header: OrderHeaderInput, input: AccountingRequestInput): OrderView = OrderViews.of(Orders.place(header, input))
}
