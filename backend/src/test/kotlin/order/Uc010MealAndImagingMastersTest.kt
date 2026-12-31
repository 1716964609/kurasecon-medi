package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import com.sunlightjetrans.kurasecon.medi.texts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** 最初の一覧の内容は docs/score-references.md の第 3 節と第 7 節 */
class Uc010MealAndImagingMastersTest : KuraseconTest() {
    private val ct = mapOf("name" to "架空の CT", "method" to "CT", "performance" to "16 列以上 64 列未満", "isDigital" to true, "facilityNotation" to "架空の届出", "displayOrder" to 20)

    @Test
    fun `UC-010 新しい医療機関には、食事の項目の最初の一覧が表示の順に入っている`() {
        val admin = clinic().admin
        fun names(category: String) = admin.query("mealItems", "category" to category, select = "name").texts("name")
        assertEquals(listOf<String?>("米飯", "軟飯", "全粥", "五分粥", "三分粥", "重湯", "パン", "なし"), names("主食"))
        assertEquals(listOf<String?>("常菜", "軟菜", "一口大", "きざみ", "嚥下調整食", "ミキサー食", "なし"), names("副食"))
        assertEquals(listOf<String?>("なし", "院内の経管食", "市販の流動食"), names("経管食"))
        assertEquals(listOf<String?>("なし", "牛乳", "お茶", "とろみ付きのお茶"), names("飲料"))
        val diets = admin.query("mealItems", "category" to "治療食", select = "name isNone isSpecialDiet").rows
        val special = "腎臓食 肝臓食 糖尿食 胃潰瘍食 貧血食 膵臓食 脂質異常症食 痛風食 てんかん食 フェニールケトン尿症食 楓糖尿症食 ホモシスチン尿症食 ガラクトース血症食 治療乳 無菌食 特別な場合の検査食"
        assertEquals(special.split(" "), diets.filter { it["isSpecialDiet"].asBoolean() }.map { it.text("name") })
        assertEquals(listOf("なし", "減塩食"), diets.filter { !it["isSpecialDiet"].asBoolean() }.map { it.text("name") })
        assertEquals(listOf("なし"), diets.filter { it["isNone"].asBoolean() }.map { it.text("name") })
    }

    @Test
    fun `UC-010 新しい医療機関には、撮影の装置と選択肢の最初の一覧が入っている`() {
        val admin = clinic().admin
        val devices = admin.query("imagingDevices", select = "name method").rows
        assertEquals(listOf("単純撮影", "特殊撮影", "造影剤使用撮影", "乳房撮影", "透視", "CT", "MRI"), devices.map { it.text("method") })
        val parts = admin.query("imagingOptions", "kind" to "部位", select = "name diagnosisClass hasLaterality").rows
        val trunk = "頭部 副鼻腔 耳 頸部 頸椎 胸椎 腰椎 胸部 腹部 骨盤 肩関節 肩甲骨 鎖骨 股関節".split(" ")
        val limbs = "上腕 肘関節 前腕 手関節 手 手指 大腿 膝関節 下腿 足関節 足 足趾".split(" ")
        assertEquals(trunk, parts.filter { it.text("diagnosisClass") == "頭部・胸部・腹部・脊椎" }.map { it.text("name") })
        assertEquals(limbs, parts.filter { it.text("diagnosisClass") == "その他" }.map { it.text("name") })
        assertEquals(listOf("耳", "肩関節", "肩甲骨", "鎖骨", "股関節") + limbs, parts.filter { it["hasLaterality"].asBoolean() }.map { it.text("name") })
        assertEquals("正面 側面 斜位 軸位 前屈 後屈".split(" "), admin.query("imagingOptions", "kind" to "方向", select = "name").texts("name"))
        assertEquals("立位 座位 臥位 吸気 呼気 荷重".split(" "), admin.query("imagingOptions", "kind" to "条件", select = "name").texts("name"))
    }

