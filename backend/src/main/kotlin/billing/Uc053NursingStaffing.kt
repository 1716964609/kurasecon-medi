package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.Csv
import com.sunlightjetrans.kurasecon.medi.common.CsvImportResult
import com.sunlightjetrans.kurasecon.medi.common.CsvRow
import com.sunlightjetrans.kurasecon.medi.common.JST
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.isTimeOfDay
import com.sunlightjetrans.kurasecon.medi.common.parseYearMonth
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.Staff
import com.sunlightjetrans.kurasecon.medi.karte.StaffTable
import com.sunlightjetrans.kurasecon.medi.karte.Ward
import com.sunlightjetrans.kurasecon.medi.karte.WardCatalog
import com.sunlightjetrans.kurasecon.medi.karte.WardCensus
import com.sunlightjetrans.kurasecon.medi.karte.WardTable
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greater
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.less

@GraphQLDescription("1 人の、1 か月の勤務")
data class NurseMonth(
    val staff: Staff,
    @GraphQLDescription("看護職員（保健師、助産師、看護師、准看護師）か") val isNurse: Boolean,
    @GraphQLDescription("この病棟で算入する時間") val countedHours: BigDecimal,
    @GraphQLDescription("この病棟の夜勤の時間") val nightHours: BigDecimal,
    @GraphQLDescription("算入しない時間（BR-135）") val excludedHours: BigDecimal,
    @GraphQLDescription("月平均夜勤時間の計算に入れない理由（A1）。入れるときは空") val nightExclusion: String?,
    val shifts: List<NursingShiftRecord>,
)

@GraphQLDescription("様式9 の計算の結果")
data class WardStaffingView(
    val report: WardStaffingReport,
    val ward: Ward,
    @GraphQLDescription("1 日平均入院患者数の算出期間（BR-136）") val patientsFrom: LocalDate,
    val patientsTo: LocalDate,
    @GraphQLDescription("届け出た看護配置の区分") val nursingRatio: Int,
    @GraphQLDescription("1 日看護配置数が、必要人数を満たすか") val meetsRatio: Boolean,
    @GraphQLDescription("夜勤従事者数") val nightNurses: BigDecimal,
    @GraphQLDescription("72 時間を超えた分（A2）。超えていなければ 0") val nightExcessHours: BigDecimal,
    @GraphQLDescription("72 時間を超えて何か月目か。超えていなければ 0") val nightExcessMonths: Int,
    @GraphQLDescription("A2：超えたときの説明") val notice: String?,
    val people: List<NurseMonth>,
)

/** 様式9。式は、様式9（令和 8 年）の〔Ｃ／（日数×８）〕〔（Ａ／配置区分の数）×３〕〔（Ｄ－Ｅ）／Ｂ〕による */
object NursingStaffing {
    val HEADERS = listOf("職員のメールアドレス", "開始", "終了", "算入できない分", "うち夜勤帯の分", "夜勤専従")
    private val NURSES = setOf("保健師", "助産師", "看護師", "准看護師")
    private const val NIGHT_HOURS = 16L
    private const val MIN_NIGHT_MINUTES = 16 * 60
    private const val MAX_SHIFT_MINUTES = 24 * 60L
    private val MINUTES_PER_HOUR = BigDecimal(60)
    private val MAX_NIGHT_HOURS = BigDecimal(72)
    private val TOLERATED_NIGHT_HOURS = MAX_NIGHT_HOURS * BigDecimal("1.1")
    private const val TOLERATED_MONTHS = 3

    private fun monthOf(value: String) = parseYearMonth(value).let { it.atDay(1).atJst() to it.plusMonths(1).atDay(1).atJst() }

    private fun shiftsOf(wardId: Long, yearMonth: String): List<NursingShiftRecord> = monthOf(yearMonth).let { (from, until) ->
        NursingShiftRecordTable.list { (NursingShiftRecordTable.wardId inList WardCatalog.sameWardIds(wardId)) and (NursingShiftRecordTable.startsAt greaterEq from) and (NursingShiftRecordTable.startsAt less until) }
    }

