package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.billing.AccountingProblemReportSeverity.`赤（確定できない）` as RED
import com.sunlightjetrans.kurasecon.medi.billing.AccountingProblemReportSeverity.`青（要確認）` as BLUE
import com.sunlightjetrans.kurasecon.medi.billing.AccountingProblemReportSeverity.`黄（請求に問題のおそれ）` as YELLOW
import com.sunlightjetrans.kurasecon.medi.karte.AccidentPaymentRouteMethod
import com.sunlightjetrans.kurasecon.medi.karte.ClinicalDocumentTypeTable
import com.sunlightjetrans.kurasecon.medi.karte.DiseaseMasterTable
import com.sunlightjetrans.kurasecon.medi.karte.Diseases
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationStatus
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationTable
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinations
import com.sunlightjetrans.kurasecon.medi.karte.LicensedBeds
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientDisease
import com.sunlightjetrans.kurasecon.medi.karte.PatientDiseaseScope
import com.sunlightjetrans.kurasecon.medi.karte.PatientDiseaseStatus
import com.sunlightjetrans.kurasecon.medi.karte.PatientTrafficAccidentStatus
import com.sunlightjetrans.kurasecon.medi.karte.TrafficAccidents
import com.sunlightjetrans.kurasecon.medi.karte.period
import com.sunlightjetrans.kurasecon.medi.order.EquipmentMasterPriceType
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMaster
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterItemKind
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterPointType
import com.sunlightjetrans.kurasecon.medi.order.Order
import com.sunlightjetrans.kurasecon.medi.order.OrderKind
import com.sunlightjetrans.kurasecon.medi.order.OrderRpDispensing
import com.sunlightjetrans.kurasecon.medi.order.OrderRpDosageForm
import com.sunlightjetrans.kurasecon.medi.order.OrderView
import com.sunlightjetrans.kurasecon.medi.order.Prescription
import com.sunlightjetrans.kurasecon.medi.order.RpView
import java.math.BigDecimal
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** 会計で見つけた問題。[finding] があれば、診察と病棟の手がかりにもなる。[hintKey] は、同じ手がかりへの答えを並べるために使う */
data class Problem(val severity: AccountingProblemReportSeverity, val message: String, val finding: Finding? = null, val hintKey: String? = finding?.key)

/** 手がかりにならない問題を、短く書く */
infix fun AccountingProblemReportSeverity.to(message: String) = Problem(this, message)

/** ある日の会計を直すときの、外来と入院に共通の部分。計算の順序は、費用の取得、包括の判定、点数の計算（BR-153） */
abstract class AccountingWork(val patient: Patient, val date: LocalDate, val catalog: MasterCatalog) {
    /** この日の算定単位。回数は、この日の分 */
    abstract fun units(): List<UnitWithItems>
    abstract fun addUnit(draft: UnitDraft, combinationId: Long, invocationId: Long?, claimType: CalculationUnitClaimType = CalculationUnitClaimType.自動): CalculationUnit
    abstract fun removeEmptyUnits()

    /** これから入れる算定単位 */
    protected class NewUnit(val draft: UnitDraft, val combinationId: Long, val invocationId: Long?)

    /** 算定単位をまとめて入れる */
    protected open fun addUnits(targets: List<NewUnit>) = targets.forEach { addUnit(it.draft, it.combinationId, it.invocationId) }

    /** 保険組合せを指定していないときに使う */
    abstract val defaultCombinationId: Long

    /** 自動で付ける算定単位の保険組合せ */
    protected abstract fun combinationForAutomatic(units: List<UnitWithItems>): Long

    private val accidentCombinations: Map<Long, Long> by lazy { AccidentAccountings.currentCombinations(patient.id, date) }

    /** 事故の組合せは、その日の支払方法のものに読み替える。オーダーを出した後に、支払方法が変わることがある（BR-355） */
    protected fun currentCombination(id: Long): Long = accidentCombinations[id] ?: id

    /** 事故の分を、その日の支払方法の組合せに移す */
    fun followPaymentRoute() = units().forEach {
        val current = currentCombination(it.unit.insuranceCombinationId)
        if (current != it.unit.insuranceCombinationId) CalculationUnitTable.overwrite(it.unit.copy(insuranceCombinationId = current))
    }

    /** 入院の何日目か。外来では空 */
    protected open val dayNumber: Int? = null

    /** ルールで付け直す項目か */
    protected open fun isRefreshed(item: CalculationItem) = item.origin == CalculationItemOrigin.自動

    /** 条件を満たしても、自動では付けない行為がある */
    protected open fun allowsAutomatic(procedure: MedicalProcedureMaster) = true

    /** この日の、承認された記録の本文 */
    protected abstract fun recordTexts(): RecordTexts

    /** この日の手がかりのうち、「行っていない」と答えたもの */
    protected abstract fun notDoneHints(): List<CalculationHint>

    /** 算定ナビを使い始めているか。使っていなければ、会計の結果は使う前と変わらない（NFR-056） */
    protected val usesHints by lazy { HintStart.isStartedOn(date) }
    protected val records by lazy { if (usesHints) recordTexts() else null }

    protected val hintSettings by lazy { if (usesHints) catalog.hintSettingsOn(date) else HintSettings.NONE }

    /** 「行っていない」と答えた項目。自動では付けない（BR-431） */
    private val notDone: Map<String, CalculationHint> by lazy { if (usesHints) notDoneHints().filter { it.procedureCode != null }.associateBy { it.procedureCode!! } else emptyMap() }

