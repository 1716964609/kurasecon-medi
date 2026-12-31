package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.parseYearMonth
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.karte.Ages
import com.sunlightjetrans.kurasecon.medi.karte.DepartmentTable
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalization
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationStatus
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations
import com.sunlightjetrans.kurasecon.medi.karte.MASTER_EDIT
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitutionTable
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.RoomTable
import com.sunlightjetrans.kurasecon.medi.karte.StayDay
import com.sunlightjetrans.kurasecon.medi.karte.Ward
import com.sunlightjetrans.kurasecon.medi.karte.WardCensus
import com.sunlightjetrans.kurasecon.medi.karte.WardTable
import com.sunlightjetrans.kurasecon.medi.karte.WardWardType
import com.sunlightjetrans.kurasecon.medi.karte.period
import com.sunlightjetrans.kurasecon.medi.order.AccountingRequestContent
import com.sunlightjetrans.kurasecon.medi.order.AdministrationRecordResult
import com.sunlightjetrans.kurasecon.medi.order.DepartmentReceptionStatus
import com.sunlightjetrans.kurasecon.medi.order.DepartmentReceptionTable
import com.sunlightjetrans.kurasecon.medi.order.ImagingContent
import com.sunlightjetrans.kurasecon.medi.order.Injection
import com.sunlightjetrans.kurasecon.medi.order.LabTestContent
import com.sunlightjetrans.kurasecon.medi.order.MealContent
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import com.sunlightjetrans.kurasecon.medi.order.MedicineMasterTable
import com.sunlightjetrans.kurasecon.medi.order.OrderKind
import com.sunlightjetrans.kurasecon.medi.order.OrderRps
import com.sunlightjetrans.kurasecon.medi.order.OrderStatus
import com.sunlightjetrans.kurasecon.medi.order.OrderTable
import com.sunlightjetrans.kurasecon.medi.order.OrderView
import com.sunlightjetrans.kurasecon.medi.order.OrderViews
import com.sunlightjetrans.kurasecon.medi.order.PhysiologicalContent
import com.sunlightjetrans.kurasecon.medi.order.Prescription
import com.sunlightjetrans.kurasecon.medi.order.RehabilitationContent
import com.sunlightjetrans.kurasecon.medi.order.RpView
import com.sunlightjetrans.kurasecon.medi.order.TaskTable
import com.sunlightjetrans.kurasecon.medi.order.Tasks
import com.sunlightjetrans.kurasecon.medi.order.TransfusionContent
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNotNull
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.max
import org.jetbrains.exposed.v1.jdbc.select

enum class RollingOver { できる, 何かにつかまればできる, できない }
enum class AssistanceNeed { 自立, 一部介助, 全介助 }
enum class OralCare { 自立, 要介助 }

/** 出典：令和 8 年度の評価票の B 項目。https://www.mhlw.go.jp/content/12400000/001671032.pdf */
@GraphQLDescription("B 項目：患者の状態と、介助を実施したか")
data class NursingNeedBInput(
    @GraphQLDescription("寝返り") val rollingOver: RollingOver,
    @GraphQLDescription("移乗") val transfer: AssistanceNeed,
    val isTransferAssisted: Boolean = false,
    @GraphQLDescription("口腔清潔") val oralCare: OralCare,
    val isOralCareAssisted: Boolean = false,
    @GraphQLDescription("食事摂取") val eating: AssistanceNeed,
    val isEatingAssisted: Boolean = false,
    @GraphQLDescription("衣服の着脱") val dressing: AssistanceNeed,
    val isDressingAssisted: Boolean = false,
    @GraphQLDescription("診療・療養上の指示が通じるか") val followsInstructions: Boolean,
    @GraphQLDescription("危険行動があるか") val hasDangerousBehavior: Boolean,
) {
    /** 介助の欄がある項目は、患者の状態の点と、介助の実施（0 か 1）を掛ける */
    internal fun points(): Int = rollingOver.ordinal + (if (isTransferAssisted) transfer.ordinal else 0) + (if (isOralCareAssisted) oralCare.ordinal else 0) +
        (if (isEatingAssisted) eating.ordinal else 0) + (if (isDressingAssisted) dressing.ordinal else 0) + (if (followsInstructions) 0 else 1) + (if (hasDangerousBehavior) 2 else 0)

    internal fun describe(): String {
        fun assisted(isAssisted: Boolean) = if (isAssisted) "・介助あり" else "・介助なし"
        return listOf(
            "寝返り：$rollingOver", "移乗：$transfer${assisted(isTransferAssisted)}", "口腔清潔：$oralCare${assisted(isOralCareAssisted)}", "食事摂取：$eating${assisted(isEatingAssisted)}",
            "衣服の着脱：$dressing${assisted(isDressingAssisted)}", "指示が通じる：${if (followsInstructions) "はい" else "いいえ"}", "危険行動：${if (hasDangerousBehavior) "ある" else "ない"}",
        ).joinToString("\n")
    }
}

