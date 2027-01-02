package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.billing.AccountingProblemReportSeverity.`赤（確定できない）` as RED
import com.sunlightjetrans.kurasecon.medi.billing.AccountingProblemReportSeverity.`青（要確認）` as BLUE
import com.sunlightjetrans.kurasecon.medi.billing.AccountingProblemReportSeverity.`黄（請求に問題のおそれ）` as YELLOW
import com.sunlightjetrans.kurasecon.medi.common.JST
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.karte.CareEvaluations
import com.sunlightjetrans.kurasecon.medi.karte.ClinicalDocumentStatus
import com.sunlightjetrans.kurasecon.medi.karte.ClinicalDocumentTable
import com.sunlightjetrans.kurasecon.medi.karte.DepartmentTable
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationStatus
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinations
import com.sunlightjetrans.kurasecon.medi.karte.PatientDiseaseScope
import com.sunlightjetrans.kurasecon.medi.karte.RoomTable
import com.sunlightjetrans.kurasecon.medi.karte.WardCatalog
import com.sunlightjetrans.kurasecon.medi.karte.WardWardType
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMaster
import com.sunlightjetrans.kurasecon.medi.order.MedicineMaster
import com.sunlightjetrans.kurasecon.medi.order.NonInsuredServiceTable
import com.sunlightjetrans.kurasecon.medi.order.OrderKind
import com.sunlightjetrans.kurasecon.medi.order.OrderStatusHistoryTable
import com.sunlightjetrans.kurasecon.medi.order.OrderTable
import com.sunlightjetrans.kurasecon.medi.order.Orders
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greater
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.innerJoin
import org.jetbrains.exposed.v1.core.isNotNull
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.plus
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.update

/**
 * コストカレンダーの一日。算定単位は何日にもまたがるので、直す前にこの日の分を分け（[separate]）、
 * 直した後で、同じ内容の算定単位とまとめる（[merge]）。その間は、外来の会計と同じように計算できる
 */
class InpatientDay(private val work: InpatientAccountings.Work, date: LocalDate) : AccountingWork(work.patient, date, work.catalog) {
    private val calendarId = work.calendar.id
    private val stay = work.stay
    private val location = work.locationOn(date)
    private val ward = location?.let { WardCatalog.wardOn(it.wardId, date) }
    private val departmentId = work.departmentOn(date)?.departmentId
    private val standards by lazy { FacilityStandards.claimableOn(date, ward?.id) }
    private val notations by lazy { FacilityStandards.notationsOf(standards) }
    override val dayNumber: Int = Hospitalizations.dayNumber(stay, date)

    /** この種類の病棟に入ってからの日数 */
    private val wardDays: Int by lazy { ward?.let { work.daysInWardType(it.wardType, date) } ?: dayNumber }
    private val insurance = Hospitalizations.insuranceOn(stay.id, date)
    private val evaluations by lazy { CareEvaluations.on(stay, date) }
    private val meals by lazy { InpatientMeals(patient, date, ward, notations) }
    private val servings by lazy { InpatientMeals.servingsOn(stay, date, InpatientSources.APPROVED) }
    private val sources by lazy { InpatientSources(stay, date, catalog, patient, notations) }
    private var synced = InpatientSources.syncedOn(stay, date)
    private val dpcState by lazy { DpcCodings.stateOn(stay, date) }

    /** 分ける前の算定単位と項目の番号から、この日だけの番号へ */
    private val separated = mutableMapOf<Long, Long>()
    private val separatedItems = mutableMapOf<Long, Long>()

    fun unitIdOf(id: Long): Long = separated[id] ?: id
    fun itemIdOf(id: Long): Long = separatedItems[id] ?: id

    // ここから、一日の分の取り出し

    private fun countRows() = CalculationDailyCountTable.innerJoin(CalculationUnitTable, { calculationUnitId }, { id }).selectAll()
        .where { (CalculationUnitTable.costCalendarId eq calendarId) and (CalculationDailyCountTable.serviceDate eq date) and (CalculationDailyCountTable.count greater 0) }
        .map { CalculationUnitTable.read(it) to CalculationDailyCountTable.read(it) }.sortedBy { it.first.id }

    override fun units(): List<UnitWithItems> = CalculationUnits.withItems(countRows().map { (unit, daily) -> unit.copy(times = daily.count) })

    /** この日の分を、ほかの日と分ける。[isRebuilt] なら、取り込み直しで作り直す算定単位は、写さずに回数だけを引く */
    fun separate(isRebuilt: Boolean) {
        val rows = countRows()
        val shared = InpatientAccountings.countsOf(rows.map { it.first.id }).filterValues { counts -> counts.any { it.serviceDate != date } }.keys
        val items = CalculationItemTable.list { CalculationItemTable.calculationUnitId inList shared }.groupBy { it.calculationUnitId }
        fun isReplaced(item: CalculationItem) = item.origin == CalculationItemOrigin.取り込み || isRefreshed(item)
        val (replaced, targets) = rows.filter { it.first.id in shared }.partition { (unit) -> isRebuilt && items[unit.id].orEmpty().let { own -> own.isNotEmpty() && own.all(::isReplaced) } }
        CalculationDailyCountTable.removeAll(replaced.map { it.second.id })
        replaced.groupBy({ it.second.count }, { it.first.id }).forEach { (count, ids) -> changeTimes(ids, -count) }
        val own = CalculationUnitTable.addEach(targets.map { (unit, daily) -> unit.copy(id = 0, times = daily.count) })
        targets.zip(own).forEach { (target, new) -> separated[target.first.id] = new.id }
        moveCounts(targets.map { (unit, daily) -> daily to separated.getValue(unit.id) })
        targets.groupBy({ it.second.count }, { it.first.id }).forEach { (count, ids) -> changeTimes(ids, -count) }
        val copied = targets.flatMap { (unit) -> items[unit.id].orEmpty() }
        copied.zip(CalculationItemTable.addEach(copied.map { it.copy(id = 0, calculationUnitId = separated.getValue(it.calculationUnitId)) })).forEach { (item, new) -> separatedItems[item.id] = new.id }
    }

