package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.TestApp
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.karte.SimulatedAiAssistant
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import tools.jackson.databind.JsonNode

private const val DICTIONARY = "medicine { id country name genericName approvalNumber dosageForm isTraditional sourceName sourceUrl checkedBy checkedOn } ingredients { name strength facilityMedicineId facilityMedicineName } needsReview"
const val PATIENT_FOREIGN_MEDICINE = "record { id foreignMedicineId photoFileId readText usageByPatient status patientConfirmedAt checkedBy checkedAt endedOn } medicine { $DICTIONARY } " +
    "matches { ingredientName facilityMedicineId facilityMedicineName currentOrders allergyNames }"
private const val READING = "result lines candidate { country name genericName approvalNumber dosageForm ingredients { name strength } } known { medicine { id name } }"

/** 架空の解熱鎮痛錠を採用している病院と、薬剤師、外来の患者 */
class MedicineScene(val clinic: Clinic) {
    val doctor = clinic.doctor()
    val pharmacist = clinic.staff(occupation = "薬剤師")
    val patient = clinic.patient()
    val painkiller: Long
    val other: Long
    private val session = clinic.session(patient, doctor)

    init {
        Masters.register(clinic.admin, "2026-06-01", "medicines" to listOf(Masters.medicine("1", "架空の解熱鎮痛錠"), Masters.medicine("2", "架空の別の錠")))
        painkiller = clinic.medicine("1", "架空の解熱鎮痛錠")
        other = clinic.medicine("2", "架空の別の錠")
    }

    fun medicineInput(vararg more: Pair<String, Any?>) = mapOf<String, Any?>(
        "country" to "中国", "name" to "架空止痛片", "isTraditional" to false, "sourceName" to "架空の公式の説明書", "sourceUrl" to "https://example.com/kakuu",
        "ingredients" to listOf(mapOf("name" to "kakuuphenol", "strength" to "0.3g", "facilityMedicineId" to painkiller)),
    ) + more

    fun add(text: String = "架空止痛片", by: User = pharmacist): Long =
        by.mutate("savePatientForeignMedicine", "patientId" to patient, "input" to mapOf("readText" to text), select = "record { id }")["record"].recordId

    fun confirm(id: Long): JsonNode = pharmacist.mutate("confirmForeignMedicineByPatient", "id" to id, "usageByPatient" to "頭が痛いとき 1 錠", select = PATIENT_FOREIGN_MEDICINE)
    fun check(id: Long, vararg more: Pair<String, Any?>): JsonNode = pharmacist.mutate("checkForeignMedicine", "id" to id, "input" to medicineInput(*more), select = PATIENT_FOREIGN_MEDICINE)
    fun checked(vararg more: Pair<String, Any?>): JsonNode = add().let { confirm(it); check(it, *more) }

    fun prescribe(medicine: Long, days: Int = 7): Long = doctor.mutate(
        "orderPrescription", "header" to mapOf("sessionId" to session, "acceptsWarnings" to true),
        "input" to mapOf("dispensing" to "院外", "rps" to listOf(mapOf("dosageForm" to "内用", "usageNote" to "毎食後", "days" to days, "items" to listOf(mapOf("facilityMedicineId" to medicine, "dose" to "1"))))),
        select = "order { id }",
    )["order"].recordId

    fun list(by: User = doctor): List<JsonNode> = by.query("patientForeignMedicines", "patientId" to patient, select = PATIENT_FOREIGN_MEDICINE).rows
}

class Uc100ForeignMedicinesTest : KuraseconTest() {
    private fun User.photo(): String = upload(byteArrayOf(1, 2, 3), "image/jpeg").second.text("key")!!
    private fun User.read(key: String = photo()) = mutate("readForeignMedicine", "storageKey" to key, select = READING)

