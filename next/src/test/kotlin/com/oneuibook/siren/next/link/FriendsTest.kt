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

    /** User's spec 01-02 §9.2: a device that is away stands in the page with the reason, so it is kept that it was met. */
    @Test fun aDeviceMetIsKeptAMonth() {
        var now = 1_800_000_000_000L
        val day = 86_400_000L
        val f = Friends(prefs) { now }
        val tab = Peer("tabtabtab1", "탭 S10+", "TABLET")
        f.hear(listOf(phone(living), tab), "me")
        assertEquals("those this device met itself, with a player on Spotify or none", listOf("S20", "탭 S10+"), f.met.value.map { it.name })
        now += 20 * day
        f.hear(listOf(tab.copy(name = "거실 탭")), "me")
        now += 11 * day
        assertEquals(listOf("거실 탭"), Friends(prefs) { now }.met.value.map { it.name })
        // in reach again under another id, as after it was installed anew: one row
        val reach = Reach(running = true, looked = true)
        val anew = Peer("tabtabtab2", "거실 탭", "TABLET")
        assertEquals(listOf("tabtabtab2" to At.HERE), reach.devices(listOf(anew), f.met.value.filter { it.id == tab.id }).map { it.id to it.at })
        assertEquals(listOf(tab.id to At.NOT_FOUND), reach.devices(emptyList(), f.met.value.filter { it.id == tab.id }).map { it.id to it.at })
        f.forget()
        assertEquals(emptyList<Met>(), Friends(prefs) { now }.met.value)
    }

    @Test fun whatCannotBeReadIsNothing() {
        prefs.edit().putString(Friends.PREF, "{").putString(Friends.PREF_MET, "{").commit()
        assertEquals(emptyList<Met>(), Friends(prefs).met.value)
        assertEquals(emptyList<Friend>(), Friends(prefs).all.value)
    }
}