    /** この日の回数の行を、ほかの算定単位に移す。1 行ずつ直すと、入院が長いほど遅くなる（NFR-005） */
    private fun moveCounts(counts: List<Pair<CalculationDailyCount, Long>>) {
        CalculationDailyCountTable.removeAll(counts.map { it.first.id })
        CalculationDailyCountTable.addAll(counts.map { (daily, unitId) -> daily.copy(id = 0, calculationUnitId = unitId) })
    }

    private fun changeTimes(unitIds: List<Long>, by: Int) = CalculationUnitTable.update({ CalculationUnitTable.id inList unitIds }) { it[times] = times + by }

    /** 同じ内容の算定単位が、ほかの日にあれば、一つの行にまとめる */
    fun merge() {
        val own = countRows()
        val ownIds = own.map { it.first.id }.toSet()
        val all = InpatientAccountings.unitsOf(calendarId)
        val others = all.filter { it.unit.id !in ownIds }.groupBy(::contentOf).mapValues { it.value.first() }.toMutableMap()
        val byId = all.associateBy { it.unit.id }
        val merged = mutableListOf<UnitWithItems>()
        val counts = mutableListOf<Pair<CalculationDailyCount, Long>>()
        for ((unit, daily) in own) {
            val content = contentOf(byId.getValue(unit.id))
            val target = others[content]?.unit ?: continue
            if (target.times + daily.count > InpatientAccountings.MAX_TIMES) continue
            counts += daily to target.id
            merged += byId.getValue(unit.id)
            // 一つの行に、同じ日は一つだけ
            others.remove(content)
        }
        moveCounts(counts)
        counts.groupBy({ it.first.count }, { it.second }).forEach { (count, ids) -> changeTimes(ids, count) }
        CalculationItemTable.removeAll(merged.flatMap { it.items }.map { it.id })
        CalculationUnitTable.removeAll(merged.map { it.unit.id })
    }

    private fun contentOf(target: UnitWithItems): Pair<CalculationUnit, List<String>> =
        target.unit.copy(id = 0, times = 0) to target.items.map { it.copy(id = 0, calculationUnitId = 0).toString() }.sorted()

    override fun addUnit(draft: UnitDraft, combinationId: Long, invocationId: Long?, claimType: CalculationUnitClaimType): CalculationUnit {
        val unit = CalculationUnitTable.add(CalculationUnit(0, null, calendarId, combinationId, departmentId, draft.categoryCode, claimType, false, invocationId, draft.times, 0))
        CalculationItemTable.addAll(draft.items.map { it.copy(calculationUnitId = unit.id) })
        CalculationDailyCountTable.add(CalculationDailyCount(0, unit.id, date, draft.times))
        return unit
    }

    /** 1 日の回数の上限を超える長い処方は、分けて入れる */
    override fun addUnits(targets: List<NewUnit>) {
        val parts = targets.flatMap { new -> generateSequence(new.draft.times) { it - InpatientAccountings.MAX_DAILY }.takeWhile { it > 0 }.map { NewUnit(new.draft.copy(times = minOf(it, InpatientAccountings.MAX_DAILY)), new.combinationId, new.invocationId) } }
        val units = CalculationUnitTable.addEach(parts.map { CalculationUnit(0, null, calendarId, it.combinationId, departmentId, it.draft.categoryCode, CalculationUnitClaimType.自動, false, it.invocationId, it.draft.times, 0) })
        CalculationItemTable.addAll(parts.zip(units).flatMap { (part, unit) -> part.draft.items.map { it.copy(calculationUnitId = unit.id) } })
        CalculationDailyCountTable.addAll(units.map { CalculationDailyCount(0, it.id, date, it.times) })
    }

    override fun removeEmptyUnits() = InpatientAccountings.removeUnits(units().filter { it.items.isEmpty() }.map { it.unit.id })

    // ここから、取り込み（手順 2～4）

    /** BR-189：保険組合せがない日は、自費にする */
    override val defaultCombinationId: Long by lazy {
        insurance?.id ?: selfPay() ?: run {
            InsuranceCombinations.sync(patient.id)
            selfPay()!!
        }
    }

    private fun selfPay(): Long? =
        InsuranceCombinations.of(patient.id).firstOrNull { it.record.isWithoutInsurance && it.subsidyIds.isEmpty() }?.record?.id

    override fun combinationForAutomatic(units: List<UnitWithItems>) = defaultCombinationId

    /** まだ取り込んでいないものだけを取り込む。取り込んだ後の変更は反映しない（BR-178） */
    fun importNew(request: CostSyncRequest) {
        importSources(request, sources.sources.filter { it.key !in synced })
        val servings = servings.filter { SourceKey(CostInvocationSourceKind.オーダー, it.order.id) !in synced }
        if (servings.isNotEmpty()) importMeals(request, servings)
        importAutomatic(request)
    }

    /** 後から記録した 1 回の実施を取り込む */
    fun importAdministration(request: CostSyncRequest, recordId: Long) {
        val source = sources.sources.firstOrNull { it.key == SourceKey(CostInvocationSourceKind.実施記録, recordId) && it.key !in synced } ?: return
        importSources(request, listOf(source))
        refreshAutomatic()
    }

    /** 初めから取り込み直す。手で足した項目は残し、取り込んだ項目への変更は元に戻す（BR-185） */
    fun reimport(request: CostSyncRequest) {
        val (manual, imported) = units().filter { it.items.any { item -> item.origin == CalculationItemOrigin.取り込み } || it.unit.costInvocationId != null }.flatMap { it.items }.partition { it.origin == CalculationItemOrigin.手動 }
        CalculationItemTable.removeAll(imported.filter { it.origin == CalculationItemOrigin.取り込み }.map { it.id })
        CalculationUnitTable.listByIds(manual.map { it.calculationUnitId }).values.filter { it.costInvocationId != null }.forEach { CalculationUnitTable.overwrite(it.copy(costInvocationId = null)) }
        removeEmptyUnits()
        val declined = synced.filterValues { it.resolution == CostSyncConflictResolution.取り込まない }.keys
        synced.values.filter { it.key.kind != CostInvocationSourceKind.病棟の設定 }.mapNotNull { it.openConflict }
            .forEach { CostSyncConflictTable.overwrite(it.copy(resolution = CostSyncConflictResolution.初期化して取り込み直す, isResolved = true)) }
        importSources(request, sources.sources.filter { it.key !in declined })
        importMeals(request, servings)
        importAutomatic(request)
    }