enum class NursingNeedState { 未評価, 評価済, 引き継ぎ, 対象外 }

@GraphQLDescription("患者一人・1 日の看護必要度")
data class NursingNeedRow(
    val hospitalizationId: Long,
    val patient: Patient,
    val date: LocalDate,
    @GraphQLDescription("入院何日目か") val dayNumber: Int,
    @GraphQLDescription("今日、B 項目を評価するか（BR-137）") val isAssessmentDay: Boolean,
    val state: NursingNeedState,
    @GraphQLDescription("対象外の理由（A2）") val excludedReason: NursingNeedAssessmentExcludedReason?,
    @GraphQLDescription("年齢と診療科で決まる対象外かどうか。職員は変えられない") val isAlwaysExcluded: Boolean,
    @GraphQLDescription("実施記録とオーダーから求めた A 得点") val aPoints: Int,
    @GraphQLDescription("未評価なら、前回の B 得点。前回もなければ 0") val bPoints: Int,
    val cPoints: Int,
    @GraphQLDescription("A と C の、該当した項目") val items: List<String>,
    @GraphQLDescription("B 項目の内容。引き継いだときは、前回のもの") val bDetail: String?,
    @GraphQLDescription("前回、または今日の、B 項目を評価した日") val bAssessedOn: LocalDate?,
    @GraphQLDescription("基準に該当するか") val meetsStandard: Boolean,
)

@GraphQLDescription("病棟の割合と指数")
data class NursingNeedSummary(
    val ward: Ward,
    val from: LocalDate,
    val to: LocalDate,
    @GraphQLDescription("Ⅰ か Ⅱ か。届出の台帳による（BR-138）") val nursingNeedType: FacilityStandardNursingNeedType?,
    @GraphQLDescription("基準に該当する患者の延べ数") val matchingDays: Int,
    @GraphQLDescription("評価した患者の延べ数。対象外と未評価を除く") val assessedDays: Int,
    @GraphQLDescription("未評価の延べ数") val unassessedDays: Int,
    @GraphQLDescription("該当する割合（%）") val ratio: BigDecimal,
    @GraphQLDescription("救急患者応需係数（%）。上限は 10（BR-139）。指数を使わない病棟と、件数が登録されていないときは空") val ambulanceCoefficient: BigDecimal?,
    @GraphQLDescription("割合指数（%）") val index: BigDecimal?,
)

object NursingNeeds {
    private val TARGETS = setOf(WardWardType.一般, WardWardType.地域包括ケア)
    private const val DAILY_UNTIL = 4
    private const val INTERVAL_DAYS = 7L
    private const val CHILD_AGE = 15
    private const val OBSTETRICS = "産科"
    private const val MAX_POINTS = 20

    /** 1 病床あたりの年間の受入件数に掛ける数。0.005 は 0.5% */
    private val COEFFICIENT_PERCENT = BigDecimal("0.5")
    private val MAX_COEFFICIENT_PERCENT = BigDecimal(10)
    private const val PERCENT_PLACES = 3

    /** 出典：上の資料の「該当患者の基準」。地域包括ケア病棟は A1 点か C1 点、ほかは A2 点かつ B3 点、A3 点、C1 点のいずれか */
    private fun meets(ward: Ward, a: Int, b: Int, c: Int): Boolean =
        if (ward.wardType == WardWardType.地域包括ケア) a >= 1 || c >= 1 else (a >= 2 && b >= 3) || a >= 3 || c >= 1

    fun isTarget(ward: Ward): Boolean = ward.wardType in TARGETS

    fun requireTarget(wardId: Long): Ward = WardTable.get(wardId).also { if (!isTarget(it)) reject("${it.name}は、看護必要度を評価する病棟ではありません") }

