package com.sunlightjetrans.kurasecon.medi.billing

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList

/** 回数の単位。「3月」「2週」は、その月（週）を入れて数えた期間 */
internal class CountUnit private constructor(private val number: Int, private val kind: String) {
    /** 数え始める日。分からない単位では null */
    fun startOn(date: LocalDate): LocalDate? = when (kind) {
        "日" -> date.minusDays(number - 1L)
        "週" -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY)).minusWeeks(number - 1L)
        "月" -> date.withDayOfMonth(1).minusMonths(number - 1L)
        "患者" -> LocalDate.EPOCH
        else -> null
    }

    val label = when {
        kind == "患者" -> "1 人の患者に"
        kind == "日" && number == 1 -> "1 日"
        number == 1 -> kind
        kind == "月" -> "$number か月に"
        kind == "週" -> "$number 週間に"
        else -> "$number 日に"
    }

    companion object {
        private val PATTERN = Regex("(\\d{1,3})?(日|週|月|入院中|患者|一連)")
        fun isKnown(unit: String) = PATTERN.matches(unit)
        fun parse(unit: String): CountUnit? = PATTERN.matchEntire(unit)?.let { CountUnit(it.groupValues[1].toIntOrNull() ?: 1, it.groupValues[2]) }
    }
}

/**
 * 版にひも付く「一緒に取れない、含まれる、回数」の表で、会計の項目を見比べる（BR-505～508）。
 * 表は大きいので、会計にある項目のコードだけで引く。
 */
class ProcedureRelations(private val revisionId: Long) {
    data class Pair(val code: String, val other: String, val period: RelationPeriod, val kept: ProcedureExclusionKept, val hasException: Boolean, val isBundled: Boolean)

    private val exclusions = mutableMapOf<Set<String>, List<Pair>>()
    private val bundles = mutableMapOf<String, List<ProcedureBundle>>()
    private val groups = mutableMapOf<String, Map<String, Boolean>>()
    private val limits = mutableMapOf<String, List<ProcedureCountLimit>>()

    /** [codes] の中の、一緒に取れない組と、含まれる組。含まれる組では、[Pair.code] が含まれる項目になる */
    fun among(codes: Set<String>): List<Pair> = exclusionsAmong(codes) + bundlesAmong(codes)

    /** [codes] の中の、一緒に取れない組 */
    fun exclusionsAmong(codes: Set<String>): List<Pair> = exclusions.getOrPut(codes) { if (codes.size < 2) emptyList() else readExclusions(codes) }

    private fun readExclusions(codes: Set<String>) = ProcedureExclusionTable
        .list { (ProcedureExclusionTable.scoreTableRevisionId eq revisionId) and (ProcedureExclusionTable.procedureCode inList codes) and (ProcedureExclusionTable.otherCode inList codes) }
        .map { Pair(it.procedureCode, it.otherCode, it.period, it.kept, it.hasException, isBundled = false) }

    /** [codes] の中の、含まれる組。[Pair.code] が含まれる項目。互いに含み合う組は、どちらを残すか決まらないので、例外のある組として返す */
    fun bundlesAmong(codes: Set<String>): List<Pair> {
        if (codes.size < 2) return emptyList()
        read(codes - bundles.keys, bundles, emptyList()) { new -> ProcedureBundleTable.list { (ProcedureBundleTable.scoreTableRevisionId eq revisionId) and (ProcedureBundleTable.procedureCode inList new) }.groupBy { it.procedureCode } }
        val containing = codes.flatMap(bundles::getValue)
        if (containing.isEmpty()) return emptyList()
        read(codes - groups.keys, groups, emptyMap()) { new ->
            ProcedureBundleMemberTable.list { (ProcedureBundleMemberTable.scoreTableRevisionId eq revisionId) and (ProcedureBundleMemberTable.procedureCode inList new) }
                .groupBy { it.procedureCode }.mapValues { (_, all) -> all.associate { it.groupCode to it.hasException } }
        }
        val found = containing.flatMap { bundle ->
            codes.filter { it != bundle.procedureCode }.mapNotNull { code -> groups.getValue(code)[bundle.groupCode]?.let { Pair(code, bundle.procedureCode, bundle.period, ProcedureExclusionKept.相手, it, isBundled = true) } }
        }
        val directions = found.map { it.code to it.other }.toSet()
        return found.map { if (it.other to it.code in directions) it.copy(hasException = true) else it }
    }

