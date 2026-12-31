package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.ErrorCode
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import com.sunlightjetrans.kurasecon.medi.karte.StaffRole
import com.sunlightjetrans.kurasecon.medi.karte.StaffTable
import com.sunlightjetrans.kurasecon.medi.karte.employment
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import com.sunlightjetrans.kurasecon.medi.order.MedicineMasterTable
import java.time.LocalDate
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greater
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.innerJoin
import org.jetbrains.exposed.v1.core.isNotNull
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.max
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll

@GraphQLDescription("自院の手がかりの内容。減点と返戻の理由は、どちらか一つ。診療行為と医薬品も、どちらか一つ")
data class InstitutionHintRuleInput(
    val reviewAdjustmentId: Long? = null, val returnReasonId: Long? = null, val procedureCode: String? = null, val medicineCode: String? = null,
    @GraphQLDescription("知らせる条件。算定ルールと同じ「名前=値」を 1 行に一つ書き、すべてを満たすときに知らせる（例：病名!=架空の貧血）") val requirement: String,
    @GraphQLDescription("起きたことと理由だけを書く。患者の名前や番号は書かない（BR-426）") val message: String,
    val responsibleRole: ResponsibleRole,
)

@GraphQLDescription("自院の手がかりの 1 件を、画面に示す形にしたもの")
data class InstitutionHintRuleView(val rule: InstitutionHintRule, val itemName: String?, val checkedByName: String?, val registeredByName: String, @GraphQLDescription("元になった減点または返戻") val origin: String)

@GraphQLDescription("減点または返戻から作った下書き（UC-094 手順 2）。保存はしていない。requirement は職員が書く")
data class InstitutionHintRuleDraft(
    val procedureCode: String?, val medicineCode: String?, val itemName: String?, val origin: String, val requirement: String, val message: String, val responsibleRole: ResponsibleRole,
    @GraphQLDescription("この 1 年に、同じ項目と理由で減点または返戻された件数") val pastCount: Int,
    @GraphQLDescription("この 1 年に減点された点数。返戻では 0") val pastPoints: Int,
    @GraphQLDescription("A1：同じ項目の算定ルール") val nationalRules: List<CalculationRule>,
)

@GraphQLDescription("この 3 か月の会計に当てはめた結果（UC-094 手順 4）。外来は受診ごと、入院は 1 か月のカレンダーごとに 1 件とし、新しい順に 200 件までを調べる")
data class InstitutionHintRuleTrial(
    @GraphQLDescription("手がかりが出る件数") val matched: Int,
    @GraphQLDescription("その項目を算定した会計のうち、調べた件数") val total: Int,
    @GraphQLDescription("半分以上に出る（A2）") val isTooMany: Boolean,
    @GraphQLDescription("元の減点または返戻の会計にも当てはまるか（A3）") val includesOriginal: Boolean,
    val examples: List<HintExample>,
)

@GraphQLDescription("手がかりが出る会計の例")
data class HintExample(val patient: Patient, val serviceDate: LocalDate, val sessionId: Long?, val hospitalizationId: Long?)

/** 減点と返戻から作る、自院だけの手がかり（UC-094） */
object InstitutionHintRules {
    private const val TRIAL_MONTHS = 3L
    private const val MAX_TRIALS = 200
    private const val MAX_EXAMPLES = 5
    private const val MAX_REQUIREMENT = 1000
    private const val MAX_MESSAGE = 300
    private const val MAX_REASON = 500
    private const val COUNT = "当月の回数"

    /** [date] に知らせるもののうち、[codes] の項目のもの。止めた日までは知らせる（A4） */
    fun effectiveOn(date: LocalDate, codes: Set<String>): List<InstitutionHintRule> = if (codes.isEmpty()) emptyList() else InstitutionHintRuleTable.list {
        (InstitutionHintRuleTable.validFrom lessEq date) and (InstitutionHintRuleTable.stoppedOn.isNull() or (InstitutionHintRuleTable.stoppedOn greaterEq date)) and
            ((InstitutionHintRuleTable.procedureCode inList codes) or (InstitutionHintRuleTable.medicineCode inList codes))
    }