    private data class Performed(val hospitalizationId: Long, val code: String, val isMedicine: Boolean, val date: LocalDate)
    private data class Code(val code: String, val isMedicine: Boolean)

    /** 1 日の、A と C の該当した項目と点数 */
    private class Points(val items: Map<String, Int>) {
        fun of(kind: Char) = items.filterKeys { it.startsWith(kind) }.values.sum().coerceAtMost(MAX_POINTS)
    }

    /** 実施したことが分かる行為と薬。注射は投与の記録、検査は部門の実施、処方は服用する日、会計依頼は行った日で数える */
    private fun performed(stayIds: List<Long>, from: LocalDate, to: LocalDate): List<Performed> {
        val orders = OrderTable.list {
            (OrderTable.hospitalizationId inList stayIds) and (OrderTable.status eq OrderStatus.有効) and (OrderTable.startDate lessEq to) and
                (OrderTable.kind inList listOf(OrderKind.処方, OrderKind.注射, OrderKind.検体検査, OrderKind.生体検査, OrderKind.会計依頼))
        }.filter { it.kind !in setOf(OrderKind.処方, OrderKind.会計依頼) || (it.endDate ?: it.startDate!!) >= from }
        val views = OrderViews.of(orders)
        val injections = orders.filter { it.kind == OrderKind.注射 }.map { it.id }
        val tasks = TaskTable.list { TaskTable.orderId inList injections }
        val records = Tasks.recordsOf(tasks.map { it.id }).filterValues { it.result == AdministrationRecordResult.実施 }
        val administered = tasks.filter { it.id in records }.groupBy({ it.orderRpId }) { records.getValue(it.id).performedAt.toJstDate() }
        val receptions = DepartmentReceptionTable.list { (DepartmentReceptionTable.orderId inList orders.map { it.id }) and (DepartmentReceptionTable.status eq DepartmentReceptionStatus.実施済) }
            .groupBy({ it.orderId }) { it.performedAt!!.toJstDate() }
        return views.flatMap { performedIn(it, administered, receptions[it.order.id].orEmpty()) }.filter { it.date in from..to }.distinct()
    }

    private fun performedIn(view: OrderView, administered: Map<Long?, List<LocalDate>>, received: List<LocalDate>): List<Performed> {
        val order = view.order
        val stay = order.hospitalizationId!!
        fun medicines(rp: RpView, dates: List<LocalDate>) =
            rp.items.filter { it.item.facilityMedicineId != null }.flatMap { item -> dates.map { Performed(stay, item.code, true, it) } }
        fun procedures(codes: List<String>, dates: List<LocalDate>) = codes.flatMap { code -> dates.map { Performed(stay, code, false, it) } }
        return when (val content = view.content) {
            is Injection -> content.rps.flatMap { medicines(it, administered[it.rp.id].orEmpty()) }
            is Prescription -> content.rps.flatMap { rp ->
                val start = order.startDate!!
                val end = OrderRps.endOf(order.kind, rp.rp, start) ?: start
                medicines(rp, generateSequence(start) { it.plusDays((rp.rp.intervalDays ?: 0) + 1L) }.takeWhile { it <= end }.toList())
            }
            is LabTestContent -> {
                val ids = content.billedTests.mapNotNull { it.medicalProcedureMasterId }
                if (received.isEmpty() || ids.isEmpty()) emptyList() else procedures(MedicalProcedureMasterTable.listByIds(ids).values.map { it.code }, received)
            }
            is PhysiologicalContent -> procedures(content.items.map { it.procedure.code }, received)
            is AccountingRequestContent -> procedures(content.items.filter { it.item.medicalProcedureMasterId != null }.map { it.code!! }, listOf(order.startDate!!))
            is ImagingContent, is RehabilitationContent, is MealContent, is TransfusionContent -> emptyList()
        }
    }

    private class NeedCode(val item: NursingNeedItem, val code: Code)

    private fun needCodes(codes: Set<Code>): Map<Code, List<NeedCode>> {
        val procedures = MedicalProcedureMasterTable.list { MedicalProcedureMasterTable.code inList codes.filter { !it.isMedicine }.map { it.code } }.associate { it.id to Code(it.code, false) }
        val medicines = MedicineMasterTable.list { MedicineMasterTable.code inList codes.filter { it.isMedicine }.map { it.code } }.associate { it.id to Code(it.code, true) }
        val items = NursingNeedItemTable.list { NursingNeedItemTable.medicalProcedureMasterId inList procedures.keys } + NursingNeedItemTable.list { NursingNeedItemTable.medicineMasterId inList medicines.keys }
        return items.map { NeedCode(it, it.medicalProcedureMasterId?.let(procedures::getValue) ?: medicines.getValue(it.medicineMasterId!!)) }.groupBy { it.code }
    }