    /** まだ読んでいない項目だけを読む。表にない項目は、空として覚える */
    private fun <V> read(new: Set<String>, into: MutableMap<String, V>, none: V, load: (Set<String>) -> Map<String, V>) {
        if (new.isEmpty()) return
        val found = load(new)
        new.forEach { into[it] = found[it] ?: none }
    }

    private val wardFees = mutableMapOf<String, List<ProcedureWardFee>>()
    private val wardAdditions = mutableMapOf<String, List<ProcedureWardAddition>>()

    /** 入院料の加算のグループ。加算の表に入っていない項目は、結果に入らない */
    fun wardFeesOf(codes: Set<String>): List<ProcedureWardFee> {
        read(codes - wardFees.keys, wardFees, emptyList()) { new -> ProcedureWardFeeTable.list { (ProcedureWardFeeTable.scoreTableRevisionId eq revisionId) and (ProcedureWardFeeTable.procedureCode inList new) }.groupBy { it.procedureCode } }
        return codes.flatMap(wardFees::getValue)
    }

    fun wardAdditionsOf(codes: Set<String>): Map<String, List<ProcedureWardAddition>> {
        read(codes - wardAdditions.keys, wardAdditions, emptyList()) { new -> ProcedureWardAdditionTable.list { (ProcedureWardAdditionTable.scoreTableRevisionId eq revisionId) and (ProcedureWardAdditionTable.procedureCode inList new) }.groupBy { it.procedureCode } }
        return codes.associateWith(wardAdditions::getValue).filterValues { it.isNotEmpty() }
    }

    /** 回数の上限。項目ごとに 1 回だけ読む */
    fun limitsOf(codes: Set<String>): List<ProcedureCountLimit> {
        read(codes - limits.keys, limits, emptyList()) { new -> ProcedureCountLimitTable.list { (ProcedureCountLimitTable.scoreTableRevisionId eq revisionId) and (ProcedureCountLimitTable.procedureCode inList new) }.groupBy { it.procedureCode } }
        return codes.flatMap(limits::getValue)
    }

    companion object {
        fun startOf(period: RelationPeriod, date: LocalDate): LocalDate = when (period) {
            RelationPeriod.日, RelationPeriod.同時 -> date
            RelationPeriod.週 -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
            RelationPeriod.月 -> date.withDayOfMonth(1)
        }
    }
}

/** 会計の 1 日分を、表で見比べた結果の文。[past] は、今月（今週）の、ほかの日とほかの会計で算定したもの。[known] は、算定ルールですでに見ている組で、二度は知らせない */
internal class RelationCheck(private val relations: ProcedureRelations, private val catalog: MasterCatalog, private val patientId: Long, private val accountingId: Long, private val date: LocalDate) {
    /** 例外のない組は黄、例外のある組は青で知らせる（BR-506） */
    fun problems(present: List<CountedProcedure>, past: PastCalculations, known: Set<Set<String>>, countedByRules: Set<String>): List<Problem> {
        if (present.isEmpty()) return emptyList()
        val codes = present.map { it.code }.toSet()
        return pairProblems(present, codes, past, known) + wardProblems(present, codes, known) + countProblems(present, codes, countedByRules)
    }

