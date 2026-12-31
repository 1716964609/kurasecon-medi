package com.sunlightjetrans.kurasecon.medi.billing

import java.text.Normalizer
import java.util.Locale

/** 語句を探す文章。全角と半角、大文字と小文字、ひらがなとカタカナの違いは無視する（BR-422） */
class SearchableText(original: String) {
    private val normalized = StringBuilder()

    /** そろえた後の 1 文字ごとの、元の文章の中の始まりと終わり */
    private val starts = mutableListOf<Int>()
    private val ends = mutableListOf<Int>()

    init {
        // 図と写真の行は本文ではない。長さを変えずに空白にし、元の位置を保つ
        val text = IMAGE.replace(original) { " ".repeat(it.value.length) }
        var start = 0
        while (start < text.length) {
            var end = start + Character.charCount(text.codePointAt(start))
            // 半角の「ｶﾞ」のように、2 文字で 1 文字になるものは、まとめてそろえる
            while (end < text.length && isMark(text[end])) end++
            for (char in unify(text.substring(start, end))) {
                normalized.append(char)
                starts += start
                ends += end
            }
            start = end
        }
    }

    operator fun contains(keyword: String): Boolean = unify(keyword).let { it.isNotBlank() && normalized.contains(it) }

    /** 語句があった、すべての位置。終わりは含まない */
    fun positionsOf(keyword: String): List<IntRange> {
        val word = unify(keyword)
        if (word.isBlank()) return emptyList()
        return generateSequence(normalized.indexOf(word).takeIf { it >= 0 }) { from -> normalized.indexOf(word, from + word.length).takeIf { it >= 0 } }
            .map { starts[it] until ends[it + word.length - 1] }.toList()
    }

    companion object {
        private val IMAGE = Regex("patient-file:[0-9]+")

        private fun isMark(char: Char) = char == 'ﾞ' || char == 'ﾟ' || Character.getType(char) == Character.NON_SPACING_MARK.toInt()

        fun unify(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT).map { if (it in 'ァ'..'ヶ') it - KANA_DISTANCE else it }.joinToString("")

        private const val KANA_DISTANCE = 'ァ' - 'ぁ'

        /** 1 行に一つずつ書いた語句 */
        fun wordsIn(keywords: String): List<String> = keywords.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinctBy(::unify)
    }
}
