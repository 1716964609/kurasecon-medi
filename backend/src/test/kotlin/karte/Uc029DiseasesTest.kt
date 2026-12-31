package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertEquals

/** 病名と修飾語は、すべて架空のもの */
class Uc029DiseasesTest : KuraseconTest() {
    private val select = "disease { id displayName isMain status outcome startDate endDate insuranceCombinationId } master { icd10Code }"

    private fun prepared(): Clinic = clinic().also {
        Masters.register(it.admin, "2026-04-01", "diseases" to listOf(Masters.disease("9999001", "架空炎"), Masters.disease("9999002", "架空症")))
    }

    private fun input(vararg more: Pair<String, Any?>) = mapOf<String, Any?>("diseaseCode" to "9999001", "startDate" to "2026-06-01", "scope" to "入院・外来") + more
    private fun User.add(patient: Long, input: Map<String, Any?>, doctor: User? = null) =
        mutate("registerPatientDisease", "patientId" to patient, "input" to input, "doctorId" to doctor?.staffId, select = select)["disease"]
    private fun Clinic.diseases(patient: Long) = admin.query("patientDiseases", "patientId" to patient, select = select).rows

    @Test
    fun `UC-029 病名と修飾語を組み合わせた名称と ICD-10 を示し、登録する`() {
        val clinic = prepared()
        val doctor = clinic.doctor()
        val modifiers = listOf(mapOf("code" to "9001", "name" to "急性", "position" to "接頭語"), mapOf("code" to "9002", "name" to "・右", "position" to "接尾語"))
        assertEquals("9999001", doctor.query("searchDiseases", "keyword" to "架空炎", select = "code")[0].text("code"))
        val shown = doctor.query("composeDisease", "diseaseCode" to "9999001", "modifiers" to modifiers, "isSuspected" to true, select = "displayName icd10Code")
        assertEquals(listOf("急性架空炎・右の疑い", "Z99"), listOf(shown.text("displayName"), shown.text("icd10Code")))
        val saved = doctor.add(clinic.patient(), input("modifiers" to modifiers, "isSuspected" to true))
        assertEquals(listOf("急性架空炎・右の疑い", "承認済"), listOf(saved.text("displayName"), saved.text("status")))
    }

    @Test
    fun `UC-029 A1 転帰と日付を入れて、病気の終わりを記録する`() {
        val clinic = prepared()
        val doctor = clinic.doctor()
        val id = doctor.add(clinic.patient(), input()).recordId
        doctor.refused("updatePatientDisease", "id" to id, "input" to input("outcome" to "治癒"), select = select)
        val healed = doctor.mutate("updatePatientDisease", "id" to id, "input" to input("outcome" to "治癒", "endDate" to "2026-06-15"), select = select)["disease"]
        assertEquals(listOf("治癒", "2026-06-15"), listOf(healed.text("outcome"), healed.text("endDate")))
    }

    @Test
    fun `UC-029 A2 複数の病名の転帰を、まとめて更新する`() {
        val clinic = prepared()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        val ids = listOf("9999001", "9999002").map { doctor.add(patient, input("diseaseCode" to it)).recordId }
        clinic.staff().mutate("updateDiseaseOutcomes", "ids" to ids, "outcome" to "中止", "endDate" to "2026-06-15", "doctorId" to doctor.staffId, select = select)
        assertEquals(listOf<String?>("中止", "中止"), clinic.diseases(patient).map { it["disease"].text("outcome") })
    }

    @Test
    fun `UC-029 A3 職員が入力した病名は未承認になり、医師が承認する`() {
        val clinic = prepared()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        assertEquals("未承認", clinic.staff().add(patient, input(), doctor).text("status"))
        val request = doctor.query("confirmationRequests", "doctorId" to doctor.staffId, select = "id")[0].recordId
        doctor.mutate("decideConfirmation", "id" to request, "isApproved" to true, select = "status")
        assertEquals("承認済", clinic.diseases(patient).single()["disease"].text("status"))
    }

    @Test
    fun `UC-029 A3 職員の変更を破棄すると、病名は変わらない`() {
        val clinic = prepared()
        val doctor = clinic.doctor()
        val clerk = clinic.staff()
        val patient = clinic.patient()
        val kept = doctor.add(patient, input()).recordId
        clerk.mutate("updatePatientDisease", "id" to kept, "input" to input("diseaseCode" to "9999002"), "doctorId" to doctor.staffId, select = select)
        clerk.add(patient, input("diseaseCode" to "9999002"), doctor)
        doctor.query("confirmationRequests", select = "id").rows.forEach {
            doctor.mutate("decideConfirmation", "id" to it.recordId, "isApproved" to false, select = "status")
        }
        assertEquals(listOf("架空炎" to "承認済"), clinic.diseases(patient).map { it["disease"].text("displayName") to it["disease"].text("status") })
    }

    @Test
    fun `BR-063 主病を指定でき、主病を先に示す`() {
        val clinic = prepared()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        doctor.add(patient, input())
        doctor.add(patient, input("diseaseCode" to "9999002", "isMain" to true, "startDate" to "2026-06-10"))
        assertEquals(listOf("架空症" to true, "架空炎" to false), clinic.diseases(patient).map { it["disease"].text("displayName") to it["disease"]["isMain"].asBoolean() })
    }

    @Test
    fun `BR-064 病名を載せる保険を、その患者の保険から指定する`() {
        val clinic = prepared()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        clinic.insurance(patient)
        val combination = clinic.combination(patient, "協会")
        assertEquals(combination, doctor.add(patient, input("insuranceCombinationId" to combination))["insuranceCombinationId"].asLong())
        val refusal = doctor.refused("registerPatientDisease", "patientId" to clinic.patient(), "input" to input("insuranceCombinationId" to combination), select = select)
        assertRule("BR-064", refusal)
    }

    @Test
    fun `BR-065 月の途中で保険の種類が変わったら、変更日以降の病名を別に作り、新しい保険を指定する`() {
        val clinic = prepared()
        val doctor = clinic.doctor()
        val patient = clinic.patient()
        clinic.insurance(patient, 3, "validTo" to "2026-06-14")
        clinic.insurance(patient, 3, "validFrom" to "2026-06-15", "insuranceSystem" to "国保", "insurerNumber" to "999995")
        val (old, new) = clinic.combination(patient, "協会", "2026-06-14") to clinic.combination(patient, "国保")
        val id = doctor.add(patient, input()).recordId
        doctor.mutate("splitDiseaseByInsurance", "id" to id, "changedOn" to "2026-06-15", "oldCombinationId" to old, "newCombinationId" to new, select = select)
        assertEquals(
            listOf("2026-06-01" to old, "2026-06-15" to new),
            clinic.diseases(patient).map { it["disease"].text("startDate") to it["disease"]["insuranceCombinationId"].asLong() },
        )
    }

    @Test
    fun `UC-029 ほかの医療機関の患者の病名は見えず、変えられない`() {
        val clinic = prepared()
        val other = clinic("架空の別の病院")
        val patient = clinic.patient()
        val id = clinic.doctor().add(patient, input()).recordId
        val stranger = other.doctor()
        assertEquals("NOT_FOUND", stranger.refusedQuery("patientDiseases", "patientId" to patient, select = select).code)
        assertEquals("NOT_FOUND", stranger.refused("registerPatientDisease", "patientId" to patient, "input" to input(), select = select).code)
        assertEquals("NOT_FOUND", stranger.refused("updatePatientDisease", "id" to id, "input" to input(), select = select).code)
    }
}
