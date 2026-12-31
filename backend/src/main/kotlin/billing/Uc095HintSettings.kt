package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.common.serialize
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.ClinicalDocument
import com.sunlightjetrans.kurasecon.medi.karte.ClinicalDocumentStatus
import com.sunlightjetrans.kurasecon.medi.karte.ClinicalDocumentTable
import com.sunlightjetrans.kurasecon.medi.karte.ClinicalDocumentTypeTable
import com.sunlightjetrans.kurasecon.medi.karte.DepartmentTable
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationDepartmentTable
import com.sunlightjetrans.kurasecon.medi.karte.MASTER_EDIT
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import com.sunlightjetrans.kurasecon.medi.karte.StaffTable
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import java.text.Normalizer
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.Join
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.alias
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.count
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.exists
import org.jetbrains.exposed.v1.core.greater
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.inSubQuery
import org.jetbrains.exposed.v1.core.innerJoin
import org.jetbrains.exposed.v1.core.isNotNull
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.core.notExists
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.select

@GraphQLDescription("手がかりの項目と種類ごとの、効き目（UC-095 手順 2）。医師ごとには分けない（BR-428）")
data class HintStatistic(
    val procedureCode: String, val itemName: String, val kind: CalculationHintKind,
    @GraphQLDescription("示した件数。続いている入院の手がかりは、最初の日に 1 件と数える") val shown: Int,
    @GraphQLDescription("解消した件数") val resolved: Int,
    @GraphQLDescription("「行っていない」と答えた件数") val notDone: Int,
    @GraphQLDescription("「当てはまらない」と答えた件数") val notApplicable: Int,
    @GraphQLDescription("「書いてある」と答えた件数") val alreadyWritten: Int,
    @GraphQLDescription("「このまま進める」と答えた件数") val proceeded: Int,
    @GraphQLDescription("手がかりの後に算定した点数。解消した後に、確定した会計に入った分だけ（BR-429）") val confirmedPoints: Int,
    @GraphQLDescription("見直しの印（BR-427）") val needsReview: Boolean,
    @GraphQLDescription("いちばん新しい調整。保存した日の分は、翌日から使う") val setting: HintSetting?,
)

@GraphQLDescription("「書いてある」と答えた記録の、語句の前後の文。患者の名前は出さない")
data class HintExcerpt(val serviceDate: LocalDate, val text: String)

data class HintSettingInput(
    val procedureCode: String, val kind: CalculationHintKind, val isEnabled: Boolean,
    @GraphQLDescription("国のルールの語句に足す語句。1 行に一つ（BR-430）。「請求できないおそれ」には使えない") val extraKeywords: String? = null,
    @GraphQLDescription("知らせる職種を変えるときだけ入れる") val responsibleRole: ResponsibleRole? = null,
    val reason: String,
)

@GraphQLDescription("この 3 か月に示した手がかりに、調整を当てはめ直した結果（UC-095 手順 6）")
data class HintSettingTrial(val shownBefore: Int, val shownAfter: Int)

@GraphQLDescription("手がかりの調整の 1 件を、画面に示す形にしたもの")
data class HintSettingView(val setting: HintSetting, val itemName: String, val changedByName: String, @GraphQLDescription("新しい版で廃止されたコード（A2）") val isAbolished: Boolean)

/** 手がかりの効き目（UC-095 手順 1～4） */
object HintStatistics {
    private const val CHUNK = 5000

    /** BR-427：仮の値（Q-408） */
    private const val MIN_SHOWN = 20
    private const val MIN_RESOLVED_TENTHS = 2
    private const val MAX_WRITTEN_TENTHS = 1

    fun needsReview(shown: Int, resolved: Int, alreadyWritten: Int) = shown >= MIN_SHOWN && (resolved * 10 < shown * MIN_RESOLVED_TENTHS || alreadyWritten * 10 > shown * MAX_WRITTEN_TENTHS)