    /** 病棟の内容を変える前に作った様式9 も返す。確定したものがあれば、それを優先する */
    private fun reportOf(wardId: Long, yearMonth: String): WardStaffingReport? =
        WardStaffingReportTable.list { (WardStaffingReportTable.wardId inList WardCatalog.sameWardIds(wardId)) and (WardStaffingReportTable.yearMonth eq yearMonth) }
            .maxWithOrNull(compareBy({ it.status == WardStaffingReportStatus.確定 }, { it.wardId }))

    /** 確定した様式9。同じ名前の病棟が二つあるときは、新しいほう */
    fun confirmed(wardIds: List<Long>, yearMonth: String): WardStaffingReport? = WardStaffingReportTable.list {
        (WardStaffingReportTable.wardId inList wardIds) and (WardStaffingReportTable.yearMonth eq yearMonth) and (WardStaffingReportTable.status eq WardStaffingReportStatus.確定)
    }.maxByOrNull { it.wardId }

    private fun requireOpen(wardId: Long, yearMonth: String) {
        // 同じ病棟の取り込みと確定を、順番に行う
        WardTable.lock(WardCatalog.sameWardIds(wardId).min())
        if (reportOf(wardId, yearMonth)?.status == WardStaffingReportStatus.確定) reject("$yearMonth の様式9 は確定しています")
    }

    /** 勤務表の実績を取り込む。同じ病棟と月を取り込み直すと、前の内容と入れ替わる */
    fun import(wardId: Long, yearMonth: String, nightStartsAt: String, csv: String, isCheckOnly: Boolean): CsvImportResult {
        val month = parseYearMonth(yearMonth)
        if (!isTimeOfDay(nightStartsAt)) reject("夜勤時間帯の開始は「17:00」の形で入力してください")
        requireOpen(wardId, yearMonth)
        val nightStart = LocalTime.parse(nightStartsAt)
        val staff = StaffTable.listAll().associateBy { it.email }
        val old = shiftsOf(wardId, yearMonth)
        if (!isCheckOnly) old.forEach { NursingShiftRecordTable.remove(it.id) }
        val result = Csv.import(csv, HEADERS, isCheckOnly) { row ->
            val shift = shiftFrom(row, wardId, month, nightStart, staff)
            val overlaps = NursingShiftRecordTable.exists {
                (NursingShiftRecordTable.staffId eq shift.staffId) and (NursingShiftRecordTable.startsAt less shift.endsAt) and (NursingShiftRecordTable.endsAt greater shift.startsAt)
            }
            if (overlaps && !(isCheckOnly && old.any { it.staffId == shift.staffId })) reject("同じ職員の勤務と時間が重なります")
            NursingShiftRecordTable.add(shift)
        }
        if (!isCheckOnly && result.registered > 0) calculate(wardId, yearMonth)
        return result
    }

    private fun shiftFrom(row: CsvRow, wardId: Long, month: YearMonth, nightStart: LocalTime, staff: Map<String, Staff>): NursingShiftRecord {
        fun time(name: String): OffsetDateTime? = runCatching { LocalDateTime.parse(row.required(name).replace(' ', 'T')).atZone(JST).toOffsetDateTime() }.getOrNull()
        val person = staff[row.required("職員のメールアドレス")]
        val start = time("開始")
        val end = time("終了")
        val excluded = row.int("算入できない分") ?: 0
        val excludedNight = row.int("うち夜勤帯の分") ?: 0
        val isNightOnly = row.flag("夜勤専従")
        if (person == null) reject("この医療機関の職員ではありません")
        if (start == null || end == null) reject("開始と終了は「2026-06-01 08:30」の形で入力してください")
        val worked = ChronoUnit.MINUTES.between(start, end)
        val night = nightMinutes(start, end, nightStart)
        validate {
            check(YearMonth.from(start.toLocalDate()) == month) { "$month の勤務ではありません" }
            check(worked in 1..MAX_SHIFT_MINUTES) { "終了は、開始の後の 24 時間以内にしてください" }
            check(excluded in 0..worked && excludedNight in 0..minOf(excluded.toLong(), night) && excluded - excludedNight <= worked - night) { "算入できない分が、勤務の時間より長くなっています" }
        }
        return NursingShiftRecord(0, person.id, wardId, start, end, (night - excludedNight).toInt(), excluded, isNightOnly)
    }

