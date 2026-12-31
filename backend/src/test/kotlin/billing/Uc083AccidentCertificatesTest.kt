package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.karte.Accidents
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

const val CERTIFICATE = "certificate { id version replacesId periodStart periodEnd treatmentStartedOn course initialConsciousness inpatientDays outpatientActualDays outpatientFrom outpatientTo outcome status confirmedAt patientFileId doctorId } " +
    "diseases { patientDiseaseId displayName startedOn } doctorName"
const val CERTIFICATE_DRAFT = "certificate { id periodStart periodEnd treatmentStartedOn course initialConsciousness inpatientDays outpatientActualDays outcome } diseases { patientDiseaseId displayName } " +
    "existing { certificate { id status } } previous { certificate { id } } recorded { inpatientDays outpatientActualDays outpatientDates }"

/** 診断書を書く場面。内容はすべて架空 */
class Certificates(val base: LiabilityScene) {
    val doctor: User = base.scene.doctor

    fun disease(patient: Long = base.patient, accident: Long? = base.accident, code: String = "1"): Long = doctor.mutate(
        "registerPatientDisease", "patientId" to patient, "input" to mapOf("diseaseCode" to code, "scope" to "外来", "startDate" to "2026-06-15", "trafficAccidentId" to accident), select = "disease { id }",
    )["disease"].recordId

    /** 事故の分がある受診 */
    fun treated(at: String): Long = with(base) { visit(at).also { add(it, fee("R02")) } }

    fun input(disease: Long, outpatientDays: Int, from: String = "2026-06-15", to: String = "2026-06-30", vararg more: Pair<String, Any?>) = mapOf<String, Any?>(
        "periodStart" to from, "periodEnd" to to, "treatmentStartedOn" to "2026-06-15", "patientDiseaseIds" to listOf(disease), "course" to "架空の経過", "outcome" to "継続", "inpatientDays" to 0, "outpatientActualDays" to outpatientDays,
    ) + more

    fun prepare(from: String = "2026-06-01", to: String = "2026-06-30") = doctor.query("prepareAccidentCertificate", "accidentId" to base.accident, "from" to from, "to" to to, select = CERTIFICATE_DRAFT)
    fun save(input: Map<String, Any?>, id: Long? = null, user: User = doctor): JsonNode = user.mutate("saveAccidentCertificate", "accidentId" to base.accident, "input" to input, "id" to id, select = CERTIFICATE)
    fun confirm(id: Long, user: User = doctor): JsonNode = user.mutate("confirmAccidentCertificate", "id" to id, select = CERTIFICATE)
    fun JsonNode.certificateId() = this["certificate"].recordId
}

class Uc083AccidentCertificatesTest : KuraseconTest() {
    @BeforeTest
    fun clock() = at("2026-06-30T10:00")

    private fun scene(block: Certificates.() -> Unit) = Certificates(LiabilityScene(this)).block()

    @Test
    fun `UC-083 BR-331 傷病名、治療の開始日、記録から数えた日数を入れた下書きを作り、医師が確定して PDF を残す`() = scene {
        val disease = disease()
        disease(accident = null, code = "2")
        treated("2026-06-15T10:00:00+09:00")
        treated("2026-06-20T10:00:00+09:00")
        // 事故の分がない受診は数えない
        base.visit("2026-06-22T10:00:00+09:00")
        val draft = prepare()
        assertEquals(listOf<String?>("2026-06-15", "2026-06-30", "2026-06-15", "", "なし", "継続"), listOf("periodStart", "periodEnd", "treatmentStartedOn", "course", "initialConsciousness", "outcome").map { draft["certificate"].text(it) })
        assertEquals(listOf(0, 2), listOf(draft["recorded"]["inpatientDays"].asInt(), draft["recorded"]["outpatientActualDays"].asInt()))
        assertEquals(listOf(disease), draft["diseases"].rows.map { it["patientDiseaseId"].asLong() }, "事故にひも付いた傷病名だけを載せる")
        val saved = save(input(disease, 2))
        assertEquals("下書き", saved["certificate"].text("status"))
        val confirmed = confirm(saved.certificateId())
        assertEquals(listOf<String?>("確定", "2026-06-15", "2026-06-20"), listOf("status", "outpatientFrom", "outpatientTo").map { confirmed["certificate"].text(it) })
        val key = doctor.query("accidentCertificate", "id" to saved.certificateId(), select = "storageKey institutionName patientName")
        assertTrue(doctor.download(key.text("storageKey")!!).second.toString(Charsets.US_ASCII).startsWith("%PDF-1.4"))
        assertContains(base.clerk.query("patientFiles", "patientId" to base.patient, select = "title").rows.map { it.text("title")!! }.joinToString(), "自賠責の診断書 2026-06")
        val shown = base.clerk.query("patientTrafficAccidents", "patientId" to base.patient, select = "certificates { $CERTIFICATE }").rows.single()["certificates"].rows.single()
        assertEquals(confirmed, shown)
    }

