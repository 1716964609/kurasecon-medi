package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertEquals

class Uc010HospitalMastersTest : KuraseconTest() {
    @Test
    fun `UC-010 登録した内容は、有効日から使えるようになる`() {
        val admin = clinic().admin
        admin.mutate("registerVisitPurpose", "input" to mapOf("name" to "内科", "sortOrder" to 2), select = "id")
        admin.mutate("registerVisitPurpose", "input" to mapOf("name" to "架空外来", "sortOrder" to 1, "validFrom" to "2026-07-01"), select = "id")
        assertEquals(listOf<String?>("内科"), admin.query("visitPurposes", select = "name").texts("name"))
        assertEquals(listOf<String?>("架空外来", "内科"), admin.query("visitPurposes", "on" to "2026-07-01", select = "name").texts("name"))
    }

    @Test
    fun `UC-010 診療科、用法、保険外診療、支払方法、看護問題、フォルダを管理する`() {
        val admin = clinic().admin
        admin.mutate("registerDepartment", "input" to mapOf("name" to "内科"), select = "id")
        admin.mutate("registerDosageUsage", "input" to mapOf("name" to "1 日 3 回毎食後"), select = "id")
        val service = admin.mutate(
            "registerNonInsuredService", "input" to mapOf("name" to "架空の診断書", "priceWithTax" to "3300.5", "taxRate" to 10), select = "priceWithTax",
        )
        assertEquals("3301.00", service.text("priceWithTax"), "税込金額は 1 円単位に四捨五入する")
        admin.mutate("registerPaymentMethod", "input" to mapOf("name" to "現金", "sortOrder" to 1, "isDefaultOutpatient" to true), select = "id")
        admin.mutate("registerNursingProblem", "input" to mapOf("largeItem" to "栄養", "middleItem" to "食事"), select = "id")
        admin.mutate("registerPatientFileFolder", "name" to "紹介状", select = "id")
        for (list in listOf("departments", "dosageUsages", "nonInsuredServices", "paymentMethods", "nursingProblems", "patientFileFolders")) {
            assertEquals(1, admin.query(list, select = "id").size(), list)
        }
    }

    @Test
    fun `UC-010 採用薬は院内の名称で探せ、採用していない薬と廃止された薬は表示しない`() {
        val admin = clinic().admin
        Masters.register(admin, "2026-06-01", "medicines" to listOf(Masters.medicine("1", "架空錠"), Masters.medicine("2", "架空散")))
        val input = mapOf("medicineCode" to "1", "name" to "院内の架空錠", "kana" to "カクウ", "dosageForms" to "内用", "unit" to "錠")
        admin.mutate("registerFacilityMedicine", "input" to input, select = "id")
        admin.mutate("registerFacilityMedicine", "input" to input + ("name" to "別の呼び名"), select = "id")
        val select = "facilityMedicine { name } medicine { name }"
        assertEquals(2, admin.query("facilityMedicines", "search" to "カクウ", select = select).size())
        assertEquals("架空錠", admin.query("facilityMedicines", "search" to "別の", select = select)[0]["medicine"].text("name"))
        admin.refused("registerFacilityMedicine", "input" to input + mapOf("name" to "誤り", "medicineCode" to "9"), select = "id")

        Masters.register(admin, "2026-07-01", "medicines" to listOf(Masters.medicine("2", "架空散")), "abolishedCodes" to listOf("1"))
        assertEquals(0, admin.query("facilityMedicines", "on" to "2026-07-01", select = select).size())
    }

    @Test
    fun `UC-010 採用薬を、終わったものと廃止された薬も含めて一覧にする`() {
        val admin = clinic().admin
        Masters.register(admin, "2026-06-01", "medicines" to listOf(Masters.medicine("1", "架空錠"), Masters.medicine("2", "架空散")))
        fun register(name: String, code: String, vararg period: Pair<String, Any?>) =
            admin.mutate("registerFacilityMedicine", "input" to mapOf("medicineCode" to code, "name" to name, "dosageForms" to "内用", "unit" to "錠") + period, select = "id")
        register("廃止される薬", "1")
        register("終わった薬", "2", "validTo" to "2026-06-30")
        register("使っている薬", "2")
        register("これからの薬", "2", "validFrom" to "2026-08-01")
        Masters.register(admin, "2026-07-01", "medicines" to listOf(Masters.medicine("2", "新しい架空散")), "abolishedCodes" to listOf("1"))
        val select = "facilityMedicine { name } medicine { name } isUsable"
        assertEquals(listOf<String?>("使っている薬"), admin.query("facilityMedicines", "on" to "2026-07-15", select = select).toList().map { it["facilityMedicine"].text("name") })
        val all = admin.query("facilityMedicines", "on" to "2026-07-15", "includesAll" to true, select = select).toList()
            .associate { it["facilityMedicine"].text("name") to (it["medicine"].text("name") to it["isUsable"].asBoolean()) }
        assertEquals(
            mapOf<String?, Pair<String?, Boolean>>("廃止される薬" to ("架空錠" to false), "終わった薬" to ("新しい架空散" to false), "使っている薬" to ("新しい架空散" to true), "これからの薬" to ("新しい架空散" to false)), all,
        )
        assertEquals(1, admin.query("facilityMedicines", "search" to "廃止", "on" to "2026-07-15", "includesAll" to true, select = select).size())
        assertEquals(0, clinic("別の架空病院").admin.query("facilityMedicines", "includesAll" to true, select = select).size())
    }

