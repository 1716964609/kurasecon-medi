package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 疾病、区分番号、点数、係数（1.2550）は、すべて架空のもの。規則は、保医発0318第4号（令和8年3月18日）に基づく。
 * https://kouseikyoku.mhlw.go.jp/tokaihokuriku/000456063.pdf
 */
class Uc063DpcCodingsTest : KuraseconTest() {
    private val main = "医療資源を最も投入"

    @Test
    fun `BR-277 UC-063 入院の途中で病棟が DPC の対象になると、その日から数える`(): Unit = with(DpcScene(this)) {
        val patient = clinic.patient()
        val plain = clinic.ward("架空の一般病棟")
        val stay = admit(patient, "2026-06-10", plain)
        disease(patient, "1", main)
        clinic.admin.mutate(
            "changeWard", "wardId" to plain, "effectiveFrom" to "2026-06-13", "input" to mapOf("name" to "架空の一般病棟", "wardType" to "一般", "isCommunityCare" to false, "isDpc" to true), select = "id",
        )
        assertEquals("2026-06-13" to "3", decide(stay).let { it.text("periodStart") to it["stage"].text("dayNumber") })
    }

    @Test
    fun `UC-063 病名の役割を示すと、分類、入院期間、1 日の点数が分かり、医師が決めて退院時に確定する`(): Unit = with(DpcScene(this)) {
        val patient = clinic.patient()
        val stay = admit(patient)
        disease(patient, "1", main)
        disease(patient, "2", "入院後発症疾患")
        treat(stay, "6", "5")
        val shown = show(stay)
        assertEquals(listOf<String?>("999999xx9902xx"), shown.codes())
        assertTrue(shown["coding"].isNull)
        assertEquals(setOf<String?>(main, "入院後発症疾患"), shown["diseases"].rows.map { it["disease"].text("dpcRole") }.toSet())
        val decided = decide(stay)
        assertEquals("暫定", decided["coding"].text("status"))
        assertEquals(listOf<String?>("1", "Ⅰ", "3001"), listOf("dayNumber", "period", "points").map(decided["stage"]::text))
        assertEquals(listOf("架空の検査") to listOf("架空の強い処置"), decided.texts("bundledTreatments") to decided.texts("feeForServiceTreatments"))
        doctor.refused("confirmDpcCoding", "hospitalizationId" to stay, select = DPC)
        at("2026-06-16T09:00")
        discharge(stay)
        assertEquals("確定", confirm(stay)["coding"].text("status"))
        assertEquals("確定", show(stay)["coding"].text("status"))
    }

    @Test
    fun `UC-063 事前条件 DPC の対象病棟にいない患者では、分類を決められない`(): Unit = with(DpcScene(this)) {
        val patient = clinic.patient()
        val stay = admit(patient, ward = clinic.ward("架空の療養病棟", "療養"))
        disease(patient, "1", main)
        assertContains(doctor.refused("decideDpcCoding", "hospitalizationId" to stay, select = DPC).reasons.single(), "対象病棟")
    }

    @Test
    fun `UC-063 A1 症状名と、定義表にない病名は、理由を知らせて選ばせない`(): Unit = with(DpcScene(this)) {
        val patient = clinic.patient()
        val stay = admit(patient)
        assertContains(show(stay).texts("obstacles").single(), "病名を示してください")
        val id = disease(patient, "3", main)
        assertEquals(listOf("症状名は選べません") to emptyList<String?>(), show(stay).let { it.texts("obstacles") to it.codes() })
        assertEquals(listOf("症状名は選べません"), doctor.refused("decideDpcCoding", "hospitalizationId" to stay, select = DPC).reasons)
        changeRole(id, "5", main)
        assertContains(show(stay).texts("obstacles").single(), "定義表にない")
        changeRole(id, "1", main)
        assertEquals("999999xx99000x", decide(stay)["classification"].text("code"))
    }

    @Test
    fun `UC-063 A2 病名の定義にない手術があると、疑義を示すが、医師は決められる`(): Unit = with(DpcScene(this)) {
        val patient = clinic.patient()
        val stay = admit(patient)
        disease(patient, "1", main)
        treat(stay, "8")
        val shown = show(stay)
        assertTrue(shown.texts("doubts").any { "架空の無関係な手術" in it && "定義にない" in it }, "${shown["doubts"]}")
        assertContains(shown.texts("doubts"), "手術をしていないか確かめてください")
        assertEquals("999999xx97xxxx", decide(stay)["classification"].text("code"))
        // 決めた後に治療が変わったときも知らせる
        treat(stay, "1")
        assertTrue(show(stay).texts("doubts").any { "候補にありません" in it })
    }

