package com.sunlightjetrans.kurasecon.medi.common

/**
 * 文字だけの A4 の PDF。発行したときの内容を残すために使う（NFR-048）。
 * 日本語は、読む側が持つ字体で表示する（PDF の決まりの、埋め込まない Adobe-Japan1 の字体）
 */
object SimplePdf {
    private const val SIZE = 10
    private const val LEADING = 16
    private const val TOP = 790
    private const val LEFT = 45
    /** 1 行の幅。全角を 10、英数字を 6 と数える */
    private const val WIDTH = 500
    private const val LINES_PER_PAGE = 46

    fun of(title: String, lines: List<String>): ByteArray {
        val pages = (listOf(title, "") + lines.flatMap { it.lines() }.flatMap(::wrap)).chunked(LINES_PER_PAGE)
        val objects = mutableListOf(
            "<< /Type /Catalog /Pages 2 0 R >>",
            "<< /Type /Pages /Count ${pages.size} /Kids [${pages.indices.joinToString(" ") { "${5 + it * 2} 0 R" }}] >>",
            "<< /Type /Font /Subtype /Type0 /BaseFont /HeiseiKakuGo-W5 /Encoding /UniJIS-UTF16-H /DescendantFonts [4 0 R] >>",
            "<< /Type /Font /Subtype /CIDFontType0 /BaseFont /HeiseiKakuGo-W5 /CIDSystemInfo << /Registry (Adobe) /Ordering (Japan1) /Supplement 2 >> /DW 1000 /W [1 95 600] " +
                "/FontDescriptor << /Type /FontDescriptor /FontName /HeiseiKakuGo-W5 /Flags 4 /FontBBox [-92 -250 1010 922] /ItalicAngle 0 /Ascent 752 /Descent -221 /CapHeight 737 /StemV 114 >> >>",
        )
        pages.forEachIndexed { i, page ->
            val text = page.joinToString("\n") { "<${hex(it)}> Tj T*" }
            val content = "BT /F1 $SIZE Tf $LEADING TL $LEFT $TOP Td\n$text\nET"
            objects += "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 3 0 R >> >> /Contents ${6 + i * 2} 0 R >>"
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

    private fun hex(text: String) = text.toByteArray(Charsets.UTF_16BE).joinToString("") { "%02X".format(it) }

    private fun wrap(line: String): List<String> {
        if (line.isEmpty()) return listOf("")
        val rows = mutableListOf(StringBuilder())
        var width = 0
        line.codePoints().forEach { code ->
            val own = if (code in 0x20..0x7E) 6 else 10
            if (width + own > WIDTH) { rows += StringBuilder(); width = 0 }
            rows.last().appendCodePoint(code)
            width += own
        }
        return rows.map { "$it" }
    }
}