    @Test
    fun `BR-252 BR-018 食事の項目の名称は上書きし、足した項目と終えた項目は有効期間で決まる`() {
        val admin = clinic().admin
        val id = admin.mutate("registerMealItem", "input" to mapOf("category" to "主食", "name" to "架空の麺", "displayOrder" to 9), select = "id").recordId
        admin.mutate("updateMealItem", "id" to id, "input" to mapOf("name" to "うどん"), select = "id")
        val all = admin.query("mealItems", "category" to "主食", "includesAll" to true, select = "name").texts("name")
        assertEquals(true, "うどん" in all && "架空の麺" !in all, "古い名称は残らない")
        admin.refused("updateMealItem", "id" to id, "input" to mapOf("name" to "米飯"), select = "id")
        admin.mutate("endMealItem", "id" to id, "lastDay" to "2026-06-30", select = "id")
        assertEquals(true, "うどん" in admin.query("mealItems", "on" to "2026-06-30", select = "name").texts("name"))
        assertEquals(false, "うどん" in admin.query("mealItems", "on" to "2026-07-01", select = "name").texts("name"))
    }

    @Test
    fun `BR-252 特別食加算の対象にできるのは、治療食の項目だけである`() {
        val admin = clinic().admin
        val input = mapOf("name" to "架空の食事", "isSpecialDiet" to true)
        assertRule("BR-252", admin.refused("registerMealItem", "input" to input + ("category" to "副食"), select = "id"))
        assertRule("BR-252", admin.refused("registerMealItem", "input" to input + mapOf("category" to "治療食", "isNone" to true), select = "id"))
        admin.mutate("registerMealItem", "input" to input + ("category" to "治療食"), select = "id")
    }

    @Test
    fun `BR-253 装置には方法、性能、デジタル、届出を付け、性能は CT と MRI だけで必ず選ぶ`() {
        val admin = clinic().admin
        val saved = admin.mutate("registerImagingDevice", "input" to ct, select = "method performance isDigital facilityNotation")
        assertEquals(listOf("CT", "16 列以上 64 列未満", "架空の届出"), listOf("method", "performance", "facilityNotation").map { saved.text(it) })
        assertRule("BR-253", admin.refused("registerImagingDevice", "input" to ct + mapOf("name" to "別", "performance" to null), select = "id"))
        assertRule("BR-253", admin.refused("registerImagingDevice", "input" to ct + mapOf("name" to "別", "performance" to "架空の性能"), select = "id"))
        assertRule("BR-253", admin.refused("registerImagingDevice", "input" to ct + mapOf("name" to "別", "method" to "単純撮影"), select = "id"))
    }

    @Test
    fun `BR-018 装置を変えても、古い内容は当時の期間のまま残る`() {
        val admin = clinic().admin
        val id = admin.mutate("registerImagingDevice", "input" to ct, select = "id").recordId
        admin.mutate("changeImagingDevice", "id" to id, "effectiveFrom" to "2026-07-01", "input" to ct + ("performance" to "4 列以上 16 列未満"), select = "id")
        fun performance(on: String) = admin.query("imagingDevices", "on" to on, select = "name performance").rows.single { it.text("name") == "架空の CT" }.text("performance")
        assertEquals(listOf("16 列以上 64 列未満", "4 列以上 16 列未満"), listOf(performance("2026-06-30"), performance("2026-07-01")))
    }

    @Test
    fun `BR-253 選択肢は撮影の方法ごとに登録でき、写真診断の区分は部位だけに付ける`() {
        val admin = clinic().admin
        val breast = mapOf("kind" to "部位", "method" to "乳房撮影", "name" to "架空の部位", "diagnosisClass" to "その他", "partGroup" to "架空のまとまり", "hasLaterality" to true)
        admin.mutate("registerImagingOption", "input" to breast, select = "id")
        fun names(method: String) = admin.query("imagingOptions", "kind" to "部位", "method" to method, select = "name").texts("name")
        assertEquals(listOf(true, false), listOf("架空の部位" in names("乳房撮影"), "架空の部位" in names("CT")))
        assertRule("BR-253", admin.refused("registerImagingOption", "input" to mapOf("kind" to "部位", "name" to "別"), select = "id"))
        assertRule("BR-253", admin.refused("registerImagingOption", "input" to mapOf("kind" to "方向", "name" to "別", "hasLaterality" to true), select = "id"))
    }