    @Test
    fun `UC-083 A3 BR-331 日数が記録と合わないと、合わない日を示して確定させない`() = scene {
        val disease = disease()
        treated("2026-06-15T10:00:00+09:00")
        treated("2026-06-20T10:00:00+09:00")
        val id = save(input(disease, 3)).certificateId()
        val refusal = doctor.refused("confirmAccidentCertificate", "id" to id, select = CERTIFICATE)
        assertRule("BR-331", refusal)
        assertContains(refusal.reasons.single(), "2026-06-15、2026-06-20")
        val blank = save(input(disease, 2, more = arrayOf("course" to "")), id).certificateId()
        assertContains(doctor.refused("confirmAccidentCertificate", "id" to blank, select = CERTIFICATE).reasons.single(), "症状の経過")
        save(input(disease, 2), id)
        assertEquals("確定", confirm(id)["certificate"].text("status"))
    }

    @Test
    fun `BR-331 入院は、入院した日と退院した日をそれぞれ 1 日と数える`() = scene {
        at("2026-06-16T10:00")
        val stay = base.clinic.admit(base.patient, doctor, "2026-06-16")
        base.clerk.mutate("setHospitalizationInsurance", "hospitalizationId" to stay, "insuranceCombinationId" to base.combination, "startDate" to "2026-06-16", select = "hospitalization { id }")
        at("2026-06-18T10:00")
        assertEquals(3, prepare()["recorded"]["inpatientDays"].asInt(), "入院中なら、今日までを数える")
        base.clerk.mutate("completeDischarge", "hospitalizationId" to stay, "dischargeDestination" to "家庭", select = "hospitalization { id }")
        at("2026-06-30T10:00")
        assertEquals(3, prepare()["recorded"]["inpatientDays"].asInt())
        // 事故でない入院は数えない
        val other = base.clinic.admit(base.patient, doctor, "2026-06-25")
        base.clerk.mutate("setHospitalizationInsurance", "hospitalizationId" to other, "insuranceCombinationId" to base.clinic.combination(base.patient, "協会"), "startDate" to "2026-06-25", select = "hospitalization { id }")
        assertEquals(3, prepare()["recorded"]["inpatientDays"].asInt())
    }

    @Test
    fun `BR-332 医事課職員は下書きを作って依頼できるが、確定できるのは、その医師だけ`() = scene {
        val disease = disease()
        treated("2026-06-15T10:00:00+09:00")
        val staff = base.clinic.staff()
        assertRule("BR-332", staff.refused("saveAccidentCertificate", "accidentId" to base.accident, "input" to input(disease, 1), select = CERTIFICATE))
        val id = save(input(disease, 1, more = arrayOf("doctorId" to doctor.staffId)), user = staff).certificateId()
        assertRule("BR-332", staff.refused("confirmAccidentCertificate", "id" to id, select = CERTIFICATE))
        val other = base.clinic.doctor()
        assertRule("BR-332", other.refused("confirmAccidentCertificate", "id" to id, select = CERTIFICATE))
        fun waiting(user: User) = user.query("accidentCertificatesToConfirm", select = "certificate { certificate { id } }").rows.map { it["certificate"].certificateId() }
        assertEquals(listOf(id) to emptyList(), waiting(doctor) to waiting(other))
        confirm(id)
        assertEquals(emptyList(), waiting(doctor))
    }

    @Test
    fun `UC-083 A4 BR-333 確定した診断書は変えられず、直すと新しい版になり、古い版も残る`() = scene {
        val disease = disease()
        treated("2026-06-15T10:00:00+09:00")
        val first = confirm(save(input(disease, 1)).certificateId())
        assertRule("BR-333", doctor.refused("confirmAccidentCertificate", "id" to first.certificateId(), select = CERTIFICATE))
        doctor.mutate("updatePatientDisease", "id" to disease, "input" to mapOf("diseaseCode" to "1", "scope" to "外来", "startDate" to "2026-06-16", "trafficAccidentId" to base.accident), select = "disease { id }")
        fun shown(id: Long) = doctor.query("accidentCertificate", "id" to id, select = "certificate { $CERTIFICATE }")["certificate"]
        assertEquals(first, shown(first.certificateId()), "傷病名が変わっても、発行したときの内容のまま")
        val draft = save(input(disease, 1, more = arrayOf("course" to "直した架空の経過")), first.certificateId())
        assertNotEquals(first.certificateId(), draft.certificateId())
        assertEquals("確定", shown(first.certificateId())["certificate"].text("status"), "新しい版を確定するまでは、前の版が有効")
        val second = confirm(draft.certificateId())
        assertEquals(listOf("2", "${first.certificateId()}"), listOf(second["certificate"].text("version"), second["certificate"].text("replacesId")))
        val old = shown(first.certificateId())
        assertEquals(listOf<String?>("差し替え済", "架空の経過"), listOf(old["certificate"].text("status"), old["certificate"].text("course")))
        assertRule("BR-333", doctor.refused("saveAccidentCertificate", "accidentId" to base.accident, "input" to input(disease, 1), "id" to first.certificateId(), select = CERTIFICATE))
    }

