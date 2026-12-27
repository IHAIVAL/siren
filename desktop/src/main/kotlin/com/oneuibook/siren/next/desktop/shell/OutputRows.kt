package com.oneuibook.siren.next.desktop.shell

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.app.nameOf
import com.oneuibook.siren.next.desktop.design.menuNote
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.MenuEntry

/**
 * What this PC can sound on, the one in use checked: for the device menu and for 설정 > 소리. It holds for all that Siren plays here
 * itself and for Spotify's Soloist; where it does not hold for the song that plays, a line under it says so.
 */
internal fun PcApp.outputRows(): List<MenuEntry> {
    val e = ArrayList<MenuEntry>()
    val here = outputs.here
    e += MenuEntry(getString(R.string.pc_default_output), glyph = glyph(outputs.usual?.headphones), checked = here == null, checkable = true, under = outputs.usual?.name) { outputs.pick(null) }
    for (p in outputs.all) e += MenuEntry(p.name, glyph = glyph(p.headphones), checked = p.id == here?.id, checkable = true) { outputs.pick(p) }
    if (here == null) outputs.picked?.let { e += MenuEntry(nameOf(it), glyph = Glyph.SPEAKER, checkable = true, dim = true, under = getString(R.string.pc_output_away)) }
    val s = store.value
    if (s.track?.id?.source == Source.SPOTIFY && !s.output.elsewhere) when {
        !device.hifi || s.output.remote -> e += menuNote(listOfNotNull(getString(R.string.pc_output_web), if (soloist.on) null else getString(R.string.pc_output_web_how)).joinToString(" "))
        here != null && soloist.outputRefused -> e += menuNote(getString(R.string.pc_output_soloist_not))
    }
    return e
}

private fun glyph(headphones: Boolean?) = if (headphones == true) Glyph.HEADPHONES else Glyph.SPEAKER