    private fun invoke(request: CostSyncRequest, key: SourceKey) = CostInvocationTable.add(CostInvocation(0, request.id, key.kind, key.id, date))

    private fun importSources(request: CostSyncRequest, targets: List<InpatientSource>) {
        val manual = units().flatMap { it.items }.filter { it.origin == CalculationItemOrigin.手動 }.mapNotNull(::sourceOf).toSet()
        val added = mutableListOf<NewUnit>()
        val conflicts = mutableListOf<CostSyncConflict>()
        val invocations = CostInvocationTable.addEach(targets.map { CostInvocation(0, request.id, it.key.kind, it.key.id, date) })
        for ((source, invocation) in targets.zip(invocations)) {
            val isDuplicated = source.drafts.flatMap { it.items }.any { sourceOf(it) in manual }
            if (isDuplicated && synced[source.key]?.resolution != CostSyncConflictResolution.会計に取り込む) {
                conflicts += CostSyncConflict(0, invocation.id, CostSyncConflictReason.手動入力との重複, null, false)
            } else {
                added += newUnits(source, invocation)
                // 前に決めた「会計に取り込む」を引き継ぐ
                if (isDuplicated) conflicts += CostSyncConflict(0, invocation.id, CostSyncConflictReason.手動入力との重複, CostSyncConflictResolution.会計に取り込む, true)
            }
        }
        addUnits(added)
        CostSyncConflictTable.addAll(conflicts)
        synced = InpatientSources.syncedOn(stay, date)
    }

    private fun newUnits(source: InpatientSource, invocation: CostInvocation) = source.drafts.map { NewUnit(it, source.order.insuranceCombinationId?.let(::currentCombination) ?: defaultCombinationId, invocation.id) }

    /** 食事は、毎日の同じ費用をまとめられるように、算定単位に根拠の番号を付けない */
    private fun importMeals(request: CostSyncRequest, servings: List<MealServing>) {
        servings.map { it.order.id }.distinct().forEach { invoke(request, SourceKey(CostInvocationSourceKind.オーダー, it)) }
        meals.drafts(meals.countsOf(servings)).forEach { addUnit(it, defaultCombinationId, null) }
        synced = InpatientSources.syncedOn(stay, date)
    }

    private fun importAutomatic(request: CostSyncRequest) {
        if (overlapping.isNotEmpty() && wardKey !in synced) {
            CostSyncConflictTable.add(CostSyncConflict(0, invoke(request, wardKey).id, CostSyncConflictReason.入院の重複, null, false))
            synced = InpatientSources.syncedOn(stay, date)
        }
        refreshAutomatic()
    }

    /** 入院料、加算、室料差額、療養環境の費用を付け直す */
    fun refreshAutomatic() {
        writeHistory(calendarId)
        refreshAutomatic(::engine)
        if (ownsWard) {
            val items = units().flatMap { it.items }
            if (items.none(::isRoomCharge)) roomCharge.draft?.let { addUnit(it, defaultCombinationId, null) }
            val environment = meals.environment()
            val fees = ItemMasters.of(items).meals.values.map { it.kind }
            if (environment.keys.none { it in fees }) meals.drafts(environment).forEach { addUnit(it, defaultCombinationId, null) }
        }
    }

    // ここから、職員による編集（UC-065）

    private fun ownUnit(id: Long): UnitWithItems = units().firstOrNull { it.unit.id == unitIdOf(id) } ?: reject("$date に、選んだ算定単位はありません。画面を開き直してください")

    /** 算定単位の、この日の分だけを変える。省いたものは変えない */
    fun change(change: CalendarUnitChange) {
        val (unit, items) = ownUnit(change.calculationUnitId)
        if (change.count == 0) return InpatientAccountings.removeUnits(listOf(unit.id))
        change.insuranceCombinationId?.let { InsuranceCombinations.requireUsable(it, patient.id, date) }
        change.departmentId?.let(DepartmentTable::get)
        change.count?.let(::checkCount)
        CalculationInputs.checkUnit(1, change.categoryCode)
        if (change.categoryCode != null && change.categoryCode != unit.categoryCode && unit.categoryCode in FIXED_CATEGORIES) reject("保険外と食事の費用の診療識別は変えられません")
        val count = change.count ?: unit.times
        CalculationUnitTable.overwrite(
            unit.copy(
                times = count, insuranceCombinationId = change.insuranceCombinationId ?: unit.insuranceCombinationId, departmentId = change.departmentId ?: unit.departmentId,
                categoryCode = change.categoryCode ?: unit.categoryCode, claimType = change.claimType ?: unit.claimType,
                accidentSite = AccidentRates.siteOf(unit, change.accidentSite, change.clearsAccidentSite, change.insuranceCombinationId, change.categoryCode),
            ),
        )
        setDailyCount(unit.id, count)
        for (part in change.items) {
            val item = items.firstOrNull { it.id == itemIdOf(part.calculationItemId) } ?: reject("$date に、選んだ項目はありません。画面を開き直してください")
            part.quantity?.let(CalculationInputs::checkQuantity)
            if (part.isRemoved) CalculationItemTable.remove(item.id) else CalculationItemTable.overwrite(item.copy(quantity = part.quantity ?: item.quantity, commentValue = part.commentValue ?: item.commentValue, ratePercent = item.ratePercent.takeIf { !part.removesRate }))
        }
        val added = if (change.addedItems.isEmpty()) emptyList() else CalculationInputs.resolve(this, change.addedItems)
        CalculationInputs.requireSeparate(change.categoryCode ?: unit.categoryCode, added)
        CalculationItemTable.addAll(added.map { it.copy(calculationUnitId = unit.id) })
        removeEmptyUnits()
    }

