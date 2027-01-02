package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.order.AgeLimit
import com.sunlightjetrans.kurasecon.medi.order.DepartmentReceptionStatus
import com.sunlightjetrans.kurasecon.medi.order.DepartmentReceptionTable
import com.sunlightjetrans.kurasecon.medi.order.FacilityMedicine
import com.sunlightjetrans.kurasecon.medi.order.FacilityMedicineBloodKind
import com.sunlightjetrans.kurasecon.medi.order.ImagingContent
import com.sunlightjetrans.kurasecon.medi.order.ImagingDevice
import com.sunlightjetrans.kurasecon.medi.order.ImagingDeviceMethod
import com.sunlightjetrans.kurasecon.medi.order.ImagingDeviceTable
import com.sunlightjetrans.kurasecon.medi.order.ImagingOption
import com.sunlightjetrans.kurasecon.medi.order.ImagingOptionTable
import com.sunlightjetrans.kurasecon.medi.order.ImagingOrderDetail
import com.sunlightjetrans.kurasecon.medi.order.ImagingOrders
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMaster
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import com.sunlightjetrans.kurasecon.medi.order.MedicineMasterTable
import com.sunlightjetrans.kurasecon.medi.order.Order
import com.sunlightjetrans.kurasecon.medi.order.OrderKind
import com.sunlightjetrans.kurasecon.medi.order.OrderStatus
import com.sunlightjetrans.kurasecon.medi.order.OrderTable
import com.sunlightjetrans.kurasecon.medi.order.OrderView
import com.sunlightjetrans.kurasecon.medi.order.TransfusionContent
import com.sunlightjetrans.kurasecon.medi.order.Transfusions
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.innerJoin
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.jdbc.selectAll

/** 部門で実施済みの照射 */
object PerformedImagings {
    /** オーダーごとの、実施した日 */
    fun datesOf(orderIds: Collection<Long>): Map<Long, LocalDate> = DepartmentReceptionTable.list {
        (DepartmentReceptionTable.orderId inList orderIds) and (DepartmentReceptionTable.status eq DepartmentReceptionStatus.実施済)
    }.mapNotNull { reception -> reception.performedAt?.let { reception.orderId to it.toJstDate() } }.toMap()
}

/** 撮影の加算の、年齢の区分 */
object ImagingAges {
    private val LIMITS = listOf("新生児" to "生後28日", "乳幼児" to "3歳", "幼児" to "6歳")
    val NAMES = LIMITS.map { it.first }

    fun nameOn(birthDate: LocalDate?, date: LocalDate): String? = if (birthDate == null) null else LIMITS.firstOrNull { (_, limit) -> AgeLimit.matches(birthDate, date, null, limit) }?.first
}

/**
 * 診療行為のコードを持たない、照射と輸血の費用（BR-265～268）。何を算定するかは、確定した版の ORDER_COST_RULE で決める。
 * 同じ日の同じ部位、同じ月の CT と MRI、続けて行った輸血は、ほかのオーダーと合わせて数えるので、患者の記録から読む
 */
class RuledCosts(private val catalog: MasterCatalog, private val date: LocalDate, private val patient: Patient, private val notations: Set<String>) {
    private class Rule(val record: OrderCostRule, val procedure: MedicalProcedureMaster) {
        val requirement = RuleRequirement.parse(record.requirement)
    }

    private val rules: List<Rule> by lazy {
        val records = catalog.revisionOn(date)?.let { OrderCostRules.of(it.id) }.orEmpty().filter { it.orderKind != OrderCostRuleOrderKind.リハビリ }.sortedBy { it.id }
        val masters = MedicalProcedureMasterTable.listByIds(records.mapNotNull { it.medicalProcedureMasterId })
        val current = catalog.proceduresOn(masters.values.map { it.code }, date)
        records.map { Rule(it, masters.getValue(it.medicalProcedureMasterId!!).let { old -> current[old.code] ?: old }) }
    }

