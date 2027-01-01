package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.disease
import com.sunlightjetrans.kurasecon.medi.Masters.medicine
import com.sunlightjetrans.kurasecon.medi.Masters.procedure
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import tools.jackson.databind.JsonNode

const val ACCOUNTING = "accounting { id status visitKind } units { unit { id times points claimType categoryCode isAutoCalculated insuranceCombinationId } insuranceName totalPoints orderId isCommentOnly " +
    "items { name code isExcluded feeAmount item { id quantity bundledBy origin statementColumn isColumnManual } } } unimportedOrders { orderId reason } conflicts { orderId isCanceled conflict { reason } } " +
    "problems { id severity message isDismissed } charges { insuranceName points burdenRate isLimited amount subsidies { name hasBenefit burden } accident { method payer technicalPoints medicinePoints amounts { technical medicine examination other total } } } totalPoints insuranceAmount privateAmount countsAsVisitDay canConfirm"

/** 外来の診察から会計までの操作。点数表とルールは、場面ごとに用意する */
abstract class VisitScene(private val test: KuraseconTest, name: String = "架空病院") {
    val clinic: Clinic = test.clinic(name)
    val clerk: User = clinic.admin
    val doctor: User = clinic.doctor()

    /** [rp] で、1 からの番号で選ぶ施設薬剤 */
    abstract val medicines: List<Long>

    fun disease(patient: Long, code: String = "2", isMain: Boolean = false, from: String = "2026-04-01") = doctor.mutate(
        "registerPatientDisease", "patientId" to patient, "input" to mapOf("diseaseCode" to code, "isMain" to isMain, "scope" to "外来", "startDate" to from), select = "disease { id }",
    )

    /** 受付し、診察を始める */
    fun visit(patient: Long, at: String = "2026-06-15T10:00:00+09:00", purpose: String = "内科"): Long =
        clinic.session(patient, doctor, at, purpose).also { doctor.mutate("openOutpatientRecord", "sessionId" to it, select = "session { id }") }

    /** 診療録を書いて送信し、裏側の取り込みを終える */
    fun finish(session: Long, content: String = "架空の診療録") {
        doctor.mutate("saveOutpatientRecord", "sessionId" to session, "input" to mapOf("content" to content), select = "id")
        doctor.mutate("finishConsultation", "sessionId" to session, select = "session { id }")
        test.drainQueue()
    }

    fun prescribe(session: Long, vararg rps: Map<String, Any?>, dispensing: String = "院内", user: User = doctor, more: Map<String, Any?> = emptyMap()): Long = user.mutate(
        "orderPrescription", "header" to mapOf("sessionId" to session, "doctorId" to doctor.staffId, "acceptsWarnings" to true) + more, "input" to mapOf("dispensing" to dispensing, "rps" to rps.toList()), select = "order { id }",
    )["order"].recordId

    fun rp(vararg medicine: Int, days: Int = 7, dose: Int = 3, more: Map<String, Any?> = emptyMap()) = mapOf<String, Any?>(
        "dosageForm" to "内用", "days" to days, "usageNote" to "毎食後", "items" to medicine.map { mapOf("facilityMedicineId" to medicines[it - 1], "dose" to "$dose") },
    ) + more

    fun request(session: Long, vararg items: Map<String, Any?>, user: User = doctor, more: Map<String, Any?> = emptyMap()): Long =
        user.mutate("requestAccounting", "header" to mapOf("sessionId" to session, "doctorId" to doctor.staffId) + more, "input" to mapOf("items" to items.toList()), select = "order { id }")["order"].recordId

    private val injectable by lazy { clinic.medicine("9", "架空の注射薬", form = "注射", unit = "mL") }
    val nurse: User by lazy { clinic.staff(occupation = "看護師") }

    /** 外来の注射。1 回 100 mL */
    fun inject(session: Long, vararg times: String): Long = doctor.mutate(
        "orderInjection", "header" to mapOf("sessionId" to session, "acceptsWarnings" to true), "input" to clinic.injectionInput(injectable, *times), select = "order { id }",
    )["order"].recordId.also { clerk.mutate("acceptOrders", "ids" to listOf(it), select = "order { id }") }

    fun tasks(order: Long, date: String = "2026-06-15"): List<Long> =
        nurse.query("scheduledTasks", "from" to date, select = "task { id } order { id }").rows.filter { it["order"].recordId == order }.map { it["task"].recordId }

    fun administer(task: Long, patientNumber: String = "P1") {
        nurse.mutate("verifyPerformer", "password" to KuraseconTest.PASSWORD)
        nurse.mutate("administerManually", "taskId" to task, "input" to mapOf("patientNumber" to patientNumber, "rpNumber" to 1, "reason" to "架空の読取機の故障"), select = "status")
        test.drainQueue()
    }

