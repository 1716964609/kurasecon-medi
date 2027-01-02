package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.order.AccountingRequestChoice
import com.sunlightjetrans.kurasecon.medi.order.AccountingRequestContent
import com.sunlightjetrans.kurasecon.medi.order.AccountingRequestItem
import com.sunlightjetrans.kurasecon.medi.order.EquipmentMasterTable
import com.sunlightjetrans.kurasecon.medi.order.FacilityMedicine
import com.sunlightjetrans.kurasecon.medi.order.FacilityMedicineTable
import com.sunlightjetrans.kurasecon.medi.order.ImagingContent
import com.sunlightjetrans.kurasecon.medi.order.Injection
import com.sunlightjetrans.kurasecon.medi.order.LabTestContent
import com.sunlightjetrans.kurasecon.medi.order.MealContent
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMaster
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import com.sunlightjetrans.kurasecon.medi.order.MedicineMaster
import com.sunlightjetrans.kurasecon.medi.order.MedicineMasterTable
import com.sunlightjetrans.kurasecon.medi.order.OrderRpDispensing
import com.sunlightjetrans.kurasecon.medi.order.OrderRpDosageForm
import com.sunlightjetrans.kurasecon.medi.order.OrderView
import com.sunlightjetrans.kurasecon.medi.order.PhysiologicalContent
import com.sunlightjetrans.kurasecon.medi.order.Prescription
import com.sunlightjetrans.kurasecon.medi.order.ProcedureChoices
import com.sunlightjetrans.kurasecon.medi.order.RehabilitationContent
import com.sunlightjetrans.kurasecon.medi.order.RpItemView
import com.sunlightjetrans.kurasecon.medi.order.RpView
import com.sunlightjetrans.kurasecon.medi.order.TransfusionContent
import java.math.BigDecimal
import java.time.LocalDate

/** 診療識別。診療行為のものは、マスターの診療識別の上 2 桁を使う */
object Categories {
    const val HOME = "14"
    const val INTERNAL = "21"
    const val AS_NEEDED = "22"
    const val EXTERNAL = "23"
    const val INJECTION = "33"
    const val TREATMENT = "40"
    const val TRANSFUSION = "50"
    const val ANESTHESIA = "54"
    const val OTHER = "80"
    const val MEAL = "97"
    const val NON_INSURED = "自費"

    fun of(masterCategory: String) = masterCategory.take(2)
}

/** これから作る算定単位。項目の番号と所属は、保存するときに決まる */
data class UnitDraft(val categoryCode: String, val times: Int, val items: List<CalculationItem>)

/**
 * 一つのオーダーから求めた費用。[notes] は、請求に影響するおそれがあること、[infos] は、職員が確かめること。
 * [missing] は、算定する行為を決められない理由で、職員が項目を足すまで知らせる
 */
data class OrderCost(val units: List<UnitDraft>, val notes: List<String>, val infos: List<String> = emptyList(), val missing: List<String> = emptyList(), val choices: List<UndecidedProcedure> = emptyList())

/** 値が足りず、項目を選べなかった会計依頼（BR-527）。[section] の項目が会計に入るまで知らせる */
data class UndecidedProcedure(val section: String, val message: String)

/** オーダーの内容を、計上すべき費用に変える。コードは、診療日の確定した版で選び直す（BR-017） */
class OrderCosts(private val catalog: MasterCatalog, private val date: LocalDate, private val patient: Patient, private val notations: () -> Set<String>) {
    /** 施設薬剤と、薬価の行 */
    private class Medicine(val facility: FacilityMedicine, val master: MedicineMaster)

    private class Sources(val procedures: Map<Long, MedicalProcedureMaster>, val medicines: Map<Long, Medicine>, val equipment: Map<Long, Long>, val specials: SpecialPrices, val choices: Map<String, List<MedicalProcedureMaster>>, val timed: Map<String, TimedAdditions.Addition>)

    fun of(views: List<OrderView>): Map<Long, OrderCost> {
        val sources = sourcesOf(views)
        val (ruled, others) = views.partition { it.content is ImagingContent || it.content is TransfusionContent }
        val costs = others.associate { it.order.id to costOf(it, sources) }
        return if (ruled.isEmpty()) costs else costs + RuledCosts(catalog, date, patient, notations()).of(ruled)
    }