    fun removeItems(items: List<CalculationItem>) {
        CalculationItemTable.removeAll(items.map { it.id })
        removeEmptyUnits()
    }

    protected fun sourceOf(item: CalculationItem): List<Long?>? =
        listOf(item.medicalProcedureMasterId, item.medicineMasterId, item.equipmentMasterId, item.nonInsuredServiceId).takeIf { ids -> ids.count { it != null } == 1 }

    /** 診療日に続いている、確定した病名と疑いの病名 */
    protected fun diseasesOf(excluded: PatientDiseaseScope): List<PatientDisease> = Diseases.of(patient.id).filter {
        it.status == PatientDiseaseStatus.承認済 && it.scope != excluded && it.startDate <= date && (it.endDate == null || it.endDate >= date)
    }

    protected fun diseaseFacts(all: List<PatientDisease>): Map<String, Set<String>> {
        val masters = DiseaseMasterTable.listByIds(all.map { it.diseaseMasterId })
        val diseases = all.filter { !it.isSuspected }
        // BR-063：特定疾患は、主病のときだけ当てはまる
        val isSpecific = diseases.any { it.isMain && masters.getValue(it.diseaseMasterId).isSpecificDisease }
        return mapOf(
            "主病" to diseases.filter { it.isMain }.flatMap { listOf(it.displayName, masters.getValue(it.diseaseMasterId).name) }.toSet(),
            "病名" to diseases.flatMap { listOf(it.displayName, masters.getValue(it.diseaseMasterId).name) }.toSet() + setOfNotNull("特定疾患".takeIf { isSpecific }),
            "病名コード" to diseases.map { masters.getValue(it.diseaseMasterId).code }.toSet(),
            // ICD-10 の章の文字と、3 桁の分類。疑いの病名も入れる（BR-539）
            "病名の分類" to masters.values.mapNotNull { it.icd10Code }.flatMap { listOf(it.take(1), it.take(ICD_CATEGORY)) }.toSet(),
        )
    }

    /** 取り込んだオーダーと、作成した文書の種類から求める事実 */
    protected fun orderFacts(views: List<OrderView>, documentTypeIds: List<Long?>): Map<String, Set<String>> {
        val rps = views.flatMap { (it.content as? Prescription)?.rps.orEmpty() }
        val types = documentTypeIds.toSet()
        return mapOf(
            "実施" to views.map { it.order.kind.name }.toSet() + rps.mapNotNull { it.rp.dispensing }.map { if (it == OrderRpDispensing.院内) "院内処方" else "院外処方" },
            "記録" to ClinicalDocumentTypeTable.listByIds(types.filterNotNull()).values.map { it.name }.toSet() + setOfNotNull("診療録".takeIf { null in types }),
            "院内処方の剤形" to rps.filter { it.rp.dispensing == OrderRpDispensing.院内 }.map { it.rp.dosageForm.name }.toSet(),
            "院内処方の薬" to drugClassesOf(rps.filter { it.rp.dispensing == OrderRpDispensing.院内 }),
            "内服薬の種類数" to setOf(internalMedicines(rps).toString()),
            "処方日数" to setOfNotNull(rps.filter { it.rp.dosageForm == OrderRpDosageForm.内用 && !it.rp.isAsNeeded }.mapNotNull { it.rp.days }.maxOrNull()?.toString()),
        )
    }

    /** 麻薬等加算の対象になる薬。医薬品マスターで分かるのは、麻薬だけ */
    protected fun drugClassesOf(rps: List<RpView>): Set<String> = setOfNotNull("麻薬".takeIf { rps.any { rp -> rp.items.any { it.isNarcotic } } })

    /** この日に実施した注射から求める事実。[given] は、実施の記録 1 件に一つ */
    protected fun injectionFacts(given: List<RpView>): Map<String, Set<String>> {
        val methods = given.groupBy { InjectionMethod.of(it.rp.injectionTechnique) }
        val drips = methods[InjectionMethod.点滴].orEmpty().flatMap { it.items }.map { it.item }.filter { it.facilityMedicineId != null }
        val (measured, others) = drips.partition { it.unit.equals("mL", ignoreCase = true) }
        val volume = measured.fold(BigDecimal.ZERO) { sum, it -> sum + it.dose }
        return mapOf(
            "注射の方法" to methods.keys.mapNotNull { it?.label }.toSet(),
            // 単位が mL でない薬があるときは、ほかの薬だけで足りているときしか量が分からない
            "点滴の量" to setOfNotNull(if (drips.isEmpty()) null else if (others.isNotEmpty() && volume < ENOUGH_VOLUME) "不明" else volume.toPlainString()),
            "皮内・皮下・筋肉内注射の回数" to setOf(methods[InjectionMethod.皮下など].orEmpty().size.toString()),
            "静脈内注射の回数" to setOf(methods[InjectionMethod.静脈内].orEmpty().size.toString()),
        )
    }

    /** 医療機関の規模から求める事実。病院は、病床が 20 以上のもの（医療法第 1 条の 5） */
    protected fun institutionFacts(beds: LicensedBeds): Map<String, Set<String>> {
        val count = beds.countOn(date)
        return mapOf("許可病床数" to setOf(count.toString()), "一般病床数" to setOf(beds.generalOn(date).toString()), "医療機関の種別" to setOf(if (count >= HOSPITAL_BEDS) "病院" else "診療所"))
    }