    private data class Item(val code: String, val kind: CalculationHintKind)

    /** 項目のコードを持たない手がかり（評価の不足、医薬品の自院の手がかり）は、集計しない */
    private fun isTarget(from: LocalDate, to: LocalDate, departmentId: Long?, isInpatient: Boolean?): Op<Boolean> {
        val hints = CalculationHintTable
        var where = (hints.serviceDate greaterEq from) and (hints.serviceDate lessEq to) and hints.procedureCode.isNotNull()
        if (isInpatient != null) where = where and (if (isInpatient) hints.hospitalizationId.isNotNull() else hints.sessionId.isNotNull())
        if (departmentId != null) where = where and isIn(departmentId)
        return where
    }

    /** 外来は担当医の診療科、入院は手がかりの最初の日の診療科 */
    private fun isIn(departmentId: Long): Op<Boolean> {
        val hints = CalculationHintTable
        val visits = SessionTable.innerJoin(StaffTable, { doctorId }, { id }).select(SessionTable.id).where { StaffTable.departmentId eq departmentId }
        val moves = HospitalizationDepartmentTable
        val later = moves.alias("later_move")
        val isLast = notExists(
            later.select(later[moves.id]).where {
                (later[moves.hospitalizationId] eq moves.hospitalizationId) and (later[moves.isCompleted] eq true) and (later[moves.startDate] lessEq hints.serviceDate) and
                    ((later[moves.startDate] greater moves.startDate) or ((later[moves.startDate] eq moves.startDate) and (later[moves.id] greater moves.id)))
            },
        )
        val stays = moves.select(moves.id).where {
            (moves.hospitalizationId eq hints.hospitalizationId) and (moves.departmentId eq departmentId) and (moves.isCompleted eq true) and (moves.startDate lessEq hints.serviceDate) and isLast
        }
        return (hints.sessionId inSubQuery visits) or exists(stays)
    }

    fun of(from: LocalDate, to: LocalDate, departmentId: Long?, isInpatient: Boolean?): List<HintStatistic> {
        checkPeriod(from, to)
        departmentId?.let(DepartmentTable::get)
        val hints = CalculationHintTable
        val count = hints.id.count()
        val target = isTarget(from, to, departmentId, isInpatient)
        val counts = hints.select(hints.procedureCode, hints.kind, hints.status, hints.answer, count).where { target }.groupBy(hints.procedureCode, hints.kind, hints.status, hints.answer)
            .groupBy({ Item(it[hints.procedureCode]!!, it[hints.kind]) }) { Triple(it[hints.status], it[hints.answer], it[count].toInt()) }
        if (counts.isEmpty()) return emptyList()
        val names = ItemNames.of(counts.keys.map { it.code })
        val points = confirmedPoints(target)
        val settings = HintSettingRecords.latest().associateBy { Item(it.procedureCode, it.kind) }
        return counts.map { (item, rows) ->
            fun answered(answer: CalculationHintAnswer) = rows.filter { it.second == answer }.sumOf { it.third }
            val shown = rows.sumOf { it.third }
            val resolved = rows.filter { it.first == CalculationHintStatus.解消 }.sumOf { it.third }
            val written = answered(CalculationHintAnswer.書いてある)
            HintStatistic(
                item.code, names[item.code] ?: item.code, item.kind, shown, resolved, answered(CalculationHintAnswer.行っていない), answered(CalculationHintAnswer.当てはまらない), written,
                answered(CalculationHintAnswer.このまま進める), points[item] ?: 0, needsReview(shown, resolved, written), settings[item],
            )
        }.sortedWith(compareByDescending<HintStatistic> { it.needsReview }.thenByDescending { it.shown }.thenBy { it.procedureCode }.thenBy { it.kind })
    }

    fun checkPeriod(from: LocalDate, to: LocalDate) {
        if (from > to) reject("期間の終わりは、始まり以降の日にしてください")
    }

