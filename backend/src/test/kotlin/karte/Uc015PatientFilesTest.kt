package com.sunlightjetrans.henrypoc.karte

import com.sunlightjetrans.henrypoc.HenryTest
import com.sunlightjetrans.henrypoc.recordId
import com.sunlightjetrans.henrypoc.text
import com.sunlightjetrans.henrypoc.texts
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertContains
import kotlin.test.assertEquals

class Uc015PatientFilesTest : HenryTest() {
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
        // 上限はテスト用の設定で 2,000 バイトにしている。本番の設定は 5 GB
        assertEquals(201, staff.upload(ByteArray(2000), "video/mp4").first)
        val (status, body) = staff.upload(ByteArray(2001), "video/mp4")
        assertEquals(400 to "BR-029", status to body.text("rule"))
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
}