    @Test
    fun `UC-100 写真の文字を読み、患者と薬剤師が確かめると、成分と、同じ成分の採用薬、今の処方が医師に見える`() {
        val scene = MedicineScene(clinic())
        scene.prescribe(scene.painkiller)
        scene.prescribe(scene.other)
        val key = scene.pharmacist.photo()
        val reading = scene.pharmacist.read(key)
        assertEquals("読めた", reading.text("result"))
        val candidate = reading["candidate"]
        assertEquals(listOf("中国", "架空止痛片", "架空酚片", "国药准字H00000000", "片剂"), listOf("country", "name", "genericName", "approvalNumber", "dosageForm").map(candidate::text))
        assertEquals("架空酚" to "0.3g", candidate["ingredients"].rows.single().let { it.text("name") to it.text("strength") })
        val lines = reading["lines"].rows.map { it.asString() }
        assertEquals(emptyList(), scene.list(), "読んだだけでは登録しない")

        val photo = scene.pharmacist.mutate("savePatientFile", "patientId" to scene.patient, "storageKey" to key, "input" to mapOf("title" to "薬の箱"), select = "id").recordId
        val saved = scene.pharmacist.mutate(
            "savePatientForeignMedicine", "patientId" to scene.patient, "input" to mapOf("photoFileId" to photo, "readText" to lines.joinToString("\n")), select = PATIENT_FOREIGN_MEDICINE,
        )
        assertEquals("確認待ち", saved["record"].text("status"))
        val id = saved["record"].recordId
        assertEquals("患者確認済", scene.confirm(id)["record"].text("status"))
        assertEquals("国药准字H00000000", scene.pharmacist.query("foreignMedicineCandidate", "id" to id, select = READING)["candidate"].text("approvalNumber"))
        scene.check(id, "approvalNumber" to "国药准字 H00000000")

        val shown = scene.list().single()
        assertEquals(listOf("確認済", "${scene.pharmacist.staffId}", "頭が痛いとき 1 錠"), listOf("status", "checkedBy", "usageByPatient").map(shown["record"]::text))
        assertEquals("国药准字H00000000", shown["medicine"]["medicine"].text("approvalNumber"))
        val match = shown["matches"].rows.single()
        assertEquals(listOf("kakuuphenol", "架空の解熱鎮痛錠"), listOf("ingredientName", "facilityMedicineName").map(match::text))
        assertEquals(listOf("処方 26/06/15 架空の解熱鎮痛錠"), match["currentOrders"].rows.map { it.asString() })
    }

    @Test
    fun `BR-462 患者と薬剤師の両方が確かめるまで、成分も重なりも示さず、薬剤師でない人と、患者が確かめる前の確定は断る`() {
        val scene = MedicineScene(clinic())
        val id = scene.add()
        assertRule("BR-462", scene.pharmacist.refused("checkForeignMedicine", "id" to id, "input" to scene.medicineInput(), select = "record { id }"))
        scene.confirm(id)
        for (user in listOf(scene.doctor, scene.clinic.admin)) {
            val refusal = user.refused("checkForeignMedicine", "id" to id, "input" to scene.medicineInput(), select = "record { id }")
            assertEquals("BR-462" to "FORBIDDEN", refusal.rule to refusal.code)
        }
        val waiting = scene.list().single()
        assertTrue(waiting["medicine"].isNull)
        assertEquals(0, waiting["matches"].size())
        assertEquals(0, scene.pharmacist.query("foreignMedicines", "search" to "", select = DICTIONARY).size(), "断ったときは、辞書にも残さない")
    }

    @Test
    fun `BR-462 患者が確かめた後で内容を直すと「確認待ち」に戻り、薬剤師が確かめた薬は直せない`() {
        val scene = MedicineScene(clinic())
        val id = scene.add()
        scene.confirm(id)
        fun edit() = arrayOf("id" to id, "patientId" to scene.patient, "input" to mapOf("readText" to "別の名前"))
        val edited = scene.pharmacist.mutate("savePatientForeignMedicine", *edit(), select = PATIENT_FOREIGN_MEDICINE)["record"]
        assertEquals("確認待ち" to null, edited.text("status") to edited.text("patientConfirmedAt"))
        scene.confirm(id)
        scene.check(id)
        assertRule("BR-462", scene.pharmacist.refused("savePatientForeignMedicine", *edit(), select = "record { id }"))
        assertRule("BR-462", scene.pharmacist.refused("markForeignMedicineUnknown", "id" to id, select = "record { id }"))
        assertRule("BR-462", scene.pharmacist.refused("deletePatientForeignMedicine", "id" to id))
    }

