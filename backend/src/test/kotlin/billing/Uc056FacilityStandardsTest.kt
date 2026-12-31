package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import tools.jackson.databind.JsonNode

/** 施設基準、基準値、様式は、すべて架空のもの */
class Uc056FacilityStandardsTest : KuraseconTest() {
    private val standardSelect = "id status submittedOn returnedReason acceptanceNumber acceptedOn validFrom validTo copyStorageKey"
    private val filingSelect = "standard { $standardSelect } formNumbers canSubmit criteria { criterion { id name } from to months shortage result { value } }"

    private inner class Scene {
        val clinic = clinic()
        val clerk = clinic.admin
        val ward = clinic.ward("架空の病棟")
        fun criterion(name: String = "架空の条件", threshold: String = "50", comparison: String = "以上", period: String = "直近３月", form: String = "架空様式1") = clerk.mutate(
            "registerFacilityCriterion", "input" to mapOf(
                "notation" to "架空加算", "name" to name, "formula" to "架空の率", "periodType" to period, "threshold" to threshold, "comparison" to comparison, "rounding" to "なし",
                "formNumber" to form, "effectiveFrom" to "2026-04-01",
            ), select = "id",
        ).recordId
        fun prepare(vararg more: Pair<String, Any?>): JsonNode =
            clerk.mutate("prepareFacilityFiling", "input" to mapOf("name" to "架空の加算", "notation" to "架空加算", "wardId" to ward) + more, select = filingSelect)
        fun filing(id: Long) = clerk.query("facilityFiling", "id" to id, select = filingSelect)
        fun enter(id: Long, criterionId: Long, value: String, month: String) = clerk.mutate(
            "enterCriterionResult", "facilityStandardId" to id, "facilityCriterionId" to criterionId, "yearMonth" to month, "numerator" to value, "denominator" to "100", select = "judgement",
        )
        fun submit(id: Long, on: String? = null) = clerk.mutate("submitFacilityFiling", "id" to id, "submittedOn" to on, select = standardSelect)
        fun accept(id: Long, on: String, number: String = "架空第1号") = clerk.mutate("acceptFacilityFiling", "id" to id, "acceptanceNumber" to number, "acceptedOn" to on, select = standardSelect)
        fun claimable(date: String, wardId: Long? = ward) = clerk.query("claimableNotations", "date" to date, "wardId" to wardId).rows.map { it.asString() }

        /** 条件を満たして、審査中にしたもの */
        fun submitted(on: String): Long {
            at("${on}T09:00")
            return prepare().get("standard").recordId.also { submit(it) }
        }
    }

    @Test
    fun `UC-056 様式と実績の期間を確かめて提出し、受理番号と受理日を入れると、開始日から算定できる`(): Unit = with(Scene()) {
        val criterion = criterion()
        val prepared = prepare()
        val id = prepared["standard"].recordId
        assertEquals("準備中", prepared["standard"].text("status"))
        assertEquals(listOf("架空様式1"), prepared["formNumbers"].rows.map { it.asString() })
        enter(id, criterion, "60", "2026-05")
        val ready = filing(id)
        assertEquals(listOf<String?>("2026-03-01", "2026-05-31", "3", null), ready["criteria"].rows.single().let { row -> listOf("from", "to", "months", "shortage").map(row::text) })
        assertEquals("true", ready.text("canSubmit"))
        val form = clerk.query("exportFacilityFiling", "id" to id).asString()
        for (part in listOf("\"架空の加算\"", "\"架空様式1\"", "\"2026-03-01\",\"2026-05-31\",\"60\",\"100\",\"60\",\"50\",\"以上\"")) assertContains(form, part)
        val submitted = submit(id)
        assertEquals("審査中" to "2026-06-15", submitted.text("status") to submitted.text("submittedOn"))
        assertEquals(emptyList(), claimable("2026-07-01"), "受理番号を得るまでは算定できない")
        at("2026-06-26T09:00")
        clerk.refused("acceptFacilityFiling", "id" to id, "acceptanceNumber" to " ", "acceptedOn" to "2026-06-25", select = "id")
        clerk.refused("acceptFacilityFiling", "id" to id, "acceptanceNumber" to "架空", "acceptedOn" to "2026-06-14", select = "id")
        val accepted = accept(id, "2026-06-25")
        assertEquals(listOf<String?>("受理", "架空第1号", "2026-06-25", "2026-07-01"), listOf("status", "acceptanceNumber", "acceptedOn", "validFrom").map(accepted::text))
        assertEquals(emptyList<String>() to listOf("架空加算"), claimable("2026-06-30") to claimable("2026-07-01"))
        assertEquals(emptyList(), claimable("2026-07-01", null), "病棟の届出は、ほかの病棟や外来では使えない")
        clinic.staff().refused("submitFacilityFiling", "id" to id, select = "id")
    }