    private fun setDailyCount(unitId: Long, count: Int) {
        val daily = CalculationDailyCountTable.list { (CalculationDailyCountTable.calculationUnitId eq unitId) and (CalculationDailyCountTable.serviceDate eq date) }.single()
        if (daily.count != count) CalculationDailyCountTable.overwrite(daily.copy(count = count))
    }

    private fun checkCount(count: Int) {
        if (count !in 0..InpatientAccountings.MAX_DAILY) reject("1 日の回数は 0～${InpatientAccountings.MAX_DAILY} にしてください")
    }

    /** 算定単位を手で足す */
    fun add(input: CalculationUnitInput) {
        if (input.orderId != null) reject("入院の費用には、根拠のオーダーを付けられません")
        val items = CalculationInputs.resolve(this, input.items)
        input.insuranceCombinationId?.let { InsuranceCombinations.requireUsable(it, patient.id, date) }
        if (input.times < 1) reject("回数は 1 以上にしてください")
        checkCount(input.times)
        CalculationInputs.checkUnit(input.times, input.categoryCode)
        val category = input.categoryCode ?: CalculationInputs.categoryOf(items.first())
        if (category == Categories.MEAL) reject("食事の費用は、食事のオーダーから取り込んでください")
        CalculationInputs.requireSeparate(category, items)
        addUnit(UnitDraft(category, input.times, items), input.insuranceCombinationId ?: defaultCombinationId, null, input.claimType)
    }

    /** ほかの日の算定単位と同じ内容を、手で足した項目として、この日にも付ける。点数は、この日に有効なマスターのものにする */
    fun repeat(source: UnitWithItems, count: Int) {
        if (count == 0) return
        checkCount(count)
        val items = CalculationInputs.renewed(this, source.items).map { it.copy(id = 0, origin = CalculationItemOrigin.手動, bundledBy = null) }
        val usable = InsuranceCombinations.usable(InsuranceCombinations.of(patient.id), date).map { it.record.id }
        val unit = addUnit(UnitDraft(source.unit.categoryCode, count, items), source.unit.insuranceCombinationId.takeIf { it in usable } ?: defaultCombinationId, null, source.unit.claimType)
        if (source.unit.accidentSite != null && unit.insuranceCombinationId == source.unit.insuranceCombinationId) CalculationUnitTable.overwrite(unit.copy(accidentSite = source.unit.accidentSite))
    }

    /** この日に、同じ項目の算定単位があるか */
    fun hasSame(source: UnitWithItems): Boolean {
        val units = units()
        val masters = ItemMasters.of(units.flatMap { it.items } + source.items)
        fun keyOf(target: UnitWithItems) = target.items.map { Triple(masters.codeOf(it) ?: masters.nameOf(it), it.quantity.stripTrailingZeros(), it.commentValue) }.toSet()
        return units.any { keyOf(it) == keyOf(source) }
    }

    /** 点数に入れない項目と、それを包括しているもの（A4、FR-111） */
    fun bundledItems(): List<BundledItem> {
        val units = units()
        val masters = ItemMasters.of(units.flatMap { it.items })
        val engine = engine()
        val present = presentIn(units, masters)
        val containers = engine.containers(present)
        val (bundles, wardFees) = engine.bundles(present) to engine.wardFeesIncluding(present)
        return units.flatMap { target ->
            target.items.mapNotNull { item ->
                val reasons = when {
                    target.unit.claimType == CalculationUnitClaimType.入院料に包括 -> listOf("職員が「入院料に包括」にしています")
                    target.unit.claimType != CalculationUnitClaimType.自動 -> return@mapNotNull null
                    item.bundledBy == CalculationItemBundledBy.DPC -> listOf("DPC の分類 ${DpcCodings.classificationCodeOf(stay.id)}")
                    item.bundledBy == null || item.bundledBy == CalculationItemBundledBy.なし -> return@mapNotNull null
                    item.bundledBy == CalculationItemBundledBy.回数の上限 -> listOf("前に、上限の回数まで算定しています")
                    else -> (containers[masters.procedureOf(item)?.code].orEmpty() + supplyFees(target, item, masters, bundles, wardFees)).map { it.name }.distinct()
                }
                BundledItem(target.unit.id, item.id, masters.nameOf(item), item.bundledBy, reasons)
            }
        }
    }

    // ここから、入院の重複（A2）

    private val wardKey = SourceKey(CostInvocationSourceKind.病棟の設定, stay.id)
    private val overlapping by lazy { Hospitalizations.ofPatient(patient.id).filter { it.id != stay.id && Hospitalizations.isStayingOn(it, date) } }

    /** 病棟の設定から求める費用を、この入院に付けるか。同じ日に入院が二つあれば、医事課が選んだ方にだけ付ける */
    private val ownsWard: Boolean get() = overlapping.isEmpty() || synced[wardKey]?.resolution == CostSyncConflictResolution.会計に取り込む

    /** 競合を、医事課の選んだ方法で処理する */
    fun resolve(conflict: CostSyncConflict, invocation: CostInvocation, resolution: CostSyncConflictResolution) {
        if (resolution != CostSyncConflictResolution.会計に取り込む && resolution != CostSyncConflictResolution.取り込まない) reject("「会計に取り込む」か「取り込まない」を選んでください")
        val isTaken = resolution == CostSyncConflictResolution.会計に取り込む
        if (conflict.reason == CostSyncConflictReason.入院の重複) {
            val isTakenElsewhere = overlapping.any { InpatientSources.syncedOn(it, date)[SourceKey(CostInvocationSourceKind.病棟の設定, it.id)]?.resolution == CostSyncConflictResolution.会計に取り込む }
            if (isTaken && isTakenElsewhere) reject("この日の病棟の費用は、もう一つの入院に計上しています")
        } else if (isTaken) {
            val source = sources.sources.firstOrNull { it.key == SourceKey(invocation.sourceKind, invocation.sourceId) } ?: reject("取り込む費用がありません。オーダーが変わっていないか確かめてください")
            addUnits(newUnits(source, invocation))
        }
        CostSyncConflictTable.overwrite(conflict.copy(resolution = resolution, isResolved = true))
        synced = InpatientSources.syncedOn(stay, date)
        refreshAutomatic()
    }

