package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.karte.MASTER_EDIT
import com.sunlightjetrans.kurasecon.medi.order.FacilityMedicineBloodKind
import com.sunlightjetrans.kurasecon.medi.order.ImagingDeviceMethod
import com.sunlightjetrans.kurasecon.medi.order.ImagingOptionDiagnosisClass
import com.sunlightjetrans.kurasecon.medi.order.ImagingOrderDetailContrastMethod
import com.sunlightjetrans.kurasecon.medi.order.ImagingPerformances
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import com.sunlightjetrans.kurasecon.medi.order.NationalMasterLookup
import com.sunlightjetrans.kurasecon.medi.order.RehabilitationAcutePeriodState
import com.sunlightjetrans.kurasecon.medi.order.RehabilitationOrderDetailDiseaseCategory
import com.sunlightjetrans.kurasecon.medi.order.RehabilitationOrderDetailStartReason
import org.jetbrains.exposed.v1.core.eq

data class OrderCostRuleInput(
    val scoreTableRevisionId: Long,
    val orderKind: OrderCostRuleOrderKind,
    @GraphQLDescription("当てはまる条件。「名前=値」を 1 行に一つ書く（例：「撮影の方法=単純撮影」）。使える名前と値は orderCostConditions で分かる") val requirement: String,
    @GraphQLDescription("算定する行為のコード。コメントを付ける役割では入れない") val procedureCode: String? = null,
    val role: OrderCostRuleRole,
    val quantityBasis: OrderCostRuleQuantityBasis,
    @GraphQLDescription("根拠（区分番号、通知の項目）") val source: String,
    @GraphQLDescription("付ける選択式コメントのコード。リハビリの、コメントを付ける役割だけで使う") val commentCode: String? = null,
)

data class OrderCostCondition(val name: String, @GraphQLDescription("使える値。空なら、自由に書ける") val values: List<String>)

/** オーダーの内容を表す条件の名前と値（docs/score-references.md の第 2 節） */
object OrderCostConditions {
    const val METHOD = "撮影の方法"
    const val PART_CLASS = "部位の区分"
    const val DIGITAL = "デジタル"
    const val PERFORMANCE = "装置の性能"
    const val CONTRAST = "造影"
    const val CONTRAST_METHOD = "造影の方法"
    const val AGE = "年齢の区分"
    const val BLOOD_KIND = "製剤の種類"
    const val DISEASE_CATEGORY = "疾患別の区分"
    const val SECTION = "区分番号"
    const val ADDITION = "加算"
    const val START_REASON = "加算の起算日の種別"
    const val ACUTE_STATE = "急性期の状態"
    const val FACILITY_STANDARD = "施設基準"

    private val FACILITY = OrderCostCondition(FACILITY_STANDARD, emptyList())

    fun of(kind: OrderCostRuleOrderKind): List<OrderCostCondition> = when (kind) {
        OrderCostRuleOrderKind.照射 -> listOf(
            OrderCostCondition(METHOD, ImagingDeviceMethod.entries.map { it.name }), OrderCostCondition(PART_CLASS, ImagingOptionDiagnosisClass.entries.map { it.name }),
            OrderCostCondition(DIGITAL, listOf("はい", "いいえ")), OrderCostCondition(PERFORMANCE, ImagingPerformances.ALL), OrderCostCondition(CONTRAST, listOf("あり", "なし")),
            OrderCostCondition(CONTRAST_METHOD, ImagingOrderDetailContrastMethod.entries.map { it.name }), OrderCostCondition(AGE, ImagingAges.NAMES), FACILITY,
        )
        OrderCostRuleOrderKind.輸血 -> listOf(OrderCostCondition(BLOOD_KIND, FacilityMedicineBloodKind.entries.map { it.name }), FACILITY)
        OrderCostRuleOrderKind.リハビリ -> listOf(
            OrderCostCondition(DISEASE_CATEGORY, RehabilitationOrderDetailDiseaseCategory.entries.map { it.name }), OrderCostCondition(SECTION, emptyList()), OrderCostCondition(ADDITION, RehabilitationCosts.ADDITIONS),
            OrderCostCondition(START_REASON, RehabilitationOrderDetailStartReason.entries.map { it.name }), OrderCostCondition(ACUTE_STATE, RehabilitationAcutePeriodState.entries.map { it.name }), FACILITY,
        )
    }