    @Test
    fun `UC-056 A1 辞退すると、最後の日の後は算定できず、それまでの日は算定できるまま残る`(): Unit = with(Scene()) {
        val id = submitted("2026-06-01")
        accept(id, "2026-06-01")
        val withdrawn = clerk.mutate("withdrawFacilityStandard", "id" to id, "lastDay" to "2026-06-30", select = standardSelect)
        assertEquals("辞退" to "2026-06-30", withdrawn.text("status") to withdrawn.text("validTo"))
        assertEquals(listOf("架空加算") to emptyList<String>(), claimable("2026-06-30") to claimable("2026-07-01"))
        clerk.refused("withdrawFacilityStandard", "id" to id, "lastDay" to "2026-06-30", select = "id")
        prepare()
    }

    @Test
    fun `UC-056 A2 実績が基準に達していないと、不足分を示し、提出させない`(): Unit = with(Scene()) {
        val rate = criterion("架空の率の条件")
        val days = criterion("架空の日数の条件", "20", "以下")
        val id = prepare()["standard"].recordId
        assertRule("BR-144", clerk.refused("submitFacilityFiling", "id" to id, select = "id"))
        enter(id, rate, "45", "2026-05")
        enter(id, days, "23", "2026-05")
        val reasons = clerk.refused("submitFacilityFiling", "id" to id, select = "id").reasons
        assertEquals(2, reasons.size)
        assertContains(reasons[0], "5 足りません")
        assertContains(reasons[1], "3 超えています")
        assertEquals("false" to "準備中", filing(id).let { it.text("canSubmit") to it["standard"].text("status") })
    }

    @Test
    fun `UC-056 A3 補正または不受理になると、理由を残して準備中に戻り、直して出し直せる`(): Unit = with(Scene()) {
        val id = submitted("2026-06-10")
        clerk.refused("returnFacilityFiling", "id" to id, "reason" to " ", select = "id")
        val returned = clerk.mutate("returnFacilityFiling", "id" to id, "reason" to "架空の書類の不足", select = standardSelect)
        assertEquals(listOf<String?>("準備中", "架空の書類の不足", null), listOf("status", "returnedReason", "submittedOn").map(returned::text))
        clerk.refused("acceptFacilityFiling", "id" to id, "acceptanceNumber" to "架空", "acceptedOn" to "2026-06-10", select = "id")
        assertEquals(emptyList(), claimable("2026-08-01"))
        assertEquals("審査中", submit(id).text("status"))
        clerk.refused("prepareFacilityFiling", "input" to mapOf("name" to "架空の加算", "notation" to "架空加算", "wardId" to ward), select = "canSubmit")
    }

    @Test
    fun `BR-142 月末までの受理は翌月 1 日から、最初の開庁日の受理は当月 1 日から算定する`(): Unit = with(Scene()) {
        // 2026-08-01 は土曜日。2027-01-01～03 は年始。2027-05-01 は土曜日で、3～5 日は祝日
        for ((acceptedOn, start) in listOf(
            "2026-07-01" to "2026-07-01", "2026-07-02" to "2026-08-01", "2026-07-31" to "2026-08-01", "2026-08-03" to "2026-08-01", "2026-08-04" to "2026-09-01",
            "2027-01-04" to "2027-01-01", "2027-05-06" to "2027-05-01", "2027-05-07" to "2027-06-01",
        )) {
            val id = submitted(acceptedOn)
            assertEquals(start, accept(id, acceptedOn).text("validFrom"), "$acceptedOn の受理")
            clerk.mutate("withdrawFacilityStandard", "id" to id, "lastDay" to start, select = "id")
        }
    }

