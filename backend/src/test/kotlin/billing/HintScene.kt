package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters.disease
import com.sunlightjetrans.kurasecon.medi.Masters.procedure
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import tools.jackson.databind.JsonNode

const val HINT = "hint { id kind severity message source status answer responsibleRole hintKey procedureCode serviceDate lastServiceDate } itemName patient { id } answeredByName canAnswer"
const val PLAN = "検査の結果と治療計画の要点"

/**
 * 算定ナビの確認の例（算定ナビの文書の UC-090）を出せる、外来の場面。項目の名前と点数は架空で、条件の形だけを通知に合わせる。
 * 21 腫瘍マーカー、22 その管理料、23 月 1 回までの検査、24 療養計画書の要る管理料、25 傷病名の要る検査、26 と 27 注射と照射の記載
 */
class HintScene(private val test: KuraseconTest, startedOn: String? = "2026-04-01", moreRules: (Long) -> List<Map<String, Any?>> = { emptyList() }) : OutpatientScene(
    test, hasOrderCosts = true,
    extraProcedures = listOf(
        procedure("21", "架空の腫瘍マーカー検査", 100, "600"), procedure("22", "架空の腫瘍の管理料", 300, "130"), procedure("23", "架空の月 1 回の検査", 80, "600"), procedure("24", "架空の生活習慣病の管理料", 400, "130"),
        procedure("25", "架空の貧血の検査", 60, "600"), procedure("26", "架空の注射の管理料", 20, "130"), procedure("27", "架空の撮影の管理料", 20, "130"),
    ),
    extraDiseases = listOf(disease("11", "架空の悪性腫瘍"), disease("12", "架空の高血圧症"), disease("13", "架空の貧血")),
    prepare = { clerk, revision ->
        fun add(rule: Map<String, Any?>, vararg requirement: Pair<String, Any?>) {
            val id = clerk.mutate("registerCalculationRule", "input" to rule, select = "id").recordId
            if (requirement.isEmpty()) return
            val input = mapOf<String, Any?>("calculationRuleId" to id, "role" to "必要な記載", "recordKind" to "診療録", "responsibleRole" to "医師", "source" to "架空の通知 第3")
            clerk.mutate("saveRecordRequirement", "input" to input + requirement, select = "id")
        }
        val record = "needsRecord" to true
        add(rule(revision, "22", "加算", "requirement" to "実施=21\n病名=架空の悪性腫瘍", record), "name" to PLAN, "keywords" to "治療計画\n治療方針")
        add(rule(revision, "23", "算定回数", "unit" to "月", "maxCount" to 1))
        add(
            rule(revision, "24", "加算", "requirement" to "病名=架空の高血圧症\n記録=療養計画書\n許可病床数<=199"),
            "role" to "行ったことを示す語句", "name" to "療養計画書", "keywords" to "療養計画書",
        )
        add(rule(revision, "25", "病名", "requirement" to "病名=架空の貧血"))
        add(rule(revision, "26", "加算", "requirement" to "実施=注射", record), "name" to "注射の理由", "keywords" to "注射の理由")
        add(rule(revision, "27", "加算", "requirement" to "実施=照射", record), "name" to "撮影の目的", "keywords" to "撮影の目的")
        moreRules(revision).forEach { add(it) }
    },
) {
    init {
        startHints(startedOn)
    }

    fun startHints(on: String?) = clerk.mutate("updateMedicalInstitution", "input" to test.institutionInput("991", "架空病院") + ("hintStartedOn" to on), select = "id hintStartedOn")

    fun write(session: Long, content: String, user: User = doctor) = user.mutate("saveOutpatientRecord", "sessionId" to session, "input" to mapOf("content" to content), select = "id")
    fun refresh(session: Long, user: User = doctor): JsonNode = user.mutate("refreshCalculationHints", "sessionId" to session, select = "isEnabled isAvailable hints { $HINT }")
    fun hints(session: Long, user: User = doctor) = refresh(session, user).also { check(it["isAvailable"].asBoolean()) { "試算に失敗した" } }["hints"].rows
    fun answer(hint: JsonNode, answer: String, user: User = doctor) = user.mutate("answerCalculationHint", "id" to hint["hint"].recordId, "answer" to answer, select = HINT)

    fun List<JsonNode>.open() = filter { it["hint"].text("status") == "表示中" }
    fun List<JsonNode>.messages() = open().map { it["hint"].text("message")!! }
    fun JsonNode.of(field: String) = this["hint"].text(field)

    /** 例 1 の診療：悪性腫瘍の患者に、腫瘍マーカーの検査をした */
    fun tumorVisit(patient: Long = clinic.patient(), at: String = "2026-06-15T10:00:00+09:00"): Long {
        disease(patient, "11")
        return visit(patient, at).also { request(it, mapOf("procedureCode" to "21")) }
    }
}
