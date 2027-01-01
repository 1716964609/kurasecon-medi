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
)

@GraphQLDescription("実施した処置、指導、器材など。開始日が実施日になる")
data class AccountingRequestInput(val items: List<AccountingRequestItemInput>) : OrderInput {
    override fun checkContent(date: LocalDate, problems: Problems) {
        content(date, problems)
    }

    private fun content(date: LocalDate, problems: Problems): List<AccountingRequestItem?> {
        problems.check(items.isNotEmpty()) { "項目を一つ以上選んでください" }
        val found = AccountingRequests.resolve(items, date)
        items.zip(found).forEach { (input, item) ->
            problems.check(item != null) { "$date に使えない項目があります：${AccountingRequests.keyOf(input) ?: "項目を一つ選んでください"}" }
            problems.check(input.quantity.signum() > 0 && input.quantity.stripTrailingZeros().scale() <= 2) { "数量は 0 より大きく、小数 2 桁までにしてください" }
        }
        return found
    }

    override fun plan(context: OrderContext, problems: Problems): OrderPlan {
        problems.check(context.date != null, "BR-109") { "実施した日を入力してください" }
        problems.check(context.masterDate <= AppClock.today(), "BR-109") { "まだ来ていない日の実施は登録できません" }
        val found = content(context.masterDate, problems)
        return OrderPlan(OrderKind.会計依頼, context.date) { orderId -> AccountingRequestItemTable.addAll(found.map { it!!.copy(orderId = orderId) }) }
    }
}

data class AccountingRequestItemView(
    val item: AccountingRequestItem,
    val name: String,
    @GraphQLDescription("国のマスターのコード。保険外診療では空") val code: String?,
)

data class AccountingRequestContent(val items: List<AccountingRequestItemView>) : OrderContent

@GraphQLDescription("会計依頼で選べる項目。種類ごとに 50 件まで")
data class AccountingItemSearch(
    val procedures: List<MedicalProcedureMaster>, val medicines: List<UsableMedicine>, val equipment: List<EquipmentMaster>, val nonInsuredServices: List<NonInsuredService>,
    @GraphQLDescription("当てはまる診療行為の数。procedures より多ければ、画面が「ほかに○件」と示す") val totalProcedures: Int,
)

@GraphQLDescription("セットの中の会計項目。そのまま会計依頼の入力に使える")
data class AccountingSetItem(
    val procedureCode: String?, val facilityMedicineId: Long?, val medicineCode: String?, val equipmentCode: String?, val nonInsuredServiceId: Long?,
    val quantity: BigDecimal, val note: String?, @GraphQLDescription("その日に使えないか") val isUnusable: Boolean,
)

object AccountingRequests {
    private const val MAX_FOUND = 50
    private val json = jacksonMapperBuilder().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build()

    fun parse(content: String): AccountingRequestItemInput =
        runCatching { json.readValue<AccountingRequestItemInput>(content) }.getOrNull() ?: reject("セットの会計項目の内容が正しくありません")

    fun keyOf(input: AccountingRequestItemInput): String? =
        listOfNotNull(input.procedureCode, input.medicineCode, input.equipmentCode, input.facilityMedicineId?.toString(), input.nonInsuredServiceId?.toString()).singleOrNull()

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
                input.nonInsuredServiceId?.let(services::get)?.id, input.quantity, input.note?.ifBlank { null },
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
        return inputs.zip(resolve(inputs, date)).map { (input, found) ->
            AccountingSetItem(input.procedureCode, input.facilityMedicineId, input.medicineCode, input.equipmentCode, input.nonInsuredServiceId, input.quantity, input.note, found == null)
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
        return orderIds.associateWith { AccountingRequestContent(byOrder[it].orEmpty()) }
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

    @GraphQLDescription("UC-043 A1：セットの中の会計項目")
    fun accountingItemsOfSet(orderSetId: Long, on: LocalDate? = null): List<AccountingSetItem> = AccountingRequests.itemsOfSet(orderSetId, on ?: AppClock.today())
}

class AccountingRequestMutation : Mutation {
    @GraphQLDescription("UC-043：実施した処置、指導、器材などを会計に依頼する。職員が登録したものは、医師が承認した後に会計に入る")
    fun requestAccounting(header: OrderHeaderInput, input: AccountingRequestInput): OrderView = OrderViews.of(Orders.place(header, input))
}