    /** 元になった減点か返戻。[label] は職員に、[source] は診察と病棟の画面に示す */
    private class Origin(val label: String, val source: String, val month: String, val scope: ReceiptScope, val receiptId: Long?, val names: List<String>, val adjustment: ReviewAdjustment? = null, val reason: ReturnReason? = null)

    private fun originsOf(adjustmentIds: Collection<Long>, reasonIds: Collection<Long>): Pair<Map<Long, Origin>, Map<Long, Origin>> {
        val adjustments = ReviewAdjustmentTable.listByIds(adjustmentIds.toSet())
        val notices = ReviewNoticeTable.listByIds(adjustments.values.map { it.reviewNoticeId }.toSet())
        val reasons = ReturnReasonTable.listByIds(reasonIds.toSet())
        val files = ReturnFileTable.listByIds(reasons.values.map { it.returnFileId }.toSet())
        return adjustments.mapValues { (_, it) ->
            val month = notices.getValue(it.reviewNoticeId).claimMonth
            val why = listOfNotNull(it.reasonCode, it.reason).joinToString(" ").ifEmpty { "理由の記載なし" }
            Origin("$month 請求分の減点：$why（${it.pointDifference} 点）", "自院の手がかり：$month 請求分の減点", it.treatmentMonth, ReceiptScope.valueOf(it.scope.name), it.receiptId, listOfNotNull(it.patientName, it.patientNumber), adjustment = it)
        } to reasons.mapValues { (_, it) ->
            val month = files.getValue(it.returnFileId).processedMonth
            Origin("$month の返戻：${listOfNotNull(it.code, it.reason).joinToString(" ")}", "自院の手がかり：$month の返戻", it.treatmentMonth, ReceiptScope.valueOf(it.scope.name), it.receiptId, listOf(it.patientName), reason = it)
        }
    }

    private fun originOf(adjustmentId: Long?, reasonId: Long?): Origin {
        if ((adjustmentId == null) == (reasonId == null)) reject("減点か返戻の理由の、どちらか一つを選んでください")
        adjustmentId?.let(ReviewAdjustmentTable::get)
        reasonId?.let(ReturnReasonTable::get)
        val (adjustments, reasons) = originsOf(listOfNotNull(adjustmentId), listOfNotNull(reasonId))
        return adjustments[adjustmentId] ?: reasons.getValue(reasonId!!)
    }

    /** 診察と病棟の画面に示す根拠。理由の文には患者のことが書かれていることがあるので、入れない */
    fun sourcesOf(rules: List<InstitutionHintRule>): Map<Long, String> {
        val (adjustments, reasons) = originsOf(rules.mapNotNull { it.reviewAdjustmentId }, rules.mapNotNull { it.returnReasonId })
        return rules.associate { it.id to (adjustments[it.reviewAdjustmentId] ?: reasons.getValue(it.returnReasonId!!)).source }
    }

    /** 医薬品の名前。いちばん新しい版のもの */
    fun medicineNames(codes: Collection<String>): Map<String, String> = if (codes.isEmpty()) emptyMap() else MedicineMasterTable.list { MedicineMasterTable.code inList codes.toSet() }.associate { it.code to it.name }

    fun view(rules: List<InstitutionHintRule>): List<InstitutionHintRuleView> {
        val (adjustments, reasons) = originsOf(rules.mapNotNull { it.reviewAdjustmentId }, rules.mapNotNull { it.returnReasonId })
        val procedures = ItemNames.of(rules.mapNotNull { it.procedureCode })
        val medicines = medicineNames(rules.mapNotNull { it.medicineCode })
        val staff = StaffTable.listByIds(rules.flatMap { listOfNotNull(it.checkedBy, it.registeredBy) }.toSet())
        return rules.map {
            InstitutionHintRuleView(
                it, it.procedureCode?.let(procedures::get) ?: it.medicineCode?.let(medicines::get), it.checkedBy?.let { id -> staff.getValue(id).name }, staff.getValue(it.registeredBy).name,
                (adjustments[it.reviewAdjustmentId] ?: reasons.getValue(it.returnReasonId!!)).label,
            )
        }
    }

