package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.Actor
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.ErrorCode
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.enqueue
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.StaffTable
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import org.jetbrains.exposed.v1.core.inList

@GraphQLDescription("手がかりの 1 件を、画面に示す形にしたもの")
data class CalculationHintView(
    val hint: CalculationHint,
    @GraphQLDescription("項目の名前") val itemName: String?,
    val patient: Patient,
    @GraphQLDescription("答えた職員の名前") val answeredByName: String?,
    @GraphQLDescription("いまの職員が見送りを選べるか（UC-090 A5）") val canAnswer: Boolean,
)

/** 保存した手がかりの読み書き。示したものは消さない（NFR-055） */
object CalculationHints {
    private val THERAPISTS = setOf("理学療法士", "作業療法士", "言語聴覚士")
    private val NURSES = setOf("看護師", "准看護師", "助産師", "保健師")

    /** 職員の職種に当たる、手がかりの職種。当たるものがなければ null */
    fun roleOf(actor: Actor): ResponsibleRole? = when {
        actor.isDoctor -> ResponsibleRole.医師
        actor.occupation in NURSES -> ResponsibleRole.看護師
        actor.occupation in THERAPISTS -> ResponsibleRole.療法士
        else -> null
    }

    /** 外来では医師だけが答える（UC-090 A5）。入院では、振り分けられた職種の職員が答える（UC-091） */
    private fun canAnswer(hint: CalculationHint, actor: Actor) =
        hint.status == CalculationHintStatus.表示中 && if (hint.sessionId != null) actor.isDoctor else roleOf(actor) == hint.responsibleRole

    /** 示してよい順（BR-407）。まだ残っているものを先に、赤、黄、青の順に、同じ色では先に入力した診療から並べる */
    private val ORDER = compareBy<CalculationHint>({ it.status != CalculationHintStatus.表示中 }, { it.severity }, { it.id })

    fun view(hints: List<CalculationHint>): List<CalculationHintView> {
        val patients = PatientTable.listByIds(hints.map { it.patientId })
        val names = ItemNames.of(hints.mapNotNull { it.procedureCode })
        // 医薬品の自院の手がかりは、項目のコードを持たない
        val medicines = InstitutionHintRuleTable.listByIds(hints.filter { it.procedureCode == null }.mapNotNull { it.institutionHintRuleId }.toSet()).mapNotNull { (id, rule) -> rule.medicineCode?.let { id to it } }.toMap()
        val medicineNames = InstitutionHintRules.medicineNames(medicines.values)
        val staff = StaffTable.listByIds(hints.mapNotNull { it.answeredBy })
        val actor = actor()
        return hints.sortedWith(ORDER).map { CalculationHintView(it, it.procedureCode?.let(names::get) ?: it.institutionHintRuleId?.let(medicines::get)?.let(medicineNames::get), patients.getValue(it.patientId), it.answeredBy?.let { id -> staff.getValue(id).name }, canAnswer(it, actor)) }
    }

    /** いま足りないもの（[found]）に合わせて、[old] の状態を変え、新しいものを足す（BR-409、A6） */
    fun sync(old: List<CalculationHint>, found: List<Problem>, create: (Problem, Finding) -> CalculationHint) {
        val current = found.filter { it.finding != null }.distinctBy { it.hintKey }.associateBy { it.hintKey!! }
        for (hint in old) {
            if (hint.hintKey in current) {
                if (hint.status == CalculationHintStatus.解消) CalculationHintTable.overwrite(hint.copy(status = CalculationHintStatus.表示中, resolvedAt = null))
            } else if (hint.status == CalculationHintStatus.表示中) {
                CalculationHintTable.overwrite(hint.copy(status = CalculationHintStatus.解消, resolvedAt = AppClock.now()))
            }
        }
        CalculationHintTable.addAll((current - old.map { it.hintKey }.toSet()).values.map { create(it, it.finding!!) })
    }

    /** A1：見送る。示したことと答えは残り、二度と示さない */
    fun answer(id: Long, answer: CalculationHintAnswer): CalculationHint {
        val hint = CalculationHintTable.lock(id)
        if (HintStart.date() == null) reject("算定ナビを使っていません")
        if (hint.status != CalculationHintStatus.表示中) reject("この手がかりは、もう「${hint.status}」になっています", code = ErrorCode.CONFLICT)
        if (!canAnswer(hint, actor())) {
            reject(if (hint.sessionId != null) "見送りを選べるのは医師だけです。医師に伝えてください" else "この手がかりに答えられるのは${hint.responsibleRole}です。渡す相手の職種を選んでください", code = ErrorCode.FORBIDDEN)
        }
        val saved = CalculationHintTable.save(hint.copy(status = CalculationHintStatus.見送り, answer = answer, answeredBy = actor().staffId, answeredAt = AppClock.now()))
        // 会計がもうあれば、「行っていない」という答えを問題の報告に加える（BR-431）
        if (saved.sessionId != null && answer == CalculationHintAnswer.行っていない && OutpatientAccountings.ofSession(saved.sessionId) != null) enqueue(Topic.外来会計の内容変更, saved.sessionId)
        if (saved.hospitalizationId != null && answer == CalculationHintAnswer.行っていない) enqueue(Topic.入院の手がかりへの答え, saved.id)
        return saved
    }
}

/** 診療行為のコードから、いちばん新しい版の名前を引く */
object ItemNames {
    fun of(codes: Collection<String>): Map<String, String> =
        if (codes.isEmpty()) emptyMap() else MedicalProcedureMasterTable.list { MedicalProcedureMasterTable.code inList codes.toSet() }.associate { it.code to it.name }
}