    /** 最後の初診料からの日数と、最後の退院からの月数。なければ空 */
    protected fun elapsedFacts(firstVisit: LocalDate?): Map<String, Set<String>> {
        val discharged = Hospitalizations.ofPatient(patient.id).filter { it.status == HospitalizationStatus.退院済 }.mapNotNull { it.dischargedOn }.filter { it <= date }.maxOrNull()
        return mapOf("初診からの日数" to setOfNotNull(firstVisit?.let { ChronoUnit.DAYS.between(it, date).toString() }), "退院からの月数" to setOfNotNull(discharged?.let { ChronoUnit.MONTHS.between(it, date).toString() }))
    }

    /** BR-155：頓用を除く内服薬の種類。14 日以内の臨時の投薬は数えない。1 日分の薬価が 205 円以下の剤は、薬がいくつあっても 1 種類とする */
    private fun internalMedicines(rps: List<RpView>): Int {
        val counted = regularRps(rps).map { rp -> rp.items.filter { it.item.facilityMedicineId != null } }.filter { it.isNotEmpty() }
        if (counted.all { it.size == 1 }) return counted.flatten().distinctBy { it.code }.size
        val prices = MasterCatalog().medicinesOn(counted.flatten().map { it.code }, date)
        val (cheap, others) = counted.partition { rp -> rp.size > 1 && rp.all { it.code in prices } && rp.sumOf { prices.getValue(it.code).price * (it.item.billingQuantity ?: it.item.dose) } <= ONE_KIND_PRICE }
        return cheap.size + others.flatten().distinctBy { it.code }.size
    }

    private fun regularRps(rps: List<RpView>): List<RpView> = rps
        .filter { it.rp.dosageForm == OrderRpDosageForm.内用 && !it.rp.isAsNeeded && !(it.rp.isExcludedFromPolypharmacy && (it.rp.days ?: 0) <= TEMPORARY_DAYS) }

    /** 使えない保険組合せの問題 */
    protected fun insuranceProblems(units: List<UnitWithItems>, combinations: List<InsuranceCombinations.Combination>, usable: List<InsuranceCombinations.Combination>): List<Problem> {
        val used = units.map { it.unit.insuranceCombinationId }.toSet()
        return combinations.filter { it.record.id in used && it !in usable }.map { RED to "保険組合せ「${it.record.name}」は、診療日に使えません" }
    }

    protected fun presentIn(units: List<UnitWithItems>, masters: ItemMasters): List<CountedProcedure> = units.filter { it.unit.claimType != CalculationUnitClaimType.算定しない }
        .flatMap { target -> target.items.mapNotNull { item -> masters.procedureOf(item)?.let { it to PastCalculations.countOf(item.quantity, target.unit.times, it.isMeasured) } } }
        .groupBy { it.first.code }.map { (code, all) -> CountedProcedure.of(all.first().first, all.sumOf { it.second }) }

    /** 自動で付けた項目（★）をいったん外し、条件を満たすものを付け直す */
    protected fun refreshAutomatic(engine: () -> RuleEngine) {
        removeItems(units().flatMap { it.items }.filter(::isRefreshed))
        val rules = engine()
        val dropped = mutableSetOf<String>()
        // 自動で付けた行為が、次の加算の前提になることがある
        repeat(MAX_CHAIN) {
            val units = units()
            val masters = ItemMasters.of(units.flatMap { it.items })
            val present = presentIn(units, masters)
            replaceProcedures(rules, units, masters, present)
            val suggestions = rules.suggestions(present)
            val procedures = catalog.proceduresOn(suggestions.map { it.code }, date).filterValues { allowsAutomatic(it) && it.code !in notDone && it.code !in dropped }
            dropped += untakable(units, masters, procedures, rules.knownPairs(present + procedures.values.map { CountedProcedure.of(it) }))
            val found = suggestions.filter { it.code in procedures && it.code !in dropped }
            if (found.isEmpty()) return
            addUnits(found.flatMap { add(it, procedures.getValue(it.code), units, masters) })
        }
    }

    /** 自動で付ける項目どうしが一緒に取れないときの、付けないほう。職員が足した項目とオーダーの項目は変えず、例外のある組も付けたままにする（BR-507）。含まれる項目は、付けて 0 点で示す */
    private fun untakable(units: List<UnitWithItems>, masters: ItemMasters, found: Map<String, MedicalProcedureMaster>, known: Set<Set<String>>): Set<String> {
        if (found.isEmpty()) return emptySet()
        val relations = catalog.relationsOn(date) ?: return emptySet()
        val automatic = units.flatMap { it.items }.filter(::isRefreshed).mapNotNull(masters::procedureOf).associateBy { it.code } + found
        val excluded = mutableSetOf<String>()
        for (pair in relations.exclusionsAmong(automatic.keys.toSet()).filter { !it.hasException && setOf(it.code, it.other) !in known }) {
            if (pair.code in excluded || pair.other in excluded) continue
            val loser = when (pair.kept) {
                ProcedureExclusionKept.この項目 -> pair.other
                ProcedureExclusionKept.相手 -> pair.code
                // どちらか一方だけなら、点数の高いほうを残す
                ProcedureExclusionKept.どちらか -> listOf(pair.code, pair.other).minWith(compareBy({ automatic.getValue(it).points }, { it }))
            }
            // 先に付けたものは外さない。外すと、その項目を前提にした加算だけが残る
            excluded += if (loser in found) loser else if (pair.code in found) pair.code else if (pair.other in found) pair.other else continue
        }
        return excluded
    }

