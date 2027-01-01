package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.FileStorage
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.get
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.isValidOn
import com.sunlightjetrans.kurasecon.medi.common.parseYearMonth
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.MASTER_EDIT
import com.sunlightjetrans.kurasecon.medi.karte.Ward
import com.sunlightjetrans.kurasecon.medi.karte.WardCensus
import com.sunlightjetrans.kurasecon.medi.karte.WardTable
import java.text.Normalizer
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList

@GraphQLDescription("すでに受理されている届出")
data class AcceptedStandardInput(
    val name: String,
    val notation: String? = null,
    val wardId: Long? = null,
    @GraphQLDescription("看護配置の区分。7 対 1 なら 7") val nursingRatio: Int? = null,
    @GraphQLDescription("看護必要度の評価票の種類") val nursingNeedType: FacilityStandardNursingNeedType? = null,
    @GraphQLDescription("BR-143：この届出で算定できる、同じグループのほかの区分の略称") val coveredNotations: List<String> = emptyList(),
    val acceptanceNumber: String,
    val acceptedOn: LocalDate,
    val validFrom: LocalDate,
    val validTo: LocalDate? = null,
    val transitionalUntil: LocalDate? = null,
)

@GraphQLDescription("これから届け出る施設基準")
data class FacilityFilingInput(
    val name: String,
    val notation: String,
    val wardId: Long? = null,
    @GraphQLDescription("看護配置の区分。7 対 1 なら 7") val nursingRatio: Int? = null,
    @GraphQLDescription("看護必要度の評価票の種類") val nursingNeedType: FacilityStandardNursingNeedType? = null,
    @GraphQLDescription("BR-143：この届出で算定できる、同じグループのほかの区分の略称") val coveredNotations: List<String> = emptyList(),
)

@GraphQLDescription("届け出る条件と、いまの実績")
data class FilingCriterion(
    val criterion: FacilityCriterion,
    @GraphQLDescription("実績の期間（BR-144）") val from: LocalDate,
    val to: LocalDate,
    @GraphQLDescription("必要な実績の月数") val months: Int,
    val result: FacilityCriterionResult?,
    @GraphQLDescription("足りない理由。満たしていれば空") val shortage: String?,
)

@GraphQLDescription("届出の準備の状態")
data class FacilityFiling(
    val standard: FacilityStandard,
    @GraphQLDescription("使う様式") val formNumbers: List<String>,
    val criteria: List<FilingCriterion>,
    @GraphQLDescription("提出できるか") val canSubmit: Boolean,
)

object FacilityStandards {
    private fun Problems.checkDetails(name: String, nursingRatio: Int?, coveredNotations: List<String>) {
        check(name.isNotBlank()) { "施設基準の名称を入力してください" }
        check(nursingRatio == null || nursingRatio in 1..30) { "看護配置の区分は 1～30 で入力してください" }
        check(coveredNotations.none { it.isBlank() || '\n' in it }) { "ほかの区分の略称を正しく入力してください" }
    }

    fun addAccepted(input: AcceptedStandardInput): FacilityStandard {
        validate {
            checkDetails(input.name, input.nursingRatio, input.coveredNotations)
            check(input.acceptanceNumber.isNotBlank()) { "受理番号を入力してください" }
            check(Period(input.validFrom, input.validTo).isOrdered) { "終了日が開始日より前です" }
        }
        input.wardId?.let(WardTable::get)
        val added = FacilityStandardTable.add(
            FacilityStandard(
                0, institutionId(), input.wardId, input.name.trim(), input.notation?.ifBlank { null }, input.nursingRatio, input.nursingNeedType, joined(input.coveredNotations),
                acceptanceNumber = input.acceptanceNumber.trim(), acceptedOn = input.acceptedOn, status = FacilityStandardStatus.受理, transitionalUntil = input.transitionalUntil,
                validFrom = input.validFrom, validTo = input.validTo,
            ),
        )
        FacilityTasks.prepare(AppClock.today())
        return added
    }

