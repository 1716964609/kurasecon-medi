package com.sunlightjetrans.kurasecon.medi.order

import kotlin.test.Test
import kotlin.test.assertEquals

/** 箱の文字から作る候補（UC-100 手順 3）。薬の名前は、すべて架空のもの */
class ForeignMedicineTextTest {
    private fun ingredients(vararg lines: String) = ForeignMedicineText.candidateOf(lines.toList()).ingredients.map { it.name to it.strength }
    private fun names(vararg lines: String) = ForeignMedicineText.candidateOf(lines.toList()).let { it.name to it.genericName }

    @Test
    fun `UC-100 折り返した文をつなげ、前置きと添加剤を外して、成分と含量に分ける`() {
        assertEquals(
            listOf<Pair<String, String?>>("架空洛芬" to "0.4克"),
            ingredients("【成份】本品每粒含主要成份架空洛芬0.4克。辅料为：糖、淀粉、", "硬脂酸、聚乙烯吡咯烷酮。", "【性状】本品为硬胶囊"),
        )
        assertEquals(listOf<Pair<String, String?>>("架空西林" to null), ingredients("成份：本品主要成份为：架空西林。"))
        assertEquals(
            listOf<Pair<String, String?>>("架空氨基酚" to "325毫克", "架空麻黄碱" to "30毫克", "架空那敏" to "2毫克"),
            ingredients("【成份】本品为复方制剂，其组份为：每片含架空氨基酚325毫克、架空麻黄碱30毫克、", "架空那敏2毫克。"),
        )
        assertEquals(listOf<Pair<String, String?>>("架空乙酰胺" to "0.25g", "架空那敏" to "2mg"), ingredients("成分：架空乙酰胺 0.25g、架空那敏 2mg"))
        assertEquals(listOf<Pair<String, String?>>("Kakuol" to "200 mg"), ingredients("Active ingredients: Each tablet contains Kakuol 200 mg. Inactive ingredients: starch"))
    }

    @Test
    fun `UC-100 前置きや添加剤が次の行に分かれていても、同じように取り出す`() {
        val kakuprofen = listOf<Pair<String, String?>>("架空洛芬" to "0.4克")
        assertEquals(kakuprofen, ingredients("【成份】", "本品每粒含：架空洛芬0.4克。", "辅料为：淀粉"))
        assertEquals(kakuprofen, ingredients("【成份】每袋含架空洛芬0.4克，輔料：糖、淀粉"))
        assertEquals(kakuprofen, ingredients("【成份】每袋含架空洛芬", "0.4克", "国药准字H00000000", "架空那敏 2mg"))
        assertEquals(listOf<Pair<String, String?>>("Kakuol" to "200 mg", "Kakuzine" to "5 mg"), ingredients("Active ingredients: Each film-coated tablet contains", "Kakuol 200 mg and", "Kakuzine 5 mg", "Excipients: starch"))
    }

    @Test
    fun `UC-100 含量の桁のコンマと、量あたりの書き方を崩さず、塩の換算を別の成分にしない`() {
        assertEquals(listOf<Pair<String, String?>>("Kakuol" to "1,000 mg", "Kakuzine" to "5 mg"), ingredients("Active ingredients: Kakuol 1,000 mg, Kakuzine 5 mg"))
        assertEquals(listOf<Pair<String, String?>>("Kakuol" to "200 mg/5 ml"), ingredients("Active ingredient: Each 5 ml contains Kakuol 200 mg/5 ml"))
        assertEquals(listOf<Pair<String, String?>>("架空洛芬钠" to "5mg"), ingredients("成分：架空洛芬钠5mg（相当于架空洛芬4mg）"))
        assertEquals(listOf<Pair<String, String?>>("架空素B12" to "5μg"), ingredients("成分：架空素B12 (5μg)"))
    }

    @Test
    fun `UC-100 A1 分けられない文は候補に入れず、规格 の数字と会社の名前を使わない`() {
        assertEquals(emptyList(), ingredients("【成份】" + "架空".repeat(21)))
        assertEquals(listOf<Pair<String, String?>>("架空".repeat(20) to null), ingredients("【成份】" + "架空".repeat(20)))
        assertEquals(emptyList(), ingredients("【成份】本品为复方制剂。", "【规格】0.4克"))
        assertEquals(listOf<Pair<String, String?>>("架空西林" to null), ingredients("成份：架空西林", "规格：0.5g", "架空那敏"))
        assertEquals(listOf<Pair<String, String?>>("架空西林" to null), ingredients("成份：架空西林", "架空制药有限公司"))
        assertEquals(listOf<Pair<String, String?>>("Kakuol" to "200 mg"), ingredients("Active ingredients: Kakuol 200 mg", "Keep out of reach of children"))
    }

    @Test
    fun `UC-100 一般名の見出しがなければ、2～4 行目の剤形で終わる行を一般名の候補にする`() {
        assertEquals("Kakubid" to "Kakuprofen Sustained Release Capsules", names("Kakubid", "Kakuprofen Sustained Release Capsules"))
        assertEquals("架空必得" to "架空洛芬缓释胶囊", names("架空必得", "KAKUBID", "架空洛芬缓释胶囊", "架空那敏片"))
        assertEquals("架空必得" to "架空酚片", names("架空必得", "架空洛芬胶囊", "通用名称：架空酚片"), "見出しがあれば、そちらを使う")
    }

    @Test
    fun `UC-100 A1 商品名と同じ行、数と剤形だけの行、5 行目から後、成分の続きの行は、一般名にしない`() {
        assertEquals<Pair<String?, String?>>("架空酚片" to null, names("架空酚片"))
        assertEquals<Pair<String?, String?>>("架空酚片" to null, names("架空酚片", "架空酚片"))
        assertEquals<Pair<String?, String?>>("Kakubid" to null, names("Kakubid", "24 Tablets", "Film-coated Tablets", "12片"))
        assertEquals<Pair<String?, String?>>("Kakubid" to null, names("Kakubid", "a", "b", "c", "架空洛芬胶囊"))
        assertEquals<Pair<String?, String?>>("Kakubid" to null, names("Kakubid", "成分：架空酚", "架空胶囊"))
        assertEquals<Pair<String?, String?>>("Kakubid" to null, names("Kakubid", "每次2片", "本品为硬胶囊"))
    }
}
