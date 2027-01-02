package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.ErrorCode
import com.sunlightjetrans.kurasecon.medi.common.JobHandler
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.contains
import com.sunlightjetrans.kurasecon.medi.common.enqueue
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.DiseaseView
import com.sunlightjetrans.kurasecon.medi.karte.Diseases
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalization
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationInsurance
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationStatus
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations.at
import com.sunlightjetrans.kurasecon.medi.karte.PatientDiseaseDpcRole
import com.sunlightjetrans.kurasecon.medi.karte.PatientDiseaseScope
import com.sunlightjetrans.kurasecon.medi.karte.PatientDiseaseStatus
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.PlaceVersions
import com.sunlightjetrans.kurasecon.medi.karte.WardWardType
import java.time.LocalDate
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList

data class DpcStage(
    @GraphQLDescription("起算日から数えた日数") val dayNumber: Int,
    @GraphQLDescription("入院期間。Ⅲを超えると「出来高」（BR-175）") val period: String,
    @GraphQLDescription("その日の 1 日あたりの点数。係数を掛ける前。出来高の日は 0") val points: Int,
)

data class DpcCodingView(
    @GraphQLDescription("決めた分類。まだなら空") val coding: DpcCoding?,
    val classification: DpcClassification?,
    @GraphQLDescription("出来高に切り替えた理由（A4）") val feeForServiceReason: String?,
    @GraphQLDescription("役割を示した病名") val diseases: List<DiseaseView>,
    @GraphQLDescription("候補の分類。分類番号の順に並べ、点数の順には並べない（BR-174）") val candidates: List<DpcCandidate>,
    @GraphQLDescription("選べない理由（A1）") val obstacles: List<String>,
    @GraphQLDescription("疑義。診療情報管理士が医師に確認する（A2）") val doubts: List<String>,
    @GraphQLDescription("今日（退院した後は退院日）の入院期間と点数。分類を決める前は空") val stage: DpcStage?,
    @GraphQLDescription("包括の計算の起算日") val periodStart: LocalDate,
    @GraphQLDescription("前回の入院と合わせて 1 回とみなすか（A3）") val isSameSeries: Boolean,
    val monthlyAmounts: List<DpcMonthlyAmount>,
    @GraphQLDescription("DPC の点数に含まれる治療") val bundledTreatments: List<String>,
    @GraphQLDescription("出来高で請求する治療") val feeForServiceTreatments: List<String>,
)

/** 出来高に切り替える理由（「DPC の評価・検証等に係る調査」実施説明資料、D ファイルの出来高理由コード） */
object DpcFeeForServiceReasons {
    const val TRANSPLANT = "04"
    const val DESIGNATED = "06"
    const val LISTED_MEDICINE = "08"
    const val NOT_CLASSIFIED = "09"
    const val BEYOND_PERIOD = "10"
    const val COMMUNITY_CARE = "11"
    val ALL = linkedMapOf(
        "01" to "入院後 24 時間以内に死亡したため", "02" to "生後 1 週間以内に死亡したため", "03" to "評価療養又は患者申出療養を受ける患者であるため",
        TRANSPLANT to "臓器移植を受ける患者であるため", "05" to "包括評価の対象とならない入院料を算定する患者であるため",
        DESIGNATED to "厚生労働大臣が別に定める者（特定の手術等）の患者であるため", "07" to "厚生労働大臣が別に定める者（短期滞在手術等基本料３）の患者であるため",
        LISTED_MEDICINE to "厚生労働大臣が別に定める者（告示別表一に掲げる薬剤）の患者であるため", NOT_CLASSIFIED to "医科点数表算定コードに該当するため",
        BEYOND_PERIOD to "入院期間３を超えて入院しているため", COMMUNITY_CARE to "地域包括ケア病棟入院料を届け出る病棟に転棟したため",
    )

    /** それまでの期間は DPC の点数のままで、その後だけが出来高になる理由 */
    val PARTIAL = setOf(BEYOND_PERIOD, COMMUNITY_CARE)