    /** 今ある算定単位に入れられなければ、新しく入れる算定単位を返す */
    private fun add(suggestion: RuleEngine.Suggestion, procedure: MedicalProcedureMaster, units: List<UnitWithItems>, masters: ItemMasters): List<NewUnit> {
        val item = CalculationItem(calculationUnitId = 0, medicalProcedureMasterId = procedure.id, quantity = BigDecimal.ONE, isBroughtIn = false, origin = CalculationItemOrigin.自動)
        // 前提となる行為があれば、同じ算定単位に入れる
        val base = suggestion.related?.let { code -> units.firstOrNull { unit -> unit.items.any { masters.procedureOf(it)?.code == code } } }
        val category = Categories.of(procedure.categoryCode)
        // 通則の割合は、掛ける相手のある算定単位の、それぞれに入れる（BR-529）
        if (procedure.rateSections != null) {
            val targets = RateTargets(procedure.rateSections)
            units.filter { unit -> unit.items.any { item -> masters.procedureOf(item)?.let { it in targets } == true } }.forEach { CalculationItemTable.add(item.copy(calculationUnitId = it.unit.id)) }
            return emptyList()
        }
        // 基本の行為と診療識別が違う加算（物価対応料など）は、別の算定単位にする
        if (base != null && base.unit.categoryCode == category) {
            CalculationItemTable.add(item.copy(calculationUnitId = base.unit.id))
        } else if (procedure.pointType == MedicalProcedureMasterPointType.割合加算 || procedure.pointType == MedicalProcedureMasterPointType.割合減算) {
            // 割合は、同じ診療識別の算定単位の合計に、保険組合せごとに掛ける
            return units.filter { it.unit.categoryCode == category }.map { it.unit.insuranceCombinationId }.distinct().map { NewUnit(UnitDraft(category, 1, listOf(item)), it, null) }
        } else if (procedure.pointType == MedicalProcedureMasterPointType.減点) {
            // BR-504：引く元がある算定単位に入れる。元がなければ付けない
            units.firstOrNull { it.unit.categoryCode == category && it.items.any { item -> masters.procedureOf(item)?.pointType == MedicalProcedureMasterPointType.点数 } }?.let { CalculationItemTable.add(item.copy(calculationUnitId = it.unit.id)) }
        } else {
            return listOf(NewUnit(UnitDraft(category, 1, listOf(item)), combinationForAutomatic(units), null))
        }
        return emptyList()
    }

    private fun replaceProcedures(engine: RuleEngine, units: List<UnitWithItems>, masters: ItemMasters, present: List<CountedProcedure>) {
        val replacements = engine.replacements(present)
        if (replacements.isEmpty()) return
        val procedures = catalog.proceduresOn(replacements.values, date)
        for (item in units.flatMap { it.items }.filter { it.origin != CalculationItemOrigin.手動 }) {
            val new = replacements[masters.procedureOf(item)?.code]?.let(procedures::get) ?: continue
            CalculationItemTable.overwrite(item.copy(medicalProcedureMasterId = new.id))
        }
    }

    /** 包括を判定し、点数を計算した結果 */
    protected class Calculated(val units: List<UnitWithItems>, val masters: ItemMasters, val present: List<CountedProcedure>, val engine: RuleEngine, val fees: AccidentFees?)

    /**
     * 行為のない薬と器材を含む入院料（BR-519）。同じ算定単位に行為があれば、その行為も入院料に含まれるときだけにする。
     * 退院時に出した薬は、含まれない（入院料等の通則の通知 10）
     */
    protected fun supplyFees(target: UnitWithItems, item: CalculationItem, masters: ItemMasters, bundles: Map<String, CalculationItemBundledBy>, wardFees: Map<Char, List<MedicalProcedureMaster>>): List<MedicalProcedureMaster> {
        if (wardFees.isEmpty() || (item.medicineMasterId == null && item.equipmentMasterId == null) || isForDischarge(target)) return emptyList()
        val procedures = target.items.mapNotNull(masters::procedureOf)
        if (procedures.any { bundles[it.code] != CalculationItemBundledBy.入院料 }) return emptyList()
        val part = procedures.firstNotNullOfOrNull { it.sectionCode?.firstOrNull() } ?: PARTS[target.unit.categoryCode.firstOrNull()] ?: return emptyList()
        return wardFees[if (target.unit.categoryCode == Categories.HOME) 'C' else part].orEmpty()
    }

    /** 退院した後に使う薬のオーダーか */
    protected open fun isForDischarge(target: UnitWithItems) = false

