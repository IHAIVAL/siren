package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.ui.MenuEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A tap on a line of artists: nowhere, to the one, or a menu of the several. */
class ArtistPickTest {
    private val opened = ArrayList<String>()
    private var asked: List<MenuEntry>? = null
    private fun go(vararg names: String) = ArtistPick.go(names.map { ByArtist(it, "u:$it") }, { opened += it.uri }) { asked = it }

    @Test fun noneIsNothing() {
        go()
        assertEquals(emptyList<String>(), opened); assertNull(asked)
    }

    @Test fun oneOpensAtOnce() {
        go("Tyler, The Creator")
        assertEquals(listOf("u:Tyler, The Creator"), opened); assertNull(asked)
    }

    @Test fun ofSeveralThePickedOneOpens() {
        go("Jeremy Quartus", "n-buna")
        assertEquals("not before one is picked", emptyList<String>(), opened)
        assertEquals("as the line names them", listOf("Jeremy Quartus", "n-buna"), asked!!.map { it.title })
        asked!![1].run()
        assertEquals(listOf("u:n-buna"), opened)
    }
}