    /** 包括の対象から外れる臓器の移植術の区分番号（保医発0318第4号 第1の2(3)） */
    val TRANSPLANTS = setOf(
        "K014", "K014-2", "K514-4", "K514-6", "K605-2", "K605-4", "K697-5", "K697-7", "K709-3", "K709-5", "K709-6", "K716-4", "K716-6", "K780", "K780-2", "K922",
    )
}

/**
 * 一つの入院の、包括の計算に使う日。同じ疾病で 7 日以内に再入院したときは、前の入院から続けて数え、入院していなかった日は数えない（A3）。
 * [billed] は、この入院の中で DPC の点数を計算する日と、その日が何日目か。
 */
private class DpcDayCount(val start: LocalDate, val isSameSeries: Boolean, val chain: List<Hospitalization>, private val numbers: Map<LocalDate, Int>, private val dpcDates: Set<LocalDate>, private val careDates: Set<LocalDate>) {
    val lastDate = numbers.keys.max()

    fun numberOn(date: LocalDate) = numbers.getValue(date)

    /** 地域包括ケア病棟に移った後は、入院日Ⅱまで同じ分類で計算する（保医発0318第4号 第3の1(10)） */
    fun billedIn(month: YearMonth, classification: DpcClassification): List<Int> =
        (dpcDates + careDates.filter { numberOn(it) <= classification.day2 }).filter { YearMonth.from(it) == month }.map(::numberOn)

    fun isInWard(date: LocalDate) = date in dpcDates

    fun isBilled(date: LocalDate, classification: DpcClassification) = numbers[date].let { it != null && ((date in dpcDates && it <= classification.day3) || (date in careDates && it <= classification.day2)) }

    val months: List<YearMonth> get() = (dpcDates + careDates).map { YearMonth.from(it) }.distinct().sorted()
}

/** 役割を示した病名と、そこから求めた疾病（分類番号の先頭の 6 桁） */
private class DpcDiseases(val roles: List<DiseaseView>, val main: List<DiseaseView>, val majorCodes: Set<String>, val triggerCodes: Set<String>, val comorbidities: List<DpcComorbidity>, val date: LocalDate)

/** 分類の根拠 */
private class DpcBasis(val diseases: DpcDiseases, val days: DpcDayCount, val treatments: List<DpcTreatment>, val candidates: List<DpcCandidate>, val obstacles: List<String>, val doubts: List<String>)

/** ある日の費用が、DPC の点数に含まれるか */
enum class DpcDayState { 対象外, 未決定, 包括, 出来高 }

object DpcCodings {
    private const val SERIES_DAYS = 7L
    private const val COMPLICATION = "180040"

    /** 電子点数表の「出来高算定手術等コード」の区分 */
    private const val TRANSPLANT_FLAG = "00"
    private const val DESIGNATED_FLAG = "01"
    private const val MEDICINE_FLAG = "08"

    fun of(hospitalizationId: Long): DpcCoding? = DpcCodingTable.list { DpcCodingTable.hospitalizationId eq hospitalizationId }.singleOrNull()

    fun classificationCodeOf(hospitalizationId: Long): String = of(hospitalizationId)?.dpcClassificationId?.let(DpcClassificationTable::get)?.code.orEmpty()

    /** その月の包括の点数と、退院月の調整の合計。入院ごと */
    fun pointsIn(hospitalizationIds: Collection<Long>, yearMonth: String): Map<Long, Int> {
        val codings = DpcCodingTable.list { DpcCodingTable.hospitalizationId inList hospitalizationIds }.associate { it.id to it.hospitalizationId }
        if (codings.isEmpty()) return emptyMap()
        return DpcMonthlyAmountTable.list { (DpcMonthlyAmountTable.dpcCodingId inList codings.keys) and (DpcMonthlyAmountTable.yearMonth eq yearMonth) }.associate { codings.getValue(it.dpcCodingId) to it.points + (it.adjustmentPoints ?: 0) }
    }