    /** [otherBundle] は、ルールのほかに項目を包括するもの（DPC） */
    protected fun calculate(engine: RuleEngine, otherBundle: (UnitWithItems, CalculationItem, ItemMasters) -> CalculationItemBundledBy? = { _, _, _ -> null }): Calculated {
        val stored = units()
        val fees = AccidentFees.of(stored, date)
        val before = fees?.replace(stored, ItemMasters.of(stored.flatMap { it.items })) ?: stored
        val masters = ItemMasters.of(before.flatMap { it.items })
        val present = presentIn(before, masters)
        val bundles = engine.bundles(present)
        val wardFees = engine.wardFeesIncluding(present)
        val judged = before.map { target ->
            target.copy(
                items = target.items.map { item ->
                    val bundle = if (target.unit.claimType == CalculationUnitClaimType.常に出来高) null else otherBundle(target, item, masters) ?: if (supplyFees(target, item, masters, bundles, wardFees).isNotEmpty()) CalculationItemBundledBy.入院料 else bundles[masters.procedureOf(item)?.code]
                    if (bundle == item.bundledBy) item else item.copy(bundledBy = bundle).also(CalculationItemTable::overwrite)
                },
            )
        }
        val bundled = fees?.assignColumns(judged, masters, date) ?: judged
        val calculator = PointCalculator(masters, engine.adjustments(present), SpecialPrices.of(before.flatMap { it.items }, masters.medicines, date), AccidentRates.of(before.map { it.unit }, dayNumber))
        val points = calculator.pointsOf(bundled)
        val medicinePoints = if (fees?.usesLiability(bundled) == true) calculator.pointsOf(bundled) { it.statementColumn == StatementColumn.薬剤等 } else emptyMap()
        val units = bundled.map { target ->
            val unit = target.unit.copy(points = points.getValue(target.unit.id), isAutoCalculated = target.items.isNotEmpty() && target.items.all { it.origin == CalculationItemOrigin.自動 }, feeAmount = AccidentFees.yenOf(target.items.filter { calculator.isCounted(target.unit, it) }).setScale(2),
                medicinePoints = medicinePoints[target.unit.id] ?: 0)
            if (unit != target.unit) CalculationUnitTable.overwrite(unit)
            target.copy(unit = unit)
        }
        return Calculated(units, masters, present, engine, fees)
    }

    /** 照射、輸血、リハビリの費用が、いまの記録から求めたものと違うか。照射と輸血はほかのオーダーと合わせて数えるので、後から実施した分で変わることがある */
    protected fun changedCost(order: Order, expected: List<UnitDraft>, billed: List<UnitWithItems>): String? {
        if (order.kind !in WITHOUT_CODE) return null
        fun contentOf(items: List<CalculationItem>) = items.filter { it.origin == CalculationItemOrigin.取り込み }.map { listOf(sourceOf(it), it.quantity.stripTrailingZeros(), it.ratePercent, it.commentValue) }.groupingBy { it }.eachCount()
        if (contentOf(expected.flatMap { it.items }) == contentOf(billed.flatMap { it.items })) return null
        return "${order.kind}のオーダーの費用が、いまの実施の内容から求めたものと違います。取り込み直すか、確かめてください（オーダー ${order.id}）"
    }

    /** 区分の項目を職員が足すまで、項目を選ぶように知らせる（BR-527） */
    protected fun undecidedProblems(choices: List<UndecidedProcedure>, calculated: Calculated): List<Problem> {
        val present = calculated.units.flatMap { it.items }.mapNotNull { calculated.masters.procedureOf(it)?.sectionCode }.toSet()
        return choices.filter { it.section !in present }.map { BLUE to it.message }.distinct()
    }

    /** 外来と入院のどちらでも調べる問題 */
    protected fun commonProblems(calculated: Calculated): List<Problem> = buildList {
        val masters = calculated.masters
        val items = calculated.units.flatMap { it.items }
        addAll(masterProblems(items, masters))
        calculated.fees?.let { addAll(it.problems(calculated.units, masters, date)) }
        addAll(accidentProblems(calculated))
        val unconsented = items.filter { it.unitPrice == null }.mapNotNull { it.nonInsuredServiceId }.map(masters.services::getValue).filter { it.needsConsent }.distinct()
        if (unconsented.isNotEmpty()) {
            val consented = UninsuredConsents.collectibleOn(patient.id, date).map { it.nonInsuredServiceId }
            unconsented.filter { it.id !in consented }.forEach { add(RED to "「${it.name}」の同意がないので、徴収できません") }
        }
        val claimed = claimedCodes(calculated)
        for ((code, judgement) in calculated.engine.judgeAll(calculated.present)) {
            val name = calculated.present.first { it.code == code }.name
            (judgement.problems + judgement.lacks).forEach { add(Problem(YELLOW, "「$name」：${it.message}", it.finding.takeIf { code in claimed })) }
            judgement.notes.forEach { add(BLUE to "「$name」：$it") }
            notDone[code]?.let { add(Problem(YELLOW, "「$name」：${answererOf(it)}が『行っていない』と答えました（BR-431）", hintKey = it.hintKey)) }
        }
        addAll(relationProblems(calculated))
        addAll(itemProblems(calculated, claimed))
        if (usesHints) addAll(institutionProblems(calculated, InstitutionHintRules.effectiveOn(date, claimed + claimedMedicines(calculated))))
        addAll(omissionProblems(calculated))
        items.filter { it.origin == CalculationItemOrigin.手動 && it.commentMasterId == null }.map(masters::nameOf).distinct().forEach { add(BLUE to "「$it」は会計で追加した項目です。診療録に記載があるか確かめてください（BR-149）") }
    }

    /** この会計の番号。入院では 0 */
    protected open val accountingId: Long = 0