    private fun joined(notations: List<String>) = notations.map { it.trim() }.distinct().joinToString("\n").ifEmpty { null }

    /** その日に算定できる届出。算定を止めている月のものは含まない。辞退したものも、辞退するまでの日には含む */
    fun acceptedOn(date: LocalDate): List<FacilityStandard> = FacilityStandardTable.list {
        (FacilityStandardTable.status inList listOf(FacilityStandardStatus.受理, FacilityStandardStatus.辞退)) and isValidOn(FacilityStandardTable.validFrom, FacilityStandardTable.validTo, date)
    }.filterNot { it.acceptanceNumber == null || it.isSuspendedOn(date) }.sortedByDescending { it.validFrom }

    /** その日に算定できる、病棟の届出 */
    fun acceptedOn(wardIds: List<Long>, date: LocalDate): List<FacilityStandard> = acceptedOn(date).filter { it.wardId in wardIds }

    private fun FacilityStandard.isSuspendedOn(date: LocalDate): Boolean {
        val month = YearMonth.from(date).toString()
        return suspendedFrom != null && suspendedFrom <= month && (suspendedTo == null || month <= suspendedTo)
    }

    /** その日に算定できる略称。病院全体の届出と、その病棟の届出。BR-143 により、同じグループのほかの区分を含む */
    fun notationsOn(date: LocalDate, wardId: Long?): Set<String> = notationsOf(claimableOn(date, wardId))

    fun notationsOf(standards: List<FacilityStandard>): Set<String> = standards.flatMap { listOfNotNull(it.notation) + it.coveredNotations?.lines().orEmpty() }.toSet()

    /** その日に算定できる届出。病院全体のものと、その病棟のもの */
    fun claimableOn(date: LocalDate, wardId: Long?): List<FacilityStandard> {
        val wards = wardId?.let { id -> WardCensus.sameWards(WardTable.get(id)).map { it.id } }.orEmpty()
        return acceptedOn(date).filter { it.wardId == null || it.wardId in wards }
    }

    /**
     * 届出の名前が表す区分。「療養病棟入院基本料（療養病棟入院料２）」なら、全体、かっこの前、かっこの中の三つ。かっこの中は「、」で並べられる。
     * 全角と半角の違いは、そろえて比べる（BR-520）
     */
    fun divisionsOf(standards: List<FacilityStandard>): Set<String> = standards.flatMap { standard ->
        val name = Normalizer.normalize(standard.name, Normalizer.Form.NFKC).filterNot { it.isWhitespace() }
        val inside = name.substringAfter('(', "").removeSuffix(")")
        listOf(name, name.substringBefore('(')) + partsOf(inside)
    }.filter { it.isNotEmpty() }.toSet()

    /** かっこの外の「、」で分ける */
    private fun partsOf(text: String): List<String> {
        var depth = 0
        return text.fold(mutableListOf(StringBuilder())) { parts, c ->
            if (c == '(') depth++ else if (c == ')') depth--
            if (c == '、' && depth == 0) parts += StringBuilder() else parts.last().append(c)
            parts
        }.map { it.toString() }
    }

    fun nursingRatioOn(wardIds: List<Long>, date: LocalDate): Int? = acceptedOn(wardIds, date).firstNotNullOfOrNull { it.nursingRatio }

    fun nursingNeedTypeOn(wardIds: List<Long>, date: LocalDate): FacilityStandardNursingNeedType? = acceptedOn(wardIds, date).firstNotNullOfOrNull { it.nursingNeedType }

    /** BR-138：切り替えた日から、新しい 1 件にする */
    fun changeNursingNeedType(ward: Ward, type: FacilityStandardNursingNeedType, from: LocalDate): FacilityStandard {
        if (from.dayOfMonth != 1 || (from.monthValue != 4 && from.monthValue != 10)) reject("Ⅰ と Ⅱ の切り替えは、4 月 1 日か 10 月 1 日からにしてください", "BR-138")
        val found = acceptedOn(WardCensus.sameWards(ward).map { it.id }, from).firstOrNull { it.nursingNeedType != null || it.nursingRatio != null } ?: reject("${ward.name}の届出が、施設基準の台帳にありません")
        val old = FacilityStandardTable.lock(found.id)
        if (old.nursingNeedType == type) reject("すでに $type で評価しています")
        if (old.validFrom >= from) return FacilityStandardTable.save(old.copy(nursingNeedType = type))
        FacilityStandardTable.overwrite(old.copy(validTo = from.minusDays(1)))
        return FacilityStandardTable.add(old.copy(id = 0, nursingNeedType = type, validFrom = from))
    }