    private fun amountsOf(codingId: Long) = DpcMonthlyAmountTable.list { DpcMonthlyAmountTable.dpcCodingId eq codingId }.sortedBy { it.yearMonth }

    fun view(stay: Hospitalization): DpcCodingView {
        val coding = of(stay.id)
        val basis = basisOf(stay, coding?.status == DpcCodingStatus.確定)
        val days = basis.days
        val classification = coding?.dpcClassificationId?.let(DpcClassificationTable::get)
        val (bundled, separate) = basis.treatments.partition { it.isBundled }
        val doubts = basis.doubts + listOfNotNull(
            "この分類は、医科点数表で算定するものなので、出来高で計算します".takeIf { classification?.isFeeForService == true },
            "決めた分類が、いまの病名と治療から求めた候補にありません。医師に確認してください".takeIf { classification != null && basis.candidates.none { it.classification.code == classification.code } },
            "入院日Ⅲを超えたので、${classification?.day3} 日目より後は出来高になります".takeIf { classification != null && !classification.isFeeForService && days.numberOn(days.lastDate) > classification.day3 },
        )
        return DpcCodingView(
            coding, classification, coding?.feeForServiceReason?.let(DpcFeeForServiceReasons.ALL::get), basis.diseases.roles, basis.candidates, basis.obstacles, doubts,
            classification?.let { stageOf(it, days.numberOn(days.lastDate)) }, days.start, days.isSameSeries, coding?.let { amountsOf(it.id) }.orEmpty(),
            bundled.map { it.name }.distinct(), separate.map { it.name }.distinct(),
        )
    }

    private fun stageOf(row: DpcClassification, day: Int) = when {
        row.isFeeForService -> DpcStage(day, "出来高", 0)
        day <= row.day1 -> DpcStage(day, "Ⅰ", row.points1)
        day <= row.day2 -> DpcStage(day, "Ⅱ", row.points2)
        day <= row.day3 -> DpcStage(day, "Ⅲ", row.points3)
        else -> DpcStage(day, "出来高", 0)
    }

    /** UC-064：その日の費用を、DPC の点数に含めるか */
    fun stateOn(stay: Hospitalization, date: LocalDate): DpcDayState {
        val coding = of(stay.id)
        val days = daysOf(stay, null, coding?.isSameSeries ?: false, isFinal = stay.dischargedOn != null) ?: return DpcDayState.対象外
        val classification = coding?.dpcClassificationId?.let(DpcClassificationTable::get)
        return when {
            classification != null && days.isBilled(date, classification) -> DpcDayState.包括
            !days.isInWard(date) -> DpcDayState.対象外
            coding == null -> DpcDayState.未決定
            else -> DpcDayState.出来高
        }
    }

    /** 主治医が分類を決める。候補の中からだけ選べる */
    fun decide(stay: Hospitalization, code: String?): DpcCoding {
        val old = of(stay.id)
        val basis = basisOf(stay, false)
        val chosen = choose(basis, code)
        return save(stay, old, chosen, DpcFeeForServiceReasons.NOT_CLASSIFIED.takeIf { chosen.isFeeForService }, basis.days)
    }

    private fun choose(basis: DpcBasis, code: String?): DpcClassification {
        validate { basis.obstacles.forEach { add(it) } }
        val chosen = basis.candidates.filter { code == null || it.classification.code == code }.map { it.classification }
        if (chosen.isEmpty()) reject("選んだ分類は、病名、手術、処置、副傷病から求めた候補にありません", "BR-174")
        return chosen.singleOrNull() ?: reject("候補が複数あります。病態や重症度などを判断して、一つを選んでください")
    }