    // ここから、ルールによる算定

    /** 室料差額と食事は、単価を持つ。取り込んだときの単価を変えないので、付け直さない（BR-187） */
    override fun isRefreshed(item: CalculationItem) = item.origin == CalculationItemOrigin.自動 && (item.unitPrice == null || item.medicalProcedureMasterId != null)

    private val isBeyondCommunityCare = ward != null && (ward.isCommunityCare || ward.wardType == WardWardType.地域包括ケア) && wardDays > COMMUNITY_CARE_DAYS

    override fun allowsAutomatic(procedure: MedicalProcedureMaster): Boolean = when {
        !procedure.categoryCode.startsWith(WARD_CATEGORY) -> true
        // BR-181：地域包括ケアの入院料は、60 日を超えると自動では付けない
        isBeyondCommunityCare && Categories.of(procedure.categoryCode) == SPECIFIC_WARD_FEE -> false
        else -> ownsWard
    }

    /** BR-182：90 日を超え、例外でないとき */
    private val isOver90Days = dayNumber > LONG_STAY_DAYS && !stay.isOver90DaysExempt

    /** ルールを調べるもの。取り込んだものと履歴が同じ間は、選んだルールと前の算定を使い回す */
    private fun engine(): RuleEngine = lastEngine?.takeIf { (from) -> from === synced }?.second
        ?: RuleEngine(catalog, date, patient.id, NO_ACCOUNTING, patient.birthDate, facts(), records, hintSettings).also { lastEngine = synced to it }

    private var lastEngine: Pair<Map<SourceKey, *>, RuleEngine>? = null

    /** この日の履歴から、このカレンダーの分を除いてあるか */
    private var isHistoryCleared = false

    override fun currentEngine() = engine()

    private fun documents() = ClinicalDocumentTable.list {
        (ClinicalDocumentTable.hospitalizationId eq stay.id) and (ClinicalDocumentTable.status eq ClinicalDocumentStatus.承認済) and (ClinicalDocumentTable.performedAt greaterEq date.atJst()) and
            (ClinicalDocumentTable.performedAt less date.plusDays(1).atJst())
    }

    override fun recordTexts() = RecordTexts(documents())

    /** 続いている手がかりへの答えは、続いた日のすべてに当てはまる（UC-091 A3） */
    override fun notDoneHints() = CalculationHintTable.list { (CalculationHintTable.hospitalizationId eq stay.id) and (CalculationHintTable.answer eq CalculationHintAnswer.行っていない) and (CalculationHintTable.serviceDate lessEq date) }
        .filter { date <= (it.lastServiceDate ?: it.serviceDate) }

    private fun facts(): Map<String, Set<String>> {
        val documents = documents()
        val taken = synced.filterValues { it.openConflict == null && it.resolution != CostSyncConflictResolution.取り込まない }.keys
        val orders = sources.sources.filter { it.key in taken }.map { it.order.id }.toSet()
        return diseaseFacts(diseasesOf(PatientDiseaseScope.外来)) + orderFacts(sources.views.filter { it.order.id in orders }, documents.map { it.clinicalDocumentTypeId }) + injectionFacts(sources.injections.filter { it.first in taken }.map { it.second }) + institutionFacts(work.licensedBeds) + mapOf(
            "入外" to setOf("入院"),
            "施設基準" to notations,
            "病棟の種別" to setOfNotNull(ward?.wardType?.name),
            "入院日数" to setOf(dayNumber.toString()),
            "診療科" to setOfNotNull(departmentId?.let { DepartmentTable.get(it).name }),
            "届出の区分" to FacilityStandards.divisionsOf(standards),
            "病棟での日数" to setOf(wardDays.toString()),
            "生活療養" to setOf(if (meals.isLivingCare) "対象" else "対象外"),
            "投薬の日" to setOf(if (sources.dispensedRps.isNotEmpty()) "対象" else "対象外"),
            "投薬の日の薬" to drugClassesOf(sources.dispensedRps),
            "退院の日" to setOf(if (isDischargeDay) "対象" else "対象外"),
            "室料差額の病室" to setOf(if (hasRoomCharge) "対象" else "対象外"),
            "医療区分" to setOfNotNull(evaluations["医療区分"]),
            CareEvaluations.CONDITION to setOfNotNull(evaluations[CareEvaluations.CONDITION]),
            CareEvaluations.TREATMENT to setOfNotNull(evaluations[CareEvaluations.TREATMENT]),
            "ADL 区分" to setOfNotNull(evaluations["ADL 区分"]),
            "90 日ルール" to setOf(if (isOver90Days) "対象" else "対象外"),
        ) + evidenceFacts()
    }

    /** 病棟に入った日だけに候補になる加算の、手がかり。ほかの日は読まない（BR-545） */
    private fun evidenceFacts(): Map<String, Set<String>> {
        if (dayNumber != 1 && wardDays != 1) return emptyMap()
        val evidence = AdmissionEvidence(stay, catalog, date)
        val route = if (wardDays < dayNumber) AdmissionRoute.院内の転棟 else AdmissionRoute.of(stay.admissionSource)
        fun told(isTold: Boolean) = setOf(if (isTold) "あり" else "なし")
        return mapOf(AdmissionEvidence.ROUTE to setOf(route.name), AdmissionEvidence.HOME to told(evidence.hasHomeCare()), AdmissionEvidence.INTENSIVE to told(evidence.hasIntensiveCare(evaluations)))
    }

