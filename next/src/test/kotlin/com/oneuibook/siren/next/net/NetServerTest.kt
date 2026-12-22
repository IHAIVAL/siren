package com.oneuibook.siren.next.net

import android.content.Context
import com.oneuibook.siren.next.settings.SettingsBackup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The user's servers (plan 7): what is kept where, and that the password goes nowhere but the vault. */
@RunWith(RobolectricTestRunner::class)
class NetServerTest {
    private val app = RuntimeEnvironment.getApplication() as Context
    private val prefs = app.getSharedPreferences("net_server_test", Context.MODE_PRIVATE).also { it.edit().clear().commit() }

    @Test fun addressesAsTyped() {
        assertEquals(NetServer.Parsed("PC", 445, "Music", "Albums/Rock"), NetServer.parseSmb("\\\\PC\\Music\\Albums\\Rock"))
        assertEquals(NetServer.Parsed("nas.local", 4450, "music", ""), NetServer.parseSmb("smb://nas.local:4450/music"))
        assertEquals(NetServer.Parsed("192.168.0.5", 445, "공유", "음악"), NetServer.parseSmb("192.168.0.5/공유/음악/"))
        assertNull(NetServer.parseSmb("PC"))
        assertNull(NetServer.parseSmb("\\\\PC\\"))
        assertNull(NetServer.parseSmb("smb://user@pc/music"))
        assertNull(NetServer.parseSmb("pc:99999/music"))
    }

    @Test fun serversAndPasswordsAreKeptApart() {
        val src = NetSources(prefs)
        val s = NetServer(NetServer.newId(), NetServer.SMB, "PC", "pc", 445, "Music", listOf("Albums", ""), "me")
        assertTrue(src.save(s, "hunter2"))
        assertEquals(listOf(s), src.list())
        assertEquals("hunter2", src.password(s.id))
        val raw = prefs.getString(NetSources.PREF, "")!!
        assertFalse(raw.contains("hunter2"))
        // (the settings backup takes neither the password nor its key)
        val pw = prefs.all[NetSources.passwordKey(s.id)]
        assertFalse(SettingsBackup.allowed(NetSources.passwordKey(s.id), pw))
        assertTrue(SettingsBackup.allowed(NetSources.PREF, raw))
        // (null keeps the password, "" takes it away)
        assertTrue(src.save(s.copy(name = "Desk"), null))
        assertEquals("hunter2", src.password(s.id))
        assertEquals("Desk", src.get(s.id)!!.name)
        assertTrue(src.save(s, ""))
        assertNull(src.password(s.id))
        src.remove(s.id)
        assertTrue(src.list().isEmpty())
    }

    @Test fun badEntriesAreLeftOut() {
        prefs.edit().putString(NetSources.PREF, """[{"id":"../x","host":"a"},{"id":"0a1b2c3d","host":"pc","share":"m","folders":["\\A\\B\\"]}]""").commit()
        val l = NetSources(prefs).list()
        assertEquals(1, l.size)
        assertEquals(listOf("A/B"), l[0].folders)
        assertEquals(8, NetServer.newId().length)
    }

    @Test fun typedFoldersAreCleaned() {
        assertEquals("Music/Albums", netCleanPath("\\Music\\Albums\\"))
        assertEquals("", netCleanPath("/"))
        assertEquals("a/b", netCleanPath(" a / b "))
    }
}
