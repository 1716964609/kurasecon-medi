package com.sunlightjetrans.kurasecon.medi.common

import java.nio.charset.Charset

/**
 * 文字だけの A4 の PDF。発行したときの内容を残すために使う（NFR-048）。
 * 字体は、読む側が持つものを使う（PDF の決まりにある、埋め込まない字体）。初めは日本語の Adobe-Japan1 だけを使う
 */
object SimplePdf {
    private const val SIZE = 10
    private const val LEADING = 16
    private const val TOP = 790
    private const val LEFT = 45
    /** 1 行の幅。全角を 10、英数字を 6 と数える */
    private const val WIDTH = 500
    private const val LINES_PER_PAGE = 46

    /** 字体と、その字体にある字を調べるための文字コード。[ordering] がないものは、PDF を読むソフトが必ず持つ欧文の字体 */
    private enum class Font(val fontName: String, val encoding: String, val ordering: String?, val supplement: Int, charset: String) {
        日本語("HeiseiKakuGo-W5", "UniJIS-UTF16-H", "Japan1", 2, "windows-31j"),
        中国語簡体("STSong-Light", "UniGB-UTF16-H", "GB1", 4, "GBK"),
        中国語繁体("MSung-Light", "UniCNS-UTF16-H", "CNS1", 3, "Big5-HKSCS"),
        韓国語("HYGoThic-Medium", "UniKS-UTF16-H", "Korea1", 1, "x-windows-949"),
        欧文("Helvetica", "WinAnsiEncoding", null, 0, "windows-1252");

        private val charset: Charset = Charset.forName(charset)

        fun has(text: String): Boolean = charset.newEncoder().canEncode(text)
        fun bytes(text: String): ByteArray = if (ordering == null) text.toByteArray(charset) else text.toByteArray(Charsets.UTF_16BE)
        val resource get() = "/F${ordinal + 1} ${FIRST_FONT + ordinal * 2} 0 R"
    }

    /** 同じ字体で書く、続いた文字 */
    private class Run(val font: Font, val text: String)

    private const val FIRST_FONT = 3
    private const val MISSING = "〓"
    const val MISSING_NOTE = "$MISSING は、この PDF の字体にない字です。元の字は、画面の記録に残っています。"

    fun of(title: String, lines: List<String>): ByteArray =
        write((listOf(title, "") + lines.flatMap { it.lines() }.flatMap(::wrap)).map { listOf(Run(Font.日本語, it)) }, listOf(Font.日本語))

    /** ほかの言語の文が入る PDF。日本語の字体にない字は、その字がある字体で書く。どの字体にもない字は 〓 とし、最後にそのことを書く */
    fun multilingual(title: String, lines: List<String>): ByteArray {
        val rows = (listOf(title, "") + lines.flatMap { it.lines() }.flatMap(::wrapWords)).map(::runsOf)
        val note = if (rows.any { row -> row.any { MISSING in it.text } }) listOf("", MISSING_NOTE).map(::runsOf) else emptyList()
        return write(rows + note, Font.entries)
    }

    private fun runsOf(line: String): List<Run> {
        if (line.isNotEmpty() && Font.欧文.has(line)) return listOf(Run(Font.欧文, line))
        // 日本語などの字体では英字の間隔が詰まるので、英語の部分だけを欧文の字体で書く
        val rest = line.split(LATIN)
        val latin = LATIN.findAll(line).map { it.value }.toList()
        val font = Font.entries.firstOrNull { it.has(rest.joinToString("")) }
        return rest.flatMapIndexed { i, text -> (if (text.isEmpty()) emptyList() else if (font != null) listOf(Run(font, text)) else runsOfLetters(text)) + listOfNotNull(latin.getOrNull(i)?.let { Run(Font.欧文, it) }) }.ifEmpty { listOf(Run(Font.日本語, "")) }
    }

    private fun runsOfLetters(line: String): List<Run> {
        val runs = mutableListOf<Run>()
        line.codePoints().forEach { code ->
            val letter = String(Character.toChars(code))
            val font = runs.lastOrNull()?.font?.takeIf { it.has(letter) } ?: Font.entries.firstOrNull { it.has(letter) }
            val run = Run(font ?: Font.日本語, if (font == null) MISSING else letter)
            val last = runs.lastOrNull()
            if (last?.font == run.font) runs[runs.lastIndex] = Run(run.font, last.text + run.text) else runs += run
        }
        return runs
    }

