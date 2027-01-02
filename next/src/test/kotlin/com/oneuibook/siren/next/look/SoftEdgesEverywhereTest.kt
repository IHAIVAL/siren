package com.oneuibook.siren.next.look

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Nothing that scrolls up and down is cut at its ends (user 2027-01-02 "모든 스크롤 바닥에 블러", "잘리는 건 뭐든 보기 싫어"): a list or a
 * column that scrolls in the sources of the phone, of the PC and of what they share has [softEdges] on its own line.
 */
class SoftEdgesEverywhereTest {
    private val scrolls = Regex("""\b(LazyColumn|LazyVerticalGrid|LazyVerticalStaggeredGrid)\s*\(|\.verticalScroll\s*\(""")

    @Test fun whatScrollsHasSoftEnds() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "ui/src/commonMain").isDirectory }
        val found = ArrayList<String>(); val bare = ArrayList<String>()
        for (dir in listOf("ui/src/commonMain/kotlin", "next/src/main/kotlin", "desktop/src/main/kotlin")) File(root, dir).walkTopDown().filter { it.extension == "kt" }.forEach { f ->
            f.readLines().forEachIndexed { i, line ->
                val code = line.trimStart()
                if (code.startsWith("import ") || code.startsWith("*") || code.startsWith("//") || !scrolls.containsMatchIn(code.substringBefore(" // "))) return@forEachIndexed
                found += f.name
                if ("softEdges(" !in code) bare += "${f.name}:${i + 1} ${code.take(120)}"
            }
        }
        assertTrue("the sources were read: $found", found.size >= 12)
        assertEquals("scrolls and is cut at its ends", emptyList<String>(), bare)
    }
}