    @Test
    fun `BR-330 UC-083 A2 2 か月分は治癒が近いときだけまとめられ、期間は重ねられない`() = scene {
        val disease = disease()
        treated("2026-06-15T10:00:00+09:00")
        fun refuse(vararg more: Pair<String, Any?>, to: String = "2026-07-31") = doctor.refused("saveAccidentCertificate", "accidentId" to base.accident, "input" to input(disease, 1, to = to, more = more), select = CERTIFICATE)
        assertRule("BR-330", refuse())
        assertRule("BR-330", refuse("outcome" to "治癒", "healedOn" to "2026-08-10", to = "2026-08-31"))
        at("2026-07-31T10:00")
        val both = save(input(disease, 1, to = "2026-07-31", more = arrayOf("outcome" to "治癒", "healedOn" to "2026-07-20"))).certificateId()
        assertRule("BR-330", refuse(to = "2026-06-30"))
        confirm(both)
        val july = save(input(disease, 0, "2026-07-01", "2026-07-31")).certificateId()
        assertRule("BR-330", doctor.refused("confirmAccidentCertificate", "id" to july, select = CERTIFICATE))
    }

    @Test
    fun `UC-083 手順 2 次の月の下書きに、前の月の診断書の内容を入れる`() = scene {
        val disease = disease()
        treated("2026-06-15T10:00:00+09:00")
        val june = confirm(save(input(disease, 1, more = arrayOf("initialConsciousness" to "架空の意識障害"))).certificateId())
        val july = prepare("2026-07-01", "2026-07-31")
        assertEquals(listOf<String?>("架空の経過", "架空の意識障害"), listOf("course", "initialConsciousness").map { july["certificate"].text(it) })
        assertEquals(june.certificateId(), july["previous"].certificateId())
        assertEquals(june.certificateId(), prepare()["existing"].certificateId())
    }

    @Test
    fun `BR-367 ほかの傷病名は載せられない`() = scene {
        val other = disease(accident = null)
        assertRule("BR-367", doctor.refused("saveAccidentCertificate", "accidentId" to base.accident, "input" to input(other, 0), select = CERTIFICATE))
    }

    @Test
    fun `BR-340 NFR-049 保険会社に渡す診断書は、読み出す直前に同意を確かめる`() = scene {
        val disease = disease()
        treated("2026-06-15T10:00:00+09:00")
        val view = Accidents.lumpSum(base.clerk, base.patient, base.accident)
        val insurer = view["insurers"].rows.single()["accidentInsurer"].recordId
        val id = confirm(save(input(disease, 1)).certificateId()).certificateId()
        base.clerk.query("accidentCertificate", "id" to id, "accidentInsurerId" to insurer, select = "patientName")
        val consent = base.clerk.query("patientTrafficAccidents", "patientId" to base.patient, select = "consents { consent { id } }").rows.single()["consents"].rows.single()["consent"].recordId
        base.clerk.mutate("revokeDisclosureConsent", "id" to consent, "on" to "2026-06-30", select = "notices")
        assertRule("BR-340", base.clerk.refusedQuery("accidentCertificate", "id" to id, "accidentInsurerId" to insurer, select = "patientName"))
        base.clerk.query("accidentCertificate", "id" to id, select = "patientName")
    }

    @Test
    fun `NFR-011 ほかの医療機関の診断書は見えず、直せない`() = scene {
        val id = save(input(disease(), 0)).certificateId()
        val stranger = clinic("架空の別の病院").doctor()
        assertEquals("NOT_FOUND", stranger.refusedQuery("accidentCertificate", "id" to id, select = "patientName").code)
        assertEquals("NOT_FOUND", stranger.refused("confirmAccidentCertificate", "id" to id, select = CERTIFICATE).code)
        assertEquals("NOT_FOUND", stranger.refusedQuery("prepareAccidentCertificate", "accidentId" to base.accident, "from" to "2026-06-01", "to" to "2026-06-30", select = CERTIFICATE_DRAFT).code)
        assertEquals(0, stranger.query("accidentCertificatesToConfirm", select = "patient { id }").size())
    }
}