    /** 確定した会計の 1 行。[date] は入院だけが持つ */
    private data class Billed(val item: Item, val unitId: Long, val date: LocalDate?, val times: Int)

    /** BR-429：解消した後に確定した会計に、その項目が入った分。同じ項目の手がかりがいくつあっても、1 回だけ数える */
    private fun confirmedPoints(target: Op<Boolean>): Map<Item, Int> {
        val hints = CalculationHintTable
        val isResolvedItem = target and (hints.status eq CalculationHintStatus.解消) and (MedicalProcedureMasterTable.code eq hints.procedureCode)
        fun Join.withItems() = innerJoin(CalculationItemTable, { CalculationUnitTable.id }, { calculationUnitId }).innerJoin(MedicalProcedureMasterTable, { CalculationItemTable.medicalProcedureMasterId }, { id })
        val visits = hints.innerJoin(SessionAccountingTable, { sessionId }, { sessionId }).innerJoin(CalculationUnitTable, { SessionAccountingTable.id }, { sessionAccountingId }).withItems()
            .select(hints.procedureCode, hints.kind, CalculationUnitTable.id, CalculationUnitTable.times).withDistinct()
            .where { isResolvedItem and (SessionAccountingTable.status eq SessionAccountingStatus.確定) and (SessionAccountingTable.confirmedAt greaterEq hints.resolvedAt) }
            .map { Billed(Item(it[hints.procedureCode]!!, it[hints.kind]), it[CalculationUnitTable.id], null, it[CalculationUnitTable.times]) }
        // ロックした月の手がかりは変わらないので、ロックは、解消した後にしたものになる
        val days = hints.innerJoin(CostCalendarTable, { hospitalizationId }, { hospitalizationId }).innerJoin(CalculationUnitTable, { CostCalendarTable.id }, { costCalendarId }).withItems()
            .innerJoin(CalculationDailyCountTable, { CalculationUnitTable.id }, { calculationUnitId })
            .select(hints.procedureCode, hints.kind, CalculationUnitTable.id, CalculationDailyCountTable.serviceDate, CalculationDailyCountTable.count).withDistinct()
            .where {
                isResolvedItem and (CostCalendarTable.isLocked eq true) and (CalculationDailyCountTable.count greater 0) and
                    ((CalculationDailyCountTable.serviceDate eq hints.serviceDate) or ((CalculationDailyCountTable.serviceDate greaterEq hints.serviceDate) and (CalculationDailyCountTable.serviceDate lessEq hints.lastServiceDate)))
            }
            .map { Billed(Item(it[hints.procedureCode]!!, it[hints.kind]), it[CalculationUnitTable.id], it[CalculationDailyCountTable.serviceDate], it[CalculationDailyCountTable.count]) }
        val sums = mutableMapOf<Item, Int>()
        for (part in (visits + days).chunked(CHUNK)) {
            val units = CalculationUnits.withItems(CalculationUnitTable.listByIds(part.map { it.unitId }.toSet()).values.toList()).associateBy { it.unit.id }
            val masters = ItemMasters.of(units.values.flatMap { it.items })
            for (billed in part) sums.merge(billed.item, pointsIn(units.getValue(billed.unitId), billed.item.code, masters) * billed.times, Int::plus)
        }
        return sums
    }

    /** 算定単位の 1 回の点数のうち、[code] の分。ほかの項目と一緒の算定単位では、マスターの点数で求める */
    private fun pointsIn(target: UnitWithItems, code: String, masters: ItemMasters): Int {
        val counted = target.items.filter { it.commentMasterId == null && PointCalculator.isCounted(target.unit, it) }
        fun isOwn(item: CalculationItem) = masters.procedureOf(item)?.code == code
        return when {
            counted.none(::isOwn) -> 0
            counted.all(::isOwn) -> target.unit.points
            else -> PointCalculator(masters, emptyMap()).pointsOf(listOf(target), ::isOwn).getValue(target.unit.id)
        }
    }