    /** 同じ項目に当たるものがいくつあっても、いちばん高い点を一度だけ数える */
    private fun points(stayIds: List<Long>, from: LocalDate, to: LocalDate): (Long, LocalDate) -> Points {
        val longest = NursingNeedItemTable.maxDays.max()
        val window = NursingNeedItemTable.select(longest).single()[longest] ?: 1
        val performed = performed(stayIds, from.minusDays(window - 1L), to)
        val needs = needCodes(performed.map { Code(it.code, it.isMedicine) }.toSet())
        val byDay = mutableMapOf<Pair<Long, LocalDate>, MutableMap<String, Int>>()
        for (act in performed) {
            val current = needs[Code(act.code, act.isMedicine)].orEmpty().filter { it.item.effectiveFrom <= act.date }.groupBy { it.item.itemCode }.values.map { versions -> versions.maxBy { it.item.effectiveFrom }.item }
            for (item in current) {
                for (offset in 0L until (item.maxDays ?: 1).toLong()) {
                    byDay.getOrPut(act.hospitalizationId to act.date.plusDays(offset)) { sortedMapOf() }.merge(item.itemCode, item.points, ::maxOf)
                }
            }
        }
        return { stayId, date -> Points(byDay[stayId to date].orEmpty()) }
    }

    /** 期間の中の、病棟の患者 1 日ずつの評価。まだ来ていない日は含まない */
    fun evaluate(wards: List<Ward>, from: LocalDate, to: LocalDate): List<NursingNeedRow> {
        val byId = wards.associateBy { it.id }
        return evaluate(WardCensus.stayDays(byId.keys, from, minOf(to, AppClock.today())), byId)
    }

    private fun evaluate(days: List<StayDay>, wards: Map<Long, Ward>): List<NursingNeedRow> {
        if (days.isEmpty()) return emptyList()
        val stayIds = days.map { it.stay.id }.distinct()
        val patients = PatientTable.listByIds(days.map { it.stay.patientId })
        val points = points(stayIds, days.minOf { it.date }, days.maxOf { it.date })
        val assessed = NursingNeedAssessmentTable.list { (NursingNeedAssessmentTable.hospitalizationId inList stayIds) and NursingNeedAssessmentTable.assessedBy.isNotNull() }
            .sortedBy { it.date }.groupBy { it.hospitalizationId }
        val departments = Hospitalizations.departmentsOf(stayIds)
        val names = DepartmentTable.listByIds(departments.values.flatten().map { it.departmentId }).mapValues { it.value.name }
        return days.map { day ->
            val patient = patients.getValue(day.stay.patientId)
            val excluded = when {
                patient.birthDate != null && Ages.yearsOn(patient.birthDate, day.date) < CHILD_AGE -> NursingNeedAssessmentExcludedReason.`15歳未満`
                with(Hospitalizations) { departments[day.stay.id].orEmpty().on(day.date) }?.let { names[it.departmentId] } == OBSTETRICS -> NursingNeedAssessmentExcludedReason.産科
                else -> null
            }
            row(day, wards.getValue(day.wardId), patient, points(day.stay.id, day.date), assessed[day.stay.id].orEmpty(), excluded)
        }
    }