    /** 注射の Rp ごとの、1 回の実施の費用（BR-125） */
    fun ofAdministrations(views: List<OrderView>): Map<Long, UnitDraft> {
        val sources = sourcesOf(views)
        return views.flatMap { (it.content as? Injection)?.rps.orEmpty() }.associate { it.rp.id to costOfRps(listOf(it), sources).units.single() }
    }

    /** オーダーが指しているマスターの行を、診療日に使う行に対応させる。使えないコードは、元の行のままにして後で知らせる */
    private fun sourcesOf(views: List<OrderView>): Sources {
        val procedureIds = views.flatMap { view ->
            when (val content = view.content) {
                is LabTestContent -> content.billedTests.mapNotNull { it.medicalProcedureMasterId }
                is PhysiologicalContent -> content.items.map { it.item.medicalProcedureMasterId }
                is AccountingRequestContent -> content.items.mapNotNull { it.item.medicalProcedureMasterId }
                else -> emptyList()
            }
        }
        val rpItems = views.flatMap { rpsOf(it) }.flatMap { it.items }.map { it.item }
        val prescribed = views.filter { it.content is Prescription }.flatMap { rpsOf(it) }.flatMap { it.items }.filter { it.item.facilityMedicineId != null }
        val requested = views.mapNotNull { it.content as? AccountingRequestContent }.flatMap { it.items }.map { it.item }
        val facilities = FacilityMedicineTable.listByIds(rpItems.mapNotNull { it.facilityMedicineId } + requested.mapNotNull { it.facilityMedicineId })
        val procedures = MedicalProcedureMasterTable.listByIds(procedureIds)
        val medicines = MedicineMasterTable.listByIds(facilities.values.map { it.medicineMasterId })
        val equipment = EquipmentMasterTable.listByIds(rpItems.mapNotNull { it.equipmentMasterId } + requested.mapNotNull { it.equipmentMasterId })
        val currentProcedures = catalog.proceduresOn(procedures.values.map { it.code }, date)
        val currentMedicines = catalog.medicinesOn(medicines.values.map { it.code }, date)
        val currentEquipment = catalog.equipmentOn(equipment.values.map { it.code }, date)
        val timed = requested.mapNotNull { item -> item.medicalProcedureMasterId?.let(procedures::getValue)?.takeIf { item.minutes != null || it.categoryCode.startsWith(Categories.ANESTHESIA) } }.distinct().map { currentProcedures[it.code] ?: it }
        return Sources(
            procedures.mapValues { (_, it) -> currentProcedures[it.code] ?: it },
            facilities.mapValues { (_, it) -> Medicine(it, medicines.getValue(it.medicineMasterId).let { old -> currentMedicines[old.code] ?: old }) },
            equipment.mapValues { (id, it) -> currentEquipment[it.code]?.id ?: id },
            SpecialPrices.on(prescribed.map { it.code }.toSet(), date),
            ProcedureChoices.candidates(views.mapNotNull { it.content as? AccountingRequestContent }.flatMap { it.undecided }.map { it.sectionCode }, date, patient.birthDate),
            TimedAdditions(catalog, date).of(timed),
        )
    }

    private fun rpsOf(view: OrderView): List<RpView> = when (val content = view.content) {
        is Prescription -> content.rps.filter { it.rp.dispensing == OrderRpDispensing.院内 }
        is Injection -> content.rps
        else -> emptyList()
    }

    private fun costOf(view: OrderView, sources: Sources): OrderCost = when (val content = view.content) {
        is Prescription -> costOfRps(rpsOf(view), sources)
        // 注射は、オーダーではなく実施の記録から求める（BR-125）
        is Injection -> OrderCost(emptyList(), costOfRps(content.rps, sources).notes)
        // 白血球数と赤血球数のように、同じ診療行為になる検査は、一つのオーダーで 1 回だけにする（BR-514）
        is LabTestContent -> OrderCost(
            content.billedTests.mapNotNull { it.medicalProcedureMasterId }.distinctBy { sources.procedures.getValue(it).id }.map { procedure(sources, it, BigDecimal.ONE) },
            content.billedTests.filter { it.medicalProcedureMasterId == null }.map { "検体検査「${it.name}」に、診療行為のコードがありません" },
        )
        is PhysiologicalContent -> OrderCost(content.items.map { procedure(sources, it.item.medicalProcedureMasterId, BigDecimal.ONE) }, emptyList())
        is AccountingRequestContent -> OrderCost(
            costOfRequest(content, sources),
            content.items.mapNotNull { view -> view.item.facilityMedicineId?.let(sources.medicines::getValue)?.let { unitNote(view.name, it, it.facility.unit) } },
            infos = timeNotes(content, sources),
            choices = content.undecided.map { undecided(it, sources) },
        )
        // 外来では会計依頼で入力し（BR-105）、入院では実施の記録から求める
        is RehabilitationContent -> OrderCost(emptyList(), emptyList(), missing = listOf("リハビリのオーダーには、診療行為のコードがありません。算定する項目を手で追加してください"))
        is ImagingContent, is TransfusionContent, is MealContent -> OrderCost(emptyList(), emptyList())
    }