    /** 国のマスターの列でわかる、点数の入れ忘れ、元になる項目のない加算、届出の要る項目（BR-509～511） */
    private fun itemProblems(calculated: Calculated, claimed: Set<String>): List<Problem> = buildList {
        val counted = calculated.units.flatMap { target -> target.items.filter { PointCalculator.isCounted(target.unit, it) } }
        val unpriced = counted.filter { item -> item.quantity <= BigDecimal.ONE && calculated.masters.procedureOf(item)?.pointType == MedicalProcedureMasterPointType.手入力 }.map(calculated.masters::nameOf).distinct()
        unpriced.forEach { add(RED to "「$it」は、点数を計算できません。数量に点数を入れてください（BR-511）") }
        val purchased = counted.filter { item -> item.quantity <= BigDecimal.ONE && item.equipmentMasterId?.let(calculated.masters.equipment::getValue)?.priceType == EquipmentMasterPriceType.購入価格 }.map(calculated.masters::nameOf).distinct()
        purchased.forEach { add(RED to "「$it」は、価格が決まっていません。数量に、買った価格（円）を入れてください（BR-517）") }
        val present = calculated.present.filter { it.code in claimed }
        val additions = present.filter { it.master?.itemKind == MedicalProcedureMasterItemKind.加算 && it.section != null }
        val bases = calculated.present.filter { it.master?.itemKind == MedicalProcedureMasterItemKind.基本 || it.isCombined }.mapNotNull { it.section }.toSet()
        val alone = additions.filter { it.section !in bases }
        if (alone.isNotEmpty()) {
            // 元になる項目を、今月のほかの日に算定していることがある
            val before = catalog.proceduresOn(calculated.engine.recent.codes, date).values.mapNotNull { it.sectionCode }.toSet()
            val withBase = catalog.sectionsWithBase(alone.map { it.section!! }.toSet())
            alone.filter { it.section in withBase && it.section !in before }.forEach { add(YELLOW to "「${it.name}」は加算ですが、元になる ${it.section} の項目がありません（BR-510）") }
        }
        val checked = calculated.engine.checkedStandards(calculated.present)
        val automatic = calculated.units.flatMap { it.items }.filter { it.origin == CalculationItemOrigin.自動 }.mapNotNull { calculated.masters.procedureOf(it)?.code }.toSet()
        val notified = present.filter { it.master?.needsNotification == true && it.master.facilityCriterion == null && it.code !in checked && it.code !in automatic }.map { it.name }
        if (notified.isNotEmpty()) add(BLUE to "施設基準の届出が要る項目です。届け出ているか確かめてください：${notified.joinToString("、")}（BR-509）")
    }

    /** 一緒に取れない項目、含まれる項目、回数の表で調べる（BR-505）。点数に入れない項目は調べない */
    private fun relationProblems(calculated: Calculated): List<Problem> {
        val relations = catalog.relationsOn(date) ?: return emptyList()
        val counted = calculated.units.flatMap { target -> target.items.filter { PointCalculator.isCounted(target.unit, it) } }.mapNotNull { calculated.masters.procedureOf(it)?.code }.toSet()
        val present = calculated.present.filter { it.code in counted }
        return RelationCheck(relations, catalog, patient.id, accountingId, date).problems(present, calculated.engine.recent, calculated.engine.knownPairs(calculated.present), calculated.engine.countedByRules(calculated.present))
    }

    /** 手がかりを出してよい項目。包括されるものと、労災と自賠責の分は出さない（BR-412） */
    private fun claimedItems(calculated: Calculated): List<CalculationItem> =
        calculated.units.filter { !isAccident(calculated, it.unit.insuranceCombinationId) }.flatMap { target -> target.items.filter { PointCalculator.isCounted(target.unit, it) } }

    private fun claimedCodes(calculated: Calculated): Set<String> = claimedItems(calculated).mapNotNull { calculated.masters.procedureOf(it)?.code }.toSet()
    private fun claimedMedicines(calculated: Calculated): Set<String> = claimedItems(calculated).mapNotNull { it.medicineMasterId?.let(calculated.masters.medicines::getValue)?.code }.toSet()

    /** 自院の手がかり（UC-094）。知らせるだけで、自動算定にも、赤の問題にも使わない（BR-425） */
    private fun institutionProblems(calculated: Calculated, rules: List<InstitutionHintRule>): List<Problem> {
        val told = toldRules(calculated, rules)
        val sources = InstitutionHintRules.sourcesOf(told)
        val medicines = calculated.masters.medicines.values.associate { it.code to it.name }
        return told.map { rule ->
            val name = calculated.present.firstOrNull { it.code == rule.procedureCode }?.name ?: medicines[rule.medicineCode]
            Problem(YELLOW, "「$name」：${rule.message}（自院の手がかり）", Finding(CalculationHintKind.請求できないおそれ, rule.procedureCode, "自院:${rule.id}", rule.message, sources.getValue(rule.id), rule.responsibleRole, institutionRuleId = rule.id))
        }
    }

    private fun toldRules(calculated: Calculated, rules: List<InstitutionHintRule>): List<InstitutionHintRule> {
        if (rules.isEmpty()) return emptyList()
        val (procedures, medicines) = claimedCodes(calculated) to claimedMedicines(calculated)
        return rules.filter { rule -> (rule.procedureCode in procedures || rule.medicineCode in medicines) && calculated.engine.meets(RuleRequirement.parse(rule.requirement), rule.procedureCode, calculated.present) }
    }

