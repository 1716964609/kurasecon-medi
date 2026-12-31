package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** UC-091：入院中の手がかりに対応する */
class Uc091InpatientHintsTest : KuraseconTest() {
    private fun scene(block: InpatientHintScene.() -> Unit) = InpatientHintScene(this).block()
    private fun InpatientHintScene.state(stay: Long) = hint(stay).let { listOf(it.text("status"), it.text("serviceDate"), it.text("lastServiceDate")) }

    @Test
    fun `UC-091 BR-413 前日の記録、評価、傷病名の不足を、書く職種ごとに示す`() = scene {
        val stay = imported("6", "16", "7", ward = clinic.ward("架空の療養病棟", "療養"))
        assertEquals(setOf("処置の結果が、看護記録に見つかりません", "医療区分とADL 区分の評価が見つかりません。評価した結果があれば記録してください"), open(nurse).map { it["hint"].text("message") }.toSet())
        assertEquals(listOf("訓練の内容が、リハビリ記録に見つかりません"), open(therapist).map { it["hint"].text("message") })
        val disease = open(doctor).single()
        assertEquals(listOf("請求できないおそれ", "架空の検査", "2026-06-15"), listOf(disease["hint"].text("kind"), disease.text("itemName"), disease["hint"].text("serviceDate")))
        assertTrue(open(nurse).all { !it["hint"].text("source").isNullOrBlank() })
        // 入院料が算定されていないことや、回数の問題は、会計の問題の報告にだけ示す
        assertEquals(4, all(stay).size)
    }

    @Test
    fun `UC-091 手順 4 職種を省くと自分の職種、医師なら担当する患者、病棟でも絞れる`() = scene {
        imported("6", "7")
        val other = clinic.doctor()
        assertEquals(1, open(doctor).size)
        assertEquals(0, open(other).size)
        assertEquals(1, open(other, "responsibleRole" to "医師").size)
        assertEquals(1, open(nurse, "wardId" to base.ward).size)
        assertEquals(0, open(nurse, "wardId" to clinic.ward("架空の別の病棟")).size)
        assertEquals(0, open(clerk).size)
        assertEquals(1, open(clerk, "responsibleRole" to "看護師").size)
    }

    @Test
    fun `UC-091 BR-415 BR-416 後から書き足すと解消し、カレンダーの項目は増えない`() = scene {
        val stay = imported("6")
        val before = base.calendar(stay)["rows"].toString()
        val key = hint(stay).text("hintKey")
        assertTrue(reports(stay).any { it.text("hintKey") == key })
        // 書いた日の記録は、前日の分に数えない
        write(stay, "看護", "処置の結果は良好", on = "2026-06-16")
        assertEquals("表示中", hint(stay).text("status"))
        write(stay, "看護", "処置の結果は良好")
        assertEquals("解消", hint(stay).text("status"))
        assertTrue(reports(stay).none { it.text("hintKey") == key })
        assertEquals(before, base.calendar(stay)["rows"].toString())
        assertEquals(0, open(nurse).size)
    }

    @Test
    fun `UC-091 手順 7 傷病名を登録すると解消する`() = scene {
        val patient = clinic.patient()
        val stay = imported("7", patient = patient)
        disease(patient)
        assertEquals("解消", hint(stay).text("status"))
    }

    @Test
    fun `UC-091 手順 7 解消した後に記録を消すと、もう一度示す`() = scene {
        val treated = imported("6")
        val record = write(treated, "看護", "処置の結果は良好")
        assertEquals("解消", hint(treated).text("status"))
        nurse.mutate("deleteInpatientRecord", "id" to record, select = "record { id }")
        drainQueue()
        assertEquals("表示中", hint(treated).text("status"))
    }

    @Test
    fun `UC-091 評価を記録すると、評価の手がかりが解消する`() = scene {
        val patient = clinic.patient()
        val stay = imported("6", patient = patient, ward = clinic.ward("架空の療養病棟", "療養"))
        fun evaluation() = all(stay).map { it["hint"] }.single { it.text("message")!!.contains("評価") }
        assertEquals("表示中", evaluation().text("status"))
        // 16 日の評価は、15 日の分には使わない
        base.evaluate(patient, medical = 3, adl = 2)
        drainQueue()
        assertEquals("表示中", evaluation().text("status"))
        base.evaluate(patient, medical = 3, adl = 2, at = "2026-06-15T17:00:00+09:00")
        drainQueue()
        assertEquals("解消", evaluation().text("status"))
    }

    @Test
    fun `UC-091 A1 BR-431 見送ると一覧から消え、「行っていない」は問題の報告に並ぶ`() = scene {
        val stay = imported("6")
        val id = hint(stay).recordId
        assertEquals("FORBIDDEN", doctor.refused("answerCalculationHint", "id" to id, "answer" to "行っていない", select = HINT).code)
        val answered = answer(id, "行っていない")
        assertEquals(listOf("見送り", "行っていない"), listOf(answered["hint"].text("status"), answered["hint"].text("answer")))
        assertEquals(0, open(nurse).size)
        assertTrue(reports(stay).any { it.text("message") == "「架空の処置」：看護師が『行っていない』と答えました（BR-431）" })
        assertEquals("CONFLICT", nurse.refused("answerCalculationHint", "id" to id, "answer" to "書いてある", select = HINT).code)
    }

