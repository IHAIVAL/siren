package com.oneuibook.siren.next.desktop.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.STRONG
import com.oneuibook.siren.next.desktop.design.SettingRow
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.Slider
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.hit
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.design.named
import com.oneuibook.siren.next.desktop.design.soft
import com.oneuibook.siren.next.settings.AppPrefs
import com.oneuibook.siren.next.settings.Looks
import kotlin.math.roundToInt

private fun look(app: PcApp, key: String, name: Int, note: Int?, on: () -> Boolean) = Setting.Turn(name, note, on) { Looks.set(app.prefs, key, it) }

/** 설정 > 화면: the playing cover behind the window. */
internal fun groundRow(app: PcApp) = Setting.Turn(R.string.pc_ground, R.string.pc_ground_note, { app.shell.covers }, app.shell::setCovers)

/** 설정 > 화면 > 플레이어, the phone's 플레이어 화면. */
internal fun playerRows(app: PcApp): List<Settings> = listOf(Settings(R.string.pc_look_player,
    look(app, Looks.SHOW_TOTAL, R.string.show_total, R.string.pc_show_total_note) { Looks.showTotal }))

/** 설정 > 홈·탐색: how its pages look, as on the phone. */
internal fun homeLookRows(app: PcApp) = Settings(null,
    look(app, Looks.TITLES_BELOW, R.string.shelf_titles_below, R.string.shelf_titles_below_note) { Looks.titlesBelow },
    look(app, Looks.APPLE_ARTIST, R.string.artist_apple_look, R.string.artist_apple_look_note) { Looks.appleArtist })

/** The app's colour: Siren's own, Windows' where it is known, one of the user's, or the playing cover's. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Accents(app: PcApp) {
    val m = app.browse
    val look = LocalLook.current
    val now by m.app.accentKey.collectAsState()
    val rgb by m.app.rgb.collectAsState()
    SettingRow(stringResource(R.string.set_accent), stringResource(R.string.accent_note), line = false)
    FlowRow(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // (one that came in a phone's backup is shown as picked, known or not)
        for (k in AppPrefs.KEYS) if (k != "dynamic" || app.hasWindowsColour || k == now) {
            val c = if (k == "custom") Color(rgb) else m.app.accent(app, look.dark, k, m.coverAccent)
            val name = stringResource(AppPrefs.LABELS[AppPrefs.KEYS.indexOf(k)])
            Box(Modifier.size(36.dp).hit({ m.app.setAccent(k) }, name).named(name).semantics { selected = k == now }.then(if (k == now) Modifier.border(2.dp, c, CircleShape) else Modifier), contentAlignment = Alignment.Center) {
                Box(Modifier.size(26.dp).background(c, CircleShape), contentAlignment = Alignment.Center) {
                    if (k == now) Icon(BIcon.CHECK, Color.White, Modifier.size(14.dp)) else if (k == "custom") Icon(BIcon.SLIDERS, Color.White, Modifier.size(14.dp))
                }
            }
        }
    }
    if (now == "custom") Rgb(rgb, m.app::setRgb)
}

/** A colour of the user's own: it, its code, and how much red, green and blue is in it (the phone's Rgb). */
@Composable
private fun Rgb(c: Int, set: (Int) -> Unit) {
    val look = LocalLook.current
    val code = "#%06X".format(c and 0xFFFFFF)
    val says = stringResource(R.string.pc_colour_code, code)
    Column(Modifier.padding(bottom = 12.dp)) {
        Row(Modifier.padding(bottom = 4.dp).semantics { contentDescription = says }, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(26.dp).background(Color(c), CircleShape))
            Words(code, ink(Sizes.BODY, look.text, STRONG), Modifier.padding(start = 10.dp))
        }
        for ((shift, name) in listOf(16 to "R", 8 to "G", 0 to "B")) Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            val part = c shr shift and 255
            val put = { k: Float -> set(c and (255 shl shift).inv() or ((k * 255).roundToInt() shl shift)) }
            Words(name, ink(Sizes.SMALL, look.text2), Modifier.width(20.dp))
            Slider({ part / 255f }, name, Modifier.width(260.dp), look.accent, look.soft, turn = 1f / 255, moves = put, done = put)
            Words("$part", ink(Sizes.SMALL, look.text2), Modifier.padding(start = 10.dp))
        }
    }
}
