package com.oneuibook.siren.next.settings

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.ui.Dock

/**
 * The guide's design cards (docs/START_DESIGN_PLAN.md, user 12-23 03:03 KST "앱 시작할때 디자인 컨피규레이션 UI"): what is
 * tapped is saved at once by the settings' own setters under their own keys ([AppPrefs], [Looks], NavTabs), so a card
 * and its settings page can never show two values; opening a card writes nothing.
 */
object DesignPick {
    /** The cards. [picture]: the player's controls are drawn on it ([PlayerPreview]); the bar's card has the real bar under it. */
    enum class Kind(val picture: Boolean) { COLOR(true), PLAYER(true), BAR(false) }

    /** The controls' surface: the settings' two switches ([Looks.PLATEAU_FACE], [Looks.PLATEAU_GLOW]) as one choice. */
    enum class Face(val label: Int) {
        TEXT(R.string.pick_face_text), GLASS(R.string.pick_face_glass), GLOW(R.string.pick_face_glow);

        companion object {
            /** With the card off the glow has nothing to light (the settings hide its switch then): text only. */
            fun of(face: Boolean, glow: Boolean): Face = if (!face) TEXT else if (glow) GLOW else GLASS
        }
    }

    /** Text only leaves the glow's own value as it was, for when the card is turned on again. */
    fun setFace(p: SharedPreferences, f: Face) {
        if (f != Face.TEXT) Looks.set(p, Looks.PLATEAU_GLOW, f == Face.GLOW)
        Looks.set(p, Looks.PLATEAU_FACE, f != Face.TEXT)
    }

    /** The picture's height on a wide page, on the narrow colour card and on the narrow player card, dp. */
    const val PICTURE_WIDE = 330f
    const val PICTURE_COLOR = 150f
    const val PICTURE_PLAYER = 252f
}

/**
 * One design card's inside, between the guide's frame and its dots ([TourPage]). [wide]: the picture at the left, the
 * words and choices at its right; else under each other, but the player's card with its choices beside the picture (it is
 * upright there). [picture] false: none (the player itself stands beside the pages and changes there).
 */
@Composable
internal fun DesignPickCard(m: BrowseModel, card: Tour.Card, kind: DesignPick.Kind, page: String, wide: Boolean, picture: Boolean) {
    when {
        wide -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PlayerPreview(Modifier.weight(0.46f).height(DesignPick.PICTURE_WIDE.dp), focus = true)
            Spacer(Modifier.width(24.dp))
            Column(Modifier.weight(0.54f)) {
                Head(card, page, centre = false)
                Choices(m, kind)
                Note(centre = false)
            }
        }
        picture && kind == DesignPick.Kind.PLAYER -> {
            Head(card, page, centre = true)
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                PlayerPreview(Modifier.weight(0.52f).height(DesignPick.PICTURE_PLAYER.dp), focus = true)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(0.48f)) { Choices(m, kind, beside = true) }
            }
            Note(centre = true)
        }
        else -> {
            Head(card, page, centre = true)
            if (picture) PlayerPreview(Modifier.fillMaxWidth().padding(top = 14.dp).height(DesignPick.PICTURE_COLOR.dp), focus = true)
            Choices(m, kind)
            Note(centre = true)
        }
    }
}

@Composable
private fun Head(card: Tour.Card, page: String, centre: Boolean) {
    val look = LocalLook.current
    val align = if (centre) TextAlign.Center else TextAlign.Start
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (centre) Alignment.CenterHorizontally else Alignment.Start) {
        BasicText(page, style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = look.text2))
        BasicText(stringResource(card.title), Modifier.padding(top = 6.dp),
            style = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.SemiBold, color = look.text, textAlign = align))
        BasicText(stringResource(card.body), Modifier.padding(top = 8.dp),
            style = TextStyle(fontSize = 14.sp, color = look.text2, lineHeight = 14.sp * 1.4f, textAlign = align))
    }
}

@Composable
private fun Note(centre: Boolean) {
    BasicText(stringResource(R.string.pick_note), Modifier.fillMaxWidth().padding(top = 14.dp),
        style = TextStyle(fontSize = 12.5.sp, color = LocalLook.current.text2, textAlign = if (centre) TextAlign.Center else TextAlign.Start))
}