    /** 当てはまる対応。同じ行為を、別の条件で二度は算定しない */
    private fun matching(kind: OrderCostRuleOrderKind, facts: Map<String, Set<String>>): List<Rule> = rules
        .filter { it.record.orderKind == kind && it.requirement.unmet(facts + (OrderCostConditions.FACILITY_STANDARD to notations)).isEmpty() }
        .distinctBy { Triple(it.procedure.code, it.record.role, it.record.quantityBasis) }

    private fun describe(facts: Map<String, Set<String>>) = facts.filterValues { it.isNotEmpty() }.entries.joinToString("、") { (name, values) -> "$name=${values.joinToString("・")}" }

    private fun item(rule: Rule, quantity: BigDecimal, ratePercent: Int? = null) =
        CalculationItem(0, 0, rule.procedure.id, quantity = quantity, isBroughtIn = false, origin = CalculationItemOrigin.取り込み, ratePercent = ratePercent)

    /** 項目を、診療識別ごとに一つの算定単位にする */
    private fun unitsOf(items: List<Pair<Rule, CalculationItem>>): List<UnitDraft> =
        items.groupBy { Categories.of(it.first.procedure.categoryCode) }.map { (category, all) -> UnitDraft(category, 1, all.map { it.second }) }

    fun of(views: List<OrderView>): Map<Long, OrderCost> = imagings(views.filter { it.content is ImagingContent }) + transfusions(views.filter { it.content is TransfusionContent })

    // ここから、照射（BR-266、BR-267）

    private class Imaging(val order: Order, val performedAt: OffsetDateTime, val detail: ImagingOrderDetail, val device: ImagingDevice, val part: ImagingOption) {
        val performedOn: LocalDate = performedAt.toJstDate()

        /** 同一の部位とみなす範囲。右と左の別々のオーダーは、別の部位とする */
        val partKey = listOf(performedOn, order.scope, part.partGroup ?: part.name, detail.laterality)
        val label get() = "照射のオーダー（${detail.modality}　${listOfNotNull(detail.bodyPart, detail.laterality).joinToString(" ")}）"
    }

    /** この患者の、[from] から [to] までに実施済みの照射。入院と外来、診療科を問わない。実施した順に並べる */
    private fun performed(from: LocalDate, to: LocalDate): List<Imaging> {
        val rows = DepartmentReceptionTable.innerJoin(OrderTable, { orderId }, { id }).selectAll().where {
            (OrderTable.patientId eq patient.id) and (OrderTable.kind eq OrderKind.照射) and (OrderTable.status inList APPROVED) and (DepartmentReceptionTable.status eq DepartmentReceptionStatus.実施済) and
                (DepartmentReceptionTable.performedAt greaterEq from.atJst()) and (DepartmentReceptionTable.performedAt less to.plusDays(1).atJst())
        }.map { OrderTable.read(it) to DepartmentReceptionTable.read(it).performedAt!! }
        val details = ImagingOrders.of(rows.map { it.first.id }).mapValues { it.value.detail }
        val devices = ImagingDeviceTable.listByIds(details.values.mapNotNull { it.imagingDeviceId }.distinct())
        val parts = ImagingOptionTable.listByIds(details.values.mapNotNull { it.bodyPartOptionId }.distinct())
        return rows.mapNotNull { (order, performedAt) ->
            val detail = details.getValue(order.id)
            Imaging(order, performedAt, detail, devices[detail.imagingDeviceId] ?: return@mapNotNull null, parts[detail.bodyPartOptionId] ?: return@mapNotNull null)
        }.sortedWith(compareBy({ it.performedAt }, { it.order.id }))
    }

