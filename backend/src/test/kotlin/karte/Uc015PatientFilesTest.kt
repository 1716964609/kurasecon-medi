package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertContains
import kotlin.test.assertEquals

class Uc015PatientFilesTest : KuraseconTest() {
    private val select = "id title memo mimeType storageKey patientFileFolderId"
    private val scan = "架空の紹介状".toByteArray()

    @Test
    fun `UC-015 送ったファイルをプレビューし、フォルダを選んで保存すると、ほかの職種も開ける`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val folder = clinic.admin.mutate("registerPatientFileFolder", "name" to "紹介状", select = "id").recordId
        val clerk = clinic.staff(occupation = "医療事務")
        val key = clerk.upload(scan, "application/pdf").second.text("key")!!
        assertContentEquals(scan, clerk.download(key).second, "保存する前にプレビューできる")

        val input = mapOf("title" to "架空医院からの紹介状", "memo" to "原本は返却", "patientFileFolderId" to folder)
        clerk.mutate("savePatientFile", "patientId" to patient, "storageKey" to key, "input" to input, select = select)
        val nurse = clinic.staff(occupation = "看護師")
        val file = nurse.query("patientFiles", "patientId" to patient, "patientFileFolderId" to folder, select = select)[0]
        assertEquals("架空医院からの紹介状", file.text("title"))
        assertContentEquals(scan, nurse.download(file.text("storageKey")!!).second)
    }

    @Test
    fun `UC-015 A1 使えない種類のときは、使える種類を示す`() {
        val (status, body) = clinic().staff().upload("echo".toByteArray(), "application/x-sh")
        assertEquals(400, status)
        assertContains(body["reasons"][0].asString(), "画像、PDF、Word、Excel、動画")
    }

    @Test
    fun `BR-028 フォルダは全患者で共通である`() {
        val clinic = clinic()
        val folder = clinic.admin.mutate("registerPatientFileFolder", "name" to "写真", select = "id").recordId
        val staff = clinic.staff()
        val files = List(2) { clinic.patient() }.map { patient ->
            val key = staff.upload(scan, "image/png").second.text("key")
            staff.mutate("savePatientFile", "patientId" to patient, "storageKey" to key, "input" to mapOf("title" to "写真", "patientFileFolderId" to folder), select = select)
            staff.query("patientFiles", "patientId" to patient, select = select)
        }
        assertEquals(listOf(folder.toString(), folder.toString()), files.flatMap { it.texts("patientFileFolderId") })
    }

    @Test
    fun `BR-029 画像、PDF、Word、Excel、動画を受け取り、上限を超えるファイルは断る`() {
        val staff = clinic().staff()
        val types = listOf(
            "image/jpeg", "application/pdf", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "video/mp4",
        )
        assertEquals(List(5) { 201 }, types.map { staff.upload(scan, it).first })
        // 上限はテスト用の設定で 100,000 バイトにしている。本番の設定は 5 GB
        assertEquals(201, staff.upload(ByteArray(100_000), "video/mp4").first)
        val (status, body) = staff.upload(ByteArray(100_001), "video/mp4")
        assertEquals(400 to "BR-029", status to body.text("rule"))
    }

    @Test
    fun `BR-029 UC-015 使えるすべての種類のファイルを、患者のファイルとして保存し、開ける`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val staff = clinic.staff()
        val word = listOf("application/msword", "application/vnd.openxmlformats-officedocument.wordprocessingml.document")
        val excel = listOf("application/vnd.ms-excel", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
        val images = listOf("jpeg", "png", "gif", "bmp", "tiff", "webp", "heic").map { "image/$it" }
        val videos = listOf("mp4", "quicktime", "webm", "mpeg", "x-msvideo").map { "video/$it" }
        val types = listOf("application/pdf") + word + excel + images + videos
        for (type in types) {
            val key = staff.upload(scan, type).second.text("key")!!
            val saved = staff.mutate("savePatientFile", "patientId" to patient, "storageKey" to key, "input" to mapOf("title" to "架空の文書"), select = select)
            assertEquals(type to key, saved.text("mimeType") to saved.text("storageKey"))
            assertContentEquals(scan, staff.download(key).second, type)
        }
        assertEquals(types.toSet<String?>(), staff.query("patientFiles", "patientId" to patient, select = select).texts("mimeType").toSet())
    }

    @Test
    fun `UC-015 ほかの医療機関のファイルは、鍵を知っていても開けない`() {
        val clinic = clinic()
        val key = clinic.staff().upload(scan, "application/pdf").second.text("key")!!
        val other = clinic("別の架空病院")
        assertEquals(404, other.staff().download(key).first)
        val refusal = other.admin.refused("savePatientFile", "patientId" to other.patient(), "storageKey" to key, "input" to mapOf("title" to "x"), select = select)
        assertEquals("NOT_FOUND", refusal.code)
    }

    private fun Clinic.file(patient: Long): Pair<Long, String> {
        val key = admin.upload(scan, "application/pdf").second.text("key")!!
        return admin.mutate("savePatientFile", "patientId" to patient, "storageKey" to key, "input" to mapOf("title" to "架空の文書"), select = select).recordId to key
    }

    @Test
    fun `UC-015 A2 タイトル、備考、フォルダを直せる`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val (id, key) = clinic.file(patient)
        val folder = clinic.admin.mutate("registerPatientFileFolder", "name" to "検査", select = "id").recordId
        clinic.staff().mutate("updatePatientFile", "id" to id, "input" to mapOf("title" to "直した題", "memo" to "架空の備考", "patientFileFolderId" to folder), select = select)
        val shown = clinic.admin.query("patientFiles", "patientId" to patient, select = select)[0]
        assertEquals(listOf<String?>("直した題", "架空の備考", "$folder", key), listOf("title", "memo", "patientFileFolderId", "storageKey").map(shown::text))
    }

    @Test
    fun `UC-015 A3 BR-234 元に戻せないことを確かめてから削除すると、中身も開けなくなる`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val (id, key) = clinic.file(patient)
        val kept = clinic.file(patient)
        val notice = clinic.admin.refused("deletePatientFile", "id" to id, select = "")
        assertEquals("NEEDS_CONFIRMATION", notice.code)
        assertContains(notice.reasons.single(), "元に戻せません")
        assertEquals(200, clinic.admin.download(key).first, "確かめるまでは残る")
        clinic.admin.mutate("deletePatientFile", "id" to id, "acceptsWarnings" to true, select = "")
        assertEquals(listOf<String?>(kept.first.toString()), clinic.admin.query("patientFiles", "patientId" to patient, select = select).texts("id"))
        assertEquals(listOf(404, 200), listOf(key, kept.second).map { clinic.admin.download(it).first })
    }

    @Test
    fun `BR-234 輸血の同意書として使っているファイルは削除できない`() {
        val clinic = clinic()
        val patient = clinic.patient()
        val doctor = clinic.doctor()
        val (id, key) = clinic.file(patient)
        Masters.register(clinic.admin, "2026-06-01", "medicines" to listOf(Masters.medicine("1")))
        val input = mapOf("facilityMedicineId" to clinic.bloodProduct("1"), "units" to 1, "scheduledTime" to "14:00", "isBloodTypeConfirmed" to true, "consentFileId" to id)
        doctor.mutate("orderTransfusion", "header" to mapOf("hospitalizationId" to clinic.admit(patient, doctor)), "input" to input, select = "order { id }")
        val refusal = clinic.admin.refused("deletePatientFile", "id" to id, "acceptsWarnings" to true, select = "")
        assertRule("BR-234", refusal)
        assertContains(refusal.reasons.single(), "同意書")
        assertEquals(200, clinic.admin.download(key).first)
    }

    @Test
    fun `UC-015 ほかの医療機関のファイルは、直すことも削除することもできない`() {
        val clinic = clinic()
        val (id, key) = clinic.file(clinic.patient())
        val stranger = clinic("別の架空病院").admin
        assertEquals("NOT_FOUND", stranger.refused("updatePatientFile", "id" to id, "input" to mapOf("title" to "x"), select = select).code)
        assertEquals("NOT_FOUND", stranger.refused("deletePatientFile", "id" to id, "acceptsWarnings" to true, select = "").code)
        assertEquals(200, clinic.admin.download(key).first)
    }
}