    /** いまの会計に当てはめると、[rule] の手がかりが出るか。何も書き込まない（UC-094 手順 4） */
    fun isTold(rule: InstitutionHintRule): Boolean {
        val stored = units()
        val masters = ItemMasters.of(stored.flatMap { it.items })
        return toldRules(Calculated(stored, masters, presentIn(stored, masters), currentEngine(), AccidentFees.of(stored, date)), listOf(rule)).isNotEmpty()
    }

    /** いまの記録とオーダーから求めた事実で、ルールを調べる */
    protected abstract fun currentEngine(): RuleEngine

    private fun isAccident(calculated: Calculated, combinationId: Long) = calculated.fees?.combinations?.get(combinationId)?.let(AccidentSystem::of) != null

    /** 外来の手がかりに答えられるのは医師だけ（UC-090 A5） */
    private fun answererOf(hint: CalculationHint) = if (hint.sessionId != null) ResponsibleRole.医師 else hint.responsibleRole

    private fun omissionProblems(calculated: Calculated): List<Problem> = buildList {
        val suggested = calculated.engine.suggestions(calculated.present).map { it.code }
        val omitted = calculated.engine.omissions(calculated.present)
        val isAccident = omitted.isNotEmpty() && isAccident(calculated, combinationForAutomatic(calculated.units))
        for ((code, procedure) in catalog.proceduresOn(suggested + (omitted.keys - suggested.toSet()), date).filterValues(::allowsAutomatic)) {
            val answered = notDone[code]
            if (answered != null) {
                if (code in suggested) add(Problem(BLUE, "「${procedure.name}」は、${answererOf(answered)}が『行っていない』と答えたので、自動では算定していません（BR-431）", hintKey = answered.hintKey))
                continue
            }
            val finding = omitted[code]?.takeIf { !isAccident }
            add(Problem(BLUE, if (code in suggested) "算定漏れのおそれ：「${procedure.name}」の条件を満たしています" else "算定漏れのおそれ：${omitted.getValue(code).message}", finding))
        }
        addAll(confirmationProblems(calculated))
    }

    /** 記録から判断できない条件のある加算。一つの行為に多くあれば、その行為ごとに一つの文にまとめる（BR-496、BR-536） */
    private fun confirmationProblems(calculated: Calculated): List<Problem> {
        val unconfirmed = calculated.engine.unconfirmed(calculated.present)
        val procedures = catalog.proceduresOn(unconfirmed.keys, date).filterValues(::allowsAutomatic).filterKeys { it !in notDone }
        val names = calculated.present.associate { it.code to it.name }
        return procedures.keys.groupBy { unconfirmed.getValue(it).related }.flatMap { (base, codes) ->
            if (codes.size < MANY_CONFIRMATIONS) return@flatMap codes.map {
                BLUE to "「${procedures.getValue(it).name}」は、自動では算定していません。次のことを確かめて、当てはまれば足してください：${unconfirmed.getValue(it).text}（BR-496）"
            }
            val terms = codes.sorted().groupBy { unconfirmed.getValue(it).text }.flatMap { (text, same) -> choices(same.map { procedures.getValue(it).name }, text) }
            val groups = terms.fold(listOf(listOf<String>())) { all, term ->
                if (all.last().isEmpty() || all.last().sumOf { it.length + 1 } + term.length <= CONFIRMATION_LENGTH) all.dropLast(1) + listOf(all.last() + term) else all + listOf(listOf(term))
            }
            val subject = if (base == null) "次の項目" else "「${names[base]}」に付く次の加算"
            groups.map { BLUE to "${subject}は、自動では算定していません。確かめて、当てはまるものを足してください：${it.joinToString("／")}（BR-536）" }
        }
    }

    /** 確かめることが同じ項目が多いときは、名前の初めの同じ部分で、一つにまとめる（BR-540） */
    private fun choices(names: List<String>, text: String): List<String> {
        val common = names.reduce { a, b -> a.commonPrefixWith(b) }
        // かっこの途中では切らない
        val shared = common.indices.map { common.take(it + 1) }.lastOrNull { part -> part.count { it == '（' } == part.count { it == '）' } }.orEmpty()
        return if (names.size < MANY_CONFIRMATIONS || shared.length < SHARED_NAME) names.map { "「$it」$text" } else listOf("「$shared」の ${names.size} 項目のうち、一つ：$text")
    }