    /** 前に上限まで算定したものと、前に算定した行為と一緒に取れないもの（BR-537）。[recent] は、今月（今週）のほかの日とほかの会計で算定したもの */
    fun spentBefore(codes: Set<String>, recent: PastCalculations, countedByRules: Set<String>): Set<String> {
        val limits = relations.limitsOf(codes - countedByRules).mapNotNull { limit -> CountUnit.parse(limit.unit)?.startOn(date)?.let { limit to it } }
        val sinceMonth = minOf(ProcedureRelations.startOf(RelationPeriod.月, date), ProcedureRelations.startOf(RelationPeriod.週, date))
        // 今月より前から数える項目だけ、さかのぼって読む
        val long = limits.filter { it.second < sinceMonth }.map { it.first.procedureCode }.toSet()
        val earlier = PastCalculations.of(patientId, long, date, accountingId)
        val reached = limits.filter { (limit, from) -> (if (from < sinceMonth) earlier else recent).count(limit.procedureCode, from, date, null) >= limit.maxCount }.map { it.first.procedureCode }
        if (recent.codes.isEmpty()) return reached.toSet()
        fun isCharged(code: String, pair: ProcedureRelations.Pair) = pair.period != RelationPeriod.同時 && recent.count(code, ProcedureRelations.startOf(pair.period, date), date, null) > 0
        val paired = relations.exclusionsAmong(codes + recent.codes).filter { !it.hasException }.flatMap { pair ->
            listOfNotNull(
                pair.code.takeIf { it in codes && pair.kept != ProcedureExclusionKept.この項目 && isCharged(pair.other, pair) },
                pair.other.takeIf { it in codes && pair.kept != ProcedureExclusionKept.相手 && isCharged(pair.code, pair) },
            )
        }
        return (reached + paired).toSet()
    }

    /** その入院料で算定できる加算か（BR-512） */
    private fun wardProblems(present: List<CountedProcedure>, codes: Set<String>, known: Set<Set<String>>): List<Problem> {
        val fee = relations.wardFeesOf(codes).firstOrNull() ?: return emptyList()
        val additions = relations.wardAdditionsOf(codes - fee.procedureCode)
        if (additions.isEmpty()) return emptyList()
        val labels = labelsOf(present, additions.keys + fee.procedureCode)
        val (allowed, refused) = additions.entries.partition { (_, groups) -> groups.any { it.groupCode == fee.groupCode } }
        val paired = relations.exclusionsAmong(codes).map { setOf(it.code, it.other) }.toSet() + known
        val same = allowed.mapNotNull { (code, groups) -> groups.first { it.groupCode == fee.groupCode }.choice?.let { it to code } }.groupBy({ it.first }, { it.second }).values
            .filter { it.size > 1 && it.toSet() !in paired }
        return refused.map { AccountingProblemReportSeverity.`黄（請求に問題のおそれ）` to "「${labels.getValue(it.key)}」は、「${labels.getValue(fee.procedureCode)}」では算定できません" } +
            same.map { all -> AccountingProblemReportSeverity.`黄（請求に問題のおそれ）` to "入院料の加算のうち、算定できるのは一つだけです：${all.joinToString("、") { "「${labels.getValue(it)}」" }}" }
    }