    /** 文の初めの「会計依頼の「名前」（区分番号）は、項目が決まらない」は、画面が読んでいるので変えない */
    private fun undecided(choice: AccountingRequestChoice, sources: Sources): UndecidedProcedure {
        val (candidates, values) = sources.choices[choice.sectionCode].orEmpty() to ProcedureChoices.decode(choice.choiceValues)
        val left = if (candidates.isEmpty()) emptyList() else ProcedureChoices.remaining(candidates, values)
        val reason = if (candidates.isEmpty()) "この日に使える項目がありません" else ProcedureChoices.lacking(candidates, values).take(MAX_SHOWN).let { if (it.isEmpty()) "書かれた値では、一つに決まりません" else "項目は「${it.joinToString("」「")}」で分かれます" }
        val names = left.take(MAX_SHOWN).joinToString("") { "「${it.name}」" } + if (left.size > MAX_SHOWN) "など ${left.size} 件" else ""
        return UndecidedProcedure(choice.sectionCode, "会計依頼の「${choice.name}」（${choice.sectionCode}）は、項目が決まらないので、算定していません。$reason。${if (left.isEmpty()) "" else "どれかを選んで足してください：$names"}（BR-527）")
    }

    private fun procedure(sources: Sources, id: Long, quantity: BigDecimal): UnitDraft {
        val current = sources.procedures.getValue(id)
        return UnitDraft(Categories.of(current.categoryCode), 1, listOf(item(quantity, procedureId = current.id)))
    }

    private fun item(quantity: BigDecimal, procedureId: Long? = null, medicineId: Long? = null, equipmentId: Long? = null, serviceId: Long? = null, isBroughtIn: Boolean = false) =
        CalculationItem(0, 0, procedureId, medicineId, equipmentId, nonInsuredServiceId = serviceId, quantity = quantity, isBroughtIn = isBroughtIn, origin = CalculationItemOrigin.取り込み)

    private fun unitNote(name: String, medicine: Medicine, unit: String): String? =
        if (medicine.master.unit != unit) "「$name」の単位（$unit）が、薬価の単位（${medicine.master.unit}）と違います。数量を確かめてください" else null

    /** 内服薬は 1 日分、頓服薬は 1 回分、外用薬は 1 回の調剤分、注射は 1 回分の数量にする */
    private fun costOfRps(rps: List<RpView>, sources: Sources): OrderCost {
        val units = rps.map { view ->
            val rp = view.rp
            val (category, times) = when {
                rp.dosageForm == OrderRpDosageForm.注射 && rp.dispensing == null -> Categories.INJECTION to 1
                rp.dosageForm == OrderRpDosageForm.注射 -> Categories.HOME to 1
                rp.dosageForm == OrderRpDosageForm.外用 -> Categories.EXTERNAL to 1
                rp.isAsNeeded -> Categories.AS_NEEDED to (rp.repeatCount ?: 1)
                else -> Categories.INTERNAL to (rp.days ?: 1)
            }
            // 1 回の調剤分にまとめるときは、日数を数量に掛ける
            val factor = if (category == Categories.EXTERNAL || category == Categories.HOME) BigDecimal(rp.days ?: 1) else BigDecimal.ONE
            UnitDraft(category, times, view.items.map { itemOf(it, factor, sources) })
        }
        val notes = rps.flatMap { it.items }.filter { it.item.billingQuantity == null }
            .mapNotNull { view -> view.item.facilityMedicineId?.let { unitNote(view.name, sources.medicines.getValue(it), view.item.unit) } }
        return OrderCost(units, notes)
    }