    private val isDischargeDay get() = stay.dischargedOn == date && stay.status in setOf(HospitalizationStatus.退院済, HospitalizationStatus.退院予定)

    /** 室料差額を取る病室か。患者の同意がなく、徴収しない日も含む */
    private val hasRoomCharge by lazy { location?.roomId?.let { (WardCatalog.roomOn(it, date).roomCharge ?: BigDecimal.ZERO).signum() > 0 } == true }

    private val liability by lazy { AccidentAccountings.liabilityOf(units().map { it.unit.insuranceCombinationId }) }

    override fun isForDischarge(target: UnitWithItems) =
        target.unit.costInvocationId != null && synced.values.any { it.invocation.id == target.unit.costInvocationId && it.key.id in sources.dischargeOrders && it.key.kind == CostInvocationSourceKind.オーダー }

    /** DPC の点数に含まれる項目 */
    private fun dpcBundle(target: UnitWithItems, item: CalculationItem, masters: ItemMasters): CalculationItemBundledBy? {
        if (dpcState != DpcDayState.包括 || target.unit.categoryCode in setOf(Categories.NON_INSURED, Categories.MEAL) || item.commentMasterId != null) return null
        if (isForDischarge(target)) return null
        // 事故の分は、出来高で計算する（BR-329）
        if (target.unit.insuranceCombinationId in liability) return null
        // 薬と器材は、一緒に行った行為と同じ扱いにする
        val procedures = target.items.mapNotNull(masters::procedureOf)
        val procedure = masters.procedureOf(item) ?: procedures.firstOrNull()
        val isBundled = if (procedure != null) DpcScope.isBundled(procedure, procedures) else DpcScope.isBundled(target.unit.categoryCode)
        return CalculationItemBundledBy.DPC.takeIf { isBundled }
    }

    /** 包括の判定、点数の計算、問題の報告（手順 5） */
    fun finish() {
        writeHistory(calendarId)
        val calculated = calculate(engine(), ::dpcBundle)
        val old = AccountingProblemReportTable.list { (AccountingProblemReportTable.costCalendarId eq calendarId) and (AccountingProblemReportTable.serviceDate eq date) }.filterNot(CalculationInquiries::isWaiting)
        // 上限と組合せも履歴で数えるので、この日の分は、問題を作り終えてから戻す
        val problems = problemsOf(calculated)
        writeHistory(null)
        replaceProblems(old, problems) { severity, message -> AccountingProblemReport(0, null, calendarId, severity, message, date, false) }
        if (usesHints) InpatientHints.sync(stay, date, problems, isImported = work.trigger in IMPORTS)
    }

    /** この日の、入院の算定履歴を入れ直す。計算している間は、[except] のカレンダーの分を除いておく */
    private fun writeHistory(except: Long?) {
        // この日を直している間に、ほかのカレンダーの分は変わらない
        if (except != null && isHistoryCleared) return
        isHistoryCleared = except != null
        lastEngine = null
        CalculationHistoryTable.list { (CalculationHistoryTable.patientId eq patient.id) and (CalculationHistoryTable.calculatedOn eq date) and (CalculationHistoryTable.scope eq CalculationHistoryScope.入院) }
            .let { old -> CalculationHistoryTable.removeAll(old.map { it.id }) }
        val rows = CalculationDailyCountTable.innerJoin(CalculationUnitTable, { calculationUnitId }, { id }).innerJoin(CostCalendarTable, { CalculationUnitTable.costCalendarId }, { id })
            .innerJoin(HospitalizationTable, { CostCalendarTable.hospitalizationId }, { id }).selectAll()
            .where { (HospitalizationTable.patientId eq patient.id) and (CalculationDailyCountTable.serviceDate eq date) and (CalculationDailyCountTable.count greater 0) }
            .map { CalculationUnitTable.read(it).copy(times = it[CalculationDailyCountTable.count]) }.filter { it.costCalendarId != except }
        val units = CalculationUnits.withItems(rows)
        val masters = ItemMasters.of(units.flatMap { it.items })
        val calculator = PointCalculator(masters, emptyMap())
        CalculationHistoryTable.addAll(
            units.flatMap { target ->
                target.items.filter { calculator.isCounted(target.unit, it) || it.bundledBy == CalculationItemBundledBy.DPC }.flatMap { item ->
                    item.medicalProcedureMasterId?.let { id -> List(PastCalculations.countOf(item.quantity, target.unit.times, masters.isStepped(item))) { CalculationHistory(0, patient.id, id, date, CalculationHistoryScope.入院, item.bundledBy == CalculationItemBundledBy.DPC) } }.orEmpty()
                }
            },
        )
    }

    // ここから、室料差額（FR-106）

    private class RoomCharge(val draft: UnitDraft?, val problem: String?)

    private fun isRoomCharge(item: CalculationItem) = item.nonInsuredServiceId != null && item.unitPrice != null

    /** 同意があるときだけ計上する。患者ごとに変えた額があれば、それを使う */
    private val roomCharge: RoomCharge by lazy {
        val room = location?.roomId?.let { WardCatalog.roomOn(it, date) } ?: return@lazy RoomCharge(null, null)
        // 入院の記録には、入ったときの病室の額が入っている。それと違う額だけを、患者ごとに変えた額とみなす
        val isChanged = location.roomCharge != null && location.roomCharge.compareTo(RoomTable.get(location.roomId).roomCharge ?: BigDecimal.ZERO) != 0
        val charge = if (isChanged) location.roomCharge else room.roomCharge
        if (charge == null || charge.signum() == 0) return@lazy RoomCharge(null, null)
        val consent = UninsuredConsents.forRoomOn(stay, room, date) ?: return@lazy RoomCharge(null, "病室「${room.name}」の室料差額の同意がないので、計上していません（BR-146）")
        val price = UninsuredConsents.roomChargeWithTax(NonInsuredServiceTable.get(consent.nonInsuredServiceId), charge)
        if (price > consent.amount) return@lazy RoomCharge(null, "病室「${room.name}」の室料差額が、患者の同意した額を超えるので、計上していません")
        val item = CalculationItem(calculationUnitId = 0, nonInsuredServiceId = consent.nonInsuredServiceId, unitPrice = price, quantity = BigDecimal.ONE, isBroughtIn = false, origin = CalculationItemOrigin.自動)
        RoomCharge(UnitDraft(Categories.NON_INSURED, 1, listOf(item)), null)
    }

