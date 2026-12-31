package com.sunlightjetrans.kurasecon.medi.demo

import java.time.LocalDate

/** 外国人患者の受入れ（UC-099～104）を、何も登録しなくても試せるようにする。人も薬も単価も、すべて架空である */
internal class DemoForeigners(private val admin: DemoApi, private val doctor: DemoApi, private val clerk: DemoApi, private val pharmacist: DemoApi, private val today: LocalDate) {
    /** [medicine] は、海外の薬と同じ成分の採用薬「架空の解熱鎮痛錠」 */
    fun fill(patient: Long, medicine: Long) {
        clerk.mutate("savePatientLanguage", "patientId" to patient, "input" to mapOf("spokenLanguage" to CHINESE, "needsInterpreter" to true), select = "patientId")
        clerk.mutate("savePatientName", "patientId" to patient, "input" to mapOf("kind" to "ローマ字", "name" to "KAKUU KANJAHACHI", "source" to "旅券"), select = "patientId")
        approvedForm()
        checkedMedicine(patient, medicine)
        admin.mutate("saveSelfPayStandard", "input" to mapOf("yenPerPoint" to YEN_PER_POINT, "validFrom" to "$today"), select = "id")
    }

    /** 登録するには「マスター編集」の権限が要るので管理者が登録し、別の人である医師が承認する（BR-478） */
    private fun approvedForm() {
        val texts = TEXTS.map { (language, origin, sentences) -> mapOf("language" to language, "content" to sentences.joinToString("\n\n"), "origin" to origin) }
        val input = mapOf("name" to "架空の胃カメラの説明", "isImportant" to true, "questions" to QUESTIONS, "validFrom" to "$today", "texts" to texts)
        val form = admin.mutate("saveExplanationForm", "input" to input, select = "form { id }")["form"].recordId
        doctor.mutate("approveExplanationForm", "id" to form, select = "state")
    }

    /** 患者に使い方を確かめ、薬剤師が資料で成分を確かめた「確認済」の薬 */
    private fun checkedMedicine(patient: Long, medicine: Long) {
        val id = pharmacist.mutate("savePatientForeignMedicine", "patientId" to patient, "input" to mapOf("readText" to "架空止痛片"), select = "record { id }")["record"].recordId
        pharmacist.mutate("confirmForeignMedicineByPatient", "id" to id, "usageByPatient" to "頭が痛いときに 1 錠", select = "record { id }")
        val ingredient = mapOf("name" to "架空の解熱鎮痛成分", "strength" to "300 mg", "facilityMedicineId" to medicine)
        val checked = mapOf("country" to "中国", "name" to "架空止痛片", "dosageForm" to "錠", "isTraditional" to false, "sourceName" to "架空の説明書", "ingredients" to listOf(ingredient))
        pharmacist.mutate("checkForeignMedicine", "id" to id, "input" to checked, select = "record { id }")
    }

    private companion object {
        const val CHINESE = "中国語（簡体）"

        /** 架空の額。本物の医療機関の額ではない */
        const val YEN_PER_POINT = "13"

        val QUESTIONS = listOf("何をする検査ですか", "検査の後、いつから食べられますか")
        val TEXTS = listOf(
            Triple("日本語", "自院の日本語", listOf("口から細い管を入れて、胃の中を見ます。", "まれに、のどや胃から血が出ることがあります。", "検査の後、1 時間は食べられません。")),
            Triple(
                "英語", "専門家の翻訳",
                listOf("We put a thin tube through your mouth to look inside your stomach.", "In rare cases, bleeding may occur in the throat or stomach.", "You cannot eat for 1 hour after the test."),
            ),
            Triple(CHINESE, "専門家の翻訳", listOf("把一根细管从嘴里放进去，观察胃的内部。", "极少数情况下，喉咙或胃可能会出血。", "检查后 1 小时内不能吃东西。")),
        )
    }
}