    private fun imagings(views: List<OrderView>): Map<Long, OrderCost> {
        if (views.isEmpty()) return emptyMap()
        val dates = PerformedImagings.datesOf(views.map { it.order.id })
        val all = if (dates.isEmpty()) emptyList() else performed(dates.values.min().withDayOfMonth(1), dates.values.max())
        return views.associate { view ->
            val detail = (view.content as ImagingContent).detail
            val target = all.firstOrNull { it.order.id == view.order.id }
            view.order.id to when {
                target != null -> if (target.device.method.isTomography) tomography(target, all) else xray(target, all)
                view.order.id !in dates -> OrderCost(emptyList(), listOf("照射のオーダー（${detail.modality}　${detail.bodyPart}）に、部門の実施の記録がありません（BR-266）"))
                else -> OrderCost(emptyList(), emptyList(), missing = listOf("照射のオーダー（${detail.modality}　${detail.bodyPart}）は、装置と部位を一覧から選ぶ前のものなので、診療行為を決められません。算定する項目を手で追加してください"))
            }
        }
    }

    private fun factsOf(target: Imaging, group: List<Imaging>): Map<String, Set<String>> = mapOf(
        OrderCostConditions.METHOD to setOf(target.device.method.name),
        OrderCostConditions.PART_CLASS to setOfNotNull(target.part.diagnosisClass?.name),
        OrderCostConditions.DIGITAL to setOf(if (target.device.isDigital) "はい" else "いいえ"),
        OrderCostConditions.PERFORMANCE to setOfNotNull(target.device.performance),
        OrderCostConditions.CONTRAST to setOf(if (group.any { it.detail.contrastMedicineId != null }) "あり" else "なし"),
        OrderCostConditions.CONTRAST_METHOD to group.mapNotNull { it.detail.contrastMethod?.name }.toSet(),
        OrderCostConditions.AGE to setOfNotNull(ImagingAges.nameOn(patient.birthDate, target.performedOn)),
    )

    private fun notesOf(target: Imaging): List<String> = buildList {
        if (target.detail.contrastMedicineId != null) add("${target.label}：造影剤の薬剤料は、自動では付けません。確かめて足してください")
        val age = ImagingAges.nameOn(patient.birthDate, target.performedOn) ?: return@buildList
        if (rules.none { it.record.role == OrderCostRuleRole.年齢の加算 && it.requirement.valueOf(OrderCostConditions.METHOD).orEmpty().split("|").any { name -> name == target.device.method.name } }) add("${target.label}：$CHILD_AGE 歳未満の撮影の加算（$age）は、自動では付けません。確かめて足してください")
    }

    private fun missing(target: Imaging, facts: Map<String, Set<String>>) = OrderCost(
        emptyList(), emptyList(), missing = listOf("${target.label}に当てはまる診療行為がありません（${describe(facts)}）。算定する項目を手で追加してください"),
    )

    private fun xray(target: Imaging, all: List<Imaging>): OrderCost {
        // 透視は撮影ではないので、部位や枚数をまとめない
        val isFluoroscopy = target.device.method == ImagingDeviceMethod.透視
        val samePart = all.filter { it.partKey == target.partKey && !it.device.method.isTomography && it.device.method != ImagingDeviceMethod.透視 }
        val group = if (isFluoroscopy) listOf(target) else samePart.filter { it.device.method == target.device.method }
        val owner = group.first()
        if (owner !== target) return OrderCost(emptyList(), notesOf(target), listOf("${target.label}は、同じ日に同じ部位を同じ方法で撮った分に、枚数をまとめて算定します（BR-266）"))
        val facts = factsOf(target, group)
        val found = matching(OrderCostRuleOrderKind.照射, facts)
        if (found.isEmpty()) return missing(target, facts)
        val isFirstMethod = isFluoroscopy || samePart.first().device.method == target.device.method
        val images = BigDecimal(group.sumOf { it.detail.imageCount ?: 1 })
        val items = found.filter { isFirstMethod || it.record.role != OrderCostRuleRole.電子画像管理加算 }.map { rule ->
            val rate = SECOND_METHOD_PERCENT.takeIf { !isFirstMethod && rule.record.role == OrderCostRuleRole.写真診断 }
            rule to item(rule, if (rule.record.quantityBasis == OrderCostRuleQuantityBasis.枚数) images else BigDecimal.ONE, rate)
        }
        val infos = buildList {
            if (isFluoroscopy) add("${target.label}：撮影の時期を決めるためや、検査や処置の補助として行った透視は算定できません。確かめてください")
            if (!isFirstMethod) add("${target.label}：同じ部位の 2 種類目の撮影なので、写真診断を 100 分の $SECOND_METHOD_PERCENT にしています。前の写真診断の結果を見て撮ったときは、割合を外してください（BR-266）")
        }
        return OrderCost(unitsOf(items), notesOf(target), infos)
    }