    /** 夜勤時間帯（16 時間）と重なる分数 */
    private fun nightMinutes(start: OffsetDateTime, end: OffsetDateTime, nightStart: LocalTime): Long = (-1L..1L).sumOf { offset ->
        val from = start.toLocalDate().plusDays(offset).atTime(nightStart).atZone(JST).toOffsetDateTime()
        ChronoUnit.MINUTES.between(maxOf(start, from), minOf(end, from.plusHours(NIGHT_HOURS))).coerceAtLeast(0)
    }

    /** 手順 3：算入できない時間を直し、計算し直す */
    fun correct(shiftId: Long, excludedMinutes: Int, nightMinutes: Int): WardStaffingView {
        val shift = NursingShiftRecordTable.get(shiftId)
        val yearMonth = YearMonth.from(shift.startsAt.atZoneSameInstant(JST)).toString()
        requireOpen(shift.wardId, yearMonth)
        val worked = ChronoUnit.MINUTES.between(shift.startsAt, shift.endsAt)
        if (excludedMinutes !in 0..worked || nightMinutes !in 0..(worked - excludedMinutes)) reject("算入できない分と夜勤の分が、勤務の時間に合いません")
        NursingShiftRecordTable.overwrite(shift.copy(excludedMinutes = excludedMinutes, nightMinutes = nightMinutes))
        return calculate(shift.wardId, yearMonth)
    }

    fun calculate(wardId: Long, yearMonth: String): WardStaffingView {
        requireOpen(wardId, yearMonth)
        val figures = figures(WardTable.get(wardId), yearMonth)
        val old = reportOf(wardId, yearMonth)
        val report = WardStaffingReport(
            old?.id ?: 0, old?.wardId ?: wardId, yearMonth, figures.averagePatients, figures.nursesPerDay, figures.requiredNurses, figures.averageNightHours, WardStaffingReportStatus.未確定,
        )
        return view(if (old == null) WardStaffingReportTable.add(report) else WardStaffingReportTable.save(report), figures)
    }

    fun confirm(wardId: Long, yearMonth: String): WardStaffingView {
        // 取り込んだ後の入退院も反映してから確定する
        val view = calculate(wardId, yearMonth)
        if (view.people.isEmpty()) reject("$yearMonth の勤務表を取り込んでから確定してください")
        return view.copy(report = WardStaffingReportTable.save(view.report.copy(status = WardStaffingReportStatus.確定)))
    }

    fun view(wardId: Long, yearMonth: String): WardStaffingView {
        val ward = WardTable.get(wardId)
        val report = reportOf(wardId, yearMonth) ?: reject("$yearMonth の勤務表が取り込まれていません")
        return view(report, figures(ward, yearMonth))
    }

    private class Figures(
        val ward: Ward, val patientsFrom: LocalDate, val patientsTo: LocalDate, val averagePatients: Int, val nursingRatio: Int, val requiredNurses: Int,
        val nursesPerDay: BigDecimal, val nightNurses: BigDecimal, val averageNightHours: BigDecimal, val people: List<NurseMonth>,
    )