    /** 包括の対象外にする（A4）。入院の途中から出来高になる理由では、分類を残す */
    fun switchToFeeForService(stay: Hospitalization, reason: String): DpcCoding {
        if (reason !in DpcFeeForServiceReasons.ALL) reject("出来高に切り替える理由を、01～11 から選んでください")
        val old = of(stay.id)
        val classification = old?.dpcClassificationId?.let(DpcClassificationTable::get)
        if (reason in DpcFeeForServiceReasons.PARTIAL && classification == null) reject("この理由では、先に分類を決めてください")
        return save(stay, old, classification.takeIf { reason in DpcFeeForServiceReasons.PARTIAL }, reason, requireDays(stay, diseasesOf(stay), false))
    }

    private fun save(stay: Hospitalization, old: DpcCoding?, classification: DpcClassification?, reason: String?, days: DpcDayCount): DpcCoding {
        val record = DpcCoding(old?.id ?: 0, stay.id, classification?.id, actor().staffId, DpcCodingStatus.暫定, days.start, days.isSameSeries, reason, AppClock.now())
        old?.let { calculate(it, stay, days) }
        val saved = if (old == null) DpcCodingTable.add(record) else DpcCodingTable.save(record)
        calculate(saved, stay, days)
        return saved
    }

    /** 退院時にもう一度確認し、確定する。前の月までの差額は、退院月に計上する（BR-176） */
    fun confirm(stay: Hospitalization, code: String?): DpcCoding {
        if (stay.status != HospitalizationStatus.退院済 && stay.status != HospitalizationStatus.退院予定) reject("分類は、退院するときに確定します。先に退院日を登録してください")
        val old = of(stay.id) ?: reject("先に分類を決めてください")
        val basis = basisOf(stay, true)
        val isWholeFeeForService = old.feeForServiceReason != null && old.dpcClassificationId == null
        val current = old.dpcClassificationId?.let(DpcClassificationTable::get)
        val classification = if (isWholeFeeForService && code == null) null else choose(basis, code ?: current?.code)
        val days = basis.days
        val isBeyond = classification != null && !classification.isFeeForService && days.numberOn(stay.dischargedOn!!) > classification.day3
        val reason = if (classification == null) old.feeForServiceReason
        else if (classification.isFeeForService) DpcFeeForServiceReasons.NOT_CLASSIFIED
        else old.feeForServiceReason?.takeIf { it == DpcFeeForServiceReasons.COMMUNITY_CARE } ?: DpcFeeForServiceReasons.BEYOND_PERIOD.takeIf { isBeyond }
        calculate(old, stay, days)
        val saved = DpcCodingTable.save(
            old.copy(dpcClassificationId = classification?.id, decidedBy = actor().staffId, status = DpcCodingStatus.確定, periodStart = days.start, isSameSeries = days.isSameSeries, feeForServiceReason = reason, decidedAt = AppClock.now()),
        )
        calculate(saved, stay, days)
        return saved
    }

    /** 入院や退院の内容が変わったら、日数を数え直す。退院を取り消したときは、暫定に戻す */
    fun review(stay: Hospitalization) {
        val old = of(stay.id) ?: return
        val isLeaving = stay.status == HospitalizationStatus.退院済 || stay.status == HospitalizationStatus.退院予定
        val status = if (isLeaving) old.status else DpcCodingStatus.暫定
        // DPC の対象病棟にいた日がなくなったときは、主治医が決め直すまで、前の計算を残す
        val days = daysOf(stay, null, old.isSameSeries, status == DpcCodingStatus.確定) ?: return DpcCodingTable.overwrite(old.copy(status = DpcCodingStatus.暫定))
        val saved = DpcCodingTable.save(old.copy(status = status, periodStart = days.start, isSameSeries = days.isSameSeries))
        calculate(saved, stay, days)
    }

