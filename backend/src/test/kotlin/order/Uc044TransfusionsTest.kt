package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

/** 血液製剤は、すべて架空のもの */
class Uc044TransfusionsTest : KuraseconTest() {
    private val select = "order { id status startDate } content { ... on TransfusionContent { detail { product units scheduledTime bloodTypeConfirmed isEmergency emergencyReason consentFileId } medicine { name } bags arrangements } }"

    private inner class Scene(val clinic: Clinic, val doctor: User) {
        val patient = clinic.patient()
        val header = mapOf<String, Any?>("hospitalizationId" to clinic.admit(patient, doctor))
        val red = clinic.bloodProduct("1", unitsPerBag = 2, volume = 280, source = 400)
        val product = mapOf<String, Any?>("facilityMedicineId" to red, "units" to 2, "scheduledTime" to "14:00", "isBloodTypeConfirmed" to true)
        fun file(patient: Long = this.patient, title: String = "架空の輸血同意書"): Long {
            val key = doctor.upload("架空の同意書".toByteArray(), "application/pdf").second.text("key")
            return doctor.mutate("savePatientFile", "patientId" to patient, "storageKey" to key, "input" to mapOf("title" to title), select = "id").recordId
        }
        fun order(vararg more: Pair<String, Any?>, header: Map<String, Any?> = this.header) = doctor.mutate("orderTransfusion", "header" to header, "input" to product + more, select = select)
        fun refuse(vararg more: Pair<String, Any?>, header: Map<String, Any?> = this.header, user: User = doctor) =
            user.refused("orderTransfusion", "header" to header, "input" to product + more, select = select)
        fun readiness(user: User = doctor) = user.query("transfusionReadiness", "patientId" to patient, select = "wasBloodTypeConfirmed consentFiles { id title }")
    }

    private fun scene() = clinic().let {
        Masters.register(it.admin, "2026-06-01", "medicines" to listOf(Masters.medicine("1"), Masters.medicine("2")))
        Scene(it, it.doctor())
    }

    @Test
    fun `UC-044 血液型と同意書を確かめて出すと、二人での照合と開始後の観察の手配が示される`(): Unit = with(scene()) {
        val consent = file()
        file(title = "架空の紹介状")
        val before = readiness()
        assertEquals("false" to listOf<String?>("架空の輸血同意書"), before.text("wasBloodTypeConfirmed") to before["consentFiles"].texts("title"))
        val saved = order("consentFileId" to consent)
        assertEquals("未受諾" to "2026-06-15", saved["order"].let { it.text("status") to it.text("startDate") })
        assertEquals(listOf<String?>("架空の赤血球製剤", "2", "14:00"), listOf("product", "units", "scheduledTime").map(saved["content"]["detail"]::text))
        val arrangements = saved["content"]["arrangements"].rows.joinToString { it.asString() }
        assertContains(arrangements, "二人で照合")
        assertContains(arrangements, "観察")
        assertEquals("true", readiness().text("wasBloodTypeConfirmed"))
    }

    @Test
    fun `BR-111 UC-044 A1 血液型が確定していなければ、先に検査が必要だと知らせる`(): Unit = with(scene()) {
        val unconfirmed = arrayOf<Pair<String, Any?>>("isBloodTypeConfirmed" to false, "consentFileId" to file())
        val notice = refuse(*unconfirmed)
        assertEquals("NEEDS_CONFIRMATION", notice.code)
        assertContains(notice.reasons.single(), "先に血液型検査")
        assertEquals(0, doctor.query("orders", "hospitalizationId" to header["hospitalizationId"], select = "order { id }").size())
        order(*unconfirmed, header = header + ("acceptsWarnings" to true))
    }

    @Test
    fun `BR-264 単位数は 1 袋の単位数で割り切れる数とし、袋の数を示す`(): Unit = with(scene()) {
        val consent = "consentFileId" to file()
        assertRule("BR-264", refuse(consent, "units" to 3))
        fun bags(vararg more: Pair<String, Any?>) = order(consent, *more)["content"].text("bags")
        assertEquals("1", bags())
        assertEquals("3", bags("units" to 6))
        assertEquals("3", bags("units" to 3, "facilityMedicineId" to clinic.bloodProduct("1", "架空の小さい製剤")))
    }

    @Test
    fun `UC-044 採用薬の、その日に使える血液製剤だけを選べる`(): Unit = with(scene()) {
        assertContains(refuse("facilityMedicineId" to clinic.medicine("2")).reasons.single(), "血液製剤ではありません")
        clinic.admin.mutate("endFacilityMedicine", "id" to red, "lastDay" to "2026-06-14", select = "id")
        assertContains(refuse().reasons.single(), "使えません")
    }

    @Test
    fun `BR-110 同意書が保存されていなければ知らせ、ほかの患者の同意書は使えない`(): Unit = with(scene()) {
        val notice = refuse()
        assertEquals("NEEDS_CONFIRMATION", notice.code)
        assertContains(notice.reasons.single(), "同意書")
        assertContains(refuse("consentFileId" to file(clinic.patient())).reasons.single(), "ほかの患者")
    }

    @Test
    fun `UC-044 A2 緊急のときは、理由を書けばすぐに出せる`(): Unit = with(scene()) {
        val emergency = order("isBloodTypeConfirmed" to false, "emergencyReason" to "架空の大量出血")["content"]["detail"]
        assertEquals("true" to "架空の大量出血", emergency.text("isEmergency") to emergency.text("emergencyReason"))
        assertContains(refuse("emergencyReason" to " ").reasons.single(), "理由")
    }

    @Test
    fun `UC-044 外来では診察中の患者だけに出せ、製剤、単位数、予定日時が必要である`(): Unit = with(scene()) {
        val session = clinic.session(clinic.patient(), doctor)
        val outpatient = mapOf<String, Any?>("sessionId" to session, "acceptsWarnings" to true)
        assertContains(refuse(header = outpatient).reasons.single(), "診察中")
        doctor.mutate("openOutpatientRecord", "sessionId" to session, select = "session { status }")
        order(header = outpatient)
        for (wrong in listOf("units" to 0, "scheduledTime" to "25:00")) refuse(wrong)
        refuse(header = header + ("isDateUndecided" to true))
    }

    @Test
    fun `UC-044 ほかの医療機関の輸血と同意書は見えず、使えない`(): Unit = with(scene()) {
        val consent = file()
        val order = order("consentFileId" to consent)["order"].recordId
        val other = clinic("別の架空病院")
        val stranger = other.doctor()
        assertEquals("NOT_FOUND", stranger.refusedQuery("order", "id" to order, select = "order { id }").code)
        assertEquals("NOT_FOUND", stranger.refusedQuery("transfusionReadiness", "patientId" to patient, select = "wasBloodTypeConfirmed").code)
        val own = mapOf<String, Any?>("hospitalizationId" to other.admit(other.patient(), stranger))
        assertEquals("NOT_FOUND", refuse(header = own, user = stranger).code)
        val ownProduct = "facilityMedicineId" to other.bloodProduct("1")
        assertEquals("NOT_FOUND", refuse(ownProduct, "consentFileId" to consent, header = own, user = stranger).code)
    }
}