    private fun figures(ward: Ward, yearMonth: String): Figures {
        val month = parseYearMonth(yearMonth)
        val to = month.atEndOfMonth()
        val wards = WardCensus.sameWards(ward)
        // BR-136：直近 1 年間。開いてから 1 年たっていない病棟は、開いた日から数える
        val opened = if (wards.any { it.validFrom == null }) null else wards.minOf { it.validFrom!! }
        val from = maxOf(month.minusMonths(11).atDay(1), opened ?: LocalDate.MIN)
        if (from > to) reject("$yearMonth は、病棟を開く前の月です")
        val patientDays = WardCensus.patientDays(wards.map { it.id }, from, to)
        val average = BigDecimal(patientDays).divide(BigDecimal(ChronoUnit.DAYS.between(from, to) + 1), 0, RoundingMode.CEILING).toInt()
        val ratio = FacilityStandards.nursingRatioOn(wards.map { it.id }, to) ?: reject("${ward.name}の看護配置の届出が、施設基準の台帳にありません")
        val people = people(ward.id, yearMonth)
        val nurses = people.filter { it.isNurse }
        val counted = nurses.flatMap { it.shifts }.sumOf { ChronoUnit.MINUTES.between(it.startsAt, it.endsAt) - it.excludedMinutes }
        val nightNurses = nurses.filter { it.nightExclusion == null }
        val shares = nightShares(nightNurses, yearMonth)
        val nightCount = shares.values.fold(BigDecimal.ZERO, BigDecimal::add)
        val nightMinutes = nightNurses.flatMap { it.shifts }.sumOf { it.nightMinutes }
        return Figures(
            ward, from, to, average, ratio,
            BigDecimal(average * 3).divide(BigDecimal(ratio), 0, RoundingMode.CEILING).toInt(),
            BigDecimal(counted).divide(MINUTES_PER_HOUR * BigDecimal(month.lengthOfMonth() * 8), 1, RoundingMode.DOWN),
            nightCount,
            if (nightCount.signum() == 0) BigDecimal("0.0") else BigDecimal(nightMinutes).divide(MINUTES_PER_HOUR * nightCount, 1, RoundingMode.DOWN),
            people,
        )
    }

    private fun hours(minutes: Long): BigDecimal = BigDecimal(minutes).divide(MINUTES_PER_HOUR, 2, RoundingMode.HALF_UP)

    private fun people(wardId: Long, yearMonth: String): List<NurseMonth> {
        val byStaff = shiftsOf(wardId, yearMonth).groupBy { it.staffId }
        val staff = StaffTable.listByIds(byStaff.keys)
        val nights = allNightMinutes(byStaff.keys, yearMonth)
        return byStaff.map { (staffId, shifts) ->
            val person = staff.getValue(staffId)
            val excluded = shifts.sumOf { it.excludedMinutes.toLong() }
            val exclusion = when {
                shifts.any { it.isNightOnly } -> "夜勤専従者"
                nights.getValue(staffId) < MIN_NIGHT_MINUTES -> "月の夜勤が 16 時間未満"
                else -> null
            }
            NurseMonth(
                person, person.occupation in NURSES, hours(shifts.sumOf { ChronoUnit.MINUTES.between(it.startsAt, it.endsAt) } - excluded), hours(shifts.sumOf { it.nightMinutes.toLong() }),
                hours(excluded), exclusion, shifts.sortedBy { it.startsAt },
            )
        }.sortedBy { it.staff.id }
    }

    /** すべての病棟での、1 か月の夜勤の分数 */
    private fun allNightMinutes(staffIds: Collection<Long>, yearMonth: String): Map<Long, Int> {
        val (from, until) = monthOf(yearMonth)
        return NursingShiftRecordTable.list { (NursingShiftRecordTable.staffId inList staffIds) and (NursingShiftRecordTable.startsAt greaterEq from) and (NursingShiftRecordTable.startsAt less until) }
            .groupBy { it.staffId }.mapValues { (_, shifts) -> shifts.sumOf { it.nightMinutes } }
    }

    /** 夜勤従事者数。ほかの病棟でも夜勤をした人は、この病棟の夜勤の割合で数える */
    private fun nightShares(nurses: List<NurseMonth>, yearMonth: String): Map<Long, BigDecimal> {
        val all = allNightMinutes(nurses.map { it.staff.id }, yearMonth)
        return nurses.associate { nurse -> nurse.staff.id to BigDecimal(nurse.shifts.sumOf { it.nightMinutes }).divide(BigDecimal(all.getValue(nurse.staff.id)), 10, RoundingMode.HALF_UP) }
    }