    @Test
    fun `UC-100 A1 BR-460 読めない写真では候補を出さず、手で入力して最後まで進める`() {
        val scene = MedicineScene(clinic())
        fun simulate(result: String) = scene.clinic.admin.mutate("setSimulatedMedicineReading", "result" to result, select = "medicineReading").text("medicineReading")
        assertEquals("読めない", simulate("読めない"))
        val unread = scene.pharmacist.read()
        assertEquals("読めない" to 0, unread.text("result") to unread["lines"].size())
        assertTrue(listOf("country", "name", "genericName", "approvalNumber", "dosageForm").all { unread["candidate"][it].isNull } && unread["candidate"]["ingredients"].size() == 0)
        simulate("一部だけ読めた")
        val partial = scene.pharmacist.read()
        assertEquals(listOf("一部だけ読めた", "架空止痛片", null), listOf(partial.text("result"), partial["candidate"].text("name"), partial["candidate"].text("approvalNumber")))
        assertEquals("読めた", clinic().admin.query("simulatorStatus", select = "medicineReading").text("medicineReading"), "ほかの医療機関には影響しない")

        val id = scene.add("架空の胃薬")
        assertEquals("架空の胃薬", scene.pharmacist.query("foreignMedicineCandidate", "id" to id, select = READING)["candidate"].text("name"))
        scene.confirm(id)
        assertEquals("確認済", scene.check(id)["record"].text("status"))
        scene.pharmacist.refused("savePatientForeignMedicine", "patientId" to scene.patient, "input" to mapOf("readText" to " "), select = "record { id }")
    }

    @Test
    fun `UC-100 A2 箱も説明書もなければ「成分不明」とし、分かったら直して確かめ直せる`() {
        val scene = MedicineScene(clinic())
        val id = scene.add("名前の分からない胃薬")
        val unknown = scene.pharmacist.mutate("markForeignMedicineUnknown", "id" to id, select = PATIENT_FOREIGN_MEDICINE)
        assertEquals("成分不明" to true, unknown["record"].text("status") to unknown["medicine"].isNull)
        assertEquals("成分不明", scene.list().single()["record"].text("status"), "医師に見える")
        assertRule("BR-462", scene.pharmacist.refused("checkForeignMedicine", "id" to id, "input" to scene.medicineInput(), select = "record { id }"))
        scene.pharmacist.mutate("savePatientForeignMedicine", "id" to id, "patientId" to scene.patient, "input" to mapOf("readText" to "架空止痛片"), select = "record { id }")
        scene.confirm(id)
        scene.check(id)
    }

    @Test
    fun `UC-100 A3 患者が違うと答えた候補は外せる`() {
        val scene = MedicineScene(clinic())
        scene.pharmacist.mutate("deletePatientForeignMedicine", "id" to scene.add())
        assertEquals(emptyList(), scene.list())
        val confirmed = scene.add()
        scene.confirm(confirmed)
        assertRule("BR-462", scene.pharmacist.refused("deletePatientForeignMedicine", "id" to confirmed))
    }

    @Test
    fun `UC-100 A4 A5 成分が二つ以上あれば成分ごとに示し、同じ成分の採用薬がなければ空にする`() {
        val scene = MedicineScene(clinic())
        val checked = scene.checked("ingredients" to listOf(mapOf("name" to "kakuuphenol", "facilityMedicineId" to scene.painkiller), mapOf("name" to "kakuuzine", "strength" to "10mg")))
        assertEquals(listOf("kakuuphenol" to "架空の解熱鎮痛錠", "kakuuzine" to null), checked["matches"].rows.map { it.text("ingredientName") to it.text("facilityMedicineName") })
        scene.add().let { id ->
            scene.confirm(id)
            for (wrong in listOf(emptyList(), listOf(mapOf("name" to " ")), listOf(mapOf("name" to "A"), mapOf("name" to "a")))) {
                scene.pharmacist.refused("checkForeignMedicine", "id" to id, "input" to scene.medicineInput("ingredients" to wrong), select = "record { id }")
            }
        }
    }