    /**
     * 分類を決めた月より前の点数は、前の分類のまま変えず、差額を退院月の調整にする。
     * 分類を変える前にも呼び、過ぎた月の日数を前の分類でそろえておく。医療機関の係数は、月ごとに有効なものを使う。
     */
    private fun calculate(coding: DpcCoding, stay: Hospitalization, days: DpcDayCount) {
        val existing = amountsOf(coding.id).associateBy { it.yearMonth }
        val last = YearMonth.from(days.lastDate)
        val current = minOf(last, YearMonth.from(coding.decidedAt.toJstDate()))
        val classification = coding.dpcClassificationId?.let(DpcClassificationTable::get)
        val months = if (classification == null) existing.keys.map(YearMonth::parse).filter { it <= last } + listOf(last).filter { existing.isNotEmpty() } else days.months
        val versions = classification?.let { DpcClassificationTable.list { DpcClassificationTable.code eq it.code } }.orEmpty()
        val calculated = months.distinct().associateWith { month ->
            val row = classification?.let { versions.firstOrNull { month.atEndOfMonth() in Period(it.effectiveFrom, it.effectiveTo) } ?: it }
            amountOf(coding, month, row, days)
        }
        existing.filterKeys { YearMonth.parse(it) > last }.values.forEach { DpcMonthlyAmountTable.remove(it.id) }
        val frozen = calculated.filterKeys { it < current && it.toString() in existing }
        val difference = frozen.entries.sumOf { (month, amount) -> amount.points - existing.getValue(month.toString()).points }
        for ((month, amount) in calculated - frozen.keys) {
            val adjustment = difference.takeIf { it != 0 && month == last && coding.status == DpcCodingStatus.確定 }
            val record = amount.copy(id = existing[month.toString()]?.id ?: 0, adjustmentPoints = adjustment)
            if (record.id == 0L) DpcMonthlyAmountTable.add(record) else DpcMonthlyAmountTable.overwrite(record)
        }
    }

    private fun amountOf(coding: DpcCoding, month: YearMonth, row: DpcClassification?, days: DpcDayCount): DpcMonthlyAmount {
        if (row == null) return DpcMonthlyAmount(0, coding.id, month.toString(), 0, 0, 0, 0)
        val coefficient = DpcMasters.coefficientOn(minOf(month.atEndOfMonth(), days.lastDate)) ?: reject("$month の自院の係数が登録されていません")
        val parts = days.billedIn(month, row).map { Calculators.dpcDays(row, it, it) }
        val total = Calculators.DpcDays(parts.sumOf { it.first }, parts.sumOf { it.second }, parts.sumOf { it.third }, parts.sumOf { it.beyond })
        return DpcMonthlyAmount(0, coding.id, month.toString(), total.first, total.second, total.third, Calculators.dpcPoints(row, total, coefficient.total).intValueExact())
    }

    private fun endOf(stay: Hospitalization, isFinal: Boolean): LocalDate {
        val today = AppClock.today()
        val discharged = stay.dischargedOn ?: return today
        return if (stay.status == HospitalizationStatus.退院済 || isFinal) discharged else minOf(discharged, today)
    }

    private fun requireDays(stay: Hospitalization, diseases: DpcDiseases, isFinal: Boolean): DpcDayCount = daysOf(stay, diseases, false, isFinal) ?: reject("DPC の対象病棟に入院していません")

