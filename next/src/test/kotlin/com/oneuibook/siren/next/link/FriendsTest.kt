package com.oneuibook.siren.next.link

import android.content.Context
import com.oneuibook.siren.next.core.ffi.Friend
import com.oneuibook.siren.next.core.ffi.Peer
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Who the user's Sirens are on Spotify Connect, told by themselves and by others, and kept. */
@RunWith(RobolectricTestRunner::class)
class FriendsTest {
    private val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("friends", Context.MODE_PRIVATE)
    private val living = Friend("0000pcpc1", "거실PC", "PC", "", "Siren PC (6167)")
    private fun phone(vararg others: Friend) = Peer("phonephone", "S20", "PHONE", others = others.toList())

    @Test fun aPcAnotherDeviceTellsOfIsKnownAndKept() {
        val f = Friends(prefs)
        val me = living.copy(id = "0000pcpc2", name = "MY-LAPTOP")
        f.hear(listOf(phone(living, me)), me.id)
        assertEquals("not itself, and not a phone with no player told", listOf(living), f.all.value)
        // (the phone is gone; the app starts again)
        f.hear(emptyList(), me.id)
        assertEquals(listOf(living), Friends(prefs).all.value)
        // (a new name takes the old one's place, and its own word goes before another's)
        val renamed = living.copy(name = "서재PC")
        f.hear(listOf(phone(living), Peer(living.id, renamed.name, "PC", spotifyName = living.spotifyName)), me.id)
        assertEquals(listOf(renamed), f.all.value)
        f.forget()
        assertEquals(emptyList<Friend>(), Friends(prefs).all.value)
    }

    @Test fun whatCannotBeReadIsNothing() {
        prefs.edit().putString(Friends.PREF, "{").commit()
        assertEquals(emptyList<Friend>(), Friends(prefs).all.value)
    }
}