    /** 値の書き間違いは、ずっと当てはまらない対応になるので、登録するときに断る */
    fun problemsIn(kind: OrderCostRuleOrderKind, requirement: String): List<String> {
        val conditions = of(kind).associateBy { it.name }
        val problems = RuleRequirement.problemsIn(requirement, conditions.keys)
        if (problems.isNotEmpty()) return problems
        return RuleRequirement.parse(requirement).terms.flatMap { term ->
            val allowed = conditions.getValue(term.name).values
            when {
                term.operator != "=" && term.operator != "!=" -> listOf("「${term.name}」は、大小で比べられません")
                allowed.isEmpty() -> emptyList()
                else -> term.value.split("|").map { it.trim() }.filter { it !in allowed }.map { "「${term.name}」に使えない値です：$it（${allowed.joinToString("、")}）" }
            }
        }
    }
}

object OrderCostRules {
    fun of(revisionId: Long): List<OrderCostRule> = OrderCostRuleTable.list { OrderCostRuleTable.scoreTableRevisionId eq revisionId }

    fun checked(input: OrderCostRuleInput, id: Long): OrderCostRule {
        val revision = RuleBook.openRevision(input.scoreTableRevisionId)
        val procedure = input.procedureCode?.let { procedureAt(it, revision.effectiveFrom) }
        val comment = input.commentCode?.let { code -> CommentMasterTable.list { CommentMasterTable.code eq code }.singleOrNull() }
        val requirement = input.requirement.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
        val problems = Problems()
        with(problems) {
            if (input.role.isComment) {
                check(input.procedureCode == null, "BR-265") { "役割「${input.role}」では、行為ではなくコメントのコードを入力してください" }
                check(comment != null) { "コメントのコードがマスターにありません：${input.commentCode.orEmpty()}" }
            } else {
                check(input.commentCode == null, "BR-265") { "役割「${input.role}」では、コメントのコードを入力できません" }
                check(procedure != null) { "この版にないコードです：${input.procedureCode.orEmpty()}" }
            }
            check(requirement.isNotEmpty(), "BR-265") { "当てはまる条件を入力してください" }
            OrderCostConditions.problemsIn(input.orderKind, requirement).forEach { add(it, "BR-265") }
            check(input.role in rolesOf(input.orderKind), "BR-265") { "「${input.orderKind}」のオーダーでは、役割「${input.role}」を使えません" }
            check(input.quantityBasis in basesOf(input.orderKind, input.role), "BR-265") { "「${input.orderKind}」のオーダーの「${input.role}」では、数量「${input.quantityBasis}」を使えません" }
            check(input.source.isNotBlank()) { "根拠を入力してください" }
        }
        problems.throwIfAny()
        val rule = OrderCostRule(id, revision.id, input.orderKind, requirement, procedure?.id, input.role, input.quantityBasis, input.source.trim(), comment?.id)
        conflicts(rule, of(revision.id)).forEach { problems.add(it) }
        problems.throwIfAny()
        return rule
    }

    private fun conditionsOf(rule: OrderCostRule) = RuleRequirement.parse(rule.requirement).terms.toSet()

    /** UC-005 A3：同じ条件で同じ行為を 2 回算定してしまう対応 */
    private fun conflicts(rule: OrderCostRule, others: List<OrderCostRule>): List<String> = others
        .filter { it.id != rule.id && it.orderKind == rule.orderKind && it.medicalProcedureMasterId == rule.medicalProcedureMasterId && it.commentMasterId == rule.commentMasterId && conditionsOf(it) == conditionsOf(rule) }
        .map {
            if (it.role == rule.role && it.quantityBasis == rule.quantityBasis) "重複：対応 ${it.id} と同じ内容です（根拠：${it.source}）"
            else "矛盾：対応 ${it.id} に、同じ条件と行為で、別の役割か数量があります（根拠：${it.source}）"
        }