    private fun tomography(target: Imaging, all: List<Imaging>): OrderCost {
        val required = target.device.facilityNotation
        if (required != null && required !in notations) {
            return OrderCost(emptyList(), emptyList(), missing = listOf("${target.label}：装置の性能「${target.device.performance}」の点数に必要な届出（$required）がないので、算定していません（BR-267）"))
        }
        val facts = factsOf(target, listOf(target))
        val found = matching(OrderCostRuleOrderKind.照射, facts)
        if (found.isEmpty()) return missing(target, facts)
        val isFirst = all.first { it.device.method.isTomography && it.performedOn.withDayOfMonth(1) == target.performedOn.withDayOfMonth(1) } === target
        val items = found.filter { isFirst || it.record.role != OrderCostRuleRole.コンピューター断層診断 }
            .map { it to item(it, BigDecimal.ONE, REPEATED_TOMOGRAPHY_PERCENT.takeIf { _ -> !isFirst && it.record.role == OrderCostRuleRole.撮影 }) }
        val isHead = target.detail.bodyPart.orEmpty().startsWith("頭")
        val infos = listOf("${target.label}：脳血管の造影では、造影剤使用加算を算定できません。そのときは外してください")
            .filter { _ -> isHead && target.device.method == ImagingDeviceMethod.MRI && found.any { it.record.role == OrderCostRuleRole.造影剤使用加算 } } + listOf("${target.label}：頭部の外傷で撮ったときは、年齢の加算を、頭部外傷撮影加算に替えてください")
            .filter { _ -> isHead && found.any { it.record.role == OrderCostRuleRole.年齢の加算 } }
        return OrderCost(unitsOf(items), notesOf(target), infos)
    }

    // ここから、輸血（BR-268）

    private class Transfusion(val order: Order, val content: TransfusionContent) {
        val kind: FacilityMedicineBloodKind? = content.medicine?.bloodKind
        val bags = content.bags ?: 0

        /** 保存血液輸血として数えるもの。血漿の製剤は注射の費用とする */
        val isStoredBlood = kind != null && kind != FacilityMedicineBloodKind.血漿
        val label get() = "輸血のオーダー（${content.detail.product}　${content.detail.units} 単位）"
        fun volume(perBag: (FacilityMedicine) -> Int?) = (content.medicine?.let(perBag) ?: 0) * bags
    }

    private fun transfusions(views: List<OrderView>): Map<Long, OrderCost> {
        if (views.isEmpty()) return emptyMap()
        val days = views.map { it.order.startDate ?: date }
        val orders = OrderTable.list {
            (OrderTable.patientId eq patient.id) and (OrderTable.kind eq OrderKind.輸血) and (OrderTable.status inList APPROVED) and
                (OrderTable.startDate greaterEq days.min().minusDays(SERIES_DAYS)) and (OrderTable.startDate lessEq days.max())
        }
        val contents = Transfusions.of(orders.map { it.id })
        val all = orders.map { Transfusion(it, contents.getValue(it.id)) }.sortedWith(compareBy({ it.order.startDate }, { it.content.detail.scheduledTime }, { it.order.id }))
        val masters = MedicineMasterTable.listByIds(all.mapNotNull { it.content.medicine?.medicineMasterId }.distinct())
        val current = catalog.medicinesOn(masters.values.map { it.code }, date)
        return views.associate { view ->
            val target = all.firstOrNull { it.order.id == view.order.id } ?: Transfusion(view.order, view.content as TransfusionContent)
            val medicine = target.content.medicine
            view.order.id to if (medicine == null || target.kind == null) {
                OrderCost(emptyList(), emptyList(), missing = listOf("${target.label}は、製剤を一覧から選ぶ前のものなので、費用を決められません。算定する項目を手で追加してください"))
            } else {
                val master = masters[medicine.medicineMasterId]?.let { current[it.code] ?: it } ?: MedicineMasterTable.get(medicine.medicineMasterId)
                val price = CalculationItem(0, 0, medicineMasterId = master.id, quantity = BigDecimal(target.bags), isBroughtIn = false, origin = CalculationItemOrigin.取り込み)
                val cost = transfusion(target, all)
                val unitNote = "「${medicine.name}」の単位（${medicine.unit}）が、薬価の単位（${master.unit}）と違います。数量を確かめてください".takeIf { medicine.unit != master.unit }
                cost.copy(units = cost.units + UnitDraft(if (target.isStoredBlood) Categories.TRANSFUSION else Categories.INJECTION, 1, listOf(price)), notes = cost.notes + listOfNotNull(unitNote))
            }
        }
    }

