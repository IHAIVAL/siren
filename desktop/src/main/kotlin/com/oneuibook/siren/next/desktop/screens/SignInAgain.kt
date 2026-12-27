package com.oneuibook.siren.next.desktop.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.YtmNothing
import com.oneuibook.siren.next.browse.ways
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.ink

/** Spotify ended the sign-in. (It is no state of its own: what is drawn from it is drawn again as anyone signs in or out.) */
internal fun lapsed(app: PcApp): Boolean = app.browse.refresh >= 0 && app.auth.lapsed

/** What is said where a page asks for Spotify's sign-in: [first] to who never did, or that Spotify ended it (the phone's SpotifyCard). */
internal fun askSpotify(app: PcApp, first: Int): Int = if (lapsed(app)) R.string.connect_again else first

/** That Spotify ended the sign-in, over a page the other sources fill: its rows would only be gone. */
@Composable
internal fun SignInAgain(a: BrowseActions, modifier: Modifier = Modifier) = Row(modifier.padding(horizontal = Sizes.EDGE.dp), verticalAlignment = Alignment.CenterVertically) {
    Note(stringResource(R.string.connect_again), Modifier.weight(1f, fill = false).padding(end = 12.dp))
    WordButton(stringResource(R.string.connect_spotify), main = true) { a.login() }
}

/** A page of YouTube Music's that has nothing says [why], and what can be done ([YtmNothing]). */
@Composable
internal fun NothingOf(why: YtmNothing, m: BrowseModel, a: BrowseActions, modifier: Modifier = Modifier, retry: () -> Unit) = Column(modifier) {
    Words(stringResource(why.title), ink(15f, LocalLook.current.text, FontWeight.SemiBold), lines = 3)
    if (why.body != 0) Note(stringResource(why.body), Modifier.padding(top = 6.dp))
    val ways = why.ways(m, a, retry)
    if (ways.isNotEmpty()) FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ways.forEachIndexed { i, (name, go) -> WordButton(name, main = i == 0) { go() } }
    }
}