    // ここから、「書いてある」と答えた記録（手順 4）

    private const val MAX_EXCERPTS = 50

    /** 新しい順。語句のない「請求できないおそれ」は、空になる */
    fun excerpts(code: String, kind: CalculationHintKind, from: LocalDate, to: LocalDate): List<HintExcerpt> {
        checkPeriod(from, to)
        val hints = CalculationHintTable.newest(CalculationHintTable.serviceDate, MAX_EXCERPTS) {
            (CalculationHintTable.procedureCode eq code) and (CalculationHintTable.kind eq kind) and (CalculationHintTable.serviceDate greaterEq from) and (CalculationHintTable.serviceDate lessEq to) and
                (CalculationHintTable.answer eq CalculationHintAnswer.書いてある) and CalculationHintTable.recordRequirementId.isNotNull()
        }
        if (hints.isEmpty()) return emptyList()
        val requirements = RecordRequirementTable.listByIds(hints.mapNotNull { it.recordRequirementId }.toSet())
        val extra = HintSettingRecords.latest().firstOrNull { it.procedureCode == code && it.kind == kind }?.extraKeywords.orEmpty()
        val records = HintRecords(hints)
        val patients = PatientTable.listByIds(hints.map { it.patientId }.toSet())
        return hints.mapNotNull { hint ->
            val requirement = requirements.getValue(hint.recordRequirementId!!)
            val words = SearchableText.wordsIn("${requirement.keywords}\n$extra\n${requirement.name}")
            val mask = NameMask(patients.getValue(hint.patientId))
            RecordExcerpt.of(records.daysOf(hint).flatMap(records::documentsOn).map { mask.hide(it.content) }, words)?.let { HintExcerpt(hint.serviceDate, it) }
        }
    }
}

/** 手がかりを示した日の記録を、まとめて読む */
class HintRecords(hints: List<CalculationHint>) {
    /** 外来は受診、入院は入院と日付 */
    data class Day(val sessionId: Long?, val stayId: Long?, val date: LocalDate)

    /** 入院の手がかりのうち、いまも足りない日 */
    private val lacking: Map<Pair<Long, String>, List<LocalDate>> = hints.filter { it.hospitalizationId != null }.chunked(CHUNK).flatMap { part ->
        CostCalendarTable.innerJoin(AccountingProblemReportTable, { id }, { costCalendarId }).select(CostCalendarTable.hospitalizationId, AccountingProblemReportTable.hintKey, AccountingProblemReportTable.serviceDate)
            .where { (CostCalendarTable.hospitalizationId inList part.map { it.hospitalizationId!! }.toSet()) and (AccountingProblemReportTable.hintKey inList part.map { it.hintKey }.toSet()) }
            .map { (it[CostCalendarTable.hospitalizationId] to it[AccountingProblemReportTable.hintKey]!!) to it[AccountingProblemReportTable.serviceDate]!! }
    }.groupBy({ it.first }, { it.second })

    fun daysOf(hint: CalculationHint): Set<Day> {
        val stayId = hint.hospitalizationId ?: return setOf(Day(hint.sessionId, null, hint.serviceDate))
        return (lacking[stayId to hint.hintKey].orEmpty().filter { it in hint.serviceDate..(hint.lastServiceDate ?: hint.serviceDate) } + hint.serviceDate).map { Day(null, stayId, it) }.toSet()
    }

    private val documents: Map<Day, List<ClinicalDocument>>