    @Test
    fun `UC-010 期間が重なる登録は断り、マスターは変わらない`() {
        val admin = clinic().admin
        val input = mapOf("name" to "内科", "sortOrder" to 1)
        admin.mutate("registerVisitPurpose", "input" to input, select = "id")
        admin.refused("registerVisitPurpose", "input" to input, select = "id")
        admin.refused("registerVisitPurpose", "input" to mapOf("name" to "外科", "sortOrder" to 1, "validFrom" to "2026-07-01", "validTo" to "2026-06-01"), select = "id")
        assertEquals(1, admin.query("visitPurposes", "includesAll" to true, select = "id").size())
    }

    @Test
    fun `UC-010 A1 CSV でまとめて登録し、登録できない行と理由を一覧にする`() {
        val admin = clinic().admin
        val csv = "名称,順序,開始日\n内科,1,\n外科,abc,\n,3,\n\"眼科, 午後\",4,2026-06-01\n内科,5,\n長すぎる${"名".repeat(100)},6,\n"
        val select = "registered rejected { line reasons }"
        val checked = admin.mutate("importVisitPurposes", "csv" to csv, "isCheckOnly" to true, select = select)
        assertEquals(0, admin.query("visitPurposes", select = "id").size(), "検査だけでは登録されない")
        val saved = admin.mutate("importVisitPurposes", "csv" to csv, select = select)
        assertEquals(checked, saved)
        assertEquals(2, saved["registered"].asInt())
        assertEquals(listOf(3, 4, 6, 7), saved["rejected"].rows.map { it["line"].asInt() })
        assertEquals("「順序」の値が正しくありません", saved["rejected"][0]["reasons"][0].asString())
        assertEquals(listOf<String?>("内科", "眼科, 午後"), admin.query("visitPurposes", select = "name").texts("name"))
    }

    @Test
    fun `BR-018 内容を変えても、古い内容は当時の期間のまま残る`() {
        val admin = clinic().admin
        val old = admin.mutate("registerDosageUsage", "input" to mapOf("name" to "食後"), select = "id").recordId
        val new = admin.mutate("changeDosageUsage", "id" to old, "effectiveFrom" to "2026-07-01", "input" to mapOf("name" to "毎食後"), select = "id").recordId
        val all = admin.query("dosageUsages", "includesAll" to true, select = "id name validTo").rows.associate { it.recordId to it.text("name") }
        assertEquals(mapOf(old to "食後", new to "毎食後"), all)
        assertEquals(listOf<String?>("食後"), admin.query("dosageUsages", "on" to "2026-06-30", select = "name").texts("name"))
        assertEquals(listOf<String?>("毎食後"), admin.query("dosageUsages", "on" to "2026-07-01", select = "name").texts("name"))
        assertRule("BR-018", admin.refused("changeDosageUsage", "id" to new, "effectiveFrom" to "2026-07-01", "input" to mapOf("name" to "x"), select = "id"))
    }

    @Test
    fun `UC-010 権限のない職員は変えられず、ほかの医療機関のマスターは見えない`() {
        val clinic = clinic()
        val input = mapOf("name" to "内科")
        assertEquals("FORBIDDEN", clinic.staff().refused("registerDepartment", "input" to input, select = "id").code)
        val id = clinic.admin.mutate("registerDepartment", "input" to input, select = "id").recordId
        val other = clinic("別の架空病院").admin
        assertEquals(0, other.query("departments", "includesAll" to true, select = "id").size())
        assertEquals("NOT_FOUND", other.refused("endDepartment", "id" to id, "lastDay" to "2026-06-30", select = "id").code)
    }
}