    private fun view(report: WardStaffingReport, figures: Figures): WardStaffingView {
        val excess = (report.averageNightHours - MAX_NIGHT_HOURS).max(BigDecimal.ZERO)
        val months = if (excess.signum() == 0) 0 else excessMonths(report)
        val isTolerated = report.averageNightHours <= TOLERATED_NIGHT_HOURS && months <= TOLERATED_MONTHS
        val notice = "月平均夜勤時間が 72 時間を ${excess.stripTrailingZeros().toPlainString()} 時間超えています（$months か月目）。1 割以内（79.2 時間まで）で 3 か月以内なら、変更の届出は不要です。" +
            if (isTolerated) "いまは、この範囲に入っています" else "いまは、この範囲を超えています"
        return WardStaffingView(
            report, figures.ward, figures.patientsFrom, figures.patientsTo, figures.nursingRatio, report.nursesPerDay >= BigDecimal(report.requiredNurses), figures.nightNurses, excess, months,
            notice.takeIf { months > 0 }, figures.people,
        )
    }

    /** この月までに、72 時間を続けて超えた月の数 */
    private fun excessMonths(report: WardStaffingReport): Int {
        val month = parseYearMonth(report.yearMonth)
        val before = (1L..TOLERATED_MONTHS).map { month.minusMonths(it).toString() }
        val exceeded = WardStaffingReportTable.list { (WardStaffingReportTable.wardId inList WardCatalog.sameWardIds(report.wardId)) and (WardStaffingReportTable.yearMonth inList before) }
            .filter { it.averageNightHours > MAX_NIGHT_HOURS }.map { it.yearMonth }.toSet()
        return 1 + before.takeWhile { it in exceeded }.size
    }

    /** 手順 6：様式9 に書き写す内容を CSV にする */
    fun export(view: WardStaffingView): String {
        if (view.report.status != WardStaffingReportStatus.確定) reject("様式9 は、確定してから出力してください")
        val totals = listOf(
            listOf("病棟", view.ward.name), listOf("対象月", view.report.yearMonth), listOf("配置区分", "${view.nursingRatio}対1"),
            listOf("1日平均入院患者数〔A〕", "${view.report.averagePatients}", "${view.patientsFrom}", "${view.patientsTo}"), listOf("月平均1日当たり看護職員配置数", view.report.nursesPerDay.toPlainString()),
            listOf("1日看護職員配置数（必要数）", "${view.report.requiredNurses}"), listOf("月平均夜勤時間数", view.report.averageNightHours.toPlainString()),
            listOf("氏名", "種別", "月延べ勤務時間数", "夜勤時間数", "算入しない時間数", "夜勤の計算から除く理由"),
        )
        val people = view.people.map { listOf(it.staff.name, it.staff.occupation.orEmpty(), it.countedHours.toPlainString(), it.nightHours.toPlainString(), it.excludedHours.toPlainString(), it.nightExclusion.orEmpty()) }
        return (totals + people).joinToString("\r\n", postfix = "\r\n") { row -> row.joinToString(",") { "\"${it.replace("\"", "\"\"")}\"" } }
    }
}

class NursingStaffingQuery : Query {
    @GraphQLDescription("UC-053：様式9 の計算の結果と、1 人ずつの勤務")
    fun wardStaffing(wardId: Long, yearMonth: String): WardStaffingView = NursingStaffing.view(wardId, yearMonth)

    @GraphQLDescription("UC-053：確定した様式9 を、CSV の文字列で出力する")
    fun exportForm9(wardId: Long, yearMonth: String): String = NursingStaffing.export(NursingStaffing.view(wardId, yearMonth))
}

class NursingStaffingMutation : Mutation {
    @GraphQLDescription("UC-053：勤務表の実績を取り込み、計算する。nightStartsAt は、夜勤時間帯（16 時間）の始まり")
    fun importNursingShifts(wardId: Long, yearMonth: String, nightStartsAt: String, csv: String, isCheckOnly: Boolean = false): CsvImportResult =
        NursingStaffing.import(wardId, yearMonth, nightStartsAt, csv, isCheckOnly)

    @GraphQLDescription("UC-053：算入できない時間（BR-135）を直し、計算し直す。nightMinutes は、除いた後の夜勤の分数")
    fun correctNursingShift(id: Long, excludedMinutes: Int, nightMinutes: Int): WardStaffingView = NursingStaffing.correct(id, excludedMinutes, nightMinutes)

    @GraphQLDescription("UC-053：様式9 を確定する")
    fun confirmWardStaffing(wardId: Long, yearMonth: String): WardStaffingView = NursingStaffing.confirm(wardId, yearMonth)
}