    @Test
    fun `BR-143 一つを届け出れば、同じグループのほかの区分も算定できる`(): Unit = with(Scene()) {
        at("2026-06-01T09:00")
        val id = prepare("coveredNotations" to listOf("架空加算２", "架空加算３"))["standard"].recordId
        submit(id)
        accept(id, "2026-06-01")
        assertEquals(listOf("架空加算", "架空加算２", "架空加算３"), claimable("2026-06-01"))
    }

    @Test
    fun `BR-144 必要な月数の実績は基準ごとに違い、病棟を開いてからの月が足りなければ提出できない`(): Unit = with(Scene()) {
        val periods = listOf("直近１月" to 1, "直近３月" to 3, "直近４月" to 4, "直近６月" to 6, "直近１年" to 12)
        for ((period, _) in periods) criterion("架空の$period", period = period)
        val young = clinic.ward("架空の新しい病棟", more = arrayOf("validFrom" to "2026-03-01"))
        val prepared = prepare("wardId" to young)
        assertEquals(periods.map { it.second }, prepared["criteria"].rows.map { it["months"].asInt() })
        val id = prepared["standard"].recordId
        for (row in prepared["criteria"].rows) enter(id, row["criterion"].recordId, "60", "2026-05")
        assertEquals(listOf(true, true, false, false, false), filing(id)["criteria"].rows.map { it["shortage"].isNull })
        assertRule("BR-144", clerk.refused("submitFacilityFiling", "id" to id, select = "id"))
    }

    @Test
    fun `BR-145 届出書と添付資料の写しを保存し、適時調査のときに開ける`(): Unit = with(Scene()) {
        val id = submitted("2026-06-15")
        val content = "架空の届出書".toByteArray()
        val key = clerk.upload(content, "application/pdf").second.text("key")!!
        assertEquals(key, clerk.mutate("saveFacilityFilingCopy", "id" to id, "storageKey" to key, select = standardSelect).text("copyStorageKey"))
        assertEquals("架空の届出書", clerk.download(key).second.decodeToString())
        val stranger = clinic("別の架空病院").admin
        assertEquals(404, stranger.download(key).first)
    }

    @Test
    fun `UC-056 算定を止める期間を登録すると、その月だけ算定できない`(): Unit = with(Scene()) {
        val id = submitted("2026-06-01")
        accept(id, "2026-06-01")
        fun suspend(from: String?, to: String?) = arrayOf<Pair<String, Any?>>("id" to id, "from" to from, "to" to to)
        clerk.mutate("suspendFacilityStandard", *suspend("2026-08", "2026-09"), select = "id")
        assertEquals(listOf(1, 0, 0, 1), listOf("2026-07-31", "2026-08-01", "2026-09-30", "2026-10-01").map { claimable(it).size })
        clerk.refused("suspendFacilityStandard", *suspend("2026-08", "2026-07"), select = "id")
        clerk.mutate("suspendFacilityStandard", *suspend(null, null), select = "id")
        assertEquals(1, claimable("2026-08-01").size)
    }

    @Test
    fun `UC-056 変更の届出は、受理番号を入れると、届け出た月から決まった日のまま始まる`(): Unit = with(Scene()) {
        val id = submitted("2026-06-01")
        accept(id, "2026-06-01")
        at("2026-07-10T09:00")
        val replacement = clerk.mutate(
            "submitFacilityChange", "facilityStandardId" to id, "yearMonth" to "2026-06", "submittedOn" to "2026-07-10", "replacement" to mapOf("name" to "架空の低い加算", "notation" to "架空加算２"),
            select = "replacement { id }",
        )["replacement"].recordId
        at("2026-08-20T09:00")
        assertEquals("2026-08-01", accept(replacement, "2026-08-19", "架空第2号").text("validFrom"))
        assertEquals(listOf("架空加算") to listOf("架空加算２"), claimable("2026-07-31") to claimable("2026-08-01"))
    }

    @Test
    fun `UC-056 ほかの医療機関の届出は見えず、受理もできない`(): Unit = with(Scene()) {
        val id = submitted("2026-06-15")
        val stranger = clinic("別の架空病院").admin
        assertEquals(0, stranger.query("facilityStandards", select = "id").size())
        stranger.refusedQuery("facilityFiling", "id" to id, select = "canSubmit")
        stranger.refused("acceptFacilityFiling", "id" to id, "acceptanceNumber" to "架空", "acceptedOn" to "2026-06-15", select = "id")
    }
}
