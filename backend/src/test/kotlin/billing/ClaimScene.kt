package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import java.nio.charset.Charset
import kotlin.test.assertEquals
import tools.jackson.databind.JsonNode

const val CLAIM_FILE = "deadline file { id status storageKey fileName receiptCount totalPoints submittedAt resultMessage } problems { patient { patientNumber } isExcluded error { kind message } }"

/** 請求の場面。患者、保険、点数は、すべて架空。外来の初診は 100 点で、2026 年 6 月に診療する */
class ClaimScene(private val test: KuraseconTest, val scene: VisitScene = OutpatientScene(test)) {
    val clinic = scene.clinic
    val clerk: User = scene.clerk

    init {
        rename("架空病院")
    }

    /** 記録条件仕様の形の、架空の医療機関番号 */
    fun rename(name: String, code: String = "1319999999") = clerk.mutate("updateMedicalInstitution", "input" to test.institutionInput(code, name), select = "id")

    fun patient(name: String? = null, rate: Int = 3, birth: String = "1980-04-01", vararg insurance: Pair<String, Any?>): Long =
        (if (name == null) clinic.patient(birthDate = birth) else clinic.patient(name, birth)).also { clinic.insurance(it, rate, *insurance) }

    fun visit(patient: Long, day: String = "2026-06-15", before: (Long) -> Unit = {}): Long = scene.visit(patient, "${day}T10:00:00+09:00").also {
        before(it)
        scene.finish(it)
    }

    fun confirm(session: Long) = clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to scene.accounting(session)["accounting"].recordId, select = "difference")

    /** 病名があり、会計を確定した患者 */
    fun settled(patient: Long = patient(), day: String = "2026-06-15", before: (Long) -> Unit = {}): Long {
        scene.disease(patient)
        confirm(visit(patient, day, before))
        return patient
    }

    fun start(payer: String = "社会保険", month: String = "2026-07", purpose: String = "請求用", scope: String = "入外両方"): Long =
        clerk.mutate("startClaimFile", "claimMonth" to month, "payer" to payer, "purpose" to purpose, "scope" to scope, select = CLAIM_FILE)["file"].recordId
    fun show(file: Long): JsonNode = clerk.query("claimFile", "id" to file, select = CLAIM_FILE)
    fun make(payer: String = "社会保険", month: String = "2026-07", purpose: String = "請求用", scope: String = "入外両方"): JsonNode = start(payer, month, purpose, scope).let {
        test.drainQueue()
        show(it)
    }
    fun JsonNode.fileId() = this["file"].recordId
    fun JsonNode.status() = this["file"].text("status")
    fun JsonNode.kinds() = this["problems"].rows.map { it["patient"].text("patientNumber") to it["error"].text("kind") }

    fun content(view: JsonNode): String {
        val (status, bytes) = clerk.download(view["file"].text("storageKey")!!)
        assertEquals(200, status)
        return bytes.toString(Charset.forName("Shift_JIS"))
    }

    /** レコードごとの項目 */
    fun records(view: JsonNode): List<List<String>> = content(view).removeSuffix("\u001A").trim().split("\r\n").map { it.split(",") }
    fun List<List<String>>.of(kind: String) = filter { it[0] == kind }

    fun submit(file: Long): JsonNode = clerk.mutate("submitClaimFile", "id" to file, select = CLAIM_FILE)
    fun result(file: Long): JsonNode = clerk.mutate("confirmClaimFile", "id" to file, select = CLAIM_FILE)

    /** 作成し、7 月に提出して、受理された */
    fun accepted(payer: String = "社会保険"): JsonNode {
        val file = make(payer).fileId()
        test.at("2026-07-06T10:00")
        submit(file)
        return result(file)
    }

    fun receipts(month: String = "2026-07"): List<JsonNode> = clerk.mutate("openReceipts", "claimMonth" to month, select = RECEIPTS)["receipts"].rows.toList()
}