    private fun pairProblems(present: List<CountedProcedure>, codes: Set<String>, past: PastCalculations, known: Set<Set<String>>): List<Problem> {
        fun isSeen(code: String, pair: ProcedureRelations.Pair) = code in codes || (pair.period != RelationPeriod.同時 && past.count(code, ProcedureRelations.startOf(pair.period, date), date, null) > 0)
        val found = relations.among(codes + past.codes)
            .filter { (it.code in codes || it.other in codes) && isSeen(it.code, it) && isSeen(it.other, it) && setOf(it.code, it.other) !in known }
            // 同じ組がいくつもあれば、含まれるもの、例外のないもの、長い期間の順に一つだけ
            .groupBy { setOf(it.code, it.other) }.values.map { same -> same.minWith(compareBy({ !it.isBundled }, { it.hasException }, { it.period != RelationPeriod.月 })) }
        if (found.isEmpty()) return emptyList()
        val labels = labelsOf(present, found.flatMap { listOf(it.code, it.other) }.toSet())
        return found.map { pair ->
            val (one, other) = labels.getValue(pair.code) to labels.getValue(pair.other)
            val elsewhere = listOf(pair.code, pair.other).firstOrNull { it !in codes }?.let { code ->
                past.datesOf(code).last { it >= ProcedureRelations.startOf(pair.period, date) }.let { day -> if (day == date) "（もう一方は、同じ日のほかの会計にあります）" else "（もう一方は、${day.monthValue} 月 ${day.dayOfMonth} 日に算定しています）" }
            }.orEmpty()
            when {
                pair.isBundled && pair.hasException -> AccountingProblemReportSeverity.`青（要確認）` to "「$one」は、「$other」に含まれることがあります。例外があるので、確かめてください$elsewhere"
                pair.isBundled -> AccountingProblemReportSeverity.`黄（請求に問題のおそれ）` to "「$one」は、「$other」に含まれます$elsewhere"
                pair.hasException -> AccountingProblemReportSeverity.`青（要確認）` to "「$one」と「$other」は、${pair.period.label}取れないことがあります。例外があるので、確かめてください$elsewhere"
                else -> AccountingProblemReportSeverity.`黄（請求に問題のおそれ）` to "「$one」と「$other」は、${pair.period.label}取れません$elsewhere"
            }
        }.sortedBy { it.severity.ordinal }
    }

    private fun countProblems(present: List<CountedProcedure>, codes: Set<String>, countedByRules: Set<String>): List<Problem> {
        val limits = relations.limitsOf(codes - countedByRules).mapNotNull { limit -> CountUnit.parse(limit.unit)?.let { unit -> unit.startOn(date)?.let { Triple(limit, unit, it) } } }
        if (limits.isEmpty()) return emptyList()
        // 長い期間の上限を持つ項目だけ、前の会計をさかのぼって数える
        val past = PastCalculations.of(patientId, limits.map { it.first.procedureCode }.toSet(), date, accountingId)
        val counts = present.associateBy { it.code }
        val over = limits.mapNotNull { (limit, unit, from) ->
            val before = past.count(limit.procedureCode, from, date, null)
            if (before + counts.getValue(limit.procedureCode).count <= limit.maxCount) null else Triple(limit, unit, before)
        }.distinctBy { it.first.procedureCode to it.first.unit }
        val labels = labelsOf(present, over.map { it.first.procedureCode }.toSet())
        return over.map { (limit, unit, before) ->
            val state = if (before == 0) "今回の分で超えます" else "この期間に、前に $before 回算定しています"
            val message = "「${labels.getValue(limit.procedureCode)}」は、${unit.label} ${limit.maxCount} 回までです。$state"
            if (limit.hasException) AccountingProblemReportSeverity.`青（要確認）` to "$message。例外があるので、確かめてください" else AccountingProblemReportSeverity.`黄（請求に問題のおそれ）` to message
        }
    }

    /** 「創傷処置（J000）」のように、名前と区分番号で示す（BR-505） */
    private fun labelsOf(present: List<CountedProcedure>, codes: Set<String>): Map<String, String> {
        val here = present.associate { it.code to (it.name to it.section) }
        val others = catalog.proceduresOn(codes - here.keys, date).mapValues { it.value.name to it.value.sectionCode }
        return codes.associateWith { code ->
            val (name, section) = here[code] ?: others[code] ?: (code to null)
            val short = if (name.length > NAME_LENGTH) name.take(NAME_LENGTH) + "…" else name
            if (section == null) short else "$short（$section）"
        }
    }

    private companion object {
        /** 点数表の名前には、とても長いものがある */
        const val NAME_LENGTH = 100
    }
}
