package com.oneuibook.siren.next.desktop

import android.content.FilePreferences
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PcLibraryTest {
    @get:Rule val dir = TemporaryFolder()

    @Before fun find() = Libraries.find()

    /** A folder chosen in the very moment a reading began was forgotten until the next start (seen once on CI's Windows). */
    @Test fun aFolderChosenWhileAReadingBeginsStays() {
        val lib = PcLibrary(dir.newFolder("app"), FilePreferences(File(dir.root, "p.json"))) { "?" }
        val music = listOf(dir.newFolder("a").path, dir.newFolder("b").path)
        try {
            repeat(3000) { i ->
                val l = listOf(music[i % 2])
                lib.reload()
                lib.useFolders(l)
                assertEquals("time $i", l, lib.scan.value.folders)
                if (i % 10 == 0) Thread.sleep(1)
                assertEquals("time $i, a little later", l, lib.scan.value.folders)
            }
        } finally { lib.close() }
    }
}
