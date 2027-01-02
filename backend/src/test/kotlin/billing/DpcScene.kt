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

const val DPC = "coding { status periodStart isSameSeries feeForServiceReason } classification { code } feeForServiceReason candidates { classification { code points1 } branches { label value names } judgements } " +
    "obstacles doubts stage { dayNumber period points } periodStart isSameSeries monthlyAmounts { yearMonth days1 days2 days3 points adjustmentPoints } bundledTreatments feeForServiceTreatments diseases { disease { dpcRole } }"

/** 架空の分類と定義表を持つ病院の、DPC の対象病棟。疾病、区分番号、点数、係数は、すべて架空の値 */
class DpcScene(private val test: KuraseconTest) {
    val clinic: Clinic = test.clinic()
    val clerk: User = clinic.admin
    val doctor: User = clinic.doctor()

    private fun row(code: String, points: Int = 3001) = mapOf("code" to code, "diseaseName" to "架空の疾病 $code", "day1" to 5, "day2" to 10, "day3" to 30, "points1" to points, "points2" to 2000, "points3" to 1500)
    private fun define(kind: String, code: String, flag: String = "0", major: String = "999999") = mapOf("majorCode" to major, "kind" to kind, "code" to code, "name" to "架空の定義 $code", "branchFlag" to flag)
    private fun check(kind: String, icd: String, message: String, severity: String) = mapOf("kind" to kind, "icdPattern" to icd, "message" to message, "severity" to severity)

    init {
        val revision = Masters.register(
            clerk, "2026-04-01",
            "procedures" to listOf(
                procedure("1", "架空の大きな手術", 9000, "500") + ("sectionCode" to "K9001"), procedure("2", "架空の小さな手術", 5000, "500") + ("sectionCode" to "K901"),
                procedure("3", "架空の別の手術", 5000, "500") + ("sectionCode" to "K902"), procedure("4", "架空の弱い処置", 100, "400") + ("sectionCode" to "J900"),
                procedure("5", "架空の強い処置", 1200, "400") + mapOf("sectionCode" to "J901", "isDpcBundled" to false), procedure("6", "架空の検査", 50, "600"),
                procedure("7", "架空の移植術", 9000, "500") + ("sectionCode" to "K780"), procedure("8", "架空の無関係な手術", 5000, "500") + ("sectionCode" to "K903"),
            ),
            "medicines" to listOf(medicine("1")),
            "diseases" to listOf("1" to "A001", "2" to "B00", "3" to "R05", "4" to "C00", "5" to "Z00", "6" to "A100", "7" to "D00", "8" to "C719", "9" to "S7200").map { (code, icd) -> disease(code, "架空の病気$code", "icd10Code" to icd) },
        )
        Masters.confirm(clerk, revision, "6", 50)
        clerk.mutate(
            "importDpcMasters",
            "files" to mapOf(
                "effectiveFrom" to "2026-04-01",
                "classifications" to listOf("99000x", "99001x", "9901xx", "9902xx", "97xxxx", "02xxxx", "01x0xx", "01x1xx").map { row("999999xx$it", if (it.startsWith("99")) 3001 else 4000) } +
                    listOf(row("888888xx99xxxx"), row("777777xx99xxx0"), row("777777xx99xxx1"), row("990000xx99xxxx")),
                "definitions" to listOf(
                    define("ICD", "A00$"), define("ICD", "B00", major = "888888"), define("ICD", "R05", major = "888888"), define("ICD", "C00", major = "777777"), define("ICD", "A100", major = "990000"),
                    define("手術", "K9001", "01"), define("手術", "K901", "02"), define("手術", "K901+K902", "01"),
                    define("手術・処置等２", "J900", "1"), define("手術・処置等２", "J901", "2"), define("定義副傷病", "888888", "2"),
                ),
                "codingChecks" to listOf(check("原則使用不可", "R$", "症状名は選べません", "不可"), check("手術との不一致", "A00$", "手術をしていないか確かめてください", "警告")),
            ),
            select = "classifications",
        )
        clerk.mutate(
            "registerDpcHospitalCoefficient", "effectiveFrom" to "2026-04-01",
            "input" to mapOf("basic" to "1.0000", "function1" to "0.2000", "function2" to "0.0500", "emergency" to "0.0100", "transition" to "-0.0050"), select = "total",
        )
    }

    val ward: Long by lazy { clinic.ward("架空の DPC 病棟", more = arrayOf("isDpc" to true)) }

    fun admit(patient: Long, on: String = "2026-06-15", ward: Long = this.ward, attending: User = doctor): Long = clinic.admit(patient, attending, on, "wardId" to ward, "roomId" to clinic.room(ward)).also { test.drainQueue() }

    fun disease(patient: Long, code: String, role: String, isSuspected: Boolean = false, from: String = "2026-06-01"): Long = doctor.mutate(
        "registerPatientDisease", "patientId" to patient, "input" to mapOf("diseaseCode" to code, "scope" to "入院", "startDate" to from, "dpcRole" to role, "isSuspected" to isSuspected), select = "disease { id }",
    )["disease"].recordId

    fun changeRole(id: Long, code: String, role: String) = doctor.mutate(
        "updatePatientDisease", "id" to id, "input" to mapOf("diseaseCode" to code, "scope" to "入院", "startDate" to "2026-06-01", "dpcRole" to role), select = "disease { id }",
    )

    /** 診療行為を会計依頼で入れる */
    fun treat(stay: Long, vararg codes: String): Long = doctor.mutate(
        "requestAccounting", "header" to mapOf("hospitalizationId" to stay, "doctorId" to doctor.staffId), "input" to mapOf("items" to codes.map { mapOf("procedureCode" to it) }), select = "order { id }",
    )["order"].recordId

    fun show(stay: Long, user: User = clerk): JsonNode = user.query("dpcCoding", "hospitalizationId" to stay, select = DPC)
    fun decide(stay: Long, code: String? = null): JsonNode = doctor.mutate("decideDpcCoding", "hospitalizationId" to stay, "classificationCode" to code, select = DPC)
    fun confirm(stay: Long, code: String? = null): JsonNode = doctor.mutate("confirmDpcCoding", "hospitalizationId" to stay, "classificationCode" to code, select = DPC)
    fun switch(stay: Long, reason: String): JsonNode = doctor.mutate("switchDpcToFeeForService", "hospitalizationId" to stay, "reason" to reason, select = DPC)
    fun discharge(stay: Long, on: String? = null) {
        clerk.mutate("completeDischarge", "hospitalizationId" to stay, "dischargeDestination" to "家庭", "dischargedOn" to on, select = "hospitalization { id }")
        test.drainQueue()
    }

    fun JsonNode.codes() = this["candidates"].rows.map { it["classification"].text("code") }
    fun JsonNode.texts(name: String) = this[name].rows.map { it.asString() }
    /** 月、Ⅰ・Ⅱ・Ⅲの日数、点数、調整 */
    fun JsonNode.months() = this["monthlyAmounts"].rows.map { row -> listOf("yearMonth", "days1", "days2", "days3", "points", "adjustmentPoints").map(row::text) }
}
