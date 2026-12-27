package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.core.ffi.Pairing
import com.oneuibook.siren.next.core.ffi.Passing
import com.oneuibook.siren.next.core.ffi.pairCodeShown
import com.oneuibook.siren.next.desktop.link.PcLink
import com.oneuibook.siren.next.desktop.screens.settings.Part
import com.oneuibook.siren.next.lyrics.MachineTranslate
import com.oneuibook.siren.next.settings.SignIns.Kind
import com.oneuibook.siren.next.spotify.Http
import java.awt.EventQueue
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sign-ins to and from another device where the user looks for them: 설정 > 계정. Every value is made up. */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class HandoverScreenTest : PcWindowRig() {
    private val wifi = Wifi()
    override val net get() = wifi.net
    private lateinit var other: PcApp

    @After fun closeOther() { if (::other.isInitialized) other.close(); wifi.cut() }

    private fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)
    private fun there(id: Int, vararg of: Any) = findAll(words = app.getString(id, *of)).isNotEmpty()

    private fun another() {
        ui {
            other = PcApp(File(dir, "other"), Http { _, _, _, _ -> error("no network") }, names = wifi.net, out = SongOut { rate, ahead, _ -> FakeOutput("other", rate, ahead) })
            other.prefs.edit().putBoolean(PcLink.LISTEN, true).apply()
            SecureVault.seal = object : SecureVault.Seal { override fun seal(plain: String) = plain; override fun open(sealed: String) = sealed }
            for (a in listOf(app, other)) { a.share.install(); a.link.install() }
            other.link.setName("거실 태블릿")
            other.link.startPairing()
            app.link.join((other.link.core.now().pairing as Pairing.Showing).code)
        }
        shotUntil("handover_paired") { app.link.peers.value.isNotEmpty() && other.link.peers.value.isNotEmpty() }
    }

    @Test fun `without another device it says what comes first, and leads there`() {
        assertEquals(Part.ACCOUNTS to Part.ACCOUNTS, Part.of("handover_give") to Part.of("handover_take"))
        ui { app.browse.open(Route.Settings("handover_give")) }
        shot("handover_rows", 0.8f)
        press(words = app.getString(R.string.handover_send))
        shotUntil("handover_first") { there(R.string.handover_link_first) }
        press(words = app.getString(R.string.pc_set_open))
        shot("handover_to_link", 0.6f)
        assertEquals(Route.Settings("link"), app.browse.stack().last())
    }

    @Test fun `the code of the other device is typed here, and what came is said`() {
        another()
        ui { SecureVault.put(other.prefs, MachineTranslate.KEY_DEEPL, "deepl-made-up"); other.link.handover.give(setOf(Kind.TRANSLATE)); app.browse.open(Route.Settings("handover_take")) }
        shotUntil("handover_other") { other.link.handover.passing.value is Passing.Showing }
        press(words = app.getString(R.string.handover_get))
        shot("handover_take", 0.6f)
        press(words = app.getString(R.string.link_code_digits))
        write(pairCodeShown((other.link.handover.passing.value as Passing.Showing).code))
        shot("handover_typed", 0.4f)
        press(words = app.getString(R.string.handover_get))
        shotUntil("handover_took") { there(R.string.handover_took, "거실 태블릿", app.getString(R.string.handover_translate)) }
        assertEquals("deepl-made-up", SecureVault.get(app.prefs, MachineTranslate.KEY_DEEPL))
    }

    @Test fun `what there is here is sent by a code, which goes with the page`() {
        another()
        ui { SecureVault.put(app.prefs, MachineTranslate.KEY_DEEPL, "deepl-made-up"); app.browse.open(Route.Settings("handover_give")) }
        shot("handover_give", 0.6f)
        press(words = app.getString(R.string.handover_send))
        shotUntil("handover_pick") { there(R.string.handover_translate) && there(R.string.handover_what) }
        assertFalse("not signed in to Spotify here", there(R.string.handover_spotify))
        // (the row's own button says "close" now)
        press(words = app.getString(R.string.handover_send))
        shotUntil("handover_code") { app.link.handover.passing.value.let { it is Passing.Showing && findAll(words = pairCodeShown(it.code)).isNotEmpty() } }
        assertTrue(there(R.string.cancel))
        ui { app.browse.back() }
        shot("handover_left", 0.6f)
        assertEquals(Passing.Idle, app.link.handover.passing.value)
    }
}