    @Test
    fun `BR-254 血液製剤には、種類、単位数、容量、原材料の量をすべて付ける`() {
        val admin = clinic().admin
        Masters.register(admin, "2026-06-01", "medicines" to listOf(Masters.medicine("1", "架空の赤血球", form = "注射")))
        val input = mapOf("medicineCode" to "1", "name" to "架空の赤血球 2 単位", "dosageForms" to "注射", "unit" to "袋")
        val blood = mapOf("bloodKind" to "赤血球・全血", "bloodUnitsPerBag" to 2, "bloodVolumeMl" to 280, "bloodSourceVolumeMl" to 400)
        val select = "id bloodKind bloodUnitsPerBag bloodVolumeMl bloodSourceVolumeMl"
        for (missing in blood.keys) assertRule("BR-254", admin.refused("registerFacilityMedicine", "input" to input + (blood - missing), select = "id"))
        val saved = admin.mutate("registerFacilityMedicine", "input" to input + blood, select = select)
        assertEquals(listOf(2, 280, 400), listOf("bloodUnitsPerBag", "bloodVolumeMl", "bloodSourceVolumeMl").map { saved[it].asInt() })
        assertNull(admin.mutate("registerFacilityMedicine", "input" to input + ("name" to "ふつうの薬"), select = select).text("bloodKind"))
    }

    @Test
    fun `UC-010 A1 食事の項目、装置、選択肢を CSV でまとめて登録し、登録できない行を一覧にする`() {
        val admin = clinic().admin
        fun import(name: String, csv: String): Pair<Int, List<Int>> {
            val result = admin.mutate(name, "csv" to csv, select = "registered rejected { line reasons }")
            return result["registered"].asInt() to result["rejected"].rows.map { it["line"].asInt() }
        }
        assertEquals(1 to listOf(3, 4), import("importMealItems", "区分,名称,特別食加算の対象\n治療食,架空食,はい\nおやつ,架空,\n主食,架空の麺,はい\n"))
        assertEquals(1 to listOf(3), import("importImagingDevices", "名称,撮影の方法,デジタル,性能\n架空 A,単純撮影,はい,\n架空 B,CT,はい,\n"))
        assertEquals(1 to listOf(3), import("importImagingOptions", "種類,名称,写真診断の区分,左右\n部位,架空の部位,その他,はい\n部位,別の部位,,\n"))
    }

    @Test
    fun `UC-010 食事の項目と装置は、権限がなければ変えられず、ほかの医療機関からは見えない`() {
        val clinic = clinic()
        assertEquals("FORBIDDEN", clinic.staff().refused("registerImagingDevice", "input" to ct, select = "id").code)
        val device = clinic.admin.mutate("registerImagingDevice", "input" to ct, select = "id").recordId
        val item = clinic.admin.mutate("registerMealItem", "input" to mapOf("category" to "飲料", "name" to "架空の茶"), select = "id").recordId
        val other = clinic("別の架空病院").admin
        assertEquals(7, other.query("imagingDevices", "includesAll" to true, select = "id").size(), "自院の最初の一覧だけが見える")
        assertEquals(false, "架空の茶" in other.query("mealItems", select = "name").texts("name"))
        assertEquals("NOT_FOUND", other.refused("endImagingDevice", "id" to device, "lastDay" to "2026-06-30", select = "id").code)
        assertEquals("NOT_FOUND", other.refused("updateMealItem", "id" to item, "input" to mapOf("name" to "x"), select = "id").code)
    }
}