    init {
        val days = hints.flatMap(::daysOf).toSet()
        val dates = days.map { it.date }
        val isKept = ClinicalDocumentTable.status neq ClinicalDocumentStatus.削除済
        val visits = days.mapNotNull { it.sessionId }.chunked(CHUNK).flatMap { ids -> ClinicalDocumentTable.list { (ClinicalDocumentTable.sessionId inList ids) and isKept } }.groupBy { it.sessionId!! }
        val stays = days.mapNotNull { it.stayId }.distinct().chunked(CHUNK).flatMap { ids ->
            ClinicalDocumentTable.list {
                (ClinicalDocumentTable.hospitalizationId inList ids) and isKept and (ClinicalDocumentTable.performedAt greaterEq dates.min().atJst()) and (ClinicalDocumentTable.performedAt less dates.max().plusDays(1).atJst())
            }
        }.groupBy { it.hospitalizationId!! to it.performedAt.toJstDate() }
        documents = days.associateWith { if (it.sessionId != null) visits[it.sessionId].orEmpty() else stays[it.stayId!! to it.date].orEmpty() }
    }

    private val types by lazy { ClinicalDocumentTypeTable.listByIds(documents.values.flatten().mapNotNull { it.clinicalDocumentTypeId }.toSet()).mapValues { it.value.name } }

    fun documentsOn(day: Day): List<ClinicalDocument> = documents.getValue(day)

    /** 足りなかった日のすべてに、[words] のどれかがあるか */
    fun hasAll(hint: CalculationHint, kind: RecordRequirementRecordKind, words: List<String>): Boolean = daysOf(hint).all { RecordTexts(documentsOn(it), types).hasAny(kind, words) }

    private companion object {
        const val CHUNK = 5000
    }
}

/** 記録の文から、患者の名前、読み、番号を隠す */
class NameMask(patient: Patient) {
    private val pattern: Regex

    init {
        val names = listOfNotNull(patient.name, patient.formerName, patient.kana).flatMap { listOf(normalize(it), SearchableText.unify(it)) }.map { it.split(SPACES).filter(String::isNotEmpty) }.filter { it.isNotEmpty() }
        val whole = names.map { it.joinToString("\\s*", transform = Regex::escape) }
        val (short, long) = names.flatten().distinct().partition { it.length < 2 }
        // 1 文字の姓は、敬称が続くときだけ隠す
        val titled = short.map { "${Regex.escape(it)}(?=\\s*(?:さん|様|さま|氏|殿|君|くん|ちゃん))" }
        val number = listOf(normalize(patient.patientNumber)).filter { it.length > 2 }
        pattern = Regex((whole.filter { it.length > 1 } + (long + number).map(Regex::escape)).distinct().sortedByDescending { it.length }.plus(titled).joinToString("|"))
    }

    fun hide(text: String): String = normalize(text).replace(pattern, HIDDEN).replace(REPEATED, HIDDEN)

    private companion object {
        const val HIDDEN = "（患者）"
        val SPACES = Regex("\\s+")
        val REPEATED = Regex("（患者）(?:\\s*（患者）)+")

        fun normalize(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFKC)
    }
}

/** 記録から、語句の前後の文を抜き出す */
object RecordExcerpt {
    private const val AROUND = 40
    private const val MAX_LENGTH = 100
    private val IMAGE = Regex("!\\[[^]]*]\\(patient-file:[0-9]+\\)|patient-file:[0-9]+")
    private val SENTENCE_END = Regex("(?<=[。！？!?])|\\n+")

    /** 語句がそのままあれば、その前後。なければ、語句と同じ漢字の並びが最も多い文。それもなければ、書き出し */
    fun of(texts: List<String>, words: List<String>): String? {
        val bodies = texts.map { it.replace(IMAGE, "").trim() }.filter { it.isNotEmpty() }
        for (body in bodies) {
            val target = SearchableText(body)
            val found = words.firstNotNullOfOrNull { target.positionsOf(it).firstOrNull() } ?: continue
            return cut(body, found.first - AROUND, found.last + 1 + AROUND)
        }
        val sentences = bodies.flatMap { it.split(SENTENCE_END) }.map { it.trim() }.filter { it.isNotEmpty() }
        val pairs = words.flatMap { it.windowed(2) }.filter { pair -> pair.all { Character.isIdeographic(it.code) } }.toSet()
        val closest = sentences.maxByOrNull { sentence -> pairs.count { it in sentence } } ?: return null
        return cut(closest, 0, MAX_LENGTH)
    }

