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

/**
 * 箱に印刷された文字を、項目に分ける。見出し、中国の承認番号の形、剤形の語だけを手がかりにし、書かれていないことは補わない。
 * 崩れた候補より空のほうが直しやすいので、分けられなかった文は候補にしない（Q-478、Q-518～520）。
 */
object ForeignMedicineText {
    private const val CHINA = "中国"
    /** 中国の承認番号。繁体字で書かれたものも、同じ形にそろえる（BR-461、Q-457） */
    private val CHINESE_APPROVAL = Regex("[国國][药藥][准準]字\\s*([A-Za-z]{1,2})\\s*([0-9]{8})")
    private val LABEL = Regex("^[\\s【\\[(（]*([^:：】\\])）]{1,30}?)\\s*(?:[】\\])）]\\s*[:：]?|[:：])\\s*(.*)$")
    private val NAME = setOf("商品名", "商品名称", "商品名稱", "药品名称", "藥品名稱", "品名", "productname", "brandname", "販売名")
    private val GENERIC = setOf("通用名", "通用名称", "通用名稱", "学名", "學名", "genericname", "一般名")
    private val FORM = setOf("剂型", "劑型", "dosageform", "剤形")
    private val INGREDIENTS = setOf("成分", "成份", "主要成分", "主要成份", "有效成分", "有效成份", "活性成分", "活性成份", "activeingredient", "activeingredients", "ingredients", "有効成分")
    /** 項目の終わりになる見出し。「：」の形は、前置きのこともあるので [endsIngredients] で見分ける */
    private val BRACKET_HEADING = Regex("^\\s*[【\\[][^】\\]]{1,30}[】\\]]")
    private val COLON_HEADING = Regex("^([^:：]{1,40})[:：]")
    private val CJK_SEPARATOR = Regex("[、，；。]")
    private val COMPANY = Regex("公司|Co\\.,?\\s*Ltd|\\bInc\\.?$", RegexOption.IGNORE_CASE)

    private val EXCIPIENTS = Regex("[辅輔]料|添加[剂劑物]|[赋賦]形[剂劑]|非活性成[分份]|(?:in|non-?)active\\s+ingredients?|other\\s+ingredients?|excipients?", RegexOption.IGNORE_CASE)

    private const val CHINESE_UNIT = "(?:片|粒|袋|支|丸|瓶|包|颗|顆|枚|贴|貼|毫升|克|ml|g)"
    private const val ENGLISH_UNIT = "(?:tablets?|caplets?|capsules?|sachets?|packets?|pills?|vials?|ampoules?|bottles?|suppositor(?:y|ies)|doses?|ml|g)"

    /** 成分の名前の前に付く決まり文句。二つ以上続くことがあるので、なくなるまで外す */
    private val PREAMBLE = Regex(
        "^\\s*(?:" + listOf(
            "本[品药藥](?:[为為是系係])?[复複復]方制[剂劑]",
            "(?:本[品药藥])?每\\s*[0-9.]*\\s*$CHINESE_UNIT(?:中|内|內)?(?:主要)?含有?(?:以下|下列)?(?:主要|有效|活性)?(?:成[分份])?[为為是]?",
            "(?:本[品药藥]|其)?(?:所含|含有?)?(?:以下|下列)?(?:主要|有效|活性)?(?:成[分份]|[组組][分份成])(?:及其?含量)?(?:[为為是]|包括)?",
            "本[品药藥](?:主要)?(?:含有?|[为為是系係])",
            "(?:each|every|per)\\s+(?:[^\\s,;]+\\s+){0,4}?$ENGLISH_UNIT\\s+contains?\\b",
            "(?:active\\s+)?ingredients?\\b(?:\\s+(?:is|are)\\b)?",
            "contains?\\b",
        ).joinToString("|") + ")\\s*[:：]?\\s*",
        RegexOption.IGNORE_CASE,
    )
    /** かっこの中と、桁を区切るコンマでは分けない */
    private val SEPARATOR = Regex("(?:[、；;。]|(?<![0-9])[,，]|[,，](?![0-9]{3}))(?![^(（]*[)）])")
    /** 塩の量を、もとの成分の量に直した説明。別の成分ではない */
    private val EQUIVALENT = Regex("[(（][^()（）]*(?:相[当當][于於]|equivalent|[按以][^()（）]*[计計])[^()（）]*[)）]", RegexOption.IGNORE_CASE)
    private val STRENGTH = Regex(
        "(?:[0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(?:\\.[0-9]+)?\\s*(?:(?:mg|mcg|μg|µg|ug|g|ml|IU)(?![A-Za-z])|[%％]|毫克|微克|克|毫升|[万萬]?(?:[国國][际際])?[单單]位)" +
            "(?:\\s*/\\s*[0-9.]*\\s*(?:mg|g|ml|毫升|毫克|克|$ENGLISH_UNIT|片|粒|袋|支|丸|瓶)(?![A-Za-z]))?",
        RegexOption.IGNORE_CASE,
    )
    private val CONJUNCTION = Regex("^(?:and\\b|&|及|与|與)\\s*", RegexOption.IGNORE_CASE)
    /** 名前ではなく、文が残っている印 */
    private val SENTENCE = Regex("[:：]|本[品药藥]|成[分份]|相[当當][于於]|\\bcontains?\\b|\\bequivalent\\b", RegexOption.IGNORE_CASE)
    private const val MAX_NAME_LENGTH = 40