    /** 知らせているもの、下書き、止めたものの順。同じ状態では、新しい順 */
    fun all(): List<InstitutionHintRuleView> = view(InstitutionHintRuleTable.listAll().sortedWith(compareBy<InstitutionHintRule> { ORDER.indexOf(it.status) }.thenByDescending { it.id }))

    private val ORDER = listOf(InstitutionHintRuleStatus.有効, InstitutionHintRuleStatus.下書き, InstitutionHintRuleStatus.停止)

    // ここから、下書き（手順 2）

    fun draft(adjustmentId: Long?, reasonId: Long?): InstitutionHintRuleDraft {
        val origin = originOf(adjustmentId, reasonId)
        val since = YearMonth.from(AppClock.today()).minusMonths(11).toString()
        val reason = origin.reason
        if (reason != null) {
            val same = ReturnReasonTable.innerJoin(ReturnFileTable, { returnFileId }, { id }).selectAll().where { (ReturnFileTable.processedMonth greaterEq since) and (ReturnReasonTable.code eq reason.code) and (ReturnReasonTable.reason eq reason.reason) }.count()
            // 返戻は、レセプト全体について届くので、項目は職員が選ぶ
            return InstitutionHintRuleDraft(null, null, null, origin.label, "", "この項目は、返戻になったことがあります", ResponsibleRole.医師, same.toInt(), 0, emptyList())
        }
        val adjustment = origin.adjustment!!
        val procedure = adjustment.medicalProcedureMasterId?.let(MedicalProcedureMasterTable::get)
        val medicine = if (procedure != null || adjustment.itemName == null) null else MedicineMasterTable.list { (MedicineMasterTable.name eq adjustment.itemName) or (MedicineMasterTable.code eq adjustment.itemName) }.lastOrNull()
        val sameProcedures = procedure?.let { MedicalProcedureMasterTable.list { MedicalProcedureMasterTable.code eq it.code }.map { master -> master.id } }
        val same = ReviewAdjustmentTable.innerJoin(ReviewNoticeTable, { reviewNoticeId }, { id }).selectAll().where {
            (ReviewNoticeTable.claimMonth greaterEq since) and (ReviewAdjustmentTable.pointDifference less 0) and (ReviewAdjustmentTable.reasonCode eq adjustment.reasonCode) and (ReviewAdjustmentTable.reason eq adjustment.reason) and
                (if (sameProcedures != null) ReviewAdjustmentTable.medicalProcedureMasterId inList sameProcedures else ReviewAdjustmentTable.itemName eq adjustment.itemName)
        }.map(ReviewAdjustmentTable::read)
        val why = adjustment.reason?.takeIf { it.isNotBlank() && origin.names.none { name -> isMentioned(name, it) } }
        val message = if (why == null) "この項目は、減点されたことがあります" else "この項目は、「$why」という理由で減点されたことがあります"
        return InstitutionHintRuleDraft(
            procedure?.code, medicine?.code, procedure?.name ?: medicine?.name ?: adjustment.itemName, origin.label, "", message.takeIf { it.length <= MAX_MESSAGE } ?: "この項目は、減点されたことがあります",
            ResponsibleRole.医師, same.size, -same.sumOf { it.pointDifference }, procedure?.let { nationalRules(it.code) }.orEmpty(),
        )
    }

