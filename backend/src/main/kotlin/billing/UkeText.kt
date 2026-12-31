package com.sunlightjetrans.kurasecon.medi.billing

import java.math.BigDecimal
import java.nio.charset.Charset
import java.text.Normalizer

/** 請求ファイルに書ける文字（BR-204）。漢字の項目は、JIS X 0208 の全角文字だけにする（C-039） */
object UkeText {
    val CHARSET: Charset = Charset.forName("Shift_JIS")
    private val HALF_KANA = Regex("[\\uFF61-\\uFF9F]+")
    private val ALPHANUMERIC = Regex("[0-9A-Za-z/.()\\- ]*")

    /** 同じ字とみなせる、受理される文字 */
    private val SUBSTITUTES = mapOf(
        '～' to '〜', '－' to '−', '∥' to '‖', '￠' to '¢', '￡' to '£', '￢' to '¬', '―' to '—', '—' to '―', '＂' to '”', '＇' to '’', '＼' to '￥',
        '髙' to '高', '﨑' to '崎', '德' to '徳', '濵' to '浜', '栁' to '柳', '瀨' to '瀬', '增' to '増', '邉' to '辺',
    )

    /** 置き換える字がないとき */
    private const val UNKNOWN = '〓'

    fun wide(text: String, limit: Int = Int.MAX_VALUE): String {
        val encoder = CHARSET.newEncoder()
        fun isWritable(char: Char) = char.code >= 0x80 && char !in '｡'..'ﾟ' && encoder.canEncode(char)
        fun convert(char: Char): String {
            val wide = when (char) {
                ' ', '\u00A0' -> '\u3000'
                in '!'..'~' -> char + 0xFEE0
                else -> char
            }
            if (isWritable(wide)) return "$wide"
            SUBSTITUTES[wide]?.takeIf(::isWritable)?.let { return "$it" }
            if (wide.isISOControl()) return ""
            val plain = Normalizer.normalize("$wide", Normalizer.Form.NFKC)
            return if (plain == "$wide" || plain == "$char") "$UNKNOWN" else plain.map(::convert).joinToString("")
        }
        val composed = Normalizer.normalize(text, Normalizer.Form.NFC).replace(HALF_KANA) { Normalizer.normalize(it.value, Normalizer.Form.NFKC) }
        return composed.replace("𠮷", "吉").replace(Regex("[\\uD800-\\uDBFF][\\uDC00-\\uDFFF]"), "$UNKNOWN").map(::convert).joinToString("").trimEnd('\u3000').take(limit)
    }

    /** 英数の項目か、漢字の項目か。混ぜて書かない */
    fun alphanumericOrWide(text: String, limit: Int): String {
        val half = Normalizer.normalize(text.trim(), Normalizer.Form.NFKC)
        return if (ALPHANUMERIC.matches(half)) half.take(limit) else wide(text.trim(), limit)
    }

    /** 小数点以下の、要らない 0 を付けない */
    fun number(value: BigDecimal): String = value.stripTrailingZeros().toPlainString()
}