    private val FORM_ENDING = Regex(
        "(?:\\b(?:tablets?|caplets?|capsules?|granules?|syrup|cream|ointment|gel|suspension|oral\\s+solution|injection|drops)|" +
            "片|[胶膠]囊|[颗顆]粒|丸|口服液|[软軟]膏|乳膏|凝[胶膠]|糖[浆漿]|滴眼液|注射液)$",
        RegexOption.IGNORE_CASE,
    )
    /** 剤形を説明するだけの語。これしかない行は、一般名ではない */
    private val FORM_MODIFIER = Regex(
        "\\b(?:film|sugar|enteric)[\\s-]*coated\\b|\\b(?:sustained|extended|controlled|prolonged|delayed|modified)[\\s-]*release\\b|\\b(?:chewable|effervescent|dispersible|soft|hard|oral)\\b|" +
            "[缓緩控][释釋]|[肠腸]溶|薄膜衣|糖衣|分散|咀嚼|泡[腾騰]|口服|外用|[软軟硬]",
        RegexOption.IGNORE_CASE,
    )
    private val NOT_GENERIC = Regex("[，,。、；;]|^本[品药藥]|^每|^\\s*(?:take|each|contains?)\\b", RegexOption.IGNORE_CASE)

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
        val ingredients = ingredientBlocks(lines)
        val name = value(NAME) ?: headline
        val generic = value(GENERIC) ?: genericLine(lines, name, ingredients.flatMap { it.rows }.toSet())
        return ForeignMedicineCandidate(CHINA.takeIf { approval != null }, name, generic, approval, value(FORM), ingredients.firstOrNull()?.let { ingredientsOf(it.text) }.orEmpty())
    }

    private class Block(val text: String, val rows: IntRange)

    /** 成分の見出しから、次の見出しの前までをつなげる。箱では、文が途中で折り返される */
    private fun ingredientBlocks(lines: List<String>): List<Block> = lines.indices.mapNotNull { start ->
        val (label, first) = LABEL.find(lines[start])?.destructured ?: return@mapNotNull null
        if (label.filterNot(Char::isWhitespace).lowercase() !in INGREDIENTS) return@mapNotNull null
        val following = lines.drop(start + 1).takeWhile { !endsIngredients(it) }
        Block((listOf(first) + following).reduce(::join).trim(), start..start + following.size).takeIf { it.text.isNotEmpty() }
    }

    private fun endsIngredients(line: String): Boolean {
        if (approvalNumberOf(line) != null || BRACKET_HEADING.containsMatchIn(line) || COMPANY.containsMatchIn(line)) return true
        val label = COLON_HEADING.find(line)?.groupValues?.get(1) ?: return false
        // 「每片含：」「淀粉、辅料为：」は、見出しではなく文の続き
        return !PREAMBLE.containsMatchIn(label) && !CJK_SEPARATOR.containsMatchIn(label) && !EXCIPIENTS.containsMatchIn(label)
    }

    /** 英語の行は空白でつなぎ、漢字の行はそのままつなぐ */
    private fun join(before: String, after: String): String {
        val isWestern = before.isNotEmpty() && after.isNotEmpty() && before.last().code < 0x80 && after.first().code < 0x80
        return if (isWestern) "$before $after" else before + after
    }

    private fun ingredientsOf(text: String): List<ForeignMedicineCandidateIngredient> {
        val active = text.substring(0, EXCIPIENTS.find(text)?.range?.first ?: text.length).replace(EQUIVALENT, " ")
        return active.split(SEPARATOR).flatMap { pairsOf(withoutPreamble(it)) }.distinctBy { it.name }
    }

    private tailrec fun withoutPreamble(text: String): String {
        val rest = text.replaceFirst(PREAMBLE, "")
        return if (rest == text) text else withoutPreamble(rest)
    }

    /** 「名前 含量」の並びに分ける。含量の後に残った文は、名前にしない */
    private fun pairsOf(part: String): List<ForeignMedicineCandidateIngredient> {
        val strengths = STRENGTH.findAll(part).toList()
        if (strengths.isEmpty()) return listOfNotNull(nameOf(part)?.let { ForeignMedicineCandidateIngredient(it, null) })
        var from = 0
        return strengths.mapNotNull { strength ->
            val name = nameOf(part.substring(from, strength.range.first))
            from = strength.range.last + 1
            name?.let { ForeignMedicineCandidateIngredient(it, strength.value.trim()) }
        }
    }

    private fun nameOf(text: String): String? = text.trim().trimStart(')', '）').trim().replaceFirst(CONJUNCTION, "")
        .trimEnd { it.isWhitespace() || it in "(（:：.…·" }
        .takeIf { name -> name.length <= MAX_NAME_LENGTH && name.any(Char::isLetter) && !SENTENCE.containsMatchIn(name) }

    /** 見出しがないとき、商品名の下にある、剤形の語で終わる行を一般名の候補にする */
    private fun genericLine(lines: List<String>, name: String?, ingredientRows: Set<Int>): String? = (1..3).firstNotNullOfOrNull { row ->
        lines.getOrNull(row)?.trim()?.takeIf { line ->
            val form = FORM_ENDING.find(line)
            form != null && row !in ingredientRows && line != name?.trim() && LABEL.find(line) == null && !NOT_GENERIC.containsMatchIn(line) &&
                // 「12片」「Film-coated Tablets」は、数と剤形だけなので名前ではない
                !line.substring(0, form.range.first).trimEnd().let { it.isEmpty() || it.last().isDigit() } && line.substring(0, form.range.first).replace(FORM_MODIFIER, "").any(Char::isLetter)
        }
    }
}