/** What [kind]'s card chooses. [beside]: in the narrow column at the picture's right. */
@Composable
private fun Choices(m: BrowseModel, kind: DesignPick.Kind, beside: Boolean = false) {
    when (kind) {
        DesignPick.Kind.COLOR -> {
            val theme by m.app.theme.collectAsState()
            Chips(listOf(R.string.pick_theme_system, R.string.theme_light, R.string.theme_dark), AppPrefs.THEMES.indexOf(theme), Modifier.padding(top = 14.dp)) {
                m.app.setTheme(AppPrefs.THEMES[it])
            }
            AccentSwatches(m, Modifier.padding(top = 10.dp), 6.dp)
        }
        DesignPick.Kind.PLAYER -> {
            val faces = DesignPick.Face.entries
            Chips(faces.map { it.label }, faces.indexOf(DesignPick.Face.of(Looks.plateauFace, Looks.plateauGlow)),
                if (beside) Modifier else Modifier.padding(top = 14.dp), upright = beside) { DesignPick.setFace(m.prefs, faces[it]) }
            SwitchRow(stringResource(R.string.seek_wave), Looks.wave, beside) { Looks.set(m.prefs, Looks.WAVE, it) }
            SwitchRow(stringResource(R.string.pick_volume), Looks.volumeBar, beside) { Looks.set(m.prefs, Looks.VOLUME_BAR, it) }
        }
        DesignPick.Kind.BAR -> {
            val look = LocalLook.current
            val left by m.nav.searchLeft.collectAsState()
            val collapses by m.nav.collapses.collectAsState()
            BasicText(stringResource(R.string.nav_side), Modifier.fillMaxWidth().padding(top = 18.dp, start = 4.dp),
                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = look.text2))
            Chips(listOf(R.string.nav_side_left, R.string.nav_side_right), if (left) 0 else 1, Modifier.padding(top = 8.dp)) { m.nav.setSearchLeft(it == 0) }
            // (only where the bar folds at all, by the bar's own rule for this window)
            val conf = LocalConfiguration.current
            val win = LocalPreviewHost.current?.win
            if (Dock.folds(win?.w ?: conf.screenWidthDp.toFloat(), win?.h ?: conf.screenHeightDp.toFloat()))
                SwitchRow(stringResource(R.string.pick_collapse), collapses) { m.nav.setCollapses(it) }
        }
    }
}

/**
 * A row (or, [upright], a column) of choices on one track, the [picked] one outlined in the accent. [quiet]: a settings row's ([PickRow]), no wider than the
 * words need, each as wide as the others while the words allow it, and the picked one on a plain lighter ground (user 2027-01-02, of buttons with a ring and a colour of their own).
 */
@Composable
internal fun Chips(names: List<Int>, picked: Int, modifier: Modifier, upright: Boolean = false, quiet: Boolean = false, onPick: (Int) -> Unit) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(12.dp)
    @Composable fun chip(i: Int, text: String, m: Modifier) {
        val on = i == picked
        Box(m.heightIn(min = 40.dp).pressable(Press.BUTTON, { onPick(i) }).semantics { role = Role.RadioButton; selected = on }
            .then(if (on && quiet) Modifier.background(look.text.copy(alpha = if (look.dark) 0.16f else 0.1f), shape) else if (on) Modifier.background(look.accent.copy(alpha = if (look.dark) 0.26f else 0.16f), shape).border(1.4.dp, look.accent, shape) else Modifier)
            .padding(horizontal = if (quiet) 12.dp else 6.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
            BasicText(text, style = TextStyle(fontSize = 14.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                color = if (on) look.text else look.text2, textAlign = TextAlign.Center))
        }
    }
    val track = modifier.then(if (quiet) Modifier else Modifier.fillMaxWidth()).background(look.chip, RoundedCornerShape(16.dp)).padding(4.dp)
    val texts = names.map { stringResource(it) }
    if (upright) Column(track) { texts.forEachIndexed { i, t -> chip(i, t, Modifier.fillMaxWidth()) } }
    else if (quiet) Layout({ texts.forEachIndexed { i, t -> chip(i, t, Modifier) } }, track) { ms, c ->
        val own = ms.map { it.maxIntrinsicWidth(Constraints.Infinity) }
        val all = if (c.hasBoundedWidth) c.maxWidth else own.max() * own.size
        val spare = all - own.sum()
        val ps = ms.mapIndexed { i, m -> m.measure(Constraints.fixedWidth(if (own.max() * own.size > all && spare >= 0) own[i] + spare / own.size else all / own.size)) }
        layout(all, ps.maxOf { it.height }) { var x = 0; for (p in ps) { p.place(x, 0); x += p.width } }
    }
    // (a long name gets more of the row, so it stays on one line)
    else Row(track, verticalAlignment = Alignment.CenterVertically) { texts.forEachIndexed { i, t -> chip(i, t, Modifier.weight(if (t.length > 6) 1.5f else 1f)) } }
}

/** A switch on a track of its own; the whole row takes the tap. [tight]: beside the picture. */
@Composable
private fun SwitchRow(title: String, on: Boolean, tight: Boolean = false, onChange: (Boolean) -> Unit) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).background(look.chip, RoundedCornerShape(16.dp)).pressable(Press.ROW, { onChange(!on) })
        .padding(start = if (tight) 12.dp else 16.dp, end = if (tight) 6.dp else 12.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        BasicText(title, Modifier.weight(1f), style = TextStyle(fontSize = if (tight) 14.sp else 15.sp, fontWeight = FontWeight.Medium, color = look.text))
        OneUiSwitch(on, title, onChange)
    }
}