    /** 手順 1。開始日は、受理されるまでは見込みの日 */
    fun prepare(input: FacilityFilingInput): FacilityStandard {
        validate {
            checkDetails(input.name, input.nursingRatio, input.coveredNotations)
            check(input.notation.isNotBlank()) { "略称を入力してください" }
        }
        input.wardId?.let(WardTable::get)
        val notation = input.notation.trim()
        val today = AppClock.today()
        val isFiled = FacilityStandardTable.list { FacilityStandardTable.notation eq notation }
            .any { it.wardId == input.wardId && it.status != FacilityStandardStatus.辞退 && (it.validTo == null || it.validTo >= today) }
        if (isFiled) reject("「$notation」は、すでに届け出ているか、準備中です")
        return FacilityStandardTable.add(
            FacilityStandard(
                0, institutionId(), input.wardId, input.name.trim(), notation, input.nursingRatio, input.nursingNeedType, joined(input.coveredNotations),
                status = FacilityStandardStatus.準備中, validFrom = OpenDays.startOf(today),
            ),
        )
    }

    /** 手順 2。実績は、前の月までのものを使う */
    fun filing(standard: FacilityStandard): FacilityFiling {
        val month = YearMonth.from(AppClock.today()).minusMonths(1)
        val criteria = FacilityCriteria.criteriaOn(listOfNotNull(standard.notation), AppClock.today()).sortedBy { it.id }
        val results = FacilityCriteria.recent(criteria.map { it.id }, month).filter { it.wardId == standard.wardId && it.yearMonth == month.toString() }.associateBy { it.facilityCriterionId }
        val opened = standard.wardId?.let { id -> WardCensus.sameWards(WardTable.get(id)) }?.let { wards -> if (wards.any { it.validFrom == null }) null else wards.minOf { it.validFrom!! } }
        val rows = criteria.map { criterion ->
            val (from, to) = FacilityCriteria.periodOf(criterion.periodType, month)
            val result = results[criterion.id]
            val shortage = when {
                opened != null && opened > from -> "実績が足りません。$from からの実績が必要ですが、病棟を開いたのは $opened です"
                result == null -> "$month の実績がありません。計算するか、入力してください"
                result.judgement == FacilityCriterionResultJudgement.適合 -> null
                else -> {
                    val gap = if (criterion.comparison == FacilityCriterionComparison.以上) "足りません" else "超えています"
                    "${criterion.name}は ${plain(result.value)} です。基準（${plain(criterion.threshold)} ${criterion.comparison}）まで ${plain((result.value - criterion.threshold).abs())} $gap"
                }
            }
            FilingCriterion(criterion, from, to, YearMonth.from(from).until(YearMonth.from(to), ChronoUnit.MONTHS).toInt() + 1, result, shortage)
        }
        return FacilityFiling(standard, criteria.mapNotNull { it.formNumber }.distinct(), rows, standard.status == FacilityStandardStatus.準備中 && rows.all { it.shortage == null })
    }

    private fun plain(value: BigDecimal) = value.stripTrailingZeros().toPlainString()

    private fun lock(id: Long, status: FacilityStandardStatus, action: String): FacilityStandard =
        FacilityStandardTable.lock(id).also { if (it.status != status) reject("${status}ではないので、${action}できません") }