    private fun itemOf(view: RpItemView, factor: BigDecimal, sources: Sources): CalculationItem {
        val source = view.item
        val medicine = source.facilityMedicineId?.let { sources.medicines.getValue(it).master }
        return item(
            (source.billingQuantity ?: source.dose) * factor, medicineId = medicine?.id,
            equipmentId = source.equipmentMasterId?.let(sources.equipment::getValue), isBroughtIn = source.isBroughtIn,
        ).copy(specialCharge = medicine?.let { sources.specials.kindOf(view, it.code) })
    }

    /** 行為ごとに一つの算定単位にし、薬と器材は最初の行為と一緒に計算する。保険外診療は分ける */
    private fun costOfRequest(content: AccountingRequestContent, sources: Sources): List<UnitDraft> {
        val items = content.items.map { it.item }
        val (timed, others) = items.filter { it.medicalProcedureMasterId != null }.partition { additionOf(it, sources) != null }
        val procedures = others.map { procedure(sources, it.medicalProcedureMasterId!!, it.quantity) } + timed.groupBy { additionOf(it, sources)!!.group }.values.map { costOfTimes(it, sources) }
        val supplies = items.filter { it.facilityMedicineId != null || it.equipmentMasterId != null }
            .map { item(it.quantity, medicineId = it.facilityMedicineId?.let { id -> sources.medicines.getValue(id).master.id }, equipmentId = it.equipmentMasterId?.let(sources.equipment::getValue)) }
        val services = items.mapNotNull { source -> source.nonInsuredServiceId?.let { UnitDraft(Categories.NON_INSURED, 1, listOf(item(source.quantity, serviceId = it))) } }
        if (supplies.isEmpty()) return procedures + services
        val first = procedures.firstOrNull() ?: UnitDraft(Categories.TREATMENT, 1, emptyList())
        return listOf(first.copy(items = first.items + supplies)) + procedures.drop(1) + services
    }

    private fun additionOf(item: AccountingRequestItem, sources: Sources) =
        if (item.minutes == null) null else item.medicalProcedureMasterId?.let { sources.timed[sources.procedures.getValue(it).code] }

    /** 時間を合わせて数える項目。元の項目は、いちばん点数の高い一つだけを算定する（BR-528） */
    private fun costOfTimes(items: List<AccountingRequestItem>, sources: Sources): UnitDraft {
        val parts = items.groupBy { sources.procedures.getValue(it.medicalProcedureMasterId!!) }.map { (procedure, same) -> TimedAdditions.Part(procedure, procedure.points, same.sumOf { it.minutes!! }) }
        val rule = sources.timed.getValue(parts.first().item.code)
        val counts = TimedAdditions.countsOf(parts, rule.base, rule.step)
        val first = parts.maxBy { it.points }.item
        val added = parts.sortedByDescending { it.points }.filter { counts.getValue(it.item) > 0 }.map { item(BigDecimal(counts.getValue(it.item)), procedureId = sources.timed.getValue(it.item.code).procedure.id) }
        return UnitDraft(Categories.of(first.categoryCode), 1, listOf(item(BigDecimal.ONE, procedureId = first.id)) + added)
    }

    private fun timeNotes(content: AccountingRequestContent, sources: Sources): List<String> = untimedNotes(content, sources) +
        content.items.map { it.item }.filter { additionOf(it, sources) != null }.groupBy { additionOf(it, sources)!!.group }.values.filter { same -> same.map { it.medicalProcedureMasterId }.distinct().size > 1 }.map { same ->
            val names = same.map { sources.procedures.getValue(it.medicalProcedureMasterId!!) }.distinct().sortedByDescending { it.points }
            "「${names.first().name}」は、ほかの区分の時間（${same.sumOf { it.minutes!! }} 分の一部）と合わせて数えています。点数は、いちばん高い区分だけを算定します（BR-528）"
        }

    private fun untimedNotes(content: AccountingRequestContent, sources: Sources): List<String> =
        content.items.map { it.item }.filter { it.minutes == null }.mapNotNull { it.medicalProcedureMasterId?.let(sources.procedures::getValue) }.distinct().mapNotNull { procedure ->
            sources.timed[procedure.code]?.let { "「${procedure.name}」の実施した時間が入っていません。${it.base} 分を超えたときは「${it.procedure.name}」を算定できます。時間を確かめてください（BR-528）" }
        }

    private companion object {
        const val MAX_SHOWN = 5
    }
}
