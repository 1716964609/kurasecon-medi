package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.demo.DemoScore
import java.math.BigDecimal
import java.nio.charset.Charset
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.name
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue

/** 手元のフォルダ（backend/local-masters）にある国のファイルとの突き合わせ。フォルダがなければ飛ばす。ファイルの中身は、答えに出さない */
class Uc005LocalMastersTest {
    @Test
    fun `UC-005 告示から作った点数表は、国のマスターと同じコードの点数がすべて一致する`() {
        val official = procedures()
        val coded = DemoScore.officialPoints()
        val missing = coded.keys.count { it !in official }
        val different = coded.filter { (code, points) -> official[code]?.let { it.compareTo(points) != 0 } == true }.keys
        println("国のマスターとの突き合わせ：${coded.size} 件のうち、一致 ${coded.size - missing - different.size} 件、違い ${different.size} 件、国のマスターにない ${missing} 件")
        assertEquals(emptySet(), different)
        assertEquals(0, missing)
        assertTrue(coded.size > 5000)
    }

    /** 項番 3 のコードと、項番 12 の点数 */
    private fun procedures(): Map<String, BigDecimal> {
        val folder = Path.of("local-masters")
        val file = if (Files.isDirectory(folder)) Files.list(folder).use { files -> files.filter { Regex("s_\\d{8}\\.csv").matches(it.name) }.toList() }.maxByOrNull { it.name } else null
        if (file == null) println("backend/local-masters に診療行為マスターがないので、突き合わせを飛ばしました")
        assumeTrue(file != null)
        return Files.readAllLines(file!!, Charset.forName("windows-31j")).associate { line -> line.split(",").let { it[2].trim('"') to BigDecimal(it[11].trim('"')) } }
    }
}