    @Test
    fun `UC-100 A6 伝統薬は、生薬の名前と印を残す`() {
        val scene = MedicineScene(clinic())
        val checked = scene.checked("isTraditional" to true, "ingredients" to listOf(mapOf("name" to "架空草")))["medicine"]
        assertEquals(true, checked["medicine"]["isTraditional"].asBoolean())
        assertEquals(listOf<String?>("架空草"), checked["ingredients"].texts("name"))
    }

    @Test
    fun `BR-461 承認番号が同じ薬が辞書にあれば候補の横に示し、二重に登録しない`() {
        val scene = MedicineScene(clinic())
        val first = scene.checked("approvalNumber" to "国药准字H00000000")["medicine"]["medicine"].recordId
        assertEquals(first, scene.pharmacist.read()["known"]["medicine"].recordId)
        val id = scene.add()
        scene.confirm(id)
        fun refusal(vararg more: Pair<String, Any?>) = scene.pharmacist.refused("checkForeignMedicine", "id" to id, "input" to scene.medicineInput(*more), select = "record { id }")
        assertRule("BR-461", refusal("approvalNumber" to "国藥准字H00000000"))
        assertRule("BR-461", refusal("foreignMedicineId" to first, "approvalNumber" to "国药准字H99999999"))
        assertEquals("$first", scene.check(id, "foreignMedicineId" to first, "approvalNumber" to "国药准字H00000000")["record"].text("foreignMedicineId"))
        assertEquals(1, scene.pharmacist.query("foreignMedicines", "search" to "H0000", select = DICTIONARY).size())
        assertEquals(1, scene.pharmacist.query("foreignMedicines", "search" to "uuphe", select = DICTIONARY).size(), "成分の一部")
        assertEquals(0, scene.pharmacist.query("foreignMedicines", "search" to "%", select = DICTIONARY).size())
    }

    @Test
    fun `BR-464 BR-465 確かめた資料と日を残し、1 年を過ぎたら見直すよう示す`() {
        val scene = MedicineScene(clinic())
        val id = scene.add()
        scene.confirm(id)
        fun refusal(vararg more: Pair<String, Any?>) = scene.pharmacist.refused("checkForeignMedicine", "id" to id, "input" to scene.medicineInput(*more), select = "record { id }")
        assertRule("BR-464", refusal("sourceName" to " "))
        assertRule("BR-464", refusal("sourceUrl" to "javascript:alert(1)"))
        assertEquals("2026-06-15", scene.check(id)["medicine"]["medicine"].text("checkedOn"))
        fun needsReview() = scene.list().single()["medicine"]["needsReview"].asBoolean()
        at("2027-06-15T09:00")
        assertEquals(false, needsReview())
        at("2027-06-16T09:00")
        assertEquals(true, needsReview())
        val medicine = scene.list().single()["medicine"]["medicine"].recordId
        scene.check(id, "foreignMedicineId" to medicine)
        assertEquals(false, needsReview())
    }

    @Test
    fun `BR-463 BR-466 海外の薬からオーダーは作られず、終わった処方、取り消した処方、中止した処方は重なりに出ない`() {
        val scene = MedicineScene(clinic())
        scene.checked()
        fun orders() = scene.list().single()["matches"][0]["currentOrders"].rows.map { it.asString() }
        assertEquals(emptyList(), orders())
        assertEquals(0, scene.doctor.query("patientOrders", "patientId" to scene.patient, select = "activeOrders { order { id } }")["activeOrders"].size())
        scene.prescribe(scene.painkiller, days = 3)
        assertEquals(1, orders().size)
        at("2026-06-18T09:00")
        assertEquals(emptyList(), orders())
    }