    @Test
    fun `UC-091 A1 BR-431 答えは、答えたときに示していた日だけに当てはまる`() = scene {
        val stay = imported("6")
        answer(hint(stay).recordId, "行っていない")
        base.treat(stay, "6", on = "2026-06-16")
        base.night("2026-06-17")
        assertEquals(listOf("見送り", "2026-06-15", null), state(stay))
        val answered = reports(stay).filter { it.text("message")!!.contains("行っていない") }
        assertEquals(listOf("2026-06-15"), answered.map { it.text("serviceDate") })
        assertTrue(reports(stay).any { it.text("serviceDate") == "2026-06-16" && it.text("message")!!.contains("処置の結果が、看護記録に見つかりません") })
    }

    @Test
    fun `UC-091 A2 自分の職種で答えられないものを、別の職種に渡す`() = scene {
        val stay = imported("6")
        val id = hint(stay).recordId
        assertEquals("FORBIDDEN", clerk.refused("reassignCalculationHint", "id" to id, "responsibleRole" to "医師", select = HINT).code)
        assertContains(nurse.refused("reassignCalculationHint", "id" to id, "responsibleRole" to "看護師", select = HINT).reasons.single(), "もう看護師に")
        val moved = nurse.mutate("reassignCalculationHint", "id" to id, "responsibleRole" to "医師", select = HINT)
        assertEquals(listOf("医師", "false"), listOf(moved["hint"].text("responsibleRole"), moved.text("canAnswer")))
        assertEquals(0, open(nurse).size)
        assertEquals("true", open(doctor).single().text("canAnswer"))
        // 取り込み直しても、渡した先は変わらない
        base.import(stay, "2026-06-15", "2026-06-15")
        assertEquals("医師", hint(stay).text("responsibleRole"))
    }

    @Test
    fun `UC-091 A3 同じ不足が続くと、日付だけを足し、すべての日を補うまで残る`() = scene {
        val stay = imported("6")
        base.treat(stay, "6", on = "2026-06-16")
        base.night("2026-06-17")
        at("2026-06-17T09:00")
        assertEquals(listOf("表示中", "2026-06-15", "2026-06-16"), state(stay))
        write(stay, "看護", "処置の結果は良好", on = "2026-06-16")
        assertEquals("表示中", hint(stay).text("status"))
        write(stay, "看護", "処置の結果は良好", on = "2026-06-15")
        assertEquals("解消", hint(stay).text("status"))
        // 解消した後の日にまた足りなければ、その日から数え直す
        base.treat(stay, "6", on = "2026-06-17")
        base.night("2026-06-18")
        assertEquals(listOf("表示中", "2026-06-17", null), state(stay))
    }

    @Test
    fun `BR-414 入院料に包括される項目の不足は示さない`() = scene {
        val stay = imported("7", ward = clinic.ward("架空の地域包括ケア病棟", "地域包括ケア"))
        assertEquals(0, all(stay).size)
    }

    @Test
    fun `UC-091 まだ終わっていない日を手動で取り込んでも、手がかりにしない`() = scene {
        val stay = base.admit(clinic.patient())
        base.treat(stay, "6", on = "2026-06-15")
        at("2026-06-15T18:00")
        base.import(stay, "2026-06-15", "2026-06-15")
        assertEquals(0, all(stay).size)
        base.night("2026-06-16")
        assertEquals(1, all(stay).size)
    }

    @Test
    fun `UC-091 カレンダーをロックした月の手がかりは、一覧に出さない`() = scene {
        val stay = imported("6")
        clerk.mutate("lockCostCalendar", "id" to base.calendarId(stay), select = "id")
        assertEquals(0, open(nurse).size)
        write(stay, "看護", "処置の結果は良好")
        assertEquals("表示中", hint(stay).text("status"))
    }

    @Test
    fun `NFR-056 UC-091 使い始める日より前の分と、使っていない医療機関では、何も変わらない`() {
        val scene = InpatientHintScene(this, startedOn = "2026-06-16")
        val stay = scene.imported("6")
        assertEquals(0, scene.all(stay).size)
        assertTrue(scene.reports(stay).none { it.text("hintKey") != null })
        scene.base.treat(stay, "6", on = "2026-06-16")
        scene.base.night("2026-06-17")
        assertEquals(1, scene.open(scene.nurse).size)
        val id = scene.hint(stay).recordId
        scene.start(null)
        assertEquals(0, scene.open(scene.nurse).size)
        assertContains(scene.nurse.refused("reassignCalculationHint", "id" to id, "responsibleRole" to "医師", select = HINT).reasons.single(), "使っていません")
    }

    @Test
    fun `NFR-011 UC-091 ほかの医療機関の手がかりは見えず、渡せない`() = scene {
        val id = hint(imported("6")).recordId
        val stranger = clinic("別の架空病院").also { it.admin.mutate("updateMedicalInstitution", "input" to institutionInput("992", "別の架空病院") + ("hintStartedOn" to "2026-04-01"), select = "id") }
        val nurse = stranger.staff(occupation = "看護師")
        assertEquals(0, open(nurse).size)
        assertEquals("NOT_FOUND", nurse.refused("reassignCalculationHint", "id" to id, "responsibleRole" to "医師", select = HINT).code)
    }
}