    // ここから、問題の報告（手順 5）

    private fun problemsOf(calculated: Calculated): List<Problem> = buildList {
        val units = calculated.units
        addAll(commonProblems(calculated))
        val combinations = InsuranceCombinations.of(patient.id)
        addAll(insuranceProblems(units, combinations, InsuranceCombinations.usable(combinations, date)))
        addAll(SelfPayProblems.of(units, combinations.map { it.record }, date))
        if (insurance == null) add(BLUE to "入院の保険組合せがないので、自費として計算しています（BR-189）")
        sources.notes.forEach { add(YELLOW to it) }
        sources.infos.forEach { add(BLUE to it) }
        addAll(undecidedProblems(sources.choices, calculated))
        addAll(wardProblems(units, calculated.engine))
        addAll(excludedMedicineProblems(units, calculated.masters))
        addAll(mealProblems(units, calculated.masters))
        addAll(orderProblems(units))
    }

    private fun wardProblems(units: List<UnitWithItems>, engine: RuleEngine): List<Problem> = buildList {
        if (synced[wardKey]?.openConflict != null) add(RED to "同じ日に入院が二つあります。入院料と室料差額を、どちらに計上するかを選んでください")
        if (ownsWard && units.none { it.unit.categoryCode in WARD_FEES }) add(YELLOW to "入院料が算定されていません。病棟の種別、届出、評価を確かめてください")
        if (isBeyondCommunityCare) add(YELLOW to "地域包括ケアの $COMMUNITY_CARE_DAYS 日を超えています（$wardDays 日目）。一般病棟なら特別入院基本料、療養病棟なら療養病棟入院料の入院料 27 の例で算定します。入院料を確かめてください（BR-181）")
        if (ward?.wardType == WardWardType.回復期リハ && wardDays - 1 in RECOVERY_LIMITS) add(BLUE to "回復期リハビリテーション病棟に入って ${wardDays - 1} 日を過ぎました。この患者の状態で算定できる日数の上限（60 日、90 日、150 日、180 日のどれか）を過ぎていないか確かめてください（BR-521）")
        if (dayNumber == LONG_STAY_DAYS + 1 && ward?.wardType in LONG_STAY_WARDS) {
            add(BLUE to if (stay.isOver90DaysExempt) "入院が $LONG_STAY_DAYS 日を超えましたが、例外として登録されています（理由：${stay.over90DaysReason ?: "なし"}）" else "入院が $LONG_STAY_DAYS 日を超えたので、入院料が変わることがあります。一般病棟では、90 日を超えた患者を療養病棟の例で算定すると届け出た病棟、障害者施設等では、特定患者に当たるときです。例外に当たるときは、理由を登録してください（BR-182）")
        }
        if (ward?.wardType == WardWardType.療養) {
            val lacking = listOf("医療区分", "ADL 区分").filter { it !in evaluations }
            if (lacking.isNotEmpty()) add(Problem(YELLOW, "${lacking.joinToString("と")}の評価がないので、入院料を決められません（BR-068）", if (ownsWard) engine.evaluationFinding(lacking) else null))
            else if (ownsWard && units.none { it.unit.categoryCode in WARD_FEES } && listOf(CareEvaluations.CONDITION, CareEvaluations.TREATMENT).any { it !in evaluations })
                add(YELLOW to "医療区分の「疾患・状態」と「処置等」の両方が分からないので、入院料を決められません。二つとも記録してください（BR-522）")
        }
        if (dpcState == DpcDayState.未決定) add(YELLOW to "DPC の分類が決まっていないので、出来高で計算しています")
        if (ownsWard && units.flatMap { it.items }.none(::isRoomCharge)) roomCharge.problem?.let { add(YELLOW to it) }
    }

    /** 入院料に含めた薬に、別に算定できる薬（基本診療料の施設基準等 別表第五の一の二）があるかもしれないこと。患者の病気で決まる薬もあるので、外さずに知らせる */
    private fun excludedMedicineProblems(units: List<UnitWithItems>, masters: ItemMasters): List<Problem> =
        units.flatMap { it.items }.filter { it.bundledBy == CalculationItemBundledBy.入院料 }.mapNotNull { it.medicineMasterId?.let(masters.medicines::getValue) }.filter(::mayBeExcluded).map { it.name }.distinct()
            .map { BLUE to "「$it」は、入院料に含まれない薬（抗悪性腫瘍剤、医療用麻薬、生物学的製剤など）かもしれません。当たるときは「常に出来高」にしてください（BR-519）" }

    private fun mayBeExcluded(medicine: MedicineMaster) = EXCLUDED_CLASSES.any { medicine.listCode?.startsWith(it) == true } || medicine.ingredient?.let { name -> EXCLUDED_INGREDIENTS.any { it in name } } == true

    private fun mealProblems(units: List<UnitWithItems>, masters: ItemMasters): List<Problem> = buildList {
        val expected = meals.countsOf(servings)
        meals.missing(expected + if (ownsWard) meals.environment() else emptyMap()).forEach { add(YELLOW to "「$it」の費用が登録されていないので、計上していません") }
        val actual = units.flatMap { target -> target.items.mapNotNull { item -> item.mealFeeId?.let { masters.meals.getValue(it).kind to target.unit.times } } }.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
        val (ordered, billed) = InpatientMeals.mealCount(expected - meals.missing(expected).toSet()) to InpatientMeals.mealCount(actual)
        if (ordered != billed) add(YELLOW to "食事の回数が、オーダーでは $ordered 食、カレンダーでは $billed 食です。取り込んだ後の変更は、自動では反映されません（BR-180）")
    }

