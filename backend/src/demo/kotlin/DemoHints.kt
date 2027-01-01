package com.sunlightjetrans.kurasecon.medi.demo

import java.time.LocalDate

/** 手がかりの場面で使う外来。[session] は今日の受付 */
internal data class HintVisit(val doctor: DemoApi, val patient: Long, val session: Long)

/** 算定ナビ（UC-090）の確認の例 1、4、5、7 が出る、今日の診察。病名は架空で、項目と条件は告示と通知のもの */
internal class DemoHints(private val clerk: DemoApi, private val today: LocalDate, private val drainQueue: () -> Unit) {
    /** 例 1 と 4：腫瘍マーカーの検査をしたが、治療計画の要点を書いていない。月 1 回までの検査（BNP）は、今月の 1 回目が確定した会計に入っている。[earlier] は、その 1 回目の受付 */
    fun plan(visit: HintVisit, earlier: Long) {
        disease(visit, DemoMasters.TUMOR, today.withDayOfMonth(1))
        disease(visit, DemoMasters.HEART_FAILURE, today.withDayOfMonth(1), isMain = false)
        val past = visit.copy(session = earlier)
        write(past, "S: 架空の経過の確認\nO: 架空の所見\nP: 次は、腫瘍マーカーを調べる")
        request(past, DemoMasters.MONTHLY_TEST)
        visit.doctor.mutate("finishConsultation", "sessionId" to earlier, select = "session { id }")
        drainQueue()
        val accounting = clerk.query("sessionAccounting", "sessionId" to earlier, select = "accounting { id }")["accounting"].recordId
        clerk.mutate("confirmSessionAccounting", "sessionAccountingId" to accounting, select = "difference")
        drainQueue()
        write(visit, "S: 架空の体のだるさがある\nO: 腫瘍マーカーを調べた")
        request(visit, DemoMasters.TUMOR_MARKER, DemoMasters.MONTHLY_TEST)
        refresh(visit)
    }

    /** 例 5：療養計画書を渡したと書いてあるが、管理料が入っていない。[first] は、先月の初診の受付 */
    fun omission(visit: HintVisit, first: Long) {
        disease(visit, DemoMasters.HYPERTENSION, today.minusMonths(1))
        write(visit.copy(session = first), "S: 架空の頭痛がある\nO: 血圧 150/90\nP: 来月もう一度測る")
        visit.doctor.mutate("finishConsultation", "sessionId" to first, select = "session { id }")
        drainQueue()
        write(visit, "S: 架空の頭痛はない\nO: 血圧 140/85\nP: 療養計画書を渡して説明した")
        refresh(visit)
    }

    /** 例 7：検査に対応する傷病名がない */
    fun withoutDisease(visit: HintVisit) {
        write(visit, "S: 架空の息切れがある\nO: 血液を調べる")
        request(visit, DemoMasters.HEART_TEST)
        refresh(visit)
    }

    private fun disease(visit: HintVisit, code: String, from: LocalDate, isMain: Boolean = true) = visit.doctor.mutate(
        "registerPatientDisease", "patientId" to visit.patient,
        "input" to mapOf("diseaseCode" to code, "isMain" to isMain, "scope" to "外来", "startDate" to from), select = "disease { id }",
    )

    private fun write(visit: HintVisit, content: String) {
        visit.doctor.mutate("openOutpatientRecord", "sessionId" to visit.session, select = "isEditable")
        visit.doctor.mutate("saveOutpatientRecord", "sessionId" to visit.session, "input" to mapOf("content" to content), select = "id")
    }

    private fun request(visit: HintVisit, vararg codes: String) = visit.doctor.mutate(
        "requestAccounting", "header" to mapOf("sessionId" to visit.session, "acceptsWarnings" to true), "input" to mapOf("items" to codes.map { mapOf("procedureCode" to it) }), select = "order { id }",
    )

    private fun refresh(visit: HintVisit) = visit.doctor.mutate("refreshCalculationHints", "sessionId" to visit.session, select = "isAvailable")
}