    @Test
    fun `UC-063 A3 同じ疾病で 7 日以内に再入院すると、入院していない日を除いて、続けて数える`(): Unit = with(DpcScene(this)) {
        val patient = clinic.patient()
        val first = admit(patient)
        disease(patient, "1", main)
        decide(first)
        at("2026-06-18T09:00") // 4 日間
        discharge(first)
        confirm(first)
        at("2026-06-25T09:00") // 退院の翌日から 7 日目
        val second = admit(patient, "2026-06-25")
        val decided = decide(second)
        assertEquals("true" to "2026-06-15", decided["coding"].text("isSameSeries") to decided.text("periodStart"))
        assertEquals("5", decided["stage"].text("dayNumber"))
        assertEquals(listOf(listOf<String?>("2026-06", "1", "0", "0", "3766", null)), decided.months())
    }

    @Test
    fun `UC-063 A3 8 日目の再入院と、別の疾病での再入院は、新しく数える`(): Unit = with(DpcScene(this)) {
        fun readmit(patient: Long, on: String, code: String): String? {
            at("2026-06-15T09:00")
            val first = admit(patient)
            val id = disease(patient, "1", main)
            decide(first)
            at("2026-06-18T09:00")
            discharge(first)
            confirm(first)
            at("${on}T09:00")
            changeRole(id, code, main)
            return decide(admit(patient, on))["stage"].text("dayNumber")
        }
        assertEquals("1", readmit(clinic.patient(), "2026-06-26", "1"))
        assertEquals("1", readmit(clinic.patient(), "2026-06-20", "2"), "先頭の 2 桁が違う")
        assertEquals("5", readmit(clinic.patient(), "2026-06-20", "6"), "先頭の 2 桁が同じ")
    }

    @Test
    fun `UC-063 A4 包括の対象外では、理由を示して出来高に切り替え、移植術は知らせる`(): Unit = with(DpcScene(this)) {
        val patient = clinic.patient()
        val stay = admit(patient)
        disease(patient, "1", main)
        treat(stay, "7")
        assertTrue(show(stay).texts("doubts").any { "臓器の移植術" in it && "04" in it })
        decide(stay)
        doctor.refused("switchDpcToFeeForService", "hospitalizationId" to stay, "reason" to "12", select = DPC)
        val switched = switch(stay, "04")
        assertEquals("臓器移植を受ける患者であるため", switched.text("feeForServiceReason"))
        assertTrue(switched["classification"].isNull)
        assertEquals("0", switched.months().single()[4])
        discharge(stay)
        assertEquals(listOf<String?>("確定", "04"), confirm(stay)["coding"].let { coding -> listOf("status", "feeForServiceReason").map(coding::text) })
    }

    @Test
    fun `BR-173 主治医だけが分類を決め、職員とほかの医師は疑義を見るだけである`(): Unit = with(DpcScene(this)) {
        val patient = clinic.patient()
        val stay = admit(patient)
        disease(patient, "1", main)
        for (user in listOf(clerk, clinic.staff(occupation = "診療情報管理士"), clinic.doctor())) {
            assertRule("BR-173", user.refused("decideDpcCoding", "hospitalizationId" to stay, select = DPC))
            assertRule("BR-173", user.refused("switchDpcToFeeForService", "hospitalizationId" to stay, "reason" to "03", select = DPC))
            assertEquals(listOf<String?>("999999xx99000x"), show(stay, user).codes())
        }
    }

    @Test
    fun `BR-174 病名、手術、処置、副傷病の順に決め、複数に当てはまればツリー図の下を選び、候補の外は選べない`(): Unit = with(DpcScene(this)) {
        fun codes(main: String, vararg treatments: String, comorbidity: String? = null, isSuspected: Boolean = false): List<String?> {
            val patient = clinic.patient()
            val stay = admit(patient)
            disease(patient, main, this@Uc063DpcCodingsTest.main)
            comorbidity?.let { disease(patient, it, "入院時併存症", isSuspected) }
            if (treatments.isNotEmpty()) treat(stay, *treatments)
            return show(stay).codes()
        }
        assertEquals(listOf<String?>("999999xx99000x"), codes("1"))
        assertEquals(listOf<String?>("999999xx9902xx"), codes("1", "4", "5"), "処置等は、番号の大きいほうが下にある")
        assertEquals(listOf<String?>("999999xx02xxxx"), codes("1", "2", "5"), "処置より先に手術を見る")
        assertEquals(listOf<String?>("999999xx01x1xx"), codes("1", "1", "2", "4"), "手術は、01 が最も下にある")
        assertEquals(listOf<String?>("999999xx01x0xx"), codes("1", "2", "3"), "並べて定義された手術は、両方を行ったときに当てはまる")
        assertEquals(listOf<String?>("999999xx99001x"), codes("1", comorbidity = "2"))
        assertEquals(listOf<String?>("999999xx99000x"), codes("1", comorbidity = "2", isSuspected = true), "疑い病名は、副傷病に数えない")
        // 重症度は、医師が判断する。点数の順には並べない
        val patient = clinic.patient()
        val stay = admit(patient)
        disease(patient, "4", main)
        assertEquals(listOf<String?>("777777xx99xxx0", "777777xx99xxx1"), show(stay).codes())
        assertEquals(listOf("重症度等"), show(stay)["candidates"].rows.first()["judgements"].rows.map { it.asString() })
        assertContains(doctor.refused("decideDpcCoding", "hospitalizationId" to stay, select = DPC).reasons.single(), "一つを選んで")
        assertRule("BR-174", doctor.refused("decideDpcCoding", "hospitalizationId" to stay, "classificationCode" to "999999xx01x1xx", select = DPC))
        assertEquals("777777xx99xxx1", decide(stay, "777777xx99xxx1")["classification"].text("code"))
    }

