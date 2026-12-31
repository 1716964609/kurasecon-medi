package com.sunlightjetrans.kurasecon.medi.common

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class SimplePdfTest {
    private fun hexOf(text: String) = text.toByteArray(Charsets.UTF_16BE).joinToString("") { "%02X".format(it) }

    /** 行ごとの文字。5 番目の字体だけが、1 文字 1 バイトの欧文 */
    private fun rowsOf(pdf: String): List<String> {
        var font = "/F1"
        return pdf.lines().filter { it.endsWith(" T*") }.map { row ->
            Regex("(/F[0-9])|<([0-9A-F]*)> Tj").findAll(row).joinToString("") { m ->
                if (m.groupValues[1].isNotEmpty()) "".also { font = m.groupValues[1] }
                else String(m.groupValues[2].chunked(2).map { it.toInt(16).toByte() }.toByteArray(), if (font == "/F5") charset("windows-1252") else Charsets.UTF_16BE)
            }
        }
    }

    private fun pdf(vararg lines: String) = String(SimplePdf.multilingual("架空の説明の記録", lines.toList()), Charsets.US_ASCII)

    @Test
    fun `UC-101 中国語の簡体と繁体、英語の字を、その字がある字体で書く`() {
        val lines = listOf("把一根细管从嘴里放进去，观察胃的内部。", "極少數情況下，喉嚨或胃可能會出血。", "檢查後嘅注意事項", "We put a thin tube through your mouth.", "日本語と简体が混じる行")
        val text = pdf(*lines.toTypedArray())
        assertEquals(lines, rowsOf(text).drop(2))
        assertContains(text, "/F2 10 Tf <${hexOf(lines[0])}> Tj")
        assertEquals(false, SimplePdf.MISSING_NOTE in rowsOf(text))
    }

    @Test
    fun `UC-101 どの字体にもない字は、黙って欠けさせず、印と注意を書く`() {
        val text = pdf("ไทย")
        assertContains(text, hexOf("〓〓〓"))
        assertEquals(SimplePdf.MISSING_NOTE, rowsOf(text).last())
    }

    @Test
    fun `UC-104 日本語の行に混ざった英語は、欧文の字体で書く`() {
        val line = "氏名 / Name　KAKUU SHAOMING　2026-06-15"
        val text = pdf(line)
        assertEquals(line, rowsOf(text).last())
        assertContains(text, "/F5 10 Tf <${"KAKUU SHAOMING".toByteArray().joinToString("") { "%02X".format(it) }}> Tj")
    }

    @Test
    fun `UC-101 英語の単語の途中では折り返さない`() {
        val sentence = List(20) { "stomach" }.joinToString(" ")
        val rows = rowsOf(pdf(sentence)).drop(2)
        assertEquals(true, rows.all { row -> row.trim().split(" ").all { it == "stomach" } }, "$rows")
        assertEquals(20, rows.sumOf { it.trim().split(" ").size })
    }
}
