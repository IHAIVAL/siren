package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.art.MyCoverIo
import com.oneuibook.siren.next.art.MyMotionRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The files of the user's own covers are written over the ones there on Windows too (File.renameTo does not do that). */
class MyCoverRecordTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun `every change of the record is there after a restart, not only the first`() {
        val file = File(tmp.root, "covers.json")
        MyMotionRecord(file).run { drop("a", 1); drop("b", 2); drop("a", 3) }
        assertEquals(3L to 2L, MyMotionRecord(file).let { it.gone("a") to it.gone("b") })
    }

    @Test fun `a picture is written over the one there`() {
        val file = File(tmp.root, "cover.jpg")
        assertTrue(MyCoverIo.put(byteArrayOf(1), file) && MyCoverIo.put(byteArrayOf(2, 3), file))
        assertEquals(listOf<Byte>(2, 3), file.readBytes().toList())
    }
}
