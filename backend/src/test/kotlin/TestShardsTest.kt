package com.sunlightjetrans.kurasecon.medi

import java.io.File
import java.lang.reflect.Modifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** テストを何組かに分けて動かすときの、組の分け方（build.gradle.kts の shardsOf） */
class TestShardsTest {
    @Test
    fun `NFR-044 テストを四つの組に分けると、すべてのテストのクラスが、どれか一つの組だけに入る`() {
        val shards = File(System.getProperty("testShards")).readLines().map { it.split(' ') }.groupBy({ it[0].toInt() }, { it[1] })
        assertEquals(setOf(1, 2, 3, 4), shards.keys)
        val all = shards.values.flatten()
        assertEquals(emptyList(), all.groupBy { it }.filterValues { it.size > 1 }.keys.toList(), "二つの組に入っている")
        assertEquals(emptySet(), classesWithTests() - all.toSet(), "どの組にも入っていない")
        val sizes = shards.values.map { names -> names.count { it.endsWith("Test") } }
        assertTrue(sizes.max() - sizes.min() <= 1, "組の大きさ：$sizes")
    }

    private fun classesWithTests(): Set<String> {
        val root = File(javaClass.protectionDomain.codeSource.location.toURI())
        val names = root.walk().filter { it.extension == "class" }.map { it.relativeTo(root).path.removeSuffix(".class").replace(File.separatorChar, '.') }
        return names.filter { name -> Class.forName(name, false, javaClass.classLoader).let { type -> !Modifier.isAbstract(type.modifiers) && type.methods.any { it.isAnnotationPresent(Test::class.java) } } }.map { it.substringBefore('$') }.toSet()
    }
}