    private fun cut(text: String, from: Int, to: Int): String {
        val (start, end) = maxOf(from, 0) to minOf(to, text.length)
        return (if (start > 0) "…" else "") + text.substring(start, end).replace(Regex("\\s+"), " ").trim() + if (end < text.length) "…" else ""
    }
}

/** 手がかりの調整（UC-095 手順 5～7） */
object HintSettingRecords {
    private const val TRIAL_MONTHS = 3L
    private const val MAX_KEYWORDS = 1000
    private const val MAX_REASON = 500

    /** 項目と種類ごとの、いちばん新しい調整。翌日から使うものも含む */
    fun latest(): List<HintSetting> = HintSettingTable.list { HintSettingTable.validTo.isNull() }

    /** 国のルールのままに戻したものは、もう調整ではない（A1、A2） */
    private fun isDefault(setting: HintSetting) = setting.isEnabled && setting.extraKeywords == null && setting.responsibleRole == null

    /** 止めたものを先に、項目のコードの順に並べる */
    fun view(): List<HintSettingView> {
        val settings = latest().filterNot(::isDefault).sortedWith(compareBy({ it.isEnabled }, { it.procedureCode }, { it.kind }))
        val names = ItemNames.of(settings.map { it.procedureCode })
        val staff = StaffTable.listByIds(settings.map { it.changedBy }.toSet())
        val catalog = MasterCatalog()
        val usable = catalog.proceduresOn(settings.map { it.procedureCode }, listOfNotNull(AppClock.today(), catalog.latestEffectiveFrom).max())
        return settings.map { HintSettingView(it, names[it.procedureCode] ?: it.procedureCode, staff.getValue(it.changedBy).name, it.procedureCode !in usable) }
    }

    private fun checked(input: HintSettingInput): HintSetting {
        val words = SearchableText.wordsIn(input.extraKeywords.orEmpty())
        val reason = input.reason.trim()
        validate {
            check(MedicalProcedureMasterTable.exists { MedicalProcedureMasterTable.code eq input.procedureCode }) { "マスターにない項目です" }
            check(reason.length in 1..MAX_REASON) { "変える理由を $MAX_REASON 文字までで入力してください" }
            check(words.joinToString("\n").length <= MAX_KEYWORDS) { "足す語句は、合わせて $MAX_KEYWORDS 文字までにしてください" }
            if (words.isNotEmpty()) check(hasRequirement(input), "BR-430") { "この手がかりには、国のルールに登録した語句がないので、語句を足せません" }
        }
        val from = AppClock.today().plusDays(1)
        return HintSetting(0, institutionId(), input.procedureCode, input.kind, input.isEnabled, words.joinToString("\n").ifEmpty { null }, input.responsibleRole, reason, actor().staffId, from)
    }

    /** 足した語句は、登録した語句と一緒に使う。登録がなければ、使うところがない */
    private fun hasRequirement(input: HintSettingInput): Boolean {
        val role = when (input.kind) {
            CalculationHintKind.記録の不足 -> RecordRequirementRole.必要な記載
            CalculationHintKind.算定漏れのおそれ -> RecordRequirementRole.行ったことを示す語句
            CalculationHintKind.請求できないおそれ -> return false
        }
        return !RecordRequirementTable.innerJoin(CalculationRuleTable, { calculationRuleId }, { id }).innerJoin(MedicalProcedureMasterTable, { CalculationRuleTable.medicalProcedureMasterId }, { id })
            .select(RecordRequirementTable.id).where { (MedicalProcedureMasterTable.code eq input.procedureCode) and (RecordRequirementTable.role eq role) }.limit(1).empty()
    }