    fun accounting(session: Long, user: User = clerk): JsonNode = user.query("sessionAccounting", "sessionId" to session, select = ACCOUNTING)
    fun act(operation: String, vararg args: Pair<String, Any?>): JsonNode = clerk.mutate(operation, *args, select = ACCOUNTING)
    fun refuse(operation: String, vararg args: Pair<String, Any?>) = clerk.refused(operation, *args, select = ACCOUNTING)
    fun handle(view: JsonNode, order: Long, resolution: String) = act("handleOrderCost", "sessionAccountingId" to view["accounting"].recordId, "orderId" to order, "resolution" to resolution)

    fun JsonNode.items() = this["units"].rows.flatMap { it["items"].rows }
    fun JsonNode.names() = items().map { it.text("name")!! }
    fun JsonNode.unit(name: String) = this["units"].rows.first { unit -> unit["items"].rows.any { it.text("name") == name } }
    fun JsonNode.itemId(name: String) = items().first { it.text("name") == name }["item"].recordId
    fun JsonNode.messages(severity: String) = this["problems"].rows.filter { it.text("severity")!!.startsWith(severity) }.map { it.text("message")!! }
}

/** [hasOrderCosts] なら、照射と輸血の対応も登録する。架空の点数表とルールを持つ医療機関で、外来の会計をする場面。点数と薬価は、すべて架空の値 */
open class OutpatientScene(
    test: KuraseconTest, hasOrderCosts: Boolean = false, extraProcedures: List<Map<String, Any?>> = emptyList(), extraDiseases: List<Map<String, Any?>> = emptyList(),
    /** 版を確定する前に、ほかのものを登録する */
    prepare: (User, Long) -> Unit = { _, _ -> }, extraRules: (Long) -> List<Map<String, Any?>> = { emptyList() },
) : VisitScene(test) {
    init {
        val revision = Masters.register(
            clerk, "2026-04-01",
            "procedures" to (listOf(
                procedure("1", "架空の初診料", 100, "110") + ("sectionCode" to "A000"), procedure("2", "架空の再診料", 50, "120"), procedure("3", "架空の管理料", 200, "130"), procedure("4", "架空の乳幼児加算", 30, "110") + ("sectionCode" to "A000"),
                procedure("5", "架空の多剤減算", 10, "210", "割合減算"), procedure("6", "架空の処置", 70, "400"), procedure("7", "架空の検査", 55, "600"), procedure("8", "架空の手術", 1000, "500"),
            ) + if (hasOrderCosts) OrderCostMasters.procedures else emptyList()) + extraProcedures,
            "medicines" to (1..8).map { medicine("$it", price = "16.50") } +
                listOf(medicine("9", price = "16.50", form = "注射"), medicine("10", price = "11.90", form = "外用", more = arrayOf("unit" to "g")), medicine("11", "架空の先発品", price = "100.00")),
            "diseases" to listOf(disease("1", "架空の特定疾患", "isSpecificDisease" to true), disease("2", "架空のかぜ")) + extraDiseases,
            "comments" to listOf(mapOf("code" to "1", "text" to "架空のコメント", "needsValue" to true)) + if (hasOrderCosts) OrderCostMasters.comments else emptyList(),
        )
        val rules = listOf(
            rule(revision, "1", "加算", "requirement" to "診察=初診"), rule(revision, "2", "加算", "requirement" to "診察=再診"),
            rule(revision, "4", "加算", "requirement" to "診察=初診", "relatedProcedureCode" to "1", "ageTo" to 5),
            rule(revision, "3", "加算", "requirement" to "診察=初診|再診\n病名=特定疾患"), rule(revision, "3", "病名", "requirement" to "病名=特定疾患"),
            rule(revision, "3", "算定回数", "unit" to "月", "maxCount" to 2), rule(revision, "3", "包括", "relatedProcedureCode" to "1", "unit" to "月"),
            rule(revision, "5", "加算", "requirement" to "内服薬の種類数>=7\n実施=院内処方"),
        ) + extraRules(revision)
        rules.forEach { clerk.mutate("registerCalculationRule", "input" to it, select = "id") }
        if (hasOrderCosts) OrderCostMasters.register(clerk, revision)
        prepare(clerk, revision)
        Masters.confirm(clerk, revision, "1", 100)
    }

    override val medicines = (1..8).map { clinic.medicine("$it") }

    companion object {
        fun rule(revision: Long, code: String, type: String, vararg more: Pair<String, Any?>) =
            mapOf<String, Any?>("scoreTableRevisionId" to revision, "procedureCode" to code, "ruleType" to type, "source" to "架空の通知") + more
    }
}