    /** [diseases] がなければ、前回の入院と続けて数えるかどうかは、決めたときのままにする */
    private fun daysOf(stay: Hospitalization, diseases: DpcDiseases?, wasSameSeries: Boolean, isFinal: Boolean): DpcDayCount? {
        val stays = Hospitalizations.ofPatient(stay.patientId).filter { it.status != HospitalizationStatus.入院予定 && it.admittedOn!! <= stay.admittedOn!! && it.id != stay.id }
        val previous = stays.lastOrNull { it.status == HospitalizationStatus.退院済 && it.dischargedOn!!.plusDays(SERIES_DAYS) >= stay.admittedOn }
        val before = previous?.let { of(it.id) }
        val isSameSeries = before != null && if (diseases == null) wasSameSeries else isSameDisease(before, diseases)
        val last = maxOf(stay.admittedOn!!, endOf(stay, isFinal))
        val own = datesBetween(stay.admittedOn, last)
        val (inDpc, inCare) = datesByWard(stay, own)
        val first = inDpc.minOrNull() ?: return null
        // 自賠責で入院している日は、出来高で計算する（BR-329）。起算日は、病棟に入った日のまま変えない
        val liability = liabilityDates(stay, own)
        val (dpcDates, careDates) = (inDpc - liability) to (inCare - liability)
        if (dpcDates.isEmpty()) return null
        val start = if (isSameSeries) before.periodStart else first
        val earlier = if (isSameSeries) stays.filter { it.dischargedOn != null && it.dischargedOn >= start } else emptyList()
        val earlierDates = earlier.flatMap { datesBetween(maxOf(it.admittedOn!!, start), it.dischargedOn!!) }.toSet()
        val numbers = (earlierDates + own.filter { isSameSeries || it >= start }).sorted().withIndex().associate { (index, date) -> date to index + 1 }
        return DpcDayCount(start, isSameSeries, earlier + stay, numbers, dpcDates - earlierDates, careDates - earlierDates)
    }

    private fun liabilityDates(stay: Hospitalization, dates: List<LocalDate>): Set<LocalDate> {
        val rows = Hospitalizations.insurancesOf(listOf(stay.id))[stay.id].orEmpty()
        val liability = AccidentAccountings.liabilityOf(rows.map { it.insuranceCombinationId })
        return if (liability.isEmpty()) emptySet() else dates.filter { date -> with(Hospitalizations) { rows.currentOn(date) }?.insuranceCombinationId in liability }.toSet()
    }

    /** 包括の点数を請求する保険。その月の最後の日のもの。自賠責は出来高なので、その前の保険にする（BR-329） */
    fun insuranceFor(rows: List<HospitalizationInsurance>, liability: Set<Long>, date: LocalDate): Long? =
        with(Hospitalizations) { rows.filter { it.insuranceCombinationId !in liability }.currentOn(date) }?.insuranceCombinationId

    private fun datesBetween(from: LocalDate, to: LocalDate): List<LocalDate> = generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.toList()

    /** DPC の対象病棟にいた日と、そこから続けて地域包括ケア病棟にいた日 */
    private fun datesByWard(stay: Hospitalization, dates: List<LocalDate>): Pair<Set<LocalDate>, Set<LocalDate>> {
        val locations = Hospitalizations.locations(stay.id)
        val places = PlaceVersions.of(locations.map { it.wardId }, emptyList())
        val dpc = linkedSetOf<LocalDate>()
        val care = linkedSetOf<LocalDate>()
        for (date in dates) {
            val ward = locations.at(date.plusDays(1).atJst().minusNanos(1000))?.let { places.wardOn(it.wardId, date) } ?: continue
            val yesterday = date.minusDays(1)
            if (ward.isDpc) dpc += date
            else if (ward.wardType == WardWardType.地域包括ケア && (yesterday in dpc || yesterday in care)) care += date
        }
        return dpc to care
    }

    /** 同一傷病等での再入院（保医発0318第4号 第3の1(7)①） */
    private fun isSameDisease(before: DpcCoding, diseases: DpcDiseases): Boolean {
        val major = before.dpcClassificationId?.let { DpcClassificationTable.get(it).code.take(6) } ?: return false
        // 契機の病名が定義表になければ、続けて数える
        return diseases.triggerCodes.isEmpty() || diseases.triggerCodes.any { it.take(2) == major.take(2) || it == COMPLICATION } || major in diseases.majorCodes
    }