    /** 製剤の薬価を除いた費用 */
    private fun transfusion(target: Transfusion, all: List<Transfusion>): OrderCost {
        val day = target.order.startDate ?: date
        val series = all.filter { it.order.startDate!! in day.minusDays(SERIES_DAYS)..day }
        val notes = buildList {
            // 説明は、一連の輸血につき 1 回でよい
            if (target.content.detail.consentFileId == null && series.none { it.content.detail.consentFileId != null }) add("${target.label}に、説明の文書（同意書）がありません（BR-268）")
            if (!target.isStoredBlood) add("${target.label}は血漿の製剤なので、薬価だけを付けています。注射の手技を足してください（BR-268）")
        }
        if (!target.isStoredBlood) return OrderCost(emptyList(), notes)
        val infos = listOf("${target.label}：血液型、不規則抗体、交叉試験などの検査の加算は、行った検査を確かめて足してください（BR-268）")
        val sameDay = series.filter { it.isStoredBlood && it.order.startDate == day && it.order.scope == target.order.scope }
        if (sameDay.isNotEmpty() && sameDay.first().order.id != target.order.id) {
            return OrderCost(emptyList(), notes, infos + "${target.label}の輸血料は、同じ日の輸血と量を合わせて算定します（BR-268）")
        }
        val group = sameDay.ifEmpty { listOf(target) }
        val facts = mapOf(OrderCostConditions.BLOOD_KIND to group.mapNotNull { it.kind?.name }.toSet())
        val found = matching(OrderCostRuleOrderKind.輸血, facts)
        if (found.isEmpty()) return OrderCost(emptyList(), notes + "${target.label}に当てはまる診療行為がありません（${describe(facts)}）。輸血料を手で追加してください", infos)
        val total = minOf(group.sumOf { one -> one.volume { it.bloodVolumeMl } }, group.sumOf { one -> one.volume { it.bloodSourceVolumeMl } })
        val isContinued = series.any { it.isStoredBlood && it.order.startDate!! < day }
        val first = if (isContinued) 0 else minOf(total, MILLILITERS)
        val items = found.mapNotNull { rule ->
            val volume = if (rule.record.quantityBasis == OrderCostRuleQuantityBasis.`輸血量の最初の200mL`) first else total - first
            // きざみ値のある行為は量で、ない行為は 200 mL ごとの回数で数える
            val quantity = if (rule.procedure.stepSize != null) volume else (volume + MILLILITERS - 1) / MILLILITERS
            if (volume > 0) rule to item(rule, BigDecimal(quantity)) else null
        }
        return OrderCost(unitsOf(items), notes, infos)
    }

    private companion object {
        val APPROVED = setOf(OrderStatus.未受諾, OrderStatus.有効, OrderStatus.取消未承認)
        const val SECOND_METHOD_PERCENT = 50
        const val REPEATED_TOMOGRAPHY_PERCENT = 80
        const val CHILD_AGE = 6
        const val MILLILITERS = 200

        /** 前の輸血からこの日数以内なら、一連の輸血とする */
        const val SERIES_DAYS = 7L
    }
}