    private fun row(day: StayDay, ward: Ward, patient: Patient, points: Points, assessed: List<NursingNeedAssessment>, alwaysExcluded: NursingNeedAssessmentExcludedReason?): NursingNeedRow {
        val last = assessed.lastOrNull { it.date <= day.date }
        val lastScored = assessed.lastOrNull { it.date <= day.date && it.excludedReason == null }
        val number = ChronoUnit.DAYS.between(day.stay.admittedOn!!, day.date).toInt() + 1
        val isDischargeDay = day.stay.status in setOf(HospitalizationStatus.退院済, HospitalizationStatus.退院予定) && day.stay.dischargedOn == day.date
        val before = assessed.lastOrNull { it.date < day.date && it.excludedReason == null }
        val isDue = number <= DAILY_UNTIL || isDischargeDay || before == null || ChronoUnit.DAYS.between(before.date, day.date) >= INTERVAL_DAYS
        val excluded = alwaysExcluded ?: last?.excludedReason
        val state = when {
            excluded != null -> NursingNeedState.対象外
            last?.date == day.date -> NursingNeedState.評価済
            isDue -> NursingNeedState.未評価
            else -> NursingNeedState.引き継ぎ
        }
        val (a, c) = if (excluded == null) points.of('A') to points.of('C') else 0 to 0
        val b = if (excluded == null) lastScored?.bPoints ?: 0 else 0
        return NursingNeedRow(
            day.stay.id, patient, day.date, number, isDue && excluded == null, state, excluded, alwaysExcluded != null, a, b, c, if (excluded == null) points.items.keys.toList() else emptyList(),
            lastScored?.bDetail, lastScored?.date, excluded == null && meets(ward, a, b, c),
        )
    }

    /** 手順 3、4：B 項目、または対象外の理由を保存する */
    fun assess(hospitalizationId: Long, date: LocalDate, b: NursingNeedBInput?, excludedReason: NursingNeedAssessmentExcludedReason?): NursingNeedRow {
        val stay = HospitalizationTable.lock(hospitalizationId)
        if ((b == null) == (excludedReason == null)) reject("B 項目か、対象外の理由の、どちらか一つを入力してください")
        if (date > AppClock.today()) reject("まだ来ていない日は評価できません")
        val before = rowOf(stay, date)
        if (before.isAlwaysExcluded) reject("${before.excludedReason}の患者は、評価の対象外です")
        val old = NursingNeedAssessmentTable.list { (NursingNeedAssessmentTable.hospitalizationId eq hospitalizationId) and (NursingNeedAssessmentTable.date eq date) }.singleOrNull()
        val record = NursingNeedAssessment(old?.id ?: 0, stay.id, date, b?.describe(), 0, b?.points() ?: 0, 0, false, excludedReason, actor().staffId)
        val saved = if (old == null) NursingNeedAssessmentTable.add(record) else NursingNeedAssessmentTable.save(record)
        val row = rowOf(stay, date)
        NursingNeedAssessmentTable.overwrite(saved.copy(aPoints = row.aPoints, cPoints = row.cPoints, meetsStandard = row.meetsStandard))
        return row
    }

    private fun rowOf(stay: Hospitalization, date: LocalDate): NursingNeedRow {
        val wards = WardTable.listAll().filter { it.wardType in TARGETS }.associateBy { it.id }
        val day = WardCensus.stayDays(wards.keys, date, date).firstOrNull { it.stay.id == stay.id } ?: reject("$date に、評価の対象の病棟に入院していません")
        return evaluate(listOf(day), wards).single()
    }

    /** 手順 4：1 か月分の評価を、引き継いだ日も含めて保存する。A と C は、後から足された記録も入れて計算し直す */
    fun store(ward: Ward, yearMonth: String) {
        val month = parseYearMonth(yearMonth)
        val rows = evaluate(WardCensus.sameWards(ward), month.atDay(1), month.atEndOfMonth()).filter { it.state != NursingNeedState.未評価 }
        val stored = NursingNeedAssessmentTable.list { NursingNeedAssessmentTable.hospitalizationId inList rows.map { it.hospitalizationId } }.associateBy { it.hospitalizationId to it.date }
        val records = rows.map { row ->
            val old = stored[row.hospitalizationId to row.date]
            NursingNeedAssessment(
                old?.id ?: 0, row.hospitalizationId, row.date, old?.bDetail, row.aPoints, row.bPoints, row.cPoints, row.meetsStandard, row.excludedReason, old?.assessedBy,
            )
        }
        records.filter { it.id != 0L && it != stored[it.hospitalizationId to it.date] }.forEach(NursingNeedAssessmentTable::overwrite)
        NursingNeedAssessmentTable.addAll(records.filter { it.id == 0L })
    }