    private fun diseasesOf(stay: Hospitalization): DpcDiseases {
        val admitted = stay.admittedOn!!
        val end = maxOf(admitted, endOf(stay, true))
        val roles = Diseases.view(
            Diseases.of(stay.patientId).filter {
                it.dpcRole != null && it.status == PatientDiseaseStatus.承認済 && it.scope != PatientDiseaseScope.外来 && it.startDate <= end && (it.endDate == null || it.endDate >= admitted)
            },
        )
        fun of(vararg kinds: PatientDiseaseDpcRole) = roles.filter { it.disease.dpcRole in kinds }
        // 医療資源を最も投入した傷病が決まっていなければ、入院の契機となった傷病で決める
        val trigger = of(PatientDiseaseDpcRole.入院の契機)
        val main = of(PatientDiseaseDpcRole.医療資源を最も投入).ifEmpty { trigger }
        val others = of(PatientDiseaseDpcRole.入院時併存症, PatientDiseaseDpcRole.入院後発症疾患).filter { !it.disease.isSuspected && it.master.icd10Code != null }
        val icds = (main + trigger + others).mapNotNull { it.master.icd10Code }.toSet()
        val majors = DpcMasters.majorCodesOf(icds, end)
        fun majorsOf(views: List<DiseaseView>) = views.mapNotNull { it.master.icd10Code }.flatMap { majors[it].orEmpty() }.toSet()
        return DpcDiseases(
            roles, main, majorsOf(main), majorsOf(trigger.ifEmpty { main }),
            others.map { DpcComorbidity(it.disease.displayName, it.master.icd10Code!!, majorsOf(listOf(it))) }, end,
        )
    }

    private fun basisOf(stay: Hospitalization, isFinal: Boolean): DpcBasis {
        if (stay.status == HospitalizationStatus.入院予定) reject("まだ入院していません")
        val diseases = diseasesOf(stay)
        val days = requireDays(stay, diseases, isFinal)
        val treatments = DpcTreatments.of(days.chain.map { it.id })
        val main = diseases.main
        val mainCodes = diseases.majorCodes
        val classifier = DpcClassifier(DpcMasters.classificationsOf(mainCodes, diseases.date), DpcMasters.branchesOf(mainCodes, diseases.date), treatments, diseases.comorbidities, ageOn(stay, days.start))
        val (blocking, warnings) = findingsOf(main, classifier, diseases.date).partition { it.severity == CodingCheckRuleSeverity.不可 }
        val problems = listOfNotNull(
            "「医療資源を最も投入」した病名を示してください".takeIf { main.isEmpty() },
            "「医療資源を最も投入」した病名は、一つにしてください".takeIf { main.size > 1 },
            "「${main.firstOrNull()?.disease?.displayName}」は、DPC の定義表にないので分類の根拠になりません".takeIf { main.size == 1 && mainCodes.isEmpty() },
        ) + blocking.map { it.message }
        val candidates = if (problems.isEmpty()) classifier.candidates() else emptyList()
        val obstacles = problems.ifEmpty { listOfNotNull("当てはまる分類が点数表にありません。医科点数表算定コードのときは、理由 09 で出来高に切り替えてください".takeIf { candidates.isEmpty() }) }
        val undefined = if (mainCodes.isEmpty()) emptyList() else classifier.undefinedSurgeries()
        val excluded = DpcMasters.excludedOn(diseases.date)
        fun excludedBy(flag: String) = excluded.filter { it.branchFlag == flag }.let { rows -> treatments.filter { treatment -> rows.any { row -> row.rule?.let { DpcRule(it).namesIn(listOf(treatment)) != null } ?: treatment.matches(row.code) } } }
        val transplants = (treatments.filter { it.codes.any { code -> code in DpcFeeForServiceReasons.TRANSPLANTS } } + excludedBy(TRANSPLANT_FLAG)).distinct()
        val designated = excludedBy(DESIGNATED_FLAG) - transplants.toSet()
        val doubts = warnings.map { it.message } + undefined.map { "「$it」は、この病名の定義にない手術です。病名と手術が合っているか、医師に確認してください" } +
            transplants.map { "「${it.name}」は臓器の移植術です。理由 ${DpcFeeForServiceReasons.TRANSPLANT} で出来高に切り替えてください" } +
            designated.map { "「${it.name}」は、厚生労働大臣が別に定める手術などです。理由 ${DpcFeeForServiceReasons.DESIGNATED} で出来高に切り替えるかを確かめてください" } +
            excludedBy(MEDICINE_FLAG).map { "「${it.name}」は、効能によって、告示別表一の薬剤として出来高になります。理由 ${DpcFeeForServiceReasons.LISTED_MEDICINE} で切り替えるかを確かめてください" }
        return DpcBasis(diseases, days, treatments, candidates, obstacles, doubts.distinct())
    }