    /** A1：いまの版の、同じ項目の算定ルール */
    private fun nationalRules(code: String): List<CalculationRule> {
        val revision = MasterCatalog().revisionOn(AppClock.today()) ?: return emptyList()
        val ids = MedicalProcedureMasterTable.list { MedicalProcedureMasterTable.code eq code }.map { it.id }
        return CalculationRuleTable.list { (CalculationRuleTable.scoreTableRevisionId eq revision.id) and (CalculationRuleTable.medicalProcedureMasterId inList ids) }
    }

    /** 空白の有無を区別しない。短い番号は、回数などの数と見分けられないので調べない */
    private fun isMentioned(name: String, text: String): Boolean = name.filterNot(Char::isWhitespace).let { it.length > 2 && it in text.filterNot(Char::isWhitespace) }

    // ここから、保存（手順 3・5、A4）

    private fun checked(input: InstitutionHintRuleInput, id: Long): InstitutionHintRule {
        val origin = originOf(input.reviewAdjustmentId, input.returnReasonId)
        val patient = origin.receiptId?.let { PatientTable.get(ReceiptTable.get(it).patientId) }
        val message = input.message.trim()
        val requirement = input.requirement.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
        validate {
            checkItem(this, input)
            check(requirement.isNotEmpty()) { "知らせる条件を、1 行に一つ入力してください" }
            check(requirement.length <= MAX_REQUIREMENT) { "知らせる条件は、$MAX_REQUIREMENT 文字までにしてください" }
            RuleRequirement.problemsIn(requirement).forEach { add(it) }
            check(input.medicineCode == null || requirement.lines().none { it.startsWith(COUNT) }) { "医薬品には、条件「$COUNT」を使えません" }
            check(message.length in 1..MAX_MESSAGE) { "知らせる文を $MAX_MESSAGE 文字までで入力してください" }
            val names = origin.names + listOfNotNull(patient?.name, patient?.patientNumber)
            check(names.none { isMentioned(it, message) }, "BR-426") { "知らせる文に、患者の名前や番号を書かないでください" }
        }
        return InstitutionHintRule(
            id, institutionId(), input.reviewAdjustmentId, input.returnReasonId, input.procedureCode, input.medicineCode, requirement, message, input.responsibleRole, InstitutionHintRuleStatus.下書き,
            registeredBy = actor().staffId, registeredAt = AppClock.now(),
        )
    }

    private fun checkItem(problems: Problems, input: InstitutionHintRuleInput) {
        val (procedure, medicine) = input.procedureCode to input.medicineCode
        if ((procedure == null) == (medicine == null)) return problems.add("診療行為か医薬品の、どちらか一つを選んでください")
        val exists = if (procedure != null) MedicalProcedureMasterTable.exists { MedicalProcedureMasterTable.code eq procedure } else MedicineMasterTable.exists { MedicineMasterTable.code eq medicine!! }
        problems.check(exists) { "マスターにない項目です" }
    }

    fun save(id: Long?, input: InstitutionHintRuleInput): InstitutionHintRule {
        val old = id?.let(InstitutionHintRuleTable::lock)
        if (old != null && old.status != InstitutionHintRuleStatus.下書き) reject("「${old.status}」の手がかりの条件と文は変えられません。止めてから、新しく作ってください", code = ErrorCode.CONFLICT)
        val new = checked(input, id ?: 0)
        return if (old == null) InstitutionHintRuleTable.add(new) else InstitutionHintRuleTable.save(new.copy(registeredBy = old.registeredBy, registeredAt = old.registeredAt))
    }

    /** 手順 5。過ぎた日の会計に、後から手がかりを足さない */
    fun activate(id: Long, checkedBy: Long, validFrom: LocalDate): InstitutionHintRule {
        val rule = InstitutionHintRuleTable.lock(id)
        if (rule.status != InstitutionHintRuleStatus.下書き) reject("この手がかりは、もう「${rule.status}」になっています", code = ErrorCode.CONFLICT)
        val doctor = StaffTable.get(checkedBy)
        validate {
            check(doctor.role == StaffRole.医師 && AppClock.today() in doctor.employment, "BR-426") { "内容を確かめた医師には、いま在籍している医師を選んでください" }
            check(validFrom >= AppClock.today()) { "知らせ始める日は、今日以降にしてください" }
        }
        return InstitutionHintRuleTable.save(rule.copy(status = InstitutionHintRuleStatus.有効, checkedBy = doctor.id, validFrom = validFrom))
    }