    /** 手順 7：翌日から使う。前の 1 件は今日で終える。まだ使い始めていないものは、書き直す */
    fun save(input: HintSettingInput): HintSetting {
        val new = checked(input)
        serialize("hint-setting:${new.procedureCode}:${new.kind}")
        val old = latest().firstOrNull { it.procedureCode == new.procedureCode && it.kind == new.kind }
        if ((old == null || isDefault(old)) && isDefault(new)) reject("調整がありません。止める、語句を足す、職種を変える、のどれかを選んでください")
        if (old != null && old.validFrom >= new.validFrom) return HintSettingTable.save(new.copy(id = old.id))
        if (old != null) HintSettingTable.overwrite(old.copy(validTo = AppClock.today()))
        return HintSettingTable.add(new)
    }

    /** 手順 6：足した語句が、足りなかった記録にあれば、手がかりは出なかったことになる。何も保存しない */
    fun tryOut(input: HintSettingInput): HintSettingTrial {
        val setting = checked(input)
        val today = AppClock.today()
        val hints = CalculationHintTable.list {
            (CalculationHintTable.procedureCode eq setting.procedureCode) and (CalculationHintTable.kind eq setting.kind) and (CalculationHintTable.serviceDate greaterEq today.minusMonths(TRIAL_MONTHS)) and
                (CalculationHintTable.serviceDate lessEq today)
        }
        // 自院の手がかりは、調整では変わらない。止めるのは UC-094
        val (national, own) = hints.partition { it.institutionHintRuleId == null }
        if (!setting.isEnabled) return HintSettingTrial(hints.size, own.size)
        val words = SearchableText.wordsIn(setting.extraKeywords.orEmpty())
        // 算定漏れのおそれは、語句を足すと増える。いままでに示した分は減らない
        if (words.isEmpty() || setting.kind != CalculationHintKind.記録の不足 || national.isEmpty()) return HintSettingTrial(hints.size, hints.size)
        val requirements = RecordRequirementTable.listByIds(national.mapNotNull { it.recordRequirementId }.toSet())
        val records = HintRecords(national)
        val gone = national.count { hint -> requirements[hint.recordRequirementId]?.let { records.hasAll(hint, it.recordKind, words) } == true }
        return HintSettingTrial(hints.size, hints.size - gone)
    }
}

class HintSettingQuery : Query {
    @GraphQLDescription("UC-095 手順 2：期間に示した手がかりの効き目。見直しの印のあるものを先に、示した件数の多い順。departmentId は、外来では担当医の、入院ではその日の診療科")
    fun calculationHintStatistics(from: LocalDate, to: LocalDate, departmentId: Long? = null, isInpatient: Boolean? = null): List<HintStatistic> = HintStatistics.of(from, to, departmentId, isInpatient)

    @GraphQLDescription("UC-095 手順 4：「書いてある」と答えた記録の、語句の前後の文。新しい順に 50 件まで。同じ語句がなければ、いちばん近い文を示す")
    fun hintExcerpts(procedureCode: String, kind: CalculationHintKind, from: LocalDate, to: LocalDate): List<HintExcerpt> = HintStatistics.excerpts(procedureCode, kind, from, to)

    @GraphQLDescription("UC-095 手順 6：この 3 か月に示した手がかりに当てはめ直す。保存はしない。「算定漏れのおそれ」で語句を足したときに増える分は、数えない")
    fun tryHintSetting(input: HintSettingInput): HintSettingTrial = HintSettingRecords.tryOut(input)

    @GraphQLDescription("UC-095 A1・A2：いまの調整。止めたものを先に示す。国のルールのままに戻したものは出さない")
    fun hintSettings(): List<HintSettingView> = HintSettingRecords.view()
}

class HintSettingMutation : Mutation {
    @GraphQLDescription("UC-095 手順 7：調整を保存し、翌日から使う。示すことにして、語句と職種を空にすると、国のルールのままに戻る")
    fun saveHintSetting(input: HintSettingInput): HintSetting {
        requirePermission(MASTER_EDIT)
        return HintSettingRecords.save(input)
    }
}