    fun summary(ward: Ward, from: LocalDate, to: LocalDate): NursingNeedSummary {
        val wards = WardCensus.sameWards(ward)
        val rows = evaluate(wards, from, to).filter { it.excludedReason == null }
        val assessed = rows.filter { it.state != NursingNeedState.未評価 }
        val matching = assessed.count { it.meetsStandard }
        val ratio = percent(matching, assessed.size)
        val coefficient = if (ward.wardType == WardWardType.一般) coefficient(to) else null
        return NursingNeedSummary(
            ward, from, to, FacilityStandards.nursingNeedTypeOn(wards.map { it.id }, minOf(to, AppClock.today())), matching, assessed.size, rows.size - assessed.size, ratio, coefficient, coefficient?.let { ratio + it },
        )
    }

    private fun percent(numerator: Int, denominator: Int): BigDecimal =
        if (denominator == 0) BigDecimal.ZERO.setScale(PERCENT_PLACES) else BigDecimal(numerator * 100L).divide(BigDecimal(denominator), PERCENT_PLACES, RoundingMode.HALF_UP)

    /** BR-139：病院全体の受入件数を、一般病棟の病床数で割る */
    private fun coefficient(date: LocalDate): BigDecimal? {
        val count = MedicalInstitutionTable.get(institutionId()).annualAmbulanceCount ?: return null
        val wards = WardTable.listAll().filter { it.wardType == WardWardType.一般 && date in it.period }.map { it.id }.toSet()
        val beds = RoomTable.listAll().filter { it.wardId in wards && date in it.period }.sumOf { it.bedCount }
        if (beds == 0) return null
        return (BigDecimal(count) * COEFFICIENT_PERCENT).divide(BigDecimal(beds), PERCENT_PLACES, RoundingMode.HALF_UP).min(MAX_COEFFICIENT_PERCENT).setScale(PERCENT_PLACES)
    }
}

class NursingNeedQuery : Query {
    @GraphQLDescription("UC-054 手順 2：病棟の 1 日の評価一覧。B 項目を評価する患者は isAssessmentDay で分かる。日付を省けば今日")
    fun nursingNeeds(wardId: Long, date: LocalDate? = null): List<NursingNeedRow> {
        val day = date ?: AppClock.today()
        return NursingNeeds.evaluate(WardCensus.sameWards(NursingNeeds.requireTarget(wardId)), day, day)
            .sortedWith(compareBy({ it.state != NursingNeedState.未評価 }, { it.patient.patientNumber }))
    }

    @GraphQLDescription("UC-054 手順 4：病棟の割合、救急患者応需係数、割合指数。期間は 1 年まで（FR-080）")
    fun nursingNeedSummary(wardId: Long, from: LocalDate, to: LocalDate): NursingNeedSummary {
        if (!Period(from, to).isOrdered || to > from.plusYears(1)) reject("期間は、1 年以内で選んでください")
        return NursingNeeds.summary(NursingNeeds.requireTarget(wardId), from, to)
    }
}

class NursingNeedMutation : Mutation {
    @GraphQLDescription("UC-054：B 項目を入力する。評価しなくてよい日でも、状態が変わったときは入力できる")
    fun assessNursingNeed(hospitalizationId: Long, date: LocalDate, input: NursingNeedBInput): NursingNeedRow = NursingNeeds.assess(hospitalizationId, date, input, null)

    @GraphQLDescription("UC-054 A2：対象外の患者にする。次に B 項目を入力するまで続く")
    fun excludeFromNursingNeed(hospitalizationId: Long, date: LocalDate, reason: NursingNeedAssessmentExcludedReason): NursingNeedRow = NursingNeeds.assess(hospitalizationId, date, null, reason)

    @GraphQLDescription("UC-054：1 か月分の評価を、引き継いだ日も含めて保存し、施設基準の割合と指数の結果を更新する")
    fun updateNursingNeedResults(wardId: Long, yearMonth: String): List<FacilityCriterionResult> {
        val ward = NursingNeeds.requireTarget(wardId)
        WardTable.lock(wardId)
        NursingNeeds.store(ward, yearMonth)
        return FacilityCriteria.calculateNursingNeeds(ward, yearMonth)
    }

    @GraphQLDescription("UC-054 BR-138：Ⅰ と Ⅱ を切り替える。4 月 1 日か 10 月 1 日からだけにできる")
    fun changeNursingNeedType(wardId: Long, type: FacilityStandardNursingNeedType, effectiveFrom: LocalDate): FacilityStandard {
        requirePermission(MASTER_EDIT)
        return FacilityStandards.changeNursingNeedType(NursingNeeds.requireTarget(wardId), type, effectiveFrom)
    }
}