    @Test
    fun `BR-175 点数は入院日Ⅰ・Ⅱ・Ⅲで下がり、Ⅲを超えると出来高になる`(): Unit = with(DpcScene(this)) {
        val patient = clinic.patient()
        val stay = admit(patient)
        disease(patient, "1", main)
        decide(stay)
        fun stage(on: String) = at("${on}T09:00").let { show(stay)["stage"].let { listOf("dayNumber", "period", "points").map(it::text) } }
        assertEquals(listOf<String?>("5", "Ⅰ", "3001"), stage("2026-06-19"))
        assertEquals(listOf<String?>("6", "Ⅱ", "2000"), stage("2026-06-20"))
        assertEquals(listOf<String?>("30", "Ⅲ", "1500"), stage("2026-07-14"))
        assertEquals(listOf<String?>("31", "出来高", "0"), stage("2026-07-15"))
        at("2026-07-20T09:00")
        discharge(stay)
        val confirmed = confirm(stay)
        assertEquals("入院期間３を超えて入院しているため", confirmed.text("feeForServiceReason"))
        // 7 月は 17～30 日目だけ：14 日 × 1500 点 × 1.2550 = 26355
        assertEquals(listOf<String?>("2026-07", "0", "0", "14", "26355", null), confirmed.months().last())
    }

    @Test
    fun `BR-176 退院時に分類が変わると、前の月までの差額を退院月に計上する`(): Unit = with(DpcScene(this)) {
        val patient = clinic.patient()
        at("2026-06-29T09:00")
        val stay = admit(patient, "2026-06-29")
        disease(patient, "1", main)
        at("2026-06-30T09:00")
        assertEquals(listOf(listOf<String?>("2026-06", "2", "0", "0", "7533", null)), decide(stay).months())
        at("2026-07-02T09:00")
        treat(stay, "2")
        val changed = decide(stay)
        assertEquals(listOf<String?>("7533", "10040"), changed.months().map { it[4] }, "過ぎた月の点数は変えない")
        discharge(stay)
        // 6 月は 2 日 × 4000 点 × 1.2550 = 10040 点になるはずだったので、差額は 10040 - 7533 = 2507 点
        assertEquals(listOf(listOf<String?>("2026-06", "2", "0", "0", "7533", null), listOf("2026-07", "2", "0", "0", "10040", "2507")), confirm(stay).months())
        // 退院を取り消すと、暫定に戻り、調整もなくなる
        clerk.mutate("cancelDischarge", "hospitalizationId" to stay, select = "hospitalization { id }")
        drainQueue()
        val reopened = show(stay)
        assertEquals("暫定" to null, reopened["coding"].text("status") to reopened.months().last().last())
    }

    @Test
    fun `BR-176 退院時に出来高に変わると、前の月までの包括の点数を退院月に戻す`(): Unit = with(DpcScene(this)) {
        val patient = clinic.patient()
        at("2026-06-30T09:00")
        val stay = admit(patient, "2026-06-30")
        disease(patient, "1", main)
        decide(stay)
        at("2026-07-01T09:00")
        discharge(stay)
        switch(stay, "03")
        assertEquals(listOf(listOf<String?>("2026-06", "1", "0", "0", "3766", null), listOf("2026-07", "0", "0", "0", "0", "-3766")), confirm(stay).months())
    }

    @Test
    fun `BR-177 1 か月の点数の合計に係数を掛けてから、1 点未満を四捨五入する`(): Unit = with(DpcScene(this)) {
        val patient = clinic.patient()
        val stay = admit(patient)
        disease(patient, "1", main)
        // 3001 × 1.2550 = 3766.255。2 日分を先に合計すると 7532.51 になり、1 日ずつ丸めたとき（7532）と違う
        assertEquals("3766", decide(stay).months().single()[4])
        at("2026-06-16T09:00")
        discharge(stay)
        assertEquals("7533", confirm(stay).months().single()[4])
    }

    @Test
    fun `UC-063 ほかの医療機関の分類は見えない`(): Unit = with(DpcScene(this)) {
        val patient = clinic.patient()
        val stay = admit(patient)
        disease(patient, "1", main)
        decide(stay)
        val stranger = clinic("別の架空病院")
        assertEquals("NOT_FOUND", stranger.admin.refusedQuery("dpcCoding", "hospitalizationId" to stay, select = DPC).code)
        assertEquals("NOT_FOUND", stranger.doctor().refused("decideDpcCoding", "hospitalizationId" to stay, select = DPC).code)
    }
}