    /** BR-178：取り込んだ後の変更は、ここに示すだけにする */
    private fun orderProblems(units: List<UnitWithItems>): List<Problem> = buildList {
        val withUnits = units.mapNotNull { it.unit.costInvocationId }.toSet()
        sources.unapproved.forEach { add(YELLOW to "${it.kind}のオーダーが「${it.status}」なので、取り込んでいません") }
        sources.unperformed.forEach { add(YELLOW to "${it.kind}のオーダーに、部門の実施の記録がないので、取り込んでいません（BR-179）") }
        sources.waitingInjections.forEach { _ -> add(YELLOW to "注射に、実施の記録がないものがあります（BR-125）") }
        sources.sources.filter { it.key !in synced }.forEach { add(YELLOW to "取り込んだ後に増えた費用があります（${it.order.kind}）。取り込み直してください（BR-178）") }
        synced.filterValues { it.openConflict?.reason == CostSyncConflictReason.手動入力との重複 }.forEach { _ -> add(RED to "手で入れた項目と、同じ内容のオーダーがあります。取り込むかどうかを選んでください") }
        for (source in sources.sources.filter { it.order.kind in WITHOUT_CODE }) {
            val sync = synced[source.key] ?: continue
            if (source.drafts.isEmpty() && sync.invocation.id !in withUnits) source.missing.forEach { add(YELLOW to it) }
            // リハビリは、単位数の違いと合わせて、後で比べる
            if (source.order.kind != OrderKind.リハビリ && sync.openConflict == null && sync.resolution != CostSyncConflictResolution.取り込まない) {
                changedCost(source.order, source.drafts, units.filter { it.unit.costInvocationId == sync.invocation.id })?.let { add(YELLOW to it) }
            }
        }
        addAll(changedOrders(withUnits, units))
    }

    private fun changedOrders(withUnits: Set<Long>, units: List<UnitWithItems>): List<Problem> = buildList {
        val current = sources.sources.associateBy { it.key }
        val orders = OrderTable.listByIds(synced.keys.filter { it.kind == CostInvocationSourceKind.オーダー }.map { it.id })
        val changes = OrderStatusHistoryTable.list { (OrderStatusHistoryTable.orderId inList orders.keys) and OrderStatusHistoryTable.changes.isNotNull() }.groupBy { it.orderId }
        for ((key, source) in synced.filterKeys { it.kind != CostInvocationSourceKind.病棟の設定 }) {
            val hasUnits = source.invocation.id in withUnits
            if (key.kind == CostInvocationSourceKind.実施記録) {
                if (hasUnits && key !in current) add(YELLOW to "取り込んだ後に、注射の実施が取り消されています（BR-178）")
                continue
            }
            val order = orders.getValue(key.id)
            // 食事は、回数で比べる
            if (order.kind == OrderKind.食事) continue
            val changedAt = changes[order.id].orEmpty().filter { it.changedAt > source.request.requestedAt }.maxOfOrNull { it.changedAt }
            when {
                order.status in Orders.CLOSED -> if (hasUnits) add(YELLOW to "取り込んだ後に、${order.kind}のオーダーが取り消されています（BR-178）")
                key !in current -> if (hasUnits) add(YELLOW to "取り込んだ後に、${order.kind}の日付か実施の記録が変わっています（BR-178）")
                order.kind == OrderKind.リハビリ -> {
                    val drafts = current.getValue(key).drafts
                    val own = units.filter { it.unit.costInvocationId == source.invocation.id }
                    fun unitsOf(items: List<CalculationItem>) = items.filter { it.commentMasterId == null && it.medicalProcedureMasterId !in sources.rehabilitationAdditions }.fold(BigDecimal.ZERO) { sum, it -> sum + it.quantity }
                    val expected = unitsOf(drafts.flatMap { it.items })
                    val billed = unitsOf(own.flatMap { it.items }.filter { it.origin == CalculationItemOrigin.取り込み })
                    if (expected.compareTo(billed) == 0) changedCost(order, drafts, own)?.takeIf { hasUnits }?.let { add(YELLOW to "$it（BR-178）") }
                    else add(YELLOW to "リハビリの単位数が、記録では ${expected.toLong()}、カレンダーでは ${billed.toLong()} です（BR-178）")
                }
                changedAt != null -> add(YELLOW to "取り込んだ後に、${order.kind}のオーダーが変わっています（${changedAt.atZoneSameInstant(JST).format(CHANGED_AT)}、BR-178）")
            }
        }
    }

    companion object {
        private const val COMMUNITY_CARE_DAYS = 60
        private const val LONG_STAY_DAYS = 90
        private val LONG_STAY_WARDS = setOf(WardWardType.一般, WardWardType.障害者施設等)

        /** 回復期リハビリテーション病棟で算定できる日数の上限（基本診療料の施設基準等 別表第九） */
        private val RECOVERY_LIMITS = setOf(60, 90, 150, 180)

        /** 薬価基準のコードの先頭。42 腫瘍用薬、81 と 82 麻薬、625 抗ウイルス剤、634 血液製剤類、342 腹膜透析用剤 */
        private val EXCLUDED_CLASSES = listOf("42", "81", "82", "625", "634", "342")

        /** 生物学的製剤、ヤヌスキナーゼ阻害薬、HIF-PH 阻害剤の成分の名前に付く語 */
        private val EXCLUDED_INGREDIENTS = listOf("遺伝子組換え", "シチニブ", "フィルゴチニブ", "デュスタット")
        private const val WARD_CATEGORY = "9"
        private val IMPORTS = setOf(AccountingRevisionTrigger.自動取り込み, AccountingRevisionTrigger.手動取り込み)
        private val FIXED_CATEGORIES = setOf(Categories.NON_INSURED, Categories.MEAL)
        private const val SPECIFIC_WARD_FEE = "92"
        private val WARD_FEES = setOf("90", SPECIFIC_WARD_FEE)
        private const val NO_ACCOUNTING = 0L
        private val CHANGED_AT = DateTimeFormatter.ofPattern("M/d HH:mm")
    }
}