    /** UC-005 A1：前の版から複製する。廃止されたコードを使う対応は、複製せずに返す */
    fun copy(fromRevisionId: Long, target: ScoreTableRevision): Pair<Int, List<OrderCostRule>> {
        val source = of(fromRevisionId)
        val present = of(target.id).map { it.copy(id = 0) }
        val codes = MedicalProcedureMasterTable.listByIds(source.mapNotNull { it.medicalProcedureMasterId }).mapValues { it.value.code }
        val successors = NationalMasterLookup.proceduresOn(codes.values, target.effectiveFrom)
        val (usable, abolished) = source.partition { rule -> rule.medicalProcedureMasterId?.let { codes.getValue(it) in successors } ?: true }
        val copies = usable.map { rule -> rule.copy(id = 0, scoreTableRevisionId = target.id, medicalProcedureMasterId = rule.medicalProcedureMasterId?.let { successors.getValue(codes.getValue(it)).id }) }
            .filter { it !in present }
        OrderCostRuleTable.addAll(copies)
        return copies.size to abolished
    }

    private val REHABILITATION_ROLES = setOf(OrderCostRuleRole.リハビリの加算, OrderCostRuleRole.起算日のコメント, OrderCostRuleRole.状態のコメント)

    private fun rolesOf(kind: OrderCostRuleOrderKind): Set<OrderCostRuleRole> = when (kind) {
        OrderCostRuleOrderKind.輸血 -> setOf(OrderCostRuleRole.輸血料)
        OrderCostRuleOrderKind.リハビリ -> REHABILITATION_ROLES
        OrderCostRuleOrderKind.照射 -> OrderCostRuleRole.entries.toSet() - REHABILITATION_ROLES - OrderCostRuleRole.輸血料
    }

    private fun basesOf(kind: OrderCostRuleOrderKind, role: OrderCostRuleRole): Set<OrderCostRuleQuantityBasis> = when {
        kind == OrderCostRuleOrderKind.輸血 -> setOf(OrderCostRuleQuantityBasis.`輸血量の最初の200mL`, OrderCostRuleQuantityBasis.輸血量の残り)
        kind == OrderCostRuleOrderKind.照射 -> setOf(OrderCostRuleQuantityBasis.`1回`, OrderCostRuleQuantityBasis.枚数)
        role.isComment -> setOf(OrderCostRuleQuantityBasis.`1回`)
        else -> setOf(OrderCostRuleQuantityBasis.単位数)
    }
}

class OrderCostRuleQuery : Query {
    @GraphQLDescription("UC-005 A4：オーダーの種類ごとの、条件に使える名前と値")
    fun orderCostConditions(orderKind: OrderCostRuleOrderKind): List<OrderCostCondition> = OrderCostConditions.of(orderKind)

    @GraphQLDescription("UC-005 A4：版に登録された、オーダーと診療行為の対応")
    fun orderCostRules(scoreTableRevisionId: Long): List<OrderCostRule> = OrderCostRules.of(scoreTableRevisionId)
}

class OrderCostRuleMutation : Mutation {
    @GraphQLDescription("UC-005 A4：オーダーの内容と診療行為の対応を、「準備中」の版に登録する（BR-265）")
    fun registerOrderCostRule(input: OrderCostRuleInput): OrderCostRule {
        requirePermission(MASTER_EDIT)
        return OrderCostRuleTable.add(OrderCostRules.checked(input, 0))
    }

    @GraphQLDescription("UC-005 A4：「準備中」の版の対応を直す")
    fun updateOrderCostRule(ruleId: Long, input: OrderCostRuleInput): OrderCostRule {
        requirePermission(MASTER_EDIT)
        RuleBook.openRevision(OrderCostRuleTable.get(ruleId).scoreTableRevisionId)
        return OrderCostRuleTable.save(OrderCostRules.checked(input, ruleId))
    }

    @GraphQLDescription("UC-005 A4：「準備中」の版の対応を削除する")
    fun deleteOrderCostRule(ruleId: Long): Boolean {
        requirePermission(MASTER_EDIT)
        RuleBook.openRevision(OrderCostRuleTable.get(ruleId).scoreTableRevisionId)
        OrderCostRuleTable.remove(ruleId)
        return true
    }
}