    @Test
    fun `UC-100 手順 8 成分か採用薬と同じ名前のアレルギーを示す`() {
        val scene = MedicineScene(clinic())
        for (name in listOf("KAKUUPHENOL", "架空の解熱鎮痛錠", "架空の別の錠")) {
            scene.doctor.mutate("registerPatientAllergy", "patientId" to scene.patient, "input" to mapOf("category" to "薬剤", "name" to name, "startedOn" to "2026-06-01"), select = "allergies { id }")
        }
        assertEquals(setOf("KAKUUPHENOL", "架空の解熱鎮痛錠"), scene.checked()["matches"][0]["allergyNames"].rows.map { it.asString() }.toSet())
    }

    @Test
    fun `UC-100 飲み終わった日を残し、飲んでいることにも戻せる`() {
        val scene = MedicineScene(clinic())
        val id = scene.add()
        fun end(on: String?) = scene.pharmacist.mutate("endForeignMedicine", "id" to id, "endedOn" to on, select = "record { endedOn }")["record"].text("endedOn")
        assertEquals("2026-06-14", end("2026-06-14"))
        assertNull(end(null))
        scene.pharmacist.refused("endForeignMedicine", "id" to id, "endedOn" to "2026-06-16", select = "record { id }")
    }

    @Test
    fun `NFR-062 BR-074 写真だけを AI に渡し、画像でないファイルと、学習に使う設定の AI は使わない`() {
        val scene = MedicineScene(clinic())
        val pdf = scene.pharmacist.upload(byteArrayOf(1), "application/pdf").second.text("key")
        assertContains(scene.pharmacist.refused("readForeignMedicine", "storageKey" to pdf, select = "result").reasons.single(), "画像")
        val parameters = com.sunlightjetrans.kurasecon.medi.karte.AiAssistant::class.java.methods.single { it.name == "readPhoto" }.parameterTypes.toList()
        assertEquals(listOf<Class<*>>(ByteArray::class.java, String::class.java), parameters)
        TestApp.koin.get<SimulatedAiAssistant>().learnsFromInput = true
        assertRule("BR-074", scene.pharmacist.refused("readForeignMedicine", "storageKey" to scene.pharmacist.photo(), select = "result"))
    }

    @Test
    fun `UC-100 A1 読んだ文字にない項目は、補わずに空にする`() {
        val candidate = ForeignMedicineText.candidateOf(listOf("【药品名称】架空片", "Active ingredients: Kakuol 200 mg, Kakuzine", "規格：12片", "国药准字Z12"))
        assertEquals(ForeignMedicineCandidate(null, "架空片", null, null, null, listOf(ForeignMedicineCandidateIngredient("Kakuol", "200 mg"), ForeignMedicineCandidateIngredient("Kakuzine", null))), candidate)
        assertEquals("国药准字HJ20260001", ForeignMedicineText.approvalNumberOf("國藥準字　ＨＪ２０２６０００１"))
    }

    @Test
    fun `UC-100 ほかの医療機関の辞書と患者の薬は見えない`() {
        val scene = MedicineScene(clinic())
        val id = scene.checked()["record"].recordId
        val other = clinic()
        val pharmacist = other.staff(occupation = "薬剤師")
        assertEquals(0, pharmacist.query("foreignMedicines", "search" to "架空", select = DICTIONARY).size())
        assertEquals("NOT_FOUND", pharmacist.refusedQuery("patientForeignMedicines", "patientId" to scene.patient, select = "record { id }").code)
        assertEquals("NOT_FOUND", pharmacist.refusedQuery("foreignMedicineCandidate", "id" to id, select = "result").code)
        val own = other.patient()
        val mine = pharmacist.mutate("savePatientForeignMedicine", "patientId" to own, "input" to mapOf("readText" to "架空"), select = "record { id }")["record"].recordId
        pharmacist.mutate("confirmForeignMedicineByPatient", "id" to mine, "usageByPatient" to "毎日", select = "record { id }")
        assertEquals("NOT_FOUND", pharmacist.refused("checkForeignMedicine", "id" to mine, "input" to scene.medicineInput(), select = "record { id }").code, "ほかの医療機関の採用薬とは結べない")
    }
}