    /** 支払方法が未定、計算基準がない、事故の分か決められない（BR-320、UC-082 手順 2） */
    private fun accidentProblems(calculated: Calculated): List<Problem> = buildList {
        val masters = calculated.masters
        val combinations = calculated.fees?.combinations.orEmpty()
        val liability = combinations.values.filter { AccidentSystem.of(it) == AccidentSystem.自賠責 }
        if (liability.isNotEmpty()) {
            val routes = TrafficAccidents.routesOf(liability.map { it.patientTrafficAccidentId!! }.toSet())
            for (combination in liability) {
                val route = routes[combination.patientTrafficAccidentId!!].orEmpty().firstOrNull { date in it.period }
                if (route?.method == AccidentPaymentRouteMethod.確認中) add(RED to "「${combination.name}」の支払方法が決まっていません。だれが払うかを決めてから確定してください（BR-320）")
            }
            if (AutoLiabilityStandards.on(date) == null) add(RED to "診療日に使う自賠責の計算基準が登録されていないので、金額を計算できません（BR-305）")
        }
        val accidents = TrafficAccidents.of(patient.id)
        val fixed = accidents.filter { it.status == PatientTrafficAccidentStatus.症状固定 && it.endedOn!! < date }.associateBy { it.id }
        if (fixed.isNotEmpty()) {
            val used = InsuranceCombinationTable.listByIds(calculated.units.filter { it.unit.categoryCode != Categories.NON_INSURED }.map { it.unit.insuranceCombinationId }.toSet()).values.mapNotNull { fixed[it.patientTrafficAccidentId] }.distinct()
            for (accident in used) add(YELLOW to "交通事故（${accident.accidentDate}）は、${accident.endedOn} に症状固定になっています。患者に説明し、健康保険か自費を選んでください（UC-089 A5）")
        }
        val treated = accidents.filter { it.firstVisitOn <= date && (it.endedOn == null || date <= it.endedOn) }
        if (treated.isEmpty()) return@buildList
        // 職員が手で足した項目と、オーダーで保険組合せを選んだものは、もう決まっている
        val units = calculated.units.filter { target ->
            target.unit.categoryCode != Categories.NON_INSURED && !target.isCommentOnly && target.items.any { it.origin != CalculationItemOrigin.手動 } && combinations[target.unit.insuranceCombinationId]?.patientTrafficAccidentId == null
        }
        val accidentCombinations = if (units.isEmpty()) emptySet() else InsuranceCombinationTable.listByIds(units.map { it.unit.insuranceCombinationId }.toSet()).values.filter { it.patientTrafficAccidentId != null }.map { it.id }.toSet()
        val chosen = InpatientCostConflicts.combinationsOf(units.mapNotNull { it.unit.costInvocationId })
        val names = units.filter { it.unit.insuranceCombinationId !in accidentCombinations && it.unit.costInvocationId !in chosen }.flatMap { it.items }.filter { it.commentMasterId == null }.map(masters::nameOf).distinct()
        if (names.isNotEmpty()) add(BLUE to "交通事故（${treated.joinToString("、") { "${it.accidentDate}" }}）の治療中です。事故の分かを確かめてください：${names.joinToString("、")}")
    }

    private fun masterProblems(items: List<CalculationItem>, masters: ItemMasters): List<Problem> {
        val procedures = catalog.proceduresOn(masters.procedures.values.map { it.code }, date).mapValues { it.value.id }
        val medicines = catalog.medicinesOn(masters.medicines.values.map { it.code }, date).mapValues { it.value.id }
        val equipment = catalog.equipmentOn(masters.equipment.values.map { it.code }, date).mapValues { it.value.id }
        return items.mapNotNull { item ->
            val code = masters.originalCodeOf(item)
            val (used, current) = when {
                item.medicalProcedureMasterId != null -> item.medicalProcedureMasterId to procedures[code]
                item.medicineMasterId != null -> item.medicineMasterId to medicines[code]
                item.equipmentMasterId != null -> item.equipmentMasterId to equipment[code]
                else -> return@mapNotNull null
            }
            when (current) {
                used -> null
                null -> RED to "「${masters.nameOf(item)}」は、診療日に使えないコードです"
                else -> YELLOW to "「${masters.nameOf(item)}」は、診療日に合わない版の点数です。取り込み直すか、入れ直してください"
            }
        }.distinct()
    }

    companion object {
        /** 診療行為のコードを持たないオーダー */
        val WITHOUT_CODE = setOf(OrderKind.照射, OrderKind.リハビリ, OrderKind.輸血)
        private const val MAX_CHAIN = 5

        /** 一つの行為に、確かめることのある加算がこの数だけあれば、一つの文にまとめる。文の長さは、問題の表に入るまで */
        private const val MANY_CONFIRMATIONS = 4
        private const val CONFIRMATION_LENGTH = 350

        /** まとめた項目の名前に使う、同じ部分の最も短い長さ */
        private const val SHARED_NAME = 4
        private const val ICD_CATEGORY = 3
        private const val TEMPORARY_DAYS = 14

        /** 診療識別の 1 桁目と、点数表の部 */
        private val PARTS = mapOf('2' to 'F', '3' to 'G', '4' to 'J', '5' to 'K', '6' to 'D', '7' to 'E')

        /** 1 剤 1 日分の薬価がこの額以下なら、1 種類と数える（F200 の通知の（6）） */
        private val ONE_KIND_PRICE = BigDecimal(205)
        private const val HOSPITAL_BEDS = 20

        /** 点滴注射の点数を分ける量のうち、大きいほう（G004 の 2） */
        private val ENOUGH_VOLUME = BigDecimal(500)
        const val MAX_MESSAGE = 500

        /** 問題を作り直す。前と同じ内容なら、解決済みの印を残す（BR-151） */
        fun replaceProblems(old: List<AccountingProblemReport>, found: List<Problem>, create: (AccountingProblemReportSeverity, String) -> AccountingProblemReport) {
            fun contentOf(report: AccountingProblemReport) = Triple(report.severity, report.message, report.hintKey)
            val new = found.map { Triple(it.severity, it.message.take(MAX_MESSAGE), it.hintKey) }.toSet()
            AccountingProblemReportTable.removeAll(old.filter { contentOf(it) !in new }.map { it.id })
            AccountingProblemReportTable.addAll((new - old.map(::contentOf).toSet()).map { (severity, message, key) -> create(severity, message).copy(hintKey = key) })
        }
    }
}
