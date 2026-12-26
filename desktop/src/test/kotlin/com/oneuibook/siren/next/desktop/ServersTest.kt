package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.LocalPages
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.core.ffi.writeTestWav
import com.oneuibook.siren.next.desktop.app.report
import com.oneuibook.siren.next.desktop.design.TAG_DIALOG
import com.oneuibook.siren.next.desktop.design.TAG_SWITCH
import com.oneuibook.siren.next.desktop.screens.pc.TAG_ADD_FOLDER
import com.oneuibook.siren.next.desktop.screens.pc.TAG_ADD_SERVER
import com.oneuibook.siren.next.desktop.screens.pc.ThisPc
import com.oneuibook.siren.next.desktop.screens.settings.TAG_CERT
import com.oneuibook.siren.next.desktop.screens.settings.TAG_SERVER
import com.oneuibook.siren.next.desktop.screens.settings.TAG_SUB
import com.oneuibook.siren.next.desktop.screens.settings.TAG_WARNING
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.net.SmbFs
import com.oneuibook.siren.next.net.NetEntry
import com.oneuibook.siren.next.net.NetError
import com.oneuibook.siren.next.net.NetFs
import com.oneuibook.siren.next.net.NetMusic
import com.oneuibook.siren.next.net.NetServer
import com.oneuibook.siren.next.settings.NEW
import java.awt.EventQueue
import java.io.File
import java.io.RandomAccessFile
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The user's music servers on the PC: the ways to add one, its window, and its songs beside those of the PC's folders. */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class ServersTest : PcWindowRig() {
    /** A server whose files are those in [root]. */
    private inner class Shared(private val root: File) : NetFs {
        private fun entry(f: File) = NetEntry(f.relativeTo(root).invariantSeparatorsPath, f.name, f.isDirectory, if (f.isDirectory) 0 else f.length(), f.lastModified())
        private fun on() { refuse?.let { throw it } }
        override fun list(dir: String): List<NetEntry> { on(); return File(root, dir).listFiles()?.map(::entry) ?: throw NetError(NetError.NO_FOLDER, "none") }
        override fun stat(path: String): NetEntry? { on(); return File(root, path).takeIf { it.exists() }?.let(::entry) }
        override fun read(path: String, pos: Long, buf: ByteArray, off: Int, len: Int): Int { on(); return RandomAccessFile(File(root, path), "r").use { it.seek(pos); it.read(buf, off, len) } }
        override fun close() {}
    }

    @Volatile private var refuse: NetError? = null
    private var connected: NetServer? = null
    private val sealed = SecureVault.seal

    @Before fun server() {
        SecureVault.seal = object : SecureVault.Seal { override fun seal(plain: String) = plain.reversed(); override fun open(sealed: String) = sealed.reversed() }
        EventQueue.invokeAndWait {
            app.net = NetMusic(app, app.prefs, app.folders, connect = { s, pw ->
                connected = s
                if (pw != "secret") throw NetError(NetError.SIGN_IN, "no")
                Shared(File(dir, "nas"))
            }, probe = { _, _ -> refuse == null })
            app.net.start {}
        }
        File(dir, "music/가수 2").copyRecursively(File(dir, "nas/Music/가수 9"))
        File(dir, "nas/Photos").mkdirs()
    }

    @After fun back() { SecureVault.seal = sealed }

    private fun until(what: String, there: () -> Boolean) {
        val end = System.nanoTime() + 20_000_000_000
        while (!there()) { check(System.nanoTime() < end) { "$what: ${app.net.status.value}" }; Thread.sleep(20) }
    }

    /** Into the field named [name], whose label may say the same. */
    private fun typeIn(name: String) = findAll(words = name).last().center.let { click(it.x, it.y) }

    private val nas = NetServer("0a1b2c3d", NetServer.SMB, "서재 NAS", "nas", 445, "share", listOf("Music"), "me")

    private fun added() {
        assertTrue(app.net.save(nas, "secret"))
        until("no songs") { app.library.songs.count { it.server != null } == 5 && app.net.status.value[nas.id]?.scanning == false }
    }

    @Test fun `an album's discs on a server follow the setting too`() {
        for (d in 1..2) File(dir, "nas/Music/가수 9/상자 Disc $d").apply { mkdirs() }.let { writeTestWav(File(it, "01 - 디스크 $d.wav").path) }
        assertTrue(app.net.save(nas, "secret"))
        fun albums() = app.library.songs.filter { it.server != null && it.title.startsWith("디스크") }.let { l -> l.size to l.map { it.albumGroup ?: it.albumKey }.distinct().size }
        until("one album") { albums() == 2 to 1 }
        for ((on, n) in listOf(false to 2, true to 1)) {
            app.prefs.edit().putBoolean(PcLibrary.MERGE, on).apply()
            app.folders.regroup()
            until("discs as one: $on") { albums() == 2 to n }
        }
    }

    @Test fun `every empty place of the user's own music offers a folder and a server`() {
        fun both(name: String) {
            shot(name, 0.8f)
            assertEquals(name, 1 to 1, findAll(TAG_ADD_FOLDER).size to findAll(TAG_ADD_SERVER).size)
            assertTrue(name, findAll(words = "음악 폴더 추가").isNotEmpty() && findAll(words = "음악 서버 추가").isNotEmpty())
            press(TAG_ADD_SERVER)
            shot(name + "_window", 0.5f)
            assertEquals(name, 1, findAll(TAG_DIALOG).size)
            assertEquals(NEW, app.shell.server)
            key(Key.Escape)
            shot(name + "_shut", 0.5f)
            assertNull(app.shell.server)
        }
        both("empty_home")
        EventQueue.invokeAndWait { app.browse.show(Tab.LIBRARY, listOf(ThisPc.route(app))) }
        both("empty_this_pc")
        EventQueue.invokeAndWait { app.browse.show(Tab.LIBRARY, listOf(Route.Listing("앨범", LocalPages.ALBUMS))) }
        both("empty_albums")
        EventQueue.invokeAndWait { app.browse.pickMode(BrowseMode.UNIFIED); app.browse.show(Tab.HOME, emptyList()) }
        both("empty_unified")
    }

    @Test fun `a server is typed, checked, given its folder and kept, and its songs come up`() {
        EventQueue.invokeAndWait { app.shell.server = NEW }
        shot("server_new", 0.6f)
        // (the first kind offered: a shared folder, or a WebDAV address in an app built without SMB)
        assertEquals(if (SmbFs.HERE) 1 else 0, findAll(words = app.getString(R.string.net_server_group)).size)
        if (SmbFs.HERE) { press(words = app.getString(R.string.net_address_hint)); write("\\\\nas\\share") }
        else { press(words = app.getString(R.string.net_address_hint_dav)); write("https://nas/share") }
        press(words = app.getString(R.string.net_user_hint)); write("me")
        typeIn(app.getString(R.string.net_password_hint)); write("wrong")
        press(words = "연결 확인")
        shotUntil("server_refused") { findAll(words = app.getString(R.string.net_err_sign_in)).isNotEmpty() }
        assertTrue(findAll(words = app.getString(R.string.net_err_sign_in)).isNotEmpty())
        typeIn(app.getString(R.string.net_password_hint))
        repeat(5) { key(Key.Backspace) }
        write("secret")
        shot("server_typed", 0.2f)
        key(Key.Enter)
        shotUntil("server_checked") { findAll(TAG_SUB).size == 2 }
        assertEquals("nas" to "share", connected!!.host to connected!!.share)
        press(TAG_SUB)
        shotUntil("server_folder") { findAll(words = "가수 9").isNotEmpty() }
        press(words = app.getString(R.string.net_folder_add))
        shot("server_picked", 0.5f)
        press(words = app.getString(R.string.save))
        until("no songs") { app.library.songs.count { it.server != null } == 5 }
        shot("server_songs", 1.5f)
        assertEquals(listOf("Music"), app.net.sources.list().single().folders)
        assertNull(app.shell.server)
        assertEquals(ThisPc.KIND, (app.browse.stack().single() as Route.Listing).kind)
        assertEquals(1, findAll(TAG_SERVER).size)
        // (the password stands nowhere as it is)
        assertFalse(dir.walkTopDown().filter { it.isFile && it.length() < 1_000_000 }.any { "secret" in it.readText() })
    }

    @Test fun `a server's songs stand beside the folders', each kind also alone, and go with it`() {
        songs()
        added()
        assertEquals(15 to 5, app.library.songs.count { it.server == null } to app.library.songs.count { it.server != null })
        assertTrue(app.library.songs.filter { it.server == null }.all { LocalSong.serverSong(it.trackId.value) == null })
        EventQueue.invokeAndWait { app.browse.show(Tab.LIBRARY, listOf(ThisPc.route(app))) }
        shot("servers_all")
        press(words = "네트워크")
        shot("servers_net")
        assertEquals(LocalLibrary.SHOW_NET, app.browse.localShow)
        assertTrue(findAll(words = "새벽 산책").isEmpty() && findAll(words = "Harbour").isNotEmpty())
        // (its cover is read from the server)
        val art = app.library.songs.first { it.server != null }.albumKey
        assertTrue(app.net.makeArt(com.oneuibook.siren.next.net.NetArt.file(app.filesDir, art)!!))
        EventQueue.invokeAndWait { app.browse.open(Route.Settings("net")) }
        shot("servers_settings")
        assertEquals(1, findAll(TAG_SERVER).size)
        press(words = app.getString(R.string.pc_server_open))
        shot("server_edit", 0.6f)
        press(words = app.getString(R.string.net_remove))
        shot("server_sure", 0.4f)
        assertEquals(1, app.net.sources.list().size)
        press(words = app.getString(R.string.net_remove_confirm))
        until("still there") { app.library.songs.none { it.server != null } }
        shot("server_gone", 0.6f)
        assertEquals(15, app.library.songs.size)
        assertTrue(app.net.sources.list().isEmpty())
    }

    @Test fun `a server's song plays, and the report names neither it nor the server`() {
        added()
        val song = app.library.songs.first { it.server != null }
        EventQueue.invokeAndWait { app.play.playLocal(listOf(song), 0, song.albumKey, "Harbour") }
        shot("server_plays", 1f)
        assertEquals(song.trackId, app.store.value.track?.id)
        val said = app.report()
        assertTrue(said, said.lines().any { it.startsWith("music servers: smb, songs 5") })
        for (word in listOf("서재", "nas", "secret", song.title)) assertFalse(word, said.lines().first { it.startsWith("music servers") }.contains(word))
    }

    @Test fun `a certificate Windows does not know is trusted by the user alone, and plain FTP warns`() {
        val cert = "ab12".repeat(16)
        refuse = NetError(NetError.CERT, "own", cert = cert)
        EventQueue.invokeAndWait { app.shell.server = NEW }
        shot("cert_new", 0.5f)
        press(words = "FTP")
        shot("cert_ftp", 0.4f)
        assertTrue(findAll(TAG_WARNING).isEmpty())
        press(TAG_SWITCH, app.getString(R.string.net_plain))
        shot("plain_ftp", 0.4f)
        assertEquals(1, findAll(TAG_WARNING).size)
        press(TAG_SWITCH, app.getString(R.string.net_plain))
        press(words = app.getString(R.string.net_kind_dav))
        shot("cert_dav", 0.4f)
        assertTrue(findAll(TAG_WARNING).isEmpty())
        press(words = app.getString(R.string.net_address_hint_dav)); write("https://nas:5006/music")
        typeIn(app.getString(R.string.net_password_hint)); write("secret")
        press(words = "연결 확인")
        shotUntil("cert_asked") { findAll(TAG_CERT).isNotEmpty() }
        assertEquals("", connected!!.pin)
        refuse = null
        press(words = app.getString(R.string.net_trust))
        shotUntil("cert_trusted") { findAll(words = app.getString(R.string.net_ok)).isNotEmpty() }
        assertEquals(cert, connected!!.pin)
        assertTrue(findAll(words = app.getString(R.string.net_untrust)).isNotEmpty())
    }
}