    private fun write(rows: List<List<Run>>, fonts: List<Font>): ByteArray {
        val pages = rows.chunked(LINES_PER_PAGE)
        val firstPage = FIRST_FONT + fonts.size * 2
        val objects = mutableListOf(
            "<< /Type /Catalog /Pages 2 0 R >>",
            "<< /Type /Pages /Count ${pages.size} /Kids [${pages.indices.joinToString(" ") { "${firstPage + it * 2} 0 R" }}] >>",
        )
        for (font in fonts) {
            if (font.ordering == null) {
                objects += listOf("<< /Type /Font /Subtype /Type1 /BaseFont /${font.fontName} /Encoding /${font.encoding} >>", "null")
                continue
            }
            objects += "<< /Type /Font /Subtype /Type0 /BaseFont /${font.fontName} /Encoding /${font.encoding} /DescendantFonts [${objects.size + 2} 0 R] >>"
            objects += "<< /Type /Font /Subtype /CIDFontType0 /BaseFont /${font.fontName} /CIDSystemInfo << /Registry (Adobe) /Ordering (${font.ordering}) /Supplement ${font.supplement} >> /DW 1000 /W [1 95 600] " +
                "/FontDescriptor << /Type /FontDescriptor /FontName /${font.fontName} /Flags 4 /FontBBox [-92 -250 1010 922] /ItalicAngle 0 /Ascent 752 /Descent -221 /CapHeight 737 /StemV 114 >> >>"
        }
        pages.forEachIndexed { i, page ->
            var current = Font.日本語
            val text = page.joinToString("\n") { row ->
                row.joinToString(" ") { run -> (if (run.font == current) "" else "/F${run.font.ordinal + 1} $SIZE Tf ").also { current = run.font } + "<${hex(run.font.bytes(run.text))}> Tj" } + " T*"
            }
            val content = "BT /F1 $SIZE Tf $LEADING TL $LEFT $TOP Td\n$text\nET"
            objects += "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << ${fonts.joinToString(" ") { it.resource }} >> >> /Contents ${firstPage + 1 + i * 2} 0 R >>"
            objects += "<< /Length ${content.length} >>\nstream\n$content\nendstream"
        }
        val out = StringBuilder("%PDF-1.4\n")
        val offsets = objects.mapIndexed { i, body -> out.length.also { out.append("${i + 1} 0 obj\n$body\nendobj\n") } }
        val start = out.length
        out.append("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n")
        offsets.forEach { out.append("%010d 00000 n \n".format(it)) }
        out.append("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$start\n%%EOF\n")
        return out.toString().toByteArray(Charsets.US_ASCII)
    }

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02X".format(it) }

    private fun widthOf(code: Int) = if (code in 0x20..0x7E) 6 else 10

    private fun wrap(line: String): List<String> {
        if (line.isEmpty()) return listOf("")
        val rows = mutableListOf(StringBuilder())
        var width = 0
        line.codePoints().forEach { code ->
            val own = widthOf(code)
            if (width + own > WIDTH) { rows += StringBuilder(); width = 0 }
            rows.last().appendCodePoint(code)
            width += own
        }
        return rows.map { "$it" }
    }

    /** 英語などの単語の途中では折り返さない。1 行より長い単語だけは、途中で折り返す */
    private fun wrapWords(line: String): List<String> {
        val rows = mutableListOf("")
        for (part in WORD.findAll(line).map { it.value }) {
            val joined = rows.last() + part
            if (joined.trimEnd().codePoints().map(::widthOf).sum() <= WIDTH) { rows[rows.lastIndex] = joined; continue }
            val pieces = wrap(part)
            if (rows.last().isBlank()) rows.removeLast()
            rows += pieces
        }
        return rows.ifEmpty { listOf("") }
    }

    /** 英字を含む、続いた英数字と記号 */
    private val LATIN = Regex("[!-~]*[A-Za-z][!-~]*(?: [!-~]+)*")
    private val WORD = Regex("[!-~\u00C0-\u024F\u1E00-\u1EFF]+ *|.")
}