    private fun ageOn(stay: Hospitalization, date: LocalDate): Int? = PatientTable.get(stay.patientId).birthDate?.let { java.time.Period.between(it, date).years }

    private fun findingsOf(main: List<DiseaseView>, classifier: DpcClassifier, date: LocalDate): List<CodingCheckRule> {
        val rules = DpcMasters.codingChecksOn(date)
        return main.flatMap { view ->
            val icd = view.master.icd10Code.orEmpty()
            rules.filter { rule ->
                DpcCodes.matches(rule.icdPattern, icd) && when (rule.kind) {
                    CodingCheckRuleKind.原則使用不可, CodingCheckRuleKind.詳細不明, CodingCheckRuleKind.根拠の値が必要 -> true
                    CodingCheckRuleKind.疑いの確認 -> view.disease.isSuspected
                    CodingCheckRuleKind.手術との不一致 -> !classifier.hasDefinedSurgery()
                    CodingCheckRuleKind.処置との不一致 -> !classifier.hasDefinedTreatment()
                }
            }
        }
    }
}

/** UC-063：入院や退院の内容が変わったら、包括の点数を計算し直す */
val reviewDpcCoding = JobHandler { id -> HospitalizationTable.find(id)?.let(DpcCodings::review) }

class DpcCodingQuery : Query {
    @GraphQLDescription("UC-063：病名、手術、処置、副傷病から求めた分類の候補、疑義、入院期間と点数")
    fun dpcCoding(hospitalizationId: Long): DpcCodingView = DpcCodings.view(HospitalizationTable.get(hospitalizationId))
}

class DpcCodingMutation : Mutation {
    @GraphQLDescription("UC-063：主治医が分類を決める。候補が一つなら、分類番号を省ける")
    fun decideDpcCoding(hospitalizationId: Long, classificationCode: String? = null): DpcCodingView = change(hospitalizationId) { DpcCodings.decide(it, classificationCode) }

    @GraphQLDescription("UC-063：退院するときに、主治医がもう一度確認して確定する。前の月までの差額は、退院月に計上する（BR-176）")
    fun confirmDpcCoding(hospitalizationId: Long, classificationCode: String? = null): DpcCodingView = change(hospitalizationId) { DpcCodings.confirm(it, classificationCode) }

    @GraphQLDescription("UC-063 A4：包括の対象外なので、出来高に切り替える。理由は 01～11 のコードで選ぶ")
    fun switchDpcToFeeForService(hospitalizationId: Long, reason: String): DpcCodingView = change(hospitalizationId) { DpcCodings.switchToFeeForService(it, reason) }

    private fun change(hospitalizationId: Long, change: (Hospitalization) -> Unit): DpcCodingView {
        val stay = HospitalizationTable.lock(hospitalizationId)
        if (stay.status == HospitalizationStatus.入院予定) reject("まだ入院していません")
        requireAttending(stay)
        change(stay)
        // コストカレンダーの包括の判定も変わる（UC-064）
        enqueue(Topic.入院費用の再計算, stay.id)
        return DpcCodings.view(stay)
    }

    private fun requireAttending(stay: Hospitalization) {
        val date = if (stay.status == HospitalizationStatus.退院済) stay.dischargedOn!! else AppClock.today()
        if (Hospitalizations.departmentOn(stay.id, date)?.doctorId != actor().staffId) reject("DPC の分類は、主治医だけが決められます。疑義があれば、主治医に確認してください", "BR-173", ErrorCode.FORBIDDEN)
    }
}