    /** A4：翌日から示さない。前に示した記録は残る */
    fun stop(id: Long, reason: String): InstitutionHintRule {
        val rule = InstitutionHintRuleTable.lock(id)
        if (rule.status != InstitutionHintRuleStatus.有効) reject("止められるのは、「有効」の手がかりだけです", code = ErrorCode.CONFLICT)
        if (reason.trim().length !in 1..MAX_REASON) reject("止める理由を $MAX_REASON 文字までで入力してください")
        return InstitutionHintRuleTable.save(rule.copy(status = InstitutionHintRuleStatus.停止, stoppedOn = AppClock.today(), stopReason = reason.trim()))
    }

    // ここから、試し（手順 4）

    /** その項目を算定した会計。[calendarId] なら、その月の最後に算定した日 */
    private data class Target(val patientId: Long, val date: LocalDate, val sessionId: Long?, val stayId: Long?, val accountingId: Long?, val calendarId: Long?)

    /** 会計を開くときと同じ部品で、条件を調べる。何も書き込まない */
    fun tryOut(input: InstitutionHintRuleInput): InstitutionHintRuleTrial {
        val rule = checked(input, 0)
        val origin = originOf(input.reviewAdjustmentId, input.returnReasonId)
        val today = AppClock.today()
        val targets = targetsOf(rule, today.minusMonths(TRIAL_MONTHS), today, null)
        val matched = targets.filter { isTold(rule, it) }
        val examples = matched.take(MAX_EXAMPLES)
        val patients = PatientTable.listByIds(examples.map { it.patientId }.toSet())
        return InstitutionHintRuleTrial(
            matched.size, targets.size, matched.isNotEmpty() && matched.size * 2 >= targets.size, isToldOriginally(rule, origin), examples.map { HintExample(patients.getValue(it.patientId), it.date, it.sessionId, it.stayId) },
        )
    }

    private fun isToldOriginally(rule: InstitutionHintRule, origin: Origin): Boolean {
        val receipt = origin.receiptId?.let(ReceiptTable::get) ?: return false
        val month = YearMonth.parse(origin.month)
        return targetsOf(rule, month.atDay(1), month.atEndOfMonth(), receipt.patientId).filter { (it.sessionId != null) == (origin.scope == ReceiptScope.外来) }.any { isTold(rule, it) }
    }

    private fun isTold(rule: InstitutionHintRule, target: Target): Boolean {
        val work: AccountingWork = if (target.accountingId != null) OutpatientAccountings.Work(SessionAccountingTable.get(target.accountingId)) else InpatientAccountings.Work(CostCalendarTable.get(target.calendarId!!)).dayFor(target.date)
        return work.isTold(rule)
    }

