package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import java.text.Normalizer

data class ForeignMedicineCandidateIngredient(val name: String, val strength: String?)

@GraphQLDescription("読んだ文字から作った候補。読んだ文字にないものは空にする（UC-100 A1）")
data class ForeignMedicineCandidate(
    val country: String?,
    val name: String?,
    val genericName: String?,
    val approvalNumber: String?,
    val dosageForm: String?,
    val ingredients: List<ForeignMedicineCandidateIngredient>,
)

/** 箱に印刷された文字を、項目に分ける。見出しのある行と、中国の承認番号の形だけを使い、書かれていないことは補わない */
object ForeignMedicineText {
    private const val CHINA = "中国"
    /** 中国の承認番号。繁体字で書かれたものも、同じ形にそろえる（BR-461、Q-457） */
    private val CHINESE_APPROVAL = Regex("[国國][药藥][准準]字\\s*([A-Za-z]{1,2})\\s*([0-9]{8})")
    private val LABEL = Regex("^[\\s【\\[(（]*([^:：】\\])）]{1,30}?)\\s*(?:[】\\])）]\\s*[:：]?|[:：])\\s*(.*)$")
    private val NAME = setOf("商品名", "商品名称", "商品名稱", "药品名称", "藥品名稱", "品名", "productname", "brandname", "販売名")
    private val GENERIC = setOf("通用名", "通用名称", "通用名稱", "学名", "學名", "genericname", "一般名")
    private val FORM = setOf("剂型", "劑型", "dosageform", "剤形")
    private val INGREDIENTS = setOf("成分", "成份", "主要成分", "主要成份", "有效成分", "有效成份", "活性成分", "活性成份", "activeingredient", "activeingredients", "ingredients", "有効成分")
    private val STRENGTH = Regex("\\s*[(（]?([0-9]+(?:\\.[0-9]+)?\\s*(?:mg|g|μg|µg|ug|mcg|mL|ml|%|IU|毫克|微克|克|毫升))[)）]?\\s*$")

    fun linesOf(text: String): List<String> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }

    /** 照合のために、空白、全角と半角、簡体字と繁体字の違いをそろえる */
    fun approvalNumberOf(text: String): String? =
        CHINESE_APPROVAL.find(Normalizer.normalize(text, Normalizer.Form.NFKC))?.let { "国药准字${it.groupValues[1].uppercase()}${it.groupValues[2]}" }

    fun candidateOf(lines: List<String>): ForeignMedicineCandidate {
        val approval = lines.firstNotNullOfOrNull(::approvalNumberOf)
        val labelled = lines.mapNotNull { line -> LABEL.find(line)?.let { it.groupValues[1].filterNot(Char::isWhitespace).lowercase() to it.groupValues[2].trim() } }
        fun value(labels: Set<String>) = labelled.firstOrNull { it.first in labels && it.second.isNotEmpty() }?.second
        // 見出しがなければ、最初の行を商品名の候補にする。手で名前だけを入力したときも同じ
        val headline = lines.firstOrNull()?.takeIf { LABEL.find(it) == null && approvalNumberOf(it) == null }
        return ForeignMedicineCandidate(CHINA.takeIf { approval != null }, value(NAME) ?: headline, value(GENERIC), approval, value(FORM), value(INGREDIENTS)?.let(::ingredientsOf).orEmpty())
    }

    private fun ingredientsOf(text: String): List<ForeignMedicineCandidateIngredient> = text.trimEnd('。', '.').split(Regex("[、，,；;]")).mapNotNull { part ->
        val strength = STRENGTH.find(part)
        val name = part.removeRange(strength?.range ?: IntRange.EMPTY).trim()
        ForeignMedicineCandidateIngredient(name, strength?.groupValues?.get(1)?.trim()).takeIf { name.isNotEmpty() }
    }.distinctBy { it.name }
}