    /** 手順 4 と A2 */
    fun submit(id: Long, submittedOn: LocalDate): FacilityStandard {
        val standard = lock(id, FacilityStandardStatus.準備中, "提出")
        if (submittedOn > AppClock.today()) reject("提出日が、まだ来ていない日です")
        val shortages = filing(standard).criteria.mapNotNull { it.shortage }
        // 変更の届出は、低い区分に下げるためのものなので、出し直すときも止めない
        if (standard.previousStandardId == null) validate { shortages.forEach { add(it, "BR-144") } }
        return FacilityStandardTable.save(standard.copy(status = FacilityStandardStatus.審査中, submittedOn = submittedOn, returnedReason = null))
    }

    /** 手順 5、6。変更の届出は、届け出た月から決まった日のままにする */
    fun accept(id: Long, acceptanceNumber: String, acceptedOn: LocalDate, transitionalUntil: LocalDate?): FacilityStandard {
        val standard = lock(id, FacilityStandardStatus.審査中, "受理番号を登録")
        val start = if (standard.previousStandardId == null) OpenDays.startOf(acceptedOn) else standard.validFrom
        validate {
            check(acceptanceNumber.isNotBlank()) { "受理番号を入力してください" }
            check(acceptedOn <= AppClock.today()) { "受理日が、まだ来ていない日です" }
            check(standard.submittedOn == null || acceptedOn >= standard.submittedOn) { "受理日が、提出日より前です" }
            check(transitionalUntil == null || transitionalUntil >= start) { "経過措置の期限が、算定開始日より前です" }
        }
        val saved = FacilityStandardTable.save(
            standard.copy(status = FacilityStandardStatus.受理, acceptanceNumber = acceptanceNumber.trim(), acceptedOn = acceptedOn, validFrom = start, transitionalUntil = transitionalUntil),
        )
        FacilityTasks.prepare(AppClock.today())
        return saved
    }

    /** A3 */
    fun returned(id: Long, reason: String): FacilityStandard {
        val standard = lock(id, FacilityStandardStatus.審査中, "補正または不受理に")
        if (reason.isBlank()) reject("理由を入力してください")
        return FacilityStandardTable.save(standard.copy(status = FacilityStandardStatus.準備中, submittedOn = null, returnedReason = reason.trim()))
    }

    /** A1 */
    fun withdraw(id: Long, lastDay: LocalDate): FacilityStandard {
        val standard = FacilityStandardTable.lock(id)
        if (standard.status == FacilityStandardStatus.辞退) reject("すでに辞退しています")
        if (lastDay < standard.validFrom.minusDays(1) || (standard.validTo != null && lastDay > standard.validTo)) reject("最後に算定する日が、算定している期間の外です")
        return FacilityStandardTable.save(standard.copy(status = FacilityStandardStatus.辞退, validTo = maxOf(lastDay, standard.validFrom.minusDays(1))))
    }

    fun suspend(id: Long, from: String?, to: String?): FacilityStandard {
        val standard = FacilityStandardTable.lock(id)
        val first = from?.let(::parseYearMonth)
        val last = to?.let(::parseYearMonth)
        if (last != null && (first == null || last < first)) reject("算定を止める最後の月が、最初の月より前です")
        return FacilityStandardTable.save(standard.copy(suspendedFrom = first?.toString(), suspendedTo = last?.toString()))
    }

    /** 手順 3：様式に書き写す内容を CSV にする */
    fun export(filing: FacilityFiling): String {
        val standard = filing.standard
        val head = listOf(
            listOf("届け出る施設基準", standard.name), listOf("略称", standard.notation.orEmpty()), listOf("病棟", standard.wardId?.let { WardTable.get(it).name } ?: "病院全体"),
            listOf("様式", filing.formNumbers.joinToString("、")), listOf("条件", "実績の始まり", "実績の終わり", "分子", "分母", "結果", "基準値", "比較"),
        )
        val rows = filing.criteria.map { row ->
            listOf(row.criterion.name, "${row.from}", "${row.to}") + listOf(row.result?.numerator, row.result?.denominator, row.result?.value, row.criterion.threshold).map { it?.let(::plain).orEmpty() } + row.criterion.comparison.name
        }
        return (head + rows).joinToString("\r\n", postfix = "\r\n") { row -> row.joinToString(",") { "\"${it.replace("\"", "\"\"")}\"" } }
    }
}