    private fun targetsOf(rule: InstitutionHintRule, from: LocalDate, to: LocalDate, patientId: Long?): List<Target> {
        val isItem: Op<Boolean> = if (rule.procedureCode != null) {
            CalculationItemTable.medicalProcedureMasterId inList MedicalProcedureMasterTable.list { MedicalProcedureMasterTable.code eq rule.procedureCode }.map { it.id }
        } else {
            CalculationItemTable.medicineMasterId inList MedicineMasterTable.list { MedicineMasterTable.code eq rule.medicineCode!! }.map { it.id }
        }
        val items = CalculationItemTable.innerJoin(CalculationUnitTable, { calculationUnitId }, { id })
        val visits = items.innerJoin(SessionAccountingTable, { CalculationUnitTable.sessionAccountingId }, { id }).innerJoin(SessionTable, { SessionAccountingTable.sessionId }, { id })
            .select(SessionAccountingTable.id, SessionTable.id, SessionTable.patientId, SessionTable.scheduledAt).withDistinct()
            .where { isItem and (SessionTable.scheduledAt greaterEq from.atJst()) and (SessionTable.scheduledAt less to.plusDays(1).atJst()) and (patientId?.let { SessionTable.patientId eq it } ?: SessionTable.id.isNotNull()) }
            .orderBy(SessionTable.scheduledAt to SortOrder.DESC, SessionAccountingTable.id to SortOrder.DESC).limit(MAX_TRIALS)
            .map { Target(it[SessionTable.patientId], it[SessionTable.scheduledAt].toJstDate(), it[SessionTable.id], null, it[SessionAccountingTable.id], null) }
        val last = CalculationDailyCountTable.serviceDate.max()
        val days = items.innerJoin(CalculationDailyCountTable, { CalculationUnitTable.id }, { calculationUnitId }).innerJoin(CostCalendarTable, { CalculationUnitTable.costCalendarId }, { id })
            .innerJoin(HospitalizationTable, { CostCalendarTable.hospitalizationId }, { id })
            .select(CostCalendarTable.id, HospitalizationTable.id, HospitalizationTable.patientId, last)
            .where {
                isItem and (CalculationDailyCountTable.count greater 0) and (CalculationDailyCountTable.serviceDate greaterEq from) and (CalculationDailyCountTable.serviceDate lessEq to) and
                    (patientId?.let { HospitalizationTable.patientId eq it } ?: HospitalizationTable.id.isNotNull())
            }
            .groupBy(CostCalendarTable.id, HospitalizationTable.id, HospitalizationTable.patientId).orderBy(last to SortOrder.DESC, CostCalendarTable.id to SortOrder.DESC).limit(MAX_TRIALS)
            .map { Target(it[HospitalizationTable.patientId], it[last]!!, null, it[HospitalizationTable.id], null, it[CostCalendarTable.id]) }
        return (visits + days).sortedByDescending { it.date }.take(MAX_TRIALS)
    }
}

class InstitutionHintQuery : Query {
    @GraphQLDescription("UC-094：自院の手がかり。有効、下書き、停止の順")
    fun institutionHintRules(): List<InstitutionHintRuleView> = InstitutionHintRules.all()

    @GraphQLDescription("UC-094 手順 1・2：減点または返戻の 1 件から、下書きを作る。保存はしない")
    fun institutionHintRuleDraft(reviewAdjustmentId: Long? = null, returnReasonId: Long? = null): InstitutionHintRuleDraft = InstitutionHintRules.draft(reviewAdjustmentId, returnReasonId)

    @GraphQLDescription("UC-094 手順 4：この 3 か月の会計に当てはめる。保存はしない")
    fun tryInstitutionHintRule(input: InstitutionHintRuleInput): InstitutionHintRuleTrial = InstitutionHintRules.tryOut(input)
}

class InstitutionHintMutation : Mutation {
    private fun view(rule: InstitutionHintRule) = InstitutionHintRules.view(listOf(rule)).single()

    @GraphQLDescription("UC-094 手順 3：下書きを保存する。id を渡すと、下書きを直す")
    fun saveInstitutionHintRule(id: Long? = null, input: InstitutionHintRuleInput): InstitutionHintRuleView = view(InstitutionHintRules.save(id, input))

    @GraphQLDescription("UC-094 手順 5：内容を確かめた医師と、知らせ始める日を入れて、「有効」にする（BR-426）")
    fun activateInstitutionHintRule(id: Long, checkedBy: Long, validFrom: LocalDate): InstitutionHintRuleView = view(InstitutionHintRules.activate(id, checkedBy, validFrom))

    @GraphQLDescription("UC-094 A4：「停止」にする。翌日から示さない")
    fun stopInstitutionHintRule(id: Long, reason: String): InstitutionHintRuleView = view(InstitutionHintRules.stop(id, reason))
}