class FacilityStandardQuery : Query {
    @GraphQLDescription("UC-056：施設基準の届出の台帳")
    fun facilityStandards(): List<FacilityStandard> = FacilityStandardTable.listAll()

    @GraphQLDescription("UC-056 手順 2：使う様式、実績の期間、計算の結果、足りない条件")
    fun facilityFiling(id: Long): FacilityFiling = FacilityStandards.filing(FacilityStandardTable.get(id))

    @GraphQLDescription("UC-056 手順 3：様式に書き写す内容を、CSV の文字列で出力する")
    fun exportFacilityFiling(id: Long): String = FacilityStandards.export(facilityFiling(id))

    @GraphQLDescription("UC-056 手順 6：その日に算定できる施設基準の略称。病棟を省けば、病院全体の届出だけ")
    fun claimableNotations(date: LocalDate, wardId: Long? = null): List<String> = FacilityStandards.notationsOn(date, wardId).sorted()
}

class FacilityStandardMutation(private val storage: FileStorage) : Mutation {
    private fun <T> editing(action: () -> T): T {
        requirePermission(MASTER_EDIT)
        return action()
    }

    @GraphQLDescription("UC-056：導入する前から受理されている届出を、台帳に入れる")
    fun registerAcceptedStandard(input: AcceptedStandardInput): FacilityStandard = editing { FacilityStandards.addAccepted(input) }

    @GraphQLDescription("UC-056 手順 1：届け出る施設基準を選び、いまの実績を計算する")
    fun prepareFacilityFiling(input: FacilityFilingInput): FacilityFiling = editing { calculated(FacilityStandards.prepare(input)) }

    @GraphQLDescription("UC-056 手順 2：届け出る施設基準の実績を計算し直す")
    fun recalculateFacilityFiling(id: Long): FacilityFiling = editing { calculated(FacilityStandardTable.get(id)) }

    private fun calculated(standard: FacilityStandard): FacilityFiling {
        FacilityCriteria.calculateFor(standard, YearMonth.from(AppClock.today()).minusMonths(1))
        return FacilityStandards.filing(standard)
    }

    @GraphQLDescription("UC-056 BR-145：POST /files で送った届出書と添付資料の写しを、届出に付ける")
    fun saveFacilityFilingCopy(id: Long, storageKey: String): FacilityStandard = editing {
        FacilityStandardTable.save(FacilityStandardTable.lock(id).copy(copyStorageKey = storage.get(storageKey).key))
    }

    @GraphQLDescription("UC-056 手順 4：提出した。日付を省けば今日")
    fun submitFacilityFiling(id: Long, submittedOn: LocalDate? = null): FacilityStandard = editing { FacilityStandards.submit(id, submittedOn ?: AppClock.today()) }

    @GraphQLDescription("UC-056 手順 5：受理番号と受理日を登録し、算定開始日を決める（BR-142）")
    fun acceptFacilityFiling(id: Long, acceptanceNumber: String, acceptedOn: LocalDate, transitionalUntil: LocalDate? = null): FacilityStandard =
        editing { FacilityStandards.accept(id, acceptanceNumber, acceptedOn, transitionalUntil) }

    @GraphQLDescription("UC-056 A3：補正、または不受理になった")
    fun returnFacilityFiling(id: Long, reason: String): FacilityStandard = editing { FacilityStandards.returned(id, reason) }

    @GraphQLDescription("UC-056 A1：辞退届を提出した。lastDay は、最後に算定する日")
    fun withdrawFacilityStandard(id: Long, lastDay: LocalDate): FacilityStandard = editing { FacilityStandards.withdraw(id, lastDay) }

    @GraphQLDescription("UC-056：データの提出遅れなどで算定を止める月を登録する。from を省けば、止めるのをやめる")
    fun suspendFacilityStandard(id: Long, from: String? = null, to: String? = null): FacilityStandard = editing { FacilityStandards.suspend(id, from, to) }
}
